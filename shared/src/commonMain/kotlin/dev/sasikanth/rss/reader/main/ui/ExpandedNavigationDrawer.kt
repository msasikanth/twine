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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.paging.compose.collectAsLazyPagingItems
import dev.sasikanth.rss.reader.app.LocalIsFloatingPane
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.components.ContextActionItem
import dev.sasikanth.rss.reader.components.ContextActionsBottomBar
import dev.sasikanth.rss.reader.components.DesktopScrollbarContentEndPadding
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.feeds.FeedsEvent
import dev.sasikanth.rss.reader.feeds.FeedsState
import dev.sasikanth.rss.reader.feeds.ui.CreateGroupSheet
import dev.sasikanth.rss.reader.feeds.ui.RenameGroupSheet
import dev.sasikanth.rss.reader.feeds.ui.common.AllFeedsHeader
import dev.sasikanth.rss.reader.feeds.ui.common.DrawerSourceSlot
import dev.sasikanth.rss.reader.feeds.ui.common.FeedsSearchBarKey
import dev.sasikanth.rss.reader.feeds.ui.common.OffscreenDraggedSourceOverlay
import dev.sasikanth.rss.reader.feeds.ui.common.SourcesTreeActions
import dev.sasikanth.rss.reader.feeds.ui.common.allSources
import dev.sasikanth.rss.reader.feeds.ui.common.buildDrawerSourceSlots
import dev.sasikanth.rss.reader.feeds.ui.common.pinnedSources
import dev.sasikanth.rss.reader.feeds.ui.common.rememberGroupExpansionMotionState
import dev.sasikanth.rss.reader.feeds.ui.common.rememberSourcesTreeReorderController
import dev.sasikanth.rss.reader.feeds.ui.common.sourcesSearchResults
import dev.sasikanth.rss.reader.feeds.ui.common.sourcesTreeDragContainer
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.Delete
import dev.sasikanth.rss.reader.resources.icons.Edit
import dev.sasikanth.rss.reader.resources.icons.NewGroup
import dev.sasikanth.rss.reader.resources.icons.Pin
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.Tune
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.UnGroup
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.edgeToEdgeVerticalFade
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.ui.lightEnterVertical
import dev.sasikanth.rss.reader.ui.lightExitVertical
import dev.sasikanth.rss.reader.ui.sidebarChildReveal
import dev.sasikanth.rss.reader.utils.Constants
import kotlinx.coroutines.flow.distinctUntilChanged
import org.jetbrains.compose.resources.stringResource
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.actionAddTo
import twine.shared.generated.resources.actionDelete
import twine.shared.generated.resources.actionGroupsTooltip
import twine.shared.generated.resources.actionMoveTo
import twine.shared.generated.resources.actionPin
import twine.shared.generated.resources.actionRename
import twine.shared.generated.resources.actionUngroup
import twine.shared.generated.resources.actionUnpin
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.edit

