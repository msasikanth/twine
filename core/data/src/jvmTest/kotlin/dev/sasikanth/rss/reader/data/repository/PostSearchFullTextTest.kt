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
import app.cash.sqldelight.Query
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.SearchContentType
import dev.sasikanth.rss.reader.core.model.local.SearchDateRange
import dev.sasikanth.rss.reader.core.model.local.SearchFilters
import dev.sasikanth.rss.reader.core.model.local.SearchReadStatus
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.core.model.local.encodePostAuthors
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.model.remote.PostPayload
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
import dev.sasikanth.rss.reader.data.utils.CURRENT_SEARCH_INDEX_VERSION
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.data.utils.SEARCH_SNIPPET_HIGHLIGHT_END
import dev.sasikanth.rss.reader.data.utils.SEARCH_SNIPPET_HIGHLIGHT_START
import dev.sasikanth.rss.reader.data.utils.resolvePostContentType
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class PostSearchFullTextTest {

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var database: ReaderDatabase
  private lateinit var repository: RssRepository
  private lateinit var postContentRepository: PostContentRepository
  private lateinit var backfillCoordinator: SearchIndexBackfillCoordinator
  private var widgetUpdates = 0

  private val trackingWidgetUpdater =
    object : WidgetUpdater {
      override fun updateUnreadWidget() {
        widgetUpdates++
      }
    }

  @OptIn(ExperimentalCoroutinesApi::class)
  private val testDispatchersProvider =
    object : DispatchersProvider {
      override val main: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val io: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val default: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val databaseRead: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val databaseWrite: CoroutineDispatcher = UnconfinedTestDispatcher()
    }

  private val dateAdapter =
    object : ColumnAdapter<Instant, Long> {
      override fun decode(databaseValue: Long): Instant =
        Instant.fromEpochMilliseconds(databaseValue)

      override fun encode(value: Instant): Long = value.toEpochMilliseconds()
    }

  @BeforeTest
  fun setup() {
    driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    database = createDatabase(driver)
    val transactionRunner = TransactionRunner(database)
    val readingTimeCalculator = ReadingTimeCalculator(testDispatchersProvider)
    widgetUpdates = 0
    backfillCoordinator =
      SearchIndexBackfillCoordinator(
        postContentQueries = database.postContentQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        blockedWordsQueries = database.blockedWordsQueries,
        postQueries = database.postQueries,
        feedGroupFeedQueries = database.feedGroupFeedQueries,
        widgetUpdater = trackingWidgetUpdater,
        transactionRunner = transactionRunner,
        sqlDriver = driver,
        readingTimeCalculator = readingTimeCalculator,
        dispatchersProvider = testDispatchersProvider,
      )
    postContentRepository =
      PostContentRepository(
        postContentQueries = database.postContentQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        blockedWordsQueries = database.blockedWordsQueries,
        postQueries = database.postQueries,
        feedGroupFeedQueries = database.feedGroupFeedQueries,
        widgetUpdater = trackingWidgetUpdater,
        transactionRunner = transactionRunner,
        searchIndexBackfillCoordinator = backfillCoordinator,
        dispatcherProvider = testDispatchersProvider,
        readingTimeCalculator = readingTimeCalculator,
      )
    repository = createRepository(database, transactionRunner, readingTimeCalculator)
  }

  @Test
  fun indexesStrippedBodyAndAuthorsExcludesHtmlTagsAndUnindexedId() = runTest {
    val now = Instant.fromEpochSeconds(1_700_000_000)
    insertFeed(id = "feed-1", createdAt = now)
    insertPost(
      id = "unindexed-secret-token-id",
      sourceId = "feed-1",
      title = "Weekend Cooking Notes",
      description = "Simple kitchen ideas",
      postDate = now,
    )
    postContentRepository.upsert(
      postId = "unindexed-secret-token-id",
      feedContent = "<div class=\"hero-banner\"><p>Aged <b>camembert</b> with café bread</p></div>",
      articleContent = null,
      createdAt = now,
      authors = encodePostAuthors(listOf("Marie Curie", "Henrietta Swan")),
    )

    assertTrue(search("secret").isEmpty(), "UNINDEXED post id must not match FTS queries")
    assertTrue(search("hero").isEmpty(), "HTML class attributes must not be indexed")
    assertTrue(search("div").isEmpty(), "HTML tag names must not be indexed")

    val bodyMatches = search("camembert")
    assertEquals(listOf("unindexed-secret-token-id"), bodyMatches.map { it.id })
    val bodySnippet = bodyMatches.single().searchSnippet
    assertNotNull(bodySnippet)
    assertTrue(
      bodySnippet.contains(
        "${SEARCH_SNIPPET_HIGHLIGHT_START}camembert${SEARCH_SNIPPET_HIGHLIGHT_END}"
      ),
      "Expected highlighted body snippet, got: $bodySnippet",
    )

    val diacriticMatches = search("cafe")
    assertEquals(listOf("unindexed-secret-token-id"), diacriticMatches.map { it.id })

    val authorMatches = search("curie")
    assertEquals(listOf("unindexed-secret-token-id"), authorMatches.map { it.id })
    val authorSnippet = authorMatches.single().searchSnippet
    assertNotNull(authorSnippet)
    assertTrue(
      authorSnippet.contains(
        "${SEARCH_SNIPPET_HIGHLIGHT_START}Curie${SEARCH_SNIPPET_HIGHLIGHT_END}"
      ),
      "Expected highlighted author snippet, got: $authorSnippet",
    )

    val titleMatches = search("cooking")
    assertEquals(listOf("unindexed-secret-token-id"), titleMatches.map { it.id })
    assertNull(
      titleMatches.single().searchSnippet,
      "Title match should keep the normal description instead of replacing with a snippet",
    )
  }

  @Test
  fun supportsShortTermsPrefixMatchingAndWeightedBm25RelevanceRanking() = runTest {
    val now = Instant.fromEpochSeconds(1_700_000_000)
    insertFeed(id = "feed-1", createdAt = now)

    insertPost(
      id = "post-body-hit-newer",
      sourceId = "feed-1",
      title = "Weekly Hardware Roundup",
      description = "Phones and laptops",
      postDate = now,
    )
    postContentRepository.upsert(
      postId = "post-body-hit-newer",
      feedContent = "<p>A brief mention of AI accelerators and Go tooling in Compose apps.</p>",
      articleContent = null,
      createdAt = now,
    )

    insertPost(
      id = "post-title-hit-older",
      sourceId = "feed-1",
      title = "AI and Go in Production",
      description = "Deep dive",
      postDate = now - 24.hours,
    )
    postContentRepository.upsert(
      postId = "post-title-hit-older",
      feedContent = "<p>Production lessons learned.</p>",
      articleContent = null,
      createdAt = now - 24.hours,
    )

    val aiByRelevance = search("ai", sortOrder = SearchSortOrder.Relevance)
    assertEquals(listOf("post-title-hit-older", "post-body-hit-newer"), aiByRelevance.map { it.id })

    val aiByNewest = search("ai", sortOrder = SearchSortOrder.Newest)
    assertEquals(listOf("post-body-hit-newer", "post-title-hit-older"), aiByNewest.map { it.id })

    assertEquals(
      listOf("post-title-hit-older", "post-body-hit-newer"),
      search("go", sortOrder = SearchSortOrder.Relevance).map { it.id },
    )
    assertEquals(listOf("post-body-hit-newer"), search("compos").map { it.id })
  }

  @Test
  fun resyncPreservesPreviouslyFetchedFullArticleInSearchIndex() = runTest {
    val now = Instant.fromEpochSeconds(1_700_000_000)
    val postLink = "https://example.com/articles/resync-test"
    val feedPayload =
      FeedPayload(
        name = "Tech Blog",
        icon = "https://example.com/icon.png",
        description = "desc",
        homepageLink = "https://example.com",
        link = "https://example.com/rss",
        posts =
          flowOf(
            PostPayload(
              title = "Distributed Systems",
              link = postLink,
              description = "Short RSS summary",
              rawContent = "<p>Short RSS summary text.</p>",
              fullContent = null,
              imageUrl = null,
              audioUrl = null,
              date = now.toEpochMilliseconds(),
              commentsLink = null,
              isDateParsedCorrectly = true,
              authors = listOf("Alice Smith"),
            )
          ),
      )

    repository.upsertFeedWithPosts(feedPayload = feedPayload, updateFeed = true)
    val syncedPost = search("distributed").single()
    assertEquals(listOf(syncedPost.id), search("alice").map { it.id })

    postContentRepository.updateFullArticleContent(
      postId = syncedPost.id,
      articleContent = "<article><p>Detailed explanation of Raft quorum consensus.</p></article>",
    )
    assertEquals(listOf(syncedPost.id), search("quorum").map { it.id })

    // Re-syncing the feed without fullContent must not clobber the indexed full article body.
    val resyncPayload =
      feedPayload.copy(
        posts =
          flowOf(
            PostPayload(
              title = "Distributed Systems",
              link = postLink,
              description = "Short RSS summary",
              rawContent = "<p>Short RSS summary text.</p>",
              fullContent = null,
              imageUrl = null,
              audioUrl = null,
              date = now.toEpochMilliseconds(),
              commentsLink = null,
              isDateParsedCorrectly = true,
              authors = listOf("Alice Smith"),
            )
          )
      )
    repository.upsertFeedWithPosts(feedPayload = resyncPayload, updateFeed = true)
    assertEquals(listOf(syncedPost.id), search("quorum").map { it.id })
  }

  @Test
  fun backfillIndexesPendingRowsInBatchesAndClearArticleContentFallsBackToFeedContent() = runTest {
    val now = Instant.fromEpochSeconds(1_700_000_000)
    insertFeed(id = "feed-1", createdAt = now)

    listOf("p1" to "alpha", "p2" to "beta", "p3" to "gamma").forEachIndexed { idx, (id, token) ->
      val ts = now - idx.hours
      insertPost(
        id = id,
        sourceId = "feed-1",
        title = "Article $id",
        description = "Summary",
        postDate = ts,
      )
      database.postContentQueries.upsert(
        id = id,
        feedContent = "<p>Feed fallback $token</p>",
        feedContentLen = 25L,
        articleContent = "<p>Full article exclusive_${token}</p>",
        createdAt = ts,
        feedContentReadingTime = 1L,
        articleContentReadingTime = 2L,
        chaptersUrl = null,
        chaptersJson = null,
        authors = encodePostAuthors(listOf("Author $token")),
        searchIndexVersion = 0L,
        articleContentUnavailable = false,
      )
    }

    assertEquals(
      3L,
      database.postContentQueries
        .countPendingSearchIndex(CURRENT_SEARCH_INDEX_VERSION)
        .executeAsOne(),
    )
    assertTrue(search("exclusive_alpha").isEmpty())

    val indexed = backfillCoordinator.backfillAll(batchSize = 2L, interBatchDelayMs = 0L)
    assertEquals(3, indexed)
    assertEquals(
      0L,
      database.postContentQueries
        .countPendingSearchIndex(CURRENT_SEARCH_INDEX_VERSION)
        .executeAsOne(),
    )
    assertEquals(listOf("p1"), search("exclusive_alpha").map { it.id })
    assertEquals(listOf("p3"), search("exclusive_gamma").map { it.id })
    assertEquals(listOf("p2"), search("Author beta").map { it.id })

    // Clearing cached article content resets searchIndexVersion and falls back to feedContent.
    database.postContentQueries.clearArticleContent()
    assertEquals(
      3L,
      database.postContentQueries
        .countPendingSearchIndex(CURRENT_SEARCH_INDEX_VERSION)
        .executeAsOne(),
    )
    assertEquals(3, backfillCoordinator.backfillAll(batchSize = 2L, interBatchDelayMs = 0L))
    assertTrue(search("exclusive_alpha").isEmpty())
    assertEquals(listOf("p1"), search("fallback alpha").map { it.id })
  }

  @Test
  fun migration73To74RebuildsFtsSeedsMetadataAndBackfillsBodyAndAuthors() = runTest {
    val migDriver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    // Set up minimal version 73 tables needed by 73.sqm and search queries.
    migDriver.execute(
      null,
      """
      CREATE TABLE feed (
        id TEXT NOT NULL PRIMARY KEY,
        name TEXT NOT NULL,
        icon TEXT NOT NULL,
        description TEXT NOT NULL,
        link TEXT NOT NULL,
        homepageLink TEXT NOT NULL,
        createdAt INTEGER NOT NULL,
        pinnedAt INTEGER,
        lastCleanUpAt INTEGER,
        alwaysFetchSourceArticle INTEGER NOT NULL DEFAULT 0,
        pinnedPosition REAL NOT NULL DEFAULT 0.0,
        showFeedFavIcon INTEGER NOT NULL DEFAULT 1,
        lastUpdatedAt INTEGER,
        refreshInterval TEXT NOT NULL DEFAULT '1h',
        isDeleted INTEGER NOT NULL DEFAULT 0,
        hideFromAllFeeds INTEGER NOT NULL DEFAULT 0,
        remoteId TEXT,
        enableNotifications INTEGER NOT NULL DEFAULT 1,
        consecutiveFetchErrors INTEGER NOT NULL DEFAULT 0,
        syncError TEXT,
        coverArtUrl TEXT,
        lastFetchAttemptAt INTEGER,
        lastSuccessfulFetchAt INTEGER,
        lastFetchErrorType TEXT,
        lastFetchErrorMessage TEXT,
        isPaused INTEGER NOT NULL DEFAULT 0
      )
      """
        .trimIndent(),
      0,
    )
    migDriver.execute(
      null,
      """
      CREATE TABLE post (
        id TEXT NOT NULL,
        sourceId TEXT NOT NULL,
        title TEXT NOT NULL,
        description TEXT NOT NULL,
        imageUrl TEXT,
        postDate INTEGER NOT NULL,
        createdAt INTEGER NOT NULL,
        updatedAt INTEGER NOT NULL,
        syncedAt INTEGER NOT NULL,
        link TEXT NOT NULL,
        commentsLink TEXT DEFAULT NULL,
        flags INTEGER NOT NULL DEFAULT 0,
        remoteId TEXT,
        audioUrl TEXT,
        seedColor INTEGER,
        audioProgress INTEGER NOT NULL DEFAULT 0,
        audioDuration INTEGER NOT NULL DEFAULT 0,
        PRIMARY KEY (id, sourceId)
      )
      """
        .trimIndent(),
      0,
    )
    migDriver.execute(
      null,
      """
      CREATE TABLE blockedWord (
        id TEXT NOT NULL PRIMARY KEY,
        content TEXT NOT NULL,
        isDeleted INTEGER NOT NULL DEFAULT 0,
        updatedAt INTEGER NOT NULL DEFAULT 0
      )
      """
        .trimIndent(),
      0,
    )
    migDriver.execute(
      null,
      """
      CREATE TABLE postContent (
        id TEXT NOT NULL PRIMARY KEY,
        feedContent TEXT,
        articleContent TEXT,
        feedContentLen INTEGER,
        createdAt INTEGER NOT NULL,
        feedContentReadingTime INTEGER DEFAULT NULL,
        articleContentReadingTime INTEGER DEFAULT NULL,
        chaptersUrl TEXT,
        chaptersJson TEXT,
        authors TEXT
      )
      """
        .trimIndent(),
      0,
    )
    migDriver.execute(
      null,
      """
      CREATE VIRTUAL TABLE post_search USING FTS5(
        id, title, description, link, tokenize="trigram"
      )
      """
        .trimIndent(),
      0,
    )

    val nowMs = 1_700_000_000_000L
    migDriver.execute(
      null,
      "INSERT INTO feed(id, name, icon, description, link, homepageLink, createdAt) VALUES ('f1', 'Feed 1', '', '', 'https://example.com/rss', 'https://example.com', $nowMs)",
      0,
    )
    migDriver.execute(
      null,
      "INSERT INTO post(id, sourceId, title, description, postDate, createdAt, updatedAt, syncedAt, link) VALUES ('legacy-post', 'f1', 'Legacy AI Title', 'Old summary', $nowMs, $nowMs, $nowMs, $nowMs, 'https://example.com/legacy')",
      0,
    )
    migDriver.execute(
      null,
      """INSERT INTO postContent(id, feedContent, articleContent, feedContentLen, createdAt, authors) VALUES ('legacy-post', '<p>Legacy body zeppelin</p>', NULL, 27, $nowMs, '["Ada Lovelace"]')""",
      0,
    )

    migDriver.execute(
      null,
      """
      CREATE TABLE IF NOT EXISTS feedGroup (
        id TEXT NOT NULL PRIMARY KEY,
        name TEXT NOT NULL,
        createdAt INTEGER NOT NULL,
        updatedAt INTEGER NOT NULL,
        pinnedAt INTEGER,
        pinnedPosition REAL NOT NULL DEFAULT 0.0,
        isDeleted INTEGER NOT NULL DEFAULT 0,
        remoteId TEXT
      )
      """
        .trimIndent(),
      0,
    )
    migDriver.execute(
      null,
      """
      CREATE TABLE IF NOT EXISTS feedGroupFeed (
        feedGroupId TEXT,
        feedId TEXT,
        PRIMARY KEY (feedGroupId, feedId)
      )
      """
        .trimIndent(),
      0,
    )
    ReaderDatabase.Schema.migrate(migDriver, 73, ReaderDatabase.Schema.version)

    val migratedDb = createDatabase(migDriver)
    val tx = TransactionRunner(migratedDb)
    val calc = ReadingTimeCalculator(testDispatchersProvider)
    val migratedRepo = createRepository(migratedDb, tx, calc)
    val migratedBackfill =
      SearchIndexBackfillCoordinator(
        postContentQueries = migratedDb.postContentQueries,
        postSearchFTSQueries = migratedDb.postSearchFTSQueries,
        blockedWordsQueries = migratedDb.blockedWordsQueries,
        postQueries = migratedDb.postQueries,
        feedGroupFeedQueries = migratedDb.feedGroupFeedQueries,
        widgetUpdater = NoopWidgetUpdater,
        transactionRunner = tx,
        sqlDriver = migDriver,
        readingTimeCalculator = calc,
        dispatchersProvider = testDispatchersProvider,
      )

    // Immediately after 72->73 migration, title metadata (including 2-char "AI") is searchable.
    val immediateHits =
      (migratedRepo
          .search(searchQuery = "ai", sortOrder = SearchSortOrder.Relevance)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("legacy-post"), immediateHits.map { it.id })

    // Pending count is 1 before backfill; after backfill, body and author become searchable.
    assertEquals(
      1L,
      migratedDb.postContentQueries
        .countPendingSearchIndex(CURRENT_SEARCH_INDEX_VERSION)
        .executeAsOne(),
    )
    assertEquals(1, migratedBackfill.backfillAll(batchSize = 50L, interBatchDelayMs = 0L))

    val bodyHits =
      (migratedRepo
          .search(searchQuery = "zeppelin", sortOrder = SearchSortOrder.Relevance)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("legacy-post"), bodyHits.map { it.id })

    val authorHits =
      (migratedRepo
          .search(searchQuery = "lovelace", sortOrder = SearchSortOrder.Relevance)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("legacy-post"), authorHits.map { it.id })

    migDriver.close()
  }

  @Test
  fun filtersByReadStatusContentTypeDateRangeAndAuthorInBothFtsAndFilterOnlyModes() = runTest {
    val tz = kotlinx.datetime.TimeZone.UTC
    val now = Instant.parse("2026-12-12T12:00:00Z")
    insertFeed(id = "feed-1", createdAt = now)
    insertFeed(id = "feed-2", createdAt = now)

    insertPost(
      id = "article-today",
      sourceId = "feed-1",
      title = "Kotlin Architecture Guide",
      description = "Deep dive",
      postDate = Instant.parse("2026-12-12T08:00:00Z"),
      link = "https://example.com/kotlin-guide",
    )
    postContentRepository.upsert(
      postId = "article-today",
      feedContent = "<p>Kotlin coroutines and structured concurrency</p>",
      articleContent = null,
      createdAt = now,
      authors = encodePostAuthors(listOf("Li", "Ada Lovelace")),
    )

    insertPost(
      id = "podcast-week",
      sourceId = "feed-1",
      title = "Kotlin Podcast Episode",
      description = "Audio chat",
      postDate = Instant.parse("2026-12-08T10:00:00Z"),
      link = "https://youtube.com/watch?v=dQw4w9WgXcQ",
      audioUrl = "https://cdn.example.com/ep1.mp3",
    )
    postContentRepository.upsert(
      postId = "podcast-week",
      feedContent = "<p>Kotlin audio discussion</p>",
      articleContent = null,
      createdAt = now,
      authors = encodePostAuthors(listOf("Lisa Simpson")),
    )
    repository.updatePostReadStatus(read = true, id = "podcast-week")
    repository.updateBookmarkStatus(bookmarked = true, id = "podcast-week")

    insertPost(
      id = "video-month",
      sourceId = "feed-2",
      title = "Kotlin Conf Keynote",
      description = "Video talk",
      postDate = Instant.parse("2026-11-25T23:59:59Z"),
      link = "https://youtu.be/dQw4w9WgXcQ",
    )
    postContentRepository.upsert(
      postId = "video-month",
      feedContent = "<p>Kotlin video walkthrough</p>",
      articleContent = null,
      createdAt = now,
      authors = encodePostAuthors(listOf("Ada Lovelace")),
    )

    insertPost(
      id = "old-article",
      sourceId = "feed-1",
      title = "Kotlin Early Days",
      description = "History",
      postDate = Instant.parse("2026-10-01T12:00:00Z"),
      link = "https://example.com/kotlin-old",
    )
    postContentRepository.upsert(
      postId = "old-article",
      feedContent = "<p>Kotlin legacy overview</p>",
      articleContent = null,
      createdAt = now,
      authors = encodePostAuthors(listOf("Ada Lovelace")),
    )

    // 3-state read status (including unread session post pinning)
    assertEquals(
      listOf("podcast-week"),
      search(
          query = "kotlin",
          filters = SearchFilters(readStatus = SearchReadStatus.Read),
          now = now,
          timeZone = tz,
        )
        .map { it.id },
    )
    assertEquals(
      listOf("article-today", "video-month", "old-article"),
      search(
          query = "",
          sortOrder = SearchSortOrder.Newest,
          filters = SearchFilters(readStatus = SearchReadStatus.Unread),
          now = now,
          timeZone = tz,
        )
        .map { it.id },
    )
    assertEquals(
      listOf("article-today", "podcast-week", "video-month", "old-article"),
      search(
          query = "",
          sortOrder = SearchSortOrder.Newest,
          filters = SearchFilters(readStatus = SearchReadStatus.Unread),
          sessionPostIds = listOf("podcast-week"),
          now = now,
          timeZone = tz,
        )
        .map { it.id },
    )

    // Content type: audioUrl takes precedence over YouTube link -> Podcast
    assertEquals(
      listOf("podcast-week"),
      search(
          query = "kotlin",
          filters = SearchFilters(contentType = SearchContentType.Podcasts),
          now = now,
          timeZone = tz,
        )
        .map { it.id },
    )
    assertEquals(
      listOf("video-month"),
      search(
          query = "",
          sortOrder = SearchSortOrder.Newest,
          filters = SearchFilters(contentType = SearchContentType.Videos),
          now = now,
          timeZone = tz,
        )
        .map { it.id },
    )
    assertEquals(
      listOf("article-today", "old-article"),
      search(
          query = "",
          sortOrder = SearchSortOrder.Newest,
          filters = SearchFilters(contentType = SearchContentType.Articles),
          now = now,
          timeZone = tz,
        )
        .map { it.id },
    )

    // Date presets and exact inclusive Custom bounds
    assertEquals(
      listOf("article-today"),
      search(
          query = "",
          sortOrder = SearchSortOrder.Newest,
          filters = SearchFilters(dateRange = SearchDateRange.Today),
          now = now,
          timeZone = tz,
        )
        .map { it.id },
    )
    assertEquals(
      listOf("article-today", "podcast-week"),
      search(
          query = "",
          sortOrder = SearchSortOrder.Newest,
          filters = SearchFilters(dateRange = SearchDateRange.Last7Days),
          now = now,
          timeZone = tz,
        )
        .map { it.id },
    )
    assertEquals(
      listOf("podcast-week", "video-month"),
      search(
          query = "kotlin",
          sortOrder = SearchSortOrder.Newest,
          filters =
            SearchFilters(
              dateRange =
                SearchDateRange.Custom(startDateIso = "2026-11-25", endDateIso = "2026-12-08")
            ),
          now = now,
          timeZone = tz,
        )
        .map { it.id },
    )

    // Exact author matching: "li" must NOT match "Lisa Simpson", case-insensitive for "ada
    // lovelace"
    assertEquals(
      listOf("article-today"),
      search(
          query = "",
          sortOrder = SearchSortOrder.Newest,
          filters = SearchFilters(author = "li"),
          now = now,
          timeZone = tz,
        )
        .map { it.id },
    )
    assertEquals(
      listOf("article-today", "video-month", "old-article"),
      search(
          query = "",
          sortOrder = SearchSortOrder.Newest,
          filters = SearchFilters(author = "ADA LOVELACE"),
          now = now,
          timeZone = tz,
        )
        .map { it.id },
    )

    // Combined multi-filter FTS query
    assertEquals(
      listOf("video-month"),
      search(
          query = "kotlin",
          sourceIds = listOf("feed-2"),
          filters =
            SearchFilters(
              readStatus = SearchReadStatus.Unread,
              contentType = SearchContentType.Videos,
              dateRange = SearchDateRange.Last30Days,
              author = "Ada Lovelace",
            ),
          now = now,
          timeZone = tz,
        )
        .map { it.id },
    )

    // searchAuthors ranks by distinct post count and supports live filtering
    val allAuthors = repository.searchAuthors()
    assertEquals(listOf("Ada Lovelace", "Li", "Lisa Simpson"), allAuthors.map { it.name })
    assertEquals(listOf(3L, 1L, 1L), allAuthors.map { it.postCount })
    assertEquals(listOf("Lisa Simpson"), repository.searchAuthors("simps").map { it.name })

    // searchAuthors scopes counts to the active query and non-author filters, ignoring
    // filters.author
    val coroutinesAuthors =
      repository.searchAuthors(searchQuery = "coroutines", now = now, timeZone = tz)
    assertEquals(listOf("Ada Lovelace", "Li"), coroutinesAuthors.map { it.name })
    assertEquals(listOf(1L, 1L), coroutinesAuthors.map { it.postCount })
    for (author in coroutinesAuthors) {
      val matchingResults =
        search(
          query = "coroutines",
          filters = SearchFilters(author = author.name),
          now = now,
          timeZone = tz,
        )
      assertEquals(matchingResults.size.toLong(), author.postCount)
    }

    val scopedAuthors =
      repository.searchAuthors(
        searchQuery = "kotlin",
        sourceIds = listOf("feed-1"),
        filters = SearchFilters(dateRange = SearchDateRange.Last30Days, author = "Lisa Simpson"),
        now = now,
        timeZone = tz,
      )
    assertEquals(listOf("Ada Lovelace", "Li", "Lisa Simpson"), scopedAuthors.map { it.name })
    assertEquals(listOf(1L, 1L, 1L), scopedAuthors.map { it.postCount })

    // Deleting a feed's posts cleans up postAuthor via BEFORE DELETE trigger
    driver.execute(null, "DELETE FROM post WHERE id = 'podcast-week'", 0)
    assertEquals(listOf("Ada Lovelace", "Li"), repository.searchAuthors().map { it.name })

    // Operator-only queries must return empty results for both search and searchAuthors
    assertTrue(search("AND OR NOT").isEmpty())
    assertTrue(search("\"\"\"\"").isEmpty())
    assertTrue(repository.searchAuthors(searchQuery = "AND OR NOT").isEmpty())
    assertTrue(repository.searchAuthors(searchQuery = "\"\"\"\"").isEmpty())
  }

  @Test
  fun migration74To75SeedsContentTypeAndBackfillsPostAuthorsAndPeerTubeVideos() = runTest {
    val migDriver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    val nowMs = 1_700_000_000_000L
    migDriver.execute(
      null,
      """
      CREATE TABLE feed (
        id TEXT NOT NULL PRIMARY KEY,
        name TEXT NOT NULL,
        icon TEXT NOT NULL,
        description TEXT NOT NULL,
        link TEXT NOT NULL,
        homepageLink TEXT NOT NULL,
        createdAt INTEGER NOT NULL,
        pinnedAt INTEGER,
        lastCleanUpAt INTEGER,
        alwaysFetchSourceArticle INTEGER NOT NULL DEFAULT 0,
        pinnedPosition REAL NOT NULL DEFAULT 0.0,
        showFeedFavIcon INTEGER NOT NULL DEFAULT 1,
        lastUpdatedAt INTEGER,
        refreshInterval TEXT NOT NULL DEFAULT '1h',
        isDeleted INTEGER NOT NULL DEFAULT 0,
        hideFromAllFeeds INTEGER NOT NULL DEFAULT 0,
        remoteId TEXT,
        enableNotifications INTEGER NOT NULL DEFAULT 1,
        consecutiveFetchErrors INTEGER NOT NULL DEFAULT 0,
        syncError TEXT,
        coverArtUrl TEXT,
        lastFetchAttemptAt INTEGER,
        lastSuccessfulFetchAt INTEGER,
        lastFetchErrorType TEXT,
        lastFetchErrorMessage TEXT,
        isPaused INTEGER NOT NULL DEFAULT 0
      )
      """
        .trimIndent(),
      0,
    )
    migDriver.execute(
      null,
      """
      CREATE TABLE post (
        id TEXT NOT NULL,
        sourceId TEXT NOT NULL,
        title TEXT NOT NULL,
        description TEXT NOT NULL,
        imageUrl TEXT,
        postDate INTEGER NOT NULL,
        createdAt INTEGER NOT NULL,
        updatedAt INTEGER NOT NULL,
        syncedAt INTEGER NOT NULL,
        link TEXT NOT NULL,
        commentsLink TEXT DEFAULT NULL,
        flags INTEGER NOT NULL DEFAULT 0,
        remoteId TEXT,
        audioUrl TEXT,
        seedColor INTEGER,
        audioProgress INTEGER NOT NULL DEFAULT 0,
        audioDuration INTEGER NOT NULL DEFAULT 0,
        PRIMARY KEY (id, sourceId)
      )
      """
        .trimIndent(),
      0,
    )
    migDriver.execute(
      null,
      """
      CREATE TABLE blockedWord (
        id TEXT NOT NULL PRIMARY KEY,
        content TEXT NOT NULL,
        isDeleted INTEGER NOT NULL DEFAULT 0,
        updatedAt INTEGER NOT NULL DEFAULT 0
      )
      """
        .trimIndent(),
      0,
    )
    migDriver.execute(
      null,
      """
      CREATE TABLE postContent (
        id TEXT NOT NULL PRIMARY KEY,
        feedContent TEXT,
        articleContent TEXT,
        feedContentLen INTEGER,
        createdAt INTEGER NOT NULL,
        feedContentReadingTime INTEGER DEFAULT NULL,
        articleContentReadingTime INTEGER DEFAULT NULL,
        chaptersUrl TEXT,
        chaptersJson TEXT,
        authors TEXT,
        searchIndexVersion INTEGER NOT NULL DEFAULT 0
      )
      """
        .trimIndent(),
      0,
    )
    migDriver.execute(
      null,
      """
      CREATE VIRTUAL TABLE post_search USING FTS5(
        id UNINDEXED,
        title,
        description,
        authors,
        body,
        link,
        tokenize="unicode61 remove_diacritics 2",
        prefix='2 3'
      )
      """
        .trimIndent(),
      0,
    )
    migDriver.execute(
      null,
      "INSERT INTO feed(id, name, icon, description, link, homepageLink, createdAt) VALUES ('f1', 'Feed 1', '', '', 'https://example.com/rss', 'https://example.com', $nowMs)",
      0,
    )
    migDriver.execute(
      null,
      "INSERT INTO post(id, sourceId, title, description, postDate, createdAt, updatedAt, syncedAt, link, audioUrl) VALUES ('pod-1', 'f1', 'Pod', 'Desc', $nowMs, $nowMs, $nowMs, $nowMs, 'https://example.com/pod', 'https://cdn.example.com/1.mp3')",
      0,
    )
    migDriver.execute(
      null,
      "INSERT INTO post(id, sourceId, title, description, postDate, createdAt, updatedAt, syncedAt, link, audioUrl) VALUES ('yt-1', 'f1', 'YT', 'Desc', $nowMs, $nowMs, $nowMs, $nowMs, 'https://www.youtube.com/watch?v=dQw4w9WgXcQ', NULL)",
      0,
    )
    migDriver.execute(
      null,
      "INSERT INTO post(id, sourceId, title, description, postDate, createdAt, updatedAt, syncedAt, link, audioUrl) VALUES ('pt-1', 'f1', 'PeerTube', 'Desc', $nowMs, $nowMs, $nowMs, $nowMs, 'https://peertube.example/videos/watch/123456', NULL)",
      0,
    )
    migDriver.execute(
      null,
      """INSERT INTO postContent(id, feedContent, articleContent, feedContentLen, createdAt, authors, searchIndexVersion) VALUES ('pod-1', '<p>Audio</p>', NULL, 12, $nowMs, '["Host One"]', 1)""",
      0,
    )
    migDriver.execute(
      null,
      """INSERT INTO postContent(id, feedContent, articleContent, feedContentLen, createdAt, authors, searchIndexVersion) VALUES ('yt-1', '<p>Video</p>', NULL, 12, $nowMs, '["Creator Two"]', 1)""",
      0,
    )
    migDriver.execute(
      null,
      """INSERT INTO postContent(id, feedContent, articleContent, feedContentLen, createdAt, authors, searchIndexVersion) VALUES ('pt-1', '<p>PeerTube</p>', NULL, 15, $nowMs, '["Host One"]', 1)""",
      0,
    )
    migDriver.execute(
      null,
      "INSERT INTO post_search(id, title, description, authors, body, link) SELECT id, title, description, '', '', link FROM post",
      0,
    )

    migDriver.execute(
      null,
      """
      CREATE TABLE IF NOT EXISTS feedGroup (
        id TEXT NOT NULL PRIMARY KEY,
        name TEXT NOT NULL,
        createdAt INTEGER NOT NULL,
        updatedAt INTEGER NOT NULL,
        pinnedAt INTEGER,
        pinnedPosition REAL NOT NULL DEFAULT 0.0,
        isDeleted INTEGER NOT NULL DEFAULT 0,
        remoteId TEXT
      )
      """
        .trimIndent(),
      0,
    )
    migDriver.execute(
      null,
      """
      CREATE TABLE IF NOT EXISTS feedGroupFeed (
        feedGroupId TEXT,
        feedId TEXT,
        PRIMARY KEY (feedGroupId, feedId)
      )
      """
        .trimIndent(),
      0,
    )
    ReaderDatabase.Schema.migrate(migDriver, 74, ReaderDatabase.Schema.version)

    val migratedDb = createDatabase(migDriver)
    val tx = TransactionRunner(migratedDb)
    val calc = ReadingTimeCalculator(testDispatchersProvider)
    val migratedRepo = createRepository(migratedDb, tx, calc)
    val migratedBackfill =
      SearchIndexBackfillCoordinator(
        postContentQueries = migratedDb.postContentQueries,
        postSearchFTSQueries = migratedDb.postSearchFTSQueries,
        blockedWordsQueries = migratedDb.blockedWordsQueries,
        postQueries = migratedDb.postQueries,
        feedGroupFeedQueries = migratedDb.feedGroupFeedQueries,
        widgetUpdater = NoopWidgetUpdater,
        transactionRunner = tx,
        sqlDriver = migDriver,
        readingTimeCalculator = calc,
        dispatchersProvider = testDispatchersProvider,
      )

    // Immediately after 74->75 migration, podcasts and YouTube videos are already classified.
    val immediatePodcasts =
      (migratedRepo
          .search(
            searchQuery = "",
            sortOrder = SearchSortOrder.Newest,
            filters = SearchFilters(contentType = SearchContentType.Podcasts),
          )
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("pod-1"), immediatePodcasts.map { it.id })

    val immediateVideos =
      (migratedRepo
          .search(
            searchQuery = "",
            sortOrder = SearchSortOrder.Newest,
            filters = SearchFilters(contentType = SearchContentType.Videos),
          )
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("yt-1"), immediateVideos.map { it.id })

    // Backfill v1 -> v2 populates postAuthor AND classifies PeerTube link as Video.
    assertEquals(3, migratedBackfill.backfillAll(batchSize = 50L, interBatchDelayMs = 0L))

    val postBackfillVideos =
      (migratedRepo
          .search(
            searchQuery = "",
            sortOrder = SearchSortOrder.Newest,
            filters = SearchFilters(contentType = SearchContentType.Videos),
          )
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(setOf("yt-1", "pt-1"), postBackfillVideos.map { it.id }.toSet())

    val authors = migratedRepo.searchAuthors()
    assertEquals(listOf("Host One", "Creator Two"), authors.map { it.name })
    assertEquals(listOf(2L, 1L), authors.map { it.postCount })

    migDriver.close()
  }

  private suspend fun search(
    query: String,
    sortOrder: SearchSortOrder = SearchSortOrder.Relevance,
    sourceIds: List<String> = emptyList(),
    filters: SearchFilters = SearchFilters.DEFAULT,
    sessionPostIds: List<String> = emptyList(),
    now: Instant = Instant.fromEpochSeconds(1_700_000_000),
    timeZone: kotlinx.datetime.TimeZone = kotlinx.datetime.TimeZone.UTC,
  ): List<ResolvedPost> {
    return (repository
        .search(
          searchQuery = query,
          sortOrder = sortOrder,
          sourceIds = sourceIds,
          filters = filters,
          sessionPostIds = sessionPostIds,
          now = now,
          timeZone = timeZone,
        )
        .load(
          PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
        ) as PagingSource.LoadResult.Page)
      .data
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

  private fun createRepository(
    db: ReaderDatabase,
    transactionRunner: TransactionRunner,
    readingTimeCalculator: ReadingTimeCalculator,
  ): RssRepository {
    return RssRepository(
      transactionRunner = transactionRunner,
      sqlDriver = driver,
      feedQueries = db.feedQueries,
      postQueries = db.postQueries,
      postContentQueries = db.postContentQueries,
      postSearchFTSQueries = db.postSearchFTSQueries,
      feedGroupQueries = db.feedGroupQueries,
      feedGroupFeedQueries = db.feedGroupFeedQueries,
      sourceQueries = db.sourceQueries,
      blockedWordsQueries = db.blockedWordsQueries,
      appConfigQueries = db.appConfigQueries,
      readingHistoryQueries = db.readingHistoryQueries,
      savedSearchQueries = db.savedSearchQueries,
      postAnnotationQueries = database.postAnnotationQueries,
      readingTimeCalculator = readingTimeCalculator,
      widgetUpdater = NoopWidgetUpdater,
      dispatchersProvider = testDispatchersProvider,
      bookmarkRepository =
        BookmarkRepository(
          db.bookmarkQueries,
          db.postQueries,
          transactionRunner = transactionRunner,
          widgetUpdater = NoopWidgetUpdater,
          dispatchersProvider = testDispatchersProvider,
        ),
      readingHistoryRepository =
        ReadingHistoryRepository(db.readingHistoryQueries, testDispatchersProvider),
      feedGroupRepository =
        FeedGroupRepository(
          db.feedGroupQueries,
          db.feedGroupFeedQueries,
          transactionRunner,
          NoopWidgetUpdater,
          testDispatchersProvider,
        ),
      sourceRepository = SourceRepository(db.sourceQueries, testDispatchersProvider),
      feedRepository =
        FeedRepository(
          db.feedQueries,
          db.feedSearchFTSQueries,
          transactionRunner,
          testDispatchersProvider,
        ),
      postRepository = PostRepository(db.postQueries, testDispatchersProvider),
      syncRepository =
        SyncRepository(
          feedQueries = db.feedQueries,
          postQueries = db.postQueries,
          blockedWordsQueries = db.blockedWordsQueries,
          postSearchFTSQueries = db.postSearchFTSQueries,
          feedGroupFeedQueries = db.feedGroupFeedQueries,
          transactionRunner = transactionRunner,
          widgetUpdater = NoopWidgetUpdater,
          dispatchersProvider = testDispatchersProvider,
        ),
    )
  }

  @Test
  fun backfillDoesNotInvalidatePostOrPostContentQueriesWhenContentTypeUnchanged() = runTest {
    val now = Instant.fromEpochSeconds(1_700_000_000)
    insertFeed(id = "feed-1", createdAt = now)

    listOf("p1" to "quantum", "p2" to "nebula").forEachIndexed { idx, (id, token) ->
      val ts = now - idx.hours
      insertPost(
        id = id,
        sourceId = "feed-1",
        title = "Title $id",
        description = "Summary",
        postDate = ts,
      )
      database.postContentQueries.upsert(
        id = id,
        feedContent = "<p>Body $token</p>",
        feedContentLen = 15L,
        articleContent = null,
        createdAt = ts,
        feedContentReadingTime = 1L,
        articleContentReadingTime = null,
        chaptersUrl = null,
        chaptersJson = null,
        authors = encodePostAuthors(listOf("Author $token")),
        searchIndexVersion = 0L,
        articleContentUnavailable = false,
      )
    }

    var postInvalidations = 0
    var postContentInvalidations = 0
    val postQuery = database.postQueries.countPostsForFeed("feed-1")
    val postContentQuery = database.postContentQueries.getByPostId("p1")
    val postListener = Query.Listener { postInvalidations++ }
    val postContentListener = Query.Listener { postContentInvalidations++ }
    postQuery.addListener(postListener)
    postContentQuery.addListener(postContentListener)

    try {
      assertEquals(2, backfillCoordinator.backfillAll(batchSize = 1L, interBatchDelayMs = 0L))
    } finally {
      postQuery.removeListener(postListener)
      postContentQuery.removeListener(postContentListener)
    }

    assertEquals(0, postInvalidations)
    assertEquals(0, postContentInvalidations)
    assertEquals(listOf("p1"), search("quantum").map { it.id })
    assertEquals(listOf("p2"), search("nebula").map { it.id })
  }

  @Test
  fun migration77To78PreservesFtsRowsAndUsesIndexedRowIdUpdates() = runTest {
    val migDriver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    val nowMs = 1_700_000_000_000L

    migDriver.execute(
      null,
      """
      CREATE TABLE feed (
        id TEXT NOT NULL PRIMARY KEY,
        name TEXT NOT NULL,
        icon TEXT NOT NULL,
        description TEXT NOT NULL,
        link TEXT NOT NULL,
        homepageLink TEXT NOT NULL,
        createdAt INTEGER NOT NULL,
        pinnedAt INTEGER,
        lastCleanUpAt INTEGER,
        alwaysFetchSourceArticle INTEGER NOT NULL DEFAULT 0,
        lastUpdatedAt INTEGER,
        refreshInterval TEXT NOT NULL DEFAULT '1h',
        isDeleted INTEGER NOT NULL DEFAULT 0,
        hideFromAllFeeds INTEGER NOT NULL DEFAULT 0,
        showFeedFavIcon INTEGER NOT NULL DEFAULT 1,
        enableNotifications INTEGER NOT NULL DEFAULT 1,
        pinnedPosition REAL NOT NULL DEFAULT 0.0,
        remoteId TEXT,
        consecutiveFetchErrors INTEGER NOT NULL DEFAULT 0,
        syncError TEXT,
        coverArtUrl TEXT,
        lastFetchAttemptAt INTEGER,
        lastSuccessfulFetchAt INTEGER,
        lastFetchErrorType TEXT,
        lastFetchErrorMessage TEXT,
        isPaused INTEGER NOT NULL DEFAULT 0
      )
      """
        .trimIndent(),
      0,
    )
    migDriver.execute(
      null,
      """
      CREATE TABLE post (
        id TEXT NOT NULL,
        sourceId TEXT NOT NULL,
        title TEXT NOT NULL,
        description TEXT NOT NULL,
        imageUrl TEXT,
        postDate INTEGER NOT NULL,
        createdAt INTEGER NOT NULL,
        updatedAt INTEGER NOT NULL,
        syncedAt INTEGER NOT NULL,
        link TEXT NOT NULL,
        commentsLink TEXT DEFAULT NULL,
        flags INTEGER NOT NULL DEFAULT 0,
        remoteId TEXT,
        audioUrl TEXT,
        seedColor INTEGER,
        audioProgress INTEGER NOT NULL DEFAULT 0,
        audioDuration INTEGER NOT NULL DEFAULT 0,
        contentType INTEGER NOT NULL DEFAULT 0,
        PRIMARY KEY (id, sourceId)
      )
      """
        .trimIndent(),
      0,
    )
    migDriver.execute(
      null,
      """
      CREATE TABLE blockedWord (
        id TEXT NOT NULL PRIMARY KEY,
        content TEXT NOT NULL,
        isDeleted INTEGER NOT NULL DEFAULT 0,
        updatedAt INTEGER NOT NULL DEFAULT 0
      )
      """
        .trimIndent(),
      0,
    )
    migDriver.execute(
      null,
      """
      CREATE TABLE postContent (
        id TEXT NOT NULL PRIMARY KEY,
        feedContent TEXT,
        articleContent TEXT,
        feedContentLen INTEGER,
        createdAt INTEGER NOT NULL,
        feedContentReadingTime INTEGER DEFAULT NULL,
        articleContentReadingTime INTEGER DEFAULT NULL,
        chaptersUrl TEXT,
        chaptersJson TEXT,
        authors TEXT,
        searchIndexVersion INTEGER NOT NULL DEFAULT 0,
        articleContentUnavailable INTEGER NOT NULL DEFAULT 0
      )
      """
        .trimIndent(),
      0,
    )
    migDriver.execute(
      null,
      "CREATE INDEX post_content_search_index_pending ON postContent(createdAt DESC) WHERE searchIndexVersion < 2",
      0,
    )
    migDriver.execute(
      null,
      """
      CREATE VIRTUAL TABLE post_search USING FTS5(
        id UNINDEXED,
        title,
        description,
        authors,
        body,
        link,
        tokenize="unicode61 remove_diacritics 2",
        prefix='2 3'
      )
      """
        .trimIndent(),
      0,
    )
    migDriver.execute(
      null,
      """
      CREATE TABLE postAuthor (
        postId TEXT NOT NULL,
        name TEXT NOT NULL,
        normalizedName TEXT NOT NULL,
        PRIMARY KEY (postId, normalizedName)
      )
      """
        .trimIndent(),
      0,
    )

    migDriver.execute(
      null,
      "INSERT INTO feed(id, name, icon, description, link, homepageLink, createdAt) VALUES ('f1', 'Feed 1', '', '', 'https://example.com/1', 'https://example.com', $nowMs)",
      0,
    )
    migDriver.execute(
      null,
      "INSERT INTO feed(id, name, icon, description, link, homepageLink, createdAt) VALUES ('f2', 'Feed 2', '', '', 'https://example.com/2', 'https://example.com', $nowMs)",
      0,
    )
    migDriver.execute(
      null,
      "INSERT INTO post(id, sourceId, title, description, postDate, createdAt, updatedAt, syncedAt, link) VALUES ('indexed-1', 'f1', 'Indexed Title', 'Desc', $nowMs, $nowMs, $nowMs, $nowMs, 'https://example.com/1')",
      0,
    )
    migDriver.execute(
      null,
      "INSERT INTO post(id, sourceId, title, description, postDate, createdAt, updatedAt, syncedAt, link) VALUES ('pending-1', 'f1', 'Pending Title', 'Desc', $nowMs, $nowMs, $nowMs, $nowMs, 'https://example.com/2')",
      0,
    )
    migDriver.execute(
      null,
      """INSERT INTO postContent(id, feedContent, articleContent, feedContentLen, createdAt, authors, searchIndexVersion) VALUES ('indexed-1', '<p>Already indexed body</p>', NULL, 27, $nowMs, '["Grace Hopper"]', 2)""",
      0,
    )
    migDriver.execute(
      null,
      """INSERT INTO postContent(id, feedContent, articleContent, feedContentLen, createdAt, authors, searchIndexVersion) VALUES ('pending-1', '<p>Needs backfill stardust</p>', NULL, 30, $nowMs, '["Alan Turing"]', 0)""",
      0,
    )
    migDriver.execute(
      null,
      "INSERT INTO post_search(id, title, description, authors, body, link) VALUES ('indexed-1', 'Indexed Title', 'Desc', 'Grace Hopper', 'Already indexed body', 'https://example.com/1')",
      0,
    )
    migDriver.execute(
      null,
      "INSERT INTO post_search(id, title, description, authors, body, link) VALUES ('pending-1', 'Pending Title', 'Desc', '', '', 'https://example.com/2')",
      0,
    )

    migDriver.execute(
      null,
      """
      CREATE TABLE IF NOT EXISTS feedGroup (
        id TEXT NOT NULL PRIMARY KEY,
        name TEXT NOT NULL,
        createdAt INTEGER NOT NULL,
        updatedAt INTEGER NOT NULL,
        pinnedAt INTEGER,
        pinnedPosition REAL NOT NULL DEFAULT 0.0,
        isDeleted INTEGER NOT NULL DEFAULT 0,
        remoteId TEXT
      )
      """
        .trimIndent(),
      0,
    )
    migDriver.execute(
      null,
      """
      CREATE TABLE IF NOT EXISTS feedGroupFeed (
        feedGroupId TEXT,
        feedId TEXT,
        PRIMARY KEY (feedGroupId, feedId)
      )
      """
        .trimIndent(),
      0,
    )
    ReaderDatabase.Schema.migrate(migDriver, 77, ReaderDatabase.Schema.version)

    val migratedDb = createDatabase(migDriver)
    val tx = TransactionRunner(migratedDb)
    val calc = ReadingTimeCalculator(testDispatchersProvider)
    val migratedRepo = createRepository(migratedDb, tx, calc)
    val migratedBackfill =
      SearchIndexBackfillCoordinator(
        postContentQueries = migratedDb.postContentQueries,
        postSearchFTSQueries = migratedDb.postSearchFTSQueries,
        blockedWordsQueries = migratedDb.blockedWordsQueries,
        postQueries = migratedDb.postQueries,
        feedGroupFeedQueries = migratedDb.feedGroupFeedQueries,
        widgetUpdater = NoopWidgetUpdater,
        transactionRunner = tx,
        sqlDriver = migDriver,
        readingTimeCalculator = calc,
        dispatchersProvider = testDispatchersProvider,
      )

    // Preserved progress: only pending-1 needs backfill; indexed-1 is already searchable.
    assertEquals(
      1L,
      migratedDb.postContentQueries
        .countPendingSearchIndex(CURRENT_SEARCH_INDEX_VERSION)
        .executeAsOne(),
    )
    assertEquals(1, migratedBackfill.backfillAll(batchSize = 50L, interBatchDelayMs = 0L))

    val planLines =
      migDriver
        .executeQuery(
          identifier = null,
          sql =
            "EXPLAIN QUERY PLAN UPDATE post_search SET authors = ?, body = ? WHERE rowid = (SELECT ftsRowId FROM postSearchRow WHERE postId = ?)",
          mapper = { cursor ->
            val lines = mutableListOf<String>()
            while (cursor.next().value) {
              lines += cursor.getString(3).orEmpty()
            }
            QueryResult.Value(lines)
          },
          parameters = 3,
          binders = {
            bindString(0, "a")
            bindString(1, "b")
            bindString(2, "indexed-1")
          },
        )
        .value
    assertTrue(
      planLines.any { it.contains("postSearchRow") && it.contains("SEARCH") },
      "Expected postSearchRow index lookup in query plan: $planLines",
    )
    assertTrue(
      planLines.any { it.contains("INDEX 0:=") },
      "Expected FTS5 rowid equality lookup (INDEX 0:=) in query plan: $planLines",
    )

    // Cross-feed duplicate post.id insert + partial delete keeps FTS entry alive; final delete
    // removes it.
    migDriver.execute(
      null,
      "INSERT INTO post(id, sourceId, title, description, postDate, createdAt, updatedAt, syncedAt, link) VALUES ('pending-1', 'f2', 'Pending Title', 'Desc', $nowMs, $nowMs, $nowMs, $nowMs, 'https://example.com/2')",
      0,
    )
    migDriver.execute(null, "DELETE FROM post WHERE id = 'pending-1' AND sourceId = 'f2'", 0)
    val afterPartialDelete =
      (migratedRepo
          .search(searchQuery = "stardust", sortOrder = SearchSortOrder.Relevance)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("pending-1"), afterPartialDelete.map { it.id })

    migDriver.execute(null, "DELETE FROM post WHERE id = 'pending-1' AND sourceId = 'f1'", 0)
    val afterFinalDelete =
      (migratedRepo
          .search(searchQuery = "stardust", sortOrder = SearchSortOrder.Relevance)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertTrue(afterFinalDelete.isEmpty())

    migDriver.close()
  }

  private fun insertFeed(id: String, createdAt: Instant) {
    database.feedQueries.upsert(
      id = id,
      name = "Feed $id",
      icon = "",
      description = "",
      homepageLink = "https://example.com",
      link = "https://example.com/rss/$id",
      createdAt = createdAt,
      lastUpdatedAt = createdAt,
      showFeedFavIcon = true,
      alwaysFetchSourceArticle = false,
      enableNotifications = false,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )
  }

  @Test
  fun hiddenPostsRemainVisibleInSearchAndFilteredPosts() = runTest {
    val postDate = Instant.fromEpochMilliseconds(1_000_000L)
    insertFeed(id = "f1", createdAt = postDate)
    insertPost(
      id = "p-hidden",
      sourceId = "f1",
      title = "Hidden quantum article",
      description = "Deep dive into quantum computing",
      postDate = postDate,
    )
    database.postQueries.markPostAsBlocked(id = "p-hidden")

    val searchResults =
      database.postSearchFTSQueries
        .search(
          searchQuery = "quantum",
          isSourceIdsEmpty = true,
          sourceIds = emptyList(),
          onlyBookmarked = 0L,
          readStatus = 0L,
          sessionPostIds = emptyList(),
          contentType = -1L,
          dateAfter = null,
          dateBefore = null,
          authorNormalized = "",
          sortOrder = "relevance",
          limit = 10L,
          offset = 0L,
        )
        .executeAsList()
    assertEquals(listOf("p-hidden"), searchResults.map { it.id })

    val filtered =
      database.postSearchFTSQueries
        .filteredPosts(
          isSourceIdsEmpty = true,
          sourceIds = emptyList(),
          onlyBookmarked = 0L,
          readStatus = 0L,
          sessionPostIds = emptyList(),
          contentType = -1L,
          dateAfter = null,
          dateBefore = null,
          authorNormalized = "",
          sortOrder = "newest",
          limit = 10L,
          offset = 0L,
        )
        .executeAsList()
    assertEquals(listOf("p-hidden"), filtered.map { it.id })
  }

  @Test
  fun backfillReconcilesBodyAndAuthorContentFilters() = runTest {
    val now = Instant.fromEpochMilliseconds(1_000_000L)
    insertFeed(id = "f1", createdAt = now)
    insertPost(
      id = "p-body-match",
      sourceId = "f1",
      title = "Regular headline",
      description = "Short teaser",
      postDate = now,
    )
    database.postContentQueries.upsert(
      id = "p-body-match",
      feedContent = "<p>Hidden secretbodyphrase inside full feed text</p>",
      feedContentLen = 50L,
      articleContent = null,
      createdAt = now,
      feedContentReadingTime = 1L,
      articleContentReadingTime = null,
      chaptersUrl = null,
      chaptersJson = null,
      authors = encodePostAuthors(listOf("Target Author")),
      searchIndexVersion = 0L,
      articleContentUnavailable = false,
    )
    database.postContentQueries.markSearchIndexed(version = 0L, ids = listOf("p-body-match"))
    database.blockedWordsQueries.upsert(
      id = "00000000-0000-0000-0000-000000000099",
      content = "secretbodyphrase",
      targets = "Body",
      matchWholeWord = false,
      isGlobal = true,
      feedIds = "",
      groupIds = "",
      updatedAt = now,
    )

    val beforeFlags = repository.postOrNull("p-body-match")!!.flags
    assertEquals(emptySet(), beforeFlags)

    backfillCoordinator.backfillAll(batchSize = 10L, interBatchDelayMs = 0L)

    val afterFlags = repository.postOrNull("p-body-match")!!.flags
    assertEquals(setOf(dev.sasikanth.rss.reader.core.model.local.PostFlag.Hidden), afterFlags)
    assertEquals(1, widgetUpdates)
  }

  @Test
  fun searchRetainsExitingPostsForBookmarkedAndReadOnlyFiltersWhilePinned() = runTest {
    val now = Instant.fromEpochMilliseconds(1_700_000_000_000)
    insertFeed("feed-exit", now)
    insertPost(
      id = "p-exit-1",
      sourceId = "feed-exit",
      title = "Exit Animation Guide",
      description = "Smooth transitions",
      postDate = now,
    )
    repository.updateBookmarkStatus(bookmarked = false, id = "p-exit-1")
    repository.updatePostReadStatus(read = false, id = "p-exit-1")

    val bookmarkedWithoutPin =
      (repository
          .search(
            searchQuery = "exit",
            sortOrder = SearchSortOrder.Relevance,
            filters = SearchFilters(onlyBookmarked = true),
            sessionPostIds = emptyList(),
          )
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertTrue(bookmarkedWithoutPin.isEmpty())

    val bookmarkedWithPin =
      (repository
          .search(
            searchQuery = "exit",
            sortOrder = SearchSortOrder.Relevance,
            filters = SearchFilters(onlyBookmarked = true),
            sessionPostIds = listOf("p-exit-1"),
          )
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("p-exit-1"), bookmarkedWithPin.map { it.id })

    val readWithoutPin =
      (repository
          .search(
            searchQuery = "exit",
            sortOrder = SearchSortOrder.Relevance,
            filters = SearchFilters(readStatus = SearchReadStatus.Read),
            sessionPostIds = emptyList(),
          )
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertTrue(readWithoutPin.isEmpty())

    val readWithPin =
      (repository
          .search(
            searchQuery = "exit",
            sortOrder = SearchSortOrder.Relevance,
            filters = SearchFilters(readStatus = SearchReadStatus.Read),
            sessionPostIds = listOf("p-exit-1"),
          )
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          ) as PagingSource.LoadResult.Page)
        .data
    assertEquals(listOf("p-exit-1"), readWithPin.map { it.id })
  }

  private fun insertPost(
    id: String,
    sourceId: String,
    title: String,
    description: String,
    postDate: Instant,
    link: String = "https://example.com/article",
    audioUrl: String? = null,
  ) {
    database.postQueries.upsert(
      id = id,
      sourceId = sourceId,
      title = title,
      description = description,
      imageUrl = null,
      postDate = postDate,
      createdAt = postDate,
      updatedAt = postDate,
      syncedAt = postDate,
      link = link,
      commentsLink = null,
      audioUrl = audioUrl,
      remoteId = null,
      isDateParsedCorrectly = 1L,
      contentType = resolvePostContentType(audioUrl = audioUrl, link = link),
    )
  }
}
