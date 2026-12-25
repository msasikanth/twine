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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import com.mikepenz.markdown.compose.components.MarkdownComponents
import com.mikepenz.markdown.model.State
import dev.sasikanth.rss.reader.components.InverseButton
import dev.sasikanth.rss.reader.components.ToggleableButtonGroup
import dev.sasikanth.rss.reader.components.ToggleableButtonItem
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.core.model.local.MediaChapter
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.data.repository.AudioSeekDuration
import dev.sasikanth.rss.reader.home.ui.AudioDownloadStatusIndicator
import dev.sasikanth.rss.reader.home.ui.PostActions
import dev.sasikanth.rss.reader.home.ui.rememberAudioDownloadActionState
import dev.sasikanth.rss.reader.markdown.ActiveFindMatchBounds
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.reader.ReaderContentType
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.reader.find.READER_FIND_HEADER_TITLE_KEY
import dev.sasikanth.rss.reader.reader.find.ReaderFindTarget
import dev.sasikanth.rss.reader.reader.page.ReaderProcessingProgress
import dev.sasikanth.rss.reader.reader.resolvePostListImageUrl
import dev.sasikanth.rss.reader.reader.ui.ImageClickEvent
import dev.sasikanth.rss.reader.reader.ui.READER_BACKDROP_SCROLL_FADE_DISTANCE
import dev.sasikanth.rss.reader.reader.ui.resolveReaderBackdropScrollVisibility
import dev.sasikanth.rss.reader.resources.icons.OpenBrowser
import dev.sasikanth.rss.reader.resources.icons.Play
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalPostSharedTransitionState
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.rememberPostSharedImageTransition
import dev.sasikanth.rss.reader.ui.rememberReaderBodyTransitionModifier
import dev.sasikanth.rss.reader.ui.twineSoftPressIndication
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.LocalWindowSizeClass
import dev.sasikanth.rss.reader.utils.formatCompactDuration
import dev.sasikanth.rss.reader.utils.formatRelativeTime
import dev.sasikanth.rss.reader.utils.truncateForDisplay
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.openWebsite
import twine.shared.generated.resources.play
import twine.shared.generated.resources.readerChapterSponsor
import twine.shared.generated.resources.readerChapters
import twine.shared.generated.resources.readerShowNotes

private const val HERO_ARTWORK_KEY = "podcast-hero-artwork"
private const val HERO_CONTROLS_KEY = "podcast-hero-controls"
private val ChapterTimestampShape = SmoothRoundedCornerShape(8.dp)
private val ChapterTimestampHorizontalPadding = 10.dp
private val ChapterRowShape = SmoothRoundedCornerShape(14.dp)

