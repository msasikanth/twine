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

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.LazyPagingItems
import com.mikepenz.markdown.compose.components.MarkdownComponents
import com.mikepenz.markdown.compose.components.markdownComponents
import dev.sasikanth.rss.reader.app.LocalSnackbarHostState
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.markdown.ReaderMarkdownTable
import dev.sasikanth.rss.reader.markdown.SafeMarkdownCheckBox
import dev.sasikanth.rss.reader.markdown.SafeMarkdownHeader
import dev.sasikanth.rss.reader.markdown.SafeMarkdownHighlightedCodeBlock
import dev.sasikanth.rss.reader.markdown.SafeMarkdownHighlightedCodeFence
import dev.sasikanth.rss.reader.markdown.SafeMarkdownParagraph
import dev.sasikanth.rss.reader.markdown.SafeMarkdownText
import dev.sasikanth.rss.reader.markdown.safeUnescapedTextInNode
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.reader.ReaderEvent
import dev.sasikanth.rss.reader.reader.ReaderPanelContent
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.reader.page.ReaderPageViewModel
import dev.sasikanth.rss.reader.reader.page.ui.ReaderPage
import dev.sasikanth.rss.reader.reader.page.ui.ReaderPagePostActions
import dev.sasikanth.rss.reader.reader.page.ui.ReaderSearchAndHighlightState
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.utils.PerformHapticOnPageChange
import kotlinx.coroutines.launch
import org.intellij.markdown.MarkdownTokenTypes
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.articleTtsNoContent

