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

package dev.sasikanth.rss.reader.feeds.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.DropdownMenuDivider
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.data.repository.FeedsOrderBy
import dev.sasikanth.rss.reader.resources.icons.Add
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.MonitorHeart
import dev.sasikanth.rss.reader.resources.icons.NewGroup
import dev.sasikanth.rss.reader.resources.icons.Tune
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.allFeeds
import twine.shared.generated.resources.buttonAddFeed
import twine.shared.generated.resources.feedHealthTitle
import twine.shared.generated.resources.feedsBottomBarNewGroup
import twine.shared.generated.resources.feedsFilterSectionTitle
import twine.shared.generated.resources.feedsFilterUnreadOnly
import twine.shared.generated.resources.feedsSortAlphabetical
import twine.shared.generated.resources.feedsSortCustom
import twine.shared.generated.resources.feedsSortLatest
import twine.shared.generated.resources.feedsSortOldest
import twine.shared.generated.resources.feedsSortSectionTitle
import twine.shared.generated.resources.sort
import twine.shared.generated.resources.sourcesCount

@Composable
internal fun AllFeedsHeader(
  feedsCount: Int,
  visibleFeedsCount: Int,
  feedsSortOrder: FeedsOrderBy,
  hideFeedsWithoutUnreadPosts: Boolean,
  onFeedsSortChange: (FeedsOrderBy) -> Unit,
  onHideFeedsWithoutUnreadPostsChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  groupsCount: Int = 0,
  issueFeedsCount: Int = 0,
  onFeedHealthClick: (() -> Unit)? = null,
  showAddButton: Boolean = true,
  onAddNewFeedClick: (() -> Unit)? = null,
  onCreateNewGroupClick: (() -> Unit)? = null,
) {
  val colorScheme = AppTheme.colorScheme
  Row(
    modifier = modifier.padding(horizontal = 24.dp).padding(top = 8.dp, bottom = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    var showSortDropdown by remember { mutableStateOf(false) }
    var showAddDropdown by remember { mutableStateOf(false) }
    val allFeedsLabel = stringResource(Res.string.allFeeds)

    Column(
      modifier =
        Modifier.weight(1f).clearAndSetSemantics {
          contentDescription = "${allFeedsLabel}: ${visibleFeedsCount}"
        },
      horizontalAlignment = Alignment.Start,
    ) {
      Text(
        text = allFeedsLabel,
        style = MaterialTheme.typography.titleMedium,
        color = { colorScheme.onSurface },
      )

      Text(
        text = stringResource(Res.string.sourcesCount, visibleFeedsCount),
        style = MaterialTheme.typography.bodySmall,
        color = { colorScheme.onSurfaceVariant },
      )
    }

    AnimatedVisibility(
      visible = feedsCount > 0 || groupsCount > 0 || hideFeedsWithoutUnreadPosts,
      enter = fadeIn(),
      exit = fadeOut(),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.requiredWidth(12.dp))

        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (onFeedHealthClick != null && feedsCount > 0) {
            Box {
              CircularIconButton(
                icon = TwineIcons.MonitorHeart,
                label = stringResource(Res.string.feedHealthTitle),
                onClick = onFeedHealthClick,
              )

              if (issueFeedsCount > 0) {
                Box(
                  modifier =
                    Modifier.align(Alignment.TopEnd)
                      .offset(x = (-7).dp, y = 7.dp)
                      .requiredSize(6.dp)
                      .background(color = colorScheme.error, shape = CircleShape)
                )
              }
            }
          }

          Box {
            CircularIconButton(
              icon = TwineIcons.Tune,
              label = stringResource(Res.string.sort),
              backgroundColor = if (showSortDropdown) colorScheme.inverseSurface else null,
              contentColor = if (showSortDropdown) colorScheme.inverseOnSurface else null,
              onClick = { showSortDropdown = true },
            )

            DropdownMenu(
              modifier = Modifier.widthIn(min = 132.dp),
              expanded = showSortDropdown,
              onDismissRequest = { showSortDropdown = false },
            ) {
              DropdownMenuSectionTitle(text = stringResource(Res.string.feedsSortSectionTitle))

              FeedsOrderBy.entries
                .filter { it != FeedsOrderBy.Pinned }
                .forEach { sortOrder ->
                  val label =
                    when (sortOrder) {
                      FeedsOrderBy.Custom -> stringResource(Res.string.feedsSortCustom)
                      FeedsOrderBy.Latest -> stringResource(Res.string.feedsSortLatest)
                      FeedsOrderBy.Oldest -> stringResource(Res.string.feedsSortOldest)
                      FeedsOrderBy.Alphabetical -> stringResource(Res.string.feedsSortAlphabetical)
                      FeedsOrderBy.Pinned -> {
                        throw IllegalStateException(
                          "Cannot use the following feed sort order here: $feedsSortOrder"
                        )
                      }
                    }

                  DropdownMenuItem(
                    selected = feedsSortOrder == sortOrder,
                    text = label,
                    onClick = {
                      onFeedsSortChange(sortOrder)
                      showSortDropdown = false
                    },
                  )
                }

              DropdownMenuDivider()

              DropdownMenuSectionTitle(text = stringResource(Res.string.feedsFilterSectionTitle))

              DropdownMenuItem(
                selected = hideFeedsWithoutUnreadPosts,
                text = stringResource(Res.string.feedsFilterUnreadOnly),
                trailingIcon = if (hideFeedsWithoutUnreadPosts) TwineIcons.Check else null,
                onClick = {
                  onHideFeedsWithoutUnreadPostsChange(!hideFeedsWithoutUnreadPosts)
                  showSortDropdown = false
                },
              )
            }
          }
        }
      }
    }

    if (showAddButton) {
      Spacer(Modifier.width(12.dp))

      Box {
        CircularIconButton(
          icon = TwineIcons.Add,
          label = stringResource(Res.string.buttonAddFeed),
          backgroundColor = AppTheme.colorScheme.inverseSurface,
          contentColor = AppTheme.colorScheme.inverseOnSurface,
          borderColor = Color.Transparent,
          onClick = {
            if (onCreateNewGroupClick != null) {
              showAddDropdown = true
            } else {
              onAddNewFeedClick?.invoke()
            }
          },
        )

        if (onCreateNewGroupClick != null) {
          DropdownMenu(
            modifier = Modifier.widthIn(min = 148.dp),
            expanded = showAddDropdown,
            onDismissRequest = { showAddDropdown = false },
          ) {
            DropdownMenuItem(
              text = stringResource(Res.string.buttonAddFeed),
              leadingIcon = TwineIcons.Add,
              onClick = {
                showAddDropdown = false
                onAddNewFeedClick?.invoke()
              },
            )

            DropdownMenuItem(
              text = stringResource(Res.string.feedsBottomBarNewGroup),
              leadingIcon = TwineIcons.NewGroup,
              onClick = {
                showAddDropdown = false
                onCreateNewGroupClick()
              },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DropdownMenuSectionTitle(text: String) {
  val colorScheme = AppTheme.colorScheme
  Text(
    modifier = Modifier.padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 4.dp),
    text = text,
    style = MaterialTheme.typography.labelMedium,
    color = { colorScheme.onSurfaceVariant },
  )
}
