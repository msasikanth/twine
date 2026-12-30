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

package dev.sasikanth.rss.reader.discovery.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.commands.AppCommand
import dev.sasikanth.rss.reader.commands.CommandHandler
import dev.sasikanth.rss.reader.components.ConfirmFeedDeleteDialog
import dev.sasikanth.rss.reader.components.NewArticlesScrollToTopButton
import dev.sasikanth.rss.reader.components.SubHeader
import dev.sasikanth.rss.reader.components.TwineLoadingIndicator
import dev.sasikanth.rss.reader.components.TwinePullToRefreshBox
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.discovery.DiscoveryEffect
import dev.sasikanth.rss.reader.discovery.DiscoveryEvent
import dev.sasikanth.rss.reader.discovery.DiscoveryState
import dev.sasikanth.rss.reader.discovery.DiscoveryViewModel
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.Refresh
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.utils.Constants
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.discoveryCollectionFailedOnly
import twine.shared.generated.resources.discoveryCollectionPartialError
import twine.shared.generated.resources.discoveryFeedError

@Composable
fun DiscoveryScreen(
  viewModel: DiscoveryViewModel,
  goBack: () -> Unit,
  modifier: Modifier = Modifier,
  showDoneButton: Boolean = false,
  onDone: () -> Unit = goBack,
  onImportOpml: () -> Unit = {},
  openPaywall: () -> Unit = {},
  useMenuIcon: Boolean = false,
  isDrawerOpen: Boolean = false,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val currentOpenPaywall by rememberUpdatedState(openPaywall)

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    viewModel.dispatch(DiscoveryEvent.RefreshSubscription)
  }

  LaunchedEffect(Unit) {
    viewModel.effects.collect { effect ->
      when (effect) {
        DiscoveryEffect.OpenPaywall -> currentOpenPaywall()
        is DiscoveryEffect.ShowError -> {
          val detail = resolveDiscoveryErrorMessage(effect.errorType)
          val message = getString(Res.string.discoveryFeedError, effect.feedName, detail)
          snackbarHostState.showSnackbar(message)
        }
        is DiscoveryEffect.ShowCollectionAddPartialError -> {
          val message =
            if (effect.addedCount > 0) {
              getString(
                Res.string.discoveryCollectionPartialError,
                effect.addedCount,
                effect.failedCount,
              )
            } else {
              getPluralString(
                Res.plurals.discoveryCollectionFailedOnly,
                effect.failedCount,
                effect.failedCount,
              )
            }
          snackbarHostState.showSnackbar(message)
        }
      }
    }
  }

  DiscoveryContent(
    state = state,
    snackbarHostState = snackbarHostState,
    dispatch = viewModel::dispatch,
    goBack = goBack,
    showDoneButton = showDoneButton,
    onDone = onDone,
    onImportOpml = onImportOpml,
    openPaywall = openPaywall,
    modifier = modifier,
    useMenuIcon = useMenuIcon,
    isDrawerOpen = isDrawerOpen,
  )
}

