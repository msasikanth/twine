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

package dev.sasikanth.rss.reader.feeds.ui.common

import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.sasikanth.rss.reader.components.DropdownMenuDivider
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.feeds.ui.ExpandedGroupContainerAlpha
import dev.sasikanth.rss.reader.feeds.ui.ExpandedGroupLastItemShape
import dev.sasikanth.rss.reader.feeds.ui.FeedGroupItem
import dev.sasikanth.rss.reader.feeds.ui.FeedListItem
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.Edit
import dev.sasikanth.rss.reader.resources.icons.MarkAllAsRead
import dev.sasikanth.rss.reader.resources.icons.NewGroup
import dev.sasikanth.rss.reader.resources.icons.Pin
import dev.sasikanth.rss.reader.resources.icons.PinFilled
import dev.sasikanth.rss.reader.resources.icons.RemoveFeed
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.UnGroup
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.ui.sidebarChildReveal
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.actionAddTo
import twine.shared.generated.resources.actionMoveTo
import twine.shared.generated.resources.actionPin
import twine.shared.generated.resources.actionRename
import twine.shared.generated.resources.actionSelect
import twine.shared.generated.resources.actionUngroup
import twine.shared.generated.resources.actionUnpin
import twine.shared.generated.resources.edit
import twine.shared.generated.resources.feedOptionRemove
import twine.shared.generated.resources.feedsNoUnread
import twine.shared.generated.resources.markAllAsRead

