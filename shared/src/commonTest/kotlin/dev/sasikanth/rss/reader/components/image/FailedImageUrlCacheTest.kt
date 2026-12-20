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

import coil3.network.HttpException
import coil3.network.NetworkResponse
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FailedImageUrlCacheTest {

  @BeforeTest
  fun setUp() {
    FailedImageUrlCache.clear()
  }

  @AfterTest
  fun tearDown() {
    FailedImageUrlCache.clear()
  }

  @Test
  fun cachesPermanentClientHttpFailures() {
    val url403 = "https://images.pushsquare.com/a/large.jpg"
    val url404 = "https://example.com/missing.jpg"

    FailedImageUrlCache.markFailed(url403, HttpException(NetworkResponse(code = 403)))
    FailedImageUrlCache.markFailed(url404, HttpException(NetworkResponse(code = 404)))

    assertTrue(FailedImageUrlCache.hasFailed(url403))
    assertTrue(FailedImageUrlCache.hasFailed(url404))
  }

  @Test
  fun ignoresTransientAndNonHttpFailures() {
    val urlTimeout = "https://example.com/timeout.jpg"
    val urlRateLimited = "https://example.com/ratelimited.jpg"
    val urlServerError = "https://example.com/server.jpg"
    val urlOffline = "https://example.com/offline.jpg"

    FailedImageUrlCache.markFailed(urlTimeout, HttpException(NetworkResponse(code = 408)))
    FailedImageUrlCache.markFailed(urlRateLimited, HttpException(NetworkResponse(code = 429)))
    FailedImageUrlCache.markFailed(urlServerError, HttpException(NetworkResponse(code = 503)))
    FailedImageUrlCache.markFailed(urlOffline, RuntimeException("Network unavailable"))

    assertFalse(FailedImageUrlCache.hasFailed(urlTimeout))
    assertFalse(FailedImageUrlCache.hasFailed(urlRateLimited))
    assertFalse(FailedImageUrlCache.hasFailed(urlServerError))
    assertFalse(FailedImageUrlCache.hasFailed(urlOffline))
  }

  @Test
  fun clearFailedRemovesOnlyMatchingUrl() {
    val first = "https://example.com/first.jpg"
    val second = "https://example.com/second.jpg"

    FailedImageUrlCache.markFailed(first, HttpException(NetworkResponse(code = 403)))
    FailedImageUrlCache.markFailed(second, HttpException(NetworkResponse(code = 403)))

    FailedImageUrlCache.clearFailed(first)

    assertFalse(FailedImageUrlCache.hasFailed(first))
    assertTrue(FailedImageUrlCache.hasFailed(second))
  }
}
