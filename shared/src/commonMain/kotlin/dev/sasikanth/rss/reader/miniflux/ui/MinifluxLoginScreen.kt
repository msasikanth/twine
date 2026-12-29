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

package dev.sasikanth.rss.reader.miniflux.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.app.NavResultKey
import dev.sasikanth.rss.reader.components.LoginFieldShape
import dev.sasikanth.rss.reader.components.PasswordTextField
import dev.sasikanth.rss.reader.components.ServiceLoginScreen
import dev.sasikanth.rss.reader.components.TextField
import dev.sasikanth.rss.reader.components.ToggleableButtonGroup
import dev.sasikanth.rss.reader.components.ToggleableButtonItem
import dev.sasikanth.rss.reader.miniflux.MinifluxAuthMethod
import dev.sasikanth.rss.reader.miniflux.MinifluxLoginError
import dev.sasikanth.rss.reader.miniflux.MinifluxLoginEvent
import dev.sasikanth.rss.reader.miniflux.MinifluxLoginState
import dev.sasikanth.rss.reader.miniflux.MinifluxLoginViewModel
import dev.sasikanth.rss.reader.resources.icons.Miniflux
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.horizontalStepTransform
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.localNetworkPermissionDeniedError
import twine.shared.generated.resources.minifluxAPIKeyHint
import twine.shared.generated.resources.minifluxApiKey
import twine.shared.generated.resources.minifluxAuthMethodApiKey
import twine.shared.generated.resources.minifluxAuthMethodPassword
import twine.shared.generated.resources.minifluxClearDataDesc
import twine.shared.generated.resources.minifluxClearDataPositive
import twine.shared.generated.resources.minifluxClearDataTitle
import twine.shared.generated.resources.minifluxErrorLoginFailed
import twine.shared.generated.resources.minifluxErrorUnknown
import twine.shared.generated.resources.minifluxLoginSubtitle
import twine.shared.generated.resources.minifluxLoginTitle
import twine.shared.generated.resources.minifluxPassword
import twine.shared.generated.resources.minifluxServerUrl
import twine.shared.generated.resources.minifluxUrlPlaceholder
import twine.shared.generated.resources.minifluxUsername

@Composable
fun MinifluxLoginScreen(
  viewModel: MinifluxLoginViewModel,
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

  MinifluxLoginContent(
    state = state,
    onEvent = viewModel::onEvent,
    goBack = goBack,
    modifier = modifier,
  )
}

