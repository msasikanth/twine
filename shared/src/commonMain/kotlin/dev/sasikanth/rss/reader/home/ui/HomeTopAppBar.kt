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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.GlassStyle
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
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalAppFontScale
import dev.sasikanth.rss.reader.ui.LocalEdgeFadeSurfaceColor
import dev.sasikanth.rss.reader.ui.LocalLiquidGlassEnabled
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.ui.rememberAdaptiveGlassStyle
import dev.sasikanth.rss.reader.ui.rememberInverseGlassStyle
import dev.sasikanth.rss.reader.utils.LocalAmoledSetting
import dev.sasikanth.rss.reader.utils.LocalRootWindowSizeClass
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
  isDrawerOpen: Boolean = false,
  hazeState: HazeState? = null,
  onMenuClicked: (() -> Unit)? = null,
  onBackClicked: () -> Unit = {},
  onShowPostsSortFilter: () -> Unit,
  onApplyPostsSortFilter: (PostsType, PostsSortOrder) -> Unit,
  onDismissPostsSortFilter: () -> Unit,
  onMarkPostsAsRead: (Source?) -> Unit,
) {
  var hasUnreadPosts by remember(hasUnreadPosts) { mutableStateOf(hasUnreadPosts) }
  var showConfirmDialog by remember { mutableStateOf(false) }

  val colorScheme = AppTheme.colorScheme
  val useLiquidGlass = hazeState != null && LocalLiquidGlassEnabled.current
  val isDarkTheme = AppTheme.isDark
  val isAmoled = LocalAmoledSetting.current
  val edgeFadeSurfaceColor = LocalEdgeFadeSurfaceColor.current
  val adaptiveGlassStyle =
    if (useLiquidGlass) {
      rememberAdaptiveGlassStyle(
        shape = CircleShape,
        isDarkTheme = isDarkTheme,
        isAmoled = isAmoled,
        colorScheme = colorScheme,
        edgeFadeSurfaceColor = edgeFadeSurfaceColor,
      )
    } else {
      null
    }
  val inverseGlassStyle =
    if (useLiquidGlass) {
      rememberInverseGlassStyle(
        shape = CircleShape,
        isDarkTheme = isDarkTheme,
        colorScheme = colorScheme,
        edgeFadeSurfaceColor = edgeFadeSurfaceColor,
      )
    } else {
      null
    }
  TopAppBar(
    expandedHeight =
      TopAppBarDefaults.TopAppBarExpandedHeight * LocalAppFontScale.current.coerceAtLeast(1f),
    modifier = modifier,
    contentPadding = PaddingValues(start = 0.dp, top = 8.dp, end = 12.dp, bottom = 8.dp),
    title = { SourceInfo(source = source) },
    navigationIcon = {
      if (showBackButton || onMenuClicked != null) {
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
          hazeState = hazeState,
          glassStyle = adaptiveGlassStyle,
          glassFallbackColor = colorScheme.surfaceContainerHigh,
          glassShadowAlpha = 0.28f,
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
          PostTypePill(
            postsType = postsType,
            hazeState = hazeState,
            glassStyle = adaptiveGlassStyle,
            glassFallbackColor = colorScheme.surfaceContainerHigh,
            onClick = onShowPostsSortFilter,
          )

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
            fadeIn(FloatingEnterEffectSpec) +
              scaleIn(animationSpec = floatingQuickSpring(), initialScale = 0.88f),
          exit =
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
              hazeState = hazeState,
              glassStyle = inverseGlassStyle,
              glassFallbackColor = colorScheme.inverseSurface,
              glassShadowAlpha = 0.28f,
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
      fadeIn(animationSpec = FloatingEnterEffectSpec)
        .togetherWith(fadeOut(animationSpec = FloatingExitEffectSpec))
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
private fun PostTypePill(
  postsType: PostsType,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  hazeState: HazeState? = null,
  glassStyle: GlassStyle? = null,
  glassFallbackColor: Color = Color.Unspecified,
) {
  TranslucentButton(
    modifier = modifier,
    text = getPostTypeLabel(postsType),
    trailingIcon = TwineIcons.ArrowDown,
    hazeState = hazeState,
    glassStyle = glassStyle,
    glassFallbackColor = glassFallbackColor,
    glassShadowAlpha = 0.28f,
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
