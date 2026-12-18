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

package dev.sasikanth.rss.reader.components.shaders

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.ui.AppTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

internal const val HALFTONE_SHADER_SOURCE =
  """
  uniform float2 uResolution;
  uniform float uTime;
  uniform float uDensity;
  uniform float uIsDark;
  uniform float uCellDp;
  uniform float uRampStart;
  uniform float uRampEnd;
  uniform float uPeakTone;
  uniform float uSlopeX;
  uniform float uSlopeY;
  uniform float uWaveAmp;
  uniform float uInkAlpha;
  uniform float4 uSurfaceColor;
  uniform float4 uPrimaryColor;
  uniform float4 uPrimaryContainerColor;
  uniform float4 uSecondaryColor;

  half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 uv = fragCoord / res;

    float curveOffset =
      uWaveAmp * sin(uv.x * 3.14159 - uTime * 3.0) +
      (uWaveAmp * 0.5) * cos((uv.x * 1.4 - uv.y) * 4.2 + uTime * 2.0);
    float sweep = uv.y * uSlopeY + (1.0 - uv.x) * uSlopeX + curveOffset;
    float tone = clamp(1.0 - smoothstep(uRampStart, uRampEnd, sweep), 0.0, 1.0);
    tone = pow(tone, 1.06) * uPeakTone;

    float cellSize = max(uCellDp * uDensity, 5.0);
    float2 rotated = float2(
      fragCoord.x * 0.8660254 - fragCoord.y * 0.5,
      fragCoord.x * 0.5 + fragCoord.y * 0.8660254
    );
    float2 g = (rotated / cellSize) * 6.2831853;
    float spot = 0.5 + 0.25 * (cos(g.x) + cos(g.y));
    float gradLen = (1.5707963 / cellSize) * length(float2(sin(g.x), sin(g.y)));
    float aa = max(gradLen * 1.15, (1.5707963 / cellSize) * 0.25);
    float threshold = mix(1.0 + aa, -aa, tone);
    float inkMask = smoothstep(threshold - aa, threshold + aa, spot) * uInkAlpha;

    float3 lightMid = mix(uPrimaryColor.rgb, uPrimaryContainerColor.rgb, 0.22);
    float3 lightLow = mix(uPrimaryColor.rgb, uSecondaryColor.rgb, 0.52);
    float3 lightInk = mix(
      lightLow,
      mix(lightMid, uPrimaryColor.rgb, smoothstep(0.45, 0.92, tone)),
      smoothstep(0.08, 0.52, tone)
    );

    float3 darkLow = mix(uPrimaryColor.rgb, uSecondaryColor.rgb, 0.55);
    float3 darkInk = mix(
      darkLow,
      mix(uPrimaryColor.rgb, uPrimaryContainerColor.rgb, smoothstep(0.62, 0.96, tone)),
      smoothstep(0.10, 0.58, tone)
    );

    float3 inkColor = mix(lightInk, darkInk, uIsDark);
    float3 finalRgb = mix(uSurfaceColor.rgb, inkColor, inkMask);
    return half4(half3(finalRgb), 1.0);
  }
  """

@Immutable
internal data class HalftoneConfig(
  val cellDp: Float,
  val rampStart: Float,
  val rampEnd: Float,
  val peakTone: Float,
  val slopeX: Float,
  val slopeY: Float,
  val waveAmp: Float,
  val inkAlpha: Float = 1f,
  val animate: Boolean = false,
) {
  companion object {
    val Onboarding =
      HalftoneConfig(
        cellDp = 8.5f,
        rampStart = -0.06f,
        rampEnd = 0.78f,
        peakTone = 0.96f,
        slopeX = 0.22f,
        slopeY = 1.0f,
        waveAmp = 0.055f,
        inkAlpha = 1f,
        animate = true,
      )

    val PaywallHeader =
      HalftoneConfig(
        cellDp = 7.0f,
        rampStart = -0.14f,
        rampEnd = 0.82f,
        peakTone = 0.64f,
        slopeX = 0.16f,
        slopeY = 1.0f,
        waveAmp = 0.04f,
        inkAlpha = 0.90f,
        animate = false,
      )

    val SubscribedCard =
      HalftoneConfig(
        cellDp = 5.5f,
        rampStart = -0.08f,
        rampEnd = 0.64f,
        peakTone = 0.88f,
        slopeX = 1.0f,
        slopeY = 0.24f,
        waveAmp = 0.025f,
        inkAlpha = 0.92f,
        animate = false,
      )

    val UpgradeCard =
      HalftoneConfig(
        cellDp = 5.5f,
        rampStart = -0.12f,
        rampEnd = 0.56f,
        peakTone = 0.64f,
        slopeX = 1.0f,
        slopeY = 0.26f,
        waveAmp = 0.02f,
        inkAlpha = 0.68f,
        animate = false,
      )

    val CollectionCard =
      HalftoneConfig(
        cellDp = 5.2f,
        rampStart = -0.10f,
        rampEnd = 0.54f,
        peakTone = 0.56f,
        slopeX = 0.85f,
        slopeY = 0.72f,
        waveAmp = 0.02f,
        inkAlpha = 0.52f,
        animate = false,
      )
  }
}

