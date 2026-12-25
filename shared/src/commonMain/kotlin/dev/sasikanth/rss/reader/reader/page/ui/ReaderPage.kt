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
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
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
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.core.model.local.PostHighlight
import dev.sasikanth.rss.reader.core.model.local.PostNote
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
import dev.sasikanth.rss.reader.markdown.LocalReaderHighlightsPresentation
import dev.sasikanth.rss.reader.markdown.LocalReaderSelectionBoundsRegistry
import dev.sasikanth.rss.reader.markdown.MarkdownVideo
import dev.sasikanth.rss.reader.markdown.ReaderFindPresentation
import dev.sasikanth.rss.reader.markdown.ReaderHighlightsPresentation
import dev.sasikanth.rss.reader.markdown.ReaderSelectionBoundsRegistry
import dev.sasikanth.rss.reader.markdown.rememberAnnotatorSettings
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.tts.ArticleTtsModelState
import dev.sasikanth.rss.reader.media.tts.ArticleTtsVoice
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.reader.ReaderContentType
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.reader.find.ReaderFindMatch
import dev.sasikanth.rss.reader.reader.find.ReaderFindTarget
import dev.sasikanth.rss.reader.reader.highlights.ReaderAnnotatableDocument
import dev.sasikanth.rss.reader.reader.highlights.ReaderHighlightMatcher
import dev.sasikanth.rss.reader.reader.highlights.ReaderResolvedHighlights
import dev.sasikanth.rss.reader.reader.highlights.readerSelectionContextMenu
import dev.sasikanth.rss.reader.reader.page.ReaderPageViewModel
import dev.sasikanth.rss.reader.reader.page.ReaderProcessingProgress
import dev.sasikanth.rss.reader.reader.ui.ImageClickEvent
import dev.sasikanth.rss.reader.reader.ui.LocalOnImageClick
import dev.sasikanth.rss.reader.reader.ui.LocalReaderChromeController
import dev.sasikanth.rss.reader.reader.ui.LocalReaderIsCurrentPageProvider
import dev.sasikanth.rss.reader.reader.ui.READER_BACKDROP_SCROLL_FADE_DISTANCE
import dev.sasikanth.rss.reader.reader.ui.ReaderSelectionPillPopup
import dev.sasikanth.rss.reader.reader.ui.readerChromeNestedScroll
import dev.sasikanth.rss.reader.reader.ui.rememberReaderTextContextMenuProvider
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.share.LocalShareHandler
import dev.sasikanth.rss.reader.share.ShareResult
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalImageSharedElementScopeKey
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.verticalAlphaEdgeFade
import dev.sasikanth.rss.reader.utils.LocalAmoledSetting
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.toClipEntry
import dev.sasikanth.rss.reader.utils.truncateForDisplay
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.ast.ASTNode
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.highlightAction
import twine.shared.generated.resources.highlightAddNoteAction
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
internal data class ReaderHighlightScrollRequest(
  val token: Long,
  val highlightId: String,
  val target: ReaderFindTarget.MarkdownBlock,
)

