/*
 * Copyright 2025 Twine Contributors
 *
 * This file is based on multiplatform-markdown-renderer's MarkdownText implementation.
 * The local copy guards LayoutCoordinates access during lazy/pager deactivation on iOS.
 */

package dev.sasikanth.rss.reader.markdown

import androidx.collection.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.toSize
import com.mikepenz.markdown.annotator.AnnotatorSettings
import com.mikepenz.markdown.annotator.DefaultAnnotatorSettings
import com.mikepenz.markdown.annotator.buildMarkdownAnnotatedString
import com.mikepenz.markdown.compose.LocalImageTransformer
import com.mikepenz.markdown.compose.LocalImageWidth
import com.mikepenz.markdown.compose.LocalMarkdownAnimations
import com.mikepenz.markdown.compose.LocalMarkdownAnnotator
import com.mikepenz.markdown.compose.LocalMarkdownColors
import com.mikepenz.markdown.compose.LocalMarkdownComponents
import com.mikepenz.markdown.compose.LocalMarkdownDimens
import com.mikepenz.markdown.compose.LocalMarkdownExtendedSpans
import com.mikepenz.markdown.compose.LocalMarkdownInlineContent
import com.mikepenz.markdown.compose.LocalMarkdownPadding
import com.mikepenz.markdown.compose.LocalMarkdownTypography
import com.mikepenz.markdown.compose.LocalReferenceLinkHandler
import com.mikepenz.markdown.compose.components.MarkdownComponentModel
import com.mikepenz.markdown.compose.elements.MarkdownCodeBackground
import com.mikepenz.markdown.compose.elements.MarkdownCodeBlock
import com.mikepenz.markdown.compose.elements.MarkdownCodeFence
import com.mikepenz.markdown.compose.extendedspans.ExtendedSpans
import com.mikepenz.markdown.compose.extendedspans.drawBehind
import com.mikepenz.markdown.model.ImageTransformer
import com.mikepenz.markdown.model.ImageWidth
import com.mikepenz.markdown.model.MarkdownAnnotator
import com.mikepenz.markdown.model.MarkdownAnnotatorConfig
import com.mikepenz.markdown.model.ReferenceLinkHandler
import com.mikepenz.markdown.utils.MARKDOWN_TAG_IMAGE_URL
import com.mikepenz.markdown.utils.codeSpanStyle
import com.mikepenz.markdown.utils.getUnescapedTextInNode
import dev.sasikanth.rss.reader.components.HorizontalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.media.tts.SpeechTextHighlightMatcher
import dev.sasikanth.rss.reader.reader.find.ReaderFindLeafMatch
import dev.sasikanth.rss.reader.reader.find.ReaderFindResults
import dev.sasikanth.rss.reader.reader.highlights.ReaderLeafHighlightSpan
import dev.sasikanth.rss.reader.reader.highlights.fillColor
import dev.sasikanth.rss.reader.reader.highlights.underlineColor
import dev.sasikanth.rss.reader.reader.page.ui.markdownNodeKey
import dev.sasikanth.rss.reader.ui.LocalImageSharedElementScopeKey
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.buildSmoothRectPath
import dev.snipme.highlights.Highlights
import dev.snipme.highlights.model.BoldHighlight
import dev.snipme.highlights.model.ColorHighlight
import dev.snipme.highlights.model.SyntaxLanguage
import dev.snipme.highlights.model.SyntaxThemes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.findChildOfType
import org.intellij.markdown.ast.getTextInNode
import org.intellij.markdown.flavours.gfm.GFMTokenTypes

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
private val UserHighlightUnderlineStrokeWidth = 1.25.dp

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

internal const val MAX_CODE_CHUNK_LINES = 25
internal const val MAX_CODE_CHUNK_CHARS = 1_500
internal const val MAX_CODE_LINE_LENGTH = 500
internal const val MAX_TEXT_SEGMENT_LENGTH = 2_500

private data class HighlightedCodeCacheKey(
  val code: String,
  val language: String?,
  val isDarkTheme: Boolean,
)

private val HighlightedCodeCache = LruCache<HighlightedCodeCacheKey, AnnotatedString>(maxSize = 32)
private val AtomLightSyntaxTheme = SyntaxThemes.atom(darkMode = false)
private val AtomDarkSyntaxTheme = SyntaxThemes.atom(darkMode = true)

@Composable
internal fun rememberAnnotatorSettings(
  linkTextSpanStyle: TextLinkStyles = LocalMarkdownTypography.current.textLink,
  codeSpanStyle: SpanStyle = LocalMarkdownTypography.current.codeSpanStyle,
  annotator: MarkdownAnnotator = LocalMarkdownAnnotator.current,
  referenceLinkHandler: ReferenceLinkHandler? = LocalReferenceLinkHandler.current,
  uriHandler: UriHandler = LocalUriHandler.current,
  highlightSpanStyle: SpanStyle =
    LocalMarkdownColors.current.let {
      SpanStyle(color = it.highlightText, background = it.highlightBackground)
    },
): AnnotatorSettings {
  return remember(
    linkTextSpanStyle,
    codeSpanStyle,
    annotator,
    referenceLinkHandler,
    uriHandler,
    highlightSpanStyle,
  ) {
    DefaultAnnotatorSettings(
      linkTextSpanStyle = linkTextSpanStyle,
      codeSpanStyle = codeSpanStyle,
      annotator = annotator,
      referenceLinkHandler = referenceLinkHandler,
      linkInteractionListener = { link ->
        val annotationUrl = (link as? LinkAnnotation.Url)?.url
        if (annotationUrl != null) {
          val foundReference =
            referenceLinkHandler?.find(annotationUrl)?.takeIf { it.isNotEmpty() } ?: annotationUrl
          try {
            uriHandler.openUri(foundReference)
          } catch (t: Throwable) {
            println("Could not open the provided url: $foundReference // ${t.message}")
          }
        }
      },
      highlightSpanStyle = highlightSpanStyle,
    )
  }
}

@Composable
fun SafeMarkdownText(
  content: String,
  node: ASTNode,
  modifier: Modifier = Modifier,
  style: TextStyle = LocalMarkdownTypography.current.text,
) {
  val annotated = remember(content) { AnnotatedString(content) }
  SafeMarkdownText(annotated, node, modifier, style, sourceContent = content)
}

@Composable
fun SafeMarkdownText(
  content: String,
  node: ASTNode,
  style: TextStyle,
  modifier: Modifier = Modifier,
  contentChildType: IElementType? = null,
  annotatorSettings: AnnotatorSettings =
    LocalMarkdownAnnotatorSettings.current ?: rememberAnnotatorSettings(),
) {
  val childNode =
    remember(node, contentChildType) { contentChildType?.run(node::findChildOfType) ?: node }
  val styledText =
    remember(content, childNode, style, annotatorSettings) {
      buildAnnotatedString {
        pushStyle(style.toSpanStyle())
        buildMarkdownAnnotatedString(
          content = content,
          node = childNode,
          annotatorSettings = annotatorSettings,
        )
        pop()
      }
    }

  SafeMarkdownText(
    content = styledText,
    node = node,
    modifier = modifier,
    style = style,
    sourceContent = content,
  )
}

@Composable
fun SafeMarkdownText(
  content: AnnotatedString,
  node: ASTNode,
  modifier: Modifier = Modifier,
  style: TextStyle = LocalMarkdownTypography.current.text,
  extendedSpans: ExtendedSpans? = LocalMarkdownExtendedSpans.current.extendedSpans?.invoke(),
  sourceContent: String? = null,
) {
  SafeMarkdownText(
    content = content,
    node = node,
    modifier = modifier,
    style = style,
    onTextLayout = null,
    sourceContent = sourceContent,
    extendedSpans = extendedSpans,
  )
}

