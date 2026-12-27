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

import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.PaneScaffoldDirective
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.main.ui.MainDestination
import dev.sasikanth.rss.reader.main.ui.inlineNavigationTransitionAlphas
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen
import dev.sasikanth.rss.reader.settings.ui.SettingsSection
import dev.sasikanth.rss.reader.ui.solarizedColorScheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
class ListDetailPaneDirectiveTest {

  private val hingeBounds = listOf(Rect(left = 530f, top = 0f, right = 550f, bottom = 1000f))

  private val twoPaneBaseDirective =
    PaneScaffoldDirective(
      maxHorizontalPartitions = 2,
      horizontalPartitionSpacerSize = 24.dp,
      maxVerticalPartitions = 1,
      verticalPartitionSpacerSize = 0.dp,
      defaultPanePreferredWidth = 360.dp,
      excludedBounds = hingeBounds,
    )

  @Test
  fun calculateReaderPaneScaffoldDirective_whenExpanded_switchesToSingleFullWidthPane() {
    val result =
      calculateReaderPaneScaffoldDirective(
        baseDirective = twoPaneBaseDirective,
        windowWidth = 900.dp,
        listPaneWidth = 420.dp,
        minReaderPaneWidth = 360.dp,
        isReaderExpanded = true,
      )

    assertEquals(1, result.maxHorizontalPartitions)
    assertEquals(0.dp, result.horizontalPartitionSpacerSize)
    assertTrue(result.excludedBounds.isEmpty())
  }

  @Test
  fun calculateReaderPaneScaffoldDirective_whenCollapsedAndWideEnough_keepsBaseDirective() {
    val result =
      calculateReaderPaneScaffoldDirective(
        baseDirective = twoPaneBaseDirective,
        windowWidth = 900.dp,
        listPaneWidth = 420.dp,
        minReaderPaneWidth = 360.dp,
        isReaderExpanded = false,
      )

    assertEquals(twoPaneBaseDirective, result)
    assertEquals(2, result.maxHorizontalPartitions)
    assertEquals(24.dp, result.horizontalPartitionSpacerSize)
    assertEquals(hingeBounds, result.excludedBounds)
  }

  @Test
  fun calculateReaderPaneScaffoldDirective_whenTooNarrowForTwoPanes_usesSinglePartition() {
    val result =
      calculateReaderPaneScaffoldDirective(
        baseDirective = twoPaneBaseDirective,
        windowWidth = 780.dp,
        listPaneWidth = 420.dp,
        minReaderPaneWidth = 360.dp,
        isReaderExpanded = false,
      )

    assertEquals(1, result.maxHorizontalPartitions)
  }

  @Test
  fun shouldUseListDetailForSinglePane_returnsFalseForCompactNonDesktop() {
    assertFalse(
      shouldUseListDetailForSinglePane(
        isDesktop = false,
        isSplitCapableWindow = false,
        isReaderExpanded = false,
      )
    )
  }

  @Test
  fun shouldUseListDetailForSinglePane_returnsTrueForSplitCapableWindowCollapsedOrExpanded() {
    assertTrue(
      shouldUseListDetailForSinglePane(
        isDesktop = false,
        isSplitCapableWindow = true,
        isReaderExpanded = false,
      )
    )
    assertTrue(
      shouldUseListDetailForSinglePane(
        isDesktop = false,
        isSplitCapableWindow = true,
        isReaderExpanded = true,
      )
    )
  }

  @Test
  fun shouldUseListDetailForSinglePane_returnsTrueForDesktopEvenWhenNarrow() {
    assertTrue(
      shouldUseListDetailForSinglePane(
        isDesktop = true,
        isSplitCapableWindow = false,
        isReaderExpanded = false,
      )
    )
  }

  @Test
  fun shouldUseListDetailForSinglePane_returnsTrueWhenReaderExpandedAndFalseWhenReturnedToCompact() {
    assertTrue(
      shouldUseListDetailForSinglePane(
        isDesktop = false,
        isSplitCapableWindow = false,
        isReaderExpanded = true,
      )
    )
    assertFalse(
      shouldUseListDetailForSinglePane(
        isDesktop = false,
        isSplitCapableWindow = false,
        isReaderExpanded = false,
      )
    )
  }

  @Test
  fun calculateReaderPaneScaffoldDirective_whenForceSinglePane_switchesToSingleFullWidthPane() {
    val result =
      calculateReaderPaneScaffoldDirective(
        baseDirective = twoPaneBaseDirective,
        windowWidth = 900.dp,
        listPaneWidth = 420.dp,
        minReaderPaneWidth = 360.dp,
        isReaderExpanded = false,
        forceSinglePane = true,
      )

    assertEquals(1, result.maxHorizontalPartitions)
    assertEquals(0.dp, result.horizontalPartitionSpacerSize)
    assertTrue(result.excludedBounds.isEmpty())
  }

