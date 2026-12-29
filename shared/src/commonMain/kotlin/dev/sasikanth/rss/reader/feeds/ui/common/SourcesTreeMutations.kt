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

import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.data.repository.FeedsOrderBy
import dev.sasikanth.rss.reader.data.repository.GroupMembershipMove
import dev.sasikanth.rss.reader.feeds.SourcesTreeMutation

internal data class MoveSourceSlotResult(
  val tree: DrawerSourceTreeState,
  val movedFeedGroupId: String?,
)

internal fun moveSourceSlot(
  tree: DrawerSourceTreeState,
  expandedGroupIds: Set<String>,
  fromKey: String,
  toKey: String,
  movingDown: Boolean,
  fromGroupId: String? = null,
): DrawerSourceTreeState =
  moveSourceSlotWithResult(
      tree = tree,
      expandedGroupIds = expandedGroupIds,
      fromKey = fromKey,
      toKey = toKey,
      movingDown = movingDown,
      fromGroupId = fromGroupId,
    )
    .tree

internal fun moveSourceSlotWithResult(
  tree: DrawerSourceTreeState,
  expandedGroupIds: Set<String>,
  fromKey: String,
  toKey: String,
  movingDown: Boolean,
  fromGroupId: String? = null,
  slots: List<DrawerSourceSlot> = emptyList(),
): MoveSourceSlotResult {
  if (fromKey == toKey) return MoveSourceSlotResult(tree, fromGroupId)

  val visualKeys =
    if (slots.isNotEmpty()) slots.map { it.lazyKey }
    else buildVisualSlotKeys(tree, expandedGroupIds)
  val fromVisualIndex = visualKeys.indexOf(fromKey)
  val toVisualIndex = visualKeys.indexOf(toKey)
  if (fromVisualIndex != -1 && toVisualIndex != -1) {
    if (movingDown && fromVisualIndex > toVisualIndex) {
      return MoveSourceSlotResult(tree, fromGroupId)
    }
    if (!movingDown && fromVisualIndex < toVisualIndex) {
      return MoveSourceSlotResult(tree, fromGroupId)
    }
  }

  if (fromKey.isGroupKey()) {
    val draggedGroupId = fromKey.removePrefix(GroupKeyPrefix)
    val fromIndex = tree.topLevelSources.indexOfFirst { it is FeedGroup && it.id == draggedGroupId }
    if (fromIndex == -1) return MoveSourceSlotResult(tree, null)

    val targetRootId =
      when {
        toKey.isGroupKey() -> toKey.removePrefix(GroupKeyPrefix)
        toKey.isFeedKey() -> {
          when (val targetSlot = slots.firstOrNull { it.lazyKey == toKey }) {
            is DrawerSourceSlot.GroupFeed -> targetSlot.groupId
            is DrawerSourceSlot.RootFeed -> targetSlot.feed.id
            else -> {
              val feedId = toKey.extractFeedId()
              resolveGroupIdFromFeedKey(toKey) ?: findFeedGroupId(tree, feedId) ?: feedId
            }
          }
        }
        else -> return MoveSourceSlotResult(tree, null)
      }
    val toIndex = tree.topLevelSources.indexOfFirst { it.id == targetRootId }
    if (toIndex == -1 || toIndex == fromIndex) return MoveSourceSlotResult(tree, null)
    if (movingDown && fromIndex >= toIndex) return MoveSourceSlotResult(tree, null)
    if (!movingDown && fromIndex <= toIndex) return MoveSourceSlotResult(tree, null)

    val updatedRoot = tree.topLevelSources.toMutableList()
    val item = updatedRoot.removeAt(fromIndex)
    updatedRoot.add(toIndex, item)
    return MoveSourceSlotResult(tree.copy(topLevelSources = updatedRoot), null)
  }

  if (!fromKey.isFeedKey()) return MoveSourceSlotResult(tree, fromGroupId)
  val draggedFeedId = fromKey.extractFeedId()
  val resolvedFromGroupId =
    fromGroupId
      ?: when (val sourceSlot = slots.firstOrNull { it.lazyKey == fromKey }) {
        is DrawerSourceSlot.GroupFeed -> sourceSlot.groupId
        is DrawerSourceSlot.RootFeed -> null
        else -> resolveGroupIdFromFeedKey(fromKey) ?: findFeedGroupId(tree, draggedFeedId)
      }
  val draggedFeed =
    findFeed(tree, draggedFeedId, resolvedFromGroupId)
      ?: return MoveSourceSlotResult(tree, resolvedFromGroupId)
  val withoutDragged = removeFeedFromScope(tree, draggedFeedId, resolvedFromGroupId)

  return when {
    toKey.isFeedKey() -> {
      val targetFeedId = toKey.extractFeedId()
      val targetGroupId =
        when (val targetSlot = slots.firstOrNull { it.lazyKey == toKey }) {
          is DrawerSourceSlot.GroupFeed -> targetSlot.groupId
          is DrawerSourceSlot.RootFeed -> null
          else -> resolveGroupIdFromFeedKey(toKey) ?: findFeedGroupId(withoutDragged, targetFeedId)
        }
      if (targetGroupId != null) {
        if (
          targetGroupId != resolvedFromGroupId &&
            groupContainsFeed(tree, targetGroupId, draggedFeedId)
        ) {
          return MoveSourceSlotResult(tree, resolvedFromGroupId)
        }
        val targetFeeds = withoutDragged.expandedGroupFeeds[targetGroupId].orEmpty()
        val targetIdx = targetFeeds.indexOfFirst { it.id == targetFeedId }
        if (targetIdx == -1) return MoveSourceSlotResult(tree, resolvedFromGroupId)
        val insertIdx =
          if (movingDown) (targetIdx + 1).coerceAtMost(targetFeeds.size) else targetIdx
        MoveSourceSlotResult(
          tree = insertFeedIntoGroup(withoutDragged, draggedFeed, targetGroupId, insertIdx),
          movedFeedGroupId = targetGroupId,
        )
      } else {
        if (resolvedFromGroupId != null && findFeedGroupId(withoutDragged, draggedFeedId) != null) {
          return MoveSourceSlotResult(tree, resolvedFromGroupId)
        }
        val targetIdx =
          withoutDragged.topLevelSources.indexOfFirst { it is Feed && it.id == targetFeedId }
        if (targetIdx == -1) return MoveSourceSlotResult(tree, resolvedFromGroupId)
        val insertIdx =
          if (movingDown) {
            (targetIdx + 1).coerceAtMost(withoutDragged.topLevelSources.size)
          } else {
            targetIdx
          }
        MoveSourceSlotResult(
          tree = insertFeedAtRoot(withoutDragged, draggedFeed, insertIdx),
          movedFeedGroupId = null,
        )
      }
    }
    toKey.isGroupKey() -> {
      val targetGroupId = toKey.removePrefix(GroupKeyPrefix)
      val targetGroupIndex =
        withoutDragged.topLevelSources.indexOfFirst { it is FeedGroup && it.id == targetGroupId }
      if (targetGroupIndex == -1) return MoveSourceSlotResult(tree, resolvedFromGroupId)
      val isExpanded =
        targetGroupId in expandedGroupIds && tree.expandedGroupFeeds.containsKey(targetGroupId)
      if (isExpanded && movingDown) {
        if (
          targetGroupId != resolvedFromGroupId &&
            groupContainsFeed(tree, targetGroupId, draggedFeedId)
        ) {
          return MoveSourceSlotResult(tree, resolvedFromGroupId)
        }
        MoveSourceSlotResult(
          tree = insertFeedIntoGroup(withoutDragged, draggedFeed, targetGroupId, index = 0),
          movedFeedGroupId = targetGroupId,
        )
      } else {
        if (resolvedFromGroupId != null && findFeedGroupId(withoutDragged, draggedFeedId) != null) {
          return MoveSourceSlotResult(tree, resolvedFromGroupId)
        }
        val insertIdx =
          if (movingDown) {
            (targetGroupIndex + 1).coerceAtMost(withoutDragged.topLevelSources.size)
          } else {
            targetGroupIndex
          }
        MoveSourceSlotResult(
          tree = insertFeedAtRoot(withoutDragged, draggedFeed, insertIdx),
          movedFeedGroupId = null,
        )
      }
    }
    else -> MoveSourceSlotResult(tree, resolvedFromGroupId)
  }
}

