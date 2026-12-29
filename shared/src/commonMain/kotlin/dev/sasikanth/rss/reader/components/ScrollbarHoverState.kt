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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.unit.IntSize

@Stable
internal class ScrollbarHoverState {
  var isHovered: Boolean by mutableStateOf(false)
    internal set
}

@Composable
internal fun rememberScrollbarHoverState(): ScrollbarHoverState = remember { ScrollbarHoverState() }

internal expect fun Modifier.trackScrollbarHover(state: ScrollbarHoverState): Modifier

internal class ScrollbarHoverTracker {
  var isHovered: Boolean = false
    private set

  fun onPointerEvent(
    pass: PointerEventPass,
    eventType: PointerEventType,
    changes: List<PointerInputChange>,
    bounds: IntSize,
  ): Boolean {
    if (pass != PointerEventPass.Main) return false

    return when (eventType) {
      PointerEventType.Enter -> {
        if (hasHoverPointerChange(changes)) updateHover(true) else false
      }
      PointerEventType.Move -> {
        if (!isHovered && hasUnpressedInBoundsHoverChange(changes, bounds)) {
          updateHover(true)
        } else {
          false
        }
      }
      PointerEventType.Exit -> updateHover(false)
      else -> false
    }
  }

  fun reset(): Boolean = updateHover(false)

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

private fun hasUnpressedInBoundsHoverChange(
  changes: List<PointerInputChange>,
  bounds: IntSize,
): Boolean {
  if (bounds.width <= 0 || bounds.height <= 0) return false
  val maxX = bounds.width.toFloat()
  val maxY = bounds.height.toFloat()
  for (i in changes.indices) {
    val change = changes[i]
    if (
      change.type != PointerType.Touch &&
        !change.pressed &&
        change.position.x in 0f..maxX &&
        change.position.y in 0f..maxY
    ) {
      return true
    }
  }
  return false
}
