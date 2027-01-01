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

package dev.sasikanth.rss.reader.feedhealth.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.components.CompactEmptyState
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.components.EmptyState
import dev.sasikanth.rss.reader.components.SelectablePillChip
import dev.sasikanth.rss.reader.components.SimpleTopAppBar
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.FeedFetchErrorType
import dev.sasikanth.rss.reader.core.model.local.FeedHealthItem
import dev.sasikanth.rss.reader.core.model.local.FeedHealthStatus
import dev.sasikanth.rss.reader.feedhealth.FeedHealthEffect
import dev.sasikanth.rss.reader.feedhealth.FeedHealthEvent
import dev.sasikanth.rss.reader.feedhealth.FeedHealthFilter
import dev.sasikanth.rss.reader.feedhealth.FeedHealthSortOrder
import dev.sasikanth.rss.reader.feedhealth.FeedHealthState
import dev.sasikanth.rss.reader.feedhealth.FeedHealthViewModel
import dev.sasikanth.rss.reader.resources.icons.CalendarClock
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.CheckCircle
import dev.sasikanth.rss.reader.resources.icons.MonitorHeart
import dev.sasikanth.rss.reader.resources.icons.Pause
import dev.sasikanth.rss.reader.resources.icons.Refresh
import dev.sasikanth.rss.reader.resources.icons.Sort
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.verticalAlphaEdgeFade
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.restrictContentWidth
import dev.sasikanth.rss.reader.utils.scrollOnMouseWheel
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.feedHealthEmptyAll
import twine.shared.generated.resources.feedHealthEmptyHealthy
import twine.shared.generated.resources.feedHealthEmptyInactive
import twine.shared.generated.resources.feedHealthEmptyIssues
import twine.shared.generated.resources.feedHealthEmptyNeverUpdated
import twine.shared.generated.resources.feedHealthEmptyPaused
import twine.shared.generated.resources.feedHealthFilterAll
import twine.shared.generated.resources.feedHealthFilterHealthy
import twine.shared.generated.resources.feedHealthFilterInactive
import twine.shared.generated.resources.feedHealthFilterIssues
import twine.shared.generated.resources.feedHealthFilterNeverUpdated
import twine.shared.generated.resources.feedHealthFilterPaused
import twine.shared.generated.resources.feedHealthRemovedSnackbar
import twine.shared.generated.resources.feedHealthRetryAll
import twine.shared.generated.resources.feedHealthRetrying
import twine.shared.generated.resources.feedHealthServerManagedNotice
import twine.shared.generated.resources.feedHealthSortBy
import twine.shared.generated.resources.feedHealthSortMostActive
import twine.shared.generated.resources.feedHealthSortStatus
import twine.shared.generated.resources.feedHealthSummaryAllHealthy
import twine.shared.generated.resources.feedHealthSummaryHealthyCount
import twine.shared.generated.resources.feedHealthSummaryInactiveCount
import twine.shared.generated.resources.feedHealthSummaryIssues
import twine.shared.generated.resources.feedHealthSummaryPausedCount
import twine.shared.generated.resources.feedHealthTitle
import twine.shared.generated.resources.feedHealthUndo

@Composable
fun FeedHealthScreen(
  viewModel: FeedHealthViewModel,
  openFeedInfoSheet: (feedId: String) -> Unit,
  goBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is FeedHealthEffect.ShowUndoRemoveSnackbar -> {
          snackbarHostState.currentSnackbarData?.dismiss()
          scope.launch {
            val message = getString(Res.string.feedHealthRemovedSnackbar, effect.feedName)
            val undoLabel = getString(Res.string.feedHealthUndo)
            val result =
              withTimeoutOrNull(UNDO_SNACKBAR_DURATION_MS) {
                snackbarHostState.showSnackbar(
                  message = message,
                  actionLabel = undoLabel,
                  duration = SnackbarDuration.Indefinite,
                )
              }
            if (result == null) {
              snackbarHostState.currentSnackbarData?.dismiss()
            }
            if (result == SnackbarResult.ActionPerformed) {
              viewModel.dispatch(FeedHealthEvent.UndoRemoveFeed(effect.feedId))
            } else {
              viewModel.dispatch(FeedHealthEvent.CommitRemoveFeed(effect.feedId))
            }
          }
        }
      }
    }
  }

  FeedHealthContent(
    state = state,
    snackbarHostState = snackbarHostState,
    onEvent = viewModel::dispatch,
    openFeedInfoSheet = openFeedInfoSheet,
    goBack = goBack,
    modifier = modifier,
  )
}

