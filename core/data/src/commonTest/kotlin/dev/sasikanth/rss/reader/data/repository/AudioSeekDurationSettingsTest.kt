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
import androidx.datastore.preferences.core.intPreferencesKey
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.AppPlatform
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.test.runTest

class AudioSeekDurationSettingsTest {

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

  @Test
  fun seekDurationsDefaultToThirtySecondsWhenUnset() = runTest {
    val repository =
      SettingsRepository(dataStore = InMemoryPreferencesDataStore(), appInfo = appInfo)

    assertEquals(AudioSeekDuration.Thirty, repository.audioSeekForwardDuration.first())
    assertEquals(AudioSeekDuration.Thirty, repository.audioSeekBackwardDuration.first())
  }

  @Test
  fun seekDurationsPersistIndependently() = runTest {
    val dataStore = InMemoryPreferencesDataStore()
    val repository = SettingsRepository(dataStore = dataStore, appInfo = appInfo)

    repository.updateAudioSeekBackwardDuration(AudioSeekDuration.Five)
    repository.updateAudioSeekForwardDuration(AudioSeekDuration.Fifteen)

    assertEquals(AudioSeekDuration.Five, repository.audioSeekBackwardDuration.first())
    assertEquals(AudioSeekDuration.Fifteen, repository.audioSeekForwardDuration.first())
    assertEquals(5_000L, repository.audioSeekBackwardDuration.first().millis)
    assertEquals(15_000L, repository.audioSeekForwardDuration.first().millis)
  }

  @Test
  fun invalidPersistedSecondsFallBackToDefault() = runTest {
    val dataStore = InMemoryPreferencesDataStore()
    dataStore.edit { prefs ->
      prefs[intPreferencesKey("audio_seek_forward_seconds")] = 99
      prefs[intPreferencesKey("audio_seek_backward_seconds")] = -5
    }
    val repository = SettingsRepository(dataStore = dataStore, appInfo = appInfo)

    assertEquals(AudioSeekDuration.Default, repository.audioSeekForwardDuration.first())
    assertEquals(AudioSeekDuration.Default, repository.audioSeekBackwardDuration.first())
  }
}
