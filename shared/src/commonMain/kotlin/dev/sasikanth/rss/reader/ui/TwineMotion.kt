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

package dev.sasikanth.rss.reader.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal const val FLOATING_QUICK_DAMPING = 0.85f
internal const val FLOATING_QUICK_STIFFNESS = 800f
internal const val FLOATING_SPATIAL_DAMPING = 0.90f
internal const val FLOATING_SPATIAL_STIFFNESS = 420f
internal const val SCREEN_TRANSITION_DAMPING = 0.94f
internal const val SCREEN_TRANSITION_STIFFNESS = 220f
internal val LightEntranceOffset = 12.dp
internal val FloatingEnterEffectSpec: FiniteAnimationSpec<Float> =
  tween(durationMillis = 180, easing = FastOutSlowInEasing)
internal val FloatingExitEffectSpec: FiniteAnimationSpec<Float> =
  tween(durationMillis = 120, easing = FastOutSlowInEasing)
internal val PostItemReadAlphaSpec: FiniteAnimationSpec<Float> =
  spring(dampingRatio = 1f, stiffness = 1400f)
internal val PostItemHighlightAlphaSpec: FiniteAnimationSpec<Float> =
  spring(dampingRatio = 1f, stiffness = 1400f)
internal val PostItemUnreadDotSpec: SpringSpec<Float> =
  floatingQuickSpring(visibilityThreshold = 0.001f)
internal val PostItemBookmarkScaleSpec: SpringSpec<Float> =
  floatingQuickSpring(visibilityThreshold = 0.001f)
internal val PostItemCollapseSpring: SpringSpec<Float> =
  floatingSpatialSpring(visibilityThreshold = 0.001f)
internal val PostListStructuralCrossfadeSpec: FiniteAnimationSpec<Float> =
  tween(durationMillis = 135, easing = FastOutSlowInEasing)
internal const val POST_ITEM_EXIT_READ_BEAT_MS = 60L
internal const val POST_ITEM_BATCH_STAGGER_MS = 15L
internal const val POST_ITEM_BATCH_MAX_STAGGER_MS = 75L
internal val SidebarExpansionSpring: SpringSpec<Float> =
  spring(dampingRatio = 0.92f, stiffness = 320f, visibilityThreshold = 0.001f)

internal fun postItemCollapseAlpha(heightFraction: Float): Float {
  val clamped = heightFraction.coerceIn(0f, 1f)
  return ((clamped - 0.55f) / 0.45f).coerceIn(0f, 1f)
}

internal fun Modifier.postItemCollapse(
  minHeightPx: Int = 0,
  progressProvider: () -> Float,
): Modifier =
  this.graphicsLayer {
      val progress = progressProvider().coerceIn(0f, 1f)
      if (progress < 0.999f) {
        clip = true
        alpha = postItemCollapseAlpha(progress)
      } else {
        clip = false
        alpha = 1f
      }
    }
    .layout { measurable, constraints ->
      val placeable = measurable.measure(constraints)
      val progress = progressProvider().coerceIn(0f, 1f)
      if (progress >= 0.999f) {
        layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
      } else {
        val targetMinHeight = minHeightPx.coerceIn(0, placeable.height)
        val collapsibleHeight = placeable.height - targetMinHeight
        val height =
          (targetMinHeight + collapsibleHeight * progress)
            .roundToInt()
            .coerceAtLeast(targetMinHeight)
        val offsetY = -(collapsibleHeight * (1f - progress) * 0.12f).roundToInt()
        layout(placeable.width, height) { placeable.placeRelative(0, offsetY) }
      }
    }

internal fun Modifier.sidebarChildReveal(progressProvider: () -> Float): Modifier =
  this.graphicsLayer {
      val progress = progressProvider().coerceIn(0f, 1f)
      clip = progress < 0.999f
      alpha = progress
    }
    .layout { measurable, constraints ->
      val placeable = measurable.measure(constraints)
      val progress = progressProvider().coerceIn(0f, 1f)
      val height = (placeable.height * progress).roundToInt()
      layout(placeable.width, height) { placeable.placeRelative(0, height - placeable.height) }
    }

