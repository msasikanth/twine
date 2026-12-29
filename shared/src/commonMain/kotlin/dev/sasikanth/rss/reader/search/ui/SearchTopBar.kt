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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.InverseButton
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder.Newest
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder.Oldest
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder.Relevance
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.FilterList
import dev.sasikanth.rss.reader.resources.icons.Menu
import dev.sasikanth.rss.reader.resources.icons.MenuOpen
import dev.sasikanth.rss.reader.resources.icons.Search
import dev.sasikanth.rss.reader.resources.icons.Sort
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.utils.KeyboardState
import dev.sasikanth.rss.reader.utils.keyboardVisibilityAsState
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.moreMenuOptions
import twine.shared.generated.resources.postsSearchHint
import twine.shared.generated.resources.searchFiltersTitle
import twine.shared.generated.resources.searchSortMostRelevant
import twine.shared.generated.resources.searchSortNewest
import twine.shared.generated.resources.searchSortNewestFirst
import twine.shared.generated.resources.searchSortOldest
import twine.shared.generated.resources.searchSortOldestFirst
import twine.shared.generated.resources.searchSortRelevance

@Composable
internal fun SearchBar(
  queryState: TextFieldState,
  sortOrder: SearchSortOrder,
  hasActiveFilters: Boolean,
  activeFilterCount: Int,
  isFiltersSheetOpen: Boolean,
  hasLoadedSavedSearches: Boolean,
  hasSavedSearches: Boolean,
  onBackClick: () -> Unit,
  onClearClick: () -> Unit,
  onSortOrderChange: (SearchSortOrder) -> Unit,
  onFiltersClick: () -> Unit,
  modifier: Modifier = Modifier,
  useMenuIcon: Boolean = false,
  isDrawerOpen: Boolean = false,
) {
  val focusRequester = remember { FocusRequester() }
  val keyboardState by keyboardVisibilityAsState()
  val focusManager = LocalFocusManager.current
  var isSearchBarFocused by remember { mutableStateOf(false) }
  var didCheckInitialAutoFocus by remember { mutableStateOf(false) }
  val colorScheme = AppTheme.colorScheme
  val materialColorScheme = MaterialTheme.colorScheme
  val primaryColor = colorScheme.primary
  val secondaryColor = colorScheme.secondary
  val errorColor = colorScheme.error
  val searchQueryOutputTransformation =
    remember(primaryColor, secondaryColor, errorColor) {
      SearchQueryOutputTransformation(
        operatorStyle = SpanStyle(color = primaryColor, fontWeight = FontWeight.SemiBold),
        notOperatorStyle = SpanStyle(color = errorColor, fontWeight = FontWeight.SemiBold),
        quotedPhraseStyle = SpanStyle(color = secondaryColor, fontWeight = FontWeight.Medium),
      )
    }
  val searchBarColorScheme =
    remember(materialColorScheme, primaryColor) { materialColorScheme.copy(primary = primaryColor) }
  val queryText = queryState.text
  val hasQueryText = queryText.isNotBlank()
  val trailingAction =
    when {
      isSearchBarFocused && hasQueryText -> SearchBarTrailingAction.Clear
      hasQueryText || hasActiveFilters -> SearchBarTrailingAction.SortAndFilter
      else -> SearchBarTrailingAction.FilterOnly
    }

  LaunchedEffect(keyboardState) {
    if (keyboardState == KeyboardState.Closed) {
      focusManager.clearFocus()
    }
  }

  LaunchedEffect(hasLoadedSavedSearches) {
    if (hasLoadedSavedSearches && !didCheckInitialAutoFocus) {
      didCheckInitialAutoFocus = true
      if (!hasSavedSearches) {
        focusRequester.requestFocus()
      }
    }
  }

  MaterialTheme(colorScheme = searchBarColorScheme) {
    Row(
      modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      CircularIconButton(
        icon =
          when {
            !useMenuIcon -> TwineIcons.ArrowBack
            isDrawerOpen -> TwineIcons.MenuOpen
            else -> TwineIcons.Menu
          },
        label =
          stringResource(if (useMenuIcon) Res.string.moreMenuOptions else Res.string.buttonGoBack),
        onClick = onBackClick,
      )

      Spacer(modifier = Modifier.width(8.dp))

      TextField(
        modifier =
          Modifier.weight(1f).focusRequester(focusRequester).onFocusChanged {
            isSearchBarFocused = it.isFocused
          },
        state = queryState,
        outputTransformation = searchQueryOutputTransformation,
        placeholder = {
          Text(
            text = stringResource(Res.string.postsSearchHint),
            color = colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
          )
        },
        shape = SearchFieldShape,
        lineLimits = TextFieldLineLimits.SingleLine,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = { focusManager.clearFocus() },
        textStyle = MaterialTheme.typography.bodyLarge,
        colors =
          TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            focusedTextColor = colorScheme.onSurface,
            unfocusedIndicatorColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            disabledIndicatorColor = Color.Transparent,
            errorIndicatorColor = Color.Transparent,
          ),
      )

      Spacer(modifier = Modifier.width(4.dp))

      AnimatedContent(
        targetState = trailingAction,
        transitionSpec = {
          fadeIn(animationSpec = FloatingEnterEffectSpec) togetherWith
            fadeOut(animationSpec = FloatingExitEffectSpec)
        },
        label = "SearchBarTrailingAction",
      ) { action ->
        when (action) {
          SearchBarTrailingAction.Clear -> {
            ClearSearchQueryButton {
              focusRequester.requestFocus()
              onClearClick()
            }
          }
          SearchBarTrailingAction.SortAndFilter -> {
            SearchSortAndFilterGroup(
              sortOrder = sortOrder,
              hasSearchQuery = hasQueryText,
              activeFilterCount = activeFilterCount,
              isFiltersSheetOpen = isFiltersSheetOpen,
              onSortOrderChange = onSortOrderChange,
              onFiltersClick = onFiltersClick,
            )
          }
          SearchBarTrailingAction.FilterOnly -> {
            val isFilterSelected = isFiltersSheetOpen || activeFilterCount > 0
            Box {
              CircularIconButton(
                icon = TwineIcons.FilterList,
                label = stringResource(Res.string.searchFiltersTitle),
                backgroundColor = if (isFilterSelected) colorScheme.inverseSurface else null,
                contentColor = if (isFilterSelected) colorScheme.inverseOnSurface else null,
                onClick = {
                  focusManager.clearFocus()
                  onFiltersClick()
                },
              )

              if (activeFilterCount > 0) {
                Box(
                  modifier =
                    Modifier.align(Alignment.TopEnd)
                      .offset(x = (-7).dp, y = 7.dp)
                      .requiredSize(6.dp)
                      .background(color = colorScheme.primary, shape = CircleShape)
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SearchSortAndFilterGroup(
  sortOrder: SearchSortOrder,
  hasSearchQuery: Boolean,
  activeFilterCount: Int,
  isFiltersSheetOpen: Boolean,
  onSortOrderChange: (SearchSortOrder) -> Unit,
  onFiltersClick: () -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val focusManager = LocalFocusManager.current
  val displayedSortOrder =
    if (!hasSearchQuery && sortOrder == Relevance) {
      Newest
    } else {
      sortOrder
    }
  var isDropdownExpanded by remember { mutableStateOf(false) }

  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Box {
      val sortLabel =
        when (displayedSortOrder) {
          Relevance -> stringResource(Res.string.searchSortRelevance)
          Newest -> stringResource(Res.string.searchSortNewest)
          Oldest -> stringResource(Res.string.searchSortOldest)
        }
      if (isDropdownExpanded) {
        InverseButton(
          text = sortLabel,
          icon = TwineIcons.Sort,
          onClick = {
            focusManager.clearFocus()
            isDropdownExpanded = true
          },
        )
      } else {
        TranslucentButton(
          text = sortLabel,
          trailingIcon = TwineIcons.Sort,
          onClick = {
            focusManager.clearFocus()
            isDropdownExpanded = true
          },
        )
      }

      SortDropdownMenu(
        isDropdownExpanded = isDropdownExpanded,
        selectedSortOrder = displayedSortOrder,
        showRelevanceOption = hasSearchQuery,
        onDismiss = { isDropdownExpanded = false },
        onSortOrderChange = {
          onSortOrderChange(it)
          isDropdownExpanded = false
        },
      )
    }

    val isFilterSelected = isFiltersSheetOpen || activeFilterCount > 0
    Box {
      CircularIconButton(
        icon = TwineIcons.FilterList,
        label = stringResource(Res.string.searchFiltersTitle),
        backgroundColor = if (isFilterSelected) colorScheme.inverseSurface else null,
        contentColor = if (isFilterSelected) colorScheme.inverseOnSurface else null,
        onClick = {
          focusManager.clearFocus()
          onFiltersClick()
        },
      )

      if (activeFilterCount > 0) {
        Box(
          modifier =
            Modifier.align(Alignment.TopEnd)
              .offset(x = (-7).dp, y = 7.dp)
              .requiredSize(6.dp)
              .background(color = colorScheme.primary, shape = CircleShape)
        )
      }
    }
  }
}

@Composable
private fun SortDropdownMenu(
  isDropdownExpanded: Boolean,
  selectedSortOrder: SearchSortOrder,
  showRelevanceOption: Boolean,
  onDismiss: () -> Unit,
  onSortOrderChange: (SearchSortOrder) -> Unit,
) {
  DropdownMenu(expanded = isDropdownExpanded, onDismissRequest = onDismiss) {
    if (showRelevanceOption) {
      DropdownMenuItem(
        text = stringResource(Res.string.searchSortMostRelevant),
        selected = selectedSortOrder == Relevance,
        trailingIcon = if (selectedSortOrder == Relevance) TwineIcons.Check else null,
        onClick = { onSortOrderChange(Relevance) },
      )
    }

    DropdownMenuItem(
      text = stringResource(Res.string.searchSortNewestFirst),
      selected = selectedSortOrder == Newest,
      trailingIcon = if (selectedSortOrder == Newest) TwineIcons.Check else null,
      onClick = { onSortOrderChange(Newest) },
    )

    DropdownMenuItem(
      text = stringResource(Res.string.searchSortOldestFirst),
      selected = selectedSortOrder == Oldest,
      trailingIcon = if (selectedSortOrder == Oldest) TwineIcons.Check else null,
      onClick = { onSortOrderChange(Oldest) },
    )
  }
}

@Composable
private fun ClearSearchQueryButton(onClearClick: () -> Unit) {
  IconButton(icon = TwineIcons.Close, contentDescription = null, onClick = onClearClick)
}

private enum class SearchBarTrailingAction {
  Clear,
  SortAndFilter,
  FilterOnly,
}

private val SearchFieldShape = SmoothRoundedCornerShape(16.dp)
