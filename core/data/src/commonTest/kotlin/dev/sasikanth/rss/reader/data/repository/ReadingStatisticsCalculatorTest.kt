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
import dev.sasikanth.rss.reader.core.model.local.StatisticsPeriod
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

class ReadingStatisticsCalculatorTest {

  private val utc = TimeZone.UTC

  @Test
  fun emptyTimestampsReturnsEmptyStatistics() {
    val now = Instant.parse("2026-12-08T12:00:00Z")
    val stats =
      ReadingStatisticsCalculator.calculate(
        allReadTimestamps = emptyList(),
        topFeeds = emptyList(),
        period = StatisticsPeriod.SIX_MONTHS,
        now = now,
        timeZone = utc,
      )

    assertFalse(stats.hasAnyHistory)
    assertEquals(0L, stats.totalReadCount)
    assertEquals(0.0, stats.dailyAverage)
    assertEquals(0, stats.currentStreakDays)
    assertEquals(0, stats.longestStreakDays)
    assertEquals(0L, stats.readTodayCount)
    assertEquals(0, stats.activeDaysCount)
    assertNull(stats.firstReadingDate)
    assertNull(stats.peakHour)
    assertEquals(24, stats.hourlyActivity.size)
    assertTrue(stats.hourlyActivity.all { it.count == 0L })
  }

  @Test
  fun currentStreakActiveTodayCountsConsecutiveDays() {
    val now = Instant.parse("2026-12-08T15:00:00Z")
    val timestamps =
      listOf(
        Instant.parse("2026-12-06T09:00:00Z"),
        Instant.parse("2026-12-07T10:00:00Z"),
        Instant.parse("2026-12-08T08:00:00Z"),
        Instant.parse("2026-12-08T14:00:00Z"),
      )

    val stats =
      ReadingStatisticsCalculator.calculate(
        allReadTimestamps = timestamps,
        topFeeds = emptyList(),
        period = StatisticsPeriod.WEEK,
        now = now,
        timeZone = utc,
      )

    assertTrue(stats.hasAnyHistory)
    assertEquals(3, stats.currentStreakDays)
    assertEquals(3, stats.longestStreakDays)
    assertEquals(2L, stats.readTodayCount)
    assertEquals(4L, stats.totalReadCount)
    assertEquals(3, stats.activeDaysCount)
  }

  @Test
  fun currentStreakEndingYesterdayIsPreserved() {
    val now = Instant.parse("2026-12-08T15:00:00Z")
    val timestamps =
      listOf(
        Instant.parse("2026-12-04T09:00:00Z"),
        Instant.parse("2026-12-05T09:00:00Z"),
        Instant.parse("2026-12-06T09:00:00Z"),
        Instant.parse("2026-12-07T09:00:00Z"),
      )

    val stats =
      ReadingStatisticsCalculator.calculate(
        allReadTimestamps = timestamps,
        topFeeds = emptyList(),
        period = StatisticsPeriod.MONTH,
        now = now,
        timeZone = utc,
      )

    assertEquals(4, stats.currentStreakDays)
    assertEquals(4, stats.longestStreakDays)
    assertEquals(0L, stats.readTodayCount)
  }

  @Test
  fun brokenStreakKeepsLongestAllTimeStreak() {
    val now = Instant.parse("2026-12-08T15:00:00Z")
    val timestamps =
      listOf(
        Instant.parse("2026-11-01T10:00:00Z"),
        Instant.parse("2026-11-02T10:00:00Z"),
        Instant.parse("2026-11-03T10:00:00Z"),
        Instant.parse("2026-11-04T10:00:00Z"),
        Instant.parse("2026-11-05T10:00:00Z"),
        // Gap until 2026-12-05
        Instant.parse("2026-12-05T10:00:00Z"),
      )

    val stats =
      ReadingStatisticsCalculator.calculate(
        allReadTimestamps = timestamps,
        topFeeds = emptyList(),
        period = StatisticsPeriod.ALL_TIME,
        now = now,
        timeZone = utc,
      )

    assertEquals(0, stats.currentStreakDays)
    assertEquals(5, stats.longestStreakDays)
    assertEquals("2026-11-01", stats.firstReadingDate)
  }

  @Test
  fun periodFilteringFiltersCountsWhileKeepingAllTimeStreaks() {
    val now = Instant.parse("2026-12-08T15:00:00Z")
    val timestamps =
      listOf(
        Instant.parse("2026-10-01T10:00:00Z"),
        Instant.parse("2026-10-02T10:00:00Z"),
        Instant.parse("2026-10-03T10:00:00Z"),
        Instant.parse("2026-10-04T10:00:00Z"),
        Instant.parse("2026-12-07T08:00:00Z"),
        Instant.parse("2026-12-08T08:00:00Z"),
      )
    val feeds =
      listOf(
        FeedReadCount(
          feedId = "f1",
          feedName = "Feed 1",
          feedIcon = "",
          homepageLink = "",
          showFeedFavIcon = true,
          readCount = 2L,
        )
      )

    val weekStats =
      ReadingStatisticsCalculator.calculate(
        allReadTimestamps = timestamps,
        topFeeds = feeds,
        period = StatisticsPeriod.WEEK,
        now = now,
        timeZone = utc,
      )

    assertEquals(2L, weekStats.totalReadCount)
    assertEquals(2, weekStats.activeDaysCount)
    assertEquals(2, weekStats.readingTrends.size)
    assertEquals(2, weekStats.currentStreakDays)
    assertEquals(4, weekStats.longestStreakDays)
    assertEquals(1, weekStats.topFeeds.size)
    assertEquals(2L, weekStats.hourlyActivity[8].count)
    assertEquals(0L, weekStats.hourlyActivity[10].count)

    val allTimeStats =
      ReadingStatisticsCalculator.calculate(
        allReadTimestamps = timestamps,
        topFeeds = feeds,
        period = StatisticsPeriod.ALL_TIME,
        now = now,
        timeZone = utc,
      )

    assertEquals(6L, allTimeStats.totalReadCount)
    assertEquals(6, allTimeStats.activeDaysCount)
  }

