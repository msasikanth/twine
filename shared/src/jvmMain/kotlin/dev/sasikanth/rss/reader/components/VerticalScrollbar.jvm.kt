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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.ScrollbarStyle
import androidx.compose.foundation.VerticalScrollbar as DesktopVerticalScrollbar
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.v2.ScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.ui.AppTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop

private const val SCROLLBAR_FADE_IN_MILLIS = 150
private const val SCROLLBAR_FADE_OUT_MILLIS = 250
private const val SCROLLBAR_HIDE_DELAY_MILLIS = 800L

@Composable
internal actual fun VerticalScrollbar(
  listState: LazyListState,
  modifier: Modifier,
  reverseLayout: Boolean,
  hoverState: ScrollbarHoverState?,
) {
  val adapter = remember(listState) { MeasuredLazyListScrollbarAdapter(listState) }
  val canScroll by
    remember(listState) {
      derivedStateOf { listState.canScrollForward || listState.canScrollBackward }
    }
  if (!canScroll) return

  val interactionSource = remember { MutableInteractionSource() }
  val scrollbarAlpha =
    rememberScrollbarAlpha(
      stateKey = listState,
      hoverState = hoverState,
      isScrollInProgress = listState.isScrollInProgress,
      scrollPositionProvider = { packScrollPosition(listState) },
      interactionSource = interactionSource,
    )

  DesktopVerticalScrollbar(
    adapter = adapter,
    modifier = modifier.graphicsLayer { alpha = scrollbarAlpha.value },
    reverseLayout = reverseLayout,
    style = rememberTwineScrollbarStyle(),
    interactionSource = interactionSource,
  )
}

@Composable
internal actual fun VerticalScrollbar(
  scrollState: ScrollState,
  modifier: Modifier,
  reverseLayout: Boolean,
  hoverState: ScrollbarHoverState?,
) {
  // maxValue stays at Int.MAX_VALUE until the scrollable content is first measured.
  val canScroll by
    remember(scrollState) { derivedStateOf { scrollState.maxValue in 1 until Int.MAX_VALUE } }
  if (!canScroll) return

  val interactionSource = remember { MutableInteractionSource() }
  val scrollbarAlpha =
    rememberScrollbarAlpha(
      stateKey = scrollState,
      hoverState = hoverState,
      isScrollInProgress = scrollState.isScrollInProgress,
      scrollPositionProvider = { scrollState.value },
      interactionSource = interactionSource,
    )

  DesktopVerticalScrollbar(
    adapter = rememberScrollbarAdapter(scrollState),
    modifier = modifier.graphicsLayer { alpha = scrollbarAlpha.value },
    reverseLayout = reverseLayout,
    style = rememberTwineScrollbarStyle(),
    interactionSource = interactionSource,
  )
}

@Composable
internal actual fun VerticalScrollbar(
  gridState: LazyGridState,
  modifier: Modifier,
  reverseLayout: Boolean,
  hoverState: ScrollbarHoverState?,
) {
  val canScroll by
    remember(gridState) {
      derivedStateOf { gridState.canScrollForward || gridState.canScrollBackward }
    }
  if (!canScroll) return

  val interactionSource = remember { MutableInteractionSource() }
  val scrollbarAlpha =
    rememberScrollbarAlpha(
      stateKey = gridState,
      hoverState = hoverState,
      isScrollInProgress = gridState.isScrollInProgress,
      scrollPositionProvider = { packScrollPosition(gridState) },
      interactionSource = interactionSource,
    )

  DesktopVerticalScrollbar(
    adapter = rememberScrollbarAdapter(gridState),
    modifier = modifier.graphicsLayer { alpha = scrollbarAlpha.value },
    reverseLayout = reverseLayout,
    style = rememberTwineScrollbarStyle(),
    interactionSource = interactionSource,
  )
}

internal fun packScrollPosition(listState: LazyListState): Long =
  (listState.firstVisibleItemIndex.toLong() shl 32) or
    (listState.firstVisibleItemScrollOffset.toLong() and 0xFFFFFFFFL)

internal fun packScrollPosition(gridState: LazyGridState): Long =
  (gridState.firstVisibleItemIndex.toLong() shl 32) or
    (gridState.firstVisibleItemScrollOffset.toLong() and 0xFFFFFFFFL)

@Composable
internal fun rememberScrollbarAlpha(
  stateKey: Any,
  hoverState: ScrollbarHoverState?,
  isScrollInProgress: Boolean,
  scrollPositionProvider: () -> Any,
  interactionSource: MutableInteractionSource,
): State<Float> {
  val isThumbHovered by interactionSource.collectIsHoveredAsState()
  val isThumbDragged by interactionSource.collectIsDraggedAsState()
  val isContentHovered = hoverState?.isHovered == true
  val isActive = isContentHovered || isThumbHovered || isThumbDragged || isScrollInProgress

  var scrollEventCounter by remember(stateKey) { mutableIntStateOf(0) }
  var handledScrollEventCounter by remember(stateKey) { mutableIntStateOf(0) }
  val currentPositionProvider by rememberUpdatedState(scrollPositionProvider)
  val currentIsActive by rememberUpdatedState(isActive)

  LaunchedEffect(stateKey) {
    snapshotFlow { currentPositionProvider() }
      .drop(1)
      .collect { if (!currentIsActive) scrollEventCounter++ }
  }

  val alpha = remember { Animatable(0f) }

  LaunchedEffect(stateKey, isActive, scrollEventCounter) {
    val hasUnhandledScrollEvent = scrollEventCounter != handledScrollEventCounter
    handledScrollEventCounter = scrollEventCounter

    if (isActive) {
      alpha.animateTo(1f, tween(SCROLLBAR_FADE_IN_MILLIS))
    } else if (hasUnhandledScrollEvent) {
      alpha.animateTo(1f, tween(SCROLLBAR_FADE_IN_MILLIS))
      delay(SCROLLBAR_HIDE_DELAY_MILLIS)
      alpha.animateTo(0f, tween(SCROLLBAR_FADE_OUT_MILLIS))
    } else if (alpha.value > 0f) {
      delay(SCROLLBAR_HIDE_DELAY_MILLIS)
      alpha.animateTo(0f, tween(SCROLLBAR_FADE_OUT_MILLIS))
    }
  }

  return alpha.asState()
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
