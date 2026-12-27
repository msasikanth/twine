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

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
class DirectionAwareDropdownMenuPositionProviderTest {

  private val density = Density(density = 1f)

  @Test
  fun placesBelowAnchorWithPositiveOffset() {
    val provider =
      DirectionAwareDropdownMenuPositionProvider(
        contentOffset = DpOffset(x = 0.dp, y = 8.dp),
        density = density,
      )
    val anchor = IntRect(left = 40, top = 120, right = 140, bottom = 160)
    val window = IntSize(width = 400, height = 800)
    val popupSize = IntSize(width = 216, height = 300)

    val offset = provider.calculatePosition(anchor, window, LayoutDirection.Ltr, popupSize)

    assertEquals(40, offset.x)
    assertEquals(168, offset.y)
    assertEquals(0f, provider.transformOrigin.pivotFractionY)
  }

  @Test
  fun placesAboveAnchorWithGapWhenInsufficientSpaceBelow() {
    val provider =
      DirectionAwareDropdownMenuPositionProvider(
        contentOffset = DpOffset(x = 0.dp, y = 8.dp),
        density = density,
      )
    val anchor = IntRect(left = 40, top = 620, right = 140, bottom = 660)
    val window = IntSize(width = 400, height = 800)
    val popupSize = IntSize(width = 216, height = 400)

    val offset = provider.calculatePosition(anchor, window, LayoutDirection.Ltr, popupSize)

    assertEquals(40, offset.x)
    assertEquals(anchor.top - 8, offset.y + popupSize.height)
    assertEquals(1f, provider.transformOrigin.pivotFractionY)
  }

  @Test
  fun keepsZeroOffsetFlushBelowAndAbove() {
    val provider =
      DirectionAwareDropdownMenuPositionProvider(contentOffset = DpOffset.Zero, density = density)
    val window = IntSize(width = 400, height = 800)
    val popupSize = IntSize(width = 216, height = 300)

    val belowAnchor = IntRect(left = 40, top = 120, right = 140, bottom = 160)
    val belowOffset =
      provider.calculatePosition(belowAnchor, window, LayoutDirection.Ltr, popupSize)
    assertEquals(belowAnchor.bottom, belowOffset.y)

    val aboveAnchor = IntRect(left = 40, top = 600, right = 140, bottom = 640)
    val aboveOffset =
      provider.calculatePosition(aboveAnchor, window, LayoutDirection.Ltr, popupSize)
    assertEquals(aboveAnchor.top, aboveOffset.y + popupSize.height)
  }

  @Test
  fun alignsHorizontallyForLtrRtlAndRightEdgeFlip() {
    val provider =
      DirectionAwareDropdownMenuPositionProvider(
        contentOffset = DpOffset(x = 0.dp, y = 8.dp),
        density = density,
      )
    val window = IntSize(width = 400, height = 800)
    val popupSize = IntSize(width = 216, height = 200)

    val rightEdgeAnchor = IntRect(left = 300, top = 120, right = 380, bottom = 160)
    val flippedLtr =
      provider.calculatePosition(rightEdgeAnchor, window, LayoutDirection.Ltr, popupSize)
    assertEquals(rightEdgeAnchor.right - popupSize.width, flippedLtr.x)

    val rtlAnchor = IntRect(left = 240, top = 120, right = 340, bottom = 160)
    val rtlOffset = provider.calculatePosition(rtlAnchor, window, LayoutDirection.Rtl, popupSize)
    assertEquals(rtlAnchor.right - popupSize.width, rtlOffset.x)

    val rtlLeftEdgeAnchor = IntRect(left = 20, top = 120, right = 100, bottom = 160)
    val flippedRtl =
      provider.calculatePosition(rtlLeftEdgeAnchor, window, LayoutDirection.Rtl, popupSize)
    assertEquals(rtlLeftEdgeAnchor.left, flippedRtl.x)
  }

  @Test
  fun compensatesShadowPaddingWithoutShiftingVisibleMenuBounds() {
    val shadowPadH = 8
    val shadowPadV = 12
    val provider =
      DirectionAwareDropdownMenuPositionProvider(
        contentOffset = DpOffset(x = 0.dp, y = 8.dp),
        density = density,
        shadowPaddingHorizontal = shadowPadH,
        shadowPaddingVertical = shadowPadV,
      )
    val window = IntSize(width = 400, height = 800)
    val menuSize = IntSize(width = 216, height = 300)
    val paddedPopupSize =
      IntSize(width = menuSize.width + shadowPadH * 2, height = menuSize.height + shadowPadV * 2)

    val belowAnchor = IntRect(left = 40, top = 120, right = 140, bottom = 160)
    val belowOffset =
      provider.calculatePosition(belowAnchor, window, LayoutDirection.Ltr, paddedPopupSize)
    assertEquals(belowAnchor.left - shadowPadH, belowOffset.x)
    assertEquals(belowAnchor.bottom + 8 - shadowPadV, belowOffset.y)
    assertEquals(
      shadowPadV.toFloat() / paddedPopupSize.height,
      provider.transformOrigin.pivotFractionY,
    )

    val aboveAnchor = IntRect(left = 300, top = 620, right = 380, bottom = 660)
    val aboveOffset =
      provider.calculatePosition(aboveAnchor, window, LayoutDirection.Ltr, paddedPopupSize)
    assertEquals(aboveAnchor.right - menuSize.width - shadowPadH, aboveOffset.x)
    assertEquals(aboveAnchor.top - 8 - menuSize.height - shadowPadV, aboveOffset.y)
    assertEquals(
      (menuSize.height + shadowPadV).toFloat() / paddedPopupSize.height,
      provider.transformOrigin.pivotFractionY,
    )
  }
}