internal fun LazyListScope.allSources(
  slots: List<DrawerSourceSlot>,
  expandedGroupIds: Set<String>,
  groupExpansionMotionState: GroupExpansionMotionState,
  treeReorderController: SourcesTreeReorderController,
  hideFeedsWithoutUnreadPosts: Boolean,
  selectedSourceIds: Set<String>,
  activeSource: Source?,
  canShowUnreadPostsCount: Boolean,
  isInMultiSelectMode: Boolean,
  canDragSources: Boolean,
  actions: SourcesTreeActions,
  suppressPlacementAnimations: Boolean = false,
  haptic: HapticFeedback? = null,
) {
  val allowDrag = canDragSources && !isInMultiSelectMode

  items(items = slots, key = { it.lazyKey }, contentType = { it.contentType }) { slot ->
    val resolvedHaptic = haptic ?: LocalHapticFeedback.current
    val actionButtonModifier =
      remember(treeReorderController) { Modifier.sourceTreeActionButton(treeReorderController) }
    DisposableEffect(slot.lazyKey, treeReorderController) {
      onDispose { treeReorderController.removeItemCoordinates(slot.lazyKey) }
    }
    val isDragging = treeReorderController.isDragging(slot.lazyKey)
    val isActivelyDragging = treeReorderController.isActivelyDragging(slot.lazyKey)
    val isSettling = treeReorderController.isSettling(slot.lazyKey)
    val isElevatedForDrag = isDragging || isSettling
    val showDraggedPlaceholderContainer = isActivelyDragging || isSettling
    val itemPlacementSpec =
      if (
        suppressPlacementAnimations ||
          groupExpansionMotionState.isAnimating ||
          treeReorderController.isDraggingSource
      ) {
        null
      } else {
        SourceItemPlacementSpec
      }

    val slotWrapperModifier =
      Modifier.zIndex(if (isElevatedForDrag) 1f else 0f)
        .then(
          if (isElevatedForDrag) {
            Modifier
          } else {
            Modifier.animateItem(
              fadeInSpec =
                if (slot is DrawerSourceSlot.GroupFeed) null else FloatingEnterEffectSpec,
              placementSpec = itemPlacementSpec,
              fadeOutSpec = FloatingExitEffectSpec,
            )
          }
        )
    val dragTranslationModifier =
      Modifier.graphicsLayer { translationY = treeReorderController.translationYFor(slot.lazyKey) }
        .sourceTreeItemBounds(key = slot.lazyKey, controller = treeReorderController)

    Box(modifier = slotWrapperModifier) {
      if (showDraggedPlaceholderContainer) {
        DraggedSlotPlaceholder(
          slot = slot,
          showDashedPlaceholder =
            shouldShowDraggedSlotPlaceholder(
              isActivelyDragging = isActivelyDragging,
              hoveredDropGroupId = treeReorderController.hoveredDropGroupId,
            ),
        )
      }

      when (slot) {
        is DrawerSourceSlot.Group -> {
          val group = slot.group
          val canExpand = group.feedIds.isNotEmpty()
          val isExpanded =
            canExpand &&
              group.id in expandedGroupIds &&
              group.id != treeReorderController.temporarilyCollapsedGroupId
          val isDropTarget = treeReorderController.hoveredDropGroupId == group.id

          FeedGroupItem(
            feedGroup = group,
            canShowUnreadPostsCount = canShowUnreadPostsCount,
            isInMultiSelectMode = isInMultiSelectMode,
            selected =
              if (isInMultiSelectMode) {
                selectedSourceIds.contains(group.id)
              } else {
                activeSource?.id == group.id
              },
            onFeedGroupSelect = { actions.onToggleSourceSelection(it, null) },
            onFeedGroupClick = actions.onSourceClick,
            isExpanded = isExpanded,
            canExpand = canExpand,
            hasVisibleChildren = slot.hasVisibleChildren,
            expansionProgress = {
              if (slot.hasVisibleChildren && !isActivelyDragging && !isSettling) {
                groupExpansionMotionState.progressOf(groupId = group.id, isExpanded = isExpanded)
              } else {
                0f
              }
            },
            isDragging = isElevatedForDrag,
            isDropTarget = isDropTarget,
            enableLongPressSelection = !allowDrag,
            actionButtonModifier = actionButtonModifier,
            onToggleExpand = {
              groupExpansionMotionState.beginTransition()
              actions.onToggleGroupExpanded(group.id)
            },
            haptic = resolvedHaptic,
            modifier =
              dragTranslationModifier.padding(
                start = 8.dp,
                top = 4.dp,
                end = 8.dp,
                bottom = if (slot.hasVisibleChildren) 0.dp else 4.dp,
              ),
            dropdownMenuContent = { onDismiss ->
              val isPinned = group.pinnedAt != null
              DropdownMenuItem(
                text =
                  stringResource(if (isPinned) Res.string.actionUnpin else Res.string.actionPin),
                leadingIcon = if (isPinned) TwineIcons.PinFilled else TwineIcons.Pin,
                onClick = {
                  actions.onPinClick(group)
                  onDismiss()
                },
              )

              DropdownMenuItem(
                text = stringResource(Res.string.markAllAsRead),
                leadingIcon = TwineIcons.MarkAllAsRead,
                enabled = group.numberOfUnreadPosts > 0,
                onClick = {
                  actions.onMarkAsReadClick(group)
                  onDismiss()
                },
              )

              DropdownMenuItem(
                text = stringResource(Res.string.actionRename),
                leadingIcon = TwineIcons.Edit,
                onClick = {
                  actions.onRenameGroupClick(group)
                  onDismiss()
                },
              )

              DropdownMenuItem(
                text = stringResource(Res.string.actionSelect),
                leadingIcon = TwineIcons.Check,
                onClick = {
                  actions.onToggleSourceSelection(group, null)
                  onDismiss()
                },
              )

              DropdownMenuDivider()

              DropdownMenuItem(
                text = stringResource(Res.string.feedOptionRemove),
                leadingIcon = TwineIcons.RemoveFeed,
                onClick = {
                  actions.onRemoveSourceClick(group)
                  onDismiss()
                },
              )
            },
          )
        }

        is DrawerSourceSlot.GroupFeed -> {
          val feed = slot.feed
          val groupId = slot.groupId
          val isExpanded =
            groupId in expandedGroupIds &&
              groupId != treeReorderController.temporarilyCollapsedGroupId

          FeedListItem(
            feed = feed,
            canShowUnreadPostsCount = canShowUnreadPostsCount,
            isInMultiSelectMode = isInMultiSelectMode,
            isFeedSelected =
              if (isInMultiSelectMode) {
                selectedSourceIds.contains(feed.id)
              } else {
                activeSource?.id == feed.id
              },
            onFeedClick = actions.onSourceClick,
            onFeedSelect = { actions.onToggleSourceSelection(it, groupId) },
            onSyncErrorClick = actions.onFeedEditClick,
            isInExpandedGroup = true,
            isLastInExpandedGroup = slot.isLastInGroup,
            isDragging = isElevatedForDrag,
            enableLongPressSelection = !allowDrag,
            actionButtonModifier = actionButtonModifier,
            haptic = resolvedHaptic,
            modifier =
              dragTranslationModifier
                .padding(bottom = if (slot.isLastInGroup) 4.dp else 0.dp)
                .sidebarChildReveal {
                  if (isDragging || isSettling) {
                    1f
                  } else {
                    groupExpansionMotionState.progressOf(groupId = groupId, isExpanded = isExpanded)
                  }
                }
                .padding(horizontal = 8.dp),
            dropdownMenuContent = { onDismiss ->
              FeedDropdownMenuItems(
                feed = feed,
                onPinClick = actions.onPinClick,
                onMarkAsReadClick = actions.onMarkAsReadClick,
                onAddToGroupClick = null,
                onMoveToGroupClick = { actions.onMoveToGroupClick(feed, groupId) },
                onUngroupClick = { actions.onUngroupFeedClick(feed.id, groupId) },
                onFeedEditClick = actions.onFeedEditClick,
                onToggleSourceSelection = { actions.onToggleSourceSelection(it, groupId) },
                onRemoveSourceClick = actions.onRemoveSourceClick,
                onDismiss = onDismiss,
              )
            },
          )
        }

        is DrawerSourceSlot.RootFeed -> {
          val feed = slot.feed

          FeedListItem(
            feed = feed,
            canShowUnreadPostsCount = canShowUnreadPostsCount,
            isInMultiSelectMode = isInMultiSelectMode,
            isFeedSelected =
              if (isInMultiSelectMode) {
                selectedSourceIds.contains(feed.id)
              } else {
                activeSource?.id == feed.id
              },
            onFeedClick = actions.onSourceClick,
            onFeedSelect = { actions.onToggleSourceSelection(it, null) },
            onSyncErrorClick = actions.onFeedEditClick,
            isDragging = isElevatedForDrag,
            enableLongPressSelection = !allowDrag,
            actionButtonModifier = actionButtonModifier,
            haptic = resolvedHaptic,
            modifier =
              dragTranslationModifier.padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 4.dp),
            dropdownMenuContent = { onDismiss ->
              FeedDropdownMenuItems(
                feed = feed,
                onPinClick = actions.onPinClick,
                onMarkAsReadClick = actions.onMarkAsReadClick,
                onAddToGroupClick = actions.onAddToGroupClick,
                onMoveToGroupClick = null,
                onUngroupClick = null,
                onFeedEditClick = actions.onFeedEditClick,
                onToggleSourceSelection = { actions.onToggleSourceSelection(it, null) },
                onRemoveSourceClick = actions.onRemoveSourceClick,
                onDismiss = onDismiss,
              )
            },
          )
        }
      }
    }
  }

  if (slots.isEmpty() && hideFeedsWithoutUnreadPosts) {
    item(key = "NoUnreadFeeds", contentType = "NoUnreadFeeds") { NoUnreadFeeds() }
  }

  val collapsedSpacerHeightPx = treeReorderController.collapsedGroupSpacerHeightPx
  if (collapsedSpacerHeightPx > 0) {
    item(key = "CollapsedGroupDragSpacer", contentType = "Spacer") {
      val spacerHeight = with(LocalDensity.current) { collapsedSpacerHeightPx.toDp() }
      Spacer(Modifier.fillMaxWidth().height(spacerHeight))
    }
  }
}

