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

import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class ReadingTimeCalculatorTest {

  private val dispatchersProvider =
    object : DispatchersProvider {
      override val io: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val main: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val default: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val databaseRead: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val databaseWrite: CoroutineDispatcher = UnconfinedTestDispatcher()
    }

  private val calculator = ReadingTimeCalculator(dispatchersProvider)

  @Test
  fun stripPageChromeRemovesNavigationRelatedStoriesAndFootersWhileKeepingArticleHeader() =
    runTest {
      val html =
        """
        <html>
          <body>
            <header class="site-header">
              <nav><a href="/meta">Meta Coverage</a></nav>
            </header>
            <main class="gh-main">
              <article class="gh-article post has_sidebar comments-enabled">
                <header class="gh-article-header">
                  <h1>The Dead Internet Is Worse Than We Could Have Ever Imagined</h1>
                </header>
                <section class="gh-content">
                  <p>New dead internet just dropped.</p>
                </section>
              </article>
              <section class="gh-readmore">
                <article class="gh-card">
                  <h3>Meta Has Created a Circular Dead Internet of AI Advertising Hell</h3>
                </article>
              </section>
            </main>
            <aside class="newsletter">Subscribe to Meta updates</aside>
            <footer class="gh-foot">Copyright Meta Links</footer>
          </body>
        </html>
        """
          .trimIndent()

      val extracted = calculator.extract(html, stripPageChrome = true)

      assertTrue(extracted.plainText.contains("The Dead Internet Is Worse Than We Could Have Ever"))
      assertTrue(extracted.plainText.contains("New dead internet just dropped."))
      assertFalse(extracted.plainText.contains("Meta", ignoreCase = true))
    }

  @Test
  fun stripPageChromeSelectsDominantArticleWhenMultipleArticlesExistWithoutChromeClasses() =
    runTest {
      val mainBody = List(60) { "readable" }.joinToString(" ")
      val html =
        """
        <html>
          <body>
            <article><p>$mainBody</p></article>
            <article><h3>Meta Has Created Something</h3></article>
          </body>
        </html>
        """
          .trimIndent()

      val extracted = calculator.extract(html, stripPageChrome = true)

      assertTrue(extracted.plainText.contains("readable"))
      assertFalse(extracted.plainText.contains("Meta", ignoreCase = true))
    }

  @Test
  fun stripPageChromePreservesWrappersWithStateModifierClassesAndFallsBackIfEmpty() = runTest {
    val withModifiers =
      """
      <html>
        <body>
          <div class="layout has-sidebar has_sidebar with-comments">
            <p>Actual article prose stays intact.</p>
          </div>
        </body>
      </html>
      """
        .trimIndent()

    val extracted = calculator.extract(withModifiers, stripPageChrome = true)
    assertTrue(extracted.plainText.contains("Actual article prose stays intact."))

    val chromeOnly = "<html><body><aside><p>Fallback body text</p></aside></body></html>"
    val fallback = calculator.extract(chromeOnly, stripPageChrome = true)
    assertEquals("Fallback body text", fallback.plainText)
  }

  @Test
  fun extractFromMarkdownStripsUrlsImagesAndFormattingWhileKeepingProse() = runTest {
    val markdown =
      """
      # Main Heading

      Read [this report](https://www.404media.co/meta-advertising-hell/) carefully.

      ![Meta hero](https://cdn.example.com/meta.jpg)

      [![Linked](https://cdn.example.com/meta2.jpg)](https://example.com/meta-link)

      > A **quoted** _sentence_ with `inlineCode`.

      ```kotlin
      val value = 42
      ```
      """
        .trimIndent()

    val extracted = calculator.extractFromMarkdown(markdown)

    assertTrue(extracted.plainText.contains("Main Heading"))
    assertTrue(extracted.plainText.contains("Read this report carefully."))
    assertTrue(extracted.plainText.contains("A quoted sentence with inlineCode."))
    assertTrue(extracted.plainText.contains("val value = 42"))
    assertFalse(extracted.plainText.contains("meta", ignoreCase = true))
    assertFalse(extracted.plainText.contains("https://"))
    assertEquals(1, extracted.readingTimeMinutes)
  }
}
