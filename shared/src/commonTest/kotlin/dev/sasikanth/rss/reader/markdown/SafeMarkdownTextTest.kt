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
import coil3.size.Dimension
import coil3.size.Size
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.MarkdownParser

class SafeMarkdownTextTest {

  private val parser = MarkdownParser(GFMFlavourDescriptor())

  @Test
  fun collectImageNodesReturnsEmptyForTextAndLinkParagraphs() {
    val content = "Hello **world** with a [link](https://example.com) and `inline code`."
    val tree = parser.buildMarkdownTreeFromString(content)

    assertTrue(collectImageNodes(tree).isEmpty())
  }

  @Test
  fun collectImageNodesFindsInlineImagesInParagraph() {
    val content =
      "Paragraph with ![first](https://example.com/1.png) and ![second](https://example.com/2.png)."
    val tree = parser.buildMarkdownTreeFromString(content)

    assertEquals(2, collectImageNodes(tree).size)
  }

  @Test
  fun markdownInlineImageUsesHighResBoundAndDistinctMemoryCacheKey() {
    val url = "https://example.com/chart.png"

    assertEquals(Size(2048, Dimension.Undefined), MarkdownImageSize)
    assertEquals("https://example.com/chart.png#reader_inline", inlineImageMemoryCacheKey(url))
    assertNotEquals(url, inlineImageMemoryCacheKey(url))
  }

  @Test
  fun chunkCodeAnnotatedStringReturnsSingleInstanceForShortCode() {
    val code = AnnotatedString("val a = 1\nval b = 2")
    val chunks = chunkCodeAnnotatedString(code, maxLinesPerChunk = 25, maxCharsPerChunk = 1500)

    assertEquals(1, chunks.size)
    assertSame(code, chunks[0])
  }

  @Test
  fun chunkCodeAnnotatedStringSplitsByLineCountAndRebasesSpans() {
    val code = buildAnnotatedString {
      val lines = (1..6).map { "line $it" }
      append(lines.joinToString("\n"))
      addStyle(SpanStyle(color = Color.Red), start = 0, end = length)
    }

    val chunks =
      chunkCodeAnnotatedString(
        code,
        maxLinesPerChunk = 2,
        maxCharsPerChunk = 1000,
        maxLineLength = 500,
      )

    assertEquals(3, chunks.size)
    assertEquals(code.text, chunks.joinToString("\n") { it.text })
    chunks.forEach { chunk ->
      assertEquals(1, chunk.spanStyles.size)
      assertEquals(0, chunk.spanStyles[0].start)
      assertEquals(chunk.length, chunk.spanStyles[0].end)
      assertEquals(Color.Red, chunk.spanStyles[0].item.color)
    }
  }

  @Test
  fun chunkCodeAnnotatedStringSplitsUltraLongLineWithoutSplittingSurrogatePairs() {
    val longLine = "a".repeat(9) + "\uD83D\uDE80" + "b".repeat(10)
    val annotated = AnnotatedString(longLine)

    val chunks =
      chunkCodeAnnotatedString(
        annotated,
        maxLinesPerChunk = 25,
        maxCharsPerChunk = 1500,
        maxLineLength = 10,
      )

    assertTrue(chunks.size >= 2)
    assertTrue(chunks.all { it.length <= 10 })
    assertEquals(longLine, chunks.joinToString("") { it.text })
    assertTrue(chunks.none { it.text.last().isHighSurrogate() || it.text.first().isLowSurrogate() })
  }

  @Test
  fun chunkMarkdownAnnotatedStringReturnsSingleInstanceWhenWithinLimit() {
    val text = AnnotatedString("Short paragraph.")
    val chunks = chunkMarkdownAnnotatedString(text, maxCharsPerChunk = 100)

    assertEquals(1, chunks.size)
    assertSame(text, chunks[0])
  }

