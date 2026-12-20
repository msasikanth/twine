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

package dev.sasikanth.rss.reader.media.tts

import androidx.compose.runtime.Immutable

@Immutable
sealed interface ArticleTtsModelState {
  data object Unsupported : ArticleTtsModelState

  data object NotDownloaded : ArticleTtsModelState

  data class Downloading(
    val downloadedBytes: Long,
    val totalBytes: Long?,
    val isExtracting: Boolean = false,
  ) : ArticleTtsModelState {
    val progress: Float?
      get() =
        totalBytes?.takeIf { it > 0L }?.let { (downloadedBytes.toFloat() / it).coerceIn(0f, 1f) }
  }

  data class Ready(val sizeBytes: Long) : ArticleTtsModelState

  data class Error(val message: String?) : ArticleTtsModelState
}
