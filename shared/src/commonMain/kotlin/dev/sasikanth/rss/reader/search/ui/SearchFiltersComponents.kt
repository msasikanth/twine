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

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.components.IconButton as TwineIconButton
import dev.sasikanth.rss.reader.components.IconButtonSize
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.Switch
import dev.sasikanth.rss.reader.components.TextField
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.SearchAuthor
import dev.sasikanth.rss.reader.core.model.local.SearchContentType
import dev.sasikanth.rss.reader.core.model.local.SearchDateRange
import dev.sasikanth.rss.reader.core.model.local.SearchFilters
import dev.sasikanth.rss.reader.core.model.local.SearchReadStatus
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.resources.icons.Account
import dev.sasikanth.rss.reader.resources.icons.All
import dev.sasikanth.rss.reader.resources.icons.ArrowDown
import dev.sasikanth.rss.reader.resources.icons.ArticleShortcut
import dev.sasikanth.rss.reader.resources.icons.Bookmarked
import dev.sasikanth.rss.reader.resources.icons.CalendarClock
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.DoneAll
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.Play
import dev.sasikanth.rss.reader.resources.icons.RSS
import dev.sasikanth.rss.reader.resources.icons.RadioUnselected
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.utils.KeyboardState
import dev.sasikanth.rss.reader.utils.keyboardVisibilityAsState
import dev.sasikanth.rss.reader.utils.scrollOnMouseWheel
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.collections.immutable.ImmutableList
import kotlinx.datetime.LocalDate
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.bookmarks
import twine.shared.generated.resources.postsAll
import twine.shared.generated.resources.postsToday
import twine.shared.generated.resources.postsUnread
import twine.shared.generated.resources.searchFilterAllSources
import twine.shared.generated.resources.searchFilterAnyAuthor
import twine.shared.generated.resources.searchFilterAuthor
import twine.shared.generated.resources.searchFilterAuthorHint
import twine.shared.generated.resources.searchFilterBookmarkedOnly
import twine.shared.generated.resources.searchFilterDate
import twine.shared.generated.resources.searchFilterDateAny
import twine.shared.generated.resources.searchFilterDateApply
import twine.shared.generated.resources.searchFilterDateCustom
import twine.shared.generated.resources.searchFilterDateCustomTitle
import twine.shared.generated.resources.searchFilterDateLast30Days
import twine.shared.generated.resources.searchFilterDateLast7Days
import twine.shared.generated.resources.searchFilterDateRangePlaceholder
import twine.shared.generated.resources.searchFilterNoAuthors
import twine.shared.generated.resources.searchFilterRead
import twine.shared.generated.resources.searchFilterSource
import twine.shared.generated.resources.searchFilterStatus
import twine.shared.generated.resources.searchFilterType
import twine.shared.generated.resources.searchFilterTypeArticles
import twine.shared.generated.resources.searchFilterTypePodcasts
import twine.shared.generated.resources.searchFilterTypeVideos
import twine.shared.generated.resources.searchFiltersReset
import twine.shared.generated.resources.searchFiltersTitle
import twine.shared.generated.resources.statisticsArticlesCount

private val FilterChipShape = SmoothRoundedCornerShape(12.dp)
private val FilterTileShape = SmoothRoundedCornerShape(16.dp)

