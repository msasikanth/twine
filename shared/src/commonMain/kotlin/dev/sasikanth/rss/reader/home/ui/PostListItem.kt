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

@file:OptIn(ExperimentalFoundationApi::class)

package dev.sasikanth.rss.reader.home.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as ComposeSize
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import coil3.compose.AsyncImage as CoilAsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size
import dev.sasikanth.rss.reader.components.image.AsyncImage
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.components.image.asyncImageMemoryCacheKey
import dev.sasikanth.rss.reader.components.image.resolveCachedImageMemoryKey
import dev.sasikanth.rss.reader.core.model.local.PostFlag
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.reader.resolvePostListImageUrl
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.readerHeroCornerRadius
import dev.sasikanth.rss.reader.ui.rememberPostItemSharedContainerTransition
import dev.sasikanth.rss.reader.ui.rememberPostSharedActionBarModifier
import dev.sasikanth.rss.reader.ui.rememberPostSharedImageTransition
import dev.sasikanth.rss.reader.ui.rememberPostSharedTitleModifier
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.LocalWindowSizeClass
import dev.sasikanth.rss.reader.utils.disableAnimation
import dev.sasikanth.rss.reader.utils.formatRelativeTime
import dev.sasikanth.rss.reader.utils.onDesktopContextMenu
import dev.sasikanth.rss.reader.utils.truncateForDisplay
import kotlin.math.roundToInt
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn

private val PostListExpandedPadding = PaddingValues(horizontal = 64.dp)
private val PostListCompactPadding = PaddingValues(0.dp)
private val CompactPostListExpandedPadding = PaddingValues(horizontal = 128.dp, vertical = 12.dp)
private val CompactPostListDefaultPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp)
private val PostItemCornerRadius = 24.dp
private val PostItemHighlightHorizontalPadding = 8.dp
private val PostItemShape = RoundedCornerShape(PostItemCornerRadius)
private val ExpandedPostItemCornerRadius = 32.dp
private val ExpandedPostItemShape = RoundedCornerShape(ExpandedPostItemCornerRadius)
private val ExpandedPostImageCornerRadius = 20.dp
private val ExpandedPostImageShape = RoundedCornerShape(ExpandedPostImageCornerRadius)
private val FeedIconShape = RoundedCornerShape(25)
private val PostListImageSize = Size(256, 256)

internal fun postListImageMemoryCacheKey(url: String): String =
  asyncImageMemoryCacheKey(url, PostListImageSize)

internal val postListPadding: PaddingValues
  @Composable
  @ReadOnlyComposable
  get() {
    val sizeClass = LocalWindowSizeClass.current
    return when {
      sizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND) ->
        PostListExpandedPadding
      else -> PostListCompactPadding
    }
  }

internal val compactPostListPadding: PaddingValues
  @Composable
  @ReadOnlyComposable
  get() {
    val sizeClass = LocalWindowSizeClass.current
    return when {
      sizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND) ->
        CompactPostListExpandedPadding
      else -> CompactPostListDefaultPadding
    }
  }

private class LazyFloatAnimTracker(
  var lastTarget: Float,
  var hasChanged: Boolean = false,
  var animatable: Animatable<Float, AnimationVector1D>? = null,
)

@Composable
private fun rememberLazyAnimatedFloat(key: Any, targetValue: Float): State<Float> {
  val state = remember(key) { mutableFloatStateOf(targetValue) }
  val tracker = remember(key) { LazyFloatAnimTracker(targetValue) }
  if (tracker.lastTarget != targetValue) {
    tracker.hasChanged = true
    tracker.lastTarget = targetValue
  }
  if (tracker.hasChanged) {
    LaunchedEffect(key, targetValue) {
      val anim = tracker.animatable ?: Animatable(state.floatValue).also { tracker.animatable = it }
      anim.animateTo(targetValue) { state.floatValue = value }
    }
  }
  return state
}

@Composable
private inline fun DesktopContextMenuHost(
  isDesktop: Boolean,
  modifier: Modifier,
  contextMenuOffset: Offset?,
  postLink: String,
  postRead: Boolean,
  config: PostMetadataConfig,
  showDropdown: Boolean,
  noinline onDismissRequest: () -> Unit,
  noinline onTogglePostRead: () -> Unit,
  noinline onMarkAboveAsRead: (() -> Unit)? = null,
  noinline onMarkBelowAsRead: (() -> Unit)? = null,
  content: @Composable (Modifier) -> Unit,
) {
  if (isDesktop) {
    Box(modifier = Modifier.then(modifier)) {
      content(Modifier)

      contextMenuOffset?.let { offset ->
        Box(
          modifier = Modifier.offset { IntOffset(offset.x.roundToInt(), offset.y.roundToInt()) }
        ) {
          PostActionsContextMenu(
            postLink = postLink,
            postRead = postRead,
            config = config,
            expanded = showDropdown,
            onDismissRequest = onDismissRequest,
            togglePostReadClick = onTogglePostRead,
            onMarkAboveAsRead = onMarkAboveAsRead,
            onMarkBelowAsRead = onMarkBelowAsRead,
          )
        }
      }
    }
  } else {
    content(modifier)
  }
}

