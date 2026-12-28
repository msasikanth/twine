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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.PointerInputModifierNode
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.data.repository.FeedsOrderBy
import dev.sasikanth.rss.reader.data.repository.GroupMembershipMove
import dev.sasikanth.rss.reader.feeds.SourcesTreeMutation
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@Composable
internal fun rememberSourcesTreeReorderController(
  lazyListState: LazyListState,
  topLevelSources: List<Source>,
  expandedGroupIds: Set<String>,
  expandedGroupFeeds: Map<String, List<Feed>>,
  feedsSortOrder: FeedsOrderBy,
  onGroupExpandChange: (groupId: String, expanded: Boolean) -> Unit,
  onCommitTreeMutation: (SourcesTreeMutation) -> Unit,
  canDropOnPinned: Boolean = false,
  pinnedSourceIds: Set<String> = emptySet(),
  onPinDroppedSource: (Source) -> Unit = {},
): SourcesTreeReorderController {
  val scope = rememberCoroutineScope()
  val haptic = LocalHapticFeedback.current
  val density = LocalDensity.current
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val indentThresholdPx = with(density) { IndentThreshold.toPx() }
  val scrollThresholdPx = with(density) { AutoScrollThreshold.toPx() }
  val maxScrollPerFramePx = with(density) { AutoScrollMaxStepPerFrame.toPx() }

  val currentSortOrder by rememberUpdatedState(feedsSortOrder)
  val currentTopLevelSources by rememberUpdatedState(topLevelSources)
  val currentExpandedGroupIds by rememberUpdatedState(expandedGroupIds)
  val currentExpandedGroupFeeds by rememberUpdatedState(expandedGroupFeeds)
  val currentOnSetGroupExpanded by rememberUpdatedState(onGroupExpandChange)
  val currentOnCommitTreeMutation by rememberUpdatedState(onCommitTreeMutation)
  val currentCanDropOnPinned by rememberUpdatedState(canDropOnPinned)
  val currentPinnedSourceIds by rememberUpdatedState(pinnedSourceIds)
  val currentOnPinDroppedSource by rememberUpdatedState(onPinDroppedSource)

  val controller =
    remember(lazyListState) {
      SourcesTreeReorderController(
        lazyListState = lazyListState,
        scope = scope,
        haptic = haptic,
        isRtl = isRtl,
        indentThresholdPx = indentThresholdPx,
        scrollThresholdPx = scrollThresholdPx,
        maxScrollPerFramePx = maxScrollPerFramePx,
        initialTree =
          DrawerSourceTreeState(
            topLevelSources = topLevelSources,
            expandedGroupFeeds = expandedGroupFeeds,
          ),
        currentSortOrderProvider = { currentSortOrder },
        currentTopLevelSourcesProvider = { currentTopLevelSources },
        currentExpandedGroupIdsProvider = { currentExpandedGroupIds },
        currentExpandedGroupFeedsProvider = { currentExpandedGroupFeeds },
        onSetGroupExpandedProvider = { groupId, expanded ->
          currentOnSetGroupExpanded(groupId, expanded)
        },
        onCommitTreeMutationProvider = { mutation -> currentOnCommitTreeMutation(mutation) },
        canDropOnPinnedProvider = { currentCanDropOnPinned },
        pinnedSourceIdsProvider = { currentPinnedSourceIds },
        onPinDroppedSourceProvider = { source -> currentOnPinDroppedSource(source) },
      )
    }

  SideEffect {
    controller.updateLayoutConfig(
      isRtl = isRtl,
      indentThresholdPx = indentThresholdPx,
      scrollThresholdPx = scrollThresholdPx,
      maxScrollPerFramePx = maxScrollPerFramePx,
    )
  }

  LaunchedEffect(topLevelSources, expandedGroupFeeds, controller.isDraggingSource) {
    controller.syncFromState(
      topLevelSources = topLevelSources,
      expandedGroupFeeds = expandedGroupFeeds,
    )
  }

  return controller
}

