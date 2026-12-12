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

import androidx.compose.foundation.text.input.OutputTransformation
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.ui.text.SpanStyle

internal class SearchQueryOutputTransformation(
  private val operatorStyle: SpanStyle,
  private val notOperatorStyle: SpanStyle,
  private val quotedPhraseStyle: SpanStyle,
) : OutputTransformation {
  override fun TextFieldBuffer.transformOutput() {
    val highlights =
      findSearchQueryHighlights(
        query = asCharSequence(),
        operatorStyle = operatorStyle,
        notOperatorStyle = notOperatorStyle,
        quotedPhraseStyle = quotedPhraseStyle,
      )
    highlights.forEach { (start, end, style) ->
      addStyle(spanStyle = style, start = start, end = end)
    }
  }
}

internal data class SearchQueryHighlight(val start: Int, val end: Int, val style: SpanStyle)

internal fun findSearchQueryHighlights(
  query: CharSequence,
  operatorStyle: SpanStyle,
  notOperatorStyle: SpanStyle,
  quotedPhraseStyle: SpanStyle,
): List<SearchQueryHighlight> = buildList {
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
      add(SearchQueryHighlight(start = start, end = index, style = quotedPhraseStyle))
    } else {
      val start = index
      while (index < length && !query[index].isWhitespace()) {
        index++
      }
      when (query.subSequence(start, index).toString()) {
        "AND",
        "OR" -> add(SearchQueryHighlight(start = start, end = index, style = operatorStyle))
        "NOT" -> add(SearchQueryHighlight(start = start, end = index, style = notOperatorStyle))
      }
    }
  }
}
