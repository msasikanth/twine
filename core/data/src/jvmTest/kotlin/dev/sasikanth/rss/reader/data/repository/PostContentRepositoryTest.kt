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
import dev.sasikanth.rss.reader.data.sync.SearchIndexBackfillCoordinator
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class PostContentRepositoryTest {

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var database: ReaderDatabase
  private lateinit var repository: PostContentRepository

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
    val transactionRunner = TransactionRunner(database)
    val readingTimeCalculator = ReadingTimeCalculator(dispatchersProvider)
    val backfillCoordinator =
      SearchIndexBackfillCoordinator(
        postContentQueries = database.postContentQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        transactionRunner = transactionRunner,
        sqlDriver = driver,
        readingTimeCalculator = readingTimeCalculator,
        dispatchersProvider = dispatchersProvider,
      )
    repository =
      PostContentRepository(
        postContentQueries = database.postContentQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        transactionRunner = transactionRunner,
        searchIndexBackfillCoordinator = backfillCoordinator,
        dispatcherProvider = dispatchersProvider,
        readingTimeCalculator = readingTimeCalculator,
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
        ),
      feedAdapter =
        Feed.Adapter(
          createdAtAdapter = dateAdapter,
          pinnedAtAdapter = dateAdapter,
          lastCleanUpAtAdapter = dateAdapter,
          lastUpdatedAtAdapter = dateAdapter,
          lastFetchAttemptAtAdapter = dateAdapter,
          lastSuccessfulFetchAtAdapter = dateAdapter,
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
  }

  @AfterTest
  fun tearDown() {
    driver.close()
  }

  @Test
  fun markFullArticleUnavailablePersistsAcrossResyncAndResetsOnSuccessOrClear() = runTest {
    val now = Instant.fromEpochMilliseconds(1_700_000_000_000L)

    repository.upsert(
      postId = "post-1",
      feedContent = "<p>Original feed content</p>",
      articleContent = null,
      createdAt = now,
    )

    repository.markFullArticleUnavailable(
      postId = "post-1",
      feedContent = "Short fallback description",
      createdAt = now,
    )

    val marked = assertNotNull(repository.postContent("post-1").first())
    assertTrue(marked.articleContentUnavailable)
    assertEquals("<p>Original feed content</p>", marked.feedContent)
    assertNull(marked.articleContent)

    repository.upsert(
      postId = "post-1",
      feedContent = "<p>Original feed content updated</p>",
      articleContent = null,
      createdAt = now,
      articleContentUnavailable = false,
    )

    val afterResync = assertNotNull(repository.postContent("post-1").first())
    assertTrue(afterResync.articleContentUnavailable)

    repository.updateFullArticleContent("post-1", "<p>Fetched after retry</p>")
    val afterRetry = assertNotNull(repository.postContent("post-1").first())
    assertFalse(afterRetry.articleContentUnavailable)
    assertEquals("<p>Fetched after retry</p>", afterRetry.articleContent)

    repository.markFullArticleUnavailable(
      postId = "post-2",
      feedContent = "Standalone summary",
      createdAt = now,
    )
    val insertedUnavailable = assertNotNull(repository.postContent("post-2").first())
    assertTrue(insertedUnavailable.articleContentUnavailable)
    assertEquals("Standalone summary", insertedUnavailable.feedContent)

    repository.clearAllArticleContent()
    val cleared = assertNotNull(repository.postContent("post-2").first())
    assertFalse(cleared.articleContentUnavailable)
  }
}
