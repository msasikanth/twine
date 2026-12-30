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

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationEventHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.savedstate.serialization.SavedStateConfiguration
import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.app.AppNavigator
import dev.sasikanth.rss.reader.app.FloatingPaneContainer
import dev.sasikanth.rss.reader.app.FoldablePaneHostState
import dev.sasikanth.rss.reader.app.LocalSnackbarHostState
import dev.sasikanth.rss.reader.app.Screen
import dev.sasikanth.rss.reader.app.inlineNavContentPanePadding
import dev.sasikanth.rss.reader.app.inlineNavigationPaneWidth
import dev.sasikanth.rss.reader.app.inlineNavigationSwipeGesture
import dev.sasikanth.rss.reader.app.matchesNavContentKey
import dev.sasikanth.rss.reader.app.rememberContentWashNavDecorator
import dev.sasikanth.rss.reader.app.twineWashPopTransitionSpec
import dev.sasikanth.rss.reader.app.twineWashPredictivePopTransitionSpec
import dev.sasikanth.rss.reader.app.twineWashTransitionSpec
import dev.sasikanth.rss.reader.commands.MainCommandBridge
import dev.sasikanth.rss.reader.feeds.FeedsEffect
import dev.sasikanth.rss.reader.feeds.FeedsEvent
import dev.sasikanth.rss.reader.feeds.FeedsViewModel
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.ContentWashDimOverlay
import dev.sasikanth.rss.reader.ui.EInkMotionScheme
import dev.sasikanth.rss.reader.ui.LocalAppAmbientBackdropController
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.TwineDrawerMotionScheme
import dev.sasikanth.rss.reader.ui.TwineMotionScheme
import dev.sasikanth.rss.reader.ui.rememberContentWashDimState
import dev.sasikanth.rss.reader.ui.screenTransitionSpring
import dev.sasikanth.rss.reader.utils.LocalRootWindowSizeClass
import dev.sasikanth.rss.reader.utils.SuppressShortcuts
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclassesOfSealed
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.undo
import twine.shared.generated.resources.unpinnedSourceSnackbar
import twine.shared.generated.resources.unpinnedSourcesSnackbar

