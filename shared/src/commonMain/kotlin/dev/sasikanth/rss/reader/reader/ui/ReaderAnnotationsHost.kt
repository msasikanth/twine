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

package dev.sasikanth.rss.reader.reader.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import dev.sasikanth.rss.reader.app.LocalSnackbarHostState
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.core.model.local.MarkdownExportFormat
import dev.sasikanth.rss.reader.core.model.local.PostHighlight
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.data.export.MarkdownAnnotationsExporter
import dev.sasikanth.rss.reader.reader.page.ReaderPageViewModel
import dev.sasikanth.rss.reader.reader.page.ui.ReaderHighlightActions
import dev.sasikanth.rss.reader.reader.page.ui.ReaderHighlightScrollRequest
import dev.sasikanth.rss.reader.reader.page.ui.ReaderPageAnnotationsContext
import dev.sasikanth.rss.reader.share.LocalShareHandler
import dev.sasikanth.rss.reader.share.ShareResult
import dev.sasikanth.rss.reader.utils.toClipEntry
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.highlightCopied
import twine.shared.generated.resources.highlightSaved
import twine.shared.generated.resources.highlightsExportCopied
import twine.shared.generated.resources.highlightsExportFailed
import twine.shared.generated.resources.highlightsExportSuccess

@Composable
internal fun rememberReaderAnnotationsState(
  initialHighlightId: String?,
  initialPostId: String,
  settledPostId: String?,
  settledAnnotationsContext: ReaderPageAnnotationsContext?,
  onUpdateLastUsedHighlightColor: (HighlightColor) -> Unit,
): ReaderAnnotationsState {
  val coroutineScope = rememberCoroutineScope()
  val snackbarHostState = LocalSnackbarHostState.current
  val highlightSavedLabel = stringResource(Res.string.highlightSaved)
  val highlightCopiedLabel = stringResource(Res.string.highlightCopied)
  val currentOnUpdateLastUsedHighlightColor by rememberUpdatedState(onUpdateLastUsedHighlightColor)

  val showSheetState = remember { mutableStateOf(false) }
  var showSheet by showSheetState
  val editingHighlightState = remember { mutableStateOf<PostHighlight?>(null) }
  var editingHighlight by editingHighlightState
  val autoFocusEditingNoteState = remember { mutableStateOf(false) }
  var autoFocusEditingNote by autoFocusEditingNoteState
  var pendingJumpHighlightId by rememberSaveable { mutableStateOf(initialHighlightId) }
  var pendingJumpPostId by rememberSaveable {
    mutableStateOf<String?>(if (initialHighlightId != null) initialPostId else null)
  }
  var highlightScrollToken by remember { mutableLongStateOf(0L) }
  val highlightScrollRequestState = remember { mutableStateOf<ReaderHighlightScrollRequest?>(null) }
  var highlightScrollRequest by highlightScrollRequestState

  LaunchedEffect(
    pendingJumpHighlightId,
    pendingJumpPostId,
    settledPostId,
    settledAnnotationsContext?.resolvedTargetsById,
  ) {
    val jumpId = pendingJumpHighlightId ?: return@LaunchedEffect
    val postId = settledPostId ?: return@LaunchedEffect
    if (postId != pendingJumpPostId) return@LaunchedEffect
    val target = settledAnnotationsContext?.resolvedTargetsById?.get(jumpId)
    if (target != null) {
      highlightScrollRequest =
        ReaderHighlightScrollRequest(
          token = ++highlightScrollToken,
          highlightId = jumpId,
          target = target,
        )
      pendingJumpHighlightId = null
      pendingJumpPostId = null
    }
  }

  var lastPostId by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(settledPostId) {
    if (lastPostId != null && lastPostId != settledPostId) {
      editingHighlight = null
      showSheet = false
      highlightScrollRequest = null
    }
    lastPostId = settledPostId
  }

  val highlightActions =
    remember(coroutineScope, snackbarHostState, highlightSavedLabel, highlightCopiedLabel) {
      ReaderHighlightActions(
        onLastUsedColorChange = { color -> currentOnUpdateLastUsedHighlightColor(color) },
        onHighlightClick = { highlight, _ ->
          autoFocusEditingNote = false
          editingHighlight = highlight
        },
        onHighlightCreate = { saved, openNote ->
          if (openNote) {
            autoFocusEditingNote = true
            editingHighlight = saved
          } else {
            coroutineScope.launch { snackbarHostState.showSnackbar(highlightSavedLabel) }
          }
        },
        onSelectionFeedback = {
          coroutineScope.launch { snackbarHostState.showSnackbar(highlightCopiedLabel) }
        },
      )
    }
  val highlightActionsState = rememberUpdatedState(highlightActions)

  return remember {
    ReaderAnnotationsState(
      showSheetState = showSheetState,
      editingHighlightState = editingHighlightState,
      autoFocusEditingNoteState = autoFocusEditingNoteState,
      highlightScrollRequestState = highlightScrollRequestState,
      highlightActionsState = highlightActionsState,
      onOpenSheet = { showSheet = true },
      onDismissSheet = { showSheet = false },
      onEditHighlightFromSheet = { highlight ->
        showSheet = false
        autoFocusEditingNote = true
        editingHighlight = highlight
      },
      onJumpToHighlight = { postId, highlight, context, showFullArticleIfNeeded ->
        showSheet = false
        val target = context?.resolvedTargetsById?.get(highlight.id)
        if (target != null) {
          highlightScrollRequest =
            ReaderHighlightScrollRequest(
              token = ++highlightScrollToken,
              highlightId = highlight.id,
              target = target,
            )
        } else {
          pendingJumpPostId = postId
          pendingJumpHighlightId = highlight.id
          showFullArticleIfNeeded()
        }
      },
      onUpdateEditingColor = { newColor ->
        editingHighlight = editingHighlight?.copy(color = newColor)
      },
      onDismissEditor = { editingHighlight = null },
    )
  }
}

