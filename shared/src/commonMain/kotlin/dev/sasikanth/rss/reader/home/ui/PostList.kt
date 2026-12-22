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

import androidx.compose.animation.core.VisibilityThreshold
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
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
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
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.PINNED_SOURCES_BOTTOM_BAR_HEIGHT
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private const val FEATURED_ITEMS_KEY = "featured_items"
private const val POST_ITEM_CONTENT_TYPE = "post_item"
private val PostFadeInSpec = FloatingEnterEffectSpec
private val PostPlacementSpec = floatingSpatialSpring(IntOffset.VisibilityThreshold)
private val PostFadeOutSpec = FloatingExitEffectSpec
private const val WINDOW_HASH_OFFSET = -3750763034362895579L
private const val WINDOW_HASH_PRIME = 1099511628211L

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
  onVisiblePostsChanged:
    (
      visiblePosts: Map<String, Int>, firstVisibleItemIndex: Int, isProgrammaticScroll: Boolean,
    ) -> Unit,
  onPostClicked: (post: ResolvedPost, postIndex: Int) -> Unit,
  onFeaturedPostClicked: (post: ResolvedPost) -> Unit,
  onPostBookmarkClick: (ResolvedPost) -> Unit,
  onPostCommentsClick: (String) -> Unit,
  onPostSourceClick: (String) -> Unit,
  updateReadStatus: (String, Boolean) -> Unit,
  onMarkAboveAsRead: (ResolvedPost) -> Unit,
  onMarkBelowAsRead: (ResolvedPost) -> Unit,
  modifier: Modifier = Modifier,
  activeReaderPostId: String? = null,
  selectedPostIndex: Int = -1,
  isProgrammaticScroll: () -> Boolean = { false },
  onScrollStateChanged: (Boolean) -> Unit = {},
) {
  val itemAnimationsEnabled =
    rememberItemAnimationsEnabled(
      featuredPosts.isNotEmpty(),
      homeViewMode,
      postsType,
      postsSortOrder,
      activeSourceId,
    )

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

  val topContentPadding =
    if (featuredPosts.isEmpty()) {
      paddingValues.calculateTopPadding()
    } else {
      0.dp
    }

  val hasNonFeaturedPosts by remember(posts) { computedStateOf { posts().itemCount > 0 } }

  val currentFeaturedPosts by rememberUpdatedState(featuredPosts)
  val currentIsProgrammaticScroll by rememberUpdatedState(isProgrammaticScroll)

  LaunchedEffect(listState, featuredPostsPagerState, markAsReadOn) {
    if (markAsReadOn != MarkAsReadOn.Scroll) {
      onScrollStateChanged(false)
      return@LaunchedEffect
    }

    try {
      launch {
        snapshotFlow { listState.isScrollInProgress }
          .distinctUntilChanged()
          .collect { onScrollStateChanged(it) }
      }

      snapshotFlow {
          val visibleItemsInfo = listState.layoutInfo.visibleItemsInfo
          val firstItem = visibleItemsInfo.firstOrNull()
          val lastItem = visibleItemsInfo.lastOrNull()
          val activeFeaturedPostId =
            currentFeaturedPosts
              .getOrNull(
                featuredActualIndex(featuredPostsPagerState.currentPage, currentFeaturedPosts.size)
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
            )
          onVisiblePostsChanged(visibleItems, firstVisibleItemIndex, currentIsProgrammaticScroll())
        }
    } finally {
      onScrollStateChanged(false)
    }
  }

  LazyColumn(
    modifier = modifier,
    state = listState,
    contentPadding =
      PaddingValues(
        top = topContentPadding,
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
        onItemClick = { post, _ -> onFeaturedPostClicked(post) },
        onPostBookmarkClick = onPostBookmarkClick,
        onPostCommentsClick = onPostCommentsClick,
        onPostSourceClick = onPostSourceClick,
        updateReadStatus = updateReadStatus,
        hasNonFeaturedPosts = hasNonFeaturedPosts,
        onMarkAboveAsRead = onMarkAboveAsRead,
        onMarkBelowAsRead = onMarkBelowAsRead,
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
      val itemModifier = if (itemAnimationsEnabled) animatePostItem() else Modifier
      val markAboveCallback =
        if (index > 0 || featuredPosts.isNotEmpty()) {
          { onMarkAboveAsRead(post) }
        } else {
          null
        }
      val markBelowCallback =
        if (index < itemCount - 1) {
          { onMarkBelowAsRead(post) }
        } else {
          null
        }

      when (homeViewMode) {
        HomeViewMode.Expanded -> {
          ExpandedPostListItem(
            modifier = itemModifier,
            item = post,
            highlighted = highlighted,
            onClick = { onPostClicked(post, index) },
            onPostBookmarkClick = { onPostBookmarkClick(post) },
            onPostCommentsClick = { onPostCommentsClick(post.commentsLink!!) },
            onPostSourceClick = { onPostSourceClick(post.sourceId) },
            updatePostReadStatus = { updatedReadStatus ->
              updateReadStatus(post.id, updatedReadStatus)
            },
            reduceReadItemAlpha = true,
            contentPadding = effectiveListItemPadding,
            blockImages = blockImages,
            applyHorizontalSystemBarInsets = false,
            actionLabels = actionLabels,
            sharedElementScope = PostSharedElementScope.Home,
            onMarkAboveAsRead = markAboveCallback,
            onMarkBelowAsRead = markBelowCallback,
          )
        }
        HomeViewMode.Default -> {
          PostListItem(
            modifier = itemModifier,
            item = post,
            highlighted = highlighted,
            onClick = { onPostClicked(post, index) },
            onPostBookmarkClick = { onPostBookmarkClick(post) },
            onPostCommentsClick = { onPostCommentsClick(post.commentsLink!!) },
            onPostSourceClick = { onPostSourceClick(post.sourceId) },
            updatePostReadStatus = { updatedReadStatus ->
              updateReadStatus(post.id, updatedReadStatus)
            },
            reduceReadItemAlpha = true,
            contentPadding = effectiveListItemPadding,
            blockImages = blockImages,
            applyHorizontalSystemBarInsets = false,
            actionLabels = actionLabels,
            sharedElementScope = PostSharedElementScope.Home,
            onMarkAboveAsRead = markAboveCallback,
            onMarkBelowAsRead = markBelowCallback,
          )
        }
        HomeViewMode.Simple -> {
          SimplePostListItem(
            modifier = itemModifier,
            item = post,
            highlighted = highlighted,
            onClick = { onPostClicked(post, index) },
            onPostBookmarkClick = { onPostBookmarkClick(post) },
            onPostCommentsClick = { onPostCommentsClick(post.commentsLink!!) },
            onPostSourceClick = { onPostSourceClick(post.sourceId) },
            updatePostReadStatus = { updatedReadStatus ->
              updateReadStatus(post.id, updatedReadStatus)
            },
            reduceReadItemAlpha = true,
            contentPadding = effectiveListItemPadding,
            blockImages = blockImages,
            applyHorizontalSystemBarInsets = false,
            actionLabels = actionLabels,
            sharedElementScope = PostSharedElementScope.Home,
            onMarkAboveAsRead = markAboveCallback,
            onMarkBelowAsRead = markBelowCallback,
          )
        }
        HomeViewMode.Compact -> {
          CompactPostListItem(
            modifier = itemModifier,
            item = post,
            highlighted = highlighted,
            onClick = { onPostClicked(post, index) },
            onPostBookmarkClick = { onPostBookmarkClick(post) },
            onPostCommentsClick = { onPostCommentsClick(post.commentsLink!!) },
            updatePostReadStatus = { updatedReadStatus ->
              updateReadStatus(post.id, updatedReadStatus)
            },
            reduceReadItemAlpha = true,
            contentPadding = compactItemPadding,
            actionLabels = actionLabels,
            sharedElementScope = PostSharedElementScope.Home,
            onMarkAboveAsRead = markAboveCallback,
            onMarkBelowAsRead = markBelowCallback,
          )
        }
      }
    }
  }
}

