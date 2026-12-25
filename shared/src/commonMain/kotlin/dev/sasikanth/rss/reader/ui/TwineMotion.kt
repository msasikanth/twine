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
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.shaders.rememberFloatingSurfaceShadowProvider
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

internal const val FLOATING_QUICK_DAMPING = 0.85f
internal const val FLOATING_QUICK_STIFFNESS = 800f
internal const val FLOATING_SPATIAL_DAMPING = 0.90f
internal const val FLOATING_SPATIAL_STIFFNESS = 420f
internal const val SCREEN_TRANSITION_DAMPING = 0.94f
internal const val SCREEN_TRANSITION_STIFFNESS = 220f

internal const val WASH_ENTER_DURATION_MS = 520
internal const val WASH_EXIT_DURATION_MS = 440
internal const val WASH_FEATHER_FRACTION = 0.30f
internal const val WASH_DIM_ALPHA_LIGHT = 0.32f
internal const val WASH_DIM_ALPHA_DARK = 0.48f
internal const val WASH_DIM_RAMP_IN_PROGRESS = 0.05f
internal const val WASH_DIM_RAMP_OUT_PROGRESS = 0.20f
internal const val WASH_ENTER_PROGRESS_STIFFNESS = 150f
internal const val WASH_EXIT_PROGRESS_STIFFNESS = 185f
internal const val WASH_ENTER_SLIDE_FRACTION = 0.11f
internal const val WASH_EXIT_SLIDE_FRACTION = 0.08f
internal const val WASH_POP_ENTER_SLIDE_FRACTION = 0.08f
internal const val WASH_POP_EXIT_SLIDE_FRACTION = 0.11f

internal val DefaultWashPushStartAnchor = Offset(0.5f, 0.72f)
internal val DefaultWashPushEndAnchor = Offset(0.5f, 0.24f)

private const val WASH_QUANTIZATION_STEPS = 120
private const val WASH_BAND_STOPS = 8
private const val EDGE_FADE_STOPS = 12

internal val LightEntranceOffset = 12.dp

internal val FloatingEnterEffectSpec: FiniteAnimationSpec<Float> =
  tween(durationMillis = 180, easing = FastOutSlowInEasing)

internal val FloatingExitEffectSpec: FiniteAnimationSpec<Float> =
  tween(durationMillis = 120, easing = FastOutSlowInEasing)

internal val SidebarExpansionSpring: SpringSpec<Float> =
  spring(dampingRatio = 0.92f, stiffness = 320f, visibilityThreshold = 0.001f)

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

internal val WashEnterProgressSpring: SpringSpec<Float> =
  spring(dampingRatio = 1f, stiffness = WASH_ENTER_PROGRESS_STIFFNESS, visibilityThreshold = 0.002f)

internal val WashExitProgressSpring: SpringSpec<Float> =
  spring(dampingRatio = 1f, stiffness = WASH_EXIT_PROGRESS_STIFFNESS, visibilityThreshold = 0.002f)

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

internal fun Modifier.floatingBorderOuterShadow(
  shape: Shape,
  isDarkTheme: Boolean,
  colorProvider: () -> Color,
): Modifier =
  if (isDarkTheme) {
    this
  } else {
    this.dropShadow(shape = shape) {
      color = colorProvider()
      offset = Offset.Zero
      radius = 0f
      spread = 1.dp.toPx()
    }
  }

internal fun Modifier.floatingBorderInnerShadow(
  shape: Shape,
  isDarkTheme: Boolean,
  colorProvider: () -> Color,
): Modifier =
  if (isDarkTheme) {
    this.innerShadow(shape = shape) {
      color = colorProvider()
      offset = Offset.Zero
      radius = 0f
      spread = 1.dp.toPx()
    }
  } else {
    this
  }

