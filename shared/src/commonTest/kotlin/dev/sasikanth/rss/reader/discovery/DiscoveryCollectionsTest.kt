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
import dev.sasikanth.rss.reader.core.model.DiscoveryCollection
import dev.sasikanth.rss.reader.core.model.DiscoveryFeed
import dev.sasikanth.rss.reader.core.model.DiscoveryGroup
import dev.sasikanth.rss.reader.utils.Constants
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.serialization.json.Json

class DiscoveryCollectionsTest {

  private fun sampleFeed(name: String, link: String) =
    DiscoveryFeed(
      name = name,
      link = link,
      description = "$name description",
      homepageLink = "https://example.com",
      icon = "",
      useFeedIcon = false,
    )

  @Test
  fun resolveDiscoveryCollectionsNormalizesDeduplicatesAndFiltersShortPacks() {
    val verge = sampleFeed("The Verge", "https://www.theverge.com/rss/index.xml")
    val ars = sampleFeed("Ars Technica", "https://arstechnica.com/feed/")
    val kotlin = sampleFeed("Kotlin Blog", "https://blog.jetbrains.com/kotlin/feed/")

    val groups =
      listOf(
        DiscoveryGroup(name = "Technology", feeds = listOf(verge, ars)),
        DiscoveryGroup(name = "Development", feeds = listOf(kotlin)),
      )

    val collections =
      listOf(
        DiscoveryCollection(
          id = "tech-pulse",
          name = "Tech Pulse",
          description = "Tech news",
          feedLinks =
            listOf(
              "https://WWW.theverge.com/rss/index.xml/",
              "https://www.theverge.com/rss/index.xml",
              "https://arstechnica.com/feed",
              "https://missing.example.com/rss",
            ),
        ),
        DiscoveryCollection(
          id = "too-small",
          name = "Too Small",
          description = "Only one feed resolves",
          feedLinks = listOf("https://blog.jetbrains.com/kotlin/feed/", "https://missing.example/2"),
        ),
      )

    val resolved = resolveDiscoveryCollections(collections = collections, groups = groups)
    assertEquals(1, resolved.size)
    assertEquals("tech-pulse", resolved[0].id)
    assertEquals(listOf(verge, ars), resolved[0].feeds)
  }

  @Test
  fun discoveryStateTracksCollectionsVisibilityRemainingFreeSlotsAndAliases() {
    val feedA = sampleFeed("Feed A", "https://a.example.com/rss/")
    val feedB = sampleFeed("Feed B", "http://old.b.example.com/feed")

    val collection =
      ResolvedDiscoveryCollection(
        id = "starter",
        name = "Starter",
        description = "Starter pack",
        feeds = persistentListOf(feedA, feedB),
      )

    val baseState =
      DiscoveryState.DEFAULT.copy(
        collections = persistentListOf(collection),
        addedFeedIdByLink =
          persistentMapOf(
            "https://a.example.com/rss" to "id-a",
            "https://b.example.com/feed.xml" to "id-b",
          ),
        resolvedLinkAliases =
          persistentMapOf("http://old.b.example.com/feed" to "https://b.example.com/feed.xml"),
        addedFeedCount = 17,
        isSubscribed = false,
      )

    assertTrue(baseState.showCollectionsShelf)
    assertFalse(baseState.copy(selectedCategory = "Technology").showCollectionsShelf)
    assertFalse(baseState.copy(searchQuery = TextFieldValue("verge")).showCollectionsShelf)
    assertFalse(baseState.copy(collections = persistentListOf()).showCollectionsShelf)

    assertEquals(2, baseState.addedCountForCollection(collection))
    assertTrue(baseState.isCollectionFullyAdded(collection))
    assertEquals(Constants.MAX_FREE_FEEDS - 17, baseState.remainingFreeFeeds)

    val overFreeCap = baseState.copy(addedFeedCount = Constants.MAX_FREE_FEEDS + 5)
    assertEquals(0, overFreeCap.remainingFreeFeeds)
    assertEquals(Int.MAX_VALUE, overFreeCap.copy(isSubscribed = true).remainingFreeFeeds)
  }

  @Test
  fun discoveryCollectionDeserializesIgnoringUnknownKeys() {
    val raw =
      """
      [
        {
          "id": "morning-briefing",
          "name": "Morning Briefing",
          "description": "Global headlines",
          "feedLinks": ["https://feeds.bbci.co.uk/news/rss.xml"],
          "extraField": "ignored"
        }
      ]
      """
        .trimIndent()

    val json = Json { ignoreUnknownKeys = true }
    val decoded = json.decodeFromString<List<DiscoveryCollection>>(raw)
    assertEquals(1, decoded.size)
    assertEquals("morning-briefing", decoded[0].id)
    assertEquals(listOf("https://feeds.bbci.co.uk/news/rss.xml"), decoded[0].feedLinks)
  }
}
