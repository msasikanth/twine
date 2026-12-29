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

import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.mikepenz.markdown.annotator.AnnotatorSettings
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.reader.find.ReaderFindLeafMatch
import dev.sasikanth.rss.reader.reader.find.ReaderFindResults
import dev.sasikanth.rss.reader.reader.highlights.ReaderLeafHighlightSpan
import dev.sasikanth.rss.reader.reader.highlights.fillColor
import dev.sasikanth.rss.reader.reader.highlights.underlineColor
import dev.sasikanth.rss.reader.ui.buildSmoothRectPath

@Immutable
internal data class ActiveSpeechHighlight(
  val segmentIndex: Int,
  val leafStartOffset: Int,
  val leafEndOffset: Int,
  val leafSegments: List<String>,
  val activeSegmentIndexInLeaf: Int,
  val highlightColor: Color,
  val onHighlightBoundsMeasured:
    (segmentIndex: Int, topInRootPx: Float, bottomInRootPx: Float) -> Unit,
)

@Immutable
internal data class ActiveFindMatchBounds(
  val matchIndex: Int,
  val topInRootPx: Float,
  val bottomInRootPx: Float,
  val horizontalScrollState: ScrollState? = null,
  val leftInScrollContentPx: Float = 0f,
  val rightInScrollContentPx: Float = 0f,
  val horizontalViewportWidthPx: Int = 0,
)

@Immutable
internal data class ReaderFindPresentation(
  val results: ReaderFindResults,
  val activeMatchIndex: Int,
  val passiveHighlightColor: Color,
  val activeHighlightColor: Color,
  val onActiveMatchBoundsMeasured: (ActiveFindMatchBounds) -> Unit,
) {
  fun matchesForLeaf(leafKey: String): List<ReaderFindLeafMatch> =
    results.matchesByLeafKey[leafKey].orEmpty()
}

@Immutable
internal data class ReaderHighlightsPresentation(
  val spansByLeafKey: Map<String, List<ReaderLeafHighlightSpan>>,
  val isDarkTheme: Boolean,
  val activeJumpHighlightId: String? = null,
  val hasActiveSelection: () -> Boolean = { false },
  val onHighlightClick: (highlightId: String, anchorRectInRoot: Rect) -> Unit = { _, _ -> },
  val onJumpHighlightBoundsMeasured:
    (highlightId: String, topInRootPx: Float, bottomInRootPx: Float) -> Unit =
    { _, _, _ ->
    },
) {
  fun spansForLeaf(leafKey: String): List<ReaderLeafHighlightSpan> =
    spansByLeafKey[leafKey].orEmpty()
}

internal val LocalMarkdownAnnotatorSettings = compositionLocalOf<AnnotatorSettings?> { null }
internal val LocalMarkdownTextColorProducer = compositionLocalOf<ColorProducer?> { null }
internal val LocalActiveSpeechHighlight = compositionLocalOf<ActiveSpeechHighlight?> { null }
internal val LocalReaderFindPresentation = compositionLocalOf<ReaderFindPresentation?> { null }
internal val LocalReaderHighlightsPresentation =
  compositionLocalOf<ReaderHighlightsPresentation?> { null }
internal val SpeechSentenceHorizontalPad = 3.dp
internal val SpeechHighlightVerticalInset = 1.dp
internal val SpeechHighlightCornerRadius = 6.dp
internal val FindHighlightHorizontalPad = 2.dp
internal val FindHighlightVerticalInset = 1.dp
internal val FindHighlightCornerRadius = 4.dp
internal val UserHighlightHorizontalPad = 3.dp
internal val UserHighlightVerticalInset = 1.dp
internal val UserHighlightCornerRadius = 6.dp

internal data class HighlightSegmentCorners(
  val topLeft: Float,
  val topRight: Float,
  val bottomRight: Float,
  val bottomLeft: Float,
) {
  val isUnrounded: Boolean
    get() = topLeft <= 0f && topRight <= 0f && bottomRight <= 0f && bottomLeft <= 0f
}

internal fun resolveHighlightSegmentCorners(
  segmentCount: Int,
  index: Int,
  isRtl: Boolean,
  cornerRadiusPx: Float,
  roundStart: Boolean = true,
  roundEnd: Boolean = true,
): HighlightSegmentCorners {
  if (segmentCount <= 0 || cornerRadiusPx <= 0f) {
    return HighlightSegmentCorners(0f, 0f, 0f, 0f)
  }
  val shouldRoundStart = roundStart && index == 0
  val shouldRoundEnd = roundEnd && index == segmentCount - 1
  val leftRadius =
    if (isRtl) {
      if (shouldRoundEnd) cornerRadiusPx else 0f
    } else {
      if (shouldRoundStart) cornerRadiusPx else 0f
    }
  val rightRadius =
    if (isRtl) {
      if (shouldRoundStart) cornerRadiusPx else 0f
    } else {
      if (shouldRoundEnd) cornerRadiusPx else 0f
    }
  return HighlightSegmentCorners(
    topLeft = leftRadius,
    topRight = rightRadius,
    bottomRight = rightRadius,
    bottomLeft = leftRadius,
  )
}

