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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.isSpecified
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

internal const val SOFT_PRESS_EXPAND_STIFFNESS = 420f
internal const val SOFT_PRESS_ENTER_DURATION_MS = 45
internal const val SOFT_PRESS_EXIT_DURATION_MS = 260
internal const val SOFT_PRESS_CANCEL_DURATION_MS = 150
internal const val SOFT_PRESS_STATE_LAYER_DURATION_MS = 150
internal const val SOFT_PRESS_MIN_RADIUS_FRACTION = 0.45f
internal const val SOFT_PRESS_INITIAL_ALPHA_FRACTION = 0.45f
internal const val SOFT_PRESS_MAX_RADIUS_MULTIPLIER = 1.15f
internal const val SOFT_PRESS_UNBOUNDED_FEATHER_MULTIPLIER = 1.25f
internal const val SOFT_PRESS_CENTER_DRIFT_FRACTION = 0.22f
private const val SOFT_PRESS_RADIAL_STOPS = 8
private const val SOFT_PRESS_QUANTIZATION_STEPS = 120

@Immutable
internal data class SoftPressAlpha(
  val pressedAlpha: Float = 0.28f,
  val focusedAlpha: Float = 0.20f,
  val draggedAlpha: Float = 0.18f,
  val hoveredAlpha: Float = 0.08f,
)

internal val DefaultSoftPressAlpha = SoftPressAlpha()

@Immutable internal data class SoftPressBloomParams(val center: Offset, val radius: Float)

internal fun computeSoftPressBloomParams(
  size: Size,
  pressOrigin: Offset,
  expandProgress: Float,
  bounded: Boolean,
  explicitRadiusPx: Float = Float.NaN,
): SoftPressBloomParams {
  val u = expandProgress.coerceIn(0f, 1f)
  if (!bounded) {
    val center = Offset(size.width * 0.5f, size.height * 0.5f)
    val baseRadius =
      if (explicitRadiusPx.isFinite() && explicitRadiusPx > 0f) {
        explicitRadiusPx
      } else {
        maxOf(size.width, size.height) * 0.5f
      }
    val maxRadius = (baseRadius * SOFT_PRESS_UNBOUNDED_FEATHER_MULTIPLIER).coerceAtLeast(1f)
    val minRadius = (maxRadius * 0.45f).coerceAtLeast(1f)
    val radius = (minRadius + (maxRadius - minRadius) * u).coerceAtLeast(1f)
    return SoftPressBloomParams(center = center, radius = radius)
  }

  val origin =
    if (pressOrigin.isSpecified && pressOrigin.x.isFinite() && pressOrigin.y.isFinite()) {
      Offset(
        x = pressOrigin.x.coerceIn(0f, size.width.coerceAtLeast(0f)),
        y = pressOrigin.y.coerceIn(0f, size.height.coerceAtLeast(0f)),
      )
    } else {
      Offset(size.width * 0.5f, size.height * 0.5f)
    }
  val elementCenter = Offset(size.width * 0.5f, size.height * 0.5f)
  val drift = u * SOFT_PRESS_CENTER_DRIFT_FRACTION
  val center =
    Offset(
      x = origin.x + (elementCenter.x - origin.x) * drift,
      y = origin.y + (elementCenter.y - origin.y) * drift,
    )
  val maxCornerDistance =
    maxOf(
      (origin - Offset(0f, 0f)).getDistance(),
      (origin - Offset(size.width, 0f)).getDistance(),
      (origin - Offset(0f, size.height)).getDistance(),
      (origin - Offset(size.width, size.height)).getDistance(),
    )
  val maxRadius =
    (if (explicitRadiusPx.isFinite() && explicitRadiusPx > 0f) {
        explicitRadiusPx
      } else {
        maxCornerDistance * SOFT_PRESS_MAX_RADIUS_MULTIPLIER
      })
      .coerceAtLeast(1f)
  val minRadius =
    (minOf(size.width, size.height) * SOFT_PRESS_MIN_RADIUS_FRACTION)
      .coerceAtMost(maxRadius)
      .coerceAtLeast(1f)
  val radius = (minRadius + (maxRadius - minRadius) * u).coerceAtLeast(1f)
  return SoftPressBloomParams(center = center, radius = radius)
}

internal fun sampleSoftPressAlpha(
  point: Offset,
  params: SoftPressBloomParams,
  peakAlpha: Float,
): Float {
  if (peakAlpha <= 0f || params.radius <= 0.001f) return 0f
  val t = ((point - params.center).getDistance() / params.radius).coerceIn(0f, 1f)
  return peakAlpha * (1f - softPressCubicStep(t))
}

