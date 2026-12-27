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
package dev.sasikanth.rss.reader.search

import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.SavedSearch
import dev.sasikanth.rss.reader.core.model.local.SearchContentType
import dev.sasikanth.rss.reader.core.model.local.SearchDateRange
import dev.sasikanth.rss.reader.core.model.local.SearchFilters
import dev.sasikanth.rss.reader.core.model.local.SearchReadStatus
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.core.model.local.Source

sealed interface SearchEvent {

  data class SearchPosts(
    val query: String,
    val searchSortOrder: SearchSortOrder,
    val sourceIds: List<String> = emptyList(),
    val filters: SearchFilters = SearchFilters.DEFAULT,
    val hasSourceFilter: Boolean = sourceIds.isNotEmpty(),
  ) : SearchEvent

  data object ClearSearchResults : SearchEvent

  data class SearchSortOrderChanged(val searchSortOrder: SearchSortOrder) : SearchEvent

  data class OnReadStatusChanged(val readStatus: SearchReadStatus) : SearchEvent

  data class OnOnlyBookmarkedChanged(val onlyBookmarked: Boolean) : SearchEvent

  data class OnContentTypeChanged(val contentType: SearchContentType) : SearchEvent

  data class OnDateRangeChanged(val dateRange: SearchDateRange) : SearchEvent

  data class OnAuthorChanged(val author: String?) : SearchEvent

  data class AuthorSearchQueryChanged(val query: String) : SearchEvent

  data object LoadAuthors : SearchEvent

  data object ClearSearchQuery : SearchEvent

  data object ClearAllFilters : SearchEvent

  data class OnPostBookmarkClick(val post: ResolvedPost) : SearchEvent

  data class UpdatePostReadStatus(val postId: String, val updatedReadStatus: Boolean) : SearchEvent

  data class OnSourceChanged(val source: Source?) : SearchEvent

  data class ApplySavedSearch(val savedSearch: SavedSearch) : SearchEvent

  data class SaveSearch(val name: String, val updateExisting: Boolean = false) : SearchEvent

  data class RenameSavedSearch(val id: String, val name: String) : SearchEvent

  data class DeleteSavedSearch(val id: String) : SearchEvent

  data object DismissMissingSavedSourceWarning : SearchEvent

  data class FinishPostExits(val postIds: Set<String>) : SearchEvent

  data class StartReaderPostExits(
    val visiblePostIds: Set<String>,
    val allPendingPostIds: Set<String>,
  ) : SearchEvent
}
