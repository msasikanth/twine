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

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.sp
import dev.sasikanth.rss.reader.data.repository.AppFont
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.comic_neue_bold
import twine.shared.generated.resources.comic_neue_regular
import twine.shared.generated.resources.fontSystem
import twine.shared.generated.resources.golos_bold
import twine.shared.generated.resources.golos_medium
import twine.shared.generated.resources.golos_regular
import twine.shared.generated.resources.google_sans
import twine.shared.generated.resources.lora_bold
import twine.shared.generated.resources.lora_medium
import twine.shared.generated.resources.lora_regular
import twine.shared.generated.resources.merriweather_bold
import twine.shared.generated.resources.merriweather_medium
import twine.shared.generated.resources.merriweather_regular
import twine.shared.generated.resources.outfit_bold
import twine.shared.generated.resources.outfit_medium
import twine.shared.generated.resources.outfit_regular
import twine.shared.generated.resources.robot_serif_bold
import twine.shared.generated.resources.roboto_serif_medium
import twine.shared.generated.resources.roboto_serif_regular

expect fun createDefaultTextStyle(): TextStyle

private val figmaLineHeightStyle =
  LineHeightStyle(alignment = LineHeightStyle.Alignment.Center, trim = LineHeightStyle.Trim.None)

@Stable
private val defaultTextStyle =
  createDefaultTextStyle().copy(textDirection = TextDirection.ContentOrLtr)

internal fun typography(
  fontFamily: FontFamily,
  fontScalingFactor: Float = 1f,
  lineHeightScalingFactor: Float = 1f,
): Typography {
  val titleLargeFontSize = 22.sp * fontScalingFactor
  val titleMediumFontSize = 16.sp * fontScalingFactor
  val titleSmallFontSize = 14.sp * fontScalingFactor
  val bodyLargeFontSize = 16.sp * fontScalingFactor
  val bodyMediumFontSize = 14.sp * fontScalingFactor
  val bodySmallFontSize = 12.sp * fontScalingFactor
  val labelLargeFontSize = 14.sp * fontScalingFactor
  val labelMediumFontSize = 12.sp * fontScalingFactor
  val labelSmallFontSize = 10.sp * fontScalingFactor
  val headlineLargeFontSize = 32.sp * fontScalingFactor
  val headlineMediumFontSize = 28.sp * fontScalingFactor
  val headlineSmallFontSize = 24.sp * fontScalingFactor

  return Typography(
    displayLarge =
      defaultTextStyle.copy(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 57.sp * fontScalingFactor,
        lineHeight = 64.sp * lineHeightScalingFactor,
        lineHeightStyle = figmaLineHeightStyle,
        letterSpacing = (-0.25).sp,
      ),
    displayMedium =
      defaultTextStyle.copy(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 45.sp * fontScalingFactor,
        lineHeight = 52.sp * lineHeightScalingFactor,
        lineHeightStyle = figmaLineHeightStyle,
      ),
    displaySmall =
      defaultTextStyle.copy(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 36.sp * fontScalingFactor,
        lineHeight = 44.sp * lineHeightScalingFactor,
        lineHeightStyle = figmaLineHeightStyle,
      ),
    headlineLarge =
      defaultTextStyle.copy(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = headlineLargeFontSize,
        lineHeight = 40.sp * lineHeightScalingFactor,
        letterSpacing = -(headlineLargeFontSize * 0.02), // applying 2% letter spacing,
        lineHeightStyle = figmaLineHeightStyle,
      ),
    headlineMedium =
      defaultTextStyle.copy(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = headlineMediumFontSize,
        lineHeight = 32.sp * lineHeightScalingFactor,
        letterSpacing = -(headlineMediumFontSize * 0.02), // applying 2% letter spacing,
        lineHeightStyle = figmaLineHeightStyle,
      ),
    headlineSmall =
      defaultTextStyle.copy(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = headlineSmallFontSize,
        lineHeight = 32.sp * lineHeightScalingFactor,
        letterSpacing = -(headlineSmallFontSize * 0.02), // applying 2% letter spacing,
        lineHeightStyle = figmaLineHeightStyle,
      ),
    titleLarge =
      defaultTextStyle.copy(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = titleLargeFontSize,
        lineHeight = 28.sp * lineHeightScalingFactor,
        lineHeightStyle = figmaLineHeightStyle,
      ),
    titleMedium =
      defaultTextStyle.copy(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = titleMediumFontSize,
        lineHeight = 24.sp * lineHeightScalingFactor,
        lineHeightStyle = figmaLineHeightStyle,
      ),
    titleSmall =
      defaultTextStyle.copy(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = titleSmallFontSize,
        lineHeight = 20.sp * lineHeightScalingFactor,
        lineHeightStyle = figmaLineHeightStyle,
      ),
    bodyLarge =
      defaultTextStyle.copy(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = bodyLargeFontSize,
        lineHeight = 24.sp * lineHeightScalingFactor,
        lineHeightStyle = figmaLineHeightStyle,
      ),
    bodyMedium =
      defaultTextStyle.copy(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = bodyMediumFontSize,
        lineHeight = 20.sp * lineHeightScalingFactor,
        lineHeightStyle = figmaLineHeightStyle,
      ),
    bodySmall =
      defaultTextStyle.copy(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = bodySmallFontSize,
        letterSpacing = bodySmallFontSize * 0.02, // applying 2% letter spacing
        lineHeight = 16.sp * lineHeightScalingFactor,
        lineHeightStyle = figmaLineHeightStyle,
      ),
    labelLarge =
      defaultTextStyle.copy(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = labelLargeFontSize,
        lineHeight = 20.sp * lineHeightScalingFactor,
        lineHeightStyle = figmaLineHeightStyle,
      ),
    labelMedium =
      defaultTextStyle.copy(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = labelMediumFontSize,
        letterSpacing = labelMediumFontSize * 0.02, // applying 2% letter spacing
        lineHeight = 16.sp * lineHeightScalingFactor,
        lineHeightStyle = figmaLineHeightStyle,
      ),
    labelSmall =
      defaultTextStyle.copy(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = labelSmallFontSize,
        letterSpacing = labelSmallFontSize * 0.04, // applying 4% letter spacing
        lineHeight = 12.sp * lineHeightScalingFactor,
        lineHeightStyle = figmaLineHeightStyle,
      ),
  )
}

