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

package dev.sasikanth.rss.reader.group.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.components.ContextActionItem
import dev.sasikanth.rss.reader.components.ContextActionsBottomBar
import dev.sasikanth.rss.reader.components.DropdownMenuDivider
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.feeds.ui.FeedListItem
import dev.sasikanth.rss.reader.group.GroupEvent
import dev.sasikanth.rss.reader.group.GroupState
import dev.sasikanth.rss.reader.group.GroupViewModel
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.Delete
import dev.sasikanth.rss.reader.resources.icons.NewGroup
import dev.sasikanth.rss.reader.resources.icons.RemoveFeed
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.UnGroup
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.ui.lightEnterVertical
import dev.sasikanth.rss.reader.ui.lightExitVertical
import dev.sasikanth.rss.reader.utils.removeLineBreaks
import dev.sasikanth.rss.reader.utils.restrictContentWidth
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.actionDelete
import twine.shared.generated.resources.actionMoveTo
import twine.shared.generated.resources.actionUngroup
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.feedOptionRemove
import twine.shared.generated.resources.groupNameHint

@Composable
fun GroupScreen(
  viewModel: GroupViewModel,
  goBack: () -> Unit,
  openGroupSelection: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val feeds = state.feeds.collectAsLazyPagingItems()

  GroupContent(
    state = state,
    feeds = feeds,
    groupName = viewModel.groupName,
    dispatch = viewModel::dispatch,
    goBack = goBack,
    openGroupSelection = openGroupSelection,
    modifier = modifier,
  )
}

@Composable
private fun GroupContent(
  state: GroupState,
  feeds: LazyPagingItems<Feed>,
  groupName: TextFieldValue,
  dispatch: (GroupEvent) -> Unit,
  goBack: () -> Unit,
  openGroupSelection: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val layoutDirection = LocalLayoutDirection.current

  Scaffold(
    modifier = modifier,
    topBar = {
      Box {
        Column {
          CenterAlignedTopAppBar(
            modifier = Modifier.padding(horizontal = 4.dp),
            title = {
              GroupNameTextField(
                value = groupName,
                onValueChanged = { dispatch(GroupEvent.OnGroupNameChanged(it.text)) },
                modifier = Modifier.weight(1f),
              )
            },
            navigationIcon = {
              CircularIconButton(
                modifier = Modifier.padding(start = 12.dp),
                icon = TwineIcons.ArrowBack,
                label = stringResource(Res.string.buttonGoBack),
                onClick = { goBack() },
              )
            },
            actions = { Spacer(Modifier.requiredSize(48.dp)) },
            colors =
              TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
                navigationIconContentColor = AppTheme.colorScheme.onSurface,
                titleContentColor = AppTheme.colorScheme.onSurface,
                actionIconContentColor = AppTheme.colorScheme.onSurface,
              ),
          )
        }

        HorizontalDivider(
          modifier = Modifier.fillMaxWidth().align(Alignment.BottomStart),
          color = AppTheme.colorScheme.surfaceContainerLow,
        )
      }
    },
    bottomBar = {
      AnimatedVisibility(
        visible = state.isInMultiSelectMode || state.showDeleteConfirmation,
        enter = lightEnterVertical(),
        exit = lightExitVertical(),
      ) {
        ContextActionsBottomBar(
          tooltip = null,
          onCancel = { dispatch(GroupEvent.OnCancelSelectionClicked) },
          isMultiSelectMode = state.isInMultiSelectMode,
          showDeleteConfirmation = state.showDeleteConfirmation,
          sourceToDelete = state.singleSourceToDelete,
          onConfirmDelete = { dispatch(GroupEvent.DeleteSelectedSources) },
          onDismissDeleteConfirmation = { dispatch(GroupEvent.DismissDeleteConfirmation) },
        ) {
          ContextActionItem(
            modifier = Modifier.weight(1f),
            icon = TwineIcons.NewGroup,
            label = stringResource(Res.string.actionMoveTo),
            onClick = { openGroupSelection() },
          )

          ContextActionItem(
            modifier = Modifier.weight(1f),
            icon = TwineIcons.Delete,
            label = stringResource(Res.string.actionDelete),
            onClick = { dispatch(GroupEvent.OnDeleteSelectedFeedsClicked) },
          )

          ContextActionItem(
            modifier = Modifier.weight(1f),
            icon = TwineIcons.UnGroup,
            label = stringResource(Res.string.actionUngroup),
            onClick = { dispatch(GroupEvent.OnUngroupClicked) },
          )
        }
      }
    },
    containerColor = Color.Transparent,
  ) { innerPadding ->
    val selectedSourceIds =
      remember(state.selectedSources) { state.selectedSources.mapTo(mutableSetOf()) { it.id } }
    val listState = rememberLazyListState()

    LazyColumn(
      state = listState,
      modifier =
        Modifier.restrictContentWidth()
          .padding(top = innerPadding.calculateTopPadding())
          .edgeToEdgeBottomFade(scrollableState = listState),
      contentPadding =
        PaddingValues(
          start = innerPadding.calculateStartPadding(layoutDirection),
          top = 24.dp,
          end = innerPadding.calculateEndPadding(layoutDirection),
          bottom = innerPadding.calculateBottomPadding() + 200.dp,
        ),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      items(
        count = feeds.itemCount,
        key = feeds.itemKey { it.id },
        contentType = { "FeedListItem" },
      ) { index ->
        val feed = feeds[index]
        if (feed != null) {
          FeedListItem(
            modifier = Modifier.padding(horizontal = 16.dp),
            feed = feed,
            canShowUnreadPostsCount = false,
            isInMultiSelectMode = state.isInMultiSelectMode,
            isFeedSelected = selectedSourceIds.contains(feed.id),
            onFeedClick = { dispatch(GroupEvent.OnFeedClicked(feed)) },
            onFeedSelected = { dispatch(GroupEvent.OnFeedClicked(feed)) },
            dropdownMenuContent = { onDismiss ->
              DropdownMenuItem(
                text = stringResource(Res.string.actionMoveTo),
                leadingIcon = TwineIcons.NewGroup,
                onClick = {
                  dispatch(GroupEvent.OnFeedSelected(feed))
                  openGroupSelection()
                  onDismiss()
                },
              )

              DropdownMenuItem(
                text = stringResource(Res.string.actionUngroup),
                leadingIcon = TwineIcons.UnGroup,
                onClick = {
                  dispatch(GroupEvent.OnFeedSelected(feed))
                  dispatch(GroupEvent.OnUngroupClicked)
                  onDismiss()
                },
              )

              DropdownMenuDivider()

              DropdownMenuItem(
                text = stringResource(Res.string.feedOptionRemove),
                leadingIcon = TwineIcons.RemoveFeed,
                onClick = {
                  dispatch(GroupEvent.OnFeedSelected(feed))
                  dispatch(GroupEvent.OnDeleteSelectedFeedsClicked)
                  onDismiss()
                },
              )
            },
          )
        }
      }
    }
  }
}

