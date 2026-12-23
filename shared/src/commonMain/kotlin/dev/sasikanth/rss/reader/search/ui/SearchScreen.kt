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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.PagingData
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import androidx.paging.filter
import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.app.LocalSnackbarHostState
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.components.DesktopScrollbarContentEndPadding
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.InverseButton
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.NewArticlesScrollToTopButton
import dev.sasikanth.rss.reader.components.SubHeader
import dev.sasikanth.rss.reader.components.TextField as TwineTextField
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.SavedSearch
import dev.sasikanth.rss.reader.core.model.local.SearchDateRange
import dev.sasikanth.rss.reader.core.model.local.SearchReadStatus
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder.Newest
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder.Oldest
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder.Relevance
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.feeds.ui.FeedGroupIconGrid
import dev.sasikanth.rss.reader.home.ui.PostListItem
import dev.sasikanth.rss.reader.home.ui.PostListKey
import dev.sasikanth.rss.reader.home.ui.PostMetadataConfig
import dev.sasikanth.rss.reader.home.ui.rememberPostListKeyboardSelection
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.resources.icons.All
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.FilterList
import dev.sasikanth.rss.reader.resources.icons.Menu
import dev.sasikanth.rss.reader.resources.icons.MenuOpen
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.Search
import dev.sasikanth.rss.reader.resources.icons.Sort
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.search.SearchEvent
import dev.sasikanth.rss.reader.search.SearchState
import dev.sasikanth.rss.reader.search.SearchViewModel
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.utils.KeyboardState
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.LocalRootWindowSizeClass
import dev.sasikanth.rss.reader.utils.keyboardVisibilityAsState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.feedGroupFeeds
import twine.shared.generated.resources.feedsSearchHint
import twine.shared.generated.resources.moreMenuOptions
import twine.shared.generated.resources.postsSearchHint
import twine.shared.generated.resources.savedSearchMissingSource
import twine.shared.generated.resources.savedSearchMissingSourceOnly
import twine.shared.generated.resources.searchClearFilters
import twine.shared.generated.resources.searchFilterAllSources
import twine.shared.generated.resources.searchFilterSource
import twine.shared.generated.resources.searchFiltersTitle
import twine.shared.generated.resources.searchNoResults
import twine.shared.generated.resources.searchResultsCount
import twine.shared.generated.resources.searchSortMostRelevant
import twine.shared.generated.resources.searchSortNewest
import twine.shared.generated.resources.searchSortNewestFirst
import twine.shared.generated.resources.searchSortOldest
import twine.shared.generated.resources.searchSortOldestFirst
import twine.shared.generated.resources.searchSortRelevance

