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
import androidx.datastore.preferences.core.emptyPreferences
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.AppPlatform
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.test.runTest

class DesktopSettingsTest {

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
      platform = AppPlatform.Desktop,
    )

  @Test
  fun desktopSettingsDefaultToTrue() = runTest {
    val repository =
      SettingsRepository(dataStore = InMemoryPreferencesDataStore(), appInfo = appInfo)

    assertTrue(repository.closeToTray.first())
    assertTrue(repository.showUnreadBadge.first())
  }

  @Test
  fun desktopSettingsPersistToggledValues() = runTest {
    val dataStore = InMemoryPreferencesDataStore()
    val repository = SettingsRepository(dataStore = dataStore, appInfo = appInfo)

    repository.toggleCloseToTray(false)
    repository.toggleShowUnreadBadge(false)

    assertFalse(repository.closeToTray.first())
    assertFalse(repository.showUnreadBadge.first())

    repository.toggleCloseToTray(true)
    assertEquals(true, repository.closeToTray.first())
    assertEquals(false, repository.showUnreadBadge.first())
  }
}
