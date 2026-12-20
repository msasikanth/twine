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

import dev.sasikanth.rss.reader.data.repository.AudioSeekDuration
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import platform.AVFoundation.AVPlayerTimeControlStatusPaused
import platform.AVFoundation.AVPlayerTimeControlStatusPlaying
import platform.AVFoundation.AVPlayerTimeControlStatusWaitingToPlayAtSpecifiedRate
import platform.Foundation.NSURL

@OptIn(ExperimentalCoroutinesApi::class)
class IOSAudioPlayerTest {

  @Test
  fun pauseDuringSwapToLocalCacheSeekDoesNotResumePlaybackAndSettlesPosition() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val fakePlayer = FakePlatformAudioPlayer()
    val audioPlayer = IOSAudioPlayer(TestDispatchersProvider(dispatcher), fakePlayer)

    val remoteUrl = "https://example.invalid/episode-1.mp3"
    val localUrl = NSURL.fileURLWithPath("/tmp/episode-1-cached.mp3")

    audioPlayer.play(
      url = remoteUrl,
      title = "Episode 1",
      artist = "Podcast",
      coverUrl = null,
      postId = "post-1",
      initialPosition = 0L,
    )
    runCurrent()

    fakePlayer.timeControlStatus = AVPlayerTimeControlStatusWaitingToPlayAtSpecifiedRate
    fakePlayer.currentTimeSeconds = 30.0
    fakePlayer.events.clear()

    audioPlayer.onLocalCacheReady(remoteUrl = remoteUrl, localUrl = localUrl)

    val pauseIndex = fakePlayer.events.indexOf("pause")
    val replaceIndex = fakePlayer.events.indexOf("replaceItem")
    assertTrue(pauseIndex in 0..<replaceIndex)
    assertFalse(fakePlayer.events.any { it.startsWith("play:") })
    assertTrue(audioPlayer.playbackState.value.isPlaying)
    assertEquals(30_000L, audioPlayer.playbackState.value.currentPosition)

    audioPlayer.pause()
    assertFalse(audioPlayer.playbackState.value.isPlaying)
    assertEquals(30_000L, audioPlayer.playbackState.value.currentPosition)

    fakePlayer.events.clear()
    fakePlayer.completeLatestSeek(durationSeconds = 180.0)
    runCurrent()

    assertFalse(fakePlayer.events.any { it.startsWith("play:") })
    assertFalse(audioPlayer.playbackState.value.isPlaying)
    assertEquals(30_000L, audioPlayer.playbackState.value.currentPosition)
    assertEquals(180_000L, audioPlayer.playbackState.value.duration)

    audioPlayer.resume()
    fakePlayer.currentTimeSeconds = 42.0
    advanceTimeBy(1_000L)
    runCurrent()

    assertTrue(audioPlayer.playbackState.value.isPlaying)
    assertEquals(42_000L, audioPlayer.playbackState.value.currentPosition)

