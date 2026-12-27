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

package dev.sasikanth.rss.reader.app

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.snapTo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.DrawerValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.feeds.FeedsViewModel
import dev.sasikanth.rss.reader.main.ui.MainDestination
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppColorScheme
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.DRAWER_PIXEL_VISIBILITY_THRESHOLD
import dev.sasikanth.rss.reader.ui.LocalEdgeFadeSurfaceColor
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.floatingPaneDropShadow
import dev.sasikanth.rss.reader.ui.screenTransitionSpring
import dev.sasikanth.rss.reader.utils.LocalAmoledSetting
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.drop

@Composable
internal fun floatingPaneOuterSystemInsets(insetSides: WindowInsetsSides): WindowInsets {
  val allSystemInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
  val sideInsets = allSystemInsets.only(insetSides)
  return if (platform is Platform.Apple) {
    sideInsets.exclude(allSystemInsets.only(WindowInsetsSides.Bottom))
  } else {
    sideInsets
  }
}

@Composable
internal fun FloatingPaneContainer(
  enabled: Boolean,
  outerPadding: PaddingValues,
  insetSides: WindowInsetsSides,
  modifier: Modifier = Modifier,
  backgroundColor: Color? = null,
  content: @Composable () -> Unit,
) {
  var innerBottomBarPadding = 16.dp
  var edgeFadeSurfaceColorProvider = LocalEdgeFadeSurfaceColor.current
  val containerModifier =
    if (enabled) {
      val colorScheme = AppTheme.colorScheme
      val isDarkTheme = AppTheme.isDark
      val useAmoled = LocalAmoledSetting.current
      val containerColorProvider: (() -> Color)? =
        if (backgroundColor == Color.Transparent) {
          null
        } else {
          remember(backgroundColor, colorScheme, isDarkTheme, useAmoled) {
            {
              backgroundColor
                ?: foldablePaneSurfaceColor(
                  colorScheme = colorScheme,
                  isDarkTheme = isDarkTheme,
                  useAmoled = useAmoled,
                )
            }
          }
        }
      if (containerColorProvider != null) {
        edgeFadeSurfaceColorProvider = containerColorProvider
      }
      val hasAmoledBorder = isDarkTheme && useAmoled
      val shadowAlphaProvider = remember(hasAmoledBorder) { { if (hasAmoledBorder) 0f else 1f } }
      val allSystemInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout)
      val appliedInsets = floatingPaneOuterSystemInsets(insetSides)
      val rawBottomInset = with(LocalDensity.current) { allSystemInsets.getBottom(this).toDp() }
      innerBottomBarPadding =
        calculateFloatingPaneBottomBarPadding(
          isApplePlatform = platform is Platform.Apple,
          rawBottomSystemInset = rawBottomInset,
          outerBottomPadding = outerPadding.calculateBottomPadding(),
        )

      modifier
        .windowInsetsPadding(appliedInsets)
        .consumeWindowInsets(allSystemInsets)
        .padding(outerPadding)
        .floatingPaneDropShadow(
          shape = FoldablePaneShape,
          isDarkTheme = isDarkTheme,
          alphaProvider = shadowAlphaProvider,
        )
        .clip(FoldablePaneShape)
        .drawWithCache {
          val outline = FoldablePaneShape.createOutline(size, layoutDirection, this)
          val strokeWidthPx = 1.dp.toPx()
          onDrawWithContent {
            val containerColor = containerColorProvider?.invoke() ?: Color.Transparent
            if (containerColor != Color.Transparent) {
              drawOutline(outline = outline, color = containerColor)
            }
            drawContent()
            if (hasAmoledBorder) {
              drawOutline(
                outline = outline,
                color = colorScheme.outlineVariant.copy(alpha = 0.45f),
                style = Stroke(width = strokeWidthPx),
              )
            }
          }
        }
    } else {
      modifier
    }

  Box(modifier = containerModifier) {
    CompositionLocalProvider(
      LocalIsFloatingPane provides enabled,
      LocalFloatingPaneBottomBarPadding provides innerBottomBarPadding,
      LocalEdgeFadeSurfaceColor provides edgeFadeSurfaceColorProvider,
    ) {
      content()
    }
  }
}

