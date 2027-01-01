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

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.LocalPlatformContext
import com.mikepenz.markdown.compose.components.MarkdownComponents
import com.mikepenz.markdown.model.State
import dev.sasikanth.rss.reader.components.image.AsyncImage
import dev.sasikanth.rss.reader.components.image.resolveCachedImageMemoryKey
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import dev.sasikanth.rss.reader.home.ui.PostActionBar
import dev.sasikanth.rss.reader.home.ui.PostDurationMetadata
import dev.sasikanth.rss.reader.home.ui.PostItemActions
import dev.sasikanth.rss.reader.home.ui.PostSourceSummary
import dev.sasikanth.rss.reader.home.ui.postListImageMemoryCacheKey
import dev.sasikanth.rss.reader.markdown.ActiveFindMatchBounds
import dev.sasikanth.rss.reader.reader.ReaderContentType
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.reader.find.READER_FIND_HEADER_TITLE_KEY
import dev.sasikanth.rss.reader.reader.find.ReaderFindTarget
import dev.sasikanth.rss.reader.reader.page.ReaderProcessingProgress
import dev.sasikanth.rss.reader.reader.ui.LocalReaderIsCurrentPageProvider
import dev.sasikanth.rss.reader.reader.ui.READER_BACKDROP_SCROLL_FADE_DISTANCE
import dev.sasikanth.rss.reader.reader.ui.resolveReaderBackdropScrollVisibility
import dev.sasikanth.rss.reader.resources.icons.Play
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.LocalPostSharedTransitionState
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.rememberPostSharedImageTransition
import dev.sasikanth.rss.reader.ui.rememberReaderBodyTransitionModifier
import dev.sasikanth.rss.reader.ui.rememberReaderHeroChromeTransitionModifier
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.formatRelativeTime
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.cdWatchVideo

