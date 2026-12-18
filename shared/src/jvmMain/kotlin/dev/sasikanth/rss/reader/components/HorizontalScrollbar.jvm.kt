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

import androidx.compose.foundation.HorizontalScrollbar as DesktopHorizontalScrollbar
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

@Composable
internal actual fun HorizontalScrollbar(listState: LazyListState, modifier: Modifier) {
  val canScroll by
    remember(listState) {
      derivedStateOf { listState.canScrollForward || listState.canScrollBackward }
    }
  if (!canScroll) return

  val adapter = remember(listState) { MeasuredLazyListScrollbarAdapter(listState) }
  DesktopHorizontalScrollbar(
    adapter = adapter,
    modifier = modifier,
    style = rememberTwineScrollbarStyle(),
  )
}

@Composable
internal actual fun HorizontalScrollbar(scrollState: ScrollState, modifier: Modifier) {
  // maxValue stays at Int.MAX_VALUE until the scrollable content is first measured.
  val canScroll by
    remember(scrollState) { derivedStateOf { scrollState.maxValue in 1 until Int.MAX_VALUE } }
  if (!canScroll) return

  DesktopHorizontalScrollbar(
    adapter = rememberScrollbarAdapter(scrollState),
    modifier = modifier,
    style = rememberTwineScrollbarStyle(),
  )
}
