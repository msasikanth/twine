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

package dev.sasikanth.rss.reader.main.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.core.model.local.AudioDownloadsSummary
import dev.sasikanth.rss.reader.core.model.local.ReadingProgressSummary
import dev.sasikanth.rss.reader.resources.icons.ArrowDown
import dev.sasikanth.rss.reader.resources.icons.CheckCircle
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.DragIndicator
import dev.sasikanth.rss.reader.resources.icons.ModeHeat
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.utils.KeyboardState
import dev.sasikanth.rss.reader.utils.keyboardVisibilityAsState
import dev.sasikanth.rss.reader.utils.onPointerHoverChanged
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.cdDragToReorder
import twine.shared.generated.resources.feedsLetsStart
import twine.shared.generated.resources.feedsSearchHint
import twine.shared.generated.resources.navigationDrawerLess
import twine.shared.generated.resources.navigationDrawerMore

@Composable
internal fun NavigationDrawerDestinationItem(
  destination: MainDestination,
  selected: Boolean,
  onClick: () -> Unit,
  badge: (@Composable () -> Unit)?,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  isDragging: Boolean = false,
  dragHandleModifier: Modifier? = null,
) {
  val colorScheme = AppTheme.colorScheme
  val targetSelectionAlpha = if (selected) 1f else 0f
  val initialSelectionAlpha = remember { targetSelectionAlpha }
  var hasSelectionTransitioned by remember { mutableStateOf(false) }
  val selectionAlpha = remember { Animatable(initialSelectionAlpha) }
  if (hasSelectionTransitioned || targetSelectionAlpha != initialSelectionAlpha) {
    LaunchedEffect(targetSelectionAlpha) {
      hasSelectionTransitioned = true
      selectionAlpha.animateTo(targetSelectionAlpha)
    }
  }
  var isHovered by remember { mutableStateOf(false) }
  val dragBackgroundColor by
    animateColorAsState(
      targetValue =
        if (isDragging) {
          if (AppTheme.isDark) colorScheme.surfaceContainerHigh else colorScheme.surface
        } else {
          Color.Transparent
        }
    )
  val dragElevation by animateDpAsState(targetValue = if (isDragging) 4.dp else 0.dp)
  val handleAlpha by animateFloatAsState(targetValue = if (isHovered || isDragging) 1f else 0f)

  val surfaceModifier =
    modifier
      .fillMaxWidth()
      .padding(horizontal = 8.dp, vertical = 2.dp)
      .then(
        if (dragHandleModifier != null) {
          Modifier.onPointerHoverChanged { isHovered = it }
        } else {
          Modifier
        }
      )

  Surface(
    modifier = surfaceModifier,
    color = dragBackgroundColor,
    shape = NavigationItemShape,
    shadowElevation = dragElevation,
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .requiredHeightIn(min = 48.dp)
          .drawBehind {
            val alpha = selectionAlpha.value
            if (alpha > 0f) {
              drawRect(colorScheme.settledOnSurface.copy(alpha = SelectedDrawerItemAlpha * alpha))
            }
          }
          .selectable(
            selected = selected,
            enabled = enabled,
            interactionSource = remember { MutableInteractionSource() },
            indication = LocalIndication.current,
            role = Role.Tab,
            onClick = onClick,
          )
          .padding(start = 14.dp, end = if (dragHandleModifier != null) 6.dp else 14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val icon = if (selected) destination.selectedIcon else destination.icon
      Icon(
        modifier = Modifier.requiredSize(20.dp),
        imageVector = icon,
        contentDescription = null,
        tint = if (selected) colorScheme.onSurface else colorScheme.onSurfaceVariant,
      )

      Spacer(Modifier.requiredWidth(14.dp))

      Text(
        modifier = Modifier.weight(1f).padding(vertical = 12.dp),
        text = stringResource(destination.label),
        style =
          if (selected) {
            MaterialTheme.typography.titleSmall
          } else {
            MaterialTheme.typography.bodyMedium
          },
        color = { if (selected) colorScheme.onSurface else colorScheme.onSurfaceVariant },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      if (badge != null) {
        Spacer(Modifier.requiredWidth(12.dp))
        badge()
      }

      if (dragHandleModifier != null) {
        Spacer(Modifier.requiredWidth(4.dp))
        Box(
          modifier = dragHandleModifier.requiredSize(32.dp).graphicsLayer { alpha = handleAlpha },
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            modifier = Modifier.requiredSize(18.dp),
            imageVector = TwineIcons.DragIndicator,
            contentDescription = stringResource(Res.string.cdDragToReorder),
            tint = colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
internal fun NavigationDrawerMoreItem(
  expanded: Boolean,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val targetSelectionAlpha = if (selected) 1f else 0f
  val initialSelectionAlpha = remember { targetSelectionAlpha }
  var hasSelectionTransitioned by remember { mutableStateOf(false) }
  val selectionAlpha = remember { Animatable(initialSelectionAlpha) }
  if (hasSelectionTransitioned || targetSelectionAlpha != initialSelectionAlpha) {
    LaunchedEffect(targetSelectionAlpha) {
      hasSelectionTransitioned = true
      selectionAlpha.animateTo(targetSelectionAlpha)
    }
  }
  val chevronRotation by
    animateFloatAsState(
      targetValue = if (expanded) 180f else 0f,
      animationSpec = floatingSpatialSpring(),
    )

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp, vertical = 2.dp)
        .requiredHeightIn(min = 48.dp)
        .clip(NavigationItemShape)
        .drawBehind {
          val alpha = selectionAlpha.value
          if (alpha > 0f) {
            drawRect(colorScheme.settledOnSurface.copy(alpha = SelectedDrawerItemAlpha * alpha))
          }
        }
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      modifier = Modifier.requiredSize(20.dp).graphicsLayer { rotationZ = chevronRotation },
      imageVector = TwineIcons.ArrowDown,
      contentDescription = null,
      tint = if (selected) colorScheme.onSurface else colorScheme.onSurfaceVariant,
    )

    Spacer(Modifier.requiredWidth(14.dp))

    Text(
      modifier = Modifier.weight(1f),
      text =
        stringResource(
          if (expanded) Res.string.navigationDrawerLess else Res.string.navigationDrawerMore
        ),
      style =
        if (selected) {
          MaterialTheme.typography.titleSmall
        } else {
          MaterialTheme.typography.bodyMedium
        },
      color = { if (selected) colorScheme.onSurface else colorScheme.onSurfaceVariant },
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
internal fun SearchBar(
  query: TextFieldValue,
  onQueryChange: (TextFieldValue) -> Unit,
  onClearClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val keyboardState by keyboardVisibilityAsState()
  val focusManager = LocalFocusManager.current
  val colorScheme = AppTheme.colorScheme
  val settledOnSurface = colorScheme.settledOnSurface
  val outlineColor = settledOnSurface.copy(alpha = 0.16f)
  val containerColor = settledOnSurface.copy(alpha = 0.08f)

  LaunchedEffect(keyboardState) {
    if (keyboardState == KeyboardState.Closed) {
      focusManager.clearFocus()
    }
  }

  OutlinedTextField(
    modifier =
      modifier
        .fillMaxWidth()
        .focusable(false)
        .padding(horizontal = 16.dp)
        .padding(top = 8.dp, bottom = 16.dp),
    value = query,
    onValueChange = onQueryChange,
    placeholder = {
      Text(
        text = stringResource(Res.string.feedsSearchHint),
        color = { colorScheme.onSurfaceVariant },
        style = MaterialTheme.typography.bodyMedium,
      )
    },
    trailingIcon = {
      if (query.text.isNotBlank()) {
        IconButton(icon = TwineIcons.Close, contentDescription = null, onClick = onClearClick)
      }
    },
    shape = SearchBarShape,
    singleLine = true,
    textStyle = MaterialTheme.typography.bodyMedium,
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
    colors =
      OutlinedTextFieldDefaults.colors(
        focusedBorderColor = outlineColor,
        unfocusedBorderColor = outlineColor,
        focusedTextColor = settledOnSurface,
        disabledTextColor = Color.Transparent,
        unfocusedContainerColor = containerColor,
        focusedContainerColor = containerColor,
      ),
  )
}

@Composable
internal fun DownloadsDrawerBadge(summary: AudioDownloadsSummary, modifier: Modifier = Modifier) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyle = LocalTranslucentStyles.current
  val count = summary.completedCount + summary.activeCount

  Row(
    modifier =
      modifier
        .clip(CircleShape)
        .background(translucentStyle.default.background)
        .padding(horizontal = 10.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = count.toString(),
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.Medium,
      color = colorScheme.onSurfaceVariant,
      maxLines = 1,
    )
  }
}

@Composable
internal fun InsightsDrawerBadge(progress: ReadingProgressSummary, modifier: Modifier = Modifier) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyle = LocalTranslucentStyles.current
  val containerColor =
    if (progress.isGoalReached) colorScheme.primaryContainer
    else translucentStyle.default.background
  val textColor =
    if (progress.isGoalReached) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant

  Row(
    modifier =
      modifier
        .clip(CircleShape)
        .background(containerColor)
        .padding(horizontal = 10.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    if (progress.hasGoal) {
      if (progress.isGoalReached) {
        Icon(
          imageVector = TwineIcons.CheckCircle,
          contentDescription = null,
          modifier = Modifier.requiredSize(14.dp),
          tint = colorScheme.onPrimaryContainer,
        )
      }
      Text(
        text = "${progress.readTodayCount}/${progress.dailyReadingGoal}",
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Medium,
        color = textColor,
        maxLines = 1,
      )
    }

    if (progress.hasGoal && progress.currentStreakDays > 0) {
      Text(text = "·", style = MaterialTheme.typography.labelMedium, color = textColor)
    }

    if (progress.currentStreakDays > 0) {
      val flameTint =
        when {
          progress.isGoalReached -> colorScheme.onPrimaryContainer
          progress.readTodayCount > 0L -> colorScheme.primary
          else -> colorScheme.onSurfaceVariant
        }
      val streakTextColor =
        when {
          progress.isGoalReached -> colorScheme.onPrimaryContainer
          progress.readTodayCount > 0L -> colorScheme.onSurface
          else -> colorScheme.onSurfaceVariant
        }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Icon(
          imageVector = TwineIcons.ModeHeat,
          contentDescription = null,
          modifier = Modifier.requiredSize(15.dp),
          tint = flameTint,
        )
        Text(
          text = progress.currentStreakDays.toString(),
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Medium,
          color = streakTextColor,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
internal fun NoFeeds(modifier: Modifier = Modifier) {
  val colorScheme = AppTheme.colorScheme
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
      Text(
        modifier = Modifier.padding(horizontal = 32.dp, vertical = 16.dp),
        text = stringResource(Res.string.feedsLetsStart),
        style = MaterialTheme.typography.labelLarge,
        color = { colorScheme.onSurfaceVariant },
        textAlign = TextAlign.Center,
      )
    }
  }
}

private const val SelectedDrawerItemAlpha = 0.10f
