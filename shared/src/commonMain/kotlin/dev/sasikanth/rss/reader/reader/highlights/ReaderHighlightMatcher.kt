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

package dev.sasikanth.rss.reader.reader.highlights

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import com.mikepenz.markdown.annotator.DefaultAnnotatorSettings
import com.mikepenz.markdown.annotator.buildMarkdownAnnotatedString
import com.mikepenz.markdown.model.markdownAnnotator
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.core.model.local.PostHighlight
import dev.sasikanth.rss.reader.markdown.parseMarkdownVideo
import dev.sasikanth.rss.reader.markdown.safeUnescapedTextInNode
import dev.sasikanth.rss.reader.reader.find.ReaderFindTarget
import dev.sasikanth.rss.reader.reader.page.ui.markdownNodeKey
import kotlin.math.abs
import org.intellij.markdown.IElementType
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.findChildOfType
import org.intellij.markdown.ast.getTextInNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMTokenTypes

private const val CONTEXT_WINDOW_CHARS = 40
private const val LEAF_SEPARATOR = "\n\n"

@Immutable
internal data class ReaderLeafHighlightSpan(
  val highlightId: String,
  val range: IntRange,
  val color: HighlightColor,
  val hasNote: Boolean,
  val isFirstLeaf: Boolean,
  val roundStart: Boolean = true,
  val roundEnd: Boolean = true,
)

@Immutable
internal data class ReaderResolvedHighlights(
  val spansByLeafKey: Map<String, List<ReaderLeafHighlightSpan>>,
  val resolvedTargetsById: Map<String, ReaderFindTarget.MarkdownBlock>,
  val globalRangesById: Map<String, IntRange>,
  val unmatchedIds: Set<String>,
) {
  companion object {
    val Empty =
      ReaderResolvedHighlights(
        spansByLeafKey = emptyMap(),
        resolvedTargetsById = emptyMap(),
        globalRangesById = emptyMap(),
        unmatchedIds = emptySet(),
      )
  }
}

internal data class ReaderAnnotatableLeaf(
  val leafKey: String,
  val target: ReaderFindTarget.MarkdownBlock,
  val annotatedText: AnnotatedString,
  val globalRange: IntRange,
)

internal data class ExtractedHighlightPayload(
  val exactText: String,
  val markdownQuote: String,
  val prefix: String,
  val suffix: String,
  val positionRatio: Float,
  val overlappingHighlightIds: List<String>,
)

internal class ReaderAnnotatableDocument(
  val leaves: List<ReaderAnnotatableLeaf>,
  val fullText: String,
) {
  companion object {
    val Empty = ReaderAnnotatableDocument(leaves = emptyList(), fullText = "")

    fun build(
      markdownNode: ASTNode?,
      markdownContent: String,
      blockImages: Boolean,
    ): ReaderAnnotatableDocument {
      if (markdownNode == null || markdownContent.isEmpty()) return Empty

      val annotatorSettings =
        DefaultAnnotatorSettings(
          linkTextSpanStyle = TextLinkStyles(),
          codeSpanStyle = SpanStyle(fontWeight = FontWeight.Normal),
          annotator =
            markdownAnnotator(
              annotate = { _, node -> node.type == MarkdownElementTypes.IMAGE && blockImages }
            ),
          highlightSpanStyle = SpanStyle(),
        )

      val rawLeaves =
        mutableListOf<Triple<String, ReaderFindTarget.MarkdownBlock, AnnotatedString>>()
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
          out = rawLeaves,
        )
      }

      if (rawLeaves.isEmpty()) return Empty

      val builder = StringBuilder()
      val leaves = ArrayList<ReaderAnnotatableLeaf>(rawLeaves.size)
      rawLeaves.forEachIndexed { index, (leafKey, target, annotated) ->
        if (index > 0) {
          builder.append(LEAF_SEPARATOR)
        }
        val start = builder.length
        builder.append(annotated.text)
        val endInclusive = builder.length - 1
        leaves +=
          ReaderAnnotatableLeaf(
            leafKey = leafKey,
            target = target,
            annotatedText = annotated,
            globalRange = start..endInclusive,
          )
      }
      return ReaderAnnotatableDocument(leaves = leaves, fullText = builder.toString())
    }

    private fun collectLeaves(
      node: ASTNode,
      content: String,
      target: ReaderFindTarget.MarkdownBlock,
      annotatorSettings: DefaultAnnotatorSettings,
      out: MutableList<Triple<String, ReaderFindTarget.MarkdownBlock, AnnotatedString>>,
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
            out += Triple(node.markdownNodeKey(), target, AnnotatedString(text))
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
              out += Triple(node.markdownNodeKey(), target, AnnotatedString(code))
            }
          }
        }

        MarkdownElementTypes.CODE_BLOCK -> {
          if (node.children.isNotEmpty()) {
            val start = node.children.first().startOffset
            val end = node.children.last().endOffset
            val code = content.subSequence(start, end).toString().replaceIndent()
            if (code.isNotEmpty()) {
              out += Triple(node.markdownNodeKey(), target, AnnotatedString(code))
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
      out: MutableList<Triple<String, ReaderFindTarget.MarkdownBlock, AnnotatedString>>,
    ) {
      val childNode = contentChildType?.run(node::findChildOfType) ?: node
      val rendered = buildAnnotatedString {
        buildMarkdownAnnotatedString(
          content = content,
          node = childNode,
          annotatorSettings = annotatorSettings,
        )
      }
      if (rendered.text.isNotEmpty()) {
        out += Triple(node.markdownNodeKey(), target, rendered)
      }
    }
  }
}

