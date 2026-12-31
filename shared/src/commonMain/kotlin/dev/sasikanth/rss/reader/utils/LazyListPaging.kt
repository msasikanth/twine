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

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState

internal suspend fun LazyListState.jumpScrollPage(
  forward: Boolean,
  overlapFraction: Float = DEFAULT_PAGE_OVERLAP_FRACTION,
  topInsetPx: Float = layoutInfo.beforeContentPadding.toFloat(),
  bottomInsetPx: Float = layoutInfo.afterContentPadding.toFloat(),
) {
  val viewportHeight = layoutInfo.viewportSize.height.toFloat()
  if (viewportHeight <= 0f) return
  val usableHeight =
    (viewportHeight - topInsetPx - bottomInsetPx).coerceAtLeast(viewportHeight * 0.5f)
  val delta = usableHeight * (1f - overlapFraction.coerceIn(0f, 0.5f))
  scrollBy(if (forward) delta else -delta)
}

private const val DEFAULT_PAGE_OVERLAP_FRACTION = 0.10f