@Composable
fun SafeMarkdownText(
  content: AnnotatedString,
  node: ASTNode,
  modifier: Modifier = Modifier,
  style: TextStyle = LocalMarkdownTypography.current.text,
  onTextLayout: ((TextLayoutResult, Color?) -> Unit)?,
  sourceContent: String? = null,
  extendedSpans: ExtendedSpans? = null,
) {
  val imageNodes = remember(node) { collectImageNodes(node) }
  val inlineContent = LocalMarkdownInlineContent.current.inlineContent
  val speechHighlight = LocalActiveSpeechHighlight.current
  val matchesSpeechLeaf =
    speechHighlight != null &&
      node.startOffset >= speechHighlight.leafStartOffset &&
      node.endOffset <= speechHighlight.leafEndOffset &&
      node.type != GFMTokenTypes.CHECK_BOX
  val isExactSpeechLeaf =
    speechHighlight != null &&
      node.startOffset == speechHighlight.leafStartOffset &&
      node.endOffset == speechHighlight.leafEndOffset
  val highlightRange =
    if (matchesSpeechLeaf) {
      remember(
        content.text,
        speechHighlight.leafSegments,
        speechHighlight.activeSegmentIndexInLeaf,
        isExactSpeechLeaf,
      ) {
        SpeechTextHighlightMatcher.findHighlightRange(
          renderedText = content.text,
          leafSegments = speechHighlight.leafSegments,
          activeSegmentIndexInLeaf = speechHighlight.activeSegmentIndexInLeaf,
          fallbackToFullText = isExactSpeechLeaf,
        )
      }
    } else {
      null
    }
  val highlightColor =
    if (highlightRange != null) speechHighlight?.highlightColor ?: Color.Unspecified
    else Color.Unspecified
  val activeSegmentIndex = if (highlightRange != null) speechHighlight?.segmentIndex else null
  val onHighlightBoundsMeasured =
    if (highlightRange != null) speechHighlight?.onHighlightBoundsMeasured else null
  val findPresentation = LocalReaderFindPresentation.current
  val leafFindMatches = findPresentation?.matchesForLeaf(node.markdownNodeKey()).orEmpty()
  val highlightsPresentation = LocalReaderHighlightsPresentation.current
  val leafUserHighlights = highlightsPresentation?.spansForLeaf(node.markdownNodeKey()).orEmpty()

  if (imageNodes.isEmpty()) {
    val hasLinks = remember(content) { content.getLinkAnnotations(0, content.length).isNotEmpty() }
    if (hasLinks) {
      Box(modifier = modifier.semantics { isTraversalGroup = true }) {
        SafeMarkdownTextSegment(
          segment = content,
          modifier = Modifier,
          style = style,
          inlineContent = inlineContent,
          extendedSpans = extendedSpans,
          onTextLayout = onTextLayout,
          hasLinks = true,
          highlightRange = highlightRange,
          speechSegmentIndex = activeSegmentIndex,
          onHighlightBoundsMeasured = onHighlightBoundsMeasured,
          highlightColor = highlightColor,
          findMatches = leafFindMatches,
          findPresentation = findPresentation,
          userHighlights = leafUserHighlights,
          highlightsPresentation = highlightsPresentation,
        )
      }
    } else {
      SafeMarkdownTextSegment(
        segment = content,
        modifier = modifier,
        style = style,
        inlineContent = inlineContent,
        extendedSpans = extendedSpans,
        onTextLayout = onTextLayout,
        hasLinks = false,
        highlightRange = highlightRange,
        speechSegmentIndex = activeSegmentIndex,
        onHighlightBoundsMeasured = onHighlightBoundsMeasured,
        highlightColor = highlightColor,
        findMatches = leafFindMatches,
        findPresentation = findPresentation,
        userHighlights = leafUserHighlights,
        highlightsPresentation = highlightsPresentation,
      )
    }
    return
  }

  SafeMarkdownTextWithInlineImages(
    content = content,
    node = node,
    imageNodes = imageNodes,
    userInlineContent = inlineContent,
    modifier = modifier,
    style = style,
    onTextLayout = onTextLayout,
    sourceContent = sourceContent,
    extendedSpans = extendedSpans,
    highlightRange = highlightRange,
    speechSegmentIndex = activeSegmentIndex,
    onHighlightBoundsMeasured = onHighlightBoundsMeasured,
    highlightColor = highlightColor,
    findMatches = leafFindMatches,
    findPresentation = findPresentation,
    userHighlights = leafUserHighlights,
    highlightsPresentation = highlightsPresentation,
  )
}

@Composable
private fun SafeMarkdownTextWithInlineImages(
  content: AnnotatedString,
  node: ASTNode,
  imageNodes: List<ASTNode>,
  userInlineContent: Map<String, InlineTextContent>,
  modifier: Modifier,
  style: TextStyle,
  onTextLayout: ((TextLayoutResult, Color?) -> Unit)?,
  sourceContent: String?,
  extendedSpans: ExtendedSpans?,
  highlightRange: IntRange? = null,
  speechSegmentIndex: Int? = null,
  onHighlightBoundsMeasured: ((Int, Float, Float) -> Unit)? = null,
  highlightColor: Color = Color.Unspecified,
  findMatches: List<ReaderFindLeafMatch> = emptyList(),
  findPresentation: ReaderFindPresentation? = null,
  userHighlights: List<ReaderLeafHighlightSpan> = emptyList(),
  highlightsPresentation: ReaderHighlightsPresentation? = null,
) {
  val transformer = LocalImageTransformer.current
  val inlineImageWidth = LocalImageWidth.current
  val density = LocalDensity.current
  val inlineImageAsBlock = LocalMarkdownAnnotator.current.config.inlineImageAsBlock

  val containerSize = remember { mutableStateOf(Size.Unspecified) }
  val imageSizeByLink = remember { mutableStateMapOf<String, Size>() }

  val lineHeightPx =
    with(density) {
      val fontSizePx = toPxOrZero(style.fontSize, relativeToPx = 0f)
      when {
        style.lineHeight.isSpecified -> toPxOrZero(style.lineHeight, relativeToPx = fontSizePx)
        else -> fontSizePx
      }
    }

  val resolved by
    remember(
      node,
      userInlineContent,
      content,
      transformer,
      inlineImageWidth,
      lineHeightPx,
      inlineImageAsBlock,
      imageNodes,
      density,
    ) {
      derivedStateOf {
        val blocks = mutableListOf<BlockImageRange>()
        val map =
          userInlineContent +
            buildImageInlineContent(
              content = content,
              node = node,
              transformer = transformer,
              density = density,
              containerSize = containerSize.value,
              inlineImageWidth = inlineImageWidth,
              imageSizeByLink = imageSizeByLink,
              lineHeightPx = lineHeightPx,
              inlineImageAsBlock = inlineImageAsBlock,
              imageNodes = imageNodes,
              onBlockImage = { range -> blocks += range },
              imageSizeChanged = { link, size ->
                if (imageSizeByLink[link] != size) {
                  imageSizeByLink[link] = size
                }
              },
            )
        map to blocks.sortedBy { it.start }
      }
    }
  val resolvedInlineContent = resolved.first
  val blockImageRanges = resolved.second

  if (blockImageRanges.isEmpty()) {
    val hasLinks = remember(content) { content.getLinkAnnotations(0, content.length).isNotEmpty() }
    if (hasLinks) {
      Box(
        modifier =
          modifier
            .semantics { isTraversalGroup = true }
            .onPlaced { coordinates -> containerSize.updateFromParent(coordinates) }
      ) {
        SafeMarkdownTextSegment(
          segment = content,
          modifier = Modifier,
          style = style,
          inlineContent = resolvedInlineContent,
          extendedSpans = extendedSpans,
          onTextLayout = onTextLayout,
          hasLinks = true,
          highlightRange = highlightRange,
          speechSegmentIndex = speechSegmentIndex,
          onHighlightBoundsMeasured = onHighlightBoundsMeasured,
          highlightColor = highlightColor,
          findMatches = findMatches,
          findPresentation = findPresentation,
          userHighlights = userHighlights,
          highlightsPresentation = highlightsPresentation,
        )
      }
    } else {
      SafeMarkdownTextSegment(
        segment = content,
        modifier = modifier.onPlaced { coordinates -> containerSize.updateFromParent(coordinates) },
        style = style,
        inlineContent = resolvedInlineContent,
        extendedSpans = extendedSpans,
        onTextLayout = onTextLayout,
        hasLinks = false,
        highlightRange = highlightRange,
        speechSegmentIndex = speechSegmentIndex,
        onHighlightBoundsMeasured = onHighlightBoundsMeasured,
        highlightColor = highlightColor,
        findMatches = findMatches,
        findPresentation = findPresentation,
        userHighlights = userHighlights,
        highlightsPresentation = highlightsPresentation,
      )
    }
  } else {
    val components = LocalMarkdownComponents.current
    val typography = LocalMarkdownTypography.current
    Column(
      modifier =
        modifier
          .semantics { isTraversalGroup = true }
          .onPlaced { coordinates -> containerSize.updateFromParent(coordinates) }
    ) {
      var cursor = 0
      blockImageRanges.forEach { range ->
        if (range.start > cursor) {
          val sliceStart = cursor
          val sliceEnd = range.start
          val segment = content.subSequence(sliceStart, sliceEnd)
          val segmentHighlightRange = clipRangeToSlice(highlightRange, sliceStart, sliceEnd)
          val segmentFindMatches = clipFindMatchesToSlice(findMatches, sliceStart, sliceEnd)
          val segmentUserHighlights =
            clipUserHighlightsToSlice(userHighlights, sliceStart, sliceEnd)
          SafeMarkdownTextSegment(
            segment = segment,
            modifier = Modifier,
            style = style,
            inlineContent = resolvedInlineContent,
            extendedSpans = extendedSpans,
            onTextLayout = onTextLayout,
            hasLinks = null,
            highlightRange = segmentHighlightRange,
            speechSegmentIndex = if (segmentHighlightRange != null) speechSegmentIndex else null,
            onHighlightBoundsMeasured =
              if (segmentHighlightRange != null) onHighlightBoundsMeasured else null,
            highlightColor = highlightColor,
            findMatches = segmentFindMatches,
            findPresentation = findPresentation,
            userHighlights = segmentUserHighlights,
            highlightsPresentation = highlightsPresentation,
          )
        }
        CompositionLocalProvider(
          LocalImageSharedElementScopeKey provides
            "${LocalImageSharedElementScopeKey.current}:${range.start}"
        ) {
          if (sourceContent != null && range.imageNode != null) {
            components.image(MarkdownComponentModel(sourceContent, range.imageNode, typography))
          } else {
            BlockFallbackImage(range.url)
          }
        }
        cursor = range.end
      }
      if (cursor < content.length) {
        val sliceStart = cursor
        val sliceEnd = content.length
        val segment = content.subSequence(sliceStart, sliceEnd)
        val segmentHighlightRange = clipRangeToSlice(highlightRange, sliceStart, sliceEnd)
        val segmentFindMatches = clipFindMatchesToSlice(findMatches, sliceStart, sliceEnd)
        val segmentUserHighlights = clipUserHighlightsToSlice(userHighlights, sliceStart, sliceEnd)
        SafeMarkdownTextSegment(
          segment = segment,
          modifier = Modifier,
          style = style,
          inlineContent = resolvedInlineContent,
          extendedSpans = extendedSpans,
          onTextLayout = onTextLayout,
          hasLinks = null,
          highlightRange = segmentHighlightRange,
          speechSegmentIndex = if (segmentHighlightRange != null) speechSegmentIndex else null,
          onHighlightBoundsMeasured =
            if (segmentHighlightRange != null) onHighlightBoundsMeasured else null,
          highlightColor = highlightColor,
          findMatches = segmentFindMatches,
          findPresentation = findPresentation,
          userHighlights = segmentUserHighlights,
          highlightsPresentation = highlightsPresentation,
        )
      }
    }
  }
}

