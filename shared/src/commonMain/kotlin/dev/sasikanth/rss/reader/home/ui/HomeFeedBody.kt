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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.computedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import dev.sasikanth.rss.reader.app.LocalIsFloatingPane
import dev.sasikanth.rss.reader.components.AlertDialog
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.FeaturedPostItem
import dev.sasikanth.rss.reader.core.model.local.PostsType
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.data.sync.auth.OAuthSessionExpiredException
import dev.sasikanth.rss.reader.home.HomeEvent
import dev.sasikanth.rss.reader.home.HomeState
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.lightEnterVertical
import dev.sasikanth.rss.reader.ui.verticalAlphaEdgeFade
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.feedHealthRetry
import twine.shared.generated.resources.freshRssErrorUnknown
import twine.shared.generated.resources.settingsSyncSessionExpiredMessage
import twine.shared.generated.resources.settingsSyncStatusFailure
import twine.shared.generated.resources.settingsSyncStatusSessionExpired

@Composable
internal fun HomeFeedBody(
  state: HomeState,
  posts: LazyPagingItems<ResolvedPost>?,
  featuredPosts: ImmutableList<FeaturedPostItem>,
  paddingValues: PaddingValues,
  topOffsetPx: Int,
  syncBannerState: HomeSyncBannerState,
  listContext: HomeFeedListContext,
  dispatch: (HomeEvent) -> Unit,
  onAddFeedClick: () -> Unit,
  onMenuClick: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val pullToRefreshState = rememberPullToRefreshState()
  val density = LocalDensity.current
  val linkHandler = LocalLinkHandler.current
  val coroutineScope = rememberCoroutineScope()

  val isEInkMode = LocalEInkMode.current.enabled
  val hasNoContent by
    remember(featuredPosts, posts) {
      computedStateOf {
        featuredPosts.isEmpty() &&
          posts != null &&
          posts.itemCount == 0 &&
          posts.loadState.refresh is LoadState.NotLoading
      }
    }
  val hasActiveExits =
    listContext.exitController.hasActiveExits ||
      state.exitingPostIds.isNotEmpty() ||
      (state.postsType == PostsType.UNREAD && listContext.pendingReaderExitPostIds.isNotEmpty())
  val showEmptyState = hasNoContent && !hasActiveExits

  val hasFeeds = state.hasFeeds
  if (hasFeeds == null || posts == null) return

  val scrollbarHoverState = rememberScrollbarHoverState()
  PullToRefreshContent(
    pullToRefreshState = pullToRefreshState,
    isRefreshing = state.isSyncing,
    isError = syncBannerState.syncError != null,
    errorKey = syncBannerState.syncError,
    onErrorClick = syncBannerState.onSyncErrorClick,
    onErrorDismiss = syncBannerState.onSyncErrorDismiss,
    enabled = if (hasFeeds) platform !is Platform.Desktop else false,
    paddingValues = paddingValues,
    onRefresh = { dispatch(HomeEvent.OnSwipeToRefresh) },
    modifier =
      modifier.then(if (hasFeeds) Modifier.trackScrollbarHover(scrollbarHoverState) else Modifier),
  ) {
    if (!hasFeeds) {
      NoFeeds(onNoFeedsSwipe = { onMenuClick?.invoke() }, onAddFeedClick = onAddFeedClick)
    } else {
      val topPadding = paddingValues.calculateTopPadding()
      if (!showEmptyState) {
        val topFadeDistancePx = with(density) { 56.dp.toPx() }
        val bottomFadeHeightPx = with(density) { 96.dp.toPx() }
        val topAlphaProvider =
          remember(listContext.postsListState) {
            {
              if (listContext.postsListState.firstVisibleItemIndex == 0) {
                (listContext.postsListState.firstVisibleItemScrollOffset / 200f).coerceIn(0f, 1f)
              } else {
                1f
              }
            }
          }
        val isFloatingPane = LocalIsFloatingPane.current
        val hasFeaturedPosts = featuredPosts.isNotEmpty()
        val useAlphaCutoutTopProvider =
          remember(isFloatingPane, hasFeaturedPosts, listContext.homeScrollVisibilityProvider) {
            {
              !isFloatingPane &&
                hasFeaturedPosts &&
                listContext.homeScrollVisibilityProvider() > 0.001f
            }
          }
        val listScrimModifier =
          Modifier.fillMaxSize()
            .verticalAlphaEdgeFade(
              topFadeSolidPx = topOffsetPx.toFloat(),
              topFadeDistancePx = topFadeDistancePx,
              topAlphaProvider = topAlphaProvider,
              bottomFadeHeightPx = bottomFadeHeightPx,
              bottomAlphaProvider = { 1f },
              useAlphaCutoutTopProvider = useAlphaCutoutTopProvider,
            )
        PostsList(
          paddingValues = paddingValues,
          featuredPosts = featuredPosts,
          listState = listContext.postsListState,
          featuredPostsPagerState = listContext.featuredPostsPagerState,
          homeViewMode = state.homeViewMode,
          postsType = state.postsType,
          postsSortOrder = state.postsSortOrder,
          activeSourceId = state.activeSource?.id,
          markAsReadOn = state.markAsReadOn,
          posts = { posts },
          markFeaturedPostAsReadOnScroll = { dispatch(HomeEvent.MarkFeaturedPostsAsRead(it)) },
          onVisiblePostsChange = { visiblePosts, firstVisibleItemIndex, isProgrammaticScroll ->
            dispatch(
              HomeEvent.OnVisiblePostsChanged(
                visiblePosts = visiblePosts,
                firstVisibleItemIndex = firstVisibleItemIndex,
                isProgrammaticScroll = isProgrammaticScroll,
              )
            )
          },
          onPostClick = { post, _ -> dispatch(HomeEvent.OnPostClicked(post)) },
          onFeaturedPostClick = { post -> dispatch(HomeEvent.OnPostClicked(post)) },
          onPostBookmarkClick = { dispatch(HomeEvent.OnPostBookmarkClick(it)) },
          onPostCommentsClick = { commentsLink ->
            coroutineScope.launch { linkHandler.openLink(commentsLink) }
          },
          onPostSourceClick = { feedId -> dispatch(HomeEvent.OnPostSourceClicked(feedId)) },
          updateReadStatus = { postId, updatedReadStatus ->
            dispatch(HomeEvent.UpdatePostReadStatus(postId, updatedReadStatus))
          },
          onMarkAboveAsRead = { post, visibleAbove, hasOffscreenAbove ->
            dispatch(
              HomeEvent.MarkPostsAboveAsRead(
                post = post,
                visiblePostIdsAbove = visibleAbove,
                hasOffscreenPostsAbove = hasOffscreenAbove,
              )
            )
          },
          onMarkBelowAsRead = { post, visibleBelow ->
            dispatch(
              HomeEvent.MarkPostsBelowAsRead(post = post, visiblePostIdsBelow = visibleBelow)
            )
          },
          exitController = listContext.exitController,
          activeReaderPostId = listContext.activeReaderPostId,
          selectedPostIndex = listContext.selectedPostIndex,
          featuredPhaseOffset = listContext.featuredPhaseOffset,
          isProgrammaticScroll = listContext.isProgrammaticScroll,
          listAlphaProvider = listContext.listAlphaProvider,
          onScrollStateChange = listContext.onScrollStateChange,
          modifier = listScrimModifier,
        )

        VerticalScrollbar(
          listState = listContext.postsListState,
          hoverState = scrollbarHoverState,
          modifier =
            Modifier.align(Alignment.CenterEnd)
              .fillMaxHeight()
              .padding(
                top = topPadding + 4.dp,
                bottom = paddingValues.calculateBottomPadding() + 8.dp,
                end = 3.dp,
              ),
        )
      }

      AnimatedVisibility(
        visible = showEmptyState,
        enter = if (isEInkMode) EnterTransition.None else lightEnterVertical(),
        exit =
          if (isEInkMode) ExitTransition.None else fadeOut(animationSpec = FloatingExitEffectSpec),
        modifier = Modifier.fillMaxSize(),
      ) {
        NoNewPosts()
      }
    }
  }
}