@Immutable
internal data class ReaderPageAnnotationsContext(
  val postId: String,
  val highlights: List<PostHighlight>,
  val postNote: PostNote?,
  val unmatchedHighlightIds: Set<String>,
  val resolvedTargetsById: Map<String, ReaderFindTarget.MarkdownBlock>,
  val triggerHighlightFromSelection: (color: HighlightColor, openNote: Boolean) -> Boolean,
  val hasActiveSelection: () -> Boolean,
)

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
  lastUsedHighlightColor: HighlightColor = HighlightColor.Amber,
  onLastUsedHighlightColorChange: (HighlightColor) -> Unit = {},
  highlightScrollRequest: ReaderHighlightScrollRequest? = null,
  onHighlightClick: (PostHighlight, Rect) -> Unit = { _, _ -> },
  onHighlightCreated: (PostHighlight, Boolean) -> Unit = { _, _ -> },
  onAnnotationsContextUpdated: (ReaderPageAnnotationsContext) -> Unit = {},
  onSelectionFeedback: (String) -> Unit = {},
) {
  val markdownContentState by pageViewModel.contentState.collectAsStateWithLifecycle()
  val contentParsingProgress by pageViewModel.parsingProgress.collectAsStateWithLifecycle()
  val resolvedCoverArtUrl by pageViewModel.resolvedCoverArtUrl.collectAsStateWithLifecycle()
  val chapters by pageViewModel.chapters.collectAsStateWithLifecycle()
  val authors by pageViewModel.authors.collectAsStateWithLifecycle()
  val speechSegments by pageViewModel.speechSegments.collectAsStateWithLifecycle()
  val speechSourceContent by pageViewModel.speechSourceContent.collectAsStateWithLifecycle()
  val highlights by pageViewModel.highlights.collectAsStateWithLifecycle()
  val postNote by pageViewModel.postNote.collectAsStateWithLifecycle()
  val shouldBlockImage = LocalBlockImage.current

  var latestFindBounds by remember(readerPost.id) { mutableStateOf<ActiveFindMatchBounds?>(null) }
  var latestJumpHighlightBounds by
    remember(readerPost.id) { mutableStateOf<Triple<String, Float, Float>?>(null) }
  var firstVisibleLazyIndexProvider by remember(readerPost.id) { mutableStateOf<() -> Int>({ 0 }) }
  LaunchedEffect(findPresentation == null) {
    if (findPresentation == null) {
      latestFindBounds = null
    }
  }
  LaunchedEffect(highlightScrollRequest == null) {
    if (highlightScrollRequest == null) {
      latestJumpHighlightBounds = null
    }
  }

  val annotatableDocument by
    produceState(
      initialValue = ReaderAnnotatableDocument.Empty,
      markdownContentState,
      shouldBlockImage,
    ) {
      val successState = markdownContentState as? State.Success
      value =
        if (successState == null) {
          ReaderAnnotatableDocument.Empty
        } else {
          withContext(Dispatchers.Default) {
            ReaderAnnotatableDocument.build(
              markdownNode = successState.node,
              markdownContent = successState.content,
              blockImages = shouldBlockImage,
            )
          }
        }
    }

  val resolvedHighlights by
    produceState(initialValue = ReaderResolvedHighlights.Empty, annotatableDocument, highlights) {
      value =
        if (highlights.isEmpty()) {
          ReaderResolvedHighlights.Empty
        } else {
          withContext(Dispatchers.Default) {
            ReaderHighlightMatcher.resolveHighlights(annotatableDocument, highlights)
          }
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
  val isCurrentPage = pagerState.currentPage == page
  val selectionState = remember(readerPost.id) { SelectionState() }
  var activeHighlightPill by
    remember(readerPost.id) { mutableStateOf<ActiveHighlightPillState?>(null) }
  val currentHighlights by rememberUpdatedState(highlights)
  val currentDocument by rememberUpdatedState(annotatableDocument)
  val currentLastUsedColor by rememberUpdatedState(lastUsedHighlightColor)
  val currentOnHighlightClick by rememberUpdatedState(onHighlightClick)
  val currentOnHighlightCreated by rememberUpdatedState(onHighlightCreated)
  val currentOnColorChange by rememberUpdatedState(onLastUsedHighlightColorChange)

  LaunchedEffect(isCurrentPage) {
    if (!isCurrentPage) {
      activeHighlightPill = null
    }
  }

  LaunchedEffect(selectionState.selectedTexts) {
    if (selectionState.selectedTexts.isNotEmpty()) {
      activeHighlightPill = null
    }
  }

  NavigationBackHandler(
    state = rememberNavigationEventState(NavigationEventInfo.None),
    isBackEnabled = activeHighlightPill != null,
  ) {
    activeHighlightPill = null
  }

  val createHighlightForPill: (HighlightColor, Rect, () -> Unit) -> Unit =
    remember(readerPost.id, pageViewModel, selectionState, coroutineScope) {
      { color, anchorBounds, onSelectionClosed ->
        val selected = selectionState.selectedTexts
        val payload =
          if (selected.isEmpty()) {
            null
          } else {
            ReaderHighlightMatcher.extractSelectionPayload(
              document = currentDocument,
              selectedTexts = selected,
              existingHighlights = currentHighlights,
              preferredBlockIndex = firstVisibleLazyIndexProvider(),
            )
          }
        if (payload == null) {
          onSelectionClosed()
        } else {
          currentOnColorChange(color)
          coroutineScope.launch {
            val saved =
              pageViewModel.saveHighlight(
                exactText = payload.exactText,
                markdownQuote = payload.markdownQuote,
                prefix = payload.prefix,
                suffix = payload.suffix,
                positionRatio = payload.positionRatio,
                color = color,
                overlappingIdsToMerge = payload.overlappingHighlightIds,
              )
            activeHighlightPill =
              ActiveHighlightPillState(highlight = saved, anchorBoundsInWindow = anchorBounds)
            selectionState.clear()
            onSelectionClosed()
          }
        }
      }
    }

  val createHighlightFromSelection: (HighlightColor, Boolean) -> Boolean =
    remember(readerPost.id, pageViewModel, selectionState, coroutineScope) {
      { color, openNote ->
        val selected = selectionState.selectedTexts
        val payload =
          if (selected.isEmpty()) {
            null
          } else {
            ReaderHighlightMatcher.extractSelectionPayload(
              document = currentDocument,
              selectedTexts = selected,
              existingHighlights = currentHighlights,
              preferredBlockIndex = firstVisibleLazyIndexProvider(),
            )
          }
        if (payload == null) {
          false
        } else {
          currentOnColorChange(color)
          selectionState.clear()
          coroutineScope.launch {
            val saved =
              pageViewModel.saveHighlight(
                exactText = payload.exactText,
                markdownQuote = payload.markdownQuote,
                prefix = payload.prefix,
                suffix = payload.suffix,
                positionRatio = payload.positionRatio,
                color = color,
                overlappingIdsToMerge = payload.overlappingHighlightIds,
              )
            currentOnHighlightCreated(saved, openNote)
          }
          true
        }
      }
    }

  LaunchedEffect(
    readerPost.id,
    highlights,
    postNote,
    resolvedHighlights,
    createHighlightFromSelection,
    selectionState,
  ) {
    onAnnotationsContextUpdated(
      ReaderPageAnnotationsContext(
        postId = readerPost.id,
        highlights = highlights,
        postNote = postNote,
        unmatchedHighlightIds = resolvedHighlights.unmatchedIds,
        resolvedTargetsById = resolvedHighlights.resolvedTargetsById,
        triggerHighlightFromSelection = createHighlightFromSelection,
        hasActiveSelection = { selectionState.selectedTexts.isNotEmpty() },
      )
    )
  }

  val highlightsPresentation =
    remember(
      resolvedHighlights.spansByLeafKey,
      isDarkTheme,
      highlightScrollRequest?.highlightId,
      selectionState,
      readerPost.id,
    ) {
      ReaderHighlightsPresentation(
        spansByLeafKey = resolvedHighlights.spansByLeafKey,
        isDarkTheme = isDarkTheme,
        activeJumpHighlightId = highlightScrollRequest?.highlightId,
        hasActiveSelection = { selectionState.selectedTexts.isNotEmpty() },
        onHighlightClick = { highlightId, rect ->
          val target = currentHighlights.firstOrNull { it.id == highlightId }
          if (target != null) {
            currentOnHighlightClick(target, rect)
          }
        },
        onJumpHighlightBoundsMeasured = { id, top, bottom ->
          latestJumpHighlightBounds = Triple(id, top, bottom)
        },
      )
    }

  ProvideReaderMarkdownLocals(
    markdownComponents = markdownComponents,
    onImageClick = onImageClick,
    onVideoClick = onVideoClick,
    findPresentation = pageFindPresentation,
    highlightsPresentation = highlightsPresentation,
    selectionState = selectionState,
    isDarkTheme = isDarkTheme,
    lastUsedHighlightColor = lastUsedHighlightColor,
    onHighlightSelection = { color, openNote ->
      createHighlightFromSelection(color, openNote)
      Unit
    },
    activeHighlightPill = activeHighlightPill,
    onHighlightSelectionForPill = createHighlightForPill,
    onActiveHighlightColorChange = { newColor ->
      activeHighlightPill?.let { active ->
        pageViewModel.updateHighlightColor(active.highlight.id, newColor)
        activeHighlightPill = active.copy(highlight = active.highlight.copy(color = newColor))
        currentOnColorChange(newColor)
      }
    },
    onActiveHighlightAddNote = { highlight ->
      activeHighlightPill = null
      currentOnHighlightCreated(highlight, true)
    },
    onActiveHighlightDelete = { id ->
      pageViewModel.deleteHighlight(id)
      activeHighlightPill = null
    },
    onDismissActiveHighlightPill = { activeHighlightPill = null },
    onSelectionFeedback = onSelectionFeedback,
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
              onFindContextUpdated = { ctx ->
                firstVisibleLazyIndexProvider = ctx.firstVisibleLazyIndexProvider
                onFindContextUpdated(ctx)
              },
              highlightScrollRequest = highlightScrollRequest,
              latestJumpHighlightBounds = latestJumpHighlightBounds,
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
              onFindContextUpdated = { ctx ->
                firstVisibleLazyIndexProvider = ctx.firstVisibleLazyIndexProvider
                onFindContextUpdated(ctx)
              },
              highlightScrollRequest = highlightScrollRequest,
              latestJumpHighlightBounds = latestJumpHighlightBounds,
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
              isDarkTheme = isDarkTheme,
              themeVariant = themeVariant,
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
              onFindContextUpdated = { ctx ->
                firstVisibleLazyIndexProvider = ctx.firstVisibleLazyIndexProvider
                onFindContextUpdated(ctx)
              },
              highlightScrollRequest = highlightScrollRequest,
              latestJumpHighlightBounds = latestJumpHighlightBounds,
            )
          }
        }
      }
    }
  }
}

