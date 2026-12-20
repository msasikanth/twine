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

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReaderChromeVisibilityTest {

  @Test
  fun hidesAfterScrollingDownPastThresholdAndShowsOnScrollUp() {
    val state = ReaderChromeScrollState(hideThresholdPx = 100f, showThresholdPx = 50f)

    assertTrue(state.isChromeVisible)

    state.onScrollDelta(consumedY = -60f, isNearTop = false, isAtBottom = false)
    assertTrue(state.isChromeVisible)

    state.onScrollDelta(consumedY = -40f, isNearTop = false, isAtBottom = false)
    assertFalse(state.isChromeVisible)

    state.onScrollDelta(consumedY = 30f, isNearTop = false, isAtBottom = false)
    assertFalse(state.isChromeVisible)

    state.onScrollDelta(consumedY = 20f, isNearTop = false, isAtBottom = false)
    assertTrue(state.isChromeVisible)
  }

  @Test
  fun staysVisibleNearTopAndRevealsAtBottom() {
    val state = ReaderChromeScrollState(hideThresholdPx = 100f, showThresholdPx = 50f)

    state.onScrollDelta(consumedY = -200f, isNearTop = true, isAtBottom = false)
    assertTrue(state.isChromeVisible)

    state.onScrollDelta(consumedY = -120f, isNearTop = false, isAtBottom = false)
    assertFalse(state.isChromeVisible)

    state.onScrollDelta(consumedY = 0f, isNearTop = false, isAtBottom = true)
    assertTrue(state.isChromeVisible)
  }

  @Test
  fun directionReversalResetsAccumulatedDelta() {
    val state = ReaderChromeScrollState(hideThresholdPx = 100f, showThresholdPx = 50f)

    state.onScrollDelta(consumedY = -80f, isNearTop = false, isAtBottom = false)
    assertTrue(state.isChromeVisible)

    state.onScrollDelta(consumedY = 10f, isNearTop = false, isAtBottom = false)
    state.onScrollDelta(consumedY = -80f, isNearTop = false, isAtBottom = false)
    assertTrue(state.isChromeVisible)

    state.onScrollDelta(consumedY = -25f, isNearTop = false, isAtBottom = false)
    assertFalse(state.isChromeVisible)
  }

  @Test
  fun settledAtTopOrBottomRevealsChrome() {
    val state = ReaderChromeScrollState(hideThresholdPx = 100f, showThresholdPx = 50f)

    state.onScrollDelta(consumedY = -120f, isNearTop = false, isAtBottom = false)
    assertFalse(state.isChromeVisible)

    state.onScrollSettled(isNearTop = false, isAtBottom = false)
    assertFalse(state.isChromeVisible)

    state.onScrollSettled(isNearTop = true, isAtBottom = false)
    assertTrue(state.isChromeVisible)

    state.onScrollDelta(consumedY = -120f, isNearTop = false, isAtBottom = false)
    assertFalse(state.isChromeVisible)

    state.onScrollSettled(isNearTop = false, isAtBottom = true)
    assertTrue(state.isChromeVisible)
  }

  @Test
  fun showResetsVisibilityAndAccumulatedScroll() {
    val state = ReaderChromeScrollState(hideThresholdPx = 100f, showThresholdPx = 50f)

    state.onScrollDelta(consumedY = -120f, isNearTop = false, isAtBottom = false)
    assertFalse(state.isChromeVisible)

    state.show()
    assertTrue(state.isChromeVisible)

    state.onScrollDelta(consumedY = -60f, isNearTop = false, isAtBottom = false)
    assertTrue(state.isChromeVisible)
  }
}
