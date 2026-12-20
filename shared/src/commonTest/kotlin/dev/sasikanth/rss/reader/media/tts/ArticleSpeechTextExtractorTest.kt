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
import kotlin.test.assertTrue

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
}