@Composable
private fun SafeMarkdownTextSegment(
  segment: AnnotatedString,
  modifier: Modifier,
  style: TextStyle,
  inlineContent: Map<String, InlineTextContent>,
  extendedSpans: ExtendedSpans?,
  onTextLayout: ((TextLayoutResult, Color?) -> Unit)?,
  hasLinks: Boolean?,
  highlightRange: IntRange? = null,
  speechSegmentIndex: Int? = null,
  onHighlightBoundsMeasured: ((Int, Float, Float) -> Unit)? = null,
  highlightColor: Color = Color.Unspecified,
  findMatches: List<ReaderFindLeafMatch> = emptyList(),
  findPresentation: ReaderFindPresentation? = null,
  userHighlights: List<ReaderLeafHighlightSpan> = emptyList(),
  highlightsPresentation: ReaderHighlightsPresentation? = null,
) {
  val animations = LocalMarkdownAnimations.current
  val textColorProducer = LocalMarkdownTextColorProducer.current
  val fallbackColor = LocalMarkdownColors.current.text
  val colorProducer =
    remember(style, textColorProducer, fallbackColor) {
      ColorProducer {
        when {
          style.color.isSpecified -> style.color
          textColorProducer != null -> textColorProducer()
          else -> fallbackColor
        }
      }
    }

  val extended =
    if (extendedSpans != null) remember(segment, extendedSpans) { extendedSpans.extend(segment) }
    else segment
  val segmentDrawModifier =
    if (extendedSpans != null) modifier.drawBehind(extendedSpans) else modifier
  val hasSegmentLinks =
    hasLinks ?: remember(segment) { segment.getLinkAnnotations(0, segment.length).isNotEmpty() }
  val finalModifier =
    if (hasSegmentLinks) {
      segmentDrawModifier.semantics(mergeDescendants = true) {}
    } else {
      segmentDrawModifier
    }

  val shouldMeasureSpeechHighlight =
    highlightRange != null && speechSegmentIndex != null && onHighlightBoundsMeasured != null
  val hasFindMatches = findPresentation != null && findMatches.isNotEmpty()
  val hasUserHighlights = highlightsPresentation != null && userHighlights.isNotEmpty()

  if (
    extendedSpans == null &&
      onTextLayout == null &&
      inlineContent.isEmpty() &&
      segment.length > MAX_TEXT_SEGMENT_LENGTH
  ) {
    val chunkRanges = remember(segment) { chunkMarkdownRanges(segment) }
    if (chunkRanges.size > 1) {
      Column(modifier = modifier) {
        chunkRanges.forEach { range ->
          val chunk = segment.subSequence(range.first, range.last + 1)
          val chunkHasLinks =
            remember(chunk) { chunk.getLinkAnnotations(0, chunk.length).isNotEmpty() }
          val chunkModifier =
            if (chunkHasLinks) {
              Modifier.semantics(mergeDescendants = true) {}
            } else {
              Modifier
            }
          val chunkHighlightRange =
            if (shouldMeasureSpeechHighlight) {
              clipRangeToSlice(highlightRange, range.first, range.last + 1)
            } else {
              null
            }
          val chunkFindMatches =
            if (hasFindMatches) {
              clipFindMatchesToSlice(findMatches, range.first, range.last + 1)
            } else {
              emptyList()
            }
          val chunkUserHighlights =
            if (hasUserHighlights) {
              clipUserHighlightsToSlice(
                spans = userHighlights,
                sliceStart = range.first,
                sliceEndExclusive = range.last + 1,
                preserveInternalEdges = true,
              )
            } else {
              emptyList()
            }
          if (
            (chunkHighlightRange != null &&
              speechSegmentIndex != null &&
              onHighlightBoundsMeasured != null) ||
              (findPresentation != null && chunkFindMatches.isNotEmpty()) ||
              (highlightsPresentation != null && chunkUserHighlights.isNotEmpty())
          ) {
            MeasuredHighlightBasicText(
              text = chunk,
              modifier = animations.animateTextSize(chunkModifier),
              style = style,
              inlineContent = emptyMap(),
              colorProducer = colorProducer,
              highlightRange = chunkHighlightRange,
              speechSegmentIndex = if (chunkHighlightRange != null) speechSegmentIndex else null,
              onTextLayout = null,
              onHighlightBoundsMeasured =
                if (chunkHighlightRange != null) onHighlightBoundsMeasured else null,
              highlightColor = highlightColor,
              findMatches = chunkFindMatches,
              findPresentation = findPresentation,
              userHighlights = chunkUserHighlights,
              highlightsPresentation = highlightsPresentation,
            )
          } else {
            val selectionTracker = rememberSelectionBoundsTracker(chunk.text)
            BasicText(
              text = chunk,
              modifier = animations.animateTextSize(chunkModifier).then(selectionTracker.modifier),
              style = style,
              onTextLayout = selectionTracker.onTextLayout,
              color = colorProducer,
            )
          }
        }
      }
      return
    }
  }

  val textLayoutCallback: ((TextLayoutResult) -> Unit)? =
    if (extendedSpans != null || onTextLayout != null) {
      { result ->
        extendedSpans?.onTextLayout(result, fallbackColor)
        onTextLayout?.invoke(result, fallbackColor)
      }
    } else {
      null
    }

  if (shouldMeasureSpeechHighlight || hasFindMatches || hasUserHighlights) {
    MeasuredHighlightBasicText(
      text = extended,
      modifier = animations.animateTextSize(finalModifier),
      style = style,
      inlineContent = inlineContent,
      colorProducer = colorProducer,
      highlightRange = highlightRange,
      speechSegmentIndex = speechSegmentIndex,
      onTextLayout = textLayoutCallback,
      onHighlightBoundsMeasured = onHighlightBoundsMeasured,
      highlightColor = highlightColor,
      findMatches = findMatches,
      findPresentation = findPresentation,
      userHighlights = userHighlights,
      highlightsPresentation = highlightsPresentation,
    )
  } else {
    val selectionTracker = rememberSelectionBoundsTracker(extended.text, textLayoutCallback)
    BasicText(
      text = extended,
      modifier = animations.animateTextSize(finalModifier).then(selectionTracker.modifier),
      style = style,
      inlineContent = inlineContent,
      onTextLayout = selectionTracker.onTextLayout,
      color = colorProducer,
    )
  }
}

