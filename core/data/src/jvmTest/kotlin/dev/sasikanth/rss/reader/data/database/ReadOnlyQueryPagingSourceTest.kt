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

package dev.sasikanth.rss.reader.data.database

import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.paging.PagingState
import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.sasikanth.rss.reader.data.database.adapter.PostFlagsAdapter
import java.nio.file.Files
import java.util.Properties
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest

class ReadOnlyQueryPagingSourceTest {

  private fun createDatabase(driver: JdbcSqliteDriver): ReaderDatabase {
    val instantAdapter =
      object : ColumnAdapter<Instant, Long> {
        override fun decode(databaseValue: Long): Instant =
          Instant.fromEpochMilliseconds(databaseValue)

        override fun encode(value: Instant): Long = value.toEpochMilliseconds()
      }
    return ReaderDatabase(
      driver = driver,
      postAdapter =
        Post.Adapter(
          postDateAdapter = instantAdapter,
          createdAtAdapter = instantAdapter,
          updatedAtAdapter = instantAdapter,
          syncedAtAdapter = instantAdapter,
          flagsAdapter = PostFlagsAdapter,
          bookmarkUpdatedAtAdapter = instantAdapter,
        ),
      feedAdapter =
        Feed.Adapter(
          createdAtAdapter = instantAdapter,
          pinnedAtAdapter = instantAdapter,
          lastCleanUpAtAdapter = instantAdapter,
          lastUpdatedAtAdapter = instantAdapter,
          lastFetchAttemptAtAdapter = instantAdapter,
          lastSuccessfulFetchAtAdapter = instantAdapter,
          retryAfterAdapter = instantAdapter,
        ),
      feedGroupAdapter =
        FeedGroup.Adapter(
          createdAtAdapter = instantAdapter,
          updatedAtAdapter = instantAdapter,
          pinnedAtAdapter = instantAdapter,
        ),
      blockedWordAdapter = BlockedWord.Adapter(updatedAtAdapter = instantAdapter),
      userAdapter = User.Adapter(serviceTypeAdapter = EnumColumnAdapter()),
      postContentAdapter = PostContent.Adapter(createdAtAdapter = instantAdapter),
      readingHistoryAdapter =
        ReadingHistory.Adapter(readAtAdapter = instantAdapter, postDateAdapter = instantAdapter),
      savedSearchAdapter =
        SavedSearch.Adapter(
          createdAtAdapter = instantAdapter,
          updatedAtAdapter = instantAdapter,
          lastUsedAtAdapter = instantAdapter,
        ),
      postHighlightAdapter =
        PostHighlight.Adapter(
          colorAdapter = EnumColumnAdapter(),
          contentSourceAdapter = EnumColumnAdapter(),
          createdAtAdapter = instantAdapter,
          updatedAtAdapter = instantAdapter,
        ),
      postNoteAdapter =
        PostNote.Adapter(createdAtAdapter = instantAdapter, updatedAtAdapter = instantAdapter),
    )
  }

  @Test
  fun pagesThroughRowsAndInvalidatesOnTableWrite() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    val db = createDatabase(driver)
    val now = Instant.fromEpochSeconds(1_700_000_000)

    db.feedQueries.upsert(
      id = "feed-1",
      name = "Feed 1",
      icon = "",
      description = "",
      homepageLink = "https://example.com",
      link = "https://example.com/rss",
      createdAt = now,
      lastUpdatedAt = now,
      showFeedFavIcon = true,
      alwaysFetchSourceArticle = false,
      enableNotifications = false,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )

    repeat(5) { idx ->
      val ts = now + idx.minutes
      db.postQueries.upsert(
        id = "post-$idx",
        sourceId = "feed-1",
        title = "Title $idx",
        description = "Desc $idx",
        imageUrl = null,
        postDate = ts,
        createdAt = ts,
        updatedAt = ts,
        syncedAt = ts,
        link = "https://example.com/$idx",
        commentsLink = null,
        audioUrl = null,
        remoteId = null,
        isDateParsedCorrectly = 1L,
        contentType = 0L,
      )
    }

    val pagingSource =
      ReadOnlyQueryPagingSource(
        countQuery =
          db.postQueries.allPostsCount(
            isSourceIdsEmpty = true,
            sourceIds = emptyList(),
            unreadOnly = null,
            postsAfter = Instant.DISTANT_PAST,
            postsUpperBound = Instant.DISTANT_FUTURE,
            sessionPostIds = emptyList(),
          ),
        context = Dispatchers.IO,
        queryProvider = { limit, offset ->
          db.postQueries.allPostsLatest(
            postsAfter = Instant.DISTANT_PAST,
            postsUpperBound = Instant.DISTANT_FUTURE,
            isSourceIdsEmpty = true,
            sourceIds = emptyList(),
            unreadOnly = null,
            limit = limit,
            offset = offset,
            sessionPostIds = emptyList(),
            mapper = { id, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ ->
              id
            },
          )
        },
      )

