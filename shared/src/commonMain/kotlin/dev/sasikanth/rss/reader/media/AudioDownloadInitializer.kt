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

import dev.sasikanth.rss.reader.data.audio.AudioDownloadManager
import dev.sasikanth.rss.reader.data.repository.AudioDownloadRepository
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.initializers.Initializer
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class AudioDownloadInitializer(
  private val audioDownloadManager: AudioDownloadManager,
  private val audioDownloadRepository: AudioDownloadRepository,
  private val audioPlayer: AudioPlayer,
  private val dispatchersProvider: DispatchersProvider,
) : Initializer {

  private val scope = CoroutineScope(SupervisorJob() + dispatchersProvider.io)

  override fun initialize() {
    audioDownloadManager.setBeforeDeleteHook { postIds ->
      withContext(dispatchersProvider.main) {
        val playingPostId = audioPlayer.playbackState.value.playingPostId
        if (playingPostId != null && playingPostId in postIds) {
          audioPlayer.stop()
        }
      }
    }

    scope.launch {
      delay(1500.milliseconds)
      audioDownloadManager.reconcileOnStartup()
    }

    scope.launch {
      var previousFiles: Set<String>? = null
      audioDownloadRepository.observeAllLocalFileNames().distinctUntilChanged().collect {
        currentFiles ->
        val previous = previousFiles
        if (previous != null && (previous - currentFiles).isNotEmpty()) {
          audioDownloadManager.pruneOrphanFiles()
        }
        previousFiles = currentFiles
      }
    }
  }
}
