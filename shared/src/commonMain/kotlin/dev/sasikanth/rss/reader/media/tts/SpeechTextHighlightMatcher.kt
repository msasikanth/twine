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

data class SpeechWordTiming(val range: IntRange, val startFraction: Float, val endFraction: Float)

object SpeechTextHighlightMatcher {

  private const val MAX_ANCHOR_LENGTH = 20
  private const val MIN_ANCHOR_LENGTH = 3
  private val TrailingPunctuation =
    setOf('.', ',', '!', '?', ';', ':', '…', '\'', '"', '”', '’', ')', ']')
  private val SentenceBreakChars = setOf('.', '!', '?', '…')
  private val ClauseBreakChars = setOf('—', '–', ';', ':')
  private val ClosingQuoteOrParenChars = setOf('"', '”', '’', '\'', ')')
  private val ApostropheChars = setOf('\'', '’')
  private val Vowels = setOf('a', 'e', 'i', 'o', 'u', 'y')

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

  fun buildWordTimings(renderedText: String, sentenceRange: IntRange): List<SpeechWordTiming> {
    if (renderedText.isEmpty() || sentenceRange.isEmpty()) return emptyList()
    val rangeStart = sentenceRange.first.coerceIn(0, renderedText.length - 1)
    val rangeEnd = sentenceRange.last.coerceIn(rangeStart, renderedText.length - 1)

    val wordRanges = collectWordRanges(renderedText, rangeStart, rangeEnd)
    if (wordRanges.isEmpty()) return emptyList()

    val weights = FloatArray(wordRanges.size)
    var totalWeight = 0f
    for (i in wordRanges.indices) {
      val wordRange = wordRanges[i]
      val spokenWeight = estimateSpokenWeight(renderedText, wordRange)
      val pauseWeight =
        if (i < wordRanges.lastIndex) {
          estimatePauseWeight(renderedText, wordRange.last + 1, wordRanges[i + 1].first - 1)
        } else {
          0f
        }
      val weight = spokenWeight + pauseWeight
      weights[i] = weight
      totalWeight += weight
    }

    if (totalWeight <= 0f) return emptyList()

    val result = ArrayList<SpeechWordTiming>(wordRanges.size)
    var cursor = 0f
    for (i in wordRanges.indices) {
      val nextCursor =
        if (i == wordRanges.lastIndex) {
          1f
        } else {
          (cursor + weights[i] / totalWeight).coerceIn(cursor, 1f)
        }
      result +=
        SpeechWordTiming(range = wordRanges[i], startFraction = cursor, endFraction = nextCursor)
      cursor = nextCursor
    }
    return result
  }

  fun findActiveWordRange(
    wordTimings: List<SpeechWordTiming>,
    segmentPositionMs: Long,
    speechStartMs: Long,
    speechEndMs: Long,
    segmentDurationMs: Long,
  ): IntRange? {
    val index =
      findActiveWordIndex(
        wordTimings = wordTimings,
        segmentPositionMs = segmentPositionMs,
        speechStartMs = speechStartMs,
        speechEndMs = speechEndMs,
        segmentDurationMs = segmentDurationMs,
      ) ?: return null
    return wordTimings[index].range
  }

  internal fun findActiveWordIndex(
    wordTimings: List<SpeechWordTiming>,
    segmentPositionMs: Long,
    speechStartMs: Long,
    speechEndMs: Long,
    segmentDurationMs: Long,
  ): Int? {
    if (wordTimings.isEmpty()) return null
    val windowStart = speechStartMs.coerceAtLeast(0L)
    val windowEnd =
      if (speechEndMs > windowStart) {
        speechEndMs
      } else {
        segmentDurationMs.coerceAtLeast(windowStart)
      }
    if (windowEnd <= windowStart || segmentPositionMs <= windowStart) return 0
    if (segmentPositionMs >= windowEnd) return wordTimings.lastIndex

    val fraction = (segmentPositionMs - windowStart).toFloat() / (windowEnd - windowStart).toFloat()
    for (i in wordTimings.indices) {
      val timing = wordTimings[i]
      if (fraction < timing.endFraction || i == wordTimings.lastIndex) {
        return i
      }
    }
    return wordTimings.lastIndex
  }

