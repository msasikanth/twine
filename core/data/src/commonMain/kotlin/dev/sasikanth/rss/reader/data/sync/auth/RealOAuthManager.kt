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

package dev.sasikanth.rss.reader.data.sync.auth

import co.touchlab.kermit.Logger
import dev.sasikanth.rss.reader.core.model.local.ServiceType
import dev.sasikanth.rss.reader.data.repository.UserRepository
import dev.sasikanth.rss.reader.data.utils.generateSecureRandomBytes
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Parameters
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.isSuccess
import io.ktor.http.parseQueryString
import kotlin.coroutines.cancellation.CancellationException
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okio.ByteString.Companion.encodeUtf8

internal const val DROPBOX_CLIENT_ID = "qtxdwxyzi69tuxp"

internal const val TWINE_REDIRECT_URI = "twine://oauth"

// Google requires one OAuth client per platform, so each platform supplies its own client ID
internal expect val GOOGLE_DRIVE_CLIENT_ID: String

// Google "Desktop app" OAuth clients require their client secret (which Google treats as
// non-confidential for installed apps) during token exchange; iOS/Android clients have none.
internal expect val GOOGLE_DRIVE_CLIENT_SECRET: String?

// Google only accepts the reversed-client-ID custom scheme as the redirect for
// native app clients, unlike Dropbox which allows arbitrary schemes.
internal val GOOGLE_DRIVE_REDIRECT_URI: String
  get() =
    "com.googleusercontent.apps." +
      GOOGLE_DRIVE_CLIENT_ID.removeSuffix(".apps.googleusercontent.com") +
      ":/oauth2redirect"

