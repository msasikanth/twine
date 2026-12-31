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

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import kotlin.math.ceil
import kotlin.math.pow
import kotlin.math.sqrt
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.ic_launcher_foreground
import twine.shared.generated.resources.ic_launcher_foreground_classic
import twine.shared.generated.resources.ic_launcher_foreground_classic_original
import twine.shared.generated.resources.ic_launcher_foreground_classic_solid
import twine.shared.generated.resources.settingsAppIconClassicCranberry
import twine.shared.generated.resources.settingsAppIconClassicEmerald
import twine.shared.generated.resources.settingsAppIconClassicOrange
import twine.shared.generated.resources.settingsAppIconClassicOriginal
import twine.shared.generated.resources.settingsAppIconDefault
import twine.shared.generated.resources.settingsAppIconHalftoneDark
import twine.shared.generated.resources.settingsAppIconHalftoneEmerald
import twine.shared.generated.resources.settingsAppIconHalftoneLight
import twine.shared.generated.resources.settingsAppIconHalftoneSolarized
import twine.shared.generated.resources.settingsAppIconWovenClassic
import twine.shared.generated.resources.settingsAppIconWovenEmerald
import twine.shared.generated.resources.settingsAppIconWovenLight
import twine.shared.generated.resources.settingsAppIconWovenParchment
import twine.shared.generated.resources.settingsAppIconWovenSolarized
import twine.shared.generated.resources.themeVariantAmber
import twine.shared.generated.resources.themeVariantAqua
import twine.shared.generated.resources.themeVariantCoral
import twine.shared.generated.resources.themeVariantLavender
import twine.shared.generated.resources.themeVariantParchment
import twine.shared.generated.resources.themeVariantRaspberry
import twine.shared.generated.resources.themeVariantSkyline

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppIconButton(
  appIcon: AppIcon,
  selected: Boolean,
  isSubscribed: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  showLabel: Boolean = false,
  label: String? = null,
  showPremiumIndicator: Boolean = appIcon.isPremium && !isSubscribed,
  foregroundPainter: Painter? = null,
  classicForegroundPainter: Painter? = null,
) {
  val iconShape = squircleShape(IconCornerFraction)
  val ringAlpha by
    animateFloatAsState(
      targetValue = if (selected) 1f else 0f,
      animationSpec = floatingQuickSpring(),
    )

  Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Box(
      modifier =
        Modifier.requiredSize(72.dp)
          .then(
            if (ringAlpha > 0f) {
              Modifier.border(
                width = 2.dp,
                color = AppTheme.colorScheme.onSurface.copy(alpha = ringAlpha),
                shape = squircleShape(RingCornerFraction),
              )
            } else {
              Modifier
            }
          ),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier =
          Modifier.fillMaxSize()
            .padding(4.dp)
            .clip(iconShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
      ) {
        AppIconPreview(
          appIcon = appIcon,
          shape = iconShape,
          foregroundPainter = foregroundPainter,
          classicForegroundPainter = classicForegroundPainter,
          modifier = Modifier.matchParentSize(),
        )
      }
    }

    if (showLabel) {
      Spacer(Modifier.height(6.dp))

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          modifier = Modifier.weight(1f, fill = false),
          text = label ?: appIcon.displayName(),
          style = MaterialTheme.typography.labelMedium,
          fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
          color =
            if (selected) AppTheme.colorScheme.onSurface else AppTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          textAlign = TextAlign.Center,
        )

        if (showPremiumIndicator) {
          Icon(
            imageVector = TwineIcons.StarShine,
            contentDescription = null,
            tint = AppTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(12.dp),
          )
        }
      }
    }
  }
}

