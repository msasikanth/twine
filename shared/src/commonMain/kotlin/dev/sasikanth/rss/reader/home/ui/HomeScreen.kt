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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.app.LocalFloatingPaneBottomBarPadding
import dev.sasikanth.rss.reader.app.LocalIsFloatingPane
import dev.sasikanth.rss.reader.app.LocalSnackbarHostState
import dev.sasikanth.rss.reader.app.PaneContentAvailability
import dev.sasikanth.rss.reader.commands.AppCommand
import dev.sasikanth.rss.reader.commands.CommandHandler
import dev.sasikanth.rss.reader.components.AlertDialog
import dev.sasikanth.rss.reader.components.NewArticlesScrollToTopButton
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.FeaturedPostItem
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.data.repository.HomeViewMode
import dev.sasikanth.rss.reader.data.repository.PostKey
import dev.sasikanth.rss.reader.data.sync.SyncState
import dev.sasikanth.rss.reader.data.sync.auth.OAuthSessionExpiredException
import dev.sasikanth.rss.reader.feeds.FeedsEvent
import dev.sasikanth.rss.reader.feeds.FeedsState
import dev.sasikanth.rss.reader.feeds.FeedsViewModel
import dev.sasikanth.rss.reader.feeds.ui.pinned.rememberPinnedSourcesBottomBarScrollBehavior
import dev.sasikanth.rss.reader.home.HomeEffect
import dev.sasikanth.rss.reader.home.HomeEvent
import dev.sasikanth.rss.reader.home.HomeState
import dev.sasikanth.rss.reader.home.HomeViewModel
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.ui.HomePlayerPanelMode
import dev.sasikanth.rss.reader.media.ui.MediaPlaybackActions
import dev.sasikanth.rss.reader.media.ui.MediaSeekConfig
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.reader.ui.resolveReaderBackdropScrollVisibility
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AmbientSourceEntry
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalAppAmbientBackdropController
import dev.sasikanth.rss.reader.ui.LocalDynamicColorState
import dev.sasikanth.rss.reader.ui.POST_ITEM_EXIT_READ_BEAT_MS
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.ui.getOverriddenColorScheme
import dev.sasikanth.rss.reader.ui.lightEnterVertical
import dev.sasikanth.rss.reader.ui.postItemCollapseAlpha
import dev.sasikanth.rss.reader.ui.resolveHomeAmbientBackdropSpec
import dev.sasikanth.rss.reader.ui.systemDynamicColorScheme
import dev.sasikanth.rss.reader.ui.verticalAlphaEdgeFade
import dev.sasikanth.rss.reader.utils.BOTTOM_BAR_MAX_WIDTH
import dev.sasikanth.rss.reader.utils.CollectItemTransition
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.LocalInAppRating
import dev.sasikanth.rss.reader.utils.LocalRootWindowSizeClass
import dev.sasikanth.rss.reader.utils.NOW_PLAYING_BOTTOM_BAR_HEIGHT
import dev.sasikanth.rss.reader.utils.PINNED_SOURCES_BOTTOM_BAR_HEIGHT
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.feedHealthRetry
import twine.shared.generated.resources.freshRssErrorUnknown
import twine.shared.generated.resources.postsMarkedAsRead
import twine.shared.generated.resources.settingsSyncSessionExpiredMessage
import twine.shared.generated.resources.settingsSyncStatusFailure
import twine.shared.generated.resources.settingsSyncStatusSessionExpired
import twine.shared.generated.resources.undo