@Composable
internal fun OffscreenDraggedSourceOverlay(
  slot: DrawerSourceSlot,
  expandedGroupIds: Set<String>,
  treeReorderController: SourcesTreeReorderController,
  canShowUnreadPostsCount: Boolean,
  modifier: Modifier = Modifier,
) {
  val overlayModifier =
    modifier.zIndex(2f).graphicsLayer {
      translationY = treeReorderController.offscreenOverlayTranslationY()
    }

  when (slot) {
    is DrawerSourceSlot.Group -> {
      val group = slot.group
      val canExpand = group.feedIds.isNotEmpty()
      val isExpanded =
        canExpand &&
          group.id in expandedGroupIds &&
          group.id != treeReorderController.temporarilyCollapsedGroupId
      FeedGroupItem(
        feedGroup = group,
        canShowUnreadPostsCount = canShowUnreadPostsCount,
        isInMultiSelectMode = false,
        selected = false,
        onFeedGroupSelect = {},
        onFeedGroupClick = {},
        isExpanded = isExpanded,
        canExpand = canExpand,
        isDragging = true,
        enableLongPressSelection = false,
        onToggleExpand = {},
        dropdownMenuContent = {},
        modifier = overlayModifier.padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 4.dp),
      )
    }

    is DrawerSourceSlot.GroupFeed -> {
      FeedListItem(
        feed = slot.feed,
        canShowUnreadPostsCount = canShowUnreadPostsCount,
        isInMultiSelectMode = false,
        isFeedSelected = false,
        onFeedClick = {},
        onFeedSelect = {},
        onSyncErrorClick = {},
        isInExpandedGroup = true,
        isLastInExpandedGroup = slot.isLastInGroup,
        isDragging = true,
        enableLongPressSelection = false,
        dropdownMenuContent = {},
        modifier = overlayModifier.padding(start = 8.dp, top = 0.dp, end = 8.dp, bottom = 0.dp),
      )
    }

    is DrawerSourceSlot.RootFeed -> {
      FeedListItem(
        feed = slot.feed,
        canShowUnreadPostsCount = canShowUnreadPostsCount,
        isInMultiSelectMode = false,
        isFeedSelected = false,
        onFeedClick = {},
        onFeedSelect = {},
        onSyncErrorClick = {},
        isDragging = true,
        enableLongPressSelection = false,
        dropdownMenuContent = {},
        modifier = overlayModifier.padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 4.dp),
      )
    }
  }
}

