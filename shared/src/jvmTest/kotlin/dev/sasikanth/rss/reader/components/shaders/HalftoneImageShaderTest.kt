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

import kotlin.test.Test
import kotlin.test.assertNotNull
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

class HalftoneImageShaderTest {

  @Test
  fun halftoneImageShaderCompilesForMonochromeAndColorPrint() {
    val effect = RuntimeEffect.makeForShader(HALFTONE_IMAGE_SHADER_SOURCE)

    for (isDark in listOf(0f, 1f)) {
      for (colorMode in listOf(0f, 1f)) {
        val builder = RuntimeShaderBuilder(effect)
        builder.uniform("uCellPx", 7.2f)
        builder.uniform("uIsDark", isDark)
        builder.uniform("uColorMode", colorMode)
        val filter =
          ImageFilter.makeRuntimeShader(
            runtimeShaderBuilder = builder,
            shaderName = "uContent",
            input = null,
          )
        assertNotNull(filter)
      }
    }
  }
}
