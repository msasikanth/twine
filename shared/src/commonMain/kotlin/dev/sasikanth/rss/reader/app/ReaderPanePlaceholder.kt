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

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.ui.AppTheme
import kotlin.math.ceil

@Composable
internal fun ReaderPanePlaceholder(isFloatingPaneLayout: Boolean, modifier: Modifier = Modifier) {
  FloatingPaneContainer(
    modifier = modifier,
    enabled = isFloatingPaneLayout,
    outerPadding = foldableTwoPaneEndPadding(),
    insetSides = WindowInsetsSides.Top + WindowInsetsSides.Bottom + WindowInsetsSides.End,
  ) {
    WovenPaneBackdrop(
      weaveColor = AppTheme.colorScheme.onSurface,
      isDarkTheme = AppTheme.isDark,
      modifier = Modifier.fillMaxSize(),
    )
  }
}

@Composable
private fun WovenPaneBackdrop(
  weaveColor: Color,
  isDarkTheme: Boolean,
  modifier: Modifier = Modifier,
) {
  Spacer(
    modifier =
      modifier.clipToBounds().drawWithCache {
        val width = size.width
        val height = size.height
        if (width <= 0f || height <= 0f) {
          return@drawWithCache onDrawBehind {}
        }

        val pitch = WovenPitch.toPx()
        val hw = WovenRibbonHalfWidth.toPx()
        val strokePx = WovenStrokeWidth.toPx()
        val cx = width * 0.5f
        val cy = height * 0.5f

        val halfW = width * 0.5f
        val halfH = height * 0.5f

        val edgeAlpha = if (isDarkTheme) 0.006f else 0.004f
        val midAlpha = if (isDarkTheme) 0.018f else 0.013f
        val peakAlpha = if (isDarkTheme) 0.030f else 0.023f
        val rimAlpha = if (isDarkTheme) 0.020f else 0.015f
        val rimColor = weaveColor.copy(alpha = rimAlpha)

        fun uvToXy(u: Float, v: Float): Offset =
          Offset(cx + (u - v) * InvSqrt2, cy + (u + v) * InvSqrt2)

        val maxGridIndex =
          ceil(((halfW + halfH) * InvSqrt2 + pitch) / pitch).toInt().coerceAtMost(MaxWovenGridIndex)

        val segments = buildList {
          for (i in -maxGridIndex..maxGridIndex) {
            for (j in -maxGridIndex..maxGridIndex) {
              val uc = i * pitch
              val vc = j * pitch
              val center = uvToXy(uc, vc)
              if (
                center.x < cx - halfW - pitch ||
                  center.x > cx + halfW + pitch ||
                  center.y < cy - halfH - pitch ||
                  center.y > cy + halfH + pitch
              ) {
                continue
              }

              val p0: Offset
              val p1: Offset
              val p2: Offset
              val p3: Offset
              val gradStart: Offset
              val gradEnd: Offset
              val e1Start: Offset
              val e1End: Offset
              val e2Start: Offset
              val e2End: Offset

              if ((i + j) % 2 == 0) {
                val u0 = (i - 1) * pitch + hw - 0.5f
                val u1 = (i + 1) * pitch - hw + 0.5f
                p0 = uvToXy(u0, vc - hw)
                p1 = uvToXy(u1, vc - hw)
                p2 = uvToXy(u1, vc + hw)
                p3 = uvToXy(u0, vc + hw)
                gradStart = uvToXy(u0, vc)
                gradEnd = uvToXy(u1, vc)
                e1Start = p0
                e1End = p1
                e2Start = p3
                e2End = p2
              } else {
                val v0 = (j - 1) * pitch + hw - 0.5f
                val v1 = (j + 1) * pitch - hw + 0.5f
                p0 = uvToXy(uc - hw, v0)
                p1 = uvToXy(uc + hw, v0)
                p2 = uvToXy(uc + hw, v1)
                p3 = uvToXy(uc - hw, v1)
                gradStart = uvToXy(uc, v0)
                gradEnd = uvToXy(uc, v1)
                e1Start = p0
                e1End = p3
                e2Start = p1
                e2End = p2
              }

              val path =
                Path().apply {
                  moveTo(p0.x, p0.y)
                  lineTo(p1.x, p1.y)
                  lineTo(p2.x, p2.y)
                  lineTo(p3.x, p3.y)
                  close()
                }
              val brush =
                Brush.linearGradient(
                  0.00f to weaveColor.copy(alpha = edgeAlpha),
                  0.22f to weaveColor.copy(alpha = midAlpha),
                  0.50f to weaveColor.copy(alpha = peakAlpha),
                  0.78f to weaveColor.copy(alpha = midAlpha),
                  1.00f to weaveColor.copy(alpha = edgeAlpha),
                  start = gradStart,
                  end = gradEnd,
                )
              add(
                WovenPaneSegment(
                  path = path,
                  brush = brush,
                  edge1Start = e1Start,
                  edge1End = e1End,
                  edge2Start = e2Start,
                  edge2End = e2End,
                )
              )
            }
          }
        }

        onDrawBehind {
          for (i in segments.indices) {
            val seg = segments[i]
            drawPath(path = seg.path, brush = seg.brush)
            drawLine(
              color = rimColor,
              start = seg.edge1Start,
              end = seg.edge1End,
              strokeWidth = strokePx,
            )
            drawLine(
              color = rimColor,
              start = seg.edge2Start,
              end = seg.edge2End,
              strokeWidth = strokePx,
            )
          }
        }
      }
  )
}

private data class WovenPaneSegment(
  val path: Path,
  val brush: Brush,
  val edge1Start: Offset,
  val edge1End: Offset,
  val edge2Start: Offset,
  val edge2End: Offset,
)

private val WovenPitch = 56.dp
private val WovenRibbonHalfWidth = 11.dp
private val WovenStrokeWidth = 1.dp
private const val InvSqrt2 = 0.70710677f
private const val MaxWovenGridIndex = 24

@Preview
@Composable
private fun ReaderPanePlaceholderLightPreview() {
  AppTheme(useDarkTheme = false) {
    ReaderPanePlaceholder(isFloatingPaneLayout = true, modifier = Modifier.size(640.dp, 480.dp))
  }
}

@Preview
@Composable
private fun ReaderPanePlaceholderDarkPreview() {
  AppTheme(useDarkTheme = true) {
    ReaderPanePlaceholder(isFloatingPaneLayout = true, modifier = Modifier.size(640.dp, 480.dp))
  }
}
