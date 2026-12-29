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
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.data.database.ReaderDatabase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest

class PostSearchQueryTest {

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var database: ReaderDatabase
  private lateinit var postRepository: PostRepository
  private lateinit var bookmarkRepository: BookmarkRepository

  @BeforeTest
  fun setup() {
    driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    database = createTestDatabase(driver)
    val repos = TestRepositories(driver = driver, database = database)
    postRepository = repos.postRepository
    bookmarkRepository = repos.bookmarkRepository
  }

  @AfterTest
  fun tearDown() {
    driver.close()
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
      (postRepository
          .search(searchQuery = "kotlin compose", sortOrder = SearchSortOrder.Newest)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("post-non-adjacent", "post-exact-phrase"), multiWordResults.map { it.id })

    val quotedPhraseResults =
      (postRepository
          .search(searchQuery = "\"kotlin compose\"", sortOrder = SearchSortOrder.Newest)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("post-exact-phrase"), quotedPhraseResults.map { it.id })

    val orOperatorResults =
      (postRepository
          .search(searchQuery = "coroutines OR beginners", sortOrder = SearchSortOrder.Newest)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("post-exact-phrase", "post-single-word"), orOperatorResults.map { it.id })

    val notOperatorResults =
      (postRepository
          .search(searchQuery = "kotlin NOT compose", sortOrder = SearchSortOrder.Newest)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("post-single-word"), notOperatorResults.map { it.id })

    val specialCharsSafeResults =
      (postRepository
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
      (postRepository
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

    bookmarkRepository.updateBookmarkStatus(bookmarked = true, id = "f1-unread-bookmarked")
    bookmarkRepository.updateBookmarkStatus(bookmarked = true, id = "f1-read-bookmarked")
    database.postQueries.updateReadStatus(
      read = 1L,
      updatedAt = Instant.fromEpochMilliseconds(0),
      id = "f1-read-bookmarked",
    )
    database.postQueries.markPostAsBlocked(id = "f1-hidden")

    val bookmarkedNewest =
      (postRepository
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
      (postRepository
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
      (postRepository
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
      (postRepository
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
      (postRepository
          .search(searchQuery = "AND OR NOT", sortOrder = SearchSortOrder.Newest)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertTrue(operatorOnly.isEmpty())

    val quotesOnly =
      (postRepository
          .search(searchQuery = "\"\"\"\"", sortOrder = SearchSortOrder.Newest)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertTrue(quotesOnly.isEmpty())
  }

  private fun insertFeed(id: String, name: String, createdAt: Instant) {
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

  private fun insertPost(id: String, sourceId: String, postDate: Instant) {
    insertPostWithText(
      id = id,
      sourceId = sourceId,
      title = "Title $id",
      description = "Description $id",
      postDate = postDate,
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
