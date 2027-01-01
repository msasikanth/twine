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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.CompactEmptyState
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.DropdownMenuDivider
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.IconButtonSize
import dev.sasikanth.rss.reader.components.InverseButton
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.MarkdownExportFormat
import dev.sasikanth.rss.reader.core.model.local.PostHighlight
import dev.sasikanth.rss.reader.core.model.local.PostNote
import dev.sasikanth.rss.reader.reader.highlights.HighlightedQuoteText
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.Copy
import dev.sasikanth.rss.reader.resources.icons.Download
import dev.sasikanth.rss.reader.resources.icons.Edit
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.Share
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.articleNoteHint
import twine.shared.generated.resources.edit
import twine.shared.generated.resources.highlightNoteSave
import twine.shared.generated.resources.highlightsExport
import twine.shared.generated.resources.highlightsExportCopyMarkdown
import twine.shared.generated.resources.highlightsExportFormatLogseq
import twine.shared.generated.resources.highlightsExportFormatObsidian
import twine.shared.generated.resources.highlightsExportSaveFile
import twine.shared.generated.resources.highlightsPlaceholder
import twine.shared.generated.resources.highlightsTitle
import twine.shared.generated.resources.highlightsUnmatchedIndicator
import twine.shared.generated.resources.notesTitle
import twine.shared.generated.resources.share

