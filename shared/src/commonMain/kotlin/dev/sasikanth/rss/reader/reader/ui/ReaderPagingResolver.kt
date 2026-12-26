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

import androidx.compose.animation.core.Transition
import androidx.compose.runtime.getValue
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.unit.coerceAtLeast
import androidx.paging.compose.LazyPagingItems
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform

internal val Transition<*>.isTransitioning: Boolean
  get() = isRunning || currentState != targetState

internal fun resolveEffectiveReaderPageCount(
  pagedItemCount: Int,
  initialPostIndex: Int,
  hasInitialPost: Boolean,
): Int =
  when {
    pagedItemCount > 0 -> pagedItemCount
    hasInitialPost -> initialPostIndex.coerceAtLeast(0) + 1
    else -> 0
  }

internal fun resolveReaderPagePost(
  page: Int,
  pagedItemCount: Int,
  getPagedPost: (Int) -> ResolvedPost?,
  initialPost: ResolvedPost?,
  targetInitialPage: Int,
): ResolvedPost? {
  val paged = if (page in 0 until pagedItemCount) getPagedPost(page) else null
  return paged ?: initialPost?.takeIf { page == targetInitialPage }
}

internal fun resolveInitialReaderPage(
  initialPostIndex: Int,
  initialPostId: String,
  itemCount: Int,
  peekPostId: (Int) -> String?,
): Int {
  if (itemCount <= 0) return 0
  val clampedIndex = initialPostIndex.coerceIn(0, itemCount - 1)
  if (initialPostId.isBlank()) return clampedIndex

  if (peekPostId(clampedIndex) == initialPostId) {
    return clampedIndex
  }

  for (index in 0 until itemCount) {
    if (peekPostId(index) == initialPostId) {
      return index
    }
  }

  return clampedIndex
}

internal fun LazyPagingItems<ResolvedPost>.indexOfPostNear(
  postId: String,
  page: Int,
  itemCount: Int,
): Int? {
  for (offset in 0..ANCHOR_SEARCH_RADIUS) {
    for (index in intArrayOf(page - offset, page + offset)) {
      if (index < 0 || index >= itemCount) continue
      if (runCatching { peek(index) }.getOrNull()?.id == postId) return index
    }
  }
  return null
}

internal fun LazyPagingItems<ResolvedPost>.indexOfPost(postId: String, itemCount: Int): Int? {
  for (index in 0 until itemCount) {
    if (runCatching { peek(index) }.getOrNull()?.id == postId) return index
  }
  return null
}

internal object NoOpNestedScrollConnection : NestedScrollConnection

internal fun isReaderPagerUserScrollEnabled(platform: Platform): Boolean =
  platform !is Platform.Desktop

private const val ANCHOR_SEARCH_RADIUS = 25
