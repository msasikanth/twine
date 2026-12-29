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

package dev.sasikanth.rss.reader.main.ui

import androidx.compose.runtime.MonotonicFrameClock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext

private class SteppingFrameClock(private val stepNanos: Long = 100_000_000L) : MonotonicFrameClock {
  private var currentNanos = 0L

  override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
    currentNanos += stepNanos
    return onFrame(currentNanos)
  }
}

@OptIn(ExperimentalCoroutinesApi::class)
class NavigationDrawerMoreExpansionTest {

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(UnconfinedTestDispatcher())
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun shouldIncludeHiddenDrawerSlotsKeepsItemsMountedWhileVisibleOrCollapsing() {
    assertFalse(
      shouldIncludeHiddenDrawerSlots(
        effectiveMoreExpanded = false,
        hasVisibleExpansionProgress = false,
      )
    )
    assertTrue(
      shouldIncludeHiddenDrawerSlots(
        effectiveMoreExpanded = true,
        hasVisibleExpansionProgress = false,
      )
    )
    assertTrue(
      shouldIncludeHiddenDrawerSlots(
        effectiveMoreExpanded = false,
        hasVisibleExpansionProgress = true,
      )
    )
    assertTrue(
      shouldIncludeHiddenDrawerSlots(
        effectiveMoreExpanded = true,
        hasVisibleExpansionProgress = true,
      )
    )
  }

  @Test
  fun hiddenDrawerSlotRevealProgressKeepsVisibleAndDraggedItemsFullyRevealed() {
    assertEquals(
      expected = 1f,
      actual =
        hiddenDrawerSlotRevealProgress(
          isHiddenSlot = false,
          isDraggingItem = false,
          expansionProgress = 0.2f,
        ),
    )
    assertEquals(
      expected = 1f,
      actual =
        hiddenDrawerSlotRevealProgress(
          isHiddenSlot = true,
          isDraggingItem = true,
          expansionProgress = 0.2f,
        ),
    )
    assertEquals(
      expected = 0.35f,
      actual =
        hiddenDrawerSlotRevealProgress(
          isHiddenSlot = true,
          isDraggingItem = false,
          expansionProgress = 0.35f,
        ),
    )
    assertEquals(
      expected = 0f,
      actual =
        hiddenDrawerSlotRevealProgress(
          isHiddenSlot = true,
          isDraggingItem = false,
          expansionProgress = -0.25f,
        ),
    )
    assertEquals(
      expected = 1f,
      actual =
        hiddenDrawerSlotRevealProgress(
          isHiddenSlot = true,
          isDraggingItem = false,
          expansionProgress = 1.4f,
        ),
    )
  }

  @Test
  fun isDrawerDestinationInteractiveDisablesHiddenRowsWhenCollapsedOrCollapsing() {
    assertTrue(isDrawerDestinationInteractive(isHiddenSlot = false, effectiveMoreExpanded = false))
    assertTrue(isDrawerDestinationInteractive(isHiddenSlot = false, effectiveMoreExpanded = true))
    assertTrue(isDrawerDestinationInteractive(isHiddenSlot = true, effectiveMoreExpanded = true))
    assertFalse(isDrawerDestinationInteractive(isHiddenSlot = true, effectiveMoreExpanded = false))
  }

  @Test
  fun isDrawerMoreExpansionAnimatingDetectsFrameOneAndBoundaryTransitions() {
    assertFalse(
      isDrawerMoreExpansionAnimating(
        hasHiddenItems = true,
        effectiveMoreExpanded = false,
        isAtTargetProgress = true,
        isAnimationRunning = false,
        isMoreBoundaryAnimating = false,
      )
    )
    assertTrue(
      isDrawerMoreExpansionAnimating(
        hasHiddenItems = true,
        effectiveMoreExpanded = true,
        isAtTargetProgress = false,
        isAnimationRunning = false,
        isMoreBoundaryAnimating = false,
      )
    )
    assertTrue(
      isDrawerMoreExpansionAnimating(
        hasHiddenItems = true,
        effectiveMoreExpanded = true,
        isAtTargetProgress = true,
        isAnimationRunning = true,
        isMoreBoundaryAnimating = false,
      )
    )
    assertFalse(
      isDrawerMoreExpansionAnimating(
        hasHiddenItems = false,
        effectiveMoreExpanded = true,
        isAtTargetProgress = false,
        isAnimationRunning = false,
        isMoreBoundaryAnimating = false,
      )
    )
    assertTrue(
      isDrawerMoreExpansionAnimating(
        hasHiddenItems = false,
        effectiveMoreExpanded = true,
        isAtTargetProgress = true,
        isAnimationRunning = false,
        isMoreBoundaryAnimating = true,
      )
    )
  }

  @Test
  fun motionStateAnimatesExpandAndCollapseToCompletion() = runTest {
    val state = DrawerMoreExpansionMotionState(initialExpanded = false)
    assertEquals(0f, state.progress)
    assertFalse(state.hasVisibleProgress)
    assertTrue(state.isAtCollapsed)

    withContext(SteppingFrameClock(stepNanos = 50_000_000L)) {
      val expandJob = launch {
        state.sync(
          scope = this,
          effectiveMoreExpanded = true,
          hasHiddenItems = true,
          isDrawerVisible = true,
        )
      }
      expandJob.join()
    }

    assertEquals(1f, state.progress)
    assertTrue(state.hasVisibleProgress)
    assertTrue(state.isAtExpanded)
    assertFalse(state.isAnimating)

    withContext(SteppingFrameClock(stepNanos = 50_000_000L)) {
      val collapseJob = launch {
        state.sync(
          scope = this,
          effectiveMoreExpanded = false,
          hasHiddenItems = true,
          isDrawerVisible = true,
        )
      }
      collapseJob.join()
    }

    assertEquals(0f, state.progress)
    assertFalse(state.hasVisibleProgress)
    assertTrue(state.isAtCollapsed)
    assertFalse(state.isAnimating)
  }

  @Test
  fun motionStateSnapsToZeroWhenDrawerIsNotVisible() = runTest {
    val state = DrawerMoreExpansionMotionState(initialExpanded = true)
    assertEquals(1f, state.progress)

    state.sync(
      scope = this,
      effectiveMoreExpanded = true,
      hasHiddenItems = true,
      isDrawerVisible = false,
    )
    testScheduler.advanceUntilIdle()

    assertEquals(0f, state.progress)
    assertFalse(state.hasVisibleProgress)
    assertTrue(state.isAtCollapsed)
    assertFalse(state.isAnimating)
  }

  @Test
  fun motionStateSnapsImmediatelyWhenHiddenItemsAreEmpty() = runTest {
    val state = DrawerMoreExpansionMotionState(initialExpanded = false)

    state.sync(
      scope = this,
      effectiveMoreExpanded = true,
      hasHiddenItems = false,
      isDrawerVisible = true,
    )
    testScheduler.advanceUntilIdle()

    assertEquals(1f, state.progress)
    assertTrue(state.isAtExpanded)
    assertFalse(state.isAnimating)

    state.sync(
      scope = this,
      effectiveMoreExpanded = false,
      hasHiddenItems = false,
      isDrawerVisible = true,
    )
    testScheduler.advanceUntilIdle()

    assertEquals(0f, state.progress)
    assertTrue(state.isAtCollapsed)
    assertFalse(state.isAnimating)
  }
}
