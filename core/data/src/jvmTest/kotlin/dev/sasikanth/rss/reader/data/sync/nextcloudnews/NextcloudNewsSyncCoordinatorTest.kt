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

package dev.sasikanth.rss.reader.data.sync.nextcloudnews

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.AppPlatform
import dev.sasikanth.rss.reader.core.model.local.FeedHealthStatus
import dev.sasikanth.rss.reader.core.model.local.ServiceType
import dev.sasikanth.rss.reader.core.model.local.User
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudNewsFeed
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudNewsFeedsPayload
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudNewsFolder
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudNewsFoldersPayload
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudNewsItem
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudNewsItemsPayload
import dev.sasikanth.rss.reader.core.network.FullArticleFetcher
import dev.sasikanth.rss.reader.core.network.miniflux.MinifluxSource
import dev.sasikanth.rss.reader.core.network.nextcloudnews.NextcloudNewsSource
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
import dev.sasikanth.rss.reader.data.sync.SyncState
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
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

@OptIn(ExperimentalCoroutinesApi::class)
class NextcloudNewsSyncCoordinatorTest {

  private class InMemoryPreferencesDataStore(initial: Preferences = emptyPreferences()) :
    DataStore<Preferences> {
    private val state = MutableStateFlow(initial)
    override val data: Flow<Preferences> = state

    override suspend fun updateData(
      transform: suspend (t: Preferences) -> Preferences
    ): Preferences = state.updateAndGet { current -> transform(current) }
  }

  private class FakeNextcloudNewsServer {
    private val json = Json { encodeDefaults = true }
    var nextFolderId = 100L
    var nextFeedId = 200L
    val folders = mutableListOf<NextcloudNewsFolder>()
    val feeds = mutableListOf<NextcloudNewsFeed>()
    val items = mutableListOf<NextcloudNewsItem>()
    val failingFeedUrls = mutableSetOf<String>()
    val recordedActions = mutableListOf<String>()
    val updatedItemsRequests = mutableListOf<Long>()
    val feedItemRequests = mutableListOf<Triple<Long, Long, Boolean>>()
    val allItemRequests = mutableListOf<Triple<Int, Long, Boolean>>()
    val starredItemRequests = mutableListOf<Long>()
    val unreadItemRequests = mutableListOf<Long>()
    val externalArticleRequests = mutableListOf<String>()
    var currentTimestampSeconds = 1_700_000_000L

