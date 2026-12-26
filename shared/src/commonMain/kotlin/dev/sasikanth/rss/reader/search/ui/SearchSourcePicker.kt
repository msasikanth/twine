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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import androidx.paging.filter
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.TextField as TwineTextField
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.feeds.ui.FeedGroupIconGrid
import dev.sasikanth.rss.reader.resources.icons.All
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.Search
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.utils.KeyboardState
import dev.sasikanth.rss.reader.utils.keyboardVisibilityAsState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.feedGroupFeeds
import twine.shared.generated.resources.feedsSearchHint
import twine.shared.generated.resources.searchFilterAllSources
import twine.shared.generated.resources.searchFilterSource
import twine.shared.generated.resources.searchNoResults

@Composable
internal fun SourcePicker(
  sources: Flow<PagingData<Source>>,
  selectedSourceId: String?,
  onSourceSelect: (Source?) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  listState: LazyListState = rememberLazyListState(),
) {
  val colorScheme = AppTheme.colorScheme
  val keyboardState by keyboardVisibilityAsState()
  val focusManager = LocalFocusManager.current

  LaunchedEffect(keyboardState) {
    if (keyboardState == KeyboardState.Closed) {
      focusManager.clearFocus()
    }
  }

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
    val defaultSources = sources.collectAsLazyPagingItems()
    var searchQuery by remember { mutableStateOf("") }
    val isSearching = searchQuery.isNotBlank()
    val searchListState = rememberLazyListState()
    val sourceItems =
      if (isSearching) {
        val filteredSources =
          remember(sources) {
            combine(sources, snapshotFlow { searchQuery }) { pagingData, query ->
              if (query.isBlank()) {
                pagingData
              } else {
                pagingData.filter { source ->
                  val name =
                    when (source) {
                      is Feed -> source.name
                      is FeedGroup -> source.name
                      else -> ""
                    }
                  name.contains(query, ignoreCase = true)
                }
              }
            }
          }
        filteredSources.collectAsLazyPagingItems()
      } else {
        defaultSources
      }
    val activeListState = if (isSearching) searchListState else listState

    Column(modifier = Modifier.fillMaxWidth()) {
      Text(
        modifier =
          Modifier.padding(horizontal = 24.dp)
            .padding(top = if (platform is Platform.Desktop) 0.dp else 4.dp, bottom = 16.dp),
        text = stringResource(Res.string.searchFilterSource),
        style = MaterialTheme.typography.titleLarge,
        color = colorScheme.onSurface,
      )

      TwineTextField(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 16.dp),
        value = searchQuery,
        onValueChange = { searchQuery = it },
        hint = stringResource(Res.string.feedsSearchHint),
        shape = RoundedCornerShape(50),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        trailingIcon =
          if (searchQuery.isNotEmpty()) {
            {
              IconButton(
                icon = TwineIcons.Close,
                contentDescription = null,
                onClick = { searchQuery = "" },
              )
            }
          } else {
            null
          },
      )

      HorizontalDivider(color = colorScheme.outlineVariant)

      if (
        isSearching &&
          sourceItems.itemCount == 0 &&
          sourceItems.loadState.refresh is LoadState.NotLoading
      ) {
        Box(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = stringResource(Res.string.searchNoResults),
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
                  scrollableState = activeListState,
                  includeNavigationBarInset = false,
                  fadeColor = colorScheme.surfaceContainerLow,
                ),
            state = activeListState,
            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
          ) {
            if (!isSearching) {
              item(key = "all_sources", contentType = "AllSourcesItem") {
                AllSourcesPickerItem(
                  selected = selectedSourceId == null,
                  onClick = { onSourceSelect(null) },
                )
              }
            }

            items(
              count = sourceItems.itemCount,
              key = sourceItems.itemKey { it.id },
              contentType = { sourceItems.peek(it)?.sourceType },
            ) { index ->
              val source = sourceItems[index]
              if (source != null) {
                val isSelected = source.id == selectedSourceId
                SourcePickerItem(
                  source = source,
                  selected = isSelected,
                  onClick = { onSourceSelect(if (isSelected) null else source) },
                )
              }
            }
          }

          VerticalScrollbar(
            listState = activeListState,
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
private fun SourceIcon(
  source: Source,
  modifier: Modifier = Modifier,
  cutoutColor: (() -> Color)? = null,
) {
  when (source) {
    is Feed -> {
      FeedIcon(
        icon = source.icon,
        homepageLink = source.homepageLink,
        showFeedFavIcon = source.showFeedFavIcon,
        contentDescription = null,
        modifier = modifier,
        contentScale = ContentScale.Crop,
      )
    }
    is FeedGroup -> {
      FeedGroupIconGrid(
        feedHomepageLinks = source.feedHomepageLinks,
        feedIconLinks = source.feedIconLinks,
        feedShowFavIconSettings = source.feedShowFavIconSettings,
        iconSize = 16.dp,
        modifier = modifier,
        cutoutColor = cutoutColor,
      )
    }
  }
}

@Composable
private fun AllSourcesPickerItem(
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyle = LocalTranslucentStyles.current
  val backgroundColor by
    animateColorAsState(
      targetValue = if (selected) translucentStyle.default.background else Color.Transparent,
      animationSpec = floatingQuickSpring(),
    )

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 2.dp)
        .clip(MaterialTheme.shapes.large)
        .drawBehind { drawRect(backgroundColor) }
        .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Box(modifier = Modifier.requiredSize(36.dp), contentAlignment = Alignment.Center) {
      Icon(
        imageVector = TwineIcons.All,
        contentDescription = null,
        tint = colorScheme.onSurfaceVariant,
        modifier = Modifier.requiredSize(20.dp),
      )
    }

    Text(
      text = stringResource(Res.string.searchFilterAllSources),
      modifier = Modifier.weight(1f),
      style = MaterialTheme.typography.titleSmall,
      color = colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )

    if (selected) {
      Icon(
        imageVector = TwineIcons.Check,
        contentDescription = null,
        tint = colorScheme.primary,
        modifier = Modifier.requiredSize(20.dp),
      )
    }
  }
}

@Composable
private fun SourcePickerItem(
  source: Source,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyle = LocalTranslucentStyles.current
  val backgroundColor by
    animateColorAsState(
      targetValue = if (selected) translucentStyle.default.background else Color.Transparent,
      animationSpec = floatingQuickSpring(),
    )

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 2.dp)
        .clip(MaterialTheme.shapes.large)
        .drawBehind { drawRect(backgroundColor) }
        .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    SourceIcon(
      source = source,
      modifier = Modifier.requiredSize(36.dp),
      cutoutColor = { backgroundColor.compositeOver(colorScheme.surfaceContainerLow) },
    )

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text =
          when (source) {
            is Feed -> source.name
            is FeedGroup -> source.name
            else -> ""
          },
        style = MaterialTheme.typography.titleSmall,
        color = colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      if (source is FeedGroup && source.feedIds.isNotEmpty()) {
        Text(
          text =
            pluralStringResource(
              Res.plurals.feedGroupFeeds,
              source.feedIds.size,
              source.feedIds.size,
            ),
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    if (selected) {
      Icon(
        imageVector = TwineIcons.Check,
        contentDescription = null,
        tint = colorScheme.primary,
        modifier = Modifier.requiredSize(20.dp),
      )
    }
  }
}
