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

import com.sun.net.httpserver.HttpServer
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.io.File
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

class JvmAudioPlayerTest {

  private val dispatchers =
    object : DispatchersProvider {
      override val main: CoroutineDispatcher = Dispatchers.Default
      override val io: CoroutineDispatcher = Dispatchers.IO
      override val default: CoroutineDispatcher = Dispatchers.Default
      override val databaseRead: CoroutineDispatcher = Dispatchers.IO
      override val databaseWrite: CoroutineDispatcher = Dispatchers.IO
    }

  @Test
  fun playerIsAvailableWithoutManualInstallation() {
    val httpClient = HttpClient(OkHttp) { followRedirects = false }
    try {
      val player = JvmAudioPlayer(dispatchers, httpClient) { _, _, _ -> RecordingAudioOutput() }
      assertTrue(player.isAvailable, "Bundled FFmpeg backend should be available out of the box")
      assertNull(player.installationHint)
    } finally {
      httpClient.close()
    }
  }

  @Test
  fun filterDescriptionBuildsAtempoChainIndependentlyOfLocale() {
    val previousLocale = Locale.getDefault()
    try {
      Locale.setDefault(Locale.GERMANY)
      assertEquals(
        "aformat=sample_fmts=s16:sample_rates=44100:channel_layouts=stereo",
        JvmAudioPlayer.buildFilterDescription(1.0f),
      )
      assertEquals(
        "atempo=1.5000,aformat=sample_fmts=s16:sample_rates=44100:channel_layouts=stereo",
        JvmAudioPlayer.buildFilterDescription(1.5f),
      )
      assertEquals(
        "atempo=2.0,atempo=1.2500,aformat=sample_fmts=s16:sample_rates=44100:channel_layouts=stereo",
        JvmAudioPlayer.buildFilterDescription(2.5f),
      )
      assertEquals(
        "atempo=0.5,atempo=0.5000,aformat=sample_fmts=s16:sample_rates=44100:channel_layouts=stereo",
        JvmAudioPlayer.buildFilterDescription(0.25f),
      )
    } finally {
      Locale.setDefault(previousLocale)
    }
  }

  @Test
  fun playsAudioAndResetsToIdleOnCompletion() {
    val wavFile = createTestWavFile(durationSeconds = 1.5, frequencyHz = 440.0)
    val output = RecordingAudioOutput()
    val httpClient = HttpClient(OkHttp) { followRedirects = false }
    try {
      val player = JvmAudioPlayer(dispatchers, httpClient) { _, _, _ -> output }
      player.play(
        url = wavFile.absolutePath,
        title = "Episode 1",
        artist = "Twine Cast",
        coverUrl = null,
        postId = "post-1",
      )

      assertTrue(output.drainedLatch.await(10, TimeUnit.SECONDS), "Playback should reach EOF")
      awaitCondition(timeoutMs = 5_000) { player.playbackState.value == PlaybackState.Idle }

      val expectedBytes = (1.5 * 44100 * 4).toLong()
      val actualBytes = output.bytesWritten.get()
      assertTrue(
        actualBytes in (expectedBytes - 20_000)..(expectedBytes + 20_000),
        "Expected ~$expectedBytes PCM bytes, got $actualBytes",
      )
      assertTrue(output.hasNonZeroSamples.get(), "Decoded PCM should contain non-silent audio")
      assertTrue(output.closed.get(), "Audio output should be closed after completion")
    } finally {
      httpClient.close()
      wavFile.delete()
    }
  }

