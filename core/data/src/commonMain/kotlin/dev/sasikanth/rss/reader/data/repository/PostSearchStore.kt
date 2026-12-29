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
import dev.sasikanth.rss.reader.core.model.local.PostFlag
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.SearchAuthor
import dev.sasikanth.rss.reader.core.model.local.SearchFilters
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.core.model.local.resolveBounds
import dev.sasikanth.rss.reader.data.database.PostSearchFTSQueries
import dev.sasikanth.rss.reader.data.database.ReadOnlyQueryPagingSource
import dev.sasikanth.rss.reader.data.utils.resolveSearchSnippet
import dev.sasikanth.rss.reader.data.utils.sanitizeSearchQuery
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.time.Instant
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone

internal class PostSearchStore(
  private val postSearchFTSQueries: PostSearchFTSQueries,
  private val dispatchersProvider: DispatchersProvider,
) {
  suspend fun searchAuthors(
    query: String,
    searchQuery: String,
    sourceIds: List<String>,
    filters: SearchFilters,
    sessionPostIds: List<String>,
    now: Instant,
    timeZone: TimeZone,
    limit: Long,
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
    sourceIds: List<String>,
    filters: SearchFilters,
    sessionPostIds: List<String>,
    now: Instant,
    timeZone: TimeZone,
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
}

private class EmptyPagingSource<Value : Any> : PagingSource<Int, Value>() {
  override fun getRefreshKey(state: PagingState<Int, Value>): Int? = null

  override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Value> {
    return LoadResult.Page(data = emptyList(), prevKey = null, nextKey = null)
  }
}
