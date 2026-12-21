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
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateMeasurement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import androidx.window.core.layout.WindowSizeClass
import coil3.compose.AsyncImage as CoilAsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.size.Size
import dev.sasikanth.rss.reader.app.LocalIsFloatingPane
import dev.sasikanth.rss.reader.components.image.AsyncImage
import dev.sasikanth.rss.reader.components.image.FailedImageUrlCache
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.components.image.asyncImageMemoryCacheKey
import dev.sasikanth.rss.reader.components.image.resolveCachedImageMemoryKey
import dev.sasikanth.rss.reader.core.model.local.AudioDownloadStatus
import dev.sasikanth.rss.reader.core.model.local.PostFlag
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.data.utils.SEARCH_SNIPPET_HIGHLIGHT_END
import dev.sasikanth.rss.reader.data.utils.SEARCH_SNIPPET_HIGHLIGHT_START
import dev.sasikanth.rss.reader.reader.resolvePostListImageUrl
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.buildSmoothRectPath
import dev.sasikanth.rss.reader.ui.readerHeroCornerRadius
import dev.sasikanth.rss.reader.ui.rememberPostSharedImageTransition
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.LocalHasPointer
import dev.sasikanth.rss.reader.utils.LocalWindowSizeClass
import dev.sasikanth.rss.reader.utils.disableAnimation
import dev.sasikanth.rss.reader.utils.formatRelativeTime
import dev.sasikanth.rss.reader.utils.onPointerContextMenu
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
private val PostItemShape = SmoothRoundedCornerShape(PostItemCornerRadius)
private val ExpandedPostItemCornerRadius = 32.dp
private val ExpandedPostItemShape = SmoothRoundedCornerShape(ExpandedPostItemCornerRadius)
private val ExpandedPostImageCornerRadius = 20.dp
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
internal inline fun ContextMenuHost(
  enabled: Boolean,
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
  audioDownloadStatus: AudioDownloadStatus? = null,
  noinline onAudioDownloadAction: (() -> Unit)? = null,
  content: @Composable (Modifier) -> Unit,
) {
  if (enabled) {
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
            audioDownloadStatus = audioDownloadStatus,
            onAudioDownloadAction = onAudioDownloadAction,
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
  applyHorizontalSystemBarInsets: Boolean = !LocalIsFloatingPane.current,
  actionLabels: PostActionLabels? = null,
  sharedElementScope: PostSharedElementScope? = null,
  onMarkAboveAsRead: (() -> Unit)? = null,
  onMarkBelowAsRead: (() -> Unit)? = null,
) {
  var readStatus by remember(item.id, item.read) { mutableStateOf(item.read) }
  val (audioDownloadStatus, onAudioDownloadAction) = rememberAudioDownloadActionState(item)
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
  var imageLoadFailed by
    remember(thumbnailUrl) {
      mutableStateOf(thumbnailUrl != null && FailedImageUrlCache.hasFailed(thumbnailUrl))
    }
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

  ContextMenuHost(
    enabled = LocalHasPointer.current || contextMenuOffset != null,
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
    audioDownloadStatus = audioDownloadStatus,
    onAudioDownloadAction = onAudioDownloadAction,
  ) { itemModifier ->
    Column(
      modifier =
        itemModifier
          .then(horizontalInsetsModifier)
          .padding(contentPadding)
          .padding(horizontal = PostItemHighlightHorizontalPadding)
          .clip(ExpandedPostItemShape)
          .combinedClickable(onClick = onClick, onLongClick = { showDropdown = true })
          .onPointerContextMenu { offset ->
            contextMenuOffset = offset
            showDropdown = true
          }
          .drawBehind {
            val currentHighlightAlpha = highlightAlpha.value
            if (currentHighlightAlpha > 0f) {
              drawRect(
                color = colorScheme.surfaceContainerHighest.copy(alpha = currentHighlightAlpha)
              )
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
      if (!blockImages && thumbnailUrl != null && !imageLoadFailed) {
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
            Modifier.expandedImageSize(aspectRatio = 16f / 9f, maxHeight = imageMaxHeight)
              .then(imageTransition.modifier)
        ) {
          CoilAsyncImage(
            model = model,
            modifier =
              Modifier.fillMaxSize().then(imageTransition.clipModifier).drawBehind {
                drawRect(colorScheme.settledOnSurface.copy(alpha = 0.16f))
              },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onState = { state ->
              when (state) {
                is AsyncImagePainter.State.Success -> FailedImageUrlCache.clearFailed(url)
                is AsyncImagePainter.State.Error -> {
                  FailedImageUrlCache.markFailed(url, state.result.throwable)
                  imageLoadFailed = true
                }
                else -> Unit
              }
            },
          )
        }

        Spacer(Modifier.requiredHeight(14.dp))
      }

      Text(
        style = MaterialTheme.typography.headlineSmall,
        text = displayTitle,
        color = { colorScheme.onSurface },
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
      )

      if (displayDescription.isNotBlank()) {
        Spacer(Modifier.requiredHeight(6.dp))

        Text(
          style = MaterialTheme.typography.bodyMedium,
          text = displayDescription,
          color = { colorScheme.onSurfaceVariant },
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Spacer(Modifier.requiredHeight(8.dp))

      val relativeTimestamp = item.date.formatRelativeTime()
      val durationMetadata =
        remember(item.audioUrl, item.audioDuration, item.link, item.feedContentReadingTime) {
          item.resolveDurationMetadata()
        }
      PostActionBar(
        feedName = item.feedName,
        feedIcon = item.feedIcon,
        feedHomepageLink = item.feedHomepageLink,
        showFeedFavIcon = item.showFeedFavIcon,
        postRead = readStatus,
        postRelativeTimestamp = relativeTimestamp,
        postLink = item.link,
        postBookmarked = item.bookmarked,
        commentsLink = item.commentsLink,
        postDurationMetadata = durationMetadata,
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
        audioDownloadStatus = audioDownloadStatus,
        onAudioDownloadAction = onAudioDownloadAction,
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
  applyHorizontalSystemBarInsets: Boolean = !LocalIsFloatingPane.current,
  actionLabels: PostActionLabels? = null,
  sharedElementScope: PostSharedElementScope? = null,
  onMarkAboveAsRead: (() -> Unit)? = null,
  onMarkBelowAsRead: (() -> Unit)? = null,
  audioFileSizeLabel: String? = null,
  showAudioDownloadIndicator: Boolean = true,
) {
  var readStatus by remember(item.id, item.read) { mutableStateOf(item.read) }
  val (audioDownloadStatus, onAudioDownloadAction) = rememberAudioDownloadActionState(item)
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
  var imageLoadFailed by
    remember(thumbnailUrl) {
      mutableStateOf(thumbnailUrl != null && FailedImageUrlCache.hasFailed(thumbnailUrl))
    }
  val showImage = thumbnailUrl != null && !blockImages && !imageLoadFailed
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

  ContextMenuHost(
    enabled = LocalHasPointer.current || contextMenuOffset != null,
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
    audioDownloadStatus = audioDownloadStatus,
    onAudioDownloadAction = onAudioDownloadAction,
  ) { itemModifier ->
    Column(
      modifier =
        itemModifier
          .then(horizontalInsetsModifier)
          .padding(contentPadding)
          .padding(horizontal = PostItemHighlightHorizontalPadding)
          .clip(PostItemShape)
          .combinedClickable(onClick = onClick, onLongClick = { showDropdown = true })
          .onPointerContextMenu { offset ->
            contextMenuOffset = offset
            showDropdown = true
          }
          .drawBehind {
            val currentHighlightAlpha = highlightAlpha.value
            if (currentHighlightAlpha > 0f) {
              drawRect(
                color = colorScheme.surfaceContainerHighest.copy(alpha = currentHighlightAlpha)
              )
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
      Row(modifier = Modifier.padding(top = 8.dp)) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            modifier = Modifier.padding(end = if (showImage) 16.dp else 0.dp),
            style = MaterialTheme.typography.titleMedium,
            text = displayTitle,
            color = { colorScheme.onSurface },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )

          val displaySnippet =
            remember(item.searchSnippet, colorScheme.onSurface) {
              item.searchSnippet?.let {
                buildSearchSnippetAnnotatedString(
                  snippet = it,
                  highlightColor = colorScheme.onSurface,
                )
              }
            }
          val displayDescription =
            remember(item.description) { item.description.truncateForDisplay() }
          if (displaySnippet != null && displaySnippet.isNotBlank()) {
            Spacer(Modifier.requiredHeight(4.dp))

            Text(
              modifier = Modifier.padding(end = if (showImage) 16.dp else 0.dp),
              style = MaterialTheme.typography.bodyMedium,
              text = displaySnippet,
              color = colorScheme.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          } else if (displayDescription.isNotBlank()) {
            Spacer(Modifier.requiredHeight(4.dp))

            Text(
              modifier = Modifier.padding(end = if (showImage) 16.dp else 0.dp),
              style = MaterialTheme.typography.bodyMedium,
              text = displayDescription,
              color = { colorScheme.onSurfaceVariant },
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        if (showImage) {
          val url = thumbnailUrl
          val imageTransition =
            rememberPostSharedImageTransition(
              scope = sharedElementScope,
              postId = item.id,
              ownCornerRadius = 16.dp,
              peerCornerRadius = item.readerHeroCornerRadius(),
              registerAsSource = true,
            )
          Box(
            modifier = Modifier.requiredSize(64.dp).then(imageTransition.modifier),
            contentAlignment = Alignment.Center,
          ) {
            AsyncImage(
              url = url,
              modifier = Modifier.fillMaxSize().then(imageTransition.clipModifier),
              contentDescription = null,
              contentScale = ContentScale.Crop,
              size = PostListImageSize,
              onSuccess = { FailedImageUrlCache.clearFailed(url) },
              onError = { throwable ->
                FailedImageUrlCache.markFailed(url, throwable)
                imageLoadFailed = true
              },
            )
          }
        }
      }

      Spacer(Modifier.height(4.dp))

      val relativeTimestamp = item.date.formatRelativeTime()
      val durationMetadata =
        remember(item.audioUrl, item.audioDuration, item.link, item.feedContentReadingTime) {
          item.resolveDurationMetadata()
        }
      PostActionBar(
        feedName = item.feedName,
        feedIcon = item.feedIcon,
        feedHomepageLink = item.feedHomepageLink,
        showFeedFavIcon = item.showFeedFavIcon,
        postRead = readStatus,
        postRelativeTimestamp = relativeTimestamp,
        postLink = item.link,
        postBookmarked = item.bookmarked,
        commentsLink = item.commentsLink,
        postDurationMetadata = durationMetadata,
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
        audioDownloadStatus = audioDownloadStatus,
        onAudioDownloadAction = onAudioDownloadAction,
        audioFileSizeLabel = audioFileSizeLabel,
        showAudioDownloadIndicator = showAudioDownloadIndicator,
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
  applyHorizontalSystemBarInsets: Boolean = !LocalIsFloatingPane.current,
  actionLabels: PostActionLabels? = null,
  sharedElementScope: PostSharedElementScope? = null,
  onMarkAboveAsRead: (() -> Unit)? = null,
  onMarkBelowAsRead: (() -> Unit)? = null,
) {
  var readStatus by remember(item.id, item.read) { mutableStateOf(item.read) }
  val (audioDownloadStatus, onAudioDownloadAction) = rememberAudioDownloadActionState(item)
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
  var imageLoadFailed by
    remember(thumbnailUrl) {
      mutableStateOf(thumbnailUrl != null && FailedImageUrlCache.hasFailed(thumbnailUrl))
    }
  val showImage = thumbnailUrl != null && !blockImages && !imageLoadFailed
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

  ContextMenuHost(
    enabled = LocalHasPointer.current || contextMenuOffset != null,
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
    audioDownloadStatus = audioDownloadStatus,
    onAudioDownloadAction = onAudioDownloadAction,
  ) { itemModifier ->
    Column(
      modifier =
        itemModifier
          .then(horizontalInsetsModifier)
          .padding(contentPadding)
          .padding(horizontal = PostItemHighlightHorizontalPadding)
          .clip(PostItemShape)
          .combinedClickable(onClick = onClick, onLongClick = { showDropdown = true })
          .onPointerContextMenu { offset ->
            contextMenuOffset = offset
            showDropdown = true
          }
          .drawBehind {
            val currentHighlightAlpha = highlightAlpha.value
            if (currentHighlightAlpha > 0f) {
              drawRect(
                color = colorScheme.surfaceContainerHighest.copy(alpha = currentHighlightAlpha)
              )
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
      Row(modifier = Modifier.padding(top = 8.dp)) {
        Column(modifier = Modifier.padding(vertical = 4.dp).weight(1f)) {
          Text(
            modifier = Modifier.padding(end = if (showImage) 16.dp else 0.dp),
            style = MaterialTheme.typography.titleMedium,
            text = displayTitle,
            color = { colorScheme.onSurface },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }

        if (showImage) {
          val url = thumbnailUrl
          val imageTransition =
            rememberPostSharedImageTransition(
              scope = sharedElementScope,
              postId = item.id,
              ownCornerRadius = 12.dp,
              peerCornerRadius = item.readerHeroCornerRadius(),
              registerAsSource = true,
            )
          Box(
            modifier = Modifier.requiredSize(48.dp).then(imageTransition.modifier),
            contentAlignment = Alignment.Center,
          ) {
            AsyncImage(
              url = url,
              modifier = Modifier.fillMaxSize().then(imageTransition.clipModifier),
              contentDescription = null,
              contentScale = ContentScale.Crop,
              size = PostListImageSize,
              onSuccess = { FailedImageUrlCache.clearFailed(url) },
              onError = { throwable ->
                FailedImageUrlCache.markFailed(url, throwable)
                imageLoadFailed = true
              },
            )
          }
        }
      }

      Spacer(Modifier.height(4.dp))

      val relativeTimestamp = item.date.formatRelativeTime()
      val durationMetadata =
        remember(item.audioUrl, item.audioDuration, item.link, item.feedContentReadingTime) {
          item.resolveDurationMetadata()
        }
      PostActionBar(
        feedName = item.feedName,
        feedIcon = item.feedIcon,
        feedHomepageLink = item.feedHomepageLink,
        showFeedFavIcon = item.showFeedFavIcon,
        postRead = readStatus,
        postRelativeTimestamp = relativeTimestamp,
        postLink = item.link,
        postBookmarked = item.bookmarked,
        commentsLink = item.commentsLink,
        postDurationMetadata = durationMetadata,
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
        audioDownloadStatus = audioDownloadStatus,
        onAudioDownloadAction = onAudioDownloadAction,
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
  val (audioDownloadStatus, onAudioDownloadAction) = rememberAudioDownloadActionState(item)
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

  ContextMenuHost(
    enabled = LocalHasPointer.current || contextMenuOffset != null,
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
    audioDownloadStatus = audioDownloadStatus,
    onAudioDownloadAction = onAudioDownloadAction,
  ) { itemModifier ->
    Row(
      verticalAlignment = Alignment.CenterVertically,
      modifier =
        itemModifier
          .padding(horizontal = PostItemHighlightHorizontalPadding)
          .clip(PostItemShape)
          .combinedClickable(onClick = onClick, onLongClick = { showDropdown = true })
          .onPointerContextMenu { offset ->
            contextMenuOffset = offset
            showDropdown = true
          }
          .drawBehind {
            val currentHighlightAlpha = highlightAlpha.value
            if (currentHighlightAlpha > 0f) {
              drawRect(
                color = colorScheme.surfaceContainerHighest.copy(alpha = currentHighlightAlpha)
              )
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
          Modifier.requiredSize(24.dp).drawWithCache {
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
                val borderPath =
                  buildSmoothRectPath(
                    size = size,
                    radiusPx = size.minDimension * 0.25f,
                    inset = halfStroke,
                  )
                val borderStyle = Stroke(width = strokeWidth)
                onDrawWithContent {
                  drawContent()
                  drawPath(
                    path = borderPath,
                    color = colorScheme.outlineVariant,
                    style = borderStyle,
                  )
                }
              }
              .align(Alignment.Center),
        )
      }

      Spacer(Modifier.requiredWidth(16.dp))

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
        modifier = Modifier.weight(1f),
      )

      Spacer(Modifier.requiredWidth(16.dp))

      PostActions(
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
        audioDownloadStatus = audioDownloadStatus,
        onAudioDownloadAction = onAudioDownloadAction,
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

internal fun buildSearchSnippetAnnotatedString(
  snippet: String,
  highlightColor: Color,
): AnnotatedString = buildAnnotatedString {
  var cursor = 0
  while (cursor < snippet.length) {
    val start = snippet.indexOf(SEARCH_SNIPPET_HIGHLIGHT_START, cursor)
    if (start == -1) {
      append(snippet.substring(cursor))
      break
    }
    if (start > cursor) {
      append(snippet.substring(cursor, start))
    }
    val end = snippet.indexOf(SEARCH_SNIPPET_HIGHLIGHT_END, start + 1)
    if (end == -1) {
      append(snippet.substring(start + 1))
      break
    }
    withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = highlightColor)) {
      append(snippet.substring(start + 1, end))
    }
    cursor = end + 1
  }
}

internal fun calculateExpandedPostImageHeightPx(
  widthPx: Int,
  aspectRatio: Float,
  maxHeightPx: Int,
  minHeightPx: Int = 0,
): Int {
  val aspectHeight = (widthPx / aspectRatio).roundToInt()
  val clampedMax = maxHeightPx.coerceAtLeast(minHeightPx)
  return aspectHeight.coerceIn(minHeightPx, clampedMax)
}

private fun Modifier.expandedImageSize(aspectRatio: Float, maxHeight: Dp): Modifier =
  this then ExpandedImageSizeElement(aspectRatio = aspectRatio, maxHeight = maxHeight)

private data class ExpandedImageSizeElement(
  private val aspectRatio: Float,
  private val maxHeight: Dp,
) : ModifierNodeElement<ExpandedImageSizeNode>() {
  override fun create(): ExpandedImageSizeNode =
    ExpandedImageSizeNode(aspectRatio = aspectRatio, maxHeight = maxHeight)

  override fun update(node: ExpandedImageSizeNode) {
    if (node.aspectRatio != aspectRatio || node.maxHeight != maxHeight) {
      node.aspectRatio = aspectRatio
      node.maxHeight = maxHeight
      node.invalidateMeasurement()
    }
  }

  override fun InspectorInfo.inspectableProperties() {
    name = "expandedImageSize"
    properties["aspectRatio"] = aspectRatio
    properties["maxHeight"] = maxHeight
  }
}

private class ExpandedImageSizeNode(var aspectRatio: Float, var maxHeight: Dp) :
  LayoutModifierNode, Modifier.Node() {
  override fun MeasureScope.measure(
    measurable: Measurable,
    constraints: Constraints,
  ): MeasureResult {
    if (!constraints.hasBoundedWidth) {
      val placeable = measurable.measure(constraints)
      return layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
    }

    val width = constraints.maxWidth
    val maxHeightPx =
      if (maxHeight.isSpecified) {
        maxHeight.roundToPx().coerceAtMost(constraints.maxHeight)
      } else {
        constraints.maxHeight
      }
    val height =
      calculateExpandedPostImageHeightPx(
        widthPx = width,
        aspectRatio = aspectRatio,
        maxHeightPx = maxHeightPx,
        minHeightPx = constraints.minHeight,
      )
    val placeable = measurable.measure(Constraints.fixed(width, height))
    return layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
  }

  override fun IntrinsicMeasureScope.minIntrinsicHeight(
    measurable: IntrinsicMeasurable,
    width: Int,
  ): Int =
    if (width != Constraints.Infinity) {
      val maxHeightPx = if (maxHeight.isSpecified) maxHeight.roundToPx() else Int.MAX_VALUE
      calculateExpandedPostImageHeightPx(
        widthPx = width,
        aspectRatio = aspectRatio,
        maxHeightPx = maxHeightPx,
      )
    } else {
      measurable.minIntrinsicHeight(width)
    }

  override fun IntrinsicMeasureScope.maxIntrinsicHeight(
    measurable: IntrinsicMeasurable,
    width: Int,
  ): Int =
    if (width != Constraints.Infinity) {
      val maxHeightPx = if (maxHeight.isSpecified) maxHeight.roundToPx() else Int.MAX_VALUE
      calculateExpandedPostImageHeightPx(
        widthPx = width,
        aspectRatio = aspectRatio,
        maxHeightPx = maxHeightPx,
      )
    } else {
      measurable.maxIntrinsicHeight(width)
    }
}
