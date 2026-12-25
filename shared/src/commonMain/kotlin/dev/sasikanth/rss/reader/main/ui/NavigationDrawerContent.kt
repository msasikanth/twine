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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateStartPadding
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
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import dev.sasikanth.rss.reader.app.FloatingPaneContainer
import dev.sasikanth.rss.reader.app.FoldableDrawerWidth
import dev.sasikanth.rss.reader.app.InlineNavRailWidth
import dev.sasikanth.rss.reader.app.LocalIsFloatingPane
import dev.sasikanth.rss.reader.app.floatingPaneOuterTopPadding
import dev.sasikanth.rss.reader.app.foldableCanvasColor
import dev.sasikanth.rss.reader.app.inlineNavExpandedDrawerPanePadding
import dev.sasikanth.rss.reader.components.ActionTooltip
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.components.ContextActionItem
import dev.sasikanth.rss.reader.components.ContextActionsBottomBar
import dev.sasikanth.rss.reader.components.DesktopScrollbarContentEndPadding
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.DropdownMenuDivider
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.AudioDownloadsSummary
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.ReadingProgressSummary
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.core.model.local.SourceType
import dev.sasikanth.rss.reader.feeds.FeedsEvent
import dev.sasikanth.rss.reader.feeds.FeedsState
import dev.sasikanth.rss.reader.feeds.FeedsViewModel
import dev.sasikanth.rss.reader.feeds.ui.FeedGroupIconGrid
import dev.sasikanth.rss.reader.feeds.ui.RenameGroupSheet
import dev.sasikanth.rss.reader.feeds.ui.common.AllFeedsHeader
import dev.sasikanth.rss.reader.feeds.ui.common.allSources
import dev.sasikanth.rss.reader.feeds.ui.common.pinnedSources
import dev.sasikanth.rss.reader.feeds.ui.common.rememberGroupExpansionMotionState
import dev.sasikanth.rss.reader.feeds.ui.common.sourcesSearchResults
import dev.sasikanth.rss.reader.resources.icons.ArrowDown
import dev.sasikanth.rss.reader.resources.icons.CheckCircle
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.Delete
import dev.sasikanth.rss.reader.resources.icons.DragIndicator
import dev.sasikanth.rss.reader.resources.icons.Edit
import dev.sasikanth.rss.reader.resources.icons.MarkAllAsRead
import dev.sasikanth.rss.reader.resources.icons.Menu
import dev.sasikanth.rss.reader.resources.icons.MenuOpen
import dev.sasikanth.rss.reader.resources.icons.ModeHeat
import dev.sasikanth.rss.reader.resources.icons.MoreHorizFilled
import dev.sasikanth.rss.reader.resources.icons.NewGroup
import dev.sasikanth.rss.reader.resources.icons.Pin
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.RemoveFeed
import dev.sasikanth.rss.reader.resources.icons.Tune
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.UnGroup
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.SidebarExpansionSpring
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.edgeToEdgeVerticalFade
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.ui.lightEnterVertical
import dev.sasikanth.rss.reader.ui.lightExitVertical
import dev.sasikanth.rss.reader.ui.sidebarChildReveal
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.KeyboardState
import dev.sasikanth.rss.reader.utils.keyboardVisibilityAsState
import dev.sasikanth.rss.reader.utils.onPointerContextMenu
import dev.sasikanth.rss.reader.utils.onPointerHoverChanged
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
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
import twine.shared.generated.resources.cdDragToReorder
import twine.shared.generated.resources.commandHideSidebar
import twine.shared.generated.resources.commandShowSidebar
import twine.shared.generated.resources.edit
import twine.shared.generated.resources.feedOptionRemove
import twine.shared.generated.resources.feedsLetsStart
import twine.shared.generated.resources.feedsSearchHint
import twine.shared.generated.resources.markAllAsRead
import twine.shared.generated.resources.navigationDrawerLess
import twine.shared.generated.resources.navigationDrawerMore

private val NavigationItemShape = SmoothRoundedCornerShape(16.dp)
private val SelectedSourceColorShape = SmoothRoundedCornerShape(12.dp)
private val SourceIconShape = SmoothRoundedCornerShape(8.dp)
private val SearchBarShape = RoundedCornerShape(50)
private val ExpandedDrawerBottomContentPadding = 200.dp
private val ContextActionsBarClearancePadding = 24.dp
internal val InlineNavToggleButtonSize = 40.dp
internal val InlineNavToggleHeaderHeight = 64.dp
internal val InlineNavToggleButtonTopPadding = 12.dp
internal val InlineNavToggleButtonStartPadding =
  (InlineNavRailWidth - InlineNavToggleButtonSize) / 2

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

internal data class InlineNavigationTransitionAlphas(
  val collapsedAlpha: Float,
  val expandedSurfaceAlpha: Float,
  val expandedContentAlpha: Float,
)

internal fun inlineNavigationTransitionAlphas(progress: Float): InlineNavigationTransitionAlphas {
  val p = progress.coerceIn(0f, 1f)
  return InlineNavigationTransitionAlphas(
    collapsedAlpha = 1f - smoothStep(edge0 = 0f, edge1 = 0.28f, x = p),
    expandedSurfaceAlpha = smoothStep(edge0 = 0.04f, edge1 = 0.40f, x = p),
    expandedContentAlpha = smoothStep(edge0 = 0.20f, edge1 = 0.82f, x = p),
  )
}

private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
  val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
  return t * t * (3f - 2f * t)
}

internal fun shouldIncludeHiddenDrawerSlots(
  effectiveMoreExpanded: Boolean,
  hasVisibleExpansionProgress: Boolean,
): Boolean = effectiveMoreExpanded || hasVisibleExpansionProgress

internal fun hiddenDrawerSlotRevealProgress(
  isHiddenSlot: Boolean,
  isDraggingItem: Boolean,
  expansionProgress: Float,
): Float = if (!isHiddenSlot || isDraggingItem) 1f else expansionProgress.coerceIn(0f, 1f)

internal fun isDrawerDestinationInteractive(
  isHiddenSlot: Boolean,
  effectiveMoreExpanded: Boolean,
): Boolean = !isHiddenSlot || effectiveMoreExpanded

internal fun isDrawerMoreExpansionAnimating(
  hasHiddenItems: Boolean,
  effectiveMoreExpanded: Boolean,
  isAtTargetProgress: Boolean,
  isAnimationRunning: Boolean,
  isMoreBoundaryAnimating: Boolean = false,
): Boolean =
  isMoreBoundaryAnimating || (hasHiddenItems && (isAnimationRunning || !isAtTargetProgress))

@Stable
internal class DrawerMoreExpansionMotionState(initialExpanded: Boolean = false) {
  private val animatable = Animatable(if (initialExpanded) 1f else 0f)
  private var animationJob: Job? = null

