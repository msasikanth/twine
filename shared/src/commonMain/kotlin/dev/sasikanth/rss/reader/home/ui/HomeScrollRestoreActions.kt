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
import androidx.compose.runtime.snapshotFlow
import androidx.paging.ItemSnapshotList
import androidx.paging.compose.LazyPagingItems
import dev.sasikanth.rss.reader.core.model.local.FeaturedPostItem
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

internal class HomeScrollRestoreActionDeps(
  val postsListState: LazyListState,
  val featuredPostsPagerState: PagerState,
  val featuredPostsProvider: () -> ImmutableList<FeaturedPostItem>,
  val postsProvider: () -> LazyPagingItems<ResolvedPost>?,
  val topOffsetPxProvider: () -> Int,
  val featuredPhaseOffsetProvider: () -> Int,
  val isProgrammaticScrollProvider: () -> Boolean,
  val runProgrammaticScroll: suspend (suspend () -> Unit) -> Unit,
  val resolveAnchorHomeIndex: suspend (postId: String, fallbackIndex: Int) -> Int,
)

internal suspend fun scrollToFeaturedPage(
  postsListState: LazyListState,
  featuredPostsPagerState: PagerState,
  targetActualIndex: Int,
  actualCount: Int,
  phaseOffset: Int,
  scrollOffsetPx: Int = 0,
  runProgrammaticScroll: suspend (suspend () -> Unit) -> Unit,
) {
  runProgrammaticScroll {
    postsListState.scrollToItem(0, scrollOffsetPx)
    featuredPostsPagerState.scrollToPage(
      nearestFeaturedVirtualPage(
        currentVirtualPage = featuredPostsPagerState.currentPage,
        targetActualIndex = targetActualIndex,
        actualCount = actualCount,
        phaseOffset = phaseOffset,
      )
    )
  }
}

internal suspend fun scrollToListTarget(
  postsListState: LazyListState,
  targetListIndex: Int,
  topOffsetPx: Int,
  offsetFromTopBarPx: Int,
  hasFeaturedPosts: Boolean,
  runProgrammaticScroll: suspend (suspend () -> Unit) -> Unit,
) {
  val (targetIdx, targetOff) =
    computeListScrollTarget(
      targetListIndex = targetListIndex,
      topOffsetPx = topOffsetPx,
      offsetFromTopBarPx = offsetFromTopBarPx,
      hasFeaturedPosts = hasFeaturedPosts,
    )
  runProgrammaticScroll { postsListState.scrollToItem(targetIdx, targetOff) }
}

internal suspend fun scrollToAnchorDestination(
  destination: AnchorScrollDestination,
  deps: HomeScrollRestoreActionDeps,
) {
  when (destination) {
    is AnchorScrollDestination.Featured -> {
      scrollToFeaturedPage(
        postsListState = deps.postsListState,
        featuredPostsPagerState = deps.featuredPostsPagerState,
        targetActualIndex = destination.page,
        actualCount = deps.featuredPostsProvider().size,
        phaseOffset = deps.featuredPhaseOffsetProvider(),
        runProgrammaticScroll = deps.runProgrammaticScroll,
      )
    }
    is AnchorScrollDestination.ListItem -> {
      scrollToListTarget(
        postsListState = deps.postsListState,
        targetListIndex = destination.listIndex,
        topOffsetPx = deps.topOffsetPxProvider(),
        offsetFromTopBarPx = 0,
        hasFeaturedPosts = destination.hasFeaturedPosts,
        runProgrammaticScroll = deps.runProgrammaticScroll,
      )
    }
  }
}

internal suspend fun scrollHomeToTop(
  deps: HomeScrollRestoreActionDeps,
  useInitialFeaturedPage: Boolean = false,
) {
  deps.runProgrammaticScroll {
    deps.postsListState.scrollToItem(0, 0)
    val featuredPosts = deps.featuredPostsProvider()
    if (featuredPosts.isNotEmpty()) {
      val targetPage =
        if (useInitialFeaturedPage) {
          featuredInitialPage(featuredPosts.size)
        } else {
          nearestFeaturedVirtualPage(
            currentVirtualPage = deps.featuredPostsPagerState.currentPage,
            targetActualIndex = 0,
            actualCount = featuredPosts.size,
            phaseOffset = deps.featuredPhaseOffsetProvider(),
          )
        }
      deps.featuredPostsPagerState.scrollToPage(targetPage)
    }
  }
}

