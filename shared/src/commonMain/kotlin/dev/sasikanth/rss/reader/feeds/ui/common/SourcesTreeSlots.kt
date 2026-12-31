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

import androidx.compose.runtime.Immutable
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.Source

@Immutable
internal sealed interface DrawerSourceSlot {
  val lazyKey: String
  val contentType: String

  @Immutable
  data class Group(val group: FeedGroup, val hasVisibleChildren: Boolean = false) :
    DrawerSourceSlot {
    override val lazyKey: String = "$GroupKeyPrefix${group.id}"
    override val contentType: String = "FeedGroupItem"
  }

  @Immutable
  data class GroupFeed(
    val groupId: String,
    val feed: Feed,
    override val lazyKey: String = "$FeedKeyPrefix${feed.id}",
    val isLastInGroup: Boolean = false,
  ) : DrawerSourceSlot {
    override val contentType: String = "FeedListItem"
  }

  @Immutable
  data class RootFeed(val feed: Feed, override val lazyKey: String = "$FeedKeyPrefix${feed.id}") :
    DrawerSourceSlot {
    override val contentType: String = "FeedListItem"
  }
}

@Immutable
internal data class DrawerSourceTreeState(
  val topLevelSources: List<Source>,
  val expandedGroupFeeds: Map<String, List<Feed>>,
)

internal data class DragStartTarget(
  val source: Source?,
  val feedId: String?,
  val feedGroupId: String?,
  val expandedGroupIdToCollapse: String?,
)

internal fun resolveDragStartTarget(
  key: String,
  slot: DrawerSourceSlot?,
  tree: DrawerSourceTreeState,
  expandedGroupIds: Set<String>,
): DragStartTarget? {
  return when (slot) {
    is DrawerSourceSlot.Group -> {
      DragStartTarget(
        source = slot.group,
        feedId = null,
        feedGroupId = null,
        expandedGroupIdToCollapse = slot.group.id.takeIf { it in expandedGroupIds },
      )
    }
    is DrawerSourceSlot.GroupFeed -> {
      if (slot.groupId !in expandedGroupIds || findFeed(tree, slot.feed.id, slot.groupId) == null) {
        return null
      }
      DragStartTarget(
        source = slot.feed,
        feedId = slot.feed.id,
        feedGroupId = slot.groupId,
        expandedGroupIdToCollapse = null,
      )
    }
    is DrawerSourceSlot.RootFeed -> {
      DragStartTarget(
        source = slot.feed,
        feedId = slot.feed.id,
        feedGroupId = null,
        expandedGroupIdToCollapse = null,
      )
    }
    null -> {
      when {
        key.isGroupKey() -> {
          val groupId = key.removePrefix(GroupKeyPrefix)
          DragStartTarget(
            source = tree.topLevelSources.filterIsInstance<FeedGroup>().find { it.id == groupId },
            feedId = null,
            feedGroupId = null,
            expandedGroupIdToCollapse = groupId.takeIf { it in expandedGroupIds },
          )
        }
        key.isFeedKey() -> {
          val feedId = key.extractFeedId()
          val groupId = resolveGroupIdFromFeedKey(key) ?: findFeedGroupId(tree, feedId)
          if (groupId != null && groupId !in expandedGroupIds) {
            return null
          }
          DragStartTarget(
            source = findFeed(tree, feedId, groupId),
            feedId = feedId,
            feedGroupId = groupId,
            expandedGroupIdToCollapse = null,
          )
        }
        else -> {
          DragStartTarget(
            source = null,
            feedId = null,
            feedGroupId = null,
            expandedGroupIdToCollapse = null,
          )
        }
      }
    }
  }
}

