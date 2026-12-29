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

package dev.sasikanth.rss.reader.data.export

import dev.sasikanth.rss.reader.core.model.local.AnnotatedPost
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.core.model.local.HighlightContentSource
import dev.sasikanth.rss.reader.core.model.local.MarkdownExportFormat
import dev.sasikanth.rss.reader.core.model.local.PostHighlight
import dev.sasikanth.rss.reader.core.model.local.PostNote
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

class MarkdownAnnotationsExporterTest {

  private val sampleInstant = Instant.parse("2026-11-18T10:00:00Z")

  private fun sampleAnnotatedPost(title: String = "Local-First: \"Software\""): AnnotatedPost {
    val post =
      ResolvedPost(
        id = "p1",
        sourceId = "f1",
        title = title,
        description = "Desc",
        link = "https://example.com/local-first",
        imageUrl = null,
        audioUrl = null,
        date = sampleInstant,
        createdAt = sampleInstant,
        commentsLink = null,
        flags = emptySet(),
        feedName = "Ink & Switch",
        feedIcon = "",
        feedHomepageLink = "https://example.com",
        alwaysFetchFullArticle = false,
        showFeedFavIcon = true,
        feedContentReadingTime = 5,
      )
    val highlights =
      listOf(
        PostHighlight(
          id = "h1",
          postId = "p1",
          exactText = "First paragraph.\n\nSecond paragraph.",
          markdownQuote =
            "First **bold** paragraph ([src](https://example.com)).\n\nSecond paragraph.",
          prefix = "",
          suffix = "",
          positionRatio = 0.1f,
          color = HighlightColor.Amber,
          note = "Compare with SQLDelight sync.",
          contentSource = HighlightContentSource.FullArticle,
          createdAt = sampleInstant,
          updatedAt = sampleInstant,
        ),
        PostHighlight(
          id = "h2",
          postId = "p1",
          exactText = "Data ownership matters.",
          markdownQuote = "Data ownership matters.",
          prefix = "",
          suffix = "",
          positionRatio = 0.5f,
          color = HighlightColor.Rose,
          note = null,
          contentSource = HighlightContentSource.FeedContent,
          createdAt = sampleInstant,
          updatedAt = sampleInstant,
        ),
      )
    val note =
      PostNote(
        postId = "p1",
        note = "Great synthesis of CRDTs.",
        createdAt = sampleInstant,
        updatedAt = sampleInstant,
      )
    return AnnotatedPost(
      post = post,
      postNote = note,
      highlights = highlights,
      latestUpdatedAt = sampleInstant,
    )
  }

  @Test
  fun obsidianPresetEscapesYamlPreservesInlineMarkdownAndOmitsColors() {
    val markdown =
      MarkdownAnnotationsExporter.formatPost(
        annotatedPost = sampleAnnotatedPost(),
        authors = listOf("Martin Kleppmann"),
        format = MarkdownExportFormat.Obsidian,
        timeZone = TimeZone.UTC,
      )

    assertTrue(markdown.startsWith("---\n"))
    assertTrue(markdown.contains("title: \"Local-First: \\\"Software\\\"\""))
    assertTrue(markdown.contains("authors:\n  - \"Martin Kleppmann\""))
    assertTrue(markdown.contains("published: 2026-11-18"))
    assertTrue(markdown.contains("# [Local-First: \"Software\"](https://example.com/local-first)"))
    assertTrue(markdown.contains("Great synthesis of CRDTs."))
    assertTrue(
      markdown.contains(
        "> First **bold** paragraph ([src](https://example.com)).\n>\n> Second paragraph."
      )
    )
    assertTrue(markdown.contains("Compare with SQLDelight sync."))
    assertFalse(markdown.contains("Amber", ignoreCase = true))
    assertFalse(markdown.contains("Rose", ignoreCase = true))
  }

  @Test
  fun logseqPresetUsesPagePropertiesAndNestedBullets() {
    val markdown =
      MarkdownAnnotationsExporter.formatPost(
        annotatedPost = sampleAnnotatedPost(title = "Local-First Software"),
        authors = listOf("Martin Kleppmann"),
        format = MarkdownExportFormat.Logseq,
        timeZone = TimeZone.UTC,
      )

    assertTrue(markdown.contains("title:: Local-First Software"))
    assertTrue(markdown.contains("url:: https://example.com/local-first"))
    assertTrue(markdown.contains("feed:: Ink & Switch"))
    assertTrue(markdown.contains("author:: Martin Kleppmann"))
    assertTrue(markdown.contains("published:: [[2026-11-18]]"))
    assertTrue(markdown.contains("- Great synthesis of CRDTs."))
    assertTrue(markdown.contains("- ## Highlights"))
    assertTrue(markdown.contains("  - > First **bold** paragraph"))
    assertTrue(markdown.contains("    - Compare with SQLDelight sync."))
    assertFalse(markdown.contains("Amber", ignoreCase = true))
  }

  @Test
  fun sanitizeFilenameStripsIllegalCharactersAndCapsLength() {
    assertEquals(
      "Hello World Test",
      MarkdownAnnotationsExporter.sanitizeFilename("  Hello: /World\\ *Test*?\"<>|  "),
    )
    assertEquals("untitled", MarkdownAnnotationsExporter.sanitizeFilename("///...   "))
    val longName = MarkdownAnnotationsExporter.sanitizeFilename("a".repeat(150))
    assertEquals(100, longName.length)
  }

  @Test
  fun buildZipBytesDeduplicatesNamesAndWritesValidPkzipRecords() {
    val postA = sampleAnnotatedPost(title = "Same Title")
    val postB = sampleAnnotatedPost(title = "Same Title")
    val zipBytes =
      MarkdownAnnotationsExporter.buildZipBytes(
        posts = listOf(postA to emptyList(), postB to emptyList()),
        format = MarkdownExportFormat.Obsidian,
        timeZone = TimeZone.UTC,
      )

    // Verify local file header signature (PK\x03\x04)
    assertEquals(0x50.toByte(), zipBytes[0])
    assertEquals(0x4B.toByte(), zipBytes[1])
    assertEquals(0x03.toByte(), zipBytes[2])
    assertEquals(0x04.toByte(), zipBytes[3])

    val zipAsText = zipBytes.decodeToString()
    assertTrue(zipAsText.contains("Same Title.md"))
    assertTrue(zipAsText.contains("Same Title-2.md"))
    assertTrue(zipAsText.contains("PK\u0005\u0006"))
  }

  @Test
  fun crc32MatchesStandardVector() {
    val expected = 0xCBF43926.toInt()
    assertEquals(expected, SimpleZipWriter.crc32("123456789".encodeToByteArray()))
  }
}
