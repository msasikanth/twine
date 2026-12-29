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
import dev.sasikanth.rss.reader.media.tts.SpeechSynthesizer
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
import java.util.concurrent.atomic.AtomicLong
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine
import kotlin.coroutines.cancellation.CancellationException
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
import org.bytedeco.ffmpeg.global.avcodec
import org.bytedeco.ffmpeg.global.avfilter
import org.bytedeco.ffmpeg.global.avformat
import org.bytedeco.ffmpeg.global.avutil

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

internal interface JvmAudioSession {
  fun pause()

  fun resume(): Boolean

  fun seekTo(positionMs: Long)

  fun setSpeed(speed: Float)

  fun setVoice(voiceId: Int) {}

  fun cancel()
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

    internal fun buildFilterDescription(speed: Float): String =
      JvmAudioFilterPipeline.buildFilterDescription(speed)
  }

  private val _playbackState = MutableStateFlow(PlaybackState.Idle)
  override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

  private val scope = CoroutineScope(SupervisorJob() + dispatchersProvider.main)

  override val isAvailable: Boolean
    get() = ffmpegAvailable

  override val isSpeechAvailable: Boolean
    get() = speechSynthesizer != null && isSpeechModelReady()

  private val sessionLock = Any()
  private var activeSession: JvmAudioSession? = null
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
          JvmFfmpegPlaybackSession(
            sessionId = sessionId,
            url = resolvedUrl,
            initialPositionMs = startPosition,
            initialSpeed = playbackSpeed,
            audioOutputFactory = audioOutputFactory,
            onStateChanged = { isPlaying, positionMs, durationMs, buffering ->
              if (sessionCounter.get() != sessionId) return@JvmFfmpegPlaybackSession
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
              if (sessionCounter.get() != sessionId) return@JvmFfmpegPlaybackSession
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
      JvmSpeechPlaybackSession(
        sessionId = sessionId,
        segments = cleanSegments,
        initialVoiceId = voiceId,
        initialSpeed = clampedSpeed,
        synthesizer = synthesizer,
        audioOutputFactory = audioOutputFactory,
        onStateChanged = { isPlaying, positionMs, durationMs, buffering, segmentIndex ->
          if (sessionCounter.get() != sessionId) return@JvmSpeechPlaybackSession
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
          if (sessionCounter.get() != sessionId) return@JvmSpeechPlaybackSession
          _playbackState.update { it.copy(isPlaying = false, buffering = false) }
        },
      )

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
        } catch (e: CancellationException) {
          throw e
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
    val clamped =
      speed.coerceIn(
        JvmAudioFilterPipeline.MIN_PLAYBACK_SPEED,
        JvmAudioFilterPipeline.MAX_PLAYBACK_SPEED,
      )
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
}