internal fun twineSoftPressIndication(
  bounded: Boolean = true,
  radius: Dp = Dp.Unspecified,
  color: ColorProducer,
  alpha: SoftPressAlpha = DefaultSoftPressAlpha,
): IndicationNodeFactory =
  TwineSoftPressIndicationNodeFactory(
    bounded = bounded,
    radius = radius,
    color = color,
    alpha = alpha,
  )

internal class TwineSoftPressIndicationNodeFactory(
  private val bounded: Boolean,
  private val radius: Dp,
  private val color: ColorProducer,
  private val alpha: SoftPressAlpha,
) : IndicationNodeFactory {

  override fun create(interactionSource: InteractionSource): DelegatableNode =
    TwineSoftPressIndicationNode(
      interactionSource = interactionSource,
      bounded = bounded,
      radius = radius,
      color = color,
      alpha = alpha,
    )

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is TwineSoftPressIndicationNodeFactory) return false
    if (bounded != other.bounded) return false
    if (radius != other.radius) return false
    if (color != other.color) return false
    if (alpha != other.alpha) return false
    return true
  }

  override fun hashCode(): Int {
    var result = bounded.hashCode()
    result = 31 * result + radius.hashCode()
    result = 31 * result + color.hashCode()
    result = 31 * result + alpha.hashCode()
    return result
  }
}

private class TwineSoftPressIndicationNode(
  private val interactionSource: InteractionSource,
  private val bounded: Boolean,
  private val radius: Dp,
  private val color: ColorProducer,
  private val alpha: SoftPressAlpha,
) : Modifier.Node(), DrawModifierNode {

  private var pressPosition: Offset = Offset.Unspecified
  private val pressAlpha = Animatable(0f)
  private val expandProgress = Animatable(0f)
  private val stateLayerAlpha = Animatable(0f)

  private var pressEnterJob: Job? = null
  private var pressFadeJob: Job? = null
  private var pressExpandJob: Job? = null
  private var stateLayerJob: Job? = null

  private var hoverCount = 0
  private var focusCount = 0
  private var dragCount = 0

  private val pressBrushCache = SoftPressBrushCache()
  private val stateBrushCache = SoftPressBrushCache()

  override fun onAttach() {
    coroutineScope.launch {
      interactionSource.interactions.collect { interaction ->
        when (interaction) {
          is PressInteraction.Press -> {
            pressFadeJob?.cancel()
            pressExpandJob?.cancel()
            pressEnterJob?.cancel()
            pressPosition = interaction.pressPosition
            expandProgress.snapTo(0f)
            pressExpandJob =
              coroutineScope.launch {
                expandProgress.animateTo(
                  targetValue = 1f,
                  animationSpec =
                    spring(
                      dampingRatio = 1f,
                      stiffness = SOFT_PRESS_EXPAND_STIFFNESS,
                      visibilityThreshold = 0.002f,
                    ),
                )
              }
            pressEnterJob =
              coroutineScope.launch {
                pressAlpha.snapTo(maxOf(pressAlpha.value, SOFT_PRESS_INITIAL_ALPHA_FRACTION))
                pressAlpha.animateTo(
                  targetValue = 1f,
                  animationSpec =
                    tween(
                      durationMillis = SOFT_PRESS_ENTER_DURATION_MS,
                      easing = FastOutSlowInEasing,
                    ),
                )
              }
          }
          is PressInteraction.Release -> {
            pressFadeJob?.cancel()
            val enterJob = pressEnterJob
            pressFadeJob =
              coroutineScope.launch {
                enterJob?.join()
                pressAlpha.animateTo(
                  targetValue = 0f,
                  animationSpec =
                    tween(
                      durationMillis = SOFT_PRESS_EXIT_DURATION_MS,
                      easing = FastOutSlowInEasing,
                    ),
                )
              }
          }
          is PressInteraction.Cancel -> {
            pressEnterJob?.cancel()
            pressFadeJob?.cancel()
            pressFadeJob =
              coroutineScope.launch {
                pressAlpha.animateTo(
                  targetValue = 0f,
                  animationSpec =
                    tween(
                      durationMillis = SOFT_PRESS_CANCEL_DURATION_MS,
                      easing = FastOutSlowInEasing,
                    ),
                )
              }
          }
          is HoverInteraction.Enter -> {
            hoverCount += 1
            updateStateLayer()
          }
          is HoverInteraction.Exit -> {
            hoverCount = (hoverCount - 1).coerceAtLeast(0)
            updateStateLayer()
          }
          is FocusInteraction.Focus -> {
            focusCount += 1
            updateStateLayer()
          }
          is FocusInteraction.Unfocus -> {
            focusCount = (focusCount - 1).coerceAtLeast(0)
            updateStateLayer()
          }
          is DragInteraction.Start -> {
            dragCount += 1
            updateStateLayer()
          }
          is DragInteraction.Stop,
          is DragInteraction.Cancel -> {
            dragCount = (dragCount - 1).coerceAtLeast(0)
            updateStateLayer()
          }
        }
      }
    }
  }

  override fun onDetach() {
    hoverCount = 0
    focusCount = 0
    dragCount = 0
    pressPosition = Offset.Unspecified
  }

  private fun updateStateLayer() {
    val targetAlpha =
      when {
        dragCount > 0 -> alpha.draggedAlpha
        focusCount > 0 -> alpha.focusedAlpha
        hoverCount > 0 -> alpha.hoveredAlpha
        else -> 0f
      }
    stateLayerJob?.cancel()
    stateLayerJob =
      coroutineScope.launch {
        stateLayerAlpha.animateTo(
          targetValue = targetAlpha,
          animationSpec =
            tween(durationMillis = SOFT_PRESS_STATE_LAYER_DURATION_MS, easing = FastOutSlowInEasing),
        )
      }
  }

  override fun ContentDrawScope.draw() {
    drawContent()

    val currentPressAlpha = (pressAlpha.value * alpha.pressedAlpha).coerceIn(0f, 1f)
    val currentStateAlpha = stateLayerAlpha.value.coerceIn(0f, 1f)
    if (
      (currentPressAlpha <= 0.001f && currentStateAlpha <= 0.001f) ||
        size.width <= 0f ||
        size.height <= 0f
    ) {
      return
    }

    val tint = color()
    if (tint == Color.Unspecified || tint.alpha <= 0f) return

    val explicitRadiusPx = if (radius.isSpecified) radius.toPx() else Float.NaN

    if (currentStateAlpha > 0.001f) {
      val stateRadius =
        if (explicitRadiusPx.isFinite() && explicitRadiusPx > 0f) {
            explicitRadiusPx * SOFT_PRESS_UNBOUNDED_FEATHER_MULTIPLIER
          } else {
            maxOf(size.width, size.height) * 0.75f
          }
          .coerceAtLeast(1f)
      val stateCenter = size.center
      val stateBrush =
        stateBrushCache.getOrCreate(
          center = stateCenter,
          radius = stateRadius,
          peakAlpha = currentStateAlpha,
          tint = tint,
        )
      if (bounded) {
        drawRect(brush = stateBrush)
      } else {
        drawCircle(brush = stateBrush, radius = stateRadius, center = stateCenter)
      }
    }

    if (currentPressAlpha > 0.001f) {
      val params =
        computeSoftPressBloomParams(
          size = size,
          pressOrigin = pressPosition,
          expandProgress = expandProgress.value,
          bounded = bounded,
          explicitRadiusPx = explicitRadiusPx,
        )
      val pressBrush =
        pressBrushCache.getOrCreate(
          center = params.center,
          radius = params.radius,
          peakAlpha = currentPressAlpha,
          tint = tint,
        )
      if (bounded) {
        drawRect(brush = pressBrush)
      } else {
        drawCircle(brush = pressBrush, radius = params.radius, center = params.center)
      }
    }
  }
}

