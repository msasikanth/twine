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

package dev.sasikanth.rss.reader.statistics

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.sasikanth.rss.reader.core.model.local.StatisticsPeriod
import dev.sasikanth.rss.reader.data.repository.ReadingHistoryRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import me.tatarka.inject.annotations.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@Stable
@Inject
class StatisticsViewModel(
  private val readingHistoryRepository: ReadingHistoryRepository,
  private val settingsRepository: SettingsRepository,
) : ViewModel() {

  private val selectedPeriod = MutableStateFlow(StatisticsPeriod.SIX_MONTHS)
  private var observeJob: Job? = null

  private val _state = MutableStateFlow(StatisticsState())
  val state: StateFlow<StatisticsState>
    get() = _state

  init {
    dispatch(StatisticsEvent.LoadStatistics)
  }

  fun dispatch(event: StatisticsEvent) {
    when (event) {
      StatisticsEvent.LoadStatistics -> loadStatistics()
      is StatisticsEvent.SelectPeriod -> selectedPeriod.value = event.period
      is StatisticsEvent.UpdateDailyReadingGoal -> updateDailyReadingGoal(event.goal)
    }
  }

  private fun loadStatistics() {
    if (observeJob?.isActive == true) return

    observeJob =
      combine(
          selectedPeriod,
          selectedPeriod.flatMapLatest { period ->
            readingHistoryRepository.getReadingStatistics(period)
          },
          settingsRepository.dailyReadingGoal,
        ) { period, statistics, dailyReadingGoal ->
          StatisticsState(
            selectedPeriod = period,
            statistics = statistics,
            dailyReadingGoal = dailyReadingGoal,
            isLoading = false,
          )
        }
        .onEach { nextState -> _state.value = nextState }
        .launchIn(viewModelScope)
  }

  private fun updateDailyReadingGoal(goal: Int) {
    viewModelScope.launch { settingsRepository.updateDailyReadingGoal(goal) }
  }
}