@Composable
internal fun ReaderPagerContent(
  posts: LazyPagingItems<ResolvedPost>,
  pagerHostState: ReaderPagerHostState,
  pageRegistry: ReaderPageRegistry,
  findState: ReaderFindState,
  annotationsState: ReaderAnnotationsState,
  config: ReaderPagerContentConfig,
  mediaState: ReaderMediaState,
  callbacks: ReaderPagerContentCallbacks,
  resolvePage: @Composable (ResolvedPost) -> ReaderPageViewModel,
  contentPadding: PaddingValues,
  startInset: Dp,
  endInset: Dp,
  modifier: Modifier = Modifier,
) {
  val coroutineScope = rememberCoroutineScope()
  val linkHandler = LocalLinkHandler.current
  val snackbarHostState = LocalSnackbarHostState.current
  val noContentLabel = stringResource(Res.string.articleTtsNoContent)
  val markdownComponents = rememberReaderMarkdownComponents(isDarkTheme = config.isDarkTheme)

  val pagerState = pagerHostState.pagerState
  val effectivePageCount = pagerHostState.effectivePageCount
  val targetInitialPage = pagerHostState.targetInitialPage
  val settledPost = pagerHostState.settledPost
  val isEInkMode = LocalEInkMode.current.enabled

  Box(modifier = modifier.fillMaxSize()) {
    if (effectivePageCount > 0) {
      if (!isEInkMode && !config.useRootAmbientLayer) {
        val backdropHeight =
          contentPadding.calculateTopPadding() +
            if (config.isExpandedBreakpoint) {
              360.dp
            } else {
              320.dp
            }

        ReaderAmbientBackdrop(
          posts = posts,
          pagerState = pagerState,
          isDarkTheme = config.isDarkTheme,
          enrichedPodcastArtworkUrls = pageRegistry.enrichedArtworkUrls,
          scrollVisibilityProviders = pageRegistry.backdropVisibilityProviders,
          modifier = Modifier.fillMaxWidth().height(backdropHeight).align(Alignment.TopCenter),
          initialPost = config.initialPost,
          initialPostPage = targetInitialPage,
          scrimColorProvider = if (config.isFloatingPane) callbacks.scrimColorProvider else null,
        )
      }

      val readerScrollbarHoverState = rememberScrollbarHoverState()
      Box(
        modifier =
          Modifier.fillMaxSize()
            .padding(start = startInset, end = endInset)
            .trackScrollbarHover(readerScrollbarHoverState)
      ) {
        val isPagerUserScrollEnabled = !isEInkMode && isReaderPagerUserScrollEnabled(platform)
        pagerState.PerformHapticOnPageChange(
          enabled = !isEInkMode && isPagerUserScrollEnabled && effectivePageCount > 1,
          isProgrammaticScroll = { pagerHostState.isReanchoringPager },
        )
        HorizontalPager(
          modifier =
            Modifier.widthIn(max = config.contentMaxWidth).fillMaxSize().align(Alignment.Center),
          state = pagerState,
          overscrollEffect = null,
          userScrollEnabled = isPagerUserScrollEnabled,
          pageNestedScrollConnection =
            if (isPagerUserScrollEnabled) {
              PagerDefaults.pageNestedScrollConnection(pagerState, Orientation.Horizontal)
            } else {
              NoOpNestedScrollConnection
            },
          beyondViewportPageCount = if (pagerHostState.hasInitialTransitionSettled) 1 else 0,
          key = { page ->
            resolveReaderPagePost(
                page = page,
                pagedItemCount = posts.itemCount,
                getPagedPost = { index -> runCatching { posts.peek(index) }.getOrNull() },
                initialPost = config.initialPost,
                targetInitialPage = targetInitialPage,
              )
              ?.let { it.id + it.sourceId } ?: page
          },
        ) { page ->
          val readerPost =
            if (page in 0 until posts.itemCount) {
              posts[page] ?: config.initialPost?.takeIf { page == targetInitialPage }
            } else {
              config.initialPost?.takeIf { page == targetInitialPage }
            }

          if (readerPost != null) {
            val pageViewModel = resolvePage(readerPost)
            val showFullArticle by pageViewModel.showFullArticle.collectAsStateWithLifecycle()

            DisposableEffect(pageRegistry, readerPost.id) {
              onDispose { pageRegistry.clear(readerPost.id) }
            }

            val isCurrentSettledPage = readerPost.id == settledPost?.id
            val pagePostActions =
              remember(
                readerPost.id,
                readerPost.bookmarked,
                readerPost.read,
                readerPost.link,
                callbacks,
                linkHandler,
                coroutineScope,
              ) {
                ReaderPagePostActions(
                  onBookmarkClick = {
                    callbacks.onEvent(
                      ReaderEvent.TogglePostBookmark(
                        postId = readerPost.id,
                        currentBookmarkStatus = readerPost.bookmarked,
                      )
                    )
                  },
                  onMarkAsUnread = {
                    callbacks.onEvent(ReaderEvent.OnMarkAsUnread(postId = readerPost.id))
                  },
                  onTogglePostRead = {
                    callbacks.onEvent(
                      ReaderEvent.TogglePostReadStatus(
                        postId = readerPost.id,
                        currentReadStatus = readerPost.read,
                      )
                    )
                  },
                  onOpenWebsite = {
                    coroutineScope.launch { linkHandler.openLink(readerPost.link) }
                  },
                  onImageClick = callbacks.onImageClick,
                  onWatchVideo = { url -> callbacks.onWatchVideo(url, false) },
                  onVideoClick = { video -> callbacks.onWatchVideo(video.src, video.isDirect) },
                )
              }
            val pageHostCallbacks =
              remember(pageRegistry, readerPost.id) {
                pageRegistry.createHostCallbacks(readerPost.id)
              }
            val pagePlaybackActions =
              remember(mediaState.basePlaybackActions, readerPost.id, callbacks) {
                mediaState.basePlaybackActions.copy(
                  onOpenSleepTimer = {
                    callbacks.onEvent(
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
                mediaState.baseTtsActions,
                mediaState.playbackStateFlow,
                readerPost.id,
                pageViewModel,
                config.articleTtsVoiceId,
                callbacks,
                coroutineScope,
                snackbarHostState,
                noContentLabel,
              ) {
                mediaState.baseTtsActions.copy(
                  onListenClick = {
                    val playback = mediaState.playbackStateFlow.value
                    if (playback.playingPostId == readerPost.id && playback.isSpeech) {
                      callbacks.onResumeAudio()
                    } else if (!pageViewModel.playArticleSpeech(config.articleTtsVoiceId)) {
                      coroutineScope.launch { snackbarHostState.showSnackbar(noContentLabel) }
                    }
                  }
                )
              }
            val pageSearchAndHighlightState =
              remember(
                findState.isOpen,
                isCurrentSettledPage,
                findState.presentation,
                findState.scrollRequest,
                annotationsState.highlightScrollRequest,
                config.lastUsedHighlightColor,
              ) {
                ReaderSearchAndHighlightState(
                  isFindOpen = findState.isOpen && isCurrentSettledPage,
                  findPresentation = if (isCurrentSettledPage) findState.presentation else null,
                  findScrollRequest = if (isCurrentSettledPage) findState.scrollRequest else null,
                  highlightScrollRequest =
                    if (isCurrentSettledPage) annotationsState.highlightScrollRequest else null,
                  lastUsedHighlightColor = config.lastUsedHighlightColor,
                )
              }

            ReaderPage(
              modifier = Modifier.fillMaxSize(),
              contentPaddingValues = contentPadding,
              pageViewModel = pageViewModel,
              readerPost = readerPost,
              showFullArticle = showFullArticle,
              page = page,
              pagerState = pagerState,
              markdownComponents = markdownComponents,
              playbackStateFlow = mediaState.playbackStateFlow,
              isDarkTheme = config.isDarkTheme,
              themeVariant = config.themeVariant,
              fromScreen = config.fromScreen,
              sharedElementScope =
                if (page == pagerState.currentPage) config.sharedElementScope else null,
              postActions = pagePostActions,
              hostCallbacks = pageHostCallbacks,
              seekConfig = mediaState.seekConfig,
              playbackActions = pagePlaybackActions,
              ttsState = mediaState.ttsState,
              ttsActions = pageTtsActions,
              searchAndHighlightState = pageSearchAndHighlightState,
              highlightActions = annotationsState.highlightActions,
              playYouTubeVideosInApp = config.playYouTubeVideosInApp,
            )
          }
        }

        val activeScrollState = settledPost?.id?.let { pageRegistry.scrollStateFor(it) }
        if (activeScrollState != null) {
          VerticalScrollbar(
            listState = activeScrollState,
            hoverState = readerScrollbarHoverState,
            modifier =
              Modifier.align(Alignment.CenterEnd)
                .fillMaxHeight()
                .padding(
                  top = contentPadding.calculateTopPadding() + 4.dp,
                  bottom = contentPadding.calculateBottomPadding() + 8.dp,
                  end = 3.dp,
                ),
          )
        }
      }
    }
  }
}

@Composable
private fun rememberReaderMarkdownComponents(isDarkTheme: Boolean): MarkdownComponents =
  remember(isDarkTheme) {
    markdownComponents(
      text = { cm ->
        SafeMarkdownText(
          content = cm.node.safeUnescapedTextInNode(cm.content),
          node = cm.node,
          style = cm.typography.text,
          applyFocusReading = true,
        )
      },
      heading1 = { cm ->
        SafeMarkdownHeader(content = cm.content, node = cm.node, style = cm.typography.h1)
      },
      heading2 = { cm ->
        SafeMarkdownHeader(content = cm.content, node = cm.node, style = cm.typography.h2)
      },
      heading3 = { cm ->
        SafeMarkdownHeader(content = cm.content, node = cm.node, style = cm.typography.h3)
      },
      heading4 = { cm ->
        SafeMarkdownHeader(content = cm.content, node = cm.node, style = cm.typography.h4)
      },
      heading5 = { cm ->
        SafeMarkdownHeader(content = cm.content, node = cm.node, style = cm.typography.h5)
      },
      heading6 = { cm ->
        SafeMarkdownHeader(content = cm.content, node = cm.node, style = cm.typography.h6)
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
        SafeMarkdownParagraph(content = cm.content, node = cm.node, style = cm.typography.paragraph)
      },
      checkbox = { cm ->
        SafeMarkdownCheckBox(content = cm.content, node = cm.node, style = cm.typography.text)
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

@Immutable
internal data class ReaderPagerContentConfig(
  val initialPost: ResolvedPost?,
  val isDarkTheme: Boolean,
  val themeVariant: ThemeVariant,
  val fromScreen: ReaderScreenArgs.FromScreen,
  val sharedElementScope: PostSharedElementScope?,
  val useRootAmbientLayer: Boolean,
  val isFloatingPane: Boolean,
  val contentMaxWidth: Dp,
  val isExpandedBreakpoint: Boolean,
  val articleTtsVoiceId: Int,
  val lastUsedHighlightColor: HighlightColor,
  val playYouTubeVideosInApp: Boolean = true,
)

@Immutable
internal data class ReaderPagerContentCallbacks(
  val onEvent: (ReaderEvent) -> Unit,
  val onImageClick: (ImageClickEvent) -> Unit,
  val onWatchVideo: (url: String, isDirect: Boolean) -> Unit,
  val onResumeAudio: () -> Unit,
  val scrimColorProvider: (() -> Color)?,
)
