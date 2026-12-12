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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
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
import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.NewArticlesScrollToTopButton
import dev.sasikanth.rss.reader.components.SubHeader
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder.Newest
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder.Oldest
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder.Relevance
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.feeds.ui.FeedGroupIconGrid
import dev.sasikanth.rss.reader.home.ui.PostListItem
import dev.sasikanth.rss.reader.home.ui.PostListKey
import dev.sasikanth.rss.reader.home.ui.PostMetadataConfig
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.resources.icons.All
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.Bookmarked
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.FilterList
import dev.sasikanth.rss.reader.resources.icons.Menu
import dev.sasikanth.rss.reader.resources.icons.MenuOpen
import dev.sasikanth.rss.reader.resources.icons.RadioUnselected
import dev.sasikanth.rss.reader.resources.icons.Search
import dev.sasikanth.rss.reader.resources.icons.Sort
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.search.SearchEvent
import dev.sasikanth.rss.reader.search.SearchState
import dev.sasikanth.rss.reader.search.SearchViewModel
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.utils.KeyboardState
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.LocalRootWindowSizeClass
import dev.sasikanth.rss.reader.utils.keyboardVisibilityAsState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.bookmarks
import twine.shared.generated.resources.buttonAll
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.feeds
import twine.shared.generated.resources.filter
import twine.shared.generated.resources.moreMenuOptions
import twine.shared.generated.resources.postsSearchHint
import twine.shared.generated.resources.postsUnread
import twine.shared.generated.resources.searchClearFilters
import twine.shared.generated.resources.searchNoResults
import twine.shared.generated.resources.searchResultsCount
import twine.shared.generated.resources.searchSortMostRelevant
import twine.shared.generated.resources.searchSortNewest
import twine.shared.generated.resources.searchSortNewestFirst
import twine.shared.generated.resources.searchSortOldest
import twine.shared.generated.resources.searchSortOldestFirst
import twine.shared.generated.resources.searchSortRelevance

private val SearchPostMetadataConfig = PostMetadataConfig.DEFAULT.copy(enablePostSource = false)
private val SourceChipShape = SmoothRoundedCornerShape(12.dp)
private val SearchFieldShape = SmoothRoundedCornerShape(16.dp)
private val SortButtonShape = SmoothRoundedCornerShape(12.dp)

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
) {
  val state by searchViewModel.state.collectAsStateWithLifecycle()
  val activeReaderPostId by searchViewModel.activeReaderPostId.collectAsStateWithLifecycle()
  val searchResults = state.searchResults.collectAsLazyPagingItems()

  SearchContent(
    state = state,
    searchResults = searchResults,
    sourcesProvider = { searchViewModel.sources },
    searchQuery = searchViewModel.searchQuery,
    searchSortOrder = searchViewModel.searchSortOrder,
    dispatch = searchViewModel::dispatch,
    goBack = goBack,
    openPost = openPost,
    modifier = modifier,
    activeReaderPostId = activeReaderPostId,
    useMenuIcon = useMenuIcon,
    isDrawerOpen = isDrawerOpen,
    onSearchResultsEmpty = onSearchResultsEmpty,
  )
}

