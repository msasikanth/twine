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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import dev.sasikanth.rss.reader.commands.AppCommand
import dev.sasikanth.rss.reader.commands.AppCommandController
import dev.sasikanth.rss.reader.commands.CommandHandler
import dev.sasikanth.rss.reader.commands.CommandSource
import dev.sasikanth.rss.reader.commands.MainCommandBridge
import dev.sasikanth.rss.reader.commands.toMenuDestination
import dev.sasikanth.rss.reader.main.ui.MainDestination
import dev.sasikanth.rss.reader.media.AudioPlayer
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen
import dev.sasikanth.rss.reader.utils.EscapeKeyNavigationEventInput
import dev.sasikanth.rss.reader.utils.ShortcutDispatcher
import dev.sasikanth.rss.reader.utils.ShortcutHandler
import dev.sasikanth.rss.reader.utils.ShortcutScope
import dev.sasikanth.rss.reader.utils.hasAnyShortcutModifierPressed
import dev.sasikanth.rss.reader.utils.isPrimaryShortcutModifierPressed

@Composable
internal fun rememberAppCommandOverlayState(
  isInMain: Boolean,
  onCommandPaletteOpenChange: (Boolean) -> Unit,
): AppCommandOverlayState {
  val state = remember { AppCommandOverlayState() }
  val currentOnCommandPaletteOpenChange by rememberUpdatedState(onCommandPaletteOpenChange)

  LaunchedEffect(isInMain) {
    if (!isInMain) {
      state.isCommandPaletteOpen = false
      state.showKeyboardShortcuts = false
    }
  }

  LaunchedEffect(state.isCommandPaletteOpen) {
    currentOnCommandPaletteOpenChange(state.isCommandPaletteOpen)
  }

  return state
}

