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

package dev.sasikanth.rss.reader.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.AppPlatform
import dev.sasikanth.rss.reader.core.model.local.DrawerNavigationItem
import dev.sasikanth.rss.reader.core.model.local.NavigationDrawerConfig
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.test.runTest

class NavigationDrawerSettingsTest {

  private class InMemoryPreferencesDataStore(initial: Preferences = emptyPreferences()) :
    DataStore<Preferences> {
    private val state = MutableStateFlow(initial)
    override val data: Flow<Preferences> = state

    override suspend fun updateData(
      transform: suspend (t: Preferences) -> Preferences
    ): Preferences = state.updateAndGet { current -> transform(current) }
  }

  private val appInfo =
    AppInfo(
      versionCode = 1,
      versionName = "1.0.0",
      isDebugBuild = true,
      isFoss = false,
      isGoogleDriveSupported = false,
      cachePath = { "/tmp" },
      platform = AppPlatform.Android,
    )

  @Test
  fun defaultsWhenUnset() = runTest {
    val repository =
      SettingsRepository(dataStore = InMemoryPreferencesDataStore(), appInfo = appInfo)

    val config = repository.navigationDrawerConfig.first()
    assertEquals(NavigationDrawerConfig.DefaultOrder, config.order)
    assertEquals(emptySet(), config.hiddenItems)
    assertFalse(config.isCustomized)
  }

  @Test
  fun persistsReorderedItems() = runTest {
    val repository =
      SettingsRepository(dataStore = InMemoryPreferencesDataStore(), appInfo = appInfo)
    val customOrder =
      listOf(
        DrawerNavigationItem.Bookmarks,
        DrawerNavigationItem.Highlights,
        DrawerNavigationItem.Search,
        DrawerNavigationItem.Insights,
        DrawerNavigationItem.Discovery,
        DrawerNavigationItem.Downloads,
      )

    repository.updateNavigationDrawerOrder(customOrder)

    val config = repository.navigationDrawerConfig.first()
    assertEquals(customOrder, config.order)
    assertTrue(config.isCustomized)
  }

  @Test
  fun togglesVisibilityAndPreservesOrderAndClearsEmptyHiddenKey() = runTest {
    val dataStore = InMemoryPreferencesDataStore()
    val repository = SettingsRepository(dataStore = dataStore, appInfo = appInfo)
    val customOrder =
      listOf(
        DrawerNavigationItem.Insights,
        DrawerNavigationItem.Bookmarks,
        DrawerNavigationItem.Highlights,
        DrawerNavigationItem.Search,
        DrawerNavigationItem.Discovery,
        DrawerNavigationItem.Downloads,
      )

    repository.updateNavigationDrawerOrder(customOrder)
    repository.toggleNavigationDrawerItemVisibility(DrawerNavigationItem.Discovery, visible = false)
    repository.toggleNavigationDrawerItemVisibility(DrawerNavigationItem.Downloads, visible = false)

    val hiddenConfig = repository.navigationDrawerConfig.first()
    assertEquals(customOrder, hiddenConfig.order)
    assertEquals(
      setOf(DrawerNavigationItem.Discovery, DrawerNavigationItem.Downloads),
      hiddenConfig.hiddenItems,
    )

    repository.toggleNavigationDrawerItemVisibility(DrawerNavigationItem.Discovery, visible = true)
    repository.toggleNavigationDrawerItemVisibility(DrawerNavigationItem.Downloads, visible = true)

    val restoredConfig = repository.navigationDrawerConfig.first()
    assertEquals(customOrder, restoredConfig.order)
    assertEquals(emptySet(), restoredConfig.hiddenItems)
    assertNull(dataStore.data.first()[stringPreferencesKey("pref_navigation_drawer_hidden_items")])
  }

  @Test
  fun resetRestoresDefaultConfig() = runTest {
    val repository =
      SettingsRepository(dataStore = InMemoryPreferencesDataStore(), appInfo = appInfo)

    repository.updateNavigationDrawerOrder(NavigationDrawerConfig.DefaultOrder.reversed())
    repository.toggleNavigationDrawerItemVisibility(DrawerNavigationItem.Search, visible = false)
    assertTrue(repository.navigationDrawerConfig.first().isCustomized)

    repository.resetNavigationDrawerConfig()

    val config = repository.navigationDrawerConfig.first()
    assertEquals(NavigationDrawerConfig.Default, config)
    assertFalse(config.isCustomized)
  }

  @Test
  fun normalizesUnknownDuplicateAndPartialPersistedValues() = runTest {
    val dataStore = InMemoryPreferencesDataStore()
    dataStore.edit { prefs ->
      prefs[stringPreferencesKey("pref_navigation_drawer_order")] =
        "Bookmarks, UnknownItem, Bookmarks, Insights,  "
      prefs[stringPreferencesKey("pref_navigation_drawer_hidden_items")] =
        "Unknown, Downloads, Downloads, "
    }
    val repository = SettingsRepository(dataStore = dataStore, appInfo = appInfo)

    val config = repository.navigationDrawerConfig.first()
    assertEquals(
      listOf(
        DrawerNavigationItem.Bookmarks,
        DrawerNavigationItem.Insights,
        DrawerNavigationItem.Search,
        DrawerNavigationItem.Discovery,
        DrawerNavigationItem.Highlights,
        DrawerNavigationItem.Downloads,
      ),
      config.order,
    )
    assertEquals(setOf(DrawerNavigationItem.Downloads), config.hiddenItems)
  }

  @Test
  fun updateConfigAtomicallyPersistsAndClearsDefaultKeys() = runTest {
    val dataStore = InMemoryPreferencesDataStore()
    val repository = SettingsRepository(dataStore = dataStore, appInfo = appInfo)
    val customOrder =
      listOf(
        DrawerNavigationItem.Bookmarks,
        DrawerNavigationItem.Highlights,
        DrawerNavigationItem.Search,
        DrawerNavigationItem.Discovery,
        DrawerNavigationItem.Downloads,
        DrawerNavigationItem.Insights,
      )
    val customConfig =
      NavigationDrawerConfig(
        order = customOrder,
        hiddenItems = setOf(DrawerNavigationItem.Discovery, DrawerNavigationItem.Insights),
      )

    repository.updateNavigationDrawerConfig(customConfig)

    val saved = repository.navigationDrawerConfig.first()
    assertEquals(customConfig, saved)
    assertTrue(saved.isCustomized)

    repository.updateNavigationDrawerConfig(NavigationDrawerConfig.Default)

    val restored = repository.navigationDrawerConfig.first()
    assertEquals(NavigationDrawerConfig.Default, restored)
    assertFalse(restored.isCustomized)
    val prefs = dataStore.data.first()
    assertNull(prefs[stringPreferencesKey("pref_navigation_drawer_order")])
    assertNull(prefs[stringPreferencesKey("pref_navigation_drawer_hidden_items")])
  }
}