@Composable
private fun MeasuredHighlightBasicText(
  text: AnnotatedString,
  modifier: Modifier,
  style: TextStyle,
  inlineContent: Map<String, InlineTextContent>,
  colorProducer: ColorProducer,
  highlightRange: IntRange?,
  speechSegmentIndex: Int?,
  onTextLayout: ((TextLayoutResult) -> Unit)?,
  onHighlightBoundsMeasured: ((Int, Float, Float) -> Unit)?,
  highlightColor: Color = Color.Unspecified,
  findMatches: List<ReaderFindLeafMatch> = emptyList(),
  findPresentation: ReaderFindPresentation? = null,
  userHighlights: List<ReaderLeafHighlightSpan> = emptyList(),
  highlightsPresentation: ReaderHighlightsPresentation? = null,
) {
  var textLayoutResult by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
  var layoutCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
  var textRootTopPx by remember(speechSegmentIndex) { mutableStateOf<Float?>(null) }
  var lineTopPx by remember(speechSegmentIndex, highlightRange) { mutableStateOf<Float?>(null) }
  var lineBottomPx by remember(speechSegmentIndex, highlightRange) { mutableStateOf<Float?>(null) }

  val activeFindMatch =
    if (findPresentation != null) {
      findMatches.firstOrNull { it.matchIndex == findPresentation.activeMatchIndex }
    } else {
      null
    }
  val activeFindMatchIndex = activeFindMatch?.matchIndex
  var findRootTopPx by remember(activeFindMatchIndex) { mutableStateOf<Float?>(null) }
  var findLineTopPx by
    remember(activeFindMatchIndex, activeFindMatch?.range) { mutableStateOf<Float?>(null) }
  var findLineBottomPx by
    remember(activeFindMatchIndex, activeFindMatch?.range) { mutableStateOf<Float?>(null) }

  val activeJumpSpan =
    if (highlightsPresentation?.activeJumpHighlightId != null) {
      userHighlights.firstOrNull {
        it.highlightId == highlightsPresentation.activeJumpHighlightId && it.isFirstLeaf
      }
    } else {
      null
    }
  val activeJumpHighlightId = activeJumpSpan?.highlightId
  var jumpRootTopPx by remember(activeJumpHighlightId) { mutableStateOf<Float?>(null) }
  var jumpLineTopPx by
    remember(activeJumpHighlightId, activeJumpSpan?.range) { mutableStateOf<Float?>(null) }
  var jumpLineBottomPx by
    remember(activeJumpHighlightId, activeJumpSpan?.range) { mutableStateOf<Float?>(null) }

  LaunchedEffect(
    speechSegmentIndex,
    onHighlightBoundsMeasured,
    textRootTopPx,
    lineTopPx,
    lineBottomPx,
  ) {
    val segIndex = speechSegmentIndex ?: return@LaunchedEffect
    val callback = onHighlightBoundsMeasured ?: return@LaunchedEffect
    val rootTop = textRootTopPx ?: return@LaunchedEffect
    val top = lineTopPx ?: return@LaunchedEffect
    val bottom = lineBottomPx ?: return@LaunchedEffect
    callback(segIndex, rootTop + top, rootTop + bottom)
  }

  LaunchedEffect(
    activeFindMatchIndex,
    findPresentation?.onActiveMatchBoundsMeasured,
    findRootTopPx,
    findLineTopPx,
    findLineBottomPx,
  ) {
    val matchIdx = activeFindMatchIndex ?: return@LaunchedEffect
    val callback = findPresentation?.onActiveMatchBoundsMeasured ?: return@LaunchedEffect
    val rootTop = findRootTopPx ?: return@LaunchedEffect
    val top = findLineTopPx ?: return@LaunchedEffect
    val bottom = findLineBottomPx ?: return@LaunchedEffect
    callback(
      ActiveFindMatchBounds(
        matchIndex = matchIdx,
        topInRootPx = rootTop + top,
        bottomInRootPx = rootTop + bottom,
      )
    )
  }

  LaunchedEffect(
    activeJumpHighlightId,
    highlightsPresentation?.onJumpHighlightBoundsMeasured,
    jumpRootTopPx,
    jumpLineTopPx,
    jumpLineBottomPx,
  ) {
    val jumpId = activeJumpHighlightId ?: return@LaunchedEffect
    val callback = highlightsPresentation?.onJumpHighlightBoundsMeasured ?: return@LaunchedEffect
    val rootTop = jumpRootTopPx ?: return@LaunchedEffect
    val top = jumpLineTopPx ?: return@LaunchedEffect
    val bottom = jumpLineBottomPx ?: return@LaunchedEffect
    callback(jumpId, rootTop + top, rootTop + bottom)
  }

  val selectionTracker = rememberSelectionBoundsTracker(text.text, onTextLayout)
  BasicText(
    text = text,
    modifier =
      Modifier.drawWithCache {
          val layout = textLayoutResult
          val userGeometries =
            if (layout != null && highlightsPresentation != null && userHighlights.isNotEmpty()) {
              buildUserHighlightGeometries(layoutResult = layout, spans = userHighlights)
            } else {
              emptyList()
            }
          val speechSegments =
            if (layout != null && highlightRange != null && highlightColor.isSpecified) {
              buildSpeechHighlightSegments(layoutResult = layout, range = highlightRange)
            } else {
              emptyList()
            }
          val findGeometries =
            if (layout != null && findPresentation != null && findMatches.isNotEmpty()) {
              buildFindHighlightGeometries(layoutResult = layout, matches = findMatches)
            } else {
              emptyList()
            }
          onDrawBehind {
            if (highlightsPresentation != null && userGeometries.isNotEmpty()) {
              drawCachedUserHighlights(
                geometries = userGeometries,
                isDarkTheme = highlightsPresentation.isDarkTheme,
              )
            }
            if (speechSegments.isNotEmpty() && highlightColor.isSpecified) {
              drawSmoothHighlightSegments(segments = speechSegments, color = highlightColor)
            }
            if (findPresentation != null && findGeometries.isNotEmpty()) {
              drawCachedFindHighlights(
                geometries = findGeometries,
                activeMatchIndex = findPresentation.activeMatchIndex,
                passiveColor = findPresentation.passiveHighlightColor,
                activeColor = findPresentation.activeHighlightColor,
              )
            }
          }
        }
        .pointerInput(text, userHighlights, highlightsPresentation) {
          val presentation = highlightsPresentation ?: return@pointerInput
          if (userHighlights.isEmpty()) return@pointerInput
          detectTapGestures { tapOffset ->
            if (presentation.hasActiveSelection()) return@detectTapGestures
            val layout = textLayoutResult ?: return@detectTapGestures
            if (text.isEmpty()) return@detectTapGestures
            val charOffset = layout.getOffsetForPosition(tapOffset)
            if (text.getLinkAnnotations(charOffset, charOffset).isNotEmpty()) {
              return@detectTapGestures
            }
            val hitSpan =
              userHighlights.firstOrNull { charOffset in it.range } ?: return@detectTapGestures
            val coords = layoutCoords?.takeIf { it.isAttached } ?: return@detectTapGestures
            val safeStart = hitSpan.range.first.coerceIn(0, text.length - 1)
            val safeEnd = hitSpan.range.last.coerceIn(safeStart, text.length - 1)
            val startBox = layout.getBoundingBox(safeStart)
            val endBox = layout.getBoundingBox(safeEnd)
            val originInRoot = coords.localToRoot(Offset.Zero)
            val rect =
              Rect(
                left = originInRoot.x + minOf(startBox.left, endBox.left),
                top = originInRoot.y + minOf(startBox.top, endBox.top),
                right = originInRoot.x + maxOf(startBox.right, endBox.right),
                bottom = originInRoot.y + maxOf(startBox.bottom, endBox.bottom),
              )
            presentation.onHighlightClick(hitSpan.highlightId, rect)
          }
        }
        .then(modifier)
        .then(selectionTracker.modifier)
        .onGloballyPositioned { coords ->
          layoutCoords = coords
          if (coords.isAttached) {
            val rootY = coords.localToRoot(Offset.Zero).y
            if (speechSegmentIndex != null) {
              textRootTopPx = rootY
            }
            if (activeFindMatchIndex != null) {
              findRootTopPx = rootY
            }
            if (activeJumpHighlightId != null) {
              jumpRootTopPx = rootY
            }
          }
        },
    style = style,
    inlineContent = inlineContent,
    onTextLayout = { result ->
      textLayoutResult = result
      if (text.isNotEmpty()) {
        val lastIdx = text.length - 1
        if (highlightRange != null && !highlightRange.isEmpty()) {
          val startOffset = highlightRange.first.coerceIn(0, lastIdx)
          val endOffset = highlightRange.last.coerceIn(startOffset, lastIdx)
          val startLine = result.getLineForOffset(startOffset)
          val endLine = result.getLineForOffset(endOffset)
          lineTopPx = result.getLineTop(startLine)
          lineBottomPx = result.getLineBottom(endLine)
        }
        if (activeFindMatch != null && !activeFindMatch.range.isEmpty()) {
          val startOffset = activeFindMatch.range.first.coerceIn(0, lastIdx)
          val endOffset = activeFindMatch.range.last.coerceIn(startOffset, lastIdx)
          val startLine = result.getLineForOffset(startOffset)
          val endLine = result.getLineForOffset(endOffset)
          findLineTopPx = result.getLineTop(startLine)
          findLineBottomPx = result.getLineBottom(endLine)
        }
        if (activeJumpSpan != null && !activeJumpSpan.range.isEmpty()) {
          val startOffset = activeJumpSpan.range.first.coerceIn(0, lastIdx)
          val endOffset = activeJumpSpan.range.last.coerceIn(startOffset, lastIdx)
          val startLine = result.getLineForOffset(startOffset)
          val endLine = result.getLineForOffset(endOffset)
          jumpLineTopPx = result.getLineTop(startLine)
          jumpLineBottomPx = result.getLineBottom(endLine)
        }
      }
      selectionTracker.onTextLayout?.invoke(result)
    },
    color = colorProducer,
  )
}

