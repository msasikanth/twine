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

package dev.sasikanth.rss.reader.reader.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.app.ReaderNavIcon
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.components.HorizontalPageIndicators
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.IconButtonSize
import dev.sasikanth.rss.reader.components.PageIndicatorState
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.ArrowDown
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.CollapseContent
import dev.sasikanth.rss.reader.resources.icons.ExpandContent
import dev.sasikanth.rss.reader.resources.icons.Notes
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.Search
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.rememberReaderTopBarOverlayModifier
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonClose
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.keyboardShortcutsNextPost
import twine.shared.generated.resources.keyboardShortcutsPreviousPost
import twine.shared.generated.resources.notesTitle
import twine.shared.generated.resources.readerCollapseScreen
import twine.shared.generated.resources.readerExpandScreen
import twine.shared.generated.resources.readerFindInArticle
import twine.shared.generated.resources.readerPageCount

@Composable
internal fun ReaderTopBar(
  pagerState: PagerState,
  totalPageCount: Int,
  findState: ReaderFindState,
  navIcon: ReaderNavIcon,
  isDarkTheme: Boolean,
  isFloatingPane: Boolean,
  isSharedChromeEnabled: Boolean,
  hasAnnotations: Boolean,
  isReaderPaneExpanded: Boolean,
  chromeVisibilityProgress: () -> Float,
  actions: ReaderTopBarActions,
  modifier: Modifier = Modifier,
  showBottomDivider: Boolean = false,
  progressPercent: Int? = null,
) {
  val colorScheme = AppTheme.colorScheme
  val isEInkMode = LocalEInkMode.current.enabled
  val coroutineScope = rememberCoroutineScope()

  AnimatedContent(
    targetState = findState.isOpen,
    modifier = modifier,
    transitionSpec = {
      if (isEInkMode) {
        EnterTransition.None togetherWith ExitTransition.None
      } else {
        fadeIn(tween(durationMillis = 150)) togetherWith fadeOut(tween(durationMillis = 120))
      }
    },
    label = "readerTopBar",
  ) { findActive ->
    if (findActive) {
      Box(
        modifier =
          Modifier.fillMaxWidth()
            .windowInsetsPadding(
              if (isFloatingPane) WindowInsets(0, 0, 0, 0) else WindowInsets.statusBars
            )
            .heightIn(min = 72.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
      ) {
        ReaderFindBar(
          queryState = findState.queryState,
          matchCount = findState.matchCount,
          activeMatchIndex = findState.activeMatchIndex,
          focusRequestTick = findState.focusRequestTick,
          isDarkTheme = isDarkTheme,
          onPreviousMatch = { findState.stepMatch(-1) },
          onNextMatch = { findState.stepMatch(1) },
          onClose = findState::close,
        )
      }
    } else {
      CenterAlignedTopAppBar(
        modifier =
          rememberReaderTopBarOverlayModifier(enabled = isSharedChromeEnabled)
            .graphicsLayer {
              val visibility = chromeVisibilityProgress()
              translationY = -(1f - visibility) * size.height
              alpha = visibility.coerceIn(0f, 1f)
            }
            .then(
              if (isEInkMode && showBottomDivider) {
                Modifier.drawWithContent {
                  drawContent()
                  val strokeWidth = 1.dp.toPx()
                  val y = size.height - strokeWidth / 2f
                  drawLine(
                    color = colorScheme.outlineVariant,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = strokeWidth,
                  )
                }
              } else {
                Modifier
              }
            ),
        expandedHeight = 72.dp,
        colors =
          TopAppBarDefaults.topAppBarColors(
            containerColor = if (isEInkMode) colorScheme.backdrop else Color.Transparent,
            scrolledContainerColor = if (isEInkMode) colorScheme.backdrop else Color.Transparent,
          ),
        navigationIcon = {
          when (navIcon) {
            ReaderNavIcon.Back -> {
              CircularIconButton(
                modifier = Modifier.padding(start = 12.dp),
                icon = TwineIcons.ArrowBack,
                label = stringResource(Res.string.buttonGoBack),
                onClick = actions.onBack,
              )
            }
            ReaderNavIcon.Close -> {
              CircularIconButton(
                modifier = Modifier.padding(start = 12.dp),
                icon = TwineIcons.Close,
                label = stringResource(Res.string.buttonClose),
                onClick = actions.onClose,
              )
            }
          }
        },
        title = {
          ReaderTopBarTitle(
            pagerState = pagerState,
            totalPageCount = totalPageCount,
            progressPercent = progressPercent,
            onPreviousClick = {
              coroutineScope.launch {
                val target = (pagerState.currentPage - 1).coerceAtLeast(0)
                if (isEInkMode) {
                  pagerState.scrollToPage(target)
                } else {
                  pagerState.animateScrollToPage(target)
                }
              }
            },
            onNextClick = {
              coroutineScope.launch {
                val target =
                  (pagerState.currentPage + 1).coerceAtMost((totalPageCount - 1).coerceAtLeast(0))
                if (isEInkMode) {
                  pagerState.scrollToPage(target)
                } else {
                  pagerState.animateScrollToPage(target)
                }
              }
            },
          )
        },
        actions = {
          Row(
            modifier = Modifier.padding(end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            CircularIconButton(
              icon = TwineIcons.Notes,
              label = stringResource(Res.string.notesTitle),
              backgroundColor = if (hasAnnotations) colorScheme.inverseSurface else null,
              contentColor = if (hasAnnotations) colorScheme.inverseOnSurface else null,
              onClick = actions.onOpenAnnotations,
            )
            CircularIconButton(
              icon = TwineIcons.Search,
              label = stringResource(Res.string.readerFindInArticle),
              onClick = actions.onOpenFind,
            )
            if (actions.onToggleReaderPaneExpanded != null) {
              CircularIconButton(
                icon =
                  if (isReaderPaneExpanded) {
                    TwineIcons.CollapseContent
                  } else {
                    TwineIcons.ExpandContent
                  },
                label =
                  stringResource(
                    if (isReaderPaneExpanded) {
                      Res.string.readerCollapseScreen
                    } else {
                      Res.string.readerExpandScreen
                    }
                  ),
                onClick = actions.onToggleReaderPaneExpanded,
              )
            }
          }
        },
      )
    }
  }
}

@Composable
internal fun ReaderTopBarTitle(
  pagerState: PagerState,
  totalPageCount: Int,
  onPreviousClick: () -> Unit,
  onNextClick: () -> Unit,
  modifier: Modifier = Modifier,
  progressPercent: Int? = null,
) {
  val colorScheme = AppTheme.colorScheme
  val textColorProducer = remember(colorScheme) { ColorProducer { colorScheme.onSurfaceVariant } }

  if (totalPageCount <= 1) {
    if (progressPercent != null) {
      BasicText(
        modifier = modifier,
        text = "${progressPercent.coerceIn(0, 100)}%",
        style = MaterialTheme.typography.labelSmall,
        color = textColorProducer,
      )
    }
    return
  }

  val pageIndicatorState =
    remember(pagerState, totalPageCount) {
      object : PageIndicatorState {
        override val pageOffset: Float
          get() = pagerState.currentPageOffsetFraction

        override val selectedPage: Int
          get() = pagerState.currentPage

        override val pageCount: Int
          get() = totalPageCount
      }
    }

  if (platform is Platform.Desktop) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Row(
      modifier = modifier,
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      IconButton(
        icon = TwineIcons.ArrowDown,
        contentDescription = stringResource(Res.string.keyboardShortcutsPreviousPost),
        size = IconButtonSize.Small,
        enabled = pagerState.currentPage > 0,
        modifier = Modifier.graphicsLayer { rotationZ = if (isRtl) -90f else 90f },
        onClick = onPreviousClick,
      )

      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        ReaderPageCountLabel(
          pagerState = pagerState,
          totalPageCount = totalPageCount,
          progressPercent = progressPercent,
          colorProducer = textColorProducer,
        )

        HorizontalPageIndicators(pageIndicatorState = pageIndicatorState)
      }

      IconButton(
        icon = TwineIcons.ArrowDown,
        contentDescription = stringResource(Res.string.keyboardShortcutsNextPost),
        size = IconButtonSize.Small,
        enabled = pagerState.currentPage < totalPageCount - 1,
        modifier = Modifier.graphicsLayer { rotationZ = if (isRtl) 90f else -90f },
        onClick = onNextClick,
      )
    }
  } else {
    Column(
      modifier = modifier,
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      ReaderPageCountLabel(
        pagerState = pagerState,
        totalPageCount = totalPageCount,
        progressPercent = progressPercent,
        colorProducer = textColorProducer,
      )

      HorizontalPageIndicators(pageIndicatorState = pageIndicatorState)
    }
  }
}

@Composable
private fun ReaderPageCountLabel(
  pagerState: PagerState,
  totalPageCount: Int,
  colorProducer: ColorProducer,
  progressPercent: Int? = null,
) {
  val pageCountText =
    stringResource(Res.string.readerPageCount, pagerState.currentPage + 1, totalPageCount)
  val labelText =
    if (progressPercent != null) {
      "$pageCountText · ${progressPercent.coerceIn(0, 100)}%"
    } else {
      pageCountText
    }
  BasicText(text = labelText, style = MaterialTheme.typography.labelSmall, color = colorProducer)
}

@Immutable
internal data class ReaderTopBarActions(
  val onBack: () -> Unit,
  val onClose: () -> Unit,
  val onOpenAnnotations: () -> Unit,
  val onOpenFind: () -> Unit,
  val onToggleReaderPaneExpanded: (() -> Unit)?,
)