@Stable
internal class SourcesTreeReorderController(
  private val lazyListState: LazyListState,
  private val scope: CoroutineScope,
  private val haptic: HapticFeedback,
  private var isRtl: Boolean,
  private var indentThresholdPx: Float,
  private var scrollThresholdPx: Float,
  private var maxScrollPerFramePx: Float,
  initialTree: DrawerSourceTreeState,
  private val currentSortOrderProvider: () -> FeedsOrderBy,
  private val currentTopLevelSourcesProvider: () -> List<Source>,
  private val currentExpandedGroupIdsProvider: () -> Set<String>,
  private val currentExpandedGroupFeedsProvider: () -> Map<String, List<Feed>>,
  private val onSetGroupExpandedProvider: (groupId: String, expanded: Boolean) -> Unit,
  private val onCommitTreeMutationProvider: (SourcesTreeMutation) -> Unit,
  private val canDropOnPinnedProvider: () -> Boolean = { false },
  private val pinnedSourceIdsProvider: () -> Set<String> = { emptySet() },
  private val onPinDroppedSourceProvider: (Source) -> Unit = {},
) {
  var slotsProvider: () -> List<DrawerSourceSlot> = { emptyList() }

  var localTree by mutableStateOf(initialTree)
    private set

  var draggingKey by mutableStateOf<String?>(null)
    private set

  var hoveredDropGroupId by mutableStateOf<String?>(null)
    private set

  var isHoveringPinnedDropTarget by mutableStateOf(false)
    private set

  var hasDragMovementStarted by mutableStateOf(false)
    private set

  var temporarilyCollapsedGroupId by mutableStateOf<String?>(null)
    private set

  var collapsedGroupSpacerHeightPx by mutableIntStateOf(0)
    private set

  var settlingKey by mutableStateOf<String?>(null)
    private set

  val isDraggingSource: Boolean
    get() = draggingKey != null

  private val settlingOffsetY = Animatable(0f)
  private var containerCoordinates: LayoutCoordinates? = null
  private val itemCoordinates = mutableMapOf<String, LayoutCoordinates>()
  private val pressedActionButtonPointerIds = mutableSetOf<PointerId>()
  private var initialItemOffsetY by mutableFloatStateOf(0f)
  private var initialItemHeight by mutableFloatStateOf(0f)
  private var draggedDelta by mutableStateOf(Offset.Zero)
  private var indentAnchorX = 0f

  private var preDragTree: DrawerSourceTreeState? = null
  private var preCommitTopLevelRef: List<Source>? = null
  private var preCommitExpandedRef: Map<String, List<Feed>>? = null
  private var initialDraggingKey: String? = null
  private var activeDraggedSource: Source? = null
  private var activeDraggedFeedId: String? = null
  private var activeDraggedFeedGroupId: String? = null
  private var initialDraggedFeedGroupId: String? = null
  private var pendingCollapseGroupId: String? = null
  private var hadOrderChange = false
  private var suppressSwapUntilReenterSources = false
  private val autoExpandedGroupIds = mutableSetOf<String>()
  private var dwellGroupId: String? = null
  private var dwellJob: Job? = null
  private var autoScrollJob: Job? = null
  private var settleJob: Job? = null

  fun updateLayoutConfig(
    isRtl: Boolean,
    indentThresholdPx: Float,
    scrollThresholdPx: Float,
    maxScrollPerFramePx: Float,
  ) {
    this.isRtl = isRtl
    this.indentThresholdPx = indentThresholdPx
    this.scrollThresholdPx = scrollThresholdPx
    this.maxScrollPerFramePx = maxScrollPerFramePx
  }

  fun updateContainerCoordinates(coordinates: LayoutCoordinates) {
    containerCoordinates = coordinates
  }

  fun rootPositionOfContainer(localPosition: Offset): Offset? {
    val coords = containerCoordinates ?: return null
    return if (coords.isAttached) coords.localToRoot(localPosition) else null
  }

  fun updateItemCoordinates(key: String, coordinates: LayoutCoordinates) {
    itemCoordinates[key] = coordinates
  }

  fun removeItemCoordinates(key: String) {
    itemCoordinates.remove(key)
  }

  fun markActionButtonPressed(pointerId: PointerId) {
    pressedActionButtonPointerIds.add(pointerId)
  }

  fun consumeActionButtonPress(pointerId: PointerId): Boolean {
    return pressedActionButtonPointerIds.remove(pointerId)
  }

  fun isListScrolling(): Boolean = lazyListState.isScrollInProgress

  fun findItemKeyAtRootPosition(rootPosition: Offset): String? {
    itemCoordinates.forEach { (key, coords) ->
      if (!coords.isAttached) return@forEach
      val bounds = coords.boundsInRoot()
      if (bounds.width > 0f && bounds.height > 0f && bounds.contains(rootPosition)) {
        return key
      }
    }
    return null
  }

  fun syncFromState(topLevelSources: List<Source>, expandedGroupFeeds: Map<String, List<Feed>>) {
    if (!isDraggingSource) {
      if (
        preCommitTopLevelRef != null &&
          topLevelSources === preCommitTopLevelRef &&
          expandedGroupFeeds === preCommitExpandedRef
      ) {
        return
      }
      preCommitTopLevelRef = null
      preCommitExpandedRef = null
      localTree =
        DrawerSourceTreeState(
          topLevelSources = topLevelSources,
          expandedGroupFeeds = expandedGroupFeeds,
        )
    } else if (autoExpandedGroupIds.isNotEmpty()) {
      val updatedExpanded = localTree.expandedGroupFeeds.toMutableMap()
      var changed = false
      autoExpandedGroupIds.forEach { groupId ->
        if (groupId !in updatedExpanded) {
          expandedGroupFeeds[groupId]?.let { loadedFeeds ->
            updatedExpanded[groupId] = loadedFeeds
            changed = true
          }
        }
      }
      if (changed) {
        localTree = localTree.copy(expandedGroupFeeds = updatedExpanded)
        val currentPreDrag = preDragTree
        if (currentPreDrag != null) {
          val updatedPreDragExpanded = currentPreDrag.expandedGroupFeeds.toMutableMap()
          var preDragChanged = false
          autoExpandedGroupIds.forEach { groupId ->
            if (groupId !in updatedPreDragExpanded) {
              expandedGroupFeeds[groupId]?.let { loadedFeeds ->
                updatedPreDragExpanded[groupId] = loadedFeeds
                preDragChanged = true
              }
            }
          }
          if (preDragChanged) {
            preDragTree = currentPreDrag.copy(expandedGroupFeeds = updatedPreDragExpanded)
          }
        }
      }
    }
  }

  fun isDragging(key: String): Boolean = draggingKey == key

  fun isActivelyDragging(key: String): Boolean = draggingKey == key && hasDragMovementStarted

  fun isSettling(key: String): Boolean = settlingKey == key

  fun isDraggedItemVisible(): Boolean {
    val activeKey = draggingKey ?: return true
    val visibleItemKeys =
      lazyListState.layoutInfo.visibleItemsInfo.mapNotNullTo(HashSet()) { it.key as? String }
    return isDraggedSlotExpectedVisible(
      activeKey = activeKey,
      currentSlots = slotsProvider(),
      visibleItemKeys = visibleItemKeys,
    )
  }

  fun offscreenOverlayTranslationY(): Float =
    lazyListState.layoutInfo.beforeContentPadding.toFloat() + initialItemOffsetY + draggedDelta.y

  fun translationYFor(key: String): Float {
    return when (key) {
      draggingKey -> {
        val currentOffset =
          lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.offset?.toFloat()
            ?: initialItemOffsetY
        (initialItemOffsetY + draggedDelta.y) - currentOffset
      }
      settlingKey -> settlingOffsetY.value
      else -> 0f
    }
  }

  private fun canPinActiveDraggedSource(): Boolean =
    canPinDraggedSource(
      canDropOnPinned = canDropOnPinnedProvider(),
      draggedSource = activeDraggedSource,
      pinnedSourceIds = pinnedSourceIdsProvider(),
    )

  fun startDrag(key: String, collapseExpandedGroup: Boolean = true): Boolean {
    val itemInfo =
      lazyListState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } ?: return false
    val slot = slotsProvider().firstOrNull { it.lazyKey == key }
    if (
      slot is DrawerSourceSlot.GroupFeed &&
        (slot.groupId !in currentExpandedGroupIdsProvider() ||
          findFeed(localTree, slot.feed.id, slot.groupId) == null)
    ) {
      return false
    }

    settleJob?.cancel()
    settlingKey = null

    draggingKey = key
    initialDraggingKey = key
    hasDragMovementStarted = collapseExpandedGroup
    initialItemOffsetY = itemInfo.offset.toFloat()
    initialItemHeight = itemInfo.size.toFloat()
    draggedDelta = Offset.Zero
    indentAnchorX = 0f
    preDragTree = localTree
    hadOrderChange = false
    suppressSwapUntilReenterSources = false
    hoveredDropGroupId = null
    isHoveringPinnedDropTarget = false
    pendingCollapseGroupId = null
    collapsedGroupSpacerHeightPx = 0
    autoExpandedGroupIds.clear()

    when (slot) {
      is DrawerSourceSlot.Group -> {
        activeDraggedSource = slot.group
        activeDraggedFeedId = null
        activeDraggedFeedGroupId = null
        initialDraggedFeedGroupId = null
        if (slot.group.id in currentExpandedGroupIdsProvider()) {
          if (collapseExpandedGroup) {
            applyTemporaryGroupCollapse(slot.group.id)
          } else {
            pendingCollapseGroupId = slot.group.id
            temporarilyCollapsedGroupId = null
          }
        } else {
          temporarilyCollapsedGroupId = null
        }
      }
      is DrawerSourceSlot.GroupFeed -> {
        activeDraggedSource = slot.feed
        activeDraggedFeedId = slot.feed.id
        activeDraggedFeedGroupId = slot.groupId
        initialDraggedFeedGroupId = slot.groupId
        temporarilyCollapsedGroupId = null
      }
      is DrawerSourceSlot.RootFeed -> {
        activeDraggedSource = slot.feed
        activeDraggedFeedId = slot.feed.id
        activeDraggedFeedGroupId = null
        initialDraggedFeedGroupId = null
        temporarilyCollapsedGroupId = null
      }
      null -> {
        if (key.isGroupKey()) {
          val groupId = key.removePrefix(GroupKeyPrefix)
          activeDraggedSource =
            localTree.topLevelSources.filterIsInstance<FeedGroup>().find { it.id == groupId }
          activeDraggedFeedId = null
          activeDraggedFeedGroupId = null
          initialDraggedFeedGroupId = null
          if (groupId in currentExpandedGroupIdsProvider()) {
            if (collapseExpandedGroup) {
              applyTemporaryGroupCollapse(groupId)
            } else {
              pendingCollapseGroupId = groupId
              temporarilyCollapsedGroupId = null
            }
          } else {
            temporarilyCollapsedGroupId = null
          }
        } else if (key.isFeedKey()) {
          val feedId = key.extractFeedId()
          val groupId = resolveGroupIdFromFeedKey(key) ?: findFeedGroupId(localTree, feedId)
          if (groupId != null && groupId !in currentExpandedGroupIdsProvider()) {
            draggingKey = null
            initialDraggingKey = null
            hasDragMovementStarted = false
            preDragTree = null
            return false
          }
          activeDraggedSource = findFeed(localTree, feedId, groupId)
          activeDraggedFeedId = feedId
          activeDraggedFeedGroupId = groupId
          initialDraggedFeedGroupId = groupId
          temporarilyCollapsedGroupId = null
        }
      }
    }

    if (collapseExpandedGroup) {
      startAutoScrollLoop()
    }
    return true
  }

  fun onDragMovementStarted() {
    hasDragMovementStarted = true
    val groupId = pendingCollapseGroupId
    if (groupId != null) {
      pendingCollapseGroupId = null
      applyTemporaryGroupCollapse(groupId)
    }
    startAutoScrollLoop()
  }

  private fun applyTemporaryGroupCollapse(groupId: String) {
    val childKeys =
      slotsProvider()
        .filter { it is DrawerSourceSlot.GroupFeed && it.groupId == groupId }
        .mapTo(hashSetOf()) { it.lazyKey }
    val visibleChildrenHeightPx =
      lazyListState.layoutInfo.visibleItemsInfo
        .filter { (it.key as? String) in childKeys }
        .sumOf { it.size }
    collapsedGroupSpacerHeightPx = visibleChildrenHeightPx
    temporarilyCollapsedGroupId = groupId
  }

  fun onDragDelta(delta: Offset) {
    val activeKey = draggingKey ?: return
    draggedDelta += delta
    evaluateDragInteractions(activeKey)
  }

  fun endDrag(cancelled: Boolean) {
    val activeKey = draggingKey ?: return
    val preDrag = preDragTree
    val hoveredGroupId = hoveredDropGroupId
    val wasHoveringPinned = isHoveringPinnedDropTarget
    val draggedSource = activeDraggedSource
    val canPinOnDrop = canPinActiveDraggedSource()
    val startFeedGroupId = initialDraggedFeedGroupId
    val currentFeedGroupId = activeDraggedFeedGroupId
    val draggedFeedId = activeDraggedFeedId
    val autoExpandedSnapshot = autoExpandedGroupIds.toSet()

    dwellJob?.cancel()
    dwellJob = null
    dwellGroupId = null
    autoScrollJob?.cancel()
    autoScrollJob = null

    val isActiveItemVisible = lazyListState.layoutInfo.visibleItemsInfo.any { it.key == activeKey }
    val settleStart = translationYFor(activeKey)
    draggingKey = null
    initialDraggingKey = null
    hasDragMovementStarted = false
    suppressSwapUntilReenterSources = false
    hoveredDropGroupId = null
    isHoveringPinnedDropTarget = false
    temporarilyCollapsedGroupId = null
    pendingCollapseGroupId = null
    collapsedGroupSpacerHeightPx = 0
    autoExpandedGroupIds.clear()
    preDragTree = null
    activeDraggedSource = null
    activeDraggedFeedId = null
    activeDraggedFeedGroupId = null
    initialDraggedFeedGroupId = null

    if (cancelled || preDrag == null) {
      if (preDrag != null) {
        localTree = preDrag
      }
      autoExpandedSnapshot.forEach { groupId -> onSetGroupExpandedProvider(groupId, false) }
      if (isActiveItemVisible) {
        launchSettleAnimation(activeKey, settleStart)
      } else {
        settleJob?.cancel()
        settlingKey = null
      }
      return
    }

    if (wasHoveringPinned && canPinOnDrop && draggedSource != null) {
      localTree = preDrag
      autoExpandedSnapshot.forEach { groupId -> onSetGroupExpandedProvider(groupId, false) }
      settleJob?.cancel()
      settlingKey = null
      onPinDroppedSourceProvider(draggedSource)
      return
    }

    var finalTree = localTree
    var droppedOnGroupHeader = false

    if (draggedFeedId != null && hoveredGroupId != null) {
      val targetGroup =
        finalTree.topLevelSources.filterIsInstance<FeedGroup>().find { it.id == hoveredGroupId }
      val alreadyInTargetGroup =
        hoveredGroupId == currentFeedGroupId ||
          (targetGroup != null && draggedFeedId in targetGroup.feedIds) ||
          finalTree.expandedGroupFeeds[hoveredGroupId].orEmpty().any { it.id == draggedFeedId }
      if (!alreadyInTargetGroup) {
        val droppedTree =
          dropFeedIntoGroup(
            tree = finalTree,
            feedId = draggedFeedId,
            targetGroupId = hoveredGroupId,
            fromGroupId = currentFeedGroupId,
          )
        if (droppedTree != finalTree) {
          finalTree = droppedTree
          droppedOnGroupHeader = true
          localTree = finalTree
        }
      }
    }

    val finalFeedGroupId =
      when {
        draggedFeedId == null -> null
        droppedOnGroupHeader -> hoveredGroupId
        else -> currentFeedGroupId
      }

    autoExpandedSnapshot.forEach { groupId ->
      if (groupId != finalFeedGroupId) {
        onSetGroupExpandedProvider(groupId, false)
      }
    }

    val mutation =
      buildSourcesTreeMutation(
        preDragTree = preDrag,
        finalTree = finalTree,
        draggedFeedId = draggedFeedId,
        initialFeedGroupId = startFeedGroupId,
        finalFeedGroupId = finalFeedGroupId,
        droppedOnGroupHeader = droppedOnGroupHeader,
        hadOrderChange = hadOrderChange,
        currentSortOrder = currentSortOrderProvider(),
      )
    if (mutation != null) {
      preCommitTopLevelRef = currentTopLevelSourcesProvider()
      preCommitExpandedRef = currentExpandedGroupFeedsProvider()
      onCommitTreeMutationProvider(mutation)
    }

    if (!droppedOnGroupHeader && isActiveItemVisible) {
      launchSettleAnimation(activeKey, settleStart)
    } else {
      settleJob?.cancel()
      settlingKey = null
    }
  }

  private fun launchSettleAnimation(activeKey: String, settleStart: Float) {
    if (abs(settleStart) < 0.5f) {
      settleJob?.cancel()
      settlingKey = null
      return
    }
    settlingKey = activeKey
    settleJob?.cancel()
    settleJob =
      scope.launch {
        settlingOffsetY.snapTo(settleStart)
        settlingOffsetY.animateTo(
          targetValue = 0f,
          animationSpec = spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = 0.5f),
        )
        if (settlingKey == activeKey) {
          settlingKey = null
        }
      }
  }

  private fun evaluateDragInteractions(activeKey: String) {
    val visibleItems = lazyListState.layoutInfo.visibleItemsInfo
    val visibleSourceItems =
      visibleItems.mapNotNull { item ->
        val key = item.key as? String ?: return@mapNotNull null
        VisibleSourceItem(key = key, offset = item.offset.toFloat(), size = item.size.toFloat())
      }
    val draggedCenterY = initialItemOffsetY + draggedDelta.y + (initialItemHeight / 2f)
    val draggedFeedId = activeDraggedFeedId
    val isDraggingFeed = draggedFeedId != null

    if (
      isHoveringPinnedDropTarget(
        visibleItems = visibleSourceItems,
        draggedCenterY = draggedCenterY,
        canDropOnPinned = canPinActiveDraggedSource(),
      )
    ) {
      if (!isHoveringPinnedDropTarget) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val preDrag = preDragTree
        if (preDrag != null && localTree != preDrag) {
          localTree = preDrag
          activeDraggedFeedGroupId = initialDraggedFeedGroupId
          initialDraggingKey?.let { originalKey -> draggingKey = originalKey }
          hadOrderChange = false
        }
      }
      isHoveringPinnedDropTarget = true
      suppressSwapUntilReenterSources = true
      hoveredDropGroupId = null
      cancelDwellAutoExpand()
      return
    } else if (isHoveringPinnedDropTarget) {
      isHoveringPinnedDropTarget = false
    }

    if (
      isAboveSourcesReorderZone(
        visibleItems = visibleSourceItems,
        draggedCenterY = draggedCenterY,
        suppressSearchBarZone = suppressSwapUntilReenterSources,
      )
    ) {
      hoveredDropGroupId = null
      cancelDwellAutoExpand()
      return
    }
    suppressSwapUntilReenterSources = false

    if (draggedFeedId != null) {
      val centerGroupTarget =
        visibleItems.firstOrNull { item ->
          if (item.size <= 0) return@firstOrNull false
          val key = item.key as? String ?: return@firstOrNull false
          if (!key.isGroupKey()) return@firstOrNull false
          val groupId = key.removePrefix(GroupKeyPrefix)
          val group =
            localTree.topLevelSources.filterIsInstance<FeedGroup>().find { it.id == groupId }
              ?: return@firstOrNull false
          val alreadyInGroup =
            groupId == activeDraggedFeedGroupId ||
              draggedFeedId in group.feedIds ||
              localTree.expandedGroupFeeds[groupId].orEmpty().any { it.id == draggedFeedId }
          if (alreadyInGroup) return@firstOrNull false
          val itemTop = item.offset.toFloat()
          val itemHeight = item.size.toFloat()
          val innerTop = itemTop + itemHeight * GroupDropCenterInsetFraction
          val innerBottom = itemTop + itemHeight * (1f - GroupDropCenterInsetFraction)
          draggedCenterY in innerTop..innerBottom
        }

      if (centerGroupTarget != null) {
        val targetGroupId = (centerGroupTarget.key as String).removePrefix(GroupKeyPrefix)
        hoveredDropGroupId = targetGroupId
        scheduleDwellAutoExpand(targetGroupId)
        return
      } else {
        hoveredDropGroupId = null
        cancelDwellAutoExpand()
      }
    }

    val currentItem = visibleItems.firstOrNull { it.key == activeKey }
    val effectiveExpandedIds =
      currentExpandedGroupIdsProvider() - setOfNotNull(temporarilyCollapsedGroupId)
    val currentSlots = slotsProvider()
    val currentSlotIndex = currentSlots.indexOfFirst { it.lazyKey == activeKey }
    if (currentSlotIndex == -1) return

    val targetKey =
      resolveSwapTargetKey(
        visibleItems = visibleSourceItems,
        currentSlots = currentSlots,
        tree = localTree,
        effectiveExpandedIds = effectiveExpandedIds,
        activeKey = activeKey,
        draggedCenterY = draggedCenterY,
        isDraggingFeed = isDraggingFeed,
      )

    if (targetKey != null) {
      val swapTarget = visibleItems.firstOrNull { it.key == targetKey }
      val targetSlotIndex = currentSlots.indexOfFirst { it.lazyKey == targetKey }
      if (targetSlotIndex == -1) return
      val movingDown = targetSlotIndex > currentSlotIndex
      val fromGroupId = activeDraggedFeedGroupId
      val moveResult =
        moveSourceSlotWithResult(
          tree = localTree,
          expandedGroupIds = effectiveExpandedIds,
          fromKey = activeKey,
          toKey = targetKey,
          movingDown = movingDown,
          fromGroupId = fromGroupId,
          slots = currentSlots,
        )
      if (moveResult.tree != localTree) {
        if (currentItem != null && swapTarget != null) {
          anchorScrollIfNeeded(currentItem.index, swapTarget.index)
        }
        localTree = moveResult.tree
        hadOrderChange = true
        indentAnchorX = draggedDelta.x
        if (draggedFeedId != null) {
          activeDraggedFeedGroupId = moveResult.movedFeedGroupId
          val nextKey =
            findFeedLazyKey(
              tree = localTree,
              expandedGroupIds = effectiveExpandedIds,
              feedId = draggedFeedId,
              groupId = activeDraggedFeedGroupId,
            )
          if (nextKey != null) {
            draggingKey = nextKey
          }
        }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
      }
      return
    }

    if (draggedFeedId != null && hoveredDropGroupId == null) {
      val deltaX = (draggedDelta.x - indentAnchorX) * if (isRtl) -1f else 1f
      val currentGroupId = activeDraggedFeedGroupId
      if (currentGroupId != null && deltaX <= -indentThresholdPx) {
        val groupFeeds = localTree.expandedGroupFeeds[currentGroupId].orEmpty()
        if (groupFeeds.lastOrNull()?.id == draggedFeedId) {
          val updated = outdentLastChildToRoot(localTree, draggedFeedId, currentGroupId)
          if (updated != localTree) {
            localTree = updated
            activeDraggedFeedGroupId = null
            val nextKey =
              findFeedLazyKey(
                tree = localTree,
                expandedGroupIds = effectiveExpandedIds,
                feedId = draggedFeedId,
                groupId = null,
              )
            if (nextKey != null) {
              draggingKey = nextKey
            }
            hadOrderChange = true
            indentAnchorX = draggedDelta.x
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          }
        }
      } else if (currentGroupId == null && deltaX >= indentThresholdPx) {
        val precedingExpandedGroupId =
          findPrecedingExpandedGroupId(localTree, draggedFeedId, effectiveExpandedIds)
        if (precedingExpandedGroupId != null) {
          val updated = indentRootFeedAfterGroup(localTree, draggedFeedId, precedingExpandedGroupId)
          if (updated != localTree) {
            localTree = updated
            activeDraggedFeedGroupId = precedingExpandedGroupId
            val nextKey =
              findFeedLazyKey(
                tree = localTree,
                expandedGroupIds = effectiveExpandedIds,
                feedId = draggedFeedId,
                groupId = precedingExpandedGroupId,
              )
            if (nextKey != null) {
              draggingKey = nextKey
            }
            hadOrderChange = true
            indentAnchorX = draggedDelta.x
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          }
        }
      }
    }
  }

  private fun scheduleDwellAutoExpand(groupId: String) {
    if (dwellGroupId == groupId && dwellJob?.isActive == true) return
    cancelDwellAutoExpand()
    val group = localTree.topLevelSources.filterIsInstance<FeedGroup>().find { it.id == groupId }
    if (group == null || group.feedIds.isEmpty() || groupId in currentExpandedGroupIdsProvider()) {
      return
    }
    dwellGroupId = groupId
    dwellJob =
      scope.launch {
        delay(GroupAutoExpandDwellMs)
        if (hoveredDropGroupId == groupId && groupId !in currentExpandedGroupIdsProvider()) {
          autoExpandedGroupIds.add(groupId)
          currentExpandedGroupFeedsProvider()[groupId]?.let { loadedFeeds ->
            localTree =
              localTree.copy(
                expandedGroupFeeds = localTree.expandedGroupFeeds + (groupId to loadedFeeds)
              )
            val currentPreDrag = preDragTree
            if (currentPreDrag != null && groupId !in currentPreDrag.expandedGroupFeeds) {
              preDragTree =
                currentPreDrag.copy(
                  expandedGroupFeeds = currentPreDrag.expandedGroupFeeds + (groupId to loadedFeeds)
                )
            }
          }
          onSetGroupExpandedProvider(groupId, true)
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
      }
  }

  private fun cancelDwellAutoExpand() {
    dwellJob?.cancel()
    dwellJob = null
    dwellGroupId = null
  }

  private fun anchorScrollIfNeeded(fromIndex: Int, toIndex: Int) {
    val firstVisible = lazyListState.firstVisibleItemIndex
    if (fromIndex == firstVisible || toIndex == firstVisible) {
      scope.launch {
        lazyListState.requestScrollToItem(
          index = lazyListState.firstVisibleItemIndex,
          scrollOffset = lazyListState.firstVisibleItemScrollOffset,
        )
      }
    }
  }

  private fun startAutoScrollLoop() {
    autoScrollJob?.cancel()
    autoScrollJob =
      scope.launch {
        while (isActive && draggingKey != null) {
          withFrameNanos {}
          val activeKey = draggingKey ?: break
          val layoutInfo = lazyListState.layoutInfo
          val contentViewportStart =
            resolveContentViewportStart(
              viewportStartOffset = layoutInfo.viewportStartOffset,
              beforeContentPadding = layoutInfo.beforeContentPadding,
            )
          val viewportEnd = layoutInfo.viewportEndOffset.toFloat()
          val draggedTop = initialItemOffsetY + draggedDelta.y
          val draggedBottom = draggedTop + initialItemHeight

          var scrollDelta =
            computeAutoScrollDelta(
              draggedTop = draggedTop,
              draggedBottom = draggedBottom,
              draggedDeltaY = draggedDelta.y,
              viewportStart = contentViewportStart,
              viewportEnd = viewportEnd,
              scrollThresholdPx = scrollThresholdPx,
              maxScrollPerFramePx = maxScrollPerFramePx,
            )

          if (scrollDelta != 0f) {
            val slots = slotsProvider()
            if (scrollDelta < 0f) {
              val topBoundaryKey =
                resolveAutoScrollTopBoundaryKey(
                  slots = slots,
                  canDropOnPinned = canPinActiveDraggedSource(),
                )
              val firstVisibleBoundary =
                if (topBoundaryKey != null) {
                  layoutInfo.visibleItemsInfo.firstOrNull { it.key == topBoundaryKey }
                } else {
                  null
                }
              if (
                firstVisibleBoundary != null && firstVisibleBoundary.offset >= contentViewportStart
              ) {
                scrollDelta = 0f
              }
            } else {
              val lastSourceKey = slots.lastOrNull()?.lazyKey
              val lastVisibleSource =
                if (lastSourceKey != null) {
                  layoutInfo.visibleItemsInfo.firstOrNull { it.key == lastSourceKey }
                } else {
                  null
                }
              if (
                lastVisibleSource != null &&
                  lastVisibleSource.offset + lastVisibleSource.size <= viewportEnd
              ) {
                scrollDelta = 0f
              }
            }
          }

          if (scrollDelta != 0f) {
            val consumed = lazyListState.scrollBy(scrollDelta)
            if (consumed != 0f) {
              evaluateDragInteractions(activeKey)
            }
          }
        }
      }
  }
}

