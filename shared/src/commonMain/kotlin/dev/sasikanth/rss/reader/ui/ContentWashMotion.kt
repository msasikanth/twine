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

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.shaders.createFloatingSurfaceShadowProvider
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

@Composable
internal fun rememberContentWashDimState(): ContentWashDimState {
  return remember { ContentWashDimState() }
}

@Composable
internal fun ContentWashDimOverlay(
  state: ContentWashDimState,
  isDarkTheme: Boolean,
  modifier: Modifier = Modifier,
) {
  val cache = remember { WashDimBrushCache() }
  val peakDimAlpha = if (isDarkTheme) WASH_DIM_ALPHA_DARK else WASH_DIM_ALPHA_LIGHT
  Spacer(
    modifier =
      modifier.fillMaxSize().drawBehind {
        if (!state.isEnabled) return@drawBehind
        val provider = state.progressProvider ?: return@drawBehind
        val u = provider().coerceIn(0f, 1f)
        if (u <= 0.001f || u >= 0.999f || size.width <= 0f || size.height <= 0f) {
          return@drawBehind
        }
        val slideMarginPx = size.height * state.slideFractionProvider().coerceAtLeast(0f)
        val rampProgress =
          if (state.isPopping) WASH_DIM_RAMP_OUT_PROGRESS else WASH_DIM_RAMP_IN_PROGRESS
        val brush =
          cache.getOrCreate(
            transitionProgress = u,
            peakDimAlpha = peakDimAlpha,
            startAnchor = state.startAnchorProvider(),
            endAnchor = state.endAnchorProvider(),
            size = size,
            slideMarginPx = slideMarginPx,
            rampProgress = rampProgress,
          ) ?: return@drawBehind
        drawRect(brush = brush)
      }
  )
}

@Composable
internal fun ContentWashShaderWarmup(isDarkTheme: Boolean, modifier: Modifier = Modifier) {
  var phase by remember { mutableIntStateOf(0) }
  if (phase == 2) return

  LaunchedEffect(Unit) {
    delay(800.milliseconds)
    phase = 1
    withFrameNanos {}
    withFrameNanos {}
    phase = 2
  }
  if (phase == 0) return

  val washCache = remember { WashBrushCache() }
  val dimCache = remember { WashDimBrushCache() }
  val shadowProvider = remember { createFloatingSurfaceShadowProvider() }
  val peakDimAlpha = if (isDarkTheme) WASH_DIM_ALPHA_DARK else WASH_DIM_ALPHA_LIGHT

  Spacer(
    modifier =
      modifier
        .size(4.dp)
        .graphicsLayer {
          alpha = 0.01f
          compositingStrategy = CompositingStrategy.Offscreen
        }
        .drawWithContent {
          if (size.width <= 0f || size.height <= 0f) return@drawWithContent
          val washBrush =
            washCache.getOrCreate(
              transitionProgress = 0.5f,
              direction = WashDirection.Reveal,
              startAnchor = DefaultWashPushStartAnchor,
              endAnchor = DefaultWashPushEndAnchor,
              size = size,
              slideMarginPx = 0f,
              centerOffsetY = 0f,
            )
          if (washBrush != null) {
            drawRect(color = Color.White)
            drawRect(brush = washBrush, blendMode = BlendMode.DstIn)
          }
          val dimBrush =
            dimCache.getOrCreate(
              transitionProgress = 0.5f,
              peakDimAlpha = peakDimAlpha,
              startAnchor = DefaultWashPushStartAnchor,
              endAnchor = DefaultWashPushEndAnchor,
              size = size,
              slideMarginPx = 0f,
            )
          if (dimBrush != null) {
            drawRect(brush = dimBrush)
          }
          val shadowBrush =
            shadowProvider?.createBrush(
              rectMinX = 1f,
              rectMinY = 1f,
              rectMaxX = size.width,
              rectMaxY = size.height,
              cornerRadius = 1f,
              offset1X = 0f,
              offset1Y = 1f,
              sigma1 = 2f,
              alpha1 = 0.24f,
              offset2X = 0f,
              offset2Y = 0.5f,
              sigma2 = 1f,
              alpha2 = 0.10f,
            )
          if (shadowBrush != null) {
            drawRect(brush = shadowBrush)
          }
        }
  )
}

