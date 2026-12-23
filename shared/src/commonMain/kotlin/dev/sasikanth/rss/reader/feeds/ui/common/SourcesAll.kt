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

package dev.sasikanth.rss.reader.feeds.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.DropdownMenuDivider
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.data.repository.FeedsOrderBy
import dev.sasikanth.rss.reader.feeds.ui.FeedGroupItem
import dev.sasikanth.rss.reader.feeds.ui.FeedListItem
import dev.sasikanth.rss.reader.resources.icons.Add
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.Edit
import dev.sasikanth.rss.reader.resources.icons.MarkAllAsRead
import dev.sasikanth.rss.reader.resources.icons.MonitorHeart
import dev.sasikanth.rss.reader.resources.icons.NewGroup
import dev.sasikanth.rss.reader.resources.icons.RemoveFeed
import dev.sasikanth.rss.reader.resources.icons.Tune
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.UnGroup
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.utils.bottomPaddingOfSourceItem
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.actionAddTo
import twine.shared.generated.resources.actionMoveTo
import twine.shared.generated.resources.actionRename
import twine.shared.generated.resources.actionSelect
import twine.shared.generated.resources.actionUngroup
import twine.shared.generated.resources.allFeeds
import twine.shared.generated.resources.buttonAddFeed
import twine.shared.generated.resources.edit
import twine.shared.generated.resources.feedHealthTitle
import twine.shared.generated.resources.feedOptionRemove
import twine.shared.generated.resources.feedsFilterHideGrouped
import twine.shared.generated.resources.feedsFilterSectionTitle
import twine.shared.generated.resources.feedsFilterUnreadOnly
import twine.shared.generated.resources.feedsNoUnread
import twine.shared.generated.resources.feedsSortAlphabetical
import twine.shared.generated.resources.feedsSortLatest
import twine.shared.generated.resources.feedsSortOldest
import twine.shared.generated.resources.feedsSortSectionTitle
import twine.shared.generated.resources.markAllAsRead
import twine.shared.generated.resources.sort
import twine.shared.generated.resources.sourcesCount

private val SourceItemPlacementSpec = floatingSpatialSpring(IntOffset.VisibilityThreshold)
private val GroupExpansionSpring =
  spring(dampingRatio = 0.92f, stiffness = 320f, visibilityThreshold = 0.001f)

@Stable
internal class GroupExpansionMotionState(initialExpandedIds: Set<String>) {
  private val initialExpanded = initialExpandedIds.toMutableSet()
  private val progressByGroup = mutableStateMapOf<String, Animatable<Float, AnimationVector1D>>()
  private val cachedFeedsByGroup = mutableStateMapOf<String, List<Feed>>()
  private val jobsByGroup = mutableMapOf<String, Job>()

  var isAnimating by mutableStateOf(false)
    private set

  fun beginTransition() {
    isAnimating = true
  }

  private fun updateAnimatingState() {
    isAnimating = jobsByGroup.isNotEmpty()
  }

  fun feedsForGroup(groupId: String, isExpanded: Boolean, liveFeeds: List<Feed>?): List<Feed> {
    if (isExpanded) {
      return liveFeeds ?: cachedFeedsByGroup[groupId].orEmpty()
    }
    return if (groupId in progressByGroup) {
      cachedFeedsByGroup[groupId].orEmpty()
    } else {
      emptyList()
    }
  }

  fun progressOf(groupId: String, isExpanded: Boolean): Float {
    progressByGroup[groupId]?.let {
      return it.value
    }
    return if (isExpanded && groupId in initialExpanded) 1f else 0f
  }

  private fun launchGroupAnimation(
    scope: CoroutineScope,
    groupId: String,
    block: suspend () -> Unit,
  ) {
    jobsByGroup.remove(groupId)?.cancel()
    var job: Job? = null
    job =
      scope.launch {
        try {
          block()
        } finally {
          if (jobsByGroup[groupId] === job) {
            jobsByGroup.remove(groupId)
            updateAnimatingState()
          }
        }
      }
    jobsByGroup[groupId] = job
  }

