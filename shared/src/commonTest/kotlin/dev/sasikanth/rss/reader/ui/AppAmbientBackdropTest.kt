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

import dev.sasikanth.rss.reader.app.Screen
import dev.sasikanth.rss.reader.app.matchesNavContentKey
import dev.sasikanth.rss.reader.app.matchesNavContentKeyPrefix
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AppAmbientBackdropTest {

  private fun assertFloatEquals(expected: Float, actual: Float, tolerance: Float = 1e-4f) {
    assertTrue(
      abs(expected - actual) <= tolerance,
      "Expected $expected (+/- $tolerance) but was $actual",
    )
  }

  @Test
  fun zeroWeightsProduceEmptyCompositeState() {
    val state =
      resolveAmbientCompositeState(
        homeWeight = 0f,
        homeTargets = listOf(AmbientLayerTarget("https://example.com/a.jpg", 0.75f, 0f)),
        readerWeight = 0f,
        readerTargets = listOf(AmbientLayerTarget("https://example.com/b.jpg", 1f, 0.5f)),
      )

    assertFloatEquals(0f, state.containerBlurredAlpha)
    assertFloatEquals(0f, state.fallbackAlpha)
    assertTrue(state.layers.isEmpty())
  }

  @Test
  fun singleTargetPreservesAlphaAndFullLayerWeight() {
    val url = "https://example.com/hero.jpg"
    val state =
      resolveAmbientCompositeState(
        homeWeight = 1f,
        homeTargets = listOf(AmbientLayerTarget(url, blurredAlpha = 0.75f, fallbackAlpha = 0f)),
        readerWeight = 0f,
        readerTargets = emptyList(),
      )

    assertFloatEquals(0.75f, state.containerBlurredAlpha)
    assertFloatEquals(0f, state.fallbackAlpha)
    assertEquals(listOf(AmbientCompositeLayer(imageUrl = url, alpha = 1f)), state.layers)
  }

  @Test
  fun duplicateUrlAcrossHomeAndReaderDeduplicatesWithoutMidpointDip() {
    val sharedUrl = "https://example.com/shared.jpg"
    val state =
      resolveAmbientCompositeState(
        homeWeight = 0.4f,
        homeTargets = listOf(AmbientLayerTarget(sharedUrl, blurredAlpha = 1f, fallbackAlpha = 0f)),
        readerWeight = 0.6f,
        readerTargets = listOf(AmbientLayerTarget(sharedUrl, blurredAlpha = 1f, fallbackAlpha = 0f)),
      )

    assertEquals(1, state.layers.size)
    assertEquals(sharedUrl, state.layers.first().imageUrl)
    assertFloatEquals(1f, state.layers.first().alpha)
    assertFloatEquals(1f, state.containerBlurredAlpha)
  }

  @Test
  fun distinctUrlsComputeSequentialOverBlendWeights() {
    val homeUrl = "https://example.com/home.jpg"
    val readerUrl = "https://example.com/reader.jpg"
    val state =
      resolveAmbientCompositeState(
        homeWeight = 0.25f,
        homeTargets = listOf(AmbientLayerTarget(homeUrl, blurredAlpha = 0.8f, fallbackAlpha = 0f)),
        readerWeight = 0.75f,
        readerTargets =
          listOf(AmbientLayerTarget(readerUrl, blurredAlpha = 0.8f, fallbackAlpha = 0f)),
      )

    // Total blurred weight = 0.25 * 0.8 + 0.75 * 0.8 = 0.8.
    // Layer 0 (home): w0 / w0 = 1.0; Layer 1 (reader): 0.6 / 0.8 = 0.75.
    assertFloatEquals(0.8f, state.containerBlurredAlpha)
    assertEquals(2, state.layers.size)
    assertEquals(homeUrl, state.layers[0].imageUrl)
    assertFloatEquals(1f, state.layers[0].alpha)
    assertEquals(readerUrl, state.layers[1].imageUrl)
    assertFloatEquals(0.75f, state.layers[1].alpha)
  }

  @Test
  fun blankUrlsContributeOnlyFallbackAlpha() {
    val state =
      resolveAmbientCompositeState(
        homeWeight = 0f,
        homeTargets = emptyList(),
        readerWeight = 1f,
        readerTargets = listOf(AmbientLayerTarget("   ", blurredAlpha = 0f, fallbackAlpha = 0.6f)),
      )

    assertFloatEquals(0f, state.containerBlurredAlpha)
    assertFloatEquals(0.6f, state.fallbackAlpha)
    assertTrue(state.layers.isEmpty())
  }

  @Test
  fun matchesNavContentKeyHandlesNavigation3Formats() {
    assertTrue("MainHome".matchesNavContentKey(Screen.MainHome))
    assertTrue(
      "MainHome:class dev.sasikanth.rss.reader.app.Screen.MainHome"
        .matchesNavContentKey(Screen.MainHome)
    )
    assertTrue(
      "(MainHome, class dev.sasikanth.rss.reader.app.Screen.MainHome)"
        .matchesNavContentKey(Screen.MainHome)
    )
    assertFalse(
      "MainSettings:class dev.sasikanth.rss.reader.app.Screen.MainSettings"
        .matchesNavContentKey(Screen.MainHome)
    )
    assertTrue("Reader(post1):class Screen.Reader".matchesNavContentKeyPrefix("Reader("))
    assertTrue("(Reader(post1), class Screen.Reader)".matchesNavContentKeyPrefix("Reader("))
    assertFalse("MainHome:class Screen.MainHome".matchesNavContentKeyPrefix("Reader("))
  }

  @Test
  fun rootEntryWeightsTrackEntriesByContentKey() {
    val controller = AppAmbientBackdropController()
    controller.updateRootEntryWeight(
      contentKey = "Reader(post1):class Screen.Reader",
      isMain = false,
      isReader = true,
      weight = 1f,
    )
    controller.updateRootEntryWeight(
      contentKey = "Reader(post2):class Screen.Reader",
      isMain = false,
      isReader = true,
      weight = 1f,
    )
    assertFloatEquals(1f, controller.readerRootWeight)

    controller.updateRootEntryWeight(
      contentKey = "Reader(post1):class Screen.Reader",
      isMain = false,
      isReader = true,
      weight = 0f,
    )
    assertFloatEquals(1f, controller.readerRootWeight)

    controller.updateRootEntryWeight(
      contentKey = "Reader(post2):class Screen.Reader",
      isMain = false,
      isReader = true,
      weight = 0f,
    )
    assertFloatEquals(0f, controller.readerRootWeight)
  }
}
