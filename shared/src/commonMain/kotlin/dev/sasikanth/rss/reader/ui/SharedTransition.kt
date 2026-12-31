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

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.compositionLocalWithComputedDefaultOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import dev.sasikanth.rss.reader.data.repository.AppFont
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs

internal val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

internal val LocalNavAnimatedContentScopeOrNull =
  compositionLocalWithComputedDefaultOf<AnimatedContentScope?> {
    runCatching { LocalNavAnimatedContentScope.currentValue }.getOrNull()
  }

internal val LocalImageSharedElementScopeKey = compositionLocalOf<String?> { null }

internal val LocalPostSharedAnimatedVisibilityScope =
  compositionLocalOf<AnimatedVisibilityScope?> { null }

internal val LocalPostSharedTransitionState =
  staticCompositionLocalOf<PostSharedTransitionState?> { null }

internal val ImageViewerBoundsTransform: BoundsTransform = TwineImageViewerBoundsTransform

internal val ImageViewerCornerRadiusSpec: FiniteAnimationSpec<Dp> = TwineImageViewerCornerRadiusSpec

internal const val FLOATING_BOTTOM_BAR_SHARED_KEY = "floating-bottom-bar"

internal enum class PostSharedElementScope {
  Home,
  Bookmarks,
  Downloads,
  Search,
}

internal fun ReaderScreenArgs.FromScreen.toSharedElementScope(): PostSharedElementScope? =
  when (this) {
    ReaderScreenArgs.FromScreen.Home -> PostSharedElementScope.Home
    ReaderScreenArgs.FromScreen.Bookmarks -> PostSharedElementScope.Bookmarks
    ReaderScreenArgs.FromScreen.Highlights -> null
    ReaderScreenArgs.FromScreen.Downloads -> PostSharedElementScope.Downloads
    is ReaderScreenArgs.FromScreen.Search -> PostSharedElementScope.Search
    ReaderScreenArgs.FromScreen.UnreadWidget,
    ReaderScreenArgs.FromScreen.AudioPlayer -> null
  }

internal fun postImageSharedElementKey(scope: PostSharedElementScope, postId: String): String =
  "post-image:${scope.name}:$postId"

internal fun ResolvedPost.readerHeroCornerRadius(): Dp =
  when {
    !audioUrl.isNullOrBlank() -> 24.dp
    UrlUtils.videoProviderName(link) != null -> 20.dp
    !imageUrl.isNullOrBlank() && UrlUtils.isUnconstrainedMedia(imageUrl!!) -> 8.dp
    else -> 28.dp
  }

internal fun ResolvedPost.predictedReaderHeroAnchor(): Offset =
  when {
    !audioUrl.isNullOrBlank() -> Offset(0.5f, 0.27f)
    else -> Offset(0.5f, 0.24f)
  }

