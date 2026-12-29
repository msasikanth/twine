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

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.sasikanth.rss.reader.core.model.local.PostFlag
import dev.sasikanth.rss.reader.core.model.local.PostsSortOrder
import dev.sasikanth.rss.reader.data.database.ReaderDatabase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest

class PostReadStateTest {

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var database: ReaderDatabase
  private lateinit var postRepository: PostRepository

  @BeforeTest
  fun setup() {
    driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    database = createTestDatabase(driver)
    val repos = TestRepositories(driver = driver, database = database)
    postRepository = repos.postRepository
  }

  @AfterTest
  fun tearDown() {
    driver.close()
  }

  @Test
  fun markPostsAboveAndBelowAsReadRespectsAllSortOrdersAndReturnsOnlyNewlyMarkedIds() = runTest {
    val feedId = "feed-sort"
    upsertTestFeed(id = feedId, name = "Feed Sort")

    val posts =
      listOf(
        Triple("p1", Instant.fromEpochMilliseconds(100), Instant.fromEpochMilliseconds(500)),
        Triple("p2a", Instant.fromEpochMilliseconds(200), Instant.fromEpochMilliseconds(400)),
        Triple("p2b", Instant.fromEpochMilliseconds(200), Instant.fromEpochMilliseconds(100)),
        Triple("p3", Instant.fromEpochMilliseconds(300), Instant.fromEpochMilliseconds(200)),
        Triple("p4", Instant.fromEpochMilliseconds(400), Instant.fromEpochMilliseconds(300)),
      )
    posts.forEach { (id, date, created) ->
      insertPost(id = id, sourceId = feedId, postDate = date, createdAt = created)
    }

    val expectedOrderBySort =
      mapOf(
        PostsSortOrder.Latest to listOf("p4", "p3", "p2a", "p2b", "p1"),
        PostsSortOrder.Oldest to listOf("p1", "p2b", "p2a", "p3", "p4"),
        PostsSortOrder.AddedLatest to listOf("p1", "p2a", "p4", "p3", "p2b"),
        PostsSortOrder.AddedOldest to listOf("p2b", "p3", "p4", "p2a", "p1"),
      )

    for ((sortOrder, orderedIds) in expectedOrderBySort) {
      val anchorId = orderedIds[2]
      val (_, anchorDate, anchorCreatedAt) = posts.first { it.first == anchorId }
      val expectedAbove = orderedIds.subList(0, 2).map { PostKey(it, feedId) }.toSet()
      val expectedBelow = orderedIds.subList(3, orderedIds.size).map { PostKey(it, feedId) }.toSet()

      val preReadId = orderedIds[0]
      val preReadKey = PostKey(preReadId, feedId)
      postRepository.updatePostReadStatus(
        postIds = posts.map { it.first }.toSet(),
        read = false,
        recordHistory = false,
      )
      postRepository.updatePostReadStatus(read = true, id = preReadId)

      val markedAbove =
        postRepository.markPostsAboveAsRead(
          postId = anchorId,
          postSourceId = feedId,
          postDate = anchorDate,
          postCreatedAt = anchorCreatedAt,
          activeSourceIds = listOf(feedId),
          postsSortOrder = sortOrder,
        )

      assertEquals(expectedAbove - preReadKey, markedAbove, "Above failed for $sortOrder")
      for (id in orderedIds) {
        val shouldBeRead = PostKey(id, feedId) in expectedAbove
        assertEquals(
          shouldBeRead,
          postRepository.postOrNull(id)!!.read,
          "Read mismatch for $id ($sortOrder)",
        )
      }

      postRepository.updatePostReadStatusByKeys(posts = markedAbove, read = false)
      assertEquals(
        true,
        postRepository.postOrNull(preReadId)!!.read,
        "Pre-read lost for $sortOrder",
      )
      for (id in orderedIds - preReadId) {
        assertEquals(
          false,
          postRepository.postOrNull(id)!!.read,
          "Undo failed for $id ($sortOrder)",
        )
      }

      val markedBelow =
        postRepository.markPostsBelowAsRead(
          postId = anchorId,
          postSourceId = feedId,
          postDate = anchorDate,
          postCreatedAt = anchorCreatedAt,
          activeSourceIds = listOf(feedId),
          postsSortOrder = sortOrder,
        )

      assertEquals(expectedBelow, markedBelow, "Below failed for $sortOrder")
      for (id in orderedIds) {
        val shouldBeRead = PostKey(id, feedId) in expectedBelow || id == preReadId
        assertEquals(
          shouldBeRead,
          postRepository.postOrNull(id)!!.read,
          "Below read mismatch for $id ($sortOrder)",
        )
      }
    }
  }

