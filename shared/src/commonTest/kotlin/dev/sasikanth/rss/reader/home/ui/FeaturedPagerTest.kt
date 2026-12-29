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

package dev.sasikanth.rss.reader.home.ui

import dev.sasikanth.rss.reader.components.PagesState
import dev.sasikanth.rss.reader.core.model.local.FeaturedPostItem
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import kotlin.math.abs
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class FeaturedPagerTest {

  private fun assertFloatEquals(expected: Float, actual: Float, tolerance: Float = 1e-4f) {
    assertTrue(
      abs(expected - actual) <= tolerance,
      "Expected $expected (+/- $tolerance) but was $actual",
    )
  }

  private fun featuredItem(id: String): FeaturedPostItem =
    FeaturedPostItem(
      resolvedPost =
        ResolvedPost(
          id = id,
          sourceId = "source-1",
          title = "Title $id",
          description = "Description $id",
          imageUrl = null,
          audioUrl = null,
          date = Instant.fromEpochMilliseconds(0),
          createdAt = Instant.fromEpochMilliseconds(0),
          link = "https://example.com/$id",
          commentsLink = null,
          flags = emptySet(),
          feedName = "Feed",
          feedIcon = "",
          feedHomepageLink = "https://example.com",
          alwaysFetchFullArticle = false,
          showFeedFavIcon = true,
        ),
      seedColor = null,
    )

  @Test
  fun pageCountUsesVirtualCountOnlyWhenMoreThanOneItem() {
    assertEquals(0, featuredPagerPageCount(0))
    assertEquals(1, featuredPagerPageCount(1))
    assertEquals(FEATURED_PAGER_VIRTUAL_PAGE_COUNT, featuredPagerPageCount(2))
    assertEquals(FEATURED_PAGER_VIRTUAL_PAGE_COUNT, featuredPagerPageCount(6))
  }

  @Test
  fun actualIndexWrapsPositiveZeroAndNegativeVirtualPages() {
    assertEquals(-1, featuredActualIndex(0, 0))
    assertEquals(-1, featuredActualIndex(5, 0))
    assertEquals(0, featuredActualIndex(0, 1))
    assertEquals(0, featuredActualIndex(9, 1))
    assertEquals(0, featuredActualIndex(-3, 1))

    assertEquals(0, featuredActualIndex(0, 2))
    assertEquals(1, featuredActualIndex(1, 2))
    assertEquals(0, featuredActualIndex(2, 2))
    assertEquals(1, featuredActualIndex(-1, 2))
    assertEquals(0, featuredActualIndex(-2, 2))

    assertEquals(0, featuredActualIndex(6000, 6))
    assertEquals(5, featuredActualIndex(5999, 6))
    assertEquals(1, featuredActualIndex(6001, 6))
    assertEquals(5, featuredActualIndex(-1, 6))
    assertEquals(4, featuredActualIndex(-8, 6))
  }

  @Test
  fun initialPageIsCenteredAndAlignedToTargetActualIndex() {
    for (count in 0..7) {
      if (count <= 1) {
        assertEquals(0, featuredInitialPage(count, 0))
        assertTrue(isFeaturedVirtualPageCentered(0, count))
      } else {
        for (targetIndex in 0 until count) {
          val initialPage = featuredInitialPage(count, targetIndex)
          assertEquals(targetIndex, featuredActualIndex(initialPage, count))
          assertTrue(isFeaturedVirtualPageCentered(initialPage, count))
        }
        assertFalse(isFeaturedVirtualPageCentered(0, count))
        assertFalse(isFeaturedVirtualPageCentered(FEATURED_PAGER_VIRTUAL_PAGE_COUNT - 1, count))
      }
    }
  }

  @Test
  fun nearestVirtualPageChoosesShortestWrappedPath() {
    assertEquals(0, nearestFeaturedVirtualPage(6000, 0, 1))

    // Already at target
    assertEquals(6002, nearestFeaturedVirtualPage(6002, 2, 6))

    // Forward wrap: 5 -> 0
    assertEquals(6006, nearestFeaturedVirtualPage(6005, 0, 6))

    // Backward wrap: 0 -> 5
    assertEquals(5999, nearestFeaturedVirtualPage(6000, 5, 6))

    // Forward vs backward with 6 items
    assertEquals(6005, nearestFeaturedVirtualPage(6003, 5, 6))
    assertEquals(6001, nearestFeaturedVirtualPage(6003, 1, 6))

    // Uncentered jumps back to center
    val jumped = nearestFeaturedVirtualPage(0, 3, 6)
    assertTrue(isFeaturedVirtualPageCentered(jumped, 6))
    assertEquals(3, featuredActualIndex(jumped, 6))

    // 2-item carousel
    assertEquals(6001, nearestFeaturedVirtualPage(6000, 1, 2))
    assertEquals(6000, nearestFeaturedVirtualPage(6000, 0, 2))
  }

  @Test
  fun reanchorPreservesPostIdAndHandlesShrinkAndSingleItemTransitions() {
    val sixPosts = List(6) { featuredItem("p$it") }
    val shrunkWithKept = listOf(featuredItem("p0"), featuredItem("p4"), featuredItem("p5"))
    val shrunkWithoutKept = listOf(featuredItem("p0"), featuredItem("p1"))

    assertEquals(
      0,
      resolveReanchoredFeaturedActualIndex(
        previousCount = 0,
        previousActualIndex = 3,
        previousPostId = null,
        newFeaturedPosts = sixPosts,
      ),
    )
    assertEquals(
      0,
      resolveReanchoredFeaturedActualIndex(
        previousCount = 1,
        previousActualIndex = 0,
        previousPostId = "p0",
        newFeaturedPosts = sixPosts,
      ),
    )
    assertEquals(
      1,
      resolveReanchoredFeaturedActualIndex(
        previousCount = 6,
        previousActualIndex = 4,
        previousPostId = "p4",
        newFeaturedPosts = shrunkWithKept,
      ),
    )
    assertEquals(
      1,
      resolveReanchoredFeaturedActualIndex(
        previousCount = 6,
        previousActualIndex = 4,
        previousPostId = "p4",
        newFeaturedPosts = shrunkWithoutKept,
      ),
    )
    assertEquals(
      0,
      resolveReanchoredFeaturedActualIndex(
        previousCount = 6,
        previousActualIndex = 4,
        previousPostId = "p4",
        newFeaturedPosts = listOf(featuredItem("p4")),
      ),
    )
  }

  @Test
  fun loopingIndicatorPositionSweepsContinuouslyAcrossWrapBoundaries() {
    assertFloatEquals(0f, resolveLoopingIndicatorPosition(0, 0f, 1))
    assertFloatEquals(0f, resolveLoopingIndicatorPosition(0, 0.4f, 1))

    // Non-wrapping positions
    assertFloatEquals(0f, resolveLoopingIndicatorPosition(6000, 0f, 6))
    assertFloatEquals(2.4f, resolveLoopingIndicatorPosition(6002, 0.4f, 6))
    assertFloatEquals(2.6f, resolveLoopingIndicatorPosition(6003, -0.4f, 6))

    // Forward wrap: lastIndex (5) -> 0
    val forwardSteps =
      listOf(
        resolveLoopingIndicatorPosition(6005, 0f, 6),
        resolveLoopingIndicatorPosition(6005, 0.25f, 6),
        resolveLoopingIndicatorPosition(6005, 0.5f, 6),
        resolveLoopingIndicatorPosition(6006, -0.5f, 6),
        resolveLoopingIndicatorPosition(6006, -0.25f, 6),
        resolveLoopingIndicatorPosition(6006, 0f, 6),
      )
    assertFloatEquals(5f, forwardSteps[0])
    assertFloatEquals(2.5f, forwardSteps[2])
    assertFloatEquals(forwardSteps[2], forwardSteps[3])
    assertFloatEquals(0f, forwardSteps[5])
    for (i in 0 until forwardSteps.lastIndex) {
      assertTrue(forwardSteps[i] >= forwardSteps[i + 1])
    }

    // Backward wrap: 0 -> lastIndex (5)
    val backwardSteps =
      listOf(
        resolveLoopingIndicatorPosition(6000, 0f, 6),
        resolveLoopingIndicatorPosition(6000, -0.25f, 6),
        resolveLoopingIndicatorPosition(6000, -0.5f, 6),
        resolveLoopingIndicatorPosition(5999, 0.5f, 6),
        resolveLoopingIndicatorPosition(5999, 0.25f, 6),
        resolveLoopingIndicatorPosition(5999, 0f, 6),
      )
    assertFloatEquals(0f, backwardSteps[0])
    assertFloatEquals(2.5f, backwardSteps[2])
    assertFloatEquals(backwardSteps[2], backwardSteps[3])
    assertFloatEquals(5f, backwardSteps[5])
    for (i in 0 until backwardSteps.lastIndex) {
      assertTrue(backwardSteps[i] <= backwardSteps[i + 1])
    }

    // 2-item wrap and clamping
    assertFloatEquals(0.5f, resolveLoopingIndicatorPosition(6001, 0.5f, 2))
    assertFloatEquals(0.5f, resolveLoopingIndicatorPosition(6002, -0.5f, 2))
    assertFloatEquals(0.5f, resolveLoopingIndicatorPosition(6001, 0.9f, 2))
    assertFloatEquals(0.5f, resolveLoopingIndicatorPosition(6000, -0.9f, 2))

    // Verify compatibility with PagesState across a full wrap sweep
    val pagesState = PagesState(totalPages = 6, pagesOnScreen = 5)
    val sweepPositions =
      listOf(
        resolveLoopingIndicatorPosition(6005, 0f, 6),
        resolveLoopingIndicatorPosition(6005, 0.2f, 6),
        resolveLoopingIndicatorPosition(6005, 0.4f, 6),
        resolveLoopingIndicatorPosition(6006, -0.4f, 6),
        resolveLoopingIndicatorPosition(6006, -0.2f, 6),
        resolveLoopingIndicatorPosition(6006, 0f, 6),
      )
    sweepPositions.forEach { pos ->
      val selectedPage = floor(pos).toInt().coerceIn(0, 5)
      val offset = pos - selectedPage
      pagesState.recalculateState(selectedPage = selectedPage, offset = offset)
      for (dot in 0..5) {
        val alpha = pagesState.alpha(dot)
        val sizeRatio = pagesState.sizeRatio(dot)
        assertTrue(alpha in 0f..1f, "alpha out of bounds for pos=$pos dot=$dot: $alpha")
        assertTrue(sizeRatio in 0f..1f, "sizeRatio out of bounds for pos=$pos dot=$dot: $sizeRatio")
      }
    }
    pagesState.recalculateState(selectedPage = 0, offset = 0f)
    assertFloatEquals(1f, pagesState.calculateSelectedRatio(0, 0f))
    pagesState.recalculateState(selectedPage = 5, offset = 0f)
    assertFloatEquals(1f, pagesState.calculateSelectedRatio(4, 0f))
  }

  @Test
  fun forwardReadIndicesOnlyEmitForForwardMovementAndCapBeforeLandedPage() {
    assertEquals(emptyList(), resolveFeaturedForwardReadIndices(6000, 6000, 1))
    assertEquals(emptyList(), resolveFeaturedForwardReadIndices(6000, 6001, 1))
    assertEquals(emptyList(), resolveFeaturedForwardReadIndices(6000, 6000, 6))
    assertEquals(emptyList(), resolveFeaturedForwardReadIndices(6003, 6001, 6))
    // Backward wrap: 0 -> 5
    assertEquals(emptyList(), resolveFeaturedForwardReadIndices(6000, 5999, 6))

    // Single forward swipe
    assertEquals(listOf(0), resolveFeaturedForwardReadIndices(6000, 6001, 6))
    // Forward wrap: 5 -> 0
    assertEquals(listOf(5), resolveFeaturedForwardReadIndices(6005, 6006, 6))
    // Multi-page forward swipe across wrap
    assertEquals(listOf(4, 5, 0), resolveFeaturedForwardReadIndices(6004, 6007, 6))
    // Capped at actualCount - 1 so landed page is never marked
    assertEquals(listOf(1, 2, 3, 4, 5), resolveFeaturedForwardReadIndices(6000, 6012, 6))
  }

  @Test
  fun nextSurvivingFeaturedVirtualPageSkipsExitingAndReturnsNullWhenNoneLeft() {
    val posts = List(4) { featuredItem("p$it") }

    // Single-item carousel collapses instead of gliding
    assertEquals(
      null,
      resolveNextSurvivingFeaturedVirtualPage(
        currentVirtualPage = 0,
        featuredPosts = listOf(featuredItem("p0")),
        exitingPostIds = setOf("p0"),
      ),
    )

    // Active card is not exiting
    assertEquals(
      null,
      resolveNextSurvivingFeaturedVirtualPage(
        currentVirtualPage = 6000,
        featuredPosts = posts,
        exitingPostIds = setOf("p1"),
      ),
    )

    // Active card exiting glides forward by 1
    assertEquals(
      6001,
      resolveNextSurvivingFeaturedVirtualPage(
        currentVirtualPage = 6000,
        featuredPosts = posts,
        exitingPostIds = setOf("p0"),
      ),
    )

    // Skips consecutive exiting items and wraps cleanly across the end
    assertEquals(
      6004,
      resolveNextSurvivingFeaturedVirtualPage(
        currentVirtualPage = 6002,
        featuredPosts = posts,
        exitingPostIds = setOf("p2", "p3"),
      ),
    )

    // All featured cards exiting returns null so section collapses
    assertEquals(
      null,
      resolveNextSurvivingFeaturedVirtualPage(
        currentVirtualPage = 6000,
        featuredPosts = posts,
        exitingPostIds = setOf("p0", "p1", "p2", "p3"),
      ),
    )
  }

  @Test
  fun phaseOffsetKeepsVirtualPageMappedToSurvivingPostWithoutJump() {
    // 6 -> 5: user glided from A (page 6000, idx 0) to B (page 6001, idx 1), then A removed so B is
    // idx 0
    val phaseAfterShrink =
      computeFeaturedPhaseOffset(virtualPage = 6001, targetActualIndex = 0, actualCount = 5)
    assertEquals(
      0,
      featuredActualIndex(virtualPage = 6001, actualCount = 5, phaseOffset = phaseAfterShrink),
    )
    assertEquals(
      1,
      featuredActualIndex(virtualPage = 6002, actualCount = 5, phaseOffset = phaseAfterShrink),
    )
    assertEquals(
      4,
      featuredActualIndex(virtualPage = 6000, actualCount = 5, phaseOffset = phaseAfterShrink),
    )

    // 6 -> 6 (promotion): B stayed at idx 0 on page 6001
    val phasePromotion =
      computeFeaturedPhaseOffset(virtualPage = 6001, targetActualIndex = 0, actualCount = 6)
    assertEquals(
      0,
      featuredActualIndex(virtualPage = 6001, actualCount = 6, phaseOffset = phasePromotion),
    )

    // 3 -> 2: user on C (page 6002, idx 2) stays on idx 1
    val phaseThreeToTwo =
      computeFeaturedPhaseOffset(virtualPage = 6002, targetActualIndex = 1, actualCount = 2)
    assertEquals(
      1,
      featuredActualIndex(virtualPage = 6002, actualCount = 2, phaseOffset = phaseThreeToTwo),
    )

    // Initial page and nearest page honor phaseOffset
    val initialWithPhase =
      featuredInitialPage(actualCount = 5, actualIndex = 0, phaseOffset = phaseAfterShrink)
    assertEquals(
      0,
      featuredActualIndex(initialWithPhase, actualCount = 5, phaseOffset = phaseAfterShrink),
    )
    val nearestWithPhase =
      nearestFeaturedVirtualPage(
        currentVirtualPage = 6001,
        targetActualIndex = 4,
        actualCount = 5,
        phaseOffset = phaseAfterShrink,
      )
    assertEquals(6000, nearestWithPhase)

    // Looping indicator and next surviving page honor phaseOffset
    assertFloatEquals(
      0f,
      resolveLoopingIndicatorPosition(
        virtualPage = 6001,
        pageOffsetFraction = 0f,
        actualCount = 5,
        phaseOffset = phaseAfterShrink,
      ),
    )
    val shrunkPosts = List(5) { featuredItem("s$it") }
    assertEquals(
      6002,
      resolveNextSurvivingFeaturedVirtualPage(
        currentVirtualPage = 6001,
        featuredPosts = shrunkPosts,
        exitingPostIds = setOf("s0"),
        phaseOffset = phaseAfterShrink,
      ),
    )
  }

  @Test
  fun shouldRenderAndProgressPreventPopBackAfterExitControllerCollapse() {
    // 1 -> 0 finished via exitController: hasFeatured flipped false while sectionProgress is still
    // 1f and exitController may already have pruned the post ID.
    assertFalse(
      shouldRenderFeaturedSection(
        hasFeatured = false,
        hasLastFeaturedPost = true,
        collapsedByExitController = true,
        sectionProgress = 1f,
      )
    )
    assertFloatEquals(
      0f,
      resolveFeaturedSectionCollapseProgress(
        hasFeatured = false,
        sectionProgress = 1f,
        isExitingActive = false,
        exitingProgress = 1f,
        collapsedByExitController = true,
      ),
    )
  }

  @Test
  fun externalRemovalKeepsCachedCardRenderingAndCollapsing() {
    assertTrue(
      shouldRenderFeaturedSection(
        hasFeatured = false,
        hasLastFeaturedPost = true,
        collapsedByExitController = false,
        sectionProgress = 1f,
      )
    )
    assertFloatEquals(
      0.6f,
      resolveFeaturedSectionCollapseProgress(
        hasFeatured = false,
        sectionProgress = 0.6f,
        isExitingActive = false,
        exitingProgress = 1f,
        collapsedByExitController = false,
      ),
    )
    assertFalse(
      shouldRenderFeaturedSection(
        hasFeatured = false,
        hasLastFeaturedPost = true,
        collapsedByExitController = false,
        sectionProgress = 0f,
      )
    )
  }

  @Test
  fun restoreAnimatesSectionProgressBackInAndHonorsActiveExit() {
    assertTrue(
      shouldRenderFeaturedSection(
        hasFeatured = true,
        hasLastFeaturedPost = false,
        collapsedByExitController = false,
        sectionProgress = 0f,
      )
    )
    assertFloatEquals(
      0.35f,
      resolveFeaturedSectionCollapseProgress(
        hasFeatured = true,
        sectionProgress = 0.35f,
        isExitingActive = false,
        exitingProgress = 1f,
        collapsedByExitController = false,
      ),
    )
    assertFloatEquals(
      0.2f,
      resolveFeaturedSectionCollapseProgress(
        hasFeatured = true,
        sectionProgress = 1f,
        isExitingActive = true,
        exitingProgress = 0.2f,
        collapsedByExitController = true,
      ),
    )
  }

  @Test
  fun hasSameFeaturedPostOrderIgnoresFlagsAndDetectsStructuralChanges() {
    val base = listOf(featuredItem("p0"), featuredItem("p1"), featuredItem("p2"))
    val sameIdsUpdatedFlags =
      listOf(
        featuredItem("p0").let {
          it.copy(
            resolvedPost =
              it.resolvedPost.copy(
                flags = setOf(dev.sasikanth.rss.reader.core.model.local.PostFlag.Read)
              )
          )
        },
        featuredItem("p1"),
        featuredItem("p2"),
      )
    val reordered = listOf(featuredItem("p0"), featuredItem("p2"), featuredItem("p1"))
    val shrunk = listOf(featuredItem("p0"), featuredItem("p1"))

    assertTrue(hasSameFeaturedPostOrder(base, sameIdsUpdatedFlags))
    assertFalse(hasSameFeaturedPostOrder(base, reordered))
    assertFalse(hasSameFeaturedPostOrder(base, shrunk))
  }

  @Test
  fun resolveNextSurvivingPageSkipsAllSimultaneouslyExitingPosts() {
    val posts = List(4) { featuredItem("p$it") }
    assertEquals(
      6003,
      resolveNextSurvivingFeaturedVirtualPage(
        currentVirtualPage = 6000,
        featuredPosts = posts,
        exitingPostIds = setOf("p0", "p1", "p2"),
      ),
    )
  }
}
