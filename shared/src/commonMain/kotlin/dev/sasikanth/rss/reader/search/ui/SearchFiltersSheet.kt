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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.IconButton as TwineIconButton
import dev.sasikanth.rss.reader.components.IconButtonSize
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.Switch
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.SearchContentType
import dev.sasikanth.rss.reader.core.model.local.SearchDateRange
import dev.sasikanth.rss.reader.core.model.local.SearchFilters
import dev.sasikanth.rss.reader.core.model.local.SearchReadStatus
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.resources.icons.All
import dev.sasikanth.rss.reader.resources.icons.ArrowDown
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.postsAll
import twine.shared.generated.resources.postsToday
import twine.shared.generated.resources.postsUnread
import twine.shared.generated.resources.searchFilterAllSources
import twine.shared.generated.resources.searchFilterAnyAuthor
import twine.shared.generated.resources.searchFilterAuthor
import twine.shared.generated.resources.searchFilterBookmarkedOnly
import twine.shared.generated.resources.searchFilterDate
import twine.shared.generated.resources.searchFilterDateAny
import twine.shared.generated.resources.searchFilterDateCustom
import twine.shared.generated.resources.searchFilterDateLast30Days
import twine.shared.generated.resources.searchFilterDateLast7Days
import twine.shared.generated.resources.searchFilterRead
import twine.shared.generated.resources.searchFilterSource
import twine.shared.generated.resources.searchFilterStatus
import twine.shared.generated.resources.searchFilterType
import twine.shared.generated.resources.searchFilterTypeArticles
import twine.shared.generated.resources.searchFilterTypePodcasts
import twine.shared.generated.resources.searchFilterTypeVideos
import twine.shared.generated.resources.searchFiltersReset
import twine.shared.generated.resources.searchFiltersTitle

@Composable
internal fun SearchFiltersSheet(
  selectedSource: Source?,
  filters: SearchFilters,
  hasActiveFilters: Boolean,
  onDismiss: () -> Unit,
  onResetAll: () -> Unit,
  onOpenSourcePicker: () -> Unit,
  onClearSource: () -> Unit,
  onReadStatusChange: (SearchReadStatus) -> Unit,
  onOnlyBookmarkedChange: (Boolean) -> Unit,
  onContentTypeChange: (SearchContentType) -> Unit,
  onDateRangeChange: (SearchDateRange) -> Unit,
  onOpenCustomDateRange: () -> Unit,
  onOpenAuthorPicker: () -> Unit,
  onClearAuthor: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme

  ModalSheet(
    onDismissRequest = onDismiss,
    modifier = modifier,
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
          onCheckedChange = onOnlyBookmarkedChange,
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
              onClick = { onReadStatusChange(SearchReadStatus.All) },
              modifier = Modifier.weight(1f),
            )
            SheetFilterTile(
              label = stringResource(Res.string.postsUnread),
              isSelected = filters.readStatus == SearchReadStatus.Unread,
              onClick = { onReadStatusChange(SearchReadStatus.Unread) },
              modifier = Modifier.weight(1f),
            )
            SheetFilterTile(
              label = stringResource(Res.string.searchFilterRead),
              isSelected = filters.readStatus == SearchReadStatus.Read,
              onClick = { onReadStatusChange(SearchReadStatus.Read) },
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
                onClick = { onContentTypeChange(SearchContentType.All) },
                modifier = Modifier.weight(1f),
              )
              SheetFilterTile(
                label = stringResource(Res.string.searchFilterTypeArticles),
                isSelected = filters.contentType == SearchContentType.Articles,
                onClick = { onContentTypeChange(SearchContentType.Articles) },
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
                onClick = { onContentTypeChange(SearchContentType.Podcasts) },
                modifier = Modifier.weight(1f),
              )
              SheetFilterTile(
                label = stringResource(Res.string.searchFilterTypeVideos),
                isSelected = filters.contentType == SearchContentType.Videos,
                onClick = { onContentTypeChange(SearchContentType.Videos) },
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
                onClick = { onDateRangeChange(SearchDateRange.Any) },
                modifier = Modifier.weight(1f),
              )
              SheetFilterTile(
                label = stringResource(Res.string.postsToday),
                isSelected = filters.dateRange == SearchDateRange.Today,
                onClick = { onDateRangeChange(SearchDateRange.Today) },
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
                onClick = { onDateRangeChange(SearchDateRange.Last7Days) },
                modifier = Modifier.weight(1f),
              )
              SheetFilterTile(
                label = stringResource(Res.string.searchFilterDateLast30Days),
                isSelected = filters.dateRange == SearchDateRange.Last30Days,
                onClick = { onDateRangeChange(SearchDateRange.Last30Days) },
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
                  { onDateRangeChange(SearchDateRange.Any) }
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
  modifier: Modifier = Modifier,
  onClear: (() -> Unit)? = null,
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

private val FilterTileShape = SmoothRoundedCornerShape(16.dp)
