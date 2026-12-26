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

package dev.sasikanth.rss.reader.search.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.SearchContentType
import dev.sasikanth.rss.reader.core.model.local.SearchDateRange
import dev.sasikanth.rss.reader.core.model.local.SearchFilters
import dev.sasikanth.rss.reader.core.model.local.SearchReadStatus
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.resources.icons.Account
import dev.sasikanth.rss.reader.resources.icons.All
import dev.sasikanth.rss.reader.resources.icons.Bookmarked
import dev.sasikanth.rss.reader.resources.icons.CalendarClock
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.DoneAll
import dev.sasikanth.rss.reader.resources.icons.RadioUnselected
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.utils.scrollOnMouseWheel
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.bookmarks
import twine.shared.generated.resources.postsAll
import twine.shared.generated.resources.postsToday
import twine.shared.generated.resources.postsUnread
import twine.shared.generated.resources.searchFilterDate
import twine.shared.generated.resources.searchFilterDateAny
import twine.shared.generated.resources.searchFilterDateCustom
import twine.shared.generated.resources.searchFilterDateLast30Days
import twine.shared.generated.resources.searchFilterDateLast7Days
import twine.shared.generated.resources.searchFilterRead
import twine.shared.generated.resources.searchFilterStatus
import twine.shared.generated.resources.searchFilterType
import twine.shared.generated.resources.searchFilterTypeArticles
import twine.shared.generated.resources.searchFilterTypePodcasts
import twine.shared.generated.resources.searchFilterTypeVideos

@Composable
internal fun ActiveSearchFilterChips(
  selectedSource: Source?,
  filters: SearchFilters,
  onSourceClick: () -> Unit,
  onClearSourceClick: () -> Unit,
  onReadStatusChange: (SearchReadStatus) -> Unit,
  onOnlyBookmarkedChange: (Boolean) -> Unit,
  onContentTypeChange: (SearchContentType) -> Unit,
  onDateRangeChange: (SearchDateRange) -> Unit,
  onOpenCustomDateRange: () -> Unit,
  onAuthorClick: () -> Unit,
  onClearAuthorClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val scrollState = rememberScrollState()

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .scrollOnMouseWheel(scrollState)
        .horizontalScroll(scrollState)
        .padding(horizontal = 16.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (selectedSource != null) {
      val sourceLabel =
        when (selectedSource) {
          is Feed -> selectedSource.name
          is FeedGroup -> selectedSource.name
          else -> ""
        }
      SearchFilterChip(
        selected = true,
        onClick = onSourceClick,
        label = sourceLabel,
        onTrailingIconClick = onClearSourceClick,
      )
    }

    if (filters.readStatus != SearchReadStatus.All) {
      StatusFilterChip(readStatus = filters.readStatus, onReadStatusChange = onReadStatusChange)
    }

    if (filters.onlyBookmarked) {
      SearchFilterChip(
        selected = true,
        onClick = { onOnlyBookmarkedChange(false) },
        label = stringResource(Res.string.bookmarks),
        icon = {
          Icon(
            imageVector = TwineIcons.Bookmarked,
            contentDescription = null,
            modifier = Modifier.requiredSize(16.dp),
          )
        },
        onTrailingIconClick = { onOnlyBookmarkedChange(false) },
      )
    }

    if (filters.dateRange.isActive) {
      DateFilterChip(
        dateRange = filters.dateRange,
        onDateRangeChange = onDateRangeChange,
        onOpenCustomDateRange = onOpenCustomDateRange,
      )
    }

    if (filters.contentType != SearchContentType.All) {
      ContentTypeFilterChip(
        contentType = filters.contentType,
        onContentTypeChange = onContentTypeChange,
      )
    }

    val author = filters.author
    if (!author.isNullOrBlank()) {
      SearchFilterChip(
        selected = true,
        onClick = onAuthorClick,
        label = author,
        icon = {
          Icon(
            imageVector = TwineIcons.Account,
            contentDescription = null,
            modifier = Modifier.requiredSize(16.dp),
          )
        },
        onTrailingIconClick = onClearAuthorClick,
      )
    }
  }
}

