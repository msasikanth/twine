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

import androidx.compose.ui.graphics.vector.ImageVector
import dev.sasikanth.rss.reader.core.model.local.DrawerNavigationItem
import dev.sasikanth.rss.reader.core.model.local.NavigationDrawerConfig
import dev.sasikanth.rss.reader.resources.icons.Bookmark
import dev.sasikanth.rss.reader.resources.icons.BookmarkFilled
import dev.sasikanth.rss.reader.resources.icons.DataUsageRoundedFilled
import dev.sasikanth.rss.reader.resources.icons.Download
import dev.sasikanth.rss.reader.resources.icons.Home
import dev.sasikanth.rss.reader.resources.icons.HomeFilled
import dev.sasikanth.rss.reader.resources.icons.Newsstand
import dev.sasikanth.rss.reader.resources.icons.Notes
import dev.sasikanth.rss.reader.resources.icons.Search
import dev.sasikanth.rss.reader.resources.icons.Settings
import dev.sasikanth.rss.reader.resources.icons.SettingsFilled
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import org.jetbrains.compose.resources.StringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.bookmarks
import twine.shared.generated.resources.discoveryTitle
import twine.shared.generated.resources.downloads
import twine.shared.generated.resources.highlightsTitle
import twine.shared.generated.resources.insights
import twine.shared.generated.resources.postsSearchHint
import twine.shared.generated.resources.screenHome
import twine.shared.generated.resources.settings

internal enum class MainDestination(
  val icon: ImageVector,
  val selectedIcon: ImageVector,
  val label: StringResource,
) {
  Home(icon = TwineIcons.Home, selectedIcon = TwineIcons.HomeFilled, label = Res.string.screenHome),
  Search(
    icon = TwineIcons.Search,
    selectedIcon = TwineIcons.Search,
    label = Res.string.postsSearchHint,
  ),
  Discovery(
    icon = TwineIcons.Newsstand,
    selectedIcon = TwineIcons.Newsstand,
    label = Res.string.discoveryTitle,
  ),
  Bookmarks(
    icon = TwineIcons.Bookmark,
    selectedIcon = TwineIcons.BookmarkFilled,
    label = Res.string.bookmarks,
  ),
  Highlights(
    icon = TwineIcons.Notes,
    selectedIcon = TwineIcons.Notes,
    label = Res.string.highlightsTitle,
  ),
  Downloads(
    icon = TwineIcons.Download,
    selectedIcon = TwineIcons.Download,
    label = Res.string.downloads,
  ),
  Insights(
    icon = TwineIcons.DataUsageRoundedFilled,
    selectedIcon = TwineIcons.DataUsageRoundedFilled,
    label = Res.string.insights,
  ),
  Settings(
    icon = TwineIcons.Settings,
    selectedIcon = TwineIcons.SettingsFilled,
    label = Res.string.settings,
  ),
}

internal fun DrawerNavigationItem.toMainDestination(): MainDestination =
  when (this) {
    DrawerNavigationItem.Search -> MainDestination.Search
    DrawerNavigationItem.Discovery -> MainDestination.Discovery
    DrawerNavigationItem.Bookmarks -> MainDestination.Bookmarks
    DrawerNavigationItem.Highlights -> MainDestination.Highlights
    DrawerNavigationItem.Downloads -> MainDestination.Downloads
    DrawerNavigationItem.Insights -> MainDestination.Insights
  }

internal data class ResolvedDrawerDestinations(
  val primary: List<MainDestination>,
  val visibleCustomizable: List<DrawerNavigationItem>,
  val hiddenCustomizable: List<DrawerNavigationItem>,
) {
  val hiddenDestinations: List<MainDestination>
    get() = hiddenCustomizable.map { it.toMainDestination() }

  fun isHiddenSelected(selectedDestination: MainDestination): Boolean =
    hiddenCustomizable.any { it.toMainDestination() == selectedDestination }
}

internal fun resolveDrawerDestinations(config: NavigationDrawerConfig): ResolvedDrawerDestinations {
  val normalized = config.normalized()
  val visibleCustomizable = normalized.order.filter { normalized.isVisible(it) }
  val hiddenCustomizable = normalized.order.filter { !normalized.isVisible(it) }
  val primary = buildList {
    add(MainDestination.Home)
    visibleCustomizable.forEach { add(it.toMainDestination()) }
    add(MainDestination.Settings)
  }
  return ResolvedDrawerDestinations(
    primary = primary,
    visibleCustomizable = visibleCustomizable,
    hiddenCustomizable = hiddenCustomizable,
  )
}

internal sealed interface DrawerReorderableSlot {
  val lazyKey: String
  val contentType: String

  data class Destination(val item: DrawerNavigationItem) : DrawerReorderableSlot {
    override val lazyKey: String = "DrawerNav:${item.name}"
    override val contentType: String = "CustomizableDestination"
  }

  data object SettingsAndMoreBoundary : DrawerReorderableSlot {
    override val lazyKey: String = "DrawerNavBoundary"
    override val contentType: String = "SettingsAndMoreBoundary"
  }
}

internal fun buildDrawerReorderableSlots(
  config: NavigationDrawerConfig,
  includeHidden: Boolean,
): List<DrawerReorderableSlot> {
  val resolved = resolveDrawerDestinations(config)
  return buildList {
    resolved.visibleCustomizable.forEach { add(DrawerReorderableSlot.Destination(it)) }
    add(DrawerReorderableSlot.SettingsAndMoreBoundary)
    if (includeHidden) {
      resolved.hiddenCustomizable.forEach { add(DrawerReorderableSlot.Destination(it)) }
    }
  }
}

internal fun moveDrawerReorderableSlot(
  slots: List<DrawerReorderableSlot>,
  fromKey: Any,
  toKey: Any,
): List<DrawerReorderableSlot> {
  val fromIndex = slots.indexOfFirst { it.lazyKey == fromKey }
  val toIndex = slots.indexOfFirst { it.lazyKey == toKey }
  if (fromIndex == -1 || toIndex == -1 || fromIndex == toIndex) return slots
  if (slots[fromIndex] !is DrawerReorderableSlot.Destination) return slots
  return slots.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
}

internal fun resolveConfigFromDrawerSlots(
  slots: List<DrawerReorderableSlot>,
  existingConfig: NavigationDrawerConfig,
): NavigationDrawerConfig {
  val boundaryIndex = slots.indexOf(DrawerReorderableSlot.SettingsAndMoreBoundary)
  if (boundaryIndex == -1) return existingConfig.normalized()
  val visibleItems =
    slots.subList(0, boundaryIndex).filterIsInstance<DrawerReorderableSlot.Destination>().map {
      it.item
    }
  val hiddenItemsInSlots =
    slots
      .subList(boundaryIndex + 1, slots.size)
      .filterIsInstance<DrawerReorderableSlot.Destination>()
      .map { it.item }
  val present = (visibleItems + hiddenItemsInSlots).toSet()
  val remainingHidden =
    existingConfig.normalized().order.filter { it !in present && it in existingConfig.hiddenItems }
  val allHidden = hiddenItemsInSlots + remainingHidden
  return NavigationDrawerConfig(order = visibleItems + allHidden, hiddenItems = allHidden.toSet())
    .normalized()
}
