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

package dev.sasikanth.rss.reader.core.network

import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.core.network.plugins.UrlBasicAuthPlugin
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.HttpClientEngineFactory
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpTimeoutConfig
import io.ktor.client.plugins.UserAgent

class AudioDownloadHttpClient(val httpClient: HttpClient)

fun <T : HttpClientEngineConfig> audioDownloadHttpClient(
  appInfo: AppInfo,
  engine: HttpClientEngineFactory<T>,
  config: T.() -> Unit,
): HttpClient {
  return HttpClient(engine) {
    followRedirects = true

    engine { config() }

    install(HttpTimeout) {
      requestTimeoutMillis = HttpTimeoutConfig.INFINITE_TIMEOUT_MS
      connectTimeoutMillis = 30_000
      socketTimeoutMillis = 60_000
    }

    install(UserAgent) { agent = "Twine/${appInfo.versionName}" }

    install(UrlBasicAuthPlugin)
  }
}
