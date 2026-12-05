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
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.compositionLocalWithComputedDefaultOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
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
  staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

internal val LocalPostSharedTransitionState =
  staticCompositionLocalOf<PostSharedTransitionState?> { null }

internal val ImageViewerBoundsTransform = BoundsTransform { _, _ ->
  spring(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 320f,
    visibilityThreshold = Rect.VisibilityThreshold,
  )
}

internal val ImageViewerCornerRadiusSpec: FiniteAnimationSpec<Dp> =
  spring(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 320f,
    visibilityThreshold = Dp.VisibilityThreshold,
  )

internal enum class PostSharedElementScope {
  Home,
  Bookmarks,
  Search,
}

internal fun ReaderScreenArgs.FromScreen.toSharedElementScope(): PostSharedElementScope? =
  when (this) {
    ReaderScreenArgs.FromScreen.Home -> PostSharedElementScope.Home
    ReaderScreenArgs.FromScreen.Bookmarks -> PostSharedElementScope.Bookmarks
    is ReaderScreenArgs.FromScreen.Search -> PostSharedElementScope.Search
    ReaderScreenArgs.FromScreen.UnreadWidget,
    ReaderScreenArgs.FromScreen.AudioPlayer -> null
  }

internal fun postContainerSharedElementKey(scope: PostSharedElementScope, postId: String): String =
  "post-container:${scope.name}:$postId"

internal fun postTitleSharedElementKey(scope: PostSharedElementScope, postId: String): String =
  "post-title:${scope.name}:$postId"

internal fun postImageSharedElementKey(scope: PostSharedElementScope, postId: String): String =
  "post-image:${scope.name}:$postId"

internal fun postActionBarSharedElementKey(scope: PostSharedElementScope, postId: String): String =
  "post-actions:${scope.name}:$postId"

internal fun ResolvedPost.readerHeroCornerRadius(): Dp =
  when {
    !audioUrl.isNullOrBlank() -> 24.dp
    UrlUtils.videoProviderName(link) != null -> 20.dp
    !imageUrl.isNullOrBlank() && UrlUtils.isUnconstrainedMedia(imageUrl!!) -> 8.dp
    else -> 28.dp
  }

@Stable
internal class PostSharedTransitionState(
  private val isTopScreenMainOrReaderProvider: (() -> Boolean)? = null
) {
  var isMainComposed by mutableStateOf(false)
    internal set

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
  private val sourceContainerCornerRadii = mutableMapOf<String, Dp>()

  fun onPostSelected(post: ResolvedPost) {
    initialPost = post
  }

  fun initialPostFor(postId: String): ResolvedPost? = initialPost?.takeIf { it.id == postId }

  fun clearInitialPost() {
    initialPost = null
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
    sourceImageCornerRadii[postId] ?: fallback

  fun registerSourceContainerCornerRadius(postId: String, cornerRadius: Dp) {
    sourceContainerCornerRadii[postId] = cornerRadius
  }

  fun unregisterSourceContainerCornerRadius(postId: String, cornerRadius: Dp) {
    if (sourceContainerCornerRadii[postId] == cornerRadius) {
      sourceContainerCornerRadii.remove(postId)
    }
  }

  fun sourceContainerCornerRadiusFor(postId: String, fallback: Dp = 24.dp): Dp =
    sourceContainerCornerRadii[postId] ?: fallback
}

@Immutable
internal data class ReaderInitialAppearance(
  val themeVariant: ThemeVariant,
  val appFont: AppFont,
  val readerFont: AppFont?,
  val fontScaleFactor: Float,
  val lineHeightScaleFactor: Float,
)

@Immutable
internal data class PostSharedImageTransition(
  val modifier: Modifier,
  val isOverlayTransitionActive: Boolean,
)

@Immutable
internal data class PostItemSharedContainerTransition(
  val modifier: Modifier,
  val nonSharedContentModifier: Modifier,
  val isOverlayTransitionActive: Boolean,
)

@Immutable
internal data class ReaderSharedContainerTransition(
  val modifier: Modifier,
  val isOverlayTransitionActive: Boolean,
)

private const val POST_SOURCE_CONTAINER_OVERLAY_Z_INDEX = 0f
private const val READER_CONTAINER_OVERLAY_Z_INDEX = 0.02f
private const val POST_TITLE_OVERLAY_Z_INDEX = 0.1f
private const val POST_ACTION_BAR_OVERLAY_Z_INDEX = 0.1f
private const val POST_IMAGE_OVERLAY_Z_INDEX = 0.2f
private const val READER_CHROME_OVERLAY_Z_INDEX = 1f

private val PostSharedElementBoundsTransform = BoundsTransform { _, _ ->
  spring(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 380f,
    visibilityThreshold = Rect.VisibilityThreshold,
  )
}

private val PostSharedElementCornerRadiusSpec: FiniteAnimationSpec<Dp> =
  spring(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 380f,
    visibilityThreshold = Dp.VisibilityThreshold,
  )

private val PostSharedContentEnter: EnterTransition =
  fadeIn(animationSpec = tween(durationMillis = 160))
private val PostSharedContentExit: ExitTransition =
  fadeOut(animationSpec = tween(durationMillis = 120))

private val ReaderContainerEnter: EnterTransition =
  fadeIn(animationSpec = tween(durationMillis = 150))
private val ReaderContainerExit: ExitTransition =
  fadeOut(animationSpec = tween(durationMillis = 150, delayMillis = 100))

private val ReaderChromeSlideEnterSpec: FiniteAnimationSpec<Float> =
  spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 380f)

