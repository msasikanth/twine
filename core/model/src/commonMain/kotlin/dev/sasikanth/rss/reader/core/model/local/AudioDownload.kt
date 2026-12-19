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

package dev.sasikanth.rss.reader.core.model.local

import androidx.compose.runtime.Immutable
import kotlin.time.Instant

enum class AudioDownloadStatus {
  QUEUED,
  DOWNLOADING,
  COMPLETED,
  FAILED;

  companion object {
    fun fromRaw(value: String): AudioDownloadStatus =
      entries.firstOrNull { it.name == value } ?: FAILED
  }
}

@Immutable
data class AudioDownload(
  val postId: String,
  val audioUrl: String,
  val status: AudioDownloadStatus,
  val localFileName: String?,
  val totalBytes: Long,
  val downloadedBytes: Long,
  val createdAt: Instant,
  val downloadedAt: Instant?,
) {
  val progress: Float?
    get() =
      if (totalBytes > 0L) {
        (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
      } else {
        null
      }
}

@Immutable
data class AudioDownloadsSummary(
  val completedCount: Int = 0,
  val activeCount: Int = 0,
  val failedCount: Int = 0,
  val totalBytes: Long = 0L,
) {
  val hasAnyDownloads: Boolean
    get() = completedCount > 0 || activeCount > 0 || failedCount > 0
}

@Immutable data class ActiveAudioDownloadItem(val download: AudioDownload, val post: ResolvedPost)
