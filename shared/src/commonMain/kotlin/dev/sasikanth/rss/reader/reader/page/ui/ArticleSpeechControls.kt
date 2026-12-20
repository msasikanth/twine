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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.components.ActionTooltip
import dev.sasikanth.rss.reader.components.ConnectedButtonPosition
import dev.sasikanth.rss.reader.components.ConnectedIconButton
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.components.InverseButton
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.data.repository.AudioSeekDuration
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.tts.ArticleTtsModelState
import dev.sasikanth.rss.reader.media.tts.ArticleTtsVoice
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.DropdownIcon
import dev.sasikanth.rss.reader.resources.icons.Play
import dev.sasikanth.rss.reader.resources.icons.Stop
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.utils.formatFileSize
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.articleTtsDownloadAction
import twine.shared.generated.resources.articleTtsDownloadFailed
import twine.shared.generated.resources.articleTtsDownloading
import twine.shared.generated.resources.articleTtsExtracting
import twine.shared.generated.resources.articleTtsSetupSubtitle
import twine.shared.generated.resources.articleTtsSetupTitle
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.nowPlayingStop
import twine.shared.generated.resources.readerListen
import twine.shared.generated.resources.retryDownload

private enum class ArticleSpeechControlMode {
  Idle,
  Setup,
  Downloading,
  Active,
}

@Composable
internal fun ArticleTtsVoiceMenuButton(
  selectedVoiceId: Int,
  voices: List<ArticleTtsVoice>,
  onVoiceSelected: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (voices.isEmpty()) return

  var showVoiceMenu by remember { mutableStateOf(false) }
  val selectedVoice = voices.firstOrNull { it.id == selectedVoiceId } ?: voices.first()
  val colorScheme = AppTheme.colorScheme

  Box(modifier = modifier) {
    Row(
      modifier =
        Modifier.clip(CircleShape)
          .clickable { showVoiceMenu = true }
          .padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = selectedVoice.label,
        style = MaterialTheme.typography.labelLarge,
        color = colorScheme.onSurface,
      )
      Icon(
        imageVector = TwineIcons.DropdownIcon,
        contentDescription = null,
        tint = colorScheme.onSurfaceVariant,
        modifier = Modifier.requiredSize(18.dp),
      )
    }

    DropdownMenu(expanded = showVoiceMenu, onDismissRequest = { showVoiceMenu = false }) {
      voices.forEach { voice ->
        val isSelected = voice.id == selectedVoice.id
        DropdownMenuItem(
          text = voice.label,
          selected = isSelected,
          trailingIcon = if (isSelected) TwineIcons.Check else null,
          onClick = {
            showVoiceMenu = false
            onVoiceSelected(voice.id)
          },
        )
      }
    }
  }
}

