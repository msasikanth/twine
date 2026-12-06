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
import dev.sasikanth.rss.reader.group.GroupState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class SingleSourceToDeleteTest {

  @Test
  fun feedsStateReturnsSourceToDeleteWhenSetEvenWithSelectedSources() {
    val menuFeed = feed(id = "feed-1", name = "9to5Mac")
    val selectedFeed = feed(id = "feed-2", name = "Engadget")
    val selectedGroup = group(id = "group-1", name = "Tech")

    val state =
      FeedsState.DEFAULT.copy(
        sourceToDelete = menuFeed,
        selectedSources = setOf(selectedFeed, selectedGroup),
      )

    assertEquals(menuFeed, state.singleSourceToDelete)
  }

  @Test
  fun feedsStateReturnsGroupToDeleteWhenSet() {
    val menuGroup = group(id = "group-1", name = "News")

    val state = FeedsState.DEFAULT.copy(sourceToDelete = menuGroup)

    assertEquals(menuGroup, state.singleSourceToDelete)
  }

  @Test
  fun feedsStateReturnsSingleSelectedFeedWhenSourceToDeleteIsNull() {
    val selectedFeed = feed(id = "feed-1", name = "Android Authority")

    val state = FeedsState.DEFAULT.copy(selectedSources = setOf(selectedFeed))

    assertEquals(selectedFeed, state.singleSourceToDelete)
  }

  @Test
  fun feedsStateReturnsSingleSelectedGroupWhenSourceToDeleteIsNull() {
    val selectedGroup = group(id = "group-1", name = "Design")

    val state = FeedsState.DEFAULT.copy(selectedSources = setOf(selectedGroup))

    assertEquals(selectedGroup, state.singleSourceToDelete)
  }

  @Test
  fun feedsStateReturnsNullWhenMultipleSourcesSelectedAndSourceToDeleteIsNull() {
    val firstFeed = feed(id = "feed-1", name = "9to5Mac")
    val secondFeed = feed(id = "feed-2", name = "ZDNET")

    val state = FeedsState.DEFAULT.copy(selectedSources = setOf(firstFeed, secondFeed))

    assertNull(state.singleSourceToDelete)
  }

  @Test
  fun feedsStateReturnsNullWhenEmpty() {
    assertNull(FeedsState.DEFAULT.singleSourceToDelete)
  }

  @Test
  fun groupStateReturnsFeedActionWhenSetEvenWithSelectedSources() {
    val menuFeed = feed(id = "feed-1", name = "WIRED")
    val selectedFirst = feed(id = "feed-2", name = "TechCrunch")
    val selectedSecond = feed(id = "feed-3", name = "The Verge")

    val state =
      GroupState.DEFAULT.copy(
        feedAction = menuFeed,
        selectedSources = setOf(selectedFirst, selectedSecond),
      )

    assertEquals(menuFeed, state.singleSourceToDelete)
  }

  @Test
  fun groupStateReturnsSingleSelectedFeedWhenFeedActionIsNull() {
    val selectedFeed = feed(id = "feed-1", name = "WIRED")

    val state = GroupState.DEFAULT.copy(selectedSources = setOf(selectedFeed))

    assertEquals(selectedFeed, state.singleSourceToDelete)
  }

  @Test
  fun groupStateReturnsNullWhenMultipleFeedsSelectedAndFeedActionIsNull() {
    val firstFeed = feed(id = "feed-1", name = "WIRED")
    val secondFeed = feed(id = "feed-2", name = "TechCrunch")

    val state = GroupState.DEFAULT.copy(selectedSources = setOf(firstFeed, secondFeed))

    assertNull(state.singleSourceToDelete)
  }

  @Test
  fun groupStateReturnsNullWhenEmpty() {
    assertNull(GroupState.DEFAULT.singleSourceToDelete)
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
