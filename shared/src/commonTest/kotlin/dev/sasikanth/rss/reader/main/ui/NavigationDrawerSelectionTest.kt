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

package dev.sasikanth.rss.reader.main.ui

import dev.sasikanth.rss.reader.core.model.local.Feed
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class NavigationDrawerSelectionTest {

  private val firstFeed = feed(id = "feed-1", name = "Ars Technica")
  private val secondFeed = feed(id = "feed-2", name = "9to5Mac")

  @Test
  fun activeDrawerSourceIsVisibleOnlyOnHome() {
    assertEquals(
      firstFeed,
      activeDrawerSource(selectedDestination = MainDestination.Home, activeSource = firstFeed),
    )
    assertNull(
      activeDrawerSource(selectedDestination = MainDestination.Bookmarks, activeSource = firstFeed)
    )
    assertNull(
      activeDrawerSource(selectedDestination = MainDestination.Settings, activeSource = firstFeed)
    )
    assertNull(
      activeDrawerSource(selectedDestination = MainDestination.Search, activeSource = firstFeed)
    )
  }

  @Test
  fun clickingHomeAlwaysClearsActiveSourceAndNavigatesIfNeeded() {
    assertEquals(
      listOf(DrawerSelectionAction.ClearActiveSource),
      resolveDrawerDestinationClick(
        destination = MainDestination.Home,
        selectedDestination = MainDestination.Home,
      ),
    )

    assertEquals(
      listOf(
        DrawerSelectionAction.ClearActiveSource,
        DrawerSelectionAction.Navigate(MainDestination.Home),
      ),
      resolveDrawerDestinationClick(
        destination = MainDestination.Home,
        selectedDestination = MainDestination.Settings,
      ),
    )
  }

  @Test
  fun clickingNonHomeDestinationNavigatesOnlyWhenDifferent() {
    assertEquals(
      listOf(DrawerSelectionAction.Navigate(MainDestination.Bookmarks)),
      resolveDrawerDestinationClick(
        destination = MainDestination.Bookmarks,
        selectedDestination = MainDestination.Home,
      ),
    )

    assertEquals(
      emptyList(),
      resolveDrawerDestinationClick(
        destination = MainDestination.Bookmarks,
        selectedDestination = MainDestination.Bookmarks,
      ),
    )
  }

  @Test
  fun clickingSourceOnHomeTogglesActiveSourceOrSwitchesWithoutNavigating() {
    assertEquals(
      listOf(DrawerSelectionAction.ClearActiveSource),
      resolveDrawerSourceClick(
        source = firstFeed,
        selectedDestination = MainDestination.Home,
        activeSource = firstFeed,
      ),
    )

    assertEquals(
      listOf(DrawerSelectionAction.SelectSource(secondFeed)),
      resolveDrawerSourceClick(
        source = secondFeed,
        selectedDestination = MainDestination.Home,
        activeSource = firstFeed,
      ),
    )

    assertEquals(
      listOf(DrawerSelectionAction.SelectSource(firstFeed)),
      resolveDrawerSourceClick(
        source = firstFeed,
        selectedDestination = MainDestination.Home,
        activeSource = null,
      ),
    )
  }

  @Test
  fun clickingSourceAwayFromHomeSelectsSourceAndNavigatesToHome() {
    assertEquals(
      listOf(
        DrawerSelectionAction.SelectSource(firstFeed),
        DrawerSelectionAction.Navigate(MainDestination.Home),
      ),
      resolveDrawerSourceClick(
        source = firstFeed,
        selectedDestination = MainDestination.Bookmarks,
        activeSource = null,
      ),
    )

    assertEquals(
      listOf(
        DrawerSelectionAction.SelectSource(firstFeed),
        DrawerSelectionAction.Navigate(MainDestination.Home),
      ),
      resolveDrawerSourceClick(
        source = firstFeed,
        selectedDestination = MainDestination.Bookmarks,
        activeSource = firstFeed,
      ),
    )

    assertEquals(
      listOf(
        DrawerSelectionAction.SelectSource(secondFeed),
        DrawerSelectionAction.Navigate(MainDestination.Home),
      ),
      resolveDrawerSourceClick(
        source = secondFeed,
        selectedDestination = MainDestination.Settings,
        activeSource = firstFeed,
      ),
    )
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
}
