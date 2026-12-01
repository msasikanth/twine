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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.Indicator
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.components.Button
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.components.ConfirmFeedDeleteDialog
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.IconButtonSize
import dev.sasikanth.rss.reader.components.SimpleTopAppBar
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.core.model.DiscoveryFeed
import dev.sasikanth.rss.reader.core.model.DiscoveryGroup
import dev.sasikanth.rss.reader.discovery.DiscoveryEffect
import dev.sasikanth.rss.reader.discovery.DiscoveryEvent
import dev.sasikanth.rss.reader.discovery.DiscoveryFeedCadence
import dev.sasikanth.rss.reader.discovery.DiscoveryFeedPreviewState
import dev.sasikanth.rss.reader.discovery.DiscoveryPreviewPost
import dev.sasikanth.rss.reader.discovery.DiscoveryState
import dev.sasikanth.rss.reader.discovery.DiscoveryViewModel
import dev.sasikanth.rss.reader.resources.icons.Add
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.ArrowUp
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.RSS
import dev.sasikanth.rss.reader.resources.icons.Search
import dev.sasikanth.rss.reader.resources.icons.StarShine
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.iosBottomSafeAreaPadding
import dev.sasikanth.rss.reader.utils.restrictContentWidth
import dev.sasikanth.rss.reader.utils.scrollOnMouseWheel
import dev.sasikanth.rss.reader.utils.truncateForDisplay
import kotlin.time.Clock
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.discoveryAddFeed
import twine.shared.generated.resources.discoveryAdded
import twine.shared.generated.resources.discoveryAllCategories
import twine.shared.generated.resources.discoveryFeedError
import twine.shared.generated.resources.discoveryFreeLimitReached
import twine.shared.generated.resources.discoveryImportOpmlShort
import twine.shared.generated.resources.discoveryLookupSubtitle
import twine.shared.generated.resources.discoveryLookupTitle
import twine.shared.generated.resources.discoveryNoResults
import twine.shared.generated.resources.discoveryOnboardingContinue
import twine.shared.generated.resources.discoveryOnboardingHintCompact
import twine.shared.generated.resources.discoveryOnboardingHintWithLimitCompact
import twine.shared.generated.resources.discoveryOnboardingSelectMore
import twine.shared.generated.resources.discoveryOnboardingTitle
import twine.shared.generated.resources.discoverySearchAllCategories
import twine.shared.generated.resources.discoverySearchHintWithUrl
import twine.shared.generated.resources.discoveryTitle
import twine.shared.generated.resources.discoveryUnlockUnlimited
import twine.shared.generated.resources.scrollToTop

private val CategoryChipShape = RoundedCornerShape(12.dp)
private val FeedItemShape = RoundedCornerShape(20.dp)
private val FeedIconShape = RoundedCornerShape(25)
private val SearchBarShape = RoundedCornerShape(50)

