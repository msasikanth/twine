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
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import dev.sasikanth.rss.reader.accountselection.AccountSelectionViewModel
import dev.sasikanth.rss.reader.accountselection.ui.AccountSelectionScreen
import dev.sasikanth.rss.reader.addfeed.AddFeedViewModel
import dev.sasikanth.rss.reader.addfeed.ui.AddFeedScreen
import dev.sasikanth.rss.reader.bazqux.BazQuxLoginViewModel
import dev.sasikanth.rss.reader.bazqux.ui.BAZQUX_LOGIN_SUCCESS_KEY
import dev.sasikanth.rss.reader.bazqux.ui.BazQuxLoginScreen
import dev.sasikanth.rss.reader.blockedwords.BlockedWordsScreen
import dev.sasikanth.rss.reader.blockedwords.BlockedWordsViewModel
import dev.sasikanth.rss.reader.bookmarks.BookmarksViewModel
import dev.sasikanth.rss.reader.bookmarks.ui.BookmarksScreen
import dev.sasikanth.rss.reader.commands.MainCommandBridge
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.debug.DebugSettingsViewModel
import dev.sasikanth.rss.reader.debug.ui.DebugSettingsScreen
import dev.sasikanth.rss.reader.discovery.DiscoveryViewModel
import dev.sasikanth.rss.reader.discovery.ui.DiscoveryScreen
import dev.sasikanth.rss.reader.downloads.DownloadsViewModel
import dev.sasikanth.rss.reader.downloads.ui.DownloadsScreen
import dev.sasikanth.rss.reader.feed.FeedViewModel
import dev.sasikanth.rss.reader.feed.ui.FeedInfoBottomSheet
import dev.sasikanth.rss.reader.feedhealth.FeedHealthViewModel
import dev.sasikanth.rss.reader.feedhealth.ui.FeedHealthScreen
import dev.sasikanth.rss.reader.feeds.FeedsEvent
import dev.sasikanth.rss.reader.feeds.FeedsViewModel
import dev.sasikanth.rss.reader.freshrss.FreshRssLoginViewModel
import dev.sasikanth.rss.reader.freshrss.ui.FRESH_RSS_LOGIN_SUCCESS_KEY
import dev.sasikanth.rss.reader.freshrss.ui.FreshRssLoginScreen
import dev.sasikanth.rss.reader.groupselection.GroupSelectionViewModel
import dev.sasikanth.rss.reader.groupselection.ui.GroupSelectionSheet
import dev.sasikanth.rss.reader.groupselection.ui.SELECTED_GROUPS_KEY
import dev.sasikanth.rss.reader.highlights.HighlightsViewModel
import dev.sasikanth.rss.reader.highlights.ui.HighlightsScreen
import dev.sasikanth.rss.reader.home.HomeViewModel
import dev.sasikanth.rss.reader.home.ui.HomeScreen
import dev.sasikanth.rss.reader.main.ui.MainDestination
import dev.sasikanth.rss.reader.main.ui.MainScreen
import dev.sasikanth.rss.reader.miniflux.MinifluxLoginViewModel
import dev.sasikanth.rss.reader.miniflux.ui.MINIFLUX_LOGIN_SUCCESS_KEY
import dev.sasikanth.rss.reader.miniflux.ui.MinifluxLoginScreen
import dev.sasikanth.rss.reader.nextcloudnews.NextcloudNewsLoginViewModel
import dev.sasikanth.rss.reader.nextcloudnews.ui.NEXTCLOUD_NEWS_LOGIN_SUCCESS_KEY
import dev.sasikanth.rss.reader.nextcloudnews.ui.NextcloudNewsLoginScreen
import dev.sasikanth.rss.reader.onboarding.OnboardingPlansViewModel
import dev.sasikanth.rss.reader.onboarding.OnboardingViewModel
import dev.sasikanth.rss.reader.onboarding.ui.OnboardingPlansScreen
import dev.sasikanth.rss.reader.onboarding.ui.OnboardingScreen
import dev.sasikanth.rss.reader.opmlimport.OpmlImportViewModel
import dev.sasikanth.rss.reader.opmlimport.ui.OpmlImportScreen
import dev.sasikanth.rss.reader.placeholder.PlaceholderScreen
import dev.sasikanth.rss.reader.placeholder.PlaceholderViewModel
import dev.sasikanth.rss.reader.premium.PremiumPaywallScreen
import dev.sasikanth.rss.reader.premium.PremiumPaywallViewModel
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen
import dev.sasikanth.rss.reader.reader.ReaderViewModel
import dev.sasikanth.rss.reader.reader.page.ReaderPageViewModel
import dev.sasikanth.rss.reader.reader.ui.ImageViewerScreen
import dev.sasikanth.rss.reader.reader.ui.ReaderScreen
import dev.sasikanth.rss.reader.search.SearchEvent
import dev.sasikanth.rss.reader.search.SearchViewModel
import dev.sasikanth.rss.reader.search.ui.SearchScreen
import dev.sasikanth.rss.reader.settings.SettingsEvent
import dev.sasikanth.rss.reader.settings.SettingsViewModel
import dev.sasikanth.rss.reader.settings.ui.SettingsAppInfoScreen
import dev.sasikanth.rss.reader.settings.ui.SettingsAppearanceScreen
import dev.sasikanth.rss.reader.settings.ui.SettingsBehaviorScreen
import dev.sasikanth.rss.reader.settings.ui.SettingsDataScreen
import dev.sasikanth.rss.reader.settings.ui.SettingsScreen
import dev.sasikanth.rss.reader.settings.ui.SettingsServicesScreen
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
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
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

