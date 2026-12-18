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

package dev.sasikanth.rss.reader.core.network.nextcloudnews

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
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long

class NextcloudNewsSourceTest {

  private data class RecordedRequest(
    val method: HttpMethod,
    val url: String,
    val headers: Headers,
    val body: String?,
  )

  private data class MockResponse(
    val status: HttpStatusCode = HttpStatusCode.OK,
    val body: String = "{}",
    val contentType: String = ContentType.Application.Json.toString(),
  )

  private fun createSource(
    userProvider: suspend () -> User? = { null },
    handler: (RecordedRequest) -> MockResponse,
  ): NextcloudNewsSource {
    val dispatchersProvider = TestDispatchersProvider()
    val httpClient =
      HttpClient(MockEngine) {
        install(Resources)
        engine {
          dispatcher = dispatchersProvider.io
          addHandler { request ->
            val recorded =
              RecordedRequest(
                method = request.method,
                url = request.url.toString(),
                headers = request.headers,
                body = (request.body as? TextContent)?.text,
              )
            val mock = handler(recorded)
            respond(
              content = mock.body,
              status = mock.status,
              headers = headersOf(HttpHeaders.ContentType, mock.contentType),
            )
          }
        }
      }

    return NextcloudNewsSource(
      appHttpClient = httpClient,
      user = userProvider,
      dispatchersProvider = dispatchersProvider,
    )
  }

  private fun testUser(
    id: String = "alice",
    serverUrl: String = "https://cloud.example.com/",
    token: String = NextcloudNewsSource.encodeBasicAuth("alice", "app-pass"),
  ): User {
    return User(
      id = id,
      name = "Alice",
      email = "alice@example.com",
      avatarUrl = null,
      token = token,
      refreshToken = "",
      serverUrl = serverUrl,
      lastSyncStatus = "IDLE",
      serviceType = ServiceType.NEXTCLOUD_NEWS,
    )
  }

  @Test
  fun normalizeServerUrlHandlesVariantsAndSubpaths() {
    assertEquals(
      "https://cloud.example.com/",
      NextcloudNewsSource.normalizeServerUrl("https://cloud.example.com"),
    )
    assertEquals(
      "https://cloud.example.com/",
      NextcloudNewsSource.normalizeServerUrl("cloud.example.com"),
    )
    assertEquals(
      "https://cloud.example.com/",
      NextcloudNewsSource.normalizeServerUrl("  https://cloud.example.com///  "),
    )
    assertEquals(
      "https://cloud.example.com/nextcloud/",
      NextcloudNewsSource.normalizeServerUrl("https://cloud.example.com/nextcloud"),
    )
    assertEquals(
      "https://cloud.example.com/nextcloud/",
      NextcloudNewsSource.normalizeServerUrl(
        "https://cloud.example.com/nextcloud/index.php/apps/news/api/v1-3/"
      ),
    )
    assertEquals(
      "https://cloud.example.com/",
      NextcloudNewsSource.normalizeServerUrl("https://cloud.example.com/apps/news/api/v1-2"),
    )
    assertEquals(
      "https://cloud.example.com/",
      NextcloudNewsSource.normalizeServerUrl("https://cloud.example.com/index.php/apps/news"),
    )
    assertEquals(
      "http://localhost:8080/",
      NextcloudNewsSource.normalizeServerUrl("http://localhost:8080"),
    )
    assertEquals("", NextcloudNewsSource.normalizeServerUrl("   "))
  }

  @Test
  fun encodeBasicAuthHandlesUtf8AndColonsInPasswordAndRejectsColonInUsername() {
    val password = "p@ss:word!✓"
    val encoded = NextcloudNewsSource.encodeBasicAuth("alice", password)
    assertEquals("Basic ${Base64.encode("alice:$password".encodeToByteArray())}", encoded)

    assertFailsWith<IllegalArgumentException> {
      NextcloudNewsSource.encodeBasicAuth("alice:bob", "secret")
    }
  }

