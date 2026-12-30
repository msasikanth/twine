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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.PagingData
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.app.LocalSnackbarHostState
import dev.sasikanth.rss.reader.components.DesktopScrollbarContentEndPadding
import dev.sasikanth.rss.reader.components.EInkListPaginationBar
import dev.sasikanth.rss.reader.components.E_INK_LIST_PAGINATION_BAR_HEIGHT
import dev.sasikanth.rss.reader.components.NewArticlesScrollToTopButton
import dev.sasikanth.rss.reader.components.SubHeader
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.components.TwineLoadingIndicator
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.SavedSearch
import dev.sasikanth.rss.reader.core.model.local.SearchDateRange
import dev.sasikanth.rss.reader.core.model.local.SearchReadStatus
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder.Newest
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.home.ui.PostItemActions
import dev.sasikanth.rss.reader.home.ui.PostListExitController
import dev.sasikanth.rss.reader.home.ui.PostListItem
import dev.sasikanth.rss.reader.home.ui.PostListKey
import dev.sasikanth.rss.reader.home.ui.PostMetadataConfig
import dev.sasikanth.rss.reader.home.ui.ReaderExitDecision
import dev.sasikanth.rss.reader.home.ui.animatePostItem
import dev.sasikanth.rss.reader.home.ui.rememberItemAnimationsEnabled
import dev.sasikanth.rss.reader.home.ui.rememberPostListKeyboardSelection
import dev.sasikanth.rss.reader.home.ui.rememberStructuralCrossfadeAlpha
import dev.sasikanth.rss.reader.home.ui.resolveReaderExitDecision
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.resources.icons.Search
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.search.SearchEvent
import dev.sasikanth.rss.reader.search.SearchState
import dev.sasikanth.rss.reader.search.SearchViewModel
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.ui.lightEnterVertical
import dev.sasikanth.rss.reader.ui.postItemCollapse
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.LocalRootWindowSizeClass
import dev.sasikanth.rss.reader.utils.VolumeKeyPagingHandler
import dev.sasikanth.rss.reader.utils.jumpScrollPage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.savedSearchMissingSource
import twine.shared.generated.resources.savedSearchMissingSourceOnly
import twine.shared.generated.resources.searchClearFilters
import twine.shared.generated.resources.searchNoResults
import twine.shared.generated.resources.searchResultsCount

@Composable
internal fun SearchScreen(
  searchViewModel: SearchViewModel,
  goBack: () -> Unit,
  openPost:
    (fromScreen: ReaderScreenArgs.FromScreen.Search, postIndex: Int, post: ResolvedPost) -> Unit,
  modifier: Modifier = Modifier,
  useMenuIcon: Boolean = false,
  isDrawerOpen: Boolean = false,
  onSearchResultsEmpty: () -> Unit = {},
  onReaderExitDecision: (ReaderExitDecision, ReaderScreenArgs.FromScreen.Search) -> Unit = { _, _ ->
  },
  shortcutsEnabled: Boolean = true,
) {
  val state by searchViewModel.state.collectAsStateWithLifecycle()
  val activeReaderPostId by searchViewModel.activeReaderPostId.collectAsStateWithLifecycle()
  val pendingReaderExitPostIds by
    searchViewModel.pendingReaderExitPostIds.collectAsStateWithLifecycle()
  val searchResults = state.searchResults.collectAsLazyPagingItems()

  SearchContent(
    state = state,
    searchResults = searchResults,
    sourcesProvider = { searchViewModel.sources },
    searchQueryState = searchViewModel.searchQueryState,
    searchSortOrder = searchViewModel.searchSortOrder,
    dispatch = searchViewModel::dispatch,
    goBack = goBack,
    openPost = openPost,
    modifier = modifier,
    activeReaderPostId = activeReaderPostId,
    pendingReaderExitPostIds = pendingReaderExitPostIds,
    useMenuIcon = useMenuIcon,
    isDrawerOpen = isDrawerOpen,
    onSearchResultsEmpty = onSearchResultsEmpty,
    onReaderExitDecision = onReaderExitDecision,
    shortcutsEnabled = shortcutsEnabled,
  )
}