internal data class SmoothHighlightDrawSegment(val rect: Rect, val path: Path?)

internal data class CachedUserHighlightGeometry(
  val color: HighlightColor,
  val fillSegments: List<SmoothHighlightDrawSegment>,
  val underlineSegments: List<Pair<Offset, Offset>>,
)

internal data class CachedFindHighlightGeometry(
  val matchIndex: Int,
  val segments: List<SmoothHighlightDrawSegment>,
)

internal fun Density.buildUserHighlightGeometries(
  layoutResult: TextLayoutResult,
  spans: List<ReaderLeafHighlightSpan>,
): List<CachedUserHighlightGeometry> {
  if (spans.isEmpty()) return emptyList()
  val textLength = layoutResult.layoutInput.text.length
  val lastLineIndex = layoutResult.lineCount - 1
  if (textLength == 0 || lastLineIndex < 0) return emptyList()

  val cornerRadiusPx = UserHighlightCornerRadius.toPx()
  val horizontalPadPx = UserHighlightHorizontalPad.toPx()
  val verticalInsetPx = UserHighlightVerticalInset.toPx()
  val underlineStrokePx = UserHighlightUnderlineStrokeWidth.toPx()

  return spans.mapNotNull { span ->
    val fillSegments =
      buildSmoothHighlightSegments(
        layoutResult = layoutResult,
        range = span.range,
        horizontalPadPx = horizontalPadPx,
        verticalInsetPx = verticalInsetPx,
        cornerRadiusPx = cornerRadiusPx,
        roundStart = span.roundStart,
        roundEnd = span.roundEnd,
      )
    val underlineSegments =
      if (span.hasNote && !span.range.isEmpty()) {
        val lastVisibleOffset =
          (layoutResult.getLineEnd(lastLineIndex, visibleEnd = false) - 1).coerceIn(
            0,
            textLength - 1,
          )
        val safeStart = span.range.first.coerceIn(0, textLength - 1)
        if (safeStart > lastVisibleOffset) {
          emptyList()
        } else {
          val safeEnd = span.range.last.coerceIn(safeStart, lastVisibleOffset)
          val startLine = layoutResult.getLineForOffset(safeStart).coerceIn(0, lastLineIndex)
          val endLine = layoutResult.getLineForOffset(safeEnd).coerceIn(startLine, lastLineIndex)
          buildList(endLine - startLine + 1) {
            for (line in startLine..endLine) {
              val lineStart = layoutResult.getLineStart(line)
              val lineEndExclusive = layoutResult.getLineEnd(line, visibleEnd = true)
              val segStart = maxOf(safeStart, lineStart)
              val segEnd = minOf(safeEnd, lineEndExclusive - 1)
              if (segEnd < segStart) continue
              val left =
                if (segStart == lineStart) layoutResult.getLineLeft(line)
                else layoutResult.getBoundingBox(segStart).left
              val right =
                if (segEnd == lineEndExclusive - 1) layoutResult.getLineRight(line)
                else layoutResult.getBoundingBox(segEnd).right
              val y = layoutResult.getLineBottom(line) - underlineStrokePx
              if (right > left) {
                add(Offset(left, y) to Offset(right, y))
              }
            }
          }
        }
      } else {
        emptyList()
      }

    if (fillSegments.isEmpty() && underlineSegments.isEmpty()) {
      null
    } else {
      CachedUserHighlightGeometry(
        color = span.color,
        fillSegments = fillSegments,
        underlineSegments = underlineSegments,
      )
    }
  }
}

internal fun DrawScope.drawCachedUserHighlights(
  geometries: List<CachedUserHighlightGeometry>,
  isDarkTheme: Boolean,
) {
  if (geometries.isEmpty()) return
  val underlineStrokePx = UserHighlightUnderlineStrokeWidth.toPx()
  geometries.forEach { geometry ->
    drawSmoothHighlightSegments(geometry.fillSegments, geometry.color.fillColor(isDarkTheme))
    if (geometry.underlineSegments.isNotEmpty()) {
      val lineColor = geometry.color.underlineColor(isDarkTheme)
      geometry.underlineSegments.forEach { (start, end) ->
        drawLine(
          color = lineColor,
          start = start,
          end = end,
          strokeWidth = underlineStrokePx,
          cap = StrokeCap.Round,
        )
      }
    }
  }
}

