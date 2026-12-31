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

package dev.sasikanth.rss.reader.app

import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DeepLinkParserTest {

  @Test
  fun parsePaywallUriReturnsPaywallScreen() {
    assertEquals(Screen.Paywall, DeepLinkParser.parse("twine://paywall"))
  }

  @Test
  fun parseAddUriReturnsAddFeedScreen() {
    assertEquals(Screen.AddFeed, DeepLinkParser.parse("twine://add"))
  }

  @Test
  fun parseBookmarksUriReturnsMainWithBookmarksTab() {
    assertEquals(
      Screen.Main(startTab = Screen.Main.TAB_BOOKMARKS),
      DeepLinkParser.parse("twine://bookmarks"),
    )
  }

  @Test
  fun parseReaderUriReturnsReaderScreen() {
    val args =
      ReaderScreenArgs(
        postIndex = 2,
        postId = "post-123",
        fromScreen = ReaderScreenArgs.FromScreen.UnreadWidget,
      )
    val uri = Screen.Reader(args).toRoute()

    assertEquals(Screen.Reader(args), DeepLinkParser.parse(uri))
  }

  @Test
  fun parseUnknownOrInvalidUriReturnsNull() {
    assertNull(DeepLinkParser.parse("twine://unknown"))
    assertNull(DeepLinkParser.parse("twine://reader/not-valid-json"))
    assertNull(DeepLinkParser.parse("https://example.com"))
  }
}
