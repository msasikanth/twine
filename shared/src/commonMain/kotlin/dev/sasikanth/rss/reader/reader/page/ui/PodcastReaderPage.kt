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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
import dev.sasikanth.rss.reader.components.ActionTooltip
import dev.sasikanth.rss.reader.components.AlertDialog
import dev.sasikanth.rss.reader.components.ConnectedButtonPosition
import dev.sasikanth.rss.reader.components.ConnectedIconButtonGroup
import dev.sasikanth.rss.reader.components.ConnectedLabelButton
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.IconButtonSize
import dev.sasikanth.rss.reader.components.InverseButton
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.core.model.local.AudioDownloadStatus
import dev.sasikanth.rss.reader.core.model.local.MediaChapter
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.data.repository.AudioSeekDuration
import dev.sasikanth.rss.reader.home.ui.PostActions
import dev.sasikanth.rss.reader.media.LocalAudioDownloadManager
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.reader.ReaderContentType
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.reader.page.ReaderProcessingProgress
import dev.sasikanth.rss.reader.reader.resolvePostListImageUrl
import dev.sasikanth.rss.reader.reader.ui.ImageClickEvent
import dev.sasikanth.rss.reader.reader.ui.READER_BACKDROP_SCROLL_FADE_DISTANCE
import dev.sasikanth.rss.reader.reader.ui.resolveReaderBackdropScrollVisibility
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.Download
import dev.sasikanth.rss.reader.resources.icons.DownloadDone
import dev.sasikanth.rss.reader.resources.icons.OpenBrowser
import dev.sasikanth.rss.reader.resources.icons.Refresh
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalPostSharedTransitionState
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.rememberPostSharedImageTransition
import dev.sasikanth.rss.reader.ui.rememberReaderBodyTransitionModifier
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.LocalWindowSizeClass
import dev.sasikanth.rss.reader.utils.formatCompactDuration
import dev.sasikanth.rss.reader.utils.formatRelativeTime
import dev.sasikanth.rss.reader.utils.truncateForDisplay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.cancelDownload
import twine.shared.generated.resources.downloadAudio
import twine.shared.generated.resources.openWebsite
import twine.shared.generated.resources.readerChapterSponsor
import twine.shared.generated.resources.readerChapters
import twine.shared.generated.resources.readerShowNotes
import twine.shared.generated.resources.remove
import twine.shared.generated.resources.removeDownload
import twine.shared.generated.resources.removeDownloadDialogTitle
import twine.shared.generated.resources.retryDownload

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
    DisposableEffect(readerPost.id, notesListState) {
      onScrollStateChanged(notesListState)
      onDispose { onScrollStateChanged(null) }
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
    DisposableEffect(readerPost.id, listState) {
      onScrollStateChanged(listState)
      onDispose { onScrollStateChanged(null) }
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
  Text(
    modifier = bodyTransitionModifier,
    text = displayTitle,
    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
    color = colorScheme.onSurface,
    textAlign = TextAlign.Center,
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
      }

      Spacer(Modifier.requiredWidth(8.dp))

      PodcastAudioDownloadButton(readerPost = readerPost)

      Spacer(Modifier.requiredWidth(4.dp))

      PostActions(
        postLink = readerPost.link,
        postBookmarked = readerPost.bookmarked,
        postRead = readerPost.read,
        config = ReaderPostMetadataConfig,
        commentsLink = readerPost.commentsLink,
        showDropdown = showDropdown,
        alwaysShowMarkAsUnread = false,
        hideMarkAsOptions = fromScreen == ReaderScreenArgs.FromScreen.Bookmarks,
        onDropdownChange = { showDropdown = it },
        onBookmarkClick = onBookmarkClick,
        onCommentsClick = onCommentsClick,
        togglePostReadClick = onTogglePostRead,
      )
    }
  }
}

