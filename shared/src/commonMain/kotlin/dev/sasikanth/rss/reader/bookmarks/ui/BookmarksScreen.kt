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
package dev.sasikanth.rss.reader.bookmarks.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.app.PaneContentAvailability
import dev.sasikanth.rss.reader.bookmarks.BookmarksEvent
import dev.sasikanth.rss.reader.bookmarks.BookmarksState
import dev.sasikanth.rss.reader.bookmarks.BookmarksViewModel
import dev.sasikanth.rss.reader.components.DesktopScrollbarContentEndPadding
import dev.sasikanth.rss.reader.components.NewArticlesScrollToTopButton
import dev.sasikanth.rss.reader.components.SimpleTopAppBar
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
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
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.BookmarkStacks
import dev.sasikanth.rss.reader.resources.icons.Menu
import dev.sasikanth.rss.reader.resources.icons.MenuOpen
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.ui.lightEnterVertical
import dev.sasikanth.rss.reader.ui.postItemCollapse
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.LocalRootWindowSizeClass
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.bookmarks
import twine.shared.generated.resources.bookmarksPlaceholder
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.moreMenuOptions

@Composable
internal fun BookmarksScreen(
  bookmarksViewModel: BookmarksViewModel,
  goBack: () -> Unit,
  openPost: (postIndex: Int, post: ResolvedPost) -> Unit,
  modifier: Modifier = Modifier,
  useMenuIcon: Boolean = false,
  isDrawerOpen: Boolean = false,
  onBookmarksAvailabilityChange: (PaneContentAvailability) -> Unit = {},
  onAutoSelectFirstPost: (Int, ResolvedPost) -> Unit = { _, _ -> },
  onReaderExitDecision: (ReaderExitDecision) -> Unit = {},
  canAutoSelectFirstPost: Boolean = false,
  shortcutsEnabled: Boolean = true,
) {
  val state by bookmarksViewModel.state.collectAsStateWithLifecycle()
  val activeReaderPostId by bookmarksViewModel.activeReaderPostId.collectAsStateWithLifecycle()
  val bookmarks = state.bookmarks.collectAsLazyPagingItems()

  BookmarksContent(
    bookmarks = bookmarks,
    dispatch = bookmarksViewModel::dispatch,
    goBack = goBack,
    openPost = openPost,
    modifier = modifier,
    activeReaderPostId = activeReaderPostId,
    exitingPostIds = state.exitingPostIds,
    useMenuIcon = useMenuIcon,
    isDrawerOpen = isDrawerOpen,
    onBookmarksAvailabilityChange = onBookmarksAvailabilityChange,
    onAutoSelectFirstPost = onAutoSelectFirstPost,
    onReaderExitDecision = onReaderExitDecision,
    canAutoSelectFirstPost = canAutoSelectFirstPost,
    shortcutsEnabled = shortcutsEnabled,
  )
}