fun EntryProviderScope<NavKey>.placeholderScreen(
  modifier: Modifier = Modifier,
  placeholderViewModel: () -> PlaceholderViewModel,
  navigator: AppNavigator,
) {
  entry<Screen.Placeholder> {
    val viewModel = viewModel { placeholderViewModel() }
    PlaceholderScreen(
      modifier = modifier,
      viewModel = viewModel,
      navigateHome = { navigator.navigateToMain() },
      navigateOnboarding = { navigator.navigateToOnboarding() },
    )
  }
}

fun EntryProviderScope<NavKey>.onboardingScreen(
  onboardingViewModel: () -> OnboardingViewModel,
  navigator: AppNavigator,
  modifier: Modifier = Modifier,
) {
  entry<Screen.Onboarding> {
    val viewModel = viewModel { onboardingViewModel() }
    OnboardingScreen(
      modifier = modifier,
      viewModel = viewModel,
      onNavigateToPlans = { navigator.navigate(Screen.OnboardingPlans) },
      onNavigateToAccountSelection = { navigator.navigate(Screen.AccountSelection) },
    )
  }
}

fun EntryProviderScope<NavKey>.onboardingPlansScreen(
  onboardingPlansViewModel: () -> OnboardingPlansViewModel,
  navigator: AppNavigator,
  modifier: Modifier = Modifier,
) {
  entry<Screen.OnboardingPlans> {
    val viewModel = viewModel { onboardingPlansViewModel() }
    OnboardingPlansScreen(
      modifier = modifier,
      viewModel = viewModel,
      onContinueFree = { navigator.navigate(Screen.AccountSelection) },
      onExplorePro = { navigator.navigate(Screen.Paywall) },
      onSubscribedContinue = {
        navigator.goBack()
        navigator.navigate(Screen.AccountSelection)
      },
      goBack = { navigator.goBack() },
    )
  }
}

