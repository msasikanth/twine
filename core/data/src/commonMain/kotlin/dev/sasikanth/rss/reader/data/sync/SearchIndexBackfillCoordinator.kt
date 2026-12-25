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

package dev.sasikanth.rss.reader.data.sync

import app.cash.sqldelight.db.SqlDriver
import co.touchlab.kermit.Logger
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.data.database.BlockedWordsQueries
import dev.sasikanth.rss.reader.data.database.FeedGroupFeedQueries
import dev.sasikanth.rss.reader.data.database.PostContentQueries
import dev.sasikanth.rss.reader.data.database.PostQueries
import dev.sasikanth.rss.reader.data.database.PostSearchFTSQueries
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.data.repository.BlockedWordsEvaluator
import dev.sasikanth.rss.reader.data.utils.CURRENT_SEARCH_INDEX_VERSION
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.data.utils.formatAuthorsForSearchIndex
import dev.sasikanth.rss.reader.data.utils.resolvePostContentType
import dev.sasikanth.rss.reader.data.utils.syncPostAuthors
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class SearchIndexBackfillCoordinator(
  private val postContentQueries: PostContentQueries,
  private val postSearchFTSQueries: PostSearchFTSQueries,
  private val blockedWordsQueries: BlockedWordsQueries,
  private val postQueries: PostQueries,
  private val feedGroupFeedQueries: FeedGroupFeedQueries,
  private val widgetUpdater: WidgetUpdater,
  private val transactionRunner: TransactionRunner,
  private val sqlDriver: SqlDriver,
  private val readingTimeCalculator: ReadingTimeCalculator,
  private val dispatchersProvider: DispatchersProvider,
) {

  private val blockedWordsEvaluator =
    BlockedWordsEvaluator(
      blockedWordsQueries = blockedWordsQueries,
      postQueries = postQueries,
      postSearchFTSQueries = postSearchFTSQueries,
      feedGroupFeedQueries = feedGroupFeedQueries,
    )

  private val scope = CoroutineScope(SupervisorJob() + dispatchersProvider.io)
  private val mutex = Mutex()
  private var activeJob: Job? = null
  private var rerunRequested = false

  fun start(initialDelayMillis: Long = 0L) {
    scope.launch {
      if (initialDelayMillis > 0L) {
        delay(initialDelayMillis)
      }
      val shouldLaunch =
        mutex.withLock {
          if (activeJob?.isActive == true) {
            rerunRequested = true
            false
          } else {
            rerunRequested = false
            activeJob = launchBackfillLoop()
            true
          }
        }
      if (!shouldLaunch) return@launch
    }
  }

  private fun launchBackfillLoop(): Job {
    return scope.launch {
      while (true) {
        try {
          backfillAll()
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Logger.e(throwable = e, tag = "SearchIndexBackfill") {
            "Failed to backfill post_search index"
          }
          break
        }

        val shouldRerun =
          mutex.withLock {
            val pending = rerunRequested
            rerunRequested = false
            pending
          }
        if (!shouldRerun) break
      }
    }
  }

  suspend fun backfillAll(
    batchSize: Long = DEFAULT_BATCH_SIZE,
    interBatchDelayMs: Long = DEFAULT_INTER_BATCH_DELAY_MS,
  ): Int {
    var totalIndexed = 0
    var anyVisibilityChanged = false

    while (true) {
      val batch =
        withContext(dispatchersProvider.databaseRead) {
          postContentQueries
            .pendingSearchIndexBatch(
              targetVersion = CURRENT_SEARCH_INDEX_VERSION,
              limit = batchSize,
            )
            .executeAsList()
        }
      if (batch.isEmpty()) break

      val batchIds = batch.map { it.id }
      val mediaMetadataById =
        withContext(dispatchersProvider.databaseRead) {
          postSearchFTSQueries.postMediaMetadataByIds(batchIds).executeAsList().associateBy {
            it.id
          }
        }

      val prepared =
        withContext(dispatchersProvider.default) {
          batch.map { row ->
            val hasArticleContent = !row.articleContent.isNullOrBlank()
            val bodySource = if (hasArticleContent) row.articleContent else row.feedContent
            val body =
              readingTimeCalculator
                .extract(bodySource, stripPageChrome = hasArticleContent)
                .plainText
            val authors = formatAuthorsForSearchIndex(row.authors)
            val media = mediaMetadataById[row.id]
            val contentTypeToUpdate =
              media?.let {
                val resolved = resolvePostContentType(audioUrl = it.audioUrl, link = it.link)
                resolved.takeIf { type -> type != it.contentType }
              }
            IndexedPostContent(
              id = row.id,
              encodedAuthors = row.authors,
              authors = authors,
              body = body,
              contentTypeToUpdate = contentTypeToUpdate,
            )
          }
        }

      withContext(dispatchersProvider.databaseWrite) {
        transactionRunner.invoke {
          prepared.forEach { item ->
            postSearchFTSQueries.updateSearchContent(
              authors = item.authors,
              body = item.body,
              id = item.id,
            )
            syncPostAuthors(
              postSearchFTSQueries = postSearchFTSQueries,
              postId = item.id,
              encodedAuthors = item.encodedAuthors,
            )
            if (item.contentTypeToUpdate != null) {
              postSearchFTSQueries.updatePostContentType(
                contentType = item.contentTypeToUpdate,
                id = item.id,
              )
            }
          }
          postContentQueries.markSearchIndexed(
            version = CURRENT_SEARCH_INDEX_VERSION,
            ids = batchIds,
          )
          if (blockedWordsEvaluator.reconcileBackfilledPostIds(batchIds)) {
            anyVisibilityChanged = true
          }
        }
      }

      totalIndexed += prepared.size
      if (batch.size < batchSize) break
      if (interBatchDelayMs > 0L) {
        delay(interBatchDelayMs)
      }
    }

    if (anyVisibilityChanged) {
      widgetUpdater.updateUnreadWidget()
    }

    if (totalIndexed > 0) {
      withContext(dispatchersProvider.databaseWrite) {
        runCatching {
          sqlDriver.execute(
            null,
            "INSERT INTO post_search(post_search, rank) VALUES('merge', 16)",
            0,
          )
        }
      }
    }

    return totalIndexed
  }

  private data class IndexedPostContent(
    val id: String,
    val encodedAuthors: String?,
    val authors: String,
    val body: String,
    val contentTypeToUpdate: Long?,
  )

  companion object {
    const val DEFAULT_BATCH_SIZE = 50L
    const val DEFAULT_INTER_BATCH_DELAY_MS = 100L
  }
}
