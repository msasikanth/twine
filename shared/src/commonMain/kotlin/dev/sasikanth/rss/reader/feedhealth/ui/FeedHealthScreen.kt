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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.components.SelectablePillChip
import dev.sasikanth.rss.reader.components.SimpleTopAppBar
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.core.model.local.FeedHealthItem
import dev.sasikanth.rss.reader.core.model.local.FeedHealthStatus
import dev.sasikanth.rss.reader.feedhealth.FeedHealthEffect
import dev.sasikanth.rss.reader.feedhealth.FeedHealthEvent
import dev.sasikanth.rss.reader.feedhealth.FeedHealthFilter
import dev.sasikanth.rss.reader.feedhealth.FeedHealthSortOrder
import dev.sasikanth.rss.reader.feedhealth.FeedHealthState
import dev.sasikanth.rss.reader.feedhealth.FeedHealthViewModel
import dev.sasikanth.rss.reader.feedhealth.formatHealthTime
import dev.sasikanth.rss.reader.feedhealth.toDisplayLabel
import dev.sasikanth.rss.reader.feedhealth.toDisplayMessage
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.CheckCircle
import dev.sasikanth.rss.reader.resources.icons.DeleteOutline
import dev.sasikanth.rss.reader.resources.icons.Pause
import dev.sasikanth.rss.reader.resources.icons.Play
import dev.sasikanth.rss.reader.resources.icons.Refresh
import dev.sasikanth.rss.reader.resources.icons.Sort
import dev.sasikanth.rss.reader.resources.icons.SyncError
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.ui.verticalAlphaEdgeFade
import dev.sasikanth.rss.reader.utils.restrictContentWidth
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
import twine.shared.generated.resources.feedHealthErrorSync
import twine.shared.generated.resources.feedHealthFilterAll
import twine.shared.generated.resources.feedHealthFilterHealthy
import twine.shared.generated.resources.feedHealthFilterInactive
import twine.shared.generated.resources.feedHealthFilterIssues
import twine.shared.generated.resources.feedHealthFilterNeverUpdated
import twine.shared.generated.resources.feedHealthFilterPaused
import twine.shared.generated.resources.feedHealthInactiveNote
import twine.shared.generated.resources.feedHealthLastAttempt
import twine.shared.generated.resources.feedHealthLastPost
import twine.shared.generated.resources.feedHealthLastUpdated
import twine.shared.generated.resources.feedHealthNeverSucceeded
import twine.shared.generated.resources.feedHealthNeverUpdatedNote
import twine.shared.generated.resources.feedHealthNotUpdatedYet
import twine.shared.generated.resources.feedHealthPause
import twine.shared.generated.resources.feedHealthRemovedSnackbar
import twine.shared.generated.resources.feedHealthResume
import twine.shared.generated.resources.feedHealthRetry
import twine.shared.generated.resources.feedHealthRetryAll
import twine.shared.generated.resources.feedHealthRetrying
import twine.shared.generated.resources.feedHealthServerManagedNotice
import twine.shared.generated.resources.feedHealthSortBy
import twine.shared.generated.resources.feedHealthSortMostActive
import twine.shared.generated.resources.feedHealthSortStatus
import twine.shared.generated.resources.feedHealthStatusFailures
import twine.shared.generated.resources.feedHealthStatusHealthy
import twine.shared.generated.resources.feedHealthStatusInactive
import twine.shared.generated.resources.feedHealthStatusNeverUpdated
import twine.shared.generated.resources.feedHealthStatusPaused
import twine.shared.generated.resources.feedHealthStatusSyncError
import twine.shared.generated.resources.feedHealthSummaryAllHealthy
import twine.shared.generated.resources.feedHealthSummaryIssues
import twine.shared.generated.resources.feedHealthSummarySubtitle
import twine.shared.generated.resources.feedHealthTitle
import twine.shared.generated.resources.feedHealthUndo
import twine.shared.generated.resources.feedOptionRemove

