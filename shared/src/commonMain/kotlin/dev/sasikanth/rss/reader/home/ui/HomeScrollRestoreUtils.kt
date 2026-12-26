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

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.data.repository.PostKey
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import kotlinx.coroutines.flow.first

@Immutable
internal data class MarkAboveScrollTarget(val anchor: PostKey, val markedPosts: Set<PostKey>)

internal sealed interface AnchorScrollDestination {
  data class Featured(val page: Int) : AnchorScrollDestination

  data class ListItem(val listIndex: Int, val hasFeaturedPosts: Boolean) : AnchorScrollDestination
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

internal fun postMatchesActiveSource(post: ResolvedPost, activeSource: Source?): Boolean {
  return when (activeSource) {
    null -> true
    is Feed -> post.sourceId == activeSource.id
    is FeedGroup -> post.sourceId in activeSource.feedIds
    else -> true
  }
}
