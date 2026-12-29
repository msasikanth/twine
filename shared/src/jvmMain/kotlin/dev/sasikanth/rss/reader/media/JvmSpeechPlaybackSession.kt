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

import dev.sasikanth.rss.reader.media.tts.PcmTimeStretcher
import dev.sasikanth.rss.reader.media.tts.SpeechSynthesizer
import dev.sasikanth.rss.reader.media.tts.SpeechTimeline
import dev.sasikanth.rss.reader.media.tts.SynthesizedSpeech
import dev.sasikanth.rss.reader.media.tts.synthesizeNormalizedSegment
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

internal class JvmSpeechPlaybackSession(
  private val sessionId: Long,
  private val segments: List<String>,
  initialVoiceId: Int,
  initialSpeed: Float,
  private val synthesizer: SpeechSynthesizer,
  private val audioOutputFactory: AudioOutputFactory,
  private val onStateChanged:
    (
      isPlaying: Boolean, positionMs: Long, durationMs: Long, buffering: Boolean, segmentIndex: Int,
    ) -> Unit,
  private val onFinished: () -> Unit,
  private val onError: (Throwable) -> Unit,
) : JvmAudioSession {

  private val stopRequested = AtomicBoolean(false)
  private val paused = AtomicBoolean(false)
  private val pendingSeekMs = AtomicLong(NO_SEEK)
  private val generationEpoch = AtomicInteger(0)
  private val currentSegmentIndex = AtomicInteger(0)
  private val targetSpeed = AtomicReference(initialSpeed.coerceIn(0.5f, 2.0f))
  private val targetVoiceId = AtomicInteger(initialVoiceId)
  private val restartCurrentSegment = AtomicBoolean(false)

  private val pcmCache = ConcurrentHashMap<Int, SynthesizedSpeech>()
  private val segmentDurationsMs =
    LongArray(segments.size) { i -> estimateDurationMs(segments[i], 1.0f) }
  private val durationLock = Any()

  private val stateLock = ReentrantLock()
  private val stateChanged = stateLock.newCondition()
  private val outputLock = Any()
  @Volatile private var audioOutput: AudioOutput? = null
  @Volatile private var currentPositionMs: Long = 0L

  private var synthThread: Thread? = null
  private var playThread: Thread? = null

  fun estimatedTotalDurationMs(): Long = synchronized(durationLock) { segmentDurationsMs.sum() }

  fun start() {
    synthThread =
      Thread({ runSynthesizer() }, "twine-tts-synth-$sessionId").apply {
        isDaemon = true
        start()
      }
    playThread =
      Thread({ runPlayback() }, "twine-tts-play-$sessionId").apply {
        isDaemon = true
        start()
      }
  }

  override fun pause() {
    paused.set(true)
    synchronized(outputLock) { audioOutput?.pause() }
    signalStateChanged()
  }

  override fun resume(): Boolean {
    if (stopRequested.get()) return false
    paused.set(false)
    synchronized(outputLock) { audioOutput?.start() }
    signalStateChanged()
    return true
  }

  override fun seekTo(positionMs: Long) {
    val clamped = positionMs.coerceIn(0L, estimatedTotalDurationMs())
    pendingSeekMs.set(clamped)
    synchronized(outputLock) { audioOutput?.flush() }
    signalStateChanged()
  }

  override fun setSpeed(speed: Float) {
    val clamped = speed.coerceIn(0.5f, 2.0f)
    if (abs(targetSpeed.get() - clamped) < 0.001f) return
    targetSpeed.set(clamped)
    signalStateChanged()
  }

  override fun setVoice(voiceId: Int) {
    if (targetVoiceId.getAndSet(voiceId) == voiceId) return
    resetSynthesisCache()
  }

  override fun cancel() {
    stopRequested.set(true)
    generationEpoch.incrementAndGet()
    synchronized(outputLock) {
      audioOutput?.pause()
      audioOutput?.flush()
    }
    signalStateChanged()
    synthThread?.interrupt()
    playThread?.interrupt()
  }

  private fun resetSynthesisCache() {
    generationEpoch.incrementAndGet()
    pcmCache.clear()
    synchronized(durationLock) {
      for (i in segments.indices) {
        segmentDurationsMs[i] = estimateDurationMs(segments[i], 1.0f)
      }
    }
    restartCurrentSegment.set(true)
    synchronized(outputLock) { audioOutput?.flush() }
    signalStateChanged()
  }

  private fun signalStateChanged() {
    stateLock.withLock { stateChanged.signalAll() }
  }

  private fun prefixDurationMs(segmentIndex: Int): Long =
    synchronized(durationLock) {
      var total = 0L
      for (i in 0 until segmentIndex.coerceIn(0, segmentDurationsMs.size)) {
        total += segmentDurationsMs[i]
      }
      total
    }

  private fun mapPositionToSegment(positionMs: Long): Pair<Int, Long> =
    synchronized(durationLock) {
      var elapsed = 0L
      for (i in segmentDurationsMs.indices) {
        val dur = segmentDurationsMs[i]
        if (positionMs < elapsed + dur || i == segmentDurationsMs.lastIndex) {
          return@synchronized i to (positionMs - elapsed).coerceIn(0L, dur)
        }
        elapsed += dur
      }
      0 to 0L
    }

  private fun runSynthesizer() {
    while (!stopRequested.get()) {
      val epoch = generationEpoch.get()
      val startIndex = currentSegmentIndex.get().coerceIn(0, segments.lastIndex)
      val endIndex = (startIndex + LOOKAHEAD_SEGMENTS).coerceAtMost(segments.lastIndex)

      var targetIndex = -1
      for (i in startIndex..endIndex) {
        if (!pcmCache.containsKey(i)) {
          targetIndex = i
          break
        }
      }

      if (targetIndex == -1) {
        stateLock.withLock {
          if (!stopRequested.get() && epoch == generationEpoch.get()) {
            try {
              stateChanged.await(100L, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
              return
            }
          }
        }
        continue
      }

      val voiceId = targetVoiceId.get()
      val text = segments[targetIndex]
      val shouldContinue = {
        !stopRequested.get() &&
          epoch == generationEpoch.get() &&
          targetIndex >= currentSegmentIndex.get() &&
          targetIndex <= currentSegmentIndex.get() + LOOKAHEAD_SEGMENTS
      }

      val audio =
        try {
          synthesizer.synthesizeNormalizedSegment(
            text = text,
            voiceId = voiceId,
            shouldContinue = shouldContinue,
          )
        } catch (e: Throwable) {
          if (!stopRequested.get()) {
            onError(e)
          }
          return
        }

      if (stopRequested.get() || epoch != generationEpoch.get()) {
        continue
      }

      if (audio != null && audio.pcm16Le.isNotEmpty() && audio.sampleRate > 0) {
        val durationMs = SpeechTimeline.pcm16MonoDurationMs(audio.pcm16Le.size, audio.sampleRate)
        pcmCache[targetIndex] = audio
        synchronized(durationLock) { segmentDurationsMs[targetIndex] = durationMs }
        signalStateChanged()
      } else if (shouldContinue()) {
        val sampleRate = 24000
        pcmCache[targetIndex] = SynthesizedSpeech(ByteArray(0), sampleRate)
        synchronized(durationLock) { segmentDurationsMs[targetIndex] = 0L }
        signalStateChanged()
      }
    }
  }

  private fun runPlayback() {
    var localOutput: AudioOutput? = null
    var stretcher: PcmTimeStretcher? = null
    var openSampleRate = -1
    var segmentIndex = 0
    var segmentByteOffset = 0
    var finishedNaturally = false

    try {
      while (!stopRequested.get()) {
        val seekTarget = pendingSeekMs.getAndSet(NO_SEEK)
        if (seekTarget != NO_SEEK) {
          val (targetSeg, offsetMs) = mapPositionToSegment(seekTarget)
          segmentIndex = targetSeg
          currentSegmentIndex.set(segmentIndex)
          val cached = pcmCache[segmentIndex]
          segmentByteOffset =
            if (cached != null && cached.sampleRate > 0) {
              val raw = ((offsetMs / 1000.0) * cached.sampleRate * 2.0).roundToLong().toInt()
              (raw and 1.inv()).coerceIn(0, cached.pcm16Le.size)
            } else {
              0
            }
          stretcher?.reset()
          currentPositionMs = seekTarget
          evictBehind(segmentIndex)
          val clampedSeg = segmentIndex.coerceIn(0, segments.lastIndex)
          onStateChanged(
            !paused.get(),
            currentPositionMs,
            estimatedTotalDurationMs(),
            pcmCache[segmentIndex] == null,
            clampedSeg,
          )
          signalStateChanged()
        }

        if (restartCurrentSegment.getAndSet(false)) {
          segmentByteOffset = 0
          stretcher?.reset()
          currentPositionMs = prefixDurationMs(segmentIndex)
          signalStateChanged()
        }

        if (segmentIndex >= segments.size) {
          val activeOut = localOutput
          val activeStretcher = stretcher
          if (activeOut != null && activeStretcher != null && !stopRequested.get()) {
            val tail = activeStretcher.flush()
            if (tail.isNotEmpty()) {
              writePcmBytes(activeOut, tail)
            }
          }
          activeOut?.drain()
          finishedNaturally = !stopRequested.get()
          break
        }

        if (paused.get()) {
          val clampedSeg = segmentIndex.coerceIn(0, segments.lastIndex)
          onStateChanged(false, currentPositionMs, estimatedTotalDurationMs(), false, clampedSeg)
          waitWhileIdle()
          continue
        }

        val audio = pcmCache[segmentIndex]
        if (audio == null) {
          val clampedSeg = segmentIndex.coerceIn(0, segments.lastIndex)
          onStateChanged(false, currentPositionMs, estimatedTotalDurationMs(), true, clampedSeg)
          stateLock.withLock {
            if (
              !stopRequested.get() &&
                !paused.get() &&
                pendingSeekMs.get() == NO_SEEK &&
                !restartCurrentSegment.get() &&
                !pcmCache.containsKey(segmentIndex)
            ) {
              try {
                stateChanged.await(50L, TimeUnit.MILLISECONDS)
              } catch (_: InterruptedException) {
                return
              }
            }
          }
          continue
        }

        if (audio.pcm16Le.isEmpty()) {
          segmentIndex++
          currentSegmentIndex.set(segmentIndex)
          segmentByteOffset = 0
          evictBehind(segmentIndex)
          if (segmentIndex < segments.size) {
            onStateChanged(
              !paused.get(),
              prefixDurationMs(segmentIndex),
              estimatedTotalDurationMs(),
              pcmCache[segmentIndex] == null,
              segmentIndex,
            )
          }
          signalStateChanged()
          continue
        }

        if (localOutput == null || openSampleRate != audio.sampleRate) {
          localOutput?.close()
          localOutput = audioOutputFactory.open(audio.sampleRate, 1, 16)
          stretcher =
            PcmTimeStretcher(sampleRate = audio.sampleRate, initialSpeed = targetSpeed.get())
          openSampleRate = audio.sampleRate
          synchronized(outputLock) {
            audioOutput = localOutput
            if (paused.get()) {
              localOutput.pause()
            }
          }
        }

        val activeStretcher = stretcher ?: break
        val bytesPerSecond = audio.sampleRate * 2.0
        val basePositionMs = prefixDurationMs(segmentIndex)
        var offset = segmentByteOffset.coerceIn(0, audio.pcm16Le.size) and 1.inv()

        while (
          offset < audio.pcm16Le.size &&
            !stopRequested.get() &&
            pendingSeekMs.get() == NO_SEEK &&
            !restartCurrentSegment.get()
        ) {
          if (paused.get()) {
            segmentByteOffset = offset
            val clampedSeg = segmentIndex.coerceIn(0, segments.lastIndex)
            onStateChanged(false, currentPositionMs, estimatedTotalDurationMs(), false, clampedSeg)
            waitWhileIdle()
            break
          }

          val currentSpeed = targetSpeed.get()
          activeStretcher.speed = currentSpeed
          val chunkSize = minOf(WRITE_CHUNK_BYTES, audio.pcm16Le.size - offset) and 1.inv()
          if (chunkSize <= 0) break

          val stretched = activeStretcher.process(audio.pcm16Le, offset, chunkSize)
          if (stretched.isNotEmpty() && !writePcmBytes(localOutput, stretched)) {
            break
          }

          offset += chunkSize
          segmentByteOffset = offset
          val queuedBytes =
            (localOutput.bufferSizeBytes - localOutput.availableBytes()).coerceIn(
              0,
              localOutput.bufferSizeBytes,
            )
          val queuedSourceBytes = (queuedBytes * currentSpeed).roundToInt()
          val audibleOffset = (offset - queuedSourceBytes).coerceAtLeast(0)
          val segmentPositionMs = ((audibleOffset / bytesPerSecond) * 1000.0).roundToLong()
          val clampedSeg = segmentIndex.coerceIn(0, segments.lastIndex)
          currentPositionMs = basePositionMs + segmentPositionMs.coerceAtLeast(0L)
          onStateChanged(true, currentPositionMs, estimatedTotalDurationMs(), false, clampedSeg)
        }

        if (
          offset >= audio.pcm16Le.size &&
            !stopRequested.get() &&
            pendingSeekMs.get() == NO_SEEK &&
            !restartCurrentSegment.get()
        ) {
          segmentIndex++
          currentSegmentIndex.set(segmentIndex)
          segmentByteOffset = 0
          evictBehind(segmentIndex)
          if (segmentIndex < segments.size) {
            onStateChanged(
              !paused.get(),
              prefixDurationMs(segmentIndex),
              estimatedTotalDurationMs(),
              pcmCache[segmentIndex] == null,
              segmentIndex,
            )
          }
          signalStateChanged()
        }
      }
    } catch (e: Throwable) {
      if (!stopRequested.get()) {
        onError(e)
      }
    } finally {
      synchronized(outputLock) { audioOutput = null }
      runCatching { localOutput?.close() }
      if (finishedNaturally) {
        onFinished()
      }
    }
  }

  private fun writePcmBytes(output: AudioOutput, data: ByteArray): Boolean {
    var writeOffset = 0
    while (
      writeOffset < data.size &&
        !stopRequested.get() &&
        pendingSeekMs.get() == NO_SEEK &&
        !restartCurrentSegment.get()
    ) {
      if (paused.get()) {
        waitWhileIdle()
        continue
      }
      val piece = minOf(WRITE_CHUNK_BYTES, data.size - writeOffset)
      if (output.bufferSizeBytes >= piece && output.availableBytes() < piece) {
        stateLock.withLock {
          if (
            !stopRequested.get() &&
              !paused.get() &&
              pendingSeekMs.get() == NO_SEEK &&
              !restartCurrentSegment.get()
          ) {
            try {
              stateChanged.await(5L, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
              Thread.currentThread().interrupt()
              return false
            }
          }
        }
        continue
      }
      output.write(data, writeOffset, piece)
      writeOffset += piece
    }
    return !stopRequested.get() && pendingSeekMs.get() == NO_SEEK && !restartCurrentSegment.get()
  }

  private fun evictBehind(currentIndex: Int) {
    val minKeep = (currentIndex - 1).coerceAtLeast(0)
    pcmCache.keys.forEach { key ->
      if (key < minKeep) {
        pcmCache.remove(key)
      }
    }
  }

  private fun waitWhileIdle() {
    stateLock.withLock {
      while (
        paused.get() &&
          !stopRequested.get() &&
          pendingSeekMs.get() == NO_SEEK &&
          !restartCurrentSegment.get()
      ) {
        try {
          stateChanged.await(100L, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
          return
        }
      }
    }
  }

  companion object {
    private const val WRITE_CHUNK_BYTES = 4096
    private const val NO_SEEK = -1L
    private const val LOOKAHEAD_SEGMENTS = 2

    private fun estimateDurationMs(text: String, speed: Float): Long {
      val safeSpeed = speed.coerceIn(0.5f, 2.0f)
      return ((text.length / 13.0) * 1000.0 / safeSpeed).roundToLong().coerceAtLeast(800L)
    }
  }
}
