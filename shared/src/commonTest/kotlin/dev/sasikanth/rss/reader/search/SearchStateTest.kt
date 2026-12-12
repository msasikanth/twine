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

import dev.sasikanth.rss.reader.core.model.local.SavedSearch
import dev.sasikanth.rss.reader.core.model.local.SearchFilters
import dev.sasikanth.rss.reader.core.model.local.SearchReadStatus
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.collections.immutable.persistentListOf

class SearchStateTest {

  @Test
  fun activeSavedSearchIsNotModifiedWhenParametersMatch() {
    val saved =
      SavedSearch(
        id = "saved-1",
        name = "Unread",
        query = "",
        sortOrder = SearchSortOrder.Relevance,
        sourceId = null,
        filters = SearchFilters(readStatus = SearchReadStatus.Unread),
      )
    val state =
      SearchState.DEFAULT.copy(
        savedSearches = persistentListOf(saved),
        activeSavedSearchId = saved.id,
        filters = saved.filters,
        activeSearch =
          ActiveSearch(
            query = "",
            sortOrder = SearchSortOrder.Newest,
            sourceIds = emptyList(),
            filters = saved.filters,
            hasSourceFilter = false,
          ),
      )

    assertEquals(saved, state.activeSavedSearch)
    assertFalse(state.isActiveSavedSearchModified)
  }

  @Test
  fun activeSavedSearchIsMarkedModifiedWhenFiltersChange() {
    val saved =
      SavedSearch(
        id = "saved-1",
        name = "Kotlin",
        query = "kotlin",
        sortOrder = SearchSortOrder.Newest,
        sourceId = null,
        filters = SearchFilters.DEFAULT,
      )
    val modifiedFilters = SearchFilters(onlyBookmarked = true)
    val state =
      SearchState.DEFAULT.copy(
        savedSearches = persistentListOf(saved),
        activeSavedSearchId = saved.id,
        filters = modifiedFilters,
        activeSearch =
          ActiveSearch(
            query = "kotlin",
            sortOrder = SearchSortOrder.Newest,
            sourceIds = emptyList(),
            filters = modifiedFilters,
            hasSourceFilter = false,
          ),
      )

    assertTrue(state.isActiveSavedSearchModified)
  }

  @Test
  fun resetClearsActiveSavedSearchAndWarning() {
    val state =
      SearchState.DEFAULT.copy(activeSavedSearchId = "saved-1", missingSavedSourceWarning = true)

    val reset = state.reset()

    assertNull(reset.activeSavedSearchId)
    assertFalse(reset.missingSavedSourceWarning)
  }
}
