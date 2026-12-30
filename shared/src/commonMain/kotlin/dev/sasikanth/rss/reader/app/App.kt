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

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.savedstate.serialization.SavedStateConfiguration
import androidx.window.core.layout.WindowSizeClass
import coil3.ImageLoader
import coil3.compose.setSingletonImageLoaderFactory
import dev.sasikanth.rss.reader.accountselection.AccountSelectionViewModel
import dev.sasikanth.rss.reader.addfeed.AddFeedViewModel
import dev.sasikanth.rss.reader.bazqux.BazQuxLoginViewModel
import dev.sasikanth.rss.reader.blockedwords.BlockedWordsViewModel
import dev.sasikanth.rss.reader.bookmarks.BookmarksViewModel
import dev.sasikanth.rss.reader.changelog.ui.ChangelogSheet
import dev.sasikanth.rss.reader.commandpalette.CommandPaletteViewModel
import dev.sasikanth.rss.reader.commandpalette.ui.CommandPaletteDialog
import dev.sasikanth.rss.reader.commands.AppCommand
import dev.sasikanth.rss.reader.commands.AppCommandController
import dev.sasikanth.rss.reader.commands.CommandSource
import dev.sasikanth.rss.reader.commands.LocalAppCommandController
import dev.sasikanth.rss.reader.commands.MainCommandBridge
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.data.audio.AudioDownloadManager
import dev.sasikanth.rss.reader.data.repository.AppThemeMode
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
import dev.sasikanth.rss.reader.main.ui.KeyboardShortcutsSheet
import dev.sasikanth.rss.reader.main.ui.MainDestination
import dev.sasikanth.rss.reader.media.AudioPlayer
import dev.sasikanth.rss.reader.media.LocalAudioDownloadManager
import dev.sasikanth.rss.reader.miniflux.MinifluxLoginViewModel
import dev.sasikanth.rss.reader.nextcloudnews.NextcloudNewsLoginViewModel
import dev.sasikanth.rss.reader.onboarding.OnboardingPlansViewModel
import dev.sasikanth.rss.reader.onboarding.OnboardingViewModel
import dev.sasikanth.rss.reader.opmlimport.OpmlImportViewModel
import dev.sasikanth.rss.reader.placeholder.PlaceholderViewModel
import dev.sasikanth.rss.reader.platform.ImageDownloader
import dev.sasikanth.rss.reader.platform.LinkHandler
import dev.sasikanth.rss.reader.platform.LocalImageDownloader
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.platform.LocalVideoPlayer
import dev.sasikanth.rss.reader.platform.VideoPlayer
import dev.sasikanth.rss.reader.premium.PremiumPaywallViewModel
import dev.sasikanth.rss.reader.reader.ReaderViewModel
import dev.sasikanth.rss.reader.reader.page.ReaderPageViewModel
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.search.SearchViewModel
import dev.sasikanth.rss.reader.settings.SettingsViewModel
import dev.sasikanth.rss.reader.share.LocalShareHandler
import dev.sasikanth.rss.reader.share.ShareHandler
import dev.sasikanth.rss.reader.statistics.StatisticsViewModel
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalAppFont
import dev.sasikanth.rss.reader.ui.LocalAppFontScale
import dev.sasikanth.rss.reader.ui.LocalDynamicColorState
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.LocalSeedColorExtractor
import dev.sasikanth.rss.reader.ui.PostSharedTransitionState
import dev.sasikanth.rss.reader.ui.ReaderInitialAppearance
import dev.sasikanth.rss.reader.ui.SeedColorExtractor
import dev.sasikanth.rss.reader.ui.darkAppColorScheme
import dev.sasikanth.rss.reader.ui.eInkColorScheme
import dev.sasikanth.rss.reader.ui.getOverriddenColorScheme
import dev.sasikanth.rss.reader.ui.lightAppColorScheme
import dev.sasikanth.rss.reader.ui.rememberAppAmbientBackdropController
import dev.sasikanth.rss.reader.ui.rememberContentWashDimState
import dev.sasikanth.rss.reader.ui.rememberDynamicColorState
import dev.sasikanth.rss.reader.ui.systemDynamicColorScheme
import dev.sasikanth.rss.reader.utils.InAppRating
import dev.sasikanth.rss.reader.utils.LocalAmoledSetting
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.LocalHasPointer
import dev.sasikanth.rss.reader.utils.LocalInAppRating
import dev.sasikanth.rss.reader.utils.LocalRootWindowSizeClass
import dev.sasikanth.rss.reader.utils.LocalShortcutDispatcher
import dev.sasikanth.rss.reader.utils.LocalVolumeKeyPagingDispatcher
import dev.sasikanth.rss.reader.utils.LocalWindowSizeClass
import dev.sasikanth.rss.reader.utils.ShortcutDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import me.tatarka.inject.annotations.Assisted
import me.tatarka.inject.annotations.Inject