@Composable
private fun BoxScope.DraggedSlotPlaceholder(
  slot: DrawerSourceSlot,
  showDashedPlaceholder: Boolean,
) {
  val placeholderAlpha =
    animateFloatAsState(
      targetValue = if (showDashedPlaceholder) 1f else 0f,
      animationSpec = if (showDashedPlaceholder) FloatingEnterEffectSpec else FloatingExitEffectSpec,
    )

  when (slot) {
    is DrawerSourceSlot.RootFeed -> {
      DashedDropPlaceholder(
        alpha = { placeholderAlpha.value },
        modifier =
          Modifier.matchParentSize().padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 4.dp),
      )
    }
    is DrawerSourceSlot.Group -> {
      DashedDropPlaceholder(
        alpha = { placeholderAlpha.value },
        modifier =
          Modifier.matchParentSize()
            .padding(
              start = 8.dp,
              top = 4.dp,
              end = 8.dp,
              bottom = if (slot.hasVisibleChildren) 0.dp else 4.dp,
            ),
      )
    }
    is DrawerSourceSlot.GroupFeed -> {
      val colorScheme = AppTheme.colorScheme
      Box(
        modifier =
          Modifier.matchParentSize()
            .padding(start = 8.dp, end = 8.dp, bottom = if (slot.isLastInGroup) 4.dp else 0.dp)
            .background(
              color = colorScheme.settledOnSurface.copy(alpha = ExpandedGroupContainerAlpha),
              shape = if (slot.isLastInGroup) ExpandedGroupLastItemShape else RectangleShape,
            )
      ) {
        DashedDropPlaceholder(
          cornerRadius = 12.dp,
          alpha = { placeholderAlpha.value },
          modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp),
        )
      }
    }
  }
}

