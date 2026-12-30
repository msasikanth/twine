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
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
import dev.sasikanth.rss.reader.resources.icons.MenuOpen
import dev.sasikanth.rss.reader.resources.icons.Refresh
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalAppFontScale
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.utils.LocalRootWindowSizeClass
import dev.sasikanth.rss.reader.utils.SuppressShortcuts
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.buttonConfirm
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.eInkRefresh
import twine.shared.generated.resources.markAllAsRead
import twine.shared.generated.resources.markAllAsReadDialogDesc
import twine.shared.generated.resources.markAllAsReadDialogTitle
import twine.shared.generated.resources.moreMenuOptions
import twine.shared.generated.resources.postsAll
import twine.shared.generated.resources.postsLast24Hours
import twine.shared.generated.resources.postsToday
import twine.shared.generated.resources.postsUnread
import twine.shared.generated.resources.screenHome

@Composable
internal fun HomeTopAppBar(
  source: Source?,
  postsType: PostsType,
  postsSortOrder: PostsSortOrder,
  showPostsSortFilter: Boolean,
  listState: LazyListState,
  hasUnreadPosts: Boolean,
  confirmMarkAllAsRead: Boolean,
  onShowPostsSortFilter: () -> Unit,
  onApplyPostsSortFilter: (PostsType, PostsSortOrder) -> Unit,
  onDismissPostsSortFilter: () -> Unit,
  modifier: Modifier = Modifier,
  showBackButton: Boolean = false,
  isDrawerOpen: Boolean = false,
  onMenuClick: (() -> Unit)? = null,
  onBackClick: () -> Unit = {},
  isSyncing: Boolean = false,
  onRefreshClick: (() -> Unit)? = null,
  onMarkPostsAsRead: (Source?) -> Unit,
) {
  var hasUnreadPosts by remember(hasUnreadPosts) { mutableStateOf(hasUnreadPosts) }
  var showConfirmDialog by remember { mutableStateOf(false) }

  val colorScheme = AppTheme.colorScheme
  val isEInkMode = LocalEInkMode.current.enabled
  val hasNavigationIcon = showBackButton || onMenuClick != null
  val containerColor = if (isEInkMode) colorScheme.backdrop else Color.Transparent
  val topBarModifier =
    if (isEInkMode) {
      modifier.drawWithContent {
        drawContent()
        if (listState.canScrollBackward) {
          val strokeWidth = 1.dp.toPx()
          val y = size.height - strokeWidth / 2f
          drawLine(
            color = colorScheme.outlineVariant,
            start = Offset(0f, y),
            end = Offset(size.width, y),
            strokeWidth = strokeWidth,
          )
        }
      }
    } else {
      modifier
    }
  TopAppBar(
    expandedHeight =
      TopAppBarDefaults.TopAppBarExpandedHeight * LocalAppFontScale.current.coerceAtLeast(1f),
    modifier = topBarModifier,
    contentPadding = PaddingValues(start = 0.dp, top = 8.dp, end = 12.dp, bottom = 8.dp),
    title = { SourceInfo(source = source, hasNavigationIcon = hasNavigationIcon) },
    navigationIcon = {
      if (hasNavigationIcon) {
        val icon =
          when {
            showBackButton -> TwineIcons.ArrowBack
            isDrawerOpen -> TwineIcons.MenuOpen
            else -> TwineIcons.Menu
          }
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
              onBackClick()
            } else {
              onMenuClick?.invoke()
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

        if (isEInkMode && onRefreshClick != null) {
          CircularIconButton(
            icon = TwineIcons.Refresh,
            label = stringResource(Res.string.eInkRefresh),
            enabled = !isSyncing,
            onClick = onRefreshClick,
          )
          Spacer(Modifier.width(8.dp))
        }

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
          enter =
            if (isEInkMode) EnterTransition.None
            else
              fadeIn(FloatingEnterEffectSpec) +
                scaleIn(animationSpec = floatingQuickSpring(), initialScale = 0.88f),
          exit =
            if (isEInkMode) ExitTransition.None
            else
              fadeOut(FloatingExitEffectSpec) +
                scaleOut(animationSpec = floatingQuickSpring(), targetScale = 0.88f),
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
        containerColor = containerColor,
        scrolledContainerColor = containerColor,
      ),
  )

  if (showConfirmDialog) {
    SuppressShortcuts()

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
private fun SourceInfo(source: Source?, hasNavigationIcon: Boolean, modifier: Modifier = Modifier) {
  val colorScheme = AppTheme.colorScheme
  val isEInkMode = LocalEInkMode.current.enabled
  AnimatedContent(
    modifier = modifier.fillMaxWidth().padding(start = if (hasNavigationIcon) 12.dp else 8.dp),
    targetState = source,
    contentKey = { it?.id },
    contentAlignment = Alignment.CenterStart,
    transitionSpec = {
      if (isEInkMode) {
        EnterTransition.None togetherWith ExitTransition.None
      } else {
        fadeIn(animationSpec = FloatingEnterEffectSpec)
          .togetherWith(fadeOut(animationSpec = FloatingExitEffectSpec))
          .using(SizeTransform(clip = false))
      }
    },
    label = "SourceInfo",
  ) { targetSource ->
    val title =
      when (targetSource) {
        is Feed -> targetSource.name
        is FeedGroup -> targetSource.name
        else -> stringResource(Res.string.screenHome)
      }

    Text(
      modifier = if (isEInkMode) Modifier else Modifier.basicMarquee(),
      text = title,
      style = MaterialTheme.typography.titleMedium,
      color = { colorScheme.onSurface },
      maxLines = 1,
    )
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
