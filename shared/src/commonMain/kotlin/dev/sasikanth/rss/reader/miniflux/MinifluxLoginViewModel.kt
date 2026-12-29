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

package dev.sasikanth.rss.reader.miniflux

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import dev.sasikanth.rss.reader.components.LocalNetworkPermissionPrompt
import dev.sasikanth.rss.reader.core.model.local.ServiceType
import dev.sasikanth.rss.reader.core.network.localnetwork.LocalNetworkPermissionManager
import dev.sasikanth.rss.reader.core.network.localnetwork.LocalNetworkPermissionResult
import dev.sasikanth.rss.reader.core.network.localnetwork.isLocalNetworkPermissionRequired
import dev.sasikanth.rss.reader.core.network.miniflux.MinifluxSource
import dev.sasikanth.rss.reader.data.refreshpolicy.RefreshPolicy
import dev.sasikanth.rss.reader.data.repository.DatabaseMaintenanceRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.UserRepository
import dev.sasikanth.rss.reader.data.sync.miniflux.MinifluxSyncCoordinator
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.tatarka.inject.annotations.Inject

@Stable
@Inject
class MinifluxLoginViewModel(
  private val minifluxSource: MinifluxSource,
  private val userRepository: UserRepository,
  private val databaseMaintenanceRepository: DatabaseMaintenanceRepository,
  private val settingsRepository: SettingsRepository,
  private val syncCoordinator: MinifluxSyncCoordinator,
  private val refreshPolicy: RefreshPolicy,
  private val dispatchersProvider: DispatchersProvider,
  private val localNetworkPermissionManager: LocalNetworkPermissionManager,
) : ViewModel() {

  private val _state = MutableStateFlow(MinifluxLoginState.DEFAULT)
  val state: StateFlow<MinifluxLoginState> = _state.asStateFlow()

  private var verifiedUserInfo: VerifiedUserInfo? = null

  fun onEvent(event: MinifluxLoginEvent) {
    when (event) {
      is MinifluxLoginEvent.OnAuthMethodChanged -> {
        if (!_state.value.isLoading) {
          _state.update { it.copy(authMethod = event.authMethod, error = null) }
        }
      }
      is MinifluxLoginEvent.OnUrlChanged -> _state.update { it.copy(url = event.url, error = null) }
      is MinifluxLoginEvent.OnApiKeyChanged ->
        _state.update { it.copy(apiKey = event.apiKey, error = null) }
      is MinifluxLoginEvent.OnUsernameChanged ->
        _state.update { it.copy(username = event.username, error = null) }
      is MinifluxLoginEvent.OnPasswordChanged ->
        _state.update { it.copy(password = event.password, error = null) }
      MinifluxLoginEvent.OnLoginClicked -> login()
      MinifluxLoginEvent.OnConfirmClearDataClicked -> confirmClearData()
      MinifluxLoginEvent.OnConfirmationDismissed ->
        _state.update { it.copy(showConfirmationDialog = false) }
      MinifluxLoginEvent.OnLocalNetworkPermissionConfirm -> onLocalNetworkPermissionConfirm()
      MinifluxLoginEvent.OnOpenLocalNetworkSettings -> onOpenLocalNetworkSettings()
      MinifluxLoginEvent.OnLocalNetworkPermissionDismissed ->
        _state.update { it.copy(localNetworkPermissionPrompt = null) }
    }
  }

  private fun login() {
    val currentState = state.value
    if (!currentState.canLogin) return

    viewModelScope.launch(dispatchersProvider.io) {
      _state.update { it.copy(isLoading = true, error = null) }
      try {
        val endpoint = currentState.url.trim()
        if (localNetworkPermissionManager.requiresPermissionForUrl(endpoint)) {
          _state.update {
            it.copy(
              isLoading = false,
              localNetworkPermissionPrompt = LocalNetworkPermissionPrompt.Rationale,
            )
          }
          return@launch
        }

        val token: String
        val userInfo =
          when (currentState.authMethod) {
            MinifluxAuthMethod.ApiKey -> {
              token = currentState.apiKey.trim()
              minifluxSource.verify(endpoint = endpoint, token = token)
            }
            MinifluxAuthMethod.Password -> {
              val username = currentState.username.trim()
              val password = currentState.password
              token = MinifluxSource.encodeBasicAuth(username, password)
              minifluxSource.verify(endpoint = endpoint, username = username, password = password)
            }
          }

        if (userInfo != null) {
          verifiedUserInfo =
            VerifiedUserInfo(
              id = userInfo.id.toString(),
              name = userInfo.username,
              token = token,
              serverUrl = endpoint,
            )
          _state.update { it.copy(isLoading = false, showConfirmationDialog = true) }
        } else {
          _state.update { it.copy(isLoading = false, error = MinifluxLoginError.LoginFailed) }
        }
      } catch (e: Exception) {
        if (e is CancellationException) throw e
        if (e.isLocalNetworkPermissionRequired()) {
          _state.update {
            it.copy(
              isLoading = false,
              localNetworkPermissionPrompt = LocalNetworkPermissionPrompt.Rationale,
            )
          }
        } else {
          _state.update {
            it.copy(isLoading = false, error = MinifluxLoginError.Unknown(e.message ?: ""))
          }
        }
      }
    }
  }

  private fun onLocalNetworkPermissionConfirm() {
    _state.update { it.copy(localNetworkPermissionPrompt = null) }
    viewModelScope.launch {
      when (localNetworkPermissionManager.requestPermission()) {
        LocalNetworkPermissionResult.Granted -> login()
        LocalNetworkPermissionResult.Denied -> {
          _state.update { it.copy(error = MinifluxLoginError.LocalNetworkPermissionDenied) }
        }
        LocalNetworkPermissionResult.PermanentlyDenied -> {
          _state.update {
            it.copy(localNetworkPermissionPrompt = LocalNetworkPermissionPrompt.OpenSettings)
          }
        }
      }
    }
  }

  private fun onOpenLocalNetworkSettings() {
    _state.update { it.copy(localNetworkPermissionPrompt = null) }
    localNetworkPermissionManager.openAppSettings()
  }

  private fun confirmClearData() {
    val userInfo = verifiedUserInfo ?: return
    viewModelScope.launch(dispatchersProvider.io) {
      _state.update { it.copy(isLoading = true, showConfirmationDialog = false) }
      try {
        Logger.d { "Miniflux login: starting data clear and user save" }
        userRepository.deleteUser()
        databaseMaintenanceRepository.deleteAllLocalData()
        refreshPolicy.clear()

        userRepository.saveUser(
          id = userInfo.id,
          name = userInfo.name,
          email = "", // Miniflux doesn't provide email in user info
          avatarUrl = null,
          token = userInfo.token,
          refreshToken = "",
          serverUrl = userInfo.serverUrl,
          serviceType = ServiceType.MINIFLUX,
        )

        Logger.d { "Miniflux login: user saved, finishing login" }
        verifiedUserInfo = null
        _state.update {
          it.copy(apiKey = "", password = "", isLoading = false, loginSuccess = true)
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Logger.e(e) { "Miniflux login: failed to clear data and save user" }
        _state.update {
          it.copy(isLoading = false, error = MinifluxLoginError.Unknown(e.message ?: ""))
        }
      }
    }
  }

  private data class VerifiedUserInfo(
    val id: String,
    val name: String,
    val token: String,
    val serverUrl: String,
  )
}

enum class MinifluxAuthMethod {
  ApiKey,
  Password,
}

data class MinifluxLoginState(
  val url: String,
  val authMethod: MinifluxAuthMethod,
  val apiKey: String,
  val username: String,
  val password: String,
  val isLoading: Boolean,
  val loginSuccess: Boolean,
  val showConfirmationDialog: Boolean,
  val error: MinifluxLoginError?,
  val localNetworkPermissionPrompt: LocalNetworkPermissionPrompt? = null,
) {
  val canLogin: Boolean
    get() =
      !isLoading &&
        url.isNotBlank() &&
        when (authMethod) {
          MinifluxAuthMethod.ApiKey -> apiKey.isNotBlank()
          MinifluxAuthMethod.Password ->
            username.isNotBlank() && !username.contains(':') && password.isNotEmpty()
        }

  companion object {
    val DEFAULT =
      MinifluxLoginState(
        url = "",
        authMethod = MinifluxAuthMethod.ApiKey,
        apiKey = "",
        username = "",
        password = "",
        isLoading = false,
        loginSuccess = false,
        showConfirmationDialog = false,
        error = null,
        localNetworkPermissionPrompt = null,
      )
  }
}

sealed interface MinifluxLoginError {
  data object LoginFailed : MinifluxLoginError

  data object LocalNetworkPermissionDenied : MinifluxLoginError

  data class Unknown(val message: String) : MinifluxLoginError
}

sealed interface MinifluxLoginEvent {
  data class OnAuthMethodChanged(val authMethod: MinifluxAuthMethod) : MinifluxLoginEvent

  data class OnUrlChanged(val url: String) : MinifluxLoginEvent

  data class OnApiKeyChanged(val apiKey: String) : MinifluxLoginEvent

  data class OnUsernameChanged(val username: String) : MinifluxLoginEvent

  data class OnPasswordChanged(val password: String) : MinifluxLoginEvent

  data object OnLoginClicked : MinifluxLoginEvent

  data object OnConfirmClearDataClicked : MinifluxLoginEvent

  data object OnConfirmationDismissed : MinifluxLoginEvent

  data object OnLocalNetworkPermissionConfirm : MinifluxLoginEvent

  data object OnOpenLocalNetworkSettings : MinifluxLoginEvent

  data object OnLocalNetworkPermissionDismissed : MinifluxLoginEvent
}
