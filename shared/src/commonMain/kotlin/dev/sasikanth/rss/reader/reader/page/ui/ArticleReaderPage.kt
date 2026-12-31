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

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mikepenz.markdown.compose.components.MarkdownComponents
import com.mikepenz.markdown.model.State
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.markdown.ActiveFindMatchBounds
import dev.sasikanth.rss.reader.markdown.ActiveSpeechHighlight
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.tts.ArticleSpeechSegment
import dev.sasikanth.rss.reader.media.tts.ArticleSpeechTarget
import dev.sasikanth.rss.reader.media.ui.MediaPlaybackActions
import dev.sasikanth.rss.reader.media.ui.MediaSeekConfig
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.reader.find.ReaderFindTarget
import dev.sasikanth.rss.reader.reader.page.ReaderProcessingProgress
import dev.sasikanth.rss.reader.reader.ui.READER_BACKDROP_SCROLL_FADE_DISTANCE
import dev.sasikanth.rss.reader.reader.ui.resolveReaderBackdropScrollVisibility
import dev.sasikanth.rss.reader.resources.icons.OpenBrowser
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.rememberReaderBodyTransitionModifier
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.noReaderContent
import twine.shared.generated.resources.openWebsite

@Composable
internal fun ArticleReaderPage(
  readerPost: ResolvedPost,
  showFullArticle: Boolean,
  page: Int,
  pagerState: PagerState,
  markdownContentState: State,
  contentParsingProgress: ReaderProcessingProgress,
  markdownComponents: MarkdownComponents,
  isDarkTheme: Boolean,
  themeVariant: ThemeVariant,
  fromScreen: ReaderScreenArgs.FromScreen,
  contentPaddingValues: PaddingValues,
  postActions: ReaderPagePostActions,
  hostCallbacks: ReaderPageHostCallbacks,
  modifier: Modifier = Modifier,
  authors: List<String> = emptyList(),
  sharedElementScope: PostSharedElementScope? = null,
  playbackStateFlow: StateFlow<PlaybackState>? = null,
  ttsState: ArticleTtsState = ArticleTtsState(),
  ttsActions: ArticleTtsActions = ArticleTtsActions(),
  seekConfig: MediaSeekConfig = MediaSeekConfig(),
  playbackActions: MediaPlaybackActions = MediaPlaybackActions(),
  searchAndHighlightState: ReaderSearchAndHighlightState = ReaderSearchAndHighlightState(),
  speechSegments: List<ArticleSpeechSegment> = emptyList(),
  speechSourceContent: String? = null,
  displayTitle: String = readerPost.title,
  bylineText: String? = null,
) {
  val currentOnScrollStateChanged by rememberUpdatedState(hostCallbacks.onScrollStateChange)
  val currentOnBackdropVisibilityProviderChanged by
    rememberUpdatedState(hostCallbacks.onBackdropVisibilityProviderChange)
  val currentOnFindContextUpdated by rememberUpdatedState(hostCallbacks.onFindContextUpdate)
  val currentOnHeroVisibilityChanged by rememberUpdatedState(hostCallbacks.onHeroVisibilityChange)

  val listState = rememberLazyListState()
  DisposableEffect(readerPost.id, listState) {
    currentOnScrollStateChanged(listState)
    onDispose { currentOnScrollStateChanged(null) }
  }
  val density = LocalDensity.current
  val isEInkMode = LocalEInkMode.current.enabled
  val fadeDistancePx = with(density) { READER_BACKDROP_SCROLL_FADE_DISTANCE.toPx() }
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

  val topPadding = contentPaddingValues.calculateTopPadding()
  val bottomPadding = contentPaddingValues.calculateBottomPadding()
  val topPaddingPx = with(density) { topPadding.toPx() }
  val bottomPaddingPx = with(density) { bottomPadding.toPx() }
  val safeTopMarginPx = with(density) { 40.dp.toPx() }
  val safeBottomMarginPx = with(density) { 88.dp.toPx() }
  val scrollTolerancePx = with(density) { 8.dp.toPx() }

  val lazyColumnContentPadding =
    remember(topPadding, bottomPadding) {
      PaddingValues(top = topPadding, bottom = bottomPadding + 48.dp)
    }
  val bodyTransitionModifier =
    rememberReaderBodyTransitionModifier(enabled = sharedElementScope != null)

  val isCurrentPage by
    remember(pagerState, page) { derivedStateOf { pagerState.currentPage == page } }

  val speechUiState by
    if (playbackStateFlow != null) {
      val initialSpeechUiState =
        remember(playbackStateFlow, readerPost.id) {
          val value = playbackStateFlow.value
          val active = value.playingPostId == readerPost.id && value.isSpeech
          ActiveArticleSpeechUiState(
            isActive = active,
            isPlaying = active && value.isPlaying,
            segmentIndex = if (active) value.speechSegmentIndex else null,
          )
        }
      remember(playbackStateFlow, readerPost.id) {
          playbackStateFlow
            .map { value ->
              val active = value.playingPostId == readerPost.id && value.isSpeech
              ActiveArticleSpeechUiState(
                isActive = active,
                isPlaying = active && value.isPlaying,
                segmentIndex = if (active) value.speechSegmentIndex else null,
              )
            }
            .distinctUntilChanged()
        }
        .collectAsStateWithLifecycle(initialSpeechUiState)
    } else {
      remember { mutableStateOf(ActiveArticleSpeechUiState()) }
    }

  val activeSegment: ArticleSpeechSegment? =
    remember(speechUiState, speechSegments, speechSourceContent, markdownContentState) {
      if (!speechUiState.isActive) return@remember null
      val segmentIndex = speechUiState.segmentIndex ?: return@remember null
      val successState = markdownContentState as? State.Success ?: return@remember null
      if (speechSourceContent != null && speechSourceContent != successState.content) {
        return@remember null
      }
      speechSegments.getOrNull(segmentIndex)
    }

  val isFindOpen = searchAndHighlightState.isFindOpen
  val findScrollRequest = searchAndHighlightState.findScrollRequest
  val latestFindBounds = searchAndHighlightState.latestFindBounds
  val highlightScrollRequest = searchAndHighlightState.highlightScrollRequest
  val latestJumpHighlightBounds = searchAndHighlightState.latestJumpHighlightBounds

  val headerItemsCount =
    1 +
      (if (ttsState.isSupported && playbackStateFlow != null) 1 else 0) +
      (if (contentParsingProgress == ReaderProcessingProgress.Loading) 1 else 0)

  val targetLazyIndex: Int? =
    when (val target = activeSegment?.target) {
      ArticleSpeechTarget.Title -> 0
      is ArticleSpeechTarget.MarkdownBlock -> headerItemsCount + target.blockIndex
      ArticleSpeechTarget.FallbackBody,
      null -> null
    }

  val sentenceHighlightColor =
    AppTheme.colorScheme.settledPrimary.copy(alpha = if (isDarkTheme) 0.14f else 0.10f)

  var listRootTopPx by remember(readerPost.id) { mutableStateOf<Float?>(null) }
  var measuredHighlightBounds by
    remember(readerPost.id) { mutableStateOf<MeasuredHighlightBounds?>(null) }
  var isAutoFollowEnabled by remember(readerPost.id) { mutableStateOf(true) }
  var didManuallyScrollAway by remember(readerPost.id) { mutableStateOf(false) }
  var isProgrammaticScroll by remember(readerPost.id) { mutableStateOf(false) }
  var seekSignal by remember(readerPost.id) { mutableIntStateOf(0) }
  var prevIsActive by remember(readerPost.id) { mutableStateOf(false) }
  var prevIsPlaying by remember(readerPost.id) { mutableStateOf(false) }
  var prevSegmentIndex by remember(readerPost.id) { mutableStateOf<Int?>(null) }
  var prevSeekSignal by remember(readerPost.id) { mutableIntStateOf(0) }

  val onHighlightBoundsMeasured =
    remember(readerPost.id) {
      { segmentIndex: Int, topInRootPx: Float, bottomInRootPx: Float ->
        measuredHighlightBounds =
          MeasuredHighlightBounds(
            segmentIndex = segmentIndex,
            topInRootPx = topInRootPx,
            bottomInRootPx = bottomInRootPx,
          )
      }
    }

  val onTitleHighlightBoundsMeasured =
    remember(activeSegment?.index, onHighlightBoundsMeasured) {
      val segIndex = activeSegment?.index
      if (segIndex != null && activeSegment.target is ArticleSpeechTarget.Title) {
        { topInRootPx: Float, bottomInRootPx: Float ->
          onHighlightBoundsMeasured(segIndex, topInRootPx, bottomInRootPx)
        }
      } else {
        null
      }
    }

  val activeBlockTarget = activeSegment?.target as? ArticleSpeechTarget.MarkdownBlock
  val activeSpeechHighlight =
    remember(activeSegment, activeBlockTarget, sentenceHighlightColor, onHighlightBoundsMeasured) {
      if (activeSegment != null && activeBlockTarget != null) {
        ActiveSpeechHighlight(
          segmentIndex = activeSegment.index,
          leafStartOffset = activeBlockTarget.leafStartOffset,
          leafEndOffset = activeBlockTarget.leafEndOffset,
          leafSegments = activeBlockTarget.leafSegments,
          activeSegmentIndexInLeaf = activeBlockTarget.segmentIndexInLeaf,
          highlightColor = sentenceHighlightColor,
          onHighlightBoundsMeasured = onHighlightBoundsMeasured,
        )
      } else {
        null
      }
    }

  fun isActiveTargetVisible(): Boolean {
    val segIndex = activeSegment?.index ?: return false
    val viewportHeightPx = listState.layoutInfo.viewportSize.height.toFloat()
    val visibleTop = topPaddingPx
    val visibleBottom = (viewportHeightPx - bottomPaddingPx).coerceAtLeast(visibleTop)
    val rootTop = listRootTopPx
    val bounds = measuredHighlightBounds
    if (bounds != null && bounds.segmentIndex == segIndex && rootTop != null) {
      val relTop = bounds.topInRootPx - rootTop
      val relBottom = bounds.bottomInRootPx - rootTop
      return relBottom > visibleTop && relTop < visibleBottom
    }
    val idx = targetLazyIndex ?: return false
    val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == idx } ?: return false
    return item.offset + item.size > visibleTop && item.offset < visibleBottom
  }

  LaunchedEffect(speechUiState, seekSignal) {
    val becameActive = speechUiState.isActive && !prevIsActive
    val resumed = speechUiState.isActive && speechUiState.isPlaying && !prevIsPlaying
    val seekTriggered = seekSignal != prevSeekSignal
    val nonSequentialJump =
      speechUiState.isActive &&
        prevSegmentIndex != null &&
        speechUiState.segmentIndex != null &&
        speechUiState.segmentIndex != prevSegmentIndex &&
        speechUiState.segmentIndex != prevSegmentIndex!! + 1

    if (!speechUiState.isActive) {
      measuredHighlightBounds = null
      isAutoFollowEnabled = true
      didManuallyScrollAway = false
    } else if (becameActive || resumed || seekTriggered || nonSequentialJump) {
      isAutoFollowEnabled = true
      didManuallyScrollAway = false
    } else if (!isAutoFollowEnabled && speechUiState.segmentIndex != prevSegmentIndex) {
      if (!isActiveTargetVisible()) {
        didManuallyScrollAway = true
      }
    }

    prevIsActive = speechUiState.isActive
    prevIsPlaying = speechUiState.isPlaying
    prevSegmentIndex = speechUiState.segmentIndex
    prevSeekSignal = seekSignal
  }

  LaunchedEffect(listState, speechUiState.isActive) {
    if (!speechUiState.isActive) return@LaunchedEffect
    listState.interactionSource.interactions.collect { interaction ->
      if (interaction is DragInteraction.Start && !isProgrammaticScroll) {
        isAutoFollowEnabled = false
      }
    }
  }

  LaunchedEffect(listState, speechUiState.isActive) {
    if (!speechUiState.isActive) return@LaunchedEffect
    snapshotFlow { listState.isScrollInProgress }
      .distinctUntilChanged()
      .collect { scrolling ->
        if (scrolling && !isProgrammaticScroll) {
          isAutoFollowEnabled = false
        } else if (!scrolling && !isAutoFollowEnabled) {
          if (!isActiveTargetVisible()) {
            didManuallyScrollAway = true
          } else if (didManuallyScrollAway) {
            isAutoFollowEnabled = true
            didManuallyScrollAway = false
          }
        }
      }
  }

  var isFindScrolling by remember(readerPost.id) { mutableStateOf(false) }
  var lastRefinedFindToken by remember(readerPost.id) { mutableLongStateOf(-1L) }
  var isHighlightScrolling by remember(readerPost.id) { mutableStateOf(false) }
  var lastRefinedHighlightToken by remember(readerPost.id) { mutableLongStateOf(-1L) }

  val resolveFindLazyIndex =
    remember(headerItemsCount) {
      { target: ReaderFindTarget ->
        when (target) {
          ReaderFindTarget.HeaderTitle,
          ReaderFindTarget.HeaderByline -> 0
          is ReaderFindTarget.MarkdownBlock -> headerItemsCount + target.blockIndex
        }
      }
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
    isAutoFollowEnabled = false
    val targetIndex = resolveFindLazyIndex(request.match.target)
    val isAlreadyVisible = listState.layoutInfo.visibleItemsInfo.any { it.index == targetIndex }
    if (!isAlreadyVisible) {
      val viewportHeightPx = listState.layoutInfo.viewportSize.height.toFloat()
      val usableHeightPx = (viewportHeightPx - topPaddingPx - bottomPaddingPx).coerceAtLeast(0f)
      val idealTopPx =
        (topPaddingPx + (usableHeightPx * 0.3f).coerceAtLeast(safeTopMarginPx)).roundToInt()
      isFindScrolling = true
      isProgrammaticScroll = true
      try {
        listState.scrollToReaderIndex(
          targetIndex = targetIndex,
          idealTopOffsetPx = idealTopPx,
          instant = isEInkMode,
        )
      } finally {
        isProgrammaticScroll = false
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
    isProgrammaticScroll = true
    try {
      refineScrollToActiveMatch(
        listState = listState,
        listRootTopPx = rootTop,
        bounds = bounds,
        topPaddingPx = topPaddingPx,
        bottomPaddingPx = bottomPaddingPx,
        safeTopMarginPx = safeTopMarginPx,
        safeBottomMarginPx = safeBottomMarginPx,
        scrollTolerancePx = scrollTolerancePx,
        instant = isEInkMode,
      )
    } finally {
      isProgrammaticScroll = false
    }
  }

  LaunchedEffect(highlightScrollRequest?.token) {
    val request = highlightScrollRequest ?: return@LaunchedEffect
    isAutoFollowEnabled = false
    val targetIndex = resolveFindLazyIndex(request.target)
    if (listState.layoutInfo.visibleItemsInfo.none { it.index == targetIndex }) {
      val viewportHeightPx = listState.layoutInfo.viewportSize.height.toFloat()
      val usableHeightPx = (viewportHeightPx - topPaddingPx - bottomPaddingPx).coerceAtLeast(0f)
      val idealTopPx =
        (topPaddingPx + (usableHeightPx * 0.25f).coerceAtLeast(safeTopMarginPx)).roundToInt()
      isHighlightScrolling = true
      isProgrammaticScroll = true
      try {
        listState.scrollToReaderIndex(
          targetIndex = targetIndex,
          idealTopOffsetPx = idealTopPx,
          instant = isEInkMode,
        )
      } finally {
        isProgrammaticScroll = false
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
    isProgrammaticScroll = true
    try {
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
        instant = isEInkMode,
      )
    } finally {
      isProgrammaticScroll = false
    }
  }

  LaunchedEffect(
    speechUiState.isActive,
    speechUiState.isPlaying,
    isCurrentPage,
    isAutoFollowEnabled,
    isFindOpen,
    activeSegment?.index,
    measuredHighlightBounds,
    targetLazyIndex,
    listRootTopPx,
  ) {
    if (
      !speechUiState.isActive ||
        !speechUiState.isPlaying ||
        !isCurrentPage ||
        !isAutoFollowEnabled ||
        isFindOpen
    ) {
      return@LaunchedEffect
    }
    val segIndex = activeSegment?.index ?: return@LaunchedEffect
    val idx = targetLazyIndex ?: return@LaunchedEffect
    val viewportHeightPx = listState.layoutInfo.viewportSize.height.toFloat()
    if (viewportHeightPx <= 0f) return@LaunchedEffect

    val safeTopPx = topPaddingPx + safeTopMarginPx
    val safeBottomPx =
      (viewportHeightPx - bottomPaddingPx - safeBottomMarginPx).coerceAtLeast(safeTopPx)
    val usableHeightPx = (viewportHeightPx - topPaddingPx - bottomPaddingPx).coerceAtLeast(0f)
    val idealTopPx = topPaddingPx + (usableHeightPx * 0.25f).coerceAtLeast(safeTopMarginPx)

    val rootTop = listRootTopPx
    val bounds = measuredHighlightBounds?.takeIf { it.segmentIndex == segIndex }
    val scrollAnimSpec =
      tween<Float>(durationMillis = AUTO_SCROLL_DURATION_MS, easing = FastOutSlowInEasing)

    if (bounds != null && rootTop != null) {
      val relTop = bounds.topInRootPx - rootTop
      val relBottom = bounds.bottomInRootPx - rootTop
      val outsideComfortBand = relTop < safeTopPx || relBottom > safeBottomPx
      val delta = relTop - idealTopPx
      if (outsideComfortBand && abs(delta) > scrollTolerancePx) {
        isProgrammaticScroll = true
        try {
          if (isEInkMode) listState.scrollBy(delta)
          else listState.animateScrollBy(delta, scrollAnimSpec)
        } finally {
          isProgrammaticScroll = false
        }
      }
      return@LaunchedEffect
    }

    val visibleItem = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == idx }
    if (visibleItem == null) {
      isProgrammaticScroll = true
      try {
        if (isEInkMode) {
          listState.scrollToItem(index = idx, scrollOffset = -idealTopPx.roundToInt())
        } else {
          listState.animateScrollToItem(index = idx, scrollOffset = -idealTopPx.roundToInt())
        }
      } finally {
        isProgrammaticScroll = false
      }
    } else if (
      visibleItem.offset < safeTopPx || visibleItem.offset + visibleItem.size > safeBottomPx
    ) {
      val delta = visibleItem.offset - idealTopPx
      if (abs(delta) > scrollTolerancePx) {
        isProgrammaticScroll = true
        try {
          if (isEInkMode) listState.scrollBy(delta)
          else listState.animateScrollBy(delta, scrollAnimSpec)
        } finally {
          isProgrammaticScroll = false
        }
      }
    }
  }

  if (ttsState.isSupported && playbackStateFlow != null) {
    val topPaddingRoundPx = with(density) { topPadding.roundToPx() }
    val isSpeechControlsVisible by
      remember(listState, topPaddingRoundPx) {
        derivedStateOf {
          val controlsItem =
            listState.layoutInfo.visibleItemsInfo.firstOrNull {
              it.key == ARTICLE_SPEECH_CONTROLS_KEY
            }
          controlsItem != null && (controlsItem.offset + controlsItem.size) > topPaddingRoundPx
        }
      }
    LaunchedEffect(isSpeechControlsVisible) {
      currentOnHeroVisibilityChanged(isSpeechControlsVisible)
    }
  } else {
    LaunchedEffect(readerPost.id) { currentOnHeroVisibilityChanged(true) }
  }

  val articlePlaybackActions =
    remember(playbackActions, readerPost.id) {
      playbackActions.copy(
        onSeek = { position ->
          seekSignal++
          playbackActions.onSeek(position)
        },
        onSeekForward = {
          seekSignal++
          playbackActions.onSeekForward()
        },
        onSeekBackward = {
          seekSignal++
          playbackActions.onSeekBackward()
        },
      )
    }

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
    contentPadding = lazyColumnContentPadding,
  ) {
    item(key = "reader-header", contentType = "reader-header") {
      PostHeader(
        modifier = Modifier.padding(bottom = if (ttsState.isSupported) 16.dp else 36.dp),
        readerPost = readerPost,
        showFullArticle = showFullArticle,
        page = page,
        pagerState = pagerState,
        darkTheme = isDarkTheme,
        themeVariant = themeVariant,
        fromScreen = fromScreen,
        onBookmarkClick = postActions.onBookmarkClick,
        onCommentsClick = postActions.onCommentsClick,
        onMarkAsUnread = postActions.onMarkAsUnread,
        onImageClick = postActions.onImageClick,
        authors = authors,
        sharedElementScope = sharedElementScope,
        isTitleSpeechHighlighted = activeSegment?.target is ArticleSpeechTarget.Title,
        speechHighlightColor = sentenceHighlightColor,
        onTitleHighlightBoundsMeasure = onTitleHighlightBoundsMeasured,
      )
    }

    if (ttsState.isSupported && playbackStateFlow != null) {
      item(key = ARTICLE_SPEECH_CONTROLS_KEY, contentType = ARTICLE_SPEECH_CONTROLS_KEY) {
        DisableSelection {
          ArticleSpeechControlsBlock(
            readerPostId = readerPost.id,
            playbackStateFlow = playbackStateFlow,
            ttsState = ttsState,
            ttsActions = ttsActions,
            seekConfig = seekConfig,
            playbackActions = articlePlaybackActions,
            modifier =
              Modifier.padding(horizontal = 24.dp)
                .padding(bottom = 24.dp)
                .then(bodyTransitionModifier),
          )
        }
      }
    }

    if (contentParsingProgress == ReaderProcessingProgress.Loading) {
      item(key = "progress-indicator", contentType = "progress-indicator") {
        ReaderProgressIndicator(modifier = bodyTransitionModifier)
      }
    }

    when (markdownContentState) {
      is State.Success -> {
        readerMarkdownItems(
          postId = readerPost.id,
          markdownContentState = markdownContentState,
          markdownComponents = markdownComponents,
          itemModifier = bodyTransitionModifier,
          activeSpeechBlockKey = activeBlockTarget?.blockKey,
          activeSpeechHighlight = activeSpeechHighlight,
        )
      }
      else -> {
        if (contentParsingProgress == ReaderProcessingProgress.Idle) {
          item(key = "no-reader-content", contentType = "no-reader-content") {
            DisableSelection {
              Column(
                modifier =
                  Modifier.fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 24.dp)
                    .then(bodyTransitionModifier),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
              ) {
                Text(
                  text = stringResource(Res.string.noReaderContent),
                  style = MaterialTheme.typography.bodyMedium,
                  color = AppTheme.colorScheme.onSurfaceVariant,
                  textAlign = TextAlign.Center,
                )

                if (readerPost.link.isNotBlank()) {
                  TranslucentButton(
                    text = stringResource(Res.string.openWebsite),
                    leadingIcon = TwineIcons.OpenBrowser,
                    onClick = postActions.onOpenWebsite,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Immutable
private data class ActiveArticleSpeechUiState(
  val isActive: Boolean = false,
  val isPlaying: Boolean = false,
  val segmentIndex: Int? = null,
)

@Immutable
private data class MeasuredHighlightBounds(
  val segmentIndex: Int,
  val topInRootPx: Float,
  val bottomInRootPx: Float,
)

private const val ARTICLE_SPEECH_CONTROLS_KEY = "article-speech-controls"
private const val AUTO_SCROLL_DURATION_MS = 350
