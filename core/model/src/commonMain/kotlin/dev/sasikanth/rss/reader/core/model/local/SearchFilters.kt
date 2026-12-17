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
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable

@Serializable
enum class SearchReadStatus(val sqlValue: Long) {
  All(0L),
  Unread(1L),
  Read(2L),
}

@Serializable
enum class SearchContentType(val sqlValue: Long) {
  All(-1L),
  Articles(0L),
  Podcasts(1L),
  Videos(2L),
}

@Serializable
sealed interface SearchDateRange {

  @Serializable data object Any : SearchDateRange

  @Serializable data object Today : SearchDateRange

  @Serializable data object Last7Days : SearchDateRange

  @Serializable data object Last30Days : SearchDateRange

  @Serializable
  data class Custom(val startDateIso: String? = null, val endDateIso: String? = null) :
    SearchDateRange

  val isActive: Boolean
    get() =
      when (this) {
        Any -> false
        Today,
        Last7Days,
        Last30Days -> true
        is Custom -> !startDateIso.isNullOrBlank() || !endDateIso.isNullOrBlank()
      }
}

@Immutable
data class SearchAuthor(val name: String, val normalizedName: String, val postCount: Long)

@Immutable
@Serializable
data class SearchFilters(
  val readStatus: SearchReadStatus = SearchReadStatus.All,
  val onlyBookmarked: Boolean = false,
  val contentType: SearchContentType = SearchContentType.All,
  val dateRange: SearchDateRange = SearchDateRange.Any,
  val author: String? = null,
) {
  val hasActiveFilters: Boolean
    get() =
      readStatus != SearchReadStatus.All ||
        onlyBookmarked ||
        contentType != SearchContentType.All ||
        dateRange.isActive ||
        !author.isNullOrBlank()

  val activeFilterCount: Int
    get() =
      listOf(
          readStatus != SearchReadStatus.All,
          onlyBookmarked,
          contentType != SearchContentType.All,
          dateRange.isActive,
          !author.isNullOrBlank(),
        )
        .count { it }

  companion object {
    val DEFAULT = SearchFilters()
  }
}

data class ResolvedDateRangeBounds(val after: Instant? = null, val before: Instant? = null)

fun SearchDateRange.resolveBounds(
  now: Instant,
  timeZone: TimeZone = TimeZone.currentSystemDefault(),
): ResolvedDateRangeBounds {
  return when (this) {
    SearchDateRange.Any -> ResolvedDateRangeBounds()
    SearchDateRange.Today -> {
      val today = now.toLocalDateTime(timeZone).date
      ResolvedDateRangeBounds(after = today.atStartOfDayIn(timeZone))
    }
    SearchDateRange.Last7Days -> {
      ResolvedDateRangeBounds(after = now - 7.days)
    }
    SearchDateRange.Last30Days -> {
      ResolvedDateRangeBounds(after = now - 30.days)
    }
    is SearchDateRange.Custom -> {
      val startDate = startDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
      val endDate = endDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
      val after = startDate?.atStartOfDayIn(timeZone)
      val before =
        endDate?.let { it.plus(1, DateTimeUnit.DAY).atStartOfDayIn(timeZone) - 1.milliseconds }
      ResolvedDateRangeBounds(after = after, before = before)
    }
  }
}
