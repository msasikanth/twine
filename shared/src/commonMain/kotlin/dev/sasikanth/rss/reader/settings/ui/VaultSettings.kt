// SPDX-License-Identifier: GPL-3.0
package dev.sasikanth.rss.reader.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.data.vault.EncryptedSync
import dev.sasikanth.rss.reader.data.vault.VaultStatus
import kotlin.time.Instant
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.encryptedWebDavTitle
import twine.shared.generated.resources.encryptedWebDavUrlHint

@Composable
internal fun VaultSettings(
  vault: EncryptedSync,
  status: VaultStatus,
  otherService: Boolean,
  modifier: Modifier = Modifier,
) {
  var form by remember(status.active) { mutableStateOf(false) }
  var removing by remember(status.active) { mutableStateOf(false) }
  Column(
    modifier.fillMaxWidth().padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      stringResource(Res.string.encryptedWebDavTitle),
      style = MaterialTheme.typography.titleMedium,
    )
    if (status.message.isNotBlank())
      Text(status.message, style = MaterialTheme.typography.bodyMedium)
    if (status.lastSuccess > 0)
      Text(
        "Last sync  " + Instant.fromEpochMilliseconds(status.lastSuccess).toString(),
        style = MaterialTheme.typography.bodySmall,
      )
    if (status.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    when {
      otherService && !status.active ->
        Text("Sign out of the other service to set up a private vault.")
      removing -> {
        Text(
          "Disconnect this device? Pending sync history will be discarded. Your local articles and the remote vault will remain."
        )
        Row {
          TextButton(onClick = { removing = false }) { Text("Cancel") }
          TextButton(onClick = vault::disconnect, enabled = !status.busy) { Text("Disconnect") }
        }
      }
      form -> VaultForm(vault, status) { form = false }
      status.active -> {
        Button(onClick = vault::syncNow, enabled = !status.busy) { Text("Sync now") }
        Row {
          TextButton(onClick = { form = true }, enabled = !status.busy) { Text("Reconnect") }
          TextButton(onClick = { removing = true }, enabled = !status.busy) { Text("Disconnect") }
        }
      }
      else -> {
        Text(
          "Sync subscriptions, groups, recent headlines, reading state and bookmarks through a private WebDAV folder.",
          style = MaterialTheme.typography.bodyMedium,
        )
        Button(onClick = { form = true }, enabled = !status.busy) { Text("Set up encrypted sync") }
      }
    }
  }
}

@Composable
private fun VaultForm(vault: EncryptedSync, status: VaultStatus, cancel: () -> Unit) {
  var url by remember { mutableStateOf("") }
  var user by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var create by remember { mutableStateOf(false) }
  var code by remember { mutableStateOf("") }
  var saved by remember { mutableStateOf(false) }
  val enabled = !status.busy
  val width = Modifier.fillMaxWidth()
  val secure = KeyboardOptions(keyboardType = KeyboardType.Password)
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    if (!status.active) {
      Row {
        TextButton(
          onClick = {
            create = true
            code = vault.generate()
            saved = false
          },
          enabled = enabled && !create,
        ) {
          Text("Create vault")
        }
        TextButton(
          onClick = {
            create = false
            code = ""
          },
          enabled = enabled && create,
        ) {
          Text("Join vault")
        }
      }
    }
    Text(
      if (create) "Create a new vault in an existing folder."
      else "Use the same folder and recovery code as your first device."
    )
    OutlinedTextField(
      url,
      { url = it },
      width,
      enabled = enabled,
      label = { Text("HTTPS WebDAV folder") },
      supportingText = { Text(stringResource(Res.string.encryptedWebDavUrlHint)) },
      singleLine = true,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
    )
    OutlinedTextField(
      user,
      { user = it },
      width,
      enabled = enabled,
      label = { Text("Username") },
      singleLine = true,
    )
    OutlinedTextField(
      password,
      { password = it },
      width,
      enabled = enabled,
      label = { Text("App password") },
      singleLine = true,
      visualTransformation = PasswordVisualTransformation(),
      keyboardOptions = secure,
    )
    if (create) {
      Text(
        "Save this recovery code in a password manager. It unlocks the vault. Anyone with the code and files can read them."
      )
      SelectionContainer { Text(code, style = MaterialTheme.typography.bodyMedium) }
      Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = saved, onCheckedChange = { saved = it }, enabled = enabled)
        Text("I saved the recovery code")
      }
    } else {
      OutlinedTextField(
        code,
        { code = it.trim() },
        width,
        enabled = enabled,
        label = { Text("Recovery code") },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = secure,
      )
    }
    Text(
      "Connecting merges this device’s library with the vault. Export a backup first.",
      style = MaterialTheme.typography.bodySmall,
    )
    Row {
      Button(
        onClick = {
          vault.connect(url, user, password, code, create)
          if (status.active) cancel()
        },
        enabled =
          enabled && (!create || saved) && listOf(url, user, password, code).all { it.isNotBlank() },
      ) {
        Text(if (create) "Create and sync" else "Connect and sync")
      }
      TextButton(onClick = cancel, enabled = enabled) { Text("Cancel") }
    }
  }
}