@Suppress("ModifierMissing", "ViewModelInjection")
@Inject
@Composable
@OptIn(
  ExperimentalMaterial3WindowSizeClassApi::class,
  ExperimentalMaterial3AdaptiveApi::class,
  ExperimentalSerializationApi::class,
)
fun App(
  audioPlayer: AudioPlayer,
  audioDownloadManager: AudioDownloadManager,
  shareHandler: ShareHandler,
  linkHandler: LinkHandler,
  imageDownloader: ImageDownloader,
  videoPlayer: VideoPlayer,
  inAppRating: InAppRating,
  imageLoader: ImageLoader,
  seedColorExtractor: SeedColorExtractor,
  appViewModel: () -> AppViewModel,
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
  commandPaletteViewModel: () -> CommandPaletteViewModel,
  @Assisted onThemeChange: (useDarkTheme: Boolean) -> Unit,
  @Assisted toggleLightStatusBar: (isLightStatusBar: Boolean) -> Unit,
  @Assisted toggleLightNavBar: (isLightNavBar: Boolean) -> Unit,
) {
  setSingletonImageLoaderFactory { imageLoader }

  val appViewModel = viewModel { appViewModel() }
  val appState by appViewModel.state.collectAsStateWithLifecycle()
  val dynamicColorState =
    rememberDynamicColorState(
      defaultLightAppColorScheme = lightAppColorScheme(),
      defaultDarkAppColorScheme = darkAppColorScheme(),
    )
  val coroutineScope = rememberCoroutineScope()
  val windowInfo = currentWindowAdaptiveInfoV2()
  val snackbarHostState = remember { SnackbarHostState() }

  // Desktop installs a dispatcher at the window so shortcuts survive whatever holds focus.
  // Other platforms have no such hook, so the root gets one that key events bubble up into.
  val windowShortcutDispatcher = LocalShortcutDispatcher.current
  val shortcutDispatcher = windowShortcutDispatcher ?: remember { ShortcutDispatcher() }
  val volumeKeyPagingDispatcher = LocalVolumeKeyPagingDispatcher.current
  val windowCommandController = LocalAppCommandController.current
  val commandController = windowCommandController ?: remember { AppCommandController() }
  val mainCommandBridge = remember { MainCommandBridge() }
  val commandPaletteVm = viewModel { commandPaletteViewModel() }
  val hasPointer = remember { mutableStateOf(platform is Platform.Desktop) }

  val textInputInterceptor =
    remember(shortcutDispatcher) {
      PlatformTextInputInterceptor { request, nextHandler ->
        val release = shortcutDispatcher.acquireTextInput()
        try {
          nextHandler.startInputMethod(request)
        } finally {
          release()
        }
      }
    }

  CompositionLocalProvider(
    LocalHasPointer provides hasPointer.value,
    LocalShortcutDispatcher provides shortcutDispatcher,
    LocalAppCommandController provides commandController,
    LocalWindowSizeClass provides windowInfo.windowSizeClass,
    LocalRootWindowSizeClass provides windowInfo.windowSizeClass,
    LocalAppCoroutineScope provides coroutineScope,
    LocalShareHandler provides shareHandler,
    LocalSnackbarHostState provides snackbarHostState,
    LocalLinkHandler provides linkHandler,
    LocalImageDownloader provides imageDownloader,
    LocalVideoPlayer provides videoPlayer,
    LocalInAppRating provides inAppRating,
    LocalDynamicColorState provides dynamicColorState,
    LocalSeedColorExtractor provides seedColorExtractor,
    LocalBlockImage provides appState.blockImages,
    LocalAmoledSetting provides appState.useAmoled,
    LocalEInkMode provides appState.eInkMode,
    LocalAppFont provides appState.appFont,
    LocalAppFontScale provides appState.appFontScaleFactor,
    LocalAudioDownloadManager provides audioDownloadManager,
  ) {
    InterceptPlatformTextInput(interceptor = textInputInterceptor) {
      val isSystemInDarkTheme = isSystemInDarkTheme()
      val isEInkMode = appState.eInkMode.enabled
      val useDarkTheme =
        remember(isSystemInDarkTheme, appState.appThemeMode, appState.themeVariant, isEInkMode) {
          val baseDark =
            when (appState.appThemeMode) {
              AppThemeMode.Light -> false
              AppThemeMode.Dark -> true
              AppThemeMode.Auto -> isSystemInDarkTheme
            }
          if (isEInkMode) baseDark else appState.themeVariant.isDark(baseDark)
        }
      val systemDynamicColors =
        if (!isEInkMode && appState.themeVariant == ThemeVariant.SystemDynamic) {
          systemDynamicColorScheme(useDarkTheme)
        } else {
          null
        }
      val overriddenColorScheme =
        remember(appState.themeVariant, useDarkTheme, systemDynamicColors, isEInkMode) {
          if (isEInkMode) {
            eInkColorScheme(useDarkTheme)
          } else {
            systemDynamicColors ?: appState.themeVariant.getOverriddenColorScheme(useDarkTheme)
          }
        }

      val config = remember {
        SavedStateConfiguration {
          serializersModule = SerializersModule {
            polymorphic(NavKey::class) {
              subclassesOfSealed<Screen>()
              subclassesOfSealed<Modals>()
            }
          }
        }
      }

      val backStack = rememberNavBackStack(config, Screen.Placeholder)
      val navigator = remember { AppNavigator(backStack) }
      val isTopScreenMainOrReaderState =
        remember(backStack) {
          derivedStateOf {
            val top = backStack.lastOrNull()
            top is Screen.Main || top is Screen.Reader
          }
        }
      val isTopScreenFloatingDeckHostState =
        remember(backStack) { derivedStateOf { isFloatingDeckHostBackStack(backStack) } }
      val postSharedTransitionState =
        remember(isTopScreenMainOrReaderState) {
          PostSharedTransitionState(
            isTopScreenMainOrReaderProvider = { isTopScreenMainOrReaderState.value }
          )
        }

      // Read as MutableState inside entry content; NavDisplay caches entry composables, so
      // plain value captures go stale until the back stack changes.
      val isReaderPaneExpanded = rememberSaveable { mutableStateOf(false) }
      val isSideNavigationExpanded = rememberSaveable {
        mutableStateOf(
          windowInfo.windowSizeClass.isWidthAtLeastBreakpoint(
            WindowSizeClass.WIDTH_DP_LARGE_LOWER_BOUND
          )
        )
      }

      val ambientBackdropController = rememberAppAmbientBackdropController()
      val foldablePaneHostState = remember { FoldablePaneHostState() }
      val screenModifier = remember { Modifier.fillMaxSize() }

      val useLightSystemBars by
        remember(backStack, useDarkTheme) {
          derivedStateOf {
            shouldUseLightSystemBars(useDarkTheme = useDarkTheme, backStack = backStack)
          }
        }

      SideEffect(useDarkTheme, onThemeChange) { onThemeChange(useDarkTheme) }
      SideEffect(useLightSystemBars, toggleLightStatusBar, toggleLightNavBar) {
        toggleLightStatusBar(useLightSystemBars)
        toggleLightNavBar(useLightSystemBars)
      }
      SideEffect {
        volumeKeyPagingDispatcher?.setInterceptionAllowedProvider {
          val eInk = appState.eInkMode
          val playback = audioPlayer.playbackState.value
          val isAudioActive = playback.isPlaying || playback.buffering
          eInk.enabled && eInk.volumeKeyPaging && !isAudioActive
        }
        volumeKeyPagingDispatcher?.hasActiveModalOverlay =
          shortcutDispatcher.hasActiveModalOverlay ||
            shortcutDispatcher.isTextInputActive ||
            backStack.lastOrNull().isBottomSheetOverlay()
      }

      AppDeepLinkAndEventsEffect(
        navigator = navigator,
        audioPlayer = audioPlayer,
        linkHandler = linkHandler,
        snackbarHostState = snackbarHostState,
        navigateToReader = appViewModel.navigateToReader,
        authError = appViewModel.authError,
        onCollapseReaderPane = { isReaderPaneExpanded.value = false },
        onOAuthRedirect = appViewModel::onOAuthRedirect,
        onCurrentlyPlayingDeepLink = appViewModel::onCurrentlyPlayingDeepLink,
        isOnboardingDone = appViewModel::isOnboardingDone,
      )

      AppTheme(useDarkTheme = useDarkTheme, overriddenColorScheme = overriddenColorScheme) {
        val appColorScheme = AppTheme.colorScheme
        val adaptiveLayout =
          rememberAppAdaptivePaneLayoutState(
            windowInfo = windowInfo,
            navigator = navigator,
            foldablePaneHostState = foldablePaneHostState,
            ambientBackdropController = ambientBackdropController,
            showReaderView = appState.showReaderView,
            isReaderPaneExpanded = isReaderPaneExpanded.value,
            isSideNavigationExpanded = isSideNavigationExpanded.value,
            isTopScreenFloatingDeckHost = isTopScreenFloatingDeckHostState.value,
          )
        val postNavigationHandlers =
          rememberAppPostNavigationHandlers(
            navigator = navigator,
            linkHandler = linkHandler,
            coroutineScope = coroutineScope,
            postSharedTransitionState = postSharedTransitionState,
            ambientBackdropController = ambientBackdropController,
            seedColorExtractor = seedColorExtractor,
            foldablePaneHostState = foldablePaneHostState,
            isTwoPane = adaptiveLayout.isTwoPane,
            showReaderView = appState.showReaderView,
            onPostOpen = appViewModel::onPostOpened,
          )
        val openCurrentlyPlaying =
          remember(audioPlayer, appViewModel) {
            {
              val playingPostId = audioPlayer.playbackState.value.playingPostId
              if (playingPostId != null) {
                appViewModel.onCurrentlyPlayingDeepLink(playingPostId)
              }
            }
          }
        val openChangelog = remember(appViewModel) { { appViewModel.openChangelog() } }
        val readerInitialAppearanceState =
          rememberUpdatedState(
            ReaderInitialAppearance(
              themeVariant = appState.themeVariant,
              appFont = appState.appFont,
              readerFont = appState.readerFont,
              fontScaleFactor = appState.readerFontScaleFactor,
              lineHeightScaleFactor = appState.readerLineHeightScaleFactor,
            )
          )
        val rootWashDimState = rememberContentWashDimState()
        val entryProvider =
          remember(
            navigator,
            screenModifier,
            postNavigationHandlers,
            openCurrentlyPlaying,
            openChangelog,
            isSideNavigationExpanded,
            adaptiveLayout.sideNavigationExpansionProgressProvider,
            isReaderPaneExpanded,
            adaptiveLayout.listPaneSizeClassState,
            adaptiveLayout.readerPaneSizeClassState,
            adaptiveLayout.postSharedTransitionsEnabledState,
            adaptiveLayout.isFloatingPaneLayoutState,
            adaptiveLayout.hasFloatingDrawerDeckState,
            adaptiveLayout.isTwoPaneState,
            postSharedTransitionState,
            readerInitialAppearanceState,
            rootWashDimState,
          ) {
            createAppEntryProvider(
              viewModels =
                appNavViewModels(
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
                ),
              bindings =
                AppNavBindings(
                  navigator = navigator,
                  screenModifier = screenModifier,
                  postNavigationHandlers = postNavigationHandlers,
                  openCurrentlyPlaying = openCurrentlyPlaying,
                  openChangelog = openChangelog,
                  isSideNavigationExpanded = isSideNavigationExpanded,
                  sideNavigationExpansionProgressProvider =
                    adaptiveLayout.sideNavigationExpansionProgressProvider,
                  isReaderPaneExpanded = isReaderPaneExpanded,
                  listPaneSizeClassState = adaptiveLayout.listPaneSizeClassState,
                  readerPaneSizeClassState = adaptiveLayout.readerPaneSizeClassState,
                  postSharedTransitionsEnabledState =
                    adaptiveLayout.postSharedTransitionsEnabledState,
                  isFloatingPaneLayoutState = adaptiveLayout.isFloatingPaneLayoutState,
                  hasFloatingDrawerDeckState = adaptiveLayout.hasFloatingDrawerDeckState,
                  isTwoPaneState = adaptiveLayout.isTwoPaneState,
                  postSharedTransitionState = postSharedTransitionState,
                  foldablePaneHostState = foldablePaneHostState,
                  mainCommandBridge = mainCommandBridge,
                  readerInitialAppearanceState = readerInitialAppearanceState,
                  rootWashDimState = rootWashDimState,
                ),
            )
          }

        val rootShortcutModifier =
          rememberRootShortcutModifier(
            hasWindowShortcutDispatcher = windowShortcutDispatcher != null,
            shortcutDispatcher = shortcutDispatcher,
            isTwoPane = adaptiveLayout.isTwoPane,
            navigator = navigator,
          )
        val isInMain = backStack.any { it is Screen.Main }
        val commandOverlayState =
          rememberAppCommandOverlayState(
            isInMain = isInMain,
            onCommandPaletteOpenChange = commandPaletteVm::setOpen,
          )
        val navigateToMainDestination: (MainDestination, Boolean) -> Unit =
          remember(
            navigator,
            foldablePaneHostState,
            mainCommandBridge,
            commandOverlayState,
            isReaderPaneExpanded,
          ) {
            { destination, resetHomeSource ->
              commandOverlayState.isCommandPaletteOpen = false
              commandOverlayState.showKeyboardShortcuts = false
              navigator.popUpTo(Screen.Main::class, inclusive = false)
              foldablePaneHostState.isAutoSelectedReader = false
              foldablePaneHostState.isAutoSelectedSettingsDetail = false
              foldablePaneHostState.isDrawerOpen = false
              foldablePaneHostState.selectedDestination = destination
              isReaderPaneExpanded.value = false
              mainCommandBridge.requestDestination(
                destination = destination,
                resetHomeSource = resetHomeSource,
              )
            }
          }
        val openRootScreen: (Screen) -> Unit =
          remember(navigator, foldablePaneHostState, commandOverlayState) {
            { screen ->
              commandOverlayState.isCommandPaletteOpen = false
              foldablePaneHostState.isDrawerOpen = false
              if (navigator.backStack.lastOrNull().isBottomSheetOverlay()) {
                navigator.goBack()
              }
              if (navigator.backStack.lastOrNull() != screen) {
                navigator.navigate(screen)
              }
            }
          }
        val commandActions =
          remember(
            navigateToMainDestination,
            openRootScreen,
            appViewModel,
            audioPlayer,
            linkHandler,
            navigator,
            openCurrentlyPlaying,
            isSideNavigationExpanded,
            isReaderPaneExpanded,
          ) {
            AppCommandActions(
              navigateToMainDestination = navigateToMainDestination,
              openRootScreen = openRootScreen,
              refreshFeeds = appViewModel::refreshFeeds,
              toggleInlineSideNavigation = {
                isSideNavigationExpanded.value = !isSideNavigationExpanded.value
              },
              collapseReaderPane = { isReaderPaneExpanded.value = false },
              cycleThemeMode = appViewModel::cycleThemeMode,
              toggleEInkMode = appViewModel::toggleEInkMode,
              seekAudio = { forward ->
                appViewModel.seekAudio(audioPlayer = audioPlayer, forward = forward)
              },
              openCurrentlyPlaying = openCurrentlyPlaying,
              navigateToReader = navigator::navigateToReader,
              openPostInBrowser = { postId ->
                appViewModel.openPostInBrowser(postId = postId, linkHandler = linkHandler)
              },
            )
          }
        AppCommandAndShortcutsEffect(
          isInMain = isInMain,
          isSideNavigationExpanded = isSideNavigationExpanded.value,
          showReaderView = appState.showReaderView,
          adaptiveLayout = adaptiveLayout,
          audioPlayer = audioPlayer,
          commandController = commandController,
          shortcutDispatcher = shortcutDispatcher,
          overlayState = commandOverlayState,
          foldablePaneHostState = foldablePaneHostState,
          mainCommandBridge = mainCommandBridge,
          actions = commandActions,
        )

        val topNonOverlayScreen =
          backStack.lastOrNull { !it.isBottomSheetOverlay() && it !is Screen.ImageViewer }
        val usesFloatingCanvas =
          adaptiveLayout.isFloatingPaneLayout && isFloatingCanvasRoute(topNonOverlayScreen)
        val resolveRootCanvasColor =
          remember(appColorScheme, usesFloatingCanvas, useDarkTheme) {
            {
              if (usesFloatingCanvas) {
                foldableCanvasColor(appColorScheme, useDarkTheme)
              } else {
                appColorScheme.backdrop
              }
            }
          }
        AppDynamicColorAndBackdropEffect(
          windowSizeClass = windowInfo.windowSizeClass,
          themeVariant = appState.themeVariant,
          blockImages = appState.blockImages,
          showReaderView = appState.showReaderView,
          useDarkTheme = useDarkTheme,
          isEInkMode = isEInkMode,
          dynamicColorState = dynamicColorState,
          ambientBackdropController = ambientBackdropController,
          resolveRootCanvasColor = resolveRootCanvasColor,
        )

        val onPointerDetected = remember(hasPointer) { { hasPointer.value = true } }
        val onCollapseReaderPane =
          remember(isReaderPaneExpanded) { { isReaderPaneExpanded.value = false } }
        AppNavigationHost(
          navigator = navigator,
          entryProvider = entryProvider,
          adaptiveLayout = adaptiveLayout,
          foldablePaneHostState = foldablePaneHostState,
          postSharedTransitionState = postSharedTransitionState,
          ambientBackdropController = ambientBackdropController,
          rootWashDimState = rootWashDimState,
          displayState =
            AppNavigationDisplayState(
              topNonOverlayScreen = topNonOverlayScreen,
              isInMain = isInMain,
              isTopScreenFloatingDeckHost = isTopScreenFloatingDeckHostState.value,
              isReaderPaneExpanded = isReaderPaneExpanded.value,
              useDarkTheme = useDarkTheme,
              showFpsOverlay = appState.showFpsOverlay,
              showWindowSizeOverlay = appState.showWindowSizeOverlay,
            ),
          resolveRootCanvasColor = resolveRootCanvasColor,
          onDetectPointer = onPointerDetected,
          onCollapseReaderPane = onCollapseReaderPane,
          modifier = Modifier.fillMaxSize(),
          rootShortcutModifier = rootShortcutModifier,
        )

        if (commandOverlayState.isCommandPaletteOpen && isInMain) {
          val commandPaletteData by commandPaletteVm.dataState.collectAsStateWithLifecycle()
          val currentMenuState by commandController.menuState.collectAsStateWithLifecycle()

          CommandPaletteDialog(
            dataState = commandPaletteData,
            menuState = currentMenuState,
            onCommandSelect = { command ->
              commandOverlayState.isCommandPaletteOpen = false
              commandController.dispatch(command, CommandSource.Palette)
            },
            onSourceSelect = { source ->
              commandOverlayState.isCommandPaletteOpen = false
              commandPaletteVm.selectSource(source)
              navigateToMainDestination(MainDestination.Home, false)
            },
            onSavedSearchSelect = { savedSearch ->
              commandOverlayState.isCommandPaletteOpen = false
              mainCommandBridge.requestSavedSearch(savedSearch)
              navigateToMainDestination(MainDestination.Search, false)
            },
            onToggleCommandPalette = {
              commandController.dispatch(AppCommand.OpenCommandPalette, CommandSource.Shortcut)
            },
            onDismiss = { commandOverlayState.isCommandPaletteOpen = false },
          )
        }

        if (commandOverlayState.showKeyboardShortcuts && isInMain) {
          KeyboardShortcutsSheet(onDismiss = { commandOverlayState.showKeyboardShortcuts = false })
        }

        if (appState.showChangelog) {
          ChangelogSheet(
            versionName = appState.versionName,
            platform = appState.platform,
            showRegionalPricingBanner = appState.showChangelogPricingBanner,
            onOpenPaywall = {
              appViewModel.onChangelogDismissed()
              navigator.navigate(Screen.Paywall)
            },
            onDismiss = appViewModel::onChangelogDismissed,
          )
        }
      }
    }
  }
}

/**
 * Window-scoped [CoroutineScope] provided at the root of [App].
 *
 * Reserve this strictly for window-scoped actions that must survive transient UI dismissal, such as
 * opening external links, triggering share sheets, or showing root snackbars. Do not use it for
 * screen-local work (animations, collectors, or screen effects) that should cancel when leaving a
 * screen; use a local `rememberCoroutineScope()` or `viewModelScope` for those.
 */
internal val LocalAppCoroutineScope = staticCompositionLocalOf<CoroutineScope?> { null }

internal fun shouldUseLightSystemBars(useDarkTheme: Boolean, backStack: List<NavKey>): Boolean {
  val isImageViewerActive =
    backStack.lastOrNull { !it.isBottomSheetOverlay() } is Screen.ImageViewer
  return !useDarkTheme && !isImageViewerActive
}

typealias App =
  @Composable
  (
    onThemeChange: (useDarkTheme: Boolean) -> Unit,
    toggleLightStatusBar: (isLightStatusBar: Boolean) -> Unit,
    toggleLightNavBar: (isLightNavBar: Boolean) -> Unit,
  ) -> Unit
