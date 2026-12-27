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
import dev.sasikanth.rss.reader.core.model.local.ServiceType
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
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
import dev.sasikanth.rss.reader.data.repository.UserRepository
import dev.sasikanth.rss.reader.data.security.SecureStorage
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.resources.Resources
import io.ktor.client.request.post
import io.ktor.http.isSuccess
import java.util.concurrent.TimeUnit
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.runBlocking

@OptIn(ExperimentalCoroutinesApi::class)
class NextcloudNewsEndToEndTest {

  private class InMemoryPreferencesDataStore(initial: Preferences = emptyPreferences()) :
    DataStore<Preferences> {
    private val state = MutableStateFlow(initial)
    override val data: Flow<Preferences> = state

    override suspend fun updateData(
      transform: suspend (t: Preferences) -> Preferences
    ): Preferences = state.updateAndGet { current -> transform(current) }
  }

  private class InMemorySecureStorage : SecureStorage {
    private val entries = mutableMapOf<String, String>()

    override suspend fun get(key: String): String? = entries[key]

    override suspend fun put(key: String, value: String) {
      entries[key] = value
    }

    override suspend fun delete(key: String) {
      entries.remove(key)
    }
  }

  private val dbDispatcher = Dispatchers.IO.limitedParallelism(1)
  private val dispatchersProvider =
    object : DispatchersProvider {
      override val main: CoroutineDispatcher = Dispatchers.Unconfined
      override val io: CoroutineDispatcher = Dispatchers.IO
      override val default: CoroutineDispatcher = Dispatchers.Default
      override val databaseRead: CoroutineDispatcher = dbDispatcher
      override val databaseWrite: CoroutineDispatcher = dbDispatcher
    }

  private val dateAdapter =
    object : ColumnAdapter<Instant, Long> {
      override fun decode(databaseValue: Long): Instant =
        Instant.fromEpochMilliseconds(databaseValue)

      override fun encode(value: Instant): Long = value.toEpochMilliseconds()
    }

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var database: ReaderDatabase
  private lateinit var rssRepository: RssRepository
  private lateinit var userRepository: UserRepository
  private lateinit var refreshPolicy: RefreshPolicy
  private lateinit var httpClient: HttpClient
  private lateinit var nextcloudNewsSource: NextcloudNewsSource
  private lateinit var coordinator: NextcloudNewsSyncCoordinator