@Stable
internal class PostSharedTransitionState(
  private val isTopScreenMainOrReaderProvider: (() -> Boolean)? = null
) {
  private var mainCompositionCount by mutableIntStateOf(0)

  var isMainComposed: Boolean
    get() = mainCompositionCount > 0
    internal set(value) {
      mainCompositionCount = if (value) 1 else 0
    }

  fun onMainComposed() {
    mainCompositionCount += 1
  }

  fun onMainDisposed() {
    mainCompositionCount = (mainCompositionCount - 1).coerceAtLeast(0)
  }

  private var readerCompositionCount by mutableIntStateOf(0)

  val isReaderComposed: Boolean
    get() = readerCompositionCount > 0

  fun onReaderComposed() {
    readerCompositionCount += 1
  }

  fun onReaderDisposed() {
    readerCompositionCount = (readerCompositionCount - 1).coerceAtLeast(0)
  }

  private var _isTopScreenMainOrReader by mutableStateOf(false)
  var isTopScreenMainOrReader: Boolean
    get() = isTopScreenMainOrReaderProvider?.invoke() ?: _isTopScreenMainOrReader
    internal set(value) {
      _isTopScreenMainOrReader = value
    }

  val isMainReaderTransition: Boolean
    get() = isMainComposed && isTopScreenMainOrReader

  private var initialPost: ResolvedPost? = null
  private val sourceImageCornerRadii = mutableMapOf<String, Dp>()
  private val retainedSourceCornerRadii = mutableMapOf<String, Dp>()
  private val sourceImageAnchors = mutableMapOf<String, Offset>()
  private val retainedSourceImageAnchors = mutableMapOf<String, Offset>()

  var activePostId by mutableStateOf<String?>(null)
    internal set

  private var imageViewerCompositionCount by mutableIntStateOf(0)
  var activeImageViewerKey by mutableStateOf<String?>(null)
    internal set

  var washStartAnchor by mutableStateOf(DefaultWashPushStartAnchor)
    internal set

  var washEndAnchor by mutableStateOf(DefaultWashPushEndAnchor)
    internal set

  fun onPostSelected(post: ResolvedPost) {
    initialPost = post
    activePostId = post.id
    retainedSourceCornerRadii.clear()
    retainedSourceCornerRadii.putAll(sourceImageCornerRadii)
    retainedSourceImageAnchors.clear()
    retainedSourceImageAnchors.putAll(sourceImageAnchors)
    washStartAnchor = sourceImageAnchorFor(post.id) ?: DefaultWashPushStartAnchor
    washEndAnchor = post.predictedReaderHeroAnchor()
  }

  fun onActiveReaderPostChanged(postId: String) {
    if (activePostId != postId) {
      activePostId = postId
      washStartAnchor = sourceImageAnchorFor(postId) ?: DefaultWashPushStartAnchor
      washEndAnchor = DefaultWashPushEndAnchor
    }
  }

  fun onImageViewerOpened(sharedElementKey: String) {
    activeImageViewerKey = sharedElementKey
  }

  fun onImageViewerComposed(sharedElementKey: String) {
    imageViewerCompositionCount += 1
    activeImageViewerKey = sharedElementKey
  }

  fun onImageViewerDisposed(sharedElementKey: String) {
    imageViewerCompositionCount = (imageViewerCompositionCount - 1).coerceAtLeast(0)
    if (imageViewerCompositionCount == 0 && activeImageViewerKey == sharedElementKey) {
      activeImageViewerKey = null
    }
  }

  fun clearImageViewerIfIdle() {
    if (imageViewerCompositionCount == 0) {
      activeImageViewerKey = null
    }
  }

  fun initialPostFor(postId: String): ResolvedPost? = initialPost?.takeIf { it.id == postId }

  fun clearInitialPost() {
    initialPost = null
    activePostId = null
    retainedSourceCornerRadii.clear()
    retainedSourceImageAnchors.clear()
    washStartAnchor = DefaultWashPushStartAnchor
    washEndAnchor = DefaultWashPushEndAnchor
  }

  fun registerSourceImageCornerRadius(postId: String, cornerRadius: Dp) {
    sourceImageCornerRadii[postId] = cornerRadius
  }

  fun unregisterSourceImageCornerRadius(postId: String, cornerRadius: Dp) {
    if (sourceImageCornerRadii[postId] == cornerRadius) {
      sourceImageCornerRadii.remove(postId)
    }
  }

  fun sourceImageCornerRadiusFor(postId: String, fallback: Dp = 16.dp): Dp =
    sourceImageCornerRadii[postId] ?: retainedSourceCornerRadii[postId] ?: fallback

  fun sourceImageAnchorFor(postId: String): Offset? =
    sourceImageAnchors[postId] ?: retainedSourceImageAnchors[postId]

  fun registerSourceImageAnchor(postId: String, normalizedCenter: Offset) {
    sourceImageAnchors[postId] = normalizedCenter
    if (activePostId == postId) {
      washStartAnchor = normalizedCenter
    }
  }

  fun unregisterSourceImageAnchor(postId: String, normalizedCenter: Offset? = null) {
    if (normalizedCenter == null || sourceImageAnchors[postId] == normalizedCenter) {
      sourceImageAnchors.remove(postId)
    }
  }

  fun updateActiveTargetImageAnchor(postId: String, normalizedCenter: Offset) {
    washEndAnchor = normalizedCenter
    washStartAnchor = sourceImageAnchorFor(postId) ?: DefaultWashPushStartAnchor
  }
}

@Immutable
internal data class ReaderInitialAppearance(
  val themeVariant: ThemeVariant,
  val appFont: AppFont,
  val readerFont: AppFont?,
  val fontScaleFactor: Float,
  val lineHeightScaleFactor: Float,
  val focusReadingEnabled: Boolean = false,
)

@Immutable
internal data class PostSharedImageTransition(
  val modifier: Modifier,
  val clipModifier: Modifier,
  val cornerRadiusProvider: () -> Dp,
  val isOverlayTransitionActive: Boolean,
)

