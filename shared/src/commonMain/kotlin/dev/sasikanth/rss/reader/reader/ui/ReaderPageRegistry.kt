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

package dev.sasikanth.rss.reader.reader.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import dev.sasikanth.rss.reader.reader.page.ui.ReaderPageAnnotationsContext
import dev.sasikanth.rss.reader.reader.page.ui.ReaderPageFindContext
import dev.sasikanth.rss.reader.reader.page.ui.ReaderPageHostCallbacks

@Composable
internal fun rememberReaderPageRegistry(): ReaderPageRegistry = remember { ReaderPageRegistry() }

@Stable
internal class ReaderPageRegistry {
  private val podcastHeroVisibility = mutableStateMapOf<String, Boolean>()
  private val _backdropVisibilityProviders = mutableStateMapOf<String, () -> Float>()
  private val scrollStates = mutableStateMapOf<String, LazyListState>()
  private val _enrichedArtworkUrls = mutableStateMapOf<String, String>()
  private val findContexts = mutableStateMapOf<String, ReaderPageFindContext>()
  private val annotationsContexts = mutableStateMapOf<String, ReaderPageAnnotationsContext>()

  val backdropVisibilityProviders: Map<String, () -> Float>
    get() = _backdropVisibilityProviders

  val enrichedArtworkUrls: Map<String, String>
    get() = _enrichedArtworkUrls

  fun isPodcastHeroVisible(postId: String): Boolean = podcastHeroVisibility[postId] ?: true

  fun scrollStateFor(postId: String): LazyListState? = scrollStates[postId]

  fun enrichedArtworkUrlFor(postId: String): String? = _enrichedArtworkUrls[postId]

  fun findContextFor(postId: String): ReaderPageFindContext? = findContexts[postId]

  fun annotationsContextFor(postId: String): ReaderPageAnnotationsContext? =
    annotationsContexts[postId]

  fun createHostCallbacks(postId: String): ReaderPageHostCallbacks =
    ReaderPageHostCallbacks(
      onHeroVisibilityChange = { visible -> podcastHeroVisibility[postId] = visible },
      onBackdropVisibilityProviderChange = { provider ->
        if (provider != null) {
          _backdropVisibilityProviders[postId] = provider
        } else {
          _backdropVisibilityProviders.remove(postId)
        }
      },
      onScrollStateChange = { listState ->
        if (listState != null) {
          scrollStates[postId] = listState
        } else {
          scrollStates.remove(postId)
        }
      },
      onResolvedCoverArtUrlChange = { url ->
        if (!url.isNullOrBlank()) {
          _enrichedArtworkUrls[postId] = url
        } else {
          _enrichedArtworkUrls.remove(postId)
        }
      },
      onFindContextUpdate = { context -> findContexts[context.postId] = context },
      onAnnotationsContextUpdate = { context -> annotationsContexts[context.postId] = context },
    )

  fun clear(postId: String) {
    podcastHeroVisibility.remove(postId)
    _backdropVisibilityProviders.remove(postId)
    scrollStates.remove(postId)
    _enrichedArtworkUrls.remove(postId)
    findContexts.remove(postId)
    annotationsContexts.remove(postId)
  }
}