  var isAnimating by mutableStateOf(false)
    private set

  val progress: Float
    get() = animatable.value

  val hasVisibleProgress: Boolean by derivedStateOf { animatable.value > 0f }

  val isAtExpanded: Boolean by derivedStateOf { animatable.value == 1f }

  val isAtCollapsed: Boolean by derivedStateOf { animatable.value == 0f }

  fun sync(
    scope: CoroutineScope,
    effectiveMoreExpanded: Boolean,
    hasHiddenItems: Boolean,
    isDrawerVisible: Boolean,
  ) {
    animationJob?.cancel()
    animationJob = null

    val target = if (effectiveMoreExpanded) 1f else 0f
    if (!isDrawerVisible) {
      isAnimating = false
      if (animatable.value != 0f) {
        var job: Job? = null
        job =
          scope.launch {
            try {
              animatable.snapTo(0f)
            } finally {
              if (animationJob === job) {
                animationJob = null
              }
            }
          }
        animationJob = job
      }
      return
    }

    if (!hasHiddenItems) {
      isAnimating = false
      if (animatable.value != target) {
        var job: Job? = null
        job =
          scope.launch {
            try {
              animatable.snapTo(target)
            } finally {
              if (animationJob === job) {
                animationJob = null
              }
            }
          }
        animationJob = job
      }
      return
    }

    if (animatable.value == target && !animatable.isRunning) {
      isAnimating = false
      return
    }

    isAnimating = true
    var job: Job? = null
    job =
      scope.launch {
        try {
          animatable.animateTo(target, animationSpec = SidebarExpansionSpring)
        } finally {
          if (animationJob === job) {
            animationJob = null
            isAnimating = false
          }
        }
      }
    animationJob = job
  }
}

@Composable
private fun rememberDrawerMoreExpansionMotionState(
  effectiveMoreExpanded: Boolean,
  hasHiddenItems: Boolean,
  isDrawerVisible: Boolean,
): DrawerMoreExpansionMotionState {
  val state = remember { DrawerMoreExpansionMotionState() }
  val animationScope = rememberCoroutineScope()

  LaunchedEffect(effectiveMoreExpanded, hasHiddenItems, isDrawerVisible) {
    state.sync(
      scope = animationScope,
      effectiveMoreExpanded = effectiveMoreExpanded,
      hasHiddenItems = hasHiddenItems,
      isDrawerVisible = isDrawerVisible,
    )
  }

  return state
}

internal fun activeDrawerSource(
  selectedDestination: MainDestination,
  activeSource: Source?,
): Source? = if (selectedDestination == MainDestination.Home) activeSource else null

internal sealed interface DrawerSelectionAction {
  data object ClearActiveSource : DrawerSelectionAction

  data class SelectSource(val source: Source) : DrawerSelectionAction

  data class Navigate(val destination: MainDestination) : DrawerSelectionAction
}

internal fun resolveDrawerDestinationClick(
  destination: MainDestination,
  selectedDestination: MainDestination,
): List<DrawerSelectionAction> = buildList {
  if (destination == MainDestination.Home) {
    add(DrawerSelectionAction.ClearActiveSource)
  }
  if (destination != selectedDestination) {
    add(DrawerSelectionAction.Navigate(destination))
  }
}

internal fun resolveDrawerSourceClick(
  source: Source,
  selectedDestination: MainDestination,
  activeSource: Source?,
): List<DrawerSelectionAction> {
  val isSourceActiveOnHome =
    selectedDestination == MainDestination.Home && activeSource?.id == source.id
  return if (isSourceActiveOnHome) {
    listOf(DrawerSelectionAction.ClearActiveSource)
  } else {
    buildList {
      add(DrawerSelectionAction.SelectSource(source))
      if (selectedDestination != MainDestination.Home) {
        add(DrawerSelectionAction.Navigate(MainDestination.Home))
      }
    }
  }
}

private fun handleDrawerActions(
  actions: List<DrawerSelectionAction>,
  dispatch: (FeedsEvent) -> Unit,
  onDestinationSelected: (MainDestination) -> Unit,
  dismissOnSelection: Boolean,
  closeDrawer: () -> Unit,
) {
  actions.forEach { action ->
    when (action) {
      DrawerSelectionAction.ClearActiveSource -> dispatch(FeedsEvent.OnHomeSelected)
      is DrawerSelectionAction.SelectSource -> dispatch(FeedsEvent.OnSourceClick(action.source))
      is DrawerSelectionAction.Navigate -> onDestinationSelected(action.destination)
    }
  }
  if (dismissOnSelection) {
    closeDrawer()
  }
}

@Composable
internal fun NavigationDrawerContent(
  feedsViewModel: FeedsViewModel,
  selectedDestination: MainDestination,
  onDestinationSelected: (MainDestination) -> Unit,
  openFeedInfoSheet: (id: String) -> Unit,
  openFeedHealth: () -> Unit,
  openGroupSelectionSheet: () -> Unit,
  openAddFeedScreen: () -> Unit,
  openPaywall: () -> Unit,
  closeDrawer: () -> Unit,
  modifier: Modifier = Modifier,
  expanded: Boolean = true,
  expansionProgress: (() -> Float)? = null,
  isDrawerOpen: Boolean = true,
  showCloseIcon: Boolean = true,
  dismissOnSelection: Boolean = true,
  wrapExpandedInFloatingPane: Boolean = false,
  onToggleExpand: (() -> Unit)? = null,
) {
  val state by feedsViewModel.state.collectAsStateWithLifecycle()
  val focusManager = LocalFocusManager.current
  val closeDrawerWithFocusClear = {
    focusManager.clearFocus()
    closeDrawer()
  }
  val onToggleExpandWithFocusClear =
    onToggleExpand?.let { callback ->
      {
        focusManager.clearFocus()
        callback()
      }
    }

  LaunchedEffect(expanded) { focusManager.clearFocus() }

  LaunchedEffect(state.openPaywall, state.openAddFeedScreen) {
    when {
      state.openPaywall -> {
        openPaywall()
        feedsViewModel.dispatch(FeedsEvent.MarkOpenPaywallDone)
      }
      state.openAddFeedScreen -> {
        openAddFeedScreen()
        feedsViewModel.dispatch(FeedsEvent.MarkOpenAddFeedDone)
      }
    }
  }

  NavigationDrawerContent(
    state = state,
    searchQuery = feedsViewModel.searchQuery,
    selectedDestination = selectedDestination,
    onDestinationSelected = onDestinationSelected,
    dispatch = feedsViewModel::dispatch,
    openFeedInfoSheet = openFeedInfoSheet,
    openFeedHealth = openFeedHealth,
    openGroupSelectionSheet = openGroupSelectionSheet,
    closeDrawer = closeDrawerWithFocusClear,
    modifier = modifier,
    expanded = expanded,
    expansionProgress = expansionProgress,
    isDrawerOpen = isDrawerOpen,
    showCloseIcon = showCloseIcon,
    dismissOnSelection = dismissOnSelection,
    wrapExpandedInFloatingPane = wrapExpandedInFloatingPane,
    onToggleExpand = onToggleExpandWithFocusClear,
    scrollIndex = feedsViewModel.drawerListScrollIndex,
    scrollOffset = feedsViewModel.drawerListScrollOffset,
    onScrollPositionChanged = { index, offset ->
      feedsViewModel.drawerListScrollIndex = index
      feedsViewModel.drawerListScrollOffset = offset
    },
  )
}