  @Test
  fun chunkMarkdownAnnotatedStringSplitsAtWhitespaceAndPreservesLinks() {
    val text = buildAnnotatedString {
      append("First sentence here. ")
      append("Second sentence with ")
      pushLink(LinkAnnotation.Url("https://example.com"))
      append("very-important-link-text")
      pop()
      append(" and trailing words after it.")
    }

    val chunks = chunkMarkdownAnnotatedString(text, maxCharsPerChunk = 50)

    assertTrue(chunks.size >= 2)
    assertTrue(
      chunks.any { chunk ->
        chunk.text.contains("very-important-link-text") &&
          chunk.getLinkAnnotations(0, chunk.length).any {
            (it.item as? LinkAnnotation.Url)?.url == "https://example.com" &&
              chunk.text.substring(it.start, it.end) == "very-important-link-text"
          }
      }
    )
  }

  @Test
  fun chunkMarkdownAnnotatedStringHandlesUninterruptedTokenWithoutDroppingChars() {
    val token = "x".repeat(19) + "\uD83D\uDE80" + "y".repeat(20)
    val annotated = AnnotatedString(token)

    val chunks = chunkMarkdownAnnotatedString(annotated, maxCharsPerChunk = 20)

    assertTrue(chunks.size >= 2)
    assertEquals(token, chunks.joinToString("") { it.text })
    assertTrue(chunks.none { it.text.last().isHighSurrogate() || it.text.first().isLowSurrogate() })
  }

  @Test
  fun resolveHighlightSegmentCornersRoundsOnlyStartAndEndForMultiLineLtr() {
    val radius = 12f

    val single =
      resolveHighlightSegmentCorners(
        segmentCount = 1,
        index = 0,
        isRtl = false,
        cornerRadiusPx = radius,
      )
    assertEquals(HighlightSegmentCorners(radius, radius, radius, radius), single)

    val first =
      resolveHighlightSegmentCorners(
        segmentCount = 3,
        index = 0,
        isRtl = false,
        cornerRadiusPx = radius,
      )
    assertEquals(
      HighlightSegmentCorners(
        topLeft = radius,
        topRight = 0f,
        bottomRight = 0f,
        bottomLeft = radius,
      ),
      first,
    )

    val middle =
      resolveHighlightSegmentCorners(
        segmentCount = 3,
        index = 1,
        isRtl = false,
        cornerRadiusPx = radius,
      )
    assertEquals(HighlightSegmentCorners(0f, 0f, 0f, 0f), middle)
    assertTrue(middle.isUnrounded)

    val last =
      resolveHighlightSegmentCorners(
        segmentCount = 3,
        index = 2,
        isRtl = false,
        cornerRadiusPx = radius,
      )
    assertEquals(
      HighlightSegmentCorners(
        topLeft = 0f,
        topRight = radius,
        bottomRight = radius,
        bottomLeft = 0f,
      ),
      last,
    )
  }

  @Test
  fun resolveHighlightSegmentCornersMirrorsStartAndEndForRtl() {
    val radius = 12f

    val first =
      resolveHighlightSegmentCorners(
        segmentCount = 2,
        index = 0,
        isRtl = true,
        cornerRadiusPx = radius,
      )
    assertEquals(
      HighlightSegmentCorners(
        topLeft = 0f,
        topRight = radius,
        bottomRight = radius,
        bottomLeft = 0f,
      ),
      first,
    )

    val last =
      resolveHighlightSegmentCorners(
        segmentCount = 2,
        index = 1,
        isRtl = true,
        cornerRadiusPx = radius,
      )
    assertEquals(
      HighlightSegmentCorners(
        topLeft = radius,
        topRight = 0f,
        bottomRight = 0f,
        bottomLeft = radius,
      ),
      last,
    )
  }

  @Test
  fun resolveHighlightSegmentCornersRespectsChunkBoundaryFlags() {
    val radius = 12f

    val openEnd =
      resolveHighlightSegmentCorners(
        segmentCount = 1,
        index = 0,
        isRtl = false,
        cornerRadiusPx = radius,
        roundStart = true,
        roundEnd = false,
      )
    assertEquals(
      HighlightSegmentCorners(
        topLeft = radius,
        topRight = 0f,
        bottomRight = 0f,
        bottomLeft = radius,
      ),
      openEnd,
    )

    val openBoth =
      resolveHighlightSegmentCorners(
        segmentCount = 1,
        index = 0,
        isRtl = false,
        cornerRadiusPx = radius,
        roundStart = false,
        roundEnd = false,
      )
    assertTrue(openBoth.isUnrounded)
  }
}
