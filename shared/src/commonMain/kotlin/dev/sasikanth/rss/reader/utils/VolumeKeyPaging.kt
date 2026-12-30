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

package dev.sasikanth.rss.reader.utils

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

enum class VolumeKeyPageDirection {
  Up,
  Down,
}

@Stable
class VolumeKeyPagingDispatcher {

  private class Registration(val onPage: (VolumeKeyPageDirection) -> Boolean)

  private val registrations = mutableListOf<Registration>()
  private var isInterceptionAllowedProvider: () -> Boolean = { true }

  internal var hasActiveModalOverlay: Boolean = false

  fun setInterceptionAllowedProvider(provider: () -> Boolean) {
    isInterceptionAllowedProvider = provider
  }

  fun register(onPage: (VolumeKeyPageDirection) -> Boolean): () -> Unit {
    val registration = Registration(onPage)
    registrations.add(registration)
    return { registrations.remove(registration) }
  }

  fun dispatchIfActive(direction: VolumeKeyPageDirection): Boolean {
    if (hasActiveModalOverlay || !isInterceptionAllowedProvider()) return false
    for (index in registrations.lastIndex downTo 0) {
      if (registrations[index].onPage(direction)) {
        return true
      }
    }
    return false
  }
}

val LocalVolumeKeyPagingDispatcher = compositionLocalOf<VolumeKeyPagingDispatcher?> { null }

@Composable
internal fun VolumeKeyPagingHandler(
  enabled: Boolean,
  onPageUp: () -> Unit,
  onPageDown: () -> Unit,
) {
  val dispatcher = LocalVolumeKeyPagingDispatcher.current ?: return
  val currentEnabled by rememberUpdatedState(enabled)
  val currentOnPageUp by rememberUpdatedState(onPageUp)
  val currentOnPageDown by rememberUpdatedState(onPageDown)

  val handler =
    remember(dispatcher) {
      { direction: VolumeKeyPageDirection ->
        if (!currentEnabled) {
          false
        } else {
          when (direction) {
            VolumeKeyPageDirection.Up -> currentOnPageUp()
            VolumeKeyPageDirection.Down -> currentOnPageDown()
          }
          true
        }
      }
    }

  DisposableEffect(dispatcher, handler) {
    val unregister = dispatcher.register(handler)
    onDispose { unregister() }
  }
}

internal suspend fun LazyListState.jumpScrollPage(
  forward: Boolean,
  overlapFraction: Float = DEFAULT_PAGE_OVERLAP_FRACTION,
  topInsetPx: Float = 0f,
  bottomInsetPx: Float = 0f,
) {
  val viewportHeight = layoutInfo.viewportSize.height.toFloat()
  if (viewportHeight <= 0f) return
  val usableHeight =
    (viewportHeight - topInsetPx - bottomInsetPx).coerceAtLeast(viewportHeight * 0.5f)
  val delta = usableHeight * (1f - overlapFraction.coerceIn(0f, 0.5f))
  scrollBy(if (forward) delta else -delta)
}

private const val DEFAULT_PAGE_OVERLAP_FRACTION = 0.10f
