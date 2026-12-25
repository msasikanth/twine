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

import com.benasher44.uuid.uuid4
import dev.sasikanth.rss.reader.core.model.local.BlockedWord
import dev.sasikanth.rss.reader.core.model.local.BlockedWordTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BlockedWordsMatcherTest {

  @Test
  fun wholeWordMatchesBoundariesAndPunctuatedTerms() {
    assertTrue(matchesText("AI", "ai", matchWholeWord = true))
    assertTrue(matchesText("AI-powered editor", "ai", matchWholeWord = true))
    assertTrue(matchesText("Building with (AI) today", "ai", matchWholeWord = true))
    assertTrue(matchesText("AI's next decade", "ai", matchWholeWord = true))
    assertTrue(matchesText("Show HN: AI", "ai", matchWholeWord = true))

    assertFalse(matchesText("Send an email", "ai", matchWholeWord = true))
    assertFalse(matchesText("Tailwind CSS", "ai", matchWholeWord = true))
    assertFalse(matchesText("OpenAI release", "ai", matchWholeWord = true))

    assertTrue(matchesText("Learning C++ in 2026", "c++", matchWholeWord = true))
    assertTrue(matchesText("[P] New ML paper", "[p]", matchWholeWord = true))
    assertTrue(matchesText("Show HN: My side project", "show hn:", matchWholeWord = true))
    assertTrue(matchesText("Migrating to .NET 10", ".net", matchWholeWord = true))
    assertTrue(
      matchesText("Whitespace   phrase   match", "whitespace phrase", matchWholeWord = true)
    )
  }

  @Test
  fun substringMatchesInsideWordsCaseInsensitively() {
    assertTrue(matchesText("Cryptocurrency boom", "crypto", matchWholeWord = false))
    assertTrue(matchesText("Send an email", "ai", matchWholeWord = false))
    assertFalse(matchesText("Rust compiler update", "crypto", matchWholeWord = false))
  }

  @Test
  fun targetsIsolateTitleBodyAndAuthor() {
    val titleRule =
      assertNotNull(
        compileBlockedWord(
          rule =
            BlockedWord(id = uuid4(), content = "launch", targets = setOf(BlockedWordTarget.Title)),
          groupFeeds = emptyMap(),
        )
      )
    assertTrue(matchesBlockedWord(titleRule, "Product launch", "other", "other", listOf("Alice")))
    assertFalse(
      matchesBlockedWord(
        titleRule,
        "Weekly notes",
        "Product launch",
        "launch details",
        listOf("launch"),
      )
    )

    val bodyRule =
      assertNotNull(
        compileBlockedWord(
          rule =
            BlockedWord(id = uuid4(), content = "sponsor", targets = setOf(BlockedWordTarget.Body)),
          groupFeeds = emptyMap(),
        )
      )
    assertTrue(
      matchesBlockedWord(
        bodyRule,
        "Weekly notes",
        "no match",
        "This episode is a sponsor read",
        emptyList(),
      )
    )
    assertTrue(matchesBlockedWord(bodyRule, "Weekly notes", "sponsor link", "", emptyList()))
    assertFalse(
      matchesBlockedWord(
        bodyRule,
        "Sponsor announcement",
        "no match",
        "no match",
        listOf("Sponsor"),
      )
    )

    val authorRule =
      assertNotNull(
        compileBlockedWord(
          rule =
            BlockedWord(
              id = uuid4(),
              content = "jane doe",
              targets = setOf(BlockedWordTarget.Author),
              matchWholeWord = true,
            ),
          groupFeeds = emptyMap(),
        )
      )
    assertTrue(
      matchesBlockedWord(authorRule, "Essay", "about jane doe", "body", listOf("jane doe"))
    )
    assertFalse(
      matchesBlockedWord(authorRule, "Jane Doe interview", "body", "body", listOf("bob smith"))
    )
  }

  @Test
  fun encodeDecodeTargetsAndScopeIdsRoundTrip() {
    val targets = setOf(BlockedWordTarget.Author, BlockedWordTarget.Title)
    assertEquals(targets, decodeBlockedWordTargets(encodeBlockedWordTargets(targets)))
    assertEquals(BlockedWordTarget.DEFAULT, decodeBlockedWordTargets(""))
    assertEquals(BlockedWordTarget.DEFAULT, decodeBlockedWordTargets("Unknown"))

    val ids = setOf("feed-b", "feed-a", "feed-b")
    val encodedIds = encodeScopeIds(ids)
    assertEquals("feed-a,feed-b", encodedIds)
    assertEquals(setOf("feed-a", "feed-b"), decodeScopeIds(encodedIds))
    assertEquals(emptySet(), decodeScopeIds("  "))
  }

  @Test
  fun emptyScopedRuleDoesNotCompileAsGlobal() {
    val emptyScoped =
      BlockedWord(
        id = uuid4(),
        content = "rust",
        isGlobal = false,
        feedIds = emptySet(),
        groupIds = emptySet(),
      )
    assertNull(compileBlockedWord(emptyScoped, emptyMap()))
  }

  @Test
  fun straightAndCurlyQuotesMatchInBothSubstringAndWholeWordModes() {
    assertTrue(matchesText("Elon\u2019s post on Starlink", "elon's", matchWholeWord = true))
    assertTrue(matchesText("We don\u2019t ship broken code", "don't", matchWholeWord = false))
    assertTrue(
      matchesText("\u201Cto prevent misuse\u201D", "\"to prevent misuse\"", matchWholeWord = true)
    )
    val curlyRule =
      assertNotNull(
        compileBlockedWord(
          rule =
            BlockedWord(
              id = uuid4(),
              content = "don\u2019t",
              targets = setOf(BlockedWordTarget.Title),
              matchWholeWord = true,
            ),
          groupFeeds = emptyMap(),
        )
      )
    assertTrue(matchesBlockedWord(curlyRule, "Don't break curly input", "", "", emptyList()))
  }

  @Test
  fun substringModeCollapsesWhitespaceAcrossLines() {
    val rule =
      assertNotNull(
        compileBlockedWord(
          rule =
            BlockedWord(
              id = uuid4(),
              content = "sponsored by",
              targets = setOf(BlockedWordTarget.Title),
              matchWholeWord = false,
            ),
          groupFeeds = emptyMap(),
        )
      )
    assertTrue(matchesBlockedWord(rule, "Sponsored\n  by\tAcme", "", "", emptyList()))
    assertTrue(matchesText("Sponsored\u00A0by Acme", rule.normalizedTerm, matchWholeWord = false))
  }

  @Test
  fun wholeWordModeRespectsCombiningMarks() {
    assertFalse(matchesText("Cafe\u0301 au lait", "cafe", matchWholeWord = true))
    assertFalse(matchesText("a\u0308pfel", "a", matchWholeWord = true))
    assertTrue(matchesText("Cafe au lait", "cafe", matchWholeWord = true))
    assertTrue(matchesText("Cafe\u0301 au lait", "cafe\u0301", matchWholeWord = true))
  }
}
