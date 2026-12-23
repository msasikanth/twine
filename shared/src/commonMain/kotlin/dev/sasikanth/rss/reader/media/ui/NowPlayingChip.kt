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

package dev.sasikanth.rss.reader.media.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.components.ActionTooltip
import dev.sasikanth.rss.reader.components.ConnectedButtonPosition
import dev.sasikanth.rss.reader.components.ConnectedIconButton
import dev.sasikanth.rss.reader.components.ConnectedIconButtonGroup
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.components.image.AsyncImage
import dev.sasikanth.rss.reader.data.repository.AudioSeekDuration
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.SleepTimerOption
import dev.sasikanth.rss.reader.reader.page.ui.MediaControls
import dev.sasikanth.rss.reader.reader.page.ui.ReaderSleepTimerContent
import dev.sasikanth.rss.reader.reader.page.ui.SleepTimerUiState
import dev.sasikanth.rss.reader.reader.page.ui.toSleepTimerUiState
import dev.sasikanth.rss.reader.resources.icons.Pause
import dev.sasikanth.rss.reader.resources.icons.Play
import dev.sasikanth.rss.reader.resources.icons.RSS
import dev.sasikanth.rss.reader.resources.icons.Stop
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.buildSmoothRectPath
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.ui.twineSoftPressIndication
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.NOW_PLAYING_BOTTOM_BAR_HEIGHT
import dev.sasikanth.rss.reader.utils.onPointerContextMenu
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.nowPlayingOpenEpisode
import twine.shared.generated.resources.nowPlayingStop
import twine.shared.generated.resources.pause
import twine.shared.generated.resources.play
import twine.shared.generated.resources.readerExpandPlayer
import twine.shared.generated.resources.readerNowPlaying

internal enum class HomePlayerPanelMode {
  Collapsed,
  Player,
  SleepTimer,
}

@Immutable
private data class NowPlayingTrackSnapshot(
  val postId: String? = null,
  val isPlaying: Boolean = false,
  val isBuffering: Boolean = false,
  val coverUrl: String? = null,
  val title: String? = null,
  val artist: String? = null,
) {
  val hasTrack: Boolean
    get() = postId != null
}

private fun PlaybackState.toTrackSnapshot(): NowPlayingTrackSnapshot =
  NowPlayingTrackSnapshot(
    postId = playingPostId,
    isPlaying = isPlaying,
    isBuffering = buffering,
    coverUrl = coverUrl,
    title = title,
    artist = artist,
  )

@Composable
private fun rememberTrackSnapshot(
  playbackState: StateFlow<PlaybackState>
): NowPlayingTrackSnapshot {
  val initial = remember(playbackState) { playbackState.value.toTrackSnapshot() }
  val live by
    remember(playbackState) { playbackState.map { it.toTrackSnapshot() }.distinctUntilChanged() }
      .collectAsStateWithLifecycle(initial)
  var lastActive by remember { mutableStateOf(initial.takeIf { it.hasTrack }) }
  if (live.hasTrack) {
    lastActive = live
  }
  return if (live.hasTrack) live else (lastActive ?: live)
}

@Composable
private fun rememberHasTrack(playbackState: StateFlow<PlaybackState>): Boolean {
  val initial = remember(playbackState) { playbackState.value.playingPostId != null }
  return remember(playbackState) {
      playbackState.map { it.playingPostId != null }.distinctUntilChanged()
    }
    .collectAsStateWithLifecycle(initial)
    .value
}

@Composable
private fun rememberProgressState(playbackState: StateFlow<PlaybackState>): State<Float> {
  val initial =
    remember(playbackState) {
      val state = playbackState.value
      if (state.duration > 0L) {
        (state.currentPosition.toFloat() / state.duration).coerceIn(0f, 1f)
      } else {
        0f
      }
    }
  return remember(playbackState) {
      playbackState
        .map {
          if (it.duration > 0L) {
            (it.currentPosition.toFloat() / it.duration).coerceIn(0f, 1f)
          } else {
            0f
          }
        }
        .distinctUntilChanged()
    }
    .collectAsStateWithLifecycle(initial)
}

