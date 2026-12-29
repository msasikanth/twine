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

import app.cash.sqldelight.db.SqlDriver
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.data.database.AppConfigQueries
import dev.sasikanth.rss.reader.data.database.BlockedWordsQueries
import dev.sasikanth.rss.reader.data.database.FeedGroupFeedQueries
import dev.sasikanth.rss.reader.data.database.FeedGroupQueries
import dev.sasikanth.rss.reader.data.database.FeedQueries
import dev.sasikanth.rss.reader.data.database.PostAnnotationQueries
import dev.sasikanth.rss.reader.data.database.PostContentQueries
import dev.sasikanth.rss.reader.data.database.PostQueries
import dev.sasikanth.rss.reader.data.database.ReadingHistoryQueries
import dev.sasikanth.rss.reader.data.database.SavedSearchQueries
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.time.Instant
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class DatabaseMaintenanceRepository(
  private val transactionRunner: TransactionRunner,
  private val sqlDriver: SqlDriver,
  private val feedQueries: FeedQueries,
  private val postQueries: PostQueries,
  private val postContentQueries: PostContentQueries,
  private val feedGroupQueries: FeedGroupQueries,
  private val feedGroupFeedQueries: FeedGroupFeedQueries,
  private val blockedWordsQueries: BlockedWordsQueries,
  private val appConfigQueries: AppConfigQueries,
  private val readingHistoryQueries: ReadingHistoryQueries,
  private val savedSearchQueries: SavedSearchQueries,
  private val postAnnotationQueries: PostAnnotationQueries,
  private val bookmarkRepository: BookmarkRepository,
  private val widgetUpdater: WidgetUpdater,
  private val dispatchersProvider: DispatchersProvider,
) {
  suspend fun deleteAllLocalData() {
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        postQueries.deleteAll()
        postContentQueries.deleteAll()
        feedGroupFeedQueries.deleteAll()
        feedQueries.deleteAll()
        feedGroupQueries.deleteAll()
        blockedWordsQueries.deleteAll()
        readingHistoryQueries.deleteAll()
        savedSearchQueries.deleteAll()
        postAnnotationQueries.deleteAllHighlights()
        postAnnotationQueries.deleteAllNotes()
        appConfigQueries.deleteAll()
      }
    }
  }

  /** @return list of feeds from which posts are deleted from */
  suspend fun deleteReadPosts(before: Instant): List<String> {
    val results =
      withContext(dispatchersProvider.databaseWrite) {
        val deleted =
          postQueries.transactionWithResult {
            postQueries.deleteReadPosts(before = before).executeAsList()
          }
        runCatching { sqlDriver.execute(null, "PRAGMA optimize;", 0) }
        runCatching { sqlDriver.execute(null, "PRAGMA incremental_vacuum(1000);", 0) }
        deleted
      }

    widgetUpdater.updateUnreadWidget()
    return results.distinct()
  }

  suspend fun deleteReadPostsForFeedOlderThan(feedId: String, before: Instant) {
    withContext(dispatchersProvider.databaseWrite) {
      postQueries.deleteReadPostsForFeed(feedId = feedId, before = before)
    }
  }

  suspend fun optimizeDatabase() {
    withContext(dispatchersProvider.databaseWrite) {
      runCatching { sqlDriver.execute(null, "PRAGMA optimize;", 0) }
    }
  }

  suspend fun databaseStats(): DatabaseStats {
    return withContext(dispatchersProvider.databaseRead) {
      DatabaseStats(
        feedsCount = feedQueries.numberOfFeeds().executeAsOne(),
        groupsCount = feedGroupQueries.count().executeAsOne(),
        postsCount = postQueries.totalPostsCount().executeAsOne(),
        unreadPostsCount = postQueries.totalUnreadPostsCount().executeAsOne(),
        bookmarksCount = bookmarkRepository.bookmarksCount(),
        cachedArticlesCount = postContentQueries.cachedArticleContentCount().executeAsOne(),
      )
    }
  }
}

data class DatabaseStats(
  val feedsCount: Long,
  val groupsCount: Long,
  val postsCount: Long,
  val unreadPostsCount: Long,
  val bookmarksCount: Long,
  val cachedArticlesCount: Long,
)
