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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.mikepenz.markdown.compose.components.MarkdownComponents
import com.mikepenz.markdown.compose.components.markdownComponents
import com.mikepenz.markdown.model.State
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.core.model.local.PostHighlight
import dev.sasikanth.rss.reader.core.model.local.PostNote
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.home.ui.PostMetadataConfig
import dev.sasikanth.rss.reader.markdown.ActiveFindMatchBounds
import dev.sasikanth.rss.reader.markdown.ReaderHighlightsPresentation
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.ui.MediaPlaybackActions
import dev.sasikanth.rss.reader.media.ui.MediaSeekConfig
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.reader.ReaderContentType
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.reader.find.ReaderFindMatch
import dev.sasikanth.rss.reader.reader.find.ReaderFindTarget
import dev.sasikanth.rss.reader.reader.highlights.ReaderAnnotatableDocument
import dev.sasikanth.rss.reader.reader.highlights.ReaderHighlightMatcher
import dev.sasikanth.rss.reader.reader.highlights.ReaderResolvedHighlights
import dev.sasikanth.rss.reader.reader.page.ReaderPageViewModel
import dev.sasikanth.rss.reader.reader.page.ReaderProcessingProgress
import dev.sasikanth.rss.reader.reader.ui.LocalReaderIsCurrentPageProvider
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.truncateForDisplay
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.readerPostByline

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
  postActions: ReaderPagePostActions,
  hostCallbacks: ReaderPageHostCallbacks,
  seekConfig: MediaSeekConfig,
  playbackActions: MediaPlaybackActions,
  modifier: Modifier = Modifier,
  contentPaddingValues: PaddingValues = PaddingValues(),
  sharedElementScope: PostSharedElementScope? = null,
  ttsState: ArticleTtsState = ArticleTtsState(),
  ttsActions: ArticleTtsActions = ArticleTtsActions(),
  searchAndHighlightState: ReaderSearchAndHighlightState = ReaderSearchAndHighlightState(),
  highlightActions: ReaderHighlightActions = ReaderHighlightActions(),
  playYouTubeVideosInApp: Boolean = false,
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

  val findPresentation = searchAndHighlightState.findPresentation
  val highlightScrollRequest = searchAndHighlightState.highlightScrollRequest
  val lastUsedHighlightColor = searchAndHighlightState.lastUsedHighlightColor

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

  val resolvedPostActions =
    remember(postActions, onCommentsClick) { postActions.copy(onCommentsClick = onCommentsClick) }

  val currentOnHeroVisibilityChanged by rememberUpdatedState(hostCallbacks.onHeroVisibilityChange)
  val currentOnResolvedCoverArtUrlChanged by
    rememberUpdatedState(hostCallbacks.onResolvedCoverArtUrlChange)
  val currentOnAnnotationsContextUpdated by
    rememberUpdatedState(hostCallbacks.onAnnotationsContextUpdate)

  LaunchedEffect(contentType, readerPost.id) {
    if (contentType is ReaderContentType.Video) {
      currentOnHeroVisibilityChanged(true)
    }
  }

  LaunchedEffect(contentType, readerPost.id, resolvedCoverArtUrl) {
    if (contentType is ReaderContentType.Podcast) {
      currentOnResolvedCoverArtUrlChanged(resolvedCoverArtUrl)
    }
  }

  val isCurrentPageProvider = remember(pagerState, page) { { pagerState.currentPage == page } }
  val isCurrentPage = pagerState.currentPage == page
  val isPageSelectionActive = isCurrentPage && !pagerState.isScrollInProgress
  val selectionState = remember(readerPost.id) { SelectionState() }
  var activeHighlightPill by
    remember(readerPost.id) { mutableStateOf<ActiveHighlightPillState?>(null) }
  val currentHighlights by rememberUpdatedState(highlights)
  val currentDocument by rememberUpdatedState(annotatableDocument)
  val currentLastUsedColor by rememberUpdatedState(lastUsedHighlightColor)
  val currentOnHighlightClick by rememberUpdatedState(highlightActions.onHighlightClick)
  val currentOnHighlightCreated by rememberUpdatedState(highlightActions.onHighlightCreate)
  val currentOnColorChange by rememberUpdatedState(highlightActions.onLastUsedColorChange)

  LaunchedEffect(isPageSelectionActive) {
    if (!isPageSelectionActive) {
      activeHighlightPill = null
      if (selectionState.selectedTexts.isNotEmpty()) {
        selectionState.clear()
      }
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
              ActiveHighlightPillState(highlight = saved, selectionBoundsInAnchor = anchorBounds)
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
    currentOnAnnotationsContextUpdated(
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

  val pageSearchAndHighlightState =
    remember(searchAndHighlightState, latestFindBounds, latestJumpHighlightBounds) {
      searchAndHighlightState.copy(
        latestFindBounds = latestFindBounds,
        latestJumpHighlightBounds = latestJumpHighlightBounds,
      )
    }

  ProvideReaderMarkdownLocals(
    markdownComponents = markdownComponents,
    onImageClick = postActions.onImageClick,
    onVideoClick = postActions.onVideoClick,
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
    onSelectionFeedback = highlightActions.onSelectionFeedback,
    isSelectionToolbarVisible = isPageSelectionActive,
  ) { updateContentWidth ->
    val pageHostCallbacks =
      remember(hostCallbacks, updateContentWidth) {
        hostCallbacks.copy(
          onContentWidthChange = updateContentWidth,
          onFindContextUpdate = { ctx ->
            firstVisibleLazyIndexProvider = ctx.firstVisibleLazyIndexProvider
            hostCallbacks.onFindContextUpdate(ctx)
          },
        )
      }
    val podcastPlaybackActions =
      remember(playbackActions, pageViewModel) {
        playbackActions.copy(
          onPlay = pageViewModel::playAudio,
          onPlayAt = pageViewModel::playAudioAt,
        )
      }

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
              postActions = resolvedPostActions,
              hostCallbacks = pageHostCallbacks,
              authors = authors,
              sharedElementScope = sharedElementScope,
              playbackStateFlow = playbackStateFlow,
              ttsState = ttsState,
              ttsActions = ttsActions,
              seekConfig = seekConfig,
              playbackActions = playbackActions,
              searchAndHighlightState = pageSearchAndHighlightState,
              speechSegments = speechSegments,
              speechSourceContent = speechSourceContent,
              displayTitle = displayTitle,
              bylineText = bylineText,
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
              postActions = resolvedPostActions,
              hostCallbacks = pageHostCallbacks,
              seekConfig = seekConfig,
              playbackActions = podcastPlaybackActions,
              onChapterClick = pageViewModel::playChapter,
              authors = authors,
              sharedElementScope = sharedElementScope,
              displayTitle = displayTitle,
              bylineText = bylineText,
              searchAndHighlightState = pageSearchAndHighlightState,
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
              postActions = resolvedPostActions,
              hostCallbacks = pageHostCallbacks,
              authors = authors,
              sharedElementScope = sharedElementScope,
              displayTitle = displayTitle,
              bylineText = bylineText,
              searchAndHighlightState = pageSearchAndHighlightState,
              playYouTubeVideosInApp = playYouTubeVideosInApp,
              onPauseAudio = playbackActions.onPause,
            )
          }
        }
      }
    }
  }
}

internal val ReaderHorizontalPadding = 48.dp
internal val ReaderPostMetadataConfig =
  PostMetadataConfig(
    showUnreadIndicator = false,
    showToggleReadUnreadOption = true,
    enablePostSource = false,
  )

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
        postActions = ReaderPagePostActions(),
        hostCallbacks = ReaderPageHostCallbacks(onContentWidthChange = updateWidth),
      )
    }
  }
}
