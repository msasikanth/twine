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

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.lifecycle.SavedStateHandle
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.accountselection.AccountSelectionViewModel
import dev.sasikanth.rss.reader.addfeed.AddFeedViewModel
import dev.sasikanth.rss.reader.bazqux.BazQuxLoginViewModel
import dev.sasikanth.rss.reader.blockedwords.BlockedWordsViewModel
import dev.sasikanth.rss.reader.bookmarks.BookmarksViewModel
import dev.sasikanth.rss.reader.commands.MainCommandBridge
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.debug.DebugSettingsViewModel
import dev.sasikanth.rss.reader.discovery.DiscoveryViewModel
import dev.sasikanth.rss.reader.downloads.DownloadsViewModel
import dev.sasikanth.rss.reader.feed.FeedViewModel
import dev.sasikanth.rss.reader.feedhealth.FeedHealthViewModel
import dev.sasikanth.rss.reader.feeds.FeedsViewModel
import dev.sasikanth.rss.reader.freshrss.FreshRssLoginViewModel
import dev.sasikanth.rss.reader.groupselection.GroupSelectionViewModel
import dev.sasikanth.rss.reader.highlights.HighlightsViewModel
import dev.sasikanth.rss.reader.home.HomeViewModel
import dev.sasikanth.rss.reader.miniflux.MinifluxLoginViewModel
import dev.sasikanth.rss.reader.nextcloudnews.NextcloudNewsLoginViewModel
import dev.sasikanth.rss.reader.onboarding.OnboardingPlansViewModel
import dev.sasikanth.rss.reader.onboarding.OnboardingViewModel
import dev.sasikanth.rss.reader.opmlimport.OpmlImportViewModel
import dev.sasikanth.rss.reader.placeholder.PlaceholderViewModel
import dev.sasikanth.rss.reader.premium.PremiumPaywallViewModel
import dev.sasikanth.rss.reader.reader.ReaderViewModel
import dev.sasikanth.rss.reader.reader.page.ReaderPageViewModel
import dev.sasikanth.rss.reader.search.SearchViewModel
import dev.sasikanth.rss.reader.settings.SettingsViewModel
import dev.sasikanth.rss.reader.statistics.StatisticsViewModel
import dev.sasikanth.rss.reader.ui.ContentWashDimState
import dev.sasikanth.rss.reader.ui.PostSharedTransitionState
import dev.sasikanth.rss.reader.ui.ReaderInitialAppearance