  @Test
  fun markPostsAboveAndBelowAsReadTreatsFeaturedAndListAsUnifiedSequence() = runTest {
    val feedId = "feed-unified"
    upsertTestFeed(id = feedId, name = "Feed Unified")

    val items =
      listOf(
        "f1" to Instant.fromEpochMilliseconds(500),
        "f2" to Instant.fromEpochMilliseconds(400),
        "f3" to Instant.fromEpochMilliseconds(150),
        "p1" to Instant.fromEpochMilliseconds(350),
        "p2" to Instant.fromEpochMilliseconds(250),
        "p3" to Instant.fromEpochMilliseconds(100),
      )
    items.forEach { (id, date) ->
      insertPost(
        id = id,
        sourceId = feedId,
        postDate = date,
        createdAt = Instant.fromEpochMilliseconds(10),
        imageUrl = if (id.startsWith("f")) "https://img/$id.jpg" else null,
      )
    }
    val featuredPosts = listOf("f1", "f2", "f3").map { PostKey(it, feedId) }
    val allIds = items.map { it.first }.toSet()

    suspend fun resetAllUnread() {
      postRepository.updatePostReadStatus(postIds = allIds, read = false, recordHistory = false)
    }

    resetAllUnread()
    assertEquals(
      emptySet(),
      postRepository.markPostsAboveAsRead(
        postId = "f1",
        postSourceId = feedId,
        postDate = Instant.fromEpochMilliseconds(500),
        postCreatedAt = Instant.fromEpochMilliseconds(10),
        activeSourceIds = listOf(feedId),
        postsSortOrder = PostsSortOrder.Latest,
        featuredPosts = featuredPosts,
      ),
    )

    resetAllUnread()
    assertEquals(
      setOf(PostKey("f1", feedId)),
      postRepository.markPostsAboveAsRead(
        postId = "f2",
        postSourceId = feedId,
        postDate = Instant.fromEpochMilliseconds(400),
        postCreatedAt = Instant.fromEpochMilliseconds(10),
        activeSourceIds = listOf(feedId),
        postsSortOrder = PostsSortOrder.Latest,
        featuredPosts = featuredPosts,
      ),
    )

    resetAllUnread()
    assertEquals(
      setOf("f3", "p1", "p2", "p3").map { PostKey(it, feedId) }.toSet(),
      postRepository.markPostsBelowAsRead(
        postId = "f2",
        postSourceId = feedId,
        postDate = Instant.fromEpochMilliseconds(400),
        postCreatedAt = Instant.fromEpochMilliseconds(10),
        activeSourceIds = listOf(feedId),
        postsSortOrder = PostsSortOrder.Latest,
        featuredPosts = featuredPosts,
      ),
    )
    assertEquals(false, postRepository.postOrNull("f1")!!.read)
    assertEquals(false, postRepository.postOrNull("f2")!!.read)

    resetAllUnread()
    assertEquals(
      setOf("f1", "f2", "f3", "p1").map { PostKey(it, feedId) }.toSet(),
      postRepository.markPostsAboveAsRead(
        postId = "p2",
        postSourceId = feedId,
        postDate = Instant.fromEpochMilliseconds(250),
        postCreatedAt = Instant.fromEpochMilliseconds(10),
        activeSourceIds = listOf(feedId),
        postsSortOrder = PostsSortOrder.Latest,
        featuredPosts = featuredPosts,
      ),
    )
    assertEquals(false, postRepository.postOrNull("p2")!!.read)
    assertEquals(false, postRepository.postOrNull("p3")!!.read)

    resetAllUnread()
    assertEquals(
      setOf(PostKey("p2", feedId), PostKey("p3", feedId)),
      postRepository.markPostsBelowAsRead(
        postId = "p1",
        postSourceId = feedId,
        postDate = Instant.fromEpochMilliseconds(350),
        postCreatedAt = Instant.fromEpochMilliseconds(10),
        activeSourceIds = listOf(feedId),
        postsSortOrder = PostsSortOrder.Latest,
        featuredPosts = featuredPosts,
      ),
    )
    assertEquals(false, postRepository.postOrNull("f3")!!.read)
    assertEquals(false, postRepository.postOrNull("p1")!!.read)
  }