internal suspend fun scrollAndReanchorPost(
  deps: HomeScrollRestoreActionDeps,
  targetPostId: String,
  fallbackHomeIndex: Int,
  materializedOffsetFromTopBarPx: Int,
  candidatePostIdsBelow: List<String>,
) {
  val latestFeatured = deps.featuredPostsProvider()
  val hasFeatured = latestFeatured.isNotEmpty()
  val resolvedHomeIndex = deps.resolveAnchorHomeIndex(targetPostId, fallbackHomeIndex)

  if (hasFeatured && resolvedHomeIndex < latestFeatured.size && resolvedHomeIndex >= 0) {
    scrollToFeaturedPage(
      postsListState = deps.postsListState,
      featuredPostsPagerState = deps.featuredPostsPagerState,
      targetActualIndex = resolvedHomeIndex,
      actualCount = latestFeatured.size,
      phaseOffset = deps.featuredPhaseOffsetProvider(),
      runProgrammaticScroll = deps.runProgrammaticScroll,
    )
    return
  }

  val totalCount = deps.postsProvider()?.itemCount ?: 0
  if (totalCount == 0) {
    deps.runProgrammaticScroll { deps.postsListState.scrollToItem(0, 0) }
    return
  }
  val clampedListIndex = (resolvedHomeIndex - latestFeatured.size + 1).coerceIn(1, totalCount)
  scrollToListTarget(
    postsListState = deps.postsListState,
    targetListIndex = clampedListIndex,
    topOffsetPx = deps.topOffsetPxProvider(),
    offsetFromTopBarPx = 0,
    hasFeaturedPosts = hasFeatured,
    runProgrammaticScroll = deps.runProgrammaticScroll,
  )

  val itemIndex = (clampedListIndex - 1).coerceAtLeast(0)
  val settled =
    withTimeoutOrNull(PLACEHOLDER_REANCHOR_TIMEOUT_MS) {
      snapshotFlow {
          val userTookOver =
            deps.postsListState.isScrollInProgress && !deps.isProgrammaticScrollProvider()
          if (userTookOver) return@snapshotFlow AnchorResolveOutcome.Aborted
          val activePosts = deps.postsProvider() ?: return@snapshotFlow null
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
                featuredPosts = deps.featuredPostsProvider(),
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
      scrollToListTarget(
        postsListState = deps.postsListState,
        targetListIndex = settled.listIndex,
        topOffsetPx = deps.topOffsetPxProvider(),
        offsetFromTopBarPx = materializedOffsetFromTopBarPx,
        hasFeaturedPosts = deps.featuredPostsProvider().isNotEmpty(),
        runProgrammaticScroll = deps.runProgrammaticScroll,
      )
    }
    is AnchorResolveOutcome.Vanished -> {
      settled.survivor?.let { survivor -> scrollToAnchorDestination(survivor, deps) }
    }
    null -> Unit
  }
}

internal suspend fun restoreFeaturedAnchor(
  anchor: HomeScrollAnchor.Featured,
  liveFeatured: ImmutableList<FeaturedPostItem>,
  snapshotList: ItemSnapshotList<ResolvedPost>?,
  visibleItemInfos: List<VisibleListItemInfo>,
  currentFeaturedActual: Int,
  currentLayoutSignature: HomeLayoutSignature,
  deps: HomeScrollRestoreActionDeps,
) {
  val hasFeatured = liveFeatured.isNotEmpty()
  val sameLayout = anchor.layoutSignature == currentLayoutSignature
  val (featuredIdx, listIdx) =
    findPostInLoadedContent(
      postId = anchor.postId,
      featuredPosts = liveFeatured,
      loadedItems = snapshotList?.items,
      placeholdersBefore = snapshotList?.placeholdersBefore ?: 0,
    )
  when {
    featuredIdx >= 0 -> {
      val alreadyApplied =
        isAnchorAlreadyApplied(
          anchor = anchor,
          firstVisibleItemIndex = deps.postsListState.firstVisibleItemIndex,
          firstVisibleItemScrollOffset = deps.postsListState.firstVisibleItemScrollOffset,
          visibleItems = visibleItemInfos,
          featuredPosts = liveFeatured,
          currentFeaturedPage = currentFeaturedActual,
          topOffsetPx = deps.topOffsetPxProvider(),
          currentLayoutSignature = currentLayoutSignature,
        )
      if (!alreadyApplied) {
        scrollToFeaturedPage(
          postsListState = deps.postsListState,
          featuredPostsPagerState = deps.featuredPostsPagerState,
          targetActualIndex = featuredIdx,
          actualCount = liveFeatured.size,
          phaseOffset = deps.featuredPhaseOffsetProvider(),
          scrollOffsetPx = if (sameLayout) anchor.scrollOffsetPx else 0,
          runProgrammaticScroll = deps.runProgrammaticScroll,
        )
      }
    }
    listIdx != null -> {
      if (anchor.pageIndex == 0 && anchor.scrollOffsetPx == 0 && listIdx == 1 && !hasFeatured) {
        deps.runProgrammaticScroll { deps.postsListState.scrollToItem(0, 0) }
      } else {
        scrollToListTarget(
          postsListState = deps.postsListState,
          targetListIndex = listIdx,
          topOffsetPx = deps.topOffsetPxProvider(),
          offsetFromTopBarPx = 0,
          hasFeaturedPosts = hasFeatured,
          runProgrammaticScroll = deps.runProgrammaticScroll,
        )
      }
    }
    else -> {
      val survivor =
        resolveSurvivorCandidateIndex(
          candidatePostIdsBelow = anchor.candidatePostIdsBelow,
          featuredPosts = liveFeatured,
          loadedItems = snapshotList?.items.orEmpty(),
          placeholdersBefore = snapshotList?.placeholdersBefore ?: 0,
        )
      if (survivor != null) {
        scrollToAnchorDestination(survivor, deps)
      } else {
        scrollAndReanchorPost(
          deps = deps,
          targetPostId = anchor.postId,
          fallbackHomeIndex = anchor.pageIndex,
          materializedOffsetFromTopBarPx = 0,
          candidatePostIdsBelow = anchor.candidatePostIdsBelow,
        )
      }
    }
  }
}

