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

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.sasikanth.rss.reader.debug.ui.DebugPerformanceOverlay
import dev.sasikanth.rss.reader.feeds.FeedsEvent
import dev.sasikanth.rss.reader.main.ui.MainDestination
import dev.sasikanth.rss.reader.main.ui.NavigationDrawerContent
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppAmbientBackdropController
import dev.sasikanth.rss.reader.ui.AppAmbientBackdropLayer
import dev.sasikanth.rss.reader.ui.ContentWashDimOverlay
import dev.sasikanth.rss.reader.ui.ContentWashDimState
import dev.sasikanth.rss.reader.ui.ContentWashShaderWarmup
import dev.sasikanth.rss.reader.ui.LocalAppAmbientBackdropController
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.LocalPostSharedTransitionState
import dev.sasikanth.rss.reader.ui.LocalSharedTransitionScope
import dev.sasikanth.rss.reader.ui.PostSharedTransitionState
import dev.sasikanth.rss.reader.utils.LocalHasPointer
import dev.sasikanth.rss.reader.utils.detectPointerInput
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun AppNavigationHost(
  navigator: AppNavigator,
  entryProvider: (NavKey) -> NavEntry<NavKey>,
  adaptiveLayout: AppAdaptivePaneLayoutState,
  foldablePaneHostState: FoldablePaneHostState,
  postSharedTransitionState: PostSharedTransitionState,
  ambientBackdropController: AppAmbientBackdropController,
  rootWashDimState: ContentWashDimState,
  displayState: AppNavigationDisplayState,
  resolveRootCanvasColor: () -> Color,
  onDetectPointer: () -> Unit,
  onCollapseReaderPane: () -> Unit,
  modifier: Modifier = Modifier,
  rootShortcutModifier: Modifier = Modifier,
) {
  val backStack = navigator.backStack
  val snackbarHostState = LocalSnackbarHostState.current
  val hasPointer = LocalHasPointer.current
  val isEInkMode = LocalEInkMode.current.enabled
  val hasBottomSheetOverlay by
    remember(backStack) { derivedStateOf { backStack.lastOrNull().isBottomSheetOverlay() } }
  val saveableStateHolderDecorator = rememberSaveableStateHolderNavEntryDecorator<NavKey>()
  val viewModelStoreDecorator = rememberViewModelStoreNavEntryDecorator<NavKey>()
  val bottomSheetSceneStrategy = remember { BottomSheetSceneStrategy<NavKey>() }
  val nonOverlayBackStackSize =
    backStack.count { !it.isBottomSheetOverlay() && it !is Screen.ImageViewer }
  val hasEnteredMain = remember { mutableStateOf(false) }
  LaunchedEffect(displayState.isInMain) {
    if (displayState.isInMain) {
      hasEnteredMain.value = true
    }
  }

  val lastTopNonOverlayScreen = remember { mutableStateOf(displayState.topNonOverlayScreen) }
  val isBootFromPlaceholder = remember {
    mutableStateOf(displayState.topNonOverlayScreen is Screen.Placeholder)
  }
  if (displayState.topNonOverlayScreen != lastTopNonOverlayScreen.value) {
    isBootFromPlaceholder.value = lastTopNonOverlayScreen.value is Screen.Placeholder
    lastTopNonOverlayScreen.value = displayState.topNonOverlayScreen
  }
  rootWashDimState.isEnabled =
    !isEInkMode && !adaptiveLayout.isTwoPane && !isBootFromPlaceholder.value

  val contentWashDecorator =
    rememberContentWashNavDecorator(
      backStackSize = nonOverlayBackStackSize,
      washStartAnchorProvider = { postSharedTransitionState.washStartAnchor },
      washEndAnchorProvider = { postSharedTransitionState.washEndAnchor },
      washDimState = rootWashDimState,
    ) { contentKey, weight ->
      ambientBackdropController.updateRootEntryWeight(
        contentKey = contentKey,
        isMain = contentKey.matchesNavContentKeyPrefix("Main("),
        isReader = contentKey.matchesNavContentKeyPrefix("Reader("),
        weight = weight,
      )
    }
  val entryDecorators =
    remember(saveableStateHolderDecorator, viewModelStoreDecorator, contentWashDecorator) {
      listOf(saveableStateHolderDecorator, viewModelStoreDecorator, contentWashDecorator)
    }
  val sceneStrategies =
    remember(bottomSheetSceneStrategy, adaptiveLayout.listDetailSceneStrategy) {
      listOf(bottomSheetSceneStrategy, adaptiveLayout.listDetailSceneStrategy)
    }

  SharedTransitionLayout(modifier = modifier) {
    LaunchedEffect(this, ambientBackdropController) {
      snapshotFlow {
          backStack.none { it is Screen.Reader } &&
            !postSharedTransitionState.isReaderComposed &&
            !isTransitionActive
        }
        .distinctUntilChanged()
        .filter { it }
        .collect {
          postSharedTransitionState.clearInitialPost()
          ambientBackdropController.clearPendingReader()
        }
    }
    LaunchedEffect(this, postSharedTransitionState) {
      snapshotFlow { backStack.none { it is Screen.ImageViewer } && !isTransitionActive }
        .distinctUntilChanged()
        .filter { it }
        .collect { postSharedTransitionState.clearImageViewerIfIdle() }
    }
    CompositionLocalProvider(
      LocalSharedTransitionScope provides if (isEInkMode) null else this,
      LocalPostSharedTransitionState provides if (isEInkMode) null else postSharedTransitionState,
      LocalAppAmbientBackdropController provides ambientBackdropController,
    ) {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .then(
              if (!hasPointer) {
                Modifier.detectPointerInput(onDetectPointer)
              } else {
                Modifier
              }
            )
      ) {
        Spacer(modifier = Modifier.fillMaxSize().drawBehind { drawRect(resolveRootCanvasColor()) })

        if (!isEInkMode && !adaptiveLayout.isTwoPane && !adaptiveLayout.isFloatingPaneLayout) {
          AppAmbientBackdropLayer(
            controller = ambientBackdropController,
            isDarkTheme = displayState.useDarkTheme,
            modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
          )
        }

        FoldableDrawerDeckLayout(
          enabled =
            adaptiveLayout.hasFloatingDrawerDeck && displayState.isTopScreenFloatingDeckHost,
          isDrawerOpen = foldablePaneHostState.isDrawerOpen,
          onDrawerOpenChange = { foldablePaneHostState.isDrawerOpen = it },
          gesturesEnabled =
            adaptiveLayout.hasFloatingDrawerDeck &&
              displayState.isTopScreenFloatingDeckHost &&
              !adaptiveLayout.isReaderExpanded &&
              !hasBottomSheetOverlay,
          drawerContent = {
            FoldableDrawerDeckContent(
              foldablePaneHostState = foldablePaneHostState,
              navigator = navigator,
            )
          },
        ) {
          Box(modifier = Modifier.fillMaxSize()) {
            NavigationBackHandler(
              state = rememberNavigationEventState(NavigationEventInfo.None),
              isBackEnabled =
                platform is Platform.Desktop &&
                  adaptiveLayout.isTwoPane &&
                  backStack.lastOrNull() is Screen.Reader,
            ) {
              navigator.goBack()
            }

            NavDisplay(
              modifier = Modifier.fillMaxSize().then(rootShortcutModifier),
              backStack = backStack,
              entryProvider = entryProvider,
              entryDecorators = entryDecorators,
              sceneStrategies = sceneStrategies,
              transitionSpec = {
                when {
                  isEInkMode -> EnterTransition.None togetherWith ExitTransition.None
                  initialState.entries.any {
                    it.contentKey.matchesNavContentKey(Screen.Placeholder)
                  } ->
                    fadeIn(tween(durationMillis = 240)) togetherWith
                      fadeOut(tween(durationMillis = 180))
                  else -> twineWashTransitionSpec(rootWashDimState)
                }
              },
              popTransitionSpec = {
                if (isEInkMode) EnterTransition.None togetherWith ExitTransition.None
                else twineWashPopTransitionSpec(rootWashDimState)
              },
              predictivePopTransitionSpec = {
                if (isEInkMode) EnterTransition.None togetherWith ExitTransition.None
                else twineWashPredictivePopTransitionSpec(rootWashDimState)
              },
              onBack = {
                if (backStack.lastOrNull().isBottomSheetOverlay()) {
                  navigator.goBack()
                } else if (foldablePaneHostState.isDrawerOpen) {
                  foldablePaneHostState.isDrawerOpen = false
                } else if (displayState.isReaderPaneExpanded) {
                  onCollapseReaderPane()
                } else {
                  navigator.goBack()
                }
              },
            )

            if (!isEInkMode) {
              ContentWashDimOverlay(
                state = rootWashDimState,
                isDarkTheme = displayState.useDarkTheme,
              )
            }
          }
        }

        if (hasEnteredMain.value && !isEInkMode) {
          ContentWashShaderWarmup(isDarkTheme = displayState.useDarkTheme)
        }

        SnackbarHost(
          hostState = snackbarHostState,
          modifier =
            Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing),
        )

        if (displayState.showFpsOverlay || displayState.showWindowSizeOverlay) {
          DebugPerformanceOverlay(
            showFps = displayState.showFpsOverlay,
            showWindowSize = displayState.showWindowSizeOverlay,
            modifier = Modifier.fillMaxSize(),
          )
        }
      }
    }
  }
}

