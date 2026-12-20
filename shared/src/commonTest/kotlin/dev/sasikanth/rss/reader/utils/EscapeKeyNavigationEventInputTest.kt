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

package dev.sasikanth.rss.reader.utils

import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventHandler
import androidx.navigationevent.NavigationEventInfo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EscapeKeyNavigationEventInputTest {

  @Test
  fun returnsFalseAndSkipsFallbackWhenNoHandlerIsEnabled() {
    var fallbackInvoked = false
    val dispatcher = NavigationEventDispatcher(onBackCompletedFallback = { fallbackInvoked = true })
    val input = EscapeKeyNavigationEventInput()
    dispatcher.addInput(input)

    assertFalse(input.dispatchBackIfEnabled())
    assertFalse(fallbackInvoked)
  }

  @Test
  fun dispatchesOnlyToHighestPriorityEnabledHandler() {
    var fallbackInvoked = false
    val calls = mutableListOf<String>()
    val dispatcher = NavigationEventDispatcher(onBackCompletedFallback = { fallbackInvoked = true })
    val input = EscapeKeyNavigationEventInput()
    dispatcher.addInput(input)

    val readerCloseHandler =
      object :
        NavigationEventHandler<NavigationEventInfo>(
          initialInfo = NavigationEventInfo.None,
          isBackEnabled = true,
        ) {
        override fun onBackCompleted() {
          calls += "readerClose"
        }
      }
    val overlayHandler =
      object :
        NavigationEventHandler<NavigationEventInfo>(
          initialInfo = NavigationEventInfo.None,
          isBackEnabled = true,
        ) {
        override fun onBackCompleted() {
          calls += "overlay"
        }
      }

    dispatcher.addHandler(readerCloseHandler)
    dispatcher.addHandler(overlayHandler)

    assertTrue(input.dispatchBackIfEnabled())
    assertEquals(listOf("overlay"), calls)
    assertFalse(fallbackInvoked)

    calls.clear()
    overlayHandler.isBackEnabled = false

    assertTrue(input.dispatchBackIfEnabled())
    assertEquals(listOf("readerClose"), calls)
    assertFalse(fallbackInvoked)

    calls.clear()
    overlayHandler.remove()
    readerCloseHandler.remove()

    assertFalse(input.dispatchBackIfEnabled())
    assertTrue(calls.isEmpty())
    assertFalse(fallbackInvoked)
  }
}
