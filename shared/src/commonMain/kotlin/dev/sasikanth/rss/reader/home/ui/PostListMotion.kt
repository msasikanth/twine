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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.POST_ITEM_BATCH_MAX_STAGGER_MS
import dev.sasikanth.rss.reader.ui.POST_ITEM_BATCH_STAGGER_MS
import dev.sasikanth.rss.reader.ui.POST_ITEM_EXIT_READ_BEAT_MS
import dev.sasikanth.rss.reader.ui.PostItemCollapseSpring
import dev.sasikanth.rss.reader.ui.PostListStructuralCrossfadeSpec
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

internal fun computeBatchStaggerDelayMs(index: Int): Long =
  (index.coerceAtLeast(0) * POST_ITEM_BATCH_STAGGER_MS).coerceAtMost(POST_ITEM_BATCH_MAX_STAGGER_MS)

internal fun shouldUseVisibleBatchCollapse(
  markedIds: Set<String>,
  visibleIds: Set<String>,
  hasOffscreenMarkedBefore: Boolean,
): Boolean =
  markedIds.isNotEmpty() && !hasOffscreenMarkedBefore && markedIds.all { it in visibleIds }

@Stable
internal class PostListExitController {
  private val entries = mutableStateMapOf<String, ExitingPostEntry>()

  val hasActiveExits: Boolean
    get() = entries.values.any { !it.isCompleted }

  fun isExiting(postId: String): Boolean = postId in entries

  fun progressOf(postId: String): Float = entries[postId]?.progressState?.floatValue ?: 1f

  fun startSingleExit(
    scope: CoroutineScope,
    postId: String,
    playReadBeat: Boolean,
    onFinished: (String) -> Unit,
  ) {
    if (postId in entries) return
    val entry = ExitingPostEntry()
    entries[postId] = entry
    entry.job =
      scope.launch {
        try {
          if (playReadBeat) {
            delay(POST_ITEM_EXIT_READ_BEAT_MS)
          }
          Animatable(1f).animateTo(targetValue = 0f, animationSpec = PostItemCollapseSpring) {
            entry.progressState.floatValue = value
          }
          entry.progressState.floatValue = 0f
          entry.isCompleted = true
          onFinished(postId)
          // Keep entry at 0f height long enough for Paging invalidation to remove the item
          // without a 1-frame flash back to full height.
          delay(COMPLETED_CLEANUP_GRACE_MS)
          if (entries[postId] === entry) {
            entries.remove(postId)
          }
        } catch (e: CancellationException) {
          throw e
        }
      }
  }

  fun startBatchExit(
    scope: CoroutineScope,
    orderedVisiblePostIds: List<String>,
    playReadBeat: Boolean,
    onEachFinished: (String) -> Unit,
    onAllFinished: () -> Unit = {},
  ) {
    if (orderedVisiblePostIds.isEmpty()) {
      onAllFinished()
      return
    }
    val jobs =
      orderedVisiblePostIds.mapIndexed { index, postId ->
        val existing = entries[postId]
        if (existing != null) {
          return@mapIndexed existing.job
        }
        val entry = ExitingPostEntry()
        entries[postId] = entry
        val staggerMs = computeBatchStaggerDelayMs(index)
        val job =
          scope.launch {
            try {
              val initialDelay = (if (playReadBeat) POST_ITEM_EXIT_READ_BEAT_MS else 0L) + staggerMs
              if (initialDelay > 0L) {
                delay(initialDelay)
              }
              Animatable(1f).animateTo(targetValue = 0f, animationSpec = PostItemCollapseSpring) {
                entry.progressState.floatValue = value
              }
              entry.progressState.floatValue = 0f
              entry.isCompleted = true
              onEachFinished(postId)
              delay(COMPLETED_CLEANUP_GRACE_MS)
              if (entries[postId] === entry) {
                entries.remove(postId)
              }
            } catch (e: CancellationException) {
              throw e
            }
          }
        entry.job = job
        job
      }
    scope.launch {
      jobs.filterNotNull().joinAll()
      onAllFinished()
    }
  }

  fun cancelExits(postIds: Set<String>) {
    postIds.forEach { id -> entries.remove(id)?.job?.cancel() }
  }

  fun pruneMissing(presentIds: Set<String>) {
    val toRemove =
      entries.entries
        .filter { (id, entry) -> entry.isCompleted && id !in presentIds }
        .map { it.key }
    toRemove.forEach { id -> entries.remove(id)?.job?.cancel() }
  }

  fun clearAll() {
    entries.values.forEach { it.job?.cancel() }
    entries.clear()
  }

  private class ExitingPostEntry {
    val progressState = mutableFloatStateOf(1f)
    var isCompleted by mutableStateOf(false)
    var job: Job? = null
  }

  private companion object {
    const val COMPLETED_CLEANUP_GRACE_MS = 1000L
  }
}

/**
 * Item add/remove animations are only meaningful while the list keeps its identity. Switching the
 * source, view mode, filter or sort order swaps the whole backing list — animating placement
 * through any of those makes every post slide awkwardly across the viewport. The gate stays shut
 * for the frame that lays the new structure out, then reopens.
 */
@Composable
internal fun rememberItemAnimationsEnabled(vararg structureInputs: Any?): Boolean {
  if (LocalEInkMode.current.enabled) return false
  val structureKey = remember(*structureInputs) { Any() }
  var settledKey by remember { mutableStateOf<Any?>(null) }

  LaunchedEffect(structureKey) {
    withFrameNanos {}
    settledKey = structureKey
  }

  return settledKey === structureKey
}

@Composable
internal fun rememberStructuralCrossfadeAlpha(vararg structureInputs: Any?): () -> Float {
  val isEInkMode = LocalEInkMode.current.enabled
  if (isEInkMode) {
    return remember { { 1f } }
  }
  val structureKey = remember(*structureInputs) { Any() }
  val alpha = remember { mutableFloatStateOf(1f) }
  var lastKey by remember { mutableStateOf(structureKey) }
  val hasChanged = structureKey !== lastKey
  if (hasChanged) {
    alpha.floatValue = 0f
    lastKey = structureKey
  }

  var initialKey by remember { mutableStateOf(true) }
  LaunchedEffect(structureKey) {
    if (initialKey) {
      initialKey = false
      return@LaunchedEffect
    }
    Animatable(0f).animateTo(targetValue = 1f, animationSpec = PostListStructuralCrossfadeSpec) {
      alpha.floatValue = value
    }
  }

  return remember { { alpha.floatValue } }
}

internal fun LazyItemScope.animatePostItem(): Modifier =
  Modifier.animateItem(
    fadeInSpec = PostFadeInSpec,
    placementSpec = PostPlacementSpec,
    fadeOutSpec = PostFadeOutSpec,
  )

private val PostFadeInSpec = FloatingEnterEffectSpec
private val PostPlacementSpec = floatingSpatialSpring(IntOffset.VisibilityThreshold)
private val PostFadeOutSpec = FloatingExitEffectSpec
