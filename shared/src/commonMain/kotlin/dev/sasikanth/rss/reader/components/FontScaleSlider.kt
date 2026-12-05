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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.resources.icons.FormatSize
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import kotlin.math.roundToInt

private val FontScaleThumbShape = RoundedCornerShape(50)

@Composable
internal fun FontScaleSlider(
  value: Float,
  valueRange: ClosedFloatingPointRange<Float>,
  steps: Int,
  onValueChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
  onValueChangeFinished: (() -> Unit)? = null,
  horizontalPadding: Dp = 24.dp,
) {
  val currentOnValueChangeFinished by rememberUpdatedState(onValueChangeFinished)

  Row(
    modifier = modifier.fillMaxWidth().padding(horizontal = horizontalPadding),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      modifier = Modifier.requiredSize(20.dp),
      imageVector = TwineIcons.FormatSize,
      contentDescription = null,
      tint = AppTheme.colorScheme.onSurface,
    )

    val sliderColors =
      SliderDefaults.colors(
        activeTrackColor = AppTheme.colorScheme.primary,
        inactiveTickColor = AppTheme.colorScheme.inverseSurface,
        inactiveTrackColor = AppTheme.colorScheme.surfaceContainerHigh,
      )
    val sliderState = rememberSliderState(value = value, steps = steps, trackRange = valueRange)
    sliderState.value = value

    Slider(
      modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp),
      state = sliderState,
      onValueChange = onValueChange,
      onValueChangeFinished = { currentOnValueChangeFinished?.invoke() },
      thumb = {
        Box(
          modifier =
            Modifier.requiredSize(24.dp)
              .shadow(elevation = 2.dp, shape = FontScaleThumbShape)
              .background(AppTheme.colorScheme.inverseSurface, FontScaleThumbShape)
              .border(1.dp, AppTheme.colorScheme.secondary, FontScaleThumbShape)
        )
      },
      track = {
        SliderDefaults.Track(sliderState = it, thumbTrackGapSize = 0.dp, colors = sliderColors)
      },
    )

    Text(
      modifier = Modifier.requiredWidthIn(min = 40.dp),
      text = "${(value * 100).roundToInt()}%",
      maxLines = 1,
      textAlign = TextAlign.End,
      style = MaterialTheme.typography.labelLarge,
      color = AppTheme.colorScheme.onSurfaceVariant,
    )
  }
}
