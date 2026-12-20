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

import kotlinx.coroutines.flow.StateFlow

interface AudioPlayer {
  val playbackState: StateFlow<PlaybackState>

  /** False when audio playback cannot be initialized on the current platform. */
  val isAvailable: Boolean
    get() = true

  /** Install command or URL shown to the user when [isAvailable] is false. */
  val installationHint: String?
    get() = null

  val isSpeechAvailable: Boolean
    get() = false

  fun play(
    url: String,
    title: String,
    artist: String,
    coverUrl: String?,
    postId: String? = null,
    initialPosition: Long = 0L,
  )

  fun playSpeech(
    postId: String,
    title: String,
    artist: String,
    coverUrl: String?,
    segments: List<String>,
    voiceId: Int = 0,
  ) {}

  fun setSpeechVoice(voiceId: Int) {}

  fun pause()

  fun stop()

  fun resume()

  fun seekTo(position: Long)

  fun setPlaybackSpeed(speed: Float)

  fun setSleepTimer(option: SleepTimerOption)

  fun adjustSleepTimer(deltaMillis: Long) {}
}

sealed interface SleepTimerOption {
  data object None : SleepTimerOption

  data object EndOfTrack : SleepTimerOption

  data class Minutes(val minutes: Int) : SleepTimerOption

  data object Custom : SleepTimerOption
}

data class PlaybackState(
  val isPlaying: Boolean,
  val currentPosition: Long,
  val duration: Long,
  val playingUrl: String? = null,
  val playingPostId: String? = null,
  val title: String? = null,
  val artist: String? = null,
  val coverUrl: String? = null,
  val buffering: Boolean = false,
  val playbackSpeed: Float = 1f,
  val sleepTimerRemaining: Long? = null,
  val selectedSleepTimerOption: SleepTimerOption = SleepTimerOption.None,
  val isSpeech: Boolean = false,
  val speechVoiceId: Int? = null,
  val speechSegmentIndex: Int? = null,
  val speechSegmentPositionMs: Long = 0L,
  val speechSegmentDurationMs: Long = 0L,
  val speechSegmentSpeechStartMs: Long = 0L,
  val speechSegmentSpeechEndMs: Long = 0L,
) {
  companion object {
    val Idle =
      PlaybackState(
        isPlaying = false,
        currentPosition = 0,
        duration = 0,
        playingUrl = null,
        playingPostId = null,
        title = null,
        artist = null,
        coverUrl = null,
        buffering = false,
        playbackSpeed = 1f,
        sleepTimerRemaining = null,
        selectedSleepTimerOption = SleepTimerOption.None,
      )
  }
}
