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
import dev.sasikanth.rss.reader.data.repository.EInkHalftoneStyle
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalEInkMode

@Composable
internal fun rememberEInkHalftoneEffect(): EInkHalftoneEffect {
  val eInkMode = LocalEInkMode.current
  val style = eInkMode.halftoneStyle
  if (!eInkMode.enabled || style == EInkHalftoneStyle.Off) return EInkHalftoneEffect.None

  val density = LocalDensity.current.density
  val isDark = AppTheme.isDark
  val isColorPrint = style == EInkHalftoneStyle.ColorPrint
  val cellDp = if (isColorPrint) E_INK_HALFTONE_COLOR_CELL_DP else E_INK_HALFTONE_MONO_CELL_DP
  val cellPx = cellDp * density
  val renderEffect =
    rememberHalftoneImageRenderEffect(cellPx = cellPx, isDark = isDark, isColorPrint = isColorPrint)

  return remember(renderEffect, isColorPrint) {
    if (renderEffect != null) {
      EInkHalftoneEffect(renderEffect = renderEffect, fallbackColorFilter = null)
    } else {
      val fallback = if (isColorPrint) EInkVintageColorFilter else EInkMonochromeColorFilter
      EInkHalftoneEffect(renderEffect = null, fallbackColorFilter = fallback)
    }
  }
}

@Composable
internal expect fun rememberHalftoneImageRenderEffect(
  cellPx: Float,
  isDark: Boolean,
  isColorPrint: Boolean,
): RenderEffect?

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

private val EInkVintageColorFilter: ColorFilter =
  ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.75f) })

internal const val E_INK_HALFTONE_MONO_CELL_DP = 2.4f
internal const val E_INK_HALFTONE_COLOR_CELL_DP = 2.8f

internal const val HALFTONE_IMAGE_SHADER_SOURCE =
  """
  uniform shader uContent;
  uniform float uCellPx;
  uniform float uIsDark;
  uniform float uColorMode;

  float4 samplePlate(float2 fragCoord, float cosA, float sinA, float cell, half4 orig) {
    float2 rot = float2(
      fragCoord.x * cosA - fragCoord.y * sinA,
      fragCoord.x * sinA + fragCoord.y * cosA
    );
    float2 cellCenterRot = (floor(rot / cell) + 0.5) * cell;
    float2 localPos = (rot - cellCenterRot) / cell;
    float2 cellCenterPx = float2(
      cellCenterRot.x * cosA + cellCenterRot.y * sinA,
      -cellCenterRot.x * sinA + cellCenterRot.y * cosA
    );
    half4 s = uContent.eval(cellCenterPx);
    half4 c = s.a > 0.5 ? s : orig;
    float3 rgb = clamp(float3(c.rgb) / max(float(c.a), 0.001), 0.0, 1.0);
    return float4(rgb, length(localPos));
  }

  float dotMask(float coverage, float dist, float maxRadius, float aa) {
    float r = sqrt(clamp(coverage, 0.0, 1.0)) * maxRadius;
    return 1.0 - smoothstep(r - aa, r + aa, dist);
  }

  half4 main(float2 fragCoord) {
    half4 orig = uContent.eval(fragCoord);
    if (orig.a <= 0.001) {
      return half4(0.0);
    }

    float cell = max(uCellPx, 3.0);
    float aa = max(1.0 / cell, 0.05);

    if (uColorMode < 0.5) {
      float4 p = samplePlate(fragCoord, 0.70710678, 0.70710678, cell, orig);
      float luma = dot(p.rgb, float3(0.2126, 0.7152, 0.0722));
      luma = clamp((luma - 0.5) * 1.15 + 0.5, 0.0, 1.0);

      float coverage = mix(1.0 - luma, luma, uIsDark);
      float mask = dotMask(coverage, p.w, 0.72, aa);

      float paper = mix(1.0, 0.0, uIsDark);
      float ink = mix(0.0, 1.0, uIsDark);
      float shade = mix(paper, ink, mask);
      return half4(half3(shade) * orig.a, orig.a);
    }

    float4 pC = samplePlate(fragCoord, 0.9659258, 0.2588190, cell, orig);
    float4 pM = samplePlate(fragCoord, 0.2588190, 0.9659258, cell, orig);
    float4 pK = samplePlate(fragCoord, 0.7071068, 0.7071068, cell, orig);

    if (uIsDark < 0.5) {
      float4 pY = samplePlate(fragCoord, 1.0, 0.0, cell, orig);

      float kRawC = 1.0 - max(pC.r, max(pC.g, pC.b));
      float kInkC = smoothstep(0.18, 0.96, kRawC);
      float cCov = clamp((1.0 - pC.r - kInkC) / max(1.0 - kInkC, 0.001), 0.0, 1.0);

      float kRawM = 1.0 - max(pM.r, max(pM.g, pM.b));
      float kInkM = smoothstep(0.18, 0.96, kRawM);
      float mCov = clamp((1.0 - pM.g - kInkM) / max(1.0 - kInkM, 0.001), 0.0, 1.0);

      float kRawY = 1.0 - max(pY.r, max(pY.g, pY.b));
      float kInkY = smoothstep(0.18, 0.96, kRawY);
      float yCov = clamp((1.0 - pY.b - kInkY) / max(1.0 - kInkY, 0.001), 0.0, 1.0);

      float kRaw = 1.0 - max(pK.r, max(pK.g, pK.b));
      float kCov = smoothstep(0.18, 0.96, kRaw);

      float cDot = dotMask(cCov, pC.w, 0.68, aa);
      float mDot = dotMask(mCov, pM.w, 0.68, aa);
      float yDot = dotMask(yCov, pY.w, 0.68, aa);
      float kDot = dotMask(kCov, pK.w, 0.72, aa);

      float3 col = float3(1.0);
      col *= mix(float3(1.0), float3(0.08, 0.66, 0.86), cDot);
      col *= mix(float3(1.0), float3(0.86, 0.16, 0.48), mDot);
      col *= mix(float3(1.0), float3(0.96, 0.84, 0.12), yDot);
      col *= mix(float3(1.0), float3(0.06, 0.06, 0.07), kDot);

      return half4(half3(col) * orig.a, orig.a);
    } else {
      float lC = dot(pC.rgb, float3(0.2126, 0.7152, 0.0722));
      float lM = dot(pM.rgb, float3(0.2126, 0.7152, 0.0722));
      float lK = dot(pK.rgb, float3(0.2126, 0.7152, 0.0722));

      float rCov = mix(lC, pC.r, 0.84);
      float gCov = mix(lM, pM.g, 0.84);
      float bCov = mix(lK, pK.b, 0.84);

      float rDot = dotMask(rCov, pC.w, 0.70, aa);
      float gDot = dotMask(gCov, pM.w, 0.70, aa);
      float bDot = dotMask(bCov, pK.w, 0.70, aa);

      float3 col = float3(rDot * 0.94, gDot * 0.92, bDot * 0.90);
      return half4(half3(col) * orig.a, orig.a);
    }
  }
  """
