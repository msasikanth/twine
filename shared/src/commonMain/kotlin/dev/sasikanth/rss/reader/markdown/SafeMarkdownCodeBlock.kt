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

import androidx.collection.LruCache
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import com.mikepenz.markdown.compose.LocalMarkdownColors
import com.mikepenz.markdown.compose.LocalMarkdownDimens
import com.mikepenz.markdown.compose.LocalMarkdownPadding
import com.mikepenz.markdown.compose.LocalMarkdownTypography
import com.mikepenz.markdown.compose.elements.MarkdownCodeBackground
import com.mikepenz.markdown.compose.elements.MarkdownCodeBlock
import com.mikepenz.markdown.compose.elements.MarkdownCodeFence
import dev.sasikanth.rss.reader.components.HorizontalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.reader.find.ReaderFindLeafMatch
import dev.sasikanth.rss.reader.reader.highlights.ReaderLeafHighlightSpan
import dev.sasikanth.rss.reader.reader.page.ui.markdownNodeKey
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.snipme.highlights.Highlights
import dev.snipme.highlights.model.BoldHighlight
import dev.snipme.highlights.model.ColorHighlight
import dev.snipme.highlights.model.SyntaxLanguage
import dev.snipme.highlights.model.SyntaxThemes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.intellij.markdown.ast.ASTNode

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
  horizontalScrollState: ScrollState,
  contentStartPaddingPx: Float,
  horizontalViewportWidthPx: Int,
  modifier: Modifier = Modifier,
  userHighlights: List<ReaderLeafHighlightSpan> = emptyList(),
  highlightsPresentation: ReaderHighlightsPresentation? = null,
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
  var leftPx by remember(activeMatchIndex, activeMatch?.range) { mutableFloatStateOf(0f) }
  var rightPx by remember(activeMatchIndex, activeMatch?.range) { mutableFloatStateOf(0f) }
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

internal const val MAX_CODE_CHUNK_LINES = 25
internal const val MAX_CODE_CHUNK_CHARS = 1_500
internal const val MAX_CODE_LINE_LENGTH = 500

private data class HighlightedCodeCacheKey(
  val code: String,
  val language: String?,
  val isDarkTheme: Boolean,
)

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

private val HighlightedCodeCache = LruCache<HighlightedCodeCacheKey, AnnotatedString>(maxSize = 32)
private val AtomLightSyntaxTheme = SyntaxThemes.atom(darkMode = false)
private val AtomDarkSyntaxTheme = SyntaxThemes.atom(darkMode = true)
