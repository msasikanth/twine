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

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.http.HttpHeaders

internal const val IMAGE_ACCEPT_HEADER =
  "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8"

internal const val IMAGE_BROWSER_USER_AGENT =
  "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
    "Chrome/140.0.0.0 Safari/537.36"

private class ImageDefaultHeadersConfig {
  var userAgent: String = "Twine"
}

private val ImageDefaultHeadersPlugin =
  createClientPlugin("ImageDefaultHeaders", ::ImageDefaultHeadersConfig) {
    val defaultUserAgent = pluginConfig.userAgent

    onRequest { request, _ ->
      if (!request.headers.contains(HttpHeaders.UserAgent)) {
        request.headers.append(HttpHeaders.UserAgent, defaultUserAgent)
      }
      if (!request.headers.contains(HttpHeaders.Accept)) {
        request.headers.append(HttpHeaders.Accept, IMAGE_ACCEPT_HEADER)
      }
    }
  }

internal fun HttpClientConfig<*>.configureImageHttpClient(userAgent: String) {
  followRedirects = true

  install(HttpTimeout) {
    connectTimeoutMillis = 15_000
    requestTimeoutMillis = 30_000
    socketTimeoutMillis = 30_000
  }

  install(ImageDefaultHeadersPlugin) { this.userAgent = userAgent }
}

internal fun imageHttpClient(userAgent: String): HttpClient {
  return HttpClient { configureImageHttpClient(userAgent) }
}
