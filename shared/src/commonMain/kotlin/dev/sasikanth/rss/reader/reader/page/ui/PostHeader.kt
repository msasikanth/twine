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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.image.FailedImageUrlCache
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import dev.sasikanth.rss.reader.home.ui.FeaturedImage
import dev.sasikanth.rss.reader.home.ui.PostActionBar
import dev.sasikanth.rss.reader.home.ui.featuredImageMemoryCacheKey
import dev.sasikanth.rss.reader.home.ui.resolveDurationMetadata
import dev.sasikanth.rss.reader.markdown.drawTwoTierSpeechHighlight
import dev.sasikanth.rss.reader.markdown.rememberActiveSpeechWordRangeState
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.reader.ui.ImageClickEvent
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalPostSharedTransitionState
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.rememberPostSharedImageTransition
import dev.sasikanth.rss.reader.ui.rememberReaderBodyTransitionModifier
import dev.sasikanth.rss.reader.utils.ParallaxAlignment
import dev.sasikanth.rss.reader.utils.formatRelativeTime
import dev.sasikanth.rss.reader.utils.getOffsetFractionForPage
import dev.sasikanth.rss.reader.utils.truncateForDisplay
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.readerPostByline

@Composable
internal fun PostHeader(
  readerPost: ResolvedPost,
  showFullArticle: Boolean,
  page: Int,
  pagerState: PagerState,
  darkTheme: Boolean,
  themeVariant: ThemeVariant,
  fromScreen: ReaderScreenArgs.FromScreen,
  onBookmarkClick: () -> Unit,
  onCommentsClick: () -> Unit,
  onMarkAsUnread: () -> Unit,
  onImageClick: (ImageClickEvent) -> Unit,
  modifier: Modifier = Modifier,
  authors: List<String> = emptyList(),
  sharedElementScope: PostSharedElementScope? = null,
  isTitleSpeechHighlighted: Boolean = false,
  speechSentenceHighlightColor: Color = Color.Unspecified,
  speechWordHighlightColor: Color = Color.Unspecified,
  activeSpeechSegmentIndex: Int? = null,
  playbackStateFlow: StateFlow<PlaybackState>? = null,
  isCurrentPage: Boolean = false,
  onTitleHighlightBoundsMeasured: ((topInRootPx: Float, bottomInRootPx: Float) -> Unit)? = null,
) {
  Column(modifier = Modifier.fillMaxWidth().then(modifier)) {
    val title = readerPost.title
    val description = readerPost.description
    val postImage = readerPost.imageUrl
    var imageLoadFailed by
      remember(postImage) {
        mutableStateOf(!postImage.isNullOrBlank() && FailedImageUrlCache.hasFailed(postImage))
      }

    if (!postImage.isNullOrBlank() && !imageLoadFailed) {
      val unlockAspectRatio = UrlUtils.isUnconstrainedMedia(postImage)
      val sharedElementKey = "header:${readerPost.id}:$postImage"
      val memoryCacheKey = featuredImageMemoryCacheKey(postImage, unlockAspectRatio)
      val sourceCornerRadiusDp = if (unlockAspectRatio) 8f else 28f
      val sourceAspectRatio = if (unlockAspectRatio) 0f else 16f / 9f
      val ownCornerRadius = if (unlockAspectRatio) 8.dp else 28.dp
      val peerCornerRadius =
        LocalPostSharedTransitionState.current?.sourceImageCornerRadiusFor(readerPost.id) ?: 16.dp
      val imageTransition =
        rememberPostSharedImageTransition(
          scope = sharedElementScope,
          postId = readerPost.id,
          ownCornerRadius = ownCornerRadius,
          peerCornerRadius = peerCornerRadius,
        )

      Box(
        modifier =
          Modifier.padding(horizontal = 16.dp)
            .align(Alignment.CenterHorizontally)
            .then(imageTransition.modifier)
            .clickable {
              onImageClick(
                ImageClickEvent(
                  imageUrl = postImage,
                  sharedElementKey = sharedElementKey,
                  memoryCacheKey = memoryCacheKey,
                  sourceCornerRadiusDp = sourceCornerRadiusDp,
                  sourceAspectRatio = sourceAspectRatio,
                )
              )
            }
      ) {
        FeaturedImage(
          imageUrl = postImage,
          unlockAspectRatio = unlockAspectRatio,
          sharedElementKey = sharedElementKey,
          externalCornerRadiusProvider = imageTransition.cornerRadiusProvider,
          alignment =
            remember(page, pagerState) {
              ParallaxAlignment(
                horizontalBias = { pagerState.getOffsetFractionForPage(page) },
                multiplier = 2f,
              )
            },
          onSuccess = { FailedImageUrlCache.clearFailed(postImage) },
          onError = { throwable ->
            FailedImageUrlCache.markFailed(postImage, throwable)
            imageLoadFailed = true
          },
        )
      }

      Spacer(modifier = Modifier.requiredHeight(8.dp))
    }

    val colorScheme = AppTheme.colorScheme
    val secondaryColorProducer = remember(colorScheme) { ColorProducer { colorScheme.secondary } }
    val headlineMedium = MaterialTheme.typography.headlineMedium
    val headlineStyle =
      remember(headlineMedium) { headlineMedium.copy(fontWeight = FontWeight.Bold) }
    val bodyTransitionModifier =
      rememberReaderBodyTransitionModifier(enabled = sharedElementScope != null)
    val headlineModifier =
      if (themeVariant == ThemeVariant.Dynamic) {
        val isDark = themeVariant.isDark(darkTheme)
        Modifier.padding(top = 12.dp).graphicsLayer {
          blendMode = if (isDark) BlendMode.Screen else BlendMode.Multiply
        }
      } else {
        Modifier.padding(top = 12.dp)
      }

    val displayTitle =
      remember(title, description) { title.ifBlank { description }.truncateForDisplay() }

    Column(modifier = Modifier.padding(horizontal = 24.dp).then(bodyTransitionModifier)) {
      if (isTitleSpeechHighlighted && displayTitle.isNotEmpty()) {
        val titleRange = remember(displayTitle) { 0..(displayTitle.length - 1) }
        val activeWordRangeState =
          rememberActiveSpeechWordRangeState(
            renderedText = displayTitle,
            sentenceRange = titleRange,
            segmentIndex = activeSpeechSegmentIndex,
            playbackStateFlow = playbackStateFlow,
            isCurrentPage = isCurrentPage,
          )
        var titleLayoutResult by remember(displayTitle) { mutableStateOf<TextLayoutResult?>(null) }
        var titleRootTopPx by remember { mutableStateOf<Float?>(null) }
        var titleLineTopPx by remember(displayTitle) { mutableStateOf<Float?>(null) }
        var titleLineBottomPx by remember(displayTitle) { mutableStateOf<Float?>(null) }

        LaunchedEffect(
          titleRootTopPx,
          titleLineTopPx,
          titleLineBottomPx,
          onTitleHighlightBoundsMeasured,
        ) {
          val callback = onTitleHighlightBoundsMeasured ?: return@LaunchedEffect
          val rootTop = titleRootTopPx ?: return@LaunchedEffect
          val lineTop = titleLineTopPx ?: return@LaunchedEffect
          val lineBottom = titleLineBottomPx ?: return@LaunchedEffect
          callback(rootTop + lineTop, rootTop + lineBottom)
        }

        BasicText(
          modifier =
            headlineModifier
              .drawBehind {
                val layout = titleLayoutResult ?: return@drawBehind
                drawTwoTierSpeechHighlight(
                  layoutResult = layout,
                  sentenceRange = titleRange,
                  wordRange = activeWordRangeState.value,
                  sentenceColor = speechSentenceHighlightColor,
                  wordColor = speechWordHighlightColor,
                )
              }
              .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                  titleRootTopPx = coords.localToRoot(Offset.Zero).y
                }
              },
          text = displayTitle,
          style = headlineStyle,
          color = secondaryColorProducer,
          maxLines = if (title.isBlank()) 4 else Int.MAX_VALUE,
          overflow = TextOverflow.Ellipsis,
          onTextLayout = { result ->
            titleLayoutResult = result
            if (result.lineCount > 0) {
              titleLineTopPx = result.getLineTop(0)
              titleLineBottomPx = result.getLineBottom(result.lineCount - 1)
            }
          },
        )
      } else {
        BasicText(
          modifier = headlineModifier,
          text = displayTitle,
          style = headlineStyle,
          color = secondaryColorProducer,
          maxLines = if (title.isBlank()) 4 else Int.MAX_VALUE,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (authors.isNotEmpty()) {
        Spacer(Modifier.requiredHeight(8.dp))
        ReaderAuthorsByline(authors = authors)
      }

      Spacer(Modifier.requiredHeight(12.dp))

      DisableSelection {
        val readingTime =
          if (showFullArticle) {
            readerPost.articleContentReadingTime ?: readerPost.feedContentReadingTime
          } else {
            readerPost.feedContentReadingTime
          } ?: 0
        val durationMetadata =
          remember(readerPost.audioUrl, readerPost.audioDuration, readerPost.link, readingTime) {
            readerPost.resolveDurationMetadata(readingTimeOverride = readingTime)
          }
        var showDropdown by remember { mutableStateOf(false) }

        PostActionBar(
          feedName = readerPost.feedName,
          feedIcon = readerPost.feedIcon,
          feedHomepageLink = readerPost.feedHomepageLink,
          showFeedFavIcon = readerPost.showFeedFavIcon,
          postRead = readerPost.read,
          postRelativeTimestamp = readerPost.date.formatRelativeTime(),
          postLink = readerPost.link,
          postBookmarked = readerPost.bookmarked,
          commentsLink = readerPost.commentsLink,
          postDurationMetadata = durationMetadata,
          onBookmarkClick = onBookmarkClick,
          onCommentsClick = onCommentsClick,
          onTogglePostReadClick = onMarkAsUnread,
          showDropdown = showDropdown,
          alwaysShowMarkAsUnread = true,
          hideMarkAsOptions = fromScreen == ReaderScreenArgs.FromScreen.Bookmarks,
          config = ReaderPostMetadataConfig,
          onDropdownChange = { showDropdown = it },
          onSourceClick = {},
        )
      }
    }
  }
}

@Composable
internal fun ReaderAuthorsByline(
  authors: List<String>,
  modifier: Modifier = Modifier,
  textAlign: TextAlign = TextAlign.Start,
  maxLines: Int = Int.MAX_VALUE,
) {
  if (authors.isEmpty()) return

  val colorScheme = AppTheme.colorScheme
  val onSurfaceVariantProducer =
    remember(colorScheme) { ColorProducer { colorScheme.onSurfaceVariant } }
  val formattedAuthors = remember(authors) { authors.joinToString(", ") }
  val bylineText = stringResource(Res.string.readerPostByline, formattedAuthors)
  val labelLarge = MaterialTheme.typography.labelLarge
  val bylineStyle = remember(labelLarge, textAlign) { labelLarge.copy(textAlign = textAlign) }

  BasicText(
    modifier = modifier,
    text = bylineText,
    style = bylineStyle,
    color = onSurfaceVariantProducer,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
  )
}
