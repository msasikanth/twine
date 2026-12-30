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

package dev.sasikanth.rss.reader.app

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.DragHandleColors
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.VerticalDragHandle
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.WindowAdaptiveInfo
import androidx.compose.material3.adaptive.layout.PaneExpansionState
import androidx.compose.material3.adaptive.layout.PaneScaffoldScope
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.rememberPaneExpansionState
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.navigation3.runtime.NavKey
import androidx.window.core.layout.WindowSizeClass
import androidx.window.core.layout.computeWindowSizeClass
import dev.sasikanth.rss.reader.feeds.FeedsEvent
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppAmbientBackdropController
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.screenTransitionSpring
import dev.sasikanth.rss.reader.utils.horizontalResizePointerIcon

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun rememberAppAdaptivePaneLayoutState(
  windowInfo: WindowAdaptiveInfo,
  navigator: AppNavigator,
  foldablePaneHostState: FoldablePaneHostState,
  ambientBackdropController: AppAmbientBackdropController,
  showReaderView: Boolean,
  isReaderPaneExpanded: Boolean,
  isSideNavigationExpanded: Boolean,
  isTopScreenFloatingDeckHost: Boolean,
): AppAdaptivePaneLayoutState {
  val backStack = navigator.backStack

  // Inline side navigation (rail or expanded drawer) only exists at large widths;
  // below that the navigation is a floating drawer pushing content, so the list
  // pane only needs the posts list's own width.
  val hasInlineNavigation =
    windowInfo.windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_LARGE_LOWER_BOUND)

  val density = LocalDensity.current
  val layoutDirection = LocalLayoutDirection.current
  val containerSize = LocalWindowInfo.current.containerSize
  val windowWidth = with(density) { containerSize.width.toDp() }
  val windowHeight = with(density) { containerSize.height.toDp() }
  val isSplitCapableWindow =
    windowInfo.windowSizeClass.isWidthAtLeastBreakpoint(
      WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND
    )
  val isFloatingPaneLayout = isSplitCapableWindow
  val collapsedNavigationWidth =
    inlineNavigationPaneWidth(
      isSideNavigationExpanded = false,
      hasFloatingPane = isFloatingPaneLayout,
    )
  val expandedNavigationWidth =
    inlineNavigationPaneWidth(
      isSideNavigationExpanded = true,
      hasFloatingPane = isFloatingPaneLayout,
    )
  val navigationWidth =
    if (isSideNavigationExpanded) expandedNavigationWidth else collapsedNavigationWidth
  val sideNavigationExpansionProgress = remember {
    Animatable(if (isSideNavigationExpanded) 1f else 0f)
  }
  val sideNavigationExpansionProgressProvider =
    remember(sideNavigationExpansionProgress) { { sideNavigationExpansionProgress.value } }
  val hasFloatingDrawerDeck = isSplitCapableWindow && !hasInlineNavigation
  val systemInsetsPadding =
    WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
  val startSystemInset =
    if (isFloatingPaneLayout) systemInsetsPadding.calculateStartPadding(layoutDirection) else 0.dp
  val endSystemInset =
    if (isFloatingPaneLayout) systemInsetsPadding.calculateEndPadding(layoutDirection) else 0.dp
  val usableWindowWidth = (windowWidth - startSystemInset - endSystemInset).coerceAtLeast(0.dp)
  val defaultListPaneContentWidth =
    calculateDefaultListPaneContentWidth(
      usableWindowWidth = usableWindowWidth,
      hasInlineNavigation = hasInlineNavigation,
    )
  val listPaneWidth =
    if (hasInlineNavigation) {
      navigationWidth + defaultListPaneContentWidth
    } else {
      defaultListPaneContentWidth
    }
  val hasReaderOnBackStack by
    remember(backStack) { derivedStateOf { backStack.any { it is Screen.Reader } } }
  val hasUnreadWidgetReaderOnBackStack by
    remember(backStack) {
      derivedStateOf {
        backStack.any {
          it is Screen.Reader && it.readerScreenArgs.fromScreen is FromScreen.UnreadWidget
        }
      }
    }
  val hasSettingsDetailOnBackStack by
    remember(backStack) { derivedStateOf { backStack.any { it.isSettingsDetailRoute() } } }
  val isReaderExpanded = isSplitCapableWindow && isReaderPaneExpanded && hasReaderOnBackStack
  val forceSinglePane =
    isFloatingPaneLayout &&
      shouldForceSinglePaneOnFoldable(
        selectedDestination = foldablePaneHostState.selectedDestination,
        showReaderView = showReaderView,
        hasSettingsDetailOnBackStack = hasSettingsDetailOnBackStack,
        hasUnreadWidgetReaderOnBackStack = hasUnreadWidgetReaderOnBackStack,
      )

  LaunchedEffect(hasFloatingDrawerDeck) {
    if (!hasFloatingDrawerDeck) {
      foldablePaneHostState.isDrawerOpen = false
    }
  }

  LaunchedEffect(isFloatingPaneLayout) {
    if (!isFloatingPaneLayout) {
      foldablePaneHostState.isDrawerOpen = false
      if (
        (foldablePaneHostState.isAutoSelectedReader && backStack.lastOrNull() is Screen.Reader) ||
          (foldablePaneHostState.isAutoSelectedSettingsDetail &&
            backStack.lastOrNull().isPrimarySettingsDetailRoute())
      ) {
        navigator.goBack()
      }
      foldablePaneHostState.isAutoSelectedReader = false
      foldablePaneHostState.isAutoSelectedSettingsDetail = false
    }
  }

  LaunchedEffect(foldablePaneHostState.isDrawerOpen) {
    if (!foldablePaneHostState.isDrawerOpen) {
      foldablePaneHostState.feedsViewModel?.dispatch(FeedsEvent.ClearSearchQuery)
      foldablePaneHostState.feedsViewModel?.dispatch(FeedsEvent.CancelSourcesSelection)
    }
  }

  LaunchedEffect(isFloatingPaneLayout, forceSinglePane, isReaderExpanded) {
    if (
      isFloatingPaneLayout &&
        forceSinglePane &&
        !isReaderExpanded &&
        backStack.lastOrNull() is Screen.Reader
    ) {
      navigator.goBack()
      foldablePaneHostState.isAutoSelectedReader = false
    }
  }

  LaunchedEffect(isTopScreenFloatingDeckHost) {
    if (!isTopScreenFloatingDeckHost) {
      foldablePaneHostState.isDrawerOpen = false
    }
  }

  val baseDirective = remember(windowInfo) { calculatePaneScaffoldDirective(windowInfo) }
  val partitionSpacerSize =
    if (isFloatingPaneLayout) {
      FoldablePaneCenterGutter
    } else {
      baseDirective.horizontalPartitionSpacerSize
    }
  val paneScaffoldDirective =
    remember(
      baseDirective,
      usableWindowWidth,
      listPaneWidth,
      isReaderExpanded,
      forceSinglePane,
      partitionSpacerSize,
    ) {
      calculateReaderPaneScaffoldDirective(
        baseDirective = baseDirective,
        windowWidth = usableWindowWidth,
        listPaneWidth = listPaneWidth,
        minReaderPaneWidth = MinReaderPaneWidth,
        isReaderExpanded = isReaderExpanded,
        forceSinglePane = forceSinglePane,
        partitionSpacerSize = partitionSpacerSize,
      )
    }
  val shouldHandleSinglePaneLayout =
    shouldUseListDetailForSinglePane(
      isDesktop = platform == Platform.Desktop,
      isSplitCapableWindow = isSplitCapableWindow,
      isReaderExpanded = isReaderExpanded,
    )

  val userPreferredListPaneContentWidth = rememberSaveable { mutableStateOf<Float?>(null) }
  val effectiveListPaneContentWidth =
    userPreferredListPaneContentWidth.value?.dp ?: defaultListPaneContentWidth
  val navigationPaneWidth = if (hasInlineNavigation) navigationWidth else 0.dp
  val listPaneWidthLimits =
    remember(
      density,
      windowWidth,
      startSystemInset,
      endSystemInset,
      navigationPaneWidth,
      partitionSpacerSize,
    ) {
      val rangeDp =
        calculateListPaneWidthRange(
          windowWidth = windowWidth,
          startSystemInset = startSystemInset,
          endSystemInset = endSystemInset,
          navigationPaneWidth = navigationPaneWidth,
          partitionSpacerSize = partitionSpacerSize,
          minListPaneContentWidth = MinListPaneContentWidth,
          minReaderPaneWidth = MinReaderPaneWidth,
        )
      with(density) {
        val min = rangeDp.start.roundToPx()
        val max = rangeDp.endInclusive.roundToPx().coerceAtLeast(min)
        min..max
      }
    }
  val isTwoPane = paneScaffoldDirective.maxHorizontalPartitions > 1
  LaunchedEffect(isTwoPane, ambientBackdropController) {
    if (isTwoPane) {
      ambientBackdropController.clearPendingReader()
    }
  }
  val listPaneSlotWidthDp =
    remember(
      density,
      startSystemInset,
      navigationPaneWidth,
      effectiveListPaneContentWidth,
      listPaneWidthLimits,
    ) {
      val paneWidthPx =
        with(density) {
            (startSystemInset + navigationPaneWidth + effectiveListPaneContentWidth).roundToPx()
          }
          .coerceIn(listPaneWidthLimits)
      with(density) { paneWidthPx.toDp() }
    }
  val visibleListPaneWidthDp =
    (listPaneSlotWidthDp - startSystemInset).coerceAtLeast(MinListPaneContentWidth)
  val visibleListPaneContentWidthDp =
    (visibleListPaneWidthDp - navigationPaneWidth).coerceAtLeast(MinListPaneContentWidth)
  val listPaneSizeClass =
    remember(isTwoPane, windowInfo.windowSizeClass, visibleListPaneContentWidthDp, windowHeight) {
      if (!isTwoPane) {
        windowInfo.windowSizeClass
      } else {
        WindowSizeClass.BREAKPOINTS_V2.computeWindowSizeClass(
          widthDp = visibleListPaneContentWidthDp.value,
          heightDp = windowHeight.value,
        )
      }
    }
  val readerPaneSizeClass =
    remember(
      isTwoPane,
      windowInfo.windowSizeClass,
      usableWindowWidth,
      partitionSpacerSize,
      visibleListPaneWidthDp,
      windowHeight,
    ) {
      if (!isTwoPane) {
        windowInfo.windowSizeClass
      } else {
        val readerPaneWidth =
          calculateReaderPaneWidth(
            windowWidth = usableWindowWidth,
            partitionSpacerWidth = partitionSpacerSize,
            listPaneWidth = visibleListPaneWidthDp,
            minReaderPaneWidth = MinReaderPaneWidth,
          )
        WindowSizeClass.BREAKPOINTS_V2.computeWindowSizeClass(
          widthDp = readerPaneWidth.value,
          heightDp = windowHeight.value,
        )
      }
    }

  val isTwoPaneState = rememberUpdatedState(isTwoPane)
  val isFloatingPaneLayoutState = rememberUpdatedState(isFloatingPaneLayout)
  val hasFloatingDrawerDeckState = rememberUpdatedState(hasFloatingDrawerDeck)
  val listPaneSizeClassState = rememberUpdatedState(listPaneSizeClass)
  val readerPaneSizeClassState = rememberUpdatedState(readerPaneSizeClass)
  val isEInkMode = LocalEInkMode.current.enabled
  val postSharedTransitionsEnabledState =
    rememberUpdatedState(!isEInkMode && !isTwoPane && !shouldHandleSinglePaneLayout)

  val halfSpacerPx = with(density) { partitionSpacerSize.roundToPx() } / 2
  val currentHalfSpacerPx by rememberUpdatedState(halfSpacerPx)
  val currentHasInlineNavigation by rememberUpdatedState(hasInlineNavigation)
  val currentWindowWidth by rememberUpdatedState(windowWidth)
  val currentStartSystemInset by rememberUpdatedState(startSystemInset)
  val currentEndSystemInset by rememberUpdatedState(endSystemInset)
  val currentPartitionSpacerSize by rememberUpdatedState(partitionSpacerSize)
  val currentCollapsedNavigationWidth by rememberUpdatedState(collapsedNavigationWidth)
  val currentExpandedNavigationWidth by rememberUpdatedState(expandedNavigationWidth)
  val currentEffectiveListPaneContentWidth by rememberUpdatedState(effectiveListPaneContentWidth)
  val currentDensity by rememberUpdatedState(density)
  val resolveAnimatedNavigationPaneWidth = remember {
    { progress: Float ->
      if (currentHasInlineNavigation) {
        lerp(
          currentCollapsedNavigationWidth,
          currentExpandedNavigationWidth,
          progress.coerceIn(0f, 1f),
        )
      } else {
        0.dp
      }
    }
  }
  val resolveAnimatedListPaneWidthLimitsPx = remember {
    { navWidth: Dp ->
      val rangeDp =
        calculateListPaneWidthRange(
          windowWidth = currentWindowWidth,
          startSystemInset = currentStartSystemInset,
          endSystemInset = currentEndSystemInset,
          navigationPaneWidth = navWidth,
          partitionSpacerSize = currentPartitionSpacerSize,
          minListPaneContentWidth = MinListPaneContentWidth,
          minReaderPaneWidth = MinReaderPaneWidth,
        )
      with(currentDensity) {
        val min = rangeDp.start.roundToPx()
        val max = rangeDp.endInclusive.roundToPx().coerceAtLeast(min)
        min..max
      }
    }
  }
  val dividerCenterRef = remember { FloatRef(Float.NaN) }
  val paneExpansionState =
    rememberPaneExpansionState(
      consumeDragDelta = { delta ->
        val currentOffset = dividerCenterRef.value
        if (currentOffset.isNaN()) {
          delta
        } else {
          val navWidth = resolveAnimatedNavigationPaneWidth(sideNavigationExpansionProgress.value)
          val limits = resolveAnimatedListPaneWidthLimitsPx(navWidth)
          val target =
            (currentOffset + delta).coerceIn(
              (limits.first + currentHalfSpacerPx).toFloat(),
              (limits.last + currentHalfSpacerPx).toFloat(),
            )
          target - currentOffset
        }
      }
    )
  val syncFirstPaneWidth =
    remember(paneExpansionState) {
      { progress: Float ->
        val navWidth = resolveAnimatedNavigationPaneWidth(progress)
        val limits = resolveAnimatedListPaneWidthLimitsPx(navWidth)
        val paneWidthPx =
          with(currentDensity) {
            val drawerSlotWidthPx = (currentStartSystemInset + navWidth).roundToPx()
            val contentWidthPx = currentEffectiveListPaneContentWidth.roundToPx()
            calculateAnimatedFirstPaneWidthPx(
              drawerSlotWidthPx = drawerSlotWidthPx,
              listPaneContentWidthPx = contentWidthPx,
              minFirstPaneWidthPx = limits.first,
              maxFirstPaneWidthPx = limits.last,
            )
          }
        paneExpansionState.setFirstPaneWidth(paneWidthPx)
      }
    }

  LaunchedEffect(isSideNavigationExpanded, hasInlineNavigation, isEInkMode) {
    val target = if (isSideNavigationExpanded) 1f else 0f
    if (!hasInlineNavigation || isEInkMode) {
      sideNavigationExpansionProgress.snapTo(target)
      syncFirstPaneWidth(target)
    } else if (sideNavigationExpansionProgress.value != target) {
      sideNavigationExpansionProgress.animateTo(
        targetValue = target,
        animationSpec = screenTransitionSpring(visibilityThreshold = 0.0005f),
      ) {
        syncFirstPaneWidth(value)
      }
      syncFirstPaneWidth(target)
    } else {
      syncFirstPaneWidth(target)
    }
  }

  LaunchedEffect(
    hasInlineNavigation,
    isFloatingPaneLayout,
    windowWidth,
    startSystemInset,
    endSystemInset,
    partitionSpacerSize,
    effectiveListPaneContentWidth,
    density,
  ) {
    syncFirstPaneWidth(sideNavigationExpansionProgress.value)
  }

  val listDetailSceneStrategy =
    rememberListDetailSceneStrategy<NavKey>(
      shouldHandleSinglePaneLayout = shouldHandleSinglePaneLayout,
      directive = paneScaffoldDirective,
      paneExpansionState = paneExpansionState,
      paneExpansionDragHandle = { state ->
        PaneExpansionDragHandle(
          state = state,
          isFloatingPaneLayout = isFloatingPaneLayout,
          dividerCenterRef = dividerCenterRef,
          onDragFinish = { centerPx ->
            val paneWidth = with(currentDensity) { (centerPx - currentHalfSpacerPx).toDp() }
            val navWidth = resolveAnimatedNavigationPaneWidth(sideNavigationExpansionProgress.value)
            userPreferredListPaneContentWidth.value =
              (paneWidth - currentStartSystemInset - navWidth).value
          },
        )
      },
    )

  return remember(
    hasInlineNavigation,
    isFloatingPaneLayout,
    hasFloatingDrawerDeck,
    hasReaderOnBackStack,
    isReaderExpanded,
    isTwoPane,
    listDetailSceneStrategy,
  ) {
    AppAdaptivePaneLayoutState(
      hasInlineNavigation = hasInlineNavigation,
      isFloatingPaneLayout = isFloatingPaneLayout,
      hasFloatingDrawerDeck = hasFloatingDrawerDeck,
      hasReaderOnBackStack = hasReaderOnBackStack,
      isReaderExpanded = isReaderExpanded,
      isTwoPane = isTwoPane,
      isTwoPaneState = isTwoPaneState,
      isFloatingPaneLayoutState = isFloatingPaneLayoutState,
      hasFloatingDrawerDeckState = hasFloatingDrawerDeckState,
      listPaneSizeClassState = listPaneSizeClassState,
      readerPaneSizeClassState = readerPaneSizeClassState,
      postSharedTransitionsEnabledState = postSharedTransitionsEnabledState,
      sideNavigationExpansionProgressProvider = sideNavigationExpansionProgressProvider,
      listDetailSceneStrategy = listDetailSceneStrategy,
    )
  }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
