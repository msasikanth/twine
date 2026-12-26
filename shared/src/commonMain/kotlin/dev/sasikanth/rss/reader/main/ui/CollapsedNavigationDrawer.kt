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

package dev.sasikanth.rss.reader.main.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import dev.sasikanth.rss.reader.app.LocalIsFloatingPane
import dev.sasikanth.rss.reader.components.ActionTooltip
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.DropdownMenuDivider
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.core.model.local.SourceType
import dev.sasikanth.rss.reader.feeds.FeedsEvent
import dev.sasikanth.rss.reader.feeds.FeedsState
import dev.sasikanth.rss.reader.feeds.ui.FeedGroupIconGrid
import dev.sasikanth.rss.reader.feeds.ui.RenameGroupSheet
import dev.sasikanth.rss.reader.feeds.ui.common.pinnedSources
import dev.sasikanth.rss.reader.resources.icons.Edit
import dev.sasikanth.rss.reader.resources.icons.MarkAllAsRead
import dev.sasikanth.rss.reader.resources.icons.MoreHorizFilled
import dev.sasikanth.rss.reader.resources.icons.Pin
import dev.sasikanth.rss.reader.resources.icons.RemoveFeed
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.edgeToEdgeVerticalFade
import dev.sasikanth.rss.reader.utils.onPointerContextMenu
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.actionPin
import twine.shared.generated.resources.actionRename
import twine.shared.generated.resources.actionUnpin
import twine.shared.generated.resources.edit
import twine.shared.generated.resources.feedOptionRemove
import twine.shared.generated.resources.markAllAsRead
import twine.shared.generated.resources.navigationDrawerMore

