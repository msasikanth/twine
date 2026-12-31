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

package dev.sasikanth.rss.reader.data.sync

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.AppPlatform
import dev.sasikanth.rss.reader.core.model.local.ServiceType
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
import dev.sasikanth.rss.reader.data.database.ReaderDatabase
import dev.sasikanth.rss.reader.data.refreshpolicy.RefreshPolicy
import dev.sasikanth.rss.reader.data.repository.AnnotationsRepository
import dev.sasikanth.rss.reader.data.repository.NoopWidgetUpdater
import dev.sasikanth.rss.reader.data.repository.ObservableActiveSource
import dev.sasikanth.rss.reader.data.repository.PostContentRepository
import dev.sasikanth.rss.reader.data.repository.SavedSearchRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.TestRepositories
import dev.sasikanth.rss.reader.data.repository.UserRepository
import dev.sasikanth.rss.reader.data.repository.createTestDatabase
import dev.sasikanth.rss.reader.data.security.SecureStorage
import dev.sasikanth.rss.reader.data.sync.auth.OAuthSessionExpiredException
import dev.sasikanth.rss.reader.data.sync.auth.OAuthTokenProvider
import dev.sasikanth.rss.reader.data.sync.dropbox.DropboxCloudServiceProvider
import dev.sasikanth.rss.reader.data.sync.dropbox.DropboxSyncCoordinator
import dev.sasikanth.rss.reader.data.sync.google.GoogleDriveCloudServiceProvider
import dev.sasikanth.rss.reader.data.sync.google.GoogleDriveSyncCoordinator
import dev.sasikanth.rss.reader.data.sync.local.HostRateLimiter
import dev.sasikanth.rss.reader.data.sync.local.LocalSyncCoordinator
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.test.runTest

class CloudFileSyncCoordinatorErrorRecoveryTest {

