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

package dev.sasikanth.rss.reader.feeds.ui.common

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

internal fun Modifier.sourcesTreeDragContainer(
  enabledProvider: () -> Boolean,
  controller: SourcesTreeReorderController,
  haptic: HapticFeedback,
  onLongPressSelectKeyProvider: (key: String) -> Unit,
): Modifier {
  return this.onGloballyPositioned { coords -> controller.updateContainerCoordinates(coords) }
    .pointerInput(controller) {
      awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
        if (controller.consumeActionButtonPress(down.id)) return@awaitEachGesture
        if (controller.isListScrolling()) return@awaitEachGesture
        val buttons = currentEvent.buttons
        val modifiers = currentEvent.keyboardModifiers
        if (
          buttons.isSecondaryPressed ||
            buttons.isTertiaryPressed ||
            modifiers.isMetaPressed ||
            modifiers.isCtrlPressed ||
            modifiers.isShiftPressed
        ) {
          return@awaitEachGesture
        }
        if (down.type == PointerType.Mouse && !buttons.isPrimaryPressed) {
          return@awaitEachGesture
        }
        if (!enabledProvider()) return@awaitEachGesture

        val downRootPos =
          controller.rootPositionOfContainer(down.position) ?: return@awaitEachGesture
        val key = controller.findItemKeyAtRootPosition(downRootPos) ?: return@awaitEachGesture
        val usePointerDrag = down.type == PointerType.Mouse

        if (usePointerDrag) {
          var lastRootPos = downRootPos
          var isDragging = false

          try {
            while (true) {
              val event = awaitPointerEvent(PointerEventPass.Initial)
              val change = event.changes.firstOrNull { it.id == down.id } ?: break
              val currentRootPos =
                controller.rootPositionOfContainer(change.position)
                  ?: (lastRootPos + change.positionChange())
              if (!isDragging) {
                if (!change.pressed) {
                  return@awaitEachGesture
                }
                if (
                  event.buttons.isSecondaryPressed ||
                    event.keyboardModifiers.isMetaPressed ||
                    event.keyboardModifiers.isCtrlPressed ||
                    event.keyboardModifiers.isShiftPressed
                ) {
                  return@awaitEachGesture
                }
                val totalDistance = (currentRootPos - downRootPos).getDistance()
                if (totalDistance >= viewConfiguration.touchSlop) {
                  if (!enabledProvider()) return@awaitEachGesture
                  if (!controller.startDrag(key)) return@awaitEachGesture
                  isDragging = true
                  change.consume()
                  haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                  val initialDelta = currentRootPos - downRootPos
                  lastRootPos = currentRootPos
                  if (initialDelta != Offset.Zero) {
                    controller.onDragDelta(initialDelta)
                  }
                }
              } else {
                change.consume()
                if (!change.pressed) {
                  controller.endDrag(cancelled = false)
                  return@awaitEachGesture
                }
                val screenDelta = currentRootPos - lastRootPos
                lastRootPos = currentRootPos
                if (screenDelta != Offset.Zero) {
                  controller.onDragDelta(screenDelta)
                }
              }
            }
            if (isDragging) {
              controller.endDrag(cancelled = true)
            }
          } catch (e: Throwable) {
            if (isDragging) {
              controller.endDrag(cancelled = true)
            }
            if (e is CancellationException) throw e
          }
        } else {
          val longPress =
            awaitLongPressOrCancellationInitial(
              pointerId = down.id,
              downRootPos = downRootPos,
              timeoutMillis = viewConfiguration.longPressTimeoutMillis,
              touchSlop = viewConfiguration.touchSlop,
              rootPositionOf = { local -> controller.rootPositionOfContainer(local) },
            ) ?: return@awaitEachGesture
          if (!enabledProvider()) return@awaitEachGesture
          if (!controller.startDrag(key, collapseExpandedGroup = false)) return@awaitEachGesture

          haptic.performHapticFeedback(HapticFeedbackType.LongPress)
          val longPressStartRoot =
            controller.rootPositionOfContainer(longPress.position) ?: downRootPos
          var lastRootPos = longPressStartRoot
          var hasMoved = false

          try {
            while (true) {
              val event = awaitPointerEvent(PointerEventPass.Initial)
              val change = event.changes.firstOrNull { it.id == down.id } ?: break
              change.consume()
              if (!change.pressed) {
                if (hasMoved) {
                  controller.endDrag(cancelled = false)
                } else {
                  controller.endDrag(cancelled = true)
                  onLongPressSelectKeyProvider(key)
                }
                return@awaitEachGesture
              }
              val currentRootPos =
                controller.rootPositionOfContainer(change.position)
                  ?: (lastRootPos + change.positionChange())
              if (!hasMoved) {
                val totalDistance = (currentRootPos - longPressStartRoot).getDistance()
                if (totalDistance >= viewConfiguration.touchSlop) {
                  hasMoved = true
                  controller.onDragMovementStarted()
                  val initialDelta = currentRootPos - longPressStartRoot
                  lastRootPos = currentRootPos
                  if (initialDelta != Offset.Zero) {
                    controller.onDragDelta(initialDelta)
                  }
                }
              } else {
                val screenDelta = currentRootPos - lastRootPos
                lastRootPos = currentRootPos
                if (screenDelta != Offset.Zero) {
                  controller.onDragDelta(screenDelta)
                }
              }
            }
            controller.endDrag(cancelled = true)
          } catch (e: Throwable) {
            controller.endDrag(cancelled = true)
            if (e is CancellationException) throw e
          }
        }
      }
    }
}

