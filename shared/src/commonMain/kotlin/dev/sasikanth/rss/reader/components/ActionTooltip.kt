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
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.utils.LocalHasPointer
import dev.sasikanth.rss.reader.utils.onPointerHoverChanged

private val TooltipShape = RoundedCornerShape(4.dp)

/**
 * Hover-only tooltip for icon actions. Skips all tooltip and hover-tracking composition until a
 * pointer device is active, and ignores touch long-press so hybrid touch/pointer devices keep row
 * long-press context menus intact.
 */
@Composable
internal fun ActionTooltip(
  label: String,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  content: @Composable () -> Unit,
) {
  if (!LocalHasPointer.current) {
    if (modifier == Modifier) {
      content()
    } else {
      Box(modifier = modifier) { content() }
    }
    return
  }

  val isTooltipEnabled = enabled && label.isNotBlank()
  var isHovered by remember { mutableStateOf(false) }

  LaunchedEffect(isTooltipEnabled) {
    if (!isTooltipEnabled) {
      isHovered = false
    }
  }

  Box(
    modifier =
      modifier.then(
        if (isTooltipEnabled) {
          Modifier.onPointerHoverChanged { isHovered = it }
        } else {
          Modifier
        }
      )
  ) {
    content()

    if (isTooltipEnabled && isHovered) {
      ActionTooltipPopup(label = label, onDismissRequest = { isHovered = false })
    }
  }
}

@Composable
private fun ActionTooltipPopup(label: String, onDismissRequest: () -> Unit) {
  val colorScheme = AppTheme.colorScheme
  val positionProvider =
    TooltipDefaults.rememberTooltipPositionProvider(positioning = TooltipAnchorPosition.Above)
  val appearance = remember { Animatable(0f) }

  LaunchedEffect(Unit) { appearance.animateTo(1f, animationSpec = tween(durationMillis = 120)) }

  Popup(
    popupPositionProvider = positionProvider,
    onDismissRequest = onDismissRequest,
    properties = PopupProperties(focusable = false, clippingEnabled = false),
  ) {
    Box(
      modifier =
        Modifier.graphicsLayer {
            val progress = appearance.value
            alpha = progress
            val scale = 0.92f + 0.08f * progress
            scaleX = scale
            scaleY = scale
          }
          .drawWithCache {
            val outline = TooltipShape.createOutline(size, layoutDirection, this)
            onDrawBehind { drawOutline(outline, colorScheme.surface) }
          }
          .padding(8.dp)
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = colorScheme.onSurface,
      )
    }
  }
}