@Composable
fun DiscoveryScreen(
  viewModel: DiscoveryViewModel,
  goBack: () -> Unit,
  showDoneButton: Boolean = false,
  onDone: () -> Unit = goBack,
  onImportOpml: () -> Unit = {},
  openPaywall: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    viewModel.dispatch(DiscoveryEvent.RefreshSubscription)
  }

  LaunchedEffect(Unit) {
    viewModel.effects.collect { effect ->
      when (effect) {
        DiscoveryEffect.OpenPaywall -> openPaywall()
        is DiscoveryEffect.ShowError -> {
          val detail = resolveDiscoveryErrorMessage(effect.errorType)
          val message = getString(Res.string.discoveryFeedError, effect.feedName, detail)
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
  )
}

@Composable
private fun DiscoveryContent(
  state: DiscoveryState,
  snackbarHostState: SnackbarHostState,
  dispatch: (DiscoveryEvent) -> Unit,
  goBack: () -> Unit,
  showDoneButton: Boolean,
  onDone: () -> Unit,
  onImportOpml: () -> Unit,
  openPaywall: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val listState = rememberLazyListState()
  val chipListState = rememberLazyListState()
  val coroutineScope = rememberCoroutineScope()
  val pullToRefreshState = rememberPullToRefreshState()
  val showScrollToTop by
    remember(listState) { derivedStateOf { listState.firstVisibleItemIndex > 2 } }

  LaunchedEffect(state.selectedCategory) { listState.scrollToItem(0) }

  Scaffold(
    modifier = modifier,
    containerColor = colorScheme.backdrop,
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
        modifier = Modifier.fillMaxSize().padding(paddingValues).iosBottomSafeAreaPadding(),
        contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator(color = colorScheme.primary)
      }
    } else {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .padding(top = paddingValues.calculateTopPadding())
            .iosBottomSafeAreaPadding()
      ) {
        PullToRefreshBox(
          state = pullToRefreshState,
          isRefreshing = state.isRefreshing,
          onRefresh = { dispatch(DiscoveryEvent.Refresh) },
          enabled = platform !is Platform.Desktop,
          indicator = {
            Indicator(
              modifier = Modifier.align(Alignment.TopCenter),
              isRefreshing = state.isRefreshing,
              containerColor = colorScheme.surfaceContainerHigh,
              color = colorScheme.primary,
              state = pullToRefreshState,
            )
          },
        ) {
          val filteredGroups = state.filteredGroups
          val bottomContentPadding =
            if (showDoneButton) {
              paddingValues.calculateBottomPadding() + 24.dp
            } else {
              paddingValues.calculateBottomPadding() + 80.dp
            }

          LazyColumn(
            modifier = Modifier.restrictContentWidth(),
            state = listState,
            contentPadding = PaddingValues(top = 8.dp, bottom = bottomContentPadding),
          ) {
            filteredGroups.forEach { group ->
              if (state.selectedCategory == null) {
                item(key = "header:${group.name}", contentType = "CategoryHeader") {
                  DiscoveryCategorySubHeader(
                    name = group.name,
                    count = group.feeds.size,
                    onClick = { dispatch(DiscoveryEvent.CategorySelected(group.name)) },
                    modifier = Modifier.animateItem(),
                  )
                }
              }

              itemsIndexed(
                items = group.feeds,
                key = { _, feed -> "${group.name}:${feed.link}" },
                contentType = { _, _ -> "DiscoveryFeedItem" },
              ) { index, feed ->
                Column(modifier = Modifier.animateItem()) {
                  DiscoveryFeedItem(
                    feed = feed,
                    isAdded = state.isFeedAdded(feed),
                    isLoading = state.isFeedInProgress(feed),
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
                  )

                  if (index < group.feeds.lastIndex) {
                    HorizontalDivider(
                      modifier = Modifier.padding(horizontal = 24.dp),
                      color = colorScheme.outlineVariant,
                    )
                  }
                }
              }
            }

            if (filteredGroups.isEmpty() && !state.isLoading) {
              item(key = "EmptyDiscoveryResults", contentType = "EmptyState") {
                DiscoveryEmptyState(
                  hasCategoryFilter = state.selectedCategory != null,
                  onClearCategory = { dispatch(DiscoveryEvent.CategorySelected(null)) },
                  modifier = Modifier.animateItem(),
                )
              }
            }

            if (state.canShowCustomLookupCard) {
              item(key = "CustomFeedLookup", contentType = "CustomFeedLookup") {
                DirectFeedLookupCard(
                  query = state.searchQuery.text.trim(),
                  isLoading = state.isLookingUpCustomFeed,
                  onClick = { dispatch(DiscoveryEvent.LookupCustomFeed(state.searchQuery.text)) },
                  modifier = Modifier.animateItem(),
                )
              }
            }
          }
        }

        AnimatedVisibility(
          visible = showScrollToTop,
          enter = fadeIn() + scaleIn(),
          exit = fadeOut() + scaleOut(),
          modifier =
            Modifier.align(Alignment.BottomEnd)
              .padding(end = 20.dp, bottom = paddingValues.calculateBottomPadding() + 20.dp),
        ) {
          CircularIconButton(
            icon = TwineIcons.ArrowUp,
            label = stringResource(Res.string.scrollToTop),
            backgroundColorProvider = { colorScheme.inverseSurface },
            contentColorProvider = { colorScheme.inverseOnSurface },
            borderColor = Color.Transparent,
            onClick = { coroutineScope.launch { listState.animateScrollToItem(0) } },
          )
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
      isLoading = state.isFeedInProgress(selectedFeed),
      onAddFeed = { dispatch(DiscoveryEvent.AddFeedClicked(selectedFeed)) },
      onRemoveFeed = {
        dispatch(
          DiscoveryEvent.RemoveFeedClicked(
            feed = selectedFeed,
            requireConfirmation = !showDoneButton,
          )
        )
      },
      onRetryPreview = { dispatch(DiscoveryEvent.RetryFeedPreview) },
      dismiss = { dispatch(DiscoveryEvent.HideFeedPreview) },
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

@Composable
private fun DiscoveryTopBar(
  state: DiscoveryState,
  chipListState: androidx.compose.foundation.lazy.LazyListState,
  showOnboardingChrome: Boolean,
  goBack: () -> Unit,
  onImportOpml: () -> Unit,
  openPaywall: () -> Unit,
  dispatch: (DiscoveryEvent) -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val focusManager = LocalFocusManager.current

  Column(modifier = Modifier.fillMaxWidth().background(colorScheme.backdrop)) {
    if (showOnboardingChrome) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CircularIconButton(
          icon = TwineIcons.ArrowBack,
          label = stringResource(Res.string.buttonGoBack),
          onClick = goBack,
        )

        Spacer(Modifier.weight(1f))

        TranslucentButton(
          text = stringResource(Res.string.discoveryImportOpmlShort),
          onClick = onImportOpml,
        )
      }

      Column(
        modifier =
          Modifier.fillMaxWidth()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = Constants.MAX_CONTENT_WIDTH)
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 10.dp)
      ) {
        Text(
          text = stringResource(Res.string.discoveryOnboardingTitle),
          style = MaterialTheme.typography.headlineSmall,
          color = colorScheme.onSurface,
        )

        Spacer(Modifier.height(4.dp))

        val subtitle =
          if (state.isSubscribed) {
            stringResource(Res.string.discoveryOnboardingHintCompact)
          } else {
            stringResource(
              Res.string.discoveryOnboardingHintWithLimitCompact,
              state.addedFeedCount,
              Constants.MAX_FREE_FEEDS,
            )
          }

        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
        )
      }
    } else {
      SimpleTopAppBar(
        title = stringResource(Res.string.discoveryTitle),
        onBackClick = goBack,
        showDivider = false,
      )
    }

    Column(
      modifier =
        Modifier.fillMaxWidth()
          .wrapContentWidth(Alignment.CenterHorizontally)
          .widthIn(max = Constants.MAX_CONTENT_WIDTH)
          .fillMaxWidth()
    ) {
      AnimatedVisibility(
        visible = state.isFreeLimitReached,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
      ) {
        FreeLimitBanner(
          addedCount = state.addedFeedCount,
          onUpgradeClick = openPaywall,
          modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp),
        )
      }

      DiscoverySearchBar(
        query = state.searchQuery,
        onQueryChange = { dispatch(DiscoveryEvent.SearchQueryChanged(it)) },
        onClearClick = { dispatch(DiscoveryEvent.SearchQueryChanged(TextFieldValue())) },
        onSearchAction = {
          focusManager.clearFocus()
          if (state.canShowCustomLookupCard) {
            dispatch(DiscoveryEvent.LookupCustomFeed(state.searchQuery.text))
          }
        },
        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 6.dp),
      )

      AnimatedVisibility(visible = state.categories.isNotEmpty()) {
        DiscoveryCategoryChipRail(
          state = state,
          chipListState = chipListState,
          onCategorySelected = { category ->
            focusManager.clearFocus()
            dispatch(DiscoveryEvent.CategorySelected(category))
          },
        )
      }
    }

    HorizontalDivider(color = colorScheme.outlineVariant)
  }
}

