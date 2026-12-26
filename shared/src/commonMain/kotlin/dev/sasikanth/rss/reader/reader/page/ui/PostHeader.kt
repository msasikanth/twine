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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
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
import dev.sasikanth.rss.reader.home.ui.PostItemActions
import dev.sasikanth.rss.reader.home.ui.PostSourceSummary
import dev.sasikanth.rss.reader.home.ui.featuredImageMemoryCacheKey
import dev.sasikanth.rss.reader.home.ui.resolveDurationMetadata
import dev.sasikanth.rss.reader.markdown.ActiveFindMatchBounds
import dev.sasikanth.rss.reader.markdown.LocalReaderFindPresentation
import dev.sasikanth.rss.reader.markdown.buildFindHighlightGeometries
import dev.sasikanth.rss.reader.markdown.buildSpeechHighlightSegments
import dev.sasikanth.rss.reader.markdown.drawCachedFindHighlights
import dev.sasikanth.rss.reader.markdown.drawSmoothHighlightSegments
import dev.sasikanth.rss.reader.markdown.rememberSelectionBoundsTracker
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.reader.find.READER_FIND_HEADER_BYLINE_KEY
import dev.sasikanth.rss.reader.reader.find.READER_FIND_HEADER_TITLE_KEY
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
  speechHighlightColor: Color = Color.Unspecified,
  onTitleHighlightBoundsMeasure: ((topInRootPx: Float, bottomInRootPx: Float) -> Unit)? = null,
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
      ReaderFindHighlightText(
        modifier = headlineModifier,
        text = displayTitle,
        leafKey = READER_FIND_HEADER_TITLE_KEY,
        style = headlineStyle,
        colorProducer = secondaryColorProducer,
        maxLines = if (title.isBlank()) 4 else Int.MAX_VALUE,
        overflow = TextOverflow.Ellipsis,
        isSpeechHighlighted = isTitleSpeechHighlighted,
        speechHighlightColor = speechHighlightColor,
        onSpeechHighlightBoundsMeasure = onTitleHighlightBoundsMeasure,
      )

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
          sourceSummary =
            PostSourceSummary(
              feedName = readerPost.feedName,
              feedIcon = readerPost.feedIcon,
              feedHomepageLink = readerPost.feedHomepageLink,
              showFeedFavIcon = readerPost.showFeedFavIcon,
              postRead = readerPost.read,
              postRelativeTimestamp = readerPost.date.formatRelativeTime(),
              postLink = readerPost.link,
              postBookmarked = readerPost.bookmarked,
              commentsLink = readerPost.commentsLink,
              durationMetadata = durationMetadata,
            ),
          actions =
            PostItemActions(
              onBookmarkClick = onBookmarkClick,
              onCommentsClick = onCommentsClick,
              onToggleRead = { onMarkAsUnread() },
            ),
          showDropdown = showDropdown,
          alwaysShowMarkAsUnread = true,
          hideMarkAsOptions =
            fromScreen == ReaderScreenArgs.FromScreen.Bookmarks ||
              fromScreen == ReaderScreenArgs.FromScreen.Highlights,
          config = ReaderPostMetadataConfig,
          onDropdownChange = { showDropdown = it },
        )
      }
    }
  }
}

