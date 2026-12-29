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

package dev.sasikanth.rss.reader.commandpalette

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.SavedSearch
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.FeedsOrderBy
import dev.sasikanth.rss.reader.data.repository.ObservableActiveSource
import dev.sasikanth.rss.reader.data.repository.SavedSearchRepository
import dev.sasikanth.rss.reader.data.repository.SourceRepository
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import me.tatarka.inject.annotations.Inject

@Immutable
data class CommandPaletteDataState(
  val feeds: ImmutableList<Feed> = persistentListOf(),
  val groups: ImmutableList<FeedGroup> = persistentListOf(),
  val savedSearches: ImmutableList<SavedSearch> = persistentListOf(),
) {
  companion object {
    val Empty = CommandPaletteDataState()
  }
}

@Stable
@Inject
class CommandPaletteViewModel(
  private val feedRepository: FeedRepository,
  private val sourceRepository: SourceRepository,
  private val savedSearchRepository: SavedSearchRepository,
  private val observableActiveSource: ObservableActiveSource,
) : ViewModel() {

  private val isOpen = MutableStateFlow(false)

  val dataState: StateFlow<CommandPaletteDataState> =
    isOpen
      .flatMapLatest { open ->
        if (!open) {
          flowOf(CommandPaletteDataState.Empty)
        } else {
          combine(
            feedRepository.allFeeds(),
            sourceRepository.feedGroups(orderBy = FeedsOrderBy.Alphabetical),
            savedSearchRepository.savedSearches(),
          ) { feeds, groups, savedSearches ->
            CommandPaletteDataState(
              feeds = feeds.toImmutableList(),
              groups = groups.toImmutableList(),
              savedSearches = savedSearches.toImmutableList(),
            )
          }
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(stopTimeoutMillis = 5_000),
        initialValue = CommandPaletteDataState.Empty,
      )

  fun setOpen(open: Boolean) {
    isOpen.value = open
  }

  fun selectSource(source: Source) {
    viewModelScope.launch { observableActiveSource.changeActiveSource(source) }
  }
}