/**
 * Item add/remove animations are only meaningful while the list keeps its identity. Switching the
 * source, view mode, filter or sort order swaps the whole backing list, and showing/hiding the
 * featured section resizes item 0 and flips the list's top content padding — animating placement
 * through any of those makes every post slide against a section that resizes instantly. The gate
 * stays shut for the frame that lays the new structure out, then reopens.
 */
@Composable
private fun rememberItemAnimationsEnabled(vararg structureInputs: Any?): Boolean {
  val structureKey = remember(*structureInputs) { Any() }
  var settledKey by remember { mutableStateOf<Any?>(null) }

  LaunchedEffect(structureKey) {
    withFrameNanos {}
    settledKey = structureKey
  }

  return settledKey === structureKey
}

private fun LazyItemScope.animatePostItem(): Modifier =
  Modifier.animateItem(
    fadeInSpec = PostFadeInSpec,
    placementSpec = PostPlacementSpec,
    fadeOutSpec = PostFadeOutSpec,
  )

internal fun extractVisiblePosts(
  listState: LazyListState,
  featuredPosts: ImmutableList<FeaturedPostItem>,
  featuredPostsPagerState: PagerState,
): Map<String, Int> {
  val currentPage = featuredActualIndex(featuredPostsPagerState.currentPage, featuredPosts.size)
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
