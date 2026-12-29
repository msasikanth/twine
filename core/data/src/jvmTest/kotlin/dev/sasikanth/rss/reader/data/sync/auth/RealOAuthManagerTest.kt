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

import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.sasikanth.rss.reader.core.model.local.ServiceType
import dev.sasikanth.rss.reader.data.database.BlockedWord
import dev.sasikanth.rss.reader.data.database.Feed
import dev.sasikanth.rss.reader.data.database.FeedGroup
import dev.sasikanth.rss.reader.data.database.Post
import dev.sasikanth.rss.reader.data.database.PostContent
import dev.sasikanth.rss.reader.data.database.PostHighlight
import dev.sasikanth.rss.reader.data.database.PostNote
import dev.sasikanth.rss.reader.data.database.ReaderDatabase
import dev.sasikanth.rss.reader.data.database.ReadingHistory
import dev.sasikanth.rss.reader.data.database.SavedSearch
import dev.sasikanth.rss.reader.data.database.User
import dev.sasikanth.rss.reader.data.database.adapter.PostFlagsAdapter
import dev.sasikanth.rss.reader.data.repository.UserRepository
import dev.sasikanth.rss.reader.data.security.SecureStorage
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json

class RealOAuthManagerTest {

  private val json = Json { ignoreUnknownKeys = true }

  private lateinit var userRepository: UserRepository
  private lateinit var tokenProvider: RealOAuthTokenProvider

  @OptIn(ExperimentalCoroutinesApi::class)
  private val testDispatchers =
    object : DispatchersProvider {
      override val main: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val io: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val default: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val databaseRead: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val databaseWrite: CoroutineDispatcher = UnconfinedTestDispatcher()
    }

  private val dateAdapter =
    object : ColumnAdapter<Instant, Long> {
      override fun decode(databaseValue: Long): Instant =
        Instant.fromEpochMilliseconds(databaseValue)

      override fun encode(value: Instant): Long = value.toEpochMilliseconds()
    }

  @BeforeTest
  fun setup() {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    val database =
      ReaderDatabase(
        driver = driver,
        postAdapter =
          Post.Adapter(
            postDateAdapter = dateAdapter,
            createdAtAdapter = dateAdapter,
            updatedAtAdapter = dateAdapter,
            syncedAtAdapter = dateAdapter,
            flagsAdapter = PostFlagsAdapter,
            bookmarkUpdatedAtAdapter = dateAdapter,
          ),
        feedAdapter =
          Feed.Adapter(
            createdAtAdapter = dateAdapter,
            pinnedAtAdapter = dateAdapter,
            lastCleanUpAtAdapter = dateAdapter,
            lastUpdatedAtAdapter = dateAdapter,
            lastFetchAttemptAtAdapter = dateAdapter,
            lastSuccessfulFetchAtAdapter = dateAdapter,
            retryAfterAdapter = dateAdapter,
          ),
        feedGroupAdapter =
          FeedGroup.Adapter(
            createdAtAdapter = dateAdapter,
            updatedAtAdapter = dateAdapter,
            pinnedAtAdapter = dateAdapter,
          ),
        postContentAdapter = PostContent.Adapter(createdAtAdapter = dateAdapter),
        blockedWordAdapter = BlockedWord.Adapter(updatedAtAdapter = dateAdapter),
        userAdapter = User.Adapter(serviceTypeAdapter = EnumColumnAdapter()),
        readingHistoryAdapter =
          ReadingHistory.Adapter(readAtAdapter = dateAdapter, postDateAdapter = dateAdapter),
        savedSearchAdapter =
          SavedSearch.Adapter(
            createdAtAdapter = dateAdapter,
            updatedAtAdapter = dateAdapter,
            lastUsedAtAdapter = dateAdapter,
          ),
        postHighlightAdapter =
          PostHighlight.Adapter(
            colorAdapter = EnumColumnAdapter(),
            contentSourceAdapter = EnumColumnAdapter(),
            createdAtAdapter = dateAdapter,
            updatedAtAdapter = dateAdapter,
          ),
        postNoteAdapter =
          PostNote.Adapter(createdAtAdapter = dateAdapter, updatedAtAdapter = dateAdapter),
      )
    userRepository =
      UserRepository(
        userQueries = database.userQueries,
        secureStorage = InMemorySecureStorage(),
        dispatchersProvider = testDispatchers,
      )
    tokenProvider = RealOAuthTokenProvider(userRepository)
  }

