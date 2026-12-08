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
package dev.sasikanth.rss.reader.statistics.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.components.SimpleTopAppBar
import dev.sasikanth.rss.reader.core.model.local.FeedReadCount
import dev.sasikanth.rss.reader.core.model.local.HourlyReadingActivity
import dev.sasikanth.rss.reader.core.model.local.ReadingStatistics
import dev.sasikanth.rss.reader.core.model.local.ReadingTrend
import dev.sasikanth.rss.reader.core.model.local.StatisticsPeriod
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.DataUsageRoundedFilled
import dev.sasikanth.rss.reader.resources.icons.Menu
import dev.sasikanth.rss.reader.resources.icons.MenuOpen
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.statistics.StatisticsEvent
import dev.sasikanth.rss.reader.statistics.StatisticsState
import dev.sasikanth.rss.reader.statistics.StatisticsViewModel
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.utils.restrictContentWidth
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.insights
import twine.shared.generated.resources.moreMenuOptions
import twine.shared.generated.resources.statisticsNoData
import twine.shared.generated.resources.statisticsNoDataForPeriod
import twine.shared.generated.resources.statisticsNoDataSubtitle

@Composable
internal fun StatisticsScreen(
  viewModel: StatisticsViewModel,
  goBack: () -> Unit,
  modifier: Modifier = Modifier,
  useMenuIcon: Boolean = false,
  isDrawerOpen: Boolean = false,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()

  StatisticsContent(
    state = state,
    dispatch = viewModel::dispatch,
    goBack = goBack,
    modifier = modifier,
    useMenuIcon = useMenuIcon,
    isDrawerOpen = isDrawerOpen,
  )
}

@Composable
private fun StatisticsContent(
  state: StatisticsState,
  dispatch: (StatisticsEvent) -> Unit,
  goBack: () -> Unit,
  modifier: Modifier = Modifier,
  useMenuIcon: Boolean = false,
  isDrawerOpen: Boolean = false,
) {
  val layoutDirection = LocalLayoutDirection.current
  var showGoalSheet by remember { mutableStateOf(false) }

  if (showGoalSheet) {
    DailyReadingGoalSheet(
      currentGoal = state.dailyReadingGoal,
      onSaveGoal = { goal -> dispatch(StatisticsEvent.UpdateDailyReadingGoal(goal)) },
      onClearGoal = { dispatch(StatisticsEvent.UpdateDailyReadingGoal(0)) },
      onDismiss = { showGoalSheet = false },
    )
  }

  Scaffold(
    modifier = modifier,
    topBar = {
      SimpleTopAppBar(
        title = stringResource(Res.string.insights),
        onBackClick = goBack,
        navigationIcon =
          when {
            !useMenuIcon -> TwineIcons.ArrowBack
            isDrawerOpen -> TwineIcons.MenuOpen
            else -> TwineIcons.Menu
          },
        navigationIconLabel =
          stringResource(if (useMenuIcon) Res.string.moreMenuOptions else Res.string.buttonGoBack),
      )
    },
    content = { padding ->
      if (state.isLoading) {
        Box(
          modifier = Modifier.fillMaxSize().padding(padding),
          contentAlignment = Alignment.Center,
        ) {
          CircularProgressIndicator()
        }
      } else {
        val statistics = state.statistics
        val listState = rememberLazyListState()

        if (statistics == null || !statistics.hasAnyHistory) {
          EmptyStatisticsState(
            modifier = Modifier.restrictContentWidth().padding(padding).padding(horizontal = 24.dp)
          )
        } else {
          LazyColumn(
            state = listState,
            modifier =
              Modifier.restrictContentWidth()
                .padding(top = padding.calculateTopPadding())
                .edgeToEdgeBottomFade(scrollableState = listState),
            contentPadding =
              PaddingValues(
                start = padding.calculateStartPadding(layoutDirection),
                top = 8.dp,
                end = padding.calculateEndPadding(layoutDirection),
                bottom = padding.calculateBottomPadding() + 80.dp,
              ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
          ) {
            item(key = "period-selector") {
              StatisticsPeriodSelector(
                selectedPeriod = state.selectedPeriod,
                onSelectPeriod = { period -> dispatch(StatisticsEvent.SelectPeriod(period)) },
              )
            }

            item(key = "overview-bento") {
              OverviewBentoGrid(
                statistics = statistics,
                modifier = Modifier.padding(horizontal = 24.dp),
              )
            }

            item(key = "daily-goal") {
              DailyReadingGoalCard(
                readTodayCount = statistics.readTodayCount,
                dailyReadingGoal = state.dailyReadingGoal,
                onEditClick = { showGoalSheet = true },
                modifier = Modifier.padding(horizontal = 24.dp),
              )
            }

            if (statistics.totalReadCount == 0L) {
              item(key = "empty-period") {
                StatisticsCard(modifier = Modifier.padding(horizontal = 24.dp)) {
                  Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    Text(
                      text = stringResource(Res.string.statisticsNoDataForPeriod),
                      style = MaterialTheme.typography.bodyLarge,
                      color = AppTheme.colorScheme.onSurfaceVariant,
                      textAlign = TextAlign.Center,
                    )
                  }
                }
              }
            } else {
              item(key = "reading-activity") {
                ReadingActivityCard(
                  period = state.selectedPeriod,
                  readingTrends = statistics.readingTrends,
                  firstReadingDate = statistics.firstReadingDate,
                  modifier = Modifier.padding(horizontal = 24.dp),
                )
              }

              item(key = "active-hours") {
                ActiveHoursCard(
                  period = state.selectedPeriod,
                  hourlyActivity = statistics.hourlyActivity,
                  peakHour = statistics.peakHour,
                  modifier = Modifier.padding(horizontal = 24.dp),
                )
              }

              if (statistics.topFeeds.isNotEmpty()) {
                item(key = "top-feeds") {
                  TopFeedsCard(
                    period = state.selectedPeriod,
                    topFeeds = statistics.topFeeds,
                    modifier = Modifier.padding(horizontal = 24.dp),
                  )
                }
              }
            }
          }
        }
      }
    },
    containerColor = Color.Transparent,
    contentColor = Color.Unspecified,
  )
}