@Composable
internal fun FeedHealthContent(
  state: FeedHealthState,
  snackbarHostState: SnackbarHostState,
  onEvent: (FeedHealthEvent) -> Unit,
  openFeedInfoSheet: (feedId: String) -> Unit,
  goBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val listState = rememberLazyListState()
  val coroutineScope = rememberCoroutineScope()
  val navBarBottomPadding =
    WindowInsets.navigationBars
      .only(WindowInsetsSides.Bottom)
      .asPaddingValues()
      .calculateBottomPadding()
  val showTopBarRetry by
    remember(listState, state.canRetryFeeds, state.issuesCount, state.neverUpdatedCount) {
      derivedStateOf {
        state.canRetryFeeds &&
          ((state.issuesCount > 0 && listState.firstVisibleItemIndex > 0) ||
            (state.issuesCount == 0 && state.neverUpdatedCount > 0))
      }
    }

  Scaffold(
    modifier = modifier,
    topBar = {
      SimpleTopAppBar(
        title = stringResource(Res.string.feedHealthTitle),
        onBackClick = goBack,
        actions = {
          Row(
            modifier = Modifier.padding(end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            AnimatedVisibility(visible = showTopBarRetry, enter = fadeIn(), exit = fadeOut()) {
              if (state.isRetryingAll) {
                Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                  CircularProgressIndicator(
                    modifier = Modifier.requiredSize(20.dp),
                    strokeWidth = 2.dp,
                    color = AppTheme.colorScheme.primary,
                  )
                }
              } else {
                CircularIconButton(
                  icon = TwineIcons.Refresh,
                  label = stringResource(Res.string.feedHealthRetryAll),
                  onClick = { onEvent(FeedHealthEvent.RetryAllIssues) },
                )
              }
            }

            if (state.items.isNotEmpty()) {
              FeedHealthSortButton(
                sortOrder = state.sortOrder,
                onSelectSortOrder = { sortOrder ->
                  if (sortOrder != state.sortOrder) {
                    onEvent(FeedHealthEvent.SelectSortOrder(sortOrder))
                    coroutineScope.launch { listState.animateScrollToItem(0) }
                  }
                },
              )
            }
          }
        },
      )
    },
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    containerColor = Color.Transparent,
    contentColor = Color.Unspecified,
  ) { innerPadding ->
    if (state.isLoaded && state.items.isEmpty()) {
      EmptyState(
        icon = TwineIcons.MonitorHeart,
        title = stringResource(Res.string.feedHealthEmptyAll),
        modifier = Modifier.fillMaxSize().padding(innerPadding),
      )
    } else {
      val density = LocalDensity.current
      val topBarHeightPx = with(density) { innerPadding.calculateTopPadding().toPx() }
      val topFadeSolidPx = (topBarHeightPx - with(density) { 12.dp.toPx() }).coerceAtLeast(0f)
      val topFadeDistancePx = remember(density) { with(density) { 36.dp.toPx() } }
      val topFadeScrollThresholdPx = remember(density) { with(density) { 16.dp.toPx() } }
      val bottomFadeHeightPx = with(density) { (navBarBottomPadding + 32.dp).toPx() }
      val topAlphaProvider =
        remember(listState, topFadeScrollThresholdPx) {
          {
            if (listState.firstVisibleItemIndex == 0) {
              (listState.firstVisibleItemScrollOffset / topFadeScrollThresholdPx).coerceIn(0f, 1f)
            } else {
              1f
            }
          }
        }
      val bottomAlphaProvider =
        remember(listState) { { if (listState.canScrollForward) 1f else 0f } }

      val scrollbarHoverState = rememberScrollbarHoverState()
      Box(modifier = Modifier.fillMaxSize().trackScrollbarHover(scrollbarHoverState)) {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .verticalAlphaEdgeFade(
                topFadeSolidPx = topFadeSolidPx,
                topFadeDistancePx = topFadeDistancePx,
                topAlphaProvider = topAlphaProvider,
                bottomFadeHeightPx = bottomFadeHeightPx,
                bottomAlphaProvider = bottomAlphaProvider,
              ),
          contentAlignment = Alignment.TopCenter,
        ) {
          LazyColumn(
            modifier = Modifier.fillMaxSize().restrictContentWidth(),
            state = listState,
            contentPadding =
              PaddingValues(
                top = innerPadding.calculateTopPadding() + 8.dp,
                bottom = navBarBottomPadding + 32.dp,
              ),
          ) {
            if (state.items.isNotEmpty()) {
              item(key = "SummaryHeader", contentType = "SummaryHeader") {
                FeedHealthSummaryHeader(
                  state = state,
                  onRetryAllClick = { onEvent(FeedHealthEvent.RetryAllIssues) },
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                )
              }

              if (state.isServerManagedWithoutHealth) {
                item(key = "ServerManagedNotice", contentType = "Notice") {
                  Text(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 6.dp),
                    text = stringResource(Res.string.feedHealthServerManagedNotice),
                    style = MaterialTheme.typography.bodySmall,
                    color = AppTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }

              item(key = "FilterChips", contentType = "FilterChips") {
                FeedHealthFilterRow(
                  state = state,
                  onSelectFilter = { onEvent(FeedHealthEvent.SelectFilter(it)) },
                  modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
                )
              }
            }

            val filteredItems = state.filteredItems
            if (state.isLoaded && state.items.isNotEmpty() && filteredItems.isEmpty()) {
              item(key = "EmptyState", contentType = "EmptyState") {
                FeedHealthEmptyState(
                  filter = state.selectedFilter,
                  modifier = Modifier.fillMaxWidth(),
                )
              }
            } else {
              itemsIndexed(
                items = filteredItems,
                key = { _, item -> item.id },
                contentType = { _, _ -> "FeedHealthItem" },
              ) { index, item ->
                Column(modifier = Modifier.fillMaxWidth().animateItem()) {
                  FeedHealthRow(
                    item = item,
                    isRetrying = item.id in state.retryingFeedIds,
                    canRetry = state.canRetryFeeds,
                    canPause = state.canPauseFeeds,
                    onClick = { openFeedInfoSheet(item.id) },
                    onRetryClick = { onEvent(FeedHealthEvent.RetryFeed(item.id)) },
                    onTogglePauseClick = {
                      onEvent(
                        FeedHealthEvent.TogglePauseFeed(feedId = item.id, isPaused = !item.isPaused)
                      )
                    },
                    onRemoveClick = {
                      onEvent(
                        FeedHealthEvent.RequestRemoveFeed(feedId = item.id, feedName = item.name)
                      )
                    },
                    modifier = Modifier.fillMaxWidth(),
                  )

                  if (index < filteredItems.lastIndex) {
                    HorizontalDivider(
                      modifier = Modifier.padding(horizontal = 24.dp),
                      color = AppTheme.colorScheme.outlineVariant,
                    )
                  }
                }
              }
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
                top = innerPadding.calculateTopPadding() + 4.dp,
                bottom = navBarBottomPadding + 8.dp,
                end = 4.dp,
              ),
        )
      }
    }
  }
}

@Composable
private fun FeedHealthSummaryHeader(
  state: FeedHealthState,
  onRetryAllClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val hasIssues = state.issuesCount > 0
  val title =
    if (hasIssues) {
      pluralStringResource(
        Res.plurals.feedHealthSummaryIssues,
        state.issuesCount,
        state.issuesCount,
      )
    } else {
      stringResource(Res.string.feedHealthSummaryAllHealthy)
    }

  val subtitleParts = buildList {
    if (state.healthyCount > 0) {
      add(stringResource(Res.string.feedHealthSummaryHealthyCount, state.healthyCount))
    }
    if (state.inactiveCount > 0) {
      add(stringResource(Res.string.feedHealthSummaryInactiveCount, state.inactiveCount))
    }
    if (state.pausedCount > 0) {
      add(stringResource(Res.string.feedHealthSummaryPausedCount, state.pausedCount))
    }
  }
  val subtitle = subtitleParts.joinToString(" ${Constants.BULLET_POINT} ")

  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = if (hasIssues) colorScheme.error else colorScheme.onSurface,
      )

      if (subtitle.isNotBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
        )
      }
    }

    if (state.canRetryFeeds && hasIssues) {
      TranslucentButton(
        text =
          if (state.isRetryingAll) {
            stringResource(Res.string.feedHealthRetrying)
          } else {
            stringResource(Res.string.feedHealthRetryAll)
          },
        leadingIcon = if (state.isRetryingAll) null else TwineIcons.Refresh,
        enabled = !state.isRetryingAll,
        onClick = onRetryAllClick,
      )
    }
  }
}

