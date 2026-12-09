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

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.Visibility
import dev.sasikanth.rss.reader.resources.icons.VisibilityOff
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.hidePassword
import twine.shared.generated.resources.showPassword

@Composable
fun TextField(
  value: String,
  onValueChange: (String) -> Unit,
  hint: String,
  modifier: Modifier = Modifier,
  keyboardActions: KeyboardActions = KeyboardActions(),
  keyboardOptions: KeyboardOptions = KeyboardOptions(),
  enabled: Boolean = true,
  isError: Boolean = false,
  shape: Shape = RoundedCornerShape(50),
  trailingIcon: @Composable (() -> Unit)? = null,
  supportingText: @Composable (() -> Unit)? = null,
) {
  val translucentStyles = LocalTranslucentStyles.current
  val colorScheme = AppTheme.colorScheme

  androidx.compose.material3.OutlinedTextField(
    modifier = modifier.fillMaxWidth(),
    value = value,
    onValueChange = onValueChange,
    keyboardOptions = keyboardOptions,
    keyboardActions = keyboardActions,
    singleLine = true,
    textStyle = MaterialTheme.typography.bodyMedium,
    shape = shape,
    enabled = enabled,
    isError = isError,
    colors =
      OutlinedTextFieldDefaults.colors(
        focusedTextColor = colorScheme.onSurface,
        unfocusedTextColor = colorScheme.onSurface,
        disabledTextColor = colorScheme.onSurface.copy(alpha = 0.38f),
        errorTextColor = colorScheme.onSurface,
        unfocusedContainerColor = translucentStyles.default.background,
        focusedContainerColor = translucentStyles.default.background,
        disabledContainerColor = colorScheme.onSurface.copy(alpha = 0.04f),
        errorContainerColor = translucentStyles.default.background,
        cursorColor = colorScheme.primary,
        errorCursorColor = colorScheme.error,
        selectionColors =
          TextSelectionColors(
            handleColor = colorScheme.primary,
            backgroundColor = colorScheme.primary.copy(alpha = 0.4f),
          ),
        unfocusedBorderColor = translucentStyles.default.outline,
        focusedBorderColor = translucentStyles.default.outline,
        disabledBorderColor = colorScheme.onSurface.copy(alpha = 0.08f),
        errorBorderColor = colorScheme.error,
      ),
    placeholder = {
      Text(
        text = hint,
        style = MaterialTheme.typography.bodyMedium,
        color = colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
      )
    },
    supportingText = supportingText,
    trailingIcon = trailingIcon,
  )
}

