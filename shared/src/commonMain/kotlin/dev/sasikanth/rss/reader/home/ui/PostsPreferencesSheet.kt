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

package dev.sasikanth.rss.reader.home.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.Switch
import dev.sasikanth.rss.reader.core.model.local.PostsSortOrder
import dev.sasikanth.rss.reader.core.model.local.PostsType
import dev.sasikanth.rss.reader.resources.icons.All
import dev.sasikanth.rss.reader.resources.icons.CalendarClock
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.RadioUnselected
import dev.sasikanth.rss.reader.resources.icons.Timer
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.utils.SuppressShortcuts
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.filter
import twine.shared.generated.resources.postsAll
import twine.shared.generated.resources.postsBalanceFeeds
import twine.shared.generated.resources.postsBalanceFeedsDescription
import twine.shared.generated.resources.postsGroupByWebsite
import twine.shared.generated.resources.postsGroupByWebsiteDescription
import twine.shared.generated.resources.postsLast24Hours
import twine.shared.generated.resources.postsSortBy
import twine.shared.generated.resources.postsSortByPostAdded
import twine.shared.generated.resources.postsSortByPostDate
import twine.shared.generated.resources.postsSortLatest
import twine.shared.generated.resources.postsSortOldest
import twine.shared.generated.resources.postsToday
import twine.shared.generated.resources.postsUnread

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PostsPreferencesSheet(
  postsType: PostsType,
  postsSortOrder: PostsSortOrder,
  balanceFeedsByWebsite: Boolean,
  onApply: (PostsType, PostsSortOrder) -> Unit,
  onBalanceFeedsByWebsiteChange: (Boolean) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  ModalSheet(
    modifier = modifier,
    onDismissRequest = onDismiss,
    containerColor = AppTheme.colorScheme.surfaceContainerLow,
    contentColor = AppTheme.colorScheme.onSurface,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 24.dp)
          .padding(top = if (platform is Platform.Desktop) 0.dp else 8.dp, bottom = 32.dp)
          .navigationBarsPadding()
    ) {
      PostsPreferencesContent(
        postsType = postsType,
        postsSortOrder = postsSortOrder,
        balanceFeedsByWebsite = balanceFeedsByWebsite,
        onApply = onApply,
        onBalanceFeedsByWebsiteChange = onBalanceFeedsByWebsiteChange,
      )
    }
  }
}

@Composable
internal fun PostsPreferencesPopover(
  expanded: Boolean,
  postsType: PostsType,
  postsSortOrder: PostsSortOrder,
  balanceFeedsByWebsite: Boolean,
  onApply: (PostsType, PostsSortOrder) -> Unit,
  onBalanceFeedsByWebsiteChange: (Boolean) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  SuppressShortcuts(enabled = expanded)

  DropdownMenu(
    expanded = expanded,
    onDismissRequest = onDismiss,
    modifier = modifier,
    offset = DpOffset(x = 0.dp, y = 8.dp),
    shape = PopoverShape,
    containerColor = AppTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(width = 1.dp, color = AppTheme.colorScheme.outlineVariant),
  ) {
    Column(modifier = Modifier.width(340.dp).padding(20.dp)) {
      PostsPreferencesContent(
        postsType = postsType,
        postsSortOrder = postsSortOrder,
        balanceFeedsByWebsite = balanceFeedsByWebsite,
        onApply = onApply,
        onBalanceFeedsByWebsiteChange = onBalanceFeedsByWebsiteChange,
      )
    }
  }
}

