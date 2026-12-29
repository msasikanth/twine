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

import dev.sasikanth.rss.reader.core.model.local.BlockedWord
import dev.sasikanth.rss.reader.core.model.local.BlockedWordTarget

private val ORDERED_TARGETS =
  listOf(BlockedWordTarget.Title, BlockedWordTarget.Body, BlockedWordTarget.Author)

fun encodeBlockedWordTargets(targets: Set<BlockedWordTarget>): String {
  val effective = targets.ifEmpty { BlockedWordTarget.DEFAULT }
  return ORDERED_TARGETS.filter { it in effective }.joinToString(separator = ",") { it.name }
}

fun decodeBlockedWordTargets(raw: String?): Set<BlockedWordTarget> {
  if (raw.isNullOrBlank()) return BlockedWordTarget.DEFAULT
  val decoded =
    raw
      .split(',')
      .mapNotNull { token ->
        val trimmed = token.trim()
        BlockedWordTarget.entries.firstOrNull { it.name == trimmed }
      }
      .toSet()
  return decoded.ifEmpty { BlockedWordTarget.DEFAULT }
}

fun encodeScopeIds(ids: Set<String>): String {
  return ids
    .asSequence()
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .distinct()
    .sorted()
    .joinToString(",")
}

fun decodeScopeIds(raw: String?): Set<String> {
  if (raw.isNullOrBlank()) return emptySet()
  return raw.split(',').asSequence().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
}

data class CompiledBlockedWord(
  val rule: BlockedWord,
  val normalizedTerm: String,
  val effectiveFeedIds: Set<String>?,
) {
  val checksTitle: Boolean
    get() = BlockedWordTarget.Title in rule.targets

  val checksBody: Boolean
    get() = BlockedWordTarget.Body in rule.targets

  val checksAuthor: Boolean
    get() = BlockedWordTarget.Author in rule.targets
}

fun compileBlockedWord(
  rule: BlockedWord,
  groupFeeds: Map<String, Set<String>>,
): CompiledBlockedWord? {
  val trimmed = rule.content.trim()
  if (trimmed.isEmpty()) return null

  val normalizedTerm = normalizeForMatching(trimmed)
  if (normalizedTerm.isEmpty()) return null

  val effectiveFeedIds =
    if (rule.isGlobal) {
      null
    } else {
      buildSet<String> {
        addAll(rule.feedIds)
        rule.groupIds.forEach { groupId -> groupFeeds[groupId]?.let { addAll(it) } }
      }
    }

  if (effectiveFeedIds != null && effectiveFeedIds.isEmpty()) {
    return null
  }

  return CompiledBlockedWord(
    rule = rule,
    normalizedTerm = normalizedTerm,
    effectiveFeedIds = effectiveFeedIds,
  )
}

internal class NormalizedPostText(
  rawTitle: String,
  rawDescription: String,
  rawBody: String,
  rawAuthors: List<String>,
) {
  val title: String by lazy(LazyThreadSafetyMode.NONE) { normalizeForMatching(rawTitle) }
  val description: String by
    lazy(LazyThreadSafetyMode.NONE) { normalizeForMatching(rawDescription) }
  val body: String by lazy(LazyThreadSafetyMode.NONE) { normalizeForMatching(rawBody) }
  val authors: List<String> by
    lazy(LazyThreadSafetyMode.NONE) { rawAuthors.map(::normalizeForMatching) }
}

internal fun matchesBlockedWord(rule: CompiledBlockedWord, text: NormalizedPostText): Boolean {
  val wholeWord = rule.rule.matchWholeWord
  val term = rule.normalizedTerm

  if (rule.checksTitle && matchesNormalizedText(text.title, term, wholeWord)) return true
  if (
    rule.checksBody &&
      (matchesNormalizedText(text.description, term, wholeWord) ||
        matchesNormalizedText(text.body, term, wholeWord))
  ) {
    return true
  }
  if (
    rule.checksAuthor &&
      text.authors.any { author -> matchesNormalizedText(author, term, wholeWord) }
  ) {
    return true
  }
  return false
}

fun matchesBlockedWord(
  rule: CompiledBlockedWord,
  title: String,
  description: String,
  bodyPlainText: String,
  authors: List<String>,
): Boolean {
  val normalized =
    NormalizedPostText(
      rawTitle = title,
      rawDescription = description,
      rawBody = bodyPlainText,
      rawAuthors = authors,
    )
  return matchesBlockedWord(rule, normalized)
}

fun matchesText(text: String, normalizedTerm: String, matchWholeWord: Boolean): Boolean {
  if (text.isEmpty() || normalizedTerm.isEmpty()) return false
  return matchesNormalizedText(normalizeForMatching(text), normalizedTerm, matchWholeWord)
}

internal fun matchesNormalizedText(
  normalizedText: String,
  normalizedTerm: String,
  matchWholeWord: Boolean,
): Boolean {
  if (normalizedText.isEmpty() || normalizedTerm.isEmpty()) return false
  if (!matchWholeWord) {
    return normalizedText.contains(normalizedTerm)
  }

  val requireStartBoundary = isWordChar(normalizedTerm.first())
  val requireEndBoundary = isWordChar(normalizedTerm.last())

  var searchFrom = 0
  while (searchFrom <= normalizedText.length - normalizedTerm.length) {
    val index = normalizedText.indexOf(normalizedTerm, startIndex = searchFrom)
    if (index < 0) return false

    val endIndex = index + normalizedTerm.length
    val startOk = !requireStartBoundary || index == 0 || !isWordChar(normalizedText[index - 1])
    val endOk =
      !requireEndBoundary ||
        endIndex == normalizedText.length ||
        !isWordChar(normalizedText[endIndex])

    if (startOk && endOk) return true
    searchFrom = index + 1
  }
  return false
}

private fun isWordChar(ch: Char): Boolean {
  return ch.isLetterOrDigit() ||
    ch.category == CharCategory.NON_SPACING_MARK ||
    ch.category == CharCategory.COMBINING_SPACING_MARK ||
    ch.category == CharCategory.ENCLOSING_MARK
}

private fun normalizeForMatching(value: String): String {
  if (value.isEmpty()) return ""
  val lowered = value.lowercase()
  var needsTransform = false
  var prevWasSpace = false
  for (i in lowered.indices) {
    val ch = lowered[i]
    when {
      ch in '\u2018'..'\u201F' -> {
        needsTransform = true
        break
      }
      ch == ' ' -> {
        if (prevWasSpace) {
          needsTransform = true
          break
        }
        prevWasSpace = true
      }
      ch.isWhitespace() -> {
        needsTransform = true
        break
      }
      else -> prevWasSpace = false
    }
  }
  if (!needsTransform) return lowered

  val sb = StringBuilder(lowered.length)
  var pendingSpace = false
  for (i in lowered.indices) {
    val ch = lowered[i]
    if (ch.isWhitespace()) {
      if (sb.isNotEmpty()) {
        pendingSpace = true
      }
    } else {
      if (pendingSpace) {
        sb.append(' ')
        pendingSpace = false
      }
      sb.append(
        when (ch) {
          '\u2018',
          '\u2019',
          '\u201A',
          '\u201B' -> '\''
          '\u201C',
          '\u201D',
          '\u201E',
          '\u201F' -> '"'
          else -> ch
        }
      )
    }
  }
  return sb.toString()
}
