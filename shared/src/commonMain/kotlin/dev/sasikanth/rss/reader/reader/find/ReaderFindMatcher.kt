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

package dev.sasikanth.rss.reader.reader.find

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import com.mikepenz.markdown.annotator.DefaultAnnotatorSettings
import com.mikepenz.markdown.annotator.buildMarkdownAnnotatedString
import com.mikepenz.markdown.model.markdownAnnotator
import dev.sasikanth.rss.reader.markdown.parseMarkdownVideo
import dev.sasikanth.rss.reader.markdown.safeUnescapedTextInNode
import dev.sasikanth.rss.reader.reader.page.ui.markdownNodeKey
import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.findChildOfType
import org.intellij.markdown.ast.getTextInNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMTokenTypes

internal const val READER_FIND_HEADER_TITLE_KEY = "header:title"
internal const val READER_FIND_HEADER_BYLINE_KEY = "header:byline"

@Immutable
sealed interface ReaderFindTarget {
  data object HeaderTitle : ReaderFindTarget

  data object HeaderByline : ReaderFindTarget

  data class MarkdownBlock(val blockIndex: Int, val blockKey: String) : ReaderFindTarget
}

@Immutable data class ReaderFindLeafMatch(val matchIndex: Int, val range: IntRange)

@Immutable
data class ReaderFindMatch(
  val matchIndex: Int,
  val leafKey: String,
  val range: IntRange,
  val target: ReaderFindTarget,
)

@Immutable
data class ReaderFindResults(
  val query: String,
  val matches: List<ReaderFindMatch>,
  val matchesByLeafKey: Map<String, List<ReaderFindLeafMatch>>,
) {
  companion object {
    val Empty = ReaderFindResults(query = "", matches = emptyList(), matchesByLeafKey = emptyMap())
  }
}

internal data class ReaderFindLeaf(
  val leafKey: String,
  val target: ReaderFindTarget,
  val text: String,
)

internal class ReaderFindDocument(val leaves: List<ReaderFindLeaf>) {

  fun search(rawQuery: String): ReaderFindResults {
    val foldedQuery = foldForFind(rawQuery)
    if (foldedQuery.isEmpty() || leaves.isEmpty()) return ReaderFindResults.Empty

    val matches = mutableListOf<ReaderFindMatch>()
    val byLeaf = LinkedHashMap<String, MutableList<ReaderFindLeafMatch>>()

    for (leaf in leaves) {
      if (leaf.text.isEmpty()) continue
      val foldedLeaf = foldForFindWithMapping(leaf.text)
      if (foldedLeaf.text.isEmpty()) continue

      var searchStart = 0
      while (searchStart <= foldedLeaf.text.length - foldedQuery.length) {
        val foundIndex = foldedLeaf.text.indexOf(foldedQuery, startIndex = searchStart)
        if (foundIndex < 0) break

        val foldedEnd = foundIndex + foldedQuery.length - 1
        val startOrig = foldedLeaf.origIndices[foundIndex]
        var endOrig = foldedLeaf.origIndices[foldedEnd]
        while (
          endOrig + 1 < leaf.text.length && isCombiningDiacriticalMark(leaf.text[endOrig + 1])
        ) {
          endOrig++
        }

        val matchIndex = matches.size
        val range = startOrig..endOrig
        matches +=
          ReaderFindMatch(
            matchIndex = matchIndex,
            leafKey = leaf.leafKey,
            range = range,
            target = leaf.target,
          )
        byLeaf
          .getOrPut(leaf.leafKey) { mutableListOf() }
          .add(ReaderFindLeafMatch(matchIndex = matchIndex, range = range))

        searchStart = foundIndex + foldedQuery.length
      }
    }

    if (matches.isEmpty()) return ReaderFindResults.Empty
    return ReaderFindResults(query = rawQuery, matches = matches, matchesByLeafKey = byLeaf)
  }

