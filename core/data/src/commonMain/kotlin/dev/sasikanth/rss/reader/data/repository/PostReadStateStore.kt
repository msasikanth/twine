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
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOne
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.PostsSortOrder
import dev.sasikanth.rss.reader.core.model.local.UnreadSinceLastSync
import dev.sasikanth.rss.reader.core.model.local.UnreadSinceLastSyncPerFeed
import dev.sasikanth.rss.reader.data.database.PostQueries
import dev.sasikanth.rss.reader.data.database.ReadingHistoryQueries
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.data.utils.Constants
import dev.sasikanth.rss.reader.data.utils.balancedDayAnchor
import dev.sasikanth.rss.reader.data.utils.balancedDayStart
import dev.sasikanth.rss.reader.data.utils.mapToFeedShowFavIconSettings
import dev.sasikanth.rss.reader.util.DispatchersProvider
import dev.sasikanth.rss.reader.util.splitAndTrim
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

internal class PostReadStateStore(
  private val transactionRunner: TransactionRunner,
  private val postQueries: PostQueries,
  private val readingHistoryQueries: ReadingHistoryQueries,
  private val widgetUpdater: WidgetUpdater,
  private val dispatchersProvider: DispatchersProvider,
) {
  private companion object {
    private const val SQLITE_BATCH_SIZE = 990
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
    unreadOnly: Boolean? = null,
    sessionPostIds: List<String> = emptyList(),
    groupFeedsByWebsite: Boolean = false,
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
      unreadOnly = unreadOnly,
      sessionPostIds = sessionPostIds,
      groupFeedsByWebsite = groupFeedsByWebsite,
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
    unreadOnly: Boolean? = null,
    sessionPostIds: List<String> = emptyList(),
    groupFeedsByWebsite: Boolean = false,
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
      unreadOnly = unreadOnly,
      sessionPostIds = sessionPostIds,
      groupFeedsByWebsite = groupFeedsByWebsite,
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
    unreadOnly: Boolean?,
    sessionPostIds: List<String>,
    markAbove: Boolean,
    groupFeedsByWebsite: Boolean,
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
            if (featuredIndex == -1 && postsSortOrder == PostsSortOrder.Balanced) {
              val query =
                if (markAbove) {
                  postQueries.unreadPostRowsAboveBalancedOrder(
                    dayAnchor = balancedDayAnchor().toEpochMilliseconds(),
                    anchorDayStart = balancedDayStart(postDate),
                    groupFeedsByWebsite = if (groupFeedsByWebsite) 1L else 0L,
                    isSourceIdsEmpty = isSourceIdsEmpty,
                    sourceIds = activeSourceIdsSnapshot,
                    unreadOnly = unreadOnly,
                    sessionPostIds = sessionPostIds,
                    postsAfter = postsAfter,
                    postsUpperBound = postsUpperBound,
                    isExcludedPostIdsEmpty = isExcludedPostIdsEmpty,
                    excludedPostIds = excludedPostIds,
                    postId = postId,
                    postSourceId = postSourceId,
                    mapper = mapper,
                  )
                } else {
                  postQueries.unreadPostRowsBelowBalancedOrder(
                    dayAnchor = balancedDayAnchor().toEpochMilliseconds(),
                    anchorDayStart = balancedDayStart(postDate),
                    groupFeedsByWebsite = if (groupFeedsByWebsite) 1L else 0L,
                    isSourceIdsEmpty = isSourceIdsEmpty,
                    sourceIds = activeSourceIdsSnapshot,
                    unreadOnly = unreadOnly,
                    sessionPostIds = sessionPostIds,
                    postsAfter = postsAfter,
                    postsUpperBound = postsUpperBound,
                    isExcludedPostIdsEmpty = isExcludedPostIdsEmpty,
                    excludedPostIds = excludedPostIds,
                    postId = postId,
                    postSourceId = postSourceId,
                    mapper = mapper,
                  )
                }
              query.executeAsList()
            } else if (featuredIndex != -1) {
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
}

data class PostKey(val id: String, val sourceId: String)
