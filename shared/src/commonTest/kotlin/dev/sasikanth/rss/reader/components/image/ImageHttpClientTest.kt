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
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest

class ImageHttpClientTest {

  @Test
  fun addsDefaultUserAgentAndAcceptHeaders() = runTest {
    var capturedUserAgent: List<String>? = null
    var capturedAccept: List<String>? = null

    val client =
      HttpClient(
        MockEngine { request ->
          capturedUserAgent = request.headers.getAll(HttpHeaders.UserAgent)
          capturedAccept = request.headers.getAll(HttpHeaders.Accept)
          respond(content = ByteArray(0), status = HttpStatusCode.OK)
        }
      ) {
        configureImageHttpClient(userAgent = "Twine/3.14.0")
      }

    client.get("https://www.technopat.net/wp-content/uploads/image.webp")
    client.close()

    assertEquals(listOf("Twine/3.14.0"), capturedUserAgent)
    assertEquals(listOf(IMAGE_ACCEPT_HEADER), capturedAccept)
  }

  @Test
  fun preservesExplicitPerRequestUserAgentAndAcceptHeaders() = runTest {
    var capturedUserAgent: List<String>? = null
    var capturedAccept: List<String>? = null

    val client =
      HttpClient(
        MockEngine { request ->
          capturedUserAgent = request.headers.getAll(HttpHeaders.UserAgent)
          capturedAccept = request.headers.getAll(HttpHeaders.Accept)
          respond(content = ByteArray(0), status = HttpStatusCode.OK)
        }
      ) {
        configureImageHttpClient(userAgent = "Twine/3.14.0")
      }

    client.get("https://example.com/image.jpg") {
      header(HttpHeaders.UserAgent, IMAGE_BROWSER_USER_AGENT)
      header(HttpHeaders.Accept, "image/webp")
    }
    client.close()

    assertEquals(listOf(IMAGE_BROWSER_USER_AGENT), capturedUserAgent)
    assertEquals(listOf("image/webp"), capturedAccept)
  }

  @Test
  fun followsRedirects() = runTest {
    val visitedUrls = mutableListOf<String>()

    val client =
      HttpClient(
        MockEngine { request ->
          visitedUrls += request.url.toString()
          if (request.url.toString().endsWith("/old.jpg")) {
            respond(
              content = ByteArray(0),
              status = HttpStatusCode.Found,
              headers = headersOf(HttpHeaders.Location, "https://cdn.example.com/new.jpg"),
            )
          } else {
            respond(content = ByteArray(0), status = HttpStatusCode.OK)
          }
        }
      ) {
        configureImageHttpClient(userAgent = "Twine/3.14.0")
      }

    val response = client.get("https://example.com/old.jpg")
    client.close()

    assertEquals(HttpStatusCode.OK, response.status)
    assertEquals(
      listOf("https://example.com/old.jpg", "https://cdn.example.com/new.jpg"),
      visitedUrls,
    )
  }
}
