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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.app.LocalSnackbarHostState
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.data.repository.AppFont
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.SleepTimerOption
import dev.sasikanth.rss.reader.media.ui.MediaPlaybackActions
import dev.sasikanth.rss.reader.media.ui.MediaSeekConfig
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.reader.ReaderContentType
import dev.sasikanth.rss.reader.reader.ReaderEvent
import dev.sasikanth.rss.reader.reader.ReaderPanelContent
import dev.sasikanth.rss.reader.reader.ReaderState
import dev.sasikanth.rss.reader.reader.page.ReaderPageViewModel
import dev.sasikanth.rss.reader.reader.page.ui.ArticleTtsActions
import dev.sasikanth.rss.reader.reader.page.ui.ArticleTtsState
import dev.sasikanth.rss.reader.ui.AppColorScheme
import dev.sasikanth.rss.reader.ui.rememberFloatingBottomBarSharedTransition
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.articleTtsNoContent

@Composable
internal fun ReaderActionsPanelHost(
  settledPost: ResolvedPost,
  settledPageViewModel: ReaderPageViewModel,
  isHeroVisible: Boolean,
  panelContent: ReaderPanelContent,
  appearance: ReaderPanelAppearance,
  mediaState: ReaderMediaState,
  articleTtsVoiceId: Int,
  onWatchVideo: (url: String, isDirect: Boolean) -> Unit,
  onEvent: (ReaderEvent) -> Unit,
  modifier: Modifier = Modifier,
  playYouTubeVideosInApp: Boolean = false,
) {
  val coroutineScope = rememberCoroutineScope()
  val linkHandler = LocalLinkHandler.current
  val snackbarHostState = LocalSnackbarHostState.current
  val noContentLabel = stringResource(Res.string.articleTtsNoContent)

  val settledShowFullArticle by settledPageViewModel.showFullArticle.collectAsStateWithLifecycle()
  val settledResolvedCoverArtUrl by
    settledPageViewModel.resolvedCoverArtUrl.collectAsStateWithLifecycle()

  val customizationsActions =
    remember(onEvent) {
      ReaderCustomizationsActions(
        onFontChange = { font -> onEvent(ReaderEvent.UpdateReaderFont(font)) },
        onThemeVariantChange = { themeVariant ->
          onEvent(ReaderEvent.UpdateThemeVariant(themeVariant))
        },
        onFontScaleFactorChange = { factor -> onEvent(ReaderEvent.UpdateFontScaleFactor(factor)) },
        onFontLineHeightFactorChange = { factor ->
          onEvent(ReaderEvent.UpdateFontLineHeightFactor(factor))
        },
        onFocusReadingChange = { enabled -> onEvent(ReaderEvent.ToggleFocusReading(enabled)) },
      )
    }

  val panelNavigationActions =
    remember(
      settledPost.link,
      settledPageViewModel,
      onWatchVideo,
      onEvent,
      linkHandler,
      coroutineScope,
    ) {
      ReaderPanelNavigationActions(
        onOpenInBrowser = { coroutineScope.launch { linkHandler.openLink(settledPost.link) } },
        onToggleFullArticle = { settledPageViewModel.toggleFullArticle() },
        onWatchVideo = {
          val videoType = settledPageViewModel.contentType as? ReaderContentType.Video
          if (videoType != null) {
            onWatchVideo(videoType.videoUrl, false)
          }
        },
        onOpenSettings = {
          onEvent(ReaderEvent.ShowPanelContent(ReaderPanelContent.Customizations))
        },
        onOpenPlayer = { targetPostId ->
          onEvent(ReaderEvent.ShowPanelContent(ReaderPanelContent.Player(targetPostId)))
        },
        onOpenSleepTimer = { targetPostId, openedFromPlayer ->
          onEvent(
            ReaderEvent.ShowPanelContent(
              ReaderPanelContent.SleepTimer(
                targetPostId = targetPostId,
                openedFromPlayer = openedFromPlayer,
              )
            )
          )
        },
        onCollapsePanel = { onEvent(ReaderEvent.CollapsePanel) },
      )
    }

  val panelPlaybackActions =
    remember(
      mediaState.basePlaybackActions,
      settledPageViewModel,
      articleTtsVoiceId,
      coroutineScope,
      snackbarHostState,
      noContentLabel,
    ) {
      mediaState.basePlaybackActions.copy(
        onPlay = {
          if (settledPageViewModel.contentType is ReaderContentType.Article) {
            if (!settledPageViewModel.playArticleSpeech(articleTtsVoiceId)) {
              coroutineScope.launch { snackbarHostState.showSnackbar(noContentLabel) }
            }
          } else {
            settledPageViewModel.playAudio()
          }
        }
      )
    }

  ReaderActionsPanel(
    modifier = modifier,
    sharedPillTransition =
      rememberFloatingBottomBarSharedTransition(enabled = appearance.isSharedChromeEnabled),
    settledPost = settledPost,
    contentType = settledPageViewModel.contentType,
    resolvedCoverArtUrl = settledResolvedCoverArtUrl,
    isHeroVisible = isHeroVisible,
    isParentThemeDark = appearance.isParentThemeDark,
    isDarkTheme = appearance.isDarkTheme,
    showFullArticle = settledShowFullArticle,
    canLoadFullArticle = settledPageViewModel.canLoadFullArticle,
    panelContent = panelContent,
    playbackState = mediaState.playbackStateFlow,
    ttsState = mediaState.ttsState,
    ttsActions = mediaState.baseTtsActions,
    customizationsState = appearance.customizationsState,
    customizationsActions = customizationsActions,
    navigationActions = panelNavigationActions,
    seekConfig = mediaState.seekConfig,
    playbackActions = panelPlaybackActions,
    overriddenColorScheme = appearance.overriddenDarkColorScheme,
    playYouTubeVideosInApp = playYouTubeVideosInApp,
  )
}

