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

package dev.sasikanth.rss.reader.media

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import dev.sasikanth.rss.reader.data.repository.AudioDownloadRepository
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.media.tts.AndroidArticleTtsManager
import dev.sasikanth.rss.reader.util.DispatchersProvider
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import me.tatarka.inject.annotations.Inject

private const val EXTRA_ORIGINAL_AUDIO_URL = "dev.sasikanth.rss.reader.EXTRA_ORIGINAL_AUDIO_URL"

@Inject
@AppScope
class AndroidAudioPlayer(
  private val context: Context,
  private val dispatchersProvider: DispatchersProvider,
  private val audioDownloadRepository: AudioDownloadRepository,
  private val ttsManager: AndroidArticleTtsManager,
) : AudioPlayer {

  private val _playbackState = MutableStateFlow(PlaybackState.Idle)
  override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

  override val isSpeechAvailable: Boolean
    get() = ttsManager.isSupported

  private val scope = CoroutineScope(SupervisorJob() + dispatchersProvider.main)
  private var controller: MediaController? = null
  private val controllerDeferred = CompletableDeferred<MediaController>()
  private val availableCommandsFlow = MutableStateFlow(Player.Commands.EMPTY)
  private var currentSpeechVoiceId: Int? = null
  private var playJob: Job? = null
  private var progressJob: Job? = null
  private var sleepTimerJob: Job? = null
  private var sleepTimerRemainingMillis: Long? = null
  private var selectedSleepTimerOption: SleepTimerOption = SleepTimerOption.None

  init {
    scope.launch {
      val sessionToken = SessionToken(context, ComponentName(context, MediaService::class.java))
      val controller = MediaController.Builder(context, sessionToken).buildAsync().await()
      this@AndroidAudioPlayer.controller = controller
      availableCommandsFlow.value = controller.availableCommands
      controllerDeferred.complete(controller)

      controller.addListener(
        object : Player.Listener {
          override fun onIsPlayingChanged(isPlaying: Boolean) {
            updatePlaybackState()
            if (isPlaying) {
              startProgressUpdate()
            } else {
              stopProgressUpdate()
            }
          }

          override fun onPlaybackStateChanged(state: Int) {
            updatePlaybackState()
            if (state == Player.STATE_ENDED) {
              if (_playbackState.value.sleepTimerRemaining == -1L) { // End of track marker
                setSleepTimer(SleepTimerOption.None)
              }
              stop()
            }
          }

          override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
          ) {
            updatePlaybackState()
          }

          override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            updatePlaybackState()
          }

          override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            updatePlaybackState()
          }

          override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            updatePlaybackState()
          }

          override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            updatePlaybackState()
          }

          override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            updatePlaybackState()
          }

          override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
            availableCommandsFlow.value = availableCommands
            updatePlaybackState()
          }
        }
      )
      updatePlaybackState()
      if (controller.isPlaying) {
        startProgressUpdate()
      }
    }
  }

  override fun play(
    url: String,
    title: String,
    artist: String,
    coverUrl: String?,
    postId: String?,
    initialPosition: Long,
  ) {
    playJob?.cancel()
    playJob =
      scope.launch {
        val localPath =
          withContext(dispatchersProvider.io) {
            audioDownloadRepository.completedLocalFilePath(postId = postId, audioUrl = url)
          }
        val mediaUri = if (localPath != null) File(localPath).toUri() else url.toUri()
        val mediaItem =
          MediaItem.Builder()
            .setMediaId(postId ?: url)
            .setUri(mediaUri)
            .setMediaMetadata(
              MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setArtworkUri(coverUrl?.toUri())
                .setExtras(Bundle().apply { putString(EXTRA_ORIGINAL_AUDIO_URL, url) })
                .build()
            )
            .build()

        currentSpeechVoiceId = null
        val controller = controllerDeferred.await()
        controller
          .sendCustomCommand(
            SessionCommand(MediaService.CMD_USE_EXO_PLAYER, Bundle.EMPTY),
            Bundle.EMPTY,
          )
          .await()
        if (!controller.isCommandAvailable(Player.COMMAND_SET_MEDIA_ITEM)) {
          withTimeoutOrNull(2000L) {
            availableCommandsFlow.first { it.contains(Player.COMMAND_SET_MEDIA_ITEM) }
          }
        }
        controller.setMediaItem(mediaItem)
        controller.prepare()

        if (initialPosition > 0) {
          controller.seekTo(initialPosition)
        }

        if (isActive) {
          controller.play()
        }
      }
  }

  override fun playSpeech(
    postId: String,
    title: String,
    artist: String,
    coverUrl: String?,
    segments: List<String>,
    voiceId: Int,
  ) {
    if (segments.isEmpty()) return
    playJob?.cancel()
    currentSpeechVoiceId = voiceId
    playJob =
      scope.launch {
        val controller = controllerDeferred.await()
        val args =
          Bundle().apply {
            putString(MediaService.ARG_POST_ID, postId)
            putString(MediaService.ARG_TITLE, title)
            putString(MediaService.ARG_ARTIST, artist)
            putString(MediaService.ARG_COVER_URL, coverUrl)
            putStringArrayList(MediaService.ARG_SEGMENTS, ArrayList(segments))
            putInt(MediaService.ARG_VOICE_ID, voiceId)
            putFloat(MediaService.ARG_SPEED, _playbackState.value.playbackSpeed)
          }
        controller
          .sendCustomCommand(SessionCommand(MediaService.CMD_PLAY_SPEECH, Bundle.EMPTY), args)
          .await()
        updatePlaybackState()
      }
  }

  override fun setSpeechVoice(voiceId: Int) {
    currentSpeechVoiceId = voiceId
    updatePlaybackState()
    scope.launch {
      val controller = controller ?: return@launch
      val args = Bundle().apply { putInt(MediaService.ARG_VOICE_ID, voiceId) }
      controller
        .sendCustomCommand(SessionCommand(MediaService.CMD_SET_SPEECH_VOICE, Bundle.EMPTY), args)
        .await()
      updatePlaybackState()
    }
  }

  override fun pause() {
    playJob?.cancel()
    controller?.pause()
  }

  override fun stop() {
    playJob?.cancel()
    currentSpeechVoiceId = null
    stopProgressUpdate()
    controller?.stop()
    if (controller?.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS) == true) {
      controller?.clearMediaItems()
    }
    sleepTimerJob?.cancel()
    sleepTimerRemainingMillis = null
    selectedSleepTimerOption = SleepTimerOption.None
    _playbackState.value = PlaybackState.Idle
  }

  override fun resume() {
    controller?.play()
  }

  override fun seekTo(position: Long) {
    controller?.seekTo(position)
  }

  override fun setPlaybackSpeed(speed: Float) {
    controller?.setPlaybackSpeed(speed)
  }

  override fun setSleepTimer(option: SleepTimerOption) {
    sleepTimerJob?.cancel()
    sleepTimerRemainingMillis = null
    selectedSleepTimerOption =
      if (option is SleepTimerOption.Custom) SleepTimerOption.None else option

    when (option) {
      SleepTimerOption.None,
      SleepTimerOption.Custom -> Unit
      SleepTimerOption.EndOfTrack -> {
        sleepTimerRemainingMillis = -1L
      }
      is SleepTimerOption.Minutes -> {
        startSleepTimerCountdown(option.minutes * 60 * 1000L)
      }
    }
    updatePlaybackState()
  }

  override fun adjustSleepTimer(deltaMillis: Long) {
    val currentRemaining = sleepTimerRemainingMillis ?: return
    if (currentRemaining <= 0L) return

    val updatedRemaining = currentRemaining + deltaMillis
    if (updatedRemaining <= 0L) {
      setSleepTimer(SleepTimerOption.None)
      return
    }

    selectedSleepTimerOption = SleepTimerOption.Custom
    startSleepTimerCountdown(updatedRemaining)
    updatePlaybackState()
  }

  private fun startSleepTimerCountdown(durationMillis: Long) {
    sleepTimerJob?.cancel()
    sleepTimerRemainingMillis = durationMillis
    sleepTimerJob =
      scope.launch {
        while ((sleepTimerRemainingMillis ?: 0L) > 0L) {
          delay(1000)
          sleepTimerRemainingMillis = ((sleepTimerRemainingMillis ?: 0L) - 1000L).coerceAtLeast(0L)
          updatePlaybackState()
        }
        pause()
        setSleepTimer(SleepTimerOption.None)
      }
  }

  private fun updatePlaybackState() {
    val player = controller ?: return
    val extras = player.currentMediaItem?.mediaMetadata?.extras ?: player.mediaMetadata.extras
    val isSpeech = extras?.getBoolean(AndroidSpeechMediaPlayer.EXTRA_IS_SPEECH, false) == true
    val speechVoiceId =
      if (isSpeech) {
        currentSpeechVoiceId
          ?: extras
            .takeIf { it.containsKey(AndroidSpeechMediaPlayer.EXTRA_SPEECH_VOICE_ID) }
            ?.getInt(AndroidSpeechMediaPlayer.EXTRA_SPEECH_VOICE_ID)
      } else {
        null
      }
    val speechSegmentIndex =
      if (isSpeech && extras.containsKey(AndroidSpeechMediaPlayer.EXTRA_SPEECH_SEGMENT_INDEX)) {
        extras.getInt(AndroidSpeechMediaPlayer.EXTRA_SPEECH_SEGMENT_INDEX)
      } else {
        null
      }
    val speechSegmentPositionMs =
      if (isSpeech) {
        extras.getLong(AndroidSpeechMediaPlayer.EXTRA_SPEECH_SEGMENT_POSITION_MS, 0L)
      } else {
        0L
      }
    val speechSegmentDurationMs =
      if (isSpeech) {
        extras.getLong(AndroidSpeechMediaPlayer.EXTRA_SPEECH_SEGMENT_DURATION_MS, 0L)
      } else {
        0L
      }
    val speechSegmentSpeechStartMs =
      if (isSpeech) {
        extras.getLong(AndroidSpeechMediaPlayer.EXTRA_SPEECH_SEGMENT_SPEECH_START_MS, 0L)
      } else {
        0L
      }
    val speechSegmentSpeechEndMs =
      if (isSpeech) {
        extras.getLong(AndroidSpeechMediaPlayer.EXTRA_SPEECH_SEGMENT_SPEECH_END_MS, 0L)
      } else {
        0L
      }
    _playbackState.update {
      it.copy(
        isPlaying = player.isPlaying,
        currentPosition = player.currentPosition,
        duration = player.duration.coerceAtLeast(0),
        playingUrl =
          if (isSpeech) {
            null
          } else {
            extras?.getString(EXTRA_ORIGINAL_AUDIO_URL)
              ?: player.mediaMetadata.extras?.getString(EXTRA_ORIGINAL_AUDIO_URL)
              ?: player.currentMediaItem?.localConfiguration?.uri?.toString()
          },
        playingPostId = player.currentMediaItem?.mediaId,
        title = player.mediaMetadata.title?.toString(),
        artist = player.mediaMetadata.artist?.toString(),
        coverUrl = player.mediaMetadata.artworkUri?.toString(),
        buffering = player.playbackState == Player.STATE_BUFFERING,
        playbackSpeed = player.playbackParameters.speed,
        sleepTimerRemaining = sleepTimerRemainingMillis,
        selectedSleepTimerOption = selectedSleepTimerOption,
        isSpeech = isSpeech,
        speechVoiceId = speechVoiceId,
        speechSegmentIndex = speechSegmentIndex,
        speechSegmentPositionMs = speechSegmentPositionMs,
        speechSegmentDurationMs = speechSegmentDurationMs,
        speechSegmentSpeechStartMs = speechSegmentSpeechStartMs,
        speechSegmentSpeechEndMs = speechSegmentSpeechEndMs,
      )
    }
  }

  private fun startProgressUpdate() {
    progressJob?.cancel()
    progressJob =
      scope.launch {
        while (true) {
          updatePlaybackState()
          delay(1000)
        }
      }
  }

  private fun stopProgressUpdate() {
    progressJob?.cancel()
    progressJob = null
  }
}
