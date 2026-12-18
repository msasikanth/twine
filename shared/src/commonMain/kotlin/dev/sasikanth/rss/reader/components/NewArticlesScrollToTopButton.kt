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
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DividerDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.glass.hazeGlass
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.core.model.local.UnreadSinceLastSync
import dev.sasikanth.rss.reader.resources.icons.ArrowUp
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppColorScheme
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalEdgeFadeSurfaceColor
import dev.sasikanth.rss.reader.ui.LocalLiquidGlassEnabled
import dev.sasikanth.rss.reader.ui.ProvideGlassAccessibility
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.ui.floatingSurfaceDropShadow
import dev.sasikanth.rss.reader.ui.lightEnterVertical
import dev.sasikanth.rss.reader.ui.lightExitVertical
import dev.sasikanth.rss.reader.ui.rememberFloatingGlassStyle
import dev.sasikanth.rss.reader.ui.resolveFloatingGlassShadowAlpha
import dev.sasikanth.rss.reader.utils.LocalAmoledSetting
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.newArticles
import twine.shared.generated.resources.scrollToTop

@Composable
internal fun BoxScope.NewArticlesScrollToTopButton(
  unreadSinceLastSync: UnreadSinceLastSync?,
  canShowScrollToTop: Boolean,
  modifier: Modifier = Modifier,
  suppress: () -> Boolean = { false },
  hazeState: HazeState? = null,
  isDarkTheme: Boolean = AppTheme.isDark,
  backdropColorScheme: AppColorScheme = AppTheme.colorScheme,
  onLoadNewArticlesClick: () -> Unit,
  onScrollToTopClick: suspend () -> Unit,
) {
  if (unreadSinceLastSync != null) {
    val coroutineScope = rememberCoroutineScope()
    val shape = CircleShape
    val hasNewArticles = unreadSinceLastSync.hasNewArticles
    val isVisible = (hasNewArticles || canShowScrollToTop) && !suppress()
    val activeHazeState = if (LocalLiquidGlassEnabled.current) hazeState else null
    val useLiquidGlass = activeHazeState != null
    val isAmoled = LocalAmoledSetting.current
    val edgeFadeSurfaceColor = LocalEdgeFadeSurfaceColor.current

    AppTheme(useDarkTheme = true) {
      val colorScheme = AppTheme.colorScheme
      AnimatedVisibility(
        visible = isVisible,
        enter = lightEnterVertical(),
        exit = lightExitVertical(),
        modifier = modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp),
      ) {
        val alphaState =
          transition.animateFloat(
            transitionSpec = {
              if (targetState == EnterExitState.Visible) {
                FloatingEnterEffectSpec
              } else {
                FloatingExitEffectSpec
              }
            },
            label = "NewArticlesScrollToTopAlpha",
          ) { state ->
            when (state) {
              EnterExitState.Visible -> 1f
              EnterExitState.PreEnter,
              EnterExitState.PostExit -> 0f
            }
          }
        val lastVisibleState = remember {
          LastVisibleButtonState(
            showNewArticles = hasNewArticles,
            showScrollToTop = canShowScrollToTop,
            unreadSinceLastSync = unreadSinceLastSync,
          )
        }
        if (isVisible) {
          lastVisibleState.showNewArticles = hasNewArticles
          lastVisibleState.showScrollToTop = canShowScrollToTop
          if (hasNewArticles) {
            lastVisibleState.unreadSinceLastSync = unreadSinceLastSync
          }
        }
        val showNewArticles = lastVisibleState.showNewArticles
        val showScrollToTop = lastVisibleState.showScrollToTop
        val displayedUnreadSinceLastSync = lastVisibleState.unreadSinceLastSync

        val pillBody: @Composable () -> Unit = {
          AnimatedVisibility(
            visible = showNewArticles,
            enter =
              fadeIn(FloatingEnterEffectSpec) +
                expandHorizontally(
                  animationSpec = floatingSpatialSpring(IntSize.VisibilityThreshold)
                ),
            exit =
              fadeOut(FloatingExitEffectSpec) +
                shrinkHorizontally(
                  animationSpec = floatingSpatialSpring(IntSize.VisibilityThreshold)
                ),
          ) {
            Row {
              val endPadding by
                animateDpAsState(
                  targetValue = if (showScrollToTop) 12.dp else 16.dp,
                  animationSpec = floatingQuickSpring(Dp.VisibilityThreshold),
                )

              TextButton(
                modifier = Modifier.fillMaxHeight(),
                onClick = { if (isVisible) onLoadNewArticlesClick() },
                shape = RoundedCornerShape(50),
                colors =
                  ButtonDefaults.textButtonColors(contentColor = AppTheme.colorScheme.onSurface),
                contentPadding =
                  PaddingValues(start = 12.dp, top = 8.dp, end = endPadding, bottom = 8.dp),
                content = {
                  displayedUnreadSinceLastSync.apply {
                    OverlappedFeedIcons(
                      feedHomepageLinks = feedHomepageLinks,
                      feedIcons = feedIcons,
                      feedShowFavIconSettings = feedShowFavIconSettings,
                      useGlassSurface = useLiquidGlass,
                    )
                  }

                  Spacer(modifier = Modifier.requiredWidth(12.dp))

                  Text(
                    text = stringResource(Res.string.newArticles),
                    style = MaterialTheme.typography.labelLarge,
                  )
                },
              )
            }
          }

          AnimatedVisibility(
            visible = showNewArticles && showScrollToTop,
            enter = fadeIn(FloatingEnterEffectSpec),
            exit = fadeOut(FloatingExitEffectSpec),
          ) {
            VerticalDivider(
              modifier = Modifier.fillMaxHeight().padding(vertical = 16.dp),
              color =
                if (useLiquidGlass) {
                  colorScheme.onSurface.copy(alpha = 0.16f)
                } else {
                  DividerDefaults.color
                },
            )
          }

          AnimatedVisibility(
            visible = showScrollToTop,
            enter =
              if (showNewArticles) {
                fadeIn(FloatingEnterEffectSpec) +
                  expandHorizontally(
                    animationSpec = floatingSpatialSpring(IntSize.VisibilityThreshold)
                  )
              } else {
                fadeIn(FloatingEnterEffectSpec)
              },
            exit =
              if (showNewArticles) {
                fadeOut(FloatingExitEffectSpec) +
                  shrinkHorizontally(
                    animationSpec = floatingSpatialSpring(IntSize.VisibilityThreshold)
                  )
              } else {
                fadeOut(FloatingExitEffectSpec)
              },
          ) {
            IconButton(
              icon = TwineIcons.ArrowUp,
              contentDescription = stringResource(Res.string.scrollToTop),
              onClick = {
                if (isVisible) {
                  coroutineScope.launch { onScrollToTopClick() }
                }
              },
            )
          }
        }

        if (activeHazeState != null) {
          ProvideGlassAccessibility(fallbackColor = colorScheme.surfaceContainerLow) {
            val glassStyle =
              rememberFloatingGlassStyle(
                shape = shape,
                isDarkTheme = isDarkTheme,
                isAmoled = isAmoled,
                colorScheme = colorScheme,
                edgeFadeSurfaceColor = edgeFadeSurfaceColor,
                backdropColorScheme = backdropColorScheme,
                alphaProvider = { alphaState.value },
              )
            Box(
              modifier =
                Modifier.floatingSurfaceDropShadow(
                    shape = shape,
                    isDarkTheme = isDarkTheme,
                    alphaProvider = { resolveFloatingGlassShadowAlpha(alphaState.value) },
                  )
                  .hazeGlass(input = HazeInput.Sources(activeHazeState), style = glassStyle)
                  .clip(shape)
            ) {
              Row(
                modifier =
                  Modifier.graphicsLayer { alpha = alphaState.value }
                    .padding(4.dp)
                    .height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                pillBody()
              }
            }
          }
        } else {
          Row(
            modifier =
              Modifier.dropShadow(shape = shape) {
                  color = Color.Black.copy(alpha = 0.4f * alphaState.value)
                  offset = Offset(0f, 16.dp.toPx())
                  radius = 32.dp.toPx()
                  spread = 0f
                }
                .dropShadow(shape = shape) {
                  color = Color.Black.copy(alpha = 0.016f * alphaState.value)
                  offset = Offset(0f, 4.dp.toPx())
                  radius = 8.dp.toPx()
                  spread = 0f
                }
                .graphicsLayer { alpha = alphaState.value }
                .drawWithCache {
                  val outline = shape.createOutline(size, layoutDirection, this)
                  val borderStroke = Stroke(width = 1.dp.toPx())
                  onDrawWithContent {
                    drawOutline(outline = outline, color = colorScheme.bottomSheet)
                    drawContent()
                    drawOutline(
                      outline = outline,
                      color = colorScheme.bottomSheetBorder,
                      style = borderStroke,
                    )
                  }
                }
                .padding(4.dp)
                .height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            pillBody()
          }
        }
      }
    }
  }
}