internal object ReaderHighlightMatcher {

  fun resolveHighlights(
    document: ReaderAnnotatableDocument,
    highlights: List<PostHighlight>,
  ): ReaderResolvedHighlights {
    if (document.fullText.isEmpty() || highlights.isEmpty()) {
      return ReaderResolvedHighlights(
        spansByLeafKey = emptyMap(),
        resolvedTargetsById = emptyMap(),
        globalRangesById = emptyMap(),
        unmatchedIds = highlights.map { it.id }.toSet(),
      )
    }

    val spansByLeaf = LinkedHashMap<String, MutableList<ReaderLeafHighlightSpan>>()
    val targetsById = LinkedHashMap<String, ReaderFindTarget.MarkdownBlock>()
    val globalRangesById = LinkedHashMap<String, IntRange>()
    val unmatched = mutableSetOf<String>()

    for (highlight in highlights) {
      val matchedRange =
        findBestMatchRange(
          fullText = document.fullText,
          exactText = highlight.exactText,
          prefix = highlight.prefix,
          suffix = highlight.suffix,
          positionRatio = highlight.positionRatio,
        )
      if (matchedRange == null || matchedRange.isEmpty()) {
        unmatched += highlight.id
        continue
      }

      globalRangesById[highlight.id] = matchedRange
      var firstLeafAssigned = false
      for (leaf in document.leaves) {
        val overlapStart = maxOf(matchedRange.first, leaf.globalRange.first)
        val overlapEnd = minOf(matchedRange.last, leaf.globalRange.last)
        if (overlapStart > overlapEnd) continue

        val localRange =
          (overlapStart - leaf.globalRange.first)..(overlapEnd - leaf.globalRange.first)
        if (!firstLeafAssigned) {
          targetsById[highlight.id] = leaf.target
          firstLeafAssigned = true
          spansByLeaf
            .getOrPut(leaf.leafKey) { mutableListOf() }
            .add(
              ReaderLeafHighlightSpan(
                highlightId = highlight.id,
                range = localRange,
                color = highlight.color,
                hasNote = !highlight.note.isNullOrBlank(),
                isFirstLeaf = true,
              )
            )
        } else {
          spansByLeaf
            .getOrPut(leaf.leafKey) { mutableListOf() }
            .add(
              ReaderLeafHighlightSpan(
                highlightId = highlight.id,
                range = localRange,
                color = highlight.color,
                hasNote = !highlight.note.isNullOrBlank(),
                isFirstLeaf = false,
              )
            )
        }
      }
      if (!firstLeafAssigned) {
        unmatched += highlight.id
      }
    }

    return ReaderResolvedHighlights(
      spansByLeafKey = spansByLeaf,
      resolvedTargetsById = targetsById,
      globalRangesById = globalRangesById,
      unmatchedIds = unmatched,
    )
  }

