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

package dev.sasikanth.rss.reader.reader.ui

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalWindowInfo
import dev.sasikanth.rss.reader.commands.AppCommand
import dev.sasikanth.rss.reader.commands.CommandHandler
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.reader.ReaderContentType
import dev.sasikanth.rss.reader.reader.ReaderEvent
import dev.sasikanth.rss.reader.reader.ReaderPanelContent
import dev.sasikanth.rss.reader.reader.page.ReaderPageViewModel
import dev.sasikanth.rss.reader.reader.page.ui.ReaderPageAnnotationsContext
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.utils.LocalShortcutDispatcher
import dev.sasikanth.rss.reader.utils.ShortcutHandler
import dev.sasikanth.rss.reader.utils.ShortcutScope
import dev.sasikanth.rss.reader.utils.hasAnyShortcutModifierPressed
import dev.sasikanth.rss.reader.utils.jumpScrollPage
import dev.sasikanth.rss.reader.utils.matchesPrimaryShortcut
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun ReaderShortcutsHandler(
  shortcutsEnabled: Boolean,
  isFindOpen: Boolean,
  panelContent: ReaderPanelContent,
  hasActivePlayback: () -> Boolean,
  actions: ReaderShortcutActions,
) {
  CommandHandler { command ->
    when (command) {
      AppCommand.ReaderNextPost -> {
        actions.onNextPost()
        true
      }
      AppCommand.ReaderPreviousPost -> {
        actions.onPreviousPost()
        true
      }
      AppCommand.ReaderToggleBookmark -> actions.onToggleBookmark()
      AppCommand.ReaderToggleRead -> actions.onToggleRead()
      AppCommand.ReaderOpenInBrowser -> actions.onOpenInBrowser()
      AppCommand.ReaderToggleSettings -> actions.onToggleSettings()
      AppCommand.ReaderToggleFullArticle -> actions.onToggleFullArticle()
      AppCommand.ReaderFindInArticle -> actions.onOpenFind()
      else -> false
    }
  }

  var armedShortcutKey by remember { mutableStateOf<Key?>(null) }
  val shortcutDispatcher = LocalShortcutDispatcher.current
  val isWindowFocused = LocalWindowInfo.current.isWindowFocused

  LaunchedEffect(
    shortcutsEnabled,
    isWindowFocused,
    shortcutDispatcher?.hasActiveModalOverlay,
    shortcutDispatcher?.isTextInputActive,
  ) {
    if (
      !shortcutsEnabled ||
        !isWindowFocused ||
        shortcutDispatcher?.hasActiveModalOverlay == true ||
        shortcutDispatcher?.isTextInputActive == true
    ) {
      armedShortcutKey = null
    }
  }

  ShortcutHandler(enabled = shortcutsEnabled && isFindOpen, scope = ShortcutScope.Global) { event ->
    when {
      event.type == KeyEventType.KeyDown &&
        event.key == Key.Escape &&
        !event.hasAnyShortcutModifierPressed -> {
        actions.onCloseFind()
        true
      }
      event.matchesPrimaryShortcut(Key.G, requireShift = false) -> {
        actions.onStepFindMatch(1)
        true
      }
      event.matchesPrimaryShortcut(Key.G, requireShift = true) -> {
        actions.onStepFindMatch(-1)
        true
      }
      else -> false
    }
  }

  ShortcutHandler(enabled = shortcutsEnabled) { event ->
    if (event.type == KeyEventType.KeyUp) {
      if (armedShortcutKey == event.key) {
        armedShortcutKey = null
      }
      return@ShortcutHandler false
    }
    if (event.type != KeyEventType.KeyDown || event.hasAnyShortcutModifierPressed) {
      return@ShortcutHandler false
    }
    if (armedShortcutKey == event.key) return@ShortcutHandler true

    val handled =
      when (panelContent) {
        ReaderPanelContent.Customizations ->
          when (event.key) {
            Key.S -> actions.onToggleSettings()
            else -> false
          }
        is ReaderPanelContent.Player ->
          when (event.key) {
            Key.Spacebar -> actions.onToggleAudioPlayback()
            Key.LeftBracket -> actions.onSeekBackward()
            Key.RightBracket -> actions.onSeekForward()
            else -> false
          }
        is ReaderPanelContent.SleepTimer -> false
        ReaderPanelContent.Actions ->
          when (event.key) {
            Key.DirectionRight -> {
              actions.onNextPost()
              true
            }
            Key.DirectionLeft -> {
              actions.onPreviousPost()
              true
            }
            Key.B -> actions.onToggleBookmark()
            Key.U -> actions.onToggleRead()
            Key.V -> actions.onOpenInBrowser()
            Key.S -> actions.onToggleSettings()
            Key.F -> actions.onToggleFullArticle()
            Key.H -> actions.onHighlightSelection(false)
            Key.N -> actions.onHighlightSelection(true)
            Key.PageDown -> actions.onScrollArticle(true)
            Key.PageUp -> actions.onScrollArticle(false)
            Key.Spacebar ->
              if (event.isShiftPressed) {
                actions.onScrollArticle(false)
              } else {
                actions.onToggleAudioPlayback() || actions.onScrollArticle(true)
              }
            Key.LeftBracket -> actions.onSeekBackward()
            Key.RightBracket -> actions.onSeekForward()
            else -> false
          }
      }

    if (
      handled &&
        (event.key == Key.B ||
          event.key == Key.U ||
          event.key == Key.V ||
          event.key == Key.S ||
          event.key == Key.F ||
          (event.key == Key.Spacebar && hasActivePlayback() && !event.isShiftPressed))
    ) {
      armedShortcutKey = event.key
    }

    return@ShortcutHandler handled
  }
}

