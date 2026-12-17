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

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.ui.AppTheme
import kotlin.math.abs

@Composable
fun ToggleableButtonGroup(
  items: List<ToggleableButtonItem>,
  onItemSelected: (ToggleableButtonItem) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val containerHeight = 48.dp
  val horizontalPadding = 4.dp
  val itemSpacing = 1.dp

  Box(
    modifier =
      Modifier.then(modifier)
        .requiredHeightIn(min = containerHeight)
        .border(width = 1.dp, color = AppTheme.colorScheme.outline, shape = CircleShape)
  ) {
    val backgroundColor = AppTheme.colorScheme.inverseSurface
    val selectedIndex = items.indexOfFirst { it.isSelected }.coerceAtLeast(0)
    val selectedItemIndex = remember { Animatable(selectedIndex.toFloat()) }

    LaunchedEffect(selectedIndex) { selectedItemIndex.animateTo(selectedIndex.toFloat()) }

    Row(
      modifier =
        Modifier.padding(horizontal = horizontalPadding).drawBehind {
          val itemSpacingPx = itemSpacing.toPx()
          val itemCount = items.size
          val itemWidth = (size.width - (itemSpacingPx * (itemCount - 1))) / itemCount

          val indicatorInsetPx = 4.dp.toPx()
          val indicatorHeightPx = (size.height - indicatorInsetPx * 2).coerceAtLeast(0f)
          val yOffset = indicatorInsetPx

          drawRoundRect(
            color = backgroundColor,
            topLeft =
              Offset(x = (itemWidth + itemSpacingPx) * selectedItemIndex.value, y = yOffset),
            size = Size(width = itemWidth, height = indicatorHeightPx),
            cornerRadius = CornerRadius(size.height / 2),
          )
        },
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(itemSpacing),
    ) {
      items.forEachIndexed { index, item ->
        val isSelected = item.isSelected
        val isFirst = index == 0
        val isPreviousSelected = if (index > 0) items[index - 1].isSelected else false

        val distance = abs(selectedItemIndex.value - index)
        val selectionFraction = (1f - distance).coerceIn(0f, 1f)
        val contentColor =
          lerp(
            start = AppTheme.colorScheme.onSurfaceVariant,
            stop = AppTheme.colorScheme.inverseOnSurface,
            fraction = selectionFraction,
          )

        ToggleableButton(
          modifier = Modifier.weight(1f),
          item = item,
          contentColor = contentColor,
          showDivider = !isFirst && !isSelected && !isPreviousSelected,
          enabled = enabled,
          onClick = { onItemSelected(item) },
        )
      }
    }
  }
}

@Composable
private fun ToggleableButton(
  item: ToggleableButtonItem,
  contentColor: Color,
  showDivider: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
    if (showDivider) {
      VerticalDivider(
        modifier = Modifier.height(20.dp),
        color = AppTheme.colorScheme.outlineVariant,
      )
    }

    Surface(
      modifier = Modifier.fillMaxWidth().requiredHeightIn(min = 40.dp),
      shape = CircleShape,
      color = Color.Transparent,
      enabled = enabled,
      onClick = onClick,
    ) {
      Box(
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          item.label,
          style = MaterialTheme.typography.labelLarge,
          color = contentColor,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Immutable
data class ToggleableButtonItem(val label: String, val isSelected: Boolean, val identifier: Any?)
