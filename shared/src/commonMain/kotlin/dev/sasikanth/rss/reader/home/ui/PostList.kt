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

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import androidx.paging.compose.LazyPagingItems
import dev.sasikanth.rss.reader.app.LocalIsFloatingPane
import dev.sasikanth.rss.reader.components.DesktopScrollbarContentEndPadding
import dev.sasikanth.rss.reader.core.model.local.FeaturedPostItem
import dev.sasikanth.rss.reader.core.model.local.PostsSortOrder
import dev.sasikanth.rss.reader.core.model.local.PostsType
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.data.repository.HomeViewMode
import dev.sasikanth.rss.reader.data.repository.MarkAsReadOn
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.postItemCollapse
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.PINNED_SOURCES_BOTTOM_BAR_HEIGHT
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(FlowPreview::class)
@Composable
internal fun PostsList(
  paddingValues: PaddingValues,
  featuredPosts: ImmutableList<FeaturedPostItem>,
  listState: LazyListState,
  featuredPostsPagerState: PagerState,
  homeViewMode: HomeViewMode,
  postsType: PostsType,
  postsSortOrder: PostsSortOrder,
  activeSourceId: String?,
  markAsReadOn: MarkAsReadOn,
  posts: () -> LazyPagingItems<ResolvedPost>,
  markFeaturedPostAsReadOnScroll: (String) -> Unit,
  onVisiblePostsChange:
    (
      visiblePosts: Map<String, Int>, firstVisibleItemIndex: Int, isProgrammaticScroll: Boolean,
    ) -> Unit,
  onPostClick: (post: ResolvedPost, postIndex: Int) -> Unit,
  onFeaturedPostClick: (post: ResolvedPost) -> Unit,
  onPostBookmarkClick: (ResolvedPost) -> Unit,
  onPostCommentsClick: (String) -> Unit,
  onPostSourceClick: (String) -> Unit,
  updateReadStatus: (String, Boolean) -> Unit,
  onMarkAboveAsRead:
    (
      post: ResolvedPost, visiblePostIdsAbove: List<String>, hasOffscreenPostsAbove: Boolean,
    ) -> Unit,
  onMarkBelowAsRead: (post: ResolvedPost, visiblePostIdsBelow: List<String>) -> Unit,
  exitController: PostListExitController,
  modifier: Modifier = Modifier,
  activeReaderPostId: String? = null,
  selectedPostIndex: Int = -1,
  featuredPhaseOffset: Int = 0,
  isProgrammaticScroll: () -> Boolean = { false },
  listAlphaProvider: () -> Float = { 1f },
  onScrollStateChange: (Boolean) -> Unit = {},
) {
  val itemAnimationsEnabled =
    rememberItemAnimationsEnabled(homeViewMode, postsType, postsSortOrder, activeSourceId)
  val structuralAlpha =
    rememberStructuralCrossfadeAlpha(homeViewMode, postsType, postsSortOrder, activeSourceId)

  val listItemPadding = postListPadding
  val compactItemPadding = compactPostListPadding
  val blockImages = LocalBlockImage.current
  val actionLabels = rememberPostActionLabels()
  val layoutDirection = LocalLayoutDirection.current
  val isFloatingPane = LocalIsFloatingPane.current
  val startInset: Dp
  val endInset: Dp
  if (isFloatingPane) {
    startInset = 0.dp
    endInset = 0.dp
  } else {
    val systemBars = WindowInsets.systemBars
    val horizontalSystemBarsPadding =
      remember(systemBars) { systemBars.only(WindowInsetsSides.Horizontal) }.asPaddingValues()
    startInset = horizontalSystemBarsPadding.calculateStartPadding(layoutDirection)
    endInset = horizontalSystemBarsPadding.calculateEndPadding(layoutDirection)
  }
  val effectiveListItemPadding =
    remember(listItemPadding, startInset, endInset, layoutDirection) {
      PaddingValues(
        start = listItemPadding.calculateStartPadding(layoutDirection) + startInset,
        top = listItemPadding.calculateTopPadding(),
        end = listItemPadding.calculateEndPadding(layoutDirection) + endInset,
        bottom = listItemPadding.calculateBottomPadding(),
      )
    }

  val hasNonFeaturedPosts by remember(posts) { computedStateOf { posts().itemCount > 0 } }

  val currentFeaturedPosts by rememberUpdatedState(featuredPosts)
  val currentFeaturedPhaseOffset by rememberUpdatedState(featuredPhaseOffset)
  val currentIsProgrammaticScroll by rememberUpdatedState(isProgrammaticScroll)
  val currentOnScrollStateChanged by rememberUpdatedState(onScrollStateChange)
  val currentOnVisiblePostsChanged by rememberUpdatedState(onVisiblePostsChange)

  val activePagingItems = posts()
  LaunchedEffect(activePagingItems.itemSnapshotList, featuredPosts) {
    val presentIds = buildSet {
      featuredPosts.fastForEach { add(it.resolvedPost.id) }
      activePagingItems.itemSnapshotList.items.fastForEach { add(it.id) }
    }
    exitController.pruneMissing(presentIds)
  }

  LaunchedEffect(listState, featuredPostsPagerState, markAsReadOn) {
    if (markAsReadOn != MarkAsReadOn.Scroll) {
      currentOnScrollStateChanged(false)
      return@LaunchedEffect
    }

    try {
      launch {
        snapshotFlow { listState.isScrollInProgress }
          .distinctUntilChanged()
          .collect { currentOnScrollStateChanged(it) }
      }

      snapshotFlow {
          val visibleItemsInfo = listState.layoutInfo.visibleItemsInfo
          val firstItem = visibleItemsInfo.firstOrNull()
          val lastItem = visibleItemsInfo.lastOrNull()
          val activeFeaturedPostId =
            currentFeaturedPosts
              .getOrNull(
                featuredActualIndex(
                  virtualPage = featuredPostsPagerState.currentPage,
                  actualCount = currentFeaturedPosts.size,
                  phaseOffset = currentFeaturedPhaseOffset,
                )
              )
              ?.resolvedPost
              ?.id
          var hash = WINDOW_HASH_OFFSET
          hash = (hash xor (firstItem?.index ?: -1).toLong()) * WINDOW_HASH_PRIME
          hash = (hash xor (lastItem?.index ?: -1).toLong()) * WINDOW_HASH_PRIME
          hash = (hash xor listState.firstVisibleItemIndex.toLong()) * WINDOW_HASH_PRIME
          hash = (hash xor (firstItem?.key?.hashCode() ?: 0).toLong()) * WINDOW_HASH_PRIME
          hash = (hash xor (lastItem?.key?.hashCode() ?: 0).toLong()) * WINDOW_HASH_PRIME
          hash = (hash xor (activeFeaturedPostId?.hashCode() ?: 0).toLong()) * WINDOW_HASH_PRIME
          hash
        }
        .distinctUntilChanged()
        .collect {
          val firstVisibleItemIndex = listState.firstVisibleItemIndex
          val visibleItems =
            extractVisiblePosts(
              listState = listState,
              featuredPosts = currentFeaturedPosts,
              featuredPostsPagerState = featuredPostsPagerState,
              featuredPhaseOffset = currentFeaturedPhaseOffset,
            )
          currentOnVisiblePostsChanged(
            visibleItems,
            firstVisibleItemIndex,
            currentIsProgrammaticScroll(),
          )
        }
    } finally {
      currentOnScrollStateChanged(false)
    }
  }

  LazyColumn(
    modifier = modifier.graphicsLayer { alpha = structuralAlpha() * listAlphaProvider() },
    state = listState,
    contentPadding =
      PaddingValues(
        top = 0.dp,
        end = DesktopScrollbarContentEndPadding,
        bottom = PINNED_SOURCES_BOTTOM_BAR_HEIGHT + 120.dp + paddingValues.calculateBottomPadding(),
      ),
  ) {
    item(key = FEATURED_ITEMS_KEY, contentType = FEATURED_ITEMS_KEY) {
      FeaturedSection(
        paddingValues = paddingValues,
        featuredPosts = featuredPosts,
        pagerState = featuredPostsPagerState,
        postsType = postsType,
        markAsReadOn = markAsReadOn,
        markFeaturedPostAsReadOnScroll = markFeaturedPostAsReadOnScroll,
        onItemClick = { post, _ -> onFeaturedPostClick(post) },
        onPostBookmarkClick = onPostBookmarkClick,
        onPostCommentsClick = onPostCommentsClick,
        onPostSourceClick = onPostSourceClick,
        updateReadStatus = updateReadStatus,
        hasNonFeaturedPosts = hasNonFeaturedPosts,
        onMarkAboveAsRead = { post ->
          val currentActual =
            featuredActualIndex(
              featuredPostsPagerState.currentPage,
              featuredPosts.size,
              featuredPhaseOffset,
            )
          val visibleAbove =
            if (currentActual > 0) {
              featuredPosts.subList(0, currentActual).map { it.resolvedPost.id }
            } else {
              emptyList()
            }
          onMarkAboveAsRead(post, visibleAbove, false)
        },
        onMarkBelowAsRead = { post ->
          val visibleBelow =
            collectVisiblePostIdsBelow(
              listState = listState,
              featuredPosts = featuredPosts,
              currentFeaturedPostId = post.id,
              anchorListIndex = 0,
            )
          onMarkBelowAsRead(post, visibleBelow)
        },
        exitController = exitController,
        featuredPhaseOffset = featuredPhaseOffset,
        isProgrammaticScroll = isProgrammaticScroll,
      )
    }

    val posts = posts.invoke()
    val itemCount = posts.itemCount
    val placeholderHeight =
      when (homeViewMode) {
        HomeViewMode.Compact -> 56.dp
        HomeViewMode.Simple -> 116.dp
        HomeViewMode.Default -> 144.dp
        HomeViewMode.Expanded -> 320.dp
      }
    items(
      count = itemCount,
      key = { index -> posts.peek(index)?.let(PostListKey::encode) ?: index },
      contentType = { index ->
        if (posts.peek(index) == null) "PostListPlaceholder" else postItemContentType(homeViewMode)
      },
    ) { index ->
      val post = posts[index]
      if (post == null) {
        Spacer(Modifier.requiredHeight(placeholderHeight))
        return@items
      }
      val highlighted = post.id == activeReaderPostId || index == selectedPostIndex
      val isExiting = exitController.isExiting(post.id)
      val itemModifier =
        Modifier.then(if (itemAnimationsEnabled && !isExiting) animatePostItem() else Modifier)
          .postItemCollapse { exitController.progressOf(post.id) }
      val markAboveCallback =
        if (index > 0 || featuredPosts.isNotEmpty()) {
          {
            val (visibleAbove, hasOffscreenAbove) =
              collectVisiblePostIdsAbove(
                listState = listState,
                featuredPosts = featuredPosts,
                anchorListIndex = index + 1,
              )
            onMarkAboveAsRead(post, visibleAbove, hasOffscreenAbove)
          }
        } else {
          null
        }
      val markBelowCallback =
        if (index < itemCount - 1) {
          {
            val visibleBelow =
              collectVisiblePostIdsBelow(
                listState = listState,
                featuredPosts = featuredPosts,
                currentFeaturedPostId = null,
                anchorListIndex = index + 1,
              )
            onMarkBelowAsRead(post, visibleBelow)
          }
        } else {
          null
        }

      val postActions =
        remember(
          post,
          index,
          markAboveCallback,
          markBelowCallback,
          onPostClick,
          onPostBookmarkClick,
          onPostCommentsClick,
          onPostSourceClick,
          updateReadStatus,
        ) {
          PostItemActions(
            onClick = { onPostClick(post, index) },
            onBookmarkClick = { onPostBookmarkClick(post) },
            onCommentsClick = { onPostCommentsClick(post.commentsLink!!) },
            onSourceClick = { onPostSourceClick(post.sourceId) },
            onToggleRead = { updatedReadStatus -> updateReadStatus(post.id, updatedReadStatus) },
            onMarkAboveAsRead = markAboveCallback,
            onMarkBelowAsRead = markBelowCallback,
          )
        }

      when (homeViewMode) {
        HomeViewMode.Expanded -> {
          ExpandedPostListItem(
            modifier = itemModifier,
            item = post,
            actions = postActions,
            highlighted = highlighted,
            reduceReadItemAlpha = true,
            contentPadding = effectiveListItemPadding,
            blockImages = blockImages,
            applyHorizontalSystemBarInsets = false,
            actionLabels = actionLabels,
            sharedElementScope = PostSharedElementScope.Home,
          )
        }
        HomeViewMode.Default -> {
          PostListItem(
            modifier = itemModifier,
            item = post,
            actions = postActions,
            highlighted = highlighted,
            reduceReadItemAlpha = true,
            contentPadding = effectiveListItemPadding,
            blockImages = blockImages,
            applyHorizontalSystemBarInsets = false,
            actionLabels = actionLabels,
            sharedElementScope = PostSharedElementScope.Home,
          )
        }
        HomeViewMode.Simple -> {
          SimplePostListItem(
            modifier = itemModifier,
            item = post,
            actions = postActions,
            highlighted = highlighted,
            reduceReadItemAlpha = true,
            contentPadding = effectiveListItemPadding,
            blockImages = blockImages,
            applyHorizontalSystemBarInsets = false,
            actionLabels = actionLabels,
            sharedElementScope = PostSharedElementScope.Home,
          )
        }
        HomeViewMode.Compact -> {
          CompactPostListItem(
            modifier = itemModifier,
            item = post,
            actions = postActions,
            highlighted = highlighted,
            reduceReadItemAlpha = true,
            contentPadding = compactItemPadding,
            actionLabels = actionLabels,
            sharedElementScope = PostSharedElementScope.Home,
          )
        }
      }
    }
  }
}