internal fun interface HalftoneShaderProvider {
  fun createBrush(
    width: Float,
    height: Float,
    time: Float,
    density: Float,
    isDark: Boolean,
    config: HalftoneConfig,
    surfaceColor: Color,
    primaryColor: Color,
    primaryContainerColor: Color,
    secondaryColor: Color,
  ): Brush?
}

@Composable internal expect fun rememberHalftoneShaderProvider(): HalftoneShaderProvider?

private class StaticBrushCache {
  var width: Float = -1f
  var height: Float = -1f
  var brush: Brush? = null
}

@Composable
internal fun HalftoneBackdrop(
  modifier: Modifier = Modifier,
  config: HalftoneConfig = HalftoneConfig.Onboarding,
  surfaceColor: Color = AppTheme.colorScheme.surface,
) {
  val colorScheme = AppTheme.colorScheme
  val isDark = AppTheme.isDark
  val density = LocalDensity.current.density
  val isInPreview = LocalInspectionMode.current
  val shaderProvider = rememberHalftoneShaderProvider()
  val shouldAnimate = config.animate && !isInPreview

  val timeState =
    if (shouldAnimate) {
      val transition = rememberInfiniteTransition(label = "halftone_drift")
      transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec =
          infiniteRepeatable(
            animation = tween(durationMillis = 96_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
          ),
        label = "halftone_time",
      )
    } else {
      remember { mutableFloatStateOf(0f) }
    }

  val primaryColor = colorScheme.primary
  val primaryContainerColor = colorScheme.primaryContainer
  val secondaryColor = colorScheme.secondary

  val staticCache =
    remember(
      shaderProvider,
      config,
      density,
      isDark,
      surfaceColor,
      primaryColor,
      primaryContainerColor,
      secondaryColor,
    ) {
      StaticBrushCache()
    }

  Canvas(modifier = modifier) {
    val shaderBrush =
      if (shouldAnimate) {
        shaderProvider?.createBrush(
          width = size.width,
          height = size.height,
          time = timeState.value,
          density = density,
          isDark = isDark,
          config = config,
          surfaceColor = surfaceColor,
          primaryColor = primaryColor,
          primaryContainerColor = primaryContainerColor,
          secondaryColor = secondaryColor,
        )
      } else {
        if (staticCache.width != size.width || staticCache.height != size.height) {
          staticCache.width = size.width
          staticCache.height = size.height
          staticCache.brush =
            shaderProvider?.createBrush(
              width = size.width,
              height = size.height,
              time = 0f,
              density = density,
              isDark = isDark,
              config = config,
              surfaceColor = surfaceColor,
              primaryColor = primaryColor,
              primaryContainerColor = primaryContainerColor,
              secondaryColor = secondaryColor,
            )
        }
        staticCache.brush
      }

    if (shaderBrush != null) {
      drawRect(brush = shaderBrush)
    } else {
      drawHalftoneFallback(
        density = density,
        isDark = isDark,
        config = config,
        surfaceColor = surfaceColor,
        primaryColor = primaryColor,
        primaryContainerColor = primaryContainerColor,
        secondaryColor = secondaryColor,
      )
    }
  }
}