@Composable
internal fun NavigationDrawerContent(
  state: FeedsState,
  searchQuery: TextFieldValue,
  selectedDestination: MainDestination,
  onDestinationSelected: (MainDestination) -> Unit,
  dispatch: (FeedsEvent) -> Unit,
  openFeedInfoSheet: (id: String) -> Unit,
  openFeedHealth: () -> Unit,
  openGroupSelectionSheet: () -> Unit,
  closeDrawer: () -> Unit,
  modifier: Modifier = Modifier,
  expanded: Boolean = true,
  expansionProgress: (() -> Float)? = null,
  isDrawerOpen: Boolean = true,
  showCloseIcon: Boolean = true,
  dismissOnSelection: Boolean = true,
  wrapExpandedInFloatingPane: Boolean = false,
  onToggleExpand: (() -> Unit)? = null,
  scrollIndex: Int = 0,
  scrollOffset: Int = 0,
  onScrollPositionChanged: (index: Int, offset: Int) -> Unit = { _, _ -> },
) {
  var isMoreExpanded by remember { mutableStateOf(false) }

  LaunchedEffect(state.navigationDrawerConfig.hiddenItems.isEmpty()) {
    if (state.navigationDrawerConfig.hiddenItems.isEmpty()) {
      isMoreExpanded = false
    }
  }

  val reserveTopToggleSpace = onToggleExpand != null
  val extraTopPadding = if (wrapExpandedInFloatingPane) floatingPaneOuterTopPadding else 0.dp
  val isFloatingPane = LocalIsFloatingPane.current
  val layoutDirection = LocalLayoutDirection.current
  val systemInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
  val startSystemInset =
    if (wrapExpandedInFloatingPane) {
      systemInsets.calculateStartPadding(layoutDirection)
    } else {
      0.dp
    }
  val toggleStartSystemInset =
    when {
      wrapExpandedInFloatingPane -> startSystemInset
      !isFloatingPane -> systemInsets.calculateStartPadding(layoutDirection)
      else -> 0.dp
    }
  val toggleTopSystemInset =
    when {
      wrapExpandedInFloatingPane -> systemInsets.calculateTopPadding()
      isFloatingPane -> 0.dp
      else -> WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    }

  val expandedContent =
    @Composable { isDrawerVisible: Boolean ->
      ExpandedDrawerContent(
        state = state,
        searchQuery = searchQuery,
        selectedDestination = selectedDestination,
        onDestinationSelected = onDestinationSelected,
        dispatch = dispatch,
        openFeedInfoSheet = openFeedInfoSheet,
        openFeedHealth = openFeedHealth,
        openGroupSelectionSheet = openGroupSelectionSheet,
        closeDrawer = closeDrawer,
        showCloseIcon = showCloseIcon,
        dismissOnSelection = dismissOnSelection,
        reserveTopToggleSpace = reserveTopToggleSpace,
        isDrawerVisible = isDrawerVisible,
        isMoreExpanded = isMoreExpanded,
        onToggleMoreExpanded = { isMoreExpanded = !isMoreExpanded },
        onSetMoreExpanded = { isMoreExpanded = it },
        scrollIndex = scrollIndex,
        scrollOffset = scrollOffset,
        onScrollPositionChanged = onScrollPositionChanged,
      )
    }

  val colorScheme = AppTheme.colorScheme
  val isDarkTheme = AppTheme.isDark
  val canvasSurfaceColorProvider =
    remember(wrapExpandedInFloatingPane, colorScheme, isDarkTheme) {
      {
        if (wrapExpandedInFloatingPane) {
          foldableCanvasColor(colorScheme, isDarkTheme)
        } else {
          colorScheme.backdrop
        }
      }
    }

  if (expansionProgress == null) {
    LaunchedEffect(isDrawerOpen) {
      if (!isDrawerOpen) {
        isMoreExpanded = false
      }
    }

    Box(modifier = modifier) {
      if (expanded) {
        if (wrapExpandedInFloatingPane) {
          FloatingPaneContainer(
            enabled = true,
            outerPadding = inlineNavExpandedDrawerPanePadding(),
            insetSides = WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.Start,
          ) {
            expandedContent(isDrawerOpen)
          }
        } else {
          expandedContent(isDrawerOpen)
        }
      } else {
        CollapsedDrawerContent(
          state = state,
          selectedDestination = selectedDestination,
          onDestinationSelected = onDestinationSelected,
          dispatch = dispatch,
          openFeedInfoSheet = openFeedInfoSheet,
          closeDrawer = closeDrawer,
          dismissOnSelection = dismissOnSelection,
          canvasSurfaceColorProvider = canvasSurfaceColorProvider,
          extraTopPadding = extraTopPadding,
          reserveTopToggleSpace = reserveTopToggleSpace,
          useDisplayCutoutTopInset = wrapExpandedInFloatingPane,
        )
      }

      if (onToggleExpand != null) {
        InlineNavigationToggleButton(
          expanded = expanded,
          onToggleExpand = onToggleExpand,
          startPadding = toggleStartSystemInset + InlineNavToggleButtonStartPadding,
          topPadding = toggleTopSystemInset + extraTopPadding + InlineNavToggleButtonTopPadding,
        )
      }
    }
    return
  }

  val currentExpansionProgress by rememberUpdatedState(expansionProgress)
  val currentExpanded by rememberUpdatedState(expanded)

  val showCollapsed by remember { derivedStateOf { currentExpansionProgress() < 0.36f } }
  val showExpandedSurface by remember {
    derivedStateOf { currentExpanded || currentExpansionProgress() > 0.02f }
  }
  val showExpandedContent by remember {
    derivedStateOf { currentExpanded || currentExpansionProgress() > 0.18f }
  }

  LaunchedEffect(expanded, showExpandedContent) {
    if (!expanded && !showExpandedContent) {
      isMoreExpanded = false
    }
  }

  Box(modifier = modifier.fillMaxSize()) {
    if (showCollapsed) {
      Box(
        modifier =
          Modifier.fillMaxHeight()
            .layout { measurable, constraints ->
              val fixedWidthPx =
                (InlineNavRailWidth + startSystemInset).roundToPx().coerceAtLeast(0)
              val placeable =
                measurable.measure(
                  constraints.copy(minWidth = fixedWidthPx, maxWidth = fixedWidthPx)
                )
              layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(0, 0) }
            }
            .graphicsLayer {
              alpha = inlineNavigationTransitionAlphas(currentExpansionProgress()).collapsedAlpha
            }
      ) {
        CollapsedDrawerContent(
          state = state,
          selectedDestination = selectedDestination,
          onDestinationSelected = onDestinationSelected,
          dispatch = dispatch,
          openFeedInfoSheet = openFeedInfoSheet,
          closeDrawer = closeDrawer,
          dismissOnSelection = dismissOnSelection,
          canvasSurfaceColorProvider = canvasSurfaceColorProvider,
          extraTopPadding = extraTopPadding,
          reserveTopToggleSpace = reserveTopToggleSpace,
          useDisplayCutoutTopInset = wrapExpandedInFloatingPane,
        )
      }
    }

    if (showExpandedSurface) {
      val fixedExpandedContent =
        @Composable {
          if (showExpandedContent) {
            Box(
              modifier =
                Modifier.fillMaxSize()
                  .layout { measurable, constraints ->
                    val fixedWidthPx = FoldableDrawerWidth.roundToPx()
                    val placeable =
                      measurable.measure(
                        constraints.copy(minWidth = fixedWidthPx, maxWidth = fixedWidthPx)
                      )
                    layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(0, 0) }
                  }
                  .graphicsLayer {
                    alpha =
                      inlineNavigationTransitionAlphas(currentExpansionProgress())
                        .expandedContentAlpha
                  }
            ) {
              expandedContent(showExpandedContent)
            }
          }
        }

      if (wrapExpandedInFloatingPane) {
        FloatingPaneContainer(
          enabled = true,
          outerPadding = inlineNavExpandedDrawerPanePadding(),
          insetSides = WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.Start,
          modifier =
            Modifier.fillMaxSize().graphicsLayer {
              alpha =
                inlineNavigationTransitionAlphas(currentExpansionProgress()).expandedSurfaceAlpha
            },
        ) {
          fixedExpandedContent()
        }
      } else {
        fixedExpandedContent()
      }
    }

    if (onToggleExpand != null) {
      InlineNavigationToggleButton(
        expanded = expanded,
        onToggleExpand = onToggleExpand,
        startPadding = toggleStartSystemInset + InlineNavToggleButtonStartPadding,
        topPadding = toggleTopSystemInset + extraTopPadding + InlineNavToggleButtonTopPadding,
      )
    }
  }
}

