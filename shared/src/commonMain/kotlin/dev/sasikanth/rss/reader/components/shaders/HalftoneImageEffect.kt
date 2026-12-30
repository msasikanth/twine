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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalEInkMode

@Composable
internal fun rememberEInkHalftoneEffect(): EInkHalftoneEffect {
  val eInkMode = LocalEInkMode.current
  if (!eInkMode.enabled || !eInkMode.halftoneImages) return EInkHalftoneEffect.None

  val density = LocalDensity.current.density
  val isDark = AppTheme.isDark
  val cellPx = E_INK_HALFTONE_CELL_DP * density
  val renderEffect = rememberHalftoneImageRenderEffect(cellPx = cellPx, isDark = isDark)

  return remember(renderEffect) {
    if (renderEffect != null) {
      EInkHalftoneEffect(renderEffect = renderEffect, fallbackColorFilter = null)
    } else {
      EInkHalftoneEffect(renderEffect = null, fallbackColorFilter = EInkMonochromeColorFilter)
    }
  }
}

@Composable
internal expect fun rememberHalftoneImageRenderEffect(cellPx: Float, isDark: Boolean): RenderEffect?

internal fun Modifier.eInkHalftone(
  effect: EInkHalftoneEffect,
  applyFallbackColorFilter: Boolean = false,
): Modifier {
  val renderEffect = effect.renderEffect
  if (renderEffect != null) {
    return this.graphicsLayer { this.renderEffect = renderEffect }
  }
  val fallbackColorFilter = effect.fallbackColorFilter
  if (applyFallbackColorFilter && fallbackColorFilter != null) {
    return this.drawWithContent {
      val paint = Paint().apply { colorFilter = fallbackColorFilter }
      drawContext.canvas.saveLayer(Rect(Offset.Zero, size), paint)
      drawContent()
      drawContext.canvas.restore()
    }
  }
  return this
}

@Immutable
internal data class EInkHalftoneEffect(
  val renderEffect: RenderEffect?,
  val fallbackColorFilter: ColorFilter?,
) {
  companion object {
    val None = EInkHalftoneEffect(renderEffect = null, fallbackColorFilter = null)
  }
}

internal val EInkMonochromeColorFilter: ColorFilter =
  ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

internal const val E_INK_HALFTONE_CELL_DP = 2.4f

internal const val HALFTONE_IMAGE_SHADER_SOURCE =
  """
  uniform shader uContent;
  uniform float uCellPx;
  uniform float uIsDark;

  half4 main(float2 fragCoord) {
    half4 orig = uContent.eval(fragCoord);
    if (orig.a <= 0.001) {
      return half4(0.0);
    }

    const float kCos = 0.70710678;
    const float kSin = 0.70710678;
    float cell = max(uCellPx, 3.0);

    float2 rot = float2(
      fragCoord.x * kCos - fragCoord.y * kSin,
      fragCoord.x * kSin + fragCoord.y * kCos
    );

    float2 cellIdx = floor(rot / cell);
    float2 cellCenterRot = (cellIdx + 0.5) * cell;
    float2 localPos = (rot - cellCenterRot) / cell;

    float2 cellCenterPx = float2(
      cellCenterRot.x * kCos + cellCenterRot.y * kSin,
      -cellCenterRot.x * kSin + cellCenterRot.y * kCos
    );

    half4 centerSample = uContent.eval(cellCenterPx);
    half4 sampleColor = centerSample.a > 0.5 ? centerSample : orig;
    float3 rgb = float3(sampleColor.rgb) / max(float(sampleColor.a), 0.001);

    float luma = dot(rgb, float3(0.2126, 0.7152, 0.0722));
    luma = clamp((luma - 0.5) * 1.15 + 0.5, 0.0, 1.0);

    float coverage = mix(1.0 - luma, luma, uIsDark);
    float dotRadius = sqrt(clamp(coverage, 0.0, 1.0)) * 0.72;
    float dist = length(localPos);

    float aa = max(1.0 / cell, 0.05);
    float dotMask = 1.0 - smoothstep(dotRadius - aa, dotRadius + aa, dist);

    float paper = mix(1.0, 0.0, uIsDark);
    float ink = mix(0.0, 1.0, uIsDark);
    float shade = mix(paper, ink, dotMask);

    return half4(half3(shade) * orig.a, orig.a);
  }
  """