@Composable
internal fun AppIconPreview(
  appIcon: AppIcon,
  modifier: Modifier = Modifier,
  shape: Shape = squircleShape(IconCornerFraction),
  foregroundPainter: Painter? = null,
  classicForegroundPainter: Painter? = null,
) {
  val hairlineColor = AppTheme.colorScheme.onSurface.copy(alpha = 0.08f)
  val classicSpec = appIcon.classicRssSpec()
  val wovenSpec = appIcon.wovenRssSpec()
  val halftoneSpec = appIcon.halftoneSpec()
  when {
    classicSpec != null -> {
      val classicPainter =
        if (classicSpec.isOriginal) {
          painterResource(Res.drawable.ic_launcher_foreground_classic_original)
        } else {
          classicForegroundPainter ?: painterResource(Res.drawable.ic_launcher_foreground_classic)
        }

      Box(
        modifier =
          modifier
            .clip(shape)
            .drawWithCache {
              val brush =
                if (classicSpec.isOriginal) {
                  Brush.radialGradient(
                    0f to Color.White.copy(alpha = 0.40f),
                    0.38f to Color.White.copy(alpha = 0.20f),
                    1f to Color.Transparent,
                    center = Offset(size.width * 0.167f, size.height * 0.167f),
                    radius = size.maxDimension * 0.943f,
                  )
                } else {
                  Brush.radialGradient(
                    0.17f to classicSpec.baseColor.copy(alpha = 0.55f).compositeOver(Color.White),
                    1f to classicSpec.baseColor,
                    center = Offset(size.width * 0.074f, size.height * 0.104f),
                    radius = size.maxDimension * 0.832f,
                  )
                }
              onDrawBehind {
                if (classicSpec.isOriginal) {
                  drawRect(classicSpec.baseColor)
                }
                drawRect(brush)
              }
            }
            .border(0.5.dp, hairlineColor, shape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          painter = classicPainter,
          contentDescription = null,
          tint = Color.Unspecified,
          modifier = Modifier.scale(1.6f).fillMaxSize(),
        )
      }
    }
    wovenSpec != null -> {
      val wovenRssPainter = painterResource(Res.drawable.ic_launcher_foreground_classic_solid)
      Box(
        modifier = modifier.clip(shape).border(0.5.dp, hairlineColor, shape),
        contentAlignment = Alignment.Center,
      ) {
        WovenIconBackdrop(spec = wovenSpec, modifier = Modifier.matchParentSize())

        Icon(
          painter = wovenRssPainter,
          contentDescription = null,
          tint = wovenSpec.glyphTint,
          modifier = Modifier.scale(1.6f).fillMaxSize(),
        )
      }
    }
    halftoneSpec != null -> {
      val resolvedForegroundPainter =
        foregroundPainter ?: painterResource(Res.drawable.ic_launcher_foreground)
      Box(
        modifier =
          modifier
            .clip(shape)
            .background(halftoneSpec.surface)
            .border(0.5.dp, hairlineColor, shape),
        contentAlignment = Alignment.Center,
      ) {
        HalftoneIconBackdrop(spec = halftoneSpec, modifier = Modifier.matchParentSize())

        Icon(
          painter = resolvedForegroundPainter,
          contentDescription = null,
          tint = halftoneSpec.glyphTint,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
    else -> {
      val resolvedForegroundPainter =
        foregroundPainter ?: painterResource(Res.drawable.ic_launcher_foreground)
      val backgroundColors =
        when (appIcon) {
          AppIcon.Default -> Color(0xFF005A45) to Color(0xFF1FA37E)
          AppIcon.Amber -> Color(0xFFB87D0E) to Color(0xFFEDC14E)
          AppIcon.Coral -> Color(0xFFEC5C3D) to Color(0xFFFAAC89)
          AppIcon.Raspberry -> Color(0xFFA8428B) to Color(0xFFDF89C5)
          AppIcon.Aqua -> Color(0xFF177F84) to Color(0xFF54C6C9)
          AppIcon.Skyline -> Color(0xFF036DB0) to Color(0xFF45B6EB)
          AppIcon.Lavender -> Color(0xFF6B58B8) to Color(0xFFAE9EE8)
          AppIcon.Parchment -> Color(0xFF171717) to Color(0xFF474747)
          AppIcon.HalftoneLight,
          AppIcon.HalftoneDark,
          AppIcon.HalftoneEmerald,
          AppIcon.HalftoneSolarized,
          AppIcon.WovenEmerald,
          AppIcon.WovenClassic,
          AppIcon.WovenSolarized,
          AppIcon.WovenLight,
          AppIcon.WovenParchment,
          AppIcon.ClassicOriginal,
          AppIcon.ClassicEmerald,
          AppIcon.Classic,
          AppIcon.ClassicCranberry -> Color.Transparent to Color.Transparent
        }
      val backgroundBrush =
        remember(backgroundColors) {
          Brush.verticalGradient(colors = listOf(backgroundColors.first, backgroundColors.second))
        }

      Box(
        modifier =
          modifier.clip(shape).background(backgroundBrush).border(0.5.dp, hairlineColor, shape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          painter = resolvedForegroundPainter,
          contentDescription = null,
          tint = Color.Unspecified,
          modifier = Modifier.fillMaxSize(),
        )
      }
    }
  }
}

private data class ClassicRssSpec(val baseColor: Color, val isOriginal: Boolean = false)

private fun AppIcon.classicRssSpec(): ClassicRssSpec? =
  when (this) {
    AppIcon.ClassicOriginal -> ClassicRssSpec(baseColor = Color(0xFF212121), isOriginal = true)
    AppIcon.ClassicEmerald -> ClassicRssSpec(baseColor = Color(0xFF006C53))
    AppIcon.Classic -> ClassicRssSpec(baseColor = Color(0xFFEE802F))
    AppIcon.ClassicCranberry -> ClassicRssSpec(baseColor = Color(0xFFF62F27))
    else -> null
  }

private data class WovenRssSpec(
  val bgTop: Color,
  val bgBottom: Color,
  val weaveColor: Color,
  val edgeAlpha: Float,
  val midAlpha: Float,
  val peakAlpha: Float,
  val rimAlpha: Float,
  val glyphTint: Color = Color.Unspecified,
)

private fun AppIcon.wovenRssSpec(): WovenRssSpec? =
  when (this) {
    AppIcon.WovenEmerald ->
      WovenRssSpec(
        bgTop = Color(0xFF005A45),
        bgBottom = Color(0xFF1FA37E),
        weaveColor = Color.White,
        edgeAlpha = 0.04f,
        midAlpha = 0.14f,
        peakAlpha = 0.21f,
        rimAlpha = 0.10f,
      )
    AppIcon.WovenClassic ->
      WovenRssSpec(
        bgTop = Color(0xFFDF621A),
        bgBottom = Color(0xFFF7A652),
        weaveColor = Color.White,
        edgeAlpha = 0.05f,
        midAlpha = 0.15f,
        peakAlpha = 0.23f,
        rimAlpha = 0.11f,
      )
    AppIcon.WovenSolarized ->
      WovenRssSpec(
        bgTop = Color(0xFF03232D),
        bgBottom = Color(0xFF093E4F),
        weaveColor = Color(0xFFB8E6F2),
        edgeAlpha = 0.03f,
        midAlpha = 0.11f,
        peakAlpha = 0.17f,
        rimAlpha = 0.09f,
        glyphTint = Color(0xFFF8916A),
      )
    AppIcon.WovenLight ->
      WovenRssSpec(
        bgTop = Color(0xFFF4F7F4),
        bgBottom = Color(0xFFE7F0EA),
        weaveColor = Color(0xFF0B5C45),
        edgeAlpha = 0.03f,
        midAlpha = 0.09f,
        peakAlpha = 0.14f,
        rimAlpha = 0.08f,
        glyphTint = Color(0xFF0B3A2C),
      )
    AppIcon.WovenParchment ->
      WovenRssSpec(
        bgTop = Color(0xFF171717),
        bgBottom = Color(0xFF474747),
        weaveColor = Color.White,
        edgeAlpha = 0.04f,
        midAlpha = 0.12f,
        peakAlpha = 0.18f,
        rimAlpha = 0.10f,
      )
    else -> null
  }

private data class WovenSegment(
  val path: Path,
  val brush: Brush,
  val edge1Start: Offset,
  val edge1End: Offset,
  val edge2Start: Offset,
  val edge2End: Offset,
)

@Composable
private fun WovenIconBackdrop(spec: WovenRssSpec, modifier: Modifier = Modifier) {
  Spacer(
    modifier =
      modifier.drawWithCache {
        val width = size.width
        val height = size.height
        val bgBrush = Brush.verticalGradient(colors = listOf(spec.bgTop, spec.bgBottom))
        val minDim = minOf(width, height)
        val strokePx = (minDim * (2f / 1024f)).coerceAtLeast(0.75f)
        val rimColor = spec.weaveColor.copy(alpha = spec.rimAlpha)
        val segments =
          if (width <= 0f || height <= 0f) {
            emptyList()
          } else {
            val pitch = minDim * (237.59f / 1024f)
            val hw = minDim * (50f / 1024f)
            val cx = width * 0.5f
            val cy = height * 0.5f
            val invSqrt2 = 0.70710677f

            fun uvToXy(u: Float, v: Float): Offset =
              Offset(cx + (u - v) * invSqrt2, cy + (u + v) * invSqrt2)

            buildList {
              for (i in -4..4) {
                for (j in -4..4) {
                  val uc = i * pitch
                  val vc = j * pitch
                  val center = uvToXy(uc, vc)
                  val margin = minDim * 0.36f
                  if (
                    center.x < -margin ||
                      center.x > width + margin ||
                      center.y < -margin ||
                      center.y > height + margin
                  ) {
                    continue
                  }

                  val p0: Offset
                  val p1: Offset
                  val p2: Offset
                  val p3: Offset
                  val gradStart: Offset
                  val gradEnd: Offset
                  val e1Start: Offset
                  val e1End: Offset
                  val e2Start: Offset
                  val e2End: Offset

                  if ((i + j) % 2 == 0) {
                    val u0 = (i - 1) * pitch + hw - 0.5f
                    val u1 = (i + 1) * pitch - hw + 0.5f
                    p0 = uvToXy(u0, vc - hw)
                    p1 = uvToXy(u1, vc - hw)
                    p2 = uvToXy(u1, vc + hw)
                    p3 = uvToXy(u0, vc + hw)
                    gradStart = uvToXy(u0, vc)
                    gradEnd = uvToXy(u1, vc)
                    e1Start = p0
                    e1End = p1
                    e2Start = p3
                    e2End = p2
                  } else {
                    val v0 = (j - 1) * pitch + hw - 0.5f
                    val v1 = (j + 1) * pitch - hw + 0.5f
                    p0 = uvToXy(uc - hw, v0)
                    p1 = uvToXy(uc + hw, v0)
                    p2 = uvToXy(uc + hw, v1)
                    p3 = uvToXy(uc - hw, v1)
                    gradStart = uvToXy(uc, v0)
                    gradEnd = uvToXy(uc, v1)
                    e1Start = p0
                    e1End = p3
                    e2Start = p1
                    e2End = p2
                  }

                  val path =
                    Path().apply {
                      moveTo(p0.x, p0.y)
                      lineTo(p1.x, p1.y)
                      lineTo(p2.x, p2.y)
                      lineTo(p3.x, p3.y)
                      close()
                    }
                  val brush =
                    Brush.linearGradient(
                      0.00f to spec.weaveColor.copy(alpha = spec.edgeAlpha),
                      0.22f to spec.weaveColor.copy(alpha = spec.midAlpha),
                      0.50f to spec.weaveColor.copy(alpha = spec.peakAlpha),
                      0.78f to spec.weaveColor.copy(alpha = spec.midAlpha),
                      1.00f to spec.weaveColor.copy(alpha = spec.edgeAlpha),
                      start = gradStart,
                      end = gradEnd,
                    )
                  add(
                    WovenSegment(
                      path = path,
                      brush = brush,
                      edge1Start = e1Start,
                      edge1End = e1End,
                      edge2Start = e2Start,
                      edge2End = e2End,
                    )
                  )
                }
              }
            }
          }

        onDrawBehind {
          drawRect(bgBrush)
          for (i in segments.indices) {
            val seg = segments[i]
            drawPath(path = seg.path, brush = seg.brush)
            drawLine(
              color = rimColor,
              start = seg.edge1Start,
              end = seg.edge1End,
              strokeWidth = strokePx,
            )
            drawLine(
              color = rimColor,
              start = seg.edge2Start,
              end = seg.edge2End,
              strokeWidth = strokePx,
            )
          }
        }
      }
  )
}

private data class HalftoneIconSpec(
  val surface: Color,
  val dotHigh: Color,
  val dotMid: Color,
  val dotLow: Color,
  val rampStart: Float,
  val rampEnd: Float,
  val peakTone: Float,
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
        rampStart = -0.04f,
        rampEnd = 0.58f,
        peakTone = 0.72f,
        glyphTint = Color(0xFF0B3A2C),
      )
    AppIcon.HalftoneDark ->
      HalftoneIconSpec(
        surface = Color(0xFF0C1713),
        dotHigh = Color(0xFF5BD28E),
        dotMid = Color(0xFF1E8D62),
        dotLow = Color(0xFF0D533C),
        rampStart = -0.04f,
        rampEnd = 0.58f,
        peakTone = 0.78f,
      )
    AppIcon.HalftoneEmerald ->
      HalftoneIconSpec(
        surface = Color(0xFF005A45),
        dotHigh = Color(0xFF47C98A),
        dotMid = Color(0xFF1FA36E),
        dotLow = Color(0xFF0A7A5B),
        rampStart = -0.04f,
        rampEnd = 0.58f,
        peakTone = 0.80f,
      )
    AppIcon.HalftoneSolarized ->
      HalftoneIconSpec(
        surface = Color(0xFF03232D),
        dotHigh = Color(0xFFF8916A),
        dotMid = Color(0xFFC66341),
        dotLow = Color(0xFF6E372A),
        rampStart = -0.04f,
        rampEnd = 0.58f,
        peakTone = 0.80f,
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
            val dx = minOf(width, height) / HalftoneIconPitch
            val dy = dx * 0.5f
            val maxRadius = dx * 0.305f
            val cx = width * 0.5f
            val maxRow = ceil((height * (spec.rampEnd + 0.08f)) / dy).toInt()
            val colSpan = ceil(cx / dx).toInt() + 1

            buildList {
              for (row in -1..maxRow) {
                val y = (row + 0.5f) * dy
                if (y < -maxRadius || y > height + maxRadius) continue

                val uvY = y / height
                val t = ((uvY - spec.rampStart) / (spec.rampEnd - spec.rampStart)).coerceIn(0f, 1f)
                val smooth = t * t * (3f - 2f * t)
                val tone = (1f - smooth).coerceIn(0f, 1f).pow(1.08f) * spec.peakTone
                if (tone < 0.025f) continue

                val radius = sqrt(tone) * maxRadius
                val dotColor =
                  if (tone > 0.52f) {
                    lerp(spec.dotMid, spec.dotHigh, ((tone - 0.52f) / 0.48f).coerceIn(0f, 1f))
                  } else {
                    lerp(spec.dotLow, spec.dotMid, (tone / 0.52f).coerceIn(0f, 1f))
                  }
                val xShift = if (row % 2 != 0) dx * 0.5f else 0f
                for (col in -colSpan..colSpan) {
                  val x = cx + col * dx + xShift
                  if (x < -radius || x > width + radius) continue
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
internal fun AppIcon.displayName(): String =
  when (this) {
    AppIcon.Default -> stringResource(Res.string.settingsAppIconDefault)
    AppIcon.Amber -> stringResource(Res.string.themeVariantAmber)
    AppIcon.Coral -> stringResource(Res.string.themeVariantCoral)
    AppIcon.Raspberry -> stringResource(Res.string.themeVariantRaspberry)
    AppIcon.Lavender -> stringResource(Res.string.themeVariantLavender)
    AppIcon.Skyline -> stringResource(Res.string.themeVariantSkyline)
    AppIcon.Aqua -> stringResource(Res.string.themeVariantAqua)
    AppIcon.Parchment -> stringResource(Res.string.themeVariantParchment)
    AppIcon.HalftoneLight -> stringResource(Res.string.settingsAppIconHalftoneLight)
    AppIcon.HalftoneDark -> stringResource(Res.string.settingsAppIconHalftoneDark)
    AppIcon.HalftoneEmerald -> stringResource(Res.string.settingsAppIconHalftoneEmerald)
    AppIcon.HalftoneSolarized -> stringResource(Res.string.settingsAppIconHalftoneSolarized)
    AppIcon.WovenEmerald -> stringResource(Res.string.settingsAppIconWovenEmerald)
    AppIcon.WovenClassic -> stringResource(Res.string.settingsAppIconWovenClassic)
    AppIcon.WovenSolarized -> stringResource(Res.string.settingsAppIconWovenSolarized)
    AppIcon.WovenLight -> stringResource(Res.string.settingsAppIconWovenLight)
    AppIcon.WovenParchment -> stringResource(Res.string.settingsAppIconWovenParchment)
    AppIcon.ClassicOriginal -> stringResource(Res.string.settingsAppIconClassicOriginal)
    AppIcon.ClassicEmerald -> stringResource(Res.string.settingsAppIconClassicEmerald)
    AppIcon.Classic -> stringResource(Res.string.settingsAppIconClassicOrange)
    AppIcon.ClassicCranberry -> stringResource(Res.string.settingsAppIconClassicCranberry)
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
private const val HalftoneIconPitch = 7.5f

@Preview(locale = "en", device = "spec:width=412dp,height=440dp,dpi=420")
@Composable
private fun HalftoneAppIconsPreview() {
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
private fun AquaAppIconPreview() {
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