    audioPlayer.stop()
  }

  @Test
  fun speechPlaybackSupportsControlsAndMutualExclusionWithPodcast() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val fakePlayer = FakePlatformAudioPlayer()
    val fakeSpeech = FakeSpeechPlaybackController()
    val audioPlayer =
      IOSAudioPlayer(
        dispatchersProvider = TestDispatchersProvider(dispatcher),
        platformPlayer = fakePlayer,
        speechPlayerFactory = { fakeSpeech },
      )

    assertTrue(audioPlayer.isSpeechAvailable)
    audioPlayer.playSpeech(
      postId = "article-1",
      title = "Article Title",
      artist = "Feed Name",
      coverUrl = null,
      segments = listOf("First sentence.", "Second sentence."),
      voiceId = 3,
    )
    runCurrent()

    assertTrue(audioPlayer.playbackState.value.isSpeech)
    assertTrue(audioPlayer.playbackState.value.isPlaying)
    assertEquals("article-1", audioPlayer.playbackState.value.playingPostId)
    assertEquals(3, audioPlayer.playbackState.value.speechVoiceId)
    assertEquals(0, audioPlayer.playbackState.value.speechSegmentIndex)
    assertEquals(6_000L, audioPlayer.playbackState.value.speechSegmentDurationMs)
    assertEquals(100L, audioPlayer.playbackState.value.speechSegmentSpeechStartMs)
    assertEquals(5_900L, audioPlayer.playbackState.value.speechSegmentSpeechEndMs)

    audioPlayer.setSpeechVoice(7)
    assertEquals(7, fakeSpeech.voiceId)
    assertEquals(7, audioPlayer.playbackState.value.speechVoiceId)

    audioPlayer.pause()
    assertFalse(audioPlayer.playbackState.value.isPlaying)

    audioPlayer.resume()
    assertTrue(audioPlayer.playbackState.value.isPlaying)

    audioPlayer.seekTo(7_000L)
    assertEquals(7_000L, audioPlayer.playbackState.value.currentPosition)
    assertEquals(1, audioPlayer.playbackState.value.speechSegmentIndex)
    assertEquals(1_000L, audioPlayer.playbackState.value.speechSegmentPositionMs)

    audioPlayer.play(
      url = "https://example.invalid/podcast.mp3",
      title = "Podcast",
      artist = "Show",
      coverUrl = null,
      postId = "pod-1",
    )
    runCurrent()

    assertTrue(fakeSpeech.stopCount >= 1)
    assertFalse(audioPlayer.playbackState.value.isSpeech)
    assertEquals(null, audioPlayer.playbackState.value.speechSegmentIndex)
    assertEquals(0L, audioPlayer.playbackState.value.speechSegmentPositionMs)
    assertEquals(0L, audioPlayer.playbackState.value.speechSegmentDurationMs)
    assertEquals(0L, audioPlayer.playbackState.value.speechSegmentSpeechStartMs)
    assertEquals(0L, audioPlayer.playbackState.value.speechSegmentSpeechEndMs)
    assertEquals("pod-1", audioPlayer.playbackState.value.playingPostId)

    audioPlayer.stop()
  }

  @Test
  fun prefersLocalDownloadedFilePathAndPreservesRemotePlayingUrl() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val fakePlayer = FakePlatformAudioPlayer()
    val remoteUrl = "https://example.invalid/downloaded-episode.mp3"
    val localPath = "/tmp/downloaded-episode.mp3"
    val audioPlayer =
      IOSAudioPlayer(
        dispatchersProvider = TestDispatchersProvider(dispatcher),
        platformPlayer = fakePlayer,
        resolveLocalAudioFilePath = { postId, url ->
          if (postId == "post-dl" && url == remoteUrl) localPath else null
        },
      )

    audioPlayer.play(
      url = remoteUrl,
      title = "Downloaded Episode",
      artist = "Podcast",
      coverUrl = null,
      postId = "post-dl",
      initialPosition = 0L,
    )
    runCurrent()

    assertEquals(NSURL.fileURLWithPath(localPath), fakePlayer.lastReplacedUrl)
    assertEquals(remoteUrl, audioPlayer.playbackState.value.playingUrl)

    audioPlayer.stop()
  }

  @Test
  fun swapToLocalCacheSeekStartsPlaybackAfterCompletionWhenNotPaused() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val fakePlayer = FakePlatformAudioPlayer()
    val audioPlayer = IOSAudioPlayer(TestDispatchersProvider(dispatcher), fakePlayer)

    val remoteUrl = "https://example.invalid/episode-2.mp3"
    val localUrl = NSURL.fileURLWithPath("/tmp/episode-2-cached.mp3")

    audioPlayer.play(
      url = remoteUrl,
      title = "Episode 2",
      artist = "Podcast",
      coverUrl = null,
      postId = "post-2",
      initialPosition = 0L,
    )
    runCurrent()

    fakePlayer.timeControlStatus = AVPlayerTimeControlStatusWaitingToPlayAtSpecifiedRate
    fakePlayer.currentTimeSeconds = 15.0
    fakePlayer.events.clear()

    audioPlayer.onLocalCacheReady(remoteUrl = remoteUrl, localUrl = localUrl)
    assertFalse(fakePlayer.events.any { it.startsWith("play:") })

    fakePlayer.completeLatestSeek(durationSeconds = 90.0)
    runCurrent()

    assertTrue(fakePlayer.events.contains("play:1.0"))
    assertTrue(audioPlayer.playbackState.value.isPlaying)
    assertEquals(15_000L, audioPlayer.playbackState.value.currentPosition)
    assertEquals(90_000L, audioPlayer.playbackState.value.duration)

    audioPlayer.stop()
  }

  @Test
  fun seekDuringSwapToLocalCacheSeekPreservesAutoPlayAtNewPosition() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val fakePlayer = FakePlatformAudioPlayer()
    val audioPlayer = IOSAudioPlayer(TestDispatchersProvider(dispatcher), fakePlayer)

    val remoteUrl = "https://example.invalid/episode-3.mp3"
    val localUrl = NSURL.fileURLWithPath("/tmp/episode-3-cached.mp3")

    audioPlayer.play(
      url = remoteUrl,
      title = "Episode 3",
      artist = "Podcast",
      coverUrl = null,
      postId = "post-3",
      initialPosition = 0L,
    )
    runCurrent()

    fakePlayer.timeControlStatus = AVPlayerTimeControlStatusWaitingToPlayAtSpecifiedRate
    fakePlayer.currentTimeSeconds = 20.0
    fakePlayer.events.clear()

    audioPlayer.onLocalCacheReady(remoteUrl = remoteUrl, localUrl = localUrl)
    val supersededSeek = fakePlayer.pendingSeeks.single()

    audioPlayer.seekTo(45_000L)
    supersededSeek.onComplete()
    runCurrent()

    assertFalse(fakePlayer.events.any { it.startsWith("play:") })
    assertEquals(45_000L, audioPlayer.playbackState.value.currentPosition)

    fakePlayer.completeLatestSeek(durationSeconds = 120.0)
    runCurrent()

    assertTrue(fakePlayer.events.contains("play:1.0"))
    assertTrue(audioPlayer.playbackState.value.isPlaying)
    assertEquals(45_000L, audioPlayer.playbackState.value.currentPosition)

    audioPlayer.stop()
  }

  @Test
  fun remoteSkipCommandsSyncWithConfiguredSeekDurations() = runTest {
    val dispatcher = StandardTestDispatcher(testScheduler)
    val fakePlayer = FakePlatformAudioPlayer()
    val forwardFlow = MutableStateFlow(AudioSeekDuration.Fifteen)
    val backwardFlow = MutableStateFlow(AudioSeekDuration.Five)
    val audioPlayer =
      IOSAudioPlayer(
        dispatchersProvider = TestDispatchersProvider(dispatcher),
        platformPlayer = fakePlayer,
        seekForwardDuration = forwardFlow,
        seekBackwardDuration = backwardFlow,
      )
    runCurrent()

    assertEquals(5.0, fakePlayer.backwardSkipIntervalSeconds)
    assertEquals(15.0, fakePlayer.forwardSkipIntervalSeconds)

    audioPlayer.play(
      url = "https://example.invalid/episode-skip.mp3",
      title = "Episode Skip",
      artist = "Podcast",
      coverUrl = null,
      postId = "post-skip",
      initialPosition = 0L,
    )
    runCurrent()

    fakePlayer.currentItemDurationSeconds = 120.0
    fakePlayer.currentTimeSeconds = 40.0
    advanceTimeBy(1_000L)
    runCurrent()

    fakePlayer.triggerSkipForward()
    assertEquals(55_000L, audioPlayer.playbackState.value.currentPosition)
    fakePlayer.completeLatestSeek(durationSeconds = 120.0)
    runCurrent()

    fakePlayer.triggerSkipBackward()
    assertEquals(50_000L, audioPlayer.playbackState.value.currentPosition)
    fakePlayer.completeLatestSeek(durationSeconds = 120.0)
    runCurrent()

    forwardFlow.value = AudioSeekDuration.Twenty
    backwardFlow.value = AudioSeekDuration.Ten
    runCurrent()

    assertEquals(10.0, fakePlayer.backwardSkipIntervalSeconds)
    assertEquals(20.0, fakePlayer.forwardSkipIntervalSeconds)

    audioPlayer.stop()
  }
}

