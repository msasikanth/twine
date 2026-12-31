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

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.InverseButton
import dev.sasikanth.rss.reader.components.TwinePullToRefreshBox
import dev.sasikanth.rss.reader.resources.icons.Add
import dev.sasikanth.rss.reader.resources.icons.ArrowUp
import dev.sasikanth.rss.reader.resources.icons.Newsstand
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import kotlin.math.abs
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonAddFeed
import twine.shared.generated.resources.noFeeds
import twine.shared.generated.resources.noNewPosts
import twine.shared.generated.resources.swipeLeftGetStarted
import twine.shared.generated.resources.swipeRightGetStarted

@Composable
internal fun PullToRefreshContent(
  pullToRefreshState: PullToRefreshState,
  isRefreshing: Boolean,
  paddingValues: PaddingValues,
  onRefresh: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = platform !is Platform.Desktop,
  isError: Boolean = false,
  errorKey: Any? = null,
  onErrorClick: (() -> Unit)? = null,
  onErrorDismiss: (() -> Unit)? = null,
  content: @Composable BoxScope.() -> Unit,
) {
  TwinePullToRefreshBox(
    modifier = modifier,
    state = pullToRefreshState,
    isRefreshing = isRefreshing,
    isError = isError,
    errorKey = errorKey,
    onErrorClick = onErrorClick,
    onErrorDismiss = onErrorDismiss,
    onRefresh = onRefresh,
    enabled = enabled,
    indicatorTopPadding = (paddingValues.calculateTopPadding() - 10.dp).coerceAtLeast(0.dp),
    content = content,
  )
}

@Composable
internal fun NoFeeds(
  onNoFeedsSwipe: () -> Unit,
  onAddFeedClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val layoutDirection = LocalLayoutDirection.current
  val isRtl = layoutDirection == LayoutDirection.Rtl
  val swipeModifier =
    if (platform is Platform.Desktop) {
      modifier
    } else {
      modifier.pointerInput(Unit) {
        detectDragGestures { change, dragAmount ->
          change.consume()
          if (isRtl) {
            if (dragAmount.x < 0 && abs(dragAmount.x) > abs(dragAmount.y)) {
              onNoFeedsSwipe()
            }
          } else {
            if (dragAmount.x > 0 && dragAmount.x > abs(dragAmount.y)) {
              onNoFeedsSwipe()
            }
          }
        }
      }
    }

  Column(
    modifier = Modifier.padding(horizontal = 16.dp).fillMaxSize().then(swipeModifier),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Text(
      text = stringResource(Res.string.noFeeds),
      style = MaterialTheme.typography.headlineMedium,
      color = AppTheme.colorScheme.onSurface,
      textAlign = TextAlign.Center,
    )

    if (platform is Platform.Desktop) {
      Spacer(Modifier.requiredHeight(16.dp))

      InverseButton(
        text = stringResource(Res.string.buttonAddFeed),
        icon = TwineIcons.Add,
        onClick = onAddFeedClick,
      )
    } else {
      Spacer(Modifier.requiredHeight(8.dp))

      Text(
        text =
          if (isRtl) {
            stringResource(Res.string.swipeLeftGetStarted)
          } else {
            stringResource(Res.string.swipeRightGetStarted)
          },
        style = MaterialTheme.typography.labelLarge,
        color = AppTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )

      Spacer(Modifier.requiredHeight(12.dp))

      Icon(
        imageVector = TwineIcons.ArrowUp,
        contentDescription = null,
        tint = AppTheme.colorScheme.primary,
        modifier = Modifier.graphicsLayer { rotationZ = if (isRtl) -90f else 90f },
      )
    }
  }
}

@Composable
internal fun NoNewPosts(modifier: Modifier = Modifier) {
  Column(
    modifier =
      modifier.padding(horizontal = 16.dp).fillMaxSize().verticalScroll(rememberScrollState()),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      imageVector = TwineIcons.Newsstand,
      contentDescription = null,
      tint = AppTheme.colorScheme.onSurface,
      modifier = Modifier.requiredSize(80.dp),
    )

    Spacer(Modifier.requiredHeight(12.dp))

    Text(
      text = stringResource(Res.string.noNewPosts),
      style = MaterialTheme.typography.headlineMedium,
      color = AppTheme.colorScheme.onSurface,
      textAlign = TextAlign.Center,
    )
  }
}
