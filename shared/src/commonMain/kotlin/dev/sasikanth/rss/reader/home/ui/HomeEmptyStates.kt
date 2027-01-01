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

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.EmptyState
import dev.sasikanth.rss.reader.components.InverseButton
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.components.TwinePullToRefreshBox
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.PostsType
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.resources.icons.Add
import dev.sasikanth.rss.reader.resources.icons.DoneAll
import dev.sasikanth.rss.reader.resources.icons.Newsstand
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.RSS
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonAddFeed
import twine.shared.generated.resources.discoveryTitle
import twine.shared.generated.resources.emptyFeedGroup
import twine.shared.generated.resources.emptyStateAllFeeds
import twine.shared.generated.resources.emptyStateRefresh
import twine.shared.generated.resources.emptyStateShowAll
import twine.shared.generated.resources.noFeeds
import twine.shared.generated.resources.noNewPosts
import twine.shared.generated.resources.noPostsLast24Hours
import twine.shared.generated.resources.noPostsToday
import twine.shared.generated.resources.noUnreadPosts

@Composable
internal fun PullToRefreshContent(
  pullToRefreshState: PullToRefreshState,
  isRefreshing: Boolean,
  paddingValues: PaddingValues,
  onRefresh: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = platform !is Platform.Desktop,
  isError: Boolean = false,
  errorKey: Any? = null,
  onErrorClick: (() -> Unit)? = null,
  onErrorDismiss: (() -> Unit)? = null,
  content: @Composable BoxScope.() -> Unit,
) {
  TwinePullToRefreshBox(
    modifier = modifier,
    state = pullToRefreshState,
    isRefreshing = isRefreshing,
    isError = isError,
    errorKey = errorKey,
    onErrorClick = onErrorClick,
    onErrorDismiss = onErrorDismiss,
    onRefresh = onRefresh,
    enabled = enabled,
    indicatorTopPadding = (paddingValues.calculateTopPadding() - 10.dp).coerceAtLeast(0.dp),
    content = content,
  )
}

@Composable
internal fun NoFeeds(
  onAddFeedClick: () -> Unit,
  onDiscoverClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  EmptyState(
    icon = TwineIcons.RSS,
    title = stringResource(Res.string.noFeeds),
    modifier = modifier,
    actions = {
      InverseButton(
        text = stringResource(Res.string.buttonAddFeed),
        icon = TwineIcons.Add,
        onClick = onAddFeedClick,
        modifier = Modifier.fillMaxWidth(),
      )
      TranslucentButton(
        text = stringResource(Res.string.discoveryTitle),
        onClick = onDiscoverClick,
        modifier = Modifier.fillMaxWidth(),
      )
    },
  )
}

@Composable
internal fun NoNewPosts(
  postsType: PostsType,
  activeSource: Source?,
  isSyncing: Boolean,
  onShowAllClick: () -> Unit,
  onAllFeedsClick: () -> Unit,
  onRefreshClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isEmptyGroup = activeSource is FeedGroup && activeSource.feedIds.isEmpty()

  val icon =
    when (postsType) {
      PostsType.UNREAD -> TwineIcons.DoneAll
      PostsType.TODAY,
      PostsType.LAST_24_HOURS,
      PostsType.ALL -> TwineIcons.Newsstand
    }

  val title =
    when (postsType) {
      PostsType.UNREAD -> stringResource(Res.string.noUnreadPosts)
      PostsType.TODAY -> stringResource(Res.string.noPostsToday)
      PostsType.LAST_24_HOURS -> stringResource(Res.string.noPostsLast24Hours)
      PostsType.ALL ->
        if (isEmptyGroup) {
          stringResource(Res.string.emptyFeedGroup)
        } else {
          stringResource(Res.string.noNewPosts)
        }
    }

  EmptyState(
    icon = icon,
    title = title,
    modifier = modifier,
    scrollable = true,
    actions = {
      when (postsType) {
        PostsType.UNREAD,
        PostsType.TODAY,
        PostsType.LAST_24_HOURS -> {
          TranslucentButton(
            text = stringResource(Res.string.emptyStateShowAll),
            onClick = onShowAllClick,
          )
        }
        PostsType.ALL -> {
          if (isEmptyGroup) {
            TranslucentButton(
              text = stringResource(Res.string.emptyStateAllFeeds),
              onClick = onAllFeedsClick,
            )
          } else {
            TranslucentButton(
              text = stringResource(Res.string.emptyStateRefresh),
              enabled = !isSyncing,
              onClick = onRefreshClick,
            )
          }
        }
      }
    },
  )
}
