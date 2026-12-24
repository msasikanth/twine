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

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.LocalPlatformContext
import com.mikepenz.markdown.compose.MarkdownElement
import com.mikepenz.markdown.compose.components.MarkdownComponents
import com.mikepenz.markdown.model.State
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.components.image.AsyncImage
import dev.sasikanth.rss.reader.components.image.resolveCachedImageMemoryKey
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import dev.sasikanth.rss.reader.home.ui.PostActionBar
import dev.sasikanth.rss.reader.home.ui.PostDurationMetadata
import dev.sasikanth.rss.reader.home.ui.postListImageMemoryCacheKey
import dev.sasikanth.rss.reader.markdown.ActiveFindMatchBounds
import dev.sasikanth.rss.reader.reader.ReaderContentType
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.reader.find.READER_FIND_HEADER_TITLE_KEY
import dev.sasikanth.rss.reader.reader.find.ReaderFindTarget
import dev.sasikanth.rss.reader.reader.page.ReaderProcessingProgress
import dev.sasikanth.rss.reader.reader.ui.READER_BACKDROP_SCROLL_FADE_DISTANCE
import dev.sasikanth.rss.reader.reader.ui.resolveReaderBackdropScrollVisibility
import dev.sasikanth.rss.reader.resources.icons.Play
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalImageSharedElementScopeKey
import dev.sasikanth.rss.reader.ui.LocalPostSharedTransitionState
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.rememberPostSharedImageTransition
import dev.sasikanth.rss.reader.ui.rememberReaderBodyTransitionModifier
import dev.sasikanth.rss.reader.ui.rememberReaderHeroChromeTransitionModifier
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.formatRelativeTime
import kotlin.math.roundToInt
import org.intellij.markdown.MarkdownTokenTypes
import org.intellij.markdown.ast.ASTNode
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.cdWatchVideo
import twine.shared.generated.resources.readLess
import twine.shared.generated.resources.readMore

private val VideoHeroShape = SmoothRoundedCornerShape(20.dp)
private val DescriptionCardShape = SmoothRoundedCornerShape(20.dp)
private val VideoHeroScrim = Color.Black.copy(alpha = 0.18f)
private val VideoPlayButtonBackground = Color.Black.copy(alpha = 0.62f)
private val VideoPlayButtonBorder = Color.White.copy(alpha = 0.24f)
private val VideoProviderBadgeBackground = Color.Black.copy(alpha = 0.72f)
private val CollapsedDescriptionMaxHeight = 220.dp
private const val LONG_DESCRIPTION_CHAR_THRESHOLD = 420
private const val LONG_DESCRIPTION_BLOCK_THRESHOLD = 4