private fun clipUserHighlightsToSlice(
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

private fun clipRangeToSlice(range: IntRange?, sliceStart: Int, sliceEndExclusive: Int): IntRange? {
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

@Composable
internal fun SafeMarkdownHighlightedCodeFence(
  content: String,
  node: ASTNode,
  isDarkTheme: Boolean,
  showHeader: Boolean = true,
  style: TextStyle = LocalMarkdownTypography.current.code,
) {
  val leafKey = remember(node) { node.markdownNodeKey() }
  MarkdownCodeFence(content, node, style) { code, language, codeStyle ->
    val video = remember(language, code) { parseMarkdownVideo(language, code) }
    if (video != null) {
      val onVideoClick = LocalOnVideoClick.current
      ReaderMarkdownVideoCard(video = video, onVideoClick = onVideoClick)
    } else {
      SafeMarkdownHighlightedCode(
        code = code,
        language = language,
        leafKey = leafKey,
        style = codeStyle,
        isDarkTheme = isDarkTheme,
        showHeader = showHeader,
      )
    }
  }
}

@Composable
internal fun SafeMarkdownHighlightedCodeBlock(
  content: String,
  node: ASTNode,
  isDarkTheme: Boolean,
  showHeader: Boolean = true,
  style: TextStyle = LocalMarkdownTypography.current.code,
) {
  val leafKey = remember(node) { node.markdownNodeKey() }
  MarkdownCodeBlock(content, node, style) { code, language, codeStyle ->
    SafeMarkdownHighlightedCode(
      code = code,
      language = language,
      leafKey = leafKey,
      style = codeStyle,
      isDarkTheme = isDarkTheme,
      showHeader = showHeader,
    )
  }
}

@Composable
private fun SafeMarkdownHighlightedCode(
  code: String,
  language: String?,
  leafKey: String,
  style: TextStyle,
  isDarkTheme: Boolean,
  showHeader: Boolean,
) {
  val backgroundCodeColor = LocalMarkdownColors.current.codeBackground
  val codeBackgroundCornerSize = LocalMarkdownDimens.current.codeBackgroundCornerSize
  val codeBlockPadding = LocalMarkdownPadding.current.codeBlock
  val textColorProducer = LocalMarkdownTextColorProducer.current
  val fallbackColor = LocalMarkdownColors.current.text
  val findPresentation = LocalReaderFindPresentation.current
  val leafFindMatches = findPresentation?.matchesForLeaf(leafKey).orEmpty()
  val highlightsPresentation = LocalReaderHighlightsPresentation.current
  val leafUserHighlights = highlightsPresentation?.spansForLeaf(leafKey).orEmpty()
  val colorProducer =
    remember(style, textColorProducer, fallbackColor) {
      ColorProducer {
        when {
          style.color.isSpecified -> style.color
          textColorProducer != null -> textColorProducer()
          else -> fallbackColor
        }
      }
    }

  val cacheKey =
    remember(code, language, isDarkTheme) {
      HighlightedCodeCacheKey(code = code, language = language, isDarkTheme = isDarkTheme)
    }
  val cachedHighlights = remember(cacheKey) { HighlightedCodeCache[cacheKey] }
  val codeHighlights: AnnotatedString =
    if (cachedHighlights != null) {
      cachedHighlights
    } else {
      val produced by
        produceState(initialValue = AnnotatedString(text = code), key1 = cacheKey) {
          val highlighted =
            withContext(Dispatchers.Default) {
              buildHighlightedAnnotatedString(
                code = code,
                language = language,
                isDarkTheme = isDarkTheme,
              )
            }
          HighlightedCodeCache.put(cacheKey, highlighted)
          value = highlighted
        }
      produced
    }

  val chunkRanges = remember(codeHighlights.text) { chunkCodeRanges(codeHighlights.text) }
  val codeChunks =
    remember(codeHighlights, chunkRanges) {
      if (
        chunkRanges.size == 1 &&
          chunkRanges[0].first == 0 &&
          chunkRanges[0].last == codeHighlights.length - 1
      ) {
        listOf(codeHighlights)
      } else {
        chunkRanges.map { range -> codeHighlights.subSequence(range.first, range.last + 1) }
      }
    }
  val codeShape =
    remember(codeBackgroundCornerSize) { SmoothRoundedCornerShape(codeBackgroundCornerSize) }
  val scrollState = rememberScrollState()
  val density = LocalDensity.current
  val layoutDirection = LocalLayoutDirection.current
  val startPaddingPx =
    with(density) { codeBlockPadding.calculateLeftPadding(layoutDirection).toPx() }
  var horizontalViewportWidthPx by remember { mutableIntStateOf(0) }

  MarkdownCodeBackground(
    color = backgroundCodeColor,
    shape = codeShape,
    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    showHeader = showHeader,
    language = language,
    code = code,
  ) {
    val scrollbarHoverState = rememberScrollbarHoverState()
    Column(
      modifier =
        Modifier.fillMaxWidth().trackScrollbarHover(scrollbarHoverState).onSizeChanged {
          horizontalViewportWidthPx = it.width
        }
    ) {
      if (codeChunks.size == 1) {
        val chunkRange = chunkRanges.firstOrNull()
        val chunkMatches =
          if (chunkRange != null && leafFindMatches.isNotEmpty()) {
            clipFindMatchesToSlice(leafFindMatches, chunkRange.first, chunkRange.last + 1)
          } else {
            emptyList()
          }
        val chunkUserHighlights =
          if (chunkRange != null && leafUserHighlights.isNotEmpty()) {
            clipUserHighlightsToSlice(leafUserHighlights, chunkRange.first, chunkRange.last + 1)
          } else {
            emptyList()
          }
        CodeChunkText(
          chunk = codeChunks[0],
          style = style,
          colorProducer = colorProducer,
          findMatches = chunkMatches,
          findPresentation = findPresentation,
          userHighlights = chunkUserHighlights,
          highlightsPresentation = highlightsPresentation,
          horizontalScrollState = scrollState,
          contentStartPaddingPx = startPaddingPx,
          horizontalViewportWidthPx = horizontalViewportWidthPx,
          modifier = Modifier.fillMaxWidth().horizontalScroll(scrollState).padding(codeBlockPadding),
        )
      } else {
        Column(
          modifier = Modifier.fillMaxWidth().horizontalScroll(scrollState).padding(codeBlockPadding)
        ) {
          codeChunks.forEachIndexed { idx, chunk ->
            val chunkRange = chunkRanges[idx]
            val chunkMatches =
              if (leafFindMatches.isNotEmpty()) {
                clipFindMatchesToSlice(leafFindMatches, chunkRange.first, chunkRange.last + 1)
              } else {
                emptyList()
              }
            val chunkUserHighlights =
              if (leafUserHighlights.isNotEmpty()) {
                clipUserHighlightsToSlice(
                  spans = leafUserHighlights,
                  sliceStart = chunkRange.first,
                  sliceEndExclusive = chunkRange.last + 1,
                  preserveInternalEdges = true,
                )
              } else {
                emptyList()
              }
            CodeChunkText(
              chunk = chunk,
              style = style,
              colorProducer = colorProducer,
              findMatches = chunkMatches,
              findPresentation = findPresentation,
              userHighlights = chunkUserHighlights,
              highlightsPresentation = highlightsPresentation,
              horizontalScrollState = scrollState,
              contentStartPaddingPx = startPaddingPx,
              horizontalViewportWidthPx = horizontalViewportWidthPx,
            )
          }
        }
      }

      HorizontalScrollbar(
        scrollState = scrollState,
        hoverState = scrollbarHoverState,
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
      )
    }
  }
}

@Composable
private fun CodeChunkText(
  chunk: AnnotatedString,
  style: TextStyle,
  colorProducer: ColorProducer,
  findMatches: List<ReaderFindLeafMatch>,
  findPresentation: ReaderFindPresentation?,
  userHighlights: List<ReaderLeafHighlightSpan> = emptyList(),
  highlightsPresentation: ReaderHighlightsPresentation? = null,
  horizontalScrollState: ScrollState,
  contentStartPaddingPx: Float,
  horizontalViewportWidthPx: Int,
  modifier: Modifier = Modifier,
) {
  val hasFind = findPresentation != null && findMatches.isNotEmpty()
  val hasUser = highlightsPresentation != null && userHighlights.isNotEmpty()
  if (!hasFind && !hasUser) {
    val selectionTracker = rememberSelectionBoundsTracker(chunk.text)
    BasicText(
      text = chunk,
      style = style,
      color = colorProducer,
      onTextLayout = selectionTracker.onTextLayout,
      modifier = modifier.then(selectionTracker.modifier),
    )
    return
  }

  val activeMatch =
    if (findPresentation != null) {
      findMatches.firstOrNull { it.matchIndex == findPresentation.activeMatchIndex }
    } else {
      null
    }
  val activeMatchIndex = activeMatch?.matchIndex
  val activeJumpSpan =
    if (highlightsPresentation?.activeJumpHighlightId != null) {
      userHighlights.firstOrNull {
        it.highlightId == highlightsPresentation.activeJumpHighlightId && it.isFirstLeaf
      }
    } else {
      null
    }
  val activeJumpHighlightId = activeJumpSpan?.highlightId
  var textLayoutResult by remember(chunk) { mutableStateOf<TextLayoutResult?>(null) }
  var layoutCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
  var rootTopPx by
    remember(activeMatchIndex, activeJumpHighlightId) { mutableStateOf<Float?>(null) }
  var lineTopPx by remember(activeMatchIndex, activeMatch?.range) { mutableStateOf<Float?>(null) }
  var lineBottomPx by
    remember(activeMatchIndex, activeMatch?.range) { mutableStateOf<Float?>(null) }
  var leftPx by remember(activeMatchIndex, activeMatch?.range) { mutableStateOf(0f) }
  var rightPx by remember(activeMatchIndex, activeMatch?.range) { mutableStateOf(0f) }
  var jumpLineTopPx by
    remember(activeJumpHighlightId, activeJumpSpan?.range) { mutableStateOf<Float?>(null) }
  var jumpLineBottomPx by
    remember(activeJumpHighlightId, activeJumpSpan?.range) { mutableStateOf<Float?>(null) }

  LaunchedEffect(
    activeMatchIndex,
    findPresentation?.onActiveMatchBoundsMeasured,
    rootTopPx,
    lineTopPx,
    lineBottomPx,
    leftPx,
    rightPx,
    horizontalViewportWidthPx,
  ) {
    val matchIdx = activeMatchIndex ?: return@LaunchedEffect
    val rTop = rootTopPx ?: return@LaunchedEffect
    val top = lineTopPx ?: return@LaunchedEffect
    val bottom = lineBottomPx ?: return@LaunchedEffect
    findPresentation
      ?.onActiveMatchBoundsMeasured
      ?.invoke(
        ActiveFindMatchBounds(
          matchIndex = matchIdx,
          topInRootPx = rTop + top,
          bottomInRootPx = rTop + bottom,
          horizontalScrollState = horizontalScrollState,
          leftInScrollContentPx = contentStartPaddingPx + leftPx,
          rightInScrollContentPx = contentStartPaddingPx + rightPx,
          horizontalViewportWidthPx = horizontalViewportWidthPx,
        )
      )
  }

  LaunchedEffect(
    activeJumpHighlightId,
    highlightsPresentation?.onJumpHighlightBoundsMeasured,
    rootTopPx,
    jumpLineTopPx,
    jumpLineBottomPx,
  ) {
    val jumpId = activeJumpHighlightId ?: return@LaunchedEffect
    val rTop = rootTopPx ?: return@LaunchedEffect
    val top = jumpLineTopPx ?: return@LaunchedEffect
    val bottom = jumpLineBottomPx ?: return@LaunchedEffect
    highlightsPresentation?.onJumpHighlightBoundsMeasured?.invoke(jumpId, rTop + top, rTop + bottom)
  }

  val selectionTracker = rememberSelectionBoundsTracker(chunk.text)
  BasicText(
    text = chunk,
    style = style,
    color = colorProducer,
    onTextLayout = { result ->
      textLayoutResult = result
      selectionTracker.onTextLayout?.invoke(result)
      if (chunk.isNotEmpty()) {
        val lastIdx = chunk.length - 1
        if (activeMatch != null && !activeMatch.range.isEmpty()) {
          val startOffset = activeMatch.range.first.coerceIn(0, lastIdx)
          val endOffset = activeMatch.range.last.coerceIn(startOffset, lastIdx)
          lineTopPx = result.getLineTop(result.getLineForOffset(startOffset))
          lineBottomPx = result.getLineBottom(result.getLineForOffset(endOffset))
          result.findHorizontalRangeBounds(activeMatch.range)?.let { (left, right) ->
            leftPx = left
            rightPx = right
          }
        }
        if (activeJumpSpan != null && !activeJumpSpan.range.isEmpty()) {
          val startOffset = activeJumpSpan.range.first.coerceIn(0, lastIdx)
          val endOffset = activeJumpSpan.range.last.coerceIn(startOffset, lastIdx)
          jumpLineTopPx = result.getLineTop(result.getLineForOffset(startOffset))
          jumpLineBottomPx = result.getLineBottom(result.getLineForOffset(endOffset))
        }
      }
    },
    modifier =
      modifier
        .drawWithCache {
          val layout = textLayoutResult
          val userGeometries =
            if (layout != null && highlightsPresentation != null && userHighlights.isNotEmpty()) {
              buildUserHighlightGeometries(layoutResult = layout, spans = userHighlights)
            } else {
              emptyList()
            }
          val findGeometries =
            if (layout != null && findPresentation != null && findMatches.isNotEmpty()) {
              buildFindHighlightGeometries(layoutResult = layout, matches = findMatches)
            } else {
              emptyList()
            }
          onDrawBehind {
            if (highlightsPresentation != null && userGeometries.isNotEmpty()) {
              drawCachedUserHighlights(
                geometries = userGeometries,
                isDarkTheme = highlightsPresentation.isDarkTheme,
              )
            }
            if (findPresentation != null && findGeometries.isNotEmpty()) {
              drawCachedFindHighlights(
                geometries = findGeometries,
                activeMatchIndex = findPresentation.activeMatchIndex,
                passiveColor = findPresentation.passiveHighlightColor,
                activeColor = findPresentation.activeHighlightColor,
              )
            }
          }
        }
        .pointerInput(chunk, userHighlights, highlightsPresentation) {
          val presentation = highlightsPresentation ?: return@pointerInput
          if (userHighlights.isEmpty()) return@pointerInput
          detectTapGestures { tapOffset ->
            if (presentation.hasActiveSelection()) return@detectTapGestures
            val layout = textLayoutResult ?: return@detectTapGestures
            if (chunk.isEmpty()) return@detectTapGestures
            val charOffset = layout.getOffsetForPosition(tapOffset)
            val hitSpan =
              userHighlights.firstOrNull { charOffset in it.range } ?: return@detectTapGestures
            val coords = layoutCoords?.takeIf { it.isAttached } ?: return@detectTapGestures
            val safeStart = hitSpan.range.first.coerceIn(0, chunk.length - 1)
            val safeEnd = hitSpan.range.last.coerceIn(safeStart, chunk.length - 1)
            val startBox = layout.getBoundingBox(safeStart)
            val endBox = layout.getBoundingBox(safeEnd)
            val originInRoot = coords.localToRoot(Offset.Zero)
            presentation.onHighlightClick(
              hitSpan.highlightId,
              Rect(
                left = originInRoot.x + minOf(startBox.left, endBox.left),
                top = originInRoot.y + minOf(startBox.top, endBox.top),
                right = originInRoot.x + maxOf(startBox.right, endBox.right),
                bottom = originInRoot.y + maxOf(startBox.bottom, endBox.bottom),
              ),
            )
          }
        }
        .then(selectionTracker.modifier)
        .onGloballyPositioned { coords ->
          layoutCoords = coords
          if ((activeMatchIndex != null || activeJumpHighlightId != null) && coords.isAttached) {
            rootTopPx = coords.localToRoot(Offset.Zero).y
          }
        },
  )
}

internal fun chunkCodeAnnotatedString(
  annotated: AnnotatedString,
  maxLinesPerChunk: Int = MAX_CODE_CHUNK_LINES,
  maxCharsPerChunk: Int = MAX_CODE_CHUNK_CHARS,
  maxLineLength: Int = MAX_CODE_LINE_LENGTH,
): List<AnnotatedString> {
  if (annotated.isEmpty()) return listOf(annotated)
  val ranges = chunkCodeRanges(annotated.text, maxLinesPerChunk, maxCharsPerChunk, maxLineLength)
  if (ranges.size == 1 && ranges[0].first == 0 && ranges[0].last == annotated.length - 1) {
    return listOf(annotated)
  }
  return ranges.map { range -> annotated.subSequence(range.first, range.last + 1) }
}

private fun chunkCodeRanges(
  text: String,
  maxLinesPerChunk: Int = MAX_CODE_CHUNK_LINES,
  maxCharsPerChunk: Int = MAX_CODE_CHUNK_CHARS,
  maxLineLength: Int = MAX_CODE_LINE_LENGTH,
): List<IntRange> {
  if (text.isEmpty()) return emptyList()

  val ranges = mutableListOf<IntRange>()
  var lineStart = 0
  var chunkStart = 0
  var chunkLineCount = 0

  while (lineStart < text.length) {
    val nextNewline = text.indexOf('\n', startIndex = lineStart)
    val lineEnd = if (nextNewline == -1) text.length else nextNewline
    val lineLength = lineEnd - lineStart

    if (
      chunkLineCount > 0 &&
        (chunkLineCount >= maxLinesPerChunk || lineEnd - chunkStart > maxCharsPerChunk)
    ) {
      ranges += chunkStart..(lineStart - 2)
      chunkStart = lineStart
      chunkLineCount = 0
    }

    if (lineLength > maxLineLength) {
      if (chunkLineCount > 0) {
        ranges += chunkStart..(lineStart - 2)
        chunkLineCount = 0
      }

      var sliceStart = lineStart
      while (sliceStart < lineEnd) {
        var sliceEnd = minOf(sliceStart + maxLineLength, lineEnd)
        if (sliceEnd < lineEnd && text[sliceEnd - 1].isHighSurrogate()) {
          sliceEnd--
        }
        if (sliceEnd <= sliceStart) {
          sliceEnd = minOf(sliceStart + 1, lineEnd)
        }
        ranges += sliceStart..(sliceEnd - 1)
        sliceStart = sliceEnd
      }

      chunkStart = if (nextNewline == -1) text.length else nextNewline + 1
    } else {
      chunkLineCount++
    }

    lineStart = if (nextNewline == -1) text.length else nextNewline + 1
  }

  if (chunkLineCount > 0) {
    if (ranges.isEmpty() && chunkStart == 0) {
      return listOf(0..(text.length - 1))
    }
    ranges += chunkStart..(text.length - 1)
  }

  return ranges.ifEmpty { listOf(0..(text.length - 1)) }
}

internal fun chunkMarkdownAnnotatedString(
  annotated: AnnotatedString,
  maxCharsPerChunk: Int = MAX_TEXT_SEGMENT_LENGTH,
): List<AnnotatedString> {
  if (annotated.length <= maxCharsPerChunk) return listOf(annotated)
  return chunkMarkdownRanges(annotated, maxCharsPerChunk).map { range ->
    annotated.subSequence(range.first, range.last + 1)
  }
}

private fun chunkMarkdownRanges(
  annotated: AnnotatedString,
  maxCharsPerChunk: Int = MAX_TEXT_SEGMENT_LENGTH,
): List<IntRange> {
  if (annotated.isEmpty()) return emptyList()
  if (annotated.length <= maxCharsPerChunk) return listOf(0..(annotated.length - 1))

  val text = annotated.text
  val linkRanges = annotated.getLinkAnnotations(0, annotated.length)
  val ranges = mutableListOf<IntRange>()
  var start = 0

  while (start < text.length) {
    if (text.length - start <= maxCharsPerChunk) {
      ranges += start..(text.length - 1)
      break
    }

    val minSplit = start + maxCharsPerChunk / 2
    val maxSplit = start + maxCharsPerChunk
    var split = -1

    for (idx in maxSplit - 1 downTo minSplit) {
      if (text[idx] == '\n') {
        split = idx
        break
      }
    }

    if (split == -1) {
      for (idx in maxSplit - 1 downTo minSplit) {
        val ch = text[idx]
        if (ch.isWhitespace() && idx > start) {
          val prev = text[idx - 1]
          if (prev == '.' || prev == '!' || prev == '?') {
            split = idx
            break
          }
        }
      }
    }

    if (split == -1) {
      for (idx in maxSplit - 1 downTo minSplit) {
        if (text[idx].isWhitespace()) {
          split = idx
          break
        }
      }
    }

    if (split == -1) {
      split = maxSplit
      if (split > start && text[split - 1].isHighSurrogate()) {
        split--
      }
    }

    val crossingLink = linkRanges.firstOrNull { it.start < split && split < it.end }
    if (crossingLink != null) {
      split = if (crossingLink.start > start) crossingLink.start else crossingLink.end
    }

    if (split <= start) {
      split = minOf(start + maxCharsPerChunk, text.length)
      if (split - 1 > start && text[split - 1].isHighSurrogate()) {
        split--
      }
    }

    val isSeparatorWhitespace =
      split < text.length &&
        text[split].isWhitespace() &&
        linkRanges.none { it.start <= split && split < it.end }

    if (split > start) {
      ranges += start..(split - 1)
    }

    start = if (isSeparatorWhitespace) split + 1 else split
  }

  return ranges.ifEmpty { listOf(0..(annotated.length - 1)) }
}

private fun buildHighlightedAnnotatedString(
  code: String,
  language: String?,
  isDarkTheme: Boolean,
): AnnotatedString {
  val syntaxTheme = if (isDarkTheme) AtomDarkSyntaxTheme else AtomLightSyntaxTheme
  val syntaxLanguage = language?.let { SyntaxLanguage.getByName(it) }
  val builder = Highlights.Builder().theme(syntaxTheme).code(code)
  if (syntaxLanguage != null) {
    builder.language(syntaxLanguage)
  }
  val codeHighlights = builder.build().getHighlights()
  return buildAnnotatedString {
    append(code)
    codeHighlights.forEach {
      val spanStyle =
        when (it) {
          is ColorHighlight -> SpanStyle(color = Color(it.rgb).copy(alpha = 1f))
          is BoldHighlight -> SpanStyle(fontWeight = FontWeight.Bold)
        }
      addStyle(style = spanStyle, start = it.location.start, end = it.location.end)
    }
  }
}

@Composable
fun SafeMarkdownParagraph(
  content: String,
  node: ASTNode,
  modifier: Modifier = Modifier,
  style: TextStyle = LocalMarkdownTypography.current.paragraph,
  annotatorSettings: AnnotatorSettings =
    LocalMarkdownAnnotatorSettings.current ?: rememberAnnotatorSettings(),
) {
  val styledText =
    remember(content, node, style, annotatorSettings) {
      buildAnnotatedString {
        pushStyle(style.toSpanStyle())
        buildMarkdownAnnotatedString(
          content = content,
          node = node,
          annotatorSettings = annotatorSettings,
        )
        pop()
      }
    }

  SafeMarkdownText(
    content = styledText,
    node = node,
    modifier = modifier,
    style = style,
    sourceContent = content,
  )
}

@Composable
fun SafeMarkdownHeader(
  content: String,
  node: ASTNode,
  style: TextStyle,
  contentChildType: IElementType = MarkdownTokenTypes.ATX_CONTENT,
) =
  SafeMarkdownText(
    modifier = Modifier.semantics { heading() },
    content = content,
    node = node,
    style = style,
    contentChildType = contentChildType,
  )

@Composable
fun SafeMarkdownCheckBox(
  content: String,
  node: ASTNode,
  style: TextStyle,
  checkedIndicator: @Composable (Boolean, Modifier) -> Unit = { checked, modifier ->
    SafeMarkdownText(
      content = "[${if (checked) "x" else " "}] ",
      node = node,
      modifier = modifier,
      style = style.copy(fontFamily = FontFamily.Monospace),
    )
  },
) {
  val checked = remember(node, content) { node.getTextInNode(content).contains("[x]") }
  Row { checkedIndicator(checked, Modifier.padding(end = 4.dp)) }
}

fun ASTNode.safeUnescapedTextInNode(content: String): String {
  return getUnescapedTextInNode(content)
}

private fun MutableState<Size>.updateFromParent(coordinates: LayoutCoordinates) {
  if (!coordinates.isAttached) return
  coordinates.parentLayoutCoordinates?.also { parentCoordinates ->
    if (parentCoordinates.isAttached) {
      val nextSize = parentCoordinates.size.toSize()
      if (value != nextSize) {
        value = nextSize
      }
    }
  }
}

internal fun collectImageNodes(root: ASTNode): List<ASTNode> {
  val list = mutableListOf<ASTNode>()

  fun visit(node: ASTNode) {
    if (node.type == MarkdownElementTypes.IMAGE) list += node
    node.children.forEach { visit(it) }
  }

  visit(root)
  return list
}

internal data class BlockImageRange(
  val url: String,
  val start: Int,
  val end: Int,
  val imageNode: ASTNode?,
)

@Composable
private fun BlockFallbackImage(url: String) {
  LocalImageTransformer.current.transform(url)?.let { imageData ->
    Image(
      painter = imageData.painter,
      contentDescription = imageData.contentDescription,
      modifier = imageData.modifier,
      alignment = imageData.alignment,
      contentScale = imageData.contentScale,
      alpha = imageData.alpha,
      colorFilter = imageData.colorFilter,
    )
  }
}

internal fun buildImageInlineContent(
  content: AnnotatedString,
  node: ASTNode,
  transformer: ImageTransformer,
  density: Density,
  containerSize: Size,
  inlineImageWidth: ImageWidth,
  imageSizeByLink: Map<String, Size>,
  defaultImageSize: Size = Size.Unspecified,
  lineHeightPx: Float = 0f,
  inlineImageAsBlock: Boolean = true,
  imageNodes: List<ASTNode> = emptyList(),
  onBlockImage: ((BlockImageRange) -> Unit)? = null,
  imageSizeChanged: ((link: String, Size) -> Unit)? = null,
): Map<String, InlineTextContent> {
  val annotations =
    content
      .getStringAnnotations(0, content.length)
      .filter { it.item.startsWith("${MARKDOWN_TAG_IMAGE_URL}_") }
      .sortedBy { it.start }

  fun shouldPromote(url: String): Boolean {
    val imageSize = imageSizeByLink[url] ?: defaultImageSize
    return inlineImageAsBlock &&
      lineHeightPx > 0f &&
      !imageSize.isUnspecified &&
      imageSize.height > lineHeightPx * MarkdownAnnotatorConfig.BLOCK_FALLBACK_LINE_MULTIPLIER
  }

  annotations.forEachIndexed { index, annotation ->
    val url = annotation.item.removePrefix("${MARKDOWN_TAG_IMAGE_URL}_")
    if (shouldPromote(url)) {
      onBlockImage?.invoke(
        BlockImageRange(
          url = url,
          start = annotation.start,
          end = annotation.end,
          imageNode = imageNodes.getOrNull(index),
        )
      )
    }
  }

  return annotations
    .groupBy { it.item }
    .mapNotNull { (tag, _) ->
      val url = tag.removePrefix("${MARKDOWN_TAG_IMAGE_URL}_")
      if (shouldPromote(url)) return@mapNotNull null

      val imageSize = imageSizeByLink[url] ?: defaultImageSize
      val config =
        transformer.placeholderConfig(
          url,
          density,
          containerSize,
          inlineImageWidth,
          imageSize,
          imageSizeChanged,
        )

      tag to
        InlineTextContent(
          Placeholder(
            width = with(density) { config.size.width.dp.toSp() },
            height = with(density) { config.size.height.dp.toSp() },
            placeholderVerticalAlign = config.verticalAlign,
          )
        ) { link ->
          MarkdownInlineImageWithSize(
            link = link,
            transformer = transformer,
            onSizeDetected = { detectedSize -> imageSizeChanged?.invoke(url, detectedSize) },
          )
        }
    }
    .toMap()
}

@Composable
private fun MarkdownInlineImageWithSize(
  link: String,
  transformer: ImageTransformer,
  onSizeDetected: (Size) -> Unit,
) {
  val imageData = transformer.transform(link) ?: return
  val intrinsicSize = transformer.intrinsicSize(imageData.painter)
  if (intrinsicSize != Size.Unspecified) {
    SideEffect(intrinsicSize) { onSizeDetected(intrinsicSize) }
  }

  Image(
    painter = imageData.painter,
    contentDescription = imageData.contentDescription,
    modifier = Modifier.fillMaxSize().then(imageData.modifier),
    alignment = imageData.alignment,
    contentScale = imageData.contentScale,
    alpha = imageData.alpha,
    colorFilter = imageData.colorFilter,
  )
}

private fun Density.toPxOrZero(unit: TextUnit, relativeToPx: Float = 0f): Float =
  when (unit.type) {
    TextUnitType.Sp -> unit.toPx()
    TextUnitType.Em -> unit.value * relativeToPx
    else -> 0f
  }