private class TestDispatchersProvider(dispatcher: CoroutineDispatcher) : DispatchersProvider {
  override val main: CoroutineDispatcher = dispatcher
  override val io: CoroutineDispatcher = dispatcher
  override val default: CoroutineDispatcher = dispatcher
  override val databaseRead: CoroutineDispatcher = dispatcher
  override val databaseWrite: CoroutineDispatcher = dispatcher
}

private class FakePlatformAudioPlayer : PlatformAudioPlayer {
  data class PendingSeek(
    val positionMillis: Long,
    val zeroTolerance: Boolean,
    val onComplete: () -> Unit,
  )

  val events = mutableListOf<String>()
  val pendingSeeks = mutableListOf<PendingSeek>()

  override var hasCurrentItem: Boolean = false
  override var isCurrentItemFailed: Boolean = false
  override var timeControlStatus: Long = AVPlayerTimeControlStatusPaused
  override var currentItemDurationSeconds: Double = 0.0
  override var currentTimeSeconds: Double = 0.0

  private var nowPlayingInfo: Map<Any?, Any?>? = null
  private var onSkipForwardHandler: ((Double) -> Unit)? = null
  private var onSkipBackwardHandler: ((Double) -> Unit)? = null
  var backwardSkipIntervalSeconds: Double = 0.0
    private set

