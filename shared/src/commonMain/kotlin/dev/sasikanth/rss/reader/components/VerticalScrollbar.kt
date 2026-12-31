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

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal expect fun VerticalScrollbar(
  listState: LazyListState,
  modifier: Modifier = Modifier,
  reverseLayout: Boolean = false,
  hoverState: ScrollbarHoverState? = null,
)

@Composable
internal expect fun VerticalScrollbar(
  scrollState: ScrollState,
  modifier: Modifier = Modifier,
  reverseLayout: Boolean = false,
  hoverState: ScrollbarHoverState? = null,
)

@Composable
internal expect fun VerticalScrollbar(
  gridState: LazyGridState,
  modifier: Modifier = Modifier,
  reverseLayout: Boolean = false,
  hoverState: ScrollbarHoverState? = null,
)

internal data class ScrollbarItemInfo(val index: Int, val key: Any?, val offset: Int, val size: Int)

internal data class ScrollbarMetrics(
  val scrollOffset: Double,
  val viewportSize: Double,
  val contentSize: Double,
) {
  val maxScrollOffset: Double
    get() = (contentSize - viewportSize).coerceAtLeast(0.0)
}

internal sealed interface ScrollbarScrollTarget {
  data class ScrollBy(val deltaPx: Float) : ScrollbarScrollTarget

  data class Jump(val index: Int, val offsetPx: Int, val scrollToEnd: Boolean = false) :
    ScrollbarScrollTarget
}

internal class LazyListHeightCache {
  private val measuredHeights = HashMap<Int, Int>()
  private val measuredKeys = HashMap<Int, Any>()
  private var measuredSum: Long = 0L
  private var nonHeaderSum: Long = 0L
  private var nonHeaderCount: Int = 0
  private var lastTotalItemsCount: Int = 0

  fun clear() {
    measuredHeights.clear()
    measuredKeys.clear()
    measuredSum = 0L
    nonHeaderSum = 0L
    nonHeaderCount = 0
    lastTotalItemsCount = 0
  }

  fun computeMetrics(
    totalItemsCount: Int,
    firstVisibleItemIndex: Int,
    firstVisibleItemScrollOffset: Int,
    visibleItems: List<ScrollbarItemInfo>,
    viewportHeight: Int,
    beforeContentPadding: Int,
    afterContentPadding: Int,
    mainAxisItemSpacing: Int,
    canScrollBackward: Boolean,
    canScrollForward: Boolean,
  ): ScrollbarMetrics {
    recordVisibleItems(totalItemsCount = totalItemsCount, visibleItems = visibleItems)

    val safeViewport = viewportHeight.coerceAtLeast(1).toDouble()
    if (
      totalItemsCount <= 0 ||
        viewportHeight <= 0 ||
        visibleItems.isEmpty() ||
        (!canScrollBackward && !canScrollForward)
    ) {
      return ScrollbarMetrics(
        scrollOffset = 0.0,
        viewportSize = safeViewport,
        contentSize = safeViewport,
      )
    }

    val estimatedHeight = estimatedUnmeasuredItemHeight()
    val unmeasuredCount = (totalItemsCount - measuredHeights.size).coerceAtLeast(0)
    val totalSpacing = (totalItemsCount - 1).coerceAtLeast(0).toDouble() * mainAxisItemSpacing
    val rawContentSize =
      measuredSum.toDouble() +
        unmeasuredCount * estimatedHeight +
        totalSpacing +
        beforeContentPadding +
        afterContentPadding

    var deltaBeforeFirst = 0.0
    for ((index, size) in measuredHeights) {
      if (index < firstVisibleItemIndex) {
        deltaBeforeFirst += (size.toDouble() - estimatedHeight)
      }
    }
    val rawScrollOffset =
      (firstVisibleItemIndex.toDouble() * (estimatedHeight + mainAxisItemSpacing) +
          deltaBeforeFirst +
          firstVisibleItemScrollOffset.toDouble())
        .coerceAtLeast(0.0)

    val minContentSize =
      if (canScrollForward) {
        maxOf(safeViewport + 1.0, rawScrollOffset + safeViewport + 1.0)
      } else {
        maxOf(safeViewport + 1.0, rawScrollOffset + safeViewport)
      }
    val contentSize = maxOf(rawContentSize, minContentSize)
    val maxScrollOffset = (contentSize - safeViewport).coerceAtLeast(0.0)

    val scrollOffset =
      when {
        !canScrollBackward -> 0.0
        !canScrollForward -> maxScrollOffset
        else -> rawScrollOffset.coerceIn(0.0, maxScrollOffset)
      }

    return ScrollbarMetrics(
      scrollOffset = scrollOffset,
      viewportSize = safeViewport,
      contentSize = contentSize,
    )
  }