internal fun buildDrawerSourceSlots(
  tree: DrawerSourceTreeState,
  expandedGroupIds: Set<String>,
  collapsingDraggedGroupId: String? = null,
  groupFeedsProvider: (groupId: String, isExpanded: Boolean, liveFeeds: List<Feed>?) -> List<Feed>,
): List<DrawerSourceSlot> = buildList {
  val liveFeedIds = HashSet<String>()
  tree.topLevelSources.forEach { source ->
    when (source) {
      is Feed -> liveFeedIds.add(source.id)
      is FeedGroup -> {
        val isExpanded =
          source.feedIds.isNotEmpty() &&
            source.id in expandedGroupIds &&
            source.id != collapsingDraggedGroupId
        if (isExpanded) {
          tree.expandedGroupFeeds[source.id].orEmpty().forEach { feed -> liveFeedIds.add(feed.id) }
        }
      }
    }
  }

  val seenKeys = HashSet<String>()
  tree.topLevelSources.forEach { source ->
    when (source) {
      is FeedGroup -> {
        val groupKey = "$GroupKeyPrefix${source.id}"
        val shouldAddGroup = seenKeys.add(groupKey)
        val canExpand = source.feedIds.isNotEmpty()
        val isTemporarilyCollapsed = source.id == collapsingDraggedGroupId
        val isExpanded = canExpand && source.id in expandedGroupIds && !isTemporarilyCollapsed
        val children =
          when {
            isTemporarilyCollapsed -> emptyList()
            isExpanded -> groupFeedsProvider(source.id, true, tree.expandedGroupFeeds[source.id])
            else -> {
              groupFeedsProvider(source.id, false, tree.expandedGroupFeeds[source.id]).filterNot {
                it.id in liveFeedIds
              }
            }
          }
        val childEntries = buildList {
          children.forEach { feed ->
            val primaryKey = "$FeedKeyPrefix${feed.id}"
            val key =
              when {
                seenKeys.add(primaryKey) -> primaryKey
                else -> {
                  val scopedKey = "$FeedKeyPrefix${source.id}:${feed.id}"
                  if (seenKeys.add(scopedKey)) scopedKey else return@forEach
                }
              }
            add(key to feed)
          }
        }
        if (shouldAddGroup) {
          add(DrawerSourceSlot.Group(source, hasVisibleChildren = childEntries.isNotEmpty()))
        }
        childEntries.forEachIndexed { index, (key, feed) ->
          add(
            DrawerSourceSlot.GroupFeed(
              groupId = source.id,
              feed = feed,
              lazyKey = key,
              isLastInGroup = index == childEntries.lastIndex,
            )
          )
        }
      }
      is Feed -> {
        val primaryKey = "$FeedKeyPrefix${source.id}"
        val key =
          when {
            seenKeys.add(primaryKey) -> primaryKey
            else -> {
              val rootKey = "${FeedKeyPrefix}root:${source.id}"
              if (seenKeys.add(rootKey)) rootKey else return@forEach
            }
          }
        add(DrawerSourceSlot.RootFeed(source, lazyKey = key))
      }
    }
  }
}

internal fun buildVisualSlotKeys(
  tree: DrawerSourceTreeState,
  expandedGroupIds: Set<String>,
): List<String> = buildList {
  val seenKeys = HashSet<String>()
  tree.topLevelSources.forEach { source ->
    when (source) {
      is FeedGroup -> {
        val groupKey = "$GroupKeyPrefix${source.id}"
        if (seenKeys.add(groupKey)) {
          add(groupKey)
        }
        if (source.id in expandedGroupIds) {
          tree.expandedGroupFeeds[source.id].orEmpty().forEach { feed ->
            val primaryKey = "$FeedKeyPrefix${feed.id}"
            val key =
              when {
                seenKeys.add(primaryKey) -> primaryKey
                else -> {
                  val scopedKey = "$FeedKeyPrefix${source.id}:${feed.id}"
                  if (seenKeys.add(scopedKey)) scopedKey else return@forEach
                }
              }
            add(key)
          }
        }
      }
      is Feed -> {
        val primaryKey = "$FeedKeyPrefix${source.id}"
        val key =
          when {
            seenKeys.add(primaryKey) -> primaryKey
            else -> {
              val rootKey = "${FeedKeyPrefix}root:${source.id}"
              if (seenKeys.add(rootKey)) rootKey else return@forEach
            }
          }
        add(key)
      }
    }
  }
}

