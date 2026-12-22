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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.data.repository.AppFont
import dev.sasikanth.rss.reader.data.repository.isPremium
import dev.sasikanth.rss.reader.resources.icons.StarShine
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.LocalAppFont
import dev.sasikanth.rss.reader.ui.displayName
import dev.sasikanth.rss.reader.ui.toPreviewFontFamily
import dev.sasikanth.rss.reader.utils.rememberSelectionListState
import dev.sasikanth.rss.reader.utils.scrollOnMouseWheel
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.readerFontMatchApp

private val loadedPreviewFonts = mutableSetOf(AppFont.System)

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
  var revealedCount by remember {
    mutableIntStateOf(
      if (loadedPreviewFonts.size >= AppFont.entries.size) AppFont.entries.size else 0
    )
  }

  LaunchedEffect(selectedFont, matchAppFont, includeMatchApp) {
    if (selectedFont != null) {
      loadedPreviewFonts.add(selectedFont)
    }
    if (includeMatchApp) {
      loadedPreviewFonts.add(matchAppFont)
    }
  }

  LaunchedEffect(Unit) {
    while (revealedCount < AppFont.entries.size) {
      val font = AppFont.entries[revealedCount]
      if (font in loadedPreviewFonts) {
        revealedCount += 1
        continue
      }
      withFrameNanos {}
      loadedPreviewFonts.add(font)
      revealedCount += 1
    }
  }

  val layoutDirection = LocalLayoutDirection.current
  val startPadding = contentPadding.calculateStartPadding(layoutDirection)
  val endPadding = contentPadding.calculateEndPadding(layoutDirection)
  val topPadding = contentPadding.calculateTopPadding()
  val bottomPadding = contentPadding.calculateBottomPadding()

  val scrollbarHoverState = rememberScrollbarHoverState()
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(top = topPadding, bottom = bottomPadding)
        .trackScrollbarHover(scrollbarHoverState)
  ) {
    LazyRow(
      state = typefaceListState,
      modifier = Modifier.fillMaxWidth().scrollOnMouseWheel(typefaceListState),
      contentPadding = PaddingValues(start = startPadding, end = endPadding),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (includeMatchApp) {
        item(key = "match-app", contentType = "reader-font") {
          SelectablePillChip(
            selected = selectedFont == null,
            label = stringResource(Res.string.readerFontMatchApp),
            fontFamily = matchAppFont.toPreviewFontFamily(),
            onClick = remember(onFontSelected) { { onFontSelected(null) } },
          )
        }
      }

      itemsIndexed(
        items = AppFont.entries,
        key = { _, font -> font.name },
        contentType = { _, _ -> "reader-font" },
      ) { index, font ->
        val shouldUsePreviewFont =
          font == AppFont.System ||
            font == selectedFont ||
            font in loadedPreviewFonts ||
            index < revealedCount
        val fontFamily =
          if (shouldUsePreviewFont) {
            font.toPreviewFontFamily()
          } else {
            FontFamily.Default
          }
        SelectablePillChip(
          selected = font == selectedFont,
          label = font.displayName(),
          fontFamily = fontFamily,
          onClick = remember(font, onFontSelected) { { onFontSelected(font) } },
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

    HorizontalScrollbar(
      listState = typefaceListState,
      hoverState = scrollbarHoverState,
      modifier = Modifier.fillMaxWidth().padding(start = startPadding, top = 8.dp, end = endPadding),
    )
  }
}
