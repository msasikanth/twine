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

package dev.sasikanth.rss.reader.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonElevation
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.ui.twineSoftPressIndication

@Composable
fun Button(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  shape: Shape = MaterialTheme.shapes.medium,
  colors: ButtonColors =
    ButtonDefaults.buttonColors(
      containerColor = AppTheme.colorScheme.primary,
      contentColor = AppTheme.colorScheme.onPrimary,
      disabledContainerColor = AppTheme.colorScheme.onSurface.copy(alpha = 0.12f),
      disabledContentColor = AppTheme.colorScheme.onSurface.copy(alpha = 0.38f),
    ),
  elevation: ButtonElevation? = null,
  content: @Composable RowScope.() -> Unit,
) {
  androidx.compose.material3.Button(
    modifier = modifier,
    onClick = onClick,
    colors = colors,
    shape = shape,
    enabled = enabled,
    elevation = elevation,
    content = content,
  )
}

@Composable
fun TranslucentButton(
  text: String,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  leadingIcon: ImageVector? = null,
  trailingIcon: ImageVector? = null,
  backgroundColor: Color? = null,
  backgroundColorProvider: (() -> Color)? = null,
  onClick: () -> Unit,
) {
  val translucentStyle = LocalTranslucentStyles.current
  val colorScheme = AppTheme.colorScheme

  Box(
    modifier =
      modifier
        .requiredHeightIn(min = 40.dp)
        .clip(CircleShape)
        .drawBehind {
          drawRect(
            backgroundColorProvider?.invoke()
              ?: backgroundColor
              ?: translucentStyle.default.background
          )
        }
        .clickable(enabled = enabled) { onClick() }
        .graphicsLayer { alpha = if (enabled) 1f else 0.38f },
    contentAlignment = Alignment.Center,
  ) {
    val startPadding = if (leadingIcon == null) 20.dp else 16.dp
    val endPadding = if (trailingIcon == null) 20.dp else 16.dp

    Row(
      modifier = Modifier.padding(start = startPadding, end = endPadding),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (leadingIcon != null) {
        DrawPhaseIcon(
          modifier = Modifier.requiredSize(20.dp),
          imageVector = leadingIcon,
          contentDescription = null,
          colorProvider = { colorScheme.onSurface },
        )

        Spacer(Modifier.width(8.dp))
      }

      AnimatedContent(
        modifier = Modifier.weight(1f, fill = false),
        targetState = text,
        contentAlignment = Alignment.Center,
        transitionSpec = {
          (fadeIn(animationSpec = FloatingEnterEffectSpec) +
              slideInVertically(
                animationSpec = floatingQuickSpring(IntOffset.VisibilityThreshold)
              ) {
                -it
              })
            .togetherWith(
              fadeOut(animationSpec = FloatingExitEffectSpec) +
                slideOutVertically(
                  animationSpec = floatingQuickSpring(IntOffset.VisibilityThreshold)
                ) {
                  it
                }
            )
        },
        label = "ButtonText($text)",
      ) { targetText ->
        Text(
          text = targetText,
          style = MaterialTheme.typography.labelLarge,
          maxLines = 1,
          overflow = TextOverflow.MiddleEllipsis,
          color = { colorScheme.onSurface },
        )
      }

      if (trailingIcon != null) {
        Spacer(Modifier.width(8.dp))

        DrawPhaseIcon(
          modifier = Modifier.requiredSize(20.dp),
          imageVector = trailingIcon,
          contentDescription = null,
          colorProvider = { colorScheme.onSurface },
        )
      }
    }
  }
}