fun EntryProviderScope<NavKey>.accountSelectionScreen(
  accountSelectionViewModel: () -> AccountSelectionViewModel,
  navigator: AppNavigator,
  modifier: Modifier = Modifier,
) {
  entry<Screen.AccountSelection> {
    val viewModel = viewModel { accountSelectionViewModel() }

    AccountSelectionScreen(
      modifier = modifier,
      viewModel = viewModel,
      onNavigateToHome = { navigator.navigateToMain(triggerSync = true) },
      onNavigateToDiscovery = { navigator.navigate(Screen.Discovery(isFromOnboarding = true)) },
      openPaywall = { navigator.navigate(Screen.Paywall) },
      openFreshRssLogin = { navigator.navigate(Screen.FreshRssLogin) },
      openMinifluxLogin = { navigator.navigate(Screen.MinifluxLogin) },
      openBazQuxLogin = { navigator.navigate(Screen.BazQuxLogin) },
      openNextcloudNewsLogin = { navigator.navigate(Screen.NextcloudNewsLogin) },
      goBack = { navigator.goBack() },
    )
  }
}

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
              onMenuClicked = openDrawer,
              modifier = screenModifier,
              isFoldablePaneLayout = floatingDrawerEnabled,
              isDrawerOpen = floatingDrawerEnabled && foldablePaneHostState.isDrawerOpen,
              onPostsAvailabilityChanged = foldablePaneHostState::updateHomePostsAvailability,
              canAutoSelectFirstPost =
                floatingPaneEnabled &&
                  foldablePaneHostState.selectedDestination == MainDestination.Home &&
                  !isDetailOpen,
              onAutoSelectFirstPost = { index, post ->
                autoSelectPost(
                  index,
                  post,
                  FromScreen.Home,
                  "home:${homeState.activeSource?.id}:${homeState.postsType}:${homeState.postsSortOrder}",
                )
              },
              showNowPlaying = !(twoPaneActive && isReaderDetailOpen),
              shortcutsEnabled = isMainActive,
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
              onBookmarksAvailabilityChanged = foldablePaneHostState::updateBookmarksAvailability,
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
              onHighlightsAvailabilityChanged = foldablePaneHostState::updateHighlightsAvailability,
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
              onDownloadsAvailabilityChanged = foldablePaneHostState::updateDownloadsAvailability,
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
fun EntryProviderScope<NavKey>.settingsAppearanceScreen(
  settingsViewModel: () -> SettingsViewModel,
  navigator: AppNavigator,
  isFoldablePaneLayout: State<Boolean>,
  isTwoPane: State<Boolean>,
  detailPaneSizeClass: State<WindowSizeClass>,
  modifier: Modifier = Modifier,
) {
  entry<Screen.SettingsAppearance>(metadata = ListDetailSceneStrategy.detailPane()) {
    val viewModel = viewModel { settingsViewModel() }
    val twoPaneActive = isTwoPane.value
    DetailFloatingPane(
      enabled = isFoldablePaneLayout.value,
      isTwoPane = twoPaneActive,
      detailPaneSizeClass = detailPaneSizeClass.value,
    ) {
      SettingsAppearanceScreen(
        modifier = modifier,
        viewModel = viewModel,
        goBack = { navigator.goBack() },
        openPaywall = { navigator.navigate(Screen.Paywall) },
        showNavigationIcon = !twoPaneActive,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
fun EntryProviderScope<NavKey>.settingsBehaviorScreen(
  settingsViewModel: () -> SettingsViewModel,
  navigator: AppNavigator,
  isFoldablePaneLayout: State<Boolean>,
  isTwoPane: State<Boolean>,
  detailPaneSizeClass: State<WindowSizeClass>,
  modifier: Modifier = Modifier,
) {
  entry<Screen.SettingsBehavior>(metadata = ListDetailSceneStrategy.detailPane()) {
    val viewModel = viewModel { settingsViewModel() }
    val twoPaneActive = isTwoPane.value
    DetailFloatingPane(
      enabled = isFoldablePaneLayout.value,
      isTwoPane = twoPaneActive,
      detailPaneSizeClass = detailPaneSizeClass.value,
    ) {
      SettingsBehaviorScreen(
        modifier = modifier,
        viewModel = viewModel,
        goBack = { navigator.goBack() },
        openBlockedWords = { navigator.navigate(Screen.BlockedWords()) },
        showNavigationIcon = !twoPaneActive,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
fun EntryProviderScope<NavKey>.settingsServicesScreen(
  settingsViewModel: () -> SettingsViewModel,
  navigator: AppNavigator,
  isFoldablePaneLayout: State<Boolean>,
  isTwoPane: State<Boolean>,
  detailPaneSizeClass: State<WindowSizeClass>,
  modifier: Modifier = Modifier,
) {
  entry<Screen.SettingsServices>(metadata = ListDetailSceneStrategy.detailPane()) {
    val viewModel = viewModel { settingsViewModel() }
    val twoPaneActive = isTwoPane.value
    DetailFloatingPane(
      enabled = isFoldablePaneLayout.value,
      isTwoPane = twoPaneActive,
      detailPaneSizeClass = detailPaneSizeClass.value,
    ) {
      SettingsServicesScreen(
        modifier = modifier,
        viewModel = viewModel,
        goBack = { navigator.goBack() },
        openPaywall = { navigator.navigate(Screen.Paywall) },
        openFreshRssLogin = { navigator.navigate(Screen.FreshRssLogin) },
        openMinifluxLogin = { navigator.navigate(Screen.MinifluxLogin) },
        openBazQuxLogin = { navigator.navigate(Screen.BazQuxLogin) },
        openNextcloudNewsLogin = { navigator.navigate(Screen.NextcloudNewsLogin) },
        showNavigationIcon = !twoPaneActive,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
fun EntryProviderScope<NavKey>.settingsDataScreen(
  settingsViewModel: () -> SettingsViewModel,
  navigator: AppNavigator,
  isFoldablePaneLayout: State<Boolean>,
  isTwoPane: State<Boolean>,
  detailPaneSizeClass: State<WindowSizeClass>,
  modifier: Modifier = Modifier,
) {
  entry<Screen.SettingsData>(metadata = ListDetailSceneStrategy.detailPane()) {
    val viewModel = viewModel { settingsViewModel() }
    val twoPaneActive = isTwoPane.value
    DetailFloatingPane(
      enabled = isFoldablePaneLayout.value,
      isTwoPane = twoPaneActive,
      detailPaneSizeClass = detailPaneSizeClass.value,
    ) {
      SettingsDataScreen(
        modifier = modifier,
        viewModel = viewModel,
        goBack = { navigator.goBack() },
        openPaywall = { navigator.navigate(Screen.Paywall) },
        openDownloads = { navigator.navigate(Screen.Downloads) },
        showNavigationIcon = !twoPaneActive,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
fun EntryProviderScope<NavKey>.settingsAppInfoScreen(
  settingsViewModel: () -> SettingsViewModel,
  openChangelog: () -> Unit,
  navigator: AppNavigator,
  isFoldablePaneLayout: State<Boolean>,
  isTwoPane: State<Boolean>,
  detailPaneSizeClass: State<WindowSizeClass>,
  modifier: Modifier = Modifier,
) {
  entry<Screen.SettingsAppInfo>(metadata = ListDetailSceneStrategy.detailPane()) {
    val viewModel = viewModel { settingsViewModel() }
    val twoPaneActive = isTwoPane.value
    DetailFloatingPane(
      enabled = isFoldablePaneLayout.value,
      isTwoPane = twoPaneActive,
      detailPaneSizeClass = detailPaneSizeClass.value,
    ) {
      SettingsAppInfoScreen(
        modifier = modifier,
        viewModel = viewModel,
        goBack = { navigator.goBack() },
        openChangelog = openChangelog,
        showNavigationIcon = !twoPaneActive,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
fun EntryProviderScope<NavKey>.settingsDebugScreen(
  debugSettingsViewModel: () -> DebugSettingsViewModel,
  openChangelog: () -> Unit,
  navigator: AppNavigator,
  isFoldablePaneLayout: State<Boolean>,
  isTwoPane: State<Boolean>,
  detailPaneSizeClass: State<WindowSizeClass>,
  modifier: Modifier = Modifier,
) {
  entry<Screen.SettingsDebug>(metadata = ListDetailSceneStrategy.detailPane()) {
    val viewModel = viewModel { debugSettingsViewModel() }
    val twoPaneActive = isTwoPane.value
    DetailFloatingPane(
      enabled = isFoldablePaneLayout.value,
      isTwoPane = twoPaneActive,
      detailPaneSizeClass = detailPaneSizeClass.value,
    ) {
      DebugSettingsScreen(
        modifier = modifier,
        viewModel = viewModel,
        goBack = { navigator.goBack() },
        openPaywall = { navigator.navigate(Screen.Paywall) },
        openChangelog = openChangelog,
        navigateToOnboarding = { navigator.navigateToOnboarding() },
        showNavigationIcon = !twoPaneActive,
      )
    }
  }
}

fun EntryProviderScope<NavKey>.freshRssLoginScreen(
  freshRssLoginViewModel: () -> FreshRssLoginViewModel,
  navigator: AppNavigator,
  modifier: Modifier = Modifier,
) {
  entry<Screen.FreshRssLogin> {
    val viewModel = viewModel { freshRssLoginViewModel() }
    FreshRssLoginScreen(
      modifier = modifier,
      viewModel = viewModel,
      onLoginSuccess = {
        navigator.setResult(FRESH_RSS_LOGIN_SUCCESS_KEY, true)
        navigator.goBack()
      },
      goBack = { navigator.goBack() },
    )
  }
}

fun EntryProviderScope<NavKey>.minifluxLoginScreen(
  minifluxLoginViewModel: () -> MinifluxLoginViewModel,
  navigator: AppNavigator,
  modifier: Modifier = Modifier,
) {
  entry<Screen.MinifluxLogin> {
    val viewModel = viewModel { minifluxLoginViewModel() }
    MinifluxLoginScreen(
      modifier = modifier,
      viewModel = viewModel,
      onLoginSuccess = {
        navigator.setResult(MINIFLUX_LOGIN_SUCCESS_KEY, true)
        navigator.goBack()
      },
      goBack = { navigator.goBack() },
    )
  }
}

fun EntryProviderScope<NavKey>.bazQuxLoginScreen(
  bazQuxLoginViewModel: () -> BazQuxLoginViewModel,
  navigator: AppNavigator,
  modifier: Modifier = Modifier,
) {
  entry<Screen.BazQuxLogin> {
    val viewModel = viewModel { bazQuxLoginViewModel() }
    BazQuxLoginScreen(
      modifier = modifier,
      viewModel = viewModel,
      onLoginSuccess = {
        navigator.setResult(BAZQUX_LOGIN_SUCCESS_KEY, true)
        navigator.goBack()
      },
      goBack = { navigator.goBack() },
    )
  }
}

fun EntryProviderScope<NavKey>.nextcloudNewsLoginScreen(
  nextcloudNewsLoginViewModel: () -> NextcloudNewsLoginViewModel,
  navigator: AppNavigator,
  modifier: Modifier = Modifier,
) {
  entry<Screen.NextcloudNewsLogin> {
    val viewModel = viewModel { nextcloudNewsLoginViewModel() }
    NextcloudNewsLoginScreen(
      modifier = modifier,
      viewModel = viewModel,
      onLoginSuccess = {
        navigator.setResult(NEXTCLOUD_NEWS_LOGIN_SUCCESS_KEY, true)
        navigator.goBack()
      },
      goBack = { navigator.goBack() },
    )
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
          onUserInteracted = { foldablePaneHostState.isAutoSelectedReader = false },
          shortcutsEnabled = isTopReader,
        )
      }
    }
  }
}

fun EntryProviderScope<NavKey>.addFeedScreen(
  addFeedViewModel: () -> AddFeedViewModel,
  navigator: AppNavigator,
) {
  entry<Screen.AddFeed>(metadata = BottomSheetSceneStrategy.bottomSheet()) {
    val viewModel = viewModel { addFeedViewModel() }

    AddFeedScreen(viewModel = viewModel, dismiss = { navigator.goBack() })
  }
}

fun EntryProviderScope<NavKey>.discoveryScreen(
  discoveryViewModel: () -> DiscoveryViewModel,
  navigator: AppNavigator,
  screenModifier: Modifier = Modifier,
) {
  entry<Screen.Discovery> { discoveryRoute ->
    val viewModel = viewModel { discoveryViewModel() }
    val isFromOnboarding = discoveryRoute.isFromOnboarding

    DiscoveryScreen(
      viewModel = viewModel,
      showDoneButton = isFromOnboarding,
      onDone = {
        if (isFromOnboarding) {
          viewModel.completeOnboarding()
          navigator.navigateToMain()
        } else {
          navigator.goBack()
        }
      },
      onImportOpml = { navigator.navigate(Screen.OpmlImport) },
      openPaywall = { navigator.navigate(Screen.Paywall) },
      goBack = { navigator.goBack() },
      modifier = screenModifier,
    )
  }
}

fun EntryProviderScope<NavKey>.opmlImportScreen(
  opmlImportViewModel: () -> OpmlImportViewModel,
  navigator: AppNavigator,
  modifier: Modifier = Modifier,
) {
  entry<Screen.OpmlImport> {
    val viewModel = viewModel { opmlImportViewModel() }

    OpmlImportScreen(
      modifier = modifier,
      viewModel = viewModel,
      goBack = { navigator.goBack() },
      onImportComplete = { navigator.navigateToMain() },
      openPaywall = { navigator.navigate(Screen.Paywall) },
    )
  }
}

fun EntryProviderScope<NavKey>.feedHealthScreen(
  feedHealthViewModel: () -> FeedHealthViewModel,
  navigator: AppNavigator,
  modifier: Modifier = Modifier,
) {
  entry<Screen.FeedHealth> {
    val viewModel = viewModel { feedHealthViewModel() }

    FeedHealthScreen(
      viewModel = viewModel,
      openFeedInfoSheet = { feedId -> navigator.navigate(Modals.FeedInfo(feedId)) },
      goBack = { navigator.goBack() },
      modifier = modifier,
    )
  }
}

private var nextBlockedWordsLaunchToken = 0L

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
fun EntryProviderScope<NavKey>.blockedWordsScreen(
  modifier: Modifier = Modifier,
  blockedWordsViewModel: () -> BlockedWordsViewModel,
  navigator: AppNavigator,
  isFoldablePaneLayout: State<Boolean>,
  isTwoPane: State<Boolean>,
  detailPaneSizeClass: State<WindowSizeClass>,
) {
  entry<Screen.BlockedWords>(metadata = ListDetailSceneStrategy.detailPane()) { route ->
    val viewModel = viewModel { blockedWordsViewModel() }
    val hasListPaneParent =
      navigator.backStack
        .dropLastWhile { it is Screen.BlockedWords || it.isBottomSheetOverlay() }
        .lastOrNull()
        ?.let { it is Screen.Main || it is Screen.Reader || it.isSettingsDetailRoute() } == true
    val effectiveTwoPane = isTwoPane.value && hasListPaneParent
    DetailFloatingPane(
      enabled = isFoldablePaneLayout.value,
      isTwoPane = effectiveTwoPane,
      detailPaneSizeClass =
        if (effectiveTwoPane) detailPaneSizeClass.value else LocalRootWindowSizeClass.current,
    ) {
      BlockedWordsScreen(
        modifier = modifier,
        viewModel = viewModel,
        goBack = { navigator.goBack() },
        preselectedFeedId = route.preselectedFeedId,
        openAddSheet = route.openAddSheet,
        launchToken = route.launchToken,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
internal fun EntryProviderScope<NavKey>.downloadsScreen(
  modifier: Modifier = Modifier,
  downloadsViewModel: () -> DownloadsViewModel,
  openPost: (Int, ResolvedPost, FromScreen) -> Unit,
  navigator: AppNavigator,
  isFoldablePaneLayout: State<Boolean>,
  isTwoPane: State<Boolean>,
  detailPaneSizeClass: State<WindowSizeClass>,
) {
  entry<Screen.Downloads>(metadata = ListDetailSceneStrategy.detailPane()) {
    val viewModel = viewModel { downloadsViewModel() }
    DetailFloatingPane(
      enabled = isFoldablePaneLayout.value,
      isTwoPane = isTwoPane.value,
      detailPaneSizeClass = detailPaneSizeClass.value,
    ) {
      DownloadsScreen(
        downloadsViewModel = viewModel,
        goBack = { navigator.goBack() },
        openPost = { index, post -> openPost(index, post, FromScreen.Downloads) },
        modifier = modifier,
      )
    }
  }
}

fun EntryProviderScope<NavKey>.paywallScreen(
  modifier: Modifier = Modifier,
  premiumPaywallViewModel: () -> PremiumPaywallViewModel,
  navigator: AppNavigator,
) {
  entry<Screen.Paywall> {
    val viewModel = viewModel { premiumPaywallViewModel() }
    val hasPremium by viewModel.hasPremium.collectAsStateWithLifecycle()
    val packages by viewModel.packages.collectAsStateWithLifecycle()
    val inProgress by viewModel.inProgress.collectAsStateWithLifecycle()

    LaunchedEffect(hasPremium) {
      if (hasPremium) {
        delay(1000.milliseconds)
        navigator.goBack()
      }
    }

    PremiumPaywallScreen(
      modifier = modifier,
      packages = packages,
      inProgress = inProgress,
      hasPremium = hasPremium,
      onPurchase = viewModel::purchasePackage,
      onRestore = viewModel::restorePurchases,
      goBack = { navigator.goBack() },
    )
  }
}

fun EntryProviderScope<NavKey>.imageViewerScreen(
  navigator: AppNavigator,
  toggleLightStatusBar: (isLightStatusBar: Boolean) -> Unit,
  toggleLightNavBar: (isLightNavBar: Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  entry<Screen.ImageViewer>(
    metadata =
      metadata {
        put(NavDisplay.TransitionKey) {
          fadeIn(animationSpec = tween(durationMillis = 360)) togetherWith
            ExitTransition.KeepUntilTransitionsFinished
        }
        put(NavDisplay.PopTransitionKey) {
          EnterTransition.None togetherWith fadeOut(animationSpec = tween(durationMillis = 280))
        }
        put(NavDisplay.PredictivePopTransitionKey) {
          EnterTransition.None togetherWith fadeOut(animationSpec = tween(durationMillis = 280))
        }
      }
  ) { imageViewerRoute ->
    ImageViewerScreen(
      modifier = modifier,
      imageUrl = imageViewerRoute.imageUrl,
      sharedElementKey = imageViewerRoute.sharedElementKey,
      memoryCacheKey = imageViewerRoute.memoryCacheKey,
      sourceCornerRadiusDp = imageViewerRoute.sourceCornerRadiusDp,
      sourceAspectRatio = imageViewerRoute.sourceAspectRatio,
      onBack = { navigator.goBack() },
      toggleLightStatusBar = toggleLightStatusBar,
      toggleLightNavBar = toggleLightNavBar,
    )
  }
}

fun EntryProviderScope<NavKey>.feedInfoDialog(
  feedViewModel: (SavedStateHandle) -> FeedViewModel,
  navigator: AppNavigator,
) {
  entry<Modals.FeedInfo>(metadata = BottomSheetSceneStrategy.bottomSheet()) { modalRoute ->
    val viewModel = viewModel {
      feedViewModel(SavedStateHandle(mapOf("feedId" to modalRoute.feedId)))
    }
    val isFromFeedHealth =
      navigator.backStack.lastOrNull { !it.isBottomSheetOverlay() } is Screen.FeedHealth
    FeedInfoBottomSheet(
      feedViewModel = viewModel,
      dismiss = { navigator.goBack() },
      openFeedHealth =
        if (!isFromFeedHealth) {
          {
            navigator.goBack()
            navigator.navigate(Screen.FeedHealth)
          }
        } else {
          null
        },
      openBlockedWords = { feedId, openAddSheet ->
        navigator.goBack()
        if (navigator.backStack.lastOrNull() is Screen.BlockedWords) {
          navigator.goBack()
        }
        navigator.navigate(
          Screen.BlockedWords(
            preselectedFeedId = feedId,
            openAddSheet = openAddSheet,
            launchToken = ++nextBlockedWordsLaunchToken,
          )
        )
      },
    )
  }
}

@Composable
private fun DetailFloatingPane(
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
    enabled = isFloatingPaneLayout,
    outerPadding = foldableTwoPaneEndPadding(),
    insetSides = WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.End,
  ) {
    val colorScheme = AppTheme.colorScheme
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Text(
        text = stringResource(Res.string.readerPanePlaceholder),
        style = MaterialTheme.typography.labelLarge,
        color = colorScheme.onSurfaceVariant,
      )
    }
  }
}

fun EntryProviderScope<NavKey>.groupSelectionDialog(
  groupSelectionViewModel: (SavedStateHandle) -> GroupSelectionViewModel,
  navigator: AppNavigator,
) {
  entry<Modals.GroupSelection>(metadata = BottomSheetSceneStrategy.bottomSheet()) { modalRoute ->
    val viewModel = viewModel {
      groupSelectionViewModel(
        SavedStateHandle(mapOf("selectedGroupIds" to modalRoute.selectedGroupIds))
      )
    }
    GroupSelectionSheet(
      viewModel = viewModel,
      dismiss = { navigator.goBack() },
      onGroupsSelected = { selectedGroupIds ->
        navigator.setResult(NavResultKey(modalRoute.resultKey), selectedGroupIds)
        navigator.goBack()
      },
    )
  }
}