private const val POST_IMAGE_OVERLAY_Z_INDEX = 0.2f
private const val FLOATING_SURFACE_OVERLAY_Z_INDEX = 1f
private const val READER_CHROME_OVERLAY_Z_INDEX = 1f

private val PostSharedContentEnter: EnterTransition =
  fadeIn(animationSpec = SharedElementCrossfadeEnterSpec)

internal class AnimatedRoundedRectShape(
  private val cornerRadius: () -> Dp,
  private val smoothing: Float = DefaultCornerSmoothing,
) : Shape {
  override fun createOutline(
    size: Size,
    layoutDirection: LayoutDirection,
    density: Density,
  ): Outline {
    if (
      size.width <= 0f || size.height <= 0f || !size.width.isFinite() || !size.height.isFinite()
    ) {
      return Outline.Rectangle(Rect(Offset.Zero, size))
    }
    val radiusPx =
      with(density) { cornerRadius().toPx() }.coerceIn(0f, minOf(size.width, size.height) / 2f)
    if (radiusPx <= 0f) return Outline.Rectangle(Rect(Offset.Zero, size))
    if (smoothing <= 0f) {
      return Outline.Rounded(
        RoundRect(
          left = 0f,
          top = 0f,
          right = size.width,
          bottom = size.height,
          cornerRadius = CornerRadius(radiusPx, radiusPx),
        )
      )
    }
    return Outline.Generic(buildSmoothRectPolygon(size, radiusPx, smoothing).toComposePath())
  }
}

internal fun Modifier.animatedRoundedCornerClip(
  shape: Shape,
  cornerRadiusProvider: () -> Dp,
): Modifier =
  this.graphicsLayer {
    val radius = cornerRadiusProvider()
    clip = radius > 0.dp
    if (clip) {
      this.shape = shape
    }
  }

