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

package dev.sasikanth.rss.reader.group

import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.data.repository.FeedsOrderBy

sealed interface GroupEvent {

  data class OnGroupNameChanged(val name: String) : GroupEvent

  data class OnGroupsSelected(val groupIds: Set<String>) : GroupEvent

  data class OnCreateGroup(val name: String) : GroupEvent

  data class OnToggleMoveGroupSelection(val feedGroup: FeedGroup) : GroupEvent

  data object OnClearMoveGroupSelection : GroupEvent

  data object OnUngroupClicked : GroupEvent

  data class OnFeedsSortOrderChanged(val feedsOrderBy: FeedsOrderBy) : GroupEvent

  data object OnCancelSelectionClicked : GroupEvent

  data class OnFeedClicked(val feed: Feed) : GroupEvent

  data class OnFeedSelected(val feed: Feed) : GroupEvent

  data object OnDeleteSelectedFeedsClicked : GroupEvent

  data object DeleteSelectedSources : GroupEvent

  data object DismissDeleteConfirmation : GroupEvent
}
