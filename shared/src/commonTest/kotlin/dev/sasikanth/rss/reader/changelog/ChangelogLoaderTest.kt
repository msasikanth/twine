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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class ChangelogLoaderTest {

  @Test
  fun mergesCommonAndPlatformSectionsUnderSharedHeadings() {
    val common =
      """
      ## Features

      - **Common Feature**: Available everywhere.

      ## Changes

      - **Common Change**: Improved sync.

      ## Fixes

      - Fixed common bug.
      """
        .trimIndent()

    val android =
      """
      ## Changes

      - **Android Widget**: Updated preview.

      ## Fixes

      - Fixed Android icon switch.
      """
        .trimIndent()

    val merged = ChangelogLoader.merge(common = common, platform = android)

    assertEquals(
      """
      ## Features

      - **Common Feature**: Available everywhere.

      ## Changes

      - **Common Change**: Improved sync.
      - **Android Widget**: Updated preview.

      ## Fixes

      - Fixed common bug.
      - Fixed Android icon switch.
      """
        .trimIndent(),
      merged,
    )
  }

  @Test
  fun ordersPlatformOnlyCanonicalSectionsBeforeLaterCommonSections() {
    val common =
      """
      ## Changes

      - **Common Change**: Faster startup.

      ## Fixes

      - Fixed common crash.
      """
        .trimIndent()

    val desktop =
      """
      ## Features

      - **App Icon Badge**: Show unread count on the app icon.
      """
        .trimIndent()

    val merged = ChangelogLoader.merge(common = common, platform = desktop)

    assertEquals(
      """
      ## Features

      - **App Icon Badge**: Show unread count on the app icon.

      ## Changes

      - **Common Change**: Faster startup.

      ## Fixes

      - Fixed common crash.
      """
        .trimIndent(),
      merged,
    )
  }

  @Test
  fun skipsEmptySectionsAndHandlesEmptyPlatformChangelog() {
    val common =
      """
      ## Features

      - **Highlights**: Highlight passages.

      ## Changes

      ## Fixes

      - Fixed crash.
      """
        .trimIndent()

    val platform =
      """
      ## Features

      ## Changes

      ## Fixes
      """
        .trimIndent()

    assertEquals(
      """
      ## Features

      - **Highlights**: Highlight passages.

      ## Fixes

      - Fixed crash.
      """
        .trimIndent(),
      ChangelogLoader.merge(common = common, platform = platform),
    )
  }

  @Test
  fun preservesNestedSubheadingsAndPreamble() {
    val common =
      """
      A short release note intro.

      ## Features

      ### Reader

      - **Find in Article**: Search inside articles.
      """
        .trimIndent()

    val platform =
      """
      ## Features

      - **Desktop Shortcuts**: Navigate faster.

      ## Notes

      - Requires macOS 13 or newer.
      """
        .trimIndent()

    assertEquals(
      """
      A short release note intro.

      ## Features

      ### Reader

      - **Find in Article**: Search inside articles.
      - **Desktop Shortcuts**: Navigate faster.

      ## Notes

      - Requires macOS 13 or newer.
      """
        .trimIndent(),
      ChangelogLoader.merge(common = common, platform = platform),
    )
  }

  @Test
  fun loadReadsCommonAndSelectedPlatformFile() = runTest {
    val files =
      mapOf(
        "files/changelog/common.md" to "## Fixes\n\n- Common fix.",
        "files/changelog/android.md" to "## Fixes\n\n- Android fix.",
        "files/changelog/ios.md" to "## Fixes\n\n- iOS fix.",
        "files/changelog/desktop.md" to "## Fixes\n\n- Desktop fix.",
      )

    assertEquals(
      "## Fixes\n\n- Common fix.\n- Android fix.",
      ChangelogLoader.load(AppPlatform.Android) { path -> files[path] },
    )
    assertEquals(
      "## Fixes\n\n- Common fix.\n- iOS fix.",
      ChangelogLoader.load(AppPlatform.iOS) { path -> files[path] },
    )
    assertEquals(
      "## Fixes\n\n- Common fix.\n- Desktop fix.",
      ChangelogLoader.load(AppPlatform.Desktop) { path -> files[path] },
    )
  }

  @Test
  fun loadGracefullyHandlesMissingPlatformFile() = runTest {
    val files = mapOf("files/changelog/common.md" to "## Features\n\n- **Common**: Works.")

    assertEquals(
      "## Features\n\n- **Common**: Works.",
      ChangelogLoader.load(AppPlatform.iOS) { path -> files[path] },
    )
  }

  @Test
  fun loadBundledResourcesProducesMergedChangelogForEveryPlatform() = runTest {
    for (platform in AppPlatform.entries) {
      val content = ChangelogLoader.load(platform)
      assertTrue(content.isNotBlank(), "Expected non-blank changelog for $platform")

      val headings =
        content
          .lineSequence()
          .filter { it.startsWith("## ") }
          .map { it.removePrefix("## ").trim().lowercase() }
          .toList()
      assertTrue(headings.isNotEmpty(), "Expected at least one section heading for $platform")
      assertEquals(headings.distinct(), headings, "Duplicate section headings for $platform")
    }
  }
}