@Composable
internal fun CompactNowPlayingSlot(
  playbackState: StateFlow<PlaybackState>,
  onPlayPauseClick: () -> Unit,
  onExpandClick: () -> Unit,
  onStopClick: () -> Unit,
  modifier: Modifier = Modifier,
  visible: Boolean = true,
) {
  val hasTrack = rememberHasTrack(playbackState)
  val snapshot = rememberTrackSnapshot(playbackState)
  val progress = rememberProgressState(playbackState)

  AnimatedVisibility(
    visible = visible && hasTrack,
    enter =
      fadeIn(animationSpec = FloatingEnterEffectSpec) +
        expandHorizontally(animationSpec = floatingSpatialSpring(), expandFrom = Alignment.Start),
    exit =
      fadeOut(animationSpec = FloatingExitEffectSpec) +
        shrinkHorizontally(
          animationSpec = floatingSpatialSpring(),
          shrinkTowards = Alignment.Start,
        ),
    modifier = modifier,
  ) {
    val haptic = LocalHapticFeedback.current
    val isActive = snapshot.isPlaying || snapshot.isBuffering
    val controlLabel =
      if (isActive) stringResource(Res.string.pause) else stringResource(Res.string.play)
    val expandLabel = stringResource(Res.string.readerExpandPlayer)
    val stopLabel = stringResource(Res.string.nowPlayingStop)
    var showContextMenu by remember { mutableStateOf(false) }
    var contextMenuOffset by remember { mutableStateOf<Offset?>(null) }

    Row(
      modifier = Modifier.padding(start = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box {
        ActionTooltip(label = expandLabel) {
          NowPlayingProgressArtwork(
            coverUrl = snapshot.coverUrl,
            isBuffering = snapshot.isBuffering,
            progress = progress,
            slotSize = COMPACT_ARTWORK_SLOT_SIZE,
            artworkSize = COMPACT_ARTWORK_SIZE,
            fallbackIconSize = 18.dp,
            modifier =
              Modifier.clip(CircleShape)
                .combinedClickable(
                  onClick = onExpandClick,
                  onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onStopClick()
                  },
                  onLongClickLabel = stopLabel,
                )
                .onPointerContextMenu { offset ->
                  contextMenuOffset = offset
                  showContextMenu = true
                }
                .semantics {
                  role = Role.Button
                  contentDescription = expandLabel
                },
          )
        }

        contextMenuOffset?.let { offset ->
          Box(
            modifier = Modifier.offset { IntOffset(offset.x.roundToInt(), offset.y.roundToInt()) }
          ) {
            DropdownMenu(
              expanded = showContextMenu,
              onDismissRequest = {
                showContextMenu = false
                contextMenuOffset = null
              },
              offset = DpOffset.Zero,
            ) {
              DropdownMenuItem(
                text = stopLabel,
                leadingIcon = TwineIcons.Stop,
                onClick = {
                  showContextMenu = false
                  contextMenuOffset = null
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onStopClick()
                },
              )
            }
          }
        }
      }

      Spacer(Modifier.width(8.dp))

      ActionTooltip(label = controlLabel) {
        NowPlayingPlayPauseButton(
          isPlaying = isActive,
          label = controlLabel,
          onClick = onPlayPauseClick,
        )
      }

      Spacer(Modifier.width(10.dp))

      Box(
        modifier =
          Modifier.width(1.dp).height(32.dp).background(AppTheme.colorScheme.bottomSheetBorder)
      )
    }
  }
}

