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

package dev.sasikanth.rss.reader.home.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import coil3.size.Size
import dev.sasikanth.rss.reader.app.LocalIsFloatingPane
import dev.sasikanth.rss.reader.components.image.AsyncImage
import dev.sasikanth.rss.reader.components.image.FailedImageUrlCache
import dev.sasikanth.rss.reader.components.image.asyncImageMemoryCacheKey
import dev.sasikanth.rss.reader.core.model.local.AudioDownloadStatus
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.data.utils.SEARCH_SNIPPET_HIGHLIGHT_END
import dev.sasikanth.rss.reader.data.utils.SEARCH_SNIPPET_HIGHLIGHT_START
import dev.sasikanth.rss.reader.reader.resolvePostListImageUrl
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.PostItemHighlightAlphaSpec
import dev.sasikanth.rss.reader.ui.PostItemReadAlphaSpec
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.readerHeroCornerRadius
import dev.sasikanth.rss.reader.ui.rememberPostSharedImageTransition
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.LocalHasPointer
import dev.sasikanth.rss.reader.utils.LocalWindowSizeClass
import dev.sasikanth.rss.reader.utils.formatRelativeTime
import dev.sasikanth.rss.reader.utils.onPointerContextMenu
import dev.sasikanth.rss.reader.utils.truncateForDisplay
import kotlin.math.roundToInt

@Composable
internal fun rememberLazyAnimatedFloat(
  key: Any,
  targetValue: Float,
  animationSpec: AnimationSpec<Float> = PostItemReadAlphaSpec,
): State<Float> {
  val isEInkMode = LocalEInkMode.current.enabled
  val state = remember(key) { mutableFloatStateOf(targetValue) }
  if (isEInkMode) {
    state.floatValue = targetValue
    return state
  }
  val tracker = remember(key) { LazyFloatAnimTracker(targetValue) }
  if (tracker.lastTarget != targetValue) {
    tracker.hasChanged = true
    tracker.lastTarget = targetValue
  }
  if (tracker.hasChanged) {
    LaunchedEffect(key, targetValue) {
      val anim = tracker.animatable ?: Animatable(state.floatValue).also { tracker.animatable = it }
      anim.animateTo(targetValue, animationSpec) { state.floatValue = value }
    }
  }
  return state
}

@Composable
internal fun ContextMenuHost(
  enabled: Boolean,
  contextMenuOffset: Offset?,
  postLink: String,
  postRead: Boolean,
  config: PostMetadataConfig,
  showDropdown: Boolean,
  onDismissRequest: () -> Unit,
  onTogglePostRead: () -> Unit,
  modifier: Modifier = Modifier,
  onMarkAboveAsRead: (() -> Unit)? = null,
  onMarkBelowAsRead: (() -> Unit)? = null,
  audioDownloadStatus: AudioDownloadStatus? = null,
  onAudioDownloadAction: (() -> Unit)? = null,
  content: @Composable (Modifier) -> Unit,
) {
  Box(modifier = modifier) {
    content(Modifier)

    if (enabled && contextMenuOffset != null) {
      Box(
        modifier =
          Modifier.offset {
            IntOffset(contextMenuOffset.x.roundToInt(), contextMenuOffset.y.roundToInt())
          }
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
}

@Composable
internal fun PostListItem(
  item: ResolvedPost,
  actions: PostItemActions,
  modifier: Modifier = Modifier,
  reduceReadItemAlpha: Boolean = false,
  highlighted: Boolean = false,
  postMetadataConfig: PostMetadataConfig = PostMetadataConfig.DEFAULT,
  contentPadding: PaddingValues = postListPadding,
  blockImages: Boolean = LocalBlockImage.current,
  applyHorizontalSystemBarInsets: Boolean = !LocalIsFloatingPane.current,
  actionLabels: PostActionLabels? = null,
  sharedElementScope: PostSharedElementScope? = null,
  audioFileSizeLabel: String? = null,
  showAudioDownloadIndicator: Boolean = true,
  onAudioDownloadActionOverride: (() -> Unit)? = null,
) {
  var readStatus by remember(item.id, item.read) { mutableStateOf(item.read) }
  val (audioDownloadStatus, defaultAudioDownloadAction) = rememberAudioDownloadActionState(item)
  val onAudioDownloadAction = onAudioDownloadActionOverride ?: defaultAudioDownloadAction
  val readAlpha =
    rememberLazyAnimatedFloat(
      key = item.id,
      targetValue =
        if (readStatus && reduceReadItemAlpha) Constants.ITEM_READ_ALPHA
        else Constants.ITEM_UNREAD_ALPHA,
      animationSpec = PostItemReadAlphaSpec,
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
    rememberLazyAnimatedFloat(
      key = item.id,
      targetValue = if (highlighted) 1f else 0f,
      animationSpec = PostItemHighlightAlphaSpec,
    )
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
      actions.onToggleRead(readStatus)
    },
    onMarkAboveAsRead = actions.onMarkAboveAsRead,
    onMarkBelowAsRead = actions.onMarkBelowAsRead,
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
          .combinedClickable(onClick = actions.onClick, onLongClick = { showDropdown = true })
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
      val sourceSummary =
        PostSourceSummary(
          feedName = item.feedName,
          feedIcon = item.feedIcon,
          feedHomepageLink = item.feedHomepageLink,
          showFeedFavIcon = item.showFeedFavIcon,
          postRead = readStatus,
          postRelativeTimestamp = relativeTimestamp,
          postLink = item.link,
          postBookmarked = item.bookmarked,
          commentsLink = item.commentsLink,
          durationMetadata = durationMetadata,
          postId = item.id,
        )
      val barActions =
        remember(actions, item.id, item.read) {
          actions.copy(
            onToggleRead = { updated ->
              readStatus = updated
              actions.onToggleRead(updated)
            }
          )
        }
      PostActionBar(
        sourceSummary = sourceSummary,
        actions = barActions,
        showDropdown = contextMenuOffset == null && showDropdown,
        onDropdownChange = { showDropdown = it },
        config = postMetadataConfig,
        actionLabels = actionLabels,
        unreadIndicatorCutoutColor = unreadCutoutColor,
        audioDownloadStatus = audioDownloadStatus,
        onAudioDownloadAction = onAudioDownloadAction,
        audioFileSizeLabel = audioFileSizeLabel,
        showAudioDownloadIndicator = showAudioDownloadIndicator,
      )
    }
  }
}

internal val PostItemHighlightHorizontalPadding = 8.dp
private val PostItemCornerRadius = 24.dp
internal val PostItemShape = SmoothRoundedCornerShape(PostItemCornerRadius)
internal val PostListImageSize = Size(256, 256)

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

private class LazyFloatAnimTracker(
  var lastTarget: Float,
  var hasChanged: Boolean = false,
  var animatable: Animatable<Float, AnimationVector1D>? = null,
)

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

private val PostListExpandedPadding = PaddingValues(horizontal = 64.dp)
private val PostListCompactPadding = PaddingValues(0.dp)