@Composable
private fun FreeLimitBanner(
  addedCount: Int,
  onUpgradeClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val shape = RoundedCornerShape(12.dp)

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(shape)
        .background(colorScheme.primaryContainer.copy(alpha = 0.45f), shape)
        .clickable(onClick = onUpgradeClick)
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(
      modifier = Modifier.size(16.dp),
      imageVector = TwineIcons.StarShine,
      contentDescription = null,
      tint = colorScheme.primary,
    )

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = stringResource(Res.string.discoveryUnlockUnlimited),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = colorScheme.primary,
      )
      Text(
        text =
          stringResource(
            Res.string.discoveryFreeLimitReached,
            addedCount,
            Constants.MAX_FREE_FEEDS,
          ),
        style = MaterialTheme.typography.labelSmall,
        color = colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun DiscoverySearchBar(
  query: TextFieldValue,
  onQueryChange: (TextFieldValue) -> Unit,
  onClearClick: () -> Unit,
  onSearchAction: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyles = LocalTranslucentStyles.current

  TextField(
    modifier =
      modifier
        .fillMaxWidth()
        .requiredHeight(50.dp)
        .border(1.dp, translucentStyles.default.outline, SearchBarShape),
    value = query,
    onValueChange = onQueryChange,
    singleLine = true,
    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colorScheme.onSurface),
    shape = SearchBarShape,
    keyboardOptions =
      KeyboardOptions(
        autoCorrectEnabled = false,
        keyboardType = KeyboardType.Uri,
        imeAction = ImeAction.Search,
      ),
    keyboardActions = KeyboardActions(onSearch = { onSearchAction() }),
    leadingIcon = {
      Icon(
        imageVector = TwineIcons.Search,
        contentDescription = null,
        modifier = Modifier.requiredSize(18.dp),
        tint = colorScheme.onSurfaceVariant,
      )
    },
    trailingIcon = {
      if (query.text.isNotBlank()) {
        IconButton(
          icon = TwineIcons.Close,
          contentDescription = null,
          size = IconButtonSize.Small,
          onClick = onClearClick,
        )
      }
    },
    placeholder = {
      Text(
        text = stringResource(Res.string.discoverySearchHintWithUrl),
        style = MaterialTheme.typography.bodyMedium,
        color = colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    },
    colors =
      TextFieldDefaults.colors(
        unfocusedContainerColor = translucentStyles.default.background,
        focusedContainerColor = translucentStyles.default.background,
        disabledContainerColor = translucentStyles.default.background,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
        errorIndicatorColor = Color.Transparent,
        cursorColor = colorScheme.primary,
        selectionColors =
          TextSelectionColors(
            handleColor = colorScheme.primary,
            backgroundColor = colorScheme.primary.copy(alpha = 0.4f),
          ),
      ),
  )
}

@Composable
private fun DiscoveryCategoryChipRail(
  state: DiscoveryState,
  chipListState: androidx.compose.foundation.lazy.LazyListState,
  onCategorySelected: (String?) -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyRow(
    modifier = modifier.fillMaxWidth().scrollOnMouseWheel(chipListState),
    state = chipListState,
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    item(key = "Category:All") {
      CategoryChip(
        label = stringResource(Res.string.discoveryAllCategories),
        selected = state.selectedCategory == null,
        addedCount = 0,
        onClick = { onCategorySelected(null) },
      )
    }

    items(items = state.groups, key = { "Category:${it.name}" }) { group ->
      CategoryChip(
        label = group.name,
        selected = state.selectedCategory == group.name,
        addedCount = state.addedCountForGroup(group),
        onClick = {
          val nextCategory = if (state.selectedCategory == group.name) null else group.name
          onCategorySelected(nextCategory)
        },
      )
    }
  }
}

@Composable
private fun CategoryChip(
  label: String,
  selected: Boolean,
  addedCount: Int,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyle = LocalTranslucentStyles.current
  val containerColor by
    animateColorAsState(
      targetValue =
        if (selected) colorScheme.inverseSurface else translucentStyle.default.background,
      animationSpec = spring(stiffness = Spring.StiffnessMedium),
      label = "CategoryChipContainer",
    )
  val contentColor by
    animateColorAsState(
      targetValue = if (selected) colorScheme.inverseOnSurface else colorScheme.onSurface,
      animationSpec = spring(stiffness = Spring.StiffnessMedium),
      label = "CategoryChipContent",
    )

  Row(
    modifier =
      modifier
        .clip(CategoryChipShape)
        .background(containerColor, CategoryChipShape)
        .clickable(onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 7.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      color = contentColor,
      maxLines = 1,
    )

    if (addedCount > 0) {
      Text(
        text = addedCount.toString(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = if (selected) colorScheme.inversePrimary else colorScheme.primary,
      )
    }
  }
}

@Composable
private fun DiscoveryCategorySubHeader(
  name: String,
  count: Int,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(horizontal = 24.dp)
        .padding(top = 20.dp, bottom = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = name,
      style = MaterialTheme.typography.titleSmall,
      color = colorScheme.onSurfaceVariant,
    )

    Text(
      text = count.toString(),
      style = MaterialTheme.typography.labelMedium,
      color = colorScheme.primary,
    )
  }
}

@Composable
private fun DiscoveryFeedItem(
  feed: DiscoveryFeed,
  isAdded: Boolean,
  isLoading: Boolean,
  onAddFeed: () -> Unit,
  onRemoveFeed: () -> Unit,
  onFeedClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val haptic = LocalHapticFeedback.current

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp)
        .clip(FeedItemShape)
        .clickable(onClick = onFeedClick)
        .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    FeedIcon(
      icon = feed.icon,
      homepageLink = feed.homepageLink,
      showFeedFavIcon = !feed.useFeedIcon,
      contentDescription = null,
      modifier =
        Modifier.requiredSize(44.dp).border(1.dp, colorScheme.outlineVariant, FeedIconShape),
    )

    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        text = feed.name,
        style = MaterialTheme.typography.titleMedium,
        color = colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      val displayDescription = remember(feed.description) { feed.description.truncateForDisplay() }
      if (displayDescription.isNotBlank()) {
        Text(
          text = displayDescription,
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    DiscoveryAddButton(
      isAdded = isAdded,
      isLoading = isLoading,
      onClick = {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (isAdded) {
          onRemoveFeed()
        } else {
          onAddFeed()
        }
      },
    )
  }
}

@Composable
private fun DiscoveryAddButton(
  isAdded: Boolean,
  isLoading: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val containerColor by
    animateColorAsState(
      targetValue = if (isAdded) colorScheme.surfaceContainerHigh else colorScheme.primary,
      animationSpec = spring(stiffness = Spring.StiffnessMedium),
      label = "DiscoveryAddButtonContainer",
    )
  val contentColor by
    animateColorAsState(
      targetValue = if (isAdded) colorScheme.onSurfaceVariant else colorScheme.onPrimary,
      animationSpec = spring(stiffness = Spring.StiffnessMedium),
      label = "DiscoveryAddButtonContent",
    )

  Box(
    modifier =
      modifier
        .requiredHeight(36.dp)
        .clip(CircleShape)
        .background(containerColor, CircleShape)
        .then(
          if (isAdded) {
            Modifier.border(1.dp, colorScheme.outlineVariant, CircleShape)
          } else {
            Modifier
          }
        )
        .clickable(enabled = !isLoading, onClick = onClick)
        .padding(horizontal = 14.dp),
    contentAlignment = Alignment.Center,
  ) {
    AnimatedContent(
      targetState =
        when {
          isLoading -> FeedAddButtonVisualState.Loading
          isAdded -> FeedAddButtonVisualState.Added
          else -> FeedAddButtonVisualState.Idle
        },
      transitionSpec = {
        (fadeIn(tween(160)) + scaleIn(initialScale = 0.92f)) togetherWith
          (fadeOut(tween(120)) + scaleOut(targetScale = 0.92f))
      },
      label = "DiscoveryAddButtonState",
    ) { visualState ->
      when (visualState) {
        FeedAddButtonVisualState.Loading -> {
          CircularProgressIndicator(
            modifier = Modifier.requiredSize(16.dp),
            color = contentColor,
            strokeWidth = 2.dp,
          )
        }
        FeedAddButtonVisualState.Added -> {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = TwineIcons.Check,
              contentDescription = null,
              modifier = Modifier.requiredSize(15.dp),
              tint = colorScheme.primary,
            )
            Text(
              text = stringResource(Res.string.discoveryAdded),
              style = MaterialTheme.typography.labelMedium,
              color = contentColor,
            )
          }
        }
        FeedAddButtonVisualState.Idle -> {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(
              imageVector = TwineIcons.Add,
              contentDescription = null,
              modifier = Modifier.requiredSize(15.dp),
              tint = contentColor,
            )
            Text(
              text = stringResource(Res.string.discoveryAddFeed),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = contentColor,
            )
          }
        }
      }
    }
  }
}

