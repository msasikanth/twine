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

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.rectangle
import dev.sasikanth.rss.reader.app.AppIcon
import dev.sasikanth.rss.reader.resources.icons.StarShine
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.aquaColorScheme
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.ic_launcher_foreground
import twine.shared.generated.resources.settingsAppIconClassic
import twine.shared.generated.resources.settingsAppIconDefault
import twine.shared.generated.resources.settingsAppIconHalftoneDark
import twine.shared.generated.resources.settingsAppIconHalftoneEmerald
import twine.shared.generated.resources.settingsAppIconHalftoneLight
import twine.shared.generated.resources.settingsAppIconHalftoneSolarized
import twine.shared.generated.resources.themeVariantAmber
import twine.shared.generated.resources.themeVariantAqua
import twine.shared.generated.resources.themeVariantCoral
import twine.shared.generated.resources.themeVariantLavender
import twine.shared.generated.resources.themeVariantParchment
import twine.shared.generated.resources.themeVariantRaspberry
import twine.shared.generated.resources.themeVariantSepia
import twine.shared.generated.resources.themeVariantSkyline
import twine.shared.generated.resources.themeVariantSlate
import twine.shared.generated.resources.themeVariantSolarized

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppIconButton(
  appIcon: AppIcon,
  selected: Boolean,
  isSubscribed: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  showLabel: Boolean = false,
  foregroundPainter: Painter? = null,
) {
  val iconShape = squircleShape(IconCornerFraction)
  val borderWidth by animateDpAsState(if (selected) 2.dp else 1.dp)
  val borderColor by
    animateColorAsState(
      if (selected) AppTheme.colorScheme.outline else AppTheme.colorScheme.outlineVariant
    )

  Column(
    modifier = Modifier.width(IntrinsicSize.Min),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Box(
      modifier =
        Modifier.then(
          if (selected) {
            Modifier.border(borderWidth, borderColor, squircleShape(RingCornerFraction))
          } else {
            Modifier
          }
        ),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier =
          modifier.requiredSize(72.dp).padding(4.dp).clip(iconShape).clickable { onClick() },
        contentAlignment = Alignment.Center,
      ) {
        AppIconPreview(
          appIcon = appIcon,
          shape = iconShape,
          foregroundPainter = foregroundPainter,
          modifier = Modifier.matchParentSize(),
        )

        if (appIcon.isPremium && !isSubscribed) {
          PremiumBadge()
        }
      }
    }

    if (showLabel) {
      Spacer(Modifier.height(8.dp))

      Text(
        modifier = Modifier.fillMaxWidth(),
        text = appIcon.displayName(),
        style = MaterialTheme.typography.bodyMedium,
        color = AppTheme.colorScheme.onSurfaceVariant,
        minLines = 2,
        maxLines = 2,
        textAlign = TextAlign.Center,
      )
    }
  }
}

@Composable
private fun BoxScope.PremiumBadge() {
  Box(
    modifier =
      Modifier.align(Alignment.TopEnd)
        .padding(6.dp)
        .size(20.dp)
        .background(AppTheme.colorScheme.surfaceContainerLowest, CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = TwineIcons.StarShine,
      contentDescription = null,
      tint = AppTheme.colorScheme.primary,
      modifier = Modifier.size(12.dp),
    )
  }
}

@Composable
internal fun AppIconPreview(
  appIcon: AppIcon,
  modifier: Modifier = Modifier,
  shape: Shape = squircleShape(IconCornerFraction),
  foregroundPainter: Painter? = null,
) {
  val resolvedForegroundPainter =
    foregroundPainter ?: painterResource(Res.drawable.ic_launcher_foreground)
  val halftoneSpec = appIcon.halftoneSpec()
  if (halftoneSpec != null) {
    Box(
      modifier = modifier.clip(shape).background(halftoneSpec.surface),
      contentAlignment = Alignment.Center,
    ) {
      HalftoneIconBackdrop(spec = halftoneSpec, modifier = Modifier.matchParentSize())

      Icon(
        painter = resolvedForegroundPainter,
        contentDescription = null,
        tint = halftoneSpec.glyphTint,
        modifier = Modifier.scale(1.6f).fillMaxSize(),
      )
    }
    return
  }

  val backgroundColor =
    when (appIcon) {
      AppIcon.Default -> Color(0xFF006C53)
      AppIcon.Solarized -> Color(0xFFA85232)
      AppIcon.Amber -> Color(0xFFD59C20)
      AppIcon.Coral -> Color(0xFFF8875C)
      AppIcon.Classic -> Color(0xFFEE802F)
      AppIcon.Raspberry -> Color(0xFFC55FA8)
      AppIcon.Aqua -> Color(0xFF269EA3)
      AppIcon.Skyline -> Color(0xFF048BD0)
      AppIcon.Lavender -> Color(0xFF8976D3)
      AppIcon.Parchment -> Color(0xFF212121)
      AppIcon.Slate -> Color(0xFF546E7D)
      AppIcon.Sepia -> Color(0xFF8A6246)
      AppIcon.HalftoneLight,
      AppIcon.HalftoneDark,
      AppIcon.HalftoneEmerald,
      AppIcon.HalftoneSolarized -> Color.Transparent
    }
  val backgroundBrush =
    remember(backgroundColor) {
      Brush.radialGradient(
        0.17f to backgroundColor.copy(alpha = 0.55f).compositeOver(Color.White),
        1f to backgroundColor,
        center = Offset(20f, 24f),
      )
    }

  Box(
    modifier = modifier.clip(shape).background(backgroundBrush),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      painter = resolvedForegroundPainter,
      contentDescription = null,
      tint = Color.Unspecified,
      modifier = Modifier.scale(1.6f).fillMaxSize(),
    )
  }
}

