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

package dev.sasikanth.rss.reader.commands

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

@Composable
fun CommandHandler(enabled: Boolean = true, onCommand: (AppCommand) -> Boolean) {
  val controller = LocalAppCommandController.current ?: return
  val currentOnCommand by rememberUpdatedState(onCommand)

  DisposableEffect(controller, enabled) {
    val handler: (AppCommand) -> Boolean = { command ->
      if (enabled) currentOnCommand(command) else false
    }
    controller.register(handler)
    onDispose { controller.unregister(handler) }
  }
}

@Stable
class AppCommandController(
  private val clockMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() }
) {
  private val handlers = mutableListOf<(AppCommand) -> Boolean>()
  private var lastMenuBarCommand: AppCommand? = null
  private var lastMenuBarDispatchedAtMs: Long = Long.MIN_VALUE

  private val _menuState = MutableStateFlow(AppMenuState())
  val menuState: StateFlow<AppMenuState> = _menuState.asStateFlow()

  fun register(handler: (AppCommand) -> Boolean) {
    handlers += handler
  }

  fun unregister(handler: (AppCommand) -> Boolean) {
    handlers -= handler
  }

  fun updateMenuState(transform: (AppMenuState) -> AppMenuState) {
    _menuState.update(transform)
  }

  fun dispatch(command: AppCommand, source: CommandSource = CommandSource.Shortcut): Boolean {
    val now = clockMillis()
    if (source == CommandSource.MenuBar) {
      lastMenuBarCommand = command
      lastMenuBarDispatchedAtMs = now
    } else if (source == CommandSource.Shortcut) {
      val elapsed = now - lastMenuBarDispatchedAtMs
      if (command == lastMenuBarCommand && elapsed in 0L until MENU_BAR_SHORTCUT_DEDUPE_MS) {
        return true
      }
    }

    for (index in handlers.indices.reversed()) {
      if (handlers[index].invoke(command)) return true
    }
    return false
  }

  companion object {
    internal const val MENU_BAR_SHORTCUT_DEDUPE_MS = 150L
  }
}

val LocalAppCommandController = staticCompositionLocalOf<AppCommandController?> { null }
