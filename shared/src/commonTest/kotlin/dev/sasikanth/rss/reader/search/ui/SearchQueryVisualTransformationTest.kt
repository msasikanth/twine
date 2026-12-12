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

class SearchQueryVisualTransformationTest {

  private val operatorStyle = SpanStyle(color = Color.Blue, fontWeight = FontWeight.SemiBold)
  private val notOperatorStyle = SpanStyle(color = Color.Red, fontWeight = FontWeight.SemiBold)
  private val quotedPhraseStyle = SpanStyle(color = Color.Green, fontWeight = FontWeight.Medium)

  @Test
  fun stylesOperatorsAndQuotedPhrasesWithoutChangingText() {
    val query = "\"jetpack compose\" AND kotlin OR kmp NOT java"
    val styled =
      buildStyledSearchQuery(
        query = query,
        operatorStyle = operatorStyle,
        notOperatorStyle = notOperatorStyle,
        quotedPhraseStyle = quotedPhraseStyle,
      )

    assertEquals(query, styled.text)
    assertEquals(4, styled.spanStyles.size)

    val phraseSpan = styled.spanStyles[0]
    assertEquals(quotedPhraseStyle, phraseSpan.item)
    assertEquals("\"jetpack compose\"", query.substring(phraseSpan.start, phraseSpan.end))

    val andSpan = styled.spanStyles[1]
    assertEquals(operatorStyle, andSpan.item)
    assertEquals("AND", query.substring(andSpan.start, andSpan.end))

    val orSpan = styled.spanStyles[2]
    assertEquals(operatorStyle, orSpan.item)
    assertEquals("OR", query.substring(orSpan.start, orSpan.end))

    val notSpan = styled.spanStyles[3]
    assertEquals(notOperatorStyle, notSpan.item)
    assertEquals("NOT", query.substring(notSpan.start, notSpan.end))
  }

  @Test
  fun doesNotStyleLowercaseOrQuotedOperators() {
    val query = "kotlin and \"OR\" or \"NOT\" not"
    val styled =
      buildStyledSearchQuery(
        query = query,
        operatorStyle = operatorStyle,
        notOperatorStyle = notOperatorStyle,
        quotedPhraseStyle = quotedPhraseStyle,
      )

    assertEquals(query, styled.text)
    assertEquals(2, styled.spanStyles.size)
    assertEquals("\"OR\"", query.substring(styled.spanStyles[0].start, styled.spanStyles[0].end))
    assertEquals("\"NOT\"", query.substring(styled.spanStyles[1].start, styled.spanStyles[1].end))
  }

  @Test
  fun stylesUnclosedQuotedPhraseToEndOfQuery() {
    val query = "kotlin AND \"compose multiplatform"
    val styled =
      buildStyledSearchQuery(
        query = query,
        operatorStyle = operatorStyle,
        notOperatorStyle = notOperatorStyle,
        quotedPhraseStyle = quotedPhraseStyle,
      )

    assertEquals(2, styled.spanStyles.size)
    assertEquals("AND", query.substring(styled.spanStyles[0].start, styled.spanStyles[0].end))
    assertEquals(
      "\"compose multiplatform",
      query.substring(styled.spanStyles[1].start, styled.spanStyles[1].end),
    )
  }
}
