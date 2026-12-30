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

package dev.sasikanth.rss.reader.reader.page.ui

import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage as CoilAsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size as CoilSize
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.components.image.resolveCachedImageMemoryKey
import dev.sasikanth.rss.reader.components.shaders.rememberEInkHalftoneEffect
import dev.sasikanth.rss.reader.home.ui.postListImageMemoryCacheKey
import dev.sasikanth.rss.reader.reader.ui.ImageClickEvent
import dev.sasikanth.rss.reader.ui.AnimatedRoundedRectShape
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.ImageViewerBoundsTransform
import dev.sasikanth.rss.reader.ui.ImageViewerCornerRadiusSpec
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.LocalNavAnimatedContentScopeOrNull
import dev.sasikanth.rss.reader.ui.LocalPostSharedTransitionState
import dev.sasikanth.rss.reader.ui.LocalSharedTransitionScope
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.animatedRoundedCornerClip
import dev.sasikanth.rss.reader.utils.LocalBlockImage

@Composable
internal fun PodcastArtworkHero(
  postId: String,
  artworkUrl: String?,
  feedIcon: String,
  feedHomepageLink: String,
  showFeedFavIcon: Boolean,
  modifier: Modifier = Modifier,
  size: Dp = 224.dp,
  fallbackPlaceholderUrl: String? = null,
  externalCornerRadiusProvider: (() -> Dp)? = null,
  suppressDecoration: Boolean = false,
  onImageClick: ((ImageClickEvent) -> Unit)? = null,
) {
  val colorScheme = AppTheme.colorScheme
  val isEInkMode = LocalEInkMode.current.enabled
  val halftoneEffect = rememberEInkHalftoneEffect()
  val shouldBlockImage = LocalBlockImage.current
  val context = LocalPlatformContext.current
  var isHighResLoaded by remember(artworkUrl) { mutableStateOf(false) }
  var hasLoadFailedOrLowRes by remember(artworkUrl) { mutableStateOf(false) }

  val canDisplayArtwork = !artworkUrl.isNullOrBlank() && !shouldBlockImage
  val memoryCacheKey =
    remember(artworkUrl) {
      artworkUrl?.let { "$it#${HeroRequestSize.width}x${HeroRequestSize.height}" }
    }
  val warmPlaceholderKey =
    remember(context, artworkUrl, memoryCacheKey, fallbackPlaceholderUrl) {
      resolveCachedImageMemoryKey(
        context = context,
        candidateKeys =
          listOfNotNull(
            memoryCacheKey,
            artworkUrl?.let(::postListImageMemoryCacheKey),
            fallbackPlaceholderUrl?.let(::postListImageMemoryCacheKey),
            artworkUrl,
            fallbackPlaceholderUrl,
          ),
      )
    }
  val showArtwork =
    canDisplayArtwork && (isHighResLoaded || (warmPlaceholderKey != null && !hasLoadFailedOrLowRes))
  val artworkAlpha by
    animateFloatAsState(
      targetValue = if (showArtwork) 1f else 0f,
      animationSpec = if (isEInkMode) snap() else tween(durationMillis = 220),
      label = "podcastHeroArtworkAlpha",
    )
  val sharedElementKey =
    remember(postId, artworkUrl) { artworkUrl?.let { "podcast-hero:$postId:$it" } }

  val sharedTransitionScope = LocalSharedTransitionScope.current
  val animatedVisibilityScope = LocalNavAnimatedContentScopeOrNull.current
  val postSharedTransitionState = LocalPostSharedTransitionState.current
  val canShareWithImageViewer =
    canDisplayArtwork &&
      isHighResLoaded &&
      sharedElementKey != null &&
      sharedTransitionScope != null &&
      animatedVisibilityScope != null
  val sharedContentState =
    if (canShareWithImageViewer) {
      with(sharedTransitionScope) { rememberSharedContentState(key = sharedElementKey) }
    } else {
      null
    }
  val isMatchingImageViewer =
    canShareWithImageViewer &&
      (postSharedTransitionState?.activeImageViewerKey == sharedElementKey ||
        sharedContentState?.isMatchFound == true)
  val viewerCornerRadiusState =
    if (canShareWithImageViewer) {
      animatedVisibilityScope.transition.animateDp(
        transitionSpec = { ImageViewerCornerRadiusSpec },
        label = "podcastHeroCornerRadius",
      ) { state ->
        if (state != EnterExitState.Visible && isMatchingImageViewer) {
          0.dp
        } else {
          HeroCornerRadius
        }
      }
    } else {
      null
    }
  val sharedElementModifier =
    if (canShareWithImageViewer && sharedContentState != null) {
      with(sharedTransitionScope) {
        Modifier.sharedElement(
          sharedContentState = sharedContentState,
          animatedVisibilityScope = animatedVisibilityScope,
          boundsTransform = ImageViewerBoundsTransform,
        )
      }
    } else {
      Modifier
    }

  val effectiveCornerRadiusProvider: () -> Dp =
    remember(viewerCornerRadiusState, externalCornerRadiusProvider) {
      {
        val viewerRadius = viewerCornerRadiusState?.value
        if (viewerRadius != null && viewerRadius != HeroCornerRadius) {
          viewerRadius
        } else {
          externalCornerRadiusProvider?.invoke() ?: HeroCornerRadius
        }
      }
    }
  val effectiveClipShape =
    remember(effectiveCornerRadiusProvider) {
      AnimatedRoundedRectShape(effectiveCornerRadiusProvider)
    }
  val clipModifier =
    remember(effectiveClipShape, effectiveCornerRadiusProvider) {
      Modifier.animatedRoundedCornerClip(effectiveClipShape, effectiveCornerRadiusProvider)
    }

  val clickModifier =
    if (
      artworkUrl != null &&
        !shouldBlockImage &&
        isHighResLoaded &&
        onImageClick != null &&
        sharedElementKey != null
    ) {
      Modifier.clickable(role = Role.Image) {
        onImageClick(
          ImageClickEvent(
            imageUrl = artworkUrl,
            sharedElementKey = sharedElementKey,
            memoryCacheKey = memoryCacheKey,
            sourceCornerRadiusDp = HeroCornerRadius.value,
            sourceAspectRatio = 1f,
          )
        )
      }
    } else {
      Modifier
    }

  val isDarkTheme = AppTheme.isDark
  val shouldSuppressDecoration =
    suppressDecoration || (isMatchingImageViewer && sharedTransitionScope.isTransitionActive)
  val shadowAlpha by
    animateFloatAsState(
      targetValue = if (isEInkMode || shouldSuppressDecoration) 0f else 1f,
      animationSpec =
        if (isEInkMode) snap() else tween(durationMillis = 220, easing = FastOutSlowInEasing),
      label = "podcastArtworkShadowAlpha",
    )

  Box(
    modifier =
      modifier
        .size(size)
        .dropShadow(shape = effectiveClipShape) {
          color = Color.Black.copy(alpha = (if (isDarkTheme) 0.42f else 0.20f) * shadowAlpha)
          offset = Offset(0f, 8.dp.toPx())
          radius = 18.dp.toPx()
          spread = 0f
        }
        .dropShadow(shape = effectiveClipShape) {
          color = Color.Black.copy(alpha = (if (isDarkTheme) 0.22f else 0.08f) * shadowAlpha)
          offset = Offset(0f, 2.dp.toPx())
          radius = 5.dp.toPx()
          spread = 0f
        }
        .then(sharedElementModifier)
        .then(clipModifier)
        .then(
          if (shouldSuppressDecoration) {
            Modifier
          } else {
            Modifier.border(
              width = 1.dp,
              color = colorScheme.outlineVariant.copy(alpha = 0.4f),
              shape = effectiveClipShape,
            )
          }
        )
        .then(clickModifier),
    contentAlignment = Alignment.Center,
  ) {
    StudioTonalFallbackCard(
      feedIcon = feedIcon,
      feedHomepageLink = feedHomepageLink,
      showFeedFavIcon = showFeedFavIcon,
      modifier = Modifier.fillMaxSize(),
    )

    if (canDisplayArtwork) {
      val model =
        remember(context, artworkUrl, memoryCacheKey, warmPlaceholderKey) {
          ImageRequest.Builder(context)
            .data(artworkUrl)
            .size(HeroRequestSize)
            .diskCacheKey(artworkUrl)
            .apply {
              memoryCacheKey?.let { memoryCacheKey(it) }
              warmPlaceholderKey?.let { placeholderMemoryCacheKey(it) }
            }
            .crossfade(false)
            .build()
        }

      CoilAsyncImage(
        model = model,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        colorFilter = halftoneEffect.fallbackColorFilter,
        modifier =
          Modifier.fillMaxSize().graphicsLayer {
            alpha = artworkAlpha
            renderEffect = halftoneEffect.renderEffect
          },
        onState = { state ->
          when (state) {
            is AsyncImagePainter.State.Success -> {
              val image = state.result.image
              val highRes = maxOf(image.width, image.height) >= MIN_HIGH_RES_ARTWORK_PX
              isHighResLoaded = highRes
              hasLoadFailedOrLowRes = !highRes
            }
            is AsyncImagePainter.State.Error -> {
              isHighResLoaded = false
              hasLoadFailedOrLowRes = true
            }
            else -> Unit
          }
        },
      )
    }
  }
}

