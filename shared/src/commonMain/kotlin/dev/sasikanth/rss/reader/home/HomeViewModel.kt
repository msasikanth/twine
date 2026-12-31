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

import androidx.compose.material3.SheetValue
import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.cachedIn
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.PostsSortOrder
import dev.sasikanth.rss.reader.core.model.local.PostsType
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.core.model.local.UnreadSinceLastSync
import dev.sasikanth.rss.reader.data.refreshpolicy.RefreshPolicy
import dev.sasikanth.rss.reader.data.repository.AudioSeekDuration
import dev.sasikanth.rss.reader.data.repository.BookmarkRepository
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.HomeViewMode
import dev.sasikanth.rss.reader.data.repository.MarkAsReadOn
import dev.sasikanth.rss.reader.data.repository.ObservableActiveReaderPost
import dev.sasikanth.rss.reader.data.repository.ObservableActiveSource
import dev.sasikanth.rss.reader.data.repository.ObservableSelectedPost
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.sync.SyncCoordinator
import dev.sasikanth.rss.reader.home.ui.HomeFeedQueryKey
import dev.sasikanth.rss.reader.home.ui.HomeScrollAnchor
import dev.sasikanth.rss.reader.home.ui.ReaderScrollHandoff
import dev.sasikanth.rss.reader.media.AudioPlayer
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.SleepTimerOption
import dev.sasikanth.rss.reader.posts.AllPostsPager
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime
import me.tatarka.inject.annotations.Inject

