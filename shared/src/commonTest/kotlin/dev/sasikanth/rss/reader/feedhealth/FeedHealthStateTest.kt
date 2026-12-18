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

package dev.sasikanth.rss.reader.feedhealth

import dev.sasikanth.rss.reader.core.model.local.FeedHealthItem
import dev.sasikanth.rss.reader.core.model.local.FeedHealthStatus
import dev.sasikanth.rss.reader.core.model.local.ServiceType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.collections.immutable.persistentListOf

class FeedHealthStateTest {

  private val now = Instant.parse("2026-06-01T12:00:00Z")

  @Test
  fun mostActiveSortOrdersByRecentVolumeThenLastPostThenName() {
    val brokenLowVolume =
      healthItem(
        id = "broken",
        name = "Broken News",
        status = FeedHealthStatus.Issues,
        recentPostsCount = 2L,
        lastPostDate = now - 2.days,
      )
    val neverUpdated =
      healthItem(
        id = "never",
        name = "Alpha Never",
        status = FeedHealthStatus.NeverUpdated,
        recentPostsCount = 0L,
        lastPostDate = null,
      )
    val quietRecent =
      healthItem(
        id = "quiet-recent",
        name = "Zeta Quiet",
        status = FeedHealthStatus.Healthy,
        recentPostsCount = 0L,
        lastPostDate = now - 10.days,
      )
    val quietOlder =
      healthItem(
        id = "quiet-older",
        name = "Beta Quiet",
        status = FeedHealthStatus.Inactive,
        recentPostsCount = 0L,
        lastPostDate = now - 200.days,
      )
    val firehose =
      healthItem(
        id = "firehose",
        name = "Tech Wire",
        status = FeedHealthStatus.Healthy,
        recentPostsCount = 84L,
        lastPostDate = now - 1.hours,
      )
    val tiedB =
      healthItem(
        id = "tied-b",
        name = "Daily Digest B",
        status = FeedHealthStatus.Healthy,
        recentPostsCount = 14L,
        lastPostDate = now - 3.hours,
      )
    val tiedA =
      healthItem(
        id = "tied-a",
        name = "daily digest a",
        status = FeedHealthStatus.Healthy,
        recentPostsCount = 14L,
        lastPostDate = now - 3.hours,
      )

    val input =
      persistentListOf(
        brokenLowVolume,
        neverUpdated,
        quietOlder,
        firehose,
        quietRecent,
        tiedB,
        tiedA,
      )

    val statusState = FeedHealthState(items = input, sortOrder = FeedHealthSortOrder.Status)
    assertEquals(input.map { it.id }, statusState.filteredItems.map { it.id })

    val mostActiveState = FeedHealthState(items = input, sortOrder = FeedHealthSortOrder.MostActive)
    assertEquals(
      listOf("firehose", "tied-a", "tied-b", "broken", "quiet-recent", "quiet-older", "never"),
      mostActiveState.filteredItems.map { it.id },
    )

    val healthyMostActiveState = mostActiveState.copy(selectedFilter = FeedHealthFilter.Healthy)
    assertEquals(
      listOf("firehose", "tied-a", "tied-b", "quiet-recent"),
      healthyMostActiveState.filteredItems.map { it.id },
    )
  }

  @Test
  fun nextcloudNewsAllowsRetryAndHealthButDisablesPause() {
    val state = FeedHealthState(serviceType = ServiceType.NEXTCLOUD_NEWS)
    assertFalse(state.isServerManagedWithoutHealth)
    assertTrue(state.canRetryFeeds)
    assertFalse(state.canPauseFeeds)
  }

  private fun healthItem(
    id: String,
    name: String,
    status: FeedHealthStatus,
    recentPostsCount: Long,
    lastPostDate: Instant?,
  ): FeedHealthItem {
    return FeedHealthItem(
      id = id,
      name = name,
      icon = "",
      link = "https://example.com/$id.xml",
      homepageLink = "https://example.com",
      showFeedFavIcon = true,
      createdAt = now - 30.days,
      lastFetchAttemptAt = now - 1.hours,
      lastSuccessfulFetchAt = now - 1.hours,
      lastPostDate = lastPostDate,
      totalPostsCount = recentPostsCount,
      recentPostsCount = recentPostsCount,
      consecutiveFetchErrors = if (status == FeedHealthStatus.Issues) 2L else 0L,
      lastFetchErrorType = null,
      lastFetchErrorMessage = null,
      syncError = null,
      isPaused = status == FeedHealthStatus.Paused,
      refreshInterval = 1.hours,
      status = status,
    )
  }
}
