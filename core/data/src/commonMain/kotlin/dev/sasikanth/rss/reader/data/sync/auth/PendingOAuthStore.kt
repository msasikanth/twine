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

package dev.sasikanth.rss.reader.data.sync.auth

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.sasikanth.rss.reader.core.model.local.ServiceType
import kotlinx.coroutines.flow.first

data class PendingOAuthState(
  val serviceType: ServiceType,
  val codeVerifier: String,
  val redirectUri: String,
  val state: String,
)

interface PendingOAuthStore {
  suspend fun save(state: PendingOAuthState)

  suspend fun load(): PendingOAuthState?

  suspend fun clear()
}

class DataStorePendingOAuthStore(private val dataStore: DataStore<Preferences>) :
  PendingOAuthStore {

  private val serviceTypeKey = stringPreferencesKey("pref_pending_oauth_service_type")
  private val codeVerifierKey = stringPreferencesKey("pref_pending_oauth_code_verifier")
  private val redirectUriKey = stringPreferencesKey("pref_pending_oauth_redirect_uri")
  private val stateKey = stringPreferencesKey("pref_pending_oauth_state")

  override suspend fun save(state: PendingOAuthState) {
    dataStore.edit { preferences ->
      preferences[serviceTypeKey] = state.serviceType.name
      preferences[codeVerifierKey] = state.codeVerifier
      preferences[redirectUriKey] = state.redirectUri
      preferences[stateKey] = state.state
    }
  }

  override suspend fun load(): PendingOAuthState? {
    val preferences = dataStore.data.first()
    val serviceTypeName = preferences[serviceTypeKey] ?: return null
    val serviceType =
      runCatching { ServiceType.valueOf(serviceTypeName) }.getOrNull() ?: return null
    val codeVerifier = preferences[codeVerifierKey] ?: return null
    val redirectUri = preferences[redirectUriKey] ?: return null
    val state = preferences[stateKey] ?: return null
    return PendingOAuthState(
      serviceType = serviceType,
      codeVerifier = codeVerifier,
      redirectUri = redirectUri,
      state = state,
    )
  }

  override suspend fun clear() {
    dataStore.edit { preferences ->
      preferences.remove(serviceTypeKey)
      preferences.remove(codeVerifierKey)
      preferences.remove(redirectUriKey)
      preferences.remove(stateKey)
    }
  }
}
