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

package dev.sasikanth.rss.reader.core.model.local

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PostAuthorsTest {

  @Test
  fun normalizePostAuthorCleansCommonRssFormatsAndRejectsEmailsOrUrls() {
    assertEquals("Jane Doe", normalizePostAuthor("jane@example.com (Jane Doe)"))
    assertEquals("Jane Doe", normalizePostAuthor("Jane Doe <jane@example.com>"))
    assertEquals("Jane Doe", normalizePostAuthor("\"Jane Doe\""))
    assertEquals("Jane Doe", normalizePostAuthor("By Jane Doe"))
    assertEquals("Jane Doe", normalizePostAuthor("by:  Jane   Doe\u00A0"))
    assertEquals("Byron Smith", normalizePostAuthor("Byron Smith"))
    assertEquals("Jane Doe", normalizePostAuthor("<span>By <b>Jane Doe</b></span>"))

    assertNull(normalizePostAuthor("jane@example.com"))
    assertNull(normalizePostAuthor("mailto:jane@example.com"))
    assertNull(normalizePostAuthor("https://example.com/authors/jane"))
    assertNull(normalizePostAuthor("   "))
    assertNull(normalizePostAuthor(null))
  }

  @Test
  fun normalizePostAuthorsDeduplicatesCaseInsensitively() {
    assertEquals(
      listOf("Alice Smith", "Bob Jones"),
      normalizePostAuthors(
        listOf("By Alice Smith", "alice smith", "bob@example.com (Bob Jones)", "invalid@mail.com")
      ),
    )
  }

  @Test
  fun sanitizeReadabilityBylineRejectsOverlyLongOrMultilineStrings() {
    assertEquals(listOf("Alice Smith"), sanitizeReadabilityByline("By Alice Smith"))
    assertEquals(emptyList(), sanitizeReadabilityByline("a".repeat(121)))
    assertEquals(emptyList(), sanitizeReadabilityByline("Alice Smith\nStaff Writer at Example"))
    assertEquals(emptyList(), sanitizeReadabilityByline("  "))
  }

  @Test
  fun encodeAndDecodePostAuthorsRoundTripsAndSupportsPlainFallback() {
    assertNull(encodePostAuthors(emptyList()))
    assertNull(encodePostAuthors(listOf("only@email.com")))

    val encoded = encodePostAuthors(listOf("By Alice Smith", "Bob Jones", "alice smith"))
    assertEquals(listOf("Alice Smith", "Bob Jones"), decodePostAuthors(encoded))
    assertEquals(listOf("Alice Smith"), decodePostAuthors("By Alice Smith"))
    assertEquals(emptyList(), decodePostAuthors(null))
    assertEquals(emptyList(), decodePostAuthors("   "))
  }

  @Test
  fun filterDisplayAuthorsRemovesFeedNameMatchesCaseInsensitively() {
    assertEquals(
      listOf("Guest Writer"),
      filterDisplayAuthors(listOf("Example Blog", "Guest Writer"), "  example   blog "),
    )
    assertEquals(
      emptyList(),
      filterDisplayAuthors(listOf("Google Developers"), "Google Developers"),
    )
    assertEquals(listOf("Alice Smith"), filterDisplayAuthors(listOf("Alice Smith"), ""))
  }
}