@Composable
private fun BoxScope.InlineNavigationToggleButton(
  expanded: Boolean,
  onToggleExpand: () -> Unit,
  startPadding: Dp,
  topPadding: Dp,
) {
  Box(
    modifier = Modifier.align(Alignment.TopStart).padding(start = startPadding, top = topPadding)
  ) {
    CircularIconButton(
      icon = if (expanded) TwineIcons.MenuOpen else TwineIcons.Menu,
      label =
        stringResource(
          if (expanded) Res.string.commandHideSidebar else Res.string.commandShowSidebar
        ),
      onClick = onToggleExpand,
    )
  }
}

@Composable
private fun ExpandedDrawerContent(
  state: FeedsState,
  searchQuery: TextFieldValue,
  selectedDestination: MainDestination,
  onDestinationSelected: (MainDestination) -> Unit,
  dispatch: (FeedsEvent) -> Unit,
  openFeedInfoSheet: (id: String) -> Unit,
  openFeedHealth: () -> Unit,
  openGroupSelectionSheet: () -> Unit,
  closeDrawer: () -> Unit,
  showCloseIcon: Boolean,
  dismissOnSelection: Boolean,
  reserveTopToggleSpace: Boolean = false,
  isDrawerVisible: Boolean = true,
  isMoreExpanded: Boolean = false,
  onToggleMoreExpanded: () -> Unit = {},
  onSetMoreExpanded: (Boolean) -> Unit = {},
  scrollIndex: Int,
  scrollOffset: Int,
  onScrollPositionChanged: (index: Int, offset: Int) -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val isFloatingPane = LocalIsFloatingPane.current
  val statusBarTopPadding =
    if (isFloatingPane) 0.dp else WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  val navBarBottomPadding =
    if (isFloatingPane) 0.dp
    else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
  val startInsetModifier =
    if (isFloatingPane) {
      Modifier
    } else {
      Modifier.windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Start))
    }

  Column(modifier = Modifier.fillMaxWidth().fillMaxHeight().then(startInsetModifier)) {
    if (reserveTopToggleSpace) {
      Spacer(Modifier.requiredHeight(statusBarTopPadding + InlineNavToggleHeaderHeight))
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
      val allFeeds = state.feeds.collectAsLazyPagingItems()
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
      val groupExpansionMotionState =
        rememberGroupExpansionMotionState(
          feedGroups = state.feedGroups,
          expandedGroupIds = state.expandedGroupIds,
          expandedGroupFeeds = state.expandedGroupFeeds,
        )

      val lazyListState =
        rememberLazyListState(
          initialFirstVisibleItemIndex = scrollIndex,
          initialFirstVisibleItemScrollOffset = scrollOffset,
        )
      val haptic = LocalHapticFeedback.current
      val currentScrollIndex by rememberUpdatedState(scrollIndex)
      val currentScrollOffset by rememberUpdatedState(scrollOffset)
      val currentIsInSearchMode by rememberUpdatedState(isInSearchMode)
      val currentOnScrollPositionChanged by rememberUpdatedState(onScrollPositionChanged)
      val currentFeedGroupsCount by rememberUpdatedState(state.feedGroups.size)
      val currentExpandedFeedsCount by
        rememberUpdatedState(
          state.expandedGroupIds.sumOf { groupId -> state.expandedGroupFeeds[groupId]?.size ?: 0 }
        )
      var pendingRestoreScroll by remember {
        mutableStateOf(
          if (scrollIndex > 0 || scrollOffset > 0) scrollIndex to scrollOffset else null
        )
      }

      LaunchedEffect(lazyListState, allFeeds) {
        snapshotFlow {
            DrawerRestoreSnapshot(
              itemCount = currentFeedGroupsCount + currentExpandedFeedsCount + allFeeds.itemCount,
              refreshState = allFeeds.loadState.refresh,
              isInSearchMode = currentIsInSearchMode,
            )
          }
          .distinctUntilChanged()
          .collect { snapshot ->
            if (snapshot.isInSearchMode) {
              if (pendingRestoreScroll == null) {
                val index = lazyListState.firstVisibleItemIndex
                val offset = lazyListState.firstVisibleItemScrollOffset
                currentOnScrollPositionChanged(index, offset)
                pendingRestoreScroll = index to offset
              }
            } else if (snapshot.refreshState is LoadState.Loading) {
              if (
                pendingRestoreScroll == null && (currentScrollIndex > 0 || currentScrollOffset > 0)
              ) {
                pendingRestoreScroll = currentScrollIndex to currentScrollOffset
              }
            } else if (snapshot.itemCount > 0) {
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
            } else if (snapshot.refreshState is LoadState.NotLoading) {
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
      val currentOnSetMoreExpanded by rememberUpdatedState(onSetMoreExpanded)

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
          onDestinationSelected = onDestinationSelected,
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
          onDestinationSelected = onDestinationSelected,
          dismissOnSelection = dismissOnSelection,
          closeDrawer = closeDrawer,
        )
      }

      LazyColumn(
        modifier =
          Modifier.fillMaxSize()
            .imePadding()
            .edgeToEdgeVerticalFade(
              listState = lazyListState,
              includeStatusBarInset = !reserveTopToggleSpace,
            ),
        state = lazyListState,
        contentPadding =
          PaddingValues(
            top = if (reserveTopToggleSpace) 0.dp else statusBarTopPadding,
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
                      onClick = onToggleMoreExpanded,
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
            visibleFeedsCount = state.visibleFeedsCount,
            feedsSortOrder = state.feedsSortOrder,
            hideFeedsWithoutUnreadPosts = state.hideFeedsWithoutUnreadPosts,
            hideGroupedFeeds = state.hideGroupedFeeds,
            onFeedsSortChanged = { dispatch(FeedsEvent.OnFeedSortOrderChanged(it)) },
            onHideFeedsWithoutUnreadPostsChanged = {
              dispatch(FeedsEvent.OnHideFeedsWithoutUnreadPostsChanged(it))
            },
            onHideGroupedFeedsChanged = { dispatch(FeedsEvent.OnHideGroupedFeedsChanged(it)) },
            issueFeedsCount = state.issueFeedsCount,
            onFeedHealthClick = {
              if (dismissOnSelection) {
                closeDrawer()
              }
              openFeedHealth()
            },
            onAddNewFeedClick = { dispatch(FeedsEvent.OnNewFeedClicked) },
          )
        }

        pinnedSources(
          pinnedSources = state.pinnedSources,
          activeSource = displayedActiveSource,
          suppressPlacementAnimations = isMoreAnimating,
          onSourceClick = onSourceClick,
          onPinClick = { dispatch(FeedsEvent.OnSourcePinClicked(it)) },
          onPinnedSourceOrderChanged = { dispatch(FeedsEvent.OnPinnedSourcePositionChanged(it)) },
          onMarkAsReadClick = { dispatch(FeedsEvent.OnMarkSourceAsReadClicked(it)) },
          onFeedEditClick = { openFeedInfoSheet(it.id) },
          onRenameGroupClick = { groupToRename = it },
          onRemoveSourceClick = { dispatch(FeedsEvent.OnDeleteSourceClicked(it)) },
        )

        val hasSources = state.numberOfFeeds > 0 || state.numberOfFeedGroups > 0
        item(key = "FeedsSearchBar", contentType = "SearchBar") {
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
              feedGroups = state.feedGroups,
              expandedGroupIds = state.expandedGroupIds,
              expandedGroupFeeds = state.expandedGroupFeeds,
              groupExpansionMotionState = groupExpansionMotionState,
              feeds = allFeeds,
              hideFeedsWithoutUnreadPosts = state.hideFeedsWithoutUnreadPosts,
              selectedSourceIds = selectedSourceIds,
              activeSource = displayedActiveSource,
              canShowUnreadPostsCount = state.canShowUnreadPostsCount,
              isInMultiSelectMode = state.isInMultiSelectMode,
              suppressPlacementAnimations = isMoreAnimating,
              haptic = haptic,
              onSourceClick = onSourceClick,
              onToggleGroupExpanded = { groupId ->
                dispatch(FeedsEvent.OnToggleGroupExpanded(groupId))
              },
              onToggleSourceSelection = { source, groupId ->
                dispatch(FeedsEvent.OnToggleFeedSelection(source, groupId))
              },
              onPinClick = { dispatch(FeedsEvent.OnSourcePinClicked(it)) },
              onFeedEditClick = { openFeedInfoSheet(it.id) },
              onRenameGroupClick = { groupToRename = it },
              onAddToGroupClick = { dispatch(FeedsEvent.OnSourceAddToGroupClicked(it)) },
              onMoveToGroupClick = { feed, fromGroupId ->
                dispatch(FeedsEvent.OnSourceMoveToGroupClicked(feed, fromGroupId))
              },
              onUngroupFeedClick = { feedId, groupId ->
                dispatch(FeedsEvent.OnUngroupFeedClicked(feedId, groupId))
              },
              onRemoveSourceClick = { dispatch(FeedsEvent.OnDeleteSourceClicked(it)) },
              onMarkAsReadClick = { dispatch(FeedsEvent.OnMarkSourceAsReadClicked(it)) },
            )
          }
        }
      }

      VerticalScrollbar(
        listState = lazyListState,
        hoverState = scrollbarHoverState,
        modifier =
          Modifier.align(Alignment.CenterEnd)
            .fillMaxHeight()
            .padding(
              top = (if (reserveTopToggleSpace) 0.dp else statusBarTopPadding) + 8.dp,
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
    }
  }
}

