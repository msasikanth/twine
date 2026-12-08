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

package dev.sasikanth.rss.reader.group

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.cachedIn
import co.touchlab.kermit.Logger
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.data.repository.FeedsOrderBy
import dev.sasikanth.rss.reader.data.repository.ObservableActiveSource
import dev.sasikanth.rss.reader.data.repository.RssRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.tatarka.inject.annotations.Assisted
import me.tatarka.inject.annotations.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@Stable
@Inject
class GroupViewModel(
  private val rssRepository: RssRepository,
  private val observableActiveSource: ObservableActiveSource,
  @Assisted savedStateHandle: SavedStateHandle,
) : ViewModel() {

  private val groupId = savedStateHandle.get<String>("id")!!
  private val _state = MutableStateFlow(GroupState.DEFAULT)
  val state: StateFlow<GroupState>
    get() = _state

  var groupName by mutableStateOf(TextFieldValue())
    private set

  init {
    init()
  }

  fun dispatch(event: GroupEvent) {
    when (event) {
      is GroupEvent.OnGroupNameChanged -> onGroupNameChanged(event.name)
      is GroupEvent.OnGroupsSelected -> onGroupsSelected(event.groupIds)
      is GroupEvent.OnCreateGroup -> onCreateGroup(event.name)
      is GroupEvent.OnToggleMoveGroupSelection -> onToggleMoveGroupSelection(event.feedGroup)
      GroupEvent.OnClearMoveGroupSelection -> onClearMoveGroupSelection()
      GroupEvent.OnUngroupClicked -> onUngroupClicked()
      is GroupEvent.OnFeedsSortOrderChanged -> onFeedsSortOrderChanged(event.feedsOrderBy)
      GroupEvent.OnCancelSelectionClicked -> onCancelSelectionClicked()
      is GroupEvent.OnFeedClicked -> onFeedClicked(event.feed)
      is GroupEvent.OnFeedSelected -> onFeedSelected(event.feed)
      GroupEvent.OnDeleteSelectedFeedsClicked -> onDeleteSelectedFeedsClicked()
      GroupEvent.DeleteSelectedSources -> deleteSelectedSources()
      GroupEvent.DismissDeleteConfirmation -> dismissDeleteConfirmation()
    }
  }

  private fun deleteSelectedSources() {
    val sourcesToDelete = _state.value.feedAction?.let(::setOf) ?: _state.value.selectedSources
    _state.update {
      it.copy(selectedSources = emptySet(), feedAction = null, showDeleteConfirmation = false)
    }
    viewModelScope.launch {
      try {
        rssRepository.removeFeedIdsFromGroups(
          groupIds = setOf(groupId),
          feedIds = sourcesToDelete.map { it.id },
        )
        rssRepository.markSourcesAsDeleted(sourcesToDelete)
      } catch (e: Exception) {
        Logger.e("Failed to delete feeds from group: $e")
      }
      observableActiveSource.clearSelection()
    }
  }

  private fun dismissDeleteConfirmation() {
    _state.update { it.copy(showDeleteConfirmation = false, feedAction = null) }
  }

  private fun onDeleteSelectedFeedsClicked() {
    _state.update { it.copy(showDeleteConfirmation = true) }
  }

  private fun init() {
    val feeds =
      _state
        .mapNotNull { state -> state.group?.let { group -> group.feedIds to state.feedsOrderBy } }
        .distinctUntilChanged()
        .flatMapLatest { (feedIds, feedsOrderBy) ->
          Pager(config = PagingConfig(pageSize = 20)) {
              rssRepository.feedsInGroup(feedIds = feedIds, orderBy = feedsOrderBy)
            }
            .flow
        }
        .cachedIn(viewModelScope)
    val groups =
      Pager(config = PagingConfig(pageSize = 20)) { rssRepository.allGroups() }
        .flow
        .cachedIn(viewModelScope)
    _state.update { it.copy(feeds = feeds, groups = groups) }

    rssRepository
      .groupById(groupId)
      .onEach { group ->
        groupName = groupName.copy(text = group.name)
        _state.update { it.copy(group = group) }
      }
      .launchIn(viewModelScope)
  }

  private fun onFeedClicked(feed: Feed) {
    viewModelScope.launch {
      _state.update {
        val selectedFeeds = _state.value.selectedSources
        if (selectedFeeds.any { selectedFeed -> selectedFeed.id == feed.id }) {
          it.copy(selectedSources = selectedFeeds - setOf(feed), feedAction = null)
        } else {
          it.copy(selectedSources = selectedFeeds + setOf(feed), feedAction = null)
        }
      }
    }
  }

  private fun onFeedSelected(feed: Feed) {
    _state.update { it.copy(feedAction = feed) }
  }

  private fun onCancelSelectionClicked() {
    _state.update {
      it.copy(
        selectedSources = emptySet(),
        selectedMoveGroupIds = emptySet(),
        feedAction = null,
        showDeleteConfirmation = false,
      )
    }
  }

  private fun onCreateGroup(name: String) {
    viewModelScope.launch {
      val newGroupId = rssRepository.createGroup(name)
      _state.update { it.copy(selectedMoveGroupIds = setOf(newGroupId)) }
    }
  }

  private fun onToggleMoveGroupSelection(feedGroup: FeedGroup) {
    _state.update {
      val selectedGroups = it.selectedMoveGroupIds
      if (selectedGroups.contains(feedGroup.id)) {
        it.copy(selectedMoveGroupIds = emptySet())
      } else {
        it.copy(selectedMoveGroupIds = setOf(feedGroup.id))
      }
    }
  }

  private fun onClearMoveGroupSelection() {
    _state.update { it.copy(selectedMoveGroupIds = emptySet(), feedAction = null) }
  }

  private fun onFeedsSortOrderChanged(feedsOrderBy: FeedsOrderBy) {
    _state.update { it.copy(feedsOrderBy = feedsOrderBy) }
  }

  private fun onUngroupClicked() {
    viewModelScope.launch {
      val feedsToUngroup =
        if (_state.value.feedAction != null) {
          setOf(_state.value.feedAction!!)
        } else {
          _state.value.selectedSources
        }

      rssRepository.removeFeedIdsFromGroups(
        groupIds = setOf(groupId),
        feedIds = feedsToUngroup.map { it.id },
      )

      _state.update { it.copy(selectedSources = emptySet(), feedAction = null) }
    }
  }

  private fun onGroupsSelected(groupIds: Set<String>) {
    viewModelScope.launch {
      val feedsToMove =
        if (_state.value.feedAction != null) {
          setOf(_state.value.feedAction!!)
        } else {
          _state.value.selectedSources
        }

      rssRepository.removeFeedIdsFromGroups(
        groupIds = setOf(groupId),
        feedIds = feedsToMove.map { it.id },
      )

      rssRepository.addFeedIdsToGroups(groupIds = groupIds, feedIds = feedsToMove.map { it.id })

      _state.update {
        it.copy(selectedSources = emptySet(), selectedMoveGroupIds = emptySet(), feedAction = null)
      }
    }
  }

  private fun onGroupNameChanged(name: String) {
    viewModelScope.launch { rssRepository.updateGroupName(groupId = groupId, name = name) }
  }
}