@Composable
private fun PostsPreferencesContent(
  postsType: PostsType,
  postsSortOrder: PostsSortOrder,
  balanceFeedsByWebsite: Boolean,
  onApply: (PostsType, PostsSortOrder) -> Unit,
  onBalanceFeedsByWebsiteChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  var selectedPostsType by remember(postsType) { mutableStateOf(postsType) }
  var selectedSortBy by
    remember(postsSortOrder) {
      mutableStateOf(
        when (postsSortOrder) {
          PostsSortOrder.Latest,
          PostsSortOrder.Oldest,
          PostsSortOrder.Balanced -> SortBy.Date
          PostsSortOrder.AddedLatest,
          PostsSortOrder.AddedOldest -> SortBy.Added
        }
      )
    }
  var selectedSortDirection by
    remember(postsSortOrder) {
      mutableStateOf(
        when (postsSortOrder) {
          PostsSortOrder.Latest,
          PostsSortOrder.AddedLatest,
          PostsSortOrder.Balanced -> SortDirection.Newest
          PostsSortOrder.Oldest,
          PostsSortOrder.AddedOldest -> SortDirection.Oldest
        }
      )
    }
  var isBalanced by
    remember(postsSortOrder) { mutableStateOf(postsSortOrder == PostsSortOrder.Balanced) }
  val applySort = {
    onApply(
      selectedPostsType,
      if (isBalanced) PostsSortOrder.Balanced
      else getSortedPostsOrder(selectedSortBy, selectedSortDirection),
    )
  }

  Column(modifier = modifier.fillMaxWidth()) {
    Text(
      text = stringResource(Res.string.filter),
      style = MaterialTheme.typography.titleSmall,
      color = AppTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(Modifier.height(12.dp))

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FilterOptionTile(
          label = stringResource(Res.string.postsAll),
          icon = TwineIcons.All,
          isSelected = selectedPostsType == PostsType.ALL,
          onClick = {
            selectedPostsType = PostsType.ALL
            applySort()
          },
          modifier = Modifier.weight(1f),
        )
        FilterOptionTile(
          label = stringResource(Res.string.postsUnread),
          icon = TwineIcons.RadioUnselected,
          isSelected = selectedPostsType == PostsType.UNREAD,
          onClick = {
            selectedPostsType = PostsType.UNREAD
            applySort()
          },
          modifier = Modifier.weight(1f),
        )
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FilterOptionTile(
          label = stringResource(Res.string.postsToday),
          icon = TwineIcons.CalendarClock,
          isSelected = selectedPostsType == PostsType.TODAY,
          onClick = {
            selectedPostsType = PostsType.TODAY
            applySort()
          },
          modifier = Modifier.weight(1f),
        )
        FilterOptionTile(
          label = stringResource(Res.string.postsLast24Hours),
          icon = TwineIcons.Timer,
          isSelected = selectedPostsType == PostsType.LAST_24_HOURS,
          onClick = {
            selectedPostsType = PostsType.LAST_24_HOURS
            applySort()
          },
          modifier = Modifier.weight(1f),
        )
      }
    }

    HorizontalDivider(
      modifier = Modifier.padding(vertical = 20.dp),
      color = AppTheme.colorScheme.outlineVariant,
    )

    Text(
      text = stringResource(Res.string.postsSortBy),
      style = MaterialTheme.typography.titleSmall,
      color = AppTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(Modifier.height(12.dp))

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SortOptionTile(
          label = stringResource(Res.string.postsSortByPostDate),
          isSelected = selectedSortBy == SortBy.Date,
          onClick = {
            selectedSortBy = SortBy.Date
            applySort()
          },
          modifier = Modifier.weight(1f),
        )
        SortOptionTile(
          label = stringResource(Res.string.postsSortByPostAdded),
          isSelected = !isBalanced && selectedSortBy == SortBy.Added,
          onClick = {
            isBalanced = false
            selectedSortBy = SortBy.Added
            applySort()
          },
          modifier = Modifier.weight(1f),
        )
      }

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        SortOptionTile(
          label = stringResource(Res.string.postsSortLatest),
          isSelected = selectedSortDirection == SortDirection.Newest,
          onClick = {
            selectedSortDirection = SortDirection.Newest
            applySort()
          },
          modifier = Modifier.weight(1f),
        )
        SortOptionTile(
          label = stringResource(Res.string.postsSortOldest),
          isSelected = !isBalanced && selectedSortDirection == SortDirection.Oldest,
          onClick = {
            isBalanced = false
            selectedSortDirection = SortDirection.Oldest
            applySort()
          },
          modifier = Modifier.weight(1f),
        )
      }
    }

    HorizontalDivider(
      modifier = Modifier.padding(vertical = 16.dp),
      color = AppTheme.colorScheme.outlineVariant,
    )

    PreferenceSwitch(
      title = stringResource(Res.string.postsBalanceFeeds),
      subtitle = stringResource(Res.string.postsBalanceFeedsDescription),
      checked = isBalanced,
      onCheckedChange = { checked ->
        isBalanced = checked
        if (checked) {
          selectedSortBy = SortBy.Date
          selectedSortDirection = SortDirection.Newest
        }
        applySort()
      },
    )

    if (isBalanced) {
      Spacer(Modifier.height(16.dp))

      PreferenceSwitch(
        title = stringResource(Res.string.postsGroupByWebsite),
        subtitle = stringResource(Res.string.postsGroupByWebsiteDescription),
        checked = balanceFeedsByWebsite,
        onCheckedChange = onBalanceFeedsByWebsiteChange,
      )
    }
  }
}

@Composable
private fun PreferenceSwitch(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  val interactionSource = remember { MutableInteractionSource() }

  Row(
    modifier =
      Modifier.fillMaxWidth().clickable(indication = null, interactionSource = interactionSource) {
        onCheckedChange(!checked)
      },
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyLarge,
        color = AppTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = AppTheme.colorScheme.onSurfaceVariant,
      )
    }

    Spacer(Modifier.width(16.dp))

    Switch(
      checked = checked,
      interactionSource = interactionSource,
      onCheckedChange = onCheckedChange,
    )
  }
}

@Composable
private fun FilterOptionTile(
  label: String,
  icon: ImageVector,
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
  val iconColor by
    animateColorAsState(
      targetValue = if (isSelected) colorScheme.inverseOnSurface else colorScheme.onSurfaceVariant,
      animationSpec = floatingQuickSpring(),
    )
  val textColor by
    animateColorAsState(
      targetValue = if (isSelected) colorScheme.inverseOnSurface else colorScheme.onSurface,
      animationSpec = floatingQuickSpring(),
    )

  Row(
    modifier =
      modifier
        .requiredHeightIn(min = 52.dp)
        .clip(FilterTileShape)
        .drawBehind { drawRect(backgroundColor) }
        .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = iconColor,
      modifier = Modifier.requiredSize(18.dp),
    )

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
private fun SortOptionTile(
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
        .padding(horizontal = 16.dp, vertical = 10.dp),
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

private fun getSortedPostsOrder(
  selectedSortBy: SortBy,
  selectedSortDirection: SortDirection,
): PostsSortOrder {
  return when (selectedSortBy) {
    SortBy.Date ->
      if (selectedSortDirection == SortDirection.Newest) PostsSortOrder.Latest
      else PostsSortOrder.Oldest

    SortBy.Added ->
      if (selectedSortDirection == SortDirection.Newest) PostsSortOrder.AddedLatest
      else PostsSortOrder.AddedOldest
  }
}

private enum class SortBy {
  Date,
  Added,
}

private enum class SortDirection {
  Newest,
  Oldest,
}

private val FilterTileShape = SmoothRoundedCornerShape(16.dp)
private val PopoverShape = SmoothRoundedCornerShape(24.dp)
