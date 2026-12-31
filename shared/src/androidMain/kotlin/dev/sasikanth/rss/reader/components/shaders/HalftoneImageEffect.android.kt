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

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect

internal actual val isHalftoneImageShaderSupported: Boolean
  get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

@Composable
internal actual fun rememberHalftoneImageRenderEffect(
  cellPx: Float,
  isDark: Boolean,
  isColorPrint: Boolean,
): RenderEffect? {
  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
  return remember(cellPx, isDark, isColorPrint) {
    HalftoneImageRenderEffectCache.getOrCreate(
      cellPx = cellPx,
      isDark = isDark,
      isColorPrint = isColorPrint,
    )
  }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private object HalftoneImageRenderEffectCache {
  private data class Entry(
    val cellPx: Float,
    val isDark: Boolean,
    val isColorPrint: Boolean,
    val effect: RenderEffect?,
  )

  @Volatile private var cached: Entry? = null

  fun getOrCreate(cellPx: Float, isDark: Boolean, isColorPrint: Boolean): RenderEffect? {
    val current = cached
    if (
      current != null &&
        current.cellPx == cellPx &&
        current.isDark == isDark &&
        current.isColorPrint == isColorPrint
    ) {
      return current.effect
    }
    val effect =
      runCatching {
          val shader = RuntimeShader(HALFTONE_IMAGE_SHADER_SOURCE)
          shader.setFloatUniform("uCellPx", cellPx)
          shader.setFloatUniform("uIsDark", if (isDark) 1f else 0f)
          shader.setFloatUniform("uColorMode", if (isColorPrint) 1f else 0f)
          AndroidRenderEffect.createRuntimeShaderEffect(shader, "uContent").asComposeRenderEffect()
        }
        .getOrNull()
    cached = Entry(cellPx = cellPx, isDark = isDark, isColorPrint = isColorPrint, effect = effect)
    return effect
  }
}