@Composable
private fun SearchContent(
  state: SearchState,
  searchResults: LazyPagingItems<ResolvedPost>,
  sourcesProvider: () -> Flow<PagingData<Source>>,
  searchQuery: TextFieldValue,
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
) {
  val listState = rememberLazyListState()
  val sourcePickerListState = rememberLazyListState()
  val coroutineScope = rememberCoroutineScope()
  val showScrollToTop by
    remember(searchResults, listState) {
      derivedStateOf { listState.firstVisibleItemIndex > 0 && searchResults.itemCount > 0 }
    }
  val layoutDirection = LocalLayoutDirection.current
  val linkHandler = LocalLinkHandler.current
  val isExpandedWidth =
    LocalRootWindowSizeClass.current.isWidthAtLeastBreakpoint(
      WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND
    )
  val currentOnSearchResultsEmpty by rememberUpdatedState(onSearchResultsEmpty)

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

  var showSourcePicker by remember { mutableStateOf(false) }
  val blockImages = LocalBlockImage.current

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
          query = searchQuery,
          sortOrder = searchSortOrder,
          hasActiveFilters = state.hasActiveFilters,
          onQueryChange = { dispatch(SearchEvent.SearchQueryChanged(it)) },
          onBackClick = goBack,
          onClearClick = { dispatch(SearchEvent.ClearSearchQuery) },
          onSortOrderChanged = { dispatch(SearchEvent.SearchSortOrderChanged(it)) },
          useMenuIcon = useMenuIcon,
          isDrawerOpen = isDrawerOpen,
        )

        SourceFilterChips(
          selectedSource = state.selectedSource,
          onlyBookmarked = state.onlyBookmarked,
          onlyUnread = state.onlyUnread,
          onSourceClick = { showSourcePicker = true },
          onClearSourceClick = { dispatch(SearchEvent.OnSourceChanged(null)) },
          onOnlyBookmarkedChanged = { dispatch(SearchEvent.OnOnlyBookmarkedChanged(it)) },
          onOnlyUnreadChanged = { dispatch(SearchEvent.OnOnlyUnreadChanged(it)) },
        )

        Spacer(Modifier.requiredHeight(12.dp))
      }
    },
    content = { padding ->
      Box(modifier = Modifier.fillMaxSize()) {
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
              onClearFilters = { dispatch(SearchEvent.ClearAllFilters) },
              modifier = Modifier.fillMaxSize().padding(padding),
            )
          }
          else -> {
            LazyColumn(
              modifier =
                Modifier.fillMaxSize()
                  .padding(top = padding.calculateTopPadding())
                  .edgeToEdgeBottomFade(scrollableState = listState),
              contentPadding = PaddingValues(bottom = padding.calculateBottomPadding() + 80.dp),
              state = listState,
            ) {
              val itemCount = searchResults.itemCount
              if (itemCount > 0) {
                item(key = "SearchResultsHeader", contentType = "SubHeader") {
                  SubHeader(
                    text =
                      pluralStringResource(Res.plurals.searchResultsCount, itemCount, itemCount),
                    modifier = Modifier.padding(top = 8.dp),
                  )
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
                    highlighted = isExpandedWidth && post.id == activeReaderPostId,
                    onClick = {
                      val activeSearch = state.activeSearch
                      openPost(
                        ReaderScreenArgs.FromScreen.Search(
                          searchQuery = activeSearch?.query ?: searchQuery.text,
                          sortOrder = activeSearch?.sortOrder ?: searchSortOrder,
                          sourceIds = activeSearch?.sourceIds.orEmpty(),
                          onlyBookmarked = activeSearch?.onlyBookmarked ?: state.onlyBookmarked,
                          onlyUnread = activeSearch?.onlyUnread ?: state.onlyUnread,
                        ),
                        index,
                        post,
                      )
                    },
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
          }
        }
      }
    },
    containerColor = Color.Transparent,
    contentColor = Color.Unspecified,
  )

  if (showSourcePicker) {
    val sources = remember(sourcesProvider) { sourcesProvider() }.collectAsLazyPagingItems()
    SourcePicker(
      sources = sources,
      listState = sourcePickerListState,
      onSourceSelected = { source ->
        dispatch(SearchEvent.OnSourceChanged(source))
        showSourcePicker = false
      },
      onDismiss = { showSourcePicker = false },
    )
  }
}

@Composable
private fun SourceFilterChips(
  selectedSource: Source?,
  onlyBookmarked: Boolean,
  onlyUnread: Boolean,
  onSourceClick: () -> Unit,
  onClearSourceClick: () -> Unit,
  onOnlyBookmarkedChanged: (Boolean) -> Unit,
  onOnlyUnreadChanged: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .horizontalScroll(rememberScrollState())
        .padding(horizontal = 16.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    SourceChip(
      selected = selectedSource == null,
      onClick = onClearSourceClick,
      label = stringResource(Res.string.buttonAll),
      icon = {
        Icon(
          imageVector = TwineIcons.All,
          contentDescription = null,
          modifier = Modifier.requiredSize(16.dp),
        )
      },
    )

    if (selectedSource != null) {
      SourceChip(
        selected = true,
        onClick = onSourceClick,
        label =
          when (selectedSource) {
            is Feed -> selectedSource.name
            is FeedGroup -> selectedSource.name
            else -> ""
          },
        onTrailingIconClick = onClearSourceClick,
      )
    } else {
      SourceChip(
        selected = false,
        onClick = onSourceClick,
        label = stringResource(Res.string.filter),
        icon = {
          Icon(
            imageVector = TwineIcons.FilterList,
            contentDescription = null,
            modifier = Modifier.requiredSize(16.dp),
          )
        },
      )
    }

    SourceChip(
      selected = onlyBookmarked,
      onClick = { onOnlyBookmarkedChanged(!onlyBookmarked) },
      label = stringResource(Res.string.bookmarks),
      icon = {
        Icon(
          imageVector = TwineIcons.Bookmarked,
          contentDescription = null,
          modifier = Modifier.requiredSize(16.dp),
        )
      },
    )

    SourceChip(
      selected = onlyUnread,
      onClick = { onOnlyUnreadChanged(!onlyUnread) },
      label = stringResource(Res.string.postsUnread),
      icon = {
        Icon(
          imageVector = TwineIcons.RadioUnselected,
          contentDescription = null,
          modifier = Modifier.requiredSize(16.dp),
        )
      },
    )
  }
}

