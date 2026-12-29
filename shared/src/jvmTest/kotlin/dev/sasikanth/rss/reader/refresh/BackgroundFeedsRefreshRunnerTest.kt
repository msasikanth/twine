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

package dev.sasikanth.rss.reader.refresh

import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.model.remote.PostPayload
import dev.sasikanth.rss.reader.data.sync.SyncCoordinator
import dev.sasikanth.rss.reader.data.sync.SyncState
import dev.sasikanth.rss.reader.data.sync.utils.NewArticleNotifier
import dev.sasikanth.rss.reader.di.ApplicationComponent
import dev.sasikanth.rss.reader.di.create
import dev.sasikanth.rss.reader.notifications.Notifier
import java.nio.file.Files
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking

class BackgroundFeedsRefreshRunnerTest {

  @Test
  fun skipsPullWhenAutoSyncDisabled() = runBlocking {
    withTestEnv { env ->
      env.appComponent.settingsRepository.toggleAutoSync(false)
      val runner = env.createRunner()

      val result = env.runRefresh(runner)

      assertTrue(result)
      assertEquals(0, env.syncCoordinator.pullBackgroundCalls)
      assertTrue(env.notifier.shown.isEmpty())
    }
  }

  @Test
  fun respectsFifteenMinuteCooldownAndNotifiesWithoutRenotifying() = runBlocking {
    withTestEnv { env ->
      env.appComponent.settingsRepository.toggleNotifications(true)
      val feedId =
        env.appComponent.feedRepository.upsertFeedWithPosts(
          feedPayload =
            FeedPayload(
              name = "Tech Feed",
              icon = "",
              description = "",
              homepageLink = "https://tech.example",
              link = "https://tech.example/feed.xml",
              posts = emptyFlow(),
            ),
          enableNotifications = true,
        )

      // Within 15-minute cooldown: skipped
      env.appComponent.refreshPolicy.updateLastSyncedAt()
      val runner = env.createRunner()
      assertTrue(env.runRefresh(runner))
      assertEquals(0, env.syncCoordinator.pullBackgroundCalls)

      // Beyond 15-minute cooldown (using expired cooldown threshold = 0.minutes to verify flow)
      env.syncCoordinator.onPullBackground = {
        val nowMs = Clock.System.now().toEpochMilliseconds()
        env.appComponent.feedRepository.upsertFeedWithPosts(
          feedPayload =
            FeedPayload(
              name = "Tech Feed",
              icon = "",
              description = "",
              homepageLink = "https://tech.example",
              link = "https://tech.example/feed.xml",
              posts =
                flowOf(
                  PostPayload(
                    title = "Background Post",
                    link = "https://tech.example/bg-post",
                    description = "Body",
                    rawContent = "<p>Body</p>",
                    fullContent = null,
                    imageUrl = null,
                    audioUrl = null,
                    date = nowMs,
                    commentsLink = null,
                    isDateParsedCorrectly = true,
                  )
                ),
            ),
          feedId = feedId,
          updateFeed = false,
        )
        env.appComponent.refreshPolicy.updateLastSyncedAt()
        true
      }

      delay(10)
      assertTrue(
        runner.refresh(
          cooldown = 0.minutes,
          title = { count -> "$count new" },
          content = { "New articles" },
          perFeedTitle = { feedName, count -> "$feedName: $count" },
        )
      )
      assertEquals(1, env.syncCoordinator.pullBackgroundCalls)
      assertEquals(1, env.notifier.shown.size)

      // Second cycle with no new posts uses updated lastSyncedAt watermark and does not re-notify
      env.syncCoordinator.onPullBackground = {
        env.appComponent.refreshPolicy.updateLastSyncedAt()
        true
      }
      delay(10)
      assertTrue(
        runner.refresh(
          cooldown = 0.minutes,
          title = { count -> "$count new" },
          content = { "New articles" },
          perFeedTitle = { feedName, count -> "$feedName: $count" },
        )
      )
      assertEquals(2, env.syncCoordinator.pullBackgroundCalls)
      assertEquals(1, env.notifier.shown.size)
    }
  }

  @Test
  fun skipsNotificationsOnInitialSyncWhenNoWatermarkExists() = runBlocking {
    withTestEnv { env ->
      env.appComponent.settingsRepository.toggleNotifications(true)
      val feedId =
        env.appComponent.feedRepository.upsertFeedWithPosts(
          feedPayload =
            FeedPayload(
              name = "Tech Feed",
              icon = "",
              description = "",
              homepageLink = "https://tech.example",
              link = "https://tech.example/feed.xml",
              posts = emptyFlow(),
            ),
          enableNotifications = true,
        )

      env.syncCoordinator.onPullBackground = {
        val nowMs = Clock.System.now().toEpochMilliseconds()
        env.appComponent.feedRepository.upsertFeedWithPosts(
          feedPayload =
            FeedPayload(
              name = "Tech Feed",
              icon = "",
              description = "",
              homepageLink = "https://tech.example",
              link = "https://tech.example/feed.xml",
              posts =
                flowOf(
                  PostPayload(
                    title = "Initial Import Post",
                    link = "https://tech.example/initial-import",
                    description = "Body",
                    rawContent = "<p>Body</p>",
                    fullContent = null,
                    imageUrl = null,
                    audioUrl = null,
                    date = nowMs,
                    commentsLink = null,
                    isDateParsedCorrectly = true,
                  )
                ),
            ),
          feedId = feedId,
          updateFeed = false,
        )
        env.appComponent.refreshPolicy.updateLastSyncedAt()
        true
      }

      val runner = env.createRunner()
      assertTrue(env.runRefresh(runner))
      assertEquals(1, env.syncCoordinator.pullBackgroundCalls)
      assertTrue(env.notifier.shown.isEmpty())
    }
  }

