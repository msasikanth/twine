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

package dev.sasikanth.rss.reader.utils

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.ui.unit.IntSize
import kotlin.test.Test
import kotlin.test.assertEquals

class LazyListPagingTest {

  @Test
  fun nextPageSnapsToFirstPartiallyClippedBottomItemBelowTopBar() {
    // Top bar overlay = 220px, pagination bar starts at 2400px.
    // Item 0: spacer 0..220, items 1..4 fully visible, item 5 clipped (2220..2720).
    val info =
      fakeLayoutInfo(
        totalItems = 20,
        viewportHeight = 2560,
        items =
          listOf(
            fakeItem(index = 0, offset = 0, size = 220),
            fakeItem(index = 1, offset = 220, size = 500),
            fakeItem(index = 2, offset = 720, size = 500),
            fakeItem(index = 3, offset = 1220, size = 500),
            fakeItem(index = 4, offset = 1720, size = 500),
            fakeItem(index = 5, offset = 2220, size = 500),
          ),
      )

    assertEquals(
      ListPageScrollTarget.Item(index = 5, scrollOffset = -220),
      resolveNextListPageTarget(layoutInfo = info, visibleTopPx = 220, visibleBottomPx = 2400),
    )
  }

  @Test
  fun nextPageAdvancesToFollowingItemWhenAllVisibleItemsFitCleanly() {
    val info =
      fakeLayoutInfo(
        totalItems = 10,
        viewportHeight = 1600,
        items =
          listOf(
            fakeItem(index = 0, offset = 0, size = 400),
            fakeItem(index = 1, offset = 400, size = 400),
            fakeItem(index = 2, offset = 800, size = 400),
          ),
      )

    assertEquals(
      ListPageScrollTarget.Item(index = 3, scrollOffset = 0),
      resolveNextListPageTarget(layoutInfo = info, visibleTopPx = 0, visibleBottomPx = 1400),
    )
  }

  @Test
  fun previousPageSnapsToFirstCleanItemBelowTopBar() {
    // After scrolling backward from anchorIndex = 9, item 4 is partially under top bar (-100..400),
    // and item 5 starts cleanly below top bar (400..900).
    val info =
      fakeLayoutInfo(
        totalItems = 20,
        viewportHeight = 2560,
        items =
          listOf(
            fakeItem(index = 4, offset = -100, size = 500),
            fakeItem(index = 5, offset = 400, size = 500),
            fakeItem(index = 6, offset = 900, size = 500),
          ),
      )

    assertEquals(
      ListPageScrollTarget.Item(index = 5, scrollOffset = -220),
      resolvePreviousListPageSnapTarget(layoutInfo = info, anchorIndex = 9, visibleTopPx = 220),
    )
  }

  @Test
  fun previousPageSnapsToZeroWhenReturningToFirstPostUnderTopSpacer() {
    val info =
      fakeLayoutInfo(
        totalItems = 20,
        viewportHeight = 2560,
        items =
          listOf(
            fakeItem(index = 0, offset = 0, size = 220),
            fakeItem(index = 1, offset = 220, size = 500),
            fakeItem(index = 2, offset = 720, size = 500),
          ),
      )

    assertEquals(
      ListPageScrollTarget.Item(index = 0, scrollOffset = 0),
      resolvePreviousListPageSnapTarget(layoutInfo = info, anchorIndex = 5, visibleTopPx = 220),
    )
  }

  private fun fakeItem(index: Int, offset: Int, size: Int): LazyListItemInfo =
    object : LazyListItemInfo {
      override val index: Int = index
      override val key: Any = index
      override val offset: Int = offset
      override val size: Int = size
    }

  private fun fakeLayoutInfo(
    totalItems: Int,
    viewportHeight: Int,
    items: List<LazyListItemInfo>,
  ): LazyListLayoutInfo =
    object : LazyListLayoutInfo {
      override val visibleItemsInfo: List<LazyListItemInfo> = items
      override val viewportStartOffset: Int = 0
      override val viewportEndOffset: Int = viewportHeight
      override val totalItemsCount: Int = totalItems
      override val viewportSize: IntSize = IntSize(1080, viewportHeight)
      override val orientation: Orientation = Orientation.Vertical
      override val reverseLayout: Boolean = false
      override val beforeContentPadding: Int = 0
      override val afterContentPadding: Int = 0
      override val mainAxisItemSpacing: Int = 0
    }
}