@Composable
internal fun ActiveSearchFilterChips(
  selectedSource: Source?,
  filters: SearchFilters,
  onSourceClick: () -> Unit,
  onClearSourceClick: () -> Unit,
  onReadStatusChanged: (SearchReadStatus) -> Unit,
  onOnlyBookmarkedChanged: (Boolean) -> Unit,
  onContentTypeChanged: (SearchContentType) -> Unit,
  onDateRangeChanged: (SearchDateRange) -> Unit,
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
      StatusFilterChip(readStatus = filters.readStatus, onReadStatusChanged = onReadStatusChanged)
    }

    if (filters.onlyBookmarked) {
      SearchFilterChip(
        selected = true,
        onClick = { onOnlyBookmarkedChanged(false) },
        label = stringResource(Res.string.bookmarks),
        icon = {
          Icon(
            imageVector = TwineIcons.Bookmarked,
            contentDescription = null,
            modifier = Modifier.requiredSize(16.dp),
          )
        },
        onTrailingIconClick = { onOnlyBookmarkedChanged(false) },
      )
    }

    if (filters.dateRange.isActive) {
      DateFilterChip(
        dateRange = filters.dateRange,
        onDateRangeChanged = onDateRangeChanged,
        onOpenCustomDateRange = onOpenCustomDateRange,
      )
    }

    if (filters.contentType != SearchContentType.All) {
      ContentTypeFilterChip(
        contentType = filters.contentType,
        onContentTypeChanged = onContentTypeChanged,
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
  onReadStatusChanged: (SearchReadStatus) -> Unit,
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
          { onReadStatusChanged(SearchReadStatus.All) }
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
          onReadStatusChanged(SearchReadStatus.All)
          expanded = false
        },
      )
      DropdownMenuItem(
        text = stringResource(Res.string.postsUnread),
        selected = readStatus == SearchReadStatus.Unread,
        trailingIcon = if (readStatus == SearchReadStatus.Unread) TwineIcons.Check else null,
        onClick = {
          onReadStatusChanged(SearchReadStatus.Unread)
          expanded = false
        },
      )
      DropdownMenuItem(
        text = stringResource(Res.string.searchFilterRead),
        selected = readStatus == SearchReadStatus.Read,
        trailingIcon = if (readStatus == SearchReadStatus.Read) TwineIcons.Check else null,
        onClick = {
          onReadStatusChanged(SearchReadStatus.Read)
          expanded = false
        },
      )
    }
  }
}