@Composable
internal fun CollapsedDrawerContent(
  state: FeedsState,
  selectedDestination: MainDestination,
  onDestinationSelect: (MainDestination) -> Unit,
  dispatch: (FeedsEvent) -> Unit,
  openFeedInfoSheet: (id: String) -> Unit,
  closeDrawer: () -> Unit,
  dismissOnSelection: Boolean,
  canvasSurfaceColorProvider: () -> Color,
  modifier: Modifier = Modifier,
  extraTopPadding: Dp = 0.dp,
  reserveTopToggleSpace: Boolean = false,
  useDisplayCutoutTopInset: Boolean = false,
) {
  val feeds = state.feeds.collectAsLazyPagingItems()
  val colorScheme = AppTheme.colorScheme
  val lazyListState = rememberLazyListState()
  var groupToRename by remember { mutableStateOf<FeedGroup?>(null) }
  val isFloatingPane = LocalIsFloatingPane.current
  val topInsetPadding =
    when {
      isFloatingPane -> 0.dp
      useDisplayCutoutTopInset ->
        WindowInsets.systemBars
          .union(WindowInsets.displayCutout)
          .asPaddingValues()
          .calculateTopPadding()
      else -> WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    }
  val navBarBottomPadding =
    if (isFloatingPane) 0.dp
    else WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
  val startInsetModifier =
    if (isFloatingPane) {
      Modifier
    } else {
      Modifier.windowInsetsPadding(
        WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Start)
      )
    }

  val navigationRailItemColors =
    NavigationRailItemDefaults.colors(
      selectedIconColor = colorScheme.settledPrimary,
      unselectedIconColor = colorScheme.settledOnSurfaceVariant,
      indicatorColor = colorScheme.settledOnSurface.copy(alpha = 0.08f),
    )

  val resolvedDestinations =
    remember(state.navigationDrawerConfig) {
      resolveDrawerDestinations(config = state.navigationDrawerConfig)
    }
  var showMoreMenu by remember { mutableStateOf(false) }

  LaunchedEffect(resolvedDestinations.hiddenDestinations.isEmpty()) {
    if (resolvedDestinations.hiddenDestinations.isEmpty()) {
      showMoreMenu = false
    }
  }
  val displayedActiveSource = activeDrawerSource(selectedDestination, state.activeSource)
  val onSourceClick: (Source) -> Unit = { source ->
    handleDrawerActions(
      actions =
        resolveDrawerSourceClick(
          source = source,
          selectedDestination = selectedDestination,
          activeSource = state.activeSource,
        ),
      dispatch = dispatch,
      onDestinationSelected = onDestinationSelect,
      dismissOnSelection = dismissOnSelection,
      closeDrawer = closeDrawer,
    )
  }

  Column(modifier = modifier.fillMaxSize().then(startInsetModifier)) {
    if (reserveTopToggleSpace) {
      Spacer(
        Modifier.requiredHeight(topInsetPadding + extraTopPadding + InlineNavToggleHeaderHeight)
      )
    }

    LazyColumn(
      modifier =
        Modifier.fillMaxWidth()
          .weight(1f)
          .edgeToEdgeVerticalFade(
            listState = lazyListState,
            includeStatusBarInset = !reserveTopToggleSpace,
            fadeColorProvider = canvasSurfaceColorProvider,
          ),
      state = lazyListState,
      contentPadding =
        PaddingValues(
          top = if (reserveTopToggleSpace) 0.dp else topInsetPadding + extraTopPadding + 16.dp,
          bottom = navBarBottomPadding + 48.dp,
        ),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      items(
        items = resolvedDestinations.primary,
        key = { it.name },
        contentType = { "MainDestination" },
      ) { destination ->
        val selected =
          if (destination == MainDestination.Home) {
            selectedDestination == destination && displayedActiveSource == null
          } else {
            selectedDestination == destination
          }

        ActionTooltip(
          label = stringResource(destination.label),
          modifier = Modifier.animateItem(),
        ) {
          NavigationRailItem(
            selected = selected,
            onClick = {
              handleDrawerActions(
                actions = resolveDrawerDestinationClick(destination, selectedDestination),
                dispatch = dispatch,
                onDestinationSelected = onDestinationSelect,
                dismissOnSelection = dismissOnSelection,
                closeDrawer = closeDrawer,
              )
            },
            icon = {
              val icon = if (selected) destination.selectedIcon else destination.icon
              Icon(
                modifier = Modifier.requiredSize(20.dp),
                imageVector = icon,
                contentDescription = stringResource(destination.label),
              )
            },
            label = null,
            colors = navigationRailItemColors,
          )
        }
      }

      if (resolvedDestinations.hiddenDestinations.isNotEmpty()) {
        item(key = "RailMoreDestinations", contentType = "MainDestination") {
          val isHiddenSelected = resolvedDestinations.isHiddenSelected(selectedDestination)
          ActionTooltip(
            label = stringResource(Res.string.navigationDrawerMore),
            enabled = !showMoreMenu,
            modifier = Modifier.animateItem(),
          ) {
            Box {
              NavigationRailItem(
                selected = isHiddenSelected,
                onClick = { showMoreMenu = true },
                icon = {
                  Icon(
                    modifier = Modifier.requiredSize(20.dp),
                    imageVector = TwineIcons.MoreHorizFilled,
                    contentDescription = stringResource(Res.string.navigationDrawerMore),
                  )
                },
                label = null,
                colors = navigationRailItemColors,
              )

              DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
                resolvedDestinations.hiddenDestinations.forEach { destination ->
                  val isSelected = selectedDestination == destination
                  DropdownMenuItem(
                    text = stringResource(destination.label),
                    leadingIcon = if (isSelected) destination.selectedIcon else destination.icon,
                    selected = isSelected,
                    onClick = {
                      showMoreMenu = false
                      handleDrawerActions(
                        actions = resolveDrawerDestinationClick(destination, selectedDestination),
                        dispatch = dispatch,
                        onDestinationSelected = onDestinationSelect,
                        dismissOnSelection = dismissOnSelection,
                        closeDrawer = closeDrawer,
                      )
                    },
                  )
                }
              }
            }
          }
        }
      }

      if (state.pinnedSources.isNotEmpty()) {
        item(key = "PinnedSourcesDivider", contentType = "Divider") {
          Spacer(Modifier.requiredHeight(16.dp))

          Box(
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(DividerDefaults.Thickness)
                .drawBehind { drawRect(colorScheme.outlineVariant) }
          )

          Spacer(Modifier.requiredHeight(16.dp))
        }

        items(
          items = state.pinnedSources,
          key = { "PinnedSource:${it.id}" },
          contentType = { it.sourceType },
        ) { source ->
          val selected = displayedActiveSource?.id == source.id
          Box(modifier = Modifier.padding(bottom = 8.dp)) {
            PinnedSourceIcon(
              source = source,
              selected = selected,
              hasActiveSource = displayedActiveSource != null,
              surfaceColorProvider = canvasSurfaceColorProvider,
              onClick = { onSourceClick(source) },
              onMarkAsReadClick = { dispatch(FeedsEvent.OnMarkSourceAsReadClicked(source)) },
              onPinClick = { dispatch(FeedsEvent.OnSourcePinClicked(source)) },
              onEditClick = {
                when (source) {
                  is Feed -> openFeedInfoSheet(source.id)
                  is FeedGroup -> groupToRename = source
                }
              },
              onRemoveClick = { dispatch(FeedsEvent.OnDeleteSourceClicked(source)) },
            )
          }
        }
      }

      if (state.feedGroups.isNotEmpty() || feeds.itemCount > 0) {
        item(key = "AllSourcesDivider", contentType = "Divider") {
          Spacer(Modifier.requiredHeight(16.dp))

          Box(
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(DividerDefaults.Thickness)
                .drawBehind { drawRect(colorScheme.outlineVariant) }
          )

          Spacer(Modifier.requiredHeight(16.dp))
        }

        items(
          items = state.feedGroups,
          key = { "CollapsedGroup:${it.id}" },
          contentType = { SourceType.FeedGroup },
        ) { group ->
          val selected = displayedActiveSource?.id == group.id
          Box(modifier = Modifier.padding(bottom = 8.dp)) {
            SourceIcon(
              source = group,
              selected = selected,
              hasActiveSource = displayedActiveSource != null,
              surfaceColorProvider = canvasSurfaceColorProvider,
              onClick = { onSourceClick(group) },
              onMarkAsReadClick = { dispatch(FeedsEvent.OnMarkSourceAsReadClicked(group)) },
              onPinClick = { dispatch(FeedsEvent.OnSourcePinClicked(group)) },
              onEditClick = { groupToRename = group },
              onRemoveClick = { dispatch(FeedsEvent.OnDeleteSourceClicked(group)) },
            )
          }
        }

        items(
          count = feeds.itemCount,
          key = feeds.itemKey { "CollapsedFeed:${it.id}" },
          contentType = { SourceType.Feed },
        ) { index ->
          val feed = feeds[index]
          if (feed != null) {
            val selected = displayedActiveSource?.id == feed.id
            Box(modifier = Modifier.padding(bottom = 8.dp)) {
              SourceIcon(
                source = feed,
                selected = selected,
                hasActiveSource = displayedActiveSource != null,
                surfaceColorProvider = canvasSurfaceColorProvider,
                onClick = { onSourceClick(feed) },
                onMarkAsReadClick = { dispatch(FeedsEvent.OnMarkSourceAsReadClicked(feed)) },
                onPinClick = { dispatch(FeedsEvent.OnSourcePinClicked(feed)) },
                onEditClick = { openFeedInfoSheet(feed.id) },
                onRemoveClick = { dispatch(FeedsEvent.OnDeleteSourceClicked(feed)) },
              )
            }
          }
        }
      }
    }
  }

  val renameTarget = groupToRename
  if (renameTarget != null) {
    RenameGroupSheet(
      feedGroup = renameTarget,
      onRename = { newName ->
        dispatch(FeedsEvent.OnGroupNameUpdated(newGroupName = newName, groupId = renameTarget.id))
        groupToRename = null
      },
      onDismiss = { groupToRename = null },
    )
  }
}