  var forwardSkipIntervalSeconds: Double = 0.0
    private set

  var lastReplacedUrl: NSURL? = null
    private set

  fun triggerSkipForward(intervalSeconds: Double = forwardSkipIntervalSeconds) {
    onSkipForwardHandler?.invoke(intervalSeconds)
  }

  fun triggerSkipBackward(intervalSeconds: Double = backwardSkipIntervalSeconds) {
    onSkipBackwardHandler?.invoke(intervalSeconds)
  }

  override fun activatePlaybackSession() {
    events.add("activateSession")
  }

  override fun replaceCurrentItemWithUrl(url: NSURL?) {
    events.add("replaceItem")
    lastReplacedUrl = url
    hasCurrentItem = url != null
    currentTimeSeconds = 0.0
    currentItemDurationSeconds = 0.0
    if (url == null) {
      timeControlStatus = AVPlayerTimeControlStatusPaused
    }
  }

  override fun pause() {
    events.add("pause")
    timeControlStatus = AVPlayerTimeControlStatusPaused
  }

  override fun playImmediatelyAtRate(rate: Float) {
    events.add("play:$rate")
    timeControlStatus = AVPlayerTimeControlStatusPlaying
  }

  override fun seekTo(positionMillis: Long, zeroTolerance: Boolean, onComplete: () -> Unit) {
    events.add("seek:$positionMillis:$zeroTolerance")
    pendingSeeks.add(PendingSeek(positionMillis, zeroTolerance, onComplete))
  }

  fun completeLatestSeek(durationSeconds: Double) {
    val seek = pendingSeeks.removeAt(pendingSeeks.lastIndex)
    currentTimeSeconds = seek.positionMillis.toDouble() / 1000.0
    currentItemDurationSeconds = durationSeconds
    seek.onComplete()
  }

