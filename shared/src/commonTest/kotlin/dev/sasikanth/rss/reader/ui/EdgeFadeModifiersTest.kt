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

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class EdgeFadeModifiersTest {

  @Test
  fun edgeToEdgeBottomFadeProducesEqualModifierForSameState() {
    val listState = LazyListState()

    val first = Modifier.edgeToEdgeBottomFade(scrollableState = listState)
    val second = Modifier.edgeToEdgeBottomFade(scrollableState = listState)

    assertEquals(first, second)
    assertEquals(first.hashCode(), second.hashCode())
  }

  @Test
  fun edgeToEdgeBottomFadeDiffersForDifferentStateOrParameters() {
    val firstState = LazyListState()
    val secondState = LazyListState()

    assertNotEquals(
      Modifier.edgeToEdgeBottomFade(scrollableState = firstState),
      Modifier.edgeToEdgeBottomFade(scrollableState = secondState),
    )
    assertNotEquals(
      Modifier.edgeToEdgeBottomFade(scrollableState = firstState, extraFadeHeight = 24.dp),
      Modifier.edgeToEdgeBottomFade(scrollableState = firstState, extraFadeHeight = 32.dp),
    )
    assertNotEquals(
      Modifier.edgeToEdgeBottomFade(scrollableState = firstState, includeNavigationBarInset = true),
      Modifier.edgeToEdgeBottomFade(scrollableState = firstState, includeNavigationBarInset = false),
    )
  }

  @Test
  fun edgeToEdgeVerticalFadeProducesEqualModifierForSameState() {
    val listState = LazyListState()

    val first = Modifier.edgeToEdgeVerticalFade(listState = listState)
    val second = Modifier.edgeToEdgeVerticalFade(listState = listState)

    assertEquals(first, second)
    assertEquals(first.hashCode(), second.hashCode())
  }

  @Test
  fun edgeToEdgeVerticalFadeDiffersForDifferentStateOrParameters() {
    val firstState = LazyListState()
    val secondState = LazyListState()

    assertNotEquals(
      Modifier.edgeToEdgeVerticalFade(listState = firstState),
      Modifier.edgeToEdgeVerticalFade(listState = secondState),
    )
    assertNotEquals(
      Modifier.edgeToEdgeVerticalFade(listState = firstState, topFadeDistance = 24.dp),
      Modifier.edgeToEdgeVerticalFade(listState = firstState, topFadeDistance = 36.dp),
    )
    assertNotEquals(
      Modifier.edgeToEdgeVerticalFade(listState = firstState, includeStatusBarInset = true),
      Modifier.edgeToEdgeVerticalFade(listState = firstState, includeStatusBarInset = false),
    )
  }

  @Test
  fun verticalAlphaEdgeFadeOnlyAddsCutoutLayerWhenNeeded() {
    val withoutCutout = Modifier.verticalAlphaEdgeFade(bottomFadeHeightPx = 32f)
    val withCutout =
      Modifier.verticalAlphaEdgeFade(
        topFadeSolidPx = 24f,
        topFadeDistancePx = 36f,
        useAlphaCutoutTopProvider = { true },
      )

    assertEquals(1, withoutCutout.foldIn(0) { count, _ -> count + 1 })
    assertEquals(2, withCutout.foldIn(0) { count, _ -> count + 1 })
  }
}
