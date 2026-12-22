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

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.twineSoftPressIndication

enum class ConnectedButtonPosition {
  Single,
  Leading,
  Middle,
  Trailing,
}

@Composable
fun ConnectedIconButtonGroup(
  modifier: Modifier = Modifier,
  content: @Composable RowScope.() -> Unit,
) {
  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
  ) {
    content()
  }
}

@Composable
fun ConnectedIconButton(
  icon: ImageVector,
  label: String,
  position: ConnectedButtonPosition,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  selected: Boolean = false,
  showBadge: Boolean = false,
  badgeColor: Color = AppTheme.colorScheme.error,
  width: Dp = 42.dp,
  height: Dp = 40.dp,
  iconSize: Dp = 20.dp,
  unselectedContainerColor: Color = LocalTranslucentStyles.current.default.background,
  unselectedContentColor: Color = AppTheme.colorScheme.onSurface,
  overlay: (@Composable () -> Unit)? = null,
) {
  val colorScheme = AppTheme.colorScheme
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()

  val innerCornerRadius by
    animateDpAsState(
      targetValue =
        when {
          isPressed -> 4.dp
          selected -> height / 2
          else -> 8.dp
        }
    )

  val shape: Shape =
    when (position) {
      ConnectedButtonPosition.Single -> CircleShape
      ConnectedButtonPosition.Leading ->
        RoundedCornerShape(
          topStart = CornerSize(50),
          bottomStart = CornerSize(50),
          topEnd = CornerSize(innerCornerRadius),
          bottomEnd = CornerSize(innerCornerRadius),
        )
      ConnectedButtonPosition.Middle -> RoundedCornerShape(innerCornerRadius)
      ConnectedButtonPosition.Trailing ->
        RoundedCornerShape(
          topStart = CornerSize(innerCornerRadius),
          bottomStart = CornerSize(innerCornerRadius),
          topEnd = CornerSize(50),
          bottomEnd = CornerSize(50),
        )
    }

  val containerColor by
    animateColorAsState(
      targetValue =
        if (selected) {
          colorScheme.primaryContainer
        } else {
          unselectedContainerColor
        }
    )
  val contentColor by
    animateColorAsState(
      targetValue =
        if (selected) {
          colorScheme.onPrimaryContainer
        } else {
          unselectedContentColor
        }
    )
  val indication = remember(contentColor) { twineSoftPressIndication(color = { contentColor }) }

  val startOpticalPadding = if (position == ConnectedButtonPosition.Leading) 2.dp else 0.dp
  val endOpticalPadding = if (position == ConnectedButtonPosition.Trailing) 2.dp else 0.dp

  Box(modifier = modifier) {
    ActionTooltip(label = label) {
      Box(
        modifier =
          Modifier.size(width = width, height = height)
            .clip(shape)
            .drawBehind { drawRect(containerColor) }
            .clickable(
              enabled = enabled,
              interactionSource = interactionSource,
              indication = indication,
              onClick = onClick,
            )
            .semantics {
              contentDescription = label
              role = Role.Button
            },
        contentAlignment = Alignment.Center,
      ) {
        Box(
          modifier = Modifier.padding(start = startOpticalPadding, end = endOpticalPadding),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            modifier = Modifier.requiredSize(iconSize),
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
          )

          if (showBadge) {
            Box(
              modifier =
                Modifier.align(Alignment.TopEnd)
                  .offset(x = 3.dp, y = (-3).dp)
                  .requiredSize(6.dp)
                  .drawBehind { drawCircle(color = badgeColor) }
            )
          }
        }
      }
    }

    overlay?.invoke()
  }
}

@Composable
fun ConnectedLabelButton(
  text: String,
  position: ConnectedButtonPosition,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  trailingIcon: ImageVector? = null,
  enabled: Boolean = true,
  selected: Boolean = false,
  overlay: (@Composable () -> Unit)? = null,
) {
  val translucentStyle = LocalTranslucentStyles.current
  val colorScheme = AppTheme.colorScheme
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()

  val innerCornerRadius by
    animateDpAsState(
      targetValue =
        when {
          isPressed -> 4.dp
          selected -> 20.dp
          else -> 8.dp
        }
    )

  val shape: Shape =
    when (position) {
      ConnectedButtonPosition.Single -> CircleShape
      ConnectedButtonPosition.Leading ->
        RoundedCornerShape(
          topStart = CornerSize(50),
          bottomStart = CornerSize(50),
          topEnd = CornerSize(innerCornerRadius),
          bottomEnd = CornerSize(innerCornerRadius),
        )
      ConnectedButtonPosition.Middle -> RoundedCornerShape(innerCornerRadius)
      ConnectedButtonPosition.Trailing ->
        RoundedCornerShape(
          topStart = CornerSize(innerCornerRadius),
          bottomStart = CornerSize(innerCornerRadius),
          topEnd = CornerSize(50),
          bottomEnd = CornerSize(50),
        )
    }

  val containerColor by
    animateColorAsState(
      targetValue =
        if (selected) {
          colorScheme.primaryContainer
        } else {
          translucentStyle.default.background
        }
    )
  val contentColor by
    animateColorAsState(
      targetValue =
        if (selected) {
          colorScheme.onPrimaryContainer
        } else {
          colorScheme.onSurface
        }
    )
  val indication = remember(contentColor) { twineSoftPressIndication(color = { contentColor }) }

  val startPadding = if (position == ConnectedButtonPosition.Leading) 14.dp else 12.dp
  val endPadding =
    when {
      position == ConnectedButtonPosition.Trailing -> 14.dp
      trailingIcon != null -> 10.dp
      else -> 12.dp
    }

  Box(modifier = modifier, propagateMinConstraints = true) {
    Row(
      modifier =
        Modifier.heightIn(min = 40.dp)
          .clip(shape)
          .drawBehind { drawRect(containerColor) }
          .clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = indication,
            onClick = onClick,
          )
          .semantics {
            role = Role.Button
            this.selected = selected
          }
          .padding(start = startPadding, end = endPadding),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
    ) {
      Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = contentColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (trailingIcon != null) {
        Spacer(Modifier.width(6.dp))
        Icon(
          modifier = Modifier.requiredSize(18.dp),
          imageVector = trailingIcon,
          contentDescription = null,
          tint = contentColor,
        )
      }
    }

    overlay?.invoke()
  }
}
