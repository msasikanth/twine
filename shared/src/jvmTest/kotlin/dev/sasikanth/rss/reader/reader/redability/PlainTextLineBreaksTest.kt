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

package dev.sasikanth.rss.reader.reader.redability

import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import com.mikepenz.markdown.annotator.DefaultAnnotatorSettings
import com.mikepenz.markdown.annotator.buildMarkdownAnnotatedString
import com.mikepenz.markdown.model.markdownAnnotator
import dev.sasikanth.rss.reader.reader.readability.HtmlReadabilityRunner
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.MarkdownParser

class PlainTextLineBreaksTest {

  private val dispatchersProvider =
    object : DispatchersProvider {
      override val main = Dispatchers.Default
      override val io = Dispatchers.Default
      override val default = Dispatchers.Default
      override val databaseRead = Dispatchers.Default
      override val databaseWrite = Dispatchers.Default
    }

  private val runner = HtmlReadabilityRunner(dispatchersProvider)

  @Test
  fun parseHtml_withYouTubePlainTextDescription_preservesParagraphsLineBreaksAndUrls() = runTest {
    val description =
      """
      They just found something… 

      Hidden somewhere deep on the ocean floor, there’s a famous shipwreck.

      This episode was made possible by AT&T, the official connectivity partner of HUGE* If True. 

      Special thanks to Canadian Geographic Enterprises https://www.youtube.com/@CanGeo 

      Chapters:
      00:00 Can we find a ship lost for 60 years?
      01:42 Who was Ernest Shackleton?
      11:24 :)

      Additional Reading and Watching:
      - Canadian Geographic: https://canadiangeographic.ca/articles/return-to-the-heroic-age/
      - National Geographic Documentary Films, "Endurance": https://www.youtube.com/watch?v=563_lBO3wiY
      - Wikipedia: https://en.wikipedia.org/wiki/Quest_(ship) (see https://example.com/notes).

      Follow along: https://www.youtube.com/cleoabram?sub_confirmation=1
      I <3 history & exploring <https://example.com/deep>
      """
        .trimIndent()

    val result =
      runner.parseHtml(
        link = "https://www.youtube.com/watch?v=mcLOZrgNmsw",
        content = description,
        image = "https://i2.ytimg.com/vi/mcLOZrgNmsw/hqdefault.jpg",
      )

    val markdown = result.content.orEmpty()
    val parser =
      MarkdownParser(
        flavour = GFMFlavourDescriptor(),
        cancellationToken = CancellationToken.NonCancellable,
      )
    val tree = parser.buildMarkdownTreeFromString(markdown as CharSequence)
    val paragraphs = tree.children.filter { it.type == MarkdownElementTypes.PARAGRAPH }

    assertEquals(7, paragraphs.size, "expected 7 distinct paragraphs, got markdown:\n$markdown")

    val settings =
      DefaultAnnotatorSettings(
        linkTextSpanStyle = TextLinkStyles(),
        codeSpanStyle = SpanStyle(),
        annotator = markdownAnnotator(),
        highlightSpanStyle = SpanStyle(),
      )
    val renderedParagraphs =
      paragraphs.map { node ->
        markdown.buildMarkdownAnnotatedString(
          textNode = node,
          style = TextStyle.Default,
          annotatorSettings = settings,
        )
      }

    assertEquals("They just found something…", renderedParagraphs[0].text)
    assertEquals(
      "Hidden somewhere deep on the ocean floor, there’s a famous shipwreck.",
      renderedParagraphs[1].text,
    )
    assertEquals(
      "This episode was made possible by AT&T, the official connectivity partner of HUGE* If True.",
      renderedParagraphs[2].text,
    )

    assertEquals(
      "Chapters:\n00:00 Can we find a ship lost for 60 years?\n01:42 Who was Ernest Shackleton?\n11:24 :)",
      renderedParagraphs[4].text,
    )

    val readingParagraph = renderedParagraphs[5]
    assertEquals(
      listOf(
        "Additional Reading and Watching:",
        "- Canadian Geographic: https://canadiangeographic.ca/articles/return-to-the-heroic-age/",
        "- National Geographic Documentary Films, \"Endurance\": https://www.youtube.com/watch?v=563_lBO3wiY",
        "- Wikipedia: https://en.wikipedia.org/wiki/Quest_(ship) (see https://example.com/notes).",
      ),
      readingParagraph.text.lines(),
    )
    val readingLinks =
      readingParagraph.getLinkAnnotations(0, readingParagraph.length).mapNotNull {
        (it.item as? LinkAnnotation.Url)?.url
      }
    assertEquals(
      listOf(
        "https://canadiangeographic.ca/articles/return-to-the-heroic-age/",
        "https://www.youtube.com/watch?v=563_lBO3wiY",
        "https://en.wikipedia.org/wiki/Quest_(ship)",
        "https://example.com/notes",
      ),
      readingLinks,
    )

    val footerParagraph = renderedParagraphs[6]
    assertEquals(
      "Follow along: https://www.youtube.com/cleoabram?sub_confirmation=1\nI <3 history & exploring <https://example.com/deep>",
      footerParagraph.text,
    )
    val footerLinks =
      footerParagraph.getLinkAnnotations(0, footerParagraph.length).mapNotNull {
        (it.item as? LinkAnnotation.Url)?.url
      }
    assertEquals(
      listOf("https://www.youtube.com/cleoabram?sub_confirmation=1", "https://example.com/deep"),
      footerLinks,
    )
  }

  @Test
  fun parseHtml_withPlainTextWrappedInBodyShell_preservesLineBreaks() = runTest {
    val wrappedPlainText =
      """
      <html>
       <body>
        First paragraph.

      Chapters:
      00:00 Intro
      01:30 Main topic
       </body>
      </html>
      """
        .trimIndent()

    val result = runner.parseHtml(link = "https://example.com/post", content = wrappedPlainText)
    val markdown = result.content.orEmpty()

    assertTrue(markdown.contains("First paragraph.\n\nChapters:"), "got:\n$markdown")
    assertTrue(markdown.contains("Chapters:  \n00:00 Intro  \n01:30 Main topic"), "got:\n$markdown")
  }

  @Test
  fun parseHtml_withRealHtmlParagraphWrapping_doesNotInsertHardLineBreaks() = runTest {
    val html =
      """
      <article>
        <p>First line of a source-wrapped
        HTML paragraph should stay joined on one line.</p>
        <p>Second paragraph.</p>
      </article>
      """
        .trimIndent()

    val result = runner.parseHtml(link = "https://example.com/article", content = html)
    val markdown = result.content.orEmpty()

    assertFalse(markdown.contains("source-wrapped  \n"), "unexpected hard break in:\n$markdown")
    assertTrue(
      markdown.contains(
        "First line of a source-wrapped HTML paragraph should stay joined on one line."
      ),
      "got:\n$markdown",
    )
    assertTrue(markdown.contains("Second paragraph."), "got:\n$markdown")
  }
}