@OptIn(ExperimentalComposeUiApi::class, ExperimentalSerializationApi::class)
@Composable
internal fun MainScreen(
  feedsViewModel: FeedsViewModel,
  homeContent: @Composable (openDrawer: () -> Unit) -> Unit,
  searchContent: @Composable (openDrawer: () -> Unit) -> Unit,
  bookmarksContent: @Composable (openDrawer: () -> Unit) -> Unit,
  highlightsContent: @Composable (openDrawer: () -> Unit) -> Unit,
  downloadsContent: @Composable (openDrawer: () -> Unit) -> Unit,
  settingsContent: @Composable (openDrawer: () -> Unit) -> Unit,
  discoveryContent: @Composable (openDrawer: () -> Unit) -> Unit,
  insightsContent: @Composable (openDrawer: () -> Unit) -> Unit,
  openFeedInfoSheet: (id: String) -> Unit,
  openFeedHealth: () -> Unit,
  openGroupSelectionSheet: () -> Unit,
  openAddFeedScreen: () -> Unit,
  openPaywall: () -> Unit,
  isSideNavigationExpanded: Boolean,
  setSideNavigationExpanded: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  sideNavigationExpansionProgress: (() -> Float)? = null,
  canHandleBack: Boolean = true,
  canResetActiveSourceOnBack: Boolean = true,
  isModalOpen: Boolean = false,
  startTab: String? = null,
  foldablePaneHostState: FoldablePaneHostState? = null,
  isTwoPane: Boolean = false,
  mainCommandBridge: MainCommandBridge? = null,
  onLeaveDestination: () -> Unit = {},
  onRootBack: () -> Unit = {},
) {
  // Inline side navigation (rail/expanded drawer) is reserved for large widths; on
  // expanded widths (foldables) the navigation is a floating drawer pushing the
  // content panes, keeping them unresized when it opens.
  val sizeClass = LocalRootWindowSizeClass.current
  val hasInlineNavigation =
    sizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_LARGE_LOWER_BOUND)
  val hasFloatingDrawerDeck = foldablePaneHostState != null && !hasInlineNavigation
  val drawerState = rememberDrawerState(DrawerValue.Closed)
  val scope = rememberCoroutineScope()
  val isEInkMode = LocalEInkMode.current.enabled
  val currentIsEInkMode by rememberUpdatedState(isEInkMode)

  val config = remember {
    SavedStateConfiguration {
      serializersModule = SerializersModule {
        polymorphic(NavKey::class) { subclassesOfSealed<Screen>() }
      }
    }
  }

  val backStack = rememberNavBackStack(config, Screen.MainHome)
  val navigator = remember { AppNavigator(backStack) }

  val currentDestination = backStack.lastOrNull()

  val selectedDestination =
    when (currentDestination) {
      is Screen.MainHome -> MainDestination.Home
      is Screen.MainSearch -> MainDestination.Search
      is Screen.MainBookmarks -> MainDestination.Bookmarks
      is Screen.MainHighlights -> MainDestination.Highlights
      is Screen.MainDownloads -> MainDestination.Downloads
      is Screen.MainSettings -> MainDestination.Settings
      is Screen.MainDiscovery -> MainDestination.Discovery
      is Screen.MainInsights -> MainDestination.Insights
      else -> MainDestination.Home
    }

  LaunchedEffect(startTab) {
    if (startTab == Screen.Main.TAB_BOOKMARKS) {
      foldablePaneHostState?.selectedDestination = MainDestination.Bookmarks
      navigator.popUpTo(Screen.MainHome::class, inclusive = true)
      navigator.navigate(Screen.MainBookmarks)
    }
  }

  val hasActiveSource by
    remember(feedsViewModel) {
        feedsViewModel.state.map { it.activeSource != null }.distinctUntilChanged()
      }
      .collectAsStateWithLifecycle(initialValue = feedsViewModel.state.value.activeSource != null)

  val canResetActiveSource =
    canResetActiveSourceOnBack && selectedDestination == MainDestination.Home && hasActiveSource

  val isDrawerOpen =
    if (hasFloatingDrawerDeck) {
      foldablePaneHostState.isDrawerOpen
    } else {
      drawerState.isOpen
    }

  val focusManager = LocalFocusManager.current
  val snackbarHostState = LocalSnackbarHostState.current

  LaunchedEffect(feedsViewModel, snackbarHostState) {
    var undoSnackbarJob: Job? = null
    feedsViewModel.effects.collect { effect ->
      when (effect) {
        is FeedsEffect.ShowUnpinUndoSnackbar -> {
          val activeSnackbar = snackbarHostState.currentSnackbarData
          if (activeSnackbar != null) {
            activeSnackbar.dismiss()
          } else {
            undoSnackbarJob?.cancel()
          }
          undoSnackbarJob = launch {
            val message =
              if (effect.sources.size == 1) {
                getString(Res.string.unpinnedSourceSnackbar, effect.sources.first().name)
              } else {
                getPluralString(
                  Res.plurals.unpinnedSourcesSnackbar,
                  effect.sources.size,
                  effect.sources.size,
                )
              }
            val actionLabel = getString(Res.string.undo)
            val result =
              snackbarHostState.showSnackbar(
                message = message,
                actionLabel = actionLabel,
                duration = SnackbarDuration.Short,
              )
            if (result == SnackbarResult.ActionPerformed) {
              feedsViewModel.dispatch(FeedsEvent.UndoUnpinSources(effect.sources))
            }
          }
        }
      }
    }
  }

  LaunchedEffect(drawerState.currentValue) {
    if (drawerState.currentValue == DrawerValue.Closed) {
      feedsViewModel.dispatch(FeedsEvent.ClearSearchQuery)
      feedsViewModel.dispatch(FeedsEvent.CancelSourcesSelection)
    }
  }

  LaunchedEffect(isSideNavigationExpanded) {
    if (!isSideNavigationExpanded) {
      feedsViewModel.dispatch(FeedsEvent.ClearSearchQuery)
      feedsViewModel.dispatch(FeedsEvent.CancelSourcesSelection)
    }
  }

  LaunchedEffect(isDrawerOpen, isSideNavigationExpanded) {
    if (isDrawerOpen || isSideNavigationExpanded) {
      focusManager.clearFocus()
    }
  }

  val openDrawer = {
    focusManager.clearFocus()
    when {
      hasInlineNavigation -> {
        setSideNavigationExpanded(!isSideNavigationExpanded)
      }
      hasFloatingDrawerDeck -> {
        foldablePaneHostState.isDrawerOpen = !foldablePaneHostState.isDrawerOpen
      }
      else -> {
        scope.launch {
          if (currentIsEInkMode) drawerState.snapTo(DrawerValue.Open) else drawerState.open()
        }
      }
    }
    Unit
  }

  val goBackToHome = {
    if (selectedDestination != MainDestination.Home) {
      foldablePaneHostState?.selectedDestination = MainDestination.Home
      onLeaveDestination()
      navigator.popUpTo(Screen.MainHome::class, inclusive = false)
    }
  }

  val navigateToDestination = { destination: MainDestination, notifyLeave: Boolean ->
    if (selectedDestination != destination) {
      foldablePaneHostState?.selectedDestination = destination
      if (notifyLeave) {
        onLeaveDestination()
      }
      navigator.popUpTo(Screen.MainHome::class, inclusive = false)
      val route =
        when (destination) {
          MainDestination.Home -> null
          MainDestination.Search -> Screen.MainSearch
          MainDestination.Bookmarks -> Screen.MainBookmarks
          MainDestination.Highlights -> Screen.MainHighlights
          MainDestination.Downloads -> Screen.MainDownloads
          MainDestination.Settings -> Screen.MainSettings
          MainDestination.Discovery -> Screen.MainDiscovery
          MainDestination.Insights -> Screen.MainInsights
        }
      if (route != null) {
        navigator.navigate(route)
      }
    }
    Unit
  }

  if (foldablePaneHostState != null) {
    SideEffect {
      if (mainCommandBridge?.pendingDestination?.value == null) {
        foldablePaneHostState.selectedDestination = selectedDestination
      }
      foldablePaneHostState.feedsViewModel = feedsViewModel
      foldablePaneHostState.onDestinationSelected = { navigateToDestination(it, true) }
    }
    DisposableEffect(foldablePaneHostState) {
      onDispose {
        if (foldablePaneHostState.feedsViewModel === feedsViewModel) {
          foldablePaneHostState.feedsViewModel = null
        }
        foldablePaneHostState.onDestinationSelected = null
      }
    }
  }

  if (mainCommandBridge != null) {
    val currentNavigateToDestination by rememberUpdatedState(navigateToDestination)
    SideEffect { mainCommandBridge.activeDestination = selectedDestination }
    LaunchedEffect(mainCommandBridge, feedsViewModel) {
      mainCommandBridge.pendingDestination.collect { request ->
        if (request != null) {
          if (request.destination == MainDestination.Home && request.resetHomeSource) {
            feedsViewModel.dispatch(FeedsEvent.OnHomeSelected)
          }
          currentNavigateToDestination(request.destination, !request.preserveDetail)
          if (drawerState.targetValue == DrawerValue.Open) {
            scope.launch {
              if (currentIsEInkMode) drawerState.snapTo(DrawerValue.Closed) else drawerState.close()
            }
          }
          mainCommandBridge.consumePendingDestination(request.token)
        }
      }
    }
  }

  val currentHomeContent by rememberUpdatedState(homeContent)
  val currentSearchContent by rememberUpdatedState(searchContent)
  val currentBookmarksContent by rememberUpdatedState(bookmarksContent)
  val currentHighlightsContent by rememberUpdatedState(highlightsContent)
  val currentDownloadsContent by rememberUpdatedState(downloadsContent)
  val currentSettingsContent by rememberUpdatedState(settingsContent)
  val currentDiscoveryContent by rememberUpdatedState(discoveryContent)
  val currentInsightsContent by rememberUpdatedState(insightsContent)
  val currentOpenPaywall by rememberUpdatedState(openPaywall)
  val currentOpenAddFeedScreen by rememberUpdatedState(openAddFeedScreen)
  val currentHasInlineNavigation by rememberUpdatedState(hasInlineNavigation)
  val currentOpenDrawerState = rememberUpdatedState(openDrawer)
  val currentGoBackToHomeState = rememberUpdatedState(goBackToHome)
  val stableOpenDrawer = remember(currentOpenDrawerState) { { currentOpenDrawerState.value() } }
  val stableGoBackToHome =
    remember(currentGoBackToHomeState) { { currentGoBackToHomeState.value() } }
  val currentSetSideNavigationExpanded by rememberUpdatedState(setSideNavigationExpanded)
  val currentSelectedDestination by rememberUpdatedState(selectedDestination)
  val currentOnLeaveDestination by rememberUpdatedState(onLeaveDestination)
  val currentOpenFeedInfoSheet by rememberUpdatedState(openFeedInfoSheet)
  val currentOpenFeedHealth by rememberUpdatedState(openFeedHealth)
  val currentOpenGroupSelectionSheet by rememberUpdatedState(openGroupSelectionSheet)
  val currentFoldablePaneHostState by rememberUpdatedState(foldablePaneHostState)

  val movableMainContent = remember {
    movableContentOf { secondaryNavAction: () -> Unit ->
      MainScreenContent(
        navigator = navigator,
        homeContent = { currentHomeContent(stableOpenDrawer) },
        searchContent = { currentSearchContent(secondaryNavAction) },
        bookmarksContent = { currentBookmarksContent(secondaryNavAction) },
        highlightsContent = { currentHighlightsContent(secondaryNavAction) },
        downloadsContent = { currentDownloadsContent(secondaryNavAction) },
        settingsContent = { currentSettingsContent(secondaryNavAction) },
        discoveryContent = { currentDiscoveryContent(secondaryNavAction) },
        insightsContent = { currentInsightsContent(secondaryNavAction) },
        onBack = stableGoBackToHome,
      )
    }
  }

  val drawerContent =
    @Composable { isExpanded: Boolean, expansionProgress: (() -> Float)? ->
      val feedsState by feedsViewModel.state.collectAsStateWithLifecycle()

      LaunchedEffect(feedsState.openPaywall, feedsState.openAddFeedScreen) {
        when {
          feedsState.openPaywall -> {
            currentOpenPaywall()
            feedsViewModel.dispatch(FeedsEvent.MarkOpenPaywallDone)
          }
          feedsState.openAddFeedScreen -> {
            currentOpenAddFeedScreen()
            feedsViewModel.dispatch(FeedsEvent.MarkOpenAddFeedDone)
          }
        }
      }

      val showCloseIcon = !currentHasInlineNavigation
      val dismissOnSelection = !currentHasInlineNavigation
      val closeDrawerWithFocusClear = {
        focusManager.clearFocus()
        if (currentHasInlineNavigation) {
          currentSetSideNavigationExpanded(false)
        } else {
          scope.launch {
            if (currentIsEInkMode) drawerState.snapTo(DrawerValue.Closed) else drawerState.close()
          }
        }
        Unit
      }
      val onToggleExpandWithFocusClear =
        if (currentHasInlineNavigation) {
          {
            focusManager.clearFocus()
            stableOpenDrawer()
          }
        } else {
          null
        }

      LaunchedEffect(isExpanded) { focusManager.clearFocus() }

      NavigationDrawerContent(
        state = feedsState,
        searchQuery = feedsViewModel.searchQuery,
        selectedDestination = currentSelectedDestination,
        onDestinationSelect = {
          if (it == MainDestination.Home && currentSelectedDestination == MainDestination.Home) {
            feedsViewModel.dispatch(FeedsEvent.OnHomeSelected)
          } else {
            currentFoldablePaneHostState?.selectedDestination = it
            currentOnLeaveDestination()
            val route =
              when (it) {
                MainDestination.Home -> Screen.MainHome
                MainDestination.Search -> Screen.MainSearch
                MainDestination.Bookmarks -> Screen.MainBookmarks
                MainDestination.Highlights -> Screen.MainHighlights
                MainDestination.Downloads -> Screen.MainDownloads
                MainDestination.Settings -> Screen.MainSettings
                MainDestination.Discovery -> Screen.MainDiscovery
                MainDestination.Insights -> Screen.MainInsights
              }

            // pop up to start destination, launch single top, restore state
            // in navigation 3 with AppNavigator, we can simulate this:
            navigator.popUpTo(Screen.MainHome::class, inclusive = false)
            if (route != Screen.MainHome) {
              navigator.navigate(route)
            }
          }

          if (drawerState.targetValue == DrawerValue.Open) {
            scope.launch {
              if (currentIsEInkMode) drawerState.snapTo(DrawerValue.Closed) else drawerState.close()
            }
          }
        },
        dispatch = feedsViewModel::dispatch,
        openFeedInfoSheet = currentOpenFeedInfoSheet,
        openFeedHealth = currentOpenFeedHealth,
        openGroupSelectionSheet = currentOpenGroupSelectionSheet,
        closeDrawer = closeDrawerWithFocusClear,
        expanded = isExpanded,
        expansionProgress = expansionProgress,
        isDrawerOpen =
          if (currentHasInlineNavigation) {
            isSideNavigationExpanded
          } else {
            drawerState.currentValue == DrawerValue.Open
          },
        showCloseIcon = showCloseIcon,
        dismissOnSelection = dismissOnSelection,
        onFloatingCanvas = currentHasInlineNavigation && currentFoldablePaneHostState != null,
        onToggleExpand = onToggleExpandWithFocusClear,
        scrollIndex = feedsViewModel.drawerListScrollIndex,
        scrollOffset = feedsViewModel.drawerListScrollOffset,
        onScrollPositionChange = { index, offset ->
          feedsViewModel.drawerListScrollIndex = index
          feedsViewModel.drawerListScrollOffset = offset
        },
      )
    }

  when {
    hasInlineNavigation -> {
      val hasFloatingPane = foldablePaneHostState != null
      val density = LocalDensity.current
      val layoutDirection = LocalLayoutDirection.current
      val isRtl = layoutDirection == LayoutDirection.Rtl
      val startSystemInset =
        if (hasFloatingPane) {
          WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .asPaddingValues()
            .calculateStartPadding(layoutDirection)
        } else {
          0.dp
        }
      Row(
        modifier =
          modifier
            .fillMaxSize()
            .inlineNavigationSwipeGesture(
              enabled = !isEInkMode && !isModalOpen && platform !is Platform.Desktop,
              isExpanded = isSideNavigationExpanded,
              isRtl = isRtl,
              distanceThresholdPx = with(density) { 48.dp.toPx() },
              velocityThresholdPx = with(density) { 200.dp.toPx() },
              onExpandedChange = setSideNavigationExpanded,
            )
      ) {
        val collapsedWidth =
          inlineNavigationPaneWidth(
            isSideNavigationExpanded = false,
            hasFloatingPane = hasFloatingPane,
          )
        val expandedWidth =
          inlineNavigationPaneWidth(
            isSideNavigationExpanded = true,
            hasFloatingPane = hasFloatingPane,
          )
        val expansionProgressProvider: () -> Float =
          if (sideNavigationExpansionProgress != null) {
            sideNavigationExpansionProgress
          } else {
            val expansionProgressState =
              animateFloatAsState(
                targetValue = if (isSideNavigationExpanded) 1f else 0f,
                animationSpec =
                  if (isEInkMode) snap() else screenTransitionSpring(visibilityThreshold = 0.0005f),
              )
            remember(expansionProgressState) { { expansionProgressState.value } }
          }

        Box(
          modifier =
            Modifier.clipToBounds().layout { measurable, constraints ->
              val progress = expansionProgressProvider().coerceIn(0f, 1f)
              val currentWidth = lerp(collapsedWidth, expandedWidth, progress)
              val widthPx = (startSystemInset + currentWidth).roundToPx()
              val placeable =
                measurable.measure(constraints.copy(minWidth = widthPx, maxWidth = widthPx))
              layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
            }
        ) {
          drawerContent(isSideNavigationExpanded, expansionProgressProvider)
        }

        FloatingPaneContainer(
          enabled = hasFloatingPane,
          outerPadding = inlineNavContentPanePadding(isTwoPane = isTwoPane),
          insetSides =
            if (isTwoPane) {
              WindowInsetsSides.Top + WindowInsetsSides.Bottom
            } else {
              WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.End
            },
          modifier = Modifier.weight(1f),
        ) {
          movableMainContent(stableGoBackToHome)
        }
      }
    }
    hasFloatingDrawerDeck -> {
      Box(modifier = modifier.fillMaxSize()) { movableMainContent(stableOpenDrawer) }
    }
    else -> {
      val containerWidthPx = LocalWindowInfo.current.containerSize.width
      var drawerWidthPx by remember { mutableIntStateOf(0) }

      MaterialTheme(motionScheme = if (isEInkMode) EInkMotionScheme else TwineDrawerMotionScheme) {
        ModalNavigationDrawer(
          modifier = modifier,
          drawerState = drawerState,
          gesturesEnabled =
            !isEInkMode &&
              platform !is Platform.Desktop &&
              (drawerState.targetValue == DrawerValue.Open ||
                (selectedDestination == MainDestination.Home && !hasActiveSource)),
          drawerContent = {
            MaterialTheme(motionScheme = if (isEInkMode) EInkMotionScheme else TwineMotionScheme) {
              val colorScheme = AppTheme.colorScheme
              ModalDrawerSheet(
                // Full-width on phones; partial overlay (Gmail-style) on foldables/expanded.
                modifier =
                  Modifier.fillMaxWidth()
                    .widthIn(max = 400.dp)
                    .onSizeChanged { drawerWidthPx = it.width }
                    .drawBehind { drawRect(colorScheme.backdrop) },
                windowInsets = WindowInsets(0, 0, 0, 0),
                drawerContainerColor = Color.Transparent,
                drawerContentColor = colorScheme.settledOnSurface,
                drawerShape = RectangleShape,
              ) {
                Box(modifier = Modifier.size(0.dp).focusable(true))

                drawerContent(true, null)
              }
            }
          },
        ) {
          MaterialTheme(motionScheme = if (isEInkMode) EInkMotionScheme else TwineMotionScheme) {
            Box(
              modifier =
                Modifier.fillMaxSize().drawWithContent {
                  val isOpaqueDrawerCoveringViewport =
                    drawerWidthPx >= containerWidthPx - 1 && drawerState.currentOffset >= -0.5f
                  if (!isOpaqueDrawerCoveringViewport) {
                    drawContent()
                  }
                }
            ) {
              movableMainContent(stableGoBackToHome)
            }
          }
        }
      }
    }
  }

  val isBackHandlingDrawer = isDrawerOpen && (hasFloatingDrawerDeck || platform !is Platform.Apple)
  SuppressShortcuts(enabled = isDrawerOpen)
  NavigationEventHandler(
    state = rememberNavigationEventState(NavigationEventInfo.None),
    isBackEnabled = !isModalOpen && (isBackHandlingDrawer || !canHandleBack || canResetActiveSource),
  ) {
    when {
      isBackHandlingDrawer -> {
        if (hasFloatingDrawerDeck) {
          foldablePaneHostState.isDrawerOpen = false
        } else {
          scope.launch {
            if (currentIsEInkMode) drawerState.snapTo(DrawerValue.Closed) else drawerState.close()
          }
        }
      }
      !canHandleBack -> {
        onRootBack()
      }
      else -> {
        feedsViewModel.dispatch(FeedsEvent.OnHomeSelected)
      }
    }
  }
}

