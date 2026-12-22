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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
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
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.SelectablePillChip
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.core.model.local.FeedReadCount
import dev.sasikanth.rss.reader.core.model.local.HourlyReadingActivity
import dev.sasikanth.rss.reader.core.model.local.ReadingStatistics
import dev.sasikanth.rss.reader.core.model.local.ReadingTrend
import dev.sasikanth.rss.reader.core.model.local.StatisticsPeriod
import dev.sasikanth.rss.reader.resources.icons.ModeHeat
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.utils.formatReadingTrendDate
import dev.sasikanth.rss.reader.utils.onPointerHoverChanged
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
import twine.shared.generated.resources.statisticsArticlesCount
import twine.shared.generated.resources.statisticsArticlesRead
import twine.shared.generated.resources.statisticsBestStreak
import twine.shared.generated.resources.statisticsCurrentStreak
import twine.shared.generated.resources.statisticsDailyAverage
import twine.shared.generated.resources.statisticsDailyGoalEdit
import twine.shared.generated.resources.statisticsDailyGoalProgress
import twine.shared.generated.resources.statisticsDailyGoalSetButton
import twine.shared.generated.resources.statisticsDailyGoalTitle
import twine.shared.generated.resources.statisticsDays
import twine.shared.generated.resources.statisticsLess
import twine.shared.generated.resources.statisticsMore
import twine.shared.generated.resources.statisticsPeakHour
import twine.shared.generated.resources.statisticsPeriodAllTime
import twine.shared.generated.resources.statisticsPeriodMonth
import twine.shared.generated.resources.statisticsPeriodSixMonths
import twine.shared.generated.resources.statisticsPeriodWeek
import twine.shared.generated.resources.statisticsPeriodYear
import twine.shared.generated.resources.statisticsReadingActivity
import twine.shared.generated.resources.statisticsShowLess
import twine.shared.generated.resources.statisticsShowMore
import twine.shared.generated.resources.statisticsTopFeeds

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
internal fun OverviewStatsSection(statistics: ReadingStatistics, modifier: Modifier = Modifier) {
  val readToday = statistics.readTodayCount > 0L
  val hasActiveStreak = statistics.currentStreakDays > 0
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

  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(20.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
      StatMetric(
        label = stringResource(Res.string.statisticsArticlesRead),
        value = statistics.totalReadCount.toString(),
        subtitle = activeDaysSubtitle,
        modifier = Modifier.weight(1f),
      )
      StatMetric(
        label = stringResource(Res.string.statisticsDailyAverage),
        value = formatDailyAverage(statistics.dailyAverage),
        subtitle = null,
        modifier = Modifier.weight(1f),
      )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
      StatMetric(
        label = stringResource(Res.string.statisticsCurrentStreak),
        value =
          pluralStringResource(
            Res.plurals.statisticsDays,
            statistics.currentStreakDays,
            statistics.currentStreakDays,
          ),
        subtitle = null,
        highlighted = hasActiveStreak && readToday,
        valueLeadingIcon = TwineIcons.ModeHeat,
        modifier = Modifier.weight(1f),
      )
      StatMetric(
        label = stringResource(Res.string.statisticsBestStreak),
        value =
          pluralStringResource(
            Res.plurals.statisticsDays,
            statistics.longestStreakDays,
            statistics.longestStreakDays,
          ),
        subtitle = null,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun StatMetric(
  label: String,
  value: String,
  subtitle: String?,
  modifier: Modifier = Modifier,
  highlighted: Boolean = false,
  valueLeadingIcon: ImageVector? = null,
) {
  val colorScheme = AppTheme.colorScheme
  val valueColor = if (highlighted) colorScheme.primary else colorScheme.onSurface

  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
        color = colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
internal fun DailyReadingGoalSection(
  readTodayCount: Long,
  dailyReadingGoal: Int,
  onEditClick: () -> Unit,
  modifier: Modifier = Modifier,
  contentPadding: PaddingValues = PaddingValues(horizontal = 24.dp, vertical = 20.dp),
) {
  val colorScheme = AppTheme.colorScheme

  if (dailyReadingGoal <= 0) {
    Row(
      modifier = modifier.fillMaxWidth().clickable(onClick = onEditClick).padding(contentPadding),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        modifier = Modifier.weight(1f),
        text = stringResource(Res.string.statisticsDailyGoalTitle),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = colorScheme.onSurface,
      )

      TranslucentButton(
        text = stringResource(Res.string.statisticsDailyGoalSetButton),
        onClick = onEditClick,
      )
    }
  } else {
    val progress = (readTodayCount.toFloat() / dailyReadingGoal.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(progress)
    val goalReached = readTodayCount >= dailyReadingGoal

    Column(
      modifier = modifier.fillMaxWidth().clickable(onClick = onEditClick).padding(contentPadding)
    ) {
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

        Text(
          text = stringResource(Res.string.statisticsDailyGoalEdit),
          style = MaterialTheme.typography.labelLarge,
          color = colorScheme.primary,
        )
      }

      Spacer(modifier = Modifier.height(12.dp))

      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(8.dp)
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

      Spacer(modifier = Modifier.height(8.dp))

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
          color = colorScheme.onSurfaceVariant,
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
internal fun ReadingActivitySection(
  period: StatisticsPeriod,
  readingTrends: ImmutableList<ReadingTrend>,
  firstReadingDate: String?,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val today = remember { Clock.System.todayIn(TimeZone.currentSystemDefault()) }
  var selectedDate by remember(period, readingTrends) { mutableStateOf<LocalDate?>(null) }
  var hoveredDate by remember(period, readingTrends) { mutableStateOf<LocalDate?>(null) }

  val trendsMap =
    remember(readingTrends, today) {
      readingTrends.associate { trend ->
        val parsed = runCatching { LocalDate.parse(trend.date) }.getOrNull() ?: today
        parsed to trend.count
      }
    }

  Column(modifier = modifier.fillMaxWidth()) {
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

      val inspected = hoveredDate ?: selectedDate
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
      }
    }

    Spacer(modifier = Modifier.height(16.dp))

    if (period == StatisticsPeriod.WEEK || period == StatisticsPeriod.MONTH) {
      ReadingActivityBarChart(
        period = period,
        today = today,
        trendsMap = trendsMap,
        selectedDate = selectedDate,
        hoveredDate = hoveredDate,
        onSelectDate = { date -> selectedDate = if (selectedDate == date) null else date },
        onHoverDateChanged = { date, isHovered ->
          if (isHovered) {
            hoveredDate = date
          } else if (hoveredDate == date) {
            hoveredDate = null
          }
        },
      )
    } else {
      ReadingHeatmap(
        period = period,
        today = today,
        firstReadingDate = firstReadingDate,
        trendsMap = trendsMap,
        selectedDate = selectedDate,
        hoveredDate = hoveredDate,
        onSelectDate = { date -> selectedDate = if (selectedDate == date) null else date },
        onHoverDateChanged = { date, isHovered ->
          if (isHovered) {
            hoveredDate = date
          } else if (hoveredDate == date) {
            hoveredDate = null
          }
        },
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
  hoveredDate: LocalDate?,
  onSelectDate: (LocalDate) -> Unit,
  onHoverDateChanged: (LocalDate, Boolean) -> Unit,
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
          if (count == 0L) 0f else (count.toFloat() / maxCount.toFloat()).coerceIn(0f, 1f)
        val animatedFraction by animateFloatAsState(targetFraction)
        val isSelected = selectedDate == date
        val isHovered = hoveredDate == date
        val isPeak = selectedDate == null && hoveredDate == null && peakDate == date

        val barColor =
          when {
            count == 0L ->
              if (isHovered) colorScheme.onSurface.copy(alpha = 0.2f)
              else colorScheme.onSurface.copy(alpha = 0.08f)
            isSelected || isHovered || isPeak -> colorScheme.primary
            selectedDate != null || hoveredDate != null -> colorScheme.primary.copy(alpha = 0.25f)
            else -> colorScheme.primary.copy(alpha = 0.5f)
          }

        Box(
          modifier =
            Modifier.weight(1f)
              .fillMaxHeight()
              .clip(RoundedCornerShape(6.dp))
              .pointerHoverIcon(PointerIcon.Hand)
              .onPointerHoverChanged { hovered -> onHoverDateChanged(date, hovered) }
              .clickable { onSelectDate(date) },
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

private val DefaultHeatmapCellSize = 12.dp
private val MinHeatmapCellSize = 10.dp
private val MaxHeatmapCellSize = 18.dp
private val DefaultHeatmapCellSpacing = 4.dp
private val MinHeatmapCellSpacing = 3.dp
private val HeatmapDayLabelGap = 8.dp
private val HeatmapMonthLabelGap = 8.dp
private val HeatmapMinMonthLabelSpacing = 6.dp

@Composable
private fun ReadingHeatmap(
  period: StatisticsPeriod,
  today: LocalDate,
  firstReadingDate: String?,
  trendsMap: Map<LocalDate, Long>,
  selectedDate: LocalDate?,
  hoveredDate: LocalDate?,
  onSelectDate: (LocalDate) -> Unit,
  onHoverDateChanged: (LocalDate, Boolean) -> Unit,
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
  if (weeks.isEmpty()) return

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
  val orderedMonthLabels = remember(monthLabels) { monthLabels.entries.sortedBy { it.key } }

  val scrollState = rememberScrollState()
  val density = LocalDensity.current
  val labelStyle = MaterialTheme.typography.labelSmall
  val textMeasurer = rememberTextMeasurer()

  val dayLabelColumnWidthPx =
    remember(textMeasurer, labelStyle) {
      listOf("M", "W", "F").maxOf { textMeasurer.measure(it, style = labelStyle).size.width }
    }
  val monthLabelHeightPx =
    remember(textMeasurer, labelStyle) {
      textMeasurer.measure("Aug", style = labelStyle).size.height
    }
  val dayLabelColumnWidth = with(density) { dayLabelColumnWidthPx.toDp() }
  val monthLabelHeight = with(density) { monthLabelHeightPx.toDp() }

  BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
    val dayLabelGapPx = with(density) { HeatmapDayLabelGap.roundToPx() }
    val defaultCellPx = with(density) { DefaultHeatmapCellSize.roundToPx() }
    val minCellPx = with(density) { MinHeatmapCellSize.roundToPx() }
    val maxCellPx = with(density) { MaxHeatmapCellSize.roundToPx() }
    val defaultGapPx = with(density) { DefaultHeatmapCellSpacing.roundToPx() }
    val minGapPx = with(density) { MinHeatmapCellSpacing.roundToPx() }
    val minMonthLabelSpacingPx = with(density) { HeatmapMinMonthLabelSpacing.roundToPx() }

    val availableGridWidthPx =
      if (constraints.hasBoundedWidth) {
        (constraints.maxWidth - dayLabelColumnWidthPx - dayLabelGapPx).coerceAtLeast(0)
      } else {
        Int.MAX_VALUE
      }
    val weekCount = weeks.size
    val gapCount = (weekCount - 1).coerceAtLeast(0)

    val fitsWithDefaultGap =
      weekCount * defaultCellPx + gapCount * defaultGapPx <= availableGridWidthPx
    val fitsWithTightLayout = weekCount * minCellPx + gapCount * minGapPx <= availableGridWidthPx

    val isScrollable: Boolean
    val cellSizePx: Int
    val cellSpacingPx: Int

    when {
      fitsWithDefaultGap -> {
        isScrollable = false
        cellSpacingPx = defaultGapPx
        val rawCellPx = (availableGridWidthPx - gapCount * defaultGapPx) / weekCount
        cellSizePx = rawCellPx.coerceIn(defaultCellPx, maxCellPx)
      }
      fitsWithTightLayout -> {
        isScrollable = false
        val spacingForDefaultCell =
          if (gapCount > 0) (availableGridWidthPx - weekCount * defaultCellPx) / gapCount
          else defaultGapPx
        if (spacingForDefaultCell >= minGapPx) {
          cellSpacingPx = spacingForDefaultCell.coerceIn(minGapPx, defaultGapPx)
          cellSizePx = defaultCellPx
        } else {
          cellSpacingPx = minGapPx
          val rawCellPx = (availableGridWidthPx - gapCount * minGapPx) / weekCount
          cellSizePx = rawCellPx.coerceIn(minCellPx, defaultCellPx)
        }
      }
      else -> {
        isScrollable = true
        cellSizePx = defaultCellPx
        cellSpacingPx = defaultGapPx
      }
    }

    val cellSize = with(density) { cellSizePx.toDp() }
    val cellSpacing = with(density) { cellSpacingPx.toDp() }
    val totalGridWidthPx = weekCount * cellSizePx + gapCount * cellSpacingPx
    val totalGridWidth = with(density) { totalGridWidthPx.toDp() }
    val contentWidth =
      if (isScrollable) maxWidth
      else with(density) { (dayLabelColumnWidthPx + dayLabelGapPx + totalGridWidthPx).toDp() }

    Column(modifier = Modifier.width(contentWidth)) {
      Row(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier =
            Modifier.width(dayLabelColumnWidth + HeatmapDayLabelGap)
              .padding(top = monthLabelHeight + HeatmapMonthLabelGap, end = HeatmapDayLabelGap),
          verticalArrangement = Arrangement.spacedBy(cellSpacing),
        ) {
          for (rowIdx in 0..6) {
            val dayLabel =
              when (rowIdx) {
                1 -> "M"
                3 -> "W"
                5 -> "F"
                else -> ""
              }
            Box(modifier = Modifier.height(cellSize), contentAlignment = Alignment.CenterStart) {
              if (dayLabel.isNotEmpty()) {
                Text(
                  text = dayLabel,
                  style = labelStyle,
                  color = AppTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  softWrap = false,
                )
              }
            }
          }
        }

        val gridModifier =
          if (isScrollable) {
            Modifier.weight(1f)
              .scrollOnMouseWheel(scrollState)
              .horizontalScroll(scrollState, reverseScrolling = true)
          } else {
            Modifier.width(totalGridWidth)
          }

        Column(modifier = gridModifier) {
          Layout(
            content = {
              orderedMonthLabels.forEach { (_, monthName) ->
                Text(
                  text = monthName,
                  style = labelStyle,
                  color = AppTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  softWrap = false,
                )
              }
            },
            modifier = Modifier.width(totalGridWidth),
          ) { measurables, _ ->
            val unconstrained = Constraints(minWidth = 0, maxWidth = Constraints.Infinity)
            val placeables = measurables.map { it.measure(unconstrained) }
            val layoutHeight = maxOf(monthLabelHeightPx, placeables.maxOfOrNull { it.height } ?: 0)
            val columnStepPx = cellSizePx + cellSpacingPx

            layout(width = totalGridWidthPx, height = layoutHeight) {
              var lastRightPx = Int.MIN_VALUE
              placeables.forEachIndexed { idx, placeable ->
                val weekIndex = orderedMonthLabels[idx].key
                val idealX = weekIndex * columnStepPx
                val clampedX =
                  idealX.coerceIn(0, (totalGridWidthPx - placeable.width).coerceAtLeast(0))
                val hasRoom =
                  lastRightPx == Int.MIN_VALUE || clampedX >= lastRightPx + minMonthLabelSpacingPx
                if (hasRoom) {
                  placeable.placeRelative(x = clampedX, y = 0)
                  lastRightPx = clampedX + placeable.width
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(HeatmapMonthLabelGap))

          Row(horizontalArrangement = Arrangement.spacedBy(cellSpacing)) {
            weeks.forEach { week ->
              Column(verticalArrangement = Arrangement.spacedBy(cellSpacing)) {
                week.forEach { date ->
                  val count = trendsMap[date] ?: 0L
                  HeatmapCell(
                    count = count,
                    size = cellSize,
                    isSelected = selectedDate == date,
                    isHovered = hoveredDate == date,
                    onClick = { onSelectDate(date) },
                    onHoverChanged = { hovered -> onHoverDateChanged(date, hovered) },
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
}

@Composable
private fun HeatmapCell(
  count: Long,
  size: Dp = DefaultHeatmapCellSize,
  isSelected: Boolean = false,
  isHovered: Boolean = false,
  onClick: (() -> Unit)? = null,
  onHoverChanged: ((Boolean) -> Unit)? = null,
) {
  val colorScheme = AppTheme.colorScheme
  val color =
    when {
      count == 0L -> colorScheme.onSurface.copy(alpha = 0.08f)
      count < 3L -> colorScheme.primary.copy(alpha = 0.3f)
      count < 6L -> colorScheme.primary.copy(alpha = 0.5f)
      count < 10L -> colorScheme.primary.copy(alpha = 0.8f)
      else -> colorScheme.primary
    }
  val shape = RoundedCornerShape((size / 4f).coerceIn(2.5.dp, 4.dp))

  Box(
    modifier =
      Modifier.requiredSize(size)
        .clip(shape)
        .background(color)
        .let {
          when {
            isSelected -> it.border(1.5.dp, colorScheme.onSurface, shape)
            isHovered -> it.border(1.dp, colorScheme.onSurface.copy(alpha = 0.45f), shape)
            else -> it
          }
        }
        .let { if (onHoverChanged != null) it.onPointerHoverChanged(onHoverChanged) else it }
        .let {
          if (onClick != null) it.pointerHoverIcon(PointerIcon.Hand).clickable(onClick = onClick)
          else it
        }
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
internal fun ActiveHoursSection(
  period: StatisticsPeriod,
  hourlyActivity: ImmutableList<HourlyReadingActivity>,
  peakHour: Int?,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  var selectedHour by remember(period, hourlyActivity) { mutableStateOf<Int?>(null) }
  val maxHourCount =
    remember(hourlyActivity) { hourlyActivity.maxOfOrNull { it.count }?.coerceAtLeast(1L) ?: 1L }

  Column(modifier = modifier.fillMaxWidth()) {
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
          else (entry.count.toFloat() / maxHourCount.toFloat()).coerceIn(0f, 1f)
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
internal fun TopFeedsSection(
  period: StatisticsPeriod,
  topFeeds: ImmutableList<FeedReadCount>,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  var expanded by remember(period) { mutableStateOf(false) }
  val visibleFeeds =
    remember(topFeeds, expanded) { if (expanded) topFeeds.take(10) else topFeeds.take(5) }
  val maxCount = remember(topFeeds) { topFeeds.firstOrNull()?.readCount?.coerceAtLeast(1L) ?: 1L }

  Column(modifier = modifier.fillMaxWidth().animateContentSize()) {
    Text(
      text = stringResource(Res.string.statisticsTopFeeds),
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
      color = colorScheme.onSurface,
    )

    Spacer(modifier = Modifier.height(16.dp))

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
      visibleFeeds.forEach { feedReadCount ->
        FeedReadCountItem(feedReadCount = feedReadCount, maxCount = maxCount)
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
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val ratio = (feedReadCount.readCount.toFloat() / maxCount.toFloat()).coerceIn(0f, 1f)
  val animatedRatio by animateFloatAsState(ratio)

  Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    FeedIcon(
      icon = feedReadCount.feedIcon,
      homepageLink = feedReadCount.homepageLink,
      showFeedFavIcon = feedReadCount.showFeedFavIcon,
      contentDescription = null,
      modifier = Modifier.requiredSize(28.dp),
    )

    Spacer(modifier = Modifier.width(12.dp))

    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          modifier = Modifier.weight(1f).padding(end = 12.dp),
          text = feedReadCount.feedName,
          style = MaterialTheme.typography.titleSmall,
          color = colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        Text(
          text = feedReadCount.readCount.toString(),
          style = MaterialTheme.typography.labelLarge,
          color = colorScheme.onSurfaceVariant,
        )
      }

      Box(
        modifier =
          Modifier.fillMaxWidth()
            .height(4.dp)
            .clip(CircleShape)
            .background(colorScheme.surfaceContainerHighest)
      ) {
        if (animatedRatio > 0f) {
          Box(
            modifier =
              Modifier.fillMaxHeight()
                .fillMaxWidth(animatedRatio)
                .clip(CircleShape)
                .background(colorScheme.primary)
          )
        }
      }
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
