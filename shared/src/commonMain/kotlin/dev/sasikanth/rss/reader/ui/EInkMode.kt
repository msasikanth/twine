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

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@Immutable
data class EInkModeState(
  val enabled: Boolean = false,
  val tapToPage: Boolean = true,
  val volumeKeyPaging: Boolean = true,
  val halftoneImages: Boolean = true,
) {
  companion object {
    val Disabled = EInkModeState()
  }
}

internal val LocalEInkMode = compositionLocalOf { EInkModeState.Disabled }

private val eInkLightValues =
  AppColorValues(
    primary = Color.Black,
    onPrimary = Color.White,
    inversePrimary = Color.White,
    secondary = Color(0xFF222222),
    onSurface = Color.Black,
    onSurfaceVariant = Color(0xFF333333),
    outline = Color.Black,
    outlineVariant = Color(0xFF666666),
    primaryContainer = Color(0xFFE5E5E5),
    onPrimaryContainer = Color.Black,
    surface = Color.White,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFF5F5F5),
    surfaceContainerHigh = Color(0xFFEBEBEB),
    surfaceContainerHighest = Color(0xFFE0E0E0),
    inverseSurface = Color.Black,
    inverseOnSurface = Color.White,
    backdrop = Color.White,
    bottomSheet = Color.Black,
    bottomSheetInverse = Color.White,
    bottomSheetBorder = Color.Black,
    error = Color.Black,
  )

private val eInkDarkValues =
  AppColorValues(
    primary = Color.White,
    onPrimary = Color.Black,
    inversePrimary = Color.Black,
    secondary = Color(0xFFDDDDDD),
    onSurface = Color.White,
    onSurfaceVariant = Color(0xFFCCCCCC),
    outline = Color.White,
    outlineVariant = Color(0xFF999999),
    primaryContainer = Color.White,
    onPrimaryContainer = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color.Black,
    surfaceContainer = Color(0xFF141414),
    surfaceContainerHigh = Color(0xFF1F1F1F),
    surfaceContainerHighest = Color(0xFF262626),
    inverseSurface = Color.White,
    inverseOnSurface = Color.Black,
    backdrop = Color.Black,
    bottomSheet = Color.Black,
    bottomSheetInverse = Color.White,
    bottomSheetBorder = Color.White,
    error = Color.White,
  )

private val eInkLightScheme by lazy { AppColorScheme(eInkLightValues) }
private val eInkDarkScheme by lazy { AppColorScheme(eInkDarkValues) }

internal fun eInkColorScheme(isDark: Boolean): AppColorScheme =
  if (isDark) eInkDarkScheme else eInkLightScheme

internal fun eInkColorValues(isDark: Boolean): AppColorValues =
  if (isDark) eInkDarkValues else eInkLightValues

@Immutable
internal object EInkMotionScheme : MotionScheme {
  private val instant = snap<Any>()

  @Suppress("UNCHECKED_CAST")
  override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = instant as FiniteAnimationSpec<T>

  @Suppress("UNCHECKED_CAST")
  override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = instant as FiniteAnimationSpec<T>

  @Suppress("UNCHECKED_CAST")
  override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = instant as FiniteAnimationSpec<T>

  @Suppress("UNCHECKED_CAST")
  override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = instant as FiniteAnimationSpec<T>

  @Suppress("UNCHECKED_CAST")
  override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = instant as FiniteAnimationSpec<T>

  @Suppress("UNCHECKED_CAST")
  override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = instant as FiniteAnimationSpec<T>
}

internal fun eInkPressIndication(color: ColorProducer): IndicationNodeFactory =
  EInkPressIndicationNodeFactory(color = color)

private class EInkPressIndicationNodeFactory(private val color: ColorProducer) :
  IndicationNodeFactory {

  override fun create(interactionSource: InteractionSource): DelegatableNode =
    EInkPressIndicationNode(interactionSource = interactionSource, color = color)

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is EInkPressIndicationNodeFactory) return false
    return color == other.color
  }

  override fun hashCode(): Int = color.hashCode()
}

private class EInkPressIndicationNode(
  private val interactionSource: InteractionSource,
  private val color: ColorProducer,
) : Modifier.Node(), DrawModifierNode {

  private var isPressed = false
  private var isFocused = false

  override fun onAttach() {
    coroutineScope.launch {
      var pressCount = 0
      var focusCount = 0
      interactionSource.interactions.collect { interaction ->
        when (interaction) {
          is PressInteraction.Press -> pressCount += 1
          is PressInteraction.Release,
          is PressInteraction.Cancel -> pressCount = (pressCount - 1).coerceAtLeast(0)
          is FocusInteraction.Focus -> focusCount += 1
          is FocusInteraction.Unfocus -> focusCount = (focusCount - 1).coerceAtLeast(0)
        }
        val nextPressed = pressCount > 0
        val nextFocused = focusCount > 0
        if (nextPressed != isPressed || nextFocused != isFocused) {
          isPressed = nextPressed
          isFocused = nextFocused
          invalidateDraw()
        }
      }
    }
  }

  override fun onDetach() {
    isPressed = false
    isFocused = false
  }

  override fun ContentDrawScope.draw() {
    drawContent()
    if ((!isPressed && !isFocused) || size.width <= 0f || size.height <= 0f) return

    val ink = color()
    if (ink == Color.Unspecified || ink.alpha <= 0f) return

    if (isPressed) {
      drawRect(color = ink.copy(alpha = E_INK_PRESSED_ALPHA))
    }
    val strokePx = 1.dp.toPx()
    val halfStroke = strokePx / 2f
    drawRect(
      color = ink,
      topLeft = Offset(halfStroke, halfStroke),
      size =
        Size((size.width - strokePx).coerceAtLeast(0f), (size.height - strokePx).coerceAtLeast(0f)),
      style = Stroke(width = strokePx),
    )
  }
}

private const val E_INK_PRESSED_ALPHA = 0.16f