  private fun collectWordRanges(text: String, start: Int, endInclusive: Int): List<IntRange> {
    val ranges = mutableListOf<IntRange>()
    var i = start
    while (i <= endInclusive) {
      if (isBareUrlStart(text, i, endInclusive)) {
        while (i <= endInclusive && !text[i].isWhitespace()) {
          i++
        }
        continue
      }

      if (text[i].isLetterOrDigit()) {
        val tokenStart = i
        i++
        while (i <= endInclusive) {
          val ch = text[i]
          when {
            ch.isLetterOrDigit() -> i++
            ch in ApostropheChars && i + 1 <= endInclusive && text[i + 1].isLetterOrDigit() -> i++
            ch == '.' && text[i - 1].isDigit() && i + 1 <= endInclusive && text[i + 1].isDigit() ->
              i++
            else -> break
          }
        }
        ranges += tokenStart..(i - 1)
      } else {
        i++
      }
    }
    return ranges
  }

  private fun isBareUrlStart(text: String, index: Int, endInclusive: Int): Boolean {
    val remaining = endInclusive - index + 1
    if (remaining < 7) return false
    if (remaining >= 8 && text.startsWith("https://", startIndex = index, ignoreCase = true)) {
      return true
    }
    return text.startsWith("http://", startIndex = index, ignoreCase = true)
  }

  private fun estimateSpokenWeight(text: String, wordRange: IntRange): Float {
    var letterCount = 0
    var digitCount = 0
    var upperLetterCount = 0
    for (i in wordRange) {
      val ch = text[i]
      if (ch.isLetter()) {
        letterCount++
        if (ch.isUpperCase()) {
          upperLetterCount++
        }
      } else if (ch.isDigit()) {
        digitCount++
      }
    }

    val alnumLength = letterCount + digitCount
    if (digitCount == 0 && alnumLength in 2..5 && upperLetterCount == letterCount) {
      return alnumLength * 1.45f
    }

    if (digitCount > 0) {
      return (digitCount * 1.35f + letterCount * 0.45f).coerceAtLeast(1.5f)
    }

    var vowelClusters = 0
    var prevWasVowel = false
    for (i in wordRange) {
      val ch = text[i]
      if (!ch.isLetter()) {
        prevWasVowel = false
        continue
      }
      val isVowel = ch.lowercaseChar() in Vowels
      if (isVowel && !prevWasVowel) {
        vowelClusters++
      }
      prevWasVowel = isVowel
    }

    val lastLetter =
      (wordRange.last downTo wordRange.first)
        .firstOrNull { text[it].isLetter() }
        ?.let { text[it].lowercaseChar() }
    val adjustedClusters =
      if (letterCount >= 4 && vowelClusters > 1 && lastLetter == 'e') {
        vowelClusters - 1
      } else {
        vowelClusters
      }
    val syllables = adjustedClusters.coerceAtLeast(1)
    return syllables * 1.0f + letterCount * 0.16f + 0.35f
  }

  private fun estimatePauseWeight(text: String, gapStart: Int, gapEndInclusive: Int): Float {
    if (gapStart > gapEndInclusive) return 0f
    var sentenceBreak = false
    var clauseBreak = false
    var comma = false
    var closingQuoteOrParen = false
    for (i in gapStart..gapEndInclusive) {
      when (text[i]) {
        in SentenceBreakChars -> sentenceBreak = true
        in ClauseBreakChars -> clauseBreak = true
        ',' -> comma = true
        in ClosingQuoteOrParenChars -> closingQuoteOrParen = true
      }
    }
    var pause = 0f
    if (sentenceBreak) {
      pause += 3.2f
    } else if (clauseBreak) {
      pause += 2.0f
    } else if (comma) {
      pause += 1.3f
    }
    if (closingQuoteOrParen) {
      pause += 0.3f
    }
    return pause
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
