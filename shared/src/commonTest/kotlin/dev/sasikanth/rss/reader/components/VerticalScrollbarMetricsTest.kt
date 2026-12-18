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

package dev.sasikanth.rss.reader.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class VerticalScrollbarMetricsTest {

  @Test
  fun hidesScrollbarWhenListCannotScroll() {
    val cache = LazyListHeightCache()
    val metrics =
      cache.computeMetrics(
        totalItemsCount = 5,
        firstVisibleItemIndex = 0,
        firstVisibleItemScrollOffset = 0,
        visibleItems = (0 until 5).map { ScrollbarItemInfo(it, "item-$it", it * 100, 100) },
        viewportHeight = 800,
        beforeContentPadding = 0,
        afterContentPadding = 0,
        mainAxisItemSpacing = 0,
        canScrollBackward = false,
        canScrollForward = false,
      )

    assertEquals(0.0, metrics.maxScrollOffset, 1e-6)
    assertEquals(0.0, metrics.scrollOffset, 1e-6)
  }

  @Test
  fun computesExactPixelOffsetsWithContentPadding() {
    val cache = LazyListHeightCache()

    val atTop =
      cache.computeMetrics(
        totalItemsCount = 10,
        firstVisibleItemIndex = 0,
        firstVisibleItemScrollOffset = 0,
        visibleItems = (0 until 7).map { ScrollbarItemInfo(it, "post-$it", it * 100, 100) },
        viewportHeight = 800,
        beforeContentPadding = 80,
        afterContentPadding = 200,
        mainAxisItemSpacing = 0,
        canScrollBackward = false,
        canScrollForward = true,
      )

    assertEquals(0.0, atTop.scrollOffset, 1e-6)
    assertEquals(800.0, atTop.viewportSize, 1e-6)
    assertEquals(1280.0, atTop.contentSize, 1e-6)

    val inMiddle =
      cache.computeMetrics(
        totalItemsCount = 10,
        firstVisibleItemIndex = 2,
        firstVisibleItemScrollOffset = 37,
        visibleItems =
          (2 until 10).map { ScrollbarItemInfo(it, "post-$it", (it - 2) * 100 - 37, 100) },
        viewportHeight = 800,
        beforeContentPadding = 80,
        afterContentPadding = 200,
        mainAxisItemSpacing = 0,
        canScrollBackward = true,
        canScrollForward = true,
      )

    assertEquals(237.0, inMiddle.scrollOffset, 1e-6)
    assertEquals(1280.0, inMiddle.contentSize, 1e-6)

    val atBottom =
      cache.computeMetrics(
        totalItemsCount = 10,
        firstVisibleItemIndex = 4,
        firstVisibleItemScrollOffset = 80,
        visibleItems =
          (4 until 10).map { ScrollbarItemInfo(it, "post-$it", (it - 4) * 100 - 80, 100) },
        viewportHeight = 800,
        beforeContentPadding = 80,
        afterContentPadding = 200,
        mainAxisItemSpacing = 0,
        canScrollBackward = true,
        canScrollForward = false,
      )

    assertEquals(480.0, atBottom.maxScrollOffset, 1e-6)
    assertEquals(480.0, atBottom.scrollOffset, 1e-6)
  }

  @Test
  fun staysLinearAcrossTallHeroHeaderAndZeroHeightMarkdownEolNodes() {
    val cache = LazyListHeightCache()
    // Simulates ArticleReaderPage: item 0 is a 550px header, followed by 15 paragraphs (100px)
    // each separated by two 0px EOL nodes (total 46 items; expected content = 550 + 1500 = 2050).
    val initialVisible =
      listOf(
        ScrollbarItemInfo(0, "reader-header", 0, 550),
        ScrollbarItemInfo(1, "p-1", 550, 100),
        ScrollbarItemInfo(2, "eol-2", 650, 0),
        ScrollbarItemInfo(3, "eol-3", 650, 0),
        ScrollbarItemInfo(4, "p-4", 650, 100),
        ScrollbarItemInfo(5, "eol-5", 750, 0),
        ScrollbarItemInfo(6, "eol-6", 750, 0),
      )

    val atTop =
      cache.computeMetrics(
        totalItemsCount = 46,
        firstVisibleItemIndex = 0,
        firstVisibleItemScrollOffset = 0,
        visibleItems = initialVisible,
        viewportHeight = 750,
        beforeContentPadding = 0,
        afterContentPadding = 0,
        mainAxisItemSpacing = 0,
        canScrollBackward = false,
        canScrollForward = true,
      )

    assertEquals(2050.0, atTop.contentSize, 1e-3)
    assertEquals(750.0, atTop.viewportSize, 1e-6)

    // Scroll past header (550px), paragraph 1 (100px), and both 0px EOL nodes -> exactly 650px.
    val afterEol =
      cache.computeMetrics(
        totalItemsCount = 46,
        firstVisibleItemIndex = 4,
        firstVisibleItemScrollOffset = 0,
        visibleItems =
          listOf(
            ScrollbarItemInfo(4, "p-4", 0, 100),
            ScrollbarItemInfo(5, "eol-5", 100, 0),
            ScrollbarItemInfo(6, "eol-6", 100, 0),
            ScrollbarItemInfo(7, "p-7", 100, 100),
          ),
        viewportHeight = 750,
        beforeContentPadding = 0,
        afterContentPadding = 0,
        mainAxisItemSpacing = 0,
        canScrollBackward = true,
        canScrollForward = true,
      )

    assertEquals(650.0, afterEol.scrollOffset, 1e-6)
    assertEquals(750.0, afterEol.viewportSize, 1e-6)
  }

  @Test
  fun staysContinuousAcrossZeroHeightFeaturedHeaderOnDesktop() {
    val cache = LazyListHeightCache()
    val visibleAtTop =
      listOf(ScrollbarItemInfo(0, "featured_items", 0, 0)) +
        (1..6).map { ScrollbarItemInfo(it, "post-$it", (it - 1) * 130, 130) }

    val atTop =
      cache.computeMetrics(
        totalItemsCount = 100,
        firstVisibleItemIndex = 0,
        firstVisibleItemScrollOffset = 0,
        visibleItems = visibleAtTop,
        viewportHeight = 750,
        beforeContentPadding = 0,
        afterContentPadding = 0,
        mainAxisItemSpacing = 0,
        canScrollBackward = false,
        canScrollForward = true,
      )
    assertEquals(0.0, atTop.scrollOffset, 1e-6)

    // Scrolling 1px past the 0px featured header advances scrollOffset by exactly 1px.
    val afterOnePx =
      cache.computeMetrics(
        totalItemsCount = 100,
        firstVisibleItemIndex = 1,
        firstVisibleItemScrollOffset = 1,
        visibleItems = (1..7).map { ScrollbarItemInfo(it, "post-$it", (it - 1) * 130 - 1, 130) },
        viewportHeight = 750,
        beforeContentPadding = 0,
        afterContentPadding = 0,
        mainAxisItemSpacing = 0,
        canScrollBackward = true,
        canScrollForward = true,
      )
    assertEquals(1.0, afterOnePx.scrollOffset, 1e-6)
  }

  @Test
  fun usesScrollByForSmallDragsAndJumpForFarDrags() {
    val cache = LazyListHeightCache()
    val metrics =
      cache.computeMetrics(
        totalItemsCount = 500,
        firstVisibleItemIndex = 0,
        firstVisibleItemScrollOffset = 0,
        visibleItems = (0 until 8).map { ScrollbarItemInfo(it, "post-$it", it * 100, 100) },
        viewportHeight = 800,
        beforeContentPadding = 0,
        afterContentPadding = 0,
        mainAxisItemSpacing = 0,
        canScrollBackward = false,
        canScrollForward = true,
      )

    val smallDrag =
      cache.computeScrollTarget(
        targetScrollOffset = 120.0,
        metrics = metrics,
        totalItemsCount = 500,
        mainAxisItemSpacing = 0,
      )
    val scrollBy = assertIs<ScrollbarScrollTarget.ScrollBy>(smallDrag)
    assertEquals(120f, scrollBy.deltaPx, 1e-3f)

    val farDrag =
      cache.computeScrollTarget(
        targetScrollOffset = 25_050.0,
        metrics = metrics,
        totalItemsCount = 500,
        mainAxisItemSpacing = 0,
      )
    val jump = assertIs<ScrollbarScrollTarget.Jump>(farDrag)
    assertEquals(250, jump.index)
    assertEquals(0, jump.offsetPx)
    assertEquals(false, jump.scrollToEnd)

    val toBottom =
      cache.computeScrollTarget(
        targetScrollOffset = metrics.maxScrollOffset,
        metrics = metrics,
        totalItemsCount = 500,
        mainAxisItemSpacing = 0,
      )
    val bottomJump = assertIs<ScrollbarScrollTarget.Jump>(toBottom)
    assertEquals(499, bottomJump.index)
    assertEquals(true, bottomJump.scrollToEnd)
  }

  @Test
  fun clearsStaleHeightsWhenFeedContentChanges() {
    val cache = LazyListHeightCache()
    cache.computeMetrics(
      totalItemsCount = 20,
      firstVisibleItemIndex = 0,
      firstVisibleItemScrollOffset = 0,
      visibleItems = (0 until 5).map { ScrollbarItemInfo(it, "feedA-$it", it * 300, 300) },
      viewportHeight = 800,
      beforeContentPadding = 0,
      afterContentPadding = 0,
      mainAxisItemSpacing = 0,
      canScrollBackward = false,
      canScrollForward = true,
    )

    val afterSwitch =
      cache.computeMetrics(
        totalItemsCount = 20,
        firstVisibleItemIndex = 0,
        firstVisibleItemScrollOffset = 0,
        visibleItems = (0 until 8).map { ScrollbarItemInfo(it, "feedB-$it", it * 100, 100) },
        viewportHeight = 800,
        beforeContentPadding = 0,
        afterContentPadding = 0,
        mainAxisItemSpacing = 0,
        canScrollBackward = false,
        canScrollForward = true,
      )

    assertEquals(2000.0, afterSwitch.contentSize, 1e-6)
  }
}
