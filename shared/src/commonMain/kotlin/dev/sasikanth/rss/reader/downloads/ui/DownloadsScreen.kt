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

package dev.sasikanth.rss.reader.downloads.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import androidx.window.core.layout.WindowSizeClass
import coil3.size.Size
import dev.sasikanth.rss.reader.app.PaneContentAvailability
import dev.sasikanth.rss.reader.components.AlertDialog
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.components.DesktopScrollbarContentEndPadding
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.IconButtonSize
import dev.sasikanth.rss.reader.components.NewArticlesScrollToTopButton
import dev.sasikanth.rss.reader.components.SimpleTopAppBar
import dev.sasikanth.rss.reader.components.SubHeader
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.image.AsyncImage
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.ActiveAudioDownloadItem
import dev.sasikanth.rss.reader.core.model.local.AudioDownloadStatus
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.downloads.DownloadsEvent
import dev.sasikanth.rss.reader.downloads.DownloadsState
import dev.sasikanth.rss.reader.downloads.DownloadsViewModel
import dev.sasikanth.rss.reader.home.ui.PostItemActions
import dev.sasikanth.rss.reader.home.ui.PostListExitController
import dev.sasikanth.rss.reader.home.ui.PostListItem
import dev.sasikanth.rss.reader.home.ui.PostListKey
import dev.sasikanth.rss.reader.home.ui.PostMetadataConfig
import dev.sasikanth.rss.reader.home.ui.ReaderExitDecision
import dev.sasikanth.rss.reader.home.ui.animatePostItem
import dev.sasikanth.rss.reader.home.ui.rememberPostListKeyboardSelection
import dev.sasikanth.rss.reader.home.ui.resolveReaderExitDecision
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.reader.resolvePostListImageUrl
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.DeleteOutline
import dev.sasikanth.rss.reader.resources.icons.DeleteSweep
import dev.sasikanth.rss.reader.resources.icons.Download
import dev.sasikanth.rss.reader.resources.icons.Menu
import dev.sasikanth.rss.reader.resources.icons.MenuOpen
import dev.sasikanth.rss.reader.resources.icons.Refresh
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.ui.lightEnterVertical
import dev.sasikanth.rss.reader.ui.postItemCollapse
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.LocalRootWindowSizeClass
import dev.sasikanth.rss.reader.utils.formatFileSize
import dev.sasikanth.rss.reader.utils.truncateForDisplay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.audioQueued
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.cancelDownload
import twine.shared.generated.resources.downloads
import twine.shared.generated.resources.downloadsClearAll
import twine.shared.generated.resources.downloadsClearAllMessage
import twine.shared.generated.resources.downloadsClearAllTitle
import twine.shared.generated.resources.downloadsEmptyPlaceholder
import twine.shared.generated.resources.downloadsEpisodeCount
import twine.shared.generated.resources.downloadsSectionActive
import twine.shared.generated.resources.downloadsSectionFailed
import twine.shared.generated.resources.moreMenuOptions
import twine.shared.generated.resources.remove
import twine.shared.generated.resources.removeDownload
import twine.shared.generated.resources.retryDownload
import twine.shared.generated.resources.settingsDownloadedAudioSummary

@Composable
internal fun DownloadsScreen(
  downloadsViewModel: DownloadsViewModel,
  goBack: () -> Unit,
  openPost: (postIndex: Int, post: ResolvedPost) -> Unit,
  modifier: Modifier = Modifier,
  useMenuIcon: Boolean = false,
  isDrawerOpen: Boolean = false,
  showNavigationIcon: Boolean = true,
  onDownloadsAvailabilityChange: (PaneContentAvailability) -> Unit = {},
  onAutoSelectFirstPost: (Int, ResolvedPost) -> Unit = { _, _ -> },
  onReaderExitDecision: (ReaderExitDecision) -> Unit = {},
  canAutoSelectFirstPost: Boolean = false,
  shortcutsEnabled: Boolean = true,
) {
  val state by downloadsViewModel.state.collectAsStateWithLifecycle()
  val activeReaderPostId by downloadsViewModel.activeReaderPostId.collectAsStateWithLifecycle()
  val downloadedPosts = state.downloadedPosts.collectAsLazyPagingItems()

  DownloadsContent(
    state = state,
    downloadedPosts = downloadedPosts,
    dispatch = downloadsViewModel::dispatch,
    goBack = goBack,
    openPost = openPost,
    modifier = modifier,
    activeReaderPostId = activeReaderPostId,
    useMenuIcon = useMenuIcon,
    isDrawerOpen = isDrawerOpen,
    showNavigationIcon = showNavigationIcon,
    onDownloadsAvailabilityChange = onDownloadsAvailabilityChange,
    onAutoSelectFirstPost = onAutoSelectFirstPost,
    onReaderExitDecision = onReaderExitDecision,
    canAutoSelectFirstPost = canAutoSelectFirstPost,
    shortcutsEnabled = shortcutsEnabled,
  )
}