@Composable
private fun OverlappedFeedIcons(
  feedHomepageLinks: List<String>,
  feedIcons: List<String>,
  feedShowFavIconSettings: List<Boolean>,
  useGlassSurface: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val extraSmallShape = MaterialTheme.shapes.extraSmall
  val cutoutColor =
    if (useGlassSurface) colorScheme.surface.copy(alpha = 0.72f) else colorScheme.bottomSheet

  Layout(
    modifier = modifier,
    content = {
      val iconsCount = maxOf(feedHomepageLinks.size, feedIcons.size)
      for (index in 0 until iconsCount) {
        val homepageLink = feedHomepageLinks.getOrNull(index)
        val icon = feedIcons.getOrNull(index)
        val showFeedFavIcon = feedShowFavIconSettings.getOrNull(index) ?: true

        if (!homepageLink.isNullOrBlank() || !icon.isNullOrBlank()) {
          Box(
            modifier =
              Modifier.drawWithCache {
                  val outline = extraSmallShape.createOutline(size, layoutDirection, this)
                  onDrawBehind { drawOutline(outline, cutoutColor) }
                }
                .padding(horizontal = 2.dp, vertical = 1.dp)
          ) {
            FeedIcon(
              icon = icon.orEmpty(),
              homepageLink = homepageLink.orEmpty(),
              showFeedFavIcon = showFeedFavIcon,
              contentDescription = null,
              modifier = Modifier.requiredSize(20.dp),
            )
          }
        }
      }
    },
  ) { measurables, constraints ->
    val placeables = measurables.map { it.measure(constraints) }
    val height = placeables.maxOfOrNull { it.height } ?: 0
    val totalWidth =
      if (placeables.isNotEmpty()) {
        val firstItemWidth = placeables.first().width
        val remainingItemsWidth = placeables.drop(1).sumOf { it.width }
        val overlap = (12 * (placeables.size - 1)).dp.roundToPx()

        firstItemWidth + remainingItemsWidth - overlap
      } else {
        0
      }

    layout(totalWidth, height) {
      var x = 0
      placeables.forEachIndexed { index, placeable ->
        placeable.placeRelative(x = x, y = 0, zIndex = index.toFloat())
        x += placeable.width - 12.dp.roundToPx()
      }
    }
  }
}

private class LastVisibleButtonState(
  var showNewArticles: Boolean,
  var showScrollToTop: Boolean,
  var unreadSinceLastSync: UnreadSinceLastSync,
)