@Composable
internal fun ReaderFindHighlightText(
  text: String,
  leafKey: String,
  style: TextStyle,
  colorProducer: ColorProducer,
  modifier: Modifier = Modifier,
  maxLines: Int = Int.MAX_VALUE,
  overflow: TextOverflow = TextOverflow.Clip,
  isSpeechHighlighted: Boolean = false,
  speechHighlightColor: Color = Color.Unspecified,
  onSpeechHighlightBoundsMeasure: ((topInRootPx: Float, bottomInRootPx: Float) -> Unit)? = null,
) {
  val findPresentation = LocalReaderFindPresentation.current
  val leafMatches = findPresentation?.matchesForLeaf(leafKey).orEmpty()
  val hasSpeechHighlight = isSpeechHighlighted && text.isNotEmpty()
  val hasFindMatches = findPresentation != null && leafMatches.isNotEmpty()

  if (!hasSpeechHighlight && !hasFindMatches) {
    val selectionTracker = rememberSelectionBoundsTracker(text)
    BasicText(
      modifier = modifier.then(selectionTracker.modifier),
      text = text,
      style = style,
      color = colorProducer,
      maxLines = maxLines,
      overflow = overflow,
      onTextLayout = selectionTracker.onTextLayout,
    )
    return
  }

  val activeMatch =
    if (findPresentation != null) {
      leafMatches.firstOrNull { it.matchIndex == findPresentation.activeMatchIndex }
    } else {
      null
    }
  val activeMatchIndex = activeMatch?.matchIndex
  var layoutResult by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
  var rootTopPx by remember(text, activeMatchIndex) { mutableStateOf<Float?>(null) }
  var speechLineTopPx by remember(text) { mutableStateOf<Float?>(null) }
  var speechLineBottomPx by remember(text) { mutableStateOf<Float?>(null) }
  var findLineTopPx by
    remember(activeMatchIndex, activeMatch?.range) { mutableStateOf<Float?>(null) }
  var findLineBottomPx by
    remember(activeMatchIndex, activeMatch?.range) { mutableStateOf<Float?>(null) }

  LaunchedEffect(
    hasSpeechHighlight,
    rootTopPx,
    speechLineTopPx,
    speechLineBottomPx,
    onSpeechHighlightBoundsMeasure,
  ) {
    if (!hasSpeechHighlight) return@LaunchedEffect
    val callback = onSpeechHighlightBoundsMeasure ?: return@LaunchedEffect
    val rTop = rootTopPx ?: return@LaunchedEffect
    val top = speechLineTopPx ?: return@LaunchedEffect
    val bottom = speechLineBottomPx ?: return@LaunchedEffect
    callback(rTop + top, rTop + bottom)
  }

  LaunchedEffect(
    activeMatchIndex,
    findPresentation?.onActiveMatchBoundsMeasured,
    rootTopPx,
    findLineTopPx,
    findLineBottomPx,
  ) {
    val matchIdx = activeMatchIndex ?: return@LaunchedEffect
    val callback = findPresentation?.onActiveMatchBoundsMeasured ?: return@LaunchedEffect
    val rTop = rootTopPx ?: return@LaunchedEffect
    val top = findLineTopPx ?: return@LaunchedEffect
    val bottom = findLineBottomPx ?: return@LaunchedEffect
    callback(
      ActiveFindMatchBounds(
        matchIndex = matchIdx,
        topInRootPx = rTop + top,
        bottomInRootPx = rTop + bottom,
      )
    )
  }

  val selectionTracker = rememberSelectionBoundsTracker(text)
  BasicText(
    modifier =
      modifier
        .then(selectionTracker.modifier)
        .drawWithCache {
          val layout = layoutResult
          val speechSegments =
            if (layout != null && hasSpeechHighlight) {
              buildSpeechHighlightSegments(layoutResult = layout, range = 0..(text.length - 1))
            } else {
              emptyList()
            }
          val findGeometries =
            if (layout != null && findPresentation != null && leafMatches.isNotEmpty()) {
              buildFindHighlightGeometries(layoutResult = layout, matches = leafMatches)
            } else {
              emptyList()
            }
          onDrawBehind {
            if (speechSegments.isNotEmpty()) {
              drawSmoothHighlightSegments(segments = speechSegments, color = speechHighlightColor)
            }
            if (findPresentation != null && findGeometries.isNotEmpty()) {
              drawCachedFindHighlights(
                geometries = findGeometries,
                activeMatchIndex = findPresentation.activeMatchIndex,
                passiveColor = findPresentation.passiveHighlightColor,
                activeColor = findPresentation.activeHighlightColor,
              )
            }
          }
        }
        .onGloballyPositioned { coords ->
          if (coords.isAttached) {
            rootTopPx = coords.localToRoot(Offset.Zero).y
          }
        },
    text = text,
    style = style,
    color = colorProducer,
    maxLines = maxLines,
    overflow = overflow,
    onTextLayout = { result ->
      layoutResult = result
      selectionTracker.onTextLayout?.invoke(result)
      if (hasSpeechHighlight && result.lineCount > 0) {
        speechLineTopPx = result.getLineTop(0)
        speechLineBottomPx = result.getLineBottom(result.lineCount - 1)
      }
      if (activeMatch != null && text.isNotEmpty() && !activeMatch.range.isEmpty()) {
        val lastIdx = text.length - 1
        val startOffset = activeMatch.range.first.coerceIn(0, lastIdx)
        val endOffset = activeMatch.range.last.coerceIn(startOffset, lastIdx)
        findLineTopPx = result.getLineTop(result.getLineForOffset(startOffset))
        findLineBottomPx = result.getLineBottom(result.getLineForOffset(endOffset))
      }
    },
  )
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

  ReaderFindHighlightText(
    modifier = modifier,
    text = bylineText,
    leafKey = READER_FIND_HEADER_BYLINE_KEY,
    style = bylineStyle,
    colorProducer = onSurfaceVariantProducer,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
  )
}
