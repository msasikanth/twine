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

/**
 * Converts user search input into an FTS5-safe query string.
 *
 * Space-separated words become individual quoted FTS5 terms (implicit AND), while user-quoted
 * phrases are preserved as single exact phrases. All FTS5 syntax characters are safely escaped.
 */
fun sanitizeSearchQuery(rawQuery: String): String {
  val trimmed = rawQuery.trim()
  if (trimmed.isEmpty()) return ""

  val terms = mutableListOf<String>()
  var index = 0
  val length = trimmed.length

  while (index < length) {
    while (index < length && trimmed[index].isWhitespace()) {
      index++
    }
    if (index >= length) break

    if (trimmed[index] == '"') {
      index++
      val start = index
      while (index < length && trimmed[index] != '"') {
        index++
      }
      val phrase = trimmed.substring(start, index).trim()
      if (index < length && trimmed[index] == '"') {
        index++
      }
      if (phrase.isNotEmpty()) {
        terms += "\"${phrase.replace("\"", "\"\"")}\""
      }
    } else {
      val start = index
      while (index < length && !trimmed[index].isWhitespace()) {
        index++
      }
      val token = trimmed.substring(start, index)
      if (token.isNotEmpty()) {
        terms += "\"${token.replace("\"", "\"\"")}\""
      }
    }
  }

  return terms.joinToString(separator = " ")
}
