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

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.paging.compose.LazyPagingItems
import dev.sasikanth.rss.reader.core.model.local.FeaturedPostItem
import dev.sasikanth.rss.reader.core.model.local.PostsType
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.data.repository.PostKey
import dev.sasikanth.rss.reader.home.HomeEffect
import dev.sasikanth.rss.reader.home.HomeEvent
import dev.sasikanth.rss.reader.home.HomeState
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.POST_ITEM_EXIT_READ_BEAT_MS
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.utils.LocalInAppRating
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getPluralString
import org.jetbrains.compose.resources.getString
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.postsMarkedAsRead
import twine.shared.generated.resources.undo

@Composable
internal fun HomeScreenEffects(
  effects: Flow<HomeEffect>,
  openPost: SharedFlow<Pair<Int, ResolvedPost>>,
  snackbarHostState: SnackbarHostState,
  onOpenPost: (Int, ResolvedPost) -> Unit,
  onPendingAnchorScroll: (MarkAboveScrollTarget) -> Unit,
  onExitEffect: (HomeEffect) -> Unit,
  onUndoMarkPostsAsRead: (Set<PostKey>) -> Unit,
) {
  val inAppRating = LocalInAppRating.current
  val latestInAppRating by rememberUpdatedState(inAppRating)
  val latestOpenPost by rememberUpdatedState(onOpenPost)
  val latestOnPendingAnchorScroll by rememberUpdatedState(onPendingAnchorScroll)
  val latestOnExitEffect by rememberUpdatedState(onExitEffect)
  val latestOnUndoMarkPostsAsRead by rememberUpdatedState(onUndoMarkPostsAsRead)

  LaunchedEffect(effects, openPost, snackbarHostState) {
    var undoSnackbarJob: Job? = null
    launch {
      effects.collect { effect ->
        when (effect) {
          HomeEffect.RequestInAppRating -> latestInAppRating.request()
          is HomeEffect.AnimatePostExits,
          HomeEffect.AnimateBulkListExit,
          is HomeEffect.CancelPostExits,
          is HomeEffect.SyncReaderOnPostExit -> latestOnExitEffect(effect)
          is HomeEffect.ShowMarkAsReadUndoSnackbar -> {
            if (effect.scrollToAnchor != null) {
              latestOnPendingAnchorScroll(
                MarkAboveScrollTarget(
                  anchor = effect.scrollToAnchor,
                  markedPosts = effect.markedPosts,
                )
              )
            }
            val activeSnackbar = snackbarHostState.currentSnackbarData
            if (activeSnackbar != null) {
              activeSnackbar.dismiss()
            } else {
              undoSnackbarJob?.cancel()
            }
            undoSnackbarJob = launch {
              val count = effect.markedPosts.size
              val message = getPluralString(Res.plurals.postsMarkedAsRead, count, count)
              val actionLabel = getString(Res.string.undo)
              val result =
                snackbarHostState.showSnackbar(
                  message = message,
                  actionLabel = actionLabel,
                  duration = SnackbarDuration.Long,
                )
              if (result == SnackbarResult.ActionPerformed) {
                latestOnUndoMarkPostsAsRead(effect.markedPosts)
              }
            }
          }
        }
      }
    }
    launch { openPost.collect { (index, post) -> latestOpenPost(index, post) } }
  }
}