private enum class FeedAddButtonVisualState {
  Idle,
  Loading,
  Added,
}

@Composable
private fun DiscoveryEmptyState(
  hasCategoryFilter: Boolean,
  onClearCategory: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  Column(
    modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = stringResource(Res.string.discoveryNoResults),
      style = MaterialTheme.typography.bodyLarge,
      color = colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )

    if (hasCategoryFilter) {
      TranslucentButton(
        text = stringResource(Res.string.discoverySearchAllCategories),
        onClick = onClearCategory,
      )
    }
  }
}

@Composable
private fun DirectFeedLookupCard(
  query: String,
  isLoading: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 12.dp)
        .clip(FeedItemShape)
        .background(colorScheme.surfaceContainerLow, FeedItemShape)
        .border(BorderStroke(1.dp, colorScheme.outlineVariant), FeedItemShape)
        .clickable(enabled = !isLoading, onClick = onClick)
        .padding(16.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Box(
      modifier =
        Modifier.requiredSize(40.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(colorScheme.surfaceContainerHigh),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = TwineIcons.RSS,
        contentDescription = null,
        modifier = Modifier.requiredSize(20.dp),
        tint = colorScheme.primary,
      )
    }

    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = stringResource(Res.string.discoveryLookupTitle, query),
        style = MaterialTheme.typography.titleSmall,
        color = colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = stringResource(Res.string.discoveryLookupSubtitle),
        style = MaterialTheme.typography.bodySmall,
        color = colorScheme.onSurfaceVariant,
      )
    }

    if (isLoading) {
      CircularProgressIndicator(
        modifier = Modifier.requiredSize(20.dp),
        color = colorScheme.primary,
        strokeWidth = 2.dp,
      )
    }
  }
}

