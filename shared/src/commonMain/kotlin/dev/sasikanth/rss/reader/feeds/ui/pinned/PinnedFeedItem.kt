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
package dev.sasikanth.rss.reader.feeds.ui.pinned

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.UnreadBadge
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.buildSmoothRectPath

private val PinnedFeedIconShape = SmoothRoundedCornerShape(25)

@Composable
internal fun PinnedFeedItem(
  badgeCount: Long,
  homePageUrl: String,
  feedIconUrl: String,
  showFeedFavIcon: Boolean,
  canShowUnreadPostsCount: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  hasActiveSource: Boolean = false,
  selected: Boolean = false,
  isDragging: Boolean = false,
) {
  val colorScheme = AppTheme.colorScheme
  Box(
    modifier =
      modifier.size(64.dp).graphicsLayer {
        alpha = if (selected || !hasActiveSource) 1f else 0.25f
      },
    contentAlignment = Alignment.Center,
  ) {
    FeedIcon(
      icon = feedIconUrl,
      homepageLink = homePageUrl,
      showFeedFavIcon = showFeedFavIcon,
      contentDescription = null,
      modifier =
        Modifier.requiredSize(48.dp)
          .clip(PinnedFeedIconShape)
          .clickable(enabled = !isDragging, onClick = onClick)
          .drawWithCache {
            val strokeWidth = 1.dp.toPx()
            val halfStroke = strokeWidth / 2f
            val borderStroke = Stroke(width = strokeWidth)
            val borderPath =
              buildSmoothRectPath(
                size = size,
                radiusPx = size.minDimension * 0.25f,
                inset = halfStroke,
              )
            onDrawWithContent {
              drawContent()
              drawPath(path = borderPath, color = colorScheme.outlineVariant, style = borderStroke)
            }
          },
    )

    if (!isDragging && badgeCount > 0 && canShowUnreadPostsCount) {
      UnreadBadge(badgeCount, modifier = Modifier.align(Alignment.TopEnd))
    }
  }
}
