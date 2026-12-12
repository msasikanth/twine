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

package dev.sasikanth.rss.reader.data.utils

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SearchQuerySanitizerTest {

  @Test
  fun blankOrEmptyQuotesReturnsEmptyString() {
    assertEquals("", sanitizeSearchQuery(""))
    assertEquals("", sanitizeSearchQuery("   "))
    assertEquals("", sanitizeSearchQuery("\"\""))
    assertEquals("", sanitizeSearchQuery("\"   \""))
    assertEquals("", sanitizeSearchQuery("\""))
  }

  @Test
  fun singleWordUsesPrefixWildcardWhenAtLeastTwoChars() {
    assertEquals("\"kotlin\"*", sanitizeSearchQuery("kotlin"))
    assertEquals("\"kotlin\"*", sanitizeSearchQuery("  kotlin  "))
    assertEquals("\"ai\"*", sanitizeSearchQuery("ai"))
    assertEquals("\"c\"", sanitizeSearchQuery("c"))
  }

  @Test
  fun multipleWordsBecomeImplicitAndTermsWithPrefixWildcards() {
    assertEquals("\"kotlin\"* \"compose\"*", sanitizeSearchQuery("kotlin compose"))
    assertEquals("\"c\" \"programming\"*", sanitizeSearchQuery("c programming"))
    assertEquals(
      "\"kotlin\"* \"compose\"* \"multiplatform\"*",
      sanitizeSearchQuery("  kotlin   compose\tmultiplatform  "),
    )
  }

  @Test
  fun quotedPhrasesStayExactAlongsidePrefixTerms() {
    assertEquals(
      "\"jetpack compose\" \"kotlin\"*",
      sanitizeSearchQuery("\"jetpack compose\" kotlin"),
    )
    assertEquals(
      "\"say\"* \"hello world\" \"now\"*",
      sanitizeSearchQuery("say \"hello world\" now"),
    )
  }

  @Test
  fun unclosedAndEmbeddedQuotesAreEscapedSafely() {
    assertEquals("\"jetpack compose\"", sanitizeSearchQuery("\"jetpack compose"))
    assertEquals("\"5\"\"\"* \"screen\"*", sanitizeSearchQuery("5\" screen"))
    assertEquals("\"kotlin\"* \"compose\"*", sanitizeSearchQuery("kotlin \"\" compose"))
  }

  @Test
  fun uppercaseBooleanOperatorsArePreservedBetweenOperands() {
    assertEquals("\"gemini\"* OR \"neon\"*", sanitizeSearchQuery("gemini OR neon"))
    assertEquals("\"gemini\"* AND \"neon\"*", sanitizeSearchQuery("gemini AND neon"))
    assertEquals("\"gemini\"* NOT \"neon\"*", sanitizeSearchQuery("gemini NOT neon"))
    assertEquals("\"gemini\"* NOT \"neon\"*", sanitizeSearchQuery("gemini AND NOT neon"))
    assertEquals(
      "\"jetpack compose\" OR \"compose multiplatform\"",
      sanitizeSearchQuery("\"jetpack compose\" OR \"compose multiplatform\""),
    )
  }

  @Test
  fun lowercaseOrQuotedOperatorsAreTreatedAsLiterals() {
    assertEquals("\"gemini\"* \"or\"* \"neon\"*", sanitizeSearchQuery("gemini or neon"))
    assertEquals("\"gemini\"* \"and\"* \"neon\"*", sanitizeSearchQuery("gemini and neon"))
    assertEquals("\"gemini\"* \"not\"* \"neon\"*", sanitizeSearchQuery("gemini not neon"))
    assertEquals("\"AND\" OR \"OR\"", sanitizeSearchQuery("\"AND\" OR \"OR\""))
  }

  @Test
  fun danglingAndConsecutiveOperatorsProduceValidFtsQueries() {
    assertEquals("\"gemini\"*", sanitizeSearchQuery("gemini OR"))
    assertEquals("\"gemini\"*", sanitizeSearchQuery("OR gemini"))
    assertEquals("\"gemini\"*", sanitizeSearchQuery("NOT gemini"))
    assertEquals("", sanitizeSearchQuery("AND OR NOT"))
    assertEquals("\"gemini\"* OR \"neon\"*", sanitizeSearchQuery("gemini AND OR neon"))
  }

  @Test
  fun ftsSpecialCharactersAndPrefixOperatorsAreQuotedAsLiterals() {
    assertEquals(
      "\"kotlin\"* OR \"(compose)*\"* \"-draft\"* \"title:test\"*",
      sanitizeSearchQuery("kotlin OR (compose)* -draft title:test"),
    )
  }

  @Test
  fun resolveSearchSnippetReturnsBodyOrAuthorSnippetOnlyWhenNotVisibleInTitleOrDescription() {
    val start = SEARCH_SNIPPET_HIGHLIGHT_START
    val end = SEARCH_SNIPPET_HIGHLIGHT_END

    val bodyHit = "…aged ${start}camembert${end} cheese…"
    assertEquals(
      bodyHit,
      resolveSearchSnippet(
        title = "French Cooking Notes",
        description = "Weekend recipes",
        authorSnippet = null,
        bodySnippet = bodyHit,
      ),
    )

    assertNull(
      resolveSearchSnippet(
        title = "Best Camembert Guide",
        description = "Weekend recipes",
        authorSnippet = null,
        bodySnippet = bodyHit,
      )
    )

    val authorHit = "${start}Alice${end} Smith"
    assertEquals(
      authorHit,
      resolveSearchSnippet(
        title = "Distributed Systems",
        description = "Consensus overview",
        authorSnippet = authorHit,
        bodySnippet = "Consensus overview",
      ),
    )
  }
}