  @Test
  fun markPostsAboveAndBelowAsReadRespectsSourceAndVisibilityFilters() = runTest {
    upsertTestFeed(id = "visible-feed", name = "Visible")
    upsertTestFeed(id = "other-feed", name = "Other")
    upsertTestFeed(id = "hidden-feed", name = "Hidden")
    database.feedQueries.updateHideFromAllFeeds(
      hideFromAllFeeds = true,
      id = "hidden-feed",
      lastUpdatedAt = Instant.fromEpochMilliseconds(0),
    )

    insertPost(
      "v-above",
      "visible-feed",
      Instant.fromEpochMilliseconds(500),
      createdAt = Instant.fromEpochMilliseconds(100),
    )
    insertPost(
      "v-blocked",
      "visible-feed",
      Instant.fromEpochMilliseconds(450),
      createdAt = Instant.fromEpochMilliseconds(100),
    )
    database.postQueries.markPostAsBlocked("v-blocked")
    insertPost(
      "v-future-created",
      "visible-feed",
      Instant.fromEpochMilliseconds(420),
      createdAt = Instant.fromEpochMilliseconds(900),
    )
    insertPost(
      "v-anchor",
      "visible-feed",
      Instant.fromEpochMilliseconds(300),
      createdAt = Instant.fromEpochMilliseconds(100),
    )
    insertPost(
      "v-below",
      "visible-feed",
      Instant.fromEpochMilliseconds(200),
      createdAt = Instant.fromEpochMilliseconds(100),
    )
    insertPost(
      "v-too-old",
      "visible-feed",
      Instant.fromEpochMilliseconds(50),
      createdAt = Instant.fromEpochMilliseconds(100),
    )
    insertPost(
      "other-above",
      "other-feed",
      Instant.fromEpochMilliseconds(500),
      createdAt = Instant.fromEpochMilliseconds(100),
    )
    insertPost(
      "hidden-above",
      "hidden-feed",
      Instant.fromEpochMilliseconds(500),
      createdAt = Instant.fromEpochMilliseconds(100),
    )

    val markedAboveFeed =
      postRepository.markPostsAboveAsRead(
        postId = "v-anchor",
        postSourceId = "visible-feed",
        postDate = Instant.fromEpochMilliseconds(300),
        postCreatedAt = Instant.fromEpochMilliseconds(100),
        activeSourceIds = listOf("visible-feed"),
        postsSortOrder = PostsSortOrder.Latest,
        postsAfter = Instant.fromEpochMilliseconds(100),
        postsUpperBound = Instant.fromEpochMilliseconds(500),
      )
    assertEquals(setOf(PostKey("v-above", "visible-feed")), markedAboveFeed)
    assertEquals(false, postRepository.postOrNull("other-above")!!.read)
    assertEquals(false, postRepository.postOrNull("v-blocked")!!.read)
    assertEquals(false, postRepository.postOrNull("v-future-created")!!.read)

    val markedAboveAll =
      postRepository.markPostsAboveAsRead(
        postId = "v-anchor",
        postSourceId = "visible-feed",
        postDate = Instant.fromEpochMilliseconds(300),
        postCreatedAt = Instant.fromEpochMilliseconds(100),
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Latest,
        postsAfter = Instant.fromEpochMilliseconds(100),
        postsUpperBound = Instant.fromEpochMilliseconds(500),
      )
    assertEquals(setOf(PostKey("other-above", "other-feed")), markedAboveAll)
    assertEquals(false, postRepository.postOrNull("hidden-above")!!.read)

    val markedBelowFeed =
      postRepository.markPostsBelowAsRead(
        postId = "v-anchor",
        postSourceId = "visible-feed",
        postDate = Instant.fromEpochMilliseconds(300),
        postCreatedAt = Instant.fromEpochMilliseconds(100),
        activeSourceIds = listOf("visible-feed"),
        postsSortOrder = PostsSortOrder.Latest,
        postsAfter = Instant.fromEpochMilliseconds(100),
        postsUpperBound = Instant.fromEpochMilliseconds(500),
      )
    assertEquals(setOf(PostKey("v-below", "visible-feed")), markedBelowFeed)
    assertEquals(false, postRepository.postOrNull("v-too-old")!!.read)
  }

