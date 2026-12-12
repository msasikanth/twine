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

import androidx.annotation.FloatRange
import androidx.annotation.IntRange
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ShapeDefaults
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import androidx.compose.ui.util.lerp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.rectangle

internal const val DefaultCornerSmoothing = 0.6f

internal val TwineShapes =
  Shapes(
    extraSmall = ShapeDefaults.ExtraSmall,
    small = SmoothRoundedCornerShape(8.dp),
    medium = SmoothRoundedCornerShape(12.dp),
    large = SmoothRoundedCornerShape(16.dp),
    extraLarge = SmoothRoundedCornerShape(28.dp),
    largeIncreased = SmoothRoundedCornerShape(20.dp),
    extraLargeIncreased = SmoothRoundedCornerShape(32.dp),
    extraExtraLarge = SmoothRoundedCornerShape(48.dp),
  )

@Immutable
internal class SmoothRoundedCornerShape(
  topStart: CornerSize,
  topEnd: CornerSize,
  bottomEnd: CornerSize,
  bottomStart: CornerSize,
  @param:FloatRange(from = 0.0, to = 1.0) val smoothing: Float = DefaultCornerSmoothing,
) :
  CornerBasedShape(
    topStart = topStart,
    topEnd = topEnd,
    bottomEnd = bottomEnd,
    bottomStart = bottomStart,
  ) {

  init {
    require(smoothing in 0f..1f) { "Corner smoothing must be in 0f..1f, got $smoothing" }
  }

  override fun createOutline(
    size: Size,
    topStart: Float,
    topEnd: Float,
    bottomEnd: Float,
    bottomStart: Float,
    layoutDirection: LayoutDirection,
  ): Outline {
    if (
      size.width <= 0f || size.height <= 0f || !size.width.isFinite() || !size.height.isFinite()
    ) {
      return Outline.Rectangle(size.toRect())
    }
    if (topStart + topEnd + bottomEnd + bottomStart == 0.0f) {
      return Outline.Rectangle(size.toRect())
    }

    val topLeft = if (layoutDirection == LayoutDirection.Ltr) topStart else topEnd
    val topRight = if (layoutDirection == LayoutDirection.Ltr) topEnd else topStart
    val bottomRight = if (layoutDirection == LayoutDirection.Ltr) bottomEnd else bottomStart
    val bottomLeft = if (layoutDirection == LayoutDirection.Ltr) bottomStart else bottomEnd

    if (smoothing <= 0f) {
      return Outline.Rounded(
        RoundRect(
          rect = size.toRect(),
          topLeft = CornerRadius(topLeft),
          topRight = CornerRadius(topRight),
          bottomRight = CornerRadius(bottomRight),
          bottomLeft = CornerRadius(bottomLeft),
        )
      )
    }

    val polygon =
      buildPolygon(
        size = size,
        topStart = topStart,
        topEnd = topEnd,
        bottomEnd = bottomEnd,
        bottomStart = bottomStart,
        layoutDirection = layoutDirection,
      )

    return Outline.Generic(polygon.toComposePath())
  }

  internal fun buildPolygon(
    size: Size,
    topStart: Float,
    topEnd: Float,
    bottomEnd: Float,
    bottomStart: Float,
    layoutDirection: LayoutDirection,
  ): RoundedPolygon {
    val topLeft = if (layoutDirection == LayoutDirection.Ltr) topStart else topEnd
    val topRight = if (layoutDirection == LayoutDirection.Ltr) topEnd else topStart
    val bottomRight = if (layoutDirection == LayoutDirection.Ltr) bottomEnd else bottomStart
    val bottomLeft = if (layoutDirection == LayoutDirection.Ltr) bottomStart else bottomEnd

    val isUniform = topLeft == topRight && topLeft == bottomRight && topLeft == bottomLeft
    return if (isUniform) {
      RoundedPolygon.rectangle(
        width = size.width,
        height = size.height,
        rounding = cornerRounding(topLeft),
        centerX = size.width / 2f,
        centerY = size.height / 2f,
      )
    } else {
      RoundedPolygon.rectangle(
        width = size.width,
        height = size.height,
        perVertexRounding =
          listOf(
            cornerRounding(bottomRight),
            cornerRounding(bottomLeft),
            cornerRounding(topLeft),
            cornerRounding(topRight),
          ),
        centerX = size.width / 2f,
        centerY = size.height / 2f,
      )
    }
  }

  private fun cornerRounding(radius: Float): CornerRounding =
    if (radius <= 0f) {
      CornerRounding.Unrounded
    } else {
      CornerRounding(radius = radius, smoothing = smoothing)
    }

  override fun copy(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
  ): SmoothRoundedCornerShape =
    SmoothRoundedCornerShape(
      topStart = topStart,
      topEnd = topEnd,
      bottomEnd = bottomEnd,
      bottomStart = bottomStart,
      smoothing = smoothing,
    )

  override fun lerp(other: Any?, t: Float): Any? {
    val target =
      when (other) {
        null,
        RectangleShape -> SmoothRoundedCornerShape(0f, smoothing = smoothing)
        is SmoothRoundedCornerShape -> other
        is RoundedCornerShape ->
          SmoothRoundedCornerShape(
            topStart = other.topStart,
            topEnd = other.topEnd,
            bottomEnd = other.bottomEnd,
            bottomStart = other.bottomStart,
            smoothing = 0f,
          )
        else -> return null
      }
    return SmoothRoundedCornerShape(
      topStart = LerpedCornerSize(topStart, target.topStart, t),
      topEnd = LerpedCornerSize(topEnd, target.topEnd, t),
      bottomEnd = LerpedCornerSize(bottomEnd, target.bottomEnd, t),
      bottomStart = LerpedCornerSize(bottomStart, target.bottomStart, t),
      smoothing = lerp(smoothing, target.smoothing, t).coerceIn(0f, 1f),
    )
  }

  override fun toString(): String {
    return "SmoothRoundedCornerShape(topStart = $topStart, topEnd = $topEnd, bottomEnd = " +
      "$bottomEnd, bottomStart = $bottomStart, smoothing = $smoothing)"
  }

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is SmoothRoundedCornerShape) return false

    if (topStart != other.topStart) return false
    if (topEnd != other.topEnd) return false
    if (bottomEnd != other.bottomEnd) return false
    if (bottomStart != other.bottomStart) return false
    if (smoothing != other.smoothing) return false

    return true
  }

  override fun hashCode(): Int {
    var result = topStart.hashCode()
    result = 31 * result + topEnd.hashCode()
    result = 31 * result + bottomEnd.hashCode()
    result = 31 * result + bottomStart.hashCode()
    result = 31 * result + smoothing.hashCode()
    return result
  }
}

