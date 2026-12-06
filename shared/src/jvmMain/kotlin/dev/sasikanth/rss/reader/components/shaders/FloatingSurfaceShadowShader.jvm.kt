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

private val floatingSurfaceShadowEffect: RuntimeEffect? by lazy {
  runCatching { RuntimeEffect.makeForShader(FLOATING_SURFACE_SHADOW_SHADER_SOURCE) }.getOrNull()
}

@Composable
internal actual fun rememberFloatingSurfaceShadowProvider(): FloatingSurfaceShadowProvider? {
  return remember {
    val effect = floatingSurfaceShadowEffect ?: return@remember null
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
          val builder = RuntimeShaderBuilder(effect)
          builder.uniform("uRectMin", rectMinX, rectMinY)
          builder.uniform("uRectMax", rectMaxX, rectMaxY)
          builder.uniform("uCornerRadius", cornerRadius)
          builder.uniform("uOffset1", offset1X, offset1Y)
          builder.uniform("uSigma1", sigma1)
          builder.uniform("uAlpha1", alpha1)
          builder.uniform("uOffset2", offset2X, offset2Y)
          builder.uniform("uSigma2", sigma2)
          builder.uniform("uAlpha2", alpha2)
          ShaderBrush(builder.makeShader().asComposeShader())
        }
        .getOrNull()
    }
  }
}
