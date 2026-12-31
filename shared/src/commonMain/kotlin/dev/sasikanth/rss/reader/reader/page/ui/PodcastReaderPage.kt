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

package dev.sasikanth.rss.reader.reader.page.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import com.mikepenz.markdown.compose.components.MarkdownComponents
import com.mikepenz.markdown.model.State
import dev.sasikanth.rss.reader.core.model.local.MediaChapter
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.markdown.ActiveFindMatchBounds
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.ui.MediaPlaybackActions
import dev.sasikanth.rss.reader.media.ui.MediaSeekConfig
import dev.sasikanth.rss.reader.reader.ReaderContentType
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.reader.find.ReaderFindTarget
import dev.sasikanth.rss.reader.reader.page.ReaderProcessingProgress
import dev.sasikanth.rss.reader.reader.ui.READER_BACKDROP_SCROLL_FADE_DISTANCE
import dev.sasikanth.rss.reader.reader.ui.resolveReaderBackdropScrollVisibility
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.rememberReaderBodyTransitionModifier
import dev.sasikanth.rss.reader.utils.LocalWindowSizeClass
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
internal fun PodcastReaderPage(
  readerPost: ResolvedPost,
  contentType: ReaderContentType.Podcast,
  resolvedCoverArtUrl: String?,
  chapters: List<MediaChapter>,
  markdownContentState: State,
  contentParsingProgress: ReaderProcessingProgress,
  markdownComponents: MarkdownComponents,
  playbackStateFlow: StateFlow<PlaybackState>,
  audioPlayerInstallationHint: String?,
  fromScreen: ReaderScreenArgs.FromScreen,
  contentPaddingValues: PaddingValues,
  postActions: ReaderPagePostActions,
  hostCallbacks: ReaderPageHostCallbacks,
  seekConfig: MediaSeekConfig,
  playbackActions: MediaPlaybackActions,
  onChapterClick: (MediaChapter) -> Unit,
  modifier: Modifier = Modifier,
  authors: List<String> = emptyList(),
  sharedElementScope: PostSharedElementScope? = null,
  displayTitle: String = readerPost.title,
  bylineText: String? = null,
  searchAndHighlightState: ReaderSearchAndHighlightState = ReaderSearchAndHighlightState(),
) {
  val findScrollRequest = searchAndHighlightState.findScrollRequest
  val latestFindBounds = searchAndHighlightState.latestFindBounds
  val highlightScrollRequest = searchAndHighlightState.highlightScrollRequest
  val latestJumpHighlightBounds = searchAndHighlightState.latestJumpHighlightBounds
  val sizeClass = LocalWindowSizeClass.current
  val isWideLayout = sizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)
  val density = LocalDensity.current
  val fadeDistancePx = with(density) { READER_BACKDROP_SCROLL_FADE_DISTANCE.toPx() }

  var selectedTab by rememberSaveable(readerPost.id) { mutableStateOf(PodcastContentTab.ShowNotes) }
  val effectiveTab = if (chapters.isEmpty()) PodcastContentTab.ShowNotes else selectedTab

  val initialChapterIndex =
    remember(playbackStateFlow, readerPost.id, chapters) {
      playbackStateFlow.value.resolveActiveChapterIndex(readerPost.id, chapters)
    }
  val activeChapterIndex by
    remember(playbackStateFlow, readerPost.id, chapters) {
        playbackStateFlow
          .map { state -> state.resolveActiveChapterIndex(readerPost.id, chapters) }
          .distinctUntilChanged()
      }
      .collectAsStateWithLifecycle(initialChapterIndex)

  val topPadding = contentPaddingValues.calculateTopPadding()
  val bottomPadding = contentPaddingValues.calculateBottomPadding()
  val topPaddingPx = with(density) { topPadding.toPx() }
  val bottomPaddingPx = with(density) { bottomPadding.toPx() }
  val safeTopMarginPx = with(density) { 40.dp.toPx() }
  val safeBottomMarginPx = with(density) { 88.dp.toPx() }
  val scrollTolerancePx = with(density) { 8.dp.toPx() }

  val showNotesHeaderOffset =
    (if (chapters.isNotEmpty()) 1 else 0) +
      (if (contentParsingProgress == ReaderProcessingProgress.Loading) 1 else 0)
  val compactHeaderOffset = 2 + showNotesHeaderOffset
  val wideHeaderOffset = showNotesHeaderOffset
  val activeHeaderOffset = if (isWideLayout) wideHeaderOffset else compactHeaderOffset

  val resolveFindLazyIndex =
    remember(activeHeaderOffset, isWideLayout) {
      { target: ReaderFindTarget ->
        when (target) {
          ReaderFindTarget.HeaderTitle,
          ReaderFindTarget.HeaderByline -> 0
          is ReaderFindTarget.MarkdownBlock -> activeHeaderOffset + target.blockIndex
        }
      }
    }

  val resolvedPlaybackActions =
    remember(playbackStateFlow, readerPost.id, playbackActions) {
      playbackActions.copy(
        onPlay = {
          if (playbackStateFlow.value.playingPostId == readerPost.id) {
            playbackActions.onResume()
          } else {
            playbackActions.onPlay()
          }
        }
      )
    }

  val timestampColumnWidth =
    if (effectiveTab == PodcastContentTab.Chapters && chapters.isNotEmpty()) {
      val textMeasurer = rememberTextMeasurer()
      val density = LocalDensity.current
      val timestampMeasureStyle =
        MaterialTheme.typography.labelMedium.copy(
          fontFeatureSettings = "tnum",
          fontWeight = FontWeight.SemiBold,
        )
      remember(chapters, timestampMeasureStyle, density, textMeasurer) {
        val maxWidthPx =
          chapters.maxOf { chapter ->
            textMeasurer
              .measure(
                text = chapter.formattedTime,
                style = timestampMeasureStyle,
                maxLines = 1,
                softWrap = false,
              )
              .size
              .width
          }
        with(density) { maxWidthPx.toDp() } + (ChapterTimestampHorizontalPadding * 2)
      }
    } else {
      0.dp
    }

  val currentOnScrollStateChanged by rememberUpdatedState(hostCallbacks.onScrollStateChange)
  val currentOnBackdropVisibilityProviderChanged by
    rememberUpdatedState(hostCallbacks.onBackdropVisibilityProviderChange)
  val currentOnFindContextUpdated by rememberUpdatedState(hostCallbacks.onFindContextUpdate)
  val currentOnHeroVisibilityChanged by rememberUpdatedState(hostCallbacks.onHeroVisibilityChange)

  val bodyTransitionModifier =
    rememberReaderBodyTransitionModifier(enabled = sharedElementScope != null)

  if (isWideLayout) {
    LaunchedEffect(readerPost.id) { currentOnHeroVisibilityChanged(true) }

    val heroScrollState = rememberScrollState()
    val backdropVisibilityProvider =
      remember(heroScrollState, fadeDistancePx) {
        { resolveReaderBackdropScrollVisibility(heroScrollState.value, fadeDistancePx) }
      }
    DisposableEffect(readerPost.id, backdropVisibilityProvider) {
      currentOnBackdropVisibilityProviderChanged(backdropVisibilityProvider)
      onDispose { currentOnBackdropVisibilityProviderChanged(null) }
    }

    val notesListState = rememberLazyListState()
    var notesRootTopPx by remember(readerPost.id) { mutableStateOf<Float?>(null) }
    var isFindScrolling by remember(readerPost.id) { mutableStateOf(false) }
    var lastRefinedFindToken by remember(readerPost.id) { mutableLongStateOf(-1L) }

    DisposableEffect(readerPost.id, notesListState) {
      currentOnScrollStateChanged(notesListState)
      onDispose { currentOnScrollStateChanged(null) }
    }
    LaunchedEffect(
      readerPost.id,
      displayTitle,
      bylineText,
      markdownContentState,
      notesListState,
      resolveFindLazyIndex,
    ) {
      currentOnFindContextUpdated(
        ReaderPageFindContext(
          postId = readerPost.id,
          displayTitle = displayTitle,
          bylineText = bylineText,
          markdownContentState = markdownContentState,
          firstVisibleLazyIndexProvider = { notesListState.firstVisibleItemIndex },
          resolveLazyIndex = resolveFindLazyIndex,
        )
      )
    }

    LaunchedEffect(findScrollRequest?.token) {
      val request = findScrollRequest ?: return@LaunchedEffect
      when (request.match.target) {
        ReaderFindTarget.HeaderTitle,
        ReaderFindTarget.HeaderByline -> {
          heroScrollState.animateScrollTo(0)
          lastRefinedFindToken = request.token
        }
        is ReaderFindTarget.MarkdownBlock -> {
          if (selectedTab != PodcastContentTab.ShowNotes) {
            selectedTab = PodcastContentTab.ShowNotes
            withFrameNanos {}
          }
          val targetIndex = resolveFindLazyIndex(request.match.target)
          if (notesListState.layoutInfo.visibleItemsInfo.none { it.index == targetIndex }) {
            val viewportHeightPx = notesListState.layoutInfo.viewportSize.height.toFloat()
            val usableHeightPx =
              (viewportHeightPx - topPaddingPx - bottomPaddingPx).coerceAtLeast(0f)
            val idealTopPx =
              (topPaddingPx + (usableHeightPx * 0.3f).coerceAtLeast(safeTopMarginPx)).roundToInt()
            isFindScrolling = true
            try {
              notesListState.scrollToReaderIndex(
                targetIndex = targetIndex,
                idealTopOffsetPx = idealTopPx,
              )
            } finally {
              isFindScrolling = false
            }
          }
        }
      }
    }

    LaunchedEffect(findScrollRequest?.token, latestFindBounds, notesRootTopPx, isFindScrolling) {
      val request = findScrollRequest ?: return@LaunchedEffect
      if (request.match.target !is ReaderFindTarget.MarkdownBlock) return@LaunchedEffect
      if (isFindScrolling || request.token == lastRefinedFindToken) return@LaunchedEffect
      val bounds = latestFindBounds ?: return@LaunchedEffect
      if (bounds.matchIndex != request.match.matchIndex) return@LaunchedEffect
      val rootTop = notesRootTopPx ?: return@LaunchedEffect
      lastRefinedFindToken = request.token
      refineScrollToActiveMatch(
        listState = notesListState,
        listRootTopPx = rootTop,
        bounds = bounds,
        topPaddingPx = topPaddingPx,
        bottomPaddingPx = bottomPaddingPx,
        safeTopMarginPx = safeTopMarginPx,
        safeBottomMarginPx = safeBottomMarginPx,
        scrollTolerancePx = scrollTolerancePx,
      )
    }

    var isHighlightScrolling by remember(readerPost.id) { mutableStateOf(false) }
    var lastRefinedHighlightToken by remember(readerPost.id) { mutableLongStateOf(-1L) }

    LaunchedEffect(highlightScrollRequest?.token) {
      val request = highlightScrollRequest ?: return@LaunchedEffect
      if (selectedTab != PodcastContentTab.ShowNotes) {
        selectedTab = PodcastContentTab.ShowNotes
        withFrameNanos {}
      }
      val targetIndex = resolveFindLazyIndex(request.target)
      if (notesListState.layoutInfo.visibleItemsInfo.none { it.index == targetIndex }) {
        val viewportHeightPx = notesListState.layoutInfo.viewportSize.height.toFloat()
        val usableHeightPx = (viewportHeightPx - topPaddingPx - bottomPaddingPx).coerceAtLeast(0f)
        val idealTopPx =
          (topPaddingPx + (usableHeightPx * 0.25f).coerceAtLeast(safeTopMarginPx)).roundToInt()
        isHighlightScrolling = true
        try {
          notesListState.scrollToReaderIndex(
            targetIndex = targetIndex,
            idealTopOffsetPx = idealTopPx,
          )
        } finally {
          isHighlightScrolling = false
        }
      }
    }

    LaunchedEffect(
      highlightScrollRequest?.token,
      latestJumpHighlightBounds,
      notesRootTopPx,
      isHighlightScrolling,
    ) {
      val request = highlightScrollRequest ?: return@LaunchedEffect
      if (isHighlightScrolling || request.token == lastRefinedHighlightToken) return@LaunchedEffect
      val (id, topInRoot, bottomInRoot) = latestJumpHighlightBounds ?: return@LaunchedEffect
      if (id != request.highlightId) return@LaunchedEffect
      val rootTop = notesRootTopPx ?: return@LaunchedEffect
      lastRefinedHighlightToken = request.token
      refineScrollToActiveMatch(
        listState = notesListState,
        listRootTopPx = rootTop,
        bounds =
          ActiveFindMatchBounds(
            matchIndex = 0,
            topInRootPx = topInRoot,
            bottomInRootPx = bottomInRoot,
          ),
        topPaddingPx = topPaddingPx,
        bottomPaddingPx = bottomPaddingPx,
        safeTopMarginPx = safeTopMarginPx,
        safeBottomMarginPx = safeBottomMarginPx,
        scrollTolerancePx = scrollTolerancePx,
      )
    }

    val notesPadding =
      remember(topPadding, bottomPadding) {
        PaddingValues(top = topPadding + 16.dp, bottom = bottomPadding + 24.dp)
      }

    Row(modifier = modifier.fillMaxSize()) {
      Box(modifier = Modifier.weight(0.45f).fillMaxHeight()) {
        Column(
          modifier =
            Modifier.fillMaxSize()
              .verticalScroll(heroScrollState)
              .padding(
                top = topPadding + 16.dp,
                bottom = bottomPadding + 48.dp,
                start = 24.dp,
                end = 24.dp,
              ),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          PodcastHeroIdentity(
            readerPost = readerPost,
            resolvedCoverArtUrl = resolvedCoverArtUrl,
            artworkSize = 240.dp,
            fromScreen = fromScreen,
            authors = authors,
            sharedElementScope = sharedElementScope,
            onBookmarkClick = postActions.onBookmarkClick,
            onCommentsClick = postActions.onCommentsClick,
            onTogglePostRead = postActions.onTogglePostRead,
            onImageClick = postActions.onImageClick,
          )

          Spacer(Modifier.requiredHeight(16.dp))

          PodcastPlayerControlsBlock(
            modifier = bodyTransitionModifier,
            readerPost = readerPost,
            isPlayerAvailable = contentType.isPlayerAvailable,
            audioPlayerInstallationHint = audioPlayerInstallationHint,
            playbackStateFlow = playbackStateFlow,
            chapters = chapters,
            seekConfig = seekConfig,
            playbackActions = resolvedPlaybackActions,
            onOpenWebsite = postActions.onOpenWebsite,
          )
        }
      }

      LazyColumn(
        modifier =
          Modifier.weight(0.55f)
            .fillMaxHeight()
            .onGloballyPositioned { coords ->
              if (coords.isAttached) {
                notesRootTopPx = coords.localToRoot(Offset.Zero).y
              }
            }
            .readerContentWidthAndScrims(
              listState = notesListState,
              topPadding = topPadding,
              onContentWidthChanged = hostCallbacks.onContentWidthChange,
              backdropVisibilityProvider = backdropVisibilityProvider,
            ),
        state = notesListState,
        overscrollEffect = null,
        contentPadding = notesPadding,
      ) {
        podcastBodyItems(
          readerPost = readerPost,
          chapters = chapters,
          selectedTab = effectiveTab,
          onTabSelected = { selectedTab = it },
          activeChapterIndex = activeChapterIndex,
          timestampColumnWidth = timestampColumnWidth,
          isPlayerAvailable = contentType.isPlayerAvailable,
          onChapterClick = { chapter ->
            if (contentType.isPlayerAvailable) {
              onChapterClick(chapter)
            }
          },
          markdownContentState = markdownContentState,
          contentParsingProgress = contentParsingProgress,
          markdownComponents = markdownComponents,
          itemModifier = bodyTransitionModifier,
        )
      }
    }
  } else {
    val listState = rememberLazyListState()
    var listRootTopPx by remember(readerPost.id) { mutableStateOf<Float?>(null) }
    var isFindScrolling by remember(readerPost.id) { mutableStateOf(false) }
    var lastRefinedFindToken by remember(readerPost.id) { mutableLongStateOf(-1L) }

    DisposableEffect(readerPost.id, listState) {
      currentOnScrollStateChanged(listState)
      onDispose { currentOnScrollStateChanged(null) }
    }
    LaunchedEffect(
      readerPost.id,
      displayTitle,
      bylineText,
      markdownContentState,
      listState,
      resolveFindLazyIndex,
    ) {
      currentOnFindContextUpdated(
        ReaderPageFindContext(
          postId = readerPost.id,
          displayTitle = displayTitle,
          bylineText = bylineText,
          markdownContentState = markdownContentState,
          firstVisibleLazyIndexProvider = { listState.firstVisibleItemIndex },
          resolveLazyIndex = resolveFindLazyIndex,
        )
      )
    }

    LaunchedEffect(findScrollRequest?.token) {
      val request = findScrollRequest ?: return@LaunchedEffect
      if (
        request.match.target is ReaderFindTarget.MarkdownBlock &&
          selectedTab != PodcastContentTab.ShowNotes
      ) {
        selectedTab = PodcastContentTab.ShowNotes
        withFrameNanos {}
      }
      val targetIndex = resolveFindLazyIndex(request.match.target)
      if (listState.layoutInfo.visibleItemsInfo.none { it.index == targetIndex }) {
        val viewportHeightPx = listState.layoutInfo.viewportSize.height.toFloat()
        val usableHeightPx = (viewportHeightPx - topPaddingPx - bottomPaddingPx).coerceAtLeast(0f)
        val idealTopPx =
          (topPaddingPx + (usableHeightPx * 0.3f).coerceAtLeast(safeTopMarginPx)).roundToInt()
        isFindScrolling = true
        try {
          listState.scrollToReaderIndex(targetIndex = targetIndex, idealTopOffsetPx = idealTopPx)
        } finally {
          isFindScrolling = false
        }
      }
    }

    LaunchedEffect(findScrollRequest?.token, latestFindBounds, listRootTopPx, isFindScrolling) {
      val request = findScrollRequest ?: return@LaunchedEffect
      if (isFindScrolling || request.token == lastRefinedFindToken) return@LaunchedEffect
      val bounds = latestFindBounds ?: return@LaunchedEffect
      if (bounds.matchIndex != request.match.matchIndex) return@LaunchedEffect
      val rootTop = listRootTopPx ?: return@LaunchedEffect
      lastRefinedFindToken = request.token
      refineScrollToActiveMatch(
        listState = listState,
        listRootTopPx = rootTop,
        bounds = bounds,
        topPaddingPx = topPaddingPx,
        bottomPaddingPx = bottomPaddingPx,
        safeTopMarginPx = safeTopMarginPx,
        safeBottomMarginPx = safeBottomMarginPx,
        scrollTolerancePx = scrollTolerancePx,
      )
    }

    var isHighlightScrolling by remember(readerPost.id) { mutableStateOf(false) }
    var lastRefinedHighlightToken by remember(readerPost.id) { mutableLongStateOf(-1L) }

    LaunchedEffect(highlightScrollRequest?.token) {
      val request = highlightScrollRequest ?: return@LaunchedEffect
      if (selectedTab != PodcastContentTab.ShowNotes) {
        selectedTab = PodcastContentTab.ShowNotes
        withFrameNanos {}
      }
      val targetIndex = resolveFindLazyIndex(request.target)
      if (listState.layoutInfo.visibleItemsInfo.none { it.index == targetIndex }) {
        val viewportHeightPx = listState.layoutInfo.viewportSize.height.toFloat()
        val usableHeightPx = (viewportHeightPx - topPaddingPx - bottomPaddingPx).coerceAtLeast(0f)
        val idealTopPx =
          (topPaddingPx + (usableHeightPx * 0.25f).coerceAtLeast(safeTopMarginPx)).roundToInt()
        isHighlightScrolling = true
        try {
          listState.scrollToReaderIndex(targetIndex = targetIndex, idealTopOffsetPx = idealTopPx)
        } finally {
          isHighlightScrolling = false
        }
      }
    }

    LaunchedEffect(
      highlightScrollRequest?.token,
      latestJumpHighlightBounds,
      listRootTopPx,
      isHighlightScrolling,
    ) {
      val request = highlightScrollRequest ?: return@LaunchedEffect
      if (isHighlightScrolling || request.token == lastRefinedHighlightToken) return@LaunchedEffect
      val (id, topInRoot, bottomInRoot) = latestJumpHighlightBounds ?: return@LaunchedEffect
      if (id != request.highlightId) return@LaunchedEffect
      val rootTop = listRootTopPx ?: return@LaunchedEffect
      lastRefinedHighlightToken = request.token
      refineScrollToActiveMatch(
        listState = listState,
        listRootTopPx = rootTop,
        bounds =
          ActiveFindMatchBounds(
            matchIndex = 0,
            topInRootPx = topInRoot,
            bottomInRootPx = bottomInRoot,
          ),
        topPaddingPx = topPaddingPx,
        bottomPaddingPx = bottomPaddingPx,
        safeTopMarginPx = safeTopMarginPx,
        safeBottomMarginPx = safeBottomMarginPx,
        scrollTolerancePx = scrollTolerancePx,
      )
    }
    val backdropVisibilityProvider =
      remember(listState, fadeDistancePx) {
        {
          resolveReaderBackdropScrollVisibility(
            firstVisibleItemIndex = listState.firstVisibleItemIndex,
            firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
            fadeDistancePx = fadeDistancePx,
          )
        }
      }
    DisposableEffect(readerPost.id, backdropVisibilityProvider) {
      currentOnBackdropVisibilityProviderChanged(backdropVisibilityProvider)
      onDispose { currentOnBackdropVisibilityProviderChanged(null) }
    }

    val topPaddingPx = with(density) { topPadding.roundToPx() }

    val isHeroVisible by
      remember(listState, topPaddingPx) {
        derivedStateOf {
          val controlsItem =
            listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == HERO_CONTROLS_KEY }
          controlsItem != null && (controlsItem.offset + controlsItem.size) > topPaddingPx
        }
      }

    LaunchedEffect(isHeroVisible) { currentOnHeroVisibilityChanged(isHeroVisible) }

    val compactContentPadding =
      remember(bottomPadding) { PaddingValues(bottom = bottomPadding + 24.dp) }

    LazyColumn(
      modifier =
        modifier
          .fillMaxSize()
          .onGloballyPositioned { coords ->
            if (coords.isAttached) {
              listRootTopPx = coords.localToRoot(Offset.Zero).y
            }
          }
          .readerContentWidthAndScrims(
            listState = listState,
            topPadding = topPadding,
            onContentWidthChanged = hostCallbacks.onContentWidthChange,
            backdropVisibilityProvider = backdropVisibilityProvider,
          ),
      state = listState,
      overscrollEffect = null,
      contentPadding = compactContentPadding,
    ) {
      item(key = HERO_ARTWORK_KEY, contentType = HERO_ARTWORK_KEY) {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .padding(top = topPadding + 12.dp, start = 24.dp, end = 24.dp, bottom = 20.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          PodcastHeroIdentity(
            readerPost = readerPost,
            resolvedCoverArtUrl = resolvedCoverArtUrl,
            artworkSize = 224.dp,
            fromScreen = fromScreen,
            authors = authors,
            sharedElementScope = sharedElementScope,
            onBookmarkClick = postActions.onBookmarkClick,
            onCommentsClick = postActions.onCommentsClick,
            onTogglePostRead = postActions.onTogglePostRead,
            onImageClick = postActions.onImageClick,
          )
        }
      }

      item(key = HERO_CONTROLS_KEY, contentType = HERO_CONTROLS_KEY) {
        PodcastPlayerControlsBlock(
          modifier =
            Modifier.padding(horizontal = 24.dp)
              .padding(bottom = 24.dp)
              .then(bodyTransitionModifier),
          readerPost = readerPost,
          isPlayerAvailable = contentType.isPlayerAvailable,
          audioPlayerInstallationHint = audioPlayerInstallationHint,
          playbackStateFlow = playbackStateFlow,
          chapters = chapters,
          seekConfig = seekConfig,
          playbackActions = resolvedPlaybackActions,
          onOpenWebsite = postActions.onOpenWebsite,
        )
      }

      podcastBodyItems(
        readerPost = readerPost,
        chapters = chapters,
        selectedTab = effectiveTab,
        onTabSelected = { selectedTab = it },
        activeChapterIndex = activeChapterIndex,
        timestampColumnWidth = timestampColumnWidth,
        isPlayerAvailable = contentType.isPlayerAvailable,
        onChapterClick = { chapter ->
          if (contentType.isPlayerAvailable) {
            onChapterClick(chapter)
          }
        },
        markdownContentState = markdownContentState,
        contentParsingProgress = contentParsingProgress,
        markdownComponents = markdownComponents,
        itemModifier = bodyTransitionModifier,
      )
    }
  }
}