@Composable
private fun FoldableDrawerDeckContent(
  foldablePaneHostState: FoldablePaneHostState,
  navigator: AppNavigator,
) {
  val feedsVm = foldablePaneHostState.feedsViewModel ?: return
  val feedsState by feedsVm.state.collectAsStateWithLifecycle()
  val focusManager = LocalFocusManager.current
  val currentOpenPaywall by rememberUpdatedState { navigator.navigate(Screen.Paywall) }
  val currentOpenAddFeed by rememberUpdatedState { navigator.navigate(Screen.AddFeed) }

  LaunchedEffect(feedsState.openPaywall, feedsState.openAddFeedScreen) {
    when {
      feedsState.openPaywall -> {
        currentOpenPaywall()
        feedsVm.dispatch(FeedsEvent.MarkOpenPaywallDone)
      }
      feedsState.openAddFeedScreen -> {
        currentOpenAddFeed()
        feedsVm.dispatch(FeedsEvent.MarkOpenAddFeedDone)
      }
    }
  }

  LaunchedEffect(true) { focusManager.clearFocus() }

  NavigationDrawerContent(
    state = feedsState,
    searchQuery = feedsVm.searchQuery,
    selectedDestination = foldablePaneHostState.selectedDestination,
    onDestinationSelect = { destination ->
      if (
        destination == MainDestination.Home &&
          foldablePaneHostState.selectedDestination == MainDestination.Home
      ) {
        feedsVm.dispatch(FeedsEvent.OnHomeSelected)
      } else {
        foldablePaneHostState.selectedDestination = destination
        navigator.popUpTo(Screen.Main::class, inclusive = false)
        foldablePaneHostState.isAutoSelectedReader = false
        foldablePaneHostState.isAutoSelectedSettingsDetail = false
        foldablePaneHostState.onDestinationSelected?.invoke(destination)
      }
      foldablePaneHostState.isDrawerOpen = false
    },
    dispatch = feedsVm::dispatch,
    openFeedInfoSheet = { feedId -> navigator.navigate(Modals.FeedInfo(feedId)) },
    openFeedHealth = {
      foldablePaneHostState.isDrawerOpen = false
      navigator.navigate(Screen.FeedHealth)
    },
    openGroupSelectionSheet = { feedsVm.dispatch(FeedsEvent.OnAddToGroupClicked) },
    closeDrawer = {
      focusManager.clearFocus()
      foldablePaneHostState.isDrawerOpen = false
    },
    expanded = true,
    showCloseIcon = false,
    dismissOnSelection = true,
    onFloatingCanvas = true,
    scrollIndex = feedsVm.drawerListScrollIndex,
    scrollOffset = feedsVm.drawerListScrollOffset,
    onScrollPositionChange = { index, offset ->
      feedsVm.drawerListScrollIndex = index
      feedsVm.drawerListScrollOffset = offset
    },
  )
}

@Immutable
internal data class AppNavigationDisplayState(
  val topNonOverlayScreen: NavKey?,
  val isInMain: Boolean,
  val isTopScreenFloatingDeckHost: Boolean,
  val isReaderPaneExpanded: Boolean,
  val useDarkTheme: Boolean,
  val showFpsOverlay: Boolean,
  val showWindowSizeOverlay: Boolean,
)
