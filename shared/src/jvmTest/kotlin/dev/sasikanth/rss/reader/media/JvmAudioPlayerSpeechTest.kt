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

import dev.sasikanth.rss.reader.media.tts.SpeechSynthesizer
import dev.sasikanth.rss.reader.media.tts.SynthesizedSpeech
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

class JvmAudioPlayerSpeechTest {

  private val dispatchers =
    object : DispatchersProvider {
      override val main: CoroutineDispatcher = Dispatchers.Default
      override val io: CoroutineDispatcher = Dispatchers.IO
      override val default: CoroutineDispatcher = Dispatchers.Default
      override val databaseRead: CoroutineDispatcher = Dispatchers.IO
      override val databaseWrite: CoroutineDispatcher = Dispatchers.IO
    }

  private fun fakePcm(sampleRate: Int, durationMs: Long): SynthesizedSpeech {
    val sampleCount = ((sampleRate * durationMs) / 1000L).toInt()
    return SynthesizedSpeech(ByteArray(sampleCount * 2) { 1 }, sampleRate)
  }

  @Test
  fun streamsSpeechSegmentsAndResetsToIdleOnCompletion() {
    val output = FakeAudioOutput()
    val synthesized = CopyOnWriteArrayList<String>()
    val synthesizer = SpeechSynthesizer { text, _, _, _ ->
      synthesized += text
      fakePcm(sampleRate = 8000, durationMs = 200L)
    }
    val httpClient = HttpClient(OkHttp)
    try {
      val player =
        JvmAudioPlayer(
          dispatchersProvider = dispatchers,
          httpClient = httpClient,
          audioOutputFactory = { sampleRate, channels, bits ->
            assertEquals(8000, sampleRate)
            assertEquals(1, channels)
            assertEquals(16, bits)
            output
          },
          speechSynthesizer = synthesizer,
          isSpeechModelReady = { true },
        )

      assertTrue(player.isSpeechAvailable)
      player.playSpeech(
        postId = "article-1",
        title = "Title",
        artist = "Feed",
        coverUrl = null,
        segments = listOf("First sentence.", "Second sentence."),
        voiceId = 2,
      )

      assertTrue(output.drainedLatch.await(5, TimeUnit.SECONDS))
      awaitCondition { player.playbackState.value == PlaybackState.Idle }
      assertEquals(listOf("First sentence.", "Second sentence."), synthesized)
      assertTrue(output.closed.get())
    } finally {
      httpClient.close()
    }
  }

  @Test
  fun supportsPauseResumeVoiceChangeAndSpeedChange() {
    val output = FakeAudioOutput(paceWrites = true)
    val seenVoices = CopyOnWriteArrayList<Int>()
    val seenSpeeds = CopyOnWriteArrayList<Float>()
    val synthesizer = SpeechSynthesizer { _, voiceId, speed, _ ->
      seenVoices += voiceId
      seenSpeeds += speed
      fakePcm(sampleRate = 8000, durationMs = 2_000L)
    }
    val httpClient = HttpClient(OkHttp)
    try {
      val player =
        JvmAudioPlayer(
          dispatchersProvider = dispatchers,
          httpClient = httpClient,
          audioOutputFactory = { _, _, _ -> output },
          speechSynthesizer = synthesizer,
          isSpeechModelReady = { true },
        )

      player.playSpeech(
        postId = "article-2",
        title = "Title",
        artist = "Feed",
        coverUrl = null,
        segments = listOf("One.", "Two.", "Three."),
        voiceId = 0,
      )
      awaitCondition { player.playbackState.value.isPlaying }
      assertTrue(player.playbackState.value.isSpeech)
      assertEquals(0, player.playbackState.value.speechVoiceId)
      assertEquals(0, player.playbackState.value.speechSegmentIndex)

      player.pause()
      awaitCondition { !player.playbackState.value.isPlaying }

      val estimatedSegmentDurationMs = player.playbackState.value.duration / 3L
      player.seekTo(estimatedSegmentDurationMs + 100L)
      awaitCondition { player.playbackState.value.speechSegmentIndex == 1 }

      player.setSpeechVoice(5)
      assertEquals(5, player.playbackState.value.speechVoiceId)
      player.setPlaybackSpeed(1.5f)
      assertEquals(1.5f, player.playbackState.value.playbackSpeed)

      player.resume()
      awaitCondition { seenVoices.contains(5) }
      assertTrue(
        seenSpeeds.all { it == 1.0f },
        "Expected synthesis always at 1.0f, got $seenSpeeds",
      )

      player.stop()
      awaitCondition { player.playbackState.value == PlaybackState.Idle }
      assertFalse(player.playbackState.value.isSpeech)
      assertEquals(null, player.playbackState.value.speechSegmentIndex)
    } finally {
      httpClient.close()
    }
  }