internal val LocalAppFont = staticCompositionLocalOf { AppFont.Outfit }
internal val LocalAppFontScale = staticCompositionLocalOf { 1f }

@Composable
internal fun AppFont.toFontFamily(): FontFamily =
  when (this) {
    AppFont.System -> FontFamily.Default
    AppFont.Outfit -> OutfitFontFamily
    AppFont.Golos -> GolosFontFamily
    AppFont.ComicNeue -> ComicNeueFontFamily
    AppFont.RobotoSerif -> RobotoSerifFontFamily
    AppFont.GoogleSans -> GoogleSansFontFamily
    AppFont.Lora -> LoraFontFamily
    AppFont.Merriweather -> MerriWeatherFontFamily
  }

@Composable
internal fun AppFont.toPreviewFontFamily(): FontFamily =
  when (this) {
    AppFont.System -> FontFamily.Default
    AppFont.Outfit -> rememberPreviewFontFamily(Res.font.outfit_regular)
    AppFont.Golos -> rememberPreviewFontFamily(Res.font.golos_regular)
    AppFont.ComicNeue -> rememberPreviewFontFamily(Res.font.comic_neue_regular)
    AppFont.RobotoSerif -> rememberPreviewFontFamily(Res.font.roboto_serif_regular)
    AppFont.GoogleSans -> rememberPreviewFontFamily(Res.font.google_sans)
    AppFont.Lora -> rememberPreviewFontFamily(Res.font.lora_regular)
    AppFont.Merriweather -> rememberPreviewFontFamily(Res.font.merriweather_regular)
  }