@Composable
private fun DiscoveryOnboardingBottomBar(
  addedFeedCount: Int,
  remainingOnboardingFeeds: Int,
  canFinishOnboarding: Boolean,
  onDone: () -> Unit,
) {
  val colorScheme = AppTheme.colorScheme

  Column(
    modifier = Modifier.fillMaxWidth().background(colorScheme.backdrop),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    HorizontalDivider(color = colorScheme.outlineVariant)

    Box(
      modifier =
        Modifier.widthIn(max = Constants.MAX_CONTENT_WIDTH)
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
      Button(
        onClick = onDone,
        enabled = canFinishOnboarding,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shape = MaterialTheme.shapes.extraLarge,
      ) {
        val label =
          if (canFinishOnboarding) {
            pluralStringResource(
              Res.plurals.discoveryOnboardingContinue,
              addedFeedCount,
              addedFeedCount,
            )
          } else {
            pluralStringResource(
              Res.plurals.discoveryOnboardingSelectMore,
              remainingOnboardingFeeds,
              remainingOnboardingFeeds,
            )
          }

        AnimatedContent(
          targetState = label,
          transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
          label = "OnboardingContinueLabel",
        ) { targetLabel ->
          Text(
            text = targetLabel,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
  }
}

private fun previewDiscoveryGroups() =
  persistentListOf(
    DiscoveryGroup(
      name = "Technology",
      feeds =
        listOf(
          DiscoveryFeed(
            name = "The Verge",
            link = "https://www.theverge.com/rss/index.xml",
            description =
              "Covering the intersection of technology, science, art, and culture with reviews and features.",
            homepageLink = "https://www.theverge.com",
            icon = "",
            useFeedIcon = false,
          ),
          DiscoveryFeed(
            name = "Ars Technica",
            link = "https://arstechnica.com/feed/",
            description =
              "Serving the technologist since 1998. Deep dives into hardware, science, policy, and software.",
            homepageLink = "https://arstechnica.com",
            icon = "",
            useFeedIcon = false,
          ),
          DiscoveryFeed(
            name = "404 Media",
            link = "https://www.404media.co/rss/",
            description =
              "Independent journalism exploring how technology shapes our digital world.",
            homepageLink = "https://www.404media.co",
            icon = "",
            useFeedIcon = false,
          ),
        ),
    ),
    DiscoveryGroup(
      name = "Development",
      feeds =
        listOf(
          DiscoveryFeed(
            name = "Kotlin Blog",
            link = "https://blog.jetbrains.com/kotlin/feed/",
            description =
              "Official updates on Kotlin Multiplatform, Compose, compiler releases, and ecosystem tools.",
            homepageLink = "https://blog.jetbrains.com/kotlin/",
            icon = "",
            useFeedIcon = false,
          ),
          DiscoveryFeed(
            name = "Android Developers",
            link = "https://android-developers.googleblog.com/atom.xml",
            description =
              "The latest Jetpack, Compose, performance, and platform announcements from Google.",
            homepageLink = "https://android-developers.googleblog.com/",
            icon = "",
            useFeedIcon = false,
          ),
        ),
    ),
    DiscoveryGroup(
      name = "Design",
      feeds =
        listOf(
          DiscoveryFeed(
            name = "Smashing Magazine",
            link = "https://www.smashingmagazine.com/feed/",
            description =
              "Practical articles on interface design, typography, accessibility, and front-end craft.",
            homepageLink = "https://www.smashingmagazine.com/",
            icon = "",
            useFeedIcon = false,
          )
        ),
    ),
    DiscoveryGroup(
      name = "Podcasts",
      feeds =
        listOf(
          DiscoveryFeed(
            name = "Waveform",
            link = "https://feeds.megaphone.fm/waveform",
            description = "A tech podcast for the gadget-obsessed hosted by MKBHD and co-hosts.",
            homepageLink = "https://www.voxmedia.com/",
            icon = "",
            useFeedIcon = false,
          )
        ),
    ),
    DiscoveryGroup(
      name = "News",
      feeds =
        listOf(
          DiscoveryFeed(
            name = "Reuters World",
            link = "https://www.reuters.com/world/rss",
            description = "Breaking international news and analysis from bureaus worldwide.",
            homepageLink = "https://www.reuters.com/",
            icon = "",
            useFeedIcon = false,
          )
        ),
    ),
  )

private fun previewDiscoveryState(addedCount: Int = 2): DiscoveryState {
  val addedLinks =
    persistentMapOf(
      "https://www.theverge.com/rss/index.xml" to "id-verge",
      "https://blog.jetbrains.com/kotlin/feed" to "id-kotlin",
      "https://www.smashingmagazine.com/feed" to "id-smashing",
    )
  return DiscoveryState.DEFAULT.copy(
    groups = previewDiscoveryGroups(),
    addedFeedIdByLink = addedLinks,
    addedFeedCount = addedCount,
  )
}

private fun previewLoadedFeedState(): DiscoveryFeedPreviewState.Loaded {
  val now = Clock.System.now().toEpochMilliseconds()
  val hourMillis = 3_600_000L
  return DiscoveryFeedPreviewState.Loaded(
    posts =
      persistentListOf(
        DiscoveryPreviewPost(
          title = "Inside the next wave of local-first mobile reading tools",
          description =
            "Why fast offline sync, clean typography, and direct RSS feeds are winning back thoughtful readers.",
          link = "https://arstechnica.com/post-1",
          imageUrl = null,
          audioUrl = null,
          date = now - 2 * hourMillis,
          isDateParsedCorrectly = true,
        ),
        DiscoveryPreviewPost(
          title = "Hands-on with modern cross-platform shaders in Compose",
          description =
            "How AGSL and SkSL let apps share tactile halftone gradients across Android, iOS, and Desktop.",
          link = "https://arstechnica.com/post-2",
          imageUrl = null,
          audioUrl = null,
          date = now - 6 * hourMillis,
          isDateParsedCorrectly = true,
        ),
        DiscoveryPreviewPost(
          title = "Weekly Dispatch: Open standards on the independent web",
          description =
            "A 38-minute conversation on Atom, JSON Feed, and why portable subscriptions matter.",
          link = "https://arstechnica.com/post-3",
          imageUrl = null,
          audioUrl = "https://arstechnica.com/audio.mp3",
          date = now - 24 * hourMillis,
          isDateParsedCorrectly = true,
        ),
        DiscoveryPreviewPost(
          title = "Benchmarking battery impact of background feed syncing",
          description =
            "Comparing incremental conditional requests against full XML pulls across mobile radios.",
          link = "https://arstechnica.com/post-4",
          imageUrl = null,
          audioUrl = null,
          date = now - 48 * hourMillis,
          isDateParsedCorrectly = true,
        ),
      ),
    latestPostDate = now - 2 * hourMillis,
    cadence = DiscoveryFeedCadence.PostsPerDay(4),
    resolvedFeedName = "Ars Technica",
    resolvedDescription =
      "Serving the technologist since 1998. Deep dives into hardware, science, policy, and software.",
    resolvedHomepageLink = "https://arstechnica.com",
    resolvedFeedLink = "https://arstechnica.com/feed/",
    resolvedIcon = null,
  )
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun DiscoveryPreview() {
  AppTheme(useDarkTheme = false) {
    DiscoveryContent(
      state = previewDiscoveryState(addedCount = 3),
      snackbarHostState = remember { SnackbarHostState() },
      dispatch = {},
      goBack = {},
      showDoneButton = false,
      onDone = {},
      onImportOpml = {},
      openPaywall = {},
    )
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun DiscoveryOnboardingPreview() {
  AppTheme(useDarkTheme = true) {
    DiscoveryContent(
      state = previewDiscoveryState(addedCount = 3),
      snackbarHostState = remember { SnackbarHostState() },
      dispatch = {},
      goBack = {},
      showDoneButton = true,
      onDone = {},
      onImportOpml = {},
      openPaywall = {},
    )
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun DiscoveryFeedPreviewSheetPreview() {
  AppTheme(useDarkTheme = true) {
    val state = previewDiscoveryState(addedCount = 3)
    val previewFeed = state.groups.first().feeds[1]
    val colorScheme = AppTheme.colorScheme

    Box(modifier = Modifier.fillMaxSize()) {
      DiscoveryContent(
        state = state,
        snackbarHostState = remember { SnackbarHostState() },
        dispatch = {},
        goBack = {},
        showDoneButton = false,
        onDone = {},
        onImportOpml = {},
        openPaywall = {},
      )

      Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))

      Surface(
        modifier =
          Modifier.align(Alignment.BottomCenter)
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 56.dp),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = colorScheme.surfaceContainerLow,
        contentColor = colorScheme.onSurface,
      ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
          Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            contentAlignment = Alignment.Center,
          ) {
            Box(
              modifier =
                Modifier.size(width = 32.dp, height = 4.dp)
                  .clip(CircleShape)
                  .background(colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
            )
          }

          DiscoveryFeedPreviewSheetBody(
            feed = previewFeed,
            category = "Technology",
            previewState = previewLoadedFeedState(),
            isAdded = false,
            isLoading = false,
            onAddFeed = {},
            onRemoveFeed = {},
            onRetryPreview = {},
          )
        }
      }
    }
  }
}