@Composable
internal fun Modifier.floatingSurfaceDropShadow(
  shape: Shape,
  isDarkTheme: Boolean,
  alphaProvider: () -> Float = { 1f },
): Modifier {
  val cornerShape = shape as? CornerBasedShape
  val isUniformRoundedShape =
    cornerShape != null &&
      cornerShape.topStart == cornerShape.topEnd &&
      cornerShape.topStart == cornerShape.bottomEnd &&
      cornerShape.topStart == cornerShape.bottomStart
  val shadowProvider = if (isUniformRoundedShape) rememberFloatingSurfaceShadowProvider() else null
  if (shadowProvider == null || cornerShape == null || !isUniformRoundedShape) {
    return this.dropShadow(shape = shape) {
        val a = alphaProvider().coerceIn(0f, 1f)
        color = Color.Black.copy(alpha = (if (isDarkTheme) 0.50f else 0.24f) * a)
        offset = Offset(0f, 10.dp.toPx())
        radius = 22.dp.toPx()
        spread = 0f
      }
      .dropShadow(shape = shape) {
        val a = alphaProvider().coerceIn(0f, 1f)
        color = Color.Black.copy(alpha = (if (isDarkTheme) 0.28f else 0.10f) * a)
        offset = Offset(0f, 3.dp.toPx())
        radius = 6.dp.toPx()
        spread = 0f
      }
  }

  val brushCache = remember { FloatingShadowBrushCache() }
  return this.drawBehind {
    val a = alphaProvider().coerceIn(0f, 1f)
    if (a <= 0.001f || size.width <= 0f || size.height <= 0f) return@drawBehind

    val cornerRadius =
      cornerShape.topStart.toPx(size, this).coerceIn(0f, minOf(size.width, size.height) * 0.5f)
    val offset1Y = 10.dp.toPx()
    val sigma1 = 22.dp.toPx() * 0.5f
    val alpha1 = (if (isDarkTheme) 0.50f else 0.24f) * a
    val offset2Y = 3.dp.toPx()
    val sigma2 = 6.dp.toPx() * 0.5f
    val alpha2 = (if (isDarkTheme) 0.28f else 0.10f) * a

    val padX = ceil(sigma1 * 3f)
    val padTop = ceil(sigma1 * 3f)
    val padBottom = ceil(sigma1 * 3f + offset1Y)

    val brush =
      brushCache.getOrCreate(
        width = size.width,
        height = size.height,
        cornerRadius = cornerRadius,
        density = density,
        alpha = a,
        isDarkTheme = isDarkTheme,
      ) {
        shadowProvider.createBrush(
          rectMinX = padX,
          rectMinY = padTop,
          rectMaxX = padX + size.width,
          rectMaxY = padTop + size.height,
          cornerRadius = cornerRadius,
          offset1X = 0f,
          offset1Y = offset1Y,
          sigma1 = sigma1,
          alpha1 = alpha1,
          offset2X = 0f,
          offset2Y = offset2Y,
          sigma2 = sigma2,
          alpha2 = alpha2,
        )
      } ?: return@drawBehind

    translate(left = -padX, top = -padTop) {
      drawRect(
        brush = brush,
        topLeft = Offset.Zero,
        size = Size(size.width + padX * 2f, size.height + padTop + padBottom),
      )
    }
  }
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

internal enum class WashDirection {
  Dissolve,
  Reveal,
}

@Immutable
internal data class RadialWashMaskParams(
  val center: Offset,
  val leadRadius: Float,
  val coreRadius: Float,
  val feather: Float,
)

internal fun computeRadialWashMaskParams(
  transitionProgress: Float,
  startAnchor: Offset,
  endAnchor: Offset,
  size: Size,
  slideMarginPx: Float = 0f,
  featherFraction: Float = WASH_FEATHER_FRACTION,
): RadialWashMaskParams {
  val u = transitionProgress.coerceIn(0f, 1f)
  val c0 =
    Offset(
      x = startAnchor.x.coerceIn(0f, 1f) * size.width,
      y = startAnchor.y.coerceIn(0f, 1f) * size.height,
    )
  val c1 =
    Offset(
      x = endAnchor.x.coerceIn(0f, 1f) * size.width,
      y = endAnchor.y.coerceIn(0f, 1f) * size.height,
    )
  val center = Offset(x = c0.x + (c1.x - c0.x) * u, y = c0.y + (c1.y - c0.y) * u)
  val travelDistance = (c1 - c0).getDistance()
  val maxCornerDistance =
    maxOf(
      (c1 - Offset(0f, 0f)).getDistance(),
      (c1 - Offset(size.width, 0f)).getDistance(),
      (c1 - Offset(0f, size.height)).getDistance(),
      (c1 - Offset(size.width, size.height)).getDistance(),
    )
  val feather =
    (maxOf(size.width, size.height) * featherFraction.coerceAtLeast(0.01f)).coerceAtLeast(1f)
  val maxLeadRadius =
    maxOf(maxCornerDistance, travelDistance) + slideMarginPx.coerceAtLeast(0f) + feather
  val leadRadius = u * maxLeadRadius
  val coreRadius = leadRadius - feather
  return RadialWashMaskParams(
    center = center,
    leadRadius = leadRadius,
    coreRadius = coreRadius,
    feather = feather,
  )
}

internal fun sampleRadialWashAlpha(
  point: Offset,
  params: RadialWashMaskParams,
  direction: WashDirection,
): Float {
  if (params.leadRadius <= 0.001f) {
    return when (direction) {
      WashDirection.Dissolve -> 1f
      WashDirection.Reveal -> 0f
    }
  }
  val distance = (point - params.center).getDistance()
  val normalized = ((params.leadRadius - distance) / params.feather).coerceIn(0f, 1f)
  val eased = quinticSmootherStep(normalized)
  return when (direction) {
    WashDirection.Dissolve -> 1f - eased
    WashDirection.Reveal -> eased
  }
}

internal fun sampleRadialWashDimAlpha(
  point: Offset,
  params: RadialWashMaskParams,
  transitionProgress: Float,
  peakDimAlpha: Float,
  rampProgress: Float = WASH_DIM_RAMP_IN_PROGRESS,
): Float {
  val u = transitionProgress.coerceIn(0f, 1f)
  if (u <= 0.001f || u >= 0.999f || peakDimAlpha <= 0f) return 0f
  val ramp = quinticSmootherStep((u / rampProgress.coerceAtLeast(0.001f)).coerceIn(0f, 1f))
  return peakDimAlpha * ramp * sampleRadialWashAlpha(point, params, WashDirection.Dissolve)
}

@Stable
internal class ContentWashDimState {
  private var activeKey: String? = null

  var progressProvider by mutableStateOf<(() -> Float)?>(null)
    private set

  var startAnchorProvider by mutableStateOf<() -> Offset>({ DefaultWashPushStartAnchor })
    private set

  var endAnchorProvider by mutableStateOf<() -> Offset>({ DefaultWashPushEndAnchor })
    private set

  var slideFractionProvider by mutableStateOf<() -> Float>({ WASH_ENTER_SLIDE_FRACTION })
    private set

  var isEnabled by mutableStateOf(true)

  var isPopping by mutableStateOf(false)

  fun bind(
    contentKey: String,
    progressProvider: () -> Float,
    startAnchorProvider: () -> Offset,
    endAnchorProvider: () -> Offset,
    slideFractionProvider: () -> Float,
  ) {
    activeKey = contentKey
    this.progressProvider = progressProvider
    this.startAnchorProvider = startAnchorProvider
    this.endAnchorProvider = endAnchorProvider
    this.slideFractionProvider = slideFractionProvider
  }

  fun unbind(contentKey: String) {
    if (activeKey == contentKey) {
      activeKey = null
      progressProvider = null
    }
  }
}

@Composable
internal fun rememberContentWashDimState(): ContentWashDimState {
  return remember { ContentWashDimState() }
}

@Composable
internal fun ContentWashDimOverlay(
  state: ContentWashDimState,
  isDarkTheme: Boolean,
  modifier: Modifier = Modifier,
) {
  val cache = remember { WashDimBrushCache() }
  val peakDimAlpha = if (isDarkTheme) WASH_DIM_ALPHA_DARK else WASH_DIM_ALPHA_LIGHT
  Spacer(
    modifier =
      modifier.fillMaxSize().drawBehind {
        if (!state.isEnabled) return@drawBehind
        val provider = state.progressProvider ?: return@drawBehind
        val u = provider().coerceIn(0f, 1f)
        if (u <= 0.001f || u >= 0.999f || size.width <= 0f || size.height <= 0f) {
          return@drawBehind
        }
        val slideMarginPx = size.height * state.slideFractionProvider().coerceAtLeast(0f)
        val rampProgress =
          if (state.isPopping) WASH_DIM_RAMP_OUT_PROGRESS else WASH_DIM_RAMP_IN_PROGRESS
        val brush =
          cache.getOrCreate(
            transitionProgress = u,
            peakDimAlpha = peakDimAlpha,
            startAnchor = state.startAnchorProvider(),
            endAnchor = state.endAnchorProvider(),
            size = size,
            slideMarginPx = slideMarginPx,
            rampProgress = rampProgress,
          ) ?: return@drawBehind
        drawRect(brush = brush)
      }
  )
}

@Composable
internal fun ContentWashShaderWarmup(isDarkTheme: Boolean) {
  var phase by remember { mutableIntStateOf(0) }
  if (phase == 2) return

  LaunchedEffect(Unit) {
    delay(800.milliseconds)
    phase = 1
    withFrameNanos {}
    withFrameNanos {}
    phase = 2
  }
  if (phase == 0) return

  val washCache = remember { WashBrushCache() }
  val dimCache = remember { WashDimBrushCache() }
  val shadowProvider = rememberFloatingSurfaceShadowProvider()
  val peakDimAlpha = if (isDarkTheme) WASH_DIM_ALPHA_DARK else WASH_DIM_ALPHA_LIGHT

  Spacer(
    modifier =
      Modifier.size(4.dp)
        .graphicsLayer {
          alpha = 0.01f
          compositingStrategy = CompositingStrategy.Offscreen
        }
        .drawWithContent {
          if (size.width <= 0f || size.height <= 0f) return@drawWithContent
          val washBrush =
            washCache.getOrCreate(
              transitionProgress = 0.5f,
              direction = WashDirection.Reveal,
              startAnchor = DefaultWashPushStartAnchor,
              endAnchor = DefaultWashPushEndAnchor,
              size = size,
              slideMarginPx = 0f,
              centerOffsetY = 0f,
            )
          if (washBrush != null) {
            drawRect(color = Color.White)
            drawRect(brush = washBrush, blendMode = BlendMode.DstIn)
          }
          val dimBrush =
            dimCache.getOrCreate(
              transitionProgress = 0.5f,
              peakDimAlpha = peakDimAlpha,
              startAnchor = DefaultWashPushStartAnchor,
              endAnchor = DefaultWashPushEndAnchor,
              size = size,
              slideMarginPx = 0f,
            )
          if (dimBrush != null) {
            drawRect(brush = dimBrush)
          }
          val shadowBrush =
            shadowProvider?.createBrush(
              rectMinX = 1f,
              rectMinY = 1f,
              rectMaxX = size.width,
              rectMaxY = size.height,
              cornerRadius = 1f,
              offset1X = 0f,
              offset1Y = 1f,
              sigma1 = 2f,
              alpha1 = 0.24f,
              offset2X = 0f,
              offset2Y = 0.5f,
              sigma2 = 1f,
              alpha2 = 0.10f,
            )
          if (shadowBrush != null) {
            drawRect(brush = shadowBrush)
          }
        }
  )
}

@Composable
internal fun Modifier.contentWashMask(
  progressProvider: () -> Float,
  directionProvider: () -> WashDirection,
  startAnchorProvider: () -> Offset = { DefaultWashPushStartAnchor },
  endAnchorProvider: () -> Offset = { DefaultWashPushEndAnchor },
  slideFractionProvider: () -> Float = { WASH_ENTER_SLIDE_FRACTION },
  slideSignProvider: () -> Float = { 1f },
): Modifier {
  val cache = remember { WashBrushCache() }
  return this.graphicsLayer {
      val p = progressProvider().coerceIn(0f, 1f)
      compositingStrategy =
        if (p > 0.001f && p < 0.999f) {
          CompositingStrategy.Offscreen
        } else {
          CompositingStrategy.Auto
        }
    }
    .drawWithContent {
      val p = progressProvider().coerceIn(0f, 1f)
      if (p >= 0.999f) {
        return@drawWithContent
      }
      if (p <= 0.001f || size.width <= 0f || size.height <= 0f) {
        drawContent()
        return@drawWithContent
      }
      val direction = directionProvider()
      val transitionProgress =
        when (direction) {
          WashDirection.Dissolve -> p
          WashDirection.Reveal -> 1f - p
        }
      val slideMarginPx = size.height * slideFractionProvider().coerceAtLeast(0f)
      val centerOffsetY = -slideSignProvider() * p * slideMarginPx
      val brush =
        cache.getOrCreate(
          transitionProgress = transitionProgress,
          direction = direction,
          startAnchor = startAnchorProvider(),
          endAnchor = endAnchorProvider(),
          size = size,
          slideMarginPx = slideMarginPx,
          centerOffsetY = centerOffsetY,
        )
      if (brush == null) {
        if (direction == WashDirection.Dissolve) {
          drawContent()
        }
        return@drawWithContent
      }
      drawContent()
      drawRect(brush = brush, blendMode = BlendMode.DstIn)
    }
}

private val DEFAULT_BOTTOM_EDGE_FADE_EXTRA = 32.dp
private val DEFAULT_TOP_EDGE_FADE_DISTANCE = 36.dp
private const val TOP_EDGE_FADE_SCROLL_THRESHOLD_PX = 200f

internal val LocalEdgeFadeSurfaceColor = staticCompositionLocalOf<(() -> Color)?> { null }

@Composable
internal fun Modifier.verticalAlphaEdgeFade(
  topFadeSolidPx: Float = 0f,
  topFadeDistancePx: Float = 0f,
  topFadeSolidPxProvider: (() -> Float)? = null,
  topFadeDistancePxProvider: (() -> Float)? = null,
  topAlphaProvider: () -> Float = { 0f },
  bottomFadeHeightPx: Float = 0f,
  bottomAlphaProvider: () -> Float = { 0f },
  fadeColor: Color = Color.Unspecified,
  fadeColorProvider: (() -> Color)? = null,
  useAlphaCutoutTopProvider: (() -> Boolean)? = null,
): Modifier {
  val colorScheme = AppTheme.colorScheme
  val localFadeColorProvider = LocalEdgeFadeSurfaceColor.current
  val resolvedFadeColorProvider =
    remember(fadeColorProvider, fadeColor, localFadeColorProvider, colorScheme) {
      fadeColorProvider
        ?: if (fadeColor != Color.Unspecified) {
          { fadeColor }
        } else {
          localFadeColorProvider ?: { colorScheme.backdrop }
        }
    }

  return this.graphicsLayer {
      val topAlpha = topAlphaProvider().coerceIn(0f, 1f)
      val resolvedTopSolidPx = topFadeSolidPxProvider?.invoke() ?: topFadeSolidPx
      val resolvedTopFadePx = topFadeDistancePxProvider?.invoke() ?: topFadeDistancePx
      val useAlphaTop =
        useAlphaCutoutTopProvider != null &&
          useAlphaCutoutTopProvider() &&
          topAlpha > 0.001f &&
          (resolvedTopSolidPx + resolvedTopFadePx) > 0f
      compositingStrategy =
        if (useAlphaTop) {
          CompositingStrategy.Offscreen
        } else {
          CompositingStrategy.Auto
        }
    }
    .then(
      VerticalEdgeFadeElement(
        topFadeSolidPx = topFadeSolidPx,
        topFadeDistancePx = topFadeDistancePx,
        topFadeSolidPxProvider = topFadeSolidPxProvider,
        topFadeDistancePxProvider = topFadeDistancePxProvider,
        topAlphaProvider = topAlphaProvider,
        bottomFadeHeightPx = bottomFadeHeightPx,
        bottomAlphaProvider = bottomAlphaProvider,
        fadeColorProvider = resolvedFadeColorProvider,
        useAlphaCutoutTopProvider = useAlphaCutoutTopProvider,
      )
    )
}

private class VerticalEdgeFadeElement(
  private val topFadeSolidPx: Float,
  private val topFadeDistancePx: Float,
  private val topFadeSolidPxProvider: (() -> Float)?,
  private val topFadeDistancePxProvider: (() -> Float)?,
  private val topAlphaProvider: () -> Float,
  private val bottomFadeHeightPx: Float,
  private val bottomAlphaProvider: () -> Float,
  private val fadeColorProvider: () -> Color,
  private val useAlphaCutoutTopProvider: (() -> Boolean)?,
) : ModifierNodeElement<VerticalEdgeFadeNode>() {
  override fun create(): VerticalEdgeFadeNode =
    VerticalEdgeFadeNode(
      topFadeSolidPx = topFadeSolidPx,
      topFadeDistancePx = topFadeDistancePx,
      topFadeSolidPxProvider = topFadeSolidPxProvider,
      topFadeDistancePxProvider = topFadeDistancePxProvider,
      topAlphaProvider = topAlphaProvider,
      bottomFadeHeightPx = bottomFadeHeightPx,
      bottomAlphaProvider = bottomAlphaProvider,
      fadeColorProvider = fadeColorProvider,
      useAlphaCutoutTopProvider = useAlphaCutoutTopProvider,
    )

  override fun update(node: VerticalEdgeFadeNode) {
    node.topFadeSolidPx = topFadeSolidPx
    node.topFadeDistancePx = topFadeDistancePx
    node.topFadeSolidPxProvider = topFadeSolidPxProvider
    node.topFadeDistancePxProvider = topFadeDistancePxProvider
    node.topAlphaProvider = topAlphaProvider
    node.bottomFadeHeightPx = bottomFadeHeightPx
    node.bottomAlphaProvider = bottomAlphaProvider
    node.fadeColorProvider = fadeColorProvider
    node.useAlphaCutoutTopProvider = useAlphaCutoutTopProvider
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "verticalAlphaEdgeFade"
  }

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is VerticalEdgeFadeElement) return false
    return topFadeSolidPx == other.topFadeSolidPx &&
      topFadeDistancePx == other.topFadeDistancePx &&
      topFadeSolidPxProvider == other.topFadeSolidPxProvider &&
      topFadeDistancePxProvider == other.topFadeDistancePxProvider &&
      topAlphaProvider == other.topAlphaProvider &&
      bottomFadeHeightPx == other.bottomFadeHeightPx &&
      bottomAlphaProvider == other.bottomAlphaProvider &&
      fadeColorProvider == other.fadeColorProvider &&
      useAlphaCutoutTopProvider == other.useAlphaCutoutTopProvider
  }

  override fun hashCode(): Int {
    var result = topFadeSolidPx.hashCode()
    result = 31 * result + topFadeDistancePx.hashCode()
    result = 31 * result + (topFadeSolidPxProvider?.hashCode() ?: 0)
    result = 31 * result + (topFadeDistancePxProvider?.hashCode() ?: 0)
    result = 31 * result + topAlphaProvider.hashCode()
    result = 31 * result + bottomFadeHeightPx.hashCode()
    result = 31 * result + bottomAlphaProvider.hashCode()
    result = 31 * result + fadeColorProvider.hashCode()
    result = 31 * result + (useAlphaCutoutTopProvider?.hashCode() ?: 0)
    return result
  }
}