@Composable
private fun MainScreenContent(
  navigator: AppNavigator,
  homeContent: @Composable () -> Unit,
  searchContent: @Composable () -> Unit,
  bookmarksContent: @Composable () -> Unit,
  highlightsContent: @Composable () -> Unit,
  downloadsContent: @Composable () -> Unit,
  settingsContent: @Composable () -> Unit,
  discoveryContent: @Composable () -> Unit,
  insightsContent: @Composable () -> Unit,
  onBack: () -> Unit,
) {
  val currentHomeContent by rememberUpdatedState(homeContent)
  val currentSearchContent by rememberUpdatedState(searchContent)
  val currentBookmarksContent by rememberUpdatedState(bookmarksContent)
  val currentHighlightsContent by rememberUpdatedState(highlightsContent)
  val currentDownloadsContent by rememberUpdatedState(downloadsContent)
  val currentSettingsContent by rememberUpdatedState(settingsContent)
  val currentDiscoveryContent by rememberUpdatedState(discoveryContent)
  val currentInsightsContent by rememberUpdatedState(insightsContent)

  val entryProvider =
    remember(navigator) {
      entryProvider<NavKey> {
        entry<Screen.MainHome> { currentHomeContent() }
        entry<Screen.MainSearch> { currentSearchContent() }
        entry<Screen.MainBookmarks> { currentBookmarksContent() }
        entry<Screen.MainHighlights> { currentHighlightsContent() }
        entry<Screen.MainDownloads> { currentDownloadsContent() }
        entry<Screen.MainSettings> { currentSettingsContent() }
        entry<Screen.MainDiscovery> { currentDiscoveryContent() }
        entry<Screen.MainInsights> { currentInsightsContent() }
      }
    }

  val ambientBackdropController = LocalAppAmbientBackdropController.current
  val isEInkMode = LocalEInkMode.current.enabled
  val washDimState = rememberContentWashDimState()
  washDimState.isEnabled = !isEInkMode
  val saveableStateHolderDecorator = rememberSaveableStateHolderNavEntryDecorator<NavKey>()
  val contentWashDecorator =
    rememberContentWashNavDecorator(
      backStackSize = navigator.backStack.size,
      washDimState = washDimState,
    ) { contentKey, weight ->
      if (contentKey.matchesNavContentKey(Screen.MainHome)) {
        ambientBackdropController?.updateMainHomeWeight(weight)
      }
    }
  val entryDecorators =
    remember(saveableStateHolderDecorator, contentWashDecorator) {
      listOf(saveableStateHolderDecorator, contentWashDecorator)
    }

  Box(modifier = Modifier.fillMaxSize()) {
    NavDisplay(
      backStack = navigator.backStack,
      entryProvider = entryProvider,
      entryDecorators = entryDecorators,
      transitionSpec = {
        if (isEInkMode) EnterTransition.None togetherWith ExitTransition.None
        else twineWashTransitionSpec(washDimState)
      },
      popTransitionSpec = {
        if (isEInkMode) EnterTransition.None togetherWith ExitTransition.None
        else twineWashPopTransitionSpec(washDimState)
      },
      predictivePopTransitionSpec = {
        if (isEInkMode) EnterTransition.None togetherWith ExitTransition.None
        else twineWashPredictivePopTransitionSpec(washDimState)
      },
      onBack = onBack,
    )

    if (!isEInkMode) {
      ContentWashDimOverlay(state = washDimState, isDarkTheme = AppTheme.isDark)
    }
  }
}
