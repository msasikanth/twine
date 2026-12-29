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

package dev.sasikanth.rss.reader.reader.find

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.MarkdownParser

class ReaderFindMatcherTest {

  private val parser =
    MarkdownParser(
      flavour = GFMFlavourDescriptor(),
      cancellationToken = CancellationToken.NonCancellable,
    )

  @Test
  fun matchesCaseInsensitiveAndDiacriticsWithExactOriginalRanges() {
    val doc =
      ReaderFindDocument(
        listOf(
          ReaderFindLeaf(
            leafKey = "p:1",
            target = ReaderFindTarget.MarkdownBlock(0, "p:1"),
            text = "Visit the Café and try cafe\u0301 in Straße or ﬁnal æther “quote”.",
          )
        )
      )

    val cafeResults = doc.search("cafe")
    assertEquals(2, cafeResults.matches.size)
    val leafText = doc.leaves.single().text
    assertEquals("Café", leafText.substring(cafeResults.matches[0].range))
    assertEquals("cafe\u0301", leafText.substring(cafeResults.matches[1].range))

    val strasseResults = doc.search("strasse")
    assertEquals(1, strasseResults.matches.size)
    assertEquals("Straße", leafText.substring(strasseResults.matches[0].range))

    val finalResults = doc.search("final")
    assertEquals(1, finalResults.matches.size)
    assertEquals("ﬁnal", leafText.substring(finalResults.matches[0].range))

    val aetherResults = doc.search("aether")
    assertEquals(1, aetherResults.matches.size)
    assertEquals("æther", leafText.substring(aetherResults.matches[0].range))

    val quoteResults = doc.search("\"quote\"")
    assertEquals(1, quoteResults.matches.size)
    assertEquals("“quote”", leafText.substring(quoteResults.matches[0].range))
  }

  @Test
  fun indexesHeaderBylineHeadingsParagraphsListsQuotesAlertsTablesAndCode() {
    val markdown =
      """
      ## Needle Heading

      Read [needle text](https://hidden-needle-url.example) here.

      > Quoted needle thought.

      > [!NOTE]
      > Alert needle body.

      - List needle item

      | Col | Val |
      | --- | --- |
      | Cell needle | 42 |

      ```kotlin
      val needleCode = "ok"
      ```

      ```twine-video
      {"src":"https://example.com/needle.mp4","title":"needle video"}
      ```
      """
        .trimIndent()

    val doc =
      ReaderFindDocument.build(
        displayTitle = "Needle Title",
        bylineText = "By Needle Author",
        markdownNode = parser.buildMarkdownTreeFromString(markdown),
        markdownContent = markdown,
        blockImages = false,
      )

    assertFalse(doc.leaves.any { it.text.contains("hidden-needle-url") })
    assertFalse(doc.leaves.any { it.text.contains("needle.mp4") })

    val results = doc.search("needle")
    assertIs<ReaderFindTarget.HeaderTitle>(results.matches[0].target)
    assertIs<ReaderFindTarget.HeaderByline>(results.matches[1].target)
    assertEquals(9, results.matches.size)
    assertTrue(results.matchesByLeafKey.containsKey(READER_FIND_HEADER_TITLE_KEY))
    assertTrue(results.matchesByLeafKey.containsKey(READER_FIND_HEADER_BYLINE_KEY))
    assertTrue(results.matches.any { it.leafKey.startsWith("CELL:") })
    assertTrue(results.matches.any { it.leafKey.startsWith("CODE_FENCE:") })
  }

  @Test
  fun resolvesViewportAwareInitialMatchIndexWithWrapAround() {
    val matches =
      listOf(
        ReaderFindMatch(0, "a", 0..2, ReaderFindTarget.HeaderTitle),
        ReaderFindMatch(1, "b", 0..2, ReaderFindTarget.MarkdownBlock(2, "b")),
        ReaderFindMatch(2, "c", 0..2, ReaderFindTarget.MarkdownBlock(5, "c")),
        ReaderFindMatch(3, "d", 0..2, ReaderFindTarget.MarkdownBlock(9, "d")),
      )
    val resolver: (ReaderFindTarget) -> Int = { target ->
      when (target) {
        ReaderFindTarget.HeaderTitle,
        ReaderFindTarget.HeaderByline -> 0
        is ReaderFindTarget.MarkdownBlock -> target.blockIndex + 1
      }
    }

    assertEquals(0, resolveViewportInitialMatchIndex(matches, resolver, anchorLazyIndex = 0))
    assertEquals(1, resolveViewportInitialMatchIndex(matches, resolver, anchorLazyIndex = 3))
    assertEquals(2, resolveViewportInitialMatchIndex(matches, resolver, anchorLazyIndex = 4))
    assertEquals(0, resolveViewportInitialMatchIndex(matches, resolver, anchorLazyIndex = 20))
    assertEquals(-1, resolveViewportInitialMatchIndex(emptyList(), resolver, anchorLazyIndex = 0))
  }

  @Test
  fun returnsEmptyResultsForBlankQuery() {
    val doc =
      ReaderFindDocument(listOf(ReaderFindLeaf("a", ReaderFindTarget.HeaderTitle, "Hello world")))
    assertEquals(ReaderFindResults.Empty, doc.search(""))
    assertEquals(ReaderFindResults.Empty, doc.search("   "))
  }
}