internal fun Modifier.sourceTreeItemBounds(
  key: String,
  controller: SourcesTreeReorderController,
): Modifier = this.onGloballyPositioned { coords -> controller.updateItemCoordinates(key, coords) }

internal fun Modifier.sourceTreeActionButton(controller: SourcesTreeReorderController): Modifier =
  this then SourceTreeActionButtonElement(controller)

internal class SourceTreePointerTracker {
  private var containerCoordinates: LayoutCoordinates? = null
  private val itemCoordinates = mutableMapOf<String, LayoutCoordinates>()
  private val pressedActionButtonPointerIds = mutableSetOf<PointerId>()

  fun updateContainerCoordinates(coordinates: LayoutCoordinates) {
    containerCoordinates = coordinates
  }

  fun rootPositionOfContainer(localPosition: Offset): Offset? {
    val coords = containerCoordinates ?: return null
    return if (coords.isAttached) coords.localToRoot(localPosition) else null
  }

  fun updateItemCoordinates(key: String, coordinates: LayoutCoordinates) {
    itemCoordinates[key] = coordinates
  }

  fun removeItemCoordinates(key: String) {
    itemCoordinates.remove(key)
  }

  fun markActionButtonPressed(pointerId: PointerId) {
    pressedActionButtonPointerIds.add(pointerId)
  }

  fun consumeActionButtonPress(pointerId: PointerId): Boolean =
    pressedActionButtonPointerIds.remove(pointerId)

  fun findItemKeyAtRootPosition(rootPosition: Offset): String? {
    itemCoordinates.forEach { (key, coords) ->
      if (!coords.isAttached) return@forEach
      val bounds = coords.boundsInRoot()
      if (bounds.width > 0f && bounds.height > 0f && bounds.contains(rootPosition)) {
        return key
      }
    }
    return null
  }
}

private class SourceTreeActionButtonElement(private val controller: SourcesTreeReorderController) :
  ModifierNodeElement<SourceTreeActionButtonNode>() {
  override fun create(): SourceTreeActionButtonNode = SourceTreeActionButtonNode(controller)

  override fun update(node: SourceTreeActionButtonNode) {
    node.controller = controller
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "sourceTreeActionButton"
  }

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is SourceTreeActionButtonElement) return false
    return controller === other.controller
  }

  override fun hashCode(): Int = controller.hashCode()
}

private class SourceTreeActionButtonNode(var controller: SourcesTreeReorderController) :
  Modifier.Node(), PointerInputModifierNode {
  override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
    if (pass != PointerEventPass.Initial || pointerEvent.type != PointerEventType.Press) return
    val changes = pointerEvent.changes
    for (i in changes.indices) {
      controller.markActionButtonPressed(changes[i].id)
    }
  }

  override fun onCancelPointerInput() = Unit
}

private suspend fun AwaitPointerEventScope.awaitLongPressOrCancellationInitial(
  pointerId: PointerId,
  downRootPos: Offset,
  timeoutMillis: Long,
  touchSlop: Float,
  rootPositionOf: (Offset) -> Offset?,
): PointerInputChange? {
  var currentChange: PointerInputChange? = null
  val liftedOrMoved =
    withTimeoutOrNull(timeoutMillis) {
      while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change =
          event.changes.firstOrNull { it.id == pointerId } ?: return@withTimeoutOrNull true
        if (!change.pressed) {
          return@withTimeoutOrNull true
        }
        val currentRootPos = rootPositionOf(change.position) ?: change.position
        if ((currentRootPos - downRootPos).getDistance() >= touchSlop) {
          return@withTimeoutOrNull true
        }
        currentChange = change
      }
    }
  if (liftedOrMoved == true) {
    return null
  }
  return currentChange ?: currentEvent.changes.firstOrNull { it.id == pointerId && it.pressed }
}