@Stable
@Inject
class HomeViewModel(
  private val feedRepository: FeedRepository,
  private val postRepository: PostRepository,
  private val bookmarkRepository: BookmarkRepository,
  private val observableActiveSource: ObservableActiveSource,
  private val refreshPolicy: RefreshPolicy,
  private val settingsRepository: SettingsRepository,
  private val allPostsPager: AllPostsPager,
  private val syncCoordinator: SyncCoordinator,
  private val observableSelectedPost: ObservableSelectedPost,
  private val observableActiveReaderPost: ObservableActiveReaderPost,
  private val audioPlayer: AudioPlayer,
) : ViewModel() {

  val activeReaderPostId: StateFlow<String?> = observableActiveReaderPost.activePostId
  val pendingReaderExitPostIds: StateFlow<Set<String>> =
    observableActiveReaderPost.pendingExitPostIds

  val playbackState: StateFlow<PlaybackState>
    get() = audioPlayer.playbackState

  val hasActiveTrack: StateFlow<Boolean> =
    audioPlayer.playbackState
      .map { it.playingPostId != null }
      .distinctUntilChanged()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

  fun togglePlayback() {
    if (audioPlayer.playbackState.value.isPlaying) {
      pauseAudio()
    } else {
      resumeAudio()
    }
  }

  fun pauseAudio() {
    audioPlayer.pause()
  }

  fun resumeAudio() {
    audioPlayer.resume()
  }

  fun stopPlayback() {
    audioPlayer.stop()
  }

  fun seekAudio(position: Long) {
    audioPlayer.seekTo(position)
  }

  fun seekForward() {
    val playback = audioPlayer.playbackState.value
    val target =
      (playback.currentPosition + state.value.audioSeekForwardDuration.millis).let { position ->
        if (playback.duration > 0L) position.coerceAtMost(playback.duration) else position
      }
    audioPlayer.seekTo(target)
  }

  fun seekBackward() {
    val target =
      (audioPlayer.playbackState.value.currentPosition -
          state.value.audioSeekBackwardDuration.millis)
        .coerceAtLeast(0L)
    audioPlayer.seekTo(target)
  }

  fun setPlaybackSpeed(speed: Float) {
    audioPlayer.setPlaybackSpeed(speed)
  }

  fun setSleepTimer(option: SleepTimerOption) {
    audioPlayer.setSleepTimer(option)
  }

  fun adjustSleepTimer(deltaMillis: Long) {
    audioPlayer.adjustSleepTimer(deltaMillis)
  }

  fun onScrollStateChanged(isScrolling: Boolean) {
    scrollReadPostsBuffer.setScrolling(isScrolling)
  }

  private val defaultState = HomeState.default()
  val state: StateFlow<HomeState>
    field = MutableStateFlow(defaultState)

  private val _effects = Channel<HomeEffect>(Channel.BUFFERED)
  val effects: Flow<HomeEffect> = _effects.receiveAsFlow()

  val openPost: SharedFlow<Pair<Int, ResolvedPost>>
    field = MutableSharedFlow<Pair<Int, ResolvedPost>>()

  private val scrollReadPostsBuffer =
    ScrollReadPostsBuffer(
      scope = viewModelScope,
      flushInterval = SCROLL_MARK_READ_FLUSH_INTERVAL,
      markAsReadOnProvider = { settingsRepository.markAsReadOn.first() },
      markPostsAsRead = { postIds ->
        postRepository.markPostsAsReadOnScroll(
          postIds = postIds,
          pinInUnreadSession = settingsRepository.postsType.first() == PostsType.UNREAD,
        )
      },
    )

  private val isFeaturedSectionVisible = MutableStateFlow(true)
  private val lastConsumedHandoffToken = MutableStateFlow(0L)
  private var lastFeedQueryKey: HomeFeedQueryKey? = null

  private val postReadCoordinator =
    HomePostReadCoordinator(
      scope = viewModelScope,
      postRepository = postRepository,
      syncCoordinator = syncCoordinator,
      observableActiveReaderPost = observableActiveReaderPost,
      scrollReadPostsBuffer = scrollReadPostsBuffer,
      effects = _effects,
      stateProvider = { state.value },
      effectiveFeaturedPostsProvider = ::effectiveFeaturedPosts,
    )

  private val postPositionResolver =
    HomePostPositionResolver(
      postRepository = postRepository,
      observableActiveReaderPost = observableActiveReaderPost,
      stateProvider = { state.value },
      effectiveFeaturedPostsProvider = ::effectiveFeaturedPosts,
      exitingPostIdsProvider = { postReadCoordinator.exitingPostIds.value },
    )

  init {
    init()
  }

  fun dispatch(event: HomeEvent) {
    when (event) {
      HomeEvent.OnSwipeToRefresh -> refreshContent()
      is HomeEvent.FeedsSheetStateChanged -> feedsSheetStateChanged(event.feedsSheetState)
      HomeEvent.OnHomeSelected -> onHomeSelected()
      is HomeEvent.OnPostBookmarkClick -> onPostBookmarkClicked(event.post)
      is HomeEvent.OnPostSourceClicked -> postSourceClicked(event.feedId)
      is HomeEvent.OnPostsTypeChanged -> onPostsTypeChanged(event.postsType)
      is HomeEvent.UpdatePostReadStatus ->
        postReadCoordinator.updatePostReadStatus(event.postId, event.updatedReadStatus)
      is HomeEvent.MarkPostsAsRead -> postReadCoordinator.markPostsAsRead(event.source)
      is HomeEvent.MarkPostsAsReadByIds -> markPostsAsReadByIds(event.postIds)
      is HomeEvent.MarkPostsAboveAsRead ->
        postReadCoordinator.markRelativePostsAsRead(
          post = event.post,
          markAbove = true,
          visiblePostIds = event.visiblePostIdsAbove,
          hasOffscreenPostsAbove = event.hasOffscreenPostsAbove,
        )
      is HomeEvent.MarkPostsBelowAsRead ->
        postReadCoordinator.markRelativePostsAsRead(
          post = event.post,
          markAbove = false,
          visiblePostIds = event.visiblePostIdsBelow,
          hasOffscreenPostsAbove = false,
        )
      is HomeEvent.FinishPostExits -> postReadCoordinator.finishPostExits(event.postIds)
      is HomeEvent.StartReaderPostExits ->
        postReadCoordinator.startReaderPostExits(event.visiblePostIds, event.allPendingPostIds)
      is HomeEvent.UndoMarkPostsAsRead -> postReadCoordinator.undoMarkPostsAsRead(event.posts)
      is HomeEvent.MarkFeaturedPostsAsRead -> markFeaturedPostAsRead(event.postId)
      is HomeEvent.OnVisiblePostsChanged ->
        onVisiblePostsChanged(
          event.visiblePosts,
          event.firstVisibleItemIndex,
          event.isProgrammaticScroll,
        )
      is HomeEvent.SyncVisiblePosts -> scrollReadPostsBuffer.syncVisiblePosts(event.visiblePosts)
      is HomeEvent.ChangeHomeViewMode -> changeHomeViewMode(event.homeViewMode)
      is HomeEvent.SaveScrollAnchor -> saveScrollAnchor(event.anchor)
      is HomeEvent.RestorePersistedScrollAnchor -> restorePersistedScrollAnchor(event.anchor)
      is HomeEvent.ConsumeReaderHandoff -> consumeReaderHandoff(event.token)
      HomeEvent.OnScreenStopped -> onScreenStopped()
      is HomeEvent.UpdateFeaturedSectionVisibility -> updateFeaturedSectionVisibility(event.visible)
      HomeEvent.LoadNewArticlesClick -> loadNewArticles()
      is HomeEvent.OnPostsSortFilterApplied -> onPostsSortFilterApplied(event)
      is HomeEvent.ShowPostsSortFilter -> showPostsSortFilter(event.show)
      is HomeEvent.OnBalanceFeedsByWebsiteChanged ->
        viewModelScope.launch { settingsRepository.toggleBalanceFeedsByWebsite(event.value) }
      is HomeEvent.OnPostClicked -> onPostClicked(event.post)
      is HomeEvent.UpdateAudioSeekForwardDuration -> updateAudioSeekForwardDuration(event.duration)
      is HomeEvent.UpdateAudioSeekBackwardDuration ->
        updateAudioSeekBackwardDuration(event.duration)
    }
  }

  private fun updateAudioSeekForwardDuration(duration: AudioSeekDuration) {
    state.update { it.copy(audioSeekForwardDuration = duration) }
    viewModelScope.launch { settingsRepository.updateAudioSeekForwardDuration(duration) }
  }

  private fun updateAudioSeekBackwardDuration(duration: AudioSeekDuration) {
    state.update { it.copy(audioSeekBackwardDuration = duration) }
    viewModelScope.launch { settingsRepository.updateAudioSeekBackwardDuration(duration) }
  }

  suspend fun resolveAnchorHomeIndex(postId: String, fallbackIndex: Int): Int {
    return postPositionResolver.calculateHomeIndex(postId, fallbackIndex)
  }

  private fun saveScrollAnchor(anchor: HomeScrollAnchor) {
    state.update { it.copy(scrollAnchor = anchor, hasSavedScrollAnchor = true) }
  }

  private fun restorePersistedScrollAnchor(anchor: HomeScrollAnchor) {
    state.update { current ->
      if (current.hasSavedScrollAnchor) {
        current
      } else {
        current.copy(scrollAnchor = anchor, hasSavedScrollAnchor = true)
      }
    }
  }

  private fun consumeReaderHandoff(token: Long) {
    lastConsumedHandoffToken.update { maxOf(it, token) }
    state.update { current ->
      if (current.pendingReaderHandoff?.token == token) {
        current.copy(pendingReaderHandoff = null)
      } else {
        current
      }
    }
  }

  private fun updateFeaturedSectionVisibility(visible: Boolean) {
    isFeaturedSectionVisible.value = visible
  }

  private fun effectiveFeaturedPosts() =
    if (isFeaturedSectionVisible.value) {
      state.value.featuredPosts.value
    } else {
      persistentListOf()
    }

  private fun onScreenStopped() {
    scrollReadPostsBuffer.flushAsync()
  }

  private fun onVisiblePostsChanged(
    visiblePosts: Map<String, Int>,
    firstVisibleItemIndex: Int,
    isProgrammaticScroll: Boolean,
  ) {
    scrollReadPostsBuffer.onVisiblePostsChanged(
      visiblePosts = visiblePosts,
      firstVisibleItemIndex = firstVisibleItemIndex,
      isProgrammaticScroll = isProgrammaticScroll,
    )
  }

  private fun markPostsAsReadByIds(postIds: Set<String>) {
    scrollReadPostsBuffer.enqueue(postIds)
  }

  private fun onPostClicked(post: ResolvedPost) {
    viewModelScope.launch {
      scrollReadPostsBuffer.flush()
      val position = postPositionResolver.resolveClickedPostPosition(post)
      if (position != null) {
        openPost.emit(position to post)
      }
    }
  }

  private fun showPostsSortFilter(show: Boolean) {
    state.update { it.copy(showPostsSortFilter = show) }
  }

  private fun onPostsSortFilterApplied(event: HomeEvent.OnPostsSortFilterApplied) {
    viewModelScope.launch {
      settingsRepository.updatePostsType(event.postsType)
      settingsRepository.updatePostsSortOrder(event.postsSortOrder)
    }
  }

  private fun init() {
    val activeSourceFlow = observableActiveSource.activeSource
    val postsTypeFlow = settingsRepository.postsType
    // Posts opened in the reader this session (plus posts currently exiting) stay in the
    // unread-filtered list instead of vanishing the instant they're marked read, so a
    // split-layout reader doesn't yank the article out and exiting rows can collapse smoothly.
    val sessionPostIds = {
      (observableActiveReaderPost.allPinnedPostIds() + postReadCoordinator.exitingPostIds.value)
        .toList()
    }
    val allPostsPagingData =
      allPostsPager
        .allPostsPagingData(
          sessionPostIds = sessionPostIds,
          invalidateEvents = postReadCoordinator.pagingInvalidations,
        )
        .cachedIn(viewModelScope)
    val feedPostsPagingData =
      allPostsPager
        .nonFeaturedPostsPagingData(
          sessionPostIds = sessionPostIds,
          invalidateEvents = postReadCoordinator.pagingInvalidations,
        )
        .cachedIn(viewModelScope)

    postReadCoordinator.exitingPostIds
      .onEach { ids -> state.update { it.copy(exitingPostIds = ids.toPersistentSet()) } }
      .launchIn(viewModelScope)

    // Hot flow: keeps a single shared DB subscription so UI re-collection and the
    // `.first()` reads in calculateHomeIndex/onScreenStopped don't re-run the query.
    // Started lazily (not WhileSubscribed) so the value stays fresh while the reader
    // screen is on top of home; calculateHomeIndex depends on it to map indices.
    val featuredPosts =
      combine(settingsRepository.showFeaturedSection, settingsRepository.homeViewMode) {
          showFeaturedSection,
          homeViewMode ->
          showFeaturedSection && homeViewMode != HomeViewMode.Expanded
        }
        .distinctUntilChanged()
        .flatMapLatest { showFeatured ->
          if (showFeatured) {
            allPostsPager.featuredPosts(
              combine(
                observableActiveReaderPost.openedPostIds,
                observableActiveReaderPost.pendingExitPostIds,
                postReadCoordinator.exitingPostIds,
              ) { opened, pending, exiting ->
                (opened + pending + exiting).toList()
              }
            )
          } else {
            flowOf(persistentListOf())
          }
        }
        .stateIn(
          scope = viewModelScope,
          started = SharingStarted.Lazily,
          initialValue = persistentListOf(),
        )

    state.update {
      it.copy(
        allPosts = allPostsPagingData,
        feedPosts = feedPostsPagingData,
        featuredPosts = featuredPosts,
      )
    }

    combine(
        observableSelectedPost.selectedPost,
        lastConsumedHandoffToken,
        isFeaturedSectionVisible,
      ) { selectedPost, consumedToken, featuredVisible ->
        selectedPost.takeIf { it != null && it.id != null && it.token > consumedToken } to
          featuredVisible
      }
      .distinctUntilChanged()
      .mapLatest { (selectedPost, _) ->
        val postId = selectedPost?.id ?: return@mapLatest null
        val homeIndex = postPositionResolver.calculateHomeIndex(postId, selectedPost.index)
        ReaderScrollHandoff(token = selectedPost.token, postId = postId, homeIndex = homeIndex)
      }
      .distinctUntilChanged()
      .onEach { handoff -> state.update { it.copy(pendingReaderHandoff = handoff) } }
      .launchIn(viewModelScope)

    syncCoordinator.syncState
      .onEach { syncState -> state.update { it.copy(syncState = syncState) } }
      .launchIn(viewModelScope)

    feedRepository
      .hasFeeds()
      .distinctUntilChanged()
      .onEach { hasFeeds -> state.update { it.copy(hasFeeds = hasFeeds) } }
      .launchIn(viewModelScope)

    settingsRepository.confirmMarkAllAsRead
      .distinctUntilChanged()
      .onEach { confirm -> state.update { it.copy(confirmMarkAllAsRead = confirm) } }
      .launchIn(viewModelScope)

    settingsRepository.balanceFeedsByWebsite
      .onEach { value -> state.update { it.copy(balanceFeedsByWebsite = value) } }
      .launchIn(viewModelScope)

    combine(
        settingsRepository.audioSeekForwardDuration,
        settingsRepository.audioSeekBackwardDuration,
      ) { forwardDuration, backwardDuration ->
        forwardDuration to backwardDuration
      }
      .onEach { (forwardDuration, backwardDuration) ->
        state.update {
          it.copy(
            audioSeekForwardDuration = forwardDuration,
            audioSeekBackwardDuration = backwardDuration,
          )
        }
      }
      .launchIn(viewModelScope)

    combine(
        combine(
          combine(activeSourceFlow, postsTypeFlow, settingsRepository.postsSortOrder, ::Triple),
          combine(
            settingsRepository.homeViewMode,
            settingsRepository.showFeaturedSection,
            settingsRepository.themeVariant,
            settingsRepository.showPinnedSources,
            settingsRepository.markAsReadOn,
            ::HomeSelectionFiltersCombined,
          ),
        ) { group1, combined ->
          HomeSelectionFilters(
            activeSource = group1.first,
            postsType = group1.second,
            postsSortOrder = group1.third,
            homeViewMode = combined.homeViewMode,
            showFeaturedSection = combined.showFeaturedSection,
            themeVariant = combined.themeVariant,
            showPinnedSources = combined.showPinnedSources,
            markAsReadOn = combined.markAsReadOn,
          )
        },
        combine(
          allPostsPager.hasUnreadPosts,
          allPostsPager.unreadSinceLastSync,
          refreshPolicy.lastRefreshedAtFlow,
          ::HomeUnreadStatus,
        ),
      ) { selectionFilters, unreadStatus ->
        val newQueryKey =
          HomeFeedQueryKey(
            activeSourceId = selectionFilters.activeSource?.id,
            postsType = selectionFilters.postsType,
            postsSortOrder = selectionFilters.postsSortOrder,
          )
        val shouldResetScroll = lastFeedQueryKey != null && lastFeedQueryKey != newQueryKey
        lastFeedQueryKey = newQueryKey
        if (shouldResetScroll) {
          observableSelectedPost.selectedPost.value?.token?.let { latestToken ->
            lastConsumedHandoffToken.update { maxOf(it, latestToken) }
          }
        }
        val previousState = state.value
        val structureChanged =
          previousState.activeSource?.id != selectionFilters.activeSource?.id ||
            previousState.postsType != selectionFilters.postsType ||
            previousState.postsSortOrder != selectionFilters.postsSortOrder ||
            previousState.homeViewMode != selectionFilters.homeViewMode
        if (structureChanged) {
          postReadCoordinator.clearAllExits()
        }
        state.update {
          it.copy(
            activeSource = selectionFilters.activeSource,
            postsType = selectionFilters.postsType,
            postsSortOrder = selectionFilters.postsSortOrder,
            homeViewMode = selectionFilters.homeViewMode,
            showFeaturedSection = selectionFilters.showFeaturedSection,
            themeVariant = selectionFilters.themeVariant,
            showPinnedSources = selectionFilters.showPinnedSources,
            markAsReadOn = selectionFilters.markAsReadOn,
            hasUnreadPosts = unreadStatus.hasUnreadPosts,
            unreadSinceLastSync = unreadStatus.unreadSinceLastSync,
            lastRefreshedAt = unreadStatus.lastRefreshedAt,
            hasLoadedFeedQuery = true,
            scrollAnchor = if (shouldResetScroll) HomeScrollAnchor.AtTop else it.scrollAnchor,
            hasSavedScrollAnchor = if (shouldResetScroll) true else it.hasSavedScrollAnchor,
            pendingReaderHandoff = if (shouldResetScroll) null else it.pendingReaderHandoff,
            scrollResetVersion =
              if (shouldResetScroll) it.scrollResetVersion + 1 else it.scrollResetVersion,
          )
        }
      }
      .launchIn(viewModelScope)
  }

  private fun loadNewArticles() {
    viewModelScope.launch {
      scrollReadPostsBuffer.flush()
      scrollReadPostsBuffer.syncVisiblePosts(emptyMap())
      postReadCoordinator.clearAllExits()
      postRepository.clearUnreadSessionPosts()
      state.update { it.copy(unreadSinceLastSync = null) }
      refreshPolicy.updateLastRefreshedAt()
      _effects.send(HomeEffect.RequestInAppRating)
    }
  }

  private fun changeHomeViewMode(homeViewMode: HomeViewMode) {
    viewModelScope.launch { settingsRepository.updateHomeViewMode(homeViewMode) }
  }

  private fun markFeaturedPostAsRead(postId: String) {
    scrollReadPostsBuffer.enqueue(postId)
  }

  private fun onPostsTypeChanged(postsType: PostsType) {
    viewModelScope.launch { settingsRepository.updatePostsType(postsType) }
  }

  private fun postSourceClicked(feedId: String) {
    viewModelScope.launch {
      val feed = feedRepository.feedWithUnreadCountBlocking(feedId)
      observableActiveSource.changeActiveSource(feed)
    }
  }

  private fun onPostBookmarkClicked(post: ResolvedPost) {
    viewModelScope.launch {
      bookmarkRepository.updateBookmarkStatus(bookmarked = !post.bookmarked, id = post.id)
    }
  }

  private fun feedsSheetStateChanged(feedsSheetState: SheetValue) {
    state.update { it.copy(feedsSheetState = feedsSheetState) }
  }

  private fun onHomeSelected() {
    viewModelScope.launch {
      observableActiveSource.clearSelection()
      observableSelectedPost.clear()
    }
  }

  private fun refreshContent() {
    viewModelScope.launch {
      scrollReadPostsBuffer.flush()
      scrollReadPostsBuffer.syncVisiblePosts(emptyMap())
      postReadCoordinator.clearAllExits()
      postRepository.clearUnreadSessionPosts()
      if (state.value.unreadSinceLastSync?.hasNewArticles == true) {
        state.update { it.copy(unreadSinceLastSync = null) }
        refreshPolicy.updateLastRefreshedAt()
        _effects.send(HomeEffect.RequestInAppRating)
      }
      when (val selectedSource = state.value.activeSource) {
        is FeedGroup -> syncCoordinator.triggerPull(selectedSource.feedIds)
        is Feed -> syncCoordinator.triggerPull(selectedSource.id)
        else -> syncCoordinator.triggerPull(isManual = true)
      }
    }
  }

  private companion object {
    val SCROLL_MARK_READ_FLUSH_INTERVAL = 300.milliseconds
  }
}

private data class HomeSelectionFiltersCombined(
  val homeViewMode: HomeViewMode,
  val showFeaturedSection: Boolean,
  val themeVariant: ThemeVariant,
  val showPinnedSources: Boolean,
  val markAsReadOn: MarkAsReadOn,
)

private data class HomeSelectionFilters(
  val activeSource: Source?,
  val postsType: PostsType,
  val postsSortOrder: PostsSortOrder,
  val homeViewMode: HomeViewMode,
  val showFeaturedSection: Boolean,
  val themeVariant: ThemeVariant,
  val showPinnedSources: Boolean,
  val markAsReadOn: MarkAsReadOn,
)

private data class HomeUnreadStatus(
  val hasUnreadPosts: Boolean,
  val unreadSinceLastSync: UnreadSinceLastSync?,
  val lastRefreshedAt: LocalDateTime?,
)
