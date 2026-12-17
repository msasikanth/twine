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
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeShader
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

@Composable
internal actual fun rememberHalftoneShaderProvider(): HalftoneShaderProvider? {
  return remember {
    val effect = runCatching { RuntimeEffect.makeForShader(HALFTONE_SHADER_SOURCE) }.getOrNull()
    if (effect == null) {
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
            val builder = RuntimeShaderBuilder(effect)
            builder.uniform("uResolution", width, height)
            builder.uniform("uTime", time)
            builder.uniform("uDensity", density)
            builder.uniform("uIsDark", if (isDark) 1f else 0f)
            builder.uniform("uCellDp", config.cellDp)
            builder.uniform("uRampStart", config.rampStart)
            builder.uniform("uRampEnd", config.rampEnd)
            builder.uniform("uPeakTone", config.peakTone)
            builder.uniform("uSlopeX", config.slopeX)
            builder.uniform("uSlopeY", config.slopeY)
            builder.uniform("uWaveAmp", config.waveAmp)
            builder.uniform("uInkAlpha", config.inkAlpha)
            builder.uniform(
              "uSurfaceColor",
              surfaceColor.red,
              surfaceColor.green,
              surfaceColor.blue,
              surfaceColor.alpha,
            )
            builder.uniform(
              "uPrimaryColor",
              primaryColor.red,
              primaryColor.green,
              primaryColor.blue,
              primaryColor.alpha,
            )
            builder.uniform(
              "uPrimaryContainerColor",
              primaryContainerColor.red,
              primaryContainerColor.green,
              primaryContainerColor.blue,
              primaryContainerColor.alpha,
            )
            builder.uniform(
              "uSecondaryColor",
              secondaryColor.red,
              secondaryColor.green,
              secondaryColor.blue,
              secondaryColor.alpha,
            )
            ShaderBrush(builder.makeShader().asComposeShader())
          }
          .getOrNull()
      }
    }
  }
}
