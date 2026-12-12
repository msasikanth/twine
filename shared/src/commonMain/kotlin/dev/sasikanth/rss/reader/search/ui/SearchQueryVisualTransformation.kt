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

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

internal class SearchQueryVisualTransformation(
  private val operatorStyle: SpanStyle,
  private val notOperatorStyle: SpanStyle,
  private val quotedPhraseStyle: SpanStyle,
) : VisualTransformation {
  override fun filter(text: AnnotatedString): TransformedText {
    return TransformedText(
      text =
        buildStyledSearchQuery(
          query = text.text,
          operatorStyle = operatorStyle,
          notOperatorStyle = notOperatorStyle,
          quotedPhraseStyle = quotedPhraseStyle,
        ),
      offsetMapping = OffsetMapping.Identity,
    )
  }
}

internal fun buildStyledSearchQuery(
  query: String,
  operatorStyle: SpanStyle,
  notOperatorStyle: SpanStyle,
  quotedPhraseStyle: SpanStyle,
): AnnotatedString = buildAnnotatedString {
  append(query)
  var index = 0
  val length = query.length

  while (index < length) {
    while (index < length && query[index].isWhitespace()) {
      index++
    }
    if (index >= length) break

    if (query[index] == '"') {
      val start = index
      index++
      while (index < length && query[index] != '"') {
        index++
      }
      if (index < length && query[index] == '"') {
        index++
      }
      addStyle(style = quotedPhraseStyle, start = start, end = index)
    } else {
      val start = index
      while (index < length && !query[index].isWhitespace()) {
        index++
      }
      when (query.substring(start, index)) {
        "AND",
        "OR" -> addStyle(style = operatorStyle, start = start, end = index)
        "NOT" -> addStyle(style = notOperatorStyle, start = start, end = index)
      }
    }
  }
}
