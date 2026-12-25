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

package dev.sasikanth.rss.reader.data.security

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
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
import dev.sasikanth.rss.reader.data.repository.UserRepository
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.requery.android.database.sqlite.RequerySQLiteOpenHelperFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest

class AndroidSecureStorageDeviceTest {

  private val testDispatchersProvider =
    object : DispatchersProvider {
      override val main: CoroutineDispatcher = Dispatchers.Main
      override val io: CoroutineDispatcher = Dispatchers.IO
      override val default: CoroutineDispatcher = Dispatchers.Default
      override val databaseRead: CoroutineDispatcher = Dispatchers.IO
      override val databaseWrite: CoroutineDispatcher = Dispatchers.IO
    }

  private val dateAdapter =
    object : ColumnAdapter<Instant, Long> {
      override fun decode(databaseValue: Long): Instant =
        Instant.fromEpochMilliseconds(databaseValue)

      override fun encode(value: Instant): Long = value.toEpochMilliseconds()
    }

  @Test
  fun putGetOverwriteDeleteAndStoresCiphertextOnly() = runTest {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val storage = AndroidSecureStorage(context, testDispatchersProvider)
    val key = "test_android_secure_storage_key"

    try {
      storage.delete(key)
      assertNull(storage.get(key))

      val initialSecret = "Basic YWxpY2U6cEBzczp3b3JkIeKckw=="
      storage.put(key, initialSecret)
      assertEquals(initialSecret, storage.get(key))

      val prefs = context.getSharedPreferences("twine_secure_storage", Context.MODE_PRIVATE)
      val rawStored = prefs.getString(key, null)
      assertNotNull(rawStored)
      assertFalse(rawStored.contains(initialSecret))

      val updatedSecret = "updated-miniflux-api-key"
      storage.put(key, updatedSecret)
      assertEquals(updatedSecret, storage.get(key))

      storage.delete(key)
      assertNull(storage.get(key))
    } finally {
      storage.delete(key)
    }
  }

  @Test
  fun migratesLegacySqliteUserIntoRealAndroidKeyStore() = runTest {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val dbName = "test_secure_storage_migration.db"
    context.deleteDatabase(dbName)

    val driver =
      AndroidSqliteDriver(
        schema = ReaderDatabase.Schema,
        context = context,
        name = dbName,
        factory = RequerySQLiteOpenHelperFactory(),
      )
    val database =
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

    val storage = AndroidSecureStorage(context, testDispatchersProvider)
    val userRepository = UserRepository(database.userQueries, storage, testDispatchersProvider)

    try {
      database.userQueries.insert(
        id = "1",
        name = "alice",
        email = "",
        avatarUrl = null,
        token = "legacy-miniflux-api-key",
        refreshToken = "legacy-refresh-token",
        serverUrl = "https://miniflux.example.com",
        lastSyncStatus = "IDLE",
        serviceType = ServiceType.MINIFLUX,
      )

      val migrated = userRepository.currentUser()
      assertNotNull(migrated)
      assertEquals("legacy-miniflux-api-key", migrated.token)
      assertEquals("legacy-refresh-token", migrated.refreshToken)

      val rawRow = database.userQueries.user().executeAsOne()
      assertEquals("", rawRow.token)
      assertEquals("", rawRow.refreshToken)

      val freshRepository = UserRepository(database.userQueries, storage, testDispatchersProvider)
      val hydrated = freshRepository.currentUser()
      assertNotNull(hydrated)
      assertEquals("legacy-miniflux-api-key", hydrated.token)
      assertEquals("legacy-refresh-token", hydrated.refreshToken)
    } finally {
      userRepository.deleteUser()
      driver.close()
      context.deleteDatabase(dbName)
    }
  }
}
