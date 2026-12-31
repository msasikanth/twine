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

import coil3.ImageLoader
import dev.sasikanth.rss.reader.data.repository.AudioDownloadRepository
import dev.sasikanth.rss.reader.data.repository.AudioSeekDuration
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.media.tts.IosArticleTtsManager
import dev.sasikanth.rss.reader.media.tts.SpeechSynthesizer
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject
import platform.AVFoundation.AVPlayerTimeControlStatusPlaying
import platform.AVFoundation.AVPlayerTimeControlStatusWaitingToPlayAtSpecifiedRate
import platform.Foundation.NSURL

@OptIn(ExperimentalForeignApi::class)
@AppScope
class IOSAudioPlayer
internal constructor(
  private val dispatchersProvider: DispatchersProvider,
  private val platformPlayer: PlatformAudioPlayer,
  private val seekForwardDuration: Flow<AudioSeekDuration> = flowOf(AudioSeekDuration.Default),
  private val seekBackwardDuration: Flow<AudioSeekDuration> = flowOf(AudioSeekDuration.Default),
  private val resolveLocalAudioFilePath: suspend (postId: String?, url: String) -> String? =
    { _, _ ->
      null
    },
  private val loadCachedArtworkBytes: (String) -> ByteArray? = { null },
  private val ttsManager: IosArticleTtsManager? = null,
  private val speechSynthesizer: SpeechSynthesizer? = null,
  private val speechPlayerFactory: (() -> SpeechPlaybackController)? = null,
) : AudioPlayer {

  @Inject
  constructor(
    dispatchersProvider: DispatchersProvider,
    settingsRepository: SettingsRepository,
    audioDownloadRepository: AudioDownloadRepository,
    imageLoader: ImageLoader,
    ttsManager: IosArticleTtsManager,
    speechSynthesizer: SpeechSynthesizer,
  ) : this(
    dispatchersProvider = dispatchersProvider,
    platformPlayer = AvPlatformAudioPlayer(),
    seekForwardDuration = settingsRepository.audioSeekForwardDuration,
    seekBackwardDuration = settingsRepository.audioSeekBackwardDuration,
    resolveLocalAudioFilePath = { postId, url ->
      audioDownloadRepository.completedLocalFilePath(postId = postId, audioUrl = url)
    },
    loadCachedArtworkBytes = { url ->
      val diskCache = imageLoader.diskCache
      if (diskCache != null) {
        runCatching {
            diskCache.openSnapshot(url)?.use { snapshot ->
              diskCache.fileSystem.read(snapshot.data) { readByteArray() }
            }
          }
          .getOrNull()
      } else {
        null
      }
    },
    ttsManager = ttsManager,
    speechSynthesizer = speechSynthesizer,
    speechPlayerFactory = {
      IosSpeechPlayer(dispatchersProvider = dispatchersProvider, synthesizer = speechSynthesizer)
    },
  )

  private val _playbackState = MutableStateFlow(PlaybackState.Idle)
  override val playbackState: StateFlow<PlaybackState> = _playbackState.asStateFlow()

  override val isSpeechAvailable: Boolean
    get() = ttsManager?.isSupported == true || speechPlayerFactory != null

  private val speechPlayer: SpeechPlaybackController? by lazy { speechPlayerFactory?.invoke() }
  private var playingIsSpeech: Boolean = false
  private var playingSpeechVoiceId: Int? = null

  private val scope = CoroutineScope(SupervisorJob() + dispatchersProvider.main)
  private val nowPlayingUpdater =
    IosNowPlayingUpdater(
      scope = scope,
      dispatchersProvider = dispatchersProvider,
      platformPlayer = platformPlayer,
      loadCachedArtworkBytes = loadCachedArtworkBytes,
      currentCoverUrl = { playingCoverUrl },
    )
  private val cacheDownloader =
    IosAudioCacheDownloader(scope = scope, dispatchersProvider = dispatchersProvider)

  private var progressJob: Job? = null
  private var playingUrl: String? = null
  private var playingPostId: String? = null
  private var playingTitle: String? = null
  private var playingArtist: String? = null
  private var playingCoverUrl: String? = null
  private var playJob: Job? = null
  private var pendingLocalCacheUrl: NSURL? = null
  private var currentSeekId: Long = 0L
  private var activePositionSeekId: Long = 0L
  private var pendingSeekPositionMillis: Long? = null
  private var pendingAutoPlayAfterSeek: Boolean = false
  private var sleepTimerJob: Job? = null
  private var sleepTimerRemainingMillis: Long? = null
  private var selectedSleepTimerOption: SleepTimerOption = SleepTimerOption.None

  private var currentSpeed: Float = 1.0f
  private var currentSeekBackwardSeconds: Double = AudioSeekDuration.Default.seconds.toDouble()
  private var currentSeekForwardSeconds: Double = AudioSeekDuration.Default.seconds.toDouble()

  init {
    ttsManager?.addBeforeDeleteHook {
      scope.launch {
        if (playingIsSpeech) {
          stop()
        }
      }
    }
    setupRemoteCommands()
    platformPlayer.updateSkipIntervals(
      backwardSeconds = currentSeekBackwardSeconds,
      forwardSeconds = currentSeekForwardSeconds,
    )

    scope.launch {
      combine(seekBackwardDuration, seekForwardDuration) { backward, forward ->
          backward to forward
        }
        .collect { (backward, forward) ->
          currentSeekBackwardSeconds = backward.seconds.toDouble()
          currentSeekForwardSeconds = forward.seconds.toDouble()
          platformPlayer.updateSkipIntervals(
            backwardSeconds = currentSeekBackwardSeconds,
            forwardSeconds = currentSeekForwardSeconds,
          )
        }
    }

    platformPlayer.observePlaybackEnd { finishedItemMatchesCurrent ->
      scope.launch {
        if (!finishedItemMatchesCurrent()) return@launch

        if (_playbackState.value.sleepTimerRemaining == -1L) {
          setSleepTimer(SleepTimerOption.None)
        }
        stop()
      }
    }
  }

  override fun play(
    url: String,
    title: String,
    artist: String,
    coverUrl: String?,
    postId: String?,
    initialPosition: Long,
  ) {
    playJob?.cancel()
    cacheDownloader.cancel()
    pendingLocalCacheUrl = null
    pendingSeekPositionMillis = null
    pendingAutoPlayAfterSeek = false
    activePositionSeekId = ++currentSeekId
    if (playingIsSpeech) {
      speechPlayer?.stop()
      playingIsSpeech = false
      playingSpeechVoiceId = null
    }

    playJob =
      scope.launch {
        playingUrl = url
        playingPostId = postId
        playingTitle = title
        playingArtist = artist
        playingCoverUrl = coverUrl

        val persistentLocalPath =
          withContext(dispatchersProvider.io) { resolveLocalAudioFilePath(postId, url) }

        if (!isActive) return@launch

        if (persistentLocalPath != null) {
          playInternal(
            NSURL.fileURLWithPath(persistentLocalPath),
            title,
            artist,
            coverUrl,
            initialPosition,
          )
          return@launch
        }

        val cachedUrl = cacheDownloader.cachedFileUrlIfExists(url)
        if (!isActive) return@launch

        if (cachedUrl != null) {
          playInternal(cachedUrl, title, artist, coverUrl, initialPosition)
        } else {
          val nsUrl =
            cacheDownloader.startBackgroundDownload(
              remoteUrl = url,
              isStillActive = { playingUrl == url },
              onReady = ::onLocalCacheReady,
            ) ?: return@launch
          playInternal(nsUrl, title, artist, coverUrl, initialPosition)
        }
      }
  }

  internal fun onLocalCacheReady(remoteUrl: String, localUrl: NSURL) {
    if (playingUrl != remoteUrl) return
    cacheDownloader.cancel()

    when {
      platformPlayer.timeControlStatus == AVPlayerTimeControlStatusPlaying -> {
        pendingLocalCacheUrl = localUrl
      }
      !_playbackState.value.isPlaying -> {
        swapToLocalCacheItem(
          localUrl = localUrl,
          positionMillis = currentPositionMillisOrZero(),
          shouldPlay = false,
        )
      }
      else -> {
        swapToLocalCacheItem(
          localUrl = localUrl,
          positionMillis = currentPositionMillisOrZero(),
          shouldPlay = true,
        )
      }
    }
  }

  private fun playInternal(
    url: NSURL,
    title: String,
    artist: String,
    coverUrl: String?,
    initialPosition: Long,
  ) {
    platformPlayer.activatePlaybackSession()
    platformPlayer.replaceCurrentItemWithUrl(url)

    if (initialPosition > 0) {
      val targetPosition = initialPosition.coerceAtLeast(0L)
      val seekId = ++currentSeekId
      activePositionSeekId = seekId
      pendingSeekPositionMillis = targetPosition
      platformPlayer.seekTo(positionMillis = targetPosition, zeroTolerance = false) {
        scope.launch {
          if (seekId == activePositionSeekId) {
            pendingSeekPositionMillis = null
            if (playingUrl != null) {
              updatePlaybackState(syncNowPlaying = true)
            }
          }
        }
      }
    }

    platformPlayer.playImmediatelyAtRate(currentSpeed)

    nowPlayingUpdater.update(
      title = title,
      artist = artist,
      coverUrl = coverUrl,
      playbackSpeed = currentSpeed,
      initialPositionMillis = initialPosition,
    )
    startProgressUpdate()
  }

  private fun swapToLocalCacheItem(localUrl: NSURL, positionMillis: Long, shouldPlay: Boolean) {
    pendingLocalCacheUrl = null
    val targetPosition = positionMillis.coerceAtLeast(0L)
    val seekId = ++currentSeekId
    activePositionSeekId = seekId

    if (targetPosition > 0L || !shouldPlay) {
      platformPlayer.pause()
    }
    if (!shouldPlay) {
      stopProgressUpdate()
    }

    platformPlayer.replaceCurrentItemWithUrl(localUrl)

    if (shouldPlay) {
      platformPlayer.activatePlaybackSession()
    }

    if (targetPosition > 0L) {
      pendingSeekPositionMillis = targetPosition
      pendingAutoPlayAfterSeek = shouldPlay
      platformPlayer.seekTo(positionMillis = targetPosition, zeroTolerance = true) {
        scope.launch {
          if (seekId == activePositionSeekId) {
            val autoPlay = pendingAutoPlayAfterSeek && seekId == currentSeekId
            pendingSeekPositionMillis = null
            pendingAutoPlayAfterSeek = false
            if (playingUrl != null) {
              if (autoPlay) {
                platformPlayer.playImmediatelyAtRate(currentSpeed)
                startProgressUpdate()
              }
              updatePlaybackState(syncNowPlaying = true)
            }
          }
        }
      }
    } else {
      pendingSeekPositionMillis = null
      pendingAutoPlayAfterSeek = false
      if (shouldPlay) {
        platformPlayer.playImmediatelyAtRate(currentSpeed)
        startProgressUpdate()
      }
    }

    updatePlaybackState(syncNowPlaying = true)
  }

  override fun playSpeech(
    postId: String,
    title: String,
    artist: String,
    coverUrl: String?,
    segments: List<String>,
    voiceId: Int,
  ) {
    val activeSpeech = speechPlayer ?: return
    if (segments.isEmpty()) return

    playJob?.cancel()
    cacheDownloader.cancel()
    pendingLocalCacheUrl = null
    pendingSeekPositionMillis = null
    pendingAutoPlayAfterSeek = false
    activePositionSeekId = ++currentSeekId
    platformPlayer.pause()
    platformPlayer.replaceCurrentItemWithUrl(null)
    stopProgressUpdate()

    playingIsSpeech = true
    playingSpeechVoiceId = voiceId
    playingUrl = null
    playingPostId = postId
    playingTitle = title
    playingArtist = artist
    playingCoverUrl = coverUrl

    activeSpeech.start(
      segments = segments,
      voiceId = voiceId,
      speed = currentSpeed,
      onStateChanged = {
        if (playingIsSpeech) {
          updateSpeechPlaybackState(syncNowPlaying = true)
        }
      },
      onFinished = {
        if (playingIsSpeech) {
          if (_playbackState.value.sleepTimerRemaining == -1L) {
            setSleepTimer(SleepTimerOption.None)
          }
          stop()
        }
      },
    )

    nowPlayingUpdater.update(
      title = title,
      artist = artist,
      coverUrl = coverUrl,
      playbackSpeed = currentSpeed,
      initialPositionMillis = 0L,
    )
    updateSpeechPlaybackState(syncNowPlaying = true)
    startProgressUpdate()
  }

  override fun setSpeechVoice(voiceId: Int) {
    if (!playingIsSpeech) return
    playingSpeechVoiceId = voiceId
    speechPlayer?.setVoice(voiceId)
    _playbackState.update { if (it.isSpeech) it.copy(speechVoiceId = voiceId) else it }
  }

  override fun pause() {
    if (playingIsSpeech) {
      speechPlayer?.pause()
      stopProgressUpdate()
      updateSpeechPlaybackState(syncNowPlaying = true)
      return
    }
    playJob?.cancel()
    val positionBeforePause = currentPositionMillisOrZero()
    ++currentSeekId
    pendingAutoPlayAfterSeek = false
    platformPlayer.pause()
    stopProgressUpdate()

    val cachedUrl = pendingLocalCacheUrl
    if (cachedUrl != null) {
      swapToLocalCacheItem(
        localUrl = cachedUrl,
        positionMillis = positionBeforePause,
        shouldPlay = false,
      )
    } else {
      updatePlaybackState(syncNowPlaying = true)
    }
  }

  override fun stop() {
    playJob?.cancel()
    cacheDownloader.cancel()
    pendingLocalCacheUrl = null
    pendingSeekPositionMillis = null
    pendingAutoPlayAfterSeek = false
    activePositionSeekId = ++currentSeekId
    if (playingIsSpeech) {
      speechPlayer?.stop()
    }
    platformPlayer.pause()
    platformPlayer.replaceCurrentItemWithUrl(null)
    stopProgressUpdate()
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
    nowPlayingUpdater.clear()
    _playbackState.value = PlaybackState.Idle
  }

  override fun resume() {
    if (playingIsSpeech) {
      speechPlayer?.resume()
      startProgressUpdate()
      updateSpeechPlaybackState(syncNowPlaying = true)
      return
    }
    val cachedUrl = pendingLocalCacheUrl
    if (cachedUrl != null) {
      swapToLocalCacheItem(
        localUrl = cachedUrl,
        positionMillis = currentPositionMillisOrZero(),
        shouldPlay = true,
      )
      return
    }

    platformPlayer.activatePlaybackSession()
    platformPlayer.playImmediatelyAtRate(currentSpeed)
    startProgressUpdate()
    updatePlaybackState(syncNowPlaying = true)
  }

  override fun seekTo(position: Long) {
    if (playingIsSpeech) {
      val activeSpeech = speechPlayer ?: return
      val duration = activeSpeech.durationMs
      val target =
        if (duration > 0L) position.coerceIn(0L, duration) else position.coerceAtLeast(0L)
      activeSpeech.seekTo(target)
      updateSpeechPlaybackState(syncNowPlaying = true)
      return
    }
    val targetPosition = position.coerceAtLeast(0L)
    val cachedUrl = pendingLocalCacheUrl
    if (cachedUrl != null) {
      val wasPlaying = _playbackState.value.isPlaying
      swapToLocalCacheItem(
        localUrl = cachedUrl,
        positionMillis = targetPosition,
        shouldPlay = wasPlaying,
      )
      return
    }

    if (!platformPlayer.hasCurrentItem) {
      _playbackState.update { it.copy(currentPosition = targetPosition) }
      return
    }

    val seekId = ++currentSeekId
    activePositionSeekId = seekId
    val zeroTolerance = pendingAutoPlayAfterSeek
    pendingSeekPositionMillis = targetPosition
    _playbackState.update { it.copy(currentPosition = targetPosition) }

    platformPlayer.seekTo(positionMillis = targetPosition, zeroTolerance = zeroTolerance) {
      scope.launch {
        if (seekId == activePositionSeekId) {
          val autoPlay = pendingAutoPlayAfterSeek && seekId == currentSeekId
          pendingSeekPositionMillis = null
          pendingAutoPlayAfterSeek = false
          if (playingUrl != null) {
            if (autoPlay) {
              platformPlayer.playImmediatelyAtRate(currentSpeed)
              startProgressUpdate()
            }
            updatePlaybackState(syncNowPlaying = true)
          }
        }
      }
    }
  }

  override fun setPlaybackSpeed(speed: Float) {
    currentSpeed = speed
    if (playingIsSpeech) {
      speechPlayer?.setSpeed(speed)
      updateSpeechPlaybackState(syncNowPlaying = true)
      return
    }
    if (platformPlayer.timeControlStatus == AVPlayerTimeControlStatusPlaying) {
      platformPlayer.playImmediatelyAtRate(speed)
    }
    updatePlaybackState(syncNowPlaying = true)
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
    updatePlaybackState(syncNowPlaying = false)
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
    updatePlaybackState(syncNowPlaying = false)
  }

  private fun startSleepTimerCountdown(durationMillis: Long) {
    sleepTimerJob?.cancel()
    sleepTimerRemainingMillis = durationMillis
    sleepTimerJob =
      scope.launch {
        while ((sleepTimerRemainingMillis ?: 0L) > 0L) {
          delay(1000)
          sleepTimerRemainingMillis = ((sleepTimerRemainingMillis ?: 0L) - 1000L).coerceAtLeast(0L)
          updatePlaybackState(syncNowPlaying = false)
        }
        pause()
        setSleepTimer(SleepTimerOption.None)
      }
  }

  private fun setupRemoteCommands() {
    platformPlayer.setupRemoteCommands(
      onPlay = { resume() },
      onPause = { pause() },
      onSeekToMillis = { positionMillis -> seekTo(positionMillis) },
      onSkipForward = { intervalSeconds ->
        val deltaMillis =
          ((if (intervalSeconds > 0.0) intervalSeconds else currentSeekForwardSeconds) * 1000.0)
            .toLong()
        val duration = _playbackState.value.duration
        val target =
          (currentPositionMillisOrZero() + deltaMillis).let { position ->
            if (duration > 0L) position.coerceAtMost(duration) else position
          }
        seekTo(target)
      },
      onSkipBackward = { intervalSeconds ->
        val deltaMillis =
          ((if (intervalSeconds > 0.0) intervalSeconds else currentSeekBackwardSeconds) * 1000.0)
            .toLong()
        val target = (currentPositionMillisOrZero() - deltaMillis).coerceAtLeast(0L)
        seekTo(target)
      },
    )
  }

  private fun currentPositionMillisOrZero(): Long {
    if (playingIsSpeech) {
      return speechPlayer?.currentPositionMs?.coerceAtLeast(0L) ?: 0L
    }
    pendingSeekPositionMillis?.let {
      return it
    }
    val rawSeconds = platformPlayer.currentTimeSeconds
    return if (rawSeconds.isNaN() || rawSeconds < 0.0) {
      _playbackState.value.currentPosition.coerceAtLeast(0L)
    } else {
      (rawSeconds * 1000).toLong()
    }
  }

  private fun updateSpeechPlaybackState(syncNowPlaying: Boolean = false) {
    val activeSpeech = speechPlayer ?: return
    val currentPosition = activeSpeech.currentPositionMs.coerceAtLeast(0L)
    val duration = activeSpeech.durationMs.coerceAtLeast(0L)
    val isPlaying = activeSpeech.isPlaying
    val buffering = activeSpeech.isBuffering

    _playbackState.update {
      it.copy(
        isPlaying = isPlaying,
        currentPosition = currentPosition,
        duration = duration,
        playingUrl = null,
        playingPostId = playingPostId,
        title = playingTitle,
        artist = playingArtist,
        coverUrl = playingCoverUrl,
        buffering = buffering,
        playbackSpeed = currentSpeed,
        sleepTimerRemaining = sleepTimerRemainingMillis,
        selectedSleepTimerOption = selectedSleepTimerOption,
        isSpeech = true,
        speechVoiceId = playingSpeechVoiceId,
        speechSegmentIndex = activeSpeech.currentSegmentIndex,
      )
    }

    if (syncNowPlaying) {
      nowPlayingUpdater.syncPlaybackState(
        currentPositionSeconds = currentPosition / 1000.0,
        durationSeconds = duration / 1000.0,
        isActivelyPlaying = isPlaying && !buffering,
        playbackSpeed = currentSpeed,
      )
    }
  }

  private fun updatePlaybackState(syncNowPlaying: Boolean = false) {
    if (playingIsSpeech) {
      updateSpeechPlaybackState(syncNowPlaying = syncNowPlaying)
      return
    }
    val cachedUrl = pendingLocalCacheUrl
    if (
      cachedUrl != null &&
        pendingSeekPositionMillis == null &&
        (platformPlayer.timeControlStatus ==
          AVPlayerTimeControlStatusWaitingToPlayAtSpecifiedRate ||
          platformPlayer.isCurrentItemFailed)
    ) {
      swapToLocalCacheItem(
        localUrl = cachedUrl,
        positionMillis = _playbackState.value.currentPosition,
        shouldPlay = true,
      )
      return
    }

    val previousState = _playbackState.value
    val durationSeconds =
      if (platformPlayer.hasCurrentItem) platformPlayer.currentItemDurationSeconds else 0.0
    val duration =
      if (durationSeconds.isNaN() || durationSeconds < 0) 0L else (durationSeconds * 1000).toLong()

    val pendingPosition = pendingSeekPositionMillis
    val currentPosition: Long
    val currentPositionSeconds: Double
    if (pendingPosition != null) {
      currentPosition = pendingPosition
      currentPositionSeconds = pendingPosition.toDouble() / 1000.0
    } else {
      val rawPositionSeconds = platformPlayer.currentTimeSeconds
      currentPositionSeconds =
        if (rawPositionSeconds.isNaN() || rawPositionSeconds < 0) 0.0 else rawPositionSeconds
      currentPosition = (currentPositionSeconds * 1000).toLong()
    }

    val isActivelyPlaying = platformPlayer.timeControlStatus == AVPlayerTimeControlStatusPlaying
    val buffering =
      platformPlayer.timeControlStatus == AVPlayerTimeControlStatusWaitingToPlayAtSpecifiedRate
    val isPlaying = isActivelyPlaying || buffering || pendingAutoPlayAfterSeek

    _playbackState.update {
      it.copy(
        isPlaying = isPlaying,
        currentPosition = currentPosition,
        duration = duration,
        playingUrl = playingUrl,
        playingPostId = playingPostId,
        title = playingTitle,
        artist = playingArtist,
        coverUrl = playingCoverUrl,
        buffering = buffering,
        playbackSpeed = currentSpeed,
        sleepTimerRemaining = sleepTimerRemainingMillis,
        selectedSleepTimerOption = selectedSleepTimerOption,
        isSpeech = false,
        speechVoiceId = null,
        speechSegmentIndex = null,
      )
    }

    if (
      syncNowPlaying ||
        previousState.duration != duration ||
        previousState.isPlaying != isPlaying ||
        previousState.buffering != buffering
    ) {
      nowPlayingUpdater.syncPlaybackState(
        currentPositionSeconds = currentPositionSeconds,
        durationSeconds = durationSeconds,
        isActivelyPlaying = isActivelyPlaying,
        playbackSpeed = currentSpeed,
      )
    }
  }

  private fun startProgressUpdate() {
    progressJob?.cancel()
    progressJob =
      scope.launch {
        while (true) {
          updatePlaybackState(syncNowPlaying = false)
          delay(1000)
        }
      }
  }

  private fun stopProgressUpdate() {
    progressJob?.cancel()
    progressJob = null
  }
}