@OptIn(ExperimentalComposeUiApi::class, FlowPreview::class)
@Composable
internal fun HomeScreen(
  viewModel: HomeViewModel,
  feedsViewModel: FeedsViewModel,
  openPost: (Int, ResolvedPost) -> Unit,
  openCurrentlyPlaying: () -> Unit,
  modifier: Modifier = Modifier,
  onMenuClick: (() -> Unit)? = null,
  paneContext: HomePaneContext = HomePaneContext(),
  showNowPlaying: Boolean = true,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val initialPinnedSourceIds =
    remember(feedsViewModel) {
      feedsViewModel.state.value.pinnedSources.map { it.id }.toPersistentSet()
    }
  val pinnedSourceIds by
    remember(feedsViewModel) {
        feedsViewModel.state
          .map { feedsState -> feedsState.pinnedSources.map { it.id }.toPersistentSet() }
          .distinctUntilChanged()
      }
      .collectAsStateWithLifecycle(initialValue = initialPinnedSourceIds)
  val shouldBlockImage = LocalBlockImage.current
  val inAppRating = LocalInAppRating.current
  val latestInAppRating by rememberUpdatedState(inAppRating)
  val latestOpenPost by rememberUpdatedState(openPost)
  val snackbarHostState = remember { SnackbarHostState() }
  val exitEffects = remember { MutableSharedFlow<HomeEffect>(extraBufferCapacity = 32) }
  var pendingAnchorScroll by remember { mutableStateOf<MarkAboveScrollTarget?>(null) }
  var activeSyncError by remember { mutableStateOf<Exception?>(null) }
  var syncErrorDialogException by remember { mutableStateOf<Exception?>(null) }
  var lastObservedSyncState by remember { mutableStateOf(state.syncState) }

  LaunchedEffect(state.syncState) {
    val syncState = state.syncState
    if (syncState !== lastObservedSyncState) {
      lastObservedSyncState = syncState
      activeSyncError = (syncState as? SyncState.Error)?.exception
    }
  }

  LaunchedEffect(viewModel) {
    var undoSnackbarJob: Job? = null
    launch {
      viewModel.effects.collect { effect ->
        when (effect) {
          HomeEffect.RequestInAppRating -> latestInAppRating.request()
          is HomeEffect.AnimatePostExits,
          HomeEffect.AnimateBulkListExit,
          is HomeEffect.CancelPostExits,
          is HomeEffect.SyncReaderOnPostExit -> exitEffects.tryEmit(effect)
          is HomeEffect.ShowMarkAsReadUndoSnackbar -> {
            if (effect.scrollToAnchor != null) {
              pendingAnchorScroll =
                MarkAboveScrollTarget(
                  anchor = effect.scrollToAnchor,
                  markedPosts = effect.markedPosts,
                )
            }
            val activeSnackbar = snackbarHostState.currentSnackbarData
            if (activeSnackbar != null) {
              activeSnackbar.dismiss()
            } else {
              undoSnackbarJob?.cancel()
            }
            undoSnackbarJob = launch {
              val count = effect.markedPosts.size
              val message = getPluralString(Res.plurals.postsMarkedAsRead, count, count)
              val actionLabel = getString(Res.string.undo)
              val result =
                snackbarHostState.showSnackbar(
                  message = message,
                  actionLabel = actionLabel,
                  duration = SnackbarDuration.Long,
                )
              if (result == SnackbarResult.ActionPerformed) {
                viewModel.dispatch(HomeEvent.UndoMarkPostsAsRead(effect.markedPosts))
              }
            }
          }
        }
      }
    }
    launch { viewModel.openPost.collect { (index, post) -> latestOpenPost(index, post) } }
  }

  // Keyed to the window, not the pane, so the featured section stays hidden when this
  // screen is squeezed into a split's list pane.
  val rootSizeClass = LocalRootWindowSizeClass.current
  val forceShowAllPosts =
    shouldBlockImage ||
      state.homeViewMode == HomeViewMode.Expanded ||
      !isFeaturedSectionSupported(platform = platform, rootWindowSizeClass = rootSizeClass)

  val posts =
    remember(
        state.allPosts,
        state.feedPosts,
        state.showFeaturedSection,
        forceShowAllPosts,
        state.activeSource?.id,
      ) {
        if (state.showFeaturedSection && !forceShowAllPosts) {
          state.feedPosts
        } else {
          state.allPosts
        }
      }
      ?.collectAsLazyPagingItems()
  val postsProvider = remember(posts) { { posts } }

  val allFeaturedPosts by state.featuredPosts.collectAsStateWithLifecycle()
  val featuredPosts =
    remember(allFeaturedPosts, forceShowAllPosts) {
      if (forceShowAllPosts) {
        persistentListOf()
      } else {
        allFeaturedPosts
      }
    }

  LaunchedEffect(forceShowAllPosts) {
    viewModel.dispatch(HomeEvent.UpdateFeaturedSectionVisibility(visible = !forceShowAllPosts))
  }

  LaunchedEffect(state.activeSource) {
    if (state.activeSource != state.prevActiveSource) {
      viewModel.dispatch(HomeEvent.UpdatePrevActiveSource(state.activeSource))
      viewModel.dispatch(HomeEvent.UpdateVisibleItemIndex(0))
    }
  }

  val activeReaderPostId by viewModel.activeReaderPostId.collectAsStateWithLifecycle()
  val pendingReaderExitPostIds by viewModel.pendingReaderExitPostIds.collectAsStateWithLifecycle()
  val hasActiveTrack by viewModel.hasActiveTrack.collectAsStateWithLifecycle()
  val resolvedPaneContext =
    remember(paneContext, activeReaderPostId, viewModel) {
      paneContext.copy(
        activeReaderPostId = activeReaderPostId,
        onScrollStateChange = viewModel::onScrollStateChanged,
      )
    }
  val syncBannerState =
    remember(activeSyncError) {
      HomeSyncBannerState(
        syncError = activeSyncError,
        onSyncErrorClick = {
          val error = activeSyncError
          activeSyncError = null
          syncErrorDialogException = error
        },
        onSyncErrorDismiss = { activeSyncError = null },
      )
    }
  val seekConfig =
    remember(state.audioSeekForwardDuration, state.audioSeekBackwardDuration) {
      MediaSeekConfig(
        forwardDuration = state.audioSeekForwardDuration,
        backwardDuration = state.audioSeekBackwardDuration,
      )
    }
  val playbackActions =
    remember(viewModel, openCurrentlyPlaying) {
      MediaPlaybackActions(
        onTogglePlayback = viewModel::togglePlayback,
        onPause = viewModel::pauseAudio,
        onResume = viewModel::resumeAudio,
        onStop = viewModel::stopPlayback,
        onSeek = viewModel::seekAudio,
        onSeekForward = viewModel::seekForward,
        onSeekBackward = viewModel::seekBackward,
        onSeekForwardDurationChange = { duration ->
          viewModel.dispatch(HomeEvent.UpdateAudioSeekForwardDuration(duration))
        },
        onSeekBackwardDurationChange = { duration ->
          viewModel.dispatch(HomeEvent.UpdateAudioSeekBackwardDuration(duration))
        },
        onPlaybackSpeedChange = viewModel::setPlaybackSpeed,
        onOpenCurrentlyPlaying = openCurrentlyPlaying,
        onSleepTimerOptionSelect = viewModel::setSleepTimer,
        onAdjustSleepTimer = viewModel::adjustSleepTimer,
      )
    }

  CompositionLocalProvider(LocalSnackbarHostState provides snackbarHostState) {
    HomeContent(
      state = state,
      pinnedSourceIds = pinnedSourceIds,
      feedsStateFlow = feedsViewModel.state,
      posts = postsProvider,
      featuredPosts = featuredPosts,
      dispatch = viewModel::dispatch,
      feedsDispatch = feedsViewModel::dispatch,
      onMenuClick = onMenuClick,
      playbackState = viewModel.playbackState,
      hasActiveTrack = hasActiveTrack,
      seekConfig = seekConfig,
      playbackActions = playbackActions,
      showNowPlaying = showNowPlaying,
      modifier = modifier,
      snackbarHostState = snackbarHostState,
      paneContext = resolvedPaneContext,
      syncBannerState = syncBannerState,
      pendingAnchorScroll = pendingAnchorScroll,
      pendingReaderExitPostIds = pendingReaderExitPostIds,
      exitEffects = exitEffects,
      onAnchorScrollHandle = { handled ->
        if (pendingAnchorScroll === handled) {
          pendingAnchorScroll = null
        }
      },
    )

    val dialogError = syncErrorDialogException
    if (dialogError is OAuthSessionExpiredException) {
      AlertDialog(
        title = stringResource(Res.string.settingsSyncStatusSessionExpired),
        text = stringResource(Res.string.settingsSyncSessionExpiredMessage),
        confirmText = stringResource(Res.string.buttonCancel),
        onConfirm = { syncErrorDialogException = null },
        onDismiss = { syncErrorDialogException = null },
      )
    } else if (dialogError != null) {
      AlertDialog(
        title = stringResource(Res.string.settingsSyncStatusFailure),
        text =
          dialogError.message?.takeIf { it.isNotBlank() }
            ?: stringResource(Res.string.freshRssErrorUnknown),
        confirmText = stringResource(Res.string.feedHealthRetry),
        dismissText = stringResource(Res.string.buttonCancel),
        onConfirm = {
          syncErrorDialogException = null
          viewModel.dispatch(HomeEvent.OnSwipeToRefresh)
        },
        onDismiss = { syncErrorDialogException = null },
      )
    }
  }
}

