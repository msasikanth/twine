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
package dev.sasikanth.rss.reader.reader.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class ImageViewerZoomTest {

  @Test
  fun scalesWithinBounds() {
    assertEquals(
      1.25f,
      resolveTargetImageZoom(currentScale = 1f, factor = 1.25f, minZoom = 1f, maxZoom = 4f),
    )
    assertEquals(
      1.6f,
      resolveTargetImageZoom(currentScale = 2f, factor = 0.8f, minZoom = 1f, maxZoom = 4f),
    )
  }

  @Test
  fun clampsAtMinAndMaxZoom() {
    assertEquals(
      4f,
      resolveTargetImageZoom(currentScale = 3.5f, factor = 1.25f, minZoom = 1f, maxZoom = 4f),
    )
    assertEquals(
      1f,
      resolveTargetImageZoom(currentScale = 1.1f, factor = 0.8f, minZoom = 1f, maxZoom = 4f),
    )
  }
}
