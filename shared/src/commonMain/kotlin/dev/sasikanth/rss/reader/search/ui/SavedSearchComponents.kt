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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.InverseButton
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.SubHeader
import dev.sasikanth.rss.reader.components.TextField
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.SavedSearch
import dev.sasikanth.rss.reader.core.model.local.SearchContentType
import dev.sasikanth.rss.reader.core.model.local.SearchDateRange
import dev.sasikanth.rss.reader.core.model.local.SearchFilters
import dev.sasikanth.rss.reader.core.model.local.SearchReadStatus
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.resources.icons.Bookmark
import dev.sasikanth.rss.reader.resources.icons.BookmarkFilled
import dev.sasikanth.rss.reader.resources.icons.DeleteOutline
import dev.sasikanth.rss.reader.resources.icons.Edit
import dev.sasikanth.rss.reader.resources.icons.MoreVert
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.Search
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.utils.onPointerContextMenu
import kotlin.math.roundToInt
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.moreMenuOptions
import twine.shared.generated.resources.postsToday
import twine.shared.generated.resources.postsUnread
import twine.shared.generated.resources.savedSearchDelete
import twine.shared.generated.resources.savedSearchNameHint
import twine.shared.generated.resources.savedSearchRename
import twine.shared.generated.resources.savedSearchRenameTitle
import twine.shared.generated.resources.savedSearchSave
import twine.shared.generated.resources.savedSearchSaveAsNew
import twine.shared.generated.resources.savedSearchSaveTitle
import twine.shared.generated.resources.savedSearchSaved
import twine.shared.generated.resources.savedSearchUpdateExisting
import twine.shared.generated.resources.savedSearchUpdateTitle
import twine.shared.generated.resources.savedSearchesTitle
import twine.shared.generated.resources.searchFilterBookmarkedOnly
import twine.shared.generated.resources.searchFilterDateLast30Days
import twine.shared.generated.resources.searchFilterDateLast7Days
import twine.shared.generated.resources.searchFilterRead
import twine.shared.generated.resources.searchFilterTypeArticles
import twine.shared.generated.resources.searchFilterTypePodcasts
import twine.shared.generated.resources.searchFilterTypeVideos
import twine.shared.generated.resources.searchSortNewest
import twine.shared.generated.resources.searchSortOldest

@Composable
internal fun SavedSearchesList(
  savedSearches: ImmutableList<SavedSearch>,
  contentPadding: PaddingValues,
  onSavedSearchClick: (SavedSearch) -> Unit,
  onRenameClick: (SavedSearch) -> Unit,
  onDeleteClick: (SavedSearch) -> Unit,
  modifier: Modifier = Modifier,
  listState: LazyListState = rememberLazyListState(),
  savedSearchSourceNames: ImmutableMap<String, String> = persistentMapOf(),
) {
  val colorScheme = AppTheme.colorScheme

  LazyColumn(
    modifier = modifier.fillMaxSize(),
    state = listState,
    contentPadding = contentPadding,
  ) {
    item(key = "SavedSearchesHeader", contentType = "SubHeader") {
      SubHeader(
        text = stringResource(Res.string.savedSearchesTitle),
        modifier = Modifier.padding(top = 8.dp),
      )
    }

    items(items = savedSearches, key = { it.id }, contentType = { "SavedSearchRow" }) { savedSearch
      ->
      SavedSearchRow(
        savedSearch = savedSearch,
        sourceName = savedSearch.sourceId?.let { savedSearchSourceNames[it] },
        onClick = { onSavedSearchClick(savedSearch) },
        onRenameClick = { onRenameClick(savedSearch) },
        onDeleteClick = { onDeleteClick(savedSearch) },
      )
      HorizontalDivider(
        modifier = Modifier.padding(horizontal = 24.dp),
        color = colorScheme.outlineVariant.copy(alpha = 0.4f),
      )
    }
  }
}

