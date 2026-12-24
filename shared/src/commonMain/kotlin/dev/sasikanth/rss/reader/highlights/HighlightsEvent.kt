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
package dev.sasikanth.rss.reader.highlights

import dev.sasikanth.rss.reader.core.model.local.AnnotatedPost
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.core.model.local.MarkdownExportFormat
import dev.sasikanth.rss.reader.core.model.local.PostHighlight
import dev.sasikanth.rss.reader.core.model.local.PostNote

sealed interface HighlightsEvent {

  data class UpdateExportFormat(val format: MarkdownExportFormat) : HighlightsEvent

  data class ExportAllHighlights(val format: MarkdownExportFormat, val asZip: Boolean) :
    HighlightsEvent

  data class ExportPostHighlights(val postId: String, val format: MarkdownExportFormat) :
    HighlightsEvent

  data class UpdateHighlightColor(val id: String, val color: HighlightColor) : HighlightsEvent

  data class UpdateHighlightNote(val id: String, val postId: String, val note: String?) :
    HighlightsEvent

  data class DeleteHighlight(val highlight: PostHighlight) : HighlightsEvent

  data class UndoDeleteHighlight(val highlight: PostHighlight) : HighlightsEvent

  data class DeletePostAnnotations(val annotatedPost: AnnotatedPost) : HighlightsEvent

  data class UndoDeletePostAnnotations(
    val highlights: List<PostHighlight>,
    val postNote: PostNote?,
  ) : HighlightsEvent
}
