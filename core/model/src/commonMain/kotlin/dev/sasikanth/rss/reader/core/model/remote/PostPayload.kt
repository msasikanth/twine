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
package dev.sasikanth.rss.reader.core.model.remote

import dev.sasikanth.rss.reader.core.model.local.MediaChapter

data class PostPayload(
  val title: String,
  val link: String,
  val description: String,
  val rawContent: String?,
  val fullContent: String?,
  val fullContentUnavailable: Boolean = false,
  val imageUrl: String?,
  val audioUrl: String? = null,
  val audioDuration: Long = 0L,
  val date: Long,
  val commentsLink: String?,
  val isDateParsedCorrectly: Boolean,
  val remoteId: String? = null,
  val chaptersUrl: String? = null,
  val chapters: List<MediaChapter> = emptyList(),
  val authors: List<String> = emptyList(),
  val guid: String? = null,
) {
  companion object {
    const val MAX_PREVIEW_DESCRIPTION_CHARS = 1_000

    fun truncatePreviewDescription(
      text: String,
      maxChars: Int = MAX_PREVIEW_DESCRIPTION_CHARS,
    ): String {
      if (text.length <= maxChars) return text
      var endIndex = maxChars
      if (endIndex > 0 && text[endIndex - 1].isHighSurrogate()) {
        endIndex--
      }
      return text.substring(0, endIndex)
    }
  }
}
