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
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.data.repository.FeedsOrderBy
import dev.sasikanth.rss.reader.feeds.SourcesTreeMutation
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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
  private val pointerTracker = SourceTreePointerTracker()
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

  fun updateContainerCoordinates(coordinates: LayoutCoordinates) =
    pointerTracker.updateContainerCoordinates(coordinates)

  fun rootPositionOfContainer(localPosition: Offset): Offset? =
    pointerTracker.rootPositionOfContainer(localPosition)

  fun updateItemCoordinates(key: String, coordinates: LayoutCoordinates) =
    pointerTracker.updateItemCoordinates(key, coordinates)

  fun removeItemCoordinates(key: String) = pointerTracker.removeItemCoordinates(key)

  fun markActionButtonPressed(pointerId: PointerId) =
    pointerTracker.markActionButtonPressed(pointerId)

  fun consumeActionButtonPress(pointerId: PointerId): Boolean =
    pointerTracker.consumeActionButtonPress(pointerId)

  fun isListScrolling(): Boolean = lazyListState.isScrollInProgress

  fun findItemKeyAtRootPosition(rootPosition: Offset): String? =
    pointerTracker.findItemKeyAtRootPosition(rootPosition)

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
      val updatedLocal =
        mergeAutoExpandedGroupFeeds(
          tree = localTree,
          autoExpandedGroupIds = autoExpandedGroupIds,
          expandedGroupFeeds = expandedGroupFeeds,
        )
      if (updatedLocal !== localTree) {
        localTree = updatedLocal
        preDragTree?.let { currentPreDrag ->
          val updatedPreDrag =
            mergeAutoExpandedGroupFeeds(
              tree = currentPreDrag,
              autoExpandedGroupIds = autoExpandedGroupIds,
              expandedGroupFeeds = expandedGroupFeeds,
            )
          if (updatedPreDrag !== currentPreDrag) {
            preDragTree = updatedPreDrag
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
    val dragTarget =
      resolveDragStartTarget(
        key = key,
        slot = slot,
        tree = localTree,
        expandedGroupIds = currentExpandedGroupIdsProvider(),
      ) ?: return false

    clearSettleAnimation()
    resetDragSessionState()

    draggingKey = key
    initialDraggingKey = key
    hasDragMovementStarted = collapseExpandedGroup
    initialItemOffsetY = itemInfo.offset.toFloat()
    initialItemHeight = itemInfo.size.toFloat()
    draggedDelta = Offset.Zero
    indentAnchorX = 0f
    preDragTree = localTree

    activeDraggedSource = dragTarget.source
    activeDraggedFeedId = dragTarget.feedId
    activeDraggedFeedGroupId = dragTarget.feedGroupId
    initialDraggedFeedGroupId = dragTarget.feedGroupId

    val groupIdToCollapse = dragTarget.expandedGroupIdToCollapse
    if (groupIdToCollapse != null) {
      if (collapseExpandedGroup) {
        applyTemporaryGroupCollapse(groupIdToCollapse)
      } else {
        pendingCollapseGroupId = groupIdToCollapse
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
    collapsedGroupSpacerHeightPx =
      computeCollapsedGroupSpacerHeightPx(
        slots = slotsProvider(),
        visibleItems = lazyListState.layoutInfo.visibleItemsInfo,
        groupId = groupId,
      )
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
    val didChangeOrder = hadOrderChange
    val autoExpandedSnapshot = autoExpandedGroupIds.toSet()

    cancelDwellAutoExpand()
    autoScrollJob?.cancel()
    autoScrollJob = null

    val isActiveItemVisible = lazyListState.layoutInfo.visibleItemsInfo.any { it.key == activeKey }
    val settleStart = translationYFor(activeKey)
    resetDragSessionState()

    if (cancelled || preDrag == null) {
      if (preDrag != null) localTree = preDrag
      collapseAutoExpandedGroups(autoExpandedSnapshot)
      if (isActiveItemVisible) launchSettleAnimation(activeKey, settleStart)
      else clearSettleAnimation()
      return
    }

    if (wasHoveringPinned && canPinOnDrop && draggedSource != null) {
      localTree = preDrag
      collapseAutoExpandedGroups(autoExpandedSnapshot)
      clearSettleAnimation()
      onPinDroppedSourceProvider(draggedSource)
      return
    }

    var finalTree = localTree
    var droppedOnGroupHeader = false

    if (draggedFeedId != null && hoveredGroupId != null) {
      val droppedTree =
        tryDropFeedOntoGroupHeader(
          tree = finalTree,
          draggedFeedId = draggedFeedId,
          hoveredGroupId = hoveredGroupId,
          currentFeedGroupId = currentFeedGroupId,
        )
      if (droppedTree != null) {
        finalTree = droppedTree
        droppedOnGroupHeader = true
        localTree = finalTree
      }
    }

    val finalFeedGroupId =
      when {
        draggedFeedId == null -> null
        droppedOnGroupHeader -> hoveredGroupId
        else -> currentFeedGroupId
      }

    collapseAutoExpandedGroups(autoExpandedSnapshot, keepGroupId = finalFeedGroupId)

    val mutation =
      buildSourcesTreeMutation(
        preDragTree = preDrag,
        finalTree = finalTree,
        draggedFeedId = draggedFeedId,
        initialFeedGroupId = startFeedGroupId,
        finalFeedGroupId = finalFeedGroupId,
        droppedOnGroupHeader = droppedOnGroupHeader,
        hadOrderChange = didChangeOrder,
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
      clearSettleAnimation()
    }
  }

  private fun collapseAutoExpandedGroups(groupIds: Set<String>, keepGroupId: String? = null) {
    groupIds.forEach { groupId ->
      if (groupId != keepGroupId) onSetGroupExpandedProvider(groupId, false)
    }
  }

  private fun resetDragSessionState() {
    draggingKey = null
    initialDraggingKey = null
    hasDragMovementStarted = false
    hadOrderChange = false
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
  }

  private fun clearSettleAnimation() {
    settleJob?.cancel()
    settlingKey = null
  }

  private fun launchSettleAnimation(activeKey: String, settleStart: Float) {
    if (abs(settleStart) < 0.5f) {
      clearSettleAnimation()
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
    val visibleSourceItems = visibleItems.toVisibleSourceItems()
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
      val targetGroupId =
        resolveHoveredDropGroupId(
          visibleItems = visibleSourceItems,
          tree = localTree,
          draggedFeedId = draggedFeedId,
          activeDraggedFeedGroupId = activeDraggedFeedGroupId,
          draggedCenterY = draggedCenterY,
        )
      if (targetGroupId != null) {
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
      val moveResult =
        moveSourceSlotWithResult(
          tree = localTree,
          expandedGroupIds = effectiveExpandedIds,
          fromKey = activeKey,
          toKey = targetKey,
          movingDown = movingDown,
          fromGroupId = activeDraggedFeedGroupId,
          slots = currentSlots,
        )
      if (moveResult.tree != localTree) {
        if (currentItem != null && swapTarget != null) {
          anchorScrollIfNeeded(currentItem.index, swapTarget.index)
        }
        applyTreeOrderUpdate(
          nextTree = moveResult.tree,
          draggedFeedId = draggedFeedId,
          nextFeedGroupId = moveResult.movedFeedGroupId,
          effectiveExpandedIds = effectiveExpandedIds,
        )
      }
      return
    }

    if (draggedFeedId != null && hoveredDropGroupId == null) {
      val deltaX = (draggedDelta.x - indentAnchorX) * if (isRtl) -1f else 1f
      val indentResult =
        tryHorizontalIndentOrOutdent(
          tree = localTree,
          draggedFeedId = draggedFeedId,
          currentGroupId = activeDraggedFeedGroupId,
          effectiveExpandedIds = effectiveExpandedIds,
          deltaX = deltaX,
          indentThresholdPx = indentThresholdPx,
        )
      if (indentResult != null) {
        applyTreeOrderUpdate(
          nextTree = indentResult.tree,
          draggedFeedId = draggedFeedId,
          nextFeedGroupId = indentResult.movedFeedGroupId,
          effectiveExpandedIds = effectiveExpandedIds,
        )
      }
    }
  }

  private fun applyTreeOrderUpdate(
    nextTree: DrawerSourceTreeState,
    draggedFeedId: String?,
    nextFeedGroupId: String?,
    effectiveExpandedIds: Set<String>,
  ) {
    localTree = nextTree
    hadOrderChange = true
    indentAnchorX = draggedDelta.x
    if (draggedFeedId != null) {
      activeDraggedFeedGroupId = nextFeedGroupId
      findFeedLazyKey(
          tree = localTree,
          expandedGroupIds = effectiveExpandedIds,
          feedId = draggedFeedId,
          groupId = activeDraggedFeedGroupId,
        )
        ?.let { draggingKey = it }
    }
    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
            scrollDelta =
              clampAutoScrollDelta(
                scrollDelta = scrollDelta,
                visibleItems = layoutInfo.visibleItemsInfo.toVisibleSourceItems(),
                slots = slotsProvider(),
                canDropOnPinned = canPinActiveDraggedSource(),
                contentViewportStart = contentViewportStart,
                viewportEnd = viewportEnd,
              )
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

private const val GroupAutoExpandDwellMs = 500L
private val IndentThreshold = 28.dp
private val AutoScrollThreshold = 48.dp
private val AutoScrollMaxStepPerFrame = 12.dp
