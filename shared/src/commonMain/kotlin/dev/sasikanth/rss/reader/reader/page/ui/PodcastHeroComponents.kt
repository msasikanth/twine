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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.components.InverseButton
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.core.model.local.MediaChapter
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.home.ui.AudioDownloadStatusIndicator
import dev.sasikanth.rss.reader.home.ui.PostActions
import dev.sasikanth.rss.reader.home.ui.rememberAudioDownloadActionState
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.ui.MediaPlaybackActions
import dev.sasikanth.rss.reader.media.ui.MediaSeekConfig
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.reader.find.READER_FIND_HEADER_TITLE_KEY
import dev.sasikanth.rss.reader.reader.resolvePostListImageUrl
import dev.sasikanth.rss.reader.reader.ui.ImageClickEvent
import dev.sasikanth.rss.reader.resources.icons.OpenBrowser
import dev.sasikanth.rss.reader.resources.icons.Play
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalPostSharedTransitionState
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.rememberPostSharedImageTransition
import dev.sasikanth.rss.reader.ui.rememberReaderBodyTransitionModifier
import dev.sasikanth.rss.reader.ui.twineSoftPressIndication
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.formatCompactDuration
import dev.sasikanth.rss.reader.utils.formatRelativeTime
import dev.sasikanth.rss.reader.utils.truncateForDisplay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.openWebsite
import twine.shared.generated.resources.play

@Composable
internal fun ColumnScope.PodcastHeroIdentity(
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
  modifier: Modifier = Modifier,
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
    Box(modifier = modifier.then(imageTransition.modifier)) {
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
internal fun PodcastPlayerControlsBlock(
  readerPost: ResolvedPost,
  isPlayerAvailable: Boolean,
  audioPlayerInstallationHint: String?,
  playbackStateFlow: StateFlow<PlaybackState>,
  chapters: List<MediaChapter>,
  seekConfig: MediaSeekConfig,
  playbackActions: MediaPlaybackActions,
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
              onSeek = playbackActions.onSeek,
              chapters = chapters,
              fallbackPosition = readerPost.audioProgress,
              fallbackDuration = readerPost.audioDuration,
              onSeekBeforePlay = playbackActions.onPlayAt,
            )

            MediaTransportControls(
              playbackStateFlow = playbackStateFlow,
              settledPostId = readerPost.id,
              seekConfig = seekConfig,
              playbackActions = playbackActions,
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
                      playbackActions.onPlay()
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

internal const val HERO_ARTWORK_KEY = "podcast-hero-artwork"
internal const val HERO_CONTROLS_KEY = "podcast-hero-controls"
