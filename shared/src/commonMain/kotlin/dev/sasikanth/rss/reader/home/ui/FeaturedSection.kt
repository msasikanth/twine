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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import dev.sasikanth.rss.reader.utils.getOffsetFractionForPage
import dev.sasikanth.rss.reader.utils.inverse
import kotlin.math.absoluteValue
import kotlinx.collections.immutable.ImmutableList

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
          featuredPosts.getOrNull(page)?.let { PostListKey.encode(it.resolvedPost) } ?: page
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
      val featuredPost = featuredPosts.getOrNull(page)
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

        Box(
          modifier =
            Modifier.onVisibilityChanged(minDurationMs = 500) {
              val previousFeaturedPost =
                featuredPosts.getOrNull(page - 1) ?: return@onVisibilityChanged

              if (previousFeaturedPost.resolvedPost.read) return@onVisibilityChanged

              if (it) {
                markFeaturedPostAsReadOnScroll(previousFeaturedPost.resolvedPost.id)
              }
            }
        ) {
          FeaturedPostItem(
            item = postWithMetadata,
            contentAlphaProvider = contentAlphaProvider,
            onClick = { onItemClick(postWithMetadata, page) },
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
              if (page > 0) {
                { onMarkAboveAsRead(postWithMetadata) }
              } else {
                null
              },
            onMarkBelowAsRead =
              if (page < featuredPosts.lastIndex || hasNonFeaturedPosts) {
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
    }

    if (pagerState.pageCount > 1) {
      val pageIndicatorState =
        remember(pagerState) {
          object : PageIndicatorState {
            override val pageOffset: Float
              get() = pagerState.currentPageOffsetFraction

            override val selectedPage: Int
              get() = pagerState.currentPage

            override val pageCount: Int
              get() = pagerState.pageCount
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