private class SoftPressBrushCache {
  private var lastCenterX = Int.MIN_VALUE
  private var lastCenterY = Int.MIN_VALUE
  private var lastRadiusStep = Int.MIN_VALUE
  private var lastAlphaStep = -1
  private var lastTint = Color.Unspecified
  private var cachedBrush: Brush? = null

  fun getOrCreate(center: Offset, radius: Float, peakAlpha: Float, tint: Color): Brush {
    val centerX = center.x.roundToInt()
    val centerY = center.y.roundToInt()
    val radiusStep = (radius * 2f).roundToInt()
    val alphaStep = (peakAlpha.coerceIn(0f, 1f) * SOFT_PRESS_QUANTIZATION_STEPS).roundToInt()
    val existing = cachedBrush
    if (
      existing != null &&
        lastCenterX == centerX &&
        lastCenterY == centerY &&
        lastRadiusStep == radiusStep &&
        lastAlphaStep == alphaStep &&
        lastTint == tint
    ) {
      return existing
    }

    val quantizedAlpha = alphaStep / SOFT_PRESS_QUANTIZATION_STEPS.toFloat()
    val baseAlpha = tint.alpha
    val stops =
      Array(SOFT_PRESS_RADIAL_STOPS + 1) { i ->
        val t = i / SOFT_PRESS_RADIAL_STOPS.toFloat()
        val a = quantizedAlpha * baseAlpha * (1f - softPressCubicStep(t))
        t to tint.copy(alpha = a)
      }

    return Brush.radialGradient(colorStops = stops, center = center, radius = radius).also {
      lastCenterX = centerX
      lastCenterY = centerY
      lastRadiusStep = radiusStep
      lastAlphaStep = alphaStep
      lastTint = tint
      cachedBrush = it
    }
  }
}

private fun softPressCubicStep(t: Float): Float = t * t * (3f - 2f * t)
