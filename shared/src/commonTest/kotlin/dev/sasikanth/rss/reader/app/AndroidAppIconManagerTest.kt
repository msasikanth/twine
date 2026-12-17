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
  fun enablesTargetAliasBeforeDisablingAllOtherAliases() {
    val calls = mutableListOf<Pair<String, Boolean>>()

    val applied =
      applyAppIconAliases(AppIcon.WovenParchment) { alias, enabled -> calls += alias to enabled }

    assertTrue(applied)
    assertEquals("dev.sasikanth.rss.reader.MainActivityWovenParchment" to true, calls.first())

    val expectedDisabledAliases =
      (AppIcon.entries.map { "dev.sasikanth.rss.reader.MainActivity${it.name}" } +
          LegacyAppIcon.entries.map { "dev.sasikanth.rss.reader.MainActivity${it.name}" })
        .filter { it != "dev.sasikanth.rss.reader.MainActivityWovenParchment" }

    assertEquals(expectedDisabledAliases.map { it to false }, calls.drop(1))
    assertTrue(
      calls.drop(1).none { (alias, _) ->
        alias == "dev.sasikanth.rss.reader.MainActivityWovenParchment"
      }
    )
  }

  @Test
  fun abortsWithoutDisablingOtherAliasesWhenEnablingTargetFails() {
    val calls = mutableListOf<Pair<String, Boolean>>()

    val applied =
      applyAppIconAliases(AppIcon.WovenParchment) { alias, enabled ->
        calls += alias to enabled
        if (enabled) error("Unable to enable target alias")
      }

    assertFalse(applied)
    assertEquals(listOf("dev.sasikanth.rss.reader.MainActivityWovenParchment" to true), calls)
  }

  @Test
  fun continuesDisablingRemainingAliasesIfOneDisableThrows() {
    val disabledAliases = mutableListOf<String>()

    val applied =
      applyAppIconAliases(AppIcon.Default) { alias, enabled ->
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
