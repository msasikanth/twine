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

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import dev.chrisbanes.haze.glass.ChromaticAberrationMode
import dev.chrisbanes.haze.glass.ContinuousRoundedCornerShape
import dev.chrisbanes.haze.glass.GlassAccessibilitySettings
import dev.chrisbanes.haze.glass.GlassOptics
import dev.chrisbanes.haze.glass.GlassStyle
import dev.chrisbanes.haze.glass.LocalGlassAccessibilitySettings
import dev.chrisbanes.haze.glass.OpticalSizePoint
import dev.chrisbanes.haze.glass.OpticalSizeValue
import dev.chrisbanes.haze.glass.RefractionProfile
import dev.chrisbanes.haze.glass.SurfaceProfile
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform

internal val LocalLiquidGlassEnabled = staticCompositionLocalOf { platform is Platform.Apple }

@Immutable
internal data class PlatformGlassAccessibilityFlags(
  val reduceTransparency: Boolean = false,
  val increaseContrast: Boolean = false,
)

internal val LocalPlatformGlassAccessibilityFlags = compositionLocalOf {
  PlatformGlassAccessibilityFlags()
}

@Composable
internal expect fun rememberPlatformGlassAccessibilityFlags(): PlatformGlassAccessibilityFlags

internal fun resolveGlassAccessibilitySettings(
  flags: PlatformGlassAccessibilityFlags,
  fallbackColor: Color,
): GlassAccessibilitySettings {
  val sanitizedFallbackColor = fallbackColor.takeIf { it.isSpecified }?.copy(alpha = 1f)
  return GlassAccessibilitySettings(
    reduceTransparency = flags.reduceTransparency,
    increaseContrast = flags.increaseContrast,
    reducedTransparencyFallbackColor = sanitizedFallbackColor,
  )
}

@Composable
internal fun ProvideGlassAccessibility(fallbackColor: Color, content: @Composable () -> Unit) {
  val flags = LocalPlatformGlassAccessibilityFlags.current
  val settings =
    remember(flags, fallbackColor) { resolveGlassAccessibilitySettings(flags, fallbackColor) }
  CompositionLocalProvider(LocalGlassAccessibilitySettings provides settings, content = content)
}

internal fun resolveFloatingGlassShadowAlpha(baseAlpha: Float): Float =
  (baseAlpha * 0.65f).coerceIn(0f, 1f)

private val FloatingGlassLightPosition = BiasAlignment(horizontalBias = 0f, verticalBias = 8f)

private val FloatingGlassOptics =
  GlassOptics.regular.copy(
    refractionStrength = 0.78f,
    refractionHeightFraction = 0.28f,
    refractionDisplacement = 20.dp,
    depth = OpticalSizeValue.Fixed(1f),
    blurRadius =
      OpticalSizeValue.Responsive(
        OpticalSizePoint(64.dp, 4.5.dp),
        OpticalSizePoint(176.dp, 20.dp),
        OpticalSizePoint(220.dp, 24.dp),
      ),
    refractionFoldStrength = 0f,
    refractionDetailIntensity = 0f,
    refractionProfile = RefractionProfile.Surface,
  )

private val CompactGlassOptics =
  GlassOptics.regular.copy(
    refractionStrength = 0.78f,
    refractionHeightFraction = 0.34f,
    refractionDisplacement = 18.dp,
    depth = OpticalSizeValue.Fixed(1f),
    blurRadius = OpticalSizeValue.Fixed(4.dp),
    refractionFoldStrength = 0f,
    refractionDetailIntensity = 0f,
    refractionProfile = RefractionProfile.Surface,
  )

@Immutable
internal data class FloatingGlassOpticalTokens(
  val tintColor: Color,
  val backgroundColor: Color,
  val fallbackColor: Color,
  val specularIntensity: Float,
  val edgeShadow: Color,
  val ambientResponse: Float,
  val contrast: Float,
  val whitePoint: Float,
  val chromaMultiplier: Float,
  val chromaticAberrationStrength: Float,
  val edgeOutlineColor: Color,
  val edgeOutlineWidth: Dp,
  val edgeOutlineTopAndBottomStrength: Float,
  val rimHighlightIntensity: Float,
  val rimHighlightWidth: Dp,
  val rimHighlightSides: Float,
)