  @Test
  fun verifySuccessWithOcsProfileSendsBasicAuthAndOcsHeader() = runTest {
    val requests = mutableListOf<RecordedRequest>()
    val source = createSource { req ->
      requests += req
      when {
        req.url.endsWith("/index.php/apps/news/api/v1-3/version") ->
          MockResponse(body = """{"version":"29.0.0"}""")
        req.url.endsWith("/index.php/apps/news/api/v1-3/folders") ->
          MockResponse(body = """{"folders":[]}""")
        req.url.contains("/ocs/v2.php/cloud/user") ->
          MockResponse(
            body =
              """{"ocs":{"data":{"id":"alice-uid","display-name":"Alice Smith","email":"alice@example.com"}}}"""
          )
        else -> MockResponse(status = HttpStatusCode.NotFound)
      }
    }

    val verified =
      source.verify(
        endpoint = "https://cloud.example.com/nextcloud/index.php/apps/news/api/v1-3",
        username = "alice",
        password = "secret-app-password",
      )

    assertNotNull(verified)
    assertEquals("alice-uid", verified.id)
    assertEquals("Alice Smith", verified.displayName)
    assertEquals("alice@example.com", verified.email)
    assertEquals("29.0.0", verified.version)

    val expectedAuth = NextcloudNewsSource.encodeBasicAuth("alice", "secret-app-password")
    assertEquals(3, requests.size)
    assertTrue(requests.all { it.headers["OCS-APIRequest"] == "true" })
    assertTrue(requests.all { it.headers[HttpHeaders.Authorization] == expectedAuth })
    assertEquals(
      "https://cloud.example.com/nextcloud/index.php/apps/news/api/v1-3/version",
      requests[0].url,
    )
    assertEquals(
      "https://cloud.example.com/nextcloud/index.php/apps/news/api/v1-3/folders",
      requests[1].url,
    )
    assertEquals(
      "https://cloud.example.com/nextcloud/ocs/v2.php/cloud/user?format=json",
      requests[2].url,
    )
  }

  @Test
  fun verifyFallsBackToUsernameWhenOcsReturnsNotFound() = runTest {
    val source = createSource { req ->
      when {
        req.url.endsWith("/version") -> MockResponse(body = """{"version":"29.0.0"}""")
        req.url.endsWith("/folders") -> MockResponse(body = """{"folders":[]}""")
        req.url.contains("/ocs/v2.php/cloud/user") -> MockResponse(status = HttpStatusCode.NotFound)
        else -> MockResponse(status = HttpStatusCode.NotFound)
      }
    }

    val verified =
      source.verify(endpoint = "https://cloud.example.com", username = "alice", password = "secret")

    assertNotNull(verified)
    assertEquals("alice", verified.id)
    assertEquals("alice", verified.displayName)
    assertEquals("", verified.email)
    assertEquals("29.0.0", verified.version)
  }

  @Test
  fun verifyReturnsNullOnUnauthorizedNotFoundOrHtmlLoginRedirect() = runTest {
    val unauthorizedSource = createSource {
      MockResponse(status = HttpStatusCode.Unauthorized, body = """{"message":"Unauthorized"}""")
    }
    assertNull(unauthorizedSource.verify("https://cloud.example.com", "alice", "wrong"))

    val notFoundSource = createSource {
      MockResponse(status = HttpStatusCode.NotFound, body = "{}")
    }
    assertNull(notFoundSource.verify("https://cloud.example.com", "alice", "secret"))

    val htmlRedirectSource = createSource {
      MockResponse(
        status = HttpStatusCode.OK,
        body = "<html><body>Login</body></html>",
        contentType = ContentType.Text.Html.toString(),
      )
    }
    assertNull(htmlRedirectSource.verify("https://cloud.example.com", "alice", "secret"))
  }

  @Test
  fun subpathUrlResolutionPreservesBasePath() = runTest {
    val urls = mutableListOf<String>()
    val source =
      createSource(userProvider = { testUser(serverUrl = "https://example.com/nextcloud/") }) { req
        ->
        urls += req.url
        MockResponse(body = """{"feeds":[],"starredCount":0}""")
      }

    source.feeds()

    assertEquals(listOf("https://example.com/nextcloud/index.php/apps/news/api/v1-3/feeds"), urls)
  }

  @Test
  fun foldersCrudAndConflictAndNotFoundFallback() = runTest {
    val requests = mutableListOf<RecordedRequest>()
    val source =
      createSource(userProvider = { testUser() }) { req ->
        requests += req
        when {
          req.method == HttpMethod.Post && req.url.endsWith("/folders") -> {
            val name =
              Json.parseToJsonElement(req.body!!).jsonObject["name"]?.jsonPrimitive?.content
            if (name == "Existing") {
              MockResponse(
                status = HttpStatusCode.Conflict,
                body = """{"message":"Folder already exists"}""",
              )
            } else {
              MockResponse(body = """{"folders":[{"id":12,"name":"$name"}]}""")
            }
          }
          req.method == HttpMethod.Get && req.url.endsWith("/folders") ->
            MockResponse(body = """{"folders":[{"id":5,"name":"Existing"}]}""")
          req.method == HttpMethod.Put && req.url.endsWith("/folders/12") ->
            MockResponse(status = HttpStatusCode.OK, body = "[]")
          req.method == HttpMethod.Delete && req.url.endsWith("/folders/999") ->
            MockResponse(status = HttpStatusCode.NotFound, body = """{"message":"Not found"}""")
          else -> MockResponse(status = HttpStatusCode.BadRequest)
        }
      }

    val existing = source.folders()
    assertEquals(1, existing.size)
    assertEquals(5L, existing.single().id)

    val created = source.addFolder("Tech")
    assertEquals(12L, created.id)
    assertEquals("Tech", created.name)

    val conflictFallback = source.addFolder("Existing")
    assertEquals(5L, conflictFallback.id)

    source.renameFolder(12L, "Renamed")
    val putReq = requests.first { it.method == HttpMethod.Put }
    assertEquals(
      "Renamed",
      Json.parseToJsonElement(putReq.body!!).jsonObject["name"]?.jsonPrimitive?.content,
    )

    source.deleteFolder(999L)
  }

