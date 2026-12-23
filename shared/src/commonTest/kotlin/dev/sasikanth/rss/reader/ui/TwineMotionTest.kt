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

package dev.sasikanth.rss.reader.ui

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import dev.sasikanth.rss.reader.app.resolveWashMaskDirection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TwineMotionTest {

  @Test
  fun radialWashRespectsBoundariesAcrossViewport() {
    val size = Size(1080f, 2400f)
    val start = Offset(0.8f, 0.7f)
    val end = Offset(0.5f, 0.24f)
    val slideMargin = size.height * WASH_EXIT_SLIDE_FRACTION
    val samplePoints =
      listOf(
        Offset(0f, 0f),
        Offset(size.width, 0f),
        Offset(0f, size.height),
        Offset(size.width, size.height),
        Offset(size.width * 0.5f, size.height * 0.5f),
        Offset(size.width * start.x, size.height * start.y),
        Offset(size.width * end.x, size.height * end.y),
      )

    for (u in listOf(-0.2f, 0f)) {
      val params = computeRadialWashMaskParams(u, start, end, size, slideMarginPx = slideMargin)
      for (pt in samplePoints) {
        assertEquals(1f, sampleRadialWashAlpha(pt, params, WashDirection.Dissolve), 1e-4f)
        assertEquals(0f, sampleRadialWashAlpha(pt, params, WashDirection.Reveal), 1e-4f)
      }
    }

    for (u in listOf(1f, 1.4f)) {
      val params = computeRadialWashMaskParams(u, start, end, size, slideMarginPx = slideMargin)
      for (pt in samplePoints) {
        assertEquals(0f, sampleRadialWashAlpha(pt, params, WashDirection.Dissolve), 1e-4f)
        assertEquals(1f, sampleRadialWashAlpha(pt, params, WashDirection.Reveal), 1e-4f)
      }
    }
  }

  @Test
  fun radialWashMovesWithFocalImageAndNeverUnwashes() {
    val size = Size(1080f, 2400f)
    val scenarios =
      listOf(
        Triple(Offset(0.85f, 0.85f), Offset(0.50f, 0.20f), WASH_EXIT_SLIDE_FRACTION),
        Triple(Offset(0.50f, 0.20f), Offset(0.85f, 0.85f), WASH_POP_EXIT_SLIDE_FRACTION),
      )

    for ((start, end, slideFraction) in scenarios) {
      val slideMargin = size.height * slideFraction
      val midParams =
        computeRadialWashMaskParams(0.5f, start, end, size, slideMarginPx = slideMargin)
      assertEquals(size.width * (start.x + end.x) * 0.5f, midParams.center.x, 1e-2f)
      assertEquals(size.height * (start.y + end.y) * 0.5f, midParams.center.y, 1e-2f)

      val earlyParams =
        computeRadialWashMaskParams(0.25f, start, end, size, slideMarginPx = slideMargin)
      val farCorner =
        if (earlyParams.center.y > size.height * 0.5f) {
          Offset(0f, 0f)
        } else {
          Offset(0f, size.height)
        }
      assertTrue(
        sampleRadialWashAlpha(earlyParams.center, earlyParams, WashDirection.Dissolve) <
          sampleRadialWashAlpha(farCorner, earlyParams, WashDirection.Dissolve)
      )
      assertTrue(
        sampleRadialWashAlpha(earlyParams.center, earlyParams, WashDirection.Reveal) >
          sampleRadialWashAlpha(farCorner, earlyParams, WashDirection.Reveal)
      )

      val steps = 50
      val gridCount = 8
      for (gx in 0..gridCount) {
        for (gy in 0..gridCount) {
          val baseX = (gx / gridCount.toFloat()) * size.width
          val baseY = (gy / gridCount.toFloat()) * size.height
          var prevDissolve = 1f
          var prevReveal = 0f
          var prevDissolveShifted = 1f
          var prevRevealShifted = 0f

          for (s in 0..steps) {
            val u = s / steps.toFloat()
            val params =
              computeRadialWashMaskParams(u, start, end, size, slideMarginPx = slideMargin)
            val staticPt = Offset(baseX, baseY)
            val shiftedPt = Offset(baseX, (baseY - u * slideMargin).coerceIn(0f, size.height))

            val dissolve = sampleRadialWashAlpha(staticPt, params, WashDirection.Dissolve)
            val reveal = sampleRadialWashAlpha(staticPt, params, WashDirection.Reveal)
            assertTrue(
              dissolve <= prevDissolve + 1e-5f,
              "Dissolve un-washed static point $staticPt at u=$u: $dissolve > $prevDissolve",
            )
            assertTrue(
              reveal >= prevReveal - 1e-5f,
              "Reveal un-washed static point $staticPt at u=$u: $reveal < $prevReveal",
            )
            prevDissolve = dissolve
            prevReveal = reveal

            val dissolveShifted = sampleRadialWashAlpha(shiftedPt, params, WashDirection.Dissolve)
            val revealShifted = sampleRadialWashAlpha(shiftedPt, params, WashDirection.Reveal)
            assertTrue(
              dissolveShifted <= prevDissolveShifted + 1e-5f,
              "Dissolve un-washed shifted point at u=$u: $dissolveShifted > $prevDissolveShifted",
            )
            assertTrue(
              revealShifted >= prevRevealShifted - 1e-5f,
              "Reveal un-washed shifted point at u=$u: $revealShifted < $prevRevealShifted",
            )
            prevDissolveShifted = dissolveShifted
            prevRevealShifted = revealShifted
          }
        }
      }
    }
  }

  @Test
  fun springsScaleByContextAndSettleWithoutBounce() {
    val screen = screenTransitionSpring<Float>()
    val spatial = floatingSpatialSpring<Float>()
    val quick = floatingQuickSpring<Float>()

    assertTrue(screen.dampingRatio in 0.9f..1f)
    assertTrue(spatial.dampingRatio in 0.85f..1f)
    assertTrue(quick.dampingRatio > 0.8f && quick.dampingRatio < 1f)
    assertTrue(screen.dampingRatio >= spatial.dampingRatio)
    assertTrue(spatial.dampingRatio >= quick.dampingRatio)

    assertTrue(screen.stiffness < spatial.stiffness)
    assertTrue(spatial.stiffness < quick.stiffness)
  }

  @Test
  fun twineMotionSchemeMatchesSpringTiersAndCriticalEffects() {
    val slowSpatial = assertIs<SpringSpec<Float>>(TwineMotionScheme.slowSpatialSpec<Float>())
    val defaultSpatial = assertIs<SpringSpec<Float>>(TwineMotionScheme.defaultSpatialSpec<Float>())
    val fastSpatial = assertIs<SpringSpec<Float>>(TwineMotionScheme.fastSpatialSpec<Float>())

    assertEquals(screenTransitionSpring<Float>().stiffness, slowSpatial.stiffness)
    assertEquals(floatingSpatialSpring<Float>().stiffness, defaultSpatial.stiffness)
    assertEquals(floatingQuickSpring<Float>().stiffness, fastSpatial.stiffness)
    assertTrue(slowSpatial.stiffness < defaultSpatial.stiffness)
    assertTrue(defaultSpatial.stiffness < fastSpatial.stiffness)

    val slowEffects = assertIs<SpringSpec<Float>>(TwineMotionScheme.slowEffectsSpec<Float>())
    val defaultEffects = assertIs<SpringSpec<Float>>(TwineMotionScheme.defaultEffectsSpec<Float>())
    val fastEffects = assertIs<SpringSpec<Float>>(TwineMotionScheme.fastEffectsSpec<Float>())

    assertEquals(1f, slowEffects.dampingRatio)
    assertEquals(1f, defaultEffects.dampingRatio)
    assertEquals(1f, fastEffects.dampingRatio)
    assertTrue(slowEffects.stiffness < defaultEffects.stiffness)
    assertTrue(defaultEffects.stiffness < fastEffects.stiffness)
  }

  @Test
  fun washTransitionUsesCriticallyDampedSpringsAndUpwardMotion() {
    assertTrue(WASH_ENTER_DURATION_MS >= WASH_EXIT_DURATION_MS)
    assertTrue(WASH_ENTER_DURATION_MS >= 350)
    assertEquals(1f, WashEnterProgressSpring.dampingRatio)
    assertEquals(1f, WashExitProgressSpring.dampingRatio)
    assertEquals(WASH_ENTER_PROGRESS_STIFFNESS, WashEnterProgressSpring.stiffness)
    assertTrue(WashEnterProgressSpring.stiffness <= SCREEN_TRANSITION_STIFFNESS)
    assertTrue(WashExitProgressSpring.stiffness > WashEnterProgressSpring.stiffness)

    val fractions =
      listOf(
        WASH_ENTER_SLIDE_FRACTION,
        WASH_EXIT_SLIDE_FRACTION,
        WASH_POP_ENTER_SLIDE_FRACTION,
        WASH_POP_EXIT_SLIDE_FRACTION,
      )
    assertTrue(fractions.all { it in 0.06f..0.18f })
    assertTrue(WASH_FEATHER_FRACTION in 0.20f..0.35f)
    assertTrue(WASH_DIM_ALPHA_LIGHT > 0f)
    assertTrue(WASH_DIM_ALPHA_DARK > WASH_DIM_ALPHA_LIGHT)
  }

  @Test
  fun radialWashDimRemovesDimInsideRippleAndNeverRedims() {
    val size = Size(1080f, 2400f)
    val start = Offset(0.8f, 0.7f)
    val end = Offset(0.5f, 0.24f)
    val slideMargin = size.height * WASH_EXIT_SLIDE_FRACTION
    val samplePoints =
      listOf(
        Offset(0f, 0f),
        Offset(size.width, 0f),
        Offset(0f, size.height),
        Offset(size.width, size.height),
        Offset(size.width * 0.5f, size.height * 0.5f),
        Offset(size.width * start.x, size.height * start.y),
        Offset(size.width * end.x, size.height * end.y),
      )

    for (u in listOf(0f, 1f)) {
      val params = computeRadialWashMaskParams(u, start, end, size, slideMarginPx = slideMargin)
      for (pt in samplePoints) {
        assertEquals(0f, sampleRadialWashDimAlpha(pt, params, u, WASH_DIM_ALPHA_LIGHT), 1e-4f)
      }
    }

    val midParams =
      computeRadialWashMaskParams(0.35f, start, end, size, slideMarginPx = slideMargin)
    val farCorner =
      if (midParams.center.y > size.height * 0.5f) {
        Offset(0f, 0f)
      } else {
        Offset(0f, size.height)
      }
    assertEquals(
      0f,
      sampleRadialWashDimAlpha(midParams.center, midParams, 0.35f, WASH_DIM_ALPHA_LIGHT),
      1e-4f,
    )
    assertEquals(
      WASH_DIM_ALPHA_LIGHT,
      sampleRadialWashDimAlpha(farCorner, midParams, 0.35f, WASH_DIM_ALPHA_LIGHT),
      1e-4f,
    )

    val scenarios =
      listOf(
        Triple(Offset(0.85f, 0.85f), Offset(0.50f, 0.20f), WASH_EXIT_SLIDE_FRACTION),
        Triple(Offset(0.50f, 0.20f), Offset(0.85f, 0.85f), WASH_POP_EXIT_SLIDE_FRACTION),
      )
    val steps = 50
    val gridCount = 8
    for ((scenarioStart, scenarioEnd, slideFraction) in scenarios) {
      val scenarioSlideMargin = size.height * slideFraction
      for (gx in 0..gridCount) {
        for (gy in 0..gridCount) {
          val pt =
            Offset(
              (gx / gridCount.toFloat()) * size.width,
              (gy / gridCount.toFloat()) * size.height,
            )
          var prevDim = Float.POSITIVE_INFINITY
          for (s in 0..steps) {
            val u =
              WASH_DIM_RAMP_IN_PROGRESS + (1f - WASH_DIM_RAMP_IN_PROGRESS) * (s / steps.toFloat())
            val params =
              computeRadialWashMaskParams(
                u,
                scenarioStart,
                scenarioEnd,
                size,
                slideMarginPx = scenarioSlideMargin,
              )
            val dim = sampleRadialWashDimAlpha(pt, params, u, WASH_DIM_ALPHA_DARK)
            assertTrue(dim <= prevDim + 1e-5f, "Dim increased for $pt at u=$u: $dim > $prevDim")
            prevDim = dim
          }
        }
      }
    }
  }

  @Test
  fun resolveWashMaskDirectionReversesPolarityOnPop() {
    assertEquals(
      WashDirection.Reveal,
      resolveWashMaskDirection(isEnteringEntry = true, isPopping = false),
    )
    assertEquals(
      WashDirection.Dissolve,
      resolveWashMaskDirection(isEnteringEntry = false, isPopping = false),
    )
    assertEquals(
      WashDirection.Dissolve,
      resolveWashMaskDirection(isEnteringEntry = true, isPopping = true),
    )
    assertEquals(
      WashDirection.Reveal,
      resolveWashMaskDirection(isEnteringEntry = false, isPopping = true),
    )
  }

  @Test
  fun reversedPopWashShrinksFromEndToStartAnchorAndFadesDimOut() {
    val size = Size(1080f, 2400f)
    val startAnchor = Offset(0.84f, 0.72f)
    val endAnchor = Offset(0.50f, 0.24f)
    val popExitSlideMargin = size.height * WASH_POP_EXIT_SLIDE_FRACTION
    val popEnterSlideMargin = size.height * WASH_POP_ENTER_SLIDE_FRACTION

    val startParams =
      computeRadialWashMaskParams(
        1f,
        startAnchor,
        endAnchor,
        size,
        slideMarginPx = popExitSlideMargin,
      )
    val endParams =
      computeRadialWashMaskParams(
        0f,
        startAnchor,
        endAnchor,
        size,
        slideMarginPx = popExitSlideMargin,
      )
    val midParams =
      computeRadialWashMaskParams(
        0.5f,
        startAnchor,
        endAnchor,
        size,
        slideMarginPx = popExitSlideMargin,
      )

    assertEquals(
      Offset(
          size.width * (startAnchor.x + endAnchor.x) * 0.5f,
          size.height * (startAnchor.y + endAnchor.y) * 0.5f,
        )
        .x,
      midParams.center.x,
      1e-2f,
    )
    assertEquals(
      Offset(
          size.width * (startAnchor.x + endAnchor.x) * 0.5f,
          size.height * (startAnchor.y + endAnchor.y) * 0.5f,
        )
        .y,
      midParams.center.y,
      1e-2f,
    )

    val corners =
      listOf(
        Offset(0f, 0f),
        Offset(size.width, 0f),
        Offset(0f, size.height),
        Offset(size.width, size.height),
      )
    for (pt in corners + listOf(midParams.center)) {
      assertEquals(1f, sampleRadialWashAlpha(pt, startParams, WashDirection.Reveal), 1e-4f)
      assertEquals(0f, sampleRadialWashAlpha(pt, startParams, WashDirection.Dissolve), 1e-4f)
      assertEquals(0f, sampleRadialWashAlpha(pt, endParams, WashDirection.Reveal), 1e-4f)
      assertEquals(1f, sampleRadialWashAlpha(pt, endParams, WashDirection.Dissolve), 1e-4f)
      assertEquals(
        0f,
        sampleRadialWashDimAlpha(
          pt,
          startParams,
          1f,
          WASH_DIM_ALPHA_DARK,
          rampProgress = WASH_DIM_RAMP_OUT_PROGRESS,
        ),
        1e-4f,
      )
      assertEquals(
        0f,
        sampleRadialWashDimAlpha(
          pt,
          endParams,
          0f,
          WASH_DIM_ALPHA_DARK,
          rampProgress = WASH_DIM_RAMP_OUT_PROGRESS,
        ),
        1e-4f,
      )
    }

    assertEquals(
      0f,
      sampleRadialWashDimAlpha(
        midParams.center,
        midParams,
        0.5f,
        WASH_DIM_ALPHA_DARK,
        rampProgress = WASH_DIM_RAMP_OUT_PROGRESS,
      ),
      1e-4f,
    )
    assertTrue(
      sampleRadialWashDimAlpha(
        Offset(0f, size.height),
        midParams,
        0.5f,
        WASH_DIM_ALPHA_DARK,
        rampProgress = WASH_DIM_RAMP_OUT_PROGRESS,
      ) > 0f
    )

    val steps = 50
    val gridCount = 8
    for (gx in 0..gridCount) {
      for (gy in 0..gridCount) {
        val baseX = (gx / gridCount.toFloat()) * size.width
        val baseY = (gy / gridCount.toFloat()) * size.height
        var prevExitReveal = 1f
        var prevEnterDissolve = 0f

        for (s in 0..steps) {
          val u = 1f - s / steps.toFloat()
          val exitParams =
            computeRadialWashMaskParams(
              u,
              startAnchor,
              endAnchor,
              size,
              slideMarginPx = popExitSlideMargin,
            )
          val enterParams =
            computeRadialWashMaskParams(
              u,
              startAnchor,
              endAnchor,
              size,
              slideMarginPx = popEnterSlideMargin,
            )
          val pt = Offset(baseX, baseY)
          val exitReveal = sampleRadialWashAlpha(pt, exitParams, WashDirection.Reveal)
          val enterDissolve = sampleRadialWashAlpha(pt, enterParams, WashDirection.Dissolve)

          assertTrue(
            exitReveal <= prevExitReveal + 1e-5f,
            "Pop exit Reveal grew while shrinking at $pt, u=$u: $exitReveal > $prevExitReveal",
          )
          assertTrue(
            enterDissolve >= prevEnterDissolve - 1e-5f,
            "Pop enter Dissolve shrank while revealing at $pt, u=$u: $enterDissolve < $prevEnterDissolve",
          )
          prevExitReveal = exitReveal
          prevEnterDissolve = enterDissolve
        }

        var prevDimExposing = 0f
        for (s in 0..steps) {
          val u = 1f - (1f - WASH_DIM_RAMP_OUT_PROGRESS) * (s / steps.toFloat())
          val params =
            computeRadialWashMaskParams(
              u,
              startAnchor,
              endAnchor,
              size,
              slideMarginPx = popExitSlideMargin,
            )
          val dim =
            sampleRadialWashDimAlpha(
              Offset(baseX, baseY),
              params,
              u,
              WASH_DIM_ALPHA_DARK,
              rampProgress = WASH_DIM_RAMP_OUT_PROGRESS,
            )
          assertTrue(
            dim >= prevDimExposing - 1e-5f,
            "Pop dim decreased while circle shrank at u=$u: $dim < $prevDimExposing",
          )
          prevDimExposing = dim
        }
      }
    }

    // Outside the shrinking circle at u = WASH_DIM_RAMP_OUT_PROGRESS, dim fades monotonically to 0.
    val farCorner = Offset(0f, 0f)
    var prevCornerDim = Float.POSITIVE_INFINITY
    for (s in 0..steps) {
      val u = WASH_DIM_RAMP_OUT_PROGRESS * (1f - s / steps.toFloat())
      val params =
        computeRadialWashMaskParams(
          u,
          startAnchor,
          endAnchor,
          size,
          slideMarginPx = popExitSlideMargin,
        )
      val dim =
        sampleRadialWashDimAlpha(
          farCorner,
          params,
          u,
          WASH_DIM_ALPHA_DARK,
          rampProgress = WASH_DIM_RAMP_OUT_PROGRESS,
        )
      assertTrue(
        dim <= prevCornerDim + 1e-5f,
        "Pop dim increased while fading out at u=$u: $dim > $prevCornerDim",
      )
      prevCornerDim = dim
    }
    assertEquals(0f, prevCornerDim, 1e-5f)
  }

  @Test
  fun drawerMotionSchemeSettlesWithoutInvisibleSubPixelTail() {
    val openSpec = assertIs<SpringSpec<Float>>(TwineDrawerMotionScheme.defaultSpatialSpec<Float>())
    val closeSpec = assertIs<SpringSpec<Float>>(TwineDrawerMotionScheme.fastEffectsSpec<Float>())
    assertEquals(1f, openSpec.dampingRatio)
    assertEquals(1f, closeSpec.dampingRatio)
    assertEquals(DRAWER_PIXEL_VISIBILITY_THRESHOLD, openSpec.visibilityThreshold)
    assertEquals(DRAWER_PIXEL_VISIBILITY_THRESHOLD, closeSpec.visibilityThreshold)

    fun assertNoTail(spec: SpringSpec<Float>, startPx: Float, targetPx: Float) {
      val anim =
        TargetBasedAnimation(
          animationSpec = spec,
          typeConverter = Float.VectorConverter,
          initialValue = startPx,
          targetValue = targetPx,
        )
      val durationMs = anim.durationNanos / 1_000_000L
      var firstSubPixelMs: Long? = null
      var tMs = 0L
      while (tMs <= durationMs + 16L) {
        val value = anim.getValueFromNanos(tMs * 1_000_000L)
        if (kotlin.math.abs(value - targetPx) < 1f) {
          firstSubPixelMs = tMs
          break
        }
        tMs += 2L
      }
      val visualStopMs = firstSubPixelMs ?: durationMs
      assertTrue(
        durationMs - visualStopMs <= 10L,
        "Expected settle tail <= 10ms after reaching 1px, got ${durationMs - visualStopMs}ms (visualStop=$visualStopMs, duration=$durationMs)",
      )
    }

    assertNoTail(openSpec, startPx = -1200f, targetPx = 0f)
    assertNoTail(closeSpec, startPx = 0f, targetPx = -1200f)
  }

  @Test
  fun sheetMotionSchemeSettlesWithoutInvisibleSubPixelTail() {
    val openSpec = assertIs<SpringSpec<Float>>(TwineSheetMotionScheme.defaultSpatialSpec<Float>())
    val closeSpec = assertIs<SpringSpec<Float>>(TwineSheetMotionScheme.fastEffectsSpec<Float>())
    assertEquals(1f, openSpec.dampingRatio)
    assertEquals(SHEET_OPEN_STIFFNESS, openSpec.stiffness)
    assertEquals(SHEET_PIXEL_VISIBILITY_THRESHOLD, openSpec.visibilityThreshold)
    assertEquals(1f, closeSpec.dampingRatio)
    assertEquals(SHEET_CLOSE_STIFFNESS, closeSpec.stiffness)
    assertEquals(SHEET_PIXEL_VISIBILITY_THRESHOLD, closeSpec.visibilityThreshold)
    assertEquals(
      TwineMotionScheme.defaultEffectsSpec<Float>(),
      TwineSheetMotionScheme.defaultEffectsSpec<Float>(),
    )

    fun durationMs(spec: SpringSpec<Float>, startPx: Float, targetPx: Float): Long {
      val anim =
        TargetBasedAnimation(
          animationSpec = spec,
          typeConverter = Float.VectorConverter,
          initialValue = startPx,
          targetValue = targetPx,
        )
      return anim.durationNanos / 1_000_000L
    }

    fun assertNoTail(spec: SpringSpec<Float>, startPx: Float, targetPx: Float) {
      val anim =
        TargetBasedAnimation(
          animationSpec = spec,
          typeConverter = Float.VectorConverter,
          initialValue = startPx,
          targetValue = targetPx,
        )
      val totalDurationMs = anim.durationNanos / 1_000_000L
      var firstSubPixelMs: Long? = null
      var tMs = 0L
      while (tMs <= totalDurationMs + 16L) {
        val value = anim.getValueFromNanos(tMs * 1_000_000L)
        if (kotlin.math.abs(value - targetPx) < 1f) {
          firstSubPixelMs = tMs
          break
        }
        tMs += 2L
      }
      val visualStopMs = firstSubPixelMs ?: totalDurationMs
      assertTrue(
        totalDurationMs - visualStopMs <= 10L,
        "Expected settle tail <= 10ms after reaching 1px, got ${totalDurationMs - visualStopMs}ms (visualStop=$visualStopMs, duration=$totalDurationMs)",
      )
    }

    assertNoTail(openSpec, startPx = 930f, targetPx = 0f)
    assertNoTail(closeSpec, startPx = 0f, targetPx = 930f)
    assertNoTail(openSpec, startPx = 1500f, targetPx = 0f)

    val defaultSpec = assertIs<SpringSpec<Float>>(TwineMotionScheme.defaultSpatialSpec<Float>())
    val sheetDurationMs = durationMs(openSpec, startPx = 930f, targetPx = 0f)
    val defaultDurationMs = durationMs(defaultSpec, startPx = 930f, targetPx = 0f)
    assertTrue(
      defaultDurationMs - sheetDurationMs >= 200L,
      "Expected TwineSheetMotionScheme to finish at least 200ms earlier than TwineMotionScheme, got sheet=${sheetDurationMs}ms vs default=${defaultDurationMs}ms",
    )
  }
}