  fun extractSelectionPayload(
    document: ReaderAnnotatableDocument,
    selectedTexts: List<AnnotatedString>,
    existingHighlights: List<PostHighlight>,
    preferredBlockIndex: Int? = null,
  ): ExtractedHighlightPayload? {
    val nonEmptyParts = selectedTexts.map { it.text }.filter { it.isNotEmpty() }
    val rawJoined = nonEmptyParts.joinToString(LEAF_SEPARATOR).trim()
    if (rawJoined.isEmpty()) return null

    val joinedSingleNewline = nonEmptyParts.joinToString("\n").trim()
    val candidates =
      buildList {
          add(rawJoined)
          if (joinedSingleNewline != rawJoined) add(joinedSingleNewline)
          val plainJoined = nonEmptyParts.joinToString("").trim()
          if (plainJoined.isNotEmpty() && plainJoined !in this) add(plainJoined)
        }
        .filter { it.isNotEmpty() }

    val preferredRatio =
      if (preferredBlockIndex != null && document.leaves.isNotEmpty()) {
        val targetLeaf =
          document.leaves.firstOrNull { it.target.blockIndex >= preferredBlockIndex }
            ?: document.leaves.last()
        targetLeaf.globalRange.first.toFloat() / document.fullText.length.coerceAtLeast(1)
      } else {
        null
      }

    var matchedRange: IntRange? = null
    if (document.fullText.isNotEmpty()) {
      for (candidate in candidates) {
        matchedRange =
          findBestMatchRange(
            fullText = document.fullText,
            exactText = candidate,
            prefix = "",
            suffix = "",
            positionRatio = preferredRatio ?: 0f,
            preferPositionRatio = preferredRatio != null,
          )
        if (matchedRange != null) break
      }
    }

    if (matchedRange == null) {
      val fallbackMarkdown =
        selectedTexts
          .filter { it.text.isNotBlank() }
          .joinToString(LEAF_SEPARATOR) { renderInlineMarkdown(it, 0..it.length - 1) }
          .ifBlank { rawJoined }
      return ExtractedHighlightPayload(
        exactText = rawJoined,
        markdownQuote = fallbackMarkdown,
        prefix = "",
        suffix = "",
        positionRatio = preferredRatio ?: 0f,
        overlappingHighlightIds = emptyList(),
      )
    }

    val existingResolved = resolveHighlights(document, existingHighlights)
    var unionStart = matchedRange.first
    var unionEnd = matchedRange.last
    val overlappingIds = mutableListOf<String>()

    for ((id, range) in existingResolved.globalRangesById) {
      if (rangesOverlapOrTouch(matchedRange, range)) {
        overlappingIds += id
        unionStart = minOf(unionStart, range.first)
        unionEnd = maxOf(unionEnd, range.last)
      }
    }

    val unionRange = unionStart..unionEnd
    val fullText = document.fullText
    val exactText = fullText.substring(unionRange.first, unionRange.last + 1)
    val prefixStart = (unionRange.first - CONTEXT_WINDOW_CHARS).coerceAtLeast(0)
    val suffixEndExclusive =
      (unionRange.last + 1 + CONTEXT_WINDOW_CHARS).coerceAtMost(fullText.length)
    val prefix = fullText.substring(prefixStart, unionRange.first)
    val suffix = fullText.substring(unionRange.last + 1, suffixEndExclusive)
    val positionRatio = unionRange.first.toFloat() / fullText.length.coerceAtLeast(1)

    val markdownQuote = buildMarkdownQuoteForGlobalRange(document, unionRange, exactText)

    return ExtractedHighlightPayload(
      exactText = exactText,
      markdownQuote = markdownQuote,
      prefix = prefix,
      suffix = suffix,
      positionRatio = positionRatio,
      overlappingHighlightIds = overlappingIds,
    )
  }

