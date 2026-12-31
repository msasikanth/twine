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

package dev.sasikanth.rss.reader.home

import dev.sasikanth.rss.reader.core.model.local.FeaturedPostItem
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.PostsType
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.data.repository.ObservableActiveReaderPost
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.utils.PostsFilterUtils
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.collections.immutable.ImmutableList
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

internal class HomePostPositionResolver(
  private val postRepository: PostRepository,
  private val observableActiveReaderPost: ObservableActiveReaderPost,
  private val stateProvider: () -> HomeState,
  private val effectiveFeaturedPostsProvider: () -> ImmutableList<FeaturedPostItem>,
  private val exitingPostIdsProvider: () -> Set<String>,
) {

  suspend fun resolveClickedPostPosition(post: ResolvedPost): Int? {
    val currentState = stateProvider()
    val postsAfter = postsThresholdTime(currentState.postsType, currentState.lastRefreshedAt)
    val activeSourceIds = activeSourceIds(currentState.activeSource)
    val unreadOnly = PostsFilterUtils.shouldGetUnreadPostsOnly(currentState.postsType)
    val postsUpperBound =
      currentState.lastRefreshedAt?.toInstant(TimeZone.currentSystemDefault()) ?: Clock.System.now()

    return postRepository.postPosition(
      postId = post.id,
      sourceId = post.sourceId,
      activeSourceIds = activeSourceIds,
      postsSortOrder = currentState.postsSortOrder,
      groupFeedsByWebsite = currentState.balanceFeedsByWebsite,
      unreadOnly = unreadOnly,
      after = postsAfter,
      postsUpperBound = postsUpperBound,
      sessionPostIds = observableActiveReaderPost.openedPostIds.value.toList(),
    )
  }

  suspend fun calculateHomeIndex(postId: String, index: Int): Int {
    val currentState = stateProvider()
    val featuredPosts = effectiveFeaturedPostsProvider()
    val postsAfter = postsThresholdTime(currentState.postsType, currentState.lastRefreshedAt)
    val activeSourceIds = activeSourceIds(currentState.activeSource)
    val unreadOnly = PostsFilterUtils.shouldGetUnreadPostsOnly(currentState.postsType)
    val lastRefreshedAt =
      currentState.lastRefreshedAt?.toInstant(TimeZone.currentSystemDefault()) ?: Clock.System.now()

    val sessionPostIds =
      (observableActiveReaderPost.allPinnedPostIds() + exitingPostIdsProvider()).toList()

    if (featuredPosts.isEmpty()) {
      return postRepository.postPosition(
        postId = postId,
        activeSourceIds = activeSourceIds,
        postsSortOrder = currentState.postsSortOrder,
        groupFeedsByWebsite = currentState.balanceFeedsByWebsite,
        unreadOnly = unreadOnly,
        after = postsAfter,
        postsUpperBound = lastRefreshedAt,
        sessionPostIds = sessionPostIds,
      ) ?: index
    }

    val featuredPostIndex = featuredPosts.indexOfFirst { it.resolvedPost.id == postId }
    if (featuredPostIndex != -1) {
      return featuredPostIndex
    }

    val featuredPostsAfter = lastRefreshedAt.minus(24.hours)

    if (unreadOnly == true) {
      val featuredWithSelectedPost =
        postRepository.featuredPostsBlocking(
          activeSourceIds = activeSourceIds,
          postsSortOrder = currentState.postsSortOrder,
          groupFeedsByWebsite = currentState.balanceFeedsByWebsite,
          unreadOnly = unreadOnly,
          after = postsAfter,
          featuredPostsAfter = featuredPostsAfter,
          postsUpperBound = lastRefreshedAt,
          sessionPostIds = listOf(postId),
        )
      val previousFeaturedIndex = featuredWithSelectedPost.indexOfFirst { it.id == postId }
      if (previousFeaturedIndex != -1) {
        return previousFeaturedIndex.coerceAtMost(featuredPosts.lastIndex)
      }
    }

    val position =
      postRepository.nonFeaturedPostPosition(
        postId = postId,
        activeSourceIds = activeSourceIds,
        postsSortOrder = currentState.postsSortOrder,
        groupFeedsByWebsite = currentState.balanceFeedsByWebsite,
        unreadOnly = unreadOnly,
        after = postsAfter,
        featuredPostsAfter = featuredPostsAfter,
        postsUpperBound = lastRefreshedAt,
        sessionPostIds = sessionPostIds,
      )

    return if (position != null) {
      position + featuredPosts.size
    } else {
      index
    }
  }
}

internal fun activeSourceIds(activeSource: Source?): List<String> =
  when (activeSource) {
    is Feed -> listOf(activeSource.id)
    is FeedGroup -> activeSource.feedIds
    else -> emptyList()
  }

internal fun postsThresholdTime(postsType: PostsType, lastRefreshedAt: LocalDateTime?): Instant {
  return if (lastRefreshedAt != null) {
    PostsFilterUtils.postsThresholdTime(postsType, lastRefreshedAt)
  } else {
    when (postsType) {
      PostsType.ALL,
      PostsType.UNREAD -> Instant.DISTANT_PAST
      else -> Clock.System.now().minus(24.hours)
    }
  }
}
