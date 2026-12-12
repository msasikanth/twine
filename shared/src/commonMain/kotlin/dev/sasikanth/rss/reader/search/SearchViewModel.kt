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
package dev.sasikanth.rss.reader.search

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.SavedSearch
import dev.sasikanth.rss.reader.core.model.local.SearchFilters
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.data.repository.ObservableActiveReaderPost
import dev.sasikanth.rss.reader.data.repository.RssRepository
import dev.sasikanth.rss.reader.data.repository.SavedSearchRepository
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.tatarka.inject.annotations.Inject

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@Stable
@Inject
class SearchViewModel(
  private val rssRepository: RssRepository,
  private val savedSearchRepository: SavedSearchRepository,
  private val observableActiveReaderPost: ObservableActiveReaderPost,
) : ViewModel() {

  val activeReaderPostId: StateFlow<String?> = observableActiveReaderPost.activePostId

  val sources by lazy {
    Pager(config = PagingConfig(pageSize = 20)) { rssRepository.sources() }
      .flow
      .cachedIn(viewModelScope)
  }

  var searchQuery by mutableStateOf(TextFieldValue())
    private set

  var searchSortOrder by mutableStateOf(SearchSortOrder.Relevance)
    private set

  var selectedSource by mutableStateOf<Source?>(null)
    private set

  var filters by mutableStateOf(SearchFilters.DEFAULT)
    private set

  private var loadAuthorsJob: Job? = null
  private var skipNextQueryDebounce: Boolean = false

  private val activeSearch = MutableStateFlow<ActiveSearch?>(null)

  private val searchResultsFlow =
    activeSearch
      .flatMapLatest { search ->
        if (search == null || (search.hasSourceFilter && search.sourceIds.isEmpty())) {
          flowOf(PagingData.empty())
        } else {
          Pager(config = PagingConfig(pageSize = 20)) {
              rssRepository.search(
                searchQuery = search.query,
                sortOrder = search.sortOrder,
                sourceIds = search.sourceIds,
                filters = search.filters,
              )
            }
            .flow
        }
      }
      .cachedIn(viewModelScope)

  private val _state = MutableStateFlow(SearchState.DEFAULT.copy(searchResults = searchResultsFlow))
  val state: StateFlow<SearchState>
    get() = _state

  init {
    val searchQueryFlow =
      snapshotFlow { searchQuery.text }
        .map { it.trim() }
        .distinctUntilChanged()
        .debounce { text ->
          if (text.isEmpty() || skipNextQueryDebounce) {
            skipNextQueryDebounce = false
            0L
          } else {
            300L
          }
        }
    val searchSortOrderFlow = snapshotFlow { searchSortOrder }
    val selectedSourceFlow = snapshotFlow { selectedSource }
    val filtersFlow = snapshotFlow { filters }

    combine(searchQueryFlow, searchSortOrderFlow, selectedSourceFlow, filtersFlow) {
        query,
        sortOrder,
        selectedSource,
        currentFilters ->
        SearchParameters(query, sortOrder, selectedSource, currentFilters)
      }
      .distinctUntilChanged()
      .onEach { (query, sortOrder, selectedSource, currentFilters) ->
        val hasActiveFilters = selectedSource != null || currentFilters.hasActiveFilters
        if (query.isNotEmpty() || hasActiveFilters) {
          val sourceIds =
            when (selectedSource) {
              is Feed -> listOf(selectedSource.id)
              is FeedGroup -> selectedSource.feedIds
              else -> emptyList()
            }
          val effectiveSortOrder =
            if (query.isEmpty() && sortOrder == SearchSortOrder.Relevance) {
              SearchSortOrder.Newest
            } else {
              sortOrder
            }
          dispatch(
            SearchEvent.SearchPosts(
              query = query,
              searchSortOrder = effectiveSortOrder,
              sourceIds = sourceIds,
              filters = currentFilters,
              hasSourceFilter = selectedSource != null,
            )
          )
        } else {
          dispatch(SearchEvent.ClearSearchResults)
        }
      }
      .launchIn(viewModelScope)

    savedSearchRepository
      .savedSearches()
      .onEach { searches ->
        _state.update { current ->
          val activeId = current.activeSavedSearchId?.takeIf { id -> searches.any { it.id == id } }
          current.copy(
            savedSearches = searches.toImmutableList(),
            hasLoadedSavedSearches = true,
            activeSavedSearchId = activeId,
          )
        }
      }
      .launchIn(viewModelScope)
  }

  fun dispatch(event: SearchEvent) {
    when (event) {
      is SearchEvent.SearchQueryChanged -> {
        skipNextQueryDebounce = false
        val previousText = searchQuery.text
        searchQuery = event.query
        if (event.query.text != previousText) {
          val trimmed = event.query.text.trim()
          val isPendingQueryChange = trimmed.isNotEmpty() && trimmed != activeSearch.value?.query
          _state.update { it.copy(searchInProgress = isPendingQueryChange) }
        }
      }
      is SearchEvent.SearchPosts ->
        searchPosts(
          query = event.query,
          sortOrder = event.searchSortOrder,
          sourceIds = event.sourceIds,
          filters = event.filters,
          hasSourceFilter = event.hasSourceFilter,
        )
      SearchEvent.ClearSearchResults -> clearSearchResults()
      is SearchEvent.SearchSortOrderChanged -> {
        searchSortOrder = event.searchSortOrder
        _state.update { it.copy(searchSortOrder = event.searchSortOrder) }
      }
      SearchEvent.ClearSearchQuery -> {
        searchQuery = TextFieldValue()
        _state.update { it.copy(searchInProgress = false) }
      }
      SearchEvent.ClearAllFilters -> {
        selectedSource = null
        filters = SearchFilters.DEFAULT
        _state.update {
          it.copy(selectedSource = null, filters = SearchFilters.DEFAULT, authorSearchQuery = "")
        }
      }
      is SearchEvent.OnPostBookmarkClick -> onPostBookmarkClick(event.post)
      is SearchEvent.UpdatePostReadStatus ->
        updatePostReadStatus(event.postId, event.updatedReadStatus)
      is SearchEvent.OnSourceChanged -> {
        selectedSource = event.source
        _state.update { it.copy(selectedSource = event.source) }
      }
      is SearchEvent.OnReadStatusChanged -> {
        updateFilters { it.copy(readStatus = event.readStatus) }
      }
      is SearchEvent.OnOnlyBookmarkedChanged -> {
        updateFilters { it.copy(onlyBookmarked = event.onlyBookmarked) }
      }
      is SearchEvent.OnContentTypeChanged -> {
        updateFilters { it.copy(contentType = event.contentType) }
      }
      is SearchEvent.OnDateRangeChanged -> {
        updateFilters { it.copy(dateRange = event.dateRange) }
      }
      is SearchEvent.OnAuthorChanged -> {
        updateFilters {
          it.copy(author = event.author?.trim()?.takeIf { name -> name.isNotEmpty() })
        }
      }
      is SearchEvent.AuthorSearchQueryChanged -> {
        _state.update { it.copy(authorSearchQuery = event.query) }
        loadAuthors(event.query)
      }
      SearchEvent.LoadAuthors -> {
        _state.update { it.copy(authorSearchQuery = "") }
        loadAuthors("")
      }
      is SearchEvent.ApplySavedSearch -> applySavedSearch(event.savedSearch)
      is SearchEvent.SaveSearch -> saveSearch(event.name, event.updateExisting)
      is SearchEvent.RenameSavedSearch -> renameSavedSearch(event.id, event.name)
      is SearchEvent.DeleteSavedSearch -> deleteSavedSearch(event.id)
      SearchEvent.DismissMissingSavedSourceWarning -> {
        _state.update { it.copy(missingSavedSourceWarning = false) }
      }
    }
  }

  private fun updateFilters(transform: (SearchFilters) -> SearchFilters) {
    val updated = transform(filters)
    filters = updated
    _state.update { it.copy(filters = updated) }
  }

  private fun loadAuthors(query: String) {
    loadAuthorsJob?.cancel()
    val currentSearchQuery = searchQuery.text.trim()
    val currentSource = selectedSource
    val currentFilters = filters
    val sourceIds =
      when (currentSource) {
        is Feed -> listOf(currentSource.id)
        is FeedGroup -> currentSource.feedIds
        else -> emptyList()
      }
    loadAuthorsJob =
      viewModelScope.launch {
        val authors =
          if (currentSource != null && sourceIds.isEmpty()) {
            emptyList()
          } else {
            rssRepository.searchAuthors(
              query = query,
              searchQuery = currentSearchQuery,
              sourceIds = sourceIds,
              filters = currentFilters,
            )
          }
        _state.update { it.copy(availableAuthors = authors.toImmutableList()) }
      }
  }

  private fun updatePostReadStatus(postId: String, updatedReadStatus: Boolean) {
    viewModelScope.launch {
      rssRepository.updatePostReadStatus(read = updatedReadStatus, id = postId)
    }
  }

  private fun onPostBookmarkClick(post: ResolvedPost) {
    viewModelScope.launch {
      rssRepository.updateBookmarkStatus(bookmarked = !post.bookmarked, id = post.id)
    }
  }

  private fun applySavedSearch(savedSearch: SavedSearch) {
    viewModelScope.launch {
      val resolvedSource =
        savedSearch.sourceId?.let { sourceId -> rssRepository.source(sourceId).firstOrNull() }
      val isSourceMissing = savedSearch.sourceId != null && resolvedSource == null

      if (savedSearch.query.trim() != searchQuery.text.trim()) {
        skipNextQueryDebounce = true
      }
      searchQuery =
        TextFieldValue(text = savedSearch.query, selection = TextRange(savedSearch.query.length))
      searchSortOrder = savedSearch.sortOrder
      selectedSource = resolvedSource
      filters = savedSearch.filters

      _state.update {
        it.copy(
          searchSortOrder = savedSearch.sortOrder,
          selectedSource = resolvedSource,
          filters = savedSearch.filters,
          activeSavedSearchId = savedSearch.id,
          missingSavedSourceWarning = isSourceMissing,
          searchInProgress = false,
        )
      }

      savedSearchRepository.markUsed(savedSearch.id)
    }
  }

  private fun saveSearch(name: String, updateExisting: Boolean) {
    val trimmedName = name.trim()
    if (trimmedName.isEmpty()) return

    val trimmedQuery = searchQuery.text.trim()
    val currentSortOrder = searchSortOrder
    val currentSourceId = selectedSource?.id
    val currentFilters = filters
    val existingId = if (updateExisting) _state.value.activeSavedSearchId else null

    viewModelScope.launch {
      val saved =
        savedSearchRepository.save(
          name = trimmedName,
          query = trimmedQuery,
          sortOrder = currentSortOrder,
          sourceId = currentSourceId,
          filters = currentFilters,
          existingId = existingId,
        )
      _state.update { it.copy(activeSavedSearchId = saved.id) }
    }
  }

  private fun renameSavedSearch(id: String, name: String) {
    viewModelScope.launch { savedSearchRepository.rename(id = id, name = name) }
  }

  private fun deleteSavedSearch(id: String) {
    viewModelScope.launch {
      savedSearchRepository.delete(id = id)
      _state.update { current ->
        if (current.activeSavedSearchId == id) {
          current.copy(activeSavedSearchId = null)
        } else {
          current
        }
      }
    }
  }

  private fun clearSearchResults() {
    activeSearch.value = null
    _state.update {
      it.copy(searchInProgress = false, activeSearch = null, activeSavedSearchId = null)
    }
  }

  private fun searchPosts(
    query: String,
    sortOrder: SearchSortOrder,
    sourceIds: List<String>,
    filters: SearchFilters,
    hasSourceFilter: Boolean,
  ) {
    val nextSearch =
      ActiveSearch(
        query = query,
        sortOrder = sortOrder,
        sourceIds = sourceIds,
        filters = filters,
        hasSourceFilter = hasSourceFilter,
      )
    activeSearch.value = nextSearch
    _state.update { it.copy(searchInProgress = false, activeSearch = nextSearch) }
  }

  private data class SearchParameters(
    val query: String,
    val sortOrder: SearchSortOrder,
    val selectedSource: Source?,
    val filters: SearchFilters,
  )
}