@Composable
internal fun AppCommandAndShortcutsEffect(
  isInMain: Boolean,
  isSideNavigationExpanded: Boolean,
  showReaderView: Boolean,
  adaptiveLayout: AppAdaptivePaneLayoutState,
  audioPlayer: AudioPlayer,
  commandController: AppCommandController,
  shortcutDispatcher: ShortcutDispatcher,
  overlayState: AppCommandOverlayState,
  foldablePaneHostState: FoldablePaneHostState,
  mainCommandBridge: MainCommandBridge,
  actions: AppCommandActions,
) {
  val playbackState by audioPlayer.playbackState.collectAsStateWithLifecycle()
  val isSideNavigationAvailable =
    adaptiveLayout.hasInlineNavigation || adaptiveLayout.hasFloatingDrawerDeck
  val isSideNavigationCurrentlyExpanded =
    if (adaptiveLayout.hasInlineNavigation) {
      isSideNavigationExpanded
    } else {
      foldablePaneHostState.isDrawerOpen
    }

  LaunchedEffect(
    isInMain,
    adaptiveLayout.hasReaderOnBackStack,
    isSideNavigationAvailable,
    isSideNavigationCurrentlyExpanded,
    mainCommandBridge.activeDestination,
    playbackState.playingPostId,
    playbackState.isPlaying,
    playbackState.buffering,
    playbackState.title,
    overlayState.isCommandPaletteOpen,
  ) {
    commandController.updateMenuState {
      it.copy(
        isInMain = isInMain,
        isReaderOpen = adaptiveLayout.hasReaderOnBackStack,
        isSideNavigationAvailable = isSideNavigationAvailable,
        isSideNavigationExpanded = isSideNavigationCurrentlyExpanded,
        selectedDestination =
          if (isInMain) mainCommandBridge.activeDestination.toMenuDestination() else null,
        hasActiveAudio = playbackState.playingPostId != null,
        isAudioPlaying = playbackState.isPlaying || playbackState.buffering,
        audioTitle = playbackState.title,
        isCommandPaletteOpen = overlayState.isCommandPaletteOpen,
      )
    }
  }

  CommandHandler(enabled = isInMain) { command ->
    when (command) {
      AppCommand.OpenCommandPalette -> {
        overlayState.showKeyboardShortcuts = false
        overlayState.isCommandPaletteOpen = !overlayState.isCommandPaletteOpen
        true
      }
      AppCommand.ShowKeyboardShortcuts -> {
        overlayState.isCommandPaletteOpen = false
        overlayState.showKeyboardShortcuts = true
        true
      }
      AppCommand.GoHome -> {
        actions.navigateToMainDestination(MainDestination.Home, true)
        true
      }
      AppCommand.GoSearch -> {
        actions.navigateToMainDestination(MainDestination.Search, false)
        true
      }
      AppCommand.GoDiscovery -> {
        actions.navigateToMainDestination(MainDestination.Discovery, false)
        true
      }
      AppCommand.GoBookmarks -> {
        actions.navigateToMainDestination(MainDestination.Bookmarks, false)
        true
      }
      AppCommand.GoHighlights -> {
        actions.navigateToMainDestination(MainDestination.Highlights, false)
        true
      }
      AppCommand.GoDownloads -> {
        actions.navigateToMainDestination(MainDestination.Downloads, false)
        true
      }
      AppCommand.GoInsights -> {
        actions.navigateToMainDestination(MainDestination.Insights, false)
        true
      }
      AppCommand.GoSettings -> {
        actions.navigateToMainDestination(MainDestination.Settings, false)
        true
      }
      AppCommand.OpenFeedHealth -> {
        actions.openRootScreen(Screen.FeedHealth)
        true
      }
      AppCommand.OpenBlockedWords -> {
        actions.openRootScreen(Screen.BlockedWords())
        true
      }
      AppCommand.AddFeed -> {
        actions.openRootScreen(Screen.AddFeed)
        true
      }
      AppCommand.RefreshFeeds -> {
        actions.refreshFeeds()
        true
      }
      AppCommand.ToggleSidebar -> {
        when {
          adaptiveLayout.hasInlineNavigation -> {
            actions.toggleInlineSideNavigation()
            true
          }
          adaptiveLayout.hasFloatingDrawerDeck -> {
            foldablePaneHostState.isDrawerOpen = !foldablePaneHostState.isDrawerOpen
            true
          }
          else -> false
        }
      }
      AppCommand.CycleThemeMode -> {
        actions.cycleThemeMode()
        true
      }
      AppCommand.ToggleEInkMode -> {
        actions.toggleEInkMode()
        true
      }
      AppCommand.ToggleFocusReading -> {
        actions.toggleFocusReading()
        true
      }
      AppCommand.ToggleAudioPlayback -> {
        val state = audioPlayer.playbackState.value
        if (state.playingPostId == null) {
          false
        } else {
          if (state.isPlaying || state.buffering) {
            audioPlayer.pause()
          } else {
            audioPlayer.resume()
          }
          true
        }
      }
      AppCommand.SeekAudioBackward -> {
        if (audioPlayer.playbackState.value.playingPostId == null) {
          false
        } else {
          actions.seekAudio(false)
          true
        }
      }
      AppCommand.SeekAudioForward -> {
        if (audioPlayer.playbackState.value.playingPostId == null) {
          false
        } else {
          actions.seekAudio(true)
          true
        }
      }
      AppCommand.OpenCurrentlyPlaying -> {
        if (audioPlayer.playbackState.value.playingPostId == null) {
          false
        } else {
          overlayState.isCommandPaletteOpen = false
          actions.openCurrentlyPlaying()
          true
        }
      }
      is AppCommand.OpenUnreadPost -> {
        overlayState.isCommandPaletteOpen = false
        overlayState.showKeyboardShortcuts = false
        foldablePaneHostState.isDrawerOpen = false
        foldablePaneHostState.isAutoSelectedReader = false
        foldablePaneHostState.isAutoSelectedSettingsDetail = false
        actions.collapseReaderPane()
        if (showReaderView) {
          if (foldablePaneHostState.selectedDestination != MainDestination.Home) {
            foldablePaneHostState.selectedDestination = MainDestination.Home
            mainCommandBridge.requestDestination(
              destination = MainDestination.Home,
              resetHomeSource = true,
              preserveDetail = true,
            )
          }
          actions.navigateToReader(
            ReaderScreenArgs(
              postIndex = command.postIndex,
              postId = command.postId,
              fromScreen = FromScreen.UnreadWidget,
            )
          )
        } else {
          actions.openPostInBrowser(command.postId)
        }
        true
      }
      AppCommand.StopAudio -> {
        if (audioPlayer.playbackState.value.playingPostId == null) {
          false
        } else {
          audioPlayer.stop()
          true
        }
      }
      AppCommand.ReaderNextPost,
      AppCommand.ReaderPreviousPost,
      AppCommand.ReaderToggleBookmark,
      AppCommand.ReaderToggleRead,
      AppCommand.ReaderOpenInBrowser,
      AppCommand.ReaderToggleSettings,
      AppCommand.ReaderToggleFullArticle,
      AppCommand.ReaderFindInArticle -> false
    }
  }

  var armedGlobalShortcutKey by remember { mutableStateOf<Key?>(null) }
  val isWindowFocused = LocalWindowInfo.current.isWindowFocused

  LaunchedEffect(shortcutDispatcher.hasActiveModalOverlay, isWindowFocused) {
    if (shortcutDispatcher.hasActiveModalOverlay || !isWindowFocused) {
      armedGlobalShortcutKey = null
    }
  }

  ShortcutHandler(enabled = isInMain, scope = ShortcutScope.Global) { event ->
    if (event.type == KeyEventType.KeyUp) {
      if (armedGlobalShortcutKey == event.key) {
        armedGlobalShortcutKey = null
      }
      return@ShortcutHandler false
    }
    if (event.type != KeyEventType.KeyDown || !event.isPrimaryShortcutModifierPressed) {
      return@ShortcutHandler false
    }
    if (armedGlobalShortcutKey == event.key) return@ShortcutHandler true

    val command =
      if (event.key == Key.F) {
        if (event.isShiftPressed) AppCommand.GoSearch else AppCommand.ReaderFindInArticle
      } else
        if (!event.isShiftPressed) {
          when (event.key) {
            Key.K -> AppCommand.OpenCommandPalette
            Key.R -> AppCommand.RefreshFeeds
            Key.N -> AppCommand.AddFeed
            Key.Comma -> AppCommand.GoSettings
            Key.Slash -> AppCommand.ShowKeyboardShortcuts
            Key.Backslash -> AppCommand.ToggleSidebar
            Key.One -> AppCommand.GoHome
            Key.Two -> AppCommand.GoDiscovery
            Key.Three -> AppCommand.GoBookmarks
            Key.Four -> AppCommand.GoDownloads
            Key.Five -> AppCommand.GoInsights
            else -> null
          }
        } else {
          null
        } ?: return@ShortcutHandler false

    armedGlobalShortcutKey = event.key
    commandController.dispatch(command, CommandSource.Shortcut)
  }
}

