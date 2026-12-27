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

package dev.sasikanth.rss.reader.data.sync.miniflux

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.AppPlatform
import dev.sasikanth.rss.reader.core.model.local.ServiceType
import dev.sasikanth.rss.reader.core.model.local.User
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.model.remote.miniflux.MinifluxCategory
import dev.sasikanth.rss.reader.core.model.remote.miniflux.MinifluxEntriesPayload
import dev.sasikanth.rss.reader.core.model.remote.miniflux.MinifluxEntry
import dev.sasikanth.rss.reader.core.model.remote.miniflux.MinifluxFeed
import dev.sasikanth.rss.reader.core.network.FullArticleFetcher
import dev.sasikanth.rss.reader.core.network.miniflux.MinifluxSource
import dev.sasikanth.rss.reader.core.network.parser.common.ArticleHtmlParser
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
import dev.sasikanth.rss.reader.data.database.User as DbUser
import dev.sasikanth.rss.reader.data.database.adapter.PostFlagsAdapter
import dev.sasikanth.rss.reader.data.refreshpolicy.RefreshPolicy
import dev.sasikanth.rss.reader.data.repository.BookmarkRepository
import dev.sasikanth.rss.reader.data.repository.FeedGroupRepository
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.NoopWidgetUpdater
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.repository.ReadingHistoryRepository
import dev.sasikanth.rss.reader.data.repository.RssRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.SourceRepository
import dev.sasikanth.rss.reader.data.repository.SyncRepository
import dev.sasikanth.rss.reader.data.repository.UserRepository
import dev.sasikanth.rss.reader.data.security.SecureStorage
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.resources.Resources
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

@OptIn(ExperimentalCoroutinesApi::class)
class MinifluxSyncCoordinatorTest {

  private class InMemoryPreferencesDataStore(initial: Preferences = emptyPreferences()) :
    DataStore<Preferences> {
    private val state = MutableStateFlow(initial)
    override val data: Flow<Preferences> = state

    override suspend fun updateData(
      transform: suspend (t: Preferences) -> Preferences
    ): Preferences = state.updateAndGet { current -> transform(current) }
  }

  private class NoopSecureStorage : SecureStorage {
    private val store = mutableMapOf<String, String>()

    override suspend fun get(key: String): String? = store[key]

    override suspend fun put(key: String, value: String) {
      store[key] = value
    }

    override suspend fun delete(key: String) {
      store.remove(key)
    }
  }

  private class FakeMinifluxServer {
    private val json = Json { encodeDefaults = true }
    val categories = mutableListOf(MinifluxCategory(id = 1L, title = "Tech"))
    val feeds = mutableListOf<MinifluxFeed>()
    val entries = mutableListOf<MinifluxEntry>()
    val recordedRequests = mutableListOf<Pair<HttpMethod, String>>()
    val externalArticleRequests = mutableListOf<String>()