  @Test
  fun completesSignInAfterProcessDeathUsingPersistedPendingState() = runTest {
    val pendingStore = InMemoryPendingOAuthStore()
    val httpClient =
      HttpClient(
        MockEngine { request ->
          assertEquals("https://api.dropboxapi.com/oauth2/token", request.url.toString())
          respond(
            content = """{"access_token": "access_123", "refresh_token": "refresh_456"}""",
            status = HttpStatusCode.OK,
            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
          )
        }
      ) {
        install(ContentNegotiation) { json(json) }
      }

    val managerBeforeDeath =
      RealOAuthManager(httpClient, tokenProvider, userRepository, pendingStore) {}
    val authUrl = managerBeforeDeath.getAuthUrl(ServiceType.DROPBOX)
    val state = Url(authUrl).parameters["state"]
    assertNotNull(state)
    assertNotNull(pendingStore.stored)

    // Simulate process death by creating a new manager instance sharing only persisted storage
    val managerAfterRestart =
      RealOAuthManager(httpClient, tokenProvider, userRepository, pendingStore) {}
    val result =
      managerAfterRestart.handleRedirect("twine://oauth?code=valid_code&state=$state#ignored")

    assertIs<OAuthResult.Success>(result)
    assertNull(pendingStore.stored)
    val savedUser = userRepository.currentUser()
    assertNotNull(savedUser)
    assertEquals(ServiceType.DROPBOX, savedUser.serviceType)
    assertEquals("access_123", savedUser.token)
    assertEquals("refresh_456", savedUser.refreshToken)
  }

  @Test
  fun rejectsMismatchedStateWithoutClearingActivePendingState() = runTest {
    val pendingStore = InMemoryPendingOAuthStore()
    val httpClient =
      HttpClient(MockEngine { respond(content = "unexpected", status = HttpStatusCode.OK) }) {
        install(ContentNegotiation) { json(json) }
      }

    val manager = RealOAuthManager(httpClient, tokenProvider, userRepository, pendingStore) {}
    manager.getAuthUrl(ServiceType.DROPBOX)

    val result = manager.handleRedirect("twine://oauth?code=valid_code&state=wrong_state")

    assertIs<OAuthResult.Failure>(result)
    assertNotNull(pendingStore.stored)
    assertNull(userRepository.currentUser())
  }

  @Test
  fun returnsCancelledWhenUserDeniesAccess() = runTest {
    val pendingStore = InMemoryPendingOAuthStore()
    val httpClient =
      HttpClient(MockEngine { respond(content = "unexpected", status = HttpStatusCode.OK) }) {
        install(ContentNegotiation) { json(json) }
      }

    val manager = RealOAuthManager(httpClient, tokenProvider, userRepository, pendingStore) {}
    val authUrl = manager.getAuthUrl(ServiceType.DROPBOX)
    val state = Url(authUrl).parameters["state"]

    val result =
      manager.handleRedirect(
        "twine://oauth?error=access_denied&error_description=User+cancelled&state=$state"
      )

    assertIs<OAuthResult.Cancelled>(result)
    assertNull(pendingStore.stored)
  }

  @Test
  fun returnsFailureWhenTokenEndpointReturnsHttpError() = runTest {
    val pendingStore = InMemoryPendingOAuthStore()
    val httpClient =
      HttpClient(
        MockEngine {
          respond(
            content = """{"error": "invalid_grant"}""",
            status = HttpStatusCode.BadRequest,
            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
          )
        }
      ) {
        install(ContentNegotiation) { json(json) }
      }

    val manager = RealOAuthManager(httpClient, tokenProvider, userRepository, pendingStore) {}
    val authUrl = manager.getAuthUrl(ServiceType.DROPBOX)
    val state = Url(authUrl).parameters["state"]

    val result = manager.handleRedirect("twine://oauth?code=expired_code&state=$state")

    val failure = assertIs<OAuthResult.Failure>(result)
    assertEquals(ServiceType.DROPBOX, failure.serviceType)
    assertNull(pendingStore.stored)
  }

  @Test
  fun reauthenticatingSameServicePreservesExistingRefreshTokenIfOmitted() = runTest {
    userRepository.saveUser(
      id = "1",
      name = "Dropbox User",
      email = "user@dropbox",
      avatarUrl = "",
      token = "old_access",
      refreshToken = "existing_refresh",
      serviceType = ServiceType.DROPBOX,
    )

    val pendingStore = InMemoryPendingOAuthStore()
    var signOutCalled = false
    val httpClient =
      HttpClient(
        MockEngine {
          respond(
            content = """{"access_token": "new_access"}""",
            status = HttpStatusCode.OK,
            headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
          )
        }
      ) {
        install(ContentNegotiation) { json(json) }
      }

    val manager =
      RealOAuthManager(httpClient, tokenProvider, userRepository, pendingStore) {
        signOutCalled = true
      }
    val authUrl = manager.getAuthUrl(ServiceType.DROPBOX)
    val state = Url(authUrl).parameters["state"]

    val result = manager.handleRedirect("twine://oauth?code=reauth_code&state=$state")

    assertIs<OAuthResult.Success>(result)
    assertEquals(false, signOutCalled)
    val user = userRepository.currentUser()
    assertNotNull(user)
    assertEquals("new_access", user.token)
    assertEquals("existing_refresh", user.refreshToken)
  }
}

private class InMemoryPendingOAuthStore : PendingOAuthStore {
  var stored: PendingOAuthState? = null

  override suspend fun save(state: PendingOAuthState) {
    stored = state
  }

  override suspend fun load(): PendingOAuthState? = stored

  override suspend fun clear() {
    stored = null
  }
}

private class InMemorySecureStorage : SecureStorage {
  private val map = mutableMapOf<String, String>()

  override suspend fun get(key: String): String? = map[key]

  override suspend fun put(key: String, value: String) {
    map[key] = value
  }

  override suspend fun delete(key: String) {
    map.remove(key)
  }
}