@Composable
internal fun HomePostExitEffects(
  state: HomeState,
  featuredPosts: ImmutableList<FeaturedPostItem>,
  postsListState: LazyListState,
  featuredPostsPagerState: PagerState,
  bulkTransitionAlpha: Animatable<Float, AnimationVector1D>,
  pendingReaderExitPostIds: Set<String>,
  exitEffects: Flow<HomeEffect>,
  bindings: HomePostExitBindings,
) {
  val coroutineScope = rememberCoroutineScope()
  val exitController = bindings.exitController
  val currentFeaturedPosts by rememberUpdatedState(featuredPosts)
  val currentFeaturedPhaseOffset by rememberUpdatedState(bindings.featuredPhaseOffset)
  val latestPostsType by rememberUpdatedState(state.postsType)
  val latestExitingPostIds by rememberUpdatedState(state.exitingPostIds)
  val latestActiveReaderPostId by rememberUpdatedState(bindings.activeReaderPostId)
  val latestOnReaderExitDecision by rememberUpdatedState(bindings.onReaderExitDecision)
  val latestPosts by rememberUpdatedState(bindings.postsProvider())
  val currentDispatch by rememberUpdatedState(bindings.dispatch)
  val currentRunProgrammaticScroll by rememberUpdatedState(bindings.runProgrammaticScroll)
  val currentOnFeaturedTargetPostSelect by rememberUpdatedState(bindings.onFeaturedTargetPostSelect)

  LaunchedEffect(
    state.activeSource?.id,
    state.postsType,
    state.postsSortOrder,
    state.homeViewMode,
  ) {
    exitController.clearAll()
    bulkTransitionAlpha.snapTo(1f)
  }

  LaunchedEffect(exitEffects, postsListState) {
    exitEffects.collect { effect ->
      when (effect) {
        is HomeEffect.AnimatePostExits -> {
          val currentFeaturedIds = currentFeaturedPosts.map { it.resolvedPost.id }.toSet()
          val featuredIds = effect.orderedPostIds.filter { it in currentFeaturedIds }.distinct()
          val nonFeaturedIds = effect.orderedPostIds.filter { it !in currentFeaturedIds }.distinct()

          if (featuredIds.isNotEmpty()) {
            val featuredExitSet = featuredIds.toSet()
            val allExitingIds = featuredExitSet + latestExitingPostIds
            val currentPosts = currentFeaturedPosts
            val currentPage = featuredPostsPagerState.currentPage
            val phaseOffset = currentFeaturedPhaseOffset
            val currentActual = featuredActualIndex(currentPage, currentPosts.size, phaseOffset)
            val activeFeaturedPostId = currentPosts.getOrNull(currentActual)?.resolvedPost?.id
            val nextVirtualPage =
              resolveNextSurvivingFeaturedVirtualPage(
                currentVirtualPage = currentPage,
                featuredPosts = currentPosts,
                exitingPostIds = allExitingIds,
                phaseOffset = phaseOffset,
              )

            when {
              nextVirtualPage != null -> {
                launch {
                  var dispatchedFinish = false
                  try {
                    if (effect.playReadBeat) {
                      delay(POST_ITEM_EXIT_READ_BEAT_MS.milliseconds)
                    }
                    val targetActual =
                      featuredActualIndex(nextVirtualPage, currentPosts.size, phaseOffset)
                    val targetPostId = currentPosts.getOrNull(targetActual)?.resolvedPost?.id
                    currentRunProgrammaticScroll {
                      try {
                        withTimeoutOrNull(FEATURED_EXIT_SCROLL_TIMEOUT_MS) {
                          featuredPostsPagerState.animateScrollToPage(
                            page = nextVirtualPage,
                            animationSpec = floatingSpatialSpring(visibilityThreshold = 1f),
                          )
                        }
                      } finally {
                        val settledActual =
                          featuredActualIndex(
                            featuredPostsPagerState.currentPage,
                            currentFeaturedPosts.size,
                            currentFeaturedPhaseOffset,
                          )
                        val settledId =
                          currentFeaturedPosts.getOrNull(settledActual)?.resolvedPost?.id
                        if (
                          targetPostId != null &&
                            (featuredPostsPagerState.currentPage == nextVirtualPage ||
                              settledId in allExitingIds)
                        ) {
                          currentOnFeaturedTargetPostSelect(targetPostId)
                        }
                        dispatchedFinish = true
                        currentDispatch(HomeEvent.FinishPostExits(featuredExitSet))
                      }
                    }
                  } finally {
                    if (!dispatchedFinish) {
                      currentDispatch(HomeEvent.FinishPostExits(featuredExitSet))
                    }
                  }
                }
              }
              activeFeaturedPostId != null && activeFeaturedPostId in featuredExitSet -> {
                exitController.startSingleExit(
                  scope = coroutineScope,
                  postId = activeFeaturedPostId,
                  playReadBeat = effect.playReadBeat,
                ) {
                  currentDispatch(HomeEvent.FinishPostExits(featuredExitSet))
                }
              }
              else -> {
                currentDispatch(HomeEvent.FinishPostExits(featuredExitSet))
              }
            }
          }

          if (nonFeaturedIds.isNotEmpty()) {
            val visibleNonFeaturedIds =
              postsListState.layoutInfo.visibleItemsInfo
                .mapNotNull { info -> (info.key as? String)?.let(PostListKey::decodePostId) }
                .toSet()
            val visibleBatch = nonFeaturedIds.filter { it in visibleNonFeaturedIds }
            val offscreenIds = nonFeaturedIds.filter { it !in visibleNonFeaturedIds }.toSet()
            if (offscreenIds.isNotEmpty()) {
              currentDispatch(HomeEvent.FinishPostExits(offscreenIds))
            }
            if (visibleBatch.size == 1) {
              exitController.startSingleExit(
                scope = coroutineScope,
                postId = visibleBatch.first(),
                playReadBeat = effect.playReadBeat,
              ) { finishedId ->
                currentDispatch(HomeEvent.FinishPostExits(setOf(finishedId)))
              }
            } else if (visibleBatch.isNotEmpty()) {
              exitController.startBatchExit(
                scope = coroutineScope,
                orderedVisiblePostIds = visibleBatch,
                playReadBeat = effect.playReadBeat,
                onEachFinished = { finishedId ->
                  currentDispatch(HomeEvent.FinishPostExits(setOf(finishedId)))
                },
              )
            }
          }
        }
        HomeEffect.AnimateBulkListExit -> {
          launch {
            bulkTransitionAlpha.animateTo(0f, animationSpec = FloatingExitEffectSpec)
            delay(140.milliseconds)
            withFrameNanos {}
            bulkTransitionAlpha.animateTo(1f, animationSpec = FloatingEnterEffectSpec)
          }
        }
        is HomeEffect.CancelPostExits -> {
          exitController.cancelExits(effect.postIds)
          if (bulkTransitionAlpha.value < 1f) {
            launch { bulkTransitionAlpha.animateTo(1f, animationSpec = FloatingEnterEffectSpec) }
          }
        }
        HomeEffect.SyncReaderOnPostExit.CloseReader -> {
          latestOnReaderExitDecision(ReaderExitDecision.CloseReader)
        }
        is HomeEffect.SyncReaderOnPostExit.AdvanceIfActiveExited -> {
          val snapshot = latestPosts?.itemSnapshotList
          val decision =
            if (snapshot == null) {
              if (
                !latestActiveReaderPostId.isNullOrBlank() &&
                  latestActiveReaderPostId in effect.exitedPostIds
              ) {
                ReaderExitDecision.CloseReader
              } else {
                ReaderExitDecision.KeepCurrent
              }
            } else {
              resolveReaderExitDecision(
                placeholdersBefore = snapshot.placeholdersBefore,
                items = snapshot.items,
                activeReaderPostId = latestActiveReaderPostId,
                newlyExitingPostIds = effect.exitedPostIds,
                alreadyExitingPostIds = latestExitingPostIds - effect.exitedPostIds,
                requireUnread = latestPostsType == PostsType.UNREAD,
                anchorPostId = effect.anchorPostId,
                allBeforeAnchorRemoved = effect.allBeforeAnchorRemoved,
              )
            }
          latestOnReaderExitDecision(decision)
        }
        else -> Unit
      }
    }
  }

  LaunchedEffect(pendingReaderExitPostIds, state.postsType) {
    if (pendingReaderExitPostIds.isEmpty()) return@LaunchedEffect
    withFrameNanos {}
    if (latestPostsType != PostsType.UNREAD) {
      currentDispatch(HomeEvent.StartReaderPostExits(emptySet(), pendingReaderExitPostIds))
      return@LaunchedEffect
    }
    val visibleFeaturedIds = currentFeaturedPosts.map { it.resolvedPost.id }.toSet()
    val visibleListIds =
      postsListState.layoutInfo.visibleItemsInfo
        .mapNotNull { info -> (info.key as? String)?.let(PostListKey::decodePostId) }
        .toSet()
    val visiblePendingIds =
      pendingReaderExitPostIds.filter { it in visibleFeaturedIds || it in visibleListIds }.toSet()
    currentDispatch(HomeEvent.StartReaderPostExits(visiblePendingIds, pendingReaderExitPostIds))
  }
}

@Immutable
internal data class HomePostExitBindings(
  val postsProvider: () -> LazyPagingItems<ResolvedPost>?,
  val featuredPhaseOffset: Int,
  val exitController: PostListExitController,
  val activeReaderPostId: String?,
  val runProgrammaticScroll: suspend (suspend () -> Unit) -> Unit,
  val onFeaturedTargetPostSelect: (String) -> Unit,
  val onReaderExitDecision: (ReaderExitDecision) -> Unit,
  val dispatch: (HomeEvent) -> Unit,
)

private const val FEATURED_EXIT_SCROLL_TIMEOUT_MS = 650L
