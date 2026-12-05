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

package dev.sasikanth.rss.reader.groupselection.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import dev.sasikanth.rss.reader.app.NavResultKey
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.InverseButton
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.TextField
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.feeds.ui.FeedGroupItem
import dev.sasikanth.rss.reader.groupselection.GroupSelectionEvent
import dev.sasikanth.rss.reader.groupselection.GroupSelectionViewModel
import dev.sasikanth.rss.reader.resources.icons.Add
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.horizontalStepTransform
import dev.sasikanth.rss.reader.utils.removeLineBreaks
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonAdd
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.buttonConfirm
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.createGroup
import twine.shared.generated.resources.groupAddNew
import twine.shared.generated.resources.groupNameHint

val SELECTED_GROUPS_KEY = NavResultKey<Set<String>>("dev.sasikanth.twine.SELECTED_GROUPS")

private enum class GroupSelectionStep {
  SelectGroups,
  CreateGroup,
}

@Composable
fun GroupSelectionSheet(
  viewModel: GroupSelectionViewModel,
  dismiss: () -> Unit,
  onGroupsSelected: (Set<String>) -> Unit,
  modifier: Modifier = Modifier,
) {
  AppTheme(useDarkTheme = true) {
    val translucentStyle = LocalTranslucentStyles.current

    ModalSheet(
      modifier = Modifier.then(modifier),
      onDismissRequest = { dismiss() },
      containerColor = translucentStyle.default.background.compositeOver(Color.Black),
      contentColor = Color.Unspecified,
      contentWindowInsets = {
        WindowInsets.systemBars
          .only(WindowInsetsSides.Bottom)
          .union(WindowInsets.ime.only(WindowInsetsSides.Bottom))
      },
    ) {
      val state by viewModel.state.collectAsStateWithLifecycle()
      val groups = state.groups.collectAsLazyPagingItems()
      val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
      var step by remember { mutableStateOf(GroupSelectionStep.SelectGroups) }

      NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = step == GroupSelectionStep.CreateGroup,
      ) {
        step = GroupSelectionStep.SelectGroups
      }

      AnimatedContent(
        targetState = step,
        transitionSpec = {
          horizontalStepTransform(
            forward = targetState == GroupSelectionStep.CreateGroup,
            isRtl = isRtl,
          )
        },
        label = "GroupSelectionSheetStep",
      ) { currentStep ->
        when (currentStep) {
          GroupSelectionStep.SelectGroups -> {
            GroupSelectionStepContent(
              groups = groups,
              selectedGroupIds = state.selectedGroups,
              onToggleGroup = { group ->
                viewModel.dispatch(GroupSelectionEvent.OnToggleGroupSelection(group))
              },
              onCreateGroupClick = { step = GroupSelectionStep.CreateGroup },
              onCancel = dismiss,
              onConfirm = { onGroupsSelected(state.selectedGroups) },
            )
          }
          GroupSelectionStep.CreateGroup -> {
            CreateGroupStepContent(
              onCreateGroup = { name ->
                viewModel.dispatch(GroupSelectionEvent.OnCreateGroup(name))
                step = GroupSelectionStep.SelectGroups
              },
              onBack = { step = GroupSelectionStep.SelectGroups },
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun GroupSelectionStepContent(
  groups: LazyPagingItems<FeedGroup>,
  selectedGroupIds: Set<String>,
  onToggleGroup: (FeedGroup) -> Unit,
  onCreateGroupClick: () -> Unit,
  onCancel: () -> Unit,
  onConfirm: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    LazyVerticalGrid(
      columns = GridCells.Fixed(2),
      modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
      contentPadding = PaddingValues(horizontal = 24.dp),
      horizontalArrangement = Arrangement.spacedBy(16.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item(key = "CreateGroupButton", contentType = "CreateGroupButton") {
        Box(
          modifier =
            Modifier.clip(MaterialTheme.shapes.large)
              .background(AppTheme.colorScheme.surfaceContainerLow)
              .clickable(onClick = onCreateGroupClick)
              .padding(vertical = 16.dp),
          contentAlignment = Alignment.Center,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = TwineIcons.Add,
              contentDescription = null,
              tint = AppTheme.colorScheme.primary,
            )

            Spacer(Modifier.requiredWidth(8.dp))

            Text(
              text = stringResource(Res.string.groupAddNew),
              style = MaterialTheme.typography.labelLarge,
              color = AppTheme.colorScheme.primary,
            )
          }
        }
      }

      items(
        count = groups.itemCount,
        key = groups.itemKey { it.id },
        contentType = { "FeedGroupItem" },
      ) { index ->
        val group = groups[index]
        if (group != null) {
          FeedGroupItem(
            feedGroup = group,
            canShowUnreadPostsCount = false,
            isInMultiSelectMode = true,
            selected = selectedGroupIds.contains(group.id),
            onFeedGroupSelected = { onToggleGroup(group) },
            onFeedGroupClick = {
              // no-op
            },
          )
        }
      }
    }

    Row(
      modifier =
        Modifier.fillMaxWidth().padding(start = 24.dp, top = 40.dp, end = 24.dp, bottom = 24.dp)
    ) {
      InverseButton(
        modifier = Modifier.weight(1f),
        text = stringResource(Res.string.buttonCancel),
        onClick = onCancel,
      )

      Spacer(Modifier.requiredWidth(16.dp))

      TranslucentButton(
        modifier = Modifier.weight(1f),
        text = stringResource(Res.string.buttonConfirm),
        onClick = onConfirm,
      )
    }
  }
}

@Composable
internal fun CreateGroupStepContent(
  onCreateGroup: (String) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var groupName by remember { mutableStateOf("") }
  val focusRequester = remember { FocusRequester() }

  LaunchedEffect(Unit) { focusRequester.requestFocus() }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      IconButton(
        icon = TwineIcons.ArrowBack,
        contentDescription = stringResource(Res.string.buttonGoBack),
        onClick = onBack,
      )

      Text(
        text = stringResource(Res.string.createGroup),
        style = MaterialTheme.typography.titleLarge,
        color = AppTheme.colorScheme.onSurface,
      )
    }

    TextField(
      modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
      value = groupName,
      onValueChange = { groupName = it.removeLineBreaks() },
      hint = stringResource(Res.string.groupNameHint),
      keyboardOptions =
        KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
      keyboardActions =
        KeyboardActions(
          onDone = {
            if (groupName.isNotBlank()) {
              onCreateGroup(groupName)
            }
          }
        ),
    )

    Spacer(Modifier.height(24.dp))

    Row(modifier = Modifier.fillMaxWidth()) {
      InverseButton(
        modifier = Modifier.weight(1f),
        text = stringResource(Res.string.buttonCancel),
        onClick = onBack,
      )

      Spacer(Modifier.requiredWidth(16.dp))

      TranslucentButton(
        modifier = Modifier.weight(1f),
        text = stringResource(Res.string.buttonAdd),
        enabled = groupName.isNotBlank(),
        onClick = { onCreateGroup(groupName) },
      )
    }
  }
}