  override fun observePlaybackEnd(
    onNotification: (finishedItemMatchesCurrent: () -> Boolean) -> Unit
  ) = Unit

  override fun setupRemoteCommands(
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onSeekToMillis: (Long) -> Unit,
    onSkipForward: (Double) -> Unit,
    onSkipBackward: (Double) -> Unit,
  ) {
    onSkipForwardHandler = onSkipForward
    onSkipBackwardHandler = onSkipBackward
  }

  override fun updateSkipIntervals(backwardSeconds: Double, forwardSeconds: Double) {
    backwardSkipIntervalSeconds = backwardSeconds
    forwardSkipIntervalSeconds = forwardSeconds
  }

  override fun getNowPlayingInfo(): Map<Any?, Any?>? = nowPlayingInfo

  override fun setNowPlayingInfo(info: Map<Any?, Any?>?) {
    nowPlayingInfo = info
  }
}

private class FakeSpeechPlaybackController : SpeechPlaybackController {
  override var isPlaying: Boolean = false
  override var isBuffering: Boolean = false
  override var currentPositionMs: Long = 0L
  override var durationMs: Long = 12_000L
  override var speed: Float = 1.0f
  override var voiceId: Int = 0
  override var currentSegmentIndex: Int = 0
  override var currentSegmentPositionMs: Long = 0L
  override var currentSegmentDurationMs: Long = 0L
  override var currentSegmentSpeechStartMs: Long = 0L
  override var currentSegmentSpeechEndMs: Long = 0L
  private var segmentCount: Int = 0
  var stopCount: Int = 0
  var onFinishedCallback: (() -> Unit)? = null
  var onStateChangedCallback: (() -> Unit)? = null

  override fun start(
    segments: List<String>,
    voiceId: Int,
    speed: Float,
    onStateChanged: () -> Unit,
    onFinished: () -> Unit,
  ) {
    this.voiceId = voiceId
    this.speed = speed
    this.currentSegmentIndex = 0
    this.segmentCount = segments.size
    val perSegment = if (segments.isNotEmpty()) durationMs / segments.size else 0L
    this.currentSegmentPositionMs = 0L
    this.currentSegmentDurationMs = perSegment
    this.currentSegmentSpeechStartMs = 100L.coerceAtMost(perSegment)
    this.currentSegmentSpeechEndMs =
      (perSegment - 100L).coerceAtLeast(this.currentSegmentSpeechStartMs)
    this.isPlaying = true
    this.isBuffering = false
    this.currentPositionMs = 0L
    this.onStateChangedCallback = onStateChanged
    this.onFinishedCallback = onFinished
    onStateChanged()
  }

  override fun pause() {
    isPlaying = false
    onStateChangedCallback?.invoke()
  }

  override fun resume() {
    isPlaying = true
    onStateChangedCallback?.invoke()
  }

  override fun seekTo(positionMs: Long) {
    currentPositionMs = positionMs
    if (segmentCount > 0 && durationMs > 0L) {
      val perSegment = durationMs / segmentCount
      currentSegmentIndex =
        if (perSegment > 0L) (positionMs / perSegment).toInt().coerceIn(0, segmentCount - 1) else 0
      currentSegmentPositionMs =
        if (perSegment > 0L) positionMs - (currentSegmentIndex * perSegment) else 0L
    }
    onStateChangedCallback?.invoke()
  }

  override fun setSpeed(speed: Float) {
    this.speed = speed
  }

  override fun setVoice(voiceId: Int) {
    this.voiceId = voiceId
  }

  override fun stop() {
    stopCount++
    isPlaying = false
    isBuffering = false
    currentPositionMs = 0L
    currentSegmentIndex = 0
    currentSegmentPositionMs = 0L
    currentSegmentDurationMs = 0L
    currentSegmentSpeechStartMs = 0L
    currentSegmentSpeechEndMs = 0L
  }
}
