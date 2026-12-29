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
package dev.sasikanth.rss.reader.feeds

import androidx.compose.ui.text.input.TextFieldValue
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.NavigationDrawerConfig
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.data.repository.FeedsOrderBy
import dev.sasikanth.rss.reader.data.repository.GroupMembershipMove

sealed interface FeedsEvent {

  data class OnDeleteFeed(val feed: Feed) : FeedsEvent

  data class OnToggleFeedSelection(val source: Source, val groupId: String? = null) : FeedsEvent

  data class OnSourceAddToGroupClicked(val source: Source) : FeedsEvent

  data class OnSourceMoveToGroupClicked(val source: Source, val fromGroupId: String) : FeedsEvent

  data class OnDeleteSourceClicked(val source: Source) : FeedsEvent

  data class OnMarkSourceAsReadClicked(val source: Source) : FeedsEvent

  data class OnFeedNameUpdated(val newFeedName: String, val feedId: String) : FeedsEvent

  data class OnGroupNameUpdated(val newGroupName: String, val groupId: String) : FeedsEvent

  data class OnSourcePinClicked(val source: Source) : FeedsEvent

  data class SearchQueryChanged(val searchQuery: TextFieldValue) : FeedsEvent

  data object ClearSearchQuery : FeedsEvent

  data class OnSourceClick(val source: Source) : FeedsEvent

  data class OnToggleGroupExpanded(val groupId: String) : FeedsEvent

  data class OnSetGroupExpanded(val groupId: String, val expanded: Boolean) : FeedsEvent

  data class OnUngroupFeedClicked(val feedId: String, val groupId: String) : FeedsEvent

  data object UngroupSelectedFeeds : FeedsEvent

  data class OnFeedSortOrderChanged(val feedsOrderBy: FeedsOrderBy) : FeedsEvent

  data class OnHideFeedsWithoutUnreadPostsChanged(val hide: Boolean) : FeedsEvent

  data class OnSourcesTreeUpdated(val mutation: SourcesTreeMutation) : FeedsEvent

  data class OnNavigationDrawerConfigUpdated(val config: NavigationDrawerConfig) : FeedsEvent

  data object TogglePinnedSection : FeedsEvent

  data object OnHomeSelected : FeedsEvent

  data object CancelSourcesSelection : FeedsEvent

  data object PinSelectedSources : FeedsEvent

  data object UnPinSelectedSources : FeedsEvent

  data class UndoUnpinSources(val sources: List<Source>) : FeedsEvent

  data object DeleteSelectedSourcesClicked : FeedsEvent

  data class OnCreateGroup(val name: String) : FeedsEvent

  data class OnGroupsSelected(val groupIds: Set<String>) : FeedsEvent

  data object OnNewFeedClicked : FeedsEvent

  data object OnAddToGroupClicked : FeedsEvent

  data object DismissDeleteConfirmation : FeedsEvent

  data object DeleteSelectedSources : FeedsEvent

  data class OnPinnedSourcePositionChanged(val newSourcesList: List<Source>) : FeedsEvent

  data object MarkOpenPaywallDone : FeedsEvent

  data object MarkOpenAddFeedDone : FeedsEvent

  data object MarkOpenGroupSelectionDone : FeedsEvent
}

data class SourcesTreeMutation(
  val switchToCustomSort: Boolean,
  val visibleRootBefore: List<Source>,
  val visibleRootAfter: List<Source>,
  val affectedGroupFeedsBefore: Map<String, List<Feed>>,
  val affectedGroupFeedsAfter: Map<String, List<Feed>>,
  val groupMembershipChange: GroupMembershipMove?,
)