@Immutable
private data class LerpedCornerSize(
  private val start: CornerSize,
  private val end: CornerSize,
  private val fraction: Float,
) : CornerSize {
  override fun toPx(shapeSize: Size, density: Density): Float =
    lerp(start.toPx(shapeSize, density), end.toPx(shapeSize, density), fraction).coerceAtLeast(0f)
}

internal fun buildSmoothRectPolygon(
  size: Size,
  radiusPx: Float,
  smoothing: Float = DefaultCornerSmoothing,
  inset: Float = 0f,
): RoundedPolygon {
  val width = (size.width - inset * 2f).coerceAtLeast(0f)
  val height = (size.height - inset * 2f).coerceAtLeast(0f)
  val radius = (radiusPx - inset).coerceIn(0f, minOf(width, height) / 2f)
  return RoundedPolygon.rectangle(
    width = width,
    height = height,
    rounding =
      if (radius <= 0f) {
        CornerRounding.Unrounded
      } else {
        CornerRounding(radius = radius, smoothing = smoothing)
      },
    centerX = size.width / 2f,
    centerY = size.height / 2f,
  )
}

internal fun buildSmoothRectPath(
  size: Size,
  radiusPx: Float,
  inset: Float = 0f,
  smoothing: Float = DefaultCornerSmoothing,
): Path =
  buildSmoothRectPolygon(size, radiusPx, smoothing = smoothing, inset = inset).toComposePath()

