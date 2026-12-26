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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.components.ActionTooltip
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.SleepTimerOption
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.Bedtime
import dev.sasikanth.rss.reader.resources.icons.BedtimeFilled
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.ui.twineSoftPressIndication
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.sleep_timer
import twine.shared.generated.resources.sleep_timer_add_minutes
import twine.shared.generated.resources.sleep_timer_end_of_track
import twine.shared.generated.resources.sleep_timer_minutes_short
import twine.shared.generated.resources.sleep_timer_subtract_minutes
import twine.shared.generated.resources.sleep_timer_turn_off

@Composable
internal fun SleepTimerButton(
  playbackStateFlow: StateFlow<PlaybackState>,
  settledPostId: String,
  onSleepTimerClick: () -> Unit,
  modifier: Modifier = Modifier,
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

  ActionTooltip(label = label, modifier = modifier) {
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

@Composable
internal fun ReaderSleepTimerContent(
  sleepTimerState: SleepTimerUiState,
  onOptionSelect: (SleepTimerOption) -> Unit,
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
                onOptionSelect(SleepTimerOption.None)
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
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              TranslucentButton(
                text =
                  stringResource(
                    Res.string.sleep_timer_subtract_minutes,
                    SLEEP_TIMER_ADJUST_STEP_MINUTES,
                  ),
                enabled = canSubtract,
                onClick = {
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onAdjustTimer(-SLEEP_TIMER_ADJUST_STEP_MILLIS)
                },
              )

              TranslucentButton(
                text =
                  stringResource(
                    Res.string.sleep_timer_add_minutes,
                    SLEEP_TIMER_ADJUST_STEP_MINUTES,
                  ),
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
                onOptionSelect(option)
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
          onOptionSelect(SleepTimerOption.EndOfTrack)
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

private val SleepTimerMinutes = listOf(5, 10, 15, 30, 45, 60)
private const val SLEEP_TIMER_ADJUST_STEP_MINUTES = 5
private const val SLEEP_TIMER_ADJUST_STEP_MILLIS = SLEEP_TIMER_ADJUST_STEP_MINUTES * 60 * 1000L
private val SleepTimerTileShape = SmoothRoundedCornerShape(16.dp)
