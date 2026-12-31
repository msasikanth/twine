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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandIn
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.components.ActionTooltip
import dev.sasikanth.rss.reader.core.model.local.MediaChapter
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.ui.MediaPlaybackActions
import dev.sasikanth.rss.reader.media.ui.MediaSeekConfig
import dev.sasikanth.rss.reader.resources.icons.Pause
import dev.sasikanth.rss.reader.resources.icons.Play
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.ui.twineSoftPressIndication
import dev.sasikanth.rss.reader.utils.toClipEntry
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.media_player_unavailable_copied
import twine.shared.generated.resources.media_player_unavailable_message
import twine.shared.generated.resources.media_player_unavailable_title
import twine.shared.generated.resources.pause
import twine.shared.generated.resources.play

@Composable
internal fun MediaControls(
  playbackStateFlow: StateFlow<PlaybackState>,
  settledPostId: String,
  seekConfig: MediaSeekConfig,
  playbackActions: MediaPlaybackActions,
  modifier: Modifier = Modifier,
  contentPadding: PaddingValues =
    PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 24.dp),
) {
  val initialShowExtendedControls =
    remember(playbackStateFlow, settledPostId) {
      playbackStateFlow.value.toMediaTransportState(settledPostId).showExtendedControls
    }
  val showExtendedControls by
    remember(playbackStateFlow, settledPostId) {
        playbackStateFlow
          .map { state -> state.toMediaTransportState(settledPostId).showExtendedControls }
          .distinctUntilChanged()
      }
      .collectAsStateWithLifecycle(initialShowExtendedControls)

  Column(
    modifier = modifier.fillMaxWidth().padding(contentPadding),
    verticalArrangement = Arrangement.spacedBy(if (showExtendedControls) 16.dp else 0.dp),
  ) {
    AnimatedVisibility(
      visible = showExtendedControls,
      enter =
        fadeIn(FloatingEnterEffectSpec) +
          expandVertically(animationSpec = ExtendedControlsAnimationSpec),
      exit =
        fadeOut(FloatingExitEffectSpec) +
          shrinkVertically(animationSpec = ExtendedControlsAnimationSpec),
    ) {
      MediaPlaybackScrubber(
        playbackStateFlow = playbackStateFlow,
        settledPostId = settledPostId,
        onSeek = playbackActions.onSeek,
      )
    }

    MediaTransportControls(
      playbackStateFlow = playbackStateFlow,
      settledPostId = settledPostId,
      seekConfig = seekConfig,
      playbackActions = playbackActions,
    )
  }
}