  companion object {
    val Empty = ReaderFindDocument(emptyList())

    fun build(
      displayTitle: String,
      bylineText: String?,
      markdownNode: ASTNode?,
      markdownContent: String,
      blockImages: Boolean,
    ): ReaderFindDocument {
      val leaves = mutableListOf<ReaderFindLeaf>()

      if (displayTitle.isNotBlank()) {
        leaves +=
          ReaderFindLeaf(
            leafKey = READER_FIND_HEADER_TITLE_KEY,
            target = ReaderFindTarget.HeaderTitle,
            text = displayTitle,
          )
      }

      if (!bylineText.isNullOrBlank()) {
        leaves +=
          ReaderFindLeaf(
            leafKey = READER_FIND_HEADER_BYLINE_KEY,
            target = ReaderFindTarget.HeaderByline,
            text = bylineText,
          )
      }

      if (markdownNode != null && markdownContent.isNotEmpty()) {
        val annotatorSettings =
          DefaultAnnotatorSettings(
            linkTextSpanStyle = TextLinkStyles(),
            codeSpanStyle = SpanStyle(),
            annotator =
              markdownAnnotator(
                annotate = { _, node -> node.type == MarkdownElementTypes.IMAGE && blockImages }
              ),
            highlightSpanStyle = SpanStyle(),
          )

        markdownNode.children.forEachIndexed { blockIndex, childNode ->
          val target =
            ReaderFindTarget.MarkdownBlock(
              blockIndex = blockIndex,
              blockKey = childNode.markdownNodeKey(),
            )
          collectLeaves(
            node = childNode,
            content = markdownContent,
            target = target,
            annotatorSettings = annotatorSettings,
            out = leaves,
          )
        }
      }

      return ReaderFindDocument(leaves)
    }

    private fun collectLeaves(
      node: ASTNode,
      content: String,
      target: ReaderFindTarget.MarkdownBlock,
      annotatorSettings: DefaultAnnotatorSettings,
      out: MutableList<ReaderFindLeaf>,
    ) {
      when (node.type) {
        MarkdownTokenTypes.EOL,
        MarkdownTokenTypes.WHITE_SPACE,
        MarkdownTokenTypes.HORIZONTAL_RULE,
        MarkdownElementTypes.IMAGE,
        MarkdownElementTypes.LINK_DEFINITION,
        MarkdownTokenTypes.LIST_BULLET,
        MarkdownTokenTypes.LIST_NUMBER,
        GFMTokenTypes.CHECK_BOX -> Unit

        MarkdownElementTypes.ATX_1,
        MarkdownElementTypes.ATX_2,
        MarkdownElementTypes.ATX_3,
        MarkdownElementTypes.ATX_4,
        MarkdownElementTypes.ATX_5,
        MarkdownElementTypes.ATX_6 ->
          emitMarkdownLeaf(
            node = node,
            contentChildType = MarkdownTokenTypes.ATX_CONTENT,
            content = content,
            target = target,
            annotatorSettings = annotatorSettings,
            out = out,
          )

        MarkdownElementTypes.SETEXT_1,
        MarkdownElementTypes.SETEXT_2 ->
          emitMarkdownLeaf(
            node = node,
            contentChildType = MarkdownTokenTypes.SETEXT_CONTENT,
            content = content,
            target = target,
            annotatorSettings = annotatorSettings,
            out = out,
          )

        MarkdownElementTypes.PARAGRAPH ->
          emitMarkdownLeaf(
            node = node,
            contentChildType = null,
            content = content,
            target = target,
            annotatorSettings = annotatorSettings,
            out = out,
          )

        MarkdownTokenTypes.TEXT -> {
          val text = node.safeUnescapedTextInNode(content)
          if (text.isNotEmpty()) {
            out += ReaderFindLeaf(leafKey = node.markdownNodeKey(), target = target, text = text)
          }
        }

        MarkdownElementTypes.CODE_FENCE -> {
          val language =
            node.findChildOfType(MarkdownTokenTypes.FENCE_LANG)?.getTextInNode(content)?.toString()
          if (node.children.size >= 3) {
            val start = node.children[2].startOffset
            val minCodeFenceCount = if (language != null && node.children.size > 3) 3 else 2
            val end =
              node.children[(node.children.size - 2).coerceAtLeast(minCodeFenceCount)].endOffset
            val code = content.subSequence(start, end).toString().replaceIndent()
            if (parseMarkdownVideo(language, code) == null && code.isNotEmpty()) {
              out += ReaderFindLeaf(leafKey = node.markdownNodeKey(), target = target, text = code)
            }
          }
        }

        MarkdownElementTypes.CODE_BLOCK -> {
          if (node.children.isNotEmpty()) {
            val start = node.children.first().startOffset
            val end = node.children.last().endOffset
            val code = content.subSequence(start, end).toString().replaceIndent()
            if (code.isNotEmpty()) {
              out += ReaderFindLeaf(leafKey = node.markdownNodeKey(), target = target, text = code)
            }
          }
        }

        MarkdownElementTypes.BLOCK_QUOTE -> {
          node.children.forEach { child ->
            if (child.type != MarkdownTokenTypes.EOL) {
              collectLeaves(child, content, target, annotatorSettings, out)
            }
          }
        }

        GFMElementTypes.ALERT -> {
          var pastTitle = false
          node.children.forEach { child ->
            when {
              !pastTitle -> if (child.type == GFMTokenTypes.ALERT_TITLE) pastTitle = true
              child.type == MarkdownTokenTypes.EOL ||
                child.type == MarkdownTokenTypes.WHITE_SPACE ||
                child.type == MarkdownTokenTypes.BLOCK_QUOTE -> Unit
              else -> collectLeaves(child, content, target, annotatorSettings, out)
            }
          }
        }

        MarkdownElementTypes.ORDERED_LIST,
        MarkdownElementTypes.UNORDERED_LIST -> {
          node.children.forEach { child ->
            if (child.type == MarkdownElementTypes.LIST_ITEM) {
              child.children.forEach { itemChild ->
                collectLeaves(itemChild, content, target, annotatorSettings, out)
              }
            }
          }
        }

        GFMElementTypes.TABLE -> {
          node.children.forEach { child ->
            if (child.type == GFMElementTypes.HEADER || child.type == GFMElementTypes.ROW) {
              child.children.forEach { cell ->
                if (cell.type == GFMTokenTypes.CELL) {
                  emitMarkdownLeaf(
                    node = cell,
                    contentChildType = null,
                    content = content,
                    target = target,
                    annotatorSettings = annotatorSettings,
                    out = out,
                  )
                }
              }
            }
          }
        }

        else -> {
          node.children.forEach { child ->
            collectLeaves(child, content, target, annotatorSettings, out)
          }
        }
      }
    }

    private fun emitMarkdownLeaf(
      node: ASTNode,
      contentChildType: IElementType?,
      content: String,
      target: ReaderFindTarget.MarkdownBlock,
      annotatorSettings: DefaultAnnotatorSettings,
      out: MutableList<ReaderFindLeaf>,
    ) {
      val childNode = contentChildType?.run(node::findChildOfType) ?: node
      val renderedText =
        buildAnnotatedString {
            buildMarkdownAnnotatedString(
              content = content,
              node = childNode,
              annotatorSettings = annotatorSettings,
            )
          }
          .text
      if (renderedText.isNotEmpty()) {
        out +=
          ReaderFindLeaf(leafKey = node.markdownNodeKey(), target = target, text = renderedText)
      }
    }
  }
}

