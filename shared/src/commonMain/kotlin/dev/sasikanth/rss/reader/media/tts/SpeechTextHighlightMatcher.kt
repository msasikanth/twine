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

object SpeechTextHighlightMatcher {

  private const val MAX_ANCHOR_LENGTH = 20
  private const val MIN_ANCHOR_LENGTH = 3
  private val TrailingPunctuation =
    setOf('.', ',', '!', '?', ';', ':', '…', '\'', '"', '”', '’', ')', ']')

  fun findHighlightRange(
    renderedText: String,
    leafSegments: List<String>,
    activeSegmentIndexInLeaf: Int,
    fallbackToFullText: Boolean = true,
  ): IntRange? {
    if (renderedText.isEmpty() || activeSegmentIndexInLeaf !in leafSegments.indices) {
      return null
    }

    val (normalizedRendered, origIndices) = normalizeWithMapping(renderedText)
    if (normalizedRendered.isEmpty()) {
      return null
    }

    var searchCursor = 0
    for (i in 0 until activeSegmentIndexInLeaf) {
      val priorNormalized = normalizeAlphanumeric(leafSegments[i])
      if (priorNormalized.isEmpty()) continue
      val match = findNormalizedMatch(normalizedRendered, priorNormalized, searchCursor)
      if (match != null) {
        searchCursor = (match.last + 1).coerceAtMost(normalizedRendered.length)
      }
    }

    val activeNormalized = normalizeAlphanumeric(leafSegments[activeSegmentIndexInLeaf])
    val activeMatch =
      if (activeNormalized.isNotEmpty()) {
        findNormalizedMatch(normalizedRendered, activeNormalized, searchCursor)
      } else {
        null
      }

    if (activeMatch == null) {
      return if (fallbackToFullText) 0..(renderedText.length - 1) else null
    }

    val startOrig = origIndices[activeMatch.first]
    var endOrig = origIndices[activeMatch.last]
    while (endOrig + 1 < renderedText.length && renderedText[endOrig + 1] in TrailingPunctuation) {
      endOrig++
    }
    return startOrig..endOrig
  }

  private fun findNormalizedMatch(haystack: String, needle: String, startIndex: Int): IntRange? {
    if (startIndex >= haystack.length || needle.isEmpty()) return null

    val exact = haystack.indexOf(needle, startIndex)
    if (exact >= 0) {
      return exact..(exact + needle.length - 1)
    }

    if (needle.length < MIN_ANCHOR_LENGTH * 2) return null

    val prefixLength = minOf(MAX_ANCHOR_LENGTH, maxOf(MIN_ANCHOR_LENGTH, needle.length / 3))
    val suffixLength = minOf(MAX_ANCHOR_LENGTH, maxOf(MIN_ANCHOR_LENGTH, needle.length / 3))
    val prefix = needle.substring(0, prefixLength)
    val suffix = needle.substring(needle.length - suffixLength)

    val prefixStart = haystack.indexOf(prefix, startIndex)
    if (prefixStart < 0) return null

    val suffixSearchStart = prefixStart + prefix.length
    val suffixStart = haystack.indexOf(suffix, suffixSearchStart)
    if (suffixStart < 0) {
      return prefixStart..(prefixStart + prefix.length - 1)
    }
    return prefixStart..(suffixStart + suffix.length - 1)
  }

  private fun normalizeWithMapping(input: String): Pair<String, IntArray> {
    val builder = StringBuilder(input.length)
    val mapping = IntArray(input.length)
    var count = 0
    for (i in input.indices) {
      val ch = input[i]
      if (ch.isLetterOrDigit()) {
        builder.append(ch.lowercaseChar())
        mapping[count++] = i
      }
    }
    return builder.toString() to mapping.copyOf(count)
  }

  private fun normalizeAlphanumeric(input: String): String {
    val builder = StringBuilder(input.length)
    for (i in input.indices) {
      val ch = input[i]
      if (ch.isLetterOrDigit()) {
        builder.append(ch.lowercaseChar())
      }
    }
    return builder.toString()
  }
}
