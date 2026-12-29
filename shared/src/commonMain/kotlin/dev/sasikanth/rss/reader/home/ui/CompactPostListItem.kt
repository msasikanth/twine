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

package dev.sasikanth.rss.reader.home.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.PostItemHighlightAlphaSpec
import dev.sasikanth.rss.reader.ui.PostItemReadAlphaSpec
import dev.sasikanth.rss.reader.ui.PostItemUnreadDotSpec
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.buildSmoothRectPath
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.LocalHasPointer
import dev.sasikanth.rss.reader.utils.LocalWindowSizeClass
import dev.sasikanth.rss.reader.utils.onPointerContextMenu
import dev.sasikanth.rss.reader.utils.truncateForDisplay

@Composable
internal fun CompactPostListItem(
  item: ResolvedPost,
  actions: PostItemActions,
  modifier: Modifier = Modifier,
  reduceReadItemAlpha: Boolean = false,
  highlighted: Boolean = false,
  postMetadataConfig: PostMetadataConfig = PostMetadataConfig.DEFAULT,
  contentPadding: PaddingValues = compactPostListPadding,
  actionLabels: PostActionLabels? = null,
  sharedElementScope: PostSharedElementScope? = null,
) {
  var readStatus by remember(item.id, item.read) { mutableStateOf(item.read) }
  val (audioDownloadStatus, onAudioDownloadAction) = rememberAudioDownloadActionState(item)
  val readAlpha =
    rememberLazyAnimatedFloat(
      key = item.id,
      targetValue =
        if (readStatus && reduceReadItemAlpha) Constants.ITEM_READ_ALPHA
        else Constants.ITEM_UNREAD_ALPHA,
      animationSpec = PostItemReadAlphaSpec,
    )
  var showDropdown by remember(item.id) { mutableStateOf(false) }
  var contextMenuOffset by remember(item.id) { mutableStateOf<Offset?>(null) }
  val highlightAlpha =
    rememberLazyAnimatedFloat(
      key = item.id,
      targetValue = if (highlighted) 1f else 0f,
      animationSpec = PostItemHighlightAlphaSpec,
    )
  val colorScheme = AppTheme.colorScheme
  val errorColor = MaterialTheme.colorScheme.error
  val layoutDirection = LocalLayoutDirection.current
  val innerContentPadding =
    remember(contentPadding, layoutDirection) {
      PaddingValues(
        start =
          (contentPadding.calculateStartPadding(layoutDirection) -
              PostItemHighlightHorizontalPadding)
            .coerceAtLeast(0.dp),
        top = contentPadding.calculateTopPadding(),
        end =
          (contentPadding.calculateEndPadding(layoutDirection) - PostItemHighlightHorizontalPadding)
            .coerceAtLeast(0.dp),
        bottom = contentPadding.calculateBottomPadding(),
      )
    }
  val unreadCutoutColor =
    remember(colorScheme, highlightAlpha) {
      {
        val currentHighlightAlpha = highlightAlpha.value
        if (currentHighlightAlpha > 0f) {
          colorScheme.surfaceContainerHighest
            .copy(alpha = currentHighlightAlpha)
            .compositeOver(colorScheme.backdrop)
        } else {
          colorScheme.backdrop
        }
      }
    }

  ContextMenuHost(
    enabled = LocalHasPointer.current || contextMenuOffset != null,
    modifier = modifier,
    contextMenuOffset = contextMenuOffset,
    postLink = item.link,
    postRead = readStatus,
    config = postMetadataConfig,
    showDropdown = showDropdown,
    onDismissRequest = {
      showDropdown = false
      contextMenuOffset = null
    },
    onTogglePostRead = {
      readStatus = !readStatus
      actions.onToggleRead(readStatus)
    },
    onMarkAboveAsRead = actions.onMarkAboveAsRead,
    onMarkBelowAsRead = actions.onMarkBelowAsRead,
    audioDownloadStatus = audioDownloadStatus,
    onAudioDownloadAction = onAudioDownloadAction,
  ) { itemModifier ->
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier =
        itemModifier
          .padding(horizontal = PostItemHighlightHorizontalPadding)
          .clip(PostItemShape)
          .combinedClickable(onClick = actions.onClick, onLongClick = { showDropdown = true })
          .onPointerContextMenu { offset ->
            contextMenuOffset = offset
            showDropdown = true
          }
          .drawBehind {
            val currentHighlightAlpha = highlightAlpha.value
            if (currentHighlightAlpha > 0f) {
              drawRect(
                color = colorScheme.surfaceContainerHighest.copy(alpha = currentHighlightAlpha)
              )
            }
          }
          .padding(innerContentPadding)
          .then(
            if (reduceReadItemAlpha) {
              Modifier.graphicsLayer {
                this.alpha = readAlpha.value
                compositingStrategy = CompositingStrategy.ModulateAlpha
              }
            } else {
              Modifier
            }
          ),
    ) {
      val unreadProgress =
        rememberLazyAnimatedFloat(
          key = item.id,
          targetValue = if (postMetadataConfig.showUnreadIndicator && !readStatus) 1f else 0f,
          animationSpec = PostItemUnreadDotSpec,
        )
      Box(
        modifier =
          Modifier.requiredSize(24.dp).drawWithCache {
            val dotRadius = 4.dp.toPx()
            val haloRadius = 5.dp.toPx()
            val dotCenterX =
              if (layoutDirection == LayoutDirection.Ltr) size.width - dotRadius else dotRadius
            val dotCenter = Offset(dotCenterX, dotRadius)
            onDrawWithContent {
              drawContent()
              val progress = unreadProgress.value.coerceIn(0f, 1f)
              if (progress > 0.001f) {
                val dotAlpha = (progress / 0.35f).coerceIn(0f, 1f)
                drawCircle(
                  color = unreadCutoutColor().copy(alpha = dotAlpha),
                  radius = haloRadius * progress,
                  center = dotCenter,
                )
                drawCircle(
                  color = errorColor.copy(alpha = dotAlpha),
                  radius = dotRadius * progress,
                  center = dotCenter,
                )
              }
            }
          }
      ) {
        FeedIcon(
          icon = item.feedIcon,
          homepageLink = item.feedHomepageLink,
          showFeedFavIcon = item.showFeedFavIcon,
          contentDescription = null,
          modifier =
            Modifier.requiredSize(20.dp)
              .drawWithCache {
                val strokeWidth = 1.dp.toPx()
                val halfStroke = strokeWidth / 2f
                val borderPath =
                  buildSmoothRectPath(
                    size = size,
                    radiusPx = size.minDimension * 0.25f,
                    inset = halfStroke,
                  )
                val borderStyle = Stroke(width = strokeWidth)
                onDrawWithContent {
                  drawContent()
                  drawPath(
                    path = borderPath,
                    color = colorScheme.outlineVariant,
                    style = borderStyle,
                  )
                }
              }
              .align(Alignment.Center),
        )
      }

      Spacer(Modifier.requiredWidth(16.dp))

      val displayTitle =
        remember(item.title, item.description) {
          item.title.ifBlank { item.description }.truncateForDisplay()
        }
      Text(
        text = displayTitle,
        style = MaterialTheme.typography.titleMedium,
        color = { colorScheme.onSurface },
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )

      Spacer(Modifier.requiredWidth(16.dp))

      PostActions(
        postLink = item.link,
        postBookmarked = item.bookmarked,
        postRead = readStatus,
        config = postMetadataConfig,
        commentsLink = item.commentsLink,
        showDropdown = contextMenuOffset == null && showDropdown,
        onDropdownChange = { showDropdown = it },
        onBookmarkClick = actions.onBookmarkClick,
        onCommentsClick = actions.onCommentsClick,
        actionLabels = actionLabels,
        onMarkAboveAsRead = actions.onMarkAboveAsRead,
        onMarkBelowAsRead = actions.onMarkBelowAsRead,
        audioDownloadStatus = audioDownloadStatus,
        onAudioDownloadAction = onAudioDownloadAction,
      ) {
        readStatus = !readStatus
        actions.onToggleRead(readStatus)
      }
    }
  }
}

internal val compactPostListPadding: PaddingValues
  @Composable
  @ReadOnlyComposable
  get() {
    val sizeClass = LocalWindowSizeClass.current
    return when {
      sizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND) ->
        CompactPostListExpandedPadding
      else -> CompactPostListDefaultPadding
    }
  }
private val CompactPostListExpandedPadding = PaddingValues(horizontal = 128.dp, vertical = 12.dp)
private val CompactPostListDefaultPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