internal fun resolveViewportInitialMatchIndex(
  matches: List<ReaderFindMatch>,
  resolveLazyIndex: (ReaderFindTarget) -> Int,
  anchorLazyIndex: Int,
): Int {
  if (matches.isEmpty()) return -1
  val firstVisibleOrBelow =
    matches.indexOfFirst { match -> resolveLazyIndex(match.target) >= anchorLazyIndex }
  return if (firstVisibleOrBelow >= 0) firstVisibleOrBelow else 0
}

private data class FoldedText(val text: String, val origIndices: IntArray) {

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other == null || this::class != other::class) return false

    other as FoldedText

    if (text != other.text) return false
    if (!origIndices.contentEquals(other.origIndices)) return false

    return true
  }

  override fun hashCode(): Int {
    var result = text.hashCode()
    result = 31 * result + origIndices.contentHashCode()
    return result
  }
}

internal fun foldForFind(input: String): String = foldForFindWithMapping(input).text

private fun foldForFindWithMapping(input: String): FoldedText {
  val builder = StringBuilder(input.length)
  var indices = IntArray(maxOf(input.length, 16))
  var count = 0

  fun appendMapped(str: String, sourceIndex: Int) {
    if (count + str.length > indices.size) {
      indices = indices.copyOf(maxOf(indices.size * 2, count + str.length))
    }
    for (k in str.indices) {
      builder.append(str[k])
      indices[count++] = sourceIndex
    }
  }

  fun appendMappedChar(ch: Char, sourceIndex: Int) {
    if (count + 1 > indices.size) {
      indices = indices.copyOf(indices.size * 2)
    }
    builder.append(ch)
    indices[count++] = sourceIndex
  }

  for (i in input.indices) {
    val ch = input[i]
    if (isCombiningDiacriticalMark(ch)) continue

    val multi = foldMultiChar(ch)
    if (multi != null) {
      appendMapped(multi, i)
    } else {
      appendMappedChar(foldSingleChar(ch), i)
    }
  }

  return FoldedText(text = builder.toString(), origIndices = indices.copyOf(count))
}