@Composable
internal fun MediaTransportControls(
  playbackStateFlow: StateFlow<PlaybackState>,
  settledPostId: String,
  seekConfig: MediaSeekConfig,
  playbackActions: MediaPlaybackActions,
  modifier: Modifier = Modifier,
  alwaysShowExtendedControls: Boolean = false,
) {
  val haptic = LocalHapticFeedback.current
  val initialTransportState =
    remember(playbackStateFlow, settledPostId) {
      playbackStateFlow.value.toMediaTransportState(settledPostId)
    }
  val transportState by
    remember(playbackStateFlow, settledPostId) {
        playbackStateFlow
          .map { state -> state.toMediaTransportState(settledPostId) }
          .distinctUntilChanged()
      }
      .collectAsStateWithLifecycle(initialTransportState)

  val isPlaying = transportState.isPlaying || transportState.isBuffering
  val showExtendedControls = alwaysShowExtendedControls || transportState.showExtendedControls

  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceEvenly,
  ) {
    Row(
      modifier = Modifier.weight(1f),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
      AnimatedVisibility(
        visible = showExtendedControls,
        enter =
          fadeIn(FloatingEnterEffectSpec) +
            expandIn(
              animationSpec = ExtendedControlsAnimationSpec,
              expandFrom = Alignment.Center,
              clip = false,
            ),
        exit =
          fadeOut(FloatingExitEffectSpec) +
            shrinkOut(
              animationSpec = ExtendedControlsAnimationSpec,
              shrinkTowards = Alignment.Center,
              clip = false,
            ),
      ) {
        PlaybackSpeedButton(
          playbackSpeed = transportState.playbackSpeed,
          onPlaybackSpeedChange = playbackActions.onPlaybackSpeedChange,
        )
      }

      AnimatedVisibility(
        visible = showExtendedControls,
        enter =
          fadeIn(FloatingEnterEffectSpec) +
            expandIn(
              animationSpec = ExtendedControlsAnimationSpec,
              expandFrom = Alignment.Center,
              clip = false,
            ),
        exit =
          fadeOut(FloatingExitEffectSpec) +
            shrinkOut(
              animationSpec = ExtendedControlsAnimationSpec,
              shrinkTowards = Alignment.Center,
              clip = false,
            ),
      ) {
        SeekDurationButton(
          direction = SeekDirection.Backward,
          duration = seekConfig.backwardDuration,
          onSeek = playbackActions.onSeekBackward,
          onDurationChange = playbackActions.onSeekBackwardDurationChange,
        )
      }
    }

    val colorScheme = AppTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val containerColorState =
      animateColorAsState(
        targetValue = if (isPlaying) colorScheme.primaryContainer else colorScheme.inverseSurface,
        animationSpec = floatingQuickSpring(),
      )
    val contentColorState =
      animateColorAsState(
        targetValue =
          if (isPlaying) colorScheme.onPrimaryContainer else colorScheme.inverseOnSurface,
        animationSpec = floatingQuickSpring(),
      )
    val indication =
      remember(contentColorState) { twineSoftPressIndication(color = { contentColorState.value }) }
    val visualState =
      when {
        transportState.isBuffering -> PlayPauseButtonVisualState.Buffering
        transportState.isPlaying -> PlayPauseButtonVisualState.Playing
        else -> PlayPauseButtonVisualState.Paused
      }

    val playPauseLabel =
      if (isPlaying) stringResource(Res.string.pause) else stringResource(Res.string.play)
    ActionTooltip(label = playPauseLabel) {
      Box(
        modifier =
          Modifier.size(64.dp)
            .clip(CircleShape)
            .drawBehind { drawRect(containerColorState.value) }
            .clickable(
              interactionSource = interactionSource,
              indication = indication,
              onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                if (isPlaying) playbackActions.onPause() else playbackActions.onPlay()
              },
            )
            .semantics {
              role = Role.Button
              contentDescription = playPauseLabel
            },
        contentAlignment = Alignment.Center,
      ) {
        AnimatedContent(
          targetState = visualState,
          contentAlignment = Alignment.Center,
          transitionSpec = {
            (fadeIn(FloatingEnterEffectSpec) +
                scaleIn(initialScale = 0.85f, animationSpec = floatingQuickSpring()))
              .togetherWith(
                fadeOut(FloatingExitEffectSpec) +
                  scaleOut(targetScale = 0.85f, animationSpec = floatingQuickSpring())
              )
          },
          label = "MediaPlayPauseIcon",
        ) { targetVisualState ->
          when (targetVisualState) {
            PlayPauseButtonVisualState.Buffering -> {
              CircularProgressIndicator(
                modifier = Modifier.size(32.dp),
                color = contentColorState.value,
                strokeWidth = 2.dp,
              )
            }
            PlayPauseButtonVisualState.Playing -> {
              Icon(
                modifier = Modifier.size(32.dp),
                imageVector = TwineIcons.Pause,
                contentDescription = null,
                tint = contentColorState.value,
              )
            }
            PlayPauseButtonVisualState.Paused -> {
              Icon(
                modifier = Modifier.size(32.dp),
                imageVector = TwineIcons.Play,
                contentDescription = null,
                tint = contentColorState.value,
              )
            }
          }
        }
      }
    }

    Row(
      modifier = Modifier.weight(1f),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
      AnimatedVisibility(
        visible = showExtendedControls,
        enter =
          fadeIn(FloatingEnterEffectSpec) +
            expandIn(
              animationSpec = ExtendedControlsAnimationSpec,
              expandFrom = Alignment.Center,
              clip = false,
            ),
        exit =
          fadeOut(FloatingExitEffectSpec) +
            shrinkOut(
              animationSpec = ExtendedControlsAnimationSpec,
              shrinkTowards = Alignment.Center,
              clip = false,
            ),
      ) {
        SeekDurationButton(
          direction = SeekDirection.Forward,
          duration = seekConfig.forwardDuration,
          onSeek = playbackActions.onSeekForward,
          onDurationChange = playbackActions.onSeekForwardDurationChange,
        )
      }

      AnimatedVisibility(
        visible = showExtendedControls,
        enter =
          fadeIn(FloatingEnterEffectSpec) +
            expandIn(
              animationSpec = ExtendedControlsAnimationSpec,
              expandFrom = Alignment.Center,
              clip = false,
            ),
        exit =
          fadeOut(FloatingExitEffectSpec) +
            shrinkOut(
              animationSpec = ExtendedControlsAnimationSpec,
              shrinkTowards = Alignment.Center,
              clip = false,
            ),
      ) {
        SleepTimerButton(
          playbackStateFlow = playbackStateFlow,
          settledPostId = settledPostId,
          onSleepTimerClick = playbackActions.onOpenSleepTimer,
        )
      }
    }
  }
}

