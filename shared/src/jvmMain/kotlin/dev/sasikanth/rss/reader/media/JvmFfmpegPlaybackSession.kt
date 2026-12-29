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

import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.abs
import kotlin.math.roundToLong
import org.bytedeco.ffmpeg.avcodec.AVCodec
import org.bytedeco.ffmpeg.avcodec.AVCodecContext
import org.bytedeco.ffmpeg.avcodec.AVPacket
import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avformat.AVIOInterruptCB
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.avutil.AVFrame
import org.bytedeco.ffmpeg.avutil.AVRational
import org.bytedeco.ffmpeg.global.avcodec
import org.bytedeco.ffmpeg.global.avfilter
import org.bytedeco.ffmpeg.global.avformat
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.javacpp.Pointer

internal class JvmFfmpegPlaybackSession(
  private val sessionId: Long,
  private val url: String,
  private val initialPositionMs: Long,
  initialSpeed: Float,
  private val audioOutputFactory: AudioOutputFactory,
  private val onStateChanged:
    (isPlaying: Boolean, positionMs: Long, durationMs: Long, buffering: Boolean) -> Unit,
  private val onFinished: () -> Unit,
  private val onError: (Throwable) -> Unit,
) : JvmAudioSession {

  private val stopRequested = AtomicBoolean(false)
  private val paused = AtomicBoolean(false)
  private val pendingSeekMs = AtomicLong(NO_SEEK)
  private val targetSpeed = AtomicReference(initialSpeed)
  private val stateLock = ReentrantLock()
  private val stateChanged = stateLock.newCondition()

  private val outputLock = Any()
  @Volatile private var audioOutput: AudioOutput? = null
  @Volatile private var durationMs: Long = 0L
  @Volatile private var currentPositionMs: Long = initialPositionMs

  private var thread: Thread? = null

  fun start() {
    val worker =
      Thread({ runPlayback() }, "twine-audio-$sessionId").apply {
        isDaemon = true
        start()
      }
    thread = worker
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
    pendingSeekMs.set(positionMs.coerceAtLeast(0L))
    synchronized(outputLock) { audioOutput?.flush() }
    signalStateChanged()
  }

  override fun setSpeed(speed: Float) {
    targetSpeed.set(speed)
    signalStateChanged()
  }

  override fun cancel() {
    stopRequested.set(true)
    synchronized(outputLock) {
      audioOutput?.pause()
      audioOutput?.flush()
    }
    signalStateChanged()
    thread?.interrupt()
  }

  private fun signalStateChanged() {
    stateLock.withLock { stateChanged.signalAll() }
  }

  private fun runPlayback() {
    var formatContext: AVFormatContext? = null
    var codecContext: AVCodecContext? = null
    var filterPipeline: JvmAudioFilterPipeline? = null
    var packet: AVPacket? = null
    var decodedFrame: AVFrame? = null
    var filteredFrame: AVFrame? = null
    var interruptCallback: AVIOInterruptCB.Callback_Pointer? = null
    var interruptStruct: AVIOInterruptCB? = null
    var localOutput: AudioOutput? = null

    try {
      formatContext = avformat.avformat_alloc_context()
      if (formatContext == null || formatContext.isNull) {
        throw IllegalStateException("Failed to allocate AVFormatContext")
      }

      interruptCallback =
        object : AVIOInterruptCB.Callback_Pointer() {
          override fun call(opaque: Pointer?): Int = if (stopRequested.get()) 1 else 0
        }
      interruptStruct = AVIOInterruptCB().callback(interruptCallback).opaque(null)
      formatContext.interrupt_callback(interruptStruct)

      val options = openOptionsFor(url)
      val openResult =
        try {
          avformat.avformat_open_input(formatContext, url, null, options)
        } finally {
          if (options != null) {
            avutil.av_dict_free(options)
            options.close()
          }
        }
      if (openResult < 0) {
        formatContext = null
        if (!stopRequested.get()) {
          throw IllegalStateException("avformat_open_input failed with code $openResult")
        }
        return
      }

      val streamInfoResult =
        avformat.avformat_find_stream_info(formatContext, null as AVDictionary?)
      if (streamInfoResult < 0) {
        if (!stopRequested.get()) {
          throw IllegalStateException(
            "avformat_find_stream_info failed with code $streamInfoResult"
          )
        }
        return
      }

      val audioStreamIndex =
        avformat.av_find_best_stream(
          formatContext,
          avutil.AVMEDIA_TYPE_AUDIO,
          -1,
          -1,
          null as AVCodec?,
          0,
        )
      if (audioStreamIndex < 0) {
        throw IllegalStateException("No audio stream found in $url")
      }

      val stream = formatContext.streams(audioStreamIndex)
      val timeBase = stream.time_base()
      durationMs = extractDurationMs(formatContext, stream.duration(), timeBase)

      val codecPar = stream.codecpar()
      val codec =
        avcodec.avcodec_find_decoder(codecPar.codec_id())
          ?: throw IllegalStateException("No decoder found for codec id ${codecPar.codec_id()}")

      codecContext = avcodec.avcodec_alloc_context3(codec)
      if (codecContext == null || codecContext.isNull) {
        throw IllegalStateException("Failed to allocate AVCodecContext")
      }
      val paramsResult = avcodec.avcodec_parameters_to_context(codecContext, codecPar)
      if (paramsResult < 0) {
        throw IllegalStateException("avcodec_parameters_to_context failed with code $paramsResult")
      }
      codecContext.pkt_timebase(timeBase)

      val openCodecResult = avcodec.avcodec_open2(codecContext, codec, null as AVDictionary?)
      if (openCodecResult < 0) {
        throw IllegalStateException("avcodec_open2 failed with code $openCodecResult")
      }

      if (stopRequested.get()) return

      localOutput =
        audioOutputFactory.open(
          sampleRate = JvmAudioFilterPipeline.OUTPUT_SAMPLE_RATE,
          channels = JvmAudioFilterPipeline.OUTPUT_CHANNELS,
          bitsPerSample = JvmAudioFilterPipeline.OUTPUT_BITS_PER_SAMPLE,
        )
      synchronized(outputLock) {
        audioOutput = localOutput
        if (paused.get()) {
          localOutput.pause()
        }
      }

      packet = avcodec.av_packet_alloc()
      decodedFrame = avutil.av_frame_alloc()
      filteredFrame = avutil.av_frame_alloc()

      var skipUntilMs = NO_SEEK
      var skippedPackets = 0
      if (initialPositionMs > 0L) {
        performSeek(formatContext, audioStreamIndex, timeBase, codecContext, initialPositionMs)
        currentPositionMs = initialPositionMs
        skipUntilMs = initialPositionMs
      }

      var appliedSpeed = targetSpeed.get()
      var filterInputSampleRate = -1
      var filterInputSampleFormat = -1
      var filterInputChannels = -1
      var hasStartedPlayback = false
      var lastStateEmitMs = 0L
      var estimatedPositionMs = currentPositionMs.toDouble()
      val pcmBuffer = ByteArray(WRITE_CHUNK_BYTES * 4)

      while (!stopRequested.get()) {
        val requestedSeek = pendingSeekMs.getAndSet(NO_SEEK)
        if (requestedSeek != NO_SEEK) {
          onStateChanged(!paused.get(), requestedSeek, durationMs, true)
          performSeek(formatContext, audioStreamIndex, timeBase, codecContext, requestedSeek)
          filterPipeline?.close()
          filterPipeline = null
          synchronized(outputLock) { localOutput.flush() }
          currentPositionMs = requestedSeek
          estimatedPositionMs = requestedSeek.toDouble()
          skipUntilMs = requestedSeek
          skippedPackets = 0
          hasStartedPlayback = false
          lastStateEmitMs = System.currentTimeMillis()
          onStateChanged(!paused.get(), requestedSeek, durationMs, !paused.get())
        }

        if (paused.get()) {
          waitWhilePaused()
          continue
        }

        val readResult = avformat.av_read_frame(formatContext, packet)
        if (readResult < 0) {
          if (stopRequested.get()) break
          if (readResult == avutil.AVERROR_EOF) {
            drainDecoderAndFilters(
              codecContext = codecContext,
              filterPipeline = filterPipeline,
              decodedFrame = decodedFrame,
              filteredFrame = filteredFrame,
              output = localOutput,
              pcmBuffer = pcmBuffer,
            )
            if (!stopRequested.get() && pendingSeekMs.get() == NO_SEEK) {
              localOutput.drain()
              if (!stopRequested.get() && pendingSeekMs.get() == NO_SEEK) {
                onFinished()
                break
              }
            }
            continue
          }
          if (pendingSeekMs.get() != NO_SEEK) continue
          throw IllegalStateException("av_read_frame failed with code $readResult")
        }

        try {
          if (packet.stream_index() != audioStreamIndex) continue

          val sendResult = avcodec.avcodec_send_packet(codecContext, packet)
          if (sendResult < 0 && sendResult != avutil.AVERROR_EAGAIN()) {
            continue
          }

          while (!stopRequested.get() && pendingSeekMs.get() == NO_SEEK) {
            val receiveResult = avcodec.avcodec_receive_frame(codecContext, decodedFrame)
            if (receiveResult == avutil.AVERROR_EAGAIN() || receiveResult == avutil.AVERROR_EOF) {
              break
            }
            if (receiveResult < 0) break

            val framePtsMs = computeFramePtsMs(decodedFrame, timeBase)
            val sampleRate = decodedFrame.sample_rate().coerceAtLeast(1)
            val frameDurationMs = decodedFrame.nb_samples() * 1000.0 / sampleRate
            if (framePtsMs != null) {
              estimatedPositionMs = framePtsMs.toDouble()
            }

            if (skipUntilMs != NO_SEEK) {
              if (
                framePtsMs != null &&
                  framePtsMs + frameDurationMs < skipUntilMs - 100 &&
                  skippedPackets < MAX_SEEK_SKIP_PACKETS
              ) {
                skippedPackets++
                avutil.av_frame_unref(decodedFrame)
                continue
              }
              skipUntilMs = NO_SEEK
            }

            val desiredSpeed = targetSpeed.get()
            val frameChannels = decodedFrame.ch_layout().nb_channels().coerceAtLeast(1)
            val needsRebuild =
              filterPipeline == null ||
                abs(desiredSpeed - appliedSpeed) >= 0.001f ||
                decodedFrame.sample_rate() != filterInputSampleRate ||
                decodedFrame.format() != filterInputSampleFormat ||
                frameChannels != filterInputChannels

            val pipeline =
              if (needsRebuild) {
                filterPipeline?.close()
                JvmAudioFilterPipeline.create(decodedFrame, desiredSpeed).also {
                  filterPipeline = it
                  appliedSpeed = desiredSpeed
                  filterInputSampleRate = decodedFrame.sample_rate()
                  filterInputSampleFormat = decodedFrame.format()
                  filterInputChannels = frameChannels
                }
              } else {
                filterPipeline
              }

            val addResult =
              avfilter.av_buffersrc_add_frame_flags(
                pipeline.bufferSrcCtx,
                decodedFrame,
                avfilter.AV_BUFFERSRC_FLAG_KEEP_REF,
              )
            avutil.av_frame_unref(decodedFrame)
            if (addResult < 0) continue

            while (!stopRequested.get() && pendingSeekMs.get() == NO_SEEK) {
              val sinkResult =
                avfilter.av_buffersink_get_frame(pipeline.bufferSinkCtx, filteredFrame)
              if (sinkResult == avutil.AVERROR_EAGAIN() || sinkResult == avutil.AVERROR_EOF) {
                break
              }
              if (sinkResult < 0) break

              if (!hasStartedPlayback) {
                hasStartedPlayback = true
                onStateChanged(!paused.get(), currentPositionMs, durationMs, false)
                lastStateEmitMs = System.currentTimeMillis()
              }

              writeFilteredFrame(filteredFrame, localOutput, pcmBuffer)
              avutil.av_frame_unref(filteredFrame)

              val bufferedBytes =
                (localOutput.bufferSizeBytes - localOutput.availableBytes()).coerceAtLeast(0)
              val bufferedOutputMs =
                bufferedBytes * 1000.0 / JvmAudioFilterPipeline.OUTPUT_BYTES_PER_SECOND
              val adjustedPos =
                (estimatedPositionMs - bufferedOutputMs * appliedSpeed).roundToLong().let { pos ->
                  if (durationMs > 0L) pos.coerceIn(0L, durationMs) else pos.coerceAtLeast(0L)
                }
              currentPositionMs = adjustedPos

              val now = System.currentTimeMillis()
              if (now - lastStateEmitMs >= 250L) {
                lastStateEmitMs = now
                onStateChanged(!paused.get(), currentPositionMs, durationMs, false)
              }
            }

            if (framePtsMs == null) {
              estimatedPositionMs += frameDurationMs
            }
          }
        } finally {
          avcodec.av_packet_unref(packet)
        }
      }
    } catch (e: Throwable) {
      if (!stopRequested.get()) {
        onError(e)
      }
    } finally {
      synchronized(outputLock) { audioOutput = null }
      runCatching { localOutput?.close() }
      if (filteredFrame != null && !filteredFrame.isNull) {
        avutil.av_frame_free(filteredFrame)
      }
      if (decodedFrame != null && !decodedFrame.isNull) {
        avutil.av_frame_free(decodedFrame)
      }
      if (packet != null && !packet.isNull) {
        avcodec.av_packet_free(packet)
      }
      filterPipeline?.close()
      if (codecContext != null && !codecContext.isNull) {
        avcodec.avcodec_free_context(codecContext)
      }
      if (formatContext != null && !formatContext.isNull) {
        avformat.avformat_close_input(formatContext)
      }
      interruptStruct?.close()
      interruptCallback?.close()
    }
  }

  private fun openOptionsFor(targetUrl: String): AVDictionary? {
    if (
      !targetUrl.startsWith("http://", ignoreCase = true) &&
        !targetUrl.startsWith("https://", ignoreCase = true)
    ) {
      return null
    }
    val options = AVDictionary(null)
    avutil.av_dict_set(options, "reconnect", "1", 0)
    avutil.av_dict_set(options, "reconnect_streamed", "1", 0)
    avutil.av_dict_set(options, "reconnect_delay_max", "5", 0)
    avutil.av_dict_set(options, "rw_timeout", "15000000", 0)
    avutil.av_dict_set(options, "user_agent", "Twine", 0)
    return options
  }

  private fun extractDurationMs(
    formatContext: AVFormatContext,
    streamDuration: Long,
    timeBase: AVRational,
  ): Long {
    val containerDuration = formatContext.duration()
    if (containerDuration != avutil.AV_NOPTS_VALUE && containerDuration > 0L) {
      return containerDuration / 1000L
    }
    if (
      streamDuration != avutil.AV_NOPTS_VALUE &&
        streamDuration > 0L &&
        timeBase.den() > 0 &&
        timeBase.num() > 0
    ) {
      return (streamDuration * timeBase.num() * 1000L) / timeBase.den()
    }
    return 0L
  }

  private fun computeFramePtsMs(frame: AVFrame, timeBase: AVRational): Long? {
    val pts = frame.best_effort_timestamp()
    if (pts == avutil.AV_NOPTS_VALUE || timeBase.den() <= 0 || timeBase.num() <= 0) {
      return null
    }
    return (pts * timeBase.num() * 1000L) / timeBase.den()
  }

  private fun performSeek(
    formatContext: AVFormatContext,
    streamIndex: Int,
    timeBase: AVRational,
    codecContext: AVCodecContext,
    targetMs: Long,
  ) {
    val streamSeekResult =
      if (timeBase.num() > 0 && timeBase.den() > 0) {
        val targetPts = (targetMs * timeBase.den()) / (timeBase.num() * 1000L)
        avformat.av_seek_frame(formatContext, streamIndex, targetPts, avformat.AVSEEK_FLAG_BACKWARD)
      } else {
        -1
      }
    if (streamSeekResult < 0) {
      avformat.av_seek_frame(formatContext, -1, targetMs * 1000L, avformat.AVSEEK_FLAG_BACKWARD)
    }
    avcodec.avcodec_flush_buffers(codecContext)
  }

  private fun drainDecoderAndFilters(
    codecContext: AVCodecContext,
    filterPipeline: JvmAudioFilterPipeline?,
    decodedFrame: AVFrame,
    filteredFrame: AVFrame,
    output: AudioOutput,
    pcmBuffer: ByteArray,
  ) {
    avcodec.avcodec_send_packet(codecContext, null)
    while (!stopRequested.get() && pendingSeekMs.get() == NO_SEEK) {
      val receiveResult = avcodec.avcodec_receive_frame(codecContext, decodedFrame)
      if (receiveResult < 0) break
      if (filterPipeline != null) {
        avfilter.av_buffersrc_add_frame_flags(
          filterPipeline.bufferSrcCtx,
          decodedFrame,
          avfilter.AV_BUFFERSRC_FLAG_KEEP_REF,
        )
      }
      avutil.av_frame_unref(decodedFrame)
    }

    if (filterPipeline != null && !stopRequested.get() && pendingSeekMs.get() == NO_SEEK) {
      avfilter.av_buffersrc_add_frame_flags(filterPipeline.bufferSrcCtx, null, 0)
      while (!stopRequested.get() && pendingSeekMs.get() == NO_SEEK) {
        val sinkResult =
          avfilter.av_buffersink_get_frame(filterPipeline.bufferSinkCtx, filteredFrame)
        if (sinkResult < 0) break
        writeFilteredFrame(filteredFrame, output, pcmBuffer)
        avutil.av_frame_unref(filteredFrame)
      }
    }
  }

  private fun writeFilteredFrame(frame: AVFrame, output: AudioOutput, reusableBuffer: ByteArray) {
    val sampleCount = frame.nb_samples()
    if (sampleCount <= 0) return

    val byteCount =
      sampleCount *
        JvmAudioFilterPipeline.OUTPUT_CHANNELS *
        (JvmAudioFilterPipeline.OUTPUT_BITS_PER_SAMPLE / 8)
    val dataPtr = frame.data(0) ?: return
    val bytes = if (byteCount <= reusableBuffer.size) reusableBuffer else ByteArray(byteCount)
    dataPtr.get(bytes, 0, byteCount)

    var offset = 0
    while (offset < byteCount && !stopRequested.get() && pendingSeekMs.get() == NO_SEEK) {
      if (paused.get()) {
        waitWhilePaused()
        continue
      }

      val chunkSize = minOf(WRITE_CHUNK_BYTES, byteCount - offset)
      if (output.bufferSizeBytes >= chunkSize && output.availableBytes() < chunkSize) {
        stateLock.withLock {
          if (!stopRequested.get() && !paused.get() && pendingSeekMs.get() == NO_SEEK) {
            try {
              stateChanged.await(5L, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
              return
            }
          }
        }
        continue
      }

      output.write(bytes, offset, chunkSize)
      offset += chunkSize
    }
  }

  private fun waitWhilePaused() {
    stateLock.withLock {
      while (paused.get() && !stopRequested.get() && pendingSeekMs.get() == NO_SEEK) {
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
    private const val MAX_SEEK_SKIP_PACKETS = 250
  }
}
