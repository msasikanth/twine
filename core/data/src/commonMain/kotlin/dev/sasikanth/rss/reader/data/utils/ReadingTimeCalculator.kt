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

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.math.ceil
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

data class ExtractedPostText(val plainText: String, val readingTimeMinutes: Int)

@Inject
class ReadingTimeCalculator(private val dispatchersProvider: DispatchersProvider) {

  companion object {
    private const val WORDS_PER_MINUTE = 200

    // An average word is ~5 chars; 1000 chars is roughly 200 words (1 min)
    private const val FAST_PATH_THRESHOLD = 1000

    private const val MAX_HTML_SIZE = 1_000_000 // 1MB

    const val MAX_INDEXED_BODY_CHARS = 50_000

    private const val CHROME_LANDMARK_SELECTOR =
      "script, style, noscript, template, svg, nav, footer, aside, form, dialog, " +
        "[role=navigation], [role=banner], [role=contentinfo], [role=complementary], " +
        "[role=search], [role=dialog], [hidden], [aria-hidden=true]"

    private val CHROME_EXACT_TOKENS =
      setOf(
        "readmore",
        "read-more",
        "related",
        "related-posts",
        "related-articles",
        "related-stories",
        "related-content",
        "more-stories",
        "more-from",
        "recommended",
        "recommended-posts",
        "popular-posts",
        "latest-posts",
        "recent-posts",
        "sidebar",
        "comments",
        "comment-section",
        "comment-list",
        "newsletter",
        "subscribe",
        "cookie-banner",
        "social-share",
        "share-buttons",
        "breadcrumbs",
        "pagination",
      )

    private val CHROME_SUFFIXES =
      listOf(
        "-readmore",
        "-read-more",
        "-related",
        "-related-posts",
        "-related-articles",
        "-related-stories",
        "-related-content",
        "-more-stories",
        "-more-from",
        "-recommended",
        "-popular-posts",
        "-latest-posts",
        "-recent-posts",
        "-sidebar",
        "-comments",
        "-comment-list",
        "-newsletter",
        "-breadcrumbs",
        "-pagination",
      )

    private val STATE_MODIFIER_PREFIXES =
      listOf("has-", "no-", "with-", "without-", "is-", "show-", "hide-", "enable-")

    private const val DOMINANT_ARTICLE_MIN_CHARS = 200
    private const val DOMINANT_ARTICLE_RATIO = 3

    private val HTML_TAG_REGEX = Regex("<[^>]*>")
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val MARKDOWN_FENCE_LINE_REGEX = Regex("^\\s*(?:```+|~~~+).*$", RegexOption.MULTILINE)
    private val MARKDOWN_IMAGE_REGEX = Regex("!\\[[^\\]]*]\\([^)]*\\)")
    private val MARKDOWN_LINK_REGEX = Regex("\\[([^\\]]*)]\\([^)]*\\)")
    private val MARKDOWN_INLINE_CODE_REGEX = Regex("`([^`]+)`")
    private val MARKDOWN_HORIZONTAL_RULE_REGEX =
      Regex("^\\s*(?:[-*_]\\s*){3,}$", RegexOption.MULTILINE)
    private val MARKDOWN_LEADING_SYNTAX_REGEX =
      Regex("^\\s{0,3}(?:#{1,6}\\s+|>+\\s*|[-*+]\\s+|\\d+[.)]\\s+)", RegexOption.MULTILINE)
    private val MARKDOWN_EMPHASIS_REGEX = Regex("[*_~]{1,3}")
  }

  /**
   * Estimates reading time. Uses Fast-Path for simple text and Ksoup for complex HTML.
   *
   * @return Int in minutes
   */
  suspend fun calculate(htmlContent: String?): Int {
    return extract(htmlContent).readingTimeMinutes
  }

  /**
   * Extracts plain text and estimates reading time in a single parse pass.
   *
   * Plain text is trimmed and capped at [MAX_INDEXED_BODY_CHARS] for FTS indexing, while reading
   * time is calculated from the full extracted text.
   *
   * When [stripPageChrome] is true (for full webpage HTML fetched from the source URL), non-article
   * page chrome such as navigation bars, sidebars, footers, and related-post widgets is stripped
   * before extracting text.
   */
  suspend fun extract(htmlContent: String?, stripPageChrome: Boolean = false): ExtractedPostText =
    withContext(dispatchersProvider.default) {
      if (htmlContent.isNullOrBlank()) {
        return@withContext ExtractedPostText(plainText = "", readingTimeMinutes = 0)
      }

      val plainText =
        when {
          htmlContent.length < FAST_PATH_THRESHOLD && !htmlContent.contains("<") -> {
            htmlContent.trim()
          }
          htmlContent.length > MAX_HTML_SIZE -> {
            htmlContent.take(MAX_HTML_SIZE).replace(HTML_TAG_REGEX, " ").trim()
          }
          else -> {
            try {
              if (stripPageChrome) {
                extractArticlePlainText(htmlContent)
              } else {
                Ksoup.parseBodyFragment(htmlContent).text().trim()
              }
            } catch (e: Exception) {
              htmlContent.replace(HTML_TAG_REGEX, " ").trim()
            }
          }
        }

      buildExtractedPostText(plainText)
    }