@Composable
internal fun StandaloneNowPlayingBar(
  playbackState: StateFlow<PlaybackState>,
  onPlayPauseClick: () -> Unit,
  onExpandClick: () -> Unit,
  onStopClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val snapshot = rememberTrackSnapshot(playbackState)
  val progress = rememberProgressState(playbackState)
  val haptic = LocalHapticFeedback.current
  val isActive = snapshot.isPlaying || snapshot.isBuffering
  val controlLabel =
    if (isActive) stringResource(Res.string.pause) else stringResource(Res.string.play)
  val expandLabel = stringResource(Res.string.readerExpandPlayer)
  val stopLabel = stringResource(Res.string.nowPlayingStop)
  val fallbackTitle = stringResource(Res.string.readerNowPlaying)

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .height(NOW_PLAYING_BOTTOM_BAR_HEIGHT)
        .padding(start = 11.dp, end = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier =
        Modifier.weight(1f)
          .clip(MaterialTheme.shapes.large)
          .clickable(onClick = onExpandClick)
          .semantics {
            role = Role.Button
            contentDescription = expandLabel
          }
          .padding(vertical = 4.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      NowPlayingProgressArtwork(
        coverUrl = snapshot.coverUrl,
        isBuffering = snapshot.isBuffering,
        progress = progress,
        slotSize = STANDALONE_ARTWORK_SLOT_SIZE,
        artworkSize = STANDALONE_ARTWORK_SIZE,
        fallbackIconSize = 16.dp,
      )

      Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
        Text(
          modifier =
            if (snapshot.isPlaying) {
              Modifier.basicMarquee(iterations = Int.MAX_VALUE)
            } else {
              Modifier
            },
          text = snapshot.title?.takeIf { it.isNotBlank() } ?: fallbackTitle,
          style = MaterialTheme.typography.labelLarge,
          color = AppTheme.colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        val artist = snapshot.artist
        if (!artist.isNullOrBlank()) {
          Text(
            text = artist,
            style = MaterialTheme.typography.labelSmall,
            color = AppTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
    }

    ConnectedIconButtonGroup {
      ConnectedIconButton(
        icon = if (isActive) TwineIcons.Pause else TwineIcons.Play,
        label = controlLabel,
        position = ConnectedButtonPosition.Leading,
        selected = isActive,
        selectedContainerColor = AppTheme.colorScheme.primaryContainer,
        selectedContentColor = AppTheme.colorScheme.onPrimaryContainer,
        unselectedContainerColor = AppTheme.colorScheme.surfaceContainerHighest,
        onClick = onPlayPauseClick,
      )

      ConnectedIconButton(
        icon = TwineIcons.Stop,
        label = stopLabel,
        position = ConnectedButtonPosition.Trailing,
        unselectedContainerColor = AppTheme.colorScheme.surfaceContainerHighest,
        unselectedContentColor = AppTheme.colorScheme.onSurfaceVariant,
        onClick = {
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onStopClick()
        },
      )
    }
  }
}

@Composable
internal fun HomeExpandedPlayerPanel(
  playbackState: StateFlow<PlaybackState>,
  seekForwardDuration: AudioSeekDuration,
  seekBackwardDuration: AudioSeekDuration,
  onOpenEpisodeClick: () -> Unit,
  onStopClick: () -> Unit,
  onPauseClick: () -> Unit,
  onResumeClick: () -> Unit,
  onSeek: (Long) -> Unit,
  onSeekForward: () -> Unit,
  onSeekBackward: () -> Unit,
  onSeekForwardDurationChange: (AudioSeekDuration) -> Unit,
  onSeekBackwardDurationChange: (AudioSeekDuration) -> Unit,
  onPlaybackSpeedChange: (Float) -> Unit,
  onOpenSleepTimer: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val snapshot = rememberTrackSnapshot(playbackState)
  val haptic = LocalHapticFeedback.current
  val targetPostId = snapshot.postId.orEmpty()
  val openLabel = stringResource(Res.string.nowPlayingOpenEpisode)
  val stopLabel = stringResource(Res.string.nowPlayingStop)
  val fallbackTitle = stringResource(Res.string.readerNowPlaying)

  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier =
        Modifier.fillMaxWidth().padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier =
          Modifier.weight(1f)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onOpenEpisodeClick)
            .semantics {
              role = Role.Button
              contentDescription = openLabel
            }
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        ExpandedPanelArtwork(coverUrl = snapshot.coverUrl, isBuffering = snapshot.isBuffering)

        Column(
          modifier = Modifier.weight(1f),
          horizontalAlignment = Alignment.Start,
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            modifier =
              if (snapshot.isPlaying) {
                Modifier.basicMarquee(iterations = Int.MAX_VALUE)
              } else {
                Modifier
              },
            text = snapshot.title?.takeIf { it.isNotBlank() } ?: fallbackTitle,
            style = MaterialTheme.typography.titleSmall,
            color = AppTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )

          val artist = snapshot.artist
          if (!artist.isNullOrBlank()) {
            Text(
              text = artist,
              style = MaterialTheme.typography.labelSmall,
              color = AppTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }

      ConnectedIconButton(
        icon = TwineIcons.Stop,
        label = stopLabel,
        position = ConnectedButtonPosition.Single,
        width = 40.dp,
        height = 40.dp,
        iconSize = 20.dp,
        unselectedContainerColor = AppTheme.colorScheme.surfaceContainerHighest,
        unselectedContentColor = AppTheme.colorScheme.onSurfaceVariant,
        onClick = {
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onStopClick()
        },
      )
    }

    MediaControls(
      playbackStateFlow = playbackState,
      settledPostId = targetPostId,
      seekForwardDuration = seekForwardDuration,
      seekBackwardDuration = seekBackwardDuration,
      onPlayClick = onResumeClick,
      onPauseClick = onPauseClick,
      onSeek = onSeek,
      onSeekForward = onSeekForward,
      onSeekBackward = onSeekBackward,
      onSeekForwardDurationChange = onSeekForwardDurationChange,
      onSeekBackwardDurationChange = onSeekBackwardDurationChange,
      onPlaybackSpeedChange = onPlaybackSpeedChange,
      onSleepTimerClick = onOpenSleepTimer,
      contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 20.dp),
    )
  }
}

