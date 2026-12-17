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

import androidx.compose.ui.text.input.TextFieldValue
import dev.sasikanth.rss.reader.core.model.DiscoveryFeed
import dev.sasikanth.rss.reader.core.model.DiscoveryGroup
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.model.remote.PostPayload
import dev.sasikanth.rss.reader.discovery.ui.DiscoveryFeedActionState
import dev.sasikanth.rss.reader.discovery.ui.resolveDiscoveryFeedActionState
import dev.sasikanth.rss.reader.utils.Constants
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

class DiscoveryFeedPreviewTest {

  private val nowMillis = 1_764_590_400_000L
  private val dayMillis = 86_400_000L

  @Test
  fun calculateFeedCadenceDetectsDailyWeeklyMonthlyAndOccasional() {
    val dailyTimestamps = listOf(nowMillis, nowMillis - dayMillis / 2, nowMillis - dayMillis)
    assertEquals(
      DiscoveryFeedCadence.PostsPerDay(2),
      calculateFeedCadence(dailyTimestamps, nowMillis),
    )

    val weeklyTimestamps =
      listOf(
        nowMillis,
        nowMillis - 2 * dayMillis,
        nowMillis - 4 * dayMillis,
        nowMillis - 6 * dayMillis,
      )
    assertEquals(
      DiscoveryFeedCadence.PostsPerWeek(4),
      calculateFeedCadence(weeklyTimestamps, nowMillis),
    )

    val monthlyTimestamps =
      listOf(nowMillis, nowMillis - 15 * dayMillis, nowMillis - 30 * dayMillis)
    assertEquals(
      DiscoveryFeedCadence.PostsPerMonth(2),
      calculateFeedCadence(monthlyTimestamps, nowMillis),
    )

    val occasionalTimestamps = listOf(nowMillis, nowMillis - 90 * dayMillis)
    assertEquals(
      DiscoveryFeedCadence.Occasional,
      calculateFeedCadence(occasionalTimestamps, nowMillis),
    )
  }

  @Test
  fun calculateFeedCadenceHandlesUnsortedAndInvalidTimestamps() {
    val unsorted = listOf(nowMillis - 6 * dayMillis, nowMillis, nowMillis - 3 * dayMillis)
    val sorted = listOf(nowMillis, nowMillis - 3 * dayMillis, nowMillis - 6 * dayMillis)
    assertEquals(calculateFeedCadence(sorted, nowMillis), calculateFeedCadence(unsorted, nowMillis))

    assertNull(calculateFeedCadence(emptyList(), nowMillis))
    assertNull(calculateFeedCadence(listOf(nowMillis), nowMillis))
    assertNull(calculateFeedCadence(listOf(0L, -100L, nowMillis + 10 * dayMillis), nowMillis))
  }

  @Test
  fun directFeedLookupDetectionAndNormalization() {
    assertTrue(looksLikeDirectFeedLookupQuery("daringfireball.net"))
    assertEquals("https://daringfireball.net", normalizeLookupInput("daringfireball.net"))

    assertTrue(looksLikeDirectFeedLookupQuery("https://www.theverge.com/rss/index.xml"))
    assertEquals(
      "https://www.theverge.com/rss/index.xml",
      normalizeLookupInput("https://www.theverge.com/rss/index.xml"),
    )

    assertTrue(looksLikeDirectFeedLookupQuery("example.com/blog/feed"))
    assertEquals("https://example.com/blog/feed", normalizeLookupInput("example.com/blog/feed"))

    assertTrue(looksLikeDirectFeedLookupQuery("@user@mastodon.social"))
    assertEquals("@user@mastodon.social", normalizeLookupInput("@user@mastodon.social"))

    assertFalse(looksLikeDirectFeedLookupQuery("apple news"))
    assertFalse(looksLikeDirectFeedLookupQuery("tech"))
    assertFalse(looksLikeDirectFeedLookupQuery(""))
  }