internal fun resolveFloatingGlassOpticalTokens(
  isDarkTheme: Boolean,
  isAmoled: Boolean,
  surfaceColor: Color,
  surfaceContainerLow: Color,
  backdropColor: Color,
  expandedFraction: Float = 0f,
): FloatingGlassOpticalTokens {
  val clampedExpanded = expandedFraction.coerceIn(0f, 1f)
  val collapsedTintAlpha =
    when {
      isDarkTheme && isAmoled -> 0.42f
      isDarkTheme -> 0.34f
      else -> 0.36f
    }
  val expandedTintAlpha = 0.76f
  val tintAlpha = lerp(collapsedTintAlpha, expandedTintAlpha, clampedExpanded)
  val chromaticAberrationStrength = lerp(0.42f, 0f, clampedExpanded)

  val safeSurface = if (surfaceColor.isSpecified) surfaceColor else Color.Black
  val opaqueFallback =
    surfaceContainerLow.takeIf { it.isSpecified }?.copy(alpha = 1f) ?: Color.Black
  val defaultBackdrop = if (isDarkTheme) Color.Black else Color.White
  val opaqueBackdrop = backdropColor.takeIf { it.isSpecified }?.copy(alpha = 1f) ?: defaultBackdrop
  val tintColor = lerp(safeSurface, opaqueFallback, clampedExpanded).copy(alpha = tintAlpha)

  return if (isDarkTheme) {
    FloatingGlassOpticalTokens(
      tintColor = tintColor,
      backgroundColor = opaqueBackdrop,
      fallbackColor = opaqueFallback,
      specularIntensity = 0.44f,
      edgeShadow = Color.Black.copy(alpha = 0.16f),
      ambientResponse = 0.32f,
      contrast = 0.06f,
      whitePoint = -0.18f,
      chromaMultiplier = 1.75f,
      chromaticAberrationStrength = chromaticAberrationStrength,
      edgeOutlineColor = Color.Black.copy(alpha = 0.18f),
      edgeOutlineWidth = 0.5.dp,
      edgeOutlineTopAndBottomStrength = 0.15f,
      rimHighlightIntensity = 0.32f,
      rimHighlightWidth = 1.dp,
      rimHighlightSides = 0.22f,
    )
  } else {
    FloatingGlassOpticalTokens(
      tintColor = tintColor,
      backgroundColor = opaqueBackdrop,
      fallbackColor = opaqueFallback,
      specularIntensity = 0.48f,
      edgeShadow = Color.Black.copy(alpha = 0.16f),
      ambientResponse = 0.32f,
      contrast = 0.14f,
      whitePoint = -0.52f,
      chromaMultiplier = 1.85f,
      chromaticAberrationStrength = chromaticAberrationStrength,
      edgeOutlineColor = Color.Black.copy(alpha = 0.16f),
      edgeOutlineWidth = 0.5.dp,
      edgeOutlineTopAndBottomStrength = 0.15f,
      rimHighlightIntensity = 0.38f,
      rimHighlightWidth = 1.dp,
      rimHighlightSides = 0.24f,
    )
  }
}

internal fun resolveAdaptiveGlassOpticalTokens(
  isDarkTheme: Boolean,
  isAmoled: Boolean,
  surfaceColor: Color,
  surfaceContainerHigh: Color,
  backdropColor: Color,
  primaryContainer: Color = Color.Unspecified,
): FloatingGlassOpticalTokens {
  val defaultSurface = if (isDarkTheme) Color.Black else Color.White
  val defaultFallback = if (isDarkTheme) Color.Black else Color(0xFFEAEAEA)
  val opaqueFallback =
    surfaceContainerHigh.takeIf { it.isSpecified }?.copy(alpha = 1f) ?: defaultFallback
  val opaqueBackdrop = backdropColor.takeIf { it.isSpecified }?.copy(alpha = 1f) ?: defaultSurface

  return if (isDarkTheme) {
    val tintAlpha = if (isAmoled) 0.42f else 0.34f
    FloatingGlassOpticalTokens(
      tintColor = opaqueFallback.copy(alpha = tintAlpha),
      backgroundColor = opaqueBackdrop,
      fallbackColor = opaqueFallback,
      specularIntensity = 0.44f,
      edgeShadow = Color.Black.copy(alpha = 0.16f),
      ambientResponse = 0.32f,
      contrast = 0.06f,
      whitePoint = -0.16f,
      chromaMultiplier = 1.75f,
      chromaticAberrationStrength = 0.48f,
      edgeOutlineColor = Color.Black.copy(alpha = 0.18f),
      edgeOutlineWidth = 0.5.dp,
      edgeOutlineTopAndBottomStrength = 0.15f,
      rimHighlightIntensity = 0.34f,
      rimHighlightWidth = 1.dp,
      rimHighlightSides = 0.22f,
    )
  } else {
    val lightTintBase =
      if (primaryContainer.isSpecified) lerp(opaqueFallback, primaryContainer, 0.32f)
      else opaqueFallback
    FloatingGlassOpticalTokens(
      tintColor = lightTintBase.copy(alpha = 0.28f),
      backgroundColor = opaqueBackdrop,
      fallbackColor = opaqueFallback,
      specularIntensity = 0.48f,
      edgeShadow = Color.Black.copy(alpha = 0.12f),
      ambientResponse = 0.34f,
      contrast = 0.04f,
      whitePoint = 0.16f,
      chromaMultiplier = 1.65f,
      chromaticAberrationStrength = 0.48f,
      edgeOutlineColor = Color.Black.copy(alpha = 0.10f),
      edgeOutlineWidth = 0.5.dp,
      edgeOutlineTopAndBottomStrength = 0.25f,
      rimHighlightIntensity = 0.50f,
      rimHighlightWidth = 1.dp,
      rimHighlightSides = 0.26f,
    )
  }
}