internal data class ActiveHighlightPillState(
  val highlight: PostHighlight,
  val anchorBoundsInWindow: Rect,
)

@Composable
internal fun ProvideReaderMarkdownLocals(
  markdownComponents: MarkdownComponents,
  onImageClick: (ImageClickEvent) -> Unit,
  onVideoClick: (MarkdownVideo) -> Unit = {},
  findPresentation: ReaderFindPresentation? = null,
  highlightsPresentation: ReaderHighlightsPresentation? = null,
  selectionState: SelectionState = remember { SelectionState() },
  isDarkTheme: Boolean = AppTheme.isDark,
  lastUsedHighlightColor: HighlightColor = HighlightColor.Amber,
  onHighlightSelection: (HighlightColor, Boolean) -> Unit = { _, _ -> },
  activeHighlightPill: ActiveHighlightPillState? = null,
  onHighlightSelectionForPill: (HighlightColor, Rect, () -> Unit) -> Unit = { color, _, onClosed ->
    onHighlightSelection(color, false)
    onClosed()
  },
  onActiveHighlightColorChange: (HighlightColor) -> Unit = {},
  onActiveHighlightAddNote: (PostHighlight) -> Unit = {},
  onActiveHighlightDelete: (String) -> Unit = {},
  onDismissActiveHighlightPill: () -> Unit = {},
  onSelectionFeedback: (String) -> Unit = {},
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

  val clipboard = LocalClipboard.current
  val shareHandler = LocalShareHandler.current
  val coroutineScope = rememberCoroutineScope()
  val highlightLabel = stringResource(Res.string.highlightAction)
  val addNoteLabel = stringResource(Res.string.highlightAddNoteAction)
  val currentLastUsedColor by rememberUpdatedState(lastUsedHighlightColor)
  val currentOnHighlight by rememberUpdatedState(onHighlightSelection)
  val currentActiveHighlightPill by rememberUpdatedState(activeHighlightPill)
  val currentOnHighlightForPill by rememberUpdatedState(onHighlightSelectionForPill)
  val currentOnActiveHighlightColorChange by rememberUpdatedState(onActiveHighlightColorChange)
  val currentOnActiveHighlightAddNote by rememberUpdatedState(onActiveHighlightAddNote)
  val currentOnActiveHighlightDelete by rememberUpdatedState(onActiveHighlightDelete)
  val currentOnDismissActiveHighlightPill by rememberUpdatedState(onDismissActiveHighlightPill)
  val selectionBoundsRegistry =
    remember(platform) {
      if (platform is Platform.Desktop) ReaderSelectionBoundsRegistry() else null
    }
  var desktopSelectionAnchor by remember { mutableStateOf<Rect?>(null) }
  var lastPointerBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
  var selectionReleaseTick by remember { mutableIntStateOf(0) }
  var containerCoords by remember {
    mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null)
  }
  var lastPointerDownInRoot by remember { mutableStateOf<Offset?>(null) }
  var isPointerPressed by remember { mutableStateOf(false) }

  val selectedPlainText = {
    selectionState.selectedTexts.map { it.text }.filter { it.isNotEmpty() }.joinToString("\n\n")
  }
  val copyText: (String) -> Unit = { text ->
    if (text.isNotEmpty()) {
      coroutineScope.launch { clipboard.setClipEntry(text.toClipEntry()) }
    }
  }
  val shareText: (String) -> Unit = { text ->
    if (text.isNotEmpty()) {
      if (shareHandler.share(text) == ShareResult.CopiedToClipboard) {
        onSelectionFeedback(text)
      }
    }
  }
  val copySelection = { copyText(selectedPlainText()) }
  val shareSelection = { shareText(selectedPlainText()) }

  LaunchedEffect(selectionState.selectedTexts, isPointerPressed, selectionReleaseTick) {
    if (platform !is Platform.Desktop) return@LaunchedEffect
    val selected = selectionState.selectedTexts
    if (selected.isEmpty()) {
      desktopSelectionAnchor = null
    } else if (!isPointerPressed) {
      val pointerHint = lastPointerBoundsInRoot
      desktopSelectionAnchor =
        selectionBoundsRegistry?.resolveSelectionBoundsInRoot(
          selectedTexts = selected,
          pointerBoundsInRoot = pointerHint,
        ) ?: pointerHint
    }
  }

  var toolbarAnchorCoords by remember {
    mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(
      null,
      androidx.compose.runtime.neverEqualPolicy(),
    )
  }
  val toolbarProvider =
    rememberReaderTextContextMenuProvider { session, dataProvider, anchorLayoutCoordinates ->
      val coords = anchorLayoutCoordinates()
      val bounds = dataProvider.contentBounds(coords)
      ReaderSelectionPillPopup(
        anchorBoundsInWindow = bounds,
        isDarkTheme = isDarkTheme,
        onColorSelected = { color -> currentOnHighlightForPill(color, bounds) { session.close() } },
        onAddNote = {
          currentOnHighlight(currentLastUsedColor, true)
          session.close()
        },
        onCopy = {
          copySelection()
          session.close()
        },
        onShare = {
          shareSelection()
          session.close()
        },
        onDismiss = { session.close() },
        dismissOnOutsideClickAndBack = false,
      )
    }

  CompositionLocalProvider(
    LocalTextSelectionColors provides textSelectionColors,
    LocalTextContextMenuToolbarProvider provides toolbarProvider,
  ) {
    Box(
      propagateMinConstraints = true,
      modifier = Modifier.onGloballyPositioned { toolbarAnchorCoords = it },
    ) {
      SelectionContainer(
        state = selectionState,
        modifier =
          Modifier.onGloballyPositioned { coords -> containerCoords = coords }
            .readerSelectionContextMenu(
              enabled = selectionState.selectedTexts.isNotEmpty(),
              highlightLabel = highlightLabel,
              addNoteLabel = addNoteLabel,
              onHighlight = { currentOnHighlight(currentLastUsedColor, false) },
              onAddNote = { currentOnHighlight(currentLastUsedColor, true) },
            )
            .pointerInput(Unit) {
              awaitPointerEventScope {
                while (true) {
                  val event = awaitPointerEvent(PointerEventPass.Initial)
                  if (
                    (event.type == PointerEventType.Press ||
                      event.type == PointerEventType.Scroll) && currentActiveHighlightPill != null
                  ) {
                    currentOnDismissActiveHighlightPill()
                  }
                  if (platform !is Platform.Desktop) continue
                  val change = event.changes.firstOrNull() ?: continue
                  val coords = containerCoords?.takeIf { it.isAttached } ?: continue
                  val posInRoot = coords.localToRoot(change.position)
                  when (event.type) {
                    PointerEventType.Press -> {
                      isPointerPressed = true
                      lastPointerDownInRoot = posInRoot
                    }
                    PointerEventType.Release -> {
                      isPointerPressed = false
                      val downPos = lastPointerDownInRoot ?: posInRoot
                      lastPointerBoundsInRoot =
                        Rect(
                          left = minOf(downPos.x, posInRoot.x),
                          top = minOf(downPos.y, posInRoot.y),
                          right = maxOf(downPos.x, posInRoot.x),
                          bottom = maxOf(downPos.y, posInRoot.y),
                        )
                      selectionReleaseTick++
                    }
                    PointerEventType.Scroll -> {
                      desktopSelectionAnchor = null
                    }
                    else -> Unit
                  }
                }
              }
            },
      ) {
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
          LocalReaderHighlightsPresentation provides highlightsPresentation,
          LocalReaderSelectionBoundsRegistry provides selectionBoundsRegistry,
        ) {
          content(updateContentWidth)
        }
      }

      toolbarProvider.ContextMenu {
        checkNotNull(toolbarAnchorCoords) { "Reader selection anchor coordinates not measured" }
      }

      val showDesktopPill =
        platform is Platform.Desktop &&
          !isPointerPressed &&
          selectionState.selectedTexts.isNotEmpty() &&
          desktopSelectionAnchor != null

      NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = showDesktopPill || toolbarProvider.isActive,
      ) {
        desktopSelectionAnchor = null
        toolbarProvider.cancel()
        selectionState.clear()
      }

      if (showDesktopPill) {
        ReaderSelectionPillPopup(
          anchorBoundsInWindow = desktopSelectionAnchor!!,
          isDarkTheme = isDarkTheme,
          onColorSelected = { color ->
            val bounds = desktopSelectionAnchor!!
            currentOnHighlightForPill(color, bounds) { desktopSelectionAnchor = null }
          },
          onAddNote = {
            desktopSelectionAnchor = null
            currentOnHighlight(currentLastUsedColor, true)
          },
          onCopy = {
            desktopSelectionAnchor = null
            copySelection()
          },
          onShare = {
            desktopSelectionAnchor = null
            shareSelection()
          },
          onDismiss = {
            desktopSelectionAnchor = null
            selectionState.clear()
          },
        )
      }

      val activePill = activeHighlightPill
      if (activePill != null && selectionState.selectedTexts.isEmpty()) {
        ReaderSelectionPillPopup(
          anchorBoundsInWindow = activePill.anchorBoundsInWindow,
          isDarkTheme = isDarkTheme,
          selectedColor = activePill.highlight.color,
          onColorSelected = currentOnActiveHighlightColorChange,
          onAddNote = { currentOnActiveHighlightAddNote(activePill.highlight) },
          onCopy = {
            copyText(activePill.highlight.exactText)
            currentOnDismissActiveHighlightPill()
          },
          onShare = {
            shareText(activePill.highlight.exactText)
            currentOnDismissActiveHighlightPill()
          },
          onDelete = { currentOnActiveHighlightDelete(activePill.highlight.id) },
          onDismiss = currentOnDismissActiveHighlightPill,
        )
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