@Composable
private fun SavedSearchRow(
  savedSearch: SavedSearch,
  sourceName: String?,
  onClick: () -> Unit,
  onRenameClick: () -> Unit,
  onDeleteClick: () -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val summary = buildSavedSearchSummary(savedSearch = savedSearch, sourceName = sourceName)
  var menuExpanded by remember { mutableStateOf(false) }
  var contextMenuOffset by remember { mutableStateOf<Offset?>(null) }

  Box(
    modifier = Modifier.fillMaxWidth().onPointerContextMenu { offset -> contextMenuOffset = offset }
  ) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .clickable(onClick = onClick)
          .padding(start = 24.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Icon(
        imageVector = TwineIcons.Search,
        contentDescription = null,
        tint = colorScheme.onSurfaceVariant,
        modifier = Modifier.requiredSize(20.dp),
      )

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = savedSearch.name,
          style = MaterialTheme.typography.titleSmall,
          color = colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        if (summary.isNotEmpty()) {
          Text(
            text = summary,
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }

      Box {
        IconButton(
          icon = TwineIcons.MoreVert,
          contentDescription = stringResource(Res.string.moreMenuOptions),
          tint = colorScheme.onSurfaceVariant,
          onClick = { menuExpanded = true },
        )

        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
          DropdownMenuItem(
            text = stringResource(Res.string.savedSearchRename),
            leadingIcon = TwineIcons.Edit,
            onClick = {
              menuExpanded = false
              onRenameClick()
            },
          )
          DropdownMenuItem(
            text = stringResource(Res.string.savedSearchDelete),
            leadingIcon = TwineIcons.DeleteOutline,
            onClick = {
              menuExpanded = false
              onDeleteClick()
            },
          )
        }
      }
    }

    contextMenuOffset?.let { offset ->
      Box(
        modifier =
          Modifier.align(Alignment.TopStart).offset {
            IntOffset(offset.x.roundToInt(), offset.y.roundToInt())
          }
      ) {
        DropdownMenu(
          expanded = true,
          onDismissRequest = { contextMenuOffset = null },
          offset = DpOffset.Zero,
        ) {
          DropdownMenuItem(
            text = stringResource(Res.string.savedSearchRename),
            leadingIcon = TwineIcons.Edit,
            onClick = {
              contextMenuOffset = null
              onRenameClick()
            },
          )
          DropdownMenuItem(
            text = stringResource(Res.string.savedSearchDelete),
            leadingIcon = TwineIcons.DeleteOutline,
            onClick = {
              contextMenuOffset = null
              onDeleteClick()
            },
          )
        }
      }
    }
  }
}

@Composable
internal fun SaveSearchActionButton(
  isSaved: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  TextButton(
    onClick = onClick,
    modifier = modifier,
    colors =
      ButtonDefaults.textButtonColors(
        contentColor = if (isSaved) colorScheme.primary else colorScheme.onSurfaceVariant
      ),
  ) {
    Icon(
      imageVector = if (isSaved) TwineIcons.BookmarkFilled else TwineIcons.Bookmark,
      contentDescription = null,
      modifier = Modifier.requiredSize(18.dp),
    )
    Spacer(Modifier.width(6.dp))
    Text(
      text =
        stringResource(if (isSaved) Res.string.savedSearchSaved else Res.string.savedSearchSave),
      style = MaterialTheme.typography.labelLarge,
    )
  }
}

