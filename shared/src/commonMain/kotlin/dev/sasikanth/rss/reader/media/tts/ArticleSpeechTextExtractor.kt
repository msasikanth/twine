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

package dev.sasikanth.rss.reader.media.tts

import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode

sealed interface ArticleSpeechTarget {
  data object Title : ArticleSpeechTarget

  data class MarkdownBlock(
    val blockKey: String,
    val blockIndex: Int,
    val leafStartOffset: Int,
    val leafEndOffset: Int,
    val leafSegments: List<String>,
    val segmentIndexInLeaf: Int,
  ) : ArticleSpeechTarget

  data object FallbackBody : ArticleSpeechTarget
}

data class ArticleSpeechSegment(val index: Int, val text: String, val target: ArticleSpeechTarget)

object ArticleSpeechTextExtractor {

  private const val MIN_SEGMENT_CHARS = 40
  private const val MAX_SEGMENT_CHARS = 260

  private val FencedCodeBlockRegex = Regex("```[\\s\\S]*?```|~~~[\\s\\S]*?~~~")
  private val MarkdownImageRegex = Regex("!\\[[^\\]]*]\\([^)]*\\)")
  private val MarkdownLinkRegex = Regex("\\[([^\\]]+)]\\([^)]+\\)")
  private val InlineCodeRegex = Regex("`([^`]+)`")
  private val BareUrlRegex = Regex("https?://\\S+")
  private val HtmlBlockEndRegex =
    Regex("</?(?:p|div|br|li|tr|h[1-6]|blockquote)(?:\\s[^>]*)?/?>", RegexOption.IGNORE_CASE)
  private val HtmlTagRegex = Regex("<[^>]+>")
  private val HorizontalRuleRegex = Regex("^\\s*(?:[-*_]\\s*){3,}$", RegexOption.MULTILINE)
  private val LeadingHeadingRegex = Regex("^\\s{0,3}#{1,6}\\s+", RegexOption.MULTILINE)
  private val LeadingQuoteOrListRegex =
    Regex("^\\s*(?:>+\\s*|[-*+•]\\s+|\\d+[.)]\\s+)", RegexOption.MULTILINE)
  private val EmphasisMarkersRegex = Regex("[*_~]{1,3}")
  private val NumericHtmlEntityRegex = Regex("&#(\\d+);")
  private val HexHtmlEntityRegex = Regex("&#[xX]([0-9a-fA-F]+);")
  private val ParagraphSplitRegex = Regex("\\n{2,}")
  private val MultiWhitespaceRegex = Regex("\\s+")
  private val SentenceBreakRegex = Regex("(?<=[.!?…])\\s+")

  private val Abbreviations =
    setOf(
      "mr.",
      "mrs.",
      "ms.",
      "dr.",
      "prof.",
      "sr.",
      "jr.",
      "st.",
      "vs.",
      "etc.",
      "e.g.",
      "i.e.",
      "u.s.",
      "u.k.",
      "u.n.",
      "no.",
      "vol.",
      "fig.",
      "approx.",
      "inc.",
      "ltd.",
      "co.",
    )

  fun extractSegments(
    title: String,
    markdownContent: String,
    fallbackDescription: String,
  ): List<String> {
    val bodySource = markdownContent.takeIf { it.isNotBlank() } ?: fallbackDescription
    val cleanTitle = cleanInlineText(title)
    val paragraphs = cleanBodyParagraphs(bodySource)

    val segments = mutableListOf<String>()
    val firstParagraph = paragraphs.firstOrNull()
    val titleAlreadyIncluded =
      cleanTitle.isNotBlank() &&
        firstParagraph != null &&
        firstParagraph.normalizeForComparison().startsWith(cleanTitle.normalizeForComparison())

    if (cleanTitle.isNotBlank() && !titleAlreadyIncluded) {
      segments += ensureSentenceEnding(cleanTitle)
    }

    for (paragraph in paragraphs) {
      val sentences = splitIntoSentences(paragraph)
      val merged = mergeShortFragments(sentences)
      for (sentence in merged) {
        segments += splitLongSegment(sentence)
      }
    }

    return segments.map { it.trim() }.filter { it.isNotBlank() }
  }

