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

package dev.sasikanth.rss.reader.commandpalette

internal val DefaultBlankSectionLimits: Map<CommandPaletteSection, Int> =
  mapOf(
    CommandPaletteSection.SavedSearches to 5,
    CommandPaletteSection.Groups to 5,
    CommandPaletteSection.Feeds to 8,
  )

internal val DefaultSearchSectionLimits: Map<CommandPaletteSection, Int> =
  mapOf(
    CommandPaletteSection.SavedSearches to 15,
    CommandPaletteSection.Groups to 15,
    CommandPaletteSection.Feeds to 30,
  )

private const val SCORE_EXACT_TITLE = 600
private const val SCORE_TITLE_PREFIX = 500
private const val SCORE_WORD_BOUNDARY_PREFIX = 400
private const val SCORE_TITLE_SUBSTRING = 300
private const val SCORE_TITLE_SUBSEQUENCE = 200
private const val SCORE_SECONDARY_SUBSTRING = 100

internal fun filterCommandPaletteEntries(
  query: String,
  entries: List<CommandPaletteEntry>,
  blankSectionLimits: Map<CommandPaletteSection, Int> = DefaultBlankSectionLimits,
  searchSectionLimits: Map<CommandPaletteSection, Int> = DefaultSearchSectionLimits,
): List<CommandPaletteSectionGroup> {
  val normalizedQuery = query.trim().lowercase()
  val bySection = entries.groupBy { it.section }

  return CommandPaletteSection.entries.mapNotNull { section ->
    val sectionEntries = bySection[section].orEmpty()
    if (sectionEntries.isEmpty()) return@mapNotNull null

    val orderedEntries =
      if (normalizedQuery.isEmpty()) {
        val sorted =
          if (section == CommandPaletteSection.Feeds) {
            sectionEntries.sortedWith(
              compareBy<CommandPaletteEntry> { entry ->
                  val feed = (entry as? CommandPaletteEntry.FeedEntry)?.feed
                  if (feed?.pinnedAt != null) 0 else 1
                }
                .thenBy { it.title.lowercase() }
            )
          } else {
            sectionEntries
          }
        val limit = blankSectionLimits[section]
        if (limit != null) sorted.take(limit) else sorted
      } else {
        val scored =
          sectionEntries
            .mapNotNull { entry -> scoreEntry(normalizedQuery, entry)?.let { entry to it } }
            .sortedWith(
              compareByDescending<Pair<CommandPaletteEntry, Int>> { it.second }
                .thenBy { it.first.title.lowercase() }
            )
            .map { it.first }
        val limit = searchSectionLimits[section]
        if (limit != null) scored.take(limit) else scored
      }

    if (orderedEntries.isEmpty()) {
      null
    } else {
      CommandPaletteSectionGroup(section = section, entries = orderedEntries)
    }
  }
}

private fun scoreEntry(query: String, entry: CommandPaletteEntry): Int? {
  val title = entry.title.lowercase()

  if (title == query) {
    return SCORE_EXACT_TITLE
  }

  if (title.startsWith(query)) {
    return SCORE_TITLE_PREFIX - (title.length - query.length).coerceAtMost(90)
  }

  if (matchesWordBoundaryPrefix(title, query) || matchesWordInitials(title, query)) {
    return SCORE_WORD_BOUNDARY_PREFIX - (title.length - query.length).coerceAtMost(90)
  }

  val substringIndex = title.indexOf(query)
  if (substringIndex >= 0) {
    return SCORE_TITLE_SUBSTRING - substringIndex.coerceAtMost(90)
  }

  val subsequenceSpan = fuzzySubsequenceSpan(title, query)
  if (subsequenceSpan != null) {
    return SCORE_TITLE_SUBSEQUENCE - subsequenceSpan.coerceAtMost(90)
  }

  val subtitle = entry.subtitle?.lowercase()
  if (subtitle != null && subtitle.contains(query)) {
    return SCORE_SECONDARY_SUBSTRING
  }

  if (entry.keywords.any { it.lowercase().contains(query) }) {
    return SCORE_SECONDARY_SUBSTRING - 10
  }

  return null
}

private fun matchesWordBoundaryPrefix(text: String, query: String): Boolean {
  var atBoundary = true
  for (index in text.indices) {
    val ch = text[index]
    if (ch.isWordSeparator()) {
      atBoundary = true
    } else {
      if (atBoundary && text.startsWith(query, startIndex = index)) {
        return true
      }
      atBoundary = false
    }
  }
  return false
}

private fun matchesWordInitials(text: String, query: String): Boolean {
  if (query.length < 2) return false
  val initials = buildString {
    var atBoundary = true
    for (ch in text) {
      if (ch.isWordSeparator()) {
        atBoundary = true
      } else if (atBoundary) {
        append(ch)
        atBoundary = false
      }
    }
  }
  return initials.startsWith(query)
}

private fun fuzzySubsequenceSpan(text: String, query: String): Int? {
  var queryIndex = 0
  var firstMatch = -1
  var lastMatch = -1

  for (textIndex in text.indices) {
    if (text[textIndex] == query[queryIndex]) {
      if (firstMatch == -1) firstMatch = textIndex
      lastMatch = textIndex
      queryIndex++
      if (queryIndex == query.length) {
        return (lastMatch - firstMatch) - query.length + 1
      }
    }
  }
  return null
}

private fun Char.isWordSeparator(): Boolean =
  this == ' ' || this == '-' || this == '_' || this == '/' || this == '.' || this == ':'
