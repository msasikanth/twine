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

package dev.sasikanth.rss.reader.data.sync.local

import dev.sasikanth.rss.reader.core.model.local.Feed
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class LocalSyncCoordinatorTest {

  private val now = Instant.parse("2026-12-22T12:00:00Z")

  private fun feed(
    lastSuccessfulFetchAt: Instant? = null,
    lastUpdatedAt: Instant? = null,
    refreshInterval: Duration = 1.hours,
    isPaused: Boolean = false,
  ) =
    Feed(
      id = "feed-1",
      name = "Example",
      icon = "",
      description = "",
      link = "https://example.com/feed.xml",
      homepageLink = "https://example.com",
      createdAt = now - 7.days,
      pinnedAt = null,
      lastUpdatedAt = lastUpdatedAt,
      refreshInterval = refreshInterval,
      lastSuccessfulFetchAt = lastSuccessfulFetchAt,
      isPaused = isPaused,
    )

  @Test
  fun backgroundRefreshRespectsAdaptiveRefreshInterval() {
    val quietFeed = feed(lastSuccessfulFetchAt = now - 2.hours, refreshInterval = 1.days)

    assertFalse(LocalSyncCoordinator.shouldRefreshFeed(quietFeed, now, isManual = false))
    assertTrue(
      LocalSyncCoordinator.shouldRefreshFeed(
        feed(lastSuccessfulFetchAt = now - 1.days, refreshInterval = 1.days),
        now,
        isManual = false,
      )
    )
  }

  @Test
  fun manualRefreshCapsCooldownAtFiveMinutes() {
    val recentlyFetched = feed(lastSuccessfulFetchAt = now - 3.minutes, refreshInterval = 1.days)
    val pastManualCooldown = feed(lastSuccessfulFetchAt = now - 5.minutes, refreshInterval = 1.days)

    assertFalse(LocalSyncCoordinator.shouldRefreshFeed(recentlyFetched, now, isManual = true))
    assertTrue(LocalSyncCoordinator.shouldRefreshFeed(pastManualCooldown, now, isManual = true))
  }

  @Test
  fun pausedFeedIsSkippedForBothBackgroundAndManualRefresh() {
    val pausedFeed =
      feed(lastSuccessfulFetchAt = now - 2.days, refreshInterval = 1.hours, isPaused = true)

    assertFalse(LocalSyncCoordinator.shouldRefreshFeed(pausedFeed, now, isManual = false))
    assertFalse(LocalSyncCoordinator.shouldRefreshFeed(pausedFeed, now, isManual = true))
  }

  @Test
  fun neverFetchedFeedIsAlwaysRefreshedUnlessPaused() {
    val neverFetched = feed(lastSuccessfulFetchAt = null, lastUpdatedAt = null)

    assertTrue(LocalSyncCoordinator.shouldRefreshFeed(neverFetched, now, isManual = false))
    assertTrue(LocalSyncCoordinator.shouldRefreshFeed(neverFetched, now, isManual = true))
  }
}