  @Test
  fun cancellationMidPullStillNotifiesAlreadyCommittedPostsWithoutRenotifying() = runBlocking {
    withTestEnv { env ->
      env.appComponent.settingsRepository.toggleNotifications(true)
      val feedId =
        env.appComponent.feedRepository.upsertFeedWithPosts(
          feedPayload =
            FeedPayload(
              name = "Tech Feed",
              icon = "",
              description = "",
              homepageLink = "https://tech.example",
              link = "https://tech.example/feed.xml",
              posts = emptyFlow(),
            ),
          enableNotifications = true,
        )

      // Seed a prior sync watermark before the cancelled background run.
      env.appComponent.refreshPolicy.updateLastSyncedAt()
      delay(10)

      env.syncCoordinator.onPullBackground = {
        val nowMs = Clock.System.now().toEpochMilliseconds()
        env.appComponent.feedRepository.upsertFeedWithPosts(
          feedPayload =
            FeedPayload(
              name = "Tech Feed",
              icon = "",
              description = "",
              homepageLink = "https://tech.example",
              link = "https://tech.example/feed.xml",
              posts =
                flowOf(
                  PostPayload(
                    title = "Saved Before Expiry",
                    link = "https://tech.example/saved-before-expiry",
                    description = "Body",
                    rawContent = "<p>Body</p>",
                    fullContent = null,
                    imageUrl = null,
                    audioUrl = null,
                    date = nowMs,
                    commentsLink = null,
                    isDateParsedCorrectly = true,
                  )
                ),
            ),
          feedId = feedId,
          updateFeed = false,
        )
        throw CancellationException("BGAppRefreshTask expired")
      }

      val runner = env.createRunner(clock = Clock.System)
      assertFailsWith<CancellationException> {
        runner.refresh(
          cooldown = 0.minutes,
          title = { count -> "$count new" },
          content = { "New articles" },
          perFeedTitle = { feedName, count -> "$feedName: $count" },
        )
      }
      assertEquals(1, env.syncCoordinator.pullBackgroundCalls)
      assertEquals(1, env.notifier.shown.size)

      // Second cycle with no new posts uses lastNotifiedAt watermark and does not re-notify.
      env.syncCoordinator.onPullBackground = { true }
      delay(10)
      assertTrue(
        runner.refresh(
          cooldown = 0.minutes,
          title = { count -> "$count new" },
          content = { "New articles" },
          perFeedTitle = { feedName, count -> "$feedName: $count" },
        )
      )
      assertEquals(2, env.syncCoordinator.pullBackgroundCalls)
      assertEquals(1, env.notifier.shown.size)
    }
  }

