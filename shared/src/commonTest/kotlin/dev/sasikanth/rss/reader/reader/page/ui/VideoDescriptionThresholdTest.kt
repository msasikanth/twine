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

package dev.sasikanth.rss.reader.reader.page.ui

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.MarkdownParser

class VideoDescriptionThresholdTest {

  private val parser =
    MarkdownParser(
      flavour = GFMFlavourDescriptor(),
      cancellationToken = CancellationToken.NonCancellable,
    )

  @Test
  fun shortDescriptionWithMultipleNewlinesIsNotMarkedLong() {
    val markdown = "45 tonnes, 2000rpm, no brakes.\n\nWatch on YouTube.\n"
    val root = parser.buildMarkdownTreeFromString(markdown as CharSequence)

    assertTrue(hasNonWhitespaceMarkdownChildren(root.children))
    assertFalse(isLongVideoDescription(markdown, root.children))
  }

  @Test
  fun whitespaceOnlyDescriptionHasNoContentChildren() {
    val markdown = "\n\n   \n"
    val root = parser.buildMarkdownTreeFromString(markdown as CharSequence)

    assertFalse(hasNonWhitespaceMarkdownChildren(root.children))
  }

  @Test
  fun descriptionWithFiveParagraphsIsMarkedLong() {
    val markdown = (1..5).joinToString("\n\n") { "Paragraph $it" }
    val root = parser.buildMarkdownTreeFromString(markdown as CharSequence)

    assertTrue(isLongVideoDescription(markdown, root.children))
  }
}
