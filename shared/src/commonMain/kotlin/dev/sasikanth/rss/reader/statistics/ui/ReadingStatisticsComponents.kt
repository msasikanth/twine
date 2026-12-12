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

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.SelectablePillChip
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.core.model.local.FeedReadCount
import dev.sasikanth.rss.reader.core.model.local.HourlyReadingActivity
import dev.sasikanth.rss.reader.core.model.local.ReadingStatistics
import dev.sasikanth.rss.reader.core.model.local.ReadingTrend
import dev.sasikanth.rss.reader.core.model.local.StatisticsPeriod
import dev.sasikanth.rss.reader.resources.icons.CheckCircle
import dev.sasikanth.rss.reader.resources.icons.ModeHeat
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.utils.formatReadingTrendDate
import dev.sasikanth.rss.reader.utils.scrollOnMouseWheel
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlinx.collections.immutable.ImmutableList
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.statisticsActiveDays
import twine.shared.generated.resources.statisticsActiveHours
import twine.shared.generated.resources.statisticsAllTimeRecord
import twine.shared.generated.resources.statisticsArticlesCount
import twine.shared.generated.resources.statisticsArticlesRead
import twine.shared.generated.resources.statisticsBestStreak
import twine.shared.generated.resources.statisticsCurrentStreak
import twine.shared.generated.resources.statisticsDailyAverage
import twine.shared.generated.resources.statisticsDailyGoalEdit
import twine.shared.generated.resources.statisticsDailyGoalProgress
import twine.shared.generated.resources.statisticsDailyGoalReached
import twine.shared.generated.resources.statisticsDailyGoalSetButton
import twine.shared.generated.resources.statisticsDailyGoalSetPrompt
import twine.shared.generated.resources.statisticsDailyGoalTitle
import twine.shared.generated.resources.statisticsDays
import twine.shared.generated.resources.statisticsFirstPlace
import twine.shared.generated.resources.statisticsLess
import twine.shared.generated.resources.statisticsMore
import twine.shared.generated.resources.statisticsPeakHour
import twine.shared.generated.resources.statisticsPerDay
import twine.shared.generated.resources.statisticsPeriodAllTime
import twine.shared.generated.resources.statisticsPeriodMonth
import twine.shared.generated.resources.statisticsPeriodSixMonths
import twine.shared.generated.resources.statisticsPeriodWeek
import twine.shared.generated.resources.statisticsPeriodYear
import twine.shared.generated.resources.statisticsReadingActivity
import twine.shared.generated.resources.statisticsShowLess
import twine.shared.generated.resources.statisticsShowMore
import twine.shared.generated.resources.statisticsStreakKeepGoing
import twine.shared.generated.resources.statisticsStreakReadToday
import twine.shared.generated.resources.statisticsStreakStartToday
import twine.shared.generated.resources.statisticsTapToInspect
import twine.shared.generated.resources.statisticsYourTopFeeds

private val CardShape = SmoothRoundedCornerShape(24.dp)
private val BentoCardShape = SmoothRoundedCornerShape(20.dp)

@Composable
internal fun StatisticsCard(
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val baseModifier =
    modifier
      .fillMaxWidth()
      .clip(CardShape)
      .background(colorScheme.surfaceContainerLow)
      .border(1.dp, colorScheme.outlineVariant, CardShape)
      .let { if (onClick != null) it.clickable(onClick = onClick) else it }
      .padding(20.dp)

  Column(modifier = baseModifier, content = content)
}

