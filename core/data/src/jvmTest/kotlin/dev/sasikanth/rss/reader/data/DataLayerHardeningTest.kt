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
package dev.sasikanth.rss.reader.data

import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.Feed as LocalFeed
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.core.model.local.HighlightContentSource
import dev.sasikanth.rss.reader.core.model.local.Post as LocalPost
import dev.sasikanth.rss.reader.core.model.local.PostFlag
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.model.remote.PostPayload
import dev.sasikanth.rss.reader.data.database.BlockedWord
import dev.sasikanth.rss.reader.data.database.Feed
import dev.sasikanth.rss.reader.data.database.FeedGroup
import dev.sasikanth.rss.reader.data.database.PooledSqliteDriver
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
import dev.sasikanth.rss.reader.data.repository.BookmarkRepository
import dev.sasikanth.rss.reader.data.repository.FeedGroupRepository
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.repository.ReadingHistoryRepository
import dev.sasikanth.rss.reader.data.repository.RssRepository
import dev.sasikanth.rss.reader.data.repository.SourceRepository
import dev.sasikanth.rss.reader.data.repository.SyncRepository
import dev.sasikanth.rss.reader.data.sync.local.HostRateLimiter
import dev.sasikanth.rss.reader.data.sync.local.LocalSyncCoordinator
import dev.sasikanth.rss.reader.data.utils.PostIdentityResolver
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.util.DispatchersProvider
import dev.sasikanth.rss.reader.util.nameBasedUuidOf
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlin.time.TestTimeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class DataLayerHardeningTest {

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var database: ReaderDatabase
  private lateinit var repository: RssRepository
  private lateinit var syncRepository: SyncRepository

  private val testDispatcher = UnconfinedTestDispatcher()
  private val dispatchersProvider =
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

  private val noopWidgetUpdater =
    object : WidgetUpdater {
      override fun updateUnreadWidget() = Unit
    }

  @BeforeTest
  fun setup() {
    driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    database = createReaderDatabase(driver)
    syncRepository =
      SyncRepository(
        feedQueries = database.feedQueries,
        postQueries = database.postQueries,
        blockedWordsQueries = database.blockedWordsQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        feedGroupFeedQueries = database.feedGroupFeedQueries,
        transactionRunner = TransactionRunner(database),
        widgetUpdater = noopWidgetUpdater,
        dispatchersProvider = dispatchersProvider,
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
        sourceQueries = database.sourceQueries,
        blockedWordsQueries = database.blockedWordsQueries,
        appConfigQueries = database.appConfigQueries,
        readingHistoryQueries = database.readingHistoryQueries,
        savedSearchQueries = database.savedSearchQueries,
        postAnnotationQueries = database.postAnnotationQueries,
        readingTimeCalculator = ReadingTimeCalculator(dispatchersProvider),
        widgetUpdater = noopWidgetUpdater,
        dispatchersProvider = dispatchersProvider,
        bookmarkRepository =
          BookmarkRepository(
            database.bookmarkQueries,
            database.postQueries,
            transactionRunner = TransactionRunner(database),
            widgetUpdater = noopWidgetUpdater,
            dispatchersProvider = dispatchersProvider,
          ),
        readingHistoryRepository =
          ReadingHistoryRepository(database.readingHistoryQueries, dispatchersProvider),
        feedGroupRepository =
          FeedGroupRepository(
            database.feedGroupQueries,
            database.feedGroupFeedQueries,
            TransactionRunner(database),
            noopWidgetUpdater,
            dispatchersProvider,
          ),
        sourceRepository = SourceRepository(database.sourceQueries, dispatchersProvider),
        feedRepository =
          FeedRepository(
            database.feedQueries,
            database.feedSearchFTSQueries,
            TransactionRunner(database),
            dispatchersProvider,
          ),
        postRepository = PostRepository(database.postQueries, dispatchersProvider),
        syncRepository = syncRepository,
      )
  }

  @AfterTest
  fun tearDown() {
    driver.close()
  }

  private fun createReaderDatabase(sqlDriver: SqlDriver): ReaderDatabase {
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

  private fun insertFeed(
    id: String,
    link: String = "https://example.com/$id.xml",
    isDeleted: Boolean = false,
    remoteId: String? = null,
    time: Instant = Instant.fromEpochMilliseconds(1_000L),
  ) {
    database.feedQueries.upsert(
      id = id,
      name = "Feed $id",
      icon = "",
      description = "",
      homepageLink = "https://example.com/$id",
      link = link,
      createdAt = time,
      lastUpdatedAt = time,
      showFeedFavIcon = true,
      alwaysFetchSourceArticle = false,
      enableNotifications = false,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )
    if (isDeleted) {
      database.feedQueries.markAsDeleted(id = id, lastUpdatedAt = time)
    }
    if (remoteId != null) {
      database.feedQueries.updateFeedRemoteId(remoteId = remoteId, lastUpdatedAt = time, id = id)
    }
  }

  private fun insertPost(
    id: String,
    sourceId: String,
    title: String = "Title $id",
    description: String = "Description $id",
    postDate: Instant = Instant.fromEpochMilliseconds(10_000L),
    flags: Set<PostFlag> = emptySet(),
    remoteId: String? = null,
    updatedAt: Instant = postDate,
    syncedAt: Instant = postDate,
  ) {
    database.postQueries.upsertFeedPost(
      id = id,
      sourceId = sourceId,
      title = title,
      description = description,
      imageUrl = null,
      audioUrl = null,
      audioDuration = 0L,
      postDate = postDate,
      createdAt = postDate,
      updatedAt = updatedAt,
      syncedAt = syncedAt,
      link = "https://example.com/posts/$id",
      commentsLink = null,
      flags = flags,
      isDateParsedCorrectly = 1L,
      remoteId = remoteId,
      contentType = 0L,
    )
  }

  private fun explainQueryPlan(sql: String): String {
    val lines = mutableListOf<String>()
    driver.executeQuery(
      identifier = null,
      sql = "EXPLAIN QUERY PLAN $sql",
      mapper = { cursor ->
        while (cursor.next().value) {
          lines += cursor.getString(3).orEmpty()
        }
        QueryResult.Unit
      },
      parameters = 0,
    )
    return lines.joinToString("\n")
  }

  @Test
  fun explainQueryPlanUsesPartialUnreadIndexAndAvoidsTempOrderBy() {
    insertFeed("f1")
    insertFeed("f2")
    repeat(100) { i ->
      val flags = if (i < 95) setOf(PostFlag.Read) else emptySet()
      insertPost(
        id = "p-$i",
        sourceId = if (i % 2 == 0) "f1" else "f2",
        postDate = Instant.fromEpochMilliseconds(100_000L - i * 1_000L),
        flags = flags,
      )
    }
    driver.execute(null, "ANALYZE;", 0)

    val allPlan =
      explainQueryPlan(
        """
        SELECT post.id, post.postDate
        FROM post
        INNER JOIN feed ON post.sourceId = feed.id
        WHERE (post.flags & 4) = 0
          AND feed.isDeleted = 0
          AND feed.hideFromAllFeeds = 0
        ORDER BY post.postDate DESC
        LIMIT 20 OFFSET 0
        """
          .trimIndent()
      )
    assertFalse(
      allPlan.contains("USE TEMP B-TREE FOR ORDER BY"),
      "Unexpected temp B-tree sort for ALL query plan:\n$allPlan",
    )

    val unreadPlan =
      explainQueryPlan(
        """
        WITH candidates AS (
          SELECT post.rowid AS postRowId, post.postDate AS postDate, post.createdAt AS createdAt, post.id AS id
          FROM post
          INNER JOIN feed ON post.sourceId = feed.id
          WHERE (post.flags & 2) = 0 AND (post.flags & 4) = 0 AND post.postDate > 0 AND post.createdAt < 999999999999
            AND feed.hideFromAllFeeds = 0 AND feed.isDeleted = 0
          UNION
          SELECT post.rowid AS postRowId, post.postDate AS postDate, post.createdAt AS createdAt, post.id AS id
          FROM unreadSessionPost usp
          CROSS JOIN post ON post.id = usp.postId
          INNER JOIN feed ON post.sourceId = feed.id
          WHERE (post.flags & 4) = 0 AND post.postDate > 0 AND post.createdAt < 999999999999
            AND feed.hideFromAllFeeds = 0 AND feed.isDeleted = 0
          UNION
          SELECT post.rowid AS postRowId, post.postDate AS postDate, post.createdAt AS createdAt, post.id AS id
          FROM post
          INNER JOIN feed ON post.sourceId = feed.id
          WHERE post.id IN ('none') AND (post.flags & 4) = 0 AND post.postDate > 0 AND post.createdAt < 999999999999
            AND feed.hideFromAllFeeds = 0 AND feed.isDeleted = 0
        ),
        paged AS (
          SELECT postRowId
          FROM candidates
          ORDER BY postDate DESC, createdAt DESC, id DESC
          LIMIT 20 OFFSET 0
        )
        SELECT post.id FROM paged INNER JOIN post ON post.rowid = paged.postRowId
        """
          .trimIndent()
      )
    assertFalse(
      unreadPlan.lines().any { it.trim() == "SCAN post" },
      "Unexpected full table scan on post in UNREAD query plan:\n$unreadPlan",
    )
    assertTrue(
      unreadPlan.contains("post_unread_unblocked_"),
      "Expected a post_unread_unblocked_* partial index in query plan:\n$unreadPlan",
    )

    val unreadDirectPlan =
      explainQueryPlan(
        """
        WITH paged AS (
          SELECT post.rowid AS postRowId
          FROM post
          INNER JOIN feed ON post.sourceId = feed.id
          WHERE (post.flags & 2) = 0 AND (post.flags & 4) = 0 AND post.postDate > 0 AND post.createdAt < 999999999999
            AND feed.hideFromAllFeeds = 0 AND feed.isDeleted = 0
          ORDER BY post.postDate DESC, post.createdAt DESC, post.id DESC
          LIMIT 20 OFFSET 0
        )
        SELECT post.id FROM paged INNER JOIN post ON post.rowid = paged.postRowId
        """
          .trimIndent()
      )
    assertFalse(
      unreadDirectPlan.lines().any { it.trim() == "SCAN post" },
      "Unexpected full table scan on post in UNREAD direct query plan:\n$unreadDirectPlan",
    )
    assertFalse(
      unreadDirectPlan.contains("COMPOUND QUERY"),
      "Unexpected COMPOUND QUERY in UNREAD direct query plan:\n$unreadDirectPlan",
    )
    assertFalse(
      unreadDirectPlan.contains("GROUP BY"),
      "Unexpected GROUP BY in UNREAD direct query plan:\n$unreadDirectPlan",
    )
    assertTrue(
      unreadDirectPlan.contains("post_unread_unblocked_date_index") ||
        unreadDirectPlan.contains("post_unread_unblocked_"),
      "Expected post_unread_unblocked_date_index in UNREAD direct query plan:\n$unreadDirectPlan",
    )
  }

  @Test
  fun deletePostContentTriggerRetainsSharedPostContentUntilLastReferenceDeleted() {
    insertFeed("f1")
    insertFeed("f2")
    insertPost(id = "shared-1", sourceId = "f1")
    insertPost(id = "shared-1", sourceId = "f2")
    database.postContentQueries.upsert(
      id = "shared-1",
      feedContent = "Shared body",
      feedContentLen = 11L,
      articleContent = null,
      createdAt = Instant.fromEpochMilliseconds(10_000L),
      feedContentReadingTime = 1L,
      articleContentReadingTime = null,
      chaptersUrl = null,
      chaptersJson = null,
      authors = null,
      searchIndexVersion = 0L,
      articleContentUnavailable = false,
    )

    driver.execute(null, "DELETE FROM post WHERE id = 'shared-1' AND sourceId = 'f1'", 0)
    assertNotNull(database.postContentQueries.getByPostId("shared-1").executeAsOneOrNull())

    driver.execute(null, "DELETE FROM post WHERE id = 'shared-1' AND sourceId = 'f2'", 0)
    assertNull(database.postContentQueries.getByPostId("shared-1").executeAsOneOrNull())
  }

  @Test
  fun postSearchDeduplicatesMultiFeedPostsAndFilteredPostsRelevanceFallsBackToDateDesc() {
    insertFeed("f1")
    insertFeed("f2")
    insertPost(
      id = "shared-search",
      sourceId = "f1",
      title = "Quantum breakthrough",
      description = "Quantum article body",
      postDate = Instant.fromEpochMilliseconds(20_000L),
    )
    insertPost(
      id = "shared-search",
      sourceId = "f2",
      title = "Quantum breakthrough",
      description = "Quantum article body",
      postDate = Instant.fromEpochMilliseconds(20_000L),
    )
    insertPost(
      id = "older-post",
      sourceId = "f1",
      title = "Older item",
      description = "Older body",
      postDate = Instant.fromEpochMilliseconds(10_000L),
    )

    val results =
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
          limit = 20L,
          offset = 0L,
        )
        .executeAsList()
    assertEquals(listOf("shared-search"), results.map { it.id })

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
          sortOrder = "relevance",
          limit = 20L,
          offset = 0L,
        )
        .executeAsList()
    assertEquals(listOf("shared-search", "shared-search", "older-post"), filtered.map { it.id })
  }

  @Test
  fun bookmarksAndAnnotationsHideSoftDeletedFeeds() {
    val now = Instant.fromEpochMilliseconds(50_000L)
    insertFeed("live", isDeleted = false, time = now)
    insertFeed("deleted", isDeleted = true, time = now)
    insertPost(id = "p-live", sourceId = "live", flags = setOf(PostFlag.Bookmarked), postDate = now)
    insertPost(
      id = "p-del",
      sourceId = "deleted",
      flags = setOf(PostFlag.Bookmarked),
      postDate = now,
    )

    assertEquals(
      1L,
      database.bookmarkQueries
        .countBookmarks(hasSessionPostIds = 0L, sessionPostIds = emptyList())
        .executeAsOne(),
    )
    assertEquals(
      listOf("p-live"),
      database.bookmarkQueries
        .bookmarks(hasSessionPostIds = 0L, sessionPostIds = emptyList(), limit = 20L, offset = 0L)
        .executeAsList()
        .map { it.id },
    )

    database.postAnnotationQueries.upsertHighlight(
      id = "h-live",
      postId = "p-live",
      exactText = "live",
      markdownQuote = "live",
      prefix = "",
      suffix = "",
      positionRatio = 0.0,
      color = HighlightColor.Amber,
      note = null,
      contentSource = HighlightContentSource.FeedContent,
      createdAt = now,
      updatedAt = now,
    )
    database.postAnnotationQueries.upsertHighlight(
      id = "h-del",
      postId = "p-del",
      exactText = "del",
      markdownQuote = "del",
      prefix = "",
      suffix = "",
      positionRatio = 0.0,
      color = HighlightColor.Amber,
      note = null,
      contentSource = HighlightContentSource.FeedContent,
      createdAt = now,
      updatedAt = now,
    )

    assertEquals(1L, database.postAnnotationQueries.countAnnotatedPosts().executeAsOne())
    assertEquals(
      listOf("p-live"),
      database.postAnnotationQueries.annotatedPosts(limit = 20L, offset = 0L).executeAsList().map {
        it.id
      },
    )
  }

  @Test
  fun largeIdLookupsChunkSafelyAboveSqliteBindLimit() =
    runTest(testDispatcher) {
      val total = 1_050
      val ids = mutableListOf<String>()
      val links = mutableListOf<String>()
      val remoteIds = mutableSetOf<String>()
      val feedRemoteIds = mutableSetOf<String>()

      insertFeed(id = "bulk-feed", remoteId = "rf-bulk")
      feedRemoteIds += "rf-bulk"
      repeat(total) { i ->
        val id = "post-$i"
        val rid = "r-$i"
        ids += id
        links += "https://example.com/posts/$id"
        remoteIds += rid
        insertPost(
          id = id,
          sourceId = "bulk-feed",
          postDate = Instant.fromEpochMilliseconds(10_000L + i),
          remoteId = rid,
        )
      }

      assertEquals(total, repository.postsByIds(ids.toSet()).size)
      assertEquals(total, repository.postsByLinks(links.toSet()).size)
      assertEquals(total, syncRepository.postsByRemoteIds(remoteIds).size)
      assertEquals(1, syncRepository.feedsByRemoteIds(feedRemoteIds).size)
    }

  @Test
  fun postIdentityResolverPreservesUniqueLinkAndDisambiguatesDuplicateOrBlankLinks() {
    val feedLink = "https://example.com/feed.xml"
    val unique =
      PostPayload(
        title = "Unique",
        link = "https://example.com/unique",
        description = "",
        rawContent = null,
        fullContent = null,
        imageUrl = null,
        date = 1_000L,
        commentsLink = null,
        isDateParsedCorrectly = true,
        guid = "g-unique",
      )
    val dupA = unique.copy(link = "https://example.com/shared", guid = "g-1")
    val dupB = unique.copy(link = "https://example.com/shared", guid = "g-2")
    val blankLink = unique.copy(link = "", guid = "g-blank")

    val ids = PostIdentityResolver.resolveIds(feedLink, listOf(unique, dupA, dupB, blankLink))
    assertEquals(nameBasedUuidOf("https://example.com/unique").toString(), ids[0])
    assertEquals(nameBasedUuidOf("https://example.com/shared").toString(), ids[1])
    assertEquals(ids[1], ids[2])
    assertEquals(nameBasedUuidOf("$feedLink#g-blank").toString(), ids[3])
    assertNotEquals(ids[0], ids[3])
  }

  @Test
  fun hostRateLimiterEnforcesMinSpacingBetweenSameHostRequests() = runTest {
    val timeSource = TestTimeSource()
    val limiter = HostRateLimiter(minSpacing = 250.milliseconds, timeSource = timeSource)

    val start = testScheduler.currentTime
    limiter.withHostPermit("https://example.com/feed1.xml") { Unit }
    timeSource += 50.milliseconds
    limiter.withHostPermit("https://example.com/feed2.xml") { Unit }
    val elapsed = testScheduler.currentTime - start
    assertTrue(elapsed >= 200L, "Expected rate-limiter delay >= 200ms, got ${elapsed}ms")
  }

  @Test
  fun shouldRefreshFeedRespectsPausedRetryAfterAndExponentialBackoff() {
    val now = Instant.fromEpochMilliseconds(10_000_000L)
    val base =
      LocalFeed(
        id = "f1",
        name = "Feed",
        icon = "",
        description = "",
        homepageLink = "https://example.com",
        createdAt = now - 5.hours,
        link = "https://example.com/feed.xml",
        pinnedAt = null,
        refreshInterval = 30.minutes,
        lastUpdatedAt = now - 5.hours,
        lastSuccessfulFetchAt = now - 5.hours,
      )

    assertTrue(LocalSyncCoordinator.shouldRefreshFeed(base, now))
    assertFalse(LocalSyncCoordinator.shouldRefreshFeed(base.copy(isPaused = true), now))
    assertFalse(
      LocalSyncCoordinator.shouldRefreshFeed(base.copy(retryAfter = now + 10.minutes), now)
    )
    assertTrue(LocalSyncCoordinator.shouldRefreshFeed(base.copy(retryAfter = now - 1.minutes), now))
    assertFalse(
      LocalSyncCoordinator.shouldRefreshFeed(
        base.copy(consecutiveFetchErrors = 2L, lastFetchAttemptAt = now - 30.minutes),
        now,
      )
    )
    assertTrue(
      LocalSyncCoordinator.shouldRefreshFeed(
        base.copy(consecutiveFetchErrors = 2L, lastFetchAttemptAt = now - 30.minutes),
        now,
        isManual = true,
      )
    )
    assertTrue(
      LocalSyncCoordinator.shouldRefreshFeed(
        base.copy(consecutiveFetchErrors = 2L, lastFetchAttemptAt = now - 3.hours),
        now,
      )
    )

    val stubFeed = base.copy(lastSuccessfulFetchAt = null, lastUpdatedAt = now)
    assertTrue(LocalSyncCoordinator.shouldRefreshFeed(stubFeed, now, isManual = false))
    assertTrue(LocalSyncCoordinator.shouldRefreshFeed(stubFeed, now, isManual = true))

    val failingStub =
      stubFeed.copy(consecutiveFetchErrors = 1L, lastFetchAttemptAt = now - 5.minutes)
    assertFalse(LocalSyncCoordinator.shouldRefreshFeed(failingStub, now, isManual = false))
    assertTrue(LocalSyncCoordinator.shouldRefreshFeed(failingStub, now, isManual = true))
  }

  @Test
  fun upsertFeedWithPostsTruncatesPreviewPreservesFullBodyAndSkipsUnchangedResync() =
    runTest(testDispatcher) {
      val longPlainText = "x".repeat(2_500)
      val payload =
        FeedPayload(
          name = "Long Feed",
          icon = "",
          description = "",
          homepageLink = "https://example.com",
          link = "https://example.com/long.xml",
          posts =
            flowOf(
              PostPayload(
                title = "Long Plain Post",
                link = "https://example.com/long-plain",
                description = longPlainText,
                rawContent = null,
                fullContent = null,
                imageUrl = null,
                date = 50_000L,
                commentsLink = null,
                isDateParsedCorrectly = true,
              )
            ),
        )

      val feedId = repository.upsertFeedWithPosts(payload, updateWidgets = false)
      val postId = nameBasedUuidOf("https://example.com/long-plain").toString()
      val storedPost = database.postQueries.post(id = postId, sourceId = feedId).executeAsOne()
      val storedContent = database.postContentQueries.getByPostId(postId).executeAsOne()

      assertEquals(PostPayload.MAX_PREVIEW_DESCRIPTION_CHARS, storedPost.description.length)
      assertEquals(longPlainText, storedContent.feedContent)

      val firstUpdatedAt = storedPost.updatedAt
      repository.upsertFeedWithPosts(
        payload.copy(
          posts =
            flowOf(
              PostPayload(
                title = "Long Plain Post",
                link = "https://example.com/long-plain",
                description = longPlainText,
                rawContent = null,
                fullContent = null,
                imageUrl = null,
                date = 50_000L,
                commentsLink = null,
                isDateParsedCorrectly = true,
              )
            )
        ),
        feedId = feedId,
        updateFeed = false,
        updateWidgets = false,
      )
      assertEquals(
        firstUpdatedAt,
        database.postQueries.post(id = postId, sourceId = feedId).executeAsOne().updatedAt,
      )
    }

  @Test
  fun updatePostsSyncedAtIfUnchangedPreservesNewerLocalEdits() =
    runTest(testDispatcher) {
      insertFeed("f1")
      val t0 = Instant.fromEpochMilliseconds(0L)
      val t1 = Instant.fromEpochMilliseconds(10_000L)
      val t2 = Instant.fromEpochMilliseconds(20_000L)
      insertPost(id = "p-same", sourceId = "f1", updatedAt = t1, syncedAt = t0)
      insertPost(id = "p-edited", sourceId = "f1", updatedAt = t2, syncedAt = t0)

      val snapshotSame =
        LocalPost(
          id = "p-same",
          sourceId = "f1",
          title = "",
          description = "",
          imageUrl = null,
          audioUrl = null,
          postDate = t1,
          createdAt = t1,
          updatedAt = t1,
          syncedAt = t0,
          link = "",
          commentsLink = null,
          flags = emptySet(),
          remoteId = null,
        )
      val snapshotEdited = snapshotSame.copy(id = "p-edited", updatedAt = t1)

      syncRepository.updatePostsSyncedAtIfUnchanged(listOf(snapshotSame, snapshotEdited))

      assertEquals(
        t1,
        database.postQueries.post(id = "p-same", sourceId = "f1").executeAsOne().syncedAt,
      )
      assertEquals(
        t0,
        database.postQueries.post(id = "p-edited", sourceId = "f1").executeAsOne().syncedAt,
      )
    }

  @Test
  fun migration82BackfillsMissingOrBlankFeedContentBeforeTrimmingDescription() {
    insertFeed("f1")
    val missingContentDesc = "m".repeat(1_500)
    val nullContentDesc = "n".repeat(1_400)
    val emptyContentDesc = "e".repeat(1_300)
    val existingContentDesc = "x".repeat(1_200)
    val now = Instant.fromEpochMilliseconds(10_000L)

    insertPost(id = "p-missing", sourceId = "f1", description = missingContentDesc, postDate = now)
    insertPost(id = "p-null", sourceId = "f1", description = nullContentDesc, postDate = now)
    insertPost(id = "p-empty", sourceId = "f1", description = emptyContentDesc, postDate = now)
    insertPost(
      id = "p-existing",
      sourceId = "f1",
      description = existingContentDesc,
      postDate = now,
    )

    database.postContentQueries.upsert(
      id = "p-null",
      feedContent = null,
      feedContentLen = 0L,
      articleContent = null,
      createdAt = now,
      feedContentReadingTime = null,
      articleContentReadingTime = null,
      chaptersUrl = null,
      chaptersJson = null,
      authors = null,
      searchIndexVersion = 0L,
      articleContentUnavailable = false,
    )
    database.postContentQueries.upsert(
      id = "p-empty",
      feedContent = "",
      feedContentLen = 0L,
      articleContent = null,
      createdAt = now,
      feedContentReadingTime = null,
      articleContentReadingTime = null,
      chaptersUrl = null,
      chaptersJson = null,
      authors = null,
      searchIndexVersion = 0L,
      articleContentUnavailable = false,
    )
    database.postContentQueries.upsert(
      id = "p-existing",
      feedContent = "<p>Keep me</p>",
      feedContentLen = 14L,
      articleContent = null,
      createdAt = now,
      feedContentReadingTime = 1L,
      articleContentReadingTime = null,
      chaptersUrl = null,
      chaptersJson = null,
      authors = null,
      searchIndexVersion = 0L,
      articleContentUnavailable = false,
    )

    driver.execute(
      null,
      "UPDATE postSearchRow SET searchIndexVersion = 2 WHERE postId IN ('p-missing', 'p-null', 'p-empty', 'p-existing');",
      0,
    )

    val migrationStatements =
      File("src/commonMain/sqldelight/migrations/82.sqm")
        .readText()
        .split(";")
        .map { it.trim() }
        .filter {
          it.startsWith("UPDATE postSearchRow") ||
            it.startsWith("INSERT INTO postContent") ||
            it.startsWith("UPDATE postContent") ||
            it.startsWith("UPDATE post SET description")
        }
    assertEquals(4, migrationStatements.size)
    migrationStatements.forEach { sql -> driver.execute(null, sql, 0) }

    assertEquals(
      1_000,
      database.postQueries.post("p-missing", "f1").executeAsOne().description.length,
    )
    assertEquals(
      missingContentDesc,
      database.postContentQueries.getByPostId("p-missing").executeAsOne().feedContent,
    )
    assertEquals(
      1_500L,
      database.postContentQueries.getByPostId("p-missing").executeAsOne().feedContentLen,
    )
    assertEquals(
      nullContentDesc,
      database.postContentQueries.getByPostId("p-null").executeAsOne().feedContent,
    )
    assertEquals(
      0L,
      database.postContentQueries.getByPostId("p-null").executeAsOne().searchIndexVersion,
    )
    assertEquals(
      emptyContentDesc,
      database.postContentQueries.getByPostId("p-empty").executeAsOne().feedContent,
    )
    assertEquals(
      0L,
      database.postContentQueries.getByPostId("p-empty").executeAsOne().searchIndexVersion,
    )
    assertEquals(
      "<p>Keep me</p>",
      database.postContentQueries.getByPostId("p-existing").executeAsOne().feedContent,
    )

    fun postSearchRowVersion(postId: String): Long? =
      driver
        .executeQuery(
          identifier = null,
          sql = "SELECT searchIndexVersion FROM postSearchRow WHERE postId = '$postId';",
          mapper = { cursor ->
            QueryResult.Value(if (cursor.next().value) cursor.getLong(0) else null)
          },
          parameters = 0,
        )
        .value
    assertEquals(0L, postSearchRowVersion("p-missing"))
    assertEquals(0L, postSearchRowVersion("p-null"))
    assertEquals(0L, postSearchRowVersion("p-empty"))
    assertEquals(2L, postSearchRowVersion("p-existing"))
  }

  @Test
  fun deleteBookmarkUpdatesTimestampsAndUnreadPostsCountDeduplicatesSessionOverlap() =
    runTest(testDispatcher) {
      val t1 = Instant.fromEpochMilliseconds(10_000L)
      val t2 = Instant.fromEpochMilliseconds(20_000L)
      insertFeed("f1")
      insertFeed("f2")
      insertPost(
        id = "p-bm",
        sourceId = "f1",
        flags = setOf(PostFlag.Bookmarked, PostFlag.Read),
        postDate = t1,
        updatedAt = t1,
      )
      database.bookmarkQueries.deleteBookmark(updatedAt = t2, id = "p-bm")
      val afterDelete = database.postQueries.post(id = "p-bm", sourceId = "f1").executeAsOne()
      assertFalse(PostFlag.Bookmarked in afterDelete.flags)
      assertEquals(t2, afterDelete.updatedAt)
      assertEquals(t2, afterDelete.bookmarkUpdatedAt)

      val t0 = Instant.fromEpochMilliseconds(5_000L)
      insertPost(id = "p-overlap", sourceId = "f1", flags = setOf(PostFlag.Read), postDate = t1)
      insertPost(id = "p-overlap", sourceId = "f2", flags = setOf(PostFlag.Read), postDate = t1)
      insertPost(id = "p-single", sourceId = "f1", flags = setOf(PostFlag.Read), postDate = t0)
      driver.execute(
        null,
        "INSERT INTO unreadSessionPost(postId) VALUES ('p-overlap'), ('p-single');",
        0,
      )
      val count =
        database.postQueries
          .unreadPostsCount(
            postsAfter = Instant.DISTANT_PAST,
            postsUpperBound = Instant.DISTANT_FUTURE,
            isSourceIdsEmpty = true,
            sourceIds = emptyList(),
            hasSessionPostIds = 1L,
            sessionPostIds = listOf("p-overlap", "p-single"),
          )
          .executeAsOne()
      // p-overlap exists in both f1 and f2 (2 rows, matching postPositionLatest/allPostsCount);
      // p-single exists in both unreadSessionPost and sessionPostIds (deduplicated to 1 row).
      assertEquals(3L, count)

      val unreadRows =
        database.postQueries
          .unreadPostsLatest(
            postsAfter = Instant.DISTANT_PAST,
            postsUpperBound = Instant.DISTANT_FUTURE,
            isSourceIdsEmpty = true,
            sourceIds = emptyList(),
            hasSessionPostIds = 1L,
            sessionPostIds = listOf("p-overlap", "p-single"),
            limit = 10L,
            offset = 0L,
          )
          .executeAsList()
      assertEquals(3, unreadRows.size)
      unreadRows.forEachIndexed { index, row ->
        val position =
          database.postQueries
            .postPositionLatest(
              isSourceIdsEmpty = true,
              sourceIds = emptyList(),
              unreadOnly = true,
              sessionPostIds = listOf("p-overlap", "p-single"),
              postsAfter = Instant.DISTANT_PAST,
              postsUpperBound = Instant.DISTANT_FUTURE,
              postDate = row.postDate,
              postCreatedAt = row.createdAt,
              postId = row.id,
            )
            .executeAsOne()
        // For identical (postDate, createdAt, id) rows, postPositionLatest yields the first slot
        // of the tie; the trailing unique row p-single must match its exact list index (2).
        if (row.id == "p-single") {
          assertEquals(index.toLong(), position)
        } else {
          assertEquals(0L, position)
        }
      }
    }

  @Test
  fun updatePostsSyncedAtIfUnchangedScopesByCompositePrimaryKey() =
    runTest(testDispatcher) {
      insertFeed("f1")
      insertFeed("f2")
      val t0 = Instant.fromEpochMilliseconds(0L)
      val t1 = Instant.fromEpochMilliseconds(10_000L)
      insertPost(id = "shared", sourceId = "f1", updatedAt = t1, syncedAt = t0)
      insertPost(id = "shared", sourceId = "f2", updatedAt = t1, syncedAt = t0)

      val snapshot =
        LocalPost(
          id = "shared",
          sourceId = "f1",
          title = "",
          description = "",
          imageUrl = null,
          audioUrl = null,
          postDate = t1,
          createdAt = t1,
          updatedAt = t1,
          syncedAt = t0,
          link = "",
          commentsLink = null,
          flags = emptySet(),
          remoteId = null,
        )
      syncRepository.updatePostsSyncedAtIfUnchanged(listOf(snapshot))
      assertEquals(
        t1,
        database.postQueries.post(id = "shared", sourceId = "f1").executeAsOne().syncedAt,
      )
      assertEquals(
        t0,
        database.postQueries.post(id = "shared", sourceId = "f2").executeAsOne().syncedAt,
      )
    }

  @Test
  fun pooledSqliteDriverEnablesWalAndForeignKeysWithinPool() {
    val dbFile = File.createTempFile("twine_pool_test_", ".db")
    try {
      val pooledDriver =
        PooledSqliteDriver(url = "jdbc:sqlite:${dbFile.absolutePath}", maxPoolSize = 2)
      try {
        pooledDriver.execute(null, "PRAGMA auto_vacuum = INCREMENTAL;", 0)
        pooledDriver.execute(null, "CREATE TABLE t(id INTEGER PRIMARY KEY);", 0)
        pooledDriver.execute(null, "PRAGMA incremental_vacuum(100);", 0)
        val journalMode =
          pooledDriver
            .executeQuery(
              identifier = null,
              sql = "PRAGMA journal_mode;",
              mapper = { cursor ->
                QueryResult.Value(if (cursor.next().value) cursor.getString(0) else null)
              },
              parameters = 0,
            )
            .value
        val foreignKeys =
          pooledDriver
            .executeQuery(
              identifier = null,
              sql = "PRAGMA foreign_keys;",
              mapper = { cursor ->
                QueryResult.Value(if (cursor.next().value) cursor.getLong(0) else null)
              },
              parameters = 0,
            )
            .value
        val autoVacuum =
          pooledDriver
            .executeQuery(
              identifier = null,
              sql = "PRAGMA auto_vacuum;",
              mapper = { cursor ->
                QueryResult.Value(if (cursor.next().value) cursor.getLong(0) else null)
              },
              parameters = 0,
            )
            .value
        assertEquals("wal", journalMode?.lowercase())
        assertEquals(1L, foreignKeys)
        assertEquals(2L, autoVacuum)
      } finally {
        pooledDriver.close()
      }
    } finally {
      dbFile.delete()
      File("${dbFile.absolutePath}-wal").delete()
      File("${dbFile.absolutePath}-shm").delete()
    }
  }

  @Test
  fun pagedCteQueriesScanPagedFirstWithoutAutomaticIndex() {
    val time = Instant.fromEpochMilliseconds(1_700_000_000_000L)
    database.feedQueries.upsert(
      id = "f1",
      name = "Feed",
      icon = "",
      description = "",
      homepageLink = "https://example.com",
      link = "https://example.com/rss",
      createdAt = time,
      lastUpdatedAt = time,
      showFeedFavIcon = true,
      alwaysFetchSourceArticle = false,
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )
    database.postQueries.upsertFeedPost(
      id = "p1",
      sourceId = "f1",
      title = "Post 1",
      description = "Desc",
      imageUrl = null,
      audioUrl = null,
      audioDuration = 0L,
      postDate = Instant.fromEpochMilliseconds(1_700_000_000_000L),
      createdAt = Instant.fromEpochMilliseconds(1_700_000_000_000L),
      updatedAt = Instant.fromEpochMilliseconds(1_700_000_000_000L),
      syncedAt = Instant.fromEpochMilliseconds(1_700_000_000_000L),
      link = "https://example.com/1",
      commentsLink = null,
      flags = emptySet(),
      isDateParsedCorrectly = 1L,
      remoteId = "1",
      contentType = 0L,
    )
    driver.execute(null, "ANALYZE;", 0)

    val queries =
      listOf(
        """
        WITH paged AS (
          SELECT post.rowid AS postRowId
          FROM post
          INNER JOIN feed ON post.sourceId = feed.id
          WHERE (post.flags & 2) = 0 AND (post.flags & 4) = 0 AND feed.isDeleted = 0
          ORDER BY post.postDate DESC, post.createdAt DESC, post.id DESC
          LIMIT 20 OFFSET 0
        )
        SELECT post.id
        FROM paged
        CROSS JOIN post ON post.rowid = paged.postRowId
        CROSS JOIN feed ON post.sourceId = feed.id
        LEFT JOIN postContent pc ON post.id = pc.id
        ORDER BY post.postDate DESC, post.createdAt DESC, post.id DESC
        """
          .trimIndent(),
        """
        WITH paged AS (
          SELECT post.rowid AS postRowId
          FROM post
          INNER JOIN feed ON post.sourceId = feed.id
          WHERE (post.flags & 4) = 0 AND feed.isDeleted = 0
          ORDER BY post.postDate DESC, post.createdAt DESC, post.id DESC
          LIMIT 20 OFFSET 0
        )
        SELECT post.id
        FROM paged
        CROSS JOIN post ON post.rowid = paged.postRowId
        CROSS JOIN feed ON post.sourceId = feed.id
        LEFT JOIN postContent pc ON post.id = pc.id
        ORDER BY post.postDate DESC, post.createdAt DESC, post.id DESC
        """
          .trimIndent(),
      )

    queries.forEach { sql ->
      val plan = mutableListOf<Pair<Long, String>>()
      driver.executeQuery(
        identifier = null,
        sql = "EXPLAIN QUERY PLAN $sql",
        mapper = { cursor ->
          while (cursor.next().value) {
            plan += (cursor.getLong(1) ?: -1L) to cursor.getString(3).orEmpty()
          }
          QueryResult.Unit
        },
        parameters = 0,
      )
      assertTrue(
        plan.none { it.second.contains("AUTOMATIC", ignoreCase = true) },
        "Unexpected automatic index in query plan: $plan",
      )
      val outerSteps =
        plan
          .filter { (parent, detail) ->
            parent == 0L && (detail.startsWith("SCAN ") || detail.startsWith("SEARCH "))
          }
          .map { it.second }
      assertTrue(
        outerSteps.firstOrNull()?.contains("paged") == true,
        "Expected outer loop to start with paged, got: $plan",
      )
    }
  }
}