  private fun buildMarkdownQuoteForGlobalRange(
    document: ReaderAnnotatableDocument,
    globalRange: IntRange,
    fallbackExactText: String,
  ): String {
    val segments = mutableListOf<String>()
    for (leaf in document.leaves) {
      val overlapStart = maxOf(globalRange.first, leaf.globalRange.first)
      val overlapEnd = minOf(globalRange.last, leaf.globalRange.last)
      if (overlapStart > overlapEnd) continue
      val localStart = overlapStart - leaf.globalRange.first
      val localEnd = overlapEnd - leaf.globalRange.first
      val sliceMd = renderInlineMarkdown(leaf.annotatedText, localStart..localEnd)
      if (sliceMd.isNotEmpty()) {
        segments += sliceMd
      }
    }
    return if (segments.isEmpty()) fallbackExactText else segments.joinToString(LEAF_SEPARATOR)
  }

  internal fun renderInlineMarkdown(annotated: AnnotatedString, range: IntRange): String {
    if (annotated.isEmpty() || range.isEmpty()) return ""
    val start = range.first.coerceIn(0, annotated.length - 1)
    val endExclusive = (range.last + 1).coerceIn(start + 1, annotated.length)
    val text = annotated.text

    val links =
      annotated
        .getLinkAnnotations(start, endExclusive)
        .mapNotNull { link ->
          val url = (link.item as? LinkAnnotation.Url)?.url?.takeIf { it.isNotBlank() }
          if (url == null) null
          else link.start.coerceAtLeast(start) to (link.end.coerceAtMost(endExclusive) to url)
        }
        .sortedBy { it.first }

    val spanStyles = annotated.spanStyles

    fun wrapSlice(sliceStart: Int, sliceEndExclusive: Int): String {
      if (sliceEndExclusive <= sliceStart) return ""
      val raw = text.substring(sliceStart, sliceEndExclusive)
      if (raw.isBlank()) return raw

      var isBold = false
      var isItalic = false
      var isCode = false
      for (span in spanStyles) {
        if (span.start <= sliceStart && span.end >= sliceEndExclusive) {
          val weight = span.item.fontWeight
          if (weight != null && weight >= FontWeight.SemiBold) isBold = true
          if (span.item.fontStyle == FontStyle.Italic) isItalic = true
          if (
            span.item.fontFamily != null &&
              span.item.fontFamily == androidx.compose.ui.text.font.FontFamily.Monospace
          ) {
            isCode = true
          }
        }
      }

      var result = raw
      if (isCode) {
        val ticks = if ('`' in result) "``" else "`"
        return "$ticks$result$ticks"
      }
      if (isBold && isItalic) {
        result = "***$result***"
      } else if (isBold) {
        result = "**$result**"
      } else if (isItalic) {
        result = "*$result*"
      }
      return result
    }

    fun renderPlainWithStyles(from: Int, toExclusive: Int): String {
      if (toExclusive <= from) return ""
      val boundaries = mutableSetOf(from, toExclusive)
      for (span in spanStyles) {
        if (span.start in from..toExclusive) boundaries += span.start
        if (span.end in from..toExclusive) boundaries += span.end
      }
      val sorted = boundaries.sorted()
      return buildString {
        for (i in 0 until sorted.size - 1) {
          append(wrapSlice(sorted[i], sorted[i + 1]))
        }
      }
    }

    return buildString {
      var cursor = start
      for ((linkStart, endAndUrl) in links) {
        val (linkEnd, url) = endAndUrl
        if (linkStart < cursor) continue
        if (linkStart > cursor) {
          append(renderPlainWithStyles(cursor, linkStart))
        }
        val linkText = renderPlainWithStyles(linkStart, linkEnd)
        append("[")
        append(linkText)
        append("](")
        append(url)
        append(")")
        cursor = linkEnd
      }
      if (cursor < endExclusive) {
        append(renderPlainWithStyles(cursor, endExclusive))
      }
    }
  }

  private fun rangesOverlapOrTouch(a: IntRange, b: IntRange): Boolean {
    return a.first <= b.last + 1 && b.first <= a.last + 1
  }

