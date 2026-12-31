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

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.measureTime

class FocusReadingTest {

  @Test
  fun boldLengthMatchesExpectedCurve() {
    assertEquals(0, focusReadingBoldLength(0))
    assertEquals(1, focusReadingBoldLength(1))
    assertEquals(1, focusReadingBoldLength(2))
    assertEquals(1, focusReadingBoldLength(3))
    assertEquals(2, focusReadingBoldLength(4))
    assertEquals(2, focusReadingBoldLength(5))
    assertEquals(3, focusReadingBoldLength(6))
    assertEquals(3, focusReadingBoldLength(7))
    assertEquals(4, focusReadingBoldLength(8))
    assertEquals(4, focusReadingBoldLength(9))
    assertEquals(4, focusReadingBoldLength(10))
    assertEquals(5, focusReadingBoldLength(11))
    assertEquals(5, focusReadingBoldLength(12))
  }

  @Test
  fun emptyStringReturnsSameInstance() {
    val empty = AnnotatedString("")
    assertSame(empty, empty.applyFocusReading(Color.Black.copy(alpha = 0.78f)))
  }

  @Test
  fun preservesTextAndHandlesContractionsAndHyphens() {
    val source = AnnotatedString("Don't skip cross-platform reading!")
    val result = source.applyFocusReading()

    assertEquals(source.text, result.text)
    val boldWords =
      result.spanStyles
        .filter { it.item.fontWeight == FontWeight.Bold }
        .map { result.text.substring(it.start, it.end) }

    assertEquals(listOf("Do", "sk", "cr", "plat", "rea"), boldWords)
  }

  @Test
  fun apostropheInsideWordDoesNotConsumeBoldLead() {
    val source = AnnotatedString("it's")
    val result = source.applyFocusReading()
    val boldRanges =
      result.spanStyles.filter { it.item.fontWeight == FontWeight.Bold }.sortedBy { it.start }

    assertEquals(1, boldRanges.size)
    assertEquals("i", result.text.substring(boldRanges[0].start, boldRanges[0].end))
  }

  @Test
  fun skipsNumbersUrlsEmailsInlineObjectAndNonSpacedScripts() {
    val source =
      AnnotatedString(
        "2026 https://example.com/test www.twine.app user@example.com \uFFFC 日本語 ภาษาไทย Hello"
      )
    val result = source.applyFocusReading()

    assertEquals(source.text, result.text)
    val boldWords =
      result.spanStyles
        .filter { it.item.fontWeight == FontWeight.Bold }
        .map { result.text.substring(it.start, it.end) }

    assertEquals(listOf("He"), boldWords)
  }

  @Test
  fun skipsShortAllCapsAcronymsButStylesSingleLettersAndLongUppercase() {
    val source = AnnotatedString("I use AI, AWS, UTC, and NASA for BREAKING news")
    val result = source.applyFocusReading()

    val boldWords =
      result.spanStyles
        .filter { it.item.fontWeight == FontWeight.Bold }
        .sortedBy { it.start }
        .map { result.text.substring(it.start, it.end) }

    assertEquals(listOf("I", "u", "a", "f", "BREA", "ne"), boldWords)
  }

  @Test
  fun skipsLinksMonospaceBackgroundAndExistingBoldSpans() {
    val source = buildAnnotatedString {
      append("Before ")
      pushLink(LinkAnnotation.Url("https://example.com"))
      append("linked")
      pop()
      append(" ")
      pushStyle(SpanStyle(fontFamily = FontFamily.Monospace))
      append("code")
      pop()
      append(" ")
      pushStyle(SpanStyle(background = Color.Yellow))
      append("mark")
      pop()
      append(" ")
      pushStyle(SpanStyle(fontWeight = FontWeight.SemiBold))
      append("semi")
      pop()
      append(" ")
      pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
      append("strong")
      pop()
      append(" after")
    }

    val result = source.applyFocusReading()
    val boldRanges =
      result.spanStyles.filter { it.item.fontWeight == FontWeight.Bold }.sortedBy { it.start }
    val boldSubstrings = boldRanges.map { result.text.substring(it.start, it.end) }

    assertEquals(listOf("Bef", "strong", "af"), boldSubstrings)
  }

  @Test
  fun baseNormalParagraphStyleIsNotSkipped() {
    val source = buildAnnotatedString {
      pushStyle(SpanStyle(fontWeight = FontWeight.Normal, color = Color.Black))
      append("Paragraph words remain styled")
      pop()
    }

    val result = source.applyFocusReading()
    val boldSubstrings =
      result.spanStyles
        .filter { it.item.fontWeight == FontWeight.Bold }
        .map { result.text.substring(it.start, it.end) }

    assertEquals(listOf("Para", "wo", "rem", "sty"), boldSubstrings)
  }

  @Test
  fun tailColorEmittedOnlyWhenSpecified() {
    val source = AnnotatedString("Focus reading")
    val tailColor = Color.Black.copy(alpha = FOCUS_READING_TAIL_ALPHA)

    val withDim = source.applyFocusReading(tailColor)
    val dimSubstrings =
      withDim.spanStyles
        .filter { it.item.color == tailColor }
        .map { withDim.text.substring(it.start, it.end) }
    assertEquals(listOf("cus", "ding"), dimSubstrings)

    val withoutDim = source.applyFocusReading(Color.Unspecified)
    assertTrue(withoutDim.spanStyles.none { it.item.color != Color.Unspecified })
  }

  @Test
  fun transformsFiveThousandWordsQuickly() {
    val sampleParagraph =
      "Researchers discovered that clear visual anchors along the opening letters of prose " +
        "words help some readers maintain steady momentum across dense technical articles. "
    val text = buildString { repeat(250) { append(sampleParagraph) } }
    val source = AnnotatedString(text)
    val tailColor = Color.Black.copy(alpha = FOCUS_READING_TAIL_ALPHA)

    val elapsed = measureTime {
      val transformed = source.applyFocusReading(tailColor)
      assertEquals(source.text.length, transformed.text.length)
      assertTrue(transformed.spanStyles.isNotEmpty())
    }

    println("FocusReading 5k-word transform elapsed: ${elapsed.inWholeMicroseconds / 1000.0} ms")
    assertTrue(elapsed.inWholeMilliseconds < 250, "Expected transform < 250ms, was $elapsed")
  }
}