  @Test
  fun normalizesSpokenTextBeforeSynthesis() {
    val output = FakeAudioOutput()
    val synthesized = CopyOnWriteArrayList<String>()
    val synthesizer = SpeechSynthesizer { text, _, speed, _ ->
      assertEquals(1.0f, speed)
      synthesized += text
      fakePcm(sampleRate = 8000, durationMs = 200L)
    }
    val httpClient = HttpClient(OkHttp)
    try {
      val player =
        JvmAudioPlayer(
          dispatchersProvider = dispatchers,
          httpClient = httpClient,
          audioOutputFactory = { _, _, _ -> output },
          speechSynthesizer = synthesizer,
          isSpeechModelReady = { true },
        )

      player.playSpeech(
        postId = "article-norm",
        title = "Title",
        artist = "Feed",
        coverUrl = null,
        segments = listOf("Released on Dec 20, 2026 for $12.50."),
        voiceId = 0,
      )

      assertTrue(output.drainedLatch.await(5, TimeUnit.SECONDS))
      awaitCondition { player.playbackState.value == PlaybackState.Idle }
      assertEquals(
        listOf(
          "Released on December twentieth, twenty twenty-six for twelve dollars and fifty cents."
        ),
        synthesized,
      )
    } finally {
      httpClient.close()
    }
  }

  @Test
  fun stopsSpeechWhenModelDeleteHookRuns() {
    var deleteHook: (() -> Unit)? = null
    val output = FakeAudioOutput(paceWrites = true)
    val synthesizer = SpeechSynthesizer { _, _, _, _ ->
      fakePcm(sampleRate = 8000, durationMs = 5_000L)
    }
    val httpClient = HttpClient(OkHttp)
    try {
      val player =
        JvmAudioPlayer(
          dispatchersProvider = dispatchers,
          httpClient = httpClient,
          audioOutputFactory = { _, _, _ -> output },
          speechSynthesizer = synthesizer,
          isSpeechModelReady = { true },
          registerBeforeDeleteHook = { hook -> deleteHook = hook },
        )

      player.playSpeech(
        postId = "article-3",
        title = "Title",
        artist = "Feed",
        coverUrl = null,
        segments = listOf("Long sentence to keep playing while deleted."),
        voiceId = 0,
      )
      awaitCondition { player.playbackState.value.isPlaying }

      deleteHook?.invoke()
      awaitCondition { player.playbackState.value == PlaybackState.Idle }
    } finally {
      httpClient.close()
    }
  }

  private fun awaitCondition(timeoutMs: Long = 5_000L, predicate: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      if (predicate()) return
      Thread.sleep(15L)
    }
    assertTrue(predicate(), "Condition was not met within ${timeoutMs}ms")
  }

  private class FakeAudioOutput(private val paceWrites: Boolean = false) : AudioOutput {
    override val bufferSizeBytes: Int = 4096
    val drainedLatch = CountDownLatch(1)
    val closed = AtomicBoolean(false)
    val bytesWritten = AtomicLong(0L)
    val flushCount = AtomicInteger(0)

    override fun start() = Unit

    override fun pause() = Unit

    override fun flush() {
      flushCount.incrementAndGet()
    }

    override fun drain() {
      drainedLatch.countDown()
    }

    override fun availableBytes(): Int = bufferSizeBytes

    override fun write(data: ByteArray, offset: Int, length: Int) {
      bytesWritten.addAndGet(length.toLong())
      if (paceWrites) {
        try {
          Thread.sleep(25L)
        } catch (_: InterruptedException) {
          Thread.currentThread().interrupt()
        }
      }
    }

    override fun close() {
      closed.set(true)
    }
  }
}
