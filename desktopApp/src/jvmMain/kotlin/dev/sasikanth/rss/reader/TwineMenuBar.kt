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

package dev.sasikanth.rss.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.MenuBar
import dev.sasikanth.rss.reader.commands.AppCommand
import dev.sasikanth.rss.reader.commands.AppCommandController
import dev.sasikanth.rss.reader.commands.CommandSource
import dev.sasikanth.rss.reader.commands.rememberAppMenuBarStrings

@Composable
internal fun FrameWindowScope.TwineMenuBar(commandController: AppCommandController) {
  val menuState by commandController.menuState.collectAsState()
  val strings = rememberAppMenuBarStrings()
  val isMain = menuState.isInMain

  val dispatch: (AppCommand) -> Unit = { command ->
    commandController.dispatch(command, CommandSource.MenuBar)
  }

  MenuBar {
    Menu(text = strings.fileMenu) {
      Item(
        text = strings.commandPalette,
        enabled = isMain,
        shortcut = KeyShortcut(Key.K, meta = true),
        onClick = { dispatch(AppCommand.OpenCommandPalette) },
      )
      Separator()
      Item(
        text = strings.addFeed,
        enabled = isMain,
        shortcut = KeyShortcut(Key.N, meta = true),
        onClick = { dispatch(AppCommand.AddFeed) },
      )
      Item(
        text = strings.refreshFeeds,
        enabled = isMain,
        shortcut = KeyShortcut(Key.R, meta = true),
        onClick = { dispatch(AppCommand.RefreshFeeds) },
      )
      Separator()
      Item(
        text = strings.settings,
        enabled = isMain,
        shortcut = KeyShortcut(Key.Comma, meta = true),
        onClick = { dispatch(AppCommand.GoSettings) },
      )
    }

    Menu(text = strings.goMenu) {
      Item(
        text = strings.home,
        enabled = isMain,
        shortcut = KeyShortcut(Key.One, meta = true),
        onClick = { dispatch(AppCommand.GoHome) },
      )
      Item(
        text = strings.search,
        enabled = isMain,
        shortcut = KeyShortcut(Key.F, meta = true),
        onClick = { dispatch(AppCommand.GoSearch) },
      )
      Item(
        text = strings.discovery,
        enabled = isMain,
        shortcut = KeyShortcut(Key.Two, meta = true),
        onClick = { dispatch(AppCommand.GoDiscovery) },
      )
      Item(
        text = strings.bookmarks,
        enabled = isMain,
        shortcut = KeyShortcut(Key.Three, meta = true),
        onClick = { dispatch(AppCommand.GoBookmarks) },
      )
      Item(
        text = strings.downloads,
        enabled = isMain,
        shortcut = KeyShortcut(Key.Four, meta = true),
        onClick = { dispatch(AppCommand.GoDownloads) },
      )
      Item(
        text = strings.insights,
        enabled = isMain,
        shortcut = KeyShortcut(Key.Five, meta = true),
        onClick = { dispatch(AppCommand.GoInsights) },
      )
      Separator()
      Item(
        text = strings.feedHealth,
        enabled = isMain,
        onClick = { dispatch(AppCommand.OpenFeedHealth) },
      )
      Item(
        text = strings.blockedWords,
        enabled = isMain,
        onClick = { dispatch(AppCommand.OpenBlockedWords) },
      )
    }

    Menu(text = strings.viewMenu) {
      Item(
        text = if (menuState.isSideNavigationExpanded) strings.hideSidebar else strings.showSidebar,
        enabled = isMain && menuState.isSideNavigationAvailable,
        shortcut = KeyShortcut(Key.Backslash, meta = true),
        onClick = { dispatch(AppCommand.ToggleSidebar) },
      )
      Item(
        text = strings.cycleTheme,
        enabled = isMain,
        onClick = { dispatch(AppCommand.CycleThemeMode) },
      )
    }

    Menu(text = strings.articleMenu) {
      Item(
        text = strings.nextArticle,
        enabled = menuState.isReaderOpen,
        onClick = { dispatch(AppCommand.ReaderNextPost) },
      )
      Item(
        text = strings.previousArticle,
        enabled = menuState.isReaderOpen,
        onClick = { dispatch(AppCommand.ReaderPreviousPost) },
      )
      Separator()
      Item(
        text = strings.toggleBookmark,
        enabled = menuState.isReaderOpen,
        onClick = { dispatch(AppCommand.ReaderToggleBookmark) },
      )
      Item(
        text = strings.toggleReadStatus,
        enabled = menuState.isReaderOpen,
        onClick = { dispatch(AppCommand.ReaderToggleRead) },
      )
      Item(
        text = strings.openInBrowser,
        enabled = menuState.isReaderOpen,
        onClick = { dispatch(AppCommand.ReaderOpenInBrowser) },
      )
      Item(
        text = strings.readerSettings,
        enabled = menuState.isReaderOpen,
        onClick = { dispatch(AppCommand.ReaderToggleSettings) },
      )
    }

    Menu(text = strings.playbackMenu) {
      Item(
        text = if (menuState.isAudioPlaying) strings.pause else strings.play,
        enabled = menuState.hasActiveAudio,
        onClick = { dispatch(AppCommand.ToggleAudioPlayback) },
      )
      Item(
        text = strings.seekBackward,
        enabled = menuState.hasActiveAudio,
        onClick = { dispatch(AppCommand.SeekAudioBackward) },
      )
      Item(
        text = strings.seekForward,
        enabled = menuState.hasActiveAudio,
        onClick = { dispatch(AppCommand.SeekAudioForward) },
      )
      Item(
        text = strings.openPlayingEpisode,
        enabled = menuState.hasActiveAudio,
        onClick = { dispatch(AppCommand.OpenCurrentlyPlaying) },
      )
      Separator()
      Item(
        text = strings.stop,
        enabled = menuState.hasActiveAudio,
        onClick = { dispatch(AppCommand.StopAudio) },
      )
    }

    Menu(text = strings.helpMenu) {
      Item(
        text = strings.keyboardShortcuts,
        enabled = isMain,
        shortcut = KeyShortcut(Key.Slash, meta = true),
        onClick = { dispatch(AppCommand.ShowKeyboardShortcuts) },
      )
    }
  }
}