@Composable
internal fun HomeExpandedSleepTimerPanel(
  playbackState: StateFlow<PlaybackState>,
  onSleepTimerOptionSelected: (SleepTimerOption) -> Unit,
  onAdjustSleepTimer: (Long) -> Unit,
  onReturnToPlayer: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val snapshot = rememberTrackSnapshot(playbackState)
  val targetPostId = snapshot.postId.orEmpty()
  val initialSleepTimerState =
    remember(playbackState, targetPostId) {
      if (targetPostId.isEmpty()) SleepTimerUiState()
      else playbackState.value.toSleepTimerUiState(targetPostId)
    }
  val sleepTimerState by
    remember(playbackState, targetPostId) {
        playbackState
          .map { state ->
            if (targetPostId.isEmpty()) SleepTimerUiState()
            else state.toSleepTimerUiState(targetPostId)
          }
          .distinctUntilChanged()
      }
      .collectAsStateWithLifecycle(initialSleepTimerState)

  ReaderSleepTimerContent(
    sleepTimerState = sleepTimerState,
    onOptionSelected = { option ->
      onSleepTimerOptionSelected(option)
      onReturnToPlayer()
    },
    onAdjustTimer = onAdjustSleepTimer,
    onBack = onReturnToPlayer,
    modifier = modifier,
  )
}

@Composable
private fun NowPlayingProgressArtwork(
  coverUrl: String?,
  isBuffering: Boolean,
  progress: State<Float>,
  slotSize: Dp,
  artworkSize: Dp,
  fallbackIconSize: Dp,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val ringColor = colorScheme.primary
  val trackColor = colorScheme.onSurfaceVariant.copy(alpha = RING_TRACK_ALPHA)

  Box(
    modifier =
      modifier.size(slotSize).drawWithCache {
        val strokeWidth = RING_STROKE_WIDTH.toPx()
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)

        onDrawBehind {
          drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke,
          )

          val sweep = progress.value.coerceIn(0f, 1f) * 360f
          if (sweep > 0f) {
            drawArc(
              color = ringColor,
              startAngle = -90f,
              sweepAngle = sweep,
              useCenter = false,
              topLeft = topLeft,
              size = arcSize,
              style = stroke,
            )
          }
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    ArtworkImage(
      coverUrl = coverUrl,
      isBuffering = isBuffering,
      size = artworkSize,
      fallbackIconSize = fallbackIconSize,
      shape = CircleShape,
      spinnerSize = 16.dp,
    )
  }
}

@Composable
private fun ExpandedPanelArtwork(coverUrl: String?, isBuffering: Boolean) {
  val borderColor = AppTheme.colorScheme.outlineVariant
  Box(
    modifier =
      Modifier.drawWithCache {
        val strokeWidth = 1.dp.toPx()
        val halfStroke = strokeWidth / 2f
        val borderStroke = Stroke(width = strokeWidth)
        val borderPath =
          buildSmoothRectPath(
            size = size,
            radiusPx = EXPANDED_ARTWORK_CORNER_RADIUS.toPx(),
            inset = halfStroke,
          )
        onDrawWithContent {
          drawContent()
          drawPath(path = borderPath, color = borderColor, style = borderStroke)
        }
      }
  ) {
    ArtworkImage(
      coverUrl = coverUrl,
      isBuffering = isBuffering,
      size = EXPANDED_ARTWORK_SIZE,
      fallbackIconSize = 18.dp,
      shape = ExpandedArtworkShape,
      spinnerSize = 18.dp,
    )
  }
}

