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

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.test.Test
import kotlin.test.assertEquals

class EInkReaderComponentsTest {

  private val viewport = IntSize(width = 400, height = 800)

  @Test
  fun classifyTapZonesInLtr() {
    assertEquals(
      EInkTapZone.PreviousPage,
      classifyEInkTapZone(Offset(50f, 400f), viewport, LayoutDirection.Ltr),
    )
    assertEquals(
      EInkTapZone.NextPage,
      classifyEInkTapZone(Offset(350f, 400f), viewport, LayoutDirection.Ltr),
    )
    assertEquals(
      EInkTapZone.PreviousPage,
      classifyEInkTapZone(Offset(200f, 60f), viewport, LayoutDirection.Ltr),
    )
    assertEquals(
      EInkTapZone.NextPage,
      classifyEInkTapZone(Offset(200f, 700f), viewport, LayoutDirection.Ltr),
    )
    assertEquals(
      EInkTapZone.ToggleChrome,
      classifyEInkTapZone(Offset(200f, 400f), viewport, LayoutDirection.Ltr),
    )
  }

  @Test
  fun classifyTapZonesInRtlFlipsHorizontalEdges() {
    assertEquals(
      EInkTapZone.NextPage,
      classifyEInkTapZone(Offset(50f, 400f), viewport, LayoutDirection.Rtl),
    )
    assertEquals(
      EInkTapZone.PreviousPage,
      classifyEInkTapZone(Offset(350f, 400f), viewport, LayoutDirection.Rtl),
    )
    assertEquals(
      EInkTapZone.ToggleChrome,
      classifyEInkTapZone(Offset(200f, 400f), viewport, LayoutDirection.Rtl),
    )
  }

  @Test
  fun classifyTapZonesHandlesEmptyViewport() {
    assertEquals(EInkTapZone.ToggleChrome, classifyEInkTapZone(Offset.Zero, IntSize.Zero))
  }

  @Test
  fun computeProgressPercentHandlesBoundariesAndMidArticle() {
    val emptyInfo = fakeLayoutInfo(totalItems = 0, visibleSizes = emptyList(), viewportHeight = 800)
    assertEquals(0, computeReaderScrollProgressPercent(emptyInfo, 0, 0, canScrollForward = false))

    val fullInfo =
      fakeLayoutInfo(
        totalItems = 20,
        visibleSizes = listOf(200, 200, 200, 200),
        viewportHeight = 800,
      )
    assertEquals(0, computeReaderScrollProgressPercent(fullInfo, 0, 0, canScrollForward = true))
    assertEquals(100, computeReaderScrollProgressPercent(fullInfo, 16, 0, canScrollForward = false))

    val midPercent = computeReaderScrollProgressPercent(fullInfo, 8, 0, canScrollForward = true)
    assertEquals(50, midPercent)
  }

  private fun fakeLayoutInfo(
    totalItems: Int,
    visibleSizes: List<Int>,
    viewportHeight: Int,
  ): LazyListLayoutInfo =
    object : LazyListLayoutInfo {
      override val visibleItemsInfo: List<LazyListItemInfo> =
        visibleSizes.mapIndexed { idx, itemSize ->
          object : LazyListItemInfo {
            override val index: Int = idx
            override val key: Any = idx
            override val offset: Int = idx * itemSize
            override val size: Int = itemSize
          }
        }
      override val viewportStartOffset: Int = 0
      override val viewportEndOffset: Int = viewportHeight
      override val totalItemsCount: Int = totalItems
      override val viewportSize: IntSize = IntSize(400, viewportHeight)
      override val orientation: Orientation = Orientation.Vertical
      override val reverseLayout: Boolean = false
      override val beforeContentPadding: Int = 0
      override val afterContentPadding: Int = 0
      override val mainAxisItemSpacing: Int = 0
    }
}
