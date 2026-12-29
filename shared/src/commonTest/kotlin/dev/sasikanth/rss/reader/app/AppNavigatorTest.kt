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

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import dev.sasikanth.rss.reader.bazqux.ui.BAZQUX_LOGIN_SUCCESS_KEY
import dev.sasikanth.rss.reader.freshrss.ui.FRESH_RSS_LOGIN_SUCCESS_KEY
import dev.sasikanth.rss.reader.miniflux.ui.MINIFLUX_LOGIN_SUCCESS_KEY
import dev.sasikanth.rss.reader.nextcloudnews.ui.NEXTCLOUD_NEWS_LOGIN_SUCCESS_KEY
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull

class AppNavigatorTest {

  @Test
  fun navigateToMain_withTriggerSync_emitsResultOnceAndDoesNotReemitAfterConsume() = runTest {
    val navigator = AppNavigator(NavBackStack<NavKey>(Screen.Placeholder))

    navigator.navigateToMain(triggerSync = true)

    assertEquals(listOf<NavKey>(Screen.Main()), navigator.backStack.toList())
    val emitted = withTimeoutOrNull(100) { navigator.result(MAIN_TRIGGER_SYNC_KEY).firstOrNull() }
    assertEquals(true, emitted)

    navigator.consumeResult(MAIN_TRIGGER_SYNC_KEY)

    val reemitted = withTimeoutOrNull(100) { navigator.result(MAIN_TRIGGER_SYNC_KEY).firstOrNull() }
    assertNull(reemitted)
  }

  @Test
  fun navigateToMain_withTriggerSync_clearsStaleOnboardingLoginResults() = runTest {
    val navigator = AppNavigator(NavBackStack<NavKey>(Screen.AccountSelection))
    val loginKeys =
      listOf(
        FRESH_RSS_LOGIN_SUCCESS_KEY,
        MINIFLUX_LOGIN_SUCCESS_KEY,
        BAZQUX_LOGIN_SUCCESS_KEY,
        NEXTCLOUD_NEWS_LOGIN_SUCCESS_KEY,
      )
    loginKeys.forEach { navigator.setResult(it, true) }

    navigator.navigateToMain(triggerSync = true)

    assertEquals(
      true,
      withTimeoutOrNull(100) { navigator.result(MAIN_TRIGGER_SYNC_KEY).firstOrNull() },
    )
    loginKeys.forEach { key ->
      val result = withTimeoutOrNull(100) { navigator.result(key).firstOrNull() }
      assertNull(result, "Expected stale result for ${key.name} to be cleared")
    }
  }

  @Test
  fun navigateToMain_default_doesNotEmitTriggerSyncAndClearsStaleResults() = runTest {
    val navigator = AppNavigator(NavBackStack<NavKey>(Screen.Placeholder))
    navigator.setResult(MAIN_TRIGGER_SYNC_KEY, true)
    navigator.setResult(FRESH_RSS_LOGIN_SUCCESS_KEY, true)

    navigator.navigateToMain()

    assertEquals(listOf<NavKey>(Screen.Main()), navigator.backStack.toList())
    assertNull(withTimeoutOrNull(100) { navigator.result(MAIN_TRIGGER_SYNC_KEY).firstOrNull() })
    assertNull(
      withTimeoutOrNull(100) { navigator.result(FRESH_RSS_LOGIN_SUCCESS_KEY).firstOrNull() }
    )
  }

  @Test
  fun navigateToOnboarding_clearsStaleResults() = runTest {
    val navigator = AppNavigator(NavBackStack<NavKey>(Screen.Main()))
    navigator.setResult(MAIN_TRIGGER_SYNC_KEY, true)
    navigator.setResult(FRESH_RSS_LOGIN_SUCCESS_KEY, true)

    navigator.navigateToOnboarding()

    assertEquals(listOf<NavKey>(Screen.Onboarding), navigator.backStack.toList())
    assertNull(withTimeoutOrNull(100) { navigator.result(MAIN_TRIGGER_SYNC_KEY).firstOrNull() })
    assertNull(
      withTimeoutOrNull(100) { navigator.result(FRESH_RSS_LOGIN_SUCCESS_KEY).firstOrNull() }
    )
  }

  @Test
  fun loginResultKey_deliversOnceAndClearsOnConsume() = runTest {
    val navigator = AppNavigator(NavBackStack<NavKey>(Screen.SettingsServices))
    navigator.setResult(FRESH_RSS_LOGIN_SUCCESS_KEY, true)

    val value =
      withTimeoutOrNull(100) { navigator.result(FRESH_RSS_LOGIN_SUCCESS_KEY).firstOrNull() }
    assertTrue(value == true)

    navigator.consumeResult(FRESH_RSS_LOGIN_SUCCESS_KEY)

    val afterConsume =
      withTimeoutOrNull(100) { navigator.result(FRESH_RSS_LOGIN_SUCCESS_KEY).firstOrNull() }
    assertNull(afterConsume)
  }
}
