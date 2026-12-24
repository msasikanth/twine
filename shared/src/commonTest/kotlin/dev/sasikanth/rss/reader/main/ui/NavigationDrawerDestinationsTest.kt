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

class NavigationDrawerDestinationsTest {

  @Test
  fun defaultConfigIncludesAllDestinationsInDefaultOrder() {
    val resolved =
      resolveDrawerDestinations(
        config = NavigationDrawerConfig.Default,
        selectedDestination = MainDestination.Home,
      )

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
      resolved,
    )
  }

  @Test
  fun customOrderAndHiddenItemsKeepHomeFirstAndSettingsLast() {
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

    val resolved =
      resolveDrawerDestinations(config = config, selectedDestination = MainDestination.Home)

    assertEquals(
      listOf(
        MainDestination.Home,
        MainDestination.Bookmarks,
        MainDestination.Highlights,
        MainDestination.Insights,
        MainDestination.Search,
        MainDestination.Settings,
      ),
      resolved,
    )
  }

  @Test
  fun hidingAllConfigurableItemsLeavesHomeAndSettings() {
    val config = NavigationDrawerConfig(hiddenItems = DrawerNavigationItem.entries.toSet())

    val resolved =
      resolveDrawerDestinations(config = config, selectedDestination = MainDestination.Home)

    assertEquals(listOf(MainDestination.Home, MainDestination.Settings), resolved)
  }

  @Test
  fun hiddenDestinationAppearsOnlyWhileSelected() {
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

    assertEquals(
      listOf(
        MainDestination.Home,
        MainDestination.Bookmarks,
        MainDestination.Highlights,
        MainDestination.Search,
        MainDestination.Discovery,
        MainDestination.Downloads,
        MainDestination.Insights,
        MainDestination.Settings,
      ),
      resolveDrawerDestinations(config = config, selectedDestination = MainDestination.Search),
    )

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
      resolveDrawerDestinations(config = config, selectedDestination = MainDestination.Bookmarks),
    )
  }
}
