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
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.NoopWidgetUpdater
import dev.sasikanth.rss.reader.data.repository.ObservableActiveSource
import dev.sasikanth.rss.reader.data.repository.PostContentRepository
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.TestRepositories
import dev.sasikanth.rss.reader.data.sync.SearchIndexBackfillCoordinator
import dev.sasikanth.rss.reader.data.sync.SyncState
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.test.runTest

class LocalSyncCoordinatorCancellationTest {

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
  private lateinit var feedRepository: FeedRepository
  private lateinit var postRepository: PostRepository
  private lateinit var coordinator: LocalSyncCoordinator

  private val dispatchersProvider =
    object : DispatchersProvider {
      override val main: CoroutineDispatcher = Dispatchers.Default
      override val io: CoroutineDispatcher = Dispatchers.IO
      override val default: CoroutineDispatcher = Dispatchers.Default
      override val databaseRead: CoroutineDispatcher = Dispatchers.IO
      override val databaseWrite: CoroutineDispatcher = Dispatchers.IO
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

    val repos =
      TestRepositories(
        driver = driver,
        database = database,
        dispatchersProvider = dispatchersProvider,
      )
    feedRepository = repos.feedRepository
    postRepository = repos.postRepository

    val httpClient =
      HttpClient(MockEngine) {
        engine {
          dispatcher = dispatchersProvider.io
          addHandler { throw CancellationException("Cancelled") }
        }
      }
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

    val searchIndexBackfill =
      SearchIndexBackfillCoordinator(
        postContentQueries = database.postContentQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        blockedWordsEvaluator = repos.blockedWordsEvaluator,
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
        blockedWordsEvaluator = repos.blockedWordsEvaluator,
        widgetUpdater = NoopWidgetUpdater,
        transactionRunner = TransactionRunner(database),
        searchIndexBackfillCoordinator = searchIndexBackfill,
        dispatcherProvider = dispatchersProvider,
        readingTimeCalculator = ReadingTimeCalculator(dispatchersProvider),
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

    coordinator =
      LocalSyncCoordinator(
        feedFetcher = feedFetcher,
        feedRepository = feedRepository,
        postRepository = postRepository,
        widgetUpdater = NoopWidgetUpdater,
        dispatchersProvider = dispatchersProvider,
        observableActiveSource = ObservableActiveSource(),
        settingsRepository = SettingsRepository(dataStore = dataStore, appInfo = appInfo),
        refreshPolicy = RefreshPolicy(dataStore = dataStore),
        postContentRepository = postContentRepository,
        fullArticleFetcher = fullArticleFetcher,
        hostRateLimiter = HostRateLimiter(),
      )
  }

  @AfterTest
  fun tearDown() {
    driver.close()
  }

  @Test
  fun pullPropagatesCancellationAndResetsSyncStateToIdle() = runTest {
    val feedId = "feed-1"
    val oldTime = Instant.parse("2026-01-01T00:00:00Z")
    database.feedQueries.upsert(
      id = feedId,
      name = "Example",
      icon = "",
      description = "",
      homepageLink = "https://example.com",
      createdAt = oldTime,
      link = "https://example.com/feed.xml",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = true,
      lastUpdatedAt = oldTime,
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )

    assertFailsWith<CancellationException> { coordinator.pull(feedId = feedId) }
    assertEquals(SyncState.Idle, coordinator.syncState.value)

    assertFailsWith<CancellationException> { coordinator.pull(feedIds = listOf(feedId)) }
    assertEquals(SyncState.Idle, coordinator.syncState.value)

    assertFailsWith<CancellationException> { coordinator.pull(isManual = true) }
    assertEquals(SyncState.Idle, coordinator.syncState.value)
  }
}
