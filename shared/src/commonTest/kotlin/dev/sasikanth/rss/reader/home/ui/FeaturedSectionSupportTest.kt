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

package dev.sasikanth.rss.reader.home.ui

import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.resources.icons.Platform
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FeaturedSectionSupportTest {

  @Test
  fun desktopNeverSupportsFeaturedSectionRegardlessOfWindowWidth() {
    assertFalse(
      isFeaturedSectionSupported(
        platform = Platform.Desktop,
        rootWindowSizeClass = WindowSizeClass(widthDp = 412f, heightDp = 892f),
      )
    )
    assertFalse(
      isFeaturedSectionSupported(
        platform = Platform.Desktop,
        rootWindowSizeClass = WindowSizeClass(widthDp = 700f, heightDp = 892f),
      )
    )
    assertFalse(
      isFeaturedSectionSupported(
        platform = Platform.Desktop,
        rootWindowSizeClass = WindowSizeClass(widthDp = 1200f, heightDp = 800f),
      )
    )
  }

  @Test
  fun mobileAndTabletSupportFeaturedSectionInCompactAndMediumLayouts() {
    val compact = WindowSizeClass(widthDp = 412f, heightDp = 892f)
    val mediumUpperBound = WindowSizeClass(widthDp = 839f, heightDp = 892f)

    assertTrue(isFeaturedSectionSupported(Platform.Android, compact))
    assertTrue(isFeaturedSectionSupported(Platform.Apple, compact))
    assertTrue(isFeaturedSectionSupported(Platform.Android, mediumUpperBound))
    assertTrue(isFeaturedSectionSupported(Platform.Apple, mediumUpperBound))
  }

  @Test
  fun mobileAndTabletHideFeaturedSectionInExpandedAndLargeLayouts() {
    val expandedLowerBound = WindowSizeClass(widthDp = 840f, heightDp = 892f)
    val large = WindowSizeClass(widthDp = 1200f, heightDp = 892f)

    assertFalse(isFeaturedSectionSupported(Platform.Android, expandedLowerBound))
    assertFalse(isFeaturedSectionSupported(Platform.Apple, expandedLowerBound))
    assertFalse(isFeaturedSectionSupported(Platform.Android, large))
    assertFalse(isFeaturedSectionSupported(Platform.Apple, large))
  }
}