    fun handle(method: HttpMethod, url: String, body: String?): Pair<HttpStatusCode, String> {
      recordedRequests += method to url
      if (!url.startsWith("https://miniflux.example.com")) {
        externalArticleRequests += url
        return HttpStatusCode.OK to
          "<html><body><article><p>Fetched full article content for $url</p></article></body></html>"
      }

      val path = url.substringBefore('?')
      val queryParams =
        url
          .substringAfter('?', "")
          .split('&')
          .filter { it.isNotBlank() }
          .associate {
            val parts = it.split('=', limit = 2)
            parts[0] to parts.getOrElse(1) { "" }
          }

      return when {
        method == HttpMethod.Get && path.endsWith("/v1/feeds") -> {
          HttpStatusCode.OK to
            json.encodeToString(ListSerializer(MinifluxFeed.serializer()), feeds.toList())
        }
        method == HttpMethod.Get && path.endsWith("/v1/categories") -> {
          HttpStatusCode.OK to
            json.encodeToString(ListSerializer(MinifluxCategory.serializer()), categories.toList())
        }
        method == HttpMethod.Get &&
          (path.endsWith("/v1/entries") ||
            path.contains("/v1/feeds/") && path.endsWith("/entries")) -> {
          val feedIdFilter =
            if (path.contains("/v1/feeds/")) {
              path.substringAfter("/v1/feeds/").substringBefore("/entries").toLongOrNull()
            } else {
              null
            }
          val limit = queryParams["limit"]?.toIntOrNull() ?: 100
          val beforeEntryId = queryParams["before_entry_id"]?.toLongOrNull()
          val afterEntryId = queryParams["after_entry_id"]?.toLongOrNull()
          val after = queryParams["after"]?.toLongOrNull()
          val changedAfter = queryParams["changed_after"]?.toLongOrNull()
          val status = queryParams["status"]
          val starred = queryParams["starred"]?.toBooleanStrictOrNull()
          val direction = queryParams["direction"] ?: "desc"

          var filtered = entries.toList()
          if (feedIdFilter != null) {
            filtered = filtered.filter { it.feedId == feedIdFilter }
          }
          if (status != null) {
            filtered = filtered.filter { it.status == status }
          }
          if (starred != null) {
            filtered = filtered.filter { it.starred == starred }
          }
          if (after != null) {
            filtered = filtered.filter { Instant.parse(it.publishedAt).epochSeconds > after }
          }
          if (changedAfter != null) {
            filtered = emptyList()
          }
          if (beforeEntryId != null) {
            filtered = filtered.filter { it.id < beforeEntryId }
          }
          if (afterEntryId != null) {
            filtered = filtered.filter { it.id > afterEntryId }
          }
          val total = filtered.size
          filtered =
            if (direction == "asc") {
              filtered.sortedBy { it.id }
            } else {
              filtered.sortedByDescending { it.id }
            }
          filtered = filtered.take(limit)

          HttpStatusCode.OK to
            json.encodeToString(
              MinifluxEntriesPayload.serializer(),
              MinifluxEntriesPayload(total = total, entries = filtered),
            )
        }
        else -> HttpStatusCode.NotFound to """{"error_message":"Unhandled: $method $url"}"""
      }
    }
  }

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var database: ReaderDatabase
  private lateinit var rssRepository: RssRepository
  private lateinit var settingsRepository: SettingsRepository
  private lateinit var refreshPolicy: RefreshPolicy
  private lateinit var dataStore: InMemoryPreferencesDataStore
  private lateinit var server: FakeMinifluxServer
  private lateinit var coordinator: MinifluxSyncCoordinator

  private val dispatchersProvider =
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
        userAdapter = DbUser.Adapter(serviceTypeAdapter = EnumColumnAdapter()),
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

    val readingTimeCalculator = ReadingTimeCalculator(dispatchersProvider)
    rssRepository =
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
        readingTimeCalculator = readingTimeCalculator,
        widgetUpdater = NoopWidgetUpdater,
        dispatchersProvider = dispatchersProvider,
        bookmarkRepository =
          BookmarkRepository(
            database.bookmarkQueries,
            database.postQueries,
            TransactionRunner(database),
            NoopWidgetUpdater,
            dispatchersProvider,
          ),
        readingHistoryRepository =
          ReadingHistoryRepository(database.readingHistoryQueries, dispatchersProvider),
        feedGroupRepository =
          FeedGroupRepository(
            database.feedGroupQueries,
            database.feedGroupFeedQueries,
            TransactionRunner(database),
            NoopWidgetUpdater,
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
        syncRepository =
          SyncRepository(
            feedQueries = database.feedQueries,
            postQueries = database.postQueries,
            blockedWordsQueries = database.blockedWordsQueries,
            postSearchFTSQueries = database.postSearchFTSQueries,
            feedGroupFeedQueries = database.feedGroupFeedQueries,
            transactionRunner = TransactionRunner(database),
            widgetUpdater = NoopWidgetUpdater,
            dispatchersProvider = dispatchersProvider,
          ),
      )

    val appInfo =
      AppInfo(
        versionCode = 1,
        versionName = "1.0.0",
        isDebugBuild = true,
        isFoss = false,
        isGoogleDriveSupported = false,
        cachePath = { "" },
        platform = AppPlatform.Desktop,
      )
    dataStore = InMemoryPreferencesDataStore()
    settingsRepository = SettingsRepository(dataStore = dataStore, appInfo = appInfo)
    refreshPolicy = RefreshPolicy(dataStore = dataStore)
    server = FakeMinifluxServer()