internal fun Modifier.sourceTreeItemBounds(
  key: String,
  controller: SourcesTreeReorderController,
): Modifier = this.onGloballyPositioned { coords -> controller.updateItemCoordinates(key, coords) }

internal fun Modifier.sourceTreeActionButton(controller: SourcesTreeReorderController): Modifier =
  this then SourceTreeActionButtonElement(controller)

internal fun Modifier.sourcesTreeDragContainer(
  enabledProvider: () -> Boolean,
  controller: SourcesTreeReorderController,
  haptic: HapticFeedback,
  onLongPressSelectKeyProvider: (key: String) -> Unit,
): Modifier {
  return this.onGloballyPositioned { coords -> controller.updateContainerCoordinates(coords) }
    .pointerInput(controller) {
      awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Main)
        if (controller.consumeActionButtonPress(down.id)) return@awaitEachGesture
        if (controller.isListScrolling()) return@awaitEachGesture
        val buttons = currentEvent.buttons
        val modifiers = currentEvent.keyboardModifiers
        if (
          buttons.isSecondaryPressed ||
            buttons.isTertiaryPressed ||
            modifiers.isMetaPressed ||
            modifiers.isCtrlPressed ||
            modifiers.isShiftPressed
        ) {
          return@awaitEachGesture
        }
        if (down.type == PointerType.Mouse && !buttons.isPrimaryPressed) {
          return@awaitEachGesture
        }
        if (!enabledProvider()) return@awaitEachGesture

        val downRootPos =
          controller.rootPositionOfContainer(down.position) ?: return@awaitEachGesture
        val key = controller.findItemKeyAtRootPosition(downRootPos) ?: return@awaitEachGesture
        val usePointerDrag = down.type == PointerType.Mouse

        if (usePointerDrag) {
          var lastRootPos = downRootPos
          var isDragging = false

          try {
            while (true) {
              val event = awaitPointerEvent(PointerEventPass.Initial)
              val change = event.changes.firstOrNull { it.id == down.id } ?: break
              val currentRootPos =
                controller.rootPositionOfContainer(change.position)
                  ?: (lastRootPos + change.positionChange())
              if (!isDragging) {
                if (!change.pressed) {
                  return@awaitEachGesture
                }
                if (
                  event.buttons.isSecondaryPressed ||
                    event.keyboardModifiers.isMetaPressed ||
                    event.keyboardModifiers.isCtrlPressed ||
                    event.keyboardModifiers.isShiftPressed
                ) {
                  return@awaitEachGesture
                }
                val totalDistance = (currentRootPos - downRootPos).getDistance()
                if (totalDistance >= viewConfiguration.touchSlop) {
                  if (!enabledProvider()) return@awaitEachGesture
                  if (!controller.startDrag(key)) return@awaitEachGesture
                  isDragging = true
                  change.consume()
                  haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                  val initialDelta = currentRootPos - downRootPos
                  lastRootPos = currentRootPos
                  if (initialDelta != Offset.Zero) {
                    controller.onDragDelta(initialDelta)
                  }
                }
              } else {
                change.consume()
                if (!change.pressed) {
                  controller.endDrag(cancelled = false)
                  return@awaitEachGesture
                }
                val screenDelta = currentRootPos - lastRootPos
                lastRootPos = currentRootPos
                if (screenDelta != Offset.Zero) {
                  controller.onDragDelta(screenDelta)
                }
              }
            }
            if (isDragging) {
              controller.endDrag(cancelled = true)
            }
          } catch (e: Throwable) {
            if (isDragging) {
              controller.endDrag(cancelled = true)
            }
            if (e is CancellationException) throw e
          }
        } else {
          val longPress =
            awaitLongPressOrCancellationInitial(
              pointerId = down.id,
              downRootPos = downRootPos,
              timeoutMillis = viewConfiguration.longPressTimeoutMillis,
              touchSlop = viewConfiguration.touchSlop,
              rootPositionOf = { local -> controller.rootPositionOfContainer(local) },
            ) ?: return@awaitEachGesture
          if (!enabledProvider()) return@awaitEachGesture
          if (!controller.startDrag(key, collapseExpandedGroup = false)) return@awaitEachGesture

          haptic.performHapticFeedback(HapticFeedbackType.LongPress)
          val longPressStartRoot =
            controller.rootPositionOfContainer(longPress.position) ?: downRootPos
          var lastRootPos = longPressStartRoot
          var hasMoved = false

          try {
            while (true) {
              val event = awaitPointerEvent(PointerEventPass.Initial)
              val change = event.changes.firstOrNull { it.id == down.id } ?: break
              change.consume()
              if (!change.pressed) {
                if (hasMoved) {
                  controller.endDrag(cancelled = false)
                } else {
                  controller.endDrag(cancelled = true)
                  onLongPressSelectKeyProvider(key)
                }
                return@awaitEachGesture
              }
              val currentRootPos =
                controller.rootPositionOfContainer(change.position)
                  ?: (lastRootPos + change.positionChange())
              if (!hasMoved) {
                val totalDistance = (currentRootPos - longPressStartRoot).getDistance()
                if (totalDistance >= viewConfiguration.touchSlop) {
                  hasMoved = true
                  controller.onDragMovementStarted()
                  val initialDelta = currentRootPos - longPressStartRoot
                  lastRootPos = currentRootPos
                  if (initialDelta != Offset.Zero) {
                    controller.onDragDelta(initialDelta)
                  }
                }
              } else {
                val screenDelta = currentRootPos - lastRootPos
                lastRootPos = currentRootPos
                if (screenDelta != Offset.Zero) {
                  controller.onDragDelta(screenDelta)
                }
              }
            }
            controller.endDrag(cancelled = true)
          } catch (e: Throwable) {
            controller.endDrag(cancelled = true)
            if (e is CancellationException) throw e
          }
        }
      }
    }
}