internal fun <T> floatingSpatialSpring(visibilityThreshold: T? = null): SpringSpec<T> =
  spring(
    dampingRatio = FLOATING_SPATIAL_DAMPING,
    stiffness = FLOATING_SPATIAL_STIFFNESS,
    visibilityThreshold = visibilityThreshold,
  )

internal fun <T> floatingQuickSpring(visibilityThreshold: T? = null): SpringSpec<T> =
  spring(
    dampingRatio = FLOATING_QUICK_DAMPING,
    stiffness = FLOATING_QUICK_STIFFNESS,
    visibilityThreshold = visibilityThreshold,
  )

internal fun <T> screenTransitionSpring(visibilityThreshold: T? = null): SpringSpec<T> =
  spring(
    dampingRatio = SCREEN_TRANSITION_DAMPING,
    stiffness = SCREEN_TRANSITION_STIFFNESS,
    visibilityThreshold = visibilityThreshold,
  )

internal val SharedElementCrossfadeEnterSpec: FiniteAnimationSpec<Float> =
  tween(durationMillis = 260, easing = FastOutSlowInEasing)
internal val SharedElementCrossfadeExitSpec: FiniteAnimationSpec<Float> =
  tween(durationMillis = 200, easing = FastOutSlowInEasing)

internal fun lightEnterVertical(offsetFraction: Float = 0.25f): EnterTransition =
  slideInVertically(
    animationSpec = floatingSpatialSpring(IntOffset.VisibilityThreshold),
    initialOffsetY = { (it * offsetFraction).roundToInt() },
  ) + fadeIn(animationSpec = FloatingEnterEffectSpec)

internal fun lightExitVertical(offsetFraction: Float = 0.25f): ExitTransition =
  slideOutVertically(
    animationSpec = floatingSpatialSpring(IntOffset.VisibilityThreshold),
    targetOffsetY = { (it * offsetFraction).roundToInt() },
  ) + fadeOut(animationSpec = FloatingExitEffectSpec)

internal val SharedImageBoundsTransform = BoundsTransform { _, _ ->
  screenTransitionSpring(Rect.VisibilityThreshold)
}
internal val SharedImageCornerRadiusSpec: FiniteAnimationSpec<Dp> =
  screenTransitionSpring(Dp.VisibilityThreshold)
internal val SharedFloatingSurfaceBoundsTransform = BoundsTransform { _, _ ->
  screenTransitionSpring(Rect.VisibilityThreshold)
}
internal val TwineImageViewerBoundsTransform = BoundsTransform { _, _ ->
  screenTransitionSpring(Rect.VisibilityThreshold)
}
internal val TwineImageViewerCornerRadiusSpec: FiniteAnimationSpec<Dp> =
  screenTransitionSpring(Dp.VisibilityThreshold)

@Immutable
internal object TwineMotionScheme : MotionScheme {
  private val fastSpatial = floatingQuickSpring<Any>()
  private val defaultSpatial = floatingSpatialSpring<Any>()
  private val slowSpatial = screenTransitionSpring<Any>()
  private val fastEffects = spring<Any>(dampingRatio = 1f, stiffness = 3200f)
  private val defaultEffects = spring<Any>(dampingRatio = 1f, stiffness = 1400f)
  private val slowEffects = spring<Any>(dampingRatio = 1f, stiffness = 600f)

  @Suppress("UNCHECKED_CAST")
  override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> =
    defaultSpatial as FiniteAnimationSpec<T>

  @Suppress("UNCHECKED_CAST")
  override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = fastSpatial as FiniteAnimationSpec<T>

  @Suppress("UNCHECKED_CAST")
  override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = slowSpatial as FiniteAnimationSpec<T>

  @Suppress("UNCHECKED_CAST")
  override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> =
    defaultEffects as FiniteAnimationSpec<T>

  @Suppress("UNCHECKED_CAST")
  override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = fastEffects as FiniteAnimationSpec<T>