  @Test
  fun dailyAverageUsesActualSpanForNewUsersAndWindowForOlderUsers() {
    val now = Instant.parse("2026-12-08T15:00:00Z")

    // New user with 2 days of history viewed over 6 months -> divide by 2 days
    val newUserTimestamps =
      listOf(
        Instant.parse("2026-12-07T10:00:00Z"),
        Instant.parse("2026-12-07T12:00:00Z"),
        Instant.parse("2026-12-08T10:00:00Z"),
        Instant.parse("2026-12-08T12:00:00Z"),
        Instant.parse("2026-12-08T14:00:00Z"),
      )
    val newUserStats =
      ReadingStatisticsCalculator.calculate(
        allReadTimestamps = newUserTimestamps,
        topFeeds = emptyList(),
        period = StatisticsPeriod.SIX_MONTHS,
        now = now,
        timeZone = utc,
      )
    assertEquals(2.5, newUserStats.dailyAverage, 0.001)

    // Older user (first read months ago) viewed in WEEK (7 days) -> divide by 7
    val olderUserTimestamps =
      listOf(
        Instant.parse("2026-09-01T10:00:00Z"),
        Instant.parse("2026-12-08T10:00:00Z"),
        Instant.parse("2026-12-08T11:00:00Z"),
        Instant.parse("2026-12-08T12:00:00Z"),
        Instant.parse("2026-12-08T13:00:00Z"),
        Instant.parse("2026-12-08T14:00:00Z"),
        Instant.parse("2026-12-08T14:30:00Z"),
        Instant.parse("2026-12-08T14:45:00Z"),
      )
    val olderUserWeekStats =
      ReadingStatisticsCalculator.calculate(
        allReadTimestamps = olderUserTimestamps,
        topFeeds = emptyList(),
        period = StatisticsPeriod.WEEK,
        now = now,
        timeZone = utc,
      )
    assertEquals(7L, olderUserWeekStats.totalReadCount)
    assertEquals(1.0, olderUserWeekStats.dailyAverage, 0.001)
  }

  @Test
  fun hourlyActivityRespectsTimeZoneAndPicksEarliestPeakOnTie() {
    val kolkata = TimeZone.of("Asia/Kolkata") // UTC+05:30
    val now = Instant.parse("2026-12-08T18:00:00Z") // 23:30 IST on 2026-12-08
    val timestamps =
      listOf(
        // 04:00 UTC = 09:30 IST
        Instant.parse("2026-12-08T04:00:00Z"),
        Instant.parse("2026-12-08T04:10:00Z"),
        // 15:00 UTC = 20:30 IST
        Instant.parse("2026-12-08T15:00:00Z"),
        Instant.parse("2026-12-08T15:15:00Z"),
      )

    val stats =
      ReadingStatisticsCalculator.calculate(
        allReadTimestamps = timestamps,
        topFeeds = emptyList(),
        period = StatisticsPeriod.WEEK,
        now = now,
        timeZone = kolkata,
      )

    assertEquals(2L, stats.hourlyActivity[9].count)
    assertEquals(2L, stats.hourlyActivity[20].count)
    assertEquals(9, stats.peakHour)
  }

  @Test
  fun calculateProgressSummaryMatchesStreakAndTodayCount() {
    val now = Instant.parse("2026-12-08T15:00:00Z")

    val emptySummary =
      ReadingStatisticsCalculator.calculateProgressSummary(
        allReadTimestamps = emptyList(),
        now = now,
        timeZone = utc,
      )
    assertEquals(0L, emptySummary.readTodayCount)
    assertEquals(0, emptySummary.currentStreakDays)

    val activeToday =
      ReadingStatisticsCalculator.calculateProgressSummary(
        allReadTimestamps =
          listOf(
            Instant.parse("2026-12-06T10:00:00Z"),
            Instant.parse("2026-12-07T10:00:00Z"),
            Instant.parse("2026-12-08T09:00:00Z"),
            Instant.parse("2026-12-08T12:00:00Z"),
          ),
        now = now,
        timeZone = utc,
      )
    assertEquals(2L, activeToday.readTodayCount)
    assertEquals(3, activeToday.currentStreakDays)

    val yesterdayStreak =
      ReadingStatisticsCalculator.calculateProgressSummary(
        allReadTimestamps =
          listOf(Instant.parse("2026-12-06T10:00:00Z"), Instant.parse("2026-12-07T10:00:00Z")),
        now = now,
        timeZone = utc,
      )
    assertEquals(0L, yesterdayStreak.readTodayCount)
    assertEquals(2, yesterdayStreak.currentStreakDays)

    val brokenStreak =
      ReadingStatisticsCalculator.calculateProgressSummary(
        allReadTimestamps =
          listOf(Instant.parse("2026-12-04T10:00:00Z"), Instant.parse("2026-12-05T10:00:00Z")),
        now = now,
        timeZone = utc,
      )
    assertEquals(0L, brokenStreak.readTodayCount)
    assertEquals(0, brokenStreak.currentStreakDays)
  }
}
