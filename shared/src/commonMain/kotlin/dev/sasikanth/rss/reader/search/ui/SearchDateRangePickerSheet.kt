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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.core.model.local.SearchDateRange
import dev.sasikanth.rss.reader.ui.AppTheme
import kotlin.time.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.searchFilterDateApply
import twine.shared.generated.resources.searchFilterDateCustomTitle
import twine.shared.generated.resources.searchFilterDateRangePlaceholder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SearchDateRangePickerSheet(
  initialRange: SearchDateRange.Custom?,
  onConfirm: (SearchDateRange.Custom) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val today = remember { Clock.System.todayIn(TimeZone.currentSystemDefault()) }
  val todayUtcMillis = remember(today) { today.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds() }
  val selectableDates =
    remember(today, todayUtcMillis) {
      object : SelectableDates {
        override fun isSelectableDate(utcTimeMillis: Long): Boolean =
          utcTimeMillis <= todayUtcMillis

        override fun isSelectableYear(year: Int): Boolean = year <= today.year
      }
    }
  val yearRange = remember(today) { DatePickerDefaults.YearRange.first..today.year }
  val initialStartMillis =
    remember(initialRange, todayUtcMillis) {
      initialRange?.startDateIso?.let { iso ->
        runCatching { LocalDate.parse(iso).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds() }
          .getOrNull()
          ?.takeIf { it <= todayUtcMillis }
      }
    }
  val initialEndMillis =
    remember(initialRange, todayUtcMillis) {
      initialRange?.endDateIso?.let { iso ->
        runCatching { LocalDate.parse(iso).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds() }
          .getOrNull()
          ?.takeIf { it <= todayUtcMillis }
      }
    }
  val pickerState =
    rememberDateRangePickerState(
      initialSelectedStartDateMillis = initialStartMillis,
      initialSelectedEndDateMillis = initialEndMillis,
      initialDisplayedMonthMillis = (initialEndMillis ?: initialStartMillis ?: todayUtcMillis),
      yearRange = yearRange,
      selectableDates = selectableDates,
    )
  val selectedStartIso = pickerState.selectedStartDateMillis?.let(::utcMillisToIsoDate)
  val selectedEndIso = pickerState.selectedEndDateMillis?.let(::utcMillisToIsoDate)
  val canConfirm = selectedStartIso != null
  val selectedRangeLabel =
    if (selectedStartIso != null) {
      formatCustomDateRangeLabel(
        SearchDateRange.Custom(startDateIso = selectedStartIso, endDateIso = selectedEndIso)
      )
    } else {
      stringResource(Res.string.searchFilterDateRangePlaceholder)
    }

  ModalSheet(
    onDismissRequest = onDismiss,
    modifier = modifier,
    containerColor = colorScheme.surfaceContainerLow,
    contentColor = colorScheme.onSurface,
  ) {
    Column(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.75f)) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = stringResource(Res.string.searchFilterDateCustomTitle),
            style = MaterialTheme.typography.titleLarge,
            color = colorScheme.onSurface,
          )
          Text(
            text = selectedRangeLabel,
            style = MaterialTheme.typography.bodyMedium,
            color = if (canConfirm) colorScheme.primary else colorScheme.onSurfaceVariant,
          )
        }

        TextButton(
          enabled = canConfirm,
          onClick = {
            val endIso = selectedEndIso ?: selectedStartIso
            onConfirm(SearchDateRange.Custom(startDateIso = selectedStartIso, endDateIso = endIso))
          },
        ) {
          Text(
            text = stringResource(Res.string.searchFilterDateApply),
            style = MaterialTheme.typography.labelLarge,
            color =
              if (canConfirm) colorScheme.primary
              else colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
          )
        }
      }

      Spacer(Modifier.height(12.dp))

      HorizontalDivider(color = colorScheme.outlineVariant)

      DateRangePicker(
        state = pickerState,
        modifier = Modifier.fillMaxWidth().weight(1f),
        title = null,
        headline = null,
        showModeToggle = false,
        colors =
          DatePickerDefaults.colors(
            containerColor = colorScheme.surfaceContainerLow,
            titleContentColor = colorScheme.onSurface,
            headlineContentColor = colorScheme.onSurface,
            weekdayContentColor = colorScheme.onSurfaceVariant,
            subheadContentColor = colorScheme.onSurfaceVariant,
            dayContentColor = colorScheme.onSurface,
            disabledDayContentColor = colorScheme.onSurface.copy(alpha = 0.38f),
            selectedDayContainerColor = colorScheme.primary,
            selectedDayContentColor = colorScheme.onPrimary,
            disabledSelectedDayContentColor = colorScheme.onPrimary.copy(alpha = 0.38f),
            dayInSelectionRangeContainerColor = colorScheme.primary.copy(alpha = 0.2f),
            dayInSelectionRangeContentColor = colorScheme.onSurface,
            todayContentColor = colorScheme.primary,
            todayDateBorderColor = colorScheme.primary,
            dividerColor = colorScheme.outlineVariant,
          ),
      )
    }
  }
}
