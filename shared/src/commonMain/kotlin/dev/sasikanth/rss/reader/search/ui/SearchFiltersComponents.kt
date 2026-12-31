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

package dev.sasikanth.rss.reader.search.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.vector.ImageVector
import dev.sasikanth.rss.reader.core.model.local.SearchContentType
import dev.sasikanth.rss.reader.core.model.local.SearchDateRange
import dev.sasikanth.rss.reader.resources.icons.All
import dev.sasikanth.rss.reader.resources.icons.ArticleShortcut
import dev.sasikanth.rss.reader.resources.icons.Play
import dev.sasikanth.rss.reader.resources.icons.RSS
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.postsToday
import twine.shared.generated.resources.searchFilterDateLast30Days
import twine.shared.generated.resources.searchFilterDateLast7Days

@Composable
internal fun searchDateRangeLabel(dateRange: SearchDateRange, inactiveFallback: String): String {
  return when (dateRange) {
    SearchDateRange.Any -> inactiveFallback
    SearchDateRange.Today -> stringResource(Res.string.postsToday)
    SearchDateRange.Last7Days -> stringResource(Res.string.searchFilterDateLast7Days)
    SearchDateRange.Last30Days -> stringResource(Res.string.searchFilterDateLast30Days)
    is SearchDateRange.Custom ->
      if (dateRange.isActive) formatCustomDateRangeLabel(dateRange) else inactiveFallback
  }
}

internal fun contentTypeIcon(contentType: SearchContentType): ImageVector =
  when (contentType) {
    SearchContentType.All -> TwineIcons.All
    SearchContentType.Articles -> TwineIcons.ArticleShortcut
    SearchContentType.Podcasts -> TwineIcons.RSS
    SearchContentType.Videos -> TwineIcons.Play
  }

internal fun formatCustomDateRangeLabel(range: SearchDateRange.Custom): String {
  val start = range.startDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
  val end = range.endDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
  return when {
    start != null && end != null && start == end -> formatShortDate(start, includeYear = true)
    start != null && end != null -> {
      val includeYear = start.year != end.year
      "${formatShortDate(start, includeYear)} – ${formatShortDate(end, includeYear)}"
    }
    start != null -> "From ${formatShortDate(start, includeYear = true)}"
    end != null -> "Until ${formatShortDate(end, includeYear = true)}"
    else -> ""
  }
}

private fun formatShortDate(date: LocalDate, includeYear: Boolean): String {
  val monthLabel =
    when (date.month) {
      Month.JANUARY -> "Jan"
      Month.FEBRUARY -> "Feb"
      Month.MARCH -> "Mar"
      Month.APRIL -> "Apr"
      Month.MAY -> "May"
      Month.JUNE -> "Jun"
      Month.JULY -> "Jul"
      Month.AUGUST -> "Aug"
      Month.SEPTEMBER -> "Sep"
      Month.OCTOBER -> "Oct"
      Month.NOVEMBER -> "Nov"
      Month.DECEMBER -> "Dec"
    }
  return if (includeYear) "$monthLabel ${date.day}, ${date.year}" else "$monthLabel ${date.day}"
}

internal fun utcMillisToIsoDate(epochMillis: Long): String {
  return Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(TimeZone.UTC).date.toString()
}
