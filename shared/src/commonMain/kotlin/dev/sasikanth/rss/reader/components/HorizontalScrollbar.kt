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

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Desktop-only horizontal scrollbar that emits nothing while [listState] can't scroll. */
@Composable
internal expect fun HorizontalScrollbar(
  listState: LazyListState,
  modifier: Modifier = Modifier,
  hoverState: ScrollbarHoverState? = null,
)

/** Desktop-only horizontal scrollbar that emits nothing while [scrollState] can't scroll. */
@Composable
internal expect fun HorizontalScrollbar(
  scrollState: ScrollState,
  modifier: Modifier = Modifier,
  hoverState: ScrollbarHoverState? = null,
)
