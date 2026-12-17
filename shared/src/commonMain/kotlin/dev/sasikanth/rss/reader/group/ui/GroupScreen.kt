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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import dev.sasikanth.rss.reader.components.ContextActionItem
import dev.sasikanth.rss.reader.components.DropdownMenuDivider
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.components.InverseButton
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.feeds.ui.FeedListItem
import dev.sasikanth.rss.reader.group.GroupEvent
import dev.sasikanth.rss.reader.group.GroupState
import dev.sasikanth.rss.reader.group.GroupViewModel
import dev.sasikanth.rss.reader.groupselection.ui.CreateGroupStepContent
import dev.sasikanth.rss.reader.groupselection.ui.GroupSelectionStepContent
import dev.sasikanth.rss.reader.resources.icons.Delete
import dev.sasikanth.rss.reader.resources.icons.NewGroup
import dev.sasikanth.rss.reader.resources.icons.RemoveFeed
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.UnGroup
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.ui.horizontalStepTransform
import dev.sasikanth.rss.reader.ui.lightEnterVertical
import dev.sasikanth.rss.reader.ui.lightExitVertical
import dev.sasikanth.rss.reader.utils.KeyboardState
import dev.sasikanth.rss.reader.utils.keyboardVisibilityAsState
import dev.sasikanth.rss.reader.utils.removeLineBreaks
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.actionDelete
import twine.shared.generated.resources.actionMoveTo
import twine.shared.generated.resources.actionUngroup
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.delete
import twine.shared.generated.resources.feedOptionRemove
import twine.shared.generated.resources.groupNameHint
import twine.shared.generated.resources.removeFeed
import twine.shared.generated.resources.removeFeedDesc
import twine.shared.generated.resources.removeSources
import twine.shared.generated.resources.removeSourcesDesc

private val HORIZONTAL_PADDING = 24.dp

private enum class GroupSheetStep {
  Details,
  GroupSelection,
  CreateGroup,
  ConfirmDelete,
}

@Composable
fun GroupScreen(viewModel: GroupViewModel, dismiss: () -> Unit, modifier: Modifier = Modifier) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val feeds = state.feeds.collectAsLazyPagingItems()
  val groups = state.groups.collectAsLazyPagingItems()

  GroupSheetContent(
    state = state,
    feeds = feeds,
    groups = groups,
    groupName = viewModel.groupName,
    dispatch = viewModel::dispatch,
    dismiss = dismiss,
    modifier = modifier,
  )
}

