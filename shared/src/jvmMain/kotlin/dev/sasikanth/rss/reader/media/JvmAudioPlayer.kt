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

import co.touchlab.kermit.Logger
import dev.sasikanth.rss.reader.data.repository.AudioDownloadRepository
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.ktor.client.HttpClient
import io.ktor.client.request.head
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLBuilder
import io.ktor.http.takeFrom
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.ReentrantLock
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import kotlin.concurrent.withLock
import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject
import org.bytedeco.ffmpeg.avcodec.AVCodec
import org.bytedeco.ffmpeg.avcodec.AVCodecContext
import org.bytedeco.ffmpeg.avcodec.AVPacket
import org.bytedeco.ffmpeg.avfilter.AVFilterContext
import org.bytedeco.ffmpeg.avfilter.AVFilterGraph
import org.bytedeco.ffmpeg.avfilter.AVFilterInOut
import org.bytedeco.ffmpeg.avformat.AVFormatContext
import org.bytedeco.ffmpeg.avformat.AVIOInterruptCB
import org.bytedeco.ffmpeg.avutil.AVChannelLayout
import org.bytedeco.ffmpeg.avutil.AVDictionary
import org.bytedeco.ffmpeg.avutil.AVFrame
import org.bytedeco.ffmpeg.avutil.AVRational
import org.bytedeco.ffmpeg.global.avcodec
import org.bytedeco.ffmpeg.global.avfilter
import org.bytedeco.ffmpeg.global.avformat
import org.bytedeco.ffmpeg.global.avutil
import org.bytedeco.javacpp.BytePointer
import org.bytedeco.javacpp.Pointer

internal interface AudioOutput : AutoCloseable {
  val bufferSizeBytes: Int

  fun start()

  fun pause()

  fun flush()

  fun drain()

  fun availableBytes(): Int

  fun write(data: ByteArray, offset: Int, length: Int)
}

internal fun interface AudioOutputFactory {
  fun open(sampleRate: Int, channels: Int, bitsPerSample: Int): AudioOutput
}

internal class JavaSoundAudioOutputFactory : AudioOutputFactory {
  override fun open(sampleRate: Int, channels: Int, bitsPerSample: Int): AudioOutput {
    val format = AudioFormat(sampleRate.toFloat(), bitsPerSample, channels, true, false)
    val info = DataLine.Info(SourceDataLine::class.java, format)
    val line = AudioSystem.getLine(info) as SourceDataLine
    val frameSize = channels * (bitsPerSample / 8)
    val targetBufferBytes = ((sampleRate * 0.15).toInt() * frameSize).coerceAtLeast(frameSize * 512)
    line.open(format, targetBufferBytes)
    line.start()
    return JavaSoundAudioOutput(line)
  }
}

private class JavaSoundAudioOutput(private val line: SourceDataLine) : AudioOutput {
  override val bufferSizeBytes: Int = line.bufferSize

  override fun start() {
    line.start()
  }

  override fun pause() {
    line.stop()
  }

  override fun flush() {
    line.flush()
  }

  override fun drain() {
    line.drain()
  }

  override fun availableBytes(): Int = line.available()

  override fun write(data: ByteArray, offset: Int, length: Int) {
    line.write(data, offset, length)
  }

  override fun close() {
    line.stop()
    line.flush()
    line.close()
  }
}