private class SourceTreeActionButtonElement(private val controller: SourcesTreeReorderController) :
  ModifierNodeElement<SourceTreeActionButtonNode>() {
  override fun create(): SourceTreeActionButtonNode = SourceTreeActionButtonNode(controller)

  override fun update(node: SourceTreeActionButtonNode) {
    node.controller = controller
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "sourceTreeActionButton"
  }

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is SourceTreeActionButtonElement) return false
    return controller === other.controller
  }

  override fun hashCode(): Int = controller.hashCode()
}

private class SourceTreeActionButtonNode(var controller: SourcesTreeReorderController) :
  Modifier.Node(), PointerInputModifierNode {
  override fun onPointerEvent(pointerEvent: PointerEvent, pass: PointerEventPass, bounds: IntSize) {
    if (pass != PointerEventPass.Initial || pointerEvent.type != PointerEventType.Press) return
    val changes = pointerEvent.changes
    for (i in changes.indices) {
      controller.markActionButtonPressed(changes[i].id)
    }
  }

  override fun onCancelPointerInput() = Unit
}

private suspend fun AwaitPointerEventScope.awaitLongPressOrCancellationInitial(
  pointerId: PointerId,
  downRootPos: Offset,
  timeoutMillis: Long,
  touchSlop: Float,
  rootPositionOf: (Offset) -> Offset?,
): PointerInputChange? {
  var currentChange: PointerInputChange? = null
  val liftedOrMoved =
    withTimeoutOrNull(timeoutMillis) {
      while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change =
          event.changes.firstOrNull { it.id == pointerId } ?: return@withTimeoutOrNull true
        if (!change.pressed) {
          return@withTimeoutOrNull true
        }
        val currentRootPos = rootPositionOf(change.position) ?: change.position
        if ((currentRootPos - downRootPos).getDistance() >= touchSlop) {
          return@withTimeoutOrNull true
        }
        currentChange = change
      }
    }
  if (liftedOrMoved == true) {
    return null
  }
  return currentChange ?: currentEvent.changes.firstOrNull { it.id == pointerId && it.pressed }
}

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