@Composable
private fun GroupSheetContent(
  state: GroupState,
  feeds: LazyPagingItems<Feed>,
  groups: LazyPagingItems<FeedGroup>,
  groupName: TextFieldValue,
  dispatch: (GroupEvent) -> Unit,
  dismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  AppTheme(useDarkTheme = true) {
    val translucentStyle = LocalTranslucentStyles.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var step by remember { mutableStateOf(GroupSheetStep.Details) }

    ModalSheet(
      modifier = Modifier.then(modifier),
      onDismissRequest = dismiss,
      containerColor = translucentStyle.default.background.compositeOver(Color.Black),
      contentColor = Color.Unspecified,
      contentWindowInsets = {
        WindowInsets.systemBars
          .only(WindowInsetsSides.Bottom)
          .union(WindowInsets.ime.only(WindowInsetsSides.Bottom))
      },
    ) {
      NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = step != GroupSheetStep.Details || state.isInMultiSelectMode,
      ) {
        when (step) {
          GroupSheetStep.CreateGroup -> step = GroupSheetStep.GroupSelection
          GroupSheetStep.GroupSelection -> {
            dispatch(GroupEvent.OnClearMoveGroupSelection)
            step = GroupSheetStep.Details
          }
          GroupSheetStep.ConfirmDelete -> {
            dispatch(GroupEvent.DismissDeleteConfirmation)
            step = GroupSheetStep.Details
          }
          GroupSheetStep.Details -> dispatch(GroupEvent.OnCancelSelectionClicked)
        }
      }

      AnimatedContent(
        targetState = step,
        transitionSpec = {
          horizontalStepTransform(
            forward = targetState.ordinal >= initialState.ordinal,
            isRtl = isRtl,
          )
        },
        label = "GroupSheetStep",
      ) { currentStep ->
        when (currentStep) {
          GroupSheetStep.Details -> {
            GroupDetailsStep(
              state = state,
              feeds = feeds,
              groupName = groupName,
              dispatch = dispatch,
              onOpenGroupSelection = { step = GroupSheetStep.GroupSelection },
              onRequestDelete = { step = GroupSheetStep.ConfirmDelete },
            )
          }
          GroupSheetStep.GroupSelection -> {
            GroupSelectionStepContent(
              groups = groups,
              selectedGroupIds = state.selectedMoveGroupIds,
              onToggleGroup = { group -> dispatch(GroupEvent.OnToggleMoveGroupSelection(group)) },
              onCreateGroupClick = { step = GroupSheetStep.CreateGroup },
              onCancel = {
                dispatch(GroupEvent.OnClearMoveGroupSelection)
                step = GroupSheetStep.Details
              },
              onConfirm = {
                if (state.selectedMoveGroupIds.isNotEmpty()) {
                  dispatch(GroupEvent.OnGroupsSelected(state.selectedMoveGroupIds))
                } else {
                  dispatch(GroupEvent.OnClearMoveGroupSelection)
                }
                step = GroupSheetStep.Details
              },
            )
          }
          GroupSheetStep.CreateGroup -> {
            CreateGroupStepContent(
              onCreateGroup = { name ->
                dispatch(GroupEvent.OnCreateGroup(name))
                step = GroupSheetStep.GroupSelection
              },
              onBack = { step = GroupSheetStep.GroupSelection },
            )
          }
          GroupSheetStep.ConfirmDelete -> {
            GroupConfirmDeleteStep(
              state = state,
              onCancel = {
                dispatch(GroupEvent.DismissDeleteConfirmation)
                step = GroupSheetStep.Details
              },
              onConfirmDelete = {
                dispatch(GroupEvent.DeleteSelectedSources)
                step = GroupSheetStep.Details
              },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun GroupDetailsStep(
  state: GroupState,
  feeds: LazyPagingItems<Feed>,
  groupName: TextFieldValue,
  dispatch: (GroupEvent) -> Unit,
  onOpenGroupSelection: () -> Unit,
  onRequestDelete: () -> Unit,
) {
  val selectedSourceIds =
    remember(state.selectedSources) { state.selectedSources.mapTo(mutableSetOf()) { it.id } }
  val listState = rememberLazyListState()

  Column(modifier = Modifier.fillMaxWidth()) {
    GroupNameTextField(
      value = groupName,
      onValueChanged = { dispatch(GroupEvent.OnGroupNameChanged(it)) },
      modifier = Modifier.fillMaxWidth().padding(horizontal = HORIZONTAL_PADDING),
    )

    Spacer(Modifier.requiredHeight(16.dp))

    LazyColumn(
      state = listState,
      modifier =
        Modifier.fillMaxWidth()
          .weight(1f, fill = false)
          .heightIn(max = 360.dp)
          .edgeToEdgeBottomFade(
            scrollableState = listState,
            fadeColor = LocalTranslucentStyles.current.default.background.compositeOver(Color.Black),
          ),
      contentPadding =
        PaddingValues(top = 12.dp, bottom = if (state.isInMultiSelectMode) 12.dp else 24.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      items(
        count = feeds.itemCount,
        key = feeds.itemKey { it.id },
        contentType = { "FeedListItem" },
      ) { index ->
        val feed = feeds[index]
        if (feed != null) {
          FeedListItem(
            modifier = Modifier.padding(horizontal = 12.dp),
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
                  onOpenGroupSelection()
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
                  onRequestDelete()
                  onDismiss()
                },
              )
            },
          )
        }
      }
    }

    AnimatedVisibility(
      visible = state.isInMultiSelectMode,
      enter = lightEnterVertical(),
      exit = lightExitVertical(),
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(color = AppTheme.colorScheme.outlineVariant)

        Column(
          modifier =
            Modifier.fillMaxWidth()
              .padding(
                start = HORIZONTAL_PADDING,
                top = 8.dp,
                end = HORIZONTAL_PADDING,
                bottom = 24.dp,
              )
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            ContextActionItem(
              modifier = Modifier.weight(1f),
              icon = TwineIcons.NewGroup,
              label = stringResource(Res.string.actionMoveTo),
              onClick = onOpenGroupSelection,
            )

            ContextActionItem(
              modifier = Modifier.weight(1f),
              icon = TwineIcons.Delete,
              label = stringResource(Res.string.actionDelete),
              onClick = {
                dispatch(GroupEvent.OnDeleteSelectedFeedsClicked)
                onRequestDelete()
              },
            )

            ContextActionItem(
              modifier = Modifier.weight(1f),
              icon = TwineIcons.UnGroup,
              label = stringResource(Res.string.actionUngroup),
              onClick = { dispatch(GroupEvent.OnUngroupClicked) },
            )
          }

          Spacer(Modifier.requiredHeight(4.dp))

          InverseButton(
            modifier = Modifier.fillMaxWidth(),
            text = stringResource(Res.string.buttonCancel),
            onClick = { dispatch(GroupEvent.OnCancelSelectionClicked) },
          )
        }
      }
    }
  }
}

@Composable
private fun GroupConfirmDeleteStep(
  state: GroupState,
  onCancel: () -> Unit,
  onConfirmDelete: () -> Unit,
) {
  val target = state.singleSourceToDelete?.takeIf { it.name.isNotBlank() }
  val title =
    if (target != null) {
      stringResource(Res.string.removeFeed)
    } else {
      stringResource(Res.string.removeSources)
    }
  val description =
    if (target != null) {
      stringResource(Res.string.removeFeedDesc, target.name)
    } else {
      stringResource(Res.string.removeSourcesDesc)
    }

  Column(
    modifier =
      Modifier.fillMaxWidth().padding(horizontal = HORIZONTAL_PADDING).padding(bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleLarge,
      color = AppTheme.colorScheme.onSurface,
    )

    Text(
      text = description,
      style = MaterialTheme.typography.bodyMedium,
      color = AppTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(Modifier.requiredHeight(8.dp))

    Row(modifier = Modifier.fillMaxWidth()) {
      InverseButton(
        modifier = Modifier.weight(1f),
        text = stringResource(Res.string.buttonCancel),
        onClick = onCancel,
      )

      Spacer(Modifier.requiredWidth(16.dp))

      TranslucentButton(
        modifier = Modifier.weight(1f),
        text = stringResource(Res.string.delete),
        onClick = onConfirmDelete,
      )
    }
  }
}

@Composable
fun GroupNameTextField(
  value: TextFieldValue,
  onValueChanged: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val translucentStyles = LocalTranslucentStyles.current
  val focusManager = LocalFocusManager.current
  val keyboardState by keyboardVisibilityAsState()
  var input by remember { mutableStateOf(value) }
  var lastSyncedText by remember { mutableStateOf(value.text) }
  val currentOnValueChanged by rememberUpdatedState(onValueChanged)

  LaunchedEffect(value.text) {
    if (value.text != lastSyncedText) {
      lastSyncedText = value.text
      if (value.text != input.text) {
        input = value.copy(selection = TextRange(value.text.length))
      }
    }
  }

  LaunchedEffect(keyboardState) {
    if (keyboardState == KeyboardState.Closed) {
      focusManager.clearFocus()
    }
  }

  LaunchedEffect(input.text) {
    val name = input.text
    if (name.isBlank() || name == lastSyncedText) return@LaunchedEffect
    delay(500.milliseconds)
    lastSyncedText = name
    currentOnValueChanged(name)
  }

  DisposableEffect(Unit) {
    onDispose {
      val name = input.text
      if (name.isNotBlank() && name != lastSyncedText) {
        currentOnValueChanged(name)
      }
    }
  }

  OutlinedTextField(
    modifier = modifier,
    value = input,
    onValueChange = { next -> input = next.copy(text = next.text.removeLineBreaks()) },
    placeholder = {
      Text(
        modifier = Modifier.fillMaxWidth(),
        text = stringResource(Res.string.groupNameHint),
        color = AppTheme.colorScheme.primary.copy(alpha = 0.4f),
        style = MaterialTheme.typography.titleMedium,
        textAlign = TextAlign.Center,
      )
    },
    shape = CircleShape,
    singleLine = true,
    textStyle = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center),
    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
    keyboardActions =
      KeyboardActions(
        onDone = {
          focusManager.clearFocus()
          val name = input.text
          if (name.isNotBlank() && name != lastSyncedText) {
            lastSyncedText = name
            currentOnValueChanged(name)
          }
        }
      ),
    colors =
      OutlinedTextFieldDefaults.colors(
        unfocusedContainerColor = translucentStyles.default.background,
        focusedContainerColor = translucentStyles.default.background,
        disabledContainerColor = translucentStyles.default.background,
        cursorColor = AppTheme.colorScheme.primary,
        selectionColors =
          TextSelectionColors(
            handleColor = AppTheme.colorScheme.primary,
            backgroundColor = AppTheme.colorScheme.primary.copy(0.4f),
          ),
        focusedBorderColor = translucentStyles.default.outline,
        unfocusedBorderColor = translucentStyles.default.outline,
        disabledBorderColor = translucentStyles.default.outline,
        focusedTextColor = AppTheme.colorScheme.onSurface,
        unfocusedTextColor = AppTheme.colorScheme.onSurface,
        disabledTextColor = Color.Transparent,
      ),
  )
}

@Preview(locale = "en")
@Composable
private fun GroupPreview() {
  AppTheme {
    GroupSheetContent(
      state = GroupState.DEFAULT,
      feeds = GroupState.DEFAULT.feeds.collectAsLazyPagingItems(),
      groups = GroupState.DEFAULT.groups.collectAsLazyPagingItems(),
      groupName = TextFieldValue("Tech"),
      dispatch = {},
      dismiss = {},
    )
  }
}
