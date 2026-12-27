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

import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.DragHandleColors
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.VerticalDragHandle
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.layout.calculatePaneScaffoldDirective
import androidx.compose.material3.adaptive.layout.rememberPaneExpansionState
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.PlatformTextInputInterceptor
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.savedstate.serialization.SavedStateConfiguration
import androidx.window.core.layout.WindowSizeClass
import androidx.window.core.layout.computeWindowSizeClass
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
import dev.sasikanth.rss.reader.commands.CommandHandler
import dev.sasikanth.rss.reader.commands.CommandSource
import dev.sasikanth.rss.reader.commands.LocalAppCommandController
import dev.sasikanth.rss.reader.commands.MainCommandBridge
import dev.sasikanth.rss.reader.commands.toMenuDestination
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.data.audio.AudioDownloadManager
import dev.sasikanth.rss.reader.data.repository.AppThemeMode
import dev.sasikanth.rss.reader.debug.DebugSettingsViewModel
import dev.sasikanth.rss.reader.debug.ui.DebugPerformanceOverlay
import dev.sasikanth.rss.reader.discovery.DiscoveryViewModel
import dev.sasikanth.rss.reader.downloads.DownloadsViewModel
import dev.sasikanth.rss.reader.feed.FeedViewModel
import dev.sasikanth.rss.reader.feedhealth.FeedHealthViewModel
import dev.sasikanth.rss.reader.feeds.FeedsEvent
import dev.sasikanth.rss.reader.feeds.FeedsViewModel
import dev.sasikanth.rss.reader.freshrss.FreshRssLoginViewModel
import dev.sasikanth.rss.reader.groupselection.GroupSelectionViewModel
import dev.sasikanth.rss.reader.highlights.HighlightsViewModel
import dev.sasikanth.rss.reader.home.HomeViewModel
import dev.sasikanth.rss.reader.home.ui.ReaderExitDecision
import dev.sasikanth.rss.reader.home.ui.isFeaturedSectionSupported
import dev.sasikanth.rss.reader.main.ui.KeyboardShortcutsSheet
import dev.sasikanth.rss.reader.main.ui.MainDestination
import dev.sasikanth.rss.reader.main.ui.NavigationDrawerContent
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
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen
import dev.sasikanth.rss.reader.reader.ReaderViewModel
import dev.sasikanth.rss.reader.reader.page.ReaderPageViewModel
import dev.sasikanth.rss.reader.reader.resolveDynamicThemeSeedUrl
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.search.SearchViewModel
import dev.sasikanth.rss.reader.settings.SettingsViewModel
import dev.sasikanth.rss.reader.share.LocalShareHandler
import dev.sasikanth.rss.reader.share.ShareHandler
import dev.sasikanth.rss.reader.statistics.StatisticsViewModel
import dev.sasikanth.rss.reader.ui.AppAmbientBackdropLayer
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.ContentWashDimOverlay
import dev.sasikanth.rss.reader.ui.ContentWashShaderWarmup
import dev.sasikanth.rss.reader.ui.DynamicColorTarget
import dev.sasikanth.rss.reader.ui.LocalAppAmbientBackdropController
import dev.sasikanth.rss.reader.ui.LocalAppFont
import dev.sasikanth.rss.reader.ui.LocalAppFontScale
import dev.sasikanth.rss.reader.ui.LocalDynamicColorState
import dev.sasikanth.rss.reader.ui.LocalPostSharedTransitionState
import dev.sasikanth.rss.reader.ui.LocalSeedColorExtractor
import dev.sasikanth.rss.reader.ui.LocalSharedTransitionScope
import dev.sasikanth.rss.reader.ui.PostSharedTransitionState
import dev.sasikanth.rss.reader.ui.ReaderInitialAppearance
import dev.sasikanth.rss.reader.ui.SeedColorExtractor
import dev.sasikanth.rss.reader.ui.darkAppColorScheme
import dev.sasikanth.rss.reader.ui.getOverriddenColorScheme
import dev.sasikanth.rss.reader.ui.lightAppColorScheme
import dev.sasikanth.rss.reader.ui.rememberAppAmbientBackdropController
import dev.sasikanth.rss.reader.ui.rememberContentWashDimState
import dev.sasikanth.rss.reader.ui.rememberDynamicColorState
import dev.sasikanth.rss.reader.ui.screenTransitionSpring
import dev.sasikanth.rss.reader.ui.systemDynamicColorScheme
import dev.sasikanth.rss.reader.utils.EscapeKeyNavigationEventInput
import dev.sasikanth.rss.reader.utils.ExternalUriHandler
import dev.sasikanth.rss.reader.utils.InAppRating
import dev.sasikanth.rss.reader.utils.LocalAmoledSetting
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.LocalHasPointer
import dev.sasikanth.rss.reader.utils.LocalInAppRating
import dev.sasikanth.rss.reader.utils.LocalRootWindowSizeClass
import dev.sasikanth.rss.reader.utils.LocalShortcutDispatcher
import dev.sasikanth.rss.reader.utils.LocalWindowSizeClass
import dev.sasikanth.rss.reader.utils.ShortcutDispatcher
import dev.sasikanth.rss.reader.utils.ShortcutHandler
import dev.sasikanth.rss.reader.utils.ShortcutScope
import dev.sasikanth.rss.reader.utils.detectPointerInput
import dev.sasikanth.rss.reader.utils.hasAnyShortcutModifierPressed
import dev.sasikanth.rss.reader.utils.horizontalResizePointerIcon
import dev.sasikanth.rss.reader.utils.isPrimaryShortcutModifierPressed
import dev.sasikanth.rss.reader.utils.updateWindowBackdropColor
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import me.tatarka.inject.annotations.Assisted
import me.tatarka.inject.annotations.Inject
import org.jetbrains.compose.resources.getString
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.settingsSyncSignInFailed

