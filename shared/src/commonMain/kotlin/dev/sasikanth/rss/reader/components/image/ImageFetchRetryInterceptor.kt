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

package dev.sasikanth.rss.reader.components.image

import coil3.Uri
import coil3.intercept.Interceptor
import coil3.network.HttpException
import coil3.network.httpHeaders
import coil3.request.ErrorResult
import coil3.request.ImageResult
import io.ktor.http.HttpHeaders
import io.ktor.http.Url

internal class ImageFetchRetryInterceptor : Interceptor {

  override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
    val result = chain.proceed()
    if (result !is ErrorResult) return result

    val httpException = result.throwable as? HttpException ?: return result
    if (!shouldRetryWithBrowserHeaders(httpException)) return result

    val urlString =
      when (val data = chain.request.data) {
        is String -> data
        is Uri -> data.toString()
        else -> return result
      }
    val refererOrigin = extractRefererOrigin(urlString) ?: return result

    val existingHeaders = chain.request.httpHeaders
    val retryHeaders =
      existingHeaders
        .newBuilder()
        .set(HttpHeaders.UserAgent, IMAGE_BROWSER_USER_AGENT)
        .set(HttpHeaders.Accept, IMAGE_ACCEPT_HEADER)
        .apply {
          if (existingHeaders[HttpHeaders.Referrer] == null) {
            set(HttpHeaders.Referrer, refererOrigin)
          }
        }
        .build()

    val retryRequest = chain.request.newBuilder().httpHeaders(retryHeaders).build()
    return chain.withRequest(retryRequest).proceed()
  }

  companion object {
    private val RETRYABLE_STATUS_CODES = setOf(403, 406)

    internal fun shouldRetryWithBrowserHeaders(exception: HttpException): Boolean {
      val response = exception.response
      if (response.code !in RETRYABLE_STATUS_CODES) return false
      if (response.headers["cf-mitigated"]?.equals("challenge", ignoreCase = true) == true) {
        return false
      }
      return true
    }

    internal fun extractRefererOrigin(urlString: String): String? {
      val parsed = runCatching { Url(urlString) }.getOrNull() ?: return null
      val scheme = parsed.protocol.name.lowercase()
      if (scheme != "http" && scheme != "https") return null
      if (parsed.host.isBlank()) return null

      val authority =
        if (parsed.specifiedPort == 0 || parsed.specifiedPort == parsed.protocol.defaultPort) {
          parsed.host
        } else {
          "${parsed.host}:${parsed.specifiedPort}"
        }
      return "$scheme://$authority/"
    }
  }
}
