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

package dev.sasikanth.rss.reader.reader.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp

internal val READER_CHROME_HIDE_SCROLL_THRESHOLD = 48.dp
internal val READER_CHROME_SHOW_SCROLL_THRESHOLD = 24.dp
internal val READER_CHROME_TOP_REVEAL_THRESHOLD = 48.dp

@Stable
internal class ReaderChromeScrollState(
  private val hideThresholdPx: Float,
  private val showThresholdPx: Float,
) {
  var isChromeVisible by mutableStateOf(true)
    private set

  private var accumulatedDeltaPx: Float = 0f

  fun onScrollDelta(consumedY: Float, isNearTop: Boolean, isAtBottom: Boolean) {
    if (isNearTop || isAtBottom) {
      show()
      return
    }

    if (consumedY == 0f) return

    if (consumedY < 0f) {
      if (accumulatedDeltaPx > 0f) {
        accumulatedDeltaPx = 0f
      }
      accumulatedDeltaPx += consumedY
      if (accumulatedDeltaPx <= -hideThresholdPx) {
        isChromeVisible = false
        accumulatedDeltaPx = 0f
      }
    } else {
      if (accumulatedDeltaPx < 0f) {
        accumulatedDeltaPx = 0f
      }
      accumulatedDeltaPx += consumedY
      if (accumulatedDeltaPx >= showThresholdPx) {
        isChromeVisible = true
        accumulatedDeltaPx = 0f
      }
    }
  }

  fun onScrollSettled(isNearTop: Boolean, isAtBottom: Boolean) {
    if (isNearTop || isAtBottom) {
      show()
    }
  }

  fun show() {
    isChromeVisible = true
    accumulatedDeltaPx = 0f
  }
}

@Stable
internal class ReaderChromeController(
  val scrollState: ReaderChromeScrollState,
  val visibilityProvider: () -> Float,
)

internal val LocalReaderChromeController = compositionLocalOf<ReaderChromeController?> { null }
internal val LocalReaderIsCurrentPageProvider = compositionLocalOf<() -> Boolean> { { true } }

@Composable
internal fun rememberReaderChromeScrollState(): ReaderChromeScrollState {
  val density = LocalDensity.current
  val hideThresholdPx = with(density) { READER_CHROME_HIDE_SCROLL_THRESHOLD.toPx() }
  val showThresholdPx = with(density) { READER_CHROME_SHOW_SCROLL_THRESHOLD.toPx() }
  return remember(hideThresholdPx, showThresholdPx) {
    ReaderChromeScrollState(hideThresholdPx = hideThresholdPx, showThresholdPx = showThresholdPx)
  }
}

@Composable
internal fun Modifier.readerChromeNestedScroll(
  listState: LazyListState,
  chromeScrollState: ReaderChromeScrollState?,
  isCurrentPageProvider: () -> Boolean,
): Modifier {
  if (chromeScrollState == null) return this

  val density = LocalDensity.current
  val topRevealThresholdPx = with(density) { READER_CHROME_TOP_REVEAL_THRESHOLD.toPx() }
  val connection =
    remember(listState, chromeScrollState, isCurrentPageProvider, topRevealThresholdPx) {
      object : NestedScrollConnection {
        private fun isNearTop(): Boolean =
          listState.firstVisibleItemIndex == 0 &&
            listState.firstVisibleItemScrollOffset <= topRevealThresholdPx

        private fun isAtBottom(): Boolean =
          !listState.canScrollForward && listState.canScrollBackward

        override fun onPostScroll(
          consumed: Offset,
          available: Offset,
          source: NestedScrollSource,
        ): Offset {
          if (isCurrentPageProvider()) {
            chromeScrollState.onScrollDelta(
              consumedY = consumed.y,
              isNearTop = isNearTop(),
              isAtBottom = isAtBottom(),
            )
          }
          return Offset.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
          if (isCurrentPageProvider()) {
            chromeScrollState.onScrollSettled(isNearTop = isNearTop(), isAtBottom = isAtBottom())
          }
          return Velocity.Zero
        }
      }
    }

  return this.nestedScroll(connection)
}
