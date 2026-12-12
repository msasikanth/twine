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

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import dev.sasikanth.rss.reader.core.model.local.SavedSearch
import dev.sasikanth.rss.reader.core.model.local.SearchContentType
import dev.sasikanth.rss.reader.core.model.local.SearchDateRange
import dev.sasikanth.rss.reader.core.model.local.SearchFilters
import dev.sasikanth.rss.reader.core.model.local.SearchReadStatus
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.data.utils.SEARCH_SNIPPET_HIGHLIGHT_END
import dev.sasikanth.rss.reader.data.utils.SEARCH_SNIPPET_HIGHLIGHT_START
import dev.sasikanth.rss.reader.home.ui.buildSearchSnippetAnnotatedString
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen
import dev.sasikanth.rss.reader.search.ui.formatCustomDateRangeLabel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.collections.immutable.persistentListOf
import kotlinx.serialization.json.Json

class SearchStateTest {

  private val json = Json { ignoreUnknownKeys = true }

  @Test
  fun fromScreenSearchRoundTripsRichFiltersAndDecodesLegacyPayloads() {
    val richFilters =
      SearchFilters(
        readStatus = SearchReadStatus.Read,
        onlyBookmarked = true,
        contentType = SearchContentType.Videos,
        dateRange = SearchDateRange.Custom(startDateIso = "2026-12-01", endDateIso = "2026-12-10"),
        author = "Cameron Faulkner",
      )
    val filtered =
      FromScreen.Search(
        searchQuery = "kotlin compose",
        sortOrder = SearchSortOrder.Relevance,
        sourceIds = listOf("feed-1", "feed-2"),
        onlyBookmarked = true,
        onlyUnread = false,
        filters = richFilters,
      )
    val encoded = json.encodeToString(FromScreen.Search.serializer(), filtered)
    val decoded = json.decodeFromString(FromScreen.Search.serializer(), encoded)
    assertEquals(filtered, decoded)
    assertEquals(richFilters, decoded.effectiveFilters)

    val phase1Payload =
      """{"searchQuery":"kotlin","sortOrder":"Newest","onlyBookmarked":true,"onlyUnread":true}"""
    val decodedPhase1 = json.decodeFromString(FromScreen.Search.serializer(), phase1Payload)
    assertEquals(
      SearchFilters(readStatus = SearchReadStatus.Unread, onlyBookmarked = true),
      decodedPhase1.effectiveFilters,
    )
  }

  @Test
  fun searchStateTracksActiveFilterCountAndResetsCleanly() {
    val defaultState = SearchState.DEFAULT
    assertEquals(SearchSortOrder.Relevance, defaultState.searchSortOrder)
    assertFalse(defaultState.hasActiveSearch)
    assertFalse(defaultState.hasActiveFilters)
    assertEquals(0, defaultState.activeFilterCount)

    val filters =
      SearchFilters(
        readStatus = SearchReadStatus.Read,
        onlyBookmarked = true,
        contentType = SearchContentType.Podcasts,
        dateRange = SearchDateRange.Last7Days,
        author = "Ada Lovelace",
      )
    val filterOnly =
      defaultState.copy(
        filters = filters,
        activeSearch =
          ActiveSearch(
            query = "",
            sortOrder = SearchSortOrder.Newest,
            sourceIds = emptyList(),
            filters = filters,
          ),
      )
    assertTrue(filterOnly.hasActiveSearch)
    assertTrue(filterOnly.hasActiveFilters)
    assertEquals(5, filterOnly.activeFilterCount)

    val reset = filterOnly.reset()
    assertEquals(SearchSortOrder.Relevance, reset.searchSortOrder)
    assertFalse(reset.hasActiveSearch)
    assertFalse(reset.hasActiveFilters)
    assertEquals(0, reset.activeFilterCount)
    assertNull(reset.activeSearch)
  }

  @Test
  fun formatCustomDateRangeLabelHandlesSingleDaySameYearAndCrossYear() {
    assertEquals(
      "Dec 5, 2026",
      formatCustomDateRangeLabel(SearchDateRange.Custom("2026-12-05", "2026-12-05")),
    )
    assertEquals(
      "Dec 1 – Dec 10",
      formatCustomDateRangeLabel(SearchDateRange.Custom("2026-12-01", "2026-12-10")),
    )
    assertEquals(
      "Dec 28, 2025 – Jan 4, 2026",
      formatCustomDateRangeLabel(SearchDateRange.Custom("2025-12-28", "2026-01-04")),
    )
  }

  @Test
  fun buildSearchSnippetAnnotatedStringStripsDelimitersAndStylesMatches() {
    val raw =
      "…aged ${SEARCH_SNIPPET_HIGHLIGHT_START}camembert${SEARCH_SNIPPET_HIGHLIGHT_END} cheese…"
    val annotated = buildSearchSnippetAnnotatedString(raw, highlightColor = Color.Red)

    assertEquals("…aged camembert cheese…", annotated.text)
    assertEquals(1, annotated.spanStyles.size)
    val span = annotated.spanStyles.single()
    assertEquals(6, span.start)
    assertEquals(15, span.end)
    assertEquals(FontWeight.SemiBold, span.item.fontWeight)
    assertEquals(Color.Red, span.item.color)
  }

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