@Composable
private fun NavigationDrawerDestinationItem(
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
      targetValue = if (isDragging) colorScheme.surfaceContainerHigh else Color.Transparent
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
              drawRect(colorScheme.surfaceContainerHighest.copy(alpha = alpha))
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
private fun NavigationDrawerMoreItem(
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
            drawRect(colorScheme.surfaceContainerHighest.copy(alpha = alpha))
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
private fun CollapsedDrawerContent(
  state: FeedsState,
  selectedDestination: MainDestination,
  onDestinationSelected: (MainDestination) -> Unit,
  dispatch: (FeedsEvent) -> Unit,
  openFeedInfoSheet: (id: String) -> Unit,
  closeDrawer: () -> Unit,
  dismissOnSelection: Boolean,
  canvasSurfaceColorProvider: () -> Color,
  extraTopPadding: Dp = 0.dp,
  reserveTopToggleSpace: Boolean = false,
  useDisplayCutoutTopInset: Boolean = false,
) {
  val feeds = state.feeds.collectAsLazyPagingItems()
  val colorScheme = AppTheme.colorScheme
  val lazyListState = rememberLazyListState()
  var groupToRename by remember { mutableStateOf<FeedGroup?>(null) }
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
    if (isFloatingPane) {
      Modifier
    } else {
      Modifier.windowInsetsPadding(
        WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Start)
      )
    }

  val navigationRailItemColors =
    NavigationRailItemDefaults.colors(
      selectedIconColor = colorScheme.settledPrimary,
      unselectedIconColor = colorScheme.settledOnSurfaceVariant,
      indicatorColor = colorScheme.settledOnSurface.copy(alpha = 0.08f),
    )

  val resolvedDestinations =
    remember(state.navigationDrawerConfig) {
      resolveDrawerDestinations(config = state.navigationDrawerConfig)
    }
  var showMoreMenu by remember { mutableStateOf(false) }

  LaunchedEffect(resolvedDestinations.hiddenDestinations.isEmpty()) {
    if (resolvedDestinations.hiddenDestinations.isEmpty()) {
      showMoreMenu = false
    }
  }
  val displayedActiveSource = activeDrawerSource(selectedDestination, state.activeSource)
  val onSourceClick: (Source) -> Unit = { source ->
    handleDrawerActions(
      actions =
        resolveDrawerSourceClick(
          source = source,
          selectedDestination = selectedDestination,
          activeSource = state.activeSource,
        ),
      dispatch = dispatch,
      onDestinationSelected = onDestinationSelected,
      dismissOnSelection = dismissOnSelection,
      closeDrawer = closeDrawer,
    )
  }

  Column(modifier = Modifier.fillMaxSize().then(startInsetModifier)) {
    if (reserveTopToggleSpace) {
      Spacer(
        Modifier.requiredHeight(topInsetPadding + extraTopPadding + InlineNavToggleHeaderHeight)
      )
    }

    LazyColumn(
      modifier =
        Modifier.fillMaxWidth()
          .weight(1f)
          .edgeToEdgeVerticalFade(
            listState = lazyListState,
            includeStatusBarInset = !reserveTopToggleSpace,
            fadeColorProvider = canvasSurfaceColorProvider,
          ),
      state = lazyListState,
      contentPadding =
        PaddingValues(
          top = if (reserveTopToggleSpace) 0.dp else topInsetPadding + extraTopPadding + 16.dp,
          bottom = navBarBottomPadding + 48.dp,
        ),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      items(
        items = resolvedDestinations.primary,
        key = { it.name },
        contentType = { "MainDestination" },
      ) { destination ->
        val selected =
          if (destination == MainDestination.Home) {
            selectedDestination == destination && displayedActiveSource == null
          } else {
            selectedDestination == destination
          }

        ActionTooltip(
          label = stringResource(destination.label),
          modifier = Modifier.animateItem(),
        ) {
          NavigationRailItem(
            selected = selected,
            onClick = {
              handleDrawerActions(
                actions = resolveDrawerDestinationClick(destination, selectedDestination),
                dispatch = dispatch,
                onDestinationSelected = onDestinationSelected,
                dismissOnSelection = dismissOnSelection,
                closeDrawer = closeDrawer,
              )
            },
            icon = {
              val icon = if (selected) destination.selectedIcon else destination.icon
              Icon(
                modifier = Modifier.requiredSize(20.dp),
                imageVector = icon,
                contentDescription = stringResource(destination.label),
              )
            },
            label = null,
            colors = navigationRailItemColors,
          )
        }
      }

      if (resolvedDestinations.hiddenDestinations.isNotEmpty()) {
        item(key = "RailMoreDestinations", contentType = "MainDestination") {
          val isHiddenSelected = resolvedDestinations.isHiddenSelected(selectedDestination)
          ActionTooltip(
            label = stringResource(Res.string.navigationDrawerMore),
            enabled = !showMoreMenu,
            modifier = Modifier.animateItem(),
          ) {
            Box {
              NavigationRailItem(
                selected = isHiddenSelected,
                onClick = { showMoreMenu = true },
                icon = {
                  Icon(
                    modifier = Modifier.requiredSize(20.dp),
                    imageVector = TwineIcons.MoreHorizFilled,
                    contentDescription = stringResource(Res.string.navigationDrawerMore),
                  )
                },
                label = null,
                colors = navigationRailItemColors,
              )

              DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                resolvedDestinations.hiddenDestinations.forEach { destination ->
                  val isSelected = selectedDestination == destination
                  DropdownMenuItem(
                    text = stringResource(destination.label),
                    leadingIcon = if (isSelected) destination.selectedIcon else destination.icon,
                    selected = isSelected,
                    onClick = {
                      showMoreMenu = false
                      handleDrawerActions(
                        actions = resolveDrawerDestinationClick(destination, selectedDestination),
                        dispatch = dispatch,
                        onDestinationSelected = onDestinationSelected,
                        dismissOnSelection = dismissOnSelection,
                        closeDrawer = closeDrawer,
                      )
                    },
                  )
                }
              }
            }
          }
        }
      }

      if (state.pinnedSources.isNotEmpty()) {
        item(key = "PinnedSourcesDivider", contentType = "Divider") {
          Spacer(Modifier.requiredHeight(16.dp))

          Box(
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(DividerDefaults.Thickness)
                .drawBehind { drawRect(colorScheme.outlineVariant) }
          )

          Spacer(Modifier.requiredHeight(16.dp))
        }

        items(
          items = state.pinnedSources,
          key = { "PinnedSource:${it.id}" },
          contentType = { it.sourceType },
        ) { source ->
          val selected = displayedActiveSource?.id == source.id
          Box(modifier = Modifier.padding(bottom = 8.dp)) {
            PinnedSourceIcon(
              source = source,
              selected = selected,
              hasActiveSource = displayedActiveSource != null,
              surfaceColorProvider = canvasSurfaceColorProvider,
              onClick = { onSourceClick(source) },
              onMarkAsReadClick = { dispatch(FeedsEvent.OnMarkSourceAsReadClicked(source)) },
              onPinClick = { dispatch(FeedsEvent.OnSourcePinClicked(source)) },
              onEditClick = {
                when (source) {
                  is Feed -> openFeedInfoSheet(source.id)
                  is FeedGroup -> groupToRename = source
                }
              },
              onRemoveClick = { dispatch(FeedsEvent.OnDeleteSourceClicked(source)) },
            )
          }
        }
      }

      if (state.feedGroups.isNotEmpty() || feeds.itemCount > 0) {
        item(key = "AllSourcesDivider", contentType = "Divider") {
          Spacer(Modifier.requiredHeight(16.dp))

          Box(
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(DividerDefaults.Thickness)
                .drawBehind { drawRect(colorScheme.outlineVariant) }
          )

          Spacer(Modifier.requiredHeight(16.dp))
        }

        items(
          items = state.feedGroups,
          key = { "CollapsedGroup:${it.id}" },
          contentType = { SourceType.FeedGroup },
        ) { group ->
          val selected = displayedActiveSource?.id == group.id
          Box(modifier = Modifier.padding(bottom = 8.dp)) {
            SourceIcon(
              source = group,
              selected = selected,
              hasActiveSource = displayedActiveSource != null,
              surfaceColorProvider = canvasSurfaceColorProvider,
              onClick = { onSourceClick(group) },
              onMarkAsReadClick = { dispatch(FeedsEvent.OnMarkSourceAsReadClicked(group)) },
              onPinClick = { dispatch(FeedsEvent.OnSourcePinClicked(group)) },
              onEditClick = { groupToRename = group },
              onRemoveClick = { dispatch(FeedsEvent.OnDeleteSourceClicked(group)) },
            )
          }
        }

        items(
          count = feeds.itemCount,
          key = feeds.itemKey { "CollapsedFeed:${it.id}" },
          contentType = { SourceType.Feed },
        ) { index ->
          val feed = feeds[index]
          if (feed != null) {
            val selected = displayedActiveSource?.id == feed.id
            Box(modifier = Modifier.padding(bottom = 8.dp)) {
              SourceIcon(
                source = feed,
                selected = selected,
                hasActiveSource = displayedActiveSource != null,
                surfaceColorProvider = canvasSurfaceColorProvider,
                onClick = { onSourceClick(feed) },
                onMarkAsReadClick = { dispatch(FeedsEvent.OnMarkSourceAsReadClicked(feed)) },
                onPinClick = { dispatch(FeedsEvent.OnSourcePinClicked(feed)) },
                onEditClick = { openFeedInfoSheet(feed.id) },
                onRemoveClick = { dispatch(FeedsEvent.OnDeleteSourceClicked(feed)) },
              )
            }
          }
        }
      }
    }
  }

  val renameTarget = groupToRename
  if (renameTarget != null) {
    RenameGroupSheet(
      feedGroup = renameTarget,
      onRename = { newName ->
        dispatch(FeedsEvent.OnGroupNameUpdated(newGroupName = newName, groupId = renameTarget.id))
        groupToRename = null
      },
      onDismiss = { groupToRename = null },
    )
  }
}