private data class HalftoneIconSpec(
  val surface: Color,
  val dotHigh: Color,
  val dotMid: Color,
  val dotLow: Color,
  val rampStart: Float,
  val rampEnd: Float,
  val peakTone: Float,
  val slopeX: Float,
  val slopeY: Float,
  val glyphTint: Color = Color.Unspecified,
)

private fun AppIcon.halftoneSpec(): HalftoneIconSpec? =
  when (this) {
    AppIcon.HalftoneLight ->
      HalftoneIconSpec(
        surface = Color(0xFFF4F7F4),
        dotHigh = Color(0xFF006C53),
        dotMid = Color(0xFF2D9B73),
        dotLow = Color(0xFF8AD9B0),
        rampStart = -0.10f,
        rampEnd = 0.92f,
        peakTone = 0.78f,
        slopeX = 0.52f,
        slopeY = 0.85f,
        glyphTint = Color(0xFF0B3A2C),
      )
    AppIcon.HalftoneDark ->
      HalftoneIconSpec(
        surface = Color(0xFF0C1713),
        dotHigh = Color(0xFF5BD28E),
        dotMid = Color(0xFF1E8D62),
        dotLow = Color(0xFF0D533C),
        rampStart = -0.08f,
        rampEnd = 0.90f,
        peakTone = 0.82f,
        slopeX = 0.52f,
        slopeY = 0.85f,
      )
    AppIcon.HalftoneEmerald ->
      HalftoneIconSpec(
        surface = Color(0xFF005A45),
        dotHigh = Color(0xFF47C98A),
        dotMid = Color(0xFF1FA36E),
        dotLow = Color(0xFF0A7A5B),
        rampStart = -0.08f,
        rampEnd = 0.94f,
        peakTone = 0.84f,
        slopeX = 0.55f,
        slopeY = 0.85f,
      )
    AppIcon.HalftoneSolarized ->
      HalftoneIconSpec(
        surface = Color(0xFF03232D),
        dotHigh = Color(0xFFF8916A),
        dotMid = Color(0xFFC66341),
        dotLow = Color(0xFF6E372A),
        rampStart = -0.10f,
        rampEnd = 0.92f,
        peakTone = 0.84f,
        slopeX = 0.55f,
        slopeY = 0.85f,
      )
    else -> null
  }

private data class HalftoneDot(val center: Offset, val radius: Float, val color: Color)

@Composable
private fun HalftoneIconBackdrop(spec: HalftoneIconSpec, modifier: Modifier = Modifier) {
  Spacer(
    modifier =
      modifier.drawWithCache {
        val width = size.width
        val height = size.height
        val dots =
          if (width <= 0f || height <= 0f) {
            emptyList()
          } else {
            val cell = minOf(width, height) / HalftoneIconPitch
            val cos30 = 0.8660254f
            val sin30 = 0.5f
            val maxRadius = cell * 0.54f
            val minCol = floor((-height * sin30) / cell).toInt() - 1
            val maxCol = ceil((width * cos30 + height * sin30) / cell).toInt() + 1
            val minRow = floor((-width * sin30) / cell).toInt() - 1
            val maxRow = ceil((width * sin30 + height * cos30) / cell).toInt() + 1

            buildList {
              for (row in minRow..maxRow) {
                for (col in minCol..maxCol) {
                  val rx = col * cell
                  val ry = row * cell
                  val x = rx * cos30 + ry * sin30
                  val y = -rx * sin30 + ry * cos30
                  if (x < -cell || x > width + cell || y < -cell || y > height + cell) continue

                  val uvX = (x / width).coerceIn(0f, 1f)
                  val uvY = (y / height).coerceIn(0f, 1f)
                  val curve =
                    0.05f * sin(uvX * PI.toFloat()) + 0.025f * cos((uvX * 1.4f - uvY) * 4.2f)
                  val sweep = uvY * spec.slopeY + (1f - uvX) * spec.slopeX + curve
                  val t =
                    ((sweep - spec.rampStart) / (spec.rampEnd - spec.rampStart)).coerceIn(0f, 1f)
                  val smooth = t * t * (3f - 2f * t)
                  val tone = (1f - smooth).coerceIn(0f, 1f).pow(1.06f) * spec.peakTone
                  if (tone < 0.03f) continue

                  val radius = sqrt(tone) * maxRadius
                  val dotColor =
                    if (tone > 0.52f) {
                      lerp(spec.dotMid, spec.dotHigh, ((tone - 0.52f) / 0.48f).coerceIn(0f, 1f))
                    } else {
                      lerp(spec.dotLow, spec.dotMid, (tone / 0.52f).coerceIn(0f, 1f))
                    }
                  add(HalftoneDot(center = Offset(x, y), radius = radius, color = dotColor))
                }
              }
            }
          }

        onDrawBehind {
          for (i in dots.indices) {
            val dot = dots[i]
            drawCircle(color = dot.color, radius = dot.radius, center = dot.center)
          }
        }
      }
  )
}

