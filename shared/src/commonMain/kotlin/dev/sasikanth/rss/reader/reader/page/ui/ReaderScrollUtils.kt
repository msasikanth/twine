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

package dev.sasikanth.rss.reader.reader.page.ui

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScrollModifierNode
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DelegatingNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.app.LocalIsFloatingPane
import dev.sasikanth.rss.reader.app.foldablePaneSurfaceColor
import dev.sasikanth.rss.reader.markdown.ActiveFindMatchBounds
import dev.sasikanth.rss.reader.reader.ui.LocalReaderChromeController
import dev.sasikanth.rss.reader.reader.ui.LocalReaderIsCurrentPageProvider
import dev.sasikanth.rss.reader.reader.ui.READER_BACKDROP_SCROLL_FADE_DISTANCE
import dev.sasikanth.rss.reader.reader.ui.READER_CHROME_TOP_REVEAL_THRESHOLD
import dev.sasikanth.rss.reader.ui.EdgeFadeBrushCache
import dev.sasikanth.rss.reader.ui.LocalAppColorScheme
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.LocalEdgeFadeWindowInsets
import dev.sasikanth.rss.reader.ui.LocalIsDarkTheme
import dev.sasikanth.rss.reader.utils.LocalAmoledSetting
import kotlin.math.abs
import kotlin.math.roundToInt

internal suspend fun LazyListState.scrollToReaderIndex(
  targetIndex: Int,
  idealTopOffsetPx: Int,
  instant: Boolean = false,
) {
  val safeTarget = targetIndex.coerceAtLeast(0)
  if (instant) {
    scrollToItem(index = safeTarget, scrollOffset = -idealTopOffsetPx)
    return
  }
  val distance = safeTarget - firstVisibleItemIndex
  if (abs(distance) > READER_DISTANT_SCROLL_THRESHOLD) {
    val snapIndex =
      if (distance > 0) {
        (safeTarget - READER_DISTANT_SCROLL_PRESNAP_OFFSET).coerceAtLeast(0)
      } else {
        (safeTarget + READER_DISTANT_SCROLL_PRESNAP_OFFSET).coerceAtLeast(0)
      }
    scrollToItem(index = snapIndex, scrollOffset = 0)
  }
  animateScrollToItem(index = safeTarget, scrollOffset = -idealTopOffsetPx)
}

internal suspend fun refineScrollToActiveMatch(
  listState: LazyListState,
  listRootTopPx: Float,
  bounds: ActiveFindMatchBounds,
  topPaddingPx: Float,
  bottomPaddingPx: Float,
  safeTopMarginPx: Float,
  safeBottomMarginPx: Float,
  scrollTolerancePx: Float,
  instant: Boolean = false,
) {
  val viewportHeightPx = listState.layoutInfo.viewportSize.height.toFloat()
  if (viewportHeightPx > 0f) {
    val safeTopPx = topPaddingPx + safeTopMarginPx
    val safeBottomPx =
      (viewportHeightPx - bottomPaddingPx - safeBottomMarginPx).coerceAtLeast(safeTopPx)
    val usableHeightPx = (viewportHeightPx - topPaddingPx - bottomPaddingPx).coerceAtLeast(0f)
    val idealTopPx = topPaddingPx + (usableHeightPx * 0.3f).coerceAtLeast(safeTopMarginPx)
    val relTop = bounds.topInRootPx - listRootTopPx
    val relBottom = bounds.bottomInRootPx - listRootTopPx
    if (relTop < safeTopPx || relBottom > safeBottomPx) {
      val delta = relTop - idealTopPx
      if (abs(delta) > scrollTolerancePx) {
        if (instant) listState.scrollBy(delta) else listState.animateScrollBy(delta)
      }
    }
  }

  val hScroll = bounds.horizontalScrollState
  val hViewport = bounds.horizontalViewportWidthPx
  if (
    hScroll != null && hViewport > 0 && bounds.rightInScrollContentPx > bounds.leftInScrollContentPx
  ) {
    val paddingPx = (hViewport * 0.12f).coerceAtMost(48f)
    val visibleLeft = hScroll.value.toFloat()
    val visibleRight = visibleLeft + hViewport
    val targetScroll =
      when {
        bounds.leftInScrollContentPx - paddingPx < visibleLeft ->
          (bounds.leftInScrollContentPx - paddingPx).roundToInt().coerceIn(0, hScroll.maxValue)
        bounds.rightInScrollContentPx + paddingPx > visibleRight ->
          (bounds.rightInScrollContentPx + paddingPx - hViewport)
            .roundToInt()
            .coerceIn(0, hScroll.maxValue)
        else -> null
      }
    if (targetScroll != null && abs(targetScroll - hScroll.value) > scrollTolerancePx) {
      if (instant) hScroll.scrollTo(targetScroll) else hScroll.animateScrollTo(targetScroll)
    }
  }
}