@Composable
internal fun ReaderAnnotationsSheetHost(
  annotationsState: ReaderAnnotationsState,
  settledPost: ResolvedPost?,
  settledPageViewModel: ReaderPageViewModel?,
  annotationsContext: ReaderPageAnnotationsContext?,
  exportFormat: MarkdownExportFormat,
  isDarkTheme: Boolean,
  exporter: MarkdownAnnotationsExporter,
  onExportFormatChange: (MarkdownExportFormat) -> Unit,
  modifier: Modifier = Modifier,
) {
  val coroutineScope = rememberCoroutineScope()
  if (!annotationsState.showSheet || settledPost == null || settledPageViewModel == null) return

  val clipboard = LocalClipboard.current
  val shareHandler = LocalShareHandler.current
  val snackbarHostState = LocalSnackbarHostState.current
  val exportCopiedLabel = stringResource(Res.string.highlightsExportCopied)
  val exportSuccessLabel = stringResource(Res.string.highlightsExportSuccess)
  val exportFailedLabel = stringResource(Res.string.highlightsExportFailed)

  ReaderAnnotationsSheet(
    modifier = modifier,
    postId = settledPost.id,
    postNote = annotationsContext?.postNote,
    highlights = annotationsContext?.highlights.orEmpty(),
    unmatchedHighlightIds = annotationsContext?.unmatchedHighlightIds.orEmpty(),
    exportFormat = exportFormat,
    isDarkTheme = isDarkTheme,
    onSavePostNote = { note -> settledPageViewModel.savePostNote(note) },
    onHighlightClick = { highlight ->
      annotationsState.jumpToHighlight(
        postId = settledPost.id,
        highlight = highlight,
        context = annotationsContext,
        showFullArticleIfNeeded = settledPageViewModel::showFullArticleIfNeeded,
      )
    },
    onEditHighlight = { highlight -> annotationsState.editHighlightFromSheet(highlight) },
    onExportFormatChange = onExportFormatChange,
    onCopyMarkdown = {
      coroutineScope.launch {
        val md = exporter.formatSinglePost(postId = settledPost.id, format = exportFormat)
        if (md != null) {
          clipboard.setClipEntry(md.toClipEntry())
          snackbarHostState.showSnackbar(exportCopiedLabel)
        }
      }
    },
    onSaveMarkdownFile = {
      coroutineScope.launch {
        val saved =
          runCatching {
              exporter.exportSinglePostToFile(postId = settledPost.id, format = exportFormat)
            }
            .getOrDefault(false)
        if (saved) {
          snackbarHostState.showSnackbar(exportSuccessLabel)
        }
      }
    },
    onShareMarkdown = {
      coroutineScope.launch {
        val md = exporter.formatSinglePost(postId = settledPost.id, format = exportFormat)
        if (md != null) {
          if (shareHandler.share(md) == ShareResult.CopiedToClipboard) {
            snackbarHostState.showSnackbar(exportCopiedLabel)
          }
        } else {
          snackbarHostState.showSnackbar(exportFailedLabel)
        }
      }
    },
    onDismiss = annotationsState::dismissSheet,
  )
}

