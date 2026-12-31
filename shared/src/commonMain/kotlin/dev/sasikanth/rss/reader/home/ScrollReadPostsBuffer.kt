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

package dev.sasikanth.rss.reader.home

import dev.sasikanth.rss.reader.data.repository.MarkAsReadOn
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class ScrollReadPostsBuffer(
  private val scope: CoroutineScope,
  private val flushInterval: Duration,
  private val markAsReadOnProvider: suspend () -> MarkAsReadOn,
  private val markPostsAsRead: suspend (Set<String>) -> Unit,
) {
  private var previousVisibleItems = emptyMap<String, Int>()
  private val pendingPostIds = MutableStateFlow<Set<String>>(emptySet())
  private val flushMutex = Mutex()
  private var scheduledFlushJob: Job? = null
  private var isScrolling = false

  fun setScrolling(scrolling: Boolean) {
    if (isScrolling == scrolling) return
    isScrolling = scrolling
    if (!scrolling && pendingPostIds.value.isNotEmpty()) {
      scheduleFlushIfNeeded()
    }
  }

  fun syncVisiblePosts(visiblePosts: Map<String, Int>) {
    previousVisibleItems = visiblePosts
  }

  fun onVisiblePostsChanged(
    visiblePosts: Map<String, Int>,
    firstVisibleItemIndex: Int,
    isProgrammaticScroll: Boolean = false,
  ) {
    if (isProgrammaticScroll) {
      previousVisibleItems = visiblePosts
      return
    }
    val newlyHiddenIds = previousVisibleItems.keys - visiblePosts.keys
    if (newlyHiddenIds.isNotEmpty()) {
      val itemsHiddenFromTop =
        newlyHiddenIds
          .filter { id ->
            val previousIndex = previousVisibleItems[id]
            previousIndex != null && previousIndex < firstVisibleItemIndex
          }
          .toSet()

      if (itemsHiddenFromTop.isNotEmpty()) {
        enqueue(itemsHiddenFromTop)
      }
    }
    previousVisibleItems = visiblePosts
  }

  fun enqueue(postId: String) {
    enqueue(setOf(postId))
  }

  fun enqueue(postIds: Set<String>) {
    if (postIds.isEmpty()) return
    pendingPostIds.update { it + postIds }
    scheduleFlushIfNeeded()
  }

  private fun scheduleFlushIfNeeded() {
    if (isScrolling) return
    if (pendingPostIds.value.isEmpty()) return
    if (scheduledFlushJob?.isActive == true) return

    lateinit var job: Job
    job =
      scope.launch(start = CoroutineStart.LAZY) {
        try {
          delay(flushInterval)
        } finally {
          if (scheduledFlushJob === job) {
            scheduledFlushJob = null
          }
        }
        flush()
      }
    scheduledFlushJob = job
    job.start()
  }

  fun flushAsync() {
    if (pendingPostIds.value.isNotEmpty() || flushMutex.isLocked) {
      scope.launch { flush() }
    }
  }

  suspend fun flush() {
    scheduledFlushJob?.cancel()
    scheduledFlushJob = null

    flushMutex.withLock {
      val postIds = pendingPostIds.getAndUpdate { emptySet() }
      if (postIds.isEmpty()) return@withLock

      if (markAsReadOnProvider() == MarkAsReadOn.Scroll) {
        markPostsAsRead(postIds)
      }
    }

    if (pendingPostIds.value.isNotEmpty()) {
      scheduleFlushIfNeeded()
    }
  }
}
