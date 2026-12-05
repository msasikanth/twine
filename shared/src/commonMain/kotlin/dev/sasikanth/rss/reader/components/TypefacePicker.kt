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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.data.repository.AppFont
import dev.sasikanth.rss.reader.data.repository.isPremium
import dev.sasikanth.rss.reader.resources.icons.StarShine
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.LocalAppFont
import dev.sasikanth.rss.reader.ui.displayName
import dev.sasikanth.rss.reader.ui.toFontFamily
import dev.sasikanth.rss.reader.utils.rememberSelectionListState
import dev.sasikanth.rss.reader.utils.scrollOnMouseWheel
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.readerFontMatchApp

@Composable
internal fun TypefacePickerRow(
  selectedFont: AppFont?,
  isSubscribed: Boolean,
  onFontSelected: (AppFont?) -> Unit,
  modifier: Modifier = Modifier,
  includeMatchApp: Boolean = false,
  matchAppFont: AppFont = LocalAppFont.current,
  contentPadding: PaddingValues = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
) {
  val selectedIndex =
    if (includeMatchApp) {
      if (selectedFont == null) 0 else AppFont.entries.indexOf(selectedFont) + 1
    } else {
      AppFont.entries.indexOf(selectedFont).coerceAtLeast(0)
    }
  val typefaceListState = rememberSelectionListState(selectedIndex)

  LazyRow(
    state = typefaceListState,
    modifier = modifier.fillMaxWidth().scrollOnMouseWheel(typefaceListState),
    contentPadding = contentPadding,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (includeMatchApp) {
      item(key = "match-app", contentType = "reader-font") {
        SelectablePillChip(
          selected = selectedFont == null,
          label = stringResource(Res.string.readerFontMatchApp),
          fontFamily = matchAppFont.toFontFamily(),
          onClick = { onFontSelected(null) },
        )
      }
    }

    items(items = AppFont.entries, key = { it.name }, contentType = { "reader-font" }) { font ->
      SelectablePillChip(
        selected = font == selectedFont,
        label = font.displayName(),
        fontFamily = font.toFontFamily(),
        onClick = { onFontSelected(font) },
        trailingContent =
          if (font.isPremium && !isSubscribed) {
            { contentColorProducer ->
              val starPainter = rememberVectorPainter(TwineIcons.StarShine)
              Spacer(
                modifier =
                  Modifier.requiredSize(16.dp).drawBehind {
                    with(starPainter) {
                      draw(size = size, colorFilter = ColorFilter.tint(contentColorProducer()))
                    }
                  }
              )
            }
          } else {
            null
          },
      )
    }
  }
}
