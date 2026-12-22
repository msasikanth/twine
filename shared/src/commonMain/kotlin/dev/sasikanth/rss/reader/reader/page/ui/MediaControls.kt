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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.components.ActionTooltip
import dev.sasikanth.rss.reader.components.ConnectedButtonPosition
import dev.sasikanth.rss.reader.components.ConnectedIconButtonGroup
import dev.sasikanth.rss.reader.components.ConnectedLabelButton
import dev.sasikanth.rss.reader.core.model.local.MediaChapter
import dev.sasikanth.rss.reader.data.repository.AudioSeekDuration
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.SleepTimerOption
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.Bedtime
import dev.sasikanth.rss.reader.resources.icons.BedtimeFilled
import dev.sasikanth.rss.reader.resources.icons.Pause
import dev.sasikanth.rss.reader.resources.icons.Play
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.ui.twineSoftPressIndication
import dev.sasikanth.rss.reader.utils.toClipEntry
import dev.sasikanth.rss.reader.utils.toComposePath
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.media_player_unavailable_copied
import twine.shared.generated.resources.media_player_unavailable_message
import twine.shared.generated.resources.media_player_unavailable_title
import twine.shared.generated.resources.pause
import twine.shared.generated.resources.play
import twine.shared.generated.resources.sleep_timer
import twine.shared.generated.resources.sleep_timer_add_minutes
import twine.shared.generated.resources.sleep_timer_end_of_track
import twine.shared.generated.resources.sleep_timer_minutes_short
import twine.shared.generated.resources.sleep_timer_subtract_minutes
import twine.shared.generated.resources.sleep_timer_turn_off

internal val ExtendedControlsAnimationSpec = floatingSpatialSpring(IntSize.VisibilityThreshold)
private val PlayButtonScaleAnimationSpec = floatingQuickSpring<Float>()
private val ScrubberThumbAnimationSpec = floatingQuickSpring(Dp.VisibilityThreshold)
private val SleepTimerMinutes = listOf(5, 10, 15, 30, 45, 60)
private const val SLEEP_TIMER_ADJUST_STEP_MINUTES = 5
private const val SLEEP_TIMER_ADJUST_STEP_MILLIS = SLEEP_TIMER_ADJUST_STEP_MINUTES * 60 * 1000L
internal val MediaTransportButtonContainerSize = 48.dp
internal val MediaTransportButtonIconSize = 26.dp
private val SleepTimerTileShape = SmoothRoundedCornerShape(16.dp)
private val MediaBannerShape = SmoothRoundedCornerShape(16.dp)
private val MediaHintShape = SmoothRoundedCornerShape(8.dp)
private const val PLAY_BUTTON_IDLE_SCALE = 56f / 64f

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

@Immutable
internal data class SleepTimerUiState(
  val selectedOption: SleepTimerOption = SleepTimerOption.None,
  val remainingMillis: Long? = null,
) {
  val isActive: Boolean
    get() = selectedOption !is SleepTimerOption.None

  val canAdjustDuration: Boolean
    get() =
      (selectedOption is SleepTimerOption.Minutes || selectedOption is SleepTimerOption.Custom) &&
        (remainingMillis ?: 0L) > 0L
}

internal fun PlaybackState.isSleepTimerActive(postId: String): Boolean =
  playingPostId == postId && selectedSleepTimerOption !is SleepTimerOption.None

