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

import kotlin.test.Test
import kotlin.test.assertEquals

class ExpandedPostImageSizeTest {

  @Test
  fun compactWidthUsesExactSixteenByNineHeight() {
    val height =
      calculateExpandedPostImageHeightPx(
        widthPx = 728,
        aspectRatio = 16f / 9f,
        maxHeightPx = Int.MAX_VALUE,
      )

    assertEquals(410, height)
  }

  @Test
  fun mediumWidthCapsHeightAtMaxHeightWithoutOverflowing() {
    val height =
      calculateExpandedPostImageHeightPx(widthPx = 1544, aspectRatio = 16f / 9f, maxHeightPx = 500)

    assertEquals(500, height)
  }

  @Test
  fun expandedWidthCapsHeightAtExpandedMaxHeight() {
    val height =
      calculateExpandedPostImageHeightPx(widthPx = 1696, aspectRatio = 16f / 9f, maxHeightPx = 720)

    assertEquals(720, height)
  }

  @Test
  fun respectsMinHeightWhenGreaterThanMaxHeight() {
    val height =
      calculateExpandedPostImageHeightPx(
        widthPx = 1544,
        aspectRatio = 16f / 9f,
        maxHeightPx = 500,
        minHeightPx = 600,
      )

    assertEquals(600, height)
  }
}