internal fun resolveInverseGlassOpticalTokens(
  isDarkTheme: Boolean,
  inverseSurfaceColor: Color,
  backdropColor: Color,
): FloatingGlassOpticalTokens {
  val defaultInverseSurface = if (isDarkTheme) Color.White else Color.Black
  val defaultBackdrop = if (isDarkTheme) Color.Black else Color.White
  val opaqueInverseSurface =
    inverseSurfaceColor.takeIf { it.isSpecified }?.copy(alpha = 1f) ?: defaultInverseSurface
  val opaqueBackdrop = backdropColor.takeIf { it.isSpecified }?.copy(alpha = 1f) ?: defaultBackdrop

  return if (isDarkTheme) {
    FloatingGlassOpticalTokens(
      tintColor = opaqueInverseSurface.copy(alpha = 0.46f),
      backgroundColor = opaqueBackdrop,
      fallbackColor = opaqueInverseSurface,
      specularIntensity = 0.48f,
      edgeShadow = Color.Black.copy(alpha = 0.12f),
      ambientResponse = 0.36f,
      contrast = 0.02f,
      whitePoint = 0.36f,
      chromaMultiplier = 1.55f,
      chromaticAberrationStrength = 0.45f,
      edgeOutlineColor = Color.Black.copy(alpha = 0.12f),
      edgeOutlineWidth = 0.5.dp,
      edgeOutlineTopAndBottomStrength = 0.20f,
      rimHighlightIntensity = 0.52f,
      rimHighlightWidth = 1.dp,
      rimHighlightSides = 0.32f,
    )
  } else {
    FloatingGlassOpticalTokens(
      tintColor = opaqueInverseSurface.copy(alpha = 0.44f),
      backgroundColor = opaqueBackdrop,
      fallbackColor = opaqueInverseSurface,
      specularIntensity = 0.46f,
      edgeShadow = Color.Black.copy(alpha = 0.16f),
      ambientResponse = 0.32f,
      contrast = 0.14f,
      whitePoint = -0.50f,
      chromaMultiplier = 1.85f,
      chromaticAberrationStrength = 0.45f,
      edgeOutlineColor = Color.Black.copy(alpha = 0.16f),
      edgeOutlineWidth = 0.5.dp,
      edgeOutlineTopAndBottomStrength = 0.15f,
      rimHighlightIntensity = 0.38f,
      rimHighlightWidth = 1.dp,
      rimHighlightSides = 0.24f,
    )
  }
}

private fun buildLiquidGlassStyle(
  shape: CornerBasedShape,
  optics: GlassOptics,
  tokensProvider: () -> FloatingGlassOpticalTokens,
  alphaProvider: () -> Float = { 1f },
): GlassStyle {
  return GlassStyle.regular.then {
    when (shape) {
      is ContinuousRoundedCornerShape -> shape(shape)
      is RoundedCornerShape -> shape(shape)
      else -> Unit
    }
    optics(optics)
    surfaceProfile(SurfaceProfile.Circle)

    val tokens = tokensProvider()

    lightPosition(FloatingGlassLightPosition)
    edgeSoftness(2.dp)
    specularExponent(4f)
    fresnelExponent(1.8f)
    contentNormalBlend(0.28f)
    specularIntensity(tokens.specularIntensity)
    edgeShadow(tokens.edgeShadow)
    ambientResponse(tokens.ambientResponse)
    contrast(tokens.contrast)
    whitePoint(tokens.whitePoint)
    chromaMultiplier(tokens.chromaMultiplier)
    chromaticAberrationMode(ChromaticAberrationMode.Full)
    chromaticAberrationStrength(tokens.chromaticAberrationStrength)
    edgeOutline(
      color = tokens.edgeOutlineColor,
      width = tokens.edgeOutlineWidth,
      topAndBottomStrength = tokens.edgeOutlineTopAndBottomStrength,
    )
    rimHighlight(
      intensity = tokens.rimHighlightIntensity,
      width = tokens.rimHighlightWidth,
      sides = tokens.rimHighlightSides,
    )
    tint(tokens.tintColor)
    backgroundColor(tokens.backgroundColor)
    fallbackColor(tokens.fallbackColor)
    alpha(alphaProvider())
    pressed {
      lightingIntensity(0.46f)
      refractionMultiplier(1.30f)
      whitePointDelta(0.08f)
    }
  }
}

