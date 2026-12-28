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
import dev.sasikanth.rss.reader.data.repository.HomeViewMode
import dev.sasikanth.rss.reader.data.repository.MarkAsReadOn
import dev.sasikanth.rss.reader.data.repository.ObservableActiveReaderPost
import dev.sasikanth.rss.reader.data.repository.ObservableActiveSource
import dev.sasikanth.rss.reader.data.repository.ObservableSelectedPost
import dev.sasikanth.rss.reader.data.repository.PostKey
import dev.sasikanth.rss.reader.data.repository.RssRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.sync.SyncCoordinator
import dev.sasikanth.rss.reader.data.utils.PostsFilterUtils
import dev.sasikanth.rss.reader.home.ui.HomeFeedQueryKey
import dev.sasikanth.rss.reader.home.ui.HomeScrollAnchor
import dev.sasikanth.rss.reader.home.ui.ReaderScrollHandoff
import dev.sasikanth.rss.reader.media.AudioPlayer
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.SleepTimerOption
import dev.sasikanth.rss.reader.posts.AllPostsPager
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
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
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import me.tatarka.inject.annotations.Inject

@Stable
@Inject
class HomeViewModel(
  private val rssRepository: RssRepository,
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

  private val markRelativeMutex = Mutex()

  val openPost: SharedFlow<Pair<Int, ResolvedPost>>
    field = MutableSharedFlow<Pair<Int, ResolvedPost>>()

  private val scrollReadPostsBuffer =
    ScrollReadPostsBuffer(
      scope = viewModelScope,
      flushInterval = SCROLL_MARK_READ_FLUSH_INTERVAL,
      markAsReadOnProvider = { settingsRepository.markAsReadOn.first() },
      markPostsAsRead = { postIds ->
        rssRepository.markPostsAsReadOnScroll(
          postIds = postIds,
          pinInUnreadSession = settingsRepository.postsType.first() == PostsType.UNREAD,
        )
      },
    )

  private val isFeaturedSectionVisible = MutableStateFlow(true)
  private val lastConsumedHandoffToken = MutableStateFlow(0L)
  private var lastFeedQueryKey: HomeFeedQueryKey? = null
  private val exitingPostIdsFlow = MutableStateFlow<Set<String>>(emptySet())
  private val exitingPostTimeouts = mutableMapOf<String, Job>()
  private val pagingInvalidations = MutableSharedFlow<Unit>(extraBufferCapacity = 32)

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
        updatePostReadStatus(event.postId, event.updatedReadStatus)
      is HomeEvent.MarkPostsAsRead -> markPostsAsRead(event.source)
      is HomeEvent.MarkPostsAsReadByIds -> markPostsAsReadByIds(event.postIds)
      is HomeEvent.MarkPostsAboveAsRead ->
        markRelativePostsAsRead(
          post = event.post,
          markAbove = true,
          visiblePostIds = event.visiblePostIdsAbove,
          hasOffscreenPostsAbove = event.hasOffscreenPostsAbove,
        )
      is HomeEvent.MarkPostsBelowAsRead ->
        markRelativePostsAsRead(
          post = event.post,
          markAbove = false,
          visiblePostIds = event.visiblePostIdsBelow,
          hasOffscreenPostsAbove = false,
        )
      is HomeEvent.FinishPostExits -> finishPostExits(event.postIds)
      is HomeEvent.StartReaderPostExits ->
        startReaderPostExits(event.visiblePostIds, event.allPendingPostIds)
      is HomeEvent.UndoMarkPostsAsRead -> undoMarkPostsAsRead(event.posts)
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
    return calculateHomeIndex(postId, fallbackIndex)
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

      val postsAfter = postsThresholdTime(state.value.postsType)
      val activeSourceIds = activeSourceIds(state.value.activeSource)
      val unreadOnly = PostsFilterUtils.shouldGetUnreadPostsOnly(state.value.postsType)
      val postsUpperBound =
        state.value.lastRefreshedAt?.toInstant(TimeZone.currentSystemDefault())
          ?: Clock.System.now()

      val position =
        rssRepository.postPosition(
          postId = post.id,
          sourceId = post.sourceId,
          activeSourceIds = activeSourceIds,
          postsSortOrder = state.value.postsSortOrder,
          unreadOnly = unreadOnly,
          after = postsAfter,
          postsUpperBound = postsUpperBound,
          sessionPostIds = observableActiveReaderPost.openedPostIds.value.toList(),
        )

      if (position != null) {
        openPost.emit(position to post)
      }
    }
  }

  private fun activeSourceIds(activeSource: Source?) =
    when (activeSource) {
      is Feed -> listOf(activeSource.id)
      is FeedGroup -> activeSource.feedIds
      else -> emptyList()
    }

  private suspend fun calculateHomeIndex(postId: String, index: Int): Int {
    val featuredPosts = effectiveFeaturedPosts()
    val postsAfter = postsThresholdTime(state.value.postsType)
    val activeSourceIds = activeSourceIds(state.value.activeSource)
    val unreadOnly = PostsFilterUtils.shouldGetUnreadPostsOnly(state.value.postsType)
    val lastRefreshedAt =
      state.value.lastRefreshedAt?.toInstant(TimeZone.currentSystemDefault()) ?: Clock.System.now()

    val sessionPostIds =
      (observableActiveReaderPost.allPinnedPostIds() + exitingPostIdsFlow.value).toList()

    if (featuredPosts.isEmpty()) {
      return rssRepository.postPosition(
        postId = postId,
        activeSourceIds = activeSourceIds,
        postsSortOrder = state.value.postsSortOrder,
        unreadOnly = unreadOnly,
        after = postsAfter,
        postsUpperBound = lastRefreshedAt,
        sessionPostIds = sessionPostIds,
      ) ?: index
    }

    val featuredPostIndex = featuredPosts.indexOfFirst { it.resolvedPost.id == postId }
    if (featuredPostIndex != -1) {
      return featuredPostIndex
    }

    val featuredPostsAfter = lastRefreshedAt.minus(24.hours)

    if (unreadOnly == true) {
      val featuredWithSelectedPost =
        rssRepository.featuredPostsBlocking(
          activeSourceIds = activeSourceIds,
          postsSortOrder = state.value.postsSortOrder,
          unreadOnly = unreadOnly,
          after = postsAfter,
          featuredPostsAfter = featuredPostsAfter,
          postsUpperBound = lastRefreshedAt,
          sessionPostIds = listOf(postId),
        )
      val previousFeaturedIndex = featuredWithSelectedPost.indexOfFirst { it.id == postId }
      if (previousFeaturedIndex != -1) {
        return previousFeaturedIndex.coerceAtMost(featuredPosts.lastIndex)
      }
    }

    val position =
      rssRepository.nonFeaturedPostPosition(
        postId = postId,
        activeSourceIds = activeSourceIds,
        postsSortOrder = state.value.postsSortOrder,
        unreadOnly = unreadOnly,
        after = postsAfter,
        featuredPostsAfter = featuredPostsAfter,
        postsUpperBound = lastRefreshedAt,
        sessionPostIds = sessionPostIds,
      )

    return if (position != null) {
      position + featuredPosts.size
    } else {
      index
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
      (observableActiveReaderPost.allPinnedPostIds() + exitingPostIdsFlow.value).toList()
    }
    val allPostsPagingData =
      allPostsPager
        .allPostsPagingData(sessionPostIds = sessionPostIds, invalidateEvents = pagingInvalidations)
        .cachedIn(viewModelScope)
    val feedPostsPagingData =
      allPostsPager
        .nonFeaturedPostsPagingData(
          sessionPostIds = sessionPostIds,
          invalidateEvents = pagingInvalidations,
        )
        .cachedIn(viewModelScope)

    exitingPostIdsFlow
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
                exitingPostIdsFlow,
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
        val homeIndex = calculateHomeIndex(postId, selectedPost.index)
        ReaderScrollHandoff(token = selectedPost.token, postId = postId, homeIndex = homeIndex)
      }
      .distinctUntilChanged()
      .onEach { handoff -> state.update { it.copy(pendingReaderHandoff = handoff) } }
      .launchIn(viewModelScope)

    syncCoordinator.syncState
      .onEach { syncState -> state.update { it.copy(syncState = syncState) } }
      .launchIn(viewModelScope)

    rssRepository
      .hasFeeds()
      .distinctUntilChanged()
      .onEach { hasFeeds -> state.update { it.copy(hasFeeds = hasFeeds) } }
      .launchIn(viewModelScope)

    settingsRepository.confirmMarkAllAsRead
      .distinctUntilChanged()
      .onEach { confirm -> state.update { it.copy(confirmMarkAllAsRead = confirm) } }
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
          clearExitingPostTimeouts()
          exitingPostIdsFlow.value = emptySet()
          observableActiveReaderPost.clearPendingExitPostIds()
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
      clearExitingPostTimeouts()
      exitingPostIdsFlow.value = emptySet()
      observableActiveReaderPost.clearPendingExitPostIds()
      rssRepository.clearUnreadSessionPosts()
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

  private fun markPostsAsRead(source: Source?) {
    viewModelScope.launch {
      val shouldAnimateBulkExit = state.value.postsType == PostsType.UNREAD
      if (shouldAnimateBulkExit) {
        observableActiveReaderPost.unpinAllOpenedPosts()
        _effects.send(HomeEffect.SyncReaderOnPostExit.CloseReader)
        _effects.send(HomeEffect.AnimateBulkListExit)
        delay(120.milliseconds)
      }
      clearExitingPostTimeouts()
      exitingPostIdsFlow.value = emptySet()
      observableActiveReaderPost.clearPendingExitPostIds()

      val postsAfter = postsThresholdTime(state.value.postsType)

      when (source) {
        is Feed -> {
          rssRepository.markPostsInFeedAsRead(feedIds = listOf(source.id), postsAfter = postsAfter)
        }
        is FeedGroup -> {
          rssRepository.markPostsInFeedAsRead(feedIds = source.feedIds, postsAfter = postsAfter)
        }
        null -> {
          rssRepository.markPostsAsRead(postsAfter = postsAfter)
        }
      }
      syncCoordinator.triggerPushOnBackground()
    }
  }

  private fun markRelativePostsAsRead(
    post: ResolvedPost,
    markAbove: Boolean,
    visiblePostIds: List<String> = emptyList(),
    hasOffscreenPostsAbove: Boolean = true,
  ) {
    viewModelScope.launch {
      if (!markRelativeMutex.tryLock()) return@launch
      try {
        scrollReadPostsBuffer.flush()

        val currentState = state.value
        val activeSource = currentState.activeSource
        if (activeSource is FeedGroup && activeSource.feedIds.isEmpty()) return@launch

        val isUnreadFilter = currentState.postsType == PostsType.UNREAD
        val useVisibleBatchCollapse =
          isUnreadFilter && visiblePostIds.isNotEmpty() && (!markAbove || !hasOffscreenPostsAbove)
        if (useVisibleBatchCollapse) {
          startExitingPosts(visiblePostIds)
          _effects.send(
            HomeEffect.AnimatePostExits(orderedPostIds = visiblePostIds, playReadBeat = true)
          )
        } else if (isUnreadFilter && markAbove) {
          _effects.send(HomeEffect.AnimateBulkListExit)
          delay(120.milliseconds)
        }

        val activeSourceIds = activeSourceIds(activeSource)
        val postsAfter = postsThresholdTime(currentState.postsType, currentState.lastRefreshedAt)
        val postsUpperBound =
          currentState.lastRefreshedAt?.toInstant(TimeZone.currentSystemDefault())
            ?: Clock.System.now()
        val featuredPosts =
          effectiveFeaturedPosts().map {
            PostKey(id = it.resolvedPost.id, sourceId = it.resolvedPost.sourceId)
          }

        val markedPosts =
          if (markAbove) {
            rssRepository.markPostsAboveAsRead(
              postId = post.id,
              postSourceId = post.sourceId,
              postDate = post.date,
              postCreatedAt = post.createdAt,
              activeSourceIds = activeSourceIds,
              postsSortOrder = currentState.postsSortOrder,
              postsAfter = postsAfter,
              postsUpperBound = postsUpperBound,
              featuredPosts = featuredPosts,
            )
          } else {
            rssRepository.markPostsBelowAsRead(
              postId = post.id,
              postSourceId = post.sourceId,
              postDate = post.date,
              postCreatedAt = post.createdAt,
              activeSourceIds = activeSourceIds,
              postsSortOrder = currentState.postsSortOrder,
              postsAfter = postsAfter,
              postsUpperBound = postsUpperBound,
              featuredPosts = featuredPosts,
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
            _effects.send(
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
          _effects.send(
            HomeEffect.ShowMarkAsReadUndoSnackbar(
              markedPosts = markedPosts,
              scrollToAnchor = scrollToAnchor,
            )
          )
        } else if (useVisibleBatchCollapse && pinnedVisibleIds.isEmpty()) {
          val batchSet = visiblePostIds.toSet()
          clearExitingPostTimeouts(batchSet)
          exitingPostIdsFlow.update { it - batchSet }
          _effects.send(HomeEffect.CancelPostExits(batchSet))
        }
      } finally {
        markRelativeMutex.unlock()
      }
    }
  }

  private fun undoMarkPostsAsRead(posts: Set<PostKey>) {
    if (posts.isEmpty()) return

    val restoredIds = posts.map { it.id }.toSet()
    clearExitingPostTimeouts(restoredIds)
    exitingPostIdsFlow.update { it - restoredIds }
    observableActiveReaderPost.removeOpenedPosts(restoredIds)
    _effects.trySend(HomeEffect.CancelPostExits(restoredIds))

    viewModelScope.launch {
      markRelativeMutex.withLock {
        rssRepository.updatePostReadStatusByKeys(posts = posts, read = false)
        syncCoordinator.triggerPushOnBackground()
      }
    }
  }

  private fun updatePostReadStatus(postId: String, updatedReadStatus: Boolean) {
    val isUnreadFilter = state.value.postsType == PostsType.UNREAD
    if (updatedReadStatus && isUnreadFilter) {
      val exitedSet = setOf(postId)
      observableActiveReaderPost.unpinPosts(exitedSet)
      startExitingPosts(listOf(postId))
      _effects.trySend(
        HomeEffect.AnimatePostExits(orderedPostIds = listOf(postId), playReadBeat = true)
      )
      if (observableActiveReaderPost.activePostId.value == postId) {
        _effects.trySend(
          HomeEffect.SyncReaderOnPostExit.AdvanceIfActiveExited(exitedPostIds = exitedSet)
        )
      }
    } else if (!updatedReadStatus) {
      clearExitingPostTimeouts(listOf(postId))
      exitingPostIdsFlow.update { it - postId }
      observableActiveReaderPost.removeOpenedPosts(setOf(postId))
      _effects.trySend(HomeEffect.CancelPostExits(setOf(postId)))
    }
    viewModelScope.launch {
      rssRepository.updatePostReadStatus(read = updatedReadStatus, id = postId)
    }
  }

  private fun startReaderPostExits(visiblePostIds: Set<String>, allPendingPostIds: Set<String>) {
    if (allPendingPostIds.isEmpty()) return
    if (visiblePostIds.isNotEmpty()) {
      startExitingPosts(visiblePostIds)
    }
    observableActiveReaderPost.consumePendingExitPostIds(allPendingPostIds)
    if (visiblePostIds.isNotEmpty()) {
      _effects.trySend(
        HomeEffect.AnimatePostExits(orderedPostIds = visiblePostIds.toList(), playReadBeat = false)
      )
    }
    if ((allPendingPostIds - visiblePostIds).isNotEmpty()) {
      pagingInvalidations.tryEmit(Unit)
    }
  }

  private fun finishPostExits(postIds: Set<String>) {
    if (postIds.isEmpty()) return
    clearExitingPostTimeouts(postIds)
    exitingPostIdsFlow.update { it - postIds }
    observableActiveReaderPost.consumePendingExitPostIds(postIds)
    pagingInvalidations.tryEmit(Unit)
  }

  private fun startExitingPosts(postIds: Collection<String>) {
    if (postIds.isEmpty()) return
    exitingPostIdsFlow.update { it + postIds }
    postIds.forEach { postId ->
      exitingPostTimeouts.remove(postId)?.cancel()
      lateinit var job: Job
      job =
        viewModelScope.launch {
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

  private fun onPostsTypeChanged(postsType: PostsType) {
    viewModelScope.launch { settingsRepository.updatePostsType(postsType) }
  }

  private fun postSourceClicked(feedId: String) {
    viewModelScope.launch {
      val feed = rssRepository.feedBlocking(feedId)
      observableActiveSource.changeActiveSource(feed)
    }
  }

  private fun onPostBookmarkClicked(post: ResolvedPost) {
    viewModelScope.launch {
      rssRepository.updateBookmarkStatus(bookmarked = !post.bookmarked, id = post.id)
    }
  }

  private fun postsThresholdTime(
    postsType: PostsType,
    lastRefreshedAt: LocalDateTime? = state.value.lastRefreshedAt,
  ): Instant {
    return if (lastRefreshedAt != null) {
      PostsFilterUtils.postsThresholdTime(postsType, lastRefreshedAt)
    } else {
      when (postsType) {
        PostsType.ALL,
        PostsType.UNREAD -> Instant.DISTANT_PAST
        else -> Clock.System.now().minus(24.hours)
      }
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
      clearExitingPostTimeouts()
      exitingPostIdsFlow.value = emptySet()
      observableActiveReaderPost.clearPendingExitPostIds()
      rssRepository.clearUnreadSessionPosts()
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
    val EXITING_POST_SAFETY_TIMEOUT_MS = 2_000.milliseconds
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

internal class ScrollReadPostsBuffer(
  private val scope: CoroutineScope,
  private val flushInterval: Duration,
  private val markAsReadOnProvider: suspend () -> MarkAsReadOn,
  private val markPostsAsRead: suspend (Set<String>) -> Unit,
) {
  private var previousVisibleItems = emptyMap<String, Int>()
  private val pendingPostIds = MutableStateFlow<Set<String>>(emptySet())
  private val flushMutex = Mutex()
  private var scheduledFlushJob: Job? = null
  private var isScrolling = false

  fun setScrolling(scrolling: Boolean) {
    if (isScrolling == scrolling) return
    isScrolling = scrolling
    if (!scrolling && pendingPostIds.value.isNotEmpty()) {
      scheduleFlushIfNeeded()
    }
  }

  fun syncVisiblePosts(visiblePosts: Map<String, Int>) {
    previousVisibleItems = visiblePosts
  }

  fun onVisiblePostsChanged(
    visiblePosts: Map<String, Int>,
    firstVisibleItemIndex: Int,
    isProgrammaticScroll: Boolean = false,
  ) {
    if (isProgrammaticScroll) {
      previousVisibleItems = visiblePosts
      return
    }
    val newlyHiddenIds = previousVisibleItems.keys - visiblePosts.keys
    if (newlyHiddenIds.isNotEmpty()) {
      val itemsHiddenFromTop =
        newlyHiddenIds
          .filter { id ->
            val previousIndex = previousVisibleItems[id]
            previousIndex != null && previousIndex < firstVisibleItemIndex
          }
          .toSet()

      if (itemsHiddenFromTop.isNotEmpty()) {
        enqueue(itemsHiddenFromTop)
      }
    }
    previousVisibleItems = visiblePosts
  }

  fun enqueue(postId: String) {
    enqueue(setOf(postId))
  }

  fun enqueue(postIds: Set<String>) {
    if (postIds.isEmpty()) return
    pendingPostIds.update { it + postIds }
    scheduleFlushIfNeeded()
  }

  private fun scheduleFlushIfNeeded() {
    if (isScrolling) return
    if (pendingPostIds.value.isEmpty()) return
    if (scheduledFlushJob?.isActive == true) return

    lateinit var job: Job
    job =
      scope.launch(start = CoroutineStart.LAZY) {
        try {
          delay(flushInterval)
        } finally {
          if (scheduledFlushJob === job) {
            scheduledFlushJob = null
          }
        }
        flush()
      }
    scheduledFlushJob = job
    job.start()
  }

  fun flushAsync() {
    if (pendingPostIds.value.isNotEmpty() || flushMutex.isLocked) {
      scope.launch { flush() }
    }
  }

  suspend fun flush() {
    scheduledFlushJob?.cancel()
    scheduledFlushJob = null

    flushMutex.withLock {
      val postIds = pendingPostIds.getAndUpdate { emptySet() }
      if (postIds.isEmpty()) return@withLock

      if (markAsReadOnProvider() == MarkAsReadOn.Scroll) {
        markPostsAsRead(postIds)
      }
    }

    if (pendingPostIds.value.isNotEmpty()) {
      scheduleFlushIfNeeded()
    }
  }
}