internal const val WASH_ENTER_DURATION_MS = 520
internal const val WASH_EXIT_DURATION_MS = 440
internal const val WASH_FEATHER_FRACTION = 0.30f
internal const val WASH_DIM_ALPHA_LIGHT = 0.32f
internal const val WASH_DIM_ALPHA_DARK = 0.48f
internal const val WASH_DIM_RAMP_IN_PROGRESS = 0.05f
internal const val WASH_DIM_RAMP_OUT_PROGRESS = 0.20f
internal const val WASH_ENTER_PROGRESS_STIFFNESS = 150f
internal const val WASH_EXIT_PROGRESS_STIFFNESS = 185f
internal const val WASH_ENTER_SLIDE_FRACTION = 0.11f
internal const val WASH_EXIT_SLIDE_FRACTION = 0.08f
internal const val WASH_POP_ENTER_SLIDE_FRACTION = 0.08f
internal const val WASH_POP_EXIT_SLIDE_FRACTION = 0.11f
internal val DefaultWashPushStartAnchor = Offset(0.5f, 0.72f)
internal val DefaultWashPushEndAnchor = Offset(0.5f, 0.24f)
internal const val WASH_QUANTIZATION_STEPS = 120
internal val WashEnterProgressSpring: SpringSpec<Float> =
  spring(dampingRatio = 1f, stiffness = WASH_ENTER_PROGRESS_STIFFNESS, visibilityThreshold = 0.002f)
internal val WashExitProgressSpring: SpringSpec<Float> =
  spring(dampingRatio = 1f, stiffness = WASH_EXIT_PROGRESS_STIFFNESS, visibilityThreshold = 0.002f)

internal enum class WashDirection {
  Dissolve,
  Reveal,
}

@Immutable
internal data class RadialWashMaskParams(
  val center: Offset,
  val leadRadius: Float,
  val coreRadius: Float,
  val feather: Float,
)

internal fun computeRadialWashMaskParams(
  transitionProgress: Float,
  startAnchor: Offset,
  endAnchor: Offset,
  size: Size,
  slideMarginPx: Float = 0f,
  featherFraction: Float = WASH_FEATHER_FRACTION,
): RadialWashMaskParams {
  val u = transitionProgress.coerceIn(0f, 1f)
  val c0 =
    Offset(
      x = startAnchor.x.coerceIn(0f, 1f) * size.width,
      y = startAnchor.y.coerceIn(0f, 1f) * size.height,
    )
  val c1 =
    Offset(
      x = endAnchor.x.coerceIn(0f, 1f) * size.width,
      y = endAnchor.y.coerceIn(0f, 1f) * size.height,
    )
  val center = Offset(x = c0.x + (c1.x - c0.x) * u, y = c0.y + (c1.y - c0.y) * u)
  val travelDistance = (c1 - c0).getDistance()
  val maxCornerDistance =
    maxOf(
      (c1 - Offset(0f, 0f)).getDistance(),
      (c1 - Offset(size.width, 0f)).getDistance(),
      (c1 - Offset(0f, size.height)).getDistance(),
      (c1 - Offset(size.width, size.height)).getDistance(),
    )
  val feather =
    (maxOf(size.width, size.height) * featherFraction.coerceAtLeast(0.01f)).coerceAtLeast(1f)
  val maxLeadRadius =
    maxOf(maxCornerDistance, travelDistance) + slideMarginPx.coerceAtLeast(0f) + feather
  val leadRadius = u * maxLeadRadius
  val coreRadius = leadRadius - feather
  return RadialWashMaskParams(
    center = center,
    leadRadius = leadRadius,
    coreRadius = coreRadius,
    feather = feather,
  )
}

internal fun sampleRadialWashAlpha(
  point: Offset,
  params: RadialWashMaskParams,
  direction: WashDirection,
): Float {
  if (params.leadRadius <= 0.001f) {
    return when (direction) {
      WashDirection.Dissolve -> 1f
      WashDirection.Reveal -> 0f
    }
  }
  val distance = (point - params.center).getDistance()
  val normalized = ((params.leadRadius - distance) / params.feather).coerceIn(0f, 1f)
  val eased = quinticSmootherStep(normalized)
  return when (direction) {
    WashDirection.Dissolve -> 1f - eased
    WashDirection.Reveal -> eased
  }
}