@Composable
private fun BoxScope.CollapsedSourceContextMenu(
  source: Source,
  contextMenuOffset: Offset?,
  onDismiss: () -> Unit,
  onMarkAsReadClick: () -> Unit,
  onPinClick: () -> Unit,
  onEditClick: () -> Unit,
  onRemoveClick: () -> Unit,
) {
  contextMenuOffset ?: return
  Box(
    modifier =
      Modifier.align(Alignment.TopStart).offset {
        IntOffset(contextMenuOffset.x.roundToInt(), contextMenuOffset.y.roundToInt())
      }
  ) {
    DropdownMenu(expanded = true, onDismissRequest = onDismiss, offset = DpOffset.Zero) {
      DropdownMenuItem(
        text = stringResource(Res.string.markAllAsRead),
        leadingIcon = TwineIcons.MarkAllAsRead,
        enabled =
          when (source) {
            is Feed -> source.numberOfUnreadPosts > 0
            is FeedGroup -> source.numberOfUnreadPosts > 0
            else -> false
          },
        onClick = {
          onMarkAsReadClick()
          onDismiss()
        },
      )

      DropdownMenuItem(
        text =
          stringResource(
            if (source.pinnedAt != null) Res.string.actionUnpin else Res.string.actionPin
          ),
        leadingIcon = TwineIcons.Pin,
        onClick = {
          onPinClick()
          onDismiss()
        },
      )

      DropdownMenuItem(
        text =
          stringResource(if (source is FeedGroup) Res.string.actionRename else Res.string.edit),
        leadingIcon = TwineIcons.Edit,
        onClick = {
          onEditClick()
          onDismiss()
        },
      )

      DropdownMenuDivider()

      DropdownMenuItem(
        text = stringResource(Res.string.feedOptionRemove),
        leadingIcon = TwineIcons.RemoveFeed,
        onClick = {
          onRemoveClick()
          onDismiss()
        },
      )
    }
  }
}

