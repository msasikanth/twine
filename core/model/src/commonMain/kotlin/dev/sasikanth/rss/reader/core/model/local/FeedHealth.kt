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

import androidx.compose.runtime.Immutable
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

enum class FeedFetchErrorType(val code: String) {
  NETWORK("network"),
  TIMEOUT("timeout"),
  HTTP_UNAUTHORIZED("http_unauthorized"),
  HTTP_NOT_FOUND("http_not_found"),
  HTTP_RATE_LIMITED("http_rate_limited"),
  HTTP_SERVER_ERROR("http_server_error"),
  HTTP_OTHER("http_other"),
  TOO_MANY_REDIRECTS("too_many_redirects"),
  UNSUPPORTED_FORMAT("unsupported_format"),
  PARSE_ERROR("parse_error"),
  SYNC_ERROR("sync_error"),
  SERVER_PARSING_ERROR("server_parsing_error"),
  UNKNOWN("unknown");

  companion object {
    fun fromCode(code: String?): FeedFetchErrorType? {
      if (code.isNullOrBlank()) return null
      return entries.firstOrNull { it.code == code }
    }
  }
}

enum class FeedHealthStatus {
  Issues,
  Inactive,
  NeverUpdated,
  Paused,
  Healthy,
}

@Immutable
sealed interface FeedPostingRate {
  data class PerDay(val count: Int) : FeedPostingRate

  data class PerWeek(val count: Int) : FeedPostingRate
}

@Immutable
data class FeedHealthItem(
  val id: String,
  val name: String,
  val icon: String,
  val link: String,
  val homepageLink: String,
  val showFeedFavIcon: Boolean,
  val createdAt: Instant,
  val lastFetchAttemptAt: Instant?,
  val lastSuccessfulFetchAt: Instant?,
  val lastPostDate: Instant?,
  val totalPostsCount: Long,
  val recentPostsCount: Long = 0L,
  val consecutiveFetchErrors: Long,
  val lastFetchErrorType: FeedFetchErrorType?,
  val lastFetchErrorMessage: String?,
  val syncError: String?,
  val isPaused: Boolean,
  val refreshInterval: Duration,
  val status: FeedHealthStatus,
) {
  val hasError: Boolean
    get() = consecutiveFetchErrors > 0L || !syncError.isNullOrBlank() || lastFetchErrorType != null

  val postingRate: FeedPostingRate?
    get() = FeedHealthClassifier.postingRate(recentPostsCount)
}

object FeedHealthClassifier {
  val INACTIVE_THRESHOLD: Duration = 180.days
  val INACTIVE_GRACE_PERIOD: Duration = 14.days
  val RECENT_ACTIVITY_WINDOW: Duration = 7.days
  val RECENT_ACTIVITY_UPPER_SKEW: Duration = 1.days
  private const val RECENT_ACTIVITY_DAYS: Double = 7.0

  fun postingRate(recentPostsCount: Long): FeedPostingRate? {
    if (recentPostsCount <= 0L) return null
    return if (recentPostsCount >= 7L) {
      val perDay = (recentPostsCount / RECENT_ACTIVITY_DAYS).roundToInt().coerceAtLeast(1)
      FeedPostingRate.PerDay(perDay)
    } else {
      FeedPostingRate.PerWeek(recentPostsCount.toInt())
    }
  }

  fun classify(
    now: Instant,
    createdAt: Instant,
    lastSuccessfulFetchAt: Instant?,
    lastPostDate: Instant?,
    totalPostsCount: Long,
    consecutiveFetchErrors: Long,
    lastFetchErrorType: FeedFetchErrorType?,
    syncError: String?,
    isPaused: Boolean,
  ): FeedHealthStatus {
    if (isPaused) {
      return FeedHealthStatus.Paused
    }

    if (consecutiveFetchErrors > 0L || !syncError.isNullOrBlank() || lastFetchErrorType != null) {
      return FeedHealthStatus.Issues
    }

    if (lastSuccessfulFetchAt == null && lastPostDate == null && totalPostsCount == 0L) {
      return FeedHealthStatus.NeverUpdated
    }

    val isPastGracePeriod = createdAt < now - INACTIVE_GRACE_PERIOD
    if (isPastGracePeriod && (lastPostDate == null || lastPostDate < now - INACTIVE_THRESHOLD)) {
      return FeedHealthStatus.Inactive
    }

    return FeedHealthStatus.Healthy
  }
}
