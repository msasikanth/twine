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
import dev.sasikanth.rss.reader.app.AppIcon
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.AppPlatform
import dev.sasikanth.rss.reader.app.LegacyAppIcon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.test.runTest

class AppIconMigrationTest {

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
      platform = AppPlatform.iOS,
    )

  private val appIconKey = stringPreferencesKey("app_icon")

  @Test
  fun pendingLegacyAppIconReturnsNullWhenUnsetOrCurrent() = runTest {
    val dataStore = InMemoryPreferencesDataStore()
    val repository = SettingsRepository(dataStore = dataStore, appInfo = appInfo)

    assertNull(repository.pendingLegacyAppIcon())

    repository.updateAppIcon(AppIcon.Default)
    assertNull(repository.pendingLegacyAppIcon())

    repository.updateAppIcon(AppIcon.WovenEmerald)
    assertNull(repository.pendingLegacyAppIcon())
  }

  @Test
  fun pendingLegacyAppIconDoesNotMutateStoreUntilPersisted() = runTest {
    val dataStore = InMemoryPreferencesDataStore()
    val repository = SettingsRepository(dataStore = dataStore, appInfo = appInfo)

    dataStore.edit { it[appIconKey] = LegacyAppIcon.Solarized.name }

    assertEquals(LegacyAppIcon.Solarized, repository.pendingLegacyAppIcon())
    assertEquals(LegacyAppIcon.Solarized.name, dataStore.data.first()[appIconKey])

    repository.updateAppIcon(AppIcon.Default)

    assertNull(repository.pendingLegacyAppIcon())
    assertEquals(AppIcon.Default, repository.appIcon.first())
  }
}
