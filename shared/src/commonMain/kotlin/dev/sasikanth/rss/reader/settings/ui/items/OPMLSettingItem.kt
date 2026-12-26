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

package dev.sasikanth.rss.reader.settings.ui.items

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.InverseButton
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.data.opml.OpmlFeed
import dev.sasikanth.rss.reader.data.opml.OpmlResult
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.StarShine
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.settingsHeaderOpml
import twine.shared.generated.resources.settingsOpmlCancel
import twine.shared.generated.resources.settingsOpmlExport
import twine.shared.generated.resources.settingsOpmlExporting
import twine.shared.generated.resources.settingsOpmlImport
import twine.shared.generated.resources.settingsOpmlImporting
import twine.shared.generated.resources.settingsOpmlSelectionSubtitle
import twine.shared.generated.resources.settingsOpmlSelectionSubtitleWithTotal
import twine.shared.generated.resources.settingsOpmlSelectionTitle
import twine.shared.generated.resources.settingsOpmlUnlockUnlimited

@Composable
internal fun OPMLSettingItem(
  opmlResult: OpmlResult?,
  onImportClick: () -> Unit,
  onExportClick: () -> Unit,
  onCancelClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.padding(vertical = 16.dp).padding(start = 16.dp, end = 24.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
      text = stringResource(Res.string.settingsHeaderOpml),
      style = MaterialTheme.typography.titleMedium,
      color = AppTheme.colorScheme.onSurface,
    )

    when (opmlResult) {
      is OpmlResult.InProgress.Importing,
      is OpmlResult.InProgress.Exporting -> {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          val string =
            when (opmlResult) {
              is OpmlResult.InProgress.Importing -> {
                stringResource(Res.string.settingsOpmlImporting, opmlResult.progress)
              }

              is OpmlResult.InProgress.Exporting -> {
                stringResource(Res.string.settingsOpmlExporting, opmlResult.progress)
              }
            }

          TranslucentButton(
            text = string,
            onClick = {
              // no-op
            },
          )

          InverseButton(
            text = stringResource(Res.string.settingsOpmlCancel),
            onClick = onCancelClick,
          )
        }
      }

      // TODO: Handle error states
      OpmlResult.Idle,
      OpmlResult.Error.NoContentInOpmlFile,
      is OpmlResult.Error.UnknownFailure -> {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
          TranslucentButton(
            text = stringResource(Res.string.settingsOpmlImport),
            onClick = onImportClick,
          )

          TranslucentButton(
            text = stringResource(Res.string.settingsOpmlExport),
            onClick = onExportClick,
          )
        }
      }

      null -> {
        Box(Modifier.requiredHeight(40.dp))
      }
    }
  }
}

