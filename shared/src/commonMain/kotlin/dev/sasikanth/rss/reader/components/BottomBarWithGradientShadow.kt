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

package dev.sasikanth.rss.reader.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.app.FoldablePaneShape
import dev.sasikanth.rss.reader.app.floatingPaneOuterBottomPadding
import dev.sasikanth.rss.reader.app.floatingPaneOuterSystemInsets
import dev.sasikanth.rss.reader.app.foldablePaneSurfaceColor
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.floatingPaneDropShadow
import dev.sasikanth.rss.reader.utils.LocalAmoledSetting

@Composable
internal fun BottomBarWithGradientShadow(
  modifier: Modifier = Modifier,
  floating: Boolean = false,
  content: @Composable () -> Unit,
) {
  val barModifier =
    if (floating) {
      val colorScheme = AppTheme.colorScheme
      val isDarkTheme = AppTheme.isDark
      val useAmoled = LocalAmoledSetting.current
      val hasAmoledBorder = isDarkTheme && useAmoled
      val shadowAlphaProvider = remember(hasAmoledBorder) { { if (hasAmoledBorder) 0f else 1f } }
      modifier
        .fillMaxWidth()
        .windowInsetsPadding(floatingPaneOuterSystemInsets(WindowInsetsSides.Bottom))
        .padding(start = 8.dp, end = 8.dp, bottom = floatingPaneOuterBottomPadding)
        .heightIn(min = 120.dp)
        .floatingPaneDropShadow(
          shape = FoldablePaneShape,
          isDarkTheme = isDarkTheme,
          alphaProvider = shadowAlphaProvider,
        )
        .clip(FoldablePaneShape)
        .drawWithCache {
          val outline = FoldablePaneShape.createOutline(size, layoutDirection, this)
          val strokeWidthPx = 1.dp.toPx()
          onDrawWithContent {
            val containerColor =
              foldablePaneSurfaceColor(
                colorScheme = colorScheme,
                isDarkTheme = isDarkTheme,
                useAmoled = useAmoled,
              )
            drawOutline(outline = outline, color = containerColor)
            drawContent()
            if (hasAmoledBorder) {
              drawOutline(
                outline = outline,
                color = colorScheme.outlineVariant.copy(alpha = 0.45f),
                style = Stroke(width = strokeWidthPx),
              )
            }
          }
        }
        .pointerInput(Unit) {
          // Consume bottom bar taps
        }
    } else {
      val shape = BottomBarShape
      modifier
        .fillMaxWidth()
        .heightIn(min = 120.dp)
        .dropShadow(shape = shape) {
          radius = 4.dp.toPx()
          brush =
            Brush.verticalGradient(
              colorStops = arrayOf(0f to Color.Transparent, 0.8f to Color.Black, 1f to Color.Black)
            )
          offset = Offset(0f, -4.dp.toPx())
        }
        .background(color = AppTheme.colorScheme.backdrop, shape = shape)
        .pointerInput(Unit) {
          // Consume bottom bar taps
        }
        .windowInsetsPadding(WindowInsets.navigationBars)
    }

  Box(modifier = barModifier) { content() }
}

private val BottomBarShape = SmoothRoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
