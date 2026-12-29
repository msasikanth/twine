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

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.UnplacedAwareModifierNode
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.launch

internal const val MOUSE_WHEEL_SCROLL_MULTIPLIER = 80f

internal val LocalHasPointer = compositionLocalOf { false }

internal fun isHoverCapablePointerEvent(
  eventType: PointerEventType,
  isSecondaryPressed: Boolean,
  changes: List<PointerInputChange>,
): Boolean {
  if (
    eventType == PointerEventType.Enter ||
      eventType == PointerEventType.Exit ||
      eventType == PointerEventType.Scroll ||
      eventType == PointerEventType.PanStart ||
      eventType == PointerEventType.PanMove ||
      eventType == PointerEventType.PanEnd
  ) {
    return true
  }
  if (isSecondaryPressed) return true
  for (i in changes.indices) {
    if (changes[i].type == PointerType.Mouse) return true
  }
  return false
}

internal fun resolveHorizontalWheelScrollDelta(
  eventType: PointerEventType,
  changes: List<PointerInputChange>,
  canScrollForward: Boolean,
  canScrollBackward: Boolean,
): Float {
  if (changes.isEmpty()) return 0f
  for (i in changes.indices) {
    if (changes[i].isConsumed) return 0f
  }

  val scrollPixels =
    when (eventType) {
      PointerEventType.Scroll -> {
        val scrollDelta = changes[0].scrollDelta
        if (scrollDelta.x != 0f || scrollDelta.y == 0f) return 0f
        scrollDelta.y * MOUSE_WHEEL_SCROLL_MULTIPLIER
      }
      PointerEventType.PanMove -> {
        val panOffset = changes[0].panOffset
        if (panOffset.x != 0f || panOffset.y == 0f) return 0f
        panOffset.y
      }
      else -> return 0f
    }

  val canScroll =
    (scrollPixels > 0f && canScrollForward) || (scrollPixels < 0f && canScrollBackward)
  return if (canScroll) scrollPixels else 0f
}

internal fun isSecondaryContextMenuPress(
  pass: PointerEventPass,
  eventType: PointerEventType,
  isSecondaryPressed: Boolean,
): Boolean =
  pass == PointerEventPass.Initial && eventType == PointerEventType.Press && isSecondaryPressed

internal fun isModifierPrimaryClick(
  pass: PointerEventPass,
  eventType: PointerEventType,
  isPrimaryPressed: Boolean,
  isModifierPressed: Boolean,
): Boolean =
  pass == PointerEventPass.Initial &&
    eventType == PointerEventType.Press &&
    isPrimaryPressed &&
    isModifierPressed

internal class PointerHoverState {
  var isHovered: Boolean = false
    private set

  private var dismissedByPress: Boolean = false

  fun onPointerEvent(
    pass: PointerEventPass,
    eventType: PointerEventType,
    changes: List<PointerInputChange>,
  ): Boolean {
    if (pass == PointerEventPass.Initial) {
      if (eventType == PointerEventType.Press) {
        dismissedByPress = true
        return updateHover(false)
      }
      return false
    }
    if (pass != PointerEventPass.Main) return false

    return when (eventType) {
      PointerEventType.Enter -> {
        if (hasHoverPointerChange(changes)) {
          dismissedByPress = false
          updateHover(true)
        } else {
          false
        }
      }
      PointerEventType.Move -> {
        if (!isHovered && !dismissedByPress && hasUnpressedHoverPointerChange(changes)) {
          updateHover(true)
        } else {
          false
        }
      }
      PointerEventType.Exit -> {
        dismissedByPress = false
        updateHover(false)
      }
      else -> false
    }
  }

  fun reset(): Boolean {
    dismissedByPress = false
    return updateHover(false)
  }

  private fun updateHover(hovered: Boolean): Boolean {
    if (isHovered == hovered) return false
    isHovered = hovered
    return true
  }
}

