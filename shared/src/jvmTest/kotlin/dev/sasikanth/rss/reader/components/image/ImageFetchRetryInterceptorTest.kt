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

import coil3.PlatformContext
import coil3.intercept.Interceptor
import coil3.network.HttpException
import coil3.network.NetworkHeaders
import coil3.network.NetworkResponse
import coil3.network.httpHeaders
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.ImageResult
import coil3.size.Size
import io.ktor.http.HttpHeaders
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class ImageFetchRetryInterceptorTest {

  @Test
  fun retriesWithBrowserUserAgentAndRefererOn403() = runTest {
    val interceptor = ImageFetchRetryInterceptor()
    val requests = mutableListOf<ImageRequest>()
    val initialRequest =
      ImageRequest.Builder(PlatformContext.INSTANCE)
        .data("https://cdn.example.com/uploads/hero.webp")
        .build()

    val chain =
      FakeChain(request = initialRequest) { req ->
        requests += req
        if (requests.size == 1) {
          ErrorResult(
            image = null,
            request = req,
            throwable = HttpException(NetworkResponse(code = 403)),
          )
        } else {
          ErrorResult(image = null, request = req, throwable = IllegalStateException("retried"))
        }
      }

    interceptor.intercept(chain)

    assertEquals(2, requests.size)
    val retryHeaders = requests[1].httpHeaders
    assertEquals(IMAGE_BROWSER_USER_AGENT, retryHeaders[HttpHeaders.UserAgent])
    assertEquals(IMAGE_ACCEPT_HEADER, retryHeaders[HttpHeaders.Accept])
    assertEquals("https://cdn.example.com/", retryHeaders[HttpHeaders.Referrer])
  }

  @Test
  fun skipsRetryWhenCloudflareChallengeIsPresent() = runTest {
    val interceptor = ImageFetchRetryInterceptor()
    val requests = mutableListOf<ImageRequest>()
    val initialRequest =
      ImageRequest.Builder(PlatformContext.INSTANCE)
        .data("https://images.pushsquare.com/c2cdfd0f7336b/large.jpg")
        .build()

    val chain =
      FakeChain(request = initialRequest) { req ->
        requests += req
        ErrorResult(
          image = null,
          request = req,
          throwable =
            HttpException(
              NetworkResponse(
                code = 403,
                headers = NetworkHeaders.Builder().set("cf-mitigated", "challenge").build(),
              )
            ),
        )
      }

    interceptor.intercept(chain)

    assertEquals(1, requests.size)
  }

  @Test
  fun skipsRetryOn404And500() = runTest {
    val interceptor = ImageFetchRetryInterceptor()
    for (statusCode in listOf(401, 404, 500)) {
      val requests = mutableListOf<ImageRequest>()
      val initialRequest =
        ImageRequest.Builder(PlatformContext.INSTANCE).data("https://example.com/image.jpg").build()

      val chain =
        FakeChain(request = initialRequest) { req ->
          requests += req
          ErrorResult(
            image = null,
            request = req,
            throwable = HttpException(NetworkResponse(code = statusCode)),
          )
        }

      interceptor.intercept(chain)

      assertEquals(1, requests.size, "Expected no retry for status $statusCode")
    }
  }

  @Test
  fun preservesExistingRefererOnRetry() = runTest {
    val interceptor = ImageFetchRetryInterceptor()
    val requests = mutableListOf<ImageRequest>()
    val initialRequest =
      ImageRequest.Builder(PlatformContext.INSTANCE)
        .data("https://cdn.example.com/image.jpg")
        .httpHeaders(
          NetworkHeaders.Builder().set(HttpHeaders.Referrer, "https://www.example.com/").build()
        )
        .build()

    val chain =
      FakeChain(request = initialRequest) { req ->
        requests += req
        ErrorResult(
          image = null,
          request = req,
          throwable = HttpException(NetworkResponse(code = 403)),
        )
      }

    interceptor.intercept(chain)

    assertEquals(2, requests.size)
    assertEquals("https://www.example.com/", requests[1].httpHeaders[HttpHeaders.Referrer])
  }

  @Test
  fun extractsOriginRefererCorrectly() {
    assertEquals(
      "https://www.technopat.net/",
      ImageFetchRetryInterceptor.extractRefererOrigin(
        "https://www.technopat.net/wp-content/uploads/2026/12/1-16.webp"
      ),
    )
    assertEquals(
      "http://192.168.1.5:8080/",
      ImageFetchRetryInterceptor.extractRefererOrigin("http://192.168.1.5:8080/media/thumb.png"),
    )
    assertNull(ImageFetchRetryInterceptor.extractRefererOrigin("file:///tmp/image.png"))
    assertNull(ImageFetchRetryInterceptor.extractRefererOrigin("data:image/png;base64,abc"))
  }

  @Test
  fun shouldRetryMatches403And406WithoutChallenge() {
    assertTrue(
      ImageFetchRetryInterceptor.shouldRetryWithBrowserHeaders(
        HttpException(NetworkResponse(code = 403))
      )
    )
    assertTrue(
      ImageFetchRetryInterceptor.shouldRetryWithBrowserHeaders(
        HttpException(NetworkResponse(code = 406))
      )
    )
    assertFalse(
      ImageFetchRetryInterceptor.shouldRetryWithBrowserHeaders(
        HttpException(
          NetworkResponse(
            code = 403,
            headers = NetworkHeaders.Builder().set("cf-mitigated", "challenge").build(),
          )
        )
      )
    )
  }

  private class FakeChain(
    override val request: ImageRequest,
    override val size: Size = Size.ORIGINAL,
    private val handler: suspend (ImageRequest) -> ImageResult,
  ) : Interceptor.Chain {

    override fun withRequest(request: ImageRequest): Interceptor.Chain {
      return FakeChain(request = request, size = size, handler = handler)
    }

    override fun withSize(size: Size): Interceptor.Chain {
      return FakeChain(request = request, size = size, handler = handler)
    }

    override suspend fun proceed(): ImageResult = handler(request)
  }
}
