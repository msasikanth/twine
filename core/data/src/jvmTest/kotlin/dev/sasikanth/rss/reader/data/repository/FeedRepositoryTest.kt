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
import dev.sasikanth.rss.reader.core.model.local.FeedFetchErrorType
import dev.sasikanth.rss.reader.core.model.local.FeedHealthStatus
import dev.sasikanth.rss.reader.core.model.local.PostsSortOrder
import dev.sasikanth.rss.reader.core.model.local.decodePostAuthors
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.model.remote.PostPayload
import dev.sasikanth.rss.reader.data.database.ReaderDatabase
import dev.sasikanth.rss.reader.util.nameBasedUuidOf
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

class FeedRepositoryTest {

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var database: ReaderDatabase
  private lateinit var feedRepository: FeedRepository
  private lateinit var postRepository: PostRepository

  private val postDate = Instant.fromEpochMilliseconds(1000)
  private val postsAfter = Instant.fromEpochMilliseconds(0)
  private val postsUpperBound = Instant.fromEpochMilliseconds(Long.MAX_VALUE / 2)

  @BeforeTest
  fun setup() {
    driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    database = createTestDatabase(driver)
    val repos = TestRepositories(driver = driver, database = database)
    feedRepository = repos.feedRepository
    postRepository = repos.postRepository
  }

  @AfterTest
  fun tearDown() {
    driver.close()
  }

  @Test
  fun disableNotificationsForFeedsShouldDisableAllFeeds() = runTest {
    insertFeed(id = "feed-1", name = "Feed 1", enableNotifications = true)
    insertFeed(id = "feed-2", name = "Feed 2", enableNotifications = true)

    feedRepository.disableNotificationsForFeeds()

    val feed1 =
      feedRepository
        .feedWithUnreadCount(feedId = "feed-1", postsAfter = Instant.DISTANT_PAST)
        .first()
    val feed2 =
      feedRepository
        .feedWithUnreadCount(feedId = "feed-2", postsAfter = Instant.DISTANT_PAST)
        .first()

    assertEquals(false, feed1.enableNotifications)
    assertEquals(false, feed2.enableNotifications)
  }

  @Test
  fun updateAllFeedsAlwaysFetchSourceShouldUpdateAllFeeds() = runTest {
    insertFeed(id = "feed-1", name = "Feed 1", alwaysFetchSourceArticle = false)
    insertFeed(id = "feed-2", name = "Feed 2", alwaysFetchSourceArticle = true)

    feedRepository.updateAllFeedsAlwaysFetchSource(true)

    var feed1 =
      feedRepository
        .feedWithUnreadCount(feedId = "feed-1", postsAfter = Instant.DISTANT_PAST)
        .first()
    var feed2 =
      feedRepository
        .feedWithUnreadCount(feedId = "feed-2", postsAfter = Instant.DISTANT_PAST)
        .first()
    assertEquals(true, feed1.alwaysFetchSourceArticle)
    assertEquals(true, feed2.alwaysFetchSourceArticle)

    feedRepository.updateFeedAlwaysFetchSource("feed-1", false)
    feed1 =
      feedRepository
        .feedWithUnreadCount(feedId = "feed-1", postsAfter = Instant.DISTANT_PAST)
        .first()
    assertEquals(false, feed1.alwaysFetchSourceArticle)

    feedRepository.updateAllFeedsAlwaysFetchSource(false)

    feed1 =
      feedRepository
        .feedWithUnreadCount(feedId = "feed-1", postsAfter = Instant.DISTANT_PAST)
        .first()
    feed2 =
      feedRepository
        .feedWithUnreadCount(feedId = "feed-2", postsAfter = Instant.DISTANT_PAST)
        .first()
    assertEquals(false, feed1.alwaysFetchSourceArticle)
    assertEquals(false, feed2.alwaysFetchSourceArticle)
  }

  @Test
  fun numberOfFeedsWithUnreadPostsShouldOnlyCountFeedsWithUnreadPosts() = runTest {
    insertFeed(id = "feed-unread", name = "Feed with unread")
    insertFeed(id = "feed-read", name = "Feed without unread")
    insertFeed(id = "feed-empty", name = "Feed without posts")

    insertPost(id = "post-unread", sourceId = "feed-unread", postDate = postDate)
    insertPost(id = "post-read", sourceId = "feed-read", postDate = postDate)
    database.postQueries.updateReadStatus(
      read = 1L,
      updatedAt = Instant.fromEpochMilliseconds(0),
      id = "post-read",
    )

    val numberOfFeeds = feedRepository.numberOfFeeds().first()
    val numberOfFeedsWithUnreadPosts =
      feedRepository
        .numberOfFeedsWithUnreadPosts(postsAfter = postsAfter, postsUpperBound = postsUpperBound)
        .first()

    assertEquals(3, numberOfFeeds)
    assertEquals(1, numberOfFeedsWithUnreadPosts)
  }

