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

package dev.sasikanth.rss.reader.reader.highlights

import androidx.compose.ui.graphics.Color
import dev.sasikanth.rss.reader.core.model.local.HighlightColor

internal fun HighlightColor.fillColor(isDarkTheme: Boolean): Color =
  when (this) {
    HighlightColor.Amber ->
      if (isDarkTheme) Color(0xFFF5B83D).copy(alpha = 0.24f)
      else Color(0xFFF5B83D).copy(alpha = 0.30f)
    HighlightColor.Green ->
      if (isDarkTheme) Color(0xFF5DC47A).copy(alpha = 0.24f)
      else Color(0xFF5DC47A).copy(alpha = 0.26f)
    HighlightColor.Blue ->
      if (isDarkTheme) Color(0xFF5BA4E5).copy(alpha = 0.24f)
      else Color(0xFF5BA4E5).copy(alpha = 0.24f)
    HighlightColor.Rose ->
      if (isDarkTheme) Color(0xFFE57B96).copy(alpha = 0.24f)
      else Color(0xFFE57B96).copy(alpha = 0.25f)
  }

internal fun HighlightColor.underlineColor(isDarkTheme: Boolean): Color =
  when (this) {
    HighlightColor.Amber ->
      if (isDarkTheme) Color(0xFFF5B83D).copy(alpha = 0.65f)
      else Color(0xFFC4860C).copy(alpha = 0.60f)
    HighlightColor.Green ->
      if (isDarkTheme) Color(0xFF5DC47A).copy(alpha = 0.65f)
      else Color(0xFF2D8A4E).copy(alpha = 0.58f)
    HighlightColor.Blue ->
      if (isDarkTheme) Color(0xFF5BA4E5).copy(alpha = 0.65f)
      else Color(0xFF266FB0).copy(alpha = 0.58f)
    HighlightColor.Rose ->
      if (isDarkTheme) Color(0xFFE57B96).copy(alpha = 0.65f)
      else Color(0xFFB3405E).copy(alpha = 0.58f)
  }

internal fun HighlightColor.swatchColor(isDarkTheme: Boolean): Color =
  when (this) {
    HighlightColor.Amber -> if (isDarkTheme) Color(0xFFF5C156) else Color(0xFFE8A723)
    HighlightColor.Green -> if (isDarkTheme) Color(0xFF6CCF87) else Color(0xFF42A863)
    HighlightColor.Blue -> if (isDarkTheme) Color(0xFF6EB2EC) else Color(0xFF3E8ED4)
    HighlightColor.Rose -> if (isDarkTheme) Color(0xFFEC8DA5) else Color(0xFFD65E7D)
  }

internal fun HighlightColor.onSwatchColor(isDarkTheme: Boolean): Color =
  when (this) {
    HighlightColor.Amber -> Color(0xFF2B1D00)
    HighlightColor.Green -> if (isDarkTheme) Color(0xFF0A2E17) else Color.White
    HighlightColor.Blue -> if (isDarkTheme) Color(0xFF0A243C) else Color.White
    HighlightColor.Rose -> if (isDarkTheme) Color(0xFF3E101E) else Color.White
  }
