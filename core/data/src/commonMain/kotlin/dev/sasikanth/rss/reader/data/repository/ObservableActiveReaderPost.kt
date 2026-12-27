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

package dev.sasikanth.rss.reader.data.repository

import dev.sasikanth.rss.reader.di.scopes.AppScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import me.tatarka.inject.annotations.Inject

/**
 * Post currently open in the reader, if any. Unlike [ObservableSelectedPost] this is not updated by
 * list scrolling, so lists beside the reader in a split layout can highlight the open post.
 *
 * Also tracks every post visited during the current reader session, so a split-layout list filtered
 * to unread can keep showing posts the reader has already marked read instead of yanking them out
 * from under the user mid-session. The set is cleared once the reader closes.
 */
@Inject
@AppScope
class ObservableActiveReaderPost {

  private val _activePostId = MutableStateFlow<String?>(null)
  val activePostId: StateFlow<String?> = _activePostId

  private val _openedPostIds = MutableStateFlow<Set<String>>(emptySet())
  val openedPostIds: StateFlow<Set<String>> = _openedPostIds

  private val _pendingExitPostIds = MutableStateFlow<Set<String>>(emptySet())
  val pendingExitPostIds: StateFlow<Set<String>> = _pendingExitPostIds

  private val _unpinnedPostIds = MutableStateFlow<Set<String>>(emptySet())
  val unpinnedPostIds: StateFlow<Set<String>> = _unpinnedPostIds

  fun updateActivePost(postId: String?) {
    _activePostId.value = postId
    if (postId == null) {
      _unpinnedPostIds.value = emptySet()
    }
  }

  fun addOpenedPost(postId: String) {
    _openedPostIds.update { it + postId }
    _pendingExitPostIds.update { if (postId in it) it - postId else it }
    _unpinnedPostIds.update { if (postId in it) it - postId else it }
  }

  fun removeOpenedPosts(postIds: Set<String>) {
    if (postIds.isNotEmpty()) {
      _openedPostIds.update { it - postIds }
      _pendingExitPostIds.update { it - postIds }
      _unpinnedPostIds.update { it - postIds }
    }
  }

  fun unpinPosts(postIds: Set<String>) {
    if (postIds.isNotEmpty()) {
      _openedPostIds.update { it - postIds }
      _pendingExitPostIds.update { it - postIds }
      if (_activePostId.value != null) {
        _unpinnedPostIds.update { it + postIds }
      }
    }
  }

  fun unpinAllOpenedPosts() {
    val toUnpin = _openedPostIds.value + setOfNotNull(_activePostId.value)
    _openedPostIds.value = emptySet()
    _pendingExitPostIds.value = emptySet()
    if (_activePostId.value != null && toUnpin.isNotEmpty()) {
      _unpinnedPostIds.update { it + toUnpin }
    }
  }

  fun allPinnedPostIds(): Set<String> = _openedPostIds.value + _pendingExitPostIds.value

  fun consumePendingExitPostIds(postIds: Set<String>) {
    if (postIds.isNotEmpty()) {
      _pendingExitPostIds.update { it - postIds }
    }
  }

  fun clearPendingExitPostIds() {
    _pendingExitPostIds.value = emptySet()
  }

  // A replaced reader can be cleared after its replacement has already published, so only
  // the owner may clear - otherwise the replacement's opened posts would be wiped too.
  fun clearIfActive(postId: String?, exitedReadPostIds: Set<String> = emptySet()) {
    if (_activePostId.compareAndSet(postId, null)) {
      val previouslyOpened = _openedPostIds.value
      val unpinned = _unpinnedPostIds.value
      _openedPostIds.value = emptySet()
      _unpinnedPostIds.value = emptySet()
      val pendingExits = (previouslyOpened + exitedReadPostIds) - unpinned
      if (pendingExits.isNotEmpty()) {
        _pendingExitPostIds.update { it + pendingExits }
      }
    }
  }
}