@Composable
internal fun ReaderHighlightEditorHost(
  annotationsState: ReaderAnnotationsState,
  settledPageViewModel: ReaderPageViewModel?,
  isDarkTheme: Boolean,
  onUpdateLastUsedHighlightColor: (HighlightColor) -> Unit,
  modifier: Modifier = Modifier,
) {
  val coroutineScope = rememberCoroutineScope()
  val currentEditingHighlight = annotationsState.editingHighlight
  if (currentEditingHighlight == null || settledPageViewModel == null) return

  val clipboard = LocalClipboard.current
  val snackbarHostState = LocalSnackbarHostState.current
  val highlightCopiedLabel = stringResource(Res.string.highlightCopied)

  ReaderHighlightEditorSheet(
    modifier = modifier,
    highlight = currentEditingHighlight,
    isDarkTheme = isDarkTheme,
    autoFocusNote = annotationsState.autoFocusEditingNote,
    onColorChange = { newColor ->
      settledPageViewModel.updateHighlightColor(currentEditingHighlight.id, newColor)
      annotationsState.updateEditingHighlightColor(newColor)
      onUpdateLastUsedHighlightColor(newColor)
    },
    onSaveNote = { newNote ->
      settledPageViewModel.updateHighlightNote(currentEditingHighlight.id, newNote)
    },
    onCopyQuote = { quote ->
      coroutineScope.launch {
        clipboard.setClipEntry(quote.toClipEntry())
        snackbarHostState.showSnackbar(highlightCopiedLabel)
      }
    },
    onDelete = {
      settledPageViewModel.deleteHighlight(currentEditingHighlight.id)
      annotationsState.dismissEditor()
    },
    onDismiss = annotationsState::dismissEditor,
  )
}

@Stable
internal class ReaderAnnotationsState(
  private val showSheetState: State<Boolean>,
  private val editingHighlightState: State<PostHighlight?>,
  private val autoFocusEditingNoteState: State<Boolean>,
  private val highlightScrollRequestState: State<ReaderHighlightScrollRequest?>,
  private val highlightActionsState: State<ReaderHighlightActions>,
  private val onOpenSheet: () -> Unit,
  private val onDismissSheet: () -> Unit,
  private val onEditHighlightFromSheet: (PostHighlight) -> Unit,
  private val onJumpToHighlight:
    (
      postId: String,
      highlight: PostHighlight,
      context: ReaderPageAnnotationsContext?,
      showFullArticleIfNeeded: () -> Unit,
    ) -> Unit,
  private val onUpdateEditingColor: (HighlightColor) -> Unit,
  private val onDismissEditor: () -> Unit,
) {
  val showSheet: Boolean
    get() = showSheetState.value

  val editingHighlight: PostHighlight?
    get() = editingHighlightState.value

  val autoFocusEditingNote: Boolean
    get() = autoFocusEditingNoteState.value

  val highlightScrollRequest: ReaderHighlightScrollRequest?
    get() = highlightScrollRequestState.value

  val highlightActions: ReaderHighlightActions
    get() = highlightActionsState.value

  fun openSheet() {
    onOpenSheet()
  }

  fun dismissSheet() {
    onDismissSheet()
  }

  fun editHighlightFromSheet(highlight: PostHighlight) {
    onEditHighlightFromSheet(highlight)
  }

  fun jumpToHighlight(
    postId: String,
    highlight: PostHighlight,
    context: ReaderPageAnnotationsContext?,
    showFullArticleIfNeeded: () -> Unit,
  ) {
    onJumpToHighlight(postId, highlight, context, showFullArticleIfNeeded)
  }

  fun updateEditingHighlightColor(newColor: HighlightColor) {
    onUpdateEditingColor(newColor)
  }

  fun dismissEditor() {
    onDismissEditor()
  }
}
