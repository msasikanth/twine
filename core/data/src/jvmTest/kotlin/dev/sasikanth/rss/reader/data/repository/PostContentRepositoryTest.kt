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

import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.PostFlag
import dev.sasikanth.rss.reader.core.model.local.encodePostAuthors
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
import dev.sasikanth.rss.reader.data.sync.SearchIndexBackfillCoordinator
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class PostContentRepositoryTest {

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var database: ReaderDatabase
  private lateinit var repository: PostContentRepository
  private var widgetUpdates = 0

  private val trackingWidgetUpdater =
    object : WidgetUpdater {
      override fun updateUnreadWidget() {
        widgetUpdates++
      }
    }

  private val dateAdapter =
    object : ColumnAdapter<Instant, Long> {
      override fun decode(databaseValue: Long): Instant =
        Instant.fromEpochMilliseconds(databaseValue)

      override fun encode(value: Instant): Long = value.toEpochMilliseconds()
    }

  private val dispatchersProvider =
    object : DispatchersProvider {
      override val io: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val main: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val default: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val databaseRead: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val databaseWrite: CoroutineDispatcher = UnconfinedTestDispatcher()
    }

  @BeforeTest
  fun setup() {
    driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    database = createDatabase(driver)
    val transactionRunner = TransactionRunner(database)
    val readingTimeCalculator = ReadingTimeCalculator(dispatchersProvider)
    widgetUpdates = 0
    val blockedWordsEvaluator =
      BlockedWordsEvaluator(
        blockedWordsQueries = database.blockedWordsQueries,
        postQueries = database.postQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        feedGroupFeedQueries = database.feedGroupFeedQueries,
      )
    val backfillCoordinator =
      SearchIndexBackfillCoordinator(
        postContentQueries = database.postContentQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        blockedWordsEvaluator = blockedWordsEvaluator,
        widgetUpdater = trackingWidgetUpdater,
        transactionRunner = transactionRunner,
        sqlDriver = driver,
        readingTimeCalculator = readingTimeCalculator,
        dispatchersProvider = dispatchersProvider,
      )
    repository =
      PostContentRepository(
        postContentQueries = database.postContentQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        blockedWordsEvaluator = blockedWordsEvaluator,
        widgetUpdater = trackingWidgetUpdater,
        transactionRunner = transactionRunner,
        searchIndexBackfillCoordinator = backfillCoordinator,
        dispatcherProvider = dispatchersProvider,
        readingTimeCalculator = readingTimeCalculator,
      )
  }

  private fun createDatabase(sqlDriver: JdbcSqliteDriver): ReaderDatabase {
    return ReaderDatabase(
      driver = sqlDriver,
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
  }

  @AfterTest
  fun tearDown() {
    driver.close()
  }

  @Test
  fun markFullArticleUnavailablePersistsAcrossResyncAndResetsOnSuccessOrClear() = runTest {
    val now = Instant.fromEpochMilliseconds(1_700_000_000_000L)

    repository.upsert(
      postId = "post-1",
      feedContent = "<p>Original feed content</p>",
      articleContent = null,
      createdAt = now,
    )

    repository.markFullArticleUnavailable(
      postId = "post-1",
      feedContent = "Short fallback description",
      createdAt = now,
    )

    val marked = assertNotNull(repository.postContent("post-1").first())
    assertTrue(marked.articleContentUnavailable)
    assertEquals("<p>Original feed content</p>", marked.feedContent)
    assertNull(marked.articleContent)

    repository.upsert(
      postId = "post-1",
      feedContent = "<p>Original feed content updated</p>",
      articleContent = null,
      createdAt = now,
      articleContentUnavailable = false,
    )

    val afterResync = assertNotNull(repository.postContent("post-1").first())
    assertTrue(afterResync.articleContentUnavailable)

    repository.updateFullArticleContent("post-1", "<p>Fetched after retry</p>")
    val afterRetry = assertNotNull(repository.postContent("post-1").first())
    assertFalse(afterRetry.articleContentUnavailable)
    assertEquals("<p>Fetched after retry</p>", afterRetry.articleContent)

    repository.markFullArticleUnavailable(
      postId = "post-2",
      feedContent = "Standalone summary",
      createdAt = now,
    )
    val insertedUnavailable = assertNotNull(repository.postContent("post-2").first())
    assertTrue(insertedUnavailable.articleContentUnavailable)
    assertEquals("Standalone summary", insertedUnavailable.feedContent)

    repository.clearAllArticleContent()
    val cleared = assertNotNull(repository.postContent("post-2").first())
    assertFalse(cleared.articleContentUnavailable)
  }

  @Test
  fun invalidateFullArticleContentClearsCachedArticleAndMarksUnavailable() = runTest {
    val now = Instant.fromEpochMilliseconds(1_700_000_000_000L)

    repository.upsert(
      postId = "post-spa",
      feedContent = "<p>Original RSS description</p>",
      articleContent =
        "<html><body class=\"mat-app-background\"><app-root></app-root></body></html>",
      createdAt = now,
    )

    val before = assertNotNull(repository.postContent("post-spa").first())
    assertNotNull(before.articleContent)
    assertFalse(before.articleContentUnavailable)

    repository.invalidateFullArticleContent(
      postId = "post-spa",
      feedContent = "Fallback description",
      createdAt = now,
    )

    val after = assertNotNull(repository.postContent("post-spa").first())
    assertNull(after.articleContent)
    assertNull(after.articleContentReadingTime)
    assertTrue(after.articleContentUnavailable)
    assertEquals("<p>Original RSS description</p>", after.feedContent)
  }

  @Test
  fun updateFullArticleContentAndUpsertReconcileContentFiltersAndNotifyWidget() = runTest {
    val now = Instant.fromEpochMilliseconds(1_000_000L)
    database.feedQueries.upsert(
      id = "feed-1",
      name = "Feed",
      icon = "",
      description = "",
      homepageLink = "https://example.com",
      createdAt = now,
      link = "https://example.com/rss",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = true,
      lastUpdatedAt = now,
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )
    database.postQueries.upsert(
      id = "post-full",
      sourceId = "feed-1",
      title = "Regular title",
      description = "Short teaser",
      imageUrl = null,
      postDate = now,
      createdAt = now,
      updatedAt = now,
      syncedAt = now,
      link = "https://example.com/full",
      commentsLink = null,
      audioUrl = null,
      remoteId = null,
      isDateParsedCorrectly = 1L,
      contentType = 0L,
    )
    database.postQueries.upsert(
      id = "post-author",
      sourceId = "feed-1",
      title = "Another title",
      description = "Short teaser",
      imageUrl = null,
      postDate = now,
      createdAt = now,
      updatedAt = now,
      syncedAt = now,
      link = "https://example.com/author",
      commentsLink = null,
      audioUrl = null,
      remoteId = null,
      isDateParsedCorrectly = 1L,
      contentType = 0L,
    )
    database.blockedWordsQueries.upsert(
      id = "00000000-0000-0000-0000-000000000001",
      content = "secretfulltext",
      targets = "Body",
      matchWholeWord = false,
      isGlobal = true,
      feedIds = "",
      groupIds = "",
      updatedAt = now,
    )
    database.blockedWordsQueries.upsert(
      id = "00000000-0000-0000-0000-000000000002",
      content = "Blocked Writer",
      targets = "Author",
      matchWholeWord = true,
      isGlobal = true,
      feedIds = "",
      groupIds = "",
      updatedAt = now,
    )

    repository.updateFullArticleContent("post-full", "<p>Body contains secretfulltext here</p>")
    val fullPostFlags =
      database.postQueries.post(id = "post-full", sourceId = "feed-1").executeAsOne().flags
    assertEquals(setOf(PostFlag.Hidden), fullPostFlags)
    assertEquals(1, widgetUpdates)

    repository.upsert(
      postId = "post-author",
      feedContent = "<p>Neutral body</p>",
      articleContent = null,
      createdAt = now,
      authors = encodePostAuthors(listOf("Blocked Writer")),
    )
    val authorPostFlags =
      database.postQueries.post(id = "post-author", sourceId = "feed-1").executeAsOne().flags
    assertEquals(setOf(PostFlag.Hidden), authorPostFlags)
    assertEquals(2, widgetUpdates)
  }

  @Test
  fun readerFullArticleFetchCanSkipBlockedWordHidingAndIgnoresPageChrome() = runTest {
    val now = Instant.fromEpochMilliseconds(1_000_000L)
    database.feedQueries.upsert(
      id = "feed-1",
      name = "404 Media",
      icon = "",
      description = "",
      homepageLink = "https://404media.co",
      createdAt = now,
      link = "https://404media.co/rss",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = true,
      lastUpdatedAt = now,
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )
    database.postQueries.upsert(
      id = "post-chrome",
      sourceId = "feed-1",
      title = "The Dead Internet Is Worse Than We Could Have Ever Imagined",
      description = "New dead internet just dropped.",
      imageUrl = null,
      postDate = now,
      createdAt = now,
      updatedAt = now,
      syncedAt = now,
      link = "https://404media.co/dead-internet",
      commentsLink = null,
      audioUrl = null,
      remoteId = null,
      isDateParsedCorrectly = 1L,
      contentType = 0L,
    )
    database.postQueries.upsert(
      id = "post-open-reader",
      sourceId = "feed-1",
      title = "Neutral title",
      description = "Short teaser",
      imageUrl = null,
      postDate = now,
      createdAt = now,
      updatedAt = now,
      syncedAt = now,
      link = "https://404media.co/open-reader",
      commentsLink = null,
      audioUrl = null,
      remoteId = null,
      isDateParsedCorrectly = 1L,
      contentType = 0L,
    )
    database.blockedWordsQueries.upsert(
      id = "00000000-0000-0000-0000-000000000010",
      content = "meta",
      targets = "Title,Body",
      matchWholeWord = false,
      isGlobal = true,
      feedIds = "",
      groupIds = "",
      updatedAt = now,
    )

    val fullPageWithMetaOnlyInChrome =
      """
      <html>
        <body>
          <header><nav>Meta Tag</nav></header>
          <main>
            <article><p>New dead internet just dropped.</p></article>
            <section class="gh-readmore">
              <article class="gh-card"><h3>Meta Has Created a Circular Dead Internet</h3></article>
            </section>
          </main>
          <footer>Meta footer link</footer>
        </body>
      </html>
      """
        .trimIndent()

    // Even when reconciliation is enabled (e.g., sync-time fetch), chrome mentions must not hide
    // the post.
    repository.upsert(
      postId = "post-chrome",
      feedContent = "<p>New dead internet just dropped.</p>",
      articleContent = fullPageWithMetaOnlyInChrome,
      createdAt = now,
      reconcileBlockedWords = true,
    )
    assertEquals(
      emptySet(),
      database.postQueries.post(id = "post-chrome", sourceId = "feed-1").executeAsOne().flags,
    )
    assertEquals(0, widgetUpdates)

    // When the reader fetches full content on demand (reconcileBlockedWords = false), even a real
    // body match must not hide the post out from under the active reader session.
    repository.upsert(
      postId = "post-open-reader",
      feedContent = "<p>Short teaser</p>",
      articleContent = null,
      createdAt = now,
      reconcileBlockedWords = true,
    )
    repository.updateFullArticleContent(
      postId = "post-open-reader",
      articleContent = "<article><p>Full article mentions Meta in body text.</p></article>",
      reconcileBlockedWords = false,
    )
    assertEquals(
      emptySet(),
      database.postQueries.post(id = "post-open-reader", sourceId = "feed-1").executeAsOne().flags,
    )
    assertEquals(0, widgetUpdates)
  }

  @Test
  fun updateParsedArticleIndexRefinesSearchBodyAndReadingTimeWithoutHidingPost() = runTest {
    val now = Instant.fromEpochMilliseconds(1_000_000L)
    database.feedQueries.upsert(
      id = "feed-1",
      name = "404 Media",
      icon = "",
      description = "",
      homepageLink = "https://404media.co",
      createdAt = now,
      link = "https://404media.co/rss",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = true,
      lastUpdatedAt = now,
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )
    database.postQueries.upsert(
      id = "post-1",
      sourceId = "feed-1",
      title = "Clean Title",
      description = "Short teaser",
      imageUrl = null,
      postDate = now,
      createdAt = now,
      updatedAt = now,
      syncedAt = now,
      link = "https://404media.co/post-1",
      commentsLink = null,
      audioUrl = null,
      remoteId = null,
      isDateParsedCorrectly = 1L,
      contentType = 0L,
    )
    database.blockedWordsQueries.upsert(
      id = "00000000-0000-0000-0000-000000000011",
      content = "meta",
      targets = "Body",
      matchWholeWord = false,
      isGlobal = true,
      feedIds = "",
      groupIds = "",
      updatedAt = now,
    )

    val noisyHtml =
      "<html><body><div>" +
        List(450) { "noise" }.joinToString(" ") +
        " Meta widget</div><p>Real article paragraph</p></body></html>"
    repository.upsert(
      postId = "post-1",
      feedContent = "<p>Short teaser</p>",
      articleContent = noisyHtml,
      createdAt = now,
      reconcileBlockedWords = false,
    )
    assertEquals(3, repository.postContent("post-1").first()?.articleContentReadingTime)

    repository.updateParsedArticleIndex(
      postId = "post-1",
      markdownContent = "Real article [paragraph](https://404media.co/meta-story) only.",
    )

    assertEquals(1, repository.postContent("post-1").first()?.articleContentReadingTime)
    assertEquals(
      emptySet(),
      database.postQueries.post(id = "post-1", sourceId = "feed-1").executeAsOne().flags,
    )
    val indexedBody =
      database.postQueries
        .postRowsByIds(listOf("post-1")) { _, _, _, _, _, _, body -> body }
        .executeAsOne()
    assertEquals("Real article paragraph only.", indexedBody)

    // Clearing articleContent makes updateParsedArticleIndex a no-op so stale results are ignored.
    repository.clearAllArticleContent()
    repository.updateParsedArticleIndex(
      postId = "post-1",
      markdownContent = "Stale markdown after cache clear",
    )
    assertNull(repository.postContent("post-1").first()?.articleContentReadingTime)
  }
}