@Composable
private fun FeedHealthFilterRow(
  state: FeedHealthState,
  onSelectFilter: (FeedHealthFilter) -> Unit,
  modifier: Modifier = Modifier,
) {
  val visibleFilters =
    remember(state.neverUpdatedCount, state.pausedCount) {
      buildList {
        add(FeedHealthFilter.All)
        add(FeedHealthFilter.Issues)
        add(FeedHealthFilter.Inactive)
        if (state.neverUpdatedCount > 0) add(FeedHealthFilter.NeverUpdated)
        if (state.pausedCount > 0) add(FeedHealthFilter.Paused)
        add(FeedHealthFilter.Healthy)
      }
    }

  val filterListState = rememberLazyListState()

  LazyRow(
    state = filterListState,
    modifier = modifier.fillMaxWidth().scrollOnMouseWheel(filterListState),
    contentPadding = PaddingValues(horizontal = 24.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    items(items = visibleFilters, key = { it.name }) { filter ->
      val label =
        when (filter) {
          FeedHealthFilter.All -> stringResource(Res.string.feedHealthFilterAll)
          FeedHealthFilter.Issues -> stringResource(Res.string.feedHealthFilterIssues)
          FeedHealthFilter.Inactive -> stringResource(Res.string.feedHealthFilterInactive)
          FeedHealthFilter.NeverUpdated -> stringResource(Res.string.feedHealthFilterNeverUpdated)
          FeedHealthFilter.Paused -> stringResource(Res.string.feedHealthFilterPaused)
          FeedHealthFilter.Healthy -> stringResource(Res.string.feedHealthFilterHealthy)
        }
      val count =
        when (filter) {
          FeedHealthFilter.All -> state.items.size
          FeedHealthFilter.Issues -> state.issuesCount
          FeedHealthFilter.Inactive -> state.inactiveCount
          FeedHealthFilter.NeverUpdated -> state.neverUpdatedCount
          FeedHealthFilter.Paused -> state.pausedCount
          FeedHealthFilter.Healthy -> state.healthyCount
        }
      val countStyle = MaterialTheme.typography.labelMedium

      SelectablePillChip(
        selected = state.selectedFilter == filter,
        label = label,
        onClick = { onSelectFilter(filter) },
        trailingContent = { colorProducer ->
          BasicText(
            text = count.toString(),
            style = countStyle,
            color = { colorProducer().copy(alpha = 0.72f) },
          )
        },
      )
    }
  }
}

@Composable
private fun FeedHealthSortButton(
  sortOrder: FeedHealthSortOrder,
  onSelectSortOrder: (FeedHealthSortOrder) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  var showSortDropdown by remember { mutableStateOf(false) }
  val isHighlighted = showSortDropdown || sortOrder != FeedHealthSortOrder.Status

  Box(modifier = modifier) {
    CircularIconButton(
      icon = TwineIcons.Sort,
      label = stringResource(Res.string.feedHealthSortBy),
      backgroundColor = if (isHighlighted) colorScheme.primaryContainer else null,
      contentColor = if (isHighlighted) colorScheme.onPrimaryContainer else null,
      onClick = { showSortDropdown = true },
    )

    DropdownMenu(expanded = showSortDropdown, onDismissRequest = { showSortDropdown = false }) {
      Text(
        modifier = Modifier.padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 4.dp),
        text = stringResource(Res.string.feedHealthSortBy),
        style = MaterialTheme.typography.labelMedium,
        color = colorScheme.onSurfaceVariant,
      )

      FeedHealthSortOrder.entries.forEach { option ->
        val label =
          when (option) {
            FeedHealthSortOrder.Status -> stringResource(Res.string.feedHealthSortStatus)
            FeedHealthSortOrder.MostActive -> stringResource(Res.string.feedHealthSortMostActive)
          }
        val selected = sortOrder == option
        DropdownMenuItem(
          text = label,
          selected = selected,
          trailingIcon = if (selected) TwineIcons.Check else null,
          onClick = {
            onSelectSortOrder(option)
            showSortDropdown = false
          },
        )
      }
    }
  }
}

