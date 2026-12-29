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

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import dev.sasikanth.rss.reader.core.model.local.FeaturedPostItem
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.data.repository.HomeViewMode
import dev.sasikanth.rss.reader.home.HomeEvent
import dev.sasikanth.rss.reader.home.HomeState
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.LocalRootWindowSizeClass
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

@Suppress("ModifierMissing")
@Composable
internal fun HomeScrollRestoreEffect(
  state: HomeState,
  featuredPosts: ImmutableList<FeaturedPostItem>,
  postsListState: LazyListState,
  featuredPostsPagerState: PagerState,
  topOffsetPx: Int,
  contentBottomPaddingPx: Int,
  pendingAnchorScroll: MarkAboveScrollTarget?,
  bindings: HomeScrollRestoreBindings,
) {
  val latestState by rememberUpdatedState(state)
  val latestFeaturedPosts by rememberUpdatedState(featuredPosts)
  val latestPostsProvider by rememberUpdatedState(bindings.postsProvider)
  val latestTopOffset by rememberUpdatedState(topOffsetPx)
  val latestContentBottomPaddingPx by rememberUpdatedState(contentBottomPaddingPx)
  val currentFeaturedPhaseOffset by rememberUpdatedState(bindings.featuredPhaseOffset)
  val latestIsProgrammaticScroll by rememberUpdatedState(bindings.isProgrammaticScroll)
  val currentPendingReaderExitPostIds by rememberUpdatedState(bindings.pendingReaderExitPostIds)
  val currentDispatch by rememberUpdatedState(bindings.dispatch)
  val currentOnAnchorScrollHandled by rememberUpdatedState(bindings.onAnchorScrollHandled)
  val currentResolveAnchorHomeIndex by rememberUpdatedState(bindings.resolveAnchorHomeIndex)
  val currentRegisterCaptureAnchor by rememberUpdatedState(bindings.registerCaptureAnchor)
  val currentRegisterResetToTop by rememberUpdatedState(bindings.registerResetToTop)
  val runProgrammaticScroll = bindings.runProgrammaticScroll
  val exitController = bindings.exitController

  val actionDeps =
    remember(postsListState, featuredPostsPagerState, runProgrammaticScroll) {
      HomeScrollRestoreActionDeps(
        postsListState = postsListState,
        featuredPostsPagerState = featuredPostsPagerState,
        featuredPostsProvider = { latestFeaturedPosts },
        postsProvider = { latestPostsProvider() },
        topOffsetPxProvider = { latestTopOffset },
        featuredPhaseOffsetProvider = { currentFeaturedPhaseOffset },
        isProgrammaticScrollProvider = { latestIsProgrammaticScroll() },
        runProgrammaticScroll = runProgrammaticScroll,
        resolveAnchorHomeIndex = { postId, fallback ->
          currentResolveAnchorHomeIndex(postId, fallback)
        },
      )
    }

  val currentQueryKey =
    HomeFeedQueryKey(
      activeSourceId = state.activeSource?.id,
      postsType = state.postsType,
      postsSortOrder = state.postsSortOrder,
    )
  val currentLayoutSignature =
    HomeLayoutSignature(
      homeViewMode = state.homeViewMode,
      hasFeaturedPosts = featuredPosts.isNotEmpty(),
      topOffsetPx = topOffsetPx,
    )
  val latestQueryKey by rememberUpdatedState(currentQueryKey)
  val latestLayoutSignature by rememberUpdatedState(currentLayoutSignature)

  val rootSizeClass = LocalRootWindowSizeClass.current
  val shouldBlockImage = LocalBlockImage.current
  val expectsFeaturedPosts =
    state.showFeaturedSection &&
      state.homeViewMode != HomeViewMode.Expanded &&
      !shouldBlockImage &&
      isFeaturedSectionSupported(platform = platform, rootWindowSizeClass = rootSizeClass)
  val latestExpectsFeaturedPosts by rememberUpdatedState(expectsFeaturedPosts)

  var persistedAnchor by
    rememberSaveable(stateSaver = HomeScrollAnchorSaver) {
      mutableStateOf<HomeScrollAnchor>(HomeScrollAnchor.AtTop)
    }
  var persistedQueryKey by
    rememberSaveable(stateSaver = HomeFeedQueryKeySaver) { mutableStateOf<HomeFeedQueryKey?>(null) }
  var lastHandledResetVersion by rememberSaveable { mutableIntStateOf(state.scrollResetVersion) }
  var canSaveAnchor by remember { mutableStateOf(false) }
  var lastRestoredLayoutSignature by remember { mutableStateOf<HomeLayoutSignature?>(null) }
  var localSavedAnchor by remember {
    mutableStateOf<HomeScrollAnchor?>(if (state.hasSavedScrollAnchor) state.scrollAnchor else null)
  }
  var featuredPostsLoaded by remember { mutableStateOf(featuredPosts.isNotEmpty()) }

  LaunchedEffect(featuredPosts.isNotEmpty()) {
    if (featuredPosts.isNotEmpty()) {
      featuredPostsLoaded = true
    }
  }

  val captureAndSaveAnchor =
    remember(postsListState, featuredPostsPagerState) {
      {
        val latestFeatured = latestFeaturedPosts
        val settledFeaturedPage =
          resolveCurrentFeaturedActualPage(
            featuredPostsCount = latestFeatured.size,
            virtualPage = featuredPostsPagerState.settledPage,
            phaseOffset = currentFeaturedPhaseOffset,
          )
        val captured =
          captureHomeScrollAnchor(
            visibleItems = postsListState.visibleListItemInfos(),
            firstVisibleItemIndex = postsListState.firstVisibleItemIndex,
            firstVisibleItemScrollOffset = postsListState.firstVisibleItemScrollOffset,
            featuredPosts = latestFeatured,
            settledFeaturedPage = settledFeaturedPage,
            topOffsetPx = latestTopOffset,
            layoutSignature = latestLayoutSignature,
          )
        if (captured != null) {
          localSavedAnchor = captured
          persistedAnchor = captured
          persistedQueryKey = latestQueryKey
          currentDispatch(HomeEvent.SaveScrollAnchor(captured))
        }
      }
    }

  val resetAnchorToTop =
    remember(postsListState, featuredPostsPagerState) {
      {
        localSavedAnchor = HomeScrollAnchor.AtTop
        persistedAnchor = HomeScrollAnchor.AtTop
        persistedQueryKey = latestQueryKey
        currentDispatch(HomeEvent.SaveScrollAnchor(HomeScrollAnchor.AtTop))
      }
    }

  DisposableEffect(captureAndSaveAnchor, resetAnchorToTop) {
    currentRegisterCaptureAnchor(captureAndSaveAnchor)
    currentRegisterResetToTop(resetAnchorToTop)
    onDispose {
      currentRegisterCaptureAnchor(null)
      currentRegisterResetToTop(null)
    }
  }

  LaunchedEffect(pendingAnchorScroll) {
    val request = pendingAnchorScroll ?: return@LaunchedEffect
    try {
      val destination =
        withTimeoutOrNull(MARK_ABOVE_ANCHOR_TIMEOUT_MS) {
          snapshotFlow {
              val snapshot = latestPostsProvider()?.itemSnapshotList
              resolveMarkAboveDestination(
                request = request,
                featuredPosts = latestFeaturedPosts,
                snapshotItems = snapshot?.items,
                placeholdersBefore = snapshot?.placeholdersBefore ?: 0,
              )
            }
            .filterNotNull()
            .first()
        }

      if (destination != null) {
        scrollToAnchorDestination(destination, actionDeps)
        captureAndSaveAnchor()
      }
    } finally {
      currentOnAnchorScrollHandled(request)
    }
  }

  LaunchedEffect(postsListState, featuredPostsPagerState) {
    var wasScrolling = false
    var wasProgrammatic = false
    var lastSettledPosition: Triple<Int, Int, Int>? = null
    snapshotFlow {
        Triple(
          postsListState.isScrollInProgress || featuredPostsPagerState.isScrollInProgress,
          Triple(
            postsListState.firstVisibleItemIndex,
            postsListState.firstVisibleItemScrollOffset,
            featuredPostsPagerState.settledPage,
          ),
          latestIsProgrammaticScroll(),
        )
      }
      .distinctUntilChanged()
      .collect { (isScrolling, position, isProgrammatic) ->
        if (isProgrammatic) {
          wasScrolling = false
          wasProgrammatic = true
          lastSettledPosition = position
          return@collect
        }
        if (wasProgrammatic) {
          wasProgrammatic = false
          wasScrolling = false
          lastSettledPosition = position
          return@collect
        }
        if (isScrolling) {
          canSaveAnchor = true
          wasScrolling = true
          return@collect
        }
        val positionChangedWhileSettled =
          lastSettledPosition != null && lastSettledPosition != position
        val hasLoadedContent =
          latestFeaturedPosts.isNotEmpty() || (latestPostsProvider()?.itemCount ?: 0) > 0
        if (wasScrolling) {
          canSaveAnchor = true
          captureAndSaveAnchor()
        } else if (
          positionChangedWhileSettled &&
            canSaveAnchor &&
            lastRestoredLayoutSignature == latestLayoutSignature &&
            hasLoadedContent
        ) {
          captureAndSaveAnchor()
        }
        wasScrolling = false
        lastSettledPosition = position
      }
  }

  LaunchedEffect(state.scrollAnchor, state.hasSavedScrollAnchor) {
    if (state.hasSavedScrollAnchor) {
      localSavedAnchor = state.scrollAnchor
      persistedAnchor = state.scrollAnchor
      persistedQueryKey = latestQueryKey
    }
  }

  LaunchedEffect(state.scrollResetVersion) {
    if (state.scrollResetVersion < lastHandledResetVersion) {
      lastHandledResetVersion = state.scrollResetVersion
      return@LaunchedEffect
    }
    if (!shouldResetScrollForVersion(state.scrollResetVersion, lastHandledResetVersion)) {
      return@LaunchedEffect
    }
    lastHandledResetVersion = state.scrollResetVersion
    localSavedAnchor = HomeScrollAnchor.AtTop
    persistedAnchor = HomeScrollAnchor.AtTop
    persistedQueryKey = latestQueryKey
    lastRestoredLayoutSignature = latestLayoutSignature
    canSaveAnchor = true
    scrollHomeToTop(deps = actionDeps, useInitialFeaturedPage = true)
  }

  LaunchedEffect(state.hasLoadedFeedQuery, currentLayoutSignature, featuredPostsLoaded) {
    if (!latestState.hasLoadedFeedQuery) return@LaunchedEffect
    if (shouldResetScrollForVersion(latestState.scrollResetVersion, lastHandledResetVersion)) {
      return@LaunchedEffect
    }
    if (latestState.pendingReaderHandoff != null) return@LaunchedEffect

    snapshotFlow {
        !postsListState.isScrollInProgress &&
          !featuredPostsPagerState.isScrollInProgress &&
          !latestIsProgrammaticScroll()
      }
      .first { it }

    if (!latestState.hasLoadedFeedQuery) return@LaunchedEffect
    if (shouldResetScrollForVersion(latestState.scrollResetVersion, lastHandledResetVersion)) {
      return@LaunchedEffect
    }
    if (latestState.pendingReaderHandoff != null) return@LaunchedEffect

    val effectiveAnchor =
      localSavedAnchor
        ?: if (latestState.hasSavedScrollAnchor) {
          latestState.scrollAnchor
        } else if (
          persistedAnchor != HomeScrollAnchor.AtTop &&
            (persistedQueryKey == null || persistedQueryKey == latestQueryKey)
        ) {
          currentDispatch(HomeEvent.RestorePersistedScrollAnchor(persistedAnchor))
          persistedAnchor
        } else {
          HomeScrollAnchor.AtTop
        }

    if (effectiveAnchor == HomeScrollAnchor.AtTop) {
      val currentFeaturedActual =
        resolveCurrentFeaturedActualPage(
          featuredPostsCount = latestFeaturedPosts.size,
          virtualPage = featuredPostsPagerState.currentPage,
          phaseOffset = currentFeaturedPhaseOffset,
        )
      if (
        !isAnchorAlreadyApplied(
          anchor = HomeScrollAnchor.AtTop,
          firstVisibleItemIndex = postsListState.firstVisibleItemIndex,
          firstVisibleItemScrollOffset = postsListState.firstVisibleItemScrollOffset,
          visibleItems = emptyList(),
          featuredPosts = latestFeaturedPosts,
          currentFeaturedPage = currentFeaturedActual,
          topOffsetPx = latestTopOffset,
          currentLayoutSignature = currentLayoutSignature,
        )
      ) {
        scrollHomeToTop(deps = actionDeps, useInitialFeaturedPage = false)
      }
      lastRestoredLayoutSignature = currentLayoutSignature
      canSaveAnchor = true
      return@LaunchedEffect
    }

    if (
      effectiveAnchor is HomeScrollAnchor.Featured &&
        latestFeaturedPosts.isEmpty() &&
        !featuredPostsLoaded &&
        latestExpectsFeaturedPosts
    ) {
      withTimeoutOrNull(FEATURED_WAIT_TIMEOUT_MS) {
        snapshotFlow { latestFeaturedPosts.isNotEmpty() }.first { it }
      }
    }

    val needsPostsList =
      effectiveAnchor is HomeScrollAnchor.Post ||
        (effectiveAnchor is HomeScrollAnchor.Featured &&
          latestFeaturedPosts.none { it.resolvedPost.id == effectiveAnchor.postId })
    if (needsPostsList) {
      snapshotFlow {
          latestState.hasFeeds == false ||
            latestPostsProvider()?.let {
              it.itemCount > 0 || it.loadState.refresh !is LoadState.Loading
            } == true
        }
        .first { it }
    } else {
      snapshotFlow {
          latestFeaturedPosts.isNotEmpty() ||
            latestState.hasFeeds == false ||
            latestPostsProvider()?.let {
              it.itemCount > 0 || it.loadState.refresh !is LoadState.Loading
            } == true
        }
        .first { it }
    }
    if (shouldResetScrollForVersion(latestState.scrollResetVersion, lastHandledResetVersion)) {
      return@LaunchedEffect
    }
    if (latestState.pendingReaderHandoff != null) return@LaunchedEffect
    if (latestState.hasFeeds == false) {
      lastRestoredLayoutSignature = currentLayoutSignature
      canSaveAnchor = true
      return@LaunchedEffect
    }
    val activePostsAfterLoad = latestPostsProvider()
    val hasActiveExits = exitController.hasActiveExits || latestState.exitingPostIds.isNotEmpty()
    if (
      latestFeaturedPosts.isEmpty() &&
        (activePostsAfterLoad?.itemCount ?: 0) == 0 &&
        activePostsAfterLoad?.loadState?.refresh !is LoadState.Loading &&
        !hasActiveExits
    ) {
      localSavedAnchor = HomeScrollAnchor.AtTop
      persistedAnchor = HomeScrollAnchor.AtTop
      persistedQueryKey = latestQueryKey
      currentDispatch(HomeEvent.SaveScrollAnchor(HomeScrollAnchor.AtTop))
      lastRestoredLayoutSignature = currentLayoutSignature
      canSaveAnchor = true
      return@LaunchedEffect
    }
    snapshotFlow { postsListState.isScrollInProgress }.first { !it }
    if (shouldResetScrollForVersion(latestState.scrollResetVersion, lastHandledResetVersion)) {
      return@LaunchedEffect
    }
    if (latestState.pendingReaderHandoff != null) return@LaunchedEffect

    val liveFeatured = latestFeaturedPosts
    val snapshotList = latestPostsProvider()?.itemSnapshotList
    val currentFeaturedActual =
      resolveCurrentFeaturedActualPage(
        featuredPostsCount = liveFeatured.size,
        virtualPage = featuredPostsPagerState.currentPage,
        phaseOffset = currentFeaturedPhaseOffset,
      )
    val visibleItemInfos = postsListState.visibleListItemInfos()

    when (effectiveAnchor) {
      HomeScrollAnchor.AtTop -> Unit
      is HomeScrollAnchor.Featured -> {
        restoreFeaturedAnchor(
          anchor = effectiveAnchor,
          liveFeatured = liveFeatured,
          snapshotList = snapshotList,
          visibleItemInfos = visibleItemInfos,
          currentFeaturedActual = currentFeaturedActual,
          currentLayoutSignature = currentLayoutSignature,
          deps = actionDeps,
        )
      }
      is HomeScrollAnchor.Post -> {
        restorePostAnchor(
          anchor = effectiveAnchor,
          liveFeatured = liveFeatured,
          snapshotList = snapshotList,
          visibleItemInfos = visibleItemInfos,
          currentFeaturedActual = currentFeaturedActual,
          currentLayoutSignature = currentLayoutSignature,
          deps = actionDeps,
        )
      }
    }

    if (!sameLayoutSignatureMatches(effectiveAnchor, currentLayoutSignature)) {
      captureAndSaveAnchor()
    }
    lastRestoredLayoutSignature = currentLayoutSignature
    canSaveAnchor = true
  }

  LaunchedEffect(state.pendingReaderHandoff) {
    val handoff = state.pendingReaderHandoff ?: return@LaunchedEffect
    fun completeHandoff() {
      lastRestoredLayoutSignature = latestLayoutSignature
      canSaveAnchor = true
      currentDispatch(HomeEvent.ConsumeReaderHandoff(handoff.token))
    }

    val isReturningExitingPost =
      handoff.postId in currentPendingReaderExitPostIds ||
        handoff.postId in latestState.exitingPostIds ||
        exitController.isExiting(handoff.postId)
    if (isReturningExitingPost) {
      val currentActualPage =
        resolveCurrentFeaturedActualPage(
          featuredPostsCount = latestFeaturedPosts.size,
          virtualPage = featuredPostsPagerState.currentPage,
          phaseOffset = currentFeaturedPhaseOffset,
          emptyFallback = -1,
        )
      val isVisibleInFeatured =
        isExitingFeaturedPostVisible(
          postId = handoff.postId,
          featuredPosts = latestFeaturedPosts,
          firstVisibleItemIndex = postsListState.firstVisibleItemIndex,
          currentActualFeaturedPage = currentActualPage,
        )
      val isVisibleInList =
        postsListState.layoutInfo.visibleItemsInfo.any { info ->
          (info.key as? String)?.let(PostListKey::decodePostId) == handoff.postId
        }
      if (isVisibleInFeatured || isVisibleInList) {
        completeHandoff()
        return@LaunchedEffect
      }
    }

    val numberOfFeaturedPosts = latestFeaturedPosts.size
    val targetIsFeatured = handoff.homeIndex < numberOfFeaturedPosts && numberOfFeaturedPosts > 0
    val waitForPosts =
      shouldWaitForPostsBeforeRestoreScroll(targetIsFeatured, savedScrollOffset = null)
    snapshotFlow {
        !waitForPosts ||
          latestPostsProvider()?.let {
            it.itemCount > 0 || it.loadState.refresh !is LoadState.Loading
          } == true
      }
      .first { it }
    snapshotFlow { postsListState.isScrollInProgress }.first { !it }

    val liveFeatured = latestFeaturedPosts
    val activePosts = latestPostsProvider()
    if (
      liveFeatured.isEmpty() &&
        (activePosts?.itemCount ?: 0) == 0 &&
        activePosts?.loadState?.refresh !is LoadState.Loading
    ) {
      completeHandoff()
      return@LaunchedEffect
    }
    val hasFeatured = liveFeatured.isNotEmpty()
    val snapshotList = activePosts?.itemSnapshotList
    val (featuredIdx, listIdx) =
      withContext(Dispatchers.Default) {
        findPostInLoadedContent(
          postId = handoff.postId,
          featuredPosts = liveFeatured,
          loadedItems = snapshotList?.items,
          placeholdersBefore = snapshotList?.placeholdersBefore ?: 0,
        )
      }

    val layoutInfo = postsListState.layoutInfo
    val viewportTop = maxOf(layoutInfo.viewportStartOffset, latestTopOffset)
    val viewportBottom = layoutInfo.viewportSize.height - latestContentBottomPaddingPx
    var didScroll = false

    when {
      featuredIdx >= 0 -> {
        val currentActualFeaturedPage =
          resolveCurrentFeaturedActualPage(
            featuredPostsCount = liveFeatured.size,
            virtualPage = featuredPostsPagerState.currentPage,
            phaseOffset = currentFeaturedPhaseOffset,
          )
        if (
          !shouldSkipFeaturedPostRestoreScroll(
            savedScrollOffset = null,
            firstVisibleItemIndex = postsListState.firstVisibleItemIndex,
            currentFeaturedPage = currentActualFeaturedPage,
            targetFeaturedIndex = featuredIdx,
          )
        ) {
          scrollToFeaturedPage(
            postsListState = postsListState,
            featuredPostsPagerState = featuredPostsPagerState,
            targetActualIndex = featuredIdx,
            actualCount = liveFeatured.size,
            phaseOffset = currentFeaturedPhaseOffset,
            runProgrammaticScroll = runProgrammaticScroll,
          )
          didScroll = true
        }
      }
      listIdx != null -> {
        val visibleItems =
          layoutInfo.visibleItemsInfo.map { it.index to (it.offset..(it.offset + it.size)) }
        if (
          !isItemInUnobstructedViewport(
            visibleItems = visibleItems,
            targetIndex = listIdx,
            viewportTop = viewportTop,
            viewportBottom = viewportBottom,
          )
        ) {
          scrollToListTarget(
            postsListState = postsListState,
            targetListIndex = listIdx,
            topOffsetPx = latestTopOffset,
            offsetFromTopBarPx = 0,
            hasFeaturedPosts = hasFeatured,
            runProgrammaticScroll = runProgrammaticScroll,
          )
          didScroll = true
        }
      }
      else -> {
        scrollAndReanchorPost(
          deps = actionDeps,
          targetPostId = handoff.postId,
          fallbackHomeIndex = handoff.homeIndex,
          materializedOffsetFromTopBarPx = 0,
          candidatePostIdsBelow = emptyList(),
        )
        didScroll = true
      }
    }

    if (
      didScroll ||
        !sameLayoutSignatureMatches(
          localSavedAnchor ?: latestState.scrollAnchor,
          latestLayoutSignature,
        )
    ) {
      captureAndSaveAnchor()
    }
    completeHandoff()
  }

  LifecycleEventEffect(event = Lifecycle.Event.ON_STOP) {
    if (
      canSaveAnchor &&
        lastRestoredLayoutSignature == latestLayoutSignature &&
        !latestIsProgrammaticScroll()
    ) {
      captureAndSaveAnchor()
    }
    currentDispatch(HomeEvent.OnScreenStopped)
  }

  DisposableEffect(Unit) {
    onDispose {
      if (
        canSaveAnchor &&
          lastRestoredLayoutSignature == latestLayoutSignature &&
          !latestIsProgrammaticScroll()
      ) {
        captureAndSaveAnchor()
      }
      currentDispatch(HomeEvent.OnScreenStopped)
    }
  }
}

@Immutable
internal data class HomeScrollRestoreBindings(
  val postsProvider: () -> LazyPagingItems<ResolvedPost>?,
  val featuredPhaseOffset: Int,
  val isProgrammaticScroll: () -> Boolean,
  val pendingReaderExitPostIds: Set<String>,
  val exitController: PostListExitController,
  val runProgrammaticScroll: suspend (suspend () -> Unit) -> Unit,
  val dispatch: (HomeEvent) -> Unit,
  val onAnchorScrollHandled: (MarkAboveScrollTarget) -> Unit,
  val resolveAnchorHomeIndex: suspend (postId: String, fallbackIndex: Int) -> Int,
  val registerCaptureAnchor: ((() -> Unit)?) -> Unit = {},
  val registerResetToTop: ((() -> Unit)?) -> Unit = {},
)

private const val MARK_ABOVE_ANCHOR_TIMEOUT_MS = 1_000L
private const val FEATURED_WAIT_TIMEOUT_MS = 500L