@Composable
internal fun SaveSearchSheet(
  initialName: String,
  existingSavedSearchName: String?,
  isModifyingExisting: Boolean,
  onSaveNew: (String) -> Unit,
  onUpdateExisting: (String) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  isManagingSynced: Boolean = false,
  onRenameExisting: (String) -> Unit = {},
  onDeleteExisting: () -> Unit = {},
) {
  val colorScheme = AppTheme.colorScheme
  var nameField by
    remember(initialName) {
      mutableStateOf(TextFieldValue(text = initialName, selection = TextRange(initialName.length)))
    }
  val trimmedName = nameField.text.trim()

  ModalSheet(
    onDismissRequest = onDismiss,
    modifier = modifier,
    containerColor = colorScheme.surfaceContainerLow,
    contentColor = colorScheme.onSurface,
    contentWindowInsets = {
      WindowInsets.systemBars
        .only(WindowInsetsSides.Bottom)
        .union(WindowInsets.ime.only(WindowInsetsSides.Bottom))
    },
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 24.dp)
          .padding(top = if (platform is Platform.Desktop) 0.dp else 4.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        text =
          stringResource(
            when {
              isModifyingExisting -> Res.string.savedSearchUpdateTitle
              isManagingSynced -> Res.string.savedSearchSaved
              else -> Res.string.savedSearchSaveTitle
            }
          ),
        style = MaterialTheme.typography.titleLarge,
        color = colorScheme.onSurface,
      )

      TextField(
        value = nameField,
        onValueChange = { nameField = it },
        hint = stringResource(Res.string.savedSearchNameHint),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions =
          KeyboardActions(
            onDone = {
              if (trimmedName.isNotEmpty()) {
                when {
                  isModifyingExisting && existingSavedSearchName != null ->
                    onUpdateExisting(trimmedName)
                  isManagingSynced && existingSavedSearchName != null -> {
                    if (trimmedName != existingSavedSearchName) {
                      onRenameExisting(trimmedName)
                    }
                  }
                  else -> onSaveNew(trimmedName)
                }
              }
            }
          ),
      )

      when {
        isModifyingExisting && existingSavedSearchName != null -> {
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            InverseButton(
              text = stringResource(Res.string.savedSearchUpdateExisting, existingSavedSearchName),
              enabled = trimmedName.isNotEmpty(),
              modifier = Modifier.fillMaxWidth(),
              onClick = { onUpdateExisting(trimmedName) },
            )

            TranslucentButton(
              text = stringResource(Res.string.savedSearchSaveAsNew),
              enabled = trimmedName.isNotEmpty(),
              modifier = Modifier.fillMaxWidth(),
              onClick = { onSaveNew(trimmedName) },
            )
          }
        }
        isManagingSynced && existingSavedSearchName != null -> {
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            InverseButton(
              text = stringResource(Res.string.savedSearchRename),
              enabled = trimmedName.isNotEmpty() && trimmedName != existingSavedSearchName,
              modifier = Modifier.fillMaxWidth(),
              onClick = { onRenameExisting(trimmedName) },
            )

            TranslucentButton(
              text = stringResource(Res.string.savedSearchSaveAsNew),
              enabled = trimmedName.isNotEmpty(),
              modifier = Modifier.fillMaxWidth(),
              onClick = { onSaveNew(trimmedName) },
            )

            TextButton(
              onClick = onDeleteExisting,
              modifier = Modifier.fillMaxWidth(),
              colors = ButtonDefaults.textButtonColors(contentColor = colorScheme.error),
            ) {
              Text(
                text = stringResource(Res.string.savedSearchDelete),
                style = MaterialTheme.typography.labelLarge,
              )
            }
          }
        }
        else -> {
          Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TranslucentButton(
              text = stringResource(Res.string.buttonCancel),
              modifier = Modifier.weight(1f),
              onClick = onDismiss,
            )
            Spacer(Modifier.requiredWidth(16.dp))
            InverseButton(
              text = stringResource(Res.string.savedSearchSave),
              enabled = trimmedName.isNotEmpty(),
              modifier = Modifier.weight(1f),
              onClick = { onSaveNew(trimmedName) },
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun RenameSavedSearchSheet(
  savedSearch: SavedSearch,
  onRename: (String) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  var nameField by
    remember(savedSearch.id, savedSearch.name) {
      mutableStateOf(
        TextFieldValue(text = savedSearch.name, selection = TextRange(savedSearch.name.length))
      )
    }
  val trimmedName = nameField.text.trim()

  ModalSheet(
    onDismissRequest = onDismiss,
    modifier = modifier,
    containerColor = colorScheme.surfaceContainerLow,
    contentColor = colorScheme.onSurface,
    contentWindowInsets = {
      WindowInsets.systemBars
        .only(WindowInsetsSides.Bottom)
        .union(WindowInsets.ime.only(WindowInsetsSides.Bottom))
    },
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 24.dp)
          .padding(top = if (platform is Platform.Desktop) 0.dp else 4.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Text(
        text = stringResource(Res.string.savedSearchRenameTitle),
        style = MaterialTheme.typography.titleLarge,
        color = colorScheme.onSurface,
      )

      TextField(
        value = nameField,
        onValueChange = { nameField = it },
        hint = stringResource(Res.string.savedSearchNameHint),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions =
          KeyboardActions(
            onDone = {
              if (trimmedName.isNotEmpty()) {
                onRename(trimmedName)
              }
            }
          ),
      )

      Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        TranslucentButton(
          text = stringResource(Res.string.buttonCancel),
          modifier = Modifier.weight(1f),
          onClick = onDismiss,
        )
        Spacer(Modifier.requiredWidth(16.dp))
        InverseButton(
          text = stringResource(Res.string.savedSearchRename),
          enabled = trimmedName.isNotEmpty(),
          modifier = Modifier.weight(1f),
          onClick = { onRename(trimmedName) },
        )
      }
    }
  }
}