@Composable
internal fun FoldableDrawerDeckLayout(
  enabled: Boolean,
  isDrawerOpen: Boolean,
  onDrawerOpenChange: (Boolean) -> Unit,
  gesturesEnabled: Boolean,
  drawerContent: @Composable () -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val density = LocalDensity.current
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  val currentEnabled by rememberUpdatedState(enabled)
  val effectiveDrawerOpen = enabled && isDrawerOpen
  val effectiveDrawerOpenState = rememberUpdatedState(effectiveDrawerOpen)
  val currentOnDrawerOpenChange by rememberUpdatedState(onDrawerOpenChange)

  val shiftPx = with(density) { (FoldableDrawerWidth + FoldableDrawerGap).toPx() }
  val velocityThresholdPx = with(density) { 125.dp.toPx() }
  val currentShiftPx by rememberUpdatedState(shiftPx)
  val currentVelocityThresholdPx by rememberUpdatedState(velocityThresholdPx)

  val anchors =
    remember(shiftPx) {
      DraggableAnchors {
        DrawerValue.Closed at 0f
        DrawerValue.Open at shiftPx
      }
    }
  val anchoredState = remember {
    AnchoredDraggableState(
      initialValue = if (effectiveDrawerOpen) DrawerValue.Open else DrawerValue.Closed,
      anchors = anchors,
    )
  }
  SideEffect {
    if (anchoredState.anchors != anchors) {
      anchoredState.updateAnchors(anchors)
    }
  }

  val activeFlingTargetRef = remember { ActiveFlingTargetRef() }
  val flingBehavior =
    remember(anchoredState) {
      object : FlingBehavior {
        override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
          val startOffset = anchoredState.offset.takeUnless { it.isNaN() } ?: return 0f
          val shouldOpen =
            resolveFoldableDrawerFlingTarget(
              currentOffset = startOffset,
              shiftPx = currentShiftPx,
              velocity = initialVelocity,
              velocityThresholdPx = currentVelocityThresholdPx,
              isCurrentlyOpen = effectiveDrawerOpenState.value,
            )
          val targetAnchor = if (shouldOpen) DrawerValue.Open else DrawerValue.Closed
          val targetOffset = anchoredState.anchors.positionOf(targetAnchor)
          if (targetOffset.isNaN()) return 0f

          activeFlingTargetRef.value = targetAnchor
          try {
            if (shouldOpen != effectiveDrawerOpenState.value) {
              currentOnDrawerOpenChange(shouldOpen)
            }
            animate(
              initialValue = startOffset,
              targetValue = targetOffset,
              initialVelocity = initialVelocity,
              animationSpec =
                screenTransitionSpring(visibilityThreshold = DRAWER_PIXEL_VISIBILITY_THRESHOLD),
            ) { value, _ ->
              val clampedValue = value.coerceIn(0f, currentShiftPx)
              val current = anchoredState.offset.takeUnless { it.isNaN() } ?: clampedValue
              val delta = clampedValue - current
              if (delta != 0f) {
                scrollBy(delta)
              }
            }
            val finalCurrent = anchoredState.offset.takeUnless { it.isNaN() } ?: targetOffset
            if (finalCurrent != targetOffset) {
              scrollBy(targetOffset - finalCurrent)
            }
            return 0f
          } finally {
            if (activeFlingTargetRef.value == targetAnchor) {
              activeFlingTargetRef.value = null
            }
          }
        }
      }
    }

  LaunchedEffect(enabled) {
    if (!enabled) {
      anchoredState.snapTo(DrawerValue.Closed)
    }
  }

  val targetDrawerValue = if (effectiveDrawerOpen) DrawerValue.Open else DrawerValue.Closed
  LaunchedEffect(enabled, targetDrawerValue) {
    if (
      enabled &&
        anchoredState.settledValue != targetDrawerValue &&
        activeFlingTargetRef.value != targetDrawerValue
    ) {
      anchoredState.animateTo(
        targetValue = targetDrawerValue,
        animationSpec =
          screenTransitionSpring(visibilityThreshold = DRAWER_PIXEL_VISIBILITY_THRESHOLD),
      )
    }
  }

  LaunchedEffect(anchoredState) {
    snapshotFlow { anchoredState.settledValue }
      .drop(1)
      .collect { settled ->
        if (currentEnabled && activeFlingTargetRef.value == null) {
          val isSettledOpen = settled == DrawerValue.Open
          if (isSettledOpen != effectiveDrawerOpenState.value) {
            currentOnDrawerOpenChange(isSettledOpen)
          }
        }
      }
  }

  val isDrawerVisible by
    remember(enabled, anchoredState) {
      derivedStateOf {
        val offset = anchoredState.offset
        enabled && (effectiveDrawerOpenState.value || (!offset.isNaN() && offset > 0.5f))
      }
    }

  Box(
    modifier =
      modifier
        .fillMaxSize()
        .then(if (enabled) Modifier.clipToBounds() else Modifier)
        .anchoredDraggable(
          state = anchoredState,
          reverseDirection = isRtl,
          orientation = Orientation.Horizontal,
          enabled = enabled && gesturesEnabled && platform !is Platform.Desktop,
          flingBehavior = flingBehavior,
        )
  ) {
    Layout(
      modifier = Modifier.fillMaxSize(),
      content = {
        Box(modifier = Modifier.fillMaxSize()) { content() }

        if (isDrawerVisible) {
          Box(
            modifier =
              Modifier.windowInsetsPadding(floatingPaneOuterSystemInsets(WindowInsetsSides.Start))
                .padding(start = FoldablePaneOuterHorizontalPadding)
                .width(FoldableDrawerWidth)
                .fillMaxHeight()
          ) {
            drawerContent()
          }
        }
      },
    ) { measurables, constraints ->
      val contentPlaceable = measurables[0].measure(constraints)
      val drawerPlaceable = measurables.getOrNull(1)?.measure(constraints.copy(minWidth = 0))

      val rawOffset = anchoredState.offset
      val currentProgress =
        if (enabled && shiftPx > 0f && !rawOffset.isNaN()) {
          (rawOffset / shiftPx).coerceIn(0f, 1f)
        } else {
          0f
        }
      val contentOffsetX = (shiftPx * currentProgress).roundToInt()

      layout(constraints.maxWidth, constraints.maxHeight) {
        contentPlaceable.placeRelative(x = contentOffsetX, y = 0)
        if (drawerPlaceable != null) {
          val drawerOffsetX = (-drawerPlaceable.width * (1f - currentProgress)).roundToInt()
          drawerPlaceable.placeRelative(x = drawerOffsetX, y = 0)
        }
      }
    }

    if (enabled && gesturesEnabled && effectiveDrawerOpen) {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .windowInsetsPadding(
              WindowInsets.systemBars
                .union(WindowInsets.displayCutout)
                .only(WindowInsetsSides.Start)
            )
            .padding(
              start = FoldablePaneOuterHorizontalPadding + FoldableDrawerWidth + FoldableDrawerGap
            )
            .pointerInput(Unit) { detectTapGestures { currentOnDrawerOpenChange(false) } }
      )
    }
  }
}