internal fun Density.buildSpeechHighlightSegments(
  layoutResult: TextLayoutResult,
  range: IntRange,
): List<SmoothHighlightDrawSegment> =
  buildSmoothHighlightSegments(
    layoutResult = layoutResult,
    range = range,
    horizontalPadPx = SpeechSentenceHorizontalPad.toPx(),
    verticalInsetPx = SpeechHighlightVerticalInset.toPx(),
    cornerRadiusPx = SpeechHighlightCornerRadius.toPx(),
  )

internal fun Density.buildFindHighlightGeometries(
  layoutResult: TextLayoutResult,
  matches: List<ReaderFindLeafMatch>,
): List<CachedFindHighlightGeometry> {
  if (matches.isEmpty()) return emptyList()
  val cornerRadiusPx = FindHighlightCornerRadius.toPx()
  val horizontalPadPx = FindHighlightHorizontalPad.toPx()
  val verticalInsetPx = FindHighlightVerticalInset.toPx()
  return matches.mapNotNull { match ->
    val segments =
      buildSmoothHighlightSegments(
        layoutResult = layoutResult,
        range = match.range,
        horizontalPadPx = horizontalPadPx,
        verticalInsetPx = verticalInsetPx,
        cornerRadiusPx = cornerRadiusPx,
      )
    if (segments.isEmpty()) null
    else CachedFindHighlightGeometry(matchIndex = match.matchIndex, segments = segments)
  }
}

internal fun DrawScope.drawCachedFindHighlights(
  geometries: List<CachedFindHighlightGeometry>,
  activeMatchIndex: Int,
  passiveColor: Color,
  activeColor: Color,
) {
  if (geometries.isEmpty()) return
  geometries.forEach { geometry ->
    if (geometry.matchIndex != activeMatchIndex) {
      drawSmoothHighlightSegments(geometry.segments, passiveColor)
    }
  }
  geometries
    .firstOrNull { it.matchIndex == activeMatchIndex }
    ?.let { activeGeometry -> drawSmoothHighlightSegments(activeGeometry.segments, activeColor) }
}

internal fun TextLayoutResult.findHorizontalRangeBounds(range: IntRange): Pair<Float, Float>? {
  val textLength = layoutInput.text.length
  if (textLength == 0 || range.isEmpty()) return null
  val safeStart = range.first.coerceIn(0, textLength - 1)
  val safeEnd = range.last.coerceIn(safeStart, textLength - 1)
  val startBox = getBoundingBox(safeStart)
  val endBox = getBoundingBox(safeEnd)
  return minOf(startBox.left, endBox.left) to maxOf(startBox.right, endBox.right)
}

internal fun buildSmoothHighlightSegments(
  layoutResult: TextLayoutResult,
  range: IntRange,
  horizontalPadPx: Float,
  verticalInsetPx: Float,
  cornerRadiusPx: Float,
  roundStart: Boolean = true,
  roundEnd: Boolean = true,
): List<SmoothHighlightDrawSegment> {
  val textLength = layoutResult.layoutInput.text.length
  val lastLineIndex = layoutResult.lineCount - 1
  if (textLength == 0 || range.isEmpty() || lastLineIndex < 0) return emptyList()

  val lastVisibleOffset =
    (layoutResult.getLineEnd(lastLineIndex, visibleEnd = false) - 1).coerceIn(0, textLength - 1)
  val safeStart = range.first.coerceIn(0, textLength - 1)
  if (safeStart > lastVisibleOffset) return emptyList()
  val safeEnd = range.last.coerceIn(safeStart, lastVisibleOffset)
  val startLine = layoutResult.getLineForOffset(safeStart).coerceIn(0, lastLineIndex)
  val endLine = layoutResult.getLineForOffset(safeEnd).coerceIn(startLine, lastLineIndex)

  val rawSegments = ArrayList<Pair<Rect, Boolean>>(endLine - startLine + 1)
  for (line in startLine..endLine) {
    val lineStart = layoutResult.getLineStart(line)
    val lineEndExclusive = layoutResult.getLineEnd(line, visibleEnd = true)
    val segStart = maxOf(safeStart, lineStart)
    val segEnd = minOf(safeEnd, lineEndExclusive - 1)
    if (segEnd < segStart) continue

    val isEllipsizedToEnd = layoutResult.isLineEllipsized(line) && safeEnd >= lineEndExclusive - 1
    val isRtl = layoutResult.getParagraphDirection(segStart) == ResolvedTextDirection.Rtl
    val rawLeft: Float
    val rawRight: Float
    if (segStart == lineStart && (segEnd == lineEndExclusive - 1 || isEllipsizedToEnd)) {
      rawLeft = layoutResult.getLineLeft(line)
      rawRight = layoutResult.getLineRight(line)
    } else if (isEllipsizedToEnd) {
      val startBox = layoutResult.getBoundingBox(segStart)
      rawLeft = if (isRtl) layoutResult.getLineLeft(line) else startBox.left
      rawRight = if (isRtl) startBox.right else layoutResult.getLineRight(line)
    } else {
      val startBox = layoutResult.getBoundingBox(segStart)
      val endBox = layoutResult.getBoundingBox(segEnd)
      rawLeft = minOf(startBox.left, endBox.left)
      rawRight = maxOf(startBox.right, endBox.right)
    }

    val left = rawLeft - horizontalPadPx
    val right = rawRight + horizontalPadPx
    val rawTop = layoutResult.getLineTop(line)
    val rawBottom = layoutResult.getLineBottom(line)
    val inset = verticalInsetPx.coerceAtMost(((rawBottom - rawTop) * 0.2f).coerceAtLeast(0f))
    val top = rawTop + inset
    val bottom = rawBottom - inset

    if (right > left && bottom > top) {
      rawSegments.add(Rect(left = left, top = top, right = right, bottom = bottom) to isRtl)
    }
  }

  if (rawSegments.isEmpty()) return emptyList()
  return rawSegments.mapIndexed { index, (rect, isRtl) ->
    val corners =
      resolveHighlightSegmentCorners(
        segmentCount = rawSegments.size,
        index = index,
        isRtl = isRtl,
        cornerRadiusPx = cornerRadiusPx,
        roundStart = roundStart,
        roundEnd = roundEnd,
      )
    val path =
      if (corners.isUnrounded) {
        null
      } else {
        buildSmoothRectPath(
          rect = rect,
          topLeftRadiusPx = corners.topLeft,
          topRightRadiusPx = corners.topRight,
          bottomRightRadiusPx = corners.bottomRight,
          bottomLeftRadiusPx = corners.bottomLeft,
        )
      }
    SmoothHighlightDrawSegment(rect = rect, path = path)
  }
}

