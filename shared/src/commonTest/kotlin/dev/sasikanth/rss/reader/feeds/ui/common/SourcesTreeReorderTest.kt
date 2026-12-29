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

import androidx.compose.ui.graphics.Color
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.data.repository.FeedsOrderBy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class SourcesTreeReorderTest {

  private val now = Instant.fromEpochMilliseconds(1_700_000_000_000L)

  private fun feed(id: String, name: String = id) =
    Feed(
      id = id,
      name = name,
      icon = "",
      description = "",
      link = "https://example.com/$id",
      homepageLink = "https://example.com/$id",
      createdAt = now,
      pinnedAt = null,
    )

  private fun group(id: String, feedIds: List<String> = emptyList()) =
    FeedGroup(
      id = id,
      name = id,
      feedIds = feedIds,
      feedHomepageLinks = emptyList(),
      feedIconLinks = emptyList(),
      feedShowFavIconSettings = emptyList(),
      createdAt = now,
      updatedAt = now,
      pinnedAt = null,
    )

  @Test
  fun rootInterleavedReorderingMovesGroupsAndFeeds() {
    val g1 = group("g1")
    val f1 = feed("f1")
    val g2 = group("g2")
    val tree =
      DrawerSourceTreeState(topLevelSources = listOf(g1, f1, g2), expandedGroupFeeds = emptyMap())

    val moved =
      moveSourceSlot(tree, emptySet(), fromKey = "Feed:f1", toKey = "Group:g1", movingDown = false)
    assertEquals(listOf("f1", "g1", "g2"), moved.topLevelSources.map { it.id })

    val movedGroup =
      moveSourceSlot(moved, emptySet(), fromKey = "Group:g2", toKey = "Feed:f1", movingDown = false)
    assertEquals(listOf("g2", "f1", "g1"), movedGroup.topLevelSources.map { it.id })
  }

  @Test
  fun movingFeedIntoExpandedGroupAndBetweenChildrenUsesStableFeedKey() {
    val fA = feed("fA")
    val fB = feed("fB")
    val fRoot = feed("fRoot")
    val g1 = group("g1", feedIds = listOf("fA", "fB"))
    val tree =
      DrawerSourceTreeState(
        topLevelSources = listOf(g1, fRoot),
        expandedGroupFeeds = mapOf("g1" to listOf(fA, fB)),
      )

    val entered =
      moveSourceSlot(
        tree = tree,
        expandedGroupIds = setOf("g1"),
        fromKey = "Feed:fRoot",
        toKey = "Feed:fB",
        movingDown = false,
      )
    assertEquals(listOf("g1"), entered.topLevelSources.map { it.id })
    assertEquals(listOf("fA", "fRoot", "fB"), entered.expandedGroupFeeds["g1"]?.map { it.id })
    assertEquals(
      listOf("fA", "fRoot", "fB"),
      (entered.topLevelSources.first() as FeedGroup).feedIds,
    )
  }

  @Test
  fun dropFeedOntoCollapsedGroupPrependsToTop() {
    val f1 = feed("f1")
    val g1 = group("g1", feedIds = listOf("existing"))
    val tree =
      DrawerSourceTreeState(topLevelSources = listOf(g1, f1), expandedGroupFeeds = emptyMap())

    val dropped = dropFeedIntoGroup(tree, feedId = "f1", targetGroupId = "g1")
    assertEquals(listOf("g1"), dropped.topLevelSources.map { it.id })
    assertEquals(listOf("f1", "existing"), (dropped.topLevelSources.first() as FeedGroup).feedIds)
  }

  @Test
  fun horizontalOutdentAndIndentAtExpandedGroupBoundary() {
    val fA = feed("fA")
    val fB = feed("fB")
    val g1 = group("g1", feedIds = listOf("fA", "fB"))
    val tree =
      DrawerSourceTreeState(
        topLevelSources = listOf(g1),
        expandedGroupFeeds = mapOf("g1" to listOf(fA, fB)),
      )

    val outdented = outdentLastChildToRoot(tree, feedId = "fB", groupId = "g1")
    assertEquals(listOf("g1", "fB"), outdented.topLevelSources.map { it.id })
    assertEquals(listOf("fA"), outdented.expandedGroupFeeds["g1"]?.map { it.id })

    val reindented =
      indentRootFeedAfterGroup(outdented, feedId = "fB", precedingExpandedGroupId = "g1")
    assertEquals(listOf("g1"), reindented.topLevelSources.map { it.id })
    assertEquals(listOf("fA", "fB"), reindented.expandedGroupFeeds["g1"]?.map { it.id })
  }

  @Test
  fun draggingGroupOverAnotherGroupsChildNeverNestsGroups() {
    val fA = feed("fA")
    val g1 = group("g1", feedIds = listOf("fA"))
    val g2 = group("g2")
    val tree =
      DrawerSourceTreeState(
        topLevelSources = listOf(g1, g2),
        expandedGroupFeeds = mapOf("g1" to listOf(fA)),
      )

    val moved =
      moveSourceSlot(
        tree = tree,
        expandedGroupIds = setOf("g1"),
        fromKey = "Group:g2",
        toKey = "Feed:fA",
        movingDown = false,
      )
    assertEquals(listOf("g2", "g1"), moved.topLevelSources.map { it.id })
    assertEquals(listOf("fA"), moved.expandedGroupFeeds["g1"]?.map { it.id })
  }

  @Test
  fun buildSourcesTreeMutationDoesNotSwitchSortWhenFilingOntoCollapsedGroupInAlphabetical() {
    val f1 = feed("f1")
    val g1 = group("g1")
    val preDrag =
      DrawerSourceTreeState(topLevelSources = listOf(g1, f1), expandedGroupFeeds = emptyMap())
    val postDrag = dropFeedIntoGroup(preDrag, feedId = "f1", targetGroupId = "g1")

    val mutation =
      buildSourcesTreeMutation(
        preDragTree = preDrag,
        finalTree = postDrag,
        draggedFeedId = "f1",
        initialFeedGroupId = null,
        finalFeedGroupId = "g1",
        droppedOnGroupHeader = true,
        hadOrderChange = false,
        currentSortOrder = FeedsOrderBy.Alphabetical,
      )

    assertNotNull(mutation)
    assertFalse(mutation.switchToCustomSort)
    assertEquals("g1", mutation.groupMembershipChange?.toGroupId)
    assertTrue(mutation.groupMembershipChange?.insertAtTopOfTargetGroup == true)
  }

  @Test
  fun buildSourcesTreeMutationSwitchesToCustomOnReorder() {
    val f1 = feed("f1")
    val f2 = feed("f2")
    val preDrag =
      DrawerSourceTreeState(topLevelSources = listOf(f1, f2), expandedGroupFeeds = emptyMap())
    val postDrag =
      DrawerSourceTreeState(topLevelSources = listOf(f2, f1), expandedGroupFeeds = emptyMap())

    val mutation =
      buildSourcesTreeMutation(
        preDragTree = preDrag,
        finalTree = postDrag,
        draggedFeedId = "f1",
        initialFeedGroupId = null,
        finalFeedGroupId = null,
        droppedOnGroupHeader = false,
        hadOrderChange = true,
        currentSortOrder = FeedsOrderBy.Latest,
      )

    assertNotNull(mutation)
    assertTrue(mutation.switchToCustomSort)
    assertNull(mutation.groupMembershipChange)
  }

  @Test
  fun moveSourceSlotIsIdempotentForRepeatedDirectionSwap() {
    val g1 = group("g1")
    val g2 = group("g2")
    val f1 = feed("f1")
    val f2 = feed("f2")

    val groupTree =
      DrawerSourceTreeState(topLevelSources = listOf(g1, g2), expandedGroupFeeds = emptyMap())
    val groupMovedOnce =
      moveSourceSlot(
        groupTree,
        emptySet(),
        fromKey = "Group:g2",
        toKey = "Group:g1",
        movingDown = false,
      )
    val groupMovedTwice =
      moveSourceSlot(
        groupMovedOnce,
        emptySet(),
        fromKey = "Group:g2",
        toKey = "Group:g1",
        movingDown = false,
      )
    assertEquals(listOf("g2", "g1"), groupMovedOnce.topLevelSources.map { it.id })
    assertEquals(groupMovedOnce, groupMovedTwice)

    val feedTree =
      DrawerSourceTreeState(topLevelSources = listOf(f1, f2), expandedGroupFeeds = emptyMap())
    val feedMovedOnce =
      moveSourceSlot(
        feedTree,
        emptySet(),
        fromKey = "Feed:f1",
        toKey = "Feed:f2",
        movingDown = true,
      )
    val feedMovedTwice =
      moveSourceSlot(
        feedMovedOnce,
        emptySet(),
        fromKey = "Feed:f1",
        toKey = "Feed:f2",
        movingDown = true,
      )
    assertEquals(listOf("f2", "f1"), feedMovedOnce.topLevelSources.map { it.id })
    assertEquals(feedMovedOnce, feedMovedTwice)
  }

  @Test
  fun buildSourcesTreeMutationReturnsNullWhenAutoExpandedGroupHasNoChanges() {
    val fA = feed("fA")
    val fB = feed("fB")
    val g1 = group("g1", feedIds = listOf("fA"))
    val g2 = group("g2", feedIds = listOf("fB"))
    val tree =
      DrawerSourceTreeState(
        topLevelSources = listOf(g1, g2),
        expandedGroupFeeds = mapOf("g1" to listOf(fA), "g2" to listOf(fB)),
      )

    val mutation =
      buildSourcesTreeMutation(
        preDragTree = tree,
        finalTree = tree,
        draggedFeedId = "fA",
        initialFeedGroupId = "g1",
        finalFeedGroupId = "g1",
        droppedOnGroupHeader = false,
        hadOrderChange = false,
        currentSortOrder = FeedsOrderBy.Custom,
      )

    assertNull(mutation)
  }

  @Test
  fun findFeedGroupIdFindsFeedDroppedIntoCollapsedGroup() {
    val f1 = feed("f1")
    val g1 = group("g1", feedIds = listOf("existing"))
    val fromRootTree =
      DrawerSourceTreeState(topLevelSources = listOf(g1, f1), expandedGroupFeeds = emptyMap())

    val droppedFromRoot = dropFeedIntoGroup(fromRootTree, feedId = "f1", targetGroupId = "g1")
    val finalRootDropGroupId = findFeedGroupId(droppedFromRoot, "f1")
    assertEquals("g1", finalRootDropGroupId)

    val rootDropMutation =
      buildSourcesTreeMutation(
        preDragTree = fromRootTree,
        finalTree = droppedFromRoot,
        draggedFeedId = "f1",
        initialFeedGroupId = findFeedGroupId(fromRootTree, "f1"),
        finalFeedGroupId = finalRootDropGroupId,
        droppedOnGroupHeader = true,
        hadOrderChange = false,
        currentSortOrder = FeedsOrderBy.Custom,
      )
    assertNotNull(rootDropMutation)
    assertEquals(null, rootDropMutation.groupMembershipChange?.fromGroupId)
    assertEquals("g1", rootDropMutation.groupMembershipChange?.toGroupId)
    assertTrue(rootDropMutation.groupMembershipChange?.insertAtTopOfTargetGroup == true)

    val gSource = group("gSource", feedIds = listOf("f1"))
    val fromGroupTree =
      DrawerSourceTreeState(
        topLevelSources = listOf(gSource, g1),
        expandedGroupFeeds = mapOf("gSource" to listOf(f1)),
      )
    val droppedFromGroup = dropFeedIntoGroup(fromGroupTree, feedId = "f1", targetGroupId = "g1")
    val finalGroupDropGroupId = findFeedGroupId(droppedFromGroup, "f1")
    assertEquals("g1", finalGroupDropGroupId)

    val groupDropMutation =
      buildSourcesTreeMutation(
        preDragTree = fromGroupTree,
        finalTree = droppedFromGroup,
        draggedFeedId = "f1",
        initialFeedGroupId = findFeedGroupId(fromGroupTree, "f1"),
        finalFeedGroupId = finalGroupDropGroupId,
        droppedOnGroupHeader = true,
        hadOrderChange = false,
        currentSortOrder = FeedsOrderBy.Custom,
      )
    assertNotNull(groupDropMutation)
    assertEquals("gSource", groupDropMutation.groupMembershipChange?.fromGroupId)
    assertEquals("g1", groupDropMutation.groupMembershipChange?.toGroupId)
    assertTrue(groupDropMutation.groupMembershipChange?.insertAtTopOfTargetGroup == true)
  }

  @Test
  fun buildDrawerSourceSlotsDisambiguatesFeedInMultipleExpandedGroups() {
    val shared = feed("shared")
    val g1 = group("g1", feedIds = listOf("shared"))
    val g2 = group("g2", feedIds = listOf("shared"))
    val tree =
      DrawerSourceTreeState(
        topLevelSources = listOf(g1, g2),
        expandedGroupFeeds = mapOf("g1" to listOf(shared), "g2" to listOf(shared)),
      )

    val slots =
      buildDrawerSourceSlots(
        tree = tree,
        expandedGroupIds = setOf("g1", "g2"),
        groupFeedsProvider = { _, isExpanded, liveFeeds ->
          if (isExpanded) liveFeeds.orEmpty() else emptyList()
        },
      )

    assertEquals(4, slots.size)
    assertEquals(slots.size, slots.map { it.lazyKey }.toSet().size)
    assertEquals("Group:g1", slots[0].lazyKey)
    assertEquals("Feed:shared", slots[1].lazyKey)
    assertEquals("Group:g2", slots[2].lazyKey)
    assertEquals("Feed:g2:shared", slots[3].lazyKey)
  }

  @Test
  fun buildDrawerSourceSlotsHidesChildrenWhenGroupIsTemporarilyCollapsed() {
    val child = feed("child")
    val g1 = group("g1", feedIds = listOf("child"))
    val tree =
      DrawerSourceTreeState(
        topLevelSources = listOf(g1),
        expandedGroupFeeds = mapOf("g1" to listOf(child)),
      )

    val slots =
      buildDrawerSourceSlots(
        tree = tree,
        expandedGroupIds = setOf("g1"),
        collapsingDraggedGroupId = "g1",
        groupFeedsProvider = { _, _, _ -> listOf(child) },
      )

    assertEquals(listOf("Group:g1"), slots.map { it.lazyKey })
  }

  @Test
  fun moveSourceSlotTreatsAutoExpandingGroupWithoutLoadedFeedsAsCollapsed() {
    val fRoot = feed("fRoot")
    val g1 = group("g1", feedIds = listOf("existing"))
    val tree =
      DrawerSourceTreeState(topLevelSources = listOf(g1, fRoot), expandedGroupFeeds = emptyMap())

    val moved =
      moveSourceSlot(
        tree = tree,
        expandedGroupIds = setOf("g1"),
        fromKey = "Feed:fRoot",
        toKey = "Group:g1",
        movingDown = false,
      )

    assertEquals(listOf("fRoot", "g1"), moved.topLevelSources.map { it.id })
    assertEquals(listOf("existing"), (moved.topLevelSources[1] as FeedGroup).feedIds)
    assertTrue(moved.expandedGroupFeeds.isEmpty())

    val treeWithRootFirst =
      DrawerSourceTreeState(topLevelSources = listOf(fRoot, g1), expandedGroupFeeds = emptyMap())
    val movedDown =
      moveSourceSlot(
        tree = treeWithRootFirst,
        expandedGroupIds = setOf("g1"),
        fromKey = "Feed:fRoot",
        toKey = "Group:g1",
        movingDown = true,
      )
    assertEquals(listOf("g1", "fRoot"), movedDown.topLevelSources.map { it.id })
    assertEquals(listOf("existing"), (movedDown.topLevelSources[0] as FeedGroup).feedIds)
  }

  @Test
  fun multiGroupFeedMutationsPreserveMembershipInUntouchedGroups() {
    val shared = feed("shared")
    val other1 = feed("other1")
    val other2 = feed("other2")
    val g1 = group("g1", feedIds = listOf("shared"))
    val g2 = group("g2", feedIds = listOf("shared", "other1"))
    val g3 = group("g3", feedIds = listOf("other2"))
    val tree =
      DrawerSourceTreeState(
        topLevelSources = listOf(g1, g2, g3),
        expandedGroupFeeds =
          mapOf("g1" to listOf(shared), "g2" to listOf(shared, other1), "g3" to listOf(other2)),
      )

    val movedWithinG2 =
      moveSourceSlot(
        tree = tree,
        expandedGroupIds = setOf("g1", "g2", "g3"),
        fromKey = "Feed:g2:shared",
        toKey = "Feed:other1",
        movingDown = true,
        fromGroupId = "g2",
      )
    assertEquals(listOf("shared"), movedWithinG2.expandedGroupFeeds["g1"]?.map { it.id })
    assertEquals(listOf("other1", "shared"), movedWithinG2.expandedGroupFeeds["g2"]?.map { it.id })
    assertEquals(listOf("other2"), movedWithinG2.expandedGroupFeeds["g3"]?.map { it.id })

    val movedFromG2ToG3 =
      moveSourceSlot(
        tree = tree,
        expandedGroupIds = setOf("g1", "g2", "g3"),
        fromKey = "Feed:g2:shared",
        toKey = "Feed:other2",
        movingDown = true,
        fromGroupId = "g2",
      )
    assertEquals(listOf("shared"), movedFromG2ToG3.expandedGroupFeeds["g1"]?.map { it.id })
    assertEquals(listOf("other1"), movedFromG2ToG3.expandedGroupFeeds["g2"]?.map { it.id })
    assertEquals(
      listOf("other2", "shared"),
      movedFromG2ToG3.expandedGroupFeeds["g3"]?.map { it.id },
    )
  }

  @Test
  fun buildDrawerSourceSlotsSkipsCollapsingGhostForFeedMovedToRoot() {
    val techCrunch = feed("techcrunch", name = "TechCrunch")
    val emptySampleGroup = group("sample", feedIds = emptyList())
    val tree =
      DrawerSourceTreeState(
        topLevelSources = listOf(emptySampleGroup, techCrunch),
        expandedGroupFeeds = mapOf("sample" to emptyList()),
      )

    val slots =
      buildDrawerSourceSlots(
        tree = tree,
        expandedGroupIds = setOf("sample"),
        groupFeedsProvider = { groupId, isExpanded, _ ->
          if (groupId == "sample" && !isExpanded) listOf(techCrunch) else emptyList()
        },
      )

    assertEquals(listOf("Group:sample", "Feed:techcrunch"), slots.map { it.lazyKey })
    assertTrue(slots[1] is DrawerSourceSlot.RootFeed)
  }

  @Test
  fun removingLastFeedFromGroupClearsGroupIconAndUnreadMetadata() {
    val techCrunch =
      feed("techcrunch", name = "TechCrunch")
        .copy(icon = "https://example.com/icon.png", numberOfUnreadPosts = 23L)
    val g1 =
      group("sample", feedIds = listOf("techcrunch"))
        .copy(
          feedHomepageLinks = listOf(techCrunch.homepageLink),
          feedIconLinks = listOf(techCrunch.icon),
          feedShowFavIconSettings = listOf(true),
          numberOfUnreadPosts = 23L,
        )
    val tree =
      DrawerSourceTreeState(
        topLevelSources = listOf(g1),
        expandedGroupFeeds = mapOf("sample" to listOf(techCrunch)),
      )

    val outdented = outdentLastChildToRoot(tree, feedId = "techcrunch", groupId = "sample")
    val emptiedGroup = outdented.topLevelSources.filterIsInstance<FeedGroup>().first()
    assertTrue(emptiedGroup.feedIds.isEmpty())
    assertTrue(emptiedGroup.feedHomepageLinks.isEmpty())
    assertTrue(emptiedGroup.feedIconLinks.isEmpty())
    assertTrue(emptiedGroup.feedShowFavIconSettings.isEmpty())
    assertEquals(0L, emptiedGroup.numberOfUnreadPosts)

    val reindented =
      indentRootFeedAfterGroup(
        outdented,
        feedId = "techcrunch",
        precedingExpandedGroupId = "sample",
      )
    val restoredGroup = reindented.topLevelSources.filterIsInstance<FeedGroup>().first()
    assertEquals(listOf("techcrunch"), restoredGroup.feedIds)
    assertEquals(listOf(techCrunch.homepageLink), restoredGroup.feedHomepageLinks)
    assertEquals(listOf(techCrunch.icon), restoredGroup.feedIconLinks)
    assertEquals(listOf(true), restoredGroup.feedShowFavIconSettings)
    assertEquals(23L, restoredGroup.numberOfUnreadPosts)
  }

  @Test
  fun multiGroupFeedCannotMoveOrOutdentToRootWhileStillInAnotherGroup() {
    val shared = feed("shared")
    val rootFeed = feed("root")
    val g1 = group("g1", feedIds = listOf("shared"))
    val g2 = group("g2", feedIds = listOf("shared"))
    val g3 = group("g3")
    val tree =
      DrawerSourceTreeState(
        topLevelSources = listOf(g1, g2, g3, rootFeed),
        expandedGroupFeeds =
          mapOf("g1" to listOf(shared), "g2" to listOf(shared), "g3" to emptyList()),
      )

    val outdented = outdentLastChildToRoot(tree, feedId = "shared", groupId = "g2")
    assertEquals(tree, outdented)

    val movedToRootFeed =
      moveSourceSlot(
        tree = tree,
        expandedGroupIds = setOf("g1", "g2", "g3"),
        fromKey = "Feed:g2:shared",
        toKey = "Feed:root",
        movingDown = true,
        fromGroupId = "g2",
      )
    assertEquals(tree, movedToRootFeed)

    val movedAboveCollapsedGroup =
      moveSourceSlot(
        tree = tree,
        expandedGroupIds = setOf("g1", "g2"),
        fromKey = "Feed:g2:shared",
        toKey = "Group:g3",
        movingDown = true,
        fromGroupId = "g2",
      )
    assertEquals(tree, movedAboveCollapsedGroup)
  }

  @Test
  fun resolveSwapTargetKeyFindsLastChildOfTallExpandedGroupWhenDraggedGroupIsOffscreen() {
    val child1 = feed("c1")
    val child2 = feed("c2")
    val child3 = feed("c3")
    val g1 = group("g1")
    val g2 = group("g2", feedIds = listOf("c1", "c2", "c3"))
    val tree =
      DrawerSourceTreeState(
        topLevelSources = listOf(g1, g2),
        expandedGroupFeeds = mapOf("g2" to listOf(child1, child2, child3)),
      )
    val slots =
      buildDrawerSourceSlots(
        tree = tree,
        expandedGroupIds = setOf("g2"),
        groupFeedsProvider = { _, isExpanded, liveFeeds ->
          if (isExpanded) liveFeeds.orEmpty() else emptyList()
        },
      )

    // Group:g1 (slot 0) has scrolled off-screen; only g2's trailing children are visible.
    val visibleItems =
      listOf(
        VisibleSourceItem(key = "Feed:c2", offset = 0f, size = 60f),
        VisibleSourceItem(key = "Feed:c3", offset = 60f, size = 60f),
      )

    val targetKey =
      resolveSwapTargetKey(
        visibleItems = visibleItems,
        currentSlots = slots,
        tree = tree,
        effectiveExpandedIds = setOf("g2"),
        activeKey = "Group:g1",
        draggedCenterY = 100f,
        isDraggingFeed = false,
      )

    assertEquals("Feed:c3", targetKey)
  }

  @Test
  fun buildDrawerSourceSlotsSetsHasVisibleChildrenAndIsLastInGroup() {
    val c1 = feed("c1")
    val c2 = feed("c2")
    val c3 = feed("c3")
    val expandedMulti = group("multi", feedIds = listOf("c1", "c2"))
    val expandedSingle = group("single", feedIds = listOf("c3"))
    val collapsed = group("collapsed", feedIds = listOf("c4"))
    val empty = group("empty", feedIds = emptyList())
    val dragged = group("dragged", feedIds = listOf("c5"))
    val c5 = feed("c5")
    val tree =
      DrawerSourceTreeState(
        topLevelSources = listOf(expandedMulti, expandedSingle, collapsed, empty, dragged),
        expandedGroupFeeds =
          mapOf(
            "multi" to listOf(c1, c2),
            "single" to listOf(c3),
            "collapsed" to listOf(feed("c4")),
            "dragged" to listOf(c5),
          ),
      )

    val slots =
      buildDrawerSourceSlots(
        tree = tree,
        expandedGroupIds = setOf("multi", "single", "empty", "dragged"),
        collapsingDraggedGroupId = "dragged",
        groupFeedsProvider = { _, isExpanded, liveFeeds ->
          if (isExpanded) liveFeeds.orEmpty() else emptyList()
        },
      )

    val multiHeader = slots[0] as DrawerSourceSlot.Group
    assertTrue(multiHeader.hasVisibleChildren)
    assertEquals(false, (slots[1] as DrawerSourceSlot.GroupFeed).isLastInGroup)
    assertEquals(true, (slots[2] as DrawerSourceSlot.GroupFeed).isLastInGroup)

    val singleHeader = slots[3] as DrawerSourceSlot.Group
    assertTrue(singleHeader.hasVisibleChildren)
    assertEquals(true, (slots[4] as DrawerSourceSlot.GroupFeed).isLastInGroup)

    assertEquals(false, (slots[5] as DrawerSourceSlot.Group).hasVisibleChildren)
    assertEquals(false, (slots[6] as DrawerSourceSlot.Group).hasVisibleChildren)
    assertEquals(false, (slots[7] as DrawerSourceSlot.Group).hasVisibleChildren)
  }

  @Test
  fun computeAutoScrollDeltaRequiresMovementTowardRespectiveViewportEdge() {
    assertEquals(
      0f,
      computeAutoScrollDelta(
        draggedTop = 10f,
        draggedBottom = 60f,
        draggedDeltaY = 0f,
        viewportStart = 0f,
        viewportEnd = 600f,
        scrollThresholdPx = 48f,
        maxScrollPerFramePx = 12f,
      ),
    )
    assertEquals(
      0f,
      computeAutoScrollDelta(
        draggedTop = 545f,
        draggedBottom = 595f,
        draggedDeltaY = 0f,
        viewportStart = 0f,
        viewportEnd = 600f,
        scrollThresholdPx = 48f,
        maxScrollPerFramePx = 12f,
      ),
    )

    assertEquals(
      0f,
      computeAutoScrollDelta(
        draggedTop = 24f,
        draggedBottom = 74f,
        draggedDeltaY = 18f,
        viewportStart = 0f,
        viewportEnd = 600f,
        scrollThresholdPx = 48f,
        maxScrollPerFramePx = 12f,
      ),
    )
    assertEquals(
      0f,
      computeAutoScrollDelta(
        draggedTop = 530f,
        draggedBottom = 580f,
        draggedDeltaY = -18f,
        viewportStart = 0f,
        viewportEnd = 600f,
        scrollThresholdPx = 48f,
        maxScrollPerFramePx = 12f,
      ),
    )

    assertTrue(
      computeAutoScrollDelta(
        draggedTop = 12f,
        draggedBottom = 62f,
        draggedDeltaY = -20f,
        viewportStart = 0f,
        viewportEnd = 600f,
        scrollThresholdPx = 48f,
        maxScrollPerFramePx = 12f,
      ) < 0f
    )
    assertTrue(
      computeAutoScrollDelta(
        draggedTop = 540f,
        draggedBottom = 590f,
        draggedDeltaY = 20f,
        viewportStart = 0f,
        viewportEnd = 600f,
        scrollThresholdPx = 48f,
        maxScrollPerFramePx = 12f,
      ) > 0f
    )
  }

  @Test
  fun resolveSwapTargetKeyIgnoresCollapsingGhostGroupFeeds() {
    val ghostChild = feed("ghost")
    val g1 = group("g1", feedIds = listOf("ghost"))
    val fRoot = feed("fRoot")
    val tree =
      DrawerSourceTreeState(topLevelSources = listOf(g1, fRoot), expandedGroupFeeds = emptyMap())
    val slots =
      buildDrawerSourceSlots(
        tree = tree,
        expandedGroupIds = emptySet(),
        groupFeedsProvider = { groupId, isExpanded, _ ->
          if (groupId == "g1" && !isExpanded) listOf(ghostChild) else emptyList()
        },
      )
    assertEquals(listOf("Group:g1", "Feed:ghost", "Feed:fRoot"), slots.map { it.lazyKey })

    val visibleItems =
      listOf(
        VisibleSourceItem(key = "Group:g1", offset = 0f, size = 60f),
        VisibleSourceItem(key = "Feed:ghost", offset = 60f, size = 30f),
        VisibleSourceItem(key = "Feed:fRoot", offset = 90f, size = 60f),
      )

    val overGhostOnly =
      resolveSwapTargetKey(
        visibleItems = visibleItems,
        currentSlots = slots,
        tree = tree,
        effectiveExpandedIds = emptySet(),
        activeKey = "Feed:fRoot",
        draggedCenterY = 65f,
        isDraggingFeed = true,
      )
    assertNull(overGhostOnly)

    val aboveCollapsingGroup =
      resolveSwapTargetKey(
        visibleItems = visibleItems,
        currentSlots = slots,
        tree = tree,
        effectiveExpandedIds = emptySet(),
        activeKey = "Feed:fRoot",
        draggedCenterY = 8f,
        isDraggingFeed = true,
      )
    assertEquals("Group:g1", aboveCollapsingGroup)
  }

  @Test
  fun canPinDraggedSourceAllowsUnpinnedFeedAndGroupEvenWhenOthersArePinned() {
    val unpinnedFeed = feed("f1")
    val pinnedFeed = feed("f2").copy(pinnedAt = now)
    val unpinnedGroup = group("g1")
    val pinnedGroup = group("g2").copy(pinnedAt = now)
    val existingPinnedIds = setOf("existing", "f2")

    assertTrue(
      canPinDraggedSource(
        canDropOnPinned = true,
        draggedSource = unpinnedFeed,
        pinnedSourceIds = existingPinnedIds,
      )
    )
    assertTrue(
      canPinDraggedSource(
        canDropOnPinned = true,
        draggedSource = unpinnedGroup,
        pinnedSourceIds = existingPinnedIds,
      )
    )
    assertFalse(
      canPinDraggedSource(
        canDropOnPinned = true,
        draggedSource = pinnedFeed,
        pinnedSourceIds = emptySet(),
      )
    )
    assertFalse(
      canPinDraggedSource(
        canDropOnPinned = true,
        draggedSource = pinnedGroup,
        pinnedSourceIds = emptySet(),
      )
    )
    assertFalse(
      canPinDraggedSource(
        canDropOnPinned = true,
        draggedSource = unpinnedFeed,
        pinnedSourceIds = setOf("f1"),
      )
    )
    assertFalse(
      canPinDraggedSource(
        canDropOnPinned = false,
        draggedSource = unpinnedFeed,
        pinnedSourceIds = emptySet(),
      )
    )
    assertFalse(
      canPinDraggedSource(
        canDropOnPinned = true,
        draggedSource = null,
        pinnedSourceIds = emptySet(),
      )
    )
  }

  @Test
  fun isHoveringPinnedDropTargetChecksBoundsAndFlag() {
    val visibleItems =
      listOf(
        VisibleSourceItem(key = PinnedSourcesRowKey, offset = 100f, size = 80f),
        VisibleSourceItem(key = "Feed:f1", offset = 220f, size = 48f),
      )

    assertTrue(
      isHoveringPinnedDropTarget(
        visibleItems = visibleItems,
        draggedCenterY = 140f,
        canDropOnPinned = true,
      )
    )
    assertFalse(
      isHoveringPinnedDropTarget(
        visibleItems = visibleItems,
        draggedCenterY = 99f,
        canDropOnPinned = true,
      )
    )
    assertFalse(
      isHoveringPinnedDropTarget(
        visibleItems = visibleItems,
        draggedCenterY = 181f,
        canDropOnPinned = true,
      )
    )
    assertFalse(
      isHoveringPinnedDropTarget(
        visibleItems = visibleItems,
        draggedCenterY = 140f,
        canDropOnPinned = false,
      )
    )
    assertFalse(
      isHoveringPinnedDropTarget(
        visibleItems = listOf(VisibleSourceItem(key = "Feed:f1", offset = 220f, size = 48f)),
        draggedCenterY = 140f,
        canDropOnPinned = true,
      )
    )
  }

  @Test
  fun resolveAutoScrollTopBoundaryKeyIncludesPinnedRowWhenEnabled() {
    val f1 = feed("f1")
    val slots = listOf(DrawerSourceSlot.RootFeed(f1))

    assertEquals(
      PinnedSourcesRowKey,
      resolveAutoScrollTopBoundaryKey(slots = slots, canDropOnPinned = true),
    )
    assertEquals("Feed:f1", resolveAutoScrollTopBoundaryKey(slots = slots, canDropOnPinned = false))
    assertNull(resolveAutoScrollTopBoundaryKey(slots = emptyList(), canDropOnPinned = false))
  }

  @Test
  fun resolveContentViewportStartAccountsForTopContentPadding() {
    assertEquals(
      0f,
      resolveContentViewportStart(viewportStartOffset = -144, beforeContentPadding = 144),
    )
    assertEquals(0f, resolveContentViewportStart(viewportStartOffset = 0, beforeContentPadding = 0))
  }

  @Test
  fun isAboveSourcesReorderZoneGuardsOvershootAndSearchBarGap() {
    val visibleItems =
      listOf(
        VisibleSourceItem(key = PinnedSourcesRowKey, offset = 100f, size = 80f),
        VisibleSourceItem(key = FeedsSearchBarKey, offset = 180f, size = 64f),
        VisibleSourceItem(key = "Feed:f1", offset = 244f, size = 48f),
      )

    assertTrue(
      isAboveSourcesReorderZone(
        visibleItems = visibleItems,
        draggedCenterY = 99f,
        suppressSearchBarZone = false,
      )
    )
    assertFalse(
      isAboveSourcesReorderZone(
        visibleItems = visibleItems,
        draggedCenterY = 200f,
        suppressSearchBarZone = false,
      )
    )
    assertTrue(
      isAboveSourcesReorderZone(
        visibleItems = visibleItems,
        draggedCenterY = 200f,
        suppressSearchBarZone = true,
      )
    )
    assertFalse(
      isAboveSourcesReorderZone(
        visibleItems = visibleItems,
        draggedCenterY = 250f,
        suppressSearchBarZone = true,
      )
    )
  }

  @Test
  fun isDraggedSlotExpectedVisibleDetectsRevertedOffscreenSlot() {
    val slots = (0..10).map { DrawerSourceSlot.RootFeed(feed("f$it")) }

    assertFalse(
      isDraggedSlotExpectedVisible(
        activeKey = "Feed:f10",
        currentSlots = slots,
        visibleItemKeys = setOf("Feed:f10", "Feed:f0", "Feed:f1", "Feed:f2"),
      )
    )
    assertTrue(
      isDraggedSlotExpectedVisible(
        activeKey = "Feed:f3",
        currentSlots = slots,
        visibleItemKeys = setOf("Feed:f3", "Feed:f0", "Feed:f1", "Feed:f2"),
      )
    )
    assertTrue(
      isDraggedSlotExpectedVisible(
        activeKey = "Feed:f0",
        currentSlots = listOf(DrawerSourceSlot.RootFeed(feed("f0"))),
        visibleItemKeys = setOf("Feed:f0"),
      )
    )
  }

  @Test
  fun shouldShowDraggedSlotPlaceholderHidesWhileHoveringDropGroupTarget() {
    assertTrue(
      shouldShowDraggedSlotPlaceholder(isActivelyDragging = true, hoveredDropGroupId = null)
    )
    assertFalse(
      shouldShowDraggedSlotPlaceholder(isActivelyDragging = true, hoveredDropGroupId = "g1")
    )
    assertFalse(
      shouldShowDraggedSlotPlaceholder(isActivelyDragging = false, hoveredDropGroupId = null)
    )
  }

  @Test
  fun shouldShowPinnedSourcesRowRespectsPlaceholderAndCount() {
    assertFalse(shouldShowPinnedSourcesRow(showEmptyPlaceholder = false, pinnedSourcesCount = 0))
    assertTrue(shouldShowPinnedSourcesRow(showEmptyPlaceholder = true, pinnedSourcesCount = 0))
    assertTrue(shouldShowPinnedSourcesRow(showEmptyPlaceholder = false, pinnedSourcesCount = 1))
    assertTrue(shouldShowPinnedSourcesRow(showEmptyPlaceholder = true, pinnedSourcesCount = 2))
  }

  @Test
  fun resolveDashedPlaceholderColorsAdaptsAcrossThemesAndHighlight() {
    val onSurface = Color.White
    val outline = Color.LightGray
    val outlineVariant = Color.DarkGray

    val lightColors =
      resolveDashedPlaceholderColors(
        settledOnSurface = onSurface,
        outline = outline,
        outlineVariant = outlineVariant,
        isDark = false,
        isAmoled = false,
        isHighlighted = false,
      )
    assertEquals(onSurface.copy(alpha = 0.05f), lightColors.containerColor)
    assertEquals(outlineVariant, lightColors.borderColor)

    val darkColors =
      resolveDashedPlaceholderColors(
        settledOnSurface = onSurface,
        outline = outline,
        outlineVariant = outlineVariant,
        isDark = true,
        isAmoled = false,
        isHighlighted = false,
      )
    assertEquals(Color.Black.copy(alpha = 0.28f), darkColors.containerColor)
    assertEquals(outlineVariant, darkColors.borderColor)

    val amoledColors =
      resolveDashedPlaceholderColors(
        settledOnSurface = onSurface,
        outline = outline,
        outlineVariant = outlineVariant,
        isDark = true,
        isAmoled = true,
        isHighlighted = false,
      )
    assertEquals(onSurface.copy(alpha = 0.05f), amoledColors.containerColor)
    assertEquals(outlineVariant, amoledColors.borderColor)

    val highlightedColors =
      resolveDashedPlaceholderColors(
        settledOnSurface = onSurface,
        outline = outline,
        outlineVariant = outlineVariant,
        isDark = true,
        isAmoled = false,
        isHighlighted = true,
      )
    assertEquals(onSurface.copy(alpha = 0.12f), highlightedColors.containerColor)
    assertEquals(outline, highlightedColors.borderColor)
  }
}
