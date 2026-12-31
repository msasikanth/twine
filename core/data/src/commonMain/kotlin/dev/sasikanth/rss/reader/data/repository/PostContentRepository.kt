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
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.PostContent
import dev.sasikanth.rss.reader.data.database.PostContentQueries
import dev.sasikanth.rss.reader.data.database.PostSearchFTSQueries
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.data.sync.SearchIndexBackfillCoordinator
import dev.sasikanth.rss.reader.data.utils.CURRENT_SEARCH_INDEX_VERSION
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.data.utils.formatAuthorsForSearchIndex
import dev.sasikanth.rss.reader.data.utils.syncPostAuthors
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

@Inject
class PostContentRepository(
  private val postContentQueries: PostContentQueries,
  private val postSearchFTSQueries: PostSearchFTSQueries,
  private val blockedWordsEvaluator: BlockedWordsEvaluator,
  private val widgetUpdater: WidgetUpdater,
  private val transactionRunner: TransactionRunner,
  private val searchIndexBackfillCoordinator: SearchIndexBackfillCoordinator,
  private val dispatcherProvider: DispatchersProvider,
  private val readingTimeCalculator: ReadingTimeCalculator,
) {

  fun postContent(postId: String): Flow<PostContent?> {
    return postContentQueries
      .getByPostId(postId) {
        id,
        feedContent,
        articleContent,
        _,
        _,
        feedContentReadingTime,
        articleContentReadingTime,
        chaptersUrl,
        chaptersJson,
        authors,
        _,
        articleContentUnavailable ->
        PostContent(
          id = id,
          feedContent = feedContent,
          articleContent = articleContent,
          feedContentReadingTime = feedContentReadingTime?.toInt(),
          articleContentReadingTime = articleContentReadingTime?.toInt(),
          chaptersUrl = chaptersUrl,
          chaptersJson = chaptersJson,
          authors = authors,
          articleContentUnavailable = articleContentUnavailable,
        )
      }
      .asFlow()
      .mapToOneOrNull(dispatcherProvider.databaseRead)
      .catch { error ->
        Logger.e(throwable = error, tag = "PostContentError") {
          "Failed to load post content for $postId"
        }
        emit(null)
      }
  }

  suspend fun updateFullArticleContent(
    postId: String,
    articleContent: String?,
    reconcileBlockedWords: Boolean = true,
  ) {
    val extracted = readingTimeCalculator.extract(articleContent, stripPageChrome = true)
    val shouldBackfill = articleContent.isNullOrBlank()
    var didChangeVisibility = false
    withContext(dispatcherProvider.databaseWrite) {
      transactionRunner.invoke {
        postContentQueries.updateArticleContent(
          articleContent = articleContent,
          articleContentReadingTime = extracted.readingTimeMinutes.toLong(),
          resetSearchIndex = if (shouldBackfill) 1L else 0L,
          id = postId,
        )
        if (shouldBackfill) {
          postContentQueries.markSearchIndexed(version = 0L, ids = listOf(postId))
        } else {
          postSearchFTSQueries.updateSearchBody(body = extracted.plainText, id = postId)
          if (reconcileBlockedWords) {
            didChangeVisibility = blockedWordsEvaluator.reconcileBackfilledPostIds(listOf(postId))
          }
        }
      }
    }
    if (didChangeVisibility) {
      widgetUpdater.updateUnreadWidget()
    }
    if (shouldBackfill) {
      searchIndexBackfillCoordinator.start()
    }
  }

  suspend fun updateParsedArticleIndex(postId: String, markdownContent: String) {
    val extracted = readingTimeCalculator.extractFromMarkdown(markdownContent)
    if (extracted.plainText.isBlank()) return

    withContext(dispatcherProvider.databaseWrite) {
      transactionRunner.invoke {
        val existing =
          postContentQueries.searchIndexMetadataByIds(listOf(postId)).executeAsOneOrNull()
        if (existing?.hasArticleContent != true) return@invoke

        postSearchFTSQueries.updateSearchBody(body = extracted.plainText, id = postId)
        postContentQueries.updateArticleReadingTime(
          articleContentReadingTime = extracted.readingTimeMinutes.toLong(),
          id = postId,
        )
      }
    }
  }

  suspend fun markFullArticleUnavailable(postId: String, feedContent: String?, createdAt: Instant) {
    val extractedFeed = readingTimeCalculator.extract(feedContent)
    val feedLen = feedContent?.length?.toLong() ?: 0L
    withContext(dispatcherProvider.databaseWrite) {
      postContentQueries.markArticleContentUnavailable(
        id = postId,
        feedContent = feedContent,
        feedContentLen = feedLen,
        createdAt = createdAt,
        feedContentReadingTime = extractedFeed.readingTimeMinutes.toLong(),
      )
    }
  }

  suspend fun invalidateFullArticleContent(
    postId: String,
    feedContent: String?,
    createdAt: Instant,
  ) {
    val extractedFeed = readingTimeCalculator.extract(feedContent)
    val feedLen = feedContent?.length?.toLong() ?: 0L
    var shouldBackfill = false
    withContext(dispatcherProvider.databaseWrite) {
      transactionRunner.invoke {
        val existing =
          postContentQueries.searchIndexMetadataByIds(listOf(postId)).executeAsOneOrNull()
        shouldBackfill = existing?.hasArticleContent == true
        postContentQueries.invalidateArticleContent(
          id = postId,
          feedContent = feedContent,
          feedContentLen = feedLen,
          createdAt = createdAt,
          feedContentReadingTime = extractedFeed.readingTimeMinutes.toLong(),
        )
        if (shouldBackfill) {
          postContentQueries.markSearchIndexed(version = 0L, ids = listOf(postId))
        }
      }
    }
    if (shouldBackfill) {
      searchIndexBackfillCoordinator.start()
    }
  }

  suspend fun upsert(
    postId: String,
    feedContent: String?,
    articleContent: String?,
    createdAt: Instant,
    chaptersUrl: String? = null,
    chaptersJson: String? = null,
    authors: String? = null,
    articleContentUnavailable: Boolean = false,
    reconcileBlockedWords: Boolean = true,
  ) {
    val extractedFeed = readingTimeCalculator.extract(feedContent)
    val extractedArticle =
      if (articleContent != null) {
        readingTimeCalculator.extract(articleContent, stripPageChrome = true)
      } else {
        null
      }
    val indexedBody =
      extractedArticle?.plainText?.takeIf { it.isNotBlank() } ?: extractedFeed.plainText

    var didChangeVisibility = false
    withContext(dispatcherProvider.databaseWrite) {
      transactionRunner.invoke {
        val existing =
          postContentQueries.searchIndexMetadataByIds(listOf(postId)).executeAsOneOrNull()
        val effectiveEncodedAuthors = authors ?: existing?.authors
        val newFeedLen = feedContent?.length?.toLong() ?: 0L
        val existingFeedLen = existing?.feedContentLen ?: 0L
        val shouldUpdateBody =
          extractedArticle != null ||
            existing == null ||
            (!existing.hasArticleContent && newFeedLen > existingFeedLen)

        postContentQueries.upsert(
          id = postId,
          feedContent = feedContent,
          feedContentLen = newFeedLen,
          articleContent = articleContent,
          createdAt = createdAt,
          feedContentReadingTime = extractedFeed.readingTimeMinutes.toLong(),
          articleContentReadingTime = extractedArticle?.readingTimeMinutes?.toLong(),
          chaptersUrl = chaptersUrl,
          chaptersJson = chaptersJson,
          authors = authors,
          searchIndexVersion = CURRENT_SEARCH_INDEX_VERSION,
          articleContentUnavailable = articleContentUnavailable,
        )

        if (shouldUpdateBody) {
          postSearchFTSQueries.updateSearchContent(
            authors = formatAuthorsForSearchIndex(effectiveEncodedAuthors),
            body = indexedBody,
            id = postId,
          )
        } else if (authors != null && authors != existing.authors) {
          postSearchFTSQueries.updateSearchAuthors(
            authors = formatAuthorsForSearchIndex(effectiveEncodedAuthors),
            id = postId,
          )
        }
        if (existing == null || (authors != null && authors != existing.authors)) {
          syncPostAuthors(
            postSearchFTSQueries = postSearchFTSQueries,
            postId = postId,
            encodedAuthors = effectiveEncodedAuthors,
          )
        }
        postContentQueries.markSearchIndexed(
          version = CURRENT_SEARCH_INDEX_VERSION,
          ids = listOf(postId),
        )
        if (reconcileBlockedWords) {
          didChangeVisibility = blockedWordsEvaluator.reconcileBackfilledPostIds(listOf(postId))
        }
      }
    }
    if (didChangeVisibility) {
      widgetUpdater.updateUnreadWidget()
    }
  }

  suspend fun upsertChapters(postId: String, createdAt: Instant, chaptersJson: String) {
    withContext(dispatcherProvider.databaseWrite) {
      postContentQueries.upsertChapters(
        id = postId,
        createdAt = createdAt,
        chaptersJson = chaptersJson,
      )
    }
  }

  suspend fun cachedArticleContentCount(): Long {
    return withContext(dispatcherProvider.databaseRead) {
      postContentQueries.cachedArticleContentCount().executeAsOne()
    }
  }

  suspend fun postContentsByIds(ids: Collection<String>): Map<String, PostContent> {
    if (ids.isEmpty()) return emptyMap()
    return withContext(dispatcherProvider.databaseRead) {
      ids
        .distinct()
        .chunked(SQLITE_BATCH_SIZE)
        .flatMap { chunk ->
          postContentQueries
            .postContentsByIds(chunk) {
              id,
              feedContent,
              articleContent,
              _,
              _,
              feedContentReadingTime,
              articleContentReadingTime,
              chaptersUrl,
              chaptersJson,
              authors,
              _,
              articleContentUnavailable ->
              PostContent(
                id = id,
                feedContent = feedContent,
                articleContent = articleContent,
                feedContentReadingTime = feedContentReadingTime?.toInt(),
                articleContentReadingTime = articleContentReadingTime?.toInt(),
                chaptersUrl = chaptersUrl,
                chaptersJson = chaptersJson,
                authors = authors,
                articleContentUnavailable = articleContentUnavailable,
              )
            }
            .executeAsList()
        }
        .associateBy { it.id }
    }
  }

  suspend fun postContentFetchStates(ids: Collection<String>): Map<String, PostContentFetchState> {
    if (ids.isEmpty()) return emptyMap()
    return withContext(dispatcherProvider.databaseRead) {
      ids
        .distinct()
        .chunked(SQLITE_BATCH_SIZE)
        .flatMap { chunk -> postContentQueries.postContentFetchStateByIds(chunk).executeAsList() }
        .associate { row ->
          row.id to
            PostContentFetchState(
              id = row.id,
              hasArticleContent = row.hasArticleContent,
              articleContentUnavailable = row.articleContentUnavailable,
              feedContent = row.feedContent,
            )
        }
    }
  }

  suspend fun clearAllArticleContent() {
    withContext(dispatcherProvider.databaseWrite) { postContentQueries.clearArticleContent() }
    searchIndexBackfillCoordinator.start()
  }

  private companion object {
    const val SQLITE_BATCH_SIZE = 990
  }
}

data class PostContentFetchState(
  val id: String,
  val hasArticleContent: Boolean,
  val articleContentUnavailable: Boolean,
  val feedContent: String?,
)