private val SearchPostMetadataConfig = PostMetadataConfig.DEFAULT.copy(enablePostSource = false)
private val SearchFieldShape = SmoothRoundedCornerShape(16.dp)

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
  shortcutsEnabled: Boolean = true,
) {
  val state by searchViewModel.state.collectAsStateWithLifecycle()
  val activeReaderPostId by searchViewModel.activeReaderPostId.collectAsStateWithLifecycle()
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
    useMenuIcon = useMenuIcon,
    isDrawerOpen = isDrawerOpen,
    onSearchResultsEmpty = onSearchResultsEmpty,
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
  useMenuIcon: Boolean = false,
  isDrawerOpen: Boolean = false,
  onSearchResultsEmpty: () -> Unit = {},
  shortcutsEnabled: Boolean = true,
) {
  val listState = rememberLazyListState()
  val savedSearchesListState = rememberLazyListState()
  val sourcePickerListState = rememberLazyListState()
  val coroutineScope = rememberCoroutineScope()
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

  LaunchedEffect(state.missingSavedSourceWarning, state.missingSavedSourceFallbackToAll) {
    if (state.missingSavedSourceWarning) {
      snackbarHostState.showSnackbar(
        if (state.missingSavedSourceFallbackToAll) {
          missingSavedSourceMessage
        } else {
          missingSavedSourceOnlyMessage
        }
      )
      dispatch(SearchEvent.DismissMissingSavedSourceWarning)
    }
  }

  val isLoading =
    searchResults.itemCount == 0 &&
      (state.searchInProgress ||
        (state.hasActiveSearch && searchResults.loadState.refresh is LoadState.Loading))
  val isNoResults =
    state.hasActiveSearch &&
      !state.searchInProgress &&
      searchResults.itemCount == 0 &&
      searchResults.loadState.refresh is LoadState.NotLoading
  val isSearchEmpty = !state.hasActiveSearch || isNoResults
  LaunchedEffect(isSearchEmpty) {
    if (isSearchEmpty) {
      currentOnSearchResultsEmpty()
    }
  }

  val openSearchPost: (Int, ResolvedPost) -> Unit = { index, post ->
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
          onSortOrderChanged = { dispatch(SearchEvent.SearchSortOrderChanged(it)) },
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
            onReadStatusChanged = { dispatch(SearchEvent.OnReadStatusChanged(it)) },
            onOnlyBookmarkedChanged = { dispatch(SearchEvent.OnOnlyBookmarkedChanged(it)) },
            onContentTypeChanged = { dispatch(SearchEvent.OnContentTypeChanged(it)) },
            onDateRangeChanged = { dispatch(SearchEvent.OnDateRangeChanged(it)) },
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
      Box(modifier = Modifier.fillMaxSize().trackScrollbarHover(scrollbarHoverState)) {
        LaunchedEffect(state.activeSearch) {
          if (listState.firstVisibleItemIndex > 0) {
            listState.animateScrollToItem(0)
          }
        }

        when {
          isLoading -> {
            Box(
              modifier = Modifier.fillMaxSize().padding(padding),
              contentAlignment = Alignment.Center,
            ) {
              CircularProgressIndicator(color = AppTheme.colorScheme.primary)
            }
          }
          isNoResults -> {
            SearchEmptyState(
              hasActiveFilters = state.hasActiveFilters,
              isSaved = isSavedSearchSynced,
              onSaveSearch = { showSaveSearchSheet = true },
              onClearFilters = { dispatch(SearchEvent.ClearAllFilters) },
              modifier = Modifier.fillMaxSize().padding(padding),
            )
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
                  PostListItem(
                    modifier = Modifier.animateItem(),
                    item = post,
                    highlighted =
                      (isExpandedWidth && post.id == activeReaderPostId) ||
                        index == selectedPostIndex,
                    onClick = { openSearchPost(index, post) },
                    onPostBookmarkClick = { dispatch(SearchEvent.OnPostBookmarkClick(post)) },
                    onPostCommentsClick = {
                      post.commentsLink?.let { coroutineScope.launch { linkHandler.openLink(it) } }
                    },
                    onPostSourceClick = {},
                    updatePostReadStatus = { updatedReadStatus ->
                      dispatch(SearchEvent.UpdatePostReadStatus(post.id, updatedReadStatus))
                    },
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
                  bottom = padding.calculateBottomPadding() + 16.dp,
                ),
              onLoadNewArticlesClick = {},
            ) {
              listState.animateScrollToItem(0)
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
      onReadStatusChanged = { dispatch(SearchEvent.OnReadStatusChanged(it)) },
      onOnlyBookmarkedChanged = { dispatch(SearchEvent.OnOnlyBookmarkedChanged(it)) },
      onContentTypeChanged = { dispatch(SearchEvent.OnContentTypeChanged(it)) },
      onDateRangeChanged = { dispatch(SearchEvent.OnDateRangeChanged(it)) },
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
      onSourceSelected = { source ->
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
      onQueryChanged = { dispatch(SearchEvent.AuthorSearchQueryChanged(it)) },
      onAuthorSelected = { author ->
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
private fun SourceIcon(
  source: Source,
  modifier: Modifier = Modifier,
  cutoutColor: (() -> Color)? = null,
) {
  when (source) {
    is Feed -> {
      FeedIcon(
        icon = source.icon,
        homepageLink = source.homepageLink,
        showFeedFavIcon = source.showFeedFavIcon,
        contentDescription = null,
        modifier = modifier,
        contentScale = ContentScale.Crop,
      )
    }
    is FeedGroup -> {
      FeedGroupIconGrid(
        feedHomepageLinks = source.feedHomepageLinks,
        feedIconLinks = source.feedIconLinks,
        feedShowFavIconSettings = source.feedShowFavIconSettings,
        iconSize = 16.dp,
        modifier = modifier,
        cutoutColor = cutoutColor,
      )
    }
  }
}

@Composable
private fun SourcePicker(
  sources: Flow<PagingData<Source>>,
  selectedSourceId: String?,
  onSourceSelected: (Source?) -> Unit,
  onDismiss: () -> Unit,
  listState: LazyListState = rememberLazyListState(),
) {
  val colorScheme = AppTheme.colorScheme
  val keyboardState by keyboardVisibilityAsState()
  val focusManager = LocalFocusManager.current

  LaunchedEffect(keyboardState) {
    if (keyboardState == KeyboardState.Closed) {
      focusManager.clearFocus()
    }
  }

  ModalSheet(
    onDismissRequest = onDismiss,
    containerColor = colorScheme.surfaceContainerLow,
    contentColor = colorScheme.onSurface,
    contentWindowInsets = {
      WindowInsets.systemBars
        .only(WindowInsetsSides.Bottom)
        .union(WindowInsets.ime.only(WindowInsetsSides.Bottom))
    },
  ) {
    val defaultSources = sources.collectAsLazyPagingItems()
    var searchQuery by remember { mutableStateOf("") }
    val isSearching = searchQuery.isNotBlank()
    val searchListState = rememberLazyListState()
    val sourceItems =
      if (isSearching) {
        val filteredSources =
          remember(sources) {
            combine(sources, snapshotFlow { searchQuery }) { pagingData, query ->
              if (query.isBlank()) {
                pagingData
              } else {
                pagingData.filter { source ->
                  val name =
                    when (source) {
                      is Feed -> source.name
                      is FeedGroup -> source.name
                      else -> ""
                    }
                  name.contains(query, ignoreCase = true)
                }
              }
            }
          }
        filteredSources.collectAsLazyPagingItems()
      } else {
        defaultSources
      }
    val activeListState = if (isSearching) searchListState else listState

    Column(modifier = Modifier.fillMaxWidth()) {
      Text(
        modifier =
          Modifier.padding(horizontal = 24.dp)
            .padding(top = if (platform is Platform.Desktop) 0.dp else 4.dp, bottom = 16.dp),
        text = stringResource(Res.string.searchFilterSource),
        style = MaterialTheme.typography.titleLarge,
        color = colorScheme.onSurface,
      )

      TwineTextField(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 16.dp),
        value = searchQuery,
        onValueChange = { searchQuery = it },
        hint = stringResource(Res.string.feedsSearchHint),
        shape = RoundedCornerShape(50),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        trailingIcon =
          if (searchQuery.isNotEmpty()) {
            {
              IconButton(
                icon = TwineIcons.Close,
                contentDescription = null,
                onClick = { searchQuery = "" },
              )
            }
          } else {
            null
          },
      )

      HorizontalDivider(color = colorScheme.outlineVariant)

      if (
        isSearching &&
          sourceItems.itemCount == 0 &&
          sourceItems.loadState.refresh is LoadState.NotLoading
      ) {
        Box(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = stringResource(Res.string.searchNoResults),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
          )
        }
      } else {
        val scrollbarHoverState = rememberScrollbarHoverState()
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .weight(1f, fill = false)
              .trackScrollbarHover(scrollbarHoverState)
        ) {
          LazyColumn(
            modifier =
              Modifier.fillMaxWidth()
                .edgeToEdgeBottomFade(
                  scrollableState = activeListState,
                  includeNavigationBarInset = false,
                  fadeColor = colorScheme.surfaceContainerLow,
                ),
            state = activeListState,
            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
          ) {
            if (!isSearching) {
              item(key = "all_sources", contentType = "AllSourcesItem") {
                AllSourcesPickerItem(
                  selected = selectedSourceId == null,
                  onClick = { onSourceSelected(null) },
                )
              }
            }

            items(
              count = sourceItems.itemCount,
              key = sourceItems.itemKey { it.id },
              contentType = { sourceItems.peek(it)?.sourceType },
            ) { index ->
              val source = sourceItems[index]
              if (source != null) {
                val isSelected = source.id == selectedSourceId
                SourcePickerItem(
                  source = source,
                  selected = isSelected,
                  onClick = { onSourceSelected(if (isSelected) null else source) },
                )
              }
            }
          }

          VerticalScrollbar(
            listState = activeListState,
            hoverState = scrollbarHoverState,
            modifier =
              Modifier.align(Alignment.CenterEnd)
                .fillMaxHeight()
                .padding(top = 4.dp, bottom = 4.dp, end = 4.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun AllSourcesPickerItem(
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyle = LocalTranslucentStyles.current
  val backgroundColor by
    animateColorAsState(
      targetValue = if (selected) translucentStyle.default.background else Color.Transparent,
      animationSpec = floatingQuickSpring(),
    )

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 2.dp)
        .clip(MaterialTheme.shapes.large)
        .drawBehind { drawRect(backgroundColor) }
        .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Box(modifier = Modifier.requiredSize(36.dp), contentAlignment = Alignment.Center) {
      Icon(
        imageVector = TwineIcons.All,
        contentDescription = null,
        tint = colorScheme.onSurfaceVariant,
        modifier = Modifier.requiredSize(20.dp),
      )
    }

    Text(
      text = stringResource(Res.string.searchFilterAllSources),
      modifier = Modifier.weight(1f),
      style = MaterialTheme.typography.titleSmall,
      color = colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )

    if (selected) {
      Icon(
        imageVector = TwineIcons.Check,
        contentDescription = null,
        tint = colorScheme.primary,
        modifier = Modifier.requiredSize(20.dp),
      )
    }
  }
}

@Composable
private fun SourcePickerItem(
  source: Source,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyle = LocalTranslucentStyles.current
  val backgroundColor by
    animateColorAsState(
      targetValue = if (selected) translucentStyle.default.background else Color.Transparent,
      animationSpec = floatingQuickSpring(),
    )

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 2.dp)
        .clip(MaterialTheme.shapes.large)
        .drawBehind { drawRect(backgroundColor) }
        .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    SourceIcon(
      source = source,
      modifier = Modifier.requiredSize(36.dp),
      cutoutColor = { backgroundColor.compositeOver(colorScheme.surfaceContainerLow) },
    )

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text =
          when (source) {
            is Feed -> source.name
            is FeedGroup -> source.name
            else -> ""
          },
        style = MaterialTheme.typography.titleSmall,
        color = colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      if (source is FeedGroup && source.feedIds.isNotEmpty()) {
        Text(
          text =
            pluralStringResource(
              Res.plurals.feedGroupFeeds,
              source.feedIds.size,
              source.feedIds.size,
            ),
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    if (selected) {
      Icon(
        imageVector = TwineIcons.Check,
        contentDescription = null,
        tint = colorScheme.primary,
        modifier = Modifier.requiredSize(20.dp),
      )
    }
  }
}

private enum class SearchBarTrailingAction {
  Clear,
  SortAndFilter,
  FilterOnly,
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

@Composable
private fun SearchBar(
  queryState: TextFieldState,
  sortOrder: SearchSortOrder,
  hasActiveFilters: Boolean,
  activeFilterCount: Int,
  isFiltersSheetOpen: Boolean,
  hasLoadedSavedSearches: Boolean,
  hasSavedSearches: Boolean,
  onBackClick: () -> Unit,
  onClearClick: () -> Unit,
  onSortOrderChanged: (SearchSortOrder) -> Unit,
  onFiltersClick: () -> Unit,
  useMenuIcon: Boolean = false,
  isDrawerOpen: Boolean = false,
) {
  val focusRequester = remember { FocusRequester() }
  val keyboardState by keyboardVisibilityAsState()
  val focusManager = LocalFocusManager.current
  var isSearchBarFocused by remember { mutableStateOf(false) }
  var didCheckInitialAutoFocus by remember { mutableStateOf(false) }
  val colorScheme = AppTheme.colorScheme
  val materialColorScheme = MaterialTheme.colorScheme
  val primaryColor = colorScheme.primary
  val secondaryColor = colorScheme.secondary
  val errorColor = colorScheme.error
  val searchQueryOutputTransformation =
    remember(primaryColor, secondaryColor, errorColor) {
      SearchQueryOutputTransformation(
        operatorStyle = SpanStyle(color = primaryColor, fontWeight = FontWeight.SemiBold),
        notOperatorStyle = SpanStyle(color = errorColor, fontWeight = FontWeight.SemiBold),
        quotedPhraseStyle = SpanStyle(color = secondaryColor, fontWeight = FontWeight.Medium),
      )
    }
  val searchBarColorScheme =
    remember(materialColorScheme, primaryColor) { materialColorScheme.copy(primary = primaryColor) }
  val queryText = queryState.text
  val hasQueryText = queryText.isNotBlank()
  val trailingAction =
    when {
      isSearchBarFocused && hasQueryText -> SearchBarTrailingAction.Clear
      hasQueryText || hasActiveFilters -> SearchBarTrailingAction.SortAndFilter
      else -> SearchBarTrailingAction.FilterOnly
    }

  LaunchedEffect(keyboardState) {
    if (keyboardState == KeyboardState.Closed) {
      focusManager.clearFocus()
    }
  }

  LaunchedEffect(hasLoadedSavedSearches) {
    if (hasLoadedSavedSearches && !didCheckInitialAutoFocus) {
      didCheckInitialAutoFocus = true
      if (!hasSavedSearches) {
        focusRequester.requestFocus()
      }
    }
  }

  MaterialTheme(colorScheme = searchBarColorScheme) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      CircularIconButton(
        icon =
          when {
            !useMenuIcon -> TwineIcons.ArrowBack
            isDrawerOpen -> TwineIcons.MenuOpen
            else -> TwineIcons.Menu
          },
        label =
          stringResource(if (useMenuIcon) Res.string.moreMenuOptions else Res.string.buttonGoBack),
        onClick = onBackClick,
      )

      Spacer(modifier = Modifier.width(8.dp))

      TextField(
        modifier =
          Modifier.weight(1f).focusRequester(focusRequester).onFocusChanged {
            isSearchBarFocused = it.isFocused
          },
        state = queryState,
        outputTransformation = searchQueryOutputTransformation,
        placeholder = {
          Text(
            text = stringResource(Res.string.postsSearchHint),
            color = colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
          )
        },
        shape = SearchFieldShape,
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = { focusManager.clearFocus() },
        textStyle = MaterialTheme.typography.bodyLarge,
        colors =
          TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedTextColor = colorScheme.onSurface,
            unfocusedIndicatorColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
          ),
      )

      Spacer(modifier = Modifier.width(4.dp))

      AnimatedContent(
        targetState = trailingAction,
        transitionSpec = {
          fadeIn(animationSpec = FloatingEnterEffectSpec) togetherWith
            fadeOut(animationSpec = FloatingExitEffectSpec)
        },
        label = "SearchBarTrailingAction",
      ) { action ->
        when (action) {
          SearchBarTrailingAction.Clear -> {
            ClearSearchQueryButton {
              focusRequester.requestFocus()
              onClearClick()
            }
          }
          SearchBarTrailingAction.SortAndFilter -> {
            SearchSortAndFilterGroup(
              sortOrder = sortOrder,
              hasSearchQuery = hasQueryText,
              activeFilterCount = activeFilterCount,
              isFiltersSheetOpen = isFiltersSheetOpen,
              onSortOrderChanged = onSortOrderChanged,
              onFiltersClick = onFiltersClick,
            )
          }
          SearchBarTrailingAction.FilterOnly -> {
            val isFilterSelected = isFiltersSheetOpen || activeFilterCount > 0
            Box {
              CircularIconButton(
                icon = TwineIcons.FilterList,
                label = stringResource(Res.string.searchFiltersTitle),
                backgroundColor = if (isFilterSelected) colorScheme.inverseSurface else null,
                contentColor = if (isFilterSelected) colorScheme.inverseOnSurface else null,
                onClick = {
                  focusManager.clearFocus()
                  onFiltersClick()
                },
              )

              if (activeFilterCount > 0) {
                Box(
                  modifier =
                    Modifier.align(Alignment.TopEnd)
                      .offset(x = (-7).dp, y = 7.dp)
                      .requiredSize(6.dp)
                      .background(color = colorScheme.primary, shape = CircleShape)
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SearchSortAndFilterGroup(
  sortOrder: SearchSortOrder,
  hasSearchQuery: Boolean,
  activeFilterCount: Int,
  isFiltersSheetOpen: Boolean,
  onSortOrderChanged: (SearchSortOrder) -> Unit,
  onFiltersClick: () -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val focusManager = LocalFocusManager.current
  val displayedSortOrder =
    if (!hasSearchQuery && sortOrder == Relevance) {
      Newest
    } else {
      sortOrder
    }
  var isDropdownExpanded by remember { mutableStateOf(false) }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Box {
      val sortLabel =
        when (displayedSortOrder) {
          Relevance -> stringResource(Res.string.searchSortRelevance)
          Newest -> stringResource(Res.string.searchSortNewest)
          Oldest -> stringResource(Res.string.searchSortOldest)
        }
      if (isDropdownExpanded) {
        InverseButton(
          text = sortLabel,
          icon = TwineIcons.Sort,
          onClick = {
            focusManager.clearFocus()
            isDropdownExpanded = true
          },
        )
      } else {
        TranslucentButton(
          text = sortLabel,
          trailingIcon = TwineIcons.Sort,
          onClick = {
            focusManager.clearFocus()
            isDropdownExpanded = true
          },
        )
      }

      SortDropdownMenu(
        isDropdownExpanded = isDropdownExpanded,
        selectedSortOrder = displayedSortOrder,
        showRelevanceOption = hasSearchQuery,
        onDismiss = { isDropdownExpanded = false },
        onSortOrderChanged = {
          onSortOrderChanged(it)
          isDropdownExpanded = false
        },
      )
    }

    val isFilterSelected = isFiltersSheetOpen || activeFilterCount > 0
    Box {
      CircularIconButton(
        icon = TwineIcons.FilterList,
        label = stringResource(Res.string.searchFiltersTitle),
        backgroundColor = if (isFilterSelected) colorScheme.inverseSurface else null,
        contentColor = if (isFilterSelected) colorScheme.inverseOnSurface else null,
        onClick = {
          focusManager.clearFocus()
          onFiltersClick()
        },
      )

      if (activeFilterCount > 0) {
        Box(
          modifier =
            Modifier.align(Alignment.TopEnd)
              .offset(x = (-7).dp, y = 7.dp)
              .requiredSize(6.dp)
              .background(color = colorScheme.primary, shape = CircleShape)
        )
      }
    }
  }
}

@Composable
private fun SortDropdownMenu(
  isDropdownExpanded: Boolean,
  selectedSortOrder: SearchSortOrder,
  showRelevanceOption: Boolean,
  onDismiss: () -> Unit,
  onSortOrderChanged: (SearchSortOrder) -> Unit,
) {
  DropdownMenu(expanded = isDropdownExpanded, onDismissRequest = onDismiss) {
    if (showRelevanceOption) {
      DropdownMenuItem(
        text = stringResource(Res.string.searchSortMostRelevant),
        selected = selectedSortOrder == Relevance,
        trailingIcon = if (selectedSortOrder == Relevance) TwineIcons.Check else null,
        onClick = { onSortOrderChanged(Relevance) },
      )
    }

    DropdownMenuItem(
      text = stringResource(Res.string.searchSortNewestFirst),
      selected = selectedSortOrder == Newest,
      trailingIcon = if (selectedSortOrder == Newest) TwineIcons.Check else null,
      onClick = { onSortOrderChanged(Newest) },
    )

    DropdownMenuItem(
      text = stringResource(Res.string.searchSortOldestFirst),
      selected = selectedSortOrder == Oldest,
      trailingIcon = if (selectedSortOrder == Oldest) TwineIcons.Check else null,
      onClick = { onSortOrderChanged(Oldest) },
    )
  }
}

@Composable
private fun ClearSearchQueryButton(onClearClick: () -> Unit) {
  IconButton(icon = TwineIcons.Close, contentDescription = null, onClick = onClearClick)
}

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
