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

package dev.sasikanth.rss.reader.commandpalette

import dev.sasikanth.rss.reader.commands.AppCommand
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.SavedSearch
import dev.sasikanth.rss.reader.resources.icons.Home
import dev.sasikanth.rss.reader.resources.icons.Refresh
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

class CommandPaletteMatcherTest {

  private fun feed(
    id: String,
    name: String,
    homepageLink: String = "https://example.com/$id",
    link: String = "https://example.com/$id/rss",
    pinned: Boolean = false,
  ): Feed =
    Feed(
      id = id,
      name = name,
      icon = "",
      description = "",
      link = link,
      homepageLink = homepageLink,
      createdAt = Instant.fromEpochMilliseconds(0),
      pinnedAt = if (pinned) Instant.fromEpochMilliseconds(1) else null,
    )

  private fun group(id: String, name: String): FeedGroup =
    FeedGroup(
      id = id,
      name = name,
      feedIds = emptyList(),
      feedHomepageLinks = emptyList(),
      feedIconLinks = emptyList(),
      feedShowFavIconSettings = emptyList(),
      createdAt = Instant.fromEpochMilliseconds(0),
      updatedAt = Instant.fromEpochMilliseconds(0),
      pinnedAt = null,
    )

  @Test
  fun blankQueryCapsDynamicSectionsAndRanksPinnedFeedsFirst() {
    val entries = buildList {
      repeat(2) { idx ->
        add(
          CommandPaletteEntry.Destination(
            command = if (idx == 0) AppCommand.GoHome else AppCommand.GoSearch,
            icon = TwineIcons.Home,
            title = "Dest $idx",
          )
        )
      }
      repeat(2) { idx ->
        add(
          CommandPaletteEntry.Action(
            command = if (idx == 0) AppCommand.RefreshFeeds else AppCommand.AddFeed,
            icon = TwineIcons.Refresh,
            title = "Action $idx",
          )
        )
      }
      repeat(7) { idx ->
        add(
          CommandPaletteEntry.SavedSearchEntry(
            SavedSearch(id = "s$idx", name = "Saved $idx", query = "q$idx")
          )
        )
      }
      repeat(7) { idx ->
        add(CommandPaletteEntry.FeedGroupEntry(group(id = "g$idx", name = "Group $idx")))
      }
      add(CommandPaletteEntry.FeedEntry(feed(id = "u1", name = "Zebra")))
      add(CommandPaletteEntry.FeedEntry(feed(id = "u2", name = "Alpha")))
      add(CommandPaletteEntry.FeedEntry(feed(id = "p1", name = "Middle Pinned", pinned = true)))
      add(CommandPaletteEntry.FeedEntry(feed(id = "p2", name = "Beta Pinned", pinned = true)))
      repeat(8) { idx ->
        add(CommandPaletteEntry.FeedEntry(feed(id = "x$idx", name = "Feed $idx")))
      }
    }

    val result = filterCommandPaletteEntries(query = "   ", entries = entries)

    assertEquals(
      listOf(
        CommandPaletteSection.Destinations,
        CommandPaletteSection.Actions,
        CommandPaletteSection.SavedSearches,
        CommandPaletteSection.Groups,
        CommandPaletteSection.Feeds,
      ),
      result.map { it.section },
    )
    assertEquals(2, result[0].entries.size)
    assertEquals(2, result[1].entries.size)
    assertEquals(5, result[2].entries.size)
    assertEquals(5, result[3].entries.size)
    assertEquals(8, result[4].entries.size)
    assertEquals("Beta Pinned", result[4].entries[0].title)
    assertEquals("Middle Pinned", result[4].entries[1].title)
    assertEquals("Alpha", result[4].entries[2].title)
  }

  @Test
  fun nonBlankQueryRanksExactBeforePrefixWordBoundarySubstringSubsequenceAndKeyword() {
    val entries =
      listOf(
        CommandPaletteEntry.FeedEntry(
          feed(id = "keyword", name = "Daily Digest", homepageLink = "https://devnews.org")
        ),
        CommandPaletteEntry.FeedEntry(feed(id = "subseq", name = "Deeper View")),
        CommandPaletteEntry.FeedEntry(feed(id = "substr", name = "Indevs Weekly")),
        CommandPaletteEntry.FeedEntry(feed(id = "word", name = "Kotlin Dev")),
        CommandPaletteEntry.FeedEntry(feed(id = "prefix", name = "Developer Blog")),
        CommandPaletteEntry.FeedEntry(feed(id = "exact", name = "Dev")),
      )

    val result = filterCommandPaletteEntries(query = "DEV", entries = entries)
    assertEquals(1, result.size)
    assertEquals(
      listOf("Dev", "Developer Blog", "Kotlin Dev", "Indevs Weekly", "Deeper View", "Daily Digest"),
      result.single().entries.map { it.title },
    )
  }

  @Test
  fun initialsMatchWorksForMultiWordDestinationsAndOmitsEmptySections() {
    val entries =
      listOf(
        CommandPaletteEntry.Destination(
          command = AppCommand.OpenFeedHealth,
          icon = TwineIcons.Home,
          title = "Feed health",
        ),
        CommandPaletteEntry.Destination(
          command = AppCommand.GoBookmarks,
          icon = TwineIcons.Home,
          title = "Bookmarks",
        ),
        CommandPaletteEntry.Action(
          command = AppCommand.AddFeed,
          icon = TwineIcons.Refresh,
          title = "Add feed",
        ),
      )

    val result = filterCommandPaletteEntries(query = "fh", entries = entries)
    assertEquals(1, result.size)
    assertEquals(CommandPaletteSection.Destinations, result.single().section)
    assertEquals(listOf("Feed health"), result.single().entries.map { it.title })

    assertTrue(filterCommandPaletteEntries(query = "zzzzzz", entries = entries).isEmpty())
  }
}
