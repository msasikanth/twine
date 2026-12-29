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

package dev.sasikanth.rss.reader.notifications

import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.initializers.Initializer
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import me.tatarka.inject.annotations.Inject
import platform.Foundation.NSBundle

@Inject
@AppScope
class IosUnreadBadgeInitializer(
  private val postRepository: PostRepository,
  private val settingsRepository: SettingsRepository,
  dispatchersProvider: DispatchersProvider,
) : Initializer {

  private val scope = CoroutineScope(SupervisorJob() + dispatchersProvider.io)
  private val badgeMutex = Mutex()
  private var isObserving = false

  override fun initialize() {
    if (NSBundle.mainBundle.bundlePath.endsWith(".appex")) return
    if (isObserving) return
    isObserving = true

    combine(settingsRepository.enableNotifications, postRepository.unreadPostsCount()) {
        enabled,
        count ->
        enabled to count
      }
      .distinctUntilChanged()
      .onEach { (enabled, count) ->
        badgeMutex.withLock {
          IosUnreadBadgeUpdater.update(unreadCount = count, notificationsEnabled = enabled)
        }
      }
      .launchIn(scope)
  }

  suspend fun refreshBadgeNow() {
    badgeMutex.withLock {
      val enabled = settingsRepository.enableNotifications.first()
      val count = postRepository.unreadPostsCount().first()
      IosUnreadBadgeUpdater.update(unreadCount = count, notificationsEnabled = enabled)
    }
  }

  fun onAppEnteredForeground() {
    IosUnreadBadgeUpdater.clearDeliveredNotifications()
    scope.launch {
      if (
        settingsRepository.enableNotifications.first() &&
          IosUnreadBadgeUpdater.isNotificationPermissionDenied()
      ) {
        settingsRepository.toggleNotifications(false)
      }
      refreshBadgeNow()
    }
  }
}
