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

import androidx.compose.foundation.lazy.LazyListItemInfo
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.Source

internal data class VisibleSourceItem(val key: String, val offset: Float, val size: Float)

internal fun List<LazyListItemInfo>.toVisibleSourceItems(): List<VisibleSourceItem> =
  mapNotNull { item ->
    val key = item.key as? String ?: return@mapNotNull null
    VisibleSourceItem(key = key, offset = item.offset.toFloat(), size = item.size.toFloat())
  }

internal fun computeCollapsedGroupSpacerHeightPx(
  slots: List<DrawerSourceSlot>,
  visibleItems: List<LazyListItemInfo>,
  groupId: String,
): Int {
  val childKeys =
    slots
      .filter { it is DrawerSourceSlot.GroupFeed && it.groupId == groupId }
      .mapTo(hashSetOf()) { it.lazyKey }
  return visibleItems.filter { (it.key as? String) in childKeys }.sumOf { it.size }
}

internal fun computeAutoScrollDelta(
  draggedTop: Float,
  draggedBottom: Float,
  draggedDeltaY: Float,
  viewportStart: Float,
  viewportEnd: Float,
  scrollThresholdPx: Float,
  maxScrollPerFramePx: Float,
): Float {
  if (scrollThresholdPx <= 0f) return 0f
  return when {
    draggedDeltaY < 0f && draggedTop < viewportStart + scrollThresholdPx -> {
      val intensity =
        ((viewportStart + scrollThresholdPx - draggedTop) / scrollThresholdPx).coerceIn(0f, 1f)
      -maxScrollPerFramePx * intensity
    }
    draggedDeltaY > 0f && draggedBottom > viewportEnd - scrollThresholdPx -> {
      val intensity =
        ((draggedBottom - (viewportEnd - scrollThresholdPx)) / scrollThresholdPx).coerceIn(0f, 1f)
      maxScrollPerFramePx * intensity
    }
    else -> 0f
  }
}

internal fun clampAutoScrollDelta(
  scrollDelta: Float,
  visibleItems: List<VisibleSourceItem>,
  slots: List<DrawerSourceSlot>,
  canDropOnPinned: Boolean,
  contentViewportStart: Float,
  viewportEnd: Float,
): Float {
  if (scrollDelta == 0f) return 0f
  if (scrollDelta < 0f) {
    val topBoundaryKey =
      resolveAutoScrollTopBoundaryKey(slots = slots, canDropOnPinned = canDropOnPinned)
    val firstVisibleBoundary =
      if (topBoundaryKey != null) {
        visibleItems.firstOrNull { it.key == topBoundaryKey }
      } else {
        null
      }
    if (firstVisibleBoundary != null && firstVisibleBoundary.offset >= contentViewportStart) {
      return 0f
    }
  } else {
    val lastSourceKey = slots.lastOrNull()?.lazyKey
    val lastVisibleSource =
      if (lastSourceKey != null) {
        visibleItems.firstOrNull { it.key == lastSourceKey }
      } else {
        null
      }
    if (
      lastVisibleSource != null && lastVisibleSource.offset + lastVisibleSource.size <= viewportEnd
    ) {
      return 0f
    }
  }
  return scrollDelta
}