internal fun sampleRadialWashDimAlpha(
  point: Offset,
  params: RadialWashMaskParams,
  transitionProgress: Float,
  peakDimAlpha: Float,
  rampProgress: Float = WASH_DIM_RAMP_IN_PROGRESS,
): Float {
  val u = transitionProgress.coerceIn(0f, 1f)
  if (u <= 0.001f || u >= 0.999f || peakDimAlpha <= 0f) return 0f
  val ramp = quinticSmootherStep((u / rampProgress.coerceAtLeast(0.001f)).coerceIn(0f, 1f))
  return peakDimAlpha * ramp * sampleRadialWashAlpha(point, params, WashDirection.Dissolve)
}

@Stable
internal class ContentWashDimState {
  private var activeKey: String? = null

  var progressProvider by mutableStateOf<(() -> Float)?>(null)
    private set

  var startAnchorProvider by mutableStateOf<() -> Offset>({ DefaultWashPushStartAnchor })
    private set

  var endAnchorProvider by mutableStateOf<() -> Offset>({ DefaultWashPushEndAnchor })
    private set

  var slideFractionProvider by mutableStateOf<() -> Float>({ WASH_ENTER_SLIDE_FRACTION })
    private set

  var isEnabled by mutableStateOf(true)

  var isPopping by mutableStateOf(false)

  fun bind(
    contentKey: String,
    progressProvider: () -> Float,
    startAnchorProvider: () -> Offset,
    endAnchorProvider: () -> Offset,
    slideFractionProvider: () -> Float,
  ) {
    activeKey = contentKey
    this.progressProvider = progressProvider
    this.startAnchorProvider = startAnchorProvider
    this.endAnchorProvider = endAnchorProvider
    this.slideFractionProvider = slideFractionProvider
  }

  fun unbind(contentKey: String) {
    if (activeKey == contentKey) {
      activeKey = null
      progressProvider = null
    }
  }
}

internal fun Modifier.contentWashMask(
  progressProvider: () -> Float,
  directionProvider: () -> WashDirection,
  startAnchorProvider: () -> Offset = { DefaultWashPushStartAnchor },
  endAnchorProvider: () -> Offset = { DefaultWashPushEndAnchor },
  slideFractionProvider: () -> Float = { WASH_ENTER_SLIDE_FRACTION },
  slideSignProvider: () -> Float = { 1f },
): Modifier =
  this.then(
    ContentWashMaskElement(
      progressProvider = progressProvider,
      directionProvider = directionProvider,
      startAnchorProvider = startAnchorProvider,
      endAnchorProvider = endAnchorProvider,
      slideFractionProvider = slideFractionProvider,
      slideSignProvider = slideSignProvider,
    )
  )

private data class ContentWashMaskElement(
  val progressProvider: () -> Float,
  val directionProvider: () -> WashDirection,
  val startAnchorProvider: () -> Offset,
  val endAnchorProvider: () -> Offset,
  val slideFractionProvider: () -> Float,
  val slideSignProvider: () -> Float,
) : ModifierNodeElement<ContentWashMaskNode>() {
  override fun create(): ContentWashMaskNode =
    ContentWashMaskNode(
      progressProvider = progressProvider,
      directionProvider = directionProvider,
      startAnchorProvider = startAnchorProvider,
      endAnchorProvider = endAnchorProvider,
      slideFractionProvider = slideFractionProvider,
      slideSignProvider = slideSignProvider,
    )

  override fun update(node: ContentWashMaskNode) {
    node.progressProvider = progressProvider
    node.directionProvider = directionProvider
    node.startAnchorProvider = startAnchorProvider
    node.endAnchorProvider = endAnchorProvider
    node.slideFractionProvider = slideFractionProvider
    node.slideSignProvider = slideSignProvider
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "contentWashMask"
  }
}