  fun sync(
    scope: CoroutineScope,
    feedGroups: List<FeedGroup>,
    expandedGroupIds: Set<String>,
    expandedGroupFeeds: Map<String, List<Feed>>,
  ) {
    val activeGroupIds = feedGroups.mapTo(mutableSetOf()) { it.id }
    val activeExpandableIds =
      feedGroups.filter { it.feedIds.isNotEmpty() }.mapTo(mutableSetOf()) { it.id }

    val staleIds = (progressByGroup.keys + cachedFeedsByGroup.keys) - activeGroupIds
    staleIds.forEach { groupId ->
      jobsByGroup.remove(groupId)?.cancel()
      progressByGroup.remove(groupId)
      cachedFeedsByGroup.remove(groupId)
      initialExpanded.remove(groupId)
    }

    expandedGroupIds.forEach { groupId ->
      if (groupId !in activeExpandableIds) return@forEach
      val liveFeeds = expandedGroupFeeds[groupId] ?: return@forEach
      cachedFeedsByGroup[groupId] = liveFeeds

      val existing = progressByGroup[groupId]
      if (existing == null) {
        val startValue = if (groupId in initialExpanded) 1f else 0f
        val animatable = Animatable(startValue)
        progressByGroup[groupId] = animatable
        if (startValue < 1f) {
          launchGroupAnimation(scope, groupId) {
            animatable.animateTo(1f, animationSpec = GroupExpansionSpring)
          }
        }
      } else if (existing.targetValue != 1f) {
        launchGroupAnimation(scope, groupId) {
          existing.animateTo(1f, animationSpec = GroupExpansionSpring)
        }
      }
    }

    val collapsingIds =
      (progressByGroup.keys + initialExpanded).filter { groupId ->
        groupId !in expandedGroupIds || groupId !in activeExpandableIds
      }
    collapsingIds.forEach { groupId ->
      initialExpanded.remove(groupId)
      val animatable = progressByGroup[groupId] ?: return@forEach
      if (animatable.targetValue != 0f) {
        launchGroupAnimation(scope, groupId) {
          animatable.animateTo(0f, animationSpec = GroupExpansionSpring)
          if (animatable.value == 0f) {
            progressByGroup.remove(groupId)
            cachedFeedsByGroup.remove(groupId)
          }
        }
      } else if (!animatable.isRunning && animatable.value == 0f) {
        progressByGroup.remove(groupId)
        cachedFeedsByGroup.remove(groupId)
      }
    }

    val hasPendingExpand =
      expandedGroupIds.any { groupId ->
        groupId in activeExpandableIds && groupId !in progressByGroup
      }
    isAnimating = jobsByGroup.isNotEmpty() || hasPendingExpand
  }
}

@Composable
internal fun rememberGroupExpansionMotionState(
  feedGroups: List<FeedGroup>,
  expandedGroupIds: Set<String>,
  expandedGroupFeeds: Map<String, List<Feed>>,
): GroupExpansionMotionState {
  val state = remember { GroupExpansionMotionState(expandedGroupIds) }
  val animationScope = rememberCoroutineScope()

  LaunchedEffect(feedGroups, expandedGroupIds, expandedGroupFeeds) {
    state.sync(
      scope = animationScope,
      feedGroups = feedGroups,
      expandedGroupIds = expandedGroupIds,
      expandedGroupFeeds = expandedGroupFeeds,
    )
  }

  return state
}

private fun Modifier.groupChildReveal(progressProvider: () -> Float): Modifier =
  this.graphicsLayer {
      val progress = progressProvider().coerceIn(0f, 1f)
      clip = progress < 0.999f
      alpha = progress
    }
    .layout { measurable, constraints ->
      val placeable = measurable.measure(constraints)
      val progress = progressProvider().coerceIn(0f, 1f)
      val height = (placeable.height * progress).roundToInt()
      layout(placeable.width, height) { placeable.placeRelative(0, height - placeable.height) }
    }

