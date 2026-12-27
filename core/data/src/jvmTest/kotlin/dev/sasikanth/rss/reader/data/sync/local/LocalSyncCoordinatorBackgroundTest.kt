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

package dev.sasikanth.rss.reader.data.sync.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.AppPlatform
import dev.sasikanth.rss.reader.core.network.FullArticleFetcher
import dev.sasikanth.rss.reader.core.network.fetcher.FeedFetcher
import dev.sasikanth.rss.reader.core.network.fetcher.FeedUrlResolver
import dev.sasikanth.rss.reader.core.network.miniflux.MinifluxSource
import dev.sasikanth.rss.reader.core.network.parser.common.ArticleHtmlParser
import dev.sasikanth.rss.reader.core.network.parser.json.JsonFeedParser
import dev.sasikanth.rss.reader.core.network.parser.xml.AtomContentParser
import dev.sasikanth.rss.reader.core.network.parser.xml.RDFContentParser
import dev.sasikanth.rss.reader.core.network.parser.xml.RSSContentParser
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser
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
import dev.sasikanth.rss.reader.data.repository.ObservableActiveSource
import dev.sasikanth.rss.reader.data.repository.PostContentRepository
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.repository.ReadingHistoryRepository
import dev.sasikanth.rss.reader.data.repository.RssRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.SourceRepository
import dev.sasikanth.rss.reader.data.repository.SyncRepository
import dev.sasikanth.rss.reader.data.sync.SearchIndexBackfillCoordinator
import dev.sasikanth.rss.reader.data.sync.SyncState
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.core.toByteArray
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.test.runTest

class LocalSyncCoordinatorBackgroundTest {

  private class InMemoryPreferencesDataStore(initial: Preferences = emptyPreferences()) :
    DataStore<Preferences> {
    private val state = MutableStateFlow(initial)
    override val data: Flow<Preferences> = state

    override suspend fun updateData(
      transform: suspend (t: Preferences) -> Preferences
    ): Preferences = state.updateAndGet { current -> transform(current) }
  }

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var database: ReaderDatabase
  private lateinit var rssRepository: RssRepository
  private lateinit var settingsRepository: SettingsRepository
  private lateinit var refreshPolicy: RefreshPolicy