private fun isCombiningDiacriticalMark(ch: Char): Boolean = ch in '\u0300'..'\u036F'

private fun foldMultiChar(ch: Char): String? =
  when (ch) {
    'ß',
    'ẞ' -> "ss"
    'æ',
    'Æ' -> "ae"
    'œ',
    'Œ' -> "oe"
    'ﬁ' -> "fi"
    'ﬂ' -> "fl"
    'ﬀ' -> "ff"
    'ﬃ' -> "ffi"
    'ﬄ' -> "ffl"
    else -> null
  }

private fun foldSingleChar(ch: Char): Char {
  val lower = ch.lowercaseChar()
  return when (lower) {
    '‘',
    '’',
    '‚',
    '‛' -> '\''
    '“',
    '”',
    '„',
    '‟' -> '"'
    'à',
    'á',
    'â',
    'ã',
    'ä',
    'å',
    'ā',
    'ă',
    'ą',
    'ǎ',
    'ȁ',
    'ȃ',
    'ạ',
    'ả',
    'ấ',
    'ầ',
    'ẩ',
    'ẫ',
    'ậ',
    'ắ',
    'ằ',
    'ẳ',
    'ẵ',
    'ặ' -> 'a'
    'ç',
    'ć',
    'ĉ',
    'ċ',
    'č' -> 'c'
    'ď',
    'đ' -> 'd'
    'è',
    'é',
    'ê',
    'ë',
    'ē',
    'ĕ',
    'ė',
    'ę',
    'ě',
    'ȅ',
    'ȇ',
    'ẹ',
    'ẻ',
    'ẽ',
    'ế',
    'ề',
    'ể',
    'ễ',
    'ệ' -> 'e'
    'ĝ',
    'ğ',
    'ġ',
    'ģ',
    'ǧ' -> 'g'
    'ĥ',
    'ħ' -> 'h'
    'ì',
    'í',
    'î',
    'ï',
    'ĩ',
    'ī',
    'ĭ',
    'į',
    'ı',
    'ǐ',
    'ȉ',
    'ȋ',
    'ỉ',
    'ị' -> 'i'
    'ĵ' -> 'j'
    'ķ',
    'ǩ' -> 'k'
    'ĺ',
    'ļ',
    'ľ',
    'ŀ',
    'ł' -> 'l'
    'ñ',
    'ń',
    'ņ',
    'ň' -> 'n'
    'ò',
    'ó',
    'ô',
    'õ',
    'ö',
    'ø',
    'ō',
    'ŏ',
    'ő',
    'ơ',
    'ǒ',
    'ȍ',
    'ȏ',
    'ọ',
    'ỏ',
    'ố',
    'ồ',
    'ổ',
    'ỗ',
    'ộ',
    'ớ',
    'ờ',
    'ở',
    'ỡ',
    'ợ' -> 'o'
    'ŕ',
    'ŗ',
    'ř',
    'ȑ',
    'ȓ' -> 'r'
    'ś',
    'ŝ',
    'ş',
    'š',
    'ș' -> 's'
    'ţ',
    'ť',
    'ŧ',
    'ț' -> 't'
    'ù',
    'ú',
    'û',
    'ü',
    'ũ',
    'ū',
    'ŭ',
    'ů',
    'ű',
    'ų',
    'ư',
    'ǔ',
    'ȕ',
    'ȗ',
    'ụ',
    'ủ',
    'ứ',
    'ừ',
    'ử',
    'ữ',
    'ự' -> 'u'
    'ŵ',
    'ẁ',
    'ẃ',
    'ẅ' -> 'w'
    'ý',
    'ÿ',
    'ŷ',
    'ỳ',
    'ỵ',
    'ỷ',
    'ỹ' -> 'y'
    'ź',
    'ż',
    'ž' -> 'z'
    else -> lower
  }
}