  @Test
  fun previewCacheSupportsRedirectAliasesLruEvictionAndReplay() = runTest {
    val cache = DiscoveryFeedPreviewCache(maxEntries = 2)

    val post1 =
      PostPayload(
        title = "Post 1",
        link = "https://example.com/1",
        description = "Desc 1",
        rawContent = null,
        fullContent = null,
        imageUrl = null,
        date = nowMillis,
        commentsLink = null,
        isDateParsedCorrectly = true,
      )
    val post2 = post1.copy(title = "Post 2", link = "https://example.com/2")

    val payloadA =
      FeedPayload(
        name = "Feed A",
        icon = "",
        description = "Desc",
        homepageLink = "https://a.example.com",
        link = "https://canonical.a.example.com/feed.xml/",
        posts = emptyFlow(),
      )
    cache.put(
      requestedLink = "https://a.example.com/rss/",
      cached = CachedDiscoveryFeed(feedPayload = payloadA, posts = listOf(post1, post2)),
    )

    val byRequested = cache.get("https://a.example.com/rss")
    val byRedirected = cache.get("https://canonical.a.example.com/feed.xml")
    assertNotNull(byRequested)
    assertNotNull(byRedirected)

    val replayable = byRedirected.toReplayableFeedPayload()
    assertEquals(listOf(post1, post2), replayable.posts.toList())
    assertEquals(listOf(post1, post2), replayable.posts.toList())

    val payloadB = payloadA.copy(name = "Feed B", link = "https://b.example.com/rss")
    val payloadC = payloadA.copy(name = "Feed C", link = "https://c.example.com/rss")

    cache.put("https://b.example.com/rss", CachedDiscoveryFeed(payloadB, emptyList()))
    assertNotNull(cache.get("https://a.example.com/rss"))
    cache.put("https://c.example.com/rss", CachedDiscoveryFeed(payloadC, emptyList()))

    assertNull(cache.get("https://b.example.com/rss"))
    assertNotNull(cache.get("https://a.example.com/rss"))
    assertNotNull(cache.get("https://c.example.com/rss"))
  }

  @Test
  fun discoveryStateFiltersGroupsTracksAliasesAndThresholds() {
    val vergeFeed =
      DiscoveryFeed(
        name = "The Verge",
        link = "https://www.theverge.com/rss/index.xml/",
        description = "Technology news and reviews",
        homepageLink = "https://www.theverge.com",
        icon = "",
        useFeedIcon = false,
      )
    val rssBlogFeed =
      DiscoveryFeed(
        name = "Indie Dev",
        link = "http://old.indiedev.example/feed",
        description = "Kotlin and Compose notes",
        homepageLink = "https://indiedev.example",
        icon = "",
        useFeedIcon = false,
      )

    val groups =
      persistentListOf(
        DiscoveryGroup(name = "Technology", feeds = listOf(vergeFeed)),
        DiscoveryGroup(name = "Development", feeds = listOf(rssBlogFeed)),
      )

    val state =
      DiscoveryState.DEFAULT.copy(
        groups = groups,
        addedFeedIdByLink =
          persistentMapOf(
            "https://www.theverge.com/rss/index.xml" to "id-verge",
            "https://indiedev.example/feed.xml" to "id-indie",
          ),
        resolvedLinkAliases =
          persistentMapOf(
            "http://old.indiedev.example/feed" to "https://indiedev.example/feed.xml"
          ),
        addedFeedCount = 2,
      )

    assertTrue(state.isFeedAdded(vergeFeed))
    assertEquals("id-verge", state.addedFeedIdFor(vergeFeed.link))
    assertTrue(state.isFeedAdded(rssBlogFeed))
    assertEquals("id-indie", state.addedFeedIdFor(rssBlogFeed.link))
    assertFalse(state.canFinishOnboarding)
    assertEquals(1, state.remainingOnboardingFeeds)
    assertFalse(state.isFreeLimitReached)

    val onboardingReady = state.copy(addedFeedCount = 3)
    assertTrue(onboardingReady.canFinishOnboarding)
    assertEquals(0, onboardingReady.remainingOnboardingFeeds)

    val freeLimitState = state.copy(addedFeedCount = Constants.MAX_FREE_FEEDS, isSubscribed = false)
    assertTrue(freeLimitState.isFreeLimitReached)
    assertFalse(freeLimitState.copy(isSubscribed = true).isFreeLimitReached)

    val categoryFiltered = state.copy(selectedCategory = "Development")
    assertEquals(listOf("Development"), categoryFiltered.filteredGroups.map { it.name })

    val homepageMatched = state.copy(searchQuery = TextFieldValue("indiedev.example"))
    assertEquals(listOf("Development"), homepageMatched.filteredGroups.map { it.name })
    assertTrue(homepageMatched.canShowCustomLookupCard)

    val plainQueryNoMatch = state.copy(searchQuery = TextFieldValue("nonexistent keyword"))
    assertTrue(plainQueryNoMatch.filteredGroups.isEmpty())
    assertTrue(plainQueryNoMatch.canShowCustomLookupCard)

    val plainQueryWithMatch = state.copy(searchQuery = TextFieldValue("Verge"))
    assertFalse(plainQueryWithMatch.filteredGroups.isEmpty())
    assertFalse(plainQueryWithMatch.canShowCustomLookupCard)
  }

