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
package dev.sasikanth.rss.reader.home

import androidx.compose.material3.SheetValue
import dev.sasikanth.rss.reader.core.model.local.PostsSortOrder
import dev.sasikanth.rss.reader.core.model.local.PostsType
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.data.repository.AudioSeekDuration
import dev.sasikanth.rss.reader.data.repository.HomeViewMode
import dev.sasikanth.rss.reader.data.repository.PostKey
import dev.sasikanth.rss.reader.home.ui.HomeScrollAnchor

sealed interface HomeEvent {

  data object OnSwipeToRefresh : HomeEvent

  data class OnPostSourceClicked(val feedId: String) : HomeEvent

  data class FeedsSheetStateChanged(val feedsSheetState: SheetValue) : HomeEvent

  data object OnHomeSelected : HomeEvent

  data class OnPostBookmarkClick(val post: ResolvedPost) : HomeEvent

  data class OnPostsTypeChanged(val postsType: PostsType) : HomeEvent

  data class UpdatePostReadStatus(val postId: String, val updatedReadStatus: Boolean) : HomeEvent

  data class MarkPostsAsRead(val source: Source?) : HomeEvent

  data class MarkPostsAsReadByIds(val postIds: Set<String>) : HomeEvent

  data class MarkPostsAboveAsRead(
    val post: ResolvedPost,
    val visiblePostIdsAbove: List<String> = emptyList(),
    val hasOffscreenPostsAbove: Boolean = true,
  ) : HomeEvent

  data class MarkPostsBelowAsRead(
    val post: ResolvedPost,
    val visiblePostIdsBelow: List<String> = emptyList(),
  ) : HomeEvent

  data class FinishPostExits(val postIds: Set<String>) : HomeEvent

  data class StartReaderPostExits(
    val visiblePostIds: Set<String>,
    val allPendingPostIds: Set<String>,
  ) : HomeEvent

  data class UndoMarkPostsAsRead(val posts: Set<PostKey>) : HomeEvent

  data class MarkFeaturedPostsAsRead(val postId: String) : HomeEvent

  data class OnVisiblePostsChanged(
    val visiblePosts: Map<String, Int>,
    val firstVisibleItemIndex: Int,
    val isProgrammaticScroll: Boolean = false,
  ) : HomeEvent

  data class SyncVisiblePosts(val visiblePosts: Map<String, Int>) : HomeEvent

  data class ChangeHomeViewMode(val homeViewMode: HomeViewMode) : HomeEvent

  data class SaveScrollAnchor(val anchor: HomeScrollAnchor) : HomeEvent

  data class RestorePersistedScrollAnchor(val anchor: HomeScrollAnchor) : HomeEvent

  data class ConsumeReaderHandoff(val token: Long) : HomeEvent

  data object OnScreenStopped : HomeEvent

  data class UpdateFeaturedSectionVisibility(val visible: Boolean) : HomeEvent

  data object LoadNewArticlesClick : HomeEvent

  data class OnPostClicked(val post: ResolvedPost) : HomeEvent

  data class ShowPostsSortFilter(val show: Boolean) : HomeEvent

  data class OnBalanceFeedsByWebsiteChanged(val value: Boolean) : HomeEvent

  data class OnPostsSortFilterApplied(
    val postsType: PostsType,
    val postsSortOrder: PostsSortOrder,
  ) : HomeEvent

  data class UpdateAudioSeekForwardDuration(val duration: AudioSeekDuration) : HomeEvent

  data class UpdateAudioSeekBackwardDuration(val duration: AudioSeekDuration) : HomeEvent
}
