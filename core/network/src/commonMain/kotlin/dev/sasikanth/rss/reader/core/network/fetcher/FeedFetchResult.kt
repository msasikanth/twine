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
import dev.sasikanth.rss.reader.exceptions.XmlParsingError
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.http.HttpStatusCode
import kotlinx.io.IOException
import kotlinx.serialization.SerializationException

sealed interface FeedFetchResult {

  data class Success(
    val feedPayload: FeedPayload,
    val etag: String? = null,
    val lastModified: String? = null,
    val isPermanentRedirect: Boolean = false,
  ) : FeedFetchResult

  data class NotModified(val etag: String? = null, val lastModified: String? = null) :
    FeedFetchResult

  data class HttpStatusError(val statusCode: HttpStatusCode, val retryAfterSeconds: Long? = null) :
    FeedFetchResult

  data class Error(val exception: Exception) : FeedFetchResult

  data object TooManyRedirects : FeedFetchResult

  fun classifyError(): Pair<FeedFetchErrorType, String?>? {
    return when (this) {
      is Success,
      is NotModified -> null
      is TooManyRedirects -> FeedFetchErrorType.TOO_MANY_REDIRECTS to null
      is HttpStatusError -> {
        val errorType =
          when (statusCode.value) {
            HttpStatusCode.BadRequest.value,
            HttpStatusCode.Unauthorized.value,
            HttpStatusCode.PaymentRequired.value,
            HttpStatusCode.Forbidden.value -> FeedFetchErrorType.HTTP_UNAUTHORIZED
            HttpStatusCode.NotFound.value,
            HttpStatusCode.Gone.value -> FeedFetchErrorType.HTTP_NOT_FOUND
            HttpStatusCode.TooManyRequests.value -> FeedFetchErrorType.HTTP_RATE_LIMITED
            in 500..599 -> FeedFetchErrorType.HTTP_SERVER_ERROR
            else -> FeedFetchErrorType.HTTP_OTHER
          }
        val detail =
          if (statusCode.description.isNotBlank()) {
            "HTTP ${statusCode.value} ${statusCode.description}"
          } else {
            "HTTP ${statusCode.value}"
          }
        errorType to detail
      }
      is Error -> classifyException(exception)
    }
  }
}

private fun classifyException(exception: Exception): Pair<FeedFetchErrorType, String?> {
  val message = exception.message?.trim()?.takeIf { it.isNotBlank() }
  val className = exception::class.simpleName.orEmpty()

  val errorType =
    when {
      exception is UnsupportedOperationException -> FeedFetchErrorType.UNSUPPORTED_FORMAT
      exception is XmlParsingError || exception is SerializationException ->
        FeedFetchErrorType.PARSE_ERROR
      exception is ConnectTimeoutException ||
        exception is SocketTimeoutException ||
        exception is HttpRequestTimeoutException ||
        className.contains("Timeout", ignoreCase = true) -> FeedFetchErrorType.TIMEOUT
      exception is IOException ||
        className.contains("Socket", ignoreCase = true) ||
        className.contains("Connect", ignoreCase = true) ||
        className.contains("Host", ignoreCase = true) ||
        className.contains("Address", ignoreCase = true) ||
        className.contains("Network", ignoreCase = true) ||
        className.contains("DarwinHttpRequest", ignoreCase = true) ||
        className.contains("SSL", ignoreCase = true) ||
        className.contains("Tls", ignoreCase = true) -> FeedFetchErrorType.NETWORK
      else -> FeedFetchErrorType.UNKNOWN
    }

  return errorType to (message ?: className.takeIf { it.isNotBlank() })
}
