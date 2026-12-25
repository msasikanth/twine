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

import dev.sasikanth.rss.reader.core.model.local.DrawerNavigationItem
import dev.sasikanth.rss.reader.core.model.local.NavigationDrawerConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NavigationDrawerDestinationsTest {

  @Test
  fun defaultConfigIncludesAllDestinationsInDefaultOrder() {
    val resolved = resolveDrawerDestinations(config = NavigationDrawerConfig.Default)

    assertEquals(
      listOf(
        MainDestination.Home,
        MainDestination.Search,
        MainDestination.Discovery,
        MainDestination.Bookmarks,
        MainDestination.Highlights,
        MainDestination.Downloads,
        MainDestination.Insights,
        MainDestination.Settings,
      ),
      resolved.primary,
    )
    assertTrue(resolved.hiddenCustomizable.isEmpty())
  }

  @Test
  fun customOrderAndHiddenItemsKeepHomeFirstSettingsLastAndHiddenOrdered() {
    val config =
      NavigationDrawerConfig(
        order =
          listOf(
            DrawerNavigationItem.Bookmarks,
            DrawerNavigationItem.Highlights,
            DrawerNavigationItem.Insights,
            DrawerNavigationItem.Search,
            DrawerNavigationItem.Discovery,
            DrawerNavigationItem.Downloads,
          ),
        hiddenItems = setOf(DrawerNavigationItem.Discovery, DrawerNavigationItem.Downloads),
      )

    val resolved = resolveDrawerDestinations(config = config)

    assertEquals(
      listOf(
        MainDestination.Home,
        MainDestination.Bookmarks,
        MainDestination.Highlights,
        MainDestination.Insights,
        MainDestination.Search,
        MainDestination.Settings,
      ),
      resolved.primary,
    )
    assertEquals(
      listOf(DrawerNavigationItem.Discovery, DrawerNavigationItem.Downloads),
      resolved.hiddenCustomizable,
    )
  }

  @Test
  fun hidingAllConfigurableItemsLeavesHomeAndSettings() {
    val config = NavigationDrawerConfig(hiddenItems = DrawerNavigationItem.entries.toSet())

    val resolved = resolveDrawerDestinations(config = config)

    assertEquals(listOf(MainDestination.Home, MainDestination.Settings), resolved.primary)
    assertEquals(DrawerNavigationItem.entries.toList(), resolved.hiddenCustomizable)
  }

  @Test
  fun selectedHiddenDestinationRemainsInHiddenList() {
    val config =
      NavigationDrawerConfig(
        order =
          listOf(
            DrawerNavigationItem.Bookmarks,
            DrawerNavigationItem.Highlights,
            DrawerNavigationItem.Search,
            DrawerNavigationItem.Discovery,
            DrawerNavigationItem.Downloads,
            DrawerNavigationItem.Insights,
          ),
        hiddenItems = setOf(DrawerNavigationItem.Search),
      )

    val resolved = resolveDrawerDestinations(config = config)

    assertEquals(
      listOf(
        MainDestination.Home,
        MainDestination.Bookmarks,
        MainDestination.Highlights,
        MainDestination.Discovery,
        MainDestination.Downloads,
        MainDestination.Insights,
        MainDestination.Settings,
      ),
      resolved.primary,
    )
    assertEquals(listOf(DrawerNavigationItem.Search), resolved.hiddenCustomizable)
    assertTrue(resolved.isHiddenSelected(MainDestination.Search))
    assertFalse(resolved.isHiddenSelected(MainDestination.Bookmarks))
  }

  @Test
  fun reorderWithinVisiblePreservesHiddenItems() {
    val config =
      NavigationDrawerConfig(
        order =
          listOf(
            DrawerNavigationItem.Search,
            DrawerNavigationItem.Bookmarks,
            DrawerNavigationItem.Discovery,
            DrawerNavigationItem.Highlights,
            DrawerNavigationItem.Downloads,
            DrawerNavigationItem.Insights,
          ),
        hiddenItems = setOf(DrawerNavigationItem.Discovery, DrawerNavigationItem.Insights),
      )
    val slots = buildDrawerReorderableSlots(config = config, includeHidden = false)

    val moved =
      moveDrawerReorderableSlot(
        slots = slots,
        fromKey = DrawerReorderableSlot.Destination(DrawerNavigationItem.Bookmarks).lazyKey,
        toKey = DrawerReorderableSlot.Destination(DrawerNavigationItem.Search).lazyKey,
      )
    val updated = resolveConfigFromDrawerSlots(slots = moved, existingConfig = config)

    assertEquals(
      listOf(
        DrawerNavigationItem.Bookmarks,
        DrawerNavigationItem.Search,
        DrawerNavigationItem.Highlights,
        DrawerNavigationItem.Downloads,
        DrawerNavigationItem.Discovery,
        DrawerNavigationItem.Insights,
      ),
      updated.order,
    )
    assertEquals(
      setOf(DrawerNavigationItem.Discovery, DrawerNavigationItem.Insights),
      updated.hiddenItems,
    )
  }

  @Test
  fun dragVisiblePastBoundaryWhenHiddenEmptyMovesItemIntoHidden() {
    val config = NavigationDrawerConfig.Default
    val slots = buildDrawerReorderableSlots(config = config, includeHidden = true)

    val moved =
      moveDrawerReorderableSlot(
        slots = slots,
        fromKey = DrawerReorderableSlot.Destination(DrawerNavigationItem.Downloads).lazyKey,
        toKey = DrawerReorderableSlot.SettingsAndMoreBoundary.lazyKey,
      )
    val updated = resolveConfigFromDrawerSlots(slots = moved, existingConfig = config)

    assertEquals(setOf(DrawerNavigationItem.Downloads), updated.hiddenItems)
    assertEquals(DrawerNavigationItem.Downloads, updated.order.last())
  }

  @Test
  fun dragVisiblePastBoundaryIntoHiddenPlacesAtTargetHiddenIndex() {
    val config =
      NavigationDrawerConfig(
        order =
          listOf(
            DrawerNavigationItem.Search,
            DrawerNavigationItem.Bookmarks,
            DrawerNavigationItem.Highlights,
            DrawerNavigationItem.Discovery,
            DrawerNavigationItem.Downloads,
            DrawerNavigationItem.Insights,
          ),
        hiddenItems = setOf(DrawerNavigationItem.Downloads, DrawerNavigationItem.Insights),
      )
    val slots = buildDrawerReorderableSlots(config = config, includeHidden = true)

    val moved =
      moveDrawerReorderableSlot(
        slots = slots,
        fromKey = DrawerReorderableSlot.Destination(DrawerNavigationItem.Discovery).lazyKey,
        toKey = DrawerReorderableSlot.Destination(DrawerNavigationItem.Insights).lazyKey,
      )
    val updated = resolveConfigFromDrawerSlots(slots = moved, existingConfig = config)

    assertEquals(
      listOf(
        DrawerNavigationItem.Search,
        DrawerNavigationItem.Bookmarks,
        DrawerNavigationItem.Highlights,
        DrawerNavigationItem.Downloads,
        DrawerNavigationItem.Insights,
        DrawerNavigationItem.Discovery,
      ),
      updated.order,
    )
    assertEquals(
      setOf(
        DrawerNavigationItem.Downloads,
        DrawerNavigationItem.Insights,
        DrawerNavigationItem.Discovery,
      ),
      updated.hiddenItems,
    )
  }

  @Test
  fun dragHiddenAboveBoundaryRemovesFromHiddenAtTargetPosition() {
    val config =
      NavigationDrawerConfig(
        order =
          listOf(
            DrawerNavigationItem.Search,
            DrawerNavigationItem.Bookmarks,
            DrawerNavigationItem.Highlights,
            DrawerNavigationItem.Discovery,
            DrawerNavigationItem.Downloads,
            DrawerNavigationItem.Insights,
          ),
        hiddenItems = setOf(DrawerNavigationItem.Downloads, DrawerNavigationItem.Insights),
      )
    val slots = buildDrawerReorderableSlots(config = config, includeHidden = true)

    val moved =
      moveDrawerReorderableSlot(
        slots = slots,
        fromKey = DrawerReorderableSlot.Destination(DrawerNavigationItem.Insights).lazyKey,
        toKey = DrawerReorderableSlot.Destination(DrawerNavigationItem.Bookmarks).lazyKey,
      )
    val updated = resolveConfigFromDrawerSlots(slots = moved, existingConfig = config)

    assertEquals(
      listOf(
        DrawerNavigationItem.Search,
        DrawerNavigationItem.Insights,
        DrawerNavigationItem.Bookmarks,
        DrawerNavigationItem.Highlights,
        DrawerNavigationItem.Discovery,
        DrawerNavigationItem.Downloads,
      ),
      updated.order,
    )
    assertEquals(setOf(DrawerNavigationItem.Downloads), updated.hiddenItems)
  }

  @Test
  fun movingSettingsAndMoreBoundaryIsNoOp() {
    val config = NavigationDrawerConfig.Default
    val slots = buildDrawerReorderableSlots(config = config, includeHidden = true)

    val moved =
      moveDrawerReorderableSlot(
        slots = slots,
        fromKey = DrawerReorderableSlot.SettingsAndMoreBoundary.lazyKey,
        toKey = DrawerReorderableSlot.Destination(DrawerNavigationItem.Search).lazyKey,
      )

    assertEquals(slots, moved)
  }
}