  @Test
  fun markPostsAboveAndBelowAsReadHandlesDuplicateIdsAcrossFeedsInFeatured() = runTest {
    upsertTestFeed(id = "feed-a", name = "Feed A")
    upsertTestFeed(id = "feed-b", name = "Feed B")

    insertPost(
      id = "dup",
      sourceId = "feed-a",
      postDate = Instant.fromEpochMilliseconds(500),
      createdAt = Instant.fromEpochMilliseconds(10),
      imageUrl = "https://img/dup.jpg",
    )
    insertPost(
      id = "dup",
      sourceId = "feed-b",
      postDate = Instant.fromEpochMilliseconds(500),
      createdAt = Instant.fromEpochMilliseconds(10),
      imageUrl = "https://img/dup.jpg",
    )
    insertPost(
      id = "list-post",
      sourceId = "feed-a",
      postDate = Instant.fromEpochMilliseconds(300),
      createdAt = Instant.fromEpochMilliseconds(10),
    )

    val featuredPosts = listOf(PostKey("dup", "feed-a"), PostKey("dup", "feed-b"))

    val markedBelowFromFirst =
      postRepository.markPostsBelowAsRead(
        postId = "dup",
        postSourceId = "feed-a",
        postDate = Instant.fromEpochMilliseconds(500),
        postCreatedAt = Instant.fromEpochMilliseconds(10),
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Latest,
        featuredPosts = featuredPosts,
      )

    assertEquals(
      setOf(PostKey("dup", "feed-b"), PostKey("list-post", "feed-a")),
      markedBelowFromFirst,
    )
    assertEquals(false, isPostRead("dup", "feed-a"))
    assertEquals(true, isPostRead("dup", "feed-b"))
    assertEquals(true, isPostRead("list-post", "feed-a"))

    postRepository.updatePostReadStatusByKeys(posts = markedBelowFromFirst, read = false)
    assertEquals(false, isPostRead("dup", "feed-b"))
    assertEquals(false, isPostRead("list-post", "feed-a"))

    val markedAboveFromSecond =
      postRepository.markPostsAboveAsRead(
        postId = "dup",
        postSourceId = "feed-b",
        postDate = Instant.fromEpochMilliseconds(500),
        postCreatedAt = Instant.fromEpochMilliseconds(10),
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Latest,
        featuredPosts = featuredPosts,
      )

    assertEquals(setOf(PostKey("dup", "feed-a")), markedAboveFromSecond)
    assertEquals(true, isPostRead("dup", "feed-a"))
    assertEquals(false, isPostRead("dup", "feed-b"))
    assertEquals(false, isPostRead("list-post", "feed-a"))
  }

