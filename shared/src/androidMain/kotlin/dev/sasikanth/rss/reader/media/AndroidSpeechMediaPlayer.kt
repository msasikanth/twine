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

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes as AndroidAudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.PlaybackParams
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dev.sasikanth.rss.reader.data.repository.AudioSeekDuration
import dev.sasikanth.rss.reader.media.tts.ArticleTtsModelSpec
import dev.sasikanth.rss.reader.media.tts.SpeechSynthesizer
import dev.sasikanth.rss.reader.media.tts.SpeechTimeline
import dev.sasikanth.rss.reader.media.tts.SynthesizedSpeech
import dev.sasikanth.rss.reader.media.tts.computeDrainBudgetMs
import dev.sasikanth.rss.reader.media.tts.selectNextSynthesisSegment
import dev.sasikanth.rss.reader.media.tts.synthesizeNormalizedSegment
import dev.sasikanth.rss.reader.media.tts.unplayedAudioFrames
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.abs
import kotlin.math.roundToLong

@OptIn(UnstableApi::class)
internal class AndroidSpeechMediaPlayer(
  private val context: Context,
  private val synthesizer: SpeechSynthesizer,
  initialSeekBackIncrementMs: Long = AudioSeekDuration.Default.millis,
  initialSeekForwardIncrementMs: Long = AudioSeekDuration.Default.millis,
  private val onPlaybackFinished: () -> Unit = {},
) : SimpleBasePlayer(Looper.getMainLooper()) {

  private val mainHandler = Handler(Looper.getMainLooper())
  private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
  private val androidAudioAttributes =
    AndroidAudioAttributes.Builder()
      .setUsage(AndroidAudioAttributes.USAGE_MEDIA)
      .setContentType(AndroidAudioAttributes.CONTENT_TYPE_SPEECH)
      .build()
  private val media3AudioAttributes =
    AudioAttributes.Builder()
      .setUsage(C.USAGE_MEDIA)
      .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
      .build()
  private val availableCommands =
    Player.Commands.Builder()
      .addAll(
        Player.COMMAND_PREPARE,
        Player.COMMAND_PLAY_PAUSE,
        Player.COMMAND_STOP,
        Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
        Player.COMMAND_SEEK_BACK,
        Player.COMMAND_SEEK_FORWARD,
        Player.COMMAND_SET_SPEED_AND_PITCH,
        Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
        Player.COMMAND_GET_TIMELINE,
        Player.COMMAND_GET_METADATA,
        Player.COMMAND_GET_AUDIO_ATTRIBUTES,
      )
      .build()

  private val audioFocusListener =
    AudioManager.OnAudioFocusChangeListener { change ->
      when (change) {
        AudioManager.AUDIOFOCUS_LOSS,
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT,
        AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
          mainHandler.post { pauseInternal(abandonFocus = change == AudioManager.AUDIOFOCUS_LOSS) }
        }
      }
    }
  private val audioFocusRequest =
    AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
      .setAudioAttributes(androidAudioAttributes)
      .setOnAudioFocusChangeListener(audioFocusListener, mainHandler)
      .build()
  private var noisyReceiverRegistered = false
  private val becomingNoisyReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
          pauseInternal(abandonFocus = false)
        }
      }
    }

  private val sessionCounter = AtomicLong(0L)
  private var activeSession: SpeechSession? = null

  @Volatile private var currentPostId: String? = null
  @Volatile private var currentTitle: String? = null
  @Volatile private var currentArtist: String? = null
  @Volatile private var currentCoverUrl: String? = null
  @Volatile private var currentVoiceId: Int = 0
  @Volatile private var currentSpeechSegmentIndex: Int = 0
  @Volatile private var currentSpeed: Float = 1.0f
  @Volatile private var currentPositionMs: Long = 0L
  @Volatile private var currentDurationMs: Long = 0L
  @Volatile private var currentPlaybackState: Int = Player.STATE_IDLE
  @Volatile private var currentPlayWhenReady: Boolean = false
  @Volatile private var seekBackIncrementMs: Long = initialSeekBackIncrementMs
  @Volatile private var seekForwardIncrementMs: Long = initialSeekForwardIncrementMs
  @Volatile private var lastInvalidateElapsedMs: Long = 0L
  private val invalidatePending = AtomicBoolean(false)

  fun startSpeech(
    postId: String,
    title: String,
    artist: String,
    coverUrl: String?,
    segments: List<String>,
    voiceId: Int,
    speed: Float = currentSpeed,
  ) {
    stopSpeech()
    if (segments.isEmpty()) return

    val clampedSpeed =
      speed.coerceIn(ArticleTtsModelSpec.MIN_SPEECH_SPEED, ArticleTtsModelSpec.MAX_SPEECH_SPEED)
    val sessionId = sessionCounter.incrementAndGet()
    currentPostId = postId
    currentTitle = title
    currentArtist = artist
    currentCoverUrl = coverUrl
    currentVoiceId = voiceId
    currentSpeechSegmentIndex = 0
    currentSpeed = clampedSpeed
    currentPositionMs = 0L
    currentPlayWhenReady = true
    currentPlaybackState = Player.STATE_BUFFERING
    MediaServiceDependencies.speechPlaybackState.value =
      AndroidSpeechPlaybackState(postId = postId, segmentIndex = 0, voiceId = voiceId)

    requestAudioFocus()
    registerNoisyReceiver()

    val session =
      SpeechSession(
        sessionId = sessionId,
        segments = segments,
        initialVoiceId = voiceId,
        initialSpeed = clampedSpeed,
        synthesizer = synthesizer,
        audioAttributes = androidAudioAttributes,
        onStateChanged = { isPlaying, positionMs, durationMs, buffering, segmentIndex ->
          if (sessionCounter.get() != sessionId) return@SpeechSession
          val prevState = currentPlaybackState
          val prevSegment = currentSpeechSegmentIndex
          currentPositionMs = positionMs
          currentDurationMs = durationMs
          currentSpeechSegmentIndex = segmentIndex
          currentPlaybackState =
            when {
              buffering -> Player.STATE_BUFFERING
              isPlaying -> Player.STATE_READY
              else -> Player.STATE_READY
            }
          MediaServiceDependencies.speechPlaybackState.value =
            AndroidSpeechPlaybackState(
              postId = postId,
              segmentIndex = segmentIndex,
              voiceId = currentVoiceId,
            )
          val stateChanged = prevState != currentPlaybackState
          val segmentChanged = prevSegment != segmentIndex
          scheduleInvalidateState(immediate = stateChanged || segmentChanged)
        },
        onFinished = {
          mainHandler.post {
            if (sessionCounter.get() != sessionId) return@post
            activeSession = null
            currentPlayWhenReady = false
            currentPlaybackState = Player.STATE_ENDED
            MediaServiceDependencies.speechPlaybackState.value = null
            unregisterNoisyReceiver()
            abandonAudioFocus()
            scheduleInvalidateState(immediate = true)
            onPlaybackFinished()
          }
        },
        onError = {
          mainHandler.post {
            if (sessionCounter.get() != sessionId) return@post
            activeSession = null
            currentPlayWhenReady = false
            currentPlaybackState = Player.STATE_IDLE
            MediaServiceDependencies.speechPlaybackState.value = null
            unregisterNoisyReceiver()
            abandonAudioFocus()
            scheduleInvalidateState(immediate = true)
          }
        },
      )

    currentDurationMs = session.estimatedTotalDurationMs()
    activeSession = session
    session.start()
    scheduleInvalidateState(immediate = true)
  }

  fun setVoice(voiceId: Int) {
    currentVoiceId = voiceId
    currentPostId?.let { postId ->
      MediaServiceDependencies.speechPlaybackState.value =
        AndroidSpeechPlaybackState(
          postId = postId,
          segmentIndex = currentSpeechSegmentIndex,
          voiceId = voiceId,
        )
    }
    activeSession?.setVoice(voiceId)
    scheduleInvalidateState(immediate = true)
  }

  fun stopSpeech() {
    sessionCounter.incrementAndGet()
    activeSession?.cancel()
    activeSession = null
    unregisterNoisyReceiver()
    abandonAudioFocus()
    currentPostId = null
    currentTitle = null
    currentArtist = null
    currentCoverUrl = null
    currentSpeechSegmentIndex = 0
    currentPositionMs = 0L
    currentDurationMs = 0L
    currentPlayWhenReady = false
    currentPlaybackState = Player.STATE_IDLE
    MediaServiceDependencies.speechPlaybackState.value = null
    scheduleInvalidateState(immediate = true)
  }

  fun updateSeekIncrements(seekBackMs: Long, seekForwardMs: Long) {
    if (seekBackIncrementMs == seekBackMs && seekForwardIncrementMs == seekForwardMs) return
    seekBackIncrementMs = seekBackMs
    seekForwardIncrementMs = seekForwardMs
    scheduleInvalidateState(immediate = true)
  }

  private fun pauseInternal(abandonFocus: Boolean) {
    activeSession?.pause()
    currentPlayWhenReady = false
    if (abandonFocus) {
      abandonAudioFocus()
    }
    scheduleInvalidateState(immediate = true)
  }

  override fun getState(): State {
    val builder =
      State.Builder()
        .setAvailableCommands(availableCommands)
        .setAudioAttributes(media3AudioAttributes)
        .setSeekBackIncrementMs(seekBackIncrementMs)
        .setSeekForwardIncrementMs(seekForwardIncrementMs)
        .setPlaybackParameters(PlaybackParameters(currentSpeed))
        .setPlayWhenReady(currentPlayWhenReady, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
        .setPlaybackState(currentPlaybackState)

    val postId = currentPostId
    if (postId != null) {
      val extras =
        Bundle().apply {
          putBoolean(EXTRA_IS_SPEECH, true)
          putInt(EXTRA_SPEECH_VOICE_ID, currentVoiceId)
          putInt(EXTRA_SPEECH_SEGMENT_INDEX, currentSpeechSegmentIndex)
        }
      val metadata =
        MediaMetadata.Builder()
          .setTitle(currentTitle)
          .setArtist(currentArtist)
          .setArtworkUri(currentCoverUrl?.toUri())
          .setExtras(extras)
          .build()
      val mediaItem = MediaItem.Builder().setMediaId(postId).setMediaMetadata(metadata).build()
      val durationUs = if (currentDurationMs > 0L) Util.msToUs(currentDurationMs) else C.TIME_UNSET
      val itemData =
        MediaItemData.Builder(postId)
          .setMediaItem(mediaItem)
          .setMediaMetadata(metadata)
          .setIsSeekable(true)
          .setDurationUs(durationUs)
          .build()
      builder
        .setPlaylist(listOf(itemData))
        .setCurrentMediaItemIndex(0)
        .setContentPositionMs(currentPositionMs.coerceAtLeast(0L))
    }

    return builder.build()
  }

  override fun handlePrepare(): ListenableFuture<*> = Futures.immediateVoidFuture()

  override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
    val session = activeSession
    if (session == null) {
      currentPlayWhenReady = false
      return Futures.immediateVoidFuture()
    }
    if (playWhenReady) {
      requestAudioFocus()
      registerNoisyReceiver()
      currentPlayWhenReady = session.resume()
    } else {
      pauseInternal(abandonFocus = false)
    }
    scheduleInvalidateState(immediate = true)
    return Futures.immediateVoidFuture()
  }

  override fun handleSeek(
    mediaItemIndex: Int,
    positionMs: Long,
    seekCommand: Int,
  ): ListenableFuture<*> {
    val session = activeSession ?: return Futures.immediateVoidFuture()
    val duration = currentDurationMs
    val resolvedMs =
      when (seekCommand) {
        Player.COMMAND_SEEK_BACK -> (currentPositionMs - seekBackIncrementMs).coerceAtLeast(0L)
        Player.COMMAND_SEEK_FORWARD -> currentPositionMs + seekForwardIncrementMs
        else -> positionMs
      }
    val clamped =
      if (duration > 0L) resolvedMs.coerceIn(0L, duration) else resolvedMs.coerceAtLeast(0L)
    currentPositionMs = clamped
    session.seekTo(clamped)
    scheduleInvalidateState(immediate = true)
    return Futures.immediateVoidFuture()
  }

  override fun handleSetPlaybackParameters(
    playbackParameters: PlaybackParameters
  ): ListenableFuture<*> {
    val clamped =
      playbackParameters.speed.coerceIn(
        ArticleTtsModelSpec.MIN_SPEECH_SPEED,
        ArticleTtsModelSpec.MAX_SPEECH_SPEED,
      )
    currentSpeed = clamped
    activeSession?.setSpeed(clamped)
    scheduleInvalidateState(immediate = true)
    return Futures.immediateVoidFuture()
  }

  override fun handleStop(): ListenableFuture<*> {
    stopSpeech()
    return Futures.immediateVoidFuture()
  }

  override fun handleRelease(): ListenableFuture<*> {
    stopSpeech()
    return Futures.immediateVoidFuture()
  }

  private fun scheduleInvalidateState(immediate: Boolean) {
    val now = SystemClock.elapsedRealtime()
    if (immediate || now - lastInvalidateElapsedMs >= INVALIDATE_THROTTLE_MS) {
      invalidatePending.set(false)
      lastInvalidateElapsedMs = now
      if (Looper.myLooper() == Looper.getMainLooper()) {
        invalidateState()
      } else {
        mainHandler.post { invalidateState() }
      }
      return
    }
    if (invalidatePending.compareAndSet(false, true)) {
      val delayMs = (INVALIDATE_THROTTLE_MS - (now - lastInvalidateElapsedMs)).coerceAtLeast(16L)
      mainHandler.postDelayed(
        {
          invalidatePending.set(false)
          lastInvalidateElapsedMs = SystemClock.elapsedRealtime()
          invalidateState()
        },
        delayMs,
      )
    }
  }

  private fun requestAudioFocus() {
    runCatching { audioManager.requestAudioFocus(audioFocusRequest) }
  }

  private fun abandonAudioFocus() {
    runCatching { audioManager.abandonAudioFocusRequest(audioFocusRequest) }
  }

  private fun registerNoisyReceiver() {
    if (noisyReceiverRegistered) return
    val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
    runCatching {
      context.registerReceiver(becomingNoisyReceiver, filter)
      noisyReceiverRegistered = true
    }
  }

  private fun unregisterNoisyReceiver() {
    if (!noisyReceiverRegistered) return
    runCatching { context.unregisterReceiver(becomingNoisyReceiver) }
    noisyReceiverRegistered = false
  }

  private class SpeechSession(
    private val sessionId: Long,
    private val segments: List<String>,
    initialVoiceId: Int,
    initialSpeed: Float,
    private val synthesizer: SpeechSynthesizer,
    private val audioAttributes: AndroidAudioAttributes,
    private val onStateChanged:
      (
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long,
        buffering: Boolean,
        segmentIndex: Int,
      ) -> Unit,
    private val onFinished: () -> Unit,
    private val onError: (Throwable) -> Unit,
  ) {
    private val stopRequested = AtomicBoolean(false)
    private val paused = AtomicBoolean(false)
    private val pendingSeekMs = AtomicLong(NO_SEEK)
    private val generationEpoch = AtomicInteger(0)
    private val currentSegmentIndex = AtomicInteger(0)
    private val targetSpeed = AtomicReference(initialSpeed)
    private val targetVoiceId = AtomicInteger(initialVoiceId)
    private val restartCurrentSegment = AtomicBoolean(false)

    private val pcmCache = ConcurrentHashMap<Int, SynthesizedSpeech>()
    private val segmentDurationsMs =
      LongArray(segments.size) { i -> SpeechTimeline.estimateSpeechDurationMs(segments[i], 1.0f) }
    private val durationLock = Any()

    private val stateLock = ReentrantLock()
    private val stateChanged = stateLock.newCondition()
    private val outputLock = Any()
    @Volatile private var audioTrack: AudioTrack? = null
    @Volatile private var currentPositionMs: Long = 0L

    private var synthThread: Thread? = null
    private var playThread: Thread? = null

    fun estimatedTotalDurationMs(): Long = synchronized(durationLock) { segmentDurationsMs.sum() }

    private fun applyPlaybackSpeed(track: AudioTrack?, speed: Float) {
      val t = track ?: return
      val clamped =
        speed.coerceIn(ArticleTtsModelSpec.MIN_SPEECH_SPEED, ArticleTtsModelSpec.MAX_SPEECH_SPEED)
      runCatching {
        t.playbackParams =
          PlaybackParams()
            .setSpeed(clamped)
            .setPitch(1.0f)
            .setAudioFallbackMode(PlaybackParams.AUDIO_FALLBACK_MODE_DEFAULT)
      }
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

    fun pause() {
      paused.set(true)
      synchronized(outputLock) { runCatching { audioTrack?.pause() } }
      signalStateChanged()
    }

    fun resume(): Boolean {
      if (stopRequested.get()) return false
      paused.set(false)
      synchronized(outputLock) {
        runCatching {
          applyPlaybackSpeed(audioTrack, targetSpeed.get())
          audioTrack?.play()
        }
      }
      signalStateChanged()
      return true
    }

    fun seekTo(positionMs: Long) {
      val clamped = positionMs.coerceIn(0L, estimatedTotalDurationMs())
      pendingSeekMs.set(clamped)
      synchronized(outputLock) {
        runCatching {
          audioTrack?.pause()
          audioTrack?.flush()
          if (!paused.get()) {
            applyPlaybackSpeed(audioTrack, targetSpeed.get())
            audioTrack?.play()
          }
        }
      }
      signalStateChanged()
    }

    fun setSpeed(speed: Float) {
      val clamped =
        speed.coerceIn(ArticleTtsModelSpec.MIN_SPEECH_SPEED, ArticleTtsModelSpec.MAX_SPEECH_SPEED)
      if (abs(targetSpeed.get() - clamped) < 0.001f) return
      targetSpeed.set(clamped)
      synchronized(outputLock) {
        if (!paused.get()) {
          applyPlaybackSpeed(audioTrack, clamped)
        }
      }
    }

    fun setVoice(voiceId: Int) {
      if (targetVoiceId.getAndSet(voiceId) == voiceId) return
      resetSynthesisCache()
    }

    fun cancel() {
      stopRequested.set(true)
      generationEpoch.incrementAndGet()
      synchronized(outputLock) {
        runCatching {
          audioTrack?.pause()
          audioTrack?.flush()
        }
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
          segmentDurationsMs[i] = SpeechTimeline.estimateSpeechDurationMs(segments[i], 1.0f)
        }
      }
      restartCurrentSegment.set(true)
      synchronized(outputLock) {
        runCatching {
          audioTrack?.pause()
          audioTrack?.flush()
          if (!paused.get()) {
            applyPlaybackSpeed(audioTrack, targetSpeed.get())
            audioTrack?.play()
          }
        }
      }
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
      try {
        Process.setThreadPriority(Process.THREAD_PRIORITY_MORE_FAVORABLE)
      } catch (_: Throwable) {}
      while (!stopRequested.get()) {
        val epoch = generationEpoch.get()
        val startIndex = currentSegmentIndex.get().coerceIn(0, segments.lastIndex)
        val targetIndex =
          selectNextSynthesisSegment(
            startIndex = startIndex,
            lastSegmentIndex = segments.lastIndex,
            lookaheadSegments = LOOKAHEAD_SEGMENTS,
            maxCachedBytes = MAX_LOOKAHEAD_PCM_BYTES,
            cachedSegmentByteSize = { index -> pcmCache[index]?.pcm16Le?.size },
          )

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
          pcmCache[targetIndex] = SynthesizedSpeech(ByteArray(0), 24000)
          synchronized(durationLock) { segmentDurationsMs[targetIndex] = 0L }
          signalStateChanged()
        }
      }
    }

    private fun runPlayback() {
      try {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
      } catch (_: Throwable) {}
      var localTrack: AudioTrack? = null
      var openSampleRate = -1
      var trackWrittenFrames = 0L
      var trackBufferFrames = 0L
      var segmentIndex = 0
      var segmentByteOffset = 0
      var finishedNaturally = false
      var isCurrentlyBuffering = false
      var drainWaitStartElapsedMs = 0L
      var drainBudgetMs = 0L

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
                val raw = ((offsetMs / 1000.0) * cached.sampleRate * 2.0).toInt()
                (raw and 1.inv()).coerceIn(0, cached.pcm16Le.size)
              } else {
                0
              }
            trackWrittenFrames = 0L
            drainWaitStartElapsedMs = 0L
            drainBudgetMs = 0L
            currentPositionMs = seekTarget
            evictBehind(segmentIndex)
            val clampedSeg = segmentIndex.coerceIn(0, segments.lastIndex)
            val buffering = !paused.get() && pcmCache[segmentIndex] == null
            isCurrentlyBuffering = buffering
            onStateChanged(
              !paused.get(),
              currentPositionMs,
              estimatedTotalDurationMs(),
              buffering,
              clampedSeg,
            )
            signalStateChanged()
          }

          if (restartCurrentSegment.getAndSet(false)) {
            segmentByteOffset = 0
            trackWrittenFrames = 0L
            drainWaitStartElapsedMs = 0L
            drainBudgetMs = 0L
            isCurrentlyBuffering = false
            currentPositionMs = prefixDurationMs(segmentIndex)
            signalStateChanged()
          }

          if (segmentIndex >= segments.size) {
            val drainTrack = localTrack
            if (drainTrack != null && !stopRequested.get()) {
              val drainDeadline = SystemClock.elapsedRealtime() + FINAL_DRAIN_MAX_WAIT_MS
              while (
                !stopRequested.get() &&
                  pendingSeekMs.get() == NO_SEEK &&
                  SystemClock.elapsedRealtime() < drainDeadline
              ) {
                val played = drainTrack.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                if (played >= trackWrittenFrames) break
                try {
                  Thread.sleep(15L)
                } catch (_: InterruptedException) {
                  return
                }
              }
            }
            finishedNaturally = !stopRequested.get()
            break
          }

          if (paused.get()) {
            drainWaitStartElapsedMs = 0L
            drainBudgetMs = 0L
            isCurrentlyBuffering = false
            val clampedSeg = segmentIndex.coerceIn(0, segments.lastIndex)
            onStateChanged(false, currentPositionMs, estimatedTotalDurationMs(), false, clampedSeg)
            waitWhileIdle()
            continue
          }

          val audio = pcmCache[segmentIndex]
          if (audio == null) {
            val playedFrames =
              localTrack?.let { it.playbackHeadPosition.toLong() and 0xFFFFFFFFL } ?: 0L
            val remainingFrames =
              if (localTrack != null) {
                unplayedAudioFrames(trackWrittenFrames, playedFrames, trackBufferFrames)
              } else {
                0L
              }
            val nowElapsedMs = SystemClock.elapsedRealtime()
            val stillDraining =
              if (remainingFrames > 0L && openSampleRate > 0) {
                if (drainWaitStartElapsedMs == 0L) {
                  drainWaitStartElapsedMs = nowElapsedMs
                  drainBudgetMs =
                    computeDrainBudgetMs(
                      unplayedFrames = remainingFrames,
                      sampleRate = openSampleRate,
                      playbackSpeed = targetSpeed.get(),
                      maxWaitMs = FINAL_DRAIN_MAX_WAIT_MS,
                    )
                }
                nowElapsedMs - drainWaitStartElapsedMs < drainBudgetMs
              } else {
                false
              }

            if (!stillDraining && !isCurrentlyBuffering) {
              isCurrentlyBuffering = true
              val clampedSeg = segmentIndex.coerceIn(0, segments.lastIndex)
              currentPositionMs = maxOf(currentPositionMs, prefixDurationMs(segmentIndex))
              onStateChanged(false, currentPositionMs, estimatedTotalDurationMs(), true, clampedSeg)
            }
            val waitTimeoutMs = if (stillDraining) 20L else 50L
            stateLock.withLock {
              if (
                !stopRequested.get() &&
                  !paused.get() &&
                  pendingSeekMs.get() == NO_SEEK &&
                  !restartCurrentSegment.get() &&
                  !pcmCache.containsKey(segmentIndex)
              ) {
                try {
                  stateChanged.await(waitTimeoutMs, TimeUnit.MILLISECONDS)
                } catch (_: InterruptedException) {
                  return
                }
              }
            }
            continue
          }

          drainWaitStartElapsedMs = 0L
          drainBudgetMs = 0L
          isCurrentlyBuffering = false

          if (audio.pcm16Le.isEmpty()) {
            segmentIndex++
            currentSegmentIndex.set(segmentIndex)
            segmentByteOffset = 0
            evictBehind(segmentIndex)
            signalStateChanged()
            if (segmentIndex < segments.size && pcmCache[segmentIndex] != null) {
              onStateChanged(
                !paused.get(),
                prefixDurationMs(segmentIndex),
                estimatedTotalDurationMs(),
                false,
                segmentIndex,
              )
            }
            continue
          }

          if (localTrack == null || openSampleRate != audio.sampleRate) {
            runCatching {
              localTrack?.stop()
              localTrack?.release()
            }
            val minBuffer =
              AudioTrack.getMinBufferSize(
                  audio.sampleRate,
                  AudioFormat.CHANNEL_OUT_MONO,
                  AudioFormat.ENCODING_PCM_16BIT,
                )
                .coerceAtLeast(WRITE_CHUNK_BYTES * 2)
            val targetBufferBytes =
              maxOf(
                minBuffer * 3,
                ((audio.sampleRate.toLong() * 2L * TARGET_TRACK_BUFFER_MS) / 1000L).toInt(),
              ) and 1.inv()
            localTrack =
              AudioTrack.Builder()
                .setAudioAttributes(audioAttributes)
                .setAudioFormat(
                  AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(audio.sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
                )
                .setBufferSizeInBytes(targetBufferBytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            openSampleRate = audio.sampleRate
            trackWrittenFrames = 0L
            trackBufferFrames =
              localTrack.bufferSizeInFrames.toLong().coerceAtLeast(targetBufferBytes / 2L)
            synchronized(outputLock) {
              audioTrack = localTrack
              if (!paused.get()) {
                applyPlaybackSpeed(localTrack, targetSpeed.get())
                localTrack.play()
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
              onStateChanged(
                false,
                currentPositionMs,
                estimatedTotalDurationMs(),
                false,
                clampedSeg,
              )
              waitWhileIdle()
              break
            }

            val chunkSize = minOf(WRITE_CHUNK_BYTES, audio.pcm16Le.size - offset)
            val written =
              localTrack.write(audio.pcm16Le, offset, chunkSize, AudioTrack.WRITE_BLOCKING)
            if (written < 0) {
              break
            }
            offset += written
            segmentByteOffset = offset
            trackWrittenFrames += written / 2L
            val playedFrames = localTrack.playbackHeadPosition.toLong() and 0xFFFFFFFFL
            val queuedFrames =
              unplayedAudioFrames(trackWrittenFrames, playedFrames, trackBufferFrames)
            val audibleOffset = (offset - (queuedFrames * 2L).toInt()).coerceAtLeast(0)
            val clampedSeg = segmentIndex.coerceIn(0, segments.lastIndex)
            val segPosMs = ((audibleOffset / bytesPerSecond) * 1000.0).roundToLong()
            currentPositionMs = basePositionMs + segPosMs.coerceAtLeast(0L)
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
            signalStateChanged()
            if (segmentIndex < segments.size && pcmCache[segmentIndex] != null) {
              onStateChanged(
                !paused.get(),
                prefixDurationMs(segmentIndex),
                estimatedTotalDurationMs(),
                false,
                segmentIndex,
              )
            }
          }
        }
      } catch (e: Throwable) {
        if (!stopRequested.get()) {
          onError(e)
        }
      } finally {
        synchronized(outputLock) { audioTrack = null }
        runCatching {
          localTrack?.stop()
          localTrack?.release()
        }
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
  }

  companion object {
    const val EXTRA_IS_SPEECH = "dev.sasikanth.rss.reader.EXTRA_IS_SPEECH"
    const val EXTRA_SPEECH_VOICE_ID = "dev.sasikanth.rss.reader.EXTRA_SPEECH_VOICE_ID"
    const val EXTRA_SPEECH_SEGMENT_INDEX = "dev.sasikanth.rss.reader.EXTRA_SPEECH_SEGMENT_INDEX"
    private const val INVALIDATE_THROTTLE_MS = 200L
    private const val WRITE_CHUNK_BYTES = 4096
    private const val LOOKAHEAD_SEGMENTS = 8
    private const val MAX_LOOKAHEAD_PCM_BYTES = 4L * 1024L * 1024L
    private const val TARGET_TRACK_BUFFER_MS = 400
    private const val FINAL_DRAIN_MAX_WAIT_MS = 1_000L
    private const val NO_SEEK = -1L
  }
}
