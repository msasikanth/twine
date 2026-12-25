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
import dev.sasikanth.rss.reader.data.audio.AudioDownloadManager
import dev.sasikanth.rss.reader.data.repository.AudioMarkAsReadThreshold
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.repository.RssRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import me.tatarka.inject.annotations.Inject

@AppScope
class AudioProgressObserver
internal constructor(
  private val audioPlayer: AudioPlayer,
  private val saveAudioProgress: suspend (postId: String, progress: Long, duration: Long) -> Unit,
  private val scope: CoroutineScope,
  private val audioMarkAsReadThreshold: Flow<AudioMarkAsReadThreshold> =
    flowOf(AudioMarkAsReadThreshold.Fifty),
  private val markPostAsRead: suspend (postId: String) -> Unit = {},
  private val autoDeletePlayedDownloads: Flow<Boolean> = flowOf(false),
  private val deleteDownloadedAudio: suspend (postId: String) -> Unit = {},
) {

  @Inject
  constructor(
    audioPlayer: AudioPlayer,
    postRepository: PostRepository,
    rssRepository: RssRepository,
    settingsRepository: SettingsRepository,
    audioDownloadManager: AudioDownloadManager,
    dispatchersProvider: DispatchersProvider,
  ) : this(
    audioPlayer = audioPlayer,
    saveAudioProgress = { postId, progress, duration ->
      postRepository.updateAudioProgress(
        postId = postId,
        audioProgress = progress,
        audioDuration = duration,
      )
    },
    scope = CoroutineScope(SupervisorJob() + dispatchersProvider.io),
    audioMarkAsReadThreshold = settingsRepository.audioMarkAsReadThreshold,
    markPostAsRead = { postId ->
      val post = postRepository.postOrNull(postId)
      if (post != null && !post.read) {
        rssRepository.updatePostReadStatus(read = true, id = postId)
      }
    },
    autoDeletePlayedDownloads = settingsRepository.autoDeletePlayedAudioDownloads,
    deleteDownloadedAudio = { postId -> audioDownloadManager.removeDownload(postId) },
  )

  private var observeJob: Job? = null
  private var periodicSaveJob: Job? = null
  private var lastPersistedPostId: String? = null
  private var lastPersistedPosition: Long = -1L
  private var lastPersistedDuration: Long = -1L

  fun observe() {
    if (observeJob?.isActive == true) return

    observeJob =
      scope.launch {
        var lastActive: ActiveTrack? = null
        var wasPlaying = false
        var hasPlayedCurrentTrack = false
        var hasAutoMarkedCurrentTrack = false

        combine(
            audioPlayer.playbackState,
            audioMarkAsReadThreshold.distinctUntilChanged(),
            autoDeletePlayedDownloads.distinctUntilChanged(),
          ) { state, threshold, autoDelete ->
            Triple(state, threshold, autoDelete)
          }
          .collect { (state, threshold, autoDelete) ->
            val previous = lastActive
            val currentPostId = state.playingPostId?.takeUnless { state.isSpeech }
            val switchedPost = previous != null && previous.postId != currentPostId

            val trackToSaveBeforeSwitch =
              if (switchedPost && (previous.duration > 0L || hasPlayedCurrentTrack)) {
                previous
              } else {
                null
              }

            if (
              trackToSaveBeforeSwitch != null &&
                !hasAutoMarkedCurrentTrack &&
                trackToSaveBeforeSwitch.hasReachedThreshold(threshold)
            ) {
              markPostAsReadAsync(trackToSaveBeforeSwitch.postId)
            }

            if (
              trackToSaveBeforeSwitch != null && autoDelete && trackToSaveBeforeSwitch.isCompleted()
            ) {
              deleteDownloadedAudioAsync(trackToSaveBeforeSwitch.postId)
            }

            if (switchedPost) {
              hasPlayedCurrentTrack = false
              hasAutoMarkedCurrentTrack = false
            }
            if (state.isPlaying && currentPostId != null) {
              hasPlayedCurrentTrack = true
            }

            val currentTrack =
              if (currentPostId != null) {
                val samePost = previous?.postId == currentPostId
                val resolvedDuration =
                  when {
                    state.duration > 0L -> state.duration
                    samePost -> previous.duration
                    else -> 0L
                  }
                val resolvedPosition =
                  when {
                    state.currentPosition > 0L || state.duration > 0L -> state.currentPosition
                    samePost -> previous.position
                    else -> 0L
                  }
                ActiveTrack(
                  postId = currentPostId,
                  position = resolvedPosition,
                  duration = resolvedDuration,
                )
              } else {
                null
              }

            val isPlayingNow = state.isPlaying && currentPostId != null
            if (!isPlayingNow || switchedPost) {
              periodicSaveJob?.cancel()
              periodicSaveJob = null
            }

            if (trackToSaveBeforeSwitch != null) {
              saveTrackProgressAsync(trackToSaveBeforeSwitch, force = true)
            } else if (wasPlaying && !state.isPlaying && currentTrack != null) {
              saveTrackProgressAsync(currentTrack, force = true)
            }

            if (
              currentTrack != null &&
                !hasAutoMarkedCurrentTrack &&
                currentTrack.hasReachedThreshold(threshold)
            ) {
              hasAutoMarkedCurrentTrack = true
              markPostAsReadAsync(currentTrack.postId)
            }

            lastActive = currentTrack

            if (isPlayingNow && (periodicSaveJob == null || !wasPlaying || switchedPost)) {
              periodicSaveJob =
                scope.launch {
                  while (true) {
                    delay(PROGRESS_SAVE_INTERVAL)
                    val latestState = audioPlayer.playbackState.value
                    if (latestState.isSpeech) continue
                    val latestPostId = latestState.playingPostId ?: continue
                    saveTrackProgress(
                      ActiveTrack(
                        postId = latestPostId,
                        position = latestState.currentPosition,
                        duration = latestState.duration,
                      ),
                      force = false,
                    )
                  }
                }
            }

            wasPlaying = isPlayingNow
          }
      }
  }

  private fun markPostAsReadAsync(postId: String) {
    scope.launch {
      try {
        markPostAsRead(postId)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Logger.e(e) { "Failed to mark post as read for post=$postId" }
      }
    }
  }

  private fun deleteDownloadedAudioAsync(postId: String) {
    scope.launch {
      try {
        deleteDownloadedAudio(postId)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Logger.e(e) { "Failed to auto-delete downloaded audio for post=$postId" }
      }
    }
  }

  private fun saveTrackProgressAsync(track: ActiveTrack, force: Boolean = false) {
    if (track.position <= 0L) return
    scope.launch { saveTrackProgress(track, force = force) }
  }

  private suspend fun saveTrackProgress(track: ActiveTrack, force: Boolean) {
    if (track.position <= 0L) return
    val samePost = track.postId == lastPersistedPostId
    val durationUnchanged = track.duration == lastPersistedDuration
    val delta = abs(track.position - lastPersistedPosition)
    if (
      samePost &&
        durationUnchanged &&
        ((force && delta == 0L) || (!force && delta < MIN_PERIODIC_PROGRESS_DELTA_MILLIS))
    ) {
      return
    }
    try {
      saveAudioProgress(track.postId, track.position, track.duration)
      lastPersistedPostId = track.postId
      lastPersistedPosition = track.position
      lastPersistedDuration = track.duration
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Logger.e(e) { "Failed to save audio progress for post=${track.postId}" }
    }
  }

  private fun ActiveTrack.hasReachedThreshold(threshold: AudioMarkAsReadThreshold): Boolean =
    duration > 0L && position > 0L && (position.toFloat() / duration.toFloat()) >= threshold.value

  private fun ActiveTrack.isCompleted(): Boolean {
    if (duration <= 0L || position <= 0L) return false
    val nearEnd = position >= (duration - COMPLETION_TOLERANCE_MILLIS).coerceAtLeast(0L)
    val reachedRatio = (position.toFloat() / duration.toFloat()) >= COMPLETION_RATIO_THRESHOLD
    return nearEnd || reachedRatio
  }

  private data class ActiveTrack(val postId: String, val position: Long, val duration: Long)

  companion object {
    private val PROGRESS_SAVE_INTERVAL = 60.seconds
    private const val MIN_PERIODIC_PROGRESS_DELTA_MILLIS = 30_000L
    private const val COMPLETION_TOLERANCE_MILLIS = 10_000L
    private const val COMPLETION_RATIO_THRESHOLD = 0.95f
  }
}
