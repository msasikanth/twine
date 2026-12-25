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

import dev.sasikanth.rss.reader.data.refreshpolicy.RefreshPolicy
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.sync.SyncCoordinator
import dev.sasikanth.rss.reader.data.sync.utils.NewArticleNotifier
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.initializers.Initializer
import dev.sasikanth.rss.reader.notifications.DesktopNotificationBridge
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import me.tatarka.inject.annotations.Inject
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.notificationNewArticlesContent
import twine.shared.generated.resources.notificationNewArticlesPerFeedTitle
import twine.shared.generated.resources.notificationNewArticlesTitle

@AppScope
class FeedsRefreshInitializer
internal constructor(
  private val refreshPolicy: RefreshPolicy,
  private val settingsRepository: SettingsRepository,
  private val syncCoordinator: SyncCoordinator,
  private val newArticleNotifier: NewArticleNotifier,
  private val dispatchersProvider: DispatchersProvider,
  private val clock: Clock,
  private val isWindowForegroundActive: () -> Boolean,
  private val titleProvider: suspend (Int) -> String,
  private val contentProvider: suspend () -> String,
  private val perFeedTitleProvider: suspend (String, Int) -> String,
) : Initializer {

  @Inject
  constructor(
    refreshPolicy: RefreshPolicy,
    settingsRepository: SettingsRepository,
    syncCoordinator: SyncCoordinator,
    newArticleNotifier: NewArticleNotifier,
    dispatchersProvider: DispatchersProvider,
  ) : this(
    refreshPolicy = refreshPolicy,
    settingsRepository = settingsRepository,
    syncCoordinator = syncCoordinator,
    newArticleNotifier = newArticleNotifier,
    dispatchersProvider = dispatchersProvider,
    clock = Clock.System,
    isWindowForegroundActive = {
      DesktopNotificationBridge.isWindowForegroundActive?.invoke() == true
    },
    titleProvider = { count ->
      getPluralString(Res.plurals.notificationNewArticlesTitle, count, count)
    },
    contentProvider = { getString(Res.string.notificationNewArticlesContent) },
    perFeedTitleProvider = { feedName, count ->
      getPluralString(Res.plurals.notificationNewArticlesPerFeedTitle, count, feedName, count)
    },
  )

  private val scope = CoroutineScope(SupervisorJob() + dispatchersProvider.io)
  private val syncMutex = Mutex()

  override fun initialize() {
    scope.launch {
      while (isActive) {
        delay(CHECK_INTERVAL)
        runSyncCycleSafely()
      }
    }
  }

  fun onSystemAwoke() {
    scope.launch {
      delay(WAKE_SETTLE_DELAY)
      runSyncCycleSafely()
    }
  }

  internal suspend fun runSyncCycle() {
    syncMutex.withLock {
      if (!settingsRepository.enableAutoSync.first()) return

      if (refreshPolicy.hasExpired()) {
        val watermark =
          listOfNotNull(refreshPolicy.fetchLastRefreshedAt(), refreshPolicy.fetchLastSyncedAt())
            .maxOrNull() ?: clock.now()

        val pullSucceeded = syncCoordinator.pull()

        if (pullSucceeded && !isWindowForegroundActive()) {
          newArticleNotifier.notifyIfNewArticlesSuspending(
            lastRefreshedAt = watermark,
            title = titleProvider,
            content = contentProvider,
            perFeedTitle = perFeedTitleProvider,
          )
        }
      } else {
        try {
          syncCoordinator.push()
        } catch (e: CancellationException) {
          throw e
        } catch (_: Exception) {
          // Ignore transient push errors; retry on the next tick
        }
      }
    }
  }

  private suspend fun runSyncCycleSafely() {
    try {
      runSyncCycle()
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      // Skip this cycle; try again on the next tick
    }
  }

  companion object {
    internal val CHECK_INTERVAL = 15.minutes
    private val WAKE_SETTLE_DELAY = 5.seconds
  }
}
