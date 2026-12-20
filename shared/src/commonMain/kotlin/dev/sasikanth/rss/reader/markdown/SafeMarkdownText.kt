/*
 * Copyright 2025 Twine Contributors
 *
 * This file is based on multiplatform-markdown-renderer's MarkdownText implementation.
 * The local copy guards LayoutCoordinates access during lazy/pager deactivation on iOS.
 */

package dev.sasikanth.rss.reader.markdown

import androidx.collection.LruCache
import androidx.compose.foundation.Image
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
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.tts.SpeechTextHighlightMatcher
import dev.sasikanth.rss.reader.ui.LocalImageSharedElementScopeKey
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.snipme.highlights.Highlights
import dev.snipme.highlights.model.BoldHighlight
import dev.snipme.highlights.model.ColorHighlight
import dev.snipme.highlights.model.SyntaxLanguage
import dev.snipme.highlights.model.SyntaxThemes
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.findChildOfType
import org.intellij.markdown.ast.getTextInNode
import org.intellij.markdown.flavours.gfm.GFMTokenTypes

@Immutable
internal data class SpeechSegmentClockAnchor(
  val isPlaying: Boolean,
  val buffering: Boolean,
  val segmentPositionMs: Long,
  val segmentDurationMs: Long,
  val speechStartMs: Long,
  val speechEndMs: Long,
)

@Immutable
internal data class ActiveSpeechHighlight(
  val segmentIndex: Int,
  val leafStartOffset: Int,
  val leafEndOffset: Int,
  val leafSegments: List<String>,
  val activeSegmentIndexInLeaf: Int,
  val sentenceHighlightColor: Color,
  val wordHighlightColor: Color,
  val playbackStateFlow: StateFlow<PlaybackState>?,
  val isCurrentPage: Boolean,
  val onHighlightBoundsMeasured:
    (segmentIndex: Int, topInRootPx: Float, bottomInRootPx: Float) -> Unit,
)

internal val LocalMarkdownAnnotatorSettings = compositionLocalOf<AnnotatorSettings?> { null }
internal val LocalMarkdownTextColorProducer = compositionLocalOf<ColorProducer?> { null }
internal val LocalActiveSpeechHighlight = compositionLocalOf<ActiveSpeechHighlight?> { null }

private const val WORD_CLOCK_TICK_MS = 50L
private const val WORD_CLOCK_MAX_EXTRAPOLATION_MS = 450L
private val SpeechSentenceHorizontalPad = 3.dp
private val SpeechWordHorizontalPad = 2.5.dp
private val SpeechHighlightVerticalInset = 1.dp
private val SpeechHighlightCornerRadius = 6.dp