internal fun foldableTwoPaneStartPadding(): PaddingValues =
  PaddingValues(
    start = FoldablePaneOuterHorizontalPadding,
    top = floatingPaneOuterTopPadding,
    bottom = floatingPaneOuterBottomPadding,
  )

internal fun foldableTwoPaneEndPadding(): PaddingValues =
  PaddingValues(
    end = FoldablePaneOuterHorizontalPadding,
    top = floatingPaneOuterTopPadding,
    bottom = floatingPaneOuterBottomPadding,
  )

internal fun foldableSinglePanePadding(): PaddingValues =
  PaddingValues(
    start = FoldablePaneOuterHorizontalPadding,
    end = FoldablePaneOuterHorizontalPadding,
    top = floatingPaneOuterTopPadding,
    bottom = floatingPaneOuterBottomPadding,
  )

internal fun inlineNavigationPaneWidth(
  isSideNavigationExpanded: Boolean,
  hasFloatingPane: Boolean = true,
): Dp =
  when {
    !isSideNavigationExpanded -> InlineNavRailWidth
    hasFloatingPane ->
      FoldablePaneOuterHorizontalPadding +
        FoldableDrawerWidth +
        (FoldableDrawerGap - InlineNavRailContentGap)
    else -> FoldableDrawerWidth
  }