@Composable
internal fun OpmlFeedSelectionSheet(
  feeds: List<OpmlFeed>,
  selectionLimit: Int,
  onFeedsSelect: (List<OpmlFeed>) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  onUpgradeClick: (() -> Unit)? = null,
) {
  val colorScheme = AppTheme.colorScheme
  val listState = rememberLazyListState()

  ModalSheet(
    onDismissRequest = onDismiss,
    modifier = modifier,
    containerColor = colorScheme.surfaceContainerLow,
    contentColor = colorScheme.onSurface,
  ) {
    var selectedFeeds by remember { mutableStateOf(emptySet<OpmlFeed>()) }
    val hasMoreThanLimit = feeds.size > selectionLimit

    Column(modifier = Modifier.fillMaxWidth()) {
      Text(
        modifier =
          Modifier.padding(horizontal = 24.dp)
            .padding(top = if (platform is Platform.Desktop) 0.dp else 4.dp),
        text = stringResource(Res.string.settingsOpmlSelectionTitle),
        color = colorScheme.onSurface,
        style = MaterialTheme.typography.titleLarge,
      )

      Spacer(Modifier.height(4.dp))

      Text(
        modifier =
          Modifier.padding(horizontal = 24.dp)
            .padding(bottom = if (onUpgradeClick != null && hasMoreThanLimit) 4.dp else 16.dp),
        text =
          if (hasMoreThanLimit) {
            stringResource(
              Res.string.settingsOpmlSelectionSubtitleWithTotal,
              selectionLimit,
              feeds.size,
            )
          } else {
            stringResource(Res.string.settingsOpmlSelectionSubtitle, selectionLimit)
          },
        style = MaterialTheme.typography.bodyMedium,
        color = colorScheme.onSurfaceVariant,
      )

      if (onUpgradeClick != null && hasMoreThanLimit) {
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clickable(onClick = onUpgradeClick)
              .padding(horizontal = 24.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            modifier = Modifier.size(16.dp),
            imageVector = TwineIcons.StarShine,
            contentDescription = null,
            tint = colorScheme.primary,
          )

          Spacer(Modifier.width(8.dp))

          Text(
            text = stringResource(Res.string.settingsOpmlUnlockUnlimited),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.primary,
          )
        }
      }

      HorizontalDivider(color = colorScheme.outlineVariant)

      val scrollbarHoverState = rememberScrollbarHoverState()
      Box(
        modifier =
          Modifier.fillMaxWidth().weight(1f, fill = false).trackScrollbarHover(scrollbarHoverState)
      ) {
        LazyColumn(
          state = listState,
          modifier =
            Modifier.fillMaxWidth()
              .edgeToEdgeBottomFade(
                scrollableState = listState,
                includeNavigationBarInset = false,
                fadeColor = colorScheme.surfaceContainerLow,
              ),
          contentPadding = PaddingValues(vertical = 8.dp),
        ) {
          items(items = feeds, contentType = { "OpmlFeedItem" }) { feed ->
            OpmlFeedItem(
              feed = feed,
              isSelectedProvider = { selectedFeeds.contains(feed) },
              canSelectMoreProvider = { selectedFeeds.size < selectionLimit },
              onClick = {
                val selection = selectedFeeds
                selectedFeeds =
                  when {
                    selection.contains(feed) -> selection - feed
                    selection.size < selectionLimit -> selection + feed
                    else -> selection
                  }
              },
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

      HorizontalDivider(color = colorScheme.outlineVariant)

      Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)) {
        TranslucentButton(
          modifier = Modifier.weight(1f),
          text = stringResource(Res.string.buttonCancel),
          onClick = onDismiss,
        )

        Spacer(Modifier.requiredWidth(16.dp))

        InverseButton(
          modifier = Modifier.weight(1f),
          text = stringResource(Res.string.settingsOpmlImport),
          enabled = selectedFeeds.isNotEmpty(),
          onClick = { onFeedsSelect(selectedFeeds.toList()) },
        )
      }
    }
  }
}

@Composable
private fun OpmlFeedItem(
  feed: OpmlFeed,
  isSelectedProvider: () -> Boolean,
  canSelectMoreProvider: () -> Boolean,
  onClick: () -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyle = LocalTranslucentStyles.current
  val isSelected = isSelectedProvider()
  val enabled = isSelected || canSelectMoreProvider()
  val backgroundColor by
    animateColorAsState(
      targetValue = if (isSelected) translucentStyle.default.background else Color.Transparent,
      animationSpec = floatingQuickSpring(),
    )
  val title = feed.title?.takeIf { it.isNotBlank() }

  Row(
    modifier =
      Modifier.fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 2.dp)
        .clip(MaterialTheme.shapes.large)
        .drawBehind { drawRect(backgroundColor) }
        .toggleable(
          value = isSelected,
          enabled = enabled,
          role = Role.Checkbox,
          onValueChange = { onClick() },
        )
        .padding(horizontal = 12.dp, vertical = 10.dp)
        .alpha(if (enabled) 1f else 0.38f),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title ?: feed.link,
        style = MaterialTheme.typography.titleSmall,
        color = colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (title != null) {
        Text(
          text = feed.link,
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
