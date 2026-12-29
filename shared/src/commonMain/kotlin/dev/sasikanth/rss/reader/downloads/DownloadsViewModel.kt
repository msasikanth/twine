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
import dev.sasikanth.rss.reader.data.repository.BookmarkRepository
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.ObservableActiveReaderPost
import dev.sasikanth.rss.reader.data.repository.PostRepository
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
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
  private val bookmarkRepository: BookmarkRepository,
  private val feedRepository: FeedRepository,
  private val postRepository: PostRepository,
  observableActiveReaderPost: ObservableActiveReaderPost,
) : ViewModel() {

  val activeReaderPostId: StateFlow<String?> = observableActiveReaderPost.activePostId

  private val pendingRemovals = mutableMapOf<String, PendingRemoval>()
  private val exitingPostIdsFlow = MutableStateFlow<Set<String>>(emptySet())

  private val _state = MutableStateFlow(DownloadsState.DEFAULT)
  val state: StateFlow<DownloadsState>
    get() = _state

  init {
    exitingPostIdsFlow
      .onEach { ids -> _state.update { it.copy(exitingPostIds = ids.toPersistentSet()) } }
      .launchIn(viewModelScope)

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
      is DownloadsEvent.CancelDownload -> schedulePendingRemoval(event.postId, isCancel = true)
      is DownloadsEvent.RetryDownload -> audioDownloadManager.download(event.post)
      is DownloadsEvent.RemoveDownload -> schedulePendingRemoval(event.postId, isCancel = false)
      is DownloadsEvent.CommitPendingRemoval -> commitPendingRemoval(event.postId)
      DownloadsEvent.ClearAllDownloads -> {
        pendingRemovals.values.forEach { it.timeoutJob?.cancel() }
        pendingRemovals.clear()
        exitingPostIdsFlow.value = emptySet()
        viewModelScope.launch { audioDownloadManager.clearAllDownloads() }
      }
      is DownloadsEvent.OnPostBookmarkClick -> onPostBookmarkClicked(event.post)
      is DownloadsEvent.UpdatePostReadStatus -> {
        viewModelScope.launch {
          postRepository.updatePostReadStatus(read = event.updatedReadStatus, id = event.postId)
        }
      }
    }
  }

  private fun schedulePendingRemoval(postId: String, isCancel: Boolean) {
    if (postId in pendingRemovals) return
    val removal = PendingRemoval(isCancel = isCancel)
    removal.timeoutJob =
      viewModelScope.launch {
        delay(PENDING_REMOVAL_TIMEOUT_MS)
        commitPendingRemoval(postId)
      }
    pendingRemovals[postId] = removal
    exitingPostIdsFlow.update { it + postId }
  }

  private fun commitPendingRemoval(postId: String) {
    val removal = pendingRemovals.remove(postId) ?: return
    removal.timeoutJob?.cancel()
    exitingPostIdsFlow.update { it - postId }
    if (removal.isCancel) {
      audioDownloadManager.cancelDownload(postId)
    } else {
      viewModelScope.launch { audioDownloadManager.removeDownload(postId) }
    }
  }

  override fun onCleared() {
    super.onCleared()
    if (pendingRemovals.isEmpty()) return
    val remaining = pendingRemovals.entries.map { it.key to it.value }
    pendingRemovals.clear()
    remaining.forEach { (postId, removal) ->
      removal.timeoutJob?.cancel()
      if (removal.isCancel) {
        audioDownloadManager.cancelDownload(postId)
      } else {
        CoroutineScope(NonCancellable + Dispatchers.Default).launch {
          audioDownloadManager.removeDownload(postId)
        }
      }
    }
  }

  private class PendingRemoval(val isCancel: Boolean, var timeoutJob: Job? = null)

  private companion object {
    const val PENDING_REMOVAL_TIMEOUT_MS = 450L
  }

  private fun onPostBookmarkClicked(post: ResolvedPost) {
    viewModelScope.launch {
      if (feedRepository.hasFeed(post.sourceId) && postRepository.hasPost(post.id)) {
        bookmarkRepository.updateBookmarkStatus(bookmarked = !post.bookmarked, id = post.id)
      } else {
        bookmarkRepository.deleteBookmark(id = post.id)
      }
    }
  }
}
