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

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class TwineSoftPressIndicationTest {

  @Test
  fun softPressAlphaHasNoHardEdgeAndDecaysMonotonically() {
    val params = SoftPressBloomParams(center = Offset(200f, 120f), radius = 180f)
    val peak = 0.24f

    assertEquals(peak, sampleSoftPressAlpha(params.center, params, peak), 1e-5f)

    var prev = peak
    val steps = 40
    for (i in 0..steps) {
      val dist = (i / steps.toFloat()) * (params.radius + 40f)
      val alpha = sampleSoftPressAlpha(params.center + Offset(dist, 0f), params, peak)
      assertTrue(alpha <= prev + 1e-5f, "Alpha increased at dist=$dist: $alpha > $prev")
      assertTrue(alpha in 0f..peak)
      prev = alpha
    }

    assertEquals(
      0f,
      sampleSoftPressAlpha(params.center + Offset(params.radius, 0f), params, peak),
      1e-5f,
    )
    assertEquals(
      0f,
      sampleSoftPressAlpha(params.center + Offset(params.radius + 50f, 0f), params, peak),
      1e-5f,
    )
  }

  @Test
  fun boundedBloomExpandsFromPressOriginAndDriftsTowardCenter() {
    val size = Size(600f, 200f)
    val origin = Offset(100f, 40f)
    val elementCenter = Offset(300f, 100f)

    val start = computeSoftPressBloomParams(size, origin, expandProgress = 0f, bounded = true)
    val mid = computeSoftPressBloomParams(size, origin, expandProgress = 0.5f, bounded = true)
    val end = computeSoftPressBloomParams(size, origin, expandProgress = 1f, bounded = true)

    assertTrue(start.radius > 0f)
    assertTrue(start.radius < mid.radius)
    assertTrue(mid.radius < end.radius)

    assertEquals(origin.x, start.center.x, 1e-4f)
    assertEquals(origin.y, start.center.y, 1e-4f)

    assertTrue(end.center.x > origin.x && end.center.x < elementCenter.x)
    assertTrue(end.center.y > origin.y && end.center.y < elementCenter.y)
  }

  @Test
  fun unboundedBloomCentersOnElementAndAppliesFeatherMultiplier() {
    val size = Size(96f, 96f)
    val explicitRadius = 48f

    val start =
      computeSoftPressBloomParams(
        size = size,
        pressOrigin = Offset(10f, 10f),
        expandProgress = 0f,
        bounded = false,
        explicitRadiusPx = explicitRadius,
      )
    val end =
      computeSoftPressBloomParams(
        size = size,
        pressOrigin = Offset(10f, 10f),
        expandProgress = 1f,
        bounded = false,
        explicitRadiusPx = explicitRadius,
      )

    assertEquals(48f, start.center.x, 1e-4f)
    assertEquals(48f, start.center.y, 1e-4f)
    assertEquals(48f, end.center.x, 1e-4f)
    assertEquals(48f, end.center.y, 1e-4f)
    assertTrue(start.radius < end.radius)
    assertEquals(explicitRadius * SOFT_PRESS_UNBOUNDED_FEATHER_MULTIPLIER, end.radius, 1e-4f)
  }

  @Test
  fun factoryEqualityDependsOnAllConfigurationFields() {
    val colorA = ColorProducer { Color.White }
    val colorB = ColorProducer { Color.Black }

    val f1 = twineSoftPressIndication(bounded = true, radius = 24.dp, color = colorA)
    val f2 = twineSoftPressIndication(bounded = true, radius = 24.dp, color = colorA)
    val fDiffBounded = twineSoftPressIndication(bounded = false, radius = 24.dp, color = colorA)
    val fDiffRadius = twineSoftPressIndication(bounded = true, radius = 32.dp, color = colorA)
    val fDiffColor = twineSoftPressIndication(bounded = true, radius = 24.dp, color = colorB)
    val fDiffAlpha =
      twineSoftPressIndication(
        bounded = true,
        radius = 24.dp,
        color = colorA,
        alpha = SoftPressAlpha(pressedAlpha = 0.30f),
      )

    assertEquals(f1, f2)
    assertEquals(f1.hashCode(), f2.hashCode())
    assertNotEquals(f1, fDiffBounded)
    assertNotEquals(f1, fDiffRadius)
    assertNotEquals(f1, fDiffColor)
    assertNotEquals(f1, fDiffAlpha)
  }

  @Test
  fun quickTapAlphaAndBloomStartVisibly() {
    assertTrue(SOFT_PRESS_INITIAL_ALPHA_FRACTION >= 0.4f)
    assertTrue(SOFT_PRESS_ENTER_DURATION_MS <= 60)
    assertTrue(SOFT_PRESS_EXPAND_STIFFNESS >= 400f)
    assertTrue(SOFT_PRESS_MIN_RADIUS_FRACTION >= 0.4f)

    val params = SoftPressBloomParams(center = Offset(200f, 120f), radius = 180f)
    val midAlpha = sampleSoftPressAlpha(params.center + Offset(90f, 0f), params, peakAlpha = 0.28f)
    assertEquals(0.14f, midAlpha, 1e-4f)
  }
}