internal fun createAppEntryProvider(
  viewModels: AppNavViewModels,
  bindings: AppNavBindings,
): (NavKey) -> NavEntry<NavKey> = entryProvider {
  placeholderScreen(
    modifier = bindings.screenModifier,
    placeholderViewModel = viewModels.placeholderViewModel,
    navigator = bindings.navigator,
  )

  onboardingScreen(
    modifier = bindings.screenModifier,
    onboardingViewModel = viewModels.onboardingViewModel,
    navigator = bindings.navigator,
  )

  onboardingPlansScreen(
    modifier = bindings.screenModifier,
    onboardingPlansViewModel = viewModels.onboardingPlansViewModel,
    navigator = bindings.navigator,
  )

  accountSelectionScreen(
    modifier = bindings.screenModifier,
    accountSelectionViewModel = viewModels.accountSelectionViewModel,
    navigator = bindings.navigator,
  )

  mainScreen(
    navigator = bindings.navigator,
    useDarkTheme = bindings.useDarkTheme,
    toggleLightStatusBar = bindings.toggleLightStatusBar,
    toggleLightNavBar = bindings.toggleLightNavBar,
    homeViewModel = viewModels.homeViewModel,
    feedsViewModel = viewModels.feedsViewModel,
    searchViewModel = viewModels.searchViewModel,
    bookmarksViewModel = viewModels.bookmarksViewModel,
    highlightsViewModel = viewModels.highlightsViewModel,
    downloadsViewModel = viewModels.downloadsViewModel,
    settingsViewModel = viewModels.settingsViewModel,
    discoveryViewModel = viewModels.discoveryViewModel,
    statisticsViewModel = viewModels.statisticsViewModel,
    openPost = bindings.postNavigationHandlers.openPost,
    openHighlightPost = bindings.postNavigationHandlers.openHighlightPost,
    openCurrentlyPlaying = bindings.openCurrentlyPlaying,
    screenModifier = bindings.screenModifier,
    isSideNavigationExpanded = bindings.isSideNavigationExpanded,
    sideNavigationExpansionProgress = bindings.sideNavigationExpansionProgressProvider,
    listPaneSizeClass = bindings.listPaneSizeClassState,
    postSharedTransitionsEnabled = bindings.postSharedTransitionsEnabledState,
    isFloatingPaneLayout = bindings.isFloatingPaneLayoutState,
    hasFloatingDrawerDeck = bindings.hasFloatingDrawerDeckState,
    isTwoPane = bindings.isTwoPaneState,
    foldablePaneHostState = bindings.foldablePaneHostState,
    mainCommandBridge = bindings.mainCommandBridge,
    onReaderExitDecision = bindings.postNavigationHandlers.onReaderExitDecision,
  )

  freshRssLoginScreen(
    modifier = bindings.screenModifier,
    freshRssLoginViewModel = viewModels.freshRssLoginViewModel,
    navigator = bindings.navigator,
  )

  minifluxLoginScreen(
    modifier = bindings.screenModifier,
    minifluxLoginViewModel = viewModels.minifluxLoginViewModel,
    navigator = bindings.navigator,
  )

  bazQuxLoginScreen(
    modifier = bindings.screenModifier,
    bazQuxLoginViewModel = viewModels.bazQuxLoginViewModel,
    navigator = bindings.navigator,
  )

  nextcloudNewsLoginScreen(
    modifier = bindings.screenModifier,
    nextcloudNewsLoginViewModel = viewModels.nextcloudNewsLoginViewModel,
    navigator = bindings.navigator,
  )

  readerScreen(
    readerViewModel = viewModels.readerViewModel,
    readerPageViewModel = viewModels.readerPageViewModel,
    navigator = bindings.navigator,
    openCurrentlyPlaying = bindings.openCurrentlyPlaying,
    toggleLightStatusBar = bindings.toggleLightStatusBar,
    toggleLightNavBar = bindings.toggleLightNavBar,
    modifier = bindings.screenModifier,
    isReaderPaneExpanded = bindings.isReaderPaneExpanded,
    readerPaneSizeClass = bindings.readerPaneSizeClassState,
    postSharedTransitionsEnabled = bindings.postSharedTransitionsEnabledState,
    postSharedTransitionState = bindings.postSharedTransitionState,
    isTwoPane = bindings.isTwoPaneState,
    isFoldablePaneLayout = bindings.isFloatingPaneLayoutState,
    foldablePaneHostState = bindings.foldablePaneHostState,
    readerInitialAppearance = bindings.readerInitialAppearanceState,
    washDimState = bindings.rootWashDimState,
  )

  addFeedScreen(addFeedViewModel = viewModels.addFeedViewModel, navigator = bindings.navigator)

  discoveryScreen(
    discoveryViewModel = viewModels.discoveryViewModel,
    navigator = bindings.navigator,
    screenModifier = bindings.screenModifier,
  )

  opmlImportScreen(
    opmlImportViewModel = viewModels.opmlImportViewModel,
    navigator = bindings.navigator,
    modifier = bindings.screenModifier,
  )

  feedHealthScreen(
    feedHealthViewModel = viewModels.feedHealthViewModel,
    navigator = bindings.navigator,
    modifier = bindings.screenModifier,
  )

  blockedWordsScreen(
    modifier = bindings.screenModifier,
    blockedWordsViewModel = viewModels.blockedWordsViewModel,
    navigator = bindings.navigator,
    isFoldablePaneLayout = bindings.isFloatingPaneLayoutState,
    isTwoPane = bindings.isTwoPaneState,
    detailPaneSizeClass = bindings.readerPaneSizeClassState,
  )

  downloadsScreen(
    modifier = bindings.screenModifier,
    downloadsViewModel = viewModels.downloadsViewModel,
    openPost = bindings.postNavigationHandlers.openPost,
    navigator = bindings.navigator,
    isFoldablePaneLayout = bindings.isFloatingPaneLayoutState,
    isTwoPane = bindings.isTwoPaneState,
    detailPaneSizeClass = bindings.readerPaneSizeClassState,
  )

  paywallScreen(
    modifier = bindings.screenModifier,
    premiumPaywallViewModel = viewModels.premiumPaywallViewModel,
    navigator = bindings.navigator,
  )

  imageViewerScreen(
    modifier = Modifier.fillMaxSize(),
    navigator = bindings.navigator,
    toggleLightStatusBar = bindings.toggleLightStatusBar,
    toggleLightNavBar = bindings.toggleLightNavBar,
  )

  settingsAppearanceScreen(
    modifier = bindings.screenModifier,
    settingsViewModel = viewModels.settingsViewModel,
    navigator = bindings.navigator,
    isFoldablePaneLayout = bindings.isFloatingPaneLayoutState,
    isTwoPane = bindings.isTwoPaneState,
    detailPaneSizeClass = bindings.readerPaneSizeClassState,
  )

  settingsBehaviorScreen(
    modifier = bindings.screenModifier,
    settingsViewModel = viewModels.settingsViewModel,
    navigator = bindings.navigator,
    isFoldablePaneLayout = bindings.isFloatingPaneLayoutState,
    isTwoPane = bindings.isTwoPaneState,
    detailPaneSizeClass = bindings.readerPaneSizeClassState,
  )

  settingsServicesScreen(
    modifier = bindings.screenModifier,
    settingsViewModel = viewModels.settingsViewModel,
    navigator = bindings.navigator,
    isFoldablePaneLayout = bindings.isFloatingPaneLayoutState,
    isTwoPane = bindings.isTwoPaneState,
    detailPaneSizeClass = bindings.readerPaneSizeClassState,
  )

  settingsDataScreen(
    modifier = bindings.screenModifier,
    settingsViewModel = viewModels.settingsViewModel,
    navigator = bindings.navigator,
    isFoldablePaneLayout = bindings.isFloatingPaneLayoutState,
    isTwoPane = bindings.isTwoPaneState,
    detailPaneSizeClass = bindings.readerPaneSizeClassState,
  )

  settingsAppInfoScreen(
    modifier = bindings.screenModifier,
    settingsViewModel = viewModels.settingsViewModel,
    openChangelog = bindings.openChangelog,
    navigator = bindings.navigator,
    isFoldablePaneLayout = bindings.isFloatingPaneLayoutState,
    isTwoPane = bindings.isTwoPaneState,
    detailPaneSizeClass = bindings.readerPaneSizeClassState,
  )

  settingsDebugScreen(
    modifier = bindings.screenModifier,
    debugSettingsViewModel = viewModels.debugSettingsViewModel,
    openChangelog = bindings.openChangelog,
    navigator = bindings.navigator,
    isFoldablePaneLayout = bindings.isFloatingPaneLayoutState,
    isTwoPane = bindings.isTwoPaneState,
    detailPaneSizeClass = bindings.readerPaneSizeClassState,
  )

  feedInfoDialog(feedViewModel = viewModels.feedViewModel, navigator = bindings.navigator)

  groupSelectionDialog(
    groupSelectionViewModel = viewModels.groupSelectionViewModel,
    navigator = bindings.navigator,
  )
}

