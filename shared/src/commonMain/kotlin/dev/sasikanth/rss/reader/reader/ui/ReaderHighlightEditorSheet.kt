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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.InverseButton
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.core.model.local.PostHighlight
import dev.sasikanth.rss.reader.resources.icons.Copy
import dev.sasikanth.rss.reader.resources.icons.DeleteOutline
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonChange
import twine.shared.generated.resources.highlightCopyQuote
import twine.shared.generated.resources.highlightDelete
import twine.shared.generated.resources.highlightNoteHint

@Composable
internal fun ReaderHighlightEditorSheet(
  highlight: PostHighlight,
  isDarkTheme: Boolean,
  autoFocusNote: Boolean,
  onColorChange: (HighlightColor) -> Unit,
  onSaveNote: (String) -> Unit,
  onCopyQuote: (String) -> Unit,
  onDelete: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  var noteText by remember(highlight.id) { mutableStateOf(highlight.note.orEmpty()) }
  val focusRequester = remember { FocusRequester() }

  LaunchedEffect(highlight.id, autoFocusNote) {
    if (autoFocusNote) {
      focusRequester.requestFocus()
    }
  }

  val saveAndDismiss = {
    if (noteText.trim() != highlight.note.orEmpty().trim()) {
      onSaveNote(noteText)
    }
    onDismiss()
  }

  ModalSheet(
    onDismissRequest = saveAndDismiss,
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
          .padding(top = if (platform is Platform.Desktop) 0.dp else 4.dp, bottom = 24.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 17.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        HighlightColorPicker(
          selectedColor = highlight.color,
          isDarkTheme = isDarkTheme,
          onColorSelect = onColorChange,
          horizontalSpacing = 4.dp,
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            icon = TwineIcons.Copy,
            contentDescription = stringResource(Res.string.highlightCopyQuote),
            onClick = { onCopyQuote(highlight.exactText) },
          )
          IconButton(
            icon = TwineIcons.DeleteOutline,
            contentDescription = stringResource(Res.string.highlightDelete),
            tint = colorScheme.error,
            onClick = onDelete,
          )
        }
      }

      Spacer(Modifier.height(12.dp))

      Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        Text(
          text = highlight.exactText,
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
        )

        Spacer(Modifier.height(16.dp))
        HorizontalDivider(color = colorScheme.outlineVariant)
        Spacer(Modifier.height(12.dp))

        Box(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
          if (noteText.isEmpty()) {
            Text(
              text = stringResource(Res.string.highlightNoteHint),
              style = MaterialTheme.typography.bodyLarge,
              color = colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            )
          }
          BasicTextField(
            value = noteText,
            onValueChange = { noteText = it },
            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colorScheme.onSurface),
            cursorBrush = SolidColor(colorScheme.primary),
            minLines = 3,
            maxLines = 8,
          )
        }

        Spacer(Modifier.height(16.dp))

        InverseButton(
          text = stringResource(Res.string.buttonChange),
          modifier = Modifier.fillMaxWidth(),
          onClick = saveAndDismiss,
        )
      }
    }
  }
}