internal fun dropFeedIntoGroup(
  tree: DrawerSourceTreeState,
  feedId: String,
  targetGroupId: String,
  fromGroupId: String? = findFeedGroupId(tree, feedId),
): DrawerSourceTreeState {
  if (fromGroupId != targetGroupId && groupContainsFeed(tree, targetGroupId, feedId)) return tree
  val feed = findFeed(tree, feedId, fromGroupId) ?: return tree
  val withoutDragged = removeFeedFromScope(tree, feedId, fromGroupId)
  return insertFeedIntoGroup(withoutDragged, feed, targetGroupId, index = 0)
}

internal fun tryDropFeedOntoGroupHeader(
  tree: DrawerSourceTreeState,
  draggedFeedId: String,
  hoveredGroupId: String,
  currentFeedGroupId: String?,
): DrawerSourceTreeState? {
  val targetGroup =
    tree.topLevelSources.filterIsInstance<FeedGroup>().find { it.id == hoveredGroupId }
  val alreadyInTargetGroup =
    hoveredGroupId == currentFeedGroupId ||
      (targetGroup != null && draggedFeedId in targetGroup.feedIds) ||
      tree.expandedGroupFeeds[hoveredGroupId].orEmpty().any { it.id == draggedFeedId }
  if (alreadyInTargetGroup) return null
  val droppedTree =
    dropFeedIntoGroup(
      tree = tree,
      feedId = draggedFeedId,
      targetGroupId = hoveredGroupId,
      fromGroupId = currentFeedGroupId,
    )
  return if (droppedTree != tree) droppedTree else null
}

