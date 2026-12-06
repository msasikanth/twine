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

import kotlinx.serialization.json.Json

private val PostAuthorsJson = Json { ignoreUnknownKeys = true }
private val HtmlTagRegex = Regex("<[^>]+>")
private val WhitespaceRegex = Regex("\\s+")
private val ParentheticalEmailRegex = Regex("^\\S+@\\S+\\s*\\(([^)]+)\\)$")
private val AngleBracketEmailRegex = Regex("^([^<>]+?)\\s*<\\s*\\S+@\\S+\\s*>$")
private val LeadingByPrefixRegex = Regex("^(?:by\\s*:\\s*|by\\s+)", RegexOption.IGNORE_CASE)
private val BareEmailRegex = Regex("^(?:mailto:)?<?\\S+@\\S+\\.\\S+>?$", RegexOption.IGNORE_CASE)
private val BareUrlRegex = Regex("^https?://\\S+$", RegexOption.IGNORE_CASE)
private const val MAX_READABILITY_BYLINE_LENGTH = 120

fun normalizePostAuthor(raw: String?): String? {
  if (raw.isNullOrBlank()) return null

  var cleaned =
    raw.replace(HtmlTagRegex, " ").replace('\u00A0', ' ').replace(WhitespaceRegex, " ").trim()
  if (cleaned.isEmpty()) return null

  ParentheticalEmailRegex.matchEntire(cleaned)?.let { match ->
    cleaned = match.groupValues[1].trim()
  }

  AngleBracketEmailRegex.matchEntire(cleaned)?.let { match ->
    cleaned = match.groupValues[1].trim()
  }

  cleaned = stripMatchingQuotes(cleaned).trim()
  cleaned = cleaned.replace(LeadingByPrefixRegex, "").trim()
  cleaned = stripMatchingQuotes(cleaned).trim()

  if (cleaned.isEmpty()) return null
  if (BareEmailRegex.matches(cleaned) || BareUrlRegex.matches(cleaned)) return null

  return cleaned
}

fun normalizePostAuthors(rawAuthors: Iterable<String?>): List<String> {
  return rawAuthors.mapNotNull(::normalizePostAuthor).distinctBy { it.lowercase() }
}

fun sanitizeReadabilityByline(byline: String?): List<String> {
  if (byline.isNullOrBlank()) return emptyList()
  val trimmed = byline.trim()
  if (trimmed.length > MAX_READABILITY_BYLINE_LENGTH) return emptyList()
  if (trimmed.lineSequence().count { it.isNotBlank() } > 1) return emptyList()

  return listOfNotNull(normalizePostAuthor(trimmed))
}

fun encodePostAuthors(authors: List<String>): String? {
  val normalized = normalizePostAuthors(authors)
  if (normalized.isEmpty()) return null
  return PostAuthorsJson.encodeToString(normalized)
}

fun decodePostAuthors(encoded: String?): List<String> {
  if (encoded.isNullOrBlank()) return emptyList()
  val trimmed = encoded.trim()
  if (trimmed.startsWith("[")) {
    val decoded =
      runCatching { PostAuthorsJson.decodeFromString<List<String>>(trimmed) }.getOrNull()
    if (decoded != null) {
      return normalizePostAuthors(decoded)
    }
  }
  return normalizePostAuthors(listOf(trimmed))
}

fun filterDisplayAuthors(authors: List<String>, feedName: String): List<String> {
  val normalizedFeedName = feedName.replace(WhitespaceRegex, " ").trim()
  if (normalizedFeedName.isEmpty()) return authors
  return authors.filterNot { it.equals(normalizedFeedName, ignoreCase = true) }
}

private fun stripMatchingQuotes(value: String): String {
  if (value.length < 2) return value
  val first = value.first()
  val last = value.last()
  return if ((first == '"' && last == '"') || (first == '\'' && last == '\'')) {
    value.substring(1, value.length - 1)
  } else {
    value
  }
}
