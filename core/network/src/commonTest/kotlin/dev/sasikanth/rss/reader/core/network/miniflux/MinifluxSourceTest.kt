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

package dev.sasikanth.rss.reader.core.network.miniflux

import dev.sasikanth.rss.reader.core.model.local.ServiceType
import dev.sasikanth.rss.reader.core.model.local.User
import dev.sasikanth.rss.reader.core.network.utils.TestDispatchersProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.resources.Resources
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest

class MinifluxSourceTest {

  private fun createSource(
    userProvider: suspend () -> User? = { null },
    status: HttpStatusCode = HttpStatusCode.OK,
    responseBody: (String) -> String = { "{}" },
    onRequest: (url: String, headers: Headers) -> Unit = { _, _ -> },
  ): MinifluxSource {
    val dispatchersProvider = TestDispatchersProvider()
    val httpClient =
      HttpClient(MockEngine) {
        install(Resources)
        engine {
          dispatcher = dispatchersProvider.io
          addHandler { request ->
            val url = request.url.toString()
            onRequest(url, request.headers)
            respond(
              content = responseBody(url),
              status = status,
              headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
          }
        }
      }
    return MinifluxSource(
      appHttpClient = httpClient,
      user = userProvider,
      dispatchersProvider = dispatchersProvider,
    )
  }

  @Test
  fun verifyWithApiKeySendsXAuthTokenHeader() = runTest {
    var capturedHeaders: Headers? = null
    val source =
      createSource(
        responseBody = { """{"id":1,"username":"alice"}""" },
        onRequest = { _, headers -> capturedHeaders = headers },
      )

    val user = source.verify(endpoint = "https://miniflux.example.com", token = "  my-api-key  ")

    assertNotNull(user)
    assertEquals(1L, user.id)
    assertEquals("alice", user.username)
    assertEquals("my-api-key", capturedHeaders?.get("X-Auth-Token"))
    assertNull(capturedHeaders?.get(HttpHeaders.Authorization))
  }

  @Test
  fun verifyWithUsernameAndPasswordSendsBasicAuthHeader() = runTest {
    var capturedHeaders: Headers? = null
    val source =
      createSource(
        responseBody = { """{"id":42,"username":"alice"}""" },
        onRequest = { _, headers -> capturedHeaders = headers },
      )

    val password = "p@ss:word!✓"
    val user =
      source.verify(
        endpoint = "https://miniflux.example.com",
        username = "alice",
        password = password,
      )

    val expectedToken = "Basic ${Base64.encode("alice:$password".encodeToByteArray())}"
    assertNotNull(user)
    assertEquals(42L, user.id)
    assertEquals("alice", user.username)
    assertEquals(expectedToken, capturedHeaders?.get(HttpHeaders.Authorization))
    assertNull(capturedHeaders?.get("X-Auth-Token"))
  }

  @Test
  fun encodeBasicAuthRejectsColonInUsername() {
    assertFailsWith<IllegalArgumentException> {
      MinifluxSource.encodeBasicAuth("alice:bob", "secret")
    }
  }

  @Test
  fun verifyReturnsNullOnUnauthorized() = runTest {
    val source =
      createSource(
        status = HttpStatusCode.Unauthorized,
        responseBody = { """{"error_message":"bad credentials"}""" },
      )

    val apiKeyUser = source.verify(endpoint = "https://miniflux.example.com", token = "bad-key")
    val basicAuthUser =
      source.verify(
        endpoint = "https://miniflux.example.com",
        username = "alice",
        password = "wrong",
      )

    assertNull(apiKeyUser)
    assertNull(basicAuthUser)
  }

  @Test
  fun existingApiKeyUserContinuesUsingXAuthToken() = runTest {
    var capturedHeaders: Headers? = null
    val existingUser =
      User(
        id = "1",
        name = "alice",
        email = "",
        avatarUrl = null,
        token = "legacy-api-key",
        refreshToken = "",
        serverUrl = "https://miniflux.example.com",
        lastSyncStatus = "IDLE",
        serviceType = ServiceType.MINIFLUX,
      )
    val source =
      createSource(
        userProvider = { existingUser },
        responseBody = { "[]" },
        onRequest = { _, headers -> capturedHeaders = headers },
      )

    val feeds = source.feeds()

    assertEquals(emptyList(), feeds)
    assertEquals("legacy-api-key", capturedHeaders?.get("X-Auth-Token"))
    assertNull(capturedHeaders?.get(HttpHeaders.Authorization))
  }

  @Test
  fun basicAuthUserSendsAuthorizationHeader() = runTest {
    var capturedHeaders: Headers? = null
    val basicToken = MinifluxSource.encodeBasicAuth("alice", "secret-pass")
    val basicUser =
      User(
        id = "1",
        name = "alice",
        email = "",
        avatarUrl = null,
        token = basicToken,
        refreshToken = "",
        serverUrl = "https://miniflux.example.com",
        lastSyncStatus = "IDLE",
        serviceType = ServiceType.MINIFLUX,
      )
    val source =
      createSource(
        userProvider = { basicUser },
        responseBody = { "[]" },
        onRequest = { _, headers -> capturedHeaders = headers },
      )

    val feeds = source.feeds()

    assertEquals(emptyList(), feeds)
    assertEquals(basicToken, capturedHeaders?.get(HttpHeaders.Authorization))
    assertNull(capturedHeaders?.get("X-Auth-Token"))
  }

  @Test
  fun rebuildsAuthenticatedClientWhenCredentialsChangeForSameUserId() = runTest {
    val recordedHeaders = mutableListOf<Headers>()
    var currentUser =
      User(
        id = "1",
        name = "alice",
        email = "",
        avatarUrl = null,
        token = "initial-api-key",
        refreshToken = "",
        serverUrl = "https://miniflux.example.com",
        lastSyncStatus = "IDLE",
        serviceType = ServiceType.MINIFLUX,
      )
    val source =
      createSource(
        userProvider = { currentUser },
        responseBody = { "[]" },
        onRequest = { _, headers -> recordedHeaders += headers },
      )

    source.feeds()

    val basicToken = MinifluxSource.encodeBasicAuth("alice", "new-password")
    currentUser =
      currentUser.copy(token = basicToken, serverUrl = "https://miniflux-new.example.com")

    source.feeds()

    assertEquals(2, recordedHeaders.size)
    assertEquals("initial-api-key", recordedHeaders[0]["X-Auth-Token"])
    assertNull(recordedHeaders[0][HttpHeaders.Authorization])

    assertEquals(basicToken, recordedHeaders[1][HttpHeaders.Authorization])
    assertNull(recordedHeaders[1]["X-Auth-Token"])
  }
}
