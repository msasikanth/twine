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
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.navigation3.runtime.NavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.contains
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import dev.sasikanth.rss.reader.ui.ContentWashDimState
import dev.sasikanth.rss.reader.ui.DefaultWashPushEndAnchor
import dev.sasikanth.rss.reader.ui.DefaultWashPushStartAnchor
import dev.sasikanth.rss.reader.ui.WASH_ENTER_DURATION_MS
import dev.sasikanth.rss.reader.ui.WASH_ENTER_SLIDE_FRACTION
import dev.sasikanth.rss.reader.ui.WASH_EXIT_DURATION_MS
import dev.sasikanth.rss.reader.ui.WASH_EXIT_SLIDE_FRACTION
import dev.sasikanth.rss.reader.ui.WASH_POP_ENTER_SLIDE_FRACTION
import dev.sasikanth.rss.reader.ui.WASH_POP_EXIT_SLIDE_FRACTION
import dev.sasikanth.rss.reader.ui.WashDirection
import dev.sasikanth.rss.reader.ui.WashEnterProgressSpring
import dev.sasikanth.rss.reader.ui.WashExitProgressSpring
import dev.sasikanth.rss.reader.ui.contentWashMask
import dev.sasikanth.rss.reader.ui.screenTransitionSpring
import kotlin.math.roundToInt

internal val TwineWashEnterTransition =
  fadeIn(
    animationSpec = tween(durationMillis = WASH_ENTER_DURATION_MS, easing = FastOutSlowInEasing),
    initialAlpha = 0.99f,
  ) +
    slideInVertically(
      animationSpec = screenTransitionSpring(IntOffset.VisibilityThreshold),
      initialOffsetY = { (it * WASH_ENTER_SLIDE_FRACTION).roundToInt() },
    )

internal val TwineWashExitTransition =
  fadeOut(
    animationSpec = tween(durationMillis = WASH_EXIT_DURATION_MS, easing = FastOutSlowInEasing),
    targetAlpha = 0.99f,
  ) +
    slideOutVertically(
      animationSpec = screenTransitionSpring(IntOffset.VisibilityThreshold),
      targetOffsetY = { -(it * WASH_EXIT_SLIDE_FRACTION).roundToInt() },
    )

internal val TwineWashPopEnterTransition =
  fadeIn(
    animationSpec = tween(durationMillis = WASH_ENTER_DURATION_MS, easing = FastOutSlowInEasing),
    initialAlpha = 0.99f,
  ) +
    slideInVertically(
      animationSpec = screenTransitionSpring(IntOffset.VisibilityThreshold),
      initialOffsetY = { -(it * WASH_POP_ENTER_SLIDE_FRACTION).roundToInt() },
    )

internal val TwineWashPopExitTransition =
  fadeOut(
    animationSpec = tween(durationMillis = WASH_EXIT_DURATION_MS, easing = FastOutSlowInEasing),
    targetAlpha = 0.99f,
  ) +
    slideOutVertically(
      animationSpec = screenTransitionSpring(IntOffset.VisibilityThreshold),
      targetOffsetY = { (it * WASH_POP_EXIT_SLIDE_FRACTION).roundToInt() },
    )

internal fun twineWashTransitionSpec(): ContentTransform =
  TwineWashEnterTransition togetherWith TwineWashExitTransition

internal fun twineWashPopTransitionSpec(): ContentTransform =
  TwineWashPopEnterTransition togetherWith TwineWashPopExitTransition

internal fun twineWashPredictivePopTransitionSpec(): ContentTransform =
  TwineWashPopEnterTransition togetherWith TwineWashPopExitTransition

internal fun Any.matchesNavContentKey(key: NavKey): Boolean {
  val actual = toString()
  val expected = key.toString()
  return actual == expected || actual.startsWith("$expected:") || actual.startsWith("($expected, ")
}

internal fun Any.matchesNavContentKeyPrefix(prefix: String): Boolean {
  val actual = toString()
  return actual.startsWith(prefix) || actual.startsWith("($prefix")
}