@Composable
internal fun suggestSavedSearchName(
  query: String,
  filters: SearchFilters,
  selectedSource: Source?,
): String {
  val trimmedQuery = query.trim()
  if (trimmedQuery.isNotEmpty()) {
    return trimmedQuery
  }

  val parts = buildList {
    when (selectedSource) {
      is Feed -> add(selectedSource.name)
      is FeedGroup -> add(selectedSource.name)
      null -> Unit
    }
    addAll(filterSummaryParts(filters))
  }
  return parts.joinToString(" · ").ifEmpty { stringResource(Res.string.savedSearchesTitle) }
}

@Composable
private fun buildSavedSearchSummary(savedSearch: SavedSearch, sourceName: String? = null): String {
  val parts = buildList {
    if (!sourceName.isNullOrBlank()) {
      add(sourceName)
    }
    if (savedSearch.query.isNotBlank()) {
      add("“${savedSearch.query}”")
    }
    addAll(filterSummaryParts(savedSearch.filters))
    when (savedSearch.sortOrder) {
      SearchSortOrder.Relevance -> Unit
      SearchSortOrder.Newest ->
        if (savedSearch.query.isNotBlank()) add(stringResource(Res.string.searchSortNewest))
      SearchSortOrder.Oldest -> add(stringResource(Res.string.searchSortOldest))
    }
  }
  return parts.joinToString(" · ")
}

@Composable
private fun filterSummaryParts(filters: SearchFilters): List<String> {
  return buildList {
    when (filters.readStatus) {
      SearchReadStatus.All -> Unit
      SearchReadStatus.Unread -> add(stringResource(Res.string.postsUnread))
      SearchReadStatus.Read -> add(stringResource(Res.string.searchFilterRead))
    }
    if (filters.onlyBookmarked) {
      add(stringResource(Res.string.searchFilterBookmarkedOnly))
    }
    when (filters.contentType) {
      SearchContentType.All -> Unit
      SearchContentType.Articles -> add(stringResource(Res.string.searchFilterTypeArticles))
      SearchContentType.Podcasts -> add(stringResource(Res.string.searchFilterTypePodcasts))
      SearchContentType.Videos -> add(stringResource(Res.string.searchFilterTypeVideos))
    }
    when (val dateRange = filters.dateRange) {
      SearchDateRange.Any -> Unit
      SearchDateRange.Today -> add(stringResource(Res.string.postsToday))
      SearchDateRange.Last7Days -> add(stringResource(Res.string.searchFilterDateLast7Days))
      SearchDateRange.Last30Days -> add(stringResource(Res.string.searchFilterDateLast30Days))
      is SearchDateRange.Custom -> {
        if (dateRange.isActive) {
          add(formatCustomDateRangeLabel(dateRange))
        }
      }
    }
    if (!filters.author.isNullOrBlank()) {
      add(filters.author!!)
    }
  }
}
