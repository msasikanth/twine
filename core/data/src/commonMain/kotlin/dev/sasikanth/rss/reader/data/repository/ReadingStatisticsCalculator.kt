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
package dev.sasikanth.rss.reader.data.repository

import dev.sasikanth.rss.reader.core.model.local.FeedReadCount
import dev.sasikanth.rss.reader.core.model.local.HourlyReadingActivity
import dev.sasikanth.rss.reader.core.model.local.ReadingProgressSummary
import dev.sasikanth.rss.reader.core.model.local.ReadingStatistics
import dev.sasikanth.rss.reader.core.model.local.ReadingTrend
import dev.sasikanth.rss.reader.core.model.local.StatisticsPeriod
import kotlin.time.Instant
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime

object ReadingStatisticsCalculator {

  fun periodStartDate(period: StatisticsPeriod, today: LocalDate): LocalDate? {
    return when (period) {
      StatisticsPeriod.WEEK -> today.minus(6, DateTimeUnit.DAY)
      StatisticsPeriod.MONTH -> today.minus(29, DateTimeUnit.DAY)
      StatisticsPeriod.SIX_MONTHS -> today.minus(6, DateTimeUnit.MONTH)
      StatisticsPeriod.YEAR -> today.minus(1, DateTimeUnit.YEAR)
      StatisticsPeriod.ALL_TIME -> null
    }
  }

  fun periodStartInstant(period: StatisticsPeriod, now: Instant, timeZone: TimeZone): Instant? {
    val today = now.toLocalDateTime(timeZone).date
    return periodStartDate(period, today)?.atStartOfDayIn(timeZone)
  }

  fun calculate(
    allReadTimestamps: List<Instant>,
    topFeeds: List<FeedReadCount>,
    period: StatisticsPeriod,
    now: Instant,
    timeZone: TimeZone,
  ): ReadingStatistics {
    if (allReadTimestamps.isEmpty()) {
      return ReadingStatistics(
        totalReadCount = 0L,
        dailyAverage = 0.0,
        currentStreakDays = 0,
        longestStreakDays = 0,
        readTodayCount = 0L,
        activeDaysCount = 0,
        hasAnyHistory = false,
        firstReadingDate = null,
        topFeeds = persistentListOf(),
        readingTrends = persistentListOf(),
        hourlyActivity =
          (0..23).map { HourlyReadingActivity(hour = it, count = 0L) }.toImmutableList(),
        peakHour = null,
      )
    }

    val today = now.toLocalDateTime(timeZone).date
    val windowStartDate = periodStartDate(period, today)
    val windowStartInstant = windowStartDate?.atStartOfDayIn(timeZone)

    val allDates = HashSet<LocalDate>()
    val dailyCounts = mutableMapOf<LocalDate, Long>()
    val hourlyCounts = LongArray(24)
    var readTodayCount = 0L
    var periodReadCount = 0L

    for (ts in allReadTimestamps) {
      val localDateTime = ts.toLocalDateTime(timeZone)
      val date = localDateTime.date
      allDates.add(date)

      if (date == today) {
        readTodayCount++
      }

      if (windowStartInstant == null || ts >= windowStartInstant) {
        periodReadCount++
        dailyCounts[date] = (dailyCounts[date] ?: 0L) + 1L
        hourlyCounts[localDateTime.hour]++
      }
    }

    val sortedAllDates = allDates.sorted()
    val firstAllTimeDate = sortedAllDates.first()

    var longestStreak = 0
    var currentRun = 0
    var previousDate: LocalDate? = null
    for (date in sortedAllDates) {
      if (previousDate != null && date.toEpochDays() == previousDate.toEpochDays() + 1L) {
        currentRun++
      } else {
        currentRun = 1
      }
      if (currentRun > longestStreak) {
        longestStreak = currentRun
      }
      previousDate = date
    }

    val yesterday = today.minus(1, DateTimeUnit.DAY)
    val currentStreak = calculateCurrentStreak(allDates, today, yesterday)

    val effectiveStart =
      minOf(
        if (windowStartDate == null) firstAllTimeDate else maxOf(windowStartDate, firstAllTimeDate),
        today,
      )
    val spanDays = (today.toEpochDays() - effectiveStart.toEpochDays() + 1L).coerceAtLeast(1L)
    val dailyAverage =
      if (periodReadCount == 0L) 0.0 else periodReadCount.toDouble() / spanDays.toDouble()

    val readingTrends =
      dailyCounts.entries
        .sortedByDescending { it.key }
        .map { ReadingTrend(date = it.key.toString(), count = it.value) }
        .toImmutableList()

    val hourlyActivity =
      (0..23)
        .map { hour -> HourlyReadingActivity(hour = hour, count = hourlyCounts[hour]) }
        .toImmutableList()

    val peakHour = if (periodReadCount == 0L) null else (0..23).maxBy { hourlyCounts[it] }

    return ReadingStatistics(
      totalReadCount = periodReadCount,
      dailyAverage = dailyAverage,
      currentStreakDays = currentStreak,
      longestStreakDays = longestStreak,
      readTodayCount = readTodayCount,
      activeDaysCount = dailyCounts.size,
      hasAnyHistory = true,
      firstReadingDate = firstAllTimeDate.toString(),
      topFeeds = topFeeds.toImmutableList(),
      readingTrends = readingTrends,
      hourlyActivity = hourlyActivity,
      peakHour = peakHour,
    )
  }

