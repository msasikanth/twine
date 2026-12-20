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

import dev.sasikanth.rss.reader.media.tts.ArticleTtsModelSpec
import dev.sasikanth.rss.reader.media.tts.SpeechSynthesizer
import dev.sasikanth.rss.reader.media.tts.SpeechTimeline
import dev.sasikanth.rss.reader.media.tts.SynthesizedSpeech
import dev.sasikanth.rss.reader.media.tts.synthesizeNormalizedSegment
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.concurrent.AtomicInt
import kotlin.concurrent.AtomicLong
import kotlin.math.abs
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import kotlinx.cinterop.set
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPlayerNode
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSessionInterruptionOptionKey
import platform.AVFAudio.AVAudioSessionInterruptionOptionShouldResume
import platform.AVFAudio.AVAudioSessionInterruptionTypeBegan
import platform.AVFAudio.AVAudioSessionInterruptionTypeEnded
import platform.AVFAudio.AVAudioSessionInterruptionTypeKey
import platform.AVFAudio.AVAudioSessionRouteChangeNotification
import platform.AVFAudio.AVAudioSessionRouteChangeReasonKey
import platform.AVFAudio.AVAudioSessionRouteChangeReasonOldDeviceUnavailable
import platform.AVFAudio.AVAudioUnitTimePitch
import platform.AVFAudio.setActive
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.darwin.NSObjectProtocol

internal interface SpeechPlaybackController {
  val isPlaying: Boolean
  val isBuffering: Boolean
  val currentPositionMs: Long
  val durationMs: Long
  val speed: Float
  val voiceId: Int
  val currentSegmentIndex: Int

  fun start(
    segments: List<String>,
    voiceId: Int,
    speed: Float,
    onStateChanged: () -> Unit,
    onFinished: () -> Unit,
  )

  fun pause()

  fun resume()

  fun seekTo(positionMs: Long)

  fun setSpeed(speed: Float)

  fun setVoice(voiceId: Int)

  fun stop()
}