@Composable
private fun SearchContent(
  state: SearchState,
  searchResults: LazyPagingItems<ResolvedPost>,
  sourcesProvider: () -> Flow<PagingData<Source>>,
  searchQueryState: TextFieldState,
  searchSortOrder: SearchSortOrder,
  dispatch: (SearchEvent) -> Unit,
  goBack: () -> Unit,
  openPost:
    (fromScreen: ReaderScreenArgs.FromScreen.Search, postIndex: Int, post: ResolvedPost) -> Unit,
  modifier: Modifier = Modifier,
  activeReaderPostId: String? = null,
  pendingReaderExitPostIds: Set<String> = emptySet(),
  useMenuIcon: Boolean = false,
  isDrawerOpen: Boolean = false,
  onSearchResultsEmpty: () -> Unit = {},
  onReaderExitDecision: (ReaderExitDecision, ReaderScreenArgs.FromScreen.Search) -> Unit = { _, _ ->
  },
  shortcutsEnabled: Boolean = true,
) {
  val listState = rememberLazyListState()
  val savedSearchesListState = rememberLazyListState()
  val sourcePickerListState = rememberLazyListState()
  val coroutineScope = rememberCoroutineScope()
  val exitController = remember { PostListExitController() }
  val itemAnimationsEnabled = rememberItemAnimationsEnabled(state.activeSearch)
  val structuralAlpha = rememberStructuralCrossfadeAlpha(state.activeSearch)
  val showScrollToTop by
    remember(searchResults, listState) {
      derivedStateOf { listState.firstVisibleItemIndex > 0 && searchResults.itemCount > 0 }
    }
  val layoutDirection = LocalLayoutDirection.current
  val linkHandler = LocalLinkHandler.current
  val focusManager = LocalFocusManager.current
  val snackbarHostState = LocalSnackbarHostState.current
  val missingSavedSourceMessage = stringResource(Res.string.savedSearchMissingSource)
  val missingSavedSourceOnlyMessage = stringResource(Res.string.savedSearchMissingSourceOnly)
  val isExpandedWidth =
    LocalRootWindowSizeClass.current.isWidthAtLeastBreakpoint(
      WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND
    )
  val currentOnSearchResultsEmpty by rememberUpdatedState(onSearchResultsEmpty)
  val currentOnReaderExitDecision by rememberUpdatedState(onReaderExitDecision)
  val currentActiveReaderPostId by rememberUpdatedState(activeReaderPostId)
  val currentState by rememberUpdatedState(state)
  val currentSearchSortOrder by rememberUpdatedState(searchSortOrder)
  val handledReaderExitIds = remember { mutableSetOf<String>() }

  val currentDispatch by rememberUpdatedState(dispatch)

  LaunchedEffect(state.missingSavedSourceWarning, state.missingSavedSourceFallbackToAll) {
    if (state.missingSavedSourceWarning) {
      snackbarHostState.showSnackbar(
        if (state.missingSavedSourceFallbackToAll) {
          missingSavedSourceMessage
        } else {
          missingSavedSourceOnlyMessage
        }
      )
      currentDispatch(SearchEvent.DismissMissingSavedSourceWarning)
    }
  }

  LaunchedEffect(state.activeSearch) { exitController.clearAll() }

  LaunchedEffect(state.exitingPostIds) {
    val exitingIds = state.exitingPostIds
    handledReaderExitIds.retainAll(exitingIds)
    if (exitingIds.isEmpty()) return@LaunchedEffect
    val readerPostId = currentActiveReaderPostId
    if (
      readerPostId != null && readerPostId in exitingIds && handledReaderExitIds.add(readerPostId)
    ) {
      val snapshot = searchResults.itemSnapshotList
      val latestState = currentState
      val activeSearch = latestState.activeSearch
      val activeFilters = activeSearch?.filters ?: latestState.filters
      val decision =
        resolveReaderExitDecision(
          placeholdersBefore = snapshot.placeholdersBefore,
          items = snapshot.items,
          activeReaderPostId = readerPostId,
          newlyExitingPostIds = exitingIds,
          requireUnread = activeFilters.readStatus == SearchReadStatus.Unread,
        )
      currentOnReaderExitDecision(
        decision,
        ReaderScreenArgs.FromScreen.Search(
          searchQuery = activeSearch?.query ?: searchQueryState.text.toString(),
          sortOrder = activeSearch?.sortOrder ?: currentSearchSortOrder,
          sourceIds = activeSearch?.sourceIds.orEmpty(),
          onlyBookmarked = activeFilters.onlyBookmarked,
          onlyUnread = activeFilters.readStatus == SearchReadStatus.Unread,
          filters = activeFilters,
        ),
      )
    }
    val visibleIds =
      listState.layoutInfo.visibleItemsInfo
        .mapNotNull { info -> (info.key as? String)?.let(PostListKey::decodePostId) }
        .toSet()
    val offscreenIds = exitingIds.filter { it !in visibleIds }.toSet()
    if (offscreenIds.isNotEmpty()) {
      currentDispatch(SearchEvent.FinishPostExits(offscreenIds))
    }
    exitingIds
      .filter { it in visibleIds && !exitController.isExiting(it) }
      .forEach { postId ->
        exitController.startSingleExit(
          scope = coroutineScope,
          postId = postId,
          playReadBeat = true,
        ) { finishedId ->
          currentDispatch(SearchEvent.FinishPostExits(setOf(finishedId)))
        }
      }
  }

  LaunchedEffect(pendingReaderExitPostIds, state.filters.readStatus) {
    if (pendingReaderExitPostIds.isEmpty()) return@LaunchedEffect
    withFrameNanos {}
    if (state.filters.readStatus != SearchReadStatus.Unread) {
      currentDispatch(SearchEvent.StartReaderPostExits(emptySet(), pendingReaderExitPostIds))
      return@LaunchedEffect
    }
    val visibleIds =
      listState.layoutInfo.visibleItemsInfo
        .mapNotNull { info -> (info.key as? String)?.let(PostListKey::decodePostId) }
        .toSet()
    val visiblePendingIds = pendingReaderExitPostIds.filter { it in visibleIds }.toSet()
    currentDispatch(SearchEvent.StartReaderPostExits(visiblePendingIds, pendingReaderExitPostIds))
  }

  val hasActiveExits = exitController.hasActiveExits || state.exitingPostIds.isNotEmpty()
  val isLoading =
    searchResults.itemCount == 0 &&
      (state.searchInProgress ||
        (state.hasActiveSearch && searchResults.loadState.refresh is LoadState.Loading))
  val isNoResults =
    state.hasActiveSearch &&
      !state.searchInProgress &&
      searchResults.itemCount == 0 &&
      searchResults.loadState.refresh is LoadState.NotLoading
  val showNoResultsEmpty = isNoResults && !hasActiveExits
  val isSearchEmpty = !state.hasActiveSearch || showNoResultsEmpty
  LaunchedEffect(isSearchEmpty) {
    if (isSearchEmpty) {
      currentOnSearchResultsEmpty()
    }
  }

  val onOpenComments: (String) -> Unit =
    remember(coroutineScope, linkHandler) {
      { link -> coroutineScope.launch { linkHandler.openLink(link) } }
    }
  val openSearchPost: (Int, ResolvedPost) -> Unit =
    remember(state.activeSearch, state.filters, searchQueryState, searchSortOrder, openPost) {
      { index, post ->
        val activeSearch = state.activeSearch
        val activeFilters = activeSearch?.filters ?: state.filters
        openPost(
          ReaderScreenArgs.FromScreen.Search(
            searchQuery = activeSearch?.query ?: searchQueryState.text.toString(),
            sortOrder = activeSearch?.sortOrder ?: searchSortOrder,
            sourceIds = activeSearch?.sourceIds.orEmpty(),
            onlyBookmarked = activeFilters.onlyBookmarked,
            onlyUnread = activeFilters.readStatus == SearchReadStatus.Unread,
            filters = activeFilters,
          ),
          index,
          post,
        )
      }
    }

  val selectedPostIndex =
    rememberPostListKeyboardSelection(
      postsProvider = { searchResults },
      listState = listState,
      enabled =
        shortcutsEnabled &&
          !isLoading &&
          !isNoResults &&
          state.hasActiveSearch &&
          searchResults.itemCount > 0,
      headerOffset = 1,
      resetKey = state.activeSearch,
      onOpenPost = openSearchPost,
      onToggleBookmark = { post -> dispatch(SearchEvent.OnPostBookmarkClick(post)) },
      onToggleRead = { post -> dispatch(SearchEvent.UpdatePostReadStatus(post.id, !post.read)) },
      onOpenInBrowser = { post -> coroutineScope.launch { linkHandler.openLink(post.link) } },
    )

  var showFiltersSheet by remember { mutableStateOf(false) }
  var showSourcePicker by remember { mutableStateOf(false) }
  var showAuthorPicker by remember { mutableStateOf(false) }
  var showCustomDatePicker by remember { mutableStateOf(false) }
  var showSaveSearchSheet by remember { mutableStateOf(false) }
  var savedSearchToRename by remember { mutableStateOf<SavedSearch?>(null) }
  var returnToFiltersSheet by remember { mutableStateOf(false) }
  val blockImages = LocalBlockImage.current
  val isSavedSearchSynced = state.activeSavedSearch != null && !state.isActiveSavedSearchModified

  fun closeSubPickerAndReturnIfNeeded(closePicker: () -> Unit) {
    closePicker()
    if (returnToFiltersSheet) {
      returnToFiltersSheet = false
      showFiltersSheet = true
    }
  }

  Scaffold(
    modifier = modifier,
    topBar = {
      Column(
        Modifier.windowInsetsPadding(
          WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
        )
      ) {
        Spacer(Modifier.requiredHeight(12.dp))

        SearchBar(
          queryState = searchQueryState,
          sortOrder = searchSortOrder,
          hasActiveFilters = state.hasActiveFilters,
          activeFilterCount = state.activeFilterCount,
          isFiltersSheetOpen = showFiltersSheet,
          hasLoadedSavedSearches = state.hasLoadedSavedSearches,
          hasSavedSearches = state.savedSearches.isNotEmpty(),
          onBackClick = goBack,
          onClearClick = { dispatch(SearchEvent.ClearSearchQuery) },
          onSortOrderChange = { dispatch(SearchEvent.SearchSortOrderChanged(it)) },
          onFiltersClick = { showFiltersSheet = true },
          useMenuIcon = useMenuIcon,
          isDrawerOpen = isDrawerOpen,
        )

        if (state.hasActiveFilters) {
          ActiveSearchFilterChips(
            selectedSource = state.selectedSource,
            filters = state.filters,
            onSourceClick = {
              returnToFiltersSheet = false
              showSourcePicker = true
            },
            onClearSourceClick = { dispatch(SearchEvent.OnSourceChanged(null)) },
            onReadStatusChange = { dispatch(SearchEvent.OnReadStatusChanged(it)) },
            onOnlyBookmarkedChange = { dispatch(SearchEvent.OnOnlyBookmarkedChanged(it)) },
            onContentTypeChange = { dispatch(SearchEvent.OnContentTypeChanged(it)) },
            onDateRangeChange = { dispatch(SearchEvent.OnDateRangeChanged(it)) },
            onOpenCustomDateRange = {
              returnToFiltersSheet = false
              showCustomDatePicker = true
            },
            onAuthorClick = {
              returnToFiltersSheet = false
              dispatch(SearchEvent.LoadAuthors)
              showAuthorPicker = true
            },
            onClearAuthorClick = { dispatch(SearchEvent.OnAuthorChanged(null)) },
          )
        }

        Spacer(Modifier.requiredHeight(8.dp))
      }
    },
    content = { padding ->
      val scrollbarHoverState = rememberScrollbarHoverState()
      val eInkMode = LocalEInkMode.current
      val isEInkMode = eInkMode.enabled

      VolumeKeyPagingHandler(
        enabled =
          isEInkMode &&
            eInkMode.volumeKeyPaging &&
            shortcutsEnabled &&
            !showFiltersSheet &&
            !showSourcePicker &&
            !showSaveSearchSheet,
        onPageUp = { coroutineScope.launch { listState.jumpScrollPage(forward = false) } },
        onPageDown = { coroutineScope.launch { listState.jumpScrollPage(forward = true) } },
      )

      Box(modifier = Modifier.fillMaxSize().trackScrollbarHover(scrollbarHoverState)) {
        LaunchedEffect(state.activeSearch) {
          if (listState.firstVisibleItemIndex > 0) {
            if (isEInkMode) listState.scrollToItem(0) else listState.animateScrollToItem(0)
          }
        }

        when {
          isLoading -> {
            Box(
              modifier = Modifier.fillMaxSize().padding(padding),
              contentAlignment = Alignment.Center,
            ) {
              TwineLoadingIndicator(color = AppTheme.colorScheme.primary)
            }
          }
          isNoResults && !hasActiveExits -> {
            AnimatedVisibility(
              visible = showNoResultsEmpty,
              enter = if (isEInkMode) EnterTransition.None else lightEnterVertical(),
              exit =
                if (isEInkMode) ExitTransition.None
                else fadeOut(animationSpec = FloatingExitEffectSpec),
              modifier = Modifier.fillMaxSize().padding(padding),
            ) {
              SearchEmptyState(
                hasActiveFilters = state.hasActiveFilters,
                isSaved = isSavedSearchSynced,
                onSaveSearch = { showSaveSearchSheet = true },
                onClearFilters = { dispatch(SearchEvent.ClearAllFilters) },
                modifier = Modifier.fillMaxSize(),
              )
            }
          }
          !state.hasActiveSearch && !state.searchInProgress && state.savedSearches.isNotEmpty() -> {
            SavedSearchesList(
              savedSearches = state.savedSearches,
              savedSearchSourceNames = state.savedSearchSourceNames,
              listState = savedSearchesListState,
              contentPadding =
                PaddingValues(
                  top = padding.calculateTopPadding(),
                  end = DesktopScrollbarContentEndPadding,
                  bottom = padding.calculateBottomPadding() + 80.dp,
                ),
              onSavedSearchClick = { savedSearch ->
                focusManager.clearFocus()
                dispatch(SearchEvent.ApplySavedSearch(savedSearch))
              },
              onRenameClick = { savedSearch -> savedSearchToRename = savedSearch },
              onDeleteClick = { savedSearch ->
                dispatch(SearchEvent.DeleteSavedSearch(savedSearch.id))
              },
              modifier =
                Modifier.fillMaxSize()
                  .edgeToEdgeBottomFade(scrollableState = savedSearchesListState),
            )

            VerticalScrollbar(
              listState = savedSearchesListState,
              hoverState = scrollbarHoverState,
              modifier =
                Modifier.align(Alignment.CenterEnd)
                  .fillMaxHeight()
                  .padding(
                    top = padding.calculateTopPadding() + 4.dp,
                    bottom = padding.calculateBottomPadding() + 8.dp,
                    end = 3.dp,
                  ),
            )
          }
          else -> {
            LazyColumn(
              modifier =
                Modifier.fillMaxSize()
                  .padding(top = padding.calculateTopPadding())
                  .graphicsLayer { alpha = structuralAlpha() }
                  .edgeToEdgeBottomFade(scrollableState = listState),
              contentPadding =
                PaddingValues(
                  end = DesktopScrollbarContentEndPadding,
                  bottom = padding.calculateBottomPadding() + 80.dp,
                ),
              state = listState,
            ) {
              val itemCount = searchResults.itemCount
              if (itemCount > 0) {
                item(key = "SearchResultsHeader", contentType = "SubHeader") {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    SubHeader(
                      text =
                        pluralStringResource(Res.plurals.searchResultsCount, itemCount, itemCount),
                      modifier = Modifier.weight(1f),
                    )
                    SaveSearchActionButton(
                      isSaved = isSavedSearchSynced,
                      onClick = { showSaveSearchSheet = true },
                    )
                  }
                }
              }

              items(
                count = itemCount,
                key = searchResults.itemKey { PostListKey.encode(it) },
                contentType = { "PostListItem" },
              ) { index ->
                val post = searchResults[index]
                if (post != null) {
                  val postActions =
                    remember(post, index, openSearchPost, dispatch, onOpenComments) {
                      PostItemActions(
                        onClick = { openSearchPost(index, post) },
                        onBookmarkClick = { dispatch(SearchEvent.OnPostBookmarkClick(post)) },
                        onCommentsClick = { post.commentsLink?.let(onOpenComments) },
                        onToggleRead = { updatedReadStatus ->
                          dispatch(SearchEvent.UpdatePostReadStatus(post.id, updatedReadStatus))
                        },
                      )
                    }
                  val isExiting = exitController.isExiting(post.id)
                  PostListItem(
                    modifier =
                      Modifier.then(
                          if (itemAnimationsEnabled && !isExiting) animatePostItem() else Modifier
                        )
                        .postItemCollapse { exitController.progressOf(post.id) },
                    item = post,
                    actions = postActions,
                    highlighted =
                      (isExpandedWidth && post.id == activeReaderPostId) ||
                        index == selectedPostIndex,
                    reduceReadItemAlpha = true,
                    postMetadataConfig = SearchPostMetadataConfig,
                    blockImages = blockImages,
                    sharedElementScope = PostSharedElementScope.Search,
                  )
                } else {
                  Spacer(Modifier.requiredHeight(144.dp))
                }
              }
            }

            NewArticlesScrollToTopButton(
              unreadSinceLastSync = null,
              canShowScrollToTop = showScrollToTop,
              modifier =
                Modifier.padding(
                  end = padding.calculateEndPadding(layoutDirection) + 16.dp,
                  bottom =
                    padding.calculateBottomPadding() +
                      16.dp +
                      if (isEInkMode) E_INK_LIST_PAGINATION_BAR_HEIGHT else 0.dp,
                ),
              onLoadNewArticlesClick = {},
            ) {
              if (isEInkMode) listState.scrollToItem(0) else listState.animateScrollToItem(0)
            }

            if (isEInkMode) {
              EInkListPaginationBar(
                listState = listState,
                modifier = Modifier.align(Alignment.BottomCenter),
              )
            }

            VerticalScrollbar(
              listState = listState,
              hoverState = scrollbarHoverState,
              modifier =
                Modifier.align(Alignment.CenterEnd)
                  .fillMaxHeight()
                  .padding(
                    top = padding.calculateTopPadding() + 4.dp,
                    bottom = padding.calculateBottomPadding() + 8.dp,
                    end = 3.dp,
                  ),
            )
          }
        }
      }
    },
    containerColor = Color.Transparent,
    contentColor = Color.Unspecified,
  )

  if (showFiltersSheet) {
    SearchFiltersSheet(
      selectedSource = state.selectedSource,
      filters = state.filters,
      hasActiveFilters = state.hasActiveFilters,
      onDismiss = { showFiltersSheet = false },
      onResetAll = { dispatch(SearchEvent.ClearAllFilters) },
      onOpenSourcePicker = {
        showFiltersSheet = false
        returnToFiltersSheet = true
        showSourcePicker = true
      },
      onClearSource = { dispatch(SearchEvent.OnSourceChanged(null)) },
      onReadStatusChange = { dispatch(SearchEvent.OnReadStatusChanged(it)) },
      onOnlyBookmarkedChange = { dispatch(SearchEvent.OnOnlyBookmarkedChanged(it)) },
      onContentTypeChange = { dispatch(SearchEvent.OnContentTypeChanged(it)) },
      onDateRangeChange = { dispatch(SearchEvent.OnDateRangeChanged(it)) },
      onOpenCustomDateRange = {
        showFiltersSheet = false
        returnToFiltersSheet = true
        showCustomDatePicker = true
      },
      onOpenAuthorPicker = {
        showFiltersSheet = false
        returnToFiltersSheet = true
        dispatch(SearchEvent.LoadAuthors)
        showAuthorPicker = true
      },
      onClearAuthor = { dispatch(SearchEvent.OnAuthorChanged(null)) },
    )
  }

  if (showSourcePicker) {
    val sourcesFlow = remember(sourcesProvider) { sourcesProvider() }
    SourcePicker(
      sources = sourcesFlow,
      selectedSourceId = state.selectedSource?.id,
      listState = sourcePickerListState,
      onSourceSelect = { source ->
        dispatch(SearchEvent.OnSourceChanged(source))
        closeSubPickerAndReturnIfNeeded { showSourcePicker = false }
      },
      onDismiss = { closeSubPickerAndReturnIfNeeded { showSourcePicker = false } },
    )
  }

  if (showAuthorPicker) {
    AuthorPickerSheet(
      authors = state.availableAuthors,
      selectedAuthor = state.filters.author,
      query = state.authorSearchQuery,
      onQueryChange = { dispatch(SearchEvent.AuthorSearchQueryChanged(it)) },
      onAuthorSelect = { author ->
        dispatch(SearchEvent.OnAuthorChanged(author))
        closeSubPickerAndReturnIfNeeded { showAuthorPicker = false }
      },
      onDismiss = { closeSubPickerAndReturnIfNeeded { showAuthorPicker = false } },
    )
  }

  if (showCustomDatePicker) {
    SearchDateRangePickerSheet(
      initialRange = state.filters.dateRange as? SearchDateRange.Custom,
      onConfirm = { customRange ->
        dispatch(SearchEvent.OnDateRangeChanged(customRange))
        closeSubPickerAndReturnIfNeeded { showCustomDatePicker = false }
      },
      onDismiss = { closeSubPickerAndReturnIfNeeded { showCustomDatePicker = false } },
    )
  }

  if (showSaveSearchSheet) {
    val activeSavedSearch = state.activeSavedSearch
    val isModifyingExisting = activeSavedSearch != null && state.isActiveSavedSearchModified
    val isManagingSynced = activeSavedSearch != null && !state.isActiveSavedSearchModified
    val initialName =
      if (activeSavedSearch != null) {
        activeSavedSearch.name
      } else {
        suggestSavedSearchName(
          query = searchQueryState.text.toString(),
          filters = state.filters,
          selectedSource = state.selectedSource,
        )
      }

    SaveSearchSheet(
      initialName = initialName,
      existingSavedSearchName = activeSavedSearch?.name,
      isModifyingExisting = isModifyingExisting,
      isManagingSynced = isManagingSynced,
      onSaveNew = { name ->
        dispatch(SearchEvent.SaveSearch(name = name, updateExisting = false))
        showSaveSearchSheet = false
      },
      onUpdateExisting = { name ->
        dispatch(SearchEvent.SaveSearch(name = name, updateExisting = true))
        showSaveSearchSheet = false
      },
      onRenameExisting = { name ->
        activeSavedSearch?.let { dispatch(SearchEvent.RenameSavedSearch(id = it.id, name = name)) }
        showSaveSearchSheet = false
      },
      onDeleteExisting = {
        activeSavedSearch?.let { dispatch(SearchEvent.DeleteSavedSearch(it.id)) }
        showSaveSearchSheet = false
      },
      onDismiss = { showSaveSearchSheet = false },
    )
  }

  val renameTarget = savedSearchToRename
  if (renameTarget != null) {
    RenameSavedSearchSheet(
      savedSearch = renameTarget,
      onRename = { name ->
        dispatch(SearchEvent.RenameSavedSearch(id = renameTarget.id, name = name))
        savedSearchToRename = null
      },
      onDismiss = { savedSearchToRename = null },
    )
  }
}

