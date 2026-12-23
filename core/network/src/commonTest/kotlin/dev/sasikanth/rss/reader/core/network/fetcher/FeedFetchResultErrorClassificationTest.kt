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

package dev.sasikanth.rss.reader.core.network.fetcher

import dev.sasikanth.rss.reader.core.model.local.FeedFetchErrorType
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.network.localnetwork.LocalNetworkPermissionRequiredException
import dev.sasikanth.rss.reader.exceptions.XmlParsingError
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.http.HttpStatusCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.io.IOException

class FeedFetchResultErrorClassificationTest {

  @Test
  fun successReturnsNullError() {
    val payload =
      FeedPayload(
        name = "Example",
        icon = "",
        description = "",
        homepageLink = "https://example.com",
        link = "https://example.com/feed.xml",
        posts = emptyFlow(),
      )
    assertNull(FeedFetchResult.Success(payload).classifyError())
    assertNull(FeedFetchResult.NotModified().classifyError())
  }

  @Test
  fun httpStatusCodesMapToStructuredErrorTypes() {
    assertEquals(
      FeedFetchErrorType.HTTP_UNAUTHORIZED to "HTTP 401 Unauthorized",
      FeedFetchResult.HttpStatusError(HttpStatusCode.Unauthorized).classifyError(),
    )
    assertEquals(
      FeedFetchErrorType.HTTP_UNAUTHORIZED to "HTTP 403 Forbidden",
      FeedFetchResult.HttpStatusError(HttpStatusCode.Forbidden).classifyError(),
    )
    assertEquals(
      FeedFetchErrorType.HTTP_NOT_FOUND to "HTTP 404 Not Found",
      FeedFetchResult.HttpStatusError(HttpStatusCode.NotFound).classifyError(),
    )
    assertEquals(
      FeedFetchErrorType.HTTP_NOT_FOUND to "HTTP 410 Gone",
      FeedFetchResult.HttpStatusError(HttpStatusCode.Gone).classifyError(),
    )
    assertEquals(
      FeedFetchErrorType.HTTP_RATE_LIMITED to "HTTP 429 Too Many Requests",
      FeedFetchResult.HttpStatusError(HttpStatusCode.TooManyRequests).classifyError(),
    )
    assertEquals(
      FeedFetchErrorType.HTTP_SERVER_ERROR to "HTTP 503 Service Unavailable",
      FeedFetchResult.HttpStatusError(HttpStatusCode.ServiceUnavailable).classifyError(),
    )
    assertEquals(
      FeedFetchErrorType.HTTP_OTHER to "HTTP 405 Method Not Allowed",
      FeedFetchResult.HttpStatusError(HttpStatusCode.MethodNotAllowed).classifyError(),
    )
  }

  @Test
  fun exceptionsAndRedirectsMapToStructuredErrorTypes() {
    assertEquals(
      FeedFetchErrorType.TOO_MANY_REDIRECTS,
      FeedFetchResult.TooManyRedirects.classifyError()?.first,
    )
    assertEquals(
      FeedFetchErrorType.UNSUPPORTED_FORMAT,
      FeedFetchResult.Error(UnsupportedOperationException("text/html")).classifyError()?.first,
    )
    assertEquals(
      FeedFetchErrorType.PARSE_ERROR,
      FeedFetchResult.Error(XmlParsingError("malformed tag")).classifyError()?.first,
    )
    assertEquals(
      FeedFetchErrorType.TIMEOUT,
      FeedFetchResult.Error(SocketTimeoutException("read timeout")).classifyError()?.first,
    )
    assertEquals(
      FeedFetchErrorType.TIMEOUT,
      FeedFetchResult.Error(ConnectTimeoutException("connect timeout")).classifyError()?.first,
    )
    assertEquals(
      FeedFetchErrorType.NETWORK,
      FeedFetchResult.Error(IOException("dns lookup failed")).classifyError()?.first,
    )
    assertEquals(
      FeedFetchErrorType.NETWORK,
      FeedFetchResult.Error(LocalNetworkPermissionRequiredException("192.168.1.50"))
        .classifyError()
        ?.first,
    )
    assertEquals(
      FeedFetchErrorType.UNKNOWN,
      FeedFetchResult.Error(IllegalStateException("unexpected")).classifyError()?.first,
    )
  }
}