internal fun LazyListScope.allSources(
  feedGroups: List<FeedGroup>,
  expandedGroupIds: Set<String>,
  expandedGroupFeeds: Map<String, List<Feed>>,
  groupExpansionMotionState: GroupExpansionMotionState,
  feeds: LazyPagingItems<Feed>,
  hideFeedsWithoutUnreadPosts: Boolean,
  selectedSourceIds: Set<String>,
  activeSource: Source?,
  canShowUnreadPostsCount: Boolean,
  isInMultiSelectMode: Boolean,
  haptic: HapticFeedback? = null,
  onSourceClick: (Source) -> Unit,
  onToggleGroupExpanded: (String) -> Unit,
  onToggleSourceSelection: (Source, String?) -> Unit,
  onPinClick: (Source) -> Unit,
  onFeedEditClick: (Feed) -> Unit,
  onRenameGroupClick: (FeedGroup) -> Unit,
  onAddToGroupClick: (Source) -> Unit,
  onMoveToGroupClick: (Feed, String) -> Unit,
  onUngroupFeedClick: (feedId: String, groupId: String) -> Unit,
  onRemoveSourceClick: (Source) -> Unit,
  onMarkAsReadClick: (Source) -> Unit,
) {
  feedGroups.forEachIndexed { groupIndex, group ->
    val canExpand = group.feedIds.isNotEmpty()
    val isExpanded = canExpand && group.id in expandedGroupIds

    item(key = "Group:${group.id}", contentType = "FeedGroupItem") {
      val itemPlacementSpec =
        if (groupExpansionMotionState.isAnimating) null else SourceItemPlacementSpec
      val targetBottomPadding =
        if (isExpanded) {
          2.dp
        } else {
          bottomPaddingOfSourceItem(groupIndex, feedGroups.size)
        }
      val bottomPadding by
        animateDpAsState(
          targetValue = targetBottomPadding,
          animationSpec = floatingSpatialSpring(Dp.VisibilityThreshold),
        )

      FeedGroupItem(
        feedGroup = group,
        canShowUnreadPostsCount = canShowUnreadPostsCount,
        isInMultiSelectMode = isInMultiSelectMode,
        selected =
          if (isInMultiSelectMode) {
            selectedSourceIds.contains(group.id)
          } else {
            activeSource?.id == group.id
          },
        onFeedGroupSelected = { onToggleSourceSelection(it, null) },
        onFeedGroupClick = onSourceClick,
        onPinClick = onPinClick,
        isExpanded = isExpanded,
        canExpand = canExpand,
        onToggleExpand = {
          groupExpansionMotionState.beginTransition()
          onToggleGroupExpanded(group.id)
        },
        haptic = haptic ?: LocalHapticFeedback.current,
        modifier =
          Modifier.padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = bottomPadding)
            .animateItem(
              fadeInSpec = FloatingEnterEffectSpec,
              placementSpec = itemPlacementSpec,
              fadeOutSpec = FloatingExitEffectSpec,
            ),
        dropdownMenuContent = { onDismiss ->
          DropdownMenuItem(
            text = stringResource(Res.string.markAllAsRead),
            leadingIcon = TwineIcons.MarkAllAsRead,
            enabled = group.numberOfUnreadPosts > 0,
            onClick = {
              onMarkAsReadClick(group)
              onDismiss()
            },
          )

          DropdownMenuItem(
            text = stringResource(Res.string.actionRename),
            leadingIcon = TwineIcons.Edit,
            onClick = {
              onRenameGroupClick(group)
              onDismiss()
            },
          )

          DropdownMenuItem(
            text = stringResource(Res.string.actionSelect),
            leadingIcon = TwineIcons.Check,
            onClick = {
              onToggleSourceSelection(group, null)
              onDismiss()
            },
          )

          DropdownMenuDivider()

          DropdownMenuItem(
            text = stringResource(Res.string.feedOptionRemove),
            leadingIcon = TwineIcons.RemoveFeed,
            onClick = {
              onRemoveSourceClick(group)
              onDismiss()
            },
          )
        },
      )
    }

    val groupFeeds =
      groupExpansionMotionState.feedsForGroup(
        groupId = group.id,
        isExpanded = isExpanded,
        liveFeeds = expandedGroupFeeds[group.id],
      )
    if (groupFeeds.isNotEmpty()) {
      items(
        items = groupFeeds,
        key = { feed -> "GroupFeed:${group.id}:${feed.id}" },
        contentType = { "FeedListItem" },
      ) { feed ->
        val itemPlacementSpec =
          if (groupExpansionMotionState.isAnimating) null else SourceItemPlacementSpec
        FeedListItem(
          feed = feed,
          canShowUnreadPostsCount = canShowUnreadPostsCount,
          isInMultiSelectMode = isInMultiSelectMode,
          isFeedSelected =
            if (isInMultiSelectMode) {
              selectedSourceIds.contains(feed.id)
            } else {
              activeSource?.id == feed.id
            },
          onFeedClick = onSourceClick,
          onFeedSelected = { onToggleSourceSelection(it, group.id) },
          onPinClick = onPinClick,
          onSyncErrorClick = onFeedEditClick,
          haptic = haptic ?: LocalHapticFeedback.current,
          modifier =
            Modifier.groupChildReveal {
                groupExpansionMotionState.progressOf(groupId = group.id, isExpanded = isExpanded)
              }
              .padding(start = 36.dp, top = 2.dp, end = 8.dp, bottom = 2.dp)
              .animateItem(
                fadeInSpec = null,
                placementSpec = itemPlacementSpec,
                fadeOutSpec = FloatingExitEffectSpec,
              ),
          dropdownMenuContent = { onDismiss ->
            FeedDropdownMenuItems(
              feed = feed,
              onMarkAsReadClick = onMarkAsReadClick,
              onAddToGroupClick = null,
              onMoveToGroupClick = { onMoveToGroupClick(feed, group.id) },
              onUngroupClick = { onUngroupFeedClick(feed.id, group.id) },
              onFeedEditClick = onFeedEditClick,
              onToggleSourceSelection = { onToggleSourceSelection(it, group.id) },
              onRemoveSourceClick = onRemoveSourceClick,
              onDismiss = onDismiss,
            )
          },
        )
      }
    }
  }

  if (feedGroups.isNotEmpty() && feeds.itemCount > 0) {
    item(key = "SourcesSeparator", contentType = "Separator") {
      val itemPlacementSpec =
        if (groupExpansionMotionState.isAnimating) null else SourceItemPlacementSpec
      Spacer(
        Modifier.requiredHeight(8.dp)
          .animateItem(
            fadeInSpec = FloatingEnterEffectSpec,
            placementSpec = itemPlacementSpec,
            fadeOutSpec = FloatingExitEffectSpec,
          )
      )
    }
  }

  if (feeds.itemCount > 0) {
    items(
      count = feeds.itemCount,
      key = feeds.itemKey { "Feed:${it.id}" },
      contentType = { "FeedListItem" },
    ) { index ->
      val feed = feeds[index]
      if (feed != null) {
        val itemPlacementSpec =
          if (groupExpansionMotionState.isAnimating) null else SourceItemPlacementSpec
        val bottomPadding = bottomPaddingOfSourceItem(index, feeds.itemCount)

        FeedListItem(
          feed = feed,
          canShowUnreadPostsCount = canShowUnreadPostsCount,
          isInMultiSelectMode = isInMultiSelectMode,
          isFeedSelected =
            if (isInMultiSelectMode) {
              selectedSourceIds.contains(feed.id)
            } else {
              activeSource?.id == feed.id
            },
          onFeedClick = onSourceClick,
          onFeedSelected = { onToggleSourceSelection(it, null) },
          onPinClick = onPinClick,
          onSyncErrorClick = onFeedEditClick,
          haptic = haptic ?: LocalHapticFeedback.current,
          modifier =
            Modifier.padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = bottomPadding)
              .animateItem(
                fadeInSpec = FloatingEnterEffectSpec,
                placementSpec = itemPlacementSpec,
                fadeOutSpec = FloatingExitEffectSpec,
              ),
          dropdownMenuContent = { onDismiss ->
            FeedDropdownMenuItems(
              feed = feed,
              onMarkAsReadClick = onMarkAsReadClick,
              onAddToGroupClick = onAddToGroupClick,
              onMoveToGroupClick = null,
              onUngroupClick = null,
              onFeedEditClick = onFeedEditClick,
              onToggleSourceSelection = { onToggleSourceSelection(it, null) },
              onRemoveSourceClick = onRemoveSourceClick,
              onDismiss = onDismiss,
            )
          },
        )
      }
    }
  }

  if (
    feedGroups.isEmpty() &&
      feeds.itemCount == 0 &&
      hideFeedsWithoutUnreadPosts &&
      feeds.loadState.refresh is LoadState.NotLoading
  ) {
    item(key = "NoUnreadFeeds", contentType = "NoUnreadFeeds") { NoUnreadFeeds() }
  }
}

