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

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import dev.sasikanth.rss.reader.commands.AppCommand
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.SavedSearch

internal enum class CommandPaletteSection {
  Destinations,
  Actions,
  SavedSearches,
  Groups,
  Feeds,
}

@Immutable
internal sealed interface CommandPaletteEntry {
  val id: String
  val section: CommandPaletteSection
  val title: String
  val subtitle: String?
  val keywords: List<String>
  val shortcutLabel: String?

  data class Destination(
    val command: AppCommand,
    val icon: ImageVector,
    override val title: String,
    override val keywords: List<String> = emptyList(),
    override val shortcutLabel: String? = null,
  ) : CommandPaletteEntry {
    override val id: String = "destination:${command::class.simpleName}"
    override val section: CommandPaletteSection = CommandPaletteSection.Destinations
    override val subtitle: String? = null
  }

  data class Action(
    val command: AppCommand,
    val icon: ImageVector,
    override val title: String,
    override val subtitle: String? = null,
    override val keywords: List<String> = emptyList(),
    override val shortcutLabel: String? = null,
  ) : CommandPaletteEntry {
    override val id: String = "action:${command::class.simpleName}"
    override val section: CommandPaletteSection = CommandPaletteSection.Actions
  }

  data class SavedSearchEntry(
    val savedSearch: SavedSearch,
    override val title: String = savedSearch.name,
    override val subtitle: String? =
      savedSearch.query.trim().takeIf {
        it.isNotEmpty() && !it.equals(savedSearch.name.trim(), ignoreCase = true)
      },
  ) : CommandPaletteEntry {
    override val id: String = "saved_search:${savedSearch.id}"
    override val section: CommandPaletteSection = CommandPaletteSection.SavedSearches
    override val keywords: List<String> =
      listOfNotNull(savedSearch.query.takeIf { it.isNotBlank() })
    override val shortcutLabel: String? = null
  }

  data class FeedGroupEntry(val group: FeedGroup, override val title: String = group.name) :
    CommandPaletteEntry {
    override val id: String = "group:${group.id}"
    override val section: CommandPaletteSection = CommandPaletteSection.Groups
    override val subtitle: String? = null
    override val keywords: List<String> = emptyList()
    override val shortcutLabel: String? = null
  }

  data class FeedEntry(
    val feed: Feed,
    override val title: String = feed.name,
    override val keywords: List<String> =
      listOfNotNull(
        feed.homepageLink.takeIf { it.isNotBlank() },
        feed.link.takeIf { it.isNotBlank() },
      ),
  ) : CommandPaletteEntry {
    override val id: String = "feed:${feed.id}"
    override val section: CommandPaletteSection = CommandPaletteSection.Feeds
    override val subtitle: String? = null
    override val shortcutLabel: String? = null
  }
}

@Immutable
internal data class CommandPaletteSectionGroup(
  val section: CommandPaletteSection,
  val entries: List<CommandPaletteEntry>,
)