@Composable
internal fun rememberFloatingGlassStyle(
  shape: CornerBasedShape,
  isDarkTheme: Boolean,
  isAmoled: Boolean,
  colorScheme: AppColorScheme,
  edgeFadeSurfaceColor: Color,
  backdropColorScheme: AppColorScheme = colorScheme,
  alphaProvider: () -> Float = { 1f },
  expandedFractionProvider: () -> Float = { 0f },
): GlassStyle {
  return remember(
    shape,
    isDarkTheme,
    isAmoled,
    colorScheme,
    edgeFadeSurfaceColor,
    backdropColorScheme,
    alphaProvider,
    expandedFractionProvider,
  ) {
    buildLiquidGlassStyle(
      shape = shape,
      optics = FloatingGlassOptics,
      tokensProvider = {
        val backdropColor =
          if (edgeFadeSurfaceColor.isSpecified) edgeFadeSurfaceColor
          else backdropColorScheme.backdrop
        resolveFloatingGlassOpticalTokens(
          isDarkTheme = isDarkTheme,
          isAmoled = isAmoled,
          surfaceColor = colorScheme.surfaceContainer,
          surfaceContainerLow = colorScheme.surfaceContainerLow,
          backdropColor = backdropColor,
          expandedFraction = expandedFractionProvider(),
        )
      },
      alphaProvider = alphaProvider,
    )
  }
}

@Composable
internal fun rememberAdaptiveGlassStyle(
  shape: CornerBasedShape,
  isDarkTheme: Boolean,
  isAmoled: Boolean,
  colorScheme: AppColorScheme,
  edgeFadeSurfaceColor: Color,
  backdropColorScheme: AppColorScheme = colorScheme,
): GlassStyle {
  return remember(
    shape,
    isDarkTheme,
    isAmoled,
    colorScheme,
    edgeFadeSurfaceColor,
    backdropColorScheme,
  ) {
    buildLiquidGlassStyle(
      shape = shape,
      optics = CompactGlassOptics,
      tokensProvider = {
        val backdropColor =
          if (edgeFadeSurfaceColor.isSpecified) edgeFadeSurfaceColor
          else backdropColorScheme.backdrop
        resolveAdaptiveGlassOpticalTokens(
          isDarkTheme = isDarkTheme,
          isAmoled = isAmoled,
          surfaceColor = colorScheme.surface,
          surfaceContainerHigh = colorScheme.surfaceContainerHigh,
          backdropColor = backdropColor,
          primaryContainer = colorScheme.primaryContainer,
        )
      },
    )
  }
}

@Composable
internal fun rememberInverseGlassStyle(
  shape: CornerBasedShape,
  isDarkTheme: Boolean,
  colorScheme: AppColorScheme,
  edgeFadeSurfaceColor: Color,
  backdropColorScheme: AppColorScheme = colorScheme,
): GlassStyle {
  return remember(shape, isDarkTheme, colorScheme, edgeFadeSurfaceColor, backdropColorScheme) {
    buildLiquidGlassStyle(
      shape = shape,
      optics = CompactGlassOptics,
      tokensProvider = {
        val backdropColor =
          if (edgeFadeSurfaceColor.isSpecified) edgeFadeSurfaceColor
          else backdropColorScheme.backdrop
        resolveInverseGlassOpticalTokens(
          isDarkTheme = isDarkTheme,
          inverseSurfaceColor = colorScheme.inverseSurface,
          backdropColor = backdropColor,
        )
      },
    )
  }
}

@Composable
internal fun rememberMediaOverlayGlassStyle(shape: CornerBasedShape = CircleShape): GlassStyle {
  return remember(shape) {
    buildLiquidGlassStyle(
      shape = shape,
      optics = CompactGlassOptics,
      tokensProvider = {
        resolveFloatingGlassOpticalTokens(
          isDarkTheme = false,
          isAmoled = false,
          surfaceColor = Color(0xFF14181A),
          surfaceContainerLow = Color.Black,
          backdropColor = Color.Black,
        )
      },
    )
  }
}
