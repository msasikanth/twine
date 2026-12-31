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

package dev.sasikanth.rss.reader.ui

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal val LocalEdgeFadeSurfaceColor = compositionLocalOf<(() -> Color)?> { null }

internal fun Modifier.verticalAlphaEdgeFade(
  topFadeSolidPx: Float = 0f,
  topFadeDistancePx: Float = 0f,
  topFadeSolidPxProvider: (() -> Float)? = null,
  topFadeDistancePxProvider: (() -> Float)? = null,
  topAlphaProvider: (() -> Float)? = null,
  bottomFadeHeightPx: Float = 0f,
  bottomAlphaProvider: (() -> Float)? = null,
  fadeColor: Color = Color.Unspecified,
  fadeColorProvider: (() -> Color)? = null,
  useAlphaCutoutTopProvider: (() -> Boolean)? = null,
): Modifier {
  val base =
    if (useAlphaCutoutTopProvider != null) {
      this.then(
        EdgeFadeCutoutLayerElement(
          topFadeSolidPx = topFadeSolidPx,
          topFadeDistancePx = topFadeDistancePx,
          topFadeSolidPxProvider = topFadeSolidPxProvider,
          topFadeDistancePxProvider = topFadeDistancePxProvider,
          topAlphaProvider = topAlphaProvider,
          useAlphaCutoutTopProvider = useAlphaCutoutTopProvider,
        )
      )
    } else {
      this
    }
  return base.then(
    VerticalEdgeFadeElement(
      topFadeSolidPx = topFadeSolidPx,
      topFadeDistancePx = topFadeDistancePx,
      topFadeSolidPxProvider = topFadeSolidPxProvider,
      topFadeDistancePxProvider = topFadeDistancePxProvider,
      topAlphaProvider = topAlphaProvider,
      topLazyListState = null,
      bottomFadeHeightPx = bottomFadeHeightPx,
      bottomAlphaProvider = bottomAlphaProvider,
      bottomScrollableState = null,
      fadeColor = fadeColor,
      fadeColorProvider = fadeColorProvider,
      useAlphaCutoutTopProvider = useAlphaCutoutTopProvider,
      includeStatusBarInset = false,
      includeNavigationBarInset = false,
      topFadeDistanceDp = Dp.Unspecified,
      bottomExtraFadeHeightDp = Dp.Unspecified,
    )
  )
}

private data class EdgeFadeCutoutLayerElement(
  val topFadeSolidPx: Float,
  val topFadeDistancePx: Float,
  val topFadeSolidPxProvider: (() -> Float)?,
  val topFadeDistancePxProvider: (() -> Float)?,
  val topAlphaProvider: (() -> Float)?,
  val useAlphaCutoutTopProvider: () -> Boolean,
) : ModifierNodeElement<EdgeFadeCutoutLayerNode>() {
  override fun create(): EdgeFadeCutoutLayerNode =
    EdgeFadeCutoutLayerNode(
      topFadeSolidPx = topFadeSolidPx,
      topFadeDistancePx = topFadeDistancePx,
      topFadeSolidPxProvider = topFadeSolidPxProvider,
      topFadeDistancePxProvider = topFadeDistancePxProvider,
      topAlphaProvider = topAlphaProvider,
      useAlphaCutoutTopProvider = useAlphaCutoutTopProvider,
    )

  override fun update(node: EdgeFadeCutoutLayerNode) {
    node.topFadeSolidPx = topFadeSolidPx
    node.topFadeDistancePx = topFadeDistancePx
    node.topFadeSolidPxProvider = topFadeSolidPxProvider
    node.topFadeDistancePxProvider = topFadeDistancePxProvider
    node.topAlphaProvider = topAlphaProvider
    node.useAlphaCutoutTopProvider = useAlphaCutoutTopProvider
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "edgeFadeCutoutLayer"
  }
}