@Composable
private fun PodcastAudioDownloadButton(readerPost: ResolvedPost) {
  val downloadManager = LocalAudioDownloadManager.current ?: return
  if (readerPost.audioUrl.isNullOrBlank()) return

  val coroutineScope = rememberCoroutineScope()
  val downloadFlow =
    remember(downloadManager, readerPost.id) { downloadManager.observeDownload(readerPost.id) }
  val download by
    downloadFlow.collectAsStateWithLifecycle(downloadManager.downloadsByPostId.value[readerPost.id])
  var showRemoveDialog by remember(readerPost.id) { mutableStateOf(false) }

  if (showRemoveDialog) {
    AlertDialog(
      title = stringResource(Res.string.removeDownloadDialogTitle),
      confirmText = stringResource(Res.string.remove),
      dismissText = stringResource(Res.string.buttonCancel),
      onConfirm = {
        showRemoveDialog = false
        coroutineScope.launch { downloadManager.removeDownload(readerPost.id) }
      },
      onDismiss = { showRemoveDialog = false },
    )
  }

  val status = download?.status
  when (status) {
    AudioDownloadStatus.QUEUED,
    AudioDownloadStatus.DOWNLOADING -> {
      val label = stringResource(Res.string.cancelDownload)
      val progress = download?.progress
      ActionTooltip(label = label) {
        Box(
          modifier =
            Modifier.requiredSize(IconButtonSize.Small.containerSize)
              .clip(CircleShape)
              .clickable(
                role = Role.Button,
                onClick = { downloadManager.cancelDownload(readerPost.id) },
              )
              .semantics { contentDescription = label },
          contentAlignment = Alignment.Center,
        ) {
          if (progress != null && status == AudioDownloadStatus.DOWNLOADING) {
            CircularProgressIndicator(
              progress = { progress },
              modifier = Modifier.requiredSize(18.dp),
              strokeWidth = 2.dp,
              color = AppTheme.colorScheme.primary,
              trackColor = AppTheme.colorScheme.onSurface.copy(alpha = 0.16f),
            )
          } else {
            CircularProgressIndicator(
              modifier = Modifier.requiredSize(18.dp),
              strokeWidth = 2.dp,
              color = AppTheme.colorScheme.primary,
            )
          }
          Icon(
            imageVector = TwineIcons.Close,
            contentDescription = null,
            tint = AppTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.requiredSize(10.dp),
          )
        }
      }
    }
    AudioDownloadStatus.COMPLETED -> {
      val label = stringResource(Res.string.removeDownload)
      ActionTooltip(label = label) {
        IconButton(
          icon = TwineIcons.DownloadDone,
          contentDescription = label,
          size = IconButtonSize.Small,
          tint = AppTheme.colorScheme.primary,
          onClick = { showRemoveDialog = true },
        )
      }
    }
    AudioDownloadStatus.FAILED -> {
      val label = stringResource(Res.string.retryDownload)
      ActionTooltip(label = label) {
        IconButton(
          icon = TwineIcons.Refresh,
          contentDescription = label,
          size = IconButtonSize.Small,
          tint = AppTheme.colorScheme.error,
          onClick = { downloadManager.download(readerPost) },
        )
      }
    }
    null -> {
      val label = stringResource(Res.string.downloadAudio)
      ActionTooltip(label = label) {
        IconButton(
          icon = TwineIcons.Download,
          contentDescription = label,
          size = IconButtonSize.Small,
          onClick = { downloadManager.download(readerPost) },
        )
      }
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
      val initialShowScrubber =
        remember(playbackStateFlow, readerPost.id, hasSavedProgress) {
          hasSavedProgress ||
            playbackStateFlow.value.let { it.playingPostId == readerPost.id && it.duration > 0L }
        }
      val showScrubber by
        remember(playbackStateFlow, readerPost.id, hasSavedProgress) {
            playbackStateFlow
              .map { state ->
                hasSavedProgress || (state.playingPostId == readerPost.id && state.duration > 0L)
              }
              .distinctUntilChanged()
          }
          .collectAsStateWithLifecycle(initialShowScrubber)

      Column(modifier = modifier.fillMaxWidth()) {
        AnimatedVisibility(
          visible = showScrubber,
          enter =
            fadeIn(FloatingEnterEffectSpec) +
              expandVertically(animationSpec = ExtendedControlsAnimationSpec),
          exit =
            fadeOut(FloatingExitEffectSpec) +
              shrinkVertically(animationSpec = ExtendedControlsAnimationSpec),
        ) {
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
        }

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
          alwaysShowExtendedControls = showScrubber,
        )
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
        ConnectedIconButtonGroup(
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 24.dp)
              .padding(bottom = 16.dp)
              .then(itemModifier)
        ) {
          ConnectedLabelButton(
            text = stringResource(Res.string.readerShowNotes),
            position = ConnectedButtonPosition.Leading,
            selected = selectedTab == PodcastContentTab.ShowNotes,
            onClick = { onTabSelected(PodcastContentTab.ShowNotes) },
            modifier = Modifier.weight(1f),
          )
          ConnectedLabelButton(
            text = stringResource(Res.string.readerChapters),
            position = ConnectedButtonPosition.Trailing,
            selected = selectedTab == PodcastContentTab.Chapters,
            onClick = { onTabSelected(PodcastContentTab.Chapters) },
            modifier = Modifier.weight(1f),
          )
        }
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