  @Test
  fun playbackSpeedScalesOutputDurationViaAtempo() {
    val wavFile = createTestWavFile(durationSeconds = 2.0, frequencyHz = 520.0)
    val output = RecordingAudioOutput()
    val httpClient = HttpClient(OkHttp) { followRedirects = false }
    try {
      val player = JvmAudioPlayer(dispatchers, httpClient) { _, _, _ -> output }
      player.setPlaybackSpeed(2.0f)
      player.play(
        url = wavFile.absolutePath,
        title = "Fast Episode",
        artist = "Twine Cast",
        coverUrl = null,
      )

      assertTrue(output.drainedLatch.await(10, TimeUnit.SECONDS), "Playback should finish at 2x")

      // 2.0s of audio at 2.0x speed should produce ~1.0s of output PCM (176,400 bytes).
      val expectedBytes = (1.0 * 44100 * 4).toLong()
      val actualBytes = output.bytesWritten.get()
      assertTrue(
        actualBytes in (expectedBytes - 25_000)..(expectedBytes + 25_000),
        "Expected ~$expectedBytes PCM bytes at 2.0x speed, got $actualBytes",
      )
    } finally {
      httpClient.close()
      wavFile.delete()
    }
  }

  @Test
  fun initialPositionStartsPlaybackMidTrack() {
    val wavFile = createTestWavFile(durationSeconds = 2.0, frequencyHz = 330.0)
    val output = RecordingAudioOutput()
    val httpClient = HttpClient(OkHttp) { followRedirects = false }
    try {
      val player = JvmAudioPlayer(dispatchers, httpClient) { _, _, _ -> output }
      player.play(
        url = wavFile.absolutePath,
        title = "Resumed Episode",
        artist = "Twine Cast",
        coverUrl = null,
        initialPosition = 1000L,
      )

      assertTrue(output.drainedLatch.await(10, TimeUnit.SECONDS), "Playback should finish")

      val expectedBytes = (1.0 * 44100 * 4).toLong()
      val actualBytes = output.bytesWritten.get()
      assertTrue(
        actualBytes in (expectedBytes - 30_000)..(expectedBytes + 30_000),
        "Expected ~$expectedBytes PCM bytes when starting at 1000ms of 2000ms, got $actualBytes",
      )
    } finally {
      httpClient.close()
      wavFile.delete()
    }
  }

  @Test
  fun pauseResumeSeekAndStopControlActiveSession() {
    val wavFile = createTestWavFile(durationSeconds = 5.0, frequencyHz = 440.0)
    val output = RecordingAudioOutput(writeDelayMs = 10L)
    val httpClient = HttpClient(OkHttp) { followRedirects = false }
    try {
      val player = JvmAudioPlayer(dispatchers, httpClient) { _, _, _ -> output }
      player.play(
        url = wavFile.absolutePath,
        title = "Long Episode",
        artist = "Twine Cast",
        coverUrl = null,
        postId = "post-long",
      )

      assertTrue(output.firstWriteLatch.await(10, TimeUnit.SECONDS), "Playback should start")
      awaitCondition(timeoutMs = 5_000) {
        val state = player.playbackState.value
        state.isPlaying && !state.buffering && state.duration >= 4900L
      }

      player.pause()
      assertFalse(player.playbackState.value.isPlaying)
      assertTrue(output.pauseCount.get() >= 1)

      player.seekTo(2500L)
      assertEquals(2500L, player.playbackState.value.currentPosition)
      assertTrue(output.flushCount.get() >= 1)

      player.resume()
      assertTrue(player.playbackState.value.isPlaying)
      assertTrue(output.startCount.get() >= 1)

      player.stop()
      assertEquals(PlaybackState.Idle, player.playbackState.value)
      awaitCondition(timeoutMs = 5_000) { output.closed.get() }
    } finally {
      httpClient.close()
      wavFile.delete()
    }
  }