@Composable
internal fun MediaPlaybackScrubber(
  playbackStateFlow: StateFlow<PlaybackState>,
  settledPostId: String,
  onSeek: (Long) -> Unit,
  modifier: Modifier = Modifier,
  chapters: List<MediaChapter> = emptyList(),
  fallbackPosition: Long = 0L,
  fallbackDuration: Long = 0L,
  onSeekBeforePlay: ((Long) -> Unit)? = null,
) {
  val haptic = LocalHapticFeedback.current
  val initialProgress =
    remember(playbackStateFlow, settledPostId) {
      playbackStateFlow.value.toPlaybackProgress(settledPostId)
    }
  val playbackProgress by
    remember(playbackStateFlow, settledPostId) {
        playbackStateFlow
          .map { state -> state.toPlaybackProgress(settledPostId) }
          .distinctUntilChanged()
      }
      .collectAsStateWithLifecycle(initialProgress)

  val isSettledPostActive = playbackProgress.isSettledPostActive
  val duration =
    when {
      isSettledPostActive && playbackProgress.duration > 0L -> playbackProgress.duration
      fallbackDuration > 0L -> fallbackDuration
      else -> 0L
    }
  val currentPosition =
    when {
      isSettledPostActive && playbackProgress.duration > 0L -> playbackProgress.currentPosition
      isSettledPostActive && playbackProgress.currentPosition > 0L ->
        playbackProgress.currentPosition
      else -> fallbackPosition
    }.coerceIn(0L, duration.coerceAtLeast(0L))

  // While the user is scrubbing, the slider follows the drag instead of the player
  // position. Seeking happens once on release; issuing a seek per drag tick fights
  // async seeks (AVPlayer reports stale positions mid-seek, snapping the thumb back).
  var scrubProgress by remember(settledPostId) { mutableStateOf<Float?>(null) }
  val playerProgress =
    if (duration > 0L) {
      (currentPosition.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    } else {
      0f
    }
  val progress = scrubProgress ?: playerProgress
  val canSeek = duration > 0L
  val seekHandler =
    if (!isSettledPostActive && onSeekBeforePlay != null) {
      onSeekBeforePlay
    } else {
      onSeek
    }

  Column(modifier = modifier) {
    val colorScheme = AppTheme.colorScheme
    val sliderColors =
      SliderDefaults.colors(
        activeTrackColor = colorScheme.primary,
        inactiveTrackColor = colorScheme.onSurface.copy(alpha = 0.14f),
        disabledActiveTrackColor = colorScheme.primary.copy(alpha = 0.38f),
        disabledInactiveTrackColor = colorScheme.onSurface.copy(alpha = 0.08f),
      )
    val isScrubbing = scrubProgress != null
    val thumbSize by
      animateDpAsState(
        targetValue = if (isScrubbing) 16.dp else 12.dp,
        animationSpec = ScrubberThumbAnimationSpec,
      )
    val sliderState = rememberSliderState(value = progress)
    sliderState.value = progress

    Slider(
      modifier = Modifier.padding(top = 8.dp),
      state = sliderState,
      enabled = canSeek,
      onValueChange = {
        val newPosition = (it * duration).toLong()
        val previousPosition = (progress * duration).toLong()
        if (newPosition / 1000 != previousPosition / 1000) {
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        scrubProgress = it
      },
      onValueChangeFinished = {
        scrubProgress?.let { seekHandler((it * duration).toLong()) }
        scrubProgress = null
      },
      thumb = {
        Box(modifier = Modifier.size(16.dp), contentAlignment = Alignment.Center) {
          Box(
            modifier =
              Modifier.size(thumbSize)
                .background(
                  color =
                    if (canSeek) colorScheme.primary else colorScheme.primary.copy(alpha = 0.38f),
                  shape = CircleShape,
                )
          )
        }
      },
      track = {
        val sponsorColor = colorScheme.secondary.copy(alpha = 0.55f)
        val tickColor = colorScheme.backdrop.copy(alpha = 0.65f)
        Box(
          modifier =
            Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).let { base ->
              if (duration > 0L && chapters.size >= 2) {
                base.drawWithContent {
                  drawContent()
                  val trackWidth = size.width
                  val trackHeight = size.height
                  if (trackWidth <= 0f || trackHeight <= 0f) return@drawWithContent

                  val durationFloat = duration.toFloat()
                  val tickWidth = 2.dp.toPx()

                  chapters.forEachIndexed { index, chapter ->
                    if (chapter.isSponsor) {
                      val endMs =
                        chapter.endTimestampMs ?: chapters.getOrNull(index + 1)?.timestampMs
                      if (endMs != null && endMs > chapter.timestampMs) {
                        val startX =
                          (chapter.timestampMs.toFloat() / durationFloat * trackWidth).coerceIn(
                            0f,
                            trackWidth,
                          )
                        val endX =
                          (endMs.toFloat() / durationFloat * trackWidth).coerceIn(
                            startX,
                            trackWidth,
                          )
                        if (endX - startX > 0f) {
                          drawRoundRect(
                            color = sponsorColor,
                            topLeft = Offset(startX, 0f),
                            size = Size(endX - startX, trackHeight),
                            cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f),
                          )
                        }
                      }
                    }
                  }

                  chapters.forEach { chapter ->
                    if (chapter.timestampMs > 0L && chapter.timestampMs < duration) {
                      val x =
                        (chapter.timestampMs.toFloat() / durationFloat * trackWidth).coerceIn(
                          0f,
                          (trackWidth - tickWidth).coerceAtLeast(0f),
                        )
                      drawRect(
                        color = tickColor,
                        topLeft = Offset(x, 0f),
                        size = Size(tickWidth, trackHeight),
                      )
                    }
                  }
                }
              } else {
                base
              }
            }
        ) {
          SliderDefaults.Track(
            modifier = Modifier.height(6.dp),
            sliderState = it,
            enabled = canSeek,
            thumbTrackGapSize = 0.dp,
            colors = sliderColors,
            drawStopIndicator = null,
          )
        }
      },
    )

    val elapsedMillis = (progress * duration).toLong()
    val remainingMillis = (duration - elapsedMillis).coerceAtLeast(0L)
    val timeTextStyle = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")

    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
      Text(
        text = formatDuration(elapsedMillis),
        style = timeTextStyle,
        color = AppTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.weight(1f))
      Text(
        text = if (duration > 0L) "-${formatDuration(remainingMillis)}" else formatDuration(0L),
        style = timeTextStyle,
        color = AppTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
internal fun MediaUnavailableBanner(installationHint: String?, modifier: Modifier = Modifier) {
  val clipboard = LocalClipboard.current
  val coroutineScope = rememberCoroutineScope()
  var copied by remember { mutableStateOf(false) }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .background(AppTheme.colorScheme.surface, MediaBannerShape)
        .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(
      text = stringResource(Res.string.media_player_unavailable_title),
      style = MaterialTheme.typography.titleMedium,
      color = AppTheme.colorScheme.onSurface,
    )

    Text(
      text = stringResource(Res.string.media_player_unavailable_message),
      style = MaterialTheme.typography.bodyMedium,
      color = AppTheme.colorScheme.onSurfaceVariant,
    )

    if (!installationHint.isNullOrBlank()) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .clip(MediaHintShape)
            .background(AppTheme.colorScheme.surfaceContainerHigh)
            .clickable {
              coroutineScope.launch {
                clipboard.setClipEntry(installationHint.toClipEntry())
                copied = true
                delay(2000)
                copied = false
              }
            }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Text(
          modifier = Modifier.weight(1f),
          text = installationHint,
          style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
          color = AppTheme.colorScheme.onSurface,
        )

        if (copied) {
          Text(
            text = stringResource(Res.string.media_player_unavailable_copied),
            style = MaterialTheme.typography.labelMedium,
            color = AppTheme.colorScheme.primary,
          )
        }
      }
    }
  }
}

