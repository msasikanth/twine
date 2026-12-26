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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.input.key.KeyEvent
import androidx.navigationevent.NavigationEventInput

/**
 * Registers [onKeyEvent] with the window's [ShortcutDispatcher] for as long as this composable is
 * in the composition. No-ops on platforms that do not provide a dispatcher.
 */
@Composable
fun ShortcutHandler(
  enabled: Boolean = true,
  scope: ShortcutScope = ShortcutScope.Screen,
  onKeyEvent: (KeyEvent) -> Boolean,
) {
  val dispatcher = LocalShortcutDispatcher.current ?: return
  val currentEnabled by rememberUpdatedState(enabled)
  val currentOnKeyEvent by rememberUpdatedState(onKeyEvent)

  DisposableEffect(dispatcher, scope) {
    val unregister =
      dispatcher.register(scope = scope) { event ->
        if (currentEnabled) currentOnKeyEvent(event) else false
      }
    onDispose(unregister)
  }
}

@Composable
fun SuppressShortcuts(enabled: Boolean = true) {
  val dispatcher = LocalShortcutDispatcher.current ?: return

  DisposableEffect(dispatcher, enabled) {
    if (!enabled) {
      onDispose {}
    } else {
      val release = dispatcher.acquireModalOverlay()
      onDispose(release)
    }
  }
}

enum class ShortcutScope {
  Global,
  Screen,
}

/**
 * Routes shortcuts from the window rather than from whichever composable currently holds focus.
 *
 * Focus-scoped handlers only fire while their own node is focused, so screens hosted as siblings in
 * the navigation graph never see each other's shortcuts, and any two screens that both request
 * focus race for it. Registration follows composition instead, so a screen keeps its shortcuts for
 * as long as it is on screen.
 */
@Stable
class ShortcutDispatcher {

  private data class Entry(val scope: ShortcutScope, val handler: (KeyEvent) -> Boolean)

  private val handlers = mutableListOf<Entry>()
  private var modalOverlayCount by mutableIntStateOf(0)
  private var textInputCount by mutableIntStateOf(0)

  val hasActiveModalOverlay: Boolean
    get() = modalOverlayCount > 0

  val isTextInputActive: Boolean
    get() = textInputCount > 0

  fun register(
    scope: ShortcutScope = ShortcutScope.Screen,
    handler: (KeyEvent) -> Boolean,
  ): () -> Unit {
    val entry = Entry(scope = scope, handler = handler)
    handlers += entry
    var released = false
    return {
      if (!released) {
        released = true
        handlers.remove(entry)
      }
    }
  }

  fun acquireModalOverlay(): () -> Unit {
    modalOverlayCount++
    var released = false
    return {
      if (!released) {
        released = true
        modalOverlayCount = (modalOverlayCount - 1).coerceAtLeast(0)
      }
    }
  }

  fun acquireTextInput(): () -> Unit {
    textInputCount++
    var released = false
    return {
      if (!released) {
        released = true
        textInputCount = (textInputCount - 1).coerceAtLeast(0)
      }
    }
  }

  /**
   * Handlers are offered the event in reverse registration order, so the most recently composed
   * screen — the detail pane over the list pane — gets first refusal.
   */
  fun dispatch(event: KeyEvent): Boolean {
    if (hasActiveModalOverlay) return false
    val textInputActive = isTextInputActive
    for (index in handlers.indices.reversed()) {
      val entry = handlers[index]
      if (entry.scope == ShortcutScope.Screen && textInputActive) continue
      if (entry.handler.invoke(event)) return true
    }
    return false
  }
}

internal class EscapeKeyNavigationEventInput : NavigationEventInput() {

  fun dispatchBackIfEnabled(): Boolean {
    if (!hasEnabledHandlers) return false
    dispatchOnBackCompleted()
    return true
  }
}

val LocalShortcutDispatcher = staticCompositionLocalOf<ShortcutDispatcher?> { null }
