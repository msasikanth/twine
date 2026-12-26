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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.app.FloatingPaneContainer
import dev.sasikanth.rss.reader.app.FoldableDrawerWidth
import dev.sasikanth.rss.reader.app.InlineNavRailWidth
import dev.sasikanth.rss.reader.app.LocalIsFloatingPane
import dev.sasikanth.rss.reader.app.floatingPaneOuterTopPadding
import dev.sasikanth.rss.reader.app.foldableCanvasColor
import dev.sasikanth.rss.reader.app.inlineNavExpandedDrawerPanePadding
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.feeds.FeedsEvent
import dev.sasikanth.rss.reader.feeds.FeedsState
import dev.sasikanth.rss.reader.resources.icons.Menu
import dev.sasikanth.rss.reader.resources.icons.MenuOpen
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.commandHideSidebar
import twine.shared.generated.resources.commandShowSidebar

@Composable
internal fun NavigationDrawerContent(
  state: FeedsState,
  searchQuery: TextFieldValue,
  selectedDestination: MainDestination,
  onDestinationSelect: (MainDestination) -> Unit,
  dispatch: (FeedsEvent) -> Unit,
  openFeedInfoSheet: (id: String) -> Unit,
  openFeedHealth: () -> Unit,
  openGroupSelectionSheet: () -> Unit,
  closeDrawer: () -> Unit,
  modifier: Modifier = Modifier,
  expanded: Boolean = true,
  expansionProgress: (() -> Float)? = null,
  isDrawerOpen: Boolean = true,
  showCloseIcon: Boolean = true,
  dismissOnSelection: Boolean = true,
  wrapExpandedInFloatingPane: Boolean = false,
  onToggleExpand: (() -> Unit)? = null,
  scrollIndex: Int = 0,
  scrollOffset: Int = 0,
  onScrollPositionChange: (index: Int, offset: Int) -> Unit = { _, _ -> },
) {
  var isMoreExpanded by remember { mutableStateOf(false) }

  LaunchedEffect(state.navigationDrawerConfig.hiddenItems.isEmpty()) {
    if (state.navigationDrawerConfig.hiddenItems.isEmpty()) {
      isMoreExpanded = false
    }
  }

  val reserveTopToggleSpace = onToggleExpand != null
  val extraTopPadding = if (wrapExpandedInFloatingPane) floatingPaneOuterTopPadding else 0.dp
  val isFloatingPane = LocalIsFloatingPane.current
  val layoutDirection = LocalLayoutDirection.current
  val systemInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
  val startSystemInset =
    if (wrapExpandedInFloatingPane) {
      systemInsets.calculateStartPadding(layoutDirection)
    } else {
      0.dp
    }
  val toggleStartSystemInset =
    when {
      wrapExpandedInFloatingPane -> startSystemInset
      !isFloatingPane -> systemInsets.calculateStartPadding(layoutDirection)
      else -> 0.dp
    }
  val toggleTopSystemInset =
    when {
      wrapExpandedInFloatingPane -> systemInsets.calculateTopPadding()
      isFloatingPane -> 0.dp
      else -> WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    }

  val expandedContent =
    @Composable { isDrawerVisible: Boolean ->
      ExpandedDrawerContent(
        state = state,
        searchQuery = searchQuery,
        selectedDestination = selectedDestination,
        onDestinationSelect = onDestinationSelect,
        dispatch = dispatch,
        openFeedInfoSheet = openFeedInfoSheet,
        openFeedHealth = openFeedHealth,
        openGroupSelectionSheet = openGroupSelectionSheet,
        closeDrawer = closeDrawer,
        showCloseIcon = showCloseIcon,
        dismissOnSelection = dismissOnSelection,
        reserveTopToggleSpace = reserveTopToggleSpace,
        isDrawerVisible = isDrawerVisible,
        isMoreExpanded = isMoreExpanded,
        onToggleMoreExpand = { isMoreExpanded = !isMoreExpanded },
        onSetMoreExpand = { isMoreExpanded = it },
        scrollIndex = scrollIndex,
        scrollOffset = scrollOffset,
        onScrollPositionChange = onScrollPositionChange,
      )
    }

  val colorScheme = AppTheme.colorScheme
  val isDarkTheme = AppTheme.isDark
  val canvasSurfaceColorProvider =
    remember(wrapExpandedInFloatingPane, colorScheme, isDarkTheme) {
      {
        if (wrapExpandedInFloatingPane) {
          foldableCanvasColor(colorScheme, isDarkTheme)
        } else {
          colorScheme.backdrop
        }
      }
    }

  if (expansionProgress == null) {
    LaunchedEffect(isDrawerOpen) {
      if (!isDrawerOpen) {
        isMoreExpanded = false
      }
    }

    Box(modifier = modifier) {
      if (expanded) {
        if (wrapExpandedInFloatingPane) {
          FloatingPaneContainer(
            enabled = true,
            outerPadding = inlineNavExpandedDrawerPanePadding(),
            insetSides = WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.Start,
          ) {
            expandedContent(isDrawerOpen)
          }
        } else {
          expandedContent(isDrawerOpen)
        }
      } else {
        CollapsedDrawerContent(
          state = state,
          selectedDestination = selectedDestination,
          onDestinationSelect = onDestinationSelect,
          dispatch = dispatch,
          openFeedInfoSheet = openFeedInfoSheet,
          closeDrawer = closeDrawer,
          dismissOnSelection = dismissOnSelection,
          canvasSurfaceColorProvider = canvasSurfaceColorProvider,
          extraTopPadding = extraTopPadding,
          reserveTopToggleSpace = reserveTopToggleSpace,
          useDisplayCutoutTopInset = wrapExpandedInFloatingPane,
        )
      }

      if (onToggleExpand != null) {
        InlineNavigationToggleButton(
          expanded = expanded,
          onToggleExpand = onToggleExpand,
          startPadding = toggleStartSystemInset + InlineNavToggleButtonStartPadding,
          topPadding = toggleTopSystemInset + extraTopPadding + InlineNavToggleButtonTopPadding,
        )
      }
    }
    return
  }

  val currentExpansionProgress by rememberUpdatedState(expansionProgress)
  val currentExpanded by rememberUpdatedState(expanded)

  val showCollapsed by remember { derivedStateOf { currentExpansionProgress() < 0.36f } }
  val showExpandedSurface by remember {
    derivedStateOf { currentExpanded || currentExpansionProgress() > 0.02f }
  }
  val showExpandedContent by remember {
    derivedStateOf { currentExpanded || currentExpansionProgress() > 0.18f }
  }

  LaunchedEffect(expanded, showExpandedContent) {
    if (!expanded && !showExpandedContent) {
      isMoreExpanded = false
    }
  }

  Box(modifier = modifier.fillMaxSize()) {
    if (showCollapsed) {
      Box(
        modifier =
          Modifier.fillMaxHeight()
            .layout { measurable, constraints ->
              val fixedWidthPx =
                (InlineNavRailWidth + startSystemInset).roundToPx().coerceAtLeast(0)
              val placeable =
                measurable.measure(
                  constraints.copy(minWidth = fixedWidthPx, maxWidth = fixedWidthPx)
                )
              layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(0, 0) }
            }
            .graphicsLayer {
              alpha = inlineNavigationTransitionAlphas(currentExpansionProgress()).collapsedAlpha
            }
      ) {
        CollapsedDrawerContent(
          state = state,
          selectedDestination = selectedDestination,
          onDestinationSelect = onDestinationSelect,
          dispatch = dispatch,
          openFeedInfoSheet = openFeedInfoSheet,
          closeDrawer = closeDrawer,
          dismissOnSelection = dismissOnSelection,
          canvasSurfaceColorProvider = canvasSurfaceColorProvider,
          extraTopPadding = extraTopPadding,
          reserveTopToggleSpace = reserveTopToggleSpace,
          useDisplayCutoutTopInset = wrapExpandedInFloatingPane,
        )
      }
    }

    if (showExpandedSurface) {
      val fixedExpandedContent =
        @Composable {
          if (showExpandedContent) {
            Box(
              modifier =
                Modifier.fillMaxSize()
                  .layout { measurable, constraints ->
                    val fixedWidthPx = FoldableDrawerWidth.roundToPx()
                    val placeable =
                      measurable.measure(
                        constraints.copy(minWidth = fixedWidthPx, maxWidth = fixedWidthPx)
                      )
                    layout(constraints.maxWidth, placeable.height) { placeable.placeRelative(0, 0) }
                  }
                  .graphicsLayer {
                    alpha =
                      inlineNavigationTransitionAlphas(currentExpansionProgress())
                        .expandedContentAlpha
                  }
            ) {
              expandedContent(showExpandedContent)
            }
          }
        }

      if (wrapExpandedInFloatingPane) {
        FloatingPaneContainer(
          enabled = true,
          outerPadding = inlineNavExpandedDrawerPanePadding(),
          insetSides = WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.Start,
          modifier =
            Modifier.fillMaxSize().graphicsLayer {
              alpha =
                inlineNavigationTransitionAlphas(currentExpansionProgress()).expandedSurfaceAlpha
            },
        ) {
          fixedExpandedContent()
        }
      } else {
        fixedExpandedContent()
      }
    }

    if (onToggleExpand != null) {
      InlineNavigationToggleButton(
        expanded = expanded,
        onToggleExpand = onToggleExpand,
        startPadding = toggleStartSystemInset + InlineNavToggleButtonStartPadding,
        topPadding = toggleTopSystemInset + extraTopPadding + InlineNavToggleButtonTopPadding,
      )
    }
  }
}

@Composable
private fun BoxScope.InlineNavigationToggleButton(
  expanded: Boolean,
  onToggleExpand: () -> Unit,
  startPadding: Dp,
  topPadding: Dp,
) {
  Box(
    modifier = Modifier.align(Alignment.TopStart).padding(start = startPadding, top = topPadding)
  ) {
    CircularIconButton(
      icon = if (expanded) TwineIcons.MenuOpen else TwineIcons.Menu,
      label =
        stringResource(
          if (expanded) Res.string.commandHideSidebar else Res.string.commandShowSidebar
        ),
      onClick = onToggleExpand,
    )
  }
}

@Preview(locale = "en")
@Composable
private fun NavigationDrawerPreview() {
  AppTheme {
    NavigationDrawerContent(
      state = FeedsState.DEFAULT,
      searchQuery = TextFieldValue(),
      selectedDestination = MainDestination.Home,
      onDestinationSelect = {},
      dispatch = {},
      openFeedInfoSheet = {},
      openFeedHealth = {},
      openGroupSelectionSheet = {},
      closeDrawer = {},
    )
  }
}
