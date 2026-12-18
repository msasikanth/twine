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

package dev.sasikanth.rss.reader.data.sync

import dev.sasikanth.rss.reader.core.model.local.ServiceType
import dev.sasikanth.rss.reader.data.sync.auth.OAuthSessionExpiredException
import dev.sasikanth.rss.reader.data.sync.auth.OAuthTokenProvider
import dev.sasikanth.rss.reader.data.sync.dropbox.DropboxCloudServiceProvider
import dev.sasikanth.rss.reader.data.sync.google.GoogleDriveCloudServiceProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json

class DropboxTokenRefreshTest {

  private val json = Json { ignoreUnknownKeys = true }

  @Test
  fun should_refresh_token_when_401_occurs() = runTest {
    val tokenProvider = FakeTokenProvider()
    var requestCount = 0

    val mockEngine = MockEngine { request ->
      requestCount++
      when (request.url.toString()) {
        "https://api.dropboxapi.com/oauth2/token" -> {
          respond(
            content = """{"access_token": "new_token", "refresh_token": "new_refresh_token"}""",
            status = HttpStatusCode.OK,
            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
          )
        }
        "https://content.dropboxapi.com/2/files/download" -> {
          if (request.headers[HttpHeaders.Authorization] == "Bearer old_token") {
            respond(
              content =
                """{"error_summary": "expired_access_token/.", "error": {".tag": "expired_access_token"}}""",
              status = HttpStatusCode.Unauthorized,
              headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
          } else if (request.headers[HttpHeaders.Authorization] == "Bearer new_token") {
            respond(content = "success_content", status = HttpStatusCode.OK)
          } else {
            respond(content = "unauthorized", status = HttpStatusCode.Unauthorized)
          }
        }
        else -> respond(content = "not found", status = HttpStatusCode.NotFound)
      }
    }

    val httpClient = HttpClient(mockEngine) { install(ContentNegotiation) { json(json) } }

    val provider =
      DropboxCloudServiceProvider(
        httpClient = httpClient,
        tokenProvider = tokenProvider,
        onSignOut = {},
      )
    val result = provider.download("test.json")

    assertEquals("success_content", result)
    assertEquals("new_token", tokenProvider.accessToken)
    assertEquals("new_refresh_token", tokenProvider.refreshToken)
    assertEquals(3, requestCount)
  }

  @Test
  fun should_coalesce_concurrent_dropbox_401_refreshes_with_mutex() = runTest {
    val tokenProvider = FakeTokenProvider()
    var refreshCallCount = 0

    val mockEngine = MockEngine { request ->
      when (request.url.toString()) {
        "https://api.dropboxapi.com/oauth2/token" -> {
          refreshCallCount++
          delay(50)
          respond(
            content = """{"access_token": "fresh_token"}""",
            status = HttpStatusCode.OK,
            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
          )
        }
        "https://content.dropboxapi.com/2/files/download" -> {
          if (request.headers[HttpHeaders.Authorization] == "Bearer old_token") {
            respond(
              content = """{"error_summary": "invalid_access_token/."}""",
              status = HttpStatusCode.Unauthorized,
              headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
          } else {
            respond(content = "ok", status = HttpStatusCode.OK)
          }
        }
        else -> respond(content = "not found", status = HttpStatusCode.NotFound)
      }
    }

    val httpClient = HttpClient(mockEngine) { install(ContentNegotiation) { json(json) } }
    val provider =
      DropboxCloudServiceProvider(
        httpClient = httpClient,
        tokenProvider = tokenProvider,
        onSignOut = {},
      )

    val results =
      listOf(async { provider.download("a.json") }, async { provider.download("b.json") })
        .awaitAll()

    assertEquals(listOf("ok", "ok"), results)
    assertEquals(1, refreshCallCount)
  }

  @Test
  fun should_throw_session_expired_on_dropbox_invalid_grant() = runTest {
    val tokenProvider = FakeTokenProvider()

    val mockEngine = MockEngine { request ->
      when (request.url.toString()) {
        "https://api.dropboxapi.com/oauth2/token" -> {
          respond(
            content =
              """{"error": "invalid_grant", "error_description": "refresh token is invalid"}""",
            status = HttpStatusCode.BadRequest,
            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
          )
        }
        "https://content.dropboxapi.com/2/files/download" -> {
          respond(
            content = """{"error_summary": "expired_access_token/."}""",
            status = HttpStatusCode.Unauthorized,
            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
          )
        }
        else -> respond(content = "not found", status = HttpStatusCode.NotFound)
      }
    }

    val httpClient = HttpClient(mockEngine) { install(ContentNegotiation) { json(json) } }
    val provider =
      DropboxCloudServiceProvider(
        httpClient = httpClient,
        tokenProvider = tokenProvider,
        onSignOut = {},
      )

    val exception = assertFailsWith<OAuthSessionExpiredException> { provider.download("test.json") }
    assertEquals(ServiceType.DROPBOX, exception.serviceType)
  }

  @Test
  fun should_not_throw_session_expired_on_transient_refresh_500() = runTest {
    val tokenProvider = FakeTokenProvider()

    val mockEngine = MockEngine { request ->
      when (request.url.toString()) {
        "https://api.dropboxapi.com/oauth2/token" -> {
          respond(content = "internal error", status = HttpStatusCode.InternalServerError)
        }
        "https://content.dropboxapi.com/2/files/download" -> {
          respond(
            content = """{"error_summary": "expired_access_token/."}""",
            status = HttpStatusCode.Unauthorized,
            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
          )
        }
        else -> respond(content = "not found", status = HttpStatusCode.NotFound)
      }
    }

    val httpClient = HttpClient(mockEngine) { install(ContentNegotiation) { json(json) } }
    val provider =
      DropboxCloudServiceProvider(
        httpClient = httpClient,
        tokenProvider = tokenProvider,
        onSignOut = {},
      )

    assertNull(provider.download("test.json"))
  }

  @Test
  fun should_throw_session_expired_on_google_drive_invalid_grant() = runTest {
    val tokenProvider = FakeTokenProvider()

    val mockEngine = MockEngine { request ->
      when {
        request.url.toString() == "https://oauth2.googleapis.com/token" -> {
          respond(
            content =
              """{"error": "invalid_grant", "error_description": "Token has been expired or revoked."}""",
            status = HttpStatusCode.BadRequest,
            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
          )
        }
        request.url.toString().startsWith("https://www.googleapis.com/drive/v3/files") -> {
          respond(content = "unauthorized", status = HttpStatusCode.Unauthorized)
        }
        else -> respond(content = "not found", status = HttpStatusCode.NotFound)
      }
    }

    val httpClient = HttpClient(mockEngine) { install(ContentNegotiation) { json(json) } }
    val provider =
      GoogleDriveCloudServiceProvider(
        httpClient = httpClient,
        tokenProvider = tokenProvider,
        onSignOut = {},
      )

    val exception = assertFailsWith<OAuthSessionExpiredException> { provider.download("test.json") }
    assertEquals(ServiceType.GOOGLE_DRIVE, exception.serviceType)
  }
}

private class FakeTokenProvider(
  var accessToken: String? = "old_token",
  var refreshToken: String? = "refresh_token",
) : OAuthTokenProvider {
  override fun isSignedIn(serviceType: ServiceType): Flow<Boolean> = flowOf(accessToken != null)

  override suspend fun isSignedInImmediate(serviceType: ServiceType): Boolean = accessToken != null

  override suspend fun getAccessToken(serviceType: ServiceType): String? = accessToken

  override suspend fun saveAccessToken(serviceType: ServiceType, token: String?) {
    accessToken = token
  }

  override suspend fun getRefreshToken(serviceType: ServiceType): String? = refreshToken

  override suspend fun saveRefreshToken(serviceType: ServiceType, token: String?) {
    refreshToken = token
  }
}
