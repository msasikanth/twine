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

import app.cash.sqldelight.coroutines.asFlow
import dev.sasikanth.rss.reader.core.model.local.FeedReadCount
import dev.sasikanth.rss.reader.core.model.local.ReadingProgressSummary
import dev.sasikanth.rss.reader.core.model.local.ReadingStatistics
import dev.sasikanth.rss.reader.core.model.local.StatisticsPeriod
import dev.sasikanth.rss.reader.data.database.ReadingHistoryQueries
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class ReadingHistoryRepository(
  private val readingHistoryQueries: ReadingHistoryQueries,
  private val dispatchersProvider: DispatchersProvider,
) {

  private fun <T> Flow<T>.throttleLeading(window: Duration): Flow<T> = channelFlow {
    conflate().collect { value ->
      send(value)
      delay(window)
    }
  }

  fun getReadingStatistics(period: StatisticsPeriod): Flow<ReadingStatistics> {
    return readingHistoryQueries
      .readingStatisticsInvalidation()
      .asFlow()
      .throttleLeading(STATS_DEBOUNCE)
      .map {
        withContext(dispatchersProvider.databaseRead) {
          val timeZone = TimeZone.currentSystemDefault()
          val now = Clock.System.now()
          val startInstant = ReadingStatisticsCalculator.periodStartInstant(period, now, timeZone)

          val distinctDates =
            readingHistoryQueries.distinctReadLocalDatesAsc().executeAsList().mapNotNull {
              runCatching { LocalDate.parse(it) }.getOrNull()
            }

          val readToday = readingHistoryQueries.readTodayCount().executeAsOne()

          val dailyCounts =
            if (startInstant == null) {
              buildMap {
                readingHistoryQueries.dailyReadCountsAll().executeAsList().forEach { row ->
                  val date = runCatching { LocalDate.parse(row.readDate) }.getOrNull()
                  if (date != null) put(date, row.readCount)
                }
              }
            } else {
              buildMap {
                readingHistoryQueries
                  .dailyReadCountsInRange(startDate = startInstant)
                  .executeAsList()
                  .forEach { row ->
                    val date = runCatching { LocalDate.parse(row.readDate) }.getOrNull()
                    if (date != null) put(date, row.readCount)
                  }
              }
            }

          val hourlyCounts =
            LongArray(24).also { arr ->
              if (startInstant == null) {
                readingHistoryQueries.hourlyReadCountsAll().executeAsList().forEach { row ->
                  val hour = row.readHour?.toInt()
                  if (hour != null && hour in 0..23) arr[hour] = row.readCount
                }
              } else {
                readingHistoryQueries
                  .hourlyReadCountsInRange(startDate = startInstant)
                  .executeAsList()
                  .forEach { row ->
                    val hour = row.readHour?.toInt()
                    if (hour != null && hour in 0..23) arr[hour] = row.readCount
                  }
              }
            }

          val topFeeds =
            if (startInstant == null) {
              readingHistoryQueries.readPostsByFeed().executeAsList().map {
                FeedReadCount(
                  feedId = it.feedId,
                  feedName = it.feedName,
                  feedIcon = it.feedIcon,
                  homepageLink = it.feedHomepageLink,
                  showFeedFavIcon = it.showFeedFavIcon,
                  readCount = it.readCount,
                )
              }
            } else {
              readingHistoryQueries.readPostsByFeedSince(startInstant).executeAsList().map {
                FeedReadCount(
                  feedId = it.feedId,
                  feedName = it.feedName,
                  feedIcon = it.feedIcon,
                  homepageLink = it.feedHomepageLink,
                  showFeedFavIcon = it.showFeedFavIcon,
                  readCount = it.readCount,
                )
              }
            }

          ReadingStatisticsCalculator.calculateFromAggregates(
            distinctDatesAsc = distinctDates,
            dailyCounts = dailyCounts,
            hourlyCounts = hourlyCounts,
            readTodayCount = readToday,
            topFeeds = topFeeds,
            period = period,
            now = now,
            timeZone = timeZone,
          )
        }
      }
      .flowOn(dispatchersProvider.default)
  }

  fun observeReadingProgress(): Flow<ReadingProgressSummary> {
    return readingHistoryQueries
      .totalReadPostsCount()
      .asFlow()
      .throttleLeading(STATS_DEBOUNCE)
      .map {
        withContext(dispatchersProvider.databaseRead) {
          val timeZone = TimeZone.currentSystemDefault()
          val now = Clock.System.now()
          val distinctDates =
            readingHistoryQueries.distinctReadLocalDatesAsc().executeAsList().mapNotNull {
              runCatching { LocalDate.parse(it) }.getOrNull()
            }
          val readToday = readingHistoryQueries.readTodayCount().executeAsOne()

          ReadingStatisticsCalculator.calculateProgressSummaryFromDates(
            distinctDatesAsc = distinctDates,
            readTodayCount = readToday,
            now = now,
            timeZone = timeZone,
          )
        }
      }
      .flowOn(dispatchersProvider.default)
      .distinctUntilChanged()
  }

  private companion object {
    val STATS_DEBOUNCE = 500.milliseconds
  }
}
