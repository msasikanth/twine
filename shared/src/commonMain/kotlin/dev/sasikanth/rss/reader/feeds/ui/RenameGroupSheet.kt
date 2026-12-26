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

package dev.sasikanth.rss.reader.feeds.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.InverseButton
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.TextField
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.utils.removeLineBreaks
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.actionRename
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.groupNameHint
import twine.shared.generated.resources.renameGroupTitle

@Composable
internal fun RenameGroupSheet(
  feedGroup: FeedGroup,
  onRename: (String) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val focusRequester = remember { FocusRequester() }
  var nameField by
    remember(feedGroup.id, feedGroup.name) {
      mutableStateOf(
        TextFieldValue(text = feedGroup.name, selection = TextRange(feedGroup.name.length))
      )
    }
  val trimmedName = nameField.text.trim()
  val canSave = trimmedName.isNotEmpty() && trimmedName != feedGroup.name.trim()

  LaunchedEffect(Unit) { focusRequester.requestFocus() }

  ModalSheet(
    onDismissRequest = onDismiss,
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
          .padding(horizontal = 24.dp)
          .padding(top = if (platform is Platform.Desktop) 0.dp else 4.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        text = stringResource(Res.string.renameGroupTitle),
        style = MaterialTheme.typography.titleLarge,
        color = colorScheme.onSurface,
      )

      TextField(
        modifier = Modifier.focusRequester(focusRequester),
        value = nameField,
        onValueChange = { nameField = it.copy(text = it.text.removeLineBreaks()) },
        hint = stringResource(Res.string.groupNameHint),
        keyboardOptions =
          KeyboardOptions(
            capitalization = KeyboardCapitalization.Words,
            imeAction = ImeAction.Done,
          ),
        keyboardActions =
          KeyboardActions(
            onDone = {
              if (canSave) {
                onRename(trimmedName)
              }
            }
          ),
      )

      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TranslucentButton(
          text = stringResource(Res.string.buttonCancel),
          modifier = Modifier.weight(1f),
          onClick = onDismiss,
        )
        Spacer(Modifier.requiredWidth(16.dp))
        InverseButton(
          text = stringResource(Res.string.actionRename),
          enabled = canSave,
          modifier = Modifier.weight(1f),
          onClick = { onRename(trimmedName) },
        )
      }
    }
  }
}
