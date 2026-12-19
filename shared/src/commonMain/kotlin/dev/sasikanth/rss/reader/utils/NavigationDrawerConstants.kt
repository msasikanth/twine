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

package dev.sasikanth.rss.reader.utils

import androidx.compose.ui.unit.dp

val PINNED_SOURCES_BOTTOM_BAR_HEIGHT = 80.dp
val NOW_PLAYING_BOTTOM_BAR_HEIGHT = 64.dp
val BOTTOM_BAR_MAX_WIDTH = 416.dp

fun bottomPaddingOfSourceItem(index: Int, itemCount: Int) =
  when {
    index < itemCount -> 4.dp
    else -> 0.dp
  }
