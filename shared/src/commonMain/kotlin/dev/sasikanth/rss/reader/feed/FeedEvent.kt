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

package dev.sasikanth.rss.reader.feed

sealed interface FeedEvent {

  data object RemoveFeedClicked : FeedEvent

  data class OnFeedNameChanged(val newFeedName: String, val feedId: String) : FeedEvent

  data class OnAlwaysFetchSourceArticleChanged(val newValue: Boolean, val feedId: String) :
    FeedEvent

  data class OnShowFeedFavIconChanged(val newValue: Boolean, val feedId: String) : FeedEvent

  data class OnHideFromAllFeedsChanged(val newValue: Boolean, val feedId: String) : FeedEvent

  data class OnPauseFeedChanged(val isPaused: Boolean, val feedId: String) : FeedEvent

  data class OnEnableNotificationsChanged(val newValue: Boolean, val feedId: String) : FeedEvent

  data class OnMarkPostsAsRead(val feedId: String) : FeedEvent

  data class OnRetryFeed(val feedId: String) : FeedEvent

  data class OnUpdateFeedUrl(val newUrl: String, val feedId: String) : FeedEvent

  data object ClearUrlUpdateError : FeedEvent
}
