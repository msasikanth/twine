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
import app.cash.sqldelight.coroutines.mapToOneOrNull
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.core.model.local.SourceType
import dev.sasikanth.rss.reader.data.database.FeedGroupFeedQueries
import dev.sasikanth.rss.reader.data.database.FeedGroupQueries
import dev.sasikanth.rss.reader.data.database.FeedQueries
import dev.sasikanth.rss.reader.data.database.PostQueries
import dev.sasikanth.rss.reader.data.database.ReadOnlyQueryPagingSource
import dev.sasikanth.rss.reader.data.database.ReadingHistoryQueries
import dev.sasikanth.rss.reader.data.database.SourceQueries
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.data.utils.Constants
import dev.sasikanth.rss.reader.data.utils.mapToFeedShowFavIconSettings
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import dev.sasikanth.rss.reader.util.splitAndTrim
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class SourceRepository(
  private val sourceQueries: SourceQueries,
  private val feedQueries: FeedQueries,
  private val postQueries: PostQueries,
  private val feedGroupQueries: FeedGroupQueries,
  private val feedGroupFeedQueries: FeedGroupFeedQueries,
  private val readingHistoryQueries: ReadingHistoryQueries,
  private val transactionRunner: TransactionRunner,
  private val blockedWordsEvaluator: BlockedWordsEvaluator,
  private val widgetUpdater: WidgetUpdater,
  private val dispatchersProvider: DispatchersProvider,
) {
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

  suspend fun updatedSourcePinnedPosition(sources: List<Source>) {
    val sourcesSnapshot = sources.toList()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        sourcesSnapshot.forEachIndexed { index, source ->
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
  ): Flow<List<Source>> {
    return sourceQueries
      .pinnedSources(
        postsAfter = postsAfter,
        postsUpperBound = postsUpperBound,
        mapper = ::mapToSource,
      )
      .asFlow()
      .mapToList(dispatchersProvider.databaseRead)
  }

  fun sources(
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    orderBy: FeedsOrderBy = FeedsOrderBy.Latest,
    unreadOnly: Boolean = false,
    hideGroupedFeeds: Boolean = false,
  ): PagingSource<Int, Source> {
    val unreadOnlyFlag = if (unreadOnly) 1L else 0L
    val hideGroupedFeedsFlag = if (hideGroupedFeeds) 1L else 0L
    return ReadOnlyQueryPagingSource(
      countQuery =
        sourceQueries.sourcesCount(
          hideGroupedFeeds = hideGroupedFeedsFlag,
          unreadOnly = unreadOnlyFlag,
          postsAfter = postsAfter,
          postsUpperBound = postsUpperBound,
        ),
      context = dispatchersProvider.databaseRead,
      queryProvider = { limit, offset ->
        sourceQueries.sources(
          postsAfter = postsAfter,
          postsUpperBound = postsUpperBound,
          hideGroupedFeeds = hideGroupedFeedsFlag,
          unreadOnly = unreadOnlyFlag,
          orderBy = orderBy.value,
          limit = limit,
          offset = offset,
          mapper = ::mapToSource,
        )
      },
    )
  }

  fun source(
    id: String,
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
  ): Flow<Source?> {
    return sourceQueries
      .source(
        postsAfter = postsAfter,
        postsUpperBound = postsUpperBound,
        id = id,
        mapper = ::mapToSource,
      )
      .asFlow()
      .mapToOneOrNull(dispatchersProvider.databaseRead)
  }

  fun activeSourceNames(): Flow<Map<String, String>> {
    return sourceQueries
      .activeSourceNames { id, name -> id to name }
      .asFlow()
      .mapToList(dispatchersProvider.databaseRead)
      .map { it.toMap() }
  }

  fun searchSources(searchQuery: String): PagingSource<Int, Source> {
    val escapedQuery =
      searchQuery.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
    return ReadOnlyQueryPagingSource(
      countQuery = sourceQueries.searchSourcesCount(searchQuery = escapedQuery),
      context = dispatchersProvider.databaseRead,
      queryProvider = { limit, offset ->
        sourceQueries.searchSources(
          searchQuery = escapedQuery,
          limit = limit,
          offset = offset,
          mapper = ::mapToSource,
        )
      },
    )
  }

  fun topLevelSources(
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    orderBy: FeedsOrderBy = FeedsOrderBy.Latest,
    unreadOnly: Boolean = false,
  ): Flow<List<Source>> {
    val unreadOnlyFlag = if (unreadOnly) 1L else 0L
    return sourceQueries
      .topLevelSources(
        postsAfter = postsAfter,
        postsUpperBound = postsUpperBound,
        orderBy = orderBy.value,
        unreadOnly = unreadOnlyFlag,
        mapper = ::mapToSource,
      )
      .asFlow()
      .mapToList(dispatchersProvider.databaseRead)
  }

  suspend fun topLevelSourcesBlocking(
    orderBy: FeedsOrderBy,
    unreadOnly: Boolean = false,
  ): List<Source> {
    val unreadOnlyFlag = if (unreadOnly) 1L else 0L
    return sourceQueries
      .topLevelSources(
        postsAfter = Instant.DISTANT_PAST,
        postsUpperBound = Instant.DISTANT_FUTURE,
        orderBy = orderBy.value,
        unreadOnly = unreadOnlyFlag,
        mapper = ::mapToSource,
      )
      .executeAsList()
  }

  fun feedGroups(
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    orderBy: FeedsOrderBy = FeedsOrderBy.Latest,
    unreadOnly: Boolean = false,
  ): Flow<List<FeedGroup>> {
    val unreadOnlyFlag = if (unreadOnly) 1L else 0L
    return sourceQueries
      .feedGroups(
        postsAfter = postsAfter,
        postsUpperBound = postsUpperBound,
        unreadOnly = unreadOnlyFlag,
        orderBy = orderBy.value,
        mapper = ::mapToFeedGroup,
      )
      .asFlow()
      .mapToList(dispatchersProvider.databaseRead)
  }

  fun feeds(
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    orderBy: FeedsOrderBy = FeedsOrderBy.Latest,
    unreadOnly: Boolean = false,
    hideGroupedFeeds: Boolean = false,
  ): PagingSource<Int, Feed> {
    val unreadOnlyFlag = if (unreadOnly) 1L else 0L
    val hideGroupedFeedsFlag = if (hideGroupedFeeds) 1L else 0L
    return ReadOnlyQueryPagingSource(
      countQuery =
        sourceQueries.feedsCount(
          hideGroupedFeeds = hideGroupedFeedsFlag,
          unreadOnly = unreadOnlyFlag,
          postsAfter = postsAfter,
          postsUpperBound = postsUpperBound,
        ),
      context = dispatchersProvider.databaseRead,
      queryProvider = { limit, offset ->
        sourceQueries.feeds(
          postsAfter = postsAfter,
          postsUpperBound = postsUpperBound,
          hideGroupedFeeds = hideGroupedFeedsFlag,
          unreadOnly = unreadOnlyFlag,
          orderBy = orderBy.value,
          limit = limit,
          offset = offset,
          mapper = ::mapToFeed,
        )
      },
    )
  }

  fun feedsInGroups(
    groupIds: Set<String>,
    postsAfter: Instant = Instant.DISTANT_PAST,
    postsUpperBound: Instant = Instant.DISTANT_FUTURE,
    orderBy: FeedsOrderBy = FeedsOrderBy.Latest,
    unreadOnly: Boolean = false,
  ): Flow<Map<String, List<Feed>>> {
    if (groupIds.isEmpty()) {
      return flowOf(emptyMap())
    }
    val unreadOnlyFlag = if (unreadOnly) 1L else 0L
    return sourceQueries
      .feedsInGroups(
        postsAfter = postsAfter,
        postsUpperBound = postsUpperBound,
        groupIds = groupIds,
        unreadOnly = unreadOnlyFlag,
        orderBy = orderBy.value,
        mapper = ::mapToGroupFeedEntry,
      )
      .asFlow()
      .mapToList(dispatchersProvider.databaseRead)
      .map { entries ->
        entries.groupBy(keySelector = { it.first }, valueTransform = { it.second })
      }
  }

  private fun mapToFeedGroup(
    id: String,
    name: String,
    createdAt: Instant,
    pinnedAt: Instant?,
    numberOfUnreadPosts: Long,
    feedIds: String?,
    feedHomepageLinks: String?,
    feedIcons: String?,
    feedShowFavIconSettings: String?,
    updatedAt: Instant,
    pinnedPosition: Double,
    position: Double,
  ): FeedGroup {
    return FeedGroup(
      id = id,
      name = name,
      feedIds = feedIds.orEmpty().splitAndTrim(Constants.GROUP_CONCAT_SEPARATOR),
      feedHomepageLinks =
        feedHomepageLinks.orEmpty().splitAndTrim(Constants.GROUP_CONCAT_SEPARATOR),
      feedIconLinks = feedIcons.orEmpty().splitAndTrim(Constants.GROUP_CONCAT_SEPARATOR),
      feedShowFavIconSettings = mapToFeedShowFavIconSettings(feedShowFavIconSettings),
      createdAt = createdAt,
      updatedAt = updatedAt,
      pinnedAt = pinnedAt,
      numberOfUnreadPosts = numberOfUnreadPosts,
      pinnedPosition = pinnedPosition,
      position = position,
    )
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
    numberOfUnreadPosts: Long,
    pinnedPosition: Double,
    showFeedFavIcon: Boolean,
    remoteId: String?,
    syncError: String?,
    consecutiveFetchErrors: Long,
    isPaused: Boolean,
    position: Double,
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
      numberOfUnreadPosts = numberOfUnreadPosts,
      pinnedPosition = pinnedPosition,
      position = position,
      showFeedFavIcon = showFeedFavIcon,
      remoteId = remoteId,
      syncError = syncError,
      consecutiveFetchErrors = consecutiveFetchErrors,
      isPaused = isPaused,
    )
  }

  private fun mapToGroupFeedEntry(
    feedGroupId: String,
    id: String,
    name: String,
    icon: String,
    description: String,
    link: String,
    homepageLink: String,
    createdAt: Instant,
    pinnedAt: Instant?,
    lastCleanUpAt: Instant?,
    numberOfUnreadPosts: Long,
    pinnedPosition: Double,
    showFeedFavIcon: Boolean,
    remoteId: String?,
    syncError: String?,
    consecutiveFetchErrors: Long,
    isPaused: Boolean,
    position: Double,
  ): Pair<String, Feed> {
    return feedGroupId to
      mapToFeed(
        id = id,
        name = name,
        icon = icon,
        description = description,
        link = link,
        homepageLink = homepageLink,
        createdAt = createdAt,
        pinnedAt = pinnedAt,
        lastCleanUpAt = lastCleanUpAt,
        numberOfUnreadPosts = numberOfUnreadPosts,
        pinnedPosition = pinnedPosition,
        showFeedFavIcon = showFeedFavIcon,
        remoteId = remoteId,
        syncError = syncError,
        consecutiveFetchErrors = consecutiveFetchErrors,
        isPaused = isPaused,
        position = position,
      )
  }

  private fun mapToSource(
    type: String,
    id: String,
    name: String,
    icon: String?,
    description: String?,
    link: String?,
    homepageLink: String?,
    createdAt: Instant,
    pinnedAt: Instant?,
    lastCleanUpAt: Instant?,
    numberOfUnreadPosts: Long,
    feedIds: String?,
    feedHomepageLinks: String?,
    feedIcons: String?,
    feedShowFavIconSettings: String?,
    updatedAt: Instant?,
    pinnedPosition: Double,
    showFeedFavIcon: Boolean?,
    remoteId: String?,
    syncError: String?,
    consecutiveFetchErrors: Long,
    isPaused: Boolean,
    position: Double,
  ): Source {
    return if (type == "group") {
      FeedGroup(
        id = id,
        name = name,
        feedIds = feedIds.orEmpty().splitAndTrim(Constants.GROUP_CONCAT_SEPARATOR),
        feedHomepageLinks =
          feedHomepageLinks.orEmpty().splitAndTrim(Constants.GROUP_CONCAT_SEPARATOR),
        feedIconLinks = feedIcons.orEmpty().splitAndTrim(Constants.GROUP_CONCAT_SEPARATOR),
        feedShowFavIconSettings = mapToFeedShowFavIconSettings(feedShowFavIconSettings),
        createdAt = createdAt,
        updatedAt = updatedAt!!,
        pinnedAt = pinnedAt,
        numberOfUnreadPosts = numberOfUnreadPosts,
        pinnedPosition = pinnedPosition,
        position = position,
      )
    } else {
      Feed(
        id = id,
        name = name,
        icon = icon!!,
        description = description!!,
        link = link!!,
        homepageLink = homepageLink!!,
        createdAt = createdAt,
        pinnedAt = pinnedAt,
        lastCleanUpAt = lastCleanUpAt,
        numberOfUnreadPosts = numberOfUnreadPosts,
        pinnedPosition = pinnedPosition,
        position = position,
        showFeedFavIcon = showFeedFavIcon ?: true,
        remoteId = remoteId,
        syncError = syncError,
        consecutiveFetchErrors = consecutiveFetchErrors,
        isPaused = isPaused,
      )
    }
  }
}
