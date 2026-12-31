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

package dev.sasikanth.rss.reader.settings.ui.items

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.data.repository.Period
import dev.sasikanth.rss.reader.data.repository.Period.NEVER
import dev.sasikanth.rss.reader.resources.icons.ArrowDown
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.settingsPostsDeletionPeriodNever
import twine.shared.generated.resources.settingsPostsDeletionPeriodOneMonth
import twine.shared.generated.resources.settingsPostsDeletionPeriodOneWeek
import twine.shared.generated.resources.settingsPostsDeletionPeriodOneYear
import twine.shared.generated.resources.settingsPostsDeletionPeriodSixMonths
import twine.shared.generated.resources.settingsPostsDeletionPeriodThreeMonths
import twine.shared.generated.resources.settingsPostsDeletionPeriodTitle

@Composable
internal fun PostsDeletionPeriodSettingItem(
  postsDeletionPeriod: Period?,
  onValueChange: (Period) -> Unit,
  modifier: Modifier = Modifier,
) {
  var showDropdown by remember { mutableStateOf(false) }

  SettingItem(
    modifier = modifier,
    title = stringResource(Res.string.settingsPostsDeletionPeriodTitle),
    onClick = { showDropdown = !showDropdown },
    action = {
      Box {
        val period =
          when (postsDeletionPeriod) {
            Period.ONE_WEEK -> stringResource(Res.string.settingsPostsDeletionPeriodOneWeek)
            Period.ONE_MONTH -> stringResource(Res.string.settingsPostsDeletionPeriodOneMonth)
            Period.THREE_MONTHS -> stringResource(Res.string.settingsPostsDeletionPeriodThreeMonths)
            Period.SIX_MONTHS -> stringResource(Res.string.settingsPostsDeletionPeriodSixMonths)
            Period.ONE_YEAR -> stringResource(Res.string.settingsPostsDeletionPeriodOneYear)
            NEVER -> stringResource(Res.string.settingsPostsDeletionPeriodNever)
            null -> ""
          }

        TranslucentButton(
          text = period,
          trailingIcon = TwineIcons.ArrowDown,
          onClick = { showDropdown = true },
        )

        DropdownMenu(expanded = showDropdown, onDismissRequest = { showDropdown = false }) {
          Period.entries.forEach { periodOption ->
            val periodString =
              when (periodOption) {
                Period.ONE_WEEK -> stringResource(Res.string.settingsPostsDeletionPeriodOneWeek)
                Period.ONE_MONTH -> stringResource(Res.string.settingsPostsDeletionPeriodOneMonth)
                Period.THREE_MONTHS ->
                  stringResource(Res.string.settingsPostsDeletionPeriodThreeMonths)
                Period.SIX_MONTHS -> stringResource(Res.string.settingsPostsDeletionPeriodSixMonths)
                Period.ONE_YEAR -> stringResource(Res.string.settingsPostsDeletionPeriodOneYear)
                NEVER -> stringResource(Res.string.settingsPostsDeletionPeriodNever)
              }

            DropdownMenuItem(
              text = periodString,
              selected = periodOption == postsDeletionPeriod,
              onClick = {
                onValueChange(periodOption)
                showDropdown = false
              },
            )
          }
        }
      }
    },
  )
}
