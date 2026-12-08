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
import app.cash.sqldelight.coroutines.mapToList
import dev.sasikanth.rss.reader.core.model.local.FeedReadCount
import dev.sasikanth.rss.reader.core.model.local.ReadingProgressSummary
import dev.sasikanth.rss.reader.core.model.local.ReadingStatistics
import dev.sasikanth.rss.reader.core.model.local.StatisticsPeriod
import dev.sasikanth.rss.reader.data.database.ReadingHistoryQueries
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class ReadingHistoryRepository(
  private val readingHistoryQueries: ReadingHistoryQueries,
  private val dispatchersProvider: DispatchersProvider,
) {

  fun getReadingStatistics(period: StatisticsPeriod): Flow<ReadingStatistics> {
    val timeZone = TimeZone.currentSystemDefault()
    val startInstant =
      ReadingStatisticsCalculator.periodStartInstant(period, Clock.System.now(), timeZone)
    val timestampsFlow =
      readingHistoryQueries.allReadTimestamps().asFlow().mapToList(dispatchersProvider.databaseRead)
    val topFeedsFlow =
      if (startInstant == null) {
        readingHistoryQueries
          .readPostsByFeed()
          .asFlow()
          .mapToList(dispatchersProvider.databaseRead)
          .map { rows ->
            rows.map {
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
      } else {
        readingHistoryQueries
          .readPostsByFeedSince(startInstant)
          .asFlow()
          .mapToList(dispatchersProvider.databaseRead)
          .map { rows ->
            rows.map {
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
      }

    return combine(timestampsFlow, topFeedsFlow) { timestamps, topFeeds ->
      ReadingStatisticsCalculator.calculate(
        allReadTimestamps = timestamps,
        topFeeds = topFeeds,
        period = period,
        now = Clock.System.now(),
        timeZone = timeZone,
      )
    }
  }

  fun observeReadingProgress(): Flow<ReadingProgressSummary> {
    return readingHistoryQueries
      .allReadTimestamps()
      .asFlow()
      .mapToList(dispatchersProvider.databaseRead)
      .map { timestamps ->
        ReadingStatisticsCalculator.calculateProgressSummary(
          allReadTimestamps = timestamps,
          now = Clock.System.now(),
          timeZone = TimeZone.currentSystemDefault(),
        )
      }
      .distinctUntilChanged()
  }
}
