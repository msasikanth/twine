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

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

@Immutable
data class FocusReadingStyle(val enabled: Boolean = false, val dimTail: Boolean = false) {
  companion object {
    val Disabled = FocusReadingStyle()
  }
}

val LocalFocusReading = compositionLocalOf { FocusReadingStyle.Disabled }

internal const val FOCUS_READING_TAIL_ALPHA = 0.78f

internal fun focusReadingBoldLength(letterCount: Int): Int {
  return when {
    letterCount <= 0 -> 0
    letterCount <= 3 -> 1
    else -> (letterCount * 4 + 9) / 10
  }
}

fun AnnotatedString.applyFocusReading(tailColor: Color = Color.Unspecified): AnnotatedString {
  val content = text
  val length = content.length
  if (length == 0) return this

  val skipIntervals = collectSkipIntervals(length)
  val dimTailSpan = if (tailColor.isSpecified) SpanStyle(color = tailColor) else null
  var builder: AnnotatedString.Builder? = null
  var skipCursor = 0
  var index = 0

  while (index < length) {
    while (skipCursor < skipIntervals.size && skipIntervals[skipCursor].end <= index) {
      skipCursor++
    }
    if (skipCursor < skipIntervals.size && index >= skipIntervals[skipCursor].start) {
      index = skipIntervals[skipCursor].end
      continue
    }

    val skipLimit = if (skipCursor < skipIntervals.size) skipIntervals[skipCursor].start else length
    val ch = content[index]

    if (!isFocusReadingLetter(ch)) {
      if (isUrlOrEmailStart(content, index, skipLimit)) {
        index = advancePastToken(content, index, skipLimit)
      } else {
        index++
      }
      continue
    }

    val tokenEnd = findTokenEnd(content, index, skipLimit)
    if (isUrlOrEmailToken(content, index, tokenEnd)) {
      index = tokenEnd
      continue
    }

    val wordStart = index
    var letterCount = 0
    var allUppercase = true
    var hasApostrophe = false
    var cursor = wordStart

    while (cursor < skipLimit) {
      val current = content[cursor]
      if (isFocusReadingLetter(current)) {
        letterCount++
        if (!current.isUpperCase()) {
          allUppercase = false
        }
        cursor++
      } else if (
        isApostrophe(current) && cursor + 1 < skipLimit && isFocusReadingLetter(content[cursor + 1])
      ) {
        hasApostrophe = true
        cursor++
      } else {
        break
      }
    }

    val wordEnd = cursor
    val isShortAcronym = !hasApostrophe && allUppercase && letterCount in 2..4
    if (letterCount > 0 && !isShortAcronym) {
      val boldLetters = focusReadingBoldLength(letterCount)
      var boldEnd = wordStart
      var counted = 0
      while (boldEnd < wordEnd && counted < boldLetters) {
        if (isFocusReadingLetter(content[boldEnd])) {
          counted++
          boldEnd++
        } else {
          break
        }
      }

      if (boldEnd > wordStart) {
        val target = builder ?: AnnotatedString.Builder(this).also { builder = it }
        target.addStyle(BoldLeadSpanStyle, wordStart, boldEnd)
        if (dimTailSpan != null && boldEnd < wordEnd) {
          target.addStyle(dimTailSpan, boldEnd, wordEnd)
        }
      }
    }

    index = wordEnd
  }

  return builder?.toAnnotatedString() ?: this
}

private fun AnnotatedString.collectSkipIntervals(length: Int): List<TextInterval> {
  val links = getLinkAnnotations(0, length)
  val styles = spanStyles
  if (links.isEmpty() && styles.isEmpty()) return emptyList()

  val raw = ArrayList<TextInterval>(links.size + styles.size)
  for (i in links.indices) {
    val range = links[i]
    if (range.start < range.end) {
      raw.add(TextInterval(range.start.coerceAtLeast(0), range.end.coerceAtMost(length)))
    }
  }
  for (i in styles.indices) {
    val range = styles[i]
    val style = range.item
    val shouldSkip =
      style.fontFamily == FontFamily.Monospace ||
        style.background.isSpecified ||
        (style.fontWeight != null && style.fontWeight!! >= FontWeight.SemiBold)
    if (shouldSkip && range.start < range.end) {
      raw.add(TextInterval(range.start.coerceAtLeast(0), range.end.coerceAtMost(length)))
    }
  }

  if (raw.size <= 1) return raw
  raw.sortWith(compareBy({ it.start }, { it.end }))

  val merged = ArrayList<TextInterval>(raw.size)
  var current = raw[0]
  for (i in 1 until raw.size) {
    val next = raw[i]
    if (next.start <= current.end) {
      if (next.end > current.end) {
        current = TextInterval(current.start, next.end)
      }
    } else {
      merged.add(current)
      current = next
    }
  }
  merged.add(current)
  return merged
}

private fun isUrlOrEmailStart(content: String, start: Int, limit: Int): Boolean {
  val ch = content[start]
  if (ch.isWhitespace() || ch == INLINE_OBJECT_REPLACEMENT) return false
  val tokenEnd = findTokenEnd(content, start, limit)
  return isUrlOrEmailToken(content, start, tokenEnd)
}

private fun findTokenEnd(content: String, start: Int, limit: Int): Int {
  var cursor = start
  while (cursor < limit) {
    val ch = content[cursor]
    if (ch.isWhitespace() || ch == INLINE_OBJECT_REPLACEMENT) break
    cursor++
  }
  return cursor
}

private fun advancePastToken(content: String, start: Int, limit: Int): Int {
  val tokenEnd = findTokenEnd(content, start, limit)
  return if (tokenEnd > start) tokenEnd else start + 1
}

private fun isUrlOrEmailToken(content: String, start: Int, end: Int): Boolean {
  var hasWwwPrefix = false
  if (end - start >= 4) {
    hasWwwPrefix =
      (content[start] == 'w' || content[start] == 'W') &&
        (content[start + 1] == 'w' || content[start + 1] == 'W') &&
        (content[start + 2] == 'w' || content[start + 2] == 'W') &&
        content[start + 3] == '.'
  }
  if (hasWwwPrefix) return true

  for (i in start until end) {
    val ch = content[i]
    if (ch == '@') {
      if (i > start && i + 1 < end) return true
    } else if (ch == ':' && i + 2 < end && content[i + 1] == '/' && content[i + 2] == '/') {
      return true
    }
  }
  return false
}

private fun isFocusReadingLetter(ch: Char): Boolean {
  if (!ch.isLetter()) return false
  if (isNonSpacedScriptChar(ch)) return false
  return true
}

private fun isApostrophe(ch: Char): Boolean = ch == '\'' || ch == '\u2019'

private fun isNonSpacedScriptChar(ch: Char): Boolean {
  val code = ch.code
  return code in 0x0E00..0x0E7F ||
    code in 0x0E80..0x0EFF ||
    code in 0x0F00..0x0FFF ||
    code in 0x1000..0x109F ||
    code in 0x1780..0x17FF ||
    code in 0x3040..0x309F ||
    code in 0x30A0..0x30FF ||
    code in 0x31F0..0x31FF ||
    code in 0x3400..0x4DBF ||
    code in 0x4E00..0x9FFF ||
    code in 0xF900..0xFAFF
}

private data class TextInterval(val start: Int, val end: Int)

private const val INLINE_OBJECT_REPLACEMENT = '\uFFFC'
private val BoldLeadSpanStyle = SpanStyle(fontWeight = FontWeight.Bold)
