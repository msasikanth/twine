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

package dev.sasikanth.rss.reader.feeds.ui

import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class FeedGroupHeaderShapeTest {

  @Test
  fun bottomCornerRadiusInterpolatesSmoothlyDuringFinalCollapseWindow() {
    assertEquals(16.dp, expandedGroupHeaderBottomCornerRadius(0f))
    assertEquals(12.dp, expandedGroupHeaderBottomCornerRadius(0.1f))
    assertEquals(8.dp, expandedGroupHeaderBottomCornerRadius(0.2f))
    assertEquals(4.dp, expandedGroupHeaderBottomCornerRadius(0.3f))
    assertEquals(0.dp, expandedGroupHeaderBottomCornerRadius(0.4f))
    assertEquals(0.dp, expandedGroupHeaderBottomCornerRadius(1f))
  }

  @Test
  fun bottomCornerRadiusClampsOutOfRangeProgress() {
    assertEquals(16.dp, expandedGroupHeaderBottomCornerRadius(-0.25f))
    assertEquals(0.dp, expandedGroupHeaderBottomCornerRadius(1.5f))
  }

  @Test
  fun headerShapeReusesStaticEndpointsAndInterpolatesInBetween() {
    val flatShape = expandedGroupHeaderShape(0.dp)
    val roundedShape = expandedGroupHeaderShape(16.dp)
    val midShape = expandedGroupHeaderShape(8.dp)

    assertSame(flatShape, expandedGroupHeaderShape(0.005.dp))
    assertSame(roundedShape, expandedGroupHeaderShape(15.995.dp))
    assertEquals(
      SmoothRoundedCornerShape(
        topStart = 16.dp,
        topEnd = 16.dp,
        bottomEnd = 8.dp,
        bottomStart = 8.dp,
      ),
      midShape,
    )
  }
}
