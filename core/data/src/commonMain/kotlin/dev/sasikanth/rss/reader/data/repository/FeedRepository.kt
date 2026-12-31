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
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import app.cash.sqldelight.coroutines.mapToOne
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedFetchErrorType
import dev.sasikanth.rss.reader.core.model.local.FeedHealthClassifier
import dev.sasikanth.rss.reader.core.model.local.FeedHealthItem
import dev.sasikanth.rss.reader.core.model.local.FeedHealthStatus
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.data.database.FeedQueries
import dev.sasikanth.rss.reader.data.database.FeedSearchFTSQueries
import dev.sasikanth.rss.reader.data.database.PostContentQueries
import dev.sasikanth.rss.reader.data.database.PostQueries
import dev.sasikanth.rss.reader.data.database.PostSearchFTSQueries
import dev.sasikanth.rss.reader.data.database.ReadOnlyQueryPagingSource
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.data.utils.websiteHostOf
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class FeedRepository(
  private val feedQueries: FeedQueries,
  private val feedSearchFTSQueries: FeedSearchFTSQueries,
  private val postQueries: PostQueries,
  private val postContentQueries: PostContentQueries,
  private val postSearchFTSQueries: PostSearchFTSQueries,
  private val transactionRunner: TransactionRunner,
  private val readingTimeCalculator: ReadingTimeCalculator,
  private val blockedWordsEvaluator: BlockedWordsEvaluator,
  private val widgetUpdater: WidgetUpdater,
  private val dispatchersProvider: DispatchersProvider,
) {
  private val feedPostIngestionStore =
    FeedPostIngestionStore(
      transactionRunner = transactionRunner,
      feedQueries = feedQueries,
      postQueries = postQueries,
      postContentQueries = postContentQueries,
      postSearchFTSQueries = postSearchFTSQueries,
      readingTimeCalculator = readingTimeCalculator,
      blockedWordsEvaluator = blockedWordsEvaluator,
      widgetUpdater = widgetUpdater,
      dispatchersProvider = dispatchersProvider,
    )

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
  ): String =
    feedPostIngestionStore.upsertFeedWithPosts(
      feedPayload = feedPayload,
      feedId = feedId,
      title = title,
      feedLastCleanUpAt = feedLastCleanUpAt,
      alwaysFetchSourceArticle = alwaysFetchSourceArticle,
      showWebsiteFavIcon = showWebsiteFavIcon,
      enableNotifications = enableNotifications,
      updateFeed = updateFeed,
      updateWidgets = updateWidgets,
      fetchedAt = fetchedAt,
    )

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

  suspend fun feed(feedId: String): Feed? {
    return withContext(dispatchersProvider.databaseRead) {
      feedQueries.feed(feedId, mapper = ::mapToFeed).executeAsOneOrNull()
    }
  }

  suspend fun feedByLink(link: String): Feed? {
    return withContext(dispatchersProvider.databaseRead) {
      feedQueries.feedByLink(link, mapper = ::mapToFeed).executeAsOneOrNull()
    }
  }

  fun feedsWithHealthMetrics(): Flow<List<FeedHealthItem>> {
    val queryNow = Clock.System.now()
    return feedQueries
      .feedsWithHealthMetrics(
        recentPostsAfter = queryNow - FeedHealthClassifier.RECENT_ACTIVITY_WINDOW,
        recentPostsUpperBound = queryNow + FeedHealthClassifier.RECENT_ACTIVITY_UPPER_SKEW,
      ) {
        id,
        name,
        icon,
        link,
        homepageLink,
        showFeedFavIcon,
        createdAt,
        lastFetchAttemptAt,
        lastSuccessfulFetchAt,
        consecutiveFetchErrors,
        lastFetchErrorType,
        lastFetchErrorMessage,
        syncError,
        isPaused,
        refreshInterval,
        lastPostDate,
        totalPostsCount,
        recentPostsCount ->
        val errorType = FeedFetchErrorType.fromCode(lastFetchErrorType)
        val status =
          FeedHealthClassifier.classify(
            now = Clock.System.now(),
            createdAt = createdAt,
            lastSuccessfulFetchAt = lastSuccessfulFetchAt,
            lastPostDate = lastPostDate,
            totalPostsCount = totalPostsCount,
            consecutiveFetchErrors = consecutiveFetchErrors,
            lastFetchErrorType = errorType,
            syncError = syncError,
            isPaused = isPaused,
          )
        FeedHealthItem(
          id = id,
          name = name,
          icon = icon,
          link = link,
          homepageLink = homepageLink,
          showFeedFavIcon = showFeedFavIcon,
          createdAt = createdAt,
          lastFetchAttemptAt = lastFetchAttemptAt,
          lastSuccessfulFetchAt = lastSuccessfulFetchAt,
          lastPostDate = lastPostDate,
          totalPostsCount = totalPostsCount,
          recentPostsCount = recentPostsCount,
          consecutiveFetchErrors = consecutiveFetchErrors,
          lastFetchErrorType = errorType,
          lastFetchErrorMessage = lastFetchErrorMessage,
          syncError = syncError,
          isPaused = isPaused,
          refreshInterval = Duration.parse(refreshInterval),
          status = status,
        )
      }
      .asFlow()
      .mapToList(dispatchersProvider.databaseRead)
      .map { items ->
        items.sortedWith(
          compareBy<FeedHealthItem> {
              when (it.status) {
                FeedHealthStatus.Issues -> 0
                FeedHealthStatus.NeverUpdated -> 1
                FeedHealthStatus.Inactive -> 2
                FeedHealthStatus.Paused -> 3
                FeedHealthStatus.Healthy -> 4
              }
            }
            .thenByDescending {
              if (it.status == FeedHealthStatus.Issues) it.consecutiveFetchErrors else 0L
            }
            .thenBy { it.name.lowercase() }
        )
      }
  }

  fun issueFeedsCount(): Flow<Long> {
    return feedQueries.issueFeedsCount().asFlow().mapToOne(dispatchersProvider.databaseRead)
  }

  fun allFeeds(): Flow<List<Feed>> {
    return feedQueries
      .allFeedsBlocking(mapper = ::mapToFeed)
      .asFlow()
      .mapToList(dispatchersProvider.databaseRead)
  }

  suspend fun allFeedsBlocking(): List<Feed> {
    return withContext(dispatchersProvider.databaseRead) {
      feedQueries.allFeedsBlocking(mapper = ::mapToFeed).executeAsList()
    }
  }

  fun numberOfFeeds(): Flow<Long> {
    return feedQueries.numberOfFeeds().asFlow().mapToOne(dispatchersProvider.databaseRead)
  }

  fun numberOfFeedsWithUnreadPosts(
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
  ): Flow<Long> {
    return feedQueries
      .numberOfFeedsWithUnreadPosts(postsAfter = postsAfter, postsUpperBound = postsUpperBound)
      .asFlow()
      .mapToOne(dispatchersProvider.databaseRead)
  }

  fun hasFeeds(): Flow<Boolean> {
    return feedQueries.numberOfFeeds().asFlow().mapToOne(dispatchersProvider.databaseRead).map {
      it > 0
    }
  }

  /** Search feeds, returns all feeds if [searchQuery] is empty */
  fun searchFeed(
    searchQuery: String,
    postsAfter: Instant = Instant.DISTANT_PAST,
  ): PagingSource<Int, Feed> {
    val sanitizedSearchQuery = sanitizeSearchQuery(searchQuery)

    return ReadOnlyQueryPagingSource(
      countQuery = feedSearchFTSQueries.countSearchResults(searchQuery = sanitizedSearchQuery),
      context = dispatchersProvider.databaseRead,
      queryProvider = { limit, offset ->
        feedSearchFTSQueries.search(
          searchQuery = sanitizedSearchQuery,
          postsAfter = postsAfter,
          limit = limit,
          offset = offset,
          mapper = ::mapToFeedWithUnreadCountAndRefreshInterval,
        )
      },
    )
  }

  fun feedWithUnreadCount(
    feedId: String,
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
  ): Flow<Feed> {
    return feedQueries
      .feedWithUnreadPostsCount(
        id = feedId,
        postsAfter = postsAfter,
        postsUpperBound = postsUpperBound,
        mapper = ::mapToFeedWithUnreadCount,
      )
      .asFlow()
      .mapToOne(dispatchersProvider.databaseRead)
  }

  suspend fun feedWithUnreadCountBlocking(
    feedId: String,
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
  ): Feed {
    return withContext(dispatchersProvider.databaseRead) {
      feedQueries
        .feedWithUnreadPostsCount(
          id = feedId,
          postsAfter = postsAfter,
          postsUpperBound = postsUpperBound,
          mapper = ::mapToFeedWithUnreadCount,
        )
        .executeAsOne()
    }
  }

  suspend fun hasFeed(id: String): Boolean {
    return withContext(dispatchersProvider.databaseRead) { feedQueries.hasFeed(id).executeAsOne() }
  }

  suspend fun updateFeedName(newFeedName: String, feedId: String) {
    withContext(dispatchersProvider.databaseWrite) {
      feedQueries.updateFeedName(
        newFeedName = newFeedName,
        id = feedId,
        lastUpdatedAt = Clock.System.now(),
      )
    }
  }

  suspend fun updateFeedLink(
    feedId: String,
    newLink: String,
    homepageLink: String,
    icon: String,
    fetchedAt: Instant? = Clock.System.now(),
  ) {
    val now = Clock.System.now()
    withContext(dispatchersProvider.databaseWrite) {
      feedQueries.updateFeedLink(
        newLink = newLink,
        homepageLink = homepageLink,
        icon = icon,
        lastUpdatedAt = now,
        lastFetchAttemptAt = fetchedAt,
        lastSuccessfulFetchAt = fetchedAt,
        id = feedId,
      )
      feedQueries.updateWebsiteHost(
        websiteHost = websiteHostOf(homepageLink),
        id = feedId,
        homepageLink = homepageLink,
      )
    }
  }

  suspend fun updateFeedPaused(feedId: String, isPaused: Boolean) {
    withContext(dispatchersProvider.databaseWrite) {
      feedQueries.updateFeedPaused(
        isPaused = isPaused,
        lastUpdatedAt = Clock.System.now(),
        id = feedId,
      )
    }
  }

  suspend fun updateFeedLastUpdatedAt(feedId: String, lastUpdatedAt: Instant) {
    withContext(dispatchersProvider.databaseWrite) {
      feedQueries.updateLastUpdatedAt(lastUpdatedAt = lastUpdatedAt, id = feedId)
    }
  }

  suspend fun updateFeedAlwaysFetchSource(feedId: String, newValue: Boolean) {
    withContext(dispatchersProvider.databaseWrite) {
      feedQueries.updateAlwaysFetchSourceArticle(
        alwaysFetchSourceArticle = newValue,
        lastUpdatedAt = Clock.System.now(),
        id = feedId,
      )
    }
  }

  suspend fun updateAllFeedsAlwaysFetchSource(newValue: Boolean) {
    withContext(dispatchersProvider.databaseWrite) {
      feedQueries.updateAlwaysFetchSourceArticleForAll(
        alwaysFetchSourceArticle = newValue,
        lastUpdatedAt = Clock.System.now(),
      )
    }
  }

  suspend fun updateFeedShowFavIcon(feedId: String, newValue: Boolean) {
    withContext(dispatchersProvider.databaseWrite) {
      feedQueries.updateShowFeedFavIcon(newValue, feedId)
    }
  }

  suspend fun updateAllFeedsShowFavIcon(newValue: Boolean) {
    withContext(dispatchersProvider.databaseWrite) {
      feedQueries.updateShowFeedFavIconForAll(newValue)
    }
  }

  suspend fun updateFeedEnableNotifications(feedId: String, newValue: Boolean) {
    withContext(dispatchersProvider.databaseWrite) {
      feedQueries.updateEnableNotifications(
        enableNotifications = newValue,
        lastUpdatedAt = Clock.System.now(),
        id = feedId,
      )
    }
  }

  suspend fun disableNotificationsForFeeds() {
    withContext(dispatchersProvider.databaseWrite) {
      feedQueries.disableNotifications(lastUpdatedAt = Clock.System.now())
    }
  }

  private fun sanitizeSearchQuery(searchQuery: String): String {
    return searchQuery.replace("\"", "\"\"").run { "\"$this\"" }
  }

  private fun mapToFeed(
    id: String,
    name: String,
    icon: String,
    description: String,
    link: String,
    homepageLink: String,
    createdAt: Instant,
    pinnedAt: Instant?,
    lastCleanUpAt: Instant?,
    alwaysFetchSourceArticle: Boolean,
    pinnedPosition: Double,
    showFeedFavIcon: Boolean,
    lastUpdatedAt: Instant?,
    refreshInterval: String,
    isDeleted: Boolean,
    hideFromAllFeeds: Boolean,
    remoteId: String?,
    enableNotifications: Boolean,
    consecutiveFetchErrors: Long,
    syncError: String?,
    coverArtUrl: String?,
    lastFetchAttemptAt: Instant?,
    lastSuccessfulFetchAt: Instant?,
    lastFetchErrorType: String?,
    lastFetchErrorMessage: String?,
    isPaused: Boolean,
    @Suppress("UNUSED_PARAMETER") websiteHost: String?,
    etag: String?,
    lastModified: String?,
    retryAfter: Instant?,
    position: Double,
  ): Feed {
    return Feed(
      id = id,
      name = name,
      icon = icon,
      description = description,
      homepageLink = homepageLink,
      createdAt = createdAt,
      link = link,
      pinnedAt = pinnedAt,
      lastCleanUpAt = lastCleanUpAt,
      lastUpdatedAt = lastUpdatedAt,
      refreshInterval = Duration.parse(refreshInterval),
      alwaysFetchSourceArticle = alwaysFetchSourceArticle,
      pinnedPosition = pinnedPosition,
      position = position,
      showFeedFavIcon = showFeedFavIcon,
      hideFromAllFeeds = hideFromAllFeeds,
      enableNotifications = enableNotifications,
      isDeleted = isDeleted,
      remoteId = remoteId,
      consecutiveFetchErrors = consecutiveFetchErrors,
      syncError = syncError,
      coverArtUrl = coverArtUrl,
      lastFetchAttemptAt = lastFetchAttemptAt,
      lastSuccessfulFetchAt = lastSuccessfulFetchAt,
      lastFetchErrorType = FeedFetchErrorType.fromCode(lastFetchErrorType),
      lastFetchErrorMessage = lastFetchErrorMessage,
      isPaused = isPaused,
      etag = etag,
      lastModified = lastModified,
      retryAfter = retryAfter,
    )
  }

  private fun mapToFeedWithUnreadCount(
    id: String,
    name: String,
    icon: String,
    description: String,
    link: String,
    homepageLink: String,
    createdAt: Instant,
    pinnedAt: Instant?,
    lastCleanUpAt: Instant?,
    alwaysFetchSourceArticle: Boolean,
    pinnedPosition: Double,
    numberOfUnreadPosts: Long,
    showFeedFavIcon: Boolean,
    hideFromAllFeeds: Boolean,
    isDeleted: Boolean,
    enableNotifications: Boolean,
    remoteId: String?,
    syncError: String?,
    coverArtUrl: String?,
    consecutiveFetchErrors: Long,
    lastFetchAttemptAt: Instant?,
    lastSuccessfulFetchAt: Instant?,
    lastFetchErrorType: String?,
    lastFetchErrorMessage: String?,
    isPaused: Boolean,
    position: Double,
  ): Feed {
    return Feed(
      id = id,
      name = name,
      icon = icon,
      description = description,
      homepageLink = homepageLink,
      createdAt = createdAt,
      link = link,
      pinnedAt = pinnedAt,
      lastCleanUpAt = lastCleanUpAt,
      alwaysFetchSourceArticle = alwaysFetchSourceArticle,
      pinnedPosition = pinnedPosition,
      position = position,
      numberOfUnreadPosts = numberOfUnreadPosts,
      showFeedFavIcon = showFeedFavIcon,
      hideFromAllFeeds = hideFromAllFeeds,
      enableNotifications = enableNotifications,
      isDeleted = isDeleted,
      remoteId = remoteId,
      consecutiveFetchErrors = consecutiveFetchErrors,
      syncError = syncError,
      coverArtUrl = coverArtUrl,
      lastFetchAttemptAt = lastFetchAttemptAt,
      lastSuccessfulFetchAt = lastSuccessfulFetchAt,
      lastFetchErrorType = FeedFetchErrorType.fromCode(lastFetchErrorType),
      lastFetchErrorMessage = lastFetchErrorMessage,
      isPaused = isPaused,
    )
  }

  private fun mapToFeedWithUnreadCountAndRefreshInterval(
    id: String,
    name: String,
    icon: String,
    description: String,
    link: String,
    homepageLink: String,
    createdAt: Instant,
    pinnedAt: Instant?,
    lastCleanUpAt: Instant?,
    alwaysFetchSourceArticle: Boolean,
    pinnedPosition: Double,
    lastUpdatedAt: Instant?,
    refreshInterval: String,
    isDeleted: Boolean,
    enableNotifications: Boolean,
    remoteId: String?,
    numberOfUnreadPosts: Long,
    showFeedFavIcon: Boolean,
    hideFromAllFeeds: Boolean,
    coverArtUrl: String?,
  ): Feed {
    return Feed(
      id = id,
      name = name,
      icon = icon,
      description = description,
      link = link,
      homepageLink = homepageLink,
      createdAt = createdAt,
      pinnedAt = pinnedAt,
      lastCleanUpAt = lastCleanUpAt,
      alwaysFetchSourceArticle = alwaysFetchSourceArticle,
      pinnedPosition = pinnedPosition,
      lastUpdatedAt = lastUpdatedAt,
      refreshInterval = Duration.parse(refreshInterval),
      isDeleted = isDeleted,
      remoteId = remoteId,
      numberOfUnreadPosts = numberOfUnreadPosts,
      showFeedFavIcon = showFeedFavIcon,
      hideFromAllFeeds = hideFromAllFeeds,
      enableNotifications = enableNotifications,
      coverArtUrl = coverArtUrl,
    )
  }

  suspend fun updateFeedSyncError(feedId: String, syncError: String?) {
    withContext(dispatchersProvider.databaseWrite) {
      feedQueries.updateSyncError(syncError = syncError, id = feedId)
    }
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

  /**
   * Applies post-sync feed metadata (fetch error counters, last updated timestamp, refresh
   * interval) for a batch of feeds in a single transaction. Feed metadata writes invalidate every
   * query that joins the feed table, so committing them one-by-one during a sync causes repeated
   * requery storms in the UI.
   */
  suspend fun applyFeedsSyncMetadata(updates: List<FeedSyncMetadataUpdate>) {
    if (updates.isEmpty()) return

    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        updates.forEach { update ->
          if (update.fetchSucceeded) {
            feedQueries.recordFeedFetchSuccess(
              fetchedAt = update.fetchAttemptedAt,
              id = update.feedId,
            )
          } else {
            feedQueries.recordFeedFetchFailure(
              attemptedAt = update.fetchAttemptedAt,
              errorType = update.fetchErrorType?.code,
              errorMessage = update.fetchErrorMessage,
              id = update.feedId,
            )
          }

          update.lastUpdatedAt?.let {
            feedQueries.updateLastUpdatedAt(lastUpdatedAt = it, id = update.feedId)
          }

          update.refreshInterval?.let {
            feedQueries.updateRefreshInterval(refreshInterval = it.toString(), id = update.feedId)
          }

          update.coverArtUrl?.let {
            feedQueries.updateCoverArtUrl(coverArtUrl = it, id = update.feedId)
          }

          if (update.updateHttpCacheHeaders) {
            feedQueries.updateHttpCacheHeaders(
              etag = update.etag,
              lastModified = update.lastModified,
              id = update.feedId,
            )
          }

          if (update.updateRetryAfter) {
            feedQueries.updateFeedRetryAfter(retryAfter = update.retryAfter, id = update.feedId)
          }

          if (update.markPaused) {
            feedQueries.updateFeedPaused(
              isPaused = true,
              lastUpdatedAt = update.fetchAttemptedAt,
              id = update.feedId,
            )
          }
        }
      }
    }
  }

  suspend fun applyRemoteFeedsHealth(updates: List<RemoteFeedHealthUpdate>) {
    if (updates.isEmpty()) return

    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        updates.forEach { update ->
          feedQueries.updateFeedRemoteHealth(
            consecutiveFetchErrors = update.consecutiveFetchErrors,
            checkedAt = update.checkedAt,
            errorType = update.errorType?.code,
            errorMessage = update.errorMessage,
            isPaused = update.isPaused,
            id = update.feedId,
          )
        }
      }
    }
  }

  suspend fun resetFeedsRefreshMetadata() {
    withContext(dispatchersProvider.databaseWrite) { feedQueries.resetFeedsRefreshMetadata() }
  }
}

data class FeedSyncMetadataUpdate(
  val feedId: String,
  val fetchSucceeded: Boolean,
  val fetchAttemptedAt: Instant = Clock.System.now(),
  val fetchErrorType: FeedFetchErrorType? = null,
  val fetchErrorMessage: String? = null,
  val lastUpdatedAt: Instant? = null,
  val refreshInterval: Duration? = null,
  val coverArtUrl: String? = null,
  val updateHttpCacheHeaders: Boolean = false,
  val etag: String? = null,
  val lastModified: String? = null,
  val updateRetryAfter: Boolean = false,
  val retryAfter: Instant? = null,
  val markPaused: Boolean = false,
)

data class RemoteFeedHealthUpdate(
  val feedId: String,
  val consecutiveFetchErrors: Long,
  val checkedAt: Instant?,
  val errorType: FeedFetchErrorType?,
  val errorMessage: String?,
  val isPaused: Boolean,
)