@Composable
internal fun rememberPostSharedImageTransition(
  scope: PostSharedElementScope?,
  postId: String,
  ownCornerRadius: Dp,
  peerCornerRadius: Dp,
  registerAsSource: Boolean = false,
  fadeWhenUnmatched: Boolean = !registerAsSource,
): PostSharedImageTransition {
  val transitionState = LocalPostSharedTransitionState.current
  val lastRegisteredAnchor = remember(postId) { mutableStateOf<Offset?>(null) }
  if (registerAsSource && scope != null && transitionState != null) {
    DisposableEffect(transitionState, postId, ownCornerRadius) {
      transitionState.registerSourceImageCornerRadius(postId, ownCornerRadius)
      onDispose {
        transitionState.unregisterSourceImageCornerRadius(postId, ownCornerRadius)
        transitionState.unregisterSourceImageAnchor(postId, lastRegisteredAnchor.value)
      }
    }
  } else if (!registerAsSource && scope != null && transitionState != null) {
    LaunchedEffect(transitionState, postId) { transitionState.onActiveReaderPostChanged(postId) }
  }

  val sharedTransitionScope = LocalSharedTransitionScope.current
  val animatedVisibilityScope = LocalPostSharedAnimatedVisibilityScope.current
  if (scope == null || sharedTransitionScope == null || animatedVisibilityScope == null) {
    val staticShape = remember(ownCornerRadius) { SmoothRoundedCornerShape(ownCornerRadius) }
    val staticRadiusProvider = remember(ownCornerRadius) { { ownCornerRadius } }
    return PostSharedImageTransition(
      modifier = Modifier,
      clipModifier = Modifier.clip(staticShape),
      cornerRadiusProvider = staticRadiusProvider,
      isOverlayTransitionActive = false,
    )
  }

  return with(sharedTransitionScope) {
    val sharedContentState =
      rememberSharedContentState(key = postImageSharedElementKey(scope, postId))
    val isMatchedPostTransition =
      transitionState?.isMainReaderTransition == true &&
        (transitionState.activePostId == postId || sharedContentState.isMatchFound)
    val cornerRadiusState =
      animatedVisibilityScope.transition.animateDp(
        transitionSpec = { SharedImageCornerRadiusSpec },
        label = "postSharedImageCornerRadius",
      ) { state ->
        if (state == EnterExitState.Visible || !isMatchedPostTransition) {
          ownCornerRadius
        } else {
          peerCornerRadius
        }
      }
    val cornerRadiusProvider = remember(cornerRadiusState) { { cornerRadiusState.value } }
    val clipShape =
      remember(cornerRadiusProvider) { AnimatedRoundedRectShape(cornerRadiusProvider) }
    val clipModifier =
      remember(clipShape, cornerRadiusProvider) {
        Modifier.animatedRoundedCornerClip(clipShape, cornerRadiusProvider)
      }
    val isOverlayTransitionActive =
      sharedContentState.isMatchFound && sharedTransitionScope.isTransitionActive
    val unmatchedRevealStates =
      if (fadeWhenUnmatched) {
        rememberReaderContentRevealStates(
          animatedVisibilityScope = animatedVisibilityScope,
          labelPrefix = "postSharedImageUnmatched",
        )
      } else {
        null
      }

    val anchorModifier =
      if (transitionState != null) {
        Modifier.onGloballyPositioned { coordinates ->
          if (!coordinates.isAttached) return@onGloballyPositioned
          val rootSize = coordinates.findRootCoordinates().size
          if (rootSize.width <= 0 || rootSize.height <= 0) return@onGloballyPositioned
          val bounds = coordinates.boundsInRoot()
          val center = bounds.center
          val normalized =
            Offset(
              x = (center.x / rootSize.width.toFloat()).coerceIn(0f, 1f),
              y = (center.y / rootSize.height.toFloat()).coerceIn(0f, 1f),
            )
          if (registerAsSource) {
            lastRegisteredAnchor.value = normalized
            transitionState.registerSourceImageAnchor(postId, normalized)
          } else if (
            animatedVisibilityScope.transition.currentState == EnterExitState.Visible &&
              !sharedTransitionScope.isTransitionActive
          ) {
            transitionState.updateActiveTargetImageAnchor(postId, normalized)
          }
        }
      } else {
        Modifier
      }

    val isEnteringTarget = animatedVisibilityScope.transition.targetState == EnterExitState.Visible
    val overlayZIndex =
      if (isEnteringTarget) {
        POST_IMAGE_OVERLAY_Z_INDEX + 0.01f
      } else {
        POST_IMAGE_OVERLAY_Z_INDEX
      }

    val modifier =
      Modifier.then(anchorModifier)
        .sharedBounds(
          sharedContentState = sharedContentState,
          animatedVisibilityScope = animatedVisibilityScope,
          enter = PostSharedContentEnter,
          exit = ExitTransition.None,
          boundsTransform = SharedImageBoundsTransform,
          resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
          zIndexInOverlay = overlayZIndex,
        )
        .then(
          if (unmatchedRevealStates != null) {
            Modifier.graphicsLayer {
              if (
                !sharedContentState.isMatchFound && transitionState?.isMainReaderTransition == true
              ) {
                alpha = unmatchedRevealStates.first.value
                translationY = unmatchedRevealStates.second.value.toPx()
              }
            }
          } else {
            Modifier
          }
        )

    PostSharedImageTransition(
      modifier = modifier,
      clipModifier = clipModifier,
      cornerRadiusProvider = cornerRadiusProvider,
      isOverlayTransitionActive = isOverlayTransitionActive,
    )
  }
}

@Immutable
internal data class FloatingBottomBarSharedTransition(
  val modifier: Modifier,
  val shadowAlphaProvider: () -> Float,
  val surfaceAlphaProvider: () -> Float,
  val contentAlphaProvider: () -> Float,
) {
  companion object {
    val None =
      FloatingBottomBarSharedTransition(
        modifier = Modifier,
        shadowAlphaProvider = { 1f },
        surfaceAlphaProvider = { 1f },
        contentAlphaProvider = { 1f },
      )
  }
}

