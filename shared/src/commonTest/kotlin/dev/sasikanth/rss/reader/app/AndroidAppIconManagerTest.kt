/*
 * Copyright 2026 Sasikanth Miriyampalli
 *
 * Licensed under the GPL, Version 3.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.gnu.org/licenses/gpl-3.0.en.html
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package dev.sasikanth.rss.reader.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AndroidAppIconManagerTest {

  @Test
  fun enablesTargetAliasBeforeDisablingOnlyCurrentlyEnabledAliases() {
    val enabledAliases = setOf("dev.sasikanth.rss.reader.MainActivityDarkJade")
    val calls = mutableListOf<Pair<String, Boolean>>()

    val applied =
      applyAppIconAliases(
        target = AppIcon.WovenParchment,
        isAliasEnabled = { it in enabledAliases },
      ) { alias, enabled ->
        calls += alias to enabled
      }

    assertTrue(applied)
    assertEquals(
      listOf(
        "dev.sasikanth.rss.reader.MainActivityWovenParchment" to true,
        "dev.sasikanth.rss.reader.MainActivityDarkJade" to false,
      ),
      calls,
    )
  }

  @Test
  fun skipsAllWritesWhenTargetAliasIsAlreadySoleEnabledAlias() {
    val enabledAliases = setOf("dev.sasikanth.rss.reader.MainActivityAmber")
    val calls = mutableListOf<Pair<String, Boolean>>()

    assertTrue(isAppIconActive(AppIcon.Amber) { it in enabledAliases })

    val applied =
      applyAppIconAliases(target = AppIcon.Amber, isAliasEnabled = { it in enabledAliases }) {
        alias,
        enabled ->
        calls += alias to enabled
      }

    assertTrue(applied)
    assertTrue(calls.isEmpty())
  }

  @Test
  fun treatsManifestDefaultDarkJadeAsActiveForDefaultIcon() {
    val enabledAliases = setOf(MANIFEST_DEFAULT_ENABLED_ALIAS)
    val calls = mutableListOf<Pair<String, Boolean>>()

    assertTrue(isAppIconActive(AppIcon.Default) { it in enabledAliases })

    val applied =
      applyAppIconAliases(target = AppIcon.Default, isAliasEnabled = { it in enabledAliases }) {
        alias,
        enabled ->
        calls += alias to enabled
      }

    assertTrue(applied)
    assertTrue(calls.isEmpty())
  }

  @Test
  fun enablesDefaultAliasWhenSwitchingBackFromAnotherIcon() {
    val enabledAliases = setOf("dev.sasikanth.rss.reader.MainActivityAmber")
    val calls = mutableListOf<Pair<String, Boolean>>()

    assertFalse(isAppIconActive(AppIcon.Default) { it in enabledAliases })

    val applied =
      applyAppIconAliases(target = AppIcon.Default, isAliasEnabled = { it in enabledAliases }) {
        alias,
        enabled ->
        calls += alias to enabled
      }

    assertTrue(applied)
    assertEquals(
      listOf(
        "dev.sasikanth.rss.reader.MainActivityDefault" to true,
        "dev.sasikanth.rss.reader.MainActivityAmber" to false,
      ),
      calls,
    )
  }

  @Test
  fun reconcilesWhenMultipleAliasesAreEnabled() {
    val enabledAliases =
      setOf(MANIFEST_DEFAULT_ENABLED_ALIAS, "dev.sasikanth.rss.reader.MainActivityAmber")
    val calls = mutableListOf<Pair<String, Boolean>>()

    assertFalse(isAppIconActive(AppIcon.Default) { it in enabledAliases })

    val applied =
      applyAppIconAliases(target = AppIcon.Default, isAliasEnabled = { it in enabledAliases }) {
        alias,
        enabled ->
        calls += alias to enabled
      }

    assertTrue(applied)
    assertEquals("dev.sasikanth.rss.reader.MainActivityDefault" to true, calls.first())
    assertEquals(
      setOf(
        MANIFEST_DEFAULT_ENABLED_ALIAS to false,
        "dev.sasikanth.rss.reader.MainActivityAmber" to false,
      ),
      calls.drop(1).toSet(),
    )
  }

  @Test
  fun reconcilesWhenNoAliasesAreEnabled() {
    val calls = mutableListOf<Pair<String, Boolean>>()

    assertFalse(isAppIconActive(AppIcon.Default) { false })

    val applied =
      applyAppIconAliases(target = AppIcon.Default, isAliasEnabled = { false }) { alias, enabled ->
        calls += alias to enabled
      }

    assertTrue(applied)
    assertEquals(listOf("dev.sasikanth.rss.reader.MainActivityDefault" to true), calls)
  }

  @Test
  fun abortsWithoutDisablingOtherAliasesWhenEnablingTargetFails() {
    val enabledAliases = setOf("dev.sasikanth.rss.reader.MainActivityDarkJade")
    val calls = mutableListOf<Pair<String, Boolean>>()

    val applied =
      applyAppIconAliases(
        target = AppIcon.WovenParchment,
        isAliasEnabled = { it in enabledAliases },
      ) { alias, enabled ->
        calls += alias to enabled
        if (enabled) error("Unable to enable target alias")
      }

    assertFalse(applied)
    assertEquals(listOf("dev.sasikanth.rss.reader.MainActivityWovenParchment" to true), calls)
  }

  @Test
  fun continuesDisablingRemainingEnabledAliasesIfOneDisableThrows() {
    val enabledAliases =
      setOf(
        "dev.sasikanth.rss.reader.MainActivitySolarized",
        "dev.sasikanth.rss.reader.MainActivityDarkJade",
        "dev.sasikanth.rss.reader.MainActivityClassic",
      )
    val disabledAliases = mutableListOf<String>()

    val applied =
      applyAppIconAliases(target = AppIcon.Default, isAliasEnabled = { it in enabledAliases }) {
        alias,
        enabled ->
        if (!enabled) {
          if (alias == "dev.sasikanth.rss.reader.MainActivitySolarized") {
            error("Simulated component failure")
          }
          disabledAliases += alias
        }
      }

    assertTrue(applied)
    assertTrue(disabledAliases.contains("dev.sasikanth.rss.reader.MainActivityDarkJade"))
    assertTrue(disabledAliases.contains("dev.sasikanth.rss.reader.MainActivityClassic"))
  }
}