internal fun outdentLastChildToRoot(
  tree: DrawerSourceTreeState,
  feedId: String,
  groupId: String,
): DrawerSourceTreeState {
  val feed = tree.expandedGroupFeeds[groupId]?.find { it.id == feedId } ?: return tree
  val withoutDragged = removeFeedFromScope(tree, feedId, groupId)
  if (findFeedGroupId(withoutDragged, feedId) != null) return tree
  val groupIndex =
    withoutDragged.topLevelSources.indexOfFirst { it is FeedGroup && it.id == groupId }
  if (groupIndex == -1) return tree
  return insertFeedAtRoot(withoutDragged, feed, groupIndex + 1)
}

internal fun indentRootFeedAfterGroup(
  tree: DrawerSourceTreeState,
  feedId: String,
  precedingExpandedGroupId: String,
): DrawerSourceTreeState {
  if (groupContainsFeed(tree, precedingExpandedGroupId, feedId)) return tree
  val feed = tree.topLevelSources.filterIsInstance<Feed>().find { it.id == feedId } ?: return tree
  val withoutDragged = removeFeedFromScope(tree, feedId, fromGroupId = null)
  val targetListSize = withoutDragged.expandedGroupFeeds[precedingExpandedGroupId]?.size ?: 0
  return insertFeedIntoGroup(withoutDragged, feed, precedingExpandedGroupId, targetListSize)
}

internal fun tryHorizontalIndentOrOutdent(
  tree: DrawerSourceTreeState,
  draggedFeedId: String,
  currentGroupId: String?,
  effectiveExpandedIds: Set<String>,
  deltaX: Float,
  indentThresholdPx: Float,
): MoveSourceSlotResult? {
  if (currentGroupId != null && deltaX <= -indentThresholdPx) {
    val groupFeeds = tree.expandedGroupFeeds[currentGroupId].orEmpty()
    if (groupFeeds.lastOrNull()?.id == draggedFeedId) {
      val updated = outdentLastChildToRoot(tree, draggedFeedId, currentGroupId)
      if (updated != tree) {
        return MoveSourceSlotResult(tree = updated, movedFeedGroupId = null)
      }
    }
  } else if (currentGroupId == null && deltaX >= indentThresholdPx) {
    val precedingExpandedGroupId =
      findPrecedingExpandedGroupId(tree, draggedFeedId, effectiveExpandedIds)
    if (precedingExpandedGroupId != null) {
      val updated = indentRootFeedAfterGroup(tree, draggedFeedId, precedingExpandedGroupId)
      if (updated != tree) {
        return MoveSourceSlotResult(tree = updated, movedFeedGroupId = precedingExpandedGroupId)
      }
    }
  }
  return null
}