  @Suppress("UNCHECKED_CAST")
  override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = slowEffects as FiniteAnimationSpec<T>
}

internal const val DRAWER_OPEN_STIFFNESS = 750f
internal const val DRAWER_CLOSE_STIFFNESS = 3200f
internal const val DRAWER_PIXEL_VISIBILITY_THRESHOLD = 1f

@Immutable
internal object TwineDrawerMotionScheme : MotionScheme {
  private val drawerOpenSpatial =
    spring<Float>(
      dampingRatio = 1f,
      stiffness = DRAWER_OPEN_STIFFNESS,
      visibilityThreshold = DRAWER_PIXEL_VISIBILITY_THRESHOLD,
    )
  private val drawerCloseEffects =
    spring<Float>(
      dampingRatio = 1f,
      stiffness = DRAWER_CLOSE_STIFFNESS,
      visibilityThreshold = DRAWER_PIXEL_VISIBILITY_THRESHOLD,
    )

  @Suppress("UNCHECKED_CAST")
  override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> =
    drawerOpenSpatial as FiniteAnimationSpec<T>

  override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = TwineMotionScheme.fastSpatialSpec()

  override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = TwineMotionScheme.slowSpatialSpec()

  override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> =
    TwineMotionScheme.defaultEffectsSpec()

  @Suppress("UNCHECKED_CAST")
  override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> =
    drawerCloseEffects as FiniteAnimationSpec<T>

  override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = TwineMotionScheme.slowEffectsSpec()
}

internal const val SHEET_OPEN_STIFFNESS = 800f
internal const val SHEET_CLOSE_STIFFNESS = 3200f
internal const val SHEET_PIXEL_VISIBILITY_THRESHOLD = 1f

@Immutable
internal object TwineSheetMotionScheme : MotionScheme {
  private val sheetOpenSpatial =
    spring<Float>(
      dampingRatio = 1f,
      stiffness = SHEET_OPEN_STIFFNESS,
      visibilityThreshold = SHEET_PIXEL_VISIBILITY_THRESHOLD,
    )
  private val sheetCloseEffects =
    spring<Float>(
      dampingRatio = 1f,
      stiffness = SHEET_CLOSE_STIFFNESS,
      visibilityThreshold = SHEET_PIXEL_VISIBILITY_THRESHOLD,
    )

  @Suppress("UNCHECKED_CAST")
  override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> =
    sheetOpenSpatial as FiniteAnimationSpec<T>

  override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = TwineMotionScheme.fastSpatialSpec()

  override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = TwineMotionScheme.slowSpatialSpec()

  override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> =
    TwineMotionScheme.defaultEffectsSpec()

  @Suppress("UNCHECKED_CAST")
  override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> =
    sheetCloseEffects as FiniteAnimationSpec<T>

  override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = TwineMotionScheme.slowEffectsSpec()
}

internal fun <S> AnimatedContentTransitionScope<S>.horizontalStepTransform(
  forward: Boolean,
  isRtl: Boolean = false,
): ContentTransform {
  val dir = (if (forward) 1 else -1) * (if (isRtl) -1 else 1)
  val enter =
    slideInHorizontally(
      animationSpec = floatingSpatialSpring(IntOffset.VisibilityThreshold),
      initialOffsetX = { (it * 0.28f * dir).roundToInt() },
    ) +
      fadeIn(
        animationSpec = tween(durationMillis = 200, delayMillis = 40, easing = FastOutSlowInEasing)
      )
  val exit =
    slideOutHorizontally(
      animationSpec = floatingSpatialSpring(IntOffset.VisibilityThreshold),
      targetOffsetX = { (-it * 0.22f * dir).roundToInt() },
    ) + fadeOut(animationSpec = tween(durationMillis = 110, easing = FastOutSlowInEasing))

  return enter togetherWith
    exit using
    SizeTransform(clip = true) { _, _ -> floatingSpatialSpring(IntSize.VisibilityThreshold) }
}