@Composable
private fun BoxScope.CollapsedSourceContextMenu(
  source: Source,
  contextMenuOffset: Offset?,
  onDismiss: () -> Unit,
  onMarkAsReadClick: () -> Unit,
  onPinClick: () -> Unit,
  onEditClick: () -> Unit,
  onRemoveClick: () -> Unit,
) {
  contextMenuOffset ?: return
  Box(
    modifier =
      Modifier.align(Alignment.TopStart).offset {
        IntOffset(contextMenuOffset.x.roundToInt(), contextMenuOffset.y.roundToInt())
      }
  ) {
    DropdownMenu(expanded = true, onDismissRequest = onDismiss, offset = DpOffset.Zero) {
      DropdownMenuItem(
        text = stringResource(Res.string.markAllAsRead),
        leadingIcon = TwineIcons.MarkAllAsRead,
        enabled =
          when (source) {
            is Feed -> source.numberOfUnreadPosts > 0
            is FeedGroup -> source.numberOfUnreadPosts > 0
            else -> false
          },
        onClick = {
          onMarkAsReadClick()
          onDismiss()
        },
      )

      DropdownMenuItem(
        text =
          stringResource(
            if (source.pinnedAt != null) Res.string.actionUnpin else Res.string.actionPin
          ),
        leadingIcon = TwineIcons.Pin,
        onClick = {
          onPinClick()
          onDismiss()
        },
      )

      DropdownMenuItem(
        text =
          stringResource(if (source is FeedGroup) Res.string.actionRename else Res.string.edit),
        leadingIcon = TwineIcons.Edit,
        onClick = {
          onEditClick()
          onDismiss()
        },
      )

      DropdownMenuDivider()

      DropdownMenuItem(
        text = stringResource(Res.string.feedOptionRemove),
        leadingIcon = TwineIcons.RemoveFeed,
        onClick = {
          onRemoveClick()
          onDismiss()
        },
      )
    }
  }
}

