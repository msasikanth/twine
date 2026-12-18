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

import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class FeedsStateGroupedSelectionTest {

  @Test
  fun returnsFalseWhenSelectionIsEmpty() {
    assertFalse(FeedsState.DEFAULT.areAllSelectedSourcesGroupedFeeds)
  }

  @Test
  fun returnsTrueWhenAllSelectedSourcesAreGroupedFeeds() {
    val first = feed(id = "feed-1", name = "Ars Technica")
    val second = feed(id = "feed-2", name = "9to5Mac")

    val state =
      FeedsState.DEFAULT.copy(
        selectedSources = setOf(first, second),
        selectedFeedGroupContext = mapOf("feed-1" to setOf("group-1"), "feed-2" to setOf("group-2")),
      )

    assertTrue(state.areAllSelectedSourcesGroupedFeeds)
  }

  @Test
  fun returnsFalseWhenMixedWithUngroupedFeed() {
    val grouped = feed(id = "feed-1", name = "Ars Technica")
    val ungrouped = feed(id = "feed-2", name = "TechCrunch")

    val state =
      FeedsState.DEFAULT.copy(
        selectedSources = setOf(grouped, ungrouped),
        selectedFeedGroupContext = mapOf("feed-1" to setOf("group-1")),
      )

    assertFalse(state.areAllSelectedSourcesGroupedFeeds)
  }

  @Test
  fun returnsFalseWhenGroupIsSelected() {
    val grouped = feed(id = "feed-1", name = "Ars Technica")
    val selectedGroup = group(id = "group-1", name = "Tech")

    val state =
      FeedsState.DEFAULT.copy(
        selectedSources = setOf(grouped, selectedGroup),
        selectedFeedGroupContext = mapOf("feed-1" to setOf("group-1")),
      )

    assertFalse(state.areAllSelectedSourcesGroupedFeeds)
  }

  private fun feed(id: String, name: String) =
    Feed(
      id = id,
      name = name,
      icon = "",
      description = "",
      link = "https://example.com/$id/feed.xml",
      homepageLink = "https://example.com/$id",
      createdAt = Instant.DISTANT_PAST,
      pinnedAt = null,
    )

  private fun group(id: String, name: String) =
    FeedGroup(
      id = id,
      name = name,
      feedIds = emptyList(),
      feedHomepageLinks = emptyList(),
      feedIconLinks = emptyList(),
      feedShowFavIconSettings = emptyList(),
      createdAt = Instant.DISTANT_PAST,
      updatedAt = Instant.DISTANT_PAST,
      pinnedAt = null,
    )
}
