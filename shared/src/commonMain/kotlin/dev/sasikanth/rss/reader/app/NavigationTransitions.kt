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
 */
package dev.sasikanth.rss.reader.app

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.contains
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import dev.sasikanth.rss.reader.ui.WASH_ENTER_DURATION_MS
import dev.sasikanth.rss.reader.ui.WASH_EXIT_DURATION_MS
import dev.sasikanth.rss.reader.ui.WashDirection
import dev.sasikanth.rss.reader.ui.contentWashMask

internal val TwineWashEnterTransition =
  fadeIn(
    animationSpec = tween(durationMillis = WASH_ENTER_DURATION_MS, easing = FastOutSlowInEasing),
    initialAlpha = 0.99f,
  )

internal val TwineWashExitTransition =
  fadeOut(
    animationSpec = tween(durationMillis = WASH_EXIT_DURATION_MS, easing = FastOutSlowInEasing),
    targetAlpha = 0.99f,
  )

internal fun twineWashTransitionSpec(): ContentTransform =
  TwineWashEnterTransition togetherWith TwineWashExitTransition

internal fun twineWashPopTransitionSpec(): ContentTransform =
  TwineWashEnterTransition togetherWith TwineWashExitTransition

internal fun twineWashPredictivePopTransitionSpec(): ContentTransform =
  TwineWashEnterTransition togetherWith TwineWashExitTransition

@Composable
internal fun rememberContentWashNavDecorator(
  onEntryTransitionWeight: ((contentKey: String, weight: Float) -> Unit)? = null
): NavEntryDecorator<NavKey> {
  val latestWeightCallback = rememberUpdatedState(onEntryTransitionWeight)

  return remember {
    NavEntryDecorator { entry ->
      val contentKey = entry.contentKey.toString()
      val isBottomSheet = BottomSheetSceneStrategy.Companion.BottomSheetKey in entry.metadata
      if (isBottomSheet || contentKey.startsWith("ImageViewer(")) {
        entry.Content()
        return@NavEntryDecorator
      }

      val transition = LocalNavAnimatedContentScope.current.transition
      val washProgressState =
        transition.animateFloat(
          transitionSpec = {
            if (targetState == EnterExitState.Visible) {
              tween(durationMillis = WASH_ENTER_DURATION_MS, easing = FastOutSlowInEasing)
            } else {
              tween(durationMillis = WASH_EXIT_DURATION_MS, easing = FastOutSlowInEasing)
            }
          },
          label = "contentWashProgress",
        ) { state ->
          if (state == EnterExitState.Visible) 0f else 1f
        }

      val washDirection =
        if (transition.targetState == EnterExitState.Visible) {
          WashDirection.RevealTopToBottom
        } else {
          WashDirection.DissolveTopToBottom
        }

      val callback = latestWeightCallback.value
      if (callback != null) {
        LaunchedEffect(contentKey) {
          snapshotFlow { 1f - washProgressState.value }
            .collect { weight -> latestWeightCallback.value?.invoke(contentKey, weight) }
        }
        DisposableEffect(contentKey) {
          onDispose { latestWeightCallback.value?.invoke(contentKey, 0f) }
        }
      }

      Box(
        modifier =
          Modifier.fillMaxSize()
            .contentWashMask(
              progressProvider = { washProgressState.value },
              directionProvider = { washDirection },
            )
      ) {
        entry.Content()
      }
    }
  }
}