private class EdgeFadeCutoutLayerNode(
  var topFadeSolidPx: Float,
  var topFadeDistancePx: Float,
  var topFadeSolidPxProvider: (() -> Float)?,
  var topFadeDistancePxProvider: (() -> Float)?,
  var topAlphaProvider: (() -> Float)?,
  var useAlphaCutoutTopProvider: () -> Boolean,
) : Modifier.Node(), LayoutModifierNode, CompositionLocalConsumerModifierNode {
  private fun needsOffscreenCompositing(): Boolean {
    if (currentValueOf(LocalEInkMode).enabled) return false
    if (!useAlphaCutoutTopProvider()) return false
    val topAlpha = (topAlphaProvider?.invoke() ?: 0f).coerceIn(0f, 1f)
    if (topAlpha <= 0.001f) return false
    val resolvedTopSolidPx = (topFadeSolidPxProvider?.invoke() ?: topFadeSolidPx).coerceAtLeast(0f)
    val resolvedTopFadePx =
      (topFadeDistancePxProvider?.invoke() ?: topFadeDistancePx).coerceAtLeast(0f)
    return (resolvedTopSolidPx + resolvedTopFadePx) > 0f
  }

  override fun MeasureScope.measure(
    measurable: Measurable,
    constraints: Constraints,
  ): MeasureResult {
    val placeable = measurable.measure(constraints)
    return layout(placeable.width, placeable.height) {
      placeable.placeWithLayer(0, 0) {
        compositingStrategy =
          if (needsOffscreenCompositing()) CompositingStrategy.Offscreen
          else CompositingStrategy.Auto
      }
    }
  }
}

private data class VerticalEdgeFadeElement(
  val topFadeSolidPx: Float,
  val topFadeDistancePx: Float,
  val topFadeSolidPxProvider: (() -> Float)?,
  val topFadeDistancePxProvider: (() -> Float)?,
  val topAlphaProvider: (() -> Float)?,
  val topLazyListState: LazyListState?,
  val bottomFadeHeightPx: Float,
  val bottomAlphaProvider: (() -> Float)?,
  val bottomScrollableState: ScrollableState?,
  val fadeColor: Color,
  val fadeColorProvider: (() -> Color)?,
  val useAlphaCutoutTopProvider: (() -> Boolean)?,
  val includeStatusBarInset: Boolean,
  val includeNavigationBarInset: Boolean,
  val topFadeDistanceDp: Dp,
  val bottomExtraFadeHeightDp: Dp,
) : ModifierNodeElement<VerticalEdgeFadeNode>() {
  override fun create(): VerticalEdgeFadeNode =
    VerticalEdgeFadeNode(
      topFadeSolidPx = topFadeSolidPx,
      topFadeDistancePx = topFadeDistancePx,
      topFadeSolidPxProvider = topFadeSolidPxProvider,
      topFadeDistancePxProvider = topFadeDistancePxProvider,
      topAlphaProvider = topAlphaProvider,
      topLazyListState = topLazyListState,
      bottomFadeHeightPx = bottomFadeHeightPx,
      bottomAlphaProvider = bottomAlphaProvider,
      bottomScrollableState = bottomScrollableState,
      fadeColor = fadeColor,
      fadeColorProvider = fadeColorProvider,
      useAlphaCutoutTopProvider = useAlphaCutoutTopProvider,
      includeStatusBarInset = includeStatusBarInset,
      includeNavigationBarInset = includeNavigationBarInset,
      topFadeDistanceDp = topFadeDistanceDp,
      bottomExtraFadeHeightDp = bottomExtraFadeHeightDp,
    )

  override fun update(node: VerticalEdgeFadeNode) {
    node.topFadeSolidPx = topFadeSolidPx
    node.topFadeDistancePx = topFadeDistancePx
    node.topFadeSolidPxProvider = topFadeSolidPxProvider
    node.topFadeDistancePxProvider = topFadeDistancePxProvider
    node.topAlphaProvider = topAlphaProvider
    node.topLazyListState = topLazyListState
    node.bottomFadeHeightPx = bottomFadeHeightPx
    node.bottomAlphaProvider = bottomAlphaProvider
    node.bottomScrollableState = bottomScrollableState
    node.fadeColor = fadeColor
    node.fadeColorProvider = fadeColorProvider
    node.useAlphaCutoutTopProvider = useAlphaCutoutTopProvider
    node.includeStatusBarInset = includeStatusBarInset
    node.includeNavigationBarInset = includeNavigationBarInset
    node.topFadeDistanceDp = topFadeDistanceDp
    node.bottomExtraFadeHeightDp = bottomExtraFadeHeightDp
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "verticalAlphaEdgeFade"
  }
}