@Composable
private fun rememberPreviewFontFamily(
  resource: org.jetbrains.compose.resources.FontResource
): FontFamily {
  val font = Font(resource, weight = FontWeight.Normal)
  return remember(font) { FontFamily(font) }
}

@Composable
internal fun AppFont.displayName(): String =
  when (this) {
    AppFont.System -> stringResource(Res.string.fontSystem)
    else -> value
  }

internal val DefaultTypography: Typography
  @Composable
  get() {
    val fontFamily = LocalAppFont.current.toFontFamily()
    val fontScale = LocalAppFontScale.current
    return remember(fontFamily, fontScale) {
      typography(
        fontFamily = fontFamily,
        fontScalingFactor = fontScale,
        lineHeightScalingFactor = fontScale,
      )
    }
  }

internal val ComicNeueFontFamily: FontFamily
  @Composable
  get() {
    val regular = Font(Res.font.comic_neue_regular, weight = FontWeight.Normal)
    val medium = Font(Res.font.comic_neue_regular, weight = FontWeight.Medium)
    val bold = Font(Res.font.comic_neue_bold, weight = FontWeight.Bold)
    return remember(regular, medium, bold) { FontFamily(regular, medium, bold) }
  }

internal val GoogleSansFontFamily: FontFamily
  @Composable
  get() {
    val regular = Font(Res.font.google_sans, weight = FontWeight.Normal)
    val medium = Font(Res.font.google_sans, weight = FontWeight.Medium)
    val semiBold = Font(Res.font.google_sans, weight = FontWeight.SemiBold)
    val bold = Font(Res.font.google_sans, weight = FontWeight.Bold)
    return remember(regular, medium, semiBold, bold) { FontFamily(regular, medium, semiBold, bold) }
  }

internal val OutfitFontFamily: FontFamily
  @Composable
  get() {
    val regular = Font(Res.font.outfit_regular, weight = FontWeight.Normal)
    val medium = Font(Res.font.outfit_medium, weight = FontWeight.Medium)
    val bold = Font(Res.font.outfit_bold, weight = FontWeight.Bold)
    return remember(regular, medium, bold) { FontFamily(regular, medium, bold) }
  }

internal val GolosFontFamily: FontFamily
  @Composable
  get() {
    val regular = Font(Res.font.golos_regular, weight = FontWeight.Normal)
    val medium = Font(Res.font.golos_medium, weight = FontWeight.Medium)
    val bold = Font(Res.font.golos_bold, weight = FontWeight.Bold)
    return remember(regular, medium, bold) { FontFamily(regular, medium, bold) }
  }

internal val LoraFontFamily: FontFamily
  @Composable
  get() {
    val regular = Font(Res.font.lora_regular, weight = FontWeight.Normal)
    val medium = Font(Res.font.lora_medium, weight = FontWeight.Medium)
    val bold = Font(Res.font.lora_bold, weight = FontWeight.Bold)
    return remember(regular, medium, bold) { FontFamily(regular, medium, bold) }
  }

internal val MerriWeatherFontFamily: FontFamily
  @Composable
  get() {
    val regular = Font(Res.font.merriweather_regular, weight = FontWeight.Normal)
    val medium = Font(Res.font.merriweather_medium, weight = FontWeight.Medium)
    val bold = Font(Res.font.merriweather_bold, weight = FontWeight.Bold)
    return remember(regular, medium, bold) { FontFamily(regular, medium, bold) }
  }

internal val RobotoSerifFontFamily: FontFamily
  @Composable
  get() {
    val regular = Font(Res.font.roboto_serif_regular, weight = FontWeight.Normal)
    val medium = Font(Res.font.roboto_serif_medium, weight = FontWeight.Medium)
    val bold = Font(Res.font.robot_serif_bold, weight = FontWeight.Bold)
    return remember(regular, medium, bold) { FontFamily(regular, medium, bold) }
  }
