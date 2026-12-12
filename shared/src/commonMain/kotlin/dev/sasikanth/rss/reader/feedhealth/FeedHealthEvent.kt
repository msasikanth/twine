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

package dev.sasikanth.rss.reader.feedhealth

sealed interface FeedHealthEvent {
  data class SelectFilter(val filter: FeedHealthFilter) : FeedHealthEvent

  data class SelectSortOrder(val sortOrder: FeedHealthSortOrder) : FeedHealthEvent

  data class RetryFeed(val feedId: String) : FeedHealthEvent

  data object RetryAllIssues : FeedHealthEvent

  data class TogglePauseFeed(val feedId: String, val isPaused: Boolean) : FeedHealthEvent

  data class RequestRemoveFeed(val feedId: String, val feedName: String) : FeedHealthEvent

  data class UndoRemoveFeed(val feedId: String) : FeedHealthEvent

  data class CommitRemoveFeed(val feedId: String) : FeedHealthEvent
}

sealed interface FeedHealthEffect {
  data class ShowUndoRemoveSnackbar(val feedId: String, val feedName: String) : FeedHealthEffect
}