private fun collectVisiblePostIdsAbove(
  listState: LazyListState,
  featuredPosts: ImmutableList<FeaturedPostItem>,
  anchorListIndex: Int,
): Pair<List<String>, Boolean> {
  val hasOffscreenAbove =
    listState.firstVisibleItemIndex > 1 ||
      (featuredPosts.size > 1 && listState.firstVisibleItemIndex > 0)
  val ids = mutableListOf<String>()
  listState.layoutInfo.visibleItemsInfo.fastForEach { itemInfo ->
    if (itemInfo.index >= anchorListIndex) return@fastForEach
    val keyString = itemInfo.key as? String ?: return@fastForEach
    if (keyString == FEATURED_ITEMS_KEY) {
      featuredPosts.fastForEach { ids.add(it.resolvedPost.id) }
    } else {
      PostListKey.decodePostId(keyString)?.let(ids::add)
    }
  }
  return ids to hasOffscreenAbove
}

private fun collectVisiblePostIdsBelow(
  listState: LazyListState,
  featuredPosts: ImmutableList<FeaturedPostItem>,
  currentFeaturedPostId: String?,
  anchorListIndex: Int,
): List<String> {
  val ids = mutableListOf<String>()
  if (currentFeaturedPostId != null) {
    val startIdx = featuredPosts.indexOfFirst { it.resolvedPost.id == currentFeaturedPostId }
    if (startIdx >= 0) {
      for (i in (startIdx + 1) until featuredPosts.size) {
        ids.add(featuredPosts[i].resolvedPost.id)
      }
    }
  }
  listState.layoutInfo.visibleItemsInfo.fastForEach { itemInfo ->
    if (itemInfo.index <= anchorListIndex) return@fastForEach
    val keyString = itemInfo.key as? String ?: return@fastForEach
    PostListKey.decodePostId(keyString)?.let(ids::add)
  }
  return ids
}

