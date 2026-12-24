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

import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mikepenz.markdown.compose.LocalImageTransformer
import com.mikepenz.markdown.compose.LocalMarkdownAnimations
import com.mikepenz.markdown.compose.LocalMarkdownAnnotator
import com.mikepenz.markdown.compose.LocalMarkdownColors
import com.mikepenz.markdown.compose.LocalMarkdownComponents
import com.mikepenz.markdown.compose.LocalMarkdownDimens
import com.mikepenz.markdown.compose.LocalMarkdownPadding
import com.mikepenz.markdown.compose.LocalMarkdownTypography
import com.mikepenz.markdown.compose.LocalReferenceLinkHandler
import com.mikepenz.markdown.compose.MarkdownElement
import com.mikepenz.markdown.compose.components.MarkdownComponents
import com.mikepenz.markdown.compose.components.markdownComponents
import com.mikepenz.markdown.m3.markdownColor
import com.mikepenz.markdown.m3.markdownTypography
import com.mikepenz.markdown.model.DefaultMarkdownAnimation
import com.mikepenz.markdown.model.ReferenceLinkHandlerImpl
import com.mikepenz.markdown.model.State
import com.mikepenz.markdown.model.markdownAnnotator
import com.mikepenz.markdown.model.markdownDimens
import com.mikepenz.markdown.model.markdownPadding
import dev.sasikanth.rss.reader.app.LocalIsFloatingPane
import dev.sasikanth.rss.reader.app.foldablePaneSurfaceColor
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.data.repository.AudioSeekDuration
import dev.sasikanth.rss.reader.home.ui.PostMetadataConfig
import dev.sasikanth.rss.reader.markdown.ActiveFindMatchBounds
import dev.sasikanth.rss.reader.markdown.ActiveSpeechHighlight
import dev.sasikanth.rss.reader.markdown.CoilMarkdownTransformer
import dev.sasikanth.rss.reader.markdown.LocalActiveSpeechHighlight
import dev.sasikanth.rss.reader.markdown.LocalMarkdownAnnotatorSettings
import dev.sasikanth.rss.reader.markdown.LocalMarkdownTextColorProducer
import dev.sasikanth.rss.reader.markdown.LocalOnVideoClick
import dev.sasikanth.rss.reader.markdown.LocalReaderContentWidth
import dev.sasikanth.rss.reader.markdown.LocalReaderFindPresentation
import dev.sasikanth.rss.reader.markdown.MarkdownVideo
import dev.sasikanth.rss.reader.markdown.ReaderFindPresentation
import dev.sasikanth.rss.reader.markdown.rememberAnnotatorSettings
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.tts.ArticleTtsModelState
import dev.sasikanth.rss.reader.media.tts.ArticleTtsVoice
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.reader.ReaderContentType
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.reader.find.ReaderFindMatch
import dev.sasikanth.rss.reader.reader.find.ReaderFindTarget
import dev.sasikanth.rss.reader.reader.page.ReaderPageViewModel
import dev.sasikanth.rss.reader.reader.page.ReaderProcessingProgress
import dev.sasikanth.rss.reader.reader.ui.ImageClickEvent
import dev.sasikanth.rss.reader.reader.ui.LocalOnImageClick
import dev.sasikanth.rss.reader.reader.ui.LocalReaderChromeController
import dev.sasikanth.rss.reader.reader.ui.LocalReaderIsCurrentPageProvider
import dev.sasikanth.rss.reader.reader.ui.READER_BACKDROP_SCROLL_FADE_DISTANCE
import dev.sasikanth.rss.reader.reader.ui.readerChromeNestedScroll
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalImageSharedElementScopeKey
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.verticalAlphaEdgeFade
import dev.sasikanth.rss.reader.utils.LocalAmoledSetting
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.truncateForDisplay
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Instant
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.ast.ASTNode
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.readerPostByline