  @Test
  fun streamsAudioAcrossHttpRedirects() {
    val wavFile = createTestWavFile(durationSeconds = 1.0, frequencyHz = 660.0)
    val wavBytes = wavFile.readBytes()
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    val port = server.address.port

    server.createContext("/redirect") { exchange ->
      exchange.responseHeaders.add("Location", "http://127.0.0.1:$port/episode.wav")
      exchange.sendResponseHeaders(302, -1)
      exchange.close()
    }
    server.createContext("/episode.wav") { exchange ->
      exchange.responseHeaders.add("Content-Type", "audio/wav")
      if (exchange.requestMethod == "HEAD") {
        exchange.responseHeaders.add("Content-Length", wavBytes.size.toString())
        exchange.sendResponseHeaders(200, -1)
      } else {
        exchange.sendResponseHeaders(200, wavBytes.size.toLong())
        exchange.responseBody.use { it.write(wavBytes) }
      }
      exchange.close()
    }
    server.start()

    val output = RecordingAudioOutput()
    val httpClient = HttpClient(OkHttp) { followRedirects = false }
    try {
      val player = JvmAudioPlayer(dispatchers, httpClient) { _, _, _ -> output }
      player.play(
        url = "http://127.0.0.1:$port/redirect",
        title = "Streamed Episode",
        artist = "Twine Cast",
        coverUrl = null,
      )

      assertTrue(output.drainedLatch.await(10, TimeUnit.SECONDS), "HTTP stream should complete")
      assertTrue(output.bytesWritten.get() > 100_000L)
      assertTrue(output.hasNonZeroSamples.get())
    } finally {
      httpClient.close()
      server.stop(0)
      wavFile.delete()
    }
  }