  private val dispatchersProvider =
    object : DispatchersProvider {
      override val main: CoroutineDispatcher = Dispatchers.Default
      override val io: CoroutineDispatcher = Dispatchers.IO
      override val default: CoroutineDispatcher = Dispatchers.Default
      override val databaseRead: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)
      override val databaseWrite: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)
    }

  private val dateAdapter =
    object : ColumnAdapter<Instant, Long> {
      override fun decode(databaseValue: Long): Instant =
        Instant.fromEpochMilliseconds(databaseValue)

      override fun encode(value: Instant): Long = value.toEpochMilliseconds()
    }

  private fun rssXml(title: String, link: String): String =
    """
    <?xml version="1.0" encoding="UTF-8"?>
    <rss version="2.0">
      <channel>
        <title>$title</title>
        <link>https://example.com</link>
        <description>Test feed</description>
        <item>
          <title>Post from $title</title>
          <link>$link</link>
          <guid>$link</guid>
          <description>Summary</description>
          <pubDate>Thu, 24 Dec 2026 12:00:00 GMT</pubDate>
        </item>
      </channel>
    </rss>
    """
      .trimIndent()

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
        readingTimeCalculator = ReadingTimeCalculator(dispatchersProvider),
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

    val dataStore = InMemoryPreferencesDataStore()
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
    settingsRepository = SettingsRepository(dataStore = dataStore, appInfo = appInfo)
    refreshPolicy = RefreshPolicy(dataStore = dataStore)
  }

  @AfterTest
  fun tearDown() {
    driver.close()
  }

  private fun createCoordinator(httpClient: HttpClient): LocalSyncCoordinator {
    val articleHtmlParser = ArticleHtmlParser()
    val user: suspend () -> Nothing? = { null }
    val feedFetcher =
      FeedFetcher(
        httpClient = httpClient,
        xmlFeedParser =
          XmlFeedParser(
            rdfContentParser = RDFContentParser(articleHtmlParser),
            rssContentParser = RSSContentParser(articleHtmlParser),
            atomContentParser = AtomContentParser(httpClient, articleHtmlParser),
            dispatchersProvider = dispatchersProvider,
            platformPageSize = 4096L,
          ),
        jsonFeedParser =
          JsonFeedParser(
            dispatchersProvider = dispatchersProvider,
            articleHtmlParser = articleHtmlParser,
          ),
        fullArticleFetcher =
          FullArticleFetcher(
            user = user,
            httpClient = httpClient,
            minifluxSource =
              MinifluxSource(
                appHttpClient = httpClient,
                user = user,
                dispatchersProvider = dispatchersProvider,
              ),
            dispatchersProvider = dispatchersProvider,
          ),
        feedUrlResolver = FeedUrlResolver(httpClient),
        dispatchersProvider = dispatchersProvider,
      )

    val fullArticleFetcher =
      FullArticleFetcher(
        user = user,
        httpClient = httpClient,
        minifluxSource =
          MinifluxSource(
            appHttpClient = httpClient,
            user = user,
            dispatchersProvider = dispatchersProvider,
          ),
        dispatchersProvider = dispatchersProvider,
      )
    val searchIndexBackfill =
      SearchIndexBackfillCoordinator(
        postContentQueries = database.postContentQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        blockedWordsQueries = database.blockedWordsQueries,
        postQueries = database.postQueries,
        feedGroupFeedQueries = database.feedGroupFeedQueries,
        widgetUpdater = NoopWidgetUpdater,
        transactionRunner = TransactionRunner(database),
        sqlDriver = driver,
        readingTimeCalculator = ReadingTimeCalculator(dispatchersProvider),
        dispatchersProvider = dispatchersProvider,
      )
    val postContentRepository =
      PostContentRepository(
        postContentQueries = database.postContentQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        blockedWordsQueries = database.blockedWordsQueries,
        postQueries = database.postQueries,
        feedGroupFeedQueries = database.feedGroupFeedQueries,
        widgetUpdater = NoopWidgetUpdater,
        transactionRunner = TransactionRunner(database),
        searchIndexBackfillCoordinator = searchIndexBackfill,
        dispatcherProvider = dispatchersProvider,
        readingTimeCalculator = ReadingTimeCalculator(dispatchersProvider),
      )

    return LocalSyncCoordinator(
      feedFetcher = feedFetcher,
      rssRepository = rssRepository,
      widgetUpdater = NoopWidgetUpdater,
      dispatchersProvider = dispatchersProvider,
      observableActiveSource = ObservableActiveSource(),
      settingsRepository = settingsRepository,
      refreshPolicy = refreshPolicy,
      postContentRepository = postContentRepository,
      fullArticleFetcher = fullArticleFetcher,
      hostRateLimiter = HostRateLimiter(),
    )
  }

  private fun insertFeed(
    id: String,
    enableNotifications: Boolean,
    index: Int,
    link: String = "https://example.com/$id/feed.xml",
    lastUpdatedAt: Instant = Instant.parse("2026-01-01T00:00:00Z"),
    lastFetchAttemptAt: Instant? = null,
    lastSuccessfulFetchAt: Instant? = null,
  ) {
    database.feedQueries.upsert(
      id = id,
      name = "Feed $index",
      icon = "",
      description = "",
      homepageLink = "https://example.com/$id",
      createdAt = lastUpdatedAt,
      link = link,
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = true,
      lastUpdatedAt = lastUpdatedAt,
      enableNotifications = enableNotifications,
      coverArtUrl = null,
      lastFetchAttemptAt = lastFetchAttemptAt,
      lastSuccessfulFetchAt = lastSuccessfulFetchAt,
    )
  }

  @Test
  fun pullBackgroundPrioritizesNotificationFeedsAndSkipsFullContentDownload() = runTest {
    settingsRepository.toggleDownloadFullContent(true)

    // Insert 6 muted feeds first, then 6 notification-enabled feeds so the first
    // background chunk (size 6) must consist exclusively of notification-enabled feeds.
    (1..6).forEach { i -> insertFeed(id = "muted-$i", enableNotifications = false, index = i) }
    (1..6).forEach { i -> insertFeed(id = "notif-$i", enableNotifications = true, index = i + 6) }

    val requestedUrls = CopyOnWriteArrayList<String>()
    val articleUrlsRequested = CopyOnWriteArrayList<String>()
    val httpClient =
      HttpClient(MockEngine) {
        engine {
          dispatcher = dispatchersProvider.io
          addHandler { request ->
            val url = request.url.toString()
            requestedUrls += url
            if (url.endsWith("/article")) {
              articleUrlsRequested += url
            }
            val feedId = url.substringAfter("https://example.com/").substringBefore("/")
            respond(
              content =
                ByteReadChannel(
                  rssXml(title = feedId, link = "https://example.com/$feedId/article").toByteArray()
                ),
              headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Rss.toString()),
            )
          }
        }
      }

    val coordinator = createCoordinator(httpClient)
    val result = coordinator.pullBackground()

    assertTrue(result)
    assertTrue(articleUrlsRequested.isEmpty())
    val firstChunk = requestedUrls.take(6)
    assertTrue(
      firstChunk.all { it.contains("/notif-") },
      "Expected notification feeds in first chunk, got: $firstChunk",
    )
  }

  @Test
  fun pullBackgroundCancellationAfterFirstChunkStillAdvancesLastSyncedAt() = runTest {
    (1..6).forEach { i -> insertFeed(id = "notif-$i", enableNotifications = true, index = i) }
    insertFeed(id = "muted-1", enableNotifications = false, index = 7)

    val httpClient =
      HttpClient(MockEngine) {
        engine {
          dispatcher = dispatchersProvider.io
          addHandler { request ->
            val url = request.url.toString()
            if (url.contains("/muted-1/")) {
              throw CancellationException("Background task expired")
            }
            val feedId = url.substringAfter("https://example.com/").substringBefore("/")
            respond(
              content =
                ByteReadChannel(
                  rssXml(title = feedId, link = "https://example.com/$feedId/article").toByteArray()
                ),
              headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Rss.toString()),
            )
          }
        }
      }

    val coordinator = createCoordinator(httpClient)
    assertFailsWith<CancellationException> { coordinator.pullBackground() }

    assertEquals(SyncState.Idle, coordinator.syncState.value)
    assertNotNull(refreshPolicy.fetchLastSyncedAt())
    assertNotNull(rssRepository.feedBlocking("notif-1").lastSuccessfulFetchAt)
    assertNull(rssRepository.feedBlocking("muted-1").lastSuccessfulFetchAt)
  }

  @Test
  fun pullBackgroundPrioritizesOldestAttemptedNotificationFeedsFirst() = runTest {
    val recentTime = Instant.parse("2026-01-02T00:00:00Z")
    val olderTime = Instant.parse("2026-01-01T00:00:00Z")

    (1..6).forEach { i ->
      insertFeed(
        id = "recent-$i",
        enableNotifications = true,
        index = i,
        lastFetchAttemptAt = recentTime,
        lastSuccessfulFetchAt = recentTime,
      )
    }
    (1..6).forEach { i ->
      insertFeed(
        id = "older-$i",
        enableNotifications = true,
        index = i + 6,
        lastUpdatedAt = olderTime,
        lastFetchAttemptAt = if (i <= 3) olderTime else null,
        lastSuccessfulFetchAt = if (i <= 3) olderTime else null,
      )
    }

    val requestedUrls = CopyOnWriteArrayList<String>()
    val httpClient =
      HttpClient(MockEngine) {
        engine {
          dispatcher = dispatchersProvider.io
          addHandler { request ->
            val url = request.url.toString()
            requestedUrls += url
            val feedId = url.substringAfter("https://example.com/").substringBefore("/")
            respond(
              content =
                ByteReadChannel(
                  rssXml(title = feedId, link = "https://example.com/$feedId/article").toByteArray()
                ),
              headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Rss.toString()),
            )
          }
        }
      }

    val coordinator = createCoordinator(httpClient)
    val result = coordinator.pullBackground()

    assertTrue(result)
    val firstChunk = requestedUrls.take(6)
    assertTrue(
      firstChunk.all { it.contains("/older-") },
      "Expected older/never-attempted feeds in first chunk, got: $firstChunk",
    )
  }

  @Test
  fun pullBackgroundCancellationMidFirstChunkPersistsCompletedFeedsAndAdvancesLastSyncedAt() =
    runTest {
      insertFeed(id = "ok-1", enableNotifications = true, index = 1)
      insertFeed(id = "ok-2", enableNotifications = true, index = 2)
      insertFeed(id = "cancel-3", enableNotifications = true, index = 3)

      val httpClient =
        HttpClient(MockEngine) {
          engine {
            dispatcher = dispatchersProvider.io
            addHandler { request ->
              val url = request.url.toString()
              if (url.contains("/cancel-3/")) {
                while (
                  rssRepository.postsCountForFeed("ok-1") == 0L ||
                    rssRepository.postsCountForFeed("ok-2") == 0L
                ) {
                  delay(5)
                }
                // Allow ok-1 and ok-2 to finish returning from pullFeed and record their updates.
                delay(50)
                throw CancellationException("Background task expired mid-chunk")
              }
              val feedId = url.substringAfter("https://example.com/").substringBefore("/")
              respond(
                content =
                  ByteReadChannel(
                    rssXml(title = feedId, link = "https://example.com/$feedId/article")
                      .toByteArray()
                  ),
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Rss.toString()),
              )
            }
          }
        }

      val coordinator = createCoordinator(httpClient)
      assertFailsWith<CancellationException> { coordinator.pullBackground() }

      assertEquals(SyncState.Idle, coordinator.syncState.value)
      assertNotNull(refreshPolicy.fetchLastSyncedAt())
      assertNotNull(rssRepository.feedBlocking("ok-1").lastSuccessfulFetchAt)
      assertNotNull(rssRepository.feedBlocking("ok-2").lastSuccessfulFetchAt)
      assertNull(rssRepository.feedBlocking("cancel-3").lastSuccessfulFetchAt)
    }

  @Test
  fun pullBackgroundSkipsYouTubeChannelImageHtmlScrape() = runTest {
    val youtubeFeedUrl =
      "https://www.youtube.com/feeds/videos.xml?channel_id=UC1234567890123456789012"
    insertFeed(id = "yt-1", enableNotifications = true, index = 1, link = youtubeFeedUrl)

    val requestedUrls = CopyOnWriteArrayList<String>()
    val youtubeAtomXml =
      """
      <?xml version="1.0" encoding="UTF-8"?>
      <feed xmlns="http://www.w3.org/2005/Atom">
        <title>Test Channel</title>
        <author>
          <name>Test Channel</name>
          <uri>https://www.youtube.com/channel/UC1234567890123456789012</uri>
        </author>
        <entry>
          <title>Video 1</title>
          <link rel="alternate" href="https://www.youtube.com/watch?v=dQw4w9WgXcQ"/>
          <published>2026-12-24T12:00:00Z</published>
          <content type="html">Description</content>
        </entry>
      </feed>
      """
        .trimIndent()

    val httpClient =
      HttpClient(MockEngine) {
        engine {
          dispatcher = dispatchersProvider.io
          addHandler { request ->
            val url = request.url.toString()
            requestedUrls += url
            respond(
              content = ByteReadChannel(youtubeAtomXml.toByteArray()),
              headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Atom.toString()),
            )
          }
        }
      }

    val coordinator = createCoordinator(httpClient)
    val result = coordinator.pullBackground()

    assertTrue(result)
    assertEquals(listOf(youtubeFeedUrl), requestedUrls.toList())
  }
}