@Composable
private fun ColumnScope.FeedDropdownMenuItems(
  feed: Feed,
  onPinClick: (Source) -> Unit,
  onMarkAsReadClick: (Source) -> Unit,
  onAddToGroupClick: ((Source) -> Unit)?,
  onMoveToGroupClick: (() -> Unit)?,
  onUngroupClick: (() -> Unit)?,
  onFeedEditClick: (Feed) -> Unit,
  onToggleSourceSelection: (Source) -> Unit,
  onRemoveSourceClick: (Source) -> Unit,
  onDismiss: () -> Unit,
) {
  val isPinned = feed.pinnedAt != null
  DropdownMenuItem(
    text = stringResource(if (isPinned) Res.string.actionUnpin else Res.string.actionPin),
    leadingIcon = if (isPinned) TwineIcons.PinFilled else TwineIcons.Pin,
    onClick = {
      onPinClick(feed)
      onDismiss()
    },
  )

  DropdownMenuItem(
    text = stringResource(Res.string.markAllAsRead),
    leadingIcon = TwineIcons.MarkAllAsRead,
    enabled = feed.numberOfUnreadPosts > 0,
    onClick = {
      onMarkAsReadClick(feed)
      onDismiss()
    },
  )

  if (onMoveToGroupClick != null) {
    DropdownMenuItem(
      text = stringResource(Res.string.actionMoveTo),
      leadingIcon = TwineIcons.NewGroup,
      onClick = {
        onMoveToGroupClick()
        onDismiss()
      },
    )
  } else if (onAddToGroupClick != null) {
    DropdownMenuItem(
      text = stringResource(Res.string.actionAddTo),
      leadingIcon = TwineIcons.NewGroup,
      onClick = {
        onAddToGroupClick(feed)
        onDismiss()
      },
    )
  }

  if (onUngroupClick != null) {
    DropdownMenuItem(
      text = stringResource(Res.string.actionUngroup),
      leadingIcon = TwineIcons.UnGroup,
      onClick = {
        onUngroupClick()
        onDismiss()
      },
    )
  }

  DropdownMenuItem(
    text = stringResource(Res.string.edit),
    leadingIcon = TwineIcons.Edit,
    onClick = {
      onFeedEditClick(feed)
      onDismiss()
    },
  )

  DropdownMenuItem(
    text = stringResource(Res.string.actionSelect),
    leadingIcon = TwineIcons.Check,
    onClick = {
      onToggleSourceSelection(feed)
      onDismiss()
    },
  )

  DropdownMenuDivider()

  DropdownMenuItem(
    text = stringResource(Res.string.feedOptionRemove),
    leadingIcon = TwineIcons.RemoveFeed,
    onClick = {
      onRemoveSourceClick(feed)
      onDismiss()
    },
  )
}

@Composable
private fun NoUnreadFeeds() {
  val colorScheme = AppTheme.colorScheme
  Text(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp),
    text = stringResource(Res.string.feedsNoUnread),
    style = MaterialTheme.typography.labelLarge,
    color = { colorScheme.onSurfaceVariant },
    textAlign = TextAlign.Center,
  )
}

@Immutable
internal data class SourcesTreeActions(
  val onSourceClick: (Source) -> Unit,
  val onToggleGroupExpanded: (String) -> Unit,
  val onToggleSourceSelection: (Source, String?) -> Unit,
  val onPinClick: (Source) -> Unit,
  val onFeedEditClick: (Feed) -> Unit,
  val onRenameGroupClick: (FeedGroup) -> Unit,
  val onAddToGroupClick: (Source) -> Unit,
  val onMoveToGroupClick: (Feed, String) -> Unit,
  val onUngroupFeedClick: (feedId: String, groupId: String) -> Unit,
  val onRemoveSourceClick: (Source) -> Unit,
  val onMarkAsReadClick: (Source) -> Unit,
)

private val SourceItemPlacementSpec = floatingSpatialSpring(IntOffset.VisibilityThreshold)