private fun PaneScaffoldScope.PaneExpansionDragHandle(
  state: PaneExpansionState,
  isFloatingPaneLayout: Boolean,
  dividerCenterRef: FloatRef,
  onDragFinish: (centerPx: Float) -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val isDragged by interactionSource.collectIsDraggedAsState()
  var wasDragged by remember { mutableStateOf(false) }
  val currentOnDragFinish by rememberUpdatedState(onDragFinish)

  LaunchedEffect(isDragged) {
    if (isDragged) {
      wasDragged = true
    } else if (wasDragged) {
      wasDragged = false
      val center = dividerCenterRef.value
      if (!center.isNaN()) {
        currentOnDragFinish(center)
      }
    }
  }

  val dragHandleInsetModifier =
    if (isFloatingPaneLayout) {
      Modifier.windowInsetsPadding(
          floatingPaneOuterSystemInsets(WindowInsetsSides.Top + WindowInsetsSides.Bottom)
        )
        .padding(top = floatingPaneOuterTopPadding, bottom = floatingPaneOuterBottomPadding)
    } else {
      Modifier
    }

  VerticalDragHandle(
    modifier =
      dragHandleInsetModifier
        .pointerHoverIcon(horizontalResizePointerIcon)
        .onPlaced { coordinates ->
          dividerCenterRef.value = coordinates.positionInParent().x + coordinates.size.width / 2f
        }
        .paneExpansionDraggable(
          state = state,
          minTouchTargetSize = LocalMinimumInteractiveComponentSize.current,
          interactionSource = interactionSource,
        ),
    colors =
      DragHandleColors(
        color = AppTheme.colorScheme.settledOutlineVariant,
        pressedColor = AppTheme.colorScheme.settledPrimary,
        draggedColor = AppTheme.colorScheme.settledPrimary,
      ),
    interactionSource = interactionSource,
  )
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Stable
internal class AppAdaptivePaneLayoutState(
  val hasInlineNavigation: Boolean,
  val isFloatingPaneLayout: Boolean,
  val hasFloatingDrawerDeck: Boolean,
  val hasReaderOnBackStack: Boolean,
  val isReaderExpanded: Boolean,
  val isTwoPane: Boolean,
  val isTwoPaneState: State<Boolean>,
  val isFloatingPaneLayoutState: State<Boolean>,
  val hasFloatingDrawerDeckState: State<Boolean>,
  val listPaneSizeClassState: State<WindowSizeClass>,
  val readerPaneSizeClassState: State<WindowSizeClass>,
  val postSharedTransitionsEnabledState: State<Boolean>,
  val sideNavigationExpansionProgressProvider: () -> Float,
  val listDetailSceneStrategy: ListDetailSceneStrategy<NavKey>,
)

private class FloatRef(var value: Float)

private val MinReaderPaneWidth = 360.dp
private val MinListPaneContentWidth = 320.dp
