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

package dev.sasikanth.rss.reader.main.ui

import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.app.FoldablePaneOuterHorizontalPadding
import dev.sasikanth.rss.reader.app.InlineNavRailWidth
import kotlin.test.Test
import kotlin.test.assertEquals

class InlineNavigationToggleGeometryTest {

  @Test
  fun toggleButtonIsHorizontallyCenteredInCollapsedRail() {
    assertEquals(
      expected = InlineNavRailWidth / 2,
      actual = InlineNavToggleButtonStartPadding + InlineNavToggleButtonSize / 2,
    )
  }

  @Test
  fun toggleButtonMatchesExpandedFloatingPaneLeadingInset() {
    assertEquals(
      expected = 12.dp,
      actual = InlineNavToggleButtonStartPadding - FoldablePaneOuterHorizontalPadding,
    )
  }

  @Test
  fun toggleButtonIsVerticallyCenteredInHeader() {
    assertEquals(
      expected = InlineNavToggleHeaderHeight,
      actual = InlineNavToggleButtonTopPadding * 2 + InlineNavToggleButtonSize,
    )
  }
}