@Composable
private fun ColumnScope.FeedDropdownMenuItems(
  feed: Feed,
  onMarkAsReadClick: (Source) -> Unit,
  onAddToGroupClick: ((Source) -> Unit)?,
  onMoveToGroupClick: (() -> Unit)?,
  onUngroupClick: (() -> Unit)?,
  onFeedEditClick: (Feed) -> Unit,
  onToggleSourceSelection: (Source) -> Unit,
  onRemoveSourceClick: (Source) -> Unit,
  onDismiss: () -> Unit,
) {
  DropdownMenuItem(
    text = stringResource(Res.string.markAllAsRead),
    leadingIcon = TwineIcons.MarkAllAsRead,
    enabled = feed.numberOfUnreadPosts > 0,
    onClick = {
      onMarkAsReadClick(feed)
      onDismiss()
    },
  )

  if (onMoveToGroupClick != null) {
    DropdownMenuItem(
      text = stringResource(Res.string.actionMoveTo),
      leadingIcon = TwineIcons.NewGroup,
      onClick = {
        onMoveToGroupClick()
        onDismiss()
      },
    )
  } else if (onAddToGroupClick != null) {
    DropdownMenuItem(
      text = stringResource(Res.string.actionAddTo),
      leadingIcon = TwineIcons.NewGroup,
      onClick = {
        onAddToGroupClick(feed)
        onDismiss()
      },
    )
  }

  if (onUngroupClick != null) {
    DropdownMenuItem(
      text = stringResource(Res.string.actionUngroup),
      leadingIcon = TwineIcons.UnGroup,
      onClick = {
        onUngroupClick()
        onDismiss()
      },
    )
  }

  DropdownMenuItem(
    text = stringResource(Res.string.edit),
    leadingIcon = TwineIcons.Edit,
    onClick = {
      onFeedEditClick(feed)
      onDismiss()
    },
  )

  DropdownMenuItem(
    text = stringResource(Res.string.actionSelect),
    leadingIcon = TwineIcons.Check,
    onClick = {
      onToggleSourceSelection(feed)
      onDismiss()
    },
  )

  DropdownMenuDivider()

  DropdownMenuItem(
    text = stringResource(Res.string.feedOptionRemove),
    leadingIcon = TwineIcons.RemoveFeed,
    onClick = {
      onRemoveSourceClick(feed)
      onDismiss()
    },
  )
}