  private fun findBestMatchRange(
    fullText: String,
    exactText: String,
    prefix: String,
    suffix: String,
    positionRatio: Float,
    preferPositionRatio: Boolean = true,
  ): IntRange? {
    if (exactText.isEmpty() || fullText.isEmpty()) return null

    val exactMatches = findAllOccurrences(fullText, exactText)
    if (exactMatches.isNotEmpty()) {
      return chooseBestCandidate(
        fullText = fullText,
        candidates = exactMatches,
        prefix = prefix,
        suffix = suffix,
        positionRatio = positionRatio,
        preferPositionRatio = preferPositionRatio,
      )
    }

    val normalizedFull = normalizeWhitespaceWithMapping(fullText)
    val normalizedTarget = normalizeWhitespaceWithMapping(exactText).text.trim()
    if (normalizedTarget.isEmpty() || normalizedFull.text.isEmpty()) return null

    val normMatches = findAllOccurrences(normalizedFull.text, normalizedTarget)
    if (normMatches.isEmpty()) return null

    val mappedCandidates =
      normMatches.map { range ->
        val origStart = normalizedFull.origIndices[range.first]
        val origEnd = normalizedFull.origIndices[range.last]
        origStart..origEnd
      }
    return chooseBestCandidate(
      fullText = fullText,
      candidates = mappedCandidates,
      prefix = prefix,
      suffix = suffix,
      positionRatio = positionRatio,
      preferPositionRatio = preferPositionRatio,
    )
  }

  private fun findAllOccurrences(haystack: String, needle: String): List<IntRange> {
    if (needle.isEmpty() || haystack.length < needle.length) return emptyList()
    val results = mutableListOf<IntRange>()
    var searchStart = 0
    while (searchStart <= haystack.length - needle.length) {
      val idx = haystack.indexOf(needle, startIndex = searchStart)
      if (idx < 0) break
      results += idx..(idx + needle.length - 1)
      searchStart = idx + 1
    }
    return results
  }

  private fun chooseBestCandidate(
    fullText: String,
    candidates: List<IntRange>,
    prefix: String,
    suffix: String,
    positionRatio: Float,
    preferPositionRatio: Boolean,
  ): IntRange {
    if (candidates.size == 1) return candidates.first()

    val hasContext = prefix.isNotEmpty() || suffix.isNotEmpty()
    return candidates.maxBy { range ->
      var score = 0.0
      if (hasContext) {
        if (prefix.isNotEmpty()) {
          val actualPrefixStart = (range.first - prefix.length).coerceAtLeast(0)
          val actualPrefix = fullText.substring(actualPrefixStart, range.first)
          score += commonSuffixLength(actualPrefix, prefix) * 10.0
        }
        if (suffix.isNotEmpty()) {
          val actualSuffixEnd = (range.last + 1 + suffix.length).coerceAtMost(fullText.length)
          val actualSuffix = fullText.substring(range.last + 1, actualSuffixEnd)
          score += commonPrefixLength(actualSuffix, suffix) * 10.0
        }
      }
      if (preferPositionRatio) {
        val candidateRatio = range.first.toFloat() / fullText.length.coerceAtLeast(1)
        score -= abs(candidateRatio - positionRatio) * 5.0
      }
      score
    }
  }

  private fun commonPrefixLength(a: String, b: String): Int {
    val limit = minOf(a.length, b.length)
    var i = 0
    while (i < limit && a[i] == b[i]) i++
    return i
  }

  private fun commonSuffixLength(a: String, b: String): Int {
    val limit = minOf(a.length, b.length)
    var i = 0
    while (i < limit && a[a.length - 1 - i] == b[b.length - 1 - i]) i++
    return i
  }

  private data class NormalizedText(val text: String, val origIndices: IntArray)

  private fun normalizeWhitespaceWithMapping(input: String): NormalizedText {
    val builder = StringBuilder(input.length)
    val indices = IntArray(input.length)
    var count = 0
    var lastWasSpace = false

    for (i in input.indices) {
      val ch = input[i]
      if (ch.isWhitespace()) {
        if (!lastWasSpace && count > 0) {
          builder.append(' ')
          indices[count++] = i
          lastWasSpace = true
        }
      } else {
        builder.append(ch)
        indices[count++] = i
        lastWasSpace = false
      }
    }

    if (count > 0 && builder[count - 1] == ' ') {
      builder.deleteAt(count - 1)
      count--
    }

    return NormalizedText(text = builder.toString(), origIndices = indices.copyOf(count))
  }
}
