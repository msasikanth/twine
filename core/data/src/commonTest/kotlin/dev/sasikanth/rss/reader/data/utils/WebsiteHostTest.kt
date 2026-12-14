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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WebsiteHostTest {

  @Test
  fun feedsFromTheSameWebsiteShareAHost() {
    assertEquals("taz.de", websiteHostOf("https://www.taz.de/"))
    assertEquals("taz.de", websiteHostOf("https://taz.de/Oeko/!p4610/"))
  }

  @Test
  fun portsCaseAndMissingSchemeAreNormalized() {
    assertEquals("example.com", websiteHostOf("http://Example.com:8080/blog"))
    assertEquals("example.org", websiteHostOf("example.org"))
    assertEquals("github.com", websiteHostOf("https://github.com/msasikanth/twine/releases"))
  }

  @Test
  fun singleCreatorPagesOnSharedPlatformsAreNotGrouped() {
    assertNull(websiteHostOf("https://www.youtube.com/channel/UC1"))
    assertNull(websiteHostOf("https://www.youtube.com/@handle"))
    assertNull(websiteHostOf("https://old.reddit.com/r/kotlin"))
    assertNull(websiteHostOf("https://chaos.social/@linus"))
    assertNull(websiteHostOf("https://lemmy.ml/c/linux"))
  }

  @Test
  fun blankLinksHaveNoHost() {
    assertNull(websiteHostOf(""))
    assertNull(websiteHostOf("   "))
  }
}
