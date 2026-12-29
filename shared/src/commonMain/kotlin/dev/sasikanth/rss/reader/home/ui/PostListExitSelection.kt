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

import dev.sasikanth.rss.reader.core.model.local.ResolvedPost

internal sealed interface ReaderExitDecision {
  data object KeepCurrent : ReaderExitDecision

  data object CloseReader : ReaderExitDecision

  data class AdvanceTo(val index: Int, val post: ResolvedPost) : ReaderExitDecision
}

internal fun resolveReaderExitDecision(
  placeholdersBefore: Int,
  items: List<ResolvedPost>,
  activeReaderPostId: String?,
  newlyExitingPostIds: Set<String>,
  alreadyExitingPostIds: Set<String> = emptySet(),
  requireUnread: Boolean = false,
  anchorPostId: String? = null,
  allBeforeAnchorRemoved: Boolean = false,
): ReaderExitDecision {
  if (activeReaderPostId.isNullOrBlank() || activeReaderPostId !in newlyExitingPostIds) {
    return ReaderExitDecision.KeepCurrent
  }

  val allExitingIds = newlyExitingPostIds + alreadyExitingPostIds
  fun isEligible(post: ResolvedPost): Boolean {
    return post.id !in allExitingIds && (!requireUnread || !post.read)
  }

  val activeIdx = items.indexOfFirst { it.id == activeReaderPostId }
  val anchorIdx = if (anchorPostId != null) items.indexOfFirst { it.id == anchorPostId } else -1

  fun computeAdjustedIndex(targetIdx: Int): Int {
    if (allBeforeAnchorRemoved && anchorIdx >= 0 && targetIdx >= anchorIdx) {
      return (anchorIdx until targetIdx).count { isEligible(items[it]) }
    }
    val exitingLoadedBefore = (0 until targetIdx).count { items[it].id in allExitingIds }
    return (placeholdersBefore + targetIdx - exitingLoadedBefore).coerceAtLeast(0)
  }

  val pivotIdx = if (activeIdx >= 0) activeIdx else anchorIdx
  val forwardStart = if (pivotIdx >= 0) pivotIdx else 0
  for (i in forwardStart until items.size) {
    val candidate = items[i]
    if (isEligible(candidate)) {
      return ReaderExitDecision.AdvanceTo(index = computeAdjustedIndex(i), post = candidate)
    }
  }

  val backwardStart = if (pivotIdx >= 0) pivotIdx - 1 else items.lastIndex
  for (i in backwardStart downTo 0) {
    val candidate = items[i]
    if (isEligible(candidate)) {
      return ReaderExitDecision.AdvanceTo(index = computeAdjustedIndex(i), post = candidate)
    }
  }

  return ReaderExitDecision.CloseReader
}