internal fun Modifier.readerContentWidthAndScrims(
  listState: LazyListState,
  topPadding: Dp,
  onContentWidthChanged: (Dp) -> Unit,
  horizontalPadding: Dp = ReaderHorizontalPadding,
  backdropVisibilityProvider: (() -> Float)? = null,
): Modifier =
  this.then(
    ReaderContentWidthAndScrimsElement(
      listState = listState,
      topPadding = topPadding,
      onContentWidthChanged = onContentWidthChanged,
      horizontalPadding = horizontalPadding,
      backdropVisibilityProvider = backdropVisibilityProvider,
    )
  )

private data class ReaderContentWidthAndScrimsElement(
  val listState: LazyListState,
  val topPadding: Dp,
  val onContentWidthChanged: (Dp) -> Unit,
  val horizontalPadding: Dp,
  val backdropVisibilityProvider: (() -> Float)?,
) : ModifierNodeElement<ReaderContentWidthAndScrimsNode>() {
  override fun create(): ReaderContentWidthAndScrimsNode =
    ReaderContentWidthAndScrimsNode(
      listState = listState,
      topPadding = topPadding,
      onContentWidthChanged = onContentWidthChanged,
      horizontalPadding = horizontalPadding,
      backdropVisibilityProvider = backdropVisibilityProvider,
    )

  override fun update(node: ReaderContentWidthAndScrimsNode) {
    val shouldResetReportedWidth =
      node.onContentWidthChanged !== onContentWidthChanged ||
        node.horizontalPadding != horizontalPadding
    node.listState = listState
    node.topPadding = topPadding
    node.onContentWidthChanged = onContentWidthChanged
    node.horizontalPadding = horizontalPadding
    node.backdropVisibilityProvider = backdropVisibilityProvider
    if (shouldResetReportedWidth) {
      node.resetReportedWidth()
    }
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "readerContentWidthAndScrims"
  }
}