private enum class PodcastContentTab {
  ShowNotes,
  Chapters,
}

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
  onBookmarkClick: () -> Unit,
  onCommentsClick: () -> Unit,
  onTogglePostRead: () -> Unit,
  onImageClick: (ImageClickEvent) -> Unit,
  onPlayClick: () -> Unit,
  onPlayAtClick: (Long) -> Unit,
  onChapterClick: (MediaChapter) -> Unit,
  onPauseClick: () -> Unit,
  onResumeClick: () -> Unit,
  onSeek: (Long) -> Unit,
  onSeekForward: () -> Unit,
  onSeekBackward: () -> Unit,
  seekForwardDuration: AudioSeekDuration,
  seekBackwardDuration: AudioSeekDuration,
  onSeekForwardDurationChange: (AudioSeekDuration) -> Unit,
  onSeekBackwardDurationChange: (AudioSeekDuration) -> Unit,
  onPlaybackSpeedChange: (Float) -> Unit,
  onOpenSleepTimer: () -> Unit,
  onOpenWebsite: () -> Unit,
  onHeroVisibilityChanged: (Boolean) -> Unit,
  onContentWidthChanged: (Dp) -> Unit,
  modifier: Modifier = Modifier,
  authors: List<String> = emptyList(),
  sharedElementScope: PostSharedElementScope? = null,
  onBackdropVisibilityProviderChanged: ((() -> Float)?) -> Unit = {},
  onScrollStateChanged: (LazyListState?) -> Unit = {},
  displayTitle: String = readerPost.title,
  bylineText: String? = null,
  findScrollRequest: ReaderFindScrollRequest? = null,
  latestFindBounds: ActiveFindMatchBounds? = null,
  onFindContextUpdated: (ReaderPageFindContext) -> Unit = {},
  highlightScrollRequest: ReaderHighlightScrollRequest? = null,
  latestJumpHighlightBounds: Triple<String, Float, Float>? = null,
) {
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

  val handlePlayClick =
    remember(playbackStateFlow, readerPost.id, onResumeClick, onPlayClick) {
      {
        if (playbackStateFlow.value.playingPostId == readerPost.id) {
          onResumeClick()
        } else {
          onPlayClick()
        }
      }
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

  val bodyTransitionModifier =
    rememberReaderBodyTransitionModifier(enabled = sharedElementScope != null)

  if (isWideLayout) {
    LaunchedEffect(readerPost.id) { onHeroVisibilityChanged(true) }

    val heroScrollState = rememberScrollState()
    val backdropVisibilityProvider =
      remember(heroScrollState, fadeDistancePx) {
        { resolveReaderBackdropScrollVisibility(heroScrollState.value, fadeDistancePx) }
      }
    DisposableEffect(readerPost.id, backdropVisibilityProvider) {
      onBackdropVisibilityProviderChanged(backdropVisibilityProvider)
      onDispose { onBackdropVisibilityProviderChanged(null) }
    }

    val notesListState = rememberLazyListState()
    var notesRootTopPx by remember(readerPost.id) { mutableStateOf<Float?>(null) }
    var isFindScrolling by remember(readerPost.id) { mutableStateOf(false) }
    var lastRefinedFindToken by remember(readerPost.id) { mutableLongStateOf(-1L) }

    DisposableEffect(readerPost.id, notesListState) {
      onScrollStateChanged(notesListState)
      onDispose { onScrollStateChanged(null) }
    }
    LaunchedEffect(
      readerPost.id,
      displayTitle,
      bylineText,
      markdownContentState,
      notesListState,
      resolveFindLazyIndex,
    ) {
      onFindContextUpdated(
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
            onBookmarkClick = onBookmarkClick,
            onCommentsClick = onCommentsClick,
            onTogglePostRead = onTogglePostRead,
            onImageClick = onImageClick,
          )

          Spacer(Modifier.requiredHeight(16.dp))

          PodcastPlayerControlsBlock(
            modifier = bodyTransitionModifier,
            readerPost = readerPost,
            isPlayerAvailable = contentType.isPlayerAvailable,
            audioPlayerInstallationHint = audioPlayerInstallationHint,
            playbackStateFlow = playbackStateFlow,
            chapters = chapters,
            onPlayClick = handlePlayClick,
            onPlayAtClick = onPlayAtClick,
            onPauseClick = onPauseClick,
            onSeek = onSeek,
            onSeekForward = onSeekForward,
            onSeekBackward = onSeekBackward,
            seekForwardDuration = seekForwardDuration,
            seekBackwardDuration = seekBackwardDuration,
            onSeekForwardDurationChange = onSeekForwardDurationChange,
            onSeekBackwardDurationChange = onSeekBackwardDurationChange,
            onPlaybackSpeedChange = onPlaybackSpeedChange,
            onSleepTimerClick = onOpenSleepTimer,
            onOpenWebsite = onOpenWebsite,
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
              onContentWidthChanged = onContentWidthChanged,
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
      onScrollStateChanged(listState)
      onDispose { onScrollStateChanged(null) }
    }
    LaunchedEffect(
      readerPost.id,
      displayTitle,
      bylineText,
      markdownContentState,
      listState,
      resolveFindLazyIndex,
    ) {
      onFindContextUpdated(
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
      onBackdropVisibilityProviderChanged(backdropVisibilityProvider)
      onDispose { onBackdropVisibilityProviderChanged(null) }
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

    LaunchedEffect(isHeroVisible) { onHeroVisibilityChanged(isHeroVisible) }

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
            onContentWidthChanged = onContentWidthChanged,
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
            onBookmarkClick = onBookmarkClick,
            onCommentsClick = onCommentsClick,
            onTogglePostRead = onTogglePostRead,
            onImageClick = onImageClick,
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
          onPlayClick = handlePlayClick,
          onPlayAtClick = onPlayAtClick,
          onPauseClick = onPauseClick,
          onSeek = onSeek,
          onSeekForward = onSeekForward,
          onSeekBackward = onSeekBackward,
          seekForwardDuration = seekForwardDuration,
          seekBackwardDuration = seekBackwardDuration,
          onSeekForwardDurationChange = onSeekForwardDurationChange,
          onSeekBackwardDurationChange = onSeekBackwardDurationChange,
          onPlaybackSpeedChange = onPlaybackSpeedChange,
          onSleepTimerClick = onOpenSleepTimer,
          onOpenWebsite = onOpenWebsite,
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

@Composable
private fun PodcastHeroIdentity(
  readerPost: ResolvedPost,
  resolvedCoverArtUrl: String?,
  artworkSize: Dp,
  fromScreen: ReaderScreenArgs.FromScreen,
  authors: List<String>,
  sharedElementScope: PostSharedElementScope?,
  onBookmarkClick: () -> Unit,
  onCommentsClick: () -> Unit,
  onTogglePostRead: () -> Unit,
  onImageClick: (ImageClickEvent) -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val peerCornerRadius =
    LocalPostSharedTransitionState.current?.sourceImageCornerRadiusFor(readerPost.id) ?: 16.dp
  val imageTransition =
    rememberPostSharedImageTransition(
      scope = sharedElementScope,
      postId = readerPost.id,
      ownCornerRadius = 24.dp,
      peerCornerRadius = peerCornerRadius,
    )
  val bodyTransitionModifier =
    rememberReaderBodyTransitionModifier(enabled = sharedElementScope != null)

  DisableSelection {
    Box(modifier = imageTransition.modifier) {
      PodcastArtworkHero(
        postId = readerPost.id,
        artworkUrl = resolvedCoverArtUrl,
        feedIcon = readerPost.feedIcon,
        feedHomepageLink = readerPost.feedHomepageLink,
        showFeedFavIcon = readerPost.showFeedFavIcon,
        size = artworkSize,
        fallbackPlaceholderUrl = readerPost.resolvePostListImageUrl(),
        externalCornerRadiusProvider = imageTransition.cornerRadiusProvider,
        suppressDecoration = imageTransition.isOverlayTransitionActive,
        onImageClick = onImageClick,
      )
    }
  }

  Spacer(Modifier.requiredHeight(20.dp))

  val displayTitle =
    remember(readerPost.title, readerPost.description) {
      readerPost.title.ifBlank { readerPost.description }.truncateForDisplay()
    }
  val titleStyle =
    MaterialTheme.typography.titleLarge.let {
      remember(it) { it.copy(fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
    }
  val titleColorProducer = remember(colorScheme) { ColorProducer { colorScheme.onSurface } }
  ReaderFindHighlightText(
    modifier = bodyTransitionModifier,
    text = displayTitle,
    leafKey = READER_FIND_HEADER_TITLE_KEY,
    style = titleStyle,
    colorProducer = titleColorProducer,
    maxLines = if (readerPost.title.isBlank()) 4 else Int.MAX_VALUE,
    overflow = TextOverflow.Ellipsis,
  )

  if (authors.isNotEmpty()) {
    Spacer(Modifier.requiredHeight(6.dp))
    ReaderAuthorsByline(
      authors = authors,
      textAlign = TextAlign.Center,
      maxLines = 2,
      modifier = bodyTransitionModifier,
    )
  }

  Spacer(Modifier.requiredHeight(12.dp))

  DisableSelection {
    val (audioDownloadStatus, onAudioDownloadAction) = rememberAudioDownloadActionState(readerPost)
    var showDropdown by remember { mutableStateOf(false) }

    Row(
      modifier = Modifier.fillMaxWidth().then(bodyTransitionModifier),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
        FeedIcon(
          icon = readerPost.feedIcon,
          homepageLink = readerPost.feedHomepageLink,
          showFeedFavIcon = readerPost.showFeedFavIcon,
          contentDescription = null,
          modifier = Modifier.requiredSize(18.dp),
        )

        Spacer(Modifier.requiredWidth(6.dp))

        Text(
          modifier = Modifier.weight(1f, fill = false),
          text = readerPost.feedName,
          style = MaterialTheme.typography.labelMedium,
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        Text(
          modifier = Modifier.padding(horizontal = 6.dp),
          text = Constants.BULLET_POINT,
          style = MaterialTheme.typography.labelMedium,
          color = colorScheme.outline,
          maxLines = 1,
        )

        Text(
          text = readerPost.date.formatRelativeTime(),
          style = MaterialTheme.typography.labelMedium,
          color = colorScheme.outline,
          maxLines = 1,
        )

        val durationLabel = formatCompactDuration(readerPost.audioDuration)
        if (durationLabel != null) {
          Text(
            modifier = Modifier.padding(horizontal = 6.dp),
            text = Constants.BULLET_POINT,
            style = MaterialTheme.typography.labelMedium,
            color = colorScheme.outline,
            maxLines = 1,
          )

          Text(
            text = durationLabel,
            style = MaterialTheme.typography.labelMedium,
            color = colorScheme.outline,
            maxLines = 1,
          )
        }

        if (audioDownloadStatus != null) {
          Spacer(Modifier.requiredWidth(6.dp))
          AudioDownloadStatusIndicator(status = audioDownloadStatus)
        }
      }

      Spacer(Modifier.requiredWidth(8.dp))

      PostActions(
        postLink = readerPost.link,
        postBookmarked = readerPost.bookmarked,
        postRead = readerPost.read,
        config = ReaderPostMetadataConfig,
        commentsLink = readerPost.commentsLink,
        showDropdown = showDropdown,
        alwaysShowMarkAsUnread = false,
        hideMarkAsOptions =
          fromScreen == ReaderScreenArgs.FromScreen.Bookmarks ||
            fromScreen == ReaderScreenArgs.FromScreen.Highlights,
        onDropdownChange = { showDropdown = it },
        onBookmarkClick = onBookmarkClick,
        onCommentsClick = onCommentsClick,
        audioDownloadStatus = audioDownloadStatus,
        onAudioDownloadAction = onAudioDownloadAction,
        togglePostReadClick = onTogglePostRead,
      )
    }
  }
}

@Composable
private fun PodcastPlayerControlsBlock(
  readerPost: ResolvedPost,
  isPlayerAvailable: Boolean,
  audioPlayerInstallationHint: String?,
  playbackStateFlow: StateFlow<PlaybackState>,
  chapters: List<MediaChapter>,
  onPlayClick: () -> Unit,
  onPlayAtClick: (Long) -> Unit,
  onPauseClick: () -> Unit,
  onSeek: (Long) -> Unit,
  onSeekForward: () -> Unit,
  onSeekBackward: () -> Unit,
  seekForwardDuration: AudioSeekDuration,
  seekBackwardDuration: AudioSeekDuration,
  onSeekForwardDurationChange: (AudioSeekDuration) -> Unit,
  onSeekBackwardDurationChange: (AudioSeekDuration) -> Unit,
  onPlaybackSpeedChange: (Float) -> Unit,
  onSleepTimerClick: () -> Unit,
  onOpenWebsite: () -> Unit,
  modifier: Modifier = Modifier,
) {
  DisableSelection {
    if (isPlayerAvailable) {
      val hasSavedProgress = readerPost.audioProgress > 0L && readerPost.audioDuration > 0L
      val initialShowFullPlayer =
        remember(playbackStateFlow, readerPost.id, hasSavedProgress) {
          hasSavedProgress ||
            playbackStateFlow.value.let {
              it.playingPostId == readerPost.id &&
                (it.isPlaying || it.buffering || it.duration > 0L)
            }
        }
      val showFullPlayer by
        remember(playbackStateFlow, readerPost.id, hasSavedProgress) {
            playbackStateFlow
              .map { state ->
                hasSavedProgress ||
                  (state.playingPostId == readerPost.id &&
                    (state.isPlaying || state.buffering || state.duration > 0L))
              }
              .distinctUntilChanged()
          }
          .collectAsStateWithLifecycle(initialShowFullPlayer)

      AnimatedContent(
        targetState = showFullPlayer,
        modifier = modifier.fillMaxWidth(),
        transitionSpec = {
          fadeIn(FloatingEnterEffectSpec) togetherWith
            fadeOut(FloatingExitEffectSpec) using
            SizeTransform(clip = false) { _, _ -> ExtendedControlsAnimationSpec }
        },
        label = "podcastPlayerControls",
      ) { expanded ->
        if (expanded) {
          Column(modifier = Modifier.fillMaxWidth()) {
            MediaPlaybackScrubber(
              modifier = Modifier.padding(bottom = 16.dp),
              playbackStateFlow = playbackStateFlow,
              settledPostId = readerPost.id,
              onSeek = onSeek,
              chapters = chapters,
              fallbackPosition = readerPost.audioProgress,
              fallbackDuration = readerPost.audioDuration,
              onSeekBeforePlay = onPlayAtClick,
            )

            MediaTransportControls(
              playbackStateFlow = playbackStateFlow,
              settledPostId = readerPost.id,
              seekForwardDuration = seekForwardDuration,
              seekBackwardDuration = seekBackwardDuration,
              onPlayClick = onPlayClick,
              onPauseClick = onPauseClick,
              onSeekForward = onSeekForward,
              onSeekBackward = onSeekBackward,
              onSeekForwardDurationChange = onSeekForwardDurationChange,
              onSeekBackwardDurationChange = onSeekBackwardDurationChange,
              onPlaybackSpeedChange = onPlaybackSpeedChange,
              onSleepTimerClick = onSleepTimerClick,
              alwaysShowExtendedControls = true,
            )
          }
        } else {
          val colorScheme = AppTheme.colorScheme
          val haptic = LocalHapticFeedback.current
          val interactionSource = remember { MutableInteractionSource() }
          val indication =
            remember(colorScheme) {
              twineSoftPressIndication(color = { colorScheme.inverseOnSurface })
            }
          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Row(
              modifier =
                Modifier.requiredHeightIn(min = 48.dp)
                  .clip(CircleShape)
                  .drawBehind { drawRect(colorScheme.inverseSurface) }
                  .clickable(
                    interactionSource = interactionSource,
                    indication = indication,
                    role = Role.Button,
                    onClick = {
                      haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                      onPlayClick()
                    },
                  )
                  .padding(start = 20.dp, end = 24.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                modifier = Modifier.requiredSize(20.dp),
                imageVector = TwineIcons.Play,
                contentDescription = null,
                tint = colorScheme.inverseOnSurface,
              )
              Text(
                text = stringResource(Res.string.play),
                style = MaterialTheme.typography.labelLarge,
                color = colorScheme.inverseOnSurface,
                maxLines = 1,
              )
            }
          }
        }
      }
    } else {
      Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        MediaUnavailableBanner(installationHint = audioPlayerInstallationHint)

        if (readerPost.link.isNotBlank()) {
          InverseButton(
            text = stringResource(Res.string.openWebsite),
            icon = TwineIcons.OpenBrowser,
            onClick = onOpenWebsite,
          )
        }
      }
    }
  }
}

private fun LazyListScope.podcastBodyItems(
  readerPost: ResolvedPost,
  chapters: List<MediaChapter>,
  selectedTab: PodcastContentTab,
  onTabSelected: (PodcastContentTab) -> Unit,
  activeChapterIndex: Int,
  timestampColumnWidth: Dp,
  isPlayerAvailable: Boolean,
  onChapterClick: (MediaChapter) -> Unit,
  markdownContentState: State,
  contentParsingProgress: ReaderProcessingProgress,
  markdownComponents: MarkdownComponents,
  itemModifier: Modifier = Modifier,
) {
  if (chapters.isNotEmpty()) {
    item(key = "podcast-content-tabs", contentType = "podcast-content-tabs") {
      DisableSelection {
        val showNotesLabel = stringResource(Res.string.readerShowNotes)
        val chaptersLabel = stringResource(Res.string.readerChapters)
        val tabItems =
          remember(selectedTab, showNotesLabel, chaptersLabel) {
            listOf(
              ToggleableButtonItem(
                label = showNotesLabel,
                isSelected = selectedTab == PodcastContentTab.ShowNotes,
                identifier = PodcastContentTab.ShowNotes,
              ),
              ToggleableButtonItem(
                label = chaptersLabel,
                isSelected = selectedTab == PodcastContentTab.Chapters,
                identifier = PodcastContentTab.Chapters,
              ),
            )
          }

        ToggleableButtonGroup(
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 24.dp)
              .padding(bottom = 16.dp)
              .then(itemModifier),
          items = tabItems,
          onItemSelected = { item ->
            val tab = item.identifier as? PodcastContentTab ?: return@ToggleableButtonGroup
            onTabSelected(tab)
          },
        )
      }
    }
  }

  when (selectedTab) {
    PodcastContentTab.Chapters if chapters.isNotEmpty() -> {
      itemsIndexed(
        items = chapters,
        key = { index, chapter -> "chapter:$index:${chapter.timestampMs}" },
        contentType = { _, _ -> "podcast-chapter" },
      ) { index, chapter ->
        DisableSelection {
          PodcastChapterRow(
            chapter = chapter,
            isActive = index == activeChapterIndex,
            enabled = isPlayerAvailable,
            timestampColumnWidth = timestampColumnWidth,
            onClick = { onChapterClick(chapter) },
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp).then(itemModifier),
          )
        }
      }
    }
    else -> {
      if (contentParsingProgress == ReaderProcessingProgress.Loading) {
        item(key = "progress-indicator", contentType = "progress-indicator") {
          ReaderProgressIndicator(modifier = itemModifier)
        }
      }

      if (markdownContentState is State.Success) {
        readerMarkdownItems(
          postId = readerPost.id,
          markdownContentState = markdownContentState,
          markdownComponents = markdownComponents,
          itemModifier = itemModifier,
        )
      }
    }
  }
}

@Composable
private fun PodcastChapterRow(
  chapter: MediaChapter,
  isActive: Boolean,
  enabled: Boolean,
  timestampColumnWidth: Dp,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val pillBackground =
    when {
      isActive -> colorScheme.inverseSurface
      chapter.isSponsor -> colorScheme.surfaceContainer
      else -> colorScheme.surfaceContainerHigh
    }
  val pillTextColor =
    if (isActive) {
      colorScheme.inverseOnSurface
    } else {
      colorScheme.onSurfaceVariant
    }
  val titleColor =
    when {
      isActive -> colorScheme.onSurface
      chapter.isSponsor -> colorScheme.onSurfaceVariant
      else -> colorScheme.onSurface
    }

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(ChapterRowShape)
        .semantics { role = Role.Button }
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      modifier = Modifier.widthIn(min = timestampColumnWidth),
      contentAlignment = Alignment.CenterEnd,
    ) {
      Box(
        modifier =
          Modifier.background(pillBackground, ChapterTimestampShape)
            .padding(horizontal = ChapterTimestampHorizontalPadding, vertical = 4.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = chapter.formattedTime,
          style =
            MaterialTheme.typography.labelMedium.copy(
              fontFeatureSettings = "tnum",
              fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
            ),
          color = pillTextColor,
          textAlign = TextAlign.End,
          maxLines = 1,
          softWrap = false,
        )
      }
    }

    Text(
      modifier = Modifier.weight(1f),
      text = chapter.title,
      style =
        if (isActive) {
          MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
        } else {
          MaterialTheme.typography.bodyMedium
        },
      color = titleColor,
      textAlign = TextAlign.Start,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )

    if (chapter.isSponsor) {
      Box(
        modifier =
          Modifier.background(colorScheme.secondary.copy(alpha = 0.16f), ChapterTimestampShape)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = stringResource(Res.string.readerChapterSponsor),
          style = MaterialTheme.typography.labelSmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
      }
    }
  }
}

private fun PlaybackState.resolveActiveChapterIndex(
  postId: String,
  chapters: List<MediaChapter>,
): Int {
  if (playingPostId != postId || chapters.isEmpty()) return -1
  val index = chapters.indexOfLast { it.timestampMs <= currentPosition }
  if (index < 0) return -1
  val endMs = chapters[index].endTimestampMs
  return if (endMs != null && currentPosition >= endMs) -1 else index
}
