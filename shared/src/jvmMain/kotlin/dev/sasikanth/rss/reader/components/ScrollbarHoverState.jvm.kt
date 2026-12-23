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

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.node.UnplacedAwareModifierNode
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.IntSize

internal actual fun Modifier.trackScrollbarHover(state: ScrollbarHoverState): Modifier =
  this then ScrollbarHoverElement(state)

private class ScrollbarHoverElement(private val state: ScrollbarHoverState) :
  ModifierNodeElement<ScrollbarHoverNode>() {
  override fun create(): ScrollbarHoverNode = ScrollbarHoverNode(state)

  override fun update(node: ScrollbarHoverNode) {
    if (node.state !== state) {
      node.state.isHovered = false
      node.state = state
      node.state.isHovered = node.isHovered
    }
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "trackScrollbarHover"
    properties["state"] = state
  }

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is ScrollbarHoverElement) return false
    return state === other.state
  }

  override fun hashCode(): Int = state.hashCode()
}

private class ScrollbarHoverNode(var state: ScrollbarHoverState) :
  Modifier.Node(), PointerInputModifierNode, UnplacedAwareModifierNode {
  private val tracker = ScrollbarHoverTracker()

  val isHovered: Boolean
    get() = tracker.isHovered

  override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
    if (tracker.onPointerEvent(pass, pointerEvent.type, pointerEvent.changes, bounds)) {
      state.isHovered = tracker.isHovered
    }
  }

  override fun onCancelPointerInput() {
    if (tracker.reset()) {
      state.isHovered = false
    }
  }

  override fun onDetach() {
    if (tracker.reset()) {
      state.isHovered = false
    }
  }

  override fun onUnplaced() {
    if (tracker.reset()) {
      state.isHovered = false
    }
  }
}
