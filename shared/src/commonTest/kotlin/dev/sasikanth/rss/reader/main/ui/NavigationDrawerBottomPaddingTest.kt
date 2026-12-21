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
import kotlin.test.Test
import kotlin.test.assertEquals

class NavigationDrawerBottomPaddingTest {

  @Test
  fun defaultBottomPaddingAddsExpandedClearanceToNavBarInset() {
    assertEquals(
      expected = 224.dp,
      actual = expandedDrawerBottomContentPadding(navBarBottomPadding = 24.dp),
    )
    assertEquals(
      expected = 200.dp,
      actual = expandedDrawerBottomContentPadding(navBarBottomPadding = 0.dp),
    )
  }

  @Test
  fun keepsDefaultPaddingWhenActionsBarFitsWithinIt() {
    assertEquals(
      expected = 224.dp,
      actual =
        expandedDrawerBottomContentPadding(
          navBarBottomPadding = 24.dp,
          contextActionsBarHeight = 148.dp,
        ),
    )
    assertEquals(
      expected = 224.dp,
      actual =
        expandedDrawerBottomContentPadding(
          navBarBottomPadding = 24.dp,
          contextActionsBarHeight = 196.dp,
        ),
    )
  }

  @Test
  fun expandsPaddingWhenActionsBarHeightExceedsDefaultClearance() {
    assertEquals(
      expected = 254.dp,
      actual =
        expandedDrawerBottomContentPadding(
          navBarBottomPadding = 24.dp,
          contextActionsBarHeight = 230.dp,
        ),
    )
  }
}
