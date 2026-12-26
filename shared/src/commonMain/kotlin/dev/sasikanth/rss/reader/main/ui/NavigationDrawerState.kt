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

package dev.sasikanth.rss.reader.main.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import dev.sasikanth.rss.reader.app.InlineNavRailWidth
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.feeds.FeedsEvent
import dev.sasikanth.rss.reader.ui.SidebarExpansionSpring
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
internal fun rememberDrawerMoreExpansionMotionState(
  effectiveMoreExpanded: Boolean,
  hasHiddenItems: Boolean,
  isDrawerVisible: Boolean,
): DrawerMoreExpansionMotionState {
  val state = remember { DrawerMoreExpansionMotionState() }
  val animationScope = rememberCoroutineScope()

  LaunchedEffect(effectiveMoreExpanded, hasHiddenItems, isDrawerVisible) {
    state.sync(
      scope = animationScope,
      effectiveMoreExpanded = effectiveMoreExpanded,
      hasHiddenItems = hasHiddenItems,
      isDrawerVisible = isDrawerVisible,
    )
  }

  return state
}

internal val NavigationItemShape = SmoothRoundedCornerShape(16.dp)
internal val SelectedSourceColorShape = SmoothRoundedCornerShape(12.dp)
internal val SourceIconShape = SmoothRoundedCornerShape(8.dp)
internal val SearchBarShape = RoundedCornerShape(50)
internal val InlineNavToggleButtonSize = 40.dp
internal val InlineNavToggleHeaderHeight = 64.dp
internal val InlineNavToggleButtonTopPadding = 12.dp
internal val InlineNavToggleButtonStartPadding =
  (InlineNavRailWidth - InlineNavToggleButtonSize) / 2

internal data class InlineNavigationTransitionAlphas(
  val collapsedAlpha: Float,
  val expandedSurfaceAlpha: Float,
  val expandedContentAlpha: Float,
)

internal fun inlineNavigationTransitionAlphas(progress: Float): InlineNavigationTransitionAlphas {
  val p = progress.coerceIn(0f, 1f)
  return InlineNavigationTransitionAlphas(
    collapsedAlpha = 1f - smoothStep(edge0 = 0f, edge1 = 0.28f, x = p),
    expandedSurfaceAlpha = smoothStep(edge0 = 0.04f, edge1 = 0.40f, x = p),
    expandedContentAlpha = smoothStep(edge0 = 0.20f, edge1 = 0.82f, x = p),
  )
}

private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
  val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
  return t * t * (3f - 2f * t)
}

internal fun shouldIncludeHiddenDrawerSlots(
  effectiveMoreExpanded: Boolean,
  hasVisibleExpansionProgress: Boolean,
): Boolean = effectiveMoreExpanded || hasVisibleExpansionProgress

internal fun hiddenDrawerSlotRevealProgress(
  isHiddenSlot: Boolean,
  isDraggingItem: Boolean,
  expansionProgress: Float,
): Float = if (!isHiddenSlot || isDraggingItem) 1f else expansionProgress.coerceIn(0f, 1f)

internal fun isDrawerDestinationInteractive(
  isHiddenSlot: Boolean,
  effectiveMoreExpanded: Boolean,
): Boolean = !isHiddenSlot || effectiveMoreExpanded

internal fun isDrawerMoreExpansionAnimating(
  hasHiddenItems: Boolean,
  effectiveMoreExpanded: Boolean,
  isAtTargetProgress: Boolean,
  isAnimationRunning: Boolean,
  isMoreBoundaryAnimating: Boolean = false,
): Boolean =
  isMoreBoundaryAnimating || (hasHiddenItems && (isAnimationRunning || !isAtTargetProgress))

@Stable
internal class DrawerMoreExpansionMotionState(initialExpanded: Boolean = false) {
  private val animatable = Animatable(if (initialExpanded) 1f else 0f)
  private var animationJob: Job? = null

  var isAnimating by mutableStateOf(false)
    private set

  val progress: Float
    get() = animatable.value