private class VerticalEdgeFadeNode(
  var topFadeSolidPx: Float,
  var topFadeDistancePx: Float,
  var topFadeSolidPxProvider: (() -> Float)?,
  var topFadeDistancePxProvider: (() -> Float)?,
  var topAlphaProvider: () -> Float,
  var bottomFadeHeightPx: Float,
  var bottomAlphaProvider: () -> Float,
  var fadeColorProvider: () -> Color,
  var useAlphaCutoutTopProvider: (() -> Boolean)?,
) : Modifier.Node(), DrawModifierNode {
  private val cache = EdgeFadeBrushCache()

  override fun ContentDrawScope.draw() {
    drawContent()
    if (size.width <= 0f || size.height <= 0f) return

    val topAlpha = topAlphaProvider().coerceIn(0f, 1f)
    val bottomAlpha = bottomAlphaProvider().coerceIn(0f, 1f)
    val surfaceColor = fadeColorProvider()

    val resolvedTopSolidPx = (topFadeSolidPxProvider?.invoke() ?: topFadeSolidPx).coerceAtLeast(0f)
    val resolvedTopFadePx =
      (topFadeDistancePxProvider?.invoke() ?: topFadeDistancePx).coerceAtLeast(0f)
    val topTotal = (resolvedTopSolidPx + resolvedTopFadePx).coerceAtLeast(0f)
    if (topAlpha > 0.001f && topTotal > 0f) {
      val useAlphaTop = useAlphaCutoutTopProvider?.invoke() == true
      if (useAlphaTop) {
        val topMaskBrush =
          cache.getOrCreateTopMask(
            solidPx = resolvedTopSolidPx,
            fadePx = resolvedTopFadePx,
            fadeAlpha = topAlpha,
          )
        drawRect(
          brush = topMaskBrush,
          topLeft = Offset.Zero,
          size = Size(size.width, topTotal.coerceAtMost(size.height)),
          blendMode = BlendMode.DstIn,
        )
      } else if (surfaceColor != Color.Unspecified && surfaceColor.alpha > 0f) {
        val topScrimBrush =
          cache.getOrCreateTopScrim(
            solidPx = resolvedTopSolidPx,
            fadePx = resolvedTopFadePx,
            fadeAlpha = topAlpha,
            surfaceColor = surfaceColor,
          )
        drawRect(
          brush = topScrimBrush,
          topLeft = Offset.Zero,
          size = Size(size.width, topTotal.coerceAtMost(size.height)),
        )
      }
    }

    if (
      bottomAlpha > 0.001f &&
        bottomFadeHeightPx > 0f &&
        surfaceColor != Color.Unspecified &&
        surfaceColor.alpha > 0f
    ) {
      val clampedBottomHeight = bottomFadeHeightPx.coerceAtMost(size.height)
      val bottomStartY = size.height - clampedBottomHeight
      val bottomScrimBrush =
        cache.getOrCreateBottomScrim(
          startY = bottomStartY,
          endY = size.height,
          fadeAlpha = bottomAlpha,
          surfaceColor = surfaceColor,
        )
      drawRect(
        brush = bottomScrimBrush,
        topLeft = Offset(0f, bottomStartY),
        size = Size(size.width, clampedBottomHeight),
      )
    }
  }
}