  @Test
  fun coverArtUrlShouldPersistAndProjectOntoFeedAndResolvedPostWithoutPollutingFeaturedPosts() =
    runTest {
      val podcastFeedLink = "https://podcast.example.com/feed.xml"
      val podcastFeedId =
        feedRepository.upsertFeedWithPosts(
          feedPayload =
            FeedPayload(
              name = "Podcast Show",
              icon = "https://podcast.example.com/show.jpg",
              coverArtUrl = "https://podcast.example.com/show.jpg",
              description = "Show description",
              homepageLink = "https://podcast.example.com",
              link = podcastFeedLink,
              posts =
                flowOf(
                  PostPayload(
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

      val feed = feedRepository.feed(podcastFeedId)!!
      assertEquals("https://podcast.example.com/show.jpg", feed.coverArtUrl)

      val epId = nameBasedUuidOf("https://podcast.example.com/ep1").toString()
      val resolved = postRepository.resolvedPostById(epId)!!
      assertEquals("https://podcast.example.com/show.jpg", resolved.feedCoverArtUrl)
      assertEquals(podcastFeedLink, resolved.feedLink)
      assertEquals(null, resolved.imageUrl)

      val featured =
        postRepository
          .featuredPosts(activeSourceIds = emptyList(), postsSortOrder = PostsSortOrder.Latest)
          .first()
      assertEquals(emptyList(), featured)

      assertEquals(emptyList(), feedRepository.audioFeedsMissingCoverArt())

      val missingFeedId =
        feedRepository.upsertFeedWithPosts(
          feedPayload =
            FeedPayload(
              name = "Miniflux Podcast",
              icon = "data:image/png;base64,AAAA",
              coverArtUrl = null,
              description = "",
              homepageLink = "https://missing.example.com",
              link = "https://missing.example.com/rss.xml",
              posts =
                flowOf(
                  PostPayload(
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
        feedRepository.audioFeedsMissingCoverArt(),
      )

      feedRepository.applyFeedsSyncMetadata(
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
        feedRepository.feed(missingFeedId)?.coverArtUrl,
      )
      assertEquals(emptyList(), feedRepository.audioFeedsMissingCoverArt())
    }

  @Test
  fun upsertFeedWithPostsStoresAndBackfillsPostAuthorsInPostContent() = runTest {
    val feedLink = "https://authors.example.com/feed.xml"
    val postLink = "https://authors.example.com/post-1"
    val postId = nameBasedUuidOf(postLink).toString()

    feedRepository.upsertFeedWithPosts(
      feedPayload =
        FeedPayload(
          name = "Authors Feed",
          icon = "https://authors.example.com/icon.png",
          description = "Desc",
          homepageLink = "https://authors.example.com",
          link = feedLink,
          posts =
            flowOf(
              PostPayload(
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

    feedRepository.upsertFeedWithPosts(
      feedPayload =
        FeedPayload(
          name = "Authors Feed",
          icon = "https://authors.example.com/icon.png",
          description = "Desc",
          homepageLink = "https://authors.example.com",
          link = feedLink,
          posts =
            flowOf(
              PostPayload(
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
    feedRepository.updateFeedPaused(feedId = "paused-broken", isPaused = true)

    insertFeed(id = "inactive", name = "Inactive Feed", createdAt = now - 220.days)
    database.feedQueries.recordFeedFetchSuccess(fetchedAt = now - 1.hours, id = "inactive")
    insertPost(id = "p-inactive", sourceId = "inactive", postDate = now - 200.days)

    insertFeed(id = "never", name = "Never Updated", createdAt = now - 1.days)

    val items = feedRepository.feedsWithHealthMetrics().first()
    val issueCount = feedRepository.issueFeedsCount().first()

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

    val item = feedRepository.feedsWithHealthMetrics().first().single { it.id == "active" }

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
    assertEquals(1L, feedRepository.issueFeedsCount().first())

    feedRepository.updateFeedLink(
      feedId = "f1",
      newLink = "https://moved.example.com/feed.xml",
      homepageLink = "https://moved.example.com",
      icon = "https://moved.example.com/icon.png",
      fetchedAt = now,
    )

    assertEquals(0L, feedRepository.issueFeedsCount().first())
    assertNull(feedRepository.feedByLink("link-f1"))
    val updated = feedRepository.feedByLink("https://moved.example.com/feed.xml")
    assertTrue(updated != null)
    assertEquals("f1", updated.id)
    assertEquals(0L, updated.consecutiveFetchErrors)
    assertNull(updated.lastFetchErrorType)
    assertNull(updated.lastFetchErrorMessage)
  }

  @Test
  fun upsertFeedWithPostsSavesBackfillsPreservesAndUpdatesAudioDuration() = runTest {
    val feedLink = "https://duration.example.com/feed.xml"
    val postLink = "https://duration.example.com/ep1"
    val postId = nameBasedUuidOf(postLink).toString()

    suspend fun upsertEpisode(audioUrl: String, audioDuration: Long): String {
      return feedRepository.upsertFeedWithPosts(
        feedPayload =
          FeedPayload(
            name = "Duration Podcast",
            icon = "https://duration.example.com/icon.png",
            description = "Desc",
            homepageLink = "https://duration.example.com",
            link = feedLink,
            posts =
              flowOf(
                PostPayload(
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

  private fun insertFeed(
    id: String,
    name: String,
    createdAt: Instant = Instant.fromEpochMilliseconds(0),
    alwaysFetchSourceArticle: Boolean = false,
    enableNotifications: Boolean = true,
  ) {
    database.feedQueries.upsert(
      id = id,
      name = name,
      icon = "icon",
      description = "description",
      homepageLink = "homepage-$id",
      createdAt = createdAt,
      link = "link-$id",
      alwaysFetchSourceArticle = alwaysFetchSourceArticle,
      showFeedFavIcon = false,
      lastUpdatedAt = createdAt,
      enableNotifications = enableNotifications,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )
  }

  private fun insertPost(id: String, sourceId: String, postDate: Instant) {
    database.postQueries.upsert(
      id = id,
      sourceId = sourceId,
      title = "Title $id",
      description = "Description $id",
      imageUrl = null,
      postDate = postDate,
      createdAt = Instant.fromEpochMilliseconds(0),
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