@Composable
private fun SourceChip(
  selected: Boolean,
  onClick: () -> Unit,
  label: String,
  modifier: Modifier = Modifier,
  icon: @Composable (() -> Unit)? = null,
  onTrailingIconClick: (() -> Unit)? = null,
) {
  val colorScheme = AppTheme.colorScheme
  val contentColor = if (selected) colorScheme.onPrimary else colorScheme.onSurface

  Row(
    modifier =
      modifier
        .clip(SourceChipShape)
        .drawWithCache {
          val outline = SourceChipShape.createOutline(size, layoutDirection, this)
          onDrawBehind {
            drawOutline(
              outline = outline,
              color = if (selected) colorScheme.primary else colorScheme.surfaceContainer,
            )
          }
        }
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (icon != null) {
      CompositionLocalProvider(LocalContentColor provides contentColor) { icon() }
    }
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      color = contentColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (onTrailingIconClick != null) {
      IconButton(onClick = onTrailingIconClick, modifier = Modifier.requiredSize(18.dp)) {
        Icon(imageVector = TwineIcons.Close, contentDescription = null, tint = contentColor)
      }
    }
  }
}

@Composable
private fun SourceIcon(source: Source, modifier: Modifier = Modifier) {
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
        modifier = modifier,
      )
    }
  }
}

@Composable
private fun SourcePicker(
  sources: LazyPagingItems<Source>,
  onSourceSelected: (Source) -> Unit,
  onDismiss: () -> Unit,
  listState: LazyListState = rememberLazyListState(),
) {
  val colorScheme = AppTheme.colorScheme

  ModalSheet(
    onDismissRequest = onDismiss,
    containerColor = colorScheme.surfaceContainer,
    contentColor = colorScheme.onSurface,
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
      SubHeader(text = stringResource(Res.string.feeds))

      LazyColumn(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.5f), state = listState) {
        items(
          count = sources.itemCount,
          key = sources.itemKey { it.id },
          contentType = { sources.peek(it)?.sourceType },
        ) { index ->
          val source = sources[index]
          if (source != null) {
            SourcePickerItem(source = source, onClick = { onSourceSelected(source) })
          }
        }
      }
    }
  }
}

@Composable
private fun SourcePickerItem(source: Source, onClick: () -> Unit, modifier: Modifier = Modifier) {
  val colorScheme = AppTheme.colorScheme
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 24.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    SourceIcon(source = source, modifier = Modifier.requiredSize(32.dp))
    Text(
      text =
        when (source) {
          is Feed -> source.name
          is FeedGroup -> source.name
          else -> ""
        },
      style = MaterialTheme.typography.bodyLarge,
      color = colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

private enum class SearchBarTrailingAction {
  None,
  Clear,
  Sort,
}

@Composable
private fun SearchEmptyState(
  hasActiveFilters: Boolean,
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

      if (hasActiveFilters) {
        TranslucentButton(
          text = stringResource(Res.string.searchClearFilters),
          onClick = onClearFilters,
        )
      }
    }
  }
}