private class ReaderContentWidthAndScrimsNode(
  var listState: LazyListState,
  var topPadding: Dp,
  var onContentWidthChanged: (Dp) -> Unit,
  var horizontalPadding: Dp,
  var backdropVisibilityProvider: (() -> Float)?,
) : DelegatingNode(), LayoutModifierNode, DrawModifierNode, CompositionLocalConsumerModifierNode {
  private val edgeFadeCache = EdgeFadeBrushCache()
  private var lastReportedWidthDp: Dp = Dp.Unspecified

  fun resetReportedWidth() {
    lastReportedWidthDp = Dp.Unspecified
  }

  override fun onReset() {
    lastReportedWidthDp = Dp.Unspecified
  }

  private val nestedScrollConnection =
    object : NestedScrollConnection {
      private fun isNearTop(): Boolean {
        val thresholdPx =
          with(currentValueOf(LocalDensity)) { READER_CHROME_TOP_REVEAL_THRESHOLD.toPx() }
        return listState.firstVisibleItemIndex == 0 &&
          listState.firstVisibleItemScrollOffset <= thresholdPx
      }

      private fun isAtBottom(): Boolean = !listState.canScrollForward && listState.canScrollBackward

      override fun onPostScroll(
        consumed: Offset,
        available: Offset,
        source: NestedScrollSource,
      ): Offset {
        if (currentValueOf(LocalEInkMode).enabled) return Offset.Zero
        val chromeController = currentValueOf(LocalReaderChromeController) ?: return Offset.Zero
        if (currentValueOf(LocalReaderIsCurrentPageProvider).invoke()) {
          chromeController.scrollState.onScrollDelta(
            consumedY = consumed.y,
            isNearTop = isNearTop(),
            isAtBottom = isAtBottom(),
          )
        }
        return Offset.Zero
      }

      override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
        if (currentValueOf(LocalEInkMode).enabled) return Velocity.Zero
        val chromeController = currentValueOf(LocalReaderChromeController) ?: return Velocity.Zero
        if (currentValueOf(LocalReaderIsCurrentPageProvider).invoke()) {
          chromeController.scrollState.onScrollSettled(
            isNearTop = isNearTop(),
            isAtBottom = isAtBottom(),
          )
        }
        return Velocity.Zero
      }
    }

  init {
    delegate(nestedScrollModifierNode(connection = nestedScrollConnection, dispatcher = null))
  }

  private fun useAlphaCutoutTop(): Boolean {
    val provider = backdropVisibilityProvider
    return if (provider != null) {
      provider() > 0.001f
    } else {
      val fadeDistancePx =
        with(currentValueOf(LocalDensity)) { READER_BACKDROP_SCROLL_FADE_DISTANCE.toPx() }
      listState.firstVisibleItemIndex == 0 &&
        listState.firstVisibleItemScrollOffset < fadeDistancePx
    }
  }

  private fun topAlpha(): Float =
    if (listState.firstVisibleItemIndex == 0) {
      (listState.firstVisibleItemScrollOffset / TOP_SCRIM_OPAQUE_THRESHOLD).coerceIn(0f, 1f)
    } else {
      1f
    }

  override fun MeasureScope.measure(
    measurable: Measurable,
    constraints: Constraints,
  ): MeasureResult {
    val placeable = measurable.measure(constraints)
    val widthDp = (placeable.width.toDp() - horizontalPadding).coerceAtLeast(0.dp)
    if (widthDp != lastReportedWidthDp) {
      lastReportedWidthDp = widthDp
      onContentWidthChanged(widthDp)
    }
    return layout(placeable.width, placeable.height) {
      placeable.placeWithLayer(0, 0) {
        val isEInkMode = currentValueOf(LocalEInkMode).enabled
        val needsOffscreen = !isEInkMode && useAlphaCutoutTop() && topAlpha() > 0.001f
        compositingStrategy =
          if (needsOffscreen) {
            androidx.compose.ui.graphics.CompositingStrategy.Offscreen
          } else {
            androidx.compose.ui.graphics.CompositingStrategy.Auto
          }
      }
    }
  }

  override fun androidx.compose.ui.graphics.drawscope.ContentDrawScope.draw() {
    drawContent()
    if (size.width <= 0f || size.height <= 0f) return

    val isFloatingPane = currentValueOf(LocalIsFloatingPane)
    val statusBarTopPx =
      if (isFloatingPane) 0f
      else currentValueOf(LocalEdgeFadeWindowInsets).statusBars.getTop(this).toFloat()

    if (currentValueOf(LocalEInkMode).enabled) {
      if (statusBarTopPx > 0f) {
        val colorScheme = currentValueOf(LocalAppColorScheme)
        val surfaceColor =
          if (isFloatingPane) {
            foldablePaneSurfaceColor(
              colorScheme = colorScheme,
              isDarkTheme = currentValueOf(LocalIsDarkTheme),
              useAmoled = currentValueOf(LocalAmoledSetting),
            )
          } else {
            colorScheme.backdrop
          }
        if (surfaceColor != Color.Unspecified && surfaceColor.alpha > 0f) {
          drawRect(
            color = surfaceColor,
            topLeft = Offset.Zero,
            size =
              androidx.compose.ui.geometry.Size(
                size.width,
                statusBarTopPx.coerceAtMost(size.height),
              ),
          )
        }
      }
      return
    }

    val chromeVisibilityProvider = currentValueOf(LocalReaderChromeController)?.visibilityProvider
    val topScrimSolidPx = topPadding.toPx()
    val topScrimFadePx = 56.dp.toPx()
    val hiddenTopFadePx = if (statusBarTopPx > 0f) 24.dp.toPx() else 0f
    val bottomScrimHeightPx = 80.dp.toPx()

    val resolvedTopSolidPx =
      if (chromeVisibilityProvider == null) {
          topScrimSolidPx
        } else {
          val v = chromeVisibilityProvider().coerceIn(0f, 1f)
          statusBarTopPx + (topScrimSolidPx - statusBarTopPx) * v
        }
        .coerceAtLeast(0f)
    val resolvedTopFadePx =
      if (chromeVisibilityProvider == null) {
          topScrimFadePx
        } else {
          val v = chromeVisibilityProvider().coerceIn(0f, 1f)
          hiddenTopFadePx + (topScrimFadePx - hiddenTopFadePx) * v
        }
        .coerceAtLeast(0f)

    val colorScheme = currentValueOf(LocalAppColorScheme)
    val surfaceColor =
      if (isFloatingPane) {
        foldablePaneSurfaceColor(
          colorScheme = colorScheme,
          isDarkTheme = currentValueOf(LocalIsDarkTheme),
          useAmoled = currentValueOf(LocalAmoledSetting),
        )
      } else {
        colorScheme.backdrop
      }

    val topAlphaValue = topAlpha()
    val topTotal = (resolvedTopSolidPx + resolvedTopFadePx).coerceAtLeast(0f)
    if (topAlphaValue > 0.001f && topTotal > 0f) {
      if (useAlphaCutoutTop()) {
        val topMaskBrush =
          edgeFadeCache.getOrCreateTopMask(
            solidPx = resolvedTopSolidPx,
            fadePx = resolvedTopFadePx,
            fadeAlpha = topAlphaValue,
          )
        drawRect(
          brush = topMaskBrush,
          topLeft = Offset.Zero,
          size = androidx.compose.ui.geometry.Size(size.width, topTotal.coerceAtMost(size.height)),
          blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
        )
      } else if (surfaceColor != Color.Unspecified && surfaceColor.alpha > 0f) {
        val topScrimBrush =
          edgeFadeCache.getOrCreateTopScrim(
            solidPx = resolvedTopSolidPx,
            fadePx = resolvedTopFadePx,
            fadeAlpha = topAlphaValue,
            surfaceColor = surfaceColor,
          )
        drawRect(
          brush = topScrimBrush,
          topLeft = Offset.Zero,
          size = androidx.compose.ui.geometry.Size(size.width, topTotal.coerceAtMost(size.height)),
        )
      }
    }

    val bottomAlphaValue = if (listState.canScrollForward) 1f else 0f
    if (
      bottomAlphaValue > 0.001f &&
        bottomScrimHeightPx > 0f &&
        surfaceColor != Color.Unspecified &&
        surfaceColor.alpha > 0f
    ) {
      val clampedBottomHeight = bottomScrimHeightPx.coerceAtMost(size.height)
      val bottomStartY = size.height - clampedBottomHeight
      val bottomScrimBrush =
        edgeFadeCache.getOrCreateBottomScrim(
          startY = bottomStartY,
          endY = size.height,
          fadeAlpha = bottomAlphaValue,
          surfaceColor = surfaceColor,
        )
      drawRect(
        brush = bottomScrimBrush,
        topLeft = Offset(0f, bottomStartY),
        size = androidx.compose.ui.geometry.Size(size.width, clampedBottomHeight),
      )
    }
  }
}

private const val TOP_SCRIM_OPAQUE_THRESHOLD = 200f
private const val READER_DISTANT_SCROLL_THRESHOLD = 12
private const val READER_DISTANT_SCROLL_PRESNAP_OFFSET = 6
