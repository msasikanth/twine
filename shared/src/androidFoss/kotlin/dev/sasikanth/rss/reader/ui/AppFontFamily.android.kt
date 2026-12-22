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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import dev.sasikanth.rss.reader.data.repository.AppFont
import org.jetbrains.compose.resources.Font
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.comic_neue_bold
import twine.shared.generated.resources.comic_neue_regular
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
import twine.shared.generated.resources.outfit_regular
import twine.shared.generated.resources.robot_serif_bold
import twine.shared.generated.resources.roboto_serif_medium
import twine.shared.generated.resources.roboto_serif_regular

@Composable
internal actual fun AppFont.toFontFamily(): FontFamily =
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
internal actual fun AppFont.toPreviewFontFamily(): FontFamily =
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

private val ComicNeueFontFamily: FontFamily
  @Composable
  get() {
    val regular = Font(Res.font.comic_neue_regular, weight = FontWeight.Normal)
    val medium = Font(Res.font.comic_neue_regular, weight = FontWeight.Medium)
    val bold = Font(Res.font.comic_neue_bold, weight = FontWeight.Bold)
    return remember(regular, medium, bold) { FontFamily(regular, medium, bold) }
  }

private val GoogleSansFontFamily: FontFamily
  @Composable
  get() {
    val regular = Font(Res.font.google_sans, weight = FontWeight.Normal)
    val medium = Font(Res.font.google_sans, weight = FontWeight.Medium)
    val semiBold = Font(Res.font.google_sans, weight = FontWeight.SemiBold)
    val bold = Font(Res.font.google_sans, weight = FontWeight.Bold)
    return remember(regular, medium, semiBold, bold) { FontFamily(regular, medium, semiBold, bold) }
  }

private val GolosFontFamily: FontFamily
  @Composable
  get() {
    val regular = Font(Res.font.golos_regular, weight = FontWeight.Normal)
    val medium = Font(Res.font.golos_medium, weight = FontWeight.Medium)
    val bold = Font(Res.font.golos_bold, weight = FontWeight.Bold)
    return remember(regular, medium, bold) { FontFamily(regular, medium, bold) }
  }

private val LoraFontFamily: FontFamily
  @Composable
  get() {
    val regular = Font(Res.font.lora_regular, weight = FontWeight.Normal)
    val medium = Font(Res.font.lora_medium, weight = FontWeight.Medium)
    val bold = Font(Res.font.lora_bold, weight = FontWeight.Bold)
    return remember(regular, medium, bold) { FontFamily(regular, medium, bold) }
  }

private val MerriWeatherFontFamily: FontFamily
  @Composable
  get() {
    val regular = Font(Res.font.merriweather_regular, weight = FontWeight.Normal)
    val medium = Font(Res.font.merriweather_medium, weight = FontWeight.Medium)
    val bold = Font(Res.font.merriweather_bold, weight = FontWeight.Bold)
    return remember(regular, medium, bold) { FontFamily(regular, medium, bold) }
  }

private val RobotoSerifFontFamily: FontFamily
  @Composable
  get() {
    val regular = Font(Res.font.roboto_serif_regular, weight = FontWeight.Normal)
    val medium = Font(Res.font.roboto_serif_medium, weight = FontWeight.Medium)
    val bold = Font(Res.font.robot_serif_bold, weight = FontWeight.Bold)
    return remember(regular, medium, bold) { FontFamily(regular, medium, bold) }
  }