private class AnimatedRoundedRectShape(private val cornerRadius: () -> Dp) : Shape {
  override fun createOutline(
    size: Size,
    layoutDirection: LayoutDirection,
    density: Density,
  ): Outline {
    val radiusPx =
      with(density) { cornerRadius().toPx() }.coerceIn(0f, minOf(size.width, size.height) / 2f)
    if (radiusPx <= 0f) return Outline.Rectangle(Rect(Offset.Zero, size))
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
}

private class ParentIntersectedShapeClip(private val clipShape: Shape) :
  SharedTransitionScope.OverlayClip {
  private val ownPath = Path()
  private val combinedPath = Path()

  override fun getClipPath(
    sharedContentState: SharedTransitionScope.SharedContentState,
    bounds: Rect,
    layoutDirection: LayoutDirection,
    density: Density,
  ): Path {
    ownPath.reset()
    ownPath.addOutline(clipShape.createOutline(bounds.size, layoutDirection, density))
    ownPath.translate(bounds.topLeft)
    val parentClip =
      sharedContentState.parentSharedContentState?.clipPathInOverlay ?: return ownPath
    combinedPath.reset()
    combinedPath.op(ownPath, parentClip, PathOperation.Intersect)
    return combinedPath
  }
}

@Composable
internal fun rememberPostSharedTitleModifier(
  scope: PostSharedElementScope?,
  postId: String,
  alignment: Alignment = Alignment.TopStart,
  overlayAlphaProvider: (() -> Float)? = null,
): Modifier {
  val sharedTransitionScope = LocalSharedTransitionScope.current
  val animatedVisibilityScope = LocalPostSharedAnimatedVisibilityScope.current
  if (scope == null || sharedTransitionScope == null || animatedVisibilityScope == null) {
    return Modifier
  }

  return with(sharedTransitionScope) {
    val sharedContentState =
      rememberSharedContentState(key = postTitleSharedElementKey(scope, postId))
    val resizeMode =
      remember(alignment) {
        SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.FillWidth, alignment)
      }
    Modifier.sharedBounds(
        sharedContentState = sharedContentState,
        animatedVisibilityScope = animatedVisibilityScope,
        enter = PostSharedContentEnter,
        exit = PostSharedContentExit,
        boundsTransform = PostSharedElementBoundsTransform,
        resizeMode = resizeMode,
        zIndexInOverlay = POST_TITLE_OVERLAY_Z_INDEX,
      )
      .then(
        if (overlayAlphaProvider != null) {
          Modifier.graphicsLayer {
            alpha =
              if (sharedContentState.isMatchFound && sharedTransitionScope.isTransitionActive) {
                overlayAlphaProvider()
              } else {
                1f
              }
          }
        } else {
          Modifier
        }
      )
  }
}

