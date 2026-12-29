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

package dev.sasikanth.rss.reader.reader.ui

import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.paging.compose.LazyPagingItems
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.ui.LocalNavAnimatedContentScopeOrNull
import dev.sasikanth.rss.reader.ui.LocalSharedTransitionScope
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(FlowPreview::class)
@Composable
internal fun rememberReaderPagerHostState(
  posts: LazyPagingItems<ResolvedPost>,
  activePostIndex: Int,
  activePostId: String,
  initialPost: ResolvedPost?,
  isTwoPane: Boolean,
  isUnexpandedFloatingPane: Boolean,
  isAutoSelected: Boolean,
  promoteAutoSelectedTick: Int,
  onInitialTransitionSettle: () -> Unit,
  onPostPageChange: (Int, ResolvedPost) -> Unit,
  onUserInteract: () -> Unit,
): ReaderPagerHostState {
  val initialPostIndex = remember { activePostIndex }
  val initialPostId = remember { activePostId }
  var initialPageRestored by rememberSaveable { mutableStateOf(false) }
  var initialTargetPage by rememberSaveable { mutableStateOf<Int?>(null) }
  val targetInitialPage = initialTargetPage ?: initialPostIndex
  val effectivePageCount =
    resolveEffectiveReaderPageCount(
      pagedItemCount = posts.itemCount,
      initialPostIndex = initialPostIndex,
      hasInitialPost = initialPost != null,
    )
  val pagerState = rememberPagerState(initialPage = activePostIndex) { effectivePageCount }
  val navTransition = LocalNavAnimatedContentScopeOrNull.current?.transition
  val sharedTransitionScope = LocalSharedTransitionScope.current
  val hasInitialTransitionSettledState = remember { mutableStateOf(false) }
  var hasInitialTransitionSettled by hasInitialTransitionSettledState
  var anchoredPostId by rememberSaveable {
    mutableStateOf(initialPostId.takeIf { it.isNotBlank() })
  }
  val isReanchoringPagerState = remember { mutableStateOf(false) }
  var isReanchoringPager by isReanchoringPagerState

  val currentOnInitialTransitionSettle by rememberUpdatedState(onInitialTransitionSettle)
  val currentOnPostPageChange by rememberUpdatedState(onPostPageChange)
  val currentOnUserInteract by rememberUpdatedState(onUserInteract)

  val hasPromotedAutoSelectedState = remember(initialPostId) { mutableStateOf(!isAutoSelected) }
  var hasPromotedAutoSelected by hasPromotedAutoSelectedState

  LaunchedEffect(posts.itemCount) {
    if (!initialPageRestored && posts.itemCount > 0) {
      if (!pagerState.isScrollInProgress) {
        val targetPage =
          resolveInitialReaderPage(
            initialPostIndex = initialPostIndex,
            initialPostId = initialPostId,
            itemCount = posts.itemCount,
            peekPostId = { index -> runCatching { posts.peek(index) }.getOrNull()?.id },
          )
        initialTargetPage = targetPage
        if (pagerState.currentPage != targetPage) {
          pagerState.scrollToPage(targetPage)
        }
      } else {
        anchoredPostId = runCatching { posts.peek(pagerState.currentPage) }.getOrNull()?.id
      }
      initialPageRestored = true
    }
  }

  LaunchedEffect(
    navTransition,
    sharedTransitionScope,
    isUnexpandedFloatingPane,
    isTwoPane,
    pagerState,
  ) {
    if (!hasInitialTransitionSettled) {
      if (isUnexpandedFloatingPane || isTwoPane) {
        withTimeoutOrNull(300.milliseconds) {
          snapshotFlow { pagerState.isScrollInProgress }.first { it }
        }
      } else if (navTransition != null && navTransition.isTransitioning) {
        snapshotFlow {
            (!navTransition.isTransitioning && sharedTransitionScope?.isTransitionActive != true) ||
              pagerState.isScrollInProgress
          }
          .first { it }
      } else {
        withTimeoutOrNull(300.milliseconds) {
          snapshotFlow {
              (navTransition != null && navTransition.isTransitioning) ||
                sharedTransitionScope?.isTransitionActive == true ||
                pagerState.isScrollInProgress
            }
            .first { it }
        }
        if (
          (navTransition?.isTransitioning == true ||
            sharedTransitionScope?.isTransitionActive == true) && !pagerState.isScrollInProgress
        ) {
          snapshotFlow {
              (navTransition?.isTransitioning != true &&
                sharedTransitionScope?.isTransitionActive != true) || pagerState.isScrollInProgress
            }
            .first { it }
        }
      }
      hasInitialTransitionSettled = true
    }
  }

  SideEffect(hasInitialTransitionSettled) {
    if (hasInitialTransitionSettled) {
      currentOnInitialTransitionSettle()
    }
  }

  LaunchedEffect(pagerState, posts) {
    launch {
      snapshotFlow { pagerState.settledPage }
        .collect { page ->
          if (!initialPageRestored) return@collect
          val postAtPage = runCatching { posts.peek(page) }.getOrNull() ?: return@collect
          if (
            anchoredPostId == initialPostId &&
              page == initialTargetPage &&
              postAtPage.id != initialPostId
          ) {
            return@collect
          }
          anchoredPostId = postAtPage.id
        }
    }

    launch {
      snapshotFlow {
          val page = pagerState.currentPage
          Triple(page, posts.itemCount, runCatching { posts.peek(page) }.getOrNull()?.id)
        }
        .collect { (page, itemCount, postIdAtPage) ->
          val anchor = anchoredPostId
          if (
            !initialPageRestored ||
              anchor == null ||
              postIdAtPage == null ||
              postIdAtPage == anchor ||
              pagerState.isScrollInProgress
          ) {
            return@collect
          }

          val anchorIndex =
            posts.indexOfPostNear(postId = anchor, page = page, itemCount = itemCount)
              ?: posts.indexOfPost(postId = anchor, itemCount = itemCount)
          if (anchorIndex != null && anchorIndex != page) {
            isReanchoringPager = true
            try {
              if (anchor == initialPostId) {
                initialTargetPage = anchorIndex
              }
              pagerState.scrollToPage(anchorIndex)
            } finally {
              isReanchoringPager = false
            }
          }
        }
    }

    // Publish the active post from the settled page rather than per-page visibility:
    // onVisibilityChanged ignores parent clipping, so in a split layout the pager's
    // beyond-viewport neighbor overlaps the list pane and falsely reports as visible.
    // The debounce keeps the initial page-restore scroll from publishing page 0.
    launch {
      snapshotFlow { pagerState.settledPage to posts.itemCount }
        .debounce(250.milliseconds)
        .collect { (page, itemCount) ->
          if (page in 0 until itemCount) {
            val readerPost = runCatching { posts.peek(page) }.getOrNull()
            if (readerPost != null) {
              currentOnPostPageChange(page, readerPost)
            }
          }
        }
    }
  }

  val settledPost =
    if (effectivePageCount > 0 && pagerState.settledPage in 0 until effectivePageCount) {
      resolveReaderPagePost(
        page = pagerState.settledPage,
        pagedItemCount = posts.itemCount,
        getPagedPost = { index -> runCatching { posts.peek(index) }.getOrNull() },
        initialPost = initialPost,
        targetInitialPage = targetInitialPage,
      )
    } else {
      null
    }

  val effectivePageCountState = rememberUpdatedState(effectivePageCount)
  val targetInitialPageState = rememberUpdatedState(targetInitialPage)
  val settledPostState = rememberUpdatedState(settledPost)

  val hostState =
    remember(pagerState, initialPostId) {
      ReaderPagerHostState(
        pagerState = pagerState,
        initialPostId = initialPostId,
        effectivePageCountState = effectivePageCountState,
        targetInitialPageState = targetInitialPageState,
        hasInitialTransitionSettledState = hasInitialTransitionSettledState,
        isReanchoringPagerState = isReanchoringPagerState,
        hasPromotedAutoSelectedState = hasPromotedAutoSelectedState,
        settledPostState = settledPostState,
        onPromoteAutoSelected = {
          if (!hasPromotedAutoSelected) {
            hasPromotedAutoSelected = true
            currentOnUserInteract()
          }
        },
      )
    }

  LaunchedEffect(promoteAutoSelectedTick, isAutoSelected) {
    if (isAutoSelected && promoteAutoSelectedTick > 0) {
      hostState.promoteAutoSelected()
    }
  }

  LaunchedEffect(
    pagerState.currentPage,
    targetInitialPage,
    initialPageRestored,
    isAutoSelected,
    isReanchoringPager,
  ) {
    if (
      isAutoSelected &&
        initialPageRestored &&
        !isReanchoringPager &&
        pagerState.currentPage != targetInitialPage
    ) {
      hostState.promoteAutoSelected()
    }
  }

  return hostState
}

@Stable
internal class ReaderPagerHostState(
  val pagerState: PagerState,
  val initialPostId: String,
  private val effectivePageCountState: State<Int>,
  private val targetInitialPageState: State<Int>,
  private val hasInitialTransitionSettledState: State<Boolean>,
  private val isReanchoringPagerState: State<Boolean>,
  private val hasPromotedAutoSelectedState: State<Boolean>,
  private val settledPostState: State<ResolvedPost?>,
  private val onPromoteAutoSelected: () -> Unit,
) {
  val effectivePageCount: Int
    get() = effectivePageCountState.value

  val targetInitialPage: Int
    get() = targetInitialPageState.value

  val hasInitialTransitionSettled: Boolean
    get() = hasInitialTransitionSettledState.value

  val isReanchoringPager: Boolean
    get() = isReanchoringPagerState.value

  val hasPromotedAutoSelected: Boolean
    get() = hasPromotedAutoSelectedState.value

  val settledPost: ResolvedPost?
    get() = settledPostState.value

  fun promoteAutoSelected() {
    onPromoteAutoSelected()
  }
}
