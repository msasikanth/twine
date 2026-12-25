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
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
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
import dev.sasikanth.rss.reader.components.InverseButton
import dev.sasikanth.rss.reader.components.NewArticlesScrollToTopButton
import dev.sasikanth.rss.reader.components.TwinePullToRefreshBox
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.FeaturedPostItem
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.data.repository.AudioSeekDuration
import dev.sasikanth.rss.reader.data.repository.HomeViewMode
import dev.sasikanth.rss.reader.data.repository.PostKey
import dev.sasikanth.rss.reader.data.sync.SyncState
import dev.sasikanth.rss.reader.data.sync.auth.OAuthSessionExpiredException
import dev.sasikanth.rss.reader.feeds.FeedsEvent
import dev.sasikanth.rss.reader.feeds.FeedsState
import dev.sasikanth.rss.reader.feeds.FeedsViewModel
import dev.sasikanth.rss.reader.feeds.ui.pinned.FloatingBottomBarPill
import dev.sasikanth.rss.reader.feeds.ui.pinned.PinnedSourcesBottomBarContent
import dev.sasikanth.rss.reader.feeds.ui.pinned.PinnedSourcesBottomBarScrollBehavior
import dev.sasikanth.rss.reader.feeds.ui.pinned.rememberPinnedSourcesBottomBarScrollBehavior
import dev.sasikanth.rss.reader.home.HomeEffect
import dev.sasikanth.rss.reader.home.HomeEvent
import dev.sasikanth.rss.reader.home.HomeState
import dev.sasikanth.rss.reader.home.HomeViewModel
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.SleepTimerOption
import dev.sasikanth.rss.reader.media.ui.CompactNowPlayingSlot
import dev.sasikanth.rss.reader.media.ui.HomeExpandedPlayerPanel
import dev.sasikanth.rss.reader.media.ui.HomeExpandedSleepTimerPanel
import dev.sasikanth.rss.reader.media.ui.HomePlayerPanelMode
import dev.sasikanth.rss.reader.media.ui.StandaloneNowPlayingBar
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.reader.ui.resolveReaderBackdropScrollVisibility
import dev.sasikanth.rss.reader.resources.icons.Add
import dev.sasikanth.rss.reader.resources.icons.ArrowUp
import dev.sasikanth.rss.reader.resources.icons.Newsstand
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AmbientSourceEntry
import dev.sasikanth.rss.reader.ui.AppColorScheme
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalAppAmbientBackdropController
import dev.sasikanth.rss.reader.ui.LocalDynamicColorState
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.ui.getOverriddenColorScheme
import dev.sasikanth.rss.reader.ui.horizontalStepTransform
import dev.sasikanth.rss.reader.ui.lightEnterVertical
import dev.sasikanth.rss.reader.ui.lightExitVertical
import dev.sasikanth.rss.reader.ui.rememberFloatingBottomBarSharedTransition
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
import kotlin.math.abs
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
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
import twine.shared.generated.resources.buttonAddFeed
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.feedHealthRetry
import twine.shared.generated.resources.freshRssErrorUnknown
import twine.shared.generated.resources.noFeeds
import twine.shared.generated.resources.noNewPosts
import twine.shared.generated.resources.postsMarkedAsRead
import twine.shared.generated.resources.settingsSyncSessionExpiredMessage
import twine.shared.generated.resources.settingsSyncStatusFailure
import twine.shared.generated.resources.settingsSyncStatusSessionExpired
import twine.shared.generated.resources.swipeLeftGetStarted
import twine.shared.generated.resources.swipeRightGetStarted
import twine.shared.generated.resources.undo

private const val BOTTOM_SCRIM_FRACTION = 0.15f

private val EMPTY_STATE_SWITCH_DELAY = 300.milliseconds

@Immutable
private data class MarkAboveScrollTarget(val anchor: PostKey, val markedPosts: Set<PostKey>)

private sealed interface AnchorScrollDestination {
  data class Featured(val page: Int) : AnchorScrollDestination

