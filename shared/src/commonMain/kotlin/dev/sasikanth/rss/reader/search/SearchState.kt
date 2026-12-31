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

import androidx.compose.runtime.Immutable
import androidx.paging.PagingData
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.SavedSearch
import dev.sasikanth.rss.reader.core.model.local.SearchAuthor
import dev.sasikanth.rss.reader.core.model.local.SearchFilters
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.core.model.local.Source
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

@Immutable
data class ActiveSearch(
  val query: String,
  val sortOrder: SearchSortOrder,
  val sourceIds: List<String>,
  val filters: SearchFilters = SearchFilters.DEFAULT,
  val hasSourceFilter: Boolean = sourceIds.isNotEmpty(),
)

@Immutable
data class SearchState(
  val searchResults: Flow<PagingData<ResolvedPost>>,
  val searchInProgress: Boolean,
  val searchSortOrder: SearchSortOrder,
  val selectedSource: Source?,
  val filters: SearchFilters = SearchFilters.DEFAULT,
  val availableAuthors: ImmutableList<SearchAuthor> = persistentListOf(),
  val authorSearchQuery: String = "",
  val activeSearch: ActiveSearch? = null,
  val savedSearches: ImmutableList<SavedSearch> = persistentListOf(),
  val savedSearchSourceNames: ImmutableMap<String, String> = persistentMapOf(),
  val hasLoadedSavedSearches: Boolean = false,
  val activeSavedSearchId: String? = null,
  val missingSavedSourceWarning: Boolean = false,
  val missingSavedSourceFallbackToAll: Boolean = false,
  val exitingPostIds: ImmutableSet<String> = persistentSetOf(),
) {

  val hasActiveSearch: Boolean
    get() = activeSearch != null

  val activeSavedSearch: SavedSearch?
    get() = activeSavedSearchId?.let { id -> savedSearches.firstOrNull { it.id == id } }

  val isActiveSavedSearchModified: Boolean
    get() {
      val saved = activeSavedSearch ?: return false
      val current = activeSearch ?: return false
      val effectiveSavedSortOrder =
        if (saved.query.isEmpty() && saved.sortOrder == SearchSortOrder.Relevance) {
          SearchSortOrder.Newest
        } else {
          saved.sortOrder
        }
      return current.query != saved.query ||
        current.sortOrder != effectiveSavedSortOrder ||
        selectedSource?.id != saved.sourceId ||
        current.filters != saved.filters
    }

  val hasActiveFilters: Boolean
    get() = selectedSource != null || filters.hasActiveFilters

  val activeFilterCount: Int
    get() = (if (selectedSource != null) 1 else 0) + filters.activeFilterCount

  companion object {
    val DEFAULT =
      SearchState(
        searchResults = emptyFlow(),
        searchInProgress = false,
        searchSortOrder = SearchSortOrder.Relevance,
        selectedSource = null,
        filters = SearchFilters.DEFAULT,
        availableAuthors = persistentListOf(),
        authorSearchQuery = "",
        activeSearch = null,
      )
  }

  fun reset() =
    copy(
      searchResults = emptyFlow(),
      searchInProgress = false,
      searchSortOrder = SearchSortOrder.Relevance,
      selectedSource = null,
      filters = SearchFilters.DEFAULT,
      authorSearchQuery = "",
      activeSearch = null,
      activeSavedSearchId = null,
      missingSavedSourceWarning = false,
      missingSavedSourceFallbackToAll = false,
    )
}
