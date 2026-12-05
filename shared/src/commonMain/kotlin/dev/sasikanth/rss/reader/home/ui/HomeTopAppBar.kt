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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.PostsSortOrder
import dev.sasikanth.rss.reader.core.model.local.PostsType
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.ArrowDown
import dev.sasikanth.rss.reader.resources.icons.MarkAllAsRead
import dev.sasikanth.rss.reader.resources.icons.Menu
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalAppFontScale
import dev.sasikanth.rss.reader.utils.LocalRootWindowSizeClass
import dev.sasikanth.rss.reader.utils.smoothVerticalFade
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.appBarAllFeeds
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.buttonConfirm
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.markAllAsRead
import twine.shared.generated.resources.markAllAsReadDialogDesc
import twine.shared.generated.resources.markAllAsReadDialogTitle
import twine.shared.generated.resources.moreMenuOptions
import twine.shared.generated.resources.postsAll
import twine.shared.generated.resources.postsLast24Hours
import twine.shared.generated.resources.postsToday
import twine.shared.generated.resources.postsUnread
import twine.shared.generated.resources.screenHome

private const val APP_BAR_OPAQUE_THRESHOLD = 200f

@Composable
internal fun HomeTopAppBar(
  source: Source?,
  postsType: PostsType,
  postsSortOrder: PostsSortOrder,
  showPostsSortFilter: Boolean,
  listState: LazyListState,
  hasUnreadPosts: Boolean,
  confirmMarkAllAsRead: Boolean,
  modifier: Modifier = Modifier,
  showBackButton: Boolean = false,
  onMenuClicked: (() -> Unit)? = null,
  onBackClicked: () -> Unit = {},
  onShowPostsSortFilter: () -> Unit,
  onApplyPostsSortFilter: (PostsType, PostsSortOrder) -> Unit,
  onDismissPostsSortFilter: () -> Unit,
  onMarkPostsAsRead: (Source?) -> Unit,
) {
  val backgroundAlphaProvider =
    remember(listState) {
      {
        if (listState.firstVisibleItemIndex == 0) {
          (listState.firstVisibleItemScrollOffset / APP_BAR_OPAQUE_THRESHOLD).coerceIn(0f, 1f)
        } else {
          1f
        }
      }
    }
  var hasUnreadPosts by remember(hasUnreadPosts) { mutableStateOf(hasUnreadPosts) }
  var showConfirmDialog by remember { mutableStateOf(false) }

  val colorScheme = AppTheme.colorScheme
  val gradientFadeHeight = with(LocalDensity.current) { 72.dp.toPx() }
  TopAppBar(
    expandedHeight =
      TopAppBarDefaults.TopAppBarExpandedHeight * LocalAppFontScale.current.coerceAtLeast(1f),
    modifier =
      modifier.drawWithCache {
        val gradientHeight = size.height + gradientFadeHeight
        val solidFraction = if (gradientHeight > 0f) size.height / gradientHeight else 0f
        val gradientSize = size.copy(height = gradientHeight)
        var lastBackdrop = Color.Unspecified
        var cachedBrush: Brush? = null
        onDrawBehind {
          val alpha = backgroundAlphaProvider()
          if (alpha > 0f) {
            val backdrop = colorScheme.backdrop
            val existingBrush = cachedBrush
            val brush =
              if (backdrop == lastBackdrop && existingBrush != null) {
                existingBrush
              } else {
                smoothVerticalFade(
                    color = backdrop,
                    endY = gradientHeight,
                    solidFraction = solidFraction,
                  )
                  .also {
                    lastBackdrop = backdrop
                    cachedBrush = it
                  }
              }
            drawRect(brush = brush, size = gradientSize, alpha = alpha)
          }
        }
      },
    contentPadding = PaddingValues(start = 0.dp, top = 8.dp, end = 12.dp, bottom = 8.dp),
    title = { SourceInfo(source = source) },
    navigationIcon = {
      if (showBackButton || onMenuClicked != null) {
        val icon = if (showBackButton) TwineIcons.ArrowBack else TwineIcons.Menu
        val label =
          if (showBackButton) {
            stringResource(Res.string.buttonGoBack)
          } else {
            stringResource(Res.string.moreMenuOptions)
          }

        CircularIconButton(
          modifier = Modifier.padding(start = 12.dp),
          icon = icon,
          label = label,
          onClick = {
            if (showBackButton) {
              onBackClicked()
            } else {
              onMenuClicked?.invoke()
            }
          },
        )
      }
    },
    actions = {
      val isExpandedWidth =
        LocalRootWindowSizeClass.current.isWidthAtLeastBreakpoint(
          WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND
        )

      Row(verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(12.dp))

        Box {
          PostTypePill(postsType = postsType, onClick = onShowPostsSortFilter)

          if (isExpandedWidth) {
            PostsPreferencesPopover(
              expanded = showPostsSortFilter,
              postsType = postsType,
              postsSortOrder = postsSortOrder,
              onApply = onApplyPostsSortFilter,
              onDismiss = onDismissPostsSortFilter,
            )
          }
        }

        AnimatedVisibility(
          visible = hasUnreadPosts,
          enter = fadeIn() + scaleIn(),
          exit = fadeOut() + scaleOut(),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(12.dp))

            CircularIconButton(
              icon = TwineIcons.MarkAllAsRead,
              label = stringResource(Res.string.markAllAsRead),
              enabled = hasUnreadPosts,
              backgroundColorProvider = { colorScheme.inverseSurface },
              contentColorProvider = { colorScheme.inverseOnSurface },
              borderColor = Color.Transparent,
              onClick = {
                if (confirmMarkAllAsRead) {
                  showConfirmDialog = true
                } else {
                  hasUnreadPosts = false
                  onMarkPostsAsRead(source)
                }
              },
            )
          }
        }
      }
    },
    colors =
      TopAppBarDefaults.topAppBarColors(
        containerColor = Color.Transparent,
        scrolledContainerColor = Color.Transparent,
      ),
  )

  if (showConfirmDialog) {
    AlertDialog(
      onDismissRequest = { showConfirmDialog = false },
      title = { Text(text = stringResource(Res.string.markAllAsReadDialogTitle)) },
      text = {
        Text(
          text = stringResource(Res.string.markAllAsReadDialogDesc),
          color = AppTheme.colorScheme.onSurfaceVariant,
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            showConfirmDialog = false
            hasUnreadPosts = false
            onMarkPostsAsRead(source)
          },
          colors = ButtonDefaults.textButtonColors(contentColor = AppTheme.colorScheme.primary),
        ) {
          Text(text = stringResource(Res.string.buttonConfirm))
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showConfirmDialog = false },
          colors =
            ButtonDefaults.textButtonColors(contentColor = AppTheme.colorScheme.onSurfaceVariant),
        ) {
          Text(text = stringResource(Res.string.buttonCancel))
        }
      },
      containerColor = AppTheme.colorScheme.surfaceContainerLow,
      titleContentColor = AppTheme.colorScheme.onSurface,
      textContentColor = AppTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun SourceInfo(source: Source?, modifier: Modifier = Modifier) {
  val colorScheme = AppTheme.colorScheme
  AnimatedContent(
    modifier = modifier.fillMaxWidth().padding(start = 12.dp),
    targetState = source,
    contentKey = { it?.id },
    contentAlignment = Alignment.CenterStart,
    transitionSpec = {
      fadeIn(animationSpec = spring(stiffness = Spring.StiffnessMedium))
        .togetherWith(fadeOut(animationSpec = spring(stiffness = Spring.StiffnessMedium)))
        .using(SizeTransform(clip = false))
    },
    label = "SourceInfo",
  ) { targetSource ->
    Column(modifier = Modifier.fillMaxWidth()) {
      val title =
        when (targetSource) {
          is Feed -> targetSource.name
          is FeedGroup -> targetSource.name
          else -> stringResource(Res.string.screenHome)
        }

      Text(
        modifier = Modifier.basicMarquee(),
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = { colorScheme.onSurface },
        maxLines = 1,
      )

      if (targetSource == null) {
        Text(
          modifier = Modifier.basicMarquee(),
          text = stringResource(Res.string.appBarAllFeeds),
          style = MaterialTheme.typography.bodySmall,
          color = { colorScheme.onSurfaceVariant },
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun PostTypePill(postsType: PostsType, onClick: () -> Unit, modifier: Modifier = Modifier) {
  TranslucentButton(
    modifier = modifier,
    text = getPostTypeLabel(postsType),
    trailingIcon = TwineIcons.ArrowDown,
    onClick = onClick,
  )
}

@Composable
private fun getPostTypeLabel(type: PostsType) =
  when (type) {
    PostsType.ALL -> stringResource(Res.string.postsAll)
    PostsType.UNREAD -> stringResource(Res.string.postsUnread)
    PostsType.TODAY -> stringResource(Res.string.postsToday)
    PostsType.LAST_24_HOURS -> stringResource(Res.string.postsLast24Hours)
  }
