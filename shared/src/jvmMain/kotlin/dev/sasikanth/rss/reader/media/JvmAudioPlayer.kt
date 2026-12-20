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
import dev.sasikanth.rss.reader.media.tts.JvmArticleTtsManager
import dev.sasikanth.rss.reader.media.tts.JvmSherpaTtsEngine
import dev.sasikanth.rss.reader.media.tts.SpeechActiveWindowMs
import dev.sasikanth.rss.reader.media.tts.SpeechSynthesizer
import dev.sasikanth.rss.reader.media.tts.SpeechTimeline
import dev.sasikanth.rss.reader.media.tts.SynthesizedSpeech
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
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
  private val speechSynthesizer: SpeechSynthesizer? = null,
  private val isSpeechModelReady: () -> Boolean = { false },
  registerBeforeDeleteHook: ((() -> Unit) -> Unit)? = null,
  private val audioOutputFactory: AudioOutputFactory,
) : AudioPlayer {

  @Inject
  constructor(
    dispatchersProvider: DispatchersProvider,
    httpClient: HttpClient,
    audioDownloadRepository: AudioDownloadRepository,
    articleTtsManager: JvmArticleTtsManager,
    sherpaTtsEngine: JvmSherpaTtsEngine,
  ) : this(
    dispatchersProvider = dispatchersProvider,
    httpClient = httpClient,
    resolveLocalAudioFilePath = { postId, url ->
      audioDownloadRepository.completedLocalFilePath(postId = postId, audioUrl = url)
    },
    audioOutputFactory = JavaSoundAudioOutputFactory(),
    speechSynthesizer = sherpaTtsEngine,
    isSpeechModelReady = { articleTtsManager.installedModelDir() != null },
    registerBeforeDeleteHook = { hook -> articleTtsManager.addBeforeDeleteHook(hook) },
  )

  init {
    registerBeforeDeleteHook?.invoke {
      if (_playbackState.value.isSpeech) {
        stop()
      }
    }
  }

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

  override val isSpeechAvailable: Boolean
    get() = speechSynthesizer != null && isSpeechModelReady()

  private val sessionLock = Any()
  private var activeSession: ActiveSession? = null
  private val sessionCounter = AtomicLong(0L)
  private var resolveJob: Job? = null
  private var playingUrl: String? = null
  private var playingPostId: String? = null
  private var playingTitle: String? = null
  private var playingArtist: String? = null
  private var playingCoverUrl: String? = null
  private var playingIsSpeech: Boolean = false
  private var playingSpeechVoiceId: Int? = null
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
    playingIsSpeech = false
    playingSpeechVoiceId = null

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
        isSpeech = false,
        speechVoiceId = null,
        speechSegmentIndex = null,
        speechSegmentPositionMs = 0L,
        speechSegmentDurationMs = 0L,
        speechSegmentSpeechStartMs = 0L,
        speechSegmentSpeechEndMs = 0L,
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
                  isSpeech = playingIsSpeech,
                  speechVoiceId = playingSpeechVoiceId,
                  speechSegmentIndex = null,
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

  override fun playSpeech(
    postId: String,
    title: String,
    artist: String,
    coverUrl: String?,
    segments: List<String>,
    voiceId: Int,
  ) {
    val synthesizer = speechSynthesizer ?: return
    val cleanSegments = segments.map { it.trim() }.filter { it.isNotBlank() }
    if (cleanSegments.isEmpty() || !isSpeechAvailable) return

    val sessionId = sessionCounter.incrementAndGet()
    resolveJob?.cancel()
    resolveJob = null
    synchronized(sessionLock) {
      activeSession?.cancel()
      activeSession = null
    }

    val clampedSpeed = playbackSpeed.coerceIn(0.5f, 2.0f)
    playbackSpeed = clampedSpeed
    playingUrl = null
    playingPostId = postId
    playingTitle = title
    playingArtist = artist
    playingCoverUrl = coverUrl
    playingIsSpeech = true
    playingSpeechVoiceId = voiceId

    val session =
      SpeechPlaybackSession(
        sessionId = sessionId,
        segments = cleanSegments,
        initialVoiceId = voiceId,
        initialSpeed = clampedSpeed,
        synthesizer = synthesizer,
        audioOutputFactory = audioOutputFactory,
        onStateChanged = {
          isPlaying,
          positionMs,
          durationMs,
          buffering,
          segmentIndex,
          segmentPositionMs,
          segmentDurationMs,
          speechStartMs,
          speechEndMs ->
          if (sessionCounter.get() != sessionId) return@SpeechPlaybackSession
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
              isSpeech = true,
              speechVoiceId = playingSpeechVoiceId,
              speechSegmentIndex = segmentIndex,
              speechSegmentPositionMs = segmentPositionMs,
              speechSegmentDurationMs = segmentDurationMs,
              speechSegmentSpeechStartMs = speechStartMs,
              speechSegmentSpeechEndMs = speechEndMs,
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
          Logger.e(error) { "Speech playback failed for post=$postId" }
          if (sessionCounter.get() != sessionId) return@SpeechPlaybackSession
          _playbackState.update { it.copy(isPlaying = false, buffering = false) }
        },
      )

    val initialSegWindow = session.segmentWindowFor(0)
    _playbackState.update {
      it.copy(
        isPlaying = false,
        currentPosition = 0L,
        duration = session.estimatedTotalDurationMs(),
        playingUrl = null,
        playingPostId = postId,
        title = title,
        artist = artist,
        coverUrl = coverUrl,
        buffering = true,
        playbackSpeed = clampedSpeed,
        sleepTimerRemaining = sleepTimerRemainingMillis,
        selectedSleepTimerOption = selectedSleepTimerOption,
        isSpeech = true,
        speechVoiceId = voiceId,
        speechSegmentIndex = 0,
        speechSegmentPositionMs = 0L,
        speechSegmentDurationMs = initialSegWindow.totalDurationMs,
        speechSegmentSpeechStartMs = initialSegWindow.startMs,
        speechSegmentSpeechEndMs = initialSegWindow.endMs,
      )
    }

    synchronized(sessionLock) {
      if (sessionCounter.get() != sessionId) return
      activeSession = session
    }
    session.start()
  }

  override fun setSpeechVoice(voiceId: Int) {
    val active = synchronized(sessionLock) { activeSession }
    if (playingIsSpeech && active != null) {
      playingSpeechVoiceId = voiceId
      active.setVoice(voiceId)
      _playbackState.update { if (it.isSpeech) it.copy(speechVoiceId = voiceId) else it }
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
    playingIsSpeech = false
    playingSpeechVoiceId = null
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

  private interface ActiveSession {
    fun pause()

    fun resume(): Boolean

    fun seekTo(positionMs: Long)

    fun setSpeed(speed: Float)

    fun setVoice(voiceId: Int) {}

    fun cancel()
  }

  private class SpeechPlaybackSession(
    private val sessionId: Long,
    private val segments: List<String>,
    initialVoiceId: Int,
    initialSpeed: Float,
    private val synthesizer: SpeechSynthesizer,
    private val audioOutputFactory: AudioOutputFactory,
    private val onStateChanged:
      (
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long,
        buffering: Boolean,
        segmentIndex: Int,
        segmentPositionMs: Long,
        segmentDurationMs: Long,
        speechStartMs: Long,
        speechEndMs: Long,
      ) -> Unit,
    private val onFinished: () -> Unit,
    private val onError: (Throwable) -> Unit,
  ) : ActiveSession {

    private val stopRequested = AtomicBoolean(false)
    private val paused = AtomicBoolean(false)
    private val pendingSeekMs = AtomicLong(NO_SEEK)
    private val generationEpoch = AtomicInteger(0)
    private val currentSegmentIndex = AtomicInteger(0)
    private val targetSpeed = AtomicReference(initialSpeed.coerceIn(0.5f, 2.0f))
    private val targetVoiceId = AtomicInteger(initialVoiceId)
    private val restartCurrentSegment = AtomicBoolean(false)

    private val pcmCache = ConcurrentHashMap<Int, SynthesizedSpeech>()
    private val segmentSpeechWindows = ConcurrentHashMap<Int, SpeechActiveWindowMs>()
    private val segmentDurationsMs =
      LongArray(segments.size) { i -> estimateDurationMs(segments[i], initialSpeed) }
    private val durationLock = Any()

    private val stateLock = ReentrantLock()
    private val stateChanged = stateLock.newCondition()
    private val outputLock = Any()
    @Volatile private var audioOutput: AudioOutput? = null
    @Volatile private var currentPositionMs: Long = 0L
    @Volatile private var currentSegmentPositionMs: Long = 0L

    private var synthThread: Thread? = null
    private var playThread: Thread? = null

    fun estimatedTotalDurationMs(): Long = synchronized(durationLock) { segmentDurationsMs.sum() }

    fun segmentWindowFor(index: Int): SpeechActiveWindowMs {
      val clamped = index.coerceIn(0, segments.lastIndex)
      segmentSpeechWindows[clamped]?.let {
        return it
      }
      val dur = synchronized(durationLock) { segmentDurationsMs[clamped] }
      return SpeechActiveWindowMs(startMs = 0L, endMs = dur, totalDurationMs = dur)
    }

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
      resetSynthesisCache(clamped)
    }

    override fun setVoice(voiceId: Int) {
      if (targetVoiceId.getAndSet(voiceId) == voiceId) return
      resetSynthesisCache(targetSpeed.get())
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

    private fun resetSynthesisCache(speed: Float) {
      generationEpoch.incrementAndGet()
      pcmCache.clear()
      segmentSpeechWindows.clear()
      synchronized(durationLock) {
        for (i in segments.indices) {
          segmentDurationsMs[i] = estimateDurationMs(segments[i], speed)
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

        val speed = targetSpeed.get()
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
            synthesizer.synthesize(
              text = text,
              voiceId = voiceId,
              speed = speed,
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
          val window = SpeechTimeline.detectActiveSpeechWindow(audio.pcm16Le, audio.sampleRate)
          pcmCache[targetIndex] = audio
          segmentSpeechWindows[targetIndex] = window
          synchronized(durationLock) { segmentDurationsMs[targetIndex] = window.totalDurationMs }
          signalStateChanged()
        } else if (shouldContinue()) {
          // Empty synthesis output: insert brief silence so playback can advance.
          val sampleRate = 24000
          pcmCache[targetIndex] = SynthesizedSpeech(ByteArray(0), sampleRate)
          segmentSpeechWindows[targetIndex] = SpeechActiveWindowMs(0L, 0L, 0L)
          synchronized(durationLock) { segmentDurationsMs[targetIndex] = 0L }
          signalStateChanged()
        }
      }
    }

    private fun runPlayback() {
      var localOutput: AudioOutput? = null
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
            currentPositionMs = seekTarget
            currentSegmentPositionMs = offsetMs
            evictBehind(segmentIndex)
            val clampedSeg = segmentIndex.coerceIn(0, segments.lastIndex)
            val window = segmentWindowFor(clampedSeg)
            onStateChanged(
              !paused.get(),
              currentPositionMs,
              estimatedTotalDurationMs(),
              pcmCache[segmentIndex] == null,
              clampedSeg,
              currentSegmentPositionMs.coerceIn(0L, window.totalDurationMs),
              window.totalDurationMs,
              window.startMs,
              window.endMs,
            )
            signalStateChanged()
          }

          if (restartCurrentSegment.getAndSet(false)) {
            segmentByteOffset = 0
            currentSegmentPositionMs = 0L
            currentPositionMs = prefixDurationMs(segmentIndex)
            signalStateChanged()
          }

          if (segmentIndex >= segments.size) {
            localOutput?.drain()
            finishedNaturally = !stopRequested.get()
            break
          }

          if (paused.get()) {
            val clampedSeg = segmentIndex.coerceIn(0, segments.lastIndex)
            val window = segmentWindowFor(clampedSeg)
            onStateChanged(
              false,
              currentPositionMs,
              estimatedTotalDurationMs(),
              false,
              clampedSeg,
              currentSegmentPositionMs.coerceIn(0L, window.totalDurationMs),
              window.totalDurationMs,
              window.startMs,
              window.endMs,
            )
            waitWhileIdle()
            continue
          }

          val audio = pcmCache[segmentIndex]
          if (audio == null) {
            val clampedSeg = segmentIndex.coerceIn(0, segments.lastIndex)
            val window = segmentWindowFor(clampedSeg)
            onStateChanged(
              false,
              currentPositionMs,
              estimatedTotalDurationMs(),
              true,
              clampedSeg,
              currentSegmentPositionMs.coerceIn(0L, window.totalDurationMs),
              window.totalDurationMs,
              window.startMs,
              window.endMs,
            )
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
            currentSegmentPositionMs = 0L
            evictBehind(segmentIndex)
            if (segmentIndex < segments.size) {
              val window = segmentWindowFor(segmentIndex)
              onStateChanged(
                !paused.get(),
                prefixDurationMs(segmentIndex),
                estimatedTotalDurationMs(),
                pcmCache[segmentIndex] == null,
                segmentIndex,
                0L,
                window.totalDurationMs,
                window.startMs,
                window.endMs,
              )
            }
            signalStateChanged()
            continue
          }

          if (localOutput == null || openSampleRate != audio.sampleRate) {
            localOutput?.close()
            localOutput = audioOutputFactory.open(audio.sampleRate, 1, 16)
            openSampleRate = audio.sampleRate
            synchronized(outputLock) {
              audioOutput = localOutput
              if (paused.get()) {
                localOutput.pause()
              }
            }
          }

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
              val window = segmentWindowFor(clampedSeg)
              onStateChanged(
                false,
                currentPositionMs,
                estimatedTotalDurationMs(),
                false,
                clampedSeg,
                currentSegmentPositionMs.coerceIn(0L, window.totalDurationMs),
                window.totalDurationMs,
                window.startMs,
                window.endMs,
              )
              waitWhileIdle()
              break
            }

            val chunkSize = minOf(WRITE_CHUNK_BYTES, audio.pcm16Le.size - offset)
            if (
              localOutput.bufferSizeBytes >= chunkSize && localOutput.availableBytes() < chunkSize
            ) {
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
                    return
                  }
                }
              }
              continue
            }

            localOutput.write(audio.pcm16Le, offset, chunkSize)
            offset += chunkSize
            segmentByteOffset = offset
            val queuedBytes =
              (localOutput.bufferSizeBytes - localOutput.availableBytes()).coerceIn(
                0,
                localOutput.bufferSizeBytes,
              )
            val audibleOffset = (offset - queuedBytes).coerceAtLeast(0)
            val segmentPositionMs = ((audibleOffset / bytesPerSecond) * 1000.0).roundToLong()
            val clampedSeg = segmentIndex.coerceIn(0, segments.lastIndex)
            val window = segmentWindowFor(clampedSeg)
            currentSegmentPositionMs = segmentPositionMs.coerceIn(0L, window.totalDurationMs)
            currentPositionMs = basePositionMs + currentSegmentPositionMs
            onStateChanged(
              true,
              currentPositionMs,
              estimatedTotalDurationMs(),
              false,
              clampedSeg,
              currentSegmentPositionMs,
              window.totalDurationMs,
              window.startMs,
              window.endMs,
            )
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
            currentSegmentPositionMs = 0L
            evictBehind(segmentIndex)
            if (segmentIndex < segments.size) {
              val window = segmentWindowFor(segmentIndex)
              onStateChanged(
                !paused.get(),
                prefixDurationMs(segmentIndex),
                estimatedTotalDurationMs(),
                pcmCache[segmentIndex] == null,
                segmentIndex,
                0L,
                window.totalDurationMs,
                window.startMs,
                window.endMs,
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

    private fun evictBehind(currentIndex: Int) {
      val minKeep = (currentIndex - 1).coerceAtLeast(0)
      pcmCache.keys.forEach { key ->
        if (key < minKeep) {
          pcmCache.remove(key)
          segmentSpeechWindows.remove(key)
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
      private const val LOOKAHEAD_SEGMENTS = 2

      private fun estimateDurationMs(text: String, speed: Float): Long {
        val safeSpeed = speed.coerceIn(0.5f, 2.0f)
        return ((text.length / 13.0) * 1000.0 / safeSpeed).roundToLong().coerceAtLeast(800L)
      }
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
  ) : ActiveSession {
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