@Composable
private fun StudioTonalFallbackCard(
  feedIcon: String,
  feedHomepageLink: String,
  showFeedFavIcon: Boolean,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme

  Box(
    modifier =
      modifier.drawWithCache {
        val gradient =
          Brush.linearGradient(
            colors = listOf(colorScheme.primaryContainer, colorScheme.surfaceContainerHigh),
            start = Offset.Zero,
            end = Offset(size.width, size.height),
          )
        val ringColor = colorScheme.onPrimaryContainer.copy(alpha = 0.08f)
        val ringStroke = Stroke(width = 1.5.dp.toPx())
        val minDim = size.minDimension
        val ringRadii = floatArrayOf(minDim * 0.24f, minDim * 0.36f, minDim * 0.48f, minDim * 0.60f)

        onDrawBehind {
          drawRect(brush = gradient)
          for (radius in ringRadii) {
            drawCircle(color = ringColor, radius = radius, center = center, style = ringStroke)
          }
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier = Modifier.background(colorScheme.surface, FallbackIconShape).padding(2.dp),
      contentAlignment = Alignment.Center,
    ) {
      FeedIcon(
        icon = feedIcon,
        homepageLink = feedHomepageLink,
        showFeedFavIcon = showFeedFavIcon,
        contentDescription = null,
        modifier = Modifier.size(56.dp),
      )
    }
  }
}

private val HeroCornerRadius = 24.dp
private val FallbackIconShape = SmoothRoundedCornerShape(16.dp)
private val HeroRequestSize = CoilSize(800, 800)
private const val MIN_HIGH_RES_ARTWORK_PX = 128
