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
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.data.database.ReaderDatabase
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest

class BalancedSortTest {

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var database: ReaderDatabase
  private lateinit var postRepository: PostRepository

  @BeforeTest
  fun setup() {
    driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    database = createTestDatabase(driver)
    postRepository = TestRepositories(driver = driver, database = database).postRepository
  }

  @AfterTest
  fun tearDown() {
    driver.close()
  }

  @Test
  fun balancedSortInterleavesFeedsWithinEachDay() = runTest {
    insertBalancedFixture()

    val posts =
      postRepository
        .allPosts(activeSourceIds = emptyList(), postsSortOrder = PostsSortOrder.Balanced)
        .loadIds()
    assertEquals(balancedFixtureOrder, posts)

    balancedFixtureOrder.forEachIndexed { index, id ->
      val position =
        postRepository.postPosition(
          postId = id,
          activeSourceIds = emptyList(),
          postsSortOrder = PostsSortOrder.Balanced,
        )
      assertEquals(index, position, "Position mismatch for $id")
    }
  }

  @Test
  fun balancedFeaturedPostsComeFromTheBalancedOrder() = runTest {
    insertBalancedFixture()

    val featured =
      postRepository.featuredPostsBlocking(
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Balanced,
        limit = 2,
      )
    assertEquals(listOf("news-today-0", "blogA-today"), featured.map { it.id })

    val nonFeatured =
      postRepository
        .nonFeaturedPosts(
          activeSourceIds = emptyList(),
          postsSortOrder = PostsSortOrder.Balanced,
          numberOfFeaturedPosts = 2,
        )
        .loadIds()
    assertEquals(balancedFixtureOrder - featured.map { it.id }.toSet(), nonFeatured)

    nonFeatured.forEachIndexed { index, id ->
      val position =
        postRepository.nonFeaturedPostPosition(
          postId = id,
          activeSourceIds = emptyList(),
          postsSortOrder = PostsSortOrder.Balanced,
          numberOfFeaturedPosts = 2,
        )
      assertEquals(index, position, "Non-featured position mismatch for $id")
    }
  }

  @Test
  fun balancedUnreadOrderStaysStableAsPostsAreRead() = runTest {
    insertBalancedFixture()
    postRepository.updatePostReadStatus(read = true, id = "news-today-0", recordHistory = false)

    val unread =
      postRepository
        .allPosts(
          activeSourceIds = emptyList(),
          postsSortOrder = PostsSortOrder.Balanced,
          unreadOnly = true,
        )
        .loadIds()
    assertEquals(balancedFixtureOrder - "news-today-0", unread)

    val readPostPosition =
      postRepository.postPosition(
        postId = "news-today-0",
        sourceId = "news",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Balanced,
        unreadOnly = true,
      )
    assertEquals(0, readPostPosition)
  }

  @Test
  fun balancedPostPositionIsNullForUnknownPost() = runTest {
    insertBalancedFixture()

    val position =
      postRepository.postPosition(
        postId = "missing",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Balanced,
      )
    assertNull(position)
  }

  @Test
  fun markPostsAboveAndBelowAsReadFollowsBalancedOrder() = runTest {
    upsertTestFeed(id = "news", name = "News")
    upsertTestFeed(id = "blog", name = "Blog")

    for (i in 0 until 3) {
      insertPost(id = "news-$i", sourceId = "news", postDate = localTime(day = 11, hour = 20 - i))
    }
    insertPost(id = "blog-0", sourceId = "blog", postDate = localTime(day = 11, hour = 8))
    insertPost(id = "blog-1", sourceId = "blog", postDate = localTime(day = 10, hour = 7))

    val anchor = postRepository.postOrNull("news-1")!!
    val markedAbove =
      postRepository.markPostsAboveAsRead(
        postId = anchor.id,
        postSourceId = anchor.sourceId,
        postDate = anchor.postDate,
        postCreatedAt = anchor.createdAt,
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Balanced,
      )
    assertEquals(setOf(PostKey("news-0", "news"), PostKey("blog-0", "blog")), markedAbove)

    postRepository.updatePostReadStatusByKeys(posts = markedAbove, read = false)

    val markedBelow =
      postRepository.markPostsBelowAsRead(
        postId = anchor.id,
        postSourceId = anchor.sourceId,
        postDate = anchor.postDate,
        postCreatedAt = anchor.createdAt,
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Balanced,
      )
    assertEquals(setOf(PostKey("news-2", "news"), PostKey("blog-1", "blog")), markedBelow)
  }

  @Test
  fun balancedKeepsPostsWithVeryOldDates() = runTest {
    upsertTestFeed(id = "news", name = "News")
    upsertTestFeed(id = "blog", name = "Blog")
    insertPost(id = "today", sourceId = "news", postDate = localTime(day = 11, hour = 9))
    insertPost(id = "nineties", sourceId = "blog", postDate = Instant.parse("1998-05-04T10:00:00Z"))
    insertPost(id = "epoch", sourceId = "news", postDate = Instant.fromEpochMilliseconds(0))
    insertPost(id = "sixties", sourceId = "blog", postDate = Instant.parse("1965-03-02T10:00:00Z"))
    val expected = listOf("today", "nineties", "epoch", "sixties")

    listOf(1, 2, 50).forEach { pageSize ->
      val paged =
        expected.indices.step(pageSize).flatMap { offset -> balancedPage(offset, pageSize) }
      assertEquals(expected, paged, "Failed for page size $pageSize")
    }
  }

