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

package dev.sasikanth.rss.reader.data.opml

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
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
import dev.sasikanth.rss.reader.data.database.User
import dev.sasikanth.rss.reader.data.database.adapter.PostFlagsAdapter
import dev.sasikanth.rss.reader.data.repository.BookmarkRepository
import dev.sasikanth.rss.reader.data.repository.FeedGroupRepository
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.FeedsOrderBy
import dev.sasikanth.rss.reader.data.repository.NoopWidgetUpdater
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.repository.ReadingHistoryRepository
import dev.sasikanth.rss.reader.data.repository.RssRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.SourceRepository
import dev.sasikanth.rss.reader.data.repository.SyncRepository
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.core.toByteArray
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class OpmlManagerTest {

  private data class CapturedLog(
    val severity: Severity,
    val message: String,
    val tag: String,
    val throwable: Throwable?,
  )

  private class CapturingLogWriter : LogWriter() {
    val logs = mutableListOf<CapturedLog>()

    override fun log(severity: Severity, message: String, tag: String, throwable: Throwable?) {
      logs.add(CapturedLog(severity, message, tag, throwable))
    }
  }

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
  private lateinit var previousLogWriters: List<LogWriter>
  private lateinit var logWriter: CapturingLogWriter

  private val dateAdapter =
    object : ColumnAdapter<Instant, Long> {
      override fun decode(databaseValue: Long): Instant =
        Instant.fromEpochMilliseconds(databaseValue)

      override fun encode(value: Instant): Long = value.toEpochMilliseconds()
    }

  private val appInfo =
    AppInfo(
      versionCode = 1,
      versionName = "1.0.0",
      isDebugBuild = true,
      isFoss = false,
      isGoogleDriveSupported = false,
      cachePath = { "/tmp" },
      platform = AppPlatform.Desktop,
    )

  @BeforeTest
  fun setup() {
    previousLogWriters = Logger.config.logWriterList
    logWriter = CapturingLogWriter()
    Logger.setLogWriters(logWriter)
    Logger.setMinSeverity(Severity.Verbose)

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
    Logger.setLogWriters(previousLogWriters)
    driver.close()
  }

  private fun createDispatchers(scheduler: TestCoroutineScheduler): DispatchersProvider {
    val dispatcher = StandardTestDispatcher(scheduler)
    return object : DispatchersProvider {
      override val main: CoroutineDispatcher = dispatcher
      override val io: CoroutineDispatcher = dispatcher
      override val default: CoroutineDispatcher = dispatcher
      override val databaseRead: CoroutineDispatcher = dispatcher
      override val databaseWrite: CoroutineDispatcher = dispatcher
    }
  }

  private fun createOpmlManager(
    dispatchersProvider: DispatchersProvider,
    handler: suspend (url: String) -> Pair<HttpStatusCode, String>,
  ): Pair<OpmlManager, RssRepository> {
    val readingTimeCalculator = ReadingTimeCalculator(dispatchersProvider)
    val rssRepository =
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

    val articleHtmlParser = ArticleHtmlParser()
    val httpClient =
      HttpClient(MockEngine) {
        engine {
          dispatcher = dispatchersProvider.io
          addHandler { request ->
            val (status, body) = handler(request.url.toString())
            respond(
              content = ByteReadChannel(body.toByteArray()),
              status = status,
              headers = headersOf(HttpHeaders.ContentType, "application/rss+xml"),
            )
          }
        }
      }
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

    val settingsRepository =
      SettingsRepository(dataStore = InMemoryPreferencesDataStore(), appInfo = appInfo)

    val opmlManager =
      OpmlManager(
        dispatchersProvider = dispatchersProvider,
        sourcesOpml = SourcesOpml(),
        rssRepository = rssRepository,
        feedFetcher = feedFetcher,
        settingsRepository = settingsRepository,
        widgetUpdater = NoopWidgetUpdater,
      )

    return opmlManager to rssRepository
  }

  @Test
  fun failedFeedImportShouldLogWarningWithoutThrowableAndContinue() = runTest {
    val validFeedUrl = "https://example.com/valid.xml"
    val brokenFeedUrl = "https://example.com/missing.xml"
    val rssXml =
      """
      <?xml version="1.0" encoding="UTF-8"?>
      <rss version="2.0">
        <channel>
          <title>Valid Feed</title>
          <link>https://example.com</link>
          <description>Description</description>
        </channel>
      </rss>
      """
        .trimIndent()

    val (opmlManager, rssRepository) =
      createOpmlManager(createDispatchers(testScheduler)) { url ->
        if (url == validFeedUrl) {
          HttpStatusCode.OK to rssXml
        } else {
          HttpStatusCode.NotFound to ""
        }
      }

    opmlManager.import(
      listOf(
        OpmlFeed(title = "Valid Feed", link = validFeedUrl),
        OpmlFeed(title = "Broken Feed", link = brokenFeedUrl),
      )
    )

    assertEquals(OpmlResult.Idle, opmlManager.result.replayCache.lastOrNull())

    val importedFeeds = rssRepository.allFeedsBlocking()
    assertEquals(1, importedFeeds.size)
    assertEquals(validFeedUrl, importedFeeds.first().link)

    val opmlLogs = logWriter.logs.filter { it.tag == "OPMLImport" }
    assertEquals(1, opmlLogs.size)
    val log = opmlLogs.single()
    assertEquals(Severity.Warn, log.severity)
    assertNull(log.throwable)
    assertTrue(log.message.contains(brokenFeedUrl))
    assertTrue(log.message.contains("HTTP_NOT_FOUND"))
  }

  @Test
  fun cancellingImportShouldNotLogFailedImport() = runTest {
    val fetchStarted = CompletableDeferred<Unit>()
    val neverComplete = CompletableDeferred<Pair<HttpStatusCode, String>>()

    val (opmlManager, _) =
      createOpmlManager(createDispatchers(testScheduler)) { _ ->
        fetchStarted.complete(Unit)
        neverComplete.await()
      }

    val importJob = launch {
      opmlManager.import(listOf(OpmlFeed(title = "Slow Feed", link = "https://example.com/slow")))
    }

    fetchStarted.await()
    opmlManager.cancel()
    importJob.join()

    val opmlLogs = logWriter.logs.filter { it.tag == "OPMLImport" }
    assertTrue(opmlLogs.isEmpty(), "Expected no OPMLImport logs on cancel, got: $opmlLogs")
  }

  @Test
  fun importDefaultsToFeedProvidedIconForSharedFavIconHosts() = runTest {
    val regularFeedUrl = "https://example.com/feed.xml"
    val mastodonFeedUrl = "https://mastodon.social/@Gargron.rss"
    val rssXml =
      """
      <?xml version="1.0" encoding="UTF-8"?>
      <rss version="2.0">
        <channel>
          <title>Feed</title>
          <link>https://example.com</link>
          <description>Description</description>
        </channel>
      </rss>
      """
        .trimIndent()

    val (opmlManager, rssRepository) =
      createOpmlManager(createDispatchers(testScheduler)) { _ -> HttpStatusCode.OK to rssXml }

    opmlManager.import(
      listOf(
        OpmlFeed(title = "Regular Feed", link = regularFeedUrl),
        OpmlFeed(title = "Mastodon Feed", link = mastodonFeedUrl),
      )
    )

    val feedsByLink = rssRepository.allFeedsBlocking().associateBy { it.link }
    assertTrue(feedsByLink.getValue(regularFeedUrl).showFeedFavIcon)
    assertFalse(feedsByLink.getValue(mastodonFeedUrl).showFeedFavIcon)
  }

  @Test
  fun importFetchesTopLevelFeedsConcurrentlyWhilePreservingInterleavedOrder() = runTest {
    val firstFeedUrl = "https://first.example.com/feed.xml"
    val brokenFeedUrl = "https://broken.example.com/feed.xml"
    val groupFeedUrl = "https://group.example.com/feed.xml"
    val secondFeedUrl = "https://second.example.com/feed.xml"
    val firstStarted = CompletableDeferred<Unit>()
    val secondStarted = CompletableDeferred<Unit>()

    fun rssFor(title: String) =
      """
      <?xml version="1.0" encoding="UTF-8"?>
      <rss version="2.0">
        <channel>
          <title>$title</title>
          <link>https://example.com</link>
          <description>Description</description>
        </channel>
      </rss>
      """
        .trimIndent()

    val (opmlManager, rssRepository) =
      createOpmlManager(createDispatchers(testScheduler)) { url ->
        when (url) {
          firstFeedUrl -> {
            firstStarted.complete(Unit)
            secondStarted.await()
            HttpStatusCode.OK to rssFor("First")
          }
          secondFeedUrl -> {
            secondStarted.complete(Unit)
            firstStarted.await()
            HttpStatusCode.OK to rssFor("Second")
          }
          brokenFeedUrl -> HttpStatusCode.NotFound to ""
          groupFeedUrl -> HttpStatusCode.OK to rssFor("Grouped")
          else -> HttpStatusCode.NotFound to ""
        }
      }

    opmlManager.import(
      listOf(
        OpmlFeed(title = "First", link = firstFeedUrl),
        OpmlFeed(title = "Broken", link = brokenFeedUrl),
        OpmlFeedGroup(
          title = "News",
          feeds = listOf(OpmlFeed(title = "Grouped", link = groupFeedUrl)),
        ),
        OpmlFeed(title = "Second", link = secondFeedUrl),
      )
    )

    val topLevelNames =
      rssRepository.topLevelSources(orderBy = FeedsOrderBy.Custom).first().map { it.name }
    assertEquals(listOf("First", "News", "Second"), topLevelNames)
  }
}
