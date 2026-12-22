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

package dev.sasikanth.rss.reader.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TwinePullToRefreshTest {

  @Test
  fun pullPhaseShowsOnlyVerticalWarpStrandsAtZeroRotation() {
    val start =
      computeWeaveLoomFrame(
        distanceFraction = 0.25f,
        cavityHeightDp = 20f,
        isRefreshing = false,
        hasEnteredRefresh = false,
        refreshAgeSec = 0f,
        shuttlePhase = 0f,
      )
    val full =
      computeWeaveLoomFrame(
        distanceFraction = 1f,
        cavityHeightDp = 54f,
        isRefreshing = false,
        hasEnteredRefresh = false,
        refreshAgeSec = 0f,
        shuttlePhase = 0f,
      )

    assertEquals(0f, start.rotationDegrees)
    assertEquals(0f, full.rotationDegrees)
    assertTrue(start.weftSegments.all { it.end - it.start == 0f })
    assertTrue(full.weftSegments.all { it.end - it.start == 0f })
    assertTrue(start.warpSegments.all { it.start == 0f && it.end == 1f })
    assertTrue(full.warpSegments.all { it.start == 0f && it.end == 1f })
    assertTrue(full.spacingDp < start.spacingDp)
    assertEquals(WARP_SPACING_TAUT_DP, full.spacingDp, 1e-4f)
    assertTrue(full.strokeWidthDp > start.strokeWidthDp)
    assertEquals(SWATCH_STROKE_MAX_DP, full.strokeWidthDp, 1e-4f)
    assertEquals(17.5f, full.halfWarpDp, 1e-4f)
  }

  @Test
  fun releasePhaseCinchesRotatesWeavesWeftThenHandsOffToShuttle() {
    val initial =
      computeWeaveLoomFrame(
        distanceFraction = 1f,
        cavityHeightDp = 54f,
        isRefreshing = true,
        hasEnteredRefresh = true,
        refreshAgeSec = 0f,
        shuttlePhase = 0f,
      )
    assertEquals(0f, initial.rotationDegrees, 1e-4f)
    assertEquals(17.5f, initial.halfWarpDp, 1e-4f)
    assertTrue(initial.weftSegments.all { it.end == 0f })

    val midWeft =
      computeWeaveLoomFrame(
        distanceFraction = 1f,
        cavityHeightDp = 54f,
        isRefreshing = true,
        hasEnteredRefresh = true,
        refreshAgeSec = 0.23f,
        shuttlePhase = 0f,
      )
    assertTrue(midWeft.rotationDegrees in 1f..44.9f)
    assertTrue(midWeft.halfWarpDp in SWATCH_HALF_LEN_DP..17.5f)
    assertTrue(midWeft.weftSegments[0].end > midWeft.weftSegments[1].end)
    assertEquals(0f, midWeft.weftSegments[2].end, 1e-4f)

    val locked =
      computeWeaveLoomFrame(
        distanceFraction = 1f,
        cavityHeightDp = 54f,
        isRefreshing = true,
        hasEnteredRefresh = true,
        refreshAgeSec = 0.48f,
        shuttlePhase = 0f,
      )
    assertEquals(45f, locked.rotationDegrees, 1e-4f)
    assertEquals(SWATCH_HALF_LEN_DP, locked.halfWarpDp, 1e-4f)
    assertTrue(locked.warpSegments.all { it.start == 0f && it.end == 1f })
    assertTrue(locked.weftSegments.all { it.start == 0f && it.end == 1f })

    val shuttleStart =
      computeWeaveLoomFrame(
        distanceFraction = 1f,
        cavityHeightDp = 54f,
        isRefreshing = true,
        hasEnteredRefresh = true,
        refreshAgeSec = WEAVE_SHUTTLE_START_SEC,
        shuttlePhase = 0f,
      )
    assertEquals(locked.warpSegments, shuttleStart.warpSegments)
    assertEquals(locked.weftSegments, shuttleStart.weftSegments)
  }

  @Test
  fun shuttleLoopNeverLeavesWeaveCompletelyBlankAndStaysIndividual() {
    var sawPartialWarp = false
    var sawPartialWeft = false

    for (i in 0..200) {
      val phase = i / 200f
      val (warp, weft) = computeWeaveShuttleSegments(phase)
      val all = warp + weft
      assertTrue(all.any { it.end - it.start > 0.05f }, "All strands empty at phase=$phase")
      assertTrue(
        all.all { it.start in 0f..1f && it.end in 0f..1f && it.start <= it.end },
        "Invalid segment range at phase=$phase",
      )
      if (warp.any { it.end - it.start in 0.05f..0.95f }) sawPartialWarp = true
      if (weft.any { it.end - it.start in 0.05f..0.95f }) sawPartialWeft = true
    }

    assertTrue(sawPartialWarp)
    assertTrue(sawPartialWeft)
  }

  @Test
  fun pullCavityOffsetIsMonotonicAndAsymptoticallyClamped() {
    val hold = 54f
    val max = 74f

    assertEquals(0f, computePullCavityOffsetPx(-0.5f, hold, max))
    assertEquals(0f, computePullCavityOffsetPx(0f, hold, max))
    assertEquals(hold * 0.5f, computePullCavityOffsetPx(0.5f, hold, max), 1e-4f)
    assertEquals(hold, computePullCavityOffsetPx(1f, hold, max), 1e-4f)

    var prev = hold
    for (step in 1..20) {
      val offset = computePullCavityOffsetPx(1f + step * 0.25f, hold, max)
      assertTrue(offset > prev, "Expected monotonic growth at step=$step")
      assertTrue(offset < max, "Expected offset below max at step=$step")
      prev = offset
    }
  }

  @Test
  fun modeResolutionKeepsFloatingPillForProgrammaticAndDesktopSyncs() {
    assertEquals(
      WeaveRefreshMode.Idle,
      resolveWeaveRefreshMode(
        isRefreshing = false,
        distanceFraction = 0f,
        isPullInitiated = false,
        pullEnabled = true,
      ),
    )
    assertEquals(
      WeaveRefreshMode.PullCavity,
      resolveWeaveRefreshMode(
        isRefreshing = false,
        distanceFraction = 0.4f,
        isPullInitiated = false,
        pullEnabled = true,
      ),
    )
    assertEquals(
      WeaveRefreshMode.PullCavity,
      resolveWeaveRefreshMode(
        isRefreshing = true,
        distanceFraction = 1f,
        isPullInitiated = true,
        pullEnabled = true,
      ),
    )
    assertEquals(
      WeaveRefreshMode.PullCavity,
      resolveWeaveRefreshMode(
        isRefreshing = false,
        distanceFraction = 0.3f,
        isPullInitiated = true,
        pullEnabled = true,
      ),
    )
    assertEquals(
      WeaveRefreshMode.FloatingPill,
      resolveWeaveRefreshMode(
        isRefreshing = true,
        distanceFraction = 0f,
        isPullInitiated = false,
        pullEnabled = true,
      ),
    )
    assertEquals(
      WeaveRefreshMode.FloatingPill,
      resolveWeaveRefreshMode(
        isRefreshing = true,
        distanceFraction = 1f,
        isPullInitiated = false,
        pullEnabled = false,
      ),
    )
  }

  @Test
  fun postRefreshSettleFadesAndScalesAtFortyFiveDegrees() {
    val expectedSegments = computeWeaveShuttleSegments(0.3f)
    val high =
      computeWeaveLoomFrame(
        distanceFraction = 0.8f,
        cavityHeightDp = 40f,
        isRefreshing = false,
        hasEnteredRefresh = true,
        refreshAgeSec = 1.2f,
        shuttlePhase = 0.3f,
      )
    val low =
      computeWeaveLoomFrame(
        distanceFraction = 0.2f,
        cavityHeightDp = 10f,
        isRefreshing = false,
        hasEnteredRefresh = true,
        refreshAgeSec = 1.2f,
        shuttlePhase = 0.3f,
      )

    assertEquals(45f, high.rotationDegrees, 1e-4f)
    assertEquals(1f, high.alpha, 1e-4f)
    assertEquals(1f, high.scale, 1e-4f)
    assertEquals(expectedSegments.first, high.warpSegments)
    assertEquals(expectedSegments.second, high.weftSegments)
    assertEquals(0f, low.alpha, 1e-4f)
    assertEquals(0.86f, low.scale, 1e-4f)
    assertEquals(expectedSegments.first, low.warpSegments)
    assertEquals(expectedSegments.second, low.weftSegments)
  }

  @Test
  fun crossingPresenceSuppressesOrphanStubsNearGapAndIsFullWhenClear() {
    val cavityStroke = SWATCH_STROKE_MAX_DP
    val cavityGap = cavityStroke * 1.92f
    assertEquals(
      0f,
      computeCrossingPresence(
        overDistPx = cavityGap * 0.5f,
        underDistPx = WARP_SPACING_TAUT_DP,
        gapWidthPx = cavityGap,
        strokeWidthPx = cavityStroke,
      ),
      1e-4f,
    )
    assertEquals(
      0f,
      computeCrossingPresence(
        overDistPx = WARP_SPACING_TAUT_DP,
        underDistPx = cavityGap * 0.4f,
        gapWidthPx = cavityGap,
        strokeWidthPx = cavityStroke,
      ),
      1e-4f,
    )
    assertEquals(
      1f,
      computeCrossingPresence(
        overDistPx = WARP_SPACING_TAUT_DP,
        underDistPx = WARP_SPACING_TAUT_DP,
        gapWidthPx = cavityGap,
        strokeWidthPx = cavityStroke,
      ),
      1e-4f,
    )

    val pillStroke = PILL_WEAVE_STROKE_DP
    val pillGap = pillStroke * 1.92f
    assertEquals(
      1f,
      computeCrossingPresence(
        overDistPx = PILL_WEAVE_SPACING_DP,
        underDistPx = PILL_WEAVE_SPACING_DP,
        gapWidthPx = pillGap,
        strokeWidthPx = pillStroke,
      ),
      1e-4f,
    )
  }

  @Test
  fun strandAlphaFactorSuppressesTinyDotStubsAndStaysFullForMainBody() {
    assertEquals(0f, computeStrandAlphaFactor(StrandSegment(0.95f, 1f)), 1e-4f)
    assertEquals(0f, computeStrandAlphaFactor(StrandSegment(0f, 0.06f)), 1e-4f)
    assertTrue(computeStrandAlphaFactor(StrandSegment(0.87f, 1f)) in 0.05f..0.95f)
    assertEquals(1f, computeStrandAlphaFactor(StrandSegment(0f, 0.25f)), 1e-4f)
    assertEquals(1f, computeStrandAlphaFactor(StrandSegment(0f, 1f)), 1e-4f)
  }

  @Test
  fun remainingMinDisplayDelayRespectsElapsedTime() {
    assertEquals(
      750L,
      computeRemainingMinDisplayDelayMs(elapsedMs = 250L, minDisplayDurationMs = 1_000L),
    )
    assertEquals(
      0L,
      computeRemainingMinDisplayDelayMs(elapsedMs = 1_000L, minDisplayDurationMs = 1_000L),
    )
    assertEquals(
      0L,
      computeRemainingMinDisplayDelayMs(elapsedMs = 1_450L, minDisplayDurationMs = 1_000L),
    )
  }
}
