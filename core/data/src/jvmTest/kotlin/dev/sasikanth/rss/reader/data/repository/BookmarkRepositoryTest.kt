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
import dev.sasikanth.rss.reader.data.database.ReaderDatabase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest

class BookmarkRepositoryTest {

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var database: ReaderDatabase
  private lateinit var bookmarkRepository: BookmarkRepository

  @BeforeTest
  fun setup() {
    driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    database = createTestDatabase(driver)
    val repos = TestRepositories(driver = driver, database = database)
    bookmarkRepository = repos.bookmarkRepository
  }

  @AfterTest
  fun tearDown() {
    driver.close()
  }

  @Test
  fun bookmarksRetainsUnbookmarkedPostWhilePinnedInSessionPostIds() = runTest {
    val now = Instant.fromEpochMilliseconds(1_700_000_000_000)
    database.feedQueries.upsert(
      id = "feed-bm",
      name = "Bookmarks Feed",
      icon = "icon",
      description = "description",
      homepageLink = "homepage-feed-bm",
      createdAt = Instant.fromEpochMilliseconds(0),
      link = "link-feed-bm",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = false,
      lastUpdatedAt = Instant.fromEpochMilliseconds(0),
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )
    database.postQueries.upsert(
      id = "p-bm",
      sourceId = "feed-bm",
      title = "Title p-bm",
      description = "Description p-bm",
      imageUrl = null,
      postDate = now,
      createdAt = Instant.fromEpochMilliseconds(0),
      updatedAt = Instant.fromEpochMilliseconds(0),
      syncedAt = Instant.fromEpochMilliseconds(0),
      link = "link-p-bm",
      commentsLink = null,
      audioUrl = null,
      remoteId = null,
      isDateParsedCorrectly = 1L,
      contentType = 0L,
    )
    bookmarkRepository.updateBookmarkStatus(bookmarked = true, id = "p-bm")

    bookmarkRepository.updateBookmarkStatus(bookmarked = false, id = "p-bm")

    val pinnedPage =
      bookmarkRepository
        .bookmarks(sessionPostIds = listOf("p-bm"))
        .load(
          PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
        ) as PagingSource.LoadResult.Page
    assertEquals(listOf("p-bm"), pinnedPage.data.map { it.id })

    val unpinnedPage =
      bookmarkRepository
        .bookmarks(sessionPostIds = emptyList())
        .load(
          PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
        ) as PagingSource.LoadResult.Page
    assertTrue(unpinnedPage.data.isEmpty())
  }
}
