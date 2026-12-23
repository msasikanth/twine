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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.MeshGradientPainter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.DarkMode
import dev.sasikanth.rss.reader.resources.icons.FormatImageLeft
import dev.sasikanth.rss.reader.resources.icons.LightMode
import dev.sasikanth.rss.reader.resources.icons.StarShine
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.Wallpaper
import dev.sasikanth.rss.reader.ui.AppColorScheme
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalDynamicColorState
import dev.sasikanth.rss.reader.ui.cachedColorValues
import dev.sasikanth.rss.reader.ui.systemDynamicColorScheme
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.themeVariantAmber
import twine.shared.generated.resources.themeVariantAqua
import twine.shared.generated.resources.themeVariantCoral
import twine.shared.generated.resources.themeVariantDynamic
import twine.shared.generated.resources.themeVariantForest
import twine.shared.generated.resources.themeVariantLavender
import twine.shared.generated.resources.themeVariantParchment
import twine.shared.generated.resources.themeVariantRaspberry
import twine.shared.generated.resources.themeVariantSepia
import twine.shared.generated.resources.themeVariantSkyline
import twine.shared.generated.resources.themeVariantSlate
import twine.shared.generated.resources.themeVariantSolarized
import twine.shared.generated.resources.themeVariantSystemDynamic

internal val LocalPreviewSystemDynamicColorScheme =
  staticCompositionLocalOf<((Boolean) -> AppColorScheme)?> { null }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ThemeVariantIconButton(
  themeVariant: ThemeVariant,
  selected: Boolean,
  isSubscribed: Boolean,
  useDarkTheme: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  showLabel: Boolean = false,
) {
  val isDark = themeVariant.isDark(useDarkTheme)
  val dynamicScheme =
    if (themeVariant == ThemeVariant.Dynamic) {
      val appDynamicColorState = LocalDynamicColorState.current
      if (isDark) appDynamicColorState.darkAppColorScheme
      else appDynamicColorState.lightAppColorScheme
    } else {
      null
    }
  val (backgroundColor, contentColor) =
    when (themeVariant) {
      ThemeVariant.Dynamic -> {
        Pair(Color.Transparent, dynamicScheme!!.onPrimaryContainer)
      }

      ThemeVariant.SystemDynamic -> {
        val systemColors =
          (LocalPreviewSystemDynamicColorScheme.current?.invoke(isDark)
              ?: systemDynamicColorScheme(isDark))
            .peekValues()
        Pair(systemColors.primaryContainer, systemColors.onPrimaryContainer)
      }

      ThemeVariant.Solarized,
      ThemeVariant.Sepia -> {
        val colors = themeVariant.cachedColorValues(isDark)!!
        Pair(colors.surfaceContainerHighest, colors.onSurface)
      }

      ThemeVariant.Forest,
      ThemeVariant.Amber,
      ThemeVariant.Coral,
      ThemeVariant.Raspberry,
      ThemeVariant.Aqua,
      ThemeVariant.Skyline,
      ThemeVariant.Lavender -> {
        val colors = themeVariant.cachedColorValues(isDark)!!
        Pair(colors.primary, colors.onPrimary)
      }

      ThemeVariant.Parchment,
      ThemeVariant.Slate -> {
        val colors = themeVariant.cachedColorValues(isDark)!!
        Pair(colors.surface, colors.onSurface)
      }
    }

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
            Modifier.border(borderWidth, borderColor, MaterialTheme.shapes.largeIncreased)
          } else {
            Modifier
          }
        ),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier =
          modifier
            .requiredSize(width = 64.dp, height = 96.dp)
            .padding(4.dp)
            .clip(MaterialTheme.shapes.large)
            .background(backgroundColor)
            .then(
              if (!selected) {
                Modifier.border(borderWidth, borderColor, MaterialTheme.shapes.large)
              } else {
                Modifier
              }
            )
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
      ) {
        if (themeVariant == ThemeVariant.Dynamic && dynamicScheme != null) {
          val meshPainter =
            remember(dynamicScheme, isDark) {
              MeshGradientPainter(rows = 2, columns = 2, hasBicubicColor = true) {
                val surfaceTone = dynamicScheme.surfaceContainerLow
                val containerTone = dynamicScheme.primaryContainer
                val accentSoft = dynamicScheme.inversePrimary
                val accentDeep =
                  lerp(dynamicScheme.primary, containerTone, if (isDark) 0.45f else 0.35f)
                val mutedTone = lerp(dynamicScheme.secondary, containerTone, 0.65f)

                setVertex(0, 0, Offset(0f, 0f), accentSoft)
                setVertex(0, 1, Offset(0.5f, 0f), containerTone)
                setVertex(0, 2, Offset(1f, 0f), surfaceTone)

                setVertex(1, 0, Offset(0f, 0.5f), mutedTone)
                setVertex(1, 1, Offset(0.58f, 0.44f), containerTone)
                setVertex(1, 2, Offset(1f, 0.5f), accentSoft)

                setVertex(2, 0, Offset(0f, 1f), surfaceTone)
                setVertex(2, 1, Offset(0.5f, 1f), accentSoft)
                setVertex(2, 2, Offset(1f, 1f), accentDeep)
              }
            }

          Spacer(modifier = Modifier.matchParentSize().paint(meshPainter))
        }

        val icon =
          when {
            themeVariant.isPremium && !isSubscribed -> TwineIcons.StarShine
            themeVariant == ThemeVariant.Dynamic -> TwineIcons.FormatImageLeft
            themeVariant == ThemeVariant.SystemDynamic -> TwineIcons.Wallpaper
            themeVariant.isDarkModeOnly -> TwineIcons.DarkMode
            themeVariant.isLightModeOnly -> TwineIcons.LightMode
            selected -> TwineIcons.Check
            else -> null
          }

        if (icon != null) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.requiredSize(24.dp),
          )
        }
      }
    }

    if (showLabel) {
      Spacer(Modifier.height(8.dp))

      val themeName =
        when (themeVariant) {
          ThemeVariant.Dynamic -> stringResource(Res.string.themeVariantDynamic)
          ThemeVariant.SystemDynamic -> stringResource(Res.string.themeVariantSystemDynamic)
          ThemeVariant.Solarized -> stringResource(Res.string.themeVariantSolarized)
          ThemeVariant.Forest -> stringResource(Res.string.themeVariantForest)
          ThemeVariant.Amber -> stringResource(Res.string.themeVariantAmber)
          ThemeVariant.Coral -> stringResource(Res.string.themeVariantCoral)
          ThemeVariant.Raspberry -> stringResource(Res.string.themeVariantRaspberry)
          ThemeVariant.Aqua -> stringResource(Res.string.themeVariantAqua)
          ThemeVariant.Skyline -> stringResource(Res.string.themeVariantSkyline)
          ThemeVariant.Parchment -> stringResource(Res.string.themeVariantParchment)
          ThemeVariant.Sepia -> stringResource(Res.string.themeVariantSepia)
          ThemeVariant.Slate -> stringResource(Res.string.themeVariantSlate)
          ThemeVariant.Lavender -> stringResource(Res.string.themeVariantLavender)
        }

      Text(
        modifier = Modifier.fillMaxWidth(),
        text = themeName,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        color =
          if (selected) AppTheme.colorScheme.onSurface else AppTheme.colorScheme.onSurfaceVariant,
        minLines = 2,
        maxLines = 2,
        textAlign = TextAlign.Center,
      )
    }
  }
}