  fun extractSpeechSegments(
    title: String,
    markdownNode: ASTNode?,
    markdownContent: String,
    fallbackDescription: String,
  ): List<ArticleSpeechSegment> {
    if (markdownNode == null || markdownContent.isBlank()) {
      val cleanTitle = cleanInlineText(title)
      val bodySource = markdownContent.takeIf { it.isNotBlank() } ?: fallbackDescription
      val paragraphs = cleanBodyParagraphs(bodySource)
      val firstParagraph = paragraphs.firstOrNull()
      val titleAlreadyIncluded =
        cleanTitle.isNotBlank() &&
          firstParagraph != null &&
          firstParagraph.normalizeForComparison().startsWith(cleanTitle.normalizeForComparison())

      val allTexts =
        extractSegments(
          title = title,
          markdownContent = markdownContent,
          fallbackDescription = fallbackDescription,
        )
      val hasPrependedTitle = cleanTitle.isNotBlank() && !titleAlreadyIncluded
      return allTexts.mapIndexed { index, text ->
        val target =
          if (hasPrependedTitle && index == 0) {
            ArticleSpeechTarget.Title
          } else {
            ArticleSpeechTarget.FallbackBody
          }
        ArticleSpeechSegment(index = index, text = text, target = target)
      }
    }

    val cleanTitle = cleanInlineText(title)
    data class LeafExtraction(
      val blockKey: String,
      val blockIndex: Int,
      val leafNode: ASTNode,
      val firstParagraph: String,
      val leafSegments: List<String>,
    )

    val leaves = mutableListOf<LeafExtraction>()
    markdownNode.children.forEachIndexed { blockIndex, childNode ->
      val blockKey = "${childNode.type.name}:${childNode.startOffset}:${childNode.endOffset}"
      val speakableNodes = collectSpeakableLeaves(childNode)
      for (leafNode in speakableNodes) {
        val start = leafNode.startOffset.coerceIn(0, markdownContent.length)
        val end = leafNode.endOffset.coerceIn(start, markdownContent.length)
        val rawSlice = markdownContent.substring(start, end)
        val cleanedParagraphs = cleanBodyParagraphs(rawSlice)
        if (cleanedParagraphs.isEmpty()) continue

        val leafSegments = mutableListOf<String>()
        for (paragraph in cleanedParagraphs) {
          val sentences = splitIntoSentences(paragraph)
          val merged = mergeShortFragments(sentences)
          for (sentence in merged) {
            leafSegments += splitLongSegment(sentence)
          }
        }
        val trimmedSegments = leafSegments.map { it.trim() }.filter { it.isNotBlank() }
        if (trimmedSegments.isEmpty()) continue

        leaves +=
          LeafExtraction(
            blockKey = blockKey,
            blockIndex = blockIndex,
            leafNode = leafNode,
            firstParagraph = cleanedParagraphs.first(),
            leafSegments = trimmedSegments,
          )
      }
    }

    val result = mutableListOf<ArticleSpeechSegment>()
    val firstParagraph = leaves.firstOrNull()?.firstParagraph
    val titleAlreadyIncluded =
      cleanTitle.isNotBlank() &&
        firstParagraph != null &&
        firstParagraph.normalizeForComparison().startsWith(cleanTitle.normalizeForComparison())

    if (cleanTitle.isNotBlank() && !titleAlreadyIncluded) {
      result +=
        ArticleSpeechSegment(
          index = result.size,
          text = ensureSentenceEnding(cleanTitle),
          target = ArticleSpeechTarget.Title,
        )
    }

    for (leaf in leaves) {
      leaf.leafSegments.forEachIndexed { segmentIndexInLeaf, segmentText ->
        result +=
          ArticleSpeechSegment(
            index = result.size,
            text = segmentText,
            target =
              ArticleSpeechTarget.MarkdownBlock(
                blockKey = leaf.blockKey,
                blockIndex = leaf.blockIndex,
                leafStartOffset = leaf.leafNode.startOffset,
                leafEndOffset = leaf.leafNode.endOffset,
                leafSegments = leaf.leafSegments,
                segmentIndexInLeaf = segmentIndexInLeaf,
              ),
          )
      }
    }

    return result
  }

  private fun collectSpeakableLeaves(node: ASTNode): List<ASTNode> {
    return when (node.type) {
      MarkdownElementTypes.CODE_FENCE,
      MarkdownElementTypes.CODE_BLOCK,
      MarkdownTokenTypes.HORIZONTAL_RULE,
      MarkdownElementTypes.LINK_DEFINITION,
      MarkdownTokenTypes.EOL,
      MarkdownTokenTypes.WHITE_SPACE -> emptyList()
      MarkdownElementTypes.BLOCK_QUOTE,
      MarkdownElementTypes.UNORDERED_LIST,
      MarkdownElementTypes.ORDERED_LIST -> node.children.flatMap(::collectSpeakableLeaves)
      MarkdownElementTypes.LIST_ITEM -> {
        val childLeaves = node.children.flatMap(::collectSpeakableLeaves)
        childLeaves.ifEmpty { listOf(node) }
      }
      else -> listOf(node)
    }
  }

  private fun cleanBodyParagraphs(raw: String): List<String> {
    if (raw.isBlank()) return emptyList()

    val stripped =
      raw
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .replace(FencedCodeBlockRegex, "\n\n")
        .replace(MarkdownImageRegex, "")
        .replace(MarkdownLinkRegex, "$1")
        .replace(InlineCodeRegex, "$1")
        .replace(HtmlBlockEndRegex, "\n\n")
        .replace(HtmlTagRegex, "")
        .let(::decodeHtmlEntities)
        .replace(BareUrlRegex, "")
        .replace(HorizontalRuleRegex, "\n\n")
        .replace(LeadingHeadingRegex, "")
        .replace(LeadingQuoteOrListRegex, "")
        .replace(EmphasisMarkersRegex, "")

    return stripped
      .split(ParagraphSplitRegex)
      .map { it.replace(MultiWhitespaceRegex, " ").trim() }
      .filter { it.any { ch -> ch.isLetterOrDigit() } }
  }