@Suppress("ModifierMissing", "ViewModelInjection")
@Inject
@Composable
@OptIn(
  ExperimentalMaterial3WindowSizeClassApi::class,
  ExperimentalMaterial3AdaptiveApi::class,
  ExperimentalSerializationApi::class,
  FlowPreview::class,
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
    LocalAppFont provides appState.appFont,
    LocalAppFontScale provides appState.appFontScaleFactor,
    LocalAudioDownloadManager provides audioDownloadManager,
  ) {
    InterceptPlatformTextInput(interceptor = textInputInterceptor) {
      val isSystemInDarkTheme = isSystemInDarkTheme()
      val useDarkTheme =
        remember(isSystemInDarkTheme, appState.appThemeMode, appState.themeVariant) {
          appState.themeVariant.isDark(
            when (appState.appThemeMode) {
              AppThemeMode.Light -> false
              AppThemeMode.Dark -> true
              AppThemeMode.Auto -> isSystemInDarkTheme
            }
          )
        }
      val systemDynamicColors =
        if (appState.themeVariant == ThemeVariant.SystemDynamic) {
          systemDynamicColorScheme(useDarkTheme)
        } else {
          null
        }
      val overriddenColorScheme =
        remember(appState.themeVariant, useDarkTheme, systemDynamicColors) {
          systemDynamicColors ?: appState.themeVariant.getOverriddenColorScheme(useDarkTheme)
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
      val hasBottomSheetOverlayState =
        remember(backStack) { derivedStateOf { backStack.lastOrNull().isBottomSheetOverlay() } }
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
      val isTwoPaneActive = remember { mutableStateOf(false) }
      val isFloatingPaneLayoutState = remember { mutableStateOf(false) }
      val hasFloatingDrawerDeckState = remember { mutableStateOf(false) }
      val foldablePaneHostState = remember { FoldablePaneHostState() }
      val currentShowReaderView = rememberUpdatedState(appState.showReaderView)
      val openPostWithHighlight: (Int, ResolvedPost, FromScreen, String?) -> Unit =
        remember(
          navigator,
          linkHandler,
          appViewModel,
          coroutineScope,
          postSharedTransitionState,
          ambientBackdropController,
          isTwoPaneActive,
          seedColorExtractor,
          currentShowReaderView,
          foldablePaneHostState,
        ) {
          { index, post, fromScreen, initialHighlightId ->
            val forceReader = initialHighlightId != null || fromScreen == FromScreen.Highlights
            val showReader = forceReader || currentShowReaderView.value
            val currentReader = navigator.backStack.lastOrNull() as? Screen.Reader
            if (
              showReader &&
                initialHighlightId == null &&
                foldablePaneHostState.isAutoSelectedReader &&
                currentReader != null &&
                currentReader.readerScreenArgs.postId == post.id &&
                currentReader.readerScreenArgs.fromScreen == fromScreen
            ) {
              foldablePaneHostState.isAutoSelectedReader = false
              foldablePaneHostState.promoteAutoSelectedReaderTick++
            } else {
              foldablePaneHostState.isAutoSelectedReader = false
              if (showReader && !isTwoPaneActive.value) {
                postSharedTransitionState.onPostSelected(post)
                val seedUrl = post.resolveDynamicThemeSeedUrl()
                val cachedSeed = seedColorExtractor.cachedSeedColor(url = seedUrl)
                ambientBackdropController.prepareReaderTransition(
                  post = post,
                  cachedSeedColor = cachedSeed,
                )
                if (post.seedColor == null && cachedSeed == null && !seedUrl.isNullOrBlank()) {
                  coroutineScope.launch {
                    val calculated = seedColorExtractor.calculateSeedColor(url = seedUrl)
                    if (
                      calculated != null &&
                        ambientBackdropController.pendingReaderPost?.id == post.id
                    ) {
                      ambientBackdropController.pendingReaderSeedColor = calculated
                    }
                  }
                }
              }
              navigator.navigateToReaderOrOpenLink(
                showReader = showReader,
                index = index,
                post = post,
                fromScreen = fromScreen,
                initialHighlightId = initialHighlightId,
                openLink = {
                  coroutineScope.launch {
                    linkHandler.openLink(post.link)
                    appViewModel.onPostOpened(post.id)
                  }
                },
              )
            }
          }
        }
      val openPost: (Int, ResolvedPost, FromScreen) -> Unit =
        remember(openPostWithHighlight) {
          { index, post, fromScreen -> openPostWithHighlight(index, post, fromScreen, null) }
        }
      val openHighlightPost: (Int, ResolvedPost, String?) -> Unit =
        remember(openPostWithHighlight) {
          { index, post, highlightId ->
            openPostWithHighlight(index, post, FromScreen.Highlights, highlightId)
          }
        }
      val autoSelectPost: (Int, ResolvedPost, FromScreen, String) -> Unit =
        remember(
          navigator,
          currentShowReaderView,
          isFloatingPaneLayoutState,
          foldablePaneHostState,
        ) {
          { index, post, fromScreen, selectionKey ->
            if (
              isFloatingPaneLayoutState.value &&
                currentShowReaderView.value &&
                navigator.backStack.lastOrNull() is Screen.Main &&
                foldablePaneHostState.lastAutoSelectedKey != selectionKey
            ) {
              foldablePaneHostState.lastAutoSelectedKey = selectionKey
              foldablePaneHostState.isAutoSelectedReader = true
              navigator.navigate(
                Screen.Reader(
                  ReaderScreenArgs(
                    postIndex = index,
                    postId = post.id,
                    fromScreen = fromScreen,
                    isAutoSelected = true,
                  )
                )
              )
            }
          }
        }
      val onReaderExitDecision: (ReaderExitDecision, FromScreen) -> Unit =
        remember(navigator, currentShowReaderView, isTwoPaneActive, foldablePaneHostState) {
          { decision, targetFromScreen ->
            if (decision !is ReaderExitDecision.KeepCurrent && isTwoPaneActive.value) {
              val currentReader = navigator.backStack.lastOrNull() as? Screen.Reader
              if (
                currentReader != null &&
                  readerMatchesExitingList(
                    readerFromScreen = currentReader.readerScreenArgs.fromScreen,
                    targetFromScreen = targetFromScreen,
                  )
              ) {
                when (decision) {
                  ReaderExitDecision.KeepCurrent -> Unit
                  ReaderExitDecision.CloseReader -> {
                    foldablePaneHostState.isAutoSelectedReader = false
                    navigator.goBack()
                  }
                  is ReaderExitDecision.AdvanceTo -> {
                    if (currentShowReaderView.value) {
                      foldablePaneHostState.isAutoSelectedReader = true
                      val nextArgs =
                        ReaderScreenArgs(
                          postIndex = decision.index,
                          postId = decision.post.id,
                          fromScreen = targetFromScreen,
                          isAutoSelected = true,
                        )
                      val nextToken =
                        if (currentReader.readerScreenArgs == nextArgs) {
                          currentReader.launchToken + 1L
                        } else {
                          0L
                        }
                      navigator.navigate(
                        Screen.Reader(readerScreenArgs = nextArgs, launchToken = nextToken)
                      )
                    } else {
                      foldablePaneHostState.isAutoSelectedReader = false
                      navigator.goBack()
                    }
                  }
                }
              }
            }
          }
        }
      val screenModifier = remember { Modifier.fillMaxSize() }

      SideEffect(useDarkTheme, onThemeChange) { onThemeChange(useDarkTheme) }

      LaunchedEffect(Unit) {
        launch {
          snapshotFlow { backStack.none { it is Screen.Reader } }
            .collect { noReader ->
              if (noReader) {
                isReaderPaneExpanded.value = false
              }
            }
        }

        appViewModel.navigateToReader
          .onEach { args -> navigator.navigateToReader(args) }
          .launchIn(this)

        appViewModel.authError
          .onEach { snackbarHostState.showSnackbar(getString(Res.string.settingsSyncSignInFailed)) }
          .launchIn(this)

        launch {
          ExternalUriHandler.uri.collect { uri ->
            if (uri != null) {
              if (
                uri.startsWith("twine://oauth") || uri.startsWith("com.googleusercontent.apps.")
              ) {
                appViewModel.onOAuthRedirect(uri, linkHandler)
              } else if (uri == "twine://bookmarks") {
                navigator.navigateToMain(startTab = Screen.Main.TAB_BOOKMARKS)
              } else if (uri == "twine://reader/currently-playing") {
                val playingPostId = audioPlayer.playbackState.value.playingPostId
                if (playingPostId != null) {
                  appViewModel.onCurrentlyPlayingDeepLink(playingPostId)
                }
              } else {
                val screen = DeepLinkParser.parse(uri)
                if (screen != null) {
                  if (screen is Screen.Paywall && !appViewModel.isOnboardingDone()) {
                    if (
                      backStack.none {
                        it is Screen.Onboarding ||
                          it is Screen.OnboardingPlans ||
                          it is Screen.AccountSelection
                      }
                    ) {
                      navigator.navigateToOnboarding()
                    }
                    navigator.navigate(screen)
                  } else {
                    if (!navigator.popUpTo(Screen.Main::class, inclusive = false)) {
                      navigator.navigateToMain()
                    }
                    navigator.navigate(screen)
                  }
                }
              }
              ExternalUriHandler.consume()
            }
          }
        }
      }

      AppTheme(useDarkTheme = useDarkTheme, overriddenColorScheme = overriddenColorScheme) {
        val appColorScheme = AppTheme.colorScheme

        // Inline side navigation (rail or expanded drawer) only exists at large widths;
        // below that the navigation is a floating drawer pushing content, so the list
        // pane only needs the posts list's own width.
        val hasInlineNavigation =
          windowInfo.windowSizeClass.isWidthAtLeastBreakpoint(
            WindowSizeClass.WIDTH_DP_LARGE_LOWER_BOUND
          )

        val density = LocalDensity.current
        val layoutDirection = LocalLayoutDirection.current
        val containerSize = LocalWindowInfo.current.containerSize
        val windowWidth = with(density) { containerSize.width.toDp() }
        val windowHeight = with(density) { containerSize.height.toDp() }
        val minReaderPaneWidth = 360.dp
        val minListPaneContentWidth = 320.dp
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
          if (isSideNavigationExpanded.value) expandedNavigationWidth else collapsedNavigationWidth
        val sideNavigationExpansionProgress = remember {
          Animatable(if (isSideNavigationExpanded.value) 1f else 0f)
        }
        val sideNavigationExpansionProgressProvider =
          remember(sideNavigationExpansionProgress) { { sideNavigationExpansionProgress.value } }
        val hasFloatingDrawerDeck = isSplitCapableWindow && !hasInlineNavigation
        val systemInsetsPadding =
          WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
        val startSystemInset =
          if (isFloatingPaneLayout) systemInsetsPadding.calculateStartPadding(layoutDirection)
          else 0.dp
        val endSystemInset =
          if (isFloatingPaneLayout) systemInsetsPadding.calculateEndPadding(layoutDirection)
          else 0.dp
        val usableWindowWidth =
          (windowWidth - startSystemInset - endSystemInset).coerceAtLeast(0.dp)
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
        SideEffect {
          isFloatingPaneLayoutState.value = isFloatingPaneLayout
          hasFloatingDrawerDeckState.value = hasFloatingDrawerDeck
        }
        val hasReaderOnBackStack by remember {
          derivedStateOf { backStack.any { it is Screen.Reader } }
        }
        val hasSearchReaderOnBackStack by remember {
          derivedStateOf {
            backStack.any {
              it is Screen.Reader && it.readerScreenArgs.fromScreen is FromScreen.Search
            }
          }
        }
        val hasUnreadWidgetReaderOnBackStack by remember {
          derivedStateOf {
            backStack.any {
              it is Screen.Reader && it.readerScreenArgs.fromScreen is FromScreen.UnreadWidget
            }
          }
        }
        val hasSettingsDetailOnBackStack by remember {
          derivedStateOf { backStack.any { it.isSettingsDetailRoute() } }
        }
        val isReaderExpanded =
          isSplitCapableWindow && isReaderPaneExpanded.value && hasReaderOnBackStack
        val forceSinglePane =
          isFloatingPaneLayout &&
            shouldForceSinglePaneOnFoldable(
              selectedDestination = foldablePaneHostState.selectedDestination,
              homePostsAvailability = foldablePaneHostState.homePostsAvailability,
              bookmarksAvailability = foldablePaneHostState.bookmarksAvailability,
              hasSearchReaderOnBackStack = hasSearchReaderOnBackStack,
              showReaderView = appState.showReaderView,
              downloadsAvailability = foldablePaneHostState.downloadsAvailability,
              highlightsAvailability = foldablePaneHostState.highlightsAvailability,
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
            foldablePaneHostState.lastAutoSelectedKey = null
            if (
              (foldablePaneHostState.isAutoSelectedReader &&
                backStack.lastOrNull() is Screen.Reader) ||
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

        LaunchedEffect(isTopScreenFloatingDeckHostState.value) {
          if (!isTopScreenFloatingDeckHostState.value) {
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
              minReaderPaneWidth = minReaderPaneWidth,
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
                minListPaneContentWidth = minListPaneContentWidth,
                minReaderPaneWidth = minReaderPaneWidth,
              )
            with(density) {
              val min = rangeDp.start.roundToPx()
              val max = rangeDp.endInclusive.roundToPx().coerceAtLeast(min)
              min..max
            }
          }
        val isTwoPane = paneScaffoldDirective.maxHorizontalPartitions > 1
        SideEffect { isTwoPaneActive.value = isTwoPane }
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
                  (startSystemInset + navigationPaneWidth + effectiveListPaneContentWidth)
                    .roundToPx()
                }
                .coerceIn(listPaneWidthLimits)
            with(density) { paneWidthPx.toDp() }
          }
        val visibleListPaneWidthDp =
          (listPaneSlotWidthDp - startSystemInset).coerceAtLeast(minListPaneContentWidth)
        val visibleListPaneContentWidthDp =
          (visibleListPaneWidthDp - navigationPaneWidth).coerceAtLeast(minListPaneContentWidth)
        val listPaneSizeClass =
          remember(
            isTwoPane,
            windowInfo.windowSizeClass,
            visibleListPaneContentWidthDp,
            windowHeight,
          ) {
            if (!isTwoPane) {
              windowInfo.windowSizeClass
            } else {
              WindowSizeClass.BREAKPOINTS_V2.computeWindowSizeClass(
                widthDp = visibleListPaneContentWidthDp.value,
                heightDp = windowHeight.value,
              )
            }
          }
        val listPaneSizeClassState = rememberUpdatedState(listPaneSizeClass)
        val readerPaneSizeClass =
          remember(
            isTwoPane,
            windowInfo.windowSizeClass,
            usableWindowWidth,
            partitionSpacerSize,
            visibleListPaneWidthDp,
            minReaderPaneWidth,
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
                  minReaderPaneWidth = minReaderPaneWidth,
                )
              WindowSizeClass.BREAKPOINTS_V2.computeWindowSizeClass(
                widthDp = readerPaneWidth.value,
                heightDp = windowHeight.value,
              )
            }
          }
        val readerPaneSizeClassState = rememberUpdatedState(readerPaneSizeClass)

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
        val postSharedTransitionsEnabled = !isTwoPane && !shouldHandleSinglePaneLayout
        val postSharedTransitionsEnabledState = rememberUpdatedState(postSharedTransitionsEnabled)
        val isTwoPaneState = rememberUpdatedState(isTwoPane)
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
            useDarkTheme,
            toggleLightStatusBar,
            toggleLightNavBar,
            openPost,
            openCurrentlyPlaying,
            openChangelog,
            isSideNavigationExpanded,
            sideNavigationExpansionProgressProvider,
            isReaderPaneExpanded,
            listPaneSizeClassState,
            readerPaneSizeClassState,
            postSharedTransitionsEnabledState,
            postSharedTransitionState,
            isTwoPaneState,
            readerInitialAppearanceState,
            rootWashDimState,
            onReaderExitDecision,
          ) {
            entryProvider {
              placeholderScreen(
                modifier = screenModifier,
                placeholderViewModel = placeholderViewModel,
                navigator = navigator,
              )

              onboardingScreen(
                modifier = screenModifier,
                onboardingViewModel = onboardingViewModel,
                navigator = navigator,
              )

              onboardingPlansScreen(
                modifier = screenModifier,
                onboardingPlansViewModel = onboardingPlansViewModel,
                navigator = navigator,
              )

              accountSelectionScreen(
                modifier = screenModifier,
                accountSelectionViewModel = accountSelectionViewModel,
                navigator = navigator,
              )

              mainScreen(
                navigator = navigator,
                useDarkTheme = useDarkTheme,
                toggleLightStatusBar = toggleLightStatusBar,
                toggleLightNavBar = toggleLightNavBar,
                homeViewModel = homeViewModel,
                feedsViewModel = feedsViewModel,
                searchViewModel = searchViewModel,
                bookmarksViewModel = bookmarksViewModel,
                highlightsViewModel = highlightsViewModel,
                downloadsViewModel = downloadsViewModel,
                settingsViewModel = settingsViewModel,
                discoveryViewModel = discoveryViewModel,
                statisticsViewModel = statisticsViewModel,
                openPost = openPost,
                openHighlightPost = openHighlightPost,
                openCurrentlyPlaying = openCurrentlyPlaying,
                screenModifier = screenModifier,
                isSideNavigationExpanded = isSideNavigationExpanded,
                sideNavigationExpansionProgress = sideNavigationExpansionProgressProvider,
                listPaneSizeClass = listPaneSizeClassState,
                postSharedTransitionsEnabled = postSharedTransitionsEnabledState,
                isFloatingPaneLayout = isFloatingPaneLayoutState,
                hasFloatingDrawerDeck = hasFloatingDrawerDeckState,
                isTwoPane = isTwoPaneState,
                foldablePaneHostState = foldablePaneHostState,
                mainCommandBridge = mainCommandBridge,
                autoSelectPost = autoSelectPost,
                onReaderExitDecision = onReaderExitDecision,
              )

              freshRssLoginScreen(
                modifier = screenModifier,
                freshRssLoginViewModel = freshRssLoginViewModel,
                navigator = navigator,
              )

              minifluxLoginScreen(
                modifier = screenModifier,
                minifluxLoginViewModel = minifluxLoginViewModel,
                navigator = navigator,
              )

              bazQuxLoginScreen(
                modifier = screenModifier,
                bazQuxLoginViewModel = bazQuxLoginViewModel,
                navigator = navigator,
              )

              nextcloudNewsLoginScreen(
                modifier = screenModifier,
                nextcloudNewsLoginViewModel = nextcloudNewsLoginViewModel,
                navigator = navigator,
              )

              readerScreen(
                readerViewModel = readerViewModel,
                readerPageViewModel = readerPageViewModel,
                navigator = navigator,
                openCurrentlyPlaying = openCurrentlyPlaying,
                toggleLightStatusBar = toggleLightStatusBar,
                toggleLightNavBar = toggleLightNavBar,
                modifier = screenModifier,
                isReaderPaneExpanded = isReaderPaneExpanded,
                readerPaneSizeClass = readerPaneSizeClassState,
                postSharedTransitionsEnabled = postSharedTransitionsEnabledState,
                postSharedTransitionState = postSharedTransitionState,
                isTwoPane = isTwoPaneState,
                isFoldablePaneLayout = isFloatingPaneLayoutState,
                foldablePaneHostState = foldablePaneHostState,
                readerInitialAppearance = readerInitialAppearanceState,
                washDimState = rootWashDimState,
              )

              addFeedScreen(addFeedViewModel = addFeedViewModel, navigator = navigator)

              discoveryScreen(
                discoveryViewModel = discoveryViewModel,
                navigator = navigator,
                screenModifier = screenModifier,
              )

              opmlImportScreen(
                opmlImportViewModel = opmlImportViewModel,
                navigator = navigator,
                modifier = screenModifier,
              )

              feedHealthScreen(
                feedHealthViewModel = feedHealthViewModel,
                navigator = navigator,
                modifier = screenModifier,
              )

              blockedWordsScreen(
                modifier = screenModifier,
                blockedWordsViewModel = blockedWordsViewModel,
                navigator = navigator,
                isFoldablePaneLayout = isFloatingPaneLayoutState,
                isTwoPane = isTwoPaneState,
                detailPaneSizeClass = readerPaneSizeClassState,
              )

              downloadsScreen(
                modifier = screenModifier,
                downloadsViewModel = downloadsViewModel,
                openPost = openPost,
                navigator = navigator,
                isFoldablePaneLayout = isFloatingPaneLayoutState,
                isTwoPane = isTwoPaneState,
                detailPaneSizeClass = readerPaneSizeClassState,
              )

              paywallScreen(
                modifier = screenModifier,
                premiumPaywallViewModel = premiumPaywallViewModel,
                navigator = navigator,
              )

              imageViewerScreen(
                modifier = Modifier.fillMaxSize(),
                navigator = navigator,
                toggleLightStatusBar = toggleLightStatusBar,
                toggleLightNavBar = toggleLightNavBar,
              )

              settingsAppearanceScreen(
                modifier = screenModifier,
                settingsViewModel = settingsViewModel,
                navigator = navigator,
                isFoldablePaneLayout = isFloatingPaneLayoutState,
                isTwoPane = isTwoPaneState,
                detailPaneSizeClass = readerPaneSizeClassState,
              )

              settingsBehaviorScreen(
                modifier = screenModifier,
                settingsViewModel = settingsViewModel,
                navigator = navigator,
                isFoldablePaneLayout = isFloatingPaneLayoutState,
                isTwoPane = isTwoPaneState,
                detailPaneSizeClass = readerPaneSizeClassState,
              )

              settingsServicesScreen(
                modifier = screenModifier,
                settingsViewModel = settingsViewModel,
                navigator = navigator,
                isFoldablePaneLayout = isFloatingPaneLayoutState,
                isTwoPane = isTwoPaneState,
                detailPaneSizeClass = readerPaneSizeClassState,
              )

              settingsDataScreen(
                modifier = screenModifier,
                settingsViewModel = settingsViewModel,
                navigator = navigator,
                isFoldablePaneLayout = isFloatingPaneLayoutState,
                isTwoPane = isTwoPaneState,
                detailPaneSizeClass = readerPaneSizeClassState,
              )

              settingsAppInfoScreen(
                modifier = screenModifier,
                settingsViewModel = settingsViewModel,
                openChangelog = openChangelog,
                navigator = navigator,
                isFoldablePaneLayout = isFloatingPaneLayoutState,
                isTwoPane = isTwoPaneState,
                detailPaneSizeClass = readerPaneSizeClassState,
              )

              settingsDebugScreen(
                modifier = screenModifier,
                debugSettingsViewModel = debugSettingsViewModel,
                openChangelog = openChangelog,
                navigator = navigator,
                isFoldablePaneLayout = isFloatingPaneLayoutState,
                isTwoPane = isTwoPaneState,
                detailPaneSizeClass = readerPaneSizeClassState,
              )

              feedInfoDialog(feedViewModel = feedViewModel, navigator = navigator)

              groupSelectionDialog(
                groupSelectionViewModel = groupSelectionViewModel,
                navigator = navigator,
              )
            }
          }

        val halfSpacerPx = with(density) { partitionSpacerSize.roundToPx() } / 2
        val currentHalfSpacerPx by rememberUpdatedState(halfSpacerPx)
        val currentHasInlineNavigation by rememberUpdatedState(hasInlineNavigation)
        val currentWindowWidth by rememberUpdatedState(windowWidth)
        val currentStartSystemInset by rememberUpdatedState(startSystemInset)
        val currentEndSystemInset by rememberUpdatedState(endSystemInset)
        val currentPartitionSpacerSize by rememberUpdatedState(partitionSpacerSize)
        val currentCollapsedNavigationWidth by rememberUpdatedState(collapsedNavigationWidth)
        val currentExpandedNavigationWidth by rememberUpdatedState(expandedNavigationWidth)
        val currentEffectiveListPaneContentWidth by
          rememberUpdatedState(effectiveListPaneContentWidth)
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
        val resolveAnimatedListPaneWidthLimitsPx =
          remember(minListPaneContentWidth, minReaderPaneWidth) {
            { navWidth: Dp ->
              val rangeDp =
                calculateListPaneWidthRange(
                  windowWidth = currentWindowWidth,
                  startSystemInset = currentStartSystemInset,
                  endSystemInset = currentEndSystemInset,
                  navigationPaneWidth = navWidth,
                  partitionSpacerSize = currentPartitionSpacerSize,
                  minListPaneContentWidth = minListPaneContentWidth,
                  minReaderPaneWidth = minReaderPaneWidth,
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
                val navWidth =
                  resolveAnimatedNavigationPaneWidth(sideNavigationExpansionProgress.value)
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
          remember(paneExpansionState, minListPaneContentWidth, minReaderPaneWidth) {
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
        LaunchedEffect(isSideNavigationExpanded.value, hasInlineNavigation) {
          val target = if (isSideNavigationExpanded.value) 1f else 0f
          if (!hasInlineNavigation) {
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
              val interactionSource = remember { MutableInteractionSource() }
              val isDragged by interactionSource.collectIsDraggedAsState()
              var wasDragged by remember { mutableStateOf(false) }

              LaunchedEffect(isDragged) {
                if (isDragged) {
                  wasDragged = true
                } else if (wasDragged) {
                  wasDragged = false
                  val center = dividerCenterRef.value
                  if (!center.isNaN()) {
                    val paneWidth = with(density) { (center - currentHalfSpacerPx).toDp() }
                    val navWidth =
                      resolveAnimatedNavigationPaneWidth(sideNavigationExpansionProgress.value)
                    userPreferredListPaneContentWidth.value =
                      (paneWidth - currentStartSystemInset - navWidth).value
                  }
                }
              }

              val dragHandleInsetModifier =
                if (isFloatingPaneLayout) {
                  Modifier.windowInsetsPadding(
                      floatingPaneOuterSystemInsets(
                        WindowInsetsSides.Top + WindowInsetsSides.Bottom
                      )
                    )
                    .padding(
                      top = floatingPaneOuterTopPadding,
                      bottom = floatingPaneOuterBottomPadding,
                    )
                } else {
                  Modifier
                }

              VerticalDragHandle(
                modifier =
                  dragHandleInsetModifier
                    .pointerHoverIcon(horizontalResizePointerIcon)
                    .onPlaced { coordinates ->
                      dividerCenterRef.value =
                        coordinates.positionInParent().x + coordinates.size.width / 2f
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
            },
          )
        val bottomSheetSceneStrategy = remember { BottomSheetSceneStrategy<NavKey>() }

        val rootShortcutModifier =
          if (windowShortcutDispatcher == null) {
            val navigationEventDispatcher =
              LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
            val escapeBackInput = remember { EscapeKeyNavigationEventInput() }
            DisposableEffect(navigationEventDispatcher, escapeBackInput) {
              navigationEventDispatcher?.addInput(escapeBackInput)
              onDispose { navigationEventDispatcher?.removeInput(escapeBackInput) }
            }
            Modifier.onKeyEvent { event ->
              if (shortcutDispatcher.dispatch(event)) {
                true
              } else if (
                event.type == KeyEventType.KeyDown &&
                  event.key == Key.Escape &&
                  !event.hasAnyShortcutModifierPressed
              ) {
                if (escapeBackInput.dispatchBackIfEnabled()) {
                  true
                } else if (isTwoPane && backStack.lastOrNull() is Screen.Reader) {
                  navigator.goBack()
                  true
                } else {
                  false
                }
              } else {
                false
              }
            }
          } else {
            Modifier
          }

        val saveableStateHolderDecorator = rememberSaveableStateHolderNavEntryDecorator<NavKey>()
        val viewModelStoreDecorator = rememberViewModelStoreNavEntryDecorator<NavKey>()
        val nonOverlayBackStackSize =
          backStack.count { !it.isBottomSheetOverlay() && it !is Screen.ImageViewer }
        val hasEnteredMain = remember { mutableStateOf(false) }
        val isInMain = backStack.any { it is Screen.Main }
        LaunchedEffect(isInMain) {
          if (isInMain) {
            hasEnteredMain.value = true
          }
        }
        var isCommandPaletteOpen by remember { mutableStateOf(false) }
        var showKeyboardShortcuts by remember { mutableStateOf(false) }

        LaunchedEffect(isInMain) {
          if (!isInMain) {
            isCommandPaletteOpen = false
            showKeyboardShortcuts = false
          }
        }

        LaunchedEffect(isCommandPaletteOpen) { commandPaletteVm.setOpen(isCommandPaletteOpen) }

        val playbackState by audioPlayer.playbackState.collectAsStateWithLifecycle()
        val isSideNavigationAvailable = hasInlineNavigation || hasFloatingDrawerDeck
        val isSideNavigationCurrentlyExpanded =
          if (hasInlineNavigation) {
            isSideNavigationExpanded.value
          } else {
            foldablePaneHostState.isDrawerOpen
          }

        LaunchedEffect(
          isInMain,
          hasReaderOnBackStack,
          isSideNavigationAvailable,
          isSideNavigationCurrentlyExpanded,
          mainCommandBridge.activeDestination,
          playbackState.playingPostId,
          playbackState.isPlaying,
          playbackState.buffering,
          playbackState.title,
          isCommandPaletteOpen,
        ) {
          commandController.updateMenuState {
            it.copy(
              isInMain = isInMain,
              isReaderOpen = hasReaderOnBackStack,
              isSideNavigationAvailable = isSideNavigationAvailable,
              isSideNavigationExpanded = isSideNavigationCurrentlyExpanded,
              selectedDestination =
                if (isInMain) mainCommandBridge.activeDestination.toMenuDestination() else null,
              hasActiveAudio = playbackState.playingPostId != null,
              isAudioPlaying = playbackState.isPlaying || playbackState.buffering,
              audioTitle = playbackState.title,
              isCommandPaletteOpen = isCommandPaletteOpen,
            )
          }
        }

        val navigateToMainDestination: (MainDestination, Boolean) -> Unit =
          { destination, resetHomeSource ->
            isCommandPaletteOpen = false
            showKeyboardShortcuts = false
            navigator.popUpTo(Screen.Main::class, inclusive = false)
            foldablePaneHostState.isAutoSelectedReader = false
            foldablePaneHostState.isAutoSelectedSettingsDetail = false
            foldablePaneHostState.lastAutoSelectedKey = null
            foldablePaneHostState.isDrawerOpen = false
            foldablePaneHostState.selectedDestination = destination
            isReaderPaneExpanded.value = false
            mainCommandBridge.requestDestination(
              destination = destination,
              resetHomeSource = resetHomeSource,
            )
          }

        val openRootScreen: (Screen) -> Unit = { screen ->
          isCommandPaletteOpen = false
          foldablePaneHostState.isDrawerOpen = false
          if (navigator.backStack.lastOrNull().isBottomSheetOverlay()) {
            navigator.goBack()
          }
          if (navigator.backStack.lastOrNull() != screen) {
            navigator.navigate(screen)
          }
        }

        CommandHandler(enabled = isInMain) { command ->
          when (command) {
            AppCommand.OpenCommandPalette -> {
              showKeyboardShortcuts = false
              isCommandPaletteOpen = !isCommandPaletteOpen
              true
            }
            AppCommand.ShowKeyboardShortcuts -> {
              isCommandPaletteOpen = false
              showKeyboardShortcuts = true
              true
            }
            AppCommand.GoHome -> {
              navigateToMainDestination(MainDestination.Home, true)
              true
            }
            AppCommand.GoSearch -> {
              navigateToMainDestination(MainDestination.Search, false)
              true
            }
            AppCommand.GoDiscovery -> {
              navigateToMainDestination(MainDestination.Discovery, false)
              true
            }
            AppCommand.GoBookmarks -> {
              navigateToMainDestination(MainDestination.Bookmarks, false)
              true
            }
            AppCommand.GoHighlights -> {
              navigateToMainDestination(MainDestination.Highlights, false)
              true
            }
            AppCommand.GoDownloads -> {
              navigateToMainDestination(MainDestination.Downloads, false)
              true
            }
            AppCommand.GoInsights -> {
              navigateToMainDestination(MainDestination.Insights, false)
              true
            }
            AppCommand.GoSettings -> {
              navigateToMainDestination(MainDestination.Settings, false)
              true
            }
            AppCommand.OpenFeedHealth -> {
              openRootScreen(Screen.FeedHealth)
              true
            }
            AppCommand.OpenBlockedWords -> {
              openRootScreen(Screen.BlockedWords())
              true
            }
            AppCommand.AddFeed -> {
              openRootScreen(Screen.AddFeed)
              true
            }
            AppCommand.RefreshFeeds -> {
              appViewModel.refreshFeeds()
              true
            }
            AppCommand.ToggleSidebar -> {
              when {
                hasInlineNavigation -> {
                  isSideNavigationExpanded.value = !isSideNavigationExpanded.value
                  true
                }
                hasFloatingDrawerDeck -> {
                  foldablePaneHostState.isDrawerOpen = !foldablePaneHostState.isDrawerOpen
                  true
                }
                else -> false
              }
            }
            AppCommand.CycleThemeMode -> {
              appViewModel.cycleThemeMode()
              true
            }
            AppCommand.ToggleAudioPlayback -> {
              val state = audioPlayer.playbackState.value
              if (state.playingPostId == null) {
                false
              } else {
                if (state.isPlaying || state.buffering) {
                  audioPlayer.pause()
                } else {
                  audioPlayer.resume()
                }
                true
              }
            }
            AppCommand.SeekAudioBackward -> {
              if (audioPlayer.playbackState.value.playingPostId == null) {
                false
              } else {
                appViewModel.seekAudio(audioPlayer = audioPlayer, forward = false)
                true
              }
            }
            AppCommand.SeekAudioForward -> {
              if (audioPlayer.playbackState.value.playingPostId == null) {
                false
              } else {
                appViewModel.seekAudio(audioPlayer = audioPlayer, forward = true)
                true
              }
            }
            AppCommand.OpenCurrentlyPlaying -> {
              if (audioPlayer.playbackState.value.playingPostId == null) {
                false
              } else {
                isCommandPaletteOpen = false
                openCurrentlyPlaying()
                true
              }
            }
            is AppCommand.OpenUnreadPost -> {
              isCommandPaletteOpen = false
              showKeyboardShortcuts = false
              foldablePaneHostState.isDrawerOpen = false
              foldablePaneHostState.isAutoSelectedReader = false
              foldablePaneHostState.isAutoSelectedSettingsDetail = false
              foldablePaneHostState.lastAutoSelectedKey = null
              isReaderPaneExpanded.value = false
              if (currentShowReaderView.value) {
                if (foldablePaneHostState.selectedDestination != MainDestination.Home) {
                  foldablePaneHostState.selectedDestination = MainDestination.Home
                  mainCommandBridge.requestDestination(
                    destination = MainDestination.Home,
                    resetHomeSource = true,
                    preserveDetail = true,
                  )
                }
                navigator.navigateToReader(
                  ReaderScreenArgs(
                    postIndex = command.postIndex,
                    postId = command.postId,
                    fromScreen = FromScreen.UnreadWidget,
                  )
                )
              } else {
                appViewModel.openPostInBrowser(postId = command.postId, linkHandler = linkHandler)
              }
              true
            }
            AppCommand.StopAudio -> {
              if (audioPlayer.playbackState.value.playingPostId == null) {
                false
              } else {
                audioPlayer.stop()
                true
              }
            }
            AppCommand.ReaderNextPost,
            AppCommand.ReaderPreviousPost,
            AppCommand.ReaderToggleBookmark,
            AppCommand.ReaderToggleRead,
            AppCommand.ReaderOpenInBrowser,
            AppCommand.ReaderToggleSettings,
            AppCommand.ReaderToggleFullArticle,
            AppCommand.ReaderFindInArticle -> false
          }
        }

        var armedGlobalShortcutKey by remember { mutableStateOf<Key?>(null) }
        val isWindowFocused = LocalWindowInfo.current.isWindowFocused

        LaunchedEffect(shortcutDispatcher.hasActiveModalOverlay, isWindowFocused) {
          if (shortcutDispatcher.hasActiveModalOverlay || !isWindowFocused) {
            armedGlobalShortcutKey = null
          }
        }

        ShortcutHandler(enabled = isInMain, scope = ShortcutScope.Global) { event ->
          if (event.type == KeyEventType.KeyUp) {
            if (armedGlobalShortcutKey == event.key) {
              armedGlobalShortcutKey = null
            }
            return@ShortcutHandler false
          }
          if (event.type != KeyEventType.KeyDown || !event.isPrimaryShortcutModifierPressed) {
            return@ShortcutHandler false
          }
          if (armedGlobalShortcutKey == event.key) return@ShortcutHandler true

          val command =
            if (event.key == Key.F) {
              if (event.isShiftPressed) AppCommand.GoSearch else AppCommand.ReaderFindInArticle
            } else
              if (!event.isShiftPressed) {
                when (event.key) {
                  Key.K -> AppCommand.OpenCommandPalette
                  Key.R -> AppCommand.RefreshFeeds
                  Key.N -> AppCommand.AddFeed
                  Key.Comma -> AppCommand.GoSettings
                  Key.Slash -> AppCommand.ShowKeyboardShortcuts
                  Key.Backslash -> AppCommand.ToggleSidebar
                  Key.One -> AppCommand.GoHome
                  Key.Two -> AppCommand.GoDiscovery
                  Key.Three -> AppCommand.GoBookmarks
                  Key.Four -> AppCommand.GoDownloads
                  Key.Five -> AppCommand.GoInsights
                  else -> null
                }
              } else {
                null
              } ?: return@ShortcutHandler false

          armedGlobalShortcutKey = event.key
          commandController.dispatch(command, CommandSource.Shortcut)
        }
        val topNonOverlayScreen =
          backStack.lastOrNull { !it.isBottomSheetOverlay() && it !is Screen.ImageViewer }
        val lastTopNonOverlayScreen = remember { mutableStateOf(topNonOverlayScreen) }
        val isBootFromPlaceholder = remember {
          mutableStateOf(topNonOverlayScreen is Screen.Placeholder)
        }
        if (topNonOverlayScreen != lastTopNonOverlayScreen.value) {
          isBootFromPlaceholder.value = lastTopNonOverlayScreen.value is Screen.Placeholder
          lastTopNonOverlayScreen.value = topNonOverlayScreen
        }
        rootWashDimState.isEnabled = !isTwoPane && !isBootFromPlaceholder.value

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
          remember(bottomSheetSceneStrategy, listDetailSceneStrategy) {
            listOf(bottomSheetSceneStrategy, listDetailSceneStrategy)
          }

        val isFeaturedSupported =
          isFeaturedSectionSupported(
            platform = platform,
            rootWindowSizeClass = windowInfo.windowSizeClass,
          )
        val isDynamicColorSyncEnabled =
          appState.themeVariant == ThemeVariant.Dynamic &&
            !appState.blockImages &&
            (isFeaturedSupported || appState.showReaderView)
        val preferReaderOnlyDynamicColor = !isFeaturedSupported
        LaunchedEffect(
          isDynamicColorSyncEnabled,
          preferReaderOnlyDynamicColor,
          useDarkTheme,
          dynamicColorState,
          ambientBackdropController,
        ) {
          if (!isDynamicColorSyncEnabled) {
            ambientBackdropController.resetReaderSeed()
            dynamicColorState.reset()
            return@LaunchedEffect
          }
          val includeLight = !useDarkTheme
          if (includeLight) {
            dynamicColorState.syncLightIfNeeded()
          }
          snapshotFlow {
              ambientBackdropController.resolveDynamicColorTarget(
                preferReaderOnly = preferReaderOnlyDynamicColor
              )
            }
            .distinctUntilChanged()
            .collectLatest { target ->
              when (target) {
                is DynamicColorTarget.Continuous ->
                  dynamicColorState.animate(
                    fromSeedColor = target.fromSeedColor,
                    toSeedColor = target.toSeedColor,
                    progress = target.progress,
                    includeLight = includeLight,
                  )
                is DynamicColorTarget.Animated ->
                  dynamicColorState.animateTo(
                    targetSeedColor = target.seedColor,
                    includeLight = includeLight,
                  )
                DynamicColorTarget.KeepCurrent -> Unit
              }
            }
        }

        val usesFloatingCanvas = isFloatingPaneLayout && isFloatingCanvasRoute(topNonOverlayScreen)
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
        if (platform is Platform.Desktop) {
          LaunchedEffect(resolveRootCanvasColor) {
            updateWindowBackdropColor(resolveRootCanvasColor())
            snapshotFlow { resolveRootCanvasColor() }
              .distinctUntilChanged()
              .debounce(100.milliseconds)
              .collect { color -> updateWindowBackdropColor(color) }
          }
        }

        SharedTransitionLayout {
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
            LocalSharedTransitionScope provides this,
            LocalPostSharedTransitionState provides postSharedTransitionState,
            LocalAppAmbientBackdropController provides ambientBackdropController,
          ) {
            val onPointerDetected = remember(hasPointer) { { hasPointer.value = true } }
            Box(
              modifier =
                Modifier.fillMaxSize()
                  .then(
                    if (!hasPointer.value) {
                      Modifier.detectPointerInput(onPointerDetected)
                    } else {
                      Modifier
                    }
                  )
            ) {
              Spacer(
                modifier = Modifier.fillMaxSize().drawBehind { drawRect(resolveRootCanvasColor()) }
              )

              if (!isTwoPane && !isFloatingPaneLayout) {
                AppAmbientBackdropLayer(
                  controller = ambientBackdropController,
                  isDarkTheme = useDarkTheme,
                  modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                )
              }

              FoldableDrawerDeckLayout(
                enabled = hasFloatingDrawerDeck && isTopScreenFloatingDeckHostState.value,
                isDrawerOpen = foldablePaneHostState.isDrawerOpen,
                onDrawerOpenChange = { foldablePaneHostState.isDrawerOpen = it },
                gesturesEnabled =
                  hasFloatingDrawerDeck &&
                    isTopScreenFloatingDeckHostState.value &&
                    !isReaderExpanded &&
                    !hasBottomSheetOverlayState.value,
                drawerContent = {
                  val feedsVm = foldablePaneHostState.feedsViewModel
                  if (feedsVm != null) {
                    val feedsState by feedsVm.state.collectAsStateWithLifecycle()
                    val focusManager = LocalFocusManager.current
                    val currentOpenPaywall by rememberUpdatedState {
                      navigator.navigate(Screen.Paywall)
                    }
                    val currentOpenAddFeed by rememberUpdatedState {
                      navigator.navigate(Screen.AddFeed)
                    }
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
                          foldablePaneHostState.lastAutoSelectedKey = null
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
                      openGroupSelectionSheet = {
                        feedsVm.dispatch(FeedsEvent.OnAddToGroupClicked)
                      },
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
                },
              ) {
                Box(modifier = Modifier.fillMaxSize()) {
                  NavigationBackHandler(
                    state = rememberNavigationEventState(NavigationEventInfo.None),
                    isBackEnabled =
                      platform is Platform.Desktop &&
                        isTwoPane &&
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
                      if (
                        initialState.entries.any {
                          it.contentKey.matchesNavContentKey(Screen.Placeholder)
                        }
                      ) {
                        fadeIn(tween(durationMillis = 240)) togetherWith
                          fadeOut(tween(durationMillis = 180))
                      } else {
                        twineWashTransitionSpec(rootWashDimState)
                      }
                    },
                    popTransitionSpec = { twineWashPopTransitionSpec(rootWashDimState) },
                    predictivePopTransitionSpec = {
                      twineWashPredictivePopTransitionSpec(rootWashDimState)
                    },
                    onBack = {
                      if (backStack.lastOrNull().isBottomSheetOverlay()) {
                        navigator.goBack()
                      } else if (foldablePaneHostState.isDrawerOpen) {
                        foldablePaneHostState.isDrawerOpen = false
                      } else if (isReaderPaneExpanded.value) {
                        isReaderPaneExpanded.value = false
                      } else {
                        navigator.goBack()
                      }
                    },
                  )

                  ContentWashDimOverlay(state = rootWashDimState, isDarkTheme = useDarkTheme)
                }
              }

              if (hasEnteredMain.value) {
                ContentWashShaderWarmup(isDarkTheme = useDarkTheme)
              }

              SnackbarHost(
                hostState = snackbarHostState,
                modifier =
                  Modifier.align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing),
              )

              if (appState.showFpsOverlay || appState.showWindowSizeOverlay) {
                DebugPerformanceOverlay(
                  showFps = appState.showFpsOverlay,
                  showWindowSize = appState.showWindowSizeOverlay,
                  modifier = Modifier.fillMaxSize(),
                )
              }
            }
          }
        }

        if (isCommandPaletteOpen && isInMain) {
          val commandPaletteData by commandPaletteVm.dataState.collectAsStateWithLifecycle()
          val currentMenuState by commandController.menuState.collectAsStateWithLifecycle()

          CommandPaletteDialog(
            dataState = commandPaletteData,
            menuState = currentMenuState,
            onCommandSelect = { command ->
              isCommandPaletteOpen = false
              commandController.dispatch(command, CommandSource.Palette)
            },
            onSourceSelect = { source ->
              isCommandPaletteOpen = false
              commandPaletteVm.selectSource(source)
              navigateToMainDestination(MainDestination.Home, false)
            },
            onSavedSearchSelect = { savedSearch ->
              isCommandPaletteOpen = false
              mainCommandBridge.requestSavedSearch(savedSearch)
              navigateToMainDestination(MainDestination.Search, false)
            },
            onToggleCommandPalette = {
              commandController.dispatch(AppCommand.OpenCommandPalette, CommandSource.Shortcut)
            },
            onDismiss = { isCommandPaletteOpen = false },
          )
        }

        if (showKeyboardShortcuts && isInMain) {
          KeyboardShortcutsSheet(onDismiss = { showKeyboardShortcuts = false })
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

typealias App =
  @Composable
  (
    onThemeChange: (useDarkTheme: Boolean) -> Unit,
    toggleLightStatusBar: (isLightStatusBar: Boolean) -> Unit,
    toggleLightNavBar: (isLightNavBar: Boolean) -> Unit,
  ) -> Unit

private class FloatRef(var value: Float)

private fun AppNavigator.navigateToReaderOrOpenLink(
  showReader: Boolean,
  index: Int,
  post: ResolvedPost,
  fromScreen: FromScreen,
  initialHighlightId: String? = null,
  openLink: () -> Unit,
) {
  if (showReader) {
    val route =
      Screen.Reader(
        ReaderScreenArgs(
          postIndex = index,
          postId = post.id,
          fromScreen = fromScreen,
          initialHighlightId = initialHighlightId,
        )
      )

    navigate(route)
  } else {
    openLink()
  }
}

internal fun readerMatchesExitingList(
  readerFromScreen: FromScreen,
  targetFromScreen: FromScreen,
): Boolean =
  when (targetFromScreen) {
    FromScreen.Home ->
      readerFromScreen == FromScreen.Home ||
        readerFromScreen == FromScreen.AudioPlayer ||
        readerFromScreen == FromScreen.UnreadWidget
    is FromScreen.Search -> readerFromScreen is FromScreen.Search
    else -> readerFromScreen == targetFromScreen
  }
