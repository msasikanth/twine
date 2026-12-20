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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SpeechTextHighlightMatcherTest {

  @Test
  fun matchesExactSentenceAndIncludesTrailingPunctuation() {
    val rendered =
      "First sentence is long enough to avoid merging with others. Second sentence is also long enough to stand completely on its own!"
    val leafSegments =
      listOf(
        "First sentence is long enough to avoid merging with others.",
        "Second sentence is also long enough to stand completely on its own!",
      )

    val range0 = SpeechTextHighlightMatcher.findHighlightRange(rendered, leafSegments, 0)
    assertNotNull(range0)
    assertEquals(leafSegments[0], rendered.substring(range0.first, range0.last + 1))

    val range1 = SpeechTextHighlightMatcher.findHighlightRange(rendered, leafSegments, 1)
    assertNotNull(range1)
    assertEquals(leafSegments[1], rendered.substring(range1.first, range1.last + 1))
  }

  @Test
  fun distinguishesDuplicateSentencesSequentially() {
    val sentence = "This exact sentence repeats twice inside the same paragraph."
    val rendered = "$sentence $sentence"
    val leafSegments = listOf(sentence, sentence)

    val first = SpeechTextHighlightMatcher.findHighlightRange(rendered, leafSegments, 0)
    val second = SpeechTextHighlightMatcher.findHighlightRange(rendered, leafSegments, 1)
    assertNotNull(first)
    assertNotNull(second)
    assertEquals(0, first.first)
    assertTrue(second.first > first.last)
    assertEquals(sentence, rendered.substring(second.first, second.last + 1))
  }

  @Test
  fun matchesAcrossFormattedTextAndEntities() {
    val rendered = "Read more at Twine’s blog & check “bold code” right now."
    val leafSegments = listOf("Read more at Twine's blog & check \"bold code\" right now.")

    val range = SpeechTextHighlightMatcher.findHighlightRange(rendered, leafSegments, 0)
    assertNotNull(range)
    assertEquals(rendered, rendered.substring(range.first, range.last + 1))
  }

  @Test
  fun matchesSentenceWithStrippedBareUrlUsingAnchors() {
    val rendered = "Visit https://example.com/some/very/long/path to learn more today."
    val leafSegments = listOf("Visit to learn more today.")

    val range = SpeechTextHighlightMatcher.findHighlightRange(rendered, leafSegments, 0)
    assertNotNull(range)
    assertEquals(rendered, rendered.substring(range.first, range.last + 1))
  }

  @Test
  fun handlesEmptyAndOutOfBoundsSafely() {
    assertNull(SpeechTextHighlightMatcher.findHighlightRange("", listOf("Hello"), 0))
    assertNull(SpeechTextHighlightMatcher.findHighlightRange("Hello world.", emptyList(), 0))
    assertNull(SpeechTextHighlightMatcher.findHighlightRange("Hello world.", listOf("Hello"), 3))
    assertNull(
      SpeechTextHighlightMatcher.findHighlightRange(
        renderedText = "Unrelated paragraph text.",
        leafSegments = listOf("Completely missing sentence."),
        activeSegmentIndexInLeaf = 0,
        fallbackToFullText = false,
      )
    )
    assertEquals(
      0..("Unrelated paragraph text.".length - 1),
      SpeechTextHighlightMatcher.findHighlightRange(
        renderedText = "Unrelated paragraph text.",
        leafSegments = listOf("Completely missing sentence."),
        activeSegmentIndexInLeaf = 0,
        fallbackToFullText = true,
      ),
    )
  }
}