  data class ListItem(val listIndex: Int, val hasFeaturedPosts: Boolean) : AnchorScrollDestination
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

@OptIn(ExperimentalComposeUiApi::class, FlowPreview::class)
@Composable
internal fun HomeScreen(
  viewModel: HomeViewModel,
  feedsViewModel: FeedsViewModel,
  triggerSync: Boolean,
  openPost: (Int, ResolvedPost) -> Unit,
  openCurrentlyPlaying: () -> Unit,
  onMenuClicked: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
  isFoldablePaneLayout: Boolean = false,
  isDrawerOpen: Boolean = false,
  onPostsAvailabilityChanged: (PaneContentAvailability) -> Unit = {},
  onAutoSelectFirstPost: (Int, ResolvedPost) -> Unit = { _, _ -> },
  canAutoSelectFirstPost: Boolean = false,
  showNowPlaying: Boolean = true,
  shortcutsEnabled: Boolean = true,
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

  LaunchedEffect(triggerSync) {
    if (triggerSync) {
      viewModel.dispatch(HomeEvent.OnSwipeToRefresh)
    }
  }

  LaunchedEffect(state.activeSource) {
    if (state.activeSource != state.prevActiveSource) {
      viewModel.dispatch(HomeEvent.UpdatePrevActiveSource(state.activeSource))
      viewModel.dispatch(HomeEvent.UpdateVisibleItemIndex(0))
    }
  }

  val activeReaderPostId by viewModel.activeReaderPostId.collectAsStateWithLifecycle()
  val hasActiveTrack by viewModel.hasActiveTrack.collectAsStateWithLifecycle()

  CompositionLocalProvider(LocalSnackbarHostState provides snackbarHostState) {
    HomeContent(
      state = state,
      pinnedSourceIds = pinnedSourceIds,
      feedsStateFlow = feedsViewModel.state,
      posts = postsProvider,
      featuredPosts = featuredPosts,
      dispatch = viewModel::dispatch,
      feedsDispatch = feedsViewModel::dispatch,
      onMenuClicked = onMenuClicked,
      modifier = modifier,
      activeReaderPostId = activeReaderPostId,
      playbackState = viewModel.playbackState,
      hasActiveTrack = hasActiveTrack,
      showNowPlaying = showNowPlaying,
      onTogglePlayback = viewModel::togglePlayback,
      onPausePlayback = viewModel::pauseAudio,
      onResumePlayback = viewModel::resumeAudio,
      onOpenCurrentlyPlaying = openCurrentlyPlaying,
      onStopPlayback = viewModel::stopPlayback,
      onSeekAudio = viewModel::seekAudio,
      onSeekForward = viewModel::seekForward,
      onSeekBackward = viewModel::seekBackward,
      onPlaybackSpeedChange = viewModel::setPlaybackSpeed,
      onSleepTimerOptionSelected = viewModel::setSleepTimer,
      onAdjustSleepTimer = viewModel::adjustSleepTimer,
      onScrollStateChanged = viewModel::onScrollStateChanged,
      snackbarHostState = snackbarHostState,
      isFoldablePaneLayout = isFoldablePaneLayout,
      isDrawerOpen = isDrawerOpen,
      onPostsAvailabilityChanged = onPostsAvailabilityChanged,
      onAutoSelectFirstPost = onAutoSelectFirstPost,
      canAutoSelectFirstPost = canAutoSelectFirstPost,
      shortcutsEnabled = shortcutsEnabled,
      pendingAnchorScroll = pendingAnchorScroll,
      onAnchorScrollHandled = { handled ->
        if (pendingAnchorScroll === handled) {
          pendingAnchorScroll = null
        }
      },
      syncError = activeSyncError,
      onSyncErrorClick = {
        val error = activeSyncError
        activeSyncError = null
        syncErrorDialogException = error
      },
      onSyncErrorDismiss = { activeSyncError = null },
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
  onMenuClicked: (() -> Unit)?,
  playbackState: StateFlow<PlaybackState>,
  hasActiveTrack: Boolean,
  showNowPlaying: Boolean = true,
  onTogglePlayback: () -> Unit,
  onOpenCurrentlyPlaying: () -> Unit,
  onStopPlayback: () -> Unit,
  onPausePlayback: () -> Unit = {},
  onResumePlayback: () -> Unit = {},
  onSeekAudio: (Long) -> Unit = {},
  onSeekForward: () -> Unit = {},
  onSeekBackward: () -> Unit = {},
  onPlaybackSpeedChange: (Float) -> Unit = {},
  onSleepTimerOptionSelected: (SleepTimerOption) -> Unit = {},
  onAdjustSleepTimer: (Long) -> Unit = {},
  modifier: Modifier = Modifier,
  activeReaderPostId: String? = null,
  onScrollStateChanged: (Boolean) -> Unit = {},
  snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
  isFoldablePaneLayout: Boolean = false,
  isDrawerOpen: Boolean = false,
  onPostsAvailabilityChanged: (PaneContentAvailability) -> Unit = {},
  onAutoSelectFirstPost: (Int, ResolvedPost) -> Unit = { _, _ -> },
  canAutoSelectFirstPost: Boolean = false,
  shortcutsEnabled: Boolean = true,
  pendingAnchorScroll: MarkAboveScrollTarget? = null,
  onAnchorScrollHandled: (MarkAboveScrollTarget) -> Unit = {},
  syncError: Exception? = null,
  onSyncErrorClick: () -> Unit = {},
  onSyncErrorDismiss: () -> Unit = {},
) {
  val linkHandler = LocalLinkHandler.current
  val coroutineScope = rememberCoroutineScope()
  val density = LocalDensity.current
  val dynamicColorState = LocalDynamicColorState.current
  val ambientBackdropController = LocalAppAmbientBackdropController.current
  val postsListState = rememberLazyListState()
  val featuredPostsPagerState =
    rememberPagerState(
      initialPage = featuredInitialPage(featuredPosts.size),
      pageCount = { featuredPagerPageCount(featuredPosts.size) },
    )
  val currentFeaturedPosts by rememberUpdatedState(featuredPosts)
  var programmaticScrollCount by remember { mutableIntStateOf(0) }
  val runProgrammaticScroll: suspend (suspend () -> Unit) -> Unit =
    remember(postsListState, featuredPostsPagerState, dispatch) {
      { block ->
        programmaticScrollCount++
        dispatch(HomeEvent.SyncVisiblePosts(emptyMap()))
        try {
          block()
          withFrameNanos {}
        } finally {
          dispatch(
            HomeEvent.SyncVisiblePosts(
              extractVisiblePosts(
                listState = postsListState,
                featuredPosts = currentFeaturedPosts,
                featuredPostsPagerState = featuredPostsPagerState,
              )
            )
          )
          programmaticScrollCount--
        }
      }
    }
  var trackedFeaturedCount by remember { mutableIntStateOf(featuredPosts.size) }
  var trackedFeaturedActualIndex by remember { mutableIntStateOf(0) }
  var trackedFeaturedPostId by remember { mutableStateOf<String?>(null) }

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
          trackedFeaturedActualIndex = 0
          trackedFeaturedPostId = posts.firstOrNull()?.resolvedPost?.id
          return@collect
        }

        if (trackedFeaturedCount != posts.size) {
          val isCentered = isFeaturedVirtualPageCentered(settledPage, posts.size)
          val targetActual =
            if (trackedFeaturedCount <= 1 && isCentered) {
              featuredActualIndex(settledPage, posts.size)
            } else {
              resolveReanchoredFeaturedActualIndex(
                previousCount = trackedFeaturedCount,
                previousActualIndex = trackedFeaturedActualIndex,
                previousPostId = trackedFeaturedPostId,
                newFeaturedPosts = posts,
              )
            }
          val currentActual = featuredActualIndex(settledPage, posts.size)
          if (!isCentered || currentActual != targetActual) {
            val targetVirtualPage =
              if (trackedFeaturedCount <= 1) {
                featuredInitialPage(posts.size, targetActual)
              } else {
                nearestFeaturedVirtualPage(settledPage, targetActual, posts.size)
              }
            runProgrammaticScroll { featuredPostsPagerState.scrollToPage(targetVirtualPage) }
          }
          trackedFeaturedCount = posts.size
          trackedFeaturedActualIndex = targetActual
          trackedFeaturedPostId = posts.getOrNull(targetActual)?.resolvedPost?.id
        } else if (!isScrolling) {
          val actualIndex = featuredActualIndex(settledPage, posts.size)
          if (!isFeaturedVirtualPageCentered(settledPage, posts.size)) {
            runProgrammaticScroll {
              featuredPostsPagerState.scrollToPage(featuredInitialPage(posts.size, actualIndex))
            }
          }
          trackedFeaturedActualIndex = actualIndex
          trackedFeaturedPostId = posts.getOrNull(actualIndex)?.resolvedPost?.id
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
      enabled = shortcutsEnabled && !isPlayerPanelExpanded,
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
    remember(postsListState, backdropFadeDistancePx) {
      {
        resolveReaderBackdropScrollVisibility(
          firstVisibleItemIndex = postsListState.firstVisibleItemIndex,
          firstVisibleItemScrollOffset = postsListState.firstVisibleItemScrollOffset,
          fadeDistancePx = backdropFadeDistancePx,
        )
      }
    }
  val homeBackdropAnchorPage = featuredPostsPagerState.currentPage
  val homeBackdropEntries =
    remember(featuredPosts, homeBackdropAnchorPage) {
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
              featuredActualIndex(homeBackdropAnchorPage + relativePage, featuredPosts.size)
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
      featuredPosts.getOrNull(featuredActualIndex(index, featuredPosts.size))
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
              !hasInlineNavigation && !isFoldablePaneLayout && latestState.activeSource != null,
            isDrawerOpen = isDrawerOpen,
            onMenuClicked = if (hasInlineNavigation) null else onMenuClicked,
            onBackClicked = onHomeSelected,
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
              onAnchorScrollHandled(request)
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
                  featuredActualIndex(featuredPostsPagerState.currentPage, numberOfFeaturedPosts)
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
            remember(dispatch, postsListState, featuredPostsPagerState) {
              {
                val firstVisibleItem = postsListState.layoutInfo.visibleItemsInfo.firstOrNull()
                if (firstVisibleItem != null) {
                  dispatch(
                    HomeEvent.OnScreenStopped(
                      firstVisibleItemIndex = firstVisibleItem.index,
                      firstVisibleItemKey = firstVisibleItem.key as? String,
                      firstVisibleItemOffset = firstVisibleItem.offset,
                      settledPage =
                        featuredActualIndex(
                            featuredPostsPagerState.settledPage,
                            currentFeaturedPosts.size,
                          )
                          .coerceAtLeast(0),
                    )
                  )
                }
              }
            }

          LifecycleEventEffect(event = Lifecycle.Event.ON_START) {
            dispatch(HomeEvent.OnScreenStarted)
          }

          LifecycleEventEffect(event = Lifecycle.Event.ON_STOP) { saveVisibleItemIndex() }

          DisposableEffect(Unit) { onDispose { saveVisibleItemIndex() } }

          val pullToRefreshState = rememberPullToRefreshState()

          // The last item leaving is still an item animation, so the list has to outlive it.
          // Switching straight to the empty state disposes the LazyColumn in the same frame and
          // the exit never runs.
          val hasNoContent by
            remember(featuredPosts, posts) {
              computedStateOf { featuredPosts.isEmpty() && (posts?.itemCount ?: 0) == 0 }
            }
          var showEmptyState by remember { mutableStateOf(hasNoContent) }
          LaunchedEffect(hasNoContent) {
            if (hasNoContent) {
              delay(EMPTY_STATE_SWITCH_DELAY)
              showEmptyState = true
            } else {
              showEmptyState = false
            }
          }

          val currentOnPostsAvailabilityChanged by rememberUpdatedState(onPostsAvailabilityChanged)
          val currentOnAutoSelectFirstPost by rememberUpdatedState(onAutoSelectFirstPost)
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
            canAutoSelectFirstPost,
            state.hasFeeds,
            state.activeSource?.id,
            state.postsType,
            state.postsSortOrder,
            posts,
          ) {
            if (!canAutoSelectFirstPost || posts == null || state.hasFeeds != true) {
              return@LaunchedEffect
            }
            withTimeoutOrNull(120) {
              snapshotFlow { posts.loadState.refresh is LoadState.Loading }.first { it }
            }
            val activeSource = state.activeSource
            val firstPost =
              snapshotFlow {
                  if (posts.loadState.refresh is LoadState.NotLoading && posts.itemCount > 0) {
                    val candidate = runCatching { posts.peek(0) }.getOrNull()
                    if (candidate != null && postMatchesActiveSource(candidate, activeSource)) {
                      candidate
                    } else {
                      null
                    }
                  } else {
                    null
                  }
                }
                .filterNotNull()
                .first()
            currentOnAutoSelectFirstPost(0, firstPost)
          }

          when {
            state.hasFeeds == null || posts == null -> {
              // no-op
            }
            !state.hasFeeds -> {
              PullToRefreshContent(
                pullToRefreshState = pullToRefreshState,
                isRefreshing = state.isSyncing,
                isError = syncError != null,
                errorKey = syncError,
                onErrorClick = onSyncErrorClick,
                onErrorDismiss = onSyncErrorDismiss,
                enabled = false,
                paddingValues = paddingValues,
                onRefresh = { dispatch(HomeEvent.OnSwipeToRefresh) },
              ) {
                NoFeeds(
                  onNoFeedsSwipe = { onMenuClicked?.invoke() },
                  onAddFeedClick = { feedsDispatch(FeedsEvent.OnNewFeedClicked) },
                )
              }
            }
            showEmptyState && hasNoContent -> {
              PullToRefreshContent(
                pullToRefreshState = pullToRefreshState,
                isRefreshing = state.isSyncing,
                isError = syncError != null,
                errorKey = syncError,
                onErrorClick = onSyncErrorClick,
                onErrorDismiss = onSyncErrorDismiss,
                paddingValues = paddingValues,
                onRefresh = { dispatch(HomeEvent.OnSwipeToRefresh) },
              ) {
                NoNewPosts()
              }
            }
            else -> {
              val scrollbarHoverState = rememberScrollbarHoverState()
              PullToRefreshContent(
                pullToRefreshState = pullToRefreshState,
                isRefreshing = state.isSyncing,
                isError = syncError != null,
                errorKey = syncError,
                onErrorClick = onSyncErrorClick,
                onErrorDismiss = onSyncErrorDismiss,
                paddingValues = paddingValues,
                onRefresh = { dispatch(HomeEvent.OnSwipeToRefresh) },
                modifier = Modifier.trackScrollbarHover(scrollbarHoverState),
              ) {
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
                      !isFloatingPane && hasFeaturedPosts && homeScrollVisibilityProvider() > 0.001f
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
                  onVisiblePostsChanged = {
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
                  onPostClicked = { post, _ -> dispatch(HomeEvent.OnPostClicked(post)) },
                  onFeaturedPostClicked = { post -> dispatch(HomeEvent.OnPostClicked(post)) },
                  onPostBookmarkClick = { dispatch(HomeEvent.OnPostBookmarkClick(it)) },
                  onPostCommentsClick = { commentsLink ->
                    coroutineScope.launch { linkHandler.openLink(commentsLink) }
                  },
                  onPostSourceClick = { feedId -> dispatch(HomeEvent.OnPostSourceClicked(feedId)) },
                  updateReadStatus = { postId, updatedReadStatus ->
                    dispatch(HomeEvent.UpdatePostReadStatus(postId, updatedReadStatus))
                  },
                  onMarkAboveAsRead = { post -> dispatch(HomeEvent.MarkPostsAboveAsRead(post)) },
                  onMarkBelowAsRead = { post -> dispatch(HomeEvent.MarkPostsBelowAsRead(post)) },
                  activeReaderPostId = if (isExpandedWidth) activeReaderPostId else null,
                  selectedPostIndex = selectedPostIndex,
                  isProgrammaticScroll = { programmaticScrollCount > 0 },
                  onScrollStateChanged = onScrollStateChanged,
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
        onHomeSelected = onHomeSelected,
        onPinnedSourceOrderChanged = onPinnedSourceOrderChanged,
        bottomBarScrollState = bottomBarScrollState,
        playbackState = playbackState,
        seekForwardDuration = state.audioSeekForwardDuration,
        seekBackwardDuration = state.audioSeekBackwardDuration,
        onTogglePlayback = onTogglePlayback,
        onPausePlayback = onPausePlayback,
        onResumePlayback = onResumePlayback,
        onOpenCurrentlyPlaying = onOpenCurrentlyPlaying,
        onStopPlayback = onStopPlayback,
        onSeekAudio = onSeekAudio,
        onSeekForward = onSeekForward,
        onSeekBackward = onSeekBackward,
        onSeekForwardDurationChange = { duration ->
          dispatch(HomeEvent.UpdateAudioSeekForwardDuration(duration))
        },
        onSeekBackwardDurationChange = { duration ->
          dispatch(HomeEvent.UpdateAudioSeekBackwardDuration(duration))
        },
        onPlaybackSpeedChange = onPlaybackSpeedChange,
        onSleepTimerOptionSelected = onSleepTimerOptionSelected,
        onAdjustSleepTimer = onAdjustSleepTimer,
      )
    }
  }
}

private enum class HomeBottomBarDisplayMode {
  PinnedSources,
  StandaloneNowPlaying,
  ExpandedPlayer,
  ExpandedSleepTimer,
}

private val EXPANDED_PLAYER_MAX_WIDTH = 464.dp
private val PanelSizeTransformSpec = floatingSpatialSpring(IntSize.VisibilityThreshold)

@Composable
private fun HomeBottomBar(
  canShowBottomBar: Boolean,
  showNowPlaying: Boolean,
  hasActiveTrack: Boolean,
  panelMode: HomePlayerPanelMode,
  onPanelModeChange: (HomePlayerPanelMode) -> Unit,
  overriddenDarkColorScheme: AppColorScheme?,
  feedsStateFlow: StateFlow<FeedsState>,
  onSourceClick: (Source) -> Unit,
  onHomeSelected: () -> Unit,
  onPinnedSourceOrderChanged: (List<Source>) -> Unit,
  bottomBarScrollState: PinnedSourcesBottomBarScrollBehavior,
  playbackState: StateFlow<PlaybackState>,
  seekForwardDuration: AudioSeekDuration,
  seekBackwardDuration: AudioSeekDuration,
  onTogglePlayback: () -> Unit,
  onPausePlayback: () -> Unit,
  onResumePlayback: () -> Unit,
  onOpenCurrentlyPlaying: () -> Unit,
  onStopPlayback: () -> Unit,
  onSeekAudio: (Long) -> Unit,
  onSeekForward: () -> Unit,
  onSeekBackward: () -> Unit,
  onSeekForwardDurationChange: (AudioSeekDuration) -> Unit,
  onSeekBackwardDurationChange: (AudioSeekDuration) -> Unit,
  onPlaybackSpeedChange: (Float) -> Unit,
  onSleepTimerOptionSelected: (SleepTimerOption) -> Unit,
  onAdjustSleepTimer: (Long) -> Unit,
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
                    onHomeSelected = onHomeSelected,
                    onPinnedSourceOrderChanged = onPinnedSourceOrderChanged,
                    playbackState = playbackState,
                    showNowPlaying = showNowPlaying,
                    onTogglePlayback = onTogglePlayback,
                    onExpandClick = { onPanelModeChange(HomePlayerPanelMode.Player) },
                    onStopClick = onStopPlayback,
                  )
                }
              }

              HomeBottomBarDisplayMode.StandaloneNowPlaying -> {
                StandaloneNowPlayingBar(
                  playbackState = playbackState,
                  onPlayPauseClick = onTogglePlayback,
                  onExpandClick = { onPanelModeChange(HomePlayerPanelMode.Player) },
                  onStopClick = onStopPlayback,
                )
              }

              HomeBottomBarDisplayMode.ExpandedPlayer -> {
                HomeExpandedPlayerPanel(
                  playbackState = playbackState,
                  seekForwardDuration = seekForwardDuration,
                  seekBackwardDuration = seekBackwardDuration,
                  onOpenEpisodeClick = onOpenCurrentlyPlaying,
                  onStopClick = onStopPlayback,
                  onPauseClick = onPausePlayback,
                  onResumeClick = onResumePlayback,
                  onSeek = onSeekAudio,
                  onSeekForward = onSeekForward,
                  onSeekBackward = onSeekBackward,
                  onSeekForwardDurationChange = onSeekForwardDurationChange,
                  onSeekBackwardDurationChange = onSeekBackwardDurationChange,
                  onPlaybackSpeedChange = onPlaybackSpeedChange,
                  onOpenSleepTimer = { onPanelModeChange(HomePlayerPanelMode.SleepTimer) },
                )
              }

              HomeBottomBarDisplayMode.ExpandedSleepTimer -> {
                HomeExpandedSleepTimerPanel(
                  playbackState = playbackState,
                  onSleepTimerOptionSelected = onSleepTimerOptionSelected,
                  onAdjustSleepTimer = onAdjustSleepTimer,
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
  onHomeSelected: () -> Unit,
  onPinnedSourceOrderChanged: (List<Source>) -> Unit,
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
    onHomeSelected = onHomeSelected,
    onPinnedSourceOrderChanged = onPinnedSourceOrderChanged,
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

@Composable
private fun PullToRefreshContent(
  pullToRefreshState: PullToRefreshState,
  isRefreshing: Boolean,
  paddingValues: PaddingValues,
  onRefresh: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = platform !is Platform.Desktop,
  isError: Boolean = false,
  errorKey: Any? = null,
  onErrorClick: (() -> Unit)? = null,
  onErrorDismiss: (() -> Unit)? = null,
  content: @Composable BoxScope.() -> Unit,
) {
  TwinePullToRefreshBox(
    modifier = modifier,
    state = pullToRefreshState,
    isRefreshing = isRefreshing,
    isError = isError,
    errorKey = errorKey,
    onErrorClick = onErrorClick,
    onErrorDismiss = onErrorDismiss,
    onRefresh = onRefresh,
    enabled = enabled,
    indicatorTopPadding = (paddingValues.calculateTopPadding() - 10.dp).coerceAtLeast(0.dp),
    content = content,
  )
}

@Composable
private fun NoFeeds(onNoFeedsSwipe: () -> Unit, onAddFeedClick: () -> Unit) {
  val layoutDirection = LocalLayoutDirection.current
  val isRtl = layoutDirection == LayoutDirection.Rtl
  val swipeModifier =
    if (platform is Platform.Desktop) {
      Modifier
    } else {
      Modifier.pointerInput(Unit) {
        detectDragGestures { change, dragAmount ->
          change.consume()
          if (isRtl) {
            if (dragAmount.x < 0 && abs(dragAmount.x) > abs(dragAmount.y)) {
              onNoFeedsSwipe()
            }
          } else {
            if (dragAmount.x > 0 && dragAmount.x > abs(dragAmount.y)) {
              onNoFeedsSwipe()
            }
          }
        }
      }
    }

  Column(
    modifier = Modifier.padding(horizontal = 16.dp).fillMaxSize().then(swipeModifier),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Text(
      text = stringResource(Res.string.noFeeds),
      style = MaterialTheme.typography.headlineMedium,
      color = AppTheme.colorScheme.onSurface,
      textAlign = TextAlign.Center,
    )

    if (platform is Platform.Desktop) {
      Spacer(Modifier.requiredHeight(16.dp))

      InverseButton(
        text = stringResource(Res.string.buttonAddFeed),
        icon = TwineIcons.Add,
        onClick = onAddFeedClick,
      )
    } else {
      Spacer(Modifier.requiredHeight(8.dp))

      Text(
        text =
          if (isRtl) {
            stringResource(Res.string.swipeLeftGetStarted)
          } else {
            stringResource(Res.string.swipeRightGetStarted)
          },
        style = MaterialTheme.typography.labelLarge,
        color = AppTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )

      Spacer(Modifier.requiredHeight(12.dp))

      Icon(
        imageVector = TwineIcons.ArrowUp,
        contentDescription = null,
        tint = AppTheme.colorScheme.primary,
        modifier = Modifier.graphicsLayer { rotationZ = if (isRtl) -90f else 90f },
      )
    }
  }
}

@Composable
private fun NoNewPosts() {
  Column(
    modifier =
      Modifier.padding(horizontal = 16.dp).fillMaxSize().verticalScroll(rememberScrollState()),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = TwineIcons.Newsstand,
      contentDescription = null,
      tint = AppTheme.colorScheme.onSurface,
      modifier = Modifier.requiredSize(80.dp),
    )

    Spacer(Modifier.requiredHeight(12.dp))

    Text(
      text = stringResource(Res.string.noNewPosts),
      style = MaterialTheme.typography.headlineMedium,
      color = AppTheme.colorScheme.onSurface,
      textAlign = TextAlign.Center,
    )
  }
}

internal fun isFeaturedSectionSupported(
  platform: Platform,
  rootWindowSizeClass: WindowSizeClass,
): Boolean {
  return platform !is Platform.Desktop &&
    !rootWindowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
}

internal fun shouldSkipListPostRestoreScroll(
  savedScrollOffset: Int?,
  targetIndex: Int,
  visibleItems: List<Pair<Int, IntRange>>,
  viewportTop: Int,
  viewportBottom: Int,
): Boolean {
  if (savedScrollOffset != null) return false
  val targetBounds = visibleItems.firstOrNull { it.first == targetIndex }?.second ?: return false
  return targetBounds.first >= viewportTop && targetBounds.last <= viewportBottom
}

internal fun shouldSkipFeaturedPostRestoreScroll(
  savedScrollOffset: Int?,
  firstVisibleItemIndex: Int,
  currentFeaturedPage: Int,
  targetFeaturedIndex: Int,
): Boolean {
  return savedScrollOffset == null &&
    firstVisibleItemIndex == 0 &&
    currentFeaturedPage == targetFeaturedIndex
}

internal fun shouldWaitForPostsBeforeRestoreScroll(
  targetIsFeatured: Boolean,
  savedScrollOffset: Int?,
): Boolean = !targetIsFeatured || (savedScrollOffset != null && savedScrollOffset < 0)

private fun postMatchesActiveSource(post: ResolvedPost, activeSource: Source?): Boolean {
  return when (activeSource) {
    null -> true
    is Feed -> post.sourceId == activeSource.id
    is FeedGroup -> post.sourceId in activeSource.feedIds
    else -> true
  }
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
      onMenuClicked = {},
      playbackState = remember { MutableStateFlow(PlaybackState.Idle) },
      hasActiveTrack = false,
      onTogglePlayback = {},
      onOpenCurrentlyPlaying = {},
      onStopPlayback = {},
    )
  }
}
