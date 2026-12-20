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

import dev.sasikanth.rss.reader.data.repository.AudioMarkAsReadThreshold
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

class AudioProgressObserverTest {

  @Test
  fun periodicallySavesProgressEveryTenSecondsWhilePlaying() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val scope = CoroutineScope(SupervisorJob() + dispatcher)
    val fakePlayer = FakeAudioPlayer()
    val saved = mutableListOf<SavedProgress>()
    val observer =
      AudioProgressObserver(
        audioPlayer = fakePlayer,
        saveAudioProgress = { postId, progress, duration ->
          saved += SavedProgress(postId, progress, duration)
        },
        scope = scope,
      )

    observer.observe()
    runCurrent()
    assertTrue(saved.isEmpty())

    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 5_000L,
        duration = 60_000L,
        playingPostId = "post-1",
      )
    )
    runCurrent()
    assertTrue(saved.isEmpty())

    advanceTimeBy(9_999L)
    runCurrent()
    assertTrue(saved.isEmpty())

    advanceTimeBy(1L)
    runCurrent()
    assertEquals(listOf(SavedProgress("post-1", 5_000L, 60_000L)), saved)

    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 15_000L,
        duration = 60_000L,
        playingPostId = "post-1",
      )
    )
    advanceTimeBy(10_000L)
    runCurrent()
    assertEquals(
      listOf(SavedProgress("post-1", 5_000L, 60_000L), SavedProgress("post-1", 15_000L, 60_000L)),
      saved,
    )

    scope.cancel()
  }

  @Test
  fun immediatelySavesOnPauseAndStopsPeriodicSaves() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val scope = CoroutineScope(SupervisorJob() + dispatcher)
    val fakePlayer = FakeAudioPlayer()
    val saved = mutableListOf<SavedProgress>()
    val observer =
      AudioProgressObserver(
        audioPlayer = fakePlayer,
        saveAudioProgress = { postId, progress, duration ->
          saved += SavedProgress(postId, progress, duration)
        },
        scope = scope,
      )

    observer.observe()
    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 12_000L,
        duration = 90_000L,
        playingPostId = "post-1",
      )
    )
    runCurrent()

    fakePlayer.emit(
      PlaybackState(
        isPlaying = false,
        currentPosition = 14_000L,
        duration = 90_000L,
        playingPostId = "post-1",
      )
    )
    runCurrent()
    assertEquals(listOf(SavedProgress("post-1", 14_000L, 90_000L)), saved)

    advanceTimeBy(30_000L)
    runCurrent()
    assertEquals(1, saved.size)

    scope.cancel()
  }

  @Test
  fun immediatelySavesPreviousTrackFinalPositionOnStopWithoutDuplicating() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val scope = CoroutineScope(SupervisorJob() + dispatcher)
    val fakePlayer = FakeAudioPlayer()
    val saved = mutableListOf<SavedProgress>()
    val observer =
      AudioProgressObserver(
        audioPlayer = fakePlayer,
        saveAudioProgress = { postId, progress, duration ->
          saved += SavedProgress(postId, progress, duration)
        },
        scope = scope,
      )

    observer.observe()
    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 42_000L,
        duration = 120_000L,
        playingPostId = "post-1",
      )
    )
    runCurrent()

    fakePlayer.emit(PlaybackState.Idle)
    runCurrent()
    assertEquals(listOf(SavedProgress("post-1", 42_000L, 120_000L)), saved)

    scope.cancel()
  }

  @Test
  fun immediatelySavesPreviousPostWhenSwitchingToAnotherPost() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val scope = CoroutineScope(SupervisorJob() + dispatcher)
    val fakePlayer = FakeAudioPlayer()
    val saved = mutableListOf<SavedProgress>()
    val observer =
      AudioProgressObserver(
        audioPlayer = fakePlayer,
        saveAudioProgress = { postId, progress, duration ->
          saved += SavedProgress(postId, progress, duration)
        },
        scope = scope,
      )

    observer.observe()
    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 25_000L,
        duration = 100_000L,
        playingPostId = "post-1",
      )
    )
    runCurrent()

    advanceTimeBy(9_000L)
    runCurrent()
    assertTrue(saved.isEmpty())

    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 3_000L,
        duration = 80_000L,
        playingPostId = "post-2",
      )
    )
    runCurrent()
    assertEquals(listOf(SavedProgress("post-1", 25_000L, 100_000L)), saved)

    // Periodic timer must have reset for post-2 instead of firing 1s later.
    advanceTimeBy(1_000L)
    runCurrent()
    assertEquals(1, saved.size)

    advanceTimeBy(9_000L)
    runCurrent()
    assertEquals(
      listOf(SavedProgress("post-1", 25_000L, 100_000L), SavedProgress("post-2", 3_000L, 80_000L)),
      saved,
    )

    scope.cancel()
  }

  @Test
  fun skipsUnplayedZeroDurationBufferingStubAndContinuesAfterSaveError() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val scope = CoroutineScope(SupervisorJob() + dispatcher)
    val fakePlayer = FakeAudioPlayer()
    var shouldThrow = true
    val saved = mutableListOf<SavedProgress>()
    val observer =
      AudioProgressObserver(
        audioPlayer = fakePlayer,
        saveAudioProgress = { postId, progress, duration ->
          if (shouldThrow) {
            throw IllegalStateException("db busy")
          }
          saved += SavedProgress(postId, progress, duration)
        },
        scope = scope,
      )

    observer.observe()
    // Initial buffering stub with duration = 0 and isPlaying = false before playback begins.
    fakePlayer.emit(
      PlaybackState(
        isPlaying = false,
        currentPosition = 15_000L,
        duration = 0L,
        playingPostId = "post-stub",
        buffering = true,
      )
    )
    runCurrent()

    // Switch away before playback started -> should not overwrite DB with 0 duration.
    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 10_000L,
        duration = 60_000L,
        playingPostId = "post-1",
      )
    )
    runCurrent()
    assertTrue(saved.isEmpty())

    advanceTimeBy(10_000L)
    runCurrent()
    assertTrue(saved.isEmpty())

    shouldThrow = false
    fakePlayer.emit(
      PlaybackState(
        isPlaying = false,
        currentPosition = 14_000L,
        duration = 60_000L,
        playingPostId = "post-1",
      )
    )
    runCurrent()
    assertEquals(listOf(SavedProgress("post-1", 14_000L, 60_000L)), saved)

    scope.cancel()
  }

  @Test
  fun marksPostAsReadOnceWhenPlaybackReachesThreshold() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val scope = CoroutineScope(SupervisorJob() + dispatcher)
    val fakePlayer = FakeAudioPlayer()
    val markedRead = mutableListOf<String>()
    val observer =
      AudioProgressObserver(
        audioPlayer = fakePlayer,
        saveAudioProgress = { _, _, _ -> },
        scope = scope,
        audioMarkAsReadThreshold = MutableStateFlow(AudioMarkAsReadThreshold.Fifty),
        markPostAsRead = { postId -> markedRead += postId },
      )

    observer.observe()
    runCurrent()

    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 20_000L,
        duration = 100_000L,
        playingPostId = "post-1",
      )
    )
    runCurrent()
    assertTrue(markedRead.isEmpty())

    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 50_000L,
        duration = 100_000L,
        playingPostId = "post-1",
      )
    )
    runCurrent()
    assertEquals(listOf("post-1"), markedRead)

    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 75_000L,
        duration = 100_000L,
        playingPostId = "post-1",
      )
    )
    fakePlayer.emit(
      PlaybackState(
        isPlaying = false,
        currentPosition = 76_000L,
        duration = 100_000L,
        playingPostId = "post-1",
      )
    )
    runCurrent()
    assertEquals(listOf("post-1"), markedRead)

    scope.cancel()
  }

  @Test
  fun doesNotMarkZeroDurationBufferingStubAndResetsTrackingOnPostSwitch() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val scope = CoroutineScope(SupervisorJob() + dispatcher)
    val fakePlayer = FakeAudioPlayer()
    val markedRead = mutableListOf<String>()
    val observer =
      AudioProgressObserver(
        audioPlayer = fakePlayer,
        saveAudioProgress = { _, _, _ -> },
        scope = scope,
        audioMarkAsReadThreshold = MutableStateFlow(AudioMarkAsReadThreshold.Fifty),
        markPostAsRead = { postId -> markedRead += postId },
      )

    observer.observe()
    fakePlayer.emit(
      PlaybackState(
        isPlaying = false,
        currentPosition = 20_000L,
        duration = 0L,
        playingPostId = "post-stub",
        buffering = true,
      )
    )
    runCurrent()
    assertTrue(markedRead.isEmpty())

    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 60_000L,
        duration = 100_000L,
        playingPostId = "post-1",
      )
    )
    runCurrent()
    assertEquals(listOf("post-1"), markedRead)

    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 10_000L,
        duration = 100_000L,
        playingPostId = "post-2",
      )
    )
    runCurrent()
    assertEquals(listOf("post-1"), markedRead)

    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 55_000L,
        duration = 100_000L,
        playingPostId = "post-2",
      )
    )
    runCurrent()
    assertEquals(listOf("post-1", "post-2"), markedRead)

    scope.cancel()
  }

  @Test
  fun loweringThresholdMarksActivePostReadWithoutSpuriousSaveOrTimerReset() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val scope = CoroutineScope(SupervisorJob() + dispatcher)
    val fakePlayer = FakeAudioPlayer()
    val thresholdFlow = MutableStateFlow(AudioMarkAsReadThreshold.SeventyFive)
    val saved = mutableListOf<SavedProgress>()
    val markedRead = mutableListOf<String>()
    val observer =
      AudioProgressObserver(
        audioPlayer = fakePlayer,
        saveAudioProgress = { postId, progress, duration ->
          saved += SavedProgress(postId, progress, duration)
        },
        scope = scope,
        audioMarkAsReadThreshold = thresholdFlow,
        markPostAsRead = { postId -> markedRead += postId },
      )

    observer.observe()
    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 60_000L,
        duration = 100_000L,
        playingPostId = "post-1",
      )
    )
    runCurrent()
    assertTrue(markedRead.isEmpty())

    advanceTimeBy(5_000L)
    runCurrent()
    thresholdFlow.value = AudioMarkAsReadThreshold.Fifty
    runCurrent()
    assertEquals(listOf("post-1"), markedRead)
    assertTrue(saved.isEmpty())

    advanceTimeBy(5_000L)
    runCurrent()
    assertEquals(listOf(SavedProgress("post-1", 60_000L, 100_000L)), saved)

    scope.cancel()
  }

  @Test
  fun continuesObservingAndSavingAfterMarkPostAsReadError() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val scope = CoroutineScope(SupervisorJob() + dispatcher)
    val fakePlayer = FakeAudioPlayer()
    var shouldThrow = true
    val saved = mutableListOf<SavedProgress>()
    val markedRead = mutableListOf<String>()
    val observer =
      AudioProgressObserver(
        audioPlayer = fakePlayer,
        saveAudioProgress = { postId, progress, duration ->
          saved += SavedProgress(postId, progress, duration)
        },
        scope = scope,
        audioMarkAsReadThreshold = MutableStateFlow(AudioMarkAsReadThreshold.Fifty),
        markPostAsRead = { postId ->
          if (shouldThrow) {
            throw IllegalStateException("db busy")
          }
          markedRead += postId
        },
      )

    observer.observe()
    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 60_000L,
        duration = 100_000L,
        playingPostId = "post-1",
      )
    )
    runCurrent()

    shouldThrow = false
    fakePlayer.emit(
      PlaybackState(
        isPlaying = false,
        currentPosition = 65_000L,
        duration = 100_000L,
        playingPostId = "post-1",
      )
    )
    runCurrent()
    assertEquals(listOf(SavedProgress("post-1", 65_000L, 100_000L)), saved)

    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 60_000L,
        duration = 100_000L,
        playingPostId = "post-2",
      )
    )
    runCurrent()
    assertEquals(listOf("post-2"), markedRead)

    scope.cancel()
  }

  @Test
  fun autoDeletesCompletedDownloadOnSwitchWhenEnabled() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val scope = CoroutineScope(SupervisorJob() + dispatcher)
    val fakePlayer = FakeAudioPlayer()
    val deleted = mutableListOf<String>()
    val observer =
      AudioProgressObserver(
        audioPlayer = fakePlayer,
        saveAudioProgress = { _, _, _ -> },
        scope = scope,
        autoDeletePlayedDownloads = MutableStateFlow(true),
        deleteDownloadedAudio = { postId -> deleted += postId },
      )

    observer.observe()
    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 96_000L,
        duration = 100_000L,
        playingPostId = "post-ratio",
      )
    )
    runCurrent()
    assertTrue(deleted.isEmpty())

    fakePlayer.emit(PlaybackState.Idle)
    runCurrent()
    assertEquals(listOf("post-ratio"), deleted)

    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 592_000L,
        duration = 600_000L,
        playingPostId = "post-near-end",
      )
    )
    runCurrent()
    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 0L,
        duration = 120_000L,
        playingPostId = "post-next",
      )
    )
    runCurrent()
    assertEquals(listOf("post-ratio", "post-near-end"), deleted)

    scope.cancel()
  }

  @Test
  fun doesNotAutoDeleteMidEpisodeOrWhenDisabled() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val scope = CoroutineScope(SupervisorJob() + dispatcher)
    val fakePlayer = FakeAudioPlayer()
    val autoDelete = MutableStateFlow(true)
    val deleted = mutableListOf<String>()
    val observer =
      AudioProgressObserver(
        audioPlayer = fakePlayer,
        saveAudioProgress = { _, _, _ -> },
        scope = scope,
        autoDeletePlayedDownloads = autoDelete,
        deleteDownloadedAudio = { postId -> deleted += postId },
      )

    observer.observe()
    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 55_000L,
        duration = 100_000L,
        playingPostId = "post-mid",
      )
    )
    runCurrent()
    fakePlayer.emit(PlaybackState.Idle)
    runCurrent()
    assertTrue(deleted.isEmpty())

    autoDelete.value = false
    runCurrent()
    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 99_000L,
        duration = 100_000L,
        playingPostId = "post-disabled",
      )
    )
    runCurrent()
    fakePlayer.emit(PlaybackState.Idle)
    runCurrent()
    assertTrue(deleted.isEmpty())

    scope.cancel()
  }

  @Test
  fun ignoresSpeechPlaybackForProgressAndAutoDelete() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val scope = CoroutineScope(SupervisorJob() + dispatcher)
    val fakePlayer = FakeAudioPlayer()
    val saved = mutableListOf<SavedProgress>()
    val markedRead = mutableListOf<String>()
    val deleted = mutableListOf<String>()
    val observer =
      AudioProgressObserver(
        audioPlayer = fakePlayer,
        saveAudioProgress = { postId, progress, duration ->
          saved += SavedProgress(postId, progress, duration)
        },
        scope = scope,
        markPostAsRead = { postId -> markedRead += postId },
        autoDeletePlayedDownloads = MutableStateFlow(true),
        deleteDownloadedAudio = { postId -> deleted += postId },
      )

    observer.observe()
    fakePlayer.emit(
      PlaybackState(
        isPlaying = true,
        currentPosition = 99_000L,
        duration = 100_000L,
        playingPostId = "article-1",
        isSpeech = true,
        speechVoiceId = 0,
      )
    )
    runCurrent()
    advanceTimeBy(15_000L)
    runCurrent()
    fakePlayer.emit(PlaybackState.Idle)
    runCurrent()

    assertTrue(saved.isEmpty())
    assertTrue(markedRead.isEmpty())
    assertTrue(deleted.isEmpty())

    scope.cancel()
  }

  private data class SavedProgress(val postId: String, val progress: Long, val duration: Long)

  private class FakeAudioPlayer : AudioPlayer {
    private val _playbackState = MutableStateFlow(PlaybackState.Idle)
    override val playbackState: StateFlow<PlaybackState> = _playbackState

    fun emit(state: PlaybackState) {
      _playbackState.value = state
    }

    override fun play(
      url: String,
      title: String,
      artist: String,
      coverUrl: String?,
      postId: String?,
      initialPosition: Long,
    ) = Unit

    override fun pause() = Unit

    override fun stop() = Unit

    override fun resume() = Unit

    override fun seekTo(position: Long) = Unit

    override fun setPlaybackSpeed(speed: Float) = Unit

    override fun setSleepTimer(option: SleepTimerOption) = Unit
  }
}
