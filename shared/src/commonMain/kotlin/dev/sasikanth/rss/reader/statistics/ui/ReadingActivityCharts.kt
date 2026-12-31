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

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import dev.sasikanth.rss.reader.core.model.local.ReadingTrend
import dev.sasikanth.rss.reader.core.model.local.StatisticsPeriod
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.utils.formatReadingTrendDate
import dev.sasikanth.rss.reader.utils.onPointerHoverChanged
import dev.sasikanth.rss.reader.utils.scrollOnMouseWheel
import kotlin.time.Clock
import kotlinx.collections.immutable.ImmutableList
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.statisticsArticlesCount
import twine.shared.generated.resources.statisticsLess
import twine.shared.generated.resources.statisticsMore
import twine.shared.generated.resources.statisticsReadingActivity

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
        onHoverDateChange = { date, isHovered ->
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
        onHoverDateChange = { date, isHovered ->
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
  onHoverDateChange: (LocalDate, Boolean) -> Unit,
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
              .onPointerHoverChanged { hovered -> onHoverDateChange(date, hovered) }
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

@Composable
private fun ReadingHeatmap(
  period: StatisticsPeriod,
  today: LocalDate,
  firstReadingDate: String?,
  trendsMap: Map<LocalDate, Long>,
  selectedDate: LocalDate?,
  hoveredDate: LocalDate?,
  onSelectDate: (LocalDate) -> Unit,
  onHoverDateChange: (LocalDate, Boolean) -> Unit,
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
                    onHoverChange = { hovered -> onHoverDateChange(date, hovered) },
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
  onHoverChange: ((Boolean) -> Unit)? = null,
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
        .let { if (onHoverChange != null) it.onPointerHoverChanged(onHoverChange) else it }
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

private val DefaultHeatmapCellSize = 12.dp
private val MinHeatmapCellSize = 10.dp
private val MaxHeatmapCellSize = 18.dp
private val DefaultHeatmapCellSpacing = 4.dp
private val MinHeatmapCellSpacing = 3.dp
private val HeatmapDayLabelGap = 8.dp
private val HeatmapMonthLabelGap = 8.dp
private val HeatmapMinMonthLabelSpacing = 6.dp
