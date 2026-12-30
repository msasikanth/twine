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

package dev.sasikanth.rss.reader.reader.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.paging.LoadState.NotLoading
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.app.LocalIsFloatingPane
import dev.sasikanth.rss.reader.app.LocalSnackbarHostState
import dev.sasikanth.rss.reader.app.ReaderNavIcon
import dev.sasikanth.rss.reader.app.foldablePaneSurfaceColor
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import dev.sasikanth.rss.reader.data.repository.AppFont
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.platform.LocalVideoPlayer
import dev.sasikanth.rss.reader.reader.ReaderContentType
import dev.sasikanth.rss.reader.reader.ReaderEvent
import dev.sasikanth.rss.reader.reader.ReaderPanelContent
import dev.sasikanth.rss.reader.reader.ReaderViewModel
import dev.sasikanth.rss.reader.reader.page.ReaderPageViewModel
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.share.LocalShareHandler
import dev.sasikanth.rss.reader.share.ShareResult
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalAppAmbientBackdropController
import dev.sasikanth.rss.reader.ui.LocalDynamicColorState
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.LocalEdgeFadeSurfaceColor
import dev.sasikanth.rss.reader.ui.ReaderInitialAppearance
import dev.sasikanth.rss.reader.ui.eInkColorScheme
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.ui.getOverriddenColorScheme
import dev.sasikanth.rss.reader.ui.systemDynamicColorScheme
import dev.sasikanth.rss.reader.ui.toFontFamily
import dev.sasikanth.rss.reader.ui.toSharedElementScope
import dev.sasikanth.rss.reader.ui.typography
import dev.sasikanth.rss.reader.utils.LocalAmoledSetting
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.LocalWindowSizeClass
import dev.sasikanth.rss.reader.utils.VolumeKeyPagingHandler
import dev.sasikanth.rss.reader.utils.jumpScrollPage
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.shareLinkCopied