  private class ThrowingDataStore(private val throwableProvider: () -> Throwable?) :
    DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())

    override val data: Flow<Preferences>
      get() = flow {
        throwableProvider()?.let { throw it }
        emit(state.value)
      }

    override suspend fun updateData(
      transform: suspend (t: Preferences) -> Preferences
    ): Preferences {
      throwableProvider()?.let { throw it }
      return state.updateAndGet { current -> transform(current) }
    }
  }

  private class FakeTokenProvider : OAuthTokenProvider {
    override fun isSignedIn(serviceType: ServiceType): Flow<Boolean> = flowOf(true)

    override suspend fun isSignedInImmediate(serviceType: ServiceType): Boolean = true

    override suspend fun getAccessToken(serviceType: ServiceType): String? = null

    override suspend fun saveAccessToken(serviceType: ServiceType, token: String?) = Unit

    override suspend fun getRefreshToken(serviceType: ServiceType): String? = null

    override suspend fun saveRefreshToken(serviceType: ServiceType, token: String?) = Unit
  }

  private class InMemorySecureStorage : SecureStorage {
    private val store = mutableMapOf<String, String>()

    override suspend fun get(key: String): String? = store[key]

    override suspend fun put(key: String, value: String) {
      store[key] = value
    }

    override suspend fun delete(key: String) {
      store.remove(key)
    }
  }

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var dropboxCoordinator: DropboxSyncCoordinator
  private lateinit var googleDriveCoordinator: GoogleDriveSyncCoordinator
  private var injectedFailure: Throwable? = null

  private val dispatchersProvider =
    object : DispatchersProvider {
      override val main: CoroutineDispatcher = Dispatchers.Default
      override val io: CoroutineDispatcher = Dispatchers.IO
      override val default: CoroutineDispatcher = Dispatchers.Default
      override val databaseRead: CoroutineDispatcher = Dispatchers.IO
      override val databaseWrite: CoroutineDispatcher = Dispatchers.IO
    }

  @BeforeTest
  fun setup() {
    driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    val database = createTestDatabase(driver)
    val repos =
      TestRepositories(
        driver = driver,
        database = database,
        dispatchersProvider = dispatchersProvider,
      )

    val httpClient =
      HttpClient(MockEngine) {
        engine {
          dispatcher = dispatchersProvider.io
          addHandler { error("Unexpected network call") }
        }
      }
    val userProvider: suspend () -> Nothing? = { null }
    val articleHtmlParser = ArticleHtmlParser()
    val fullArticleFetcher =
      FullArticleFetcher(
        user = userProvider,
        httpClient = httpClient,
        minifluxSource =
          MinifluxSource(
            appHttpClient = httpClient,
            user = userProvider,
            dispatchersProvider = dispatchersProvider,
          ),
        dispatchersProvider = dispatchersProvider,
      )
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
        fullArticleFetcher = fullArticleFetcher,
        feedUrlResolver = FeedUrlResolver(httpClient),
        dispatchersProvider = dispatchersProvider,
      )

    val failingDataStore = ThrowingDataStore { injectedFailure }
    val appInfo =
      AppInfo(
        versionCode = 1,
        versionName = "1.0.0",
        isDebugBuild = true,
        isFoss = false,
        isGoogleDriveSupported = true,
        cachePath = { "" },
        platform = AppPlatform.Desktop,
      )
    val settingsRepository = SettingsRepository(dataStore = failingDataStore, appInfo = appInfo)
    val refreshPolicy = RefreshPolicy(dataStore = failingDataStore)

    val searchIndexBackfill =
      SearchIndexBackfillCoordinator(
        postContentQueries = database.postContentQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        blockedWordsEvaluator = repos.blockedWordsEvaluator,
        widgetUpdater = NoopWidgetUpdater,
        transactionRunner = repos.transactionRunner,
        sqlDriver = driver,
        readingTimeCalculator = repos.readingTimeCalculator,
        dispatchersProvider = dispatchersProvider,
      )
    val postContentRepository =
      PostContentRepository(
        postContentQueries = database.postContentQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        blockedWordsEvaluator = repos.blockedWordsEvaluator,
        widgetUpdater = NoopWidgetUpdater,
        transactionRunner = repos.transactionRunner,
        searchIndexBackfillCoordinator = searchIndexBackfill,
        dispatcherProvider = dispatchersProvider,
        readingTimeCalculator = repos.readingTimeCalculator,
      )
    val savedSearchRepository =
      SavedSearchRepository(
        transactionRunner = repos.transactionRunner,
        savedSearchQueries = database.savedSearchQueries,
        dispatchersProvider = dispatchersProvider,
      )
    val annotationsRepository =
      AnnotationsRepository(
        transactionRunner = repos.transactionRunner,
        postAnnotationQueries = database.postAnnotationQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        dispatchersProvider = dispatchersProvider,
      )
    val userRepository =
      UserRepository(
        userQueries = database.userQueries,
        secureStorage = InMemorySecureStorage(),
        dispatchersProvider = dispatchersProvider,
      )

    val fileCloudSyncService =
      FileCloudSyncService(
        feedRepository = repos.feedRepository,
        feedGroupRepository = repos.feedGroupRepository,
        bookmarkRepository = repos.bookmarkRepository,
        postRepository = repos.postRepository,
        syncRepository = repos.syncRepository,
        databaseMaintenanceRepository = repos.databaseMaintenanceRepository,
        postContentRepository = postContentRepository,
        blockedWordsRepository = repos.blockedWordsRepository,
        savedSearchRepository = savedSearchRepository,
        annotationsRepository = annotationsRepository,
        userRepository = userRepository,
        settingsRepository = settingsRepository,
        appConfigQueries = database.appConfigQueries,
        postQueries = database.postQueries,
        postContentQueries = database.postContentQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        readingHistoryQueries = database.readingHistoryQueries,
        transactionRunner = repos.transactionRunner,
        readingTimeCalculator = repos.readingTimeCalculator,
        widgetUpdater = NoopWidgetUpdater,
        refreshPolicy = refreshPolicy,
        dispatchersProvider = dispatchersProvider,
      )

    val localSyncCoordinator =
      LocalSyncCoordinator(
        feedFetcher = feedFetcher,
        feedRepository = repos.feedRepository,
        postRepository = repos.postRepository,
        widgetUpdater = NoopWidgetUpdater,
        dispatchersProvider = dispatchersProvider,
        observableActiveSource = ObservableActiveSource(),
        settingsRepository = settingsRepository,
        refreshPolicy = refreshPolicy,
        postContentRepository = postContentRepository,
        fullArticleFetcher = fullArticleFetcher,
        hostRateLimiter = HostRateLimiter(),
      )

    val tokenProvider = FakeTokenProvider()
    val dropboxProvider =
      DropboxCloudServiceProvider(
        httpClient = httpClient,
        tokenProvider = tokenProvider,
        onSignOut = {},
      )
    val googleDriveProvider =
      GoogleDriveCloudServiceProvider(
        httpClient = httpClient,
        tokenProvider = tokenProvider,
        onSignOut = {},
      )

    dropboxCoordinator =
      DropboxSyncCoordinator(
        fileCloudSyncService = fileCloudSyncService,
        dropboxSyncProvider = dropboxProvider,
        localSyncCoordinator = localSyncCoordinator,
        refreshPolicy = refreshPolicy,
      )
    googleDriveCoordinator =
      GoogleDriveSyncCoordinator(
        fileCloudSyncService = fileCloudSyncService,
        googleDriveSyncProvider = googleDriveProvider,
        localSyncCoordinator = localSyncCoordinator,
        refreshPolicy = refreshPolicy,
      )
  }

  @AfterTest
  fun tearDown() {
    driver.close()
  }

  @Test
  fun dropboxSyncTransitionsToErrorOnUnexpectedException() = runTest {
    injectedFailure = IllegalStateException("DataStore read failure")

    assertFalse(dropboxCoordinator.pull(isManual = true))
    assertIs<SyncState.Error>(dropboxCoordinator.syncState.value)

    assertFalse(dropboxCoordinator.pullBackground())
    assertIs<SyncState.Error>(dropboxCoordinator.syncState.value)

    assertFalse(dropboxCoordinator.push())
    assertIs<SyncState.Error>(dropboxCoordinator.syncState.value)
  }

  @Test
  fun googleDriveSyncTransitionsToErrorOnUnexpectedException() = runTest {
    injectedFailure = IllegalStateException("DataStore read failure")

    assertFalse(googleDriveCoordinator.pull(isManual = true))
    assertIs<SyncState.Error>(googleDriveCoordinator.syncState.value)

    assertFalse(googleDriveCoordinator.pullBackground())
    assertIs<SyncState.Error>(googleDriveCoordinator.syncState.value)

    assertFalse(googleDriveCoordinator.push())
    assertIs<SyncState.Error>(googleDriveCoordinator.syncState.value)
  }

  @Test
  fun cloudFileCoordinatorsResetToIdleOnCancellation() = runTest {
    injectedFailure = CancellationException("Cancelled")

    assertFailsWith<CancellationException> { dropboxCoordinator.pull(isManual = false) }
    assertEquals(SyncState.Idle, dropboxCoordinator.syncState.value)

    assertFailsWith<CancellationException> { googleDriveCoordinator.pullBackground() }
    assertEquals(SyncState.Idle, googleDriveCoordinator.syncState.value)
  }

  @Test
  fun cloudFileCoordinatorsSurfaceOAuthSessionExpiredAsSyncError() = runTest {
    injectedFailure = null

    assertFalse(dropboxCoordinator.push())
    val dropboxError = assertIs<SyncState.Error>(dropboxCoordinator.syncState.value)
    assertIs<OAuthSessionExpiredException>(dropboxError.exception)

    assertFalse(googleDriveCoordinator.push())
    val googleDriveError = assertIs<SyncState.Error>(googleDriveCoordinator.syncState.value)
    assertIs<OAuthSessionExpiredException>(googleDriveError.exception)
  }
}
