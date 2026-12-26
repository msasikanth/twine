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

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import dev.sasikanth.rss.reader.data.repository.AudioSeekDuration
import dev.sasikanth.rss.reader.media.SleepTimerOption

@Immutable
internal data class MediaSeekConfig(
  val forwardDuration: AudioSeekDuration = AudioSeekDuration.Default,
  val backwardDuration: AudioSeekDuration = AudioSeekDuration.Default,
)

@Immutable
internal data class MediaPlaybackActions(
  val onPlay: () -> Unit = {},
  val onPlayAt: (Long) -> Unit = {},
  val onTogglePlayback: () -> Unit = {},
  val onPause: () -> Unit = {},
  val onResume: () -> Unit = {},
  val onStop: () -> Unit = {},
  val onSeek: (Long) -> Unit = {},
  val onSeekForward: () -> Unit = {},
  val onSeekBackward: () -> Unit = {},
  val onSeekForwardDurationChange: (AudioSeekDuration) -> Unit = {},
  val onSeekBackwardDurationChange: (AudioSeekDuration) -> Unit = {},
  val onPlaybackSpeedChange: (Float) -> Unit = {},
  val onOpenSleepTimer: () -> Unit = {},
  val onOpenCurrentlyPlaying: () -> Unit = {},
  val onSleepTimerOptionSelect: (SleepTimerOption) -> Unit = {},
  val onAdjustSleepTimer: (Long) -> Unit = {},
)