@Composable
fun GroupNameTextField(
  value: TextFieldValue,
  onValueChanged: (TextFieldValue) -> Unit,
  modifier: Modifier = Modifier,
) {
  var input by remember(value) { mutableStateOf(value) }

  // Debounce input changes
  LaunchedEffect(input) {
    if (input.text.isBlank()) return@LaunchedEffect
    delay(500.milliseconds)
    onValueChanged(input)
  }

  MaterialTheme(
    colorScheme = MaterialTheme.colorScheme.copy(primary = AppTheme.colorScheme.primary)
  ) {
    OutlinedTextField(
      modifier = modifier.padding(horizontal = 16.dp),
      value = input.copy(selection = TextRange(input.text.length)),
      onValueChange = { input = it.copy(text = it.text.removeLineBreaks()) },
      placeholder = {
        Text(
          text = stringResource(Res.string.groupNameHint),
          color = AppTheme.colorScheme.primary,
          style = MaterialTheme.typography.bodyLarge,
        )
      },
      shape = CircleShape,
      singleLine = true,
      textStyle = MaterialTheme.typography.bodyLarge.copy(textAlign = TextAlign.Center),
      colors =
        OutlinedTextFieldDefaults.colors(
          focusedBorderColor = AppTheme.colorScheme.outline,
          unfocusedBorderColor = AppTheme.colorScheme.outline,
          disabledBorderColor = AppTheme.colorScheme.outline,
          focusedTextColor = AppTheme.colorScheme.onSurface,
          disabledTextColor = Color.Transparent,
        ),
    )
  }
}

@Preview(locale = "en")
@Composable
private fun GroupPreview() {
  AppTheme {
    GroupContent(
      state = GroupState.DEFAULT,
      feeds = GroupState.DEFAULT.feeds.collectAsLazyPagingItems(),
      groupName = TextFieldValue(),
      dispatch = {},
      goBack = {},
      openGroupSelection = {},
    )
  }
}