@OptIn(ExperimentalForeignApi::class)
internal class IosSpeechPlayer(
  private val dispatchersProvider: DispatchersProvider,
  private val synthesizer: SpeechSynthesizer,
) : SpeechPlaybackController {

  private val scope = CoroutineScope(SupervisorJob() + dispatchersProvider.io)
  private val mainScope = CoroutineScope(SupervisorJob() + dispatchersProvider.main)

  private val audioEngine = AVAudioEngine()
  private val playerNode = AVAudioPlayerNode()
  private val timePitchNode = AVAudioUnitTimePitch()
  private var attachedFormatSampleRate: Int = -1
  private var engineAttached = false

  private var segments: List<String> = emptyList()
  private var segmentDurationsMs: LongArray = LongArray(0)
  private val pcmCache = mutableMapOf<Int, SynthesizedSpeech>()
  private val cacheMutex = Mutex()

  private val generationEpoch = AtomicInt(0)
  private val sessionCounter = AtomicLong(0L)
  private val activeSegmentIndex = AtomicInt(0)

  private var synthJob: Job? = null
  private var playJob: Job? = null
  private var interruptionObserver: NSObjectProtocol? = null
  private var routeChangeObserver: NSObjectProtocol? = null
  private var onStateChangedCallback: (() -> Unit)? = null
  private var onFinishedCallback: (() -> Unit)? = null

  private var _isPlaying = false
  private var _isBuffering = false
  private var _paused = false
  private var _currentPositionMs = 0L
  private var _speed = 1.0f
  private var _voiceId = 0
  private var pendingSeekMs: Long = NO_SEEK
  private var restartCurrentSegment = false

  override val isPlaying: Boolean
    get() = _isPlaying

  override val isBuffering: Boolean
    get() = _isBuffering

  override val currentPositionMs: Long
    get() = _currentPositionMs

  override val durationMs: Long
    get() = segmentDurationsMs.sum()

  override val speed: Float
    get() = _speed

  override val voiceId: Int
    get() = _voiceId

  override val currentSegmentIndex: Int
    get() = activeSegmentIndex.value

  override fun start(
    segments: List<String>,
    voiceId: Int,
    speed: Float,
    onStateChanged: () -> Unit,
    onFinished: () -> Unit,
  ) {
    stop()
    if (segments.isEmpty()) return

    val sessionId = sessionCounter.incrementAndGet()
    this.segments = segments
    this._voiceId = voiceId
    this._speed =
      speed.coerceIn(ArticleTtsModelSpec.MIN_SPEECH_SPEED, ArticleTtsModelSpec.MAX_SPEECH_SPEED)
    this.timePitchNode.rate = this._speed
    this.timePitchNode.pitch = 0.0f
    this.segmentDurationsMs =
      LongArray(segments.size) { i -> SpeechTimeline.estimateSpeechDurationMs(segments[i], 1.0f) }
    this._currentPositionMs = 0L
    this._paused = false
    this._isPlaying = true
    this._isBuffering = true
    this.pendingSeekMs = NO_SEEK
    this.restartCurrentSegment = false
    this.activeSegmentIndex.value = 0
    this.onStateChangedCallback = onStateChanged
    this.onFinishedCallback = onFinished

    activateAudioSession()
    registerObservers()
    onStateChanged()

    synthJob = scope.launch { runSynthesizer(sessionId) }
    playJob = scope.launch { runPlayback(sessionId) }
  }

  override fun pause() {
    _paused = true
    _isPlaying = false
    _isBuffering = false
    if (engineAttached) {
      playerNode.pause()
    }
    notifyStateChanged()
  }

  override fun resume() {
    if (segments.isEmpty()) return
    _paused = false
    _isPlaying = true
    activateAudioSession()
    if (engineAttached) {
      if (!audioEngine.running) {
        runCatching { audioEngine.startAndReturnError(null) }
      }
      playerNode.play()
    }
    notifyStateChanged()
  }

  override fun seekTo(positionMs: Long) {
    val clamped = positionMs.coerceIn(0L, durationMs)
    pendingSeekMs = clamped
    _currentPositionMs = clamped
    if (engineAttached) {
      playerNode.stop()
      timePitchNode.reset()
      if (!_paused) {
        playerNode.play()
      }
    }
    notifyStateChanged()
  }

  override fun setSpeed(speed: Float) {
    val clamped =
      speed.coerceIn(ArticleTtsModelSpec.MIN_SPEECH_SPEED, ArticleTtsModelSpec.MAX_SPEECH_SPEED)
    if (abs(_speed - clamped) < 0.001f) return
    _speed = clamped
    timePitchNode.rate = clamped
    notifyStateChanged()
  }

  override fun setVoice(voiceId: Int) {
    if (_voiceId == voiceId) return
    _voiceId = voiceId
    resetCacheForVoiceChange()
  }

  override fun stop() {
    sessionCounter.incrementAndGet()
    generationEpoch.incrementAndGet()
    synthJob?.cancel()
    synthJob = null
    playJob?.cancel()
    playJob = null
    unregisterObservers()
    if (engineAttached) {
      playerNode.stop()
      timePitchNode.reset()
      audioEngine.stop()
    }
    segments = emptyList()
    segmentDurationsMs = LongArray(0)
    _isPlaying = false
    _isBuffering = false
    _paused = false
    _currentPositionMs = 0L
    activeSegmentIndex.value = 0
    pendingSeekMs = NO_SEEK
    restartCurrentSegment = false
    onStateChangedCallback = null
    onFinishedCallback = null
  }

  private fun resetCacheForVoiceChange() {
    generationEpoch.incrementAndGet()
    scope.launch {
      cacheMutex.withLock { pcmCache.clear() }
      segmentDurationsMs =
        LongArray(segments.size) { i -> SpeechTimeline.estimateSpeechDurationMs(segments[i], 1.0f) }
      restartCurrentSegment = true
      if (engineAttached) {
        playerNode.stop()
        timePitchNode.reset()
        if (!_paused) {
          playerNode.play()
        }
      }
      notifyStateChanged()
    }
  }

  private suspend fun runSynthesizer(sessionId: Long) {
    while (sessionCounter.value == sessionId) {
      val epoch = generationEpoch.value
      val currentSegments = segments
      if (currentSegments.isEmpty()) break

      val startIndex = activeSegmentIndex.value.coerceIn(0, currentSegments.lastIndex)
      val endIndex = (startIndex + LOOKAHEAD_SEGMENTS).coerceAtMost(currentSegments.lastIndex)

      val targetIndex =
        cacheMutex.withLock {
          (startIndex..endIndex).firstOrNull { !pcmCache.containsKey(it) } ?: -1
        }

      if (targetIndex == -1) {
        delay(80L)
        continue
      }

      val targetVoice = _voiceId
      val text = currentSegments[targetIndex]
      val shouldContinue = {
        sessionCounter.value == sessionId &&
          generationEpoch.value == epoch &&
          targetIndex >= activeSegmentIndex.value &&
          targetIndex <= activeSegmentIndex.value + LOOKAHEAD_SEGMENTS
      }

      val audio =
        runCatching {
            synthesizer.synthesizeNormalizedSegment(
              text = text,
              voiceId = targetVoice,
              shouldContinue = shouldContinue,
            )
          }
          .getOrNull()

      if (sessionCounter.value != sessionId || generationEpoch.value != epoch) {
        continue
      }

      if (audio != null && audio.pcm16Le.isNotEmpty() && audio.sampleRate > 0) {
        val durationMs = SpeechTimeline.pcm16MonoDurationMs(audio.pcm16Le.size, audio.sampleRate)
        cacheMutex.withLock { pcmCache[targetIndex] = audio }
        if (targetIndex in segmentDurationsMs.indices) {
          segmentDurationsMs[targetIndex] = durationMs
        }
        notifyStateChanged()
      } else if (shouldContinue()) {
        cacheMutex.withLock { pcmCache[targetIndex] = SynthesizedSpeech(ByteArray(0), 24000) }
        if (targetIndex in segmentDurationsMs.indices) {
          segmentDurationsMs[targetIndex] = 0L
        }
        notifyStateChanged()
      }
    }
  }

  private suspend fun runPlayback(sessionId: Long) {
    var segmentIndex = 0
    var segmentByteOffset = 0
    var finishedNaturally = false

    while (sessionCounter.value == sessionId) {
      val seekTarget = pendingSeekMs
      if (seekTarget != NO_SEEK) {
        pendingSeekMs = NO_SEEK
        val (targetSeg, offsetMs) = mapPositionToSegment(seekTarget)
        segmentIndex = targetSeg
        activeSegmentIndex.value = segmentIndex
        val cached = cacheMutex.withLock { pcmCache[segmentIndex] }
        segmentByteOffset =
          if (cached != null && cached.sampleRate > 0) {
            val raw = ((offsetMs / 1000.0) * cached.sampleRate * 2.0).toInt()
            (raw and 1.inv()).coerceIn(0, cached.pcm16Le.size)
          } else {
            0
          }
        _currentPositionMs = seekTarget
        evictBehind(segmentIndex)
        notifyStateChanged()
      }

      if (restartCurrentSegment) {
        restartCurrentSegment = false
        segmentByteOffset = 0
        _currentPositionMs = prefixDurationMs(segmentIndex)
        notifyStateChanged()
      }

      if (segmentIndex >= segments.size) {
        finishedNaturally = sessionCounter.value == sessionId
        break
      }

      if (_paused) {
        _isPlaying = false
        _isBuffering = false
        delay(50L)
        continue
      }

      val audio = cacheMutex.withLock { pcmCache[segmentIndex] }
      if (audio == null) {
        if (!_isBuffering) {
          _isBuffering = true
          _isPlaying = true
          notifyStateChanged()
        }
        delay(40L)
        continue
      }

      if (audio.pcm16Le.isEmpty()) {
        segmentIndex++
        activeSegmentIndex.value = segmentIndex.coerceAtMost(segments.lastIndex)
        segmentByteOffset = 0
        evictBehind(segmentIndex)
        if (segmentIndex < segments.size) {
          notifyStateChanged()
        }
        continue
      }

      val format = ensureAudioEngine(audio.sampleRate) ?: break
      _isBuffering = false
      _isPlaying = true
      notifyStateChanged()

      val bytesPerSecond = audio.sampleRate * 2.0
      val chunkBytes = ((audio.sampleRate / 2) * 2).coerceAtLeast(4096)
      val basePositionMs = prefixDurationMs(segmentIndex)
      var offset = segmentByteOffset.coerceIn(0, audio.pcm16Le.size) and 1.inv()
      val inFlightBuffers = ArrayDeque<CompletableDeferred<Unit>>()

      while (
        offset < audio.pcm16Le.size &&
          sessionCounter.value == sessionId &&
          pendingSeekMs == NO_SEEK &&
          !restartCurrentSegment
      ) {
        if (_paused) {
          segmentByteOffset = offset
          break
        }

        val count = minOf(chunkBytes, audio.pcm16Le.size - offset) and 1.inv()
        if (count <= 0) break

        val sampleCount = count / 2
        val frameCount = sampleCount.toUInt()
        val buffer = AVAudioPCMBuffer(pCMFormat = format, frameCapacity = frameCount)
        buffer.frameLength = frameCount
        val channelPtr = buffer.floatChannelData?.get(0)
        if (channelPtr != null) {
          var byteIdx = offset
          for (s in 0 until sampleCount) {
            val lo = audio.pcm16Le[byteIdx].toInt() and 0xFF
            val hi = audio.pcm16Le[byteIdx + 1].toInt()
            val pcmSample = (hi shl 8) or lo
            channelPtr[s] = pcmSample / 32768.0f
            byteIdx += 2
          }
        }

        val done = CompletableDeferred<Unit>()
        playerNode.scheduleBuffer(buffer) { done.complete(Unit) }
        inFlightBuffers.addLast(done)
        if (!playerNode.playing && !_paused) {
          playerNode.play()
        }

        offset += count
        segmentByteOffset = offset

        if (inFlightBuffers.size >= MAX_IN_FLIGHT_BUFFERS) {
          inFlightBuffers.removeFirst().await()
          val nextPosMs = ((offset / bytesPerSecond) * 1000.0).toLong()
          _currentPositionMs = basePositionMs + nextPosMs.coerceAtLeast(0L)
          notifyStateChanged()
        }
      }

      if (
        sessionCounter.value == sessionId &&
          pendingSeekMs == NO_SEEK &&
          !restartCurrentSegment &&
          !_paused
      ) {
        while (
          inFlightBuffers.isNotEmpty() &&
            sessionCounter.value == sessionId &&
            pendingSeekMs == NO_SEEK &&
            !restartCurrentSegment
        ) {
          inFlightBuffers.removeFirst().await()
        }
      }

      if (
        offset >= audio.pcm16Le.size &&
          sessionCounter.value == sessionId &&
          pendingSeekMs == NO_SEEK &&
          !restartCurrentSegment &&
          !_paused
      ) {
        segmentIndex++
        activeSegmentIndex.value = segmentIndex.coerceAtMost(segments.lastIndex)
        segmentByteOffset = 0
        evictBehind(segmentIndex)
        if (segmentIndex < segments.size) {
          notifyStateChanged()
        }
      }
    }

    if (finishedNaturally) {
      val callback = onFinishedCallback
      mainScope.launch { callback?.invoke() }
    }
  }

  private fun ensureAudioEngine(sampleRate: Int): AVAudioFormat? {
    val format = AVAudioFormat(standardFormatWithSampleRate = sampleRate.toDouble(), channels = 1u)

    if (!engineAttached) {
      audioEngine.attachNode(playerNode)
      audioEngine.attachNode(timePitchNode)
      timePitchNode.rate = _speed
      timePitchNode.pitch = 0.0f
      audioEngine.connect(playerNode, to = timePitchNode, format = format)
      audioEngine.connect(timePitchNode, to = audioEngine.mainMixerNode, format = format)
      engineAttached = true
      attachedFormatSampleRate = sampleRate
    } else if (attachedFormatSampleRate != sampleRate) {
      playerNode.stop()
      timePitchNode.reset()
      audioEngine.stop()
      audioEngine.disconnectNodeOutput(playerNode)
      audioEngine.disconnectNodeOutput(timePitchNode)
      audioEngine.connect(playerNode, to = timePitchNode, format = format)
      audioEngine.connect(timePitchNode, to = audioEngine.mainMixerNode, format = format)
      attachedFormatSampleRate = sampleRate
    }

    if (!audioEngine.running) {
      audioEngine.prepare()
      runCatching { audioEngine.startAndReturnError(null) }
    }
    return format
  }

  private suspend fun evictBehind(currentIndex: Int) {
    val minKeep = (currentIndex - 1).coerceAtLeast(0)
    cacheMutex.withLock {
      val staleKeys = pcmCache.keys.filter { it < minKeep }
      staleKeys.forEach { pcmCache.remove(it) }
    }
  }

  private fun prefixDurationMs(segmentIndex: Int): Long {
    var total = 0L
    for (i in 0 until segmentIndex.coerceIn(0, segmentDurationsMs.size)) {
      total += segmentDurationsMs[i]
    }
    return total
  }

  private fun mapPositionToSegment(positionMs: Long): Pair<Int, Long> {
    var elapsed = 0L
    for (i in segmentDurationsMs.indices) {
      val dur = segmentDurationsMs[i]
      if (positionMs < elapsed + dur || i == segmentDurationsMs.lastIndex) {
        return i to (positionMs - elapsed).coerceIn(0L, dur)
      }
      elapsed += dur
    }
    return 0 to 0L
  }

  private fun activateAudioSession() {
    runCatching {
      val session = AVAudioSession.sharedInstance()
      if (session.category != AVAudioSessionCategoryPlayback) {
        session.setCategory(AVAudioSessionCategoryPlayback, null)
      }
      session.setActive(true, null)
    }
  }

  private fun registerObservers() {
    val center = NSNotificationCenter.defaultCenter
    if (interruptionObserver == null) {
      interruptionObserver =
        center.addObserverForName(AVAudioSessionInterruptionNotification, null, null) { notification
          ->
          val info = notification?.userInfo ?: return@addObserverForName
          val type = (info[AVAudioSessionInterruptionTypeKey] as? NSNumber)?.unsignedLongLongValue
          when (type) {
            AVAudioSessionInterruptionTypeBegan -> {
              if (_isPlaying) {
                mainScope.launch { pause() }
              }
            }
            AVAudioSessionInterruptionTypeEnded -> {
              val options =
                (info[AVAudioSessionInterruptionOptionKey] as? NSNumber)?.unsignedLongLongValue
                  ?: 0uL
              if (options and AVAudioSessionInterruptionOptionShouldResume != 0uL && _paused) {
                mainScope.launch { resume() }
              }
            }
          }
        }
    }
    if (routeChangeObserver == null) {
      routeChangeObserver =
        center.addObserverForName(AVAudioSessionRouteChangeNotification, null, null) { notification
          ->
          val info = notification?.userInfo ?: return@addObserverForName
          val reason =
            (info[AVAudioSessionRouteChangeReasonKey] as? NSNumber)?.unsignedLongLongValue
          if (reason == AVAudioSessionRouteChangeReasonOldDeviceUnavailable && _isPlaying) {
            mainScope.launch { pause() }
          }
        }
    }
  }

  private fun unregisterObservers() {
    val center = NSNotificationCenter.defaultCenter
    interruptionObserver?.let {
      center.removeObserver(it)
      interruptionObserver = null
    }
    routeChangeObserver?.let {
      center.removeObserver(it)
      routeChangeObserver = null
    }
  }

  private fun notifyStateChanged() {
    val callback = onStateChangedCallback ?: return
    mainScope.launch { callback() }
  }

  companion object {
    private const val LOOKAHEAD_SEGMENTS = 2
    private const val MAX_IN_FLIGHT_BUFFERS = 2
    private const val NO_SEEK = -1L
  }
}