private const val TOP_SCRIM_OPAQUE_THRESHOLD = 200f
private const val READER_DISTANT_SCROLL_THRESHOLD = 12
private const val READER_DISTANT_SCROLL_PRESNAP_OFFSET = 6
internal val ReaderHorizontalPadding = 48.dp
internal val ReaderPostMetadataConfig =
  PostMetadataConfig(
    showUnreadIndicator = false,
    showToggleReadUnreadOption = true,
    enablePostSource = false,
  )
private val NoOpAnimateTextSize: Modifier.() -> Modifier = { this }
private val ReaderMarkdownAnimations = DefaultMarkdownAnimation(NoOpAnimateTextSize)

@Immutable internal data class ReaderFindScrollRequest(val token: Long, val match: ReaderFindMatch)

@Immutable
internal data class ReaderPageFindContext(
  val postId: String,
  val displayTitle: String,
  val bylineText: String?,
  val markdownContentState: State,
  val firstVisibleLazyIndexProvider: () -> Int,
  val resolveLazyIndex: (ReaderFindTarget) -> Int,
)

internal suspend fun LazyListState.scrollToReaderIndex(targetIndex: Int, idealTopOffsetPx: Int) {
  val safeTarget = targetIndex.coerceAtLeast(0)
  val distance = safeTarget - firstVisibleItemIndex
  if (abs(distance) > READER_DISTANT_SCROLL_THRESHOLD) {
    val snapIndex =
      if (distance > 0) {
        (safeTarget - READER_DISTANT_SCROLL_PRESNAP_OFFSET).coerceAtLeast(0)
      } else {
        (safeTarget + READER_DISTANT_SCROLL_PRESNAP_OFFSET).coerceAtLeast(0)
      }
    scrollToItem(index = snapIndex, scrollOffset = 0)
  }
  animateScrollToItem(index = safeTarget, scrollOffset = -idealTopOffsetPx)
}

internal suspend fun refineScrollToActiveMatch(
  listState: LazyListState,
  listRootTopPx: Float,
  bounds: ActiveFindMatchBounds,
  topPaddingPx: Float,
  bottomPaddingPx: Float,
  safeTopMarginPx: Float,
  safeBottomMarginPx: Float,
  scrollTolerancePx: Float,
) {
  val viewportHeightPx = listState.layoutInfo.viewportSize.height.toFloat()
  if (viewportHeightPx > 0f) {
    val safeTopPx = topPaddingPx + safeTopMarginPx
    val safeBottomPx =
      (viewportHeightPx - bottomPaddingPx - safeBottomMarginPx).coerceAtLeast(safeTopPx)
    val usableHeightPx = (viewportHeightPx - topPaddingPx - bottomPaddingPx).coerceAtLeast(0f)
    val idealTopPx = topPaddingPx + (usableHeightPx * 0.3f).coerceAtLeast(safeTopMarginPx)
    val relTop = bounds.topInRootPx - listRootTopPx
    val relBottom = bounds.bottomInRootPx - listRootTopPx
    if (relTop < safeTopPx || relBottom > safeBottomPx) {
      val delta = relTop - idealTopPx
      if (abs(delta) > scrollTolerancePx) {
        listState.animateScrollBy(delta)
      }
    }
  }

  val hScroll = bounds.horizontalScrollState
  val hViewport = bounds.horizontalViewportWidthPx
  if (
    hScroll != null && hViewport > 0 && bounds.rightInScrollContentPx > bounds.leftInScrollContentPx
  ) {
    val paddingPx = (hViewport * 0.12f).coerceAtMost(48f)
    val visibleLeft = hScroll.value.toFloat()
    val visibleRight = visibleLeft + hViewport
    val targetScroll =
      when {
        bounds.leftInScrollContentPx - paddingPx < visibleLeft ->
          (bounds.leftInScrollContentPx - paddingPx).roundToInt().coerceIn(0, hScroll.maxValue)
        bounds.rightInScrollContentPx + paddingPx > visibleRight ->
          (bounds.rightInScrollContentPx + paddingPx - hViewport)
            .roundToInt()
            .coerceIn(0, hScroll.maxValue)
        else -> null
      }
    if (targetScroll != null && abs(targetScroll - hScroll.value) > scrollTolerancePx) {
      hScroll.animateScrollTo(targetScroll)
    }
  }
}