@Composable
internal fun rememberReaderMediaState(
  state: ReaderState,
  playbackStateFlow: StateFlow<PlaybackState>,
  audioCallbacks: ReaderAudioControlCallbacks,
  onEvent: (ReaderEvent) -> Unit,
): ReaderMediaState {
  val seekConfig =
    remember(state.audioSeekForwardDuration, state.audioSeekBackwardDuration) {
      MediaSeekConfig(
        forwardDuration = state.audioSeekForwardDuration,
        backwardDuration = state.audioSeekBackwardDuration,
      )
    }
  val basePlaybackActions =
    remember(audioCallbacks, onEvent) {
      MediaPlaybackActions(
        onPause = audioCallbacks.onPause,
        onResume = audioCallbacks.onResume,
        onStop = audioCallbacks.onStop,
        onSeek = audioCallbacks.onSeek,
        onSeekForward = audioCallbacks.onSeekForward,
        onSeekBackward = audioCallbacks.onSeekBackward,
        onSeekForwardDurationChange = { duration ->
          onEvent(ReaderEvent.UpdateAudioSeekForwardDuration(duration))
        },
        onSeekBackwardDurationChange = { duration ->
          onEvent(ReaderEvent.UpdateAudioSeekBackwardDuration(duration))
        },
        onPlaybackSpeedChange = audioCallbacks.onPlaybackSpeedChange,
        onOpenCurrentlyPlaying = audioCallbacks.onOpenCurrentlyPlaying,
        onSleepTimerOptionSelect = audioCallbacks.onSleepTimerOptionSelect,
        onAdjustSleepTimer = audioCallbacks.onAdjustSleepTimer,
      )
    }
  val ttsState =
    remember(
      state.isArticleTtsSupported,
      state.articleTtsModelState,
      state.articleTtsVoiceId,
      state.articleTtsVoices,
      state.articleTtsEstimatedDownloadBytes,
    ) {
      ArticleTtsState(
        isSupported = state.isArticleTtsSupported,
        modelState = state.articleTtsModelState,
        voiceId = state.articleTtsVoiceId,
        voices = state.articleTtsVoices,
        estimatedDownloadBytes = state.articleTtsEstimatedDownloadBytes,
      )
    }
  val baseTtsActions =
    remember(onEvent) {
      ArticleTtsActions(
        onDownloadModel = { onEvent(ReaderEvent.DownloadArticleTtsModel) },
        onCancelDownload = { onEvent(ReaderEvent.CancelArticleTtsModelDownload) },
        onVoiceChange = { voiceId -> onEvent(ReaderEvent.UpdateArticleTtsVoice(voiceId)) },
      )
    }

  return remember(playbackStateFlow, seekConfig, basePlaybackActions, ttsState, baseTtsActions) {
    ReaderMediaState(
      playbackStateFlow = playbackStateFlow,
      seekConfig = seekConfig,
      basePlaybackActions = basePlaybackActions,
      ttsState = ttsState,
      baseTtsActions = baseTtsActions,
    )
  }
}

@Immutable
internal data class ReaderAudioControlCallbacks(
  val onPause: () -> Unit,
  val onResume: () -> Unit,
  val onStop: () -> Unit,
  val onSeek: (Long) -> Unit,
  val onSeekForward: () -> Unit,
  val onSeekBackward: () -> Unit,
  val onPlaybackSpeedChange: (Float) -> Unit,
  val onOpenCurrentlyPlaying: () -> Unit,
  val onSleepTimerOptionSelect: (SleepTimerOption) -> Unit,
  val onAdjustSleepTimer: (Long) -> Unit,
)

@Immutable
internal data class ReaderMediaState(
  val playbackStateFlow: StateFlow<PlaybackState>,
  val seekConfig: MediaSeekConfig,
  val basePlaybackActions: MediaPlaybackActions,
  val ttsState: ArticleTtsState,
  val baseTtsActions: ArticleTtsActions,
)

@Immutable
internal data class ReaderPanelAppearance(
  val isParentThemeDark: Boolean,
  val isDarkTheme: Boolean,
  val isSharedChromeEnabled: Boolean,
  val overriddenDarkColorScheme: AppColorScheme?,
  val customizationsState: ReaderCustomizationsState,
)

@Immutable
internal data class ReaderCustomizationsState(
  val selectedFont: AppFont?,
  val appFont: AppFont,
  val selectedThemeVariant: ThemeVariant,
  val fontScaleFactor: Float,
  val fontLineHeightFactor: Float,
  val focusReadingEnabled: Boolean,
  val isSubscribed: Boolean,
)

@Immutable
internal data class ReaderCustomizationsActions(
  val onFontChange: (AppFont?) -> Unit,
  val onThemeVariantChange: (ThemeVariant) -> Unit,
  val onFontScaleFactorChange: (Float) -> Unit,
  val onFontLineHeightFactorChange: (Float) -> Unit,
  val onFocusReadingChange: (Boolean) -> Unit,
)

@Immutable
internal data class ReaderPanelNavigationActions(
  val onOpenInBrowser: () -> Unit,
  val onToggleFullArticle: () -> Unit,
  val onWatchVideo: () -> Unit,
  val onOpenSettings: () -> Unit,
  val onOpenPlayer: (targetPostId: String) -> Unit,
  val onOpenSleepTimer: (targetPostId: String, openedFromPlayer: Boolean) -> Unit,
  val onCollapsePanel: () -> Unit,
)
