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
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar as DesktopVerticalScrollbar
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.v2.ScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.ui.AppTheme

@Composable
internal actual fun VerticalScrollbar(
  listState: LazyListState,
  modifier: Modifier,
  reverseLayout: Boolean,
) {
  val adapter = remember(listState) { MeasuredLazyListScrollbarAdapter(listState) }
  val canScroll by
    remember(listState) {
      derivedStateOf { listState.canScrollForward || listState.canScrollBackward }
    }
  if (!canScroll) return

  DesktopVerticalScrollbar(
    adapter = adapter,
    modifier = modifier,
    reverseLayout = reverseLayout,
    style = rememberTwineScrollbarStyle(),
  )
}

@Composable
internal actual fun VerticalScrollbar(
  scrollState: ScrollState,
  modifier: Modifier,
  reverseLayout: Boolean,
) {
  // maxValue stays at Int.MAX_VALUE until the scrollable content is first measured.
  val canScroll by
    remember(scrollState) { derivedStateOf { scrollState.maxValue in 1 until Int.MAX_VALUE } }
  if (!canScroll) return

  DesktopVerticalScrollbar(
    adapter = rememberScrollbarAdapter(scrollState),
    modifier = modifier,
    reverseLayout = reverseLayout,
    style = rememberTwineScrollbarStyle(),
  )
}

@Composable
internal actual fun VerticalScrollbar(
  gridState: LazyGridState,
  modifier: Modifier,
  reverseLayout: Boolean,
) {
  val canScroll by
    remember(gridState) {
      derivedStateOf { gridState.canScrollForward || gridState.canScrollBackward }
    }
  if (!canScroll) return

  DesktopVerticalScrollbar(
    adapter = rememberScrollbarAdapter(gridState),
    modifier = modifier,
    reverseLayout = reverseLayout,
    style = rememberTwineScrollbarStyle(),
  )
}

@Composable
internal fun rememberTwineScrollbarStyle(): ScrollbarStyle {
  val onSurfaceVariant = AppTheme.colorScheme.onSurfaceVariant
  return remember(onSurfaceVariant) {
    ScrollbarStyle(
      minimalHeight = 32.dp,
      thickness = 6.dp,
      shape = RoundedCornerShape(percent = 50),
      hoverDurationMillis = 200,
      unhoverColor = onSurfaceVariant.copy(alpha = 0.24f),
      hoverColor = onSurfaceVariant.copy(alpha = 0.56f),
    )
  }
}

private val LazyListLayoutInfo.mainAxisViewportSize: Int
  get() = if (orientation == Orientation.Vertical) viewportSize.height else viewportSize.width

internal class MeasuredLazyListScrollbarAdapter(private val listState: LazyListState) :
  ScrollbarAdapter {

  private val heightCache = LazyListHeightCache()

  private val metrics: ScrollbarMetrics by derivedStateOf {
    val layoutInfo = listState.layoutInfo
    val visibleItems =
      layoutInfo.visibleItemsInfo.map { item ->
        ScrollbarItemInfo(
          index = item.index,
          key = item.key,
          offset = item.offset,
          size = item.size,
        )
      }
    heightCache.computeMetrics(
      totalItemsCount = layoutInfo.totalItemsCount,
      firstVisibleItemIndex = listState.firstVisibleItemIndex,
      firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
      visibleItems = visibleItems,
      viewportHeight = layoutInfo.mainAxisViewportSize,
      beforeContentPadding = layoutInfo.beforeContentPadding,
      afterContentPadding = layoutInfo.afterContentPadding,
      mainAxisItemSpacing = layoutInfo.mainAxisItemSpacing,
      canScrollBackward = listState.canScrollBackward,
      canScrollForward = listState.canScrollForward,
    )
  }

  override val scrollOffset: Double
    get() = metrics.scrollOffset

  override val contentSize: Double
    get() = metrics.contentSize

  override val viewportSize: Double
    get() = metrics.viewportSize

  override suspend fun scrollTo(scrollOffset: Double) {
    val layoutInfo = listState.layoutInfo
    val target =
      heightCache.computeScrollTarget(
        targetScrollOffset = scrollOffset,
        metrics = metrics,
        totalItemsCount = layoutInfo.totalItemsCount,
        mainAxisItemSpacing = layoutInfo.mainAxisItemSpacing,
      ) ?: return

    when (target) {
      is ScrollbarScrollTarget.ScrollBy -> {
        listState.scrollBy(target.deltaPx)
      }
      is ScrollbarScrollTarget.Jump -> {
        listState.scrollToItem(target.index, target.offsetPx)
        if (target.scrollToEnd && listState.canScrollForward) {
          val viewportMainAxis = listState.layoutInfo.mainAxisViewportSize.coerceAtLeast(1)
          val lastItemSize =
            listState.layoutInfo.visibleItemsInfo.lastOrNull()?.size ?: viewportMainAxis
          listState.scrollBy((lastItemSize + viewportMainAxis).toFloat())
        }
      }
    }
  }
}