@Composable
internal fun ReaderAnnotationsSheet(
  postId: String,
  postNote: PostNote?,
  highlights: List<PostHighlight>,
  unmatchedHighlightIds: Set<String>,
  exportFormat: MarkdownExportFormat,
  isDarkTheme: Boolean,
  onSavePostNote: (String) -> Unit,
  onHighlightClick: (PostHighlight) -> Unit,
  onEditHighlight: (PostHighlight) -> Unit,
  onExportFormatChange: (MarkdownExportFormat) -> Unit,
  onCopyMarkdown: () -> Unit,
  onSaveMarkdownFile: () -> Unit,
  onShareMarkdown: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyles = LocalTranslucentStyles.current
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val listState = rememberLazyListState()
  val initialNote = postNote?.note.orEmpty()
  var noteText by remember(postId) { mutableStateOf(initialNote) }
  var lastSavedNote by remember(postId) { mutableStateOf(initialNote) }
  var showExportMenu by remember { mutableStateOf(false) }

  LaunchedEffect(postId, initialNote) {
    if (noteText.trim() == lastSavedNote.trim()) {
      noteText = initialNote
      lastSavedNote = initialNote
    }
  }

  val isDirty = noteText.trim() != lastSavedNote.trim()
  val hasAnnotations = highlights.isNotEmpty() || noteText.isNotBlank()

  val flushSave = {
    if (noteText.trim() != lastSavedNote.trim()) {
      val toSave = noteText
      lastSavedNote = toSave
      onSavePostNote(toSave)
    }
  }
  val currentFlushSave by rememberUpdatedState(flushSave)

  LaunchedEffect(postId, noteText) {
    if (noteText.trim() != lastSavedNote.trim()) {
      delay(500)
      currentFlushSave()
    }
  }

  DisposableEffect(postId) { onDispose { currentFlushSave() } }

  val dismissWithSave = {
    flushSave()
    onDismiss()
  }

  ModalSheet(
    onDismissRequest = dismissWithSave,
    modifier = modifier,
    containerColor = colorScheme.surfaceContainerLow,
    contentColor = colorScheme.onSurface,
    contentWindowInsets = {
      WindowInsets.systemBars
        .only(WindowInsetsSides.Bottom)
        .union(WindowInsets.ime.only(WindowInsetsSides.Bottom))
    },
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(max = 560.dp)
          .padding(top = if (platform is Platform.Desktop) 0.dp else 4.dp, bottom = 24.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = stringResource(Res.string.notesTitle),
          style = MaterialTheme.typography.titleLarge,
          color = colorScheme.onSurface,
        )

        if (hasAnnotations) {
          Box {
            TranslucentButton(
              text = stringResource(Res.string.highlightsExport),
              onClick = {
                flushSave()
                showExportMenu = true
              },
            )

            DropdownMenu(expanded = showExportMenu, onDismissRequest = { showExportMenu = false }) {
              DropdownMenuItem(
                text = stringResource(Res.string.highlightsExportCopyMarkdown),
                leadingIcon = TwineIcons.Copy,
                onClick = {
                  showExportMenu = false
                  onCopyMarkdown()
                },
              )
              DropdownMenuItem(
                text = stringResource(Res.string.highlightsExportSaveFile),
                leadingIcon = TwineIcons.Download,
                onClick = {
                  showExportMenu = false
                  onSaveMarkdownFile()
                },
              )
              if (platform !is Platform.Desktop) {
                DropdownMenuItem(
                  text = stringResource(Res.string.share),
                  leadingIcon = TwineIcons.Share,
                  onClick = {
                    showExportMenu = false
                    onShareMarkdown()
                  },
                )
              }
              DropdownMenuDivider()
              DropdownMenuItem(
                text = stringResource(Res.string.highlightsExportFormatObsidian),
                selected = exportFormat == MarkdownExportFormat.Obsidian,
                trailingIcon =
                  if (exportFormat == MarkdownExportFormat.Obsidian) TwineIcons.Check else null,
                onClick = { onExportFormatChange(MarkdownExportFormat.Obsidian) },
              )
              DropdownMenuItem(
                text = stringResource(Res.string.highlightsExportFormatLogseq),
                selected = exportFormat == MarkdownExportFormat.Logseq,
                trailingIcon =
                  if (exportFormat == MarkdownExportFormat.Logseq) TwineIcons.Check else null,
                onClick = { onExportFormatChange(MarkdownExportFormat.Logseq) },
              )
            }
          }
        }
      }

      Spacer(Modifier.height(16.dp))

      Box(
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 24.dp)
            .clip(ArticleNoteFieldShape)
            .background(translucentStyles.default.background)
            .border(1.dp, translucentStyles.default.outline, ArticleNoteFieldShape)
            .padding(horizontal = 16.dp, vertical = 12.dp)
      ) {
        if (noteText.isEmpty()) {
          Text(
            text = stringResource(Res.string.articleNoteHint),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
          )
        }
        BasicTextField(
          value = noteText,
          onValueChange = { noteText = it },
          modifier = Modifier.fillMaxWidth(),
          textStyle = MaterialTheme.typography.bodyMedium.copy(color = colorScheme.onSurface),
          cursorBrush = SolidColor(colorScheme.primary),
          minLines = 2,
          maxLines = 6,
        )
      }

      AnimatedVisibility(visible = isDirty) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 10.dp),
          horizontalArrangement = Arrangement.End,
        ) {
          InverseButton(
            text = stringResource(Res.string.highlightNoteSave),
            onClick = {
              flushSave()
              focusManager.clearFocus()
              keyboardController?.hide()
            },
          )
        }
      }

      Spacer(Modifier.height(16.dp))
      HorizontalDivider(
        modifier = Modifier.padding(horizontal = 24.dp),
        color = colorScheme.outlineVariant,
      )
      Spacer(Modifier.height(12.dp))

      if (highlights.isEmpty()) {
        CompactEmptyState(
          message = stringResource(Res.string.highlightsPlaceholder),
          contentPadding = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
        )
      } else {
        Text(
          text = "${stringResource(Res.string.highlightsTitle)} · ${highlights.size}",
          style = MaterialTheme.typography.labelMedium,
          color = colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(8.dp))

        val scrollbarHoverState = rememberScrollbarHoverState()
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .weight(1f, fill = false)
              .trackScrollbarHover(scrollbarHoverState)
        ) {
          LazyColumn(
            state = listState,
            modifier =
              Modifier.fillMaxWidth()
                .edgeToEdgeBottomFade(
                  scrollableState = listState,
                  includeNavigationBarInset = false,
                  fadeColor = colorScheme.surfaceContainerLow,
                ),
          ) {
            itemsIndexed(items = highlights, key = { _, h -> h.id }) { index, highlight ->
              val isUnmatched = highlight.id in unmatchedHighlightIds
              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .clickable {
                      flushSave()
                      onHighlightClick(highlight)
                    }
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Column(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  HighlightedQuoteText(
                    text = highlight.exactText,
                    highlightColor = highlight.color,
                    isDarkTheme = isDarkTheme,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colorScheme.onSurface,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                  )
                  if (!highlight.note.isNullOrBlank()) {
                    Text(
                      text = highlight.note!!,
                      style = MaterialTheme.typography.bodySmall,
                      color = colorScheme.onSurfaceVariant,
                      maxLines = 3,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  if (isUnmatched) {
                    Text(
                      text = stringResource(Res.string.highlightsUnmatchedIndicator),
                      style = MaterialTheme.typography.labelSmall,
                      color = colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                  }
                }

                IconButton(
                  icon = TwineIcons.Edit,
                  contentDescription = stringResource(Res.string.edit),
                  size = IconButtonSize.Small,
                  onClick = {
                    flushSave()
                    onEditHighlight(highlight)
                  },
                )
              }

              if (index < highlights.lastIndex) {
                HorizontalDivider(
                  modifier = Modifier.padding(horizontal = 24.dp),
                  color = colorScheme.outlineVariant.copy(alpha = 0.5f),
                )
              }
            }
          }

          VerticalScrollbar(
            listState = listState,
            hoverState = scrollbarHoverState,
            modifier =
              Modifier.align(Alignment.CenterEnd)
                .fillMaxHeight()
                .padding(top = 4.dp, bottom = 4.dp, end = 4.dp),
          )
        }
      }
    }
  }
}

private val ArticleNoteFieldShape = SmoothRoundedCornerShape(16.dp)
