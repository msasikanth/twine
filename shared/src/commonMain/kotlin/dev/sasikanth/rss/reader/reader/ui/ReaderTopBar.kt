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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.HorizontalPageIndicators
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.IconButtonSize
import dev.sasikanth.rss.reader.components.PageIndicatorState
import dev.sasikanth.rss.reader.resources.icons.ArrowDown
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.typography
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.keyboardShortcutsNextPost
import twine.shared.generated.resources.keyboardShortcutsPreviousPost
import twine.shared.generated.resources.readerPageCount

@Composable
internal fun ReaderTopBarTitle(
  pagerState: PagerState,
  totalPageCount: Int,
  onPreviousClick: () -> Unit,
  onNextClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (totalPageCount <= 1) return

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
  val colorScheme = AppTheme.colorScheme
  val textColorProducer = remember(colorScheme) { ColorProducer { colorScheme.onSurfaceVariant } }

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
) {
  BasicText(
    text = stringResource(Res.string.readerPageCount, pagerState.currentPage + 1, totalPageCount),
    style = MaterialTheme.typography.labelSmall,
    color = colorProducer,
  )
}
