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
import app.cash.sqldelight.Query
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.Post
import dev.sasikanth.rss.reader.core.model.local.PostFlag
import dev.sasikanth.rss.reader.core.model.local.PostsSortOrder
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.SearchAuthor
import dev.sasikanth.rss.reader.core.model.local.SearchFilters
import dev.sasikanth.rss.reader.core.model.local.SearchReadStatus
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.core.model.local.UnreadSinceLastSync
import dev.sasikanth.rss.reader.core.model.local.UnreadSinceLastSyncPerFeed
import dev.sasikanth.rss.reader.data.database.PostQueries
import dev.sasikanth.rss.reader.data.database.PostSearchFTSQueries
import dev.sasikanth.rss.reader.data.database.ReadOnlyQueryPagingSource
import dev.sasikanth.rss.reader.data.database.ReadingHistoryQueries
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.data.utils.Constants
import dev.sasikanth.rss.reader.data.utils.balancedDayAnchor
import dev.sasikanth.rss.reader.data.utils.balancedDayStart
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class PostRepository(
  private val postQueries: PostQueries,
  private val postSearchFTSQueries: PostSearchFTSQueries,
  private val readingHistoryQueries: ReadingHistoryQueries,
  private val transactionRunner: TransactionRunner,
  private val widgetUpdater: WidgetUpdater,
  private val dispatchersProvider: DispatchersProvider,
) {

  private companion object {
    const val SQLITE_BATCH_SIZE = 990
  }

  private val postReadStateStore =
    PostReadStateStore(
      transactionRunner = transactionRunner,
      postQueries = postQueries,
      readingHistoryQueries = readingHistoryQueries,
      widgetUpdater = widgetUpdater,
      dispatchersProvider = dispatchersProvider,
    )

  private val postSearchStore =
    PostSearchStore(
      postSearchFTSQueries = postSearchFTSQueries,
      dispatchersProvider = dispatchersProvider,
    )

  suspend fun postsCountForFeed(feedId: String): Long {
    return withContext(dispatchersProvider.databaseRead) {
      postQueries.countPostsForFeed(feedId).executeAsOne()
    }
  }

  suspend fun allPostsCount(
    activeSourceIds: List<String>,
    unreadOnly: Boolean? = null,
    after: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    sessionPostIds: List<String> = emptyList(),
  ): Long? {
    return withContext(dispatchersProvider.databaseRead) {
      val query =
        if (unreadOnly == true) {
          postQueries.unreadPostsCount(
            postsAfter = after,
            postsUpperBound = postsUpperBound,
            isSourceIdsEmpty = activeSourceIds.isEmpty(),
            sourceIds = activeSourceIds,
            hasSessionPostIds = if (sessionPostIds.isNotEmpty()) 1L else 0L,
            sessionPostIds = sessionPostIds,
          )
        } else {
          postQueries.allPostsCount(
            isSourceIdsEmpty = activeSourceIds.isEmpty(),
            sourceIds = activeSourceIds,
            unreadOnly = unreadOnly,
            postsAfter = after,
            postsUpperBound = postsUpperBound,
            sessionPostIds = sessionPostIds,
          )
        }
      query.executeAsOneOrNull()
    }
  }

  fun allPosts(
    activeSourceIds: List<String>,
    postsSortOrder: PostsSortOrder,
    unreadOnly: Boolean? = null,
    after: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    sessionPostIds: List<String> = emptyList(),
    groupFeedsByWebsite: Boolean = false,
  ): PagingSource<Int, ResolvedPost> {
    val isUnreadOnly = unreadOnly == true
    val hasSessionPostIds = if (sessionPostIds.isNotEmpty()) 1L else 0L
    val balancedPosts = { limit: Long, offset: Long ->
      postQueries.allPostsBalanced(
        dayAnchor = balancedDayAnchor().toEpochMilliseconds(),
        groupFeedsByWebsite = if (groupFeedsByWebsite) 1L else 0L,
        postsAfter = after,
        postsUpperBound = postsUpperBound,
        isSourceIdsEmpty = activeSourceIds.isEmpty(),
        sourceIds = activeSourceIds,
        unreadOnly = unreadOnly,
        limit = limit,
        offset = offset,
        sessionPostIds = sessionPostIds,
        mapper = ::mapToResolvedPost,
      )
    }
    return ReadOnlyQueryPagingSource(
      countQuery =
        if (isUnreadOnly) {
          postQueries.unreadPostsCount(
            postsAfter = after,
            postsUpperBound = postsUpperBound,
            isSourceIdsEmpty = activeSourceIds.isEmpty(),
            sourceIds = activeSourceIds,
            hasSessionPostIds = hasSessionPostIds,
            sessionPostIds = sessionPostIds,
          )
        } else {
          postQueries.allPostsCount(
            isSourceIdsEmpty = activeSourceIds.isEmpty(),
            sourceIds = activeSourceIds,
            unreadOnly = unreadOnly,
            postsAfter = after,
            postsUpperBound = postsUpperBound,
            sessionPostIds = sessionPostIds,
          )
        },
      context = dispatchersProvider.databaseRead,
      queryProvider = { limit, offset ->
        if (isUnreadOnly) {
          val useDirectUnreadQuery =
            sessionPostIds.isEmpty() && !postQueries.hasUnreadSessionPosts().executeAsOne()
          if (useDirectUnreadQuery) {
            when (postsSortOrder) {
              PostsSortOrder.Latest ->
                postQueries.unreadPostsLatestDirect(
                  postsAfter = after,
                  postsUpperBound = postsUpperBound,
                  isSourceIdsEmpty = activeSourceIds.isEmpty(),
                  sourceIds = activeSourceIds,
                  limit = limit,
                  offset = offset,
                  mapper = ::mapToResolvedPost,
                )
              PostsSortOrder.Oldest ->
                postQueries.unreadPostsOldestDirect(
                  postsAfter = after,
                  postsUpperBound = postsUpperBound,
                  isSourceIdsEmpty = activeSourceIds.isEmpty(),
                  sourceIds = activeSourceIds,
                  limit = limit,
                  offset = offset,
                  mapper = ::mapToResolvedPost,
                )
              PostsSortOrder.AddedLatest ->
                postQueries.unreadPostsAddedLatestDirect(
                  postsAfter = after,
                  postsUpperBound = postsUpperBound,
                  isSourceIdsEmpty = activeSourceIds.isEmpty(),
                  sourceIds = activeSourceIds,
                  limit = limit,
                  offset = offset,
                  mapper = ::mapToResolvedPost,
                )
              PostsSortOrder.AddedOldest ->
                postQueries.unreadPostsAddedOldestDirect(
                  postsAfter = after,
                  postsUpperBound = postsUpperBound,
                  isSourceIdsEmpty = activeSourceIds.isEmpty(),
                  sourceIds = activeSourceIds,
                  limit = limit,
                  offset = offset,
                  mapper = ::mapToResolvedPost,
                )
              PostsSortOrder.Balanced -> balancedPosts(limit, offset)
            }
          } else {
            when (postsSortOrder) {
              PostsSortOrder.Latest ->
                postQueries.unreadPostsLatest(
                  postsAfter = after,
                  postsUpperBound = postsUpperBound,
                  isSourceIdsEmpty = activeSourceIds.isEmpty(),
                  sourceIds = activeSourceIds,
                  hasSessionPostIds = hasSessionPostIds,
                  sessionPostIds = sessionPostIds,
                  limit = limit,
                  offset = offset,
                  mapper = ::mapToResolvedPost,
                )
              PostsSortOrder.Oldest ->
                postQueries.unreadPostsOldest(
                  postsAfter = after,
                  postsUpperBound = postsUpperBound,
                  isSourceIdsEmpty = activeSourceIds.isEmpty(),
                  sourceIds = activeSourceIds,
                  hasSessionPostIds = hasSessionPostIds,
                  sessionPostIds = sessionPostIds,
                  limit = limit,
                  offset = offset,
                  mapper = ::mapToResolvedPost,
                )
              PostsSortOrder.AddedLatest ->
                postQueries.unreadPostsAddedLatest(
                  postsAfter = after,
                  postsUpperBound = postsUpperBound,
                  isSourceIdsEmpty = activeSourceIds.isEmpty(),
                  sourceIds = activeSourceIds,
                  hasSessionPostIds = hasSessionPostIds,
                  sessionPostIds = sessionPostIds,
                  limit = limit,
                  offset = offset,
                  mapper = ::mapToResolvedPost,
                )
              PostsSortOrder.AddedOldest ->
                postQueries.unreadPostsAddedOldest(
                  postsAfter = after,
                  postsUpperBound = postsUpperBound,
                  isSourceIdsEmpty = activeSourceIds.isEmpty(),
                  sourceIds = activeSourceIds,
                  hasSessionPostIds = hasSessionPostIds,
                  sessionPostIds = sessionPostIds,
                  limit = limit,
                  offset = offset,
                  mapper = ::mapToResolvedPost,
                )
              PostsSortOrder.Balanced -> balancedPosts(limit, offset)
            }
          }
        } else {
          when (postsSortOrder) {
            PostsSortOrder.Latest ->
              postQueries.allPostsLatest(
                postsAfter = after,
                postsUpperBound = postsUpperBound,
                isSourceIdsEmpty = activeSourceIds.isEmpty(),
                sourceIds = activeSourceIds,
                unreadOnly = unreadOnly,
                limit = limit,
                offset = offset,
                sessionPostIds = sessionPostIds,
                mapper = ::mapToResolvedPost,
              )
            PostsSortOrder.Oldest ->
              postQueries.allPostsOldest(
                postsAfter = after,
                postsUpperBound = postsUpperBound,
                isSourceIdsEmpty = activeSourceIds.isEmpty(),
                sourceIds = activeSourceIds,
                unreadOnly = unreadOnly,
                limit = limit,
                offset = offset,
                sessionPostIds = sessionPostIds,
                mapper = ::mapToResolvedPost,
              )
            PostsSortOrder.AddedLatest ->
              postQueries.allPostsAddedLatest(
                postsAfter = after,
                postsUpperBound = postsUpperBound,
                isSourceIdsEmpty = activeSourceIds.isEmpty(),
                sourceIds = activeSourceIds,
                unreadOnly = unreadOnly,
                limit = limit,
                offset = offset,
                sessionPostIds = sessionPostIds,
                mapper = ::mapToResolvedPost,
              )
            PostsSortOrder.AddedOldest ->
              postQueries.allPostsAddedOldest(
                postsAfter = after,
                postsUpperBound = postsUpperBound,
                isSourceIdsEmpty = activeSourceIds.isEmpty(),
                sourceIds = activeSourceIds,
                unreadOnly = unreadOnly,
                limit = limit,
                offset = offset,
                sessionPostIds = sessionPostIds,
                mapper = ::mapToResolvedPost,
              )
            PostsSortOrder.Balanced -> balancedPosts(limit, offset)
          }
        }
      },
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
    groupFeedsByWebsite: Boolean = false,
  ): Flow<List<ResolvedPost>> {
    return featuredPostsQuery(
        activeSourceIds = activeSourceIds,
        postsSortOrder = postsSortOrder,
        unreadOnly = unreadOnly,
        after = after,
        featuredPostsAfter = featuredPostsAfter,
        postsUpperBound = postsUpperBound,
        limit = limit,
        sessionPostIds = sessionPostIds,
        groupFeedsByWebsite = groupFeedsByWebsite,
      )
      .asFlow()
      .mapToList(dispatchersProvider.databaseRead)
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
    groupFeedsByWebsite: Boolean = false,
  ): List<ResolvedPost> {
    return withContext(dispatchersProvider.databaseRead) {
      featuredPostsQuery(
          activeSourceIds = activeSourceIds,
          postsSortOrder = postsSortOrder,
          unreadOnly = unreadOnly,
          after = after,
          featuredPostsAfter = featuredPostsAfter,
          postsUpperBound = postsUpperBound,
          limit = limit,
          sessionPostIds = sessionPostIds,
          groupFeedsByWebsite = groupFeedsByWebsite,
        )
        .executeAsList()
    }
  }

  private fun featuredPostsQuery(
    activeSourceIds: List<String>,
    postsSortOrder: PostsSortOrder,
    unreadOnly: Boolean?,
    after: Instant,
    featuredPostsAfter: Instant,
    postsUpperBound: Instant,
    limit: Long,
    sessionPostIds: List<String>,
    groupFeedsByWebsite: Boolean,
  ): Query<ResolvedPost> {
    return when (postsSortOrder) {
      PostsSortOrder.Latest ->
        postQueries.featuredPostsLatest(
          featuredPostsAfter = featuredPostsAfter,
          postsAfter = after,
          postsUpperBound = postsUpperBound,
          isSourceIdsEmpty = activeSourceIds.isEmpty(),
          sourceIds = activeSourceIds,
          unreadOnly = unreadOnly,
          limit = limit,
          sessionPostIds = sessionPostIds,
          mapper = ::mapToResolvedPost,
        )
      PostsSortOrder.Oldest ->
        postQueries.featuredPostsOldest(
          featuredPostsAfter = featuredPostsAfter,
          postsAfter = after,
          postsUpperBound = postsUpperBound,
          isSourceIdsEmpty = activeSourceIds.isEmpty(),
          sourceIds = activeSourceIds,
          unreadOnly = unreadOnly,
          limit = limit,
          sessionPostIds = sessionPostIds,
          mapper = ::mapToResolvedPost,
        )
      PostsSortOrder.AddedLatest ->
        postQueries.featuredPostsAddedLatest(
          featuredPostsAfter = featuredPostsAfter,
          postsAfter = after,
          postsUpperBound = postsUpperBound,
          isSourceIdsEmpty = activeSourceIds.isEmpty(),
          sourceIds = activeSourceIds,
          unreadOnly = unreadOnly,
          limit = limit,
          sessionPostIds = sessionPostIds,
          mapper = ::mapToResolvedPost,
        )
      PostsSortOrder.AddedOldest ->
        postQueries.featuredPostsAddedOldest(
          featuredPostsAfter = featuredPostsAfter,
          postsAfter = after,
          postsUpperBound = postsUpperBound,
          isSourceIdsEmpty = activeSourceIds.isEmpty(),
          sourceIds = activeSourceIds,
          unreadOnly = unreadOnly,
          limit = limit,
          sessionPostIds = sessionPostIds,
          mapper = ::mapToResolvedPost,
        )
      PostsSortOrder.Balanced ->
        postQueries.featuredPostsBalanced(
          dayAnchor = balancedDayAnchor().toEpochMilliseconds(),
          featuredDayStart = balancedDayStart(featuredPostsAfter),
          groupFeedsByWebsite = if (groupFeedsByWebsite) 1L else 0L,
          featuredPostsAfter = featuredPostsAfter,
          postsAfter = after,
          postsUpperBound = postsUpperBound,
          isSourceIdsEmpty = activeSourceIds.isEmpty(),
          sourceIds = activeSourceIds,
          unreadOnly = unreadOnly,
          limit = limit,
          sessionPostIds = sessionPostIds,
          mapper = ::mapToResolvedPost,
        )
    }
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
    groupFeedsByWebsite: Boolean = false,
  ): PagingSource<Int, ResolvedPost> {
    return ReadOnlyQueryPagingSource(
      countQuery =
        if (postsSortOrder == PostsSortOrder.Balanced) {
          postQueries.nonFeaturedPostsCountBalanced(
            dayAnchor = balancedDayAnchor().toEpochMilliseconds(),
            featuredDayStart = balancedDayStart(featuredPostsAfter),
            groupFeedsByWebsite = if (groupFeedsByWebsite) 1L else 0L,
            featuredPostsAfter = featuredPostsAfter,
            postsAfter = after,
            postsUpperBound = postsUpperBound,
            isSourceIdsEmpty = activeSourceIds.isEmpty(),
            sourceIds = activeSourceIds,
            unreadOnly = unreadOnly,
            numberOfFeaturedPosts = numberOfFeaturedPosts,
            sessionPostIds = sessionPostIds,
          )
        } else {
          postQueries.nonFeaturedPostsCount(
            featuredPostsAfter = featuredPostsAfter,
            postsAfter = after,
            postsUpperBound = postsUpperBound,
            isSourceIdsEmpty = activeSourceIds.isEmpty(),
            sourceIds = activeSourceIds,
            unreadOnly = unreadOnly,
            numberOfFeaturedPosts = numberOfFeaturedPosts,
            postsSortOrder = postsSortOrder.name,
            sessionPostIds = sessionPostIds,
          )
        },
      context = dispatchersProvider.databaseRead,
      queryProvider = { limit, offset ->
        when (postsSortOrder) {
          PostsSortOrder.Latest ->
            postQueries.nonFeaturedPostsLatest(
              featuredPostsAfter = featuredPostsAfter,
              postsAfter = after,
              postsUpperBound = postsUpperBound,
              isSourceIdsEmpty = activeSourceIds.isEmpty(),
              sourceIds = activeSourceIds,
              unreadOnly = unreadOnly,
              numberOfFeaturedPosts = numberOfFeaturedPosts,
              limit = limit,
              offset = offset,
              sessionPostIds = sessionPostIds,
              mapper = ::mapToResolvedPost,
            )
          PostsSortOrder.Oldest ->
            postQueries.nonFeaturedPostsOldest(
              featuredPostsAfter = featuredPostsAfter,
              postsAfter = after,
              postsUpperBound = postsUpperBound,
              isSourceIdsEmpty = activeSourceIds.isEmpty(),
              sourceIds = activeSourceIds,
              unreadOnly = unreadOnly,
              numberOfFeaturedPosts = numberOfFeaturedPosts,
              limit = limit,
              offset = offset,
              sessionPostIds = sessionPostIds,
              mapper = ::mapToResolvedPost,
            )
          PostsSortOrder.AddedLatest ->
            postQueries.nonFeaturedPostsAddedLatest(
              featuredPostsAfter = featuredPostsAfter,
              postsAfter = after,
              postsUpperBound = postsUpperBound,
              isSourceIdsEmpty = activeSourceIds.isEmpty(),
              sourceIds = activeSourceIds,
              unreadOnly = unreadOnly,
              numberOfFeaturedPosts = numberOfFeaturedPosts,
              limit = limit,
              offset = offset,
              sessionPostIds = sessionPostIds,
              mapper = ::mapToResolvedPost,
            )
          PostsSortOrder.AddedOldest ->
            postQueries.nonFeaturedPostsAddedOldest(
              featuredPostsAfter = featuredPostsAfter,
              postsAfter = after,
              postsUpperBound = postsUpperBound,
              isSourceIdsEmpty = activeSourceIds.isEmpty(),
              sourceIds = activeSourceIds,
              unreadOnly = unreadOnly,
              numberOfFeaturedPosts = numberOfFeaturedPosts,
              limit = limit,
              offset = offset,
              sessionPostIds = sessionPostIds,
              mapper = ::mapToResolvedPost,
            )
          PostsSortOrder.Balanced ->
            postQueries.nonFeaturedPostsBalanced(
              dayAnchor = balancedDayAnchor().toEpochMilliseconds(),
              featuredDayStart = balancedDayStart(featuredPostsAfter).toEpochMilliseconds(),
              groupFeedsByWebsite = if (groupFeedsByWebsite) 1L else 0L,
              featuredPostsAfter = featuredPostsAfter,
              postsAfter = after,
              postsUpperBound = postsUpperBound,
              isSourceIdsEmpty = activeSourceIds.isEmpty(),
              sourceIds = activeSourceIds,
              unreadOnly = unreadOnly,
              numberOfFeaturedPosts = numberOfFeaturedPosts,
              limit = limit,
              offset = offset,
              sessionPostIds = sessionPostIds,
              mapper = ::mapToResolvedPost,
            )
        }
      },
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
    groupFeedsByWebsite: Boolean = false,
  ): Int? {
    return withContext(dispatchersProvider.databaseRead) {
      val post =
        if (sourceId != null) {
          postQueries.post(id = postId, sourceId = sourceId, mapper = ::Post).executeAsOneOrNull()
        } else {
          postQueries.postById(id = postId, mapper = ::Post).executeAsList().firstOrNull()
        } ?: return@withContext null

      val query =
        when (postsSortOrder) {
          PostsSortOrder.Latest ->
            postQueries.postPositionLatest(
              postId = postId,
              isSourceIdsEmpty = activeSourceIds.isEmpty(),
              sourceIds = activeSourceIds,
              unreadOnly = unreadOnly,
              postsAfter = after,
              postsUpperBound = postsUpperBound,
              postDate = post.postDate,
              postCreatedAt = post.createdAt,
              sessionPostIds = sessionPostIds,
            )
          PostsSortOrder.Oldest ->
            postQueries.postPositionOldest(
              postId = postId,
              isSourceIdsEmpty = activeSourceIds.isEmpty(),
              sourceIds = activeSourceIds,
              unreadOnly = unreadOnly,
              postsAfter = after,
              postsUpperBound = postsUpperBound,
              postDate = post.postDate,
              postCreatedAt = post.createdAt,
              sessionPostIds = sessionPostIds,
            )
          PostsSortOrder.AddedLatest ->
            postQueries.postPositionAddedLatest(
              postId = postId,
              isSourceIdsEmpty = activeSourceIds.isEmpty(),
              sourceIds = activeSourceIds,
              unreadOnly = unreadOnly,
              postsAfter = after,
              postsUpperBound = postsUpperBound,
              postDate = post.postDate,
              postCreatedAt = post.createdAt,
              sessionPostIds = sessionPostIds,
            )
          PostsSortOrder.AddedOldest ->
            postQueries.postPositionAddedOldest(
              postId = postId,
              isSourceIdsEmpty = activeSourceIds.isEmpty(),
              sourceIds = activeSourceIds,
              unreadOnly = unreadOnly,
              postsAfter = after,
              postsUpperBound = postsUpperBound,
              postDate = post.postDate,
              postCreatedAt = post.createdAt,
              sessionPostIds = sessionPostIds,
            )
          PostsSortOrder.Balanced ->
            postQueries.postPositionBalanced(
              dayAnchor = balancedDayAnchor().toEpochMilliseconds(),
              anchorDayStart = balancedDayStart(post.postDate),
              groupFeedsByWebsite = if (groupFeedsByWebsite) 1L else 0L,
              postId = postId,
              postSourceId = sourceId,
              isSourceIdsEmpty = activeSourceIds.isEmpty(),
              sourceIds = activeSourceIds,
              unreadOnly = unreadOnly,
              postsAfter = after,
              postsUpperBound = postsUpperBound,
              sessionPostIds = sessionPostIds,
            )
        }

      query.executeAsOneOrNull()?.toInt()
    }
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
    groupFeedsByWebsite: Boolean = false,
  ): Int? {
    return withContext(dispatchersProvider.databaseRead) {
      val post =
        if (sourceId != null) {
          postQueries.post(id = postId, sourceId = sourceId, mapper = ::Post).executeAsOneOrNull()
        } else {
          postQueries.postById(id = postId, mapper = ::Post).executeAsList().firstOrNull()
        } ?: return@withContext null

      val query =
        when (postsSortOrder) {
          PostsSortOrder.Latest ->
            postQueries.nonFeaturedPostPositionLatest(
              postId = postId,
              featuredPostsAfter = featuredPostsAfter,
              postsAfter = after,
              postsUpperBound = postsUpperBound,
              numberOfFeaturedPosts = numberOfFeaturedPosts,
              isSourceIdsEmpty = activeSourceIds.isEmpty(),
              sourceIds = activeSourceIds,
              unreadOnly = unreadOnly,
              postDate = post.postDate,
              postCreatedAt = post.createdAt,
              sessionPostIds = sessionPostIds,
            )
          PostsSortOrder.Oldest ->
            postQueries.nonFeaturedPostPositionOldest(
              postId = postId,
              featuredPostsAfter = featuredPostsAfter,
              postsAfter = after,
              postsUpperBound = postsUpperBound,
              numberOfFeaturedPosts = numberOfFeaturedPosts,
              isSourceIdsEmpty = activeSourceIds.isEmpty(),
              sourceIds = activeSourceIds,
              unreadOnly = unreadOnly,
              postDate = post.postDate,
              postCreatedAt = post.createdAt,
              sessionPostIds = sessionPostIds,
            )
          PostsSortOrder.AddedLatest ->
            postQueries.nonFeaturedPostPositionAddedLatest(
              postId = postId,
              featuredPostsAfter = featuredPostsAfter,
              postsAfter = after,
              postsUpperBound = postsUpperBound,
              numberOfFeaturedPosts = numberOfFeaturedPosts,
              isSourceIdsEmpty = activeSourceIds.isEmpty(),
              sourceIds = activeSourceIds,
              unreadOnly = unreadOnly,
              postDate = post.postDate,
              postCreatedAt = post.createdAt,
              sessionPostIds = sessionPostIds,
            )
          PostsSortOrder.AddedOldest ->
            postQueries.nonFeaturedPostPositionAddedOldest(
              postId = postId,
              featuredPostsAfter = featuredPostsAfter,
              postsAfter = after,
              postsUpperBound = postsUpperBound,
              numberOfFeaturedPosts = numberOfFeaturedPosts,
              isSourceIdsEmpty = activeSourceIds.isEmpty(),
              sourceIds = activeSourceIds,
              unreadOnly = unreadOnly,
              postDate = post.postDate,
              postCreatedAt = post.createdAt,
              sessionPostIds = sessionPostIds,
            )
          PostsSortOrder.Balanced ->
            postQueries.nonFeaturedPostPositionBalanced(
              dayAnchor = balancedDayAnchor().toEpochMilliseconds(),
              featuredDayStart = balancedDayStart(featuredPostsAfter).toEpochMilliseconds(),
              anchorDayStart = balancedDayStart(post.postDate).toEpochMilliseconds(),
              groupFeedsByWebsite = if (groupFeedsByWebsite) 1L else 0L,
              postId = postId,
              postSourceId = sourceId,
              featuredPostsAfter = featuredPostsAfter,
              postsAfter = after,
              postsUpperBound = postsUpperBound,
              numberOfFeaturedPosts = numberOfFeaturedPosts,
              isSourceIdsEmpty = activeSourceIds.isEmpty(),
              sourceIds = activeSourceIds,
              unreadOnly = unreadOnly,
              sessionPostIds = sessionPostIds,
            )
        }

      query.executeAsOneOrNull()?.toInt()
    }
  }

  suspend fun postOrNull(postId: String): Post? {
    return withContext(dispatchersProvider.databaseRead) {
      postQueries.postById(postId, ::Post).executeAsList().firstOrNull()
    }
  }

  suspend fun resolvedPostById(postId: String): ResolvedPost? {
    return withContext(dispatchersProvider.databaseRead) {
      postQueries.resolvedPostById(id = postId, mapper = ::mapToResolvedPost).executeAsOneOrNull()
    }
  }

  suspend fun hasPost(id: String): Boolean {
    return withContext(dispatchersProvider.databaseRead) {
      postQueries.postById(id).executeAsOneOrNull() != null
    }
  }

  suspend fun postsWithImagesAndNoSeedColor(limit: Long): List<ResolvedPost> {
    return withContext(dispatchersProvider.databaseRead) {
      postQueries
        .postsWithImagesAndNoSeedColor(limit = limit, mapper = ::mapToResolvedPost)
        .executeAsList()
    }
  }

  suspend fun postsByLinks(links: Set<String>): List<Post> {
    if (links.isEmpty()) return emptyList()
    return withContext(dispatchersProvider.databaseRead) {
      links.chunked(SQLITE_BATCH_SIZE).flatMap { chunk ->
        postQueries.postsByLinks(chunk, ::Post).executeAsList()
      }
    }
  }

  suspend fun postsByIds(postIds: Set<String>): List<Post> {
    if (postIds.isEmpty()) return emptyList()
    return withContext(dispatchersProvider.databaseRead) {
      postIds.chunked(SQLITE_BATCH_SIZE).flatMap { chunk ->
        postQueries.postsByIds(chunk, ::Post).executeAsList()
      }
    }
  }

  suspend fun updateAudioProgress(postId: String, audioProgress: Long, audioDuration: Long) {
    withContext(dispatchersProvider.databaseWrite) {
      postQueries.updateAudioProgress(
        audioProgress = audioProgress,
        audioDuration = audioDuration,
        id = postId,
      )
    }
  }

  suspend fun totalPostsCount(): Long {
    return withContext(dispatchersProvider.databaseRead) {
      postQueries.totalPostsCount().executeAsOne()
    }
  }

  suspend fun totalUnreadPostsCount(): Long {
    return withContext(dispatchersProvider.databaseRead) {
      postQueries.totalUnreadPostsCount().executeAsOne()
    }
  }

  suspend fun clearSeedColors() {
    withContext(dispatchersProvider.databaseWrite) { postQueries.clearSeedColors() }
  }

  suspend fun updatePostReadStatus(read: Boolean, id: String, recordHistory: Boolean = true) =
    postReadStateStore.updatePostReadStatus(read, id, recordHistory)

  suspend fun updatePostReadStatus(
    postIds: Set<String>,
    read: Boolean,
    recordHistory: Boolean = true,
  ) = postReadStateStore.updatePostReadStatus(postIds, read, recordHistory)

  suspend fun updateSeedColors(updates: Map<String, Int>) =
    postReadStateStore.updateSeedColors(updates)

  suspend fun markPostsAsRead(postsAfter: Instant = Instant.DISTANT_PAST) =
    postReadStateStore.markPostsAsRead(postsAfter)

  suspend fun markPostsAsReadOnScroll(postIds: Set<String>, pinInUnreadSession: Boolean) =
    postReadStateStore.markPostsAsReadOnScroll(postIds, pinInUnreadSession)

  suspend fun clearUnreadSessionPosts() = postReadStateStore.clearUnreadSessionPosts()

  suspend fun markPostsInFeedAsRead(
    feedIds: List<String>,
    postsAfter: Instant = Instant.DISTANT_PAST,
  ) = postReadStateStore.markPostsInFeedAsRead(feedIds, postsAfter)

  suspend fun updatePostReadStatusByKeys(posts: Set<PostKey>, read: Boolean) =
    postReadStateStore.updatePostReadStatusByKeys(posts, read)

  fun unreadPostsCount(): Flow<Long> = postReadStateStore.unreadPostsCount()

  fun hasUnreadPostsInSource(
    activeSourceIds: List<String>,
    postsAfter: Instant = Instant.DISTANT_PAST,
  ): Flow<Boolean> = postReadStateStore.hasUnreadPostsInSource(activeSourceIds, postsAfter)

  fun unreadSinceLastSync(
    sources: List<String>,
    postsAfter: Instant,
    postsUpperBound: Instant,
  ): Flow<UnreadSinceLastSync> =
    postReadStateStore.unreadSinceLastSync(sources, postsAfter, postsUpperBound)

  fun unreadSinceLastSyncPerFeed(
    sources: List<String>,
    postsAfter: Instant,
    postsUpperBound: Instant,
  ): Flow<List<UnreadSinceLastSyncPerFeed>> =
    postReadStateStore.unreadSinceLastSyncPerFeed(sources, postsAfter, postsUpperBound)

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
    unreadOnly: Boolean? = null,
    sessionPostIds: List<String> = emptyList(),
    groupFeedsByWebsite: Boolean = false,
  ): Set<PostKey> =
    postReadStateStore.markPostsAboveAsRead(
      postId,
      postSourceId,
      postDate,
      postCreatedAt,
      activeSourceIds,
      postsSortOrder,
      postsAfter,
      postsUpperBound,
      featuredPosts,
      unreadOnly = unreadOnly,
      sessionPostIds = sessionPostIds,
      groupFeedsByWebsite = groupFeedsByWebsite,
    )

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
    unreadOnly: Boolean? = null,
    sessionPostIds: List<String> = emptyList(),
    groupFeedsByWebsite: Boolean = false,
  ): Set<PostKey> =
    postReadStateStore.markPostsBelowAsRead(
      postId,
      postSourceId,
      postDate,
      postCreatedAt,
      activeSourceIds,
      postsSortOrder,
      postsAfter,
      postsUpperBound,
      featuredPosts,
      unreadOnly = unreadOnly,
      sessionPostIds = sessionPostIds,
      groupFeedsByWebsite = groupFeedsByWebsite,
    )

  suspend fun searchAuthors(
    query: String = "",
    searchQuery: String = "",
    sourceIds: List<String> = emptyList(),
    filters: SearchFilters = SearchFilters.DEFAULT,
    sessionPostIds: List<String> = emptyList(),
    now: Instant = Clock.System.now(),
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
    limit: Long = 50L,
  ): List<SearchAuthor> =
    postSearchStore.searchAuthors(
      query,
      searchQuery,
      sourceIds,
      filters,
      sessionPostIds,
      now,
      timeZone,
      limit,
    )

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
    timeZone: TimeZone = TimeZone.currentSystemDefault(),
  ): PagingSource<Int, ResolvedPost> =
    postSearchStore.search(
      searchQuery,
      sortOrder,
      sourceIds,
      filters,
      sessionPostIds,
      now,
      timeZone,
    )

  private fun mapToResolvedPost(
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
    remoteId: String?,
    feedName: String,
    feedIcon: String,
    feedHomepageLink: String,
    alwaysFetchFullArticle: Boolean,
    showFeedFavIcon: Boolean,
    feedContentReadingTime: Long?,
    articleContentReadingTime: Long?,
    seedColor: Long?,
    audioProgress: Long,
    audioDuration: Long,
    feedCoverArtUrl: String?,
    feedLink: String,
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
      alwaysFetchFullArticle = alwaysFetchFullArticle,
      showFeedFavIcon = showFeedFavIcon,
      feedContentReadingTime = feedContentReadingTime?.toInt(),
      articleContentReadingTime = articleContentReadingTime?.toInt(),
      seedColor = seedColor?.toInt(),
      remoteId = remoteId,
      audioProgress = audioProgress,
      audioDuration = audioDuration,
      feedCoverArtUrl = feedCoverArtUrl,
      feedLink = feedLink,
    )
  }
}
