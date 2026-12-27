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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.paging.LoadState.NotLoading
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.window.core.layout.WindowSizeClass
import com.mikepenz.markdown.compose.components.markdownComponents
import com.mikepenz.markdown.model.State
import dev.sasikanth.rss.reader.app.LocalIsFloatingPane
import dev.sasikanth.rss.reader.app.LocalSnackbarHostState
import dev.sasikanth.rss.reader.app.ReaderNavIcon
import dev.sasikanth.rss.reader.app.foldablePaneSurfaceColor
import dev.sasikanth.rss.reader.commands.AppCommand
import dev.sasikanth.rss.reader.commands.CommandHandler
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.PostHighlight
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import dev.sasikanth.rss.reader.data.repository.AppFont
import dev.sasikanth.rss.reader.markdown.ReaderFindPresentation
import dev.sasikanth.rss.reader.markdown.ReaderMarkdownTable
import dev.sasikanth.rss.reader.markdown.SafeMarkdownCheckBox
import dev.sasikanth.rss.reader.markdown.SafeMarkdownHeader
import dev.sasikanth.rss.reader.markdown.SafeMarkdownHighlightedCodeBlock
import dev.sasikanth.rss.reader.markdown.SafeMarkdownHighlightedCodeFence
import dev.sasikanth.rss.reader.markdown.SafeMarkdownParagraph
import dev.sasikanth.rss.reader.markdown.SafeMarkdownText
import dev.sasikanth.rss.reader.markdown.safeUnescapedTextInNode
import dev.sasikanth.rss.reader.media.ui.MediaPlaybackActions
import dev.sasikanth.rss.reader.media.ui.MediaSeekConfig
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.platform.LocalVideoPlayer
import dev.sasikanth.rss.reader.reader.ReaderContentType
import dev.sasikanth.rss.reader.reader.ReaderEvent
import dev.sasikanth.rss.reader.reader.ReaderPanelContent
import dev.sasikanth.rss.reader.reader.ReaderViewModel
import dev.sasikanth.rss.reader.reader.find.ReaderFindDocument
import dev.sasikanth.rss.reader.reader.find.ReaderFindResults
import dev.sasikanth.rss.reader.reader.find.resolveViewportInitialMatchIndex
import dev.sasikanth.rss.reader.reader.page.ReaderPageViewModel
import dev.sasikanth.rss.reader.reader.page.ui.ArticleTtsActions
import dev.sasikanth.rss.reader.reader.page.ui.ArticleTtsState
import dev.sasikanth.rss.reader.reader.page.ui.ReaderFindScrollRequest
import dev.sasikanth.rss.reader.reader.page.ui.ReaderHighlightActions
import dev.sasikanth.rss.reader.reader.page.ui.ReaderHighlightScrollRequest
import dev.sasikanth.rss.reader.reader.page.ui.ReaderPage
import dev.sasikanth.rss.reader.reader.page.ui.ReaderPageAnnotationsContext
import dev.sasikanth.rss.reader.reader.page.ui.ReaderPageFindContext
import dev.sasikanth.rss.reader.reader.page.ui.ReaderPageHostCallbacks
import dev.sasikanth.rss.reader.reader.page.ui.ReaderPagePostActions
import dev.sasikanth.rss.reader.reader.page.ui.ReaderSearchAndHighlightState
import dev.sasikanth.rss.reader.reader.resolveDynamicThemeSeedUrl
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.CollapseContent
import dev.sasikanth.rss.reader.resources.icons.ExpandContent
import dev.sasikanth.rss.reader.resources.icons.Notes
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.Search
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.share.LocalShareHandler
import dev.sasikanth.rss.reader.share.ShareResult
import dev.sasikanth.rss.reader.ui.AmbientSourceEntry
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalAppAmbientBackdropController
import dev.sasikanth.rss.reader.ui.LocalDynamicColorState
import dev.sasikanth.rss.reader.ui.LocalEdgeFadeSurfaceColor
import dev.sasikanth.rss.reader.ui.LocalNavAnimatedContentScopeOrNull
import dev.sasikanth.rss.reader.ui.LocalSeedColorExtractor
import dev.sasikanth.rss.reader.ui.LocalSharedTransitionScope
import dev.sasikanth.rss.reader.ui.ReaderInitialAppearance
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.ui.getOverriddenColorScheme
import dev.sasikanth.rss.reader.ui.rememberFloatingBottomBarSharedTransition
import dev.sasikanth.rss.reader.ui.rememberReaderTopBarOverlayModifier
import dev.sasikanth.rss.reader.ui.systemDynamicColorScheme
import dev.sasikanth.rss.reader.ui.toFontFamily
import dev.sasikanth.rss.reader.ui.toSharedElementScope
import dev.sasikanth.rss.reader.ui.typography
import dev.sasikanth.rss.reader.utils.CollectItemTransition
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.LocalAmoledSetting
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.LocalShortcutDispatcher
import dev.sasikanth.rss.reader.utils.LocalWindowSizeClass
import dev.sasikanth.rss.reader.utils.PerformHapticOnPageChange
import dev.sasikanth.rss.reader.utils.ShortcutHandler
import dev.sasikanth.rss.reader.utils.ShortcutScope
import dev.sasikanth.rss.reader.utils.hasAnyShortcutModifierPressed
import dev.sasikanth.rss.reader.utils.matchesPrimaryShortcut
import dev.sasikanth.rss.reader.utils.toClipEntry
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.intellij.markdown.MarkdownTokenTypes
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.articleTtsNoContent
import twine.shared.generated.resources.buttonClose
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.highlightCopied
import twine.shared.generated.resources.highlightSaved
import twine.shared.generated.resources.highlightsExportCopied
import twine.shared.generated.resources.highlightsExportFailed
import twine.shared.generated.resources.highlightsExportSuccess
import twine.shared.generated.resources.notesTitle
import twine.shared.generated.resources.readerCollapseScreen
import twine.shared.generated.resources.readerExpandScreen
import twine.shared.generated.resources.readerFindInArticle

