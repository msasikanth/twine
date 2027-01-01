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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.app.LocalFloatingPaneBottomBarPadding
import dev.sasikanth.rss.reader.app.LocalIsFloatingPane
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.SleepTimerOption
import dev.sasikanth.rss.reader.media.ui.MediaPlaybackActions
import dev.sasikanth.rss.reader.media.ui.MediaSeekConfig
import dev.sasikanth.rss.reader.reader.ReaderContentType
import dev.sasikanth.rss.reader.reader.ReaderPanelContent
import dev.sasikanth.rss.reader.reader.page.ui.ArticleTtsActions
import dev.sasikanth.rss.reader.reader.page.ui.ArticleTtsState
import dev.sasikanth.rss.reader.reader.page.ui.ArticleTtsVoiceMenuButton
import dev.sasikanth.rss.reader.reader.page.ui.MediaControls
import dev.sasikanth.rss.reader.reader.page.ui.ReaderSleepTimerContent
import dev.sasikanth.rss.reader.reader.page.ui.canPlayYouTubeInline
import dev.sasikanth.rss.reader.reader.page.ui.toSleepTimerUiState
import dev.sasikanth.rss.reader.reader.resolvePostListImageUrl
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.Stop
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppColorScheme
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingBottomBarSharedTransition
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalAppColorScheme
import dev.sasikanth.rss.reader.ui.LocalAppFont
import dev.sasikanth.rss.reader.ui.LocalDynamicColorState
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.LocalIsDarkTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.TranslucentStyle
import dev.sasikanth.rss.reader.ui.TranslucentStyles
import dev.sasikanth.rss.reader.ui.eInkPressIndication
import dev.sasikanth.rss.reader.ui.floatingBorderInnerShadow
import dev.sasikanth.rss.reader.ui.floatingBorderOuterShadow
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.ui.floatingSurfaceDropShadow
import dev.sasikanth.rss.reader.ui.horizontalStepTransform
import dev.sasikanth.rss.reader.ui.toFontFamily
import dev.sasikanth.rss.reader.ui.twineSoftPressIndication
import dev.sasikanth.rss.reader.ui.typography
import dev.sasikanth.rss.reader.utils.LocalAmoledSetting
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.nowPlayingStop

