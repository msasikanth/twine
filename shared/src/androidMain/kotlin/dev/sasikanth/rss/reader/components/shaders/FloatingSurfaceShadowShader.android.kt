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

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ShaderBrush

@Composable
internal actual fun rememberFloatingSurfaceShadowProvider(): FloatingSurfaceShadowProvider? {
  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null

  return remember {
    val shader = runCatching { RuntimeShader(FLOATING_SURFACE_SHADOW_SHADER_SOURCE) }.getOrNull()
    if (shader == null) {
      null
    } else {
      FloatingSurfaceShadowProvider {
        rectMinX,
        rectMinY,
        rectMaxX,
        rectMaxY,
        cornerRadius,
        offset1X,
        offset1Y,
        sigma1,
        alpha1,
        offset2X,
        offset2Y,
        sigma2,
        alpha2 ->
        runCatching {
            shader.setFloatUniform("uRectMin", rectMinX, rectMinY)
            shader.setFloatUniform("uRectMax", rectMaxX, rectMaxY)
            shader.setFloatUniform("uCornerRadius", cornerRadius)
            shader.setFloatUniform("uOffset1", offset1X, offset1Y)
            shader.setFloatUniform("uSigma1", sigma1)
            shader.setFloatUniform("uAlpha1", alpha1)
            shader.setFloatUniform("uOffset2", offset2X, offset2Y)
            shader.setFloatUniform("uSigma2", sigma2)
            shader.setFloatUniform("uAlpha2", alpha2)
            ShaderBrush(shader)
          }
          .getOrNull()
      }
    }
  }
}
