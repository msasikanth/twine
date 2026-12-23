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

import androidx.compose.animation.core.EaseInSine
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.app.LocalIsFloatingPane
import dev.sasikanth.rss.reader.components.HorizontalPageIndicators
import dev.sasikanth.rss.reader.components.PageIndicatorState
import dev.sasikanth.rss.reader.core.model.local.FeaturedPostItem
import dev.sasikanth.rss.reader.core.model.local.PostsType
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.data.repository.MarkAsReadOn
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.utils.ParallaxAlignment
import dev.sasikanth.rss.reader.utils.PerformHapticOnPageChange
import dev.sasikanth.rss.reader.utils.getOffsetFractionForPage
import dev.sasikanth.rss.reader.utils.inverse
import kotlin.math.absoluteValue
import kotlin.math.floor
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged

internal const val FEATURED_PAGER_VIRTUAL_PAGE_COUNT = 12_000

internal fun featuredPagerPageCount(actualCount: Int): Int =
  if (actualCount > 1) FEATURED_PAGER_VIRTUAL_PAGE_COUNT else actualCount

internal fun featuredActualIndex(virtualPage: Int, actualCount: Int): Int =
  when {
    actualCount <= 0 -> -1
    actualCount == 1 -> 0
    else -> ((virtualPage % actualCount) + actualCount) % actualCount
  }

internal fun featuredInitialPage(actualCount: Int, actualIndex: Int = 0): Int {
  if (actualCount <= 1) return 0
  val safeIndex = actualIndex.coerceIn(0, actualCount - 1)
  val mid = FEATURED_PAGER_VIRTUAL_PAGE_COUNT / 2
  return mid - (mid % actualCount) + safeIndex
}

internal fun isFeaturedVirtualPageCentered(virtualPage: Int, actualCount: Int): Boolean {
  if (actualCount <= 1) return true
  val margin = (actualCount * 2).coerceAtMost(FEATURED_PAGER_VIRTUAL_PAGE_COUNT / 4)
  return virtualPage in margin until (FEATURED_PAGER_VIRTUAL_PAGE_COUNT - margin)
}

internal fun nearestFeaturedVirtualPage(
  currentVirtualPage: Int,
  targetActualIndex: Int,
  actualCount: Int,
): Int {
  if (actualCount <= 1) return 0
  val safeTarget = targetActualIndex.coerceIn(0, actualCount - 1)
  val basePage =
    if (isFeaturedVirtualPageCentered(currentVirtualPage, actualCount)) {
      currentVirtualPage
    } else {
      featuredInitialPage(actualCount, actualIndex = 0)
    }
  val currentActual = featuredActualIndex(basePage, actualCount)
  var delta = safeTarget - currentActual
  if (delta > actualCount / 2) {
    delta -= actualCount
  } else if (delta < -(actualCount / 2)) {
    delta += actualCount
  }
  return (basePage + delta).coerceIn(0, FEATURED_PAGER_VIRTUAL_PAGE_COUNT - 1)
}

internal fun resolveReanchoredFeaturedActualIndex(
  previousCount: Int,
  previousActualIndex: Int,
  previousPostId: String?,
  newFeaturedPosts: List<FeaturedPostItem>,
): Int {
  if (newFeaturedPosts.size <= 1 || previousCount <= 1) return 0
  if (previousPostId != null) {
    val keptIndex = newFeaturedPosts.indexOfFirst { it.resolvedPost.id == previousPostId }
    if (keptIndex >= 0) return keptIndex
  }
  return previousActualIndex.coerceIn(0, newFeaturedPosts.lastIndex)
}

internal fun resolveLoopingIndicatorPosition(
  virtualPage: Int,
  pageOffsetFraction: Float,
  actualCount: Int,
): Float {
  if (actualCount <= 1) return 0f
  val actualPage = featuredActualIndex(virtualPage, actualCount)
  val lastIndex = actualCount - 1
  val clampedOffset = pageOffsetFraction.coerceIn(-0.5f, 0.5f)
  return when {
    actualPage == lastIndex && clampedOffset > 0f -> lastIndex * (1f - clampedOffset)
    actualPage == 0 && clampedOffset < 0f -> lastIndex * (-clampedOffset)
    else -> (actualPage + clampedOffset).coerceIn(0f, lastIndex.toFloat())
  }
}

internal fun resolveFeaturedForwardReadIndices(
  anchorVirtualPage: Int,
  settledVirtualPage: Int,
  actualCount: Int,
): List<Int> {
  if (actualCount <= 1 || settledVirtualPage <= anchorVirtualPage) return emptyList()
  val steps = (settledVirtualPage - anchorVirtualPage).coerceAtMost(actualCount - 1)
  val startVirtualPage = settledVirtualPage - steps
  return List(steps) { offset -> featuredActualIndex(startVirtualPage + offset, actualCount) }
}

