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

package dev.sasikanth.rss.reader.feeds.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.IconButtonSize
import dev.sasikanth.rss.reader.components.UnreadBadge
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.resources.icons.ArrowDown
import dev.sasikanth.rss.reader.resources.icons.MoreVert
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalEdgeFadeSurfaceColor
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.utils.onModifierPrimaryClick
import dev.sasikanth.rss.reader.utils.onPointerContextMenu
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.feedGroupCollapse
import twine.shared.generated.resources.feedGroupExpand
import twine.shared.generated.resources.feedGroupFeeds
import twine.shared.generated.resources.feedGroupNoFeeds
import twine.shared.generated.resources.moreMenuOptions

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FeedGroupItem(
  feedGroup: FeedGroup,
  canShowUnreadPostsCount: Boolean,
  isInMultiSelectMode: Boolean,
  selected: Boolean,
  onFeedGroupSelect: (FeedGroup) -> Unit,
  onFeedGroupClick: (FeedGroup) -> Unit,
  modifier: Modifier = Modifier,
  actionButtonModifier: Modifier = Modifier,
  isExpanded: Boolean = false,
  canExpand: Boolean = false,
  hasVisibleChildren: Boolean = false,
  expansionProgress: () -> Float = { if (hasVisibleChildren) 1f else 0f },
  isDragging: Boolean = false,
  isDropTarget: Boolean = false,
  enableLongPressSelection: Boolean = true,
  onToggleExpand: (() -> Unit)? = null,
  interactionSource: MutableInteractionSource? = null,
  dropdownMenuContent: (@Composable ColumnScope.(onDismiss: () -> Unit) -> Unit)? = null,
  haptic: HapticFeedback = LocalHapticFeedback.current,
) {
  val colorScheme = AppTheme.colorScheme
  val surfaceColorProvider = LocalEdgeFadeSurfaceColor.current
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
  val activeOverrideColor =
    when {
      isDragging -> {
        if (AppTheme.isDark) colorScheme.surfaceContainerHigh else colorScheme.surface
      }
      isDropTarget -> colorScheme.settledOnSurface.copy(alpha = 0.14f)
      else -> null
    }
  var lastOverrideColor by remember { mutableStateOf(activeOverrideColor ?: Color.Transparent) }
  SideEffect {
    if (activeOverrideColor != null) {
      lastOverrideColor = activeOverrideColor
    }
  }
  val overrideColorAlphaState =
    animateFloatAsState(targetValue = if (activeOverrideColor != null) 1f else 0f)
  val expansionProgressState = rememberUpdatedState(expansionProgress)
  val isDraggingState = rememberUpdatedState(isDragging)
  val overrideColorState = rememberUpdatedState(activeOverrideColor ?: lastOverrideColor)
  val dragElevationState = animateDpAsState(targetValue = if (isDragging) 4.dp else 0.dp)
  val resolvedContainerColor =
    remember(
      colorScheme,
      expansionProgressState,
      isDraggingState,
      overrideColorState,
      overrideColorAlphaState,
    ) {
      {
        val progress =
          if (isDraggingState.value) 0f else expansionProgressState.value().coerceIn(0f, 1f)
        val expandedColor =
          colorScheme.settledOnSurface.copy(alpha = ExpandedGroupContainerAlpha * progress)
        val overrideAlpha = overrideColorAlphaState.value
        if (overrideAlpha > 0f) {
          val target = overrideColorState.value
          val start = if (expandedColor.alpha == 0f) target.copy(alpha = 0f) else expandedColor
          lerp(start, target, overrideAlpha)
        } else {
          expandedColor
        }
      }
    }
  val showExpandToggle = onToggleExpand != null && canExpand
  var showDropdownMenu by remember { mutableStateOf(false) }
  var contextMenuOffset by remember { mutableStateOf<Offset?>(null) }

  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .graphicsLayer {
          val progress =
            if (isDraggingState.value) 0f else expansionProgressState.value().coerceIn(0f, 1f)
          val elevationPx = dragElevationState.value.toPx()
          val hasContainerFill = progress > 0f || overrideColorAlphaState.value > 0f
          if (hasContainerFill || elevationPx > 0f) {
            val bottomRadius = expandedGroupHeaderBottomCornerRadius(progress)
            shape = expandedGroupHeaderShape(bottomRadius)
            shadowElevation = elevationPx
            clip = true
          } else {
            shadowElevation = 0f
            clip = false
          }
        }
        .drawBehind {
          val bg = resolvedContainerColor()
          if (bg.alpha > 0f) {
            drawRect(bg)
          }
        }
  ) {
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .clip(MaterialTheme.shapes.large)
          .drawBehind {
            val alpha = selectionAlpha.value
            if (alpha > 0f) {
              drawRect(colorScheme.settledOnSurface.copy(alpha = 0.10f * alpha))
            }
          }
          .onModifierPrimaryClick {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onFeedGroupSelect(feedGroup)
          }
          .combinedClickable(
            interactionSource = interactionSource ?: remember { MutableInteractionSource() },
            indication = LocalIndication.current,
            onClick = {
              if (isInMultiSelectMode) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onFeedGroupSelect(feedGroup)
              } else {
                onFeedGroupClick(feedGroup)
              }
            },
            onLongClick =
              if (enableLongPressSelection) {
                {
                  haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                  onFeedGroupSelect(feedGroup)
                }
              } else {
                null
              },
          )
          .let { base ->
            if (dropdownMenuContent != null && !isInMultiSelectMode) {
              base.onPointerContextMenu { offset ->
                contextMenuOffset = offset
                showDropdownMenu = true
              }
            } else {
              base
            }
          }
          .let { base ->
            if (onToggleExpand != null) {
              base.padding(start = 12.dp, top = 8.dp, end = 8.dp, bottom = 8.dp)
            } else {
              base.padding(8.dp)
            }
          }
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        val iconSize = 16.dp

        val groupCutoutColor =
          remember(colorScheme, surfaceColorProvider, resolvedContainerColor, selectionAlpha) {
            {
              val base = surfaceColorProvider?.invoke() ?: colorScheme.backdrop
              val containerColor = resolvedContainerColor()
              val surfaceBg =
                if (containerColor.alpha > 0f) {
                  containerColor.compositeOver(base)
                } else {
                  base
                }
              val alpha = selectionAlpha.value
              if (alpha > 0f) {
                colorScheme.settledOnSurface.copy(alpha = 0.10f * alpha).compositeOver(surfaceBg)
              } else {
                surfaceBg
              }
            }
          }
        FeedGroupIconGrid(
          feedHomepageLinks = feedGroup.feedHomepageLinks,
          feedIconLinks = feedGroup.feedIconLinks,
          feedShowFavIconSettings = feedGroup.feedShowFavIconSettings,
          iconSize = iconSize,
          cutoutColor = groupCutoutColor,
          modifier = Modifier.requiredSize(36.dp),
        )

        Spacer(Modifier.requiredWidth(if (onToggleExpand != null) 12.dp else 16.dp))

        Column(Modifier.weight(1f)) {
          Text(
            text = feedGroup.name,
            style = MaterialTheme.typography.titleSmall,
            color = { colorScheme.onSurface },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )

          val text =
            if (feedGroup.feedIds.isEmpty()) {
              stringResource(Res.string.feedGroupNoFeeds)
            } else {
              pluralStringResource(
                Res.plurals.feedGroupFeeds,
                feedGroup.feedIds.size,
                feedGroup.feedIds.size,
              )
            }

          Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = { colorScheme.onSurfaceVariant },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Spacer(Modifier.requiredWidth(4.dp))

        val numberOfUnreadPosts = feedGroup.numberOfUnreadPosts
        if (canShowUnreadPostsCount && numberOfUnreadPosts > 0 && !isInMultiSelectMode) {
          UnreadBadge(feedGroup.numberOfUnreadPosts)
          Spacer(Modifier.width(8.dp))
        }

        if (showExpandToggle) {
          val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
          val targetChevronRotation =
            when {
              isExpanded -> 0f
              isRtl -> 90f
              else -> -90f
            }
          val chevronRotation by
            animateFloatAsState(
              targetValue = targetChevronRotation,
              animationSpec = floatingSpatialSpring(),
            )

          IconButton(
            icon = TwineIcons.ArrowDown,
            contentDescription =
              stringResource(
                if (isExpanded) Res.string.feedGroupCollapse else Res.string.feedGroupExpand
              ),
            size = IconButtonSize.Small,
            modifier = actionButtonModifier.graphicsLayer { rotationZ = chevronRotation },
            onClick = onToggleExpand,
          )

          if (isInMultiSelectMode || dropdownMenuContent != null) {
            Spacer(Modifier.requiredWidth(4.dp))
          }
        }

        if (isInMultiSelectMode) {
          SelectedCheckIndicator(selected = selected)
        }

        if (!isInMultiSelectMode && dropdownMenuContent != null) {
          Box {
            IconButton(
              icon = TwineIcons.MoreVert,
              contentDescription = stringResource(Res.string.moreMenuOptions),
              modifier = actionButtonModifier,
              onClick = {
                contextMenuOffset = null
                showDropdownMenu = true
              },
            )

            if (contextMenuOffset == null) {
              DropdownMenu(
                expanded = showDropdownMenu,
                onDismissRequest = { showDropdownMenu = false },
              ) {
                dropdownMenuContent { showDropdownMenu = false }
              }
            }
          }
        }
      }

      val contextMenu = dropdownMenuContent
      if (contextMenu != null) {
        contextMenuOffset?.let { offset ->
          Box(
            modifier = Modifier.offset { IntOffset(offset.x.roundToInt(), offset.y.roundToInt()) }
          ) {
            DropdownMenu(
              expanded = showDropdownMenu,
              onDismissRequest = { showDropdownMenu = false },
              offset = DpOffset.Zero,
            ) {
              contextMenu { showDropdownMenu = false }
            }
          }
        }
      }
    }
  }
}