@Composable
internal fun rememberFloatingBottomBarSharedTransition(
  enabled: Boolean = true,
  fallbackVerticalOffset: Dp = LightEntranceOffset,
): FloatingBottomBarSharedTransition {
  val sharedTransitionScope = LocalSharedTransitionScope.current
  val animatedVisibilityScope = LocalPostSharedAnimatedVisibilityScope.current
  val transitionState = LocalPostSharedTransitionState.current
  if (!enabled || sharedTransitionScope == null || animatedVisibilityScope == null) {
    return FloatingBottomBarSharedTransition.None
  }

  return with(sharedTransitionScope) {
    val sharedContentState = rememberSharedContentState(key = FLOATING_BOTTOM_BAR_SHARED_KEY)
    val crossfadeAlphaState =
      animatedVisibilityScope.transition.animateFloat(
        transitionSpec = {
          if (targetState == EnterExitState.Visible) {
            SharedElementCrossfadeEnterSpec
          } else {
            SharedElementCrossfadeExitSpec
          }
        },
        label = "floatingBottomBarCrossfadeAlpha",
      ) { state ->
        if (state == EnterExitState.Visible) 1f else 0f
      }
    val unmatchedAlphaState =
      animatedVisibilityScope.transition.animateFloat(
        transitionSpec = {
          if (targetState == EnterExitState.Visible) {
            tween(durationMillis = 280, easing = FastOutSlowInEasing)
          } else {
            tween(durationMillis = 200, easing = FastOutSlowInEasing)
          }
        },
        label = "floatingBottomBarUnmatchedAlpha",
      ) { state ->
        if (state == EnterExitState.Visible) 1f else 0f
      }
    val unmatchedOffsetState =
      animatedVisibilityScope.transition.animateDp(
        transitionSpec = { screenTransitionSpring(Dp.VisibilityThreshold) },
        label = "floatingBottomBarUnmatchedOffset",
      ) { state ->
        if (state == EnterExitState.Visible) 0.dp else fallbackVerticalOffset
      }

    val isEnteringTarget = animatedVisibilityScope.transition.targetState == EnterExitState.Visible
    val overlayZIndex =
      if (isEnteringTarget) {
        FLOATING_SURFACE_OVERLAY_Z_INDEX + 0.01f
      } else {
        FLOATING_SURFACE_OVERLAY_Z_INDEX
      }

    val modifier =
      Modifier.sharedBounds(
          sharedContentState = sharedContentState,
          animatedVisibilityScope = animatedVisibilityScope,
          enter = EnterTransition.None,
          exit = ExitTransition.None,
          boundsTransform = SharedFloatingSurfaceBoundsTransform,
          resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
          zIndexInOverlay = overlayZIndex,
        )
        .renderInSharedTransitionScopeOverlay(
          zIndexInOverlay = overlayZIndex,
          renderInOverlay = {
            !sharedContentState.isMatchFound &&
              isTransitionActive &&
              transitionState?.isMainReaderTransition == true
          },
        )
        .graphicsLayer {
          if (!sharedContentState.isMatchFound && transitionState?.isMainReaderTransition == true) {
            translationY = unmatchedOffsetState.value.toPx()
          }
        }

    val shadowAlphaProvider =
      remember(
        sharedContentState,
        sharedTransitionScope,
        animatedVisibilityScope,
        transitionState,
        unmatchedAlphaState,
      ) {
        {
          when {
            sharedContentState.isMatchFound && sharedTransitionScope.isTransitionActive ->
              if (animatedVisibilityScope.transition.targetState == EnterExitState.Visible) 0f
              else 1f
            !sharedContentState.isMatchFound && transitionState?.isMainReaderTransition == true ->
              unmatchedAlphaState.value
            else -> 1f
          }
        }
      }

    val surfaceAlphaProvider =
      remember(
        sharedContentState,
        sharedTransitionScope,
        animatedVisibilityScope,
        transitionState,
        crossfadeAlphaState,
        unmatchedAlphaState,
      ) {
        {
          when {
            sharedContentState.isMatchFound && sharedTransitionScope.isTransitionActive ->
              if (animatedVisibilityScope.transition.targetState == EnterExitState.Visible) {
                crossfadeAlphaState.value
              } else {
                1f
              }
            !sharedContentState.isMatchFound && transitionState?.isMainReaderTransition == true ->
              unmatchedAlphaState.value
            else -> 1f
          }
        }
      }

    val contentAlphaProvider =
      remember(
        sharedContentState,
        sharedTransitionScope,
        transitionState,
        crossfadeAlphaState,
        unmatchedAlphaState,
      ) {
        {
          when {
            sharedContentState.isMatchFound && sharedTransitionScope.isTransitionActive ->
              crossfadeAlphaState.value
            !sharedContentState.isMatchFound && transitionState?.isMainReaderTransition == true ->
              unmatchedAlphaState.value
            else -> 1f
          }
        }
      }

    FloatingBottomBarSharedTransition(
      modifier = modifier,
      shadowAlphaProvider = shadowAlphaProvider,
      surfaceAlphaProvider = surfaceAlphaProvider,
      contentAlphaProvider = contentAlphaProvider,
    )
  }
}