private const val UNDO_SNACKBAR_DURATION_MS = 5_000L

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
    val bottomAlphaProvider = remember(listState) { { if (listState.canScrollForward) 1f else 0f } }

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
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        if (state.items.isNotEmpty()) {
          item(key = "SummaryCard", contentType = "SummaryCard") {
            FeedHealthSummaryCard(
              state = state,
              onRetryAllClick = { onEvent(FeedHealthEvent.RetryAllIssues) },
              modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            )
          }

          if (state.isServerManagedWithoutHealth) {
            item(key = "ServerManagedNotice", contentType = "Notice") {
              ServerManagedNoticeCard(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)
              )
            }
          }

          item(key = "FilterChips", contentType = "FilterChips") {
            FeedHealthFilterRow(
              state = state,
              onSelectFilter = { onEvent(FeedHealthEvent.SelectFilter(it)) },
            )
          }
        }

        val filteredItems = state.filteredItems
        if (state.isLoaded && filteredItems.isEmpty()) {
          item(key = "EmptyState", contentType = "EmptyState") {
            FeedHealthEmptyState(
              filter = state.selectedFilter,
              hasAnyFeeds = state.items.isNotEmpty(),
              modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
            )
          }
        } else {
          items(items = filteredItems, key = { it.id }, contentType = { "FeedHealthItem" }) { item
            ->
            FeedHealthCard(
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
                onEvent(FeedHealthEvent.RequestRemoveFeed(feedId = item.id, feedName = item.name))
              },
              modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).animateItem(),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun FeedHealthSummaryCard(
  state: FeedHealthState,
  onRetryAllClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val hasIssues = state.issuesCount > 0
  val iconTint = if (hasIssues) colorScheme.error else colorScheme.primary
  val iconBackground =
    if (hasIssues) {
      colorScheme.error.copy(alpha = 0.14f)
    } else {
      colorScheme.primaryContainer
    }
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
  val subtitle =
    stringResource(
      Res.string.feedHealthSummarySubtitle,
      state.healthyCount,
      state.inactiveCount,
      state.pausedCount,
    )

  val cardShape = SmoothRoundedCornerShape(24.dp)

  Column(
    modifier =
      modifier
        .clip(cardShape)
        .background(colorScheme.surfaceContainerLow)
        .border(1.dp, colorScheme.outlineVariant, cardShape)
        .padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Box(
        modifier = Modifier.size(44.dp).clip(CircleShape).background(iconBackground),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          modifier = Modifier.requiredSize(22.dp),
          imageVector = if (hasIssues) TwineIcons.SyncError else TwineIcons.CheckCircle,
          contentDescription = null,
          tint = iconTint,
        )
      }

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          color = colorScheme.onSurface,
        )

        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
        )
      }
    }

    if (state.canRetryFeeds && hasIssues) {
      TranslucentButton(
        modifier = Modifier.fillMaxWidth(),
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
private fun ServerManagedNoticeCard(modifier: Modifier = Modifier) {
  val colorScheme = AppTheme.colorScheme
  Text(
    modifier =
      modifier
        .clip(MaterialTheme.shapes.large)
        .background(colorScheme.surfaceContainerLow)
        .padding(horizontal = 16.dp, vertical = 12.dp),
    text = stringResource(Res.string.feedHealthServerManagedNotice),
    style = MaterialTheme.typography.bodySmall,
    color = colorScheme.onSurfaceVariant,
  )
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

  LazyRow(
    modifier = modifier.fillMaxWidth(),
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

private sealed interface FeedHealthStatusDetail {
  data class Issues(val diagnosis: String, val detail: String?) : FeedHealthStatusDetail

  data object Inactive : FeedHealthStatusDetail

  data object NeverUpdated : FeedHealthStatusDetail

  data object None : FeedHealthStatusDetail
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedHealthCard(
  item: FeedHealthItem,
  isRetrying: Boolean,
  canRetry: Boolean,
  canPause: Boolean,
  onClick: () -> Unit,
  onRetryClick: () -> Unit,
  onTogglePauseClick: () -> Unit,
  onRemoveClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  var isDetailExpanded by remember(item.id) { mutableStateOf(false) }
  val showActions = item.status != FeedHealthStatus.Healthy
  val showTimestamps =
    item.status != FeedHealthStatus.NeverUpdated || item.lastFetchAttemptAt != null
  val bottomPadding by
    animateDpAsState(
      targetValue = if (showActions) 6.dp else 16.dp,
      animationSpec = floatingSpatialSpring(Dp.VisibilityThreshold),
      label = "CardBottomPadding",
    )
  val statusDetail =
    when (item.status) {
      FeedHealthStatus.Issues -> {
        val diagnosis =
          if (item.syncError != null) {
            stringResource(Res.string.feedHealthErrorSync)
          } else {
            item.lastFetchErrorType.toDisplayMessage()
          }
        FeedHealthStatusDetail.Issues(
          diagnosis = diagnosis,
          detail = item.syncError ?: item.lastFetchErrorMessage,
        )
      }
      FeedHealthStatus.Inactive -> FeedHealthStatusDetail.Inactive
      FeedHealthStatus.NeverUpdated -> FeedHealthStatusDetail.NeverUpdated
      FeedHealthStatus.Paused,
      FeedHealthStatus.Healthy -> FeedHealthStatusDetail.None
    }

  val cardShape = MaterialTheme.shapes.largeIncreased

  Column(
    modifier =
      modifier
        .clip(cardShape)
        .background(colorScheme.surfaceContainerLow)
        .border(1.dp, colorScheme.outlineVariant, cardShape)
        .clickable(onClick = onClick)
        .padding(top = 16.dp, bottom = bottomPadding)
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      FeedIcon(
        icon = item.icon,
        homepageLink = item.homepageLink,
        showFeedFavIcon = item.showFeedFavIcon,
        contentDescription = null,
        modifier = Modifier.requiredSize(32.dp),
        contentScale = ContentScale.Crop,
      )

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = item.name,
          style = MaterialTheme.typography.titleSmall,
          color = colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        Text(
          text = item.link,
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.MiddleEllipsis,
        )
      }

      FeedHealthStatusBadge(item = item)
    }

    AnimatedContent(
      targetState = statusDetail,
      transitionSpec = {
        fadeIn(animationSpec = FloatingEnterEffectSpec)
          .togetherWith(fadeOut(animationSpec = FloatingExitEffectSpec))
          .using(
            SizeTransform(clip = true) { _, _ ->
              floatingSpatialSpring(IntSize.VisibilityThreshold)
            }
          )
      },
      label = "FeedHealthStatusDetail",
    ) { detailState ->
      when (detailState) {
        is FeedHealthStatusDetail.Issues -> {
          Column(
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(top = 10.dp)
                .clip(MaterialTheme.shapes.medium)
                .background(colorScheme.surfaceContainerHigh)
                .then(
                  if (!detailState.detail.isNullOrBlank()) {
                    Modifier.clickable { isDetailExpanded = !isDetailExpanded }
                  } else {
                    Modifier
                  }
                )
                .animateContentSize(
                  animationSpec = floatingSpatialSpring(IntSize.VisibilityThreshold)
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = detailState.diagnosis,
              style = MaterialTheme.typography.labelMedium,
              color = colorScheme.error,
            )

            if (!detailState.detail.isNullOrBlank()) {
              Text(
                text = detailState.detail,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = if (isDetailExpanded) Int.MAX_VALUE else 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
        FeedHealthStatusDetail.Inactive -> {
          Text(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp),
            text = stringResource(Res.string.feedHealthInactiveNote),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
          )
        }
        FeedHealthStatusDetail.NeverUpdated -> {
          Text(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 10.dp),
            text = stringResource(Res.string.feedHealthNeverUpdatedNote),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
          )
        }
        FeedHealthStatusDetail.None -> Spacer(Modifier.fillMaxWidth().height(0.dp))
      }
    }

    AnimatedVisibility(
      visible = showTimestamps,
      enter =
        fadeIn(animationSpec = FloatingEnterEffectSpec) +
          expandVertically(animationSpec = floatingSpatialSpring(IntSize.VisibilityThreshold)),
      exit =
        fadeOut(animationSpec = FloatingExitEffectSpec) +
          shrinkVertically(animationSpec = floatingSpatialSpring(IntSize.VisibilityThreshold)),
    ) {
      FeedHealthTimestamps(
        item = item,
        modifier = Modifier.padding(horizontal = 16.dp).padding(top = 10.dp),
      )
    }

    AnimatedVisibility(
      visible = showActions,
      enter =
        fadeIn(animationSpec = FloatingEnterEffectSpec) +
          expandVertically(animationSpec = floatingSpatialSpring(IntSize.VisibilityThreshold)),
      exit =
        fadeOut(animationSpec = FloatingExitEffectSpec) +
          shrinkVertically(animationSpec = floatingSpatialSpring(IntSize.VisibilityThreshold)),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        HorizontalDivider(
          modifier = Modifier.padding(horizontal = 16.dp),
          color = colorScheme.outlineVariant,
        )

        FlowRow(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          if (canPause) {
            FeedHealthActionButton(
              modifier = Modifier.padding(end = 4.dp),
              label =
                if (item.isPaused) {
                  stringResource(Res.string.feedHealthResume)
                } else {
                  stringResource(Res.string.feedHealthPause)
                },
              icon = if (item.isPaused) TwineIcons.Play else TwineIcons.Pause,
              contentColor = colorScheme.onSurface,
              onClick = onTogglePauseClick,
            )
          }

          val showRetry =
            canRetry &&
              (item.status == FeedHealthStatus.Issues ||
                item.status == FeedHealthStatus.NeverUpdated)
          AnimatedVisibility(
            visible = showRetry,
            enter =
              fadeIn(animationSpec = FloatingEnterEffectSpec) +
                expandHorizontally(
                  animationSpec = floatingQuickSpring(IntSize.VisibilityThreshold),
                  expandFrom = Alignment.Start,
                ),
            exit =
              fadeOut(animationSpec = FloatingExitEffectSpec) +
                shrinkHorizontally(
                  animationSpec = floatingQuickSpring(IntSize.VisibilityThreshold),
                  shrinkTowards = Alignment.Start,
                ),
          ) {
            FeedHealthActionButton(
              modifier = Modifier.padding(end = 4.dp),
              label =
                if (isRetrying) {
                  stringResource(Res.string.feedHealthRetrying)
                } else {
                  stringResource(Res.string.feedHealthRetry)
                },
              icon = TwineIcons.Refresh,
              loading = isRetrying,
              contentColor = colorScheme.primary,
              onClick = onRetryClick,
            )
          }

          FeedHealthActionButton(
            label = stringResource(Res.string.feedOptionRemove),
            icon = TwineIcons.DeleteOutline,
            contentColor = colorScheme.error,
            onClick = onRemoveClick,
          )
        }
      }
    }
  }
}

@Composable
private fun FeedHealthStatusBadge(item: FeedHealthItem, modifier: Modifier = Modifier) {
  val colorScheme = AppTheme.colorScheme
  val (label, targetContainerColor, targetContentColor) =
    when (item.status) {
      FeedHealthStatus.Issues -> {
        val text =
          if (item.syncError != null && item.consecutiveFetchErrors <= 0) {
            stringResource(Res.string.feedHealthStatusSyncError)
          } else {
            val count = item.consecutiveFetchErrors.coerceAtLeast(1).toInt()
            pluralStringResource(Res.plurals.feedHealthStatusFailures, count, count)
          }
        Triple(text, colorScheme.error.copy(alpha = 0.14f), colorScheme.error)
      }
      FeedHealthStatus.Inactive ->
        Triple(
          stringResource(Res.string.feedHealthStatusInactive),
          colorScheme.surfaceContainerHigh,
          colorScheme.onSurfaceVariant,
        )
      FeedHealthStatus.NeverUpdated ->
        Triple(
          stringResource(Res.string.feedHealthStatusNeverUpdated),
          colorScheme.surfaceContainerHigh,
          colorScheme.onSurfaceVariant,
        )
      FeedHealthStatus.Paused ->
        Triple(
          stringResource(Res.string.feedHealthStatusPaused),
          colorScheme.surfaceContainerHigh,
          colorScheme.onSurfaceVariant,
        )
      FeedHealthStatus.Healthy ->
        Triple(
          stringResource(Res.string.feedHealthStatusHealthy),
          colorScheme.primaryContainer,
          colorScheme.onPrimaryContainer,
        )
    }

  val colorSpec = remember { tween<Color>(durationMillis = 180, easing = FastOutSlowInEasing) }
  val containerColor by
    animateColorAsState(
      targetValue = targetContainerColor,
      animationSpec = colorSpec,
      label = "StatusBadgeContainerColor",
    )
  val contentColor by
    animateColorAsState(
      targetValue = targetContentColor,
      animationSpec = colorSpec,
      label = "StatusBadgeContentColor",
    )

  Box(
    modifier =
      modifier
        .clip(RoundedCornerShape(50))
        .background(containerColor)
        .padding(horizontal = 10.dp, vertical = 4.dp),
    contentAlignment = Alignment.Center,
  ) {
    AnimatedContent(
      targetState = label,
      transitionSpec = {
        fadeIn(
            animationSpec =
              tween(durationMillis = 150, delayMillis = 50, easing = FastOutSlowInEasing)
          )
          .togetherWith(
            fadeOut(animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing))
          )
          .using(
            SizeTransform(clip = false) { _, _ -> floatingQuickSpring(IntSize.VisibilityThreshold) }
          )
      },
      contentAlignment = Alignment.Center,
      label = "StatusBadgeLabel",
    ) { targetLabel ->
      Text(
        text = targetLabel,
        style = MaterialTheme.typography.labelSmall,
        color = contentColor,
        maxLines = 1,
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

    DropdownMenu(
      expanded = showSortDropdown,
      onDismissRequest = { showSortDropdown = false },
      offset = DpOffset(x = 0.dp, y = 8.dp),
    ) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedHealthTimestamps(item: FeedHealthItem, modifier: Modifier = Modifier) {
  val colorScheme = AppTheme.colorScheme
  val primaryTimestamp =
    when {
      item.lastSuccessfulFetchAt != null ->
        stringResource(
          Res.string.feedHealthLastUpdated,
          item.lastSuccessfulFetchAt!!.formatHealthTime(),
        )
      item.lastFetchAttemptAt != null ->
        stringResource(
          Res.string.feedHealthLastAttempt,
          item.lastFetchAttemptAt!!.formatHealthTime(),
        )
      else -> stringResource(Res.string.feedHealthNotUpdatedYet)
    }
  val secondaryPart =
    when {
      item.lastPostDate != null ->
        stringResource(Res.string.feedHealthLastPost, item.lastPostDate!!.formatHealthTime())
      item.lastSuccessfulFetchAt == null && item.lastFetchAttemptAt != null ->
        stringResource(Res.string.feedHealthNeverSucceeded)
      else -> null
    }

  val timestampText =
    if (secondaryPart != null) {
      "$primaryTimestamp · $secondaryPart"
    } else {
      primaryTimestamp
    }
  val postingRateLabel = item.postingRate?.toDisplayLabel()

  FlowRow(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalArrangement = Arrangement.spacedBy(4.dp),
    itemVerticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      modifier =
        if (postingRateLabel != null) {
          Modifier.padding(end = 12.dp)
        } else {
          Modifier
        },
      text = timestampText,
      style = MaterialTheme.typography.bodySmall,
      color = colorScheme.onSurfaceVariant,
    )

    if (postingRateLabel != null) {
      Text(
        text = postingRateLabel,
        style = MaterialTheme.typography.labelMedium,
        color = colorScheme.onSurface,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun FeedHealthActionButton(
  label: String,
  icon: ImageVector,
  contentColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  loading: Boolean = false,
) {
  TextButton(
    modifier = modifier,
    enabled = !loading,
    onClick = onClick,
    shape = RoundedCornerShape(50),
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    colors =
      ButtonDefaults.textButtonColors(
        contentColor = contentColor,
        disabledContentColor = contentColor.copy(alpha = 0.6f),
      ),
  ) {
    AnimatedContent(
      targetState = loading to icon,
      transitionSpec = {
        (fadeIn(
            animationSpec =
              tween(durationMillis = 150, delayMillis = 50, easing = FastOutSlowInEasing)
          ) + scaleIn(initialScale = 0.85f, animationSpec = floatingQuickSpring()))
          .togetherWith(
            fadeOut(animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing)) +
              scaleOut(targetScale = 0.85f, animationSpec = floatingQuickSpring())
          )
      },
      contentAlignment = Alignment.Center,
      label = "ActionButtonIcon",
    ) { (isLoading, targetIcon) ->
      if (isLoading) {
        CircularProgressIndicator(
          modifier = Modifier.requiredSize(16.dp),
          strokeWidth = 2.dp,
          color = contentColor,
        )
      } else {
        Icon(
          modifier = Modifier.requiredSize(16.dp),
          imageVector = targetIcon,
          contentDescription = null,
        )
      }
    }

    Spacer(Modifier.requiredWidth(6.dp))

    AnimatedContent(
      targetState = label,
      transitionSpec = {
        (fadeIn(
            animationSpec =
              tween(durationMillis = 150, delayMillis = 50, easing = FastOutSlowInEasing)
          ) +
            slideInVertically(animationSpec = floatingQuickSpring(IntOffset.VisibilityThreshold)) {
              -it / 2
            })
          .togetherWith(
            fadeOut(animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing)) +
              slideOutVertically(
                animationSpec = floatingQuickSpring(IntOffset.VisibilityThreshold)
              ) {
                it / 2
              }
          )
          .using(
            SizeTransform(clip = false) { _, _ -> floatingQuickSpring(IntSize.VisibilityThreshold) }
          )
      },
      contentAlignment = Alignment.CenterStart,
      label = "ActionButtonLabel",
    ) { targetLabel ->
      Text(text = targetLabel, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
  }
}

@Composable
private fun FeedHealthEmptyState(
  filter: FeedHealthFilter,
  hasAnyFeeds: Boolean,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val message =
    if (!hasAnyFeeds) {
      stringResource(Res.string.feedHealthEmptyAll)
    } else {
      when (filter) {
        FeedHealthFilter.All -> stringResource(Res.string.feedHealthEmptyAll)
        FeedHealthFilter.Issues -> stringResource(Res.string.feedHealthEmptyIssues)
        FeedHealthFilter.Inactive -> stringResource(Res.string.feedHealthEmptyInactive)
        FeedHealthFilter.NeverUpdated -> stringResource(Res.string.feedHealthEmptyNeverUpdated)
        FeedHealthFilter.Paused -> stringResource(Res.string.feedHealthEmptyPaused)
        FeedHealthFilter.Healthy -> stringResource(Res.string.feedHealthEmptyHealthy)
      }
    }

  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Icon(
      modifier = Modifier.requiredSize(36.dp),
      imageVector = TwineIcons.CheckCircle,
      contentDescription = null,
      tint = colorScheme.onSurfaceVariant,
    )

    Spacer(Modifier.height(4.dp))

    Text(
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      color = colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
  }
}
