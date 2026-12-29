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

package dev.sasikanth.rss.reader.feedhealth

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.sasikanth.rss.reader.core.model.local.FeedHealthStatus
import dev.sasikanth.rss.reader.core.model.local.ServiceType
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.ObservableActiveSource
import dev.sasikanth.rss.reader.data.repository.UserRepository
import dev.sasikanth.rss.reader.data.sync.SyncCoordinator
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.tatarka.inject.annotations.Inject

@Stable
@Inject
class FeedHealthViewModel(
  private val feedRepository: FeedRepository,
  private val userRepository: UserRepository,
  private val observableActiveSource: ObservableActiveSource,
  private val syncCoordinator: SyncCoordinator,
  private val dispatchersProvider: DispatchersProvider,
) : ViewModel() {

  private val pendingRemovalFeedIds = MutableStateFlow<Set<String>>(emptySet())

  private val _state = MutableStateFlow(FeedHealthState.DEFAULT)
  val state: StateFlow<FeedHealthState>
    get() = _state

  private val _effects = MutableSharedFlow<FeedHealthEffect>(extraBufferCapacity = 4)
  val effects: SharedFlow<FeedHealthEffect>
    get() = _effects.asSharedFlow()

  init {
    observeFeedHealth()
    observeAccountType()
  }

  fun dispatch(event: FeedHealthEvent) {
    when (event) {
      is FeedHealthEvent.SelectFilter -> {
        _state.update { it.copy(selectedFilter = event.filter) }
      }
      is FeedHealthEvent.SelectSortOrder -> {
        _state.update { it.copy(sortOrder = event.sortOrder) }
      }
      is FeedHealthEvent.RetryFeed -> retryFeed(event.feedId)
      FeedHealthEvent.RetryAllIssues -> retryAllIssues()
      is FeedHealthEvent.TogglePauseFeed -> togglePauseFeed(event.feedId, event.isPaused)
      is FeedHealthEvent.RequestRemoveFeed -> requestRemoveFeed(event.feedId, event.feedName)
      is FeedHealthEvent.UndoRemoveFeed -> undoRemoveFeed(event.feedId)
      is FeedHealthEvent.CommitRemoveFeed -> commitRemoveFeed(event.feedId)
    }
  }

  private fun observeFeedHealth() {
    combine(feedRepository.feedsWithHealthMetrics(), pendingRemovalFeedIds) { items, pendingIds ->
        items.filterNot { it.id in pendingIds }.toImmutableList()
      }
      .onEach { visibleItems ->
        _state.update { current ->
          val nextFilter =
            when {
              current.selectedFilter == FeedHealthFilter.Paused &&
                visibleItems.none { it.status == FeedHealthStatus.Paused } -> FeedHealthFilter.All
              current.selectedFilter == FeedHealthFilter.NeverUpdated &&
                visibleItems.none { it.status == FeedHealthStatus.NeverUpdated } ->
                FeedHealthFilter.All
              else -> current.selectedFilter
            }
          current.copy(items = visibleItems, selectedFilter = nextFilter, isLoaded = true)
        }
      }
      .launchIn(viewModelScope)
  }

  private fun observeAccountType() {
    userRepository
      .user()
      .map { it?.serviceType }
      .distinctUntilChanged()
      .onEach { serviceType -> _state.update { it.copy(serviceType = serviceType) } }
      .launchIn(viewModelScope)
  }

  private fun retryFeed(feedId: String) {
    if (feedId in _state.value.retryingFeedIds) return
    viewModelScope.launch {
      _state.update { it.copy(retryingFeedIds = (it.retryingFeedIds + feedId).toImmutableSet()) }
      try {
        syncCoordinator.pull(feedId)
      } finally {
        _state.update { it.copy(retryingFeedIds = (it.retryingFeedIds - feedId).toImmutableSet()) }
      }
    }
  }

  private fun retryAllIssues() {
    if (_state.value.isRetryingAll) return
    val currentItems = _state.value.items
    val issueIds = currentItems.filter { it.status == FeedHealthStatus.Issues }.map { it.id }
    val targetIds =
      issueIds.ifEmpty {
        currentItems.filter { it.status == FeedHealthStatus.NeverUpdated }.map { it.id }
      }
    if (targetIds.isEmpty()) return

    viewModelScope.launch {
      _state.update {
        it.copy(
          isRetryingAll = true,
          retryingFeedIds = (it.retryingFeedIds + targetIds).toImmutableSet(),
        )
      }
      try {
        syncCoordinator.pull(targetIds)
      } finally {
        _state.update {
          it.copy(
            isRetryingAll = false,
            retryingFeedIds = (it.retryingFeedIds - targetIds.toSet()).toImmutableSet(),
          )
        }
      }
    }
  }

  private fun togglePauseFeed(feedId: String, isPaused: Boolean) {
    viewModelScope.launch {
      feedRepository.updateFeedPaused(feedId, isPaused)
      if (_state.value.serviceType == ServiceType.MINIFLUX) {
        syncCoordinator.triggerFeedPush()
      }
    }
  }

  private fun requestRemoveFeed(feedId: String, feedName: String) {
    pendingRemovalFeedIds.update { it + feedId }
    _effects.tryEmit(FeedHealthEffect.ShowUndoRemoveSnackbar(feedId = feedId, feedName = feedName))
  }

  private fun undoRemoveFeed(feedId: String) {
    pendingRemovalFeedIds.update { it - feedId }
  }

  private fun commitRemoveFeed(feedId: String) {
    val wasPending = feedId in pendingRemovalFeedIds.value
    if (!wasPending) return
    pendingRemovalFeedIds.update { it - feedId }
    viewModelScope.launch { performRemoveFeed(feedId) }
  }

  private suspend fun performRemoveFeed(feedId: String) {
    feedRepository.removeFeed(feedId)
    if (observableActiveSource.activeSource.firstOrNull()?.id == feedId) {
      observableActiveSource.clearSelection()
    }
  }

  override fun onCleared() {
    val remaining = pendingRemovalFeedIds.value.toList()
    if (remaining.isNotEmpty()) {
      pendingRemovalFeedIds.value = emptySet()
      CoroutineScope(SupervisorJob() + dispatchersProvider.databaseWrite).launch {
        remaining.forEach { feedId -> performRemoveFeed(feedId) }
      }
    }
    super.onCleared()
  }
}
