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

package dev.sasikanth.rss.reader.home.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.app.LocalFloatingPaneBottomBarPadding
import dev.sasikanth.rss.reader.app.LocalIsFloatingPane
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.feeds.FeedsState
import dev.sasikanth.rss.reader.feeds.ui.pinned.FloatingBottomBarPill
import dev.sasikanth.rss.reader.feeds.ui.pinned.PinnedSourcesBottomBarContent
import dev.sasikanth.rss.reader.feeds.ui.pinned.PinnedSourcesBottomBarScrollBehavior
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.ui.CompactNowPlayingSlot
import dev.sasikanth.rss.reader.media.ui.HomeExpandedPlayerPanel
import dev.sasikanth.rss.reader.media.ui.HomeExpandedSleepTimerPanel
import dev.sasikanth.rss.reader.media.ui.HomePlayerPanelMode
import dev.sasikanth.rss.reader.media.ui.MediaPlaybackActions
import dev.sasikanth.rss.reader.media.ui.MediaSeekConfig
import dev.sasikanth.rss.reader.media.ui.StandaloneNowPlayingBar
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppColorScheme
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.ui.horizontalStepTransform
import dev.sasikanth.rss.reader.ui.lightEnterVertical
import dev.sasikanth.rss.reader.ui.lightExitVertical
import dev.sasikanth.rss.reader.ui.rememberFloatingBottomBarSharedTransition
import dev.sasikanth.rss.reader.utils.BOTTOM_BAR_MAX_WIDTH
import dev.sasikanth.rss.reader.utils.PINNED_SOURCES_BOTTOM_BAR_HEIGHT
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
internal fun HomeBottomBar(
  canShowBottomBar: Boolean,
  showNowPlaying: Boolean,
  hasActiveTrack: Boolean,
  panelMode: HomePlayerPanelMode,
  onPanelModeChange: (HomePlayerPanelMode) -> Unit,
  overriddenDarkColorScheme: AppColorScheme?,
  feedsStateFlow: StateFlow<FeedsState>,
  onSourceClick: (Source) -> Unit,
  onHomeSelect: () -> Unit,
  onPinnedSourceOrderChange: (List<Source>) -> Unit,
  bottomBarScrollState: PinnedSourcesBottomBarScrollBehavior,
  playbackState: StateFlow<PlaybackState>,
  seekConfig: MediaSeekConfig,
  playbackActions: MediaPlaybackActions,
  modifier: Modifier = Modifier,
) {
  val isFloatingPane = LocalIsFloatingPane.current
  val scaffoldBottomPadding =
    when {
      isFloatingPane -> LocalFloatingPaneBottomBarPadding.current
      platform == Platform.Desktop -> 16.dp
      else -> 0.dp
    }

  val bottomBarModifier =
    remember(scaffoldBottomPadding) { Modifier.padding(bottom = scaffoldBottomPadding) }
  val isVisible = canShowBottomBar || (showNowPlaying && hasActiveTrack)
  val isExpanded = showNowPlaying && hasActiveTrack && panelMode != HomePlayerPanelMode.Collapsed
  val isBottomBarExpanded by
    remember(bottomBarScrollState) {
      derivedStateOf { bottomBarScrollState.state.collapsedFraction < 0.05f }
    }
  val canSharePill = isVisible && isBottomBarExpanded

  val horizontalPadding by
    animateDpAsState(
      targetValue = if (isExpanded) 16.dp else 32.dp,
      animationSpec = floatingSpatialSpring(Dp.VisibilityThreshold),
      label = "HomeBottomBarHorizontalPadding",
    )
  val maxWidth by
    animateDpAsState(
      targetValue = if (isExpanded) EXPANDED_PLAYER_MAX_WIDTH else BOTTOM_BAR_MAX_WIDTH,
      animationSpec = floatingSpatialSpring(Dp.VisibilityThreshold),
      label = "HomeBottomBarMaxWidth",
    )

  val displayMode =
    when {
      isExpanded && panelMode == HomePlayerPanelMode.SleepTimer ->
        HomeBottomBarDisplayMode.ExpandedSleepTimer
      isExpanded -> HomeBottomBarDisplayMode.ExpandedPlayer
      canShowBottomBar -> HomeBottomBarDisplayMode.PinnedSources
      else -> HomeBottomBarDisplayMode.StandaloneNowPlaying
    }

  val isAppDarkTheme = AppTheme.isDark
  val appTypography = MaterialTheme.typography
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

  Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
    AppTheme(
      useDarkTheme = true,
      typography = appTypography,
      overriddenColorScheme = overriddenDarkColorScheme,
    ) {
      AnimatedVisibility(
        visible = isVisible,
        enter = lightEnterVertical(),
        exit = lightExitVertical(),
      ) {
        val sharedPillTransition = rememberFloatingBottomBarSharedTransition(enabled = canSharePill)

        FloatingBottomBarPill(
          modifier = bottomBarModifier,
          sharedTransition = sharedPillTransition,
          isDarkTheme = isAppDarkTheme,
          scrollBehavior = if (canShowBottomBar && !isExpanded) bottomBarScrollState else null,
          horizontalPadding = horizontalPadding,
          maxWidth = maxWidth,
          height = null,
          onCollapseGesture =
            if (isExpanded && platform !is Platform.Desktop) {
              { onPanelModeChange(HomePlayerPanelMode.Collapsed) }
            } else {
              null
            },
        ) {
          AnimatedContent(
            targetState = displayMode,
            contentAlignment = Alignment.BottomCenter,
            transitionSpec = {
              val isPlayerToSleepTimer =
                (initialState == HomeBottomBarDisplayMode.ExpandedPlayer &&
                  targetState == HomeBottomBarDisplayMode.ExpandedSleepTimer) ||
                  (initialState == HomeBottomBarDisplayMode.ExpandedSleepTimer &&
                    targetState == HomeBottomBarDisplayMode.ExpandedPlayer)
              if (isPlayerToSleepTimer) {
                horizontalStepTransform(
                  forward = targetState == HomeBottomBarDisplayMode.ExpandedSleepTimer,
                  isRtl = isRtl,
                )
              } else {
                fadeIn(tween(durationMillis = 200, delayMillis = 50)) togetherWith
                  fadeOut(FloatingExitEffectSpec) using
                  SizeTransform(clip = true) { _, _ -> PanelSizeTransformSpec }
              }
            },
            label = "HomeBottomBarMode",
            modifier = Modifier.fillMaxWidth(),
          ) { targetMode ->
            when (targetMode) {
              HomeBottomBarDisplayMode.PinnedSources -> {
                Row(
                  modifier = Modifier.fillMaxWidth().height(PINNED_SOURCES_BOTTOM_BAR_HEIGHT),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  PinnedSourcesBottomBarHost(
                    feedsStateFlow = feedsStateFlow,
                    onSourceClick = onSourceClick,
                    onHomeSelect = onHomeSelect,
                    onPinnedSourceOrderChange = onPinnedSourceOrderChange,
                    playbackState = playbackState,
                    showNowPlaying = showNowPlaying,
                    onTogglePlayback = playbackActions.onTogglePlayback,
                    onExpandClick = { onPanelModeChange(HomePlayerPanelMode.Player) },
                    onStopClick = playbackActions.onStop,
                  )
                }
              }

              HomeBottomBarDisplayMode.StandaloneNowPlaying -> {
                StandaloneNowPlayingBar(
                  playbackState = playbackState,
                  onPlayPauseClick = playbackActions.onTogglePlayback,
                  onExpandClick = { onPanelModeChange(HomePlayerPanelMode.Player) },
                  onStopClick = playbackActions.onStop,
                )
              }

              HomeBottomBarDisplayMode.ExpandedPlayer -> {
                val expandedPlaybackActions =
                  remember(playbackActions, onPanelModeChange) {
                    playbackActions.copy(
                      onOpenSleepTimer = { onPanelModeChange(HomePlayerPanelMode.SleepTimer) }
                    )
                  }
                HomeExpandedPlayerPanel(
                  playbackState = playbackState,
                  seekConfig = seekConfig,
                  playbackActions = expandedPlaybackActions,
                )
              }

              HomeBottomBarDisplayMode.ExpandedSleepTimer -> {
                HomeExpandedSleepTimerPanel(
                  playbackState = playbackState,
                  onSleepTimerOptionSelect = playbackActions.onSleepTimerOptionSelect,
                  onAdjustSleepTimer = playbackActions.onAdjustSleepTimer,
                  onReturnToPlayer = { onPanelModeChange(HomePlayerPanelMode.Player) },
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
private fun RowScope.PinnedSourcesBottomBarHost(
  feedsStateFlow: StateFlow<FeedsState>,
  onSourceClick: (Source) -> Unit,
  onHomeSelect: () -> Unit,
  onPinnedSourceOrderChange: (List<Source>) -> Unit,
  playbackState: StateFlow<PlaybackState>,
  showNowPlaying: Boolean,
  onTogglePlayback: () -> Unit,
  onExpandClick: () -> Unit,
  onStopClick: () -> Unit,
) {
  val initialBarState = remember(feedsStateFlow) { feedsStateFlow.value.toHomePinnedBarState() }
  val barState by
    remember(feedsStateFlow) {
        feedsStateFlow.map { it.toHomePinnedBarState() }.distinctUntilChanged()
      }
      .collectAsStateWithLifecycle(initialValue = initialBarState)

  PinnedSourcesBottomBarContent(
    pinnedSources = barState.pinnedSources,
    activeSource = barState.activeSource,
    canShowUnreadPostsCount = barState.canShowUnreadPostsCount,
    onSourceClick = onSourceClick,
    onHomeSelect = onHomeSelect,
    onPinnedSourceOrderChange = onPinnedSourceOrderChange,
    nowPlayingChip = {
      CompactNowPlayingSlot(
        playbackState = playbackState,
        onPlayPauseClick = onTogglePlayback,
        onExpandClick = onExpandClick,
        onStopClick = onStopClick,
        visible = showNowPlaying,
      )
    },
  )
}

@Immutable
private data class HomePinnedBarState(
  val pinnedSources: ImmutableList<Source>,
  val activeSource: Source?,
  val canShowUnreadPostsCount: Boolean,
)

private fun FeedsState.toHomePinnedBarState() =
  HomePinnedBarState(
    pinnedSources = pinnedSources,
    activeSource = activeSource,
    canShowUnreadPostsCount = canShowUnreadPostsCount,
  )

private enum class HomeBottomBarDisplayMode {
  PinnedSources,
  StandaloneNowPlaying,
  ExpandedPlayer,
  ExpandedSleepTimer,
}

private val EXPANDED_PLAYER_MAX_WIDTH = 464.dp
private val PanelSizeTransformSpec = floatingSpatialSpring(IntSize.VisibilityThreshold)
