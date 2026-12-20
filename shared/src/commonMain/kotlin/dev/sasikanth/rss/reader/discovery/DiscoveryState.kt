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

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.input.TextFieldValue
import dev.sasikanth.rss.reader.core.model.DiscoveryCollection
import dev.sasikanth.rss.reader.core.model.DiscoveryFeed
import dev.sasikanth.rss.reader.core.model.DiscoveryGroup
import dev.sasikanth.rss.reader.utils.Constants
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList

private const val MIN_ONBOARDING_FEEDS = 3
private const val MIN_COLLECTION_FEEDS = 2

@Immutable
data class ResolvedDiscoveryCollection(
  val id: String,
  val name: String,
  val description: String,
  val feeds: ImmutableList<DiscoveryFeed>,
)

internal fun resolveDiscoveryCollections(
  collections: List<DiscoveryCollection>,
  groups: List<DiscoveryGroup>,
): ImmutableList<ResolvedDiscoveryCollection> {
  if (collections.isEmpty() || groups.isEmpty()) return persistentListOf()

  val feedsByLink = buildMap {
    groups.forEach { group ->
      group.feeds.forEach { feed ->
        val key = normalizeFeedLink(feed.link).lowercase()
        if (!containsKey(key)) {
          put(key, feed)
        }
      }
    }
  }

  return collections
    .mapNotNull { collection ->
      val seenKeys = HashSet<String>()
      val resolvedFeeds =
        collection.feedLinks
          .mapNotNull { rawLink ->
            val key = normalizeFeedLink(rawLink).lowercase()
            if (!seenKeys.add(key)) return@mapNotNull null
            feedsByLink[key]
          }
          .toImmutableList()

      if (resolvedFeeds.size < MIN_COLLECTION_FEEDS) {
        null
      } else {
        ResolvedDiscoveryCollection(
          id = collection.id,
          name = collection.name,
          description = collection.description,
          feeds = resolvedFeeds,
        )
      }
    }
    .toImmutableList()
}

@Immutable
data class DiscoveryState(
  val groups: ImmutableList<DiscoveryGroup>,
  val collections: ImmutableList<ResolvedDiscoveryCollection> = persistentListOf(),
  val selectedCategory: String?,
  val searchQuery: TextFieldValue,
  val isLoading: Boolean,
  val isRefreshing: Boolean,
  val addedFeedIdByLink: ImmutableMap<String, String>,
  val resolvedLinkAliases: ImmutableMap<String, String>,
  val addedFeedCount: Int,
  val inProgressFeedLinks: ImmutableSet<String>,
  val recentlyAddedFeedLinks: ImmutableSet<String>,
  val selectedFeed: DiscoveryFeed?,
  val selectedFeedCategory: String?,
  val previewState: DiscoveryFeedPreviewState?,
  val selectedCollection: ResolvedDiscoveryCollection? = null,
  val isAddingCollection: Boolean = false,
  val collectionAddProgress: Pair<Int, Int>? = null,
  val feedPendingRemoval: DiscoveryFeed?,
  val isSubscribed: Boolean,
  val isLookingUpCustomFeed: Boolean,
) {
  companion object {
    val DEFAULT =
      DiscoveryState(
        groups = persistentListOf(),
        collections = persistentListOf(),
        selectedCategory = null,
        searchQuery = TextFieldValue(),
        isLoading = false,
        isRefreshing = false,
        addedFeedIdByLink = persistentMapOf(),
        resolvedLinkAliases = persistentMapOf(),
        addedFeedCount = 0,
        inProgressFeedLinks = persistentSetOf(),
        recentlyAddedFeedLinks = persistentSetOf(),
        selectedFeed = null,
        selectedFeedCategory = null,
        previewState = null,
        selectedCollection = null,
        isAddingCollection = false,
        collectionAddProgress = null,
        feedPendingRemoval = null,
        isSubscribed = false,
        isLookingUpCustomFeed = false,
      )
  }

  val canFinishOnboarding: Boolean
    get() = addedFeedCount >= MIN_ONBOARDING_FEEDS

  val remainingOnboardingFeeds: Int
    get() = (MIN_ONBOARDING_FEEDS - addedFeedCount).coerceAtLeast(0)

  val remainingFreeFeeds: Int
    get() =
      if (isSubscribed) Int.MAX_VALUE
      else (Constants.MAX_FREE_FEEDS - addedFeedCount).coerceAtLeast(0)

  val isFreeLimitReached: Boolean
    get() = !isSubscribed && addedFeedCount >= Constants.MAX_FREE_FEEDS

  val showCollectionsShelf: Boolean
    get() = collections.isNotEmpty() && selectedCategory == null && searchQuery.text.isBlank()

  val categories: List<String>
    get() = groups.map { it.name }

  fun addedFeedIdFor(link: String): String? {
    val normalized = normalizeFeedLink(link)
    return addedFeedIdByLink[normalized]
      ?: resolvedLinkAliases[normalized]?.let { addedFeedIdByLink[it] }
  }

  fun isFeedAdded(feed: DiscoveryFeed): Boolean = addedFeedIdFor(feed.link) != null

  fun isFeedInProgress(feed: DiscoveryFeed): Boolean =
    inProgressFeedLinks.contains(normalizeFeedLink(feed.link))

  fun isFeedRecentlyAdded(feed: DiscoveryFeed): Boolean {
    val normalized = normalizeFeedLink(feed.link)
    return recentlyAddedFeedLinks.contains(normalized) ||
      resolvedLinkAliases[normalized]?.let { recentlyAddedFeedLinks.contains(it) } == true
  }

  fun addedCountForGroup(group: DiscoveryGroup): Int = group.feeds.count { isFeedAdded(it) }

  fun addedCountForCollection(collection: ResolvedDiscoveryCollection): Int =
    collection.feeds.count { isFeedAdded(it) }

  fun isCollectionFullyAdded(collection: ResolvedDiscoveryCollection): Boolean =
    collection.feeds.isNotEmpty() && collection.feeds.all { isFeedAdded(it) }

  val filteredGroups: List<DiscoveryGroup>
    get() {
      val scopedGroups =
        if (selectedCategory == null) groups else groups.filter { it.name == selectedCategory }
      val query = searchQuery.text.trim()
      if (query.isBlank()) return scopedGroups

      return scopedGroups.mapNotNull { group ->
        val filteredFeeds =
          group.feeds.filter { feed ->
            feed.name.contains(query, ignoreCase = true) ||
              feed.description.contains(query, ignoreCase = true) ||
              feed.homepageLink.contains(query, ignoreCase = true) ||
              group.name.contains(query, ignoreCase = true)
          }
        if (filteredFeeds.isNotEmpty()) {
          group.copy(feeds = filteredFeeds)
        } else {
          null
        }
      }
    }

  val canShowCustomLookupCard: Boolean
    get() {
      val query = searchQuery.text.trim()
      return query.isNotBlank() &&
        (filteredGroups.isEmpty() || looksLikeDirectFeedLookupQuery(query))
    }
}