@Composable
private fun DateFilterChip(
  dateRange: SearchDateRange,
  onDateRangeChanged: (SearchDateRange) -> Unit,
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
          { onDateRangeChanged(SearchDateRange.Any) }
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
          onDateRangeChanged(SearchDateRange.Any)
          expanded = false
        },
      )
      DropdownMenuItem(
        text = stringResource(Res.string.postsToday),
        selected = dateRange == SearchDateRange.Today,
        trailingIcon = if (dateRange == SearchDateRange.Today) TwineIcons.Check else null,
        onClick = {
          onDateRangeChanged(SearchDateRange.Today)
          expanded = false
        },
      )
      DropdownMenuItem(
        text = stringResource(Res.string.searchFilterDateLast7Days),
        selected = dateRange == SearchDateRange.Last7Days,
        trailingIcon = if (dateRange == SearchDateRange.Last7Days) TwineIcons.Check else null,
        onClick = {
          onDateRangeChanged(SearchDateRange.Last7Days)
          expanded = false
        },
      )
      DropdownMenuItem(
        text = stringResource(Res.string.searchFilterDateLast30Days),
        selected = dateRange == SearchDateRange.Last30Days,
        trailingIcon = if (dateRange == SearchDateRange.Last30Days) TwineIcons.Check else null,
        onClick = {
          onDateRangeChanged(SearchDateRange.Last30Days)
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
  onContentTypeChanged: (SearchContentType) -> Unit,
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
          { onContentTypeChanged(SearchContentType.All) }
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
          onContentTypeChanged(SearchContentType.All)
          expanded = false
        },
      )
      DropdownMenuItem(
        text = stringResource(Res.string.searchFilterTypeArticles),
        selected = contentType == SearchContentType.Articles,
        trailingIcon = if (contentType == SearchContentType.Articles) TwineIcons.Check else null,
        onClick = {
          onContentTypeChanged(SearchContentType.Articles)
          expanded = false
        },
      )
      DropdownMenuItem(
        text = stringResource(Res.string.searchFilterTypePodcasts),
        selected = contentType == SearchContentType.Podcasts,
        trailingIcon = if (contentType == SearchContentType.Podcasts) TwineIcons.Check else null,
        onClick = {
          onContentTypeChanged(SearchContentType.Podcasts)
          expanded = false
        },
      )
      DropdownMenuItem(
        text = stringResource(Res.string.searchFilterTypeVideos),
        selected = contentType == SearchContentType.Videos,
        trailingIcon = if (contentType == SearchContentType.Videos) TwineIcons.Check else null,
        onClick = {
          onContentTypeChanged(SearchContentType.Videos)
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

@Composable
internal fun SearchFiltersSheet(
  selectedSource: Source?,
  filters: SearchFilters,
  hasActiveFilters: Boolean,
  onDismiss: () -> Unit,
  onResetAll: () -> Unit,
  onOpenSourcePicker: () -> Unit,
  onClearSource: () -> Unit,
  onReadStatusChanged: (SearchReadStatus) -> Unit,
  onOnlyBookmarkedChanged: (Boolean) -> Unit,
  onContentTypeChanged: (SearchContentType) -> Unit,
  onDateRangeChanged: (SearchDateRange) -> Unit,
  onOpenCustomDateRange: () -> Unit,
  onOpenAuthorPicker: () -> Unit,
  onClearAuthor: () -> Unit,
) {
  val colorScheme = AppTheme.colorScheme

  ModalSheet(
    onDismissRequest = onDismiss,
    containerColor = colorScheme.surfaceContainerLow,
    contentColor = colorScheme.onSurface,
  ) {
    val scrollState = rememberScrollState()
    val scrollbarHoverState = rememberScrollbarHoverState()
    Box(modifier = Modifier.fillMaxWidth().trackScrollbarHover(scrollbarHoverState)) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(top = if (platform is Platform.Desktop) 0.dp else 4.dp, bottom = 32.dp)
            .navigationBarsPadding()
      ) {
        Row(
          modifier =
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).requiredHeightIn(min = 48.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = stringResource(Res.string.searchFiltersTitle),
            style = MaterialTheme.typography.titleLarge,
            color = colorScheme.onSurface,
          )
          if (hasActiveFilters) {
            TextButton(onClick = onResetAll, shape = MaterialTheme.shapes.medium) {
              Text(
                text = stringResource(Res.string.searchFiltersReset),
                style = MaterialTheme.typography.labelLarge,
                color = colorScheme.primary,
              )
            }
          }
        }

        Spacer(Modifier.height(4.dp))

        FilterPickerRow(
          title = stringResource(Res.string.searchFilterSource),
          value =
            when (selectedSource) {
              is Feed -> selectedSource.name
              is FeedGroup -> selectedSource.name
              else -> stringResource(Res.string.searchFilterAllSources)
            },
          isSelected = selectedSource != null,
          onClick = onOpenSourcePicker,
          onClear = if (selectedSource != null) onClearSource else null,
        )

        HorizontalDivider(
          modifier = Modifier.padding(horizontal = 24.dp),
          color = colorScheme.outlineVariant,
        )

        FilterPickerRow(
          title = stringResource(Res.string.searchFilterAuthor),
          value =
            filters.author?.takeIf { it.isNotBlank() }
              ?: stringResource(Res.string.searchFilterAnyAuthor),
          isSelected = !filters.author.isNullOrBlank(),
          onClick = onOpenAuthorPicker,
          onClear = if (!filters.author.isNullOrBlank()) onClearAuthor else null,
        )

        HorizontalDivider(
          modifier = Modifier.padding(horizontal = 24.dp),
          color = colorScheme.outlineVariant,
        )

        FilterSwitchRow(
          label = stringResource(Res.string.searchFilterBookmarkedOnly),
          checked = filters.onlyBookmarked,
          onCheckedChange = onOnlyBookmarkedChanged,
        )

        HorizontalDivider(
          modifier = Modifier.padding(horizontal = 24.dp),
          color = colorScheme.outlineVariant,
        )

        Spacer(Modifier.height(16.dp))

        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
          FilterSectionLabel(text = stringResource(Res.string.searchFilterStatus))
          Spacer(Modifier.height(12.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            SheetFilterTile(
              label = stringResource(Res.string.postsAll),
              isSelected = filters.readStatus == SearchReadStatus.All,
              onClick = { onReadStatusChanged(SearchReadStatus.All) },
              modifier = Modifier.weight(1f),
            )
            SheetFilterTile(
              label = stringResource(Res.string.postsUnread),
              isSelected = filters.readStatus == SearchReadStatus.Unread,
              onClick = { onReadStatusChanged(SearchReadStatus.Unread) },
              modifier = Modifier.weight(1f),
            )
            SheetFilterTile(
              label = stringResource(Res.string.searchFilterRead),
              isSelected = filters.readStatus == SearchReadStatus.Read,
              onClick = { onReadStatusChanged(SearchReadStatus.Read) },
              modifier = Modifier.weight(1f),
            )
          }

          Spacer(Modifier.height(20.dp))

          FilterSectionLabel(text = stringResource(Res.string.searchFilterType))
          Spacer(Modifier.height(12.dp))
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              SheetFilterTile(
                label = stringResource(Res.string.postsAll),
                isSelected = filters.contentType == SearchContentType.All,
                onClick = { onContentTypeChanged(SearchContentType.All) },
                modifier = Modifier.weight(1f),
              )
              SheetFilterTile(
                label = stringResource(Res.string.searchFilterTypeArticles),
                isSelected = filters.contentType == SearchContentType.Articles,
                onClick = { onContentTypeChanged(SearchContentType.Articles) },
                modifier = Modifier.weight(1f),
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              SheetFilterTile(
                label = stringResource(Res.string.searchFilterTypePodcasts),
                isSelected = filters.contentType == SearchContentType.Podcasts,
                onClick = { onContentTypeChanged(SearchContentType.Podcasts) },
                modifier = Modifier.weight(1f),
              )
              SheetFilterTile(
                label = stringResource(Res.string.searchFilterTypeVideos),
                isSelected = filters.contentType == SearchContentType.Videos,
                onClick = { onContentTypeChanged(SearchContentType.Videos) },
                modifier = Modifier.weight(1f),
              )
            }
          }

          Spacer(Modifier.height(20.dp))

          FilterSectionLabel(text = stringResource(Res.string.searchFilterDate))
          Spacer(Modifier.height(12.dp))
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              SheetFilterTile(
                label = stringResource(Res.string.searchFilterDateAny),
                isSelected = filters.dateRange == SearchDateRange.Any,
                onClick = { onDateRangeChanged(SearchDateRange.Any) },
                modifier = Modifier.weight(1f),
              )
              SheetFilterTile(
                label = stringResource(Res.string.postsToday),
                isSelected = filters.dateRange == SearchDateRange.Today,
                onClick = { onDateRangeChanged(SearchDateRange.Today) },
                modifier = Modifier.weight(1f),
              )
            }
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              SheetFilterTile(
                label = stringResource(Res.string.searchFilterDateLast7Days),
                isSelected = filters.dateRange == SearchDateRange.Last7Days,
                onClick = { onDateRangeChanged(SearchDateRange.Last7Days) },
                modifier = Modifier.weight(1f),
              )
              SheetFilterTile(
                label = stringResource(Res.string.searchFilterDateLast30Days),
                isSelected = filters.dateRange == SearchDateRange.Last30Days,
                onClick = { onDateRangeChanged(SearchDateRange.Last30Days) },
                modifier = Modifier.weight(1f),
              )
            }
            val customRange = filters.dateRange as? SearchDateRange.Custom
            CustomDateRangeTile(
              label =
                if (customRange != null && customRange.isActive) {
                  formatCustomDateRangeLabel(customRange)
                } else {
                  stringResource(Res.string.searchFilterDateCustom)
                },
              isSelected = customRange?.isActive == true,
              onClick = onOpenCustomDateRange,
              onClear =
                if (customRange?.isActive == true) {
                  { onDateRangeChanged(SearchDateRange.Any) }
                } else {
                  null
                },
            )
          }
        }
      }

      VerticalScrollbar(
        scrollState = scrollState,
        hoverState = scrollbarHoverState,
        modifier =
          Modifier.align(Alignment.CenterEnd)
            .fillMaxHeight()
            .padding(top = 4.dp, bottom = 4.dp, end = 4.dp),
      )
    }
  }
}

