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

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.app.LocalFloatingPaneBottomBarPadding
import dev.sasikanth.rss.reader.app.LocalIsFloatingPane
import dev.sasikanth.rss.reader.app.LocalSnackbarHostState
import dev.sasikanth.rss.reader.commands.AppCommand
import dev.sasikanth.rss.reader.commands.CommandHandler
import dev.sasikanth.rss.reader.components.EInkListPaginationBar
import dev.sasikanth.rss.reader.components.E_INK_LIST_PAGINATION_BAR_HEIGHT
import dev.sasikanth.rss.reader.core.model.local.FeaturedPostItem
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.data.repository.HomeViewMode
import dev.sasikanth.rss.reader.data.sync.SyncState
import dev.sasikanth.rss.reader.feeds.FeedsEvent
import dev.sasikanth.rss.reader.feeds.FeedsState
import dev.sasikanth.rss.reader.feeds.FeedsViewModel
import dev.sasikanth.rss.reader.home.HomeEffect
import dev.sasikanth.rss.reader.home.HomeEvent
import dev.sasikanth.rss.reader.home.HomeState
import dev.sasikanth.rss.reader.home.HomeViewModel
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.ui.HomePlayerPanelMode
import dev.sasikanth.rss.reader.media.ui.MediaPlaybackActions
import dev.sasikanth.rss.reader.media.ui.MediaSeekConfig
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalAppAmbientBackdropController
import dev.sasikanth.rss.reader.ui.LocalDynamicColorState
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.getOverriddenColorScheme
import dev.sasikanth.rss.reader.ui.systemDynamicColorScheme
import dev.sasikanth.rss.reader.utils.CollectItemTransition
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.LocalRootWindowSizeClass
import dev.sasikanth.rss.reader.utils.NOW_PLAYING_BOTTOM_BAR_HEIGHT
import dev.sasikanth.rss.reader.utils.PINNED_SOURCES_BOTTOM_BAR_HEIGHT
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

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

  HomeScreenEffects(
    effects = viewModel.effects,
    openPost = viewModel.openPost,
    snackbarHostState = snackbarHostState,
    onOpenPost = openPost,
    onPendingAnchorScroll = { pendingAnchorScroll = it },
    onExitEffect = { exitEffects.tryEmit(it) },
    onUndoMarkPostsAsRead = { viewModel.dispatch(HomeEvent.UndoMarkPostsAsRead(it)) },
  )

  // Keyed to the window, not the pane, so the featured section stays hidden when this
  // screen is squeezed into a split's list pane.
  val rootSizeClass = LocalRootWindowSizeClass.current
  val isEInkMode = LocalEInkMode.current.enabled
  val forceShowAllPosts =
    isEInkMode ||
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
      resolveAnchorHomeIndex = viewModel::resolveAnchorHomeIndex,
    )

    val dialogError = syncErrorDialogException
    if (dialogError != null) {
      HomeSyncErrorDialog(
        exception = dialogError,
        onRetry = {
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
  resolveAnchorHomeIndex: suspend (postId: String, fallbackIndex: Int) -> Int = { _, fallback ->
    fallback
  },
) {
  val linkHandler = LocalLinkHandler.current
  val coroutineScope = rememberCoroutineScope()
  val density = LocalDensity.current
  val eInkMode = LocalEInkMode.current
  val isEInkMode = eInkMode.enabled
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
  val scrollAnchorCapturer = remember { ScrollAnchorCapturer() }
  val featuredPhaseOffsetBox = remember { FeaturedPhaseOffsetBox() }
  val currentFeaturedPosts by rememberUpdatedState(featuredPosts)
  val currentDispatch by rememberUpdatedState(dispatch)
  val currentOnAnchorScrollHandled by rememberUpdatedState(onAnchorScrollHandle)
  val currentResolveAnchorHomeIndex by rememberUpdatedState(resolveAnchorHomeIndex)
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
                featuredPhaseOffset = featuredPhaseOffsetBox.value,
              )
            )
          )
          programmaticScrollCount--
        }
      }
    }
  val featuredPhaseState =
    rememberFeaturedPagerPhaseState(
      featuredPostsPagerState = featuredPostsPagerState,
      featuredPosts = featuredPosts,
      activeSourceId = state.activeSource?.id,
      postsType = state.postsType,
      postsSortOrder = state.postsSortOrder,
      runProgrammaticScroll = runProgrammaticScroll,
    )
  val featuredPhaseOffset = featuredPhaseState.phaseOffset
  featuredPhaseOffsetBox.value = featuredPhaseOffset
  val currentFeaturedPhaseOffset by rememberUpdatedState(featuredPhaseOffset)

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
    !isEInkMode &&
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
    rememberHomeBottomBarScrollState(
      canShowBottomBar = canShowBottomBar,
      showNowPlayingTrack = showNowPlayingTrack,
      isPlayerPanelExpanded = isPlayerPanelExpanded,
      scrollResetVersion = state.scrollResetVersion,
    )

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

  val homeScrollVisibilityProvider =
    rememberHomeBackdropScrollVisibility(
      postsListState = postsListState,
      featuredPostsPagerState = featuredPostsPagerState,
      featuredPosts = featuredPosts,
      featuredPhaseOffset = featuredPhaseOffset,
      exitController = exitController,
    )

  HomeAmbientBackdropEffect(
    featuredPosts = featuredPosts,
    featuredPostsPagerState = featuredPostsPagerState,
    featuredPhaseOffset = featuredPhaseOffset,
    themeVariant = state.themeVariant,
    scrollVisibilityProvider = homeScrollVisibilityProvider,
  )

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

      val latestState by rememberUpdatedState(state)
      val latestPosts by rememberUpdatedState(posts())
      val latestFeaturedPosts by rememberUpdatedState(featuredPosts)

      HomePostExitEffects(
        state = state,
        featuredPosts = featuredPosts,
        postsListState = postsListState,
        featuredPostsPagerState = featuredPostsPagerState,
        bulkTransitionAlpha = bulkTransitionAlpha,
        pendingReaderExitPostIds = pendingReaderExitPostIds,
        exitEffects = exitEffects,
        bindings =
          HomePostExitBindings(
            postsProvider = { latestPosts },
            featuredPhaseOffset = featuredPhaseOffset,
            exitController = exitController,
            activeReaderPostId = paneContext.activeReaderPostId,
            runProgrammaticScroll = runProgrammaticScroll,
            onFeaturedTargetPostSelect = featuredPhaseState::setActivePostId,
            onReaderExitDecision = paneContext.onReaderExitDecision,
            dispatch = { currentDispatch(it) },
          ),
      )

      val eInkMode = LocalEInkMode.current
      val showEInkPaginationBar = eInkMode.enabled && eInkMode.showListPaginationBar
      val contentBottomPadding =
        scaffoldPadding.calculateBottomPadding() +
          collapsedBottomBarHeight +
          (if (showEInkPaginationBar) E_INK_LIST_PAGINATION_BAR_HEIGHT else 0.dp) +
          (if (showEInkPaginationBar && showNowPlayingTrack) 12.dp else 0.dp) +
          if (collapsedBottomBarHeight > 0.dp) floatingBottomBarExtraPadding else 0.dp
      val homeTopBarHeightPx = remember { mutableIntStateOf(0) }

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
            isSyncing = latestState.isSyncing,
            onRefreshClick = { dispatch(HomeEvent.OnSwipeToRefresh) },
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
          SideEffect { homeTopBarHeightPx.intValue = topOffset }
          val contentBottomPaddingPx =
            with(density) { paddingValues.calculateBottomPadding().roundToPx() }

          HomeScrollRestoreEffect(
            state = state,
            featuredPosts = featuredPosts,
            postsListState = postsListState,
            featuredPostsPagerState = featuredPostsPagerState,
            topOffsetPx = topOffset,
            contentBottomPaddingPx = contentBottomPaddingPx,
            pendingAnchorScroll = pendingAnchorScroll,
            bindings =
              HomeScrollRestoreBindings(
                postsProvider = { latestPosts },
                featuredPhaseOffset = featuredPhaseOffset,
                isProgrammaticScroll = { programmaticScrollCount > 0 },
                pendingReaderExitPostIds = pendingReaderExitPostIds,
                exitController = exitController,
                runProgrammaticScroll = runProgrammaticScroll,
                dispatch = { currentDispatch(it) },
                onAnchorScrollHandled = { currentOnAnchorScrollHandled(it) },
                resolveAnchorHomeIndex = { postId, fallback ->
                  currentResolveAnchorHomeIndex(postId, fallback)
                },
                registerCaptureAnchor = { callback -> scrollAnchorCapturer.capture = callback },
                registerResetToTop = { callback -> scrollAnchorCapturer.resetToTop = callback },
              ),
          )

          HomeFeedBody(
            state = state,
            posts = posts,
            featuredPosts = featuredPosts,
            paddingValues = paddingValues,
            topOffsetPx = topOffset,
            syncBannerState = syncBannerState,
            listContext =
              HomeFeedListContext(
                postsListState = postsListState,
                featuredPostsPagerState = featuredPostsPagerState,
                exitController = exitController,
                pendingReaderExitPostIds = pendingReaderExitPostIds,
                activeReaderPostId = if (isExpandedWidth) paneContext.activeReaderPostId else null,
                selectedPostIndex = selectedPostIndex,
                featuredPhaseOffset = featuredPhaseOffset,
                isProgrammaticScroll = { programmaticScrollCount > 0 },
                listAlphaProvider = { bulkTransitionAlpha.value },
                homeScrollVisibilityProvider = homeScrollVisibilityProvider,
                onScrollStateChange = paneContext.onScrollStateChange,
              ),
            dispatch = dispatch,
            onAddFeedClick = { feedsDispatch(FeedsEvent.OnNewFeedClicked) },
            onMenuClick = onMenuClick,
          )
        },
      )

      val revealTopOfList =
        rememberRevealTopOfList(
          bottomBarScrollState = bottomBarScrollState,
          postsListState = postsListState,
          featuredPostsPagerState = featuredPostsPagerState,
          featuredPosts = featuredPosts,
          featuredPhaseOffset = featuredPhaseOffset,
          runProgrammaticScroll = runProgrammaticScroll,
          onResetAnchorToTop = {
            scrollAnchorCapturer.resetToTop?.invoke()
              ?: currentDispatch(HomeEvent.SaveScrollAnchor(HomeScrollAnchor.AtTop))
          },
          onCaptureAnchor = {
            scrollAnchorCapturer.capture?.invoke()
              ?: currentDispatch(HomeEvent.SaveScrollAnchor(HomeScrollAnchor.AtTop))
          },
        )

      val eInkPaginationBarHeight =
        if (
          showEInkPaginationBar &&
            !isPlayerPanelExpanded &&
            (postsListState.canScrollBackward || postsListState.canScrollForward)
        ) {
          E_INK_LIST_PAGINATION_BAR_HEIGHT + 1.dp
        } else {
          0.dp
        }
      val nowPlayingPaginationGap =
        if (eInkPaginationBarHeight > 0.dp && showNowPlayingTrack) 12.dp else 0.dp

      HomeBottomOverlay(
        overlayState =
          HomeBottomOverlayState(
            unreadSinceLastSync = unreadSinceLastSync,
            showScrollToTop = showScrollToTop,
            canShowBottomBar = canShowBottomBar,
            showNowPlaying = showNowPlaying,
            hasActiveTrack = hasActiveTrack,
            playerPanelMode = playerPanelMode,
            collapsedBottomBarHeight =
              collapsedBottomBarHeight + eInkPaginationBarHeight + nowPlayingPaginationGap,
            floatingBottomBarExtraPadding = floatingBottomBarExtraPadding,
            overriddenDarkColorScheme = overriddenDarkColorScheme,
            eInkPaginationBarHeight = eInkPaginationBarHeight,
          ),
        snackbarHostState = snackbarHostState,
        bottomBarScrollState = bottomBarScrollState,
        feedsStateFlow = feedsStateFlow,
        playbackState = playbackState,
        seekConfig = seekConfig,
        playbackActions = playbackActions,
        actions =
          HomeBottomOverlayActions(
            onPanelModeChange = { playerPanelMode = it },
            onLoadNewArticlesClick = {
              revealTopOfList(true)
              dispatch(HomeEvent.LoadNewArticlesClick)
            },
            onScrollToTopClick = { revealTopOfList(false) },
            onSourceClick = onSourceClick,
            onHomeSelect = onHomeSelected,
            onPinnedSourceOrderChange = onPinnedSourceOrderChanged,
          ),
        modifier = Modifier.fillMaxSize(),
      )

      if (showEInkPaginationBar && !isPlayerPanelExpanded) {
        val nowPlayingClearance =
          if (showNowPlayingTrack) NOW_PLAYING_BOTTOM_BAR_HEIGHT + 12.dp else 0.dp
        val extraBottomInsetPx =
          remember(nowPlayingClearance, density) {
            with(density) { nowPlayingClearance.roundToPx() }
          }
        EInkListPaginationBar(
          listState = postsListState,
          includeNavigationBarInset = true,
          topInsetPx = { homeTopBarHeightPx.intValue },
          extraBottomInsetPx = { extraBottomInsetPx },
          modifier = Modifier.align(Alignment.BottomCenter),
        )
      }
    }
  }
}

private class FeaturedPhaseOffsetBox {
  var value: Int = 0
}

private class ScrollAnchorCapturer {
  var capture: (() -> Unit)? = null
  var resetToTop: (() -> Unit)? = null
}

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