@Composable
internal fun VideoReaderPage(
  readerPost: ResolvedPost,
  contentType: ReaderContentType.Video,
  markdownContentState: State,
  contentParsingProgress: ReaderProcessingProgress,
  markdownComponents: MarkdownComponents,
  fromScreen: ReaderScreenArgs.FromScreen,
  contentPaddingValues: PaddingValues,
  onWatchVideo: (String) -> Unit,
  onBookmarkClick: () -> Unit,
  onCommentsClick: () -> Unit,
  onMarkAsUnread: () -> Unit,
  onContentWidthChanged: (Dp) -> Unit,
  modifier: Modifier = Modifier,
  authors: List<String> = emptyList(),
  sharedElementScope: PostSharedElementScope? = null,
  onBackdropVisibilityProviderChanged: ((() -> Float)?) -> Unit = {},
  onScrollStateChanged: (LazyListState?) -> Unit = {},
  displayTitle: String = readerPost.title,
  bylineText: String? = null,
  findScrollRequest: ReaderFindScrollRequest? = null,
  latestFindBounds: ActiveFindMatchBounds? = null,
  onFindContextUpdated: (ReaderPageFindContext) -> Unit = {},
  highlightScrollRequest: ReaderHighlightScrollRequest? = null,
  latestJumpHighlightBounds: Triple<String, Float, Float>? = null,
) {
  val listState = rememberLazyListState()
  val density = LocalDensity.current
  DisposableEffect(readerPost.id, listState) {
    onScrollStateChanged(listState)
    onDispose { onScrollStateChanged(null) }
  }
  val fadeDistancePx = with(density) { READER_BACKDROP_SCROLL_FADE_DISTANCE.toPx() }
  val backdropVisibilityProvider =
    remember(listState, fadeDistancePx) {
      {
        resolveReaderBackdropScrollVisibility(
          firstVisibleItemIndex = listState.firstVisibleItemIndex,
          firstVisibleItemScrollOffset = listState.firstVisibleItemScrollOffset,
          fadeDistancePx = fadeDistancePx,
        )
      }
    }
  DisposableEffect(readerPost.id, backdropVisibilityProvider) {
    onBackdropVisibilityProviderChanged(backdropVisibilityProvider)
    onDispose { onBackdropVisibilityProviderChanged(null) }
  }

  val topPadding = contentPaddingValues.calculateTopPadding()
  val bottomPadding = contentPaddingValues.calculateBottomPadding()
  val topPaddingPx = with(density) { topPadding.toPx() }
  val bottomPaddingPx = with(density) { bottomPadding.toPx() }
  val safeTopMarginPx = with(density) { 40.dp.toPx() }
  val safeBottomMarginPx = with(density) { 88.dp.toPx() }
  val scrollTolerancePx = with(density) { 8.dp.toPx() }
  val lazyColumnContentPadding =
    remember(bottomPadding) { PaddingValues(bottom = bottomPadding + 48.dp) }

  val thumbnailUrl =
    remember(readerPost.imageUrl, contentType.videoUrl) {
      UrlUtils.youTubeThumbnail(contentType.videoUrl)
        ?: UrlUtils.upgradeYouTubeThumbnail(readerPost.imageUrl)
    }

  val colorScheme = AppTheme.colorScheme
  var isDescriptionExpanded by rememberSaveable(readerPost.id) { mutableStateOf(false) }
  var listRootTopPx by remember(readerPost.id) { mutableStateOf<Float?>(null) }
  var isFindScrolling by remember(readerPost.id) { mutableStateOf(false) }
  var lastRefinedFindToken by remember(readerPost.id) { mutableLongStateOf(-1L) }
  var isHighlightScrolling by remember(readerPost.id) { mutableStateOf(false) }
  var lastRefinedHighlightToken by remember(readerPost.id) { mutableLongStateOf(-1L) }

  val descriptionItemIndex =
    2 + (if (contentParsingProgress == ReaderProcessingProgress.Loading) 1 else 0)
  val resolveFindLazyIndex =
    remember(descriptionItemIndex) {
      { target: ReaderFindTarget ->
        when (target) {
          ReaderFindTarget.HeaderTitle,
          ReaderFindTarget.HeaderByline -> 1
          is ReaderFindTarget.MarkdownBlock -> descriptionItemIndex
        }
      }
    }

  LaunchedEffect(
    readerPost.id,
    displayTitle,
    bylineText,
    markdownContentState,
    listState,
    resolveFindLazyIndex,
  ) {
    onFindContextUpdated(
      ReaderPageFindContext(
        postId = readerPost.id,
        displayTitle = displayTitle,
        bylineText = bylineText,
        markdownContentState = markdownContentState,
        firstVisibleLazyIndexProvider = { listState.firstVisibleItemIndex },
        resolveLazyIndex = resolveFindLazyIndex,
      )
    )
  }

  LaunchedEffect(findScrollRequest?.token) {
    val request = findScrollRequest ?: return@LaunchedEffect
    if (request.match.target is ReaderFindTarget.MarkdownBlock && !isDescriptionExpanded) {
      isDescriptionExpanded = true
      withFrameNanos {}
    }
    val targetIndex = resolveFindLazyIndex(request.match.target)
    if (listState.layoutInfo.visibleItemsInfo.none { it.index == targetIndex }) {
      val viewportHeightPx = listState.layoutInfo.viewportSize.height.toFloat()
      val usableHeightPx = (viewportHeightPx - topPaddingPx - bottomPaddingPx).coerceAtLeast(0f)
      val idealTopPx =
        (topPaddingPx + (usableHeightPx * 0.25f).coerceAtLeast(safeTopMarginPx)).roundToInt()
      isFindScrolling = true
      try {
        listState.scrollToReaderIndex(targetIndex = targetIndex, idealTopOffsetPx = idealTopPx)
      } finally {
        isFindScrolling = false
      }
    }
  }

  LaunchedEffect(findScrollRequest?.token, latestFindBounds, listRootTopPx, isFindScrolling) {
    val request = findScrollRequest ?: return@LaunchedEffect
    if (isFindScrolling || request.token == lastRefinedFindToken) return@LaunchedEffect
    val bounds = latestFindBounds ?: return@LaunchedEffect
    if (bounds.matchIndex != request.match.matchIndex) return@LaunchedEffect
    val rootTop = listRootTopPx ?: return@LaunchedEffect
    lastRefinedFindToken = request.token
    refineScrollToActiveMatch(
      listState = listState,
      listRootTopPx = rootTop,
      bounds = bounds,
      topPaddingPx = topPaddingPx,
      bottomPaddingPx = bottomPaddingPx,
      safeTopMarginPx = safeTopMarginPx,
      safeBottomMarginPx = safeBottomMarginPx,
      scrollTolerancePx = scrollTolerancePx,
    )
  }

  LaunchedEffect(highlightScrollRequest?.token) {
    val request = highlightScrollRequest ?: return@LaunchedEffect
    if (!isDescriptionExpanded) {
      isDescriptionExpanded = true
      withFrameNanos {}
    }
    val targetIndex = resolveFindLazyIndex(request.target)
    if (listState.layoutInfo.visibleItemsInfo.none { it.index == targetIndex }) {
      val viewportHeightPx = listState.layoutInfo.viewportSize.height.toFloat()
      val usableHeightPx = (viewportHeightPx - topPaddingPx - bottomPaddingPx).coerceAtLeast(0f)
      val idealTopPx =
        (topPaddingPx + (usableHeightPx * 0.25f).coerceAtLeast(safeTopMarginPx)).roundToInt()
      isHighlightScrolling = true
      try {
        listState.scrollToReaderIndex(targetIndex = targetIndex, idealTopOffsetPx = idealTopPx)
      } finally {
        isHighlightScrolling = false
      }
    }
  }

  LaunchedEffect(
    highlightScrollRequest?.token,
    latestJumpHighlightBounds,
    listRootTopPx,
    isHighlightScrolling,
  ) {
    val request = highlightScrollRequest ?: return@LaunchedEffect
    if (isHighlightScrolling || request.token == lastRefinedHighlightToken) return@LaunchedEffect
    val (id, topInRoot, bottomInRoot) = latestJumpHighlightBounds ?: return@LaunchedEffect
    if (id != request.highlightId) return@LaunchedEffect
    val rootTop = listRootTopPx ?: return@LaunchedEffect
    lastRefinedHighlightToken = request.token
    refineScrollToActiveMatch(
      listState = listState,
      listRootTopPx = rootTop,
      bounds =
        ActiveFindMatchBounds(
          matchIndex = 0,
          topInRootPx = topInRoot,
          bottomInRootPx = bottomInRoot,
        ),
      topPaddingPx = topPaddingPx,
      bottomPaddingPx = bottomPaddingPx,
      safeTopMarginPx = safeTopMarginPx,
      safeBottomMarginPx = safeBottomMarginPx,
      scrollTolerancePx = scrollTolerancePx,
    )
  }

  val bodyTransitionModifier =
    rememberReaderBodyTransitionModifier(enabled = sharedElementScope != null)
  val heroOverlayChromeModifier =
    rememberReaderHeroChromeTransitionModifier(enabled = sharedElementScope != null)

  LazyColumn(
    modifier =
      modifier
        .fillMaxSize()
        .onGloballyPositioned { coords ->
          if (coords.isAttached) {
            listRootTopPx = coords.localToRoot(Offset.Zero).y
          }
        }
        .readerContentWidthAndScrims(
          listState = listState,
          topPadding = topPadding,
          onContentWidthChanged = onContentWidthChanged,
          horizontalPadding = 64.dp,
          backdropVisibilityProvider = backdropVisibilityProvider,
        ),
    state = listState,
    overscrollEffect = null,
    contentPadding = lazyColumnContentPadding,
  ) {
    item(key = "video-hero", contentType = "video-hero") {
      val peerCornerRadius =
        LocalPostSharedTransitionState.current?.sourceImageCornerRadiusFor(readerPost.id) ?: 16.dp
      val imageTransition =
        rememberPostSharedImageTransition(
          scope = sharedElementScope,
          postId = readerPost.id,
          ownCornerRadius = 20.dp,
          peerCornerRadius = peerCornerRadius,
        )
      Column(modifier = Modifier.fillMaxWidth().padding(top = topPadding + 8.dp, bottom = 16.dp)) {
        DisableSelection {
          Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
          ) {
            VideoHeroSurface(
              thumbnailUrl = thumbnailUrl,
              providerLabel = contentType.providerLabel,
              onClick = { onWatchVideo(contentType.videoUrl) },
              sharedModifier = imageTransition.modifier,
              clipModifier = imageTransition.clipModifier,
              overlayChromeModifier = heroOverlayChromeModifier,
              fallbackPlaceholderUrl = readerPost.imageUrl,
            )
          }
        }
      }
    }

    item(key = "video-metadata", contentType = "video-metadata") {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).then(bodyTransitionModifier),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        val headlineSmall = MaterialTheme.typography.headlineSmall
        val titleStyle =
          remember(headlineSmall) { headlineSmall.copy(fontWeight = FontWeight.Bold) }
        val titleColorProducer = remember(colorScheme) { ColorProducer { colorScheme.onSurface } }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          ReaderFindHighlightText(
            text = displayTitle,
            leafKey = READER_FIND_HEADER_TITLE_KEY,
            style = titleStyle,
            colorProducer = titleColorProducer,
            maxLines = if (readerPost.title.isBlank()) 4 else Int.MAX_VALUE,
            overflow = TextOverflow.Ellipsis,
          )

          if (authors.isNotEmpty()) {
            ReaderAuthorsByline(authors = authors)
          }
        }

        DisableSelection {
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
            postDurationMetadata = PostDurationMetadata.None,
            onBookmarkClick = onBookmarkClick,
            onCommentsClick = onCommentsClick,
            onTogglePostReadClick = onMarkAsUnread,
            showDropdown = showDropdown,
            alwaysShowMarkAsUnread = true,
            hideMarkAsOptions =
              fromScreen == ReaderScreenArgs.FromScreen.Bookmarks ||
                fromScreen == ReaderScreenArgs.FromScreen.Highlights,
            config = ReaderPostMetadataConfig,
            onDropdownChange = { showDropdown = it },
            onSourceClick = {},
          )
        }
      }
    }

    if (contentParsingProgress == ReaderProcessingProgress.Loading) {
      item(key = "progress-indicator", contentType = "progress-indicator") {
        ReaderProgressIndicator(
          modifier = Modifier.padding(top = 16.dp).then(bodyTransitionModifier)
        )
      }
    }

    if (
      markdownContentState is State.Success &&
        hasNonWhitespaceMarkdownChildren(markdownContentState.node.children)
    ) {
      item(key = "video-description-card", contentType = "video-description-card") {
        Spacer(Modifier.requiredHeight(16.dp))
        VideoDescriptionCard(
          postId = readerPost.id,
          markdownContentState = markdownContentState,
          markdownComponents = markdownComponents,
          isExpanded = isDescriptionExpanded,
          onToggleExpanded = { isDescriptionExpanded = !isDescriptionExpanded },
          modifier = Modifier.padding(horizontal = 16.dp).then(bodyTransitionModifier),
        )
      }
    }
  }
}

