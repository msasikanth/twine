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
import kotlinx.serialization.Serializable

@Serializable
enum class HighlightColor {
  Amber,
  Green,
  Blue,
  Rose,
}

@Serializable
enum class HighlightContentSource {
  FeedContent,
  FullArticle,
}

@Serializable
enum class MarkdownExportFormat {
  Obsidian,
  Logseq,
}

@Immutable
data class PostHighlight(
  val id: String,
  val postId: String,
  val exactText: String,
  val markdownQuote: String,
  val prefix: String,
  val suffix: String,
  val positionRatio: Float,
  val color: HighlightColor,
  val note: String?,
  val contentSource: HighlightContentSource,
  val createdAt: Instant,
  val updatedAt: Instant,
  val isDeleted: Boolean = false,
)

@Immutable
data class PostNote(
  val postId: String,
  val note: String,
  val createdAt: Instant,
  val updatedAt: Instant,
  val isDeleted: Boolean = false,
)

@Immutable
data class AnnotatedPost(
  val post: ResolvedPost,
  val postNote: PostNote?,
  val highlights: List<PostHighlight>,
  val latestUpdatedAt: Instant,
)