@Composable
private fun PinnedSourceIcon(
  source: Source,
  selected: Boolean,
  hasActiveSource: Boolean,
  surfaceColorProvider: () -> Color,
  onClick: () -> Unit,
  onMarkAsReadClick: () -> Unit,
  onPinClick: () -> Unit,
  onEditClick: () -> Unit,
  onRemoveClick: () -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val iconSize = 32.dp
  val targetSelectionAlpha = if (selected) 1f else 0f
  val initialSelectionAlpha = remember { targetSelectionAlpha }
  var hasSelectionTransitioned by remember { mutableStateOf(false) }
  val selectionAlpha = remember { Animatable(initialSelectionAlpha) }
  var contextMenuOffset by remember { mutableStateOf<Offset?>(null) }
  if (hasSelectionTransitioned || targetSelectionAlpha != initialSelectionAlpha) {
    LaunchedEffect(targetSelectionAlpha) {
      hasSelectionTransitioned = true
      selectionAlpha.animateTo(targetSelectionAlpha)
    }
  }

  val iconAlpha = if (selected || !hasActiveSource) 1f else 0.25f

  ActionTooltip(label = source.name) {
    Box(
      modifier =
        Modifier.requiredSize(iconSize + 8.dp).onPointerContextMenu { offset ->
          contextMenuOffset = offset
        },
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier =
          Modifier.matchParentSize().drawWithCache {
            val outline = SelectedSourceColorShape.createOutline(size, layoutDirection, this)
            onDrawBehind {
              val alpha = selectionAlpha.value * iconAlpha
              if (alpha > 0f) {
                drawOutline(outline, colorScheme.primaryContainer.copy(alpha = alpha))
              }
            }
          }
      )

      val clickableModifier =
        Modifier.requiredSize(iconSize).clip(SourceIconShape).clickable { onClick() }

      when (source) {
        is Feed -> {
          FeedIcon(
            icon = source.icon,
            homepageLink = source.homepageLink,
            showFeedFavIcon = source.showFeedFavIcon,
            contentDescription = null,
            modifier =
              Modifier.graphicsLayer {
                  compositingStrategy = CompositingStrategy.ModulateAlpha
                  alpha = iconAlpha
                }
                .then(clickableModifier),
          )
        }
        is FeedGroup -> {
          val groupCutoutColor =
            remember(colorScheme, surfaceColorProvider) {
              { colorScheme.secondary.copy(alpha = 0.16f).compositeOver(surfaceColorProvider()) }
            }
          Box(
            modifier =
              Modifier.graphicsLayer { alpha = iconAlpha }
                .then(clickableModifier)
                .drawWithCache {
                  val outline = SourceIconShape.createOutline(size, layoutDirection, this)
                  onDrawBehind { drawOutline(outline, colorScheme.secondary.copy(alpha = 0.16f)) }
                },
            contentAlignment = Alignment.Center,
          ) {
            FeedGroupIconGrid(
              feedHomepageLinks = source.feedHomepageLinks,
              feedIconLinks = source.feedIconLinks,
              feedShowFavIconSettings = source.feedShowFavIconSettings,
              cutoutColor = groupCutoutColor,
            )
          }
        }
      }

      Box(
        modifier =
          Modifier.align(Alignment.TopEnd).requiredSize(14.dp).drawBehind {
            val surfaceColor = surfaceColorProvider()
            drawCircle(color = surfaceColor, radius = 8.dp.toPx())
            drawCircle(color = lerp(surfaceColor, colorScheme.inverseSurface, iconAlpha))
          },
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = TwineIcons.Pin,
          contentDescription = null,
          tint = colorScheme.settledInverseOnSurface.copy(alpha = iconAlpha),
          modifier = Modifier.padding(2.dp),
        )
      }

      CollapsedSourceContextMenu(
        source = source,
        contextMenuOffset = contextMenuOffset,
        onDismiss = { contextMenuOffset = null },
        onMarkAsReadClick = onMarkAsReadClick,
        onPinClick = onPinClick,
        onEditClick = onEditClick,
        onRemoveClick = onRemoveClick,
      )
    }
  }
}