@Composable
internal fun Modifier.edgeToEdgeBottomFade(
  scrollableState: ScrollableState,
  includeNavigationBarInset: Boolean = true,
  extraFadeHeight: Dp = DEFAULT_BOTTOM_EDGE_FADE_EXTRA,
  fadeColor: Color = Color.Unspecified,
  fadeColorProvider: (() -> Color)? = null,
): Modifier {
  val density = LocalDensity.current
  val navBarBottomPx =
    if (includeNavigationBarInset) WindowInsets.navigationBars.getBottom(density).toFloat() else 0f
  val extraFadePx = remember(density, extraFadeHeight) { with(density) { extraFadeHeight.toPx() } }
  val bottomFadeHeightPx = navBarBottomPx + extraFadePx
  val bottomAlphaProvider =
    remember(scrollableState) { { if (scrollableState.canScrollForward) 1f else 0f } }

  return verticalAlphaEdgeFade(
    bottomFadeHeightPx = bottomFadeHeightPx,
    bottomAlphaProvider = bottomAlphaProvider,
    fadeColor = fadeColor,
    fadeColorProvider = fadeColorProvider,
  )
}

@Composable
internal fun Modifier.edgeToEdgeVerticalFade(
  listState: LazyListState,
  includeStatusBarInset: Boolean = true,
  includeNavigationBarInset: Boolean = true,
  topFadeDistance: Dp = DEFAULT_TOP_EDGE_FADE_DISTANCE,
  bottomExtraFadeHeight: Dp = DEFAULT_BOTTOM_EDGE_FADE_EXTRA,
  fadeColor: Color = Color.Unspecified,
  fadeColorProvider: (() -> Color)? = null,
): Modifier {
  val density = LocalDensity.current
  val statusBarTopPx =
    if (includeStatusBarInset) WindowInsets.statusBars.getTop(density).toFloat() else 0f
  val navBarBottomPx =
    if (includeNavigationBarInset) WindowInsets.navigationBars.getBottom(density).toFloat() else 0f
  val topFadeDistancePx =
    remember(density, topFadeDistance) { with(density) { topFadeDistance.toPx() } }
  val extraFadePx =
    remember(density, bottomExtraFadeHeight) { with(density) { bottomExtraFadeHeight.toPx() } }
  val bottomFadeHeightPx = navBarBottomPx + extraFadePx
  val topAlphaProvider =
    remember(listState) {
      {
        if (listState.firstVisibleItemIndex == 0) {
          (listState.firstVisibleItemScrollOffset / TOP_EDGE_FADE_SCROLL_THRESHOLD_PX).coerceIn(
            0f,
            1f,
          )
        } else {
          1f
        }
      }
    }
  val bottomAlphaProvider = remember(listState) { { if (listState.canScrollForward) 1f else 0f } }

  return verticalAlphaEdgeFade(
    topFadeSolidPx = statusBarTopPx,
    topFadeDistancePx = topFadeDistancePx,
    topAlphaProvider = topAlphaProvider,
    bottomFadeHeightPx = bottomFadeHeightPx,
    bottomAlphaProvider = bottomAlphaProvider,
    fadeColor = fadeColor,
    fadeColorProvider = fadeColorProvider,
  )
}