    val firstPage =
      assertIs<PagingSource.LoadResult.Page<Int, String>>(
        pagingSource.load(
          PagingSource.LoadParams.Refresh(key = null, loadSize = 2, placeholdersEnabled = true)
        )
      )
    assertEquals(listOf("post-4", "post-3"), firstPage.data)
    assertEquals(null, firstPage.prevKey)
    assertEquals(2, firstPage.nextKey)
    assertEquals(0, firstPage.itemsBefore)
    assertEquals(3, firstPage.itemsAfter)

    val secondPage =
      assertIs<PagingSource.LoadResult.Page<Int, String>>(
        pagingSource.load(
          PagingSource.LoadParams.Append(key = 2, loadSize = 2, placeholdersEnabled = true)
        )
      )
    assertEquals(listOf("post-2", "post-1"), secondPage.data)
    assertEquals(2, secondPage.prevKey)
    assertEquals(4, secondPage.nextKey)
    assertEquals(2, secondPage.itemsBefore)
    assertEquals(1, secondPage.itemsAfter)

    val refreshKey =
      pagingSource.getRefreshKey(
        PagingState(
          pages = listOf(firstPage, secondPage),
          anchorPosition = 3,
          config = PagingConfig(pageSize = 2, initialLoadSize = 4),
          leadingPlaceholderCount = 0,
        )
      )
    assertEquals(1, refreshKey)

    db.postQueries.updateReadStatus(read = 1L, updatedAt = now, id = "post-4")
    assertTrue(pagingSource.invalid)

    val invalidatedLoad =
      pagingSource.load(
        PagingSource.LoadParams.Refresh(key = null, loadSize = 2, placeholdersEnabled = true)
      )
    assertIs<PagingSource.LoadResult.Invalid<Int, String>>(invalidatedLoad)

    driver.close()
  }

  @Test
  fun loadsConcurrentlyWhileWriterHoldsWalWriteLock() = runTest {
    val tempFile = Files.createTempFile("twine-wal-paging-test", ".db").toFile()
    tempFile.deleteOnExit()
    val url = "jdbc:sqlite:${tempFile.absolutePath}"
    val props = Properties().apply { put("journal_mode", "WAL") }

    val writerDriver = JdbcSqliteDriver(url, props)
    ReaderDatabase.Schema.create(writerDriver)
    val writerDb = createDatabase(writerDriver)
    val readerDriver = JdbcSqliteDriver(url, props)
    val readerDb = createDatabase(readerDriver)
    val now = Instant.fromEpochSeconds(1_700_000_000)

    writerDb.feedQueries.upsert(
      id = "feed-1",
      name = "Feed 1",
      icon = "",
      description = "",
      homepageLink = "https://example.com",
      link = "https://example.com/rss",
      createdAt = now,
      lastUpdatedAt = now,
      showFeedFavIcon = true,
      alwaysFetchSourceArticle = false,
      enableNotifications = false,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )
    writerDb.postQueries.upsert(
      id = "post-0",
      sourceId = "feed-1",
      title = "Title 0",
      description = "Desc 0",
      imageUrl = null,
      postDate = now,
      createdAt = now,
      updatedAt = now,
      syncedAt = now,
      link = "https://example.com/0",
      commentsLink = null,
      audioUrl = null,
      remoteId = null,
      isDateParsedCorrectly = 1L,
      contentType = 0L,
    )

    val writeStarted = CountDownLatch(1)
    val releaseWriter = CountDownLatch(1)
    val writerThread =
      Thread {
          writerDb.transaction {
            writerDb.postQueries.updateReadStatus(read = 1L, updatedAt = now, id = "post-0")
            writeStarted.countDown()
            releaseWriter.await(5, TimeUnit.SECONDS)
          }
        }
        .apply { start() }

    try {
      assertTrue(writeStarted.await(5, TimeUnit.SECONDS))

      val pagingSource =
        ReadOnlyQueryPagingSource(
          countQuery =
            readerDb.postQueries.allPostsCount(
              isSourceIdsEmpty = true,
              sourceIds = emptyList(),
              unreadOnly = null,
              postsAfter = Instant.DISTANT_PAST,
              postsUpperBound = Instant.DISTANT_FUTURE,
              sessionPostIds = emptyList(),
            ),
          context = Dispatchers.IO,
          queryProvider = { limit, offset ->
            readerDb.postQueries.allPostsLatest(
              postsAfter = Instant.DISTANT_PAST,
              postsUpperBound = Instant.DISTANT_FUTURE,
              isSourceIdsEmpty = true,
              sourceIds = emptyList(),
              unreadOnly = null,
              limit = limit,
              offset = offset,
              sessionPostIds = emptyList(),
              mapper = { id, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ ->
                id
              },
            )
          },
        )

      val page =
        assertIs<PagingSource.LoadResult.Page<Int, String>>(
          pagingSource.load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 10, placeholdersEnabled = true)
          )
        )
      assertEquals(listOf("post-0"), page.data)
    } finally {
      releaseWriter.countDown()
      writerThread.join(5_000)
      readerDriver.close()
      writerDriver.close()
      tempFile.delete()
    }
  }
}
