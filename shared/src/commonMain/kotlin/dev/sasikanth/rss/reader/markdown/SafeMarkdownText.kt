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

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.isSpecified
import com.mikepenz.markdown.annotator.AnnotatorSettings
import com.mikepenz.markdown.annotator.DefaultAnnotatorSettings
import com.mikepenz.markdown.annotator.buildMarkdownAnnotatedString
import com.mikepenz.markdown.compose.LocalImageTransformer
import com.mikepenz.markdown.compose.LocalImageWidth
import com.mikepenz.markdown.compose.LocalMarkdownAnimations
import com.mikepenz.markdown.compose.LocalMarkdownAnnotator
import com.mikepenz.markdown.compose.LocalMarkdownColors
import com.mikepenz.markdown.compose.LocalMarkdownComponents
import com.mikepenz.markdown.compose.LocalMarkdownExtendedSpans
import com.mikepenz.markdown.compose.LocalMarkdownInlineContent
import com.mikepenz.markdown.compose.LocalMarkdownTypography
import com.mikepenz.markdown.compose.LocalReferenceLinkHandler
import com.mikepenz.markdown.compose.components.MarkdownComponentModel
import com.mikepenz.markdown.compose.extendedspans.ExtendedSpans
import com.mikepenz.markdown.compose.extendedspans.drawBehind
import com.mikepenz.markdown.model.MarkdownAnnotator
import com.mikepenz.markdown.model.ReferenceLinkHandler
import com.mikepenz.markdown.utils.codeSpanStyle
import dev.sasikanth.rss.reader.media.tts.SpeechTextHighlightMatcher
import dev.sasikanth.rss.reader.reader.find.ReaderFindLeafMatch
import dev.sasikanth.rss.reader.reader.highlights.ReaderLeafHighlightSpan
import dev.sasikanth.rss.reader.reader.page.ui.markdownNodeKey
import dev.sasikanth.rss.reader.ui.LocalImageSharedElementScopeKey
import org.intellij.markdown.IElementType
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.findChildOfType
import org.intellij.markdown.flavours.gfm.GFMTokenTypes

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
  applyFocusReading: Boolean = false,
) {
  val annotated = remember(content) { AnnotatedString(content) }
  val focusReading = LocalFocusReading.current
  val markdownTextColor = LocalMarkdownColors.current.text
  val focusTailColor =
    if (applyFocusReading && focusReading.enabled && focusReading.dimTail) {
      markdownTextColor.copy(alpha = FOCUS_READING_TAIL_ALPHA)
    } else {
      Color.Unspecified
    }
  val displayText =
    remember(annotated, applyFocusReading, focusReading.enabled, focusTailColor) {
      if (applyFocusReading && focusReading.enabled) {
        annotated.applyFocusReading(focusTailColor)
      } else {
        annotated
      }
    }
  SafeMarkdownText(displayText, node, modifier, style, sourceContent = content)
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
  onTextLayout: ((TextLayoutResult, Color?) -> Unit)?,
  modifier: Modifier = Modifier,
  style: TextStyle = LocalMarkdownTypography.current.text,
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
          onHighlightBoundsMeasure = onHighlightBoundsMeasured,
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
        onHighlightBoundsMeasure = onHighlightBoundsMeasured,
        highlightColor = highlightColor,
        findMatches = leafFindMatches,
        findPresentation = findPresentation,
        userHighlights = leafUserHighlights,
        highlightsPresentation = highlightsPresentation,
      )
    }
  } else {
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
      onHighlightBoundsMeasure = onHighlightBoundsMeasured,
      highlightColor = highlightColor,
      findMatches = leafFindMatches,
      findPresentation = findPresentation,
      userHighlights = leafUserHighlights,
      highlightsPresentation = highlightsPresentation,
    )
  }
}

@Composable
private fun SafeMarkdownTextWithInlineImages(
  content: AnnotatedString,
  node: ASTNode,
  imageNodes: List<ASTNode>,
  userInlineContent: Map<String, InlineTextContent>,
  style: TextStyle,
  onTextLayout: ((TextLayoutResult, Color?) -> Unit)?,
  sourceContent: String?,
  extendedSpans: ExtendedSpans?,
  modifier: Modifier = Modifier,
  highlightRange: IntRange? = null,
  speechSegmentIndex: Int? = null,
  onHighlightBoundsMeasure: ((Int, Float, Float) -> Unit)? = null,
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
          onHighlightBoundsMeasure = onHighlightBoundsMeasure,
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
        onHighlightBoundsMeasure = onHighlightBoundsMeasure,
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
            onHighlightBoundsMeasure =
              if (segmentHighlightRange != null) onHighlightBoundsMeasure else null,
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
          onHighlightBoundsMeasure =
            if (segmentHighlightRange != null) onHighlightBoundsMeasure else null,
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
  style: TextStyle,
  inlineContent: Map<String, InlineTextContent>,
  extendedSpans: ExtendedSpans?,
  onTextLayout: ((TextLayoutResult, Color?) -> Unit)?,
  hasLinks: Boolean?,
  modifier: Modifier = Modifier,
  highlightRange: IntRange? = null,
  speechSegmentIndex: Int? = null,
  onHighlightBoundsMeasure: ((Int, Float, Float) -> Unit)? = null,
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
    highlightRange != null && speechSegmentIndex != null && onHighlightBoundsMeasure != null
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
              onHighlightBoundsMeasure != null) ||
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
              onHighlightBoundsMeasure =
                if (chunkHighlightRange != null) onHighlightBoundsMeasure else null,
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
      onHighlightBoundsMeasure = onHighlightBoundsMeasure,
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
  style: TextStyle,
  inlineContent: Map<String, InlineTextContent>,
  colorProducer: ColorProducer,
  highlightRange: IntRange?,
  speechSegmentIndex: Int?,
  onTextLayout: ((TextLayoutResult) -> Unit)?,
  onHighlightBoundsMeasure: ((Int, Float, Float) -> Unit)?,
  modifier: Modifier = Modifier,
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
    onHighlightBoundsMeasure,
    textRootTopPx,
    lineTopPx,
    lineBottomPx,
  ) {
    val segIndex = speechSegmentIndex ?: return@LaunchedEffect
    val callback = onHighlightBoundsMeasure ?: return@LaunchedEffect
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
          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val up = waitForUpOrCancellation() ?: return@awaitEachGesture
            if (up.isConsumed) return@awaitEachGesture
            if (presentation.hasActiveSelection()) return@awaitEachGesture
            val layout = textLayoutResult ?: return@awaitEachGesture
            if (text.isEmpty()) return@awaitEachGesture
            val charOffset = layout.getOffsetForPosition(up.position)
            if (text.getLinkAnnotations(charOffset, charOffset).isNotEmpty()) {
              return@awaitEachGesture
            }
            val hitSpan =
              userHighlights.firstOrNull { charOffset in it.range } ?: return@awaitEachGesture
            val coords = layoutCoords?.takeIf { it.isAttached } ?: return@awaitEachGesture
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
            up.consume()
            down.consume()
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