internal fun buildSourcesTreeMutation(
  preDragTree: DrawerSourceTreeState,
  finalTree: DrawerSourceTreeState,
  draggedFeedId: String?,
  initialFeedGroupId: String?,
  finalFeedGroupId: String?,
  droppedOnGroupHeader: Boolean,
  hadOrderChange: Boolean,
  currentSortOrder: FeedsOrderBy,
): SourcesTreeMutation? {
  val rootOrderChanged =
    preDragTree.topLevelSources.map { it.id } != finalTree.topLevelSources.map { it.id }
  val allGroupIds = preDragTree.expandedGroupFeeds.keys + finalTree.expandedGroupFeeds.keys
  val changedGroupIds =
    allGroupIds.filter { groupId ->
      preDragTree.expandedGroupFeeds[groupId].orEmpty().map { it.id } !=
        finalTree.expandedGroupFeeds[groupId].orEmpty().map { it.id }
    }
  val membershipChanged = draggedFeedId != null && initialFeedGroupId != finalFeedGroupId

  if (!rootOrderChanged && changedGroupIds.isEmpty() && !membershipChanged) {
    return null
  }

  val switchToCustomSort =
    when {
      droppedOnGroupHeader && !hadOrderChange && currentSortOrder != FeedsOrderBy.Custom -> false
      hadOrderChange || rootOrderChanged || changedGroupIds.isNotEmpty() -> true
      membershipChanged && !droppedOnGroupHeader -> true
      else -> currentSortOrder == FeedsOrderBy.Custom
    }

  val affectedBefore =
    changedGroupIds.associateWith { preDragTree.expandedGroupFeeds[it].orEmpty() }
  val affectedAfter = changedGroupIds.associateWith { finalTree.expandedGroupFeeds[it].orEmpty() }

  val membershipMove =
    if (membershipChanged) {
      GroupMembershipMove(
        feedId = draggedFeedId,
        fromGroupId = initialFeedGroupId,
        toGroupId = finalFeedGroupId,
        insertAtTopOfTargetGroup = droppedOnGroupHeader && finalFeedGroupId != null,
      )
    } else {
      null
    }

  return SourcesTreeMutation(
    switchToCustomSort = switchToCustomSort,
    visibleRootBefore = preDragTree.topLevelSources,
    visibleRootAfter = finalTree.topLevelSources,
    affectedGroupFeedsBefore = affectedBefore,
    affectedGroupFeedsAfter = affectedAfter,
    groupMembershipChange = membershipMove,
  )
}

private fun removeFeedFromScope(
  tree: DrawerSourceTreeState,
  feedId: String,
  fromGroupId: String?,
): DrawerSourceTreeState {
  return if (fromGroupId != null) {
    val existingFeeds = tree.expandedGroupFeeds[fromGroupId]
    val removedFeed = existingFeeds?.firstOrNull { it.id == feedId }
    val remainingFeeds = existingFeeds?.filterNot { it.id == feedId }
    val updatedRoot =
      tree.topLevelSources.map { source ->
        if (source is FeedGroup && source.id == fromGroupId && feedId in source.feedIds) {
          val updatedIds = source.feedIds.filterNot { it == feedId }
          when {
            updatedIds.isEmpty() -> {
              source.copy(
                feedIds = emptyList(),
                feedHomepageLinks = emptyList(),
                feedIconLinks = emptyList(),
                feedShowFavIconSettings = emptyList(),
                numberOfUnreadPosts = 0L,
              )
            }
            remainingFeeds != null -> {
              val previewFeeds = remainingFeeds.take(MaxGroupIconPreviewCount)
              source.copy(
                feedIds = updatedIds,
                feedHomepageLinks = previewFeeds.map { it.homepageLink },
                feedIconLinks = previewFeeds.map { it.icon },
                feedShowFavIconSettings = previewFeeds.map { it.showFeedFavIcon },
                numberOfUnreadPosts =
                  (source.numberOfUnreadPosts - (removedFeed?.numberOfUnreadPosts ?: 0L))
                    .coerceAtLeast(0L),
              )
            }
            else -> source.copy(feedIds = updatedIds)
          }
        } else {
          source
        }
      }
    val updatedExpanded = tree.expandedGroupFeeds.toMutableMap()
    if (remainingFeeds != null) {
      updatedExpanded[fromGroupId] = remainingFeeds
    }
    DrawerSourceTreeState(topLevelSources = updatedRoot, expandedGroupFeeds = updatedExpanded)
  } else {
    val updatedRoot = tree.topLevelSources.filterNot { it is Feed && it.id == feedId }
    tree.copy(topLevelSources = updatedRoot)
  }
}