internal fun inlineNavContentPanePadding(isTwoPane: Boolean): PaddingValues =
  PaddingValues(
    start = InlineNavRailContentGap,
    end = if (isTwoPane) 0.dp else FoldablePaneOuterHorizontalPadding,
    top = floatingPaneOuterTopPadding,
    bottom = floatingPaneOuterBottomPadding,
  )

internal fun calculateFloatingPaneBottomBarPadding(
  isApplePlatform: Boolean,
  rawBottomSystemInset: Dp,
  outerBottomPadding: Dp,
  minBottomBarPadding: Dp = 16.dp,
): Dp =
  if (isApplePlatform) {
    (rawBottomSystemInset - outerBottomPadding).coerceAtLeast(minBottomBarPadding)
  } else {
    minBottomBarPadding
  }

internal enum class PaneContentAvailability {
  Loading,
  HasPosts,
  Empty,
}

internal fun resolvePaneContentAvailability(
  previous: PaneContentAvailability,
  next: PaneContentAvailability,
): PaneContentAvailability {
  return if (previous == PaneContentAvailability.Empty && next == PaneContentAvailability.Loading) {
    PaneContentAvailability.Empty
  } else {
    next
  }
}

@Stable
internal class FoldablePaneHostState {
  var selectedDestination by mutableStateOf(MainDestination.Home)
  var isDrawerOpen by mutableStateOf(false)
  var homePostsAvailability by mutableStateOf(PaneContentAvailability.Loading)
    private set

  var bookmarksAvailability by mutableStateOf(PaneContentAvailability.Loading)
    private set

  var highlightsAvailability by mutableStateOf(PaneContentAvailability.Loading)
    private set

  var downloadsAvailability by mutableStateOf(PaneContentAvailability.Loading)
    private set

  var feedsViewModel by mutableStateOf<FeedsViewModel?>(null)
  var onDestinationSelected: ((MainDestination) -> Unit)? by mutableStateOf(null)
  var isAutoSelectedReader by mutableStateOf(false)
  var isAutoSelectedSettingsDetail by mutableStateOf(false)
  var promoteAutoSelectedReaderTick by mutableIntStateOf(0)
  var lastAutoSelectedKey: String? = null

  fun updateHomePostsAvailability(availability: PaneContentAvailability) {
    homePostsAvailability =
      resolvePaneContentAvailability(previous = homePostsAvailability, next = availability)
  }

  fun updateBookmarksAvailability(availability: PaneContentAvailability) {
    bookmarksAvailability =
      resolvePaneContentAvailability(previous = bookmarksAvailability, next = availability)
  }

  fun updateHighlightsAvailability(availability: PaneContentAvailability) {
    highlightsAvailability =
      resolvePaneContentAvailability(previous = highlightsAvailability, next = availability)
  }