@Composable
internal fun ExpandedPostListItem(
  item: ResolvedPost,
  onClick: () -> Unit,
  onPostBookmarkClick: () -> Unit,
  onPostCommentsClick: () -> Unit,
  onPostSourceClick: () -> Unit,
  updatePostReadStatus: (updatedReadStatus: Boolean) -> Unit,
  modifier: Modifier = Modifier,
  reduceReadItemAlpha: Boolean = false,
  highlighted: Boolean = false,
  postMetadataConfig: PostMetadataConfig = PostMetadataConfig.DEFAULT,
  contentPadding: PaddingValues = postListPadding,
  blockImages: Boolean = LocalBlockImage.current,
  applyHorizontalSystemBarInsets: Boolean = true,
  actionLabels: PostActionLabels? = null,
  sharedElementScope: PostSharedElementScope? = null,
  onMarkAboveAsRead: (() -> Unit)? = null,
  onMarkBelowAsRead: (() -> Unit)? = null,
) {
  var readStatus by remember(item.id, item.read) { mutableStateOf(item.read) }
  val readAlpha =
    rememberLazyAnimatedFloat(
      key = item.id,
      targetValue =
        if (readStatus && reduceReadItemAlpha) Constants.ITEM_READ_ALPHA
        else Constants.ITEM_UNREAD_ALPHA,
    )
  var showDropdown by remember(item.id) { mutableStateOf(false) }
  var contextMenuOffset by remember(item.id) { mutableStateOf<Offset?>(null) }
  val thumbnailUrl =
    remember(item.imageUrl, item.audioUrl, item.feedCoverArtUrl) { item.resolvePostListImageUrl() }
  val displayTitle =
    remember(item.title, item.description) {
      item.title.ifBlank { item.description }.truncateForDisplay()
    }
  val displayDescription = remember(item.description) { item.description.truncateForDisplay() }
  val highlightAlpha =
    rememberLazyAnimatedFloat(key = item.id, targetValue = if (highlighted) 1f else 0f)
  val colorScheme = AppTheme.colorScheme
  val unreadCutoutColor =
    remember(colorScheme, highlightAlpha) {
      {
        val currentHighlightAlpha = highlightAlpha.value
        if (currentHighlightAlpha > 0f) {
          colorScheme.surfaceContainerHighest
            .copy(alpha = currentHighlightAlpha)
            .compositeOver(colorScheme.backdrop)
        } else {
          colorScheme.backdrop
        }
      }
    }
  val horizontalInsetsModifier =
    if (applyHorizontalSystemBarInsets) {
      val systemBars = WindowInsets.systemBars
      val horizontalInsets = remember(systemBars) { systemBars.only(WindowInsetsSides.Horizontal) }
      Modifier.windowInsetsPadding(horizontalInsets)
    } else {
      Modifier
    }

  DesktopContextMenuHost(
    isDesktop = platform is Platform.Desktop,
    modifier = modifier,
    contextMenuOffset = contextMenuOffset,
    postLink = item.link,
    postRead = readStatus,
    config = postMetadataConfig,
    showDropdown = showDropdown,
    onDismissRequest = {
      showDropdown = false
      contextMenuOffset = null
    },
    onTogglePostRead = {
      readStatus = !readStatus
      updatePostReadStatus(readStatus)
    },
    onMarkAboveAsRead = onMarkAboveAsRead,
    onMarkBelowAsRead = onMarkBelowAsRead,
  ) { itemModifier ->
    val containerTransition =
      rememberPostItemSharedContainerTransition(
        scope = sharedElementScope,
        postId = item.id,
        ownCornerRadius = ExpandedPostItemCornerRadius,
        backdropColor = { colorScheme.backdrop },
        drawOpaqueBackdrop = true,
      )

    Column(
      modifier =
        itemModifier
          .then(horizontalInsetsModifier)
          .padding(contentPadding)
          .padding(horizontal = PostItemHighlightHorizontalPadding)
          .clip(ExpandedPostItemShape)
          .combinedClickable(onClick = onClick, onLongClick = { showDropdown = true })
          .onDesktopContextMenu { offset ->
            contextMenuOffset = offset
            showDropdown = true
          }
          .then(containerTransition.modifier)
          .drawWithCache {
            val cornerRadius = CornerRadius(ExpandedPostItemCornerRadius.toPx())
            onDrawBehind {
              val currentHighlightAlpha = highlightAlpha.value
              if (currentHighlightAlpha > 0f) {
                drawRoundRect(
                  color = colorScheme.surfaceContainerHighest.copy(alpha = currentHighlightAlpha),
                  cornerRadius = cornerRadius,
                )
              }
            }
          }
          .then(
            if (reduceReadItemAlpha) {
              Modifier.graphicsLayer {
                this.alpha = readAlpha.value
                compositingStrategy = CompositingStrategy.ModulateAlpha
              }
            } else {
              Modifier
            }
          )
          .semantics { contentDescription = displayTitle }
          .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 8.dp)
    ) {
      val overlayAlphaProvider: (() -> Float)? =
        if (reduceReadItemAlpha) ({ readAlpha.value }) else null
      val titleSharedModifier =
        rememberPostSharedTitleModifier(
          scope = sharedElementScope,
          postId = item.id,
          overlayAlphaProvider = overlayAlphaProvider,
        )
      val actionBarSharedModifier =
        rememberPostSharedActionBarModifier(
          scope = sharedElementScope,
          postId = item.id,
          overlayAlphaProvider = overlayAlphaProvider,
        )

      if (!blockImages && thumbnailUrl != null) {
        val url = thumbnailUrl
        val sizeClass = LocalWindowSizeClass.current
        val imageMaxHeight =
          when {
            sizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND) ->
              360.dp
            sizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND) ->
              250.dp
            else -> Dp.Unspecified
          }
        val imageTransition =
          rememberPostSharedImageTransition(
            scope = sharedElementScope,
            postId = item.id,
            ownCornerRadius = ExpandedPostImageCornerRadius,
            peerCornerRadius = item.readerHeroCornerRadius(),
            registerAsSource = true,
            overlayAlphaProvider = overlayAlphaProvider,
          )
        val context = LocalPlatformContext.current
        val memoryCacheKey =
          remember(url) { featuredImageMemoryCacheKey(url, unlockAspectRatio = false) }
        val fallbackPlaceholderKey =
          remember(context, url, memoryCacheKey) {
            resolveCachedImageMemoryKey(
              context = context,
              candidateKeys = listOf(memoryCacheKey, postListImageMemoryCacheKey(url), url),
            )
          }
        val model =
          remember(context, url, memoryCacheKey, fallbackPlaceholderKey) {
            ImageRequest.Builder(context)
              .data(url)
              .size(FeaturedCardImageSize)
              .diskCacheKey(url)
              .memoryCacheKey(memoryCacheKey)
              .disableAnimation()
              .apply { fallbackPlaceholderKey?.let { placeholderMemoryCacheKey(it) } }
              .crossfade(fallbackPlaceholderKey == null)
              .build()
          }

        Box(
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(max = imageMaxHeight)
              .aspectRatio(16f / 9f)
              .then(imageTransition.modifier)
        ) {
          CoilAsyncImage(
            model = model,
            modifier =
              Modifier.fillMaxSize()
                .then(
                  if (imageTransition.isOverlayTransitionActive) {
                    Modifier
                  } else {
                    Modifier.clip(ExpandedPostImageShape)
                  }
                )
                .drawBehind { drawRect(colorScheme.settledOnSurface.copy(alpha = 0.16f)) },
            contentDescription = null,
            contentScale = ContentScale.Crop,
          )
        }

        Spacer(Modifier.requiredHeight(14.dp))
      }

      Text(
        modifier = titleSharedModifier,
        style = MaterialTheme.typography.headlineSmall,
        text = displayTitle,
        color = { colorScheme.onSurface },
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
      )

      if (displayDescription.isNotBlank()) {
        Spacer(Modifier.requiredHeight(6.dp))

        Text(
          modifier = containerTransition.nonSharedContentModifier,
          style = MaterialTheme.typography.bodyMedium,
          text = displayDescription,
          color = { colorScheme.onSurfaceVariant },
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Spacer(Modifier.requiredHeight(8.dp))

      val relativeTimestamp = item.date.formatRelativeTime()
      PostActionBar(
        modifier = actionBarSharedModifier,
        feedName = item.feedName,
        feedIcon = item.feedIcon,
        feedHomepageLink = item.feedHomepageLink,
        showFeedFavIcon = item.showFeedFavIcon,
        postRead = readStatus,
        postRelativeTimestamp = relativeTimestamp,
        postLink = item.link,
        postBookmarked = item.bookmarked,
        commentsLink = item.commentsLink,
        postReadingTimeEstimate = item.feedContentReadingTime ?: 0,
        onBookmarkClick = onPostBookmarkClick,
        onCommentsClick = onPostCommentsClick,
        onTogglePostReadClick = {
          readStatus = !readStatus
          updatePostReadStatus(readStatus)
        },
        showDropdown = contextMenuOffset == null && showDropdown,
        onDropdownChange = { showDropdown = it },
        config = postMetadataConfig,
        onSourceClick = onPostSourceClick,
        actionLabels = actionLabels,
        unreadIndicatorCutoutColor = unreadCutoutColor,
        onMarkAboveAsRead = onMarkAboveAsRead,
        onMarkBelowAsRead = onMarkBelowAsRead,
      )
    }
  }
}