  @Test
  fun markPostsAboveAndBelowAsReadIsolatesDuplicateIdsAcrossSourcesAndUndo() = runTest {
    upsertTestFeed(id = "feed-a", name = "Feed A")
    upsertTestFeed(id = "feed-b", name = "Feed B")
    upsertTestFeed(id = "hidden-feed", name = "Hidden")
    database.feedQueries.updateHideFromAllFeeds(
      hideFromAllFeeds = true,
      id = "hidden-feed",
      lastUpdatedAt = Instant.fromEpochMilliseconds(0),
    )

    insertPost(
      id = "shared-list",
      sourceId = "feed-a",
      postDate = Instant.fromEpochMilliseconds(400),
      createdAt = Instant.fromEpochMilliseconds(10),
    )
    insertPost(
      id = "shared-list",
      sourceId = "feed-b",
      postDate = Instant.fromEpochMilliseconds(400),
      createdAt = Instant.fromEpochMilliseconds(10),
    )
    database.postQueries.updateReadStatusForPost(
      read = 1L,
      updatedAt = Instant.fromEpochMilliseconds(0),
      id = "shared-list",
      sourceId = "feed-b",
    )
    insertPost(
      id = "shared-featured",
      sourceId = "feed-a",
      postDate = Instant.fromEpochMilliseconds(500),
      createdAt = Instant.fromEpochMilliseconds(10),
      imageUrl = "https://img/sf.jpg",
    )
    insertPost(
      id = "shared-featured",
      sourceId = "hidden-feed",
      postDate = Instant.fromEpochMilliseconds(500),
      createdAt = Instant.fromEpochMilliseconds(10),
      imageUrl = "https://img/sf.jpg",
    )
    insertPost(
      id = "anchor",
      sourceId = "feed-a",
      postDate = Instant.fromEpochMilliseconds(300),
      createdAt = Instant.fromEpochMilliseconds(10),
    )

    val featuredPosts =
      listOf(PostKey("shared-featured", "feed-a"), PostKey("shared-featured", "hidden-feed"))

    val markedAbove =
      postRepository.markPostsAboveAsRead(
        postId = "anchor",
        postSourceId = "feed-a",
        postDate = Instant.fromEpochMilliseconds(300),
        postCreatedAt = Instant.fromEpochMilliseconds(10),
        activeSourceIds = listOf("feed-a"),
        postsSortOrder = PostsSortOrder.Latest,
        featuredPosts = featuredPosts,
      )

    assertEquals(
      setOf(PostKey("shared-featured", "feed-a"), PostKey("shared-list", "feed-a")),
      markedAbove,
    )
    assertEquals(true, isPostRead("shared-list", "feed-a"))
    assertEquals(true, isPostRead("shared-list", "feed-b"))
    assertEquals(true, isPostRead("shared-featured", "feed-a"))
    assertEquals(false, isPostRead("shared-featured", "hidden-feed"))

    postRepository.updatePostReadStatusByKeys(posts = markedAbove, read = false)

    assertEquals(false, isPostRead("shared-list", "feed-a"))
    assertEquals(true, isPostRead("shared-list", "feed-b"))
    assertEquals(false, isPostRead("shared-featured", "feed-a"))
    assertEquals(false, isPostRead("shared-featured", "hidden-feed"))
  }