@Composable
private fun DownloadsContent(
  state: DownloadsState,
  downloadedPosts: LazyPagingItems<ResolvedPost>,
  dispatch: (DownloadsEvent) -> Unit,
  goBack: () -> Unit,
  openPost: (postIndex: Int, post: ResolvedPost) -> Unit,
  modifier: Modifier = Modifier,
  activeReaderPostId: String? = null,
  useMenuIcon: Boolean = false,
  isDrawerOpen: Boolean = false,
  showNavigationIcon: Boolean = true,
  onDownloadsAvailabilityChange: (PaneContentAvailability) -> Unit = {},
  onAutoSelectFirstPost: (Int, ResolvedPost) -> Unit = { _, _ -> },
  onReaderExitDecision: (ReaderExitDecision) -> Unit = {},
  canAutoSelectFirstPost: Boolean = false,
  shortcutsEnabled: Boolean = true,
) {
  val listState = rememberLazyListState()
  val coroutineScope = rememberCoroutineScope()
  val exitController = remember { PostListExitController() }
  val bulkClearAlpha = remember { Animatable(1f) }
  val currentDispatch by rememberUpdatedState(dispatch)
  val currentActiveReaderPostId by rememberUpdatedState(activeReaderPostId)
  val currentExitingPostIds by rememberUpdatedState(state.exitingPostIds)
  val currentOnReaderExitDecision by rememberUpdatedState(onReaderExitDecision)
  val handledReaderExitIds = remember { mutableSetOf<String>() }
  val hasCompleted by remember(downloadedPosts) { derivedStateOf { downloadedPosts.itemCount > 0 } }
  val hasActiveExits = exitController.hasActiveExits || state.exitingPostIds.isNotEmpty()
  val inProgressDownloads =
    remember(state.activeDownloads) {
      state.activeDownloads.filter {
        it.download.status == AudioDownloadStatus.QUEUED ||
          it.download.status == AudioDownloadStatus.DOWNLOADING
      }
    }
  val failedDownloads =
    remember(state.activeDownloads) {
      state.activeDownloads.filter { it.download.status == AudioDownloadStatus.FAILED }
    }
  val hasAnyItems = inProgressDownloads.isNotEmpty() || failedDownloads.isNotEmpty() || hasCompleted
  val showEmptyState =
    !hasAnyItems && !hasActiveExits && downloadedPosts.loadState.refresh is LoadState.NotLoading

  LaunchedEffect(state.exitingPostIds) {
    val exitingIds = state.exitingPostIds
    handledReaderExitIds.retainAll(exitingIds)
    if (exitingIds.isEmpty()) return@LaunchedEffect
    val readerPostId = currentActiveReaderPostId
    if (
      readerPostId != null && readerPostId in exitingIds && handledReaderExitIds.add(readerPostId)
    ) {
      val snapshot = downloadedPosts.itemSnapshotList
      currentOnReaderExitDecision(
        resolveReaderExitDecision(
          placeholdersBefore = snapshot.placeholdersBefore,
          items = snapshot.items,
          activeReaderPostId = readerPostId,
          newlyExitingPostIds = exitingIds,
        )
      )
    }
    val visibleIds =
      listState.layoutInfo.visibleItemsInfo
        .mapNotNull { info -> decodeDownloadsItemPostId(info.key as? String) }
        .toSet()
    exitingIds
      .filter { it !in visibleIds }
      .forEach { currentDispatch(DownloadsEvent.CommitPendingRemoval(it)) }
    exitingIds
      .filter { it in visibleIds && !exitController.isExiting(it) }
      .forEach { postId ->
        exitController.startSingleExit(
          scope = coroutineScope,
          postId = postId,
          playReadBeat = false,
        ) { finishedId ->
          currentDispatch(DownloadsEvent.CommitPendingRemoval(finishedId))
        }
      }
  }
  val showScrollToTop by
    remember(downloadedPosts, listState) {
      derivedStateOf { hasCompleted && listState.firstVisibleItemIndex > 0 }
    }
  val layoutDirection = LocalLayoutDirection.current
  val linkHandler = LocalLinkHandler.current
  val onOpenComments: (String) -> Unit =
    remember(coroutineScope, linkHandler) {
      { link -> coroutineScope.launch { linkHandler.openLink(link) } }
    }
  val colorScheme = AppTheme.colorScheme
  val blockImages = LocalBlockImage.current
  val isExpandedWidth =
    LocalRootWindowSizeClass.current.isWidthAtLeastBreakpoint(
      WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND
    )
  val currentOnAvailabilityChanged by rememberUpdatedState(onDownloadsAvailabilityChange)
  val currentOnAutoSelectFirstPost by rememberUpdatedState(onAutoSelectFirstPost)
  var showClearAllDialog by remember { mutableStateOf(false) }

  val availability =
    when {
      downloadedPosts.itemCount > 0 -> PaneContentAvailability.HasPosts
      downloadedPosts.loadState.refresh is LoadState.NotLoading -> PaneContentAvailability.Empty
      else -> PaneContentAvailability.Loading
    }
  LaunchedEffect(availability) { currentOnAvailabilityChanged(availability) }

  val completedHeaderOffset =
    (if (inProgressDownloads.isNotEmpty()) 1 + inProgressDownloads.size else 0) +
      (if (failedDownloads.isNotEmpty()) 1 + failedDownloads.size else 0) +
      (if (hasCompleted && state.summary.completedCount > 0) 1 else 0)

  val selectedPostIndex =
    rememberPostListKeyboardSelection(
      postsProvider = { downloadedPosts },
      listState = listState,
      enabled = shortcutsEnabled && hasCompleted,
      headerOffset = completedHeaderOffset,
      onOpenPost = openPost,
      onToggleBookmark = { post -> dispatch(DownloadsEvent.OnPostBookmarkClick(post)) },
      onToggleRead = { post -> dispatch(DownloadsEvent.UpdatePostReadStatus(post.id, !post.read)) },
      onOpenInBrowser = { post -> coroutineScope.launch { linkHandler.openLink(post.link) } },
    )

  LaunchedEffect(canAutoSelectFirstPost, downloadedPosts) {
    if (!canAutoSelectFirstPost) return@LaunchedEffect
    val firstPost =
      snapshotFlow {
          if (downloadedPosts.itemCount > 0) {
            val snapshot = downloadedPosts.itemSnapshotList
            val loadedIdx = snapshot.items.indexOfFirst { it.id !in currentExitingPostIds }
            if (loadedIdx >= 0) {
              (snapshot.placeholdersBefore + loadedIdx) to snapshot.items[loadedIdx]
            } else {
              null
            }
          } else {
            null
          }
        }
        .filterNotNull()
        .first()
    currentOnAutoSelectFirstPost(firstPost.first, firstPost.second)
  }

  if (showClearAllDialog) {
    AlertDialog(
      title = stringResource(Res.string.downloadsClearAllTitle),
      text = stringResource(Res.string.downloadsClearAllMessage),
      confirmText = stringResource(Res.string.remove),
      dismissText = stringResource(Res.string.buttonCancel),
      onConfirm = {
        showClearAllDialog = false
        currentOnReaderExitDecision(ReaderExitDecision.CloseReader)
        coroutineScope.launch {
          bulkClearAlpha.animateTo(0f, animationSpec = FloatingExitEffectSpec)
          dispatch(DownloadsEvent.ClearAllDownloads)
          withFrameNanos {}
          bulkClearAlpha.snapTo(1f)
        }
      },
      onDismiss = { showClearAllDialog = false },
    )
  }

  Scaffold(
    modifier = modifier,
    topBar = {
      SimpleTopAppBar(
        title = stringResource(Res.string.downloads),
        onBackClick = goBack,
        navigationIcon =
          when {
            !useMenuIcon -> TwineIcons.ArrowBack
            isDrawerOpen -> TwineIcons.MenuOpen
            else -> TwineIcons.Menu
          },
        navigationIconLabel =
          stringResource(if (useMenuIcon) Res.string.moreMenuOptions else Res.string.buttonGoBack),
        showNavigationIcon = showNavigationIcon,
        actions = {
          if (state.summary.hasAnyDownloads) {
            CircularIconButton(
              modifier = Modifier.padding(end = 12.dp),
              icon = TwineIcons.DeleteSweep,
              label = stringResource(Res.string.downloadsClearAll),
              onClick = { showClearAllDialog = true },
            )
          }
        },
      )
    },
    content = { padding ->
      Box(modifier = Modifier.fillMaxSize()) {
        if (hasAnyItems || hasActiveExits) {
          val scrollbarHoverState = rememberScrollbarHoverState()
          Box(
            modifier =
              Modifier.fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .trackScrollbarHover(scrollbarHoverState)
          ) {
            LazyColumn(
              modifier =
                Modifier.fillMaxSize()
                  .graphicsLayer { alpha = bulkClearAlpha.value }
                  .edgeToEdgeBottomFade(scrollableState = listState),
              contentPadding =
                PaddingValues(
                  end = DesktopScrollbarContentEndPadding,
                  bottom = padding.calculateBottomPadding() + 80.dp,
                ),
              state = listState,
            ) {
              if (inProgressDownloads.isNotEmpty()) {
                item(key = "active-downloads-header", contentType = "SubHeader") {
                  SubHeader(
                    text = stringResource(Res.string.downloadsSectionActive),
                    modifier = animatePostItem(),
                  )
                }

                items(
                  items = inProgressDownloads,
                  key = { item -> "active:${item.download.postId}" },
                  contentType = { "ActiveAudioDownloadRow" },
                ) { item ->
                  val postId = item.download.postId
                  val isExiting = exitController.isExiting(postId)
                  ActiveAudioDownloadRow(
                    modifier =
                      Modifier.then(if (!isExiting) animatePostItem() else Modifier)
                        .postItemCollapse { exitController.progressOf(postId) },
                    item = item,
                    blockImages = blockImages,
                    onCancel = { dispatch(DownloadsEvent.CancelDownload(postId)) },
                    onRetry = { dispatch(DownloadsEvent.RetryDownload(item.post)) },
                    onRemove = { dispatch(DownloadsEvent.RemoveDownload(postId)) },
                  )
                }
              }

              if (failedDownloads.isNotEmpty()) {
                item(key = "failed-downloads-header", contentType = "SubHeader") {
                  SubHeader(
                    text = stringResource(Res.string.downloadsSectionFailed),
                    modifier = animatePostItem(),
                  )
                }

                items(
                  items = failedDownloads,
                  key = { item -> "failed:${item.download.postId}" },
                  contentType = { "ActiveAudioDownloadRow" },
                ) { item ->
                  val postId = item.download.postId
                  val isExiting = exitController.isExiting(postId)
                  ActiveAudioDownloadRow(
                    modifier =
                      Modifier.then(if (!isExiting) animatePostItem() else Modifier)
                        .postItemCollapse { exitController.progressOf(postId) },
                    item = item,
                    blockImages = blockImages,
                    onCancel = { dispatch(DownloadsEvent.CancelDownload(postId)) },
                    onRetry = { dispatch(DownloadsEvent.RetryDownload(item.post)) },
                    onRemove = { dispatch(DownloadsEvent.RemoveDownload(postId)) },
                  )
                }
              }

              if (hasCompleted && state.summary.completedCount > 0) {
                item(key = "downloaded-summary-header", contentType = "SubHeader") {
                  val countLabel =
                    pluralStringResource(
                      Res.plurals.downloadsEpisodeCount,
                      state.summary.completedCount,
                      state.summary.completedCount,
                    )
                  val sizeLabel = formatFileSize(state.summary.totalBytes)
                  SubHeader(
                    text =
                      stringResource(
                        Res.string.settingsDownloadedAudioSummary,
                        countLabel,
                        sizeLabel,
                      ),
                    modifier = animatePostItem(),
                  )
                }
              }

              val itemCount = downloadedPosts.itemCount
              items(
                count = itemCount,
                key = downloadedPosts.itemKey { PostListKey.encode(it) },
                contentType = { "PostListItem" },
              ) { index ->
                val post = downloadedPosts[index]
                if (post != null) {
                  val isExiting = exitController.isExiting(post.id)
                  val sizeLabel =
                    state.downloadsByPostId[post.id]
                      ?.totalBytes
                      ?.takeIf { it > 0L }
                      ?.let { formatFileSize(it) }
                  val postActions =
                    remember(post, index, openPost, dispatch, onOpenComments) {
                      PostItemActions(
                        onClick = { openPost(index, post) },
                        onBookmarkClick = { dispatch(DownloadsEvent.OnPostBookmarkClick(post)) },
                        onCommentsClick = { post.commentsLink?.let(onOpenComments) },
                        onToggleRead = { updatedReadStatus ->
                          dispatch(DownloadsEvent.UpdatePostReadStatus(post.id, updatedReadStatus))
                        },
                      )
                    }
                  val onRemoveDownloadOverride =
                    remember(post.id, dispatch) {
                      { dispatch(DownloadsEvent.RemoveDownload(post.id)) }
                    }
                  PostListItem(
                    modifier =
                      Modifier.then(if (!isExiting) animatePostItem() else Modifier)
                        .postItemCollapse { exitController.progressOf(post.id) },
                    item = post,
                    actions = postActions,
                    reduceReadItemAlpha = true,
                    highlighted =
                      (isExpandedWidth && post.id == activeReaderPostId) ||
                        index == selectedPostIndex,
                    postMetadataConfig = DownloadsPostMetadataConfig,
                    blockImages = blockImages,
                    sharedElementScope = PostSharedElementScope.Downloads,
                    audioFileSizeLabel = sizeLabel,
                    showAudioDownloadIndicator = false,
                    onAudioDownloadActionOverride = onRemoveDownloadOverride,
                  )
                } else {
                  Spacer(Modifier.requiredHeight(144.dp))
                }
              }
            }

            NewArticlesScrollToTopButton(
              unreadSinceLastSync = null,
              canShowScrollToTop = showScrollToTop,
              modifier =
                Modifier.padding(
                  end = padding.calculateEndPadding(layoutDirection) + 16.dp,
                  bottom = padding.calculateBottomPadding() + 16.dp,
                ),
              onLoadNewArticlesClick = {},
            ) {
              listState.animateScrollToItem(0)
            }

            VerticalScrollbar(
              listState = listState,
              hoverState = scrollbarHoverState,
              modifier =
                Modifier.align(Alignment.CenterEnd)
                  .fillMaxHeight()
                  .padding(top = 4.dp, bottom = padding.calculateBottomPadding() + 8.dp, end = 3.dp),
            )
          }
        }

        AnimatedVisibility(
          visible = showEmptyState,
          enter = lightEnterVertical(),
          exit = fadeOut(animationSpec = FloatingExitEffectSpec),
          modifier = Modifier.fillMaxSize().padding(padding),
        ) {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Icon(
                imageVector = TwineIcons.Download,
                contentDescription = null,
                modifier = Modifier.size(80.dp),
                tint = colorScheme.onSurface,
              )

              Spacer(Modifier.requiredHeight(16.dp))

              Text(
                text = stringResource(Res.string.downloadsEmptyPlaceholder),
                style = MaterialTheme.typography.labelLarge,
                color = colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    },
    containerColor = Color.Transparent,
    contentColor = Color.Unspecified,
  )
}

@Composable
private fun ActiveAudioDownloadRow(
  item: ActiveAudioDownloadItem,
  blockImages: Boolean,
  onCancel: () -> Unit,
  onRetry: () -> Unit,
  onRemove: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val download = item.download
  val post = item.post
  val thumbnailUrl =
    remember(post.imageUrl, post.audioUrl, post.feedCoverArtUrl) { post.resolvePostListImageUrl() }
  val displayTitle =
    remember(post.title, post.description) {
      post.title.ifBlank { post.description }.truncateForDisplay()
    }

  Row(
    modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (thumbnailUrl != null && !blockImages) {
      AsyncImage(
        url = thumbnailUrl,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        size = ActiveDownloadArtworkSize,
        modifier = Modifier.requiredSize(48.dp).clip(ActiveDownloadArtworkShape),
      )
      Spacer(Modifier.requiredWidth(12.dp))
    }

    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        text = displayTitle,
        style = MaterialTheme.typography.titleSmall,
        color = colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )

      val statusLabel =
        when (download.status) {
          AudioDownloadStatus.QUEUED -> stringResource(Res.string.audioQueued)
          AudioDownloadStatus.DOWNLOADING ->
            if (download.totalBytes > 0L) {
              "${formatFileSize(download.downloadedBytes)} / ${formatFileSize(download.totalBytes)}"
            } else if (download.downloadedBytes > 0L) {
              formatFileSize(download.downloadedBytes)
            } else {
              stringResource(Res.string.audioQueued)
            }
          AudioDownloadStatus.FAILED,
          AudioDownloadStatus.COMPLETED -> null
        }

      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          modifier = Modifier.weight(1f, fill = false),
          text = post.feedName,
          style = MaterialTheme.typography.labelMedium,
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        if (statusLabel != null) {
          Text(
            modifier = Modifier.padding(horizontal = 6.dp),
            text = Constants.BULLET_POINT,
            style = MaterialTheme.typography.labelMedium,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
          )

          Text(
            text = statusLabel,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
          )
        }
      }

      if (
        download.status == AudioDownloadStatus.QUEUED ||
          download.status == AudioDownloadStatus.DOWNLOADING
      ) {
        val progress = download.progress
        if (progress != null && download.status == AudioDownloadStatus.DOWNLOADING) {
          LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(3.dp),
            color = colorScheme.primary,
            trackColor = colorScheme.surfaceContainerHighest,
            drawStopIndicator = {},
          )
        } else {
          LinearProgressIndicator(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(3.dp),
            color = colorScheme.primary,
            trackColor = colorScheme.surfaceContainerHighest,
          )
        }
      }
    }

    Spacer(Modifier.requiredWidth(8.dp))

    when (download.status) {
      AudioDownloadStatus.QUEUED,
      AudioDownloadStatus.DOWNLOADING -> {
        IconButton(
          icon = TwineIcons.Close,
          contentDescription = stringResource(Res.string.cancelDownload),
          size = IconButtonSize.Small,
          onClick = onCancel,
        )
      }
      AudioDownloadStatus.FAILED -> {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            icon = TwineIcons.Refresh,
            contentDescription = stringResource(Res.string.retryDownload),
            size = IconButtonSize.Small,
            onClick = onRetry,
          )
          IconButton(
            icon = TwineIcons.DeleteOutline,
            contentDescription = stringResource(Res.string.removeDownload),
            size = IconButtonSize.Small,
            onClick = onRemove,
          )
        }
      }
      AudioDownloadStatus.COMPLETED -> Unit
    }
  }
}

private fun decodeDownloadsItemPostId(key: String?): String? =
  when {
    key.isNullOrBlank() -> null
    key.startsWith("active:") -> key.removePrefix("active:")
    key.startsWith("failed:") -> key.removePrefix("failed:")
    else -> PostListKey.decodePostId(key)
  }

private val DownloadsPostMetadataConfig =
  PostMetadataConfig.DEFAULT.copy(showUnreadIndicator = true, enablePostSource = false)
private val ActiveDownloadArtworkShape = SmoothRoundedCornerShape(12.dp)
private val ActiveDownloadArtworkSize = Size(192, 192)

@Preview(locale = "en")
@Composable
private fun DownloadsEmptyPreview() {
  AppTheme {
    DownloadsContent(
      state = DownloadsState.DEFAULT,
      downloadedPosts = DownloadsState.DEFAULT.downloadedPosts.collectAsLazyPagingItems(),
      dispatch = {},
      goBack = {},
      openPost = { _, _ -> },
    )
  }
}