    val userProvider: suspend () -> User? = {
      User(
        id = "1",
        name = "alice",
        email = "",
        avatarUrl = null,
        token = "api-key",
        refreshToken = "",
        serverUrl = "https://miniflux.example.com",
        lastSyncStatus = "IDLE",
        serviceType = ServiceType.MINIFLUX,
      )
    }

    val httpClient =
      HttpClient(MockEngine) {
        install(Resources)
        engine {
          dispatcher = dispatchersProvider.io
          addHandler { request ->
            val bodyText = (request.body as? TextContent)?.text
            val (status, content) = server.handle(request.method, request.url.toString(), bodyText)
            respond(
              content = content,
              status = status,
              headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
          }
        }
      }

    val minifluxSource =
      MinifluxSource(
        appHttpClient = httpClient,
        user = userProvider,
        dispatchersProvider = dispatchersProvider,
      )
    val fullArticleFetcher =
      FullArticleFetcher(
        user = userProvider,
        httpClient = httpClient,
        minifluxSource = minifluxSource,
        dispatchersProvider = dispatchersProvider,
      )
    val userRepository =
      UserRepository(
        userQueries = database.userQueries,
        secureStorage = NoopSecureStorage(),
        dispatchersProvider = dispatchersProvider,
      )

    coordinator =
      MinifluxSyncCoordinator(
        minifluxSource = minifluxSource,
        rssRepository = rssRepository,
        dispatchersProvider = dispatchersProvider,
        articleHtmlParser = ArticleHtmlParser(),
        refreshPolicy = refreshPolicy,
        settingsRepository = settingsRepository,
        userRepository = userRepository,
        fullArticleFetcher = fullArticleFetcher,
        widgetUpdater = NoopWidgetUpdater,
      )
  }

  @AfterTest
  fun tearDown() {
    driver.close()
  }

  @Test
  fun initialSyncUsesGlobalCursorPaginationSkipsFullContentAndAppliesStatusesInline() = runTest {
    settingsRepository.toggleDownloadFullContent(true)
    val category = MinifluxCategory(id = 1L, title = "Tech")
    server.feeds +=
      MinifluxFeed(
        id = 10L,
        title = "Feed One",
        siteUrl = "https://one.example.com",
        feedUrl = "https://one.example.com/rss",
        category = category,
      )
    server.feeds +=
      MinifluxFeed(
        id = 20L,
        title = "Feed Two",
        siteUrl = "https://two.example.com",
        feedUrl = "https://two.example.com/rss",
        category = category,
      )

    for (id in 1..250) {
      server.entries +=
        MinifluxEntry(
          id = id.toLong(),
          feedId = if (id % 2 == 0) 10L else 20L,
          status = if (id % 3 == 0) "read" else "unread",
          title = "Entry $id",
          url = "https://example.com/entry/$id",
          author = "Author",
          content = "<p>Body $id</p>",
          publishedAt = "2026-12-20T10:00:00Z",
          starred = id == 10 || id == 240,
          commentsUrl = null,
        )
    }

    assertTrue(coordinator.pull())

    // No per-feed /v1/feeds/{id}/entries calls on initial sync
    assertTrue(
      server.recordedRequests.none {
        it.second.contains("/feeds/") && it.second.contains("/entries")
      }
    )
    // No redundant starred/unread status passes on fresh initial sync
    assertTrue(server.recordedRequests.none { it.second.contains("starred=true") })
    assertTrue(server.recordedRequests.none { it.second.contains("status=unread") })
    // No external full-article downloads during historical backfill
    assertEquals(emptyList(), server.externalArticleRequests)

    // Verify 2 global cursor pages (200 + 50)
    val entryRequests =
      server.recordedRequests.map { it.second }.filter { it.contains("/v1/entries") }
    assertEquals(2, entryRequests.size)
    assertTrue(entryRequests[0].contains("order=id"))
    assertTrue(entryRequests[0].contains("direction=desc"))
    assertTrue(entryRequests[0].contains("limit=200"))
    assertTrue(entryRequests[1].contains("before_entry_id=51"))

    val posts = rssRepository.postsWithRemoteIdPaged(limit = 500L, offset = 0L)
    assertEquals(250, posts.size)
    assertEquals(posts.count { it.read }, (1..250).count { it % 3 == 0 })
    assertEquals(setOf("10", "240"), posts.filter { it.bookmarked }.map { it.remoteId }.toSet())
    assertNotNull(refreshPolicy.fetchLastFullStatusSyncAt())
  }

