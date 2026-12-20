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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppCommandControllerTest {

  @Test
  fun handlersAreInvokedInLifoOrderWithFallThrough() {
    val controller = AppCommandController()
    val calls = mutableListOf<String>()

    controller.register { command ->
      calls += "outer:$command"
      command == AppCommand.RefreshFeeds
    }
    controller.register { command ->
      calls += "inner:$command"
      command == AppCommand.GoSearch
    }

    assertTrue(controller.dispatch(AppCommand.GoSearch, CommandSource.Shortcut))
    assertEquals(listOf("inner:GoSearch"), calls)

    calls.clear()
    assertTrue(controller.dispatch(AppCommand.RefreshFeeds, CommandSource.Shortcut))
    assertEquals(listOf("inner:RefreshFeeds", "outer:RefreshFeeds"), calls)

    calls.clear()
    assertFalse(controller.dispatch(AppCommand.GoBookmarks, CommandSource.Shortcut))
    assertEquals(listOf("inner:GoBookmarks", "outer:GoBookmarks"), calls)
  }

  @Test
  fun unregisteredHandlerNoLongerReceivesCommands() {
    val controller = AppCommandController()
    var count = 0
    val handler: (AppCommand) -> Boolean = {
      count++
      true
    }

    controller.register(handler)
    assertTrue(controller.dispatch(AppCommand.AddFeed, CommandSource.Palette))
    assertEquals(1, count)

    controller.unregister(handler)
    assertFalse(controller.dispatch(AppCommand.AddFeed, CommandSource.Palette))
    assertEquals(1, count)
  }

  @Test
  fun menuBarCommandSuppressesMatchingShortcutWithinDedupeWindow() {
    var nowMs = 1_000L
    val controller = AppCommandController(clockMillis = { nowMs })
    val received = mutableListOf<AppCommand>()

    controller.register { command ->
      received += command
      true
    }

    assertTrue(controller.dispatch(AppCommand.OpenCommandPalette, CommandSource.MenuBar))
    assertEquals(listOf<AppCommand>(AppCommand.OpenCommandPalette), received)

    nowMs = 1_050L
    assertTrue(controller.dispatch(AppCommand.OpenCommandPalette, CommandSource.Shortcut))
    assertEquals(listOf<AppCommand>(AppCommand.OpenCommandPalette), received)

    assertTrue(controller.dispatch(AppCommand.GoSearch, CommandSource.Shortcut))
    assertEquals(listOf(AppCommand.OpenCommandPalette, AppCommand.GoSearch), received)

    nowMs = 1_000L + AppCommandController.MENU_BAR_SHORTCUT_DEDUPE_MS
    assertTrue(controller.dispatch(AppCommand.OpenCommandPalette, CommandSource.Shortcut))
    assertEquals(
      listOf(AppCommand.OpenCommandPalette, AppCommand.GoSearch, AppCommand.OpenCommandPalette),
      received,
    )
  }

  @Test
  fun updateMenuStatePublishesUpdatedSnapshot() {
    val controller = AppCommandController()

    controller.updateMenuState {
      it.copy(
        isInMain = true,
        isReaderOpen = true,
        selectedDestination = AppMenuDestination.Bookmarks,
        hasActiveAudio = true,
        isAudioPlaying = true,
        audioTitle = "Episode 42",
      )
    }

    val state = controller.menuState.value
    assertTrue(state.isInMain)
    assertTrue(state.isReaderOpen)
    assertEquals(AppMenuDestination.Bookmarks, state.selectedDestination)
    assertTrue(state.hasActiveAudio)
    assertTrue(state.isAudioPlaying)
    assertEquals("Episode 42", state.audioTitle)
  }
}