@OptIn(ExperimentalComposeUiApi::class, FlowPreview::class)
@Composable
private fun HomeContent(
  state: HomeState,
  pinnedSourceIds: ImmutableSet<String>,
  feedsStateFlow: StateFlow<FeedsState>,
  posts: () -> LazyPagingItems<ResolvedPost>?,
  featuredPosts: ImmutableList<FeaturedPostItem>,
  dispatch: (HomeEvent) -> Unit,
  feedsDispatch: (FeedsEvent) -> Unit,
  onMenuClick: (() -> Unit)?,
  playbackState: StateFlow<PlaybackState>,
  hasActiveTrack: Boolean,
  seekConfig: MediaSeekConfig,
  playbackActions: MediaPlaybackActions,
  modifier: Modifier = Modifier,
  showNowPlaying: Boolean = true,
  snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
  paneContext: HomePaneContext = HomePaneContext(),
  syncBannerState: HomeSyncBannerState = HomeSyncBannerState(),
  pendingAnchorScroll: MarkAboveScrollTarget? = null,
  pendingReaderExitPostIds: Set<String> = emptySet(),
  exitEffects: Flow<HomeEffect> = emptyFlow(),
  onAnchorScrollHandle: (MarkAboveScrollTarget) -> Unit = {},
) {
  val linkHandler = LocalLinkHandler.current
  val coroutineScope = rememberCoroutineScope()
  val density = LocalDensity.current
  val dynamicColorState = LocalDynamicColorState.current
  val ambientBackdropController = LocalAppAmbientBackdropController.current
  val postsListState = rememberLazyListState()
  val exitController = remember { PostListExitController() }
  val bulkTransitionAlpha = remember { Animatable(1f) }
  val featuredPostsPagerState =
    rememberPagerState(
      initialPage = featuredInitialPage(featuredPosts.size),
      pageCount = { featuredPagerPageCount(featuredPosts.size) },
    )
  val featuredPhaseAnchor = remember { FeaturedPhaseAnchor() }
  val featuredStructureKey =
    remember(state.activeSource?.id, state.postsType, state.postsSortOrder) { Any() }
  val currentPagerPage = featuredPostsPagerState.currentPage
  if (featuredStructureKey !== featuredPhaseAnchor.lastStructureKey) {
    featuredPhaseAnchor.lastStructureKey = featuredStructureKey
    featuredPhaseAnchor.phaseOffset = 0
    featuredPhaseAnchor.lastPosts = featuredPosts
    featuredPhaseAnchor.activePostId =
      featuredPosts
        .getOrNull(featuredActualIndex(currentPagerPage, featuredPosts.size, 0))
        ?.resolvedPost
        ?.id
  } else if (featuredPosts.size <= 1) {
    featuredPhaseAnchor.phaseOffset = 0
    featuredPhaseAnchor.lastPosts = featuredPosts
    featuredPhaseAnchor.activePostId = featuredPosts.firstOrNull()?.resolvedPost?.id
  } else if (featuredPosts !== featuredPhaseAnchor.lastPosts) {
    if (hasSameFeaturedPostOrder(featuredPhaseAnchor.lastPosts, featuredPosts)) {
      featuredPhaseAnchor.lastPosts = featuredPosts
    } else {
      val keptIndex =
        featuredPhaseAnchor.activePostId?.let { id ->
          featuredPosts.indexOfFirst { it.resolvedPost.id == id }
        } ?: -1
      val targetActual =
        if (keptIndex >= 0) {
          keptIndex
        } else {
          featuredActualIndex(
              currentPagerPage,
              featuredPhaseAnchor.lastPosts.size.coerceAtLeast(1),
              featuredPhaseAnchor.phaseOffset,
            )
            .coerceIn(0, featuredPosts.lastIndex)
        }
      featuredPhaseAnchor.phaseOffset =
        computeFeaturedPhaseOffset(currentPagerPage, targetActual, featuredPosts.size)
      featuredPhaseAnchor.lastPosts = featuredPosts
      featuredPhaseAnchor.activePostId = featuredPosts.getOrNull(targetActual)?.resolvedPost?.id
    }
  } else {
    featuredPhaseAnchor.activePostId =
      featuredPosts
        .getOrNull(
          featuredActualIndex(currentPagerPage, featuredPosts.size, featuredPhaseAnchor.phaseOffset)
        )
        ?.resolvedPost
        ?.id
  }
  val featuredPhaseOffset = featuredPhaseAnchor.phaseOffset
  val currentFeaturedPhaseOffset by rememberUpdatedState(featuredPhaseOffset)
  val currentFeaturedPosts by rememberUpdatedState(featuredPosts)
  val currentDispatch by rememberUpdatedState(dispatch)
  val currentOnAnchorScrollHandled by rememberUpdatedState(onAnchorScrollHandle)
  var programmaticScrollCount by remember { mutableIntStateOf(0) }
  val runProgrammaticScroll: suspend (suspend () -> Unit) -> Unit =
    remember(postsListState, featuredPostsPagerState) {
      { block ->
        programmaticScrollCount++
        currentDispatch(HomeEvent.SyncVisiblePosts(emptyMap()))
        try {
          block()
          withFrameNanos {}
        } finally {
          currentDispatch(
            HomeEvent.SyncVisiblePosts(
              extractVisiblePosts(
                listState = postsListState,
                featuredPosts = currentFeaturedPosts,
                featuredPostsPagerState = featuredPostsPagerState,
                featuredPhaseOffset = currentFeaturedPhaseOffset,
              )
            )
          )
          programmaticScrollCount--
        }
      }
    }
  var trackedFeaturedCount by remember { mutableIntStateOf(featuredPosts.size) }

  LaunchedEffect(featuredPostsPagerState) {
    snapshotFlow {
        Triple(
          featuredPostsPagerState.settledPage,
          featuredPostsPagerState.isScrollInProgress,
          currentFeaturedPosts,
        )
      }
      .distinctUntilChanged()
      .collect { (settledPage, isScrolling, posts) ->
        if (posts.size <= 1) {
          trackedFeaturedCount = posts.size
          return@collect
        }

        val previousCount = trackedFeaturedCount
        trackedFeaturedCount = posts.size
        val phaseOffset = currentFeaturedPhaseOffset
        val isCentered = isFeaturedVirtualPageCentered(settledPage, posts.size)
        if (previousCount <= 1 && isCentered) {
          return@collect
        }
        if (previousCount <= 1 || (!isScrolling && !isCentered)) {
          val targetActual = featuredActualIndex(settledPage, posts.size, phaseOffset)
          val targetVirtualPage = featuredInitialPage(posts.size, targetActual, phaseOffset)
          runProgrammaticScroll { featuredPostsPagerState.scrollToPage(targetVirtualPage) }
        }
      }
  }
  val showScrollToTop by
    remember(featuredPosts, posts) {
      computedStateOf {
        val hasContent = featuredPosts.isNotEmpty() || (posts()?.itemCount ?: 0) > 0
        hasContent && postsListState.firstVisibleItemIndex > 0
      }
    }
  val unreadSinceLastSync =
    remember(state.unreadSinceLastSync, state.isSyncing) {
      if (state.isSyncing) {
        state.unreadSinceLastSync?.copy(hasNewArticles = false)
      } else {
        state.unreadSinceLastSync
      }
    }

  val rootSizeClass = LocalRootWindowSizeClass.current
  val isExpandedWidth =
    rootSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
  val hasInlineNavigation =
    rootSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_LARGE_LOWER_BOUND)
  val isActiveSourceInPinnedSources =
    state.activeSource == null || state.activeSource.id in pinnedSourceIds
  val canShowBottomBar =
    platform !is Platform.Desktop &&
      !hasInlineNavigation &&
      state.showPinnedSources &&
      pinnedSourceIds.isNotEmpty() &&
      isActiveSourceInPinnedSources
  val systemDynamicDarkColors =
    if (state.themeVariant == ThemeVariant.SystemDynamic) {
      systemDynamicColorScheme(true)
    } else {
      null
    }
  val overriddenDarkColorScheme =
    remember(state.themeVariant, systemDynamicDarkColors) {
      systemDynamicDarkColors ?: state.themeVariant.getOverriddenColorScheme(true)
    }
  val showNowPlayingTrack = showNowPlaying && hasActiveTrack
  var playerPanelMode by remember { mutableStateOf(HomePlayerPanelMode.Collapsed) }
  val isPlayerPanelExpanded = playerPanelMode != HomePlayerPanelMode.Collapsed

  LaunchedEffect(showNowPlayingTrack) {
    if (!showNowPlayingTrack) {
      playerPanelMode = HomePlayerPanelMode.Collapsed
    }
  }

  LifecycleEventEffect(event = Lifecycle.Event.ON_STOP) {
    playerPanelMode = HomePlayerPanelMode.Collapsed
  }

  NavigationBackHandler(
    state = rememberNavigationEventState(NavigationEventInfo.None),
    isBackEnabled = isPlayerPanelExpanded,
  ) {
    playerPanelMode =
      when (playerPanelMode) {
        HomePlayerPanelMode.SleepTimer -> HomePlayerPanelMode.Player
        HomePlayerPanelMode.Player,
        HomePlayerPanelMode.Collapsed -> HomePlayerPanelMode.Collapsed
      }
  }

  val bottomBarScrollState =
    rememberPinnedSourcesBottomBarScrollBehavior(
      canScroll = { canShowBottomBar && !showNowPlayingTrack && !isPlayerPanelExpanded }
    )

  LaunchedEffect(canShowBottomBar) {
    if (canShowBottomBar) {
      bottomBarScrollState.state.heightOffset = 0f
    }
  }

  LaunchedEffect(showNowPlayingTrack) {
    if (showNowPlayingTrack && bottomBarScrollState.state.heightOffset != 0f) {
      animate(initialValue = bottomBarScrollState.state.heightOffset, targetValue = 0f) { value, _
        ->
        bottomBarScrollState.state.heightOffset = value
      }
    }
  }

  CommandHandler { command ->
    when (command) {
      AppCommand.RefreshFeeds -> {
        dispatch(HomeEvent.OnSwipeToRefresh)
        true
      }
      else -> false
    }
  }

  val selectedPostIndex =
    rememberPostListKeyboardSelection(
      postsProvider = posts,
      listState = postsListState,
      enabled = paneContext.shortcutsEnabled && !isPlayerPanelExpanded,
      headerOffset = 1,
      resetKey = Triple(state.activeSource?.id, state.postsType, state.postsSortOrder),
      onOpenPost = { _, post -> dispatch(HomeEvent.OnPostClicked(post)) },
      onToggleBookmark = { post -> dispatch(HomeEvent.OnPostBookmarkClick(post)) },
      onToggleRead = { post -> dispatch(HomeEvent.UpdatePostReadStatus(post.id, !post.read)) },
      onOpenInBrowser = { post -> coroutineScope.launch { linkHandler.openLink(post.link) } },
    )

  val onSourceClick =
    remember(feedsDispatch) { { feed: Source -> feedsDispatch(FeedsEvent.OnSourceClick(feed)) } }
  val onHomeSelected = remember(feedsDispatch) { { feedsDispatch(FeedsEvent.OnHomeSelected) } }
  val onPinnedSourceOrderChanged =
    remember(feedsDispatch) {
      { newPinnedSources: List<Source> ->
        feedsDispatch(FeedsEvent.OnPinnedSourcePositionChanged(newPinnedSources))
      }
    }

  LaunchedEffect(state.activeSource) {
    if (state.activeSource != state.prevActiveSource) {
      bottomBarScrollState.state.heightOffset = 0f
    }
  }

  if (state.showPostsSortFilter && !isExpandedWidth) {
    PostsPreferencesSheet(
      postsType = state.postsType,
      postsSortOrder = state.postsSortOrder,
      onApply = { postsType, postsSortOrder ->
        dispatch(HomeEvent.OnPostsSortFilterApplied(postsType, postsSortOrder))
      },
      onDismiss = { dispatch(HomeEvent.ShowPostsSortFilter(show = false)) },
    )
  }

  val backdropFadeDistancePx = with(density) { 260.dp.toPx() }
  val homeScrollVisibilityProvider =
    remember(postsListState, featuredPostsPagerState, exitController, backdropFadeDistancePx) {
      {
        val latestFeatured = currentFeaturedPosts
        if (latestFeatured.isEmpty()) {
          0f
        } else {
          val baseVisibility =
            resolveReaderBackdropScrollVisibility(
              firstVisibleItemIndex = postsListState.firstVisibleItemIndex,
              firstVisibleItemScrollOffset = postsListState.firstVisibleItemScrollOffset,
              fadeDistancePx = backdropFadeDistancePx,
            )
          val activeId =
            latestFeatured
              .getOrNull(
                featuredActualIndex(
                  virtualPage = featuredPostsPagerState.currentPage,
                  actualCount = latestFeatured.size,
                  phaseOffset = currentFeaturedPhaseOffset,
                )
              )
              ?.resolvedPost
              ?.id
          if (activeId != null && exitController.isExiting(activeId)) {
            baseVisibility * postItemCollapseAlpha(exitController.progressOf(activeId))
          } else {
            baseVisibility
          }
        }
      }
    }
  val homeBackdropAnchorPage = featuredPostsPagerState.currentPage
  val homeBackdropEntries =
    remember(featuredPosts, homeBackdropAnchorPage, featuredPhaseOffset) {
      when {
        featuredPosts.isEmpty() -> emptyList()
        featuredPosts.size == 1 -> {
          val post = featuredPosts[0].resolvedPost
          listOf(
            AmbientSourceEntry(
              page = 0,
              postId = post.id,
              spec = post.resolveHomeAmbientBackdropSpec(),
            )
          )
        }
        else -> {
          (-1..1).map { relativePage ->
            val actualIndex =
              featuredActualIndex(
                homeBackdropAnchorPage + relativePage,
                featuredPosts.size,
                featuredPhaseOffset,
              )
            val post = featuredPosts[actualIndex].resolvedPost
            AmbientSourceEntry(
              page = relativePage,
              postId = post.id,
              spec = post.resolveHomeAmbientBackdropSpec(),
            )
          }
        }
      }
    }
  val homeExactPageProvider =
    remember(featuredPostsPagerState, homeBackdropAnchorPage) {
      {
        (featuredPostsPagerState.currentPage - homeBackdropAnchorPage) +
          featuredPostsPagerState.currentPageOffsetFraction
      }
    }

  LaunchedEffect(
    ambientBackdropController,
    homeBackdropEntries,
    homeExactPageProvider,
    homeScrollVisibilityProvider,
  ) {
    if (ambientBackdropController != null) {
      if (homeBackdropEntries.isEmpty()) {
        ambientBackdropController.clearHomeSource()
      } else {
        ambientBackdropController.updateHomeSource(
          entries = homeBackdropEntries,
          exactPageProvider = homeExactPageProvider,
          scrollVisibilityProvider = homeScrollVisibilityProvider,
        )
      }
    }
  }
  DisposableEffect(ambientBackdropController) {
    onDispose { ambientBackdropController?.clearHomeSource() }
  }

  LaunchedEffect(featuredPosts.isEmpty(), state.themeVariant, ambientBackdropController) {
    if (featuredPosts.isEmpty() || state.themeVariant != ThemeVariant.Dynamic) {
      ambientBackdropController?.updateHomeSeedTransition(
        fromSeedColor = null,
        toSeedColor = null,
        progress = 0f,
      )
    }
  }

  featuredPostsPagerState.CollectItemTransition(
    featuredPosts,
    itemProvider = { index ->
      featuredPosts.getOrNull(
        featuredActualIndex(index, featuredPosts.size, currentFeaturedPhaseOffset)
      )
    },
  ) { fromItem, toItem, offset ->
    val fromSeedColor = fromItem?.seedColor?.let { Color(it) }
    val toSeedColor = toItem?.seedColor?.let { Color(it) }

    if (state.themeVariant == ThemeVariant.Dynamic) {
      if (ambientBackdropController != null) {
        ambientBackdropController.updateHomeSeedTransition(
          fromSeedColor = fromSeedColor,
          toSeedColor = toSeedColor,
          progress = offset,
        )
      } else {
        dynamicColorState.animate(
          fromSeedColor = fromSeedColor,
          toSeedColor = toSeedColor,
          progress = offset,
        )
      }
    }
  }

  val isFloatingPane = LocalIsFloatingPane.current
  val floatingBottomBarExtraPadding =
    when {
      isFloatingPane -> LocalFloatingPaneBottomBarPadding.current
      platform == Platform.Desktop -> 16.dp
      else -> 0.dp
    }
  val collapsedBottomBarHeight =
    when {
      canShowBottomBar -> PINNED_SOURCES_BOTTOM_BAR_HEIGHT
      showNowPlayingTrack -> NOW_PLAYING_BOTTOM_BAR_HEIGHT
      else -> 0.dp
    }

  Scaffold(
    modifier = modifier,
    containerColor = Color.Transparent,
    contentColor = Color.Unspecified,
  ) { scaffoldPadding ->
    Box(modifier = Modifier.fillMaxSize()) {
      val nestedScrollModifier =
        if (platform !is Platform.Desktop && !hasInlineNavigation) {
          Modifier.nestedScroll(bottomBarScrollState.nestedScrollConnection)
        } else {
          Modifier
        }

      LaunchedEffect(
        state.activeSource?.id,
        state.postsType,
        state.postsSortOrder,
        state.homeViewMode,
      ) {
        exitController.clearAll()
        bulkTransitionAlpha.snapTo(1f)
      }

      val latestPostsType by rememberUpdatedState(state.postsType)
      val latestExitingPostIds by rememberUpdatedState(state.exitingPostIds)
      val latestActiveReaderPostId by rememberUpdatedState(paneContext.activeReaderPostId)
      val latestOnReaderExitDecision by rememberUpdatedState(paneContext.onReaderExitDecision)
      val latestState by rememberUpdatedState(state)
      val latestPosts by rememberUpdatedState(posts())
      val latestFeaturedPosts by rememberUpdatedState(featuredPosts)
      LaunchedEffect(exitEffects, postsListState) {
        exitEffects.collect { effect ->
          when (effect) {
            is HomeEffect.AnimatePostExits -> {
              val currentFeaturedIds = currentFeaturedPosts.map { it.resolvedPost.id }.toSet()
              val featuredIds = effect.orderedPostIds.filter { it in currentFeaturedIds }.distinct()
              val nonFeaturedIds =
                effect.orderedPostIds.filter { it !in currentFeaturedIds }.distinct()

              if (featuredIds.isNotEmpty()) {
                val featuredExitSet = featuredIds.toSet()
                val allExitingIds = featuredExitSet + latestExitingPostIds
                val currentPosts = currentFeaturedPosts
                val currentPage = featuredPostsPagerState.currentPage
                val phaseOffset = currentFeaturedPhaseOffset
                val currentActual = featuredActualIndex(currentPage, currentPosts.size, phaseOffset)
                val activeFeaturedPostId = currentPosts.getOrNull(currentActual)?.resolvedPost?.id
                val nextVirtualPage =
                  resolveNextSurvivingFeaturedVirtualPage(
                    currentVirtualPage = currentPage,
                    featuredPosts = currentPosts,
                    exitingPostIds = allExitingIds,
                    phaseOffset = phaseOffset,
                  )

                when {
                  nextVirtualPage != null -> {
                    launch {
                      var dispatchedFinish = false
                      try {
                        if (effect.playReadBeat) {
                          delay(POST_ITEM_EXIT_READ_BEAT_MS.milliseconds)
                        }
                        val targetActual =
                          featuredActualIndex(nextVirtualPage, currentPosts.size, phaseOffset)
                        val targetPostId = currentPosts.getOrNull(targetActual)?.resolvedPost?.id
                        runProgrammaticScroll {
                          try {
                            withTimeoutOrNull(FEATURED_EXIT_SCROLL_TIMEOUT_MS) {
                              featuredPostsPagerState.animateScrollToPage(
                                page = nextVirtualPage,
                                animationSpec = floatingSpatialSpring(visibilityThreshold = 1f),
                              )
                            }
                          } finally {
                            val settledActual =
                              featuredActualIndex(
                                featuredPostsPagerState.currentPage,
                                currentFeaturedPosts.size,
                                currentFeaturedPhaseOffset,
                              )
                            val settledId =
                              currentFeaturedPosts.getOrNull(settledActual)?.resolvedPost?.id
                            if (
                              targetPostId != null &&
                                (featuredPostsPagerState.currentPage == nextVirtualPage ||
                                  settledId in allExitingIds)
                            ) {
                              featuredPhaseAnchor.activePostId = targetPostId
                            }
                            dispatchedFinish = true
                            currentDispatch(HomeEvent.FinishPostExits(featuredExitSet))
                          }
                        }
                      } finally {
                        if (!dispatchedFinish) {
                          currentDispatch(HomeEvent.FinishPostExits(featuredExitSet))
                        }
                      }
                    }
                  }
                  activeFeaturedPostId != null && activeFeaturedPostId in featuredExitSet -> {
                    exitController.startSingleExit(
                      scope = coroutineScope,
                      postId = activeFeaturedPostId,
                      playReadBeat = effect.playReadBeat,
                    ) {
                      currentDispatch(HomeEvent.FinishPostExits(featuredExitSet))
                    }
                  }
                  else -> {
                    currentDispatch(HomeEvent.FinishPostExits(featuredExitSet))
                  }
                }
              }

              if (nonFeaturedIds.isNotEmpty()) {
                val visibleNonFeaturedIds =
                  postsListState.layoutInfo.visibleItemsInfo
                    .mapNotNull { info -> (info.key as? String)?.let(PostListKey::decodePostId) }
                    .toSet()
                val visibleBatch = nonFeaturedIds.filter { it in visibleNonFeaturedIds }
                val offscreenIds = nonFeaturedIds.filter { it !in visibleNonFeaturedIds }.toSet()
                if (offscreenIds.isNotEmpty()) {
                  currentDispatch(HomeEvent.FinishPostExits(offscreenIds))
                }
                if (visibleBatch.size == 1) {
                  exitController.startSingleExit(
                    scope = coroutineScope,
                    postId = visibleBatch.first(),
                    playReadBeat = effect.playReadBeat,
                  ) { finishedId ->
                    currentDispatch(HomeEvent.FinishPostExits(setOf(finishedId)))
                  }
                } else if (visibleBatch.isNotEmpty()) {
                  exitController.startBatchExit(
                    scope = coroutineScope,
                    orderedVisiblePostIds = visibleBatch,
                    playReadBeat = effect.playReadBeat,
                    onEachFinished = { finishedId ->
                      currentDispatch(HomeEvent.FinishPostExits(setOf(finishedId)))
                    },
                  )
                }
              }
            }
            HomeEffect.AnimateBulkListExit -> {
              launch {
                bulkTransitionAlpha.animateTo(0f, animationSpec = FloatingExitEffectSpec)
                delay(140.milliseconds)
                withFrameNanos {}
                bulkTransitionAlpha.animateTo(1f, animationSpec = FloatingEnterEffectSpec)
              }
            }
            is HomeEffect.CancelPostExits -> {
              exitController.cancelExits(effect.postIds)
              if (bulkTransitionAlpha.value < 1f) {
                launch {
                  bulkTransitionAlpha.animateTo(1f, animationSpec = FloatingEnterEffectSpec)
                }
              }
            }
            HomeEffect.SyncReaderOnPostExit.CloseReader -> {
              latestOnReaderExitDecision(ReaderExitDecision.CloseReader)
            }
            is HomeEffect.SyncReaderOnPostExit.AdvanceIfActiveExited -> {
              val snapshot = latestPosts?.itemSnapshotList
              val decision =
                if (snapshot == null) {
                  if (
                    !latestActiveReaderPostId.isNullOrBlank() &&
                      latestActiveReaderPostId in effect.exitedPostIds
                  ) {
                    ReaderExitDecision.CloseReader
                  } else {
                    ReaderExitDecision.KeepCurrent
                  }
                } else {
                  resolveReaderExitDecision(
                    placeholdersBefore = snapshot.placeholdersBefore,
                    items = snapshot.items,
                    activeReaderPostId = latestActiveReaderPostId,
                    newlyExitingPostIds = effect.exitedPostIds,
                    alreadyExitingPostIds = latestExitingPostIds - effect.exitedPostIds,
                    requireUnread =
                      latestPostsType == dev.sasikanth.rss.reader.core.model.local.PostsType.UNREAD,
                    anchorPostId = effect.anchorPostId,
                    allBeforeAnchorRemoved = effect.allBeforeAnchorRemoved,
                  )
                }
              latestOnReaderExitDecision(decision)
            }
            else -> Unit
          }
        }
      }

      LaunchedEffect(pendingReaderExitPostIds, state.postsType) {
        if (pendingReaderExitPostIds.isEmpty()) return@LaunchedEffect
        withFrameNanos {}
        if (latestPostsType != dev.sasikanth.rss.reader.core.model.local.PostsType.UNREAD) {
          currentDispatch(HomeEvent.StartReaderPostExits(emptySet(), pendingReaderExitPostIds))
          return@LaunchedEffect
        }
        val visibleFeaturedIds = currentFeaturedPosts.map { it.resolvedPost.id }.toSet()
        val visibleListIds =
          postsListState.layoutInfo.visibleItemsInfo
            .mapNotNull { info -> (info.key as? String)?.let(PostListKey::decodePostId) }
            .toSet()
        val visiblePendingIds =
          pendingReaderExitPostIds
            .filter { it in visibleFeaturedIds || it in visibleListIds }
            .toSet()
        currentDispatch(HomeEvent.StartReaderPostExits(visiblePendingIds, pendingReaderExitPostIds))
      }

      val contentBottomPadding =
        scaffoldPadding.calculateBottomPadding() +
          collapsedBottomBarHeight +
          if (collapsedBottomBarHeight > 0.dp) floatingBottomBarExtraPadding else 0.dp

      HomeScreenContentScaffold(
        modifier = Modifier.then(nestedScrollModifier),
        bottomPadding = contentBottomPadding,
        homeTopAppBar = {
          HomeTopAppBar(
            source = latestState.activeSource,
            postsType = latestState.postsType,
            postsSortOrder = latestState.postsSortOrder,
            showPostsSortFilter = latestState.showPostsSortFilter,
            listState = postsListState,
            hasUnreadPosts = latestState.hasUnreadPosts,
            confirmMarkAllAsRead = latestState.confirmMarkAllAsRead,
            showBackButton =
              !hasInlineNavigation &&
                !paneContext.isFoldablePaneLayout &&
                latestState.activeSource != null,
            isDrawerOpen = paneContext.isDrawerOpen,
            onMenuClick = if (hasInlineNavigation) null else onMenuClick,
            onBackClick = onHomeSelected,
            onShowPostsSortFilter = { dispatch(HomeEvent.ShowPostsSortFilter(true)) },
            onApplyPostsSortFilter = { postsType, postsSortOrder ->
              dispatch(HomeEvent.OnPostsSortFilterApplied(postsType, postsSortOrder))
            },
            onDismissPostsSortFilter = { dispatch(HomeEvent.ShowPostsSortFilter(show = false)) },
            onMarkPostsAsRead = { dispatch(HomeEvent.MarkPostsAsRead(it)) },
          )
        },
        body = { paddingValues ->
          val featuredPosts = latestFeaturedPosts
          val state = latestState
          val posts = latestPosts

          val topPadding = paddingValues.calculateTopPadding()
          val topOffset = remember(topPadding, density) { with(density) { topPadding.roundToPx() } }

          var featuredPostsLoaded by remember { mutableStateOf(false) }
          LaunchedEffect(featuredPosts.isNotEmpty()) {
            if (featuredPosts.isNotEmpty()) {
              featuredPostsLoaded = true
            }
          }

          LaunchedEffect(pendingAnchorScroll) {
            val request = pendingAnchorScroll ?: return@LaunchedEffect
            try {
              val destination =
                withTimeoutOrNull(1_000) {
                  snapshotFlow {
                      val featured = latestFeaturedPosts
                      val featuredIdx =
                        featured.indexOfFirst {
                          it.resolvedPost.id == request.anchor.id &&
                            it.resolvedPost.sourceId == request.anchor.sourceId
                        }
                      if (featuredIdx >= 0) {
                        val hasMarkedBefore =
                          (0 until featuredIdx).any { i ->
                            val p = featured[i].resolvedPost
                            PostKey(p.id, p.sourceId) in request.markedPosts
                          }
                        if (!hasMarkedBefore) {
                          return@snapshotFlow AnchorScrollDestination.Featured(featuredIdx)
                        }
                      }

                      val snapshot = latestPosts?.itemSnapshotList ?: return@snapshotFlow null
                      val itemIndex =
                        snapshot.items.indexOfFirst {
                          it.id == request.anchor.id && it.sourceId == request.anchor.sourceId
                        }
                      if (itemIndex >= 0) {
                        val hasMarkedBeforeInList =
                          snapshot.placeholdersBefore > 0 ||
                            (0 until itemIndex).any { i ->
                              val p = snapshot.items[i]
                              PostKey(p.id, p.sourceId) in request.markedPosts
                            }
                        val hasMarkedInFeatured =
                          featured.any { f ->
                            val p = f.resolvedPost
                            PostKey(p.id, p.sourceId) in request.markedPosts
                          }
                        if (!hasMarkedBeforeInList && !hasMarkedInFeatured) {
                          return@snapshotFlow AnchorScrollDestination.ListItem(
                            listIndex = snapshot.placeholdersBefore + itemIndex + 1,
                            hasFeaturedPosts = featured.isNotEmpty(),
                          )
                        }
                      }
                      null
                    }
                    .filterNotNull()
                    .first()
                }

              if (destination != null) {
                runProgrammaticScroll {
                  when (destination) {
                    is AnchorScrollDestination.Featured -> {
                      postsListState.scrollToItem(0)
                      featuredPostsPagerState.scrollToPage(
                        nearestFeaturedVirtualPage(
                          currentVirtualPage = featuredPostsPagerState.currentPage,
                          targetActualIndex = destination.page,
                          actualCount = latestFeaturedPosts.size,
                          phaseOffset = currentFeaturedPhaseOffset,
                        )
                      )
                    }
                    is AnchorScrollDestination.ListItem -> {
                      if (destination.hasFeaturedPosts) {
                        postsListState.scrollToItem(
                          destination.listIndex,
                          scrollOffset = -topOffset,
                        )
                      } else if (destination.listIndex <= 1) {
                        postsListState.scrollToItem(0)
                      } else {
                        postsListState.scrollToItem(destination.listIndex)
                      }
                    }
                  }
                }
              }
            } finally {
              currentOnAnchorScrollHandled(request)
            }
          }

          LaunchedEffect(
            state.activePostId,
            state.activePostIndex,
            state.activePostScrollOffset,
            featuredPostsLoaded,
          ) {
            val activePostId = state.activePostId
            val activePostIndex = state.activePostIndex
            val savedScrollOffset = state.activePostScrollOffset
            val numberOfFeaturedPosts = featuredPosts.size
            val targetIsFeatured =
              activePostIndex < numberOfFeaturedPosts && numberOfFeaturedPosts > 0

            val isReturningExitingPost =
              activePostId != null &&
                (activePostId in pendingReaderExitPostIds ||
                  activePostId in state.exitingPostIds ||
                  exitController.isExiting(activePostId))
            if (isReturningExitingPost) {
              val isVisibleInFeatured =
                featuredPosts.any { it.resolvedPost.id == activePostId } &&
                  postsListState.firstVisibleItemIndex == 0
              val isVisibleInList =
                postsListState.layoutInfo.visibleItemsInfo.any { info ->
                  (info.key as? String)?.let(PostListKey::decodePostId) == activePostId
                }
              if (isVisibleInFeatured || isVisibleInList) {
                return@LaunchedEffect
              }
            }

            val waitForPosts =
              shouldWaitForPostsBeforeRestoreScroll(targetIsFeatured, savedScrollOffset)
            snapshotFlow { !waitForPosts || (latestPosts?.itemCount ?: 0) > 0 }.first { it }

            snapshotFlow { postsListState.isScrollInProgress }.first { !it }

            val snapshotList = latestPosts?.itemSnapshotList
            val (featuredIndexById, listIndexById) =
              withContext(Dispatchers.Default) {
                val featuredIndex =
                  if (activePostId != null) {
                    featuredPosts.indexOfFirst { it.resolvedPost.id == activePostId }
                  } else {
                    -1
                  }
                val listIndex =
                  if (activePostId != null && featuredIndex == -1) {
                    snapshotList?.let { snapshot ->
                      val itemIndex = snapshot.items.indexOfFirst { it.id == activePostId }
                      // Plus one because the featured section always occupies LazyColumn item 0
                      if (itemIndex >= 0) snapshot.placeholdersBefore + itemIndex + 1 else null
                    }
                  } else {
                    null
                  }
                featuredIndex to listIndex
              }

            when {
              featuredIndexById >= 0 -> {
                val currentActualFeaturedPage =
                  featuredActualIndex(
                    featuredPostsPagerState.currentPage,
                    numberOfFeaturedPosts,
                    currentFeaturedPhaseOffset,
                  )
                if (
                  !shouldSkipFeaturedPostRestoreScroll(
                    savedScrollOffset = savedScrollOffset,
                    firstVisibleItemIndex = postsListState.firstVisibleItemIndex,
                    currentFeaturedPage = currentActualFeaturedPage,
                    targetFeaturedIndex = featuredIndexById,
                  )
                ) {
                  runProgrammaticScroll {
                    postsListState.scrollToItem(0, scrollOffset = -(savedScrollOffset ?: 0))
                    featuredPostsPagerState.scrollToPage(
                      nearestFeaturedVirtualPage(
                        currentVirtualPage = featuredPostsPagerState.currentPage,
                        targetActualIndex = featuredIndexById,
                        actualCount = numberOfFeaturedPosts,
                        phaseOffset = currentFeaturedPhaseOffset,
                      )
                    )
                  }
                }
              }
              listIndexById != null -> {
                val layoutInfo = postsListState.layoutInfo
                val visibleItems =
                  layoutInfo.visibleItemsInfo.map { it.index to (it.offset..(it.offset + it.size)) }
                if (
                  !shouldSkipListPostRestoreScroll(
                    savedScrollOffset = savedScrollOffset,
                    targetIndex = listIndexById,
                    visibleItems = visibleItems,
                    viewportTop = maxOf(layoutInfo.viewportStartOffset, topOffset),
                    viewportBottom = layoutInfo.viewportEndOffset,
                  )
                ) {
                  runProgrammaticScroll {
                    postsListState.scrollToItem(
                      listIndexById,
                      scrollOffset = -(savedScrollOffset ?: topOffset),
                    )
                  }
                }
              }
              targetIsFeatured -> {
                runProgrammaticScroll {
                  postsListState.scrollToItem(0, scrollOffset = -(savedScrollOffset ?: 0))
                  featuredPostsPagerState.scrollToPage(
                    nearestFeaturedVirtualPage(
                      currentVirtualPage = featuredPostsPagerState.currentPage,
                      targetActualIndex = activePostIndex,
                      actualCount = numberOfFeaturedPosts,
                      phaseOffset = currentFeaturedPhaseOffset,
                    )
                  )
                }
              }
              else -> {
                val adjustedIndex = (activePostIndex - numberOfFeaturedPosts + 1).coerceAtLeast(0)

                runProgrammaticScroll {
                  postsListState.scrollToItem(
                    adjustedIndex,
                    scrollOffset = -(savedScrollOffset ?: topOffset),
                  )
                }
              }
            }
          }

          val saveVisibleItemIndex =
            remember(postsListState, featuredPostsPagerState) {
              {
                val firstVisibleItem = postsListState.layoutInfo.visibleItemsInfo.firstOrNull()
                if (firstVisibleItem != null) {
                  currentDispatch(
                    HomeEvent.OnScreenStopped(
                      firstVisibleItemIndex = firstVisibleItem.index,
                      firstVisibleItemKey = firstVisibleItem.key as? String,
                      firstVisibleItemOffset = firstVisibleItem.offset,
                      settledPage =
                        featuredActualIndex(
                            featuredPostsPagerState.settledPage,
                            currentFeaturedPosts.size,
                            currentFeaturedPhaseOffset,
                          )
                          .coerceAtLeast(0),
                    )
                  )
                }
              }
            }

          LifecycleEventEffect(event = Lifecycle.Event.ON_START) {
            currentDispatch(HomeEvent.OnScreenStarted)
          }

          LifecycleEventEffect(event = Lifecycle.Event.ON_STOP) { saveVisibleItemIndex() }

          DisposableEffect(Unit) { onDispose { saveVisibleItemIndex() } }

          val pullToRefreshState = rememberPullToRefreshState()

          val hasNoContent by
            remember(featuredPosts, posts) {
              computedStateOf { featuredPosts.isEmpty() && (posts?.itemCount ?: 0) == 0 }
            }
          val hasActiveExits =
            exitController.hasActiveExits ||
              state.exitingPostIds.isNotEmpty() ||
              (state.postsType == dev.sasikanth.rss.reader.core.model.local.PostsType.UNREAD &&
                pendingReaderExitPostIds.isNotEmpty())
          val showEmptyState = hasNoContent && !hasActiveExits

          val currentOnPostsAvailabilityChanged by
            rememberUpdatedState(paneContext.onPostsAvailabilityChange)
          val currentOnAutoSelectFirstPost by
            rememberUpdatedState(paneContext.onAutoSelectFirstPost)
          val availability =
            when {
              state.hasFeeds == false -> PaneContentAvailability.Empty
              state.hasFeeds == null || posts == null -> PaneContentAvailability.Loading
              featuredPosts.isNotEmpty() || posts.itemCount > 0 -> PaneContentAvailability.HasPosts
              showEmptyState && hasNoContent && posts.loadState.refresh is LoadState.NotLoading ->
                PaneContentAvailability.Empty
              else -> PaneContentAvailability.Loading
            }
          LaunchedEffect(availability) { currentOnPostsAvailabilityChanged(availability) }

          LaunchedEffect(
            paneContext.canAutoSelectFirstPost,
            state.hasFeeds,
            state.activeSource?.id,
            state.postsType,
            state.postsSortOrder,
            posts,
          ) {
            if (!paneContext.canAutoSelectFirstPost || posts == null || state.hasFeeds != true) {
              return@LaunchedEffect
            }
            withTimeoutOrNull(120) {
              snapshotFlow { posts.loadState.refresh is LoadState.Loading }.first { it }
            }
            val activeSource = state.activeSource
            val firstPost =
              snapshotFlow {
                  if (posts.loadState.refresh is LoadState.NotLoading && posts.itemCount > 0) {
                    val snapshot = posts.itemSnapshotList
                    val exitingIds = latestState.exitingPostIds
                    val requireUnread =
                      latestState.postsType ==
                        dev.sasikanth.rss.reader.core.model.local.PostsType.UNREAD
                    val loadedIdx =
                      snapshot.items.indexOfFirst { candidate ->
                        postMatchesActiveSource(candidate, activeSource) &&
                          candidate.id !in exitingIds &&
                          (!requireUnread || !candidate.read)
                      }
                    if (loadedIdx >= 0) {
                      (snapshot.placeholdersBefore + loadedIdx) to snapshot.items[loadedIdx]
                    } else {
                      null
                    }
                  } else {
                    null
                  }
                }
                .filterNotNull()
                .first()
            currentOnAutoSelectFirstPost(firstPost.first, firstPost.second)
          }

          when {
            state.hasFeeds == null || posts == null -> {
              // no-op
            }
            !state.hasFeeds -> {
              PullToRefreshContent(
                pullToRefreshState = pullToRefreshState,
                isRefreshing = state.isSyncing,
                isError = syncBannerState.syncError != null,
                errorKey = syncBannerState.syncError,
                onErrorClick = syncBannerState.onSyncErrorClick,
                onErrorDismiss = syncBannerState.onSyncErrorDismiss,
                enabled = false,
                paddingValues = paddingValues,
                onRefresh = { dispatch(HomeEvent.OnSwipeToRefresh) },
              ) {
                NoFeeds(
                  onNoFeedsSwipe = { onMenuClick?.invoke() },
                  onAddFeedClick = { feedsDispatch(FeedsEvent.OnNewFeedClicked) },
                )
              }
            }
            else -> {
              val scrollbarHoverState = rememberScrollbarHoverState()
              PullToRefreshContent(
                pullToRefreshState = pullToRefreshState,
                isRefreshing = state.isSyncing,
                isError = syncBannerState.syncError != null,
                errorKey = syncBannerState.syncError,
                onErrorClick = syncBannerState.onSyncErrorClick,
                onErrorDismiss = syncBannerState.onSyncErrorDismiss,
                paddingValues = paddingValues,
                onRefresh = { dispatch(HomeEvent.OnSwipeToRefresh) },
                modifier = Modifier.trackScrollbarHover(scrollbarHoverState),
              ) {
                if (!showEmptyState) {
                  val topFadeDistancePx = with(density) { 56.dp.toPx() }
                  val bottomFadeHeightPx = with(density) { 96.dp.toPx() }
                  val topAlphaProvider =
                    remember(postsListState) {
                      {
                        if (postsListState.firstVisibleItemIndex == 0) {
                          (postsListState.firstVisibleItemScrollOffset / 200f).coerceIn(0f, 1f)
                        } else {
                          1f
                        }
                      }
                    }
                  val isFloatingPane = LocalIsFloatingPane.current
                  val hasFeaturedPosts = featuredPosts.isNotEmpty()
                  val useAlphaCutoutTopProvider =
                    remember(isFloatingPane, hasFeaturedPosts, homeScrollVisibilityProvider) {
                      {
                        !isFloatingPane &&
                          hasFeaturedPosts &&
                          homeScrollVisibilityProvider() > 0.001f
                      }
                    }
                  val listScrimModifier =
                    Modifier.fillMaxSize()
                      .verticalAlphaEdgeFade(
                        topFadeSolidPx = topOffset.toFloat(),
                        topFadeDistancePx = topFadeDistancePx,
                        topAlphaProvider = topAlphaProvider,
                        bottomFadeHeightPx = bottomFadeHeightPx,
                        bottomAlphaProvider = { 1f },
                        useAlphaCutoutTopProvider = useAlphaCutoutTopProvider,
                      )
                  PostsList(
                    paddingValues = paddingValues,
                    featuredPosts = featuredPosts,
                    listState = postsListState,
                    featuredPostsPagerState = featuredPostsPagerState,
                    homeViewMode = state.homeViewMode,
                    postsType = state.postsType,
                    postsSortOrder = state.postsSortOrder,
                    activeSourceId = state.activeSource?.id,
                    markAsReadOn = state.markAsReadOn,
                    posts = { posts },
                    markFeaturedPostAsReadOnScroll = {
                      dispatch(HomeEvent.MarkFeaturedPostsAsRead(it))
                    },
                    onVisiblePostsChange = {
                      visiblePosts,
                      firstVisibleItemIndex,
                      isProgrammaticScroll ->
                      dispatch(
                        HomeEvent.OnVisiblePostsChanged(
                          visiblePosts = visiblePosts,
                          firstVisibleItemIndex = firstVisibleItemIndex,
                          isProgrammaticScroll = isProgrammaticScroll,
                        )
                      )
                    },
                    onPostClick = { post, _ -> dispatch(HomeEvent.OnPostClicked(post)) },
                    onFeaturedPostClick = { post -> dispatch(HomeEvent.OnPostClicked(post)) },
                    onPostBookmarkClick = { dispatch(HomeEvent.OnPostBookmarkClick(it)) },
                    onPostCommentsClick = { commentsLink ->
                      coroutineScope.launch { linkHandler.openLink(commentsLink) }
                    },
                    onPostSourceClick = { feedId ->
                      dispatch(HomeEvent.OnPostSourceClicked(feedId))
                    },
                    updateReadStatus = { postId, updatedReadStatus ->
                      dispatch(HomeEvent.UpdatePostReadStatus(postId, updatedReadStatus))
                    },
                    onMarkAboveAsRead = { post, visibleAbove, hasOffscreenAbove ->
                      dispatch(
                        HomeEvent.MarkPostsAboveAsRead(
                          post = post,
                          visiblePostIdsAbove = visibleAbove,
                          hasOffscreenPostsAbove = hasOffscreenAbove,
                        )
                      )
                    },
                    onMarkBelowAsRead = { post, visibleBelow ->
                      dispatch(
                        HomeEvent.MarkPostsBelowAsRead(
                          post = post,
                          visiblePostIdsBelow = visibleBelow,
                        )
                      )
                    },
                    exitController = exitController,
                    activeReaderPostId =
                      if (isExpandedWidth) paneContext.activeReaderPostId else null,
                    selectedPostIndex = selectedPostIndex,
                    featuredPhaseOffset = featuredPhaseOffset,
                    isProgrammaticScroll = { programmaticScrollCount > 0 },
                    listAlphaProvider = { bulkTransitionAlpha.value },
                    onScrollStateChange = paneContext.onScrollStateChange,
                    modifier = listScrimModifier,
                  )

                  VerticalScrollbar(
                    listState = postsListState,
                    hoverState = scrollbarHoverState,
                    modifier =
                      Modifier.align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .padding(
                          top = topPadding + 4.dp,
                          bottom = paddingValues.calculateBottomPadding() + 8.dp,
                          end = 3.dp,
                        ),
                  )
                }

                AnimatedVisibility(
                  visible = showEmptyState,
                  enter = lightEnterVertical(),
                  exit = fadeOut(animationSpec = FloatingExitEffectSpec),
                  modifier = Modifier.fillMaxSize(),
                ) {
                  NoNewPosts()
                }
              }
            }
          }
        },
      )

      val revealTopOfList =
        remember(coroutineScope, bottomBarScrollState, postsListState, runProgrammaticScroll) {
          {
            coroutineScope.launch {
              launch {
                animate(initialValue = bottomBarScrollState.state.heightOffset, targetValue = 0f) {
                  value,
                  _ ->
                  bottomBarScrollState.state.heightOffset = value
                }
              }
              runProgrammaticScroll { postsListState.animateScrollToItem(0) }
            }
            Unit
          }
        }

      val bottomOverlayModifier =
        remember(
          canShowBottomBar,
          collapsedBottomBarHeight,
          bottomBarScrollState,
          floatingBottomBarExtraPadding,
        ) {
          Modifier.navigationBarsPadding()
            .padding(bottom = collapsedBottomBarHeight + floatingBottomBarExtraPadding)
            .graphicsLayer {
              translationY =
                if (canShowBottomBar) {
                  bottomBarScrollState.state.heightOffset
                    .unaryMinus()
                    .coerceAtMost(PINNED_SOURCES_BOTTOM_BAR_HEIGHT.toPx())
                } else {
                  0f
                }
            }
        }

      NewArticlesScrollToTopButton(
        unreadSinceLastSync = unreadSinceLastSync,
        canShowScrollToTop = showScrollToTop,
        suppress = { snackbarHostState.currentSnackbarData != null || isPlayerPanelExpanded },
        modifier = bottomOverlayModifier,
        onLoadNewArticlesClick = {
          revealTopOfList()
          dispatch(HomeEvent.LoadNewArticlesClick)
        },
      ) {
        revealTopOfList()
      }

      SnackbarHost(
        hostState = snackbarHostState,
        modifier =
          bottomOverlayModifier.align(Alignment.BottomCenter).widthIn(max = BOTTOM_BAR_MAX_WIDTH),
      ) { snackbarData ->
        Snackbar(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
          shape = MaterialTheme.shapes.large,
          content = {
            Text(
              text = snackbarData.visuals.message,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          },
          action = {
            snackbarData.visuals.actionLabel?.let { actionLabel ->
              TextButton(
                onClick = { snackbarData.performAction() },
                colors =
                  ButtonDefaults.textButtonColors(
                    contentColor = AppTheme.colorScheme.inversePrimary
                  ),
                shape = MaterialTheme.shapes.medium,
              ) {
                Text(text = actionLabel, style = MaterialTheme.typography.labelLarge)
              }
            }
          },
          containerColor = AppTheme.colorScheme.inverseSurface,
          contentColor = AppTheme.colorScheme.inverseOnSurface,
        )
      }

      if (isPlayerPanelExpanded) {
        Box(
          modifier =
            Modifier.fillMaxSize().pointerInput(Unit) {
              detectTapGestures { playerPanelMode = HomePlayerPanelMode.Collapsed }
            }
        )
      }

      HomeBottomBar(
        modifier = Modifier.align(Alignment.BottomCenter),
        canShowBottomBar = canShowBottomBar,
        showNowPlaying = showNowPlaying,
        hasActiveTrack = hasActiveTrack,
        panelMode = playerPanelMode,
        onPanelModeChange = { playerPanelMode = it },
        overriddenDarkColorScheme = overriddenDarkColorScheme,
        feedsStateFlow = feedsStateFlow,
        onSourceClick = onSourceClick,
        onHomeSelect = onHomeSelected,
        onPinnedSourceOrderChange = onPinnedSourceOrderChanged,
        bottomBarScrollState = bottomBarScrollState,
        playbackState = playbackState,
        seekConfig = seekConfig,
        playbackActions = playbackActions,
      )
    }
  }
}

private class FeaturedPhaseAnchor {
  var phaseOffset: Int = 0
  var lastPosts: List<FeaturedPostItem> = emptyList()
  var activePostId: String? = null
  var lastStructureKey: Any? = null
}

private const val BOTTOM_SCRIM_FRACTION = 0.15f
private const val FEATURED_EXIT_SCROLL_TIMEOUT_MS = 650L

@Preview(locale = "en")
@Composable
private fun HomePreview() {
  AppTheme {
    HomeContent(
      state = HomeState.default(),
      pinnedSourceIds = persistentSetOf(),
      feedsStateFlow = remember { MutableStateFlow(FeedsState.DEFAULT) },
      posts = { null },
      featuredPosts = persistentListOf(),
      dispatch = {},
      feedsDispatch = {},
      onMenuClick = {},
      playbackState = remember { MutableStateFlow(PlaybackState.Idle) },
      hasActiveTrack = false,
      seekConfig = MediaSeekConfig(),
      playbackActions = MediaPlaybackActions(),
    )
  }
}