@Composable
internal fun rememberPostSharedActionBarModifier(
  scope: PostSharedElementScope?,
  postId: String,
  overlayAlphaProvider: (() -> Float)? = null,
  fadeWhenUnmatched: Boolean = false,
): Modifier {
  val sharedTransitionScope = LocalSharedTransitionScope.current
  val animatedVisibilityScope = LocalPostSharedAnimatedVisibilityScope.current
  val transitionState = LocalPostSharedTransitionState.current
  if (scope == null || sharedTransitionScope == null || animatedVisibilityScope == null) {
    return Modifier
  }

  return with(sharedTransitionScope) {
    val sharedContentState =
      rememberSharedContentState(key = postActionBarSharedElementKey(scope, postId))
    val resizeMode = remember {
      SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.FillWidth, Alignment.CenterStart)
    }
    val unmatchedRevealStates =
      if (fadeWhenUnmatched) {
        rememberReaderContentRevealStates(
          animatedVisibilityScope = animatedVisibilityScope,
          labelPrefix = "postSharedActionBarUnmatched",
        )
      } else {
        null
      }
    Modifier.sharedBounds(
        sharedContentState = sharedContentState,
        animatedVisibilityScope = animatedVisibilityScope,
        enter = PostSharedContentEnter,
        exit = PostSharedContentExit,
        boundsTransform = PostSharedElementBoundsTransform,
        resizeMode = resizeMode,
        zIndexInOverlay = POST_ACTION_BAR_OVERLAY_Z_INDEX,
      )
      .then(
        if (overlayAlphaProvider != null || unmatchedRevealStates != null) {
          Modifier.graphicsLayer {
            if (sharedContentState.isMatchFound) {
              if (overlayAlphaProvider != null && sharedTransitionScope.isTransitionActive) {
                alpha = overlayAlphaProvider()
              }
            } else if (
              unmatchedRevealStates != null && transitionState?.isMainReaderTransition == true
            ) {
              alpha = unmatchedRevealStates.first.value
              translationY = unmatchedRevealStates.second.value.toPx()
            }
          }
        } else {
          Modifier
        }
      )
  }
}

