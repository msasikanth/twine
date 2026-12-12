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
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.data.utils.SEARCH_SNIPPET_HIGHLIGHT_END
import dev.sasikanth.rss.reader.data.utils.SEARCH_SNIPPET_HIGHLIGHT_START
import dev.sasikanth.rss.reader.home.ui.buildSearchSnippetAnnotatedString
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json

class SearchStateTest {

  private val json = Json { ignoreUnknownKeys = true }

  @Test
  fun fromScreenSearchRoundTripsFiltersAndDecodesLegacyPayloads() {
    val filtered =
      FromScreen.Search(
        searchQuery = "kotlin compose",
        sortOrder = SearchSortOrder.Relevance,
        sourceIds = listOf("feed-1", "feed-2"),
        onlyBookmarked = true,
        onlyUnread = true,
      )
    val encoded = json.encodeToString(FromScreen.Search.serializer(), filtered)
    assertEquals(filtered, json.decodeFromString(FromScreen.Search.serializer(), encoded))

    val legacyPayload = """{"searchQuery":"kotlin","sortOrder":"Newest"}"""
    val decodedLegacy = json.decodeFromString(FromScreen.Search.serializer(), legacyPayload)
    assertEquals(
      FromScreen.Search(
        searchQuery = "kotlin",
        sortOrder = SearchSortOrder.Newest,
        sourceIds = emptyList(),
        onlyBookmarked = false,
        onlyUnread = false,
      ),
      decodedLegacy,
    )
  }

  @Test
  fun searchStateTracksActiveSearchAndFiltersAndResetsCleanly() {
    val defaultState = SearchState.DEFAULT
    assertEquals(SearchSortOrder.Relevance, defaultState.searchSortOrder)
    assertFalse(defaultState.hasActiveSearch)
    assertFalse(defaultState.hasActiveFilters)

    val filterOnly =
      defaultState.copy(
        onlyBookmarked = true,
        activeSearch =
          ActiveSearch(
            query = "",
            sortOrder = SearchSortOrder.Newest,
            sourceIds = emptyList(),
            onlyBookmarked = true,
            onlyUnread = false,
          ),
      )
    assertTrue(filterOnly.hasActiveSearch)
    assertTrue(filterOnly.hasActiveFilters)

    val reset = filterOnly.reset()
    assertEquals(SearchSortOrder.Relevance, reset.searchSortOrder)
    assertFalse(reset.hasActiveSearch)
    assertFalse(reset.hasActiveFilters)
    assertNull(reset.activeSearch)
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
}