@Composable
fun InverseButton(
  text: String,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  icon: ImageVector? = null,
  onClick: () -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val endPadding = if (icon == null) 20.dp else 16.dp

  Box(
    modifier =
      modifier
        .requiredHeightIn(min = 40.dp)
        .clip(CircleShape)
        .drawBehind { drawRect(colorScheme.inverseSurface) }
        .clickable(enabled = enabled) { onClick() }
        .graphicsLayer { alpha = if (enabled) 1f else 0.38f },
    contentAlignment = Alignment.Center,
  ) {
    Row(
      modifier = Modifier.padding(start = 20.dp, end = endPadding),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        maxLines = 1,
        overflow = TextOverflow.MiddleEllipsis,
        color = { colorScheme.inverseOnSurface },
      )

      if (icon != null) {
        Spacer(Modifier.width(8.dp))

        DrawPhaseIcon(
          modifier = Modifier.requiredSize(20.dp),
          imageVector = icon,
          contentDescription = null,
          colorProvider = { colorScheme.inverseOnSurface },
        )
      }
    }
  }
}

@Composable
fun FilledIconButton(
  icon: ImageVector,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  containerColor: Color = AppTheme.colorScheme.surface,
  iconTint: Color = AppTheme.colorScheme.onSurface,
  size: IconButtonSize = IconButtonSize.Default,
  blendMode: BlendMode = if (AppTheme.isDark) BlendMode.Screen else BlendMode.Multiply,
  onClick: () -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val colorScheme = AppTheme.colorScheme
  val indication =
    remember(colorScheme) { twineSoftPressIndication(color = { colorScheme.secondary }) }

  val buttonBox =
    @Composable {
      Box(
        modifier =
          Modifier.semantics { role = Role.Button }
            .requiredSize(size.containerSize)
            .graphicsLayer { this.blendMode = blendMode }
            .clip(MaterialTheme.shapes.extraLarge)
            .background(containerColor)
            .clickable(
              interactionSource = interactionSource,
              indication = indication,
              enabled = enabled,
              onClick = onClick,
            )
            .then(modifier),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          modifier = Modifier.requiredSize(size.iconSize),
          imageVector = icon,
          contentDescription = contentDescription,
          tint = iconTint,
        )
      }
    }

  if (!contentDescription.isNullOrBlank()) {
    ActionTooltip(label = contentDescription) { buttonBox() }
  } else {
    buttonBox()
  }
}

@Composable
fun IconButton(
  icon: ImageVector,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  size: IconButtonSize = IconButtonSize.Default,
  tint: Color = Color.Unspecified,
  onClick: () -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }
  val colorScheme = AppTheme.colorScheme
  val tintProducer =
    remember(tint, colorScheme) {
      ColorProducer { if (tint == Color.Unspecified) colorScheme.onSurfaceVariant else tint }
    }
  val indication =
    remember(tintProducer, size) {
      twineSoftPressIndication(
        bounded = false,
        radius = size.containerSize / 2,
        color = tintProducer,
      )
    }

  val buttonBox =
    @Composable {
      Box(
        modifier =
          Modifier.semantics { role = Role.Button }
            .requiredSize(size.containerSize)
            .clickable(
              interactionSource = interactionSource,
              indication = indication,
              enabled = enabled,
              onClick = onClick,
            )
            .then(modifier),
        contentAlignment = Alignment.Center,
      ) {
        DrawPhaseIcon(
          modifier = Modifier.requiredSize(size.iconSize),
          imageVector = icon,
          contentDescription = contentDescription,
          colorProvider = { tintProducer() },
        )
      }
    }

  if (!contentDescription.isNullOrBlank()) {
    ActionTooltip(label = contentDescription) { buttonBox() }
  } else {
    buttonBox()
  }
}

