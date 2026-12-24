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

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.markdown.UserHighlightCornerRadius
import dev.sasikanth.rss.reader.markdown.UserHighlightHorizontalPad
import dev.sasikanth.rss.reader.markdown.UserHighlightVerticalInset
import dev.sasikanth.rss.reader.markdown.buildSmoothHighlightSegments
import dev.sasikanth.rss.reader.markdown.drawSmoothHighlightSegments
import dev.sasikanth.rss.reader.ui.AppTheme

@Composable
internal fun HighlightedQuoteText(
  text: String,
  highlightColor: HighlightColor,
  isDarkTheme: Boolean,
  modifier: Modifier = Modifier,
  style: TextStyle = MaterialTheme.typography.bodyMedium,
  color: Color = AppTheme.colorScheme.onSurface,
  maxLines: Int = 4,
  overflow: TextOverflow = TextOverflow.Ellipsis,
) {
  var layoutResult by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
  val fill = highlightColor.fillColor(isDarkTheme)

  Text(
    text = text,
    style = style,
    color = color,
    maxLines = maxLines,
    overflow = overflow,
    onTextLayout = { layoutResult = it },
    modifier =
      modifier.drawWithCache {
        val layout = layoutResult
        val segments =
          if (layout != null && text.isNotEmpty()) {
            buildSmoothHighlightSegments(
              layoutResult = layout,
              range = 0..(text.length - 1),
              horizontalPadPx = UserHighlightHorizontalPad.toPx(),
              verticalInsetPx = UserHighlightVerticalInset.toPx(),
              cornerRadiusPx = UserHighlightCornerRadius.toPx(),
            )
          } else {
            emptyList()
          }
        onDrawBehind {
          if (segments.isNotEmpty()) {
            drawSmoothHighlightSegments(segments = segments, color = fill)
          }
        }
      },
  )
}
