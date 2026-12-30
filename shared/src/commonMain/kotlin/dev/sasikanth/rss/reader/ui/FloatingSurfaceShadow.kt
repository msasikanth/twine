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

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.shaders.FloatingSurfaceShadowProvider
import dev.sasikanth.rss.reader.components.shaders.createFloatingSurfaceShadowProvider
import dev.sasikanth.rss.reader.components.shaders.isFloatingSurfaceShadowSupported
import kotlin.math.ceil
import kotlin.math.roundToInt

internal fun Modifier.floatingBorderOuterShadow(
  shape: Shape,
  isDarkTheme: Boolean,
  colorProvider: () -> Color,
): Modifier =
  if (isDarkTheme) {
    this
  } else {
    this.dropShadow(shape = shape) {
      color = colorProvider()
      offset = Offset.Zero
      radius = 0f
      spread = 1.dp.toPx()
    }
  }

internal fun Modifier.floatingBorderInnerShadow(
  shape: Shape,
  isDarkTheme: Boolean,
  colorProvider: () -> Color,
): Modifier =
  if (isDarkTheme) {
    this.innerShadow(shape = shape) {
      color = colorProvider()
      offset = Offset.Zero
      radius = 0f
      spread = 1.dp.toPx()
    }
  } else {
    this
  }

internal fun Modifier.floatingSurfaceDropShadow(
  shape: Shape,
  isDarkTheme: Boolean,
  alphaProvider: () -> Float = { 1f },
): Modifier =
  roundedSurfaceDropShadow(
    shape = shape,
    isDarkTheme = isDarkTheme,
    spec = FloatingShadowSpec.Toolbar,
    alphaProvider = alphaProvider,
  )

internal fun Modifier.floatingPaneDropShadow(
  shape: Shape,
  isDarkTheme: Boolean,
  alphaProvider: () -> Float = { 1f },
): Modifier =
  roundedSurfaceDropShadow(
    shape = shape,
    isDarkTheme = isDarkTheme,
    spec = FloatingShadowSpec.Pane,
    alphaProvider = alphaProvider,
  )

private fun Modifier.roundedSurfaceDropShadow(
  shape: Shape,
  isDarkTheme: Boolean,
  spec: FloatingShadowSpec,
  alphaProvider: () -> Float,
): Modifier {
  val cornerShape = shape as? CornerBasedShape
  val isUniformRoundedShape =
    cornerShape != null &&
      cornerShape.topStart == cornerShape.topEnd &&
      cornerShape.topStart == cornerShape.bottomEnd &&
      cornerShape.topStart == cornerShape.bottomStart
  if (cornerShape == null || !isUniformRoundedShape || !isFloatingSurfaceShadowSupported()) {
    return this.fallbackFloatingSurfaceDropShadow(
      shape = shape,
      isDarkTheme = isDarkTheme,
      spec = spec,
      alphaProvider = alphaProvider,
    )
  }

  return this.then(
    FloatingSurfaceDropShadowElement(
      cornerShape = cornerShape,
      isDarkTheme = isDarkTheme,
      spec = spec,
      alphaProvider = alphaProvider,
    )
  )
}

private fun Modifier.fallbackFloatingSurfaceDropShadow(
  shape: Shape,
  isDarkTheme: Boolean,
  spec: FloatingShadowSpec,
  alphaProvider: () -> Float,
): Modifier =
  this.then(
    FallbackFloatingShadowElement(
      shape = shape,
      isDarkTheme = isDarkTheme,
      spec = spec,
      alphaProvider = alphaProvider,
    )
  )

private data class FallbackFloatingShadowElement(
  val shape: Shape,
  val isDarkTheme: Boolean,
  val spec: FloatingShadowSpec,
  val alphaProvider: () -> Float,
) : ModifierNodeElement<FallbackFloatingShadowNode>() {
  override fun create(): FallbackFloatingShadowNode =
    FallbackFloatingShadowNode(
      shape = shape,
      isDarkTheme = isDarkTheme,
      spec = spec,
      alphaProvider = alphaProvider,
    )

  override fun update(node: FallbackFloatingShadowNode) {
    node.shape = shape
    node.isDarkTheme = isDarkTheme
    node.spec = spec
    node.alphaProvider = alphaProvider
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "fallbackFloatingSurfaceDropShadow"
  }
}

private class FallbackFloatingShadowNode(
  var shape: Shape,
  var isDarkTheme: Boolean,
  var spec: FloatingShadowSpec,
  var alphaProvider: () -> Float,
) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
  override fun ContentDrawScope.draw() {
    if (!currentValueOf(LocalEInkMode).enabled) {
      val a = alphaProvider().coerceIn(0f, 1f)
      if (a > 0.001f && size.width > 0f && size.height > 0f) {
        val alpha1 = (if (isDarkTheme) spec.darkAlpha1 else spec.lightAlpha1) * a
        drawRect(
          color = Color.Black.copy(alpha = alpha1 * 0.25f),
          topLeft = Offset(0f, spec.offset2Y.toPx()),
          size = size,
        )
      }
    }
    drawContent()
  }
}