internal fun extractVisiblePosts(
  listState: LazyListState,
  featuredPosts: ImmutableList<FeaturedPostItem>,
  featuredPostsPagerState: PagerState,
  featuredPhaseOffset: Int = 0,
): Map<String, Int> {
  val currentPage =
    featuredActualIndex(
      featuredPostsPagerState.currentPage,
      featuredPosts.size,
      featuredPhaseOffset,
    )
  val visibleItemsInfo = listState.layoutInfo.visibleItemsInfo
  return buildMap(visibleItemsInfo.size) {
    visibleItemsInfo.fastForEach { itemInfo ->
      val keyString = itemInfo.key as? String
      when {
        keyString.isNullOrBlank() -> Unit
        keyString == FEATURED_ITEMS_KEY -> {
          val post = featuredPosts.getOrNull(currentPage)
          post?.resolvedPost?.id?.let { put(it, itemInfo.index) }
        }
        else -> PostListKey.decodePostId(keyString)?.let { put(it, itemInfo.index) }
      }
    }
  }
}

internal fun postItemContentType(homeViewMode: HomeViewMode): String =
  "${POST_ITEM_CONTENT_TYPE}_${homeViewMode.name}"

private const val FEATURED_ITEMS_KEY = "featured_items"
private const val POST_ITEM_CONTENT_TYPE = "post_item"
private const val WINDOW_HASH_OFFSET = -3750763034362895579L
private const val WINDOW_HASH_PRIME = 1099511628211L