@Composable
internal fun FeaturedSection(
  paddingValues: PaddingValues,
  featuredPosts: ImmutableList<FeaturedPostItem>,
  pagerState: PagerState,
  postsType: PostsType,
  markAsReadOn: MarkAsReadOn,
  modifier: Modifier = Modifier,
  markFeaturedPostAsReadOnScroll: (String) -> Unit,
  onItemClick: (ResolvedPost, postIndex: Int) -> Unit,
  onPostBookmarkClick: (ResolvedPost) -> Unit,
  onPostCommentsClick: (String) -> Unit,
  onPostSourceClick: (String) -> Unit,
  updateReadStatus: (id: String, updatedReadStatus: Boolean) -> Unit,
  hasNonFeaturedPosts: Boolean,
  onMarkAboveAsRead: (ResolvedPost) -> Unit,
  onMarkBelowAsRead: (ResolvedPost) -> Unit,
  isProgrammaticScroll: () -> Boolean = { false },
) {
  val layoutDirection = LocalLayoutDirection.current
  val density = LocalDensity.current
  val isFloatingPane = LocalIsFloatingPane.current

  val systemBarsPaddingValues =
    if (isFloatingPane) {
      null
    } else {
      val systemBars = WindowInsets.systemBars
      remember(systemBars, density) {
        systemBars.only(WindowInsetsSides.Horizontal).asPaddingValues(density)
      }
    }
  val systemBarsStartPadding =
    remember(systemBarsPaddingValues, layoutDirection) {
      systemBarsPaddingValues?.calculateStartPadding(layoutDirection) ?: 0.dp
    }
  val systemBarsEndPadding =
    remember(systemBarsPaddingValues, layoutDirection) {
      systemBarsPaddingValues?.calculateEndPadding(layoutDirection) ?: 0.dp
    }

  val isFeaturedVisibleState = remember { mutableStateOf(true) }
  val currentFeaturedPosts by rememberUpdatedState(featuredPosts)
  val currentMarkFeaturedPostAsReadOnScroll by rememberUpdatedState(markFeaturedPostAsReadOnScroll)
  val currentIsProgrammaticScroll by rememberUpdatedState(isProgrammaticScroll)

  pagerState.PerformHapticOnPageChange(
    enabled = featuredPosts.size > 1,
    isProgrammaticScroll = { currentIsProgrammaticScroll() },
  )

  LaunchedEffect(pagerState, markAsReadOn, featuredPosts.size) {
    if (markAsReadOn != MarkAsReadOn.Scroll || featuredPosts.size <= 1) return@LaunchedEffect

    var anchorVirtualPage: Int? = null

    snapshotFlow {
        Triple(pagerState.settledPage, pagerState.isScrollInProgress, isFeaturedVisibleState.value)
      }
      .distinctUntilChanged()
      .collectLatest { (settledPage, isScrolling, isVisible) ->
        val posts = currentFeaturedPosts
        if (!isFeaturedVirtualPageCentered(settledPage, posts.size)) return@collectLatest
        if (currentIsProgrammaticScroll()) {
          anchorVirtualPage = settledPage
          return@collectLatest
        }
        if (!isVisible || isScrolling) return@collectLatest

        val previousAnchor = anchorVirtualPage
        if (previousAnchor == null || settledPage <= previousAnchor) {
          anchorVirtualPage = settledPage
          return@collectLatest
        }

        delay(500)
        if (currentIsProgrammaticScroll()) {
          anchorVirtualPage = pagerState.settledPage
          return@collectLatest
        }

        val latestPosts = currentFeaturedPosts
        resolveFeaturedForwardReadIndices(
            anchorVirtualPage = previousAnchor,
            settledVirtualPage = settledPage,
            actualCount = latestPosts.size,
          )
          .forEach { index ->
            val post = latestPosts.getOrNull(index)?.resolvedPost
            if (post != null && !post.read) {
              currentMarkFeaturedPostAsReadOnScroll(post.id)
            }
          }
        anchorVirtualPage = settledPage
      }
  }

  Box(
    modifier.onVisibilityChanged(minFractionVisible = 0.05f) { isFeaturedVisibleState.value = it }
  ) {
    val contentPadding =
      remember(featuredPosts.isNotEmpty()) {
        PaddingValues(
          start = 8.dp,
          end = 8.dp,
          bottom = if (featuredPosts.isNotEmpty()) 24.dp else 0.dp,
        )
      }

    val featuredPostKey =
      remember(featuredPosts) {
        { page: Int ->
          val actualIndex = featuredActualIndex(page, featuredPosts.size)
          featuredPosts.getOrNull(actualIndex)?.let {
            "${page}_${PostListKey.encode(it.resolvedPost)}"
          } ?: page
        }
      }

    HorizontalPager(
      modifier = Modifier.padding(start = systemBarsStartPadding, end = systemBarsEndPadding),
      state = pagerState,
      verticalAlignment = Alignment.Top,
      contentPadding = contentPadding,
      pageSpacing = 8.dp,
      beyondViewportPageCount = 1,
      key = featuredPostKey,
    ) { page ->
      val actualIndex = featuredActualIndex(page, featuredPosts.size)
      val featuredPost = featuredPosts.getOrNull(actualIndex)
      if (featuredPost != null) {
        val postWithMetadata = featuredPost.resolvedPost
        val imageAlignment =
          remember(page, pagerState) {
            ParallaxAlignment(
              horizontalBias = { pagerState.getOffsetFractionForPage(page) },
              multiplier = 2f,
            )
          }

        val contentAlphaProvider =
          remember(page, pagerState) {
            {
              val pageOffset = pagerState.getOffsetFractionForPage(page)
              calculateContentAlpha(pageOffset)
            }
          }

        val isActiveAndSettled =
          remember(page, pagerState) {
            {
              isFeaturedVisibleState.value &&
                !pagerState.isScrollInProgress &&
                pagerState.currentPage == page
            }
          }

        FeaturedPostItem(
          item = postWithMetadata,
          contentAlphaProvider = contentAlphaProvider,
          onClick = { onItemClick(postWithMetadata, actualIndex) },
          onBookmarkClick = { onPostBookmarkClick(postWithMetadata) },
          onCommentsClick = { onPostCommentsClick(postWithMetadata.commentsLink!!) },
          onSourceClick = { onPostSourceClick(postWithMetadata.sourceId) },
          updateReadStatus = { updatedReadStatus ->
            updateReadStatus(postWithMetadata.id, updatedReadStatus)
          },
          modifier =
            Modifier.padding(
              top =
                (paddingValues.calculateTopPadding() - FeaturedItemHighlightPadding).coerceAtLeast(
                  0.dp
                )
            ),
          sharedElementScope =
            if (page == pagerState.currentPage) PostSharedElementScope.Home else null,
          onMarkAboveAsRead =
            if (actualIndex > 0) {
              { onMarkAboveAsRead(postWithMetadata) }
            } else {
              null
            },
          onMarkBelowAsRead =
            if (actualIndex < featuredPosts.lastIndex || hasNonFeaturedPosts) {
              { onMarkBelowAsRead(postWithMetadata) }
            } else {
              null
            },
        ) { cornerRadiusProvider ->
          FeaturedImage(
            imageUrl = postWithMetadata.imageUrl,
            alignment = imageAlignment,
            isActiveAndSettled = isActiveAndSettled,
            externalCornerRadiusProvider = cornerRadiusProvider,
          )
        }
      }
    }

    if (featuredPosts.size > 1) {
      val featuredCount = featuredPosts.size
      val pageIndicatorState =
        remember(pagerState, featuredCount) {
          object : PageIndicatorState {
            override val pageOffset: Float
              get() {
                val position =
                  resolveLoopingIndicatorPosition(
                    virtualPage = pagerState.currentPage,
                    pageOffsetFraction = pagerState.currentPageOffsetFraction,
                    actualCount = featuredCount,
                  )
                return position - floor(position)
              }

            override val selectedPage: Int
              get() {
                val position =
                  resolveLoopingIndicatorPosition(
                    virtualPage = pagerState.currentPage,
                    pageOffsetFraction = pagerState.currentPageOffsetFraction,
                    actualCount = featuredCount,
                  )
                return floor(position).toInt().coerceIn(0, featuredCount - 1)
              }

            override val pageCount: Int
              get() = featuredCount
          }
        }

      HorizontalPageIndicators(
        modifier =
          Modifier.padding(
              start = systemBarsStartPadding,
              top = 8.dp,
              end = systemBarsEndPadding,
              bottom = 8.dp,
            )
            .align(Alignment.BottomCenter),
        pageIndicatorState = pageIndicatorState,
      )
    }
  }
}

private fun calculateContentAlpha(pageOffset: Float): Float {
  val offsetAbsolute = minOf(1f, pageOffset.absoluteValue)
  return EaseInSine.transform(offsetAbsolute.inverse())
}
