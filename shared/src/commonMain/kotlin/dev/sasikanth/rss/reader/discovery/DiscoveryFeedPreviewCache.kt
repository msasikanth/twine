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

package dev.sasikanth.rss.reader.discovery

import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.model.remote.PostPayload
import kotlinx.coroutines.flow.asFlow

internal data class CachedDiscoveryFeed(
  val feedPayload: FeedPayload,
  val posts: List<PostPayload>,
) {
  fun toReplayableFeedPayload(): FeedPayload = feedPayload.copy(posts = posts.asFlow())
}

internal class DiscoveryFeedPreviewCache(private val maxEntries: Int = 20) {
  private val entries = LinkedHashMap<String, CachedDiscoveryFeed>()
  private val linkAliases = mutableMapOf<String, String>()

  fun get(link: String): CachedDiscoveryFeed? {
    val normalized = normalizeFeedLink(link)
    val canonicalKey = linkAliases[normalized] ?: normalized
    val entry = entries.remove(canonicalKey) ?: return null
    entries[canonicalKey] = entry
    return entry
  }

  fun put(requestedLink: String, cached: CachedDiscoveryFeed) {
    val canonicalKey = normalizeFeedLink(requestedLink)
    val resolvedKey = normalizeFeedLink(cached.feedPayload.link)

    entries.remove(canonicalKey)
    entries[canonicalKey] = cached

    if (resolvedKey.isNotBlank() && resolvedKey != canonicalKey) {
      linkAliases[resolvedKey] = canonicalKey
    }

    while (entries.size > maxEntries) {
      val eldestKey = entries.entries.firstOrNull()?.key ?: break
      entries.remove(eldestKey)
      removeAliasesFor(eldestKey)
    }
  }

  fun remove(link: String) {
    val normalized = normalizeFeedLink(link)
    val canonicalKey = linkAliases[normalized] ?: normalized
    entries.remove(canonicalKey)
    removeAliasesFor(canonicalKey)
  }

  fun clear() {
    entries.clear()
    linkAliases.clear()
  }

  private fun removeAliasesFor(canonicalKey: String) {
    val iterator = linkAliases.entries.iterator()
    while (iterator.hasNext()) {
      val entry = iterator.next()
      if (entry.value == canonicalKey || entry.key == canonicalKey) {
        iterator.remove()
      }
    }
  }
}
