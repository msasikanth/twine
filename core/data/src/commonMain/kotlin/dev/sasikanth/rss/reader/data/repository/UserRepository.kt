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

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToOneOrNull
import co.touchlab.kermit.Logger
import dev.sasikanth.rss.reader.core.model.local.ServiceType
import dev.sasikanth.rss.reader.core.model.local.User
import dev.sasikanth.rss.reader.data.database.UserQueries
import dev.sasikanth.rss.reader.data.security.SecureStorage
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class UserRepository(
  private val userQueries: UserQueries,
  private val secureStorage: SecureStorage,
  private val dispatchersProvider: DispatchersProvider,
) {

  private val credentialMutex = Mutex()

  suspend fun saveUser(
    id: String,
    name: String,
    email: String,
    avatarUrl: String?,
    token: String,
    refreshToken: String,
    serverUrl: String? = null,
    serviceType: ServiceType,
  ) {
    credentialMutex.withLock {
      if (token.isNotEmpty()) {
        secureStorage.put(USER_TOKEN_KEY, token)
      } else {
        secureStorage.delete(USER_TOKEN_KEY)
      }

      if (refreshToken.isNotEmpty()) {
        secureStorage.put(USER_REFRESH_TOKEN_KEY, refreshToken)
      } else {
        secureStorage.delete(USER_REFRESH_TOKEN_KEY)
      }

      withContext(dispatchersProvider.databaseWrite) {
        userQueries.insert(
          id = id,
          name = name,
          email = email,
          avatarUrl = avatarUrl,
          token = "",
          refreshToken = "",
          serverUrl = serverUrl,
          lastSyncStatus = "IDLE",
          serviceType = serviceType,
        )
      }
    }
  }

  suspend fun updateLastSyncStatus(lastSyncStatus: String) {
    withContext(dispatchersProvider.databaseWrite) {
      userQueries.updateLastSyncStatus(lastSyncStatus)
    }
  }

  suspend fun updateToken(token: String) {
    credentialMutex.withLock {
      if (token.isNotEmpty()) {
        secureStorage.put(USER_TOKEN_KEY, token)
      } else {
        secureStorage.delete(USER_TOKEN_KEY)
      }
      withContext(dispatchersProvider.databaseWrite) { userQueries.updateToken("") }
    }
  }

  suspend fun updateRefreshToken(refreshToken: String) {
    credentialMutex.withLock {
      if (refreshToken.isNotEmpty()) {
        secureStorage.put(USER_REFRESH_TOKEN_KEY, refreshToken)
      } else {
        secureStorage.delete(USER_REFRESH_TOKEN_KEY)
      }
      withContext(dispatchersProvider.databaseWrite) { userQueries.updateRefreshToken("") }
    }
  }

  fun user(): Flow<User?> {
    return userQueries
      .user(mapper = ::mapUser)
      .asFlow()
      .mapToOneOrNull(dispatchersProvider.databaseRead)
      .map { user -> user?.let { hydrateAndMigrate(it) } }
  }

  suspend fun currentUser(): User? {
    val user =
      withContext(dispatchersProvider.databaseRead) {
        userQueries.user(mapper = ::mapUser).executeAsOneOrNull()
      }
    return user?.let { hydrateAndMigrate(it) }
  }

  suspend fun deleteUser() {
    credentialMutex.withLock {
      withContext(dispatchersProvider.databaseWrite) { userQueries.delete() }
      try {
        secureStorage.delete(USER_TOKEN_KEY)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Logger.e(e) { "Failed to delete token from secure storage" }
      }
      try {
        secureStorage.delete(USER_REFRESH_TOKEN_KEY)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Logger.e(e) { "Failed to delete refresh token from secure storage" }
      }
    }
  }

  private suspend fun hydrateAndMigrate(user: User): User {
    return credentialMutex.withLock {
      if (user.token.isNotEmpty() || user.refreshToken.isNotEmpty()) {
        try {
          if (user.token.isNotEmpty()) {
            secureStorage.put(USER_TOKEN_KEY, user.token)
          }
          if (user.refreshToken.isNotEmpty()) {
            secureStorage.put(USER_REFRESH_TOKEN_KEY, user.refreshToken)
          }

          withContext(dispatchersProvider.databaseWrite) {
            userQueries.updateToken("")
            userQueries.updateRefreshToken("")
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Logger.e(e) { "Failed to migrate user credentials to secure storage" }
        }
        user
      } else {
        val token = secureStorage.get(USER_TOKEN_KEY).orEmpty()
        val refreshToken = secureStorage.get(USER_REFRESH_TOKEN_KEY).orEmpty()
        user.copy(token = token, refreshToken = refreshToken)
      }
    }
  }

  private fun mapUser(
    id: String,
    name: String,
    email: String,
    avatarUrl: String?,
    token: String,
    refreshToken: String,
    serverUrl: String?,
    lastSyncStatus: String,
    serviceType: ServiceType?,
  ): User {
    return User(
      id = id,
      name = name,
      email = email,
      avatarUrl = avatarUrl,
      token = token,
      refreshToken = refreshToken,
      serverUrl = serverUrl,
      lastSyncStatus = lastSyncStatus,
      serviceType = serviceType,
    )
  }

  private companion object {
    const val USER_TOKEN_KEY = "user_auth_token"
    const val USER_REFRESH_TOKEN_KEY = "user_refresh_token"
  }
}