@Composable
private fun SearchBar(
  query: TextFieldValue,
  sortOrder: SearchSortOrder,
  hasActiveFilters: Boolean,
  onQueryChange: (TextFieldValue) -> Unit,
  onBackClick: () -> Unit,
  onClearClick: () -> Unit,
  onSortOrderChanged: (SearchSortOrder) -> Unit,
  useMenuIcon: Boolean = false,
  isDrawerOpen: Boolean = false,
) {
  val focusRequester = remember { FocusRequester() }
  val keyboardState by keyboardVisibilityAsState()
  val focusManager = LocalFocusManager.current
  var isSearchBarFocused by remember { mutableStateOf(false) }
  val colorScheme = AppTheme.colorScheme
  val materialColorScheme = MaterialTheme.colorScheme
  val primaryColor = colorScheme.primary
  val searchBarColorScheme =
    remember(materialColorScheme, primaryColor) { materialColorScheme.copy(primary = primaryColor) }
  val trailingAction =
    when {
      isSearchBarFocused && query.text.isNotBlank() -> SearchBarTrailingAction.Clear
      query.text.isNotBlank() || hasActiveFilters -> SearchBarTrailingAction.Sort
      else -> SearchBarTrailingAction.None
    }

  LaunchedEffect(keyboardState) {
    if (keyboardState == KeyboardState.Closed) {
      focusManager.clearFocus()
    }
  }

  LaunchedEffect(Unit) { focusRequester.requestFocus() }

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
        value = query,
        onValueChange = onQueryChange,
        placeholder = {
          Text(
            text = stringResource(Res.string.postsSearchHint),
            color = colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
          )
        },
        trailingIcon =
          if (trailingAction != SearchBarTrailingAction.None) {
            {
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
                  SearchBarTrailingAction.Sort -> {
                    SearchSortButton(
                      sortOrder = sortOrder,
                      hasSearchQuery = query.text.isNotBlank(),
                      onSortOrderChanged = onSortOrderChanged,
                    )
                  }
                  SearchBarTrailingAction.None -> Unit
                }
              }
            }
          } else {
            null
          },
        shape = SearchFieldShape,
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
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
    }
  }
}

@Composable
private fun SearchSortButton(
  sortOrder: SearchSortOrder,
  hasSearchQuery: Boolean,
  onSortOrderChanged: (SearchSortOrder) -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val displayedSortOrder =
    if (!hasSearchQuery && sortOrder == Relevance) {
      Newest
    } else {
      sortOrder
    }
  Box {
    var isDropdownExpanded by remember { mutableStateOf(false) }

    TextButton(
      modifier = Modifier.requiredHeight(48.dp),
      onClick = { isDropdownExpanded = true },
      shape = SortButtonShape,
    ) {
      Spacer(Modifier.requiredWidth(4.dp))
      Text(
        text =
          when (displayedSortOrder) {
            Relevance -> stringResource(Res.string.searchSortRelevance)
            Newest -> stringResource(Res.string.searchSortNewest)
            Oldest -> stringResource(Res.string.searchSortOldest)
          },
        style = MaterialTheme.typography.labelLarge,
        color = colorScheme.onSurface,
      )
      Spacer(Modifier.requiredWidth(8.dp))
      Icon(imageVector = TwineIcons.Sort, contentDescription = null, tint = colorScheme.onSurface)
      Spacer(Modifier.requiredWidth(4.dp))
    }

    SortDropdownMenu(
      isDropdownExpanded = isDropdownExpanded,
      showRelevanceOption = hasSearchQuery,
      onDismiss = { isDropdownExpanded = false },
      onSortOrderChanged = {
        onSortOrderChanged(it)
        isDropdownExpanded = false
      },
    )
  }
}

@Composable
private fun SortDropdownMenu(
  isDropdownExpanded: Boolean,
  showRelevanceOption: Boolean,
  onDismiss: () -> Unit,
  onSortOrderChanged: (SearchSortOrder) -> Unit,
) {
  DropdownMenu(expanded = isDropdownExpanded, onDismissRequest = onDismiss) {
    if (showRelevanceOption) {
      DropdownMenuItem(
        text = stringResource(Res.string.searchSortMostRelevant),
        onClick = { onSortOrderChanged(Relevance) },
      )
    }

    DropdownMenuItem(
      text = stringResource(Res.string.searchSortNewestFirst),
      onClick = { onSortOrderChanged(Newest) },
    )

    DropdownMenuItem(
      text = stringResource(Res.string.searchSortOldestFirst),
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
      searchQuery = TextFieldValue(text = "Google"),
      searchSortOrder = Newest,
      dispatch = {},
      goBack = {},
      openPost = { _, _, _ -> },
    )
  }
}