@Composable
internal fun AuthorPickerSheet(
  authors: ImmutableList<SearchAuthor>,
  selectedAuthor: String?,
  query: String,
  onQueryChanged: (String) -> Unit,
  onAuthorSelected: (String?) -> Unit,
  onDismiss: () -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val selectedNormalized = selectedAuthor?.trim()?.lowercase()
  val keyboardState by keyboardVisibilityAsState()
  val focusManager = LocalFocusManager.current
  val listState = rememberLazyListState()

  LaunchedEffect(keyboardState) {
    if (keyboardState == KeyboardState.Closed) {
      focusManager.clearFocus()
    }
  }

  ModalSheet(
    onDismissRequest = onDismiss,
    containerColor = colorScheme.surfaceContainerLow,
    contentColor = colorScheme.onSurface,
    contentWindowInsets = {
      WindowInsets.systemBars
        .only(WindowInsetsSides.Bottom)
        .union(WindowInsets.ime.only(WindowInsetsSides.Bottom))
    },
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Text(
        modifier =
          Modifier.padding(horizontal = 24.dp)
            .padding(top = if (platform is Platform.Desktop) 0.dp else 4.dp, bottom = 16.dp),
        text = stringResource(Res.string.searchFilterAuthor),
        style = MaterialTheme.typography.titleLarge,
        color = colorScheme.onSurface,
      )

      TextField(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 16.dp),
        value = query,
        onValueChange = onQueryChanged,
        hint = stringResource(Res.string.searchFilterAuthorHint),
        shape = RoundedCornerShape(50),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        trailingIcon =
          if (query.isNotEmpty()) {
            {
              TwineIconButton(
                icon = TwineIcons.Close,
                contentDescription = null,
                onClick = { onQueryChanged("") },
              )
            }
          } else {
            null
          },
      )

      HorizontalDivider(color = colorScheme.outlineVariant)

      if (authors.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = stringResource(Res.string.searchFilterNoAuthors),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
          )
        }
      } else {
        val scrollbarHoverState = rememberScrollbarHoverState()
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .weight(1f, fill = false)
              .trackScrollbarHover(scrollbarHoverState)
        ) {
          LazyColumn(
            modifier =
              Modifier.fillMaxWidth()
                .edgeToEdgeBottomFade(
                  scrollableState = listState,
                  includeNavigationBarInset = false,
                  fadeColor = colorScheme.surfaceContainerLow,
                ),
            state = listState,
            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
          ) {
            if (query.isBlank()) {
              item(key = "any_author", contentType = "AnyAuthorItem") {
                AuthorPickerRow(
                  name = stringResource(Res.string.searchFilterAnyAuthor),
                  postCount = 0L,
                  isSelected = selectedNormalized == null,
                  onClick = { onAuthorSelected(null) },
                )
              }
            }

            items(items = authors, key = { it.normalizedName }, contentType = { "AuthorItem" }) {
              author ->
              val isSelected = selectedNormalized == author.normalizedName
              AuthorPickerRow(
                name = author.name,
                postCount = author.postCount,
                isSelected = isSelected,
                onClick = { onAuthorSelected(if (isSelected) null else author.name) },
              )
            }
          }

          VerticalScrollbar(
            listState = listState,
            hoverState = scrollbarHoverState,
            modifier =
              Modifier.align(Alignment.CenterEnd)
                .fillMaxHeight()
                .padding(top = 4.dp, bottom = 4.dp, end = 4.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun AuthorPickerRow(
  name: String,
  postCount: Long,
  isSelected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyle = LocalTranslucentStyles.current
  val backgroundColor by
    animateColorAsState(
      targetValue = if (isSelected) translucentStyle.default.background else Color.Transparent,
      animationSpec = floatingQuickSpring(),
    )

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 2.dp)
        .clip(MaterialTheme.shapes.large)
        .drawBehind { drawRect(backgroundColor) }
        .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = name,
        style = MaterialTheme.typography.titleSmall,
        color = colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (postCount > 0L) {
        Text(
          text =
            pluralStringResource(
              Res.plurals.statisticsArticlesCount,
              postCount.toInt(),
              postCount.toInt(),
            ),
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    if (isSelected) {
      Icon(
        imageVector = TwineIcons.Check,
        contentDescription = null,
        tint = colorScheme.primary,
        modifier = Modifier.requiredSize(20.dp),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SearchDateRangePickerSheet(
  initialRange: SearchDateRange.Custom?,
  onConfirm: (SearchDateRange.Custom) -> Unit,
  onDismiss: () -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val today = remember { Clock.System.todayIn(TimeZone.currentSystemDefault()) }
  val todayUtcMillis = remember(today) { today.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds() }
  val selectableDates =
    remember(today, todayUtcMillis) {
      object : SelectableDates {
        override fun isSelectableDate(utcTimeMillis: Long): Boolean =
          utcTimeMillis <= todayUtcMillis

        override fun isSelectableYear(year: Int): Boolean = year <= today.year
      }
    }
  val yearRange = remember(today) { DatePickerDefaults.YearRange.first..today.year }
  val initialStartMillis =
    remember(initialRange, todayUtcMillis) {
      initialRange?.startDateIso?.let { iso ->
        runCatching { LocalDate.parse(iso).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds() }
          .getOrNull()
          ?.takeIf { it <= todayUtcMillis }
      }
    }
  val initialEndMillis =
    remember(initialRange, todayUtcMillis) {
      initialRange?.endDateIso?.let { iso ->
        runCatching { LocalDate.parse(iso).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds() }
          .getOrNull()
          ?.takeIf { it <= todayUtcMillis }
      }
    }
  val pickerState =
    rememberDateRangePickerState(
      initialSelectedStartDateMillis = initialStartMillis,
      initialSelectedEndDateMillis = initialEndMillis,
      initialDisplayedMonthMillis = (initialEndMillis ?: initialStartMillis ?: todayUtcMillis),
      yearRange = yearRange,
      selectableDates = selectableDates,
    )
  val selectedStartIso = pickerState.selectedStartDateMillis?.let(::utcMillisToIsoDate)
  val selectedEndIso = pickerState.selectedEndDateMillis?.let(::utcMillisToIsoDate)
  val canConfirm = selectedStartIso != null
  val selectedRangeLabel =
    if (selectedStartIso != null) {
      formatCustomDateRangeLabel(
        SearchDateRange.Custom(startDateIso = selectedStartIso, endDateIso = selectedEndIso)
      )
    } else {
      stringResource(Res.string.searchFilterDateRangePlaceholder)
    }

  ModalSheet(
    onDismissRequest = onDismiss,
    containerColor = colorScheme.surfaceContainerLow,
    contentColor = colorScheme.onSurface,
  ) {
    Column(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.75f)) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = stringResource(Res.string.searchFilterDateCustomTitle),
            style = MaterialTheme.typography.titleLarge,
            color = colorScheme.onSurface,
          )
          Text(
            text = selectedRangeLabel,
            style = MaterialTheme.typography.bodyMedium,
            color = if (canConfirm) colorScheme.primary else colorScheme.onSurfaceVariant,
          )
        }

        TextButton(
          enabled = canConfirm,
          onClick = {
            val endIso = selectedEndIso ?: selectedStartIso
            onConfirm(SearchDateRange.Custom(startDateIso = selectedStartIso, endDateIso = endIso))
          },
        ) {
          Text(
            text = stringResource(Res.string.searchFilterDateApply),
            style = MaterialTheme.typography.labelLarge,
            color =
              if (canConfirm) colorScheme.primary
              else colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
          )
        }
      }

      Spacer(Modifier.height(12.dp))

      HorizontalDivider(color = colorScheme.outlineVariant)

      DateRangePicker(
        state = pickerState,
        modifier = Modifier.fillMaxWidth().weight(1f),
        title = null,
        headline = null,
        showModeToggle = false,
        colors =
          DatePickerDefaults.colors(
            containerColor = colorScheme.surfaceContainerLow,
            titleContentColor = colorScheme.onSurface,
            headlineContentColor = colorScheme.onSurface,
            weekdayContentColor = colorScheme.onSurfaceVariant,
            subheadContentColor = colorScheme.onSurfaceVariant,
            dayContentColor = colorScheme.onSurface,
            disabledDayContentColor = colorScheme.onSurface.copy(alpha = 0.38f),
            selectedDayContainerColor = colorScheme.primary,
            selectedDayContentColor = colorScheme.onPrimary,
            disabledSelectedDayContentColor = colorScheme.onPrimary.copy(alpha = 0.38f),
            dayInSelectionRangeContainerColor = colorScheme.primary.copy(alpha = 0.2f),
            dayInSelectionRangeContentColor = colorScheme.onSurface,
            todayContentColor = colorScheme.primary,
            todayDateBorderColor = colorScheme.primary,
            dividerColor = colorScheme.outlineVariant,
          ),
      )
    }
  }
}

@Composable
private fun FilterSectionLabel(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.titleSmall,
    color = AppTheme.colorScheme.onSurfaceVariant,
  )
}

@Composable
private fun SheetFilterTile(
  label: String,
  isSelected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyle = LocalTranslucentStyles.current
  val backgroundColor by
    animateColorAsState(
      targetValue =
        if (isSelected) colorScheme.inverseSurface else translucentStyle.default.background,
      animationSpec = floatingQuickSpring(),
    )
  val textColor by
    animateColorAsState(
      targetValue = if (isSelected) colorScheme.inverseOnSurface else colorScheme.onSurface,
      animationSpec = floatingQuickSpring(),
    )

  Box(
    modifier =
      modifier
        .requiredHeightIn(min = 44.dp)
        .clip(FilterTileShape)
        .drawBehind { drawRect(backgroundColor) }
        .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = 14.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      color = textColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun CustomDateRangeTile(
  label: String,
  isSelected: Boolean,
  onClick: () -> Unit,
  onClear: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyle = LocalTranslucentStyles.current
  val backgroundColor by
    animateColorAsState(
      targetValue =
        if (isSelected) colorScheme.inverseSurface else translucentStyle.default.background,
      animationSpec = floatingQuickSpring(),
    )
  val textColor by
    animateColorAsState(
      targetValue = if (isSelected) colorScheme.inverseOnSurface else colorScheme.onSurface,
      animationSpec = floatingQuickSpring(),
    )

  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .requiredHeightIn(min = 44.dp)
        .clip(FilterTileShape)
        .drawBehind { drawRect(backgroundColor) }
        .clickable(onClick = onClick)
        .padding(
          start = 14.dp,
          end = if (onClear != null) 6.dp else 14.dp,
          top = 6.dp,
          bottom = 6.dp,
        ),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      color = textColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.padding(horizontal = if (onClear != null) 32.dp else 0.dp),
    )

    if (onClear != null) {
      TwineIconButton(
        icon = TwineIcons.Close,
        contentDescription = null,
        size = IconButtonSize.Small,
        tint = textColor,
        modifier = Modifier.align(Alignment.CenterEnd),
        onClick = onClear,
      )
    }
  }
}

@Composable
private fun FilterSwitchRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .requiredHeightIn(min = 56.dp)
        .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
        .padding(horizontal = 24.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.titleMedium,
      color = colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@Composable
private fun FilterPickerRow(
  title: String,
  value: String,
  isSelected: Boolean,
  onClick: () -> Unit,
  onClear: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .requiredHeightIn(min = 56.dp)
        .clickable(onClick = onClick)
        .padding(
          start = 24.dp,
          end = if (onClear != null) 16.dp else 24.dp,
          top = 12.dp,
          bottom = 12.dp,
        ),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Text(text = title, style = MaterialTheme.typography.titleMedium, color = colorScheme.onSurface)

    Row(
      modifier = Modifier.weight(1f),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
    ) {
      Text(
        text = value,
        style =
          if (isSelected) MaterialTheme.typography.labelLarge
          else MaterialTheme.typography.bodyMedium,
        color = if (isSelected) colorScheme.primary else colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.End,
        modifier = Modifier.weight(1f, fill = false),
      )

      if (onClear != null) {
        TwineIconButton(
          icon = TwineIcons.Close,
          contentDescription = null,
          size = IconButtonSize.Small,
          tint = colorScheme.onSurfaceVariant,
          onClick = onClear,
        )
      } else {
        Icon(
          imageVector = TwineIcons.ArrowDown,
          contentDescription = null,
          tint = colorScheme.onSurfaceVariant,
          modifier = Modifier.requiredSize(18.dp),
        )
      }
    }
  }
}

private fun contentTypeIcon(contentType: SearchContentType): ImageVector =
  when (contentType) {
    SearchContentType.All -> TwineIcons.All
    SearchContentType.Articles -> TwineIcons.ArticleShortcut
    SearchContentType.Podcasts -> TwineIcons.RSS
    SearchContentType.Videos -> TwineIcons.Play
  }

@Composable
private fun searchDateRangeLabel(dateRange: SearchDateRange, inactiveFallback: String): String {
  return when (dateRange) {
    SearchDateRange.Any -> inactiveFallback
    SearchDateRange.Today -> stringResource(Res.string.postsToday)
    SearchDateRange.Last7Days -> stringResource(Res.string.searchFilterDateLast7Days)
    SearchDateRange.Last30Days -> stringResource(Res.string.searchFilterDateLast30Days)
    is SearchDateRange.Custom ->
      if (dateRange.isActive) formatCustomDateRangeLabel(dateRange) else inactiveFallback
  }
}

internal fun formatCustomDateRangeLabel(range: SearchDateRange.Custom): String {
  val start = range.startDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
  val end = range.endDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
  return when {
    start != null && end != null && start == end -> formatShortDate(start, includeYear = true)
    start != null && end != null -> {
      val includeYear = start.year != end.year
      "${formatShortDate(start, includeYear)} – ${formatShortDate(end, includeYear)}"
    }
    start != null -> "From ${formatShortDate(start, includeYear = true)}"
    end != null -> "Until ${formatShortDate(end, includeYear = true)}"
    else -> ""
  }
}

private fun formatShortDate(date: LocalDate, includeYear: Boolean): String {
  val monthLabel =
    when (date.month) {
      Month.JANUARY -> "Jan"
      Month.FEBRUARY -> "Feb"
      Month.MARCH -> "Mar"
      Month.APRIL -> "Apr"
      Month.MAY -> "May"
      Month.JUNE -> "Jun"
      Month.JULY -> "Jul"
      Month.AUGUST -> "Aug"
      Month.SEPTEMBER -> "Sep"
      Month.OCTOBER -> "Oct"
      Month.NOVEMBER -> "Nov"
      Month.DECEMBER -> "Dec"
    }
  return if (includeYear) "$monthLabel ${date.day}, ${date.year}" else "$monthLabel ${date.day}"
}

private fun utcMillisToIsoDate(epochMillis: Long): String {
  return Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(TimeZone.UTC).date.toString()
}