internal suspend fun restorePostAnchor(
  anchor: HomeScrollAnchor.Post,
  liveFeatured: ImmutableList<FeaturedPostItem>,
  snapshotList: ItemSnapshotList<ResolvedPost>?,
  visibleItemInfos: List<VisibleListItemInfo>,
  currentFeaturedActual: Int,
  currentLayoutSignature: HomeLayoutSignature,
  deps: HomeScrollRestoreActionDeps,
) {
  val hasFeatured = liveFeatured.isNotEmpty()
  val sameLayout = anchor.layoutSignature == currentLayoutSignature
  val (featuredIdx, listIdx) =
    withContext(Dispatchers.Default) {
      findPostInLoadedContent(
        postId = anchor.postId,
        featuredPosts = liveFeatured,
        loadedItems = snapshotList?.items,
        placeholdersBefore = snapshotList?.placeholdersBefore ?: 0,
      )
    }
  when {
    featuredIdx >= 0 -> {
      scrollToFeaturedPage(
        postsListState = deps.postsListState,
        featuredPostsPagerState = deps.featuredPostsPagerState,
        targetActualIndex = featuredIdx,
        actualCount = liveFeatured.size,
        phaseOffset = deps.featuredPhaseOffsetProvider(),
        runProgrammaticScroll = deps.runProgrammaticScroll,
      )
    }
    listIdx != null -> {
      val targetOffsetFromTopBar = if (sameLayout) anchor.offsetFromTopBarPx else 0
      val alreadyApplied =
        sameLayout &&
          isAnchorAlreadyApplied(
            anchor = anchor,
            firstVisibleItemIndex = deps.postsListState.firstVisibleItemIndex,
            firstVisibleItemScrollOffset = deps.postsListState.firstVisibleItemScrollOffset,
            visibleItems = visibleItemInfos,
            featuredPosts = liveFeatured,
            currentFeaturedPage = currentFeaturedActual,
            topOffsetPx = deps.topOffsetPxProvider(),
            currentLayoutSignature = currentLayoutSignature,
            resolvedTargetListIndex = listIdx,
          )
      if (!alreadyApplied) {
        scrollToListTarget(
          postsListState = deps.postsListState,
          targetListIndex = listIdx,
          topOffsetPx = deps.topOffsetPxProvider(),
          offsetFromTopBarPx = targetOffsetFromTopBar,
          hasFeaturedPosts = hasFeatured,
          runProgrammaticScroll = deps.runProgrammaticScroll,
        )
      }
    }
    else -> {
      val survivor =
        resolveSurvivorCandidateIndex(
          candidatePostIdsBelow = anchor.candidatePostIdsBelow,
          featuredPosts = liveFeatured,
          loadedItems = snapshotList?.items.orEmpty(),
          placeholdersBefore = snapshotList?.placeholdersBefore ?: 0,
        )
      if (survivor != null) {
        scrollToAnchorDestination(survivor, deps)
      } else {
        scrollAndReanchorPost(
          deps = deps,
          targetPostId = anchor.postId,
          fallbackHomeIndex = anchor.fallbackHomeIndex,
          materializedOffsetFromTopBarPx = if (sameLayout) anchor.offsetFromTopBarPx else 0,
          candidatePostIdsBelow = anchor.candidatePostIdsBelow,
        )
      }
    }
  }
}

private sealed interface AnchorResolveOutcome {
  data object Aborted : AnchorResolveOutcome

  data class Found(val listIndex: Int) : AnchorResolveOutcome

  data class Vanished(val survivor: AnchorScrollDestination?) : AnchorResolveOutcome
}

private const val PLACEHOLDER_REANCHOR_TIMEOUT_MS = 1_500L