@Composable
internal fun PostListItem(
  item: ResolvedPost,
  onClick: () -> Unit,
  onPostBookmarkClick: () -> Unit,
  onPostCommentsClick: () -> Unit,
  onPostSourceClick: () -> Unit,
  updatePostReadStatus: (updatedReadStatus: Boolean) -> Unit,
  modifier: Modifier = Modifier,
  reduceReadItemAlpha: Boolean = false,
  highlighted: Boolean = false,
  postMetadataConfig: PostMetadataConfig = PostMetadataConfig.DEFAULT,
  contentPadding: PaddingValues = postListPadding,
  blockImages: Boolean = LocalBlockImage.current,
  applyHorizontalSystemBarInsets: Boolean = true,
  actionLabels: PostActionLabels? = null,
  sharedElementScope: PostSharedElementScope? = null,
  onMarkAboveAsRead: (() -> Unit)? = null,
  onMarkBelowAsRead: (() -> Unit)? = null,
) {
  var readStatus by remember(item.id, item.read) { mutableStateOf(item.read) }
  val readAlpha =
    rememberLazyAnimatedFloat(
      key = item.id,
      targetValue =
        if (readStatus && reduceReadItemAlpha) Constants.ITEM_READ_ALPHA
        else Constants.ITEM_UNREAD_ALPHA,
    )
  var showDropdown by remember(item.id) { mutableStateOf(false) }
  var contextMenuOffset by remember(item.id) { mutableStateOf<Offset?>(null) }
  val thumbnailUrl =
    remember(item.imageUrl, item.audioUrl, item.feedCoverArtUrl) { item.resolvePostListImageUrl() }
  val showImage = thumbnailUrl != null && !blockImages
  val displayTitle =
    remember(item.title, item.description) {
      item.title.ifBlank { item.description }.truncateForDisplay()
    }
  val highlightAlpha =
    rememberLazyAnimatedFloat(key = item.id, targetValue = if (highlighted) 1f else 0f)
  val colorScheme = AppTheme.colorScheme
  val unreadCutoutColor =
    remember(colorScheme, highlightAlpha) {
      {
        val currentHighlightAlpha = highlightAlpha.value
        if (currentHighlightAlpha > 0f) {
          colorScheme.surfaceContainerHighest
            .copy(alpha = currentHighlightAlpha)
            .compositeOver(colorScheme.backdrop)
        } else {
          colorScheme.backdrop
        }
      }
    }
  val horizontalInsetsModifier =
    if (applyHorizontalSystemBarInsets) {
      val systemBars = WindowInsets.systemBars
      val horizontalInsets = remember(systemBars) { systemBars.only(WindowInsetsSides.Horizontal) }
      Modifier.windowInsetsPadding(horizontalInsets)
    } else {
      Modifier
    }

  DesktopContextMenuHost(
    isDesktop = platform is Platform.Desktop,
    modifier = modifier,
    contextMenuOffset = contextMenuOffset,
    postLink = item.link,
    postRead = readStatus,
    config = postMetadataConfig,
    showDropdown = showDropdown,
    onDismissRequest = {
      showDropdown = false
      contextMenuOffset = null
    },
    onTogglePostRead = {
      readStatus = !readStatus
      updatePostReadStatus(readStatus)
    },
    onMarkAboveAsRead = onMarkAboveAsRead,
    onMarkBelowAsRead = onMarkBelowAsRead,
  ) { itemModifier ->
    val containerTransition =
      rememberPostItemSharedContainerTransition(
        scope = sharedElementScope,
        postId = item.id,
        ownCornerRadius = PostItemCornerRadius,
        backdropColor = { colorScheme.backdrop },
        drawOpaqueBackdrop = true,
      )

    Column(
      modifier =
        itemModifier
          .then(horizontalInsetsModifier)
          .padding(contentPadding)
          .padding(horizontal = PostItemHighlightHorizontalPadding)
          .clip(PostItemShape)
          .combinedClickable(onClick = onClick, onLongClick = { showDropdown = true })
          .onDesktopContextMenu { offset ->
            contextMenuOffset = offset
            showDropdown = true
          }
          .then(containerTransition.modifier)
          .drawWithCache {
            val cornerRadius = CornerRadius(PostItemCornerRadius.toPx())
            onDrawBehind {
              val currentHighlightAlpha = highlightAlpha.value
              if (currentHighlightAlpha > 0f) {
                drawRoundRect(
                  color = colorScheme.surfaceContainerHighest.copy(alpha = currentHighlightAlpha),
                  cornerRadius = cornerRadius,
                )
              }
            }
          }
          .then(
            if (reduceReadItemAlpha) {
              Modifier.graphicsLayer {
                this.alpha = readAlpha.value
                compositingStrategy = CompositingStrategy.ModulateAlpha
              }
            } else {
              Modifier
            }
          )
          .semantics { contentDescription = displayTitle }
          .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
      val overlayAlphaProvider: (() -> Float)? =
        if (reduceReadItemAlpha) ({ readAlpha.value }) else null
      val titleSharedModifier =
        rememberPostSharedTitleModifier(
          scope = sharedElementScope,
          postId = item.id,
          overlayAlphaProvider = overlayAlphaProvider,
        )
      val actionBarSharedModifier =
        rememberPostSharedActionBarModifier(
          scope = sharedElementScope,
          postId = item.id,
          overlayAlphaProvider = overlayAlphaProvider,
        )

      Row(modifier = Modifier.padding(top = 8.dp)) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            modifier =
              Modifier.padding(end = if (showImage) 16.dp else 0.dp).then(titleSharedModifier),
            style = MaterialTheme.typography.titleMedium,
            text = displayTitle,
            color = { colorScheme.onSurface },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )

          val displayDescription =
            remember(item.description) { item.description.truncateForDisplay() }
          if (displayDescription.isNotBlank()) {
            Spacer(Modifier.requiredHeight(4.dp))

            Text(
              modifier =
                Modifier.padding(end = if (showImage) 16.dp else 0.dp)
                  .then(containerTransition.nonSharedContentModifier),
              style = MaterialTheme.typography.bodyMedium,
              text = displayDescription,
              color = { colorScheme.onSurfaceVariant },
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        if (!blockImages) {
          thumbnailUrl?.let { url ->
            val imageTransition =
              rememberPostSharedImageTransition(
                scope = sharedElementScope,
                postId = item.id,
                ownCornerRadius = 16.dp,
                peerCornerRadius = item.readerHeroCornerRadius(),
                registerAsSource = true,
                overlayAlphaProvider = overlayAlphaProvider,
              )
            Box(
              modifier = Modifier.requiredSize(64.dp).then(imageTransition.modifier),
              contentAlignment = Alignment.Center,
            ) {
              AsyncImage(
                url = url,
                modifier =
                  Modifier.aspectRatio(1f)
                    .then(
                      if (imageTransition.isOverlayTransitionActive) {
                        Modifier
                      } else {
                        Modifier.clip(FeedIconShape)
                      }
                    ),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                size = PostListImageSize,
              )
            }
          }
        }
      }

      Spacer(Modifier.height(4.dp))

      val relativeTimestamp = item.date.formatRelativeTime()
      PostActionBar(
        modifier = actionBarSharedModifier,
        feedName = item.feedName,
        feedIcon = item.feedIcon,
        feedHomepageLink = item.feedHomepageLink,
        showFeedFavIcon = item.showFeedFavIcon,
        postRead = readStatus,
        postRelativeTimestamp = relativeTimestamp,
        postLink = item.link,
        postBookmarked = item.bookmarked,
        commentsLink = item.commentsLink,
        postReadingTimeEstimate = item.feedContentReadingTime ?: 0,
        onBookmarkClick = onPostBookmarkClick,
        onCommentsClick = onPostCommentsClick,
        onTogglePostReadClick = {
          readStatus = !readStatus
          updatePostReadStatus(readStatus)
        },
        showDropdown = contextMenuOffset == null && showDropdown,
        onDropdownChange = { showDropdown = it },
        config = postMetadataConfig,
        onSourceClick = onPostSourceClick,
        actionLabels = actionLabels,
        unreadIndicatorCutoutColor = unreadCutoutColor,
        onMarkAboveAsRead = onMarkAboveAsRead,
        onMarkBelowAsRead = onMarkBelowAsRead,
      )
    }
  }
}