  fun updateDownloadsAvailability(availability: PaneContentAvailability) {
    downloadsAvailability =
      resolvePaneContentAvailability(previous = downloadsAvailability, next = availability)
  }
}

internal enum class ReaderNavIcon {
  None,
  Back,
  Close,
}

internal fun resolveReaderNavIcon(
  isSplitCapableWindow: Boolean,
  twoPaneActive: Boolean,
  isReaderPaneExpanded: Boolean,
  fromScreen: FromScreen,
  hasSettingsDetailParent: Boolean = false,
): ReaderNavIcon =
  when {
    !isSplitCapableWindow -> ReaderNavIcon.Back
    hasSettingsDetailParent -> ReaderNavIcon.Back
    fromScreen is FromScreen.Search -> ReaderNavIcon.Close
    twoPaneActive || isReaderPaneExpanded -> ReaderNavIcon.None
    else -> ReaderNavIcon.Close
  }

internal fun shouldForceSinglePaneOnFoldable(
  selectedDestination: MainDestination,
  homePostsAvailability: PaneContentAvailability,
  bookmarksAvailability: PaneContentAvailability,
  hasSearchReaderOnBackStack: Boolean,
  showReaderView: Boolean,
  downloadsAvailability: PaneContentAvailability = PaneContentAvailability.Loading,
  highlightsAvailability: PaneContentAvailability = PaneContentAvailability.Loading,
  hasSettingsDetailOnBackStack: Boolean = false,
  hasUnreadWidgetReaderOnBackStack: Boolean = false,
): Boolean {
  if (hasSettingsDetailOnBackStack || hasUnreadWidgetReaderOnBackStack) return false
  return when (selectedDestination) {
    MainDestination.Settings -> false
    MainDestination.Discovery,
    MainDestination.Insights -> true
    MainDestination.Home ->
      !showReaderView || homePostsAvailability == PaneContentAvailability.Empty
    MainDestination.Bookmarks ->
      !showReaderView || bookmarksAvailability == PaneContentAvailability.Empty
    MainDestination.Highlights ->
      !showReaderView || highlightsAvailability == PaneContentAvailability.Empty
    MainDestination.Downloads ->
      !showReaderView || downloadsAvailability == PaneContentAvailability.Empty
    MainDestination.Search -> !showReaderView || !hasSearchReaderOnBackStack
  }
}

internal fun foldableCanvasColor(colorScheme: AppColorScheme, isDarkTheme: Boolean): Color {
  return if (isDarkTheme) colorScheme.backdrop else colorScheme.surfaceContainerHigh
}

internal fun foldablePaneSurfaceColor(
  colorScheme: AppColorScheme,
  isDarkTheme: Boolean,
  useAmoled: Boolean,
): Color {
  return when {
    isDarkTheme && useAmoled -> Color.Black
    isDarkTheme -> colorScheme.surfaceContainerLow
    else -> colorScheme.surface
  }
}

internal fun resolveFoldableDrawerFlingTarget(
  currentOffset: Float,
  shiftPx: Float,
  velocity: Float,
  velocityThresholdPx: Float,
  isCurrentlyOpen: Boolean,
  openThresholdFraction: Float = 0.35f,
  closeThresholdFraction: Float = 0.35f,
): Boolean {
  if (shiftPx <= 0f) return false
  if (velocity >= velocityThresholdPx) return true
  if (velocity <= -velocityThresholdPx) return false
  return if (!isCurrentlyOpen) {
    currentOffset >= shiftPx * openThresholdFraction
  } else {
    currentOffset > shiftPx * (1f - closeThresholdFraction)
  }
}

