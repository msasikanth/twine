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

import androidx.collection.lruCache
import coil3.network.HttpException

internal object FailedImageUrlCache {

  private const val MAX_ENTRIES = 512
  private val TRANSIENT_CLIENT_STATUS_CODES = setOf(408, 429)

  private val cache = lruCache<String, Unit>(maxSize = MAX_ENTRIES)

  fun hasFailed(url: String): Boolean = cache[url] != null

  fun markFailed(url: String, throwable: Throwable) {
    if (isPermanentImageFailure(throwable)) {
      cache.put(url, Unit)
    }
  }

  fun clearFailed(url: String) {
    cache.remove(url)
  }

  fun clear() {
    cache.evictAll()
  }

  internal fun isPermanentImageFailure(throwable: Throwable): Boolean {
    val httpException = throwable as? HttpException ?: return false
    val code = httpException.response.code
    return code in 400..499 && code !in TRANSIENT_CLIENT_STATUS_CODES
  }
}
