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

import dev.sasikanth.rss.reader.core.model.local.User
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudNewsError
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudNewsFeed
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudNewsFeedsPayload
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudNewsFolder
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudNewsFoldersPayload
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudNewsItem
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudNewsItemsPayload
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudNewsStatusPayload
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudNewsUser
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudNewsVersionPayload
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudOcsUserResponse
import dev.sasikanth.rss.reader.core.network.localnetwork.isLocalNetworkPermissionRequired
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.resources.delete
import io.ktor.client.plugins.resources.get
import io.ktor.client.plugins.resources.post
import io.ktor.client.plugins.resources.put
import io.ktor.client.request.header
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMessageBuilder
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlin.io.encoding.Base64
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import me.tatarka.inject.annotations.Inject

@Inject
class NextcloudNewsSource(
  private val appHttpClient: HttpClient,
  private val user: suspend () -> User?,
  private val dispatchersProvider: DispatchersProvider,
) {

  private val httpClientMutex = Mutex()
  private val defaultHttpClient by lazy {
    appHttpClient.config {
      followRedirects = true

      install(HttpTimeout) {
        requestTimeoutMillis = 60_000
        socketTimeoutMillis = 60_000
        connectTimeoutMillis = 15_000
      }

      install(ContentNegotiation) {
        json(
          Json {
            ignoreUnknownKeys = true
            useAlternativeNames = false
            coerceInputValues = true
          }
        )
      }
    }
  }

  private var _authenticatedHttpClient: HttpClient? = null
  private var cachedAuth: CachedAuth? = null

  companion object {
    const val BASIC_AUTH_PREFIX = "Basic "
    const val LIST_TYPE_FEED = 0
    const val LIST_TYPE_FOLDER = 1
    const val LIST_TYPE_STARRED = 2
    const val LIST_TYPE_ALL = 3
    const val LIST_TYPE_UNREAD = 6

    private val KNOWN_NEWS_SUFFIXES =
      listOf(
        "/index.php/apps/news/api/v1-3",
        "/index.php/apps/news/api/v1-2",
        "/index.php/apps/news/api",
        "/index.php/apps/news",
        "/apps/news/api/v1-3",
        "/apps/news/api/v1-2",
        "/apps/news/api",
        "/apps/news",
      )

    fun encodeBasicAuth(username: String, password: String): String {
      require(!username.contains(':')) { "Basic auth username must not contain ':'" }
      val encoded = Base64.encode("$username:$password".encodeToByteArray())
      return "$BASIC_AUTH_PREFIX$encoded"
    }

    fun normalizeServerUrl(rawUrl: String): String {
      var normalized = rawUrl.trim()
      if (normalized.isEmpty()) return ""

      if (
        !normalized.startsWith("http://", ignoreCase = true) &&
          !normalized.startsWith("https://", ignoreCase = true)
      ) {
        normalized = "https://$normalized"
      }

      normalized = normalized.trimEnd('/')
      for (suffix in KNOWN_NEWS_SUFFIXES) {
        if (normalized.endsWith(suffix, ignoreCase = true)) {
          normalized = normalized.dropLast(suffix.length)
          break
        }
      }

      normalized = normalized.trimEnd('/')
      return "$normalized/"
    }
  }

  suspend fun verify(endpoint: String, username: String, password: String): NextcloudNewsUser? {
    val normalizedEndpoint = normalizeServerUrl(endpoint)
    if (normalizedEndpoint.isBlank()) return null

    val token = encodeBasicAuth(username, password)
    return withContext(dispatchersProvider.io) {
      try {
        val client =
          defaultHttpClient.config {
            defaultRequest {
              url(normalizedEndpoint)
              applyDefaultHeaders(token)
            }
          }

        val versionResponse = client.get(NextcloudNewsApi.Version())
        if (versionResponse.status != HttpStatusCode.OK) return@withContext null
        val versionPayload = versionResponse.body<NextcloudNewsVersionPayload>()
        if (versionPayload.version.isBlank()) return@withContext null

        val foldersResponse = client.get(NextcloudNewsApi.Folders())
        if (foldersResponse.status != HttpStatusCode.OK) return@withContext null
        foldersResponse.body<NextcloudNewsFoldersPayload>()

        val ocsData =
          runCatching {
              val ocsResponse = client.get(NextcloudOcsUser())
              if (ocsResponse.status == HttpStatusCode.OK) {
                ocsResponse.body<NextcloudOcsUserResponse>().ocs?.data
              } else {
                null
              }
            }
            .getOrNull()

        NextcloudNewsUser(
          id = ocsData?.id?.takeIf { it.isNotBlank() } ?: username,
          displayName = ocsData?.displayName?.takeIf { it.isNotBlank() } ?: username,
          email = ocsData?.email.orEmpty(),
          version = versionPayload.version,
        )
      } catch (e: Exception) {
        if (e is CancellationException || e.isLocalNetworkPermissionRequired()) {
          throw e
        }
        null
      }
    }
  }

  suspend fun status(): NextcloudNewsStatusPayload {
    return withContext(dispatchersProvider.io) {
      authenticatedHttpClient().get(NextcloudNewsApi.Status()).body()
    }
  }

  suspend fun folders(): List<NextcloudNewsFolder> {
    return withContext(dispatchersProvider.io) {
      authenticatedHttpClient()
        .get(NextcloudNewsApi.Folders())
        .body<NextcloudNewsFoldersPayload>()
        .folders
    }
  }

  suspend fun addFolder(name: String): NextcloudNewsFolder {
    return withContext(dispatchersProvider.io) {
      val response =
        authenticatedHttpClient().post(NextcloudNewsApi.Folders()) {
          contentType(ContentType.Application.Json)
          setBody(buildJsonObject { put("name", name) })
        }

      if (response.status.isSuccess()) {
        response.body<NextcloudNewsFoldersPayload>().folders.firstOrNull()
          ?: folders().find { it.name == name }
          ?: throw Exception("Failed to add folder: empty response")
      } else {
        val errorMessage = runCatching { response.body<NextcloudNewsError>().message }.getOrNull()
        folders().find { it.name == name }
          ?: throw Exception(errorMessage ?: "Failed to add folder: ${response.status}")
      }
    }
  }

  suspend fun renameFolder(folderId: Long, name: String) {
    withContext(dispatchersProvider.io) {
      val response =
        authenticatedHttpClient().put(NextcloudNewsApi.Folder(folderId = folderId)) {
          contentType(ContentType.Application.Json)
          setBody(buildJsonObject { put("name", name) })
        }

      if (response.status == HttpStatusCode.NotFound) {
        // no-op: folder does not exist, or must have been deleted remotely
      } else if (!response.status.isSuccess()) {
        val errorMessage = runCatching { response.body<NextcloudNewsError>().message }.getOrNull()
        throw Exception(errorMessage ?: "Failed to rename folder: ${response.status}")
      }
    }
  }

  suspend fun deleteFolder(folderId: Long) {
    withContext(dispatchersProvider.io) {
      val response = authenticatedHttpClient().delete(NextcloudNewsApi.Folder(folderId = folderId))

      if (response.status == HttpStatusCode.NotFound) {
        // no-op: folder does not exist, or must have been deleted remotely
      } else if (!response.status.isSuccess()) {
        val errorMessage = runCatching { response.body<NextcloudNewsError>().message }.getOrNull()
        throw Exception(errorMessage ?: "Failed to delete folder: ${response.status}")
      }
    }
  }

  suspend fun feeds(): NextcloudNewsFeedsPayload {
    return withContext(dispatchersProvider.io) {
      authenticatedHttpClient().get(NextcloudNewsApi.Feeds()).body()
    }
  }

  suspend fun addFeed(url: String, folderId: Long? = null): NextcloudNewsFeed {
    return withContext(dispatchersProvider.io) {
      val response =
        authenticatedHttpClient().post(NextcloudNewsApi.Feeds()) {
          contentType(ContentType.Application.Json)
          setBody(
            buildJsonObject {
              put("url", url)
              if (folderId != null) {
                put("folderId", folderId)
              } else {
                put("folderId", JsonNull)
              }
            }
          )
        }

      if (response.status.isSuccess()) {
        response.body<NextcloudNewsFeedsPayload>().feeds.firstOrNull()
          ?: feeds().feeds.find { it.url == url }
          ?: throw Exception("Failed to add feed: empty response")
      } else {
        val errorMessage = runCatching { response.body<NextcloudNewsError>().message }.getOrNull()
        feeds().feeds.find { it.url == url }
          ?: throw Exception(errorMessage ?: "Failed to add feed: ${response.status}")
      }
    }
  }

  suspend fun deleteFeed(feedId: Long) {
    withContext(dispatchersProvider.io) {
      val response = authenticatedHttpClient().delete(NextcloudNewsApi.Feed(feedId = feedId))

      if (response.status == HttpStatusCode.NotFound) {
        // no-op: feed does not exist, or must have been deleted remotely
      } else if (!response.status.isSuccess()) {
        val errorMessage = runCatching { response.body<NextcloudNewsError>().message }.getOrNull()
        throw Exception(errorMessage ?: "Failed to delete feed: ${response.status}")
      }
    }
  }

  suspend fun renameFeed(feedId: Long, title: String) {
    withContext(dispatchersProvider.io) {
      val response =
        authenticatedHttpClient().post(
          NextcloudNewsApi.Feed.Rename(parent = NextcloudNewsApi.Feed(feedId = feedId))
        ) {
          contentType(ContentType.Application.Json)
          setBody(buildJsonObject { put("feedTitle", title) })
        }

      if (response.status == HttpStatusCode.NotFound) {
        // no-op: feed does not exist, or must have been deleted remotely
      } else if (!response.status.isSuccess()) {
        val errorMessage = runCatching { response.body<NextcloudNewsError>().message }.getOrNull()
        throw Exception(errorMessage ?: "Failed to rename feed: ${response.status}")
      }
    }
  }

  suspend fun moveFeed(feedId: Long, folderId: Long?) {
    withContext(dispatchersProvider.io) {
      val response =
        authenticatedHttpClient().post(
          NextcloudNewsApi.Feed.Move(parent = NextcloudNewsApi.Feed(feedId = feedId))
        ) {
          contentType(ContentType.Application.Json)
          setBody(
            buildJsonObject {
              if (folderId != null) {
                put("folderId", folderId)
              } else {
                put("folderId", JsonNull)
              }
            }
          )
        }

      if (response.status == HttpStatusCode.NotFound) {
        // no-op: feed does not exist, or must have been deleted remotely
      } else if (!response.status.isSuccess()) {
        val errorMessage = runCatching { response.body<NextcloudNewsError>().message }.getOrNull()
        throw Exception(errorMessage ?: "Failed to move feed: ${response.status}")
      }
    }
  }

  suspend fun items(
    type: Int = LIST_TYPE_ALL,
    id: Long = 0L,
    batchSize: Int = 500,
    offset: Long = 0L,
    getRead: Boolean = true,
    oldestFirst: Boolean = false,
  ): List<NextcloudNewsItem> {
    val effectiveGetRead =
      if (type == LIST_TYPE_STARRED || type == LIST_TYPE_UNREAD) {
        true
      } else {
        getRead
      }
    return withContext(dispatchersProvider.io) {
      authenticatedHttpClient()
        .get(
          NextcloudNewsApi.Items(
            batchSize = batchSize,
            offset = offset,
            type = type,
            id = id,
            getRead = effectiveGetRead,
            oldestFirst = oldestFirst,
          )
        )
        .body<NextcloudNewsItemsPayload>()
        .items
    }
  }

  suspend fun updatedItems(
    lastModified: Long,
    type: Int = LIST_TYPE_ALL,
    id: Long = 0L,
  ): List<NextcloudNewsItem> {
    return withContext(dispatchersProvider.io) {
      authenticatedHttpClient()
        .get(NextcloudNewsApi.UpdatedItems(lastModified = lastModified, type = type, id = id))
        .body<NextcloudNewsItemsPayload>()
        .items
    }
  }

  suspend fun markItemsAsRead(ids: List<Long>) {
    if (ids.isEmpty()) return
    withContext(dispatchersProvider.io) {
      val response =
        authenticatedHttpClient().post(NextcloudNewsApi.ReadMultiple()) {
          contentType(ContentType.Application.Json)
          setBody(
            buildJsonObject { putJsonArray("itemIds") { ids.forEach { add(JsonPrimitive(it)) } } }
          )
        }
      if (!response.status.isSuccess()) {
        throw Exception("Failed to mark items as read: ${response.status}")
      }
    }
  }

  suspend fun markItemsAsUnread(ids: List<Long>) {
    if (ids.isEmpty()) return
    withContext(dispatchersProvider.io) {
      val response =
        authenticatedHttpClient().post(NextcloudNewsApi.UnreadMultiple()) {
          contentType(ContentType.Application.Json)
          setBody(
            buildJsonObject { putJsonArray("itemIds") { ids.forEach { add(JsonPrimitive(it)) } } }
          )
        }
      if (!response.status.isSuccess()) {
        throw Exception("Failed to mark items as unread: ${response.status}")
      }
    }
  }

  suspend fun starItems(ids: List<Long>) {
    if (ids.isEmpty()) return
    withContext(dispatchersProvider.io) {
      val response =
        authenticatedHttpClient().post(NextcloudNewsApi.StarMultiple()) {
          contentType(ContentType.Application.Json)
          setBody(
            buildJsonObject { putJsonArray("itemIds") { ids.forEach { add(JsonPrimitive(it)) } } }
          )
        }
      if (!response.status.isSuccess()) {
        throw Exception("Failed to star items: ${response.status}")
      }
    }
  }

  suspend fun unstarItems(ids: List<Long>) {
    if (ids.isEmpty()) return
    withContext(dispatchersProvider.io) {
      val response =
        authenticatedHttpClient().post(NextcloudNewsApi.UnstarMultiple()) {
          contentType(ContentType.Application.Json)
          setBody(
            buildJsonObject { putJsonArray("itemIds") { ids.forEach { add(JsonPrimitive(it)) } } }
          )
        }
      if (!response.status.isSuccess()) {
        throw Exception("Failed to unstar items: ${response.status}")
      }
    }
  }

  private suspend fun authenticatedHttpClient(): HttpClient {
    return httpClientMutex.withLock {
      val user = user()
      if (user == null) {
        _authenticatedHttpClient = null
        cachedAuth = null
        return@withLock defaultHttpClient
      }

      val normalizedServerUrl = user.serverUrl?.let(::normalizeServerUrl)
      val auth = CachedAuth(userId = user.id, serverUrl = normalizedServerUrl, token = user.token)
      if (_authenticatedHttpClient != null && cachedAuth == auth) {
        return@withLock _authenticatedHttpClient!!
      }

      defaultHttpClient
        .config {
          defaultRequest {
            if (!normalizedServerUrl.isNullOrBlank()) {
              url(normalizedServerUrl)
            }

            applyDefaultHeaders(user.token)
          }
        }
        .also {
          _authenticatedHttpClient = it
          cachedAuth = auth
        }
    }
  }

  private fun HttpMessageBuilder.applyDefaultHeaders(token: String) {
    header("OCS-APIRequest", "true")
    header(HttpHeaders.Accept, ContentType.Application.Json.toString())

    val trimmed = token.trim()
    if (trimmed.isBlank()) return

    if (trimmed.startsWith(BASIC_AUTH_PREFIX)) {
      header(HttpHeaders.Authorization, trimmed)
    } else {
      header(HttpHeaders.Authorization, "$BASIC_AUTH_PREFIX$trimmed")
    }
  }

  private data class CachedAuth(val userId: String, val serverUrl: String?, val token: String)
}
