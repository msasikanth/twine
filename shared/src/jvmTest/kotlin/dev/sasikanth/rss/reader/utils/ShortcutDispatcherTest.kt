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

import androidx.compose.ui.input.key.KeyEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ShortcutDispatcherTest {

  private fun dummyKeyEvent() = KeyEvent(Any())

  @Test
  fun dispatchesHandlersInLifoOrderWithFallthrough() {
    val dispatcher = ShortcutDispatcher()
    val calls = mutableListOf<String>()

    dispatcher.register(scope = ShortcutScope.Global) {
      calls += "global"
      true
    }
    dispatcher.register(scope = ShortcutScope.Screen) {
      calls += "screen-fallthrough"
      false
    }

    assertTrue(dispatcher.dispatch(dummyKeyEvent()))
    assertEquals(listOf("screen-fallthrough", "global"), calls)

    calls.clear()
    val unregisterTop =
      dispatcher.register(scope = ShortcutScope.Screen) {
        calls += "screen-top"
        true
      }

    assertTrue(dispatcher.dispatch(dummyKeyEvent()))
    assertEquals(listOf("screen-top"), calls)

    calls.clear()
    unregisterTop()
    unregisterTop()

    assertTrue(dispatcher.dispatch(dummyKeyEvent()))
    assertEquals(listOf("screen-fallthrough", "global"), calls)
  }

  @Test
  fun modalOverlaySuppressesBothGlobalAndScreenHandlersWithRefCounting() {
    val dispatcher = ShortcutDispatcher()
    val calls = mutableListOf<String>()

    dispatcher.register(scope = ShortcutScope.Global) {
      calls += "global"
      true
    }
    dispatcher.register(scope = ShortcutScope.Screen) {
      calls += "screen"
      true
    }

    assertFalse(dispatcher.hasActiveModalOverlay)

    val releaseOuter = dispatcher.acquireModalOverlay()
    val releaseInner = dispatcher.acquireModalOverlay()
    assertTrue(dispatcher.hasActiveModalOverlay)
    assertFalse(dispatcher.dispatch(dummyKeyEvent()))
    assertTrue(calls.isEmpty())

    releaseOuter()
    releaseOuter()
    assertTrue(dispatcher.hasActiveModalOverlay)
    assertFalse(dispatcher.dispatch(dummyKeyEvent()))
    assertTrue(calls.isEmpty())

    releaseInner()
    releaseInner()
    assertFalse(dispatcher.hasActiveModalOverlay)
    assertTrue(dispatcher.dispatch(dummyKeyEvent()))
    assertEquals(listOf("screen"), calls)
  }

  @Test
  fun textInputSuppressesScreenHandlersWhileKeepingGlobalHandlersActive() {
    val dispatcher = ShortcutDispatcher()
    val calls = mutableListOf<String>()

    dispatcher.register(scope = ShortcutScope.Global) {
      calls += "global"
      true
    }
    dispatcher.register(scope = ShortcutScope.Screen) {
      calls += "screen"
      true
    }

    assertFalse(dispatcher.isTextInputActive)

    val releaseFieldA = dispatcher.acquireTextInput()
    val releaseFieldB = dispatcher.acquireTextInput()
    assertTrue(dispatcher.isTextInputActive)
    assertTrue(dispatcher.dispatch(dummyKeyEvent()))
    assertEquals(listOf("global"), calls)

    calls.clear()
    releaseFieldA()
    releaseFieldA()
    assertTrue(dispatcher.isTextInputActive)
    assertTrue(dispatcher.dispatch(dummyKeyEvent()))
    assertEquals(listOf("global"), calls)

    calls.clear()
    releaseFieldB()
    releaseFieldB()
    assertFalse(dispatcher.isTextInputActive)
    assertTrue(dispatcher.dispatch(dummyKeyEvent()))
    assertEquals(listOf("screen"), calls)
  }
}
