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

package dev.sasikanth.rss.reader.feed.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.ContextActionItem
import dev.sasikanth.rss.reader.components.Switch
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.resources.icons.CopyLink
import dev.sasikanth.rss.reader.resources.icons.DeleteOutline
import dev.sasikanth.rss.reader.resources.icons.FilterList
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.Website
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.utils.toClipEntry
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.actionDelete
import twine.shared.generated.resources.alwaysFetchSourceArticle
import twine.shared.generated.resources.blockedWords
import twine.shared.generated.resources.contentFiltersActiveCount
import twine.shared.generated.resources.enableNotifications
import twine.shared.generated.resources.feedHealthPauseUpdates
import twine.shared.generated.resources.feedOptionCopyLink
import twine.shared.generated.resources.feedOptionWebsite
import twine.shared.generated.resources.hidePostsFromHome

@Composable
internal fun FeedOptions(feed: Feed, onRequestDelete: () -> Unit, modifier: Modifier = Modifier) {
  val coroutineScope = rememberCoroutineScope()
  val linkHandler = LocalLinkHandler.current
  val clipboard = LocalClipboard.current

  Row(modifier = modifier) {
    ContextActionItem(
      icon = TwineIcons.CopyLink,
      label = stringResource(Res.string.feedOptionCopyLink),
      modifier = Modifier.weight(1f),
      onClick = { coroutineScope.launch { clipboard.setClipEntry(feed.link.toClipEntry()) } },
    )

    ContextActionItem(
      icon = TwineIcons.Website,
      label = stringResource(Res.string.feedOptionWebsite),
      modifier = Modifier.weight(1f),
      onClick = { coroutineScope.launch { linkHandler.openLink(feed.link) } },
    )

    ContextActionItem(
      icon = TwineIcons.DeleteOutline,
      label = stringResource(Res.string.actionDelete),
      modifier = Modifier.weight(1f),
      onClick = onRequestDelete,
    )
  }
}

@Composable
internal fun AlwaysFetchSourceArticleSwitch(
  feed: Feed,
  modifier: Modifier = Modifier,
  onValueChange: (newValue: Boolean, feedId: String) -> Unit,
) {
  FeedOptionSwitch(
    title = stringResource(Res.string.alwaysFetchSourceArticle),
    checked = feed.alwaysFetchSourceArticle,
    modifier = modifier,
    onValueChange = { newValue -> onValueChange(newValue, feed.id) },
  )
}

@Composable
internal fun PauseFeedUpdatesSwitch(
  feed: Feed,
  modifier: Modifier = Modifier,
  onValueChange: (isPaused: Boolean, feedId: String) -> Unit,
) {
  FeedOptionSwitch(
    title = stringResource(Res.string.feedHealthPauseUpdates),
    checked = feed.isPaused,
    modifier = modifier,
    onValueChange = { isPaused -> onValueChange(isPaused, feed.id) },
  )
}

@Composable
internal fun HidePostsFromAllFeedsSwitch(
  feed: Feed,
  modifier: Modifier = Modifier,
  onValueChange: (newValue: Boolean, feedId: String) -> Unit,
) {
  FeedOptionSwitch(
    title = stringResource(Res.string.hidePostsFromHome),
    checked = feed.hideFromAllFeeds,
    modifier = modifier,
    onValueChange = { newValue -> onValueChange(newValue, feed.id) },
  )
}

@Composable
internal fun EnableNotificationsSwitch(
  feed: Feed,
  globalNotificationsEnabled: Boolean,
  modifier: Modifier = Modifier,
  onValueChange: (newValue: Boolean, feedId: String) -> Unit,
) {
  FeedOptionSwitch(
    title = stringResource(Res.string.enableNotifications),
    checked = globalNotificationsEnabled && feed.enableNotifications,
    modifier = modifier,
    onValueChange = { newValue -> onValueChange(newValue, feed.id) },
  )
}

@Composable
internal fun ContentFiltersRow(
  activeCount: Int,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(vertical = 12.dp, horizontal = HORIZONTAL_PADDING),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = stringResource(Res.string.blockedWords),
        color = AppTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.titleMedium,
      )

      if (activeCount > 0) {
        Text(
          text =
            pluralStringResource(Res.plurals.contentFiltersActiveCount, activeCount, activeCount),
          color = AppTheme.colorScheme.onSurfaceVariant,
          style = MaterialTheme.typography.bodySmall,
        )
      }
    }

    Spacer(Modifier.width(16.dp))

    Icon(
      imageVector = TwineIcons.FilterList,
      contentDescription = null,
      tint = AppTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.requiredSize(20.dp),
    )
  }
}

@Composable
internal fun Divider(modifier: Modifier = Modifier, horizontalInsets: Dp = 0.dp) {
  HorizontalDivider(
    modifier = modifier.padding(vertical = 8.dp, horizontal = horizontalInsets),
    color = AppTheme.colorScheme.outlineVariant,
  )
}

@Composable
private fun FeedOptionSwitch(
  title: String,
  checked: Boolean,
  onValueChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  var checkedState by remember(checked) { mutableStateOf(checked) }

  Row(
    modifier =
      modifier
        .clickable {
          checkedState = !checkedState
          onValueChange(checkedState)
        }
        .padding(vertical = 4.dp, horizontal = HORIZONTAL_PADDING),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      modifier = Modifier.weight(1f),
      text = title,
      color = AppTheme.colorScheme.onSurface,
      style = MaterialTheme.typography.titleMedium,
    )

    Spacer(Modifier.width(16.dp))

    Switch(checked = checkedState, onCheckedChange = { newValue -> onValueChange(newValue) })
  }
}
