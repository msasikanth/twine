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

package dev.sasikanth.rss.reader.changelog

import dev.sasikanth.rss.reader.app.AppPlatform
import org.jetbrains.compose.resources.MissingResourceException
import twine.shared.generated.resources.Res

internal object ChangelogLoader {

  private const val COMMON_RESOURCE_PATH = "files/changelog/common.md"
  private val CANONICAL_SECTION_ORDER = listOf("features", "changes", "fixes")
  private val SECTION_HEADING_REGEX = Regex("""^##\s+(.+?)\s*$""")
  private val LIST_ITEM_REGEX = Regex("""^\s*(?:[-*+]|\d+[.)])\s+""")

  internal fun platformResourcePath(platform: AppPlatform): String =
    when (platform) {
      AppPlatform.Android -> "files/changelog/android.md"
      AppPlatform.iOS -> "files/changelog/ios.md"
      AppPlatform.Desktop -> "files/changelog/desktop.md"
    }

  internal suspend fun load(
    platform: AppPlatform,
    readResource: suspend (String) -> String? = ::readMarkdownResource,
  ): String {
    val common = readResource(COMMON_RESOURCE_PATH).orEmpty()
    val platformSpecific = readResource(platformResourcePath(platform)).orEmpty()
    return merge(common = common, platform = platformSpecific)
  }

  internal fun merge(common: String, platform: String): String {
    val parsedCommon = parse(common)
    val parsedPlatform = parse(platform)

    val preamble =
      listOf(parsedCommon.preamble, parsedPlatform.preamble)
        .filter { it.isNotBlank() }
        .joinToString("\n\n")

    val sectionsByKey = LinkedHashMap<String, MergedSection>()

    fun appendSections(sections: List<ParsedSection>) {
      for (section in sections) {
        val existing = sectionsByKey[section.key]
        if (existing == null) {
          sectionsByKey[section.key] = MergedSection(section.title, mutableListOf(section.body))
        } else {
          existing.bodies += section.body
        }
      }
    }

    appendSections(parsedCommon.sections)
    appendSections(parsedPlatform.sections)

    val orderedSections =
      sectionsByKey.entries
        .mapNotNull { (key, section) ->
          val nonBlankBodies = section.bodies.filter { it.isNotBlank() }
          if (nonBlankBodies.isEmpty()) return@mapNotNull null
          key to (section.title to joinBodies(nonBlankBodies))
        }
        .sortedBy { (key, _) ->
          val canonicalIndex = CANONICAL_SECTION_ORDER.indexOf(key)
          if (canonicalIndex >= 0) canonicalIndex else Int.MAX_VALUE
        }

    val blocks = buildList {
      if (preamble.isNotBlank()) {
        add(preamble)
      }
      for ((_, section) in orderedSections) {
        val (title, body) = section
        add("## $title\n\n$body")
      }
    }

    return blocks.joinToString("\n\n")
  }

  private fun parse(markdown: String): ParsedChangelog {
    if (markdown.isBlank()) {
      return ParsedChangelog(preamble = "", sections = emptyList())
    }

    val lines = markdown.replace("\r\n", "\n").replace("\r", "\n").split("\n")
    val preambleLines = mutableListOf<String>()
    val sections = mutableListOf<ParsedSection>()

    var currentTitle: String? = null
    val currentLines = mutableListOf<String>()

    fun flushCurrentSection() {
      val title = currentTitle ?: return
      sections +=
        ParsedSection(key = title.lowercase(), title = title, body = trimBlankLines(currentLines))
      currentLines.clear()
    }

    for (line in lines) {
      val match = SECTION_HEADING_REGEX.matchEntire(line)
      if (match != null) {
        flushCurrentSection()
        currentTitle = match.groupValues[1].trim()
      } else if (currentTitle == null) {
        preambleLines += line
      } else {
        currentLines += line
      }
    }

    flushCurrentSection()

    return ParsedChangelog(preamble = trimBlankLines(preambleLines), sections = sections)
  }

  private fun trimBlankLines(lines: List<String>): String {
    val start = lines.indexOfFirst { it.isNotBlank() }
    if (start == -1) return ""
    val end = lines.indexOfLast { it.isNotBlank() }
    return lines.subList(start, end + 1).joinToString("\n")
  }

  private fun joinBodies(bodies: List<String>): String {
    return bodies.reduce { acc, next ->
      val separator = if (endsWithListItem(acc) && startsWithListItem(next)) "\n" else "\n\n"
      "$acc$separator$next"
    }
  }

  private fun endsWithListItem(body: String): Boolean {
    val lastNonIndentedLine =
      body.lineSequence().filter { it.isNotBlank() && !it.first().isWhitespace() }.lastOrNull()
        ?: return false
    return LIST_ITEM_REGEX.containsMatchIn(lastNonIndentedLine)
  }

  private fun startsWithListItem(body: String): Boolean {
    val firstNonBlankLine = body.lineSequence().firstOrNull { it.isNotBlank() } ?: return false
    return LIST_ITEM_REGEX.containsMatchIn(firstNonBlankLine)
  }

  private suspend fun readMarkdownResource(path: String): String? {
    return try {
      Res.readBytes(path).decodeToString()
    } catch (_: MissingResourceException) {
      null
    }
  }

  private data class ParsedChangelog(val preamble: String, val sections: List<ParsedSection>)

  private data class ParsedSection(val key: String, val title: String, val body: String)

  private data class MergedSection(val title: String, val bodies: MutableList<String>)
}