@Composable
internal fun SimplePostListItem(
  item: ResolvedPost,
  onClick: () -> Unit,
  onPostBookmarkClick: () -> Unit,
  onPostCommentsClick: () -> Unit,
  onPostSourceClick: () -> Unit,
  updatePostReadStatus: (updatedReadStatus: Boolean) -> Unit,
  modifier: Modifier = Modifier,
  reduceReadItemAlpha: Boolean = false,
  highlighted: Boolean = false,
  postMetadataConfig: PostMetadataConfig = PostMetadataConfig.DEFAULT,
  contentPadding: PaddingValues = postListPadding,
  blockImages: Boolean = LocalBlockImage.current,
  applyHorizontalSystemBarInsets: Boolean = true,
  actionLabels: PostActionLabels? = null,
  sharedElementScope: PostSharedElementScope? = null,
  onMarkAboveAsRead: (() -> Unit)? = null,
  onMarkBelowAsRead: (() -> Unit)? = null,
) {
  var readStatus by remember(item.id, item.read) { mutableStateOf(item.read) }
  val readAlpha =
    rememberLazyAnimatedFloat(
      key = item.id,
      targetValue =
        if (readStatus && reduceReadItemAlpha) Constants.ITEM_READ_ALPHA
        else Constants.ITEM_UNREAD_ALPHA,
    )
  var showDropdown by remember(item.id) { mutableStateOf(false) }
  var contextMenuOffset by remember(item.id) { mutableStateOf<Offset?>(null) }
  val thumbnailUrl =
    remember(item.imageUrl, item.audioUrl, item.feedCoverArtUrl) { item.resolvePostListImageUrl() }
  val showImage = thumbnailUrl != null && !blockImages
  val displayTitle =
    remember(item.title, item.description) {
      item.title.ifBlank { item.description }.truncateForDisplay()
    }
  val highlightAlpha =
    rememberLazyAnimatedFloat(key = item.id, targetValue = if (highlighted) 1f else 0f)
  val colorScheme = AppTheme.colorScheme
  val unreadCutoutColor =
    remember(colorScheme, highlightAlpha) {
      {
        val currentHighlightAlpha = highlightAlpha.value
        if (currentHighlightAlpha > 0f) {
          colorScheme.surfaceContainerHighest
            .copy(alpha = currentHighlightAlpha)
            .compositeOver(colorScheme.backdrop)
        } else {
          colorScheme.backdrop
        }
      }
    }
  val horizontalInsetsModifier =
    if (applyHorizontalSystemBarInsets) {
      val systemBars = WindowInsets.systemBars
      val horizontalInsets = remember(systemBars) { systemBars.only(WindowInsetsSides.Horizontal) }
      Modifier.windowInsetsPadding(horizontalInsets)
    } else {
      Modifier
    }

  DesktopContextMenuHost(
    isDesktop = platform is Platform.Desktop,
    modifier = modifier,
    contextMenuOffset = contextMenuOffset,
    postLink = item.link,
    postRead = readStatus,
    config = postMetadataConfig,
    showDropdown = showDropdown,
    onDismissRequest = {
      showDropdown = false
      contextMenuOffset = null
    },
    onTogglePostRead = {
      readStatus = !readStatus
      updatePostReadStatus(readStatus)
    },
    onMarkAboveAsRead = onMarkAboveAsRead,
    onMarkBelowAsRead = onMarkBelowAsRead,
  ) { itemModifier ->
    val containerTransition =
      rememberPostItemSharedContainerTransition(
        scope = sharedElementScope,
        postId = item.id,
        ownCornerRadius = PostItemCornerRadius,
        backdropColor = { colorScheme.backdrop },
        drawOpaqueBackdrop = true,
      )

    Column(
      modifier =
        itemModifier
          .then(horizontalInsetsModifier)
          .padding(contentPadding)
          .padding(horizontal = PostItemHighlightHorizontalPadding)
          .clip(PostItemShape)
          .combinedClickable(onClick = onClick, onLongClick = { showDropdown = true })
          .onDesktopContextMenu { offset ->
            contextMenuOffset = offset
            showDropdown = true
          }
          .then(containerTransition.modifier)
          .drawWithCache {
            val cornerRadius = CornerRadius(PostItemCornerRadius.toPx())
            onDrawBehind {
              val currentHighlightAlpha = highlightAlpha.value
              if (currentHighlightAlpha > 0f) {
                drawRoundRect(
                  color = colorScheme.surfaceContainerHighest.copy(alpha = currentHighlightAlpha),
                  cornerRadius = cornerRadius,
                )
              }
            }
          }
          .then(
            if (reduceReadItemAlpha) {
              Modifier.graphicsLayer {
                this.alpha = readAlpha.value
                compositingStrategy = CompositingStrategy.ModulateAlpha
              }
            } else {
              Modifier
            }
          )
          .semantics { contentDescription = displayTitle }
          .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
      val overlayAlphaProvider: (() -> Float)? =
        if (reduceReadItemAlpha) ({ readAlpha.value }) else null
      val titleSharedModifier =
        rememberPostSharedTitleModifier(
          scope = sharedElementScope,
          postId = item.id,
          overlayAlphaProvider = overlayAlphaProvider,
        )
      val actionBarSharedModifier =
        rememberPostSharedActionBarModifier(
          scope = sharedElementScope,
          postId = item.id,
          overlayAlphaProvider = overlayAlphaProvider,
        )

      Row(modifier = Modifier.padding(top = 8.dp)) {
        Column(modifier = Modifier.padding(vertical = 4.dp).weight(1f)) {
          Text(
            modifier =
              Modifier.padding(end = if (showImage) 16.dp else 0.dp).then(titleSharedModifier),
            style = MaterialTheme.typography.titleMedium,
            text = displayTitle,
            color = { colorScheme.onSurface },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }

        if (!blockImages) {
          thumbnailUrl?.let { url ->
            val imageTransition =
              rememberPostSharedImageTransition(
                scope = sharedElementScope,
                postId = item.id,
                ownCornerRadius = 12.dp,
                peerCornerRadius = item.readerHeroCornerRadius(),
                registerAsSource = true,
                overlayAlphaProvider = overlayAlphaProvider,
              )
            Box(
              modifier = Modifier.requiredSize(48.dp).then(imageTransition.modifier),
              contentAlignment = Alignment.Center,
            ) {
              AsyncImage(
                url = url,
                modifier =
                  Modifier.aspectRatio(1f)
                    .then(
                      if (imageTransition.isOverlayTransitionActive) {
                        Modifier
                      } else {
                        Modifier.clip(FeedIconShape)
                      }
                    ),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                size = PostListImageSize,
              )
            }
          }
        }
      }

      Spacer(Modifier.height(4.dp))

      val relativeTimestamp = item.date.formatRelativeTime()
      PostActionBar(
        modifier = actionBarSharedModifier,
        feedName = item.feedName,
        feedIcon = item.feedIcon,
        feedHomepageLink = item.feedHomepageLink,
        showFeedFavIcon = item.showFeedFavIcon,
        postRead = readStatus,
        postRelativeTimestamp = relativeTimestamp,
        postLink = item.link,
        postBookmarked = item.bookmarked,
        commentsLink = item.commentsLink,
        postReadingTimeEstimate = item.feedContentReadingTime ?: 0,
        onBookmarkClick = onPostBookmarkClick,
        onCommentsClick = onPostCommentsClick,
        onTogglePostReadClick = {
          readStatus = !readStatus
          updatePostReadStatus(readStatus)
        },
        showDropdown = contextMenuOffset == null && showDropdown,
        onDropdownChange = { showDropdown = it },
        config = postMetadataConfig,
        onSourceClick = onPostSourceClick,
        actionLabels = actionLabels,
        unreadIndicatorCutoutColor = unreadCutoutColor,
        onMarkAboveAsRead = onMarkAboveAsRead,
        onMarkBelowAsRead = onMarkBelowAsRead,
      )
    }
  }
}

@Composable
internal fun CompactPostListItem(
  item: ResolvedPost,
  onClick: () -> Unit,
  onPostBookmarkClick: () -> Unit,
  onPostCommentsClick: () -> Unit,
  updatePostReadStatus: (updatedReadStatus: Boolean) -> Unit,
  modifier: Modifier = Modifier,
  reduceReadItemAlpha: Boolean = false,
  highlighted: Boolean = false,
  postMetadataConfig: PostMetadataConfig = PostMetadataConfig.DEFAULT,
  contentPadding: PaddingValues = compactPostListPadding,
  actionLabels: PostActionLabels? = null,
  sharedElementScope: PostSharedElementScope? = null,
  onMarkAboveAsRead: (() -> Unit)? = null,
  onMarkBelowAsRead: (() -> Unit)? = null,
) {
  var readStatus by remember(item.id, item.read) { mutableStateOf(item.read) }
  val readAlpha =
    rememberLazyAnimatedFloat(
      key = item.id,
      targetValue =
        if (readStatus && reduceReadItemAlpha) Constants.ITEM_READ_ALPHA
        else Constants.ITEM_UNREAD_ALPHA,
    )
  var showDropdown by remember(item.id) { mutableStateOf(false) }
  var contextMenuOffset by remember(item.id) { mutableStateOf<Offset?>(null) }
  val highlightAlpha =
    rememberLazyAnimatedFloat(key = item.id, targetValue = if (highlighted) 1f else 0f)
  val colorScheme = AppTheme.colorScheme
  val errorColor = MaterialTheme.colorScheme.error
  val layoutDirection = LocalLayoutDirection.current
  val innerContentPadding =
    remember(contentPadding, layoutDirection) {
      PaddingValues(
        start =
          (contentPadding.calculateStartPadding(layoutDirection) -
              PostItemHighlightHorizontalPadding)
            .coerceAtLeast(0.dp),
        top = contentPadding.calculateTopPadding(),
        end =
          (contentPadding.calculateEndPadding(layoutDirection) - PostItemHighlightHorizontalPadding)
            .coerceAtLeast(0.dp),
        bottom = contentPadding.calculateBottomPadding(),
      )
    }
  val unreadCutoutColor =
    remember(colorScheme, highlightAlpha) {
      {
        val currentHighlightAlpha = highlightAlpha.value
        if (currentHighlightAlpha > 0f) {
          colorScheme.surfaceContainerHighest
            .copy(alpha = currentHighlightAlpha)
            .compositeOver(colorScheme.backdrop)
        } else {
          colorScheme.backdrop
        }
      }
    }

  DesktopContextMenuHost(
    isDesktop = platform is Platform.Desktop,
    modifier = modifier,
    contextMenuOffset = contextMenuOffset,
    postLink = item.link,
    postRead = readStatus,
    config = postMetadataConfig,
    showDropdown = showDropdown,
    onDismissRequest = {
      showDropdown = false
      contextMenuOffset = null
    },
    onTogglePostRead = {
      readStatus = !readStatus
      updatePostReadStatus(readStatus)
    },
    onMarkAboveAsRead = onMarkAboveAsRead,
    onMarkBelowAsRead = onMarkBelowAsRead,
  ) { itemModifier ->
    val containerTransition =
      rememberPostItemSharedContainerTransition(
        scope = sharedElementScope,
        postId = item.id,
        ownCornerRadius = PostItemCornerRadius,
        backdropColor = { colorScheme.backdrop },
        drawOpaqueBackdrop = true,
      )

    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier =
        itemModifier
          .padding(horizontal = PostItemHighlightHorizontalPadding)
          .clip(PostItemShape)
          .combinedClickable(onClick = onClick, onLongClick = { showDropdown = true })
          .onDesktopContextMenu { offset ->
            contextMenuOffset = offset
            showDropdown = true
          }
          .then(containerTransition.modifier)
          .drawWithCache {
            val cornerRadius = CornerRadius(PostItemCornerRadius.toPx())
            onDrawBehind {
              val currentHighlightAlpha = highlightAlpha.value
              if (currentHighlightAlpha > 0f) {
                drawRoundRect(
                  color = colorScheme.surfaceContainerHighest.copy(alpha = currentHighlightAlpha),
                  cornerRadius = cornerRadius,
                )
              }
            }
          }
          .padding(innerContentPadding)
          .then(
            if (reduceReadItemAlpha) {
              Modifier.graphicsLayer {
                this.alpha = readAlpha.value
                compositingStrategy = CompositingStrategy.ModulateAlpha
              }
            } else {
              Modifier
            }
          ),
    ) {
      val showUnreadIndicator = postMetadataConfig.showUnreadIndicator && !readStatus
      Box(
        modifier =
          Modifier.requiredSize(24.dp)
            .then(containerTransition.nonSharedContentModifier)
            .drawWithCache {
              val dotRadius = 4.dp.toPx()
              val haloRadius = 5.dp.toPx()
              val dotCenterX =
                if (layoutDirection == LayoutDirection.Ltr) size.width - dotRadius else dotRadius
              val dotCenter = Offset(dotCenterX, dotRadius)
              onDrawWithContent {
                drawContent()
                if (showUnreadIndicator) {
                  drawCircle(color = unreadCutoutColor(), radius = haloRadius, center = dotCenter)
                  drawCircle(color = errorColor, radius = dotRadius, center = dotCenter)
                }
              }
            }
      ) {
        FeedIcon(
          icon = item.feedIcon,
          homepageLink = item.feedHomepageLink,
          showFeedFavIcon = item.showFeedFavIcon,
          contentDescription = null,
          modifier =
            Modifier.requiredSize(20.dp)
              .drawWithCache {
                val strokeWidth = 1.dp.toPx()
                val halfStroke = strokeWidth / 2f
                val borderTopLeft = Offset(halfStroke, halfStroke)
                val borderSize = ComposeSize(size.width - strokeWidth, size.height - strokeWidth)
                val borderCornerRadius =
                  CornerRadius((size.minDimension * 0.25f - halfStroke).coerceAtLeast(0f))
                val borderStyle = Stroke(width = strokeWidth)
                onDrawWithContent {
                  drawContent()
                  drawRoundRect(
                    color = colorScheme.outlineVariant,
                    topLeft = borderTopLeft,
                    size = borderSize,
                    cornerRadius = borderCornerRadius,
                    style = borderStyle,
                  )
                }
              }
              .align(Alignment.Center),
        )
      }

      Spacer(Modifier.requiredWidth(16.dp))

      val overlayAlphaProvider: (() -> Float)? =
        if (reduceReadItemAlpha) ({ readAlpha.value }) else null
      val titleSharedModifier =
        rememberPostSharedTitleModifier(
          scope = sharedElementScope,
          postId = item.id,
          overlayAlphaProvider = overlayAlphaProvider,
        )

      val displayTitle =
        remember(item.title, item.description) {
          item.title.ifBlank { item.description }.truncateForDisplay()
        }
      Text(
        text = displayTitle,
        style = MaterialTheme.typography.titleMedium,
        color = { colorScheme.onSurface },
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f).then(titleSharedModifier),
      )

      Spacer(Modifier.requiredWidth(16.dp))

      PostActions(
        modifier = containerTransition.nonSharedContentModifier,
        postLink = item.link,
        postBookmarked = item.bookmarked,
        postRead = readStatus,
        config = postMetadataConfig,
        commentsLink = item.commentsLink,
        showDropdown = contextMenuOffset == null && showDropdown,
        onDropdownChange = { showDropdown = it },
        onBookmarkClick = onPostBookmarkClick,
        onCommentsClick = onPostCommentsClick,
        actionLabels = actionLabels,
        onMarkAboveAsRead = onMarkAboveAsRead,
        onMarkBelowAsRead = onMarkBelowAsRead,
      ) {
        readStatus = !readStatus
        updatePostReadStatus(readStatus)
      }
    }
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun ExpandedPostListLightPreview() {
  ExpandedPostListPreviewContent(useDarkTheme = false)
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun ExpandedPostListDarkPreview() {
  ExpandedPostListPreviewContent(useDarkTheme = true)
}

@Composable
private fun ExpandedPostListPreviewContent(useDarkTheme: Boolean) {
  AppTheme(useDarkTheme = useDarkTheme) {
    val timeZone = TimeZone.currentSystemDefault()
    val publishedAt = LocalDate(2026, 12, 4).atStartOfDayIn(timeZone)
    val samplePosts =
      listOf(
        ResolvedPost(
          id = "1",
          sourceId = "1",
          title = "Phones are going to get weird next week at MWC",
          description =
            "Expect rotating camera rings, robot arms, and magnetic modules as manufacturers experiment with new hardware.",
          link = "https://example.com/weird-phones",
          imageUrl = "https://example.com/cover-1.jpg",
          audioUrl = null,
          date = publishedAt,
          createdAt = publishedAt,
          commentsLink = "https://example.com/comments/1",
          flags = emptySet(),
          feedName = "The Verge",
          feedIcon = "",
          feedHomepageLink = "",
          alwaysFetchFullArticle = false,
          showFeedFavIcon = false,
          feedContentReadingTime = 4,
        ),
        ResolvedPost(
          id = "2",
          sourceId = "2",
          title = "Why local-first RSS sync keeps getting simpler",
          description =
            "A look at lightweight delta updates and SQLite indexing for fast cross-device reading.",
          link = "https://example.com/local-first-rss",
          imageUrl = null,
          audioUrl = null,
          date = publishedAt,
          createdAt = publishedAt,
          commentsLink = null,
          flags = emptySet(),
          feedName = "Engineering Notes",
          feedIcon = "",
          feedHomepageLink = "",
          alwaysFetchFullArticle = false,
          showFeedFavIcon = false,
          feedContentReadingTime = 6,
        ),
        ResolvedPost(
          id = "3",
          sourceId = "3",
          title = "Designing fluid interfaces with dynamic color",
          description =
            "Balancing contrast and calm across light and dark reading surfaces without heavy card borders.",
          link = "https://example.com/dynamic-color",
          imageUrl = "https://example.com/cover-3.jpg",
          audioUrl = null,
          date = publishedAt,
          createdAt = publishedAt,
          commentsLink = null,
          flags = setOf(PostFlag.Read, PostFlag.Bookmarked),
          feedName = "Design Weekly",
          feedIcon = "",
          feedHomepageLink = "",
          alwaysFetchFullArticle = false,
          showFeedFavIcon = false,
          feedContentReadingTime = 3,
        ),
      )

    Box(modifier = Modifier.fillMaxSize().background(AppTheme.colorScheme.backdrop)) {
      Box(modifier = Modifier.requiredSize(1.dp).focusable())
      Column(modifier = Modifier.fillMaxSize()) {
        samplePosts.forEach { post ->
          ExpandedPostListItem(
            item = post,
            onClick = {},
            onPostBookmarkClick = {},
            onPostCommentsClick = {},
            onPostSourceClick = {},
            updatePostReadStatus = {},
            reduceReadItemAlpha = true,
            applyHorizontalSystemBarInsets = false,
          )
        }
      }
    }
  }
}