  /**
   * Extracts plain text and estimates reading time from Readability-cleaned Markdown content,
   * stripping link/image URLs and formatting markers so only readable prose is indexed.
   */
  suspend fun extractFromMarkdown(markdownContent: String?): ExtractedPostText =
    withContext(dispatchersProvider.default) {
      if (markdownContent.isNullOrBlank()) {
        return@withContext ExtractedPostText(plainText = "", readingTimeMinutes = 0)
      }

      val stripped =
        markdownContent
          .replace("\r\n", "\n")
          .replace('\r', '\n')
          .replace(MARKDOWN_FENCE_LINE_REGEX, "\n")
          .replace(MARKDOWN_IMAGE_REGEX, "")
          .replace(MARKDOWN_LINK_REGEX, "$1")
          .replace(MARKDOWN_INLINE_CODE_REGEX, "$1")
          .replace(HTML_TAG_REGEX, " ")
          .replace(MARKDOWN_HORIZONTAL_RULE_REGEX, "\n")
          .replace(MARKDOWN_LEADING_SYNTAX_REGEX, "")
          .replace(MARKDOWN_EMPHASIS_REGEX, "")
          .replace(WHITESPACE_REGEX, " ")
          .trim()

      buildExtractedPostText(stripped)
    }

  private fun buildExtractedPostText(plainText: String): ExtractedPostText {
    val readingTimeMinutes = calculateFromPlainText(plainText)
    val indexedText =
      if (plainText.length > MAX_INDEXED_BODY_CHARS) {
        plainText.take(MAX_INDEXED_BODY_CHARS)
      } else {
        plainText
      }

    return ExtractedPostText(plainText = indexedText, readingTimeMinutes = readingTimeMinutes)
  }

  private fun extractArticlePlainText(htmlContent: String): String {
    val document = Ksoup.parse(htmlContent)
    document.head().remove()
    val body = document.body()

    body.select(CHROME_LANDMARK_SELECTOR).remove()
    body.select("header").filter { it.closest("article") == null }.forEach { it.remove() }
    removeChromeContainers(body)

    val extracted = selectMainContentElement(body).text().trim()
    if (extracted.isNotBlank()) return extracted

    val fallbackDoc = Ksoup.parse(htmlContent)
    fallbackDoc.head().remove()
    fallbackDoc.select("script, style, noscript, template").remove()
    return fallbackDoc.body().text().trim()
  }

  private fun removeChromeContainers(body: Element) {
    val candidates =
      body.select("[class], [id]").filter { el ->
        val tag = el.tagName()
        tag != "body" &&
          tag != "html" &&
          tag != "main" &&
          tag != "article" &&
          el.selectFirst("main") == null &&
          hasChromeClassOrId(el)
      }
    candidates.forEach { el ->
      if (el.parent() != null) {
        el.remove()
      }
    }
  }

  private fun hasChromeClassOrId(element: Element): Boolean {
    val raw = "${element.id()} ${element.className()}"
    if (raw.isBlank()) return false

    return raw.lowercase().split(WHITESPACE_REGEX).any { rawToken ->
      val token = rawToken.replace('_', '-')
      if (token.isEmpty()) return@any false
      if (STATE_MODIFIER_PREFIXES.any { prefix -> token.startsWith(prefix) }) return@any false
      if (token.endsWith("-enabled") || token.endsWith("-disabled")) return@any false
      token in CHROME_EXACT_TOKENS || CHROME_SUFFIXES.any { suffix -> token.endsWith(suffix) }
    }
  }

  private fun selectMainContentElement(body: Element): Element {
    val articles = body.select("article").filter { it.text().isNotBlank() }
    if (articles.size == 1) {
      return articles.first()
    }
    if (articles.size > 1) {
      val sorted = articles.sortedByDescending { it.text().length }
      val largest = sorted[0]
      val secondLargest = sorted[1]
      val largestLen = largest.text().length
      val secondLen = secondLargest.text().length
      if (
        largestLen >= DOMINANT_ARTICLE_MIN_CHARS && largestLen >= secondLen * DOMINANT_ARTICLE_RATIO
      ) {
        return largest
      }
    }

    val mains = body.select("main").filter { it.text().isNotBlank() }
    if (mains.size == 1) {
      return mains.first()
    }

    return body
  }

  private fun calculateFromPlainText(text: String): Int {
    val wordCount = text.trim().split(WHITESPACE_REGEX).count { it.isNotEmpty() }

    return if (wordCount > 0) {
      ceil(wordCount.toDouble() / WORDS_PER_MINUTE).toInt()
    } else {
      0
    }
  }
}
