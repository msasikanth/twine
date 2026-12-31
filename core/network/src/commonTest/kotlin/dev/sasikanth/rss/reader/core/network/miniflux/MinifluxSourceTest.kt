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
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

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

  @Test
  fun feedsDeserializesHealthFields() = runTest {
    val user =
      User(
        id = "1",
        name = "alice",
        email = "",
        avatarUrl = null,
        token = "api-key",
        refreshToken = "",
        serverUrl = "https://miniflux.example.com",
        lastSyncStatus = "IDLE",
        serviceType = ServiceType.MINIFLUX,
      )
    val source =
      createSource(
        userProvider = { user },
        responseBody = {
          """
          [
            {
              "id": 10,
              "title": "Broken Feed",
              "site_url": "https://broken.example.com",
              "feed_url": "https://broken.example.com/rss",
              "category": { "id": 1, "title": "Tech" },
              "checked_at": "2026-05-01T10:00:00Z",
              "parsing_error_count": 3,
              "parsing_error_message": "HTTP 404 Not Found",
              "disabled": true
            }
          ]
          """
            .trimIndent()
        },
      )

    val feeds = source.feeds()

    assertEquals(1, feeds.size)
    val feed = feeds.single()
    assertEquals("2026-05-01T10:00:00Z", feed.checkedAt)
    assertEquals(3, feed.parsingErrorCount)
    assertEquals("HTTP 404 Not Found", feed.parsingErrorMessage)
    assertTrue(feed.disabled)
  }

  @Test
  fun refreshFeedAndUpdateFeedSendExpectedRequests() = runTest {
    val user =
      User(
        id = "1",
        name = "alice",
        email = "",
        avatarUrl = null,
        token = "api-key",
        refreshToken = "",
        serverUrl = "https://miniflux.example.com",
        lastSyncStatus = "IDLE",
        serviceType = ServiceType.MINIFLUX,
      )
    val requests = mutableListOf<Triple<HttpMethod, String, String?>>()
    val dispatchersProvider = TestDispatchersProvider()
    val httpClient =
      HttpClient(MockEngine) {
        install(Resources)
        engine {
          dispatcher = dispatchersProvider.io
          addHandler { request ->
            val bodyText = (request.body as? TextContent)?.text
            requests += Triple(request.method, request.url.toString(), bodyText)
            respond(
              content = "",
              status = HttpStatusCode.NoContent,
              headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
          }
        }
      }
    val source =
      MinifluxSource(
        appHttpClient = httpClient,
        user = { user },
        dispatchersProvider = dispatchersProvider,
      )

    source.refreshFeed(feedId = 77L)
    source.updateFeed(feedId = 77L, feedUrl = "https://new.example.com/feed.xml", disabled = true)

    assertEquals(2, requests.size)
    assertEquals(HttpMethod.Put, requests[0].first)
    assertEquals("https://miniflux.example.com/v1/feeds/77/refresh", requests[0].second)

    assertEquals(HttpMethod.Put, requests[1].first)
    assertEquals("https://miniflux.example.com/v1/feeds/77", requests[1].second)
    val payload = Json.parseToJsonElement(requests[1].third!!).jsonObject
    assertEquals("https://new.example.com/feed.xml", payload["feed_url"]?.jsonPrimitive?.content)
    assertEquals(true, payload["disabled"]?.jsonPrimitive?.boolean)
  }

  @Test
  fun entriesForwardsOrderDirectionAndCursorParameters() = runTest {
    val user =
      User(
        id = "1",
        name = "alice",
        email = "",
        avatarUrl = null,
        token = "api-key",
        refreshToken = "",
        serverUrl = "https://miniflux.example.com",
        lastSyncStatus = "IDLE",
        serviceType = ServiceType.MINIFLUX,
      )
    val requestedUrls = mutableListOf<String>()
    val source =
      createSource(
        userProvider = { user },
        responseBody = { """{"total":0,"entries":[]}""" },
        onRequest = { url, _ -> requestedUrls += url },
      )

    source.entries(limit = 200, beforeEntryId = 500L, order = "id", direction = "desc")
    source.entries(limit = 200, afterEntryId = 1000L, order = "id", direction = "asc")

    assertEquals(2, requestedUrls.size)
    assertTrue(requestedUrls[0].contains("limit=200"))
    assertTrue(requestedUrls[0].contains("before_entry_id=500"))
    assertTrue(requestedUrls[0].contains("order=id"))
    assertTrue(requestedUrls[0].contains("direction=desc"))
    assertTrue(requestedUrls[1].contains("limit=200"))
    assertTrue(requestedUrls[1].contains("after_entry_id=1000"))
    assertTrue(requestedUrls[1].contains("order=id"))
    assertTrue(requestedUrls[1].contains("direction=asc"))
  }

  @Test
  fun markEntriesAsReadSendsPutWithIdsAndStatus() = runTest {
    val user =
      User(
        id = "1",
        name = "alice",
        email = "",
        avatarUrl = null,
        token = "api-key",
        refreshToken = "",
        serverUrl = "https://miniflux.example.com",
        lastSyncStatus = "IDLE",
        serviceType = ServiceType.MINIFLUX,
      )
    val requests = mutableListOf<Triple<HttpMethod, String, String?>>()
    val dispatchersProvider = TestDispatchersProvider()
    val httpClient =
      HttpClient(MockEngine) {
        install(Resources)
        engine {
          dispatcher = dispatchersProvider.io
          addHandler { request ->
            val bodyText = (request.body as? TextContent)?.text
            requests += Triple(request.method, request.url.toString(), bodyText)
            respond(
              content = "",
              status = HttpStatusCode.NoContent,
              headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
          }
        }
      }
    val source =
      MinifluxSource(
        appHttpClient = httpClient,
        user = { user },
        dispatchersProvider = dispatchersProvider,
      )

    source.markEntriesAsRead(listOf(10L, 20L, 30L))

    assertEquals(1, requests.size)
    assertEquals(HttpMethod.Put, requests[0].first)
    assertEquals("https://miniflux.example.com/v1/entries", requests[0].second)
    val body = Json.parseToJsonElement(requests[0].third!!).jsonObject
    assertEquals("read", body["status"]?.jsonPrimitive?.content)
    assertEquals("[10,20,30]", body["entry_ids"].toString())
  }

  @Test
  fun overridesPreinstalledHttpTimeoutTo60Seconds() = runTest {
    val user =
      User(
        id = "1",
        name = "alice",
        email = "",
        avatarUrl = null,
        token = "api-key",
        refreshToken = "",
        serverUrl = "https://miniflux.example.com",
        lastSyncStatus = "IDLE",
        serviceType = ServiceType.MINIFLUX,
      )
    var capturedRequestTimeout: Long? = null
    var capturedSocketTimeout: Long? = null
    val dispatchersProvider = TestDispatchersProvider()
    val httpClient =
      HttpClient(MockEngine) {
        install(io.ktor.client.plugins.HttpTimeout) {
          requestTimeoutMillis = 30_000
          connectTimeoutMillis = 15_000
          socketTimeoutMillis = 20_000
        }
        install(Resources)
        engine {
          dispatcher = dispatchersProvider.io
          addHandler { request ->
            val cap = request.getCapabilityOrNull(io.ktor.client.plugins.HttpTimeoutCapability)
            capturedRequestTimeout = cap?.requestTimeoutMillis
            capturedSocketTimeout = cap?.socketTimeoutMillis
            respond(
              content = "[]",
              status = HttpStatusCode.OK,
              headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
            )
          }
        }
      }
    val source =
      MinifluxSource(
        appHttpClient = httpClient,
        user = { user },
        dispatchersProvider = dispatchersProvider,
      )

    source.feeds()

    assertEquals(60_000L, capturedRequestTimeout)
    assertEquals(60_000L, capturedSocketTimeout)
  }
}