internal val ExtendedControlsAnimationSpec = floatingSpatialSpring(IntSize.VisibilityThreshold)
internal val MediaTransportButtonContainerSize = 48.dp
internal val MediaTransportButtonIconSize = 26.dp

private enum class PlayPauseButtonVisualState {
  Buffering,
  Playing,
  Paused,
}

@Immutable
private data class MediaTransportState(
  val isPlaying: Boolean = false,
  val isBuffering: Boolean = false,
  val showExtendedControls: Boolean = false,
  val playbackSpeed: Float = 1f,
)

@Immutable
private data class PlaybackProgress(
  val isSettledPostActive: Boolean = false,
  val currentPosition: Long = 0L,
  val duration: Long = 0L,
)

private fun PlaybackState.toMediaTransportState(settledPostId: String): MediaTransportState =
  if (playingPostId == settledPostId) {
    MediaTransportState(
      isPlaying = isPlaying,
      isBuffering = buffering,
      showExtendedControls = duration > 0,
      playbackSpeed = playbackSpeed,
    )
  } else {
    MediaTransportState()
  }

private fun PlaybackState.toPlaybackProgress(settledPostId: String): PlaybackProgress =
  if (playingPostId == settledPostId) {
    PlaybackProgress(
      isSettledPostActive = true,
      currentPosition = currentPosition,
      duration = duration,
    )
  } else {
    PlaybackProgress()
  }

internal fun formatDuration(duration: Long): String {
  val seconds = (duration / 1000) % 60
  val minutes = (duration / (1000 * 60)) % 60
  val hours = (duration / (1000 * 60 * 60))

  return if (hours > 0) {
    "${hours.toString().padStart(2, '0')}:${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
  } else {
    "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
  }
}

private val ScrubberThumbAnimationSpec = floatingQuickSpring(Dp.VisibilityThreshold)
private val MediaBannerShape = SmoothRoundedCornerShape(16.dp)
private val MediaHintShape = SmoothRoundedCornerShape(8.dp)