  @Test
  fun calculateReaderPaneScaffoldDirective_whenTwoPaneWithCustomSpacer_appliesSpacer() {
    val result =
      calculateReaderPaneScaffoldDirective(
        baseDirective = twoPaneBaseDirective,
        windowWidth = 900.dp,
        listPaneWidth = 420.dp,
        minReaderPaneWidth = 360.dp,
        isReaderExpanded = false,
        forceSinglePane = false,
        partitionSpacerSize = 16.dp,
      )

    assertEquals(2, result.maxHorizontalPartitions)
    assertEquals(16.dp, result.horizontalPartitionSpacerSize)
    assertEquals(hingeBounds, result.excludedBounds)
  }

  @Test
  fun shouldForceSinglePaneOnFoldable_handlesDestinationsAndAvailability() {
    assertFalse(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Home,
        homePostsAvailability = PaneContentAvailability.HasPosts,
        bookmarksAvailability = PaneContentAvailability.Empty,
        hasSearchReaderOnBackStack = false,
        showReaderView = true,
      )
    )
    assertFalse(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Home,
        homePostsAvailability = PaneContentAvailability.Loading,
        bookmarksAvailability = PaneContentAvailability.Empty,
        hasSearchReaderOnBackStack = false,
        showReaderView = true,
      )
    )
    assertTrue(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Home,
        homePostsAvailability = PaneContentAvailability.Empty,
        bookmarksAvailability = PaneContentAvailability.HasPosts,
        hasSearchReaderOnBackStack = false,
        showReaderView = true,
      )
    )
    assertFalse(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Bookmarks,
        homePostsAvailability = PaneContentAvailability.Empty,
        bookmarksAvailability = PaneContentAvailability.HasPosts,
        hasSearchReaderOnBackStack = false,
        showReaderView = true,
      )
    )
    assertTrue(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Bookmarks,
        homePostsAvailability = PaneContentAvailability.HasPosts,
        bookmarksAvailability = PaneContentAvailability.Empty,
        hasSearchReaderOnBackStack = false,
        showReaderView = true,
      )
    )
    assertTrue(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Search,
        homePostsAvailability = PaneContentAvailability.HasPosts,
        bookmarksAvailability = PaneContentAvailability.HasPosts,
        hasSearchReaderOnBackStack = false,
        showReaderView = true,
      )
    )
    assertFalse(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Search,
        homePostsAvailability = PaneContentAvailability.HasPosts,
        bookmarksAvailability = PaneContentAvailability.HasPosts,
        hasSearchReaderOnBackStack = true,
        showReaderView = true,
      )
    )
    assertFalse(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Settings,
        homePostsAvailability = PaneContentAvailability.HasPosts,
        bookmarksAvailability = PaneContentAvailability.HasPosts,
        hasSearchReaderOnBackStack = true,
        showReaderView = true,
      )
    )
    assertFalse(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Settings,
        homePostsAvailability = PaneContentAvailability.Empty,
        bookmarksAvailability = PaneContentAvailability.Empty,
        hasSearchReaderOnBackStack = false,
        showReaderView = false,
      )
    )
    assertTrue(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Discovery,
        homePostsAvailability = PaneContentAvailability.HasPosts,
        bookmarksAvailability = PaneContentAvailability.HasPosts,
        hasSearchReaderOnBackStack = true,
        showReaderView = true,
      )
    )
    assertTrue(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Insights,
        homePostsAvailability = PaneContentAvailability.HasPosts,
        bookmarksAvailability = PaneContentAvailability.HasPosts,
        hasSearchReaderOnBackStack = true,
        showReaderView = true,
      )
    )
    assertTrue(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Home,
        homePostsAvailability = PaneContentAvailability.HasPosts,
        bookmarksAvailability = PaneContentAvailability.HasPosts,
        hasSearchReaderOnBackStack = true,
        showReaderView = false,
      )
    )
    assertFalse(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Home,
        homePostsAvailability = PaneContentAvailability.Empty,
        bookmarksAvailability = PaneContentAvailability.Empty,
        hasSearchReaderOnBackStack = false,
        showReaderView = true,
        hasSettingsDetailOnBackStack = true,
      )
    )
  }

  @Test
  fun settingsDetailRouteHelpers_classifyAndMapAllRoutes() {
    val primaryRoutes =
      listOf(
        Screen.SettingsAppearance to SettingsSection.Appearance,
        Screen.SettingsBehavior to SettingsSection.Behavior,
        Screen.SettingsServices to SettingsSection.Services,
        Screen.SettingsData to SettingsSection.Data,
        Screen.SettingsAppInfo to SettingsSection.AppInfo,
        Screen.SettingsDebug to SettingsSection.Debug,
      )

    primaryRoutes.forEach { (route, expectedSection) ->
      assertTrue(route.isPrimarySettingsDetailRoute())
      assertTrue(route.isSettingsDetailRoute())
      assertEquals(expectedSection, route.toSettingsSection())
    }

    assertFalse(Screen.BlockedWords().isPrimarySettingsDetailRoute())
    assertTrue(Screen.BlockedWords().isSettingsDetailRoute())
    assertEquals(SettingsSection.Behavior, Screen.BlockedWords().toSettingsSection())

    val nonSettingsRoutes = listOf(Screen.Main(), Screen.Discovery(), Screen.AddFeed, null)
    nonSettingsRoutes.forEach { route ->
      assertFalse(route.isPrimarySettingsDetailRoute())
      assertFalse(route.isSettingsDetailRoute())
      assertNull(route.toSettingsSection())
    }
  }

  @Test
  fun resolveReaderNavIcon_handlesCompactTwoPaneExpandedAndSearch() {
    val searchFromScreen = FromScreen.Search("kotlin", SearchSortOrder.Newest)

    listOf(FromScreen.Home, FromScreen.Bookmarks, searchFromScreen).forEach { fromScreen ->
      assertEquals(
        ReaderNavIcon.Back,
        resolveReaderNavIcon(
          isSplitCapableWindow = false,
          twoPaneActive = false,
          isReaderPaneExpanded = false,
          fromScreen = fromScreen,
        ),
      )
    }

    listOf(FromScreen.Home, FromScreen.Bookmarks).forEach { fromScreen ->
      assertEquals(
        ReaderNavIcon.None,
        resolveReaderNavIcon(
          isSplitCapableWindow = true,
          twoPaneActive = true,
          isReaderPaneExpanded = false,
          fromScreen = fromScreen,
        ),
      )
      assertEquals(
        ReaderNavIcon.None,
        resolveReaderNavIcon(
          isSplitCapableWindow = true,
          twoPaneActive = false,
          isReaderPaneExpanded = true,
          fromScreen = fromScreen,
        ),
      )
      assertEquals(
        ReaderNavIcon.Close,
        resolveReaderNavIcon(
          isSplitCapableWindow = true,
          twoPaneActive = false,
          isReaderPaneExpanded = false,
          fromScreen = fromScreen,
        ),
      )
    }

    assertEquals(
      ReaderNavIcon.Close,
      resolveReaderNavIcon(
        isSplitCapableWindow = true,
        twoPaneActive = true,
        isReaderPaneExpanded = false,
        fromScreen = searchFromScreen,
      ),
    )
    assertEquals(
      ReaderNavIcon.Close,
      resolveReaderNavIcon(
        isSplitCapableWindow = true,
        twoPaneActive = false,
        isReaderPaneExpanded = true,
        fromScreen = searchFromScreen,
      ),
    )
  }

  @Test
  fun calculateDefaultListPaneContentWidth_scalesAndClampsWithoutInlineNavigation() {
    assertEquals(
      420.dp,
      calculateDefaultListPaneContentWidth(usableWindowWidth = 840.dp, hasInlineNavigation = true),
    )
    assertEquals(
      420.dp,
      calculateDefaultListPaneContentWidth(usableWindowWidth = 1050.dp, hasInlineNavigation = true),
    )
    assertEquals(
      360.dp,
      calculateDefaultListPaneContentWidth(usableWindowWidth = 760.dp, hasInlineNavigation = false),
    )
    assertEquals(
      (840.dp * 0.43f),
      calculateDefaultListPaneContentWidth(usableWindowWidth = 840.dp, hasInlineNavigation = false),
    )
    assertEquals(
      (870.dp * 0.43f),
      calculateDefaultListPaneContentWidth(usableWindowWidth = 870.dp, hasInlineNavigation = false),
    )
    assertEquals(
      420.dp,
      calculateDefaultListPaneContentWidth(usableWindowWidth = 1050.dp, hasInlineNavigation = false),
    )
  }

  @Test
  fun calculateListPaneWidthRange_accountsForAsymmetricHorizontalInsets() {
    val zeroInsetRange =
      calculateListPaneWidthRange(
        windowWidth = 960.dp,
        startSystemInset = 0.dp,
        endSystemInset = 0.dp,
        navigationPaneWidth = 0.dp,
        partitionSpacerSize = 16.dp,
        minListPaneContentWidth = 320.dp,
        minReaderPaneWidth = 360.dp,
      )
    assertEquals(320.dp, zeroInsetRange.start)
    assertEquals(584.dp, zeroInsetRange.endInclusive)

    val endInsetRange =
      calculateListPaneWidthRange(
        windowWidth = 960.dp,
        startSystemInset = 0.dp,
        endSystemInset = 90.dp,
        navigationPaneWidth = 0.dp,
        partitionSpacerSize = 16.dp,
        minListPaneContentWidth = 320.dp,
        minReaderPaneWidth = 360.dp,
      )
    assertEquals(320.dp, endInsetRange.start)
    assertEquals(494.dp, endInsetRange.endInclusive)

    val startInsetRange =
      calculateListPaneWidthRange(
        windowWidth = 960.dp,
        startSystemInset = 90.dp,
        endSystemInset = 0.dp,
        navigationPaneWidth = 0.dp,
        partitionSpacerSize = 16.dp,
        minListPaneContentWidth = 320.dp,
        minReaderPaneWidth = 360.dp,
      )
    assertEquals(410.dp, startInsetRange.start)
    assertEquals(584.dp, startInsetRange.endInclusive)
  }

  @Test
  fun calculateFloatingPaneBottomBarPadding_adjustsForAppleBottomSafeArea() {
    assertEquals(
      20.dp,
      calculateFloatingPaneBottomBarPadding(
        isApplePlatform = true,
        rawBottomSystemInset = 40.dp,
        outerBottomPadding = 20.dp,
      ),
    )
    assertEquals(
      16.dp,
      calculateFloatingPaneBottomBarPadding(
        isApplePlatform = true,
        rawBottomSystemInset = 34.dp,
        outerBottomPadding = 20.dp,
      ),
    )
    assertEquals(
      16.dp,
      calculateFloatingPaneBottomBarPadding(
        isApplePlatform = true,
        rawBottomSystemInset = 0.dp,
        outerBottomPadding = 20.dp,
      ),
    )
    assertEquals(
      16.dp,
      calculateFloatingPaneBottomBarPadding(
        isApplePlatform = false,
        rawBottomSystemInset = 48.dp,
        outerBottomPadding = 8.dp,
      ),
    )
  }

  @Test
  fun isBottomSheetOverlay_matchesSheetRoutesOnly() {
    val sheetRoutes =
      listOf(Modals.FeedInfo("feed-1"), Modals.GroupSelection(listOf("group-1")), Screen.AddFeed)
    sheetRoutes.forEach { route -> assertTrue(route.isBottomSheetOverlay()) }

    val nonSheetRoutes =
      listOf(
        Screen.Main(),
        Screen.Reader(ReaderScreenArgs(postIndex = 0, postId = "p1", fromScreen = FromScreen.Home)),
        Screen.SettingsAppearance,
        Screen.Paywall,
        Screen.ImageViewer(imageUrl = "https://example.com/image.png"),
        Screen.Discovery(),
        null,
      )
    nonSheetRoutes.forEach { route -> assertFalse(route.isBottomSheetOverlay()) }
  }

  @Test
  fun isFloatingDeckHostBackStack_preservesDrawerBehindBottomSheets() {
    val reader =
      Screen.Reader(ReaderScreenArgs(postIndex = 0, postId = "p1", fromScreen = FromScreen.Home))

    assertTrue(isFloatingDeckHostBackStack(listOf(Screen.Main())))
    assertTrue(isFloatingDeckHostBackStack(listOf(Screen.Main(), Modals.FeedInfo("feed-1"))))
    assertTrue(isFloatingDeckHostBackStack(listOf(Screen.Main(), Modals.GroupSelection())))
    assertTrue(isFloatingDeckHostBackStack(listOf(Screen.Main(), Screen.AddFeed)))
    assertTrue(
      isFloatingDeckHostBackStack(listOf(Screen.Main(), reader, Modals.FeedInfo("feed-1")))
    )
    assertTrue(
      isFloatingDeckHostBackStack(
        listOf(Screen.Main(), Screen.SettingsAppearance, Modals.GroupSelection())
      )
    )
    assertTrue(
      isFloatingDeckHostBackStack(listOf(Screen.Main(), Screen.AddFeed, Modals.GroupSelection()))
    )

    assertFalse(isFloatingDeckHostBackStack(emptyList()))
    assertFalse(isFloatingDeckHostBackStack(listOf(Screen.Onboarding)))
    assertFalse(isFloatingDeckHostBackStack(listOf(Screen.Main(), Screen.Paywall)))
    assertFalse(
      isFloatingDeckHostBackStack(
        listOf(Screen.Main(), reader, Screen.ImageViewer(imageUrl = "https://example.com/a.png"))
      )
    )
    assertFalse(
      isFloatingDeckHostBackStack(listOf(Screen.Main(), Screen.Discovery(), Modals.FeedInfo("f1")))
    )
  }

  @Test
  fun inlineNavigationPaneWidth_accountsForFloatingPaneMarginsOnlyWhenExpanded() {
    assertEquals(
      80.dp,
      inlineNavigationPaneWidth(isSideNavigationExpanded = false, hasFloatingPane = true),
    )
    assertEquals(
      80.dp,
      inlineNavigationPaneWidth(isSideNavigationExpanded = false, hasFloatingPane = false),
    )
    assertEquals(
      340.dp,
      inlineNavigationPaneWidth(isSideNavigationExpanded = true, hasFloatingPane = false),
    )
    val expandedFloatingWidth =
      inlineNavigationPaneWidth(isSideNavigationExpanded = true, hasFloatingPane = true)
    assertEquals(356.dp, expandedFloatingWidth)

    val directiveAtLargeLowerBound =
      calculateReaderPaneScaffoldDirective(
        baseDirective = twoPaneBaseDirective,
        windowWidth = 1200.dp,
        listPaneWidth = expandedFloatingWidth + 420.dp,
        minReaderPaneWidth = 360.dp,
        isReaderExpanded = false,
        partitionSpacerSize = FoldablePaneCenterGutter,
      )
    assertEquals(2, directiveAtLargeLowerBound.maxHorizontalPartitions)
  }

  @Test
  fun resolveFoldableDrawerFlingTarget_handlesVelocityThresholdsAndRestPositions() {
    val shiftPx = 1000f
    val velocityThreshold = 300f

    // Fast flicks override positional thresholds
    assertTrue(
      resolveFoldableDrawerFlingTarget(
        currentOffset = 50f,
        shiftPx = shiftPx,
        velocity = velocityThreshold,
        velocityThresholdPx = velocityThreshold,
        isCurrentlyOpen = false,
      )
    )
    assertFalse(
      resolveFoldableDrawerFlingTarget(
        currentOffset = 950f,
        shiftPx = shiftPx,
        velocity = -velocityThreshold,
        velocityThresholdPx = velocityThreshold,
        isCurrentlyOpen = true,
      )
    )

    // Slow release from closed opens at >= 35%
    assertFalse(
      resolveFoldableDrawerFlingTarget(
        currentOffset = 349f,
        shiftPx = shiftPx,
        velocity = 0f,
        velocityThresholdPx = velocityThreshold,
        isCurrentlyOpen = false,
      )
    )
    assertTrue(
      resolveFoldableDrawerFlingTarget(
        currentOffset = 350f,
        shiftPx = shiftPx,
        velocity = 0f,
        velocityThresholdPx = velocityThreshold,
        isCurrentlyOpen = false,
      )
    )

    // Slow release from open closes once dragged >= 35% toward closed (<= 65% remaining)
    assertTrue(
      resolveFoldableDrawerFlingTarget(
        currentOffset = 651f,
        shiftPx = shiftPx,
        velocity = 0f,
        velocityThresholdPx = velocityThreshold,
        isCurrentlyOpen = true,
      )
    )
    assertFalse(
      resolveFoldableDrawerFlingTarget(
        currentOffset = 650f,
        shiftPx = shiftPx,
        velocity = 0f,
        velocityThresholdPx = velocityThreshold,
        isCurrentlyOpen = true,
      )
    )

    // Non-positive shift always stays closed
    assertFalse(
      resolveFoldableDrawerFlingTarget(
        currentOffset = 100f,
        shiftPx = 0f,
        velocity = 500f,
        velocityThresholdPx = velocityThreshold,
        isCurrentlyOpen = false,
      )
    )
  }

  @Test
  fun resolveInlineNavigationSwipeTarget_handlesDistanceVelocityAndDirection() {
    val distanceThreshold = 100f
    val velocityThreshold = 400f

    // Expand from collapsed by distance or velocity
    assertTrue(
      resolveInlineNavigationSwipeTarget(
        isCurrentlyExpanded = false,
        directionalDragPx = 100f,
        directionalVelocityPxPerSec = 0f,
        distanceThresholdPx = distanceThreshold,
        velocityThresholdPx = velocityThreshold,
      )
    )
    assertTrue(
      resolveInlineNavigationSwipeTarget(
        isCurrentlyExpanded = false,
        directionalDragPx = 20f,
        directionalVelocityPxPerSec = 400f,
        distanceThresholdPx = distanceThreshold,
        velocityThresholdPx = velocityThreshold,
      )
    )
    // Short or opposite-direction swipe keeps collapsed
    assertFalse(
      resolveInlineNavigationSwipeTarget(
        isCurrentlyExpanded = false,
        directionalDragPx = 99f,
        directionalVelocityPxPerSec = 100f,
        distanceThresholdPx = distanceThreshold,
        velocityThresholdPx = velocityThreshold,
      )
    )
    assertFalse(
      resolveInlineNavigationSwipeTarget(
        isCurrentlyExpanded = false,
        directionalDragPx = -200f,
        directionalVelocityPxPerSec = -800f,
        distanceThresholdPx = distanceThreshold,
        velocityThresholdPx = velocityThreshold,
      )
    )

    // Collapse from expanded by distance or velocity
    assertFalse(
      resolveInlineNavigationSwipeTarget(
        isCurrentlyExpanded = true,
        directionalDragPx = -100f,
        directionalVelocityPxPerSec = 0f,
        distanceThresholdPx = distanceThreshold,
        velocityThresholdPx = velocityThreshold,
      )
    )
    assertFalse(
      resolveInlineNavigationSwipeTarget(
        isCurrentlyExpanded = true,
        directionalDragPx = -20f,
        directionalVelocityPxPerSec = -400f,
        distanceThresholdPx = distanceThreshold,
        velocityThresholdPx = velocityThreshold,
      )
    )
    // Short or opposite-direction swipe keeps expanded
    assertTrue(
      resolveInlineNavigationSwipeTarget(
        isCurrentlyExpanded = true,
        directionalDragPx = -99f,
        directionalVelocityPxPerSec = -100f,
        distanceThresholdPx = distanceThreshold,
        velocityThresholdPx = velocityThreshold,
      )
    )
    assertTrue(
      resolveInlineNavigationSwipeTarget(
        isCurrentlyExpanded = true,
        directionalDragPx = 200f,
        directionalVelocityPxPerSec = 800f,
        distanceThresholdPx = distanceThreshold,
        velocityThresholdPx = velocityThreshold,
      )
    )
  }

  @Test
  fun inlineNavigationTransitionAlphas_separatesCollapsedAndExpandedPhases() {
    val collapsed = inlineNavigationTransitionAlphas(0f)
    assertEquals(1f, collapsed.collapsedAlpha)
    assertEquals(0f, collapsed.expandedContentAlpha)

    val expanded = inlineNavigationTransitionAlphas(1f)
    assertEquals(0f, expanded.collapsedAlpha)
    assertEquals(1f, expanded.expandedContentAlpha)

    assertEquals(collapsed, inlineNavigationTransitionAlphas(-0.2f))
    assertEquals(expanded, inlineNavigationTransitionAlphas(1.2f))

    var prevCollapsed = 1f
    var prevContent = 0f
    for (step in 0..100) {
      val alphas = inlineNavigationTransitionAlphas(step / 100f)
      assertTrue(alphas.collapsedAlpha <= prevCollapsed + 1e-6f)
      assertTrue(alphas.expandedContentAlpha >= prevContent - 1e-6f)
      assertTrue(minOf(alphas.collapsedAlpha, alphas.expandedContentAlpha) < 0.2f)
      prevCollapsed = alphas.collapsedAlpha
      prevContent = alphas.expandedContentAlpha
    }
  }

  @Test
  fun foldableCanvasColor_usesSurfaceContainerHighInLightAndBackdropInDarkAndAmoled() {
    val lightScheme = solarizedColorScheme(isDark = false)
    assertEquals(
      lightScheme.surfaceContainerHigh,
      foldableCanvasColor(colorScheme = lightScheme, isDarkTheme = false),
    )

    val darkScheme = solarizedColorScheme(isDark = true)
    assertEquals(
      darkScheme.backdrop,
      foldableCanvasColor(colorScheme = darkScheme, isDarkTheme = true),
    )

    val amoledScheme = darkScheme.copy().apply { updateFrom(darkScheme.toValues(), amoled = true) }
    assertEquals(Color.Black, foldableCanvasColor(colorScheme = amoledScheme, isDarkTheme = true))
  }

  @Test
  fun highlightsDestinationSupportsTwoPaneLayoutWhenPopulated() {
    assertTrue(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Highlights,
        homePostsAvailability = PaneContentAvailability.HasPosts,
        bookmarksAvailability = PaneContentAvailability.HasPosts,
        highlightsAvailability = PaneContentAvailability.Empty,
        hasSearchReaderOnBackStack = false,
        showReaderView = true,
      )
    )
    assertFalse(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Highlights,
        homePostsAvailability = PaneContentAvailability.Empty,
        bookmarksAvailability = PaneContentAvailability.Empty,
        highlightsAvailability = PaneContentAvailability.HasPosts,
        hasSearchReaderOnBackStack = false,
        showReaderView = true,
      )
    )
    assertTrue(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Highlights,
        homePostsAvailability = PaneContentAvailability.HasPosts,
        bookmarksAvailability = PaneContentAvailability.HasPosts,
        highlightsAvailability = PaneContentAvailability.HasPosts,
        hasSearchReaderOnBackStack = false,
        showReaderView = false,
      )
    )
  }

  @Test
  fun downloadsDestinationAndSettingsRoutesBehaveCorrectlyInTwoPaneLayout() {
    assertTrue(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Downloads,
        homePostsAvailability = PaneContentAvailability.HasPosts,
        bookmarksAvailability = PaneContentAvailability.HasPosts,
        downloadsAvailability = PaneContentAvailability.Empty,
        hasSearchReaderOnBackStack = false,
        showReaderView = true,
      )
    )
    assertFalse(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Downloads,
        homePostsAvailability = PaneContentAvailability.Empty,
        bookmarksAvailability = PaneContentAvailability.Empty,
        downloadsAvailability = PaneContentAvailability.HasPosts,
        hasSearchReaderOnBackStack = false,
        showReaderView = true,
      )
    )
    assertTrue(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Downloads,
        homePostsAvailability = PaneContentAvailability.HasPosts,
        bookmarksAvailability = PaneContentAvailability.HasPosts,
        downloadsAvailability = PaneContentAvailability.HasPosts,
        hasSearchReaderOnBackStack = false,
        showReaderView = false,
      )
    )

    assertTrue(Screen.Downloads.isSettingsDetailRoute())
    assertEquals(SettingsSection.Data, Screen.Downloads.toSettingsSection())
    assertEquals(
      ReaderNavIcon.Back,
      resolveReaderNavIcon(
        isSplitCapableWindow = true,
        twoPaneActive = true,
        isReaderPaneExpanded = false,
        fromScreen = FromScreen.Downloads,
        hasSettingsDetailParent = true,
      ),
    )
  }

  @Test
  fun resolvePaneContentAvailability_keepsEmptyDuringTransientLoading() {
    assertEquals(
      PaneContentAvailability.Empty,
      resolvePaneContentAvailability(
        previous = PaneContentAvailability.Empty,
        next = PaneContentAvailability.Loading,
      ),
    )
    assertEquals(
      PaneContentAvailability.HasPosts,
      resolvePaneContentAvailability(
        previous = PaneContentAvailability.Empty,
        next = PaneContentAvailability.HasPosts,
      ),
    )
    assertEquals(
      PaneContentAvailability.Empty,
      resolvePaneContentAvailability(
        previous = PaneContentAvailability.Empty,
        next = PaneContentAvailability.Empty,
      ),
    )
    assertEquals(
      PaneContentAvailability.Loading,
      resolvePaneContentAvailability(
        previous = PaneContentAvailability.HasPosts,
        next = PaneContentAvailability.Loading,
      ),
    )
    assertEquals(
      PaneContentAvailability.Empty,
      resolvePaneContentAvailability(
        previous = PaneContentAvailability.HasPosts,
        next = PaneContentAvailability.Empty,
      ),
    )
    assertEquals(
      PaneContentAvailability.Empty,
      resolvePaneContentAvailability(
        previous = PaneContentAvailability.Loading,
        next = PaneContentAvailability.Empty,
      ),
    )
    assertEquals(
      PaneContentAvailability.HasPosts,
      resolvePaneContentAvailability(
        previous = PaneContentAvailability.Loading,
        next = PaneContentAvailability.HasPosts,
      ),
    )
  }

  @Test
  fun foldablePaneHostState_preservesSinglePaneOnEmptyReloadUntilPostsArrive() {
    val hostState = FoldablePaneHostState()

    hostState.updateHomePostsAvailability(PaneContentAvailability.Empty)
    assertTrue(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Home,
        homePostsAvailability = hostState.homePostsAvailability,
        bookmarksAvailability = hostState.bookmarksAvailability,
        downloadsAvailability = hostState.downloadsAvailability,
        hasSearchReaderOnBackStack = false,
        showReaderView = true,
      )
    )
    hostState.updateHomePostsAvailability(PaneContentAvailability.Loading)
    assertEquals(PaneContentAvailability.Empty, hostState.homePostsAvailability)
    assertTrue(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Home,
        homePostsAvailability = hostState.homePostsAvailability,
        bookmarksAvailability = hostState.bookmarksAvailability,
        downloadsAvailability = hostState.downloadsAvailability,
        hasSearchReaderOnBackStack = false,
        showReaderView = true,
      )
    )
    hostState.updateHomePostsAvailability(PaneContentAvailability.HasPosts)
    assertFalse(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Home,
        homePostsAvailability = hostState.homePostsAvailability,
        bookmarksAvailability = hostState.bookmarksAvailability,
        downloadsAvailability = hostState.downloadsAvailability,
        hasSearchReaderOnBackStack = false,
        showReaderView = true,
      )
    )

    hostState.updateBookmarksAvailability(PaneContentAvailability.Empty)
    hostState.updateBookmarksAvailability(PaneContentAvailability.Loading)
    assertEquals(PaneContentAvailability.Empty, hostState.bookmarksAvailability)
    assertTrue(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Bookmarks,
        homePostsAvailability = hostState.homePostsAvailability,
        bookmarksAvailability = hostState.bookmarksAvailability,
        downloadsAvailability = hostState.downloadsAvailability,
        hasSearchReaderOnBackStack = false,
        showReaderView = true,
      )
    )
    hostState.updateBookmarksAvailability(PaneContentAvailability.HasPosts)
    assertFalse(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Bookmarks,
        homePostsAvailability = hostState.homePostsAvailability,
        bookmarksAvailability = hostState.bookmarksAvailability,
        downloadsAvailability = hostState.downloadsAvailability,
        hasSearchReaderOnBackStack = false,
        showReaderView = true,
      )
    )

    hostState.updateDownloadsAvailability(PaneContentAvailability.Empty)
    hostState.updateDownloadsAvailability(PaneContentAvailability.Loading)
    assertEquals(PaneContentAvailability.Empty, hostState.downloadsAvailability)
    assertTrue(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Downloads,
        homePostsAvailability = hostState.homePostsAvailability,
        bookmarksAvailability = hostState.bookmarksAvailability,
        downloadsAvailability = hostState.downloadsAvailability,
        hasSearchReaderOnBackStack = false,
        showReaderView = true,
      )
    )
    hostState.updateDownloadsAvailability(PaneContentAvailability.HasPosts)
    assertFalse(
      shouldForceSinglePaneOnFoldable(
        selectedDestination = MainDestination.Downloads,
        homePostsAvailability = hostState.homePostsAvailability,
        bookmarksAvailability = hostState.bookmarksAvailability,
        downloadsAvailability = hostState.downloadsAvailability,
        hasSearchReaderOnBackStack = false,
        showReaderView = true,
      )
    )
  }

  @Test
  fun unreadWidgetReaderKeepsTwoPaneActiveAcrossDestinations() {
    listOf(MainDestination.Discovery, MainDestination.Search, MainDestination.Home).forEach {
      destination ->
      assertFalse(
        shouldForceSinglePaneOnFoldable(
          selectedDestination = destination,
          homePostsAvailability = PaneContentAvailability.Empty,
          bookmarksAvailability = PaneContentAvailability.Empty,
          hasSearchReaderOnBackStack = false,
          showReaderView = true,
          hasUnreadWidgetReaderOnBackStack = true,
        )
      )
    }
  }

  @Test
  fun calculateAnimatedFirstPaneWidthPx_keepsListPaneContentWidthConstantAcrossDrawerAnimation() {
    val density = Density(density = 2f)
    val collapsedWidth =
      inlineNavigationPaneWidth(isSideNavigationExpanded = false, hasFloatingPane = true)
    val expandedWidth =
      inlineNavigationPaneWidth(isSideNavigationExpanded = true, hasFloatingPane = true)
    val listPaneContentWidth = 420.dp
    val minListPaneContentWidth = 320.dp
    val minReaderPaneWidth = 360.dp

    listOf(1200.dp, 1280.dp).forEach { windowWidth ->
      val contentWidthPx = with(density) { listPaneContentWidth.roundToPx() }
      for (step in 0..100) {
        val progress = step / 100f
        val navWidth = lerp(collapsedWidth, expandedWidth, progress)
        val limitsDp =
          calculateListPaneWidthRange(
            windowWidth = windowWidth,
            startSystemInset = 0.dp,
            endSystemInset = 0.dp,
            navigationPaneWidth = navWidth,
            partitionSpacerSize = FoldablePaneCenterGutter,
            minListPaneContentWidth = minListPaneContentWidth,
            minReaderPaneWidth = minReaderPaneWidth,
          )
        val drawerSlotWidthPx = with(density) { navWidth.roundToPx() }
        val minFirstPaneWidthPx = with(density) { limitsDp.start.roundToPx() }
        val maxFirstPaneWidthPx =
          with(density) { limitsDp.endInclusive.roundToPx() }.coerceAtLeast(minFirstPaneWidthPx)

        val firstPaneWidthPx =
          calculateAnimatedFirstPaneWidthPx(
            drawerSlotWidthPx = drawerSlotWidthPx,
            listPaneContentWidthPx = contentWidthPx,
            minFirstPaneWidthPx = minFirstPaneWidthPx,
            maxFirstPaneWidthPx = maxFirstPaneWidthPx,
          )
        assertEquals(
          contentWidthPx,
          firstPaneWidthPx - drawerSlotWidthPx,
          "Expected constant list pane content width at windowWidth=$windowWidth progress=$progress",
        )
      }
    }
  }
}