class RealOAuthManager(
  private val httpClient: HttpClient,
  private val tokenProvider: OAuthTokenProvider,
  private val userRepository: UserRepository,
  private val pendingStore: PendingOAuthStore,
  private val signOutFromService: suspend (ServiceType) -> Unit,
) : OAuthManager {

  private val redirectServer = OAuthRedirectServer()
  private var pendingState: PendingOAuthState? = null

  private val _loopbackRedirects = MutableSharedFlow<String>(extraBufferCapacity = 1)
  override val loopbackRedirects: SharedFlow<String> = _loopbackRedirects

  override suspend fun getAuthUrl(serviceType: ServiceType): String {
    if (serviceType != ServiceType.DROPBOX && serviceType != ServiceType.GOOGLE_DRIVE) {
      return ""
    }

    val loopbackRedirectUri = redirectServer.start { uri -> _loopbackRedirects.tryEmit(uri) }
    val verifier = generateRandomUrlSafeToken()
    val codeChallenge = generateCodeChallenge(verifier)
    val state = generateRandomUrlSafeToken()

    val redirectUri =
      when (serviceType) {
        ServiceType.DROPBOX -> loopbackRedirectUri ?: TWINE_REDIRECT_URI
        ServiceType.GOOGLE_DRIVE -> loopbackRedirectUri ?: GOOGLE_DRIVE_REDIRECT_URI
      }

    val pending =
      PendingOAuthState(
        serviceType = serviceType,
        codeVerifier = verifier,
        redirectUri = redirectUri,
        state = state,
      )
    pendingState = pending
    pendingStore.save(pending)

    return when (serviceType) {
      ServiceType.DROPBOX -> {
        URLBuilder("https://www.dropbox.com/oauth2/authorize")
          .apply {
            parameters.append("client_id", DROPBOX_CLIENT_ID)
            parameters.append("redirect_uri", redirectUri)
            parameters.append("response_type", "code")
            parameters.append("scope", "files.content.read files.content.write")
            parameters.append("token_access_type", "offline")
            parameters.append("code_challenge", codeChallenge)
            parameters.append("code_challenge_method", "S256")
            parameters.append("state", state)
          }
          .buildString()
      }
      ServiceType.GOOGLE_DRIVE -> {
        URLBuilder("https://accounts.google.com/o/oauth2/v2/auth")
          .apply {
            parameters.append("client_id", GOOGLE_DRIVE_CLIENT_ID)
            parameters.append("redirect_uri", redirectUri)
            parameters.append("response_type", "code")
            parameters.append("scope", "https://www.googleapis.com/auth/drive.appdata")
            parameters.append("access_type", "offline")
            parameters.append("prompt", "consent")
            parameters.append("code_challenge", codeChallenge)
            parameters.append("code_challenge_method", "S256")
            parameters.append("state", state)
          }
          .buildString()
      }
    }
  }

  override suspend fun handleRedirect(uri: String): OAuthResult {
    val params =
      runCatching { parseOAuthRedirectParameters(uri) }
        .getOrElse { e ->
          Logger.e(e) { "Failed to parse OAuth redirect URI" }
          return OAuthResult.Failure(serviceType = null)
        }

    val pending = pendingState ?: pendingStore.load()
    if (pending == null) {
      Logger.w { "Received OAuth redirect without pending auth state" }
      return OAuthResult.Failure(serviceType = null)
    }

    val returnedState = params["state"]
    if (returnedState != null && returnedState != pending.state) {
      Logger.w { "Ignoring OAuth redirect with mismatched state for ${pending.serviceType}" }
      return OAuthResult.Failure(serviceType = pending.serviceType)
    }

    val error = params["error"]
    if (!error.isNullOrBlank()) {
      clearPendingState()
      val description = params["error_description"]
      Logger.w { "OAuth authorization error for ${pending.serviceType}: $error ($description)" }
      return if (error == "access_denied") {
        OAuthResult.Cancelled
      } else {
        OAuthResult.Failure(serviceType = pending.serviceType, message = description ?: error)
      }
    }

    if (returnedState == null) {
      Logger.w { "Rejecting OAuth redirect missing state parameter for ${pending.serviceType}" }
      return OAuthResult.Failure(serviceType = pending.serviceType)
    }

    val code = params["code"]
    if (code.isNullOrBlank()) {
      clearPendingState()
      Logger.w { "OAuth redirect missing authorization code for ${pending.serviceType}" }
      return OAuthResult.Failure(serviceType = pending.serviceType)
    }

    clearPendingState()

    return try {
      val (accessToken, refreshToken) =
        when (pending.serviceType) {
          ServiceType.GOOGLE_DRIVE -> {
            val httpResponse =
              httpClient.submitForm(
                url = "https://oauth2.googleapis.com/token",
                formParameters =
                  Parameters.build {
                    append("code", code)
                    append("grant_type", "authorization_code")
                    append("client_id", GOOGLE_DRIVE_CLIENT_ID)
                    GOOGLE_DRIVE_CLIENT_SECRET?.let { append("client_secret", it) }
                    append("redirect_uri", pending.redirectUri)
                    append("code_verifier", pending.codeVerifier)
                  },
              )
            if (!httpResponse.status.isSuccess()) {
              val errorBody = httpResponse.bodyAsText()
              Logger.e {
                "Google Drive token exchange failed: ${httpResponse.status}. Body: $errorBody"
              }
              return OAuthResult.Failure(serviceType = pending.serviceType)
            }
            val response: GoogleTokenResponse = httpResponse.body()
            response.accessToken to response.refreshToken
          }
          else -> {
            val httpResponse =
              httpClient.submitForm(
                url = "https://api.dropboxapi.com/oauth2/token",
                formParameters =
                  Parameters.build {
                    append("code", code)
                    append("grant_type", "authorization_code")
                    append("client_id", DROPBOX_CLIENT_ID)
                    append("redirect_uri", pending.redirectUri)
                    append("code_verifier", pending.codeVerifier)
                  },
              )
            if (!httpResponse.status.isSuccess()) {
              val errorBody = httpResponse.bodyAsText()
              Logger.e { "Dropbox token exchange failed: ${httpResponse.status}. Body: $errorBody" }
              return OAuthResult.Failure(serviceType = pending.serviceType)
            }
            val response: DropboxTokenResponse = httpResponse.body()
            response.accessToken to response.refreshToken
          }
        }

      val existingUser = userRepository.currentUser()
      val previousServiceType = existingUser?.serviceType
      if (previousServiceType != null && previousServiceType != pending.serviceType) {
        signOutFromService(previousServiceType)
      }

      val effectiveRefreshToken =
        refreshToken
          ?: existingUser?.refreshToken?.takeIf {
            previousServiceType == pending.serviceType && it.isNotBlank()
          }
          ?: ""

      // Placeholder user data, replace if providers approve getting user info via API
      val (placeholderName, placeholderEmail) =
        when (pending.serviceType) {
          ServiceType.GOOGLE_DRIVE -> "Google Drive User" to "user@googledrive"
          else -> "Dropbox User" to "user@dropbox"
        }
      userRepository.saveUser(
        id = "1",
        name = placeholderName,
        email = placeholderEmail,
        avatarUrl = "",
        token = accessToken,
        refreshToken = effectiveRefreshToken,
        serviceType = pending.serviceType,
      )

      tokenProvider.saveAccessToken(pending.serviceType, accessToken)
      if (effectiveRefreshToken.isNotBlank()) {
        tokenProvider.saveRefreshToken(pending.serviceType, effectiveRefreshToken)
      }

      OAuthResult.Success
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Logger.e("AuthError", e)
      OAuthResult.Failure(serviceType = pending.serviceType, message = e.message)
    }
  }

  private suspend fun clearPendingState() {
    pendingState = null
    pendingStore.clear()
  }

  @OptIn(ExperimentalEncodingApi::class)
  private fun generateRandomUrlSafeToken(): String {
    val bytes = generateSecureRandomBytes(32)
    return Base64.UrlSafe.encode(bytes).trimEnd('=')
  }

  @OptIn(ExperimentalEncodingApi::class)
  private fun generateCodeChallenge(verifier: String): String {
    val hash = verifier.encodeUtf8().sha256().toByteArray()
    return Base64.UrlSafe.encode(hash).trimEnd('=')
  }
}

internal fun parseOAuthRedirectParameters(uri: String): Map<String, String> {
  val parsedUrl = Url(uri)
  val queryParams = buildMap {
    parsedUrl.parameters.forEach { key, values -> values.firstOrNull()?.let { put(key, it) } }
  }
  if (queryParams.containsKey("code") || queryParams.containsKey("error")) {
    return queryParams
  }

  val fragment = parsedUrl.fragment
  if (fragment.isBlank()) return queryParams

  val fragmentParams = parseQueryString(fragment)
  return buildMap {
    putAll(queryParams)
    fragmentParams.forEach { key, values ->
      if (!containsKey(key)) {
        values.firstOrNull()?.let { put(key, it) }
      }
    }
  }
}

@Serializable
internal data class DropboxTokenResponse(
  @SerialName("access_token") val accessToken: String,
  @SerialName("refresh_token") val refreshToken: String? = null,
)

@Serializable internal data class DropboxName(@SerialName("display_name") val displayName: String)

@Serializable
internal data class GoogleTokenResponse(
  @SerialName("access_token") val accessToken: String,
  @SerialName("refresh_token") val refreshToken: String? = null,
)
