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

package dev.sasikanth.rss.reader.widget

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import dev.sasikanth.rss.reader.R
import dev.sasikanth.rss.reader.ReaderApplication
import dev.sasikanth.rss.reader.core.model.local.WidgetPost
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val PREVIEW_IMAGE_TIMEOUT_MS = 3_000L
private const val FEED_ICON_SIZE_PX = 48

internal data class WidgetPreviewData(val posts: List<WidgetPost>, val bitmaps: Map<String, Bitmap>)

internal suspend fun Context.loadWidgetBitmap(
  url: String?,
  sizePx: Int,
  timeoutMs: Long? = null,
): Bitmap? {
  if (url.isNullOrBlank()) return null

  val imageLoader = (applicationContext as ReaderApplication).appComponent.imageLoader
  val request =
    ImageRequest.Builder(this)
      .size(sizePx)
      .data(url)
      .memoryCachePolicy(CachePolicy.ENABLED)
      .diskCachePolicy(CachePolicy.ENABLED)
      .build()

  val block: suspend () -> Bitmap? = {
    try {
      when (val result = imageLoader.execute(request)) {
        is ErrorResult -> null
        is SuccessResult -> result.image.toBitmap().toSoftwareBitmapIfNeeded()
      }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      null
    }
  }

  return withContext(Dispatchers.IO) {
    if (timeoutMs != null) {
      withTimeoutOrNull(timeoutMs) { block() }
    } else {
      block()
    }
  }
}

internal suspend fun loadWidgetPreviewData(
  context: Context,
  maxPosts: Int,
  visiblePostCount: Int,
  postImageSizePx: Int,
): WidgetPreviewData {
  val widgetDataRepository =
    (context.applicationContext as ReaderApplication).appComponent.widgetDataRepository
  val unreadPosts = widgetDataRepository.unreadPostsBlocking(maxPosts)

  if (unreadPosts.isEmpty()) {
    val placeholderWidth = postImageSizePx.coerceAtLeast(1)
    val placeholderHeight = (placeholderWidth * 0.64f).toInt().coerceAtLeast(1)
    val placeholderBitmap =
      Bitmap.createBitmap(placeholderWidth, placeholderHeight, Bitmap.Config.RGB_565).apply {
        eraseColor(context.getColor(R.color.widget_preview_media_placeholder))
      }
    return WidgetPreviewData(
      posts = WidgetMockData.posts().take(maxPosts),
      bitmaps = mapOf(WidgetMockData.MOCK_COVER_IMAGE_KEY to placeholderBitmap),
    )
  }

  val visiblePosts = unreadPosts.take(visiblePostCount)
  val uniqueRequests = buildMap {
    visiblePosts.forEach { post ->
      post.image?.takeIf { it.isNotBlank() }?.let { put(it, postImageSizePx) }
      post.feedIcon?.takeIf { it.isNotBlank() }?.let { putIfAbsent(it, FEED_ICON_SIZE_PX) }
    }
  }

  val bitmaps = coroutineScope {
    uniqueRequests
      .map { (url, sizePx) ->
        async {
          context
            .loadWidgetBitmap(url = url, sizePx = sizePx, timeoutMs = PREVIEW_IMAGE_TIMEOUT_MS)
            ?.let { bitmap -> url to bitmap }
        }
      }
      .awaitAll()
      .filterNotNull()
      .toMap()
  }

  val normalizedPosts =
    unreadPosts.mapIndexed { index, post ->
      if (index < visiblePostCount && !post.image.isNullOrBlank() && bitmaps[post.image] == null) {
        post.copy(image = null)
      } else {
        post
      }
    }

  return WidgetPreviewData(posts = normalizedPosts, bitmaps = bitmaps)
}

internal fun Instant.formatWidgetRelativeTime(context: Context): String {
  val now = Clock.System.now()
  val duration = now - this
  val seconds = duration.inWholeSeconds
  val days = duration.inWholeDays

  return when {
    seconds < 60 -> context.getString(R.string.unit_seconds)
    seconds < 3600 -> context.getString(R.string.unit_minutes, duration.inWholeMinutes.toInt())
    seconds < 86400 -> context.getString(R.string.unit_hours, duration.inWholeHours.toInt())
    days < 7 -> context.getString(R.string.unit_days, days.toInt())
    else -> ""
  }
}

private fun Bitmap.toSoftwareBitmapIfNeeded(): Bitmap {
  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && config == Bitmap.Config.HARDWARE) {
    return copy(Bitmap.Config.ARGB_8888, false)
  }
  return this
}