internal fun resolveSwapTargetKey(
  visibleItems: List<VisibleSourceItem>,
  currentSlots: List<DrawerSourceSlot>,
  tree: DrawerSourceTreeState,
  effectiveExpandedIds: Set<String>,
  activeKey: String,
  draggedCenterY: Float,
  isDraggingFeed: Boolean,
): String? {
  val currentSlotIndex = currentSlots.indexOfFirst { it.lazyKey == activeKey }
  if (currentSlotIndex == -1) return null
  val slotIndexByKey = HashMap<String, Int>(currentSlots.size)
  currentSlots.forEachIndexed { index, slot -> slotIndexByKey[slot.lazyKey] = index }
  val slotsByKey = currentSlots.associateBy { it.lazyKey }

  fun isActiveSlot(slot: DrawerSourceSlot?): Boolean {
    return when (slot) {
      null -> false
      is DrawerSourceSlot.GroupFeed -> {
        slot.groupId in effectiveExpandedIds && tree.expandedGroupFeeds.containsKey(slot.groupId)
      }
      is DrawerSourceSlot.Group,
      is DrawerSourceSlot.RootFeed -> true
    }
  }

  val downwardTarget =
    visibleItems.lastOrNull { item ->
      if (item.size <= 0f) return@lastOrNull false
      val key = item.key
      if (key == activeKey || (!key.isFeedKey() && !key.isGroupKey())) return@lastOrNull false
      val itemSlotIndex = slotIndexByKey[key] ?: return@lastOrNull false
      if (itemSlotIndex <= currentSlotIndex) return@lastOrNull false
      val slot = slotsByKey[key]
      if (!isActiveSlot(slot)) return@lastOrNull false
      val itemTop = item.offset
      val itemHeight = item.size
      if (isDraggingFeed) {
        val threshold =
          if (key.isGroupKey()) {
            itemTop + itemHeight * (1f - GroupDropCenterInsetFraction)
          } else {
            itemTop + itemHeight * 0.5f
          }
        draggedCenterY > threshold
      } else {
        val canSwapGroupDown =
          when (slot) {
            is DrawerSourceSlot.RootFeed -> true
            is DrawerSourceSlot.Group -> {
              val groupId = slot.group.id
              groupId !in effectiveExpandedIds || tree.expandedGroupFeeds[groupId].isNullOrEmpty()
            }
            is DrawerSourceSlot.GroupFeed -> {
              tree.expandedGroupFeeds[slot.groupId]?.lastOrNull()?.id == slot.feed.id
            }
            null -> false
          }
        canSwapGroupDown && draggedCenterY > itemTop + itemHeight * 0.5f
      }
    }
  if (downwardTarget != null) return downwardTarget.key

  return visibleItems
    .firstOrNull { item ->
      if (item.size <= 0f) return@firstOrNull false
      val key = item.key
      if (key == activeKey || (!key.isFeedKey() && !key.isGroupKey())) return@firstOrNull false
      val itemSlotIndex = slotIndexByKey[key] ?: return@firstOrNull false
      if (itemSlotIndex >= currentSlotIndex) return@firstOrNull false
      val slot = slotsByKey[key]
      if (!isActiveSlot(slot)) return@firstOrNull false
      val itemTop = item.offset
      val itemHeight = item.size
      if (isDraggingFeed) {
        val threshold =
          if (key.isGroupKey()) {
            itemTop + itemHeight * GroupDropCenterInsetFraction
          } else {
            itemTop + itemHeight * 0.5f
          }
        draggedCenterY < threshold
      } else {
        val isTopLevelTarget = key.isGroupKey() || slot is DrawerSourceSlot.RootFeed
        isTopLevelTarget && draggedCenterY < itemTop + itemHeight * 0.5f
      }
    }
    ?.key
}

internal fun resolveHoveredDropGroupId(
  visibleItems: List<VisibleSourceItem>,
  tree: DrawerSourceTreeState,
  draggedFeedId: String,
  activeDraggedFeedGroupId: String?,
  draggedCenterY: Float,
): String? {
  val targetItem =
    visibleItems.firstOrNull { item ->
      if (item.size <= 0f || !item.key.isGroupKey()) return@firstOrNull false
      val groupId = item.key.removePrefix(GroupKeyPrefix)
      val group =
        tree.topLevelSources.filterIsInstance<FeedGroup>().find { it.id == groupId }
          ?: return@firstOrNull false
      val alreadyInGroup =
        groupId == activeDraggedFeedGroupId ||
          draggedFeedId in group.feedIds ||
          tree.expandedGroupFeeds[groupId].orEmpty().any { it.id == draggedFeedId }
      if (alreadyInGroup) return@firstOrNull false
      val innerTop = item.offset + item.size * GroupDropCenterInsetFraction
      val innerBottom = item.offset + item.size * (1f - GroupDropCenterInsetFraction)
      draggedCenterY in innerTop..innerBottom
    }
  return targetItem?.key?.removePrefix(GroupKeyPrefix)
}

