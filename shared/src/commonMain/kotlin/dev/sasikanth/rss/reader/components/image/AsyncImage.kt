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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Dimension
import coil3.size.Size
import dev.sasikanth.rss.reader.components.shaders.eInkHalftone
import dev.sasikanth.rss.reader.components.shaders.rememberEInkHalftoneEffect
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.disableAnimation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

@Composable
internal fun AsyncImage(
  url: String,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  contentScale: ContentScale = ContentScale.Fit,
  size: Size = DefaultAsyncImageSize,
  colorFilter: ColorFilter? = null,
  alignment: Alignment = Alignment.Center,
  crossfade: Boolean = true,
  placeholderMemoryCacheKey: MemoryCache.Key? = null,
  onSuccess: (() -> Unit)? = null,
  onError: ((Throwable) -> Unit)? = null,
) {
  val context = LocalPlatformContext.current
  val shouldBlockImage = LocalBlockImage.current
  val isEInkMode = LocalEInkMode.current.enabled
  val halftoneEffect = rememberEInkHalftoneEffect()

  if (shouldBlockImage) {
    // no-op
  } else {
    val model =
      remember(context, url, size, crossfade, placeholderMemoryCacheKey, isEInkMode) {
        val memoryCacheKey = asyncImageMemoryCacheKey(url, size)
        ImageRequest.Builder(context)
          .data(url)
          .size(size)
          .diskCacheKey(url)
          .memoryCacheKey(memoryCacheKey)
          .apply {
            placeholderMemoryCacheKey?.let { placeholderMemoryCacheKey(it) }
            if (isEInkMode) disableAnimation()
          }
          .crossfade(!isEInkMode && crossfade && placeholderMemoryCacheKey == null)
          .decoderCoroutineContext(imageDecoderDispatcher)
          .build()
      }
    val onState: ((AsyncImagePainter.State) -> Unit)? =
      remember(onSuccess, onError) {
        if (onSuccess == null && onError == null) {
          null
        } else {
          { state ->
            when (state) {
              is AsyncImagePainter.State.Success -> onSuccess?.invoke()
              is AsyncImagePainter.State.Error -> onError?.invoke(state.result.throwable)
              else -> Unit
            }
          }
        }
      }
    coil3.compose.AsyncImage(
      model = model,
      contentDescription = contentDescription,
      modifier = modifier.eInkHalftone(halftoneEffect),
      contentScale = contentScale,
      colorFilter = colorFilter ?: halftoneEffect.fallbackColorFilter,
      alignment = alignment,
      onState = onState,
    )
  }
}

internal fun asyncImageMemoryCacheKey(url: String, size: Size): String =
  "$url#${size.width}x${size.height}"

internal fun resolveCachedImageMemoryKey(
  context: PlatformContext,
  candidateKeys: List<String>,
): MemoryCache.Key? {
  val memoryCache = SingletonImageLoader.get(context).memoryCache ?: return null
  return candidateKeys.distinct().firstNotNullOfOrNull { key ->
    val directKey = MemoryCache.Key(key)
    if (memoryCache[directKey] != null) {
      directKey
    } else {
      val extraKey = MemoryCache.Key(key, DisableAnimationCacheExtras)
      if (memoryCache[extraKey] != null) {
        extraKey
      } else {
        memoryCache.keys.firstOrNull { it.key == key }
      }
    }
  }
}

// Shared across all image requests so the parallelism limit is global instead of
// allocating a new limited dispatcher per request.
private val imageDecoderDispatcher = Dispatchers.IO.limitedParallelism(4)
private val DefaultAsyncImageSize = Size(Dimension.Undefined, 500)
private val DisableAnimationCacheExtras = mapOf("disable_animation" to "true")