  @Test
  fun markPostsAboveAndBelowAsReadHandlesPostDateAtOrBelowPostsAfterBoundary() = runTest {
    val feedId = "feed-boundary"
    upsertTestFeed(id = feedId, name = "Feed Boundary")

    insertPost(
      id = "in-window",
      sourceId = feedId,
      postDate = Instant.fromEpochMilliseconds(500),
      createdAt = Instant.fromEpochMilliseconds(100),
    )
    insertPost(
      id = "at-boundary",
      sourceId = feedId,
      postDate = Instant.fromEpochMilliseconds(200),
      createdAt = Instant.fromEpochMilliseconds(100),
    )
    insertPost(
      id = "below-boundary",
      sourceId = feedId,
      postDate = Instant.fromEpochMilliseconds(100),
      createdAt = Instant.fromEpochMilliseconds(100),
    )

    val markedAboveLatest =
      postRepository.markPostsAboveAsRead(
        postId = "at-boundary",
        postSourceId = feedId,
        postDate = Instant.fromEpochMilliseconds(200),
        postCreatedAt = Instant.fromEpochMilliseconds(100),
        activeSourceIds = listOf(feedId),
        postsSortOrder = PostsSortOrder.Latest,
        postsAfter = Instant.fromEpochMilliseconds(200),
        postsUpperBound = Instant.fromEpochMilliseconds(500),
      )
    assertEquals(setOf(PostKey("in-window", feedId)), markedAboveLatest)
    assertEquals(false, isPostRead("below-boundary", feedId))

    postRepository.updatePostReadStatusByKeys(posts = markedAboveLatest, read = false)

    val markedBelowLatest =
      postRepository.markPostsBelowAsRead(
        postId = "at-boundary",
        postSourceId = feedId,
        postDate = Instant.fromEpochMilliseconds(200),
        postCreatedAt = Instant.fromEpochMilliseconds(100),
        activeSourceIds = listOf(feedId),
        postsSortOrder = PostsSortOrder.Latest,
        postsAfter = Instant.fromEpochMilliseconds(200),
        postsUpperBound = Instant.fromEpochMilliseconds(500),
      )
    assertEquals(emptySet(), markedBelowLatest)
    assertEquals(false, isPostRead("below-boundary", feedId))

    val markedBelowOldest =
      postRepository.markPostsBelowAsRead(
        postId = "below-boundary",
        postSourceId = feedId,
        postDate = Instant.fromEpochMilliseconds(100),
        postCreatedAt = Instant.fromEpochMilliseconds(100),
        activeSourceIds = listOf(feedId),
        postsSortOrder = PostsSortOrder.Oldest,
        postsAfter = Instant.fromEpochMilliseconds(200),
        postsUpperBound = Instant.fromEpochMilliseconds(500),
      )
    assertEquals(setOf(PostKey("in-window", feedId)), markedBelowOldest)
  }

  @Test
  fun markPostsBelowAsReadHandlesBatchesLargerThanSqliteLimit() = runTest {
    val feedId = "feed-large"
    upsertTestFeed(id = feedId, name = "Feed Large")

    val total = 1050
    for (i in 0 until total) {
      insertPost(
        id = "p-$i",
        sourceId = feedId,
        postDate = Instant.fromEpochMilliseconds(10_000L - i),
        createdAt = Instant.fromEpochMilliseconds(100),
      )
    }

    val marked =
      postRepository.markPostsBelowAsRead(
        postId = "p-0",
        postSourceId = feedId,
        postDate = Instant.fromEpochMilliseconds(10_000L),
        postCreatedAt = Instant.fromEpochMilliseconds(100),
        activeSourceIds = listOf(feedId),
        postsSortOrder = PostsSortOrder.Latest,
      )

    assertEquals(total - 1, marked.size)
    assertEquals(false, isPostRead("p-0", feedId))
    assertEquals(true, isPostRead("p-1", feedId))
    assertEquals(true, isPostRead("p-${total - 1}", feedId))

    postRepository.updatePostReadStatusByKeys(posts = marked, read = false)
    assertEquals(false, isPostRead("p-1", feedId))
    assertEquals(false, isPostRead("p-${total - 1}", feedId))
  }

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

  private fun isPostRead(id: String, sourceId: String): Boolean {
    return PostFlag.Read in
      database.postQueries.post(id = id, sourceId = sourceId).executeAsOne().flags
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