  val hasVisibleProgress: Boolean by derivedStateOf { animatable.value > 0f }

  val isAtExpanded: Boolean by derivedStateOf { animatable.value == 1f }

  val isAtCollapsed: Boolean by derivedStateOf { animatable.value == 0f }

  fun sync(
    scope: CoroutineScope,
    effectiveMoreExpanded: Boolean,
    hasHiddenItems: Boolean,
    isDrawerVisible: Boolean,
  ) {
    animationJob?.cancel()
    animationJob = null

    val target = if (effectiveMoreExpanded) 1f else 0f
    if (!isDrawerVisible) {
      isAnimating = false
      if (animatable.value != 0f) {
        var job: Job? = null
        job =
          scope.launch {
            try {
              animatable.snapTo(0f)
            } finally {
              if (animationJob === job) {
                animationJob = null
              }
            }
          }
        animationJob = job
      }
      return
    }

    if (!hasHiddenItems) {
      isAnimating = false
      if (animatable.value != target) {
        var job: Job? = null
        job =
          scope.launch {
            try {
              animatable.snapTo(target)
            } finally {
              if (animationJob === job) {
                animationJob = null
              }
            }
          }
        animationJob = job
      }
      return
    }

    if (animatable.value == target && !animatable.isRunning) {
      isAnimating = false
      return
    }

    isAnimating = true
    var job: Job? = null
    job =
      scope.launch {
        try {
          animatable.animateTo(target, animationSpec = SidebarExpansionSpring)
        } finally {
          if (animationJob === job) {
            animationJob = null
            isAnimating = false
          }
        }
      }
    animationJob = job
  }
}

internal fun activeDrawerSource(
  selectedDestination: MainDestination,
  activeSource: Source?,
): Source? = if (selectedDestination == MainDestination.Home) activeSource else null

internal sealed interface DrawerSelectionAction {
  data object ClearActiveSource : DrawerSelectionAction

  data class SelectSource(val source: Source) : DrawerSelectionAction

  data class Navigate(val destination: MainDestination) : DrawerSelectionAction
}

internal fun resolveDrawerDestinationClick(
  destination: MainDestination,
  selectedDestination: MainDestination,
): List<DrawerSelectionAction> = buildList {
  if (destination == MainDestination.Home) {
    add(DrawerSelectionAction.ClearActiveSource)
  }
  if (destination != selectedDestination) {
    add(DrawerSelectionAction.Navigate(destination))
  }
}

internal fun resolveDrawerSourceClick(
  source: Source,
  selectedDestination: MainDestination,
  activeSource: Source?,
): List<DrawerSelectionAction> {
  val isSourceActiveOnHome =
    selectedDestination == MainDestination.Home && activeSource?.id == source.id
  return if (isSourceActiveOnHome) {
    listOf(DrawerSelectionAction.ClearActiveSource)
  } else {
    buildList {
      add(DrawerSelectionAction.SelectSource(source))
      if (selectedDestination != MainDestination.Home) {
        add(DrawerSelectionAction.Navigate(MainDestination.Home))
      }
    }
  }
}

internal fun handleDrawerActions(
  actions: List<DrawerSelectionAction>,
  dispatch: (FeedsEvent) -> Unit,
  onDestinationSelected: (MainDestination) -> Unit,
  dismissOnSelection: Boolean,
  closeDrawer: () -> Unit,
) {
  actions.forEach { action ->
    when (action) {
      DrawerSelectionAction.ClearActiveSource -> dispatch(FeedsEvent.OnHomeSelected)
      is DrawerSelectionAction.SelectSource -> dispatch(FeedsEvent.OnSourceClick(action.source))
      is DrawerSelectionAction.Navigate -> onDestinationSelected(action.destination)
    }
  }
  if (dismissOnSelection) {
    closeDrawer()
  }
}

internal data class DrawerRestoreSnapshot(
  val itemCount: Int,
  val refreshState: LoadState,
  val isInSearchMode: Boolean,
)
