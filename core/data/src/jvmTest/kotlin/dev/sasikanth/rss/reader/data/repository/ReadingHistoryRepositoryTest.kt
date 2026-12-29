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
import dev.sasikanth.rss.reader.core.model.local.StatisticsPeriod
import dev.sasikanth.rss.reader.data.database.ReaderDatabase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class ReadingHistoryRepositoryTest {

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var database: ReaderDatabase
  private lateinit var readingHistoryRepository: ReadingHistoryRepository
  private lateinit var postRepository: PostRepository
  private lateinit var feedRepository: FeedRepository
  private lateinit var sourceRepository: SourceRepository

  @OptIn(ExperimentalCoroutinesApi::class) private val testDispatcher = UnconfinedTestDispatcher()

  private val postDate = Instant.fromEpochMilliseconds(1000)

  @BeforeTest
  fun setup() {
    driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    database = createTestDatabase(driver)
    val repos =
      TestRepositories(
        driver = driver,
        database = database,
        dispatchersProvider = testDispatchersProvider(testDispatcher),
      )
    readingHistoryRepository = repos.readingHistoryRepository
    postRepository = repos.postRepository
    feedRepository = repos.feedRepository
    sourceRepository = repos.sourceRepository
  }

  @AfterTest
  fun tearDown() {
    driver.close()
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

      postRepository.updatePostReadStatus(read = true, id = "post-1")
      feedRepository.updateFeedShowFavIcon(feedId = feedId, newValue = false)
      feedRepository.updateFeedName(newFeedName = "Renamed Feed", feedId = feedId)
      postRepository.updatePostReadStatus(read = true, id = "post-2")

      for (period in listOf(StatisticsPeriod.ALL_TIME, StatisticsPeriod.MONTH)) {
        val topFeeds = readingHistoryRepository.getReadingStatistics(period).first().topFeeds
        assertEquals(1, topFeeds.size)
        assertEquals(feedId, topFeeds.single().feedId)
        assertEquals("Renamed Feed", topFeeds.single().feedName)
        assertEquals(false, topFeeds.single().showFeedFavIcon)
        assertEquals(2L, topFeeds.single().readCount)
      }

      val feed = requireNotNull(feedRepository.feed(feedId))
      sourceRepository.deleteSources(setOf(feed))

      for (period in listOf(StatisticsPeriod.ALL_TIME, StatisticsPeriod.MONTH)) {
        val topFeedsAfterDelete =
          readingHistoryRepository.getReadingStatistics(period).first().topFeeds
        assertEquals(1, topFeedsAfterDelete.size)
        assertEquals("Renamed Feed", topFeedsAfterDelete.single().feedName)
        assertEquals(false, topFeedsAfterDelete.single().showFeedFavIcon)
        assertEquals(2L, topFeedsAfterDelete.single().readCount)
      }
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