@OptIn(ExperimentalComposeUiApi::class, FlowPreview::class)
@Composable
internal fun ReaderScreen(
  viewModel: ReaderViewModel,
  pageViewModelFactory: @Composable (ResolvedPost) -> ReaderPageViewModel,
  onBack: () -> Unit,
  openPaywall: () -> Unit,
  onImageClick: (ImageClickEvent) -> Unit,
  toggleLightStatusBar: (Boolean) -> Unit,
  toggleLightNavBar: (Boolean) -> Unit,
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
  val noContentLabel = stringResource(Res.string.articleTtsNoContent)
  val handleWatchVideo = rememberWatchVideoHandler(onPauseAudio = viewModel::pauseAudio)
  val seedColorExtractor = LocalSeedColorExtractor.current
  val appDynamicColorState = LocalDynamicColorState.current
  val ambientBackdropController = LocalAppAmbientBackdropController.current
  val isFloatingPane = LocalIsFloatingPane.current
  val isUnexpandedFloatingPane = isFloatingPane && !isReaderPaneExpanded
  val useRootAmbientLayer = !isTwoPane && !isFloatingPane && ambientBackdropController != null
  val shouldBlockImage = LocalBlockImage.current
  val podcastHeroVisibility = remember { mutableStateMapOf<String, Boolean>() }
  val pageBackdropVisibilityProviders = remember { mutableStateMapOf<String, () -> Float>() }
  val pageScrollStates = remember { mutableStateMapOf<String, LazyListState>() }
  val enrichedPodcastArtworkUrls = remember { mutableStateMapOf<String, String>() }
  val pageFindContexts = remember { mutableStateMapOf<String, ReaderPageFindContext>() }
  val pageAnnotationsContexts = remember {
    mutableStateMapOf<String, ReaderPageAnnotationsContext>()
  }
  val clipboard = LocalClipboard.current
  val shareHandler = LocalShareHandler.current
  val readerOwnerToken = remember { Any() }
  var isFindOpen by remember { mutableStateOf(false) }
  var showAnnotationsSheet by remember { mutableStateOf(false) }
  var editingHighlight by remember { mutableStateOf<PostHighlight?>(null) }
  var autoFocusEditingNote by remember { mutableStateOf(false) }
  var pendingJumpHighlightId by rememberSaveable { mutableStateOf(state.initialHighlightId) }
  var pendingJumpPostId by rememberSaveable {
    mutableStateOf<String?>(if (state.initialHighlightId != null) state.activePostId else null)
  }
  var highlightScrollToken by remember { mutableLongStateOf(0L) }
  var highlightScrollRequest by remember { mutableStateOf<ReaderHighlightScrollRequest?>(null) }
  val highlightSavedLabel = stringResource(Res.string.highlightSaved)
  val highlightCopiedLabel = stringResource(Res.string.highlightCopied)
  val exportCopiedLabel = stringResource(Res.string.highlightsExportCopied)
  val exportSuccessLabel = stringResource(Res.string.highlightsExportSuccess)
  val exportFailedLabel = stringResource(Res.string.highlightsExportFailed)
  val findQueryState = rememberTextFieldState()
  var findFocusRequestTick by remember { mutableIntStateOf(0) }
  var activeFindMatchIndex by remember { mutableIntStateOf(-1) }
  var findViewportAnchorLazyIndex by remember { mutableIntStateOf(0) }
  var findScrollToken by remember { mutableLongStateOf(0L) }
  var findScrollRequest by remember { mutableStateOf<ReaderFindScrollRequest?>(null) }
  var extractedSeedVersion by remember { mutableIntStateOf(0) }
  val failedSeedUrls = remember { mutableSetOf<String>() }
  val inFlightSeedUrls = remember { mutableSetOf<String>() }

  val resolveSeedSync: (ResolvedPost?) -> ReaderSeedResolution = { post ->
    if (post == null) {
      ReaderSeedResolution.Pending
    } else if (post.seedColor != null) {
      ReaderSeedResolution.Resolved(Color(post.seedColor!!))
    } else {
      val seedUrl =
        post.resolveDynamicThemeSeedUrl(enrichedCoverArtUrl = enrichedPodcastArtworkUrls[post.id])
      if (seedUrl.isNullOrBlank()) {
        ReaderSeedResolution.Resolved(null)
      } else {
        val cached = seedColorExtractor.cachedSeedColor(url = seedUrl)
        if (cached != null) {
          ReaderSeedResolution.Resolved(cached)
        } else if (seedUrl in failedSeedUrls) {
          ReaderSeedResolution.Resolved(null)
        } else {
          if (inFlightSeedUrls.add(seedUrl)) {
            coroutineScope.launch {
              try {
                val extracted = seedColorExtractor.calculateSeedColor(url = seedUrl)
                if (extracted == null) {
                  failedSeedUrls.add(seedUrl)
                }
                extractedSeedVersion++
              } finally {
                inFlightSeedUrls.remove(seedUrl)
              }
            }
          }
          ReaderSeedResolution.Pending
        }
      }
    }
  }

  val readerLinkHandler = remember {
    object : UriHandler {
      override fun openUri(uri: String) {
        coroutineScope.launch { linkHandler.openLink(uri) }
      }
    }
  }
  val initialPostIndex = remember { state.activePostIndex }
  val initialPostId = remember { state.activePostId }
  var initialPageRestored by rememberSaveable { mutableStateOf(false) }
  var initialTargetPage by rememberSaveable { mutableStateOf<Int?>(null) }
  val targetInitialPage = initialTargetPage ?: initialPostIndex
  val effectivePageCount =
    resolveEffectiveReaderPageCount(
      pagedItemCount = posts.itemCount,
      initialPostIndex = initialPostIndex,
      hasInitialPost = initialPost != null,
    )
  val pagerState = rememberPagerState(initialPage = state.activePostIndex) { effectivePageCount }
  val exitScreen by viewModel.exitScreen.collectAsStateWithLifecycle(false)
  val navTransition = LocalNavAnimatedContentScopeOrNull.current?.transition
  val sharedTransitionScope = LocalSharedTransitionScope.current
  var hasInitialTransitionSettled by remember { mutableStateOf(false) }
  var anchoredPostId by rememberSaveable {
    mutableStateOf(initialPostId.takeIf { it.isNotBlank() })
  }
  var isReanchoringPager by remember { mutableStateOf(false) }
  LaunchedEffect(posts.itemCount) {
    if (!initialPageRestored && posts.itemCount > 0) {
      if (!pagerState.isScrollInProgress) {
        val targetPage =
          resolveInitialReaderPage(
            initialPostIndex = initialPostIndex,
            initialPostId = initialPostId,
            itemCount = posts.itemCount,
            peekPostId = { index -> runCatching { posts.peek(index) }.getOrNull()?.id },
          )
        initialTargetPage = targetPage
        if (pagerState.currentPage != targetPage) {
          pagerState.scrollToPage(targetPage)
        }
      } else {
        anchoredPostId = runCatching { posts.peek(pagerState.currentPage) }.getOrNull()?.id
      }
      initialPageRestored = true
    }
  }

  LaunchedEffect(
    navTransition,
    sharedTransitionScope,
    isUnexpandedFloatingPane,
    isTwoPane,
    pagerState,
  ) {
    if (!hasInitialTransitionSettled) {
      if (isUnexpandedFloatingPane || isTwoPane) {
        withTimeoutOrNull(300.milliseconds) {
          snapshotFlow { pagerState.isScrollInProgress }.first { it }
        }
      } else if (navTransition != null && navTransition.isTransitioning) {
        snapshotFlow {
            (!navTransition.isTransitioning && sharedTransitionScope?.isTransitionActive != true) ||
              pagerState.isScrollInProgress
          }
          .first { it }
      } else {
        withTimeoutOrNull(300.milliseconds) {
          snapshotFlow {
              (navTransition != null && navTransition.isTransitioning) ||
                sharedTransitionScope?.isTransitionActive == true ||
                pagerState.isScrollInProgress
            }
            .first { it }
        }
        if (
          (navTransition?.isTransitioning == true ||
            sharedTransitionScope?.isTransitionActive == true) && !pagerState.isScrollInProgress
        ) {
          snapshotFlow {
              (navTransition?.isTransitioning != true &&
                sharedTransitionScope?.isTransitionActive != true) || pagerState.isScrollInProgress
            }
            .first { it }
        }
      }
      hasInitialTransitionSettled = true
    }
  }

  SideEffect(hasInitialTransitionSettled) {
    if (hasInitialTransitionSettled) {
      viewModel.dispatch(ReaderEvent.OnInitialTransitionSettled)
    }
  }

  LaunchedEffect(pagerState, posts) {
    launch {
      snapshotFlow { pagerState.settledPage }
        .collect { page ->
          if (!initialPageRestored) return@collect
          val postAtPage = runCatching { posts.peek(page) }.getOrNull() ?: return@collect
          if (
            anchoredPostId == initialPostId &&
              page == initialTargetPage &&
              postAtPage.id != initialPostId
          ) {
            return@collect
          }
          anchoredPostId = postAtPage.id
        }
    }

    launch {
      snapshotFlow {
          val page = pagerState.currentPage
          Triple(page, posts.itemCount, runCatching { posts.peek(page) }.getOrNull()?.id)
        }
        .collect { (page, itemCount, postIdAtPage) ->
          val anchor = anchoredPostId
          if (
            !initialPageRestored ||
              anchor == null ||
              postIdAtPage == null ||
              postIdAtPage == anchor ||
              pagerState.isScrollInProgress
          ) {
            return@collect
          }

          val anchorIndex =
            posts.indexOfPostNear(postId = anchor, page = page, itemCount = itemCount)
              ?: posts.indexOfPost(postId = anchor, itemCount = itemCount)
          if (anchorIndex != null && anchorIndex != page) {
            isReanchoringPager = true
            try {
              if (anchor == initialPostId) {
                initialTargetPage = anchorIndex
              }
              pagerState.scrollToPage(anchorIndex)
            } finally {
              isReanchoringPager = false
            }
          }
        }
    }

    // Publish the active post from the settled page rather than per-page visibility:
    // onVisibilityChanged ignores parent clipping, so in a split layout the pager's
    // beyond-viewport neighbor overlaps the list pane and falsely reports as visible.
    // The debounce keeps the initial page-restore scroll from publishing page 0.
    launch {
      snapshotFlow { pagerState.settledPage to posts.itemCount }
        .debounce(250.milliseconds)
        .collect { (page, itemCount) ->
          if (page in 0 until itemCount) {
            val readerPost = runCatching { posts.peek(page) }.getOrNull()
            if (readerPost != null) {
              viewModel.dispatch(ReaderEvent.PostPageChanged(page, readerPost))
            }
          }
        }
    }
  }

  val effectiveThemeVariant =
    if (state.hasLoadedAppearanceSettings || initialAppearance == null) {
      state.selectedThemeVariant
    } else {
      initialAppearance.themeVariant
    }
  val effectiveAppFont =
    if (state.hasLoadedAppearanceSettings || initialAppearance == null) {
      state.appFont
    } else {
      initialAppearance.appFont
    }
  val effectiveReaderFont: AppFont? =
    if (state.hasLoadedAppearanceSettings || initialAppearance == null) {
      state.selectedReaderFont
    } else {
      initialAppearance.readerFont
    }
  val effectiveFontScaleFactor =
    if (state.hasLoadedAppearanceSettings || initialAppearance == null) {
      state.readerFontScaleFactor
    } else {
      initialAppearance.fontScaleFactor
    }
  val effectiveLineHeightScaleFactor =
    if (state.hasLoadedAppearanceSettings || initialAppearance == null) {
      state.readerLineHeightScaleFactor
    } else {
      initialAppearance.lineHeightScaleFactor
    }

  val currentOnUserInteracted by rememberUpdatedState(onUserInteract)
  var hasPromotedAutoSelected by remember(initialPostId) { mutableStateOf(!isAutoSelected) }
  val promoteAutoSelected = {
    if (!hasPromotedAutoSelected) {
      hasPromotedAutoSelected = true
      viewModel.dispatch(ReaderEvent.OnUserInteracted)
      currentOnUserInteracted()
    }
  }

  LaunchedEffect(promoteAutoSelectedTick, isAutoSelected) {
    if (isAutoSelected && promoteAutoSelectedTick > 0) {
      promoteAutoSelected()
    }
  }

  LaunchedEffect(
    pagerState.currentPage,
    targetInitialPage,
    initialPageRestored,
    isAutoSelected,
    isReanchoringPager,
  ) {
    if (
      isAutoSelected &&
        initialPageRestored &&
        !isReanchoringPager &&
        pagerState.currentPage != targetInitialPage
    ) {
      promoteAutoSelected()
    }
  }

  val isDynamicColorEnabled = effectiveThemeVariant == ThemeVariant.Dynamic
  val isSettledPostLoaded by
    remember(pagerState, posts, initialPost, targetInitialPage) {
      derivedStateOf {
        resolveReaderPagePost(
          page = pagerState.settledPage,
          pagedItemCount = posts.itemCount,
          getPagedPost = { index -> runCatching { posts.peek(index) }.getOrNull() },
          initialPost = initialPost,
          targetInitialPage = targetInitialPage,
        ) != null
      }
    }

  LaunchedEffect(
    pagerState,
    posts,
    initialPost,
    targetInitialPage,
    isDynamicColorEnabled,
    shouldBlockImage,
    hasInitialTransitionSettled,
    enrichedPodcastArtworkUrls.size,
  ) {
    if (!isDynamicColorEnabled || shouldBlockImage) return@LaunchedEffect

    snapshotFlow {
        val itemCount = posts.itemCount
        val settledPage = pagerState.settledPage
        val loaded = runCatching { posts.peek(settledPage) }.getOrNull() != null
        Triple(settledPage, itemCount, loaded)
      }
      .distinctUntilChanged()
      .collect { (settledPage, itemCount, _) ->
        val postsToWarm =
          if (itemCount == 0) {
            listOfNotNull(initialPost)
          } else {
            val pageRange =
              if (hasInitialTransitionSettled) {
                (settledPage - 1).coerceAtLeast(0)..(settledPage + 1).coerceAtMost(itemCount - 1)
              } else {
                settledPage.coerceIn(0, itemCount - 1)..settledPage.coerceIn(0, itemCount - 1)
              }
            pageRange.mapNotNull { page ->
              resolveReaderPagePost(
                page = page,
                pagedItemCount = itemCount,
                getPagedPost = { index -> runCatching { posts.peek(index) }.getOrNull() },
                initialPost = initialPost,
                targetInitialPage = targetInitialPage,
              )
            }
          }

        for (post in postsToWarm) {
          if (post.seedColor == null) {
            val seedUrl =
              post.resolveDynamicThemeSeedUrl(
                enrichedCoverArtUrl = enrichedPodcastArtworkUrls[post.id]
              )
            if (
              !seedUrl.isNullOrBlank() &&
                seedColorExtractor.cachedSeedColor(url = seedUrl) == null &&
                seedUrl !in failedSeedUrls &&
                inFlightSeedUrls.add(seedUrl)
            ) {
              launch {
                try {
                  val calculated = seedColorExtractor.calculateSeedColor(url = seedUrl)
                  if (calculated == null) {
                    failedSeedUrls.add(seedUrl)
                  }
                  extractedSeedVersion++
                } finally {
                  inFlightSeedUrls.remove(seedUrl)
                }
              }
            }
          }
        }
      }
  }

  pagerState.CollectItemTransition(
    effectivePageCount,
    isSettledPostLoaded,
    isDynamicColorEnabled,
    shouldBlockImage,
    extractedSeedVersion,
    enrichedPodcastArtworkUrls.size,
    ambientBackdropController,
    itemProvider = { index ->
      if (shouldBlockImage || index !in 0 until effectivePageCount) {
        null
      } else {
        resolveReaderPagePost(
          page = index,
          pagedItemCount = posts.itemCount,
          getPagedPost = { itemIndex -> runCatching { posts.peek(itemIndex) }.getOrNull() },
          initialPost = initialPost,
          targetInitialPage = targetInitialPage,
        )
      }
    },
  ) { fromItem, toItem, offset ->
    if (!isDynamicColorEnabled || shouldBlockImage) return@CollectItemTransition

    val isSettled =
      fromItem == toItem || offset <= Constants.EPSILON || offset >= 1f - Constants.EPSILON
    if (isSettled) {
      val targetItem = if (offset >= 1f - Constants.EPSILON) toItem else fromItem
      when (val resolution = resolveSeedSync(targetItem)) {
        ReaderSeedResolution.Pending -> Unit
        is ReaderSeedResolution.Resolved -> {
          if (ambientBackdropController != null) {
            ambientBackdropController.updateReaderSeedTransition(
              fromSeedColor = resolution.color,
              toSeedColor = resolution.color,
              progress = 0f,
            )
          } else {
            appDynamicColorState.animateTo(resolution.color)
          }
        }
      }
    } else {
      val fromResolution = resolveSeedSync(fromItem)
      val toResolution = resolveSeedSync(toItem)
      val fallback = ambientBackdropController?.lastReaderSeedColor
      val fromColor = (fromResolution as? ReaderSeedResolution.Resolved)?.color ?: fallback
      val toColor = (toResolution as? ReaderSeedResolution.Resolved)?.color ?: fromColor

      if (ambientBackdropController != null) {
        ambientBackdropController.updateReaderSeedTransition(
          fromSeedColor = fromColor,
          toSeedColor = toColor,
          progress = offset,
        )
      } else {
        appDynamicColorState.animate(
          fromSeedColor = fromColor,
          toSeedColor = toColor,
          progress = offset,
        )
      }
    }
  }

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

  NavigationBackHandler(
    state = rememberNavigationEventState(NavigationEventInfo.None),
    isBackEnabled = state.isPanelExpanded,
  ) {
    when (val panel = state.panelContent) {
      is ReaderPanelContent.SleepTimer if panel.openedFromPlayer -> {
        viewModel.dispatch(
          ReaderEvent.ShowPanelContent(ReaderPanelContent.Player(panel.targetPostId))
        )
      }
      else -> viewModel.dispatch(ReaderEvent.CollapsePanel)
    }
  }

  val closeFindInArticle = {
    isFindOpen = false
    findQueryState.clearText()
    activeFindMatchIndex = -1
    findScrollRequest = null
  }

  NavigationBackHandler(
    state = rememberNavigationEventState(NavigationEventInfo.None),
    isBackEnabled = isFindOpen,
  ) {
    closeFindInArticle()
  }

  val isParentThemeDark = AppTheme.isDark
  val isDarkTheme =
    remember(effectiveThemeVariant, isParentThemeDark) {
      effectiveThemeVariant.isDark(isParentThemeDark)
    }

  SideEffect(isDarkTheme, isFloatingPane) {
    if (!isFloatingPane) {
      toggleLightStatusBar(!isDarkTheme)
      toggleLightNavBar(!isDarkTheme)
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

  CompositionLocalProvider(
    LocalUriHandler provides readerLinkHandler,
    LocalSnackbarHostState provides snackbarHostState,
  ) {
    val sourceColorScheme = AppTheme.colorScheme
    val systemDynamicColors =
      if (effectiveThemeVariant == ThemeVariant.SystemDynamic) {
        systemDynamicColorScheme(isDarkTheme)
      } else {
        null
      }
    val overriddenColorScheme =
      remember(effectiveThemeVariant, isDarkTheme, sourceColorScheme, systemDynamicColors) {
        systemDynamicColors ?: effectiveThemeVariant.getOverriddenColorScheme(isDarkTheme)
      }

    val darkAppColorScheme = appDynamicColorState.darkAppColorScheme
    val systemDynamicDarkColors =
      if (effectiveThemeVariant == ThemeVariant.SystemDynamic) {
        systemDynamicColorScheme(true)
      } else {
        null
      }
    val overriddenDarkColorScheme =
      remember(effectiveThemeVariant, darkAppColorScheme, systemDynamicDarkColors) {
        systemDynamicDarkColors ?: effectiveThemeVariant.getOverriddenColorScheme(true)
      }

    AppTheme(
      useDarkTheme = isDarkTheme,
      typography = typography,
      overriddenColorScheme = overriddenColorScheme,
    ) {
      val settledPost =
        if (effectivePageCount > 0 && pagerState.settledPage in 0 until effectivePageCount) {
          resolveReaderPagePost(
            page = pagerState.settledPage,
            pagedItemCount = posts.itemCount,
            getPagedPost = { index -> runCatching { posts.peek(index) }.getOrNull() },
            initialPost = initialPost,
            targetInitialPage = targetInitialPage,
          )
        } else {
          null
        }
      val settledPageViewModel = settledPost?.let { pageViewModelFactory.invoke(it) }

      val settledFindContext = settledPost?.id?.let { pageFindContexts[it] }
      val settledAnnotationsContext = settledPost?.id?.let { pageAnnotationsContexts[it] }
      val settledHasAnnotations =
        settledAnnotationsContext != null &&
          (settledAnnotationsContext.highlights.isNotEmpty() ||
            !settledAnnotationsContext.postNote?.note.isNullOrBlank())

      LaunchedEffect(
        pendingJumpHighlightId,
        pendingJumpPostId,
        settledPost?.id,
        settledAnnotationsContext?.resolvedTargetsById,
      ) {
        val jumpId = pendingJumpHighlightId ?: return@LaunchedEffect
        val postId = settledPost?.id ?: return@LaunchedEffect
        if (postId != pendingJumpPostId) return@LaunchedEffect
        val target = settledAnnotationsContext?.resolvedTargetsById?.get(jumpId)
        if (target != null) {
          highlightScrollRequest =
            ReaderHighlightScrollRequest(
              token = ++highlightScrollToken,
              highlightId = jumpId,
              target = target,
            )
          pendingJumpHighlightId = null
          pendingJumpPostId = null
        }
      }

      var lastFindPostId by remember { mutableStateOf<String?>(null) }
      LaunchedEffect(settledPost?.id) {
        val nextId = settledPost?.id
        if (lastFindPostId != null && lastFindPostId != nextId) {
          if (isFindOpen) {
            closeFindInArticle()
          }
          editingHighlight = null
          showAnnotationsSheet = false
          highlightScrollRequest = null
        }
        lastFindPostId = nextId
      }

      val findDocument by
        produceState(
          initialValue = ReaderFindDocument.Empty,
          isFindOpen,
          settledFindContext?.postId,
          settledFindContext?.displayTitle,
          settledFindContext?.bylineText,
          settledFindContext?.markdownContentState,
          shouldBlockImage,
        ) {
          val context = settledFindContext
          val successState = context?.markdownContentState as? State.Success
          value =
            if (!isFindOpen || context == null) {
              ReaderFindDocument.Empty
            } else {
              withContext(Dispatchers.Default) {
                ReaderFindDocument.build(
                  displayTitle = context.displayTitle,
                  bylineText = context.bylineText,
                  markdownNode = successState?.node,
                  markdownContent = successState?.content.orEmpty(),
                  blockImages = shouldBlockImage,
                )
              }
            }
        }

      val findQueryText = findQueryState.text.toString()
      LaunchedEffect(findQueryText, isFindOpen) {
        if (isFindOpen && findQueryText.isEmpty()) {
          findViewportAnchorLazyIndex =
            settledFindContext?.firstVisibleLazyIndexProvider?.invoke() ?: 0
        }
      }

      val findResults by
        produceState(
          initialValue = ReaderFindResults.Empty,
          isFindOpen,
          findDocument,
          findQueryText,
        ) {
          value =
            if (!isFindOpen || findQueryText.isEmpty() || findDocument.leaves.isEmpty()) {
              ReaderFindResults.Empty
            } else {
              withContext(Dispatchers.Default) { findDocument.search(findQueryText) }
            }
        }

      LaunchedEffect(findResults, isFindOpen) {
        if (!isFindOpen || findResults.matches.isEmpty()) {
          activeFindMatchIndex = -1
          findScrollRequest = null
        } else {
          val resolveIndex = settledFindContext?.resolveLazyIndex ?: { 0 }
          val initialIndex =
            resolveViewportInitialMatchIndex(
              matches = findResults.matches,
              resolveLazyIndex = resolveIndex,
              anchorLazyIndex = findViewportAnchorLazyIndex,
            )
          activeFindMatchIndex = initialIndex
          val match = findResults.matches.getOrNull(initialIndex)
          if (match != null) {
            findScrollRequest = ReaderFindScrollRequest(token = ++findScrollToken, match = match)
          }
        }
      }

      val stepFindMatch: (Int) -> Unit = { delta ->
        val matches = findResults.matches
        if (matches.isNotEmpty()) {
          val nextIndex =
            if (activeFindMatchIndex in matches.indices) {
              (activeFindMatchIndex + delta + matches.size) % matches.size
            } else {
              0
            }
          activeFindMatchIndex = nextIndex
          findScrollRequest =
            ReaderFindScrollRequest(token = ++findScrollToken, match = matches[nextIndex])
        }
      }

      val openFindInArticle: () -> Boolean = {
        if (settledPost != null) {
          promoteAutoSelected()
          if (!isFindOpen) {
            findViewportAnchorLazyIndex =
              settledFindContext?.firstVisibleLazyIndexProvider?.invoke() ?: 0
            isFindOpen = true
          }
          findFocusRequestTick++
          if (state.isPanelExpanded) {
            viewModel.dispatch(ReaderEvent.CollapsePanel)
          }
          true
        } else {
          false
        }
      }

      val passiveFindHighlightColor =
        AppTheme.colorScheme.settledPrimary.copy(alpha = if (isDarkTheme) 0.22f else 0.18f)
      val activeFindHighlightColor =
        AppTheme.colorScheme.settledPrimary.copy(alpha = if (isDarkTheme) 0.48f else 0.36f)
      val settledFindPresentation =
        remember(
          isFindOpen,
          findResults,
          activeFindMatchIndex,
          passiveFindHighlightColor,
          activeFindHighlightColor,
        ) {
          if (!isFindOpen || findResults.matches.isEmpty()) {
            null
          } else {
            ReaderFindPresentation(
              results = findResults,
              activeMatchIndex = activeFindMatchIndex,
              passiveHighlightColor = passiveFindHighlightColor,
              activeHighlightColor = activeFindHighlightColor,
              onActiveMatchBoundsMeasured = {},
            )
          }
        }

      val toggleCurrentBookmark: () -> Boolean = {
        if (settledPost != null) {
          viewModel.dispatch(
            ReaderEvent.TogglePostBookmark(
              postId = settledPost.id,
              currentBookmarkStatus = settledPost.bookmarked,
            )
          )
          true
        } else {
          false
        }
      }
      val toggleCurrentRead: () -> Boolean = {
        if (settledPost != null) {
          if (settledPageViewModel?.contentType is ReaderContentType.Podcast) {
            viewModel.dispatch(
              ReaderEvent.TogglePostReadStatus(
                postId = settledPost.id,
                currentReadStatus = settledPost.read,
              )
            )
          } else {
            viewModel.dispatch(ReaderEvent.OnMarkAsUnread(postId = settledPost.id))
          }
          true
        } else {
          false
        }
      }
      val openCurrentInBrowser: () -> Boolean = {
        if (settledPost != null) {
          coroutineScope.launch { linkHandler.openLink(settledPost.link) }
          true
        } else {
          false
        }
      }
      val toggleReaderSettingsPanel: () -> Boolean = {
        val nextPanel =
          if (state.panelContent == ReaderPanelContent.Customizations) {
            ReaderPanelContent.Actions
          } else {
            ReaderPanelContent.Customizations
          }
        viewModel.dispatch(ReaderEvent.ShowPanelContent(nextPanel))
        true
      }
      val toggleCurrentFullArticle: () -> Boolean = {
        if (settledPageViewModel != null) {
          settledPageViewModel.toggleFullArticle()
          true
        } else {
          false
        }
      }
      val scrollCurrentArticle: (Boolean) -> Boolean = { forward ->
        val listState = settledPost?.id?.let { pageScrollStates[it] }
        if (listState != null) {
          val viewportHeight =
            (listState.layoutInfo.viewportEndOffset - listState.layoutInfo.viewportStartOffset)
              .toFloat()
          val delta = viewportHeight * 0.85f * (if (forward) 1f else -1f)
          if (delta != 0f) {
            coroutineScope.launch { listState.animateScrollBy(delta) }
          }
          true
        } else {
          false
        }
      }

      CommandHandler { command ->
        when (command) {
          AppCommand.ReaderNextPost -> {
            coroutineScope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
            true
          }
          AppCommand.ReaderPreviousPost -> {
            coroutineScope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
            true
          }
          AppCommand.ReaderToggleBookmark -> toggleCurrentBookmark()
          AppCommand.ReaderToggleRead -> toggleCurrentRead()
          AppCommand.ReaderOpenInBrowser -> openCurrentInBrowser()
          AppCommand.ReaderToggleSettings -> toggleReaderSettingsPanel()
          AppCommand.ReaderToggleFullArticle -> toggleCurrentFullArticle()
          AppCommand.ReaderFindInArticle -> openFindInArticle()
          else -> false
        }
      }

      val toggleAudioPlayback: () -> Boolean = {
        val playback = viewModel.playbackState.value
        when {
          settledPost != null &&
            settledPageViewModel != null &&
            settledPageViewModel.contentType is ReaderContentType.Podcast &&
            settledPageViewModel.audioPlayer.isAvailable -> {
            if (playback.playingPostId == settledPost.id) {
              if (playback.isPlaying || playback.buffering) {
                viewModel.pauseAudio()
              } else {
                viewModel.resumeAudio()
              }
            } else {
              settledPageViewModel.playAudio()
            }
            true
          }
          playback.playingPostId != null -> {
            if (playback.isPlaying || playback.buffering) {
              viewModel.pauseAudio()
            } else {
              viewModel.resumeAudio()
            }
            true
          }
          else -> false
        }
      }
      val seekBackwardIfPlaying: () -> Boolean = {
        if (viewModel.playbackState.value.playingPostId != null) {
          viewModel.seekBackward()
          true
        } else {
          false
        }
      }
      val seekForwardIfPlaying: () -> Boolean = {
        if (viewModel.playbackState.value.playingPostId != null) {
          viewModel.seekForward()
          true
        } else {
          false
        }
      }

      var armedShortcutKey by remember { mutableStateOf<Key?>(null) }
      val shortcutDispatcher = LocalShortcutDispatcher.current
      val isWindowFocused = LocalWindowInfo.current.isWindowFocused

      LaunchedEffect(
        shortcutsEnabled,
        isWindowFocused,
        shortcutDispatcher?.hasActiveModalOverlay,
        shortcutDispatcher?.isTextInputActive,
      ) {
        if (
          !shortcutsEnabled ||
            !isWindowFocused ||
            shortcutDispatcher?.hasActiveModalOverlay == true ||
            shortcutDispatcher?.isTextInputActive == true
        ) {
          armedShortcutKey = null
        }
      }

      ShortcutHandler(enabled = shortcutsEnabled && isFindOpen, scope = ShortcutScope.Global) {
        event ->
        when {
          event.type == KeyEventType.KeyDown &&
            event.key == Key.Escape &&
            !event.hasAnyShortcutModifierPressed -> {
            closeFindInArticle()
            true
          }
          event.matchesPrimaryShortcut(Key.G, requireShift = false) -> {
            stepFindMatch(1)
            true
          }
          event.matchesPrimaryShortcut(Key.G, requireShift = true) -> {
            stepFindMatch(-1)
            true
          }
          else -> false
        }
      }

      ShortcutHandler(enabled = shortcutsEnabled) { event ->
        if (event.type == KeyEventType.KeyUp) {
          if (armedShortcutKey == event.key) {
            armedShortcutKey = null
          }
          return@ShortcutHandler false
        }
        if (event.type != KeyEventType.KeyDown || event.hasAnyShortcutModifierPressed) {
          return@ShortcutHandler false
        }
        if (armedShortcutKey == event.key) return@ShortcutHandler true

        val handled =
          when (state.panelContent) {
            ReaderPanelContent.Customizations ->
              when (event.key) {
                Key.S -> toggleReaderSettingsPanel()
                else -> false
              }
            is ReaderPanelContent.Player ->
              when (event.key) {
                Key.Spacebar -> toggleAudioPlayback()
                Key.LeftBracket -> seekBackwardIfPlaying()
                Key.RightBracket -> seekForwardIfPlaying()
                else -> false
              }
            is ReaderPanelContent.SleepTimer -> false
            ReaderPanelContent.Actions ->
              when (event.key) {
                Key.DirectionRight -> {
                  coroutineScope.launch {
                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                  }
                  true
                }
                Key.DirectionLeft -> {
                  coroutineScope.launch {
                    pagerState.animateScrollToPage(pagerState.currentPage - 1)
                  }
                  true
                }
                Key.B -> toggleCurrentBookmark()
                Key.U -> toggleCurrentRead()
                Key.V -> openCurrentInBrowser()
                Key.S -> toggleReaderSettingsPanel()
                Key.F -> toggleCurrentFullArticle()
                Key.H ->
                  settledAnnotationsContext?.let { ctx ->
                    if (ctx.hasActiveSelection()) {
                      ctx.triggerHighlightFromSelection(state.lastUsedHighlightColor, false)
                    } else {
                      false
                    }
                  } ?: false
                Key.N ->
                  settledAnnotationsContext?.let { ctx ->
                    if (ctx.hasActiveSelection()) {
                      ctx.triggerHighlightFromSelection(state.lastUsedHighlightColor, true)
                    } else {
                      false
                    }
                  } ?: false
                Key.PageDown -> scrollCurrentArticle(true)
                Key.PageUp -> scrollCurrentArticle(false)
                Key.Spacebar ->
                  if (event.isShiftPressed) {
                    scrollCurrentArticle(false)
                  } else {
                    toggleAudioPlayback() || scrollCurrentArticle(true)
                  }
                Key.LeftBracket -> seekBackwardIfPlaying()
                Key.RightBracket -> seekForwardIfPlaying()
                else -> false
              }
          }

        if (
          handled &&
            (event.key == Key.B ||
              event.key == Key.U ||
              event.key == Key.V ||
              event.key == Key.S ||
              event.key == Key.F ||
              (event.key == Key.Spacebar &&
                viewModel.playbackState.value.playingPostId != null &&
                !event.isShiftPressed))
        ) {
          armedShortcutKey = event.key
        }

        return@ShortcutHandler handled
      }

      val colorScheme = AppTheme.colorScheme
      val readerSharedScope = state.fromScreen.toSharedElementScope()
      val isReaderSharedChromeEnabled = readerSharedScope != null

      if (useRootAmbientLayer) {
        val pagedItemCount = posts.itemCount
        val currentPage = pagerState.currentPage
        val rootEntries =
          if (effectivePageCount <= 0) {
            emptyList()
          } else {
            val clampedPage = currentPage.coerceIn(0, effectivePageCount - 1)
            val firstPage = (clampedPage - 1).coerceAtLeast(0)
            val lastPage = (clampedPage + 1).coerceAtMost(effectivePageCount - 1)
            buildList {
              for (page in firstPage..lastPage) {
                val post =
                  resolveReaderPagePost(
                    page = page,
                    pagedItemCount = pagedItemCount,
                    getPagedPost = { index -> runCatching { posts.peek(index) }.getOrNull() },
                    initialPost = initialPost,
                    targetInitialPage = targetInitialPage,
                  ) ?: continue
                val enrichedUrl = enrichedPodcastArtworkUrls[post.id]
                add(
                  AmbientSourceEntry(
                    page = page,
                    postId = post.id,
                    spec =
                      post.resolveReaderAmbientBackdropSpec(
                        isDarkTheme = isDarkTheme,
                        enrichedCoverArtUrl = enrichedUrl,
                      ),
                  )
                )
              }
            }
          }
        val readerExactPageProvider =
          remember(pagerState) { { pagerState.currentPage + pagerState.currentPageOffsetFraction } }
        SideEffect {
          ambientBackdropController.updateReaderSource(
            entries = rootEntries,
            exactPageProvider = readerExactPageProvider,
            scrollVisibilityProviders = pageBackdropVisibilityProviders,
            ownerToken = readerOwnerToken,
          )
        }
      } else if (ambientBackdropController != null) {
        SideEffect { ambientBackdropController.registerReaderOwner(readerOwnerToken) }
      }
      if (ambientBackdropController != null) {
        DisposableEffect(ambientBackdropController, readerOwnerToken) {
          onDispose { ambientBackdropController.clearReaderSource(ownerToken = readerOwnerToken) }
        }
      }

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
        if (isAutoSelected && !hasPromotedAutoSelected) {
          Modifier.pointerInput(initialPostId) {
            awaitEachGesture {
              awaitPointerEvent(PointerEventPass.Initial)
              promoteAutoSelected()
            }
          }
        } else {
          Modifier
        }

      val edgeFadeSurfaceColorProvider = if (isFloatingPane) readerContainerColorProvider else null
      val chromeScrollState = rememberReaderChromeScrollState()
      val isChromeVisible =
        chromeScrollState.isChromeVisible ||
          !hasInitialTransitionSettled ||
          pagerState.isScrollInProgress ||
          isFindOpen
      val chromeVisibilityProgress =
        animateFloatAsState(
          targetValue = if (isChromeVisible) 1f else 0f,
          animationSpec = floatingSpatialSpring(visibilityThreshold = 0.005f),
          label = "readerChromeVisibility",
        )
      val chromeController =
        remember(chromeScrollState, chromeVisibilityProgress) {
          ReaderChromeController(
            scrollState = chromeScrollState,
            visibilityProvider = { chromeVisibilityProgress.value },
          )
        }

      LaunchedEffect(isFindOpen) {
        if (isFindOpen) {
          chromeScrollState.show()
        }
      }

      LaunchedEffect(pagerState.currentPage, settledPost?.id) { chromeScrollState.show() }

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
            AnimatedContent(
              targetState = isFindOpen,
              transitionSpec = {
                fadeIn(tween(durationMillis = 150)) togetherWith
                  fadeOut(tween(durationMillis = 120))
              },
              label = "readerTopBar",
            ) { findActive ->
              if (findActive) {
                Box(
                  modifier =
                    Modifier.fillMaxWidth()
                      .windowInsetsPadding(
                        if (isFloatingPane) WindowInsets(0, 0, 0, 0) else WindowInsets.statusBars
                      )
                      .heightIn(min = 72.dp)
                      .padding(horizontal = 16.dp, vertical = 10.dp),
                  contentAlignment = Alignment.Center,
                ) {
                  ReaderFindBar(
                    queryState = findQueryState,
                    matchCount = findResults.matches.size,
                    activeMatchIndex = activeFindMatchIndex,
                    focusRequestTick = findFocusRequestTick,
                    isDarkTheme = isDarkTheme,
                    onPreviousMatch = { stepFindMatch(-1) },
                    onNextMatch = { stepFindMatch(1) },
                    onClose = closeFindInArticle,
                  )
                }
              } else {
                CenterAlignedTopAppBar(
                  modifier =
                    rememberReaderTopBarOverlayModifier(enabled = isReaderSharedChromeEnabled)
                      .graphicsLayer {
                        val visibility = chromeVisibilityProgress.value
                        translationY = -(1f - visibility) * size.height
                        alpha = visibility.coerceIn(0f, 1f)
                      },
                  expandedHeight = 72.dp,
                  colors =
                    TopAppBarDefaults.topAppBarColors(
                      containerColor = Color.Transparent,
                      scrolledContainerColor = Color.Transparent,
                    ),
                  navigationIcon = {
                    when (navIcon) {
                      ReaderNavIcon.None -> Unit
                      ReaderNavIcon.Back -> {
                        CircularIconButton(
                          modifier = Modifier.padding(start = 12.dp),
                          icon = TwineIcons.ArrowBack,
                          label = stringResource(Res.string.buttonGoBack),
                          onClick = onBack,
                        )
                      }
                      ReaderNavIcon.Close -> {
                        CircularIconButton(
                          modifier = Modifier.padding(start = 12.dp),
                          icon = TwineIcons.Close,
                          label = stringResource(Res.string.buttonClose),
                          onClick = onClose,
                        )
                      }
                    }
                  },
                  title = {
                    ReaderTopBarTitle(
                      pagerState = pagerState,
                      totalPageCount = posts.itemCount,
                      onPreviousClick = {
                        coroutineScope.launch {
                          pagerState.animateScrollToPage(
                            (pagerState.currentPage - 1).coerceAtLeast(0)
                          )
                        }
                      },
                      onNextClick = {
                        coroutineScope.launch {
                          pagerState.animateScrollToPage(
                            (pagerState.currentPage + 1).coerceAtMost(
                              (posts.itemCount - 1).coerceAtLeast(0)
                            )
                          )
                        }
                      },
                    )
                  },
                  actions = {
                    Row(
                      modifier = Modifier.padding(end = 12.dp),
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      CircularIconButton(
                        icon = TwineIcons.Notes,
                        label = stringResource(Res.string.notesTitle),
                        backgroundColor =
                          if (settledHasAnnotations) colorScheme.inverseSurface else null,
                        contentColor =
                          if (settledHasAnnotations) colorScheme.inverseOnSurface else null,
                        onClick = {
                          if (settledPost != null) {
                            promoteAutoSelected()
                            showAnnotationsSheet = true
                          }
                        },
                      )
                      CircularIconButton(
                        icon = TwineIcons.Search,
                        label = stringResource(Res.string.readerFindInArticle),
                        onClick = { openFindInArticle() },
                      )
                      if (toggleReaderPaneExpanded != null) {
                        CircularIconButton(
                          icon =
                            if (isReaderPaneExpanded) {
                              TwineIcons.CollapseContent
                            } else {
                              TwineIcons.ExpandContent
                            },
                          label =
                            stringResource(
                              if (isReaderPaneExpanded) {
                                Res.string.readerCollapseScreen
                              } else {
                                Res.string.readerExpandScreen
                              }
                            ),
                          onClick = toggleReaderPaneExpanded,
                        )
                      }
                    }
                  },
                )
              }
            }
          },
          snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
          containerColor = Color.Transparent,
          contentColor = Color.Unspecified,
        ) { paddingValues ->
          Box(modifier = Modifier.fillMaxSize()) {
            val layoutDirection = LocalLayoutDirection.current
            val sizeClass = LocalWindowSizeClass.current
            val readerContentMaxWidth =
              resolveReaderContentMaxWidth(
                isExpandedBreakpoint =
                  sizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND),
                isTwoPane = isTwoPane,
              )

            val topInset = paddingValues.calculateTopPadding()
            val panelBottomInset = readerActionsPanelBottomInset()
            val readerContentPadding =
              remember(topInset, panelBottomInset) {
                PaddingValues(
                  top = topInset,
                  bottom = panelBottomInset + READER_ACTIONS_PANEL_COLLAPSED_HEIGHT,
                )
              }
            val startInset = paddingValues.calculateStartPadding(layoutDirection)
            val endInset = paddingValues.calculateEndPadding(layoutDirection)

            val markdownComponents =
              remember(isDarkTheme) {
                markdownComponents(
                  text = { cm ->
                    SafeMarkdownText(
                      content = cm.node.safeUnescapedTextInNode(cm.content),
                      node = cm.node,
                      style = cm.typography.text,
                    )
                  },
                  heading1 = { cm ->
                    SafeMarkdownHeader(
                      content = cm.content,
                      node = cm.node,
                      style = cm.typography.h1,
                    )
                  },
                  heading2 = { cm ->
                    SafeMarkdownHeader(
                      content = cm.content,
                      node = cm.node,
                      style = cm.typography.h2,
                    )
                  },
                  heading3 = { cm ->
                    SafeMarkdownHeader(
                      content = cm.content,
                      node = cm.node,
                      style = cm.typography.h3,
                    )
                  },
                  heading4 = { cm ->
                    SafeMarkdownHeader(
                      content = cm.content,
                      node = cm.node,
                      style = cm.typography.h4,
                    )
                  },
                  heading5 = { cm ->
                    SafeMarkdownHeader(
                      content = cm.content,
                      node = cm.node,
                      style = cm.typography.h5,
                    )
                  },
                  heading6 = { cm ->
                    SafeMarkdownHeader(
                      content = cm.content,
                      node = cm.node,
                      style = cm.typography.h6,
                    )
                  },
                  setextHeading1 = { cm ->
                    SafeMarkdownHeader(
                      content = cm.content,
                      node = cm.node,
                      style = cm.typography.h1,
                      contentChildType = MarkdownTokenTypes.SETEXT_CONTENT,
                    )
                  },
                  setextHeading2 = { cm ->
                    SafeMarkdownHeader(
                      content = cm.content,
                      node = cm.node,
                      style = cm.typography.h2,
                      contentChildType = MarkdownTokenTypes.SETEXT_CONTENT,
                    )
                  },
                  paragraph = { cm ->
                    SafeMarkdownParagraph(
                      content = cm.content,
                      node = cm.node,
                      style = cm.typography.paragraph,
                    )
                  },
                  checkbox = { cm ->
                    SafeMarkdownCheckBox(
                      content = cm.content,
                      node = cm.node,
                      style = cm.typography.text,
                    )
                  },
                  table = { cm -> ReaderMarkdownTable(cm) },
                  codeBlock = { cm ->
                    SafeMarkdownHighlightedCodeBlock(
                      content = cm.content,
                      node = cm.node,
                      isDarkTheme = isDarkTheme,
                      showHeader = true,
                    )
                  },
                  codeFence = { cm ->
                    SafeMarkdownHighlightedCodeFence(
                      content = cm.content,
                      node = cm.node,
                      isDarkTheme = isDarkTheme,
                      showHeader = true,
                    )
                  },
                )
              }

            val seekConfig =
              remember(state.audioSeekForwardDuration, state.audioSeekBackwardDuration) {
                MediaSeekConfig(
                  forwardDuration = state.audioSeekForwardDuration,
                  backwardDuration = state.audioSeekBackwardDuration,
                )
              }
            val basePlaybackActions =
              remember(viewModel, openCurrentlyPlaying) {
                MediaPlaybackActions(
                  onPause = viewModel::pauseAudio,
                  onResume = viewModel::resumeAudio,
                  onStop = viewModel::stopAudio,
                  onSeek = viewModel::seekAudio,
                  onSeekForward = viewModel::seekForward,
                  onSeekBackward = viewModel::seekBackward,
                  onSeekForwardDurationChange = { duration ->
                    viewModel.dispatch(ReaderEvent.UpdateAudioSeekForwardDuration(duration))
                  },
                  onSeekBackwardDurationChange = { duration ->
                    viewModel.dispatch(ReaderEvent.UpdateAudioSeekBackwardDuration(duration))
                  },
                  onPlaybackSpeedChange = viewModel::setPlaybackSpeed,
                  onOpenCurrentlyPlaying = openCurrentlyPlaying,
                  onSleepTimerOptionSelect = viewModel::setSleepTimer,
                  onAdjustSleepTimer = viewModel::adjustSleepTimer,
                )
              }
            val ttsState =
              remember(
                state.isArticleTtsSupported,
                state.articleTtsModelState,
                state.articleTtsVoiceId,
                state.articleTtsVoices,
                state.articleTtsEstimatedDownloadBytes,
              ) {
                ArticleTtsState(
                  isSupported = state.isArticleTtsSupported,
                  modelState = state.articleTtsModelState,
                  voiceId = state.articleTtsVoiceId,
                  voices = state.articleTtsVoices,
                  estimatedDownloadBytes = state.articleTtsEstimatedDownloadBytes,
                )
              }
            val baseTtsActions =
              remember(viewModel) {
                ArticleTtsActions(
                  onDownloadModel = { viewModel.dispatch(ReaderEvent.DownloadArticleTtsModel) },
                  onCancelDownload = {
                    viewModel.dispatch(ReaderEvent.CancelArticleTtsModelDownload)
                  },
                  onVoiceChange = { voiceId ->
                    viewModel.dispatch(ReaderEvent.UpdateArticleTtsVoice(voiceId))
                  },
                )
              }
            val highlightActions =
              remember(
                viewModel,
                coroutineScope,
                snackbarHostState,
                highlightSavedLabel,
                highlightCopiedLabel,
              ) {
                ReaderHighlightActions(
                  onLastUsedColorChange = { color ->
                    viewModel.dispatch(ReaderEvent.UpdateLastUsedHighlightColor(color))
                  },
                  onHighlightClick = { highlight, _ ->
                    autoFocusEditingNote = false
                    editingHighlight = highlight
                  },
                  onHighlightCreate = { saved, openNote ->
                    if (openNote) {
                      autoFocusEditingNote = true
                      editingHighlight = saved
                    } else {
                      coroutineScope.launch { snackbarHostState.showSnackbar(highlightSavedLabel) }
                    }
                  },
                  onSelectionFeedback = {
                    coroutineScope.launch { snackbarHostState.showSnackbar(highlightCopiedLabel) }
                  },
                )
              }

            Box(modifier = Modifier.fillMaxSize()) {
              if (effectivePageCount > 0) {
                if (!useRootAmbientLayer) {
                  val backdropHeight =
                    topInset +
                      if (
                        sizeClass.isWidthAtLeastBreakpoint(
                          WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND
                        )
                      ) {
                        360.dp
                      } else {
                        320.dp
                      }

                  ReaderAmbientBackdrop(
                    posts = posts,
                    pagerState = pagerState,
                    isDarkTheme = isDarkTheme,
                    enrichedPodcastArtworkUrls = enrichedPodcastArtworkUrls,
                    scrollVisibilityProviders = pageBackdropVisibilityProviders,
                    modifier =
                      Modifier.fillMaxWidth().height(backdropHeight).align(Alignment.TopCenter),
                    initialPost = initialPost,
                    initialPostPage = targetInitialPage,
                    scrimColorProvider = if (isFloatingPane) readerContainerColorProvider else null,
                  )
                }

                val readerScrollbarHoverState = rememberScrollbarHoverState()
                Box(
                  modifier =
                    Modifier.fillMaxSize()
                      .padding(start = startInset, end = endInset)
                      .trackScrollbarHover(readerScrollbarHoverState)
                ) {
                  val isPagerUserScrollEnabled = isReaderPagerUserScrollEnabled(platform)
                  pagerState.PerformHapticOnPageChange(
                    enabled = isPagerUserScrollEnabled && effectivePageCount > 1,
                    isProgrammaticScroll = { isReanchoringPager },
                  )
                  HorizontalPager(
                    modifier =
                      Modifier.widthIn(max = readerContentMaxWidth)
                        .fillMaxSize()
                        .align(Alignment.Center),
                    state = pagerState,
                    overscrollEffect = null,
                    userScrollEnabled = isPagerUserScrollEnabled,
                    pageNestedScrollConnection =
                      if (isPagerUserScrollEnabled) {
                        PagerDefaults.pageNestedScrollConnection(pagerState, Orientation.Horizontal)
                      } else {
                        NoOpNestedScrollConnection
                      },
                    beyondViewportPageCount = if (hasInitialTransitionSettled) 1 else 0,
                    key = { page ->
                      resolveReaderPagePost(
                          page = page,
                          pagedItemCount = posts.itemCount,
                          getPagedPost = { index -> runCatching { posts.peek(index) }.getOrNull() },
                          initialPost = initialPost,
                          targetInitialPage = targetInitialPage,
                        )
                        ?.let { it.id + it.sourceId } ?: page
                    },
                  ) { page ->
                    val readerPost =
                      if (page in 0 until posts.itemCount) {
                        posts[page] ?: initialPost?.takeIf { page == targetInitialPage }
                      } else {
                        initialPost?.takeIf { page == targetInitialPage }
                      }

                    if (readerPost != null) {
                      val pageViewModel = pageViewModelFactory.invoke(readerPost)
                      val showFullArticle by
                        pageViewModel.showFullArticle.collectAsStateWithLifecycle()

                      DisposableEffect(readerPost.id) {
                        onDispose {
                          podcastHeroVisibility.remove(readerPost.id)
                          pageBackdropVisibilityProviders.remove(readerPost.id)
                          pageScrollStates.remove(readerPost.id)
                          enrichedPodcastArtworkUrls.remove(readerPost.id)
                          pageFindContexts.remove(readerPost.id)
                          pageAnnotationsContexts.remove(readerPost.id)
                        }
                      }

                      val isCurrentSettledPage = readerPost.id == settledPost?.id
                      val pagePostActions =
                        remember(
                          readerPost.id,
                          readerPost.bookmarked,
                          readerPost.read,
                          readerPost.link,
                          onImageClick,
                          handleWatchVideo,
                          linkHandler,
                          coroutineScope,
                          viewModel,
                        ) {
                          ReaderPagePostActions(
                            onBookmarkClick = {
                              viewModel.dispatch(
                                ReaderEvent.TogglePostBookmark(
                                  postId = readerPost.id,
                                  currentBookmarkStatus = readerPost.bookmarked,
                                )
                              )
                            },
                            onMarkAsUnread = {
                              viewModel.dispatch(ReaderEvent.OnMarkAsUnread(postId = readerPost.id))
                            },
                            onTogglePostRead = {
                              viewModel.dispatch(
                                ReaderEvent.TogglePostReadStatus(
                                  postId = readerPost.id,
                                  currentReadStatus = readerPost.read,
                                )
                              )
                            },
                            onOpenWebsite = {
                              coroutineScope.launch { linkHandler.openLink(readerPost.link) }
                            },
                            onImageClick = onImageClick,
                            onWatchVideo = { url -> handleWatchVideo(url, false) },
                            onVideoClick = { video -> handleWatchVideo(video.src, video.isDirect) },
                          )
                        }
                      val pageHostCallbacks =
                        remember(readerPost.id) {
                          ReaderPageHostCallbacks(
                            onHeroVisibilityChange = { visible ->
                              podcastHeroVisibility[readerPost.id] = visible
                            },
                            onBackdropVisibilityProviderChange = { provider ->
                              if (provider != null) {
                                pageBackdropVisibilityProviders[readerPost.id] = provider
                              } else {
                                pageBackdropVisibilityProviders.remove(readerPost.id)
                              }
                            },
                            onScrollStateChange = { listState ->
                              if (listState != null) {
                                pageScrollStates[readerPost.id] = listState
                              } else {
                                pageScrollStates.remove(readerPost.id)
                              }
                            },
                            onResolvedCoverArtUrlChange = { url ->
                              if (!url.isNullOrBlank()) {
                                enrichedPodcastArtworkUrls[readerPost.id] = url
                              } else {
                                enrichedPodcastArtworkUrls.remove(readerPost.id)
                              }
                            },
                            onFindContextUpdate = { context ->
                              pageFindContexts[context.postId] = context
                            },
                            onAnnotationsContextUpdate = { ctx ->
                              pageAnnotationsContexts[ctx.postId] = ctx
                            },
                          )
                        }
                      val pagePlaybackActions =
                        remember(basePlaybackActions, readerPost.id, viewModel) {
                          basePlaybackActions.copy(
                            onOpenSleepTimer = {
                              viewModel.dispatch(
                                ReaderEvent.ShowPanelContent(
                                  ReaderPanelContent.SleepTimer(
                                    targetPostId = readerPost.id,
                                    openedFromPlayer = false,
                                  )
                                )
                              )
                            }
                          )
                        }
                      val pageTtsActions =
                        remember(
                          baseTtsActions,
                          readerPost.id,
                          pageViewModel,
                          viewModel,
                          state.articleTtsVoiceId,
                          coroutineScope,
                          snackbarHostState,
                          noContentLabel,
                        ) {
                          baseTtsActions.copy(
                            onListenClick = {
                              val playback = viewModel.playbackState.value
                              if (playback.playingPostId == readerPost.id && playback.isSpeech) {
                                viewModel.resumeAudio()
                              } else if (
                                !pageViewModel.playArticleSpeech(state.articleTtsVoiceId)
                              ) {
                                coroutineScope.launch {
                                  snackbarHostState.showSnackbar(noContentLabel)
                                }
                              }
                            }
                          )
                        }
                      val pageSearchAndHighlightState =
                        remember(
                          isFindOpen,
                          isCurrentSettledPage,
                          settledFindPresentation,
                          findScrollRequest,
                          highlightScrollRequest,
                          state.lastUsedHighlightColor,
                        ) {
                          ReaderSearchAndHighlightState(
                            isFindOpen = isFindOpen && isCurrentSettledPage,
                            findPresentation =
                              if (isCurrentSettledPage) settledFindPresentation else null,
                            findScrollRequest =
                              if (isCurrentSettledPage) findScrollRequest else null,
                            highlightScrollRequest =
                              if (isCurrentSettledPage) highlightScrollRequest else null,
                            lastUsedHighlightColor = state.lastUsedHighlightColor,
                          )
                        }

                      ReaderPage(
                        modifier = Modifier.fillMaxSize(),
                        contentPaddingValues = readerContentPadding,
                        pageViewModel = pageViewModel,
                        readerPost = readerPost,
                        showFullArticle = showFullArticle,
                        page = page,
                        pagerState = pagerState,
                        markdownComponents = markdownComponents,
                        playbackStateFlow = viewModel.playbackState,
                        isDarkTheme = isDarkTheme,
                        themeVariant = effectiveThemeVariant,
                        fromScreen = state.fromScreen,
                        sharedElementScope =
                          if (page == pagerState.currentPage) readerSharedScope else null,
                        postActions = pagePostActions,
                        hostCallbacks = pageHostCallbacks,
                        seekConfig = seekConfig,
                        playbackActions = pagePlaybackActions,
                        ttsState = ttsState,
                        ttsActions = pageTtsActions,
                        searchAndHighlightState = pageSearchAndHighlightState,
                        highlightActions = highlightActions,
                      )
                    }
                  }

                  val activeScrollState = settledPost?.id?.let { pageScrollStates[it] }
                  if (activeScrollState != null) {
                    VerticalScrollbar(
                      listState = activeScrollState,
                      hoverState = readerScrollbarHoverState,
                      modifier =
                        Modifier.align(Alignment.CenterEnd)
                          .fillMaxHeight()
                          .padding(
                            top = readerContentPadding.calculateTopPadding() + 4.dp,
                            bottom = readerContentPadding.calculateBottomPadding() + 8.dp,
                            end = 3.dp,
                          ),
                    )
                  }
                }
              }
            }

            if (state.isPanelExpanded) {
              Box(
                modifier =
                  Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                      detectTapGestures { viewModel.dispatch(ReaderEvent.CollapsePanel) }
                    }
                    .align(Alignment.BottomCenter)
              )
            }

            if (settledPost != null && settledPageViewModel != null) {
              val settledShowFullArticle by
                settledPageViewModel.showFullArticle.collectAsStateWithLifecycle()
              val settledResolvedCoverArtUrl by
                settledPageViewModel.resolvedCoverArtUrl.collectAsStateWithLifecycle()
              val customizationsState =
                remember(
                  effectiveReaderFont,
                  effectiveAppFont,
                  effectiveThemeVariant,
                  effectiveFontScaleFactor,
                  effectiveLineHeightScaleFactor,
                  state.isSubscribed,
                ) {
                  ReaderCustomizationsState(
                    selectedFont = effectiveReaderFont,
                    appFont = effectiveAppFont,
                    selectedThemeVariant = effectiveThemeVariant,
                    fontScaleFactor = effectiveFontScaleFactor,
                    fontLineHeightFactor = effectiveLineHeightScaleFactor,
                    isSubscribed = state.isSubscribed,
                  )
                }
              val customizationsActions =
                remember(viewModel) {
                  ReaderCustomizationsActions(
                    onFontChange = { font ->
                      viewModel.dispatch(ReaderEvent.UpdateReaderFont(font))
                    },
                    onThemeVariantChange = { themeVariant ->
                      viewModel.dispatch(ReaderEvent.UpdateThemeVariant(themeVariant))
                    },
                    onFontScaleFactorChange = { factor ->
                      viewModel.dispatch(ReaderEvent.UpdateFontScaleFactor(factor))
                    },
                    onFontLineHeightFactorChange = { factor ->
                      viewModel.dispatch(ReaderEvent.UpdateFontLineHeightFactor(factor))
                    },
                  )
                }
              val panelNavigationActions =
                remember(
                  settledPost.link,
                  settledPageViewModel,
                  handleWatchVideo,
                  linkHandler,
                  coroutineScope,
                  viewModel,
                ) {
                  ReaderPanelNavigationActions(
                    onOpenInBrowser = {
                      coroutineScope.launch { linkHandler.openLink(settledPost.link) }
                    },
                    onToggleFullArticle = { settledPageViewModel.toggleFullArticle() },
                    onWatchVideo = {
                      val videoType = settledPageViewModel.contentType as? ReaderContentType.Video
                      if (videoType != null) {
                        handleWatchVideo(videoType.videoUrl, false)
                      }
                    },
                    onOpenSettings = {
                      viewModel.dispatch(
                        ReaderEvent.ShowPanelContent(ReaderPanelContent.Customizations)
                      )
                    },
                    onOpenPlayer = { targetPostId ->
                      viewModel.dispatch(
                        ReaderEvent.ShowPanelContent(ReaderPanelContent.Player(targetPostId))
                      )
                    },
                    onOpenSleepTimer = { targetPostId, openedFromPlayer ->
                      viewModel.dispatch(
                        ReaderEvent.ShowPanelContent(
                          ReaderPanelContent.SleepTimer(
                            targetPostId = targetPostId,
                            openedFromPlayer = openedFromPlayer,
                          )
                        )
                      )
                    },
                    onCollapsePanel = { viewModel.dispatch(ReaderEvent.CollapsePanel) },
                  )
                }
              val panelPlaybackActions =
                remember(
                  basePlaybackActions,
                  settledPageViewModel,
                  state.articleTtsVoiceId,
                  coroutineScope,
                  snackbarHostState,
                  noContentLabel,
                ) {
                  basePlaybackActions.copy(
                    onPlay = {
                      if (settledPageViewModel.contentType is ReaderContentType.Article) {
                        if (!settledPageViewModel.playArticleSpeech(state.articleTtsVoiceId)) {
                          coroutineScope.launch { snackbarHostState.showSnackbar(noContentLabel) }
                        }
                      } else {
                        settledPageViewModel.playAudio()
                      }
                    }
                  )
                }
              ReaderActionsPanel(
                modifier =
                  Modifier.align(Alignment.BottomCenter)
                    .padding(start = startInset, end = endInset),
                sharedPillTransition =
                  rememberFloatingBottomBarSharedTransition(enabled = isReaderSharedChromeEnabled),
                settledPost = settledPost,
                contentType = settledPageViewModel.contentType,
                resolvedCoverArtUrl = settledResolvedCoverArtUrl,
                isHeroVisible = podcastHeroVisibility[settledPost.id] ?: true,
                isParentThemeDark = isParentThemeDark,
                isDarkTheme = isDarkTheme,
                showFullArticle = settledShowFullArticle,
                canLoadFullArticle = settledPageViewModel.canLoadFullArticle,
                panelContent = state.panelContent,
                playbackState = viewModel.playbackState,
                ttsState = ttsState,
                ttsActions = baseTtsActions,
                customizationsState = customizationsState,
                customizationsActions = customizationsActions,
                navigationActions = panelNavigationActions,
                seekConfig = seekConfig,
                playbackActions = panelPlaybackActions,
                overriddenColorScheme = overriddenDarkColorScheme,
              )
            }

            if (showAnnotationsSheet && settledPost != null && settledPageViewModel != null) {
              val ctx = settledAnnotationsContext
              ReaderAnnotationsSheet(
                postId = settledPost.id,
                postNote = ctx?.postNote,
                highlights = ctx?.highlights.orEmpty(),
                unmatchedHighlightIds = ctx?.unmatchedHighlightIds.orEmpty(),
                exportFormat = state.markdownExportFormat,
                isDarkTheme = isDarkTheme,
                onSavePostNote = { note -> settledPageViewModel.savePostNote(note) },
                onHighlightClick = { highlight ->
                  showAnnotationsSheet = false
                  val target = ctx?.resolvedTargetsById?.get(highlight.id)
                  if (target != null) {
                    highlightScrollRequest =
                      ReaderHighlightScrollRequest(
                        token = ++highlightScrollToken,
                        highlightId = highlight.id,
                        target = target,
                      )
                  } else {
                    pendingJumpPostId = settledPost.id
                    pendingJumpHighlightId = highlight.id
                    settledPageViewModel.showFullArticleIfNeeded()
                  }
                },
                onEditHighlight = { highlight ->
                  showAnnotationsSheet = false
                  autoFocusEditingNote = true
                  editingHighlight = highlight
                },
                onExportFormatChange = { format ->
                  viewModel.dispatch(ReaderEvent.UpdateMarkdownExportFormat(format))
                },
                onCopyMarkdown = {
                  coroutineScope.launch {
                    val md =
                      viewModel.markdownAnnotationsExporter.formatSinglePost(
                        postId = settledPost.id,
                        format = state.markdownExportFormat,
                      )
                    if (md != null) {
                      clipboard.setClipEntry(md.toClipEntry())
                      snackbarHostState.showSnackbar(exportCopiedLabel)
                    }
                  }
                },
                onSaveMarkdownFile = {
                  coroutineScope.launch {
                    val saved =
                      runCatching {
                          viewModel.markdownAnnotationsExporter.exportSinglePostToFile(
                            postId = settledPost.id,
                            format = state.markdownExportFormat,
                          )
                        }
                        .getOrDefault(false)
                    if (saved) {
                      snackbarHostState.showSnackbar(exportSuccessLabel)
                    }
                  }
                },
                onShareMarkdown = {
                  coroutineScope.launch {
                    val md =
                      viewModel.markdownAnnotationsExporter.formatSinglePost(
                        postId = settledPost.id,
                        format = state.markdownExportFormat,
                      )
                    if (md != null) {
                      if (shareHandler.share(md) == ShareResult.CopiedToClipboard) {
                        snackbarHostState.showSnackbar(exportCopiedLabel)
                      }
                    } else {
                      snackbarHostState.showSnackbar(exportFailedLabel)
                    }
                  }
                },
                onDismiss = { showAnnotationsSheet = false },
              )
            }

            val currentEditingHighlight = editingHighlight
            if (currentEditingHighlight != null && settledPageViewModel != null) {
              ReaderHighlightEditorSheet(
                highlight = currentEditingHighlight,
                isDarkTheme = isDarkTheme,
                autoFocusNote = autoFocusEditingNote,
                onColorChange = { newColor ->
                  settledPageViewModel.updateHighlightColor(currentEditingHighlight.id, newColor)
                  editingHighlight = currentEditingHighlight.copy(color = newColor)
                  viewModel.dispatch(ReaderEvent.UpdateLastUsedHighlightColor(newColor))
                },
                onSaveNote = { newNote ->
                  settledPageViewModel.updateHighlightNote(currentEditingHighlight.id, newNote)
                },
                onCopyQuote = { quote ->
                  coroutineScope.launch {
                    clipboard.setClipEntry(quote.toClipEntry())
                    snackbarHostState.showSnackbar(highlightCopiedLabel)
                  }
                },
                onDelete = {
                  settledPageViewModel.deleteHighlight(currentEditingHighlight.id)
                  editingHighlight = null
                },
                onDismiss = { editingHighlight = null },
              )
            }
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

private sealed interface ReaderSeedResolution {
  data class Resolved(val color: Color?) : ReaderSeedResolution

  data object Pending : ReaderSeedResolution
}
