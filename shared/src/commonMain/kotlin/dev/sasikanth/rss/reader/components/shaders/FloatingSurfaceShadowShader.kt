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

import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Brush

internal const val FLOATING_SURFACE_SHADOW_SHADER_SOURCE =
  """
  uniform float2 uRectMin;
  uniform float2 uRectMax;
  uniform float uCornerRadius;
  uniform float2 uOffset1;
  uniform float uSigma1;
  uniform float uAlpha1;
  uniform float2 uOffset2;
  uniform float uSigma2;
  uniform float uAlpha2;

  float2 erfApprox(float2 x) {
    float2 s = sign(x);
    float2 a = abs(x);
    x = 1.0 + (0.278393 + (0.230389 + 0.078108 * (a * a)) * a) * a;
    x *= x;
    return s - s / (x * x);
  }

  float boxShadowX(float x, float y, float sigma, float corner, float2 halfSize) {
    float delta = min(halfSize.y - corner - abs(y), 0.0);
    float curved = halfSize.x - corner + sqrt(max(0.0, corner * corner - delta * delta));
    float2 integral = 0.5 + 0.5 * erfApprox((x + float2(-curved, curved)) * (0.70710678 / sigma));
    return integral.y - integral.x;
  }

  float roundedBoxShadow(float2 lower, float2 upper, float2 point, float sigma, float corner) {
    float2 center = (lower + upper) * 0.5;
    float2 halfSize = (upper - lower) * 0.5;
    float2 p = point - center;
    float low = p.y - halfSize.y;
    float high = p.y + halfSize.y;
    float start = clamp(-3.0 * sigma, low, high);
    float end = clamp(3.0 * sigma, low, high);
    float step = (end - start) / 6.0;
    if (step <= 0.0001) return 0.0;
    float y = start + step * 0.5;
    float value = 0.0;
    float invTwoSigmaSq = -0.5 / (sigma * sigma);
    float norm = 0.39894228 / sigma;
    for (int i = 0; i < 6; i++) {
      float wy = exp(y * y * invTwoSigmaSq) * norm;
      value += boxShadowX(p.x, p.y - y, sigma, corner, halfSize) * wy * step;
      y += step;
    }
    return clamp(value, 0.0, 1.0);
  }

  half4 main(float2 fragCoord) {
    float s1 = (uAlpha1 > 0.001 && uSigma1 > 0.1)
      ? roundedBoxShadow(uRectMin, uRectMax, fragCoord - uOffset1, uSigma1, uCornerRadius) * uAlpha1
      : 0.0;
    float s2 = (uAlpha2 > 0.001 && uSigma2 > 0.1)
      ? roundedBoxShadow(uRectMin, uRectMax, fragCoord - uOffset2, uSigma2, uCornerRadius) * uAlpha2
      : 0.0;
    float a = clamp(s1 + s2 - s1 * s2, 0.0, 1.0);
    return half4(0.0, 0.0, 0.0, half(a));
  }
  """

internal fun interface FloatingSurfaceShadowProvider {
  fun createBrush(
    rectMinX: Float,
    rectMinY: Float,
    rectMaxX: Float,
    rectMaxY: Float,
    cornerRadius: Float,
    offset1X: Float,
    offset1Y: Float,
    sigma1: Float,
    alpha1: Float,
    offset2X: Float,
    offset2Y: Float,
    sigma2: Float,
    alpha2: Float,
  ): Brush?
}

internal expect fun isFloatingSurfaceShadowSupported(): Boolean

internal expect fun createFloatingSurfaceShadowProvider(): FloatingSurfaceShadowProvider?