@Composable
private fun FeedHealthEmptyState(filter: FeedHealthFilter, modifier: Modifier = Modifier) {
  val message =
    when (filter) {
      FeedHealthFilter.All -> stringResource(Res.string.feedHealthEmptyAll)
      FeedHealthFilter.Issues -> stringResource(Res.string.feedHealthEmptyIssues)
      FeedHealthFilter.Inactive -> stringResource(Res.string.feedHealthEmptyInactive)
      FeedHealthFilter.NeverUpdated -> stringResource(Res.string.feedHealthEmptyNeverUpdated)
      FeedHealthFilter.Paused -> stringResource(Res.string.feedHealthEmptyPaused)
      FeedHealthFilter.Healthy -> stringResource(Res.string.feedHealthEmptyHealthy)
    }
  val icon =
    when (filter) {
      FeedHealthFilter.Issues,
      FeedHealthFilter.NeverUpdated -> TwineIcons.CheckCircle
      FeedHealthFilter.Inactive -> TwineIcons.CalendarClock
      FeedHealthFilter.Paused -> TwineIcons.Pause
      FeedHealthFilter.Healthy,
      FeedHealthFilter.All -> TwineIcons.MonitorHeart
    }

  CompactEmptyState(
    message = message,
    icon = icon,
    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 48.dp),
    modifier = modifier,
  )
}

