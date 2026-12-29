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
package dev.sasikanth.rss.reader.feeds

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import dev.sasikanth.rss.reader.billing.BillingHandler
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.NavigationDrawerConfig
import dev.sasikanth.rss.reader.core.model.local.PostsType
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.data.refreshpolicy.RefreshPolicy
import dev.sasikanth.rss.reader.data.repository.AudioDownloadRepository
import dev.sasikanth.rss.reader.data.repository.FeedGroupRepository
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.FeedsOrderBy
import dev.sasikanth.rss.reader.data.repository.ObservableActiveSource
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.repository.ReadingHistoryRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.SourceRepository
import dev.sasikanth.rss.reader.data.sync.SyncCoordinator
import dev.sasikanth.rss.reader.data.utils.PostsFilterUtils
import dev.sasikanth.rss.reader.util.DispatchersProvider
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.Constants.MINIMUM_REQUIRED_SEARCH_CHARACTERS
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import me.tatarka.inject.annotations.Inject

@Stable
@Inject
class FeedsViewModel(
  private val dispatchersProvider: DispatchersProvider,
  private val feedRepository: FeedRepository,
  private val feedGroupRepository: FeedGroupRepository,
  private val sourceRepository: SourceRepository,
  private val postRepository: PostRepository,
  private val readingHistoryRepository: ReadingHistoryRepository,
  private val settingsRepository: SettingsRepository,
  private val observableActiveSource: ObservableActiveSource,
  private val refreshPolicy: RefreshPolicy,
  private val billingHandler: BillingHandler,
  private val audioDownloadRepository: AudioDownloadRepository,
  private val syncCoordinator: SyncCoordinator,
) : ViewModel() {

  var searchQuery by mutableStateOf(TextFieldValue())
    private set

  var drawerListScrollIndex: Int = 0
  var drawerListScrollOffset: Int = 0

  private val expandedGroupIdsFlow = MutableStateFlow<Set<String>>(emptySet())
  private val pendingTreeMutationsCount = MutableStateFlow(0)

  @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
  private val feedsSearchResultsFlow =
    combine(
        snapshotFlow { searchQuery }.debounce(500.milliseconds).distinctUntilChangedBy { it.text },
        settingsRepository.postsType,
        refreshPolicy.lastRefreshedAtFlow,
      ) { searchQuery, postsType, dateTime ->
        Triple(searchQuery, postsType, dateTime)
      }
      .flatMapLatest { (searchQuery, postsType, dateTime) ->
        val postsAfter = PostsFilterUtils.postsThresholdTime(postsType, dateTime)
        if (searchQuery.text.length >= MINIMUM_REQUIRED_SEARCH_CHARACTERS) {
          feedsSearchResultsPager(
            transformedSearchQuery = searchQuery.text,
            postsAfter = postsAfter,
          )
        } else {
          flowOf(PagingData.empty())
        }
      }
      .cachedIn(viewModelScope)

  private val _state = MutableStateFlow(FeedsState.DEFAULT)
  val state: StateFlow<FeedsState>
    get() = _state

  private val _effects = MutableSharedFlow<FeedsEffect>(extraBufferCapacity = 4)
  val effects: SharedFlow<FeedsEffect>
    get() = _effects.asSharedFlow()

  init {
    _state.update { it.copy(feedsSearchResults = feedsSearchResultsFlow) }
    init()
  }

  fun dispatch(event: FeedsEvent) {
    when (event) {
      is FeedsEvent.OnDeleteFeed -> onDeleteFeed(event.feed)
      is FeedsEvent.OnToggleFeedSelection -> onToggleSourceSelection(event.source, event.groupId)
      is FeedsEvent.OnSourceAddToGroupClicked -> onSourceAddToGroupClicked(event.source)
      is FeedsEvent.OnSourceMoveToGroupClicked ->
        onSourceMoveToGroupClicked(event.source, event.fromGroupId)
      is FeedsEvent.OnDeleteSourceClicked -> onDeleteSourceClicked(event.source)
      is FeedsEvent.OnMarkSourceAsReadClicked -> onMarkSourceAsReadClicked(event.source)
      is FeedsEvent.OnFeedNameUpdated -> onFeedNameUpdated(event.newFeedName, event.feedId)
      is FeedsEvent.OnGroupNameUpdated -> onGroupNameUpdated(event.newGroupName, event.groupId)
      is FeedsEvent.OnSourcePinClicked -> onSourcePinClicked(event.source)
      FeedsEvent.ClearSearchQuery -> clearSearchQuery()
      is FeedsEvent.SearchQueryChanged -> onSearchQueryChanged(event.searchQuery)
      is FeedsEvent.OnSourceClick -> onSourceClicked(event.source)
      is FeedsEvent.OnToggleGroupExpanded -> onToggleGroupExpanded(event.groupId)
      is FeedsEvent.OnSetGroupExpanded -> onSetGroupExpanded(event.groupId, event.expanded)
      is FeedsEvent.OnUngroupFeedClicked -> onUngroupFeedClicked(event.feedId, event.groupId)
      FeedsEvent.UngroupSelectedFeeds -> onUngroupSelectedFeeds()
      FeedsEvent.TogglePinnedSection -> onTogglePinnedSection()
      is FeedsEvent.OnFeedSortOrderChanged -> onFeedSortOrderChanged(event.feedsOrderBy)
      is FeedsEvent.OnHideFeedsWithoutUnreadPostsChanged ->
        onHideFeedsWithoutUnreadPostsChanged(event.hide)
      is FeedsEvent.OnSourcesTreeUpdated -> onSourcesTreeUpdated(event.mutation)
      is FeedsEvent.OnNavigationDrawerConfigUpdated -> onNavigationDrawerConfigUpdated(event.config)
      is FeedsEvent.OnHomeSelected -> onHomeSelected()
      FeedsEvent.CancelSourcesSelection -> onCancelSourcesSelection()
      FeedsEvent.DeleteSelectedSourcesClicked -> onDeleteSelectedSourcesClicked()
      FeedsEvent.PinSelectedSources -> onPinSelectedSources()
      FeedsEvent.UnPinSelectedSources -> onUnpinSelectedSources()
      is FeedsEvent.UndoUnpinSources -> onUndoUnpinSources(event.sources)
      is FeedsEvent.OnCreateGroup -> onCreateGroup(event.name)
      is FeedsEvent.OnGroupsSelected -> onGroupsSelected(event.groupIds)
      FeedsEvent.OnNewFeedClicked -> {
        viewModelScope.launch {
          val feedsCount = state.value.numberOfFeeds
          val isSubscribed = billingHandler.isSubscribed()
          if (!isSubscribed && feedsCount >= Constants.MAX_FREE_FEEDS) {
            _state.update { it.copy(openPaywall = true) }
            return@launch
          }

          _state.update { it.copy(openAddFeedScreen = true) }
        }
      }
      FeedsEvent.DeleteSelectedSources -> deleteSelectedSources()
      FeedsEvent.OnAddToGroupClicked -> onAddToGroupClicked()
      FeedsEvent.DismissDeleteConfirmation -> dismissDeleteConfirmation()
      is FeedsEvent.OnPinnedSourcePositionChanged ->
        onPinnedSourcePositionChanged(event.newSourcesList)
      is FeedsEvent.MarkOpenPaywallDone -> {
        _state.update { it.copy(openPaywall = false) }
      }
      is FeedsEvent.MarkOpenAddFeedDone -> {
        _state.update { it.copy(openAddFeedScreen = false) }
      }
      is FeedsEvent.MarkOpenGroupSelectionDone -> {
        _state.update { it.copy(openGroupSelection = null) }
      }
    }
  }

  private fun onAddToGroupClicked() {
    viewModelScope.launch {
      val currentState = _state.value
      val sourceToAddToGroup = currentState.sourceToAddToGroup
      val selectedSources = currentState.selectedSources
      val isMovingFromGroup =
        currentState.moveFromGroupId != null ||
          (sourceToAddToGroup == null && currentState.areAllSelectedSourcesGroupedFeeds)

      val groupIds =
        when {
          isMovingFromGroup -> emptySet()
          sourceToAddToGroup != null -> {
            feedGroupRepository.groupIdsForFeed(sourceToAddToGroup.id).toSet()
          }
          selectedSources.size == 1 -> {
            feedGroupRepository.groupIdsForFeed(selectedSources.first().id).toSet()
          }
          else -> {
            emptySet()
          }
        }

      _state.update { it.copy(openGroupSelection = groupIds) }
    }
  }

  private fun onSourceAddToGroupClicked(source: Source) {
    _state.update { it.copy(sourceToAddToGroup = source, moveFromGroupId = null) }
    onAddToGroupClicked()
  }

  private fun onSourceMoveToGroupClicked(source: Source, fromGroupId: String) {
    _state.update { it.copy(sourceToAddToGroup = source, moveFromGroupId = fromGroupId) }
    onAddToGroupClicked()
  }

  private fun init() {
    observeSources()
    observePreferences()
    observeShowUnreadCountPreference()
    observeReadingProgress()
    observeAudioDownloadsSummary()
  }

  private fun observeAudioDownloadsSummary() {
    audioDownloadRepository
      .observeSummary()
      .onEach { summary -> _state.update { it.copy(audioDownloadsSummary = summary) } }
      .launchIn(viewModelScope)
  }

  private fun observeReadingProgress() {
    combine(
        readingHistoryRepository.observeReadingProgress(),
        settingsRepository.dailyReadingGoal,
      ) { summary, dailyGoal ->
        summary.copy(dailyReadingGoal = dailyGoal)
      }
      .distinctUntilChanged()
      .onEach { progress -> _state.update { it.copy(readingProgress = progress) } }
      .launchIn(viewModelScope)
  }

  private fun onPinnedSourcePositionChanged(newSourcesList: List<Source>) {
    viewModelScope.launch {
      _state.update { it.copy(pinnedSources = newSourcesList.toImmutableList()) }
      sourceRepository.updatedSourcePinnedPosition(_state.value.pinnedSources)
    }
  }

  private fun dismissDeleteConfirmation() {
    _state.update { it.copy(showDeleteConfirmation = false, sourceToDelete = null) }
  }

  private fun deleteSelectedSources() {
    val sourcesToDelete = _state.value.sourceToDelete?.let(::setOf) ?: _state.value.selectedSources
    val deletedGroupIds =
      sourcesToDelete.filterIsInstance<FeedGroup>().mapTo(mutableSetOf()) { it.id }
    if (deletedGroupIds.isNotEmpty()) {
      expandedGroupIdsFlow.update { it - deletedGroupIds }
    }
    _state.update {
      it.copy(
        selectedSources = emptySet(),
        selectedFeedGroupContext = emptyMap(),
        expandedGroupIds = expandedGroupIdsFlow.value.toImmutableSet(),
        sourceToAddToGroup = null,
        moveFromGroupId = null,
        sourceToDelete = null,
        showDeleteConfirmation = false,
      )
    }
    viewModelScope.launch {
      sourceRepository.markSourcesAsDeleted(sourcesToDelete)

      if (sourcesToDelete.any { it.id == _state.value.activeSource?.id }) {
        observableActiveSource.clearSelection()
      }
    }
  }

  private fun onGroupsSelected(groupIds: Set<String>) {
    viewModelScope.launch {
      val currentState = _state.value
      val singleSource = currentState.sourceToAddToGroup
      val moveFromGroupId = currentState.moveFromGroupId
      val sourcesToAdd =
        if (singleSource != null) {
          setOf(singleSource)
        } else {
          currentState.selectedSources
        }

      if (singleSource != null && moveFromGroupId != null) {
        feedGroupRepository.removeFeedIdsFromGroups(
          groupIds = setOf(moveFromGroupId),
          feedIds = listOf(singleSource.id),
        )
      } else if (singleSource == null && currentState.areAllSelectedSourcesGroupedFeeds) {
        removeFeedsFromGroupContext(currentState.selectedFeedGroupContext)
      }

      feedGroupRepository.addFeedIdsToGroups(
        groupIds = groupIds,
        feedIds = sourcesToAdd.map { it.id },
      )
      syncCoordinator.triggerPushOnBackground()
      dispatch(FeedsEvent.CancelSourcesSelection)
    }
  }

  private suspend fun removeFeedsFromGroupContext(feedGroupContext: Map<String, Set<String>>) {
    val feedIdsByGroup = mutableMapOf<String, MutableList<String>>()
    feedGroupContext.forEach { (feedId, groupIds) ->
      groupIds.forEach { groupId ->
        feedIdsByGroup.getOrPut(groupId) { mutableListOf() }.add(feedId)
      }
    }
    feedIdsByGroup.forEach { (groupId, feedIds) ->
      feedGroupRepository.removeFeedIdsFromGroups(groupIds = setOf(groupId), feedIds = feedIds)
    }
  }

  private fun onCreateGroup(name: String) {
    viewModelScope.launch { feedGroupRepository.createGroup(name) }
  }

  private fun onSourceClicked(source: Source) {
    viewModelScope.launch {
      if (_state.value.activeSource?.id != source.id) {
        observableActiveSource.changeActiveSource(source)
      }
    }
  }

  private fun onToggleGroupExpanded(groupId: String) {
    expandedGroupIdsFlow.update { current ->
      if (groupId in current) current - groupId else current + groupId
    }
    _state.update { it.copy(expandedGroupIds = expandedGroupIdsFlow.value.toImmutableSet()) }
  }

  private fun onSetGroupExpanded(groupId: String, expanded: Boolean) {
    expandedGroupIdsFlow.update { current ->
      if (expanded) current + groupId else current - groupId
    }
    _state.update { it.copy(expandedGroupIds = expandedGroupIdsFlow.value.toImmutableSet()) }
  }

  private fun onSourcesTreeUpdated(mutation: SourcesTreeMutation) {
    val previousSortOrder = _state.value.feedsSortOrder
    val emptiedGroupIds =
      mutation.visibleRootAfter
        .filterIsInstance<FeedGroup>()
        .filter { it.feedIds.isEmpty() }
        .mapTo(mutableSetOf()) { it.id }
    if (emptiedGroupIds.isNotEmpty()) {
      expandedGroupIdsFlow.update { it - emptiedGroupIds }
    }
    pendingTreeMutationsCount.update { it + 1 }
    _state.update { current ->
      val updatedExpandedFeeds =
        current.expandedGroupFeeds.toMutableMap().apply {
          mutation.affectedGroupFeedsAfter.forEach { (groupId, feeds) ->
            if (groupId in emptiedGroupIds) {
              remove(groupId)
            } else {
              this[groupId] = feeds.toImmutableList()
            }
          }
          emptiedGroupIds.forEach { remove(it) }
        }
      current.copy(
        topLevelSources = mutation.visibleRootAfter.toImmutableList(),
        expandedGroupIds = expandedGroupIdsFlow.value.toImmutableSet(),
        expandedGroupFeeds = updatedExpandedFeeds.toImmutableMap(),
        feedsSortOrder =
          if (mutation.switchToCustomSort) FeedsOrderBy.Custom else current.feedsSortOrder,
      )
    }

    viewModelScope.launch {
      try {
        sourceRepository.applySourcesTreeMutation(
          previousSortOrder = previousSortOrder,
          switchToCustomSort = mutation.switchToCustomSort,
          visibleRootBefore = mutation.visibleRootBefore,
          visibleRootAfter = mutation.visibleRootAfter,
          affectedGroupFeedsBefore = mutation.affectedGroupFeedsBefore,
          affectedGroupFeedsAfter = mutation.affectedGroupFeedsAfter,
          groupMembershipChange = mutation.groupMembershipChange,
        )
        if (mutation.switchToCustomSort && previousSortOrder != FeedsOrderBy.Custom) {
          withContext(dispatchersProvider.io) {
            settingsRepository.updateFeedsSortOrder(FeedsOrderBy.Custom)
          }
          settingsRepository.feedsSortOrder.first { it == FeedsOrderBy.Custom }
        }
        syncCoordinator.triggerPushOnBackground()
      } finally {
        pendingTreeMutationsCount.update { (it - 1).coerceAtLeast(0) }
      }
    }
  }

  private fun onUngroupFeedClicked(feedId: String, groupId: String) {
    viewModelScope.launch {
      feedGroupRepository.removeFeedIdsFromGroups(
        groupIds = setOf(groupId),
        feedIds = listOf(feedId),
      )
      syncCoordinator.triggerPushOnBackground()
    }
  }

  private fun onUngroupSelectedFeeds() {
    val feedGroupContext = _state.value.selectedFeedGroupContext
    if (feedGroupContext.isEmpty()) return
    viewModelScope.launch {
      removeFeedsFromGroupContext(feedGroupContext)
      syncCoordinator.triggerPushOnBackground()
      dispatch(FeedsEvent.CancelSourcesSelection)
    }
  }

  private fun onUnpinSelectedSources() {
    val selectedSources = _state.value.selectedSources
    val pinnedSnapshots =
      selectedSources.mapNotNull { source ->
        _state.value.pinnedSources.find { it.id == source.id }
          ?: source.takeIf { it.pinnedAt != null }
      }
    viewModelScope
      .launch {
        sourceRepository.unpinSources(selectedSources)
        if (pinnedSnapshots.isNotEmpty()) {
          _effects.tryEmit(FeedsEffect.ShowUnpinUndoSnackbar(pinnedSnapshots))
        }
      }
      .invokeOnCompletion { dispatch(FeedsEvent.CancelSourcesSelection) }
  }

  private fun onUndoUnpinSources(sources: List<Source>) {
    viewModelScope.launch { sourceRepository.restorePinnedSources(sources) }
  }

  private fun onPinSelectedSources() {
    viewModelScope
      .launch { sourceRepository.pinSources(_state.value.selectedSources) }
      .invokeOnCompletion { dispatch(FeedsEvent.CancelSourcesSelection) }
  }

  private fun onDeleteSelectedSourcesClicked() {
    _state.update { it.copy(showDeleteConfirmation = true) }
  }

  private fun onDeleteSourceClicked(source: Source) {
    _state.update { it.copy(sourceToDelete = source, showDeleteConfirmation = true) }
  }

  private fun onMarkSourceAsReadClicked(source: Source) {
    viewModelScope.launch {
      val postsAfter =
        PostsFilterUtils.postsThresholdTime(
          postsType = settingsRepository.postsType.first(),
          dateTime = refreshPolicy.lastRefreshedAtFlow.first(),
        )

      when (source) {
        is Feed -> {
          postRepository.markPostsInFeedAsRead(feedIds = listOf(source.id), postsAfter = postsAfter)
        }
        is FeedGroup -> {
          postRepository.markPostsInFeedAsRead(feedIds = source.feedIds, postsAfter = postsAfter)
        }
      }
      syncCoordinator.triggerPushOnBackground()
    }
  }

  private fun onCancelSourcesSelection() {
    _state.update {
      it.copy(
        selectedSources = emptySet(),
        selectedFeedGroupContext = emptyMap(),
        sourceToAddToGroup = null,
        moveFromGroupId = null,
        sourceToDelete = null,
        showDeleteConfirmation = false,
      )
    }
  }

  private fun onHomeSelected() {
    viewModelScope.launch { observableActiveSource.clearSelection() }
  }

  private fun onFeedSortOrderChanged(feedsOrderBy: FeedsOrderBy) {
    viewModelScope.launch {
      withContext(dispatchersProvider.io) { settingsRepository.updateFeedsSortOrder(feedsOrderBy) }
    }
  }

  private fun onHideFeedsWithoutUnreadPostsChanged(hide: Boolean) {
    viewModelScope.launch {
      withContext(dispatchersProvider.io) {
        settingsRepository.toggleHideFeedsWithoutUnreadPosts(hide)
      }
    }
  }

  private fun onTogglePinnedSection() {
    _state.update { it.copy(isPinnedSectionExpanded = !_state.value.isPinnedSectionExpanded) }
  }

  private fun onSearchQueryChanged(searchQuery: TextFieldValue) {
    this.searchQuery = searchQuery
  }

  private fun clearSearchQuery() {
    searchQuery = TextFieldValue()
  }

  private fun onSourcePinClicked(source: Source) {
    val pinnedSnapshot =
      _state.value.pinnedSources.find { it.id == source.id }
        ?: source.takeIf { it.pinnedAt != null }
    viewModelScope.launch {
      sourceRepository.toggleSourcePinStatus(source)
      if (pinnedSnapshot != null) {
        _effects.tryEmit(FeedsEffect.ShowUnpinUndoSnackbar(listOf(pinnedSnapshot)))
      }
    }
  }

  private fun onFeedNameUpdated(newFeedName: String, feedId: String) {
    viewModelScope.launch { feedRepository.updateFeedName(newFeedName, feedId) }
  }

  private fun onGroupNameUpdated(newGroupName: String, groupId: String) {
    viewModelScope.launch {
      feedGroupRepository.updateGroupName(groupId = groupId, name = newGroupName)
    }
  }

  private fun onNavigationDrawerConfigUpdated(config: NavigationDrawerConfig) {
    val normalized = config.normalized()
    _state.update { it.copy(navigationDrawerConfig = normalized) }
    viewModelScope.launch { settingsRepository.updateNavigationDrawerConfig(normalized) }
  }

  private fun onDeleteFeed(feed: Feed) {
    viewModelScope.launch {
      feedRepository.removeFeed(feed.id)
      if (_state.value.activeSource?.id == feed.id) {
        observableActiveSource.clearSelection()
      }
    }
  }

  private fun onToggleSourceSelection(source: Source, groupId: String?) {
    _state.update { current ->
      val selectedFeeds = current.selectedSources
      if (selectedFeeds.any { selectedFeed -> selectedFeed.id == source.id }) {
        current.copy(
          selectedSources = selectedFeeds.filterNot { feed -> feed.id == source.id }.toSet(),
          selectedFeedGroupContext = current.selectedFeedGroupContext - source.id,
          sourceToAddToGroup = null,
          moveFromGroupId = null,
        )
      } else {
        val updatedContext =
          if (source is Feed && groupId != null) {
            val existingGroups = current.selectedFeedGroupContext[source.id].orEmpty()
            current.selectedFeedGroupContext + (source.id to (existingGroups + groupId))
          } else {
            current.selectedFeedGroupContext
          }
        current.copy(
          selectedSources = selectedFeeds + setOf(source),
          selectedFeedGroupContext = updatedContext,
          sourceToAddToGroup = null,
          moveFromGroupId = null,
        )
      }
    }
  }

  @OptIn(ExperimentalCoroutinesApi::class)
  private fun observePreferences() {
    pendingTreeMutationsCount
      .flatMapLatest { pending ->
        if (pending > 0) emptyFlow() else settingsRepository.feedsSortOrder
      }
      .onEach { feedsSortOrder -> _state.update { it.copy(feedsSortOrder = feedsSortOrder) } }
      .launchIn(viewModelScope)

    settingsRepository.hideFeedsWithoutUnreadPosts
      .onEach { hide -> _state.update { it.copy(hideFeedsWithoutUnreadPosts = hide) } }
      .launchIn(viewModelScope)

    settingsRepository.navigationDrawerConfig
      .onEach { config -> _state.update { it.copy(navigationDrawerConfig = config) } }
      .launchIn(viewModelScope)
  }

  @OptIn(ExperimentalCoroutinesApi::class)
  private fun observeSources() {
    val activeSourceFlow = observableActiveSource.activeSource
    val postsTypeFlow = settingsRepository.postsType

    combine(activeSourceFlow, refreshPolicy.lastRefreshedAtFlow, postsTypeFlow) {
        activeSource,
        lastRefreshedAt,
        postsType ->
        Triple(activeSource, lastRefreshedAt, postsType)
      }
      .flatMapLatest { (activeSource, lastRefreshedAt, postsType) ->
        when {
          activeSource?.pinnedAt != null || activeSource == null -> {
            flowOf(activeSource)
          }
          else -> {
            val postsAfter = PostsFilterUtils.postsThresholdTime(postsType, lastRefreshedAt)

            sourceRepository.source(
              id = activeSource.id,
              postsUpperBound = lastRefreshedAt.toInstant(TimeZone.currentSystemDefault()),
              postsAfter = postsAfter,
            )
          }
        }
      }
      .onEach { source -> _state.update { it.copy(activeSource = source) } }
      .launchIn(viewModelScope)

    combine(
        feedRepository.numberOfFeeds(),
        feedGroupRepository.numberOfFeedGroups(),
        feedRepository.issueFeedsCount(),
      ) { numberOfFeeds, numberOfFeedGroups, issueFeedsCount ->
        Triple(numberOfFeeds, numberOfFeedGroups, issueFeedsCount)
      }
      .onEach { (numberOfFeeds, numberOfFeedGroups, issueFeedsCount) ->
        _state.update {
          it.copy(
            numberOfFeeds = numberOfFeeds.toInt(),
            numberOfFeedGroups = numberOfFeedGroups.toInt(),
            issueFeedsCount = issueFeedsCount.toInt(),
          )
        }
      }
      .launchIn(viewModelScope)

    combine(settingsRepository.postsType, refreshPolicy.lastRefreshedAtFlow) { postsType, dateTime
        ->
        Pair(postsType, dateTime)
      }
      .flatMapLatest { (postsType, dateTime) ->
        val postsAfter = PostsFilterUtils.postsThresholdTime(postsType, dateTime)
        feedRepository.numberOfFeedsWithUnreadPosts(
          postsAfter = postsAfter,
          postsUpperBound = dateTime.toInstant(TimeZone.currentSystemDefault()),
        )
      }
      .onEach { count -> _state.update { it.copy(numberOfFeedsWithUnreadPosts = count.toInt()) } }
      .launchIn(viewModelScope)

    combine(settingsRepository.postsType, refreshPolicy.lastRefreshedAtFlow) { postsType, dateTime
        ->
        Pair(postsType, dateTime)
      }
      .flatMapLatest { (postsType, dateTime) ->
        val postsAfter = PostsFilterUtils.postsThresholdTime(postsType, dateTime)
        sourceRepository.pinnedSources(
          postsAfter = postsAfter,
          postsUpperBound = dateTime.toInstant(TimeZone.currentSystemDefault()),
        )
      }
      .map { it.toImmutableList() }
      .onEach { pinnedSources -> _state.update { it.copy(pinnedSources = pinnedSources) } }
      .launchIn(viewModelScope)

    val sourcesQueryParamsFlow =
      combine(
        settingsRepository.postsType,
        settingsRepository.feedsSortOrder,
        settingsRepository.hideFeedsWithoutUnreadPosts,
        refreshPolicy.lastRefreshedAtFlow,
      ) { postsType, feedsSortOrder, hideFeedsWithoutUnreadPosts, dateTime ->
        SourcesQueryParams(
          postsType = postsType,
          feedsSortOrder = feedsSortOrder,
          hideFeedsWithoutUnreadPosts = hideFeedsWithoutUnreadPosts,
          dateTime = dateTime,
        )
      }

    combine(sourcesQueryParamsFlow, pendingTreeMutationsCount) { params, pending ->
        params to pending
      }
      .flatMapLatest { (params, pending) ->
        if (pending > 0) {
          emptyFlow()
        } else {
          val postsAfter = PostsFilterUtils.postsThresholdTime(params.postsType, params.dateTime)
          sourceRepository.topLevelSources(
            postsAfter = postsAfter,
            postsUpperBound = params.dateTime.toInstant(TimeZone.currentSystemDefault()),
            orderBy = params.feedsSortOrder,
            unreadOnly = params.hideFeedsWithoutUnreadPosts,
          )
        }
      }
      .map { it.toImmutableList() }
      .onEach { topLevelSources ->
        val emptiedGroupIds =
          topLevelSources
            .filterIsInstance<FeedGroup>()
            .filter { it.feedIds.isEmpty() }
            .mapTo(mutableSetOf()) { it.id }
        val hadExpandedEmptiedGroups = emptiedGroupIds.any { it in expandedGroupIdsFlow.value }
        if (hadExpandedEmptiedGroups) {
          expandedGroupIdsFlow.update { it - emptiedGroupIds }
        }
        _state.update { current ->
          current.copy(
            topLevelSources = topLevelSources,
            expandedGroupIds =
              if (hadExpandedEmptiedGroups) {
                expandedGroupIdsFlow.value.toImmutableSet()
              } else {
                current.expandedGroupIds
              },
          )
        }
      }
      .launchIn(viewModelScope)

    combine(expandedGroupIdsFlow, sourcesQueryParamsFlow, pendingTreeMutationsCount) {
        expandedGroupIds,
        sourcesParams,
        pending ->
        Triple(expandedGroupIds, sourcesParams, pending)
      }
      .flatMapLatest { (expandedGroupIds, params, pending) ->
        if (pending > 0) {
          emptyFlow()
        } else if (expandedGroupIds.isEmpty()) {
          flowOf(emptyMap())
        } else {
          val postsAfter = PostsFilterUtils.postsThresholdTime(params.postsType, params.dateTime)
          sourceRepository.feedsInGroups(
            groupIds = expandedGroupIds,
            postsAfter = postsAfter,
            postsUpperBound = params.dateTime.toInstant(TimeZone.currentSystemDefault()),
            orderBy = params.feedsSortOrder,
            unreadOnly = params.hideFeedsWithoutUnreadPosts,
          )
        }
      }
      .map { groupedFeeds ->
        groupedFeeds.mapValues { (_, feeds) -> feeds.toImmutableList() }.toImmutableMap()
      }
      .onEach { expandedGroupFeeds ->
        _state.update { it.copy(expandedGroupFeeds = expandedGroupFeeds) }
      }
      .launchIn(viewModelScope)
  }

  private fun feedsSearchResultsPager(transformedSearchQuery: String, postsAfter: Instant) =
    Pager(config = PagingConfig(pageSize = 20)) {
        feedRepository.searchFeed(searchQuery = transformedSearchQuery, postsAfter = postsAfter)
      }
      .flow

  private fun observeShowUnreadCountPreference() {
    settingsRepository.showUnreadPostsCount
      .onEach { value -> _state.update { it.copy(canShowUnreadPostsCount = value) } }
      .launchIn(viewModelScope)
  }

  private data class SourcesQueryParams(
    val postsType: PostsType,
    val feedsSortOrder: FeedsOrderBy,
    val hideFeedsWithoutUnreadPosts: Boolean,
    val dateTime: LocalDateTime,
  )
}