private class ContentWashMaskNode(
  var progressProvider: () -> Float,
  var directionProvider: () -> WashDirection,
  var startAnchorProvider: () -> Offset,
  var endAnchorProvider: () -> Offset,
  var slideFractionProvider: () -> Float,
  var slideSignProvider: () -> Float,
) : Modifier.Node(), LayoutModifierNode, DrawModifierNode {
  private val cache = WashBrushCache()

  override fun MeasureScope.measure(
    measurable: Measurable,
    constraints: Constraints,
  ): MeasureResult {
    val placeable = measurable.measure(constraints)
    return layout(placeable.width, placeable.height) {
      placeable.placeWithLayer(0, 0) {
        val p = progressProvider().coerceIn(0f, 1f)
        compositingStrategy =
          if (p > 0.001f && p < 0.999f) {
            CompositingStrategy.Offscreen
          } else {
            CompositingStrategy.Auto
          }
      }
    }
  }

  override fun ContentDrawScope.draw() {
    val p = progressProvider().coerceIn(0f, 1f)
    if (p >= 0.999f) return
    if (p <= 0.001f || size.width <= 0f || size.height <= 0f) {
      drawContent()
      return
    }
    val direction = directionProvider()
    val transitionProgress =
      when (direction) {
        WashDirection.Dissolve -> p
        WashDirection.Reveal -> 1f - p
      }
    val slideMarginPx = size.height * slideFractionProvider().coerceAtLeast(0f)
    val centerOffsetY = -slideSignProvider() * p * slideMarginPx
    val brush =
      cache.getOrCreate(
        transitionProgress = transitionProgress,
        direction = direction,
        startAnchor = startAnchorProvider(),
        endAnchor = endAnchorProvider(),
        size = size,
        slideMarginPx = slideMarginPx,
        centerOffsetY = centerOffsetY,
      )
    if (brush == null) {
      if (direction == WashDirection.Dissolve) {
        drawContent()
      }
      return
    }
    drawContent()
    drawRect(brush = brush, blendMode = BlendMode.DstIn)
  }
}

private class WashBrushCache {
  private var lastStep = -1
  private var lastDirection: WashDirection? = null
  private var lastStartX = Float.NaN
  private var lastStartY = Float.NaN
  private var lastEndX = Float.NaN
  private var lastEndY = Float.NaN
  private var lastWidth = Float.NaN
  private var lastHeight = Float.NaN
  private var lastSlideMargin = Float.NaN
  private var lastCenterOffsetYPx = Int.MIN_VALUE
  private var cachedBrush: Brush? = null

  fun getOrCreate(
    transitionProgress: Float,
    direction: WashDirection,
    startAnchor: Offset,
    endAnchor: Offset,
    size: Size,
    slideMarginPx: Float,
    centerOffsetY: Float,
  ): Brush? {
    val clampedProgress = transitionProgress.coerceIn(0f, 1f)
    val step = (clampedProgress * WASH_QUANTIZATION_STEPS).roundToInt()
    val centerOffsetYPx = centerOffsetY.roundToInt()
    if (
      lastStep == step &&
        lastDirection == direction &&
        lastStartX == startAnchor.x &&
        lastStartY == startAnchor.y &&
        lastEndX == endAnchor.x &&
        lastEndY == endAnchor.y &&
        lastWidth == size.width &&
        lastHeight == size.height &&
        lastSlideMargin == slideMarginPx &&
        lastCenterOffsetYPx == centerOffsetYPx
    ) {
      return cachedBrush
    }

    val quantizedProgress = step / WASH_QUANTIZATION_STEPS.toFloat()
    val params =
      computeRadialWashMaskParams(
        transitionProgress = quantizedProgress,
        startAnchor = startAnchor,
        endAnchor = endAnchor,
        size = size,
        slideMarginPx = slideMarginPx,
      )
    val brush =
      if (params.leadRadius <= 0.5f) {
        null
      } else {
        val coreStop = (params.coreRadius / params.leadRadius).coerceIn(0f, 1f)
        val bandSpan = (1f - coreStop).coerceAtLeast(0f)
        val coreAlpha =
          when (direction) {
            WashDirection.Dissolve -> 0f
            WashDirection.Reveal -> 1f
          }
        val stops = ArrayList<Pair<Float, Color>>(WASH_BAND_STOPS + 2)
        if (coreStop > 0.001f) {
          stops.add(0f to Color.Black.copy(alpha = coreAlpha))
        }
        for (i in 0..WASH_BAND_STOPS) {
          val t = i / WASH_BAND_STOPS.toFloat()
          val pos = coreStop + t * bandSpan
          val r = pos * params.leadRadius
          val normalized = ((params.leadRadius - r) / params.feather).coerceIn(0f, 1f)
          val eased = quinticSmootherStep(normalized)
          val alpha =
            when (direction) {
              WashDirection.Dissolve -> 1f - eased
              WashDirection.Reveal -> eased
            }
          stops.add(pos to Color.Black.copy(alpha = alpha))
        }
        Brush.radialGradient(
          colorStops = stops.toTypedArray(),
          center = Offset(params.center.x, params.center.y + centerOffsetY),
          radius = params.leadRadius,
        )
      }

    lastStep = step
    lastDirection = direction
    lastStartX = startAnchor.x
    lastStartY = startAnchor.y
    lastEndX = endAnchor.x
    lastEndY = endAnchor.y
    lastWidth = size.width
    lastHeight = size.height
    lastSlideMargin = slideMarginPx
    lastCenterOffsetYPx = centerOffsetYPx
    cachedBrush = brush
    return brush
  }
}