@AppScope
class JvmAudioPlayer
internal constructor(
  private val dispatchersProvider: DispatchersProvider,
  private val httpClient: HttpClient,
  private val resolveLocalAudioFilePath: suspend (postId: String?, url: String) -> String? =
    { _, _ ->
      null
    },
  private val audioOutputFactory: AudioOutputFactory,
) : AudioPlayer {

  @Inject
  constructor(
    dispatchersProvider: DispatchersProvider,
    httpClient: HttpClient,
    audioDownloadRepository: AudioDownloadRepository,
  ) : this(
    dispatchersProvider = dispatchersProvider,
    httpClient = httpClient,
    resolveLocalAudioFilePath = { postId, url ->
      audioDownloadRepository.completedLocalFilePath(postId = postId, audioUrl = url)
    },
    audioOutputFactory = JavaSoundAudioOutputFactory(),
  )

  companion object {
    private const val MAX_REDIRECTS = 10
    private const val OUTPUT_SAMPLE_RATE = 44100
    private const val OUTPUT_CHANNELS = 2
    private const val OUTPUT_BITS_PER_SAMPLE = 16
    private const val OUTPUT_BYTES_PER_SECOND =
      OUTPUT_SAMPLE_RATE * OUTPUT_CHANNELS * (OUTPUT_BITS_PER_SAMPLE / 8)
    private const val WRITE_CHUNK_BYTES = 4096
    private const val NO_SEEK = -1L
    private const val MIN_PLAYBACK_SPEED = 0.25f
    private const val MAX_PLAYBACK_SPEED = 4.0f
    private const val MAX_SEEK_SKIP_PACKETS = 250

    private val ffmpegAvailable: Boolean by lazy {
      try {
        avutil.av_log_set_level(avutil.AV_LOG_ERROR)
        avutil.avutil_version()
        avcodec.avcodec_version()
        avformat.avformat_version()
        avfilter.avfilter_version()
        true
      } catch (e: Throwable) {
        Logger.e(e) { "Failed to initialize bundled FFmpeg libraries" }
        false
      }
    }

    internal fun buildFilterDescription(speed: Float): String {
      val clampedSpeed = speed.coerceIn(MIN_PLAYBACK_SPEED, MAX_PLAYBACK_SPEED)
      val formatFilter =
        "aformat=sample_fmts=s16:sample_rates=$OUTPUT_SAMPLE_RATE:channel_layouts=stereo"
      if (abs(clampedSpeed - 1.0f) < 0.001f) {
        return formatFilter
      }

      val filters = mutableListOf<String>()
      var remaining = clampedSpeed.toDouble()
      while (remaining > 2.0) {
        filters += "atempo=2.0"
        remaining /= 2.0
      }
      while (remaining < 0.5) {
        filters += "atempo=0.5"
        remaining /= 0.5
      }
      filters += String.format(Locale.US, "atempo=%.4f", remaining)
      filters += formatFilter
      return filters.joinToString(",")
    }
  }

  private val _playbackState = MutableStateFlow(PlaybackState.Idle)
  override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

  private val scope = CoroutineScope(SupervisorJob() + dispatchersProvider.main)

  override val isAvailable: Boolean
    get() = ffmpegAvailable

  private val sessionLock = Any()
  private var activeSession: PlaybackSession? = null
  private val sessionCounter = AtomicLong(0L)
  private var resolveJob: Job? = null
  private var playingUrl: String? = null
  private var playingPostId: String? = null
  private var playingTitle: String? = null
  private var playingArtist: String? = null
  private var playingCoverUrl: String? = null
  @Volatile private var playbackSpeed: Float = 1f
  private var sleepTimerJob: Job? = null
  private var sleepTimerRemainingMillis: Long? = null
  private var selectedSleepTimerOption: SleepTimerOption = SleepTimerOption.None

  override fun play(
    url: String,
    title: String,
    artist: String,
    coverUrl: String?,
    postId: String?,
    initialPosition: Long,
  ) {
    if (!isAvailable) return

    val sessionId = sessionCounter.incrementAndGet()
    resolveJob?.cancel()
    synchronized(sessionLock) {
      activeSession?.cancel()
      activeSession = null
    }

    val startPosition = initialPosition.coerceAtLeast(0L)
    playingUrl = url
    playingPostId = postId
    playingTitle = title
    playingArtist = artist
    playingCoverUrl = coverUrl

    _playbackState.update {
      it.copy(
        isPlaying = false,
        currentPosition = startPosition,
        duration = 0L,
        playingUrl = url,
        playingPostId = postId,
        title = title,
        artist = artist,
        coverUrl = coverUrl,
        buffering = true,
        playbackSpeed = playbackSpeed,
        sleepTimerRemaining = sleepTimerRemainingMillis,
        selectedSleepTimerOption = selectedSleepTimerOption,
      )
    }

    resolveJob =
      scope.launch {
        val resolvedUrl =
          withContext(dispatchersProvider.io) {
            resolveLocalAudioFilePath(postId, url) ?: resolveRedirects(url)
          }
        if (sessionCounter.get() != sessionId) return@launch

        val session =
          PlaybackSession(
            sessionId = sessionId,
            url = resolvedUrl,
            initialPositionMs = startPosition,
            initialSpeed = playbackSpeed,
            audioOutputFactory = audioOutputFactory,
            onStateChanged = { isPlaying, positionMs, durationMs, buffering ->
              if (sessionCounter.get() != sessionId) return@PlaybackSession
              _playbackState.update {
                it.copy(
                  isPlaying = isPlaying,
                  currentPosition = positionMs,
                  duration = durationMs,
                  playingUrl = playingUrl,
                  playingPostId = playingPostId,
                  title = playingTitle,
                  artist = playingArtist,
                  coverUrl = playingCoverUrl,
                  buffering = buffering,
                  playbackSpeed = playbackSpeed,
                  sleepTimerRemaining = sleepTimerRemainingMillis,
                  selectedSleepTimerOption = selectedSleepTimerOption,
                )
              }
            },
            onFinished = {
              scope.launch {
                if (sessionCounter.get() != sessionId) return@launch
                if (_playbackState.value.sleepTimerRemaining == -1L) {
                  setSleepTimer(SleepTimerOption.None)
                }
                stop()
              }
            },
            onError = { error ->
              Logger.e(error) { "Audio playback failed for $resolvedUrl" }
              if (sessionCounter.get() != sessionId) return@PlaybackSession
              _playbackState.update { it.copy(isPlaying = false, buffering = false) }
            },
          )

        synchronized(sessionLock) {
          if (sessionCounter.get() != sessionId) return@launch
          activeSession = session
        }
        session.start()
      }
  }

  private suspend fun resolveRedirects(url: String): String {
    if (
      !url.startsWith("http://", ignoreCase = true) &&
        !url.startsWith("https://", ignoreCase = true)
    ) {
      return url
    }

    var currentUrl = url
    repeat(MAX_REDIRECTS) {
      val location =
        try {
          redirectLocation(currentUrl)
        } catch (e: Exception) {
          Logger.e(e) { "Failed to resolve redirects for $currentUrl" }
          return currentUrl
        }

      val nextUrl = location?.let { redirectTarget(currentUrl, it) } ?: return currentUrl
      if (nextUrl == currentUrl) return currentUrl

      currentUrl = nextUrl
    }

    return currentUrl
  }

  private suspend fun redirectLocation(url: String): String? {
    val response = httpClient.head(url)
    if (response.status != HttpStatusCode.MethodNotAllowed) return response.redirectLocation()

    return httpClient
      .prepareGet(url) { header(HttpHeaders.Range, "bytes=0-0") }
      .execute { it.redirectLocation() }
  }

  private fun HttpResponse.redirectLocation(): String? =
    if (status.value in 300..399) headers[HttpHeaders.Location] else null

  /** Absolute targets are used as is, so signed CDN URLs are not re-encoded. */
  private fun redirectTarget(url: String, location: String): String? =
    try {
      if (location.startsWith("https://", ignoreCase = true)) {
        location
      } else {
        URLBuilder(url).takeFrom(location).buildString()
      }
    } catch (e: Exception) {
      Logger.e(e) { "Failed to resolve redirect target $location" }
      null
    }

  override fun pause() {
    synchronized(sessionLock) { activeSession?.pause() }
    _playbackState.update { it.copy(isPlaying = false) }
  }

  override fun stop() {
    sessionCounter.incrementAndGet()
    resolveJob?.cancel()
    resolveJob = null
    synchronized(sessionLock) {
      activeSession?.cancel()
      activeSession = null
    }
    sleepTimerJob?.cancel()
    sleepTimerRemainingMillis = null
    selectedSleepTimerOption = SleepTimerOption.None
    playingUrl = null
    playingPostId = null
    playingTitle = null
    playingArtist = null
    playingCoverUrl = null
    _playbackState.value = PlaybackState.Idle
  }

  override fun resume() {
    val resumed = synchronized(sessionLock) { activeSession?.resume() ?: false }
    if (resumed) {
      _playbackState.update { it.copy(isPlaying = true) }
    }
  }

  override fun seekTo(position: Long) {
    val duration = _playbackState.value.duration
    val clamped = if (duration > 0L) position.coerceIn(0L, duration) else position.coerceAtLeast(0L)
    synchronized(sessionLock) { activeSession?.seekTo(clamped) }
    _playbackState.update { it.copy(currentPosition = clamped) }
  }

  override fun setPlaybackSpeed(speed: Float) {
    val clamped = speed.coerceIn(MIN_PLAYBACK_SPEED, MAX_PLAYBACK_SPEED)
    playbackSpeed = clamped
    synchronized(sessionLock) { activeSession?.setSpeed(clamped) }
    _playbackState.update { it.copy(playbackSpeed = clamped) }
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
    _playbackState.update {
      it.copy(
        sleepTimerRemaining = sleepTimerRemainingMillis,
        selectedSleepTimerOption = selectedSleepTimerOption,
      )
    }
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
    _playbackState.update {
      it.copy(
        sleepTimerRemaining = sleepTimerRemainingMillis,
        selectedSleepTimerOption = selectedSleepTimerOption,
      )
    }
  }

  private fun startSleepTimerCountdown(durationMillis: Long) {
    sleepTimerJob?.cancel()
    sleepTimerRemainingMillis = durationMillis
    sleepTimerJob =
      scope.launch {
        while ((sleepTimerRemainingMillis ?: 0L) > 0L) {
          delay(1000.milliseconds)
          sleepTimerRemainingMillis = ((sleepTimerRemainingMillis ?: 0L) - 1000L).coerceAtLeast(0L)
          _playbackState.update {
            it.copy(
              sleepTimerRemaining = sleepTimerRemainingMillis,
              selectedSleepTimerOption = selectedSleepTimerOption,
            )
          }
        }
        pause()
        setSleepTimer(SleepTimerOption.None)
      }
  }

  private class PlaybackSession(
    private val sessionId: Long,
    private val url: String,
    private val initialPositionMs: Long,
    initialSpeed: Float,
    private val audioOutputFactory: AudioOutputFactory,
    private val onStateChanged:
      (isPlaying: Boolean, positionMs: Long, durationMs: Long, buffering: Boolean) -> Unit,
    private val onFinished: () -> Unit,
    private val onError: (Throwable) -> Unit,
  ) {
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

    fun pause() {
      paused.set(true)
      synchronized(outputLock) { audioOutput?.pause() }
      signalStateChanged()
    }

    fun resume(): Boolean {
      if (stopRequested.get()) return false
      paused.set(false)
      synchronized(outputLock) { audioOutput?.start() }
      signalStateChanged()
      return true
    }

    fun seekTo(positionMs: Long) {
      pendingSeekMs.set(positionMs.coerceAtLeast(0L))
      synchronized(outputLock) { audioOutput?.flush() }
      signalStateChanged()
    }

    fun setSpeed(speed: Float) {
      targetSpeed.set(speed)
      signalStateChanged()
    }

    fun cancel() {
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
      var filterPipeline: AudioFilterPipeline? = null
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
          throw IllegalStateException(
            "avcodec_parameters_to_context failed with code $paramsResult"
          )
        }
        codecContext.pkt_timebase(timeBase)

        val openCodecResult = avcodec.avcodec_open2(codecContext, codec, null as AVDictionary?)
        if (openCodecResult < 0) {
          throw IllegalStateException("avcodec_open2 failed with code $openCodecResult")
        }

        if (stopRequested.get()) return

        localOutput =
          audioOutputFactory.open(
            sampleRate = OUTPUT_SAMPLE_RATE,
            channels = OUTPUT_CHANNELS,
            bitsPerSample = OUTPUT_BITS_PER_SAMPLE,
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
                  createFilterPipeline(decodedFrame, desiredSpeed).also {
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
                val bufferedOutputMs = bufferedBytes * 1000.0 / OUTPUT_BYTES_PER_SECOND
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
          avformat.av_seek_frame(
            formatContext,
            streamIndex,
            targetPts,
            avformat.AVSEEK_FLAG_BACKWARD,
          )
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
      filterPipeline: AudioFilterPipeline?,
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

    private fun createFilterPipeline(frame: AVFrame, speed: Float): AudioFilterPipeline {
      val graph =
        avfilter.avfilter_graph_alloc()
          ?: throw IllegalStateException("Failed to allocate AVFilterGraph")
      var outputs: AVFilterInOut? = null
      var inputs: AVFilterInOut? = null
      val chLayout = AVChannelLayout()
      val chLayoutBuf = BytePointer(64L)

      try {
        val srcLayout = frame.ch_layout()
        if (srcLayout.order() == avutil.AV_CHANNEL_ORDER_UNSPEC) {
          avutil.av_channel_layout_default(chLayout, srcLayout.nb_channels().coerceAtLeast(1))
        } else {
          avutil.av_channel_layout_copy(chLayout, srcLayout)
        }
        avutil.av_channel_layout_describe(chLayout, chLayoutBuf, 64L)
        val layoutDesc = chLayoutBuf.string.ifBlank { "stereo" }

        val sampleRate = frame.sample_rate().coerceAtLeast(1)
        val sampleFmtName = avutil.av_get_sample_fmt_name(frame.format())?.string ?: "fltp"
        val abufferArgs =
          "time_base=1/$sampleRate:sample_rate=$sampleRate:sample_fmt=$sampleFmtName:channel_layout=$layoutDesc"

        val abuffer =
          avfilter.avfilter_get_by_name("abuffer")
            ?: throw IllegalStateException("FFmpeg abuffer filter not found")
        val abuffersink =
          avfilter.avfilter_get_by_name("abuffersink")
            ?: throw IllegalStateException("FFmpeg abuffersink filter not found")

        val bufferSrcCtx = AVFilterContext()
        val srcResult =
          avfilter.avfilter_graph_create_filter(
            bufferSrcCtx,
            abuffer,
            "in",
            abufferArgs,
            null,
            graph,
          )
        if (srcResult < 0) {
          throw IllegalStateException("Failed to create abuffer filter: $srcResult ($abufferArgs)")
        }

        val bufferSinkCtx = AVFilterContext()
        val sinkResult =
          avfilter.avfilter_graph_create_filter(
            bufferSinkCtx,
            abuffersink,
            "out",
            null,
            null,
            graph,
          )
        if (sinkResult < 0) {
          throw IllegalStateException("Failed to create abuffersink filter: $sinkResult")
        }

        outputs = avfilter.avfilter_inout_alloc()
        inputs = avfilter.avfilter_inout_alloc()

        outputs.name(BytePointer("in").use { avutil.av_strdup(it) })
        outputs.filter_ctx(bufferSrcCtx)
        outputs.pad_idx(0)
        outputs.next(null)

        inputs.name(BytePointer("out").use { avutil.av_strdup(it) })
        inputs.filter_ctx(bufferSinkCtx)
        inputs.pad_idx(0)
        inputs.next(null)

        val filterDesc = buildFilterDescription(speed)
        val parseResult =
          avfilter.avfilter_graph_parse_ptr(graph, filterDesc, inputs, outputs, null)
        if (parseResult < 0) {
          throw IllegalStateException("avfilter_graph_parse_ptr failed: $parseResult ($filterDesc)")
        }

        val configResult = avfilter.avfilter_graph_config(graph, null)
        if (configResult < 0) {
          throw IllegalStateException("avfilter_graph_config failed: $configResult")
        }

        return AudioFilterPipeline(graph, bufferSrcCtx, bufferSinkCtx)
      } catch (e: Throwable) {
        avfilter.avfilter_graph_free(graph)
        throw e
      } finally {
        if (outputs != null && !outputs.isNull) {
          avfilter.avfilter_inout_free(outputs)
        }
        if (inputs != null && !inputs.isNull) {
          avfilter.avfilter_inout_free(inputs)
        }
        avutil.av_channel_layout_uninit(chLayout)
        chLayout.close()
        chLayoutBuf.close()
      }
    }

    private fun writeFilteredFrame(frame: AVFrame, output: AudioOutput, reusableBuffer: ByteArray) {
      val sampleCount = frame.nb_samples()
      if (sampleCount <= 0) return

      val byteCount = sampleCount * OUTPUT_CHANNELS * (OUTPUT_BITS_PER_SAMPLE / 8)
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
        // Wait for buffer headroom before writing so pause/stop/seek never stall inside write().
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
  }

  private class AudioFilterPipeline(
    val graph: AVFilterGraph,
    val bufferSrcCtx: AVFilterContext,
    val bufferSinkCtx: AVFilterContext,
  ) : AutoCloseable {
    override fun close() {
      if (!graph.isNull) {
        avfilter.avfilter_graph_free(graph)
      }
    }
  }
}
