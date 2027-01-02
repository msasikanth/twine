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
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.sasikanth.rss.reader.core.model.local.PostsSortOrder
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.data.database.ReaderDatabase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class PostRepositoryTest {

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var database: ReaderDatabase
  private lateinit var postRepository: PostRepository
  private lateinit var feedRepository: FeedRepository

  @BeforeTest
  fun setup() {
    driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    database = createTestDatabase(driver)
    val repos = TestRepositories(driver = driver, database = database)
    postRepository = repos.postRepository
    feedRepository = repos.feedRepository
  }

  @AfterTest
  fun tearDown() {
    driver.close()
  }

  @Test
  fun featuredPostsShouldRespectSortOrder() = runTest {
    val feedId = "feed-1"
    insertFeed(id = feedId)

    val now = Instant.fromEpochMilliseconds(1000000000)
    insertPost(
      id = "post-1",
      sourceId = feedId,
      postDate = now.minus(1.hours),
      imageUrl = "image-1",
    )
    insertPost(
      id = "post-2",
      sourceId = feedId,
      postDate = now.minus(2.hours),
      imageUrl = "image-2",
    )

    val featuredLatest =
      postRepository
        .featuredPosts(activeSourceIds = emptyList(), postsSortOrder = PostsSortOrder.Latest)
        .first()

    assertEquals(2, featuredLatest.size)
    assertEquals("post-1", featuredLatest[0].id)
    assertEquals("post-2", featuredLatest[1].id)

    val featuredOldest =
      postRepository
        .featuredPosts(activeSourceIds = emptyList(), postsSortOrder = PostsSortOrder.Oldest)
        .first()

    assertEquals(2, featuredOldest.size)
    assertEquals("post-2", featuredOldest[0].id)
    assertEquals("post-1", featuredOldest[1].id)
  }

  @Test
  fun postPositionShouldRespectSortOrder() = runTest {
    val feedId = "feed-1"
    insertFeed(id = feedId)

    val now = Instant.fromEpochMilliseconds(1000000000)
    insertPost(id = "post-1", sourceId = feedId, postDate = now.minus(1.hours))
    insertPost(id = "post-2", sourceId = feedId, postDate = now.minus(2.hours))
    insertPost(id = "post-3", sourceId = feedId, postDate = now.minus(3.hours))

    assertEquals(
      0,
      postRepository.postPosition(
        postId = "post-1",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Latest,
      ),
    )
    assertEquals(
      1,
      postRepository.postPosition(
        postId = "post-2",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Latest,
      ),
    )
    assertEquals(
      2,
      postRepository.postPosition(
        postId = "post-3",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Latest,
      ),
    )

    assertEquals(
      2,
      postRepository.postPosition(
        postId = "post-1",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Oldest,
      ),
    )
    assertEquals(
      1,
      postRepository.postPosition(
        postId = "post-2",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Oldest,
      ),
    )
    assertEquals(
      0,
      postRepository.postPosition(
        postId = "post-3",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Oldest,
      ),
    )
  }

  @Test
  fun nonFeaturedPostPositionShouldRespectSortOrderAndFeaturedPosts() = runTest {
    val feedId = "feed-1"
    insertFeed(id = feedId)

    val now = Instant.fromEpochMilliseconds(1000000000)
    insertPost(
      id = "post-1",
      sourceId = feedId,
      postDate = now.minus(1.hours),
      imageUrl = "image-1",
    )
    insertPost(
      id = "post-2",
      sourceId = feedId,
      postDate = now.minus(2.hours),
      imageUrl = "image-2",
    )
    insertPost(id = "post-3", sourceId = feedId, postDate = now.minus(3.hours))
    insertPost(id = "post-4", sourceId = feedId, postDate = now.minus(4.hours))

    val featuredPostsAfter = now.minus(24.hours)
    assertEquals(
      0,
      postRepository.nonFeaturedPostPosition(
        postId = "post-3",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Latest,
        featuredPostsAfter = featuredPostsAfter,
        numberOfFeaturedPosts = 2,
      ),
    )
    assertEquals(
      1,
      postRepository.nonFeaturedPostPosition(
        postId = "post-4",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Latest,
        featuredPostsAfter = featuredPostsAfter,
        numberOfFeaturedPosts = 2,
      ),
    )

    assertEquals(
      1,
      postRepository.nonFeaturedPostPosition(
        postId = "post-3",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Oldest,
        featuredPostsAfter = featuredPostsAfter,
        numberOfFeaturedPosts = 2,
      ),
    )
    assertEquals(
      0,
      postRepository.nonFeaturedPostPosition(
        postId = "post-4",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Oldest,
        featuredPostsAfter = featuredPostsAfter,
        numberOfFeaturedPosts = 2,
      ),
    )
  }

  @Test
  fun updateSeedColorsShouldUpdateMultiplePosts() = runTest {
    val feedId = "feed-1"
    insertFeed(id = feedId)

    insertPost(id = "post-1", sourceId = feedId, postDate = Instant.fromEpochMilliseconds(0))
    insertPost(id = "post-2", sourceId = feedId, postDate = Instant.fromEpochMilliseconds(0))

    postRepository.updateSeedColors(mapOf("post-1" to 123, "post-2" to 456))

    assertEquals(123, postRepository.postOrNull("post-1")!!.seedColor)
    assertEquals(456, postRepository.postOrNull("post-2")!!.seedColor)
  }

  @Test
  fun postPositionShouldMatchIndexInAllPostsForAllSortOrders() = runTest {
    val feedId = "feed-1"
    insertFeed(id = feedId)

    val now = Instant.fromEpochMilliseconds(1000000000)
    (1..10).forEach { i ->
      insertPost(id = "post-$i", sourceId = feedId, postDate = now.minus(i.hours))
    }

    PostsSortOrder.entries.forEach { sortOrder ->
      val position0 =
        postRepository.postPosition(
          postId = "post-1",
          activeSourceIds = emptyList(),
          postsSortOrder = sortOrder,
        )
      val position5 =
        postRepository.postPosition(
          postId = "post-6",
          activeSourceIds = emptyList(),
          postsSortOrder = sortOrder,
        )
      val position9 =
        postRepository.postPosition(
          postId = "post-10",
          activeSourceIds = emptyList(),
          postsSortOrder = sortOrder,
        )

      when (sortOrder) {
        PostsSortOrder.Latest,
        PostsSortOrder.AddedLatest,
        PostsSortOrder.Balanced -> {
          assertEquals(0, position0, "Failed for $sortOrder")
          assertEquals(5, position5, "Failed for $sortOrder")
          assertEquals(9, position9, "Failed for $sortOrder")
        }
        PostsSortOrder.Oldest,
        PostsSortOrder.AddedOldest -> {
          assertEquals(9, position0, "Failed for $sortOrder")
          assertEquals(4, position5, "Failed for $sortOrder")
          assertEquals(0, position9, "Failed for $sortOrder")
        }
      }
    }
  }

  @Test
  fun postPositionShouldBreakTiesByPostIdForAllSortOrders() = runTest {
    val feedId = "feed-1"
    insertFeed(id = feedId)

    val now = Instant.fromEpochMilliseconds(1000000000)
    insertPost(id = "post-1", sourceId = feedId, postDate = now.minus(1.hours))
    listOf("post-2", "post-3", "post-4").forEach { id ->
      insertPost(id = id, sourceId = feedId, postDate = now)
    }
    val postIds = listOf("post-1", "post-2", "post-3", "post-4")

    PostsSortOrder.entries.forEach { sortOrder ->
      val positions =
        postIds.associateWith { postId ->
          postRepository.postPosition(
            postId = postId,
            activeSourceIds = emptyList(),
            postsSortOrder = sortOrder,
          )
        }
      val nonFeaturedPositions =
        postIds.associateWith { postId ->
          postRepository.nonFeaturedPostPosition(
            postId = postId,
            activeSourceIds = emptyList(),
            postsSortOrder = sortOrder,
          )
        }

      val expected =
        when (sortOrder) {
          PostsSortOrder.Latest,
          PostsSortOrder.AddedLatest,
          PostsSortOrder.Balanced ->
            mapOf("post-4" to 0, "post-3" to 1, "post-2" to 2, "post-1" to 3)
          PostsSortOrder.Oldest,
          PostsSortOrder.AddedOldest ->
            mapOf("post-1" to 0, "post-2" to 1, "post-3" to 2, "post-4" to 3)
        }
      assertEquals(expected, positions, "Failed for $sortOrder")
      assertEquals(expected, nonFeaturedPositions, "Failed for $sortOrder")
    }
  }

  @Test
  fun markPostsAsReadOnScrollPinsInUnreadSessionUntilCleared() = runTest {
    val now = Instant.fromEpochSeconds(1_700_000_000)
    insertFeed(id = "feed-1", createdAt = now - 10.days)
    (1..8).forEach { i ->
      insertPost(
        id = "post-$i",
        sourceId = "feed-1",
        postDate = now - i.hours,
        imageUrl = "https://example.com/img-$i.jpg",
        createdAt = now - i.hours,
      )
    }

    val featuredAfter = now - 24.hours
    val upperBound = now + 1.hours

    val initialFeatured =
      postRepository
        .featuredPosts(
          activeSourceIds = emptyList(),
          postsSortOrder = PostsSortOrder.Latest,
          unreadOnly = true,
          after = Instant.DISTANT_PAST,
          featuredPostsAfter = featuredAfter,
          postsUpperBound = upperBound,
        )
        .first()
    assertEquals((1..6).map { "post-$it" }, initialFeatured.map { it.id })

    val initialNonFeatured =
      (postRepository
          .nonFeaturedPosts(
            activeSourceIds = emptyList(),
            postsSortOrder = PostsSortOrder.Latest,
            unreadOnly = true,
            after = Instant.DISTANT_PAST,
            featuredPostsAfter = featuredAfter,
            postsUpperBound = upperBound,
          )
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = true)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("post-7", "post-8"), initialNonFeatured.map { it.id })

    postRepository.markPostsAsReadOnScroll(
      postIds = setOf("post-1", "post-7"),
      pinInUnreadSession = true,
    )

    assertEquals(6L, database.postQueries.totalUnreadPostsCount().executeAsOne())
    assertEquals(
      6L,
      database.postQueries.widgetUnreadPostsCount(sessionPostIds = emptyList()).executeAsOne(),
    )

    val pinnedFeatured =
      postRepository
        .featuredPosts(
          activeSourceIds = emptyList(),
          postsSortOrder = PostsSortOrder.Latest,
          unreadOnly = true,
          after = Instant.DISTANT_PAST,
          featuredPostsAfter = featuredAfter,
          postsUpperBound = upperBound,
        )
        .first()
    assertEquals((1..6).map { "post-$it" }, pinnedFeatured.map { it.id })
    assertTrue(pinnedFeatured.first().read)

    val pinnedNonFeatured =
      (postRepository
          .nonFeaturedPosts(
            activeSourceIds = emptyList(),
            postsSortOrder = PostsSortOrder.Latest,
            unreadOnly = true,
            after = Instant.DISTANT_PAST,
            featuredPostsAfter = featuredAfter,
            postsUpperBound = upperBound,
          )
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = true)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("post-7", "post-8"), pinnedNonFeatured.map { it.id })
    assertTrue(pinnedNonFeatured.first().read)
    assertEquals(
      7,
      postRepository.postPosition(
        postId = "post-8",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Latest,
        unreadOnly = true,
        after = Instant.DISTANT_PAST,
        postsUpperBound = upperBound,
      ),
    )

    val updatedAtAfterFirstScroll = postRepository.postOrNull("post-1")!!.updatedAt
    postRepository.markPostsAsReadOnScroll(postIds = setOf("post-1"), pinInUnreadSession = true)
    assertEquals(updatedAtAfterFirstScroll, postRepository.postOrNull("post-1")!!.updatedAt)

    postRepository.clearUnreadSessionPosts()
    val afterClearFeatured =
      postRepository
        .featuredPosts(
          activeSourceIds = emptyList(),
          postsSortOrder = PostsSortOrder.Latest,
          unreadOnly = true,
          after = Instant.DISTANT_PAST,
          featuredPostsAfter = featuredAfter,
          postsUpperBound = upperBound,
        )
        .first()
    assertEquals(
      listOf("post-2", "post-3", "post-4", "post-5", "post-6", "post-8"),
      afterClearFeatured.map { it.id },
    )
  }

  @Test
  fun markPostsAsReadOnScrollDoesNotPinWhenPinDisabledAndManualToggleUnpins() = runTest {
    val now = Instant.fromEpochSeconds(1_700_000_000)
    insertFeed(id = "feed-1", createdAt = now - 10.days)
    insertPost(
      id = "post-1",
      sourceId = "feed-1",
      postDate = now - 1.hours,
      createdAt = now - 1.hours,
    )
    insertPost(
      id = "post-2",
      sourceId = "feed-1",
      postDate = now - 2.hours,
      createdAt = now - 2.hours,
    )
    insertPost(
      id = "post-3",
      sourceId = "feed-1",
      postDate = now - 3.hours,
      createdAt = now - 3.hours,
    )

    postRepository.markPostsAsReadOnScroll(postIds = setOf("post-1"), pinInUnreadSession = false)
    postRepository.markPostsAsReadOnScroll(postIds = setOf("post-2"), pinInUnreadSession = true)

    val unreadAfterScroll =
      (postRepository
          .allPosts(
            activeSourceIds = emptyList(),
            postsSortOrder = PostsSortOrder.Latest,
            unreadOnly = true,
            after = Instant.DISTANT_PAST,
            postsUpperBound = now + 1.hours,
          )
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = true)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("post-2", "post-3"), unreadAfterScroll.map { it.id })

    postRepository.updatePostReadStatus(read = true, id = "post-2")
    val unreadAfterManualToggle =
      (postRepository
          .allPosts(
            activeSourceIds = emptyList(),
            postsSortOrder = PostsSortOrder.Latest,
            unreadOnly = true,
            after = Instant.DISTANT_PAST,
            postsUpperBound = now + 1.hours,
          )
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = true)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("post-3"), unreadAfterManualToggle.map { it.id })
  }

  @Test
  fun unreadPostsCountExcludesReadDeletedAndHiddenFeedPosts() = runTest {
    val visibleFeedId =
      feedRepository.upsertFeedWithPosts(
        feedPayload =
          FeedPayload(
            name = "Visible Feed",
            icon = "",
            description = "",
            homepageLink = "https://visible.example",
            link = "https://visible.example/feed.xml",
            posts = emptyFlow(),
          )
      )
    val hiddenFeedId =
      feedRepository.upsertFeedWithPosts(
        feedPayload =
          FeedPayload(
            name = "Hidden Feed",
            icon = "",
            description = "",
            homepageLink = "https://hidden.example",
            link = "https://hidden.example/feed.xml",
            posts = emptyFlow(),
          )
      )
    val deletedFeedId =
      feedRepository.upsertFeedWithPosts(
        feedPayload =
          FeedPayload(
            name = "Deleted Feed",
            icon = "",
            description = "",
            homepageLink = "https://deleted.example",
            link = "https://deleted.example/feed.xml",
            posts = emptyFlow(),
          )
      )

    val now = Instant.fromEpochMilliseconds(10_000L)
    insertPost(id = "visible-1", sourceId = visibleFeedId, postDate = now)
    insertPost(id = "visible-2", sourceId = visibleFeedId, postDate = now)
    insertPost(id = "hidden-1", sourceId = hiddenFeedId, postDate = now)
    insertPost(id = "deleted-1", sourceId = deletedFeedId, postDate = now)

    assertEquals(4L, postRepository.unreadPostsCount().first())

    postRepository.updatePostReadStatus(read = true, id = "visible-1")
    assertEquals(3L, postRepository.unreadPostsCount().first())

    database.feedQueries.updateHideFromAllFeeds(
      hideFromAllFeeds = true,
      id = hiddenFeedId,
      lastUpdatedAt = now,
    )
    assertEquals(2L, postRepository.unreadPostsCount().first())
    assertEquals(
      2L,
      database.postQueries.widgetUnreadPostsCount(sessionPostIds = emptyList()).executeAsOne(),
    )

    feedRepository.removeFeed(deletedFeedId)
    assertEquals(1L, postRepository.unreadPostsCount().first())
    assertEquals(
      1L,
      database.postQueries.widgetUnreadPostsCount(sessionPostIds = emptyList()).executeAsOne(),
    )
  }

  private fun insertFeed(id: String, createdAt: Instant = Instant.fromEpochMilliseconds(0)) {
    database.feedQueries.upsert(
      id = id,
      name = "Feed 1",
      icon = "icon",
      description = "description",
      homepageLink = "homepage",
      createdAt = createdAt,
      link = "link-$id",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = false,
      lastUpdatedAt = createdAt,
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )
  }

  private fun insertPost(
    id: String,
    sourceId: String,
    postDate: Instant,
    imageUrl: String? = null,
    createdAt: Instant = Instant.fromEpochMilliseconds(0),
  ) {
    database.postQueries.upsert(
      id = id,
      sourceId = sourceId,
      title = "Title $id",
      description = "Description $id",
      imageUrl = imageUrl,
      postDate = postDate,
      createdAt = createdAt,
      updatedAt = Instant.fromEpochMilliseconds(0),
      syncedAt = Instant.fromEpochMilliseconds(0),
      link = "link-$id",
      commentsLink = null,
      audioUrl = null,
      remoteId = null,
      isDateParsedCorrectly = 1L,
      contentType = 0L,
    )
  }
}
