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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.core.model.local.FeaturedPostItem
import dev.sasikanth.rss.reader.core.model.local.PostsSortOrder
import dev.sasikanth.rss.reader.core.model.local.PostsType
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.reader.ui.resolveReaderBackdropScrollVisibility
import dev.sasikanth.rss.reader.ui.AmbientSourceEntry
import dev.sasikanth.rss.reader.ui.LocalAppAmbientBackdropController
import dev.sasikanth.rss.reader.ui.postItemCollapseAlpha
import dev.sasikanth.rss.reader.ui.resolveHomeAmbientBackdropSpec
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
internal fun rememberFeaturedPagerPhaseState(
  featuredPostsPagerState: PagerState,
  featuredPosts: ImmutableList<FeaturedPostItem>,
  activeSourceId: String?,
  postsType: PostsType,
  postsSortOrder: PostsSortOrder,
  runProgrammaticScroll: suspend (suspend () -> Unit) -> Unit,
): FeaturedPagerPhaseState {
  val phaseState = remember { FeaturedPagerPhaseState() }
  val featuredStructureKey = remember(activeSourceId, postsType, postsSortOrder) { Any() }

  phaseState.reconcile(
    structureKey = featuredStructureKey,
    currentPagerPage = featuredPostsPagerState.currentPage,
    featuredPosts = featuredPosts,
  )

  val currentFeaturedPosts by rememberUpdatedState(featuredPosts)
  val currentFeaturedPhaseOffset by rememberUpdatedState(phaseState.phaseOffset)
  val currentRunProgrammaticScroll by rememberUpdatedState(runProgrammaticScroll)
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
          currentRunProgrammaticScroll { featuredPostsPagerState.scrollToPage(targetVirtualPage) }
        }
      }
  }

  return phaseState
}

@Composable
internal fun rememberHomeBackdropScrollVisibility(
  postsListState: LazyListState,
  featuredPostsPagerState: PagerState,
  featuredPosts: ImmutableList<FeaturedPostItem>,
  featuredPhaseOffset: Int,
  exitController: PostListExitController,
): () -> Float {
  val density = LocalDensity.current
  val currentFeaturedPosts by rememberUpdatedState(featuredPosts)
  val currentFeaturedPhaseOffset by rememberUpdatedState(featuredPhaseOffset)
  val backdropFadeDistancePx = with(density) { 260.dp.toPx() }
  return remember(postsListState, featuredPostsPagerState, exitController, backdropFadeDistancePx) {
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
}

@Composable
internal fun HomeAmbientBackdropEffect(
  featuredPosts: ImmutableList<FeaturedPostItem>,
  featuredPostsPagerState: PagerState,
  featuredPhaseOffset: Int,
  themeVariant: ThemeVariant,
  scrollVisibilityProvider: () -> Float,
) {
  val ambientBackdropController = LocalAppAmbientBackdropController.current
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
    scrollVisibilityProvider,
  ) {
    if (ambientBackdropController != null) {
      if (homeBackdropEntries.isEmpty()) {
        ambientBackdropController.clearHomeSource()
      } else {
        ambientBackdropController.updateHomeSource(
          entries = homeBackdropEntries,
          exactPageProvider = homeExactPageProvider,
          scrollVisibilityProvider = scrollVisibilityProvider,
        )
      }
    }
  }
  DisposableEffect(ambientBackdropController) {
    onDispose { ambientBackdropController?.clearHomeSource() }
  }

  LaunchedEffect(featuredPosts.isEmpty(), themeVariant, ambientBackdropController) {
    if (featuredPosts.isEmpty() || themeVariant != ThemeVariant.Dynamic) {
      ambientBackdropController?.updateHomeSeedTransition(
        fromSeedColor = null,
        toSeedColor = null,
        progress = 0f,
      )
    }
  }
}

@Stable
internal class FeaturedPagerPhaseState {
  var phaseOffset: Int = 0
    private set

  private var lastPosts: List<FeaturedPostItem> = emptyList()
  private var activePostId: String? = null
  private var lastStructureKey: Any? = null

  fun reconcile(
    structureKey: Any,
    currentPagerPage: Int,
    featuredPosts: ImmutableList<FeaturedPostItem>,
  ) {
    if (structureKey !== lastStructureKey) {
      lastStructureKey = structureKey
      phaseOffset = 0
      lastPosts = featuredPosts
      activePostId =
        featuredPosts
          .getOrNull(featuredActualIndex(currentPagerPage, featuredPosts.size, 0))
          ?.resolvedPost
          ?.id
    } else if (featuredPosts.size <= 1) {
      phaseOffset = 0
      lastPosts = featuredPosts
      activePostId = featuredPosts.firstOrNull()?.resolvedPost?.id
    } else if (featuredPosts !== lastPosts) {
      if (hasSameFeaturedPostOrder(lastPosts, featuredPosts)) {
        lastPosts = featuredPosts
      } else {
        val keptIndex =
          activePostId?.let { id -> featuredPosts.indexOfFirst { it.resolvedPost.id == id } } ?: -1
        val targetActual =
          if (keptIndex >= 0) {
            keptIndex
          } else {
            featuredActualIndex(currentPagerPage, lastPosts.size.coerceAtLeast(1), phaseOffset)
              .coerceIn(0, featuredPosts.lastIndex)
          }
        phaseOffset = computeFeaturedPhaseOffset(currentPagerPage, targetActual, featuredPosts.size)
        lastPosts = featuredPosts
        activePostId = featuredPosts.getOrNull(targetActual)?.resolvedPost?.id
      }
    } else {
      activePostId =
        featuredPosts
          .getOrNull(featuredActualIndex(currentPagerPage, featuredPosts.size, phaseOffset))
          ?.resolvedPost
          ?.id
    }
  }

  fun setActivePostId(postId: String) {
    activePostId = postId
  }
}