@Immutable
internal data class FloatingShadowSpec(
  val offset1Y: Dp,
  val radius1: Dp,
  val lightAlpha1: Float,
  val darkAlpha1: Float,
  val offset2Y: Dp,
  val radius2: Dp,
  val lightAlpha2: Float,
  val darkAlpha2: Float,
) {
  companion object {
    val Toolbar =
      FloatingShadowSpec(
        offset1Y = 10.dp,
        radius1 = 22.dp,
        lightAlpha1 = 0.24f,
        darkAlpha1 = 0.50f,
        offset2Y = 3.dp,
        radius2 = 6.dp,
        lightAlpha2 = 0.10f,
        darkAlpha2 = 0.28f,
      )

    val Pane =
      FloatingShadowSpec(
        offset1Y = 2.dp,
        radius1 = 8.dp,
        lightAlpha1 = 0.06f,
        darkAlpha1 = 0.22f,
        offset2Y = 1.dp,
        radius2 = 3.dp,
        lightAlpha2 = 0.035f,
        darkAlpha2 = 0.14f,
      )
  }
}

private data class FloatingSurfaceDropShadowElement(
  val cornerShape: CornerBasedShape,
  val isDarkTheme: Boolean,
  val spec: FloatingShadowSpec,
  val alphaProvider: () -> Float,
) : ModifierNodeElement<FloatingSurfaceDropShadowNode>() {
  override fun create(): FloatingSurfaceDropShadowNode =
    FloatingSurfaceDropShadowNode(
      cornerShape = cornerShape,
      isDarkTheme = isDarkTheme,
      spec = spec,
      alphaProvider = alphaProvider,
    )

  override fun update(node: FloatingSurfaceDropShadowNode) {
    node.cornerShape = cornerShape
    node.isDarkTheme = isDarkTheme
    node.spec = spec
    node.alphaProvider = alphaProvider
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "floatingSurfaceDropShadow"
  }
}

private class FloatingSurfaceDropShadowNode(
  var cornerShape: CornerBasedShape,
  var isDarkTheme: Boolean,
  var spec: FloatingShadowSpec,
  var alphaProvider: () -> Float,
) : Modifier.Node(), DrawModifierNode, CompositionLocalConsumerModifierNode {
  private val brushCache = FloatingShadowBrushCache()
  private var shadowProviderInitialized = false
  private var shadowProvider: FloatingSurfaceShadowProvider? = null

  private fun resolveShadowProvider(): FloatingSurfaceShadowProvider? {
    if (!shadowProviderInitialized) {
      shadowProvider = createFloatingSurfaceShadowProvider()
      shadowProviderInitialized = true
    }
    return shadowProvider
  }

  override fun ContentDrawScope.draw() {
    if (currentValueOf(LocalEInkMode).enabled) {
      drawContent()
      return
    }
    val a = alphaProvider().coerceIn(0f, 1f)
    if (a > 0.001f && size.width > 0f && size.height > 0f) {
      val provider = resolveShadowProvider()
      if (provider != null) {
        val cornerRadius =
          cornerShape.topStart.toPx(size, this).coerceIn(0f, minOf(size.width, size.height) * 0.5f)
        val offset1Y = spec.offset1Y.toPx()
        val sigma1 = spec.radius1.toPx() * 0.5f
        val alpha1 = (if (isDarkTheme) spec.darkAlpha1 else spec.lightAlpha1) * a
        val offset2Y = spec.offset2Y.toPx()
        val sigma2 = spec.radius2.toPx() * 0.5f
        val alpha2 = (if (isDarkTheme) spec.darkAlpha2 else spec.lightAlpha2) * a

        val padX = ceil(sigma1 * 3f)
        val padTop = ceil(sigma1 * 3f)
        val padBottom = ceil(sigma1 * 3f + offset1Y)

        val brush =
          brushCache.getOrCreate(
            width = size.width,
            height = size.height,
            cornerRadius = cornerRadius,
            density = density,
            alpha = a,
            isDarkTheme = isDarkTheme,
            spec = spec,
          ) {
            provider.createBrush(
              rectMinX = padX,
              rectMinY = padTop,
              rectMaxX = padX + size.width,
              rectMaxY = padTop + size.height,
              cornerRadius = cornerRadius,
              offset1X = 0f,
              offset1Y = offset1Y,
              sigma1 = sigma1,
              alpha1 = alpha1,
              offset2X = 0f,
              offset2Y = offset2Y,
              sigma2 = sigma2,
              alpha2 = alpha2,
            )
          }

        if (brush != null) {
          translate(left = -padX, top = -padTop) {
            drawRect(
              brush = brush,
              topLeft = Offset.Zero,
              size = Size(size.width + padX * 2f, size.height + padTop + padBottom),
            )
          }
        }
      }
    }
    drawContent()
  }
}

private class FloatingShadowBrushCache {
  private var lastWidth = Float.NaN
  private var lastHeight = Float.NaN
  private var lastCornerRadius = Float.NaN
  private var lastDensity = Float.NaN
  private var lastAlphaStep = -1
  private var lastIsDark = false
  private var lastSpec: FloatingShadowSpec? = null
  private var cachedBrush: Brush? = null

  inline fun getOrCreate(
    width: Float,
    height: Float,
    cornerRadius: Float,
    density: Float,
    alpha: Float,
    isDarkTheme: Boolean,
    spec: FloatingShadowSpec,
    factory: () -> Brush?,
  ): Brush? {
    val alphaStep = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
    if (
      lastWidth == width &&
        lastHeight == height &&
        lastCornerRadius == cornerRadius &&
        lastDensity == density &&
        lastAlphaStep == alphaStep &&
        lastIsDark == isDarkTheme &&
        lastSpec == spec
    ) {
      return cachedBrush
    }
    return factory().also {
      lastWidth = width
      lastHeight = height
      lastCornerRadius = cornerRadius
      lastDensity = density
      lastAlphaStep = alphaStep
      lastIsDark = isDarkTheme
      lastSpec = spec
      cachedBrush = it
    }
  }
}
