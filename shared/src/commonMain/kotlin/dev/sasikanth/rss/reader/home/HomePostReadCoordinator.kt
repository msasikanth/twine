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

package dev.sasikanth.rss.reader.home

import dev.sasikanth.rss.reader.core.model.local.FeaturedPostItem
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.PostsType
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.data.repository.ObservableActiveReaderPost
import dev.sasikanth.rss.reader.data.repository.PostKey
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.sync.SyncCoordinator
import dev.sasikanth.rss.reader.data.utils.PostsFilterUtils
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

internal class HomePostReadCoordinator(
  private val scope: CoroutineScope,
  private val postRepository: PostRepository,
  private val syncCoordinator: SyncCoordinator,
  private val observableActiveReaderPost: ObservableActiveReaderPost,
  private val scrollReadPostsBuffer: ScrollReadPostsBuffer,
  private val effects: Channel<HomeEffect>,
  private val stateProvider: () -> HomeState,
  private val effectiveFeaturedPostsProvider: () -> ImmutableList<FeaturedPostItem>,
) {
  private val markRelativeMutex = Mutex()
  private val exitingPostTimeouts = mutableMapOf<String, Job>()

  val exitingPostIds: StateFlow<Set<String>>
    field = MutableStateFlow<Set<String>>(emptySet())

  val pagingInvalidations: SharedFlow<Unit>
    field = MutableSharedFlow<Unit>(extraBufferCapacity = 32)

  fun markPostsAsRead(source: Source?) {
    scope.launch {
      val shouldAnimateBulkExit = stateProvider().postsType == PostsType.UNREAD
      if (shouldAnimateBulkExit) {
        observableActiveReaderPost.unpinAllOpenedPosts()
        effects.send(HomeEffect.SyncReaderOnPostExit.CloseReader)
        effects.send(HomeEffect.AnimateBulkListExit)
        delay(120.milliseconds)
      }
      clearAllExits()

      val currentState = stateProvider()
      val postsAfter = postsThresholdTime(currentState.postsType, currentState.lastRefreshedAt)

      when (source) {
        is Feed -> {
          postRepository.markPostsInFeedAsRead(feedIds = listOf(source.id), postsAfter = postsAfter)
        }
        is FeedGroup -> {
          postRepository.markPostsInFeedAsRead(feedIds = source.feedIds, postsAfter = postsAfter)
        }
        null -> {
          postRepository.markPostsAsRead(postsAfter = postsAfter)
        }
      }
      syncCoordinator.triggerPushOnBackground()
    }
  }

  fun markRelativePostsAsRead(
    post: ResolvedPost,
    markAbove: Boolean,
    visiblePostIds: List<String> = emptyList(),
    hasOffscreenPostsAbove: Boolean = true,
  ) {
    scope.launch {
      if (!markRelativeMutex.tryLock()) return@launch
      try {
        scrollReadPostsBuffer.flush()

        val currentState = stateProvider()
        val activeSource = currentState.activeSource
        if (activeSource is FeedGroup && activeSource.feedIds.isEmpty()) return@launch

        val isUnreadFilter = currentState.postsType == PostsType.UNREAD
        val useVisibleBatchCollapse =
          isUnreadFilter && visiblePostIds.isNotEmpty() && (!markAbove || !hasOffscreenPostsAbove)
        if (useVisibleBatchCollapse) {
          startExitingPosts(visiblePostIds)
          effects.send(
            HomeEffect.AnimatePostExits(orderedPostIds = visiblePostIds, playReadBeat = true)
          )
        } else if (isUnreadFilter && markAbove) {
          effects.send(HomeEffect.AnimateBulkListExit)
          delay(120.milliseconds)
        }

        val activeSourceIds = activeSourceIds(activeSource)
        val postsAfter = postsThresholdTime(currentState.postsType, currentState.lastRefreshedAt)
        val postsUpperBound =
          currentState.lastRefreshedAt?.toInstant(TimeZone.currentSystemDefault())
            ?: Clock.System.now()
        val featuredPosts =
          effectiveFeaturedPostsProvider().map {
            PostKey(id = it.resolvedPost.id, sourceId = it.resolvedPost.sourceId)
          }

        val unreadOnly = PostsFilterUtils.shouldGetUnreadPostsOnly(currentState.postsType)
        val sessionPostIds =
          (observableActiveReaderPost.allPinnedPostIds() + exitingPostIds.value).toList()

        val markedPosts =
          if (markAbove) {
            postRepository.markPostsAboveAsRead(
              postId = post.id,
              postSourceId = post.sourceId,
              postDate = post.date,
              postCreatedAt = post.createdAt,
              activeSourceIds = activeSourceIds,
              postsSortOrder = currentState.postsSortOrder,
              groupFeedsByWebsite = currentState.balanceFeedsByWebsite,
              postsAfter = postsAfter,
              postsUpperBound = postsUpperBound,
              featuredPosts = featuredPosts,
              unreadOnly = unreadOnly,
              sessionPostIds = sessionPostIds,
            )
          } else {
            postRepository.markPostsBelowAsRead(
              postId = post.id,
              postSourceId = post.sourceId,
              postDate = post.date,
              postCreatedAt = post.createdAt,
              activeSourceIds = activeSourceIds,
              postsSortOrder = currentState.postsSortOrder,
              groupFeedsByWebsite = currentState.balanceFeedsByWebsite,
              postsAfter = postsAfter,
              postsUpperBound = postsUpperBound,
              featuredPosts = featuredPosts,
              unreadOnly = unreadOnly,
              sessionPostIds = sessionPostIds,
            )
          }

        val markedIds = markedPosts.map { it.id }.toSet()
        val batchVisibleSet = if (isUnreadFilter) visiblePostIds.toSet() else emptySet()
        val pinnedVisibleIds =
          batchVisibleSet.intersect(observableActiveReaderPost.allPinnedPostIds())
        val exitedIds = markedIds + batchVisibleSet
        if (
          isUnreadFilter &&
            exitedIds.isNotEmpty() &&
            (markedPosts.isNotEmpty() || pinnedVisibleIds.isNotEmpty())
        ) {
          observableActiveReaderPost.unpinPosts(exitedIds)
          if (observableActiveReaderPost.activePostId.value in exitedIds) {
            effects.send(
              HomeEffect.SyncReaderOnPostExit.AdvanceIfActiveExited(
                exitedPostIds = exitedIds,
                anchorPostId = post.id,
                allBeforeAnchorRemoved = markAbove && !useVisibleBatchCollapse,
              )
            )
          }
        }

        if (markedPosts.isNotEmpty()) {
          syncCoordinator.triggerPushOnBackground()
          val scrollToAnchor =
            if (markAbove && isUnreadFilter && !useVisibleBatchCollapse) {
              PostKey(id = post.id, sourceId = post.sourceId)
            } else {
              null
            }
          effects.send(
            HomeEffect.ShowMarkAsReadUndoSnackbar(
              markedPosts = markedPosts,
              scrollToAnchor = scrollToAnchor,
            )
          )
        } else if (useVisibleBatchCollapse && pinnedVisibleIds.isEmpty()) {
          val batchSet = visiblePostIds.toSet()
          clearExitingPostTimeouts(batchSet)
          exitingPostIds.update { it - batchSet }
          effects.send(HomeEffect.CancelPostExits(batchSet))
        }
      } finally {
        markRelativeMutex.unlock()
      }
    }
  }

  fun undoMarkPostsAsRead(posts: Set<PostKey>) {
    if (posts.isEmpty()) return

    val restoredIds = posts.map { it.id }.toSet()
    clearExitingPostTimeouts(restoredIds)
    exitingPostIds.update { it - restoredIds }
    observableActiveReaderPost.removeOpenedPosts(restoredIds)
    effects.trySend(HomeEffect.CancelPostExits(restoredIds))

    scope.launch {
      markRelativeMutex.withLock {
        postRepository.updatePostReadStatusByKeys(posts = posts, read = false)
        syncCoordinator.triggerPushOnBackground()
      }
    }
  }

  fun updatePostReadStatus(postId: String, updatedReadStatus: Boolean) {
    val isUnreadFilter = stateProvider().postsType == PostsType.UNREAD
    if (updatedReadStatus && isUnreadFilter) {
      val exitedSet = setOf(postId)
      observableActiveReaderPost.unpinPosts(exitedSet)
      startExitingPosts(listOf(postId))
      effects.trySend(
        HomeEffect.AnimatePostExits(orderedPostIds = listOf(postId), playReadBeat = true)
      )
      if (observableActiveReaderPost.activePostId.value == postId) {
        effects.trySend(
          HomeEffect.SyncReaderOnPostExit.AdvanceIfActiveExited(exitedPostIds = exitedSet)
        )
      }
    } else if (!updatedReadStatus) {
      clearExitingPostTimeouts(listOf(postId))
      exitingPostIds.update { it - postId }
      observableActiveReaderPost.removeOpenedPosts(setOf(postId))
      effects.trySend(HomeEffect.CancelPostExits(setOf(postId)))
    }
    scope.launch { postRepository.updatePostReadStatus(read = updatedReadStatus, id = postId) }
  }

  fun startReaderPostExits(visiblePostIds: Set<String>, allPendingPostIds: Set<String>) {
    if (allPendingPostIds.isEmpty()) return
    if (visiblePostIds.isNotEmpty()) {
      startExitingPosts(visiblePostIds)
    }
    observableActiveReaderPost.consumePendingExitPostIds(allPendingPostIds)
    if (visiblePostIds.isNotEmpty()) {
      effects.trySend(
        HomeEffect.AnimatePostExits(orderedPostIds = visiblePostIds.toList(), playReadBeat = false)
      )
    }
    if ((allPendingPostIds - visiblePostIds).isNotEmpty()) {
      pagingInvalidations.tryEmit(Unit)
    }
  }

  fun finishPostExits(postIds: Set<String>) {
    if (postIds.isEmpty()) return
    clearExitingPostTimeouts(postIds)
    exitingPostIds.update { it - postIds }
    observableActiveReaderPost.consumePendingExitPostIds(postIds)
    pagingInvalidations.tryEmit(Unit)
  }

  fun clearAllExits() {
    clearExitingPostTimeouts()
    exitingPostIds.value = emptySet()
    observableActiveReaderPost.clearPendingExitPostIds()
  }

  private fun startExitingPosts(postIds: Collection<String>) {
    if (postIds.isEmpty()) return
    exitingPostIds.update { it + postIds }
    postIds.forEach { postId ->
      exitingPostTimeouts.remove(postId)?.cancel()
      lateinit var job: Job
      job =
        scope.launch {
          delay(EXITING_POST_SAFETY_TIMEOUT_MS)
          if (exitingPostTimeouts[postId] === job) {
            finishPostExits(setOf(postId))
          }
        }
      exitingPostTimeouts[postId] = job
    }
  }

  private fun clearExitingPostTimeouts(postIds: Collection<String>? = null) {
    if (postIds == null) {
      exitingPostTimeouts.values.forEach { it.cancel() }
      exitingPostTimeouts.clear()
    } else {
      postIds.forEach { id -> exitingPostTimeouts.remove(id)?.cancel() }
    }
  }

  private companion object {
    val EXITING_POST_SAFETY_TIMEOUT_MS = 2_000.milliseconds
  }
}
