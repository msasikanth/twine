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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.MarkdownParser

class ArticleSpeechTextExtractorTest {

  @Test
  fun cleansMarkdownAndPrependsTitle() {
    val markdown =
      """
      # Ignored Duplicate Heading

      Read more at [Twine](https://example.com) and check ![hero](https://example.com/img.png).

      ```kotlin
      val hidden = 42
      ```

      Here is a bare link https://example.com/raw and **bold** text with &amp; entity.
      """
        .trimIndent()

    val segments =
      ArticleSpeechTextExtractor.extractSegments(
        title = "Hello World",
        markdownContent = markdown,
        fallbackDescription = "",
      )

    assertTrue(segments.first() == "Hello World.")
    val combined = segments.joinToString(" ")
    assertTrue(combined.contains("Read more at Twine"))
    assertTrue(combined.contains("bold text with & entity."))
    assertFalse(combined.contains("hidden = 42"))
    assertFalse(combined.contains("https://"))
    assertFalse(combined.contains("hero"))
    assertFalse(combined.contains("**"))
  }

  @Test
  fun skipsDuplicateTitleWhenFirstParagraphMatches() {
    val segments =
      ArticleSpeechTextExtractor.extractSegments(
        title = "Kotlin 2.4 Released",
        markdownContent = "Kotlin 2.4 Released\n\nThis update brings faster compilation.",
        fallbackDescription = "",
      )

    assertEquals(1, segments.count { it.startsWith("Kotlin 2.4 Released") })
  }

  @Test
  fun preservesAbbreviationsAndDecimalsWhenSplittingSentences() {
    val body =
      "Dr. Smith tested Kotlin 2.4 in the U.S. yesterday. It worked remarkably well for e.g. desktop apps."
    val segments =
      ArticleSpeechTextExtractor.extractSegments(
        title = "",
        markdownContent = body,
        fallbackDescription = "",
      )

    assertEquals(2, segments.size)
    assertEquals("Dr. Smith tested Kotlin 2.4 in the U.S. yesterday.", segments[0])
    assertEquals("It worked remarkably well for e.g. desktop apps.", segments[1])
  }

  @Test
  fun splitsLongSegmentsBelowMaxChunkLength() {
    val longSentence =
      List(25) { "This is clause number $it with extra words" }.joinToString(", ") + "."
    val segments =
      ArticleSpeechTextExtractor.extractSegments(
        title = "",
        markdownContent = longSentence,
        fallbackDescription = "",
      )

    assertTrue(segments.size > 1)
    assertTrue(segments.all { it.length <= 260 })
  }

  @Test
  fun fallsBackToDescriptionWhenMarkdownIsBlank() {
    val segments =
      ArticleSpeechTextExtractor.extractSegments(
        title = "Post",
        markdownContent = "   ",
        fallbackDescription = "<p>Fallback &mdash; readable summary.</p>",
      )

    assertEquals(listOf("Post.", "Fallback — readable summary."), segments)
  }

  @Test
  fun extractSpeechSegmentsMapsAstBlocksAndSkipsCodeFences() {
    val markdown =
      """
      # Section Heading

      First sentence here. Second sentence follows.

      ```kotlin
      val ignored = true
      ```

      > Quoted thought.

      - Bullet one item
      - Bullet two item
      """
        .trimIndent()

    val parser =
      MarkdownParser(
        flavour = GFMFlavourDescriptor(),
        cancellationToken = CancellationToken.NonCancellable,
      )
    val root = parser.buildMarkdownTreeFromString(markdown)

    val segments =
      ArticleSpeechTextExtractor.extractSpeechSegments(
        title = "Article Title",
        markdownNode = root,
        markdownContent = markdown,
        fallbackDescription = "",
      )

    assertEquals("Article Title.", segments.first().text)
    assertIs<ArticleSpeechTarget.Title>(segments.first().target)
    assertFalse(segments.any { it.text.contains("ignored") })

    val headingSegment = segments.first { it.text.contains("Section Heading") }
    val headingTarget = assertIs<ArticleSpeechTarget.MarkdownBlock>(headingSegment.target)
    assertEquals(0, headingTarget.blockIndex)
    assertTrue(headingTarget.blockKey.startsWith("ATX_1:"))

    val paragraphSegments =
      segments.filter {
        val target = it.target as? ArticleSpeechTarget.MarkdownBlock ?: return@filter false
        markdown.substring(target.leafStartOffset, target.leafEndOffset).contains("First sentence")
      }
    assertTrue(paragraphSegments.isNotEmpty())
    val paragraphTarget =
      assertIs<ArticleSpeechTarget.MarkdownBlock>(paragraphSegments.first().target)
    assertEquals(paragraphTarget.leafStartOffset, paragraphTarget.leafStartOffset)
    assertEquals(0, paragraphTarget.segmentIndexInLeaf)

    val quoteSegment = segments.first { it.text.contains("Quoted thought") }
    val quoteTarget = assertIs<ArticleSpeechTarget.MarkdownBlock>(quoteSegment.target)
    assertTrue(quoteTarget.blockKey.startsWith("BLOCK_QUOTE:"))

    val bulletOne = segments.first { it.text.contains("Bullet one item") }
    val bulletTwo = segments.first { it.text.contains("Bullet two item") }
    val bulletOneTarget = assertIs<ArticleSpeechTarget.MarkdownBlock>(bulletOne.target)
    val bulletTwoTarget = assertIs<ArticleSpeechTarget.MarkdownBlock>(bulletTwo.target)
    assertEquals(bulletOneTarget.blockKey, bulletTwoTarget.blockKey)
    assertTrue(bulletOneTarget.leafStartOffset < bulletTwoTarget.leafStartOffset)
  }

  @Test
  fun extractSpeechSegmentsSkipsDuplicateTitleWhenFirstAstLeafMatches() {
    val markdown = "Kotlin 2.4 Released\n\nThis update brings faster compilation."
    val parser =
      MarkdownParser(
        flavour = GFMFlavourDescriptor(),
        cancellationToken = CancellationToken.NonCancellable,
      )
    val root = parser.buildMarkdownTreeFromString(markdown)

    val segments =
      ArticleSpeechTextExtractor.extractSpeechSegments(
        title = "Kotlin 2.4 Released",
        markdownNode = root,
        markdownContent = markdown,
        fallbackDescription = "",
      )

    assertEquals(1, segments.count { it.text.startsWith("Kotlin 2.4 Released") })
    assertIs<ArticleSpeechTarget.MarkdownBlock>(segments.first().target)
  }

  @Test
  fun extractSpeechSegmentsUsesFallbackBodyWhenAstIsNull() {
    val segments =
      ArticleSpeechTextExtractor.extractSpeechSegments(
        title = "Post",
        markdownNode = null,
        markdownContent = "",
        fallbackDescription = "<p>Fallback summary text.</p>",
      )

    assertEquals(2, segments.size)
    assertIs<ArticleSpeechTarget.Title>(segments[0].target)
    assertIs<ArticleSpeechTarget.FallbackBody>(segments[1].target)
  }
}
