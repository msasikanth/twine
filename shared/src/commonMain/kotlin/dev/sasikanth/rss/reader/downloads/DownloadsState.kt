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

import androidx.compose.runtime.Immutable
import androidx.paging.PagingData
import dev.sasikanth.rss.reader.core.model.local.ActiveAudioDownloadItem
import dev.sasikanth.rss.reader.core.model.local.AudioDownload
import dev.sasikanth.rss.reader.core.model.local.AudioDownloadsSummary
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

@Immutable
data class DownloadsState(
  val activeDownloads: ImmutableList<ActiveAudioDownloadItem>,
  val downloadedPosts: Flow<PagingData<ResolvedPost>>,
  val downloadsByPostId: ImmutableMap<String, AudioDownload>,
  val summary: AudioDownloadsSummary,
  val exitingPostIds: ImmutableSet<String> = persistentSetOf(),
) {
  companion object {
    val DEFAULT =
      DownloadsState(
        activeDownloads = persistentListOf(),
        downloadedPosts = emptyFlow(),
        downloadsByPostId = persistentMapOf(),
        summary = AudioDownloadsSummary(),
      )
  }
}