internal fun expandedGroupHeaderBottomCornerRadius(expansionProgress: Float): Dp {
  val clamped = expansionProgress.coerceIn(0f, 1f)
  val flatFraction = (clamped / ExpandedGroupHeaderCornerThreshold).coerceIn(0f, 1f)
  return GroupHeaderCornerRadius * (1f - flatFraction)
}

internal fun expandedGroupHeaderShape(bottomCornerRadius: Dp): Shape =
  when {
    bottomCornerRadius <= 0.01.dp -> ExpandedGroupHeaderShape
    bottomCornerRadius >= GroupHeaderCornerRadius - 0.01.dp -> CollapsedGroupHeaderShape
    else ->
      SmoothRoundedCornerShape(
        topStart = GroupHeaderCornerRadius,
        topEnd = GroupHeaderCornerRadius,
        bottomEnd = bottomCornerRadius,
        bottomStart = bottomCornerRadius,
      )
  }

internal const val ExpandedGroupContainerAlpha = 0.05f

private val GroupHeaderCornerRadius = 16.dp
private const val ExpandedGroupHeaderCornerThreshold = 0.4f

private val CollapsedGroupHeaderShape = SmoothRoundedCornerShape(GroupHeaderCornerRadius)

private val ExpandedGroupHeaderShape =
  SmoothRoundedCornerShape(
    topStart = GroupHeaderCornerRadius,
    topEnd = GroupHeaderCornerRadius,
    bottomEnd = 0.dp,
    bottomStart = 0.dp,
  )
