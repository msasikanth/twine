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
import androidx.compose.animation.core.EaseInSine
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.setValue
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
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.PostItemCollapseSpring
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.postItemCollapse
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

@Composable
internal fun FeaturedSection(
  paddingValues: PaddingValues,
  featuredPosts: ImmutableList<FeaturedPostItem>,
  pagerState: PagerState,
  postsType: PostsType,
  markAsReadOn: MarkAsReadOn,
  markFeaturedPostAsReadOnScroll: (String) -> Unit,
  onItemClick: (ResolvedPost, postIndex: Int) -> Unit,
  onPostBookmarkClick: (ResolvedPost) -> Unit,
  onPostCommentsClick: (String) -> Unit,
  onPostSourceClick: (String) -> Unit,
  updateReadStatus: (id: String, updatedReadStatus: Boolean) -> Unit,
  hasNonFeaturedPosts: Boolean,
  onMarkAboveAsRead: (ResolvedPost) -> Unit,
  onMarkBelowAsRead: (ResolvedPost) -> Unit,
  exitController: PostListExitController,
  modifier: Modifier = Modifier,
  featuredPhaseOffset: Int = 0,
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

  LaunchedEffect(pagerState, markAsReadOn, featuredPosts.size, featuredPhaseOffset) {
    if (markAsReadOn != MarkAsReadOn.Scroll || featuredPosts.size <= 1) return@LaunchedEffect

    var anchorVirtualPage: Int? = null
    var suppressUntilSettled = false

    snapshotFlow {
        FeaturedScrollSnapshot(
          settledPage = pagerState.settledPage,
          isScrolling = pagerState.isScrollInProgress,
          isVisible = isFeaturedVisibleState.value,
          isProgrammatic = currentIsProgrammaticScroll(),
        )
      }
      .distinctUntilChanged()
      .collectLatest { snapshot ->
        val posts = currentFeaturedPosts
        if (!isFeaturedVirtualPageCentered(snapshot.settledPage, posts.size)) return@collectLatest
        if (snapshot.isProgrammatic) {
          anchorVirtualPage = snapshot.settledPage
          suppressUntilSettled = true
          return@collectLatest
        }
        if (suppressUntilSettled) {
          if (!snapshot.isScrolling) {
            anchorVirtualPage = snapshot.settledPage
            suppressUntilSettled = false
          }
          return@collectLatest
        }
        if (!snapshot.isVisible || snapshot.isScrolling) return@collectLatest

        val previousAnchor = anchorVirtualPage
        if (previousAnchor == null || snapshot.settledPage <= previousAnchor) {
          anchorVirtualPage = snapshot.settledPage
          return@collectLatest
        }

        delay(500)
        if (currentIsProgrammaticScroll()) {
          anchorVirtualPage = pagerState.settledPage
          suppressUntilSettled = true
          return@collectLatest
        }

        val latestPosts = currentFeaturedPosts
        resolveFeaturedForwardReadIndices(
            anchorVirtualPage = previousAnchor,
            settledVirtualPage = snapshot.settledPage,
            actualCount = latestPosts.size,
            phaseOffset = featuredPhaseOffset,
          )
          .forEach { index ->
            val post = latestPosts.getOrNull(index)?.resolvedPost
            if (post != null && !post.read) {
              currentMarkFeaturedPostAsReadOnScroll(post.id)
            }
          }
        anchorVirtualPage = snapshot.settledPage
      }
  }

  val hasFeatured = featuredPosts.isNotEmpty()
  val lastFeaturedHolder = remember { LastFeaturedPostHolder() }
  val activeFeaturedPostId =
    if (hasFeatured) {
      val activeIdx =
        featuredActualIndex(pagerState.currentPage, featuredPosts.size, featuredPhaseOffset)
      val activeItem = featuredPosts.getOrNull(activeIdx) ?: featuredPosts.firstOrNull()
      val activeId = activeItem?.resolvedPost?.id
      lastFeaturedHolder.post = activeItem
      lastFeaturedHolder.collapsedByExitController =
        activeId != null && exitController.isExiting(activeId)
      activeId
    } else {
      if (lastFeaturedHolder.collapsedByExitController) {
        lastFeaturedHolder.post = null
      }
      null
    }
  val sectionProgress = remember { Animatable(if (hasFeatured) 1f else 0f) }
  LaunchedEffect(hasFeatured) {
    if (hasFeatured) {
      sectionProgress.animateTo(targetValue = 1f, animationSpec = PostItemCollapseSpring)
    } else {
      if (lastFeaturedHolder.collapsedByExitController) {
        sectionProgress.snapTo(0f)
        lastFeaturedHolder.post = null
        lastFeaturedHolder.collapsedByExitController = false
      } else {
        sectionProgress.animateTo(targetValue = 0f, animationSpec = PostItemCollapseSpring)
        lastFeaturedHolder.post = null
      }
    }
  }
  val topPadding = paddingValues.calculateTopPadding()
  val topPaddingPx = with(LocalDensity.current) { topPadding.roundToPx() }

  Box(modifier = modifier) {
    if (topPadding > 0.dp) {
      Spacer(Modifier.height(topPadding))
    }

    val shouldRenderSection =
      shouldRenderFeaturedSection(
        hasFeatured = hasFeatured,
        hasLastFeaturedPost = lastFeaturedHolder.post != null,
        collapsedByExitController = lastFeaturedHolder.collapsedByExitController,
        sectionProgress =
          if (
            !hasFeatured &&
              !lastFeaturedHolder.collapsedByExitController &&
              lastFeaturedHolder.post != null
          ) {
            sectionProgress.value
          } else {
            0f
          },
      )
    if (shouldRenderSection) {
      Box(
        Modifier.postItemCollapse(minHeightPx = topPaddingPx) {
            val activeId = activeFeaturedPostId
            val isExitingActive = activeId != null && exitController.isExiting(activeId)
            val exitingProgress =
              if (isExitingActive && activeId != null) {
                exitController.progressOf(activeId)
              } else {
                1f
              }
            resolveFeaturedSectionCollapseProgress(
              hasFeatured = hasFeatured,
              sectionProgress = sectionProgress.value,
              isExitingActive = isExitingActive,
              exitingProgress = exitingProgress,
              collapsedByExitController = lastFeaturedHolder.collapsedByExitController,
            )
          }
          .onVisibilityChanged(minFractionVisible = 0.05f) { isFeaturedVisibleState.value = it }
      ) {
        if (hasFeatured) {
          val contentPadding =
            remember(featuredPosts.isNotEmpty()) {
              PaddingValues(
                start = 8.dp,
                end = 8.dp,
                bottom = if (featuredPosts.isNotEmpty()) 24.dp else 0.dp,
              )
            }

          val featuredPostKey =
            remember(featuredPosts, featuredPhaseOffset) {
              { page: Int ->
                val actualIndex = featuredActualIndex(page, featuredPosts.size, featuredPhaseOffset)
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
            val actualIndex = featuredActualIndex(page, featuredPosts.size, featuredPhaseOffset)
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
                      (paddingValues.calculateTopPadding() - FeaturedItemHighlightPadding)
                        .coerceAtLeast(0.dp)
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
        } else {
          val exitingPost = lastFeaturedHolder.post?.resolvedPost
          if (exitingPost != null) {
            Box(
              modifier =
                Modifier.padding(
                  start = systemBarsStartPadding + 8.dp,
                  end = systemBarsEndPadding + 8.dp,
                  bottom = 24.dp,
                )
            ) {
              FeaturedPostItem(
                item = exitingPost,
                contentAlphaProvider = { 1f },
                onClick = {},
                onBookmarkClick = {},
                onCommentsClick = {},
                onSourceClick = {},
                updateReadStatus = {},
                modifier =
                  Modifier.padding(
                    top =
                      (paddingValues.calculateTopPadding() - FeaturedItemHighlightPadding)
                        .coerceAtLeast(0.dp)
                  ),
              ) { cornerRadiusProvider ->
                FeaturedImage(
                  imageUrl = exitingPost.imageUrl,
                  alignment = Alignment.Center,
                  isActiveAndSettled = { false },
                  externalCornerRadiusProvider = cornerRadiusProvider,
                )
              }
            }
          }
        }

        AnimatedVisibility(
          visible = featuredPosts.size > 1,
          enter = fadeIn(animationSpec = FloatingEnterEffectSpec),
          exit = fadeOut(animationSpec = FloatingExitEffectSpec),
          modifier =
            Modifier.padding(
                start = systemBarsStartPadding,
                top = 8.dp,
                end = systemBarsEndPadding,
                bottom = 8.dp,
              )
              .align(Alignment.BottomCenter),
        ) {
          val featuredCount = featuredPosts.size.coerceAtLeast(2)
          val pageIndicatorState =
            remember(pagerState, featuredCount, featuredPhaseOffset) {
              object : PageIndicatorState {
                override val pageOffset: Float
                  get() {
                    val position =
                      resolveLoopingIndicatorPosition(
                        virtualPage = pagerState.currentPage,
                        pageOffsetFraction = pagerState.currentPageOffsetFraction,
                        actualCount = featuredCount,
                        phaseOffset = featuredPhaseOffset,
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
                        phaseOffset = featuredPhaseOffset,
                      )
                    return floor(position).toInt().coerceIn(0, featuredCount - 1)
                  }

                override val pageCount: Int
                  get() = featuredCount
              }
            }

          HorizontalPageIndicators(pageIndicatorState = pageIndicatorState)
        }
      }
    }
  }
}

internal fun featuredPagerPageCount(actualCount: Int): Int =
  if (actualCount > 1) FEATURED_PAGER_VIRTUAL_PAGE_COUNT else actualCount

internal fun computeFeaturedPhaseOffset(
  virtualPage: Int,
  targetActualIndex: Int,
  actualCount: Int,
): Int {
  if (actualCount <= 1) return 0
  val safeTarget = targetActualIndex.coerceIn(0, actualCount - 1)
  return (((safeTarget - virtualPage) % actualCount) + actualCount) % actualCount
}

internal fun featuredActualIndex(virtualPage: Int, actualCount: Int, phaseOffset: Int = 0): Int =
  when {
    actualCount <= 0 -> -1
    actualCount == 1 -> 0
    else -> (((virtualPage + phaseOffset) % actualCount) + actualCount) % actualCount
  }

internal fun featuredInitialPage(
  actualCount: Int,
  actualIndex: Int = 0,
  phaseOffset: Int = 0,
): Int {
  if (actualCount <= 1) return 0
  val safeIndex = actualIndex.coerceIn(0, actualCount - 1)
  val mid = FEATURED_PAGER_VIRTUAL_PAGE_COUNT / 2
  val midActual = featuredActualIndex(mid, actualCount, phaseOffset)
  return mid + ((safeIndex - midActual + actualCount) % actualCount)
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
  phaseOffset: Int = 0,
): Int {
  if (actualCount <= 1) return 0
  val safeTarget = targetActualIndex.coerceIn(0, actualCount - 1)
  val basePage =
    if (isFeaturedVirtualPageCentered(currentVirtualPage, actualCount)) {
      currentVirtualPage
    } else {
      featuredInitialPage(actualCount, actualIndex = 0, phaseOffset = phaseOffset)
    }
  val currentActual = featuredActualIndex(basePage, actualCount, phaseOffset)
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
  phaseOffset: Int = 0,
): Float {
  if (actualCount <= 1) return 0f
  val actualPage = featuredActualIndex(virtualPage, actualCount, phaseOffset)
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
  phaseOffset: Int = 0,
): List<Int> {
  if (actualCount <= 1 || settledVirtualPage <= anchorVirtualPage) return emptyList()
  val steps = (settledVirtualPage - anchorVirtualPage).coerceAtMost(actualCount - 1)
  val startVirtualPage = settledVirtualPage - steps
  return List(steps) { offset ->
    featuredActualIndex(startVirtualPage + offset, actualCount, phaseOffset)
  }
}

private fun calculateContentAlpha(pageOffset: Float): Float {
  val offsetAbsolute = minOf(1f, pageOffset.absoluteValue)
  return EaseInSine.transform(offsetAbsolute.inverse())
}

internal fun resolveNextSurvivingFeaturedVirtualPage(
  currentVirtualPage: Int,
  featuredPosts: List<FeaturedPostItem>,
  exitingPostIds: Set<String>,
  phaseOffset: Int = 0,
): Int? {
  val count = featuredPosts.size
  if (count <= 1) return null
  val currentActual = featuredActualIndex(currentVirtualPage, count, phaseOffset)
  if (currentActual !in featuredPosts.indices) return null
  if (featuredPosts[currentActual].resolvedPost.id !in exitingPostIds) return null
  for (step in 1 until count) {
    val candidateActual = (currentActual + step) % count
    if (featuredPosts[candidateActual].resolvedPost.id !in exitingPostIds) {
      return (currentVirtualPage + step).coerceAtMost(FEATURED_PAGER_VIRTUAL_PAGE_COUNT - 1)
    }
  }
  return null
}

internal fun shouldRenderFeaturedSection(
  hasFeatured: Boolean,
  hasLastFeaturedPost: Boolean,
  collapsedByExitController: Boolean,
  sectionProgress: Float,
): Boolean =
  hasFeatured || (!collapsedByExitController && hasLastFeaturedPost && sectionProgress > 0.001f)

internal fun resolveFeaturedSectionCollapseProgress(
  hasFeatured: Boolean,
  sectionProgress: Float,
  isExitingActive: Boolean,
  exitingProgress: Float,
  collapsedByExitController: Boolean,
): Float =
  when {
    !hasFeatured && collapsedByExitController -> 0f
    hasFeatured && isExitingActive -> (sectionProgress * exitingProgress).coerceIn(0f, 1f)
    else -> sectionProgress.coerceIn(0f, 1f)
  }

internal fun hasSameFeaturedPostOrder(
  previous: List<FeaturedPostItem>,
  current: List<FeaturedPostItem>,
): Boolean {
  if (previous.size != current.size) return false
  for (i in previous.indices) {
    if (previous[i].resolvedPost.id != current[i].resolvedPost.id) return false
  }
  return true
}

private data class FeaturedScrollSnapshot(
  val settledPage: Int,
  val isScrolling: Boolean,
  val isVisible: Boolean,
  val isProgrammatic: Boolean,
)

private class LastFeaturedPostHolder {
  var post: FeaturedPostItem? = null
  var collapsedByExitController: Boolean = false
}

internal const val FEATURED_PAGER_VIRTUAL_PAGE_COUNT = 12_000