@Composable
private fun EmptyStatisticsState(modifier: Modifier = Modifier) {
  val colorScheme = AppTheme.colorScheme
  Box(modifier = modifier, contentAlignment = Alignment.Center) {
    StatisticsCard {
      Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(
          modifier =
            Modifier.requiredSize(56.dp).clip(CircleShape).background(colorScheme.primaryContainer),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = TwineIcons.DataUsageRoundedFilled,
            contentDescription = null,
            tint = colorScheme.onPrimaryContainer,
            modifier = Modifier.requiredSize(28.dp),
          )
        }

        Spacer(modifier = Modifier.height(4.dp))

        Text(
          text = stringResource(Res.string.statisticsNoData),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = colorScheme.onSurface,
          textAlign = TextAlign.Center,
        )

        Text(
          text = stringResource(Res.string.statisticsNoDataSubtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
      }
    }
  }
}

@Preview(locale = "en")
@Composable
private fun StatisticsPreview() {
  AppTheme(useDarkTheme = false) { StatisticsPreviewContent() }
}

@Preview(locale = "en")
@Composable
private fun StatisticsDarkPreview() {
  AppTheme(useDarkTheme = true) { StatisticsPreviewContent() }
}

@Composable
private fun StatisticsPreviewContent() {
  val mockHourly =
    (0..23)
      .map { hour ->
        val count =
          when (hour) {
            8 -> 14L
            9 -> 19L
            12 -> 8L
            18 -> 11L
            21 -> 24L
            22 -> 16L
            else -> (hour % 4).toLong()
          }
        HourlyReadingActivity(hour = hour, count = count)
      }
      .toImmutableList()

  val mockStatistics =
    ReadingStatistics(
      totalReadCount = 1250,
      dailyAverage = 6.9,
      currentStreakDays = 12,
      longestStreakDays = 28,
      readTodayCount = 7,
      activeDaysCount = 142,
      hasAnyHistory = true,
      firstReadingDate = "2025-11-01",
      topFeeds =
        persistentListOf(
          FeedReadCount(
            feedId = "1",
            feedName = "The Verge",
            feedIcon =
              "https://platform.theverge.com/wp-content/uploads/sites/2/2025/01/verge-rss-large_80b47e.png?w=150&h=150&crop=1",
            homepageLink = "https://www.theverge.com",
            showFeedFavIcon = true,
            readCount = 450,
          ),
          FeedReadCount(
            feedId = "2",
            feedName = "TechCrunch",
            feedIcon =
              "https://techcrunch.com/wp-content/uploads/2015/02/cropped-cropped-favicon-gradient.png?w=32",
            homepageLink = "https://techcrunch.com/",
            showFeedFavIcon = true,
            readCount = 320,
          ),
          FeedReadCount(
            feedId = "3",
            feedName = "WIRED",
            feedIcon = "https://icon.horse/icon/www.wired.com",
            homepageLink = "https://www.wired.com",
            showFeedFavIcon = true,
            readCount = 280,
          ),
          FeedReadCount(
            feedId = "4",
            feedName = "9to5Google",
            feedIcon =
              "https://9to5google.com/wp-content/uploads/sites/4/2017/03/favicon-bg-none-face-white.png?w=32",
            homepageLink = "https://9to5google.com/",
            showFeedFavIcon = true,
            readCount = 150,
          ),
          FeedReadCount(
            feedId = "5",
            feedName = "Android Authority",
            feedIcon = "https://icon.horse/icon/www.androidauthority.com",
            homepageLink = "https://www.androidauthority.com/",
            showFeedFavIcon = true,
            readCount = 120,
          ),
        ),
      readingTrends =
        persistentListOf(
          ReadingTrend(date = "2026-12-08", count = 7),
          ReadingTrend(date = "2026-12-07", count = 18),
          ReadingTrend(date = "2026-12-06", count = 15),
          ReadingTrend(date = "2026-12-05", count = 25),
          ReadingTrend(date = "2026-12-04", count = 10),
          ReadingTrend(date = "2026-12-03", count = 22),
          ReadingTrend(date = "2026-12-02", count = 14),
        ),
      hourlyActivity = mockHourly,
      peakHour = 21,
    )

  Box(modifier = Modifier.fillMaxSize().background(AppTheme.colorScheme.backdrop)) {
    StatisticsContent(
      state =
        StatisticsState(
          selectedPeriod = StatisticsPeriod.SIX_MONTHS,
          statistics = mockStatistics,
          dailyReadingGoal = 10,
          isLoading = false,
        ),
      dispatch = {},
      goBack = {},
    )
  }
}
