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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PointerInputTest {

  private fun pointerChange(
    type: PointerType = PointerType.Touch,
    pressed: Boolean = false,
    scrollDelta: Offset = Offset.Zero,
    panOffset: Offset = Offset.Zero,
    consumed: Boolean = false,
  ): PointerInputChange =
    PointerInputChange(
        id = PointerId(1L),
        uptimeMillis = 100L,
        position = Offset(10f, 20f),
        pressed = pressed,
        pressure = if (pressed) 1f else 0f,
        previousUptimeMillis = 90L,
        previousPosition = Offset(10f, 20f),
        previousPressed = false,
        isInitiallyConsumed = false,
        type = type,
        scrollDelta = scrollDelta,
        panOffset = panOffset,
      )
      .apply {
        if (consumed) {
          consume()
        }
      }

  @Test
  fun touchOnlyEventsDoNotActivatePointerMode() {
    val touchPress = listOf(pointerChange(type = PointerType.Touch, pressed = true))
    val touchMove = listOf(pointerChange(type = PointerType.Touch, pressed = true))
    val touchRelease = listOf(pointerChange(type = PointerType.Touch, pressed = false))

    assertFalse(isHoverCapablePointerEvent(PointerEventType.Press, false, touchPress))
    assertFalse(isHoverCapablePointerEvent(PointerEventType.Move, false, touchMove))
    assertFalse(isHoverCapablePointerEvent(PointerEventType.Release, false, touchRelease))
  }

  @Test
  fun directStylusPressDoesNotActivatePointerModeWithoutHoverOrSecondaryButton() {
    val stylusPress = listOf(pointerChange(type = PointerType.Stylus, pressed = true))
    assertFalse(isHoverCapablePointerEvent(PointerEventType.Press, false, stylusPress))
    assertTrue(isHoverCapablePointerEvent(PointerEventType.Enter, false, stylusPress))
    assertTrue(isHoverCapablePointerEvent(PointerEventType.Press, true, stylusPress))
  }

  @Test
  fun mouseHoverScrollPanAndSecondaryClickActivatePointerMode() {
    val mouse = listOf(pointerChange(type = PointerType.Mouse))
    val touch = listOf(pointerChange(type = PointerType.Touch))

    assertTrue(isHoverCapablePointerEvent(PointerEventType.Enter, false, mouse))
    assertTrue(isHoverCapablePointerEvent(PointerEventType.Move, false, mouse))
    assertTrue(isHoverCapablePointerEvent(PointerEventType.Press, false, mouse))
    assertTrue(isHoverCapablePointerEvent(PointerEventType.Scroll, false, mouse))
    assertTrue(isHoverCapablePointerEvent(PointerEventType.PanStart, false, mouse))
    assertTrue(isHoverCapablePointerEvent(PointerEventType.PanMove, false, mouse))
    assertTrue(isHoverCapablePointerEvent(PointerEventType.PanEnd, false, mouse))
    assertTrue(isHoverCapablePointerEvent(PointerEventType.Press, true, touch))
  }

  @Test
  fun verticalMouseWheelScrollRespectsDirectionAndBounds() {
    val wheelDown =
      listOf(pointerChange(type = PointerType.Mouse, scrollDelta = Offset(x = 0f, y = 1f)))
    val wheelUp =
      listOf(pointerChange(type = PointerType.Mouse, scrollDelta = Offset(x = 0f, y = -1f)))

    assertEquals(
      MOUSE_WHEEL_SCROLL_MULTIPLIER,
      resolveHorizontalWheelScrollDelta(
        eventType = PointerEventType.Scroll,
        changes = wheelDown,
        canScrollForward = true,
        canScrollBackward = false,
      ),
    )
    assertEquals(
      0f,
      resolveHorizontalWheelScrollDelta(
        eventType = PointerEventType.Scroll,
        changes = wheelDown,
        canScrollForward = false,
        canScrollBackward = true,
      ),
    )
    assertEquals(
      -MOUSE_WHEEL_SCROLL_MULTIPLIER,
      resolveHorizontalWheelScrollDelta(
        eventType = PointerEventType.Scroll,
        changes = wheelUp,
        canScrollForward = false,
        canScrollBackward = true,
      ),
    )
    assertEquals(
      0f,
      resolveHorizontalWheelScrollDelta(
        eventType = PointerEventType.Scroll,
        changes = wheelUp,
        canScrollForward = true,
        canScrollBackward = false,
      ),
    )
  }

  @Test
  fun horizontalAndDiagonalScrollEventsPassThroughToNativeScrollable() {
    val horizontalScroll =
      listOf(pointerChange(type = PointerType.Mouse, scrollDelta = Offset(x = 1f, y = 0f)))
    val diagonalScroll =
      listOf(pointerChange(type = PointerType.Mouse, scrollDelta = Offset(x = 0.5f, y = 1f)))
    val horizontalPan =
      listOf(pointerChange(type = PointerType.Mouse, panOffset = Offset(x = 12f, y = 0f)))
    val diagonalPan =
      listOf(pointerChange(type = PointerType.Mouse, panOffset = Offset(x = 4f, y = 18f)))

    assertEquals(
      0f,
      resolveHorizontalWheelScrollDelta(PointerEventType.Scroll, horizontalScroll, true, true),
    )
    assertEquals(
      0f,
      resolveHorizontalWheelScrollDelta(PointerEventType.Scroll, diagonalScroll, true, true),
    )
    assertEquals(
      0f,
      resolveHorizontalWheelScrollDelta(PointerEventType.PanMove, horizontalPan, true, true),
    )
    assertEquals(
      0f,
      resolveHorizontalWheelScrollDelta(PointerEventType.PanMove, diagonalPan, true, true),
    )
  }

  @Test
  fun ipadVerticalPanScrollUsesPixelDeltaDirectlyAndIgnoresConsumedOrTouchEvents() {
    val verticalPanDown =
      listOf(pointerChange(type = PointerType.Mouse, panOffset = Offset(x = 0f, y = 24f)))
    val verticalPanUp =
      listOf(pointerChange(type = PointerType.Mouse, panOffset = Offset(x = 0f, y = -18f)))
    val consumedWheel =
      listOf(
        pointerChange(
          type = PointerType.Mouse,
          scrollDelta = Offset(x = 0f, y = 1f),
          consumed = true,
        )
      )
    val touchMove = listOf(pointerChange(type = PointerType.Touch, pressed = true))

    assertEquals(
      24f,
      resolveHorizontalWheelScrollDelta(PointerEventType.PanMove, verticalPanDown, true, false),
    )
    assertEquals(
      0f,
      resolveHorizontalWheelScrollDelta(PointerEventType.PanMove, verticalPanDown, false, true),
    )
    assertEquals(
      -18f,
      resolveHorizontalWheelScrollDelta(PointerEventType.PanMove, verticalPanUp, false, true),
    )
    assertEquals(
      0f,
      resolveHorizontalWheelScrollDelta(PointerEventType.Scroll, consumedWheel, true, true),
    )
    assertEquals(
      0f,
      resolveHorizontalWheelScrollDelta(PointerEventType.Move, touchMove, true, true),
    )
  }

  @Test
  fun hoverStateShowsOnMouseHoverIgnoresTouchAndDismissesOnPressUntilExit() {
    val state = PointerHoverState()
    val mouse = listOf(pointerChange(type = PointerType.Mouse, pressed = false))
    val mousePressed = listOf(pointerChange(type = PointerType.Mouse, pressed = true))
    val touch = listOf(pointerChange(type = PointerType.Touch, pressed = true))

    assertFalse(state.onPointerEvent(PointerEventPass.Main, PointerEventType.Enter, touch))
    assertFalse(state.isHovered)

    assertTrue(state.onPointerEvent(PointerEventPass.Main, PointerEventType.Enter, mouse))
    assertTrue(state.isHovered)

    // Clicking dismisses the tooltip on Initial pass before child clickable consumes it.
    assertTrue(state.onPointerEvent(PointerEventPass.Initial, PointerEventType.Press, mousePressed))
    assertFalse(state.isHovered)

    // Slight mouse movement after clicking does not immediately re-open the tooltip.
    assertFalse(state.onPointerEvent(PointerEventPass.Main, PointerEventType.Move, mouse))
    assertFalse(state.isHovered)

    // Leaving and re-entering re-enables hover.
    assertFalse(state.onPointerEvent(PointerEventPass.Main, PointerEventType.Exit, mouse))
    assertTrue(state.onPointerEvent(PointerEventPass.Main, PointerEventType.Move, mouse))
    assertTrue(state.isHovered)

    // Unplaced / cancelled resets hover state.
    assertTrue(state.reset())
    assertFalse(state.isHovered)
  }

  @Test
  fun secondaryContextMenuPressMatchesOnlyInitialSecondaryPress() {
    assertTrue(isSecondaryContextMenuPress(PointerEventPass.Initial, PointerEventType.Press, true))
    assertFalse(isSecondaryContextMenuPress(PointerEventPass.Main, PointerEventType.Press, true))
    assertFalse(
      isSecondaryContextMenuPress(PointerEventPass.Initial, PointerEventType.Release, true)
    )
    assertFalse(
      isSecondaryContextMenuPress(PointerEventPass.Initial, PointerEventType.Press, false)
    )
  }

  @Test
  fun modifierPrimaryClickMatchesOnlyInitialPrimaryPressWithModifier() {
    assertTrue(
      isModifierPrimaryClick(
        pass = PointerEventPass.Initial,
        eventType = PointerEventType.Press,
        isPrimaryPressed = true,
        isModifierPressed = true,
      )
    )
    assertFalse(
      isModifierPrimaryClick(
        pass = PointerEventPass.Main,
        eventType = PointerEventType.Press,
        isPrimaryPressed = true,
        isModifierPressed = true,
      )
    )
    assertFalse(
      isModifierPrimaryClick(
        pass = PointerEventPass.Initial,
        eventType = PointerEventType.Release,
        isPrimaryPressed = true,
        isModifierPressed = true,
      )
    )
    assertFalse(
      isModifierPrimaryClick(
        pass = PointerEventPass.Initial,
        eventType = PointerEventType.Press,
        isPrimaryPressed = false,
        isModifierPressed = true,
      )
    )
    assertFalse(
      isModifierPrimaryClick(
        pass = PointerEventPass.Initial,
        eventType = PointerEventType.Press,
        isPrimaryPressed = true,
        isModifierPressed = false,
      )
    )
  }
}
