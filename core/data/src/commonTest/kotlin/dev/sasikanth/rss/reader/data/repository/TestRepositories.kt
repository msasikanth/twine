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
import app.cash.sqldelight.db.SqlDriver
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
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
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher

private val testDateAdapter =
  object : ColumnAdapter<Instant, Long> {
    override fun decode(databaseValue: Long): Instant = Instant.fromEpochMilliseconds(databaseValue)

    override fun encode(value: Instant): Long = value.toEpochMilliseconds()
  }

object NoopWidgetUpdater : WidgetUpdater {

  override fun updateUnreadWidget() {
    // no-op
  }
}

@OptIn(ExperimentalCoroutinesApi::class)
fun testDispatchersProvider(
  dispatcher: CoroutineDispatcher = UnconfinedTestDispatcher()
): DispatchersProvider =
  object : DispatchersProvider {
    override val main: CoroutineDispatcher = dispatcher
    override val io: CoroutineDispatcher = dispatcher
    override val default: CoroutineDispatcher = dispatcher
    override val databaseRead: CoroutineDispatcher = dispatcher
    override val databaseWrite: CoroutineDispatcher = dispatcher
  }

fun createTestDatabase(driver: SqlDriver): ReaderDatabase {
  return ReaderDatabase(
    driver = driver,
    postAdapter =
      Post.Adapter(
        postDateAdapter = testDateAdapter,
        createdAtAdapter = testDateAdapter,
        updatedAtAdapter = testDateAdapter,
        syncedAtAdapter = testDateAdapter,
        flagsAdapter = PostFlagsAdapter,
        bookmarkUpdatedAtAdapter = testDateAdapter,
      ),
    feedAdapter =
      Feed.Adapter(
        createdAtAdapter = testDateAdapter,
        pinnedAtAdapter = testDateAdapter,
        lastCleanUpAtAdapter = testDateAdapter,
        lastUpdatedAtAdapter = testDateAdapter,
        lastFetchAttemptAtAdapter = testDateAdapter,
        lastSuccessfulFetchAtAdapter = testDateAdapter,
        retryAfterAdapter = testDateAdapter,
      ),
    feedGroupAdapter =
      FeedGroup.Adapter(
        createdAtAdapter = testDateAdapter,
        updatedAtAdapter = testDateAdapter,
        pinnedAtAdapter = testDateAdapter,
      ),
    postContentAdapter = PostContent.Adapter(createdAtAdapter = testDateAdapter),
    blockedWordAdapter = BlockedWord.Adapter(updatedAtAdapter = testDateAdapter),
    userAdapter = User.Adapter(serviceTypeAdapter = EnumColumnAdapter()),
    readingHistoryAdapter =
      ReadingHistory.Adapter(readAtAdapter = testDateAdapter, postDateAdapter = testDateAdapter),
    savedSearchAdapter =
      SavedSearch.Adapter(
        createdAtAdapter = testDateAdapter,
        updatedAtAdapter = testDateAdapter,
        lastUsedAtAdapter = testDateAdapter,
      ),
    postHighlightAdapter =
      PostHighlight.Adapter(
        colorAdapter = EnumColumnAdapter(),
        contentSourceAdapter = EnumColumnAdapter(),
        createdAtAdapter = testDateAdapter,
        updatedAtAdapter = testDateAdapter,
      ),
    postNoteAdapter =
      PostNote.Adapter(createdAtAdapter = testDateAdapter, updatedAtAdapter = testDateAdapter),
  )
}

