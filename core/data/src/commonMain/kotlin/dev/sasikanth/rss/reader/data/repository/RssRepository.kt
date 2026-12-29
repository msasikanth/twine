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
import app.cash.sqldelight.db.SqlDriver
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.FeedHealthItem
import dev.sasikanth.rss.reader.core.model.local.Post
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
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.data.database.AppConfigQueries
import dev.sasikanth.rss.reader.data.database.BlockedWordsQueries
import dev.sasikanth.rss.reader.data.database.FeedGroupFeedQueries
import dev.sasikanth.rss.reader.data.database.FeedGroupQueries
import dev.sasikanth.rss.reader.data.database.FeedQueries
import dev.sasikanth.rss.reader.data.database.PostAnnotationQueries
import dev.sasikanth.rss.reader.data.database.PostContentQueries
import dev.sasikanth.rss.reader.data.database.PostQueries
import dev.sasikanth.rss.reader.data.database.PostSearchFTSQueries
import dev.sasikanth.rss.reader.data.database.ReadingHistoryQueries
import dev.sasikanth.rss.reader.data.database.SavedSearchQueries
import dev.sasikanth.rss.reader.data.database.SourceQueries
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.data.sync.ReadPostSyncEntity
import dev.sasikanth.rss.reader.data.utils.Constants
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.TimeZone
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

  private val postSearchStore =
    PostSearchStore(
      postSearchFTSQueries = postSearchFTSQueries,
      dispatchersProvider = dispatchersProvider,
    )

  private val postReadStateStore =
    PostReadStateStore(
      transactionRunner = transactionRunner,
      postQueries = postQueries,
      readingHistoryQueries = readingHistoryQueries,
      widgetUpdater = widgetUpdater,
      dispatchersProvider = dispatchersProvider,
    )

  private val sourcesMutationStore =
    SourcesMutationStore(
      transactionRunner = transactionRunner,
      feedQueries = feedQueries,
      postQueries = postQueries,
      feedGroupQueries = feedGroupQueries,
      feedGroupFeedQueries = feedGroupFeedQueries,
      sourceQueries = sourceQueries,
      readingHistoryQueries = readingHistoryQueries,
      blockedWordsEvaluator = blockedWordsEvaluator,
      widgetUpdater = widgetUpdater,
      dispatchersProvider = dispatchersProvider,
    )

  private val sourcesTreeOrderStore =
    SourcesTreeOrderStore(
      transactionRunner = transactionRunner,
      feedQueries = feedQueries,
      feedGroupQueries = feedGroupQueries,
      feedGroupFeedQueries = feedGroupFeedQueries,
      sourceQueries = sourceQueries,
      blockedWordsEvaluator = blockedWordsEvaluator,
      widgetUpdater = widgetUpdater,
      dispatchersProvider = dispatchersProvider,
    )

  private val databaseMaintenanceStore =
    DatabaseMaintenanceStore(
      transactionRunner = transactionRunner,
      sqlDriver = sqlDriver,
      feedQueries = feedQueries,
      postQueries = postQueries,
      postContentQueries = postContentQueries,
      feedGroupQueries = feedGroupQueries,
      feedGroupFeedQueries = feedGroupFeedQueries,
      blockedWordsQueries = blockedWordsQueries,
      appConfigQueries = appConfigQueries,
      readingHistoryQueries = readingHistoryQueries,
      savedSearchQueries = savedSearchQueries,
      postAnnotationQueries = postAnnotationQueries,
      bookmarkRepository = bookmarkRepository,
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

  suspend fun allPostsCount(
    activeSourceIds: List<String>,
    unreadOnly: Boolean? = null,
    after: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    sessionPostIds: List<String> = emptyList(),
  ): Long? =
    postRepository.allPostsCount(
      activeSourceIds,
      unreadOnly,
      after,
      postsUpperBound,
      sessionPostIds,
    )

  fun allPosts(
    activeSourceIds: List<String>,
    postsSortOrder: PostsSortOrder,
    unreadOnly: Boolean? = null,
    after: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    sessionPostIds: List<String> = emptyList(),
  ): PagingSource<Int, ResolvedPost> =
    postRepository.allPosts(
      activeSourceIds,
      postsSortOrder,
      unreadOnly,
      after,
      postsUpperBound,
      sessionPostIds,
    )

  fun featuredPosts(
    activeSourceIds: List<String>,
    postsSortOrder: PostsSortOrder,
    unreadOnly: Boolean? = null,
    after: Instant = Instant.DISTANT_PAST,
    featuredPostsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    limit: Long = Constants.NUMBER_OF_FEATURED_POSTS,
    sessionPostIds: List<String> = emptyList(),
  ): Flow<List<ResolvedPost>> =
    postRepository.featuredPosts(
      activeSourceIds,
      postsSortOrder,
      unreadOnly,
      after,
      featuredPostsAfter,
      postsUpperBound,
      limit,
      sessionPostIds,
    )

  suspend fun featuredPostsBlocking(
    activeSourceIds: List<String>,
    postsSortOrder: PostsSortOrder,
    unreadOnly: Boolean? = null,
    after: Instant = Instant.DISTANT_PAST,
    featuredPostsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    limit: Long = Constants.NUMBER_OF_FEATURED_POSTS,
    sessionPostIds: List<String> = emptyList(),
  ): List<ResolvedPost> =
    postRepository.featuredPostsBlocking(
      activeSourceIds,
      postsSortOrder,
      unreadOnly,
      after,
      featuredPostsAfter,
      postsUpperBound,
      limit,
      sessionPostIds,
    )

  fun nonFeaturedPosts(
    activeSourceIds: List<String>,
    postsSortOrder: PostsSortOrder,
    unreadOnly: Boolean? = null,
    after: Instant = Instant.DISTANT_PAST,
    featuredPostsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    numberOfFeaturedPosts: Long = Constants.NUMBER_OF_FEATURED_POSTS,
    sessionPostIds: List<String> = emptyList(),
  ): PagingSource<Int, ResolvedPost> =
    postRepository.nonFeaturedPosts(
      activeSourceIds,
      postsSortOrder,
      unreadOnly,
      after,
      featuredPostsAfter,
      postsUpperBound,
      numberOfFeaturedPosts,
      sessionPostIds,
    )

  suspend fun postPosition(
    postId: String,
    activeSourceIds: List<String>,
    postsSortOrder: PostsSortOrder,
    sourceId: String? = null,
    unreadOnly: Boolean? = null,
    after: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    sessionPostIds: List<String> = emptyList(),
  ): Int? =
    postRepository.postPosition(
      postId,
      activeSourceIds,
      postsSortOrder,
      sourceId,
      unreadOnly,
      after,
      postsUpperBound,
      sessionPostIds,
    )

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
  ): Int? =
    postRepository.nonFeaturedPostPosition(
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

  suspend fun postsCountForFeed(feedId: String): Long = postRepository.postsCountForFeed(feedId)

  suspend fun hasPost(id: String): Boolean = postRepository.hasPost(id)

  suspend fun postOrNull(postId: String): Post? = postRepository.postOrNull(postId)

  suspend fun postsByIds(postIds: Set<String>): List<Post> = postRepository.postsByIds(postIds)

  suspend fun resolvedPostById(postId: String): ResolvedPost? =
    postRepository.resolvedPostById(postId)

  suspend fun postsWithImagesAndNoSeedColor(limit: Long): List<ResolvedPost> =
    postRepository.postsWithImagesAndNoSeedColor(limit)

  suspend fun postsByLinks(links: Set<String>): List<Post> = postRepository.postsByLinks(links)

  suspend fun clearSeedColors() = postRepository.clearSeedColors()

  suspend fun updateBookmarkStatus(bookmarked: Boolean, id: String) =
    bookmarkRepository.updateBookmarkStatus(bookmarked, id)

  suspend fun updateBookmarkStatus(postIds: Set<String>, bookmarked: Boolean) =
    bookmarkRepository.updateBookmarkStatus(postIds, bookmarked)

  suspend fun deleteBookmark(id: String) = bookmarkRepository.deleteBookmark(id)

  suspend fun allBookmarkIdsBlocking(): List<String> = bookmarkRepository.allBookmarkIdsBlocking()

  fun bookmarks(sessionPostIds: List<String> = emptyList()): PagingSource<Int, ResolvedPost> =
    bookmarkRepository.bookmarks(sessionPostIds)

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

  suspend fun feed(feedId: String): Feed? = feedRepository.feed(feedId)

  fun feed(
    feedId: String,
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
  ): Flow<Feed> = feedRepository.feedWithUnreadCount(feedId, postsAfter, postsUpperBound)

  suspend fun feedBlocking(
    feedId: String,
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
  ): Feed = feedRepository.feedWithUnreadCountBlocking(feedId, postsAfter, postsUpperBound)

  fun allFeeds(): Flow<List<Feed>> = feedRepository.allFeeds()

  suspend fun allFeedsBlocking(): List<Feed> = feedRepository.allFeedsBlocking()

  fun numberOfFeeds(): Flow<Long> = feedRepository.numberOfFeeds()

  fun numberOfFeedsWithUnreadPosts(
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
  ): Flow<Long> = feedRepository.numberOfFeedsWithUnreadPosts(postsAfter, postsUpperBound)

  suspend fun hasFeed(id: String): Boolean = feedRepository.hasFeed(id)

  fun hasFeeds(): Flow<Boolean> = feedRepository.hasFeeds()

  suspend fun feedByLink(link: String): Feed? = feedRepository.feedByLink(link)

  fun feedsWithHealthMetrics(): Flow<List<FeedHealthItem>> = feedRepository.feedsWithHealthMetrics()

  fun issueFeedsCount(): Flow<Long> = feedRepository.issueFeedsCount()

  /** Search feeds, returns all feeds if [searchQuery] is empty */
  fun searchFeed(
    searchQuery: String,
    postsAfter: Instant = Instant.DISTANT_PAST,
  ): PagingSource<Int, Feed> = feedRepository.searchFeed(searchQuery, postsAfter)

  suspend fun updateFeedName(newFeedName: String, feedId: String) =
    feedRepository.updateFeedName(newFeedName, feedId)

  suspend fun updateFeedLink(
    feedId: String,
    newLink: String,
    homepageLink: String,
    icon: String,
    fetchedAt: Instant? = Clock.System.now(),
  ) = feedRepository.updateFeedLink(feedId, newLink, homepageLink, icon, fetchedAt)

  suspend fun updateFeedPaused(feedId: String, isPaused: Boolean) =
    feedRepository.updateFeedPaused(feedId, isPaused)

  suspend fun updateFeedLastUpdatedAt(feedId: String, lastUpdatedAt: Instant) =
    feedRepository.updateFeedLastUpdatedAt(feedId, lastUpdatedAt)

  suspend fun updateFeedSyncError(feedId: String, syncError: String?) =
    feedRepository.updateFeedSyncError(feedId, syncError)

  suspend fun updateFeedCoverArt(feedId: String, coverArtUrl: String) =
    feedRepository.updateFeedCoverArt(feedId, coverArtUrl)

  suspend fun audioFeedsMissingCoverArt(limit: Long = 10): List<Pair<String, String>> =
    feedRepository.audioFeedsMissingCoverArt(limit)

  suspend fun updateFeedsLastCleanUpAt(
    feedIds: List<String>,
    lastCleanUpAt: Instant = Clock.System.now(),
  ) = feedRepository.updateFeedsLastCleanUpAt(feedIds, lastCleanUpAt)

  suspend fun applyFeedsSyncMetadata(updates: List<FeedSyncMetadataUpdate>) =
    feedRepository.applyFeedsSyncMetadata(updates)

  suspend fun applyRemoteFeedsHealth(updates: List<RemoteFeedHealthUpdate>) =
    feedRepository.applyRemoteFeedsHealth(updates)

  suspend fun updateFeedAlwaysFetchSource(feedId: String, newValue: Boolean) =
    feedRepository.updateFeedAlwaysFetchSource(feedId, newValue)

  suspend fun updateAllFeedsAlwaysFetchSource(newValue: Boolean) =
    feedRepository.updateAllFeedsAlwaysFetchSource(newValue)

  suspend fun updateFeedShowFavIcon(feedId: String, newValue: Boolean) =
    feedRepository.updateFeedShowFavIcon(feedId, newValue)

  suspend fun updateAllFeedsShowFavIcon(newValue: Boolean) =
    feedRepository.updateAllFeedsShowFavIcon(newValue)

  suspend fun updateFeedEnableNotifications(feedId: String, newValue: Boolean) =
    feedRepository.updateFeedEnableNotifications(feedId, newValue)

  suspend fun disableNotificationsForFeeds() = feedRepository.disableNotificationsForFeeds()

  suspend fun resetFeedsRefreshMetadata() = feedRepository.resetFeedsRefreshMetadata()

  suspend fun allReadPostsBlocking(): List<ReadPostSyncEntity> =
    syncRepository.allReadPostsBlocking()

  suspend fun recentReadPostsBlocking(limit: Long): List<ReadPostSyncEntity> =
    syncRepository.recentReadPostsBlocking(limit)

  suspend fun updateFeedRemoteId(
    remoteId: String,
    feedId: String,
    lastUpdatedAt: Instant = Clock.System.now(),
  ) = syncRepository.updateFeedRemoteId(remoteId, feedId, lastUpdatedAt)

  suspend fun updatePostRemoteId(remoteId: String, postId: String) =
    syncRepository.updatePostRemoteId(remoteId, postId)

  suspend fun updatePostSyncedAt(postIds: Set<String>, syncedAt: Instant) =
    syncRepository.updatePostSyncedAt(postIds, syncedAt)

  suspend fun updatePostSyncedAt(posts: List<Post>) = syncRepository.updatePostSyncedAt(posts)

  suspend fun updatePostsSyncedAtIfUnchanged(posts: List<Post>) =
    syncRepository.updatePostsSyncedAtIfUnchanged(posts)

  suspend fun latestPostRemoteId(): String? = syncRepository.latestPostRemoteId()

  suspend fun earliestPostRemoteId(): String? = syncRepository.earliestPostRemoteId()

  suspend fun latestPostRemoteIdForFeed(feedId: String): String? =
    syncRepository.latestPostRemoteIdForFeed(feedId)

  suspend fun postsWithRemoteIdPaged(limit: Long, offset: Long): List<Post> =
    syncRepository.postsWithRemoteIdPaged(limit, offset)

  suspend fun postsWithLocalChangesPaged(limit: Long, offset: Long): List<Post> =
    syncRepository.postsWithLocalChangesPaged(limit, offset)

  suspend fun postsWithLocalChangesForFeedPaged(
    feedId: String,
    limit: Long,
    offset: Long,
  ): List<Post> = syncRepository.postsWithLocalChangesForFeedPaged(feedId, limit, offset)

  suspend fun postsByRemoteIds(remoteIds: Set<String>): List<Post> =
    syncRepository.postsByRemoteIds(remoteIds)

  suspend fun feedsByRemoteIds(remoteIds: Set<String>): List<Feed> =
    syncRepository.feedsByRemoteIds(remoteIds)

  suspend fun upsertPosts(posts: List<Post>) = syncRepository.upsertPosts(posts)

  suspend fun upsertFeeds(feeds: List<Feed>) = syncRepository.upsertFeeds(feeds)

  suspend fun allFeedGroupsBlocking(): List<FeedGroup> = feedGroupRepository.allFeedGroupsBlocking()

  suspend fun updateFeedGroupUpdatedAt(groupId: String, updatedAt: Instant) =
    feedGroupRepository.updateFeedGroupUpdatedAt(groupId, updatedAt)

  suspend fun updateFeedGroupRemoteId(
    remoteId: String,
    groupId: String,
    updatedAt: Instant = Clock.System.now(),
  ) = feedGroupRepository.updateFeedGroupRemoteId(remoteId, groupId, updatedAt)

  suspend fun feedGroupByRemoteId(remoteId: String): FeedGroup? =
    feedGroupRepository.feedGroupByRemoteId(remoteId)

  suspend fun feedGroupBlocking(id: String): FeedGroup? = feedGroupRepository.feedGroupBlocking(id)

  suspend fun createGroup(name: String): String = feedGroupRepository.createGroup(name)

  suspend fun updateGroupName(groupId: String, name: String) =
    feedGroupRepository.updateGroupName(groupId, name)

  suspend fun groupIdsForFeed(feedId: String): List<String> =
    feedGroupRepository.groupIdsForFeed(feedId)

  fun allGroups(): PagingSource<Int, FeedGroup> = feedGroupRepository.allGroups()

  fun numberOfFeedGroups(): Flow<Long> = feedGroupRepository.numberOfFeedGroups()

  suspend fun groupByIds(ids: Set<String>): List<FeedGroup> = feedGroupRepository.groupByIds(ids)

  fun groupsByIdsFlow(ids: Set<String>): Flow<List<FeedGroup>> =
    feedGroupRepository.groupsByIdsFlow(ids)

  suspend fun upsertGroup(
    id: String,
    name: String,
    pinnedAt: Instant?,
    updatedAt: Instant,
    isDeleted: Boolean,
    remoteId: String? = null,
    pinnedPosition: Double = 0.0,
    position: Double? = null,
  ) =
    feedGroupRepository.upsertGroup(
      id,
      name,
      pinnedAt,
      updatedAt,
      isDeleted,
      remoteId,
      pinnedPosition,
      position,
    )

  suspend fun removeFeed(feedId: String) = sourcesMutationStore.removeFeed(feedId)

  suspend fun toggleSourcePinStatus(source: Source) =
    sourcesMutationStore.toggleSourcePinStatus(source)

  suspend fun replaceFeedsInGroup(groupId: String, feedIds: List<String>) =
    sourcesMutationStore.replaceFeedsInGroup(groupId, feedIds)

  suspend fun updateFeedHideFromAllFeeds(feedId: String, newValue: Boolean) =
    sourcesMutationStore.updateFeedHideFromAllFeeds(feedId, newValue)

  suspend fun addFeedIdsToGroups(groupIds: Set<String>, feedIds: List<String>) =
    sourcesMutationStore.addFeedIdsToGroups(groupIds, feedIds)

  suspend fun removeFeedIdsFromGroups(groupIds: Set<String>, feedIds: List<String>) =
    sourcesMutationStore.removeFeedIdsFromGroups(groupIds, feedIds)

  suspend fun pinSources(sources: Set<Source>) = sourcesMutationStore.pinSources(sources)

  suspend fun unpinSources(sources: Set<Source>) = sourcesMutationStore.unpinSources(sources)

  suspend fun restorePinnedSources(sources: Collection<Source>) =
    sourcesMutationStore.restorePinnedSources(sources)

  suspend fun markSourcesAsDeleted(sources: Set<Source>) =
    sourcesMutationStore.markSourcesAsDeleted(sources)

  suspend fun deleteSources(sources: Set<Source>) = sourcesMutationStore.deleteSources(sources)

  suspend fun updatedSourcePinnedPosition(sources: List<Source>) =
    sourcesMutationStore.updatedSourcePinnedPosition(sources)

  suspend fun applySourcesTreeMutation(
    previousSortOrder: FeedsOrderBy,
    switchToCustomSort: Boolean,
    visibleRootBefore: List<Source>,
    visibleRootAfter: List<Source>,
    affectedGroupFeedsBefore: Map<String, List<Feed>>,
    affectedGroupFeedsAfter: Map<String, List<Feed>>,
    groupMembershipChange: GroupMembershipMove?,
  ) =
    sourcesTreeOrderStore.applySourcesTreeMutation(
      previousSortOrder,
      switchToCustomSort,
      visibleRootBefore,
      visibleRootAfter,
      affectedGroupFeedsBefore,
      affectedGroupFeedsAfter,
      groupMembershipChange,
    )

  suspend fun applyImportedSourcesOrder(
    topLevelSources: List<Pair<SourceType, String>>,
    groupFeeds: Map<String, List<String>>,
  ) = sourcesTreeOrderStore.applyImportedSourcesOrder(topLevelSources, groupFeeds)

  fun pinnedSources(
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
  ): Flow<List<Source>> = sourceRepository.pinnedSources(postsAfter, postsUpperBound)

  fun sources(
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    orderBy: FeedsOrderBy = FeedsOrderBy.Latest,
    unreadOnly: Boolean = false,
    hideGroupedFeeds: Boolean = false,
  ): PagingSource<Int, Source> =
    sourceRepository.sources(postsAfter, postsUpperBound, orderBy, unreadOnly, hideGroupedFeeds)

  fun topLevelSources(
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    orderBy: FeedsOrderBy = FeedsOrderBy.Latest,
    unreadOnly: Boolean = false,
  ): Flow<List<Source>> =
    sourceRepository.topLevelSources(postsAfter, postsUpperBound, orderBy, unreadOnly)

  fun feedGroups(
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    orderBy: FeedsOrderBy = FeedsOrderBy.Latest,
    unreadOnly: Boolean = false,
  ): Flow<List<FeedGroup>> =
    sourceRepository.feedGroups(postsAfter, postsUpperBound, orderBy, unreadOnly)

  fun feeds(
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    orderBy: FeedsOrderBy = FeedsOrderBy.Latest,
    unreadOnly: Boolean = false,
    hideGroupedFeeds: Boolean = false,
  ): PagingSource<Int, Feed> =
    sourceRepository.feeds(postsAfter, postsUpperBound, orderBy, unreadOnly, hideGroupedFeeds)

  fun feedsInGroups(
    groupIds: Set<String>,
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    orderBy: FeedsOrderBy = FeedsOrderBy.Latest,
    unreadOnly: Boolean = false,
  ): Flow<Map<String, List<Feed>>> =
    sourceRepository.feedsInGroups(groupIds, postsAfter, postsUpperBound, orderBy, unreadOnly)

  fun source(
    id: String,
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
  ): Flow<Source?> = sourceRepository.source(id, postsAfter, postsUpperBound)

  fun activeSourceNames(): Flow<Map<String, String>> = sourceRepository.activeSourceNames()

  fun searchSources(searchQuery: String): PagingSource<Int, Source> =
    sourceRepository.searchSources(searchQuery)

  fun getReadingStatistics(period: StatisticsPeriod): Flow<ReadingStatistics> =
    readingHistoryRepository.getReadingStatistics(period)

  fun observeReadingProgress(): Flow<ReadingProgressSummary> =
    readingHistoryRepository.observeReadingProgress()

  suspend fun deleteAllLocalData() = databaseMaintenanceStore.deleteAllLocalData()

  /** @return list of feeds from which posts are deleted from */
  suspend fun deleteReadPosts(before: Instant): List<String> =
    databaseMaintenanceStore.deleteReadPosts(before)

  suspend fun deleteReadPostsForFeedOlderThan(feedId: String, before: Instant) =
    databaseMaintenanceStore.deleteReadPostsForFeedOlderThan(feedId, before)

  suspend fun optimizeDatabase() = databaseMaintenanceStore.optimizeDatabase()

  suspend fun databaseStats(): DatabaseStats = databaseMaintenanceStore.databaseStats()
}
