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

package dev.sasikanth.rss.reader.data.sync.google

import co.touchlab.kermit.Logger
import dev.sasikanth.rss.reader.core.model.local.ServiceType
import dev.sasikanth.rss.reader.data.sync.FileCloudServiceProvider
import dev.sasikanth.rss.reader.data.sync.auth.GOOGLE_DRIVE_CLIENT_ID
import dev.sasikanth.rss.reader.data.sync.auth.GOOGLE_DRIVE_CLIENT_SECRET
import dev.sasikanth.rss.reader.data.sync.auth.GoogleTokenResponse
import dev.sasikanth.rss.reader.data.sync.auth.OAuthSessionExpiredException
import dev.sasikanth.rss.reader.data.sync.auth.OAuthTokenProvider
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.delete
import io.ktor.client.request.forms.submitForm
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * Google Drive sync provider that stores sync files in the app data folder (`appDataFolder` space),
 * which is hidden from the user's Drive and scoped to this app.
 */
class GoogleDriveCloudServiceProvider(
  private val httpClient: HttpClient,
  private val tokenProvider: OAuthTokenProvider,
  private val onSignOut: suspend () -> Unit,
) : FileCloudServiceProvider {

  override val cloudService = ServiceType.GOOGLE_DRIVE

  private val refreshMutex = Mutex()
  private val syncHttpClient by lazy {
    httpClient.config {
      install(HttpTimeout) {
        requestTimeoutMillis = 60_000
        socketTimeoutMillis = 60_000
        connectTimeoutMillis = 15_000
      }
    }
  }
  private val fileIdCacheMutex = Mutex()
  private val fileIdCache = mutableMapOf<String, String>()

  override fun isSignedIn(): Flow<Boolean> = tokenProvider.isSignedIn(cloudService)

  override suspend fun isSignedInImmediate(): Boolean =
    tokenProvider.isSignedInImmediate(cloudService)

  override suspend fun signOut() {
    fileIdCacheMutex.withLock { fileIdCache.clear() }
    onSignOut()
  }

  private suspend fun refreshAccessToken(failedToken: String): String? =
    refreshMutex.withLock {
      val currentToken = tokenProvider.getAccessToken(cloudService)
      if (!currentToken.isNullOrBlank() && currentToken != failedToken) {
        return@withLock currentToken
      }

      val refreshToken = tokenProvider.getRefreshToken(cloudService)
      if (refreshToken.isNullOrBlank()) {
        throw OAuthSessionExpiredException(cloudService)
      }

      try {
        val httpResponse =
          syncHttpClient.submitForm(
            url = "https://oauth2.googleapis.com/token",
            formParameters =
              Parameters.build {
                append("refresh_token", refreshToken)
                append("grant_type", "refresh_token")
                append("client_id", GOOGLE_DRIVE_CLIENT_ID)
                GOOGLE_DRIVE_CLIENT_SECRET?.let { append("client_secret", it) }
              },
          )

        if (!httpResponse.status.isSuccess()) {
          val errorBody = httpResponse.bodyAsText()
          Logger.e {
            "Failed to refresh Google Drive access token: ${httpResponse.status}. Body: $errorBody"
          }
          if (
            (httpResponse.status == HttpStatusCode.BadRequest ||
              httpResponse.status == HttpStatusCode.Unauthorized) &&
              errorBody.contains("invalid_grant")
          ) {
            throw OAuthSessionExpiredException(cloudService)
          }
          return@withLock null
        }

        val response: GoogleTokenResponse = httpResponse.body()
        tokenProvider.saveAccessToken(cloudService, response.accessToken)
        if (response.refreshToken != null) {
          tokenProvider.saveRefreshToken(cloudService, response.refreshToken)
        }
        response.accessToken
      } catch (e: CancellationException) {
        throw e
      } catch (e: OAuthSessionExpiredException) {
        throw e
      } catch (e: Exception) {
        Logger.e(e) { "Failed to refresh Google Drive access token" }
        null
      }
    }

  private suspend fun executeWithToken(block: suspend (String) -> HttpResponse): HttpResponse {
    val token =
      tokenProvider.getAccessToken(cloudService) ?: throw OAuthSessionExpiredException(cloudService)
    var response = block(token)

    if (response.status == HttpStatusCode.Unauthorized) {
      val newToken = refreshAccessToken(failedToken = token)
      if (newToken != null) {
        response = block(newToken)
      }
    }
    return response
  }

  // Drive files are flat within the app data folder, so the leading "/" used by
  // other file providers is stripped from Drive file names and re-added on listing.
  private fun driveFileName(fileName: String): String = fileName.removePrefix("/")

  private suspend fun findFileId(fileName: String, forceRefresh: Boolean = false): String? {
    val key = driveFileName(fileName)
    if (!forceRefresh) {
      fileIdCacheMutex
        .withLock { fileIdCache[key] }
        ?.let {
          return it
        }
    }
    val response = executeWithToken { token ->
      syncHttpClient.get("https://www.googleapis.com/drive/v3/files") {
        header(HttpHeaders.Authorization, "Bearer $token")
        parameter("spaces", "appDataFolder")
        parameter("q", "name = '$key' and trashed = false")
        parameter("fields", "files(id, name)")
      }
    }

    if (response.status != HttpStatusCode.OK) return null

    val body = response.body<JsonObject>()
    val id = body["files"]?.jsonArray?.firstOrNull()?.jsonObject?.get("id")?.jsonPrimitive?.content
    fileIdCacheMutex.withLock {
      if (id != null) {
        fileIdCache[key] = id
      } else {
        fileIdCache.remove(key)
      }
    }
    return id
  }

  private suspend fun invalidateFileId(fileName: String) {
    fileIdCacheMutex.withLock { fileIdCache.remove(driveFileName(fileName)) }
  }

  @OptIn(ExperimentalUuidApi::class)
  private suspend fun createMultipartFile(fileName: String, data: String): HttpResponse {
    val metadata =
      Json.encodeToString(
        buildJsonObject {
          put("name", driveFileName(fileName))
          putJsonArray("parents") { add("appDataFolder") }
        }
      )
    val boundary = "twine_sync_${Uuid.random()}"
    val multipartBody = buildString {
      append("--$boundary\r\n")
      append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
      append(metadata)
      append("\r\n--$boundary\r\n")
      append("Content-Type: application/json\r\n\r\n")
      append(data)
      append("\r\n--$boundary--")
    }

    return executeWithToken { token ->
      syncHttpClient.post("https://www.googleapis.com/upload/drive/v3/files") {
        header(HttpHeaders.Authorization, "Bearer $token")
        parameter("uploadType", "multipart")
        header(HttpHeaders.ContentType, "multipart/related; boundary=$boundary")
        setBody(multipartBody.encodeToByteArray())
      }
    }
  }

  override suspend fun upload(fileName: String, data: String): Boolean {
    return try {
      var existingFileId = findFileId(fileName)
      var response =
        if (existingFileId != null) {
          val patchResponse = executeWithToken { token ->
            syncHttpClient.patch(
              "https://www.googleapis.com/upload/drive/v3/files/$existingFileId"
            ) {
              header(HttpHeaders.Authorization, "Bearer $token")
              parameter("uploadType", "media")
              contentType(ContentType.Application.Json)
              setBody(data)
            }
          }
          if (patchResponse.status == HttpStatusCode.NotFound) {
            invalidateFileId(fileName)
            existingFileId = findFileId(fileName, forceRefresh = true)
            if (existingFileId != null) {
              executeWithToken { token ->
                syncHttpClient.patch(
                  "https://www.googleapis.com/upload/drive/v3/files/$existingFileId"
                ) {
                  header(HttpHeaders.Authorization, "Bearer $token")
                  parameter("uploadType", "media")
                  contentType(ContentType.Application.Json)
                  setBody(data)
                }
              }
            } else {
              createMultipartFile(fileName, data)
            }
          } else {
            patchResponse
          }
        } else {
          createMultipartFile(fileName, data)
        }

      if (response.status.isSuccess() && existingFileId == null) {
        runCatching {
          val createdId = response.body<JsonObject>()["id"]?.jsonPrimitive?.content
          if (createdId != null) {
            fileIdCacheMutex.withLock { fileIdCache[driveFileName(fileName)] = createdId }
          }
        }
      }

      if (!response.status.isSuccess()) {
        val errorBody = response.bodyAsText()
        Logger.e {
          "Google Drive upload failed for $fileName: ${response.status}. Body: $errorBody"
        }
      }

      response.status.isSuccess()
    } catch (e: CancellationException) {
      throw e
    } catch (e: OAuthSessionExpiredException) {
      throw e
    } catch (e: Exception) {
      Logger.e(e) { "Google Drive upload failed for $fileName" }
      false
    }
  }

  override suspend fun download(fileName: String): String? {
    return try {
      val fileId = findFileId(fileName) ?: return null
      var response = executeWithToken { token ->
        syncHttpClient.get("https://www.googleapis.com/drive/v3/files/$fileId") {
          header(HttpHeaders.Authorization, "Bearer $token")
          parameter("alt", "media")
        }
      }

      if (response.status == HttpStatusCode.NotFound) {
        invalidateFileId(fileName)
        val refreshedId = findFileId(fileName, forceRefresh = true) ?: return null
        response = executeWithToken { token ->
          syncHttpClient.get("https://www.googleapis.com/drive/v3/files/$refreshedId") {
            header(HttpHeaders.Authorization, "Bearer $token")
            parameter("alt", "media")
          }
        }
      }

      if (response.status == HttpStatusCode.OK) {
        response.bodyAsText()
      } else {
        if (response.status != HttpStatusCode.NotFound) {
          val errorBody = response.bodyAsText()
          Logger.e {
            "Google Drive download failed for $fileName: ${response.status}. Body: $errorBody"
          }
        }
        null
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: OAuthSessionExpiredException) {
      throw e
    } catch (e: Exception) {
      Logger.e(e) { "Google Drive download failed for $fileName" }
      null
    }
  }

  override suspend fun listFiles(prefix: String): List<String> {
    return try {
      val response = executeWithToken { token ->
        syncHttpClient.get("https://www.googleapis.com/drive/v3/files") {
          header(HttpHeaders.Authorization, "Bearer $token")
          parameter("spaces", "appDataFolder")
          parameter("q", "trashed = false")
          parameter("fields", "files(id, name)")
          parameter("pageSize", "1000")
        }
      }

      if (response.status == HttpStatusCode.OK) {
        val body = response.body<JsonObject>()
        val files = body["files"]?.jsonArray ?: return emptyList()
        files
          .mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.content }
          .map { "/$it" }
          .filter { it.startsWith(prefix) }
      } else {
        val errorBody = response.bodyAsText()
        Logger.e { "Google Drive listFiles failed: ${response.status}. Body: $errorBody" }
        emptyList()
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: OAuthSessionExpiredException) {
      throw e
    } catch (e: Exception) {
      Logger.e(e) { "Google Drive listFiles failed" }
      emptyList()
    }
  }

  override suspend fun deleteFile(fileName: String): Boolean {
    return try {
      val fileId = findFileId(fileName) ?: return false
      val response = executeWithToken { token ->
        syncHttpClient.delete("https://www.googleapis.com/drive/v3/files/$fileId") {
          header(HttpHeaders.Authorization, "Bearer $token")
        }
      }

      if (!response.status.isSuccess()) {
        val errorBody = response.bodyAsText()
        Logger.e {
          "Google Drive deleteFile failed for $fileName: ${response.status}. Body: $errorBody"
        }
      } else {
        invalidateFileId(fileName)
      }

      response.status.isSuccess()
    } catch (e: CancellationException) {
      throw e
    } catch (e: OAuthSessionExpiredException) {
      throw e
    } catch (e: Exception) {
      Logger.e(e) { "Google Drive deleteFile failed for $fileName" }
      false
    }
  }
}
