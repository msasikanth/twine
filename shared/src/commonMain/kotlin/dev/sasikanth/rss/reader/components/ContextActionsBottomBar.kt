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

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.core.model.local.SourceType
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.horizontalStepTransform
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.delete
import twine.shared.generated.resources.removeFeed
import twine.shared.generated.resources.removeFeedDesc
import twine.shared.generated.resources.removeGroup
import twine.shared.generated.resources.removeGroupDesc
import twine.shared.generated.resources.removeSources
import twine.shared.generated.resources.removeSourcesDesc

@Composable
internal fun ContextActionsBottomBar(
  onCancel: () -> Unit,
  modifier: Modifier = Modifier,
  tooltip: (@Composable () -> Unit)? = null,
  isMultiSelectMode: Boolean = true,
  showDeleteConfirmation: Boolean = false,
  sourceToDelete: Source? = null,
  floating: Boolean = false,
  onConfirmDelete: () -> Unit = {},
  onDismissDeleteConfirmation: () -> Unit = {},
  content: @Composable RowScope.() -> Unit,
) {
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val lastSourceToDelete = remember { SourceRef() }
  val displayedSourceToDelete =
    if (showDeleteConfirmation) {
      sourceToDelete
    } else {
      lastSourceToDelete.value
    }

  SideEffect {
    if (showDeleteConfirmation) {
      lastSourceToDelete.value = sourceToDelete
    }
  }

  NavigationBackHandler(
    state = rememberNavigationEventState(NavigationEventInfo.None),
    isBackEnabled = showDeleteConfirmation,
  ) {
    onDismissDeleteConfirmation()
  }

  BottomBarWithGradientShadow(modifier = modifier, floating = floating) {
    AnimatedContent(
      targetState = showDeleteConfirmation || !isMultiSelectMode,
      transitionSpec = { horizontalStepTransform(forward = targetState, isRtl = isRtl) },
      label = "ContextActionsBottomBarStep",
    ) { confirmingDelete ->
      if (confirmingDelete) {
        val target = displayedSourceToDelete?.takeIf { it.name.isNotBlank() }
        val title =
          when (target?.sourceType) {
            SourceType.Feed -> stringResource(Res.string.removeFeed)
            SourceType.FeedGroup -> stringResource(Res.string.removeGroup)
            null -> stringResource(Res.string.removeSources)
          }
        val description =
          when (target?.sourceType) {
            SourceType.Feed -> stringResource(Res.string.removeFeedDesc, target.name)
            SourceType.FeedGroup -> stringResource(Res.string.removeGroupDesc, target.name)
            null -> stringResource(Res.string.removeSourcesDesc)
          }

        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = AppTheme.colorScheme.onSurface,
          )

          Text(
            text = description,
            style = MaterialTheme.typography.bodySmall,
            color = AppTheme.colorScheme.onSurfaceVariant,
          )

          Spacer(Modifier.requiredHeight(4.dp))

          Row(modifier = Modifier.fillMaxWidth()) {
            InverseButton(
              modifier = Modifier.weight(1f),
              text = stringResource(Res.string.buttonCancel),
              onClick = onDismissDeleteConfirmation,
            )

            Spacer(Modifier.requiredWidth(12.dp))

            TranslucentButton(
              modifier = Modifier.weight(1f),
              text = stringResource(Res.string.delete),
              onClick = onConfirmDelete,
            )
          }
        }
      } else {
        Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
          tooltip?.let { tooltip ->
            Box(
              Modifier.fillMaxWidth().padding(vertical = 8.dp),
              contentAlignment = Alignment.Center,
            ) {
              CompositionLocalProvider(
                LocalContentColor provides AppTheme.colorScheme.onSurfaceVariant,
                LocalTextStyle provides MaterialTheme.typography.bodySmall,
              ) {
                tooltip.invoke()
              }
            }
          }

          Row(horizontalArrangement = Arrangement.spacedBy(4.dp), content = content)

          Spacer(Modifier.requiredHeight(4.dp))

          InverseButton(
            modifier = Modifier.fillMaxWidth(),
            text = stringResource(Res.string.buttonCancel),
            onClick = onCancel,
          )
        }
      }
    }
  }
}

@Composable
internal fun ContextActionItem(
  icon: ImageVector,
  label: String,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  onClick: () -> Unit,
) {
  Box(
    modifier
      .clip(MaterialTheme.shapes.large)
      .clickable(enabled = enabled) { onClick() }
      .padding(horizontal = 4.dp, vertical = 12.dp)
  ) {
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
      val color =
        if (enabled) {
          AppTheme.colorScheme.secondary
        } else {
          AppTheme.colorScheme.onSurface.copy(alpha = 0.38f)
        }

      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = color,
        modifier = Modifier.requiredSize(20.dp),
      )

      Spacer(Modifier.requiredHeight(4.dp))

      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

private class SourceRef(var value: Source? = null)
