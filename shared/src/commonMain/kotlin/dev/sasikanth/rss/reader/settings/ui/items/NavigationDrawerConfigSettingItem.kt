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

package dev.sasikanth.rss.reader.settings.ui.items

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.DrawerNavigationItem
import dev.sasikanth.rss.reader.core.model.local.NavigationDrawerConfig
import dev.sasikanth.rss.reader.main.ui.toMainDestination
import dev.sasikanth.rss.reader.resources.icons.DragIndicator
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.Visibility
import dev.sasikanth.rss.reader.resources.icons.VisibilityOff
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import sh.calvin.reorderable.ReorderableColumn
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.cdDragToReorder
import twine.shared.generated.resources.cdHideNavigationItem
import twine.shared.generated.resources.cdShowNavigationItem
import twine.shared.generated.resources.edit
import twine.shared.generated.resources.settingsNavigationDrawerAllShown
import twine.shared.generated.resources.settingsNavigationDrawerHiddenCount
import twine.shared.generated.resources.settingsNavigationDrawerReset
import twine.shared.generated.resources.settingsNavigationDrawerTitle

@Composable
internal fun NavigationDrawerConfigSettingItem(
  config: NavigationDrawerConfig,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val hiddenCount = config.hiddenItems.size
  SettingItem(
    modifier = modifier,
    title = stringResource(Res.string.settingsNavigationDrawerTitle),
    subtitle =
      if (hiddenCount > 0) {
        pluralStringResource(
          Res.plurals.settingsNavigationDrawerHiddenCount,
          hiddenCount,
          hiddenCount,
        )
      } else {
        stringResource(Res.string.settingsNavigationDrawerAllShown)
      },
    onClick = onClick,
    action = { TranslucentButton(text = stringResource(Res.string.edit), onClick = onClick) },
  )
}

@Composable
internal fun NavigationDrawerConfigSheet(
  config: NavigationDrawerConfig,
  onOrderChange: (List<DrawerNavigationItem>) -> Unit,
  onItemVisibilityChange: (DrawerNavigationItem, Boolean) -> Unit,
  onReset: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  ModalSheet(
    modifier = modifier,
    onDismissRequest = onDismiss,
    containerColor = AppTheme.colorScheme.surfaceContainerLow,
    contentColor = AppTheme.colorScheme.onSurface,
  ) {
    NavigationDrawerConfigContent(
      config = config,
      onOrderChange = onOrderChange,
      onItemVisibilityChange = onItemVisibilityChange,
      onReset = onReset,
    )
  }
}

@Composable
internal fun NavigationDrawerConfigContent(
  config: NavigationDrawerConfig,
  onOrderChange: (List<DrawerNavigationItem>) -> Unit,
  onItemVisibilityChange: (DrawerNavigationItem, Boolean) -> Unit,
  onReset: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val haptic = LocalHapticFeedback.current
  val normalized = remember(config) { config.normalized() }
  var orderedItems by remember(normalized.order) { mutableStateOf(normalized.order) }

  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .padding(
            start = 24.dp,
            end = 12.dp,
            top = if (platform is Platform.Desktop) 0.dp else 4.dp,
            bottom = 8.dp,
          )
          .heightIn(min = 48.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        modifier = Modifier.weight(1f),
        text = stringResource(Res.string.settingsNavigationDrawerTitle),
        color = colorScheme.onSurface,
        style = MaterialTheme.typography.titleLarge,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      AnimatedVisibility(visible = normalized.isCustomized, enter = fadeIn(), exit = fadeOut()) {
        TextButton(onClick = onReset) {
          Text(
            text = stringResource(Res.string.settingsNavigationDrawerReset),
            style = MaterialTheme.typography.labelLarge,
            color = colorScheme.primary,
          )
        }
      }
    }

    val scrollState = rememberScrollState()
    val scrollbarHoverState = rememberScrollbarHoverState()
    Box(modifier = Modifier.fillMaxWidth().trackScrollbarHover(scrollbarHoverState)) {
      Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(scrollState).padding(bottom = 24.dp)
      ) {
        ReorderableColumn(
          modifier = Modifier.fillMaxWidth(),
          list = orderedItems,
          onSettle = { fromIndex, toIndex ->
            if (fromIndex != toIndex) {
              val updated = orderedItems.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
              orderedItems = updated
              onOrderChange(updated)
            }
          },
          onMove = { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) },
        ) { _, item, isDragging ->
          key(item) {
            ReorderableItem {
              val handleModifier =
                Modifier.draggableHandle(
                  onDragStarted = { haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
                )
              NavigationDrawerConfigRow(
                item = item,
                visible = normalized.isVisible(item),
                isDragging = isDragging,
                onVisibilityChange = { visible -> onItemVisibilityChange(item, visible) },
                dragHandle = {
                  Box(
                    modifier =
                      handleModifier.pointerHoverIcon(PointerIcon.Hand).requiredSize(40.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      modifier = Modifier.requiredSize(20.dp),
                      imageVector = TwineIcons.DragIndicator,
                      contentDescription = stringResource(Res.string.cdDragToReorder),
                      tint = AppTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                },
              )
            }
          }
        }
      }

      VerticalScrollbar(
        scrollState = scrollState,
        hoverState = scrollbarHoverState,
        modifier =
          Modifier.align(Alignment.CenterEnd)
            .fillMaxHeight()
            .padding(top = 4.dp, bottom = 4.dp, end = 4.dp),
      )
    }
  }
}