private class WashDimBrushCache {
  private var lastStep = -1
  private var lastPeakDimAlpha = Float.NaN
  private var lastStartX = Float.NaN
  private var lastStartY = Float.NaN
  private var lastEndX = Float.NaN
  private var lastEndY = Float.NaN
  private var lastWidth = Float.NaN
  private var lastHeight = Float.NaN
  private var lastSlideMargin = Float.NaN
  private var lastRampProgress = Float.NaN
  private var cachedBrush: Brush? = null

  fun getOrCreate(
    transitionProgress: Float,
    peakDimAlpha: Float,
    startAnchor: Offset,
    endAnchor: Offset,
    size: Size,
    slideMarginPx: Float,
    rampProgress: Float = WASH_DIM_RAMP_IN_PROGRESS,
  ): Brush? {
    val clampedProgress = transitionProgress.coerceIn(0f, 1f)
    val step = (clampedProgress * WASH_QUANTIZATION_STEPS).roundToInt()
    if (
      lastStep == step &&
        lastPeakDimAlpha == peakDimAlpha &&
        lastStartX == startAnchor.x &&
        lastStartY == startAnchor.y &&
        lastEndX == endAnchor.x &&
        lastEndY == endAnchor.y &&
        lastWidth == size.width &&
        lastHeight == size.height &&
        lastSlideMargin == slideMarginPx &&
        lastRampProgress == rampProgress
    ) {
      return cachedBrush
    }

    val quantizedProgress = step / WASH_QUANTIZATION_STEPS.toFloat()
    val ramp =
      quinticSmootherStep((quantizedProgress / rampProgress.coerceAtLeast(0.001f)).coerceIn(0f, 1f))
    val effectiveDim = peakDimAlpha * ramp
    val brush =
      if (effectiveDim <= 0.001f) {
        null
      } else {
        val params =
          computeRadialWashMaskParams(
            transitionProgress = quantizedProgress,
            startAnchor = startAnchor,
            endAnchor = endAnchor,
            size = size,
            slideMarginPx = slideMarginPx,
          )
        if (params.leadRadius <= 0.5f) {
          SolidColor(Color.Black.copy(alpha = effectiveDim))
        } else {
          val coreStop = (params.coreRadius / params.leadRadius).coerceIn(0f, 1f)
          val bandSpan = (1f - coreStop).coerceAtLeast(0f)
          val stops = ArrayList<Pair<Float, Color>>(WASH_BAND_STOPS + 2)
          if (coreStop > 0.001f) {
            stops.add(0f to Color.Black.copy(alpha = 0f))
          }
          for (i in 0..WASH_BAND_STOPS) {
            val t = i / WASH_BAND_STOPS.toFloat()
            val pos = coreStop + t * bandSpan
            val r = pos * params.leadRadius
            val normalized = ((params.leadRadius - r) / params.feather).coerceIn(0f, 1f)
            val alpha = effectiveDim * (1f - quinticSmootherStep(normalized))
            stops.add(pos to Color.Black.copy(alpha = alpha))
          }
          Brush.radialGradient(
            colorStops = stops.toTypedArray(),
            center = params.center,
            radius = params.leadRadius,
          )
        }
      }

    lastStep = step
    lastPeakDimAlpha = peakDimAlpha
    lastStartX = startAnchor.x
    lastStartY = startAnchor.y
    lastEndX = endAnchor.x
    lastEndY = endAnchor.y
    lastWidth = size.width
    lastHeight = size.height
    lastSlideMargin = slideMarginPx
    lastRampProgress = rampProgress
    cachedBrush = brush
    return brush
  }
}

internal fun quinticSmootherStep(t: Float): Float = t * t * t * (t * (t * 6f - 15f) + 10f)

private const val WASH_BAND_STOPS = 8