@Composable
private fun BookmarksContent(
  bookmarks: LazyPagingItems<ResolvedPost>,
  dispatch: (BookmarksEvent) -> Unit,
  goBack: () -> Unit,
  openPost: (postIndex: Int, post: ResolvedPost) -> Unit,
  modifier: Modifier = Modifier,
  activeReaderPostId: String? = null,
  exitingPostIds: ImmutableSet<String> = persistentSetOf(),
  useMenuIcon: Boolean = false,
  isDrawerOpen: Boolean = false,
  onBookmarksAvailabilityChange: (PaneContentAvailability) -> Unit = {},
  onAutoSelectFirstPost: (Int, ResolvedPost) -> Unit = { _, _ -> },
  onReaderExitDecision: (ReaderExitDecision) -> Unit = {},
  canAutoSelectFirstPost: Boolean = false,
  shortcutsEnabled: Boolean = true,
) {
  val listState = rememberLazyListState()
  val coroutineScope = rememberCoroutineScope()
  val exitController = remember { PostListExitController() }
  val currentDispatch by rememberUpdatedState(dispatch)
  val currentActiveReaderPostId by rememberUpdatedState(activeReaderPostId)
  val currentExitingPostIds by rememberUpdatedState(exitingPostIds)
  val currentOnReaderExitDecision by rememberUpdatedState(onReaderExitDecision)
  val handledReaderExitIds = remember { mutableSetOf<String>() }
  val hasBookmarks by remember(bookmarks) { derivedStateOf { bookmarks.itemCount > 0 } }
  val hasActiveExits = exitController.hasActiveExits || exitingPostIds.isNotEmpty()
  val showEmptyState =
    !hasBookmarks && !hasActiveExits && bookmarks.loadState.refresh is LoadState.NotLoading

  LaunchedEffect(exitingPostIds) {
    handledReaderExitIds.retainAll(exitingPostIds)
    if (exitingPostIds.isEmpty()) return@LaunchedEffect
    val readerPostId = currentActiveReaderPostId
    if (
      readerPostId != null &&
        readerPostId in exitingPostIds &&
        handledReaderExitIds.add(readerPostId)
    ) {
      val snapshot = bookmarks.itemSnapshotList
      currentOnReaderExitDecision(
        resolveReaderExitDecision(
          placeholdersBefore = snapshot.placeholdersBefore,
          items = snapshot.items,
          activeReaderPostId = readerPostId,
          newlyExitingPostIds = exitingPostIds,
        )
      )
    }
    val visibleIds =
      listState.layoutInfo.visibleItemsInfo
        .mapNotNull { info -> (info.key as? String)?.let(PostListKey::decodePostId) }
        .toSet()
    exitingPostIds
      .filter { it !in visibleIds }
      .forEach { currentDispatch(BookmarksEvent.FinishPostExit(it)) }
    exitingPostIds
      .filter { it in visibleIds && !exitController.isExiting(it) }
      .forEach { postId ->
        exitController.startSingleExit(
          scope = coroutineScope,
          postId = postId,
          playReadBeat = true,
        ) { finishedId ->
          currentDispatch(BookmarksEvent.FinishPostExit(finishedId))
        }
      }
  }
  val showScrollToTop by
    remember(bookmarks, listState) {
      derivedStateOf { hasBookmarks && listState.firstVisibleItemIndex > 0 }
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
  val currentOnBookmarksAvailabilityChanged by rememberUpdatedState(onBookmarksAvailabilityChange)
  val currentOnAutoSelectFirstPost by rememberUpdatedState(onAutoSelectFirstPost)

  val availability =
    when {
      bookmarks.itemCount > 0 -> PaneContentAvailability.HasPosts
      bookmarks.loadState.refresh is LoadState.NotLoading -> PaneContentAvailability.Empty
      else -> PaneContentAvailability.Loading
    }
  LaunchedEffect(availability) { currentOnBookmarksAvailabilityChanged(availability) }

  val selectedPostIndex =
    rememberPostListKeyboardSelection(
      postsProvider = { bookmarks },
      listState = listState,
      enabled = shortcutsEnabled && hasBookmarks,
      headerOffset = 0,
      onOpenPost = openPost,
      onToggleBookmark = { post -> dispatch(BookmarksEvent.OnPostBookmarkClick(post)) },
      onToggleRead = null,
      onOpenInBrowser = { post -> coroutineScope.launch { linkHandler.openLink(post.link) } },
    )

  LaunchedEffect(canAutoSelectFirstPost, bookmarks) {
    if (!canAutoSelectFirstPost) return@LaunchedEffect
    val firstPost =
      snapshotFlow {
          if (bookmarks.itemCount > 0) {
            val snapshot = bookmarks.itemSnapshotList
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

  Scaffold(
    modifier = modifier,
    topBar = {
      SimpleTopAppBar(
        title = stringResource(Res.string.bookmarks),
        onBackClick = goBack,
        navigationIcon =
          when {
            !useMenuIcon -> TwineIcons.ArrowBack
            isDrawerOpen -> TwineIcons.MenuOpen
            else -> TwineIcons.Menu
          },
        navigationIconLabel =
          stringResource(if (useMenuIcon) Res.string.moreMenuOptions else Res.string.buttonGoBack),
      )
    },
    content = { padding ->
      Box(modifier = Modifier.fillMaxSize()) {
        if (hasBookmarks || hasActiveExits) {
          val scrollbarHoverState = rememberScrollbarHoverState()
          Box(
            modifier =
              Modifier.fillMaxSize()
                .padding(top = padding.calculateTopPadding())
                .trackScrollbarHover(scrollbarHoverState)
          ) {
            LazyColumn(
              modifier = Modifier.fillMaxSize().edgeToEdgeBottomFade(scrollableState = listState),
              contentPadding =
                PaddingValues(
                  end = DesktopScrollbarContentEndPadding,
                  bottom = padding.calculateBottomPadding() + 80.dp,
                ),
              state = listState,
            ) {
              val itemCount = bookmarks.itemCount
              items(
                count = itemCount,
                key = bookmarks.itemKey { PostListKey.encode(it) },
                contentType = { "PostListItem" },
              ) { index ->
                val post = bookmarks[index]
                if (post != null) {
                  val isExiting = exitController.isExiting(post.id)
                  val postActions =
                    remember(post, index, openPost, dispatch, onOpenComments) {
                      PostItemActions(
                        onClick = { openPost(index, post) },
                        onBookmarkClick = { dispatch(BookmarksEvent.OnPostBookmarkClick(post)) },
                        onCommentsClick = { post.commentsLink?.let(onOpenComments) },
                        onToggleRead = { updatedReadStatus ->
                          dispatch(BookmarksEvent.UpdatePostReadStatus(post.id, updatedReadStatus))
                        },
                      )
                    }
                  PostListItem(
                    modifier =
                      Modifier.then(if (!isExiting) animatePostItem() else Modifier)
                        .postItemCollapse { exitController.progressOf(post.id) },
                    item = post,
                    actions = postActions,
                    highlighted =
                      (isExpandedWidth && post.id == activeReaderPostId) ||
                        index == selectedPostIndex,
                    postMetadataConfig = BookmarksPostMetadataConfig,
                    blockImages = blockImages,
                    sharedElementScope = PostSharedElementScope.Bookmarks,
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
          modifier =
            Modifier.fillMaxSize()
              .padding(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding(),
              ),
        ) {
          Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Icon(
                imageVector = TwineIcons.BookmarkStacks,
                contentDescription = null,
                modifier = Modifier.size(80.dp),
                tint = colorScheme.onSurface,
              )

              Spacer(Modifier.requiredHeight(16.dp))

              Text(
                text = stringResource(Res.string.bookmarksPlaceholder),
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

private val BookmarksPostMetadataConfig =
  PostMetadataConfig.DEFAULT.copy(
    showUnreadIndicator = false,
    showToggleReadUnreadOption = false,
    enablePostSource = false,
  )

@Preview(locale = "en")
@Composable
private fun BookmarksPreview() {
  AppTheme {
    BookmarksContent(
      bookmarks = BookmarksState.DEFAULT.bookmarks.collectAsLazyPagingItems(),
      dispatch = {},
      goBack = {},
      openPost = { _, _ -> },
    )
  }
}