  @Test
  fun discoveryStateTracksRecentlyAddedFeedsAndActionStates() {
    val vergeFeed =
      DiscoveryFeed(
        name = "The Verge",
        link = "https://www.theverge.com/rss/index.xml/",
        description = "Technology news and reviews",
        homepageLink = "https://www.theverge.com",
        icon = "",
        useFeedIcon = false,
      )
    val aliasedFeed =
      DiscoveryFeed(
        name = "Indie Dev",
        link = "http://old.indiedev.example/feed",
        description = "Kotlin and Compose notes",
        homepageLink = "https://indiedev.example",
        icon = "",
        useFeedIcon = false,
      )

    val state =
      DiscoveryState.DEFAULT.copy(
        recentlyAddedFeedLinks = persistentSetOf("https://indiedev.example/feed.xml"),
        resolvedLinkAliases =
          persistentMapOf("http://old.indiedev.example/feed" to "https://indiedev.example/feed.xml"),
      )

    assertFalse(state.isFeedRecentlyAdded(vergeFeed))
    assertTrue(state.isFeedRecentlyAdded(aliasedFeed))

    assertEquals(
      DiscoveryFeedActionState.Add,
      resolveDiscoveryFeedActionState(
        isAdded = false,
        isRecentlyAdded = false,
        isLoading = false,
        allowRemoveState = true,
      ),
    )
    assertEquals(
      DiscoveryFeedActionState.Loading,
      resolveDiscoveryFeedActionState(
        isAdded = false,
        isRecentlyAdded = false,
        isLoading = true,
        allowRemoveState = true,
      ),
    )
    assertEquals(
      DiscoveryFeedActionState.Added,
      resolveDiscoveryFeedActionState(
        isAdded = true,
        isRecentlyAdded = true,
        isLoading = true,
        allowRemoveState = true,
      ),
    )
    assertEquals(
      DiscoveryFeedActionState.Added,
      resolveDiscoveryFeedActionState(
        isAdded = true,
        isRecentlyAdded = true,
        isLoading = false,
        allowRemoveState = true,
      ),
    )
    assertEquals(
      DiscoveryFeedActionState.Remove,
      resolveDiscoveryFeedActionState(
        isAdded = true,
        isRecentlyAdded = false,
        isLoading = false,
        allowRemoveState = true,
      ),
    )
    assertEquals(
      DiscoveryFeedActionState.Added,
      resolveDiscoveryFeedActionState(
        isAdded = true,
        isRecentlyAdded = false,
        isLoading = false,
        allowRemoveState = false,
      ),
    )
  }
}