private fun hasHoverPointerChange(changes: List<PointerInputChange>): Boolean {
  for (i in changes.indices) {
    if (changes[i].type != PointerType.Touch) return true
  }
  return false
}

private fun hasUnpressedHoverPointerChange(changes: List<PointerInputChange>): Boolean {
  for (i in changes.indices) {
    val change = changes[i]
    if (change.type != PointerType.Touch && !change.pressed) return true
  }
  return false
}

internal fun Modifier.detectPointerInput(onPointerDetected: () -> Unit): Modifier =
  this then PointerDetectionElement(onPointerDetected)

internal fun Modifier.onPointerHoverChanged(onHoverChanged: (Boolean) -> Unit): Modifier =
  this then PointerHoverElement(onHoverChanged)

/**
 * Forwards vertical mouse wheel / discrete scroll input to horizontally scrollable containers
 * ([scrollState]) when no horizontal scroll delta is present, leaving horizontal trackpad gestures
 * to Compose's built-in scrollable handling and touch scrolling with zero coroutine overhead.
 */
fun Modifier.scrollOnMouseWheel(scrollState: ScrollableState): Modifier =
  this then MouseWheelScrollElement(scrollState)

/**
 * Reports the position of a secondary pointer click (e.g. mouse right-click or trackpad two-finger
 * click) so callers can anchor a context menu at the click point across all platforms without
 * coroutine overhead during touch scrolling.
 */
fun Modifier.onPointerContextMenu(onContextMenu: (Offset) -> Unit): Modifier =
  this then PointerContextMenuElement(onContextMenu)

fun Modifier.onModifierPrimaryClick(onClick: () -> Unit): Modifier =
  this then ModifierPrimaryClickElement(onClick)

private class PointerDetectionElement(private val onPointerDetected: () -> Unit) :
  ModifierNodeElement<PointerDetectionNode>() {
  override fun create(): PointerDetectionNode = PointerDetectionNode(onPointerDetected)

  override fun update(node: PointerDetectionNode) {
    node.onPointerDetected = onPointerDetected
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "detectPointerInput"
  }

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is PointerDetectionElement) return false
    return onPointerDetected === other.onPointerDetected
  }

  override fun hashCode(): Int = onPointerDetected.hashCode()
}

private class PointerDetectionNode(var onPointerDetected: () -> Unit) :
  Modifier.Node(), PointerInputModifierNode {
  override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
    if (pass != PointerEventPass.Initial) return
    if (
      isHoverCapablePointerEvent(
        eventType = pointerEvent.type,
        isSecondaryPressed = pointerEvent.buttons.isSecondaryPressed,
        changes = pointerEvent.changes,
      )
    ) {
      onPointerDetected()
    }
  }

  override fun onCancelPointerInput() = Unit
}

private class PointerHoverElement(private val onHoverChanged: (Boolean) -> Unit) :
  ModifierNodeElement<PointerHoverNode>() {
  override fun create(): PointerHoverNode = PointerHoverNode(onHoverChanged)

  override fun update(node: PointerHoverNode) {
    node.onHoverChanged = onHoverChanged
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "onPointerHoverChanged"
  }

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is PointerHoverElement) return false
    return onHoverChanged === other.onHoverChanged
  }

  override fun hashCode(): Int = onHoverChanged.hashCode()
}

private class PointerHoverNode(var onHoverChanged: (Boolean) -> Unit) :
  Modifier.Node(), PointerInputModifierNode, UnplacedAwareModifierNode {
  private val hoverState = PointerHoverState()

  override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
    if (hoverState.onPointerEvent(pass, pointerEvent.type, pointerEvent.changes)) {
      onHoverChanged(hoverState.isHovered)
    }
  }

  override fun onCancelPointerInput() {
    if (hoverState.reset()) {
      onHoverChanged(false)
    }
  }

  override fun onDetach() {
    if (hoverState.reset()) {
      onHoverChanged(false)
    }
  }

  override fun onUnplaced() {
    if (hoverState.reset()) {
      onHoverChanged(false)
    }
  }
}