internal fun findFeedLazyKey(
  tree: DrawerSourceTreeState,
  expandedGroupIds: Set<String>,
  feedId: String,
  groupId: String?,
): String? {
  val slots =
    buildDrawerSourceSlots(
      tree = tree,
      expandedGroupIds = expandedGroupIds,
      groupFeedsProvider = { _, isExpanded, liveFeeds ->
        if (isExpanded) liveFeeds.orEmpty() else emptyList()
      },
    )
  return slots
    .firstOrNull { slot ->
      when (slot) {
        is DrawerSourceSlot.GroupFeed -> slot.groupId == groupId && slot.feed.id == feedId
        is DrawerSourceSlot.RootFeed -> groupId == null && slot.feed.id == feedId
        is DrawerSourceSlot.Group -> false
      }
    }
    ?.lazyKey
}

internal fun findFeed(
  tree: DrawerSourceTreeState,
  feedId: String,
  fromGroupId: String? = null,
): Feed? {
  if (fromGroupId != null) {
    tree.expandedGroupFeeds[fromGroupId]
      ?.firstOrNull { it.id == feedId }
      ?.let {
        return it
      }
  }
  tree.topLevelSources.forEach { source ->
    if (source is Feed && source.id == feedId) return source
  }
  tree.expandedGroupFeeds.values.forEach { feeds ->
    feeds.forEach { feed -> if (feed.id == feedId) return feed }
  }
  return null
}

internal fun groupContainsFeed(
  tree: DrawerSourceTreeState,
  groupId: String,
  feedId: String,
): Boolean {
  if (tree.expandedGroupFeeds[groupId].orEmpty().any { it.id == feedId }) return true
  return tree.topLevelSources.any { source ->
    source is FeedGroup && source.id == groupId && feedId in source.feedIds
  }
}

internal fun findFeedGroupId(tree: DrawerSourceTreeState, feedId: String): String? {
  tree.expandedGroupFeeds.forEach { (groupId, feeds) ->
    if (feeds.any { it.id == feedId }) return groupId
  }
  return tree.topLevelSources
    .firstOrNull { source -> source is FeedGroup && feedId in source.feedIds }
    ?.id
}

internal fun findPrecedingExpandedGroupId(
  tree: DrawerSourceTreeState,
  feedId: String,
  expandedGroupIds: Set<String>,
): String? {
  val index = tree.topLevelSources.indexOfFirst { it is Feed && it.id == feedId }
  if (index <= 0) return null
  val previous = tree.topLevelSources[index - 1]
  return if (
    previous is FeedGroup &&
      previous.id in expandedGroupIds &&
      tree.expandedGroupFeeds.containsKey(previous.id)
  ) {
    previous.id
  } else {
    null
  }
}

internal fun mergeAutoExpandedGroupFeeds(
  tree: DrawerSourceTreeState,
  autoExpandedGroupIds: Set<String>,
  expandedGroupFeeds: Map<String, List<Feed>>,
): DrawerSourceTreeState {
  var updatedExpanded: MutableMap<String, List<Feed>>? = null
  autoExpandedGroupIds.forEach { groupId ->
    if (groupId !in tree.expandedGroupFeeds) {
      expandedGroupFeeds[groupId]?.let { loadedFeeds ->
        val target =
          updatedExpanded ?: tree.expandedGroupFeeds.toMutableMap().also { updatedExpanded = it }
        target[groupId] = loadedFeeds
      }
    }
  }
  return if (updatedExpanded != null) {
    tree.copy(expandedGroupFeeds = updatedExpanded)
  } else {
    tree
  }
}

internal fun String.isGroupKey(): Boolean = startsWith(GroupKeyPrefix)

internal fun String.isFeedKey(): Boolean = startsWith(FeedKeyPrefix)

internal fun String.extractFeedId(): String = removePrefix(FeedKeyPrefix).substringAfterLast(':')

internal fun resolveGroupIdFromFeedKey(key: String): String? {
  val body = key.removePrefix(FeedKeyPrefix)
  val separatorIndex = body.lastIndexOf(':')
  if (separatorIndex <= 0) return null
  val prefix = body.substring(0, separatorIndex)
  return if (prefix == "root") null else prefix
}

internal const val GroupKeyPrefix = "Group:"
internal const val FeedKeyPrefix = "Feed:"