@Composable
internal fun rememberReaderShortcutActions(
  settledPost: ResolvedPost?,
  settledPageViewModel: ReaderPageViewModel?,
  settledAnnotationsContext: ReaderPageAnnotationsContext?,
  panelContent: ReaderPanelContent,
  lastUsedHighlightColor: HighlightColor,
  pagerState: PagerState,
  pageRegistry: ReaderPageRegistry,
  findState: ReaderFindState,
  playbackStateFlow: StateFlow<PlaybackState>,
  audioCallbacks: ReaderAudioControlCallbacks,
  onEvent: (ReaderEvent) -> Unit,
): ReaderShortcutActions {
  val coroutineScope = rememberCoroutineScope()
  val linkHandler = LocalLinkHandler.current
  val isEInkMode = LocalEInkMode.current.enabled

  return remember(
    settledPost,
    settledPageViewModel,
    settledAnnotationsContext,
    panelContent,
    lastUsedHighlightColor,
    pagerState,
    pageRegistry,
    findState,
    playbackStateFlow,
    audioCallbacks,
    onEvent,
    linkHandler,
    coroutineScope,
    isEInkMode,
  ) {
    ReaderShortcutActions(
      onNextPost = {
        coroutineScope.launch {
          val next =
            (pagerState.currentPage + 1).coerceAtMost((pagerState.pageCount - 1).coerceAtLeast(0))
          if (isEInkMode) {
            pagerState.scrollToPage(next)
          } else {
            pagerState.animateScrollToPage(next)
          }
        }
      },
      onPreviousPost = {
        coroutineScope.launch {
          val prev = (pagerState.currentPage - 1).coerceAtLeast(0)
          if (isEInkMode) {
            pagerState.scrollToPage(prev)
          } else {
            pagerState.animateScrollToPage(prev)
          }
        }
      },
      onToggleBookmark = {
        if (settledPost != null) {
          onEvent(
            ReaderEvent.TogglePostBookmark(
              postId = settledPost.id,
              currentBookmarkStatus = settledPost.bookmarked,
            )
          )
          true
        } else {
          false
        }
      },
      onToggleRead = {
        if (settledPost != null) {
          if (settledPageViewModel?.contentType is ReaderContentType.Podcast) {
            onEvent(
              ReaderEvent.TogglePostReadStatus(
                postId = settledPost.id,
                currentReadStatus = settledPost.read,
              )
            )
          } else {
            onEvent(ReaderEvent.OnMarkAsUnread(postId = settledPost.id))
          }
          true
        } else {
          false
        }
      },
      onOpenInBrowser = {
        if (settledPost != null) {
          coroutineScope.launch { linkHandler.openLink(settledPost.link) }
          true
        } else {
          false
        }
      },
      onToggleSettings = {
        val nextPanel =
          if (panelContent == ReaderPanelContent.Customizations) {
            ReaderPanelContent.Actions
          } else {
            ReaderPanelContent.Customizations
          }
        onEvent(ReaderEvent.ShowPanelContent(nextPanel))
        true
      },
      onToggleFullArticle = {
        if (settledPageViewModel != null) {
          settledPageViewModel.toggleFullArticle()
          true
        } else {
          false
        }
      },
      onOpenFind = findState::open,
      onCloseFind = findState::close,
      onStepFindMatch = findState::stepMatch,
      onScrollArticle = { forward ->
        val listState = settledPost?.id?.let { pageRegistry.scrollStateFor(it) }
        if (listState != null) {
          if (isEInkMode) {
            coroutineScope.launch { listState.jumpScrollPage(forward = forward) }
          } else {
            val viewportHeight =
              (listState.layoutInfo.viewportEndOffset - listState.layoutInfo.viewportStartOffset)
                .toFloat()
            val delta = viewportHeight * 0.85f * (if (forward) 1f else -1f)
            if (delta != 0f) {
              coroutineScope.launch { listState.animateScrollBy(delta) }
            }
          }
          true
        } else {
          false
        }
      },
      onToggleAudioPlayback = {
        val playback = playbackStateFlow.value
        when {
          settledPost != null &&
            settledPageViewModel != null &&
            settledPageViewModel.contentType is ReaderContentType.Podcast &&
            settledPageViewModel.audioPlayer.isAvailable -> {
            if (playback.playingPostId == settledPost.id) {
              if (playback.isPlaying || playback.buffering) {
                audioCallbacks.onPause()
              } else {
                audioCallbacks.onResume()
              }
            } else {
              settledPageViewModel.playAudio()
            }
            true
          }
          playback.playingPostId != null -> {
            if (playback.isPlaying || playback.buffering) {
              audioCallbacks.onPause()
            } else {
              audioCallbacks.onResume()
            }
            true
          }
          else -> false
        }
      },
      onSeekBackward = {
        if (playbackStateFlow.value.playingPostId != null) {
          audioCallbacks.onSeekBackward()
          true
        } else {
          false
        }
      },
      onSeekForward = {
        if (playbackStateFlow.value.playingPostId != null) {
          audioCallbacks.onSeekForward()
          true
        } else {
          false
        }
      },
      onHighlightSelection = { openNote ->
        settledAnnotationsContext?.let { ctx ->
          if (ctx.hasActiveSelection()) {
            ctx.triggerHighlightFromSelection(lastUsedHighlightColor, openNote)
          } else {
            false
          }
        } ?: false
      },
    )
  }
}

@Immutable
internal data class ReaderShortcutActions(
  val onNextPost: () -> Unit,
  val onPreviousPost: () -> Unit,
  val onToggleBookmark: () -> Boolean,
  val onToggleRead: () -> Boolean,
  val onOpenInBrowser: () -> Boolean,
  val onToggleSettings: () -> Boolean,
  val onToggleFullArticle: () -> Boolean,
  val onOpenFind: () -> Boolean,
  val onCloseFind: () -> Unit,
  val onStepFindMatch: (Int) -> Unit,
  val onScrollArticle: (Boolean) -> Boolean,
  val onToggleAudioPlayback: () -> Boolean,
  val onSeekBackward: () -> Boolean,
  val onSeekForward: () -> Boolean,
  val onHighlightSelection: (Boolean) -> Boolean,
)