    fun handle(method: HttpMethod, url: String, body: String?): Pair<HttpStatusCode, String> {
      if (!url.startsWith("https://cloud.example.com")) {
        externalArticleRequests += url
        return HttpStatusCode.OK to
          "<html><body><article><p>Fetched full article for $url</p></article></body></html>"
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
        method == HttpMethod.Get && path.endsWith("/folders") -> {
          recordedActions += "GET /folders"
          HttpStatusCode.OK to
            json.encodeToString(
              NextcloudNewsFoldersPayload.serializer(),
              NextcloudNewsFoldersPayload(folders = folders.toList()),
            )
        }
        method == HttpMethod.Post && path.endsWith("/folders") -> {
          val name = Json.parseToJsonElement(body!!).jsonObject["name"]!!.jsonPrimitive.content
          recordedActions += "POST /folders ($name)"
          val existing = folders.find { it.name == name }
          if (existing != null) {
            HttpStatusCode.Conflict to """{"message":"Folder exists"}"""
          } else {
            val folder = NextcloudNewsFolder(id = nextFolderId++, name = name)
            folders += folder
            HttpStatusCode.OK to
              json.encodeToString(
                NextcloudNewsFoldersPayload.serializer(),
                NextcloudNewsFoldersPayload(folders = listOf(folder)),
              )
          }
        }
        method == HttpMethod.Put && path.contains("/folders/") -> {
          val folderId = path.substringAfterLast("/folders/").toLong()
          val name = Json.parseToJsonElement(body!!).jsonObject["name"]!!.jsonPrimitive.content
          recordedActions += "PUT /folders/$folderId ($name)"
          val idx = folders.indexOfFirst { it.id == folderId }
          if (idx >= 0) {
            folders[idx] = folders[idx].copy(name = name)
            HttpStatusCode.OK to "[]"
          } else {
            HttpStatusCode.NotFound to """{"message":"Not found"}"""
          }
        }
        method == HttpMethod.Delete && path.contains("/folders/") -> {
          val folderId = path.substringAfterLast("/folders/").toLong()
          recordedActions += "DELETE /folders/$folderId"
          val removed = folders.removeAll { it.id == folderId }
          if (removed) {
            // Mirror real Nextcloud News behavior: feeds still inside folder are removed with it.
            feeds.removeAll { it.folderId == folderId }
            HttpStatusCode.OK to "[]"
          } else {
            HttpStatusCode.NotFound to """{"message":"Not found"}"""
          }
        }
        method == HttpMethod.Get && path.endsWith("/feeds") -> {
          recordedActions += "GET /feeds"
          HttpStatusCode.OK to
            json.encodeToString(
              NextcloudNewsFeedsPayload.serializer(),
              NextcloudNewsFeedsPayload(
                feeds = feeds.toList(),
                starredCount = items.count { it.starred },
                newestItemId = items.maxOfOrNull { it.id },
              ),
            )
        }
        method == HttpMethod.Post && path.endsWith("/feeds") -> {
          val obj = Json.parseToJsonElement(body!!).jsonObject
          val feedUrl = obj["url"]!!.jsonPrimitive.content
          val folderId = obj["folderId"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.long
          recordedActions += "POST /feeds ($feedUrl, folderId=$folderId)"
          if (feedUrl in failingFeedUrls) {
            HttpStatusCode.UnprocessableEntity to """{"message":"Unable to parse feed"}"""
          } else {
            val feed =
              NextcloudNewsFeed(
                id = nextFeedId++,
                url = feedUrl,
                title = "Remote $feedUrl",
                folderId = folderId,
                link = "https://example.com",
              )
            feeds += feed
            HttpStatusCode.OK to
              json.encodeToString(
                NextcloudNewsFeedsPayload.serializer(),
                NextcloudNewsFeedsPayload(feeds = listOf(feed)),
              )
          }
        }
        method == HttpMethod.Post && path.endsWith("/rename") -> {
          val feedId = path.substringAfter("/feeds/").substringBefore("/rename").toLong()
          val feedTitle =
            Json.parseToJsonElement(body!!).jsonObject["feedTitle"]!!.jsonPrimitive.content
          recordedActions += "POST /feeds/$feedId/rename ($feedTitle)"
          val idx = feeds.indexOfFirst { it.id == feedId }
          if (idx >= 0) {
            feeds[idx] = feeds[idx].copy(title = feedTitle)
            HttpStatusCode.OK to "[]"
          } else {
            HttpStatusCode.NotFound to """{"message":"Not found"}"""
          }
        }
        method == HttpMethod.Post && path.endsWith("/move") -> {
          val feedId = path.substringAfter("/feeds/").substringBefore("/move").toLong()
          val folderId =
            Json.parseToJsonElement(body!!)
              .jsonObject["folderId"]
              ?.takeIf { it !is JsonNull }
              ?.jsonPrimitive
              ?.long
          recordedActions += "POST /feeds/$feedId/move (folderId=$folderId)"
          val idx = feeds.indexOfFirst { it.id == feedId }
          if (idx >= 0) {
            feeds[idx] = feeds[idx].copy(folderId = folderId)
            HttpStatusCode.OK to "[]"
          } else {
            HttpStatusCode.NotFound to """{"message":"Not found"}"""
          }
        }
        method == HttpMethod.Delete && path.contains("/feeds/") -> {
          val feedId = path.substringAfterLast("/feeds/").toLong()
          recordedActions += "DELETE /feeds/$feedId"
          val removed = feeds.removeAll { it.id == feedId }
          if (removed) {
            items.removeAll { it.feedId == feedId }
            HttpStatusCode.OK to "[]"
          } else {
            HttpStatusCode.NotFound to """{"message":"Not found"}"""
          }
        }
        method == HttpMethod.Get && path.endsWith("/items/updated") -> {
          val lastModified = queryParams["lastModified"]?.toLongOrNull() ?: 0L
          val type = queryParams["type"]?.toIntOrNull() ?: 3
          val id = queryParams["id"]?.toLongOrNull() ?: 0L
          updatedItemsRequests += lastModified
          recordedActions += "GET /items/updated (lastModified=$lastModified, type=$type, id=$id)"
          val activeFeedIds = feeds.map { it.id }.toSet()
          val result =
            items
              .filter { item ->
                item.feedId in activeFeedIds &&
                  item.lastModified >= lastModified &&
                  (type != NextcloudNewsSource.LIST_TYPE_FEED || item.feedId == id)
              }
              .sortedByDescending { it.id }
          HttpStatusCode.OK to
            json.encodeToString(
              NextcloudNewsItemsPayload.serializer(),
              NextcloudNewsItemsPayload(items = result),
            )
        }
        method == HttpMethod.Get && path.endsWith("/items") -> {
          val batchSize = queryParams["batchSize"]?.toIntOrNull() ?: -1
          val offset = queryParams["offset"]?.toLongOrNull() ?: 0L
          val type = queryParams["type"]?.toIntOrNull() ?: 3
          val id = queryParams["id"]?.toLongOrNull() ?: 0L
          val getRead = queryParams["getRead"]?.toBooleanStrictOrNull() ?: true
          val oldestFirst = queryParams["oldestFirst"]?.toBooleanStrictOrNull() ?: false
          if (type == NextcloudNewsSource.LIST_TYPE_FEED) {
            feedItemRequests += Triple(id, offset, oldestFirst)
          } else if (type == NextcloudNewsSource.LIST_TYPE_ALL) {
            allItemRequests += Triple(batchSize, offset, oldestFirst)
          } else if (type == NextcloudNewsSource.LIST_TYPE_STARRED) {
            starredItemRequests += offset
          } else if (type == NextcloudNewsSource.LIST_TYPE_UNREAD) {
            unreadItemRequests += offset
          }
          val activeFeedIds = feeds.map { it.id }.toSet()
          var filtered = items.filter { it.feedId in activeFeedIds }
          filtered =
            when (type) {
              NextcloudNewsSource.LIST_TYPE_FEED -> {
                val byFeed = filtered.filter { it.feedId == id }
                if (getRead) byFeed else byFeed.filter { it.unread }
              }
              NextcloudNewsSource.LIST_TYPE_STARRED -> filtered.filter { it.starred }
              NextcloudNewsSource.LIST_TYPE_UNREAD -> filtered.filter { it.unread }
              else -> if (getRead) filtered else filtered.filter { it.unread }
            }
          filtered =
            if (oldestFirst) {
              filtered
                .sortedBy { it.id }
                .let { list -> if (offset != 0L) list.filter { it.id > offset } else list }
            } else {
              filtered
                .sortedByDescending { it.id }
                .let { list -> if (offset != 0L) list.filter { it.id < offset } else list }
            }
          if (batchSize > 0) {
            filtered = filtered.take(batchSize)
          }
          HttpStatusCode.OK to
            json.encodeToString(
              NextcloudNewsItemsPayload.serializer(),
              NextcloudNewsItemsPayload(items = filtered),
            )
        }
        method == HttpMethod.Post && path.endsWith("/items/read/multiple") -> {
          val ids =
            Json.parseToJsonElement(body!!).jsonObject["itemIds"]!!.jsonArray.map {
              it.jsonPrimitive.long
            }
          recordedActions += "POST /items/read/multiple $ids"
          ids.forEach { targetId ->
            val idx = items.indexOfFirst { it.id == targetId }
            if (idx >= 0) {
              items[idx] = items[idx].copy(unread = false, lastModified = ++currentTimestampSeconds)
            }
          }
          HttpStatusCode.OK to "[]"
        }
        method == HttpMethod.Post && path.endsWith("/items/unread/multiple") -> {
          val ids =
            Json.parseToJsonElement(body!!).jsonObject["itemIds"]!!.jsonArray.map {
              it.jsonPrimitive.long
            }
          recordedActions += "POST /items/unread/multiple $ids"
          ids.forEach { targetId ->
            val idx = items.indexOfFirst { it.id == targetId }
            if (idx >= 0) {
              items[idx] = items[idx].copy(unread = true, lastModified = ++currentTimestampSeconds)
            }
          }
          HttpStatusCode.OK to "[]"
        }
        method == HttpMethod.Post && path.endsWith("/items/star/multiple") -> {
          val ids =
            Json.parseToJsonElement(body!!).jsonObject["itemIds"]!!.jsonArray.map {
              it.jsonPrimitive.long
            }
          recordedActions += "POST /items/star/multiple $ids"
          ids.forEach { targetId ->
            val idx = items.indexOfFirst { it.id == targetId }
            if (idx >= 0) {
              items[idx] = items[idx].copy(starred = true, lastModified = ++currentTimestampSeconds)
            }
          }
          HttpStatusCode.OK to "[]"
        }
        method == HttpMethod.Post && path.endsWith("/items/unstar/multiple") -> {
          val ids =
            Json.parseToJsonElement(body!!).jsonObject["itemIds"]!!.jsonArray.map {
              it.jsonPrimitive.long
            }
          recordedActions += "POST /items/unstar/multiple $ids"
          ids.forEach { targetId ->
            val idx = items.indexOfFirst { it.id == targetId }
            if (idx >= 0) {
              items[idx] =
                items[idx].copy(starred = false, lastModified = ++currentTimestampSeconds)
            }
          }
          HttpStatusCode.OK to "[]"
        }
        else -> HttpStatusCode.NotFound to """{"message":"Unhandled route: $method $url"}"""
      }
    }
  }

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var database: ReaderDatabase
  private lateinit var rssRepository: RssRepository
  private lateinit var settingsRepository: SettingsRepository
  private lateinit var refreshPolicy: RefreshPolicy
  private lateinit var dataStore: InMemoryPreferencesDataStore
  private lateinit var server: FakeNextcloudNewsServer
  private lateinit var coordinator: NextcloudNewsSyncCoordinator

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