private class VerticalEdgeFadeNode(
  var topFadeSolidPx: Float,
  var topFadeDistancePx: Float,
  var topFadeSolidPxProvider: (() -> Float)?,
  var topFadeDistancePxProvider: (() -> Float)?,
  var topAlphaProvider: (() -> Float)?,
  var topLazyListState: LazyListState?,
  var bottomFadeHeightPx: Float,
  var bottomAlphaProvider: (() -> Float)?,
  var bottomScrollableState: ScrollableState?,
  var fadeColor: Color,
  var fadeColorProvider: (() -> Color)?,
  var useAlphaCutoutTopProvider: (() -> Boolean)?,
  var includeStatusBarInset: Boolean,
  var includeNavigationBarInset: Boolean,
  var topFadeDistanceDp: Dp,
  var bottomExtraFadeHeightDp: Dp,
) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
  private val cache = EdgeFadeBrushCache()

  private fun resolveTopAlpha(): Float {
    val listState = topLazyListState
    val raw =
      when {
        topAlphaProvider != null -> topAlphaProvider!!.invoke()
        listState != null ->
          if (listState.firstVisibleItemIndex == 0) {
            listState.firstVisibleItemScrollOffset / TOP_EDGE_FADE_SCROLL_THRESHOLD_PX
          } else {
            1f
          }
        else -> 0f
      }
    return raw.coerceIn(0f, 1f)
  }

  private fun resolveBottomAlpha(): Float {
    val scrollableState = bottomScrollableState
    val raw =
      when {
        bottomAlphaProvider != null -> bottomAlphaProvider!!.invoke()
        scrollableState != null -> if (scrollableState.canScrollForward) 1f else 0f
        else -> 0f
      }
    return raw.coerceIn(0f, 1f)
  }

  override fun ContentDrawScope.draw() {
    drawContent()
    if (currentValueOf(LocalEInkMode).enabled) return
    if (size.width <= 0f || size.height <= 0f) return

    val topAlpha = resolveTopAlpha()
    val bottomAlpha = resolveBottomAlpha()
    val surfaceColor =
      when {
        fadeColorProvider != null -> fadeColorProvider!!.invoke()
        fadeColor != Color.Unspecified -> fadeColor
        else ->
          currentValueOf(LocalEdgeFadeSurfaceColor)?.invoke()
            ?: currentValueOf(LocalAppColorScheme).backdrop
      }

    val edgeInsets =
      if (includeStatusBarInset || includeNavigationBarInset) {
        currentValueOf(LocalEdgeFadeWindowInsets)
      } else {
        null
      }

    val resolvedTopSolidPx =
      if (includeStatusBarInset && edgeInsets != null) {
        edgeInsets.statusBars.getTop(this).toFloat()
      } else {
        (topFadeSolidPxProvider?.invoke() ?: topFadeSolidPx).coerceAtLeast(0f)
      }
    val resolvedTopFadePx =
      if (topFadeDistanceDp != Dp.Unspecified) {
        topFadeDistanceDp.toPx().coerceAtLeast(0f)
      } else {
        (topFadeDistancePxProvider?.invoke() ?: topFadeDistancePx).coerceAtLeast(0f)
      }
    val topTotal = (resolvedTopSolidPx + resolvedTopFadePx).coerceAtLeast(0f)
    if (topAlpha > 0.001f && topTotal > 0f) {
      val useAlphaTop = useAlphaCutoutTopProvider?.invoke() == true
      if (useAlphaTop) {
        val topMaskBrush =
          cache.getOrCreateTopMask(
            solidPx = resolvedTopSolidPx,
            fadePx = resolvedTopFadePx,
            fadeAlpha = topAlpha,
          )
        drawRect(
          brush = topMaskBrush,
          topLeft = Offset.Zero,
          size = Size(size.width, topTotal.coerceAtMost(size.height)),
          blendMode = BlendMode.DstIn,
        )
      } else if (surfaceColor != Color.Unspecified && surfaceColor.alpha > 0f) {
        val topScrimBrush =
          cache.getOrCreateTopScrim(
            solidPx = resolvedTopSolidPx,
            fadePx = resolvedTopFadePx,
            fadeAlpha = topAlpha,
            surfaceColor = surfaceColor,
          )
        drawRect(
          brush = topScrimBrush,
          topLeft = Offset.Zero,
          size = Size(size.width, topTotal.coerceAtMost(size.height)),
        )
      }
    }

    val resolvedBottomHeightPx =
      if (bottomExtraFadeHeightDp != Dp.Unspecified) {
        val navBottom =
          if (includeNavigationBarInset && edgeInsets != null) {
            edgeInsets.navigationBars.getBottom(this).toFloat()
          } else {
            0f
          }
        navBottom + bottomExtraFadeHeightDp.toPx()
      } else {
        bottomFadeHeightPx
      }

    if (
      bottomAlpha > 0.001f &&
        resolvedBottomHeightPx > 0f &&
        surfaceColor != Color.Unspecified &&
        surfaceColor.alpha > 0f
    ) {
      val clampedBottomHeight = resolvedBottomHeightPx.coerceAtMost(size.height)
      val bottomStartY = size.height - clampedBottomHeight
      val bottomScrimBrush =
        cache.getOrCreateBottomScrim(
          startY = bottomStartY,
          endY = size.height,
          fadeAlpha = bottomAlpha,
          surfaceColor = surfaceColor,
        )
      drawRect(
        brush = bottomScrimBrush,
        topLeft = Offset(0f, bottomStartY),
        size = Size(size.width, clampedBottomHeight),
      )
    }
  }
}