class TestRepositories(
  driver: SqlDriver,
  val database: ReaderDatabase = createTestDatabase(driver),
  val dispatchersProvider: DispatchersProvider = testDispatchersProvider(),
  widgetUpdater: WidgetUpdater = NoopWidgetUpdater,
  blockedWordsWidgetUpdater: WidgetUpdater = widgetUpdater,
) {
  val transactionRunner: TransactionRunner = TransactionRunner(database)
  val readingTimeCalculator: ReadingTimeCalculator = ReadingTimeCalculator(dispatchersProvider)
  val blockedWordsEvaluator: BlockedWordsEvaluator =
    BlockedWordsEvaluator(
      blockedWordsQueries = database.blockedWordsQueries,
      postQueries = database.postQueries,
      postSearchFTSQueries = database.postSearchFTSQueries,
      feedGroupFeedQueries = database.feedGroupFeedQueries,
    )

  val bookmarkRepository: BookmarkRepository =
    BookmarkRepository(
      bookmarkQueries = database.bookmarkQueries,
      postQueries = database.postQueries,
      transactionRunner = transactionRunner,
      widgetUpdater = widgetUpdater,
      dispatchersProvider = dispatchersProvider,
    )

  val readingHistoryRepository: ReadingHistoryRepository =
    ReadingHistoryRepository(
      readingHistoryQueries = database.readingHistoryQueries,
      dispatchersProvider = dispatchersProvider,
    )

  val feedGroupRepository: FeedGroupRepository =
    FeedGroupRepository(
      feedGroupQueries = database.feedGroupQueries,
      feedGroupFeedQueries = database.feedGroupFeedQueries,
      feedQueries = database.feedQueries,
      sourceQueries = database.sourceQueries,
      transactionRunner = transactionRunner,
      blockedWordsEvaluator = blockedWordsEvaluator,
      widgetUpdater = widgetUpdater,
      dispatchersProvider = dispatchersProvider,
    )

  val sourceRepository: SourceRepository =
    SourceRepository(
      sourceQueries = database.sourceQueries,
      feedQueries = database.feedQueries,
      postQueries = database.postQueries,
      feedGroupQueries = database.feedGroupQueries,
      feedGroupFeedQueries = database.feedGroupFeedQueries,
      readingHistoryQueries = database.readingHistoryQueries,
      transactionRunner = transactionRunner,
      blockedWordsEvaluator = blockedWordsEvaluator,
      widgetUpdater = widgetUpdater,
      dispatchersProvider = dispatchersProvider,
    )

  val postRepository: PostRepository =
    PostRepository(
      postQueries = database.postQueries,
      postSearchFTSQueries = database.postSearchFTSQueries,
      readingHistoryQueries = database.readingHistoryQueries,
      transactionRunner = transactionRunner,
      widgetUpdater = widgetUpdater,
      dispatchersProvider = dispatchersProvider,
    )

  val feedRepository: FeedRepository =
    FeedRepository(
      feedQueries = database.feedQueries,
      feedSearchFTSQueries = database.feedSearchFTSQueries,
      postQueries = database.postQueries,
      postContentQueries = database.postContentQueries,
      postSearchFTSQueries = database.postSearchFTSQueries,
      transactionRunner = transactionRunner,
      readingTimeCalculator = readingTimeCalculator,
      blockedWordsEvaluator = blockedWordsEvaluator,
      widgetUpdater = widgetUpdater,
      dispatchersProvider = dispatchersProvider,
    )

  val syncRepository: SyncRepository =
    SyncRepository(
      feedQueries = database.feedQueries,
      postQueries = database.postQueries,
      blockedWordsEvaluator = blockedWordsEvaluator,
      transactionRunner = transactionRunner,
      widgetUpdater = widgetUpdater,
      dispatchersProvider = dispatchersProvider,
    )

  val databaseMaintenanceRepository: DatabaseMaintenanceRepository =
    DatabaseMaintenanceRepository(
      transactionRunner = transactionRunner,
      sqlDriver = driver,
      feedQueries = database.feedQueries,
      postQueries = database.postQueries,
      postContentQueries = database.postContentQueries,
      feedGroupQueries = database.feedGroupQueries,
      feedGroupFeedQueries = database.feedGroupFeedQueries,
      blockedWordsQueries = database.blockedWordsQueries,
      appConfigQueries = database.appConfigQueries,
      readingHistoryQueries = database.readingHistoryQueries,
      savedSearchQueries = database.savedSearchQueries,
      postAnnotationQueries = database.postAnnotationQueries,
      bookmarkRepository = bookmarkRepository,
      widgetUpdater = widgetUpdater,
      dispatchersProvider = dispatchersProvider,
    )

  val blockedWordsRepository: BlockedWordsRepository =
    BlockedWordsRepository(
      transactionRunner = transactionRunner,
      blockedWordsQueries = database.blockedWordsQueries,
      feedGroupFeedQueries = database.feedGroupFeedQueries,
      blockedWordsEvaluator = blockedWordsEvaluator,
      widgetUpdater = blockedWordsWidgetUpdater,
      dispatchersProvider = dispatchersProvider,
    )
}