    server = FakeNextcloudNewsServer()
    val userProvider: suspend () -> User? = {
      User(
        id = "alice",
        name = "Alice",
        email = "alice@example.com",
        avatarUrl = null,
        token = NextcloudNewsSource.encodeBasicAuth("alice", "app-password"),
        refreshToken = "",
        serverUrl = "https://cloud.example.com/",
        lastSyncStatus = "IDLE",
        serviceType = ServiceType.NEXTCLOUD_NEWS,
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

    val nextcloudNewsSource =
      NextcloudNewsSource(
        appHttpClient = httpClient,
        user = userProvider,
        dispatchersProvider = dispatchersProvider,
      )
    val fullArticleFetcher =
      FullArticleFetcher(
        user = userProvider,
        httpClient = httpClient,
        minifluxSource = MinifluxSource(httpClient, userProvider, dispatchersProvider),
        dispatchersProvider = dispatchersProvider,
      )

    coordinator =
      NextcloudNewsSyncCoordinator(
        nextcloudNewsSource = nextcloudNewsSource,
        rssRepository = rssRepository,
        dispatchersProvider = dispatchersProvider,
        articleHtmlParser = ArticleHtmlParser(),
        refreshPolicy = refreshPolicy,
        settingsRepository = settingsRepository,
        fullArticleFetcher = fullArticleFetcher,
        widgetUpdater = NoopWidgetUpdater,
      )
  }

  @AfterTest
  fun tearDown() {
    driver.close()
  }

  @Test
  fun initialPullSyncsFoldersFeedsMultiPageItemsEnclosuresStatusesAndHealth() = runTest {
    server.folders += NextcloudNewsFolder(id = 10L, name = "Tech")
    server.folders += NextcloudNewsFolder(id = 11L, name = "Empty Folder")

    server.feeds +=
      NextcloudNewsFeed(
        id = 1L,
        url = "https://tech.example.com/rss.xml",
        title = "Tech News",
        faviconLink = "https://tech.example.com/icon.png",
        folderId = 10L,
        link = "https://tech.example.com",
        updateErrorCount = 0,
      )
    server.feeds +=
      NextcloudNewsFeed(
        id = 2L,
        url = "https://podcast.example.com/feed.xml",
        title = "Podcast &amp; Broken",
        faviconLink = null,
        folderId = null,
        link = null,
        updateErrorCount = 4,
        lastUpdateError = "HTTP 502 Bad Gateway",
      )

    // 510 items in feed 1 to exercise descending multi-page pagination (batchSize = 200)
    settingsRepository.toggleDownloadFullContent(true)
    for (i in 1..510) {
      server.items +=
        NextcloudNewsItem(
          id = i.toLong(),
          guid = "guid-$i",
          url = "https://tech.example.com/post/$i",
          title = "Article #$i",
          author = if (i == 510) "Jane &amp; Doe" else "Author",
          pubDate = if (i == 1) null else 1_700_000_000L + i,
          body = "<p>Body content $i</p>",
          mediaThumbnail = if (i == 510) "https://cdn.example.com/thumb.jpg" else null,
          feedId = 1L,
          unread = i != 509,
          starred = i == 508,
          lastModified = 1_700_001_000L,
        )
    }

    // Audio & image enclosure items in feed 2
    server.items +=
      NextcloudNewsItem(
        id = 600L,
        guid = "podcast-1",
        url = "https://podcast.example.com/ep1",
        title = "Episode 1",
        pubDate = 1_700_002_000L,
        body = "<p>Show notes</p>",
        enclosureMime = "audio/mpeg",
        enclosureLink = "https://podcast.example.com/ep1.mp3",
        feedId = 2L,
        unread = true,
        starred = true,
        lastModified = 1_700_002_000L,
      )
    server.items +=
      NextcloudNewsItem(
        id = 601L,
        guid = "image-1",
        url = "https://podcast.example.com/img1",
        title = "Image Post",
        pubDate = 1_700_002_100L,
        body = "<p>Photo</p>",
        enclosureMime = "image/jpeg",
        enclosureLink = "https://podcast.example.com/photo.jpg",
        feedId = 2L,
        unread = false,
        starred = false,
        lastModified = 1_700_002_100L,
      )

    val success = coordinator.pull()
    assertTrue(success)
    assertTrue(server.feedItemRequests.isEmpty())
    assertTrue(server.starredItemRequests.isEmpty())
    assertTrue(server.unreadItemRequests.isEmpty())
    assertEquals(emptyList(), server.externalArticleRequests)
    assertEquals(3, server.allItemRequests.size)
    assertTrue(server.allItemRequests.all { it.first == 200 && !it.third })

    assertTrue(success)
    assertEquals(SyncState.Complete, coordinator.syncState.value)

    val localGroups = rssRepository.allFeedGroupsBlocking()
    assertEquals(2, localGroups.size)
    val techGroup = localGroups.first { it.name == "Tech" }
    val emptyGroup = localGroups.first { it.name == "Empty Folder" }
    assertEquals("10", techGroup.remoteId)
    assertEquals("11", emptyGroup.remoteId)
    assertTrue(emptyGroup.feedIds.isEmpty())

    val localFeeds = rssRepository.allFeedsBlocking()
    assertEquals(2, localFeeds.size)
    val feed1 = localFeeds.first { it.remoteId == "1" }
    val feed2 = localFeeds.first { it.remoteId == "2" }
    assertEquals(listOf(feed1.id), techGroup.feedIds)
    assertEquals("https://tech.example.com/icon.png", feed1.icon)
    assertEquals("", feed2.homepageLink)

    val healthItems = rssRepository.feedsWithHealthMetrics().first()
    val feed2Health = healthItems.first { it.id == feed2.id }
    assertEquals(4L, feed2Health.consecutiveFetchErrors)
    assertEquals("HTTP 502 Bad Gateway", feed2Health.lastFetchErrorMessage)
    assertEquals(FeedHealthStatus.Issues, feed2Health.status)

    val posts = rssRepository.postsWithRemoteIdPaged(limit = 1000L, offset = 0L)
    assertEquals(512, posts.size)

    val post510 = posts.first { it.remoteId == "510" }
    assertEquals("https://cdn.example.com/thumb.jpg", post510.imageUrl)
    assertEquals(
      "[\"Jane &amp; Doe\"]",
      database.postContentQueries.getByPostId(post510.id).executeAsOne().authors,
    )

    val post1 = posts.first { it.remoteId == "1" }
    assertTrue(post1.postDate.toEpochMilliseconds() > 1_700_000_000_000L)

    val post509 = posts.first { it.remoteId == "509" }
    assertTrue(post509.read)
    assertFalse(post509.bookmarked)

    val post508 = posts.first { it.remoteId == "508" }
    assertFalse(post508.read)
    assertTrue(post508.bookmarked)

    val podcastPost = posts.first { it.remoteId == "600" }
    assertEquals("https://podcast.example.com/ep1.mp3", podcastPost.audioUrl)
    assertTrue(podcastPost.bookmarked)
    assertFalse(podcastPost.read)

    val imagePost = posts.first { it.remoteId == "601" }
    assertEquals("https://podcast.example.com/photo.jpg", imagePost.imageUrl)
    assertTrue(imagePost.read)
  }

  @Test
  fun incrementalPullHandlesUpdatedItemsBackfillRenamesMovesAndRemoteDeletions() = runTest {
    server.folders += NextcloudNewsFolder(id = 10L, name = "News")
    server.folders += NextcloudNewsFolder(id = 20L, name = "Science")
    server.feeds +=
      NextcloudNewsFeed(
        id = 1L,
        url = "https://a.example.com/rss",
        title = "Feed A",
        folderId = 10L,
      )
    server.feeds +=
      NextcloudNewsFeed(
        id = 2L,
        url = "https://b.example.com/rss",
        title = "Feed B",
        folderId = 10L,
      )
    server.items +=
      NextcloudNewsItem(
        id = 1L,
        url = "https://a.example.com/1",
        title = "A1",
        pubDate = 1_700_000_000L,
        feedId = 1L,
        unread = true,
        starred = false,
        lastModified = 1_700_000_000L,
      )

    assertTrue(coordinator.pull())
    Thread.sleep(5)

    // Remote changes: delete Feed B, delete folder News (after moving), rename & move Feed A,
    // add Feed C with an item, and add a new item + update item 1 status using epoch seconds.
    server.feeds.removeAll { it.id == 2L }
    server.folders.removeAll { it.id == 10L }
    val idxA = server.feeds.indexOfFirst { it.id == 1L }
    server.feeds[idxA] = server.feeds[idxA].copy(title = "Feed A Renamed", folderId = 20L)

    server.feeds +=
      NextcloudNewsFeed(
        id = 3L,
        url = "https://c.example.com/rss",
        title = "Feed C",
        folderId = 20L,
      )
    server.items +=
      NextcloudNewsItem(
        id = 2L,
        url = "https://c.example.com/1",
        title = "C1",
        pubDate = 1_700_000_500L,
        feedId = 3L,
        unread = true,
        starred = false,
        lastModified = 1_700_000_500L,
      )
    val recentEpoch = kotlin.time.Clock.System.now().epochSeconds
    server.items[0] =
      server.items[0].copy(unread = false, starred = true, lastModified = recentEpoch)
    server.items +=
      NextcloudNewsItem(
        id = 3L,
        url = "https://a.example.com/2",
        title = "A2",
        pubDate = recentEpoch,
        feedId = 1L,
        unread = true,
        starred = false,
        lastModified = recentEpoch,
      )

    server.recordedActions.clear()
    assertTrue(coordinator.pull())

    // Must have queried /items/updated with epoch seconds (~10 digits), not millis
    assertEquals(1, server.updatedItemsRequests.size)
    assertTrue(server.updatedItemsRequests.single() < 10_000_000_000L)

    val feeds = rssRepository.allFeedsBlocking()
    assertEquals(setOf("1", "3"), feeds.map { it.remoteId }.toSet())
    val feedA = feeds.first { it.remoteId == "1" }
    assertEquals("Feed A Renamed", feedA.name)

    val groups = rssRepository.allFeedGroupsBlocking().filter { !it.isDeleted }
    assertEquals(listOf("Science"), groups.map { it.name })
    assertEquals(
      setOf(feedA.id, feeds.first { it.remoteId == "3" }.id),
      groups.single().feedIds.toSet(),
    )

    val posts = rssRepository.postsWithRemoteIdPaged(limit = 100L, offset = 0L)
    assertEquals(setOf("1", "2", "3"), posts.map { it.remoteId }.toSet())
    val post1 = posts.first { it.remoteId == "1" }
    assertTrue(post1.read)
    assertTrue(post1.bookmarked)
  }

  @Test
  fun pushStatusFeedAndFolderChangesRespectsFolderDeletionSafetyAndSyncErrors() = runTest {
    server.folders += NextcloudNewsFolder(id = 10L, name = "Initial Folder")
    server.feeds +=
      NextcloudNewsFeed(
        id = 1L,
        url = "https://one.example.com/rss",
        title = "Feed One",
        folderId = 10L,
      )
    server.feeds +=
      NextcloudNewsFeed(
        id = 2L,
        url = "https://two.example.com/rss",
        title = "Feed Two",
        folderId = null,
      )
    server.items +=
      NextcloudNewsItem(
        id = 50L,
        url = "https://one.example.com/50",
        title = "Item 50",
        pubDate = 1_700_000_000L,
        feedId = 1L,
        unread = true,
        starred = false,
      )
    server.items +=
      NextcloudNewsItem(
        id = 51L,
        url = "https://one.example.com/51",
        title = "Item 51",
        pubDate = 1_700_000_100L,
        feedId = 1L,
        unread = false,
        starred = true,
      )

    assertTrue(coordinator.pull())
    Thread.sleep(5)

    // 1. Push read/unread and bookmark/unbookmark status changes
    val posts = rssRepository.postsWithRemoteIdPaged(limit = 100L, offset = 0L)
    val post50 = posts.first { it.remoteId == "50" }
    val post51 = posts.first { it.remoteId == "51" }
    rssRepository.updatePostReadStatus(setOf(post50.id), read = true, recordHistory = true)
    rssRepository.updateBookmarkStatus(setOf(post50.id), bookmarked = true)
    rssRepository.updatePostReadStatus(setOf(post51.id), read = false, recordHistory = false)
    rssRepository.updateBookmarkStatus(setOf(post51.id), bookmarked = false)

    assertTrue(coordinator.push())
    assertFalse(server.items.first { it.id == 50L }.unread)
    assertTrue(server.items.first { it.id == 50L }.starred)
    assertTrue(server.items.first { it.id == 51L }.unread)
    assertFalse(server.items.first { it.id == 51L }.starred)

    Thread.sleep(5)

    // 2. Push new feed (one succeeds, one fails with syncError), rename Feed One,
    // create new folder and move Feed Two into it, and delete Initial Folder (must move Feed One to
    // root first!)
    server.failingFeedUrls += "https://broken.example.com/rss"
    val addedOkFeedId =
      rssRepository.upsertFeedWithPosts(
        FeedPayload(
          name = "Feed Three",
          icon = "",
          description = "",
          homepageLink = "https://three.example.com",
          link = "https://three.example.com/rss",
          posts = emptyFlow(),
        )
      )
    val brokenFeedId =
      rssRepository.upsertFeedWithPosts(
        FeedPayload(
          name = "Broken Feed",
          icon = "",
          description = "",
          homepageLink = "https://broken.example.com",
          link = "https://broken.example.com/rss",
          posts = emptyFlow(),
        )
      )

    val feedOne = rssRepository.allFeedsBlocking().first { it.remoteId == "1" }
    val feedTwo = rssRepository.allFeedsBlocking().first { it.remoteId == "2" }
    rssRepository.updateFeedName(newFeedName = "Feed One Custom", feedId = feedOne.id)

    val newGroupId = rssRepository.createGroup("Local Created")
    rssRepository.addFeedIdsToGroups(setOf(newGroupId), listOf(feedTwo.id))

    val initialGroup = rssRepository.allFeedGroupsBlocking().first { it.remoteId == "10" }
    rssRepository.markSourcesAsDeleted(setOf(initialGroup))

    server.recordedActions.clear()
    assertTrue(coordinator.pull())

    // Verify move-to-root happened BEFORE DELETE /folders/10 so Feed One survived on the server
    val moveToRootIndex = server.recordedActions.indexOf("POST /feeds/1/move (folderId=null)")
    val deleteFolderIndex = server.recordedActions.indexOf("DELETE /folders/10")
    assertTrue(moveToRootIndex >= 0)
    assertTrue(deleteFolderIndex > moveToRootIndex)

    assertNotNull(server.feeds.find { it.id == 1L })
    assertEquals("Feed One Custom", server.feeds.first { it.id == 1L }.title)
    assertNull(server.feeds.first { it.id == 1L }.folderId)

    val createdFolder = server.folders.first { it.name == "Local Created" }
    assertEquals(createdFolder.id, server.feeds.first { it.id == 2L }.folderId)
    assertNotNull(server.feeds.find { it.url == "https://three.example.com/rss" })
    assertEquals(
      "Feed Three",
      server.feeds.first { it.url == "https://three.example.com/rss" }.title,
    )

    val updatedFeeds = rssRepository.allFeedsBlocking()
    assertNotNull(updatedFeeds.first { it.id == addedOkFeedId }.remoteId)
    val localBroken = updatedFeeds.first { it.id == brokenFeedId }
    assertNull(localBroken.remoteId)
    assertNotNull(localBroken.syncError)

    Thread.sleep(5)

    // 3. Remove Feed Two from Local Created, rename Local Created, and delete Feed Three locally
    val refreshedGroup = rssRepository.allFeedGroupsBlocking().first { it.name == "Local Created" }
    rssRepository.removeFeedIdsFromGroups(setOf(refreshedGroup.id), listOf(feedTwo.id))
    rssRepository.updateGroupName(refreshedGroup.id, "Local Renamed")
    val feedThree = updatedFeeds.first { it.id == addedOkFeedId }
    rssRepository.markSourcesAsDeleted(setOf(feedThree))

    assertTrue(coordinator.pull())

    assertEquals("Local Renamed", server.folders.first { it.id == createdFolder.id }.name)
    assertNull(server.feeds.first { it.id == 2L }.folderId)
    assertNull(server.feeds.find { it.url == "https://three.example.com/rss" })
  }

  @Test
  fun pullSingleFeedFetchesNewerItemsReconcilesStatusAndFallsBackWhenRemoteIdMissing() = runTest {
    server.feeds +=
      NextcloudNewsFeed(id = 1L, url = "https://one.example.com/rss", title = "Feed One")
    server.items +=
      NextcloudNewsItem(
        id = 9L,
        url = "https://one.example.com/9",
        title = "Item 9",
        pubDate = 1_699_999_900L,
        feedId = 1L,
        unread = true,
        starred = false,
        lastModified = 1_699_999_900L,
      )
    server.items +=
      NextcloudNewsItem(
        id = 10L,
        url = "https://one.example.com/10",
        title = "Item 10",
        pubDate = 1_700_000_000L,
        feedId = 1L,
        unread = true,
        starred = false,
        lastModified = 1_700_000_000L,
      )

    assertTrue(coordinator.pull())
    Thread.sleep(5)

    val feed1 = rssRepository.allFeedsBlocking().single()
    val post10 = rssRepository.postsWithRemoteIdPaged(100L, 0L).first { it.remoteId == "10" }

    // Local status change + remote new item + remote error count update + remote status update on
    // clean item 9
    rssRepository.updatePostReadStatus(setOf(post10.id), read = true, recordHistory = true)
    val recentEpoch = kotlin.time.Clock.System.now().epochSeconds
    server.feeds[0] = server.feeds[0].copy(updateErrorCount = 2, lastUpdateError = "Timeout")
    val item9Idx = server.items.indexOfFirst { it.id == 9L }
    server.items[item9Idx] =
      server.items[item9Idx].copy(starred = true, unread = false, lastModified = recentEpoch)
    server.items +=
      NextcloudNewsItem(
        id = 11L,
        url = "https://one.example.com/11",
        title = "Item 11",
        pubDate = recentEpoch,
        feedId = 1L,
        unread = true,
        starred = false,
        lastModified = recentEpoch,
      )

    server.feedItemRequests.clear()
    assertTrue(coordinator.pull(feed1.id))

    assertTrue(Triple(1L, 10L, true) in server.feedItemRequests)
    assertFalse(server.items.first { it.id == 10L }.unread)

    val posts = rssRepository.postsWithRemoteIdPaged(100L, 0L)
    assertEquals(setOf("9", "10", "11"), posts.map { it.remoteId }.toSet())
    val syncedPost9 = posts.first { it.remoteId == "9" }
    assertTrue(syncedPost9.bookmarked)
    assertTrue(syncedPost9.read)

    val health = rssRepository.feedsWithHealthMetrics().first().single()
    assertEquals(2L, health.consecutiveFetchErrors)
    assertEquals("Timeout", health.lastFetchErrorMessage)

    // Unsynced feed (remoteId == null) falls back to full pullInternal()
    Thread.sleep(5)
    server.feeds +=
      NextcloudNewsFeed(id = 2L, url = "https://two.example.com/rss", title = "Feed Two")
    val unsyncedLocalId =
      rssRepository.upsertFeedWithPosts(
        FeedPayload(
          name = "Unsynced",
          icon = "",
          description = "",
          homepageLink = "https://unsynced.example.com",
          link = "https://unsynced.example.com/rss",
          posts = emptyFlow(),
        )
      )
    assertTrue(coordinator.pull(unsyncedLocalId))
    assertNotNull(rssRepository.allFeedsBlocking().find { it.remoteId == "2" })
    assertNotNull(rssRepository.allFeedsBlocking().find { it.id == unsyncedLocalId }?.remoteId)
  }

  @Test
  fun incrementalSyncHealsDriftOnMissingFullStatusSyncAndManualPull() = runTest {
    server.folders += NextcloudNewsFolder(id = 1L, name = "Tech")
    server.feeds +=
      NextcloudNewsFeed(
        id = 1L,
        url = "https://tech.example.com/rss",
        title = "Tech",
        folderId = 1L,
      )
    server.items +=
      NextcloudNewsItem(
        id = 1L,
        guid = "g1",
        url = "https://tech.example.com/1",
        title = "One",
        pubDate = 1_700_000_000L,
        feedId = 1L,
        unread = false,
        starred = false,
        lastModified = 1_700_000_000L,
      )

    assertTrue(coordinator.pull())
    assertTrue(rssRepository.postsWithRemoteIdPaged(10L, 0L).single().read)

    // Simulate drift + missing lastFullStatusSyncAt after upgrade
    dataStore.updateData { prefs ->
      prefs.toMutablePreferences().apply {
        remove(
          androidx.datastore.preferences.core.stringPreferencesKey(
            "pref_last_full_status_sync_time"
          )
        )
      }
    }
    val post = rssRepository.postsWithRemoteIdPaged(10L, 0L).single()
    val past = Instant.fromEpochMilliseconds(1_600_000_000_000L)
    database.postQueries.updateReadStatusForPost(
      read = 0L,
      updatedAt = past,
      id = post.id,
      sourceId = post.sourceId,
    )
    rssRepository.updatePostSyncedAt(setOf(post.id), past)

    server.unreadItemRequests.clear()
    assertTrue(coordinator.pull(isManual = false))
    assertTrue(rssRepository.postsWithRemoteIdPaged(10L, 0L).single().read)
    assertTrue(server.unreadItemRequests.isNotEmpty())

    // Subsequent auto sync skips full status scan
    server.unreadItemRequests.clear()
    assertTrue(coordinator.pull(isManual = false))
    assertTrue(server.unreadItemRequests.isEmpty())

    // Manual pull triggers full status scan and heals server change
    server.items[0] = server.items[0].copy(unread = true, lastModified = 1_600_000_000L)
    server.unreadItemRequests.clear()
    assertTrue(coordinator.pull(isManual = true))
    assertFalse(rssRepository.postsWithRemoteIdPaged(10L, 0L).single().read)
    assertTrue(server.unreadItemRequests.isNotEmpty())
  }

  @Test
  fun resumedInitialSyncReconcilesSeededItemStatusesWithoutReadingHistory() = runTest {
    server.folders += NextcloudNewsFolder(id = 1L, name = "Tech")
    server.feeds +=
      NextcloudNewsFeed(
        id = 1L,
        url = "https://tech.example.com/rss",
        title = "Tech",
        folderId = 1L,
      )
    for (id in 1..10) {
      server.items +=
        NextcloudNewsItem(
          id = id.toLong(),
          guid = "g$id",
          url = "https://tech.example.com/$id",
          title = "Item $id",
          pubDate = 1_700_000_000L,
          feedId = 1L,
          unread = id != 6,
          starred = id == 7,
          lastModified = 1_700_000_000L,
        )
    }

    // Seed partial progress (items 5..8 already stored locally, lastSyncedAt still null)
    val feedLocalId =
      rssRepository.upsertFeedWithPosts(
        FeedPayload(
          name = "Tech",
          icon = "",
          description = "",
          homepageLink = "https://tech.example.com",
          link = "https://tech.example.com/rss",
          posts = emptyFlow(),
        )
      )
    rssRepository.updateFeedRemoteId("1", feedLocalId)
    val now = Clock.System.now()
    for (id in 5..8) {
      database.postQueries.upsertFeedPost(
        id = "seed-$id",
        sourceId = feedLocalId,
        title = "Item $id",
        description = "Body $id",
        imageUrl = null,
        audioUrl = null,
        audioDuration = 0L,
        postDate = now,
        createdAt = now,
        updatedAt = now,
        syncedAt = now,
        link = "https://tech.example.com/$id",
        commentsLink = null,
        flags = emptySet(),
        isDateParsedCorrectly = 1L,
        remoteId = id.toString(),
        contentType = 0L,
      )
    }

    assertTrue(coordinator.pull())

    val postsByRemoteId =
      rssRepository.postsWithRemoteIdPaged(limit = 50L, offset = 0L).associateBy { it.remoteId }
    assertEquals((1..10).map { it.toString() }.toSet(), postsByRemoteId.keys)
    assertTrue(postsByRemoteId.getValue("6").read)
    assertTrue(postsByRemoteId.getValue("7").bookmarked)
    assertEquals(0L, database.readingHistoryQueries.totalReadPostsCount().executeAsOne())
  }

  @Test
  fun incrementalSyncNewFeedAndStarredBackfillDoNotPolluteReadingHistory() = runTest {
    server.folders += NextcloudNewsFolder(id = 1L, name = "Tech")
    server.feeds +=
      NextcloudNewsFeed(
        id = 1L,
        url = "https://one.example.com/rss",
        title = "Feed One",
        folderId = 1L,
      )
    server.items +=
      NextcloudNewsItem(
        id = 1L,
        guid = "g1",
        url = "https://one.example.com/1",
        title = "Existing Unread",
        pubDate = 1_700_000_000L,
        feedId = 1L,
        unread = true,
        starred = false,
        lastModified = 1_700_000_000L,
      )

    assertTrue(coordinator.pull())
    assertEquals(0L, database.readingHistoryQueries.totalReadPostsCount().executeAsOne())

    // Add a new remote feed with already-read historical item, an old starred read item,
    // and mark existing local unread item 1 as read remotely.
    server.feeds +=
      NextcloudNewsFeed(
        id = 2L,
        url = "https://two.example.com/rss",
        title = "Feed Two",
        folderId = 1L,
      )
    server.items[0] = server.items[0].copy(unread = false, lastModified = 1_600_000_000L)
    server.items +=
      NextcloudNewsItem(
        id = 2L,
        guid = "g2",
        url = "https://two.example.com/2",
        title = "Historical Read",
        pubDate = 1_600_000_000L,
        feedId = 2L,
        unread = false,
        starred = false,
        lastModified = 1_600_000_000L,
      )
    server.items +=
      NextcloudNewsItem(
        id = 3L,
        guid = "g3",
        url = "https://one.example.com/3",
        title = "Old Starred Read",
        pubDate = 1_500_000_000L,
        feedId = 1L,
        unread = false,
        starred = true,
        lastModified = 1_500_000_000L,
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
}