@Composable
private fun MinifluxLoginContent(
  state: MinifluxLoginState,
  onEvent: (MinifluxLoginEvent) -> Unit,
  goBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val (urlFocus, apiKeyFocus, usernameFocus, passwordFocus) =
    remember { FocusRequester.createRefs() }
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val hasError = state.error != null

  val errorMessage =
    when (val error = state.error) {
      null -> null
      MinifluxLoginError.LoginFailed -> stringResource(Res.string.minifluxErrorLoginFailed)
      MinifluxLoginError.LocalNetworkPermissionDenied ->
        stringResource(Res.string.localNetworkPermissionDeniedError)
      is MinifluxLoginError.Unknown ->
        error.message.ifBlank { stringResource(Res.string.minifluxErrorUnknown) }
    }

  ServiceLoginScreen(
    icon = TwineIcons.Miniflux,
    title = stringResource(Res.string.minifluxLoginTitle),
    subtitle = stringResource(Res.string.minifluxLoginSubtitle),
    isLoading = state.isLoading,
    canSubmit = state.canLogin,
    errorMessage = errorMessage,
    showConfirmationDialog = state.showConfirmationDialog,
    confirmationTitle = stringResource(Res.string.minifluxClearDataTitle),
    confirmationText = stringResource(Res.string.minifluxClearDataDesc),
    confirmationConfirmText = stringResource(Res.string.minifluxClearDataPositive),
    onSubmit = { onEvent(MinifluxLoginEvent.OnLoginClicked) },
    onConfirmClearData = { onEvent(MinifluxLoginEvent.OnConfirmClearDataClicked) },
    onDismissConfirmation = { onEvent(MinifluxLoginEvent.OnConfirmationDismissed) },
    goBack = goBack,
    modifier = modifier,
    localNetworkPermissionPrompt = state.localNetworkPermissionPrompt,
    onConfirmLocalNetworkPermission = {
      onEvent(MinifluxLoginEvent.OnLocalNetworkPermissionConfirm)
    },
    onOpenLocalNetworkSettings = { onEvent(MinifluxLoginEvent.OnOpenLocalNetworkSettings) },
    onDismissLocalNetworkPermission = {
      onEvent(MinifluxLoginEvent.OnLocalNetworkPermissionDismissed)
    },
  ) {
    TextField(
      modifier =
        Modifier.fillMaxWidth().focusRequester(urlFocus).focusProperties {
          next =
            when (state.authMethod) {
              MinifluxAuthMethod.ApiKey -> apiKeyFocus
              MinifluxAuthMethod.Password -> usernameFocus
            }
        },
      value = state.url,
      onValueChange = { onEvent(MinifluxLoginEvent.OnUrlChanged(it)) },
      hint = stringResource(Res.string.minifluxServerUrl),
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
          text = stringResource(Res.string.minifluxUrlPlaceholder),
          style = MaterialTheme.typography.labelMedium,
          color = AppTheme.colorScheme.onSurfaceVariant,
        )
      },
    )

    ToggleableButtonGroup(
      modifier = Modifier.fillMaxWidth(),
      enabled = !state.isLoading,
      items =
        listOf(
          ToggleableButtonItem(
            label = stringResource(Res.string.minifluxAuthMethodApiKey),
            isSelected = state.authMethod == MinifluxAuthMethod.ApiKey,
            identifier = MinifluxAuthMethod.ApiKey,
          ),
          ToggleableButtonItem(
            label = stringResource(Res.string.minifluxAuthMethodPassword),
            isSelected = state.authMethod == MinifluxAuthMethod.Password,
            identifier = MinifluxAuthMethod.Password,
          ),
        ),
      onItemSelect = { item ->
        val authMethod = item.identifier as? MinifluxAuthMethod ?: return@ToggleableButtonGroup
        onEvent(MinifluxLoginEvent.OnAuthMethodChanged(authMethod))
      },
    )

    AnimatedContent(
      targetState = state.authMethod,
      transitionSpec = {
        horizontalStepTransform(
          forward = targetState.ordinal >= initialState.ordinal,
          isRtl = isRtl,
        )
      },
      label = "MinifluxAuthMethod",
    ) { authMethod ->
      when (authMethod) {
        MinifluxAuthMethod.ApiKey -> {
          PasswordTextField(
            modifier =
              Modifier.fillMaxWidth()
                .focusRequester(apiKeyFocus)
                .focusProperties { previous = urlFocus }
                .semantics { contentType = ContentType.Password },
            value = state.apiKey,
            onValueChange = { onEvent(MinifluxLoginEvent.OnApiKeyChanged(it)) },
            hint = stringResource(Res.string.minifluxApiKey),
            enabled = !state.isLoading,
            isError = hasError,
            shape = LoginFieldShape,
            onKeyboardAction = { onEvent(MinifluxLoginEvent.OnLoginClicked) },
            supportingText = {
              Text(
                text = stringResource(Res.string.minifluxAPIKeyHint),
                style = MaterialTheme.typography.labelMedium,
                color = AppTheme.colorScheme.onSurfaceVariant,
              )
            },
          )
        }
        MinifluxAuthMethod.Password -> {
          Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            TextField(
              modifier =
                Modifier.fillMaxWidth()
                  .focusRequester(usernameFocus)
                  .focusProperties {
                    previous = urlFocus
                    next = passwordFocus
                  }
                  .semantics { contentType = ContentType.Username },
              value = state.username,
              onValueChange = { onEvent(MinifluxLoginEvent.OnUsernameChanged(it)) },
              hint = stringResource(Res.string.minifluxUsername),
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
              modifier =
                Modifier.fillMaxWidth()
                  .focusRequester(passwordFocus)
                  .focusProperties { previous = usernameFocus }
                  .semantics { contentType = ContentType.Password },
              value = state.password,
              onValueChange = { onEvent(MinifluxLoginEvent.OnPasswordChanged(it)) },
              hint = stringResource(Res.string.minifluxPassword),
              enabled = !state.isLoading,
              isError = hasError,
              shape = LoginFieldShape,
              onKeyboardAction = { onEvent(MinifluxLoginEvent.OnLoginClicked) },
            )
          }
        }
      }
    }
  }
}

val MINIFLUX_LOGIN_SUCCESS_KEY = NavResultKey<Boolean>("dev.sasikanth.twine.MINIFLUX_LOGIN_SUCCESS")

@Preview(locale = "en")
@Composable
private fun MinifluxLoginPreview() {
  AppTheme { MinifluxLoginContent(state = MinifluxLoginState.DEFAULT, onEvent = {}, goBack = {}) }
}

@Preview(locale = "en")
@Composable
private fun MinifluxLoginDarkPreview() {
  AppTheme(useDarkTheme = true) {
    MinifluxLoginContent(state = MinifluxLoginState.DEFAULT, onEvent = {}, goBack = {})
  }
}

@Preview(locale = "en")
@Composable
private fun MinifluxPasswordLoginPreview() {
  AppTheme {
    MinifluxLoginContent(
      state = MinifluxLoginState.DEFAULT.copy(authMethod = MinifluxAuthMethod.Password),
      onEvent = {},
      goBack = {},
    )
  }
}

@Preview(locale = "en")
@Composable
private fun MinifluxPasswordLoginDarkPreview() {
  AppTheme(useDarkTheme = true) {
    MinifluxLoginContent(
      state = MinifluxLoginState.DEFAULT.copy(authMethod = MinifluxAuthMethod.Password),
      onEvent = {},
      goBack = {},
    )
  }
}