internal fun appNavViewModels(
  placeholderViewModel: () -> PlaceholderViewModel,
  onboardingViewModel: () -> OnboardingViewModel,
  onboardingPlansViewModel: () -> OnboardingPlansViewModel,
  homeViewModel: () -> HomeViewModel,
  feedsViewModel: () -> FeedsViewModel,
  readerViewModel: (SavedStateHandle) -> ReaderViewModel,
  readerPageViewModel: (ResolvedPost) -> ReaderPageViewModel,
  addFeedViewModel: () -> AddFeedViewModel,
  feedViewModel: (SavedStateHandle) -> FeedViewModel,
  feedHealthViewModel: () -> FeedHealthViewModel,
  groupSelectionViewModel: (SavedStateHandle) -> GroupSelectionViewModel,
  searchViewModel: () -> SearchViewModel,
  bookmarksViewModel: () -> BookmarksViewModel,
  highlightsViewModel: () -> HighlightsViewModel,
  downloadsViewModel: () -> DownloadsViewModel,
  settingsViewModel: () -> SettingsViewModel,
  debugSettingsViewModel: () -> DebugSettingsViewModel,
  accountSelectionViewModel: () -> AccountSelectionViewModel,
  freshRssLoginViewModel: () -> FreshRssLoginViewModel,
  minifluxLoginViewModel: () -> MinifluxLoginViewModel,
  bazQuxLoginViewModel: () -> BazQuxLoginViewModel,
  nextcloudNewsLoginViewModel: () -> NextcloudNewsLoginViewModel,
  blockedWordsViewModel: () -> BlockedWordsViewModel,
  statisticsViewModel: () -> StatisticsViewModel,
  discoveryViewModel: () -> DiscoveryViewModel,
  opmlImportViewModel: () -> OpmlImportViewModel,
  premiumPaywallViewModel: () -> PremiumPaywallViewModel,
): AppNavViewModels =
  AppNavViewModels(
    placeholderViewModel = placeholderViewModel,
    onboardingViewModel = onboardingViewModel,
    onboardingPlansViewModel = onboardingPlansViewModel,
    homeViewModel = homeViewModel,
    feedsViewModel = feedsViewModel,
    readerViewModel = readerViewModel,
    readerPageViewModel = readerPageViewModel,
    addFeedViewModel = addFeedViewModel,
    feedViewModel = feedViewModel,
    feedHealthViewModel = feedHealthViewModel,
    groupSelectionViewModel = groupSelectionViewModel,
    searchViewModel = searchViewModel,
    bookmarksViewModel = bookmarksViewModel,
    highlightsViewModel = highlightsViewModel,
    downloadsViewModel = downloadsViewModel,
    settingsViewModel = settingsViewModel,
    debugSettingsViewModel = debugSettingsViewModel,
    accountSelectionViewModel = accountSelectionViewModel,
    freshRssLoginViewModel = freshRssLoginViewModel,
    minifluxLoginViewModel = minifluxLoginViewModel,
    bazQuxLoginViewModel = bazQuxLoginViewModel,
    nextcloudNewsLoginViewModel = nextcloudNewsLoginViewModel,
    blockedWordsViewModel = blockedWordsViewModel,
    statisticsViewModel = statisticsViewModel,
    discoveryViewModel = discoveryViewModel,
    opmlImportViewModel = opmlImportViewModel,
    premiumPaywallViewModel = premiumPaywallViewModel,
  )

