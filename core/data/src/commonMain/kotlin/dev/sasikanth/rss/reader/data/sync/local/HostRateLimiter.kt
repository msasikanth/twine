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

import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import dev.sasikanth.rss.reader.di.scopes.AppScope
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import me.tatarka.inject.annotations.Inject

@AppScope
class HostRateLimiter
internal constructor(private val minSpacing: Duration, private val timeSource: TimeSource) {

  @Inject constructor() : this(minSpacing = DEFAULT_MIN_SPACING, timeSource = TimeSource.Monotonic)

  private val registryMutex = Mutex()
  private val hostStates = LinkedHashMap<String, HostState>()

  suspend fun <T> withHostPermit(url: String, block: suspend () -> T): T {
    val hostKey =
      runCatching { UrlUtils.extractHost(url).lowercase() }.getOrDefault(url.lowercase())
    val state =
      registryMutex.withLock {
        val existing = hostStates.remove(hostKey)
        val entry = existing ?: HostState()
        hostStates[hostKey] = entry
        if (hostStates.size > MAX_TRACKED_HOSTS) {
          val eldestKey = hostStates.keys.first()
          if (eldestKey != hostKey) {
            hostStates.remove(eldestKey)
          }
        }
        entry
      }

    state.mutex.withLock {
      val previousMark = state.lastRequestMark
      if (previousMark != null && minSpacing > Duration.ZERO) {
        val elapsed = previousMark.elapsedNow()
        if (elapsed < minSpacing) {
          delay(minSpacing - elapsed)
        }
      }
      state.lastRequestMark = timeSource.markNow()
    }
    return block()
  }

  private class HostState(val mutex: Mutex = Mutex(), var lastRequestMark: TimeMark? = null)

  private companion object {
    val DEFAULT_MIN_SPACING = 250.milliseconds
    const val MAX_TRACKED_HOSTS = 512
  }
}
