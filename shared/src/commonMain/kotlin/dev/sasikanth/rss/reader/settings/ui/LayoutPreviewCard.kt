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

package dev.sasikanth.rss.reader.settings.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.components.SelectablePillChip
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.data.repository.HomeViewMode
import dev.sasikanth.rss.reader.home.ui.CompactPostListItem
import dev.sasikanth.rss.reader.home.ui.ExpandedPostListItem
import dev.sasikanth.rss.reader.home.ui.PostItemActions
import dev.sasikanth.rss.reader.home.ui.PostListItem
import dev.sasikanth.rss.reader.home.ui.SimplePostListItem
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalAppFont
import dev.sasikanth.rss.reader.ui.toFontFamily
import dev.sasikanth.rss.reader.ui.typography
import dev.sasikanth.rss.reader.utils.LocalWindowSizeClass
import dev.sasikanth.rss.reader.utils.rememberSelectionListState
import dev.sasikanth.rss.reader.utils.scrollOnMouseWheel
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import twine.shared.generated.resources.homeViewMode

@Composable
internal fun LayoutSelection(
  homeViewMode: HomeViewMode,
  previewFontScale: Float,
  onLayoutChange: (HomeViewMode) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth().padding(bottom = 16.dp)) {
    LayoutPickerRow(homeViewMode = homeViewMode, onLayoutChange = onLayoutChange)

    Spacer(Modifier.requiredHeight(12.dp))

    Box(modifier = Modifier.padding(horizontal = 24.dp)) {
      LayoutPreview(homeViewMode = homeViewMode, previewFontScale = previewFontScale)
    }
  }
}

@Composable
internal fun LayoutPickerRow(
  homeViewMode: HomeViewMode,
  onLayoutChange: (HomeViewMode) -> Unit,
  modifier: Modifier = Modifier,
  contentPadding: PaddingValues = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
) {
  val selectedIndex = HomeViewMode.entries.indexOf(homeViewMode).coerceAtLeast(0)
  val layoutListState = rememberSelectionListState(selectedIndex)

  LazyRow(
    state = layoutListState,
    modifier = modifier.fillMaxWidth().scrollOnMouseWheel(layoutListState),
    contentPadding = contentPadding,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    items(items = HomeViewMode.entries, key = { it.name }, contentType = { "home-view-mode" }) {
      mode ->
      SelectablePillChip(
        selected = mode == homeViewMode,
        label = mode.displayName(),
        onClick = { onLayoutChange(mode) },
      )
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LayoutPreview(homeViewMode: HomeViewMode, previewFontScale: Float) {
  val timeZone = TimeZone.currentSystemDefault()
  val mockPost =
    remember(timeZone) {
      ResolvedPost(
        id = "1",
        sourceId = "1",
        title = "Phones are going to get weird next week",
        description =
          "Expect rotating camera rings, robot arms, and magnetic modules at MWC 2026...",
        link = "https://www.theverge.com/tech/885287/mwc-2026-what-to-expect-phones-mobile-weird",
        imageUrl =
          "https://platform.theverge.com/wp-content/uploads/sites/2/2026/02/honor-robot-phone.jpg?quality=90&strip=all&crop=0%2C0.011361054305837%2C100%2C99.977277891388&w=1440",
        audioUrl = null,
        date = LocalDate(2026, 2, 27).atStartOfDayIn(timeZone),
        createdAt = LocalDate(2026, 2, 27).atStartOfDayIn(timeZone),
        commentsLink = null,
        flags = emptySet(),
        feedName = "The Verge",
        feedIcon = "https://theverge.com/icon.png",
        feedHomepageLink =
          "https://platform.theverge.com/wp-content/uploads/sites/2/2025/01/verge-rss-large_80b47e.png?w=150&h=150&crop=1",
        alwaysFetchFullArticle = false,
        showFeedFavIcon = true,
        feedContentReadingTime = 2,
      )
    }

  Box(
    modifier =
      Modifier.fillMaxWidth()
        .border(
          width = 1.dp,
          color = AppTheme.colorScheme.outlineVariant,
          shape = MaterialTheme.shapes.largeIncreased,
        )
        .padding(vertical = 8.dp)
  ) {
    val previewFontFamily = LocalAppFont.current.toFontFamily()
    val previewTypography =
      remember(previewFontFamily, previewFontScale) {
        typography(
          fontFamily = previewFontFamily,
          fontScalingFactor = previewFontScale,
          lineHeightScalingFactor = previewFontScale,
        )
      }
    MaterialTheme(
      colorScheme = MaterialTheme.colorScheme,
      shapes = MaterialTheme.shapes,
      typography = previewTypography,
    ) {
      BoxWithConstraints {
        val previewSizeClass =
          remember(maxWidth, maxHeight) {
            WindowSizeClass(widthDp = maxWidth.value, heightDp = maxHeight.value)
          }
        CompositionLocalProvider(LocalWindowSizeClass provides previewSizeClass) {
          AnimatedContent(
            targetState = homeViewMode,
            transitionSpec = {
              fadeIn(animationSpec = FloatingEnterEffectSpec) togetherWith
                fadeOut(animationSpec = FloatingExitEffectSpec)
            },
            label = "AppearanceHomeViewModePreview",
          ) {
            when (it) {
              HomeViewMode.Expanded -> {
                ExpandedPostListItem(
                  item = mockPost,
                  actions = PostItemActions(),
                  applyHorizontalSystemBarInsets = false,
                )
              }
              HomeViewMode.Default -> {
                PostListItem(item = mockPost, actions = PostItemActions())
              }
              HomeViewMode.Simple -> {
                SimplePostListItem(item = mockPost, actions = PostItemActions())
              }
              HomeViewMode.Compact -> {
                CompactPostListItem(item = mockPost, actions = PostItemActions())
              }
            }
          }
        }
      }
    }

    Box(
      modifier =
        Modifier.matchParentSize()
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = {
              // no-op
            },
          )
    )
  }
}
