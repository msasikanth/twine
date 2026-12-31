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

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.mikepenz.markdown.annotator.AnnotatorSettings
import com.mikepenz.markdown.annotator.buildMarkdownAnnotatedString
import com.mikepenz.markdown.compose.LocalMarkdownColors
import com.mikepenz.markdown.compose.LocalMarkdownTypography
import com.mikepenz.markdown.utils.getUnescapedTextInNode
import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.getTextInNode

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

  val focusReading = LocalFocusReading.current
  val markdownTextColor = LocalMarkdownColors.current.text
  val focusTailColor =
    if (focusReading.enabled && focusReading.dimTail) {
      markdownTextColor.copy(alpha = FOCUS_READING_TAIL_ALPHA)
    } else {
      Color.Unspecified
    }
  val displayText =
    remember(styledText, focusReading.enabled, focusTailColor) {
      if (focusReading.enabled) styledText.applyFocusReading(focusTailColor) else styledText
    }

  SafeMarkdownText(
    content = displayText,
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
  modifier: Modifier = Modifier,
  contentChildType: IElementType = MarkdownTokenTypes.ATX_CONTENT,
) =
  SafeMarkdownText(
    modifier = modifier.semantics { heading() },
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
  modifier: Modifier = Modifier,
  checkedIndicator: @Composable (Boolean, Modifier) -> Unit = { checked, indicatorModifier ->
    SafeMarkdownText(
      content = "[${if (checked) "x" else " "}] ",
      node = node,
      modifier = indicatorModifier,
      style = style.copy(fontFamily = FontFamily.Monospace),
    )
  },
) {
  val checked = remember(node, content) { node.getTextInNode(content).contains("[x]") }
  Row(modifier = modifier) { checkedIndicator(checked, Modifier.padding(end = 4.dp)) }
}

internal const val MAX_TEXT_SEGMENT_LENGTH = 2_500

internal fun chunkMarkdownAnnotatedString(
  annotated: AnnotatedString,
  maxCharsPerChunk: Int = MAX_TEXT_SEGMENT_LENGTH,
): List<AnnotatedString> {
  if (annotated.length <= maxCharsPerChunk) return listOf(annotated)
  return chunkMarkdownRanges(annotated, maxCharsPerChunk).map { range ->
    annotated.subSequence(range.first, range.last + 1)
  }
}

internal fun chunkMarkdownRanges(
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

fun ASTNode.safeUnescapedTextInNode(content: String): String {
  return getUnescapedTextInNode(content)
}