  private fun cleanInlineText(raw: String): String {
    if (raw.isBlank()) return ""
    return raw
      .replace(MarkdownImageRegex, "")
      .replace(MarkdownLinkRegex, "$1")
      .replace(InlineCodeRegex, "$1")
      .replace(HtmlTagRegex, "")
      .let(::decodeHtmlEntities)
      .replace(BareUrlRegex, "")
      .replace(EmphasisMarkersRegex, "")
      .replace(MultiWhitespaceRegex, " ")
      .trim()
  }

  private fun splitIntoSentences(paragraph: String): List<String> {
    val roughParts = paragraph.split(SentenceBreakRegex)
    if (roughParts.size <= 1) return listOf(paragraph)

    val result = mutableListOf<String>()
    val current = StringBuilder()

    for (part in roughParts) {
      val trimmed = part.trim()
      if (trimmed.isEmpty()) continue

      if (current.isEmpty()) {
        current.append(trimmed)
      } else {
        val lastWord = current.toString().substringAfterLast(' ').lowercase()
        val isAbbreviation =
          lastWord in Abbreviations ||
            (lastWord.length == 2 && lastWord[0].isLetter() && lastWord[1] == '.')
        val endsWithDecimal =
          current.length >= 2 &&
            current[current.length - 1] == '.' &&
            current[current.length - 2].isDigit() &&
            trimmed.first().isDigit()

        if (isAbbreviation || endsWithDecimal) {
          current.append(' ').append(trimmed)
        } else {
          result += current.toString()
          current.clear()
          current.append(trimmed)
        }
      }
    }

    if (current.isNotEmpty()) {
      result += current.toString()
    }
    return result
  }

  private fun mergeShortFragments(sentences: List<String>): List<String> {
    if (sentences.size <= 1) return sentences

    val merged = mutableListOf<String>()
    val buffer = StringBuilder()

    for (sentence in sentences) {
      if (buffer.isEmpty()) {
        buffer.append(sentence)
      } else if (
        buffer.length < MIN_SEGMENT_CHARS &&
          buffer.length + 1 + sentence.length <= MAX_SEGMENT_CHARS
      ) {
        buffer.append(' ').append(sentence)
      } else {
        merged += buffer.toString()
        buffer.clear()
        buffer.append(sentence)
      }
    }

    if (buffer.isNotEmpty()) {
      val remaining = buffer.toString()
      if (
        remaining.length < MIN_SEGMENT_CHARS &&
          merged.isNotEmpty() &&
          merged.last().length + 1 + remaining.length <= MAX_SEGMENT_CHARS
      ) {
        merged[merged.lastIndex] = "${merged.last()} $remaining"
      } else {
        merged += remaining
      }
    }

    return merged
  }

  private fun splitLongSegment(text: String): List<String> {
    if (text.length <= MAX_SEGMENT_CHARS) return listOf(text)

    val chunks = mutableListOf<String>()
    var remaining = text.trim()

    while (remaining.length > MAX_SEGMENT_CHARS) {
      val window = remaining.substring(0, MAX_SEGMENT_CHARS)
      val splitIndex =
        maxOf(
            window.lastIndexOf("; "),
            window.lastIndexOf(": "),
            window.lastIndexOf(" — "),
            window.lastIndexOf(", "),
          )
          .takeIf { it >= MAX_SEGMENT_CHARS / 3 }
          ?.let { index ->
            when {
              window.startsWith(" — ", index) -> index + 3
              else -> index + 1
            }
          } ?: window.lastIndexOf(' ').takeIf { it >= MAX_SEGMENT_CHARS / 3 } ?: MAX_SEGMENT_CHARS

      chunks += remaining.substring(0, splitIndex).trim()
      remaining = remaining.substring(splitIndex).trim()
    }

    if (remaining.isNotEmpty()) {
      chunks += remaining
    }

    return chunks
  }

  private fun decodeHtmlEntities(text: String): String {
    if (!text.contains('&')) return text
    var result =
      text
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")
        .replace("&ndash;", "–")
        .replace("&mdash;", "—")
        .replace("&hellip;", "…")
        .replace("&lsquo;", "'")
        .replace("&rsquo;", "'")
        .replace("&ldquo;", "\"")
        .replace("&rdquo;", "\"")
        .replace("\u00A0", " ")
        .replace("\u200B", "")
        .replace("\uFEFF", "")

    if (result.contains("&#")) {
      result =
        NumericHtmlEntityRegex.replace(result) { match ->
          match.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: match.value
        }
      result =
        HexHtmlEntityRegex.replace(result) { match ->
          match.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: match.value
        }
    }

    return result
  }

  private fun ensureSentenceEnding(text: String): String {
    val lastChar = text.last()
    return if (lastChar == '.' || lastChar == '!' || lastChar == '?' || lastChar == '…') {
      text
    } else {
      "$text."
    }
  }

  private fun String.normalizeForComparison(): String =
    lowercase().replace(MultiWhitespaceRegex, " ").trimEnd('.', '!', '?', '…', ':', ' ')
}
