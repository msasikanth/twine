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

import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.encodePostAuthors
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.model.remote.PostPayload
import dev.sasikanth.rss.reader.data.database.FeedQueries
import dev.sasikanth.rss.reader.data.database.PostContentQueries
import dev.sasikanth.rss.reader.data.database.PostQueries
import dev.sasikanth.rss.reader.data.database.PostSearchFTSQueries
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.data.utils.CURRENT_SEARCH_INDEX_VERSION
import dev.sasikanth.rss.reader.data.utils.PostIdentityResolver
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.data.utils.formatAuthorsForSearchIndex
import dev.sasikanth.rss.reader.data.utils.resolvePostContentType
import dev.sasikanth.rss.reader.data.utils.syncPostAuthors
import dev.sasikanth.rss.reader.data.utils.websiteHostOf
import dev.sasikanth.rss.reader.util.DispatchersProvider
import dev.sasikanth.rss.reader.util.nameBasedUuidOf
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.chunked
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

internal class FeedPostIngestionStore(
  private val transactionRunner: TransactionRunner,
  private val feedQueries: FeedQueries,
  private val postQueries: PostQueries,
  private val postContentQueries: PostContentQueries,
  private val postSearchFTSQueries: PostSearchFTSQueries,
  private val readingTimeCalculator: ReadingTimeCalculator,
  private val blockedWordsEvaluator: BlockedWordsEvaluator,
  private val widgetUpdater: WidgetUpdater,
  private val dispatchersProvider: DispatchersProvider,
) {
  private companion object {
    private const val POST_UPSERT_BATCH_SIZE = 200
    private const val SQLITE_BATCH_SIZE = 990
    private val chaptersJsonSerializer = Json {
      ignoreUnknownKeys = true
      encodeDefaults = false
    }
  }

  @OptIn(ExperimentalCoroutinesApi::class)
  suspend fun upsertFeedWithPosts(
    feedPayload: FeedPayload,
    feedId: String? = null,
    title: String? = null,
    feedLastCleanUpAt: Instant? = null,
    alwaysFetchSourceArticle: Boolean = false,
    showWebsiteFavIcon: Boolean = true,
    enableNotifications: Boolean = true,
    updateFeed: Boolean = true,
    updateWidgets: Boolean = true,
    fetchedAt: Instant? = Clock.System.now(),
  ): String {
    val finalFeedId = feedId ?: nameBasedUuidOf(feedPayload.link).toString()

    if (updateFeed) {
      val name = if (title.isNullOrBlank()) feedPayload.name else title
      val now = Clock.System.now()
      withContext(dispatchersProvider.databaseWrite) {
        feedQueries.upsert(
          id = finalFeedId,
          name = name,
          icon = feedPayload.icon,
          description = feedPayload.description,
          homepageLink = feedPayload.homepageLink,
          link = feedPayload.link,
          showFeedFavIcon = showWebsiteFavIcon,
          alwaysFetchSourceArticle = alwaysFetchSourceArticle,
          createdAt = now,
          lastUpdatedAt = now,
          enableNotifications = enableNotifications,
          coverArtUrl = feedPayload.coverArtUrl,
          lastFetchAttemptAt = fetchedAt,
          lastSuccessfulFetchAt = fetchedAt,
        )
        feedQueries.updateWebsiteHost(
          websiteHost = websiteHostOf(feedPayload.homepageLink),
          id = finalFeedId,
          homepageLink = feedPayload.homepageLink,
        )
      }
    }

    val feedLastCleanUpAtEpochMilli =
      feedLastCleanUpAt?.toEpochMilliseconds() ?: Instant.DISTANT_PAST.toEpochMilliseconds()

    feedPayload.posts
      .filter { it.date >= feedLastCleanUpAtEpochMilli }
      .flowOn(dispatchersProvider.default)
      .chunked(POST_UPSERT_BATCH_SIZE)
      .collect { batch -> upsertPostsBatch(batch, finalFeedId, feedPayload.link) }

    if (updateWidgets) {
      widgetUpdater.updateUnreadWidget()
    }
    return finalFeedId
  }

  private suspend fun upsertPostsBatch(posts: List<PostPayload>, feedId: String, feedLink: String) {
    val now = Clock.System.now()
    val normalizedPosts =
      posts.map { payload ->
        val cappedDescription = PostPayload.truncatePreviewDescription(payload.description)
        if (cappedDescription === payload.description) {
          payload
        } else {
          payload.copy(
            description = cappedDescription,
            rawContent = payload.rawContent ?: payload.description,
          )
        }
      }
    val resolvedIds = PostIdentityResolver.resolveIds(feedLink, normalizedPosts)
    val distinctPostIds = resolvedIds.distinct()

    val (existingPostsById, existingContentById) =
      withContext(dispatchersProvider.databaseRead) {
        val existingPosts =
          distinctPostIds
            .chunked(SQLITE_BATCH_SIZE)
            .flatMap { idsChunk ->
              postQueries.existingPostsForSync(sourceId = feedId, ids = idsChunk).executeAsList()
            }
            .associateBy { it.id }
        val existingContents =
          distinctPostIds
            .chunked(SQLITE_BATCH_SIZE)
            .flatMap { idsChunk ->
              postContentQueries.postContentFetchStateByIds(idsChunk).executeAsList()
            }
            .associateBy { it.id }
        existingPosts to existingContents
      }

    val changedIndices = mutableListOf<Int>()
    normalizedPosts.forEachIndexed { idx, payload ->
      val postId = resolvedIds[idx]
      val existingPost = existingPostsById[postId]
      val existingContent = existingContentById[postId]
      val encodedAuthors = encodePostAuthors(payload.authors)
      val encodedChaptersJson =
        payload.chapters
          .takeIf { it.isNotEmpty() }
          ?.let { chaptersJsonSerializer.encodeToString(it) }
      val isUnchanged =
        existingPost != null &&
          existingPost.title == payload.title &&
          existingPost.description == payload.description &&
          existingPost.imageUrl == payload.imageUrl &&
          existingPost.audioUrl == payload.audioUrl &&
          (payload.audioDuration <= 0L || existingPost.audioDuration == payload.audioDuration) &&
          (payload.commentsLink == null || existingPost.commentsLink == payload.commentsLink) &&
          (payload.remoteId == null || existingPost.remoteId == payload.remoteId) &&
          (!payload.isDateParsedCorrectly ||
            existingPost.postDate.toEpochMilliseconds() >= payload.date) &&
          existingContent != null &&
          existingContent.feedContent == payload.rawContent &&
          (encodedAuthors == null || existingContent.authors == encodedAuthors) &&
          (payload.chaptersUrl == null || existingContent.chaptersUrl == payload.chaptersUrl) &&
          (encodedChaptersJson == null || existingContent.chaptersJson == encodedChaptersJson) &&
          (payload.fullContent == null || existingContent.hasArticleContent) &&
          (!payload.fullContentUnavailable ||
            existingContent.hasArticleContent ||
            existingContent.articleContentUnavailable)
      if (!isUnchanged) {
        changedIndices.add(idx)
      }
    }

    if (changedIndices.isEmpty()) return

    val preparedPosts =
      withContext(dispatchersProvider.default) {
        changedIndices
          .map { idx ->
            async {
              val postPayload = normalizedPosts[idx]
              val postId = resolvedIds[idx]
              val extractedFeed = readingTimeCalculator.extract(postPayload.rawContent)
              val extractedArticle =
                if (postPayload.fullContent != null) {
                  readingTimeCalculator.extract(postPayload.fullContent, stripPageChrome = true)
                } else {
                  null
                }

              PreparedPostUpsert(
                postId = postId,
                postPayload = postPayload,
                rawContentPlainText = extractedFeed.plainText,
                htmlContentPlainText = extractedArticle?.plainText,
                rawContentReadingTime = extractedFeed.readingTimeMinutes,
                htmlContentReadingTime = extractedArticle?.readingTimeMinutes,
              )
            }
          }
          .awaitAll()
      }

    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val changedPostIds = preparedPosts.map { it.postId }.distinct()
        val existingContentMetadata =
          changedPostIds
            .chunked(SQLITE_BATCH_SIZE)
            .flatMap { idsChunk ->
              postContentQueries.searchIndexMetadataByIds(idsChunk).executeAsList()
            }
            .associateBy { it.id }
        val existingTextById =
          changedPostIds
            .chunked(SQLITE_BATCH_SIZE)
            .flatMap { idsChunk ->
              postQueries.postTextForFeedByIds(sourceId = feedId, ids = idsChunk).executeAsList()
            }
            .associateBy { it.id }
        val postIdsNeedingReconciliation = mutableSetOf<String>()

        preparedPosts.forEach { prepared ->
          val postPayload = prepared.postPayload
          val existingPost = existingTextById[prepared.postId]
          val postTextChanged =
            existingPost == null ||
              existingPost.title != postPayload.title ||
              existingPost.description != postPayload.description

          postQueries.upsertFeedPost(
            id = prepared.postId,
            sourceId = feedId,
            title = postPayload.title,
            description = postPayload.description,
            imageUrl = postPayload.imageUrl,
            audioUrl = postPayload.audioUrl,
            audioDuration = postPayload.audioDuration,
            postDate = Instant.fromEpochMilliseconds(postPayload.date),
            createdAt = now,
            updatedAt = now,
            syncedAt = now,
            link = postPayload.link,
            commentsLink = postPayload.commentsLink,
            flags = emptySet(),
            isDateParsedCorrectly = if (postPayload.isDateParsedCorrectly) 1 else 0,
            remoteId = postPayload.remoteId,
            contentType =
              resolvePostContentType(audioUrl = postPayload.audioUrl, link = postPayload.link),
          )

          val encodedChaptersJson =
            postPayload.chapters
              .takeIf { it.isNotEmpty() }
              ?.let { chaptersJsonSerializer.encodeToString(it) }

          val encodedAuthors = encodePostAuthors(postPayload.authors)
          val newFeedLen = postPayload.rawContent.orEmpty().length.toLong()
          val existing = existingContentMetadata[prepared.postId]
          val effectiveEncodedAuthors = encodedAuthors ?: existing?.authors
          val existingFeedLen = existing?.feedContentLen ?: 0L
          val shouldUpdateBody =
            prepared.htmlContentPlainText != null ||
              existing == null ||
              (!existing.hasArticleContent && newFeedLen > existingFeedLen)
          val authorsChanged =
            existing == null || (encodedAuthors != null && encodedAuthors != existing.authors)
          val indexedBody =
            prepared.htmlContentPlainText?.takeIf { it.isNotBlank() }
              ?: prepared.rawContentPlainText

          postContentQueries.upsert(
            id = prepared.postId,
            feedContent = postPayload.rawContent,
            feedContentLen = newFeedLen,
            articleContent = postPayload.fullContent,
            createdAt = now,
            feedContentReadingTime = prepared.rawContentReadingTime.toLong(),
            articleContentReadingTime = prepared.htmlContentReadingTime?.toLong(),
            chaptersUrl = postPayload.chaptersUrl,
            chaptersJson = encodedChaptersJson,
            authors = encodedAuthors,
            searchIndexVersion = CURRENT_SEARCH_INDEX_VERSION,
            articleContentUnavailable = postPayload.fullContentUnavailable,
          )

          if (shouldUpdateBody) {
            postSearchFTSQueries.updateSearchContent(
              authors = formatAuthorsForSearchIndex(effectiveEncodedAuthors),
              body = indexedBody,
              id = prepared.postId,
            )
          } else if (encodedAuthors != null && encodedAuthors != existing.authors) {
            postSearchFTSQueries.updateSearchAuthors(
              authors = formatAuthorsForSearchIndex(effectiveEncodedAuthors),
              id = prepared.postId,
            )
          }
          if (authorsChanged) {
            syncPostAuthors(
              postSearchFTSQueries = postSearchFTSQueries,
              postId = prepared.postId,
              encodedAuthors = effectiveEncodedAuthors,
            )
          }
          if (postTextChanged || shouldUpdateBody || authorsChanged) {
            postIdsNeedingReconciliation.add(prepared.postId)
          }
        }

        changedPostIds.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
          postContentQueries.markSearchIndexed(version = CURRENT_SEARCH_INDEX_VERSION, ids = chunk)
        }
        if (postIdsNeedingReconciliation.isNotEmpty()) {
          blockedWordsEvaluator.reconcilePostIds(postIdsNeedingReconciliation)
        }
      }
    }
  }
}

private data class PreparedPostUpsert(
  val postId: String,
  val postPayload: PostPayload,
  val rawContentPlainText: String,
  val htmlContentPlainText: String?,
  val rawContentReadingTime: Int,
  val htmlContentReadingTime: Int?,
)
