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
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

@AppScope
class BackgroundFeedsRefreshRunner
internal constructor(
  private val refreshPolicy: RefreshPolicy,
  private val settingsRepository: SettingsRepository,
  private val syncCoordinator: SyncCoordinator,
  private val newArticleNotifier: NewArticleNotifier,
  private val clock: Clock,
) {

  @Inject
  constructor(
    refreshPolicy: RefreshPolicy,
    settingsRepository: SettingsRepository,
    syncCoordinator: SyncCoordinator,
    newArticleNotifier: NewArticleNotifier,
  ) : this(
    refreshPolicy = refreshPolicy,
    settingsRepository = settingsRepository,
    syncCoordinator = syncCoordinator,
    newArticleNotifier = newArticleNotifier,
    clock = Clock.System,
  )

  suspend fun refresh(
    title: (count: Int) -> String,
    content: () -> String,
    perFeedTitle: (feedName: String, count: Int) -> String,
  ): Boolean {
    return refresh(
      cooldown = DEFAULT_COOLDOWN,
      title = title,
      content = content,
      perFeedTitle = perFeedTitle,
    )
  }

  internal suspend fun refresh(
    cooldown: Duration,
    title: (count: Int) -> String,
    content: () -> String,
    perFeedTitle: (feedName: String, count: Int) -> String,
  ): Boolean {
    if (!settingsRepository.enableAutoSync.first()) return true
    if (!refreshPolicy.hasExpired(cooldown)) return true

    val watermark =
      listOfNotNull(
          refreshPolicy.fetchLastRefreshedAt(),
          refreshPolicy.fetchLastSyncedAt(),
          refreshPolicy.fetchLastNotifiedAt(),
        )
        .maxOrNull()

    var pullSucceeded = false
    try {
      pullSucceeded = syncCoordinator.pullBackground()
    } finally {
      if (watermark != null) {
        withContext(NonCancellable) {
          try {
            val notifiedAt = clock.now()
            val notified =
              newArticleNotifier.notifyIfNewArticles(
                lastRefreshedAt = watermark,
                title = title,
                content = content,
                perFeedTitle = perFeedTitle,
              )
            if (notified) {
              refreshPolicy.updateLastNotifiedAt(notifiedAt)
            }
          } catch (e: CancellationException) {
            throw e
          } catch (_: Exception) {
            // Best-effort notification delivery during background cleanup
          }
        }
      }
    }

    return pullSucceeded
  }

  companion object {
    internal val DEFAULT_COOLDOWN = 15.minutes
  }
}
