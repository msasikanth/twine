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
package dev.sasikanth.rss.reader.home.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.paging.compose.LazyPagingItems
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.utils.ShortcutHandler
import dev.sasikanth.rss.reader.utils.hasAnyShortcutModifierPressed

@Composable
internal fun rememberPostListKeyboardSelection(
  postsProvider: () -> LazyPagingItems<ResolvedPost>?,
  listState: LazyListState,
  enabled: Boolean,
  headerOffset: Int,
  onOpenPost: (index: Int, post: ResolvedPost) -> Unit,
  onToggleBookmark: (ResolvedPost) -> Unit,
  resetKey: Any? = null,
  onToggleRead: ((ResolvedPost) -> Unit)? = null,
  onOpenInBrowser: (ResolvedPost) -> Unit,
): Int {
  var selectedPostIndex by remember { mutableIntStateOf(NO_POST_SELECTED) }

  LaunchedEffect(resetKey) { selectedPostIndex = NO_POST_SELECTED }

  ShortcutHandler(enabled = enabled) { event ->
    if (event.type != KeyEventType.KeyDown || event.hasAnyShortcutModifierPressed) {
      return@ShortcutHandler false
    }

    val pagedPosts = postsProvider() ?: return@ShortcutHandler false
    val itemCount = pagedPosts.itemCount
    if (itemCount <= 0) return@ShortcutHandler false

    fun selectedPost(): ResolvedPost? {
      if (selectedPostIndex !in 0 until itemCount) return null
      return runCatching { pagedPosts.peek(selectedPostIndex) }.getOrNull()
    }

    when (event.key) {
      Key.J,
      Key.DirectionDown -> {
        selectedPostIndex = resolveNextPostSelection(selectedPostIndex, itemCount, delta = 1)
        true
      }
      Key.K,
      Key.DirectionUp -> {
        selectedPostIndex = resolveNextPostSelection(selectedPostIndex, itemCount, delta = -1)
        true
      }
      Key.Enter -> {
        val post = selectedPost()
        if (post != null) {
          onOpenPost(selectedPostIndex, post)
          true
        } else {
          false
        }
      }
      Key.B -> {
        val post = selectedPost()
        if (post != null) {
          onToggleBookmark(post)
          true
        } else {
          false
        }
      }
      Key.U -> {
        val post = selectedPost()
        if (post != null && onToggleRead != null) {
          onToggleRead(post)
          true
        } else {
          false
        }
      }
      Key.V -> {
        val post = selectedPost()
        if (post != null) {
          onOpenInBrowser(post)
          true
        } else {
          false
        }
      }
      else -> false
    }
  }

  LaunchedEffect(selectedPostIndex, headerOffset) {
    if (selectedPostIndex == NO_POST_SELECTED) return@LaunchedEffect

    val targetIndex = selectedPostIndex + headerOffset
    val layoutInfo = listState.layoutInfo
    val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == targetIndex }
    val isFullyVisible =
      visibleItem != null &&
        visibleItem.offset >= layoutInfo.viewportStartOffset &&
        visibleItem.offset + visibleItem.size <= layoutInfo.viewportEndOffset

    if (!isFullyVisible) {
      listState.animateScrollToItem(targetIndex)
    }
  }

  return selectedPostIndex
}

internal fun resolveNextPostSelection(currentIndex: Int, itemCount: Int, delta: Int): Int {
  if (itemCount <= 0) return NO_POST_SELECTED
  val lastIndex = itemCount - 1
  return when {
    currentIndex == NO_POST_SELECTED -> if (delta >= 0) 0 else lastIndex
    else -> (currentIndex + delta).coerceIn(0, lastIndex)
  }
}

internal const val NO_POST_SELECTED = -1
