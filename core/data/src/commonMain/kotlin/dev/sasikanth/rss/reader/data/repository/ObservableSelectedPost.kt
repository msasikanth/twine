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
import kotlinx.coroutines.flow.getAndUpdate
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class ObservableSelectedPost {

  private val tokenCounter = MutableStateFlow(0L)
  private val _selectedPost = MutableStateFlow<SelectedPost?>(null)
  val selectedPost: StateFlow<SelectedPost?> = _selectedPost

  fun updateSelectedPost(index: Int, postId: String?) {
    if (postId == null) {
      clear()
      return
    }
    val nextToken = tokenCounter.getAndUpdate { it + 1L } + 1L
    _selectedPost.value = SelectedPost(index = index, id = postId, token = nextToken)
  }

  fun clear() {
    _selectedPost.value = null
  }
}

/**
 * Reader-to-Home post handoff event. [index] is in home list order: featured pager pages first,
 * then list posts. [token] increases monotonically for every published handoff so consumers can
 * handle each swipe exactly once.
 */
data class SelectedPost(val index: Int, val id: String?, val token: Long = 0L)
