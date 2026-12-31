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

package dev.sasikanth.rss.reader.home

import dev.sasikanth.rss.reader.data.repository.PostKey

sealed interface HomeEffect {
  data object RequestInAppRating : HomeEffect

  data class ShowMarkAsReadUndoSnackbar(
    val markedPosts: Set<PostKey>,
    val scrollToAnchor: PostKey? = null,
  ) : HomeEffect

  data class AnimatePostExits(val orderedPostIds: List<String>, val playReadBeat: Boolean) :
    HomeEffect

  data object AnimateBulkListExit : HomeEffect

  data class CancelPostExits(val postIds: Set<String>) : HomeEffect

  sealed interface SyncReaderOnPostExit : HomeEffect {
    data object CloseReader : SyncReaderOnPostExit

    data class AdvanceIfActiveExited(
      val exitedPostIds: Set<String>,
      val anchorPostId: String? = null,
      val allBeforeAnchorRemoved: Boolean = false,
    ) : SyncReaderOnPostExit
  }
}