@Composable
private fun SearchEmptyState(
  hasActiveFilters: Boolean,
  isSaved: Boolean,
  onSaveSearch: () -> Unit,
  onClearFilters: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  Box(modifier = modifier, contentAlignment = Alignment.Center) {
    Column(
      modifier = Modifier.padding(horizontal = 24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = TwineIcons.Search,
        contentDescription = null,
        modifier = Modifier.size(48.dp),
        tint = colorScheme.onSurfaceVariant,
      )

      Text(
        text = stringResource(Res.string.searchNoResults),
        style = MaterialTheme.typography.titleMedium,
        color = colorScheme.onSurface,
        textAlign = TextAlign.Center,
      )

      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        SaveSearchActionButton(isSaved = isSaved, onClick = onSaveSearch)

        if (hasActiveFilters) {
          TranslucentButton(
            text = stringResource(Res.string.searchClearFilters),
            onClick = onClearFilters,
          )
        }
      }
    }
  }
}

private val SearchPostMetadataConfig = PostMetadataConfig.DEFAULT.copy(enablePostSource = false)

@Preview(locale = "en")
@Composable
private fun SearchPreview() {
  AppTheme {
    SearchContent(
      state = SearchState.DEFAULT,
      searchResults = SearchState.DEFAULT.searchResults.collectAsLazyPagingItems(),
      sourcesProvider = { emptyFlow() },
      searchQueryState = rememberTextFieldState(initialText = "Google"),
      searchSortOrder = Newest,
      dispatch = {},
      goBack = {},
      openPost = { _, _, _ -> },
    )
  }
}
