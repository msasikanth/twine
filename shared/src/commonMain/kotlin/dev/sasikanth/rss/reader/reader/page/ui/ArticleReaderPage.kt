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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mikepenz.markdown.compose.components.MarkdownComponents
import com.mikepenz.markdown.model.State
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.data.repository.AudioSeekDuration
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.tts.ArticleTtsModelState
import dev.sasikanth.rss.reader.media.tts.ArticleTtsVoice
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.reader.page.ReaderProcessingProgress
import dev.sasikanth.rss.reader.reader.ui.ImageClickEvent
import dev.sasikanth.rss.reader.reader.ui.READER_BACKDROP_SCROLL_FADE_DISTANCE
import dev.sasikanth.rss.reader.reader.ui.resolveReaderBackdropScrollVisibility
import dev.sasikanth.rss.reader.resources.icons.OpenBrowser
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.rememberReaderBodyTransitionModifier
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.noReaderContent
import twine.shared.generated.resources.openWebsite

private const val ARTICLE_SPEECH_CONTROLS_KEY = "article-speech-controls"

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
  onBookmarkClick: () -> Unit,
  onCommentsClick: () -> Unit,
  onMarkAsUnread: () -> Unit,
  onOpenWebsite: () -> Unit,
  onImageClick: (ImageClickEvent) -> Unit,
  onContentWidthChanged: (Dp) -> Unit,
  modifier: Modifier = Modifier,
  authors: List<String> = emptyList(),
  sharedElementScope: PostSharedElementScope? = null,
  onBackdropVisibilityProviderChanged: ((() -> Float)?) -> Unit = {},
  onScrollStateChanged: (LazyListState?) -> Unit = {},
  playbackStateFlow: StateFlow<PlaybackState>? = null,
  isArticleTtsSupported: Boolean = false,
  articleTtsModelState: ArticleTtsModelState = ArticleTtsModelState.Unsupported,
  articleTtsVoiceId: Int = 0,
  articleTtsVoices: List<ArticleTtsVoice> = emptyList(),
  articleTtsEstimatedDownloadBytes: Long = 0L,
  seekForwardDuration: AudioSeekDuration = AudioSeekDuration.Default,
  seekBackwardDuration: AudioSeekDuration = AudioSeekDuration.Default,
  onListenArticleClick: () -> Unit = {},
  onPauseAudio: () -> Unit = {},
  onResumeAudio: () -> Unit = {},
  onStopAudio: () -> Unit = {},
  onSeekAudio: (Long) -> Unit = {},
  onSeekForward: () -> Unit = {},
  onSeekBackward: () -> Unit = {},
  onSeekForwardDurationChange: (AudioSeekDuration) -> Unit = {},
  onSeekBackwardDurationChange: (AudioSeekDuration) -> Unit = {},
  onPlaybackSpeedChange: (Float) -> Unit = {},
  onOpenSleepTimer: () -> Unit = {},
  onDownloadArticleTtsModel: () -> Unit = {},
  onCancelArticleTtsModelDownload: () -> Unit = {},
  onArticleTtsVoiceChange: (Int) -> Unit = {},
  onHeroVisibilityChanged: (Boolean) -> Unit = {},
) {
  val listState = rememberLazyListState()
  DisposableEffect(readerPost.id, listState) {
    onScrollStateChanged(listState)
    onDispose { onScrollStateChanged(null) }
  }
  val density = LocalDensity.current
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
    onBackdropVisibilityProviderChanged(backdropVisibilityProvider)
    onDispose { onBackdropVisibilityProviderChanged(null) }
  }

  val topPadding = contentPaddingValues.calculateTopPadding()
  val bottomPadding = contentPaddingValues.calculateBottomPadding()
  val lazyColumnContentPadding =
    remember(topPadding, bottomPadding) {
      PaddingValues(top = topPadding, bottom = bottomPadding + 48.dp)
    }
  val bodyTransitionModifier =
    rememberReaderBodyTransitionModifier(enabled = sharedElementScope != null)

  if (isArticleTtsSupported && playbackStateFlow != null) {
    val topPaddingPx = with(density) { topPadding.roundToPx() }
    val isSpeechControlsVisible by
      remember(listState, topPaddingPx) {
        derivedStateOf {
          val controlsItem =
            listState.layoutInfo.visibleItemsInfo.firstOrNull {
              it.key == ARTICLE_SPEECH_CONTROLS_KEY
            }
          controlsItem != null && (controlsItem.offset + controlsItem.size) > topPaddingPx
        }
      }
    LaunchedEffect(isSpeechControlsVisible) { onHeroVisibilityChanged(isSpeechControlsVisible) }
  } else {
    LaunchedEffect(readerPost.id) { onHeroVisibilityChanged(true) }
  }

  LazyColumn(
    modifier =
      modifier
        .fillMaxSize()
        .readerContentWidthAndScrims(
          listState = listState,
          topPadding = topPadding,
          onContentWidthChanged = onContentWidthChanged,
          backdropVisibilityProvider = backdropVisibilityProvider,
        ),
    state = listState,
    overscrollEffect = null,
    contentPadding = lazyColumnContentPadding,
  ) {
    item(key = "reader-header", contentType = "reader-header") {
      PostHeader(
        modifier = Modifier.padding(bottom = if (isArticleTtsSupported) 16.dp else 36.dp),
        readerPost = readerPost,
        showFullArticle = showFullArticle,
        page = page,
        pagerState = pagerState,
        darkTheme = isDarkTheme,
        themeVariant = themeVariant,
        fromScreen = fromScreen,
        onBookmarkClick = onBookmarkClick,
        onCommentsClick = onCommentsClick,
        onMarkAsUnread = onMarkAsUnread,
        onImageClick = onImageClick,
        authors = authors,
        sharedElementScope = sharedElementScope,
      )
    }

    if (isArticleTtsSupported && playbackStateFlow != null) {
      item(key = ARTICLE_SPEECH_CONTROLS_KEY, contentType = ARTICLE_SPEECH_CONTROLS_KEY) {
        DisableSelection {
          ArticleSpeechControlsBlock(
            readerPostId = readerPost.id,
            playbackStateFlow = playbackStateFlow,
            modelState = articleTtsModelState,
            voiceId = articleTtsVoiceId,
            voices = articleTtsVoices,
            estimatedDownloadBytes = articleTtsEstimatedDownloadBytes,
            seekForwardDuration = seekForwardDuration,
            seekBackwardDuration = seekBackwardDuration,
            onListenClick = onListenArticleClick,
            onResumeClick = onResumeAudio,
            onPauseClick = onPauseAudio,
            onStopClick = onStopAudio,
            onSeek = onSeekAudio,
            onSeekForward = onSeekForward,
            onSeekBackward = onSeekBackward,
            onSeekForwardDurationChange = onSeekForwardDurationChange,
            onSeekBackwardDurationChange = onSeekBackwardDurationChange,
            onPlaybackSpeedChange = onPlaybackSpeedChange,
            onSleepTimerClick = onOpenSleepTimer,
            onDownloadClick = onDownloadArticleTtsModel,
            onCancelDownloadClick = onCancelArticleTtsModelDownload,
            onVoiceChange = onArticleTtsVoiceChange,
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
                    onClick = onOpenWebsite,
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