  fun computeScrollTarget(
    targetScrollOffset: Double,
    metrics: ScrollbarMetrics,
    totalItemsCount: Int,
    mainAxisItemSpacing: Int,
  ): ScrollbarScrollTarget? {
    if (totalItemsCount <= 0) return null

    val maxScrollOffset = metrics.maxScrollOffset
    if (maxScrollOffset <= 0.0) {
      return ScrollbarScrollTarget.Jump(index = 0, offsetPx = 0)
    }

    val clamped = targetScrollOffset.coerceIn(0.0, maxScrollOffset)
    if (clamped <= 0.0) {
      return ScrollbarScrollTarget.Jump(index = 0, offsetPx = 0)
    }

    if (clamped >= maxScrollOffset - 1.0) {
      return ScrollbarScrollTarget.Jump(
        index = totalItemsCount - 1,
        offsetPx = 0,
        scrollToEnd = true,
      )
    }

    val deltaPx = clamped - metrics.scrollOffset
    if (abs(deltaPx) <= metrics.viewportSize) {
      return ScrollbarScrollTarget.ScrollBy(deltaPx.toFloat())
    }

    val estimatedHeight = estimatedUnmeasuredItemHeight()
    var accumulated = 0.0
    for (index in 0 until totalItemsCount) {
      val measuredSize = measuredHeights[index]
      val itemHeight = measuredSize?.toDouble() ?: estimatedHeight
      val spacing = if (index < totalItemsCount - 1) mainAxisItemSpacing else 0
      val itemSpan = itemHeight + spacing
      if (clamped < accumulated + itemSpan || index == totalItemsCount - 1) {
        val offsetInItem = (clamped - accumulated).coerceIn(0.0, itemHeight)
        return ScrollbarScrollTarget.Jump(
          index = index,
          offsetPx = if (measuredSize != null) offsetInItem.roundToInt() else 0,
        )
      }
      accumulated += itemSpan
    }

    return ScrollbarScrollTarget.Jump(index = totalItemsCount - 1, offsetPx = 0, scrollToEnd = true)
  }

  private fun recordVisibleItems(totalItemsCount: Int, visibleItems: List<ScrollbarItemInfo>) {
    if (totalItemsCount <= 0) {
      clear()
      return
    }

    for (item in visibleItems) {
      val key = item.key
      val previousKey = measuredKeys[item.index]
      if (
        previousKey != null &&
          key != null &&
          previousKey !is Int &&
          key !is Int &&
          previousKey != key
      ) {
        clear()
        break
      }
    }

    if (totalItemsCount < lastTotalItemsCount) {
      val iterator = measuredHeights.entries.iterator()
      while (iterator.hasNext()) {
        val (index, size) = iterator.next()
        if (index >= totalItemsCount) {
          measuredSum -= size
          if (index > 0) {
            nonHeaderSum -= size
            nonHeaderCount--
          }
          measuredKeys.remove(index)
          iterator.remove()
        }
      }
    }
    lastTotalItemsCount = totalItemsCount

    for (item in visibleItems) {
      if (item.index !in 0 until totalItemsCount) continue
      val key = item.key
      if (key != null && key !is Int) {
        measuredKeys[item.index] = key
      }
      val previousSize = measuredHeights.put(item.index, item.size)
      if (previousSize == null) {
        measuredSum += item.size
        if (item.index > 0) {
          nonHeaderSum += item.size
          nonHeaderCount++
        }
      } else if (previousSize != item.size) {
        measuredSum += (item.size - previousSize)
        if (item.index > 0) {
          nonHeaderSum += (item.size - previousSize)
        }
      }
    }
  }

  private fun estimatedUnmeasuredItemHeight(): Double {
    if (nonHeaderCount > 0) {
      val average = nonHeaderSum.toDouble() / nonHeaderCount.toDouble()
      if (average > 0.0) return average
    }
    if (measuredHeights.isNotEmpty()) {
      val average = measuredSum.toDouble() / measuredHeights.size.toDouble()
      if (average > 0.0) return average
    }
    return 1.0
  }
}

internal val DesktopScrollbarContentEndPadding: Dp
  get() = if (platform is Platform.Desktop) 6.dp else 0.dp
