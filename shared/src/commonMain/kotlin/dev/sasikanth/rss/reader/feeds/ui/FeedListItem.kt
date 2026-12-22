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
package dev.sasikanth.rss.reader.feeds.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.IconButtonSize
import dev.sasikanth.rss.reader.components.UnreadBadge
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.resources.icons.MoreVert
import dev.sasikanth.rss.reader.resources.icons.Pin
import dev.sasikanth.rss.reader.resources.icons.PinFilled
import dev.sasikanth.rss.reader.resources.icons.SyncError
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.utils.onModifierPrimaryClick
import dev.sasikanth.rss.reader.utils.onPointerContextMenu
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.actionPin
import twine.shared.generated.resources.actionUnpin
import twine.shared.generated.resources.feedSyncErrorTitle
import twine.shared.generated.resources.moreMenuOptions

private val FeedListItemShape = SmoothRoundedCornerShape(16.dp)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FeedListItem(
  feed: Feed,
  canShowUnreadPostsCount: Boolean,
  isInMultiSelectMode: Boolean,
  isFeedSelected: Boolean,
  onFeedClick: (Feed) -> Unit,
  onFeedSelected: (Feed) -> Unit,
  onPinClick: ((Feed) -> Unit)? = null,
  onSyncErrorClick: ((Feed) -> Unit)? = null,
  modifier: Modifier = Modifier,
  interactionSource: MutableInteractionSource? = null,
  dropdownMenuContent: (@Composable ColumnScope.(onDismiss: () -> Unit) -> Unit)? = null,
  haptic: HapticFeedback = LocalHapticFeedback.current,
) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyle = LocalTranslucentStyles.current
  val targetSelectionAlpha = if (isFeedSelected) 1f else 0f
  val initialSelectionAlpha = remember { targetSelectionAlpha }
  var hasSelectionTransitioned by remember { mutableStateOf(false) }
  val selectionAlpha = remember { Animatable(initialSelectionAlpha) }
  if (hasSelectionTransitioned || targetSelectionAlpha != initialSelectionAlpha) {
    LaunchedEffect(targetSelectionAlpha) {
      hasSelectionTransitioned = true
      selectionAlpha.animateTo(targetSelectionAlpha)
    }
  }
  var showDropdownMenu by remember { mutableStateOf(false) }
  var contextMenuOffset by remember { mutableStateOf<Offset?>(null) }

  Box(
    modifier =
      Modifier.fillMaxWidth()
        .then(modifier)
        .clip(FeedListItemShape)
        .drawBehind {
          val alpha = selectionAlpha.value
          if (alpha > 0f) {
            val color = translucentStyle.default.background
            drawRect(color.copy(alpha = color.alpha * alpha))
          }
        }
        .onModifierPrimaryClick {
          haptic.performHapticFeedback(HapticFeedbackType.LongPress)
          onFeedSelected(feed)
        }
        .combinedClickable(
          interactionSource = interactionSource ?: remember { MutableInteractionSource() },
          indication = LocalIndication.current,
          onClick = {
            if (isInMultiSelectMode) {
              haptic.performHapticFeedback(HapticFeedbackType.LongPress)
              onFeedSelected(feed)
            } else {
              onFeedClick(feed)
            }
          },
          onLongClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onFeedSelected(feed)
          },
        )
        .let { base ->
          if (dropdownMenuContent != null && !isInMultiSelectMode) {
            base.onPointerContextMenu { offset ->
              contextMenuOffset = offset
              showDropdownMenu = true
            }
          } else {
            base
          }
        }
  ) {
    Row(
      modifier = Modifier.padding(start = 12.dp, top = 8.dp, end = 8.dp, bottom = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      FeedIcon(
        icon = feed.icon,
        homepageLink = feed.homepageLink,
        showFeedFavIcon = feed.showFeedFavIcon,
        contentDescription = null,
        modifier = Modifier.requiredSize(24.dp),
        contentScale = ContentScale.Crop,
      )

      Spacer(Modifier.requiredWidth(12.dp))

      Text(
        modifier = Modifier.weight(1f),
        text = feed.name,
        style = MaterialTheme.typography.bodyMedium,
        color = { colorScheme.onSurface },
        maxLines = 1,
        overflow = TextOverflow.Clip,
      )

      Spacer(Modifier.requiredWidth(12.dp))

      val hasError = feed.syncError != null || (feed.consecutiveFetchErrors > 0 && !feed.isPaused)
      if (hasError && onSyncErrorClick != null && !isInMultiSelectMode) {
        IconButton(
          icon = TwineIcons.SyncError,
          contentDescription = stringResource(Res.string.feedSyncErrorTitle),
          size = IconButtonSize.Small,
          tint = AppTheme.colorScheme.error,
        ) {
          onSyncErrorClick(feed)
        }

        Spacer(Modifier.requiredWidth(4.dp))
      }

      val numberOfUnreadPosts = feed.numberOfUnreadPosts
      if (canShowUnreadPostsCount && numberOfUnreadPosts > 0 && !isInMultiSelectMode) {
        UnreadBadge(numberOfUnreadPosts)

        Spacer(Modifier.width(16.dp))
      }

      if (isInMultiSelectMode) {
        SelectedCheckIndicator(selected = isFeedSelected)
      }

      if (!isInMultiSelectMode) {
        if (onPinClick != null) {
          val isPinned = feed.pinnedAt != null
          val pinIcon = if (isPinned) TwineIcons.PinFilled else TwineIcons.Pin
          val pinLabel =
            stringResource(if (isPinned) Res.string.actionUnpin else Res.string.actionPin)

          IconButton(icon = pinIcon, contentDescription = pinLabel) { onPinClick(feed) }
        }
      }

      if (!isInMultiSelectMode && dropdownMenuContent != null) {
        Box {
          IconButton(
            icon = TwineIcons.MoreVert,
            contentDescription = stringResource(Res.string.moreMenuOptions),
            onClick = {
              contextMenuOffset = null
              showDropdownMenu = true
            },
          )

          if (contextMenuOffset == null) {
            DropdownMenu(
              expanded = showDropdownMenu,
              onDismissRequest = { showDropdownMenu = false },
            ) {
              dropdownMenuContent { showDropdownMenu = false }
            }
          }
        }
      }
    }

    val contextMenu = dropdownMenuContent
    if (contextMenu != null) {
      contextMenuOffset?.let { offset ->
        Box(
          modifier = Modifier.offset { IntOffset(offset.x.roundToInt(), offset.y.roundToInt()) }
        ) {
          DropdownMenu(
            expanded = showDropdownMenu,
            onDismissRequest = { showDropdownMenu = false },
            offset = DpOffset.Zero,
          ) {
            contextMenu { showDropdownMenu = false }
          }
        }
      }
    }
  }
}