@Composable
internal fun VideoReaderPage(
  readerPost: ResolvedPost,
  contentType: ReaderContentType.Video,
  markdownContentState: State,
  contentParsingProgress: ReaderProcessingProgress,
  markdownComponents: MarkdownComponents,
  isDarkTheme: Boolean,
  themeVariant: ThemeVariant,
  fromScreen: ReaderScreenArgs.FromScreen,
  contentPaddingValues: PaddingValues,
  postActions: ReaderPagePostActions,
  hostCallbacks: ReaderPageHostCallbacks,
  modifier: Modifier = Modifier,
  authors: List<String> = emptyList(),
  sharedElementScope: PostSharedElementScope? = null,
  displayTitle: String = readerPost.title,
  bylineText: String? = null,
  searchAndHighlightState: ReaderSearchAndHighlightState = ReaderSearchAndHighlightState(),
  playYouTubeVideosInApp: Boolean = false,
  onPauseAudio: () -> Unit = {},
) {
  val findScrollRequest = searchAndHighlightState.findScrollRequest
  val latestFindBounds = searchAndHighlightState.latestFindBounds
  val highlightScrollRequest = searchAndHighlightState.highlightScrollRequest
  val latestJumpHighlightBounds = searchAndHighlightState.latestJumpHighlightBounds
  val currentOnScrollStateChanged by rememberUpdatedState(hostCallbacks.onScrollStateChange)
  val currentOnBackdropVisibilityProviderChanged by
    rememberUpdatedState(hostCallbacks.onBackdropVisibilityProviderChange)
  val currentOnFindContextUpdated by rememberUpdatedState(hostCallbacks.onFindContextUpdate)

  val listState = rememberLazyListState()
  val density = LocalDensity.current
  DisposableEffect(readerPost.id, listState) {
    currentOnScrollStateChanged(listState)
    onDispose { currentOnScrollStateChanged(null) }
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
    currentOnBackdropVisibilityProviderChanged(backdropVisibilityProvider)
    onDispose { currentOnBackdropVisibilityProviderChanged(null) }
  }

  val topPadding = contentPaddingValues.calculateTopPadding()
  val bottomPadding = contentPaddingValues.calculateBottomPadding()
  val topPaddingPx = with(density) { topPadding.toPx() }
  val bottomPaddingPx = with(density) { bottomPadding.toPx() }
  val safeTopMarginPx = with(density) { 40.dp.toPx() }
  val safeBottomMarginPx = with(density) { 88.dp.toPx() }
  val scrollTolerancePx = with(density) { 8.dp.toPx() }
  val lazyColumnContentPadding =
    remember(topPadding, bottomPadding) {
      PaddingValues(top = topPadding, bottom = bottomPadding + 48.dp)
    }

  val thumbnailUrl =
    remember(readerPost.imageUrl, contentType.videoUrl) {
      UrlUtils.youTubeThumbnail(contentType.videoUrl)
        ?: UrlUtils.upgradeYouTubeThumbnail(readerPost.imageUrl)
    }
  val isEInkMode = LocalEInkMode.current.enabled
  val youTubeVideoId =
    remember(contentType.videoUrl) { UrlUtils.youTubeVideoId(contentType.videoUrl) }
  val youTubeStartSeconds =
    remember(contentType.videoUrl) { UrlUtils.youTubeStartSeconds(contentType.videoUrl) }
  val canPlayInline =
    canPlayYouTubeInline(
      videoUrl = contentType.videoUrl,
      playYouTubeVideosInApp = playYouTubeVideosInApp,
      isEInkMode = isEInkMode,
    )
  val currentOnPauseAudio by rememberUpdatedState(onPauseAudio)

  val colorScheme = AppTheme.colorScheme
  var listRootTopPx by remember(readerPost.id) { mutableStateOf<Float?>(null) }
  var isFindScrolling by remember(readerPost.id) { mutableStateOf(false) }
  var lastRefinedFindToken by remember(readerPost.id) { mutableLongStateOf(-1L) }
  var isHighlightScrolling by remember(readerPost.id) { mutableStateOf(false) }
  var lastRefinedHighlightToken by remember(readerPost.id) { mutableLongStateOf(-1L) }

  val headerItemsCount =
    1 + (if (contentParsingProgress == ReaderProcessingProgress.Loading) 1 else 0)
  val resolveFindLazyIndex =
    remember(headerItemsCount) {
      { target: ReaderFindTarget ->
        when (target) {
          ReaderFindTarget.HeaderTitle,
          ReaderFindTarget.HeaderByline -> 0
          is ReaderFindTarget.MarkdownBlock -> headerItemsCount + target.blockIndex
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
    currentOnFindContextUpdated(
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
    val targetIndex = resolveFindLazyIndex(request.match.target)
    if (listState.layoutInfo.visibleItemsInfo.none { it.index == targetIndex }) {
      val viewportHeightPx = listState.layoutInfo.viewportSize.height.toFloat()
      val usableHeightPx = (viewportHeightPx - topPaddingPx - bottomPaddingPx).coerceAtLeast(0f)
      val idealTopPx =
        (topPaddingPx + (usableHeightPx * 0.3f).coerceAtLeast(safeTopMarginPx)).roundToInt()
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
          onContentWidthChanged = hostCallbacks.onContentWidthChange,
          backdropVisibilityProvider = backdropVisibilityProvider,
        ),
    state = listState,
    overscrollEffect = null,
    contentPadding = lazyColumnContentPadding,
  ) {
    item(key = "video-header", contentType = "video-header") {
      val peerCornerRadius =
        LocalPostSharedTransitionState.current?.sourceImageCornerRadiusFor(readerPost.id) ?: 16.dp
      val imageTransition =
        rememberPostSharedImageTransition(
          scope = sharedElementScope,
          postId = readerPost.id,
          ownCornerRadius = VideoHeroCornerRadius,
          peerCornerRadius = peerCornerRadius,
        )
      val secondaryColorProducer = remember(colorScheme) { ColorProducer { colorScheme.secondary } }
      val headlineMedium = MaterialTheme.typography.headlineMedium
      val headlineStyle =
        remember(headlineMedium) { headlineMedium.copy(fontWeight = FontWeight.Bold) }
      val headlineModifier =
        if (themeVariant == ThemeVariant.Dynamic) {
          val isDark = themeVariant.isDark(isDarkTheme)
          Modifier.padding(top = 12.dp).graphicsLayer {
            blendMode = if (isDark) BlendMode.Screen else BlendMode.Multiply
          }
        } else {
          Modifier.padding(top = 12.dp)
        }

      Column(modifier = Modifier.fillMaxWidth().padding(bottom = 36.dp)) {
        var isPlayingInline by remember(readerPost.id) { mutableStateOf(false) }
        val isCurrentPageProvider = LocalReaderIsCurrentPageProvider.current
        val isCurrentPage by
          remember(isCurrentPageProvider) { derivedStateOf { isCurrentPageProvider() } }

        LaunchedEffect(isCurrentPage, canPlayInline) {
          if (!isCurrentPage || !canPlayInline) {
            isPlayingInline = false
          }
        }

        DisableSelection {
          Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
          ) {
            if (isPlayingInline && canPlayInline && youTubeVideoId != null) {
              YouTubeInlinePlayerFrame(
                videoId = youTubeVideoId,
                startSeconds = youTubeStartSeconds,
                thumbnailUrl = thumbnailUrl,
                cornerRadius = VideoHeroCornerRadius,
                onPlaybackStart = { currentOnPauseAudio() },
                onOpenExternal = { externalUrl ->
                  isPlayingInline = false
                  postActions.onWatchVideo(externalUrl ?: contentType.videoUrl)
                },
                fallbackPlaceholderUrl = readerPost.imageUrl,
                modifier =
                  Modifier.widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .then(imageTransition.modifier)
                    .then(imageTransition.clipModifier),
              )
            } else {
              VideoHeroSurface(
                thumbnailUrl = thumbnailUrl,
                providerLabel = contentType.providerLabel,
                onClick = {
                  if (canPlayInline) {
                    currentOnPauseAudio()
                    isPlayingInline = true
                  } else {
                    postActions.onWatchVideo(contentType.videoUrl)
                  }
                },
                sharedModifier = imageTransition.modifier,
                clipModifier = imageTransition.clipModifier,
                overlayChromeModifier = heroOverlayChromeModifier,
                fallbackPlaceholderUrl = readerPost.imageUrl,
              )
            }
          }
        }

        Spacer(modifier = Modifier.requiredHeight(8.dp))

        Column(
          modifier =
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).then(bodyTransitionModifier)
        ) {
          ReaderFindHighlightText(
            modifier = headlineModifier,
            text = displayTitle,
            leafKey = READER_FIND_HEADER_TITLE_KEY,
            style = headlineStyle,
            colorProducer = secondaryColorProducer,
            maxLines = if (readerPost.title.isBlank()) 4 else Int.MAX_VALUE,
            overflow = TextOverflow.Ellipsis,
          )

          if (authors.isNotEmpty()) {
            Spacer(Modifier.requiredHeight(8.dp))
            ReaderAuthorsByline(authors = authors)
          }

          Spacer(Modifier.requiredHeight(12.dp))

          DisableSelection {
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
                  durationMetadata = PostDurationMetadata.None,
                ),
              actions =
                PostItemActions(
                  onBookmarkClick = postActions.onBookmarkClick,
                  onCommentsClick = postActions.onCommentsClick,
                  onToggleRead = { postActions.onMarkAsUnread() },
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

    if (contentParsingProgress == ReaderProcessingProgress.Loading) {
      item(key = "progress-indicator", contentType = "progress-indicator") {
        ReaderProgressIndicator(modifier = bodyTransitionModifier)
      }
    }

    if (markdownContentState is State.Success) {
      readerMarkdownItems(
        postId = readerPost.id,
        markdownContentState = markdownContentState,
        markdownComponents = markdownComponents,
        itemModifier = bodyTransitionModifier,
      )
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

    Box(modifier = Modifier.fillMaxSize().then(overlayChromeModifier)) {
      Box(modifier = Modifier.fillMaxSize().background(VideoHeroScrim))

      Box(
        modifier =
          Modifier.align(Alignment.Center)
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
}

private val VideoHeroCornerRadius = 28.dp
private val VideoHeroShape = SmoothRoundedCornerShape(VideoHeroCornerRadius)
private val VideoHeroScrim = Color.Black.copy(alpha = 0.18f)
private val VideoPlayButtonBackground = Color.Black.copy(alpha = 0.62f)
private val VideoPlayButtonBorder = Color.White.copy(alpha = 0.24f)
private val VideoProviderBadgeBackground = Color.Black.copy(alpha = 0.72f)