  @Test
  fun playsDownloadedLocalFileWithoutHttpRequestAndPreservesRemoteUrl() {
    val wavFile = createTestWavFile(durationSeconds = 0.5, frequencyHz = 440.0)
    val output = RecordingAudioOutput()
    val httpRequests = AtomicInteger(0)
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/episode.wav") { exchange ->
      httpRequests.incrementAndGet()
      exchange.sendResponseHeaders(500, -1)
      exchange.close()
    }
    server.start()
    val remoteUrl = "http://127.0.0.1:${server.address.port}/episode.wav"
    val httpClient = HttpClient(OkHttp) { followRedirects = false }
    try {
      val player =
        JvmAudioPlayer(
          dispatchersProvider = dispatchers,
          httpClient = httpClient,
          resolveLocalAudioFilePath = { postId, url ->
            if (postId == "post-local" && url == remoteUrl) wavFile.absolutePath else null
          },
          audioOutputFactory = { _, _, _ -> output },
        )

      player.play(
        url = remoteUrl,
        title = "Offline Episode",
        artist = "Twine Cast",
        coverUrl = null,
        postId = "post-local",
      )

      assertEquals(remoteUrl, player.playbackState.value.playingUrl)
      assertTrue(
        output.drainedLatch.await(10, TimeUnit.SECONDS),
        "Local file playback should complete",
      )
      assertEquals(0, httpRequests.get(), "Should not hit HTTP server when local file is available")
      assertTrue(output.hasNonZeroSamples.get())
    } finally {
      httpClient.close()
      server.stop(0)
      wavFile.delete()
    }
  }

  @Test
  fun setAndAdjustSleepTimerUpdatesStateAndClearsWhenZeroOrBelow() {
    val httpClient = HttpClient(OkHttp)
    val player = JvmAudioPlayer(dispatchers, httpClient) { _, _, _ -> RecordingAudioOutput() }
    try {
      player.setSleepTimer(SleepTimerOption.Minutes(10))
      assertEquals(
        SleepTimerOption.Minutes(10),
        player.playbackState.value.selectedSleepTimerOption,
      )
      assertEquals(10 * 60 * 1000L, player.playbackState.value.sleepTimerRemaining)

      player.adjustSleepTimer(5 * 60 * 1000L)
      assertEquals(SleepTimerOption.Custom, player.playbackState.value.selectedSleepTimerOption)
      val afterAdd = player.playbackState.value.sleepTimerRemaining ?: 0L
      assertTrue(afterAdd in (14 * 60 * 1000L)..(15 * 60 * 1000L))

      player.adjustSleepTimer(-20 * 60 * 1000L)
      assertEquals(SleepTimerOption.None, player.playbackState.value.selectedSleepTimerOption)
      assertNull(player.playbackState.value.sleepTimerRemaining)

      player.setSleepTimer(SleepTimerOption.EndOfTrack)
      assertEquals(SleepTimerOption.EndOfTrack, player.playbackState.value.selectedSleepTimerOption)
      assertEquals(-1L, player.playbackState.value.sleepTimerRemaining)

      player.adjustSleepTimer(5 * 60 * 1000L)
      assertEquals(SleepTimerOption.EndOfTrack, player.playbackState.value.selectedSleepTimerOption)
      assertEquals(-1L, player.playbackState.value.sleepTimerRemaining)
    } finally {
      player.setSleepTimer(SleepTimerOption.None)
      httpClient.close()
    }
  }

  private fun awaitCondition(timeoutMs: Long, predicate: () -> Boolean) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      if (predicate()) return
      Thread.sleep(20)
    }
    assertTrue(predicate(), "Timed out after ${timeoutMs}ms waiting for expected playback state")
  }

  private fun createTestWavFile(durationSeconds: Double, frequencyHz: Double): File {
    val sampleRate = 44100
    val channels = 2
    val bitsPerSample = 16
    val totalFrames = (sampleRate * durationSeconds).toInt()
    val dataSize = totalFrames * channels * (bitsPerSample / 8)
    val buffer = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)

    buffer.put("RIFF".toByteArray(Charsets.US_ASCII))
    buffer.putInt(36 + dataSize)
    buffer.put("WAVE".toByteArray(Charsets.US_ASCII))
    buffer.put("fmt ".toByteArray(Charsets.US_ASCII))
    buffer.putInt(16)
    buffer.putShort(1)
    buffer.putShort(channels.toShort())
    buffer.putInt(sampleRate)
    buffer.putInt(sampleRate * channels * (bitsPerSample / 8))
    buffer.putShort((channels * (bitsPerSample / 8)).toShort())
    buffer.putShort(bitsPerSample.toShort())
    buffer.put("data".toByteArray(Charsets.US_ASCII))
    buffer.putInt(dataSize)

    for (i in 0 until totalFrames) {
      val sample = (sin(2.0 * PI * frequencyHz * i / sampleRate) * 16000.0).toInt().toShort()
      buffer.putShort(sample)
      buffer.putShort(sample)
    }

    return File.createTempFile("twine-audio-test-", ".wav").apply { writeBytes(buffer.array()) }
  }

  private class RecordingAudioOutput(private val writeDelayMs: Long = 0L) : AudioOutput {
    override val bufferSizeBytes: Int = 32_768
    val bytesWritten = AtomicLong(0L)
    val hasNonZeroSamples = AtomicBoolean(false)
    val startCount = AtomicInteger(0)
    val pauseCount = AtomicInteger(0)
    val flushCount = AtomicInteger(0)
    val closed = AtomicBoolean(false)
    val firstWriteLatch = CountDownLatch(1)
    val drainedLatch = CountDownLatch(1)

    override fun start() {
      startCount.incrementAndGet()
    }

    override fun pause() {
      pauseCount.incrementAndGet()
    }

    override fun flush() {
      flushCount.incrementAndGet()
    }

    override fun drain() {
      drainedLatch.countDown()
    }

    override fun availableBytes(): Int = bufferSizeBytes

    override fun write(data: ByteArray, offset: Int, length: Int) {
      bytesWritten.addAndGet(length.toLong())
      if (!hasNonZeroSamples.get()) {
        for (i in offset until offset + length) {
          if (data[i].toInt() != 0) {
            hasNonZeroSamples.set(true)
            break
          }
        }
      }
      firstWriteLatch.countDown()
      if (writeDelayMs > 0L) {
        Thread.sleep(writeDelayMs)
      }
    }

    override fun close() {
      closed.set(true)
    }
  }
}
