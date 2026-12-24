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

import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.material3.ShapeDefaults
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SmoothRoundedCornerShapeTest {

  private val density = Density(density = 1f)

  private fun RoundedPolygon.minDistanceToContour(
    x: Float,
    y: Float,
    samplesPerCubic: Int = 32,
  ): Float {
    var minDist = Float.POSITIVE_INFINITY
    for (cubic in cubics) {
      var prevX = cubic.anchor0X
      var prevY = cubic.anchor0Y
      for (i in 1..samplesPerCubic) {
        val t = i / samplesPerCubic.toFloat()
        val inv = 1f - t
        val px =
          inv * inv * inv * cubic.anchor0X +
            3f * inv * inv * t * cubic.control0X +
            3f * inv * t * t * cubic.control1X +
            t * t * t * cubic.anchor1X
        val py =
          inv * inv * inv * cubic.anchor0Y +
            3f * inv * inv * t * cubic.control0Y +
            3f * inv * t * t * cubic.control1Y +
            t * t * t * cubic.anchor1Y
        val dist = pointToSegmentDistance(x, y, prevX, prevY, px, py)
        if (dist < minDist) minDist = dist
        prevX = px
        prevY = py
      }
    }
    return minDist
  }

  private fun pointToSegmentDistance(
    px: Float,
    py: Float,
    ax: Float,
    ay: Float,
    bx: Float,
    by: Float,
  ): Float {
    val dx = bx - ax
    val dy = by - ay
    val lenSq = dx * dx + dy * dy
    if (lenSq == 0f) return hypot(px - ax, py - ay)
    val t = (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0f, 1f)
    return hypot(px - (ax + t * dx), py - (ay + t * dy))
  }

  private fun SmoothRoundedCornerShape.buildResolvedPolygon(
    size: Size,
    layoutDirection: LayoutDirection,
  ): RoundedPolygon {
    var ts = topStart.toPx(size, density)
    var te = topEnd.toPx(size, density)
    var be = bottomEnd.toPx(size, density)
    var bs = bottomStart.toPx(size, density)
    val minDim = size.minDimension
    if (ts + bs > minDim) {
      val scale = minDim / (ts + bs)
      ts *= scale
      bs *= scale
    }
    if (te + be > minDim) {
      val scale = minDim / (te + be)
      te *= scale
      be *= scale
    }
    return buildPolygon(size, ts, te, be, bs, layoutDirection)
  }

  @Test
  fun zeroCornersAndEmptySizesReturnRectangleOutline() {
    val zeroShape = SmoothRoundedCornerShape(0.dp)
    assertIs<Outline.Rectangle>(
      zeroShape.createOutline(Size(120f, 80f), LayoutDirection.Ltr, density)
    )

    val roundedShape = SmoothRoundedCornerShape(16.dp)
    assertIs<Outline.Rectangle>(roundedShape.createOutline(Size.Zero, LayoutDirection.Ltr, density))
    assertIs<Outline.Rectangle>(
      roundedShape.createOutline(Size(0f, 80f), LayoutDirection.Ltr, density)
    )
    assertIs<Outline.Rectangle>(
      roundedShape.createOutline(Size(120f, 0f), LayoutDirection.Ltr, density)
    )
  }

  @Test
  fun zeroSmoothingUsesRoundedOutlineFastPath() {
    val shape = SmoothRoundedCornerShape(16.dp, smoothing = 0f)
    val outline =
      assertIs<Outline.Rounded>(shape.createOutline(Size(120f, 80f), LayoutDirection.Ltr, density))
    assertEquals(16f, outline.roundRect.topLeftCornerRadius.x, 1e-3f)
    assertEquals(16f, outline.roundRect.bottomRightCornerRadius.x, 1e-3f)
  }

  @Test
  fun asymmetricTopStartRoundsTopLeftInLtrAndTopRightInRtl() {
    val shape = SmoothRoundedCornerShape(topStart = 24.dp)
    val size = Size(120f, 80f)

    val ltrPolygon = shape.buildResolvedPolygon(size, LayoutDirection.Ltr)
    val ltrBounds = ltrPolygon.calculateBounds()
    assertEquals(0f, ltrBounds[0], 0.5f)
    assertEquals(0f, ltrBounds[1], 0.5f)
    assertEquals(size.width, ltrBounds[2], 0.5f)
    assertEquals(size.height, ltrBounds[3], 0.5f)

    assertTrue(
      ltrPolygon.minDistanceToContour(0f, 0f) > 5f,
      "Top-left should be rounded away from (0, 0) in LTR",
    )
    assertTrue(
      ltrPolygon.minDistanceToContour(size.width, 0f) < 0.1f,
      "Top-right should stay sharp in LTR",
    )
    assertTrue(
      ltrPolygon.minDistanceToContour(size.width, size.height) < 0.1f,
      "Bottom-right should stay sharp in LTR",
    )
    assertTrue(
      ltrPolygon.minDistanceToContour(0f, size.height) < 0.1f,
      "Bottom-left should stay sharp in LTR",
    )

    val rtlPolygon = shape.buildResolvedPolygon(size, LayoutDirection.Rtl)
    assertTrue(rtlPolygon.minDistanceToContour(0f, 0f) < 0.1f, "Top-left should stay sharp in RTL")
    assertTrue(
      rtlPolygon.minDistanceToContour(size.width, 0f) > 5f,
      "Top-right should be rounded away from (width, 0) in RTL",
    )
    assertTrue(
      rtlPolygon.minDistanceToContour(size.width, size.height) < 0.1f,
      "Bottom-right should stay sharp in RTL",
    )
    assertTrue(
      rtlPolygon.minDistanceToContour(0f, size.height) < 0.1f,
      "Bottom-left should stay sharp in RTL",
    )
  }

  @Test
  fun asymmetricBottomEndRoundsBottomRightInLtrAndBottomLeftInRtl() {
    val shape = SmoothRoundedCornerShape(bottomEnd = 24.dp)
    val size = Size(120f, 80f)

    val ltrPolygon = shape.buildResolvedPolygon(size, LayoutDirection.Ltr)
    assertTrue(ltrPolygon.minDistanceToContour(0f, 0f) < 0.1f)
    assertTrue(ltrPolygon.minDistanceToContour(size.width, 0f) < 0.1f)
    assertTrue(
      ltrPolygon.minDistanceToContour(size.width, size.height) > 5f,
      "Bottom-right should be rounded in LTR",
    )
    assertTrue(ltrPolygon.minDistanceToContour(0f, size.height) < 0.1f)

    val rtlPolygon = shape.buildResolvedPolygon(size, LayoutDirection.Rtl)
    assertTrue(rtlPolygon.minDistanceToContour(0f, 0f) < 0.1f)
    assertTrue(rtlPolygon.minDistanceToContour(size.width, 0f) < 0.1f)
    assertTrue(rtlPolygon.minDistanceToContour(size.width, size.height) < 0.1f)
    assertTrue(
      rtlPolygon.minDistanceToContour(0f, size.height) > 5f,
      "Bottom-left should be rounded in RTL",
    )
  }

  @Test
  fun smoothCornerCurveExtendsFurtherAlongEdgesThanCircularArc() {
    val size = Size(200f, 120f)
    val radius = 24f
    val smoothPolygon =
      SmoothRoundedCornerShape(radius, smoothing = 1f)
        .buildResolvedPolygon(size, LayoutDirection.Ltr)
    val unsmoothedPolygon =
      SmoothRoundedCornerShape(radius, smoothing = 0f)
        .buildResolvedPolygon(size, LayoutDirection.Ltr)

    // On a circular corner of radius r, the top edge meets the arc at (r, 0).
    // With smoothing = 1, the flanking curve departs the top edge at (2r, 0), so (r, 0) lies
    // well outside the smoothed contour.
    assertTrue(
      unsmoothedPolygon.minDistanceToContour(radius, 0f) < 0.05f,
      "Unsmoothed corner should still touch the top edge at x = radius",
    )
    assertTrue(
      smoothPolygon.minDistanceToContour(radius, 0f) > 0.5f,
      "Smoothed corner should already curve inward away from (radius, 0)",
    )
    assertTrue(
      smoothPolygon.cubics.size > unsmoothedPolygon.cubics.size,
      "Smoothed corners add flanking cubics compared to unsmoothed circular corners",
    )
  }

  @Test
  fun oversizedCornersClampCleanlyWithinBounds() {
    val shape = SmoothRoundedCornerShape(200.dp)
    val size = Size(100f, 60f)
    val polygon = shape.buildResolvedPolygon(size, LayoutDirection.Ltr)
    val bounds = polygon.calculateBounds()
    assertTrue(bounds[0] >= -0.5f)
    assertTrue(bounds[1] >= -0.5f)
    assertTrue(bounds[2] <= size.width + 0.5f)
    assertTrue(bounds[3] <= size.height + 0.5f)
    assertTrue(polygon.cubics.isNotEmpty())
  }

  @Test
  fun copyPreservesSmoothingAndUpdatesSelectedCorners() {
    val original = SmoothRoundedCornerShape(28.dp, smoothing = 0.75f)
    val topOnly = original.copy(bottomStart = ZeroCornerSize, bottomEnd = ZeroCornerSize)

    assertEquals(0.75f, topOnly.smoothing)
    assertEquals(CornerSize(28.dp), topOnly.topStart)
    assertEquals(CornerSize(28.dp), topOnly.topEnd)
    assertEquals(ZeroCornerSize, topOnly.bottomStart)
    assertEquals(ZeroCornerSize, topOnly.bottomEnd)
  }

  @Test
  fun equalityAndHashCodeIncludeSmoothing() {
    val a = SmoothRoundedCornerShape(16.dp, smoothing = 0.6f)
    val b = SmoothRoundedCornerShape(16.dp, smoothing = 0.6f)
    val c = SmoothRoundedCornerShape(16.dp, smoothing = 0.4f)

    assertEquals(a, b)
    assertEquals(a.hashCode(), b.hashCode())
    assertNotEquals(a, c)
  }

  @Test
  fun invalidSmoothingIsRejected() {
    assertFailsWith<IllegalArgumentException> { SmoothRoundedCornerShape(16.dp, smoothing = -0.1f) }
    assertFailsWith<IllegalArgumentException> { SmoothRoundedCornerShape(16.dp, smoothing = 1.1f) }
    assertFailsWith<IllegalArgumentException> {
      SmoothRoundedCornerShape(16.dp, smoothing = Float.NaN)
    }
  }

  @Test
  fun lerpInterpolatesAcrossShapesAndClampsOvershoot() {
    val start = SmoothRoundedCornerShape(12.dp, smoothing = 0.6f)
    val end = RoundedCornerShape(24.dp)

    val mid = assertIs<SmoothRoundedCornerShape>(start.lerp(end, 0.5f))
    assertEquals(0.3f, mid.smoothing, 1e-4f)
    assertEquals(18f, mid.topStart.toPx(Size(100f, 100f), density), 1e-3f)

    val rectMid = assertIs<SmoothRoundedCornerShape>(start.lerp(RectangleShape, 0.5f))
    assertEquals(0.6f, rectMid.smoothing, 1e-4f)
    assertEquals(6f, rectMid.topStart.toPx(Size(100f, 100f), density), 1e-3f)

    val overshoot = assertIs<SmoothRoundedCornerShape>(start.lerp(end, 1.25f))
    assertEquals(0f, overshoot.smoothing)
    assertIs<Outline.Rounded>(
      overshoot.createOutline(Size(100f, 100f), LayoutDirection.Ltr, density)
    )

    val undershoot = assertIs<SmoothRoundedCornerShape>(start.lerp(RectangleShape, 1.25f))
    assertEquals(0f, undershoot.topStart.toPx(Size(100f, 100f), density), 1e-3f)
  }

  @Test
  fun factoryOverloadsResolveUnambiguously() {
    assertEquals(SmoothRoundedCornerShape(CornerSize(16.dp)), SmoothRoundedCornerShape(16.dp))
    assertEquals(SmoothRoundedCornerShape(CornerSize(16f)), SmoothRoundedCornerShape(16f))
    assertEquals(SmoothRoundedCornerShape(CornerSize(25)), SmoothRoundedCornerShape(25))
    assertEquals(
      SmoothRoundedCornerShape(CornerSize(16.dp), smoothing = 0.4f),
      SmoothRoundedCornerShape(16.dp, 0.4f),
    )
    assertEquals(
      SmoothRoundedCornerShape(CornerSize(16f), smoothing = 0.4f),
      SmoothRoundedCornerShape(16f, 0.4f),
    )
    assertEquals(
      SmoothRoundedCornerShape(CornerSize(25), smoothing = 0.4f),
      SmoothRoundedCornerShape(25, 0.4f),
    )
    assertEquals(
      SmoothRoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
      SmoothRoundedCornerShape(
        topStart = CornerSize(12.dp),
        topEnd = CornerSize(12.dp),
        bottomEnd = CornerSize(0.dp),
        bottomStart = CornerSize(0.dp),
      ),
    )
    assertEquals(
      SmoothRoundedCornerShape(topStart = 12f, topEnd = 12f),
      SmoothRoundedCornerShape(
        topStart = CornerSize(12f),
        topEnd = CornerSize(12f),
        bottomEnd = CornerSize(0f),
        bottomStart = CornerSize(0f),
      ),
    )
    assertEquals(
      SmoothRoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50),
      SmoothRoundedCornerShape(
        topStart = CornerSize(50),
        topEnd = CornerSize(0),
        bottomEnd = CornerSize(0),
        bottomStart = CornerSize(50),
      ),
    )
  }

  @Test
  fun twineShapesUsesSmoothCornersFromSmallUpwardAndKeepsExtraSmallStandard() {
    assertEquals(ShapeDefaults.ExtraSmall, TwineShapes.extraSmall)
    assertEquals(SmoothRoundedCornerShape(8.dp), TwineShapes.small)
    assertEquals(SmoothRoundedCornerShape(12.dp), TwineShapes.medium)
    assertEquals(SmoothRoundedCornerShape(16.dp), TwineShapes.large)
    assertEquals(SmoothRoundedCornerShape(20.dp), TwineShapes.largeIncreased)
    assertEquals(SmoothRoundedCornerShape(28.dp), TwineShapes.extraLarge)
    assertEquals(SmoothRoundedCornerShape(32.dp), TwineShapes.extraLargeIncreased)
    assertEquals(SmoothRoundedCornerShape(48.dp), TwineShapes.extraExtraLarge)
  }

  @Test
  fun buildSmoothRectPolygonRespectsPositiveAndNegativeInset() {
    val size = Size(48f, 48f)

    val insetPolygon = buildSmoothRectPolygon(size, radiusPx = 12f, inset = 2f)
    val insetBounds = insetPolygon.calculateBounds()
    assertEquals(2f, insetBounds[0], 0.5f)
    assertEquals(2f, insetBounds[1], 0.5f)
    assertEquals(46f, insetBounds[2], 0.5f)
    assertEquals(46f, insetBounds[3], 0.5f)
    assertTrue(
      insetPolygon.minDistanceToContour(2f, 2f) > 2f,
      "Inset border corner should stay rounded away from inset corner (2, 2)",
    )

    val expandedPolygon = buildSmoothRectPolygon(size, radiusPx = 12f, inset = -2f)
    val expandedBounds = expandedPolygon.calculateBounds()
    assertEquals(-2f, expandedBounds[0], 0.5f)
    assertEquals(-2f, expandedBounds[1], 0.5f)
    assertEquals(50f, expandedBounds[2], 0.5f)
    assertEquals(50f, expandedBounds[3], 0.5f)
  }

  @Test
  fun animatedRoundedRectShapeHandlesZeroEmptyAndDynamicRadius() {
    var radius = 0.dp
    val shape = AnimatedRoundedRectShape(cornerRadius = { radius }, smoothing = 0f)
    val size = Size(100f, 60f)

    assertIs<Outline.Rectangle>(shape.createOutline(size, LayoutDirection.Ltr, density))

    radius = 16.dp
    assertIs<Outline.Rectangle>(shape.createOutline(Size.Zero, LayoutDirection.Ltr, density))
    assertIs<Outline.Rectangle>(
      shape.createOutline(Size(Float.NaN, 60f), LayoutDirection.Ltr, density)
    )

    val rounded = assertIs<Outline.Rounded>(shape.createOutline(size, LayoutDirection.Ltr, density))
    assertEquals(16f, rounded.roundRect.topLeftCornerRadius.x, 1e-3f)

    radius = 80.dp
    val clamped = assertIs<Outline.Rounded>(shape.createOutline(size, LayoutDirection.Ltr, density))
    assertEquals(30f, clamped.roundRect.topLeftCornerRadius.x, 1e-3f)
  }

  @Test
  fun buildSmoothRectPolygonWithRectRoundsOnlyRequestedCorners() {
    val rect = Rect(left = 10f, top = 20f, right = 130f, bottom = 52f)

    val startRounded =
      buildSmoothRectPolygon(rect = rect, topLeftRadiusPx = 12f, bottomLeftRadiusPx = 12f)
    val startBounds = startRounded.calculateBounds()
    assertEquals(rect.left, startBounds[0], 0.5f)
    assertEquals(rect.top, startBounds[1], 0.5f)
    assertEquals(rect.right, startBounds[2], 0.5f)
    assertEquals(rect.bottom, startBounds[3], 0.5f)
    assertTrue(startRounded.minDistanceToContour(rect.left, rect.top) > 2f)
    assertTrue(startRounded.minDistanceToContour(rect.left, rect.bottom) > 2f)
    assertTrue(startRounded.minDistanceToContour(rect.right, rect.top) < 0.1f)
    assertTrue(startRounded.minDistanceToContour(rect.right, rect.bottom) < 0.1f)

    val endRounded =
      buildSmoothRectPolygon(rect = rect, topRightRadiusPx = 12f, bottomRightRadiusPx = 12f)
    assertTrue(endRounded.minDistanceToContour(rect.left, rect.top) < 0.1f)
    assertTrue(endRounded.minDistanceToContour(rect.left, rect.bottom) < 0.1f)
    assertTrue(endRounded.minDistanceToContour(rect.right, rect.top) > 2f)
    assertTrue(endRounded.minDistanceToContour(rect.right, rect.bottom) > 2f)

    val clamped =
      buildSmoothRectPolygon(
        rect = Rect(left = 0f, top = 0f, right = 20f, bottom = 16f),
        topLeftRadiusPx = 40f,
        topRightRadiusPx = 40f,
        bottomRightRadiusPx = 40f,
        bottomLeftRadiusPx = 40f,
      )
    val clampedBounds = clamped.calculateBounds()
    assertTrue(clampedBounds[0] >= -0.5f)
    assertTrue(clampedBounds[1] >= -0.5f)
    assertTrue(clampedBounds[2] <= 20.5f)
    assertTrue(clampedBounds[3] <= 16.5f)
  }
}