@Composable
private fun PinnedSourceIcon(
  source: Source,
  selected: Boolean,
  hasActiveSource: Boolean,
  surfaceColorProvider: () -> Color,
  onClick: () -> Unit,
  onMarkAsReadClick: () -> Unit,
  onPinClick: () -> Unit,
  onEditClick: () -> Unit,
  onRemoveClick: () -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val iconSize = 32.dp
  val targetSelectionAlpha = if (selected) 1f else 0f
  val initialSelectionAlpha = remember { targetSelectionAlpha }
  var hasSelectionTransitioned by remember { mutableStateOf(false) }
  val selectionAlpha = remember { Animatable(initialSelectionAlpha) }
  var contextMenuOffset by remember { mutableStateOf<Offset?>(null) }
  if (hasSelectionTransitioned || targetSelectionAlpha != initialSelectionAlpha) {
    LaunchedEffect(targetSelectionAlpha) {
      hasSelectionTransitioned = true
      selectionAlpha.animateTo(targetSelectionAlpha)
    }
  }

  val iconAlpha = if (selected || !hasActiveSource) 1f else 0.25f

  ActionTooltip(label = source.name) {
    Box(
      modifier =
        Modifier.requiredSize(iconSize + 8.dp).onPointerContextMenu { offset ->
          contextMenuOffset = offset
        },
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier =
          Modifier.matchParentSize().drawWithCache {
            val outline = SelectedSourceColorShape.createOutline(size, layoutDirection, this)
            onDrawBehind {
              val alpha = selectionAlpha.value * iconAlpha
              if (alpha > 0f) {
                drawOutline(outline, colorScheme.primaryContainer.copy(alpha = alpha))
              }
            }
          }
      )

      val clickableModifier =
        Modifier.requiredSize(iconSize).clip(SourceIconShape).clickable { onClick() }

      when (source) {
        is Feed -> {
          FeedIcon(
            icon = source.icon,
            homepageLink = source.homepageLink,
            showFeedFavIcon = source.showFeedFavIcon,
            contentDescription = null,
            modifier =
              Modifier.graphicsLayer {
                  compositingStrategy = CompositingStrategy.ModulateAlpha
                  alpha = iconAlpha
                }
                .then(clickableModifier),
          )
        }
        is FeedGroup -> {
          val groupCutoutColor =
            remember(colorScheme, surfaceColorProvider) {
              { colorScheme.secondary.copy(alpha = 0.16f).compositeOver(surfaceColorProvider()) }
            }
          Box(
            modifier =
              Modifier.graphicsLayer { alpha = iconAlpha }
                .then(clickableModifier)
                .drawWithCache {
                  val outline = SourceIconShape.createOutline(size, layoutDirection, this)
                  onDrawBehind { drawOutline(outline, colorScheme.secondary.copy(alpha = 0.16f)) }
                },
            contentAlignment = Alignment.Center,
          ) {
            FeedGroupIconGrid(
              feedHomepageLinks = source.feedHomepageLinks,
              feedIconLinks = source.feedIconLinks,
              feedShowFavIconSettings = source.feedShowFavIconSettings,
              cutoutColor = groupCutoutColor,
            )
          }
        }
      }

      Box(
        modifier =
          Modifier.align(Alignment.TopEnd).requiredSize(14.dp).drawBehind {
            val surfaceColor = surfaceColorProvider()
            drawCircle(color = surfaceColor, radius = 8.dp.toPx())
            drawCircle(color = lerp(surfaceColor, colorScheme.inverseSurface, iconAlpha))
          },
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = TwineIcons.Pin,
          contentDescription = null,
          tint = colorScheme.settledInverseOnSurface.copy(alpha = iconAlpha),
          modifier = Modifier.padding(2.dp),
        )
      }

      CollapsedSourceContextMenu(
        source = source,
        contextMenuOffset = contextMenuOffset,
        onDismiss = { contextMenuOffset = null },
        onMarkAsReadClick = onMarkAsReadClick,
        onPinClick = onPinClick,
        onEditClick = onEditClick,
        onRemoveClick = onRemoveClick,
      )
    }
  }
}

