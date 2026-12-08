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

import androidx.paging.PagingData
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.data.repository.FeedsOrderBy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

data class GroupState(
  val group: FeedGroup?,
  val feeds: Flow<PagingData<Feed>>,
  val groups: Flow<PagingData<FeedGroup>> = emptyFlow(),
  val selectedSources: Set<Source>,
  val selectedMoveGroupIds: Set<String> = emptySet(),
  val feedsOrderBy: FeedsOrderBy,
  val feedAction: Feed? = null,
  val showDeleteConfirmation: Boolean,
) {

  val isInMultiSelectMode: Boolean
    get() = selectedSources.isNotEmpty()

  val singleSourceToDelete: Source?
    get() = feedAction ?: selectedSources.singleOrNull()

  companion object {

    val DEFAULT =
      GroupState(
        group = null,
        feeds = emptyFlow(),
        groups = emptyFlow(),
        selectedSources = emptySet(),
        selectedMoveGroupIds = emptySet(),
        feedsOrderBy = FeedsOrderBy.Latest,
        feedAction = null,
        showDeleteConfirmation = false,
      )
  }
}
