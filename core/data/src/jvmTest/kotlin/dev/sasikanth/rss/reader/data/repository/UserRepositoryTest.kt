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

import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.sasikanth.rss.reader.core.model.local.ServiceType
import dev.sasikanth.rss.reader.data.database.BlockedWord
import dev.sasikanth.rss.reader.data.database.Feed
import dev.sasikanth.rss.reader.data.database.FeedGroup
import dev.sasikanth.rss.reader.data.database.Post
import dev.sasikanth.rss.reader.data.database.PostContent
import dev.sasikanth.rss.reader.data.database.PostHighlight
import dev.sasikanth.rss.reader.data.database.PostNote
import dev.sasikanth.rss.reader.data.database.ReaderDatabase
import dev.sasikanth.rss.reader.data.database.ReadingHistory
import dev.sasikanth.rss.reader.data.database.SavedSearch
import dev.sasikanth.rss.reader.data.database.User
import dev.sasikanth.rss.reader.data.database.adapter.PostFlagsAdapter
import dev.sasikanth.rss.reader.data.security.SecureStorage
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class UserRepositoryTest {

  private lateinit var database: ReaderDatabase
  private lateinit var secureStorage: FakeSecureStorage
  private lateinit var userRepository: UserRepository

  @OptIn(ExperimentalCoroutinesApi::class)
  private val testDispatchersProvider =
    object : DispatchersProvider {
      override val main: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val io: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val default: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val databaseRead: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val databaseWrite: CoroutineDispatcher = UnconfinedTestDispatcher()
    }

  private val dateAdapter =
    object : ColumnAdapter<Instant, Long> {
      override fun decode(databaseValue: Long): Instant =
        Instant.fromEpochMilliseconds(databaseValue)

      override fun encode(value: Instant): Long = value.toEpochMilliseconds()
    }

  @BeforeTest
  fun setup() {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    database =
      ReaderDatabase(
        driver = driver,
        postAdapter =
          Post.Adapter(
            postDateAdapter = dateAdapter,
            createdAtAdapter = dateAdapter,
            updatedAtAdapter = dateAdapter,
            syncedAtAdapter = dateAdapter,
            flagsAdapter = PostFlagsAdapter,
            bookmarkUpdatedAtAdapter = dateAdapter,
          ),
        feedAdapter =
          Feed.Adapter(
            createdAtAdapter = dateAdapter,
            pinnedAtAdapter = dateAdapter,
            lastCleanUpAtAdapter = dateAdapter,
            lastUpdatedAtAdapter = dateAdapter,
            lastFetchAttemptAtAdapter = dateAdapter,
            lastSuccessfulFetchAtAdapter = dateAdapter,
            retryAfterAdapter = dateAdapter,
          ),
        feedGroupAdapter =
          FeedGroup.Adapter(
            createdAtAdapter = dateAdapter,
            updatedAtAdapter = dateAdapter,
            pinnedAtAdapter = dateAdapter,
          ),
        postContentAdapter = PostContent.Adapter(createdAtAdapter = dateAdapter),
        blockedWordAdapter = BlockedWord.Adapter(updatedAtAdapter = dateAdapter),
        userAdapter = User.Adapter(serviceTypeAdapter = EnumColumnAdapter()),
        readingHistoryAdapter =
          ReadingHistory.Adapter(readAtAdapter = dateAdapter, postDateAdapter = dateAdapter),
        savedSearchAdapter =
          SavedSearch.Adapter(
            createdAtAdapter = dateAdapter,
            updatedAtAdapter = dateAdapter,
            lastUsedAtAdapter = dateAdapter,
          ),
        postHighlightAdapter =
          PostHighlight.Adapter(
            colorAdapter = EnumColumnAdapter(),
            contentSourceAdapter = EnumColumnAdapter(),
            createdAtAdapter = dateAdapter,
            updatedAtAdapter = dateAdapter,
          ),
        postNoteAdapter =
          PostNote.Adapter(createdAtAdapter = dateAdapter, updatedAtAdapter = dateAdapter),
      )
    secureStorage = FakeSecureStorage()
    userRepository =
      UserRepository(
        userQueries = database.userQueries,
        secureStorage = secureStorage,
        dispatchersProvider = testDispatchersProvider,
      )
  }

  @Test
  fun saveUserStoresSecretsInSecureStorageAndBlanksSqliteColumns() = runTest {
    userRepository.saveUser(
      id = "42",
      name = "alice",
      email = "alice@example.com",
      avatarUrl = null,
      token = "Basic YWxpY2U6c2VjcmV0",
      refreshToken = "refresh-xyz",
      serverUrl = "https://miniflux.example.com",
      serviceType = ServiceType.MINIFLUX,
    )

    val rawRow = database.userQueries.user().executeAsOne()
    assertEquals("", rawRow.token)
    assertEquals("", rawRow.refreshToken)
    assertEquals("Basic YWxpY2U6c2VjcmV0", secureStorage.entries["user_auth_token"])
    assertEquals("refresh-xyz", secureStorage.entries["user_refresh_token"])

    val currentUser = userRepository.currentUser()
    assertNotNull(currentUser)
    assertEquals("Basic YWxpY2U6c2VjcmV0", currentUser.token)
    assertEquals("refresh-xyz", currentUser.refreshToken)

    val flowUser = userRepository.user().first()
    assertNotNull(flowUser)
    assertEquals("Basic YWxpY2U6c2VjcmV0", flowUser.token)
    assertEquals("refresh-xyz", flowUser.refreshToken)
  }

  @Test
  fun migratesLegacySqliteCredentialsOnFirstRead() = runTest {
    database.userQueries.insert(
      id = "1",
      name = "legacy",
      email = "",
      avatarUrl = null,
      token = "legacy-api-key",
      refreshToken = "legacy-refresh",
      serverUrl = "https://miniflux.example.com",
      lastSyncStatus = "IDLE",
      serviceType = ServiceType.MINIFLUX,
    )

    val migratedUser = userRepository.currentUser()
    assertNotNull(migratedUser)
    assertEquals("legacy-api-key", migratedUser.token)
    assertEquals("legacy-refresh", migratedUser.refreshToken)

    val rawRowAfterMigration = database.userQueries.user().executeAsOne()
    assertEquals("", rawRowAfterMigration.token)
    assertEquals("", rawRowAfterMigration.refreshToken)
    assertEquals("legacy-api-key", secureStorage.entries["user_auth_token"])
    assertEquals("legacy-refresh", secureStorage.entries["user_refresh_token"])

    val flowUser = userRepository.user().first()
    assertNotNull(flowUser)
    assertEquals("legacy-api-key", flowUser.token)
    assertEquals("legacy-refresh", flowUser.refreshToken)
  }

  @Test
  fun preservesSqliteCredentialsWhenSecureStorageFailsDuringMigration() = runTest {
    database.userQueries.insert(
      id = "1",
      name = "legacy",
      email = "",
      avatarUrl = null,
      token = "legacy-api-key",
      refreshToken = "legacy-refresh",
      serverUrl = "https://miniflux.example.com",
      lastSyncStatus = "IDLE",
      serviceType = ServiceType.MINIFLUX,
    )
    secureStorage.failOnPut = true

    val user = userRepository.currentUser()
    assertNotNull(user)
    assertEquals("legacy-api-key", user.token)
    assertEquals("legacy-refresh", user.refreshToken)

    val rawRow = database.userQueries.user().executeAsOne()
    assertEquals("legacy-api-key", rawRow.token)
    assertEquals("legacy-refresh", rawRow.refreshToken)
    assertTrue(secureStorage.entries.isEmpty())
  }

  @Test
  fun saveUserPropagatesErrorWhenSecureStorageFails() = runTest {
    secureStorage.failOnPut = true

    assertFailsWith<IllegalStateException> {
      userRepository.saveUser(
        id = "1",
        name = "alice",
        email = "",
        avatarUrl = null,
        token = "secret",
        refreshToken = "",
        serverUrl = "https://miniflux.example.com",
        serviceType = ServiceType.MINIFLUX,
      )
    }

    assertNull(database.userQueries.user().executeAsOneOrNull())
  }

  @Test
  fun updateTokenAndRefreshTokenUpdateSecureStorageAndBlankSqlite() = runTest {
    userRepository.saveUser(
      id = "1",
      name = "OAuth",
      email = "oauth@example.com",
      avatarUrl = null,
      token = "access-1",
      refreshToken = "refresh-1",
      serverUrl = null,
      serviceType = ServiceType.GOOGLE_DRIVE,
    )

    userRepository.updateToken("access-2")
    userRepository.updateRefreshToken("refresh-2")

    val rawRow = database.userQueries.user().executeAsOne()
    assertEquals("", rawRow.token)
    assertEquals("", rawRow.refreshToken)

    val updated = userRepository.currentUser()
    assertNotNull(updated)
    assertEquals("access-2", updated.token)
    assertEquals("refresh-2", updated.refreshToken)
  }

  @Test
  fun deleteUserClearsDatabaseAndSecureStorage() = runTest {
    userRepository.saveUser(
      id = "1",
      name = "alice",
      email = "",
      avatarUrl = null,
      token = "token-1",
      refreshToken = "refresh-1",
      serverUrl = "https://miniflux.example.com",
      serviceType = ServiceType.MINIFLUX,
    )

    userRepository.deleteUser()

    assertNull(database.userQueries.user().executeAsOneOrNull())
    assertNull(userRepository.currentUser())
    assertTrue(secureStorage.entries.isEmpty())
  }

  @Test
  fun ignoresStaleSecureStorageEntriesWhenNoUserRowExists() = runTest {
    secureStorage.put("user_auth_token", "stale-token")
    secureStorage.put("user_refresh_token", "stale-refresh")

    assertNull(userRepository.currentUser())
    assertNull(userRepository.user().first())
  }

  private class FakeSecureStorage : SecureStorage {
    val entries = mutableMapOf<String, String>()
    var failOnPut: Boolean = false

    override suspend fun get(key: String): String? = entries[key]

    override suspend fun put(key: String, value: String) {
      if (failOnPut) {
        throw IllegalStateException("Simulated secure storage failure")
      }
      entries[key] = value
    }

    override suspend fun delete(key: String) {
      entries.remove(key)
    }
  }
}
