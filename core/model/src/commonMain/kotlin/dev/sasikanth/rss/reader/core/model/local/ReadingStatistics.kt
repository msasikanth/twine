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
import kotlinx.collections.immutable.ImmutableList

@Immutable
enum class StatisticsPeriod {
  WEEK,
  MONTH,
  SIX_MONTHS,
  YEAR,
  ALL_TIME,
}

@Immutable
data class FeedReadCount(
  val feedId: String,
  val feedName: String,
  val feedIcon: String,
  val homepageLink: String,
  val showFeedFavIcon: Boolean,
  val readCount: Long,
)

@Immutable data class ReadingTrend(val date: String, val count: Long)

@Immutable data class HourlyReadingActivity(val hour: Int, val count: Long)

@Immutable
data class ReadingProgressSummary(
  val readTodayCount: Long = 0L,
  val currentStreakDays: Int = 0,
  val dailyReadingGoal: Int = 0,
) {
  val hasGoal: Boolean
    get() = dailyReadingGoal > 0

  val isGoalReached: Boolean
    get() = hasGoal && readTodayCount >= dailyReadingGoal

  val hasAnyActivity: Boolean
    get() = hasGoal || currentStreakDays > 0 || readTodayCount > 0L
}

@Immutable
data class ReadingStatistics(
  val totalReadCount: Long,
  val dailyAverage: Double,
  val currentStreakDays: Int,
  val longestStreakDays: Int,
  val readTodayCount: Long,
  val activeDaysCount: Int,
  val hasAnyHistory: Boolean,
  val firstReadingDate: String?,
  val topFeeds: ImmutableList<FeedReadCount>,
  val readingTrends: ImmutableList<ReadingTrend>,
  val hourlyActivity: ImmutableList<HourlyReadingActivity>,
  val peakHour: Int?,
)
