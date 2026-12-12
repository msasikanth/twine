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
package dev.sasikanth.rss.reader.search.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import kotlin.test.Test
import kotlin.test.assertEquals

class SearchQueryOutputTransformationTest {

  private val operatorStyle = SpanStyle(color = Color.Blue, fontWeight = FontWeight.SemiBold)
  private val notOperatorStyle = SpanStyle(color = Color.Red, fontWeight = FontWeight.SemiBold)
  private val quotedPhraseStyle = SpanStyle(color = Color.Green, fontWeight = FontWeight.Medium)

  @Test
  fun stylesOperatorsAndQuotedPhrasesWithoutChangingText() {
    val query = "\"jetpack compose\" AND kotlin OR kmp NOT java"
    val highlights =
      findSearchQueryHighlights(
        query = query,
        operatorStyle = operatorStyle,
        notOperatorStyle = notOperatorStyle,
        quotedPhraseStyle = quotedPhraseStyle,
      )

    assertEquals(4, highlights.size)

    val phraseSpan = highlights[0]
    assertEquals(quotedPhraseStyle, phraseSpan.style)
    assertEquals("\"jetpack compose\"", query.substring(phraseSpan.start, phraseSpan.end))

    val andSpan = highlights[1]
    assertEquals(operatorStyle, andSpan.style)
    assertEquals("AND", query.substring(andSpan.start, andSpan.end))

    val orSpan = highlights[2]
    assertEquals(operatorStyle, orSpan.style)
    assertEquals("OR", query.substring(orSpan.start, orSpan.end))

    val notSpan = highlights[3]
    assertEquals(notOperatorStyle, notSpan.style)
    assertEquals("NOT", query.substring(notSpan.start, notSpan.end))
  }

  @Test
  fun doesNotStyleLowercaseOrQuotedOperators() {
    val query = "kotlin and \"OR\" or \"NOT\" not"
    val highlights =
      findSearchQueryHighlights(
        query = query,
        operatorStyle = operatorStyle,
        notOperatorStyle = notOperatorStyle,
        quotedPhraseStyle = quotedPhraseStyle,
      )

    assertEquals(2, highlights.size)
    assertEquals("\"OR\"", query.substring(highlights[0].start, highlights[0].end))
    assertEquals("\"NOT\"", query.substring(highlights[1].start, highlights[1].end))
  }

  @Test
  fun stylesUnclosedQuotedPhraseToEndOfQuery() {
    val query = "kotlin AND \"compose multiplatform"
    val highlights =
      findSearchQueryHighlights(
        query = query,
        operatorStyle = operatorStyle,
        notOperatorStyle = notOperatorStyle,
        quotedPhraseStyle = quotedPhraseStyle,
      )

    assertEquals(2, highlights.size)
    assertEquals("AND", query.substring(highlights[0].start, highlights[0].end))
    assertEquals("\"compose multiplatform", query.substring(highlights[1].start, highlights[1].end))
  }
}