internal fun RoundedPolygon.toComposePath(): Path {
  val path = Path()
  val cubics = cubics
  if (cubics.isEmpty()) return path
  val first = cubics[0]
  path.moveTo(first.anchor0X, first.anchor0Y)
  cubics.fastForEach { cubic ->
    path.cubicTo(
      cubic.control0X,
      cubic.control0Y,
      cubic.control1X,
      cubic.control1Y,
      cubic.anchor1X,
      cubic.anchor1Y,
    )
  }
  path.close()
  return path
}

internal fun SmoothRoundedCornerShape(
  corner: CornerSize,
  @FloatRange(from = 0.0, to = 1.0) smoothing: Float = DefaultCornerSmoothing,
): SmoothRoundedCornerShape =
  SmoothRoundedCornerShape(
    topStart = corner,
    topEnd = corner,
    bottomEnd = corner,
    bottomStart = corner,
    smoothing = smoothing,
  )

internal fun SmoothRoundedCornerShape(size: Dp): SmoothRoundedCornerShape =
  SmoothRoundedCornerShape(CornerSize(size))

internal fun SmoothRoundedCornerShape(
  size: Dp,
  @FloatRange(from = 0.0, to = 1.0) smoothing: Float,
): SmoothRoundedCornerShape = SmoothRoundedCornerShape(CornerSize(size), smoothing = smoothing)

internal fun SmoothRoundedCornerShape(size: Float): SmoothRoundedCornerShape =
  SmoothRoundedCornerShape(CornerSize(size))

internal fun SmoothRoundedCornerShape(
  size: Float,
  @FloatRange(from = 0.0, to = 1.0) smoothing: Float,
): SmoothRoundedCornerShape = SmoothRoundedCornerShape(CornerSize(size), smoothing = smoothing)

internal fun SmoothRoundedCornerShape(percent: Int): SmoothRoundedCornerShape =
  SmoothRoundedCornerShape(CornerSize(percent))

internal fun SmoothRoundedCornerShape(
  percent: Int,
  @FloatRange(from = 0.0, to = 1.0) smoothing: Float,
): SmoothRoundedCornerShape = SmoothRoundedCornerShape(CornerSize(percent), smoothing = smoothing)

internal fun SmoothRoundedCornerShape(
  topStart: Dp = 0.dp,
  topEnd: Dp = 0.dp,
  bottomEnd: Dp = 0.dp,
  bottomStart: Dp = 0.dp,
  @FloatRange(from = 0.0, to = 1.0) smoothing: Float = DefaultCornerSmoothing,
): SmoothRoundedCornerShape =
  SmoothRoundedCornerShape(
    topStart = CornerSize(topStart),
    topEnd = CornerSize(topEnd),
    bottomEnd = CornerSize(bottomEnd),
    bottomStart = CornerSize(bottomStart),
    smoothing = smoothing,
  )

internal fun SmoothRoundedCornerShape(
  topStart: Float = 0.0f,
  topEnd: Float = 0.0f,
  bottomEnd: Float = 0.0f,
  bottomStart: Float = 0.0f,
  @FloatRange(from = 0.0, to = 1.0) smoothing: Float = DefaultCornerSmoothing,
): SmoothRoundedCornerShape =
  SmoothRoundedCornerShape(
    topStart = CornerSize(topStart),
    topEnd = CornerSize(topEnd),
    bottomEnd = CornerSize(bottomEnd),
    bottomStart = CornerSize(bottomStart),
    smoothing = smoothing,
  )

internal fun SmoothRoundedCornerShape(
  @IntRange(from = 0, to = 100) topStartPercent: Int = 0,
  @IntRange(from = 0, to = 100) topEndPercent: Int = 0,
  @IntRange(from = 0, to = 100) bottomEndPercent: Int = 0,
  @IntRange(from = 0, to = 100) bottomStartPercent: Int = 0,
  @FloatRange(from = 0.0, to = 1.0) smoothing: Float = DefaultCornerSmoothing,
): SmoothRoundedCornerShape =
  SmoothRoundedCornerShape(
    topStart = CornerSize(topStartPercent),
    topEnd = CornerSize(topEndPercent),
    bottomEnd = CornerSize(bottomEndPercent),
    bottomStart = CornerSize(bottomStartPercent),
    smoothing = smoothing,
  )
