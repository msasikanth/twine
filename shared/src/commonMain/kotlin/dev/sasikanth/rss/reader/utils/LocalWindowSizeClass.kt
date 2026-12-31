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

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.window.core.layout.WindowSizeClass

// Size class of the container the current screen is laid out in. Inside a list-detail
// split this is the pane, not the window, so screens adapt to the space they actually have.
internal val LocalWindowSizeClass =
  compositionLocalOf<WindowSizeClass> { WindowSizeClass(widthDp = 412f, heightDp = 892f) }

// Size class of the whole window, unaffected by pane overrides. Use for decisions tied to
// the window itself, like whether the reader can open in a split pane.
internal val LocalRootWindowSizeClass =
  compositionLocalOf<WindowSizeClass> { WindowSizeClass(widthDp = 412f, heightDp = 892f) }