@Composable
fun PasswordTextField(
  value: String,
  onValueChange: (String) -> Unit,
  hint: String,
  modifier: Modifier = Modifier,
  onKeyboardAction: KeyboardActionHandler? = null,
  keyboardOptions: KeyboardOptions =
    KeyboardOptions(
      autoCorrectEnabled = false,
      keyboardType = KeyboardType.Password,
      imeAction = ImeAction.Done,
    ),
  enabled: Boolean = true,
  isError: Boolean = false,
  shape: Shape = RoundedCornerShape(50),
  showVisibilityToggle: Boolean = true,
  trailingIcon: @Composable (() -> Unit)? = null,
  supportingText: @Composable (() -> Unit)? = null,
) {
  val translucentStyles = LocalTranslucentStyles.current
  val colorScheme = AppTheme.colorScheme
  val state = rememberTextFieldState(initialText = value)
  val currentValue by rememberUpdatedState(value)
  val currentOnValueChange by rememberUpdatedState(onValueChange)
  var isPasswordVisible by remember { mutableStateOf(false) }

  LaunchedEffect(value) {
    if (state.text.toString() != value) {
      state.setTextAndPlaceCursorAtEnd(value)
    }
  }

  LaunchedEffect(state) {
    snapshotFlow { state.text.toString() }
      .collect {
        if (it != currentValue) {
          currentOnValueChange(it)
        }
      }
  }

  val resolvedTrailingIcon: (@Composable () -> Unit)? =
    trailingIcon
      ?: if (showVisibilityToggle) {
        {
          IconButton(
            icon = if (isPasswordVisible) TwineIcons.VisibilityOff else TwineIcons.Visibility,
            contentDescription =
              stringResource(
                if (isPasswordVisible) Res.string.hidePassword else Res.string.showPassword
              ),
            enabled = enabled,
            tint = colorScheme.onSurfaceVariant,
            onClick = { isPasswordVisible = !isPasswordVisible },
          )
        }
      } else {
        null
      }

  OutlinedSecureTextField(
    modifier = modifier.fillMaxWidth(),
    state = state,
    keyboardOptions = keyboardOptions,
    onKeyboardAction = onKeyboardAction,
    textObfuscationMode =
      if (isPasswordVisible) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
    textStyle = MaterialTheme.typography.bodyMedium,
    shape = shape,
    enabled = enabled,
    isError = isError,
    colors =
      OutlinedTextFieldDefaults.colors(
        focusedTextColor = colorScheme.onSurface,
        unfocusedTextColor = colorScheme.onSurface,
        disabledTextColor = colorScheme.onSurface.copy(alpha = 0.38f),
        errorTextColor = colorScheme.onSurface,
        unfocusedContainerColor = translucentStyles.default.background,
        focusedContainerColor = translucentStyles.default.background,
        disabledContainerColor = colorScheme.onSurface.copy(alpha = 0.04f),
        errorContainerColor = translucentStyles.default.background,
        cursorColor = colorScheme.primary,
        errorCursorColor = colorScheme.error,
        selectionColors =
          TextSelectionColors(
            handleColor = colorScheme.primary,
            backgroundColor = colorScheme.primary.copy(alpha = 0.4f),
          ),
        unfocusedBorderColor = translucentStyles.default.outline,
        focusedBorderColor = translucentStyles.default.outline,
        disabledBorderColor = colorScheme.onSurface.copy(alpha = 0.08f),
        errorBorderColor = colorScheme.error,
      ),
    placeholder = {
      Text(
        text = hint,
        style = MaterialTheme.typography.bodyMedium,
        color = colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
      )
    },
    supportingText = supportingText,
    trailingIcon = resolvedTrailingIcon,
  )
}

@Composable
fun TextField(
  value: TextFieldValue,
  onValueChange: (TextFieldValue) -> Unit,
  hint: String,
  modifier: Modifier = Modifier,
  keyboardActions: KeyboardActions = KeyboardActions(),
  keyboardOptions: KeyboardOptions = KeyboardOptions(),
  enabled: Boolean = true,
  trailingIcon: @Composable (() -> Unit)? = null,
) {
  val translucentStyles = LocalTranslucentStyles.current
  val colorScheme = AppTheme.colorScheme
  val containerShape = RoundedCornerShape(50)

  androidx.compose.material3.TextField(
    modifier =
      modifier
        .requiredHeight(56.dp)
        .fillMaxWidth()
        .border(1.dp, translucentStyles.default.outline, containerShape),
    value = value,
    onValueChange = onValueChange,
    keyboardOptions = keyboardOptions,
    keyboardActions = keyboardActions,
    singleLine = true,
    textStyle = MaterialTheme.typography.bodyMedium,
    shape = containerShape,
    enabled = enabled,
    colors =
      TextFieldDefaults.colors(
        focusedTextColor = colorScheme.onSurface,
        unfocusedTextColor = colorScheme.onSurface,
        disabledTextColor = colorScheme.onSurface.copy(alpha = 0.38f),
        unfocusedContainerColor = translucentStyles.default.background,
        focusedContainerColor = translucentStyles.default.background,
        disabledContainerColor = translucentStyles.default.background,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
        errorIndicatorColor = Color.Transparent,
        cursorColor = colorScheme.primary,
        selectionColors =
          TextSelectionColors(
            handleColor = colorScheme.primary,
            backgroundColor = colorScheme.primary.copy(alpha = 0.4f),
          ),
      ),
    placeholder = {
      Text(
        text = hint,
        style = MaterialTheme.typography.bodyMedium,
        color = colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
      )
    },
    trailingIcon = trailingIcon,
  )
}
