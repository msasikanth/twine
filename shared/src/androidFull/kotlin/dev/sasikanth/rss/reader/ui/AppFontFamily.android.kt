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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import dev.sasikanth.rss.reader.data.repository.AppFont
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.outfit_regular

private val GolosFont = GoogleFont("Golos Text")
private val ComicNeueFont = GoogleFont("Comic Neue")
private val RobotoSerifFont = GoogleFont("Roboto Serif")
private val GoogleSansFont = GoogleFont("Google Sans Flex")
private val LoraFont = GoogleFont("Lora")
private val MerriweatherFont = GoogleFont("Merriweather")

private val GolosFontFamily =
  FontFamily(
    Font(googleFont = GolosFont, weight = FontWeight.Normal),
    Font(googleFont = GolosFont, weight = FontWeight.Medium),
    Font(googleFont = GolosFont, weight = FontWeight.Bold),
  )

private val ComicNeueFontFamily =
  FontFamily(
    Font(googleFont = ComicNeueFont, weight = FontWeight.Normal),
    Font(googleFont = ComicNeueFont, weight = FontWeight.Bold),
  )

private val RobotoSerifFontFamily =
  FontFamily(
    Font(googleFont = RobotoSerifFont, weight = FontWeight.Normal),
    Font(googleFont = RobotoSerifFont, weight = FontWeight.Medium),
    Font(googleFont = RobotoSerifFont, weight = FontWeight.Bold),
  )

private val GoogleSansFontFamily =
  FontFamily(
    Font(googleFont = GoogleSansFont, weight = FontWeight.Normal),
    Font(googleFont = GoogleSansFont, weight = FontWeight.Medium),
    Font(googleFont = GoogleSansFont, weight = FontWeight.SemiBold),
    Font(googleFont = GoogleSansFont, weight = FontWeight.Bold),
  )

private val LoraFontFamily =
  FontFamily(
    Font(googleFont = LoraFont, weight = FontWeight.Normal),
    Font(googleFont = LoraFont, weight = FontWeight.Medium),
    Font(googleFont = LoraFont, weight = FontWeight.Bold),
  )

private val MerriweatherFontFamily =
  FontFamily(
    Font(googleFont = MerriweatherFont, weight = FontWeight.Normal),
    Font(googleFont = MerriweatherFont, weight = FontWeight.Medium),
    Font(googleFont = MerriweatherFont, weight = FontWeight.Bold),
  )

private val GolosPreviewFontFamily =
  FontFamily(Font(googleFont = GolosFont, weight = FontWeight.Normal))

private val ComicNeuePreviewFontFamily =
  FontFamily(Font(googleFont = ComicNeueFont, weight = FontWeight.Normal))

private val RobotoSerifPreviewFontFamily =
  FontFamily(Font(googleFont = RobotoSerifFont, weight = FontWeight.Normal))

private val GoogleSansPreviewFontFamily =
  FontFamily(Font(googleFont = GoogleSansFont, weight = FontWeight.Normal))

private val LoraPreviewFontFamily =
  FontFamily(Font(googleFont = LoraFont, weight = FontWeight.Normal))

private val MerriweatherPreviewFontFamily =
  FontFamily(Font(googleFont = MerriweatherFont, weight = FontWeight.Normal))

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
    AppFont.Merriweather -> MerriweatherFontFamily
  }

@Composable
internal actual fun AppFont.toPreviewFontFamily(): FontFamily =
  when (this) {
    AppFont.System -> FontFamily.Default
    AppFont.Outfit -> rememberPreviewFontFamily(Res.font.outfit_regular)
    AppFont.Golos -> GolosPreviewFontFamily
    AppFont.ComicNeue -> ComicNeuePreviewFontFamily
    AppFont.RobotoSerif -> RobotoSerifPreviewFontFamily
    AppFont.GoogleSans -> GoogleSansPreviewFontFamily
    AppFont.Lora -> LoraPreviewFontFamily
    AppFont.Merriweather -> MerriweatherPreviewFontFamily
  }