internal fun Modifier.edgeToEdgeBottomFade(
  scrollableState: ScrollableState,
  includeNavigationBarInset: Boolean = true,
  extraFadeHeight: Dp = DEFAULT_BOTTOM_EDGE_FADE_EXTRA,
  fadeColor: Color = Color.Unspecified,
  fadeColorProvider: (() -> Color)? = null,
): Modifier =
  this.then(
    VerticalEdgeFadeElement(
      topFadeSolidPx = 0f,
      topFadeDistancePx = 0f,
      topFadeSolidPxProvider = null,
      topFadeDistancePxProvider = null,
      topAlphaProvider = null,
      topLazyListState = null,
      bottomFadeHeightPx = 0f,
      bottomAlphaProvider = null,
      bottomScrollableState = scrollableState,
      fadeColor = fadeColor,
      fadeColorProvider = fadeColorProvider,
      useAlphaCutoutTopProvider = null,
      includeStatusBarInset = false,
      includeNavigationBarInset = includeNavigationBarInset,
      topFadeDistanceDp = Dp.Unspecified,
      bottomExtraFadeHeightDp = extraFadeHeight,
    )
  )

internal fun Modifier.edgeToEdgeVerticalFade(
  listState: LazyListState,
  includeStatusBarInset: Boolean = true,
  includeNavigationBarInset: Boolean = true,
  topFadeDistance: Dp = DEFAULT_TOP_EDGE_FADE_DISTANCE,
  bottomExtraFadeHeight: Dp = DEFAULT_BOTTOM_EDGE_FADE_EXTRA,
  fadeColor: Color = Color.Unspecified,
  fadeColorProvider: (() -> Color)? = null,
): Modifier =
  this.then(
    VerticalEdgeFadeElement(
      topFadeSolidPx = 0f,
      topFadeDistancePx = 0f,
      topFadeSolidPxProvider = null,
      topFadeDistancePxProvider = null,
      topAlphaProvider = null,
      topLazyListState = listState,
      bottomFadeHeightPx = 0f,
      bottomAlphaProvider = null,
      bottomScrollableState = listState,
      fadeColor = fadeColor,
      fadeColorProvider = fadeColorProvider,
      useAlphaCutoutTopProvider = null,
      includeStatusBarInset = includeStatusBarInset,
      includeNavigationBarInset = includeNavigationBarInset,
      topFadeDistanceDp = topFadeDistance,
      bottomExtraFadeHeightDp = bottomExtraFadeHeight,
    )
  )

internal class EdgeFadeBrushCache {
  private var lastTopMaskSolidPx = Float.NaN
  private var lastTopMaskFadePx = Float.NaN
  private var lastTopMaskStep = -1
  private var cachedTopMaskBrush: Brush? = null

  private var lastTopScrimSolidPx = Float.NaN
  private var lastTopScrimFadePx = Float.NaN
  private var lastTopScrimStep = -1
  private var lastTopScrimColor = Color.Unspecified
  private var cachedTopScrimBrush: Brush? = null

  private var lastBottomStartY = Float.NaN
  private var lastBottomEndY = Float.NaN
  private var lastBottomStep = -1
  private var lastBottomColor = Color.Unspecified
  private var cachedBottomBrush: Brush? = null