private class WashBrushCache {
  private var lastStep = -1
  private var lastDirection: WashDirection? = null
  private var lastStartX = Float.NaN
  private var lastStartY = Float.NaN
  private var lastEndX = Float.NaN
  private var lastEndY = Float.NaN
  private var lastWidth = Float.NaN
  private var lastHeight = Float.NaN
  private var lastSlideMargin = Float.NaN
  private var lastCenterOffsetYPx = Int.MIN_VALUE
  private var cachedBrush: Brush? = null

  fun getOrCreate(
    transitionProgress: Float,
    direction: WashDirection,
    startAnchor: Offset,
    endAnchor: Offset,
    size: Size,
    slideMarginPx: Float,
    centerOffsetY: Float,
  ): Brush? {
    val clampedProgress = transitionProgress.coerceIn(0f, 1f)
    val step = (clampedProgress * WASH_QUANTIZATION_STEPS).roundToInt()
    val centerOffsetYPx = centerOffsetY.roundToInt()
    if (
      lastStep == step &&
        lastDirection == direction &&
        lastStartX == startAnchor.x &&
        lastStartY == startAnchor.y &&
        lastEndX == endAnchor.x &&
        lastEndY == endAnchor.y &&
        lastWidth == size.width &&
        lastHeight == size.height &&
        lastSlideMargin == slideMarginPx &&
        lastCenterOffsetYPx == centerOffsetYPx
    ) {
      return cachedBrush
    }

    val quantizedProgress = step / WASH_QUANTIZATION_STEPS.toFloat()
    val params =
      computeRadialWashMaskParams(
        transitionProgress = quantizedProgress,
        startAnchor = startAnchor,
        endAnchor = endAnchor,
        size = size,
        slideMarginPx = slideMarginPx,
      )
    val brush =
      if (params.leadRadius <= 0.5f) {
        null
      } else {
        val coreStop = (params.coreRadius / params.leadRadius).coerceIn(0f, 1f)
        val bandSpan = (1f - coreStop).coerceAtLeast(0f)
        val coreAlpha =
          when (direction) {
            WashDirection.Dissolve -> 0f
            WashDirection.Reveal -> 1f
          }
        val stops = ArrayList<Pair<Float, Color>>(WASH_BAND_STOPS + 2)
        if (coreStop > 0.001f) {
          stops.add(0f to Color.Black.copy(alpha = coreAlpha))
        }
        for (i in 0..WASH_BAND_STOPS) {
          val t = i / WASH_BAND_STOPS.toFloat()
          val pos = coreStop + t * bandSpan
          val r = pos * params.leadRadius
          val normalized = ((params.leadRadius - r) / params.feather).coerceIn(0f, 1f)
          val eased = quinticSmootherStep(normalized)
          val alpha =
            when (direction) {
              WashDirection.Dissolve -> 1f - eased
              WashDirection.Reveal -> eased
            }
          stops.add(pos to Color.Black.copy(alpha = alpha))
        }
        Brush.radialGradient(
          colorStops = stops.toTypedArray(),
          center = Offset(params.center.x, params.center.y + centerOffsetY),
          radius = params.leadRadius,
        )
      }

    lastStep = step
    lastDirection = direction
    lastStartX = startAnchor.x
    lastStartY = startAnchor.y
    lastEndX = endAnchor.x
    lastEndY = endAnchor.y
    lastWidth = size.width
    lastHeight = size.height
    lastSlideMargin = slideMarginPx
    lastCenterOffsetYPx = centerOffsetYPx
    cachedBrush = brush
    return brush
  }
}