private fun DrawScope.drawHalftoneFallback(
  density: Float,
  isDark: Boolean,
  config: HalftoneConfig,
  surfaceColor: Color,
  primaryColor: Color,
  primaryContainerColor: Color,
  secondaryColor: Color,
) {
  drawRect(color = surfaceColor)

  val width = size.width
  val height = size.height
  if (width <= 0f || height <= 0f) return

  val cellSize = (config.cellDp * density).coerceAtLeast(5f)
  val cos30 = 0.8660254f
  val sin30 = 0.5f
  val maxRadius = cellSize * 0.7071068f

  val minCol = ((-height * sin30) / cellSize).toInt() - 1
  val maxCol = ((width * cos30 + height * sin30) / cellSize).toInt() + 1
  val minRow = ((-width * sin30) / cellSize).toInt() - 1
  val maxRow = ((width * sin30 + height * cos30) / cellSize).toInt() + 1

  val lightMid = lerp(primaryColor, primaryContainerColor, 0.22f)
  val lightLow = lerp(primaryColor, secondaryColor, 0.52f)
  val darkLow = lerp(primaryColor, secondaryColor, 0.55f)

  for (row in minRow..maxRow) {
    for (col in minCol..maxCol) {
      val rx = col * cellSize
      val ry = row * cellSize

      val x = rx * cos30 + ry * sin30
      val y = -rx * sin30 + ry * cos30

      if (x < -cellSize || x > width + cellSize || y < -cellSize || y > height + cellSize) continue

      val uvX = (x / width).coerceIn(0f, 1f)
      val uvY = (y / height).coerceIn(0f, 1f)
      val curveOffset =
        config.waveAmp * sin(uvX * PI.toFloat()) +
          (config.waveAmp * 0.5f) * cos((uvX * 1.4f - uvY) * 4.2f)
      val sweep = uvY * config.slopeY + (1f - uvX) * config.slopeX + curveOffset
      val rawTone = (1f - smoothstep(config.rampStart, config.rampEnd, sweep)).coerceIn(0f, 1f)
      val tone = rawTone.pow(1.06f) * config.peakTone

      if (tone < 0.008f) continue

      val inkColor =
        if (isDark) {
          lerp(
            darkLow,
            lerp(primaryColor, primaryContainerColor, smoothstep(0.62f, 0.96f, tone)),
            smoothstep(0.10f, 0.58f, tone),
          )
        } else {
          lerp(
            lightLow,
            lerp(lightMid, primaryColor, smoothstep(0.45f, 0.92f, tone)),
            smoothstep(0.08f, 0.52f, tone),
          )
        }

      val radius = sqrt(tone) * maxRadius
      drawCircle(
        color = inkColor.copy(alpha = config.inkAlpha),
        radius = radius,
        center = Offset(x, y),
      )
    }
  }
}

private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
  val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
  return t * t * (3f - 2f * t)
}

@Composable
private fun HalftoneFallbackCard(
  label: String,
  config: HalftoneConfig,
  surfaceColor: Color,
  height: Dp,
) {
  val colorScheme = AppTheme.colorScheme
  val isDark = AppTheme.isDark
  val density = LocalDensity.current.density
  val primaryColor = colorScheme.primary
  val primaryContainerColor = colorScheme.primaryContainer
  val secondaryColor = colorScheme.secondary
  val shape = RoundedCornerShape(20.dp)

  Box(
    modifier =
      Modifier.fillMaxWidth()
        .height(height)
        .clip(shape)
        .border(1.dp, colorScheme.outlineVariant, shape)
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      drawHalftoneFallback(
        density = density,
        isDark = isDark,
        config = config,
        surfaceColor = surfaceColor,
        primaryColor = primaryColor,
        primaryContainerColor = primaryContainerColor,
        secondaryColor = secondaryColor,
      )
    }

    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      color = colorScheme.onSurface,
      modifier = Modifier.align(Alignment.BottomStart).padding(16.dp),
    )
  }
}

@Composable
private fun HalftoneFallbackShowcase() {
  val colorScheme = AppTheme.colorScheme
  Column(
    modifier = Modifier.fillMaxSize().background(colorScheme.backdrop).padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    HalftoneFallbackCard(
      label = "Onboarding",
      config = HalftoneConfig.Onboarding,
      surfaceColor = colorScheme.surface,
      height = 340.dp,
    )
    HalftoneFallbackCard(
      label = "PaywallHeader",
      config = HalftoneConfig.PaywallHeader,
      surfaceColor = colorScheme.surface,
      height = 200.dp,
    )
    HalftoneFallbackCard(
      label = "SubscribedCard",
      config = HalftoneConfig.SubscribedCard,
      surfaceColor = colorScheme.surfaceContainerLow,
      height = 140.dp,
    )
    HalftoneFallbackCard(
      label = "UpgradeCard",
      config = HalftoneConfig.UpgradeCard,
      surfaceColor = colorScheme.surfaceContainerLow,
      height = 140.dp,
    )
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=960dp,dpi=420")
@Composable
private fun HalftoneFallbackLightPreview() {
  AppTheme(useDarkTheme = false) { HalftoneFallbackShowcase() }
}

@Preview(locale = "en", device = "spec:width=412dp,height=960dp,dpi=420")
@Composable
private fun HalftoneFallbackDarkPreview() {
  AppTheme(useDarkTheme = true) { HalftoneFallbackShowcase() }
}