private fun insertFeedAtRoot(
  tree: DrawerSourceTreeState,
  feed: Feed,
  index: Int,
): DrawerSourceTreeState {
  val updatedRoot = tree.topLevelSources.toMutableList()
  updatedRoot.add(index.coerceIn(0, updatedRoot.size), feed)
  return tree.copy(topLevelSources = updatedRoot)
}

private fun insertFeedIntoGroup(
  tree: DrawerSourceTreeState,
  feed: Feed,
  groupId: String,
  index: Int,
): DrawerSourceTreeState {
  val updatedExpanded = tree.expandedGroupFeeds.toMutableMap()
  val existingFeeds = updatedExpanded[groupId]
  val nextFeeds =
    if (existingFeeds != null) {
      existingFeeds.toMutableList().apply {
        removeAll { it.id == feed.id }
        add(index.coerceIn(0, size), feed)
      }
    } else {
      null
    }
  if (nextFeeds != null) {
    updatedExpanded[groupId] = nextFeeds
  }

  val updatedRoot =
    tree.topLevelSources.map { source ->
      if (source is FeedGroup && source.id == groupId) {
        val wasAlreadyInGroup = feed.id in source.feedIds
        val updatedIds = source.feedIds.toMutableList()
        updatedIds.remove(feed.id)
        val insertIndex = index.coerceIn(0, updatedIds.size)
        updatedIds.add(insertIndex, feed.id)
        val updatedUnread =
          if (wasAlreadyInGroup) {
            source.numberOfUnreadPosts
          } else {
            source.numberOfUnreadPosts + feed.numberOfUnreadPosts
          }
        if (nextFeeds != null) {
          val previewFeeds = nextFeeds.take(MaxGroupIconPreviewCount)
          source.copy(
            feedIds = updatedIds,
            feedHomepageLinks = previewFeeds.map { it.homepageLink },
            feedIconLinks = previewFeeds.map { it.icon },
            feedShowFavIconSettings = previewFeeds.map { it.showFeedFavIcon },
            numberOfUnreadPosts = updatedUnread,
          )
        } else if (!wasAlreadyInGroup) {
          val updatedHomepages = source.feedHomepageLinks.toMutableList()
          val updatedIcons = source.feedIconLinks.toMutableList()
          val updatedFavIconFlags = source.feedShowFavIconSettings.toMutableList()
          updatedHomepages.add(insertIndex.coerceIn(0, updatedHomepages.size), feed.homepageLink)
          updatedIcons.add(insertIndex.coerceIn(0, updatedIcons.size), feed.icon)
          updatedFavIconFlags.add(
            insertIndex.coerceIn(0, updatedFavIconFlags.size),
            feed.showFeedFavIcon,
          )
          source.copy(
            feedIds = updatedIds,
            feedHomepageLinks = updatedHomepages.take(MaxGroupIconPreviewCount),
            feedIconLinks = updatedIcons.take(MaxGroupIconPreviewCount),
            feedShowFavIconSettings = updatedFavIconFlags.take(MaxGroupIconPreviewCount),
            numberOfUnreadPosts = updatedUnread,
          )
        } else {
          source.copy(feedIds = updatedIds, numberOfUnreadPosts = updatedUnread)
        }
      } else {
        source
      }
    }
  return DrawerSourceTreeState(topLevelSources = updatedRoot, expandedGroupFeeds = updatedExpanded)
}

private const val MaxGroupIconPreviewCount = 4