  @Test
  fun interruptedInitialSyncResumesWithLatestAndEarliestRemoteIds() = runTest {
    val category = MinifluxCategory(id = 1L, title = "Tech")
    server.feeds +=
      MinifluxFeed(
        id = 10L,
        title = "Feed One",
        siteUrl = "https://one.example.com",
        feedUrl = "https://one.example.com/rss",
        category = category,
      )

    for (id in 1..10) {
      server.entries +=
        MinifluxEntry(
          id = id.toLong(),
          feedId = 10L,
          status = if (id == 6) "read" else "unread",
          title = "Entry $id",
          url = "https://example.com/entry/$id",
          author = "Author",
          content = "<p>Body $id</p>",
          publishedAt = "2026-12-20T10:00:00Z",
          starred = id == 7,
          commentsUrl = null,
        )
    }

    // Seed partial progress (entries 5..8 already stored locally, lastSyncedAt still null)
    val feedLocalId =
      rssRepository.upsertFeedWithPosts(
        FeedPayload(
          name = "Feed One",
          icon = "",
          description = "",
          homepageLink = "https://one.example.com",
          link = "https://one.example.com/rss",
          posts = emptyFlow(),
        )
      )
    rssRepository.updateFeedRemoteId("10", feedLocalId)
    val now = Clock.System.now()
    for (id in 5..8) {
      database.postQueries.upsertFeedPost(
        id = "seed-$id",
        sourceId = feedLocalId,
        title = "Entry $id",
        description = "Body $id",
        imageUrl = null,
        audioUrl = null,
        audioDuration = 0L,
        postDate = now,
        createdAt = now,
        updatedAt = now,
        syncedAt = now,
        link = "https://example.com/entry/$id",
        commentsLink = null,
        flags = emptySet(),
        isDateParsedCorrectly = 1L,
        remoteId = id.toString(),
        contentType = 0L,
      )
    }

    assertTrue(coordinator.pull())

    val entryRequests =
      server.recordedRequests.map { it.second }.filter { it.contains("/v1/entries") }
    assertTrue(
      entryRequests.any { it.contains("after_entry_id=8") && it.contains("direction=asc") }
    )
    assertTrue(
      entryRequests.any { it.contains("before_entry_id=5") && it.contains("direction=desc") }
    )

    val posts = rssRepository.postsWithRemoteIdPaged(limit = 50L, offset = 0L)
    assertEquals((1..10).map { it.toString() }.toSet(), posts.map { it.remoteId }.toSet())
    assertTrue(posts.single { it.remoteId == "6" }.read)
    assertTrue(posts.single { it.remoteId == "7" }.bookmarked)
    assertEquals(0L, database.readingHistoryQueries.totalReadPostsCount().executeAsOne())
  }

