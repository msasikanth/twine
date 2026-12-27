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

package dev.sasikanth.rss.reader.feeds.ui.common

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemKey
import dev.sasikanth.rss.reader.components.DropdownMenuDivider
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.feeds.ui.FeedListItem
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.Edit
import dev.sasikanth.rss.reader.resources.icons.MarkAllAsRead
import dev.sasikanth.rss.reader.resources.icons.NewGroup
import dev.sasikanth.rss.reader.resources.icons.Pin
import dev.sasikanth.rss.reader.resources.icons.PinFilled
import dev.sasikanth.rss.reader.resources.icons.RemoveFeed
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.utils.bottomPaddingOfSourceItem
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.actionAddTo
import twine.shared.generated.resources.actionPin
import twine.shared.generated.resources.actionSelect
import twine.shared.generated.resources.actionUnpin
import twine.shared.generated.resources.edit
import twine.shared.generated.resources.feedOptionRemove
import twine.shared.generated.resources.markAllAsRead

internal fun LazyListScope.sourcesSearchResults(
  searchResults: LazyPagingItems<Feed>,
  selectedSourceIds: Set<String>,
  activeSource: Source?,
  canShowUnreadPostsCount: Boolean,
  isInMultiSelectMode: Boolean,
  onSourceClick: (Source) -> Unit,
  onToggleSourceSelection: (Source) -> Unit,
  onPinClick: (Source) -> Unit,
  onSourceEditClick: (Source) -> Unit,
  onAddToGroupClick: (Source) -> Unit,
  onRemoveSourceClick: (Source) -> Unit,
  onMarkAsReadClick: (Source) -> Unit,
) {
  items(
    count = searchResults.itemCount,
    key = searchResults.itemKey { "SearchResult:${it.id}" },
    contentType = { "FeedListItem" },
  ) { index ->
    val feed = searchResults[index]
    val startPadding = 24.dp
    val endPadding = 24.dp
    val topPadding = 4.dp
    val bottomPadding = bottomPaddingOfSourceItem(index, searchResults.itemCount)

    if (feed != null) {
      FeedListItem(
        feed = feed,
        canShowUnreadPostsCount = canShowUnreadPostsCount,
        isInMultiSelectMode = isInMultiSelectMode,
        isFeedSelected =
          if (isInMultiSelectMode) {
            selectedSourceIds.contains(feed.id)
          } else {
            activeSource?.id == feed.id
          },
        onFeedClick = onSourceClick,
        onFeedSelect = onToggleSourceSelection,
        onSyncErrorClick = onSourceEditClick,
        modifier =
          Modifier.padding(
            start = startPadding,
            top = topPadding,
            end = endPadding,
            bottom = bottomPadding,
          ),
        dropdownMenuContent = { onDismiss ->
          val isPinned = feed.pinnedAt != null
          DropdownMenuItem(
            text = stringResource(if (isPinned) Res.string.actionUnpin else Res.string.actionPin),
            leadingIcon = if (isPinned) TwineIcons.PinFilled else TwineIcons.Pin,
            onClick = {
              onPinClick(feed)
              onDismiss()
            },
          )

          DropdownMenuItem(
            text = stringResource(Res.string.markAllAsRead),
            leadingIcon = TwineIcons.MarkAllAsRead,
            enabled = feed.numberOfUnreadPosts > 0,
            onClick = {
              onMarkAsReadClick(feed)
              onDismiss()
            },
          )

          DropdownMenuItem(
            text = stringResource(Res.string.actionAddTo),
            leadingIcon = TwineIcons.NewGroup,
            onClick = {
              onAddToGroupClick(feed)
              onDismiss()
            },
          )

          DropdownMenuItem(
            text = stringResource(Res.string.edit),
            leadingIcon = TwineIcons.Edit,
            onClick = {
              onSourceEditClick(feed)
              onDismiss()
            },
          )

          DropdownMenuItem(
            text = stringResource(Res.string.actionSelect),
            leadingIcon = TwineIcons.Check,
            onClick = {
              onToggleSourceSelection(feed)
              onDismiss()
            },
          )

          DropdownMenuDivider()

          DropdownMenuItem(
            text = stringResource(Res.string.feedOptionRemove),
            leadingIcon = TwineIcons.RemoveFeed,
            onClick = {
              onRemoveSourceClick(feed)
              onDismiss()
            },
          )
        },
      )
    }
  }
}
