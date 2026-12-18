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

package dev.sasikanth.rss.reader.discovery

import androidx.compose.ui.text.input.TextFieldValue
import dev.sasikanth.rss.reader.core.model.DiscoveryFeed

sealed interface DiscoveryEvent {

  data object LoadDiscoveryGroups : DiscoveryEvent

  data object Refresh : DiscoveryEvent

  data class CategorySelected(val category: String?) : DiscoveryEvent

  data class SearchQueryChanged(val query: TextFieldValue) : DiscoveryEvent

  data class AddFeedClicked(val feed: DiscoveryFeed) : DiscoveryEvent

  data class RemoveFeedClicked(val feed: DiscoveryFeed, val requireConfirmation: Boolean) :
    DiscoveryEvent

  data object ConfirmRemoveFeed : DiscoveryEvent

  data object DismissRemoveFeedDialog : DiscoveryEvent

  data class ShowFeedPreview(val feed: DiscoveryFeed, val category: String?) : DiscoveryEvent

  data object RetryFeedPreview : DiscoveryEvent

  data object HideFeedPreview : DiscoveryEvent

  data class ShowCollectionPreview(val collection: ResolvedDiscoveryCollection) : DiscoveryEvent

  data object HideCollectionPreview : DiscoveryEvent

  data class AddCollectionFeeds(val feeds: List<DiscoveryFeed>) : DiscoveryEvent

  data class LookupCustomFeed(val query: String) : DiscoveryEvent

  data object RefreshSubscription : DiscoveryEvent
}
