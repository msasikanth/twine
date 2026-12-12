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

import dev.sasikanth.rss.reader.core.model.local.SearchContentType
import dev.sasikanth.rss.reader.core.model.local.decodePostAuthors
import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import dev.sasikanth.rss.reader.data.database.PostSearchFTSQueries

const val CURRENT_SEARCH_INDEX_VERSION = 2L
const val SEARCH_SNIPPET_HIGHLIGHT_START = '\uE000'
const val SEARCH_SNIPPET_HIGHLIGHT_END = '\uE001'

/**
 * Converts user search input into an FTS5-safe query string for the `unicode61` tokenizer.
 *
 * Space-separated words become individual quoted FTS5 terms (implicit AND), with trailing prefix
 * wildcards on unquoted terms of length >= 2. Uppercase `AND`, `OR`, and `NOT` outside quotes are
 * preserved as FTS5 boolean operators when placed between valid operands. User-quoted phrases
 * remain exact phrases. All FTS5 syntax characters are safely escaped.
 */
fun sanitizeSearchQuery(rawQuery: String): String {
  val trimmed = rawQuery.trim()
  if (trimmed.isEmpty()) return ""

  val tokens = tokenizeSearchQuery(trimmed)
  if (tokens.isEmpty()) return ""

  val output = mutableListOf<String>()
  var pendingOperator: SearchToken.Operator? = null
  var hasOperand = false

  for (token in tokens) {
    when (token) {
      is SearchToken.Operator -> {
        if (!hasOperand) continue
        pendingOperator =
          when {
            pendingOperator == SearchToken.Operator.AND && token == SearchToken.Operator.NOT ->
              SearchToken.Operator.NOT
            else -> token
          }
      }
      is SearchToken.Operand -> {
        if (pendingOperator != null) {
          output += pendingOperator.ftsKeyword
          pendingOperator = null
        }
        output += token.ftsExpression
        hasOperand = true
      }
    }
  }

  return output.joinToString(separator = " ")
}

private sealed interface SearchToken {
  enum class Operator(val ftsKeyword: String) : SearchToken {
    AND("AND"),
    OR("OR"),
    NOT("NOT"),
  }

  data class Operand(val ftsExpression: String) : SearchToken
}

private fun tokenizeSearchQuery(input: String): List<SearchToken> {
  val tokens = mutableListOf<SearchToken>()
  var index = 0
  val length = input.length

  while (index < length) {
    while (index < length && input[index].isWhitespace()) {
      index++
    }
    if (index >= length) break

    if (input[index] == '"') {
      index++
      val start = index
      while (index < length && input[index] != '"') {
        index++
      }
      val phrase = input.substring(start, index).trim()
      if (index < length && input[index] == '"') {
        index++
      }
      if (phrase.isNotEmpty()) {
        tokens += SearchToken.Operand("\"${phrase.replace("\"", "\"\"")}\"")
      }
    } else {
      val start = index
      while (index < length && !input[index].isWhitespace()) {
        index++
      }
      val rawToken = input.substring(start, index)
      when (rawToken) {
        "AND" -> tokens += SearchToken.Operator.AND
        "OR" -> tokens += SearchToken.Operator.OR
        "NOT" -> tokens += SearchToken.Operator.NOT
        else -> {
          val escaped = rawToken.replace("\"", "\"\"")
          val expression = if (rawToken.length >= 2) "\"$escaped\"*" else "\"$escaped\""
          tokens += SearchToken.Operand(expression)
        }
      }
    }
  }

  return tokens
}

fun formatAuthorsForSearchIndex(encodedAuthors: String?): String {
  return decodePostAuthors(encodedAuthors).joinToString(separator = " ")
}

fun resolvePostContentType(audioUrl: String?, link: String?): Long {
  return when {
    !audioUrl.isNullOrBlank() -> SearchContentType.Podcasts.sqlValue
    UrlUtils.videoProviderName(link) != null -> SearchContentType.Videos.sqlValue
    else -> SearchContentType.Articles.sqlValue
  }
}

fun syncPostAuthors(
  postSearchFTSQueries: PostSearchFTSQueries,
  postId: String,
  encodedAuthors: String?,
) {
  postSearchFTSQueries.deletePostAuthors(postId = postId)
  decodePostAuthors(encodedAuthors).forEach { author ->
    val normalized = author.lowercase()
    if (normalized.isNotEmpty()) {
      postSearchFTSQueries.insertPostAuthor(
        postId = postId,
        name = author,
        normalizedName = normalized,
      )
    }
  }
}

fun resolveSearchSnippet(
  title: String,
  description: String,
  authorSnippet: String?,
  bodySnippet: String?,
): String? {
  val bodyHighlights = extractHighlightedTerms(bodySnippet)
  if (bodyHighlights.isNotEmpty() && hasUnshownTerm(bodyHighlights, title, description)) {
    return bodySnippet?.trim()?.takeIf { it.isNotEmpty() }
  }

  val authorHighlights = extractHighlightedTerms(authorSnippet)
  if (authorHighlights.isNotEmpty() && hasUnshownTerm(authorHighlights, title, description)) {
    return authorSnippet?.trim()?.takeIf { it.isNotEmpty() }
  }

  return null
}

private fun extractHighlightedTerms(snippet: String?): List<String> {
  if (snippet.isNullOrEmpty()) return emptyList()
  val terms = mutableListOf<String>()
  var cursor = 0
  while (cursor < snippet.length) {
    val start = snippet.indexOf(SEARCH_SNIPPET_HIGHLIGHT_START, cursor)
    if (start == -1) break
    val end = snippet.indexOf(SEARCH_SNIPPET_HIGHLIGHT_END, start + 1)
    if (end == -1) break
    val term = snippet.substring(start + 1, end).trim()
    if (term.isNotEmpty()) {
      terms += term
    }
    cursor = end + 1
  }
  return terms
}

private fun hasUnshownTerm(terms: List<String>, title: String, description: String): Boolean {
  return terms.any { term ->
    !title.contains(term, ignoreCase = true) && !description.contains(term, ignoreCase = true)
  }
}
