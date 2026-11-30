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
internal actual fun rememberHalftoneShaderProvider(): HalftoneShaderProvider? {
  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null

  return remember {
    val shader = runCatching { RuntimeShader(HALFTONE_SHADER_SOURCE) }.getOrNull()
    if (shader == null) {
      null
    } else {
      HalftoneShaderProvider {
        width,
        height,
        time,
        density,
        isDark,
        config,
        surfaceColor,
        primaryColor,
        primaryContainerColor,
        secondaryColor ->
        if (width <= 0f || height <= 0f) return@HalftoneShaderProvider null
        runCatching {
            shader.setFloatUniform("uResolution", width, height)
            shader.setFloatUniform("uTime", time)
            shader.setFloatUniform("uDensity", density)
            shader.setFloatUniform("uIsDark", if (isDark) 1f else 0f)
            shader.setFloatUniform("uCellDp", config.cellDp)
            shader.setFloatUniform("uRampStart", config.rampStart)
            shader.setFloatUniform("uRampEnd", config.rampEnd)
            shader.setFloatUniform("uPeakTone", config.peakTone)
            shader.setFloatUniform("uSlopeX", config.slopeX)
            shader.setFloatUniform("uSlopeY", config.slopeY)
            shader.setFloatUniform("uWaveAmp", config.waveAmp)
            shader.setFloatUniform("uInkAlpha", config.inkAlpha)
            shader.setFloatUniform(
              "uSurfaceColor",
              surfaceColor.red,
              surfaceColor.green,
              surfaceColor.blue,
              surfaceColor.alpha,
            )
            shader.setFloatUniform(
              "uPrimaryColor",
              primaryColor.red,
              primaryColor.green,
              primaryColor.blue,
              primaryColor.alpha,
            )
            shader.setFloatUniform(
              "uPrimaryContainerColor",
              primaryContainerColor.red,
              primaryContainerColor.green,
              primaryContainerColor.blue,
              primaryContainerColor.alpha,
            )
            shader.setFloatUniform(
              "uSecondaryColor",
              secondaryColor.red,
              secondaryColor.green,
              secondaryColor.blue,
              secondaryColor.alpha,
            )
            ShaderBrush(shader)
          }
          .getOrNull()
      }
    }
  }
}