@Composable
internal fun DiscoveryContent(
  state: DiscoveryState,
  snackbarHostState: SnackbarHostState,
  dispatch: (DiscoveryEvent) -> Unit,
  goBack: () -> Unit,
  showDoneButton: Boolean,
  onDone: () -> Unit,
  onImportOpml: () -> Unit,
  openPaywall: () -> Unit,
  modifier: Modifier = Modifier,
  useMenuIcon: Boolean = false,
  isDrawerOpen: Boolean = false,
) {
  val colorScheme = AppTheme.colorScheme
  val layoutDirection = LocalLayoutDirection.current
  val listState = rememberLazyListState()
  val chipListState = rememberLazyListState()
  val pullToRefreshState = rememberPullToRefreshState()
  val showScrollToTop by
    remember(listState) { derivedStateOf { listState.firstVisibleItemIndex > 2 } }

  LaunchedEffect(state.selectedCategory) { listState.scrollToItem(0) }

  CommandHandler(enabled = !showDoneButton) { command ->
    when (command) {
      AppCommand.RefreshFeeds -> {
        dispatch(DiscoveryEvent.Refresh)
        true
      }
      else -> false
    }
  }

  Scaffold(
    modifier = modifier,
    containerColor = Color.Transparent,
    contentColor = Color.Unspecified,
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    topBar = {
      DiscoveryTopBar(
        state = state,
        chipListState = chipListState,
        showOnboardingChrome = showDoneButton,
        goBack = goBack,
        onImportOpml = onImportOpml,
        openPaywall = openPaywall,
        dispatch = dispatch,
        useMenuIcon = useMenuIcon,
        isDrawerOpen = isDrawerOpen,
      )
    },
    bottomBar = {
      if (showDoneButton) {
        DiscoveryOnboardingBottomBar(
          addedFeedCount = state.addedFeedCount,
          remainingOnboardingFeeds = state.remainingOnboardingFeeds,
          canFinishOnboarding = state.canFinishOnboarding,
          onDone = onDone,
        )
      }
    },
  ) { paddingValues ->
    if (state.isLoading && state.groups.isEmpty()) {
      Box(
        modifier = Modifier.fillMaxSize().padding(paddingValues),
        contentAlignment = Alignment.Center,
      ) {
        TwineLoadingIndicator(color = colorScheme.primary)
      }
    } else {
      val scrollbarHoverState = rememberScrollbarHoverState()
      Box(
        modifier =
          Modifier.fillMaxSize()
            .padding(
              top = paddingValues.calculateTopPadding(),
              bottom = if (showDoneButton) paddingValues.calculateBottomPadding() else 0.dp,
            )
            .trackScrollbarHover(scrollbarHoverState)
      ) {
        TwinePullToRefreshBox(
          state = pullToRefreshState,
          isRefreshing = state.isRefreshing,
          onRefresh = { dispatch(DiscoveryEvent.Refresh) },
          enabled = platform !is Platform.Desktop,
        ) {
          val filteredGroups = state.filteredGroups
          val bottomContentPadding =
            if (showDoneButton) {
              40.dp
            } else {
              paddingValues.calculateBottomPadding() + 80.dp
            }

          val itemWidthModifier =
            Modifier.fillMaxWidth()
              .wrapContentWidth(Alignment.CenterHorizontally)
              .widthIn(max = Constants.MAX_CONTENT_WIDTH)
              .fillMaxWidth()

          LazyColumn(
            modifier =
              Modifier.fillMaxSize()
                .edgeToEdgeBottomFade(
                  scrollableState = listState,
                  includeNavigationBarInset = !showDoneButton,
                ),
            state = listState,
            contentPadding =
              PaddingValues(
                start = paddingValues.calculateStartPadding(layoutDirection),
                top = 8.dp,
                end = paddingValues.calculateEndPadding(layoutDirection),
                bottom = bottomContentPadding,
              ),
          ) {
            if (state.showCollectionsShelf) {
              item(key = "DiscoveryCollectionsShelf", contentType = "CollectionsShelf") {
                DiscoveryCollectionsShelf(
                  collections = state.collections,
                  addedCountProvider = state::addedCountForCollection,
                  isFullyAddedProvider = state::isCollectionFullyAdded,
                  onCollectionClick = { collection ->
                    dispatch(DiscoveryEvent.ShowCollectionPreview(collection))
                  },
                  modifier = Modifier.animateItem(),
                )
              }
            }

            filteredGroups.forEach { group ->
              if (state.selectedCategory == null) {
                item(key = "header:${group.name}", contentType = "CategoryHeader") {
                  SubHeader(text = group.name, modifier = itemWidthModifier.animateItem())
                }
              }

              items(
                items = group.feeds,
                key = { feed -> "${group.name}:${feed.link}" },
                contentType = { "DiscoveryFeedItem" },
              ) { feed ->
                DiscoveryFeedItem(
                  feed = feed,
                  isAdded = state.isFeedAdded(feed),
                  isRecentlyAdded = state.isFeedRecentlyAdded(feed),
                  isLoading = state.isFeedInProgress(feed),
                  allowRemoveState = !showDoneButton,
                  onAddFeed = { dispatch(DiscoveryEvent.AddFeedClicked(feed)) },
                  onRemoveFeed = {
                    dispatch(
                      DiscoveryEvent.RemoveFeedClicked(
                        feed = feed,
                        requireConfirmation = !showDoneButton,
                      )
                    )
                  },
                  onFeedClick = {
                    dispatch(DiscoveryEvent.ShowFeedPreview(feed = feed, category = group.name))
                  },
                  modifier = itemWidthModifier.animateItem(),
                )
              }
            }

            if (filteredGroups.isEmpty() && !state.isLoading) {
              item(key = "EmptyDiscoveryResults", contentType = "EmptyState") {
                DiscoveryEmptyState(
                  hasCategoryFilter = state.selectedCategory != null,
                  onClearCategory = { dispatch(DiscoveryEvent.CategorySelected(null)) },
                  modifier = itemWidthModifier.animateItem(),
                )
              }
            }

            if (state.canShowCustomLookupCard) {
              item(key = "CustomFeedLookup", contentType = "CustomFeedLookup") {
                DirectFeedLookupRow(
                  query = state.searchQuery.text.trim(),
                  isLoading = state.isLookingUpCustomFeed,
                  showTopDivider = filteredGroups.isNotEmpty(),
                  onClick = { dispatch(DiscoveryEvent.LookupCustomFeed(state.searchQuery.text)) },
                  modifier = itemWidthModifier.animateItem(),
                )
              }
            }
          }

          VerticalScrollbar(
            listState = listState,
            hoverState = scrollbarHoverState,
            modifier =
              Modifier.align(Alignment.CenterEnd)
                .fillMaxHeight()
                .padding(
                  top = 4.dp,
                  bottom = paddingValues.calculateBottomPadding() + 8.dp,
                  end = 4.dp,
                ),
          )
        }

        NewArticlesScrollToTopButton(
          unreadSinceLastSync = null,
          canShowScrollToTop = showScrollToTop,
          modifier =
            Modifier.padding(
              end = paddingValues.calculateEndPadding(layoutDirection) + 16.dp,
              bottom = if (showDoneButton) 16.dp else paddingValues.calculateBottomPadding() + 16.dp,
            ),
          onLoadNewArticlesClick = {},
        ) {
          listState.animateScrollToItem(0)
        }
      }
    }
  }

  val selectedFeed = state.selectedFeed
  val previewState = state.previewState
  if (selectedFeed != null && previewState != null) {
    DiscoveryFeedPreviewSheet(
      feed = selectedFeed,
      category = state.selectedFeedCategory,
      previewState = previewState,
      isAdded = state.isFeedAdded(selectedFeed),
      isRecentlyAdded = state.isFeedRecentlyAdded(selectedFeed),
      isLoading = state.isFeedInProgress(selectedFeed),
      allowRemoveState = !showDoneButton,
      onAddFeed = { dispatch(DiscoveryEvent.AddFeedClicked(selectedFeed)) },
      onRemoveFeed = {
        dispatch(DiscoveryEvent.RemoveFeedClicked(feed = selectedFeed, requireConfirmation = false))
      },
      onRetryPreview = { dispatch(DiscoveryEvent.RetryFeedPreview) },
      dismiss = { dispatch(DiscoveryEvent.HideFeedPreview) },
    )
  }

  val selectedCollection = state.selectedCollection
  if (selectedCollection != null) {
    DiscoveryCollectionPreviewSheet(
      collection = selectedCollection,
      state = state,
      onAddFeeds = { feeds -> dispatch(DiscoveryEvent.AddCollectionFeeds(feeds)) },
      onUpgradeClick = openPaywall,
      dismiss = { dispatch(DiscoveryEvent.HideCollectionPreview) },
    )
  }

  val feedPendingRemoval = state.feedPendingRemoval
  if (feedPendingRemoval != null) {
    ConfirmFeedDeleteDialog(
      feedName = feedPendingRemoval.name,
      onRemoveFeed = { dispatch(DiscoveryEvent.ConfirmRemoveFeed) },
      dismiss = { dispatch(DiscoveryEvent.DismissRemoveFeedDialog) },
    )
  }
}