  fun calculateFromAggregates(
    distinctDatesAsc: List<LocalDate>,
    dailyCounts: Map<LocalDate, Long>,
    hourlyCounts: LongArray,
    readTodayCount: Long,
    topFeeds: List<FeedReadCount>,
    period: StatisticsPeriod,
    now: Instant,
    timeZone: TimeZone,
  ): ReadingStatistics {
    if (distinctDatesAsc.isEmpty()) {
      return ReadingStatistics(
        totalReadCount = 0L,
        dailyAverage = 0.0,
        currentStreakDays = 0,
        longestStreakDays = 0,
        readTodayCount = 0L,
        activeDaysCount = 0,
        hasAnyHistory = false,
        firstReadingDate = null,
        topFeeds = persistentListOf(),
        readingTrends = persistentListOf(),
        hourlyActivity =
          (0..23).map { HourlyReadingActivity(hour = it, count = 0L) }.toImmutableList(),
        peakHour = null,
      )
    }

    val today = now.toLocalDateTime(timeZone).date
    val windowStartDate = periodStartDate(period, today)
    val allDates = distinctDatesAsc.toHashSet()
    val firstAllTimeDate = distinctDatesAsc.first()
    val periodReadCount = dailyCounts.values.sum()

    var longestStreak = 0
    var currentRun = 0
    var previousDate: LocalDate? = null
    for (date in distinctDatesAsc) {
      if (previousDate != null && date.toEpochDays() == previousDate.toEpochDays() + 1L) {
        currentRun++
      } else {
        currentRun = 1
      }
      if (currentRun > longestStreak) {
        longestStreak = currentRun
      }
      previousDate = date
    }

    val yesterday = today.minus(1, DateTimeUnit.DAY)
    val currentStreak = calculateCurrentStreak(allDates, today, yesterday)

    val effectiveStart =
      minOf(
        if (windowStartDate == null) firstAllTimeDate else maxOf(windowStartDate, firstAllTimeDate),
        today,
      )
    val spanDays = (today.toEpochDays() - effectiveStart.toEpochDays() + 1L).coerceAtLeast(1L)
    val dailyAverage =
      if (periodReadCount == 0L) 0.0 else periodReadCount.toDouble() / spanDays.toDouble()

    val readingTrends =
      dailyCounts.entries
        .sortedByDescending { it.key }
        .map { ReadingTrend(date = it.key.toString(), count = it.value) }
        .toImmutableList()

    val hourlyActivity =
      (0..23)
        .map { hour ->
          HourlyReadingActivity(hour = hour, count = hourlyCounts.getOrElse(hour) { 0L })
        }
        .toImmutableList()

    val peakHour =
      if (periodReadCount == 0L) null else (0..23).maxBy { hourlyCounts.getOrElse(it) { 0L } }

    return ReadingStatistics(
      totalReadCount = periodReadCount,
      dailyAverage = dailyAverage,
      currentStreakDays = currentStreak,
      longestStreakDays = longestStreak,
      readTodayCount = readTodayCount,
      activeDaysCount = dailyCounts.size,
      hasAnyHistory = true,
      firstReadingDate = firstAllTimeDate.toString(),
      topFeeds = topFeeds.toImmutableList(),
      readingTrends = readingTrends,
      hourlyActivity = hourlyActivity,
      peakHour = peakHour,
    )
  }

  fun calculateProgressSummaryFromDates(
    distinctDatesAsc: List<LocalDate>,
    readTodayCount: Long,
    now: Instant,
    timeZone: TimeZone,
  ): ReadingProgressSummary {
    if (distinctDatesAsc.isEmpty()) return ReadingProgressSummary()

    val today = now.toLocalDateTime(timeZone).date
    val yesterday = today.minus(1, DateTimeUnit.DAY)
    val allDates = distinctDatesAsc.toHashSet()

    return ReadingProgressSummary(
      readTodayCount = readTodayCount,
      currentStreakDays = calculateCurrentStreak(allDates, today, yesterday),
    )
  }

  fun calculateProgressSummary(
    allReadTimestamps: List<Instant>,
    now: Instant,
    timeZone: TimeZone,
  ): ReadingProgressSummary {
    if (allReadTimestamps.isEmpty()) return ReadingProgressSummary()

    val today = now.toLocalDateTime(timeZone).date
    val yesterday = today.minus(1, DateTimeUnit.DAY)
    val allDates = HashSet<LocalDate>()
    var readTodayCount = 0L

    for (ts in allReadTimestamps) {
      val date = ts.toLocalDateTime(timeZone).date
      allDates.add(date)
      if (date == today) {
        readTodayCount++
      }
    }

    return ReadingProgressSummary(
      readTodayCount = readTodayCount,
      currentStreakDays = calculateCurrentStreak(allDates, today, yesterday),
    )
  }

  private fun calculateCurrentStreak(
    allDates: Set<LocalDate>,
    today: LocalDate,
    yesterday: LocalDate,
  ): Int {
    var streakCursor =
      when {
        today in allDates -> today
        yesterday in allDates -> yesterday
        else -> null
      }
    var currentStreak = 0
    while (streakCursor != null && streakCursor in allDates) {
      currentStreak++
      streakCursor = streakCursor.minus(1, DateTimeUnit.DAY)
    }
    return currentStreak
  }
}