private class WashDimBrushCache {
  private var lastStep = -1
  private var lastPeakDimAlpha = Float.NaN
  private var lastStartX = Float.NaN
  private var lastStartY = Float.NaN
  private var lastEndX = Float.NaN
  private var lastEndY = Float.NaN
  private var lastWidth = Float.NaN
  private var lastHeight = Float.NaN
  private var lastSlideMargin = Float.NaN
  private var lastRampProgress = Float.NaN
  private var cachedBrush: Brush? = null

  fun getOrCreate(
    transitionProgress: Float,
    peakDimAlpha: Float,
    startAnchor: Offset,
    endAnchor: Offset,
    size: Size,
    slideMarginPx: Float,
    rampProgress: Float = WASH_DIM_RAMP_IN_PROGRESS,
  ): Brush? {
    val clampedProgress = transitionProgress.coerceIn(0f, 1f)
    val step = (clampedProgress * WASH_QUANTIZATION_STEPS).roundToInt()
    if (
      lastStep == step &&
        lastPeakDimAlpha == peakDimAlpha &&
        lastStartX == startAnchor.x &&
        lastStartY == startAnchor.y &&
        lastEndX == endAnchor.x &&
        lastEndY == endAnchor.y &&
        lastWidth == size.width &&
        lastHeight == size.height &&
        lastSlideMargin == slideMarginPx &&
        lastRampProgress == rampProgress
    ) {
      return cachedBrush
    }

    val quantizedProgress = step / WASH_QUANTIZATION_STEPS.toFloat()
    val ramp =
      quinticSmootherStep((quantizedProgress / rampProgress.coerceAtLeast(0.001f)).coerceIn(0f, 1f))
    val effectiveDim = peakDimAlpha * ramp
    val brush =
      if (effectiveDim <= 0.001f) {
        null
      } else {
        val params =
          computeRadialWashMaskParams(
            transitionProgress = quantizedProgress,
            startAnchor = startAnchor,
            endAnchor = endAnchor,
            size = size,
            slideMarginPx = slideMarginPx,
          )
        if (params.leadRadius <= 0.5f) {
          SolidColor(Color.Black.copy(alpha = effectiveDim))
        } else {
          val coreStop = (params.coreRadius / params.leadRadius).coerceIn(0f, 1f)
          val bandSpan = (1f - coreStop).coerceAtLeast(0f)
          val stops = ArrayList<Pair<Float, Color>>(WASH_BAND_STOPS + 2)
          if (coreStop > 0.001f) {
            stops.add(0f to Color.Black.copy(alpha = 0f))
          }
          for (i in 0..WASH_BAND_STOPS) {
            val t = i / WASH_BAND_STOPS.toFloat()
            val pos = coreStop + t * bandSpan
            val r = pos * params.leadRadius
            val normalized = ((params.leadRadius - r) / params.feather).coerceIn(0f, 1f)
            val alpha = effectiveDim * (1f - quinticSmootherStep(normalized))
            stops.add(pos to Color.Black.copy(alpha = alpha))
          }
          Brush.radialGradient(
            colorStops = stops.toTypedArray(),
            center = params.center,
            radius = params.leadRadius,
          )
        }
      }

    lastStep = step
    lastPeakDimAlpha = peakDimAlpha
    lastStartX = startAnchor.x
    lastStartY = startAnchor.y
    lastEndX = endAnchor.x
    lastEndY = endAnchor.y
    lastWidth = size.width
    lastHeight = size.height
    lastSlideMargin = slideMarginPx
    lastRampProgress = rampProgress
    cachedBrush = brush
    return brush
  }
}

