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

import android.util.Log
import androidx.paging.PagingSource
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.Query
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import app.cash.sqldelight.paging3.QueryPagingSource
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.PostsSortOrder
import dev.sasikanth.rss.reader.core.model.local.encodePostAuthors
import dev.sasikanth.rss.reader.data.database.adapter.PostFlagsAdapter
import dev.sasikanth.rss.reader.data.repository.BlockedWordsEvaluator
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.sync.SearchIndexBackfillCoordinator
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.requery.android.database.sqlite.RequerySQLiteOpenHelperFactory
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlin.system.measureTimeMillis
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class AndroidPagingAndSearchDeviceTest {

  private val dispatchersProvider =
    object : DispatchersProvider {
      override val main: CoroutineDispatcher = Dispatchers.Main
      override val io: CoroutineDispatcher = Dispatchers.IO
      override val default: CoroutineDispatcher = Dispatchers.Default
      override val databaseRead: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(4)
      override val databaseWrite: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)
    }

  private val dateAdapter =
    object : ColumnAdapter<Instant, Long> {
      override fun decode(databaseValue: Long): Instant =
        Instant.fromEpochMilliseconds(databaseValue)

      override fun encode(value: Instant): Long = value.toEpochMilliseconds()
    }

  private fun createWalDriver(dbName: String): AndroidSqliteDriver {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    context.deleteDatabase(dbName)
    return AndroidSqliteDriver(
      schema = ReaderDatabase.Schema,
      context = context,
      name = dbName,
      callback =
        object : AndroidSqliteDriver.Callback(ReaderDatabase.Schema) {
          override fun onConfigure(db: SupportSQLiteDatabase) {
            super.onConfigure(db)
            db.enableWriteAheadLogging()
            db.execSQL("PRAGMA synchronous = NORMAL;")
            db.execSQL("PRAGMA temp_store = MEMORY;")
            db.execSQL("PRAGMA cache_size = -16000;")
          }

          override fun onOpen(db: SupportSQLiteDatabase) {
            db.setForeignKeyConstraintsEnabled(true)
          }
        },
      factory = RequerySQLiteOpenHelperFactory(),
    )
  }

  private fun createDatabase(driver: AndroidSqliteDriver): ReaderDatabase {
    return ReaderDatabase(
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
      blockedWordAdapter = BlockedWord.Adapter(updatedAtAdapter = dateAdapter),
      userAdapter = User.Adapter(serviceTypeAdapter = EnumColumnAdapter()),
      postContentAdapter = PostContent.Adapter(createdAtAdapter = dateAdapter),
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

  @Test
  fun verifyReadOnlyPagingConcurrencyAndIndexedFtsUpdatesOnAndroid() = runBlocking {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val dbName = "test_android_perf_verification.db"
    val driver = createWalDriver(dbName)
    val db = createDatabase(driver)
    val now = Instant.fromEpochSeconds(1_700_000_000)

    try {
      val words = List(3000) { "token$it" }
      fun makeBody(seed: Int): String {
        val rng = Random(seed)
        return (0 until 260).joinToString(" ") { words[rng.nextInt(words.size)] }
      }

      val postCount = 5_000
      db.transaction {
        for (f in 0 until 50) {
          db.feedQueries.upsert(
            id = "feed-$f",
            name = "Feed $f",
            icon = "",
            description = "",
            homepageLink = "https://example.com/$f",
            link = "https://example.com/$f/rss",
            createdAt = now,
            lastUpdatedAt = now,
            showFeedFavIcon = true,
            alwaysFetchSourceArticle = false,
            enableNotifications = false,
            coverArtUrl = null,
            lastFetchAttemptAt = null,
            lastSuccessfulFetchAt = null,
          )
        }

        for (i in 0 until postCount) {
          val ts = now - i.minutes
          val postId = "post-$i"
          db.postQueries.upsert(
            id = postId,
            sourceId = "feed-${i % 50}",
            title = "Article $i",
            description = "Summary $i",
            imageUrl = if (i % 5 == 0) "https://img.example.com/$i.jpg" else null,
            postDate = ts,
            createdAt = ts,
            updatedAt = ts,
            syncedAt = ts,
            link = "https://example.com/p/$i",
            commentsLink = null,
            audioUrl = null,
            remoteId = null,
            isDateParsedCorrectly = 1L,
            contentType = 0L,
          )
          val body = makeBody(i)
          db.postContentQueries.upsert(
            id = postId,
            feedContent = "<p>$body</p>",
            feedContentLen = body.length.toLong(),
            articleContent = null,
            createdAt = ts,
            feedContentReadingTime = 2L,
            articleContentReadingTime = null,
            chaptersUrl = null,
            chaptersJson = null,
            authors = encodePostAuthors(listOf("Author ${i % 50}")),
            searchIndexVersion = 0L,
            articleContentUnavailable = false,
          )
        }
      }

      // 1. Backfill via SearchIndexBackfillCoordinator and verify 0 post/postContent invalidations
      var postInvalidations = 0
      var postContentInvalidations = 0
      val postQuery = db.postQueries.countPostsForFeed("feed-0")
      val contentQuery = db.postContentQueries.getByPostId("post-0")
      val postListener = Query.Listener { postInvalidations++ }
      val contentListener = Query.Listener { postContentInvalidations++ }
      postQuery.addListener(postListener)
      contentQuery.addListener(contentListener)

      val blockedWordsEvaluator =
        BlockedWordsEvaluator(
          blockedWordsQueries = db.blockedWordsQueries,
          postQueries = db.postQueries,
          postSearchFTSQueries = db.postSearchFTSQueries,
          feedGroupFeedQueries = db.feedGroupFeedQueries,
        )
      val coordinator =
        SearchIndexBackfillCoordinator(
          postContentQueries = db.postContentQueries,
          postSearchFTSQueries = db.postSearchFTSQueries,
          blockedWordsEvaluator = blockedWordsEvaluator,
          widgetUpdater =
            object : WidgetUpdater {
              override fun updateUnreadWidget() = Unit
            },
          transactionRunner = TransactionRunner(db),
          sqlDriver = driver,
          readingTimeCalculator = ReadingTimeCalculator(dispatchersProvider),
          dispatchersProvider = dispatchersProvider,
        )

      val backfillMs = measureTimeMillis {
        val indexed = coordinator.backfillAll(batchSize = 50L, interBatchDelayMs = 0L)
        assertEquals(postCount, indexed)
      }
      postQuery.removeListener(postListener)
      contentQuery.removeListener(contentListener)

      assertEquals(0, postInvalidations)
      assertEquals(0, postContentInvalidations)

      // 2. Compare 50-post FTS5 update batch on populated 5k-post Android DB:
      //    BEFORE (unindexed WHERE id = ?) vs AFTER (indexed postSearchRow rowid lookup)
      val batchBodies = List(50) { idx -> makeBody(100_000 + idx) }
      val beforeFtsBatchMs = measureTimeMillis {
        db.transaction {
          for (i in 0 until 50) {
            driver.execute(
              identifier = null,
              sql = "UPDATE post_search SET authors = ?, body = ? WHERE id = ?",
              parameters = 3,
              binders = {
                bindString(0, "Author Updated")
                bindString(1, batchBodies[i])
                bindString(2, "post-${i * 100}")
              },
            )
          }
        }
      }

      val afterFtsBatchMs = measureTimeMillis {
        db.transaction {
          for (i in 0 until 50) {
            db.postSearchFTSQueries.updateSearchContent(
              authors = "Author Updated",
              body = batchBodies[i],
              id = "post-${i * 100}",
            )
          }
        }
      }

      // 3. Compare nonFeaturedPosts paging load latency while an active 500ms WAL write lock is
      // held:
      //    BEFORE (SQLDelight QueryPagingSource using transacter) vs AFTER
      // (ReadOnlyQueryPagingSource)
      val groupFeedIds = (0 until 10).map { "feed-$it" }
      val postRepository =
        PostRepository(
          postQueries = db.postQueries,
          postSearchFTSQueries = db.postSearchFTSQueries,
          readingHistoryQueries = db.readingHistoryQueries,
          transactionRunner = TransactionRunner(db),
          widgetUpdater =
            object : WidgetUpdater {
              override fun updateUnreadWidget() = Unit
            },
          dispatchersProvider = dispatchersProvider,
        )

      fun measureLoadDuringWriteHold(
        label: String,
        loadBlock: suspend () -> PagingSource.LoadResult<Int, *>,
      ): Long {
        val txStarted = CountDownLatch(1)
        val writerThread =
          Thread {
              db.transaction {
                db.postSearchFTSQueries.updateSearchAuthors(
                  authors = "Lock Holder",
                  id = "post-4999",
                )
                txStarted.countDown()
                Thread.sleep(500)
              }
            }
            .apply { start() }
        assertTrue(txStarted.await(5, TimeUnit.SECONDS))
        val elapsedMs = measureTimeMillis {
          val result = runBlocking { loadBlock() }
          assertIs<PagingSource.LoadResult.Page<Int, *>>(result)
          assertTrue(result.data.isNotEmpty())
        }
        writerThread.join(5_000)
        Log.i("TwinePerfTest", "$label load during 500ms write tx: ${elapsedMs}ms")
        return elapsedMs
      }

      val beforePagingMs =
        measureLoadDuringWriteHold("BEFORE_QueryPagingSource") {
          QueryPagingSource(
              countQuery =
                db.postQueries.nonFeaturedPostsCount(
                  featuredPostsAfter = Instant.DISTANT_PAST,
                  postsAfter = Instant.DISTANT_PAST,
                  postsUpperBound = Instant.DISTANT_FUTURE,
                  isSourceIdsEmpty = false,
                  sourceIds = groupFeedIds,
                  unreadOnly = null,
                  numberOfFeaturedPosts = 6L,
                  postsSortOrder = PostsSortOrder.Latest.name,
                  sessionPostIds = emptyList(),
                ),
              transacter = db.postQueries,
              context = dispatchersProvider.databaseRead,
              queryProvider = { limit, offset ->
                db.postQueries.nonFeaturedPostsLatest(
                  featuredPostsAfter = Instant.DISTANT_PAST,
                  postsAfter = Instant.DISTANT_PAST,
                  postsUpperBound = Instant.DISTANT_FUTURE,
                  isSourceIdsEmpty = false,
                  sourceIds = groupFeedIds,
                  unreadOnly = null,
                  numberOfFeaturedPosts = 6L,
                  limit = limit,
                  offset = offset,
                  sessionPostIds = emptyList(),
                  mapper = { id, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _
                    ->
                    id
                  },
                )
              },
            )
            .load(
              PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = true)
            )
        }

      val afterPagingMs =
        measureLoadDuringWriteHold("AFTER_ReadOnlyQueryPagingSource") {
          postRepository
            .nonFeaturedPosts(
              activeSourceIds = groupFeedIds,
              postsSortOrder = PostsSortOrder.Latest,
              unreadOnly = null,
            )
            .load(
              PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = true)
            )
        }

      Log.i(
        "TwinePerfTest",
        "RESULTS_SUMMARY: backfill5kMs=$backfillMs postInvalidations=$postInvalidations contentInvalidations=$postContentInvalidations beforeFtsBatch50Ms=$beforeFtsBatchMs afterFtsBatch50Ms=$afterFtsBatchMs beforePagingDuringWriteMs=$beforePagingMs afterPagingDuringWriteMs=$afterPagingMs",
      )

      assertTrue(
        afterFtsBatchMs < beforeFtsBatchMs,
        "Expected indexed FTS batch ($afterFtsBatchMs ms) to be faster than full-scan ($beforeFtsBatchMs ms)",
      )
      assertTrue(
        beforePagingMs >= 400L,
        "Expected baseline QueryPagingSource ($beforePagingMs ms) to block on 500ms write lock",
      )
      assertTrue(
        afterPagingMs < 200L,
        "Expected ReadOnlyQueryPagingSource ($afterPagingMs ms) to complete without waiting for 500ms write lock",
      )
    } finally {
      driver.close()
      context.deleteDatabase(dbName)
    }
  }
}