@Composable
private fun SourceIcon(
  source: Source,
  selected: Boolean,
  hasActiveSource: Boolean,
  surfaceColorProvider: () -> Color,
  onClick: () -> Unit,
  onMarkAsReadClick: () -> Unit,
  onPinClick: () -> Unit,
  onEditClick: () -> Unit,
  onRemoveClick: () -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val iconSize = 32.dp
  val targetSelectionAlpha = if (selected) 1f else 0f
  val initialSelectionAlpha = remember { targetSelectionAlpha }
  var hasSelectionTransitioned by remember { mutableStateOf(false) }
  val selectionAlpha = remember { Animatable(initialSelectionAlpha) }
  var contextMenuOffset by remember { mutableStateOf<Offset?>(null) }
  if (hasSelectionTransitioned || targetSelectionAlpha != initialSelectionAlpha) {
    LaunchedEffect(targetSelectionAlpha) {
      hasSelectionTransitioned = true
      selectionAlpha.animateTo(targetSelectionAlpha)
    }
  }

  val iconAlpha = if (selected || !hasActiveSource) 1f else 0.25f

  ActionTooltip(label = source.name) {
    Box(
      contentAlignment = Alignment.Center,
      modifier =
        Modifier.onPointerContextMenu { offset -> contextMenuOffset = offset }
          .graphicsLayer {
            compositingStrategy =
              if (source is Feed) CompositingStrategy.ModulateAlpha else CompositingStrategy.Auto
            alpha = iconAlpha
          },
    ) {
      Box(
        modifier =
          Modifier.requiredSize(iconSize + 8.dp).drawWithCache {
            val outline = SelectedSourceColorShape.createOutline(size, layoutDirection, this)
            onDrawBehind {
              val alpha = selectionAlpha.value
              if (alpha > 0f) {
                drawOutline(outline, colorScheme.primaryContainer.copy(alpha = alpha))
              }
            }
          }
      )

      val clickableModifier = Modifier.requiredSize(iconSize).clickable { onClick() }

      when (source) {
        is Feed -> {
          FeedIcon(
            icon = source.icon,
            homepageLink = source.homepageLink,
            showFeedFavIcon = source.showFeedFavIcon,
            contentDescription = null,
            modifier = clickableModifier,
          )
        }
        is FeedGroup -> {
          val groupCutoutColor =
            remember(colorScheme, surfaceColorProvider) {
              { colorScheme.secondary.copy(alpha = 0.16f).compositeOver(surfaceColorProvider()) }
            }
          Box(
            modifier =
              Modifier.clip(SourceIconShape).then(clickableModifier).drawWithCache {
                val outline = SourceIconShape.createOutline(size, layoutDirection, this)
                onDrawBehind { drawOutline(outline, colorScheme.secondary.copy(alpha = 0.16f)) }
              },
            contentAlignment = Alignment.Center,
          ) {
            FeedGroupIconGrid(
              feedHomepageLinks = source.feedHomepageLinks,
              feedIconLinks = source.feedIconLinks,
              feedShowFavIconSettings = source.feedShowFavIconSettings,
              cutoutColor = groupCutoutColor,
            )
          }
        }
      }

      CollapsedSourceContextMenu(
        source = source,
        contextMenuOffset = contextMenuOffset,
        onDismiss = { contextMenuOffset = null },
        onMarkAsReadClick = onMarkAsReadClick,
        onPinClick = onPinClick,
        onEditClick = onEditClick,
        onRemoveClick = onRemoveClick,
      )
    }
  }
}