private data class MoveSourceSlotResult(
  val tree: DrawerSourceTreeState,
  val movedFeedGroupId: String?,
)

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

internal data class VisibleSourceItem(val key: String, val offset: Float, val size: Float)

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

private fun moveSourceSlotWithResult(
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

private fun buildVisualSlotKeys(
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

private fun findFeedLazyKey(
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

private fun findFeed(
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

private fun groupContainsFeed(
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

private fun findPrecedingExpandedGroupId(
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

private fun String.isGroupKey(): Boolean = startsWith(GroupKeyPrefix)

private fun String.isFeedKey(): Boolean = startsWith(FeedKeyPrefix)

private fun String.extractFeedId(): String = removePrefix(FeedKeyPrefix).substringAfterLast(':')

private fun resolveGroupIdFromFeedKey(key: String): String? {
  val body = key.removePrefix(FeedKeyPrefix)
  val separatorIndex = body.lastIndexOf(':')
  if (separatorIndex <= 0) return null
  val prefix = body.substring(0, separatorIndex)
  return if (prefix == "root") null else prefix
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

private const val GroupKeyPrefix = "Group:"
private const val FeedKeyPrefix = "Feed:"
private const val GroupDropCenterInsetFraction = 0.20f
private const val GroupAutoExpandDwellMs = 500L
private const val MaxGroupIconPreviewCount = 4
private val IndentThreshold = 28.dp
private val AutoScrollThreshold = 48.dp
private val AutoScrollMaxStepPerFrame = 12.dp
