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
import dev.sasikanth.rss.reader.core.model.local.SearchContentType
import dev.sasikanth.rss.reader.core.model.local.SearchDateRange
import dev.sasikanth.rss.reader.core.model.local.SearchFilters
import dev.sasikanth.rss.reader.core.model.local.SearchReadStatus
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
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
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.data.database.User
import dev.sasikanth.rss.reader.data.database.adapter.PostFlagsAdapter
import dev.sasikanth.rss.reader.data.sync.SavedSearchSyncEntity
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class SavedSearchRepositoryTest {

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var database: ReaderDatabase
  private lateinit var repository: SavedSearchRepository

  private val dateAdapter =
    object : ColumnAdapter<Instant, Long> {
      override fun decode(databaseValue: Long): Instant =
        Instant.fromEpochMilliseconds(databaseValue)

      override fun encode(value: Instant): Long = value.toEpochMilliseconds()
    }

  private val dispatchersProvider =
    object : DispatchersProvider {
      override val io: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val main: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val default: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val databaseRead: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val databaseWrite: CoroutineDispatcher = UnconfinedTestDispatcher()
    }

  @BeforeTest
  fun setup() {
    driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    database = createDatabase(driver)
    repository =
      SavedSearchRepository(
        transactionRunner = TransactionRunner(database),
        savedSearchQueries = database.savedSearchQueries,
        dispatchersProvider = dispatchersProvider,
      )
  }

  private fun createDatabase(sqlDriver: JdbcSqliteDriver): ReaderDatabase {
    return ReaderDatabase(
      driver = sqlDriver,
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
      userAdapter = User.Adapter(serviceTypeAdapter = app.cash.sqldelight.EnumColumnAdapter()),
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
  }

  @AfterTest
  fun tearDown() {
    driver.close()
  }

  @Test
  fun saveRenameAndDeleteSavedSearch() = runTest {
    val filters =
      SearchFilters(
        readStatus = SearchReadStatus.Unread,
        onlyBookmarked = true,
        contentType = SearchContentType.Videos,
        dateRange = SearchDateRange.Last7Days,
        author = "Alice",
      )

    val saved =
      repository.save(
        name = "Kotlin videos",
        query = "kotlin",
        sortOrder = SearchSortOrder.Newest,
        sourceId = "feed-1",
        filters = filters,
      )

    val active = repository.savedSearches().first()
    assertEquals(1, active.size)
    assertEquals("Kotlin videos", active[0].name)
    assertEquals("kotlin", active[0].query)
    assertEquals(SearchSortOrder.Newest, active[0].sortOrder)
    assertEquals("feed-1", active[0].sourceId)
    assertEquals(filters, active[0].filters)

    repository.rename(saved.id, "Renamed Kotlin")
    val renamed = repository.savedSearches().first()
    assertEquals("Renamed Kotlin", renamed[0].name)

    repository.delete(saved.id)
    val afterDelete = repository.savedSearches().first()
    assertTrue(afterDelete.isEmpty())

    val allIncludingDeleted = repository.allSavedSearchesBlocking()
    assertEquals(1, allIncludingDeleted.size)
    assertTrue(allIncludingDeleted[0].isDeleted)
  }

  @Test
  fun upsertSyncSavedSearchesUsesLastWriteWins() = runTest {
    repository.upsertSyncSavedSearches(
      listOf(
        SavedSearchSyncEntity(
          id = "search-1",
          name = "Initial",
          query = "compose",
          sortOrder = SearchSortOrder.Relevance,
          sourceId = null,
          filters = SearchFilters.DEFAULT,
          createdAt = 1000L,
          updatedAt = 2000L,
          lastUsedAt = 2000L,
          isDeleted = false,
        )
      )
    )

    // Older remote update should be ignored
    repository.upsertSyncSavedSearches(
      listOf(
        SavedSearchSyncEntity(
          id = "search-1",
          name = "Stale",
          query = "old",
          sortOrder = SearchSortOrder.Oldest,
          sourceId = null,
          filters = SearchFilters.DEFAULT,
          createdAt = 1000L,
          updatedAt = 1500L,
          lastUsedAt = 1500L,
          isDeleted = false,
        )
      )
    )
    assertEquals("Initial", repository.savedSearches().first()[0].name)

    // Newer remote update should win
    repository.upsertSyncSavedSearches(
      listOf(
        SavedSearchSyncEntity(
          id = "search-1",
          name = "Updated",
          query = "compose multiplatform",
          sortOrder = SearchSortOrder.Newest,
          sourceId = "group-1",
          filters = SearchFilters(readStatus = SearchReadStatus.Unread),
          createdAt = 1000L,
          updatedAt = 3000L,
          lastUsedAt = 3000L,
          isDeleted = false,
        )
      )
    )

    val updated = repository.savedSearches().first()
    assertEquals(1, updated.size)
    assertEquals("Updated", updated[0].name)
    assertEquals("compose multiplatform", updated[0].query)
    assertEquals("group-1", updated[0].sourceId)
  }

  @Test
  fun migration75To76CreatesSavedSearchTableAndSupportsRoundTrip() = runTest {
    val migrationDriver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.migrate(migrationDriver, 75, 76)

    val migratedDb = createDatabase(migrationDriver)
    val migratedRepo =
      SavedSearchRepository(
        transactionRunner = TransactionRunner(migratedDb),
        savedSearchQueries = migratedDb.savedSearchQueries,
        dispatchersProvider = dispatchersProvider,
      )

    val filters =
      SearchFilters(
        readStatus = SearchReadStatus.Unread,
        onlyBookmarked = true,
        contentType = SearchContentType.Articles,
      )
    val saved =
      migratedRepo.save(
        name = "Migrated search",
        query = "kotlin",
        sortOrder = SearchSortOrder.Newest,
        sourceId = "feed-1",
        filters = filters,
      )

    val active = migratedRepo.savedSearches().first()
    assertEquals(1, active.size)
    assertEquals("Migrated search", active[0].name)
    assertEquals("kotlin", active[0].query)
    assertEquals(filters, active[0].filters)

    migratedRepo.rename(saved.id, "Renamed migrated")
    assertEquals("Renamed migrated", migratedRepo.savedSearches().first()[0].name)

    migratedRepo.delete(saved.id)
    assertTrue(migratedRepo.savedSearches().first().isEmpty())

    migrationDriver.close()
  }
}
