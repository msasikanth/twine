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
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.core.model.local.encodePostAuthors
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.model.remote.PostPayload
import dev.sasikanth.rss.reader.data.database.BlockedWord
import dev.sasikanth.rss.reader.data.database.Feed
import dev.sasikanth.rss.reader.data.database.FeedGroup
import dev.sasikanth.rss.reader.data.database.Post
import dev.sasikanth.rss.reader.data.database.PostContent
import dev.sasikanth.rss.reader.data.database.ReaderDatabase
import dev.sasikanth.rss.reader.data.database.ReadingHistory
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.data.database.User
import dev.sasikanth.rss.reader.data.database.adapter.PostFlagsAdapter
import dev.sasikanth.rss.reader.data.sync.SearchIndexBackfillCoordinator
import dev.sasikanth.rss.reader.data.utils.CURRENT_SEARCH_INDEX_VERSION
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.data.utils.SEARCH_SNIPPET_HIGHLIGHT_END
import dev.sasikanth.rss.reader.data.utils.SEARCH_SNIPPET_HIGHLIGHT_START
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
    backfillCoordinator =
      SearchIndexBackfillCoordinator(
        postContentQueries = database.postContentQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        transactionRunner = transactionRunner,
        sqlDriver = driver,
        readingTimeCalculator = readingTimeCalculator,
        dispatchersProvider = testDispatchersProvider,
      )
    postContentRepository =
      PostContentRepository(
        postContentQueries = database.postContentQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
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

    ReaderDatabase.Schema.migrate(migDriver, 73, 74)

    val migratedDb = createDatabase(migDriver)
    val tx = TransactionRunner(migratedDb)
    val calc = ReadingTimeCalculator(testDispatchersProvider)
    val migratedRepo = createRepository(migratedDb, tx, calc)
    val migratedBackfill =
      SearchIndexBackfillCoordinator(
        postContentQueries = migratedDb.postContentQueries,
        postSearchFTSQueries = migratedDb.postSearchFTSQueries,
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

  private suspend fun search(
    query: String,
    sortOrder: SearchSortOrder = SearchSortOrder.Relevance,
  ): List<ResolvedPost> {
    return (repository
        .search(searchQuery = query, sortOrder = sortOrder)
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
        ),
      feedAdapter =
        Feed.Adapter(
          createdAtAdapter = dateAdapter,
          pinnedAtAdapter = dateAdapter,
          lastCleanUpAtAdapter = dateAdapter,
          lastUpdatedAtAdapter = dateAdapter,
          lastFetchAttemptAtAdapter = dateAdapter,
          lastSuccessfulFetchAtAdapter = dateAdapter,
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
    )
  }

  private fun createRepository(
    db: ReaderDatabase,
    transactionRunner: TransactionRunner,
    readingTimeCalculator: ReadingTimeCalculator,
  ): RssRepository {
    return RssRepository(
      transactionRunner = transactionRunner,
      feedQueries = db.feedQueries,
      postQueries = db.postQueries,
      postContentQueries = db.postContentQueries,
      postSearchFTSQueries = db.postSearchFTSQueries,
      feedGroupQueries = db.feedGroupQueries,
      feedGroupFeedQueries = db.feedGroupFeedQueries,
      blockedWordsQueries = db.blockedWordsQueries,
      appConfigQueries = db.appConfigQueries,
      readingHistoryQueries = db.readingHistoryQueries,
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
          transactionRunner = transactionRunner,
          widgetUpdater = NoopWidgetUpdater,
          dispatchersProvider = testDispatchersProvider,
        ),
    )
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

  private fun insertPost(
    id: String,
    sourceId: String,
    title: String,
    description: String,
    postDate: Instant,
    link: String = "https://example.com/article",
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
      audioUrl = null,
      remoteId = null,
      isDateParsedCorrectly = 1L,
    )
  }
}
