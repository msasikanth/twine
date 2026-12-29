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

package dev.sasikanth.rss.reader.nextcloudnews.ui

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
import dev.sasikanth.rss.reader.nextcloudnews.NextcloudNewsLoginError
import dev.sasikanth.rss.reader.nextcloudnews.NextcloudNewsLoginEvent
import dev.sasikanth.rss.reader.nextcloudnews.NextcloudNewsLoginState
import dev.sasikanth.rss.reader.nextcloudnews.NextcloudNewsLoginViewModel
import dev.sasikanth.rss.reader.resources.icons.NextcloudNews
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.localNetworkPermissionDeniedError
import twine.shared.generated.resources.nextcloudNewsClearDataDesc
import twine.shared.generated.resources.nextcloudNewsClearDataPositive
import twine.shared.generated.resources.nextcloudNewsClearDataTitle
import twine.shared.generated.resources.nextcloudNewsErrorLoginFailed
import twine.shared.generated.resources.nextcloudNewsErrorUnknown
import twine.shared.generated.resources.nextcloudNewsLoginSubtitle
import twine.shared.generated.resources.nextcloudNewsLoginTitle
import twine.shared.generated.resources.nextcloudNewsPassword
import twine.shared.generated.resources.nextcloudNewsPasswordHint
import twine.shared.generated.resources.nextcloudNewsServerUrl
import twine.shared.generated.resources.nextcloudNewsUrlPlaceholder
import twine.shared.generated.resources.nextcloudNewsUsername

@Composable
fun NextcloudNewsLoginScreen(
  viewModel: NextcloudNewsLoginViewModel,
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

  NextcloudNewsLoginContent(
    state = state,
    onEvent = viewModel::onEvent,
    goBack = goBack,
    modifier = modifier,
  )
}

@Composable
private fun NextcloudNewsLoginContent(
  state: NextcloudNewsLoginState,
  onEvent: (NextcloudNewsLoginEvent) -> Unit,
  goBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val (urlFocus, usernameFocus, passwordFocus) = remember { FocusRequester.createRefs() }
  val hasError = state.error != null

  val errorMessage =
    when (val error = state.error) {
      null -> null
      NextcloudNewsLoginError.LoginFailed ->
        stringResource(Res.string.nextcloudNewsErrorLoginFailed)
      NextcloudNewsLoginError.LocalNetworkPermissionDenied ->
        stringResource(Res.string.localNetworkPermissionDeniedError)
      is NextcloudNewsLoginError.Unknown ->
        error.message.ifBlank { stringResource(Res.string.nextcloudNewsErrorUnknown) }
    }

  ServiceLoginScreen(
    icon = TwineIcons.NextcloudNews,
    title = stringResource(Res.string.nextcloudNewsLoginTitle),
    subtitle = stringResource(Res.string.nextcloudNewsLoginSubtitle),
    isLoading = state.isLoading,
    canSubmit = state.canLogin,
    errorMessage = errorMessage,
    showConfirmationDialog = state.showConfirmationDialog,
    confirmationTitle = stringResource(Res.string.nextcloudNewsClearDataTitle),
    confirmationText = stringResource(Res.string.nextcloudNewsClearDataDesc),
    confirmationConfirmText = stringResource(Res.string.nextcloudNewsClearDataPositive),
    onSubmit = { onEvent(NextcloudNewsLoginEvent.OnLoginClicked) },
    onConfirmClearData = { onEvent(NextcloudNewsLoginEvent.OnConfirmClearDataClicked) },
    onDismissConfirmation = { onEvent(NextcloudNewsLoginEvent.OnConfirmationDismissed) },
    goBack = goBack,
    modifier = modifier,
    localNetworkPermissionPrompt = state.localNetworkPermissionPrompt,
    onConfirmLocalNetworkPermission = {
      onEvent(NextcloudNewsLoginEvent.OnLocalNetworkPermissionConfirm)
    },
    onOpenLocalNetworkSettings = { onEvent(NextcloudNewsLoginEvent.OnOpenLocalNetworkSettings) },
    onDismissLocalNetworkPermission = {
      onEvent(NextcloudNewsLoginEvent.OnLocalNetworkPermissionDismissed)
    },
  ) {
    TextField(
      value = state.url,
      onValueChange = { onEvent(NextcloudNewsLoginEvent.OnUrlChanged(it)) },
      hint = stringResource(Res.string.nextcloudNewsServerUrl),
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
          text = stringResource(Res.string.nextcloudNewsUrlPlaceholder),
          style = MaterialTheme.typography.labelMedium,
          color = AppTheme.colorScheme.onSurfaceVariant,
        )
      },
    )

    TextField(
      value = state.username,
      onValueChange = { onEvent(NextcloudNewsLoginEvent.OnUsernameChanged(it)) },
      hint = stringResource(Res.string.nextcloudNewsUsername),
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
      onValueChange = { onEvent(NextcloudNewsLoginEvent.OnPasswordChanged(it)) },
      hint = stringResource(Res.string.nextcloudNewsPassword),
      modifier =
        Modifier.fillMaxWidth()
          .focusRequester(passwordFocus)
          .focusProperties { previous = usernameFocus }
          .semantics { contentType = ContentType.Password },
      enabled = !state.isLoading,
      isError = hasError,
      shape = LoginFieldShape,
      onKeyboardAction = { onEvent(NextcloudNewsLoginEvent.OnLoginClicked) },
      supportingText = {
        Text(
          text = stringResource(Res.string.nextcloudNewsPasswordHint),
          style = MaterialTheme.typography.labelMedium,
          color = AppTheme.colorScheme.onSurfaceVariant,
        )
      },
    )
  }
}

val NEXTCLOUD_NEWS_LOGIN_SUCCESS_KEY =
  NavResultKey<Boolean>("dev.sasikanth.twine.NEXTCLOUD_NEWS_LOGIN_SUCCESS")

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun NextcloudNewsLoginPreview() {
  AppTheme {
    NextcloudNewsLoginContent(state = NextcloudNewsLoginState.DEFAULT, onEvent = {}, goBack = {})
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun NextcloudNewsLoginDarkPreview() {
  AppTheme(useDarkTheme = true) {
    Box(modifier = Modifier.fillMaxSize().background(AppTheme.colorScheme.backdrop)) {
      NextcloudNewsLoginContent(
        state =
          NextcloudNewsLoginState.DEFAULT.copy(
            url = "https://cloud.example.com",
            username = "alex",
            error = NextcloudNewsLoginError.LoginFailed,
          ),
        onEvent = {},
        goBack = {},
      )
    }
  }
}
