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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Slider as MaterialSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.ui.AppColorScheme
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.aquaColorScheme
import dev.sasikanth.rss.reader.ui.parchmentColorScheme
import dev.sasikanth.rss.reader.ui.solarizedColorScheme

@Composable
internal fun Slider(
  value: Float,
  onValueChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
  steps: Int = 0,
  onValueChangeFinished: (() -> Unit)? = null,
) {
  val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)
  val colorScheme = AppTheme.colorScheme
  val isEInkMode = LocalEInkMode.current.enabled
  val sliderColors =
    SliderDefaults.colors(
      activeTrackColor = colorScheme.primary,
      activeTickColor =
        if (isEInkMode) Color.Transparent else colorScheme.onPrimary.copy(alpha = 0.55f),
      inactiveTrackColor = colorScheme.surfaceContainerHigh,
      inactiveTickColor =
        if (isEInkMode) Color.Transparent else colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
      disabledActiveTrackColor = colorScheme.primary.copy(alpha = 0.38f),
      disabledActiveTickColor =
        if (isEInkMode) Color.Transparent else colorScheme.onPrimary.copy(alpha = 0.24f),
      disabledInactiveTrackColor = colorScheme.surfaceContainerHigh.copy(alpha = 0.38f),
      disabledInactiveTickColor =
        if (isEInkMode) Color.Transparent else colorScheme.onSurfaceVariant.copy(alpha = 0.24f),
    )
  val sliderState = rememberSliderState(value = value, steps = steps, trackRange = valueRange)
  sliderState.value = value

  MaterialSlider(
    modifier = modifier,
    state = sliderState,
    enabled = enabled,
    onValueChange = onValueChange,
    onValueChangeFinished = { currentOnValueChangeFinished?.invoke() },
    thumb = { SliderThumb(enabled = enabled) },
    track = {
      SliderDefaults.Track(
        sliderState = it,
        enabled = enabled,
        thumbTrackGapSize = 0.dp,
        colors = sliderColors,
      )
    },
  )
}

@Composable
internal fun SliderThumb(modifier: Modifier = Modifier, enabled: Boolean = true) {
  val colorScheme = AppTheme.colorScheme
  val isDark = AppTheme.isDark
  val isEInkMode = LocalEInkMode.current.enabled
  val containerColor = if (enabled) colorScheme.onPrimary else colorScheme.surfaceContainerHighest
  val innerDotColor =
    if (enabled) colorScheme.primary else colorScheme.onSurface.copy(alpha = 0.38f)
  val shadowAlpha = if (enabled && !isEInkMode) 1f else 0f
  val outerDropShadowColor =
    if (isDark) {
      Color.Black.copy(alpha = 0.45f * shadowAlpha)
    } else {
      colorScheme.onSurface.copy(alpha = 0.16f * shadowAlpha)
    }
  val borderColor =
    when {
      !enabled -> colorScheme.outlineVariant
      isEInkMode -> colorScheme.outline
      isDark -> colorScheme.primary.copy(alpha = 0.45f)
      else -> colorScheme.secondary.copy(alpha = 0.4f)
    }

  Box(
    modifier =
      modifier
        .requiredSize(SliderThumbSize)
        .drawWithCache {
          val radiusPx = size.minDimension / 2f + 3.dp.toPx()
          val centerOffset = Offset(size.width / 2f, size.height / 2f + 1.dp.toPx())
          val shadowBrush =
            Brush.radialGradient(
              colorStops =
                arrayOf(
                  0f to outerDropShadowColor,
                  0.75f to outerDropShadowColor,
                  1f to Color.Transparent,
                ),
              center = centerOffset,
              radius = radiusPx,
            )
          onDrawBehind {
            if (shadowAlpha > 0f) {
              drawCircle(brush = shadowBrush, radius = radiusPx, center = centerOffset)
            }
          }
        }
        .background(color = containerColor, shape = SliderThumbShape)
        .border(width = 1.dp, color = borderColor, shape = SliderThumbShape),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier.requiredSize(SliderThumbInnerDotSize)
          .background(color = innerDotColor, shape = SliderThumbShape)
    )
  }
}

@Composable
private fun SliderThemePreviewContent(useDarkTheme: Boolean) {
  Column(modifier = Modifier.fillMaxWidth()) {
    SliderPreviewBlock(useDarkTheme = useDarkTheme, overriddenColorScheme = null)
    SliderPreviewBlock(
      useDarkTheme = useDarkTheme,
      overriddenColorScheme = aquaColorScheme(isDark = useDarkTheme),
    )
    SliderPreviewBlock(
      useDarkTheme = useDarkTheme,
      overriddenColorScheme = solarizedColorScheme(isDark = useDarkTheme),
    )
    SliderPreviewBlock(
      useDarkTheme = useDarkTheme,
      overriddenColorScheme = parchmentColorScheme(isDark = useDarkTheme),
      useBottomSheetBackground = useDarkTheme,
    )
  }
}

@Composable
private fun SliderPreviewBlock(
  useDarkTheme: Boolean,
  overriddenColorScheme: AppColorScheme?,
  useBottomSheetBackground: Boolean = false,
) {
  AppTheme(useDarkTheme = useDarkTheme, overriddenColorScheme = overriddenColorScheme) {
    val backgroundColor =
      if (useBottomSheetBackground) AppTheme.colorScheme.bottomSheet
      else AppTheme.colorScheme.backdrop
    Column(
      modifier = Modifier.fillMaxWidth().background(backgroundColor).padding(vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      FontScaleSlider(value = 0.9f, valueRange = 0.8f..1.3f, steps = 4, onValueChange = {})
      Slider(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        value = 0.5f,
        onValueChange = {},
      )
    }
  }
}

private val SliderThumbShape = CircleShape
private val SliderThumbSize = 24.dp
private val SliderThumbInnerDotSize = 14.dp

@Preview(locale = "en", device = "spec:width=412dp,height=520dp,dpi=420")
@Composable
private fun SliderLightPreview() {
  SliderThemePreviewContent(useDarkTheme = false)
}

@Preview(locale = "en", device = "spec:width=412dp,height=520dp,dpi=420")
@Composable
private fun SliderDarkPreview() {
  SliderThemePreviewContent(useDarkTheme = true)
}
