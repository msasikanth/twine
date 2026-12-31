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
package dev.sasikanth.rss.reader.home.ui

import dev.sasikanth.rss.reader.ui.POST_ITEM_BATCH_MAX_STAGGER_MS
import dev.sasikanth.rss.reader.ui.postItemCollapseAlpha
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class PostListMotionTest {

  @Test
  fun collapseAlphaIsFrontLoadedAndMonotonic() {
    assertEquals(1f, postItemCollapseAlpha(1f))
    assertEquals(0f, postItemCollapseAlpha(0.55f))
    assertEquals(0f, postItemCollapseAlpha(0.2f))
    assertEquals(0f, postItemCollapseAlpha(0f))

    val samples = listOf(1f, 0.9f, 0.8f, 0.7f, 0.6f, 0.55f, 0.3f, 0f).map(::postItemCollapseAlpha)
    samples.zipWithNext().forEach { (higher, lower) ->
      assertTrue(higher >= lower, "Expected $higher >= $lower")
    }
  }

  @Test
  fun batchStaggerDelayCapsAtMaximum() {
    assertEquals(0L, computeBatchStaggerDelayMs(-1))
    assertEquals(0L, computeBatchStaggerDelayMs(0))
    assertEquals(15L, computeBatchStaggerDelayMs(1))
    assertEquals(75L, computeBatchStaggerDelayMs(5))
    assertEquals(POST_ITEM_BATCH_MAX_STAGGER_MS, computeBatchStaggerDelayMs(10))
  }

  @Test
  fun visibleBatchCollapseRequiresAllMarkedIdsVisibleWithoutOffscreenBefore() {
    assertTrue(
      shouldUseVisibleBatchCollapse(
        markedIds = setOf("a", "b"),
        visibleIds = setOf("a", "b", "c"),
        hasOffscreenMarkedBefore = false,
      )
    )
    assertFalse(
      shouldUseVisibleBatchCollapse(
        markedIds = setOf("a", "b"),
        visibleIds = setOf("a", "c"),
        hasOffscreenMarkedBefore = false,
      )
    )
    assertFalse(
      shouldUseVisibleBatchCollapse(
        markedIds = setOf("a"),
        visibleIds = setOf("a"),
        hasOffscreenMarkedBefore = true,
      )
    )
    assertFalse(
      shouldUseVisibleBatchCollapse(
        markedIds = emptySet(),
        visibleIds = setOf("a"),
        hasOffscreenMarkedBefore = false,
      )
    )
  }

  @Test
  fun exitControllerCancelAndClearResetState() = runTest {
    val controller = PostListExitController()
    assertFalse(controller.hasActiveExits)
    assertFalse(controller.isExiting("p1"))
    assertEquals(1f, controller.progressOf("p1"))

    controller.startSingleExit(scope = this, postId = "p1", playReadBeat = true) {}
    assertTrue(controller.hasActiveExits)
    assertTrue(controller.isExiting("p1"))

    // Duplicate start is a no-op
    controller.startSingleExit(scope = this, postId = "p1", playReadBeat = true) {}
    assertTrue(controller.isExiting("p1"))

    controller.cancelExits(setOf("p1"))
    assertFalse(controller.hasActiveExits)
    assertFalse(controller.isExiting("p1"))
    assertEquals(1f, controller.progressOf("p1"))

    controller.startBatchExit(
      scope = this,
      orderedVisiblePostIds = listOf("p2", "p3"),
      playReadBeat = true,
      onEachFinished = {},
    )
    assertTrue(controller.hasActiveExits)
    assertTrue(controller.isExiting("p2"))
    assertTrue(controller.isExiting("p3"))

    controller.clearAll()
    assertFalse(controller.hasActiveExits)
    assertFalse(controller.isExiting("p2"))
    assertFalse(controller.isExiting("p3"))
  }
}