@Composable
private fun StatusFilterChip(
  readStatus: SearchReadStatus,
  onReadStatusChange: (SearchReadStatus) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  val isSelected = readStatus != SearchReadStatus.All
  Box {
    SearchFilterChip(
      selected = isSelected,
      onClick = { expanded = true },
      label =
        when (readStatus) {
          SearchReadStatus.All -> stringResource(Res.string.searchFilterStatus)
          SearchReadStatus.Unread -> stringResource(Res.string.postsUnread)
          SearchReadStatus.Read -> stringResource(Res.string.searchFilterRead)
        },
      icon = {
        Icon(
          imageVector =
            when (readStatus) {
              SearchReadStatus.Read -> TwineIcons.DoneAll
              else -> TwineIcons.RadioUnselected
            },
          contentDescription = null,
          modifier = Modifier.requiredSize(16.dp),
        )
      },
      onTrailingIconClick =
        if (isSelected) {
          { onReadStatusChange(SearchReadStatus.All) }
        } else {
          null
        },
    )

    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      DropdownMenuItem(
        text = stringResource(Res.string.postsAll),
        selected = readStatus == SearchReadStatus.All,
        trailingIcon = if (readStatus == SearchReadStatus.All) TwineIcons.Check else null,
        onClick = {
          onReadStatusChange(SearchReadStatus.All)
          expanded = false
        },
      )
      DropdownMenuItem(
        text = stringResource(Res.string.postsUnread),
        selected = readStatus == SearchReadStatus.Unread,
        trailingIcon = if (readStatus == SearchReadStatus.Unread) TwineIcons.Check else null,
        onClick = {
          onReadStatusChange(SearchReadStatus.Unread)
          expanded = false
        },
      )
      DropdownMenuItem(
        text = stringResource(Res.string.searchFilterRead),
        selected = readStatus == SearchReadStatus.Read,
        trailingIcon = if (readStatus == SearchReadStatus.Read) TwineIcons.Check else null,
        onClick = {
          onReadStatusChange(SearchReadStatus.Read)
          expanded = false
        },
      )
    }
  }
}

@Composable
private fun DateFilterChip(
  dateRange: SearchDateRange,
  onDateRangeChange: (SearchDateRange) -> Unit,
  onOpenCustomDateRange: () -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  val isSelected = dateRange.isActive
  Box {
    SearchFilterChip(
      selected = isSelected,
      onClick = { expanded = true },
      label =
        searchDateRangeLabel(
          dateRange,
          inactiveFallback = stringResource(Res.string.searchFilterDate),
        ),
      icon = {
        Icon(
          imageVector = TwineIcons.CalendarClock,
          contentDescription = null,
          modifier = Modifier.requiredSize(16.dp),
        )
      },
      onTrailingIconClick =
        if (isSelected) {
          { onDateRangeChange(SearchDateRange.Any) }
        } else {
          null
        },
    )

    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      DropdownMenuItem(
        text = stringResource(Res.string.searchFilterDateAny),
        selected = dateRange == SearchDateRange.Any,
        trailingIcon = if (dateRange == SearchDateRange.Any) TwineIcons.Check else null,
        onClick = {
          onDateRangeChange(SearchDateRange.Any)
          expanded = false
        },
      )
      DropdownMenuItem(
        text = stringResource(Res.string.postsToday),
        selected = dateRange == SearchDateRange.Today,
        trailingIcon = if (dateRange == SearchDateRange.Today) TwineIcons.Check else null,
        onClick = {
          onDateRangeChange(SearchDateRange.Today)
          expanded = false
        },
      )
      DropdownMenuItem(
        text = stringResource(Res.string.searchFilterDateLast7Days),
        selected = dateRange == SearchDateRange.Last7Days,
        trailingIcon = if (dateRange == SearchDateRange.Last7Days) TwineIcons.Check else null,
        onClick = {
          onDateRangeChange(SearchDateRange.Last7Days)
          expanded = false
        },
      )
      DropdownMenuItem(
        text = stringResource(Res.string.searchFilterDateLast30Days),
        selected = dateRange == SearchDateRange.Last30Days,
        trailingIcon = if (dateRange == SearchDateRange.Last30Days) TwineIcons.Check else null,
        onClick = {
          onDateRangeChange(SearchDateRange.Last30Days)
          expanded = false
        },
      )
      DropdownMenuItem(
        text = stringResource(Res.string.searchFilterDateCustom),
        selected = dateRange is SearchDateRange.Custom,
        trailingIcon = if (dateRange is SearchDateRange.Custom) TwineIcons.Check else null,
        onClick = {
          expanded = false
          onOpenCustomDateRange()
        },
      )
    }
  }
}

