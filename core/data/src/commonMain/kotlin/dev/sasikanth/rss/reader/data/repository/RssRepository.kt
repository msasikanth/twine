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

import androidx.paging.PagingSource
import androidx.paging.PagingState
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOne
import app.cash.sqldelight.db.SqlDriver
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.FeedHealthItem
import dev.sasikanth.rss.reader.core.model.local.Post
import dev.sasikanth.rss.reader.core.model.local.PostFlag
import dev.sasikanth.rss.reader.core.model.local.PostsSortOrder
import dev.sasikanth.rss.reader.core.model.local.ReadingProgressSummary
import dev.sasikanth.rss.reader.core.model.local.ReadingStatistics
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.SearchAuthor
import dev.sasikanth.rss.reader.core.model.local.SearchFilters
import dev.sasikanth.rss.reader.core.model.local.SearchReadStatus
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.core.model.local.SourceType
import dev.sasikanth.rss.reader.core.model.local.StatisticsPeriod
import dev.sasikanth.rss.reader.core.model.local.UnreadSinceLastSync
import dev.sasikanth.rss.reader.core.model.local.UnreadSinceLastSyncPerFeed
import dev.sasikanth.rss.reader.core.model.local.encodePostAuthors
import dev.sasikanth.rss.reader.core.model.local.resolveBounds
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.model.remote.PostPayload
import dev.sasikanth.rss.reader.data.database.AppConfigQueries
import dev.sasikanth.rss.reader.data.database.BlockedWordsQueries
import dev.sasikanth.rss.reader.data.database.FeedGroupFeedQueries
import dev.sasikanth.rss.reader.data.database.FeedGroupQueries
import dev.sasikanth.rss.reader.data.database.FeedQueries
import dev.sasikanth.rss.reader.data.database.PostAnnotationQueries
import dev.sasikanth.rss.reader.data.database.PostContentQueries
import dev.sasikanth.rss.reader.data.database.PostQueries
import dev.sasikanth.rss.reader.data.database.PostSearchFTSQueries
import dev.sasikanth.rss.reader.data.database.ReadOnlyQueryPagingSource
import dev.sasikanth.rss.reader.data.database.ReadingHistoryQueries
import dev.sasikanth.rss.reader.data.database.SavedSearchQueries
import dev.sasikanth.rss.reader.data.database.SourceQueries
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.data.sync.ReadPostSyncEntity
import dev.sasikanth.rss.reader.data.utils.CURRENT_SEARCH_INDEX_VERSION
import dev.sasikanth.rss.reader.data.utils.Constants
import dev.sasikanth.rss.reader.data.utils.PostIdentityResolver
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.data.utils.formatAuthorsForSearchIndex
import dev.sasikanth.rss.reader.data.utils.mapToFeedShowFavIconSettings
import dev.sasikanth.rss.reader.data.utils.resolvePostContentType
import dev.sasikanth.rss.reader.data.utils.resolveSearchSnippet
import dev.sasikanth.rss.reader.data.utils.sanitizeSearchQuery
import dev.sasikanth.rss.reader.data.utils.syncPostAuthors
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import dev.sasikanth.rss.reader.util.nameBasedUuidOf
import dev.sasikanth.rss.reader.util.splitAndTrim
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.chunked
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class RssRepository(
  private val transactionRunner: TransactionRunner,
  private val sqlDriver: SqlDriver,
  private val feedQueries: FeedQueries,
  private val postQueries: PostQueries,
  private val postContentQueries: PostContentQueries,
  private val postSearchFTSQueries: PostSearchFTSQueries,
  private val feedGroupQueries: FeedGroupQueries,
  private val feedGroupFeedQueries: FeedGroupFeedQueries,
  private val sourceQueries: SourceQueries,
  private val blockedWordsQueries: BlockedWordsQueries,
  private val appConfigQueries: AppConfigQueries,
  private val readingHistoryQueries: ReadingHistoryQueries,
  private val savedSearchQueries: SavedSearchQueries,
  private val postAnnotationQueries: PostAnnotationQueries,
  private val readingTimeCalculator: ReadingTimeCalculator,
  private val widgetUpdater: WidgetUpdater,
  private val dispatchersProvider: DispatchersProvider,
  private val bookmarkRepository: BookmarkRepository,
  private val readingHistoryRepository: ReadingHistoryRepository,
  private val feedGroupRepository: FeedGroupRepository,
  private val sourceRepository: SourceRepository,
  private val postRepository: PostRepository,
  private val feedRepository: FeedRepository,
  private val syncRepository: SyncRepository,
) {
  private val blockedWordsEvaluator =
    BlockedWordsEvaluator(
      blockedWordsQueries = blockedWordsQueries,
      postQueries = postQueries,
      postSearchFTSQueries = postSearchFTSQueries,
      feedGroupFeedQueries = feedGroupFeedQueries,
    )

  private companion object {
    private const val POST_UPSERT_BATCH_SIZE = 200
    private const val SQLITE_BATCH_SIZE = 990
    private val chaptersJsonSerializer = Json {
      ignoreUnknownKeys = true
      encodeDefaults = false
    }
  }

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

  suspend fun feed(feedId: String): Feed? {
    return feedRepository.feed(feedId)
  }

  suspend fun postsCountForFeed(feedId: String): Long {
    return postRepository.postsCountForFeed(feedId)
  }

  suspend fun allPostsCount(
    activeSourceIds: List<String>,
    unreadOnly: Boolean? = null,
    after: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    sessionPostIds: List<String> = emptyList(),
  ): Long? {
    return postRepository.allPostsCount(
      activeSourceIds,
      unreadOnly,
      after,
      postsUpperBound,
      sessionPostIds,
    )
  }

  fun allPosts(
    activeSourceIds: List<String>,
    postsSortOrder: PostsSortOrder,
    unreadOnly: Boolean? = null,
    after: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    sessionPostIds: List<String> = emptyList(),
  ): PagingSource<Int, ResolvedPost> {
    return postRepository.allPosts(
      activeSourceIds,
      postsSortOrder,
      unreadOnly,
      after,
      postsUpperBound,
      sessionPostIds,
    )
  }

  fun featuredPosts(
    activeSourceIds: List<String>,
    postsSortOrder: PostsSortOrder,
    unreadOnly: Boolean? = null,
    after: Instant = Instant.DISTANT_PAST,
    featuredPostsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    limit: Long = Constants.NUMBER_OF_FEATURED_POSTS,
    sessionPostIds: List<String> = emptyList(),
  ): Flow<List<ResolvedPost>> {
    return postRepository.featuredPosts(
      activeSourceIds,
      postsSortOrder,
      unreadOnly,
      after,
      featuredPostsAfter,
      postsUpperBound,
      limit,
      sessionPostIds,
    )
  }

  suspend fun featuredPostsBlocking(
    activeSourceIds: List<String>,
    postsSortOrder: PostsSortOrder,
    unreadOnly: Boolean? = null,
    after: Instant = Instant.DISTANT_PAST,
    featuredPostsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    limit: Long = Constants.NUMBER_OF_FEATURED_POSTS,
    sessionPostIds: List<String> = emptyList(),
  ): List<ResolvedPost> {
    return postRepository.featuredPostsBlocking(
      activeSourceIds,
      postsSortOrder,
      unreadOnly,
      after,
      featuredPostsAfter,
      postsUpperBound,
      limit,
      sessionPostIds,
    )
  }

  fun nonFeaturedPosts(
    activeSourceIds: List<String>,
    postsSortOrder: PostsSortOrder,
    unreadOnly: Boolean? = null,
    after: Instant = Instant.DISTANT_PAST,
    featuredPostsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    numberOfFeaturedPosts: Long = Constants.NUMBER_OF_FEATURED_POSTS,
    sessionPostIds: List<String> = emptyList(),
  ): PagingSource<Int, ResolvedPost> {
    return postRepository.nonFeaturedPosts(
      activeSourceIds,
      postsSortOrder,
      unreadOnly,
      after,
      featuredPostsAfter,
      postsUpperBound,
      numberOfFeaturedPosts,
      sessionPostIds,
    )
  }

  suspend fun postPosition(
    postId: String,
    activeSourceIds: List<String>,
    postsSortOrder: PostsSortOrder,
    sourceId: String? = null,
    unreadOnly: Boolean? = null,
    after: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    sessionPostIds: List<String> = emptyList(),
  ): Int? {
    return postRepository.postPosition(
      postId,
      activeSourceIds,
      postsSortOrder,
      sourceId,
      unreadOnly,
      after,
      postsUpperBound,
      sessionPostIds,
    )
  }

  suspend fun nonFeaturedPostPosition(
    postId: String,
    activeSourceIds: List<String>,
    postsSortOrder: PostsSortOrder,
    sourceId: String? = null,
    unreadOnly: Boolean? = null,
    after: Instant = Instant.DISTANT_PAST,
    featuredPostsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    numberOfFeaturedPosts: Long = Constants.NUMBER_OF_FEATURED_POSTS,
    sessionPostIds: List<String> = emptyList(),
  ): Int? {
    return postRepository.nonFeaturedPostPosition(
      postId,
      activeSourceIds,
      postsSortOrder,
      sourceId,
      unreadOnly,
      after,
      featuredPostsAfter,
      postsUpperBound,
      numberOfFeaturedPosts,
      sessionPostIds,
    )
  }

  suspend fun updateBookmarkStatus(bookmarked: Boolean, id: String) {
    bookmarkRepository.updateBookmarkStatus(bookmarked, id)
  }

  suspend fun updatePostReadStatus(read: Boolean, id: String, recordHistory: Boolean = true) {
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        postQueries.updateReadStatus(read = if (read) 1L else 0L, id = id, updatedAt = now)
        postQueries.deleteUnreadSessionPost(postId = id)

        if (recordHistory) {
          if (read) {
            readingHistoryQueries.insertReadingHistoryForPosts(readAt = now, postIds = listOf(id))
          } else {
            readingHistoryQueries.deleteReadingHistory(postId = id)
          }
        }
      }
    }
    widgetUpdater.updateUnreadWidget()
  }

  suspend fun updateSeedColors(updates: Map<String, Int>) {
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        updates.forEach { (id, seedColor) ->
          postQueries.updateSeedColor(seedColor = seedColor.toLong(), id = id)
        }
      }
    }
  }

  suspend fun allReadPostsBlocking(): List<ReadPostSyncEntity> {
    return withContext(dispatchersProvider.databaseRead) {
      postQueries
        .allReadPostsBlocking { id, updatedAt ->
          ReadPostSyncEntity(id, updatedAt.toEpochMilliseconds())
        }
        .executeAsList()
    }
  }

  suspend fun recentReadPostsBlocking(limit: Long): List<ReadPostSyncEntity> {
    return withContext(dispatchersProvider.databaseRead) {
      postQueries
        .recentReadPostsBlocking(limit = limit) { id, updatedAt ->
          ReadPostSyncEntity(id, updatedAt?.toEpochMilliseconds() ?: 0L)
        }
        .executeAsList()
    }
  }

  suspend fun deleteBookmark(id: String) {
    bookmarkRepository.deleteBookmark(id)
  }

  suspend fun allBookmarkIdsBlocking(): List<String> {
    return bookmarkRepository.allBookmarkIdsBlocking()
  }

  fun allFeeds(): Flow<List<Feed>> {
    return feedRepository.allFeeds()
  }

  suspend fun allFeedsBlocking(): List<Feed> {
    return feedRepository.allFeedsBlocking()
  }

  suspend fun allFeedGroupsBlocking(): List<FeedGroup> {
    return feedGroupRepository.allFeedGroupsBlocking()
  }

  fun numberOfFeeds(): Flow<Long> {
    return feedRepository.numberOfFeeds()
  }

  fun numberOfFeedsWithUnreadPosts(
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
  ): Flow<Long> {
    return feedRepository.numberOfFeedsWithUnreadPosts(postsAfter, postsUpperBound)
  }

  suspend fun updateFeedSyncError(feedId: String, syncError: String?) {
    feedRepository.updateFeedSyncError(feedId, syncError)
  }

  suspend fun updateFeedCoverArt(feedId: String, coverArtUrl: String) {
    withContext(dispatchersProvider.databaseWrite) {
      feedQueries.updateCoverArtUrl(coverArtUrl = coverArtUrl, id = feedId)
    }
  }

  suspend fun audioFeedsMissingCoverArt(limit: Long = 10): List<Pair<String, String>> {
    return withContext(dispatchersProvider.databaseRead) {
      feedQueries
        .audioFeedsMissingCoverArt(limit = limit) { id, link -> id to link }
        .executeAsList()
    }
  }

  /** Search feeds, returns all feeds if [searchQuery] is empty */
  fun searchFeed(
    searchQuery: String,
    postsAfter: Instant = Instant.DISTANT_PAST,
  ): PagingSource<Int, Feed> {
    return feedRepository.searchFeed(searchQuery, postsAfter)
  }

  fun feed(
    feedId: String,
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
  ): Flow<Feed> {
    return feedRepository.feedWithUnreadCount(feedId, postsAfter, postsUpperBound)
  }

  suspend fun feedBlocking(
    feedId: String,
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
  ): Feed {
    return feedRepository.feedWithUnreadCountBlocking(feedId, postsAfter, postsUpperBound)
  }

  suspend fun removeFeed(feedId: String) {
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        val affectedPostIds =
          blockedWordsEvaluator.collectPostIdsAffectedBySourceDeletion(
            deletedFeedIds = setOf(feedId),
            deletedGroupIds = emptySet(),
          )
        feedQueries.markAsDeleted(id = feedId, lastUpdatedAt = now)
        postQueries.deletePostsForFeed(feedId)
        blockedWordsEvaluator.onSourcesDeleted(
          deletedFeedIds = setOf(feedId),
          deletedGroupIds = emptySet(),
          now = now,
        )
        blockedWordsEvaluator.reconcilePostIds(affectedPostIds)
      }
    }
    widgetUpdater.updateUnreadWidget()
  }

  suspend fun updateFeedName(newFeedName: String, feedId: String) {
    feedRepository.updateFeedName(newFeedName, feedId)
  }

  suspend fun feedByLink(link: String): Feed? {
    return feedRepository.feedByLink(link)
  }

  suspend fun updateFeedLink(
    feedId: String,
    newLink: String,
    homepageLink: String,
    icon: String,
    fetchedAt: Instant? = Clock.System.now(),
  ) {
    feedRepository.updateFeedLink(
      feedId = feedId,
      newLink = newLink,
      homepageLink = homepageLink,
      icon = icon,
      fetchedAt = fetchedAt,
    )
  }

  suspend fun updateFeedPaused(feedId: String, isPaused: Boolean) {
    feedRepository.updateFeedPaused(feedId, isPaused)
  }

  fun feedsWithHealthMetrics(): Flow<List<FeedHealthItem>> {
    return feedRepository.feedsWithHealthMetrics()
  }

  fun issueFeedsCount(): Flow<Long> {
    return feedRepository.issueFeedsCount()
  }

  suspend fun updateFeedLastUpdatedAt(feedId: String, lastUpdatedAt: Instant) {
    feedRepository.updateFeedLastUpdatedAt(feedId, lastUpdatedAt)
  }

  suspend fun updateFeedGroupUpdatedAt(groupId: String, updatedAt: Instant) {
    feedGroupRepository.updateFeedGroupUpdatedAt(groupId, updatedAt)
  }

  suspend fun applyFeedsSyncMetadata(updates: List<FeedSyncMetadataUpdate>) {
    feedRepository.applyFeedsSyncMetadata(updates)
  }

  suspend fun applyRemoteFeedsHealth(updates: List<RemoteFeedHealthUpdate>) {
    feedRepository.applyRemoteFeedsHealth(updates)
  }

  suspend fun searchAuthors(
    query: String = "",
    searchQuery: String = "",
    sourceIds: List<String> = emptyList(),
    filters: SearchFilters = SearchFilters.DEFAULT,
    sessionPostIds: List<String> = emptyList(),
    now: Instant = Clock.System.now(),
    timeZone: kotlinx.datetime.TimeZone = kotlinx.datetime.TimeZone.currentSystemDefault(),
    limit: Long = 50L,
  ): List<SearchAuthor> {
    val normalizedQuery = query.trim().lowercase()
    val sanitizedSearchQuery = sanitizeSearchQuery(searchQuery)
    if (searchQuery.isNotBlank() && sanitizedSearchQuery.isEmpty()) {
      return emptyList()
    }
    val onlyBookmarkedFlag = if (filters.onlyBookmarked) 1L else 0L
    val readStatusFlag = filters.readStatus.sqlValue
    val contentTypeFlag = filters.contentType.sqlValue
    val dateBounds = filters.dateRange.resolveBounds(now = now, timeZone = timeZone)

    return withContext(dispatchersProvider.databaseRead) {
      if (sanitizedSearchQuery.isNotEmpty()) {
        postSearchFTSQueries
          .searchAuthorsForQuery(
            searchQuery = sanitizedSearchQuery,
            isSourceIdsEmpty = sourceIds.isEmpty(),
            sourceIds = sourceIds,
            onlyBookmarked = onlyBookmarkedFlag,
            readStatus = readStatusFlag,
            sessionPostIds = sessionPostIds,
            contentType = contentTypeFlag,
            dateAfter = dateBounds.after,
            dateBefore = dateBounds.before,
            query = normalizedQuery,
            limit = limit,
          ) { name, normalizedName, postCount ->
            SearchAuthor(name = name, normalizedName = normalizedName, postCount = postCount)
          }
          .executeAsList()
      } else {
        postSearchFTSQueries
          .searchAuthors(
            isSourceIdsEmpty = sourceIds.isEmpty(),
            sourceIds = sourceIds,
            onlyBookmarked = onlyBookmarkedFlag,
            readStatus = readStatusFlag,
            sessionPostIds = sessionPostIds,
            contentType = contentTypeFlag,
            dateAfter = dateBounds.after,
            dateBefore = dateBounds.before,
            query = normalizedQuery,
            limit = limit,
          ) { name, normalizedName, postCount ->
            SearchAuthor(name = name, normalizedName = normalizedName, postCount = postCount)
          }
          .executeAsList()
      }
    }
  }

  fun search(
    searchQuery: String,
    sortOrder: SearchSortOrder,
    sourceIds: List<String> = emptyList(),
    onlyBookmarked: Boolean = false,
    onlyUnread: Boolean = false,
    filters: SearchFilters =
      SearchFilters(
        readStatus = if (onlyUnread) SearchReadStatus.Unread else SearchReadStatus.All,
        onlyBookmarked = onlyBookmarked,
      ),
    sessionPostIds: List<String> = emptyList(),
    now: Instant = Clock.System.now(),
    timeZone: kotlinx.datetime.TimeZone = kotlinx.datetime.TimeZone.currentSystemDefault(),
  ): PagingSource<Int, ResolvedPost> {
    val sanitizedSearchQuery = sanitizeSearchQuery(searchQuery)
    if (searchQuery.isNotBlank() && sanitizedSearchQuery.isEmpty()) {
      return EmptyPagingSource()
    }
    val onlyBookmarkedFlag = if (filters.onlyBookmarked) 1L else 0L
    val readStatusFlag = filters.readStatus.sqlValue
    val contentTypeFlag = filters.contentType.sqlValue
    val dateBounds = filters.dateRange.resolveBounds(now = now, timeZone = timeZone)
    val authorNormalized = filters.author?.trim()?.lowercase().orEmpty()

    return if (sanitizedSearchQuery.isNotEmpty()) {
      ReadOnlyQueryPagingSource(
        countQuery =
          postSearchFTSQueries.countSearchResults(
            searchQuery = sanitizedSearchQuery,
            isSourceIdsEmpty = sourceIds.isEmpty(),
            sourceIds = sourceIds,
            onlyBookmarked = onlyBookmarkedFlag,
            readStatus = readStatusFlag,
            sessionPostIds = sessionPostIds,
            contentType = contentTypeFlag,
            dateAfter = dateBounds.after,
            dateBefore = dateBounds.before,
            authorNormalized = authorNormalized,
          ),
        context = dispatchersProvider.databaseRead,
        queryProvider = { limit, offset ->
          postSearchFTSQueries.search(
            searchQuery = sanitizedSearchQuery,
            sortOrder = sortOrder.value,
            isSourceIdsEmpty = sourceIds.isEmpty(),
            sourceIds = sourceIds,
            onlyBookmarked = onlyBookmarkedFlag,
            readStatus = readStatusFlag,
            sessionPostIds = sessionPostIds,
            contentType = contentTypeFlag,
            dateAfter = dateBounds.after,
            dateBefore = dateBounds.before,
            authorNormalized = authorNormalized,
            limit = limit,
            offset = offset,
            mapper = {
              id,
              sourceId,
              title,
              description,
              imageUrl,
              audioUrl,
              date,
              createdAt,
              link,
              commentsLink,
              flags,
              feedName,
              feedIcon,
              feedHomepageLink,
              alwaysFetchSourceArticle,
              showFeedFavIcon,
              feedContentReadingTime,
              articleContentReadingTime,
              seedColor,
              audioProgress,
              audioDuration,
              feedCoverArtUrl,
              feedLink,
              authorSnippet,
              bodySnippet ->
              mapToSearchPost(
                id = id,
                sourceId = sourceId,
                title = title,
                description = description,
                imageUrl = imageUrl,
                audioUrl = audioUrl,
                date = date,
                createdAt = createdAt,
                link = link,
                commentsLink = commentsLink,
                flags = flags,
                feedName = feedName,
                feedIcon = feedIcon,
                feedHomepageLink = feedHomepageLink,
                alwaysFetchSourceArticle = alwaysFetchSourceArticle,
                showFeedFavIcon = showFeedFavIcon,
                feedContentReadingTime = feedContentReadingTime,
                articleContentReadingTime = articleContentReadingTime,
                seedColor = seedColor,
                audioProgress = audioProgress,
                audioDuration = audioDuration,
                feedCoverArtUrl = feedCoverArtUrl,
                feedLink = feedLink,
                searchSnippet =
                  resolveSearchSnippet(
                    title = title,
                    description = description,
                    authorSnippet = authorSnippet,
                    bodySnippet = bodySnippet,
                  ),
              )
            },
          )
        },
      )
    } else {
      val effectiveSortOrder =
        if (sortOrder == SearchSortOrder.Relevance) SearchSortOrder.Newest else sortOrder
      ReadOnlyQueryPagingSource(
        countQuery =
          postSearchFTSQueries.countFilteredPosts(
            isSourceIdsEmpty = sourceIds.isEmpty(),
            sourceIds = sourceIds,
            onlyBookmarked = onlyBookmarkedFlag,
            readStatus = readStatusFlag,
            sessionPostIds = sessionPostIds,
            contentType = contentTypeFlag,
            dateAfter = dateBounds.after,
            dateBefore = dateBounds.before,
            authorNormalized = authorNormalized,
          ),
        context = dispatchersProvider.databaseRead,
        queryProvider = { limit, offset ->
          postSearchFTSQueries.filteredPosts(
            sortOrder = effectiveSortOrder.value,
            isSourceIdsEmpty = sourceIds.isEmpty(),
            sourceIds = sourceIds,
            onlyBookmarked = onlyBookmarkedFlag,
            readStatus = readStatusFlag,
            sessionPostIds = sessionPostIds,
            contentType = contentTypeFlag,
            dateAfter = dateBounds.after,
            dateBefore = dateBounds.before,
            authorNormalized = authorNormalized,
            limit = limit,
            offset = offset,
            mapper = {
              id,
              sourceId,
              title,
              description,
              imageUrl,
              audioUrl,
              date,
              createdAt,
              link,
              commentsLink,
              flags,
              feedName,
              feedIcon,
              feedHomepageLink,
              alwaysFetchSourceArticle,
              showFeedFavIcon,
              feedContentReadingTime,
              articleContentReadingTime,
              seedColor,
              audioProgress,
              audioDuration,
              feedCoverArtUrl,
              feedLink ->
              mapToSearchPost(
                id = id,
                sourceId = sourceId,
                title = title,
                description = description,
                imageUrl = imageUrl,
                audioUrl = audioUrl,
                date = date,
                createdAt = createdAt,
                link = link,
                commentsLink = commentsLink,
                flags = flags,
                feedName = feedName,
                feedIcon = feedIcon,
                feedHomepageLink = feedHomepageLink,
                alwaysFetchSourceArticle = alwaysFetchSourceArticle,
                showFeedFavIcon = showFeedFavIcon,
                feedContentReadingTime = feedContentReadingTime,
                articleContentReadingTime = articleContentReadingTime,
                seedColor = seedColor,
                audioProgress = audioProgress,
                audioDuration = audioDuration,
                feedCoverArtUrl = feedCoverArtUrl,
                feedLink = feedLink,
              )
            },
          )
        },
      )
    }
  }

  private fun mapToSearchPost(
    id: String,
    sourceId: String,
    title: String,
    description: String,
    imageUrl: String?,
    audioUrl: String?,
    date: Instant,
    createdAt: Instant,
    link: String,
    commentsLink: String?,
    flags: Set<PostFlag>,
    feedName: String,
    feedIcon: String,
    feedHomepageLink: String,
    alwaysFetchSourceArticle: Boolean,
    showFeedFavIcon: Boolean,
    feedContentReadingTime: Long?,
    articleContentReadingTime: Long?,
    seedColor: Long?,
    audioProgress: Long,
    audioDuration: Long,
    feedCoverArtUrl: String?,
    feedLink: String,
    searchSnippet: String? = null,
  ): ResolvedPost {
    return ResolvedPost(
      id = id,
      sourceId = sourceId,
      title = title,
      description = description,
      imageUrl = imageUrl,
      audioUrl = audioUrl,
      date = date,
      createdAt = createdAt,
      link = link,
      commentsLink = commentsLink,
      flags = flags,
      feedName = feedName,
      feedIcon = feedIcon,
      feedHomepageLink = feedHomepageLink,
      alwaysFetchFullArticle = alwaysFetchSourceArticle,
      showFeedFavIcon = showFeedFavIcon,
      feedContentReadingTime = feedContentReadingTime?.toInt(),
      articleContentReadingTime = articleContentReadingTime?.toInt(),
      seedColor = seedColor?.toInt(),
      audioProgress = audioProgress,
      audioDuration = audioDuration,
      feedCoverArtUrl = feedCoverArtUrl,
      feedLink = feedLink,
      searchSnippet = searchSnippet,
    )
  }

  fun bookmarks(sessionPostIds: List<String> = emptyList()): PagingSource<Int, ResolvedPost> {
    return bookmarkRepository.bookmarks(sessionPostIds)
  }

  suspend fun hasFeed(id: String): Boolean {
    return feedRepository.hasFeed(id)
  }

  suspend fun hasPost(id: String): Boolean {
    return postRepository.hasPost(id)
  }

  suspend fun toggleSourcePinStatus(source: Source) {
    val now =
      if (source.pinnedAt == null) {
        Clock.System.now()
      } else {
        null
      }

    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        feedQueries.updatePinnedAt(
          pinnedAt = now,
          id = source.id,
          lastUpdatedAt = Clock.System.now(),
        )
        feedGroupQueries.updatePinnedAt(
          pinnedAt = now,
          id = source.id,
          updatedAt = Clock.System.now(),
        )
      }
    }
  }

  fun hasFeeds(): Flow<Boolean> {
    return feedRepository.hasFeeds()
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

  suspend fun updateFeedsLastCleanUpAt(
    feedIds: List<String>,
    lastCleanUpAt: Instant = Clock.System.now(),
  ) {
    val feedIdsSnapshot = feedIds.toList()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        feedIdsSnapshot.forEach { feedId ->
          feedQueries.updateLastCleanUpAt(lastCleanUpAt = lastCleanUpAt, id = feedId)
        }
      }
    }
  }

  suspend fun markPostsAsRead(postsAfter: Instant = Instant.DISTANT_PAST) {
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        postQueries.markAllPostsAsRead(after = postsAfter, updatedAt = now)
        postQueries.clearUnreadSessionPosts()
      }
    }
    widgetUpdater.updateUnreadWidget()
  }

  suspend fun markPostsAsReadOnScroll(postIds: Set<String>, pinInUnreadSession: Boolean) {
    val postIdsSnapshot = postIds.toList()
    if (postIdsSnapshot.isEmpty()) return

    val unreadIds =
      withContext(dispatchersProvider.databaseRead) {
        postIdsSnapshot
          .chunked(SQLITE_BATCH_SIZE)
          .flatMap { chunk -> postQueries.unreadPostIds(ids = chunk).executeAsList() }
          .distinct()
      }
    if (unreadIds.isEmpty()) return

    val now = Clock.System.now()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        unreadIds.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
          if (pinInUnreadSession) {
            postQueries.insertUnreadSessionPosts(ids = chunk)
          }
          postQueries.updatePostsReadStatus(read = 1L, updatedAt = now, ids = chunk)
          readingHistoryQueries.insertReadingHistoryForPosts(readAt = now, postIds = chunk)
        }
      }
    }
    widgetUpdater.updateUnreadWidget()
  }

  suspend fun clearUnreadSessionPosts() {
    val hasPinnedPosts =
      withContext(dispatchersProvider.databaseRead) {
        postQueries.hasUnreadSessionPosts().executeAsOne()
      }
    if (!hasPinnedPosts) return

    withContext(dispatchersProvider.databaseWrite) {
      if (postQueries.hasUnreadSessionPosts().executeAsOne()) {
        postQueries.clearUnreadSessionPosts()
      }
    }
  }

  suspend fun updatePostReadStatus(
    postIds: Set<String>,
    read: Boolean,
    recordHistory: Boolean = true,
  ) {
    val postIdsSnapshot = postIds.toList()
    val now = Clock.System.now()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        postIdsSnapshot.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
          postQueries.updatePostsReadStatus(
            read = if (read) 1L else 0L,
            updatedAt = now,
            ids = chunk,
          )

          if (recordHistory) {
            if (read) {
              readingHistoryQueries.insertReadingHistoryForPosts(readAt = now, postIds = chunk)
            } else {
              readingHistoryQueries.deleteReadingHistoryForPosts(postIds = chunk)
            }
          }
        }
      }
    }
    widgetUpdater.updateUnreadWidget()
  }

  suspend fun updateBookmarkStatus(postIds: Set<String>, bookmarked: Boolean) {
    bookmarkRepository.updateBookmarkStatus(postIds, bookmarked)
  }

  suspend fun markPostsInFeedAsRead(
    feedIds: List<String>,
    postsAfter: Instant = Instant.DISTANT_PAST,
  ) {
    val feedIdsSnapshot = feedIds.toList()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        feedIdsSnapshot.forEach { feedId ->
          postQueries.markPostsAsReadForFeed(sourceId = feedId, after = postsAfter, updatedAt = now)
        }
        postQueries.clearUnreadSessionPosts()
      }
    }
    widgetUpdater.updateUnreadWidget()
  }

  suspend fun updatePostReadStatusByKeys(posts: Set<PostKey>, read: Boolean) {
    if (posts.isEmpty()) return

    val postsSnapshot = posts.toList()
    val now = Clock.System.now()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        postsSnapshot.forEach { post ->
          postQueries.updateReadStatusForPost(
            read = if (read) 1L else 0L,
            updatedAt = now,
            id = post.id,
            sourceId = post.sourceId,
          )
        }
      }
    }
    widgetUpdater.updateUnreadWidget()
  }

  suspend fun markPostsAboveAsRead(
    postId: String,
    postSourceId: String,
    postDate: Instant,
    postCreatedAt: Instant,
    activeSourceIds: List<String>,
    postsSortOrder: PostsSortOrder,
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    featuredPosts: List<PostKey> = emptyList(),
  ): Set<PostKey> {
    return markRelativePostsAsRead(
      postId = postId,
      postSourceId = postSourceId,
      postDate = postDate,
      postCreatedAt = postCreatedAt,
      activeSourceIds = activeSourceIds,
      postsSortOrder = postsSortOrder,
      postsAfter = postsAfter,
      postsUpperBound = postsUpperBound,
      featuredPosts = featuredPosts,
      markAbove = true,
    )
  }

  suspend fun markPostsBelowAsRead(
    postId: String,
    postSourceId: String,
    postDate: Instant,
    postCreatedAt: Instant,
    activeSourceIds: List<String>,
    postsSortOrder: PostsSortOrder,
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    featuredPosts: List<PostKey> = emptyList(),
  ): Set<PostKey> {
    return markRelativePostsAsRead(
      postId = postId,
      postSourceId = postSourceId,
      postDate = postDate,
      postCreatedAt = postCreatedAt,
      activeSourceIds = activeSourceIds,
      postsSortOrder = postsSortOrder,
      postsAfter = postsAfter,
      postsUpperBound = postsUpperBound,
      featuredPosts = featuredPosts,
      markAbove = false,
    )
  }

  private suspend fun markRelativePostsAsRead(
    postId: String,
    postSourceId: String,
    postDate: Instant,
    postCreatedAt: Instant,
    activeSourceIds: List<String>,
    postsSortOrder: PostsSortOrder,
    postsAfter: Instant,
    postsUpperBound: Instant,
    featuredPosts: List<PostKey>,
    markAbove: Boolean,
  ): Set<PostKey> {
    val activeSourceIdsSnapshot = activeSourceIds.toList()
    val featuredPostsSnapshot = featuredPosts.toList()
    val markedPosts = LinkedHashSet<PostKey>()

    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        val isSourceIdsEmpty = activeSourceIdsSnapshot.isEmpty()
        val anchorKey = PostKey(id = postId, sourceId = postSourceId)
        val featuredIndex = featuredPostsSnapshot.indexOf(anchorKey)
        val explicitPostsToMark =
          when {
            featuredIndex != -1 && markAbove -> featuredPostsSnapshot.subList(0, featuredIndex)
            featuredIndex != -1 ->
              featuredPostsSnapshot.subList(featuredIndex + 1, featuredPostsSnapshot.size)
            markAbove -> featuredPostsSnapshot
            else -> emptyList()
          }

        val rowIdsToMark = ArrayList<Long>()
        explicitPostsToMark.forEach { featuredKey ->
          val rowId =
            postQueries
              .unreadPostRowIdByIdAndSource(
                id = featuredKey.id,
                sourceId = featuredKey.sourceId,
                isSourceIdsEmpty = isSourceIdsEmpty,
                sourceIds = activeSourceIdsSnapshot,
              )
              .executeAsOneOrNull()
          if (rowId != null && markedPosts.add(featuredKey)) {
            rowIdsToMark.add(rowId)
          }
        }

        if (featuredIndex == -1 || !markAbove) {
          val excludedPostIds = featuredPostsSnapshot.map { it.id }.distinct()
          val isExcludedPostIdsEmpty = excludedPostIds.isEmpty()
          val mapper = { rowId: Long, id: String, sourceId: String ->
            rowId to PostKey(id = id, sourceId = sourceId)
          }

          val nonFeaturedRows =
            if (featuredIndex != -1) {
              postQueries
                .unreadPostRowsInWindow(
                  isSourceIdsEmpty = isSourceIdsEmpty,
                  sourceIds = activeSourceIdsSnapshot,
                  postsAfter = postsAfter,
                  postsUpperBound = postsUpperBound,
                  isExcludedPostIdsEmpty = isExcludedPostIdsEmpty,
                  excludedPostIds = excludedPostIds,
                  mapper = mapper,
                )
                .executeAsList()
            } else {
              val isDescending =
                postsSortOrder == PostsSortOrder.Latest ||
                  postsSortOrder == PostsSortOrder.AddedLatest
              val isGreaterThanAnchor = isDescending == markAbove
              val isAddedOrder =
                postsSortOrder == PostsSortOrder.AddedLatest ||
                  postsSortOrder == PostsSortOrder.AddedOldest

              val query =
                when {
                  !isAddedOrder && isGreaterThanAnchor && postDate <= postsAfter ->
                    postQueries.unreadPostRowsInWindow(
                      isSourceIdsEmpty = isSourceIdsEmpty,
                      sourceIds = activeSourceIdsSnapshot,
                      postsAfter = postsAfter,
                      postsUpperBound = postsUpperBound,
                      isExcludedPostIdsEmpty = isExcludedPostIdsEmpty,
                      excludedPostIds = excludedPostIds,
                      mapper = mapper,
                    )
                  !isAddedOrder && isGreaterThanAnchor ->
                    postQueries.unreadPostRowsAfterDateOrder(
                      isSourceIdsEmpty = isSourceIdsEmpty,
                      sourceIds = activeSourceIdsSnapshot,
                      postsUpperBound = postsUpperBound,
                      isExcludedPostIdsEmpty = isExcludedPostIdsEmpty,
                      excludedPostIds = excludedPostIds,
                      postDate = postDate,
                      postCreatedAt = postCreatedAt,
                      postId = postId,
                      mapper = mapper,
                    )
                  !isAddedOrder ->
                    if (postDate <= postsAfter) {
                      null
                    } else {
                      postQueries.unreadPostRowsBeforeDateOrder(
                        isSourceIdsEmpty = isSourceIdsEmpty,
                        sourceIds = activeSourceIdsSnapshot,
                        postsAfter = postsAfter,
                        postsUpperBound = postsUpperBound,
                        isExcludedPostIdsEmpty = isExcludedPostIdsEmpty,
                        excludedPostIds = excludedPostIds,
                        postDate = postDate,
                        postCreatedAt = postCreatedAt,
                        postId = postId,
                        mapper = mapper,
                      )
                    }
                  isGreaterThanAnchor ->
                    if (postCreatedAt >= postsUpperBound) {
                      null
                    } else {
                      postQueries.unreadPostRowsAfterAddedOrder(
                        isSourceIdsEmpty = isSourceIdsEmpty,
                        sourceIds = activeSourceIdsSnapshot,
                        postsAfter = postsAfter,
                        postsUpperBound = postsUpperBound,
                        isExcludedPostIdsEmpty = isExcludedPostIdsEmpty,
                        excludedPostIds = excludedPostIds,
                        postCreatedAt = postCreatedAt,
                        postDate = postDate,
                        postId = postId,
                        mapper = mapper,
                      )
                    }
                  else ->
                    postQueries.unreadPostRowsBeforeAddedOrder(
                      isSourceIdsEmpty = isSourceIdsEmpty,
                      sourceIds = activeSourceIdsSnapshot,
                      postsAfter = postsAfter,
                      postsUpperBound = postsUpperBound,
                      isExcludedPostIdsEmpty = isExcludedPostIdsEmpty,
                      excludedPostIds = excludedPostIds,
                      postCreatedAt = postCreatedAt,
                      postDate = postDate,
                      postId = postId,
                      mapper = mapper,
                    )
                }

              query?.executeAsList().orEmpty()
            }

          nonFeaturedRows.forEach { (rowId, key) ->
            if (markedPosts.add(key)) {
              rowIdsToMark.add(rowId)
            }
          }
        }

        rowIdsToMark.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
          postQueries.markPostsAsReadByRowIds(updatedAt = now, rowIds = chunk)
        }
      }
    }

    if (markedPosts.isNotEmpty()) {
      widgetUpdater.updateUnreadWidget()
    }

    return markedPosts
  }

  suspend fun postOrNull(postId: String): Post? {
    return postRepository.postOrNull(postId)
  }

  suspend fun postsByIds(postIds: Set<String>): List<Post> {
    return postRepository.postsByIds(postIds)
  }

  suspend fun resolvedPostById(postId: String): ResolvedPost? {
    return postRepository.resolvedPostById(postId)
  }

  suspend fun updateFeedRemoteId(
    remoteId: String,
    feedId: String,
    lastUpdatedAt: Instant = Clock.System.now(),
  ) {
    syncRepository.updateFeedRemoteId(remoteId, feedId, lastUpdatedAt)
  }

  suspend fun updatePostRemoteId(remoteId: String, postId: String) {
    syncRepository.updatePostRemoteId(remoteId, postId)
  }

  suspend fun updatePostSyncedAt(postIds: Set<String>, syncedAt: Instant) {
    syncRepository.updatePostSyncedAt(postIds, syncedAt)
  }

  suspend fun updatePostSyncedAt(posts: List<Post>) {
    syncRepository.updatePostSyncedAt(posts)
  }

  suspend fun updatePostsSyncedAtIfUnchanged(posts: List<Post>) {
    syncRepository.updatePostsSyncedAtIfUnchanged(posts)
  }

  suspend fun updateFeedGroupRemoteId(
    remoteId: String,
    groupId: String,
    updatedAt: Instant = Clock.System.now(),
  ) {
    feedGroupRepository.updateFeedGroupRemoteId(remoteId, groupId, updatedAt)
  }

  suspend fun feedGroupByRemoteId(remoteId: String): FeedGroup? {
    return feedGroupRepository.feedGroupByRemoteId(remoteId)
  }

  suspend fun latestPostRemoteId(): String? {
    return syncRepository.latestPostRemoteId()
  }

  suspend fun earliestPostRemoteId(): String? {
    return syncRepository.earliestPostRemoteId()
  }

  suspend fun latestPostRemoteIdForFeed(feedId: String): String? {
    return syncRepository.latestPostRemoteIdForFeed(feedId)
  }

  suspend fun optimizeDatabase() {
    withContext(dispatchersProvider.databaseWrite) {
      runCatching { sqlDriver.execute(null, "PRAGMA optimize;", 0) }
    }
  }

  suspend fun postsWithRemoteIdPaged(limit: Long, offset: Long): List<Post> {
    return syncRepository.postsWithRemoteIdPaged(limit, offset)
  }

  suspend fun postsWithLocalChangesPaged(limit: Long, offset: Long): List<Post> {
    return syncRepository.postsWithLocalChangesPaged(limit, offset)
  }

  suspend fun postsWithLocalChangesForFeedPaged(
    feedId: String,
    limit: Long,
    offset: Long,
  ): List<Post> {
    return syncRepository.postsWithLocalChangesForFeedPaged(feedId, limit, offset)
  }

  suspend fun postsByRemoteIds(remoteIds: Set<String>): List<Post> {
    return syncRepository.postsByRemoteIds(remoteIds)
  }

  suspend fun postsWithImagesAndNoSeedColor(limit: Long): List<ResolvedPost> {
    return postRepository.postsWithImagesAndNoSeedColor(limit)
  }

  suspend fun postsByLinks(links: Set<String>): List<Post> {
    return postRepository.postsByLinks(links)
  }

  suspend fun feedsByRemoteIds(remoteIds: Set<String>): List<Feed> {
    return syncRepository.feedsByRemoteIds(remoteIds)
  }

  suspend fun upsertPosts(posts: List<Post>) {
    syncRepository.upsertPosts(posts)
  }

  suspend fun upsertFeeds(feeds: List<Feed>) {
    syncRepository.upsertFeeds(feeds)
  }

  suspend fun upsertGroup(
    id: String,
    name: String,
    pinnedAt: Instant?,
    updatedAt: Instant,
    isDeleted: Boolean,
    remoteId: String? = null,
    pinnedPosition: Double = 0.0,
    position: Double? = null,
  ) {
    feedGroupRepository.upsertGroup(
      id = id,
      name = name,
      pinnedAt = pinnedAt,
      updatedAt = updatedAt,
      isDeleted = isDeleted,
      remoteId = remoteId,
      pinnedPosition = pinnedPosition,
      position = position,
    )
  }

  suspend fun feedGroupBlocking(id: String): FeedGroup? {
    return feedGroupRepository.feedGroupBlocking(id)
  }

  suspend fun replaceFeedsInGroup(groupId: String, feedIds: List<String>) {
    val feedIdsSnapshot = feedIds.toList()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val previousFeedIds =
          feedGroupFeedQueries
            .feedIdsForGroups(groupIds = listOf(groupId))
            .executeAsList()
            .mapNotNull { it.feedId }
        feedGroupFeedQueries.removeAllFeedsFromGroup(groupId)
        feedIdsSnapshot.forEachIndexed { index, feedId ->
          feedGroupFeedQueries.upsertFeedInGroup(
            feedGroupId = groupId,
            feedId = feedId,
            position = index.toDouble(),
          )
        }
        blockedWordsEvaluator.reconcileGroupMembershipChange(
          affectedFeedIds = previousFeedIds + feedIdsSnapshot,
          affectedGroupIds = listOf(groupId),
        )
      }
    }
    widgetUpdater.updateUnreadWidget()
  }

  suspend fun deleteReadPostsForFeedOlderThan(feedId: String, before: Instant) {
    withContext(dispatchersProvider.databaseWrite) {
      postQueries.deleteReadPostsForFeed(feedId = feedId, before = before)
    }
  }

  suspend fun updateFeedAlwaysFetchSource(feedId: String, newValue: Boolean) {
    feedRepository.updateFeedAlwaysFetchSource(feedId, newValue)
  }

  suspend fun updateAllFeedsAlwaysFetchSource(newValue: Boolean) {
    feedRepository.updateAllFeedsAlwaysFetchSource(newValue)
  }

  suspend fun updateFeedShowFavIcon(feedId: String, newValue: Boolean) {
    feedRepository.updateFeedShowFavIcon(feedId, newValue)
  }

  suspend fun updateAllFeedsShowFavIcon(newValue: Boolean) {
    feedRepository.updateAllFeedsShowFavIcon(newValue)
  }

  suspend fun updateFeedEnableNotifications(feedId: String, newValue: Boolean) {
    feedRepository.updateFeedEnableNotifications(feedId, newValue)
  }

  suspend fun disableNotificationsForFeeds() {
    feedRepository.disableNotificationsForFeeds()
  }

  suspend fun updateFeedHideFromAllFeeds(feedId: String, newValue: Boolean) {
    withContext(dispatchersProvider.databaseWrite) {
      feedQueries.updateHideFromAllFeeds(
        hideFromAllFeeds = newValue,
        lastUpdatedAt = Clock.System.now(),
        id = feedId,
      )
    }
    widgetUpdater.updateUnreadWidget()
  }

  suspend fun createGroup(name: String): String {
    return feedGroupRepository.createGroup(name)
  }

  suspend fun updateGroupName(groupId: String, name: String) {
    feedGroupRepository.updateGroupName(groupId, name)
  }

  suspend fun addFeedIdsToGroups(groupIds: Set<String>, feedIds: List<String>) {
    val groupIdsSnapshot = groupIds.toList()
    val targetGroupIdSet = groupIdsSnapshot.toSet()
    val feedIdsSnapshot = feedIds.toList()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        val affectedGroupIds = mutableSetOf<String>().apply { addAll(groupIdsSnapshot) }
        var nextTopPosition =
          if (targetGroupIdSet.isEmpty()) {
            (sourceQueries.minTopLevelPosition().executeAsOneOrNull()?.MIN ?: 1.0) - 1.0
          } else {
            0.0
          }
        val previouslyActiveGroupedFeedIds = mutableSetOf<String>()

        feedIdsSnapshot.forEach { feedId ->
          if (
            targetGroupIdSet.isEmpty() &&
              feedGroupFeedQueries.activeGroupIdsForFeed(feedId).executeAsList().isNotEmpty()
          ) {
            previouslyActiveGroupedFeedIds.add(feedId)
          }
          val currentGroupIds =
            feedGroupFeedQueries.groupIdsForFeed(feedId).executeAsList().mapNotNull {
              it.feedGroupId
            }

          currentGroupIds.forEach { currentGroupId ->
            if (currentGroupId !in targetGroupIdSet) {
              feedGroupFeedQueries.removeFeedFromGroup(
                feedId = feedId,
                feedGroupId = currentGroupId,
              )
              feedGroupQueries.updateUpdatedAt(now, currentGroupId)
              affectedGroupIds.add(currentGroupId)
            }
          }
        }

        groupIdsSnapshot.forEach { groupId ->
          feedIdsSnapshot.forEach { feedId ->
            feedGroupFeedQueries.addFeedToGroup(feedGroupId = groupId, feedId = feedId)
          }
          feedGroupQueries.updateUpdatedAt(now, groupId)
        }

        feedIdsSnapshot.forEach { feedId ->
          if (
            feedId in previouslyActiveGroupedFeedIds &&
              feedGroupFeedQueries.activeGroupIdsForFeed(feedId).executeAsList().isEmpty()
          ) {
            feedQueries.updatePosition(position = nextTopPosition, lastUpdatedAt = now, id = feedId)
            nextTopPosition -= 1.0
          } else {
            feedQueries.updateLastUpdatedAt(lastUpdatedAt = now, id = feedId)
          }
        }

        blockedWordsEvaluator.reconcileGroupMembershipChange(
          affectedFeedIds = feedIdsSnapshot,
          affectedGroupIds = affectedGroupIds,
        )
      }
    }
    widgetUpdater.updateUnreadWidget()
  }

  suspend fun groupIdsForFeed(feedId: String): List<String> {
    return feedGroupRepository.groupIdsForFeed(feedId)
  }

  suspend fun removeFeedIdsFromGroups(groupIds: Set<String>, feedIds: List<String>) {
    val groupIdsSnapshot = groupIds.toList()
    val feedIdsSnapshot = feedIds.toList()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        var nextTopPosition =
          (sourceQueries.minTopLevelPosition().executeAsOneOrNull()?.MIN ?: 1.0) - 1.0
        groupIdsSnapshot.forEach { groupId ->
          feedIdsSnapshot.forEach { feedId ->
            feedGroupFeedQueries.removeFeedFromGroup(feedId = feedId, feedGroupId = groupId)
          }
          feedGroupQueries.updateUpdatedAt(now, groupId)
        }
        feedIdsSnapshot.forEach { feedId ->
          if (feedGroupFeedQueries.activeGroupIdsForFeed(feedId).executeAsList().isEmpty()) {
            feedQueries.updatePosition(position = nextTopPosition, lastUpdatedAt = now, id = feedId)
            nextTopPosition -= 1.0
          } else {
            feedQueries.updateLastUpdatedAt(lastUpdatedAt = now, id = feedId)
          }
        }
        blockedWordsEvaluator.reconcileGroupMembershipChange(
          affectedFeedIds = feedIdsSnapshot,
          affectedGroupIds = groupIdsSnapshot,
        )
      }
    }
    widgetUpdater.updateUnreadWidget()
  }

  suspend fun pinSources(sources: Set<Source>) {
    val sourcesSnapshot = sources.toList()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        sourcesSnapshot.forEach { source ->
          feedQueries.updatePinnedAt(id = source.id, pinnedAt = now, lastUpdatedAt = now)
          feedGroupQueries.updatePinnedAt(id = source.id, pinnedAt = now, updatedAt = now)
        }
      }
    }
  }

  suspend fun unpinSources(sources: Set<Source>) {
    val sourcesSnapshot = sources.toList()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        sourcesSnapshot.forEach { source ->
          feedQueries.updatePinnedAt(id = source.id, pinnedAt = null, lastUpdatedAt = now)
          feedGroupQueries.updatePinnedAt(id = source.id, pinnedAt = null, updatedAt = now)
        }
      }
    }
  }

  suspend fun restorePinnedSources(sources: Collection<Source>) {
    val sourcesSnapshot = sources.toList()
    if (sourcesSnapshot.isEmpty()) return

    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        sourcesSnapshot.forEach { source ->
          val pinnedAt = source.pinnedAt ?: now
          feedQueries.updatePinnedAt(id = source.id, pinnedAt = pinnedAt, lastUpdatedAt = now)
          feedQueries.updatedPinnedPosition(
            pinnedPosition = source.pinnedPosition,
            id = source.id,
            lastUpdatedAt = now,
          )
          feedGroupQueries.updatePinnedAt(id = source.id, pinnedAt = pinnedAt, updatedAt = now)
          feedGroupQueries.updatedPinnedPosition(
            pinnedPosition = source.pinnedPosition,
            id = source.id,
            updatedAt = now,
          )
        }
      }
    }
  }

  suspend fun markSourcesAsDeleted(sources: Set<Source>) {
    val sourcesSnapshot = sources.toList()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        val deletedFeedIds = mutableSetOf<String>()
        val deletedGroupIds = mutableSetOf<String>()
        sourcesSnapshot.forEach { source ->
          when (source.sourceType) {
            SourceType.Feed -> deletedFeedIds.add(source.id)
            SourceType.FeedGroup -> deletedGroupIds.add(source.id)
          }
        }
        val affectedPostIds =
          blockedWordsEvaluator.collectPostIdsAffectedBySourceDeletion(
            deletedFeedIds = deletedFeedIds,
            deletedGroupIds = deletedGroupIds,
          )
        val candidateUngroupedFeedIds =
          if (deletedGroupIds.isNotEmpty()) {
            feedGroupFeedQueries
              .feedIdsForGroups(deletedGroupIds)
              .executeAsList()
              .mapNotNull { it.feedId }
              .filter { it !in deletedFeedIds }
              .distinct()
          } else {
            emptyList()
          }
        var nextTopPosition =
          if (candidateUngroupedFeedIds.isNotEmpty()) {
            (sourceQueries.minTopLevelPosition().executeAsOneOrNull()?.MIN ?: 1.0) - 1.0
          } else {
            0.0
          }
        sourcesSnapshot.forEach { source ->
          feedQueries.markAsDeleted(id = source.id, lastUpdatedAt = now)
          postQueries.deletePostsForFeed(source.id)
          feedGroupQueries.markAsDeleted(id = source.id, updatedAt = now)
        }
        candidateUngroupedFeedIds.forEach { feedId ->
          if (feedGroupFeedQueries.activeGroupIdsForFeed(feedId).executeAsList().isEmpty()) {
            feedQueries.updatePositionOnly(position = nextTopPosition, id = feedId)
            nextTopPosition -= 1.0
          }
        }
        blockedWordsEvaluator.onSourcesDeleted(
          deletedFeedIds = deletedFeedIds,
          deletedGroupIds = deletedGroupIds,
          now = now,
        )
        blockedWordsEvaluator.reconcilePostIds(affectedPostIds)
      }
    }
    widgetUpdater.updateUnreadWidget()
  }

  suspend fun deleteSources(sources: Set<Source>) {
    val sourcesSnapshot = sources.toList()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        val candidateFeedIds = mutableSetOf<String>()
        val candidateGroupIds = mutableSetOf<String>()
        sourcesSnapshot.forEach { source ->
          when (source.sourceType) {
            SourceType.Feed -> candidateFeedIds.add(source.id)
            SourceType.FeedGroup -> candidateGroupIds.add(source.id)
          }
        }
        val affectedPostIds =
          blockedWordsEvaluator.collectPostIdsAffectedBySourceDeletion(
            deletedFeedIds = candidateFeedIds,
            deletedGroupIds = candidateGroupIds,
          )
        val deletedFeedIds = mutableSetOf<String>()
        val deletedGroupIds = mutableSetOf<String>()
        sourcesSnapshot.forEach { source ->
          when (source.sourceType) {
            SourceType.Feed -> {
              postQueries.deletePostsForFeed(source.id)
              val postsCount = postQueries.countPostsForFeed(source.id).executeAsOne()
              if (postsCount == 0L) {
                readingHistoryQueries.syncFeedMetadata(feedId = source.id)
                feedQueries.remove(id = source.id)
                deletedFeedIds.add(source.id)
              }
            }
            SourceType.FeedGroup -> {
              feedGroupQueries.remove(id = source.id)
              deletedGroupIds.add(source.id)
            }
          }
        }
        blockedWordsEvaluator.onSourcesDeleted(
          deletedFeedIds = deletedFeedIds,
          deletedGroupIds = deletedGroupIds,
          now = now,
        )
        blockedWordsEvaluator.reconcilePostIds(affectedPostIds)
      }
    }
    widgetUpdater.updateUnreadWidget()
  }

  fun pinnedSources(
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
  ): Flow<List<Source>> {
    return sourceRepository.pinnedSources(postsAfter, postsUpperBound)
  }

  fun sources(
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    orderBy: FeedsOrderBy = FeedsOrderBy.Latest,
    unreadOnly: Boolean = false,
    hideGroupedFeeds: Boolean = false,
  ): PagingSource<Int, Source> {
    return sourceRepository.sources(
      postsAfter = postsAfter,
      postsUpperBound = postsUpperBound,
      orderBy = orderBy,
      unreadOnly = unreadOnly,
      hideGroupedFeeds = hideGroupedFeeds,
    )
  }

  fun topLevelSources(
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    orderBy: FeedsOrderBy = FeedsOrderBy.Latest,
    unreadOnly: Boolean = false,
  ): Flow<List<Source>> {
    return sourceRepository.topLevelSources(
      postsAfter = postsAfter,
      postsUpperBound = postsUpperBound,
      orderBy = orderBy,
      unreadOnly = unreadOnly,
    )
  }

  suspend fun applySourcesTreeMutation(
    previousSortOrder: FeedsOrderBy,
    switchToCustomSort: Boolean,
    visibleRootBefore: List<Source>,
    visibleRootAfter: List<Source>,
    affectedGroupFeedsBefore: Map<String, List<Feed>>,
    affectedGroupFeedsAfter: Map<String, List<Feed>>,
    groupMembershipChange: GroupMembershipMove?,
  ) {
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        val isCustomActive = switchToCustomSort || previousSortOrder == FeedsOrderBy.Custom

        val rootPositionsBefore = mutableMapOf<String, Pair<SourceType, Double>>()
        visibleRootBefore.forEach { source ->
          rootPositionsBefore[source.id] = source.sourceType to source.position
        }

        val groupFeedPositionsBefore = mutableMapOf<String, MutableMap<String, Double>>()
        affectedGroupFeedsBefore.forEach { (groupId, feeds) ->
          val map = mutableMapOf<String, Double>()
          feeds.forEach { feed -> map[feed.id] = feed.position }
          groupFeedPositionsBefore[groupId] = map
        }

        if (switchToCustomSort && previousSortOrder != FeedsOrderBy.Custom) {
          val allRoot =
            sourceQueries
              .topLevelSources(
                postsAfter = Instant.DISTANT_PAST,
                postsUpperBound = Instant.DISTANT_FUTURE,
                unreadOnly = 0L,
                orderBy = previousSortOrder.value,
              )
              .executeAsList()
          allRoot.forEachIndexed { index, row ->
            val pos = index.toDouble()
            if (row.type == "group") {
              if (row.position != pos) {
                feedGroupQueries.updatePosition(position = pos, updatedAt = now, id = row.id)
              }
              if (row.id in rootPositionsBefore) {
                rootPositionsBefore[row.id] = SourceType.FeedGroup to pos
              }
            } else {
              if (row.position != pos) {
                feedQueries.updatePosition(position = pos, lastUpdatedAt = now, id = row.id)
              }
              if (row.id in rootPositionsBefore) {
                rootPositionsBefore[row.id] = SourceType.Feed to pos
              }
            }
          }

          val activeGroupIds = feedGroupFeedQueries.activeGroupIds().executeAsList().toSet()
          if (activeGroupIds.isNotEmpty()) {
            val allGrouped =
              sourceQueries
                .feedsInGroups(
                  postsAfter = Instant.DISTANT_PAST,
                  postsUpperBound = Instant.DISTANT_FUTURE,
                  groupIds = activeGroupIds,
                  unreadOnly = 0L,
                  orderBy = previousSortOrder.value,
                )
                .executeAsList()
            val byGroup = allGrouped.groupBy { it.feedGroupId }
            byGroup.forEach { (groupId, rows) ->
              val groupMap = groupFeedPositionsBefore[groupId]
              var groupPositionSeeded = false
              rows.forEachIndexed { index, row ->
                val pos = index.toDouble()
                if (row.position != pos) {
                  feedGroupFeedQueries.updateFeedPositionInGroup(
                    position = pos,
                    feedGroupId = groupId,
                    feedId = row.id,
                  )
                  groupPositionSeeded = true
                }
                if (groupMap != null && row.id in groupMap) {
                  groupMap[row.id] = pos
                }
              }
              if (groupPositionSeeded) {
                feedGroupQueries.updateUpdatedAt(now, groupId)
              }
            }
          }
        } else if (isCustomActive) {
          val dbTopLevelPositions =
            sourceQueries.topLevelPositions().executeAsList().associateBy { it.id }
          visibleRootBefore.forEach { source ->
            val dbRow = dbTopLevelPositions[source.id]
            if (dbRow != null) {
              rootPositionsBefore[source.id] = source.sourceType to dbRow.position
            }
          }

          affectedGroupFeedsBefore.keys.forEach { groupId ->
            val dbGroupPositions =
              feedGroupFeedQueries.feedsInGroupOrdered(groupId).executeAsList().associate {
                (it.feedId ?: "") to it.position
              }
            val groupMap = groupFeedPositionsBefore[groupId] ?: return@forEach
            groupMap.keys.toList().forEach { feedId ->
              dbGroupPositions[feedId]?.let { dbPos -> groupMap[feedId] = dbPos }
            }
          }
        }

        if (groupMembershipChange != null) {
          val affectedGroupIds = mutableSetOf<String>()
          val fromGroupId = groupMembershipChange.fromGroupId
          val toGroupId = groupMembershipChange.toGroupId
          val feedId = groupMembershipChange.feedId

          if (fromGroupId != null) {
            feedGroupFeedQueries.removeFeedFromGroup(feedId = feedId, feedGroupId = fromGroupId)
            feedGroupQueries.updateUpdatedAt(now, fromGroupId)
            affectedGroupIds.add(fromGroupId)
          }
          if (toGroupId != null) {
            feedGroupFeedQueries.addFeedToGroup(feedGroupId = toGroupId, feedId = feedId)
            feedGroupQueries.updateUpdatedAt(now, toGroupId)
            affectedGroupIds.add(toGroupId)
          }

          feedQueries.updateLastUpdatedAt(lastUpdatedAt = now, id = feedId)
          blockedWordsEvaluator.reconcileGroupMembershipChange(
            affectedFeedIds = listOf(feedId),
            affectedGroupIds = affectedGroupIds,
          )
        }

        if (isCustomActive) {
          val movedOutWhileStillGrouped =
            groupMembershipChange?.fromGroupId != null &&
              groupMembershipChange.toGroupId == null &&
              feedGroupFeedQueries
                .activeGroupIdsForFeed(groupMembershipChange.feedId)
                .executeAsList()
                .isNotEmpty()
          val beforeRootIds = visibleRootBefore.map { it.id }
          val afterRootIds = visibleRootAfter.map { it.id }
          if (beforeRootIds != afterRootIds) {
            val beforeRootPosMap = rootPositionsBefore.mapValues { it.value.second }
            val updatedRootPositions =
              computeUpdatedPositions(
                beforeIds = beforeRootIds,
                beforePositions = beforeRootPosMap,
                afterIds = afterRootIds,
              )
            visibleRootAfter.forEach { source ->
              if (movedOutWhileStillGrouped && source.id == groupMembershipChange.feedId) {
                return@forEach
              }
              val newPos = updatedRootPositions[source.id] ?: return@forEach
              val oldPos = beforeRootPosMap[source.id]
              val isNewlyInserted = oldPos == null
              if (isNewlyInserted || oldPos != newPos) {
                when (source.sourceType) {
                  SourceType.FeedGroup -> {
                    feedGroupQueries.updatePosition(
                      position = newPos,
                      updatedAt = now,
                      id = source.id,
                    )
                  }
                  SourceType.Feed -> {
                    feedQueries.updatePosition(
                      position = newPos,
                      lastUpdatedAt = now,
                      id = source.id,
                    )
                  }
                }
              }
            }
          }

          affectedGroupFeedsAfter.forEach { (groupId, afterFeeds) ->
            val skipTargetBecauseInsertedAtTop =
              groupMembershipChange?.insertAtTopOfTargetGroup == true &&
                groupMembershipChange.toGroupId == groupId
            if (skipTargetBecauseInsertedAtTop) return@forEach

            val beforeFeeds = affectedGroupFeedsBefore[groupId].orEmpty()
            val beforeIds = beforeFeeds.map { it.id }
            val afterIds = afterFeeds.map { it.id }
            if (beforeIds == afterIds) return@forEach
            val beforePosMap = groupFeedPositionsBefore[groupId].orEmpty()
            val updatedPositions =
              computeUpdatedPositions(
                beforeIds = beforeIds,
                beforePositions = beforePosMap,
                afterIds = afterIds,
              )
            var groupChanged = false
            afterFeeds.forEach { feed ->
              val newPos = updatedPositions[feed.id] ?: return@forEach
              val oldPos = beforePosMap[feed.id]
              if (oldPos == null || oldPos != newPos) {
                feedGroupFeedQueries.updateFeedPositionInGroup(
                  position = newPos,
                  feedGroupId = groupId,
                  feedId = feed.id,
                )
                groupChanged = true
              }
            }
            if (groupChanged) {
              feedGroupQueries.updateUpdatedAt(now, groupId)
            }
          }
        }
      }
    }
    if (groupMembershipChange != null) {
      widgetUpdater.updateUnreadWidget()
    }
  }

  suspend fun applyImportedSourcesOrder(
    topLevelSources: List<Pair<SourceType, String>>,
    groupFeeds: Map<String, List<String>>,
  ) {
    if (topLevelSources.isEmpty() && groupFeeds.isEmpty()) return
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        val existingMin = sourceQueries.minTopLevelPosition().executeAsOneOrNull()?.MIN
        val startPosition = (existingMin ?: topLevelSources.size.toDouble()) - topLevelSources.size

        topLevelSources.forEachIndexed { index, (type, id) ->
          val pos = startPosition + index.toDouble()
          when (type) {
            SourceType.FeedGroup -> {
              feedGroupQueries.updatePosition(position = pos, updatedAt = now, id = id)
            }
            SourceType.Feed -> {
              feedQueries.updatePosition(position = pos, lastUpdatedAt = now, id = id)
            }
          }
        }

        groupFeeds.forEach { (groupId, feedIds) ->
          feedIds.forEachIndexed { index, feedId ->
            feedGroupFeedQueries.upsertFeedInGroup(
              feedGroupId = groupId,
              feedId = feedId,
              position = index.toDouble(),
            )
          }
          feedGroupQueries.updateUpdatedAt(now, groupId)
        }
      }
    }
    widgetUpdater.updateUnreadWidget()
  }

  fun feedGroups(
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    orderBy: FeedsOrderBy = FeedsOrderBy.Latest,
    unreadOnly: Boolean = false,
  ): Flow<List<FeedGroup>> {
    return sourceRepository.feedGroups(
      postsAfter = postsAfter,
      postsUpperBound = postsUpperBound,
      orderBy = orderBy,
      unreadOnly = unreadOnly,
    )
  }

  fun feeds(
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    orderBy: FeedsOrderBy = FeedsOrderBy.Latest,
    unreadOnly: Boolean = false,
    hideGroupedFeeds: Boolean = false,
  ): PagingSource<Int, Feed> {
    return sourceRepository.feeds(
      postsAfter = postsAfter,
      postsUpperBound = postsUpperBound,
      orderBy = orderBy,
      unreadOnly = unreadOnly,
      hideGroupedFeeds = hideGroupedFeeds,
    )
  }

  fun feedsInGroups(
    groupIds: Set<String>,
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    orderBy: FeedsOrderBy = FeedsOrderBy.Latest,
    unreadOnly: Boolean = false,
  ): Flow<Map<String, List<Feed>>> {
    return sourceRepository.feedsInGroups(
      groupIds = groupIds,
      postsAfter = postsAfter,
      postsUpperBound = postsUpperBound,
      orderBy = orderBy,
      unreadOnly = unreadOnly,
    )
  }

  fun source(
    id: String,
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
  ): Flow<Source?> {
    return sourceRepository.source(id, postsAfter, postsUpperBound)
  }

  fun activeSourceNames(): Flow<Map<String, String>> {
    return sourceRepository.activeSourceNames()
  }

  fun searchSources(searchQuery: String): PagingSource<Int, Source> {
    return sourceRepository.searchSources(searchQuery)
  }

  fun allGroups(): PagingSource<Int, FeedGroup> {
    return feedGroupRepository.allGroups()
  }

  fun numberOfFeedGroups(): Flow<Long> {
    return feedGroupRepository.numberOfFeedGroups()
  }

  suspend fun groupByIds(ids: Set<String>): List<FeedGroup> {
    return feedGroupRepository.groupByIds(ids)
  }

  fun groupsByIdsFlow(ids: Set<String>): Flow<List<FeedGroup>> {
    return feedGroupRepository.groupsByIdsFlow(ids)
  }

  suspend fun updatedSourcePinnedPosition(sources: List<Source>) {
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        sources.forEachIndexed { index, source ->
          feedQueries.updatedPinnedPosition(
            pinnedPosition = index.toDouble(),
            id = source.id,
            lastUpdatedAt = now,
          )
          feedGroupQueries.updatedPinnedPosition(
            pinnedPosition = index.toDouble(),
            id = source.id,
            updatedAt = now,
          )
        }
      }
    }
  }

  fun unreadPostsCount(): Flow<Long> {
    return postQueries
      .unreadPostsCountInSource(
        isSourceIdsEmpty = true,
        sourceIds = emptyList(),
        after = Instant.DISTANT_PAST,
      )
      .asFlow()
      .mapToOne(dispatchersProvider.databaseRead)
      .distinctUntilChanged()
  }

  fun hasUnreadPostsInSource(
    activeSourceIds: List<String>,
    postsAfter: Instant = Instant.DISTANT_PAST,
  ): Flow<Boolean> {
    return postQueries
      .unreadPostsCountInSource(
        isSourceIdsEmpty = activeSourceIds.isEmpty(),
        sourceIds = activeSourceIds,
        after = postsAfter,
      )
      .asFlow()
      .mapToOne(dispatchersProvider.databaseRead)
      .map { it > 0 }
  }

  fun unreadSinceLastSync(
    sources: List<String>,
    postsAfter: Instant,
    postsUpperBound: Instant,
  ): Flow<UnreadSinceLastSync> {
    return postQueries
      .unreadSinceLastSync(
        isSourceIdsEmpty = sources.isEmpty(),
        sourceIds = sources,
        postsAfter = postsAfter,
        postsUpperBound = postsUpperBound,
        mapper = { count, feedHomepageLinks, feedIcons, feedShowFavIconSettings ->
          UnreadSinceLastSync(
            newArticleCount = count,
            hasNewArticles = count > 0,
            feedHomepageLinks =
              feedHomepageLinks.orEmpty().splitAndTrim(Constants.GROUP_CONCAT_SEPARATOR),
            feedIcons = feedIcons.orEmpty().splitAndTrim(Constants.GROUP_CONCAT_SEPARATOR),
            feedShowFavIconSettings = mapToFeedShowFavIconSettings(feedShowFavIconSettings),
          )
        },
      )
      .asFlow()
      .mapToOne(dispatchersProvider.databaseRead)
  }

  fun unreadSinceLastSyncPerFeed(
    sources: List<String>,
    postsAfter: Instant,
    postsUpperBound: Instant,
  ): Flow<List<UnreadSinceLastSyncPerFeed>> {
    return postQueries
      .unreadSinceLastSyncPerFeed(
        isSourceIdsEmpty = sources.isEmpty(),
        sourceIds = sources,
        postsAfter = postsAfter,
        postsUpperBound = postsUpperBound,
        mapper = { feedId, feedName, count, feedHomepageLink, feedIcon, showFeedFavIconStr ->
          UnreadSinceLastSyncPerFeed(
            feedId = feedId,
            feedName = feedName,
            newArticleCount = count,
            feedHomepageLink = feedHomepageLink,
            feedIcon = feedIcon,
            showFeedFavIcon =
              when (showFeedFavIconStr) {
                "true" -> true
                "false" -> false
                else -> true
              },
          )
        },
      )
      .asFlow()
      .mapToList(dispatchersProvider.databaseRead)
  }

  fun getReadingStatistics(period: StatisticsPeriod): Flow<ReadingStatistics> {
    return readingHistoryRepository.getReadingStatistics(period)
  }

  fun observeReadingProgress(): Flow<ReadingProgressSummary> {
    return readingHistoryRepository.observeReadingProgress()
  }

  suspend fun resetFeedsRefreshMetadata() {
    feedRepository.resetFeedsRefreshMetadata()
  }

  suspend fun clearSeedColors() {
    postRepository.clearSeedColors()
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

data class PostKey(val id: String, val sourceId: String)

data class GroupMembershipMove(
  val feedId: String,
  val fromGroupId: String?,
  val toGroupId: String?,
  val insertAtTopOfTargetGroup: Boolean = false,
)

internal fun computeUpdatedPositions(
  beforeIds: List<String>,
  beforePositions: Map<String, Double>,
  afterIds: List<String>,
): Map<String, Double> {
  if (afterIds.isEmpty()) return emptyMap()
  val beforeIdSet = beforeIds.toSet()
  val survivingAfterIds = afterIds.filter { it in beforeIdSet }
  val survivingBeforeIds = beforeIds.filter { it in survivingAfterIds.toSet() }
  val result = mutableMapOf<String, Double>()

  if (survivingAfterIds == survivingBeforeIds) {
    survivingAfterIds.forEach { id -> beforePositions[id]?.let { result[id] = it } }
  } else {
    val sortedSlots = survivingBeforeIds.mapNotNull { beforePositions[it] }.sorted()
    survivingAfterIds.forEachIndexed { index, id ->
      val pos = sortedSlots.getOrNull(index) ?: index.toDouble()
      result[id] = pos
    }
  }

  val insertedIndices = afterIds.indices.filter { afterIds[it] !in beforeIdSet }
  insertedIndices.forEach { idx ->
    val id = afterIds[idx]
    val beforeNeighborPos = (idx - 1 downTo 0).firstNotNullOfOrNull { result[afterIds[it]] }
    val afterNeighborPos =
      (idx + 1 until afterIds.size).firstNotNullOfOrNull { result[afterIds[it]] }
    val interpolated =
      when {
        beforeNeighborPos != null && afterNeighborPos != null -> {
          (beforeNeighborPos + afterNeighborPos) / 2.0
        }
        beforeNeighborPos != null -> beforeNeighborPos + 1.0
        afterNeighborPos != null -> afterNeighborPos - 1.0
        else -> 0.0
      }
    result[id] = interpolated
  }

  ensureStrictlyIncreasingPositions(afterIds, result)

  return result
}

private fun ensureStrictlyIncreasingPositions(
  orderedIds: List<String>,
  positions: MutableMap<String, Double>,
) {
  if (orderedIds.size < 2) return
  var i = 0
  while (i < orderedIds.size - 1) {
    val startPos = positions[orderedIds[i]]
    val nextPos = positions[orderedIds[i + 1]]
    if (startPos == null || nextPos == null) {
      i += 1
      continue
    }
    if (nextPos > startPos) {
      i += 1
      continue
    }
    var end = i + 1
    while (end + 1 < orderedIds.size) {
      val prev = positions[orderedIds[end]] ?: break
      val candidate = positions[orderedIds[end + 1]] ?: break
      if (candidate <= startPos || candidate <= prev) {
        end += 1
      } else {
        break
      }
    }
    val upper = if (end + 1 < orderedIds.size) positions[orderedIds[end + 1]] else null
    val count = end - i + 1
    if (upper != null && upper > startPos) {
      val step = (upper - startPos) / count
      for (k in 0 until count) {
        positions[orderedIds[i + k]] = startPos + k * step
      }
    } else {
      for (k in 0 until count) {
        positions[orderedIds[i + k]] = startPos + k.toDouble()
      }
    }
    i = end + 1
  }

  val isStrictlyIncreasing =
    (1 until orderedIds.size).all { idx ->
      val prev = positions[orderedIds[idx - 1]]
      val curr = positions[orderedIds[idx]]
      prev != null && curr != null && curr > prev
    }
  if (!isStrictlyIncreasing) {
    orderedIds.forEachIndexed { index, id -> positions[id] = index.toDouble() }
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

private data class PreparedPostUpsert(
  val postId: String,
  val postPayload: PostPayload,
  val rawContentPlainText: String,
  val htmlContentPlainText: String?,
  val rawContentReadingTime: Int,
  val htmlContentReadingTime: Int?,
)

private class EmptyPagingSource<Value : Any> : PagingSource<Int, Value>() {
  override fun getRefreshKey(state: PagingState<Int, Value>): Int? = null

  override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Value> {
    return LoadResult.Page(data = emptyList(), prevKey = null, nextKey = null)
  }
}