  fun getOrCreateTopMask(solidPx: Float, fadePx: Float, fadeAlpha: Float): Brush {
    val step = (fadeAlpha.coerceIn(0f, 1f) * WASH_QUANTIZATION_STEPS).roundToInt()
    val existing = cachedTopMaskBrush
    if (
      existing != null &&
        lastTopMaskSolidPx == solidPx &&
        lastTopMaskFadePx == fadePx &&
        lastTopMaskStep == step
    ) {
      return existing
    }

    val quantizedFade = step / WASH_QUANTIZATION_STEPS.toFloat()
    val totalHeight = (solidPx + fadePx).coerceAtLeast(1f)
    val solidFraction = (solidPx / totalHeight).coerceIn(0f, 1f)
    val fadeSpan = 1f - solidFraction
    val minMaskAlpha = 1f - quantizedFade
    val stops = ArrayList<Pair<Float, Color>>(EDGE_FADE_STOPS + 2)
    if (solidFraction > 0f) {
      stops.add(0f to Color.Black.copy(alpha = minMaskAlpha))
    }
    for (i in 0..EDGE_FADE_STOPS) {
      val t = i / EDGE_FADE_STOPS.toFloat()
      val maskAlpha = minMaskAlpha + (1f - minMaskAlpha) * quinticSmootherStep(t)
      stops.add((solidFraction + t * fadeSpan) to Color.Black.copy(alpha = maskAlpha))
    }

    return Brush.verticalGradient(
        colorStops = stops.toTypedArray(),
        startY = 0f,
        endY = totalHeight,
      )
      .also {
        lastTopMaskSolidPx = solidPx
        lastTopMaskFadePx = fadePx
        lastTopMaskStep = step
        cachedTopMaskBrush = it
      }
  }

  fun getOrCreateTopScrim(
    solidPx: Float,
    fadePx: Float,
    fadeAlpha: Float,
    surfaceColor: Color,
  ): Brush {
    val step = (fadeAlpha.coerceIn(0f, 1f) * WASH_QUANTIZATION_STEPS).roundToInt()
    val existing = cachedTopScrimBrush
    if (
      existing != null &&
        lastTopScrimSolidPx == solidPx &&
        lastTopScrimFadePx == fadePx &&
        lastTopScrimStep == step &&
        lastTopScrimColor == surfaceColor
    ) {
      return existing
    }

    val quantizedFade = step / WASH_QUANTIZATION_STEPS.toFloat()
    val totalHeight = (solidPx + fadePx).coerceAtLeast(1f)
    val solidFraction = (solidPx / totalHeight).coerceIn(0f, 1f)
    val fadeSpan = 1f - solidFraction
    val baseAlpha = surfaceColor.alpha
    val stops = ArrayList<Pair<Float, Color>>(EDGE_FADE_STOPS + 2)
    if (solidFraction > 0f) {
      stops.add(0f to surfaceColor.copy(alpha = baseAlpha * quantizedFade))
    }
    for (i in 0..EDGE_FADE_STOPS) {
      val t = i / EDGE_FADE_STOPS.toFloat()
      val scrimAlpha = baseAlpha * quantizedFade * (1f - quinticSmootherStep(t))
      stops.add((solidFraction + t * fadeSpan) to surfaceColor.copy(alpha = scrimAlpha))
    }

    return Brush.verticalGradient(
        colorStops = stops.toTypedArray(),
        startY = 0f,
        endY = totalHeight,
      )
      .also {
        lastTopScrimSolidPx = solidPx
        lastTopScrimFadePx = fadePx
        lastTopScrimStep = step
        lastTopScrimColor = surfaceColor
        cachedTopScrimBrush = it
      }
  }

  fun getOrCreateBottomScrim(
    startY: Float,
    endY: Float,
    fadeAlpha: Float,
    surfaceColor: Color,
  ): Brush {
    val step = (fadeAlpha.coerceIn(0f, 1f) * WASH_QUANTIZATION_STEPS).roundToInt()
    val existing = cachedBottomBrush
    if (
      existing != null &&
        lastBottomStartY == startY &&
        lastBottomEndY == endY &&
        lastBottomStep == step &&
        lastBottomColor == surfaceColor
    ) {
      return existing
    }

    val quantizedFade = step / WASH_QUANTIZATION_STEPS.toFloat()
    val baseAlpha = surfaceColor.alpha
    val stops =
      Array(EDGE_FADE_STOPS + 1) { i ->
        val t = i / EDGE_FADE_STOPS.toFloat()
        val scrimAlpha = baseAlpha * quantizedFade * quinticSmootherStep(t)
        t to surfaceColor.copy(alpha = scrimAlpha)
      }

    return Brush.verticalGradient(colorStops = stops, startY = startY, endY = endY).also {
      lastBottomStartY = startY
      lastBottomEndY = endY
      lastBottomStep = step
      lastBottomColor = surfaceColor
      cachedBottomBrush = it
    }
  }
}

private const val EDGE_FADE_STOPS = 12
private val DEFAULT_BOTTOM_EDGE_FADE_EXTRA = 32.dp
private val DEFAULT_TOP_EDGE_FADE_DISTANCE = 36.dp
private const val TOP_EDGE_FADE_SCROLL_THRESHOLD_PX = 200f