  @Test
  fun feedsHealthFieldsAddRenameMoveAndDelete() = runTest {
    val requests = mutableListOf<RecordedRequest>()
    val source =
      createSource(userProvider = { testUser() }) { req ->
        requests += req
        when {
          req.method == HttpMethod.Get && req.url.endsWith("/feeds") ->
            MockResponse(
              body =
                """
                {
                  "feeds": [
                    {
                      "id": 39,
                      "url": "https://example.com/rss.xml",
                      "title": "Example Feed",
                      "faviconLink": "https://example.com/favicon.ico",
                      "folderId": null,
                      "unreadCount": 4,
                      "link": null,
                      "pinned": false,
                      "updateErrorCount": 3,
                      "lastUpdateError": "HTTP 500"
                    },
                    {
                      "id": 40,
                      "url": "https://existing.example.com/feed.xml",
                      "title": "Existing",
                      "folderId": 7
                    }
                  ],
                  "starredCount": 2,
                  "newestItemId": 500
                }
                """
                  .trimIndent()
            )
          req.method == HttpMethod.Post && req.url.endsWith("/feeds") -> {
            val obj = Json.parseToJsonElement(req.body!!).jsonObject
            val url = obj["url"]?.jsonPrimitive?.content
            if (url == "https://existing.example.com/feed.xml") {
              MockResponse(
                status = HttpStatusCode.Conflict,
                body = """{"message":"Feed already exists"}""",
              )
            } else {
              val folderId = obj["folderId"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.long
              MockResponse(
                body =
                  """{"feeds":[{"id":41,"url":"$url","title":"Added","folderId":${folderId ?: "null"},"unreadCount":null,"lastUpdateError":null}]}"""
              )
            }
          }
          req.method == HttpMethod.Post && req.url.endsWith("/feeds/41/rename") ->
            MockResponse(status = HttpStatusCode.OK, body = "[]")
          req.method == HttpMethod.Post && req.url.endsWith("/feeds/41/move") ->
            MockResponse(status = HttpStatusCode.OK, body = "[]")
          req.method == HttpMethod.Delete && req.url.endsWith("/feeds/404") ->
            MockResponse(status = HttpStatusCode.NotFound, body = """{"message":"Not found"}""")
          else -> MockResponse(status = HttpStatusCode.BadRequest)
        }
      }

    val payload = source.feeds()
    assertEquals(2, payload.feeds.size)
    assertEquals(2, payload.starredCount)
    assertEquals(500L, payload.newestItemId)
    val first = payload.feeds[0]
    assertNull(first.folderId)
    assertNull(first.link)
    assertEquals(3, first.updateErrorCount)
    assertEquals("HTTP 500", first.lastUpdateError)

    val addedInFolder = source.addFeed("https://new.example.com/rss", folderId = 7L)
    assertEquals(41L, addedInFolder.id)
    assertEquals(7L, addedInFolder.folderId)

    val addedAtRoot = source.addFeed("https://root.example.com/rss", folderId = null)
    assertNull(addedAtRoot.folderId)
    val rootAddReq = requests.last { it.method == HttpMethod.Post && it.url.endsWith("/feeds") }
    assertTrue(Json.parseToJsonElement(rootAddReq.body!!).jsonObject["folderId"] is JsonNull)

    val conflictFeed = source.addFeed("https://existing.example.com/feed.xml")
    assertEquals(40L, conflictFeed.id)

    source.renameFeed(41L, "Better Name")
    val renameReq = requests.first { it.url.endsWith("/feeds/41/rename") }
    assertEquals(HttpMethod.Post, renameReq.method)
    assertEquals(
      "Better Name",
      Json.parseToJsonElement(renameReq.body!!).jsonObject["feedTitle"]?.jsonPrimitive?.content,
    )

    source.moveFeed(41L, 7L)
    source.moveFeed(41L, null)
    val moveReqs = requests.filter { it.url.endsWith("/feeds/41/move") }
    assertEquals(2, moveReqs.size)
    assertEquals(
      7L,
      Json.parseToJsonElement(moveReqs[0].body!!).jsonObject["folderId"]?.jsonPrimitive?.long,
    )
    assertTrue(Json.parseToJsonElement(moveReqs[1].body!!).jsonObject["folderId"] is JsonNull)

    source.deleteFeed(404L)
  }

  @Test
  fun itemsForcesGetReadTrueForStarredAndUnreadAndUpdatedAndStatusMutationsUsePostItemIds() =
    runTest {
      val requests = mutableListOf<RecordedRequest>()
      val source =
        createSource(userProvider = { testUser() }) { req ->
          requests += req
          when {
            req.method == HttpMethod.Get && req.url.contains("/items/updated") ->
              MockResponse(
                body =
                  """{"items":[{"id":10,"feedId":1,"url":"https://a.test/10","unread":false,"starred":true}]}"""
              )
            req.method == HttpMethod.Get && req.url.contains("/items") ->
              MockResponse(
                body = """{"items":[{"id":9,"feedId":1,"unread":true,"starred":false}]}"""
              )
            req.method == HttpMethod.Post -> MockResponse(status = HttpStatusCode.OK, body = "[]")
            else -> MockResponse(status = HttpStatusCode.BadRequest)
          }
        }

      source.items(type = NextcloudNewsSource.LIST_TYPE_STARRED, getRead = false)
      source.items(type = NextcloudNewsSource.LIST_TYPE_UNREAD, getRead = false)
      source.items(
        type = NextcloudNewsSource.LIST_TYPE_FEED,
        id = 3L,
        batchSize = 100,
        offset = 50L,
        getRead = true,
        oldestFirst = true,
      )

      val itemReqs = requests.take(3)
      assertTrue(itemReqs[0].url.contains("type=2") && itemReqs[0].url.contains("getRead=true"))
      assertTrue(itemReqs[1].url.contains("type=6") && itemReqs[1].url.contains("getRead=true"))
      assertTrue(
        itemReqs[2].url.contains("type=0") &&
          itemReqs[2].url.contains("id=3") &&
          itemReqs[2].url.contains("batchSize=100") &&
          itemReqs[2].url.contains("offset=50") &&
          itemReqs[2].url.contains("oldestFirst=true")
      )

      val updated = source.updatedItems(lastModified = 1700000000L)
      assertEquals(1, updated.size)
      assertEquals(10L, updated.single().id)
      assertTrue(requests[3].url.contains("lastModified=1700000000"))

      source.markItemsAsRead(listOf(1L, 2L))
      source.markItemsAsUnread(listOf(3L))
      source.starItems(listOf(4L, 5L))
      source.unstarItems(listOf(6L))
      source.markItemsAsRead(emptyList())

      val mutationReqs = requests.drop(4)
      assertEquals(4, mutationReqs.size)
      assertTrue(mutationReqs[0].url.endsWith("/items/read/multiple"))
      assertTrue(mutationReqs[1].url.endsWith("/items/unread/multiple"))
      assertTrue(mutationReqs[2].url.endsWith("/items/star/multiple"))
      assertTrue(mutationReqs[3].url.endsWith("/items/unstar/multiple"))
      assertEquals(
        listOf(1L, 2L),
        Json.parseToJsonElement(mutationReqs[0].body!!).jsonObject["itemIds"]!!.jsonArray.map {
          it.jsonPrimitive.long
        },
      )
      assertEquals(
        listOf(4, 5),
        Json.parseToJsonElement(mutationReqs[2].body!!).jsonObject["itemIds"]!!.jsonArray.map {
          it.jsonPrimitive.int
        },
      )
    }

  @Test
  fun rebuildsAuthenticatedClientWhenCredentialsOrServerUrlChangeForSameUserId() = runTest {
    val recordedRequests = mutableListOf<RecordedRequest>()
    var currentUser =
      testUser(
        id = "alice",
        serverUrl = "https://one.example.com/",
        token = NextcloudNewsSource.encodeBasicAuth("alice", "pass-one"),
      )

    val source =
      createSource(userProvider = { currentUser }) { req ->
        recordedRequests += req
        MockResponse(body = """{"folders":[]}""")
      }

    source.folders()

    val newToken = NextcloudNewsSource.encodeBasicAuth("alice", "pass-two")
    currentUser = currentUser.copy(serverUrl = "https://two.example.com/nc", token = newToken)

    source.folders()

    assertEquals(2, recordedRequests.size)
    assertEquals(
      "https://one.example.com/index.php/apps/news/api/v1-3/folders",
      recordedRequests[0].url,
    )
    assertEquals(
      NextcloudNewsSource.encodeBasicAuth("alice", "pass-one"),
      recordedRequests[0].headers[HttpHeaders.Authorization],
    )

    assertEquals(
      "https://two.example.com/nc/index.php/apps/news/api/v1-3/folders",
      recordedRequests[1].url,
    )
    assertEquals(newToken, recordedRequests[1].headers[HttpHeaders.Authorization])
  }
}
