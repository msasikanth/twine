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
import dev.sasikanth.rss.reader.data.repository.PostKey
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
        val layoutInfo = postsListState.layoutInfo
        val visibleItems =
          layoutInfo.visibleItemsInfo.map {
            VisibleListItemInfo(index = it.index, key = it.key, offset = it.offset, size = it.size)
          }
        val settledFeaturedPage =
          if (latestFeatured.isNotEmpty()) {
            featuredActualIndex(
                featuredPostsPagerState.settledPage,
                latestFeatured.size,
                currentFeaturedPhaseOffset,
              )
              .coerceAtLeast(0)
          } else {
            0
          }
        val captured =
          captureHomeScrollAnchor(
            visibleItems = visibleItems,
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

  suspend fun scrollAndReanchorPost(
    targetPostId: String,
    fallbackHomeIndex: Int,
    materializedOffsetFromTopBarPx: Int,
    candidatePostIdsBelow: List<String>,
  ) {
    val latestFeatured = latestFeaturedPosts
    val hasFeatured = latestFeatured.isNotEmpty()
    val resolvedHomeIndex = currentResolveAnchorHomeIndex(targetPostId, fallbackHomeIndex)

    if (hasFeatured && resolvedHomeIndex < latestFeatured.size && resolvedHomeIndex >= 0) {
      runProgrammaticScroll {
        postsListState.scrollToItem(0, 0)
        featuredPostsPagerState.scrollToPage(
          nearestFeaturedVirtualPage(
            currentVirtualPage = featuredPostsPagerState.currentPage,
            targetActualIndex = resolvedHomeIndex,
            actualCount = latestFeatured.size,
            phaseOffset = currentFeaturedPhaseOffset,
          )
        )
      }
      return
    }

    val totalCount = latestPostsProvider()?.itemCount ?: 0
    if (totalCount == 0) {
      runProgrammaticScroll { postsListState.scrollToItem(0, 0) }
      return
    }
    val clampedListIndex = (resolvedHomeIndex - latestFeatured.size + 1).coerceIn(1, totalCount)
    val (jumpIndex, jumpOffset) =
      computeListScrollTarget(
        targetListIndex = clampedListIndex,
        topOffsetPx = latestTopOffset,
        offsetFromTopBarPx = 0,
        hasFeaturedPosts = hasFeatured,
      )
    runProgrammaticScroll { postsListState.scrollToItem(jumpIndex, jumpOffset) }

    val itemIndex = (clampedListIndex - 1).coerceAtLeast(0)
    val settled =
      withTimeoutOrNull(PLACEHOLDER_REANCHOR_TIMEOUT_MS) {
        snapshotFlow {
            val userTookOver = postsListState.isScrollInProgress && !latestIsProgrammaticScroll()
            if (userTookOver) return@snapshotFlow AnchorResolveOutcome.Aborted
            val activePosts = latestPostsProvider() ?: return@snapshotFlow null
            val snapshot = activePosts.itemSnapshotList
            val foundIdx = snapshot.items.indexOfFirst { it.id == targetPostId }
            if (foundIdx >= 0) {
              return@snapshotFlow AnchorResolveOutcome.Found(
                snapshot.placeholdersBefore + foundIdx + 1
              )
            }
            if (activePosts.peek(itemIndex) != null) {
              val survivor =
                resolveSurvivorCandidateIndex(
                  candidatePostIdsBelow = candidatePostIdsBelow,
                  featuredPosts = latestFeaturedPosts,
                  loadedItems = snapshot.items,
                  placeholdersBefore = snapshot.placeholdersBefore,
                )
              return@snapshotFlow AnchorResolveOutcome.Vanished(survivor)
            }
            null
          }
          .filterNotNull()
          .first()
      }

    when (settled) {
      AnchorResolveOutcome.Aborted -> Unit
      is AnchorResolveOutcome.Found -> {
        val (targetIdx, targetOff) =
          computeListScrollTarget(
            targetListIndex = settled.listIndex,
            topOffsetPx = latestTopOffset,
            offsetFromTopBarPx = materializedOffsetFromTopBarPx,
            hasFeaturedPosts = latestFeaturedPosts.isNotEmpty(),
          )
        runProgrammaticScroll { postsListState.scrollToItem(targetIdx, targetOff) }
      }
      is AnchorResolveOutcome.Vanished -> {
        when (val survivor = settled.survivor) {
          is AnchorScrollDestination.Featured -> {
            runProgrammaticScroll {
              postsListState.scrollToItem(0, 0)
              featuredPostsPagerState.scrollToPage(
                nearestFeaturedVirtualPage(
                  currentVirtualPage = featuredPostsPagerState.currentPage,
                  targetActualIndex = survivor.page,
                  actualCount = latestFeaturedPosts.size,
                  phaseOffset = currentFeaturedPhaseOffset,
                )
              )
            }
          }
          is AnchorScrollDestination.ListItem -> {
            val (targetIdx, targetOff) =
              computeListScrollTarget(
                targetListIndex = survivor.listIndex,
                topOffsetPx = latestTopOffset,
                offsetFromTopBarPx = 0,
                hasFeaturedPosts = survivor.hasFeaturedPosts,
              )
            runProgrammaticScroll { postsListState.scrollToItem(targetIdx, targetOff) }
          }
          null -> Unit
        }
      }
      null -> Unit
    }
  }

  LaunchedEffect(pendingAnchorScroll) {
    val request = pendingAnchorScroll ?: return@LaunchedEffect
    try {
      val destination =
        withTimeoutOrNull(MARK_ABOVE_ANCHOR_TIMEOUT_MS) {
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

              val snapshot = latestPostsProvider()?.itemSnapshotList ?: return@snapshotFlow null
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
              val (targetIdx, targetOff) =
                computeListScrollTarget(
                  targetListIndex = destination.listIndex,
                  topOffsetPx = latestTopOffset,
                  offsetFromTopBarPx = 0,
                  hasFeaturedPosts = destination.hasFeaturedPosts,
                )
              postsListState.scrollToItem(targetIdx, targetOff)
            }
          }
        }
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
    runProgrammaticScroll {
      postsListState.scrollToItem(0, 0)
      if (latestFeaturedPosts.isNotEmpty()) {
        featuredPostsPagerState.scrollToPage(featuredInitialPage(latestFeaturedPosts.size))
      }
    }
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
        if (latestFeaturedPosts.isNotEmpty()) {
          featuredActualIndex(
              featuredPostsPagerState.currentPage,
              latestFeaturedPosts.size,
              currentFeaturedPhaseOffset,
            )
            .coerceAtLeast(0)
        } else {
          0
        }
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
        runProgrammaticScroll {
          postsListState.scrollToItem(0, 0)
          if (latestFeaturedPosts.isNotEmpty()) {
            featuredPostsPagerState.scrollToPage(
              nearestFeaturedVirtualPage(
                currentVirtualPage = featuredPostsPagerState.currentPage,
                targetActualIndex = 0,
                actualCount = latestFeaturedPosts.size,
                phaseOffset = currentFeaturedPhaseOffset,
              )
            )
          }
        }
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
    val hasFeatured = liveFeatured.isNotEmpty()
    val snapshotList = latestPostsProvider()?.itemSnapshotList
    val currentFeaturedActual =
      if (hasFeatured) {
        featuredActualIndex(
            featuredPostsPagerState.currentPage,
            liveFeatured.size,
            currentFeaturedPhaseOffset,
          )
          .coerceAtLeast(0)
      } else {
        0
      }
    val visibleItemInfos =
      postsListState.layoutInfo.visibleItemsInfo.map {
        VisibleListItemInfo(index = it.index, key = it.key, offset = it.offset, size = it.size)
      }

    when (effectiveAnchor) {
      HomeScrollAnchor.AtTop -> Unit
      is HomeScrollAnchor.Featured -> {
        val sameLayout = effectiveAnchor.layoutSignature == currentLayoutSignature
        val featuredIdx = liveFeatured.indexOfFirst { it.resolvedPost.id == effectiveAnchor.postId }
        val listIdx =
          if (featuredIdx == -1) {
            snapshotList?.let { snap ->
              val idx = snap.items.indexOfFirst { it.id == effectiveAnchor.postId }
              if (idx >= 0) snap.placeholdersBefore + idx + 1 else null
            }
          } else {
            null
          }
        when {
          featuredIdx >= 0 -> {
            val alreadyApplied =
              isAnchorAlreadyApplied(
                anchor = effectiveAnchor,
                firstVisibleItemIndex = postsListState.firstVisibleItemIndex,
                firstVisibleItemScrollOffset = postsListState.firstVisibleItemScrollOffset,
                visibleItems = visibleItemInfos,
                featuredPosts = liveFeatured,
                currentFeaturedPage = currentFeaturedActual,
                topOffsetPx = latestTopOffset,
                currentLayoutSignature = currentLayoutSignature,
              )
            if (!alreadyApplied) {
              runProgrammaticScroll {
                val scrollOffset = if (sameLayout) effectiveAnchor.scrollOffsetPx else 0
                postsListState.scrollToItem(0, scrollOffset)
                featuredPostsPagerState.scrollToPage(
                  nearestFeaturedVirtualPage(
                    currentVirtualPage = featuredPostsPagerState.currentPage,
                    targetActualIndex = featuredIdx,
                    actualCount = liveFeatured.size,
                    phaseOffset = currentFeaturedPhaseOffset,
                  )
                )
              }
            }
          }
          listIdx != null -> {
            if (
              effectiveAnchor.pageIndex == 0 &&
                effectiveAnchor.scrollOffsetPx == 0 &&
                listIdx == 1 &&
                !hasFeatured
            ) {
              runProgrammaticScroll { postsListState.scrollToItem(0, 0) }
            } else {
              val (targetIdx, targetOff) =
                computeListScrollTarget(
                  targetListIndex = listIdx,
                  topOffsetPx = latestTopOffset,
                  offsetFromTopBarPx = 0,
                  hasFeaturedPosts = hasFeatured,
                )
              runProgrammaticScroll { postsListState.scrollToItem(targetIdx, targetOff) }
            }
          }
          else -> {
            val survivor =
              resolveSurvivorCandidateIndex(
                candidatePostIdsBelow = effectiveAnchor.candidatePostIdsBelow,
                featuredPosts = liveFeatured,
                loadedItems = snapshotList?.items.orEmpty(),
                placeholdersBefore = snapshotList?.placeholdersBefore ?: 0,
              )
            when (survivor) {
              is AnchorScrollDestination.Featured -> {
                runProgrammaticScroll {
                  postsListState.scrollToItem(0, 0)
                  featuredPostsPagerState.scrollToPage(
                    nearestFeaturedVirtualPage(
                      currentVirtualPage = featuredPostsPagerState.currentPage,
                      targetActualIndex = survivor.page,
                      actualCount = liveFeatured.size,
                      phaseOffset = currentFeaturedPhaseOffset,
                    )
                  )
                }
              }
              is AnchorScrollDestination.ListItem -> {
                val (targetIdx, targetOff) =
                  computeListScrollTarget(
                    targetListIndex = survivor.listIndex,
                    topOffsetPx = latestTopOffset,
                    offsetFromTopBarPx = 0,
                    hasFeaturedPosts = survivor.hasFeaturedPosts,
                  )
                runProgrammaticScroll { postsListState.scrollToItem(targetIdx, targetOff) }
              }
              null -> {
                scrollAndReanchorPost(
                  targetPostId = effectiveAnchor.postId,
                  fallbackHomeIndex = effectiveAnchor.pageIndex,
                  materializedOffsetFromTopBarPx = 0,
                  candidatePostIdsBelow = effectiveAnchor.candidatePostIdsBelow,
                )
              }
            }
          }
        }
      }
      is HomeScrollAnchor.Post -> {
        val sameLayout = effectiveAnchor.layoutSignature == currentLayoutSignature
        val (featuredIdx, listIdx) =
          withContext(Dispatchers.Default) {
            val fIdx = liveFeatured.indexOfFirst { it.resolvedPost.id == effectiveAnchor.postId }
            val lIdx =
              if (fIdx == -1) {
                snapshotList?.let { snap ->
                  val idx = snap.items.indexOfFirst { it.id == effectiveAnchor.postId }
                  if (idx >= 0) snap.placeholdersBefore + idx + 1 else null
                }
              } else {
                null
              }
            fIdx to lIdx
          }
        when {
          featuredIdx >= 0 -> {
            runProgrammaticScroll {
              postsListState.scrollToItem(0, 0)
              featuredPostsPagerState.scrollToPage(
                nearestFeaturedVirtualPage(
                  currentVirtualPage = featuredPostsPagerState.currentPage,
                  targetActualIndex = featuredIdx,
                  actualCount = liveFeatured.size,
                  phaseOffset = currentFeaturedPhaseOffset,
                )
              )
            }
          }
          listIdx != null -> {
            val targetOffsetFromTopBar = if (sameLayout) effectiveAnchor.offsetFromTopBarPx else 0
            val alreadyApplied =
              sameLayout &&
                isAnchorAlreadyApplied(
                  anchor = effectiveAnchor,
                  firstVisibleItemIndex = postsListState.firstVisibleItemIndex,
                  firstVisibleItemScrollOffset = postsListState.firstVisibleItemScrollOffset,
                  visibleItems = visibleItemInfos,
                  featuredPosts = liveFeatured,
                  currentFeaturedPage = currentFeaturedActual,
                  topOffsetPx = latestTopOffset,
                  currentLayoutSignature = currentLayoutSignature,
                  resolvedTargetListIndex = listIdx,
                )
            if (!alreadyApplied) {
              val (targetIdx, targetOff) =
                computeListScrollTarget(
                  targetListIndex = listIdx,
                  topOffsetPx = latestTopOffset,
                  offsetFromTopBarPx = targetOffsetFromTopBar,
                  hasFeaturedPosts = hasFeatured,
                )
              runProgrammaticScroll { postsListState.scrollToItem(targetIdx, targetOff) }
            }
          }
          else -> {
            val survivor =
              resolveSurvivorCandidateIndex(
                candidatePostIdsBelow = effectiveAnchor.candidatePostIdsBelow,
                featuredPosts = liveFeatured,
                loadedItems = snapshotList?.items.orEmpty(),
                placeholdersBefore = snapshotList?.placeholdersBefore ?: 0,
              )
            when (survivor) {
              is AnchorScrollDestination.Featured -> {
                runProgrammaticScroll {
                  postsListState.scrollToItem(0, 0)
                  featuredPostsPagerState.scrollToPage(
                    nearestFeaturedVirtualPage(
                      currentVirtualPage = featuredPostsPagerState.currentPage,
                      targetActualIndex = survivor.page,
                      actualCount = liveFeatured.size,
                      phaseOffset = currentFeaturedPhaseOffset,
                    )
                  )
                }
              }
              is AnchorScrollDestination.ListItem -> {
                val (targetIdx, targetOff) =
                  computeListScrollTarget(
                    targetListIndex = survivor.listIndex,
                    topOffsetPx = latestTopOffset,
                    offsetFromTopBarPx = 0,
                    hasFeaturedPosts = survivor.hasFeaturedPosts,
                  )
                runProgrammaticScroll { postsListState.scrollToItem(targetIdx, targetOff) }
              }
              null -> {
                scrollAndReanchorPost(
                  targetPostId = effectiveAnchor.postId,
                  fallbackHomeIndex = effectiveAnchor.fallbackHomeIndex,
                  materializedOffsetFromTopBarPx =
                    if (sameLayout) effectiveAnchor.offsetFromTopBarPx else 0,
                  candidatePostIdsBelow = effectiveAnchor.candidatePostIdsBelow,
                )
              }
            }
          }
        }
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
        if (latestFeaturedPosts.isNotEmpty()) {
          featuredActualIndex(
            featuredPostsPagerState.currentPage,
            latestFeaturedPosts.size,
            currentFeaturedPhaseOffset,
          )
        } else {
          -1
        }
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
        val fIdx = liveFeatured.indexOfFirst { it.resolvedPost.id == handoff.postId }
        val lIdx =
          if (fIdx == -1) {
            snapshotList?.let { snap ->
              val idx = snap.items.indexOfFirst { it.id == handoff.postId }
              if (idx >= 0) snap.placeholdersBefore + idx + 1 else null
            }
          } else {
            null
          }
        fIdx to lIdx
      }

    val layoutInfo = postsListState.layoutInfo
    val viewportTop = maxOf(layoutInfo.viewportStartOffset, latestTopOffset)
    val viewportBottom = layoutInfo.viewportSize.height - latestContentBottomPaddingPx
    var didScroll = false

    when {
      featuredIdx >= 0 -> {
        val currentActualFeaturedPage =
          featuredActualIndex(
            featuredPostsPagerState.currentPage,
            liveFeatured.size,
            currentFeaturedPhaseOffset,
          )
        if (
          !shouldSkipFeaturedPostRestoreScroll(
            savedScrollOffset = null,
            firstVisibleItemIndex = postsListState.firstVisibleItemIndex,
            currentFeaturedPage = currentActualFeaturedPage,
            targetFeaturedIndex = featuredIdx,
          )
        ) {
          runProgrammaticScroll {
            postsListState.scrollToItem(0, 0)
            featuredPostsPagerState.scrollToPage(
              nearestFeaturedVirtualPage(
                currentVirtualPage = featuredPostsPagerState.currentPage,
                targetActualIndex = featuredIdx,
                actualCount = liveFeatured.size,
                phaseOffset = currentFeaturedPhaseOffset,
              )
            )
          }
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
          val (targetIdx, targetOff) =
            computeListScrollTarget(
              targetListIndex = listIdx,
              topOffsetPx = latestTopOffset,
              offsetFromTopBarPx = 0,
              hasFeaturedPosts = hasFeatured,
            )
          runProgrammaticScroll { postsListState.scrollToItem(targetIdx, targetOff) }
          didScroll = true
        }
      }
      else -> {
        scrollAndReanchorPost(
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

private sealed interface AnchorResolveOutcome {
  data object Aborted : AnchorResolveOutcome

  data class Found(val listIndex: Int) : AnchorResolveOutcome

  data class Vanished(val survivor: AnchorScrollDestination?) : AnchorResolveOutcome
}

private fun sameLayoutSignatureMatches(
  anchor: HomeScrollAnchor,
  currentLayoutSignature: HomeLayoutSignature,
): Boolean =
  when (anchor) {
    HomeScrollAnchor.AtTop -> true
    is HomeScrollAnchor.Featured -> anchor.layoutSignature == currentLayoutSignature
    is HomeScrollAnchor.Post -> anchor.layoutSignature == currentLayoutSignature
  }

private const val PLACEHOLDER_REANCHOR_TIMEOUT_MS = 1_500L
private const val MARK_ABOVE_ANCHOR_TIMEOUT_MS = 1_000L
private const val FEATURED_WAIT_TIMEOUT_MS = 500L