@Composable
private fun ContentTypeFilterChip(
  contentType: SearchContentType,
  onContentTypeChange: (SearchContentType) -> Unit,
) {
  var expanded by remember { mutableStateOf(false) }
  val isSelected = contentType != SearchContentType.All
  Box {
    SearchFilterChip(
      selected = isSelected,
      onClick = { expanded = true },
      label =
        when (contentType) {
          SearchContentType.All -> stringResource(Res.string.searchFilterType)
          SearchContentType.Articles -> stringResource(Res.string.searchFilterTypeArticles)
          SearchContentType.Podcasts -> stringResource(Res.string.searchFilterTypePodcasts)
          SearchContentType.Videos -> stringResource(Res.string.searchFilterTypeVideos)
        },
      icon = {
        Icon(
          imageVector = contentTypeIcon(contentType),
          contentDescription = null,
          modifier = Modifier.requiredSize(16.dp),
        )
      },
      onTrailingIconClick =
        if (isSelected) {
          { onContentTypeChange(SearchContentType.All) }
        } else {
          null
        },
    )

    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
      DropdownMenuItem(
        text = stringResource(Res.string.postsAll),
        selected = contentType == SearchContentType.All,
        trailingIcon = if (contentType == SearchContentType.All) TwineIcons.Check else null,
        onClick = {
          onContentTypeChange(SearchContentType.All)
          expanded = false
        },
      )
      DropdownMenuItem(
        text = stringResource(Res.string.searchFilterTypeArticles),
        selected = contentType == SearchContentType.Articles,
        trailingIcon = if (contentType == SearchContentType.Articles) TwineIcons.Check else null,
        onClick = {
          onContentTypeChange(SearchContentType.Articles)
          expanded = false
        },
      )
      DropdownMenuItem(
        text = stringResource(Res.string.searchFilterTypePodcasts),
        selected = contentType == SearchContentType.Podcasts,
        trailingIcon = if (contentType == SearchContentType.Podcasts) TwineIcons.Check else null,
        onClick = {
          onContentTypeChange(SearchContentType.Podcasts)
          expanded = false
        },
      )
      DropdownMenuItem(
        text = stringResource(Res.string.searchFilterTypeVideos),
        selected = contentType == SearchContentType.Videos,
        trailingIcon = if (contentType == SearchContentType.Videos) TwineIcons.Check else null,
        onClick = {
          onContentTypeChange(SearchContentType.Videos)
          expanded = false
        },
      )
    }
  }
}

@Composable
private fun SearchFilterChip(
  selected: Boolean,
  onClick: () -> Unit,
  label: String,
  modifier: Modifier = Modifier,
  icon: @Composable (() -> Unit)? = null,
  onTrailingIconClick: (() -> Unit)? = null,
) {
  val colorScheme = AppTheme.colorScheme
  val contentColor = if (selected) colorScheme.onPrimary else colorScheme.onSurface

  Row(
    modifier =
      modifier
        .clip(FilterChipShape)
        .drawWithCache {
          val outline = FilterChipShape.createOutline(size, layoutDirection, this)
          onDrawBehind {
            drawOutline(
              outline = outline,
              color = if (selected) colorScheme.primary else colorScheme.surfaceContainer,
            )
          }
        }
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (icon != null) {
      CompositionLocalProvider(LocalContentColor provides contentColor) { icon() }
    }
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      color = contentColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    if (onTrailingIconClick != null) {
      IconButton(onClick = onTrailingIconClick, modifier = Modifier.requiredSize(18.dp)) {
        Icon(imageVector = TwineIcons.Close, contentDescription = null, tint = contentColor)
      }
    }
  }
}

private val FilterChipShape = SmoothRoundedCornerShape(12.dp)