@Composable
internal fun ArticleSpeechControlsBlock(
  readerPostId: String,
  playbackStateFlow: StateFlow<PlaybackState>,
  modelState: ArticleTtsModelState,
  voiceId: Int,
  voices: List<ArticleTtsVoice>,
  estimatedDownloadBytes: Long,
  seekForwardDuration: AudioSeekDuration,
  seekBackwardDuration: AudioSeekDuration,
  onListenClick: () -> Unit,
  onResumeClick: () -> Unit,
  onPauseClick: () -> Unit,
  onStopClick: () -> Unit,
  onSeek: (Long) -> Unit,
  onSeekForward: () -> Unit,
  onSeekBackward: () -> Unit,
  onSeekForwardDurationChange: (AudioSeekDuration) -> Unit,
  onSeekBackwardDurationChange: (AudioSeekDuration) -> Unit,
  onPlaybackSpeedChange: (Float) -> Unit,
  onSleepTimerClick: () -> Unit,
  onDownloadClick: () -> Unit,
  onCancelDownloadClick: () -> Unit,
  onVoiceChange: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val initialIsSpeechActive =
    remember(playbackStateFlow, readerPostId) {
      playbackStateFlow.value.let { it.playingPostId == readerPostId && it.isSpeech }
    }
  val isSpeechActive by
    remember(playbackStateFlow, readerPostId) {
        playbackStateFlow
          .map { it.playingPostId == readerPostId && it.isSpeech }
          .distinctUntilChanged()
      }
      .collectAsStateWithLifecycle(initialIsSpeechActive)

  var showInlineDownloadPrompt by rememberSaveable(readerPostId) { mutableStateOf(false) }
  var pendingAutoPlayAfterDownload by remember(readerPostId) { mutableStateOf(false) }

  LaunchedEffect(modelState, pendingAutoPlayAfterDownload) {
    if (modelState is ArticleTtsModelState.Ready && pendingAutoPlayAfterDownload) {
      pendingAutoPlayAfterDownload = false
      showInlineDownloadPrompt = false
      onListenClick()
    }
  }

  val mode =
    when {
      isSpeechActive -> ArticleSpeechControlMode.Active
      modelState is ArticleTtsModelState.Downloading && showInlineDownloadPrompt ->
        ArticleSpeechControlMode.Downloading
      showInlineDownloadPrompt && modelState !is ArticleTtsModelState.Ready ->
        ArticleSpeechControlMode.Setup
      else -> ArticleSpeechControlMode.Idle
    }

  AnimatedContent(
    targetState = mode,
    modifier = modifier.fillMaxWidth(),
    transitionSpec = {
      fadeIn(FloatingEnterEffectSpec) togetherWith
        fadeOut(FloatingExitEffectSpec) using
        SizeTransform(clip = true) { _, _ -> ExtendedControlsAnimationSpec }
    },
    label = "articleSpeechControls",
  ) { targetMode ->
    val colorScheme = AppTheme.colorScheme
    when (targetMode) {
      ArticleSpeechControlMode.Active -> {
        val haptic = LocalHapticFeedback.current
        val stopLabel = stringResource(Res.string.nowPlayingStop)

        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            ArticleTtsVoiceMenuButton(
              selectedVoiceId = voiceId,
              voices = voices,
              onVoiceSelected = onVoiceChange,
            )

            ActionTooltip(label = stopLabel) {
              ConnectedIconButton(
                icon = TwineIcons.Stop,
                label = stopLabel,
                position = ConnectedButtonPosition.Single,
                width = 40.dp,
                height = 40.dp,
                iconSize = 20.dp,
                unselectedContainerColor = colorScheme.surfaceContainerHighest,
                unselectedContentColor = colorScheme.onSurfaceVariant,
                onClick = {
                  haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                  onStopClick()
                },
              )
            }
          }

          MediaPlaybackScrubber(
            playbackStateFlow = playbackStateFlow,
            settledPostId = readerPostId,
            onSeek = onSeek,
          )

          MediaTransportControls(
            playbackStateFlow = playbackStateFlow,
            settledPostId = readerPostId,
            seekForwardDuration = seekForwardDuration,
            seekBackwardDuration = seekBackwardDuration,
            onPlayClick = {
              val current = playbackStateFlow.value
              if (current.playingPostId == readerPostId && current.isSpeech) {
                onResumeClick()
              } else {
                onListenClick()
              }
            },
            onPauseClick = onPauseClick,
            onSeekForward = onSeekForward,
            onSeekBackward = onSeekBackward,
            onSeekForwardDurationChange = onSeekForwardDurationChange,
            onSeekBackwardDurationChange = onSeekBackwardDurationChange,
            onPlaybackSpeedChange = onPlaybackSpeedChange,
            onSleepTimerClick = onSleepTimerClick,
            alwaysShowExtendedControls = true,
          )

          HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
      }
      ArticleSpeechControlMode.Downloading -> {
        val downloading = modelState as? ArticleTtsModelState.Downloading
        Column(
          modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (downloading == null || downloading.isExtracting || downloading.progress == null) {
            LinearProgressIndicator(
              modifier = Modifier.fillMaxWidth(),
              color = colorScheme.primary,
              trackColor = colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
            )
          } else {
            LinearProgressIndicator(
              progress = { downloading.progress ?: 0f },
              modifier = Modifier.fillMaxWidth(),
              color = colorScheme.primary,
              trackColor = colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text =
                if (downloading?.isExtracting == true) {
                  stringResource(Res.string.articleTtsExtracting)
                } else {
                  stringResource(
                    Res.string.articleTtsDownloading,
                    formatFileSize(downloading?.downloadedBytes ?: 0L),
                    formatFileSize(downloading?.totalBytes ?: estimatedDownloadBytes),
                  )
                },
              style = MaterialTheme.typography.labelMedium,
              color = colorScheme.onSurfaceVariant,
            )
            TextButton(
              onClick = {
                pendingAutoPlayAfterDownload = false
                showInlineDownloadPrompt = false
                onCancelDownloadClick()
              },
              colors = ButtonDefaults.textButtonColors(contentColor = colorScheme.onSurfaceVariant),
            ) {
              Text(text = stringResource(Res.string.buttonCancel))
            }
          }

          HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
      }
      ArticleSpeechControlMode.Setup -> {
        val errorMessage = (modelState as? ArticleTtsModelState.Error)?.message
        Column(
          modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              text = stringResource(Res.string.articleTtsSetupTitle),
              style = MaterialTheme.typography.titleSmall,
              color = colorScheme.onSurface,
            )
            Text(
              text =
                stringResource(
                  Res.string.articleTtsSetupSubtitle,
                  formatFileSize(estimatedDownloadBytes),
                ),
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
            )
            if (modelState is ArticleTtsModelState.Error) {
              Text(
                text = errorMessage ?: stringResource(Res.string.articleTtsDownloadFailed),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.error,
              )
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End,
          ) {
            TextButton(
              onClick = {
                pendingAutoPlayAfterDownload = false
                showInlineDownloadPrompt = false
              },
              colors = ButtonDefaults.textButtonColors(contentColor = colorScheme.onSurfaceVariant),
            ) {
              Text(text = stringResource(Res.string.buttonCancel))
            }
            Spacer(Modifier.width(8.dp))
            InverseButton(
              text =
                stringResource(
                  if (modelState is ArticleTtsModelState.Error) {
                    Res.string.retryDownload
                  } else {
                    Res.string.articleTtsDownloadAction
                  }
                ),
              onClick = {
                pendingAutoPlayAfterDownload = true
                onDownloadClick()
              },
            )
          }

          HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
      }
      ArticleSpeechControlMode.Idle -> {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
          TranslucentButton(
            text = stringResource(Res.string.readerListen),
            leadingIcon = TwineIcons.Play,
            onClick = {
              if (modelState is ArticleTtsModelState.Ready) {
                onListenClick()
              } else {
                pendingAutoPlayAfterDownload = true
                showInlineDownloadPrompt = true
              }
            },
          )
        }
      }
    }
  }
}
