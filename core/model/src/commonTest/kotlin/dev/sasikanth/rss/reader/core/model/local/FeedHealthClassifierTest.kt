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

package dev.sasikanth.rss.reader.core.model.local

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class FeedHealthClassifierTest {

  private val now = Instant.parse("2026-06-01T12:00:00Z")

  @Test
  fun pausedOverridesErrorsAndNeverUpdated() {
    val status =
      FeedHealthClassifier.classify(
        now = now,
        createdAt = now - 30.days,
        lastSuccessfulFetchAt = null,
        lastPostDate = null,
        totalPostsCount = 0L,
        consecutiveFetchErrors = 5L,
        lastFetchErrorType = FeedFetchErrorType.HTTP_NOT_FOUND,
        syncError = "Server rejected feed",
        isPaused = true,
      )

    assertEquals(FeedHealthStatus.Paused, status)
  }

  @Test
  fun anyErrorConditionClassifiesAsIssues() {
    val byCount =
      FeedHealthClassifier.classify(
        now = now,
        createdAt = now - 30.days,
        lastSuccessfulFetchAt = now - 1.days,
        lastPostDate = now - 1.days,
        totalPostsCount = 10L,
        consecutiveFetchErrors = 1L,
        lastFetchErrorType = null,
        syncError = null,
        isPaused = false,
      )
    val bySyncError =
      FeedHealthClassifier.classify(
        now = now,
        createdAt = now - 2.days,
        lastSuccessfulFetchAt = null,
        lastPostDate = null,
        totalPostsCount = 0L,
        consecutiveFetchErrors = 0L,
        lastFetchErrorType = null,
        syncError = "Invalid URL",
        isPaused = false,
      )
    val byErrorType =
      FeedHealthClassifier.classify(
        now = now,
        createdAt = now - 2.days,
        lastSuccessfulFetchAt = now - 1.days,
        lastPostDate = now - 1.days,
        totalPostsCount = 1L,
        consecutiveFetchErrors = 0L,
        lastFetchErrorType = FeedFetchErrorType.TIMEOUT,
        syncError = null,
        isPaused = false,
      )

    assertEquals(FeedHealthStatus.Issues, byCount)
    assertEquals(FeedHealthStatus.Issues, bySyncError)
    assertEquals(FeedHealthStatus.Issues, byErrorType)
  }

  @Test
  fun neverUpdatedWhenNoSuccessfulFetchAndNoPostsEvenAfterGracePeriod() {
    val status =
      FeedHealthClassifier.classify(
        now = now,
        createdAt = now - 45.days,
        lastSuccessfulFetchAt = null,
        lastPostDate = null,
        totalPostsCount = 0L,
        consecutiveFetchErrors = 0L,
        lastFetchErrorType = null,
        syncError = null,
        isPaused = false,
      )

    assertEquals(FeedHealthStatus.NeverUpdated, status)
  }

  @Test
  fun inactiveRespectsGracePeriodBoundary() {
    val atGraceBoundary =
      FeedHealthClassifier.classify(
        now = now,
        createdAt = now - FeedHealthClassifier.INACTIVE_GRACE_PERIOD,
        lastSuccessfulFetchAt = now - 1.days,
        lastPostDate = null,
        totalPostsCount = 0L,
        consecutiveFetchErrors = 0L,
        lastFetchErrorType = null,
        syncError = null,
        isPaused = false,
      )
    val pastGracePeriod =
      FeedHealthClassifier.classify(
        now = now,
        createdAt = now - FeedHealthClassifier.INACTIVE_GRACE_PERIOD - 1.seconds,
        lastSuccessfulFetchAt = now - 1.days,
        lastPostDate = null,
        totalPostsCount = 0L,
        consecutiveFetchErrors = 0L,
        lastFetchErrorType = null,
        syncError = null,
        isPaused = false,
      )

    assertEquals(FeedHealthStatus.Healthy, atGraceBoundary)
    assertEquals(FeedHealthStatus.Inactive, pastGracePeriod)
  }

  @Test
  fun inactiveRespectsSixMonthPostBoundary() {
    val atThreshold =
      FeedHealthClassifier.classify(
        now = now,
        createdAt = now - 200.days,
        lastSuccessfulFetchAt = now - 1.days,
        lastPostDate = now - FeedHealthClassifier.INACTIVE_THRESHOLD,
        totalPostsCount = 5L,
        consecutiveFetchErrors = 0L,
        lastFetchErrorType = null,
        syncError = null,
        isPaused = false,
      )
    val pastThreshold =
      FeedHealthClassifier.classify(
        now = now,
        createdAt = now - 200.days,
        lastSuccessfulFetchAt = now - 1.days,
        lastPostDate = now - FeedHealthClassifier.INACTIVE_THRESHOLD - 1.seconds,
        totalPostsCount = 5L,
        consecutiveFetchErrors = 0L,
        lastFetchErrorType = null,
        syncError = null,
        isPaused = false,
      )

    assertEquals(FeedHealthStatus.Healthy, atThreshold)
    assertEquals(FeedHealthStatus.Inactive, pastThreshold)
  }

  @Test
  fun errorTypeRoundTripsThroughCode() {
    FeedFetchErrorType.entries.forEach { entry ->
      assertEquals(entry, FeedFetchErrorType.fromCode(entry.code))
    }
    assertNull(FeedFetchErrorType.fromCode(null))
    assertNull(FeedFetchErrorType.fromCode("   "))
    assertNull(FeedFetchErrorType.fromCode("nonexistent_code"))
  }

  @Test
  fun postingRateBoundariesAndRounding() {
    assertNull(FeedHealthClassifier.postingRate(-1L))
    assertNull(FeedHealthClassifier.postingRate(0L))
    assertEquals(FeedPostingRate.PerWeek(1), FeedHealthClassifier.postingRate(1L))
    assertEquals(FeedPostingRate.PerWeek(6), FeedHealthClassifier.postingRate(6L))
    assertEquals(FeedPostingRate.PerDay(1), FeedHealthClassifier.postingRate(7L))
    assertEquals(FeedPostingRate.PerDay(1), FeedHealthClassifier.postingRate(10L))
    assertEquals(FeedPostingRate.PerDay(2), FeedHealthClassifier.postingRate(11L))
    assertEquals(FeedPostingRate.PerDay(14), FeedHealthClassifier.postingRate(98L))
  }
}