@Composable
private fun NavigationDrawerConfigRow(
  item: DrawerNavigationItem,
  visible: Boolean,
  isDragging: Boolean,
  onVisibilityChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  dragHandle: @Composable () -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val destination = item.toMainDestination()
  val contentAlpha by animateFloatAsState(targetValue = if (visible) 1f else 0.45f)
  val dragBackgroundColor by
    animateColorAsState(
      targetValue = if (isDragging) colorScheme.surfaceContainerHigh else Color.Transparent
    )
  val dragElevation by animateDpAsState(targetValue = if (isDragging) 4.dp else 0.dp)

  Surface(
    modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp),
    color = dragBackgroundColor,
    shape = DragRowShape,
    shadowElevation = dragElevation,
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .clickable { onVisibilityChange(!visible) }
          .padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      dragHandle()

      Spacer(Modifier.width(4.dp))

      Icon(
        modifier = Modifier.requiredSize(20.dp).graphicsLayer { alpha = contentAlpha },
        imageVector = destination.icon,
        contentDescription = null,
        tint = colorScheme.onSurface,
      )

      Spacer(Modifier.width(16.dp))

      Text(
        modifier = Modifier.weight(1f).graphicsLayer { alpha = contentAlpha },
        text = stringResource(destination.label),
        style = MaterialTheme.typography.titleMedium,
        color = colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      Spacer(Modifier.width(16.dp))

      IconButton(
        icon = if (visible) TwineIcons.Visibility else TwineIcons.VisibilityOff,
        contentDescription =
          stringResource(
            if (visible) Res.string.cdHideNavigationItem else Res.string.cdShowNavigationItem
          ),
        tint =
          if (visible) {
            colorScheme.onSurface
          } else {
            colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
          },
        onClick = { onVisibilityChange(!visible) },
      )
    }
  }
}

private val DragRowShape = SmoothRoundedCornerShape(16.dp)

@Preview(locale = "en")
@Composable
private fun NavigationDrawerConfigContentLightPreview() {
  AppTheme(useDarkTheme = false) {
    Surface(color = AppTheme.colorScheme.surfaceContainerLow) {
      NavigationDrawerConfigContent(
        config =
          NavigationDrawerConfig(
            hiddenItems = setOf(DrawerNavigationItem.Discovery, DrawerNavigationItem.Insights)
          ),
        onOrderChange = {},
        onItemVisibilityChange = { _, _ -> },
        onReset = {},
      )
    }
  }
}

@Preview(locale = "en")
@Composable
private fun NavigationDrawerConfigContentDarkPreview() {
  AppTheme(useDarkTheme = true) {
    Surface(color = AppTheme.colorScheme.surfaceContainerLow) {
      NavigationDrawerConfigContent(
        config = NavigationDrawerConfig.Default,
        onOrderChange = {},
        onItemVisibilityChange = { _, _ -> },
        onReset = {},
      )
    }
  }
}
