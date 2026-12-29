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
package dev.sasikanth.rss.reader.bookmarks

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.InvalidatingPagingSourceFactory
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.cachedIn
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.data.repository.BookmarkRepository
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.ObservableActiveReaderPost
import dev.sasikanth.rss.reader.data.repository.PostRepository
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.tatarka.inject.annotations.Inject

@Stable
@Inject
class BookmarksViewModel(
  private val bookmarkRepository: BookmarkRepository,
  private val feedRepository: FeedRepository,
  private val postRepository: PostRepository,
  private val observableActiveReaderPost: ObservableActiveReaderPost,
) : ViewModel() {

  val activeReaderPostId: StateFlow<String?> = observableActiveReaderPost.activePostId

  private val exitingPostIdsFlow = MutableStateFlow<Set<String>>(emptySet())
  private val pagingInvalidations = MutableSharedFlow<Unit>(extraBufferCapacity = 32)

  private val _state = MutableStateFlow(BookmarksState.DEFAULT)
  val state: StateFlow<BookmarksState>
    get() = _state

  init {
    exitingPostIdsFlow
      .onEach { ids -> _state.update { it.copy(exitingPostIds = ids.toPersistentSet()) } }
      .launchIn(viewModelScope)
    init()
  }

  fun dispatch(event: BookmarksEvent) {
    when (event) {
      is BookmarksEvent.OnPostBookmarkClick -> onPostBookmarkClicked(event.post)
      is BookmarksEvent.UpdatePostReadStatus ->
        updatePostReadStatus(event.postId, event.updatedReadStatus)
      is BookmarksEvent.FinishPostExit -> finishPostExit(event.postId)
    }
  }

  private fun finishPostExit(postId: String) {
    exitingPostIdsFlow.update { it - postId }
    pagingInvalidations.tryEmit(Unit)
  }

  private fun updatePostReadStatus(postId: String, updatedReadStatus: Boolean) {
    viewModelScope.launch {
      postRepository.updatePostReadStatus(read = updatedReadStatus, id = postId)
    }
  }

  private fun onPostBookmarkClicked(post: ResolvedPost) {
    if (post.bookmarked) {
      exitingPostIdsFlow.update { it + post.id }
    }
    viewModelScope.launch {
      if (feedRepository.hasFeed(post.sourceId) && postRepository.hasPost(post.id)) {
        bookmarkRepository.updateBookmarkStatus(bookmarked = !post.bookmarked, id = post.id)
      } else {
        bookmarkRepository.deleteBookmark(id = post.id)
      }
    }
  }

  private fun init() {
    val bookmarks =
      channelFlow {
          val factory = InvalidatingPagingSourceFactory {
            bookmarkRepository.bookmarks(sessionPostIds = exitingPostIdsFlow.value.toList())
          }
          val invalidationJob = launch { pagingInvalidations.collect { factory.invalidate() } }
          try {
            Pager(config = PagingConfig(pageSize = 20), pagingSourceFactory = factory)
              .flow
              .collect { send(it) }
          } finally {
            invalidationJob.cancel()
          }
        }
        .cachedIn(viewModelScope)

    _state.update { it.copy(bookmarks = bookmarks) }
  }
}