@Composable
internal fun StatisticsPeriodSelector(
  selectedPeriod: StatisticsPeriod,
  onSelectPeriod: (StatisticsPeriod) -> Unit,
  modifier: Modifier = Modifier,
) {
  val listState = rememberLazyListState()
  LazyRow(
    state = listState,
    modifier = modifier.fillMaxWidth().scrollOnMouseWheel(listState),
    contentPadding = PaddingValues(horizontal = 24.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    items(items = StatisticsPeriod.entries, key = { it.name }) { period ->
      SelectablePillChip(
        selected = period == selectedPeriod,
        label = stringResource(period.labelResource()),
        onClick = { onSelectPeriod(period) },
      )
    }
  }
}

@Composable
internal fun OverviewBentoGrid(statistics: ReadingStatistics, modifier: Modifier = Modifier) {
  val readToday = statistics.readTodayCount > 0L
  val hasActiveStreak = statistics.currentStreakDays > 0
  val streakSubtitle =
    when {
      hasActiveStreak && readToday -> stringResource(Res.string.statisticsStreakReadToday)
      hasActiveStreak -> stringResource(Res.string.statisticsStreakKeepGoing)
      else -> stringResource(Res.string.statisticsStreakStartToday)
    }
  val activeDaysSubtitle =
    if (statistics.activeDaysCount > 0) {
      pluralStringResource(
        Res.plurals.statisticsActiveDays,
        statistics.activeDaysCount,
        statistics.activeDaysCount,
      )
    } else {
      null
    }

  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      BentoStatTile(
        label = stringResource(Res.string.statisticsArticlesRead),
        value = statistics.totalReadCount.toString(),
        subtitle = activeDaysSubtitle,
        modifier = Modifier.weight(1f),
      )
      BentoStatTile(
        label = stringResource(Res.string.statisticsDailyAverage),
        value = formatDailyAverage(statistics.dailyAverage),
        subtitle = stringResource(Res.string.statisticsPerDay),
        modifier = Modifier.weight(1f),
      )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      BentoStatTile(
        label = stringResource(Res.string.statisticsCurrentStreak),
        value =
          pluralStringResource(
            Res.plurals.statisticsDays,
            statistics.currentStreakDays,
            statistics.currentStreakDays,
          ),
        subtitle = streakSubtitle,
        highlighted = hasActiveStreak && readToday,
        valueLeadingIcon = TwineIcons.ModeHeat,
        modifier = Modifier.weight(1f),
      )
      BentoStatTile(
        label = stringResource(Res.string.statisticsBestStreak),
        value =
          pluralStringResource(
            Res.plurals.statisticsDays,
            statistics.longestStreakDays,
            statistics.longestStreakDays,
          ),
        subtitle = stringResource(Res.string.statisticsAllTimeRecord),
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun BentoStatTile(
  label: String,
  value: String,
  subtitle: String?,
  modifier: Modifier = Modifier,
  highlighted: Boolean = false,
  valueLeadingIcon: ImageVector? = null,
) {
  val colorScheme = AppTheme.colorScheme
  val borderColor =
    if (highlighted) colorScheme.primary.copy(alpha = 0.4f) else colorScheme.outlineVariant
  val valueColor = if (highlighted) colorScheme.primary else colorScheme.onSurface

  Column(
    modifier =
      modifier
        .clip(BentoCardShape)
        .background(colorScheme.surfaceContainerLow)
        .border(1.dp, borderColor, BentoCardShape)
        .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (valueLeadingIcon != null) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Icon(
          imageVector = valueLeadingIcon,
          contentDescription = null,
          tint = valueColor,
          modifier = Modifier.requiredSize(22.dp),
        )
        Text(
          text = value,
          style = MaterialTheme.typography.headlineMedium,
          fontWeight = FontWeight.SemiBold,
          color = valueColor,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    } else {
      Text(
        text = value,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.SemiBold,
        color = valueColor,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (!subtitle.isNullOrBlank()) {
      Text(
        text = subtitle,
        style = MaterialTheme.typography.labelSmall,
        color = if (highlighted) colorScheme.primary else colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
internal fun DailyReadingGoalCard(
  readTodayCount: Long,
  dailyReadingGoal: Int,
  onEditClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme

  if (dailyReadingGoal <= 0) {
    StatisticsCard(modifier = modifier, onClick = onEditClick) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = stringResource(Res.string.statisticsDailyGoalTitle),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.onSurface,
          )
          Text(
            text = stringResource(Res.string.statisticsDailyGoalSetPrompt),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
          )
        }

        TranslucentButton(
          text = stringResource(Res.string.statisticsDailyGoalSetButton),
          onClick = onEditClick,
        )
      }
    }
  } else {
    val progress = (readTodayCount.toFloat() / dailyReadingGoal.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(progress)
    val goalReached = readTodayCount >= dailyReadingGoal

    StatisticsCard(modifier = modifier, onClick = onEditClick) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = stringResource(Res.string.statisticsDailyGoalTitle),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = colorScheme.onSurface,
        )

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (goalReached) {
            Row(
              modifier =
                Modifier.clip(CircleShape)
                  .background(colorScheme.primaryContainer)
                  .padding(horizontal = 10.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                imageVector = TwineIcons.CheckCircle,
                contentDescription = null,
                tint = colorScheme.onPrimaryContainer,
                modifier = Modifier.requiredSize(14.dp),
              )
              Text(
                text = stringResource(Res.string.statisticsDailyGoalReached),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = colorScheme.onPrimaryContainer,
              )
            }
          }

          Text(
            text = stringResource(Res.string.statisticsDailyGoalEdit),
            style = MaterialTheme.typography.labelMedium,
            color = colorScheme.primary,
          )
        }
      }

      Spacer(modifier = Modifier.height(14.dp))

      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(10.dp)
            .clip(CircleShape)
            .background(colorScheme.surfaceContainerHighest)
      ) {
        if (animatedProgress > 0f) {
          Box(
            modifier =
              Modifier.fillMaxHeight()
                .fillMaxWidth(animatedProgress)
                .clip(CircleShape)
                .background(colorScheme.primary)
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text =
            stringResource(
              Res.string.statisticsDailyGoalProgress,
              readTodayCount.toInt(),
              dailyReadingGoal,
            ),
          style = MaterialTheme.typography.bodySmall,
          fontWeight = FontWeight.Medium,
          color = colorScheme.onSurface,
        )

        val percent = ((readTodayCount.toFloat() / dailyReadingGoal.toFloat()) * 100f).roundToInt()
        Text(
          text = "${percent.coerceAtMost(999)}%",
          style = MaterialTheme.typography.labelMedium,
          color = if (goalReached) colorScheme.primary else colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
internal fun ReadingActivityCard(
  period: StatisticsPeriod,
  readingTrends: ImmutableList<ReadingTrend>,
  firstReadingDate: String?,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val today = remember { Clock.System.todayIn(TimeZone.currentSystemDefault()) }
  var selectedDate by remember(period, readingTrends) { mutableStateOf<LocalDate?>(null) }

  val trendsMap =
    remember(readingTrends, today) {
      readingTrends.associate { trend ->
        val parsed = runCatching { LocalDate.parse(trend.date) }.getOrNull() ?: today
        parsed to trend.count
      }
    }

  StatisticsCard(modifier = modifier) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = stringResource(Res.string.statisticsReadingActivity),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = colorScheme.onSurface,
      )

      val inspected = selectedDate
      if (inspected != null) {
        val count = trendsMap[inspected] ?: 0L
        val countLabel =
          pluralStringResource(Res.plurals.statisticsArticlesCount, count.toInt(), count.toInt())
        Text(
          text = "${inspected.toString().formatReadingTrendDate()} · $countLabel",
          style = MaterialTheme.typography.labelMedium,
          color = colorScheme.primary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      } else {
        Text(
          text = stringResource(Res.string.statisticsTapToInspect),
          style = MaterialTheme.typography.labelSmall,
          color = colorScheme.onSurfaceVariant,
        )
      }
    }

    Spacer(modifier = Modifier.height(16.dp))

    if (period == StatisticsPeriod.WEEK || period == StatisticsPeriod.MONTH) {
      ReadingActivityBarChart(
        period = period,
        today = today,
        trendsMap = trendsMap,
        selectedDate = selectedDate,
        onSelectDate = { date -> selectedDate = if (selectedDate == date) null else date },
      )
    } else {
      ReadingHeatmap(
        period = period,
        today = today,
        firstReadingDate = firstReadingDate,
        trendsMap = trendsMap,
        selectedDate = selectedDate,
        onSelectDate = { date -> selectedDate = if (selectedDate == date) null else date },
      )
    }
  }
}

@Composable
private fun ReadingActivityBarChart(
  period: StatisticsPeriod,
  today: LocalDate,
  trendsMap: Map<LocalDate, Long>,
  selectedDate: LocalDate?,
  onSelectDate: (LocalDate) -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val daysCount = if (period == StatisticsPeriod.WEEK) 7 else 30
  val days =
    remember(daysCount, today) {
      (daysCount - 1 downTo 0).map { today.minus(it, DateTimeUnit.DAY) }
    }
  val maxCount =
    remember(days, trendsMap) { days.maxOfOrNull { trendsMap[it] ?: 0L }?.coerceAtLeast(1L) ?: 1L }
  val peakDate =
    remember(days, trendsMap) {
      days.maxByOrNull { trendsMap[it] ?: 0L }?.takeIf { (trendsMap[it] ?: 0L) > 0L }
    }

  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth().height(120.dp),
      horizontalArrangement =
        Arrangement.spacedBy(if (period == StatisticsPeriod.WEEK) 8.dp else 3.dp),
      verticalAlignment = Alignment.Bottom,
    ) {
      days.forEach { date ->
        val count = trendsMap[date] ?: 0L
        val targetFraction =
          if (count == 0L) 0f else (count.toFloat() / maxCount.toFloat()).coerceIn(0.08f, 1f)
        val animatedFraction by animateFloatAsState(targetFraction)
        val isSelected = selectedDate == date
        val isPeak = selectedDate == null && peakDate == date

        val barColor =
          when {
            count == 0L -> colorScheme.onSurface.copy(alpha = 0.08f)
            isSelected || isPeak -> colorScheme.primary
            selectedDate != null -> colorScheme.primary.copy(alpha = 0.25f)
            else -> colorScheme.primary.copy(alpha = 0.5f)
          }

        Box(
          modifier =
            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(6.dp)).clickable {
              onSelectDate(date)
            },
          contentAlignment = Alignment.BottomCenter,
        ) {
          if (count == 0L) {
            Box(
              modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(barColor)
            )
          } else {
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .fillMaxHeight(animatedFraction)
                  .clip(
                    RoundedCornerShape(
                      topStart = 4.dp,
                      topEnd = 4.dp,
                      bottomStart = 2.dp,
                      bottomEnd = 2.dp,
                    )
                  )
                  .background(barColor)
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    if (period == StatisticsPeriod.WEEK) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        days.forEach { date ->
          val label = date.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
          Text(
            modifier = Modifier.weight(1f),
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selectedDate == date) colorScheme.primary else colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1,
          )
        }
      }
    } else {
      val labelIndices = listOf(0, 9, 19, days.lastIndex)
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        labelIndices.forEach { idx ->
          val date = days[idx]
          val monthShort = date.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
          Text(
            text = "$monthShort ${date.day}",
            style = MaterialTheme.typography.labelSmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Composable
private fun ReadingHeatmap(
  period: StatisticsPeriod,
  today: LocalDate,
  firstReadingDate: String?,
  trendsMap: Map<LocalDate, Long>,
  selectedDate: LocalDate?,
  onSelectDate: (LocalDate) -> Unit,
) {
  val sixMonthsAgo = remember(today) { today.minus(6, DateTimeUnit.MONTH) }
  val rangeStart =
    remember(period, today, firstReadingDate) {
      when (period) {
        StatisticsPeriod.YEAR -> today.minus(1, DateTimeUnit.YEAR)
        StatisticsPeriod.ALL_TIME -> {
          val parsedFirst =
            firstReadingDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
          val twoYearsAgo = today.minus(2, DateTimeUnit.YEAR)
          when {
            parsedFirst == null -> sixMonthsAgo
            parsedFirst < twoYearsAgo -> twoYearsAgo
            parsedFirst > sixMonthsAgo -> sixMonthsAgo
            else -> parsedFirst
          }
        }
        else -> sixMonthsAgo
      }
    }
  val startDay =
    remember(rangeStart) {
      rangeStart.minus((rangeStart.dayOfWeek.ordinal + 1) % 7, DateTimeUnit.DAY)
    }
  val allDates =
    remember(startDay, today) {
      val dates = mutableListOf<LocalDate>()
      var currentDate = startDay
      while (currentDate <= today) {
        dates.add(currentDate)
        currentDate = currentDate.plus(1, DateTimeUnit.DAY)
      }
      dates
    }
  val weeks = remember(allDates) { allDates.chunked(7) }
  val monthLabels =
    remember(weeks) {
      val labels = mutableMapOf<Int, String>()
      weeks.forEachIndexed { index, week ->
        val firstDay = week.first()
        val prevMonth = weeks.getOrNull(index - 1)?.first()?.month
        val isMonthTransition = index > 0 && firstDay.month != prevMonth

        if (index == 0 || isMonthTransition) {
          val monthName =
            firstDay.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }

          if (index == 0) {
            val nextMonthTransitionIndex =
              weeks.indices.firstOrNull { i -> i > 0 && weeks[i].first().month != firstDay.month }
            if (nextMonthTransitionIndex == null || nextMonthTransitionIndex > 2) {
              labels[index] = monthName
            }
          } else {
            labels[index] = monthName
          }
        }
      }
      labels
    }

  val scrollState = rememberScrollState()

  Column(modifier = Modifier.fillMaxWidth()) {
    Row(modifier = Modifier.fillMaxWidth()) {
      Column(
        modifier = Modifier.padding(top = 24.dp, end = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        for (rowIdx in 0..6) {
          val dayLabel =
            when (rowIdx) {
              1 -> "M"
              3 -> "W"
              5 -> "F"
              else -> ""
            }
          Box(modifier = Modifier.height(12.dp), contentAlignment = Alignment.CenterStart) {
            if (dayLabel.isNotEmpty()) {
              Text(
                text = dayLabel,
                style = MaterialTheme.typography.labelSmall,
                color = AppTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }

      Column(
        modifier =
          Modifier.weight(1f)
            .scrollOnMouseWheel(scrollState)
            .horizontalScroll(scrollState, reverseScrolling = true)
      ) {
        Row(modifier = Modifier.height(16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          weeks.forEachIndexed { index, _ ->
            val monthName = monthLabels[index]
            Box(modifier = Modifier.width(12.dp)) {
              if (monthName != null) {
                Text(
                  modifier = Modifier.requiredWidth(40.dp),
                  text = monthName,
                  style = MaterialTheme.typography.labelSmall,
                  color = AppTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          weeks.forEach { week ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              week.forEach { date ->
                val count = trendsMap[date] ?: 0L
                HeatmapCell(
                  count = count,
                  isSelected = selectedDate == date,
                  onClick = { onSelectDate(date) },
                )
              }
            }
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(16.dp))

    HeatmapLegend()
  }
}

@Composable
private fun HeatmapCell(count: Long, isSelected: Boolean = false, onClick: (() -> Unit)? = null) {
  val colorScheme = AppTheme.colorScheme
  val color =
    when {
      count == 0L -> colorScheme.onSurface.copy(alpha = 0.08f)
      count < 3L -> colorScheme.primary.copy(alpha = 0.3f)
      count < 6L -> colorScheme.primary.copy(alpha = 0.5f)
      count < 10L -> colorScheme.primary.copy(alpha = 0.8f)
      else -> colorScheme.primary
    }
  val shape = RoundedCornerShape(3.dp)

  Box(
    modifier =
      Modifier.requiredSize(12.dp)
        .clip(shape)
        .background(color)
        .let { if (isSelected) it.border(1.5.dp, colorScheme.onSurface, shape) else it }
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
  )
}

@Composable
private fun HeatmapLegend(modifier: Modifier = Modifier) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.End,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = stringResource(Res.string.statisticsLess),
      style = MaterialTheme.typography.labelSmall,
      color = AppTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.width(4.dp))
    HeatmapCell(count = 0)
    Spacer(modifier = Modifier.width(2.dp))
    HeatmapCell(count = 2)
    Spacer(modifier = Modifier.width(2.dp))
    HeatmapCell(count = 5)
    Spacer(modifier = Modifier.width(2.dp))
    HeatmapCell(count = 8)
    Spacer(modifier = Modifier.width(2.dp))
    HeatmapCell(count = 12)
    Spacer(modifier = Modifier.width(4.dp))
    Text(
      text = stringResource(Res.string.statisticsMore),
      style = MaterialTheme.typography.labelSmall,
      color = AppTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
internal fun ActiveHoursCard(
  period: StatisticsPeriod,
  hourlyActivity: ImmutableList<HourlyReadingActivity>,
  peakHour: Int?,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  var selectedHour by remember(period, hourlyActivity) { mutableStateOf<Int?>(null) }
  val maxHourCount =
    remember(hourlyActivity) { hourlyActivity.maxOfOrNull { it.count }?.coerceAtLeast(1L) ?: 1L }

  StatisticsCard(modifier = modifier) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Text(
        text = stringResource(Res.string.statisticsActiveHours),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = colorScheme.onSurface,
      )

      val inspectedHour = selectedHour
      if (inspectedHour != null) {
        val count = hourlyActivity.getOrNull(inspectedHour)?.count ?: 0L
        val countLabel =
          pluralStringResource(Res.plurals.statisticsArticlesCount, count.toInt(), count.toInt())
        Text(
          text = "${formatHourLabel(inspectedHour)} · $countLabel",
          style = MaterialTheme.typography.labelMedium,
          color = colorScheme.primary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      } else if (peakHour != null) {
        Text(
          text = stringResource(Res.string.statisticsPeakHour, formatHourLabel(peakHour)),
          style = MaterialTheme.typography.labelSmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    Spacer(modifier = Modifier.height(16.dp))

    Row(
      modifier = Modifier.fillMaxWidth().height(88.dp),
      horizontalArrangement = Arrangement.spacedBy(3.dp),
      verticalAlignment = Alignment.Bottom,
    ) {
      hourlyActivity.forEach { entry ->
        val fraction =
          if (entry.count == 0L) 0f
          else (entry.count.toFloat() / maxHourCount.toFloat()).coerceIn(0.1f, 1f)
        val animatedFraction by animateFloatAsState(fraction)
        val isSelected = selectedHour == entry.hour
        val isPeak = selectedHour == null && peakHour == entry.hour

        val barColor =
          when {
            entry.count == 0L -> colorScheme.onSurface.copy(alpha = 0.08f)
            isSelected || isPeak -> colorScheme.primary
            selectedHour != null -> colorScheme.primary.copy(alpha = 0.25f)
            else -> colorScheme.primary.copy(alpha = 0.45f)
          }

        Box(
          modifier =
            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(4.dp)).clickable {
              selectedHour = if (selectedHour == entry.hour) null else entry.hour
            },
          contentAlignment = Alignment.BottomCenter,
        ) {
          if (entry.count == 0L) {
            Box(
              modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(barColor)
            )
          } else {
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .fillMaxHeight(animatedFraction)
                  .clip(
                    RoundedCornerShape(
                      topStart = 3.dp,
                      topEnd = 3.dp,
                      bottomStart = 1.dp,
                      bottomEnd = 1.dp,
                    )
                  )
                  .background(barColor)
            )
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      listOf(0, 6, 12, 18, 23).forEach { hour ->
        Text(
          text = formatHourLabel(hour),
          style = MaterialTheme.typography.labelSmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
internal fun TopFeedsCard(
  period: StatisticsPeriod,
  topFeeds: ImmutableList<FeedReadCount>,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  var expanded by remember(period) { mutableStateOf(false) }
  val visibleFeeds =
    remember(topFeeds, expanded) { if (expanded) topFeeds.take(10) else topFeeds.take(5) }
  val maxCount = remember(topFeeds) { topFeeds.firstOrNull()?.readCount?.coerceAtLeast(1L) ?: 1L }

  StatisticsCard(modifier = modifier.animateContentSize()) {
    Text(
      text = stringResource(Res.string.statisticsYourTopFeeds),
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
      color = colorScheme.onSurface,
    )

    Spacer(modifier = Modifier.height(16.dp))

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
      visibleFeeds.forEachIndexed { index, feedReadCount ->
        FeedReadCountItem(
          feedReadCount = feedReadCount,
          maxCount = maxCount,
          isFirstPlace = index == 0,
        )
      }
    }

    if (topFeeds.size > 5) {
      Spacer(modifier = Modifier.height(16.dp))
      Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TranslucentButton(
          text =
            if (expanded) stringResource(Res.string.statisticsShowLess)
            else stringResource(Res.string.statisticsShowMore),
          onClick = { expanded = !expanded },
        )
      }
    }
  }
}

@Composable
private fun FeedReadCountItem(
  feedReadCount: FeedReadCount,
  maxCount: Long,
  isFirstPlace: Boolean,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val ratio = (feedReadCount.readCount.toFloat() / maxCount.toFloat()).coerceIn(0.05f, 1f)
  val animatedRatio by animateFloatAsState(ratio)

  Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    val iconSize = if (isFirstPlace) 40.dp else 28.dp

    FeedIcon(
      icon = feedReadCount.feedIcon,
      homepageLink = feedReadCount.homepageLink,
      showFeedFavIcon = feedReadCount.showFeedFavIcon,
      contentDescription = null,
      modifier = Modifier.requiredSize(iconSize),
    )

    Spacer(modifier = Modifier.width(12.dp))

    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      if (isFirstPlace) {
        Text(
          text = stringResource(Res.string.statisticsFirstPlace),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = FontWeight.SemiBold,
          color = colorScheme.primary,
        )
      }

      Text(
        text = feedReadCount.feedName,
        style =
          if (isFirstPlace) MaterialTheme.typography.titleMedium
          else MaterialTheme.typography.titleSmall,
        color = colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(4.dp)
            .clip(CircleShape)
            .background(colorScheme.surfaceContainerHighest)
      ) {
        Box(
          modifier =
            Modifier.fillMaxHeight()
              .fillMaxWidth(animatedRatio)
              .clip(CircleShape)
              .background(
                if (isFirstPlace) colorScheme.primary else colorScheme.primary.copy(alpha = 0.45f)
              )
        )
      }
    }

    Spacer(modifier = Modifier.width(12.dp))

    val translucentStyle = LocalTranslucentStyles.current
    val badgeColor = if (isFirstPlace) colorScheme.primary else translucentStyle.default.background
    val badgeContentColor = if (isFirstPlace) colorScheme.onPrimary else colorScheme.onSurface

    Box(
      modifier =
        Modifier.requiredHeight(if (isFirstPlace) 28.dp else 24.dp)
          .clip(CircleShape)
          .background(badgeColor),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        modifier = Modifier.padding(horizontal = if (isFirstPlace) 10.dp else 8.dp),
        text = feedReadCount.readCount.toString(),
        style =
          if (isFirstPlace) MaterialTheme.typography.labelLarge
          else MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = badgeContentColor,
      )
    }
  }
}

internal fun StatisticsPeriod.labelResource(): StringResource =
  when (this) {
    StatisticsPeriod.WEEK -> Res.string.statisticsPeriodWeek
    StatisticsPeriod.MONTH -> Res.string.statisticsPeriodMonth
    StatisticsPeriod.SIX_MONTHS -> Res.string.statisticsPeriodSixMonths
    StatisticsPeriod.YEAR -> Res.string.statisticsPeriodYear
    StatisticsPeriod.ALL_TIME -> Res.string.statisticsPeriodAllTime
  }

internal fun formatDailyAverage(value: Double): String {
  val roundedTenths = (value * 10.0).roundToInt()
  return if (roundedTenths >= 100 || roundedTenths % 10 == 0) {
    (roundedTenths / 10).toString()
  } else {
    val whole = roundedTenths / 10
    val frac = roundedTenths % 10
    "$whole.$frac"
  }
}

internal fun formatHourLabel(hour: Int): String {
  val normalized = ((hour % 24) + 24) % 24
  return when {
    normalized == 0 -> "12 AM"
    normalized < 12 -> "$normalized AM"
    normalized == 12 -> "12 PM"
    else -> "${normalized - 12} PM"
  }
}