@Composable
private fun VideoHeroSurface(
  thumbnailUrl: String?,
  providerLabel: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  sharedModifier: Modifier = Modifier,
  clipModifier: Modifier = Modifier.clip(VideoHeroShape),
  overlayChromeModifier: Modifier = Modifier,
  fallbackPlaceholderUrl: String? = null,
) {
  val watchLabel = stringResource(Res.string.cdWatchVideo)
  val shouldBlockImage = LocalBlockImage.current
  val context = LocalPlatformContext.current
  val placeholderMemoryCacheKey =
    remember(context, thumbnailUrl, fallbackPlaceholderUrl) {
      resolveCachedImageMemoryKey(
        context = context,
        candidateKeys =
          listOfNotNull(
            thumbnailUrl,
            fallbackPlaceholderUrl?.let(::postListImageMemoryCacheKey),
            fallbackPlaceholderUrl,
          ),
      )
    }

  Box(
    modifier =
      modifier
        .widthIn(max = 840.dp)
        .fillMaxWidth()
        .aspectRatio(16f / 9f)
        .then(sharedModifier)
        .then(clipModifier)
        .background(Color.Black)
        .semantics { role = Role.Button }
        .clickable(onClickLabel = watchLabel, onClick = onClick)
  ) {
    if (!thumbnailUrl.isNullOrBlank() && !shouldBlockImage) {
      AsyncImage(
        url = thumbnailUrl,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        placeholderMemoryCacheKey = placeholderMemoryCacheKey,
        modifier = Modifier.fillMaxSize(),
      )
    }

    Box(modifier = Modifier.fillMaxSize().then(overlayChromeModifier).background(VideoHeroScrim))

    Box(
      modifier =
        Modifier.align(Alignment.Center)
          .then(overlayChromeModifier)
          .size(64.dp)
          .clip(CircleShape)
          .background(VideoPlayButtonBackground)
          .border(width = 1.dp, color = VideoPlayButtonBorder, shape = CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        modifier = Modifier.size(32.dp),
        imageVector = TwineIcons.Play,
        contentDescription = watchLabel,
        tint = Color.White,
      )
    }

    Box(
      modifier =
        Modifier.align(Alignment.BottomEnd)
          .padding(12.dp)
          .then(overlayChromeModifier)
          .clip(CircleShape)
          .background(VideoProviderBadgeBackground)
          .padding(horizontal = 10.dp, vertical = 4.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = providerLabel,
        style = MaterialTheme.typography.labelSmall,
        color = Color.White,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun VideoDescriptionCard(
  postId: String,
  markdownContentState: State.Success,
  markdownComponents: MarkdownComponents,
  isExpanded: Boolean,
  onToggleExpanded: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val isLong =
    remember(markdownContentState.content, markdownContentState.node.children) {
      isLongVideoDescription(
        content = markdownContentState.content,
        children = markdownContentState.node.children,
      )
    }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(DescriptionCardShape)
        .background(colorScheme.surfaceContainerLow)
        .animateContentSize()
        .padding(16.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    val contentModifier =
      if (isLong && !isExpanded) {
        Modifier.fillMaxWidth().heightIn(max = CollapsedDescriptionMaxHeight).clipToBounds()
      } else {
        Modifier.fillMaxWidth()
      }

    Column(modifier = contentModifier) {
      markdownContentState.node.children.forEach { node ->
        CompositionLocalProvider(
          LocalImageSharedElementScopeKey provides "$postId:${node.markdownNodeKey()}"
        ) {
          MarkdownElement(
            node = node,
            components = markdownComponents,
            content = markdownContentState.content,
            includeSpacer = true,
          )
        }
      }
    }

    if (isLong) {
      DisableSelection {
        TranslucentButton(
          text =
            stringResource(
              if (isExpanded) {
                Res.string.readLess
              } else {
                Res.string.readMore
              }
            ),
          onClick = onToggleExpanded,
        )
      }
    }
  }
}

internal fun hasNonWhitespaceMarkdownChildren(children: List<ASTNode>): Boolean {
  return children.any {
    it.type != MarkdownTokenTypes.EOL && it.type != MarkdownTokenTypes.WHITE_SPACE
  }
}

internal fun isLongVideoDescription(content: String, children: List<ASTNode>): Boolean {
  if (content.length > LONG_DESCRIPTION_CHAR_THRESHOLD) return true
  val blockCount =
    children.count {
      it.type != MarkdownTokenTypes.EOL && it.type != MarkdownTokenTypes.WHITE_SPACE
    }
  return blockCount > LONG_DESCRIPTION_BLOCK_THRESHOLD
}
