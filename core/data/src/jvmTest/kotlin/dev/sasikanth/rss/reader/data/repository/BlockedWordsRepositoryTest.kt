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
import dev.sasikanth.rss.reader.core.model.local.Post
import dev.sasikanth.rss.reader.core.model.local.PostFlag
import dev.sasikanth.rss.reader.data.database.ReaderDatabase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class BlockedWordsRepositoryTest {

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var database: ReaderDatabase
  private lateinit var blockedWordsRepository: BlockedWordsRepository
  private lateinit var postRepository: PostRepository
  private lateinit var syncRepository: SyncRepository

  @BeforeTest
  fun setup() {
    driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    database = createTestDatabase(driver)
    val repos = TestRepositories(driver = driver, database = database)
    blockedWordsRepository = repos.blockedWordsRepository
    postRepository = repos.postRepository
    syncRepository = repos.syncRepository
  }

  @AfterTest
  fun tearDown() {
    driver.close()
  }

  @Test
  fun blockedWordsRetroactiveBlock() = runTest {
    val feedId = "feed-1"
    insertFeed(feedId)

    database.postQueries.upsert(
      id = "post-1",
      sourceId = feedId,
      title = "Title post-1",
      description = "Description post-1",
      imageUrl = null,
      postDate = Instant.fromEpochMilliseconds(0),
      createdAt = Instant.fromEpochMilliseconds(0),
      updatedAt = Instant.fromEpochMilliseconds(0),
      syncedAt = Instant.fromEpochMilliseconds(0),
      link = "link-post-1",
      commentsLink = null,
      audioUrl = null,
      remoteId = null,
      isDateParsedCorrectly = 1L,
      contentType = 0L,
    )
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

    blockedWordsRepository.addWord("spam")

    val post1 = postRepository.postOrNull("post-1")!!
    val post2 = postRepository.postOrNull("post-2")!!

    assertEquals(emptySet(), post1.flags)
    assertEquals(setOf(PostFlag.Hidden), post2.flags)
  }

  @Test
  fun blockedWordsRetroactiveUnblock() = runTest {
    val feedId = "feed-1"
    insertFeed(feedId)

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

    val postBefore = postRepository.postOrNull("post-1")!!
    assertEquals(setOf(PostFlag.Hidden), postBefore.flags)

    val wordSpamId = blockedWordsRepository.words().first().first { it.content == "spam" }.id

    blockedWordsRepository.removeWord(wordSpamId)

    val postAfterOneRemoval = postRepository.postOrNull("post-1")!!
    assertEquals(setOf(PostFlag.Hidden), postAfterOneRemoval.flags)

    val wordPromoId = blockedWordsRepository.words().first().first { it.content == "promo" }.id

    blockedWordsRepository.removeWord(wordPromoId)

    val postAfterBothRemovals = postRepository.postOrNull("post-1")!!
    assertEquals(emptySet(), postAfterBothRemovals.flags)
  }

  @Test
  fun blockedWordsFeedSyncCheck() = runTest {
    val feedId = "feed-1"
    insertFeed(feedId)

    blockedWordsRepository.addWord("spam")

    val syncedPosts =
      listOf(
        Post(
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
        Post(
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

    syncRepository.upsertPosts(syncedPosts)

    val post1 = postRepository.postOrNull("post-1")!!
    val post2 = postRepository.postOrNull("post-2")!!

    assertEquals(emptySet(), post1.flags)
    assertEquals(setOf(PostFlag.Hidden), post2.flags)
  }

  private fun insertFeed(id: String) {
    database.feedQueries.upsert(
      id = id,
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
  }
}