@Composable
internal fun rememberActiveSpeechWordRangeState(
  renderedText: String,
  sentenceRange: IntRange?,
  segmentIndex: Int?,
  playbackStateFlow: StateFlow<PlaybackState>?,
  isCurrentPage: Boolean,
): State<IntRange?> {
  val activeWordRangeState =
    remember(renderedText, sentenceRange, segmentIndex) { mutableStateOf<IntRange?>(null) }

  if (sentenceRange == null || segmentIndex == null || playbackStateFlow == null) {
    return activeWordRangeState
  }

  val wordTimings =
    remember(renderedText, sentenceRange) {
      SpeechTextHighlightMatcher.buildWordTimings(renderedText, sentenceRange)
    }
  if (wordTimings.isEmpty()) return activeWordRangeState

  val initialAnchor =
    remember(playbackStateFlow, segmentIndex) {
      playbackStateFlow.value.toClockAnchorIfMatches(segmentIndex)
    }
  val anchor by
    remember(playbackStateFlow, segmentIndex) {
        playbackStateFlow.map { it.toClockAnchorIfMatches(segmentIndex) }.distinctUntilChanged()
      }
      .collectAsStateWithLifecycle(initialAnchor)

  LaunchedEffect(anchor, wordTimings, isCurrentPage) {
    val currentAnchor = anchor
    if (currentAnchor == null) {
      activeWordRangeState.value = null
      return@LaunchedEffect
    }

    val anchorMark = TimeSource.Monotonic.markNow()
    val maxMs = currentAnchor.segmentDurationMs.coerceAtLeast(currentAnchor.speechEndMs)
    val initialIndex =
      SpeechTextHighlightMatcher.findActiveWordIndex(
        wordTimings = wordTimings,
        segmentPositionMs = currentAnchor.segmentPositionMs,
        speechStartMs = currentAnchor.speechStartMs,
        speechEndMs = currentAnchor.speechEndMs,
        segmentDurationMs = currentAnchor.segmentDurationMs,
      )
    val initialRange = initialIndex?.let { wordTimings.getOrNull(it)?.range }
    if (activeWordRangeState.value != initialRange) {
      activeWordRangeState.value = initialRange
    }

    if (
      !currentAnchor.isPlaying || currentAnchor.buffering || !isCurrentPage || wordTimings.size <= 1
    ) {
      return@LaunchedEffect
    }

    while (true) {
      delay(WORD_CLOCK_TICK_MS)
      val elapsed =
        anchorMark.elapsedNow().inWholeMilliseconds.coerceIn(0L, WORD_CLOCK_MAX_EXTRAPOLATION_MS)
      val interpolatedMs = (currentAnchor.segmentPositionMs + elapsed).coerceAtMost(maxMs)
      val nextIndex =
        SpeechTextHighlightMatcher.findActiveWordIndex(
          wordTimings = wordTimings,
          segmentPositionMs = interpolatedMs,
          speechStartMs = currentAnchor.speechStartMs,
          speechEndMs = currentAnchor.speechEndMs,
          segmentDurationMs = currentAnchor.segmentDurationMs,
        )
      val nextRange = nextIndex?.let { wordTimings.getOrNull(it)?.range }
      if (activeWordRangeState.value != nextRange) {
        activeWordRangeState.value = nextRange
      }
    }
  }

  return activeWordRangeState
}

private fun PlaybackState.toClockAnchorIfMatches(segmentIndex: Int): SpeechSegmentClockAnchor? {
  if (!isSpeech || speechSegmentIndex != segmentIndex) return null
  return SpeechSegmentClockAnchor(
    isPlaying = isPlaying,
    buffering = buffering,
    segmentPositionMs = speechSegmentPositionMs,
    segmentDurationMs = speechSegmentDurationMs,
    speechStartMs = speechSegmentSpeechStartMs,
    speechEndMs = speechSegmentSpeechEndMs,
  )
}

internal fun DrawScope.drawTwoTierSpeechHighlight(
  layoutResult: TextLayoutResult,
  sentenceRange: IntRange,
  wordRange: IntRange?,
  sentenceColor: Color,
  wordColor: Color,
) {
  val cornerRadiusPx = SpeechHighlightCornerRadius.toPx()
  val cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
  val verticalInsetPx = SpeechHighlightVerticalInset.toPx()

  drawRoundedRangeHighlight(
    layoutResult = layoutResult,
    range = sentenceRange,
    color = sentenceColor,
    horizontalPadPx = SpeechSentenceHorizontalPad.toPx(),
    verticalInsetPx = verticalInsetPx,
    cornerRadius = cornerRadius,
  )

  if (wordRange != null && !wordRange.isEmpty()) {
    val clippedWordStart = maxOf(wordRange.first, sentenceRange.first)
    val clippedWordEnd = minOf(wordRange.last, sentenceRange.last)
    if (clippedWordStart <= clippedWordEnd) {
      drawRoundedRangeHighlight(
        layoutResult = layoutResult,
        range = clippedWordStart..clippedWordEnd,
        color = wordColor,
        horizontalPadPx = SpeechWordHorizontalPad.toPx(),
        verticalInsetPx = verticalInsetPx,
        cornerRadius = cornerRadius,
      )
    }
  }
}

