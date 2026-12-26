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

package dev.sasikanth.rss.reader.bazqux.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.app.NavResultKey
import dev.sasikanth.rss.reader.bazqux.BazQuxLoginError
import dev.sasikanth.rss.reader.bazqux.BazQuxLoginEvent
import dev.sasikanth.rss.reader.bazqux.BazQuxLoginState
import dev.sasikanth.rss.reader.bazqux.BazQuxLoginViewModel
import dev.sasikanth.rss.reader.components.LoginFieldShape
import dev.sasikanth.rss.reader.components.PasswordTextField
import dev.sasikanth.rss.reader.components.ServiceLoginScreen
import dev.sasikanth.rss.reader.components.TextField
import dev.sasikanth.rss.reader.resources.icons.Bazqux
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.bazQuxClearDataDesc
import twine.shared.generated.resources.bazQuxClearDataPositive
import twine.shared.generated.resources.bazQuxClearDataTitle
import twine.shared.generated.resources.bazQuxErrorLoginFailed
import twine.shared.generated.resources.bazQuxErrorUnknown
import twine.shared.generated.resources.bazQuxLoginSubtitle
import twine.shared.generated.resources.bazQuxLoginTitle
import twine.shared.generated.resources.bazQuxPassword
import twine.shared.generated.resources.bazQuxPasswordHint
import twine.shared.generated.resources.bazQuxUsername

@Composable
fun BazQuxLoginScreen(
  viewModel: BazQuxLoginViewModel,
  onLoginSuccess: () -> Unit,
  goBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val currentOnLoginSuccess by rememberUpdatedState(onLoginSuccess)

  LaunchedEffect(state.loginSuccess) {
    if (state.loginSuccess) {
      currentOnLoginSuccess()
    }
  }

  BazQuxLoginContent(
    state = state,
    onEvent = viewModel::onEvent,
    goBack = goBack,
    modifier = modifier,
  )
}

@Composable
private fun BazQuxLoginContent(
  state: BazQuxLoginState,
  onEvent: (BazQuxLoginEvent) -> Unit,
  goBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val (usernameFocus, passwordFocus) = remember { FocusRequester.createRefs() }
  val hasError = state.error != null

  val errorMessage =
    when (val error = state.error) {
      null -> null
      BazQuxLoginError.LoginFailed -> stringResource(Res.string.bazQuxErrorLoginFailed)
      is BazQuxLoginError.Unknown ->
        error.message.ifBlank { stringResource(Res.string.bazQuxErrorUnknown) }
    }

  ServiceLoginScreen(
    icon = TwineIcons.Bazqux,
    title = stringResource(Res.string.bazQuxLoginTitle),
    subtitle = stringResource(Res.string.bazQuxLoginSubtitle),
    isLoading = state.isLoading,
    canSubmit = state.canLogin,
    errorMessage = errorMessage,
    showConfirmationDialog = state.showConfirmationDialog,
    confirmationTitle = stringResource(Res.string.bazQuxClearDataTitle),
    confirmationText = stringResource(Res.string.bazQuxClearDataDesc),
    confirmationConfirmText = stringResource(Res.string.bazQuxClearDataPositive),
    onSubmit = { onEvent(BazQuxLoginEvent.OnLoginClicked) },
    onConfirmClearData = { onEvent(BazQuxLoginEvent.OnConfirmClearDataClicked) },
    onDismissConfirmation = { onEvent(BazQuxLoginEvent.OnConfirmationDismissed) },
    goBack = goBack,
    modifier = modifier,
  ) {
    TextField(
      value = state.username,
      onValueChange = { onEvent(BazQuxLoginEvent.OnUsernameChanged(it)) },
      hint = stringResource(Res.string.bazQuxUsername),
      modifier =
        Modifier.fillMaxWidth()
          .focusRequester(usernameFocus)
          .focusProperties { next = passwordFocus }
          .semantics { contentType = ContentType.EmailAddress + ContentType.Username },
      enabled = !state.isLoading,
      isError = hasError,
      shape = LoginFieldShape,
      keyboardOptions =
        KeyboardOptions(
          autoCorrectEnabled = false,
          keyboardType = KeyboardType.Email,
          imeAction = ImeAction.Next,
        ),
    )

    PasswordTextField(
      value = state.password,
      onValueChange = { onEvent(BazQuxLoginEvent.OnPasswordChanged(it)) },
      hint = stringResource(Res.string.bazQuxPassword),
      modifier =
        Modifier.fillMaxWidth()
          .focusRequester(passwordFocus)
          .focusProperties { previous = usernameFocus }
          .semantics { contentType = ContentType.Password },
      enabled = !state.isLoading,
      isError = hasError,
      shape = LoginFieldShape,
      onKeyboardAction = { onEvent(BazQuxLoginEvent.OnLoginClicked) },
      supportingText = {
        Text(
          text = stringResource(Res.string.bazQuxPasswordHint),
          style = MaterialTheme.typography.labelMedium,
          color = AppTheme.colorScheme.onSurfaceVariant,
        )
      },
    )
  }
}

val BAZQUX_LOGIN_SUCCESS_KEY = NavResultKey<Boolean>("dev.sasikanth.twine.BAZQUX_LOGIN_SUCCESS")

@Preview(locale = "en")
@Composable
private fun BazQuxLoginPreview() {
  AppTheme { BazQuxLoginContent(state = BazQuxLoginState.DEFAULT, onEvent = {}, goBack = {}) }
}

@Preview(locale = "en")
@Composable
private fun BazQuxLoginDarkPreview() {
  AppTheme(useDarkTheme = true) {
    BazQuxLoginContent(state = BazQuxLoginState.DEFAULT, onEvent = {}, goBack = {})
  }
}