@Composable
internal fun ReaderPage(
  pageViewModel: ReaderPageViewModel,
  readerPost: ResolvedPost,
  showFullArticle: Boolean,
  page: Int,
  pagerState: PagerState,
  markdownComponents: MarkdownComponents,
  playbackStateFlow: StateFlow<PlaybackState>,
  isDarkTheme: Boolean,
  themeVariant: ThemeVariant,
  fromScreen: ReaderScreenArgs.FromScreen,
  onBookmarkClick: () -> Unit,
  onMarkAsUnread: () -> Unit,
  onTogglePostRead: () -> Unit,
  onImageClick: (ImageClickEvent) -> Unit,
  onWatchVideo: (String) -> Unit,
  onOpenWebsite: () -> Unit,
  onPauseAudio: () -> Unit,
  onResumeAudio: () -> Unit,
  onSeekAudio: (Long) -> Unit,
  onSeekForward: () -> Unit,
  onSeekBackward: () -> Unit,
  seekForwardDuration: AudioSeekDuration,
  seekBackwardDuration: AudioSeekDuration,
  onSeekForwardDurationChange: (AudioSeekDuration) -> Unit,
  onSeekBackwardDurationChange: (AudioSeekDuration) -> Unit,
  onPlaybackSpeedChange: (Float) -> Unit,
  onOpenSleepTimer: () -> Unit,
  onHeroVisibilityChanged: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  contentPaddingValues: PaddingValues = PaddingValues(),
  sharedElementScope: PostSharedElementScope? = null,
  onBackdropVisibilityProviderChanged: ((() -> Float)?) -> Unit = {},
  onScrollStateChanged: (LazyListState?) -> Unit = {},
  onResolvedCoverArtUrlChanged: (String?) -> Unit = {},
  onVideoClick: (MarkdownVideo) -> Unit = {},
  isArticleTtsSupported: Boolean = false,
  articleTtsModelState: ArticleTtsModelState = ArticleTtsModelState.Unsupported,
  articleTtsVoiceId: Int = 0,
  articleTtsVoices: List<ArticleTtsVoice> = emptyList(),
  articleTtsEstimatedDownloadBytes: Long = 0L,
  onListenArticleClick: () -> Unit = {},
  onStopAudio: () -> Unit = {},
  onDownloadArticleTtsModel: () -> Unit = {},
  onCancelArticleTtsModelDownload: () -> Unit = {},
  onArticleTtsVoiceChange: (Int) -> Unit = {},
  isFindOpen: Boolean = false,
  findPresentation: ReaderFindPresentation? = null,
  findScrollRequest: ReaderFindScrollRequest? = null,
  onFindContextUpdated: (ReaderPageFindContext) -> Unit = {},
) {
  val markdownContentState by pageViewModel.contentState.collectAsStateWithLifecycle()
  val contentParsingProgress by pageViewModel.parsingProgress.collectAsStateWithLifecycle()
  val resolvedCoverArtUrl by pageViewModel.resolvedCoverArtUrl.collectAsStateWithLifecycle()
  val chapters by pageViewModel.chapters.collectAsStateWithLifecycle()
  val authors by pageViewModel.authors.collectAsStateWithLifecycle()
  val speechSegments by pageViewModel.speechSegments.collectAsStateWithLifecycle()
  val speechSourceContent by pageViewModel.speechSourceContent.collectAsStateWithLifecycle()

  var latestFindBounds by remember(readerPost.id) { mutableStateOf<ActiveFindMatchBounds?>(null) }
  LaunchedEffect(findPresentation == null) {
    if (findPresentation == null) {
      latestFindBounds = null
    }
  }
  val pageFindPresentation =
    remember(findPresentation, readerPost.id) {
      findPresentation?.copy(onActiveMatchBoundsMeasured = { bounds -> latestFindBounds = bounds })
    }
  val displayTitle =
    remember(readerPost.title, readerPost.description) {
      readerPost.title.ifBlank { readerPost.description }.truncateForDisplay()
    }
  val formattedAuthors = remember(authors) { authors.joinToString(", ") }
  val bylineText =
    if (authors.isNotEmpty()) {
      stringResource(Res.string.readerPostByline, formattedAuthors)
    } else {
      null
    }

  val linkHandler = LocalLinkHandler.current
  val coroutineScope = rememberCoroutineScope()
  val contentType = pageViewModel.contentType
  val onCommentsClick =
    remember(readerPost.commentsLink, linkHandler) {
      {
        val commentsLink = readerPost.commentsLink
        if (!commentsLink.isNullOrBlank()) {
          coroutineScope.launch { linkHandler.openLink(commentsLink) }
        }
        Unit
      }
    }

  LaunchedEffect(contentType, readerPost.id) {
    if (contentType is ReaderContentType.Video) {
      onHeroVisibilityChanged(true)
    }
  }

  LaunchedEffect(contentType, readerPost.id, resolvedCoverArtUrl) {
    if (contentType is ReaderContentType.Podcast) {
      onResolvedCoverArtUrlChanged(resolvedCoverArtUrl)
    }
  }

  val isCurrentPageProvider = remember(pagerState, page) { { pagerState.currentPage == page } }

  ProvideReaderMarkdownLocals(
    markdownComponents = markdownComponents,
    onImageClick = onImageClick,
    onVideoClick = onVideoClick,
    findPresentation = pageFindPresentation,
  ) { updateContentWidth ->
    CompositionLocalProvider(LocalReaderIsCurrentPageProvider provides isCurrentPageProvider) {
      Box(modifier = modifier.clipToBounds()) {
        when (contentType) {
          ReaderContentType.Article -> {
            ArticleReaderPage(
              modifier = Modifier.fillMaxSize(),
              readerPost = readerPost,
              showFullArticle = showFullArticle,
              page = page,
              pagerState = pagerState,
              markdownContentState = markdownContentState,
              contentParsingProgress = contentParsingProgress,
              markdownComponents = markdownComponents,
              isDarkTheme = isDarkTheme,
              themeVariant = themeVariant,
              fromScreen = fromScreen,
              contentPaddingValues = contentPaddingValues,
              onBookmarkClick = onBookmarkClick,
              onCommentsClick = onCommentsClick,
              onMarkAsUnread = onMarkAsUnread,
              onOpenWebsite = onOpenWebsite,
              onImageClick = onImageClick,
              onContentWidthChanged = updateContentWidth,
              authors = authors,
              sharedElementScope = sharedElementScope,
              onBackdropVisibilityProviderChanged = onBackdropVisibilityProviderChanged,
              onScrollStateChanged = onScrollStateChanged,
              playbackStateFlow = playbackStateFlow,
              isArticleTtsSupported = isArticleTtsSupported,
              articleTtsModelState = articleTtsModelState,
              articleTtsVoiceId = articleTtsVoiceId,
              articleTtsVoices = articleTtsVoices,
              articleTtsEstimatedDownloadBytes = articleTtsEstimatedDownloadBytes,
              seekForwardDuration = seekForwardDuration,
              seekBackwardDuration = seekBackwardDuration,
              onListenArticleClick = onListenArticleClick,
              onPauseAudio = onPauseAudio,
              onResumeAudio = onResumeAudio,
              onStopAudio = onStopAudio,
              onSeekAudio = onSeekAudio,
              onSeekForward = onSeekForward,
              onSeekBackward = onSeekBackward,
              onSeekForwardDurationChange = onSeekForwardDurationChange,
              onSeekBackwardDurationChange = onSeekBackwardDurationChange,
              onPlaybackSpeedChange = onPlaybackSpeedChange,
              onOpenSleepTimer = onOpenSleepTimer,
              onDownloadArticleTtsModel = onDownloadArticleTtsModel,
              onCancelArticleTtsModelDownload = onCancelArticleTtsModelDownload,
              onArticleTtsVoiceChange = onArticleTtsVoiceChange,
              onHeroVisibilityChanged = onHeroVisibilityChanged,
              speechSegments = speechSegments,
              speechSourceContent = speechSourceContent,
              displayTitle = displayTitle,
              bylineText = bylineText,
              isFindOpen = isFindOpen,
              findScrollRequest = findScrollRequest,
              latestFindBounds = latestFindBounds,
              onFindContextUpdated = onFindContextUpdated,
            )
          }
          is ReaderContentType.Podcast -> {
            PodcastReaderPage(
              modifier = Modifier.fillMaxSize(),
              readerPost = readerPost,
              contentType = contentType,
              resolvedCoverArtUrl = resolvedCoverArtUrl,
              chapters = chapters,
              markdownContentState = markdownContentState,
              contentParsingProgress = contentParsingProgress,
              markdownComponents = markdownComponents,
              playbackStateFlow = playbackStateFlow,
              audioPlayerInstallationHint = pageViewModel.audioPlayer.installationHint,
              fromScreen = fromScreen,
              contentPaddingValues = contentPaddingValues,
              onBookmarkClick = onBookmarkClick,
              onCommentsClick = onCommentsClick,
              onTogglePostRead = onTogglePostRead,
              onImageClick = onImageClick,
              onPlayClick = pageViewModel::playAudio,
              onPlayAtClick = pageViewModel::playAudioAt,
              onChapterClick = pageViewModel::playChapter,
              onPauseClick = onPauseAudio,
              onResumeClick = onResumeAudio,
              onSeek = onSeekAudio,
              onSeekForward = onSeekForward,
              onSeekBackward = onSeekBackward,
              seekForwardDuration = seekForwardDuration,
              seekBackwardDuration = seekBackwardDuration,
              onSeekForwardDurationChange = onSeekForwardDurationChange,
              onSeekBackwardDurationChange = onSeekBackwardDurationChange,
              onPlaybackSpeedChange = onPlaybackSpeedChange,
              onOpenSleepTimer = onOpenSleepTimer,
              onOpenWebsite = onOpenWebsite,
              onHeroVisibilityChanged = onHeroVisibilityChanged,
              onContentWidthChanged = updateContentWidth,
              authors = authors,
              sharedElementScope = sharedElementScope,
              onBackdropVisibilityProviderChanged = onBackdropVisibilityProviderChanged,
              onScrollStateChanged = onScrollStateChanged,
              displayTitle = displayTitle,
              bylineText = bylineText,
              findScrollRequest = findScrollRequest,
              latestFindBounds = latestFindBounds,
              onFindContextUpdated = onFindContextUpdated,
            )
          }
          is ReaderContentType.Video -> {
            VideoReaderPage(
              modifier = Modifier.fillMaxSize(),
              readerPost = readerPost,
              contentType = contentType,
              markdownContentState = markdownContentState,
              contentParsingProgress = contentParsingProgress,
              markdownComponents = markdownComponents,
              fromScreen = fromScreen,
              contentPaddingValues = contentPaddingValues,
              onWatchVideo = onWatchVideo,
              onBookmarkClick = onBookmarkClick,
              onCommentsClick = onCommentsClick,
              onMarkAsUnread = onMarkAsUnread,
              onContentWidthChanged = updateContentWidth,
              authors = authors,
              sharedElementScope = sharedElementScope,
              onBackdropVisibilityProviderChanged = onBackdropVisibilityProviderChanged,
              onScrollStateChanged = onScrollStateChanged,
              displayTitle = displayTitle,
              bylineText = bylineText,
              findScrollRequest = findScrollRequest,
              latestFindBounds = latestFindBounds,
              onFindContextUpdated = onFindContextUpdated,
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun ProvideReaderMarkdownLocals(
  markdownComponents: MarkdownComponents,
  onImageClick: (ImageClickEvent) -> Unit,
  onVideoClick: (MarkdownVideo) -> Unit = {},
  findPresentation: ReaderFindPresentation? = null,
  content: @Composable (updateContentWidth: (Dp) -> Unit) -> Unit,
) {
  val shouldBlockImage = LocalBlockImage.current
  val colorScheme = AppTheme.colorScheme
  val settledPrimary = colorScheme.settledPrimary
  val settledOnSurface = colorScheme.settledOnSurface
  val settledOutlineVariant = colorScheme.settledOutlineVariant

  val textSelectionColors =
    remember(settledPrimary) {
      TextSelectionColors(
        handleColor = settledPrimary,
        backgroundColor = settledPrimary.copy(alpha = 0.4f),
      )
    }
  val referenceLinkHandler = remember { ReferenceLinkHandlerImpl() }
  val padding = markdownPadding(block = 12.dp)
  val dimens = markdownDimens(tableCellWidth = 140.dp, tableCellPadding = 12.dp)
  val annotator =
    remember(shouldBlockImage) {
      markdownAnnotator(
        annotate = { _, node -> node.type == MarkdownElementTypes.IMAGE && shouldBlockImage }
      )
    }
  val colors =
    markdownColor(
      text = settledOnSurface,
      codeBackground = settledOnSurface.copy(alpha = 0.1f),
      dividerColor = settledOutlineVariant,
      tableBackground = settledOnSurface.copy(alpha = 0.02f),
    )
  val materialTypography = MaterialTheme.typography
  val textLinkStyles =
    remember(materialTypography.bodyLarge, settledPrimary) {
      TextLinkStyles(
        materialTypography.bodyLarge
          .copy(
            fontWeight = FontWeight.Bold,
            textDecoration = TextDecoration.Underline,
            color = settledPrimary,
          )
          .toSpanStyle()
      )
    }
  val typography =
    markdownTypography(
      h1 = materialTypography.displaySmall,
      h2 = materialTypography.headlineLarge,
      h3 = materialTypography.headlineMedium,
      h4 = materialTypography.headlineSmall,
      h5 = materialTypography.titleLarge,
      h6 = materialTypography.titleMedium,
      textLink = textLinkStyles,
    )
  val codeSpanStyle =
    remember(typography.inlineCode, colors.inlineCodeBackground) {
      typography.inlineCode.copy(background = colors.inlineCodeBackground).toSpanStyle()
    }
  val highlightSpanStyle =
    remember(colors.highlightText, colors.highlightBackground) {
      SpanStyle(color = colors.highlightText, background = colors.highlightBackground)
    }
  val annotatorSettings =
    rememberAnnotatorSettings(
      linkTextSpanStyle = typography.textLink,
      codeSpanStyle = codeSpanStyle,
      annotator = annotator,
      referenceLinkHandler = referenceLinkHandler,
      highlightSpanStyle = highlightSpanStyle,
    )
  val markdownTextColorProducer = remember(colorScheme) { ColorProducer { colorScheme.onSurface } }
  val readerContentWidth = remember { mutableStateOf(Dp.Unspecified) }
  val readerContentWidthProvider = remember(readerContentWidth) { { readerContentWidth.value } }
  val updateContentWidth =
    remember(readerContentWidth) {
      { widthDp: Dp ->
        if (readerContentWidth.value != widthDp) {
          readerContentWidth.value = widthDp
        }
      }
    }

  val selectionState = remember { SelectionState() }
  CompositionLocalProvider(LocalTextSelectionColors provides textSelectionColors) {
    SelectionContainer(state = selectionState) {
      CompositionLocalProvider(
        LocalOnImageClick provides onImageClick,
        LocalOnVideoClick provides onVideoClick,
        LocalMarkdownComponents provides markdownComponents,
        LocalReferenceLinkHandler provides referenceLinkHandler,
        LocalMarkdownPadding provides padding,
        LocalMarkdownDimens provides dimens,
        LocalImageTransformer provides CoilMarkdownTransformer,
        LocalMarkdownAnnotator provides annotator,
        LocalMarkdownAnimations provides ReaderMarkdownAnimations,
        LocalMarkdownColors provides colors,
        LocalMarkdownTypography provides typography,
        LocalMarkdownAnnotatorSettings provides annotatorSettings,
        LocalMarkdownTextColorProducer provides markdownTextColorProducer,
        LocalReaderContentWidth provides readerContentWidthProvider,
        LocalReaderFindPresentation provides findPresentation,
      ) {
        content(updateContentWidth)
      }
    }
  }
}

@Composable
internal fun Modifier.readerContentWidthAndScrims(
  listState: LazyListState,
  topPadding: Dp,
  onContentWidthChanged: (Dp) -> Unit,
  horizontalPadding: Dp = ReaderHorizontalPadding,
  backdropVisibilityProvider: (() -> Float)? = null,
): Modifier {
  val density = LocalDensity.current
  val isFloatingPane = LocalIsFloatingPane.current
  val chromeController = LocalReaderChromeController.current
  val isCurrentPageProvider = LocalReaderIsCurrentPageProvider.current
  val chromeVisibilityProvider = chromeController?.visibilityProvider
  val statusBarTopPx = if (isFloatingPane) 0f else WindowInsets.statusBars.getTop(density).toFloat()
  val topScrimSolidPx = with(density) { topPadding.toPx() }
  val topScrimFadePx = with(density) { 56.dp.toPx() }
  val hiddenTopFadePx = if (statusBarTopPx > 0f) with(density) { 24.dp.toPx() } else 0f
  val bottomScrimHeightPx = with(density) { 80.dp.toPx() }
  val topFadeSolidPxProvider =
    remember(statusBarTopPx, topScrimSolidPx, chromeVisibilityProvider) {
      if (chromeVisibilityProvider == null) {
        null
      } else {
        {
          val v = chromeVisibilityProvider().coerceIn(0f, 1f)
          statusBarTopPx + (topScrimSolidPx - statusBarTopPx) * v
        }
      }
    }
  val topFadeDistancePxProvider =
    remember(hiddenTopFadePx, topScrimFadePx, chromeVisibilityProvider) {
      if (chromeVisibilityProvider == null) {
        null
      } else {
        {
          val v = chromeVisibilityProvider().coerceIn(0f, 1f)
          hiddenTopFadePx + (topScrimFadePx - hiddenTopFadePx) * v
        }
      }
    }
  val topScrimAlphaProvider =
    remember(listState) {
      {
        if (listState.firstVisibleItemIndex == 0) {
          (listState.firstVisibleItemScrollOffset / TOP_SCRIM_OPAQUE_THRESHOLD).coerceIn(0f, 1f)
        } else {
          1f
        }
      }
    }
  val bottomScrimAlphaProvider =
    remember(listState) { { if (listState.canScrollForward) 1f else 0f } }

  val isDarkTheme = AppTheme.isDark
  val useAmoled = LocalAmoledSetting.current
  val colorScheme = AppTheme.colorScheme
  val fadeColorProvider =
    remember(isFloatingPane, colorScheme, isDarkTheme, useAmoled) {
      {
        if (isFloatingPane) {
          foldablePaneSurfaceColor(
            colorScheme = colorScheme,
            isDarkTheme = isDarkTheme,
            useAmoled = useAmoled,
          )
        } else {
          colorScheme.backdrop
        }
      }
    }
  val backdropFadeDistancePx = with(density) { READER_BACKDROP_SCROLL_FADE_DISTANCE.toPx() }
  val useAlphaCutoutTopProvider =
    remember(backdropVisibilityProvider, listState, backdropFadeDistancePx) {
      if (backdropVisibilityProvider != null) {
        { backdropVisibilityProvider() > 0.001f }
      } else {
        {
          listState.firstVisibleItemIndex == 0 &&
            listState.firstVisibleItemScrollOffset < backdropFadeDistancePx
        }
      }
    }

  return this.readerChromeNestedScroll(
      listState = listState,
      chromeScrollState = chromeController?.scrollState,
      isCurrentPageProvider = isCurrentPageProvider,
    )
    .onSizeChanged { intSize ->
      val widthDp = with(density) { (intSize.width.toDp() - horizontalPadding).coerceAtLeast(0.dp) }
      onContentWidthChanged(widthDp)
    }
    .verticalAlphaEdgeFade(
      topFadeSolidPx = topScrimSolidPx,
      topFadeDistancePx = topScrimFadePx,
      topFadeSolidPxProvider = topFadeSolidPxProvider,
      topFadeDistancePxProvider = topFadeDistancePxProvider,
      topAlphaProvider = topScrimAlphaProvider,
      bottomFadeHeightPx = bottomScrimHeightPx,
      bottomAlphaProvider = bottomScrimAlphaProvider,
      fadeColor = Color.Unspecified,
      fadeColorProvider = fadeColorProvider,
      useAlphaCutoutTopProvider = useAlphaCutoutTopProvider,
    )
}

internal fun LazyListScope.readerMarkdownItems(
  postId: String,
  markdownContentState: State.Success,
  markdownComponents: MarkdownComponents,
  horizontalPadding: Dp = 24.dp,
  itemModifier: Modifier = Modifier,
  activeSpeechBlockKey: String? = null,
  activeSpeechHighlight: ActiveSpeechHighlight? = null,
) {
  items(
    items = markdownContentState.node.children,
    key = { it.markdownNodeKey() },
    contentType = { it.type.name },
  ) { node ->
    val nodeKey = node.markdownNodeKey()
    val itemHighlight = if (nodeKey == activeSpeechBlockKey) activeSpeechHighlight else null
    CompositionLocalProvider(
      LocalImageSharedElementScopeKey provides "$postId:$nodeKey",
      LocalActiveSpeechHighlight provides itemHighlight,
    ) {
      Box(modifier = Modifier.padding(horizontal = horizontalPadding).then(itemModifier)) {
        MarkdownElement(
          node = node,
          components = markdownComponents,
          content = markdownContentState.content,
          includeSpacer = true,
        )
      }
    }
  }
}

@Composable
internal fun ReaderProgressIndicator(modifier: Modifier = Modifier) {
  Box(
    modifier = modifier.fillMaxWidth().padding(vertical = 16.dp),
    contentAlignment = Alignment.Center,
  ) {
    LinearProgressIndicator(
      trackColor = AppTheme.colorScheme.surfaceContainerLow,
      color = AppTheme.colorScheme.primary,
    )
  }
}

internal fun ASTNode.markdownNodeKey(): String {
  return "${type.name}:$startOffset:$endOffset"
}

internal fun nextPlaybackSpeed(currentSpeed: Float): Float {
  val currentIndex = PlaybackSpeedOptions.indexOf(currentSpeed)
  if (currentIndex == -1) return 1.0f
  return PlaybackSpeedOptions[(currentIndex + 1) % PlaybackSpeedOptions.size]
}

@Preview(locale = "en")
@Composable
private fun ReaderPagePreview() {
  val samplePost =
    ResolvedPost(
      id = "",
      sourceId = "",
      title = "Post Title",
      description = "Post Description",
      link = "",
      imageUrl = null,
      audioUrl = null,
      date = Instant.fromEpochMilliseconds(0),
      createdAt = Instant.fromEpochMilliseconds(0),
      commentsLink = null,
      flags = emptySet(),
      feedName = "Feed Name",
      feedIcon = "",
      feedHomepageLink = "",
      alwaysFetchFullArticle = false,
      showFeedFavIcon = true,
      feedContentReadingTime = 0,
    )
  val components = markdownComponents()

  AppTheme {
    ProvideReaderMarkdownLocals(markdownComponents = components, onImageClick = {}) { updateWidth ->
      ArticleReaderPage(
        readerPost = samplePost,
        showFullArticle = false,
        page = 0,
        pagerState = rememberPagerState { 1 },
        markdownContentState = State.Loading(),
        contentParsingProgress = ReaderProcessingProgress.Idle,
        markdownComponents = components,
        isDarkTheme = false,
        themeVariant = ThemeVariant.Dynamic,
        fromScreen = ReaderScreenArgs.FromScreen.Home,
        contentPaddingValues = PaddingValues(),
        onBookmarkClick = {},
        onCommentsClick = {},
        onMarkAsUnread = {},
        onOpenWebsite = {},
        onImageClick = {},
        onContentWidthChanged = updateWidth,
      )
    }
  }
}