@Composable
private fun AppIcon.displayName(): String =
  when (this) {
    AppIcon.Default -> stringResource(Res.string.settingsAppIconDefault)
    AppIcon.Classic -> stringResource(Res.string.settingsAppIconClassic)
    AppIcon.HalftoneLight -> stringResource(Res.string.settingsAppIconHalftoneLight)
    AppIcon.HalftoneDark -> stringResource(Res.string.settingsAppIconHalftoneDark)
    AppIcon.HalftoneEmerald -> stringResource(Res.string.settingsAppIconHalftoneEmerald)
    AppIcon.HalftoneSolarized -> stringResource(Res.string.settingsAppIconHalftoneSolarized)
    AppIcon.Solarized -> stringResource(Res.string.themeVariantSolarized)
    AppIcon.Amber -> stringResource(Res.string.themeVariantAmber)
    AppIcon.Coral -> stringResource(Res.string.themeVariantCoral)
    AppIcon.Raspberry -> stringResource(Res.string.themeVariantRaspberry)
    AppIcon.Aqua -> stringResource(Res.string.themeVariantAqua)
    AppIcon.Skyline -> stringResource(Res.string.themeVariantSkyline)
    AppIcon.Lavender -> stringResource(Res.string.themeVariantLavender)
    AppIcon.Parchment -> stringResource(Res.string.themeVariantParchment)
    AppIcon.Slate -> stringResource(Res.string.themeVariantSlate)
    AppIcon.Sepia -> stringResource(Res.string.themeVariantSepia)
  }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun squircleShape(cornerFraction: Float): Shape {
  val polygon =
    remember(cornerFraction) {
      RoundedPolygon.rectangle(
        width = 1f,
        height = 1f,
        rounding = CornerRounding(radius = cornerFraction, smoothing = SquircleSmoothing),
        centerX = 0.5f,
        centerY = 0.5f,
      )
    }
  return polygon.toShape()
}

private const val SquircleSmoothing = 0.6f
private const val IconCornerFraction = 0.25f
private const val RingCornerFraction = 0.28f
private const val HalftoneIconPitch = 10f

@Preview(locale = "en", device = "spec:width=412dp,height=440dp,dpi=420")
@Composable
internal fun HalftoneAppIconsPreview() {
  AppTheme(useDarkTheme = false) {
    Column(
      modifier = Modifier.fillMaxSize().background(AppTheme.colorScheme.backdrop).padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        AppIconPreview(appIcon = AppIcon.HalftoneLight, modifier = Modifier.requiredSize(80.dp))
        AppIconPreview(appIcon = AppIcon.HalftoneDark, modifier = Modifier.requiredSize(80.dp))
        AppIconPreview(appIcon = AppIcon.HalftoneEmerald, modifier = Modifier.requiredSize(80.dp))
        AppIconPreview(appIcon = AppIcon.HalftoneSolarized, modifier = Modifier.requiredSize(80.dp))
      }

      Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        listOf(
            AppIcon.HalftoneLight,
            AppIcon.HalftoneDark,
            AppIcon.HalftoneEmerald,
            AppIcon.HalftoneSolarized,
          )
          .forEach { icon ->
            AppIconButton(
              appIcon = icon,
              selected = icon == AppIcon.HalftoneLight,
              isSubscribed = false,
              showLabel = true,
              onClick = {},
            )
          }
      }
    }
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=440dp,dpi=420")
@Composable
internal fun AquaAppIconPreview() {
  AppTheme(useDarkTheme = false, overriddenColorScheme = aquaColorScheme(isDark = false)) {
    Column(
      modifier = Modifier.fillMaxSize().background(AppTheme.colorScheme.backdrop).padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically),
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        AppIconPreview(appIcon = AppIcon.Aqua, modifier = Modifier.requiredSize(136.dp))
        AppIconPreview(
          appIcon = AppIcon.Aqua,
          shape = CircleShape,
          modifier = Modifier.requiredSize(108.dp),
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
        listOf(AppIcon.Default, AppIcon.Aqua, AppIcon.Skyline, AppIcon.Lavender).forEach { icon ->
          AppIconButton(
            appIcon = icon,
            selected = icon == AppIcon.Aqua,
            isSubscribed = true,
            showLabel = true,
            onClick = {},
          )
        }
      }
    }
  }
}