@Composable
private fun NoUnreadFeeds() {
  val colorScheme = AppTheme.colorScheme
  Text(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp),
    text = stringResource(Res.string.feedsNoUnread),
    style = MaterialTheme.typography.labelLarge,
    color = { colorScheme.onSurfaceVariant },
    textAlign = TextAlign.Center,
  )
}

@Composable
internal fun AllFeedsHeader(
  feedsCount: Int,
  visibleFeedsCount: Int,
  feedsSortOrder: FeedsOrderBy,
  hideFeedsWithoutUnreadPosts: Boolean,
  hideGroupedFeeds: Boolean,
  onFeedsSortChanged: (FeedsOrderBy) -> Unit,
  onHideFeedsWithoutUnreadPostsChanged: (Boolean) -> Unit,
  onHideGroupedFeedsChanged: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  issueFeedsCount: Int = 0,
  onFeedHealthClick: (() -> Unit)? = null,
  showAddButton: Boolean = true,
  onAddNewFeedClick: (() -> Unit)? = null,
) {
  val colorScheme = AppTheme.colorScheme
  Row(
    modifier =
      Modifier.then(modifier).padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    var showSortDropdown by remember { mutableStateOf(false) }
    val allFeedsLabel = stringResource(Res.string.allFeeds)

    Column(
      modifier =
        Modifier.weight(1f).clearAndSetSemantics {
          contentDescription = "${allFeedsLabel}: ${visibleFeedsCount}"
        },
      horizontalAlignment = Alignment.Start,
    ) {
      Text(
        text = allFeedsLabel,
        style = MaterialTheme.typography.titleMedium,
        color = { colorScheme.onSurface },
      )

      Text(
        text = stringResource(Res.string.sourcesCount, visibleFeedsCount),
        style = MaterialTheme.typography.bodySmall,
        color = { colorScheme.onSurfaceVariant },
      )
    }

    AnimatedVisibility(visible = feedsCount > 0, enter = fadeIn(), exit = fadeOut()) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.requiredWidth(12.dp))

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (onFeedHealthClick != null) {
            Box {
              CircularIconButton(
                icon = TwineIcons.MonitorHeart,
                label = stringResource(Res.string.feedHealthTitle),
                onClick = onFeedHealthClick,
              )

              if (issueFeedsCount > 0) {
                Box(
                  modifier =
                    Modifier.align(Alignment.TopEnd)
                      .offset(x = (-7).dp, y = 7.dp)
                      .requiredSize(6.dp)
                      .background(color = colorScheme.error, shape = CircleShape)
                )
              }
            }
          }

          Box {
            CircularIconButton(
              icon = TwineIcons.Tune,
              label = stringResource(Res.string.sort),
              backgroundColor = if (showSortDropdown) colorScheme.inverseSurface else null,
              contentColor = if (showSortDropdown) colorScheme.inverseOnSurface else null,
              onClick = { showSortDropdown = true },
            )

            DropdownMenu(
              modifier = Modifier.widthIn(min = 132.dp),
              expanded = showSortDropdown,
              onDismissRequest = { showSortDropdown = false },
            ) {
              DropdownMenuSectionTitle(text = stringResource(Res.string.feedsSortSectionTitle))

              FeedsOrderBy.entries
                .filter { it != FeedsOrderBy.Pinned }
                .forEach { sortOrder ->
                  val label =
                    when (sortOrder) {
                      FeedsOrderBy.Latest -> stringResource(Res.string.feedsSortLatest)
                      FeedsOrderBy.Oldest -> stringResource(Res.string.feedsSortOldest)
                      FeedsOrderBy.Alphabetical -> stringResource(Res.string.feedsSortAlphabetical)
                      FeedsOrderBy.Pinned -> {
                        throw IllegalStateException(
                          "Cannot use the following feed sort order here: $feedsSortOrder"
                        )
                      }
                    }

                  DropdownMenuItem(
                    selected = feedsSortOrder == sortOrder,
                    text = label,
                    onClick = {
                      onFeedsSortChanged(sortOrder)
                      showSortDropdown = false
                    },
                  )
                }

              DropdownMenuDivider()

              DropdownMenuSectionTitle(text = stringResource(Res.string.feedsFilterSectionTitle))

              DropdownMenuItem(
                selected = hideFeedsWithoutUnreadPosts,
                text = stringResource(Res.string.feedsFilterUnreadOnly),
                trailingIcon = if (hideFeedsWithoutUnreadPosts) TwineIcons.Check else null,
                onClick = {
                  onHideFeedsWithoutUnreadPostsChanged(!hideFeedsWithoutUnreadPosts)
                  showSortDropdown = false
                },
              )

              DropdownMenuItem(
                selected = hideGroupedFeeds,
                text = stringResource(Res.string.feedsFilterHideGrouped),
                trailingIcon = if (hideGroupedFeeds) TwineIcons.Check else null,
                onClick = {
                  onHideGroupedFeedsChanged(!hideGroupedFeeds)
                  showSortDropdown = false
                },
              )
            }
          }
        }
      }
    }

    if (showAddButton) {
      Spacer(Modifier.width(12.dp))

      CircularIconButton(
        icon = TwineIcons.Add,
        label = stringResource(Res.string.buttonAddFeed),
        backgroundColor = AppTheme.colorScheme.inverseSurface,
        contentColor = AppTheme.colorScheme.inverseOnSurface,
        borderColor = Color.Transparent,
        onClick = { onAddNewFeedClick?.invoke() },
      )
    }
  }
}

@Composable
private fun DropdownMenuSectionTitle(text: String) {
  val colorScheme = AppTheme.colorScheme
  Text(
    modifier = Modifier.padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 4.dp),
    text = text,
    style = MaterialTheme.typography.labelMedium,
    color = { colorScheme.onSurfaceVariant },
  )
}
