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

package dev.sasikanth.rss.reader.feeds.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.buildSmoothRectPath
import dev.sasikanth.rss.reader.utils.LocalAmoledSetting

@Composable
internal fun DashedDropPlaceholder(
  modifier: Modifier = Modifier,
  cornerRadius: Dp = 16.dp,
  isHighlighted: Boolean = false,
  alpha: () -> Float = { 1f },
  content: @Composable BoxScope.() -> Unit = {},
) {
  val colorScheme = AppTheme.colorScheme
  val isDark = AppTheme.isDark
  val isAmoled = isDark && LocalAmoledSetting.current
  val targetColors =
    resolveDashedPlaceholderColors(
      settledOnSurface = colorScheme.settledOnSurface,
      outline = colorScheme.outline,
      outlineVariant = colorScheme.outlineVariant,
      isDark = isDark,
      isAmoled = isAmoled,
      isHighlighted = isHighlighted,
    )
  val animatedContainerColor by animateColorAsState(targetValue = targetColors.containerColor)
  val animatedBorderColor by animateColorAsState(targetValue = targetColors.borderColor)

  Box(
    modifier =
      modifier.drawWithCache {
        val strokeWidth = DashedPlaceholderStrokeWidth.toPx()
        val halfStroke = strokeWidth / 2f
        val dashPathEffect =
          PathEffect.dashPathEffect(
            floatArrayOf(DashedPlaceholderDashLength.toPx(), DashedPlaceholderGapLength.toPx()),
            0f,
          )
        val borderStroke =
          Stroke(width = strokeWidth, cap = StrokeCap.Round, pathEffect = dashPathEffect)
        val path =
          buildSmoothRectPath(size = size, radiusPx = cornerRadius.toPx(), inset = halfStroke)
        onDrawBehind {
          val currentAlpha = alpha().coerceIn(0f, 1f)
          if (currentAlpha > 0f) {
            drawPath(
              path = path,
              color =
                animatedContainerColor.copy(alpha = animatedContainerColor.alpha * currentAlpha),
            )
            drawPath(
              path = path,
              color = animatedBorderColor.copy(alpha = animatedBorderColor.alpha * currentAlpha),
              style = borderStroke,
            )
          }
        }
      },
    contentAlignment = Alignment.Center,
    content = content,
  )
}

@Immutable
internal data class DashedPlaceholderColors(val containerColor: Color, val borderColor: Color)

internal fun resolveDashedPlaceholderColors(
  settledOnSurface: Color,
  outline: Color,
  outlineVariant: Color,
  isDark: Boolean,
  isAmoled: Boolean,
  isHighlighted: Boolean,
): DashedPlaceholderColors {
  val containerColor =
    when {
      isHighlighted -> settledOnSurface.copy(alpha = HighlightedContainerAlpha)
      !isDark -> settledOnSurface.copy(alpha = LightContainerAlpha)
      isAmoled -> settledOnSurface.copy(alpha = AmoledContainerAlpha)
      else -> Color.Black.copy(alpha = DarkContainerAlpha)
    }
  val borderColor = if (isHighlighted) outline else outlineVariant
  return DashedPlaceholderColors(containerColor = containerColor, borderColor = borderColor)
}

private val DashedPlaceholderStrokeWidth = 1.5.dp
private val DashedPlaceholderDashLength = 8.dp
private val DashedPlaceholderGapLength = 6.dp
private const val LightContainerAlpha = 0.05f
private const val AmoledContainerAlpha = 0.05f
private const val DarkContainerAlpha = 0.28f
private const val HighlightedContainerAlpha = 0.12f

@Preview
@Composable
private fun DashedDropPlaceholderLightPreview() {
  AppTheme(useDarkTheme = false) {
    Box(modifier = Modifier.background(AppTheme.colorScheme.backdrop).padding(16.dp)) {
      DashedDropPlaceholder(modifier = Modifier.fillMaxWidth().height(56.dp))
    }
  }
}

@Preview
@Composable
private fun DashedDropPlaceholderDarkPreview() {
  AppTheme(useDarkTheme = true) {
    Box(modifier = Modifier.background(AppTheme.colorScheme.backdrop).padding(16.dp)) {
      DashedDropPlaceholder(modifier = Modifier.fillMaxWidth().height(56.dp))
    }
  }
}

@Preview
@Composable
private fun DashedDropPlaceholderAmoledPreview() {
  CompositionLocalProvider(LocalAmoledSetting provides true) {
    AppTheme(useDarkTheme = true) {
      Box(modifier = Modifier.background(AppTheme.colorScheme.backdrop).padding(16.dp)) {
        DashedDropPlaceholder(modifier = Modifier.fillMaxWidth().height(56.dp))
      }
    }
  }
}

@Preview
@Composable
private fun DashedDropPlaceholderHighlightedPreview() {
  AppTheme(useDarkTheme = true) {
    val colorScheme = AppTheme.colorScheme
    Box(modifier = Modifier.background(colorScheme.backdrop).padding(16.dp)) {
      DashedDropPlaceholder(
        isHighlighted = true,
        modifier = Modifier.fillMaxWidth().height(80.dp),
      ) {
        Text(
          text = "Drop to pin",
          style = MaterialTheme.typography.labelLarge,
          color = { colorScheme.onSurface },
        )
      }
    }
  }
}