@Composable
internal fun ReaderScreen(
  viewModel: ReaderViewModel,
  pageViewModelFactory: @Composable (ResolvedPost) -> ReaderPageViewModel,
  onBack: () -> Unit,
  openPaywall: () -> Unit,
  onImageClick: (ImageClickEvent) -> Unit,
  modifier: Modifier = Modifier,
  openCurrentlyPlaying: () -> Unit = {},
  onClose: () -> Unit = onBack,
  navIcon: ReaderNavIcon = ReaderNavIcon.Back,
  isReaderPaneExpanded: Boolean = false,
  toggleReaderPaneExpanded: (() -> Unit)? = null,
  initialPost: ResolvedPost? = null,
  initialAppearance: ReaderInitialAppearance? = null,
  isTwoPane: Boolean = false,
  isAutoSelected: Boolean = false,
  promoteAutoSelectedTick: Int = 0,
  onUserInteract: () -> Unit = {},
  shortcutsEnabled: Boolean = true,
) {
  val coroutineScope = rememberCoroutineScope()
  val state by viewModel.state.collectAsStateWithLifecycle()
  val posts = state.posts.collectAsLazyPagingItems()
  val linkHandler = LocalLinkHandler.current
  val handleWatchVideo = rememberWatchVideoHandler(onPauseAudio = viewModel::pauseAudio)
  val appDynamicColorState = LocalDynamicColorState.current
  val ambientBackdropController = LocalAppAmbientBackdropController.current
  val isFloatingPane = LocalIsFloatingPane.current
  val isUnexpandedFloatingPane = isFloatingPane && !isReaderPaneExpanded
  val useRootAmbientLayer = !isTwoPane && !isFloatingPane && ambientBackdropController != null
  val shouldBlockImage = LocalBlockImage.current
  val pageRegistry = rememberReaderPageRegistry()

  val readerLinkHandler = remember {
    object : UriHandler {
      override fun openUri(uri: String) {
        coroutineScope.launch { linkHandler.openLink(uri) }
      }
    }
  }

  val pagerHostState =
    rememberReaderPagerHostState(
      posts = posts,
      activePostIndex = state.activePostIndex,
      activePostId = state.activePostId,
      initialPost = initialPost,
      isTwoPane = isTwoPane,
      isUnexpandedFloatingPane = isUnexpandedFloatingPane,
      isAutoSelected = isAutoSelected,
      promoteAutoSelectedTick = promoteAutoSelectedTick,
      onInitialTransitionSettle = { viewModel.dispatch(ReaderEvent.OnInitialTransitionSettled) },
      onPostPageChange = { page, post ->
        viewModel.dispatch(ReaderEvent.PostPageChanged(page, post))
      },
      onUserInteract = {
        viewModel.dispatch(ReaderEvent.OnUserInteracted)
        onUserInteract()
      },
    )
  val pagerState = pagerHostState.pagerState
  val exitScreen by viewModel.exitScreen.collectAsStateWithLifecycle(false)

  val fallbackAppearance = initialAppearance.takeUnless { state.hasLoadedAppearanceSettings }
  val effectiveThemeVariant = fallbackAppearance?.themeVariant ?: state.selectedThemeVariant
  val effectiveAppFont = fallbackAppearance?.appFont ?: state.appFont
  val effectiveReaderFont: AppFont? =
    if (fallbackAppearance != null) fallbackAppearance.readerFont else state.selectedReaderFont
  val effectiveFontScaleFactor = fallbackAppearance?.fontScaleFactor ?: state.readerFontScaleFactor
  val effectiveLineHeightScaleFactor =
    fallbackAppearance?.lineHeightScaleFactor ?: state.readerLineHeightScaleFactor

  val isParentThemeDark = AppTheme.isDark
  val eInkMode = LocalEInkMode.current
  val isEInkMode = eInkMode.enabled
  val isDarkTheme =
    remember(effectiveThemeVariant, isParentThemeDark, isEInkMode) {
      if (isEInkMode) isParentThemeDark else effectiveThemeVariant.isDark(isParentThemeDark)
    }

  ReaderDynamicThemeEffect(
    posts = posts,
    pagerState = pagerState,
    effectivePageCount = pagerHostState.effectivePageCount,
    targetInitialPage = pagerHostState.targetInitialPage,
    initialPost = initialPost,
    hasInitialTransitionSettled = pagerHostState.hasInitialTransitionSettled,
    isDynamicColorEnabled = !isEInkMode && effectiveThemeVariant == ThemeVariant.Dynamic,
    isDarkTheme = isDarkTheme,
    useRootAmbientLayer = !isEInkMode && useRootAmbientLayer,
    pageRegistry = pageRegistry,
  )

  SideEffect(state.openPaywall) {
    if (state.openPaywall) {
      openPaywall()
      viewModel.dispatch(ReaderEvent.MarkOpenPaywallDone)
    }
  }

  SideEffect(exitScreen) {
    if (exitScreen) {
      onBack()
    }
  }

  SideEffect(posts.itemCount, posts.loadState.refresh) {
    if (posts.itemCount == 0 && posts.loadState.refresh is NotLoading) {
      onBack()
    }
  }

  val snackbarHostState = remember { SnackbarHostState() }
  val resolvedReaderFont = effectiveReaderFont ?: effectiveAppFont
  val fontFamily = resolvedReaderFont.toFontFamily()
  val typography =
    remember(fontFamily, effectiveFontScaleFactor, effectiveLineHeightScaleFactor) {
      typography(
        fontFamily = fontFamily,
        fontScalingFactor = effectiveFontScaleFactor,
        lineHeightScalingFactor = effectiveLineHeightScaleFactor,
      )
    }
  val dispatchEvent = remember(viewModel) { viewModel::dispatch }
  val audioCallbacks =
    remember(viewModel, openCurrentlyPlaying) {
      ReaderAudioControlCallbacks(
        onPause = viewModel::pauseAudio,
        onResume = viewModel::resumeAudio,
        onStop = viewModel::stopAudio,
        onSeek = viewModel::seekAudio,
        onSeekForward = viewModel::seekForward,
        onSeekBackward = viewModel::seekBackward,
        onPlaybackSpeedChange = viewModel::setPlaybackSpeed,
        onOpenCurrentlyPlaying = openCurrentlyPlaying,
        onSleepTimerOptionSelect = viewModel::setSleepTimer,
        onAdjustSleepTimer = viewModel::adjustSleepTimer,
      )
    }

  CompositionLocalProvider(
    LocalUriHandler provides readerLinkHandler,
    LocalSnackbarHostState provides snackbarHostState,
  ) {
    val sourceColorScheme = AppTheme.colorScheme
    val systemDynamicColors =
      if (!isEInkMode && effectiveThemeVariant == ThemeVariant.SystemDynamic) {
        systemDynamicColorScheme(isDarkTheme)
      } else {
        null
      }
    val overriddenColorScheme =
      remember(
        effectiveThemeVariant,
        isDarkTheme,
        sourceColorScheme,
        systemDynamicColors,
        isEInkMode,
      ) {
        if (isEInkMode) {
          eInkColorScheme(isDarkTheme)
        } else {
          systemDynamicColors ?: effectiveThemeVariant.getOverriddenColorScheme(isDarkTheme)
        }
      }

    val darkAppColorScheme = appDynamicColorState.darkAppColorScheme
    val systemDynamicDarkColors =
      if (!isEInkMode && effectiveThemeVariant == ThemeVariant.SystemDynamic) {
        systemDynamicColorScheme(true)
      } else {
        null
      }
    val overriddenDarkColorScheme =
      remember(effectiveThemeVariant, darkAppColorScheme, systemDynamicDarkColors, isEInkMode) {
        if (isEInkMode) {
          eInkColorScheme(true)
        } else {
          systemDynamicDarkColors ?: effectiveThemeVariant.getOverriddenColorScheme(true)
        }
      }

    AppTheme(
      useDarkTheme = isDarkTheme,
      typography = typography,
      overriddenColorScheme = overriddenColorScheme,
    ) {
      val settledPost = pagerHostState.settledPost
      val settledPageViewModel = settledPost?.let { pageViewModelFactory.invoke(it) }
      val settledFindContext = settledPost?.id?.let { pageRegistry.findContextFor(it) }
      val settledAnnotationsContext =
        settledPost?.id?.let { pageRegistry.annotationsContextFor(it) }
      val settledHasAnnotations =
        settledAnnotationsContext != null &&
          (settledAnnotationsContext.highlights.isNotEmpty() ||
            !settledAnnotationsContext.postNote?.note.isNullOrBlank())

      val findState =
        rememberReaderFindState(
          settledPostId = settledPost?.id,
          settledFindContext = settledFindContext,
          shouldBlockImage = shouldBlockImage,
          isDarkTheme = isDarkTheme,
          onPromoteAutoSelect = pagerHostState::promoteAutoSelected,
          onCollapsePanel = {
            if (state.isPanelExpanded) {
              dispatchEvent(ReaderEvent.CollapsePanel)
            }
          },
        )

      val annotationsState =
        rememberReaderAnnotationsState(
          initialHighlightId = state.initialHighlightId,
          initialPostId = state.activePostId,
          settledPostId = settledPost?.id,
          settledAnnotationsContext = settledAnnotationsContext,
          onUpdateLastUsedHighlightColor = { color ->
            dispatchEvent(ReaderEvent.UpdateLastUsedHighlightColor(color))
          },
        )

      NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = state.isPanelExpanded,
      ) {
        when (val panel = state.panelContent) {
          is ReaderPanelContent.SleepTimer if panel.openedFromPlayer -> {
            dispatchEvent(
              ReaderEvent.ShowPanelContent(ReaderPanelContent.Player(panel.targetPostId))
            )
          }
          else -> dispatchEvent(ReaderEvent.CollapsePanel)
        }
      }

      NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = findState.isOpen,
      ) {
        findState.close()
      }

      val shortcutActions =
        rememberReaderShortcutActions(
          settledPost = settledPost,
          settledPageViewModel = settledPageViewModel,
          settledAnnotationsContext = settledAnnotationsContext,
          panelContent = state.panelContent,
          lastUsedHighlightColor = state.lastUsedHighlightColor,
          pagerState = pagerState,
          pageRegistry = pageRegistry,
          findState = findState,
          playbackStateFlow = viewModel.playbackState,
          audioCallbacks = audioCallbacks,
          onEvent = dispatchEvent,
        )

      ReaderShortcutsHandler(
        shortcutsEnabled = shortcutsEnabled,
        isFindOpen = findState.isOpen,
        panelContent = state.panelContent,
        hasActivePlayback = { viewModel.playbackState.value.playingPostId != null },
        actions = shortcutActions,
      )

      val colorScheme = AppTheme.colorScheme
      val readerSharedScope = if (isEInkMode) null else state.fromScreen.toSharedElementScope()
      val isReaderSharedChromeEnabled = readerSharedScope != null
      val useAmoled = LocalAmoledSetting.current
      val readerContainerColorProvider =
        remember(isFloatingPane, colorScheme, isDarkTheme, useAmoled) {
          {
            if (isFloatingPane) {
              foldablePaneSurfaceColor(
                colorScheme = colorScheme,
                isDarkTheme = isDarkTheme,
                useAmoled = useAmoled,
              )
            } else {
              Color.Transparent
            }
          }
        }
      val interactionModifier =
        if (isAutoSelected && !pagerHostState.hasPromotedAutoSelected) {
          Modifier.pointerInput(pagerHostState.initialPostId) {
            awaitEachGesture {
              awaitPointerEvent(PointerEventPass.Initial)
              pagerHostState.promoteAutoSelected()
            }
          }
        } else {
          Modifier
        }

      val edgeFadeSurfaceColorProvider = if (isFloatingPane) readerContainerColorProvider else null
      val chromeScrollState = rememberReaderChromeScrollState(initialVisible = true)
      val canToggleEInkChrome = !isFloatingPane
      val isChromeVisible =
        if (isEInkMode) {
          !canToggleEInkChrome ||
            chromeScrollState.isChromeVisible ||
            findState.isOpen ||
            state.isPanelExpanded
        } else {
          chromeScrollState.isChromeVisible ||
            !pagerHostState.hasInitialTransitionSettled ||
            pagerState.isScrollInProgress ||
            findState.isOpen
        }
      val chromeVisibilityProgress =
        animateFloatAsState(
          targetValue = if (isChromeVisible) 1f else 0f,
          animationSpec =
            if (isEInkMode) snap() else floatingSpatialSpring(visibilityThreshold = 0.005f),
          label = "readerChromeVisibility",
        )
      val chromeController =
        remember(chromeScrollState, chromeVisibilityProgress) {
          ReaderChromeController(
            scrollState = chromeScrollState,
            visibilityProvider = { chromeVisibilityProgress.value },
          )
        }

      LaunchedEffect(findState.isOpen) {
        if (findState.isOpen) {
          chromeScrollState.show()
        }
      }

      LaunchedEffect(pagerState.currentPage, settledPost?.id, isEInkMode) {
        if (!isEInkMode) {
          chromeScrollState.show()
        }
      }

      val settledScrollState = settledPost?.id?.let { pageRegistry.scrollStateFor(it) }
      val readerProgressPercent by
        remember(settledScrollState) {
          derivedStateOf {
            val listState = settledScrollState ?: return@derivedStateOf 0
            computeReaderScrollProgressPercent(
              layoutInfo = listState.layoutInfo,
              firstVisibleItemIndex = listState.firstVisibleItemIndex,
              firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
              canScrollForward = listState.canScrollForward,
            )
          }
        }

      VolumeKeyPagingHandler(
        enabled =
          isEInkMode &&
            eInkMode.volumeKeyPaging &&
            !state.isPanelExpanded &&
            !findState.isOpen &&
            !annotationsState.showSheet &&
            settledScrollState != null,
        onPageUp = {
          val listState = settledScrollState ?: return@VolumeKeyPagingHandler
          coroutineScope.launch { listState.jumpScrollPage(forward = false) }
        },
        onPageDown = {
          val listState = settledScrollState ?: return@VolumeKeyPagingHandler
          coroutineScope.launch { listState.jumpScrollPage(forward = true) }
        },
      )

      val hoverRevealModifier =
        if (platform is Platform.Desktop) {
          Modifier.pointerInput(chromeScrollState) {
            val topEdgePx = 88.dp.toPx()
            val bottomEdgePx = 96.dp.toPx()
            awaitPointerEventScope {
              while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type == PointerEventType.Move && !chromeScrollState.isChromeVisible) {
                  val pos = event.changes.firstOrNull()?.position
                  if (pos != null && (pos.y <= topEdgePx || pos.y >= size.height - bottomEdgePx)) {
                    chromeScrollState.show()
                  }
                }
              }
            }
          }
        } else {
          Modifier
        }

      val topBarActions =
        remember(
          onBack,
          onClose,
          settledPost,
          pagerHostState,
          annotationsState,
          findState,
          toggleReaderPaneExpanded,
        ) {
          ReaderTopBarActions(
            onBack = onBack,
            onClose = onClose,
            onOpenAnnotations = {
              if (settledPost != null) {
                pagerHostState.promoteAutoSelected()
                annotationsState.openSheet()
              }
            },
            onOpenFind = { findState.open() },
            onToggleReaderPaneExpanded = toggleReaderPaneExpanded,
          )
        }

      CompositionLocalProvider(
        LocalEdgeFadeSurfaceColor provides edgeFadeSurfaceColorProvider,
        LocalReaderChromeController provides chromeController,
      ) {
        Scaffold(
          modifier =
            modifier
              .fillMaxSize()
              .drawBehind {
                val bg = readerContainerColorProvider()
                if (bg != Color.Transparent) {
                  drawRect(bg)
                }
              }
              .clipToBounds()
              .then(interactionModifier)
              .then(hoverRevealModifier),
          topBar = {
            ReaderTopBar(
              pagerState = pagerState,
              totalPageCount = posts.itemCount,
              findState = findState,
              navIcon = navIcon,
              isDarkTheme = isDarkTheme,
              isFloatingPane = isFloatingPane,
              isSharedChromeEnabled = isReaderSharedChromeEnabled,
              hasAnnotations = settledHasAnnotations,
              isReaderPaneExpanded = isReaderPaneExpanded,
              chromeVisibilityProgress = { chromeVisibilityProgress.value },
              actions = topBarActions,
              showBottomDivider = isEInkMode && (settledScrollState?.canScrollBackward == true),
              progressPercent = if (isEInkMode) readerProgressPercent else null,
            )
          },
          snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
          containerColor = Color.Transparent,
          contentColor = Color.Unspecified,
        ) { paddingValues ->
          Box(modifier = Modifier.fillMaxSize()) {
            val layoutDirection = LocalLayoutDirection.current
            val sizeClass = LocalWindowSizeClass.current
            val isExpandedBreakpoint =
              sizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
            val readerContentMaxWidth =
              resolveReaderContentMaxWidth(
                isExpandedBreakpoint = isExpandedBreakpoint,
                isTwoPane = isTwoPane,
              )

            val topInset = paddingValues.calculateTopPadding()
            val panelBottomInset = readerActionsPanelBottomInset()
            val readerContentPadding =
              remember(topInset, panelBottomInset, isEInkMode) {
                PaddingValues(
                  top = topInset,
                  bottom =
                    panelBottomInset +
                      if (isEInkMode) E_INK_READER_STATUS_BAR_HEIGHT
                      else READER_ACTIONS_PANEL_COLLAPSED_HEIGHT,
                )
              }
            val startInset = paddingValues.calculateStartPadding(layoutDirection)
            val endInset = paddingValues.calculateEndPadding(layoutDirection)

            val mediaState =
              rememberReaderMediaState(
                state = state,
                playbackStateFlow = viewModel.playbackState,
                audioCallbacks = audioCallbacks,
                onEvent = dispatchEvent,
              )

            val pagerContentConfig =
              ReaderPagerContentConfig(
                initialPost = initialPost,
                isDarkTheme = isDarkTheme,
                themeVariant = effectiveThemeVariant,
                fromScreen = state.fromScreen,
                sharedElementScope = readerSharedScope,
                useRootAmbientLayer = useRootAmbientLayer,
                isFloatingPane = isFloatingPane,
                contentMaxWidth = readerContentMaxWidth,
                isExpandedBreakpoint = isExpandedBreakpoint,
                articleTtsVoiceId = state.articleTtsVoiceId,
                lastUsedHighlightColor = state.lastUsedHighlightColor,
              )

            val pagerContentCallbacks =
              remember(
                dispatchEvent,
                onImageClick,
                handleWatchVideo,
                audioCallbacks,
                readerContainerColorProvider,
              ) {
                ReaderPagerContentCallbacks(
                  onEvent = dispatchEvent,
                  onImageClick = onImageClick,
                  onWatchVideo = handleWatchVideo,
                  onResumeAudio = audioCallbacks.onResume,
                  scrimColorProvider = readerContainerColorProvider,
                )
              }

            val onEInkPreviousPage =
              remember(settledScrollState, coroutineScope) {
                {
                  val listState = settledScrollState
                  if (listState != null) {
                    coroutineScope.launch { listState.jumpScrollPage(forward = false) }
                  }
                }
              }
            val onEInkNextPage =
              remember(settledScrollState, coroutineScope) {
                {
                  val listState = settledScrollState
                  if (listState != null) {
                    coroutineScope.launch { listState.jumpScrollPage(forward = true) }
                  }
                }
              }
            val onEInkToggleChrome =
              remember(chromeScrollState, canToggleEInkChrome) {
                { if (canToggleEInkChrome) chromeScrollState.toggle() }
              }

            ReaderPagerContent(
              modifier =
                Modifier.eInkReaderTapZones(
                  enabled =
                    isEInkMode &&
                      !state.isPanelExpanded &&
                      !findState.isOpen &&
                      (eInkMode.tapToPage || canToggleEInkChrome),
                  tapToPage = eInkMode.tapToPage,
                  layoutDirection = layoutDirection,
                  onPreviousPage = onEInkPreviousPage,
                  onNextPage = onEInkNextPage,
                  onToggleChrome = onEInkToggleChrome,
                ),
              posts = posts,
              pagerHostState = pagerHostState,
              pageRegistry = pageRegistry,
              findState = findState,
              annotationsState = annotationsState,
              config = pagerContentConfig,
              mediaState = mediaState,
              callbacks = pagerContentCallbacks,
              resolvePage = { post -> pageViewModelFactory.invoke(post) },
              contentPadding = readerContentPadding,
              startInset = startInset,
              endInset = endInset,
            )

            if (state.isPanelExpanded) {
              Box(
                modifier =
                  Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                      detectTapGestures { dispatchEvent(ReaderEvent.CollapsePanel) }
                    }
                    .align(Alignment.BottomCenter)
              )
            }

            if (
              isEInkMode &&
                !state.isPanelExpanded &&
                isChromeVisible &&
                pagerHostState.effectivePageCount > 0 &&
                settledPost != null &&
                settledPageViewModel != null
            ) {
              val shareHandler = LocalShareHandler.current
              val linkCopiedLabel = stringResource(Res.string.shareLinkCopied)
              val settledShowFullArticle by
                settledPageViewModel.showFullArticle.collectAsStateWithLifecycle()
              val isVideo = settledPageViewModel.contentType is ReaderContentType.Video
              val bottomBarActions =
                remember(
                  pagerState,
                  pagerHostState.effectivePageCount,
                  settledPost.link,
                  settledPageViewModel,
                  linkHandler,
                  shareHandler,
                  snackbarHostState,
                  linkCopiedLabel,
                  handleWatchVideo,
                  dispatchEvent,
                  coroutineScope,
                ) {
                  EInkReaderBottomBarActions(
                    onPreviousArticle = {
                      coroutineScope.launch {
                        pagerState.scrollToPage((pagerState.currentPage - 1).coerceAtLeast(0))
                      }
                    },
                    onNextArticle = {
                      coroutineScope.launch {
                        val lastPage = (pagerHostState.effectivePageCount - 1).coerceAtLeast(0)
                        pagerState.scrollToPage((pagerState.currentPage + 1).coerceAtMost(lastPage))
                      }
                    },
                    onOpenInBrowser = {
                      coroutineScope.launch { linkHandler.openLink(settledPost.link) }
                    },
                    onShare = {
                      coroutineScope.launch {
                        if (shareHandler.share(settledPost.link) == ShareResult.CopiedToClipboard) {
                          snackbarHostState.showSnackbar(linkCopiedLabel)
                        }
                      }
                    },
                    onToggleFullArticle = { settledPageViewModel.toggleFullArticle() },
                    onWatchVideo = {
                      val videoType = settledPageViewModel.contentType as? ReaderContentType.Video
                      if (videoType != null) {
                        handleWatchVideo(videoType.videoUrl, false)
                      }
                    },
                    onOpenSettings = {
                      dispatchEvent(ReaderEvent.ShowPanelContent(ReaderPanelContent.Customizations))
                    },
                  )
                }

              EInkReaderBottomBar(
                currentPage = pagerState.currentPage,
                totalPageCount = pagerHostState.effectivePageCount,
                isVideo = isVideo,
                canLoadFullArticle = settledPageViewModel.canLoadFullArticle,
                showFullArticle = settledShowFullArticle,
                actions = bottomBarActions,
                modifier =
                  Modifier.align(Alignment.BottomCenter).padding(start = startInset, end = endInset),
              )
            }

            if (
              settledPost != null &&
                settledPageViewModel != null &&
                (!isEInkMode || state.isPanelExpanded)
            ) {
              val panelAppearance =
                ReaderPanelAppearance(
                  isParentThemeDark = isParentThemeDark,
                  isDarkTheme = isDarkTheme,
                  isSharedChromeEnabled = isReaderSharedChromeEnabled,
                  overriddenDarkColorScheme = overriddenDarkColorScheme,
                  customizationsState =
                    ReaderCustomizationsState(
                      selectedFont = effectiveReaderFont,
                      appFont = effectiveAppFont,
                      selectedThemeVariant = effectiveThemeVariant,
                      fontScaleFactor = effectiveFontScaleFactor,
                      fontLineHeightFactor = effectiveLineHeightScaleFactor,
                      isSubscribed = state.isSubscribed,
                    ),
                )

              ReaderActionsPanelHost(
                modifier =
                  Modifier.align(Alignment.BottomCenter)
                    .padding(start = startInset, end = endInset),
                settledPost = settledPost,
                settledPageViewModel = settledPageViewModel,
                isHeroVisible = pageRegistry.isPodcastHeroVisible(settledPost.id),
                panelContent = state.panelContent,
                appearance = panelAppearance,
                mediaState = mediaState,
                articleTtsVoiceId = state.articleTtsVoiceId,
                onWatchVideo = handleWatchVideo,
                onEvent = dispatchEvent,
              )
            }

            ReaderAnnotationsSheetHost(
              annotationsState = annotationsState,
              settledPost = settledPost,
              settledPageViewModel = settledPageViewModel,
              annotationsContext = settledAnnotationsContext,
              exportFormat = state.markdownExportFormat,
              isDarkTheme = isDarkTheme,
              exporter = viewModel.markdownAnnotationsExporter,
              onExportFormatChange = { format ->
                dispatchEvent(ReaderEvent.UpdateMarkdownExportFormat(format))
              },
            )

            ReaderHighlightEditorHost(
              annotationsState = annotationsState,
              settledPageViewModel = settledPageViewModel,
              isDarkTheme = isDarkTheme,
              onUpdateLastUsedHighlightColor = { color ->
                dispatchEvent(ReaderEvent.UpdateLastUsedHighlightColor(color))
              },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun rememberWatchVideoHandler(onPauseAudio: () -> Unit): (String, Boolean) -> Unit {
  val linkHandler = LocalLinkHandler.current
  val videoPlayer = LocalVideoPlayer.current
  val coroutineScope = rememberCoroutineScope()
  return remember(videoPlayer, linkHandler, onPauseAudio, coroutineScope) {
    { url, isDirect ->
      if (isDirect || UrlUtils.isDirectVideoUrl(url)) {
        onPauseAudio()
        videoPlayer.play(url)
      } else {
        coroutineScope.launch { linkHandler.openLink(url) }
      }
    }
  }
}

internal fun resolveReaderContentMaxWidth(isExpandedBreakpoint: Boolean, isTwoPane: Boolean): Dp =
  if (!isTwoPane && isExpandedBreakpoint) {
    960.dp
  } else {
    700.dp
  }