  @Test
  fun balancedUnreadHandlesFewAndNoUnreadPosts() = runTest {
    insertBalancedFixture()
    val unreadIds = listOf("blogA-today", "news-yesterday-1")
    (balancedFixtureOrder - unreadIds.toSet()).forEach { id ->
      postRepository.updatePostReadStatus(read = true, id = id, recordHistory = false)
    }
    assertEquals(unreadIds, unreadBalancedIds())

    unreadIds.forEach { id ->
      postRepository.updatePostReadStatus(read = true, id = id, recordHistory = false)
    }
    assertEquals(emptyList(), unreadBalancedIds())
  }

  @Test
  fun balancedMatchesLatestForASingleFeed() = runTest {
    insertBalancedFixture()

    val balanced = idsFor(PostsSortOrder.Balanced, listOf("news"))
    assertEquals(idsFor(PostsSortOrder.Latest, listOf("news")), balanced)
    balanced.forEachIndexed { index, id ->
      val position =
        postRepository.postPosition(
          postId = id,
          activeSourceIds = listOf("news"),
          postsSortOrder = PostsSortOrder.Balanced,
        )
      assertEquals(index, position)
    }
  }

  @Test
  fun markPostsBelowAsReadMarksNothingWhenTheAnchorIsGone() = runTest {
    insertBalancedFixture()

    val marked =
      postRepository.markPostsBelowAsRead(
        postId = "deleted",
        postSourceId = "news",
        postDate = localTime(day = 11, hour = 12),
        postCreatedAt = Instant.fromEpochMilliseconds(0),
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Balanced,
      )

    assertEquals(emptySet(), marked)
    assertEquals(balancedFixtureOrder, unreadBalancedIds())
  }

  private suspend fun unreadBalancedIds(): List<String> =
    postRepository
      .allPosts(
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Balanced,
        unreadOnly = true,
      )
      .loadIds()

  private suspend fun idsFor(sortOrder: PostsSortOrder, sourceIds: List<String>): List<String> =
    postRepository.allPosts(activeSourceIds = sourceIds, postsSortOrder = sortOrder).loadIds()

  private suspend fun balancedPage(offset: Int, pageSize: Int): List<String> =
    (postRepository
        .allPosts(activeSourceIds = emptyList(), postsSortOrder = PostsSortOrder.Balanced)
        .load(PagingSource.LoadParams.Append(offset, pageSize, placeholdersEnabled = false))
        as PagingSource.LoadResult.Page)
      .data
      .map { it.id }

  private val balancedFixtureOrder =
    listOf(
      "news-today-0",
      "blogB-today-0",
      "blogA-today",
      "news-today-1",
      "blogB-today-1",
      "news-today-2",
      "news-today-3",
      "news-yesterday-0",
      "blogA-yesterday",
      "news-yesterday-1",
    )

  private fun insertBalancedFixture() {
    upsertTestFeed(id = "news", name = "News")
    upsertTestFeed(id = "blogA", name = "Blog A")
    upsertTestFeed(id = "blogB", name = "Blog B")

    for (i in 0 until 4) {
      insertPost(
        id = "news-today-$i",
        sourceId = "news",
        postDate = localTime(day = 11, hour = 20 - i),
        imageUrl = "https://example.com/news-$i.jpg",
      )
    }
    insertPost(
      id = "blogA-today",
      sourceId = "blogA",
      postDate = localTime(day = 11, hour = 11),
      imageUrl = "https://example.com/blog-a.jpg",
    )
    insertPost(id = "blogB-today-0", sourceId = "blogB", postDate = localTime(day = 11, hour = 12))
    insertPost(id = "blogB-today-1", sourceId = "blogB", postDate = localTime(day = 11, hour = 9))
    insertPost(
      id = "news-yesterday-0",
      sourceId = "news",
      postDate = localTime(day = 10, hour = 18),
    )
    insertPost(
      id = "news-yesterday-1",
      sourceId = "news",
      postDate = localTime(day = 10, hour = 17),
    )
    insertPost(id = "blogA-yesterday", sourceId = "blogA", postDate = localTime(day = 10, hour = 8))
  }

  private suspend fun PagingSource<Int, ResolvedPost>.loadIds(): List<String> =
    (load(PagingSource.LoadParams.Refresh(key = null, loadSize = 50, placeholdersEnabled = false))
        as PagingSource.LoadResult.Page)
      .data
      .map { it.id }

  private fun localTime(day: Int, hour: Int): Instant =
    Instant.fromEpochMilliseconds(
      LocalDate.of(2026, 12, day)
        .atTime(hour, 0)
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()
    )

  private fun upsertTestFeed(id: String, name: String) {
    database.feedQueries.upsert(
      id = id,
      name = name,
      icon = "icon",
      description = "description",
      homepageLink = "https://$id.example.com",
      createdAt = Instant.fromEpochMilliseconds(0),
      link = "https://$id.example.com/rss",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = false,
      lastUpdatedAt = Instant.fromEpochMilliseconds(0),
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
