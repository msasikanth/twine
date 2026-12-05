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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TwineMotionTest {

  @Test
  fun computeWashMaskAlphasRespectsBoundaries() {
    for (direction in WashDirection.entries) {
      val atStart = computeWashMaskAlphas(progress = 0f, direction = direction, sampleCount = 7)
      assertTrue(atStart.all { it == 1f }, "Expected all 1f at progress=0f for $direction")

      val belowZero =
        computeWashMaskAlphas(progress = -0.25f, direction = direction, sampleCount = 7)
      assertTrue(belowZero.all { it == 1f }, "Expected clamped all 1f at progress<0 for $direction")

      val atEnd = computeWashMaskAlphas(progress = 1f, direction = direction, sampleCount = 7)
      assertTrue(atEnd.all { it == 0f }, "Expected all 0f at progress=1f for $direction")

      val aboveOne = computeWashMaskAlphas(progress = 1.5f, direction = direction, sampleCount = 7)
      assertTrue(aboveOne.all { it == 0f }, "Expected clamped all 0f at progress>1 for $direction")
    }
  }

  @Test
  fun computeWashMaskAlphasAreMonotonicAcrossGradientBand() {
    val dissolve =
      computeWashMaskAlphas(
        progress = 0.5f,
        direction = WashDirection.DissolveTopToBottom,
        sampleCount = 13,
      )
    assertEquals(13, dissolve.size)
    assertTrue(dissolve.all { it in 0f..1f })
    for (i in 1 until dissolve.size) {
      assertTrue(
        dissolve[i] >= dissolve[i - 1],
        "Expected dissolve alphas to be non-decreasing from top to bottom",
      )
    }
    assertTrue(dissolve.first() < dissolve.last())

    val reveal =
      computeWashMaskAlphas(
        progress = 0.5f,
        direction = WashDirection.RevealTopToBottom,
        sampleCount = 13,
      )
    assertEquals(13, reveal.size)
    assertTrue(reveal.all { it in 0f..1f })
    for (i in 1 until reveal.size) {
      assertTrue(
        reveal[i] <= reveal[i - 1],
        "Expected reveal alphas to be non-increasing from top to bottom",
      )
    }
    assertTrue(reveal.first() > reveal.last())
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
}