  @BeforeTest
  fun setUp() {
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

    userRepository =
      UserRepository(
        userQueries = database.userQueries,
        secureStorage = InMemorySecureStorage(),
        dispatchersProvider = dispatchersProvider,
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
    val dataStore = InMemoryPreferencesDataStore()
    val settingsRepository = SettingsRepository(dataStore = dataStore, appInfo = appInfo)
    refreshPolicy = RefreshPolicy(dataStore = dataStore)

    httpClient =
      HttpClient(OkHttp) {
        install(Resources)
        followRedirects = true
        engine {
          config {
            connectTimeout(30, TimeUnit.SECONDS)
            readTimeout(30, TimeUnit.SECONDS)
            writeTimeout(30, TimeUnit.SECONDS)
          }
        }
      }

    nextcloudNewsSource =
      NextcloudNewsSource(
        appHttpClient = httpClient,
        user = { userRepository.currentUser() },
        dispatchersProvider = dispatchersProvider,
      )

    val fullArticleFetcher =
      FullArticleFetcher(
        user = { userRepository.currentUser() },
        httpClient = httpClient,
        minifluxSource =
          MinifluxSource(httpClient, { userRepository.currentUser() }, dispatchersProvider),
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
    httpClient.close()
    driver.close()
  }

  @Test
  fun fullEndToEndSyncAgainstLiveNextcloudNewsServer() = runBlocking {
    val baseUrl =
      System.getenv("NEXTCLOUD_NEWS_E2E_URL")?.takeIf { it.isNotBlank() } ?: return@runBlocking
    val username =
      requireNotNull(System.getenv("NEXTCLOUD_NEWS_E2E_USERNAME")?.takeIf { it.isNotBlank() })
    val password =
      requireNotNull(System.getenv("NEXTCLOUD_NEWS_E2E_PASSWORD")?.takeIf { it.isNotBlank() })
    val feed1Url =
      requireNotNull(System.getenv("NEXTCLOUD_NEWS_E2E_FEED1_URL")?.takeIf { it.isNotBlank() })
    val feed2Url =
      requireNotNull(System.getenv("NEXTCLOUD_NEWS_E2E_FEED2_URL")?.takeIf { it.isNotBlank() })
    val feed3Url =
      requireNotNull(System.getenv("NEXTCLOUD_NEWS_E2E_FEED3_URL")?.takeIf { it.isNotBlank() })
    val feedMutateUrl =
      requireNotNull(
        System.getenv("NEXTCLOUD_NEWS_E2E_FEED_MUTATE_URL")?.takeIf { it.isNotBlank() }
      )
    val updateCmd =
      requireNotNull(System.getenv("NEXTCLOUD_NEWS_E2E_UPDATE_CMD")?.takeIf { it.isNotBlank() })

    // 1. Auth rejection & verification
    assertNull(
      nextcloudNewsSource.verify(
        endpoint = baseUrl,
        username = username,
        password = "invalid-app-password",
      )
    )
    val verified =
      nextcloudNewsSource.verify(endpoint = baseUrl, username = username, password = password)
    assertNotNull(verified)
    assertEquals(username, verified.id)
    assertTrue(verified.version.isNotBlank())

    userRepository.saveUser(
      id = verified.id,
      name = verified.displayName,
      email = verified.email,
      avatarUrl = null,
      token = NextcloudNewsSource.encodeBasicAuth(username, password),
      refreshToken = "",
      serverUrl = NextcloudNewsSource.normalizeServerUrl(baseUrl),
      serviceType = ServiceType.NEXTCLOUD_NEWS,
    )

    // Ensure clean slate on live instance before seeding
    nextcloudNewsSource.feeds().feeds.forEach { nextcloudNewsSource.deleteFeed(it.id) }
    nextcloudNewsSource.folders().forEach { nextcloudNewsSource.deleteFolder(it.id) }

    // 2. Seed remote folder + feed1 inside folder + feed2 at root
    val techFolder = nextcloudNewsSource.addFolder("Tech")
    val remoteFeed1 = nextcloudNewsSource.addFeed(url = feed1Url, folderId = techFolder.id)
    val remoteFeed2 = nextcloudNewsSource.addFeed(url = feed2Url, folderId = null)

    // 3. Initial pull verifies folder, feeds, items, enclosures, authors, and statuses
    assertTrue(coordinator.pull())

    val groupsAfterPull = rssRepository.allFeedGroupsBlocking().filter { !it.isDeleted }
    val techGroup = groupsAfterPull.firstOrNull { it.name == "Tech" }
    assertNotNull(techGroup)
    assertEquals(techFolder.id.toString(), techGroup.remoteId)

    val feedsAfterPull = rssRepository.allFeedsBlocking().filter { !it.isDeleted }
    val feed1Local = feedsAfterPull.firstOrNull { it.link == feed1Url }
    val feed2Local = feedsAfterPull.firstOrNull { it.link == feed2Url }
    assertNotNull(feed1Local)
    assertNotNull(feed2Local)
    assertEquals(remoteFeed1.id.toString(), feed1Local.remoteId)
    assertEquals(remoteFeed2.id.toString(), feed2Local.remoteId)
    assertEquals(listOf(feed1Local.id), techGroup.feedIds)

    val initialPosts = rssRepository.postsWithRemoteIdPaged(limit = 500L, offset = 0L)
    val article1 = initialPosts.firstOrNull { it.title == "Nextcloud E2E Article 1" }
    val article2 = initialPosts.firstOrNull { it.title == "Nextcloud E2E Article 2" }
    val podcastPost = initialPosts.firstOrNull { it.title == "Podcast Episode 1" }
    assertNotNull(article1)
    assertNotNull(article2)
    assertNotNull(podcastPost)
    assertFalse(article1.read)
    assertFalse(article1.bookmarked)
    assertTrue(article1.postDate.toEpochMilliseconds() > 1_700_000_000_000L)
    val article1Content = database.postContentQueries.getByPostId(article1.id).executeAsOne()
    assertTrue(article1Content.authors?.contains("Jane Doe") == true)
    assertEquals("${feed2Url.substringBeforeLast('/')}/ep1.mp3", podcastPost.audioUrl)

    // 4. Local read/unread & bookmark/unbookmark -> push -> verify on live server
    Thread.sleep(20)
    rssRepository.updatePostReadStatus(setOf(article1.id), read = true, recordHistory = true)
    rssRepository.updateBookmarkStatus(setOf(article1.id), bookmarked = true)
    assertTrue(coordinator.push())

    val remoteArticle1Id = article1.remoteId!!.toLong()
    val remoteFeed1ItemsAfterMark =
      nextcloudNewsSource.items(
        type = NextcloudNewsSource.LIST_TYPE_FEED,
        id = remoteFeed1.id,
        getRead = true,
      )
    val remoteArticle1 = remoteFeed1ItemsAfterMark.first { it.id == remoteArticle1Id }
    assertFalse(remoteArticle1.unread)
    assertTrue(remoteArticle1.starred)

    Thread.sleep(20)
    rssRepository.updatePostReadStatus(setOf(article1.id), read = false, recordHistory = false)
    rssRepository.updateBookmarkStatus(setOf(article1.id), bookmarked = false)
    assertTrue(coordinator.push())

    val remoteFeed1ItemsAfterUnmark =
      nextcloudNewsSource.items(
        type = NextcloudNewsSource.LIST_TYPE_FEED,
        id = remoteFeed1.id,
        getRead = true,
      )
    val remoteArticle1Reset = remoteFeed1ItemsAfterUnmark.first { it.id == remoteArticle1Id }
    assertTrue(remoteArticle1Reset.unread)
    assertFalse(remoteArticle1Reset.starred)

    // 5. Remote read + star -> pull -> verify in local DB
    val remoteArticle2Id = article2.remoteId!!.toLong()
    nextcloudNewsSource.markItemsAsRead(listOf(remoteArticle2Id))
    nextcloudNewsSource.starItems(listOf(remoteArticle2Id))
    Thread.sleep(20)
    assertTrue(coordinator.pull())

    val postsAfterRemoteStatus = rssRepository.postsWithRemoteIdPaged(limit = 500L, offset = 0L)
    val article2AfterPull = postsAfterRemoteStatus.first { it.id == article2.id }
    assertTrue(article2AfterPull.read)
    assertTrue(article2AfterPull.bookmarked)

    // 6. Local add feed3, create "Local Group", assign feed3, rename feed2 -> pull -> verify server
    Thread.sleep(20)
    val localFeed3Id =
      rssRepository.upsertFeedWithPosts(
        FeedPayload(
          name = "Science Weekly",
          icon = "",
          description = "",
          homepageLink = "http://feedserver:8090/science",
          link = feed3Url,
          posts = emptyFlow(),
        )
      )
    val localGroupId = rssRepository.createGroup("Local Group")
    rssRepository.addFeedIdsToGroups(setOf(localGroupId), listOf(localFeed3Id))
    rssRepository.updateFeedName(newFeedName = "Feed Two Custom", feedId = feed2Local.id)
    assertTrue(coordinator.pull())

    val foldersAfterCreate = nextcloudNewsSource.folders()
    val remoteLocalGroup = foldersAfterCreate.firstOrNull { it.name == "Local Group" }
    assertNotNull(remoteLocalGroup)

    val feedsAfterPush = nextcloudNewsSource.feeds().feeds
    val remoteFeed3 = feedsAfterPush.firstOrNull { it.url == feed3Url }
    assertNotNull(remoteFeed3)
    assertEquals(remoteLocalGroup.id, remoteFeed3.folderId)
    val remoteFeed2Updated = feedsAfterPush.first { it.id == remoteFeed2.id }
    assertEquals("Feed Two Custom", remoteFeed2Updated.title)

    // 7. Local delete "Local Group" while keeping feed3 -> pull -> verify group deleted and feed3
    // at root
    Thread.sleep(20)
    val groupToDelete = rssRepository.allFeedGroupsBlocking().first { it.id == localGroupId }
    rssRepository.markSourcesAsDeleted(setOf(groupToDelete))
    assertTrue(coordinator.pull())

    assertTrue(nextcloudNewsSource.folders().none { it.id == remoteLocalGroup.id })
    val remoteFeed3AtRoot = nextcloudNewsSource.feeds().feeds.firstOrNull { it.url == feed3Url }
    assertNotNull(remoteFeed3AtRoot)
    assertTrue(remoteFeed3AtRoot.folderId == null || remoteFeed3AtRoot.folderId == 0L)

    // 8. Local delete feed2 -> pull -> verify deleted on live server
    Thread.sleep(20)
    rssRepository.removeFeed(feed2Local.id)
    assertTrue(coordinator.pull())

    assertTrue(nextcloudNewsSource.feeds().feeds.none { it.id == remoteFeed2.id })
    assertTrue(rssRepository.allFeedsBlocking().none { it.id == feed2Local.id })

    // 9. Remote delete feed3, publish new article to feed1, run updater -> pull
    nextcloudNewsSource.deleteFeed(remoteFeed3AtRoot.id)
    val mutateResp1 = httpClient.post(feedMutateUrl)
    assertTrue(
      mutateResp1.status.isSuccess(),
      "Expected /mutate success, got ${mutateResp1.status}",
    )
    runShellCommand(updateCmd)

    Thread.sleep(20)
    assertTrue(coordinator.pull())

    assertTrue(rssRepository.allFeedsBlocking().none { it.link == feed3Url })
    val postsAfterMutate1 = rssRepository.postsWithRemoteIdPaged(limit = 500L, offset = 0L)
    assertNotNull(postsAfterMutate1.firstOrNull { it.title == "Nextcloud E2E Article 3" })

    // 10. Publish another new article to feed1, run updater, single-feed pull(feed1Local.id)
    val mutateResp2 = httpClient.post(feedMutateUrl)
    assertTrue(
      mutateResp2.status.isSuccess(),
      "Expected /mutate success, got ${mutateResp2.status}",
    )
    runShellCommand(updateCmd)

    Thread.sleep(20)
    assertTrue(coordinator.pull(feed1Local.id))

    val postsAfterSingleFeedPull = rssRepository.postsWithRemoteIdPaged(limit = 500L, offset = 0L)
    assertNotNull(postsAfterSingleFeedPull.firstOrNull { it.title == "Nextcloud E2E Article 4" })
  }

  private fun runShellCommand(command: String) {
    val process = ProcessBuilder("sh", "-c", command).redirectErrorStream(true).start()
    val output = process.inputStream.bufferedReader().readText()
    val exitCode = process.waitFor()
    assertEquals(0, exitCode, "Command '$command' failed ($exitCode):\n$output")
  }
}