private fun DrawScope.drawRoundedRangeHighlight(
  layoutResult: TextLayoutResult,
  range: IntRange,
  color: Color,
  horizontalPadPx: Float,
  verticalInsetPx: Float,
  cornerRadius: CornerRadius,
) {
  val textLength = layoutResult.layoutInput.text.length
  if (textLength == 0 || range.isEmpty()) return

  val safeStart = range.first.coerceIn(0, textLength - 1)
  val safeEnd = range.last.coerceIn(safeStart, textLength - 1)
  val startLine = layoutResult.getLineForOffset(safeStart)
  val endLine = layoutResult.getLineForOffset(safeEnd)

  for (line in startLine..endLine) {
    val lineStart = layoutResult.getLineStart(line)
    val lineEndExclusive = layoutResult.getLineEnd(line, visibleEnd = true)
    val segStart = maxOf(safeStart, lineStart)
    val segEnd = minOf(safeEnd, lineEndExclusive - 1)
    if (segEnd < segStart) continue

    val rawLeft: Float
    val rawRight: Float
    if (segStart == lineStart && segEnd == lineEndExclusive - 1) {
      rawLeft = layoutResult.getLineLeft(line)
      rawRight = layoutResult.getLineRight(line)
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
      drawRoundRect(
        color = color,
        topLeft = Offset(left, top),
        size = Size(right - left, bottom - top),
        cornerRadius = cornerRadius,
      )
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
  val activeWordRangeState =
    if (highlightRange != null && speechHighlight != null && content.isNotEmpty()) {
      rememberActiveSpeechWordRangeState(
        renderedText = content.text,
        sentenceRange = highlightRange,
        segmentIndex = speechHighlight.segmentIndex,
        playbackStateFlow = speechHighlight.playbackStateFlow,
        isCurrentPage = speechHighlight.isCurrentPage,
      )
    } else {
      null
    }
  val wordRangeProvider: (() -> IntRange?)? =
    remember(activeWordRangeState) { activeWordRangeState?.let { state -> { state.value } } }
  val sentenceHighlightColor =
    if (highlightRange != null) speechHighlight?.sentenceHighlightColor ?: Color.Unspecified
    else Color.Unspecified
  val wordHighlightColor =
    if (highlightRange != null) speechHighlight?.wordHighlightColor ?: Color.Unspecified
    else Color.Unspecified
  val activeSegmentIndex = if (highlightRange != null) speechHighlight?.segmentIndex else null
  val onHighlightBoundsMeasured =
    if (highlightRange != null) speechHighlight?.onHighlightBoundsMeasured else null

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
          wordRangeProvider = wordRangeProvider,
          sentenceHighlightColor = sentenceHighlightColor,
          wordHighlightColor = wordHighlightColor,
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
        wordRangeProvider = wordRangeProvider,
        sentenceHighlightColor = sentenceHighlightColor,
        wordHighlightColor = wordHighlightColor,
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
    wordRangeProvider = wordRangeProvider,
    sentenceHighlightColor = sentenceHighlightColor,
    wordHighlightColor = wordHighlightColor,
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
  wordRangeProvider: (() -> IntRange?)? = null,
  sentenceHighlightColor: Color = Color.Unspecified,
  wordHighlightColor: Color = Color.Unspecified,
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
          wordRangeProvider = wordRangeProvider,
          sentenceHighlightColor = sentenceHighlightColor,
          wordHighlightColor = wordHighlightColor,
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
        wordRangeProvider = wordRangeProvider,
        sentenceHighlightColor = sentenceHighlightColor,
        wordHighlightColor = wordHighlightColor,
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
          val sliceWordRangeProvider =
            if (segmentHighlightRange != null && wordRangeProvider != null) {
              { clipRangeToSlice(wordRangeProvider(), sliceStart, sliceEnd) }
            } else {
              null
            }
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
            wordRangeProvider = sliceWordRangeProvider,
            sentenceHighlightColor = sentenceHighlightColor,
            wordHighlightColor = wordHighlightColor,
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
        val sliceWordRangeProvider =
          if (segmentHighlightRange != null && wordRangeProvider != null) {
            { clipRangeToSlice(wordRangeProvider(), sliceStart, sliceEnd) }
          } else {
            null
          }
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
          wordRangeProvider = sliceWordRangeProvider,
          sentenceHighlightColor = sentenceHighlightColor,
          wordHighlightColor = wordHighlightColor,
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
  wordRangeProvider: (() -> IntRange?)? = null,
  sentenceHighlightColor: Color = Color.Unspecified,
  wordHighlightColor: Color = Color.Unspecified,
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

  val shouldMeasureHighlight =
    highlightRange != null && speechSegmentIndex != null && onHighlightBoundsMeasured != null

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
            if (shouldMeasureHighlight) {
              clipRangeToSlice(highlightRange, range.first, range.last + 1)
            } else {
              null
            }
          if (
            chunkHighlightRange != null &&
              speechSegmentIndex != null &&
              onHighlightBoundsMeasured != null
          ) {
            val chunkStart = range.first
            val chunkEnd = range.last + 1
            val chunkWordRangeProvider =
              wordRangeProvider?.let { provider ->
                { clipRangeToSlice(provider(), chunkStart, chunkEnd) }
              }
            MeasuredHighlightBasicText(
              text = chunk,
              modifier = animations.animateTextSize(chunkModifier),
              style = style,
              inlineContent = emptyMap(),
              colorProducer = colorProducer,
              highlightRange = chunkHighlightRange,
              speechSegmentIndex = speechSegmentIndex,
              onTextLayout = null,
              onHighlightBoundsMeasured = onHighlightBoundsMeasured,
              wordRangeProvider = chunkWordRangeProvider,
              sentenceHighlightColor = sentenceHighlightColor,
              wordHighlightColor = wordHighlightColor,
            )
          } else {
            BasicText(
              text = chunk,
              modifier = animations.animateTextSize(chunkModifier),
              style = style,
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

  if (shouldMeasureHighlight) {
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
      wordRangeProvider = wordRangeProvider,
      sentenceHighlightColor = sentenceHighlightColor,
      wordHighlightColor = wordHighlightColor,
    )
  } else {
    BasicText(
      text = extended,
      modifier = animations.animateTextSize(finalModifier),
      style = style,
      inlineContent = inlineContent,
      onTextLayout = textLayoutCallback,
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
  highlightRange: IntRange,
  speechSegmentIndex: Int,
  onTextLayout: ((TextLayoutResult) -> Unit)?,
  onHighlightBoundsMeasured: (Int, Float, Float) -> Unit,
  wordRangeProvider: (() -> IntRange?)? = null,
  sentenceHighlightColor: Color = Color.Unspecified,
  wordHighlightColor: Color = Color.Unspecified,
) {
  var textLayoutResult by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
  var textRootTopPx by remember(speechSegmentIndex) { mutableStateOf<Float?>(null) }
  var lineTopPx by remember(speechSegmentIndex, highlightRange) { mutableStateOf<Float?>(null) }
  var lineBottomPx by remember(speechSegmentIndex, highlightRange) { mutableStateOf<Float?>(null) }

  LaunchedEffect(speechSegmentIndex, textRootTopPx, lineTopPx, lineBottomPx) {
    val rootTop = textRootTopPx ?: return@LaunchedEffect
    val top = lineTopPx ?: return@LaunchedEffect
    val bottom = lineBottomPx ?: return@LaunchedEffect
    onHighlightBoundsMeasured(speechSegmentIndex, rootTop + top, rootTop + bottom)
  }

  BasicText(
    text = text,
    modifier =
      Modifier.drawBehind {
          val layout = textLayoutResult ?: return@drawBehind
          drawTwoTierSpeechHighlight(
            layoutResult = layout,
            sentenceRange = highlightRange,
            wordRange = wordRangeProvider?.invoke(),
            sentenceColor = sentenceHighlightColor,
            wordColor = wordHighlightColor,
          )
        }
        .then(modifier)
        .onGloballyPositioned { coords ->
          if (coords.isAttached) {
            textRootTopPx = coords.localToRoot(Offset.Zero).y
          }
        },
    style = style,
    inlineContent = inlineContent,
    onTextLayout = { result ->
      textLayoutResult = result
      if (text.isNotEmpty()) {
        val lastIdx = text.length - 1
        val startOffset = highlightRange.first.coerceIn(0, lastIdx)
        val endOffset = highlightRange.last.coerceIn(startOffset, lastIdx)
        val startLine = result.getLineForOffset(startOffset)
        val endLine = result.getLineForOffset(endOffset)
        lineTopPx = result.getLineTop(startLine)
        lineBottomPx = result.getLineBottom(endLine)
      }
      onTextLayout?.invoke(result)
    },
    color = colorProducer,
  )
}

private fun clipRangeToSlice(range: IntRange?, sliceStart: Int, sliceEndExclusive: Int): IntRange? {
  if (range == null || sliceEndExclusive <= sliceStart) return null
  val clippedStart = maxOf(range.first, sliceStart)
  val clippedEnd = minOf(range.last, sliceEndExclusive - 1)
  if (clippedStart > clippedEnd) return null
  return (clippedStart - sliceStart)..(clippedEnd - sliceStart)
}

@Composable
internal fun SafeMarkdownHighlightedCodeFence(
  content: String,
  node: ASTNode,
  isDarkTheme: Boolean,
  showHeader: Boolean = true,
  style: TextStyle = LocalMarkdownTypography.current.code,
) {
  MarkdownCodeFence(content, node, style) { code, language, codeStyle ->
    val video = remember(language, code) { parseMarkdownVideo(language, code) }
    if (video != null) {
      val onVideoClick = LocalOnVideoClick.current
      ReaderMarkdownVideoCard(video = video, onVideoClick = onVideoClick)
    } else {
      SafeMarkdownHighlightedCode(
        code = code,
        language = language,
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
  MarkdownCodeBlock(content, node, style) { code, language, codeStyle ->
    SafeMarkdownHighlightedCode(
      code = code,
      language = language,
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
  style: TextStyle,
  isDarkTheme: Boolean,
  showHeader: Boolean,
) {
  val backgroundCodeColor = LocalMarkdownColors.current.codeBackground
  val codeBackgroundCornerSize = LocalMarkdownDimens.current.codeBackgroundCornerSize
  val codeBlockPadding = LocalMarkdownPadding.current.codeBlock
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

  val codeChunks = remember(codeHighlights) { chunkCodeAnnotatedString(codeHighlights) }
  val codeShape =
    remember(codeBackgroundCornerSize) { SmoothRoundedCornerShape(codeBackgroundCornerSize) }
  val scrollState = rememberScrollState()
  MarkdownCodeBackground(
    color = backgroundCodeColor,
    shape = codeShape,
    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
    showHeader = showHeader,
    language = language,
    code = code,
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      if (codeChunks.size == 1) {
        BasicText(
          text = codeChunks[0],
          style = style,
          color = colorProducer,
          modifier = Modifier.fillMaxWidth().horizontalScroll(scrollState).padding(codeBlockPadding),
        )
      } else {
        Column(
          modifier = Modifier.fillMaxWidth().horizontalScroll(scrollState).padding(codeBlockPadding)
        ) {
          codeChunks.forEach { chunk ->
            BasicText(text = chunk, style = style, color = colorProducer)
          }
        }
      }

      HorizontalScrollbar(
        scrollState = scrollState,
        modifier = Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, bottom = 6.dp),
      )
    }
  }
}

internal fun chunkCodeAnnotatedString(
  annotated: AnnotatedString,
  maxLinesPerChunk: Int = MAX_CODE_CHUNK_LINES,
  maxCharsPerChunk: Int = MAX_CODE_CHUNK_CHARS,
  maxLineLength: Int = MAX_CODE_LINE_LENGTH,
): List<AnnotatedString> {
  if (annotated.isEmpty()) return listOf(annotated)

  val text = annotated.text
  val chunks = mutableListOf<AnnotatedString>()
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
      chunks += annotated.subSequence(chunkStart, lineStart - 1)
      chunkStart = lineStart
      chunkLineCount = 0
    }

    if (lineLength > maxLineLength) {
      if (chunkLineCount > 0) {
        chunks += annotated.subSequence(chunkStart, lineStart - 1)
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
        chunks += annotated.subSequence(sliceStart, sliceEnd)
        sliceStart = sliceEnd
      }

      chunkStart = if (nextNewline == -1) text.length else nextNewline + 1
    } else {
      chunkLineCount++
    }

    lineStart = if (nextNewline == -1) text.length else nextNewline + 1
  }

  if (chunkLineCount > 0) {
    if (chunks.isEmpty() && chunkStart == 0) {
      return listOf(annotated)
    }
    chunks += annotated.subSequence(chunkStart, text.length)
  }

  return chunks.ifEmpty { listOf(annotated) }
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
