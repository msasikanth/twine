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

package dev.sasikanth.rss.reader.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.resources.icons.Add
import dev.sasikanth.rss.reader.resources.icons.BookmarkStacks
import dev.sasikanth.rss.reader.resources.icons.CheckCircle
import dev.sasikanth.rss.reader.resources.icons.DoneAll
import dev.sasikanth.rss.reader.resources.icons.RSS
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.EInkModeState
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.lightEnterVertical

@Composable
internal fun EmptyState(
  icon: ImageVector,
  title: String,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  scrollable: Boolean = false,
  actions: (@Composable ColumnScope.() -> Unit)? = null,
) {
  val isEInkMode = LocalEInkMode.current.enabled
  val iconTint = AppTheme.colorScheme.onSurfaceVariant.copy(alpha = if (isEInkMode) 1f else 0.72f)

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .then(if (scrollable) Modifier.verticalScroll(rememberScrollState()) else Modifier),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Column(
      modifier =
        Modifier.widthIn(max = EmptyStateDefaults.MaxContentWidth)
          .padding(horizontal = 24.dp, vertical = 24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.requiredSize(EmptyStateDefaults.IconSize),
        tint = iconTint,
      )

      Spacer(Modifier.requiredHeight(16.dp))

      Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = AppTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
      )

      if (!subtitle.isNullOrBlank()) {
        Spacer(Modifier.requiredHeight(6.dp))

        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = AppTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
        )
      }

      if (actions != null) {
        Spacer(Modifier.requiredHeight(20.dp))

        Column(
          modifier = Modifier.width(IntrinsicSize.Max),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(10.dp),
          content = actions,
        )
      }
    }
  }
}

@Composable
internal fun AnimatedEmptyState(
  visible: Boolean,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val isEInkMode = LocalEInkMode.current.enabled
  AnimatedVisibility(
    visible = visible,
    enter = if (isEInkMode) EnterTransition.None else lightEnterVertical(),
    exit = if (isEInkMode) ExitTransition.None else fadeOut(animationSpec = FloatingExitEffectSpec),
    modifier = modifier,
  ) {
    content()
  }
}

@Composable
internal fun CompactEmptyState(
  message: String,
  modifier: Modifier = Modifier,
  icon: ImageVector? = null,
  contentPadding: PaddingValues = EmptyStateDefaults.CompactContentPadding,
  action: (@Composable () -> Unit)? = null,
) {
  Column(
    modifier = modifier.fillMaxWidth().padding(contentPadding),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    if (icon != null) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier.requiredSize(24.dp),
        tint = AppTheme.colorScheme.onSurfaceVariant,
      )

      Spacer(Modifier.requiredHeight(10.dp))
    }

    Text(
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      color = AppTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )

    if (action != null) {
      Spacer(Modifier.requiredHeight(14.dp))

      action()
    }
  }
}

internal object EmptyStateDefaults {
  val IconSize = 40.dp
  val MaxContentWidth = 360.dp
  val CompactContentPadding = PaddingValues(horizontal = 24.dp, vertical = 32.dp)
}

@Preview(locale = "en")
@Composable
private fun EmptyStateLightPreview() {
  AppTheme(useDarkTheme = false) {
    Box(modifier = Modifier.fillMaxSize().background(AppTheme.colorScheme.backdrop)) {
      EmptyState(
        icon = TwineIcons.RSS,
        title = "No feeds",
        actions = {
          InverseButton(
            text = "Add feed",
            icon = TwineIcons.Add,
            onClick = {},
            modifier = Modifier.fillMaxWidth(),
          )
          TranslucentButton(text = "Discover", onClick = {}, modifier = Modifier.fillMaxWidth())
        },
      )
    }
  }
}

@Preview(locale = "en")
@Composable
private fun EmptyStateDarkPreview() {
  AppTheme(useDarkTheme = true) {
    Box(modifier = Modifier.fillMaxSize().background(AppTheme.colorScheme.backdrop)) {
      EmptyState(
        icon = TwineIcons.DoneAll,
        title = "All caught up",
        actions = { TranslucentButton(text = "Show all", onClick = {}) },
      )
    }
  }
}

@Preview(locale = "en")
@Composable
private fun EmptyStateEInkPreview() {
  CompositionLocalProvider(LocalEInkMode provides EInkModeState(enabled = true)) {
    AppTheme(useDarkTheme = false) {
      Box(modifier = Modifier.fillMaxSize().background(AppTheme.colorScheme.backdrop)) {
        EmptyState(icon = TwineIcons.BookmarkStacks, title = "No bookmarks")
      }
    }
  }
}

@Preview(locale = "en")
@Composable
private fun CompactEmptyStatePreview() {
  AppTheme(useDarkTheme = false) {
    Box(modifier = Modifier.fillMaxWidth().background(AppTheme.colorScheme.backdrop)) {
      CompactEmptyState(
        icon = TwineIcons.CheckCircle,
        message = "No feeds are having issues",
        action = { TranslucentButton(text = "Show all", onClick = {}) },
      )
    }
  }
}
