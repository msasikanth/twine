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

package dev.sasikanth.rss.reader.freshrss.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import dev.sasikanth.rss.reader.components.LoginFieldShape
import dev.sasikanth.rss.reader.components.PasswordTextField
import dev.sasikanth.rss.reader.components.ServiceLoginScreen
import dev.sasikanth.rss.reader.components.TextField
import dev.sasikanth.rss.reader.freshrss.FreshRssLoginError
import dev.sasikanth.rss.reader.freshrss.FreshRssLoginEvent
import dev.sasikanth.rss.reader.freshrss.FreshRssLoginState
import dev.sasikanth.rss.reader.freshrss.FreshRssLoginViewModel
import dev.sasikanth.rss.reader.resources.icons.Freshrss
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.freshRssClearDataDesc
import twine.shared.generated.resources.freshRssClearDataPositive
import twine.shared.generated.resources.freshRssClearDataTitle
import twine.shared.generated.resources.freshRssErrorLoginFailed
import twine.shared.generated.resources.freshRssErrorUnknown
import twine.shared.generated.resources.freshRssLoginSubtitle
import twine.shared.generated.resources.freshRssLoginTitle
import twine.shared.generated.resources.freshRssPassword
import twine.shared.generated.resources.freshRssPasswordHint
import twine.shared.generated.resources.freshRssServerUrl
import twine.shared.generated.resources.freshRssServerUrlLabel
import twine.shared.generated.resources.freshRssUsername
import twine.shared.generated.resources.localNetworkPermissionDeniedError

@Composable
fun FreshRssLoginScreen(
  viewModel: FreshRssLoginViewModel,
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

  FreshRssLoginContent(
    state = state,
    onEvent = viewModel::onEvent,
    goBack = goBack,
    modifier = modifier,
  )
}

@Composable
private fun FreshRssLoginContent(
  state: FreshRssLoginState,
  onEvent: (FreshRssLoginEvent) -> Unit,
  goBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val (urlFocus, usernameFocus, passwordFocus) = remember { FocusRequester.createRefs() }
  val hasError = state.error != null

  val errorMessage =
    when (val error = state.error) {
      null -> null
      FreshRssLoginError.LoginFailed -> stringResource(Res.string.freshRssErrorLoginFailed)
      FreshRssLoginError.LocalNetworkPermissionDenied ->
        stringResource(Res.string.localNetworkPermissionDeniedError)
      is FreshRssLoginError.Unknown ->
        error.message.ifBlank { stringResource(Res.string.freshRssErrorUnknown) }
    }

  ServiceLoginScreen(
    icon = TwineIcons.Freshrss,
    title = stringResource(Res.string.freshRssLoginTitle),
    subtitle = stringResource(Res.string.freshRssLoginSubtitle),
    isLoading = state.isLoading,
    canSubmit = state.canLogin,
    errorMessage = errorMessage,
    showConfirmationDialog = state.showConfirmationDialog,
    confirmationTitle = stringResource(Res.string.freshRssClearDataTitle),
    confirmationText = stringResource(Res.string.freshRssClearDataDesc),
    confirmationConfirmText = stringResource(Res.string.freshRssClearDataPositive),
    onSubmit = { onEvent(FreshRssLoginEvent.OnLoginClicked) },
    onConfirmClearData = { onEvent(FreshRssLoginEvent.OnConfirmClearDataClicked) },
    onDismissConfirmation = { onEvent(FreshRssLoginEvent.OnConfirmationDismissed) },
    goBack = goBack,
    modifier = modifier,
    localNetworkPermissionPrompt = state.localNetworkPermissionPrompt,
    onConfirmLocalNetworkPermission = {
      onEvent(FreshRssLoginEvent.OnLocalNetworkPermissionConfirm)
    },
    onOpenLocalNetworkSettings = { onEvent(FreshRssLoginEvent.OnOpenLocalNetworkSettings) },
    onDismissLocalNetworkPermission = {
      onEvent(FreshRssLoginEvent.OnLocalNetworkPermissionDismissed)
    },
  ) {
    TextField(
      value = state.url,
      onValueChange = { onEvent(FreshRssLoginEvent.OnUrlChanged(it)) },
      hint = stringResource(Res.string.freshRssServerUrlLabel),
      modifier =
        Modifier.fillMaxWidth().focusRequester(urlFocus).focusProperties { next = usernameFocus },
      enabled = !state.isLoading,
      isError = hasError,
      shape = LoginFieldShape,
      keyboardOptions =
        KeyboardOptions(
          autoCorrectEnabled = false,
          keyboardType = KeyboardType.Uri,
          imeAction = ImeAction.Next,
        ),
      supportingText = {
        Text(
          text = stringResource(Res.string.freshRssServerUrl),
          style = MaterialTheme.typography.labelMedium,
          color = AppTheme.colorScheme.onSurfaceVariant,
        )
      },
    )

    TextField(
      value = state.username,
      onValueChange = { onEvent(FreshRssLoginEvent.OnUsernameChanged(it)) },
      hint = stringResource(Res.string.freshRssUsername),
      modifier =
        Modifier.fillMaxWidth()
          .focusRequester(usernameFocus)
          .focusProperties {
            previous = urlFocus
            next = passwordFocus
          }
          .semantics { contentType = ContentType.Username },
      enabled = !state.isLoading,
      isError = hasError,
      shape = LoginFieldShape,
      keyboardOptions =
        KeyboardOptions(
          autoCorrectEnabled = false,
          keyboardType = KeyboardType.Text,
          imeAction = ImeAction.Next,
        ),
    )

    PasswordTextField(
      value = state.password,
      onValueChange = { onEvent(FreshRssLoginEvent.OnPasswordChanged(it)) },
      hint = stringResource(Res.string.freshRssPassword),
      modifier =
        Modifier.fillMaxWidth()
          .focusRequester(passwordFocus)
          .focusProperties { previous = usernameFocus }
          .semantics { contentType = ContentType.Password },
      enabled = !state.isLoading,
      isError = hasError,
      shape = LoginFieldShape,
      onKeyboardAction = { onEvent(FreshRssLoginEvent.OnLoginClicked) },
      supportingText = {
        Text(
          text = stringResource(Res.string.freshRssPasswordHint),
          style = MaterialTheme.typography.labelMedium,
          color = AppTheme.colorScheme.onSurfaceVariant,
        )
      },
    )
  }
}

val FRESH_RSS_LOGIN_SUCCESS_KEY =
  NavResultKey<Boolean>("dev.sasikanth.twine.FRESH_RSS_LOGIN_SUCCESS")

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun FreshRssLoginPreview() {
  AppTheme { FreshRssLoginContent(state = FreshRssLoginState.DEFAULT, onEvent = {}, goBack = {}) }
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun FreshRssLoginDarkPreview() {
  AppTheme(useDarkTheme = true) {
    Box(modifier = Modifier.fillMaxSize().background(AppTheme.colorScheme.backdrop)) {
      FreshRssLoginContent(
        state =
          FreshRssLoginState.DEFAULT.copy(
            url = "https://freshrss.example.com/api/greader.php/",
            username = "alex",
            error = FreshRssLoginError.LoginFailed,
          ),
        onEvent = {},
        goBack = {},
      )
    }
  }
}
