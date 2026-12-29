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

package dev.sasikanth.rss.reader.nextcloudnews

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import dev.sasikanth.rss.reader.components.LocalNetworkPermissionPrompt
import dev.sasikanth.rss.reader.core.model.local.ServiceType
import dev.sasikanth.rss.reader.core.network.localnetwork.LocalNetworkPermissionManager
import dev.sasikanth.rss.reader.core.network.localnetwork.LocalNetworkPermissionResult
import dev.sasikanth.rss.reader.core.network.localnetwork.isLocalNetworkPermissionRequired
import dev.sasikanth.rss.reader.core.network.nextcloudnews.NextcloudNewsSource
import dev.sasikanth.rss.reader.data.refreshpolicy.RefreshPolicy
import dev.sasikanth.rss.reader.data.repository.DatabaseMaintenanceRepository
import dev.sasikanth.rss.reader.data.repository.UserRepository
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
class NextcloudNewsLoginViewModel(
  private val nextcloudNewsSource: NextcloudNewsSource,
  private val userRepository: UserRepository,
  private val databaseMaintenanceRepository: DatabaseMaintenanceRepository,
  private val refreshPolicy: RefreshPolicy,
  private val dispatchersProvider: DispatchersProvider,
  private val localNetworkPermissionManager: LocalNetworkPermissionManager,
) : ViewModel() {

  private val _state = MutableStateFlow(NextcloudNewsLoginState.DEFAULT)
  val state: StateFlow<NextcloudNewsLoginState> = _state.asStateFlow()

  private var verifiedUserInfo: VerifiedUserInfo? = null

  fun onEvent(event: NextcloudNewsLoginEvent) {
    when (event) {
      is NextcloudNewsLoginEvent.OnUrlChanged ->
        _state.update { it.copy(url = event.url, error = null) }
      is NextcloudNewsLoginEvent.OnUsernameChanged ->
        _state.update { it.copy(username = event.username, error = null) }
      is NextcloudNewsLoginEvent.OnPasswordChanged ->
        _state.update { it.copy(password = event.password, error = null) }
      NextcloudNewsLoginEvent.OnLoginClicked -> login()
      NextcloudNewsLoginEvent.OnConfirmClearDataClicked -> confirmClearData()
      NextcloudNewsLoginEvent.OnConfirmationDismissed ->
        _state.update { it.copy(showConfirmationDialog = false) }
      NextcloudNewsLoginEvent.OnLocalNetworkPermissionConfirm -> onLocalNetworkPermissionConfirm()
      NextcloudNewsLoginEvent.OnOpenLocalNetworkSettings -> onOpenLocalNetworkSettings()
      NextcloudNewsLoginEvent.OnLocalNetworkPermissionDismissed ->
        _state.update { it.copy(localNetworkPermissionPrompt = null) }
    }
  }

  private fun login() {
    val currentState = state.value
    if (!currentState.canLogin) return

    viewModelScope.launch(dispatchersProvider.io) {
      _state.update { it.copy(isLoading = true, error = null) }
      try {
        val endpoint = NextcloudNewsSource.normalizeServerUrl(currentState.url)
        if (localNetworkPermissionManager.requiresPermissionForUrl(endpoint)) {
          _state.update {
            it.copy(
              isLoading = false,
              localNetworkPermissionPrompt = LocalNetworkPermissionPrompt.Rationale,
            )
          }
          return@launch
        }

        val username = currentState.username.trim()
        val password = currentState.password

        val userInfo =
          nextcloudNewsSource.verify(endpoint = endpoint, username = username, password = password)

        if (userInfo != null) {
          verifiedUserInfo =
            VerifiedUserInfo(
              id = userInfo.id,
              name = userInfo.displayName,
              email = userInfo.email,
              token = NextcloudNewsSource.encodeBasicAuth(username, password),
              serverUrl = endpoint,
            )
          _state.update { it.copy(isLoading = false, showConfirmationDialog = true) }
        } else {
          _state.update { it.copy(isLoading = false, error = NextcloudNewsLoginError.LoginFailed) }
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
            it.copy(isLoading = false, error = NextcloudNewsLoginError.Unknown(e.message ?: ""))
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
          _state.update { it.copy(error = NextcloudNewsLoginError.LocalNetworkPermissionDenied) }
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
        Logger.d { "Nextcloud News login: starting data clear and user save" }
        userRepository.deleteUser()
        databaseMaintenanceRepository.deleteAllLocalData()
        refreshPolicy.clear()

        userRepository.saveUser(
          id = userInfo.id,
          name = userInfo.name,
          email = userInfo.email,
          avatarUrl = null,
          token = userInfo.token,
          refreshToken = "",
          serverUrl = userInfo.serverUrl,
          serviceType = ServiceType.NEXTCLOUD_NEWS,
        )

        Logger.d { "Nextcloud News login: user saved, finishing login" }
        verifiedUserInfo = null
        _state.update { it.copy(password = "", isLoading = false, loginSuccess = true) }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Logger.e(e) { "Nextcloud News login: failed to clear data and save user" }
        _state.update {
          it.copy(isLoading = false, error = NextcloudNewsLoginError.Unknown(e.message ?: ""))
        }
      }
    }
  }

  private data class VerifiedUserInfo(
    val id: String,
    val name: String,
    val email: String,
    val token: String,
    val serverUrl: String,
  )
}

data class NextcloudNewsLoginState(
  val url: String,
  val username: String,
  val password: String,
  val isLoading: Boolean,
  val loginSuccess: Boolean,
  val showConfirmationDialog: Boolean,
  val error: NextcloudNewsLoginError?,
  val localNetworkPermissionPrompt: LocalNetworkPermissionPrompt? = null,
) {
  val canLogin: Boolean
    get() =
      !isLoading &&
        url.isNotBlank() &&
        username.isNotBlank() &&
        !username.contains(':') &&
        password.isNotEmpty()

  companion object {
    val DEFAULT =
      NextcloudNewsLoginState(
        url = "",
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

sealed interface NextcloudNewsLoginError {
  data object LoginFailed : NextcloudNewsLoginError

  data object LocalNetworkPermissionDenied : NextcloudNewsLoginError

  data class Unknown(val message: String) : NextcloudNewsLoginError
}

sealed interface NextcloudNewsLoginEvent {
  data class OnUrlChanged(val url: String) : NextcloudNewsLoginEvent

  data class OnUsernameChanged(val username: String) : NextcloudNewsLoginEvent

  data class OnPasswordChanged(val password: String) : NextcloudNewsLoginEvent

  data object OnLoginClicked : NextcloudNewsLoginEvent

  data object OnConfirmClearDataClicked : NextcloudNewsLoginEvent

  data object OnConfirmationDismissed : NextcloudNewsLoginEvent

  data object OnLocalNetworkPermissionConfirm : NextcloudNewsLoginEvent

  data object OnOpenLocalNetworkSettings : NextcloudNewsLoginEvent

  data object OnLocalNetworkPermissionDismissed : NextcloudNewsLoginEvent
}
