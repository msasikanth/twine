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

package dev.sasikanth.rss.reader.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ScrollbarHoverTrackerTest {

  private val defaultBounds = IntSize(width = 300, height = 500)

  private fun pointerChange(
    type: PointerType = PointerType.Mouse,
    pressed: Boolean = false,
    position: Offset = Offset(10f, 20f),
  ): PointerInputChange =
    PointerInputChange(
      id = PointerId(1L),
      uptimeMillis = 100L,
      position = position,
      pressed = pressed,
      pressure = if (pressed) 1f else 0f,
      previousUptimeMillis = 90L,
      previousPosition = position,
      previousPressed = false,
      isInitiallyConsumed = false,
      type = type,
    )

  @Test
  fun mouseEnterSetsHoveredAndExitClearsIt() {
    val tracker = ScrollbarHoverTracker()
    val mouse = listOf(pointerChange(type = PointerType.Mouse))

    assertTrue(
      tracker.onPointerEvent(PointerEventPass.Main, PointerEventType.Enter, mouse, defaultBounds)
    )
    assertTrue(tracker.isHovered)

    assertFalse(
      tracker.onPointerEvent(PointerEventPass.Main, PointerEventType.Enter, mouse, defaultBounds)
    )
    assertTrue(tracker.isHovered)

    assertTrue(
      tracker.onPointerEvent(PointerEventPass.Main, PointerEventType.Exit, mouse, defaultBounds)
    )
    assertFalse(tracker.isHovered)

    assertFalse(
      tracker.onPointerEvent(PointerEventPass.Main, PointerEventType.Exit, mouse, defaultBounds)
    )
    assertFalse(tracker.isHovered)
  }

  @Test
  fun touchEnterAndMoveDoNotActivateHover() {
    val tracker = ScrollbarHoverTracker()
    val touch = listOf(pointerChange(type = PointerType.Touch))

    assertFalse(
      tracker.onPointerEvent(PointerEventPass.Main, PointerEventType.Enter, touch, defaultBounds)
    )
    assertFalse(tracker.isHovered)

    assertFalse(
      tracker.onPointerEvent(PointerEventPass.Main, PointerEventType.Move, touch, defaultBounds)
    )
    assertFalse(tracker.isHovered)
  }

  @Test
  fun pressDoesNotClearHover() {
    val tracker = ScrollbarHoverTracker()
    val mouse = listOf(pointerChange(type = PointerType.Mouse))
    val mousePressed = listOf(pointerChange(type = PointerType.Mouse, pressed = true))

    assertTrue(
      tracker.onPointerEvent(PointerEventPass.Main, PointerEventType.Enter, mouse, defaultBounds)
    )
    assertTrue(tracker.isHovered)

    assertFalse(
      tracker.onPointerEvent(
        PointerEventPass.Initial,
        PointerEventType.Press,
        mousePressed,
        defaultBounds,
      )
    )
    assertTrue(tracker.isHovered)

    assertFalse(
      tracker.onPointerEvent(
        PointerEventPass.Main,
        PointerEventType.Press,
        mousePressed,
        defaultBounds,
      )
    )
    assertTrue(tracker.isHovered)
  }

  @Test
  fun unpressedMouseMoveWithinBoundsActivatesHover() {
    val tracker = ScrollbarHoverTracker()
    val mouse = listOf(pointerChange(type = PointerType.Mouse, position = Offset(150f, 250f)))

    assertTrue(
      tracker.onPointerEvent(PointerEventPass.Main, PointerEventType.Move, mouse, defaultBounds)
    )
    assertTrue(tracker.isHovered)
  }

  @Test
  fun pressedOutOfBoundsOrZeroBoundsMoveDoesNotActivateHover() {
    val tracker = ScrollbarHoverTracker()
    val mousePressed =
      listOf(pointerChange(type = PointerType.Mouse, pressed = true, position = Offset(10f, 20f)))
    val mouseOutOfBounds =
      listOf(pointerChange(type = PointerType.Mouse, position = Offset(301f, 20f)))
    val mouseInBounds = listOf(pointerChange(type = PointerType.Mouse, position = Offset(10f, 20f)))

    assertFalse(
      tracker.onPointerEvent(
        PointerEventPass.Main,
        PointerEventType.Move,
        mousePressed,
        defaultBounds,
      )
    )
    assertFalse(
      tracker.onPointerEvent(
        PointerEventPass.Main,
        PointerEventType.Move,
        mouseOutOfBounds,
        defaultBounds,
      )
    )
    assertFalse(
      tracker.onPointerEvent(
        PointerEventPass.Main,
        PointerEventType.Move,
        mouseInBounds,
        IntSize.Zero,
      )
    )
    assertFalse(tracker.isHovered)
  }

  @Test
  fun nonMainPassesAreIgnored() {
    val tracker = ScrollbarHoverTracker()
    val mouse = listOf(pointerChange(type = PointerType.Mouse))

    assertFalse(
      tracker.onPointerEvent(PointerEventPass.Initial, PointerEventType.Enter, mouse, defaultBounds)
    )
    assertFalse(
      tracker.onPointerEvent(PointerEventPass.Final, PointerEventType.Enter, mouse, defaultBounds)
    )
    assertFalse(tracker.isHovered)

    assertTrue(
      tracker.onPointerEvent(PointerEventPass.Main, PointerEventType.Enter, mouse, defaultBounds)
    )
    assertFalse(
      tracker.onPointerEvent(PointerEventPass.Initial, PointerEventType.Exit, mouse, defaultBounds)
    )
    assertFalse(
      tracker.onPointerEvent(PointerEventPass.Final, PointerEventType.Exit, mouse, defaultBounds)
    )
    assertTrue(tracker.isHovered)
  }

  @Test
  fun resetClearsHoverState() {
    val tracker = ScrollbarHoverTracker()
    val mouse = listOf(pointerChange(type = PointerType.Mouse))

    assertFalse(tracker.reset())
    assertTrue(
      tracker.onPointerEvent(PointerEventPass.Main, PointerEventType.Enter, mouse, defaultBounds)
    )
    assertTrue(tracker.isHovered)

    assertTrue(tracker.reset())
    assertFalse(tracker.isHovered)
    assertFalse(tracker.reset())
  }
}