@Composable
private fun SourceIcon(
  source: Source,
  selected: Boolean,
  hasActiveSource: Boolean,
  surfaceColorProvider: () -> Color,
  onClick: () -> Unit,
  onMarkAsReadClick: () -> Unit,
  onPinClick: () -> Unit,
  onEditClick: () -> Unit,
  onRemoveClick: () -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val iconSize = 32.dp
  val targetSelectionAlpha = if (selected) 1f else 0f
  val initialSelectionAlpha = remember { targetSelectionAlpha }
  var hasSelectionTransitioned by remember { mutableStateOf(false) }
  val selectionAlpha = remember { Animatable(initialSelectionAlpha) }
  var contextMenuOffset by remember { mutableStateOf<Offset?>(null) }
  if (hasSelectionTransitioned || targetSelectionAlpha != initialSelectionAlpha) {
    LaunchedEffect(targetSelectionAlpha) {
      hasSelectionTransitioned = true
      selectionAlpha.animateTo(targetSelectionAlpha)
    }
  }

  val iconAlpha = if (selected || !hasActiveSource) 1f else 0.25f

  ActionTooltip(label = source.name) {
    Box(
      contentAlignment = Alignment.Center,
      modifier =
        Modifier.onPointerContextMenu { offset -> contextMenuOffset = offset }
          .graphicsLayer {
            compositingStrategy =
              if (source is Feed) CompositingStrategy.ModulateAlpha else CompositingStrategy.Auto
            alpha = iconAlpha
          },
    ) {
      Box(
        modifier =
          Modifier.requiredSize(iconSize + 8.dp).drawWithCache {
            val outline = SelectedSourceColorShape.createOutline(size, layoutDirection, this)
            onDrawBehind {
              val alpha = selectionAlpha.value
              if (alpha > 0f) {
                drawOutline(outline, colorScheme.primaryContainer.copy(alpha = alpha))
              }
            }
          }
      )

      val clickableModifier = Modifier.requiredSize(iconSize).clickable { onClick() }

      when (source) {
        is Feed -> {
          FeedIcon(
            icon = source.icon,
            homepageLink = source.homepageLink,
            showFeedFavIcon = source.showFeedFavIcon,
            contentDescription = null,
            modifier = clickableModifier,
          )
        }
        is FeedGroup -> {
          val groupCutoutColor =
            remember(colorScheme, surfaceColorProvider) {
              { colorScheme.secondary.copy(alpha = 0.16f).compositeOver(surfaceColorProvider()) }
            }
          Box(
            modifier =
              Modifier.clip(SourceIconShape).then(clickableModifier).drawWithCache {
                val outline = SourceIconShape.createOutline(size, layoutDirection, this)
                onDrawBehind { drawOutline(outline, colorScheme.secondary.copy(alpha = 0.16f)) }
              },
            contentAlignment = Alignment.Center,
          ) {
            FeedGroupIconGrid(
              feedHomepageLinks = source.feedHomepageLinks,
              feedIconLinks = source.feedIconLinks,
              feedShowFavIconSettings = source.feedShowFavIconSettings,
              cutoutColor = groupCutoutColor,
            )
          }
        }
      }

      CollapsedSourceContextMenu(
        source = source,
        contextMenuOffset = contextMenuOffset,
        onDismiss = { contextMenuOffset = null },
        onMarkAsReadClick = onMarkAsReadClick,
        onPinClick = onPinClick,
        onEditClick = onEditClick,
        onRemoveClick = onRemoveClick,
      )
    }
  }
}

@Composable
private fun SearchBar(
  query: TextFieldValue,
  onQueryChange: (TextFieldValue) -> Unit,
  onClearClick: () -> Unit,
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
      Modifier.fillMaxWidth()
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
private fun DownloadsDrawerBadge(summary: AudioDownloadsSummary) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyle = LocalTranslucentStyles.current
  val count = summary.completedCount + summary.activeCount

  Row(
    modifier =
      Modifier.clip(CircleShape)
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
private fun InsightsDrawerBadge(progress: ReadingProgressSummary) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyle = LocalTranslucentStyles.current
  val containerColor =
    if (progress.isGoalReached) colorScheme.primaryContainer
    else translucentStyle.default.background
  val textColor =
    if (progress.isGoalReached) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant

  Row(
    modifier =
      Modifier.clip(CircleShape)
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
private fun NoFeeds() {
  val colorScheme = AppTheme.colorScheme
  Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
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

private data class DrawerRestoreSnapshot(
  val itemCount: Int,
  val refreshState: LoadState,
  val isInSearchMode: Boolean,
)

@Preview(locale = "en")
@Composable
private fun NavigationDrawerPreview() {
  AppTheme {
    NavigationDrawerContent(
      state = FeedsState.DEFAULT,
      searchQuery = TextFieldValue(),
      selectedDestination = MainDestination.Home,
      onDestinationSelected = {},
      dispatch = {},
      openFeedInfoSheet = {},
      openFeedHealth = {},
      openGroupSelectionSheet = {},
      closeDrawer = {},
    )
  }
}
