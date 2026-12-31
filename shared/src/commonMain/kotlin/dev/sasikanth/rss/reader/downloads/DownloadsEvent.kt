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

import dev.sasikanth.rss.reader.core.model.local.ResolvedPost

sealed interface DownloadsEvent {
  data class CancelDownload(val postId: String) : DownloadsEvent

  data class RetryDownload(val post: ResolvedPost) : DownloadsEvent

  data class RemoveDownload(val postId: String) : DownloadsEvent

  data object ClearAllDownloads : DownloadsEvent

  data class OnPostBookmarkClick(val post: ResolvedPost) : DownloadsEvent

  data class UpdatePostReadStatus(val postId: String, val updatedReadStatus: Boolean) :
    DownloadsEvent

  data class CommitPendingRemoval(val postId: String) : DownloadsEvent
}
