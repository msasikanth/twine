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

import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.SleepTimerOption
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SleepTimerControlTest {

  @Test
  fun inactiveStateReportsNotActiveAndEmptyUiState() {
    val state = PlaybackState.Idle.copy(playingPostId = "post-1")

    assertFalse(state.isSleepTimerActive("post-1"))
    assertEquals(SleepTimerUiState(), state.toSleepTimerUiState("post-1"))
  }

  @Test
  fun differentPlayingPostIdReportsInactive() {
    val state =
      PlaybackState.Idle.copy(
        playingPostId = "post-1",
        selectedSleepTimerOption = SleepTimerOption.Minutes(15),
        sleepTimerRemaining = 15 * 60 * 1000L,
      )

    assertFalse(state.isSleepTimerActive("post-2"))
    assertEquals(SleepTimerUiState(), state.toSleepTimerUiState("post-2"))
  }

  @Test
  fun minutesOptionProducesAdjustableCountdownState() {
    val remaining = 12 * 60 * 1000L + 30_000L
    val state =
      PlaybackState.Idle.copy(
        playingPostId = "post-1",
        selectedSleepTimerOption = SleepTimerOption.Minutes(15),
        sleepTimerRemaining = remaining,
      )

    assertTrue(state.isSleepTimerActive("post-1"))
    val uiState = state.toSleepTimerUiState("post-1")
    assertEquals(SleepTimerOption.Minutes(15), uiState.selectedOption)
    assertEquals(remaining, uiState.remainingMillis)
    assertTrue(uiState.isActive)
    assertTrue(uiState.canAdjustDuration)
  }

  @Test
  fun customOptionProducesAdjustableCountdownState() {
    val remaining = 20 * 60 * 1000L
    val state =
      PlaybackState.Idle.copy(
        playingPostId = "post-1",
        selectedSleepTimerOption = SleepTimerOption.Custom,
        sleepTimerRemaining = remaining,
      )

    assertTrue(state.isSleepTimerActive("post-1"))
    val uiState = state.toSleepTimerUiState("post-1")
    assertEquals(SleepTimerOption.Custom, uiState.selectedOption)
    assertEquals(remaining, uiState.remainingMillis)
    assertTrue(uiState.isActive)
    assertTrue(uiState.canAdjustDuration)
  }

  @Test
  fun expiredOrNullRemainingResetsMinutesAndCustomToEmpty() {
    val expiredMinutes =
      PlaybackState.Idle.copy(
        playingPostId = "post-1",
        selectedSleepTimerOption = SleepTimerOption.Minutes(15),
        sleepTimerRemaining = 0L,
      )
    val nullCustom =
      PlaybackState.Idle.copy(
        playingPostId = "post-1",
        selectedSleepTimerOption = SleepTimerOption.Custom,
        sleepTimerRemaining = null,
      )

    assertEquals(SleepTimerUiState(), expiredMinutes.toSleepTimerUiState("post-1"))
    assertEquals(SleepTimerUiState(), nullCustom.toSleepTimerUiState("post-1"))
  }

  @Test
  fun endOfTrackScalesByPlaybackSpeedAndQuantizesToWholeSeconds() {
    val state =
      PlaybackState.Idle.copy(
        playingPostId = "post-1",
        duration = 120_000L,
        currentPosition = 30_000L,
        playbackSpeed = 1.5f,
        selectedSleepTimerOption = SleepTimerOption.EndOfTrack,
        sleepTimerRemaining = -1L,
      )

    assertTrue(state.isSleepTimerActive("post-1"))
    val uiState = state.toSleepTimerUiState("post-1")
    assertEquals(SleepTimerOption.EndOfTrack, uiState.selectedOption)
    assertEquals(60_000L, uiState.remainingMillis)
    assertFalse(uiState.canAdjustDuration)

    val fractional = state.copy(duration = 10_750L, currentPosition = 0L, playbackSpeed = 1.0f)
    assertEquals(10_000L, fractional.toSleepTimerUiState("post-1").remainingMillis)
  }

  @Test
  fun endOfTrackWithUnknownOrElapsedDurationReturnsNullRemaining() {
    val unknownDuration =
      PlaybackState.Idle.copy(
        playingPostId = "post-1",
        duration = 0L,
        currentPosition = 0L,
        selectedSleepTimerOption = SleepTimerOption.EndOfTrack,
        sleepTimerRemaining = -1L,
      )
    val nearlyFinished =
      PlaybackState.Idle.copy(
        playingPostId = "post-1",
        duration = 10_000L,
        currentPosition = 9_500L,
        selectedSleepTimerOption = SleepTimerOption.EndOfTrack,
        sleepTimerRemaining = -1L,
      )

    val unknownUiState = unknownDuration.toSleepTimerUiState("post-1")
    assertEquals(SleepTimerOption.EndOfTrack, unknownUiState.selectedOption)
    assertNull(unknownUiState.remainingMillis)
    assertTrue(unknownUiState.isActive)
    assertFalse(unknownUiState.canAdjustDuration)

    assertNull(nearlyFinished.toSleepTimerUiState("post-1").remainingMillis)
  }
}