  @Test
  fun groupedPerFeedNotificationsOnlyPlaySoundOnFirstNotification() = runBlocking {
    withTestEnv { env ->
      env.appComponent.settingsRepository.toggleNotifications(true)
      env.appComponent.settingsRepository.toggleGroupByFeedNotifications(true)
      val feed1Id =
        env.appComponent.feedRepository.upsertFeedWithPosts(
          feedPayload =
            FeedPayload(
              name = "Feed One",
              icon = "",
              description = "",
              homepageLink = "https://one.example",
              link = "https://one.example/feed.xml",
              posts = emptyFlow(),
            ),
          enableNotifications = true,
        )
      val feed2Id =
        env.appComponent.feedRepository.upsertFeedWithPosts(
          feedPayload =
            FeedPayload(
              name = "Feed Two",
              icon = "",
              description = "",
              homepageLink = "https://two.example",
              link = "https://two.example/feed.xml",
              posts = emptyFlow(),
            ),
          enableNotifications = true,
        )

      env.appComponent.refreshPolicy.updateLastSyncedAt()
      delay(10)

      env.syncCoordinator.onPullBackground = {
        val nowMs = Clock.System.now().toEpochMilliseconds()
        env.appComponent.feedRepository.upsertFeedWithPosts(
          feedPayload =
            FeedPayload(
              name = "Feed One",
              icon = "",
              description = "",
              homepageLink = "https://one.example",
              link = "https://one.example/feed.xml",
              posts =
                flowOf(
                  PostPayload(
                    title = "Post One",
                    link = "https://one.example/post-1",
                    description = "Body",
                    rawContent = "<p>Body</p>",
                    fullContent = null,
                    imageUrl = null,
                    audioUrl = null,
                    date = nowMs,
                    commentsLink = null,
                    isDateParsedCorrectly = true,
                  )
                ),
            ),
          feedId = feed1Id,
          updateFeed = false,
        )
        env.appComponent.feedRepository.upsertFeedWithPosts(
          feedPayload =
            FeedPayload(
              name = "Feed Two",
              icon = "",
              description = "",
              homepageLink = "https://two.example",
              link = "https://two.example/feed.xml",
              posts =
                flowOf(
                  PostPayload(
                    title = "Post Two",
                    link = "https://two.example/post-2",
                    description = "Body",
                    rawContent = "<p>Body</p>",
                    fullContent = null,
                    imageUrl = null,
                    audioUrl = null,
                    date = nowMs,
                    commentsLink = null,
                    isDateParsedCorrectly = true,
                  )
                ),
            ),
          feedId = feed2Id,
          updateFeed = false,
        )
        env.appComponent.refreshPolicy.updateLastSyncedAt()
        true
      }

      val runner = env.createRunner(clock = Clock.System)
      assertTrue(
        runner.refresh(
          cooldown = 0.minutes,
          title = { count -> "$count new" },
          content = { "New articles" },
          perFeedTitle = { feedName, count -> "$feedName: $count" },
        )
      )

      assertEquals(2, env.notifier.shown.size)
      assertEquals(1, env.notifier.shown.count { it.playSound })
    }
  }

  private suspend fun withTestEnv(block: suspend (TestEnv) -> Unit) {
    val tempHome = Files.createTempDirectory("bg-feeds-refresh-runner-test").toFile()
    val previousHome = System.getProperty("user.home")
    System.setProperty("user.home", tempHome.absolutePath)

    try {
      val appComponent = ApplicationComponent::class.create()
      val syncCoordinator = FakeSyncCoordinator()
      val notifier = RecordingNotifier()
      val newArticleNotifier =
        NewArticleNotifier(
          postRepository = appComponent.postRepository,
          settingsRepository = appComponent.settingsRepository,
          refreshPolicy = appComponent.refreshPolicy,
          notifier = notifier,
        )
      block(
        TestEnv(
          appComponent = appComponent,
          syncCoordinator = syncCoordinator,
          notifier = notifier,
          newArticleNotifier = newArticleNotifier,
        )
      )
    } finally {
      if (previousHome != null) {
        System.setProperty("user.home", previousHome)
      } else {
        System.clearProperty("user.home")
      }
      runCatching { tempHome.deleteRecursively() }
    }
  }

  private class TestEnv(
    val appComponent: ApplicationComponent,
    val syncCoordinator: FakeSyncCoordinator,
    val notifier: RecordingNotifier,
    val newArticleNotifier: NewArticleNotifier,
  ) {
    fun createRunner(
      clock: Clock =
        object : Clock {
          override fun now(): Instant = Clock.System.now().minus(1.hours)
        }
    ): BackgroundFeedsRefreshRunner {
      return BackgroundFeedsRefreshRunner(
        refreshPolicy = appComponent.refreshPolicy,
        settingsRepository = appComponent.settingsRepository,
        syncCoordinator = syncCoordinator,
        newArticleNotifier = newArticleNotifier,
        clock = clock,
      )
    }

    suspend fun runRefresh(runner: BackgroundFeedsRefreshRunner): Boolean {
      return runner.refresh(
        title = { count -> "$count new" },
        content = { "New articles" },
        perFeedTitle = { feedName, count -> "$feedName: $count" },
      )
    }
  }

  private class FakeSyncCoordinator : SyncCoordinator {
    override val syncState: StateFlow<SyncState> = MutableStateFlow(SyncState.Idle)
    var pullBackgroundCalls: Int = 0
    var onPullBackground: suspend () -> Boolean = { true }

    override suspend fun pull(): Boolean = true

    override suspend fun pullBackground(): Boolean {
      pullBackgroundCalls += 1
      return onPullBackground()
    }

    override suspend fun pull(feedIds: List<String>): Boolean = true

    override suspend fun pull(feedId: String): Boolean = true

    override suspend fun push(): Boolean = true
  }

  private data class ShownNotification(
    val title: String,
    val content: String,
    val playSound: Boolean,
  )

  private class RecordingNotifier : Notifier {
    val shown = mutableListOf<ShownNotification>()

    override suspend fun show(
      title: String,
      content: String,
      notificationId: Int,
      groupId: String?,
      isSummary: Boolean,
      playSound: Boolean,
    ) {
      if (!isSummary) {
        shown += ShownNotification(title = title, content = content, playSound = playSound)
      }
    }

    override suspend fun requestPermission(): Boolean = true

    override fun openSettings() = Unit
  }
}