private class EdgeFadeBrushCache {
  private var lastTopMaskSolidPx = Float.NaN
  private var lastTopMaskFadePx = Float.NaN
  private var lastTopMaskStep = -1
  private var cachedTopMaskBrush: Brush? = null

  private var lastTopScrimSolidPx = Float.NaN
  private var lastTopScrimFadePx = Float.NaN
  private var lastTopScrimStep = -1
  private var lastTopScrimColor = Color.Unspecified
  private var cachedTopScrimBrush: Brush? = null

  private var lastBottomStartY = Float.NaN
  private var lastBottomEndY = Float.NaN
  private var lastBottomStep = -1
  private var lastBottomColor = Color.Unspecified
  private var cachedBottomBrush: Brush? = null

  fun getOrCreateTopMask(solidPx: Float, fadePx: Float, fadeAlpha: Float): Brush {
    val step = (fadeAlpha.coerceIn(0f, 1f) * WASH_QUANTIZATION_STEPS).roundToInt()
    val existing = cachedTopMaskBrush
    if (
      existing != null &&
        lastTopMaskSolidPx == solidPx &&
        lastTopMaskFadePx == fadePx &&
        lastTopMaskStep == step
    ) {
      return existing
    }

    val quantizedFade = step / WASH_QUANTIZATION_STEPS.toFloat()
    val totalHeight = (solidPx + fadePx).coerceAtLeast(1f)
    val solidFraction = (solidPx / totalHeight).coerceIn(0f, 1f)
    val fadeSpan = 1f - solidFraction
    val minMaskAlpha = 1f - quantizedFade
    val stops = ArrayList<Pair<Float, Color>>(EDGE_FADE_STOPS + 2)
    if (solidFraction > 0f) {
      stops.add(0f to Color.Black.copy(alpha = minMaskAlpha))
    }
    for (i in 0..EDGE_FADE_STOPS) {
      val t = i / EDGE_FADE_STOPS.toFloat()
      val maskAlpha = minMaskAlpha + (1f - minMaskAlpha) * quinticSmootherStep(t)
      stops.add((solidFraction + t * fadeSpan) to Color.Black.copy(alpha = maskAlpha))
    }

    return Brush.verticalGradient(
        colorStops = stops.toTypedArray(),
        startY = 0f,
        endY = totalHeight,
      )
      .also {
        lastTopMaskSolidPx = solidPx
        lastTopMaskFadePx = fadePx
        lastTopMaskStep = step
        cachedTopMaskBrush = it
      }
  }

