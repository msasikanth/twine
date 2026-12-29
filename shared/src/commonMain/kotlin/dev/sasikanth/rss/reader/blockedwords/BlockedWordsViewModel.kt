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

package dev.sasikanth.rss.reader.blockedwords

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.benasher44.uuid.Uuid
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.data.repository.BlockedWordsRepository
import dev.sasikanth.rss.reader.data.repository.SourceRepository
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.tatarka.inject.annotations.Inject

@Stable
@Inject
class BlockedWordsViewModel(
  private val blockedWordsRepository: BlockedWordsRepository,
  private val sourceRepository: SourceRepository,
) : ViewModel() {

  private val sourceSearchQuery = MutableStateFlow("")

  @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
  val sources: Flow<PagingData<Source>> by lazy {
    sourceSearchQuery
      .debounce { if (it.isEmpty()) 0L else 150L }
      .distinctUntilChanged()
      .flatMapLatest { query ->
        Pager(config = PagingConfig(pageSize = 20)) {
            sourceRepository.searchSources(searchQuery = query)
          }
          .flow
      }
      .cachedIn(viewModelScope)
  }

  private val _state = MutableStateFlow(BlockedWordsState.default())
  val state: StateFlow<BlockedWordsState>
    get() = _state

  init {
    blockedWordsRepository
      .words()
      .onEach { blockedWords ->
        _state.update { it.copy(blockedWords = blockedWords.toImmutableList()) }
      }
      .launchIn(viewModelScope)

    sourceRepository
      .activeSourceNames()
      .distinctUntilChanged()
      .onEach { resolved -> _state.update { it.copy(sourceNames = resolved.toImmutableMap()) } }
      .launchIn(viewModelScope)
  }

  fun updateSourceSearchQuery(query: String) {
    sourceSearchQuery.value = query.trim()
  }

  fun dispatch(event: BlockedWordsEvent) {
    when (event) {
      is BlockedWordsEvent.AddBlockedWord -> addBlockedWord(event.word)
      is BlockedWordsEvent.SaveFilter -> saveFilter(event)
      is BlockedWordsEvent.DeleteBlockedWord -> deleteBlockedWord(event.id)
    }
  }

  private fun deleteBlockedWord(id: Uuid) {
    viewModelScope.launch { blockedWordsRepository.removeWord(id) }
  }

  private fun addBlockedWord(word: String) {
    val trimmed = word.trim()
    if (trimmed.isBlank()) return

    viewModelScope.launch { blockedWordsRepository.addWord(trimmed) }
  }

  private fun saveFilter(event: BlockedWordsEvent.SaveFilter) {
    val trimmed = event.word.trim()
    if (trimmed.isBlank()) return

    viewModelScope.launch {
      blockedWordsRepository.saveFilter(
        id = event.id,
        content = trimmed,
        targets = event.targets,
        matchWholeWord = event.matchWholeWord,
        isGlobal = event.isGlobal,
        feedIds = event.feedIds,
        groupIds = event.groupIds,
      )
    }
  }
}