internal fun resolveInlineNavigationSwipeTarget(
  isCurrentlyExpanded: Boolean,
  directionalDragPx: Float,
  directionalVelocityPxPerSec: Float,
  distanceThresholdPx: Float,
  velocityThresholdPx: Float,
): Boolean {
  return if (!isCurrentlyExpanded) {
    directionalDragPx >= distanceThresholdPx || directionalVelocityPxPerSec >= velocityThresholdPx
  } else {
    !(directionalDragPx <= -distanceThresholdPx ||
      directionalVelocityPxPerSec <= -velocityThresholdPx)
  }
}

internal fun Modifier.inlineNavigationSwipeGesture(
  enabled: Boolean,
  isExpanded: Boolean,
  isRtl: Boolean,
  distanceThresholdPx: Float,
  velocityThresholdPx: Float,
  onExpandedChange: (Boolean) -> Unit,
): Modifier {
  if (!enabled) return this
  return pointerInput(
    isExpanded,
    isRtl,
    distanceThresholdPx,
    velocityThresholdPx,
    onExpandedChange,
  ) {
    awaitEachGesture {
      val down = awaitFirstDown(requireUnconsumed = false)
      var directionalOverSlop = 0f
      val dragStart =
        awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
          val directionalOver = if (isRtl) -over else over
          val isActionableDirection =
            (!isExpanded && directionalOver > 0f) || (isExpanded && directionalOver < 0f)
          if (isActionableDirection) {
            directionalOverSlop = directionalOver
            change.consume()
          }
        } ?: return@awaitEachGesture

      val isActionableDirection =
        (!isExpanded && directionalOverSlop > 0f) || (isExpanded && directionalOverSlop < 0f)
      if (!isActionableDirection) return@awaitEachGesture

      val velocityTracker = VelocityTracker()
      velocityTracker.addPosition(dragStart.uptimeMillis, dragStart.position)
      var totalDirectionalDrag = directionalOverSlop

      val completed =
        horizontalDrag(dragStart.id) { change ->
          val deltaX = change.positionChange().x
          totalDirectionalDrag += if (isRtl) -deltaX else deltaX
          velocityTracker.addPosition(change.uptimeMillis, change.position)
          change.consume()
        }

      if (completed) {
        val rawVelocityX = velocityTracker.calculateVelocity().x
        val directionalVelocity = if (isRtl) -rawVelocityX else rawVelocityX
        val target =
          resolveInlineNavigationSwipeTarget(
            isCurrentlyExpanded = isExpanded,
            directionalDragPx = totalDirectionalDrag,
            directionalVelocityPxPerSec = directionalVelocity,
            distanceThresholdPx = distanceThresholdPx,
            velocityThresholdPx = velocityThresholdPx,
          )
        if (target != isExpanded) {
          onExpandedChange(target)
        }
      }
    }
  }
}

private class ActiveFlingTargetRef(var value: DrawerValue? = null)

internal val LocalIsFloatingPane = compositionLocalOf { false }
internal val LocalFloatingPaneBottomBarPadding = compositionLocalOf { 16.dp }
internal val FoldablePaneOuterHorizontalPadding = 8.dp
internal val FoldablePaneOuterTopPadding = 4.dp
internal val FoldablePaneOuterBottomPadding = 8.dp
internal val FoldableApplePaneOuterBottomPadding = 20.dp
internal val FoldablePaneCenterGutter = 16.dp
internal val FoldableDrawerWidth = 340.dp
internal val FoldableDrawerGap = 12.dp
internal val InlineNavRailWidth = 80.dp
internal val InlineNavRailContentGap = 4.dp
internal val FoldablePaneCornerRadius = 24.dp
internal val FoldablePaneShape = SmoothRoundedCornerShape(FoldablePaneCornerRadius)
internal val floatingPaneOuterTopPadding: Dp
  get() = if (platform is Platform.Desktop) 8.dp else FoldablePaneOuterTopPadding
internal val floatingPaneOuterBottomPadding: Dp
  get() =
    if (platform is Platform.Apple) {
      FoldableApplePaneOuterBottomPadding
    } else {
      FoldablePaneOuterBottomPadding
    }