private class MouseWheelScrollElement(private val scrollState: ScrollableState) :
  ModifierNodeElement<MouseWheelScrollNode>() {
  override fun create(): MouseWheelScrollNode = MouseWheelScrollNode(scrollState)

  override fun update(node: MouseWheelScrollNode) {
    node.scrollState = scrollState
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "scrollOnMouseWheel"
    properties["scrollState"] = scrollState
  }

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is MouseWheelScrollElement) return false
    return scrollState == other.scrollState
  }

  override fun hashCode(): Int = scrollState.hashCode()
}

private class MouseWheelScrollNode(var scrollState: ScrollableState) :
  Modifier.Node(), PointerInputModifierNode {
  override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
    if (pass != PointerEventPass.Main) return
    val changes = pointerEvent.changes
    val scrollPixels =
      resolveHorizontalWheelScrollDelta(
        eventType = pointerEvent.type,
        changes = changes,
        canScrollForward = scrollState.canScrollForward,
        canScrollBackward = scrollState.canScrollBackward,
      )
    if (scrollPixels == 0f) return

    for (i in changes.indices) {
      changes[i].consume()
    }
    coroutineScope.launch { scrollState.scrollBy(scrollPixels) }
  }

  override fun onCancelPointerInput() = Unit
}

private class PointerContextMenuElement(private val onContextMenu: (Offset) -> Unit) :
  ModifierNodeElement<PointerContextMenuNode>() {
  override fun create(): PointerContextMenuNode = PointerContextMenuNode(onContextMenu)

  override fun update(node: PointerContextMenuNode) {
    node.onContextMenu = onContextMenu
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "onPointerContextMenu"
  }

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is PointerContextMenuElement) return false
    return onContextMenu === other.onContextMenu
  }

  override fun hashCode(): Int = onContextMenu.hashCode()
}

private class PointerContextMenuNode(var onContextMenu: (Offset) -> Unit) :
  Modifier.Node(), PointerInputModifierNode {
  override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
    if (
      !isSecondaryContextMenuPress(
        pass = pass,
        eventType = pointerEvent.type,
        isSecondaryPressed = pointerEvent.buttons.isSecondaryPressed,
      )
    ) {
      return
    }
    val changes = pointerEvent.changes
    if (changes.isEmpty()) return
    for (i in changes.indices) {
      changes[i].consume()
    }
    onContextMenu(changes[0].position)
  }

  override fun onCancelPointerInput() = Unit
}

private class ModifierPrimaryClickElement(private val onClick: () -> Unit) :
  ModifierNodeElement<ModifierPrimaryClickNode>() {
  override fun create(): ModifierPrimaryClickNode = ModifierPrimaryClickNode(onClick)

  override fun update(node: ModifierPrimaryClickNode) {
    node.onClick = onClick
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "onModifierPrimaryClick"
  }

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is ModifierPrimaryClickElement) return false
    return onClick === other.onClick
  }

  override fun hashCode(): Int = onClick.hashCode()
}

private class ModifierPrimaryClickNode(var onClick: () -> Unit) :
  Modifier.Node(), PointerInputModifierNode {
  override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
    val modifiers = pointerEvent.keyboardModifiers
    val hasModifier = modifiers.isMetaPressed || modifiers.isCtrlPressed || modifiers.isShiftPressed
    if (
      !isModifierPrimaryClick(
        pass = pass,
        eventType = pointerEvent.type,
        isPrimaryPressed = pointerEvent.buttons.isPrimaryPressed,
        isModifierPressed = hasModifier,
      )
    ) {
      return
    }
    val changes = pointerEvent.changes
    if (changes.isEmpty()) return
    for (i in changes.indices) {
      changes[i].consume()
    }
    onClick()
  }

  override fun onCancelPointerInput() = Unit
}
