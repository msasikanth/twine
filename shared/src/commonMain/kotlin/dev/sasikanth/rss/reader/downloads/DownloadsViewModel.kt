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

package dev.sasikanth.rss.reader.downloads

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.cachedIn
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.data.audio.AudioDownloadManager
import dev.sasikanth.rss.reader.data.repository.AudioDownloadRepository
import dev.sasikanth.rss.reader.data.repository.ObservableActiveReaderPost
import dev.sasikanth.rss.reader.data.repository.RssRepository
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.tatarka.inject.annotations.Inject

@Stable
@Inject
class DownloadsViewModel(
  private val audioDownloadRepository: AudioDownloadRepository,
  private val audioDownloadManager: AudioDownloadManager,
  private val rssRepository: RssRepository,
  observableActiveReaderPost: ObservableActiveReaderPost,
) : ViewModel() {

  val activeReaderPostId: StateFlow<String?> = observableActiveReaderPost.activePostId

  private val _state = MutableStateFlow(DownloadsState.DEFAULT)
  val state: StateFlow<DownloadsState>
    get() = _state

  init {
    val downloadedPosts =
      Pager(config = PagingConfig(pageSize = 20)) { audioDownloadRepository.downloadedPosts() }
        .flow
        .cachedIn(viewModelScope)
    _state.update { it.copy(downloadedPosts = downloadedPosts) }

    combine(
        audioDownloadRepository.observeActiveAndFailedItems(),
        audioDownloadManager.downloadsByPostId,
        audioDownloadRepository.observeSummary(),
      ) { activeItems, liveDownloads, summary ->
        val mergedActive =
          activeItems.map { item ->
            val live = liveDownloads[item.download.postId]
            if (live != null) item.copy(download = live) else item
          }
        Triple(mergedActive.toImmutableList(), liveDownloads.toImmutableMap(), summary)
      }
      .onEach { (activeItems, liveDownloads, summary) ->
        _state.update {
          it.copy(
            activeDownloads = activeItems,
            downloadsByPostId = liveDownloads,
            summary = summary,
          )
        }
      }
      .launchIn(viewModelScope)
  }

  fun dispatch(event: DownloadsEvent) {
    when (event) {
      is DownloadsEvent.CancelDownload -> audioDownloadManager.cancelDownload(event.postId)
      is DownloadsEvent.RetryDownload -> audioDownloadManager.download(event.post)
      is DownloadsEvent.RemoveDownload -> {
        viewModelScope.launch { audioDownloadManager.removeDownload(event.postId) }
      }
      DownloadsEvent.ClearAllDownloads -> {
        viewModelScope.launch { audioDownloadManager.clearAllDownloads() }
      }
      is DownloadsEvent.OnPostBookmarkClick -> onPostBookmarkClicked(event.post)
      is DownloadsEvent.UpdatePostReadStatus -> {
        viewModelScope.launch {
          rssRepository.updatePostReadStatus(read = event.updatedReadStatus, id = event.postId)
        }
      }
    }
  }

  private fun onPostBookmarkClicked(post: ResolvedPost) {
    viewModelScope.launch {
      if (rssRepository.hasFeed(post.sourceId) && rssRepository.hasPost(post.id)) {
        rssRepository.updateBookmarkStatus(bookmarked = !post.bookmarked, id = post.id)
      } else {
        rssRepository.deleteBookmark(id = post.id)
      }
    }
  }
}