@Composable
internal fun HomeSyncErrorDialog(
  exception: Exception,
  onRetry: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isSessionExpired = exception is OAuthSessionExpiredException
  AlertDialog(
    title =
      stringResource(
        if (isSessionExpired) {
          Res.string.settingsSyncStatusSessionExpired
        } else {
          Res.string.settingsSyncStatusFailure
        }
      ),
    text =
      if (isSessionExpired) {
        stringResource(Res.string.settingsSyncSessionExpiredMessage)
      } else {
        exception.message?.takeIf { it.isNotBlank() }
          ?: stringResource(Res.string.freshRssErrorUnknown)
      },
    confirmText =
      stringResource(
        if (isSessionExpired) {
          Res.string.buttonCancel
        } else {
          Res.string.feedHealthRetry
        }
      ),
    dismissText = if (isSessionExpired) null else stringResource(Res.string.buttonCancel),
    onConfirm = if (isSessionExpired) onDismiss else onRetry,
    onDismiss = onDismiss,
    modifier = modifier,
  )
}

@Immutable
internal data class HomeFeedListContext(
  val postsListState: LazyListState,
  val featuredPostsPagerState: PagerState,
  val exitController: PostListExitController,
  val pendingReaderExitPostIds: Set<String>,
  val activeReaderPostId: String?,
  val selectedPostIndex: Int,
  val featuredPhaseOffset: Int,
  val isProgrammaticScroll: () -> Boolean,
  val listAlphaProvider: () -> Float,
  val homeScrollVisibilityProvider: () -> Float,
  val onScrollStateChange: (Boolean) -> Unit,
)