@Composable
internal fun rememberContentWashNavDecorator(
  backStackSize: Int,
  washStartAnchorProvider: () -> Offset = { DefaultWashPushStartAnchor },
  washEndAnchorProvider: () -> Offset = { DefaultWashPushEndAnchor },
  washDimState: ContentWashDimState? = null,
  onEntryTransitionWeight: ((contentKey: String, weight: Float) -> Unit)? = null,
): NavEntryDecorator<NavKey> {
  val latestWeightCallback = rememberUpdatedState(onEntryTransitionWeight)
  val latestStartAnchor = rememberUpdatedState(washStartAnchorProvider)
  val latestEndAnchor = rememberUpdatedState(washEndAnchorProvider)
  val latestWashDimState = rememberUpdatedState(washDimState)
  val lastStackSizeState = remember { mutableIntStateOf(backStackSize) }
  val isPoppingState = remember { mutableStateOf(false) }
  if (backStackSize != lastStackSizeState.intValue) {
    isPoppingState.value = backStackSize < lastStackSizeState.intValue
    lastStackSizeState.intValue = backStackSize
  }
  val latestIsPopping = rememberUpdatedState(isPoppingState.value)

  return remember {
    NavEntryDecorator { entry ->
      val contentKey = entry.contentKey.toString()
      val isBottomSheet = BottomSheetSceneStrategy.Companion.BottomSheetKey in entry.metadata
      if (isBottomSheet || contentKey.matchesNavContentKeyPrefix("ImageViewer(")) {
        entry.Content()
        return@NavEntryDecorator
      }

      val transition = LocalNavAnimatedContentScope.current.transition
      val washProgressState =
        transition.animateFloat(
          transitionSpec = {
            if (targetState == EnterExitState.Visible) {
              WashEnterProgressSpring
            } else {
              WashExitProgressSpring
            }
          },
          label = "contentWashProgress",
        ) { state ->
          if (state == EnterExitState.Visible) 0f else 1f
        }

      val washDirection =
        if (transition.targetState == EnterExitState.Visible) {
          WashDirection.Reveal
        } else {
          WashDirection.Dissolve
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

      val entryStartAnchorProvider = remember {
        {
          if (latestIsPopping.value) {
            latestEndAnchor.value()
          } else {
            latestStartAnchor.value()
          }
        }
      }
      val entryEndAnchorProvider = remember {
        {
          if (latestIsPopping.value) {
            latestStartAnchor.value()
          } else {
            latestEndAnchor.value()
          }
        }
      }
      val entrySlideFractionProvider =
        remember(washDirection) {
          {
            val isPopping = latestIsPopping.value
            when {
              washDirection == WashDirection.Reveal && !isPopping -> WASH_ENTER_SLIDE_FRACTION
              washDirection == WashDirection.Dissolve && !isPopping -> WASH_EXIT_SLIDE_FRACTION
              washDirection == WashDirection.Reveal && isPopping -> WASH_POP_ENTER_SLIDE_FRACTION
              else -> WASH_POP_EXIT_SLIDE_FRACTION
            }
          }
        }
      val entrySlideSignProvider =
        remember(washDirection) {
          {
            val isPopping = latestIsPopping.value
            when {
              washDirection == WashDirection.Reveal && !isPopping -> 1f
              washDirection == WashDirection.Dissolve && !isPopping -> -1f
              washDirection == WashDirection.Reveal && isPopping -> -1f
              else -> 1f
            }
          }
        }

      val currentWashDimState = latestWashDimState.value
      DisposableEffect(contentKey, washDirection, currentWashDimState) {
        if (currentWashDimState != null && washDirection == WashDirection.Reveal) {
          currentWashDimState.bind(
            contentKey = contentKey,
            progressProvider = { 1f - washProgressState.value },
            startAnchorProvider = entryStartAnchorProvider,
            endAnchorProvider = entryEndAnchorProvider,
            slideFractionProvider = entrySlideFractionProvider,
          )
        }
        onDispose { currentWashDimState?.unbind(contentKey) }
      }

      Box(
        modifier =
          Modifier.fillMaxSize()
            .contentWashMask(
              progressProvider = { washProgressState.value },
              directionProvider = { washDirection },
              startAnchorProvider = entryStartAnchorProvider,
              endAnchorProvider = entryEndAnchorProvider,
              slideFractionProvider = entrySlideFractionProvider,
              slideSignProvider = entrySlideSignProvider,
            )
      ) {
        entry.Content()
      }
    }
  }
}