  fun getOrCreateTopScrim(
    solidPx: Float,
    fadePx: Float,
    fadeAlpha: Float,
    surfaceColor: Color,
  ): Brush {
    val step = (fadeAlpha.coerceIn(0f, 1f) * WASH_QUANTIZATION_STEPS).roundToInt()
    val existing = cachedTopScrimBrush
    if (
      existing != null &&
        lastTopScrimSolidPx == solidPx &&
        lastTopScrimFadePx == fadePx &&
        lastTopScrimStep == step &&
        lastTopScrimColor == surfaceColor
    ) {
      return existing
    }

    val quantizedFade = step / WASH_QUANTIZATION_STEPS.toFloat()
    val totalHeight = (solidPx + fadePx).coerceAtLeast(1f)
    val solidFraction = (solidPx / totalHeight).coerceIn(0f, 1f)
    val fadeSpan = 1f - solidFraction
    val baseAlpha = surfaceColor.alpha
    val stops = ArrayList<Pair<Float, Color>>(EDGE_FADE_STOPS + 2)
    if (solidFraction > 0f) {
      stops.add(0f to surfaceColor.copy(alpha = baseAlpha * quantizedFade))
    }
    for (i in 0..EDGE_FADE_STOPS) {
      val t = i / EDGE_FADE_STOPS.toFloat()
      val scrimAlpha = baseAlpha * quantizedFade * (1f - quinticSmootherStep(t))
      stops.add((solidFraction + t * fadeSpan) to surfaceColor.copy(alpha = scrimAlpha))
    }

    return Brush.verticalGradient(
        colorStops = stops.toTypedArray(),
        startY = 0f,
        endY = totalHeight,
      )
      .also {
        lastTopScrimSolidPx = solidPx
        lastTopScrimFadePx = fadePx
        lastTopScrimStep = step
        lastTopScrimColor = surfaceColor
        cachedTopScrimBrush = it
      }
  }

  fun getOrCreateBottomScrim(
    startY: Float,
    endY: Float,
    fadeAlpha: Float,
    surfaceColor: Color,
  ): Brush {
    val step = (fadeAlpha.coerceIn(0f, 1f) * WASH_QUANTIZATION_STEPS).roundToInt()
    val existing = cachedBottomBrush
    if (
      existing != null &&
        lastBottomStartY == startY &&
        lastBottomEndY == endY &&
        lastBottomStep == step &&
        lastBottomColor == surfaceColor
    ) {
      return existing
    }

    val quantizedFade = step / WASH_QUANTIZATION_STEPS.toFloat()
    val baseAlpha = surfaceColor.alpha
    val stops =
      Array(EDGE_FADE_STOPS + 1) { i ->
        val t = i / EDGE_FADE_STOPS.toFloat()
        val scrimAlpha = baseAlpha * quantizedFade * quinticSmootherStep(t)
        t to surfaceColor.copy(alpha = scrimAlpha)
      }

    return Brush.verticalGradient(colorStops = stops, startY = startY, endY = endY).also {
      lastBottomStartY = startY
      lastBottomEndY = endY
      lastBottomStep = step
      lastBottomColor = surfaceColor
      cachedBottomBrush = it
    }
  }
}

private fun quinticSmootherStep(t: Float): Float = t * t * t * (t * (t * 6f - 15f) + 10f)

private class FloatingShadowBrushCache {
  private var lastWidth = Float.NaN
  private var lastHeight = Float.NaN
  private var lastCornerRadius = Float.NaN
  private var lastDensity = Float.NaN
  private var lastAlphaStep = -1
  private var lastIsDark = false
  private var cachedBrush: Brush? = null

  inline fun getOrCreate(
    width: Float,
    height: Float,
    cornerRadius: Float,
    density: Float,
    alpha: Float,
    isDarkTheme: Boolean,
    factory: () -> Brush?,
  ): Brush? {
    val alphaStep = (alpha.coerceIn(0f, 1f) * 255f).roundToInt()
    if (
      lastWidth == width &&
        lastHeight == height &&
        lastCornerRadius == cornerRadius &&
        lastDensity == density &&
        lastAlphaStep == alphaStep &&
        lastIsDark == isDarkTheme
    ) {
      return cachedBrush
    }
    return factory().also {
      lastWidth = width
      lastHeight = height
      lastCornerRadius = cornerRadius
      lastDensity = density
      lastAlphaStep = alphaStep
      lastIsDark = isDarkTheme
      cachedBrush = it
    }
  }
}
