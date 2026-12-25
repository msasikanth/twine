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
import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.FeedFetchErrorType
import dev.sasikanth.rss.reader.core.model.local.FeedGroup as FeedGroupModel
import dev.sasikanth.rss.reader.core.model.local.FeedHealthStatus
import dev.sasikanth.rss.reader.core.model.local.PostFlag
import dev.sasikanth.rss.reader.core.model.local.PostsSortOrder
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.core.model.local.Source as SourceModel
import dev.sasikanth.rss.reader.core.model.local.StatisticsPeriod
import dev.sasikanth.rss.reader.core.model.local.decodePostAuthors
import dev.sasikanth.rss.reader.data.database.BlockedWord
import dev.sasikanth.rss.reader.data.database.Feed
import dev.sasikanth.rss.reader.data.database.FeedGroup
import dev.sasikanth.rss.reader.data.database.Post
import dev.sasikanth.rss.reader.data.database.PostContent
import dev.sasikanth.rss.reader.data.database.PostHighlight
import dev.sasikanth.rss.reader.data.database.PostNote
import dev.sasikanth.rss.reader.data.database.ReaderDatabase
import dev.sasikanth.rss.reader.data.database.ReadingHistory
import dev.sasikanth.rss.reader.data.database.SavedSearch
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.data.database.User
import dev.sasikanth.rss.reader.data.database.adapter.PostFlagsAdapter
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.data.utils.websiteHostOf
import dev.sasikanth.rss.reader.util.DispatchersProvider
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class RssRepositoryTest {

  private lateinit var database: ReaderDatabase
  private lateinit var repository: RssRepository
  private lateinit var blockedWordsRepository: BlockedWordsRepository

  @OptIn(ExperimentalCoroutinesApi::class) private val testDispatcher = UnconfinedTestDispatcher()

  @OptIn(ExperimentalCoroutinesApi::class)
  private val testDispatchersProvider =
    object : DispatchersProvider {
      override val main: CoroutineDispatcher = testDispatcher
      override val io: CoroutineDispatcher = testDispatcher
      override val default: CoroutineDispatcher = testDispatcher
      override val databaseRead: CoroutineDispatcher = testDispatcher
      override val databaseWrite: CoroutineDispatcher = testDispatcher
    }

  private val dateAdapter =
    object : ColumnAdapter<Instant, Long> {
      override fun decode(databaseValue: Long): Instant =
        Instant.fromEpochMilliseconds(databaseValue)

      override fun encode(value: Instant): Long = value.toEpochMilliseconds()
    }

  @BeforeTest
  fun setup() {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    database =
      ReaderDatabase(
        driver = driver,
        postAdapter =
          Post.Adapter(
            postDateAdapter = dateAdapter,
            createdAtAdapter = dateAdapter,
            updatedAtAdapter = dateAdapter,
            syncedAtAdapter = dateAdapter,
            flagsAdapter = PostFlagsAdapter,
            bookmarkUpdatedAtAdapter = dateAdapter,
          ),
        feedAdapter =
          Feed.Adapter(
            createdAtAdapter = dateAdapter,
            pinnedAtAdapter = dateAdapter,
            lastCleanUpAtAdapter = dateAdapter,
            lastUpdatedAtAdapter = dateAdapter,
            lastFetchAttemptAtAdapter = dateAdapter,
            lastSuccessfulFetchAtAdapter = dateAdapter,
            retryAfterAdapter = dateAdapter,
          ),
        feedGroupAdapter =
          FeedGroup.Adapter(
            createdAtAdapter = dateAdapter,
            updatedAtAdapter = dateAdapter,
            pinnedAtAdapter = dateAdapter,
          ),
        postContentAdapter = PostContent.Adapter(createdAtAdapter = dateAdapter),
        blockedWordAdapter = BlockedWord.Adapter(updatedAtAdapter = dateAdapter),
        userAdapter = User.Adapter(serviceTypeAdapter = EnumColumnAdapter()),
        readingHistoryAdapter =
          ReadingHistory.Adapter(readAtAdapter = dateAdapter, postDateAdapter = dateAdapter),
        savedSearchAdapter =
          SavedSearch.Adapter(
            createdAtAdapter = dateAdapter,
            updatedAtAdapter = dateAdapter,
            lastUsedAtAdapter = dateAdapter,
          ),
        postHighlightAdapter =
          PostHighlight.Adapter(
            colorAdapter = EnumColumnAdapter(),
            contentSourceAdapter = EnumColumnAdapter(),
            createdAtAdapter = dateAdapter,
            updatedAtAdapter = dateAdapter,
          ),
        postNoteAdapter =
          PostNote.Adapter(createdAtAdapter = dateAdapter, updatedAtAdapter = dateAdapter),
      )
    repository =
      RssRepository(
        transactionRunner = TransactionRunner(database),
        sqlDriver = driver,
        feedQueries = database.feedQueries,
        postQueries = database.postQueries,
        postContentQueries = database.postContentQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        feedGroupQueries = database.feedGroupQueries,
        feedGroupFeedQueries = database.feedGroupFeedQueries,
        blockedWordsQueries = database.blockedWordsQueries,
        appConfigQueries = database.appConfigQueries,
        readingHistoryQueries = database.readingHistoryQueries,
        savedSearchQueries = database.savedSearchQueries,
        postAnnotationQueries = database.postAnnotationQueries,
        readingTimeCalculator = ReadingTimeCalculator(testDispatchersProvider),
        widgetUpdater = NoopWidgetUpdater,
        dispatchersProvider = testDispatchersProvider,
        bookmarkRepository =
          BookmarkRepository(
            database.bookmarkQueries,
            database.postQueries,
            transactionRunner = TransactionRunner(database),
            widgetUpdater = NoopWidgetUpdater,
            dispatchersProvider = testDispatchersProvider,
          ),
        readingHistoryRepository =
          ReadingHistoryRepository(database.readingHistoryQueries, testDispatchersProvider),
        feedGroupRepository =
          FeedGroupRepository(
            database.feedGroupQueries,
            database.feedGroupFeedQueries,
            TransactionRunner(database),
            NoopWidgetUpdater,
            testDispatchersProvider,
          ),
        sourceRepository = SourceRepository(database.sourceQueries, testDispatchersProvider),
        feedRepository =
          FeedRepository(
            database.feedQueries,
            database.feedSearchFTSQueries,
            TransactionRunner(database),
            testDispatchersProvider,
          ),
        postRepository = PostRepository(database.postQueries, testDispatchersProvider),
        syncRepository =
          SyncRepository(
            feedQueries = database.feedQueries,
            postQueries = database.postQueries,
            blockedWordsQueries = database.blockedWordsQueries,
            postSearchFTSQueries = database.postSearchFTSQueries,
            feedGroupFeedQueries = database.feedGroupFeedQueries,
            transactionRunner = TransactionRunner(database),
            widgetUpdater = NoopWidgetUpdater,
            dispatchersProvider = testDispatchersProvider,
          ),
      )
    blockedWordsRepository =
      BlockedWordsRepository(
        transactionRunner = TransactionRunner(database),
        blockedWordsQueries = database.blockedWordsQueries,
        postQueries = database.postQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        feedGroupFeedQueries = database.feedGroupFeedQueries,
        widgetUpdater = NoopWidgetUpdater,
        dispatchersProvider = testDispatchersProvider,
      )
  }

  @Test
  fun featuredPostsShouldRespectSortOrder() = runTest {
    // given
    val feedId = "feed-1"
    database.feedQueries.upsert(
      id = feedId,
      name = "Feed 1",
      icon = "icon",
      description = "description",
      homepageLink = "homepage",
      createdAt = Instant.fromEpochMilliseconds(0),
      link = "link",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = false,
      lastUpdatedAt = Instant.fromEpochMilliseconds(0),
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )

    val now = Instant.fromEpochMilliseconds(1000000000)
    val post1 = now.minus(1.hours)
    val post2 = now.minus(2.hours)

    insertPost(id = "post-1", sourceId = feedId, postDate = post1, imageUrl = "image-1")
    insertPost(id = "post-2", sourceId = feedId, postDate = post2, imageUrl = "image-2")

    // when (Latest)
    val featuredLatest =
      repository
        .featuredPosts(activeSourceIds = emptyList(), postsSortOrder = PostsSortOrder.Latest)
        .first()

    // then
    assertEquals(2, featuredLatest.size)
    assertEquals("post-1", featuredLatest[0].id)
    assertEquals("post-2", featuredLatest[1].id)

    // when (Oldest)
    val featuredOldest =
      repository
        .featuredPosts(activeSourceIds = emptyList(), postsSortOrder = PostsSortOrder.Oldest)
        .first()

    // then
    assertEquals(2, featuredOldest.size)
    assertEquals("post-2", featuredOldest[0].id)
    assertEquals("post-1", featuredOldest[1].id)
  }

  @Test
  fun postPositionShouldRespectSortOrder() = runTest {
    // given
    val feedId = "feed-1"
    database.feedQueries.upsert(
      id = feedId,
      name = "Feed 1",
      icon = "icon",
      description = "description",
      homepageLink = "homepage",
      createdAt = Instant.fromEpochMilliseconds(0),
      link = "link",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = false,
      lastUpdatedAt = Instant.fromEpochMilliseconds(0),
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )

    val now = Instant.fromEpochMilliseconds(1000000000)
    val post1 = now.minus(1.hours)
    val post2 = now.minus(2.hours)
    val post3 = now.minus(3.hours)

    insertPost(id = "post-1", sourceId = feedId, postDate = post1)
    insertPost(id = "post-2", sourceId = feedId, postDate = post2)
    insertPost(id = "post-3", sourceId = feedId, postDate = post3)

    // when (Latest)
    val positionLatestPost1 =
      repository.postPosition(
        postId = "post-1",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Latest,
      )
    val positionLatestPost2 =
      repository.postPosition(
        postId = "post-2",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Latest,
      )
    val positionLatestPost3 =
      repository.postPosition(
        postId = "post-3",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Latest,
      )

    // then
    assertEquals(0, positionLatestPost1)
    assertEquals(1, positionLatestPost2)
    assertEquals(2, positionLatestPost3)

    // when (Oldest)
    val positionOldestPost1 =
      repository.postPosition(
        postId = "post-1",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Oldest,
      )
    val positionOldestPost2 =
      repository.postPosition(
        postId = "post-2",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Oldest,
      )
    val positionOldestPost3 =
      repository.postPosition(
        postId = "post-3",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Oldest,
      )

    // then
    assertEquals(2, positionOldestPost1)
    assertEquals(1, positionOldestPost2)
    assertEquals(0, positionOldestPost3)
  }

  @Test
  fun nonFeaturedPostPositionShouldRespectSortOrderAndFeaturedPosts() = runTest {
    // given
    val feedId = "feed-1"
    database.feedQueries.upsert(
      id = feedId,
      name = "Feed 1",
      icon = "icon",
      description = "description",
      homepageLink = "homepage",
      createdAt = Instant.fromEpochMilliseconds(0),
      link = "link",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = false,
      lastUpdatedAt = Instant.fromEpochMilliseconds(0),
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )

    val now = Instant.fromEpochMilliseconds(1000000000)
    // Featured posts (have images)
    val post1 = now.minus(1.hours)
    val post2 = now.minus(2.hours)
    // Non-featured posts (no images)
    val post3 = now.minus(3.hours)
    val post4 = now.minus(4.hours)

    insertPost(id = "post-1", sourceId = feedId, postDate = post1, imageUrl = "image-1")
    insertPost(id = "post-2", sourceId = feedId, postDate = post2, imageUrl = "image-2")
    insertPost(id = "post-3", sourceId = feedId, postDate = post3)
    insertPost(id = "post-4", sourceId = feedId, postDate = post4)

    // when (Latest)
    val featuredPostsAfter = now.minus(24.hours)
    val positionLatestPost3 =
      repository.nonFeaturedPostPosition(
        postId = "post-3",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Latest,
        featuredPostsAfter = featuredPostsAfter,
        numberOfFeaturedPosts = 2,
      )
    val positionLatestPost4 =
      repository.nonFeaturedPostPosition(
        postId = "post-4",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Latest,
        featuredPostsAfter = featuredPostsAfter,
        numberOfFeaturedPosts = 2,
      )

    // then
    assertEquals(0, positionLatestPost3)
    assertEquals(1, positionLatestPost4)

    // when (Oldest)
    val positionOldestPost3 =
      repository.nonFeaturedPostPosition(
        postId = "post-3",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Oldest,
        featuredPostsAfter = featuredPostsAfter,
        numberOfFeaturedPosts = 2,
      )
    val positionOldestPost4 =
      repository.nonFeaturedPostPosition(
        postId = "post-4",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Oldest,
        featuredPostsAfter = featuredPostsAfter,
        numberOfFeaturedPosts = 2,
      )

    // then
    assertEquals(1, positionOldestPost3)
    assertEquals(0, positionOldestPost4)
  }

  @Test
  fun updateSeedColorsShouldUpdateMultiplePosts() = runTest {
    // given
    val feedId = "feed-1"
    database.feedQueries.upsert(
      id = feedId,
      name = "Feed 1",
      icon = "icon",
      description = "description",
      homepageLink = "homepage",
      createdAt = Instant.fromEpochMilliseconds(0),
      link = "link",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = false,
      lastUpdatedAt = Instant.fromEpochMilliseconds(0),
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )

    insertPost(id = "post-1", sourceId = feedId, postDate = Instant.fromEpochMilliseconds(0))
    insertPost(id = "post-2", sourceId = feedId, postDate = Instant.fromEpochMilliseconds(0))

    val updates = mapOf("post-1" to 123, "post-2" to 456)

    // when
    repository.updateSeedColors(updates)

    // then
    val post1 = repository.postOrNull("post-1")!!
    val post2 = repository.postOrNull("post-2")!!

    assertEquals(123, post1.seedColor)
    assertEquals(456, post2.seedColor)
  }

  @Test
  fun disableNotificationsForFeedsShouldDisableAllFeeds() = runTest {
    // given
    database.feedQueries.upsert(
      id = "feed-1",
      name = "Feed 1",
      icon = "icon",
      description = "description",
      homepageLink = "homepage",
      createdAt = Instant.fromEpochMilliseconds(0),
      link = "link-1",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = false,
      lastUpdatedAt = Instant.fromEpochMilliseconds(0),
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )
    database.feedQueries.upsert(
      id = "feed-2",
      name = "Feed 2",
      icon = "icon",
      description = "description",
      homepageLink = "homepage",
      createdAt = Instant.fromEpochMilliseconds(0),
      link = "link-2",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = false,
      lastUpdatedAt = Instant.fromEpochMilliseconds(0),
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )

    // when
    repository.disableNotificationsForFeeds()

    // then
    val feed1 = repository.feed(feedId = "feed-1", postsAfter = Instant.DISTANT_PAST).first()
    val feed2 = repository.feed(feedId = "feed-2", postsAfter = Instant.DISTANT_PAST).first()

    assertEquals(false, feed1.enableNotifications)
    assertEquals(false, feed2.enableNotifications)
  }

  @Test
  fun updateAllFeedsAlwaysFetchSourceShouldUpdateAllFeeds() = runTest {
    // given
    database.feedQueries.upsert(
      id = "feed-1",
      name = "Feed 1",
      icon = "icon",
      description = "description",
      homepageLink = "homepage",
      createdAt = Instant.fromEpochMilliseconds(0),
      link = "link-1",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = false,
      lastUpdatedAt = Instant.fromEpochMilliseconds(0),
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )
    database.feedQueries.upsert(
      id = "feed-2",
      name = "Feed 2",
      icon = "icon",
      description = "description",
      homepageLink = "homepage",
      createdAt = Instant.fromEpochMilliseconds(0),
      link = "link-2",
      alwaysFetchSourceArticle = true,
      showFeedFavIcon = false,
      lastUpdatedAt = Instant.fromEpochMilliseconds(0),
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )

    // when - enable for all
    repository.updateAllFeedsAlwaysFetchSource(true)

    // then
    var feed1 = repository.feed(feedId = "feed-1", postsAfter = Instant.DISTANT_PAST).first()
    var feed2 = repository.feed(feedId = "feed-2", postsAfter = Instant.DISTANT_PAST).first()
    assertEquals(true, feed1.alwaysFetchSourceArticle)
    assertEquals(true, feed2.alwaysFetchSourceArticle)

    // when - override single feed, then disable for all
    repository.updateFeedAlwaysFetchSource("feed-1", false)
    feed1 = repository.feed(feedId = "feed-1", postsAfter = Instant.DISTANT_PAST).first()
    assertEquals(false, feed1.alwaysFetchSourceArticle)

    repository.updateAllFeedsAlwaysFetchSource(false)

    // then
    feed1 = repository.feed(feedId = "feed-1", postsAfter = Instant.DISTANT_PAST).first()
    feed2 = repository.feed(feedId = "feed-2", postsAfter = Instant.DISTANT_PAST).first()
    assertEquals(false, feed1.alwaysFetchSourceArticle)
    assertEquals(false, feed2.alwaysFetchSourceArticle)
  }

  @Test
  fun postPositionShouldMatchIndexInAllPostsForAllSortOrders() = runTest {
    // given
    val feedId = "feed-1"
    database.feedQueries.upsert(
      id = feedId,
      name = "Feed 1",
      icon = "icon",
      description = "description",
      homepageLink = "homepage",
      createdAt = Instant.fromEpochMilliseconds(0),
      link = "link",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = false,
      lastUpdatedAt = Instant.fromEpochMilliseconds(0),
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )

    val now = Instant.fromEpochMilliseconds(1000000000)
    (1..10).forEach { i ->
      val postDate = now.minus(i.hours)
      val id = "post-$i"
      insertPost(id = id, sourceId = feedId, postDate = postDate)
      id to postDate
    }

    val sortOrders = PostsSortOrder.entries

    sortOrders.forEach { sortOrder ->
      // when
      val position0 =
        repository.postPosition(
          postId = "post-1",
          activeSourceIds = emptyList(),
          postsSortOrder = sortOrder,
        )
      val position5 =
        repository.postPosition(
          postId = "post-6",
          activeSourceIds = emptyList(),
          postsSortOrder = sortOrder,
        )
      val position9 =
        repository.postPosition(
          postId = "post-10",
          activeSourceIds = emptyList(),
          postsSortOrder = sortOrder,
        )

      // then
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
    // given
    val feedId = "feed-1"
    database.feedQueries.upsert(
      id = feedId,
      name = "Feed 1",
      icon = "icon",
      description = "description",
      homepageLink = "homepage",
      createdAt = Instant.fromEpochMilliseconds(0),
      link = "link",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = false,
      lastUpdatedAt = Instant.fromEpochMilliseconds(0),
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )

    val now = Instant.fromEpochMilliseconds(1000000000)
    insertPost(id = "post-1", sourceId = feedId, postDate = now.minus(1.hours))
    listOf("post-2", "post-3", "post-4").forEach { id ->
      insertPost(id = id, sourceId = feedId, postDate = now)
    }
    val postIds = listOf("post-1", "post-2", "post-3", "post-4")

    PostsSortOrder.entries.forEach { sortOrder ->
      // when
      val positions =
        postIds.associateWith { postId ->
          repository.postPosition(
            postId = postId,
            activeSourceIds = emptyList(),
            postsSortOrder = sortOrder,
          )
        }
      val nonFeaturedPositions =
        postIds.associateWith { postId ->
          repository.nonFeaturedPostPosition(
            postId = postId,
            activeSourceIds = emptyList(),
            postsSortOrder = sortOrder,
          )
        }

      // then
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
  fun blockedWordsRetroactiveBlock() = runTest {
    // given
    val feedId = "feed-1"
    database.feedQueries.upsert(
      id = feedId,
      name = "Feed 1",
      icon = "icon",
      description = "description",
      homepageLink = "homepage",
      createdAt = Instant.fromEpochMilliseconds(0),
      link = "link",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = false,
      lastUpdatedAt = Instant.fromEpochMilliseconds(0),
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )

    insertPost(id = "post-1", sourceId = feedId, postDate = Instant.fromEpochMilliseconds(0))
    database.postQueries.upsert(
      id = "post-2",
      sourceId = feedId,
      title = "Spam post title",
      description = "Normal description",
      imageUrl = null,
      postDate = Instant.fromEpochMilliseconds(0),
      createdAt = Instant.fromEpochMilliseconds(0),
      updatedAt = Instant.fromEpochMilliseconds(0),
      syncedAt = Instant.fromEpochMilliseconds(0),
      link = "link-2",
      commentsLink = null,
      audioUrl = null,
      remoteId = null,
      isDateParsedCorrectly = 1L,
      contentType = 0L,
    )

    // when
    blockedWordsRepository.addWord("spam")

    // then
    val post1 = repository.postOrNull("post-1")!!
    val post2 = repository.postOrNull("post-2")!!

    assertEquals(emptySet(), post1.flags)
    assertEquals(setOf(dev.sasikanth.rss.reader.core.model.local.PostFlag.Hidden), post2.flags)
  }

  @Test
  fun blockedWordsRetroactiveUnblock() = runTest {
    // given
    val feedId = "feed-1"
    database.feedQueries.upsert(
      id = feedId,
      name = "Feed 1",
      icon = "icon",
      description = "description",
      homepageLink = "homepage",
      createdAt = Instant.fromEpochMilliseconds(0),
      link = "link",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = false,
      lastUpdatedAt = Instant.fromEpochMilliseconds(0),
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )

    database.postQueries.upsert(
      id = "post-1",
      sourceId = feedId,
      title = "Spam and promo post",
      description = "Normal description",
      imageUrl = null,
      postDate = Instant.fromEpochMilliseconds(0),
      createdAt = Instant.fromEpochMilliseconds(0),
      updatedAt = Instant.fromEpochMilliseconds(0),
      syncedAt = Instant.fromEpochMilliseconds(0),
      link = "link-1",
      commentsLink = null,
      audioUrl = null,
      remoteId = null,
      isDateParsedCorrectly = 1L,
      contentType = 0L,
    )

    blockedWordsRepository.addWord("spam")
    blockedWordsRepository.addWord("promo")

    val postBefore = repository.postOrNull("post-1")!!
    assertEquals(setOf(dev.sasikanth.rss.reader.core.model.local.PostFlag.Hidden), postBefore.flags)

    val wordSpamId = blockedWordsRepository.words().first().first { it.content == "spam" }.id

    // when - removing one matching word but another remains
    blockedWordsRepository.removeWord(wordSpamId)

    // then - should still be blocked because "promo" matches
    val postAfterOneRemoval = repository.postOrNull("post-1")!!
    assertEquals(
      setOf(dev.sasikanth.rss.reader.core.model.local.PostFlag.Hidden),
      postAfterOneRemoval.flags,
    )

    val wordPromoId = blockedWordsRepository.words().first().first { it.content == "promo" }.id

    // when - removing the last matching word
    blockedWordsRepository.removeWord(wordPromoId)

    // then - should be unblocked
    val postAfterBothRemovals = repository.postOrNull("post-1")!!
    assertEquals(emptySet(), postAfterBothRemovals.flags)
  }

  @Test
  fun blockedWordsFeedSyncCheck() = runTest {
    // given
    val feedId = "feed-1"
    database.feedQueries.upsert(
      id = feedId,
      name = "Feed 1",
      icon = "icon",
      description = "description",
      homepageLink = "homepage",
      createdAt = Instant.fromEpochMilliseconds(0),
      link = "link",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = false,
      lastUpdatedAt = Instant.fromEpochMilliseconds(0),
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )

    blockedWordsRepository.addWord("spam")

    val syncedPosts =
      listOf(
        dev.sasikanth.rss.reader.core.model.local.Post(
          id = "post-1",
          sourceId = feedId,
          title = "Normal post title",
          description = "Normal description",
          imageUrl = null,
          audioUrl = null,
          postDate = Instant.fromEpochMilliseconds(0),
          createdAt = Instant.fromEpochMilliseconds(0),
          updatedAt = Instant.fromEpochMilliseconds(0),
          syncedAt = Instant.fromEpochMilliseconds(0),
          link = "link-1",
          commentsLink = null,
          flags = emptySet(),
          remoteId = null,
          seedColor = null,
          audioProgress = 0,
          audioDuration = 0,
        ),
        dev.sasikanth.rss.reader.core.model.local.Post(
          id = "post-2",
          sourceId = feedId,
          title = "Spam post title",
          description = "Normal description",
          imageUrl = null,
          audioUrl = null,
          postDate = Instant.fromEpochMilliseconds(0),
          createdAt = Instant.fromEpochMilliseconds(0),
          updatedAt = Instant.fromEpochMilliseconds(0),
          syncedAt = Instant.fromEpochMilliseconds(0),
          link = "link-2",
          commentsLink = null,
          flags = emptySet(),
          remoteId = null,
          seedColor = null,
          audioProgress = 0,
          audioDuration = 0,
        ),
      )

    // when
    repository.upsertPosts(syncedPosts)

    // then
    val post1 = repository.postOrNull("post-1")!!
    val post2 = repository.postOrNull("post-2")!!

    assertEquals(emptySet(), post1.flags)
    assertEquals(setOf(dev.sasikanth.rss.reader.core.model.local.PostFlag.Hidden), post2.flags)
  }

  @Test
  fun blockedFeedFollowedByUnblockedDuplicateAndRefreshKeepsBothBlocked() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .blockedFeedFollowedByUnblockedDuplicateAndRefreshKeepsBothBlocked()
    } finally {
      driver.close()
    }
  }

  @Test
  fun unblockedFeedFollowedByBlockedDuplicateBlocksBothAndRemovingWordUnblocksBoth() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .unblockedFeedFollowedByBlockedDuplicateBlocksBothAndRemovingWordUnblocksBoth()
    } finally {
      driver.close()
    }
  }

  @Test
  fun singleFeedAndCrossFeedEditedPostsUnblockWhenNoCopyMatchesBlockedWord() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .singleFeedAndCrossFeedEditedPostsUnblockWhenNoCopyMatchesBlockedWord()
    } finally {
      driver.close()
    }
  }

  @Test
  fun directUpsertAndSyncRepositoryUpsertPreserveCrossFeedHiddenFlag() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .directUpsertAndSyncRepositoryUpsertPreserveCrossFeedHiddenFlag()
    } finally {
      driver.close()
    }
  }

  @Test
  fun scopedRuleHidesOnlyTargetedFeedCopyOfSharedUrl() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver).scopedRuleHidesOnlyTargetedFeedCopyOfSharedUrl()
    } finally {
      driver.close()
    }
  }

  @Test
  fun dynamicGroupScopingUpdatesHiddenFlagOnMembershipChange() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .dynamicGroupScopingUpdatesHiddenFlagOnMembershipChange()
    } finally {
      driver.close()
    }
  }

  @Test
  fun bodyAndAuthorTargetsMatchPlainTextAndNormalizedAuthors() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .bodyAndAuthorTargetsMatchPlainTextAndNormalizedAuthors()
    } finally {
      driver.close()
    }
  }

  @Test
  fun deletingScopedSourcePrunesOrSoftDeletesWithoutPromotingToGlobal() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .deletingScopedSourcePrunesOrSoftDeletesWithoutPromotingToGlobal()
    } finally {
      driver.close()
    }
  }

  @Test
  fun syncEntitySerializesAndDeserializesLegacyAndScopedRules() {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .syncEntitySerializesAndDeserializesLegacyAndScopedRules()
    } finally {
      driver.close()
    }
  }

  @Test
  fun editingDefaultGlobalRuleIntoScopedRuleDoesNotCollideWithQuickAdd() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .editingDefaultGlobalRuleIntoScopedRuleDoesNotCollideWithQuickAdd()
    } finally {
      driver.close()
    }
  }

  @Test
  fun editingRuleToMatchExistingRuleDeduplicates() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver).editingRuleToMatchExistingRuleDeduplicates()
    } finally {
      driver.close()
    }
  }

  @Test
  fun syncingScopedRuleReferencingLocallyDeletedFeedPrunesOrSoftDeletes() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .syncingScopedRuleReferencingLocallyDeletedFeedPrunesOrSoftDeletes()
    } finally {
      driver.close()
    }
  }

  @Test
  fun syncingScopedRuleReferencingHardDeletedOrMissingSourcePrunesOrSoftDeletes() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .syncingScopedRuleReferencingHardDeletedOrMissingSourcePrunesOrSoftDeletes()
    } finally {
      driver.close()
    }
  }

  @Test
  fun editingAndDeletingClockSkewedRuleProducesMonotonicUpdatedAt() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .editingAndDeletingClockSkewedRuleProducesMonotonicUpdatedAt()
    } finally {
      driver.close()
    }
  }

  @Test
  fun activeSourceNamesAndSearchSourcesExcludeDeletedAndMatchCaseInsensitively() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .activeSourceNamesAndSearchSourcesExcludeDeletedAndMatchCaseInsensitively()
    } finally {
      driver.close()
    }
  }

  @Test
  fun renamingDefaultGlobalRuleAndReAddingOriginalWordPreservesBoth() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .renamingDefaultGlobalRuleAndReAddingOriginalWordPreservesBoth()
    } finally {
      driver.close()
    }
  }

  @Test
  fun reconcilePostIdsIgnoresBookmarkedCopyInSoftDeletedFeed() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .reconcilePostIdsIgnoresBookmarkedCopyInSoftDeletedFeed()
    } finally {
      driver.close()
    }
  }

  @Test
  fun reconcileAllPostsHandlesMoreThanSingleBatch() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver).reconcileAllPostsHandlesMoreThanSingleBatch()
    } finally {
      driver.close()
    }
  }

  @Test
  fun savingScopedRuleForDeletedSourceDoesNotPromoteToGlobal() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .savingScopedRuleForDeletedSourceDoesNotPromoteToGlobal()
    } finally {
      driver.close()
    }
  }

  @Test
  fun activeFiltersSummaryForFeedCountsGlobalAndScopedSeparately() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .activeFiltersSummaryForFeedCountsGlobalAndScopedSeparately()
    } finally {
      driver.close()
    }
  }

  @Test
  fun unchangedBlockedWordsSyncSkipsReconciliationAndWidgetUpdate() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .unchangedBlockedWordsSyncSkipsReconciliationAndWidgetUpdate()
    } finally {
      driver.close()
    }
  }

  @Test
  fun unchangedFeedRefreshSkipsUnchangedPostsAndReconcilesModifiedAndNewPosts() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .unchangedFeedRefreshSkipsUnchangedPostsAndReconcilesModifiedAndNewPosts()
    } finally {
      driver.close()
    }
  }

  @Test
  fun syncPostUpsertSkipsStaleTimestampRowsAndReconcilesNewerUpdates() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .syncPostUpsertSkipsStaleTimestampRowsAndReconcilesNewerUpdates()
    } finally {
      driver.close()
    }
  }

  @Test
  fun sourcesShouldOnlyReturnFeedsWithUnreadPostsWhenUnreadOnlyIsEnabled() = runTest {
    // given
    insertFeed(id = "feed-unread", name = "Feed with unread")
    insertFeed(id = "feed-read", name = "Feed without unread")
    insertFeed(id = "feed-empty", name = "Feed without posts")

    insertPost(id = "post-unread", sourceId = "feed-unread", postDate = postDate)
    insertPost(id = "post-read", sourceId = "feed-read", postDate = postDate)
    markPostAsRead("post-read")

    // when
    val allSources = loadSources(unreadOnly = false)
    val unreadSources = loadSources(unreadOnly = true)

    // then
    assertEquals(setOf("feed-unread", "feed-read", "feed-empty"), allSources.map { it.id }.toSet())
    assertEquals(listOf("feed-unread"), unreadSources.map { it.id })
  }

  @Test
  fun sourcesShouldKeepGroupsWithUnreadPostsWhenUnreadOnlyIsEnabled() = runTest {
    // given
    insertFeed(id = "feed-unread", name = "Feed with unread")
    insertFeed(id = "feed-read", name = "Feed without unread")

    insertGroup(id = "group-unread", name = "Group with unread", feedIds = listOf("feed-unread"))
    insertGroup(id = "group-read", name = "Group without unread", feedIds = listOf("feed-read"))

    insertPost(id = "post-unread", sourceId = "feed-unread", postDate = postDate)
    insertPost(id = "post-read", sourceId = "feed-read", postDate = postDate)
    markPostAsRead("post-read")

    // when
    val unreadSources = loadSources(unreadOnly = true)

    // then
    assertEquals(listOf("group-unread", "feed-unread"), unreadSources.map { it.id })

    // and the group still carries all of its feeds, filtered or not
    val group = unreadSources.filterIsInstance<FeedGroupModel>().single()
    assertEquals(listOf("feed-unread"), group.feedIds)
  }

  @Test
  fun numberOfFeedsWithUnreadPostsShouldOnlyCountFeedsWithUnreadPosts() = runTest {
    // given
    insertFeed(id = "feed-unread", name = "Feed with unread")
    insertFeed(id = "feed-read", name = "Feed without unread")
    insertFeed(id = "feed-empty", name = "Feed without posts")

    insertPost(id = "post-unread", sourceId = "feed-unread", postDate = postDate)
    insertPost(id = "post-read", sourceId = "feed-read", postDate = postDate)
    markPostAsRead("post-read")

    // when
    val numberOfFeeds = repository.numberOfFeeds().first()
    val numberOfFeedsWithUnreadPosts =
      repository
        .numberOfFeedsWithUnreadPosts(postsAfter = postsAfter, postsUpperBound = postsUpperBound)
        .first()

    // then
    assertEquals(3, numberOfFeeds)
    assertEquals(1, numberOfFeedsWithUnreadPosts)
  }

  @Test
  fun sourcesShouldHideFeedsInActiveGroupsWhenHideGroupedFeedsIsEnabled() = runTest {
    // given
    insertFeed(id = "feed-grouped", name = "Grouped Feed")
    insertFeed(id = "feed-ungrouped", name = "Ungrouped Feed")
    insertFeed(id = "feed-in-deleted-group", name = "Feed in deleted group")

    insertGroup(id = "group-active", name = "Active Group", feedIds = listOf("feed-grouped"))
    insertGroup(
      id = "group-deleted",
      name = "Deleted Group",
      feedIds = listOf("feed-in-deleted-group"),
    )
    database.feedGroupQueries.markAsDeleted(
      id = "group-deleted",
      updatedAt = Instant.fromEpochMilliseconds(0),
    )

    // when
    val allSources = loadSources(unreadOnly = false, hideGroupedFeeds = false)
    val ungroupedSources = loadSources(unreadOnly = false, hideGroupedFeeds = true)

    // then
    assertEquals(
      setOf("group-active", "feed-grouped", "feed-ungrouped", "feed-in-deleted-group"),
      allSources.map { it.id }.toSet(),
    )
    assertEquals(
      setOf("group-active", "feed-ungrouped", "feed-in-deleted-group"),
      ungroupedSources.map { it.id }.toSet(),
    )
  }

  @Test
  fun feedGroupsShouldReturnActiveGroupsWithUnreadCountsAndRespectOrderAndUnreadOnly() = runTest {
    insertFeed(id = "feed-unread", name = "Unread Feed")
    insertFeed(id = "feed-read", name = "Read Feed")

    insertGroup(id = "group-b", name = "Beta", feedIds = listOf("feed-unread"))
    insertGroup(id = "group-a", name = "Alpha", feedIds = listOf("feed-read"))
    insertGroup(id = "group-deleted", name = "Deleted", feedIds = listOf("feed-unread"))
    database.feedGroupQueries.markAsDeleted(
      id = "group-deleted",
      updatedAt = Instant.fromEpochMilliseconds(0),
    )

    insertPost(id = "post-unread", sourceId = "feed-unread", postDate = postDate)
    insertPost(id = "post-read", sourceId = "feed-read", postDate = postDate)
    markPostAsRead("post-read")

    val allGroups =
      repository
        .feedGroups(
          postsAfter = postsAfter,
          postsUpperBound = postsUpperBound,
          orderBy = FeedsOrderBy.Alphabetical,
          unreadOnly = false,
        )
        .first()
    val unreadGroups =
      repository
        .feedGroups(
          postsAfter = postsAfter,
          postsUpperBound = postsUpperBound,
          orderBy = FeedsOrderBy.Alphabetical,
          unreadOnly = true,
        )
        .first()

    assertEquals(listOf("group-a", "group-b"), allGroups.map { it.id })
    assertEquals(0L, allGroups[0].numberOfUnreadPosts)
    assertEquals(1L, allGroups[1].numberOfUnreadPosts)
    assertEquals(listOf("group-b"), unreadGroups.map { it.id })
  }

  @Test
  fun feedsShouldReturnOnlyFeedsAndRespectHideGroupedFeedsAndUnreadOnly() = runTest {
    insertFeed(id = "feed-grouped-unread", name = "Grouped Unread")
    insertFeed(id = "feed-ungrouped-unread", name = "Ungrouped Unread")
    insertFeed(id = "feed-ungrouped-read", name = "Ungrouped Read")

    insertGroup(id = "group-1", name = "Group 1", feedIds = listOf("feed-grouped-unread"))

    insertPost(id = "post-1", sourceId = "feed-grouped-unread", postDate = postDate)
    insertPost(id = "post-2", sourceId = "feed-ungrouped-unread", postDate = postDate)
    insertPost(id = "post-3", sourceId = "feed-ungrouped-read", postDate = postDate)
    markPostAsRead("post-3")

    val allFeeds = loadFeeds(unreadOnly = false, hideGroupedFeeds = false)
    val ungroupedFeeds = loadFeeds(unreadOnly = false, hideGroupedFeeds = true)
    val ungroupedUnreadFeeds = loadFeeds(unreadOnly = true, hideGroupedFeeds = true)

    assertEquals(
      setOf("feed-grouped-unread", "feed-ungrouped-unread", "feed-ungrouped-read"),
      allFeeds.map { it.id }.toSet(),
    )
    assertEquals(
      setOf("feed-ungrouped-unread", "feed-ungrouped-read"),
      ungroupedFeeds.map { it.id }.toSet(),
    )
    assertEquals(listOf("feed-ungrouped-unread"), ungroupedUnreadFeeds.map { it.id })
  }

  @Test
  fun feedsInGroupsShouldReturnGroupedFeedsWithUnreadCountsRespectingSortAndUnreadOnly() = runTest {
    insertFeed(id = "feed-z", name = "Zeta")
    insertFeed(id = "feed-a", name = "Alpha")
    insertFeed(id = "feed-shared", name = "Shared")

    insertGroup(
      id = "group-1",
      name = "Group 1",
      feedIds = listOf("feed-z", "feed-a", "feed-shared"),
    )
    insertGroup(id = "group-2", name = "Group 2", feedIds = listOf("feed-shared"))

    insertPost(id = "post-a", sourceId = "feed-a", postDate = postDate)
    insertPost(id = "post-shared", sourceId = "feed-shared", postDate = postDate)
    insertPost(id = "post-z", sourceId = "feed-z", postDate = postDate)
    markPostAsRead("post-z")

    assertEquals(emptyMap(), repository.feedsInGroups(groupIds = emptySet()).first())

    val allExpanded =
      repository
        .feedsInGroups(
          groupIds = setOf("group-1", "group-2"),
          postsAfter = postsAfter,
          postsUpperBound = postsUpperBound,
          orderBy = FeedsOrderBy.Alphabetical,
          unreadOnly = false,
        )
        .first()
    val unreadExpanded =
      repository
        .feedsInGroups(
          groupIds = setOf("group-1", "group-2"),
          postsAfter = postsAfter,
          postsUpperBound = postsUpperBound,
          orderBy = FeedsOrderBy.Alphabetical,
          unreadOnly = true,
        )
        .first()

    assertEquals(listOf("feed-a", "feed-shared", "feed-z"), allExpanded["group-1"]?.map { it.id })
    assertEquals(listOf("feed-shared"), allExpanded["group-2"]?.map { it.id })
    assertEquals(1L, allExpanded["group-1"]?.first { it.id == "feed-a" }?.numberOfUnreadPosts)
    assertEquals(0L, allExpanded["group-1"]?.first { it.id == "feed-z" }?.numberOfUnreadPosts)

    assertEquals(listOf("feed-a", "feed-shared"), unreadExpanded["group-1"]?.map { it.id })
    assertEquals(listOf("feed-shared"), unreadExpanded["group-2"]?.map { it.id })
  }

  @Test
  fun coverArtUrlShouldPersistAndProjectOntoFeedAndResolvedPostWithoutPollutingFeaturedPosts() =
    runTest {
      val podcastFeedLink = "https://podcast.example.com/feed.xml"
      val podcastFeedId =
        repository.upsertFeedWithPosts(
          feedPayload =
            dev.sasikanth.rss.reader.core.model.remote.FeedPayload(
              name = "Podcast Show",
              icon = "https://podcast.example.com/show.jpg",
              coverArtUrl = "https://podcast.example.com/show.jpg",
              description = "Show description",
              homepageLink = "https://podcast.example.com",
              link = podcastFeedLink,
              posts =
                kotlinx.coroutines.flow.flowOf(
                  dev.sasikanth.rss.reader.core.model.remote.PostPayload(
                    title = "Episode 1",
                    link = "https://podcast.example.com/ep1",
                    description = "Episode notes",
                    rawContent = null,
                    fullContent = null,
                    imageUrl = null,
                    audioUrl = "https://podcast.example.com/ep1.mp3",
                    date = 1_000L,
                    commentsLink = null,
                    isDateParsedCorrectly = true,
                  )
                ),
            )
        )

      val feed = repository.feed(podcastFeedId)!!
      assertEquals("https://podcast.example.com/show.jpg", feed.coverArtUrl)

      val epId =
        dev.sasikanth.rss.reader.util.nameBasedUuidOf("https://podcast.example.com/ep1").toString()
      val resolved = repository.resolvedPostById(epId)!!
      assertEquals("https://podcast.example.com/show.jpg", resolved.feedCoverArtUrl)
      assertEquals(podcastFeedLink, resolved.feedLink)
      assertEquals(null, resolved.imageUrl)

      val featured =
        repository
          .featuredPosts(activeSourceIds = emptyList(), postsSortOrder = PostsSortOrder.Latest)
          .first()
      assertEquals(emptyList(), featured)

      assertEquals(emptyList(), repository.audioFeedsMissingCoverArt())

      val missingFeedId =
        repository.upsertFeedWithPosts(
          feedPayload =
            dev.sasikanth.rss.reader.core.model.remote.FeedPayload(
              name = "Miniflux Podcast",
              icon = "data:image/png;base64,AAAA",
              coverArtUrl = null,
              description = "",
              homepageLink = "https://missing.example.com",
              link = "https://missing.example.com/rss.xml",
              posts =
                kotlinx.coroutines.flow.flowOf(
                  dev.sasikanth.rss.reader.core.model.remote.PostPayload(
                    title = "Missing Art Ep",
                    link = "https://missing.example.com/ep1",
                    description = "Notes",
                    rawContent = null,
                    fullContent = null,
                    imageUrl = null,
                    audioUrl = "https://missing.example.com/ep1.mp3",
                    date = 2_000L,
                    commentsLink = null,
                    isDateParsedCorrectly = true,
                  )
                ),
            )
        )

      assertEquals(
        listOf(missingFeedId to "https://missing.example.com/rss.xml"),
        repository.audioFeedsMissingCoverArt(),
      )

      repository.applyFeedsSyncMetadata(
        listOf(
          FeedSyncMetadataUpdate(
            feedId = missingFeedId,
            fetchSucceeded = true,
            coverArtUrl = "https://missing.example.com/cover.jpg",
          )
        )
      )

      assertEquals(
        "https://missing.example.com/cover.jpg",
        repository.feed(missingFeedId)?.coverArtUrl,
      )
      assertEquals(emptyList(), repository.audioFeedsMissingCoverArt())
    }

  private fun upsertTestFeed(
    id: String,
    name: String,
    homepageLink: String = "https://$id.example.com",
  ) {
    database.feedQueries.upsert(
      id = id,
      name = name,
      icon = "icon",
      description = "description",
      homepageLink = homepageLink,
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
    database.feedQueries.updateWebsiteHost(
      websiteHost = websiteHostOf(homepageLink),
      id = id,
      homepageLink = homepageLink,
    )
  }

  private fun isPostRead(id: String, sourceId: String): Boolean {
    return PostFlag.Read in
      database.postQueries.post(id = id, sourceId = sourceId).executeAsOne().flags
  }

  @Test
  fun markPostsAboveAndBelowAsReadRespectsAllSortOrdersAndReturnsOnlyNewlyMarkedIds() = runTest {
    val feedId = "feed-sort"
    upsertTestFeed(id = feedId, name = "Feed Sort")

    // Distinct postDate and createdAt orderings so Date vs Added sort orders differ.
    // postDate order (DESC): p4 (400), p3 (300), p2b (200), p2a (200), p1 (100)
    // createdAt order (DESC): p1 (500), p2a (400), p4 (300), p3 (200), p2b (100)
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

      // Pre-mark the first post as already read to verify Undo only restores newly marked keys.
      val preReadId = orderedIds[0]
      val preReadKey = PostKey(preReadId, feedId)
      repository.updatePostReadStatus(
        postIds = posts.map { it.first }.toSet(),
        read = false,
        recordHistory = false,
      )
      repository.updatePostReadStatus(read = true, id = preReadId)

      val markedAbove =
        repository.markPostsAboveAsRead(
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
          repository.postOrNull(id)!!.read,
          "Read mismatch for $id ($sortOrder)",
        )
      }

      // Undo restores only the newly marked keys, leaving preReadId read.
      repository.updatePostReadStatusByKeys(posts = markedAbove, read = false)
      assertEquals(true, repository.postOrNull(preReadId)!!.read, "Pre-read lost for $sortOrder")
      for (id in orderedIds - preReadId) {
        assertEquals(false, repository.postOrNull(id)!!.read, "Undo failed for $id ($sortOrder)")
      }

      // Now test mark below.
      val markedBelow =
        repository.markPostsBelowAsRead(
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
          repository.postOrNull(id)!!.read,
          "Below read mismatch for $id ($sortOrder)",
        )
      }
    }
  }

  @Test
  fun balancedSortInterleavesFeedsWithinEachDay() = runTest {
    insertBalancedFixture()

    val posts =
      repository
        .allPosts(activeSourceIds = emptyList(), postsSortOrder = PostsSortOrder.Balanced)
        .loadIds()
    assertEquals(balancedFixtureOrder, posts)

    balancedFixtureOrder.forEachIndexed { index, id ->
      val position =
        repository.postPosition(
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
      repository.featuredPostsBlocking(
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Balanced,
        limit = 2,
      )
    assertEquals(listOf("news-today-0", "blogA-today"), featured.map { it.id })

    val nonFeatured =
      repository
        .nonFeaturedPosts(
          activeSourceIds = emptyList(),
          postsSortOrder = PostsSortOrder.Balanced,
          numberOfFeaturedPosts = 2,
        )
        .loadIds()
    assertEquals(balancedFixtureOrder - featured.map { it.id }.toSet(), nonFeatured)

    nonFeatured.forEachIndexed { index, id ->
      val position =
        repository.nonFeaturedPostPosition(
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
    repository.updatePostReadStatus(read = true, id = "news-today-0", recordHistory = false)

    val unread =
      repository
        .allPosts(
          activeSourceIds = emptyList(),
          postsSortOrder = PostsSortOrder.Balanced,
          unreadOnly = true,
        )
        .loadIds()
    assertEquals(balancedFixtureOrder - "news-today-0", unread)

    val readPostPosition =
      repository.postPosition(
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
      repository.postPosition(
        postId = "missing",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Balanced,
      )
    assertNull(position)
  }

  @Test
  fun balancedSortGroupsFeedsFromTheSameWebsiteWhenEnabled() = runTest {
    upsertTestFeed(id = "tazMain", name = "taz", homepageLink = "https://www.taz.de/")
    upsertTestFeed(id = "tazOeko", name = "taz Öko", homepageLink = "https://taz.de/Oeko/!p4610/")
    upsertTestFeed(id = "ytOne", name = "Channel one", homepageLink = "https://youtube.com/c/one")
    upsertTestFeed(id = "ytTwo", name = "Channel two", homepageLink = "https://youtube.com/c/two")

    insertPost(id = "taz-0", sourceId = "tazMain", postDate = localTime(day = 11, hour = 20))
    insertPost(id = "oeko-0", sourceId = "tazOeko", postDate = localTime(day = 11, hour = 19))
    insertPost(id = "taz-1", sourceId = "tazMain", postDate = localTime(day = 11, hour = 18))
    insertPost(id = "yt1-0", sourceId = "ytOne", postDate = localTime(day = 11, hour = 17))
    insertPost(id = "yt2-0", sourceId = "ytTwo", postDate = localTime(day = 11, hour = 16))

    val grouped =
      repository
        .allPosts(
          activeSourceIds = emptyList(),
          postsSortOrder = PostsSortOrder.Balanced,
          groupFeedsByWebsite = true,
        )
        .loadIds()
    assertEquals(listOf("taz-0", "yt1-0", "yt2-0", "oeko-0", "taz-1"), grouped)

    val perFeed =
      repository
        .allPosts(activeSourceIds = emptyList(), postsSortOrder = PostsSortOrder.Balanced)
        .loadIds()
    assertEquals(listOf("taz-0", "oeko-0", "yt1-0", "yt2-0", "taz-1"), perFeed)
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

    val anchor = repository.postOrNull("news-1")!!
    val markedAbove =
      repository.markPostsAboveAsRead(
        postId = anchor.id,
        postSourceId = anchor.sourceId,
        postDate = anchor.postDate,
        postCreatedAt = anchor.createdAt,
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Balanced,
      )
    assertEquals(setOf(PostKey("news-0", "news"), PostKey("blog-0", "blog")), markedAbove)

    repository.updatePostReadStatusByKeys(posts = markedAbove, read = false)

    val markedBelow =
      repository.markPostsBelowAsRead(
        postId = anchor.id,
        postSourceId = anchor.sourceId,
        postDate = anchor.postDate,
        postCreatedAt = anchor.createdAt,
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Balanced,
      )
    assertEquals(setOf(PostKey("news-2", "news"), PostKey("blog-1", "blog")), markedBelow)
  }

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

  @Test
  fun markPostsAboveAndBelowAsReadTreatsFeaturedAndListAsUnifiedSequence() = runTest {
    val feedId = "feed-unified"
    upsertTestFeed(id = feedId, name = "Feed Unified")

    // f3 is featured (has image) with an OLDER postDate (150) than non-featured p1 (350) and p2
    // (250).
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
      repository.updatePostReadStatus(postIds = allIds, read = false, recordHistory = false)
    }

    // 1. Mark above on first featured item -> no-op
    resetAllUnread()
    assertEquals(
      emptySet(),
      repository.markPostsAboveAsRead(
        postId = "f1",
        postSourceId = feedId,
        postDate = Instant.fromEpochMilliseconds(500),
        postCreatedAt = Instant.fromEpochMilliseconds(10),
        activeSourceIds = listOf(feedId),
        postsSortOrder = PostsSortOrder.Latest,
        featuredPosts = featuredPosts,
      ),
    )

    // 2. Mark above on middle featured item f2 -> marks only f1
    resetAllUnread()
    assertEquals(
      setOf(PostKey("f1", feedId)),
      repository.markPostsAboveAsRead(
        postId = "f2",
        postSourceId = feedId,
        postDate = Instant.fromEpochMilliseconds(400),
        postCreatedAt = Instant.fromEpochMilliseconds(10),
        activeSourceIds = listOf(feedId),
        postsSortOrder = PostsSortOrder.Latest,
        featuredPosts = featuredPosts,
      ),
    )

    // 3. Mark below on middle featured item f2 -> marks f3 + all non-featured (p1, p2, p3), leaves
    // f1 & f2 unread
    resetAllUnread()
    assertEquals(
      setOf("f3", "p1", "p2", "p3").map { PostKey(it, feedId) }.toSet(),
      repository.markPostsBelowAsRead(
        postId = "f2",
        postSourceId = feedId,
        postDate = Instant.fromEpochMilliseconds(400),
        postCreatedAt = Instant.fromEpochMilliseconds(10),
        activeSourceIds = listOf(feedId),
        postsSortOrder = PostsSortOrder.Latest,
        featuredPosts = featuredPosts,
      ),
    )
    assertEquals(false, repository.postOrNull("f1")!!.read)
    assertEquals(false, repository.postOrNull("f2")!!.read)

    // 4. Mark above on non-featured p2 -> marks all featured (including older f3!) + p1, leaves p2
    // & p3 unread
    resetAllUnread()
    assertEquals(
      setOf("f1", "f2", "f3", "p1").map { PostKey(it, feedId) }.toSet(),
      repository.markPostsAboveAsRead(
        postId = "p2",
        postSourceId = feedId,
        postDate = Instant.fromEpochMilliseconds(250),
        postCreatedAt = Instant.fromEpochMilliseconds(10),
        activeSourceIds = listOf(feedId),
        postsSortOrder = PostsSortOrder.Latest,
        featuredPosts = featuredPosts,
      ),
    )
    assertEquals(false, repository.postOrNull("p2")!!.read)
    assertEquals(false, repository.postOrNull("p3")!!.read)

    // 5. Mark below on non-featured p1 -> marks p2 & p3 ONLY, does NOT touch older featured f3
    resetAllUnread()
    assertEquals(
      setOf(PostKey("p2", feedId), PostKey("p3", feedId)),
      repository.markPostsBelowAsRead(
        postId = "p1",
        postSourceId = feedId,
        postDate = Instant.fromEpochMilliseconds(350),
        postCreatedAt = Instant.fromEpochMilliseconds(10),
        activeSourceIds = listOf(feedId),
        postsSortOrder = PostsSortOrder.Latest,
        featuredPosts = featuredPosts,
      ),
    )
    assertEquals(false, repository.postOrNull("f3")!!.read)
    assertEquals(false, repository.postOrNull("p1")!!.read)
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

    // Scoped to visible-feed: ignores other-feed, blocked, and posts createdAt >= postsUpperBound
    val markedAboveFeed =
      repository.markPostsAboveAsRead(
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
    assertEquals(false, repository.postOrNull("other-above")!!.read)
    assertEquals(false, repository.postOrNull("v-blocked")!!.read)
    assertEquals(false, repository.postOrNull("v-future-created")!!.read)

    // All feeds (activeSourceIds = emptyList()): includes other-feed, excludes hidden-feed
    val markedAboveAll =
      repository.markPostsAboveAsRead(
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
    assertEquals(false, repository.postOrNull("hidden-above")!!.read)

    // Below respects postsAfter lower bound
    val markedBelowFeed =
      repository.markPostsBelowAsRead(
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
    assertEquals(false, repository.postOrNull("v-too-old")!!.read)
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
      repository.markPostsBelowAsRead(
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

    repository.updatePostReadStatusByKeys(posts = markedBelowFromFirst, read = false)
    assertEquals(false, isPostRead("dup", "feed-b"))
    assertEquals(false, isPostRead("list-post", "feed-a"))

    val markedAboveFromSecond =
      repository.markPostsAboveAsRead(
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
      repository.markPostsAboveAsRead(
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

    repository.updatePostReadStatusByKeys(posts = markedAbove, read = false)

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
      repository.markPostsAboveAsRead(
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

    repository.updatePostReadStatusByKeys(posts = markedAboveLatest, read = false)

    val markedBelowLatest =
      repository.markPostsBelowAsRead(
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
      repository.markPostsBelowAsRead(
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
      repository.markPostsBelowAsRead(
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

    repository.updatePostReadStatusByKeys(posts = marked, read = false)
    assertEquals(false, isPostRead("p-1", feedId))
    assertEquals(false, isPostRead("p-${total - 1}", feedId))
  }

  @Test
  fun upsertFeedWithPostsStoresAndBackfillsPostAuthorsInPostContent() = runTest {
    val feedLink = "https://authors.example.com/feed.xml"
    val postLink = "https://authors.example.com/post-1"
    val postId = dev.sasikanth.rss.reader.util.nameBasedUuidOf(postLink).toString()

    repository.upsertFeedWithPosts(
      feedPayload =
        dev.sasikanth.rss.reader.core.model.remote.FeedPayload(
          name = "Authors Feed",
          icon = "https://authors.example.com/icon.png",
          description = "Desc",
          homepageLink = "https://authors.example.com",
          link = feedLink,
          posts =
            kotlinx.coroutines.flow.flowOf(
              dev.sasikanth.rss.reader.core.model.remote.PostPayload(
                title = "Post 1",
                link = postLink,
                description = "Description",
                rawContent = "<p>Body</p>",
                fullContent = null,
                imageUrl = null,
                date = 1_000L,
                commentsLink = null,
                isDateParsedCorrectly = true,
                authors = emptyList(),
              )
            ),
        )
    )

    val initialRow = database.postContentQueries.getByPostId(postId).executeAsOne()
    assertEquals(emptyList(), decodePostAuthors(initialRow.authors))

    repository.upsertFeedWithPosts(
      feedPayload =
        dev.sasikanth.rss.reader.core.model.remote.FeedPayload(
          name = "Authors Feed",
          icon = "https://authors.example.com/icon.png",
          description = "Desc",
          homepageLink = "https://authors.example.com",
          link = feedLink,
          posts =
            kotlinx.coroutines.flow.flowOf(
              dev.sasikanth.rss.reader.core.model.remote.PostPayload(
                title = "Post 1",
                link = postLink,
                description = "Description",
                rawContent = "<p>Body</p>",
                fullContent = null,
                imageUrl = null,
                date = 1_000L,
                commentsLink = null,
                isDateParsedCorrectly = true,
                authors = listOf("Alice Smith", "Bob Jones"),
              )
            ),
        )
    )

    val updatedRow = database.postContentQueries.getByPostId(postId).executeAsOne()
    assertEquals(listOf("Alice Smith", "Bob Jones"), decodePostAuthors(updatedRow.authors))
  }

  @Test
  fun topFeedsUsesCurrentFeedIconSettingWithoutSplittingCounts() =
    runTest(testDispatcher) {
      val feedId = "feed-insights-icon"
      database.feedQueries.upsert(
        id = feedId,
        name = "Original Feed",
        icon = "https://example.com/feed-icon.png",
        description = "description",
        homepageLink = "https://example.com",
        createdAt = Instant.fromEpochMilliseconds(0),
        link = "https://example.com/rss",
        alwaysFetchSourceArticle = false,
        showFeedFavIcon = true,
        lastUpdatedAt = Instant.fromEpochMilliseconds(0),
        enableNotifications = true,
        coverArtUrl = null,
        lastFetchAttemptAt = null,
        lastSuccessfulFetchAt = null,
      )
      insertPost(id = "post-1", sourceId = feedId, postDate = postDate)
      insertPost(id = "post-2", sourceId = feedId, postDate = postDate)

      repository.updatePostReadStatus(read = true, id = "post-1")
      repository.updateFeedShowFavIcon(feedId = feedId, newValue = false)
      repository.updateFeedName(newFeedName = "Renamed Feed", feedId = feedId)
      repository.updatePostReadStatus(read = true, id = "post-2")

      for (period in listOf(StatisticsPeriod.ALL_TIME, StatisticsPeriod.MONTH)) {
        val topFeeds = repository.getReadingStatistics(period).first().topFeeds
        assertEquals(1, topFeeds.size)
        assertEquals(feedId, topFeeds.single().feedId)
        assertEquals("Renamed Feed", topFeeds.single().feedName)
        assertEquals(false, topFeeds.single().showFeedFavIcon)
        assertEquals(2L, topFeeds.single().readCount)
      }

      val feed = requireNotNull(repository.feed(feedId))
      repository.deleteSources(setOf(feed))

      for (period in listOf(StatisticsPeriod.ALL_TIME, StatisticsPeriod.MONTH)) {
        val topFeedsAfterDelete = repository.getReadingStatistics(period).first().topFeeds
        assertEquals(1, topFeedsAfterDelete.size)
        assertEquals("Renamed Feed", topFeedsAfterDelete.single().feedName)
        assertEquals(false, topFeedsAfterDelete.single().showFeedFavIcon)
        assertEquals(2L, topFeedsAfterDelete.single().readCount)
      }
    }

  private val postDate = Instant.fromEpochMilliseconds(1000)
  private val postsAfter = Instant.fromEpochMilliseconds(0)
  private val postsUpperBound = Instant.fromEpochMilliseconds(Long.MAX_VALUE / 2)

  private suspend fun loadSources(
    unreadOnly: Boolean,
    hideGroupedFeeds: Boolean = false,
  ): List<SourceModel> {
    val pagingSource =
      repository.sources(
        postsAfter = postsAfter,
        postsUpperBound = postsUpperBound,
        orderBy = FeedsOrderBy.Latest,
        unreadOnly = unreadOnly,
        hideGroupedFeeds = hideGroupedFeeds,
      )
    val result =
      pagingSource.load(
        PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
      )
    return (result as PagingSource.LoadResult.Page).data
  }

  private suspend fun loadFeeds(
    unreadOnly: Boolean,
    hideGroupedFeeds: Boolean = false,
  ): List<dev.sasikanth.rss.reader.core.model.local.Feed> {
    val pagingSource =
      repository.feeds(
        postsAfter = postsAfter,
        postsUpperBound = postsUpperBound,
        orderBy = FeedsOrderBy.Latest,
        unreadOnly = unreadOnly,
        hideGroupedFeeds = hideGroupedFeeds,
      )
    val result =
      pagingSource.load(
        PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
      )
    return (result as PagingSource.LoadResult.Page).data
  }

  private fun insertFeed(
    id: String,
    name: String,
    createdAt: Instant = Instant.fromEpochMilliseconds(0),
  ) {
    database.feedQueries.upsert(
      id = id,
      name = name,
      icon = "icon",
      description = "description",
      homepageLink = "homepage-$id",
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

  private fun insertGroup(id: String, name: String, feedIds: List<String>) {
    database.feedGroupQueries.createGroup(
      id = id,
      name = name,
      createdAt = Instant.fromEpochMilliseconds(0),
      updatedAt = Instant.fromEpochMilliseconds(0),
    )
    feedIds.forEach { feedId ->
      database.feedGroupFeedQueries.addFeedToGroup(feedGroupId = id, feedId = feedId)
    }
  }

  @Test
  fun feedsWithHealthMetricsClassifiesSortsAndCountsIssuesCorrectly() = runTest {
    val now = Clock.System.now()

    insertFeed(id = "healthy", name = "Healthy Feed", createdAt = now - 30.days)
    database.feedQueries.recordFeedFetchSuccess(fetchedAt = now - 1.hours, id = "healthy")
    insertPost(id = "p-healthy", sourceId = "healthy", postDate = now - 1.days)

    insertFeed(id = "broken", name = "Broken Feed", createdAt = now - 30.days)
    database.feedQueries.recordFeedFetchFailure(
      attemptedAt = now - 1.hours,
      errorType = FeedFetchErrorType.HTTP_NOT_FOUND.code,
      errorMessage = "HTTP 404 Not Found",
      id = "broken",
    )

    insertFeed(id = "paused-broken", name = "Paused Broken", createdAt = now - 30.days)
    database.feedQueries.recordFeedFetchFailure(
      attemptedAt = now - 1.hours,
      errorType = FeedFetchErrorType.TIMEOUT.code,
      errorMessage = "Timed out",
      id = "paused-broken",
    )
    repository.updateFeedPaused(feedId = "paused-broken", isPaused = true)

    insertFeed(id = "inactive", name = "Inactive Feed", createdAt = now - 220.days)
    database.feedQueries.recordFeedFetchSuccess(fetchedAt = now - 1.hours, id = "inactive")
    insertPost(id = "p-inactive", sourceId = "inactive", postDate = now - 200.days)

    insertFeed(id = "never", name = "Never Updated", createdAt = now - 1.days)

    val items = repository.feedsWithHealthMetrics().first()
    val issueCount = repository.issueFeedsCount().first()

    assertEquals(1L, issueCount)
    assertEquals(
      listOf("broken", "never", "inactive", "paused-broken", "healthy"),
      items.map { it.id },
    )
    assertEquals(
      listOf(
        FeedHealthStatus.Issues,
        FeedHealthStatus.NeverUpdated,
        FeedHealthStatus.Inactive,
        FeedHealthStatus.Paused,
        FeedHealthStatus.Healthy,
      ),
      items.map { it.status },
    )
    assertEquals(1L, items.first { it.id == "healthy" }.recentPostsCount)
    assertEquals(0L, items.first { it.id == "inactive" }.recentPostsCount)
    assertEquals(0L, items.first { it.id == "never" }.recentPostsCount)
  }

  @Test
  fun feedsWithHealthMetricsCountsOnlyPostsWithinRecentWindow() = runTest {
    val now = Clock.System.now()

    insertFeed(id = "active", name = "Active Feed", createdAt = now - 30.days)
    database.feedQueries.recordFeedFetchSuccess(fetchedAt = now - 1.hours, id = "active")
    insertPost(id = "p-recent-1", sourceId = "active", postDate = now - 1.hours)
    insertPost(id = "p-recent-2", sourceId = "active", postDate = now - 6.days)
    insertPost(id = "p-skew", sourceId = "active", postDate = now + 2.hours)
    insertPost(id = "p-old", sourceId = "active", postDate = now - 8.days)
    insertPost(id = "p-far-future", sourceId = "active", postDate = now + 10.days)

    val item = repository.feedsWithHealthMetrics().first().single { it.id == "active" }

    assertEquals(5L, item.totalPostsCount)
    assertEquals(3L, item.recentPostsCount)
  }

  @Test
  fun updateFeedLinkClearsErrorsAndUpdatesLookup() = runTest {
    val now = Clock.System.now()
    insertFeed(id = "f1", name = "Old Feed", createdAt = now - 10.days)
    database.feedQueries.recordFeedFetchFailure(
      attemptedAt = now - 1.hours,
      errorType = FeedFetchErrorType.HTTP_NOT_FOUND.code,
      errorMessage = "HTTP 404 Not Found",
      id = "f1",
    )
    assertEquals(1L, repository.issueFeedsCount().first())

    repository.updateFeedLink(
      feedId = "f1",
      newLink = "https://moved.example.com/feed.xml",
      homepageLink = "https://moved.example.com",
      icon = "https://moved.example.com/icon.png",
      fetchedAt = now,
    )

    assertEquals(0L, repository.issueFeedsCount().first())
    assertNull(repository.feedByLink("link-f1"))
    val updated = repository.feedByLink("https://moved.example.com/feed.xml")
    assertTrue(updated != null)
    assertEquals("f1", updated.id)
    assertEquals(0L, updated.consecutiveFetchErrors)
    assertNull(updated.lastFetchErrorType)
    assertNull(updated.lastFetchErrorMessage)
  }

  @Test
  fun markPostsAsReadOnScrollPinsInUnreadSessionUntilCleared() = runTest {
    val now = Instant.fromEpochSeconds(1_700_000_000)
    insertFeed(id = "feed-1", name = "Feed 1", createdAt = now - 10.days)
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
      repository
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
      (repository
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

    repository.markPostsAsReadOnScroll(
      postIds = setOf("post-1", "post-7"),
      pinInUnreadSession = true,
    )

    // Unread counts and widget queries immediately reflect the read state.
    assertEquals(6L, database.postQueries.totalUnreadPostsCount().executeAsOne())
    assertEquals(
      6L,
      database.postQueries.widgetUnreadPostsCount(sessionPostIds = emptyList()).executeAsOne(),
    )

    // Home unread queries keep scroll-read posts pinned at their original positions (no promotion).
    val pinnedFeatured =
      repository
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
      (repository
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
      repository.postPosition(
        postId = "post-8",
        activeSourceIds = emptyList(),
        postsSortOrder = PostsSortOrder.Latest,
        unreadOnly = true,
        after = Instant.DISTANT_PAST,
        postsUpperBound = upperBound,
      ),
    )

    // Re-marking already-read posts on scroll is a no-op and preserves updatedAt.
    val updatedAtAfterFirstScroll = repository.postOrNull("post-1")!!.updatedAt
    repository.markPostsAsReadOnScroll(postIds = setOf("post-1"), pinInUnreadSession = true)
    assertEquals(updatedAtAfterFirstScroll, repository.postOrNull("post-1")!!.updatedAt)

    // Clearing the unread session removes pinned scroll-read posts and updates positions.
    repository.clearUnreadSessionPosts()
    val afterClearFeatured =
      repository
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
    insertFeed(id = "feed-1", name = "Feed 1", createdAt = now - 10.days)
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

    repository.markPostsAsReadOnScroll(postIds = setOf("post-1"), pinInUnreadSession = false)
    repository.markPostsAsReadOnScroll(postIds = setOf("post-2"), pinInUnreadSession = true)

    val unreadAfterScroll =
      (repository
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

    // Explicit single-post read toggle unpins post-2.
    repository.updatePostReadStatus(read = true, id = "post-2")
    val unreadAfterManualToggle =
      (repository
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
  fun searchMatchesMultiWordNonAdjacentTermsAndExactQuotedPhrases() = runTest {
    val now = Clock.System.now()
    insertFeed(id = "feed-1", name = "Tech Feed", createdAt = now)

    insertPostWithText(
      id = "post-non-adjacent",
      sourceId = "feed-1",
      title = "Compose Multiplatform with Kotlin",
      description = "Cross-platform UI framework",
      postDate = now - 1.hours,
    )
    insertPostWithText(
      id = "post-exact-phrase",
      sourceId = "feed-1",
      title = "Getting started with Kotlin Compose",
      description = "Guide for beginners",
      postDate = now - 2.hours,
    )
    insertPostWithText(
      id = "post-single-word",
      sourceId = "feed-1",
      title = "Kotlin Coroutines deep dive",
      description = "Structured concurrency",
      postDate = now - 3.hours,
    )
    insertPostWithText(
      id = "post-embedded-quote",
      sourceId = "feed-1",
      title = "New 5\" display review",
      description = "Compact hardware",
      postDate = now - 4.hours,
    )

    val multiWordResults =
      (repository
          .search(searchQuery = "kotlin compose", sortOrder = SearchSortOrder.Newest)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("post-non-adjacent", "post-exact-phrase"), multiWordResults.map { it.id })

    val quotedPhraseResults =
      (repository
          .search(searchQuery = "\"kotlin compose\"", sortOrder = SearchSortOrder.Newest)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("post-exact-phrase"), quotedPhraseResults.map { it.id })

    val orOperatorResults =
      (repository
          .search(searchQuery = "coroutines OR beginners", sortOrder = SearchSortOrder.Newest)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("post-exact-phrase", "post-single-word"), orOperatorResults.map { it.id })

    val notOperatorResults =
      (repository
          .search(searchQuery = "kotlin NOT compose", sortOrder = SearchSortOrder.Newest)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("post-single-word"), notOperatorResults.map { it.id })

    val specialCharsSafeResults =
      (repository
          .search(searchQuery = "kotlin (compose)*", sortOrder = SearchSortOrder.Newest)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(
      listOf("post-non-adjacent", "post-exact-phrase"),
      specialCharsSafeResults.map { it.id },
    )

    val embeddedQuoteResults =
      (repository
          .search(searchQuery = "5\" display", sortOrder = SearchSortOrder.Newest)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("post-embedded-quote"), embeddedQuoteResults.map { it.id })
  }

  @Test
  fun searchWithBlankQuerySupportsFilterOnlyBrowsingAndSortOrder() = runTest {
    val now = Clock.System.now()
    insertFeed(id = "feed-1", name = "Feed One", createdAt = now)
    insertFeed(id = "feed-2", name = "Feed Two", createdAt = now)

    insertPost(id = "f1-unread-bookmarked", sourceId = "feed-1", postDate = now - 1.hours)
    insertPost(id = "f1-read-bookmarked", sourceId = "feed-1", postDate = now - 2.hours)
    insertPost(id = "f1-hidden", sourceId = "feed-1", postDate = now - 3.hours)
    insertPost(id = "f2-unread", sourceId = "feed-2", postDate = now - 4.hours)

    repository.updateBookmarkStatus(bookmarked = true, id = "f1-unread-bookmarked")
    repository.updateBookmarkStatus(bookmarked = true, id = "f1-read-bookmarked")
    markPostAsRead("f1-read-bookmarked")
    database.postQueries.markPostAsBlocked(id = "f1-hidden")

    val bookmarkedNewest =
      (repository
          .search(searchQuery = "", sortOrder = SearchSortOrder.Newest, onlyBookmarked = true)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(
      listOf("f1-unread-bookmarked", "f1-read-bookmarked"),
      bookmarkedNewest.map { it.id },
    )

    val bookmarkedOldest =
      (repository
          .search(searchQuery = "   ", sortOrder = SearchSortOrder.Oldest, onlyBookmarked = true)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(
      listOf("f1-read-bookmarked", "f1-unread-bookmarked"),
      bookmarkedOldest.map { it.id },
    )

    val feedOneUnreadWithSessionPin =
      (repository
          .search(
            searchQuery = "",
            sortOrder = SearchSortOrder.Newest,
            sourceIds = listOf("feed-1"),
            onlyUnread = true,
            sessionPostIds = listOf("f1-read-bookmarked"),
          )
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(
      listOf("f1-unread-bookmarked", "f1-read-bookmarked", "f1-hidden"),
      feedOneUnreadWithSessionPin.map { it.id },
    )

    val feedOneUnreadOnly =
      (repository
          .search(
            searchQuery = "",
            sortOrder = SearchSortOrder.Newest,
            sourceIds = listOf("feed-1"),
            onlyUnread = true,
          )
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("f1-unread-bookmarked", "f1-hidden"), feedOneUnreadOnly.map { it.id })

    val operatorOnly =
      (repository
          .search(searchQuery = "AND OR NOT", sortOrder = SearchSortOrder.Newest)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertTrue(operatorOnly.isEmpty())

    val quotesOnly =
      (repository
          .search(searchQuery = "\"\"\"\"", sortOrder = SearchSortOrder.Newest)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertTrue(quotesOnly.isEmpty())
  }

  @Test
  fun deleteAllLocalDataClearsSavedSearches() = runTest {
    val now = Instant.fromEpochSeconds(1_700_000_000)
    database.savedSearchQueries.insert(
      id = "saved-1",
      name = "Kotlin",
      query = "kotlin",
      sortOrder = SearchSortOrder.Relevance.value,
      sourceId = null,
      filtersJson = "{}",
      createdAt = now,
      updatedAt = now,
      lastUsedAt = now,
    )
    assertEquals(1, database.savedSearchQueries.allSavedSearches().executeAsList().size)

    repository.deleteAllLocalData()

    assertTrue(database.savedSearchQueries.allSavedSearches().executeAsList().isEmpty())
  }

  private fun markPostAsRead(id: String) {
    database.postQueries.updateReadStatus(
      read = 1L,
      updatedAt = Instant.fromEpochMilliseconds(0),
      id = id,
    )
  }

  @Test
  fun restorePinnedSourcesShouldRestorePinnedOrderForFeedsAndGroups() = runTest {
    val createdAt = Instant.fromEpochMilliseconds(1_000)
    database.feedQueries.upsert(
      id = "feed-1",
      name = "Feed 1",
      icon = "icon-1",
      description = "desc",
      homepageLink = "https://example.com/1",
      createdAt = createdAt,
      link = "https://example.com/1/rss",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = false,
      lastUpdatedAt = createdAt,
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )
    database.feedQueries.upsert(
      id = "feed-2",
      name = "Feed 2",
      icon = "icon-2",
      description = "desc",
      homepageLink = "https://example.com/2",
      createdAt = createdAt,
      link = "https://example.com/2/rss",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = false,
      lastUpdatedAt = createdAt,
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )
    val groupId = repository.createGroup("Group 1")

    val feed1 = repository.source(id = "feed-1").first()!!
    val feed2 = repository.source(id = "feed-2").first()!!
    val group1 = repository.source(id = groupId).first()!!

    repository.pinSources(setOf(feed1, feed2, group1))
    repository.updatedSourcePinnedPosition(listOf(feed2, group1, feed1))

    val initialPinned =
      repository
        .pinnedSources(postsAfter = Instant.DISTANT_PAST, postsUpperBound = Instant.DISTANT_FUTURE)
        .first()
    assertEquals(listOf("feed-2", groupId, "feed-1"), initialPinned.map { it.id })

    val unpinnedGroup = initialPinned[1]
    repository.toggleSourcePinStatus(unpinnedGroup)

    val afterUnpin =
      repository
        .pinnedSources(postsAfter = Instant.DISTANT_PAST, postsUpperBound = Instant.DISTANT_FUTURE)
        .first()
    assertEquals(listOf("feed-2", "feed-1"), afterUnpin.map { it.id })

    repository.restorePinnedSources(listOf(unpinnedGroup))

    val afterRestore =
      repository
        .pinnedSources(postsAfter = Instant.DISTANT_PAST, postsUpperBound = Instant.DISTANT_FUTURE)
        .first()
    assertEquals(listOf("feed-2", groupId, "feed-1"), afterRestore.map { it.id })
    assertEquals(unpinnedGroup.pinnedPosition, afterRestore[1].pinnedPosition)
    assertEquals(unpinnedGroup.pinnedAt, afterRestore[1].pinnedAt)
  }

  @Test
  fun upsertFeedWithPostsSavesBackfillsPreservesAndUpdatesAudioDuration() = runTest {
    val feedLink = "https://duration.example.com/feed.xml"
    val postLink = "https://duration.example.com/ep1"
    val postId = dev.sasikanth.rss.reader.util.nameBasedUuidOf(postLink).toString()

    suspend fun upsertEpisode(audioUrl: String, audioDuration: Long): String {
      return repository.upsertFeedWithPosts(
        feedPayload =
          dev.sasikanth.rss.reader.core.model.remote.FeedPayload(
            name = "Duration Podcast",
            icon = "https://duration.example.com/icon.png",
            description = "Desc",
            homepageLink = "https://duration.example.com",
            link = feedLink,
            posts =
              kotlinx.coroutines.flow.flowOf(
                dev.sasikanth.rss.reader.core.model.remote.PostPayload(
                  title = "Episode 1",
                  link = postLink,
                  description = "Show notes",
                  rawContent = "<p>Show notes</p>",
                  fullContent = null,
                  imageUrl = null,
                  audioUrl = audioUrl,
                  audioDuration = audioDuration,
                  date = 1_000L,
                  commentsLink = null,
                  isDateParsedCorrectly = true,
                )
              ),
          )
      )
    }

    val feedId =
      upsertEpisode(audioUrl = "https://duration.example.com/ep1.mp3", audioDuration = 0L)
    assertEquals(0L, database.postQueries.post(postId, feedId).executeAsOne().audioDuration)

    upsertEpisode(audioUrl = "https://duration.example.com/ep1.mp3", audioDuration = 3_600_000L)
    assertEquals(3_600_000L, database.postQueries.post(postId, feedId).executeAsOne().audioDuration)

    upsertEpisode(audioUrl = "https://duration.example.com/ep1.mp3", audioDuration = 1_200_000L)
    assertEquals(3_600_000L, database.postQueries.post(postId, feedId).executeAsOne().audioDuration)

    upsertEpisode(audioUrl = "https://duration.example.com/ep1-v2.mp3", audioDuration = 2_400_000L)
    assertEquals(2_400_000L, database.postQueries.post(postId, feedId).executeAsOne().audioDuration)

    val postRepository = PostRepository(database.postQueries, testDispatchersProvider)
    postRepository.updateAudioProgress(postId = postId, audioProgress = 10_000L, audioDuration = 0L)
    assertEquals(2_400_000L, database.postQueries.post(postId, feedId).executeAsOne().audioDuration)
    assertEquals(10_000L, database.postQueries.post(postId, feedId).executeAsOne().audioProgress)

    postRepository.updateAudioProgress(
      postId = postId,
      audioProgress = 20_000L,
      audioDuration = 2_450_000L,
    )
    assertEquals(2_450_000L, database.postQueries.post(postId, feedId).executeAsOne().audioDuration)
  }

  @Test
  fun unreadPostsCountExcludesReadDeletedAndHiddenFeedPosts() = runTest {
    val visibleFeedId =
      repository.upsertFeedWithPosts(
        feedPayload =
          dev.sasikanth.rss.reader.core.model.remote.FeedPayload(
            name = "Visible Feed",
            icon = "",
            description = "",
            homepageLink = "https://visible.example",
            link = "https://visible.example/feed.xml",
            posts = kotlinx.coroutines.flow.emptyFlow(),
          )
      )
    val hiddenFeedId =
      repository.upsertFeedWithPosts(
        feedPayload =
          dev.sasikanth.rss.reader.core.model.remote.FeedPayload(
            name = "Hidden Feed",
            icon = "",
            description = "",
            homepageLink = "https://hidden.example",
            link = "https://hidden.example/feed.xml",
            posts = kotlinx.coroutines.flow.emptyFlow(),
          )
      )
    val deletedFeedId =
      repository.upsertFeedWithPosts(
        feedPayload =
          dev.sasikanth.rss.reader.core.model.remote.FeedPayload(
            name = "Deleted Feed",
            icon = "",
            description = "",
            homepageLink = "https://deleted.example",
            link = "https://deleted.example/feed.xml",
            posts = kotlinx.coroutines.flow.emptyFlow(),
          )
      )

    val now = Instant.fromEpochMilliseconds(10_000L)
    insertPost(id = "visible-1", sourceId = visibleFeedId, postDate = now)
    insertPost(id = "visible-2", sourceId = visibleFeedId, postDate = now)
    insertPost(id = "hidden-1", sourceId = hiddenFeedId, postDate = now)
    insertPost(id = "deleted-1", sourceId = deletedFeedId, postDate = now)

    assertEquals(4L, repository.unreadPostsCount().first())

    repository.updatePostReadStatus(read = true, id = "visible-1")
    assertEquals(3L, repository.unreadPostsCount().first())

    database.feedQueries.updateHideFromAllFeeds(
      hideFromAllFeeds = true,
      id = hiddenFeedId,
      lastUpdatedAt = now,
    )
    assertEquals(2L, repository.unreadPostsCount().first())
    assertEquals(
      2L,
      database.postQueries.widgetUnreadPostsCount(sessionPostIds = emptyList()).executeAsOne(),
    )

    repository.removeFeed(deletedFeedId)
    assertEquals(1L, repository.unreadPostsCount().first())
    assertEquals(
      1L,
      database.postQueries.widgetUnreadPostsCount(sessionPostIds = emptyList()).executeAsOne(),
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

  private fun insertPostWithText(
    id: String,
    sourceId: String,
    title: String,
    description: String,
    postDate: Instant,
    createdAt: Instant = Instant.fromEpochMilliseconds(0),
  ) {
    database.postQueries.upsert(
      id = id,
      sourceId = sourceId,
      title = title,
      description = description,
      imageUrl = null,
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

object NoopWidgetUpdater : WidgetUpdater {

  override fun updateUnreadWidget() {
    // no-op
  }
}
