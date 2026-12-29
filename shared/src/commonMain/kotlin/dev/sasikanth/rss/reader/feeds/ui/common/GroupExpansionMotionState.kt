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

package dev.sasikanth.rss.reader.feeds.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.ui.SidebarExpansionSpring
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
internal fun rememberGroupExpansionMotionState(
  feedGroups: List<FeedGroup>,
  expandedGroupIds: Set<String>,
  expandedGroupFeeds: Map<String, List<Feed>>,
): GroupExpansionMotionState {
  val state = remember { GroupExpansionMotionState(expandedGroupIds) }
  val animationScope = rememberCoroutineScope()

  LaunchedEffect(feedGroups, expandedGroupIds, expandedGroupFeeds) {
    state.sync(
      scope = animationScope,
      feedGroups = feedGroups,
      expandedGroupIds = expandedGroupIds,
      expandedGroupFeeds = expandedGroupFeeds,
    )
  }

  return state
}

@Stable
internal class GroupExpansionMotionState(initialExpandedIds: Set<String>) {
  private val initialExpanded = initialExpandedIds.toMutableSet()
  private val progressByGroup = mutableStateMapOf<String, Animatable<Float, AnimationVector1D>>()
  private val cachedFeedsByGroup = mutableStateMapOf<String, List<Feed>>()
  private val jobsByGroup = mutableMapOf<String, Job>()

  var isAnimating by mutableStateOf(false)
    private set

  fun beginTransition() {
    isAnimating = true
  }

  private fun updateAnimatingState() {
    isAnimating = jobsByGroup.isNotEmpty()
  }

  fun feedsForGroup(groupId: String, isExpanded: Boolean, liveFeeds: List<Feed>?): List<Feed> {
    if (isExpanded) {
      return liveFeeds ?: cachedFeedsByGroup[groupId].orEmpty()
    }
    return if (groupId in progressByGroup) {
      cachedFeedsByGroup[groupId].orEmpty()
    } else {
      emptyList()
    }
  }

  fun progressOf(groupId: String, isExpanded: Boolean): Float {
    progressByGroup[groupId]?.let {
      return it.value
    }
    return if (isExpanded && groupId in initialExpanded) 1f else 0f
  }

  private fun launchGroupAnimation(
    scope: CoroutineScope,
    groupId: String,
    block: suspend () -> Unit,
  ) {
    jobsByGroup.remove(groupId)?.cancel()
    var job: Job? = null
    job =
      scope.launch {
        try {
          block()
        } finally {
          if (jobsByGroup[groupId] === job) {
            jobsByGroup.remove(groupId)
            updateAnimatingState()
          }
        }
      }
    jobsByGroup[groupId] = job
  }

  fun sync(
    scope: CoroutineScope,
    feedGroups: List<FeedGroup>,
    expandedGroupIds: Set<String>,
    expandedGroupFeeds: Map<String, List<Feed>>,
  ) {
    val activeGroupIds = feedGroups.mapTo(mutableSetOf()) { it.id }
    val activeExpandableIds =
      feedGroups.filter { it.feedIds.isNotEmpty() }.mapTo(mutableSetOf()) { it.id }

    val staleIds = (progressByGroup.keys + cachedFeedsByGroup.keys) - activeGroupIds
    staleIds.forEach { groupId ->
      jobsByGroup.remove(groupId)?.cancel()
      progressByGroup.remove(groupId)
      cachedFeedsByGroup.remove(groupId)
      initialExpanded.remove(groupId)
    }

    val emptiedIds =
      (progressByGroup.keys + cachedFeedsByGroup.keys + initialExpanded).filter { groupId ->
        groupId !in activeExpandableIds
      }
    emptiedIds.forEach { groupId ->
      jobsByGroup.remove(groupId)?.cancel()
      progressByGroup.remove(groupId)
      cachedFeedsByGroup.remove(groupId)
      initialExpanded.remove(groupId)
    }

    expandedGroupIds.forEach { groupId ->
      if (groupId !in activeExpandableIds) return@forEach
      val liveFeeds = expandedGroupFeeds[groupId] ?: return@forEach
      cachedFeedsByGroup[groupId] = liveFeeds

      val existing = progressByGroup[groupId]
      if (existing == null) {
        val startValue = if (groupId in initialExpanded) 1f else 0f
        val animatable = Animatable(startValue)
        progressByGroup[groupId] = animatable
        if (startValue < 1f) {
          launchGroupAnimation(scope, groupId) {
            animatable.animateTo(1f, animationSpec = SidebarExpansionSpring)
          }
        }
      } else if (existing.targetValue != 1f) {
        launchGroupAnimation(scope, groupId) {
          existing.animateTo(1f, animationSpec = SidebarExpansionSpring)
        }
      }
    }

    val collapsingIds =
      (progressByGroup.keys + initialExpanded).filter { groupId ->
        groupId in activeExpandableIds && groupId !in expandedGroupIds
      }
    collapsingIds.forEach { groupId ->
      initialExpanded.remove(groupId)
      val animatable = progressByGroup[groupId] ?: return@forEach
      if (animatable.targetValue != 0f) {
        launchGroupAnimation(scope, groupId) {
          animatable.animateTo(0f, animationSpec = SidebarExpansionSpring)
          if (animatable.value == 0f) {
            progressByGroup.remove(groupId)
            cachedFeedsByGroup.remove(groupId)
          }
        }
      } else if (!animatable.isRunning && animatable.value == 0f) {
        progressByGroup.remove(groupId)
        cachedFeedsByGroup.remove(groupId)
      }
    }

    val hasPendingExpand =
      expandedGroupIds.any { groupId ->
        groupId in activeExpandableIds && groupId !in progressByGroup
      }
    isAnimating = jobsByGroup.isNotEmpty() || hasPendingExpand
  }
}