@Composable
internal fun rememberReaderTopBarOverlayModifier(enabled: Boolean = true): Modifier {
  val sharedTransitionScope = LocalSharedTransitionScope.current
  val animatedVisibilityScope = LocalPostSharedAnimatedVisibilityScope.current
  val transitionState = LocalPostSharedTransitionState.current
  if (!enabled || sharedTransitionScope == null || animatedVisibilityScope == null) {
    return Modifier
  }

  val alphaState =
    animatedVisibilityScope.transition.animateFloat(
      transitionSpec = {
        if (targetState == EnterExitState.Visible) {
          tween(durationMillis = 280, delayMillis = 60, easing = FastOutSlowInEasing)
        } else {
          tween(durationMillis = 180, easing = FastOutSlowInEasing)
        }
      },
      label = "readerTopBarAlpha",
    ) { state ->
      if (state == EnterExitState.Visible) 1f else 0f
    }
  val offsetState =
    animatedVisibilityScope.transition.animateDp(
      transitionSpec = { screenTransitionSpring(Dp.VisibilityThreshold) },
      label = "readerTopBarOffset",
    ) { state ->
      if (state == EnterExitState.Visible) 0.dp else -LightEntranceOffset
    }

  return with(sharedTransitionScope) {
    Modifier.renderInSharedTransitionScopeOverlay(
        zIndexInOverlay = READER_CHROME_OVERLAY_Z_INDEX,
        renderInOverlay = { isTransitionActive && transitionState?.isMainReaderTransition == true },
      )
      .graphicsLayer {
        if (transitionState?.isMainReaderTransition == true) {
          alpha = alphaState.value
          translationY = offsetState.value.toPx()
        }
      }
  }
}

@Composable
private fun rememberReaderContentRevealStates(
  animatedVisibilityScope: AnimatedVisibilityScope,
  labelPrefix: String,
): Pair<State<Float>, State<Dp>> {
  val alphaState =
    animatedVisibilityScope.transition.animateFloat(
      transitionSpec = {
        if (targetState == EnterExitState.Visible) {
          tween(durationMillis = 300, delayMillis = 60, easing = FastOutSlowInEasing)
        } else {
          tween(durationMillis = 200, easing = FastOutSlowInEasing)
        }
      },
      label = "${labelPrefix}Alpha",
    ) { state ->
      if (state == EnterExitState.Visible) 1f else 0f
    }
  val offsetState =
    animatedVisibilityScope.transition.animateDp(
      transitionSpec = { screenTransitionSpring(Dp.VisibilityThreshold) },
      label = "${labelPrefix}Offset",
    ) { state ->
      when (state) {
        EnterExitState.PreEnter -> LightEntranceOffset
        EnterExitState.Visible -> 0.dp
        EnterExitState.PostExit -> 0.dp
      }
    }
  return alphaState to offsetState
}

@Composable
internal fun rememberReaderBodyTransitionModifier(enabled: Boolean = true): Modifier {
  val sharedTransitionScope = LocalSharedTransitionScope.current
  val animatedVisibilityScope = LocalPostSharedAnimatedVisibilityScope.current
  val transitionState = LocalPostSharedTransitionState.current
  if (!enabled || sharedTransitionScope == null || animatedVisibilityScope == null) {
    return Modifier
  }

  val offsetState =
    animatedVisibilityScope.transition.animateDp(
      transitionSpec = { screenTransitionSpring(Dp.VisibilityThreshold) },
      label = "readerBodyOffset",
    ) { state ->
      when (state) {
        EnterExitState.PreEnter -> LightEntranceOffset
        EnterExitState.Visible -> 0.dp
        EnterExitState.PostExit -> 0.dp
      }
    }

  return Modifier.graphicsLayer {
    if (transitionState?.isMainReaderTransition == true) {
      translationY = offsetState.value.toPx()
    }
  }
}

@Composable
internal fun rememberReaderHeroChromeTransitionModifier(enabled: Boolean = true): Modifier {
  val sharedTransitionScope = LocalSharedTransitionScope.current
  val animatedVisibilityScope = LocalPostSharedAnimatedVisibilityScope.current
  val transitionState = LocalPostSharedTransitionState.current
  if (!enabled || sharedTransitionScope == null || animatedVisibilityScope == null) {
    return Modifier
  }

  val alphaState =
    animatedVisibilityScope.transition.animateFloat(
      transitionSpec = {
        if (targetState == EnterExitState.Visible) {
          tween(durationMillis = 260, delayMillis = 120, easing = FastOutSlowInEasing)
        } else {
          tween(durationMillis = 160, easing = FastOutSlowInEasing)
        }
      },
      label = "readerHeroChromeAlpha",
    ) { state ->
      if (state == EnterExitState.Visible) 1f else 0f
    }

  return Modifier.graphicsLayer {
    if (transitionState?.isMainReaderTransition == true) {
      alpha = alphaState.value
    }
  }
}
