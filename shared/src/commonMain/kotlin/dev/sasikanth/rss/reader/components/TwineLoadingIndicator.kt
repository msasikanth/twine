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

import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.eInkLoading

@Composable
internal fun TwineLoadingIndicator(
  modifier: Modifier = Modifier,
  color: Color = AppTheme.colorScheme.primary,
  strokeWidth: Dp = 4.dp,
  size: Dp? = null,
  label: String? = null,
) {
  if (LocalEInkMode.current.enabled) {
    Text(
      text = label ?: stringResource(Res.string.eInkLoading),
      style = MaterialTheme.typography.labelMedium,
      color = AppTheme.colorScheme.onSurfaceVariant,
      modifier = modifier,
    )
  } else {
    val indicatorModifier = if (size != null) modifier.size(size) else modifier
    CircularProgressIndicator(
      modifier = indicatorModifier,
      color = color,
      strokeWidth = strokeWidth,
    )
  }
}

@Composable
internal fun TwineLinearLoadingIndicator(
  modifier: Modifier = Modifier,
  color: Color = AppTheme.colorScheme.primary,
  trackColor: Color = AppTheme.colorScheme.surfaceContainerLow,
  label: String? = null,
) {
  if (LocalEInkMode.current.enabled) {
    TwineLoadingIndicator(modifier = modifier, label = label)
  } else {
    LinearProgressIndicator(modifier = modifier, color = color, trackColor = trackColor)
  }
}
