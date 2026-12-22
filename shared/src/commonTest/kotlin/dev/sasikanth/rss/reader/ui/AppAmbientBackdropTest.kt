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

import androidx.compose.ui.graphics.Color
import dev.sasikanth.rss.reader.app.Screen
import dev.sasikanth.rss.reader.app.matchesNavContentKey
import dev.sasikanth.rss.reader.app.matchesNavContentKeyPrefix
import dev.sasikanth.rss.reader.reader.ui.ReaderAmbientBackdropSpec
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

  @Test
  fun splitPaneDynamicColorTarget_retainsSeedAndGuardsOwnerDisposal() {
    val controller = AppAmbientBackdropController()
    val red = Color(0xFFB71C1C)
    val blue = Color(0xFF0D47A1)
    val ownerA = Any()
    val ownerB = Any()

    assertEquals(
      DynamicColorTarget.KeepCurrent,
      controller.resolveDynamicColorTarget(preferReaderOnly = true),
    )

    controller.registerReaderOwner(ownerA)
    controller.updateReaderSeedTransition(fromSeedColor = red, toSeedColor = red, progress = 0f)
    assertEquals(
      DynamicColorTarget.Animated(red),
      controller.resolveDynamicColorTarget(preferReaderOnly = true),
    )

    // Out-of-order disposal of ownerA after ownerB registers must not clobber active reader state.
    controller.registerReaderOwner(ownerB)
    controller.clearReaderSource(ownerToken = ownerA)
    assertTrue(controller.isReaderActive)
    assertEquals(
      DynamicColorTarget.Animated(red),
      controller.resolveDynamicColorTarget(preferReaderOnly = true),
    )

    // Active swipe interpolates continuously.
    controller.updateReaderSeedTransition(fromSeedColor = red, toSeedColor = blue, progress = 0.5f)
    assertEquals(
      DynamicColorTarget.Continuous(red, blue, 0.5f),
      controller.resolveDynamicColorTarget(preferReaderOnly = true),
    )

    // Settling directly from an active swipe avoids a redundant 350ms post-swipe animation.
    controller.updateReaderSeedTransition(fromSeedColor = null, toSeedColor = null, progress = 0f)
    assertEquals(
      DynamicColorTarget.Continuous(null, null, 0f),
      controller.resolveDynamicColorTarget(preferReaderOnly = true),
    )

    // Subsequent discrete article change animates smoothly.
    controller.updateReaderSeedTransition(fromSeedColor = blue, toSeedColor = blue, progress = 0f)
    assertEquals(
      DynamicColorTarget.Animated(blue),
      controller.resolveDynamicColorTarget(preferReaderOnly = true),
    )

    // Switching to a new reader owner mid-swipe resets swiping so the new click animates.
    val ownerC = Any()
    controller.updateReaderSeedTransition(fromSeedColor = red, toSeedColor = blue, progress = 0.5f)
    controller.registerReaderOwner(ownerC)
    assertFalse(controller.isReaderSwiping)
    controller.updateReaderSeedTransition(fromSeedColor = red, toSeedColor = red, progress = 0f)
    assertEquals(
      DynamicColorTarget.Animated(red),
      controller.resolveDynamicColorTarget(preferReaderOnly = true),
    )

    // Closing reader keeps the last viewed article's theme.
    controller.clearReaderSource(ownerToken = ownerC)
    assertFalse(controller.isReaderActive)
    assertEquals(
      DynamicColorTarget.Animated(red),
      controller.resolveDynamicColorTarget(preferReaderOnly = true),
    )

    controller.resetReaderSeed()
    assertEquals(
      DynamicColorTarget.KeepCurrent,
      controller.resolveDynamicColorTarget(preferReaderOnly = true),
    )
  }

  @Test
  fun singlePaneDynamicColorTarget_tracksHomeAndReaderAppropriately() {
    val controller = AppAmbientBackdropController()
    val homeSeed = Color(0xFF1B5E20)
    val readerSeed = Color(0xFF0D47A1)
    val spec =
      ReaderAmbientBackdropSpec(
        imageUrl = "https://example.com/a.jpg",
        maxAlpha = 0.75f,
        allowTonalFallback = false,
      )
    val entry = AmbientSourceEntry(page = 0, postId = "p1", spec = spec)

    controller.updateRootEntryWeight("Main()", isMain = true, isReader = false, weight = 1f)
    controller.updateHomeSource(listOf(entry), { 0f }, { 1f })
    controller.updateHomeSeedTransition(homeSeed, homeSeed, 0f)
    assertEquals(
      DynamicColorTarget.Continuous(homeSeed, homeSeed, 0f),
      controller.resolveDynamicColorTarget(preferReaderOnly = false),
    )

    // Navigate into Reader.
    controller.updateRootEntryWeight("Reader(p1)", isMain = false, isReader = true, weight = 1f)
    controller.updateReaderSource(listOf(entry), { 0f }, emptyMap(), ownerToken = Any())
    controller.updateReaderSeedTransition(readerSeed, readerSeed, 0f)
    assertEquals(
      DynamicColorTarget.Animated(readerSeed),
      controller.resolveDynamicColorTarget(preferReaderOnly = false),
    )

    // Return to Home with featured posts → follows Home seed.
    controller.updateRootEntryWeight("Reader(p1)", isMain = false, isReader = true, weight = 0f)
    assertEquals(
      DynamicColorTarget.Continuous(homeSeed, homeSeed, 0f),
      controller.resolveDynamicColorTarget(preferReaderOnly = false),
    )

    // Single-pane without featured posts keeps last Reader seed.
    controller.clearHomeSource()
    controller.updateRootEntryWeight("Reader(p2)", isMain = false, isReader = true, weight = 1f)
    controller.updateReaderSeedTransition(readerSeed, readerSeed, 0f)
    controller.clearReaderSource()
    controller.updateRootEntryWeight("Reader(p2)", isMain = false, isReader = true, weight = 0f)
    assertEquals(
      DynamicColorTarget.Animated(readerSeed),
      controller.resolveDynamicColorTarget(preferReaderOnly = false),
    )
  }
}