@Composable
private fun FeedHealthPreviewContent() {
  val now = Clock.System.now()
  val sampleItems =
    persistentListOf(
      FeedHealthItem(
        id = "1",
        name = "Daring Fireball",
        icon = "",
        link = "https://daringfireball.net/feeds/main",
        homepageLink = "https://daringfireball.net",
        showFeedFavIcon = true,
        createdAt = now - 90.days,
        lastFetchAttemptAt = now - 2.hours,
        lastSuccessfulFetchAt = now - 3.days,
        lastPostDate = now - 4.days,
        totalPostsCount = 120,
        recentPostsCount = 6,
        consecutiveFetchErrors = 4,
        lastFetchErrorType = FeedFetchErrorType.HTTP_SERVER_ERROR,
        lastFetchErrorMessage = "HTTP 503 Service Temporarily Unavailable",
        syncError = null,
        isPaused = false,
        refreshInterval = 1.hours,
        status = FeedHealthStatus.Issues,
      ),
      FeedHealthItem(
        id = "2",
        name = "Old Design Notes",
        icon = "",
        link = "https://example.org/blog/rss.xml",
        homepageLink = "https://example.org",
        showFeedFavIcon = true,
        createdAt = now - 300.days,
        lastFetchAttemptAt = now - 1.hours,
        lastSuccessfulFetchAt = now - 1.hours,
        lastPostDate = now - 210.days,
        totalPostsCount = 14,
        recentPostsCount = 0,
        consecutiveFetchErrors = 0,
        lastFetchErrorType = null,
        lastFetchErrorMessage = null,
        syncError = null,
        isPaused = false,
        refreshInterval = 6.hours,
        status = FeedHealthStatus.Inactive,
      ),
      FeedHealthItem(
        id = "3",
        name = "The Verge",
        icon = "",
        link = "https://www.theverge.com/rss/index.xml",
        homepageLink = "https://www.theverge.com",
        showFeedFavIcon = true,
        createdAt = now - 120.days,
        lastFetchAttemptAt = now - 1.hours,
        lastSuccessfulFetchAt = now - 1.hours,
        lastPostDate = now - 2.hours,
        totalPostsCount = 640,
        recentPostsCount = 35,
        consecutiveFetchErrors = 0,
        lastFetchErrorType = null,
        lastFetchErrorMessage = null,
        syncError = null,
        isPaused = false,
        refreshInterval = 1.hours,
        status = FeedHealthStatus.Healthy,
      ),
    )

  Box(modifier = Modifier.fillMaxSize().background(AppTheme.colorScheme.backdrop)) {
    FeedHealthContent(
      state = FeedHealthState(items = sampleItems, isLoaded = true),
      snackbarHostState = remember { SnackbarHostState() },
      onEvent = {},
      openFeedInfoSheet = {},
      goBack = {},
    )
  }
}

private const val UNDO_SNACKBAR_DURATION_MS = 5_000L

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun FeedHealthPreview() {
  AppTheme(useDarkTheme = false) { FeedHealthPreviewContent() }
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun FeedHealthDarkPreview() {
  AppTheme(useDarkTheme = true) { FeedHealthPreviewContent() }
}
