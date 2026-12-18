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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LiquidGlassTest {

  @Test
  fun lightBackdropCollapsedOpticalTokensUseSmokedDarkGlassDefaults() {
    val surface = Color(0xFF021E27)
    val surfaceLow = Color(0xFF042731)
    val backdrop = Color(0xFFF4EEDC)

    val tokens =
      resolveFloatingGlassOpticalTokens(
        isDarkTheme = false,
        isAmoled = false,
        surfaceColor = surface,
        surfaceContainerLow = surfaceLow,
        backdropColor = backdrop,
        expandedFraction = 0f,
      )

    assertEquals(surface.copy(alpha = 0.36f), tokens.tintColor)
    assertEquals(backdrop, tokens.backgroundColor)
    assertEquals(surfaceLow, tokens.fallbackColor)
    assertEquals(0.48f, tokens.specularIntensity, 1e-4f)
    assertEquals(0.32f, tokens.ambientResponse, 1e-4f)
    assertEquals(0.14f, tokens.contrast, 1e-4f)
    assertEquals(-0.52f, tokens.whitePoint, 1e-4f)
    assertEquals(1.85f, tokens.chromaMultiplier, 1e-4f)
    assertEquals(0.42f, tokens.chromaticAberrationStrength, 1e-4f)
    assertEquals(0.15f, tokens.edgeOutlineTopAndBottomStrength, 1e-4f)
    assertEquals(0.38f, tokens.rimHighlightIntensity, 1e-4f)
    assertEquals(1.dp, tokens.rimHighlightWidth)
    assertEquals(0.24f, tokens.rimHighlightSides, 1e-4f)
  }

  @Test
  fun darkCollapsedOpticalTokensUseCalibratedDarkDefaults() {
    val surface = Color(0xFF021E27)
    val surfaceLow = Color(0xFF042731)
    val backdrop = Color(0xFF021E27)

    val tokens =
      resolveFloatingGlassOpticalTokens(
        isDarkTheme = true,
        isAmoled = false,
        surfaceColor = surface,
        surfaceContainerLow = surfaceLow,
        backdropColor = backdrop,
        expandedFraction = 0f,
      )

    assertEquals(surface.copy(alpha = 0.34f), tokens.tintColor)
    assertEquals(backdrop, tokens.backgroundColor)
    assertEquals(surfaceLow, tokens.fallbackColor)
    assertEquals(0.44f, tokens.specularIntensity, 1e-4f)
    assertEquals(0.32f, tokens.ambientResponse, 1e-4f)
    assertEquals(0.06f, tokens.contrast, 1e-4f)
    assertEquals(-0.18f, tokens.whitePoint, 1e-4f)
    assertEquals(1.75f, tokens.chromaMultiplier, 1e-4f)
    assertEquals(0.42f, tokens.chromaticAberrationStrength, 1e-4f)
    assertEquals(0.15f, tokens.edgeOutlineTopAndBottomStrength, 1e-4f)
    assertEquals(0.32f, tokens.rimHighlightIntensity, 1e-4f)
    assertEquals(1.dp, tokens.rimHighlightWidth)
    assertEquals(0.22f, tokens.rimHighlightSides, 1e-4f)
  }

  @Test
  fun darkAmoledCollapsedOpticalTokensIncreaseTintAlpha() {
    val tokens =
      resolveFloatingGlassOpticalTokens(
        isDarkTheme = true,
        isAmoled = true,
        surfaceColor = Color.Black,
        surfaceContainerLow = Color.Black,
        backdropColor = Color.Black,
        expandedFraction = 0f,
      )

    assertEquals(Color.Black.copy(alpha = 0.42f), tokens.tintColor)
    assertEquals(Color.Black, tokens.backgroundColor)
    assertEquals(Color.Black, tokens.fallbackColor)
  }

  @Test
  fun expandedOpticalTokensClampsAndIncreasesTintOpacity() {
    val lightBackdrop = Color(0xFFFFFFFF)
    val darkSurface = Color(0xFF101412)
    val darkSurfaceLow = Color(0xFF181C1A)

    val lightExpanded =
      resolveFloatingGlassOpticalTokens(
        isDarkTheme = false,
        isAmoled = false,
        surfaceColor = darkSurface,
        surfaceContainerLow = darkSurfaceLow,
        backdropColor = lightBackdrop,
        expandedFraction = 1f,
      )
    val lightClampedHigh =
      resolveFloatingGlassOpticalTokens(
        isDarkTheme = false,
        isAmoled = false,
        surfaceColor = darkSurface,
        surfaceContainerLow = darkSurfaceLow,
        backdropColor = lightBackdrop,
        expandedFraction = 1.8f,
      )
    val lightClampedLow =
      resolveFloatingGlassOpticalTokens(
        isDarkTheme = false,
        isAmoled = false,
        surfaceColor = darkSurface,
        surfaceContainerLow = darkSurfaceLow,
        backdropColor = lightBackdrop,
        expandedFraction = -0.4f,
      )
    val lightCollapsed =
      resolveFloatingGlassOpticalTokens(
        isDarkTheme = false,
        isAmoled = false,
        surfaceColor = darkSurface,
        surfaceContainerLow = darkSurfaceLow,
        backdropColor = lightBackdrop,
        expandedFraction = 0f,
      )

    assertEquals(darkSurfaceLow.copy(alpha = 0.76f), lightExpanded.tintColor)
    assertEquals(0f, lightExpanded.chromaticAberrationStrength, 1e-4f)
    assertEquals(lightExpanded, lightClampedHigh)
    assertEquals(lightCollapsed, lightClampedLow)

    val darkExpanded =
      resolveFloatingGlassOpticalTokens(
        isDarkTheme = true,
        isAmoled = false,
        surfaceColor = darkSurface,
        surfaceContainerLow = darkSurfaceLow,
        backdropColor = darkSurface,
        expandedFraction = 1f,
      )
    assertEquals(darkSurfaceLow.copy(alpha = 0.76f), darkExpanded.tintColor)
    assertEquals(0f, darkExpanded.chromaticAberrationStrength, 1e-4f)
  }

  @Test
  fun unspecifiedColorsFallBackSafelyToOpaqueThemeDefaults() {
    val lightTokens =
      resolveFloatingGlassOpticalTokens(
        isDarkTheme = false,
        isAmoled = false,
        surfaceColor = Color.Unspecified,
        surfaceContainerLow = Color.Unspecified,
        backdropColor = Color.Unspecified,
      )
    assertEquals(Color.Black, lightTokens.fallbackColor)
    assertEquals(Color.White, lightTokens.backgroundColor)
    assertEquals(Color.Black.copy(alpha = 0.36f), lightTokens.tintColor)

    val darkTokens =
      resolveFloatingGlassOpticalTokens(
        isDarkTheme = true,
        isAmoled = false,
        surfaceColor = Color.Unspecified,
        surfaceContainerLow = Color.Unspecified,
        backdropColor = Color.Unspecified,
      )
    assertEquals(Color.Black, darkTokens.fallbackColor)
    assertEquals(Color.Black, darkTokens.backgroundColor)
    assertEquals(Color.Black.copy(alpha = 0.34f), darkTokens.tintColor)
  }

  @Test
  fun accessibilitySettingsSanitizeFallbackColorAndPropagateFlags() {
    val translucentFallback = Color(0xFF123456).copy(alpha = 0.5f)
    val configured =
      resolveGlassAccessibilitySettings(
        flags = PlatformGlassAccessibilityFlags(reduceTransparency = true, increaseContrast = true),
        fallbackColor = translucentFallback,
      )

    assertTrue(configured.reduceTransparency)
    assertTrue(configured.increaseContrast)
    assertEquals(Color(0xFF123456), configured.reducedTransparencyFallbackColor)

    val unspecified =
      resolveGlassAccessibilitySettings(
        flags =
          PlatformGlassAccessibilityFlags(reduceTransparency = false, increaseContrast = false),
        fallbackColor = Color.Unspecified,
      )
    assertFalse(unspecified.reduceTransparency)
    assertFalse(unspecified.increaseContrast)
    assertNull(unspecified.reducedTransparencyFallbackColor)
  }

  @Test
  fun floatingGlassShadowAlphaScalesAndClamps() {
    assertEquals(0f, resolveFloatingGlassShadowAlpha(-0.5f), 1e-4f)
    assertEquals(0.325f, resolveFloatingGlassShadowAlpha(0.5f), 1e-4f)
    assertEquals(0.65f, resolveFloatingGlassShadowAlpha(1f), 1e-4f)
    assertEquals(1f, resolveFloatingGlassShadowAlpha(2f), 1e-4f)
  }

  @Test
  fun adaptiveGlassOpticalTokensSwitchAcrossLightDarkAndAmoled() {
    val lightSurface = Color(0xFFFDFBF6)
    val lightContainerHigh = Color(0xFFE7E2D8)
    val lightPrimaryContainer = Color(0xFFD0C4F4)
    val lightBackdrop = Color(0xFFF4EEDC)
    val lightTokens =
      resolveAdaptiveGlassOpticalTokens(
        isDarkTheme = false,
        isAmoled = false,
        surfaceColor = lightSurface,
        surfaceContainerHigh = lightContainerHigh,
        backdropColor = lightBackdrop,
        primaryContainer = lightPrimaryContainer,
      )
    assertEquals(
      lerp(lightContainerHigh, lightPrimaryContainer, 0.32f).copy(alpha = 0.28f),
      lightTokens.tintColor,
    )
    assertEquals(lightContainerHigh, lightTokens.fallbackColor)
    assertEquals(lightBackdrop, lightTokens.backgroundColor)
    assertEquals(0.16f, lightTokens.whitePoint, 1e-4f)
    assertEquals(0.48f, lightTokens.chromaticAberrationStrength, 1e-4f)
    assertEquals(Color.Black.copy(alpha = 0.10f), lightTokens.edgeOutlineColor)
    assertEquals(0.50f, lightTokens.rimHighlightIntensity, 1e-4f)

    val lightTokensWithoutPrimary =
      resolveAdaptiveGlassOpticalTokens(
        isDarkTheme = false,
        isAmoled = false,
        surfaceColor = lightSurface,
        surfaceContainerHigh = lightContainerHigh,
        backdropColor = lightBackdrop,
      )
    assertEquals(lightContainerHigh.copy(alpha = 0.28f), lightTokensWithoutPrimary.tintColor)

    val darkSurface = Color(0xFF021E27)
    val darkContainerHigh = Color(0xFF0B2F3B)
    val darkBackdrop = Color(0xFF021E27)
    val darkTokens =
      resolveAdaptiveGlassOpticalTokens(
        isDarkTheme = true,
        isAmoled = false,
        surfaceColor = darkSurface,
        surfaceContainerHigh = darkContainerHigh,
        backdropColor = darkBackdrop,
      )
    assertEquals(darkContainerHigh.copy(alpha = 0.34f), darkTokens.tintColor)
    assertEquals(darkContainerHigh, darkTokens.fallbackColor)
    assertEquals(darkBackdrop, darkTokens.backgroundColor)
    assertEquals(-0.16f, darkTokens.whitePoint, 1e-4f)
    assertEquals(0.48f, darkTokens.chromaticAberrationStrength, 1e-4f)

    val amoledTokens =
      resolveAdaptiveGlassOpticalTokens(
        isDarkTheme = true,
        isAmoled = true,
        surfaceColor = Color.Black,
        surfaceContainerHigh = Color.Black,
        backdropColor = Color.Black,
      )
    assertEquals(Color.Black.copy(alpha = 0.42f), amoledTokens.tintColor)

    val lightFallback =
      resolveAdaptiveGlassOpticalTokens(
        isDarkTheme = false,
        isAmoled = false,
        surfaceColor = Color.Unspecified,
        surfaceContainerHigh = Color.Unspecified,
        backdropColor = Color.Unspecified,
      )
    assertEquals(Color(0xFFEAEAEA).copy(alpha = 0.28f), lightFallback.tintColor)
    assertEquals(Color(0xFFEAEAEA), lightFallback.fallbackColor)
    assertEquals(Color.White, lightFallback.backgroundColor)

    val darkFallback =
      resolveAdaptiveGlassOpticalTokens(
        isDarkTheme = true,
        isAmoled = false,
        surfaceColor = Color.Unspecified,
        surfaceContainerHigh = Color.Unspecified,
        backdropColor = Color.Unspecified,
      )
    assertEquals(Color.Black.copy(alpha = 0.34f), darkFallback.tintColor)
    assertEquals(Color.Black, darkFallback.fallbackColor)
    assertEquals(Color.Black, darkFallback.backgroundColor)
  }

  @Test
  fun inverseGlassOpticalTokensStayProminentAcrossPolarities() {
    val lightInverse = Color(0xFF1F2421)
    val lightBackdrop = Color(0xFFF7F5EE)
    val lightTokens =
      resolveInverseGlassOpticalTokens(
        isDarkTheme = false,
        inverseSurfaceColor = lightInverse,
        backdropColor = lightBackdrop,
      )
    assertEquals(lightInverse.copy(alpha = 0.44f), lightTokens.tintColor)
    assertEquals(lightInverse, lightTokens.fallbackColor)
    assertEquals(lightBackdrop, lightTokens.backgroundColor)
    assertEquals(-0.50f, lightTokens.whitePoint, 1e-4f)
    assertEquals(0.45f, lightTokens.chromaticAberrationStrength, 1e-4f)

    val darkInverse = Color(0xFFEAECE6)
    val darkBackdrop = Color(0xFF0E1110)
    val darkTokens =
      resolveInverseGlassOpticalTokens(
        isDarkTheme = true,
        inverseSurfaceColor = darkInverse,
        backdropColor = darkBackdrop,
      )
    assertEquals(darkInverse.copy(alpha = 0.46f), darkTokens.tintColor)
    assertEquals(darkInverse, darkTokens.fallbackColor)
    assertEquals(darkBackdrop, darkTokens.backgroundColor)
    assertEquals(0.36f, darkTokens.whitePoint, 1e-4f)
    assertEquals(0.45f, darkTokens.chromaticAberrationStrength, 1e-4f)
    assertEquals(0.52f, darkTokens.rimHighlightIntensity, 1e-4f)

    val lightFallback =
      resolveInverseGlassOpticalTokens(
        isDarkTheme = false,
        inverseSurfaceColor = Color.Unspecified,
        backdropColor = Color.Unspecified,
      )
    assertEquals(Color.Black.copy(alpha = 0.44f), lightFallback.tintColor)
    assertEquals(Color.Black, lightFallback.fallbackColor)
    assertEquals(Color.White, lightFallback.backgroundColor)

    val darkFallback =
      resolveInverseGlassOpticalTokens(
        isDarkTheme = true,
        inverseSurfaceColor = Color.Unspecified,
        backdropColor = Color.Unspecified,
      )
    assertEquals(Color.White.copy(alpha = 0.46f), darkFallback.tintColor)
    assertEquals(Color.White, darkFallback.fallbackColor)
    assertEquals(Color.Black, darkFallback.backgroundColor)
  }
}
