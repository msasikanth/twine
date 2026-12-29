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

package dev.sasikanth.rss.reader.reader.highlights

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.core.model.local.HighlightContentSource
import dev.sasikanth.rss.reader.core.model.local.PostHighlight
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.MarkdownParser

class ReaderHighlightMatcherTest {

  private val parser =
    MarkdownParser(
      flavour = GFMFlavourDescriptor(),
      cancellationToken = CancellationToken.NonCancellable,
    )
  private val now = Instant.fromEpochMilliseconds(0)

  private fun parseDoc(markdown: String): ReaderAnnotatableDocument {
    val node = parser.buildMarkdownTreeFromString(markdown)
    return ReaderAnnotatableDocument.build(
      markdownNode = node,
      markdownContent = markdown,
      blockImages = false,
    )
  }

  private fun highlight(
    id: String,
    exactText: String,
    prefix: String = "",
    suffix: String = "",
    positionRatio: Float = 0f,
    note: String? = null,
  ) =
    PostHighlight(
      id = id,
      postId = "p1",
      exactText = exactText,
      markdownQuote = exactText,
      prefix = prefix,
      suffix = suffix,
      positionRatio = positionRatio,
      color = HighlightColor.Amber,
      note = note,
      contentSource = HighlightContentSource.FeedContent,
      createdAt = now,
      updatedAt = now,
    )

  @Test
  fun disambiguatesDuplicatePhrasesUsingPrefixAndSuffix() {
    val doc = parseDoc("Alpha shared phrase beta.\n\nGamma shared phrase delta.")
    val resolved =
      ReaderHighlightMatcher.resolveHighlights(
        document = doc,
        highlights =
          listOf(
            highlight(
              id = "second",
              exactText = "shared phrase",
              prefix = "Gamma ",
              suffix = " delta.",
              positionRatio = 0.6f,
            )
          ),
      )

    assertTrue(resolved.unmatchedIds.isEmpty())
    val range = resolved.globalRangesById["second"]
    assertNotNull(range)
    assertTrue(range.first > 25)
    assertEquals(
      doc.leaves[1].target.blockIndex,
      resolved.resolvedTargetsById["second"]?.blockIndex,
    )
  }

  @Test
  fun resolvesMultiParagraphHighlightAcrossLeaves() {
    val doc = parseDoc("First paragraph text.\n\nSecond paragraph text.")
    val resolved =
      ReaderHighlightMatcher.resolveHighlights(
        document = doc,
        highlights =
          listOf(highlight(id = "multi", exactText = "paragraph text.\n\nSecond paragraph")),
      )

    assertTrue(resolved.unmatchedIds.isEmpty())
    assertEquals(2, resolved.spansByLeafKey.size)
    val firstLeafSpans = resolved.spansByLeafKey[doc.leaves[0].leafKey]
    val secondLeafSpans = resolved.spansByLeafKey[doc.leaves[1].leafKey]
    assertTrue(firstLeafSpans?.single()?.isFirstLeaf == true)
    assertTrue(secondLeafSpans?.single()?.isFirstLeaf == false)
  }

  @Test
  fun matchesWithNormalizedWhitespaceFallback() {
    val doc = parseDoc("A quick brown fox jumps over.")
    val resolved =
      ReaderHighlightMatcher.resolveHighlights(
        document = doc,
        highlights = listOf(highlight(id = "norm", exactText = "quick   brown\nfox")),
      )

    assertTrue(resolved.unmatchedIds.isEmpty())
    val range = resolved.globalRangesById["norm"]
    assertNotNull(range)
    assertEquals("quick brown fox", doc.fullText.substring(range.first, range.last + 1))
  }

  @Test
  fun renderInlineMarkdownPreservesLinksEmphasisAndCode() {
    val annotated = buildAnnotatedString {
      append("Read ")
      pushLink(LinkAnnotation.Url("https://example.com"))
      append("docs")
      pop()
      append(" with ")
      pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
      append("bold")
      pop()
      append(", ")
      pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
      append("italic")
      pop()
      append(", and ")
      pushStyle(SpanStyle(fontFamily = FontFamily.Monospace))
      append("code")
      pop()
      append(".")
    }

    val rendered = ReaderHighlightMatcher.renderInlineMarkdown(annotated, 0..annotated.length - 1)
    assertEquals("Read [docs](https://example.com) with **bold**, *italic*, and `code`.", rendered)
  }

  @Test
  fun extractSelectionPayloadDetectsOverlapAndBuildsUnionQuote() {
    val doc = parseDoc("The quick brown fox jumps over the lazy dog.")
    val existing = listOf(highlight(id = "h1", exactText = "quick brown fox"))

    val payload =
      ReaderHighlightMatcher.extractSelectionPayload(
        document = doc,
        selectedTexts = listOf(AnnotatedString("brown fox jumps")),
        existingHighlights = existing,
      )

    assertNotNull(payload)
    assertEquals(listOf("h1"), payload.overlappingHighlightIds)
    assertEquals("quick brown fox jumps", payload.exactText)
  }
}