@Composable
internal fun ReaderActionsPanel(
  settledPost: ResolvedPost,
  contentType: ReaderContentType,
  resolvedCoverArtUrl: String?,
  isHeroVisible: Boolean,
  isParentThemeDark: Boolean,
  isDarkTheme: Boolean,
  showFullArticle: Boolean,
  canLoadFullArticle: Boolean,
  panelContent: ReaderPanelContent,
  playbackState: StateFlow<PlaybackState>,
  ttsState: ArticleTtsState,
  ttsActions: ArticleTtsActions,
  customizationsState: ReaderCustomizationsState,
  customizationsActions: ReaderCustomizationsActions,
  navigationActions: ReaderPanelNavigationActions,
  seekConfig: MediaSeekConfig,
  playbackActions: MediaPlaybackActions,
  modifier: Modifier = Modifier,
  sharedPillTransition: FloatingBottomBarSharedTransition = FloatingBottomBarSharedTransition.None,
  overriddenColorScheme: AppColorScheme? = null,
  playYouTubeVideosInApp: Boolean = false,
) {
  val colorScheme = AppTheme.colorScheme
  val settledPostId = settledPost.id

  val initialActiveInfo = remember(playbackState) { playbackState.value.toActiveAudioSnapshot() }
  val activeAudio by
    remember(playbackState) {
        playbackState.map { it.toActiveAudioSnapshot() }.distinctUntilChanged()
      }
      .collectAsStateWithLifecycle(initialActiveInfo)

  val initialProgress = remember(playbackState) { playbackState.value.toPlaybackFraction() }
  val activeProgress by
    remember(playbackState) { playbackState.map { it.toPlaybackFraction() }.distinctUntilChanged() }
      .collectAsStateWithLifecycle(initialProgress)

  Box(
    modifier = Modifier.fillMaxWidth().wrapContentHeight().then(modifier),
    contentAlignment = Alignment.BottomCenter,
  ) {
    val isPanelExpanded = panelContent != ReaderPanelContent.Actions
    val playingPostId = activeAudio.playingPostId
    val showDockedStrip =
      playingPostId != null &&
        playingPostId != settledPostId &&
        panelContent == ReaderPanelContent.Actions

    Box(
      modifier =
        Modifier.padding(bottom = readerActionsPanelBottomInset())
          .padding(horizontal = 16.dp)
          .widthIn(max = 640.dp)
          .then(sharedPillTransition.modifier)
          .floatingSurfaceDropShadow(
            shape = ReaderActionsPanelShape,
            isDarkTheme = isDarkTheme,
            alphaProvider = sharedPillTransition.shadowAlphaProvider,
          )
          .floatingBorderOuterShadow(
            shape = ReaderActionsPanelShape,
            isDarkTheme = isDarkTheme,
            colorProvider = {
              colorScheme.bottomSheetBorder.copy(
                alpha = sharedPillTransition.surfaceAlphaProvider()
              )
            },
          )
          .clip(ReaderActionsPanelShape)
          .pointerInput(Unit) {}
          .then(
            if (isPanelExpanded && platform !is Platform.Desktop) {
              Modifier.pointerInput(navigationActions.onCollapsePanel) {
                var dragTotal = 0f
                val threshold = 24.dp.toPx()
                detectVerticalDragGestures(
                  onDragStart = { dragTotal = 0f },
                  onDragEnd = {
                    if (dragTotal > threshold) {
                      navigationActions.onCollapsePanel()
                    }
                  },
                ) { _, dragAmount ->
                  dragTotal += dragAmount
                }
              }
            } else {
              Modifier
            }
          )
          .drawBehind {
            val surfaceAlpha = sharedPillTransition.surfaceAlphaProvider()
            if (surfaceAlpha > 0.001f) {
              drawRect(colorScheme.bottomSheet.copy(alpha = surfaceAlpha))
            }
          }
          .floatingBorderInnerShadow(
            shape = ReaderActionsPanelShape,
            isDarkTheme = isDarkTheme,
            colorProvider = {
              colorScheme.bottomSheetBorder.copy(
                alpha = sharedPillTransition.surfaceAlphaProvider()
              )
            },
          )
    ) {
      ReaderActionsPanelTheme(overriddenColorScheme = overriddenColorScheme) {
        Column(
          modifier = Modifier.graphicsLayer { alpha = sharedPillTransition.contentAlphaProvider() },
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          val isEInkMode = LocalEInkMode.current.enabled
          AnimatedVisibility(
            visible = showDockedStrip,
            enter =
              if (isEInkMode) EnterTransition.None
              else
                fadeIn(tween(durationMillis = 180, delayMillis = 60)) +
                  expandIn(
                    animationSpec = PanelSizeTransformSpec,
                    expandFrom = Alignment.BottomCenter,
                    initialSize = { fullSize -> IntSize((fullSize.width * 0.6f).roundToInt(), 0) },
                  ),
            exit =
              if (isEInkMode) ExitTransition.None
              else
                fadeOut(tween(durationMillis = 100)) +
                  shrinkOut(
                    animationSpec = PanelSizeTransformSpec,
                    shrinkTowards = Alignment.BottomCenter,
                    targetSize = { fullSize -> IntSize((fullSize.width * 0.6f).roundToInt(), 0) },
                  ),
          ) {
            DockedNowPlayingStrip(
              coverUrl = activeAudio.coverUrl,
              title = activeAudio.title,
              artist = activeAudio.artist,
              isPlaying = activeAudio.isPlaying,
              isBuffering = activeAudio.isBuffering,
              progress = activeProgress,
              onOpenClick = playbackActions.onOpenCurrentlyPlaying,
              onPlayPauseClick = {
                if (activeAudio.isPlaying || activeAudio.isBuffering) {
                  playbackActions.onPause()
                } else {
                  playbackActions.onResume()
                }
              },
              onStopClick = playbackActions.onStop,
            )
          }

          val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
          AnimatedContent(
            modifier = Modifier.requiredHeightIn(min = READER_ACTIONS_PANEL_COLLAPSED_HEIGHT),
            contentAlignment = Alignment.BottomCenter,
            targetState = panelContent,
            transitionSpec = {
              if (isEInkMode) {
                EnterTransition.None togetherWith ExitTransition.None
              } else {
                val isPlayerToSleepTimer =
                  (initialState is ReaderPanelContent.Player &&
                    targetState is ReaderPanelContent.SleepTimer) ||
                    (initialState is ReaderPanelContent.SleepTimer &&
                      targetState is ReaderPanelContent.Player)
                if (isPlayerToSleepTimer) {
                  horizontalStepTransform(
                    forward = targetState is ReaderPanelContent.SleepTimer,
                    isRtl = isRtl,
                  )
                } else {
                  fadeIn(tween(durationMillis = 200, delayMillis = 50)) togetherWith
                    fadeOut(FloatingExitEffectSpec) using
                    SizeTransform(clip = true) { _, _ -> PanelSizeTransformSpec }
                }
              }
            },
          ) { targetState ->
            when (targetState) {
              ReaderPanelContent.Customizations -> {
                ReaderCustomizationsContent(
                  state = customizationsState,
                  actions = customizationsActions,
                  isParentThemeDark = isParentThemeDark,
                )
              }
              is ReaderPanelContent.Player -> {
                ReaderPanelPlayer(
                  playbackState = playbackState,
                  targetPostId = targetState.targetPostId,
                  settledPostId = settledPostId,
                  ttsState = ttsState,
                  ttsActions = ttsActions,
                  seekConfig = seekConfig,
                  playbackActions = playbackActions,
                  onOpenSleepTimer = {
                    navigationActions.onOpenSleepTimer(targetState.targetPostId, true)
                  },
                  onCollapsePanel = navigationActions.onCollapsePanel,
                )
              }
              is ReaderPanelContent.SleepTimer -> {
                ReaderPanelSleepTimer(
                  playbackState = playbackState,
                  targetPostId = targetState.targetPostId,
                  onSleepTimerOptionSelect = { option ->
                    playbackActions.onSleepTimerOptionSelect(option)
                    if (targetState.openedFromPlayer) {
                      navigationActions.onOpenPlayer(targetState.targetPostId)
                    } else {
                      navigationActions.onCollapsePanel()
                    }
                  },
                  onAdjustSleepTimer = playbackActions.onAdjustSleepTimer,
                  onCollapsePanel = navigationActions.onCollapsePanel,
                  onBack =
                    if (targetState.openedFromPlayer) {
                      { navigationActions.onOpenPlayer(targetState.targetPostId) }
                    } else {
                      null
                    },
                )
              }
              ReaderPanelContent.Actions -> {
                val isSettledLoaded = activeAudio.playingPostId == settledPostId
                val pillMode =
                  when (contentType) {
                    ReaderContentType.Article -> {
                      if (
                        ttsState.isSupported &&
                          isSettledLoaded &&
                          activeAudio.isSpeech &&
                          !isHeroVisible
                      ) {
                        ReaderPillMode.PodcastMiniPlayer(
                          coverUrl = settledPost.resolvePostListImageUrl(),
                          isPlaying = activeAudio.isPlaying,
                          isBuffering = activeAudio.isBuffering,
                          progress = activeProgress,
                        )
                      } else {
                        ReaderPillMode.Article(
                          loadFullArticle = showFullArticle,
                          canLoadFullArticle = canLoadFullArticle,
                        )
                      }
                    }
                    is ReaderContentType.Podcast -> {
                      if (contentType.isPlayerAvailable && !isHeroVisible) {
                        val fallbackProgress =
                          if (settledPost.audioDuration > 0L) {
                            (settledPost.audioProgress.toFloat() / settledPost.audioDuration)
                              .coerceIn(0f, 1f)
                          } else {
                            0f
                          }
                        ReaderPillMode.PodcastMiniPlayer(
                          coverUrl = resolvedCoverArtUrl,
                          isPlaying = isSettledLoaded && activeAudio.isPlaying,
                          isBuffering = isSettledLoaded && activeAudio.isBuffering,
                          progress = if (isSettledLoaded) activeProgress else fallbackProgress,
                        )
                      } else {
                        ReaderPillMode.PodcastUtility(
                          showFullArticle = showFullArticle,
                          canLoadFullArticle = canLoadFullArticle,
                        )
                      }
                    }
                    is ReaderContentType.Video -> {
                      ReaderPillMode.Video(
                        isInlineYouTube =
                          canPlayYouTubeInline(
                            videoUrl = contentType.videoUrl,
                            playYouTubeVideosInApp = playYouTubeVideosInApp,
                            isEInkMode = LocalEInkMode.current.enabled,
                          )
                      )
                    }
                  }

                ReaderActionPill(
                  mode = pillMode,
                  postLink = settledPost.link,
                  selectedAppColorScheme = overriddenColorScheme,
                  openInBrowserClick = navigationActions.onOpenInBrowser,
                  loadFullArticleClick = navigationActions.onToggleFullArticle,
                  watchVideoClick = navigationActions.onWatchVideo,
                  openReaderViewSettings = navigationActions.onOpenSettings,
                  onMiniPlayPauseClick = {
                    if (isSettledLoaded) {
                      if (activeAudio.isPlaying) {
                        playbackActions.onPause()
                      } else {
                        playbackActions.onResume()
                      }
                    } else {
                      playbackActions.onPlay()
                    }
                  },
                  onExpandPlayerClick = { navigationActions.onOpenPlayer(settledPostId) },
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun readerActionsPanelBottomInset(): Dp =
  if (LocalIsFloatingPane.current) {
    LocalFloatingPaneBottomBarPadding.current
  } else {
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().coerceAtLeast(16.dp)
  }

@Composable
private fun ReaderActionsPanelTheme(
  overriddenColorScheme: AppColorScheme?,
  content: @Composable () -> Unit,
) {
  val useAmoled = LocalAmoledSetting.current
  val dynamicColorState = LocalDynamicColorState.current
  val sourceColorScheme = overriddenColorScheme ?: dynamicColorState.darkAppColorScheme
  val colorScheme =
    if (!useAmoled) {
      sourceColorScheme
    } else {
      val amoledColorScheme =
        remember(sourceColorScheme) {
          val initialValues = sourceColorScheme.peekValues()
          AppColorScheme(initialValues).apply {
            updateFromWithAnimationState(
              values = initialValues,
              amoled = true,
              isAnimating = sourceColorScheme.isAnimating,
            )
          }
        }

      SideEffect {
        amoledColorScheme.updateFromWithAnimationState(
          values = sourceColorScheme.peekValues(),
          amoled = true,
          isAnimating = sourceColorScheme.isAnimating,
        )
      }

      DisposableEffect(sourceColorScheme, amoledColorScheme) {
        val disposeObserver =
          sourceColorScheme.observeValues { values, isAnimating ->
            amoledColorScheme.updateFromWithAnimationState(
              values = values,
              amoled = true,
              isAnimating = isAnimating,
            )
          }
        onDispose { disposeObserver() }
      }

      amoledColorScheme
    }

  val isEInkMode = LocalEInkMode.current.enabled
  val localTranslucentStyles =
    remember(colorScheme, isEInkMode) {
      if (isEInkMode) {
        TranslucentStyles(
          default =
            TranslucentStyle(
              backgroundGetter = { colorScheme.surface },
              foregroundGetter = { colorScheme.onSurface },
              outlineGetter = { colorScheme.outline },
            ),
          prominent =
            TranslucentStyle(
              backgroundGetter = { colorScheme.surfaceContainerHigh },
              foregroundGetter = { colorScheme.onSurface },
              outlineGetter = { colorScheme.outline },
            ),
        )
      } else {
        TranslucentStyles(
          default =
            TranslucentStyle(
              backgroundGetter = { colorScheme.onSurface.copy(alpha = 0.08f) },
              foregroundGetter = { colorScheme.onSurface },
              outlineGetter = { colorScheme.onSurface.copy(alpha = 0.16f) },
            ),
          prominent =
            TranslucentStyle(
              backgroundGetter = { colorScheme.onSurface.copy(alpha = 0.16f) },
              foregroundGetter = { colorScheme.onSurface },
              outlineGetter = { colorScheme.onSurface.copy(alpha = 0.16f) },
            ),
        )
      }
    }

  @Suppress("DEPRECATION")
  val rippleConfiguration =
    remember(colorScheme.settledSecondary, isEInkMode) {
      if (isEInkMode) null else RippleConfiguration(color = colorScheme.settledSecondary)
    }

  val softPressIndication =
    remember(colorScheme, isEInkMode) {
      if (isEInkMode) {
        eInkPressIndication(color = { colorScheme.onSurface })
      } else {
        twineSoftPressIndication(color = { colorScheme.secondary })
      }
    }

  val panelFontFamily = LocalAppFont.current.toFontFamily()
  val panelTypography = remember(panelFontFamily) { typography(panelFontFamily) }

  CompositionLocalProvider(LocalIsDarkTheme provides true) {
    MaterialTheme(colorScheme = PanelDarkMaterialColorScheme, typography = panelTypography) {
      CompositionLocalProvider(
        LocalAppColorScheme provides colorScheme,
        LocalIndication provides softPressIndication,
        LocalRippleConfiguration provides rippleConfiguration,
        LocalTranslucentStyles provides localTranslucentStyles,
      ) {
        content()
      }
    }
  }
}

@Composable
private fun ReaderPanelPlayer(
  playbackState: StateFlow<PlaybackState>,
  targetPostId: String,
  settledPostId: String,
  ttsState: ArticleTtsState,
  ttsActions: ArticleTtsActions,
  seekConfig: MediaSeekConfig,
  playbackActions: MediaPlaybackActions,
  onOpenSleepTimer: () -> Unit,
  onCollapsePanel: () -> Unit,
) {
  val initialIsSpeech =
    remember(playbackState, targetPostId) {
      playbackState.value.let { it.playingPostId == targetPostId && it.isSpeech }
    }
  val isSpeechForTarget by
    remember(playbackState, targetPostId) {
        playbackState.map { it.playingPostId == targetPostId && it.isSpeech }.distinctUntilChanged()
      }
      .collectAsStateWithLifecycle(initialIsSpeech)

  val currentOnCollapsePanel by rememberUpdatedState(onCollapsePanel)

  LaunchedEffect(playbackState, targetPostId, settledPostId) {
    if (targetPostId != settledPostId) {
      playbackState
        .map { it.playingPostId }
        .distinctUntilChanged()
        .collect { playingId ->
          if (playingId == null) {
            currentOnCollapsePanel()
          }
        }
    }
  }

  val resolvedPlaybackActions =
    remember(playbackState, targetPostId, settledPostId, playbackActions, onOpenSleepTimer) {
      playbackActions.copy(
        onPlay = {
          if (playbackState.value.playingPostId == targetPostId) {
            playbackActions.onResume()
          } else if (targetPostId == settledPostId) {
            playbackActions.onPlay()
          }
        },
        onOpenSleepTimer = onOpenSleepTimer,
      )
    }

  Column(modifier = Modifier.fillMaxWidth()) {
    if (isSpeechForTarget && ttsState.voices.isNotEmpty()) {
      val colorScheme = AppTheme.colorScheme
      val haptic = LocalHapticFeedback.current
      val stopLabel = stringResource(Res.string.nowPlayingStop)

      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        ArticleTtsVoiceMenuButton(
          selectedVoiceId = ttsState.voiceId,
          voices = ttsState.voices,
          onVoiceSelect = ttsActions.onVoiceChange,
        )

        CircularIconButton(
          icon = TwineIcons.Stop,
          label = stopLabel,
          backgroundColor = colorScheme.surfaceContainerHighest,
          contentColor = colorScheme.onSurfaceVariant,
          onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            playbackActions.onStop()
            onCollapsePanel()
          },
        )
      }
    }

    MediaControls(
      playbackStateFlow = playbackState,
      settledPostId = targetPostId,
      seekConfig = seekConfig,
      playbackActions = resolvedPlaybackActions,
    )
  }
}

@Composable
private fun ReaderPanelSleepTimer(
  playbackState: StateFlow<PlaybackState>,
  targetPostId: String,
  onSleepTimerOptionSelect: (SleepTimerOption) -> Unit,
  onAdjustSleepTimer: (Long) -> Unit,
  onCollapsePanel: () -> Unit,
  onBack: (() -> Unit)? = null,
) {
  val currentOnCollapsePanel by rememberUpdatedState(onCollapsePanel)

  LaunchedEffect(playbackState, targetPostId) {
    if (playbackState.value.playingPostId != null) {
      playbackState
        .map { it.playingPostId }
        .distinctUntilChanged()
        .collect { playingId ->
          if (playingId == null) {
            currentOnCollapsePanel()
          }
        }
    }
  }

  val initialSleepTimerState =
    remember(playbackState, targetPostId) { playbackState.value.toSleepTimerUiState(targetPostId) }
  val sleepTimerState by
    remember(playbackState, targetPostId) {
        playbackState
          .map { state -> state.toSleepTimerUiState(targetPostId) }
          .distinctUntilChanged()
      }
      .collectAsStateWithLifecycle(initialSleepTimerState)

  ReaderSleepTimerContent(
    sleepTimerState = sleepTimerState,
    onOptionSelect = onSleepTimerOptionSelect,
    onAdjustTimer = onAdjustSleepTimer,
    onBack = onBack,
  )
}

@Immutable
private data class ActiveAudioSnapshot(
  val playingPostId: String? = null,
  val isPlaying: Boolean = false,
  val isBuffering: Boolean = false,
  val coverUrl: String? = null,
  val title: String? = null,
  val artist: String? = null,
  val isSpeech: Boolean = false,
)

private fun PlaybackState.toActiveAudioSnapshot(): ActiveAudioSnapshot =
  ActiveAudioSnapshot(
    playingPostId = playingPostId,
    isPlaying = isPlaying,
    isBuffering = buffering,
    coverUrl = coverUrl,
    title = title,
    artist = artist,
    isSpeech = isSpeech,
  )

private fun PlaybackState.toPlaybackFraction(): Float =
  if (duration > 0L) {
    (currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
  } else {
    0f
  }

internal val READER_ACTIONS_PANEL_COLLAPSED_HEIGHT = 64.dp
private val ReaderActionsPanelShape = SmoothRoundedCornerShape(36.dp)
private val PanelDarkMaterialColorScheme = darkColorScheme()
private val PanelSizeTransformSpec = floatingSpatialSpring(IntSize.VisibilityThreshold)
