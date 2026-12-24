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

package dev.sasikanth.rss.reader.markdown

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult

internal val LocalReaderSelectionBoundsRegistry =
  compositionLocalOf<ReaderSelectionBoundsRegistry?> { null }

internal data class SelectionBoundsTracker(
  val modifier: Modifier,
  val onTextLayout: ((TextLayoutResult) -> Unit)?,
)

@Composable
internal fun rememberSelectionBoundsTracker(
  text: String,
  existingOnTextLayout: ((TextLayoutResult) -> Unit)? = null,
): SelectionBoundsTracker {
  val registry =
    LocalReaderSelectionBoundsRegistry.current
      ?: return SelectionBoundsTracker(Modifier, existingOnTextLayout)

  val key = remember { Any() }
  val currentText by rememberUpdatedState(text)
  val currentExisting by rememberUpdatedState(existingOnTextLayout)

  DisposableEffect(registry, key) {
    registry.updateText(key, currentText)
    onDispose { registry.unregister(key) }
  }

  SideEffect { registry.updateText(key, text) }

  val trackingModifier =
    remember(registry, key) {
      Modifier.onGloballyPositioned { coords ->
        if (coords.isAttached) {
          registry.updateCoords(key, currentText, coords)
        }
      }
    }
  val trackingOnTextLayout: (TextLayoutResult) -> Unit =
    remember(registry, key) {
      { result ->
        registry.updateLayout(key, currentText, result)
        currentExisting?.invoke(result)
      }
    }

  return SelectionBoundsTracker(trackingModifier, trackingOnTextLayout)
}

internal class ReaderSelectionBoundsRegistry {
  private class Entry(
    var text: String,
    var layoutResult: TextLayoutResult? = null,
    var coords: LayoutCoordinates? = null,
  )

  private val entries = LinkedHashMap<Any, Entry>()

  fun updateText(key: Any, text: String) {
    val existing = entries[key]
    if (existing != null) {
      existing.text = text
    } else {
      entries[key] = Entry(text)
    }
  }

  fun updateLayout(key: Any, text: String, layoutResult: TextLayoutResult) {
    val entry = entries.getOrPut(key) { Entry(text) }
    entry.text = text
    entry.layoutResult = layoutResult
  }

  fun updateCoords(key: Any, text: String, coords: LayoutCoordinates) {
    val entry = entries.getOrPut(key) { Entry(text) }
    entry.text = text
    entry.coords = coords
  }

  fun unregister(key: Any) {
    entries.remove(key)
  }

  fun resolveSelectionBoundsInRoot(
    selectedTexts: List<AnnotatedString>,
    pointerBoundsInRoot: Rect?,
  ): Rect? {
    val nonEmpty = selectedTexts.map { it.text }.filter { it.isNotEmpty() }
    if (nonEmpty.isEmpty()) return null

    val firstText = nonEmpty.first()
    val lastText = nonEmpty.last()
    val isMultiLeaf = nonEmpty.size > 1

    val firstHint = pointerBoundsInRoot?.let { Offset(it.center.x, it.top) }
    val firstRect =
      findBestMatchRect(
        query = firstText,
        hint = firstHint,
        preferSuffix = isMultiLeaf,
        preferPrefix = false,
      ) ?: return null

    if (!isMultiLeaf) return firstRect

    val lastHint = pointerBoundsInRoot?.let { Offset(it.center.x, it.bottom) }
    val lastRect =
      findBestMatchRect(
        query = lastText,
        hint = lastHint,
        preferSuffix = false,
        preferPrefix = true,
      )

    return if (lastRect != null) {
      Rect(
        left = firstRect.left,
        top = minOf(firstRect.top, lastRect.top),
        right = firstRect.right,
        bottom = maxOf(firstRect.bottom, lastRect.bottom),
      )
    } else {
      firstRect
    }
  }

  private fun findBestMatchRect(
    query: String,
    hint: Offset?,
    preferSuffix: Boolean,
    preferPrefix: Boolean,
  ): Rect? {
    var bestRect: Rect? = null
    var bestScore = Float.POSITIVE_INFINITY

    for (entry in entries.values) {
      val layout = entry.layoutResult ?: continue
      val coords = entry.coords?.takeIf { it.isAttached } ?: continue
      val fullText = entry.text
      if (fullText.length < query.length) continue

      var searchFrom = 0
      while (searchFrom <= fullText.length - query.length) {
        val startIdx = fullText.indexOf(query, startIndex = searchFrom)
        if (startIdx < 0) break
        searchFrom = startIdx + 1

        val endIdxExclusive = startIdx + query.length
        val rect =
          computeSelectionRectInRoot(
            layout = layout,
            coords = coords,
            textLength = fullText.length,
            startOffset = startIdx,
            endOffsetInclusive = endIdxExclusive - 1,
          )
        val distance = hint?.let { rectDistanceSquared(rect, it) } ?: 0f
        val edgePenalty =
          when {
            preferSuffix && endIdxExclusive != fullText.length -> 1_000_000f
            preferPrefix && startIdx != 0 -> 1_000_000f
            else -> 0f
          }
        val score = distance + edgePenalty
        if (score < bestScore) {
          bestScore = score
          bestRect = rect
        }
      }
    }
    return bestRect
  }
}

private fun computeSelectionRectInRoot(
  layout: TextLayoutResult,
  coords: LayoutCoordinates,
  textLength: Int,
  startOffset: Int,
  endOffsetInclusive: Int,
): Rect {
  val lastChar = (textLength - 1).coerceAtLeast(0)
  val safeStart = startOffset.coerceIn(0, lastChar)
  val safeEnd = endOffsetInclusive.coerceIn(safeStart, lastChar)
  val startLine = layout.getLineForOffset(safeStart)
  val endLine = layout.getLineForOffset(safeEnd)
  val origin = coords.localToRoot(Offset.Zero)
  val top = origin.y + layout.getLineTop(startLine)
  val bottom = origin.y + layout.getLineBottom(endLine)
  val (left, right) =
    if (startLine == endLine) {
      val startBox = layout.getBoundingBox(safeStart)
      val endBox = layout.getBoundingBox(safeEnd)
      Pair(
        origin.x + minOf(startBox.left, endBox.left),
        origin.x + maxOf(startBox.right, endBox.right),
      )
    } else {
      val startBox = layout.getBoundingBox(safeStart)
      val lineLeft = layout.getLineLeft(startLine)
      val lineRight = layout.getLineRight(startLine)
      Pair(origin.x + minOf(startBox.left, lineRight).coerceAtLeast(lineLeft), origin.x + lineRight)
    }
  return Rect(left = left, top = top, right = right, bottom = bottom)
}

private fun rectDistanceSquared(rect: Rect, point: Offset): Float {
  val dx =
    when {
      point.x < rect.left -> rect.left - point.x
      point.x > rect.right -> point.x - rect.right
      else -> 0f
    }
  val dy =
    when {
      point.y < rect.top -> rect.top - point.y
      point.y > rect.bottom -> point.y - rect.bottom
      else -> 0f
    }
  return dx * dx + dy * dy
}
