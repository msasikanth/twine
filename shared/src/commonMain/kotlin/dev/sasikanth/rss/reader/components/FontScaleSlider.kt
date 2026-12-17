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

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.resources.icons.FormatSize
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import kotlin.math.roundToInt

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

    Slider(
      modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp),
      value = value,
      valueRange = valueRange,
      steps = steps,
      onValueChange = onValueChange,
      onValueChangeFinished = onValueChangeFinished,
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