  @Test
  fun incrementalSyncNewFeedAndStarredBackfillDoNotPolluteReadingHistory() = runTest {
    val category = MinifluxCategory(id = 1L, title = "Tech")
    server.feeds +=
      MinifluxFeed(
        id = 10L,
        title = "Feed One",
        siteUrl = "https://one.example.com",
        feedUrl = "https://one.example.com/rss",
        category = category,
      )
    server.entries +=
      MinifluxEntry(
        id = 1L,
        feedId = 10L,
        status = "unread",
        title = "Existing Unread",
        url = "https://example.com/entry/1",
        author = "Author",
        content = "<p>Body 1</p>",
        publishedAt = "2026-12-20T10:00:00Z",
        starred = false,
        commentsUrl = null,
      )

    assertTrue(coordinator.pull())
    assertEquals(0L, database.readingHistoryQueries.totalReadPostsCount().executeAsOne())

    // Add a new remote feed with already-read historical entries and mark existing entry 1 as read
    server.feeds +=
      MinifluxFeed(
        id = 20L,
        title = "Feed Two",
        siteUrl = "https://two.example.com",
        feedUrl = "https://two.example.com/rss",
        category = category,
      )
    server.entries[0] = server.entries[0].copy(status = "read")
    server.entries +=
      MinifluxEntry(
        id = 2L,
        feedId = 20L,
        status = "read",
        title = "Historical Read",
        url = "https://example.com/entry/2",
        author = "Author",
        content = "<p>Body 2</p>",
        publishedAt = "2026-12-01T10:00:00Z",
        starred = false,
        commentsUrl = null,
      )
    server.entries +=
      MinifluxEntry(
        id = 3L,
        feedId = 10L,
        status = "read",
        title = "Old Starred Read",
        url = "https://example.com/entry/3",
        author = "Author",
        content = "<p>Body 3</p>",
        publishedAt = "2026-11-01T10:00:00Z",
        starred = true,
        commentsUrl = null,
      )

    assertTrue(coordinator.pull(isManual = true))

    val postsByRemoteId =
      rssRepository.postsWithRemoteIdPaged(limit = 50L, offset = 0L).associateBy { it.remoteId }
    assertTrue(postsByRemoteId.getValue("1").read)
    assertTrue(postsByRemoteId.getValue("2").read)
    assertTrue(postsByRemoteId.getValue("3").read)
    assertTrue(postsByRemoteId.getValue("3").bookmarked)
    assertEquals(1L, database.readingHistoryQueries.totalReadPostsCount().executeAsOne())
  }

  @Test
  fun incrementalSyncHealsPriorDriftOnFirstRunAndManualPull() = runTest {
    val category = MinifluxCategory(id = 1L, title = "Tech")
    server.feeds +=
      MinifluxFeed(
        id = 10L,
        title = "Feed One",
        siteUrl = "https://one.example.com",
        feedUrl = "https://one.example.com/rss",
        category = category,
      )
    server.entries +=
      MinifluxEntry(
        id = 1L,
        feedId = 10L,
        status = "read",
        title = "Entry 1",
        url = "https://example.com/entry/1",
        author = "Author",
        content = "<p>Body 1</p>",
        publishedAt = "2026-12-20T10:00:00Z",
        starred = false,
        commentsUrl = null,
      )

    // Initial sync completes
    assertTrue(coordinator.pull())
    assertTrue(rssRepository.postsWithRemoteIdPaged(10L, 0L).single().read)

    // Simulate upgrade from older version where lastFullStatusSyncAt is missing and local drifted
    dataStore.edit { it.remove(stringPreferencesKey("pref_last_full_status_sync_time")) }
    val post = rssRepository.postsWithRemoteIdPaged(10L, 0L).single()
    val past = Instant.fromEpochMilliseconds(1_700_000_000_000L)
    database.postQueries.updateReadStatusForPost(
      read = 0L,
      updatedAt = past,
      id = post.id,
      sourceId = post.sourceId,
    )
    rssRepository.updatePostSyncedAt(setOf(post.id), past)

    // First auto incremental sync heals drift because lastFullStatusSyncAt == null
    server.recordedRequests.clear()
    assertTrue(coordinator.pull(isManual = false))
    assertTrue(rssRepository.postsWithRemoteIdPaged(10L, 0L).single().read)
    assertTrue(server.recordedRequests.any { it.second.contains("status=unread") })

    // Next auto sync uses changed_after instead of full status scan
    server.recordedRequests.clear()
    assertTrue(coordinator.pull(isManual = false))
    assertTrue(server.recordedRequests.any { it.second.contains("changed_after=") })
    assertFalse(server.recordedRequests.any { it.second.contains("status=unread") })

    // Manual pull forces full status reconciliation again
    server.entries[0] = server.entries[0].copy(status = "unread")
    server.recordedRequests.clear()
    assertTrue(coordinator.pull(isManual = true))
    assertFalse(rssRepository.postsWithRemoteIdPaged(10L, 0L).single().read)
    assertTrue(server.recordedRequests.any { it.second.contains("status=unread") })
  }
}
