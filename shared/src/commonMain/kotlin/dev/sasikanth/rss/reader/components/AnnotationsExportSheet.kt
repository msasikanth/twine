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

package dev.sasikanth.rss.reader.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.core.model.local.MarkdownExportFormat
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.highlightsExport
import twine.shared.generated.resources.highlightsExportFormat
import twine.shared.generated.resources.highlightsExportFormatLogseq
import twine.shared.generated.resources.highlightsExportFormatObsidian
import twine.shared.generated.resources.highlightsExportOutput
import twine.shared.generated.resources.highlightsExportOutputSingle
import twine.shared.generated.resources.highlightsExportOutputZip
import twine.shared.generated.resources.highlightsExportTitle

@Composable
internal fun AnnotationsExportSheet(
  selectedFormat: MarkdownExportFormat,
  onFormatChange: (MarkdownExportFormat) -> Unit,
  onExport: (format: MarkdownExportFormat, asZip: Boolean) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  var asZip by remember { mutableStateOf(true) }

  ModalSheet(
    onDismissRequest = onDismiss,
    modifier = modifier,
    containerColor = colorScheme.surfaceContainerLow,
    contentColor = colorScheme.onSurface,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 24.dp)
          .padding(top = if (platform is Platform.Desktop) 0.dp else 4.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        text = stringResource(Res.string.highlightsExportTitle),
        style = MaterialTheme.typography.titleLarge,
        color = colorScheme.onSurface,
      )

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = stringResource(Res.string.highlightsExportFormat),
          style = MaterialTheme.typography.titleSmall,
          color = colorScheme.onSurfaceVariant,
        )
        ToggleableButtonGroup(
          items =
            listOf(
              ToggleableButtonItem(
                label = stringResource(Res.string.highlightsExportFormatObsidian),
                isSelected = selectedFormat == MarkdownExportFormat.Obsidian,
                identifier = MarkdownExportFormat.Obsidian,
              ),
              ToggleableButtonItem(
                label = stringResource(Res.string.highlightsExportFormatLogseq),
                isSelected = selectedFormat == MarkdownExportFormat.Logseq,
                identifier = MarkdownExportFormat.Logseq,
              ),
            ),
          modifier = Modifier.fillMaxWidth(),
          onItemSelect = { onFormatChange(it.identifier as MarkdownExportFormat) },
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = stringResource(Res.string.highlightsExportOutput),
          style = MaterialTheme.typography.titleSmall,
          color = colorScheme.onSurfaceVariant,
        )
        ToggleableButtonGroup(
          items =
            listOf(
              ToggleableButtonItem(
                label = stringResource(Res.string.highlightsExportOutputZip),
                isSelected = asZip,
                identifier = true,
              ),
              ToggleableButtonItem(
                label = stringResource(Res.string.highlightsExportOutputSingle),
                isSelected = !asZip,
                identifier = false,
              ),
            ),
          modifier = Modifier.fillMaxWidth(),
          onItemSelect = { asZip = it.identifier as Boolean },
        )
      }

      Spacer(Modifier.height(4.dp))

      InverseButton(
        text = stringResource(Res.string.highlightsExport),
        modifier = Modifier.fillMaxWidth(),
        onClick = {
          onExport(selectedFormat, asZip)
          onDismiss()
        },
      )
    }
  }
}
