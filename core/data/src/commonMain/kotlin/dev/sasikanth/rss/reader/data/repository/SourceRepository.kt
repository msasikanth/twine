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
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.data.database.ReadOnlyQueryPagingSource
import dev.sasikanth.rss.reader.data.database.SourceQueries
import dev.sasikanth.rss.reader.data.utils.Constants
import dev.sasikanth.rss.reader.data.utils.mapToFeedShowFavIconSettings
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import dev.sasikanth.rss.reader.util.splitAndTrim
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class SourceRepository(
  private val sourceQueries: SourceQueries,
  private val dispatchersProvider: DispatchersProvider,
) {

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
