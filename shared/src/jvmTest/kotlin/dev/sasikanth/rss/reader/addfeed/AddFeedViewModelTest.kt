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

package dev.sasikanth.rss.reader.addfeed

import androidx.lifecycle.ViewModelStore
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.network.FullArticleFetcher
import dev.sasikanth.rss.reader.core.network.fetcher.FeedFetcher
import dev.sasikanth.rss.reader.core.network.fetcher.FeedUrlResolver
import dev.sasikanth.rss.reader.core.network.localnetwork.NoOpLocalNetworkPermissionManager
import dev.sasikanth.rss.reader.core.network.miniflux.MinifluxSource
import dev.sasikanth.rss.reader.core.network.parser.common.ArticleHtmlParser
import dev.sasikanth.rss.reader.core.network.parser.json.JsonFeedParser
import dev.sasikanth.rss.reader.core.network.parser.xml.AtomContentParser
import dev.sasikanth.rss.reader.core.network.parser.xml.RDFContentParser
import dev.sasikanth.rss.reader.core.network.parser.xml.RSSContentParser
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser
import dev.sasikanth.rss.reader.di.ApplicationComponent
import dev.sasikanth.rss.reader.di.create
import dev.sasikanth.rss.reader.notifications.Notifier
import dev.sasikanth.rss.reader.util.DefaultDispatchersProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class AddFeedViewModelTest {

  @Test
  fun addingFeedWithGlobalNotificationsOffShowsEffectiveToggleOffWhilePreservingFeedDefault() =
    withTestEnvironment(permissionGranted = true) { env ->
      assertFalse(env.appComponent.settingsRepository.enableNotifications.first())

      val viewModel = env.createViewModel()
      viewModel.dispatch(AddFeedEvent.AddFeedClicked(feedLink = FEED_URL, name = null))

      awaitUntil("feed added") { viewModel.state.value.addedFeed != null }

      val state = viewModel.state.value
      val addedFeed = assertNotNull(state.addedFeed)
      assertFalse(state.globalNotificationsEnabled)
      assertTrue(addedFeed.enableNotifications)
      assertFalse(state.globalNotificationsEnabled && addedFeed.enableNotifications)

      val storedFeed = env.appComponent.feedRepository.feedWithUnreadCountBlocking(addedFeed.id)
      assertTrue(storedFeed.enableNotifications)
      assertEquals(0, env.notifier.permissionRequests)
    }

  @Test
  fun togglingNotificationsOffWithGlobalNotificationsOnDisablesFeedOnlyWithoutRequestingPermission() =
    withTestEnvironment(permissionGranted = true) { env ->
      env.appComponent.settingsRepository.toggleNotifications(true)

      val viewModel = env.createViewModel()
      viewModel.dispatch(AddFeedEvent.AddFeedClicked(feedLink = FEED_URL, name = null))

      awaitUntil("feed added with global notifications on") {
        viewModel.state.value.addedFeed != null && viewModel.state.value.globalNotificationsEnabled
      }

      val initialAddedFeed = assertNotNull(viewModel.state.value.addedFeed)
      assertTrue(
        viewModel.state.value.globalNotificationsEnabled && initialAddedFeed.enableNotifications
      )

      viewModel.dispatch(AddFeedEvent.NotificationsToggled(false))

      awaitUntil("addedFeed notifications toggled off") {
        viewModel.state.value.addedFeed?.enableNotifications == false &&
          !env.appComponent.feedRepository
            .feedWithUnreadCountBlocking(initialAddedFeed.id)
            .enableNotifications
      }

      assertTrue(env.appComponent.settingsRepository.enableNotifications.first())
      assertTrue(viewModel.state.value.globalNotificationsEnabled)
      assertEquals(0, env.notifier.permissionRequests)
    }

  @Test
  fun togglingNotificationsOnWithGlobalOffAndPermissionGrantedEnablesGlobalAndSelectedFeedOnly() =
    withTestEnvironment(permissionGranted = true) { env ->
      val existingFeedId =
        env.appComponent.feedRepository.upsertFeedWithPosts(
          feedPayload =
            FeedPayload(
              name = "Existing Feed",
              icon = "",
              description = "",
              homepageLink = "https://existing.example",
              link = "https://existing.example/feed.xml",
              posts = emptyFlow(),
            ),
          enableNotifications = true,
        )

      val viewModel = env.createViewModel()
      viewModel.dispatch(AddFeedEvent.AddFeedClicked(feedLink = FEED_URL, name = null))

      awaitUntil("feed added") { viewModel.state.value.addedFeed != null }
      val addedFeed = assertNotNull(viewModel.state.value.addedFeed)

      viewModel.dispatch(AddFeedEvent.NotificationsToggled(true))

      awaitUntil("global notifications enabled for selected feed") {
        viewModel.state.value.globalNotificationsEnabled &&
          viewModel.state.value.addedFeed?.enableNotifications == true &&
          env.appComponent.settingsRepository.enableNotifications.first()
      }

      assertEquals(1, env.notifier.permissionRequests)
      assertFalse(
        env.appComponent.feedRepository
          .feedWithUnreadCountBlocking(existingFeedId)
          .enableNotifications
      )
      assertTrue(
        env.appComponent.feedRepository
          .feedWithUnreadCountBlocking(addedFeed.id)
          .enableNotifications
      )
    }

  @Test
  fun togglingNotificationsOnWithGlobalOffAndPermissionDeniedLeavesNotificationsOff() =
    withTestEnvironment(permissionGranted = false) { env ->
      val existingFeedId =
        env.appComponent.feedRepository.upsertFeedWithPosts(
          feedPayload =
            FeedPayload(
              name = "Existing Feed",
              icon = "",
              description = "",
              homepageLink = "https://existing.example",
              link = "https://existing.example/feed.xml",
              posts = emptyFlow(),
            ),
          enableNotifications = true,
        )

      val viewModel = env.createViewModel()
      viewModel.dispatch(AddFeedEvent.AddFeedClicked(feedLink = FEED_URL, name = null))

      awaitUntil("feed added") { viewModel.state.value.addedFeed != null }
      val addedFeed = assertNotNull(viewModel.state.value.addedFeed)

      viewModel.dispatch(AddFeedEvent.NotificationsToggled(true))

      awaitUntil("permission requested") { env.notifier.permissionRequests == 1 }
      delay(100)

      val state = viewModel.state.value
      assertFalse(state.globalNotificationsEnabled)
      assertFalse(
        state.globalNotificationsEnabled && assertNotNull(state.addedFeed).enableNotifications
      )
      assertFalse(env.appComponent.settingsRepository.enableNotifications.first())
      assertTrue(
        env.appComponent.feedRepository
          .feedWithUnreadCountBlocking(existingFeedId)
          .enableNotifications
      )
      assertTrue(
        env.appComponent.feedRepository
          .feedWithUnreadCountBlocking(addedFeed.id)
          .enableNotifications
      )
    }

  private fun withTestEnvironment(
    permissionGranted: Boolean,
    block: suspend (TestEnvironment) -> Unit,
  ) = runBlocking {
    val tempHome = Files.createTempDirectory("add-feed-vm-test").toFile()
    val previousHome = System.getProperty("user.home")
    val viewModelStore = ViewModelStore()

    System.setProperty("user.home", tempHome.absolutePath)
    Dispatchers.setMain(Dispatchers.Default)

    try {
      val appComponent = ApplicationComponent::class.create()
      val notifier = FakeNotifier(permissionGranted = permissionGranted)
      val feedFetcher = createMockFeedFetcher()
      val env =
        TestEnvironment(
          appComponent = appComponent,
          notifier = notifier,
          createViewModel = {
            AddFeedViewModel(
                feedRepository = appComponent.feedRepository,
                feedGroupRepository = appComponent.feedGroupRepository,
                feedFetcher = feedFetcher,
                syncCoordinator = appComponent.syncCoordinator,
                settingsRepository = appComponent.settingsRepository,
                refreshPolicy = appComponent.refreshPolicy,
                localNetworkPermissionManager = NoOpLocalNetworkPermissionManager(),
                notifier = notifier,
              )
              .also { viewModelStore.put("addFeed", it) }
          },
        )
      block(env)
    } finally {
      viewModelStore.clear()
      delay(50)
      Dispatchers.resetMain()
      if (previousHome != null) {
        System.setProperty("user.home", previousHome)
      } else {
        System.clearProperty("user.home")
      }
      runCatching { tempHome.deleteRecursively() }
    }
  }

  private fun createMockFeedFetcher(): FeedFetcher {
    val dispatchersProvider = DefaultDispatchersProvider()
    val articleHtmlParser = ArticleHtmlParser()
    val httpClient =
      HttpClient(MockEngine) {
        engine {
          dispatcher = dispatchersProvider.io
          addHandler {
            respond(
              content = ByteReadChannel(RSS_XML.toByteArray()),
              status = HttpStatusCode.OK,
              headers = headersOf(HttpHeaders.ContentType, "application/rss+xml"),
            )
          }
        }
      }
    val user: suspend () -> Nothing? = { null }

    return FeedFetcher(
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
  }

  private suspend fun awaitUntil(
    description: String,
    timeoutMs: Long = 10_000L,
    predicate: suspend () -> Boolean,
  ) {
    val start = System.currentTimeMillis()
    while (System.currentTimeMillis() - start < timeoutMs) {
      if (predicate()) return
      delay(25)
    }
    error("Timed out after ${timeoutMs}ms waiting for: $description")
  }

  private class TestEnvironment(
    val appComponent: ApplicationComponent,
    val notifier: FakeNotifier,
    val createViewModel: () -> AddFeedViewModel,
  )

  private class FakeNotifier(private val permissionGranted: Boolean) : Notifier {
    var permissionRequests: Int = 0
      private set

    override suspend fun show(
      title: String,
      content: String,
      notificationId: Int,
      groupId: String?,
      isSummary: Boolean,
      playSound: Boolean,
    ) = Unit

    override suspend fun requestPermission(): Boolean {
      permissionRequests += 1
      return permissionGranted
    }

    override fun openSettings() = Unit
  }

  private companion object {
    private const val FEED_URL = "https://example.com/feed.xml"

    private val RSS_XML =
      """
      <?xml version="1.0" encoding="UTF-8"?>
      <rss version="2.0">
        <channel>
          <title>Example Feed</title>
          <link>https://example.com</link>
          <description>Example description</description>
        </channel>
      </rss>
      """
        .trimIndent()
  }
}