internal fun canPinDraggedSource(
  canDropOnPinned: Boolean,
  draggedSource: Source?,
  pinnedSourceIds: Set<String>,
): Boolean =
  canDropOnPinned &&
    draggedSource != null &&
    draggedSource.pinnedAt == null &&
    draggedSource.id !in pinnedSourceIds

internal fun isHoveringPinnedDropTarget(
  visibleItems: List<VisibleSourceItem>,
  draggedCenterY: Float,
  canDropOnPinned: Boolean,
): Boolean {
  if (!canDropOnPinned) return false
  val pinnedItem =
    visibleItems.firstOrNull { it.key == PinnedSourcesRowKey && it.size > 0f } ?: return false
  return draggedCenterY in pinnedItem.offset..(pinnedItem.offset + pinnedItem.size)
}

internal fun resolveAutoScrollTopBoundaryKey(
  slots: List<DrawerSourceSlot>,
  canDropOnPinned: Boolean,
): String? = if (canDropOnPinned) PinnedSourcesRowKey else slots.firstOrNull()?.lazyKey

internal fun resolveContentViewportStart(
  viewportStartOffset: Int,
  beforeContentPadding: Int,
): Float = (viewportStartOffset + beforeContentPadding).toFloat()

internal fun isAboveSourcesReorderZone(
  visibleItems: List<VisibleSourceItem>,
  draggedCenterY: Float,
  suppressSearchBarZone: Boolean,
): Boolean {
  val pinnedItem = visibleItems.firstOrNull { it.key == PinnedSourcesRowKey && it.size > 0f }
  if (pinnedItem != null && draggedCenterY < pinnedItem.offset) {
    return true
  }
  if (suppressSearchBarZone) {
    val searchBarItem = visibleItems.firstOrNull { it.key == FeedsSearchBarKey && it.size > 0f }
    if (searchBarItem != null && draggedCenterY < searchBarItem.offset + searchBarItem.size) {
      return true
    }
    if (pinnedItem != null && draggedCenterY <= pinnedItem.offset + pinnedItem.size) {
      return true
    }
  }
  return false
}

internal fun isDraggedSlotExpectedVisible(
  activeKey: String,
  currentSlots: List<DrawerSourceSlot>,
  visibleItemKeys: Set<String>,
): Boolean {
  if (activeKey !in visibleItemKeys) return false
  val activeSlotIndex = currentSlots.indexOfFirst { it.lazyKey == activeKey }
  if (activeSlotIndex == -1) return false
  var minOtherVisibleIndex = Int.MAX_VALUE
  var maxOtherVisibleIndex = Int.MIN_VALUE
  currentSlots.forEachIndexed { index, slot ->
    if (slot.lazyKey != activeKey && slot.lazyKey in visibleItemKeys) {
      if (index < minOtherVisibleIndex) minOtherVisibleIndex = index
      if (index > maxOtherVisibleIndex) maxOtherVisibleIndex = index
    }
  }
  if (minOtherVisibleIndex == Int.MAX_VALUE) return true
  return activeSlotIndex in (minOtherVisibleIndex - 1)..(maxOtherVisibleIndex + 1)
}

internal fun shouldShowDraggedSlotPlaceholder(
  isActivelyDragging: Boolean,
  hoveredDropGroupId: String?,
): Boolean = isActivelyDragging && hoveredDropGroupId == null

internal const val PinnedSourcesRowKey = "PinnedSourcesRow"
internal const val FeedsSearchBarKey = "FeedsSearchBar"
internal const val GroupDropCenterInsetFraction = 0.20f
