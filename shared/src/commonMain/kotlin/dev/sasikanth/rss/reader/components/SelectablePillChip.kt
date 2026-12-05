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

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles

private val SelectablePillShape = RoundedCornerShape(50)

@Composable
internal fun SelectablePillChip(
  selected: Boolean,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  fontFamily: FontFamily? = null,
  trailingContent: (@Composable (ColorProducer) -> Unit)? = null,
) {
  val chipOuterPaddingState = animateDpAsState(if (!selected) 4.dp else 0.dp)
  val chipPaddingState = animateDpAsState(if (selected) 4.dp else 0.dp)
  val selectionProgressState = animateFloatAsState(if (selected) 1f else 0f)
  val translucentStyle = LocalTranslucentStyles.current
  val colorScheme = AppTheme.colorScheme
  val baseTextStyle = LocalTextStyle.current
  val labelStyle =
    remember(baseTextStyle, fontFamily) {
      if (fontFamily != null) baseTextStyle.copy(fontFamily = fontFamily) else baseTextStyle
    }
  val contentColorProducer =
    remember(colorScheme, selectionProgressState) {
      ColorProducer {
        val progress = selectionProgressState.value
        when {
          progress <= 0f -> colorScheme.onSurface
          progress >= 1f -> colorScheme.inverseOnSurface
          else -> lerp(colorScheme.onSurface, colorScheme.inverseOnSurface, progress)
        }
      }
    }

  Box(
    modifier =
      Modifier.then(modifier)
        .clip(SelectablePillShape)
        .clickable { onClick() }
        .layout { measurable, constraints ->
          val vPadPx = chipOuterPaddingState.value.roundToPx()
          val placeable = measurable.measure(constraints.offset(vertical = -vPadPx * 2))
          layout(placeable.width, placeable.height + vPadPx * 2) {
            placeable.placeRelative(0, vPadPx)
          }
        }
        .drawWithCache {
          val outline = SelectablePillShape.createOutline(size, layoutDirection, this)
          val stroke = Stroke(width = 1.dp.toPx())
          onDrawWithContent {
            drawOutline(outline = outline, color = translucentStyle.default.background)
            drawContent()
            drawOutline(
              outline = outline,
              color =
                lerp(
                  colorScheme.outlineVariant,
                  colorScheme.secondary,
                  selectionProgressState.value,
                ),
              style = stroke,
            )
          }
        }
        .layout { measurable, constraints ->
          val padPx = chipPaddingState.value.roundToPx()
          val placeable =
            measurable.measure(constraints.offset(horizontal = -padPx * 2, vertical = -padPx * 2))
          layout(placeable.width + padPx * 2, placeable.height + padPx * 2) {
            placeable.placeRelative(padPx, padPx)
          }
        }
  ) {
    Row(
      modifier =
        Modifier.clip(SelectablePillShape)
          .drawBehind {
            val progress = selectionProgressState.value
            if (progress > 0f) {
              val bgColor =
                if (progress >= 1f) {
                  colorScheme.inverseSurface
                } else {
                  lerp(Color.Transparent, colorScheme.inverseSurface, progress)
                }
              drawRect(bgColor)
            }
          }
          .padding(horizontal = 20.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      BasicText(text = label, style = labelStyle, color = contentColorProducer)

      trailingContent?.invoke(contentColorProducer)
    }
  }
}
