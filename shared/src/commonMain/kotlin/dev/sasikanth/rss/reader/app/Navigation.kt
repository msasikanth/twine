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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.metadata
import androidx.navigation3.ui.NavDisplay
import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.bazqux.ui.BAZQUX_LOGIN_SUCCESS_KEY
import dev.sasikanth.rss.reader.bookmarks.BookmarksViewModel
import dev.sasikanth.rss.reader.bookmarks.ui.BookmarksScreen
import dev.sasikanth.rss.reader.commands.MainCommandBridge
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.discovery.DiscoveryViewModel
import dev.sasikanth.rss.reader.discovery.ui.DiscoveryScreen
import dev.sasikanth.rss.reader.downloads.DownloadsViewModel
import dev.sasikanth.rss.reader.downloads.ui.DownloadsScreen
import dev.sasikanth.rss.reader.feeds.FeedsEvent
import dev.sasikanth.rss.reader.feeds.FeedsViewModel
import dev.sasikanth.rss.reader.freshrss.ui.FRESH_RSS_LOGIN_SUCCESS_KEY
import dev.sasikanth.rss.reader.groupselection.ui.SELECTED_GROUPS_KEY
import dev.sasikanth.rss.reader.highlights.HighlightsViewModel
import dev.sasikanth.rss.reader.highlights.ui.HighlightsScreen
import dev.sasikanth.rss.reader.home.HomeViewModel
import dev.sasikanth.rss.reader.home.ui.HomePaneContext
import dev.sasikanth.rss.reader.home.ui.HomeScreen
import dev.sasikanth.rss.reader.main.ui.MainDestination
import dev.sasikanth.rss.reader.main.ui.MainScreen
import dev.sasikanth.rss.reader.miniflux.ui.MINIFLUX_LOGIN_SUCCESS_KEY
import dev.sasikanth.rss.reader.nextcloudnews.ui.NEXTCLOUD_NEWS_LOGIN_SUCCESS_KEY
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen
import dev.sasikanth.rss.reader.reader.ReaderViewModel
import dev.sasikanth.rss.reader.reader.page.ReaderPageViewModel
import dev.sasikanth.rss.reader.reader.ui.ReaderScreen
import dev.sasikanth.rss.reader.search.SearchEvent
import dev.sasikanth.rss.reader.search.SearchViewModel
import dev.sasikanth.rss.reader.search.ui.SearchScreen
import dev.sasikanth.rss.reader.settings.SettingsEvent
import dev.sasikanth.rss.reader.settings.SettingsViewModel
import dev.sasikanth.rss.reader.settings.ui.SettingsScreen
import dev.sasikanth.rss.reader.statistics.StatisticsViewModel
import dev.sasikanth.rss.reader.statistics.ui.StatisticsScreen
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.ContentWashDimState
import dev.sasikanth.rss.reader.ui.LocalNavAnimatedContentScopeOrNull
import dev.sasikanth.rss.reader.ui.LocalPostSharedAnimatedVisibilityScope
import dev.sasikanth.rss.reader.ui.LocalPostSharedTransitionState
import dev.sasikanth.rss.reader.ui.PostSharedTransitionState
import dev.sasikanth.rss.reader.ui.ReaderInitialAppearance
import dev.sasikanth.rss.reader.utils.LocalRootWindowSizeClass
import dev.sasikanth.rss.reader.utils.LocalWindowSizeClass
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.readerPanePlaceholder

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
internal fun EntryProviderScope<NavKey>.mainScreen(
  navigator: AppNavigator,
  useDarkTheme: Boolean,
  toggleLightStatusBar: (isLightStatusBar: Boolean) -> Unit,
  toggleLightNavBar: (isLightNavBar: Boolean) -> Unit,
  homeViewModel: () -> HomeViewModel,
  feedsViewModel: () -> FeedsViewModel,
  searchViewModel: () -> SearchViewModel,
  bookmarksViewModel: () -> BookmarksViewModel,
  highlightsViewModel: () -> HighlightsViewModel,
  downloadsViewModel: () -> DownloadsViewModel,
  settingsViewModel: () -> SettingsViewModel,
  discoveryViewModel: () -> DiscoveryViewModel,
  statisticsViewModel: () -> StatisticsViewModel,
  openPost: (Int, ResolvedPost, FromScreen) -> Unit,
  openHighlightPost: (Int, ResolvedPost, String?) -> Unit = { index, post, _ ->
    openPost(index, post, FromScreen.Highlights)
  },
  openCurrentlyPlaying: () -> Unit,
  screenModifier: Modifier,
  isSideNavigationExpanded: MutableState<Boolean>,
  listPaneSizeClass: State<WindowSizeClass>,
  postSharedTransitionsEnabled: State<Boolean>,
  isFloatingPaneLayout: State<Boolean>,
  hasFloatingDrawerDeck: State<Boolean>,
  isTwoPane: State<Boolean>,
  foldablePaneHostState: FoldablePaneHostState,
  mainCommandBridge: MainCommandBridge,
  autoSelectPost: (Int, ResolvedPost, FromScreen, String) -> Unit,
) {
  entry<Screen.Main>(
    metadata =
      ListDetailSceneStrategy.listPane(
        detailPlaceholder = {
          if (foldablePaneHostState.selectedDestination == MainDestination.Settings) {
            val isFloating = isFloatingPaneLayout.value
            val twoPane = isTwoPane.value
            FloatingPaneContainer(
              enabled = isFloating,
              outerPadding =
                if (twoPane) foldableTwoPaneEndPadding() else foldableSinglePanePadding(),
              insetSides =
                if (twoPane) {
                  WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.End
                } else {
                  WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                },
            ) {}
          } else {
            ReaderPanePlaceholder(isFloatingPaneLayout = isFloatingPaneLayout.value)
          }
        }
      )
  ) { mainRoute ->
    val triggerSync = mainRoute.triggerSync
    val startTab = mainRoute.startTab
    val feedsViewModel = viewModel { feedsViewModel() }
    val postSharedScope =
      if (postSharedTransitionsEnabled.value) LocalNavAnimatedContentScopeOrNull.current else null
    val postSharedTransitionState = LocalPostSharedTransitionState.current
    if (postSharedTransitionState != null) {
      DisposableEffect(postSharedTransitionState) {
        postSharedTransitionState.onMainComposed()
        onDispose { postSharedTransitionState.onMainDisposed() }
      }
    }

    val isDetailOpen by
      remember(navigator) { derivedStateOf { navigator.backStack.lastOrNull() !is Screen.Main } }
    val hasBottomSheetOverlay by
      remember(navigator) {
        derivedStateOf { navigator.backStack.lastOrNull().isBottomSheetOverlay() }
      }
    val isTopPrimaryDetail by
      remember(navigator) {
        derivedStateOf {
          val top = navigator.backStack.lastOrNull()
          (top is Screen.Reader && top.readerScreenArgs.fromScreen !is FromScreen.Search) ||
            top.isPrimarySettingsDetailRoute()
        }
      }
    val isReaderDetailOpen by
      remember(navigator) {
        derivedStateOf {
          navigator.backStack.lastOrNull { !it.isBottomSheetOverlay() } is Screen.Reader
        }
      }
    val floatingPaneEnabled = isFloatingPaneLayout.value
    val floatingDrawerEnabled = hasFloatingDrawerDeck.value
    val twoPaneActive = isTwoPane.value
    val isMainActive = !isDetailOpen || (twoPaneActive && isTopPrimaryDetail)

    LaunchedEffect(feedsViewModel) {
      navigator
        .result(SELECTED_GROUPS_KEY)
        .onEach { selectedGroupIds ->
          if (selectedGroupIds.isNotEmpty()) {
            feedsViewModel.dispatch(FeedsEvent.OnGroupsSelected(selectedGroupIds))
            navigator.consumeResult(SELECTED_GROUPS_KEY)
          }
        }
        .launchIn(this)

      feedsViewModel.state
        .mapNotNull { it.openGroupSelection }
        .onEach { selectedGroupIds ->
          navigator.navigate(Modals.GroupSelection(selectedGroupIds.toList()))
          feedsViewModel.dispatch(FeedsEvent.MarkOpenGroupSelectionDone)
        }
        .launchIn(this)
    }

    SideEffect(useDarkTheme, toggleLightStatusBar, toggleLightNavBar) {
      toggleLightStatusBar(!useDarkTheme)
      toggleLightNavBar(!useDarkTheme)
    }

    CompositionLocalProvider(
      LocalWindowSizeClass provides listPaneSizeClass.value,
      LocalPostSharedAnimatedVisibilityScope provides postSharedScope,
    ) {
      FloatingPaneContainer(
        enabled = floatingDrawerEnabled,
        outerPadding =
          if (twoPaneActive) foldableTwoPaneStartPadding() else foldableSinglePanePadding(),
        insetSides =
          if (twoPaneActive) {
            WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.Start
          } else {
            WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
          },
      ) {
        MainScreen(
          feedsViewModel = feedsViewModel,
          startTab = startTab,
          foldablePaneHostState = if (floatingPaneEnabled) foldablePaneHostState else null,
          isTwoPane = twoPaneActive,
          mainCommandBridge = mainCommandBridge,
          onLeaveDestination = {
            navigator.popUpTo(Screen.Main::class, inclusive = false)
            foldablePaneHostState.isAutoSelectedReader = false
            foldablePaneHostState.isAutoSelectedSettingsDetail = false
            foldablePaneHostState.lastAutoSelectedKey = null
          },
          onRootBack = { navigator.goBack() },
          homeContent = { openDrawer ->
            val viewModel = viewModel { homeViewModel() }

            LaunchedEffect(Unit) {
              viewModel.state
                .map { it.activeSource?.id }
                .distinctUntilChanged()
                .drop(1)
                .collect { activeSourceId ->
                  foldablePaneHostState.lastAutoSelectedKey = null
                  foldablePaneHostState.isAutoSelectedReader = false
                  val top = navigator.backStack.lastOrNull()
                  if (
                    top is Screen.Reader &&
                      !(activeSourceId == null &&
                        (top.readerScreenArgs.fromScreen == FromScreen.AudioPlayer ||
                          top.readerScreenArgs.fromScreen == FromScreen.UnreadWidget))
                  ) {
                    navigator.goBack()
                  }
                }
            }

            val homeState by viewModel.state.collectAsStateWithLifecycle()

            HomeScreen(
              viewModel = viewModel,
              feedsViewModel = feedsViewModel,
              triggerSync = triggerSync,
              openPost = { index, post -> openPost(index, post, FromScreen.Home) },
              openCurrentlyPlaying = openCurrentlyPlaying,
              onMenuClick = openDrawer,
              modifier = screenModifier,
              paneContext =
                HomePaneContext(
                  isFoldablePaneLayout = floatingDrawerEnabled,
                  isDrawerOpen = floatingDrawerEnabled && foldablePaneHostState.isDrawerOpen,
                  canAutoSelectFirstPost =
                    floatingPaneEnabled &&
                      foldablePaneHostState.selectedDestination == MainDestination.Home &&
                      !isDetailOpen,
                  shortcutsEnabled = isMainActive,
                  onPostsAvailabilityChange = foldablePaneHostState::updateHomePostsAvailability,
                  onAutoSelectFirstPost = { index, post ->
                    autoSelectPost(
                      index,
                      post,
                      FromScreen.Home,
                      "home:${homeState.activeSource?.id}:${homeState.postsType}:${homeState.postsSortOrder}",
                    )
                  },
                ),
              showNowPlaying = !(twoPaneActive && isReaderDetailOpen),
            )
          },
          searchContent = { goBack ->
            val viewModel = viewModel { searchViewModel() }

            LaunchedEffect(mainCommandBridge, viewModel) {
              mainCommandBridge.pendingSavedSearch.collect { request ->
                if (request != null) {
                  viewModel.dispatch(SearchEvent.ApplySavedSearch(request.savedSearch))
                  mainCommandBridge.consumePendingSavedSearch(request.token)
                }
              }
            }

            SearchScreen(
              searchViewModel = viewModel,
              goBack = goBack,
              openPost = { fromSearch, index, post -> openPost(index, post, fromSearch) },
              modifier = screenModifier,
              useMenuIcon = floatingDrawerEnabled,
              isDrawerOpen = floatingDrawerEnabled && foldablePaneHostState.isDrawerOpen,
              shortcutsEnabled = isMainActive,
              onSearchResultsEmpty = {
                val topReader = navigator.backStack.lastOrNull() as? Screen.Reader
                if (
                  topReader != null && topReader.readerScreenArgs.fromScreen is FromScreen.Search
                ) {
                  navigator.goBack()
                }
              },
            )
          },
          bookmarksContent = { goBack ->
            val viewModel = viewModel { bookmarksViewModel() }

            BookmarksScreen(
              bookmarksViewModel = viewModel,
              goBack = goBack,
              openPost = { index, post -> openPost(index, post, FromScreen.Bookmarks) },
              modifier = screenModifier,
              useMenuIcon = floatingDrawerEnabled,
              isDrawerOpen = floatingDrawerEnabled && foldablePaneHostState.isDrawerOpen,
              shortcutsEnabled = isMainActive,
              onBookmarksAvailabilityChange = foldablePaneHostState::updateBookmarksAvailability,
              canAutoSelectFirstPost =
                floatingPaneEnabled &&
                  foldablePaneHostState.selectedDestination == MainDestination.Bookmarks &&
                  !isDetailOpen,
              onAutoSelectFirstPost = { index, post ->
                autoSelectPost(index, post, FromScreen.Bookmarks, "bookmarks")
              },
            )
          },
          highlightsContent = { goBack ->
            val viewModel = viewModel { highlightsViewModel() }

            HighlightsScreen(
              highlightsViewModel = viewModel,
              goBack = goBack,
              openHighlightPost = openHighlightPost,
              modifier = screenModifier,
              useMenuIcon = floatingDrawerEnabled,
              isDrawerOpen = floatingDrawerEnabled && foldablePaneHostState.isDrawerOpen,
              onHighlightsAvailabilityChange = foldablePaneHostState::updateHighlightsAvailability,
              canAutoSelectFirstPost =
                floatingPaneEnabled &&
                  foldablePaneHostState.selectedDestination == MainDestination.Highlights &&
                  !isDetailOpen,
              onAutoSelectFirstPost = { index, post ->
                autoSelectPost(index, post, FromScreen.Highlights, "highlights")
              },
            )
          },
          downloadsContent = { goBack ->
            val viewModel = viewModel { downloadsViewModel() }

            DownloadsScreen(
              downloadsViewModel = viewModel,
              goBack = goBack,
              openPost = { index, post -> openPost(index, post, FromScreen.Downloads) },
              modifier = screenModifier,
              useMenuIcon = floatingDrawerEnabled,
              isDrawerOpen = floatingDrawerEnabled && foldablePaneHostState.isDrawerOpen,
              shortcutsEnabled = isMainActive,
              onDownloadsAvailabilityChange = foldablePaneHostState::updateDownloadsAvailability,
              canAutoSelectFirstPost =
                floatingPaneEnabled &&
                  foldablePaneHostState.selectedDestination == MainDestination.Downloads &&
                  !isDetailOpen,
              onAutoSelectFirstPost = { index, post ->
                autoSelectPost(index, post, FromScreen.Downloads, "downloads")
              },
            )
          },
          settingsContent = { goBack ->
            val viewModel = viewModel { settingsViewModel() }

            LaunchedEffect(Unit) {
              navigator
                .result(FRESH_RSS_LOGIN_SUCCESS_KEY)
                .filter { it }
                .onEach {
                  viewModel.dispatch(SettingsEvent.TriggerSync)
                  navigator.consumeResult(FRESH_RSS_LOGIN_SUCCESS_KEY)
                }
                .launchIn(this)
              navigator
                .result(MINIFLUX_LOGIN_SUCCESS_KEY)
                .filter { it }
                .onEach {
                  viewModel.dispatch(SettingsEvent.TriggerSync)
                  navigator.consumeResult(MINIFLUX_LOGIN_SUCCESS_KEY)
                }
                .launchIn(this)
              navigator
                .result(BAZQUX_LOGIN_SUCCESS_KEY)
                .filter { it }
                .onEach {
                  viewModel.dispatch(SettingsEvent.TriggerSync)
                  navigator.consumeResult(BAZQUX_LOGIN_SUCCESS_KEY)
                }
                .launchIn(this)
              navigator
                .result(NEXTCLOUD_NEWS_LOGIN_SUCCESS_KEY)
                .filter { it }
                .onEach {
                  viewModel.dispatch(SettingsEvent.TriggerSync)
                  navigator.consumeResult(NEXTCLOUD_NEWS_LOGIN_SUCCESS_KEY)
                }
                .launchIn(this)
            }

            val selectedSection =
              navigator.backStack.lastOrNull { !it.isBottomSheetOverlay() }.toSettingsSection()
            val openSettingsSection = { route: Screen ->
              foldablePaneHostState.isAutoSelectedSettingsDetail = false
              navigator.navigate(route)
            }

            SettingsScreen(
              viewModel = viewModel,
              goBack = goBack,
              openAppearanceSettings = { openSettingsSection(Screen.SettingsAppearance) },
              openBehaviorSettings = { openSettingsSection(Screen.SettingsBehavior) },
              openServicesSettings = { openSettingsSection(Screen.SettingsServices) },
              openDataSettings = { openSettingsSection(Screen.SettingsData) },
              openAppInfoSettings = { openSettingsSection(Screen.SettingsAppInfo) },
              openDebugSettings = { openSettingsSection(Screen.SettingsDebug) },
              openPaywall = { navigator.navigate(Screen.Paywall) },
              modifier = screenModifier,
              useMenuIcon = floatingDrawerEnabled,
              isDrawerOpen = floatingDrawerEnabled && foldablePaneHostState.isDrawerOpen,
              selectedSection = selectedSection,
              isTwoPane = twoPaneActive,
              canAutoSelectInitialSection =
                floatingPaneEnabled &&
                  twoPaneActive &&
                  foldablePaneHostState.selectedDestination == MainDestination.Settings &&
                  !isDetailOpen,
              onAutoSelectInitialSection = {
                if (
                  foldablePaneHostState.selectedDestination == MainDestination.Settings &&
                    navigator.backStack.lastOrNull() is Screen.Main
                ) {
                  foldablePaneHostState.isAutoSelectedSettingsDetail = true
                  navigator.navigate(Screen.SettingsAppearance)
                }
              },
            )
          },
          discoveryContent = { goBack ->
            val viewModel = viewModel { discoveryViewModel() }

            DiscoveryScreen(
              viewModel = viewModel,
              showDoneButton = false,
              openPaywall = { navigator.navigate(Screen.Paywall) },
              goBack = goBack,
              modifier = screenModifier,
              useMenuIcon = floatingDrawerEnabled,
              isDrawerOpen = floatingDrawerEnabled && foldablePaneHostState.isDrawerOpen,
            )
          },
          insightsContent = { goBack ->
            val viewModel = viewModel { statisticsViewModel() }

            StatisticsScreen(
              viewModel = viewModel,
              goBack = goBack,
              modifier = screenModifier,
              useMenuIcon = floatingDrawerEnabled,
              isDrawerOpen = floatingDrawerEnabled && foldablePaneHostState.isDrawerOpen,
            )
          },
          openFeedInfoSheet = { feedId -> navigator.navigate(Modals.FeedInfo(feedId)) },
          openFeedHealth = { navigator.navigate(Screen.FeedHealth) },
          openGroupSelectionSheet = { feedsViewModel.dispatch(FeedsEvent.OnAddToGroupClicked) },
          openAddFeedScreen = { navigator.navigate(Screen.AddFeed) },
          openPaywall = { navigator.navigate(Screen.Paywall) },
          canHandleBack = isMainActive,
          canResetActiveSourceOnBack = !isDetailOpen,
          isModalOpen = hasBottomSheetOverlay,
          isSideNavigationExpanded = isSideNavigationExpanded.value,
          setSideNavigationExpanded = { isSideNavigationExpanded.value = it },
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
internal fun EntryProviderScope<NavKey>.readerScreen(
  readerViewModel: (SavedStateHandle) -> ReaderViewModel,
  readerPageViewModel: (ResolvedPost) -> ReaderPageViewModel,
  navigator: AppNavigator,
  openCurrentlyPlaying: () -> Unit,
  toggleLightStatusBar: (isLightStatusBar: Boolean) -> Unit,
  toggleLightNavBar: (isLightNavBar: Boolean) -> Unit,
  modifier: Modifier = Modifier,
  isReaderPaneExpanded: MutableState<Boolean>,
  readerPaneSizeClass: State<WindowSizeClass>,
  postSharedTransitionsEnabled: State<Boolean>,
  postSharedTransitionState: PostSharedTransitionState,
  isTwoPane: State<Boolean>,
  isFoldablePaneLayout: State<Boolean>,
  foldablePaneHostState: FoldablePaneHostState,
  readerInitialAppearance: State<ReaderInitialAppearance>,
  washDimState: ContentWashDimState? = null,
) {
  val readerMetadata =
    ListDetailSceneStrategy.detailPane() +
      metadata {
        put(NavDisplay.TransitionKey) { twineWashTransitionSpec(washDimState) }
        put(NavDisplay.PopTransitionKey) { twineWashPopTransitionSpec(washDimState) }
        put(NavDisplay.PredictivePopTransitionKey) {
          twineWashPredictivePopTransitionSpec(washDimState)
        }
      }

  entry<Screen.Reader>(metadata = readerMetadata) { route ->
    DisposableEffect(postSharedTransitionState) {
      postSharedTransitionState.onReaderComposed()
      onDispose { postSharedTransitionState.onReaderDisposed() }
    }
    val viewModel = viewModel {
      readerViewModel(SavedStateHandle(mapOf("readerScreenArgs" to route.readerScreenArgs)))
    }
    val postSharedScope =
      if (postSharedTransitionsEnabled.value) LocalNavAnimatedContentScopeOrNull.current else null
    val initialPost =
      remember(route.readerScreenArgs.postId) {
        postSharedTransitionState.initialPostFor(route.readerScreenArgs.postId)
      }

    val isSplitCapableWindow =
      LocalRootWindowSizeClass.current.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND
      )
    val floatingPaneEnabled = isFoldablePaneLayout.value
    val twoPaneActive = isTwoPane.value
    val isTopReader by
      remember(navigator) { derivedStateOf { navigator.backStack.lastOrNull() is Screen.Reader } }

    CompositionLocalProvider(
      LocalWindowSizeClass provides readerPaneSizeClass.value,
      LocalPostSharedAnimatedVisibilityScope provides postSharedScope,
    ) {
      FloatingPaneContainer(
        enabled = floatingPaneEnabled,
        outerPadding =
          if (twoPaneActive) foldableTwoPaneEndPadding() else foldableSinglePanePadding(),
        insetSides =
          if (twoPaneActive) {
            WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.End
          } else {
            WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
          },
        backgroundColor = Color.Transparent,
      ) {
        ReaderScreen(
          viewModel = viewModel,
          pageViewModelFactory = { post -> viewModel(key = post.id) { readerPageViewModel(post) } },
          onBack = {
            if (isReaderPaneExpanded.value) {
              isReaderPaneExpanded.value = false
            } else {
              navigator.goBack()
            }
          },
          onClose = {
            isReaderPaneExpanded.value = false
            navigator.goBack()
          },
          openPaywall = { navigator.navigate(Screen.Paywall) },
          openCurrentlyPlaying = openCurrentlyPlaying,
          onImageClick = { event ->
            postSharedTransitionState.onImageViewerOpened(event.sharedElementKey)
            navigator.navigate(
              Screen.ImageViewer(
                imageUrl = event.imageUrl,
                sharedElementKey = event.sharedElementKey,
                memoryCacheKey = event.memoryCacheKey,
                sourceCornerRadiusDp = event.sourceCornerRadiusDp,
                sourceAspectRatio = event.sourceAspectRatio,
              )
            )
          },
          toggleLightStatusBar = toggleLightStatusBar,
          toggleLightNavBar = toggleLightNavBar,
          modifier = modifier,
          navIcon =
            resolveReaderNavIcon(
              isSplitCapableWindow = isSplitCapableWindow,
              twoPaneActive = twoPaneActive,
              isReaderPaneExpanded = isReaderPaneExpanded.value,
              fromScreen = route.readerScreenArgs.fromScreen,
              hasSettingsDetailParent = navigator.backStack.any { it.isSettingsDetailRoute() },
            ),
          isReaderPaneExpanded = isReaderPaneExpanded.value,
          toggleReaderPaneExpanded =
            if (isSplitCapableWindow && (twoPaneActive || isReaderPaneExpanded.value)) {
              { isReaderPaneExpanded.value = !isReaderPaneExpanded.value }
            } else {
              null
            },
          initialPost = initialPost,
          initialAppearance = readerInitialAppearance.value,
          isTwoPane = twoPaneActive,
          isAutoSelected = route.readerScreenArgs.isAutoSelected,
          promoteAutoSelectedTick = foldablePaneHostState.promoteAutoSelectedReaderTick,
          onUserInteract = { foldablePaneHostState.isAutoSelectedReader = false },
          shortcutsEnabled = isTopReader,
        )
      }
    }
  }
}

internal var nextBlockedWordsLaunchToken = 0L

@Composable
internal fun DetailFloatingPane(
  enabled: Boolean,
  isTwoPane: Boolean,
  detailPaneSizeClass: WindowSizeClass,
  content: @Composable () -> Unit,
) {
  CompositionLocalProvider(LocalWindowSizeClass provides detailPaneSizeClass) {
    FloatingPaneContainer(
      enabled = enabled,
      outerPadding = if (isTwoPane) foldableTwoPaneEndPadding() else foldableSinglePanePadding(),
      insetSides =
        if (isTwoPane) {
          WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.End
        } else {
          WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
        },
      content = content,
    )
  }
}

@Composable
private fun ReaderPanePlaceholder(isFloatingPaneLayout: Boolean, modifier: Modifier = Modifier) {
  FloatingPaneContainer(
    modifier = modifier,
    enabled = isFloatingPaneLayout,
    outerPadding = foldableTwoPaneEndPadding(),
    insetSides = WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.End,
  ) {
    val colorScheme = AppTheme.colorScheme
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Text(
        text = stringResource(Res.string.readerPanePlaceholder),
        style = MaterialTheme.typography.labelLarge,
        color = colorScheme.onSurfaceVariant,
      )
    }
  }
}