internal fun DrawScope.drawSmoothHighlightSegments(
  segments: List<SmoothHighlightDrawSegment>,
  color: Color,
) {
  segments.forEach { segment ->
    if (segment.path != null) {
      drawPath(path = segment.path, color = color)
    } else {
      drawRect(color = color, topLeft = segment.rect.topLeft, size = segment.rect.size)
    }
  }
}

internal fun clipUserHighlightsToSlice(
  spans: List<ReaderLeafHighlightSpan>,
  sliceStart: Int,
  sliceEndExclusive: Int,
  preserveInternalEdges: Boolean = false,
): List<ReaderLeafHighlightSpan> {
  if (spans.isEmpty() || sliceEndExclusive <= sliceStart) return emptyList()
  var result: MutableList<ReaderLeafHighlightSpan>? = null
  for (span in spans) {
    val clipped = clipRangeToSlice(span.range, sliceStart, sliceEndExclusive) ?: continue
    if (result == null) result = mutableListOf()
    val containsStart = span.range.first in sliceStart until sliceEndExclusive
    val containsEnd = span.range.last in sliceStart until sliceEndExclusive
    result.add(
      span.copy(
        range = clipped,
        isFirstLeaf = span.isFirstLeaf && containsStart,
        roundStart = if (preserveInternalEdges) span.roundStart && containsStart else true,
        roundEnd = if (preserveInternalEdges) span.roundEnd && containsEnd else true,
      )
    )
  }
  return result ?: emptyList()
}

internal fun clipRangeToSlice(
  range: IntRange?,
  sliceStart: Int,
  sliceEndExclusive: Int,
): IntRange? {
  if (range == null || sliceEndExclusive <= sliceStart) return null
  val clippedStart = maxOf(range.first, sliceStart)
  val clippedEnd = minOf(range.last, sliceEndExclusive - 1)
  if (clippedStart > clippedEnd) return null
  return (clippedStart - sliceStart)..(clippedEnd - sliceStart)
}

internal fun clipFindMatchesToSlice(
  matches: List<ReaderFindLeafMatch>,
  sliceStart: Int,
  sliceEndExclusive: Int,
): List<ReaderFindLeafMatch> {
  if (matches.isEmpty() || sliceEndExclusive <= sliceStart) return emptyList()
  var result: MutableList<ReaderFindLeafMatch>? = null
  for (match in matches) {
    val clipped = clipRangeToSlice(match.range, sliceStart, sliceEndExclusive) ?: continue
    if (result == null) result = mutableListOf()
    result.add(ReaderFindLeafMatch(matchIndex = match.matchIndex, range = clipped))
  }
  return result ?: emptyList()
}

private val UserHighlightUnderlineStrokeWidth = 1.25.dp
