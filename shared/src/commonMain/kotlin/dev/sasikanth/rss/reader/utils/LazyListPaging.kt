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
import androidx.compose.foundation.lazy.LazyListLayoutInfo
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

internal suspend fun LazyListState.jumpScrollListPage(
  forward: Boolean,
  topInsetPx: Int = 0,
  bottomInsetPx: Int = 0,
) {
  val info = layoutInfo
  val visibleTopPx = topInsetPx.coerceAtLeast(0)
  val visibleBottomPx =
    (info.viewportEndOffset - bottomInsetPx.coerceAtLeast(0)).coerceAtLeast(visibleTopPx + 1)
  val usableHeightPx = (visibleBottomPx - visibleTopPx).coerceAtLeast(1)

  if (forward) {
    val target =
      resolveNextListPageTarget(
        layoutInfo = info,
        visibleTopPx = visibleTopPx,
        visibleBottomPx = visibleBottomPx,
      )
    when (target) {
      is ListPageScrollTarget.Item -> {
        scrollToItem(index = target.index, scrollOffset = target.scrollOffset)
      }
      ListPageScrollTarget.ScrollByViewport -> {
        scrollBy(usableHeightPx * (1f - DEFAULT_PAGE_OVERLAP_FRACTION))
      }
      ListPageScrollTarget.None -> Unit
    }
    return
  }

  val anchorIndex =
    info.visibleItemsInfo.firstOrNull { it.offset + it.size > visibleTopPx }?.index
      ?: firstVisibleItemIndex
  if (anchorIndex <= 0) {
    scrollToItem(0, 0)
    return
  }

  scrollBy(-usableHeightPx.toFloat())

  if (firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset == 0) {
    return
  }

  val target =
    resolvePreviousListPageSnapTarget(
      layoutInfo = layoutInfo,
      anchorIndex = anchorIndex,
      visibleTopPx = visibleTopPx,
    )
  if (target != null) {
    scrollToItem(index = target.index, scrollOffset = target.scrollOffset)
  }
}

internal sealed interface ListPageScrollTarget {
  data class Item(val index: Int, val scrollOffset: Int) : ListPageScrollTarget

  data object ScrollByViewport : ListPageScrollTarget

  data object None : ListPageScrollTarget
}

internal fun resolveNextListPageTarget(
  layoutInfo: LazyListLayoutInfo,
  visibleTopPx: Int,
  visibleBottomPx: Int,
): ListPageScrollTarget {
  val visibleItems = layoutInfo.visibleItemsInfo
  if (visibleItems.isEmpty()) return ListPageScrollTarget.None

  val currentTopItem =
    visibleItems.firstOrNull { it.offset + it.size > visibleTopPx } ?: visibleItems.first()

  if (currentTopItem.offset + currentTopItem.size > visibleBottomPx) {
    return ListPageScrollTarget.ScrollByViewport
  }

  val firstClippedAtBottom =
    visibleItems.firstOrNull {
      it.index > currentTopItem.index && it.offset + it.size > visibleBottomPx
    }
  if (firstClippedAtBottom != null) {
    return ListPageScrollTarget.Item(
      index = firstClippedAtBottom.index,
      scrollOffset = -visibleTopPx,
    )
  }

  val nextIndex = visibleItems.last().index + 1
  if (nextIndex < layoutInfo.totalItemsCount) {
    return ListPageScrollTarget.Item(index = nextIndex, scrollOffset = -visibleTopPx)
  }

  return ListPageScrollTarget.ScrollByViewport
}

internal fun resolvePreviousListPageSnapTarget(
  layoutInfo: LazyListLayoutInfo,
  anchorIndex: Int,
  visibleTopPx: Int,
): ListPageScrollTarget.Item? {
  val visibleItems = layoutInfo.visibleItemsInfo
  if (visibleItems.isEmpty()) return null

  val firstCleanItem = visibleItems.firstOrNull { it.offset >= visibleTopPx }
  val targetIndex =
    if (firstCleanItem != null && firstCleanItem.index < anchorIndex) {
      firstCleanItem.index
    } else {
      (anchorIndex - 1).coerceAtLeast(0)
    }

  val itemZeroIsTopSpacer =
    visibleTopPx > 0 &&
      targetIndex == 1 &&
      visibleItems.firstOrNull()?.let { it.index == 0 && it.size <= visibleTopPx } == true

  return if (targetIndex == 0 || itemZeroIsTopSpacer) {
    ListPageScrollTarget.Item(index = 0, scrollOffset = 0)
  } else {
    ListPageScrollTarget.Item(index = targetIndex, scrollOffset = -visibleTopPx)
  }
}

private const val DEFAULT_PAGE_OVERLAP_FRACTION = 0.10f
