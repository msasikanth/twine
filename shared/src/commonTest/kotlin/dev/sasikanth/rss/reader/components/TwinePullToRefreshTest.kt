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

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TwinePullToRefreshTest {

  @Test
  fun shoelacePointIsContinuousAtTangentJoinsAndHitsExactApexAtEveryEyelet() {
    val specs = listOf(CAVITY_SHOELACE_SPEC, PILL_SHOELACE_SPEC)
    val polarities = listOf(-1f, 1f)
    val eps = 1e-4f

    for (spec in specs) {
      for (polarity in polarities) {
        for (kv in -2..8) {
          val apex = computeShoelacePointDp(kv.toFloat(), polarity, spec, yScale = 1f)
          assertEquals(kv * spec.cellWidthDp, apex.x, 1e-3f)
          assertEquals(spec.yApexDp, abs(apex.y), 1e-3f)

          for (edge in listOf(kv - spec.tangentOffsetCells, kv + spec.tangentOffsetCells)) {
            val left = computeShoelacePointDp(edge - eps, polarity, spec, yScale = 1f)
            val right = computeShoelacePointDp(edge + eps, polarity, spec, yScale = 1f)
            assertTrue(
              hypot(left.x - right.x, left.y - right.y) < 0.02f,
              "Discontinuity at edge=$edge for polarity=$polarity",
            )
          }
        }
      }
    }
  }

  @Test
  fun pullPhaseExtendsFromLeftEdgeToCenterAtFullHeight() {
    val widthDp = 360f
    val start =
      computeShoelaceFrame(
        widthDp = widthDp,
        spec = CAVITY_SHOELACE_SPEC,
        distanceFraction = 0.08f,
        isRefreshing = false,
        isFinishing = false,
        hasEnteredRefresh = false,
        worldScrollCols = 0f,
        finishProgress = 0f,
        isFloatingPill = false,
      )
    val mid =
      computeShoelaceFrame(
        widthDp = widthDp,
        spec = CAVITY_SHOELACE_SPEC,
        distanceFraction = 0.5f,
        isRefreshing = false,
        isFinishing = false,
        hasEnteredRefresh = false,
        worldScrollCols = 0f,
        finishProgress = 0f,
        isFloatingPill = false,
      )
    val unfolded =
      computeShoelaceFrame(
        widthDp = widthDp,
        spec = CAVITY_SHOELACE_SPEC,
        distanceFraction = 0.8f,
        isRefreshing = false,
        isFinishing = false,
        hasEnteredRefresh = false,
        worldScrollCols = 0f,
        finishProgress = 0f,
        isFloatingPill = false,
      )
    val full =
      computeShoelaceFrame(
        widthDp = widthDp,
        spec = CAVITY_SHOELACE_SPEC,
        distanceFraction = 1f,
        isRefreshing = false,
        isFinishing = false,
        hasEnteredRefresh = false,
        worldScrollCols = 0f,
        finishProgress = 0f,
        isFloatingPill = false,
      )

    val centerCols = widthDp * 0.5f / CAVITY_SHOELACE_SPEC.cellWidthDp
    assertEquals(-1.5f, start.sTail, 1e-4f)
    assertEquals(-1.5f, full.sTail, 1e-4f)
    assertEquals(centerCols * 0.08f, start.sHead, 1e-4f)
    assertEquals(centerCols * 0.5f, mid.sHead, 1e-4f)
    assertEquals(centerCols, full.sHead, 1e-4f)
    assertTrue(start.masterAlpha > 0.8f)
    assertEquals(1f, mid.masterAlpha, 1e-4f)
    assertEquals(0f, start.yScale, 1e-4f)
    assertEquals(0f, start.laceBAlpha, 1e-4f)
    assertEquals(0f, start.dotAlphaScale, 1e-4f)
    assertTrue(mid.yScale in 0.1f..0.9f)
    assertTrue(mid.laceBAlpha in 0.05f..LACE_B_ALPHA)
    assertTrue(mid.dotAlphaScale in 0.2f..0.8f)
    assertEquals(1f, unfolded.yScale, 1e-4f)
    assertEquals(LACE_B_ALPHA, unfolded.laceBAlpha, 1e-4f)
    assertEquals(1f, unfolded.dotAlphaScale, 1e-4f)
    assertEquals(1f, full.yScale, 1e-4f)
    assertEquals(1f, full.dotAlphaScale, 1e-4f)
    assertEquals(1f, full.masterAlpha, 1e-4f)
    assertTrue(full.strokeWidthDp > start.strokeWidthDp)
    assertEquals(CAVITY_SHOELACE_SPEC.strokeMaxDp, full.strokeWidthDp, 1e-4f)
    assertEquals(1f, full.colorProgress, 1e-4f)
    assertEquals(LACE_A_ALPHA, full.laceAAlpha, 1e-4f)
    assertEquals(LACE_B_ALPHA, full.laceBAlpha, 1e-4f)
  }

  @Test
  fun lacingPhasePinsHeadToCenterAndScrollsContinuously() {
    val widthDp = 360f
    val scrollCols = 4.25f
    val frame =
      computeShoelaceFrame(
        widthDp = widthDp,
        spec = CAVITY_SHOELACE_SPEC,
        distanceFraction = 1f,
        isRefreshing = true,
        isFinishing = false,
        hasEnteredRefresh = true,
        worldScrollCols = scrollCols,
        finishProgress = 0f,
        isFloatingPill = false,
      )

    val centerCols = widthDp * 0.5f / CAVITY_SHOELACE_SPEC.cellWidthDp
    assertEquals(scrollCols, frame.worldScrollCols, 1e-4f)
    assertEquals(scrollCols - 1.5f, frame.sTail, 1e-4f)
    assertEquals(scrollCols + centerCols, frame.sHead, 1e-4f)
    assertEquals(1f, frame.yScale, 1e-4f)
    assertEquals(1f, frame.masterAlpha, 1e-4f)
    assertEquals(LACE_A_ALPHA, frame.laceAAlpha, 1e-4f)
    assertEquals(LACE_B_ALPHA, frame.laceBAlpha, 1e-4f)
    assertEquals(1f, frame.dotAlphaScale, 1e-4f)
  }

  @Test
  fun finishingPhaseAdvancesHeadRightTightensStrandsAndFadesOut() {
    val widthDp = 360f
    val scrollCols = 3.0f
    val start =
      computeShoelaceFrame(
        widthDp = widthDp,
        spec = CAVITY_SHOELACE_SPEC,
        distanceFraction = 1f,
        isRefreshing = false,
        isFinishing = true,
        hasEnteredRefresh = true,
        worldScrollCols = scrollCols,
        finishProgress = 0f,
        isFloatingPill = false,
      )
    val mid =
      computeShoelaceFrame(
        widthDp = widthDp,
        spec = CAVITY_SHOELACE_SPEC,
        distanceFraction = 0.7f,
        isRefreshing = false,
        isFinishing = true,
        hasEnteredRefresh = true,
        worldScrollCols = scrollCols,
        finishProgress = 0.45f,
        isFloatingPill = false,
      )
    val collapsedMid =
      computeShoelaceFrame(
        widthDp = widthDp,
        spec = CAVITY_SHOELACE_SPEC,
        distanceFraction = 0.15f,
        isRefreshing = false,
        isFinishing = true,
        hasEnteredRefresh = true,
        worldScrollCols = scrollCols,
        finishProgress = 0.45f,
        isFloatingPill = false,
      )
    val end =
      computeShoelaceFrame(
        widthDp = widthDp,
        spec = CAVITY_SHOELACE_SPEC,
        distanceFraction = 0f,
        isRefreshing = false,
        isFinishing = true,
        hasEnteredRefresh = true,
        worldScrollCols = scrollCols,
        finishProgress = 1f,
        isFloatingPill = false,
      )

    assertEquals(scrollCols, start.worldScrollCols, 1e-4f)
    assertEquals(scrollCols, mid.worldScrollCols, 1e-4f)
    assertEquals(scrollCols, end.worldScrollCols, 1e-4f)
    assertEquals(1f, start.yScale, 1e-4f)
    assertEquals(1f, start.masterAlpha, 1e-4f)
    assertTrue(mid.sHead > start.sHead)
    assertTrue(mid.yScale < start.yScale && mid.yScale > end.yScale)
    assertTrue(mid.strokeWidthDp < start.strokeWidthDp)
    assertTrue(mid.dotRadiusDp < start.dotRadiusDp)
    assertTrue(mid.masterAlpha < 1f && mid.masterAlpha > 0f)
    assertEquals(0f, collapsedMid.masterAlpha, 1e-4f)
    assertEquals(0.04f, end.yScale, 1e-4f)
    assertEquals(0f, end.laceBAlpha, 1e-4f)
    assertEquals(0f, end.masterAlpha, 1e-4f)
    assertEquals(CAVITY_SHOELACE_SPEC.strokeMinDp, end.strokeWidthDp, 1e-4f)
  }

  @Test
  fun pullPhaseIgnoresStaleWorldScrollColsFromPreviousSync() {
    val widthDp = 360f
    val centerCols = widthDp * 0.5f / CAVITY_SHOELACE_SPEC.cellWidthDp
    val mid =
      computeShoelaceFrame(
        widthDp = widthDp,
        spec = CAVITY_SHOELACE_SPEC,
        distanceFraction = 0.5f,
        isRefreshing = false,
        isFinishing = false,
        hasEnteredRefresh = false,
        worldScrollCols = 12.5f,
        finishProgress = 0f,
        isFloatingPill = false,
      )
    val full =
      computeShoelaceFrame(
        widthDp = widthDp,
        spec = CAVITY_SHOELACE_SPEC,
        distanceFraction = 1f,
        isRefreshing = false,
        isFinishing = false,
        hasEnteredRefresh = false,
        worldScrollCols = 12.5f,
        finishProgress = 0f,
        isFloatingPill = false,
      )

    assertEquals(0f, mid.worldScrollCols, 1e-4f)
    assertEquals(-1.5f, mid.sTail, 1e-4f)
    assertEquals(centerCols * 0.5f, mid.sHead, 1e-4f)
    assertEquals(0f, full.worldScrollCols, 1e-4f)
    assertEquals(-1.5f, full.sTail, 1e-4f)
    assertEquals(centerCols, full.sHead, 1e-4f)
  }

  @Test
  fun scrollVelocityRampsInDuringLacingAndDeceleratesSmoothlyToZeroOnFinish() {
    val zero =
      computeShoelaceScrollVelocityColsPerSec(
        isRefreshing = true,
        isFinishing = false,
        refreshAgeSec = 0f,
        finishProgress = 0f,
      )
    val ramped =
      computeShoelaceScrollVelocityColsPerSec(
        isRefreshing = true,
        isFinishing = false,
        refreshAgeSec = SHOELACE_SCROLL_RAMP_SEC,
        finishProgress = 0f,
      )
    val finishStart =
      computeShoelaceScrollVelocityColsPerSec(
        isRefreshing = false,
        isFinishing = true,
        refreshAgeSec = 1f,
        finishProgress = 0f,
      )
    val finishMid =
      computeShoelaceScrollVelocityColsPerSec(
        isRefreshing = false,
        isFinishing = true,
        refreshAgeSec = 1f,
        finishProgress = 0.5f,
      )
    val finishEnd =
      computeShoelaceScrollVelocityColsPerSec(
        isRefreshing = false,
        isFinishing = true,
        refreshAgeSec = 1f,
        finishProgress = 1f,
      )

    assertEquals(0f, zero, 1e-4f)
    assertEquals(SHOELACE_SCROLL_COLS_PER_SEC, ramped, 1e-4f)
    assertEquals(SHOELACE_SCROLL_COLS_PER_SEC, finishStart, 1e-4f)
    assertTrue(finishMid > 0f && finishMid < finishStart)
    assertEquals(0f, finishEnd, 1e-4f)
  }

  @Test
  fun pullCavityOffsetIsMonotonicAndAsymptoticallyClamped() {
    val hold = PULL_CAVITY_HOLD_HEIGHT.value
    val max = PULL_CAVITY_MAX_HEIGHT.value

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
  fun modeResolutionKeepsFloatingPillForProgrammaticAndDesktopSyncsAndHoldsCavityWhileFinishing() {
    assertEquals(
      ShoelaceRefreshMode.Idle,
      resolveShoelaceRefreshMode(
        isRefreshing = false,
        isFinishing = false,
        distanceFraction = 0f,
        isPullInitiated = false,
        pullEnabled = true,
      ),
    )
    assertEquals(
      ShoelaceRefreshMode.PullCavity,
      resolveShoelaceRefreshMode(
        isRefreshing = false,
        isFinishing = false,
        distanceFraction = 0.4f,
        isPullInitiated = false,
        pullEnabled = true,
      ),
    )
    assertEquals(
      ShoelaceRefreshMode.PullCavity,
      resolveShoelaceRefreshMode(
        isRefreshing = true,
        isFinishing = false,
        distanceFraction = 1f,
        isPullInitiated = true,
        pullEnabled = true,
      ),
    )
    assertEquals(
      ShoelaceRefreshMode.PullCavity,
      resolveShoelaceRefreshMode(
        isRefreshing = false,
        isFinishing = true,
        distanceFraction = 0f,
        isPullInitiated = true,
        pullEnabled = true,
      ),
    )
    assertEquals(
      ShoelaceRefreshMode.FloatingPill,
      resolveShoelaceRefreshMode(
        isRefreshing = true,
        isFinishing = false,
        distanceFraction = 0f,
        isPullInitiated = false,
        pullEnabled = true,
      ),
    )
    assertEquals(
      ShoelaceRefreshMode.FloatingPill,
      resolveShoelaceRefreshMode(
        isRefreshing = true,
        isFinishing = false,
        distanceFraction = 1f,
        isPullInitiated = false,
        pullEnabled = false,
      ),
    )
    assertEquals(
      ShoelaceRefreshMode.Idle,
      resolveShoelaceRefreshMode(
        isRefreshing = false,
        isFinishing = true,
        distanceFraction = 0f,
        isPullInitiated = false,
        pullEnabled = true,
      ),
    )
  }

  @Test
  fun crossingPresenceSuppressesEdgeStubsAndIsFullWhenClear() {
    val stroke = CAVITY_SHOELACE_SPEC.strokeMaxDp
    val gap = stroke * 1.92f
    assertEquals(
      0f,
      computeCrossingPresence(distPx = gap * 0.5f, gapWidthPx = gap, strokeWidthPx = stroke),
      1e-4f,
    )
    assertEquals(
      1f,
      computeCrossingPresence(
        distPx = CAVITY_SHOELACE_SPEC.cellWidthDp * 0.5f,
        gapWidthPx = gap,
        strokeWidthPx = stroke,
      ),
      1e-4f,
    )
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