@Composable
internal fun rememberRootShortcutModifier(
  hasWindowShortcutDispatcher: Boolean,
  shortcutDispatcher: ShortcutDispatcher,
  isTwoPane: Boolean,
  navigator: AppNavigator,
): Modifier {
  if (hasWindowShortcutDispatcher) return Modifier

  val navigationEventDispatcher =
    LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
  val escapeBackInput = remember { EscapeKeyNavigationEventInput() }
  DisposableEffect(navigationEventDispatcher, escapeBackInput) {
    navigationEventDispatcher?.addInput(escapeBackInput)
    onDispose { navigationEventDispatcher?.removeInput(escapeBackInput) }
  }
  val currentIsTwoPane by rememberUpdatedState(isTwoPane)
  return Modifier.onKeyEvent { event ->
    if (shortcutDispatcher.dispatch(event)) {
      true
    } else if (
      event.type == KeyEventType.KeyDown &&
        event.key == Key.Escape &&
        !event.hasAnyShortcutModifierPressed
    ) {
      if (escapeBackInput.dispatchBackIfEnabled()) {
        true
      } else if (currentIsTwoPane && navigator.backStack.lastOrNull() is Screen.Reader) {
        navigator.goBack()
        true
      } else {
        false
      }
    } else {
      false
    }
  }
}

@Stable
internal class AppCommandOverlayState {
  var isCommandPaletteOpen by mutableStateOf(false)
  var showKeyboardShortcuts by mutableStateOf(false)
}

@Immutable
internal data class AppCommandActions(
  val navigateToMainDestination: (MainDestination, Boolean) -> Unit,
  val openRootScreen: (Screen) -> Unit,
  val refreshFeeds: () -> Unit,
  val toggleInlineSideNavigation: () -> Unit,
  val collapseReaderPane: () -> Unit,
  val cycleThemeMode: () -> Unit,
  val toggleEInkMode: () -> Unit,
  val toggleFocusReading: () -> Unit,
  val seekAudio: (forward: Boolean) -> Unit,
  val openCurrentlyPlaying: () -> Unit,
  val navigateToReader: (ReaderScreenArgs) -> Unit,
  val openPostInBrowser: (postId: String) -> Unit,
)
