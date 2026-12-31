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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.data.repository.FeedsOrderBy
import dev.sasikanth.rss.reader.feeds.ui.common.AllFeedsHeader
import dev.sasikanth.rss.reader.ui.AppTheme
import kotlin.time.Instant

@Preview(locale = "en", device = "spec:width=360dp,height=720dp,dpi=420")
@Composable
private fun ExpandableGroupsSidebarLightPreview() {
  AppTheme(useDarkTheme = false) { ExpandableGroupsSidebarPreviewContent() }
}

@Preview(locale = "en", device = "spec:width=360dp,height=720dp,dpi=420")
@Composable
private fun ExpandableGroupsSidebarDarkPreview() {
  AppTheme(useDarkTheme = true) { ExpandableGroupsSidebarPreviewContent() }
}

@Composable
private fun ExpandableGroupsSidebarPreviewContent() {
  val now = Instant.fromEpochMilliseconds(1_700_000_000_000L)
  val collapsedGroup =
    FeedGroup(
      id = "group-design",
      name = "Design & Craft",
      feedIds = listOf("f1", "f2", "f3", "f4"),
      feedHomepageLinks = emptyList(),
      feedIconLinks = emptyList(),
      feedShowFavIconSettings = emptyList(),
      numberOfUnreadPosts = 12,
      createdAt = now,
      updatedAt = now,
      pinnedAt = now,
    )
  val expandedGroup =
    FeedGroup(
      id = "group-tech",
      name = "Tech & Engineering",
      feedIds = listOf("f5", "f6", "f7"),
      feedHomepageLinks = emptyList(),
      feedIconLinks = emptyList(),
      feedShowFavIconSettings = emptyList(),
      numberOfUnreadPosts = 28,
      createdAt = now,
      updatedAt = now,
      pinnedAt = null,
    )
  val selectedCollapsedGroup =
    FeedGroup(
      id = "group-news",
      name = "News",
      feedIds = listOf("f8", "f9"),
      feedHomepageLinks = emptyList(),
      feedIconLinks = emptyList(),
      feedShowFavIconSettings = emptyList(),
      numberOfUnreadPosts = 4,
      createdAt = now,
      updatedAt = now,
      pinnedAt = null,
    )
  val emptyGroup =
    FeedGroup(
      id = "group-empty",
      name = "Read Later",
      feedIds = emptyList(),
      feedHomepageLinks = emptyList(),
      feedIconLinks = emptyList(),
      feedShowFavIconSettings = emptyList(),
      numberOfUnreadPosts = 0,
      createdAt = now,
      updatedAt = now,
      pinnedAt = null,
    )

  val expandedGroupFeeds =
    listOf(
      Feed(
        id = "f5",
        name = "Daring Fireball",
        icon = "",
        description = "",
        link = "https://daringfireball.net/feeds/main",
        homepageLink = "https://daringfireball.net",
        createdAt = now,
        pinnedAt = null,
        numberOfUnreadPosts = 5,
      ),
      Feed(
        id = "f6",
        name = "Stratechery",
        icon = "",
        description = "",
        link = "https://stratechery.com/feed",
        homepageLink = "https://stratechery.com",
        createdAt = now,
        pinnedAt = now,
        numberOfUnreadPosts = 23,
      ),
      Feed(
        id = "f7",
        name = "Overreacted",
        icon = "",
        description = "",
        link = "https://overreacted.io/rss.xml",
        homepageLink = "https://overreacted.io",
        createdAt = now,
        pinnedAt = null,
        numberOfUnreadPosts = 0,
        consecutiveFetchErrors = 2,
      ),
    )

  val ungroupedFeeds =
    listOf(
      Feed(
        id = "f10",
        name = "The Verge",
        icon = "",
        description = "",
        link = "https://www.theverge.com/rss/index.xml",
        homepageLink = "https://www.theverge.com",
        createdAt = now,
        pinnedAt = null,
        numberOfUnreadPosts = 19,
      ),
      Feed(
        id = "f11",
        name = "Ars Technica",
        icon = "",
        description = "",
        link = "https://feeds.arstechnica.com/arstechnica/index",
        homepageLink = "https://arstechnica.com",
        createdAt = now,
        pinnedAt = null,
        numberOfUnreadPosts = 7,
      ),
      Feed(
        id = "f12",
        name = "Kottke.org",
        icon = "",
        description = "",
        link = "https://feeds.kottke.org/main",
        homepageLink = "https://kottke.org",
        createdAt = now,
        pinnedAt = null,
        numberOfUnreadPosts = 0,
      ),
    )

  Column(
    modifier = Modifier.fillMaxSize().background(AppTheme.colorScheme.backdrop).padding(top = 12.dp)
  ) {
    AllFeedsHeader(
      feedsCount = 12,
      visibleFeedsCount = 12,
      feedsSortOrder = FeedsOrderBy.Latest,
      hideFeedsWithoutUnreadPosts = false,
      onFeedsSortChange = {},
      onHideFeedsWithoutUnreadPostsChange = {},
      onFeedHealthClick = {},
      onAddNewFeedClick = {},
      onCreateNewGroupClick = {},
    )

    FeedGroupItem(
      feedGroup = collapsedGroup,
      canShowUnreadPostsCount = true,
      isInMultiSelectMode = false,
      selected = false,
      onFeedGroupSelect = {},
      onFeedGroupClick = {},
      isExpanded = false,
      canExpand = true,
      onToggleExpand = {},
      dropdownMenuContent = {},
      modifier = Modifier.padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 4.dp),
    )

    FeedGroupItem(
      feedGroup = expandedGroup,
      canShowUnreadPostsCount = true,
      isInMultiSelectMode = false,
      selected = false,
      onFeedGroupSelect = {},
      onFeedGroupClick = {},
      isExpanded = true,
      canExpand = true,
      hasVisibleChildren = true,
      onToggleExpand = {},
      dropdownMenuContent = {},
      modifier = Modifier.padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 0.dp),
    )

    expandedGroupFeeds.forEachIndexed { index, feed ->
      val isLast = index == expandedGroupFeeds.lastIndex
      FeedListItem(
        feed = feed,
        canShowUnreadPostsCount = true,
        isInMultiSelectMode = false,
        isFeedSelected = index == 0,
        onFeedClick = {},
        onFeedSelect = {},
        onSyncErrorClick = {},
        isInExpandedGroup = true,
        isLastInExpandedGroup = isLast,
        dropdownMenuContent = {},
        modifier =
          Modifier.padding(
            start = 8.dp,
            top = 0.dp,
            end = 8.dp,
            bottom = if (isLast) 4.dp else 0.dp,
          ),
      )
    }

    FeedGroupItem(
      feedGroup = selectedCollapsedGroup,
      canShowUnreadPostsCount = true,
      isInMultiSelectMode = false,
      selected = true,
      onFeedGroupSelect = {},
      onFeedGroupClick = {},
      isExpanded = false,
      canExpand = true,
      onToggleExpand = {},
      dropdownMenuContent = {},
      modifier = Modifier.padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 4.dp),
    )

    FeedGroupItem(
      feedGroup = emptyGroup,
      canShowUnreadPostsCount = true,
      isInMultiSelectMode = false,
      selected = false,
      onFeedGroupSelect = {},
      onFeedGroupClick = {},
      isExpanded = false,
      canExpand = false,
      onToggleExpand = {},
      dropdownMenuContent = {},
      modifier = Modifier.padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 4.dp),
    )

    Spacer(Modifier.requiredHeight(8.dp))

    ungroupedFeeds.forEach { feed ->
      FeedListItem(
        feed = feed,
        canShowUnreadPostsCount = true,
        isInMultiSelectMode = false,
        isFeedSelected = false,
        onFeedClick = {},
        onFeedSelect = {},
        onSyncErrorClick = {},
        dropdownMenuContent = {},
        modifier = Modifier.padding(start = 8.dp, top = 4.dp, end = 8.dp, bottom = 4.dp),
      )
    }
  }
}