@Composable
internal fun ExpandedDrawerContent(
  state: FeedsState,
  searchQuery: TextFieldValue,
  selectedDestination: MainDestination,
  onDestinationSelect: (MainDestination) -> Unit,
  dispatch: (FeedsEvent) -> Unit,
  openFeedInfoSheet: (id: String) -> Unit,
  openFeedHealth: () -> Unit,
  openGroupSelectionSheet: () -> Unit,
  closeDrawer: () -> Unit,
  showCloseIcon: Boolean,
  dismissOnSelection: Boolean,
  scrollIndex: Int,
  scrollOffset: Int,
  modifier: Modifier = Modifier,
  reserveTopToggleSpace: Boolean = false,
  extraTopPadding: Dp = 0.dp,
  useDisplayCutoutTopInset: Boolean = false,
  onFloatingCanvas: Boolean = false,
  isDrawerVisible: Boolean = true,
  isMoreExpanded: Boolean = false,
  onToggleMoreExpand: () -> Unit = {},
  onSetMoreExpand: (Boolean) -> Unit = {},
  onScrollPositionChange: (index: Int, offset: Int) -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val isFloatingPane = LocalIsFloatingPane.current
  val topInsetPadding =
    when {
      isFloatingPane -> 0.dp
      useDisplayCutoutTopInset ->
        WindowInsets.systemBars
          .union(WindowInsets.displayCutout)
          .asPaddingValues()
          .calculateTopPadding()
      else -> WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    }
  val navBarBottomPadding =
    if (isFloatingPane) 0.dp
    else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
  val startInsetModifier =
    if (isFloatingPane || onFloatingCanvas) {
      Modifier
    } else {
      Modifier.windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Start))
    }

  Column(modifier = modifier.fillMaxWidth().fillMaxHeight().then(startInsetModifier)) {
    if (reserveTopToggleSpace) {
      Spacer(
        Modifier.requiredHeight(topInsetPadding + extraTopPadding + InlineNavToggleHeaderHeight)
      )
    }

    val scrollbarHoverState = rememberScrollbarHoverState()
    Box(modifier = Modifier.fillMaxWidth().weight(1f).trackScrollbarHover(scrollbarHoverState)) {
      val density = LocalDensity.current
      var contextActionsBarHeightPx by remember { mutableIntStateOf(0) }
      val contextActionsBarHeight = with(density) { contextActionsBarHeightPx.toDp() }
      val bottomContentPadding =
        expandedDrawerBottomContentPadding(
          navBarBottomPadding = navBarBottomPadding,
          contextActionsBarHeight = contextActionsBarHeight,
        )
      val isInSearchMode = searchQuery.text.length >= Constants.MINIMUM_REQUIRED_SEARCH_CHARACTERS
      val searchResults =
        if (isInSearchMode) {
          state.feedsSearchResults.collectAsLazyPagingItems()
        } else {
          null
        }
      val selectedSourceIds =
        remember(state.selectedSources) { state.selectedSources.mapTo(mutableSetOf()) { it.id } }
      var groupToRename by remember { mutableStateOf<FeedGroup?>(null) }
      var showCreateGroupSheet by remember { mutableStateOf(false) }

      val lazyListState =
        rememberLazyListState(
          initialFirstVisibleItemIndex = scrollIndex,
          initialFirstVisibleItemScrollOffset = scrollOffset,
        )
      val haptic = LocalHapticFeedback.current
      val hasSources = state.numberOfFeeds > 0 || state.numberOfFeedGroups > 0
      val pinnedSourceIds =
        remember(state.pinnedSources) { state.pinnedSources.mapTo(mutableSetOf()) { it.id } }
      val treeReorderController =
        rememberSourcesTreeReorderController(
          lazyListState = lazyListState,
          topLevelSources = state.topLevelSources,
          expandedGroupIds = state.expandedGroupIds,
          expandedGroupFeeds = state.expandedGroupFeeds,
          feedsSortOrder = state.feedsSortOrder,
          onGroupExpandChange = { groupId, expanded ->
            dispatch(FeedsEvent.OnSetGroupExpanded(groupId = groupId, expanded = expanded))
          },
          onCommitTreeMutation = { mutation ->
            dispatch(FeedsEvent.OnSourcesTreeUpdated(mutation))
          },
          canDropOnPinned = hasSources,
          pinnedSourceIds = pinnedSourceIds,
          onPinDroppedSource = { source ->
            if (source.pinnedAt == null) {
              dispatch(FeedsEvent.OnSourcePinClicked(source))
            }
          },
        )
      val activeFeedGroups =
        remember(treeReorderController.localTree.topLevelSources) {
          treeReorderController.localTree.topLevelSources.filterIsInstance<FeedGroup>()
        }
      val groupExpansionMotionState =
        rememberGroupExpansionMotionState(
          feedGroups = activeFeedGroups,
          expandedGroupIds = state.expandedGroupIds,
          expandedGroupFeeds = treeReorderController.localTree.expandedGroupFeeds,
        )
      val drawerSourceSlots by
        remember(state.expandedGroupIds, treeReorderController, groupExpansionMotionState) {
          derivedStateOf {
            buildDrawerSourceSlots(
              tree = treeReorderController.localTree,
              expandedGroupIds = state.expandedGroupIds,
              collapsingDraggedGroupId = treeReorderController.temporarilyCollapsedGroupId,
              groupFeedsProvider = { groupId, isExpanded, liveFeeds ->
                groupExpansionMotionState.feedsForGroup(
                  groupId = groupId,
                  isExpanded = isExpanded,
                  liveFeeds = liveFeeds,
                )
              },
            )
          }
        }
      treeReorderController.slotsProvider = { drawerSourceSlots }

      val currentScrollIndex by rememberUpdatedState(scrollIndex)
      val currentScrollOffset by rememberUpdatedState(scrollOffset)
      val currentIsInSearchMode by rememberUpdatedState(isInSearchMode)
      val currentOnScrollPositionChanged by rememberUpdatedState(onScrollPositionChange)
      val currentSourcesCount by rememberUpdatedState(drawerSourceSlots.size)
      val currentHasSources by rememberUpdatedState(hasSources)
      var pendingRestoreScroll by remember {
        mutableStateOf(
          if (scrollIndex > 0 || scrollOffset > 0) scrollIndex to scrollOffset else null
        )
      }

      LaunchedEffect(lazyListState) {
        snapshotFlow { Triple(currentSourcesCount, currentIsInSearchMode, currentHasSources) }
          .distinctUntilChanged()
          .collect { (itemCount, inSearch, hasSources) ->
            if (inSearch) {
              if (pendingRestoreScroll == null) {
                val index = lazyListState.firstVisibleItemIndex
                val offset = lazyListState.firstVisibleItemScrollOffset
                currentOnScrollPositionChanged(index, offset)
                pendingRestoreScroll = index to offset
              }
            } else if (itemCount > 0) {
              val savedScroll = pendingRestoreScroll
              if (savedScroll != null) {
                pendingRestoreScroll = null
                if (
                  lazyListState.firstVisibleItemIndex != savedScroll.first ||
                    lazyListState.firstVisibleItemScrollOffset != savedScroll.second
                ) {
                  lazyListState.scrollToItem(savedScroll.first, savedScroll.second)
                  return@collect
                }
              }
              currentOnScrollPositionChanged(
                lazyListState.firstVisibleItemIndex,
                lazyListState.firstVisibleItemScrollOffset,
              )
            } else if (!hasSources) {
              pendingRestoreScroll = null
              currentOnScrollPositionChanged(
                lazyListState.firstVisibleItemIndex,
                lazyListState.firstVisibleItemScrollOffset,
              )
            }
          }
      }

      LaunchedEffect(lazyListState) {
        snapshotFlow { lazyListState.isScrollInProgress }
          .distinctUntilChanged()
          .collect { isScrolling ->
            if (!isScrolling && !currentIsInSearchMode && pendingRestoreScroll == null) {
              currentOnScrollPositionChanged(
                lazyListState.firstVisibleItemIndex,
                lazyListState.firstVisibleItemScrollOffset,
              )
            }
          }
      }

      DisposableEffect(lazyListState) {
        onDispose {
          if (!currentIsInSearchMode && pendingRestoreScroll == null) {
            currentOnScrollPositionChanged(
              lazyListState.firstVisibleItemIndex,
              lazyListState.firstVisibleItemScrollOffset,
            )
          }
        }
      }

      var localConfig by remember { mutableStateOf(state.navigationDrawerConfig.normalized()) }
      var isDraggingDestination by remember { mutableStateOf(false) }
      var wasMoreAutoExpandedByDrag by remember { mutableStateOf(false) }

      LaunchedEffect(state.navigationDrawerConfig) {
        if (!isDraggingDestination) {
          localConfig = state.navigationDrawerConfig.normalized()
        }
      }

      val effectiveMoreExpanded = isMoreExpanded || isDraggingDestination
      val hasHiddenItems = localConfig.hiddenItems.isNotEmpty()
      val moreExpansionState =
        rememberDrawerMoreExpansionMotionState(
          effectiveMoreExpanded = effectiveMoreExpanded,
          hasHiddenItems = hasHiddenItems,
          isDrawerVisible = isDrawerVisible,
        )
      val showMoreBoundaryItem = hasHiddenItems || isDraggingDestination
      val moreBoundaryTransitionState = remember { MutableTransitionState(showMoreBoundaryItem) }
      moreBoundaryTransitionState.targetState = showMoreBoundaryItem
      val isAtTargetProgress =
        if (effectiveMoreExpanded) {
          moreExpansionState.isAtExpanded
        } else {
          moreExpansionState.isAtCollapsed
        }
      val isMoreAnimating =
        isDrawerMoreExpansionAnimating(
          hasHiddenItems = hasHiddenItems,
          effectiveMoreExpanded = effectiveMoreExpanded,
          isAtTargetProgress = isAtTargetProgress,
          isAnimationRunning = moreExpansionState.isAnimating,
          isMoreBoundaryAnimating = !moreBoundaryTransitionState.isIdle,
        )
      val includeHiddenSlots =
        shouldIncludeHiddenDrawerSlots(
          effectiveMoreExpanded = effectiveMoreExpanded,
          hasVisibleExpansionProgress = moreExpansionState.hasVisibleProgress,
        )
      val resolvedDestinations = remember(localConfig) { resolveDrawerDestinations(localConfig) }
      val drawerSlots =
        remember(localConfig, includeHiddenSlots) {
          buildDrawerReorderableSlots(config = localConfig, includeHidden = includeHiddenSlots)
        }
      val currentDrawerSlots by rememberUpdatedState(drawerSlots)
      val currentLocalConfig by rememberUpdatedState(localConfig)
      val currentPersistedConfig by rememberUpdatedState(state.navigationDrawerConfig)
      val currentIsMoreExpanded by rememberUpdatedState(isMoreExpanded)
      val currentOnSetMoreExpanded by rememberUpdatedState(onSetMoreExpand)

      val reorderableLazyListState =
        rememberReorderableLazyListState(
          lazyListState = lazyListState,
          onMove = { from, to ->
            val updatedSlots =
              moveDrawerReorderableSlot(
                slots = currentDrawerSlots,
                fromKey = from.key,
                toKey = to.key,
              )
            if (updatedSlots != currentDrawerSlots) {
              localConfig =
                resolveConfigFromDrawerSlots(
                  slots = updatedSlots,
                  existingConfig = currentLocalConfig,
                )
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
          },
        )

      val onDestinationDragStarted = {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        wasMoreAutoExpandedByDrag = !currentIsMoreExpanded
        isDraggingDestination = true
      }

      val onDestinationDragStopped = {
        val latestConfig = currentLocalConfig
        val persistedConfig = currentPersistedConfig.normalized()
        isDraggingDestination = false
        if (wasMoreAutoExpandedByDrag) {
          currentOnSetMoreExpanded(false)
          wasMoreAutoExpandedByDrag = false
        } else if (latestConfig.hiddenItems.isEmpty()) {
          currentOnSetMoreExpanded(false)
        }
        if (latestConfig != persistedConfig) {
          dispatch(FeedsEvent.OnNavigationDrawerConfigUpdated(latestConfig))
        }
      }

      val displayedActiveSource = activeDrawerSource(selectedDestination, state.activeSource)
      val onDestinationClick: (MainDestination) -> Unit = { destination ->
        handleDrawerActions(
          actions = resolveDrawerDestinationClick(destination, selectedDestination),
          dispatch = dispatch,
          onDestinationSelected = onDestinationSelect,
          dismissOnSelection = dismissOnSelection,
          closeDrawer = closeDrawer,
        )
      }
      val onSourceClick: (Source) -> Unit = { source ->
        handleDrawerActions(
          actions =
            resolveDrawerSourceClick(
              source = source,
              selectedDestination = selectedDestination,
              activeSource = state.activeSource,
            ),
          dispatch = dispatch,
          onDestinationSelected = onDestinationSelect,
          dismissOnSelection = dismissOnSelection,
          closeDrawer = closeDrawer,
        )
      }

      val canDragSources = !isDraggingDestination && !isInSearchMode && !state.isInMultiSelectMode
      val currentCanDragSources by rememberUpdatedState(canDragSources)
      val currentDrawerSourceSlots by rememberUpdatedState(drawerSourceSlots)
      val currentDispatch by rememberUpdatedState(dispatch)
      val currentOnSourceClick by rememberUpdatedState(onSourceClick)
      val currentOpenFeedInfoSheet by rememberUpdatedState(openFeedInfoSheet)
      val sourcesTreeActions = remember {
        SourcesTreeActions(
          onSourceClick = { source -> currentOnSourceClick(source) },
          onToggleGroupExpanded = { groupId ->
            currentDispatch(FeedsEvent.OnToggleGroupExpanded(groupId))
          },
          onToggleSourceSelection = { source, groupId ->
            currentDispatch(FeedsEvent.OnToggleFeedSelection(source, groupId))
          },
          onPinClick = { source -> currentDispatch(FeedsEvent.OnSourcePinClicked(source)) },
          onFeedEditClick = { feed -> currentOpenFeedInfoSheet(feed.id) },
          onRenameGroupClick = { group -> groupToRename = group },
          onAddToGroupClick = { source ->
            currentDispatch(FeedsEvent.OnSourceAddToGroupClicked(source))
          },
          onMoveToGroupClick = { feed, fromGroupId ->
            currentDispatch(FeedsEvent.OnSourceMoveToGroupClicked(feed, fromGroupId))
          },
          onUngroupFeedClick = { feedId, groupId ->
            currentDispatch(FeedsEvent.OnUngroupFeedClicked(feedId, groupId))
          },
          onRemoveSourceClick = { source ->
            currentDispatch(FeedsEvent.OnDeleteSourceClicked(source))
          },
          onMarkAsReadClick = { source ->
            currentDispatch(FeedsEvent.OnMarkSourceAsReadClicked(source))
          },
        )
      }
      val offscreenDraggedSlot by
        remember(treeReorderController) {
          derivedStateOf {
            val key = treeReorderController.draggingKey
            if (key != null && !treeReorderController.isDraggedItemVisible()) {
              currentDrawerSourceSlots.firstOrNull { it.lazyKey == key }
            } else {
              null
            }
          }
        }

      LazyColumn(
        modifier =
          Modifier.fillMaxSize()
            .imePadding()
            .sourcesTreeDragContainer(
              enabledProvider = { currentCanDragSources },
              controller = treeReorderController,
              haptic = haptic,
              onLongPressSelectKeyProvider = { key ->
                when (val slot = currentDrawerSourceSlots.firstOrNull { it.lazyKey == key }) {
                  is DrawerSourceSlot.Group -> {
                    currentDispatch(FeedsEvent.OnToggleFeedSelection(slot.group, null))
                  }
                  is DrawerSourceSlot.GroupFeed -> {
                    currentDispatch(FeedsEvent.OnToggleFeedSelection(slot.feed, slot.groupId))
                  }
                  is DrawerSourceSlot.RootFeed -> {
                    currentDispatch(FeedsEvent.OnToggleFeedSelection(slot.feed, null))
                  }
                  null -> Unit
                }
              },
            )
            .edgeToEdgeVerticalFade(
              listState = lazyListState,
              includeStatusBarInset = !reserveTopToggleSpace,
            ),
        state = lazyListState,
        contentPadding =
          PaddingValues(
            top = if (reserveTopToggleSpace) 0.dp else topInsetPadding + extraTopPadding,
            end = DesktopScrollbarContentEndPadding,
            bottom = bottomContentPadding,
          ),
        overscrollEffect = null,
      ) {
        if (showCloseIcon) {
          item(key = "CloseButtonHeader", contentType = "Header") {
            Box(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
              CircularIconButton(
                modifier = Modifier.align(Alignment.CenterStart),
                icon = TwineIcons.Close,
                label = stringResource(Res.string.buttonGoBack),
                onClick = closeDrawer,
              )
            }

            Spacer(Modifier.requiredHeight(16.dp))
          }
        } else if (!reserveTopToggleSpace) {
          item(key = "TopSpacerHeader", contentType = "Header") {
            Spacer(Modifier.requiredHeight(8.dp))
          }
        }

        item(key = MainDestination.Home.name, contentType = "MainDestination") {
          NavigationDrawerDestinationItem(
            destination = MainDestination.Home,
            selected = selectedDestination == MainDestination.Home && displayedActiveSource == null,
            onClick = { onDestinationClick(MainDestination.Home) },
            badge = null,
          )
        }

        items(items = drawerSlots, key = { it.lazyKey }, contentType = { it.contentType }) { slot ->
          when (slot) {
            is DrawerReorderableSlot.Destination -> {
              val destination = slot.item.toMainDestination()
              val isDesktop = platform is Platform.Desktop
              val isHiddenSlot = slot.item in localConfig.hiddenItems
              val isInteractive =
                isDrawerDestinationInteractive(
                  isHiddenSlot = isHiddenSlot,
                  effectiveMoreExpanded = effectiveMoreExpanded,
                )
              val animateItemModifier =
                if (isHiddenSlot) {
                  Modifier.animateItem(
                    fadeInSpec = null,
                    placementSpec =
                      if (isMoreAnimating) {
                        null
                      } else {
                        floatingSpatialSpring(IntOffset.VisibilityThreshold)
                      },
                    fadeOutSpec = null,
                  )
                } else {
                  Modifier.animateItem()
                }
              ReorderableItem(
                state = reorderableLazyListState,
                key = slot.lazyKey,
                enabled = isInteractive,
                animateItemModifier = animateItemModifier,
              ) { isDragging ->
                val dragHandleModifier =
                  if (isDesktop) {
                    Modifier.draggableHandle(
                        enabled = isInteractive,
                        onDragStarted = { onDestinationDragStarted() },
                        onDragStopped = { onDestinationDragStopped() },
                      )
                      .pointerHoverIcon(PointerIcon.Hand)
                  } else {
                    null
                  }
                val rowDragModifier =
                  if (!isDesktop) {
                    Modifier.longPressDraggableHandle(
                      enabled = isInteractive,
                      onDragStarted = { onDestinationDragStarted() },
                      onDragStopped = { onDestinationDragStopped() },
                    )
                  } else {
                    Modifier
                  }

                NavigationDrawerDestinationItem(
                  destination = destination,
                  selected = selectedDestination == destination,
                  onClick = { onDestinationClick(destination) },
                  enabled = isInteractive,
                  badge =
                    when {
                      destination == MainDestination.Downloads &&
                        (state.audioDownloadsSummary.completedCount +
                          state.audioDownloadsSummary.activeCount) > 0 -> {
                        { DownloadsDrawerBadge(summary = state.audioDownloadsSummary) }
                      }
                      destination == MainDestination.Insights &&
                        (state.readingProgress.hasGoal ||
                          state.readingProgress.currentStreakDays > 0) -> {
                        { InsightsDrawerBadge(progress = state.readingProgress) }
                      }
                      else -> null
                    },
                  isDragging = isDragging,
                  dragHandleModifier = dragHandleModifier,
                  modifier =
                    Modifier.sidebarChildReveal {
                        hiddenDrawerSlotRevealProgress(
                          isHiddenSlot = isHiddenSlot,
                          isDraggingItem = isDragging,
                          expansionProgress = moreExpansionState.progress,
                        )
                      }
                      .then(rowDragModifier),
                )
              }
            }

            DrawerReorderableSlot.SettingsAndMoreBoundary -> {
              ReorderableItem(state = reorderableLazyListState, key = slot.lazyKey) { _ ->
                Column(modifier = Modifier.fillMaxWidth()) {
                  NavigationDrawerDestinationItem(
                    destination = MainDestination.Settings,
                    selected = selectedDestination == MainDestination.Settings,
                    onClick = { onDestinationClick(MainDestination.Settings) },
                    badge = null,
                  )

                  AnimatedVisibility(
                    visibleState = moreBoundaryTransitionState,
                    enter =
                      fadeIn(animationSpec = FloatingEnterEffectSpec) +
                        expandVertically(animationSpec = floatingSpatialSpring()),
                    exit =
                      fadeOut(animationSpec = FloatingExitEffectSpec) +
                        shrinkVertically(animationSpec = floatingSpatialSpring()),
                  ) {
                    NavigationDrawerMoreItem(
                      expanded = effectiveMoreExpanded,
                      selected =
                        !effectiveMoreExpanded &&
                          resolvedDestinations.isHiddenSelected(selectedDestination),
                      onClick = onToggleMoreExpand,
                    )
                  }
                }
              }
            }
          }
        }

        item(key = "DestinationsDivider", contentType = "Divider") {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .height(DividerDefaults.Thickness)
                .drawBehind { drawRect(colorScheme.outlineVariant) }
          )
        }

        item(key = "AllFeedsHeader", contentType = "AllFeedsHeader") {
          AllFeedsHeader(
            feedsCount = state.numberOfFeeds,
            groupsCount = state.numberOfFeedGroups,
            visibleFeedsCount = state.visibleFeedsCount,
            feedsSortOrder = state.feedsSortOrder,
            hideFeedsWithoutUnreadPosts = state.hideFeedsWithoutUnreadPosts,
            onFeedsSortChange = { dispatch(FeedsEvent.OnFeedSortOrderChanged(it)) },
            onHideFeedsWithoutUnreadPostsChange = {
              dispatch(FeedsEvent.OnHideFeedsWithoutUnreadPostsChanged(it))
            },
            issueFeedsCount = state.issueFeedsCount,
            onFeedHealthClick = {
              if (dismissOnSelection) {
                closeDrawer()
              }
              openFeedHealth()
            },
            onAddNewFeedClick = { dispatch(FeedsEvent.OnNewFeedClicked) },
            onCreateNewGroupClick = { showCreateGroupSheet = true },
          )
        }

        pinnedSources(
          pinnedSources = state.pinnedSources,
          activeSource = displayedActiveSource,
          suppressPlacementAnimations = isMoreAnimating,
          showEmptyPlaceholder = hasSources,
          isPinnedDropTarget = treeReorderController.isHoveringPinnedDropTarget,
          onSourceClick = onSourceClick,
          onPinClick = { dispatch(FeedsEvent.OnSourcePinClicked(it)) },
          onPinnedSourceOrderChanged = { dispatch(FeedsEvent.OnPinnedSourcePositionChanged(it)) },
          onMarkAsReadClick = { dispatch(FeedsEvent.OnMarkSourceAsReadClicked(it)) },
          onFeedEditClick = { openFeedInfoSheet(it.id) },
          onRenameGroupClick = { groupToRename = it },
          onRemoveSourceClick = { dispatch(FeedsEvent.OnDeleteSourceClicked(it)) },
        )

        item(key = FeedsSearchBarKey, contentType = "SearchBar") {
          androidx.compose.animation.AnimatedVisibility(
            visible = hasSources,
            enter = fadeIn(),
            exit = fadeOut(),
          ) {
            SearchBar(
              query = searchQuery,
              onQueryChange = { dispatch(FeedsEvent.SearchQueryChanged(it)) },
              onClearClick = { dispatch(FeedsEvent.ClearSearchQuery) },
            )
          }
        }

        if (state.numberOfFeeds == 0 && state.numberOfFeedGroups == 0 && !isInSearchMode) {
          item(key = "NoFeeds", contentType = "NoFeeds") { NoFeeds() }
        } else {
          if (isInSearchMode && searchResults != null) {
            sourcesSearchResults(
              searchResults = searchResults,
              selectedSourceIds = selectedSourceIds,
              activeSource = displayedActiveSource,
              canShowUnreadPostsCount = state.canShowUnreadPostsCount,
              isInMultiSelectMode = state.isInMultiSelectMode,
              onSourceClick = onSourceClick,
              onToggleSourceSelection = { dispatch(FeedsEvent.OnToggleFeedSelection(it)) },
              onPinClick = { dispatch(FeedsEvent.OnSourcePinClicked(it)) },
              onSourceEditClick = { openFeedInfoSheet(it.id) },
              onAddToGroupClick = { dispatch(FeedsEvent.OnSourceAddToGroupClicked(it)) },
              onRemoveSourceClick = { dispatch(FeedsEvent.OnDeleteSourceClicked(it)) },
              onMarkAsReadClick = { dispatch(FeedsEvent.OnMarkSourceAsReadClicked(it)) },
            )
          } else {
            allSources(
              slots = drawerSourceSlots,
              expandedGroupIds = state.expandedGroupIds,
              groupExpansionMotionState = groupExpansionMotionState,
              treeReorderController = treeReorderController,
              hideFeedsWithoutUnreadPosts = state.hideFeedsWithoutUnreadPosts,
              selectedSourceIds = selectedSourceIds,
              activeSource = displayedActiveSource,
              canShowUnreadPostsCount = state.canShowUnreadPostsCount,
              isInMultiSelectMode = state.isInMultiSelectMode,
              canDragSources = !isDraggingDestination && !isInSearchMode,
              actions = sourcesTreeActions,
              suppressPlacementAnimations = isMoreAnimating,
              haptic = haptic,
            )
          }
        }
      }

      val draggedOverlaySlot = offscreenDraggedSlot
      if (draggedOverlaySlot != null) {
        OffscreenDraggedSourceOverlay(
          slot = draggedOverlaySlot,
          expandedGroupIds = state.expandedGroupIds,
          treeReorderController = treeReorderController,
          canShowUnreadPostsCount = state.canShowUnreadPostsCount,
          modifier = Modifier.fillMaxWidth().padding(end = DesktopScrollbarContentEndPadding),
        )
      }

      VerticalScrollbar(
        listState = lazyListState,
        hoverState = scrollbarHoverState,
        modifier =
          Modifier.align(Alignment.CenterEnd)
            .fillMaxHeight()
            .padding(
              top = (if (reserveTopToggleSpace) 0.dp else topInsetPadding + extraTopPadding) + 8.dp,
              bottom = navBarBottomPadding + 8.dp,
              end = 2.dp,
            ),
      )

      Box(
        modifier =
          Modifier.fillMaxWidth().align(Alignment.BottomCenter).onSizeChanged { size ->
            contextActionsBarHeightPx = size.height
          }
      ) {
        androidx.compose.animation.AnimatedVisibility(
          visible = state.isInMultiSelectMode || state.showDeleteConfirmation,
          enter = lightEnterVertical(),
          exit = lightExitVertical(),
        ) {
          val areGroupsSelected = state.selectedSources.any { it is FeedGroup }
          val tooltip: @Composable (() -> Unit)? =
            if (areGroupsSelected) {
              { Text(text = stringResource(Res.string.actionGroupsTooltip)) }
            } else {
              null
            }

          ContextActionsBottomBar(
            tooltip = tooltip,
            onCancel = { dispatch(FeedsEvent.CancelSourcesSelection) },
            isMultiSelectMode = state.isInMultiSelectMode,
            showDeleteConfirmation = state.showDeleteConfirmation,
            sourceToDelete = state.singleSourceToDelete,
            floating = onFloatingCanvas,
            onConfirmDelete = { dispatch(FeedsEvent.DeleteSelectedSources) },
            onDismissDeleteConfirmation = { dispatch(FeedsEvent.DismissDeleteConfirmation) },
          ) {
            val areSelectedFeedsPinned = state.selectedSources.all { it.pinnedAt != null }
            val areAllGroupedFeeds = state.areAllSelectedSourcesGroupedFeeds

            val pinActionLabel =
              if (areSelectedFeedsPinned) stringResource(Res.string.actionUnpin)
              else stringResource(Res.string.actionPin)

            ContextActionItem(
              modifier = Modifier.weight(1f),
              icon = TwineIcons.Pin,
              label = pinActionLabel,
              onClick = {
                if (areSelectedFeedsPinned) {
                  dispatch(FeedsEvent.UnPinSelectedSources)
                } else {
                  dispatch(FeedsEvent.PinSelectedSources)
                }
              },
            )

            ContextActionItem(
              modifier = Modifier.weight(1f),
              icon = TwineIcons.NewGroup,
              label =
                if (areAllGroupedFeeds) {
                  stringResource(Res.string.actionMoveTo)
                } else {
                  stringResource(Res.string.actionAddTo)
                },
              enabled = !areGroupsSelected,
              onClick = { openGroupSelectionSheet() },
            )

            ContextActionItem(
              modifier = Modifier.weight(1f),
              icon = TwineIcons.Delete,
              label = stringResource(Res.string.actionDelete),
              onClick = { dispatch(FeedsEvent.DeleteSelectedSourcesClicked) },
            )

            if (areAllGroupedFeeds) {
              ContextActionItem(
                modifier = Modifier.weight(1f),
                icon = TwineIcons.UnGroup,
                label = stringResource(Res.string.actionUngroup),
                onClick = { dispatch(FeedsEvent.UngroupSelectedFeeds) },
              )
            } else if (state.selectedSources.size == 1) {
              val selectedSource = state.selectedSources.first()
              val isGroup = selectedSource is FeedGroup
              val editIcon = if (isGroup) TwineIcons.Edit else TwineIcons.Tune
              val editLabel =
                if (isGroup) stringResource(Res.string.actionRename)
                else stringResource(Res.string.edit)

              ContextActionItem(
                modifier = Modifier.weight(1f),
                icon = editIcon,
                label = editLabel,
                onClick = {
                  when (selectedSource) {
                    is Feed -> openFeedInfoSheet(selectedSource.id)
                    is FeedGroup -> groupToRename = selectedSource
                  }

                  dispatch(FeedsEvent.CancelSourcesSelection)
                },
              )
            }
          }
        }
      }

      val renameTarget = groupToRename
      if (renameTarget != null) {
        RenameGroupSheet(
          feedGroup = renameTarget,
          onRename = { newName ->
            dispatch(
              FeedsEvent.OnGroupNameUpdated(newGroupName = newName, groupId = renameTarget.id)
            )
            groupToRename = null
          },
          onDismiss = { groupToRename = null },
        )
      }

      if (showCreateGroupSheet) {
        CreateGroupSheet(
          onCreate = { name ->
            dispatch(FeedsEvent.OnCreateGroup(name))
            showCreateGroupSheet = false
          },
          onDismiss = { showCreateGroupSheet = false },
        )
      }
    }
  }
}

internal fun expandedDrawerBottomContentPadding(
  navBarBottomPadding: Dp,
  contextActionsBarHeight: Dp = 0.dp,
): Dp {
  val defaultBottomPadding = navBarBottomPadding + ExpandedDrawerBottomContentPadding
  val actionsBarBottomPadding =
    if (contextActionsBarHeight > 0.dp) {
      contextActionsBarHeight + ContextActionsBarClearancePadding
    } else {
      0.dp
    }
  return maxOf(defaultBottomPadding, actionsBarBottomPadding)
}

private val ExpandedDrawerBottomContentPadding = 200.dp
private val ContextActionsBarClearancePadding = 24.dp
