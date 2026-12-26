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

package dev.sasikanth.rss.reader.reader.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.test.Test
import kotlin.test.assertEquals

class ReaderSelectionPillPositionProviderTest {

  private val density = Density(density = 1f)
  private val shadowHorizontalBleed = 32
  private val shadowTopBleed = 24
  private val shadowBottomBleed = 40
  private val margin = 8
  private val screenPad = 12
  private val pillWidth = 280
  private val pillHeight = 52
  private val popupContentSize =
    IntSize(
      width = pillWidth + shadowHorizontalBleed * 2,
      height = pillHeight + shadowTopBleed + shadowBottomBleed,
    )

  @Test
  fun foldedSinglePaneCentersAboveSelection() {
    val localSelection = Rect(left = 100f, top = 300f, right = 300f, bottom = 324f)
    val provider = ReaderSelectionPillPositionProvider(density) { localSelection }
    val anchorBounds = IntRect(left = 0, top = 0, right = 400, bottom = 860)
    val windowSize = IntSize(width = 400, height = 860)

    val offset =
      provider.calculatePosition(anchorBounds, windowSize, LayoutDirection.Ltr, popupContentSize)

    val expectedPillX = 200 - pillWidth / 2
    val expectedPillY = 300 - pillHeight - margin
    assertEquals(expectedPillX - shadowHorizontalBleed, offset.x)
    assertEquals(expectedPillY - shadowTopBleed, offset.y)
  }

  @Test
  fun unfoldedTwoPaneTranslatesLocalBoundsIntoDetailPane() {
    val localSelection = Rect(left = 120f, top = 260f, right = 280f, bottom = 284f)
    val provider = ReaderSelectionPillPositionProvider(density) { localSelection }
    val anchorBounds = IntRect(left = 460, top = 40, right = 852, bottom = 874)
    val windowSize = IntSize(width = 860, height = 882)

    val offset =
      provider.calculatePosition(anchorBounds, windowSize, LayoutDirection.Ltr, popupContentSize)

    val expectedPillX = (460 + 200) - pillWidth / 2
    val expectedPillY = (40 + 260) - pillHeight - margin
    assertEquals(expectedPillX - shadowHorizontalBleed, offset.x)
    assertEquals(expectedPillY - shadowTopBleed, offset.y)
  }

  @Test
  fun unfoldedExpandedSinglePaneCentersInCenteredPagerColumn() {
    val localSelection = Rect(left = 200f, top = 220f, right = 500f, bottom = 244f)
    val provider = ReaderSelectionPillPositionProvider(density) { localSelection }
    val anchorBounds = IntRect(left = 90, top = 36, right = 790, bottom = 874)
    val windowSize = IntSize(width = 880, height = 882)

    val offset =
      provider.calculatePosition(anchorBounds, windowSize, LayoutDirection.Ltr, popupContentSize)

    val expectedPillX = (90 + 350) - pillWidth / 2
    val expectedPillY = (36 + 220) - pillHeight - margin
    assertEquals(expectedPillX - shadowHorizontalBleed, offset.x)
    assertEquals(expectedPillY - shadowTopBleed, offset.y)
  }

  @Test
  fun clampsHorizontallyWithinDetailPaneAndCentersWhenNarrow() {
    val anchorBounds = IntRect(left = 460, top = 40, right = 852, bottom = 874)
    val windowSize = IntSize(width = 860, height = 882)

    val leftSelection = Rect(left = 10f, top = 260f, right = 40f, bottom = 284f)
    val leftOffset =
      ReaderSelectionPillPositionProvider(density) { leftSelection }
        .calculatePosition(anchorBounds, windowSize, LayoutDirection.Ltr, popupContentSize)
    assertEquals((anchorBounds.left + screenPad) - shadowHorizontalBleed, leftOffset.x)

    val rightSelection = Rect(left = 350f, top = 260f, right = 385f, bottom = 284f)
    val rightOffset =
      ReaderSelectionPillPositionProvider(density) { rightSelection }
        .calculatePosition(anchorBounds, windowSize, LayoutDirection.Ltr, popupContentSize)
    assertEquals(
      (anchorBounds.right - pillWidth - screenPad) - shadowHorizontalBleed,
      rightOffset.x,
    )

    val narrowAnchor = IntRect(left = 500, top = 40, right = 760, bottom = 874)
    val narrowSelection = Rect(left = 10f, top = 260f, right = 50f, bottom = 284f)
    val narrowOffset =
      ReaderSelectionPillPositionProvider(density) { narrowSelection }
        .calculatePosition(narrowAnchor, windowSize, LayoutDirection.Ltr, popupContentSize)
    val expectedCenteredX = (narrowAnchor.left + narrowAnchor.right - pillWidth) / 2
    assertEquals(expectedCenteredX - shadowHorizontalBleed, narrowOffset.x)
  }

  @Test
  fun flipsBelowSelectionWhenAboveCrossesFloatingPaneTop() {
    val localSelection = Rect(left = 120f, top = 40f, right = 280f, bottom = 64f)
    val provider = ReaderSelectionPillPositionProvider(density) { localSelection }
    val anchorBounds = IntRect(left = 460, top = 40, right = 852, bottom = 874)
    val windowSize = IntSize(width = 860, height = 882)

    val offset =
      provider.calculatePosition(anchorBounds, windowSize, LayoutDirection.Ltr, popupContentSize)

    val expectedPillY = (anchorBounds.top + 64) + margin
    assertEquals(expectedPillY - shadowTopBleed, offset.y)
  }

  @Test
  fun readsUpdatedSelectionBoundsWithoutRecreatingProvider() {
    var currentSelection = Rect(left = 100f, top = 200f, right = 260f, bottom = 224f)
    val provider = ReaderSelectionPillPositionProvider(density) { currentSelection }
    val anchorBounds = IntRect(left = 460, top = 40, right = 852, bottom = 874)
    val windowSize = IntSize(width = 860, height = 882)

    val firstOffset =
      provider.calculatePosition(anchorBounds, windowSize, LayoutDirection.Ltr, popupContentSize)

    currentSelection = Rect(left = 160f, top = 320f, right = 320f, bottom = 344f)
    val secondOffset =
      provider.calculatePosition(anchorBounds, windowSize, LayoutDirection.Ltr, popupContentSize)

    assertEquals(firstOffset.x + 60, secondOffset.x)
    assertEquals(firstOffset.y + 120, secondOffset.y)
  }
}