@Composable
private fun ArtworkImage(
  coverUrl: String?,
  isBuffering: Boolean,
  size: Dp,
  fallbackIconSize: Dp,
  shape: androidx.compose.ui.graphics.Shape,
  spinnerSize: Dp,
) {
  Box(modifier = Modifier.requiredSize(size).clip(shape), contentAlignment = Alignment.Center) {
    if (!coverUrl.isNullOrBlank() && !LocalBlockImage.current) {
      AsyncImage(
        url = coverUrl,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.requiredSize(size),
      )
    } else {
      Box(
        modifier =
          Modifier.requiredSize(size).background(AppTheme.colorScheme.surfaceContainerHigh),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          modifier = Modifier.requiredSize(fallbackIconSize),
          imageVector = TwineIcons.RSS,
          contentDescription = null,
          tint = AppTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    if (isBuffering) {
      Box(modifier = Modifier.requiredSize(size).background(SCRIM))
      CircularProgressIndicator(
        modifier = Modifier.requiredSize(spinnerSize),
        color = Color.White,
        strokeWidth = 2.dp,
      )
    }
  }
}

@Composable
private fun NowPlayingPlayPauseButton(isPlaying: Boolean, label: String, onClick: () -> Unit) {
  val colorScheme = AppTheme.colorScheme
  val interactionSource = remember { MutableInteractionSource() }
  val containerColorState =
    animateColorAsState(
      targetValue =
        if (isPlaying) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest,
      animationSpec = floatingQuickSpring(),
    )
  val contentColorState =
    animateColorAsState(
      targetValue = if (isPlaying) colorScheme.onPrimaryContainer else colorScheme.onSurface,
      animationSpec = floatingQuickSpring(),
    )
  val indication =
    remember(contentColorState) { twineSoftPressIndication(color = { contentColorState.value }) }

  Box(
    modifier =
      Modifier.requiredSize(PLAY_PAUSE_BUTTON_SIZE)
        .clip(CircleShape)
        .drawBehind { drawRect(containerColorState.value) }
        .clickable(
          interactionSource = interactionSource,
          indication = indication,
          onClick = onClick,
        )
        .semantics {
          role = Role.Button
          contentDescription = label
        },
    contentAlignment = Alignment.Center,
  ) {
    AnimatedContent(
      targetState = isPlaying,
      contentAlignment = Alignment.Center,
      transitionSpec = {
        (fadeIn(FloatingEnterEffectSpec) +
            scaleIn(initialScale = 0.85f, animationSpec = floatingQuickSpring()))
          .togetherWith(
            fadeOut(FloatingExitEffectSpec) +
              scaleOut(targetScale = 0.85f, animationSpec = floatingQuickSpring())
          )
      },
      label = "NowPlayingPlayPauseIcon",
    ) { playing ->
      Icon(
        modifier = Modifier.requiredSize(if (playing) 20.dp else 22.dp),
        imageVector = if (playing) TwineIcons.Pause else TwineIcons.Play,
        contentDescription = null,
        tint = contentColorState.value,
      )
    }
  }
}

private val SCRIM = Color.Black.copy(alpha = 0.45f)
private val EXPANDED_ARTWORK_CORNER_RADIUS = 16.dp
private val ExpandedArtworkShape = SmoothRoundedCornerShape(EXPANDED_ARTWORK_CORNER_RADIUS)
private val COMPACT_ARTWORK_SIZE = 42.dp
private val COMPACT_ARTWORK_SLOT_SIZE = 48.dp
private val STANDALONE_ARTWORK_SIZE = 36.dp
private val STANDALONE_ARTWORK_SLOT_SIZE = 42.dp
private val EXPANDED_ARTWORK_SIZE = 48.dp
private val PLAY_PAUSE_BUTTON_SIZE = 40.dp
private val RING_STROKE_WIDTH = 2.dp
private const val RING_TRACK_ALPHA = 0.25f