@Composable
internal fun rememberPostSharedImageTransition(
  scope: PostSharedElementScope?,
  postId: String,
  ownCornerRadius: Dp,
  peerCornerRadius: Dp,
  registerAsSource: Boolean = false,
  overlayAlphaProvider: (() -> Float)? = null,
  fadeWhenUnmatched: Boolean = !registerAsSource,
): PostSharedImageTransition {
  val transitionState = LocalPostSharedTransitionState.current
  if (registerAsSource && scope != null && transitionState != null) {
    DisposableEffect(transitionState, postId, ownCornerRadius) {
      transitionState.registerSourceImageCornerRadius(postId, ownCornerRadius)
      onDispose { transitionState.unregisterSourceImageCornerRadius(postId, ownCornerRadius) }
    }
  }

  val sharedTransitionScope = LocalSharedTransitionScope.current
  val animatedVisibilityScope = LocalPostSharedAnimatedVisibilityScope.current
  if (scope == null || sharedTransitionScope == null || animatedVisibilityScope == null) {
    return PostSharedImageTransition(modifier = Modifier, isOverlayTransitionActive = false)
  }

  return with(sharedTransitionScope) {
    val sharedContentState =
      rememberSharedContentState(key = postImageSharedElementKey(scope, postId))
    val cornerRadiusState =
      animatedVisibilityScope.transition.animateDp(
        transitionSpec = { PostSharedElementCornerRadiusSpec },
        label = "postSharedImageCornerRadius",
      ) { state ->
        if (state == EnterExitState.Visible) {
          ownCornerRadius
        } else {
          peerCornerRadius
        }
      }
    val clipShape =
      remember(cornerRadiusState) { AnimatedRoundedRectShape { cornerRadiusState.value } }
    val overlayClip = remember(clipShape) { ParentIntersectedShapeClip(clipShape) }
    val isOverlayTransitionActive =
      sharedContentState.isMatchFound && sharedTransitionScope.isTransitionActive
    val resizeMode = remember {
      SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.Crop, Alignment.Center)
    }
    val unmatchedRevealStates =
      if (fadeWhenUnmatched) {
        rememberReaderContentRevealStates(
          animatedVisibilityScope = animatedVisibilityScope,
          labelPrefix = "postSharedImageUnmatched",
        )
      } else {
        null
      }

    val modifier =
      Modifier.sharedBounds(
          sharedContentState = sharedContentState,
          animatedVisibilityScope = animatedVisibilityScope,
          enter = PostSharedContentEnter,
          exit = PostSharedContentExit,
          boundsTransform = PostSharedElementBoundsTransform,
          resizeMode = resizeMode,
          zIndexInOverlay = POST_IMAGE_OVERLAY_Z_INDEX,
          clipInOverlayDuringTransition = overlayClip,
        )
        .then(
          if (overlayAlphaProvider != null || unmatchedRevealStates != null) {
            Modifier.graphicsLayer {
              if (sharedContentState.isMatchFound) {
                if (overlayAlphaProvider != null && sharedTransitionScope.isTransitionActive) {
                  alpha = overlayAlphaProvider()
                }
              } else if (
                unmatchedRevealStates != null && transitionState?.isMainReaderTransition == true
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
      isOverlayTransitionActive = isOverlayTransitionActive,
    )
  }
}

@Composable
internal fun rememberPostItemSharedContainerTransition(
  scope: PostSharedElementScope?,
  postId: String,
  ownCornerRadius: Dp,
  backdropColor: () -> Color,
  drawOpaqueBackdrop: Boolean = true,
): PostItemSharedContainerTransition {
  val transitionState = LocalPostSharedTransitionState.current
  if (scope != null && transitionState != null) {
    DisposableEffect(transitionState, postId, ownCornerRadius) {
      transitionState.registerSourceContainerCornerRadius(postId, ownCornerRadius)
      onDispose { transitionState.unregisterSourceContainerCornerRadius(postId, ownCornerRadius) }
    }
  }

  val sharedTransitionScope = LocalSharedTransitionScope.current
  val animatedVisibilityScope = LocalPostSharedAnimatedVisibilityScope.current
  if (scope == null || sharedTransitionScope == null || animatedVisibilityScope == null) {
    return PostItemSharedContainerTransition(
      modifier = Modifier,
      nonSharedContentModifier = Modifier,
      isOverlayTransitionActive = false,
    )
  }

  return with(sharedTransitionScope) {
    val sharedContentState =
      rememberSharedContentState(key = postContainerSharedElementKey(scope, postId))
    val cornerRadiusState =
      animatedVisibilityScope.transition.animateDp(
        transitionSpec = { PostSharedElementCornerRadiusSpec },
        label = "postItemContainerCornerRadius",
      ) { state ->
        if (state == EnterExitState.Visible) ownCornerRadius else 0.dp
      }
    val clipShape =
      remember(cornerRadiusState) { AnimatedRoundedRectShape { cornerRadiusState.value } }
    val overlayClip =
      remember(sharedTransitionScope, clipShape) { sharedTransitionScope.OverlayClip(clipShape) }
    val nonSharedAlphaState =
      animatedVisibilityScope.transition.animateFloat(
        transitionSpec = {
          if (targetState == EnterExitState.Visible) {
            tween(durationMillis = 150, delayMillis = 150)
          } else {
            tween(durationMillis = 90)
          }
        },
        label = "postItemNonSharedContentAlpha",
      ) { state ->
        if (state == EnterExitState.Visible) 1f else 0f
      }
    val isOverlayTransitionActive =
      sharedContentState.isMatchFound && sharedTransitionScope.isTransitionActive

    val modifier =
      Modifier.sharedBounds(
          sharedContentState = sharedContentState,
          animatedVisibilityScope = animatedVisibilityScope,
          enter = EnterTransition.None,
          exit = ExitTransition.None,
          boundsTransform = PostSharedElementBoundsTransform,
          resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
          zIndexInOverlay = POST_SOURCE_CONTAINER_OVERLAY_Z_INDEX,
          clipInOverlayDuringTransition = overlayClip,
        )
        .then(
          if (drawOpaqueBackdrop) {
            Modifier.drawBehind {
              if (sharedContentState.isMatchFound && sharedTransitionScope.isTransitionActive) {
                drawRect(backdropColor())
              }
            }
          } else {
            Modifier
          }
        )
        .skipToLookaheadSize(
          enabled = { sharedContentState.isMatchFound && sharedTransitionScope.isTransitionActive }
        )

    val nonSharedContentModifier =
      Modifier.graphicsLayer {
        alpha = if (sharedContentState.isMatchFound) nonSharedAlphaState.value else 1f
      }

    PostItemSharedContainerTransition(
      modifier = modifier,
      nonSharedContentModifier = nonSharedContentModifier,
      isOverlayTransitionActive = isOverlayTransitionActive,
    )
  }
}

@Composable
internal fun rememberReaderSharedContainerTransition(
  scope: PostSharedElementScope?,
  postId: String,
  backdropColor: () -> Color,
): ReaderSharedContainerTransition {
  val sharedTransitionScope = LocalSharedTransitionScope.current
  val animatedVisibilityScope = LocalPostSharedAnimatedVisibilityScope.current
  if (
    scope == null ||
      postId.isBlank() ||
      sharedTransitionScope == null ||
      animatedVisibilityScope == null
  ) {
    return ReaderSharedContainerTransition(
      modifier = Modifier.drawBehind { drawRect(backdropColor()) },
      isOverlayTransitionActive = false,
    )
  }

  val peerCornerRadius =
    LocalPostSharedTransitionState.current?.sourceContainerCornerRadiusFor(postId) ?: 24.dp

  return with(sharedTransitionScope) {
    val sharedContentState =
      rememberSharedContentState(key = postContainerSharedElementKey(scope, postId))
    val cornerRadiusState =
      animatedVisibilityScope.transition.animateDp(
        transitionSpec = { PostSharedElementCornerRadiusSpec },
        label = "readerContainerCornerRadius",
      ) { state ->
        if (state == EnterExitState.Visible) 0.dp else peerCornerRadius
      }
    val clipShape =
      remember(cornerRadiusState) { AnimatedRoundedRectShape { cornerRadiusState.value } }
    val overlayClip =
      remember(sharedTransitionScope, clipShape) { sharedTransitionScope.OverlayClip(clipShape) }
    val isOverlayTransitionActive =
      sharedContentState.isMatchFound && sharedTransitionScope.isTransitionActive

    val modifier =
      Modifier.sharedBounds(
          sharedContentState = sharedContentState,
          animatedVisibilityScope = animatedVisibilityScope,
          enter = ReaderContainerEnter,
          exit = ReaderContainerExit,
          boundsTransform = PostSharedElementBoundsTransform,
          resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
          zIndexInOverlay = READER_CONTAINER_OVERLAY_Z_INDEX,
          clipInOverlayDuringTransition = overlayClip,
        )
        .drawBehind { drawRect(backdropColor()) }
        .skipToLookaheadSize(
          enabled = { sharedContentState.isMatchFound && sharedTransitionScope.isTransitionActive }
        )

    ReaderSharedContainerTransition(
      modifier = modifier,
      isOverlayTransitionActive = isOverlayTransitionActive,
    )
  }
}

@Composable
internal fun rememberReaderBottomBarOverlayModifier(enabled: Boolean = true): Modifier {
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
          tween(durationMillis = 200, delayMillis = 60)
        } else {
          tween(durationMillis = 120)
        }
      },
      label = "readerBottomBarAlpha",
    ) { state ->
      if (state == EnterExitState.Visible) 1f else 0f
    }
  val slideFractionState =
    animatedVisibilityScope.transition.animateFloat(
      transitionSpec = {
        if (targetState == EnterExitState.Visible) {
          ReaderChromeSlideEnterSpec
        } else {
          tween(durationMillis = 180)
        }
      },
      label = "readerBottomBarSlide",
    ) { state ->
      if (state == EnterExitState.Visible) 0f else 1f
    }

  return with(sharedTransitionScope) {
    Modifier.renderInSharedTransitionScopeOverlay(
        zIndexInOverlay = READER_CHROME_OVERLAY_Z_INDEX,
        renderInOverlay = { isTransitionActive && transitionState?.isMainReaderTransition == true },
      )
      .graphicsLayer {
        if (transitionState?.isMainReaderTransition == true) {
          alpha = alphaState.value
          translationY = size.height * 1.15f * slideFractionState.value
        }
      }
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
          tween(durationMillis = 200, delayMillis = 40)
        } else {
          tween(durationMillis = 120)
        }
      },
      label = "readerTopBarAlpha",
    ) { state ->
      if (state == EnterExitState.Visible) 1f else 0f
    }
  val slideFractionState =
    animatedVisibilityScope.transition.animateFloat(
      transitionSpec = {
        if (targetState == EnterExitState.Visible) {
          ReaderChromeSlideEnterSpec
        } else {
          tween(durationMillis = 180)
        }
      },
      label = "readerTopBarSlide",
    ) { state ->
      if (state == EnterExitState.Visible) 0f else 1f
    }

  return with(sharedTransitionScope) {
    Modifier.renderInSharedTransitionScopeOverlay(
        zIndexInOverlay = READER_CHROME_OVERLAY_Z_INDEX,
        renderInOverlay = { isTransitionActive && transitionState?.isMainReaderTransition == true },
      )
      .graphicsLayer {
        if (transitionState?.isMainReaderTransition == true) {
          alpha = alphaState.value
          translationY = -size.height * 0.4f * slideFractionState.value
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
          tween(durationMillis = 200, delayMillis = 70)
        } else {
          tween(durationMillis = 100)
        }
      },
      label = "${labelPrefix}Alpha",
    ) { state ->
      if (state == EnterExitState.Visible) 1f else 0f
    }
  val offsetState =
    animatedVisibilityScope.transition.animateDp(
      transitionSpec = {
        if (targetState == EnterExitState.Visible) {
          PostSharedElementCornerRadiusSpec
        } else {
          tween(durationMillis = 140)
        }
      },
      label = "${labelPrefix}Offset",
    ) { state ->
      when (state) {
        EnterExitState.PreEnter -> 28.dp
        EnterExitState.Visible -> 0.dp
        EnterExitState.PostExit -> 20.dp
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

  val (alphaState, offsetState) =
    rememberReaderContentRevealStates(
      animatedVisibilityScope = animatedVisibilityScope,
      labelPrefix = "readerBody",
    )

  return Modifier.graphicsLayer {
    if (transitionState?.isMainReaderTransition == true) {
      alpha = alphaState.value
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
          tween(durationMillis = 180, delayMillis = 90)
        } else {
          tween(durationMillis = 90)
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