@Composable
fun CircularIconButton(
  icon: ImageVector,
  label: String,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  backgroundColor: Color? = null,
  borderColor: Color? = null,
  contentColor: Color? = null,
  backgroundColorProvider: (() -> Color)? = null,
  contentColorProvider: (() -> Color)? = null,
  onClick: () -> Unit,
) {
  val targetAlpha = if (enabled) 1.0f else 0.12f
  val alphaState = remember { mutableFloatStateOf(targetAlpha) }
  val alphaTracker = remember { LazyAlphaTracker(targetAlpha) }
  if (alphaTracker.lastTarget != targetAlpha) {
    alphaTracker.hasChanged = true
    alphaTracker.lastTarget = targetAlpha
  }
  if (alphaTracker.hasChanged) {
    LaunchedEffect(targetAlpha) {
      val anim =
        alphaTracker.animatable
          ?: Animatable(alphaState.floatValue).also { alphaTracker.animatable = it }
      anim.animateTo(targetAlpha) { alphaState.floatValue = value }
    }
  }

  val translucentStyle = LocalTranslucentStyles.current
  val colorScheme = AppTheme.colorScheme
  val interactionSource = remember { MutableInteractionSource() }
  val indication =
    remember(contentColor, contentColorProvider, colorScheme) {
      twineSoftPressIndication(
        color = { contentColorProvider?.invoke() ?: contentColor ?: colorScheme.primary }
      )
    }

  ActionTooltip(label = label, modifier = modifier) {
    Box(
      modifier =
        Modifier.requiredSize(40.dp)
          .clip(CircleShape)
          .clickable(
            enabled = enabled,
            indication = indication,
            interactionSource = interactionSource,
          ) {
            onClick()
          }
          .drawBehind {
            drawCircle(
              backgroundColorProvider?.invoke()
                ?: backgroundColor
                ?: translucentStyle.default.background
            )
          }
          .then(
            if (borderColor == null || borderColor == Color.Transparent) {
              Modifier
            } else {
              Modifier.border(width = 1.dp, color = borderColor, shape = CircleShape)
            }
          )
          .semantics {
            contentDescription = label
            role = Role.Button
          }
          .graphicsLayer { alpha = alphaState.floatValue },
      contentAlignment = Alignment.Center,
    ) {
      AnimatedContent(
        targetState = icon,
        contentAlignment = Alignment.Center,
        transitionSpec = {
          (fadeIn(animationSpec = FloatingEnterEffectSpec) +
              scaleIn(animationSpec = floatingQuickSpring()))
            .togetherWith(
              fadeOut(animationSpec = FloatingExitEffectSpec) +
                scaleOut(animationSpec = floatingQuickSpring())
            )
        },
        label = "CircularIconButtonIcon",
      ) { targetIcon ->
        DrawPhaseIcon(
          modifier = Modifier.requiredSize(20.dp),
          imageVector = targetIcon,
          contentDescription = null,
          colorProvider = {
            contentColorProvider?.invoke() ?: contentColor ?: colorScheme.onSurface
          },
        )
      }
    }
  }
}

private class LazyAlphaTracker(
  var lastTarget: Float,
  var hasChanged: Boolean = false,
  var animatable: Animatable<Float, AnimationVector1D>? = null,
)

private class ColorFilterCache {
  private var lastColor: Color = Color.Unspecified
  private var lastFilter: ColorFilter? = null

  fun get(color: Color): ColorFilter {
    val cached = lastFilter
    if (cached != null && lastColor == color) return cached
    return ColorFilter.tint(color).also {
      lastColor = color
      lastFilter = it
    }
  }
}

@Composable
private fun DrawPhaseIcon(
  imageVector: ImageVector,
  contentDescription: String?,
  colorProvider: () -> Color,
  modifier: Modifier = Modifier,
) {
  val painter = rememberVectorPainter(imageVector)
  val filterCache = remember { ColorFilterCache() }
  val semantics =
    if (contentDescription != null) {
      Modifier.semantics {
        this.contentDescription = contentDescription
        this.role = Role.Image
      }
    } else {
      Modifier
    }
  Box(
    modifier =
      modifier.then(semantics).drawBehind {
        with(painter) { draw(size = size, colorFilter = filterCache.get(colorProvider())) }
      }
  )
}

enum class IconButtonSize(val containerSize: Dp, val iconSize: Dp) {
  Small(containerSize = 32.dp, iconSize = 16.dp),
  Default(containerSize = 40.dp, iconSize = 20.dp),
  Large(containerSize = 56.dp, iconSize = 24.dp),
}
