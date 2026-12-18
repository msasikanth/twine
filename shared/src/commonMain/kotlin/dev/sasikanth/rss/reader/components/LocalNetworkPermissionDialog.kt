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

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.localNetworkPermissionContinue
import twine.shared.generated.resources.localNetworkPermissionOpenSettings
import twine.shared.generated.resources.localNetworkPermissionRationale
import twine.shared.generated.resources.localNetworkPermissionSettingsDesc
import twine.shared.generated.resources.localNetworkPermissionTitle

enum class LocalNetworkPermissionPrompt {
  Rationale,
  OpenSettings,
}

@Composable
internal fun LocalNetworkPermissionDialog(
  prompt: LocalNetworkPermissionPrompt?,
  onConfirm: () -> Unit,
  onOpenSettings: () -> Unit,
  onDismiss: () -> Unit,
) {
  when (prompt) {
    LocalNetworkPermissionPrompt.Rationale -> {
      AlertDialog(
        title = stringResource(Res.string.localNetworkPermissionTitle),
        text = stringResource(Res.string.localNetworkPermissionRationale),
        confirmText = stringResource(Res.string.localNetworkPermissionContinue),
        dismissText = stringResource(Res.string.buttonCancel),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
      )
    }
    LocalNetworkPermissionPrompt.OpenSettings -> {
      AlertDialog(
        title = stringResource(Res.string.localNetworkPermissionTitle),
        text = stringResource(Res.string.localNetworkPermissionSettingsDesc),
        confirmText = stringResource(Res.string.localNetworkPermissionOpenSettings),
        dismissText = stringResource(Res.string.buttonCancel),
        onConfirm = onOpenSettings,
        onDismiss = onDismiss,
      )
    }
    null -> Unit
  }
}
