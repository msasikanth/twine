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

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.sasikanth.rss.reader.core.model.local.AnnotatedPost
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.core.model.local.MarkdownExportFormat
import dev.sasikanth.rss.reader.core.model.local.PostHighlight
import dev.sasikanth.rss.reader.core.model.local.PostNote
import dev.sasikanth.rss.reader.data.export.MarkdownAnnotationsExporter
import dev.sasikanth.rss.reader.data.repository.AnnotationsRepository
import dev.sasikanth.rss.reader.data.repository.ObservableActiveReaderPost
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.tatarka.inject.annotations.Inject

@Stable
@Inject
class HighlightsViewModel(
  private val annotationsRepository: AnnotationsRepository,
  private val settingsRepository: SettingsRepository,
  private val markdownAnnotationsExporter: MarkdownAnnotationsExporter,
  private val observableActiveReaderPost: ObservableActiveReaderPost,
) : ViewModel() {

  val activeReaderPostId: StateFlow<String?> = observableActiveReaderPost.activePostId

  private val _state = MutableStateFlow(HighlightsState.DEFAULT)
  val state: StateFlow<HighlightsState>
    get() = _state

  private val _effects = MutableSharedFlow<HighlightsEffect>()
  val effects: SharedFlow<HighlightsEffect> = _effects.asSharedFlow()

  init {
    init()
  }

  fun dispatch(event: HighlightsEvent) {
    when (event) {
      is HighlightsEvent.UpdateExportFormat -> updateExportFormat(event.format)
      is HighlightsEvent.ExportAllHighlights -> exportAllHighlights(event.format, event.asZip)
      is HighlightsEvent.ExportPostHighlights -> exportPostHighlights(event.postId, event.format)
      is HighlightsEvent.UpdateHighlightColor -> updateHighlightColor(event.id, event.color)
      is HighlightsEvent.UpdateHighlightNote ->
        updateHighlightNote(event.id, event.postId, event.note)
      is HighlightsEvent.DeleteHighlight -> deleteHighlight(event.highlight)
      is HighlightsEvent.UndoDeleteHighlight -> undoDeleteHighlight(event.highlight)
      is HighlightsEvent.DeletePostAnnotations -> deletePostAnnotations(event.annotatedPost)
      is HighlightsEvent.UndoDeletePostAnnotations ->
        undoDeletePostAnnotations(event.highlights, event.postNote)
    }
  }

  suspend fun formatPostMarkdown(postId: String, format: MarkdownExportFormat): String? {
    return markdownAnnotationsExporter.formatSinglePost(postId = postId, format = format)
  }

  private fun updateExportFormat(format: MarkdownExportFormat) {
    _state.update { it.copy(exportFormat = format) }
    viewModelScope.launch { settingsRepository.updateMarkdownExportFormat(format) }
  }

  private fun exportAllHighlights(format: MarkdownExportFormat, asZip: Boolean) {
    viewModelScope.launch {
      _state.update { it.copy(isExporting = true) }
      val result = runCatching {
        markdownAnnotationsExporter.exportAllToFile(format = format, asZip = asZip)
      }
      _state.update { it.copy(isExporting = false) }
      result
        .onSuccess { saved -> if (saved) _effects.emit(HighlightsEffect.ExportSucceeded) }
        .onFailure { _effects.emit(HighlightsEffect.ExportFailed) }
    }
  }

  private fun exportPostHighlights(postId: String, format: MarkdownExportFormat) {
    viewModelScope.launch {
      val result = runCatching {
        markdownAnnotationsExporter.exportSinglePostToFile(postId = postId, format = format)
      }
      result
        .onSuccess { saved -> if (saved) _effects.emit(HighlightsEffect.ExportSucceeded) }
        .onFailure { _effects.emit(HighlightsEffect.ExportFailed) }
    }
  }

  private fun updateHighlightColor(id: String, color: HighlightColor) {
    viewModelScope.launch {
      annotationsRepository.updateHighlightColor(id = id, color = color)
      settingsRepository.updateLastUsedHighlightColor(color)
    }
  }

  private fun updateHighlightNote(id: String, postId: String, note: String?) {
    viewModelScope.launch {
      annotationsRepository.updateHighlightNote(id = id, postId = postId, note = note)
    }
  }

  private fun deleteHighlight(highlight: PostHighlight) {
    viewModelScope.launch {
      annotationsRepository.deleteHighlight(id = highlight.id, postId = highlight.postId)
      _effects.emit(HighlightsEffect.ShowDeleteHighlightUndo(highlight))
    }
  }

  private fun undoDeleteHighlight(highlight: PostHighlight) {
    viewModelScope.launch { annotationsRepository.restoreHighlight(highlight) }
  }

  private fun deletePostAnnotations(annotatedPost: AnnotatedPost) {
    viewModelScope.launch {
      annotationsRepository.deletePostAnnotations(postId = annotatedPost.post.id)
      _effects.emit(
        HighlightsEffect.ShowDeletePostAnnotationsUndo(
          highlights = annotatedPost.highlights,
          postNote = annotatedPost.postNote,
        )
      )
    }
  }

  private fun undoDeletePostAnnotations(highlights: List<PostHighlight>, postNote: PostNote?) {
    viewModelScope.launch {
      annotationsRepository.restorePostAnnotations(highlights = highlights, note = postNote)
    }
  }

  private fun init() {
    annotationsRepository
      .annotatedPostsFlow()
      .onEach { annotatedPosts ->
        _state.update { it.copy(annotatedPosts = annotatedPosts, hasLoaded = true) }
      }
      .launchIn(viewModelScope)

    settingsRepository.markdownExportFormat
      .onEach { format -> _state.update { it.copy(exportFormat = format) } }
      .launchIn(viewModelScope)
  }
}