internal class AppNavViewModels(
  val placeholderViewModel: () -> PlaceholderViewModel,
  val onboardingViewModel: () -> OnboardingViewModel,
  val onboardingPlansViewModel: () -> OnboardingPlansViewModel,
  val homeViewModel: () -> HomeViewModel,
  val feedsViewModel: () -> FeedsViewModel,
  val readerViewModel: (SavedStateHandle) -> ReaderViewModel,
  val readerPageViewModel: (ResolvedPost) -> ReaderPageViewModel,
  val addFeedViewModel: () -> AddFeedViewModel,
  val feedViewModel: (SavedStateHandle) -> FeedViewModel,
  val feedHealthViewModel: () -> FeedHealthViewModel,
  val groupSelectionViewModel: (SavedStateHandle) -> GroupSelectionViewModel,
  val searchViewModel: () -> SearchViewModel,
  val bookmarksViewModel: () -> BookmarksViewModel,
  val highlightsViewModel: () -> HighlightsViewModel,
  val downloadsViewModel: () -> DownloadsViewModel,
  val settingsViewModel: () -> SettingsViewModel,
  val debugSettingsViewModel: () -> DebugSettingsViewModel,
  val accountSelectionViewModel: () -> AccountSelectionViewModel,
  val freshRssLoginViewModel: () -> FreshRssLoginViewModel,
  val minifluxLoginViewModel: () -> MinifluxLoginViewModel,
  val bazQuxLoginViewModel: () -> BazQuxLoginViewModel,
  val nextcloudNewsLoginViewModel: () -> NextcloudNewsLoginViewModel,
  val blockedWordsViewModel: () -> BlockedWordsViewModel,
  val statisticsViewModel: () -> StatisticsViewModel,
  val discoveryViewModel: () -> DiscoveryViewModel,
  val opmlImportViewModel: () -> OpmlImportViewModel,
  val premiumPaywallViewModel: () -> PremiumPaywallViewModel,
)

internal class AppNavBindings(
  val navigator: AppNavigator,
  val screenModifier: Modifier,
  val useDarkTheme: Boolean,
  val toggleLightStatusBar: (isLightStatusBar: Boolean) -> Unit,
  val toggleLightNavBar: (isLightNavBar: Boolean) -> Unit,
  val postNavigationHandlers: AppPostNavigationHandlers,
  val openCurrentlyPlaying: () -> Unit,
  val openChangelog: () -> Unit,
  val isSideNavigationExpanded: MutableState<Boolean>,
  val sideNavigationExpansionProgressProvider: () -> Float,
  val isReaderPaneExpanded: MutableState<Boolean>,
  val listPaneSizeClassState: State<WindowSizeClass>,
  val readerPaneSizeClassState: State<WindowSizeClass>,
  val postSharedTransitionsEnabledState: State<Boolean>,
  val isFloatingPaneLayoutState: State<Boolean>,
  val hasFloatingDrawerDeckState: State<Boolean>,
  val isTwoPaneState: State<Boolean>,
  val postSharedTransitionState: PostSharedTransitionState,
  val foldablePaneHostState: FoldablePaneHostState,
  val mainCommandBridge: MainCommandBridge,
  val readerInitialAppearanceState: State<ReaderInitialAppearance>,
  val rootWashDimState: ContentWashDimState,
)
