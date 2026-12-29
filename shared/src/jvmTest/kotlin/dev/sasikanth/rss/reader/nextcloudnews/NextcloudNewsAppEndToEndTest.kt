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

package dev.sasikanth.rss.reader.nextcloudnews

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import dev.sasikanth.rss.reader.accountselection.AccountSelectionEffect
import dev.sasikanth.rss.reader.accountselection.AccountSelectionEvent
import dev.sasikanth.rss.reader.addfeed.AddFeedEvent
import dev.sasikanth.rss.reader.core.model.local.ServiceType
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.network.nextcloudnews.NextcloudNewsSource
import dev.sasikanth.rss.reader.data.sync.SyncState
import dev.sasikanth.rss.reader.di.ApplicationComponent
import dev.sasikanth.rss.reader.di.DesktopComponent
import dev.sasikanth.rss.reader.di.create
import dev.sasikanth.rss.reader.feed.FeedEvent
import dev.sasikanth.rss.reader.feedhealth.FeedHealthEvent
import dev.sasikanth.rss.reader.home.HomeEvent
import dev.sasikanth.rss.reader.settings.SettingsEvent
import dev.sasikanth.rss.reader.settings.SettingsState
import java.io.File
import java.net.URI
import java.net.http.HttpClient as JdkHttpClient
import java.net.http.HttpRequest as JdkHttpRequest
import java.net.http.HttpResponse as JdkHttpResponse
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class NextcloudNewsAppEndToEndTest {

  @Test
  fun fullTwineAppIntegrationEndToEndWithLiveNextcloudNewsServer() = runBlocking {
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

    val tempHome = Files.createTempDirectory("twine-nc-app-e2e").toFile()
    val previousHome = System.getProperty("user.home")
    val viewModelStore = ViewModelStore()
    fun <T : ViewModel> registerVm(key: String, viewModel: T): T =
      viewModel.also { viewModelStore.put(key, it) }

    System.setProperty("user.home", tempHome.absolutePath)
    Dispatchers.setMain(Dispatchers.Default)
    try {
      val appComponent = ApplicationComponent::class.create()
      val desktopComponent = DesktopComponent::class.create(appComponent)
      val feedRepository = appComponent.feedRepository
      val feedGroupRepository = appComponent.feedGroupRepository
      val postRepository = appComponent.postRepository
      val syncRepository = appComponent.syncRepository
      val settingsRepository = appComponent.settingsRepository
      val syncCoordinator = appComponent.syncCoordinator
      val userRepository = desktopComponent.userRepository
      val nextcloudNewsSource = desktopComponent.nextcloudNewsSource

      // 1. Account selection flow routes to Nextcloud News login screen
      val accountSelectionVm =
        registerVm("accountSelection", desktopComponent.accountSelectionViewModel())
      val nextcloudProvider =
        accountSelectionVm.availableProviders.firstOrNull {
          it.cloudService == ServiceType.NEXTCLOUD_NEWS
        }
      assertNotNull(nextcloudProvider)
      awaitUntil("subscription status loaded") { accountSelectionVm.state.value.isSubscribed }

      val accountEffects = mutableListOf<AccountSelectionEffect>()
      val effectsJob =
        launch(start = CoroutineStart.UNDISPATCHED) {
          accountSelectionVm.effects.collect { accountEffects += it }
        }
      accountSelectionVm.dispatch(AccountSelectionEvent.CloudServiceClicked(nextcloudProvider))
      awaitUntil("OpenNextcloudNewsLogin effect") {
        AccountSelectionEffect.OpenNextcloudNewsLogin in accountEffects
      }
      effectsJob.cancel()

      // 2. Login ViewModel rejects bad password, clears stale local data, and persists credentials
      feedRepository.upsertFeedWithPosts(
        FeedPayload(
          name = "Stale Local Feed",
          icon = "",
          description = "",
          homepageLink = "https://stale.example.com",
          link = "https://stale.example.com/rss.xml",
          posts = emptyFlow(),
        )
      )
      assertEquals(1, feedRepository.allFeedsBlocking().size)

      val loginVm = registerVm("login", desktopComponent.nextcloudNewsLoginViewModel())
      loginVm.onEvent(NextcloudNewsLoginEvent.OnUrlChanged(baseUrl))
      loginVm.onEvent(NextcloudNewsLoginEvent.OnUsernameChanged(username))
      loginVm.onEvent(NextcloudNewsLoginEvent.OnPasswordChanged("wrong-password"))
      loginVm.onEvent(NextcloudNewsLoginEvent.OnLoginClicked)
      awaitUntil("login failed error") {
        loginVm.state.value.error == NextcloudNewsLoginError.LoginFailed
      }

      val subpathInputUrl = "${baseUrl.trimEnd('/')}/index.php/apps/news"
      loginVm.onEvent(NextcloudNewsLoginEvent.OnUrlChanged(subpathInputUrl))
      loginVm.onEvent(NextcloudNewsLoginEvent.OnUsernameChanged(username))
      loginVm.onEvent(NextcloudNewsLoginEvent.OnPasswordChanged(password))
      loginVm.onEvent(NextcloudNewsLoginEvent.OnLoginClicked)
      awaitUntil("login confirmation dialog") { loginVm.state.value.showConfirmationDialog }

      loginVm.onEvent(NextcloudNewsLoginEvent.OnConfirmClearDataClicked)
      awaitUntil("login success") { loginVm.state.value.loginSuccess }
      assertEquals("", loginVm.state.value.password)
      assertTrue(feedRepository.allFeedsBlocking().isEmpty())

      val savedUser = userRepository.currentUser()
      assertNotNull(savedUser)
      assertEquals(ServiceType.NEXTCLOUD_NEWS, savedUser.serviceType)
      assertEquals(NextcloudNewsSource.normalizeServerUrl(baseUrl), savedUser.serverUrl)
      assertTrue(File(tempHome, ".twine").exists())
      awaitUntil("onboarding completed") { settingsRepository.isOnboardingDone.first() }

      // 3. Seed live Nextcloud News server and trigger initial sync through SettingsViewModel
      nextcloudNewsSource.feeds().feeds.forEach { nextcloudNewsSource.deleteFeed(it.id) }
      nextcloudNewsSource.folders().forEach { nextcloudNewsSource.deleteFolder(it.id) }

      val techFolder = nextcloudNewsSource.addFolder("Tech")
      val remoteFeed1 = nextcloudNewsSource.addFeed(url = feed1Url, folderId = techFolder.id)
      val remoteFeed2 = nextcloudNewsSource.addFeed(url = feed2Url, folderId = null)

      val settingsVm = registerVm("settings", desktopComponent.settingsViewModel())
      awaitUntil("settings shows signed-in Nextcloud News user") {
        settingsVm.state.value.hasCloudServiceSignedIn &&
          settingsVm.state.value.signedInService == ServiceType.NEXTCLOUD_NEWS
      }

      settingsVm.dispatch(SettingsEvent.TriggerSync)
      awaitUntil("settings initial sync success") {
        settingsVm.state.value.syncProgress == SettingsState.SyncProgress.Success &&
          settingsVm.state.value.lastSyncedAt != null
      }

      val groupsAfterSync = feedGroupRepository.allFeedGroupsBlocking().filter { !it.isDeleted }
      val techGroup = groupsAfterSync.firstOrNull { it.name == "Tech" }
      assertNotNull(techGroup)

      val feedsAfterSync = feedRepository.allFeedsBlocking().filter { !it.isDeleted }
      val feed1Local = feedsAfterSync.firstOrNull { it.link == feed1Url }
      val feed2Local = feedsAfterSync.firstOrNull { it.link == feed2Url }
      assertNotNull(feed1Local)
      assertNotNull(feed2Local)
      assertEquals(remoteFeed1.id.toString(), feed1Local.remoteId)
      assertEquals(remoteFeed2.id.toString(), feed2Local.remoteId)
      assertEquals(listOf(feed1Local.id), techGroup.feedIds)

      val syncedPosts = syncRepository.postsWithRemoteIdPaged(limit = 500L, offset = 0L)
      val article1 = syncedPosts.firstOrNull { it.title == "Nextcloud E2E Article 1" }
      val article2 = syncedPosts.firstOrNull { it.title == "Nextcloud E2E Article 2" }
      val podcastPost = syncedPosts.firstOrNull { it.title == "Podcast Episode 1" }
      assertNotNull(article1)
      assertNotNull(article2)
      assertNotNull(podcastPost)

      // 4. HomeViewModel local read/bookmark push + swipe-to-refresh pull of remote status
      val homeVm = registerVm("home", desktopComponent.homeViewModel())
      delay(25)
      homeVm.dispatch(HomeEvent.UpdatePostReadStatus(article1.id, updatedReadStatus = true))
      awaitUntil("article1 marked read locally") {
        postRepository.postOrNull(article1.id)?.read == true
      }

      val resolvedArticle1 = postRepository.resolvedPostById(article1.id)
      assertNotNull(resolvedArticle1)
      homeVm.dispatch(HomeEvent.OnPostBookmarkClick(resolvedArticle1))
      awaitUntil("article1 bookmarked locally") {
        postRepository.postOrNull(article1.id)?.bookmarked == true
      }

      delay(25)
      assertTrue(syncCoordinator.push())
      val remoteArticle1Id = article1.remoteId!!.toLong()
      val remoteArticle1AfterPush =
        nextcloudNewsSource
          .items(type = NextcloudNewsSource.LIST_TYPE_FEED, id = remoteFeed1.id, getRead = true)
          .first { it.id == remoteArticle1Id }
      assertFalse(remoteArticle1AfterPush.unread)
      assertTrue(remoteArticle1AfterPush.starred)

      val remoteArticle2Id = article2.remoteId!!.toLong()
      nextcloudNewsSource.markItemsAsRead(listOf(remoteArticle2Id))
      nextcloudNewsSource.starItems(listOf(remoteArticle2Id))
      delay(25)

      homeVm.dispatch(HomeEvent.OnSwipeToRefresh)
      awaitUntil("article2 remote read and starred pulled via Home swipe refresh") {
        syncCoordinator.syncState.value !is SyncState.InProgress &&
          postRepository.postOrNull(article2.id)?.let { it.read && it.bookmarked } == true
      }

      // 5. AddFeedViewModel fetches live feed3 URL, creates group, pushes custom title & group
      val addFeedVm = registerVm("addFeed", desktopComponent.addFeedViewModel())
      delay(25)
      addFeedVm.dispatch(
        AddFeedEvent.AddFeedClicked(feedLink = feed3Url, name = "My Custom Science")
      )
      awaitUntil("feed3 added locally via FeedFetcher") {
        addFeedVm.state.value.addedFeed != null &&
          feedRepository.allFeedsBlocking().any { it.link == feed3Url }
      }
      assertNull(addFeedVm.state.value.error)

      addFeedVm.dispatch(AddFeedEvent.CreateGroup("App Group"))
      awaitUntil("App Group selected") {
        addFeedVm.state.value.selectedFeedGroups.any { it.name == "App Group" }
      }

      delay(25)
      addFeedVm.dispatch(AddFeedEvent.DoneClicked)
      awaitUntil("AddFeed DoneClicked completed") { addFeedVm.state.value.goBack }

      awaitUntil("App Group and custom-titled feed3 pushed to Nextcloud News") {
        val remoteAppGroup = nextcloudNewsSource.folders().firstOrNull { it.name == "App Group" }
        val remoteFeed3 = nextcloudNewsSource.feeds().feeds.firstOrNull { it.url == feed3Url }
        remoteAppGroup != null &&
          remoteFeed3 != null &&
          remoteFeed3.folderId == remoteAppGroup.id &&
          remoteFeed3.title == "My Custom Science"
      }

      assertTrue(syncCoordinator.pull())
      val feed3AfterPull = feedRepository.allFeedsBlocking().first { it.link == feed3Url }
      assertEquals("My Custom Science", feed3AfterPull.name)
      assertNotNull(feed3AfterPull.remoteId)
      val sciencePosts =
        syncRepository.postsWithRemoteIdPaged(limit = 500L, offset = 0L).filter {
          it.title == "Science Discovery 1"
        }
      assertEquals(1, sciencePosts.size)
      assertNotNull(sciencePosts.single().remoteId)

      // 6. FeedViewModel (rename, capability flags, delete) and FeedHealthViewModel (retry)
      val feed2Vm =
        registerVm(
          "feed2",
          desktopComponent.feedViewModel(SavedStateHandle(mapOf("feedId" to feed2Local.id))),
        )
      awaitUntil("FeedViewModel loaded") {
        feed2Vm.state.value.feed != null &&
          feed2Vm.state.value.serviceType == ServiceType.NEXTCLOUD_NEWS
      }
      assertFalse(feed2Vm.state.value.canEditFeedUrl)
      assertFalse(feed2Vm.state.value.canPauseFeed)
      assertFalse(feed2Vm.state.value.isServerManagedWithoutHealth)

      delay(25)
      feed2Vm.dispatch(FeedEvent.OnFeedNameChanged("Podcast Renamed", feed2Local.id))
      awaitUntil("feed2 renamed locally") {
        feedRepository.feed(feed2Local.id)?.name == "Podcast Renamed"
      }

      delay(25)
      assertTrue(syncCoordinator.pull())
      val remoteFeed2Renamed = nextcloudNewsSource.feeds().feeds.first { it.id == remoteFeed2.id }
      assertEquals("Podcast Renamed", remoteFeed2Renamed.title)

      val feedHealthVm = registerVm("feedHealth", desktopComponent.feedHealthViewModel())
      awaitUntil("FeedHealthViewModel loaded") {
        feedHealthVm.state.value.isLoaded &&
          feedHealthVm.state.value.serviceType == ServiceType.NEXTCLOUD_NEWS
      }
      assertFalse(feedHealthVm.state.value.canPauseFeeds)
      assertTrue(feedHealthVm.state.value.canRetryFeeds)
      assertFalse(feedHealthVm.state.value.isServerManagedWithoutHealth)

      postHttp(feedMutateUrl)
      runShellCommand(updateCmd)
      delay(25)

      feedHealthVm.dispatch(FeedHealthEvent.RetryFeed(feed1Local.id))
      awaitUntil("new feed1 article fetched via FeedHealth RetryFeed") {
        feed1Local.id !in feedHealthVm.state.value.retryingFeedIds &&
          syncRepository.postsWithRemoteIdPaged(limit = 500L, offset = 0L).any {
            it.title == "Nextcloud E2E Article 3"
          }
      }

      delay(25)
      feed2Vm.dispatch(FeedEvent.RemoveFeedClicked)
      awaitUntil("FeedViewModel sheet dismissed after delete") { feed2Vm.state.value.dismissSheet }

      delay(25)
      assertTrue(syncCoordinator.pull())
      assertTrue(nextcloudNewsSource.feeds().feeds.none { it.id == remoteFeed2.id })

      // 7. Sign out clears user and local data
      settingsVm.dispatch(SettingsEvent.SignOutClicked)
      awaitUntil("signed out via SettingsViewModel") {
        !settingsVm.state.value.hasCloudServiceSignedIn &&
          settingsVm.state.value.signedInService == null &&
          userRepository.currentUser() == null &&
          feedRepository.allFeedsBlocking().isEmpty()
      }
    } finally {
      viewModelStore.clear()
      Dispatchers.resetMain()
      if (previousHome != null) {
        System.setProperty("user.home", previousHome)
      } else {
        System.clearProperty("user.home")
      }
      runCatching { tempHome.deleteRecursively() }
    }
  }

  private suspend fun awaitUntil(
    description: String,
    timeoutMs: Long = 30_000L,
    predicate: suspend () -> Boolean,
  ) {
    val start = System.currentTimeMillis()
    while (System.currentTimeMillis() - start < timeoutMs) {
      if (predicate()) return
      delay(100)
    }
    throw AssertionError("Timed out after ${timeoutMs}ms waiting for: $description")
  }

  private fun postHttp(url: String) {
    val client = JdkHttpClient.newHttpClient()
    val request =
      JdkHttpRequest.newBuilder()
        .uri(URI.create(url))
        .POST(JdkHttpRequest.BodyPublishers.noBody())
        .build()
    val response = client.send(request, JdkHttpResponse.BodyHandlers.ofString())
    assertTrue(
      response.statusCode() in 200..299,
      "POST $url failed with ${response.statusCode()}: ${response.body()}",
    )
  }

  private fun runShellCommand(command: String) {
    val process = ProcessBuilder("sh", "-c", command).redirectErrorStream(true).start()
    val output = process.inputStream.bufferedReader().readText()
    val exitCode = process.waitFor()
    assertEquals(0, exitCode, "Command '$command' failed ($exitCode):\n$output")
  }
}