internal fun PlaybackState.toSleepTimerUiState(targetPostId: String): SleepTimerUiState {
  if (playingPostId != targetPostId || selectedSleepTimerOption is SleepTimerOption.None) {
    return SleepTimerUiState()
  }

  return when (selectedSleepTimerOption) {
    SleepTimerOption.None -> SleepTimerUiState()
    SleepTimerOption.EndOfTrack -> {
      val trackRemaining =
        if (duration > 0L) {
          ((duration - currentPosition).coerceAtLeast(0L) / playbackSpeed.coerceAtLeast(0.5f))
            .toLong()
        } else {
          null
        }
      val quantizedRemaining = trackRemaining?.let { (it / 1000L) * 1000L }?.takeIf { it > 0L }
      SleepTimerUiState(
        selectedOption = SleepTimerOption.EndOfTrack,
        remainingMillis = quantizedRemaining,
      )
    }
    is SleepTimerOption.Minutes,
    SleepTimerOption.Custom -> {
      val remaining = sleepTimerRemaining?.takeIf { it > 0L } ?: return SleepTimerUiState()
      SleepTimerUiState(selectedOption = selectedSleepTimerOption, remainingMillis = remaining)
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MediaControls(
  playbackStateFlow: StateFlow<PlaybackState>,
  settledPostId: String,
  seekForwardDuration: AudioSeekDuration,
  seekBackwardDuration: AudioSeekDuration,
  onPlayClick: () -> Unit,
  onPauseClick: () -> Unit,
  onSeek: (Long) -> Unit,
  onSeekForward: () -> Unit,
  onSeekBackward: () -> Unit,
  onSeekForwardDurationChange: (AudioSeekDuration) -> Unit,
  onSeekBackwardDurationChange: (AudioSeekDuration) -> Unit,
  onPlaybackSpeedChange: (Float) -> Unit,
  onSleepTimerClick: () -> Unit,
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
        onSeek = onSeek,
      )
    }

    MediaTransportControls(
      playbackStateFlow = playbackStateFlow,
      settledPostId = settledPostId,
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
    )
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MediaTransportControls(
  playbackStateFlow: StateFlow<PlaybackState>,
  settledPostId: String,
  seekForwardDuration: AudioSeekDuration,
  seekBackwardDuration: AudioSeekDuration,
  onPlayClick: () -> Unit,
  onPauseClick: () -> Unit,
  onSeekForward: () -> Unit,
  onSeekBackward: () -> Unit,
  onSeekForwardDurationChange: (AudioSeekDuration) -> Unit,
  onSeekBackwardDurationChange: (AudioSeekDuration) -> Unit,
  onPlaybackSpeedChange: (Float) -> Unit,
  onSleepTimerClick: () -> Unit,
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
          onPlaybackSpeedChange = onPlaybackSpeedChange,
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
          duration = seekBackwardDuration,
          onSeek = onSeekBackward,
          onDurationChange = onSeekBackwardDurationChange,
        )
      }
    }

    val morphProgressState = animateFloatAsState(if (isPlaying) 1f else 0f)
    val buttonScaleState =
      animateFloatAsState(
        targetValue = if (isPlaying) 1f else PLAY_BUTTON_IDLE_SCALE,
        animationSpec = PlayButtonScaleAnimationSpec,
      )
    val fabMorph = remember {
      Morph(start = MaterialShapes.Circle, end = MaterialShapes.Cookie9Sided)
    }
    val rotationAngleState =
      if (isPlaying) {
        val infiniteTransition = rememberInfiniteTransition(label = "playButtonRotation")
        infiniteTransition.animateFloat(
          initialValue = 0f,
          targetValue = 360f,
          animationSpec =
            infiniteRepeatable(animation = tween(durationMillis = 6000, easing = LinearEasing)),
          label = "playButtonRotatingAngle",
        )
      } else {
        null
      }
    val colorScheme = AppTheme.colorScheme

    val playPauseLabel =
      if (isPlaying) stringResource(Res.string.pause) else stringResource(Res.string.play)
    ActionTooltip(label = playPauseLabel) {
      Box(contentAlignment = Alignment.Center, modifier = Modifier.size(64.dp)) {
        Box(
          modifier =
            Modifier.matchParentSize()
              .graphicsLayer {
                val scale = buttonScaleState.value
                scaleX = scale
                scaleY = scale
                rotationZ = rotationAngleState?.value ?: 0f
              }
              .drawWithCache {
                val path = Path()
                var lastProgress = Float.NaN
                var lastScale = Float.NaN
                onDrawBehind {
                  val progress = morphProgressState.value
                  val scale = size.minDimension
                  if (progress != lastProgress || scale != lastScale) {
                    fabMorph.toComposePath(progress = progress, scale = scale, path = path)
                    lastProgress = progress
                    lastScale = scale
                  }
                  drawPath(path = path, color = colorScheme.primaryContainer)
                }
              }
        )

        Box(
          modifier =
            Modifier.matchParentSize()
              .clip(CircleShape)
              .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  if (isPlaying) onPauseClick() else onPlayClick()
                },
              ),
          contentAlignment = Alignment.Center,
        ) {
          if (transportState.isBuffering) {
            CircularProgressIndicator(
              modifier = Modifier.size(32.dp),
              color = AppTheme.colorScheme.onPrimaryContainer,
              strokeWidth = 2.dp,
            )
          } else {
            Icon(
              modifier = Modifier.size(32.dp),
              imageVector = if (isPlaying) TwineIcons.Pause else TwineIcons.Play,
              contentDescription = playPauseLabel,
              tint = AppTheme.colorScheme.onPrimaryContainer,
            )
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
          duration = seekForwardDuration,
          onSeek = onSeekForward,
          onDurationChange = onSeekForwardDurationChange,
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
          onSleepTimerClick = onSleepTimerClick,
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
    val thumbWidth by
      animateDpAsState(
        targetValue = if (isScrubbing) 6.dp else 4.dp,
        animationSpec = ScrubberThumbAnimationSpec,
      )
    val thumbHeight by
      animateDpAsState(
        targetValue = if (isScrubbing) 24.dp else 20.dp,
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
        Box(
          modifier =
            Modifier.size(width = thumbWidth, height = thumbHeight)
              .background(
                color =
                  if (canSeek) colorScheme.primary else colorScheme.primary.copy(alpha = 0.38f),
                shape = CircleShape,
              )
        )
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
            thumbTrackGapSize = 4.dp,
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
private fun SleepTimerButton(
  playbackStateFlow: StateFlow<PlaybackState>,
  settledPostId: String,
  onSleepTimerClick: () -> Unit,
) {
  val haptic = LocalHapticFeedback.current
  val initialIsActive =
    remember(playbackStateFlow, settledPostId) {
      playbackStateFlow.value.isSleepTimerActive(settledPostId)
    }
  val isActive by
    remember(playbackStateFlow, settledPostId) {
        playbackStateFlow
          .map { state -> state.isSleepTimerActive(settledPostId) }
          .distinctUntilChanged()
      }
      .collectAsStateWithLifecycle(initialIsActive)

  val colorScheme = AppTheme.colorScheme
  val iconTintState =
    animateColorAsState(
      targetValue = if (isActive) colorScheme.primary else colorScheme.onSurfaceVariant,
      animationSpec = floatingQuickSpring(),
    )
  val tintProducer = remember(iconTintState) { ColorProducer { iconTintState.value } }
  val interactionSource = remember { MutableInteractionSource() }
  val indication =
    remember(tintProducer) {
      twineSoftPressIndication(
        bounded = false,
        radius = MediaTransportButtonContainerSize / 2,
        color = tintProducer,
      )
    }
  val label = stringResource(Res.string.sleep_timer)

  ActionTooltip(label = label) {
    Box(
      modifier =
        Modifier.requiredSize(MediaTransportButtonContainerSize)
          .clickable(
            interactionSource = interactionSource,
            indication = indication,
            role = Role.Button,
            onClick = {
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onSleepTimerClick()
            },
          )
          .semantics {
            contentDescription = label
            selected = isActive
          },
      contentAlignment = Alignment.Center,
    ) {
      AnimatedContent(
        targetState = isActive,
        contentAlignment = Alignment.Center,
        transitionSpec = {
          (fadeIn(FloatingEnterEffectSpec) +
              scaleIn(initialScale = 0.85f, animationSpec = floatingQuickSpring()))
            .togetherWith(
              fadeOut(FloatingExitEffectSpec) +
                scaleOut(targetScale = 0.85f, animationSpec = floatingQuickSpring())
            )
        },
        label = "SleepTimerIcon",
      ) { active ->
        Icon(
          modifier = Modifier.requiredSize(MediaTransportButtonIconSize),
          imageVector = if (active) TwineIcons.BedtimeFilled else TwineIcons.Bedtime,
          contentDescription = null,
          tint = iconTintState.value,
        )
      }
    }
  }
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

@Composable
internal fun ReaderSleepTimerContent(
  sleepTimerState: SleepTimerUiState,
  onOptionSelected: (SleepTimerOption) -> Unit,
  onAdjustTimer: (Long) -> Unit,
  modifier: Modifier = Modifier,
  onBack: (() -> Unit)? = null,
) {
  val haptic = LocalHapticFeedback.current
  val remainingMillis = sleepTimerState.remainingMillis
  val showCountdown = sleepTimerState.isActive && remainingMillis != null && remainingMillis > 0L

  Column(modifier = modifier.fillMaxWidth().padding(top = 20.dp, bottom = 24.dp)) {
    Row(
      modifier =
        Modifier.fillMaxWidth().padding(start = if (onBack != null) 16.dp else 24.dp, end = 24.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        if (onBack != null) {
          val backLabel = stringResource(Res.string.buttonGoBack)
          ActionTooltip(label = backLabel) {
            Box(
              modifier =
                Modifier.requiredSize(36.dp)
                  .clip(CircleShape)
                  .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onBack()
                  }
                  .semantics {
                    role = Role.Button
                    contentDescription = backLabel
                  },
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                modifier = Modifier.requiredSize(20.dp),
                imageVector = TwineIcons.ArrowBack,
                contentDescription = null,
                tint = AppTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        Text(
          text = stringResource(Res.string.sleep_timer),
          style = MaterialTheme.typography.titleMedium,
          color = AppTheme.colorScheme.onSurface,
        )
      }

      AnimatedVisibility(
        visible = sleepTimerState.isActive,
        enter = fadeIn(FloatingEnterEffectSpec),
        exit = fadeOut(FloatingExitEffectSpec),
      ) {
        Text(
          text = stringResource(Res.string.sleep_timer_turn_off),
          style = MaterialTheme.typography.labelLarge,
          color = AppTheme.colorScheme.primary,
          modifier =
            Modifier.clip(CircleShape)
              .clickable(role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onOptionSelected(SleepTimerOption.None)
              }
              .padding(horizontal = 10.dp, vertical = 6.dp),
        )
      }
    }

    AnimatedVisibility(
      visible = showCountdown,
      enter =
        fadeIn(FloatingEnterEffectSpec) +
          expandVertically(animationSpec = ExtendedControlsAnimationSpec),
      exit =
        fadeOut(FloatingExitEffectSpec) +
          shrinkVertically(animationSpec = ExtendedControlsAnimationSpec),
    ) {
      val displayedRemaining = remainingMillis ?: 0L
      val canSubtract = displayedRemaining > SLEEP_TIMER_ADJUST_STEP_MILLIS

      Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(12.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = formatDuration(displayedRemaining),
            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
            color = AppTheme.colorScheme.onSurface,
            maxLines = 1,
          )

          if (sleepTimerState.canAdjustDuration) {
            ConnectedIconButtonGroup {
              ConnectedLabelButton(
                text =
                  stringResource(
                    Res.string.sleep_timer_subtract_minutes,
                    SLEEP_TIMER_ADJUST_STEP_MINUTES,
                  ),
                position = ConnectedButtonPosition.Leading,
                enabled = canSubtract,
                modifier = Modifier.graphicsLayer { alpha = if (canSubtract) 1f else 0.38f },
                onClick = {
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onAdjustTimer(-SLEEP_TIMER_ADJUST_STEP_MILLIS)
                },
              )

              ConnectedLabelButton(
                text =
                  stringResource(
                    Res.string.sleep_timer_add_minutes,
                    SLEEP_TIMER_ADJUST_STEP_MINUTES,
                  ),
                position = ConnectedButtonPosition.Trailing,
                enabled = true,
                onClick = {
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onAdjustTimer(SLEEP_TIMER_ADJUST_STEP_MILLIS)
                },
              )
            }
          }
        }

        HorizontalDivider(
          modifier = Modifier.padding(top = 16.dp),
          color = AppTheme.colorScheme.outlineVariant,
        )
      }
    }

    Spacer(Modifier.height(16.dp))

    Column(
      modifier = Modifier.padding(horizontal = 24.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      SleepTimerMinutes.chunked(3).forEach { rowMinutes ->
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          rowMinutes.forEach { minutes ->
            val option = SleepTimerOption.Minutes(minutes)
            SleepTimerPresetTile(
              label = stringResource(Res.string.sleep_timer_minutes_short, minutes),
              isSelected = sleepTimerState.selectedOption == option,
              onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onOptionSelected(option)
              },
              modifier = Modifier.weight(1f),
            )
          }
        }
      }

      SleepTimerPresetTile(
        label = stringResource(Res.string.sleep_timer_end_of_track),
        isSelected = sleepTimerState.selectedOption is SleepTimerOption.EndOfTrack,
        onClick = {
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          onOptionSelected(SleepTimerOption.EndOfTrack)
        },
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
private fun SleepTimerPresetTile(
  label: String,
  isSelected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyle = LocalTranslucentStyles.current
  val backgroundColor by
    animateColorAsState(
      targetValue =
        if (isSelected) colorScheme.inverseSurface else translucentStyle.default.background,
      animationSpec = floatingQuickSpring(),
    )
  val textColor by
    animateColorAsState(
      targetValue = if (isSelected) colorScheme.inverseOnSurface else colorScheme.onSurface,
      animationSpec = floatingQuickSpring(),
    )

  Box(
    modifier =
      modifier
        .requiredHeightIn(min = 44.dp)
        .clip(SleepTimerTileShape)
        .drawBehind { drawRect(backgroundColor) }
        .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      color = textColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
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
