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

package dev.sasikanth.rss.reader.reader

import androidx.compose.runtime.Stable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.cachedIn
import dev.sasikanth.rss.reader.billing.BillingHandler
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.core.model.local.MarkdownExportFormat
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.data.export.MarkdownAnnotationsExporter
import dev.sasikanth.rss.reader.data.repository.AnnotationsRepository
import dev.sasikanth.rss.reader.data.repository.AppFont
import dev.sasikanth.rss.reader.data.repository.AudioDownloadRepository
import dev.sasikanth.rss.reader.data.repository.AudioSeekDuration
import dev.sasikanth.rss.reader.data.repository.BookmarkRepository
import dev.sasikanth.rss.reader.data.repository.ObservableActiveReaderPost
import dev.sasikanth.rss.reader.data.repository.ObservableActiveSource
import dev.sasikanth.rss.reader.data.repository.ObservableSelectedPost
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.WidgetDataRepository
import dev.sasikanth.rss.reader.media.AudioPlayer as MediaAudioPlayer
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.SleepTimerOption
import dev.sasikanth.rss.reader.media.tts.ArticleTtsManager
import dev.sasikanth.rss.reader.posts.AllPostsPager
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen.AudioPlayer
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen.Bookmarks
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen.Downloads
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen.Highlights
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen.Home
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen.Search
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen.UnreadWidget
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.tatarka.inject.annotations.Assisted
import me.tatarka.inject.annotations.Inject

@Stable
@Inject
class ReaderViewModel(
  dispatchersProvider: DispatchersProvider,
  private val postRepository: PostRepository,
  private val bookmarkRepository: BookmarkRepository,
  private val audioPlayer: MediaAudioPlayer,
  private val articleTtsManager: ArticleTtsManager,
  private val widgetDataRepository: WidgetDataRepository,
  private val audioDownloadRepository: AudioDownloadRepository,
  private val allPostsPager: AllPostsPager,
  private val settingsRepository: SettingsRepository,
  private val billingHandler: BillingHandler,
  private val observableSelectedPost: ObservableSelectedPost,
  private val observableActiveReaderPost: ObservableActiveReaderPost,
  private val observableActiveSource: ObservableActiveSource,
  private val readerSessionRegistry: ReaderSessionRegistry,
  private val annotationsRepository: AnnotationsRepository,
  val markdownAnnotationsExporter: MarkdownAnnotationsExporter,
  @Assisted private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

  // A reader opened under a previous source must not publish its position, or it would
  // scroll the new source's list to a stale index.
  private val initialActiveSourceId = observableActiveSource.currentActiveSource?.id

  private val canPublishSelectedPost: Boolean
    get() =
      (readerScreenArgs.fromScreen == Home || readerScreenArgs.fromScreen == AudioPlayer) &&
        observableActiveSource.currentActiveSource?.id == initialActiveSourceId

  private val readerScreenArgs = savedStateHandle.get<ReaderScreenArgs>("readerScreenArgs")!!
  private val sessionCoordinator =
    ReaderPostSessionCoordinator(
      sessionScope = viewModelScope,
      exitDispatcher = dispatchersProvider.main,
      initialPostIndex = readerScreenArgs.postIndex,
      initialPostId = readerScreenArgs.postId,
      observableActiveReaderPost = observableActiveReaderPost,
      observableSelectedPost = observableSelectedPost,
      sessionRegistry = readerSessionRegistry,
      canPublishSelectedPost = { canPublishSelectedPost },
      deferMarkReadForInitialPost = readerScreenArgs.isAutoSelected,
    )
  private val coroutineScope: CoroutineScope
    get() = sessionCoordinator.exitScope

  private val _openedPostItems: StateFlow<Set<String>>
    get() = sessionCoordinator.openedPostItems

  private val defaultReaderState =
    ReaderState.default(
        initialPostIndex = readerScreenArgs.postIndex,
        initialPostId = readerScreenArgs.postId,
        fromScreen = readerScreenArgs.fromScreen,
      )
      .copy(
        isArticleTtsSupported = articleTtsManager.isSupported,
        articleTtsModelState = articleTtsManager.modelState.value,
        articleTtsVoices = articleTtsManager.availableVoices,
        articleTtsModelDisplayName = articleTtsManager.modelDisplayName,
        articleTtsEstimatedDownloadBytes = articleTtsManager.estimatedDownloadSizeBytes,
        initialHighlightId = readerScreenArgs.initialHighlightId,
      )
  private val _state = MutableStateFlow(defaultReaderState)
  val state: StateFlow<ReaderState>
    get() = _state

  private val _exitScreen = MutableSharedFlow<Boolean>(replay = 0)
  val exitScreen: SharedFlow<Boolean>
    get() = _exitScreen

  init {
    init()
  }

  val playbackState: StateFlow<PlaybackState>
    get() = audioPlayer.playbackState

  fun pauseAudio() {
    audioPlayer.pause()
    saveAudioProgress()
  }

  fun resumeAudio() {
    audioPlayer.resume()
  }

  fun stopAudio() {
    audioPlayer.stop()
  }

  fun seekAudio(position: Long) {
    audioPlayer.seekTo(position)
    saveAudioProgress(position = position)
  }

  fun seekForward() {
    val playback = audioPlayer.playbackState.value
    val target =
      (playback.currentPosition + _state.value.audioSeekForwardDuration.millis).let { position ->
        if (playback.duration > 0L) position.coerceAtMost(playback.duration) else position
      }
    audioPlayer.seekTo(target)
  }

  fun seekBackward() {
    val target =
      (audioPlayer.playbackState.value.currentPosition -
          _state.value.audioSeekBackwardDuration.millis)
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

  private fun saveAudioProgress(position: Long? = null) {
    val playbackState = audioPlayer.playbackState.value
    if (playbackState.isSpeech) return
    val postId = playbackState.playingPostId ?: return
    val audioProgress = position ?: playbackState.currentPosition
    if (audioProgress <= 0) return

    coroutineScope.launch {
      postRepository.updateAudioProgress(
        postId = postId,
        audioProgress = audioProgress,
        audioDuration = playbackState.duration,
      )
    }
  }

  fun dispatch(event: ReaderEvent) {
    when (event) {
      is ReaderEvent.TogglePostBookmark ->
        togglePostBookmark(event.postId, event.currentBookmarkStatus)
      is ReaderEvent.PostPageChanged -> postPageChange(event.postIndex, event.post)
      is ReaderEvent.ShowPanelContent -> updatePanelContent(event.panelContent)
      is ReaderEvent.CollapsePanel -> updatePanelContent(ReaderPanelContent.Actions)
      is ReaderEvent.UpdateReaderFont -> updateReaderFont(event.font)
      is ReaderEvent.UpdateThemeVariant -> updateThemeVariant(event.themeVariant)
      is ReaderEvent.UpdateFontScaleFactor -> updateFontScaleFactor(event.fontScaleFactor)
      is ReaderEvent.UpdateFontLineHeightFactor ->
        updateFontLineHeightFactor(event.fontLineHeightFactor)
      is ReaderEvent.ToggleFocusReading -> toggleFocusReading(event.enabled)
      ReaderEvent.MarkOpenPaywallDone -> {
        _state.update { it.copy(openPaywall = false) }
      }
      ReaderEvent.OnInitialTransitionSettled -> sessionCoordinator.onInitialTransitionSettled()
      ReaderEvent.OnUserInteracted -> sessionCoordinator.onUserInteracted()
      is ReaderEvent.OnMarkAsUnread -> onMarkAsUnreadAndExit(postId = event.postId)
      is ReaderEvent.TogglePostReadStatus ->
        togglePostReadStatus(postId = event.postId, currentReadStatus = event.currentReadStatus)
      is ReaderEvent.UpdateAudioSeekForwardDuration ->
        updateAudioSeekForwardDuration(event.duration)
      is ReaderEvent.UpdateAudioSeekBackwardDuration ->
        updateAudioSeekBackwardDuration(event.duration)
      ReaderEvent.DownloadArticleTtsModel -> articleTtsManager.downloadModel()
      ReaderEvent.CancelArticleTtsModelDownload -> articleTtsManager.cancelDownload()
      is ReaderEvent.UpdateArticleTtsVoice -> updateArticleTtsVoice(event.voiceId)
      is ReaderEvent.UpdateLastUsedHighlightColor -> updateLastUsedHighlightColor(event.color)
      is ReaderEvent.UpdateMarkdownExportFormat -> updateMarkdownExportFormat(event.format)
    }
  }

  private fun updateLastUsedHighlightColor(color: HighlightColor) {
    _state.update { it.copy(lastUsedHighlightColor = color) }
    viewModelScope.launch { settingsRepository.updateLastUsedHighlightColor(color) }
  }

  private fun updateMarkdownExportFormat(format: MarkdownExportFormat) {
    _state.update { it.copy(markdownExportFormat = format) }
    viewModelScope.launch { settingsRepository.updateMarkdownExportFormat(format) }
  }

  private fun updateArticleTtsVoice(voiceId: Int) {
    _state.update { it.copy(articleTtsVoiceId = voiceId) }
    audioPlayer.setSpeechVoice(voiceId)
    viewModelScope.launch { settingsRepository.updateArticleTtsVoiceId(voiceId) }
  }

  private fun updateAudioSeekForwardDuration(duration: AudioSeekDuration) {
    _state.update { it.copy(audioSeekForwardDuration = duration) }
    viewModelScope.launch { settingsRepository.updateAudioSeekForwardDuration(duration) }
  }

  private fun updateAudioSeekBackwardDuration(duration: AudioSeekDuration) {
    _state.update { it.copy(audioSeekBackwardDuration = duration) }
    viewModelScope.launch { settingsRepository.updateAudioSeekBackwardDuration(duration) }
  }

  private fun togglePostReadStatus(postId: String, currentReadStatus: Boolean) {
    coroutineScope.launch {
      postRepository.updatePostReadStatus(read = !currentReadStatus, id = postId)
    }
  }

  private fun onMarkAsUnreadAndExit(postId: String) {
    sessionCoordinator.onMarkAsUnread(postId) {
      postRepository.updatePostReadStatus(read = false, id = postId)
      _exitScreen.emit(true)
    }
  }

  private fun updateFontLineHeightFactor(fontLineHeightFactor: Float) {
    viewModelScope.launch {
      settingsRepository.updateReaderLineHeightScaleFactor(fontLineHeightFactor)
    }
  }

  private fun updateFontScaleFactor(fontScaleFactor: Float) {
    viewModelScope.launch { settingsRepository.updateReaderFontScaleFactor(fontScaleFactor) }
  }

  private fun updateReaderFont(font: AppFont?) {
    viewModelScope.launch { settingsRepository.updateReaderFont(font) }
  }

  private fun toggleFocusReading(enabled: Boolean) {
    viewModelScope.launch { settingsRepository.toggleReaderFocusReading(enabled) }
  }

  private fun updateThemeVariant(themeVariant: ThemeVariant) {
    viewModelScope.launch {
      if (themeVariant.isPremium && !billingHandler.isSubscribed()) {
        _state.update { it.copy(openPaywall = true) }
      } else {
        settingsRepository.updateThemeVariant(themeVariant)
      }
    }
  }

  private fun updatePanelContent(panelContent: ReaderPanelContent) {
    viewModelScope.launch { _state.update { it.copy(panelContent = panelContent) } }
  }

  private fun postPageChange(postIndex: Int, post: ResolvedPost) {
    if (sessionCoordinator.shouldIgnorePageChange(post.id)) return

    _state.update { currentState ->
      val nextPanelContent =
        when (val panel = currentState.panelContent) {
          is ReaderPanelContent.Player if panel.targetPostId != post.id ->
            ReaderPanelContent.Actions
          is ReaderPanelContent.SleepTimer if panel.targetPostId != post.id ->
            ReaderPanelContent.Actions
          else -> panel
        }
      currentState.copy(
        activePostIndex = postIndex,
        activePostId = post.id,
        panelContent = nextPanelContent,
      )
    }

    // Only readers backed by the home posts list publish the selection; indexes from
    // Search/Bookmarks/Widget belong to a different list, and posts there may not even
    // be in home's current filters, which would scroll home somewhere surprising. Same
    // reasoning applies to which posts the home list should keep pinned while read.
    sessionCoordinator.onPostPageChanged(
      postId = post.id,
      postIndex = postIndex,
      shouldMarkReadImmediately = !post.read && post.audioUrl.isNullOrBlank(),
      markPostRead = { postRepository.updatePostReadStatus(read = true, id = post.id) },
    )
  }

  private suspend fun markPostsAsRead(openedPostItems: Set<String>) {
    if (openedPostItems.isEmpty()) return

    val posts = postRepository.postsByIds(openedPostItems)
    val postsToMarkAsRead =
      posts.asSequence().filter { it.audioUrl.isNullOrBlank() }.map { it.id }.toSet()

    if (postsToMarkAsRead.isNotEmpty()) {
      postRepository.updatePostReadStatus(postIds = postsToMarkAsRead, read = true)
    }
  }

  private fun init() {
    viewModelScope.launch {
      if (readerScreenArgs.fromScreen == Home || readerScreenArgs.fromScreen == AudioPlayer) {
        val allPostsPagingData =
          allPostsPager
            .allPostsPagingData(
              sessionPostIds = {
                (_openedPostItems.value +
                    observableActiveReaderPost.openedPostIds.value +
                    readerScreenArgs.postId)
                  .toList()
              }
            )
            .cachedIn(viewModelScope)
        _state.update { it.copy(posts = allPostsPagingData) }
      } else {
        val posts =
          Pager(
              config = PagingConfig(pageSize = 4, enablePlaceholders = true, jumpThreshold = 12)
            ) {
              val sessionPostIds = (_openedPostItems.value + readerScreenArgs.postId).toList()
              when (readerScreenArgs.fromScreen) {
                is Search -> {
                  postRepository.search(
                    searchQuery = readerScreenArgs.fromScreen.searchQuery,
                    sortOrder = readerScreenArgs.fromScreen.sortOrder,
                    sourceIds = readerScreenArgs.fromScreen.sourceIds,
                    filters = readerScreenArgs.fromScreen.effectiveFilters,
                    sessionPostIds = sessionPostIds,
                  )
                }
                Bookmarks -> {
                  bookmarkRepository.bookmarks()
                }
                Highlights -> {
                  annotationsRepository.annotatedPostsPagingSource()
                }
                Downloads -> {
                  audioDownloadRepository.downloadedPostsForReader(sessionPostIds = sessionPostIds)
                }
                UnreadWidget -> {
                  widgetDataRepository.unreadPostsPager(sessionPostIds = sessionPostIds)
                }
              }
            }
            .flow
            .cachedIn(viewModelScope)

        _state.update { it.copy(posts = posts) }
      }

      val isSubscribed = billingHandler.isSubscribed()
      _state.update { it.copy(isSubscribed = isSubscribed) }

      combine(
          combine(
            settingsRepository.readerFontStyle,
            settingsRepository.appFontStyle,
            settingsRepository.themeVariant,
            settingsRepository.readerFontScaleFactor,
            settingsRepository.readerLineHeightScaleFactor,
          ) { fontStyle, appFont, themeVariant, fontScaleFactor, lineHeightScaleFactor ->
            ReaderAppearanceSettings(
              fontStyle = fontStyle,
              appFont = appFont,
              themeVariant = themeVariant,
              fontScaleFactor = fontScaleFactor,
              lineHeightScaleFactor = lineHeightScaleFactor,
              focusReadingEnabled = false,
            )
          },
          settingsRepository.readerFocusReading,
        ) { appearance, focusReadingEnabled ->
          appearance.copy(focusReadingEnabled = focusReadingEnabled)
        }
        .onEach { result ->
          _state.update {
            it.copy(
              selectedReaderFont = result.fontStyle,
              appFont = result.appFont,
              selectedThemeVariant = result.themeVariant,
              readerFontScaleFactor = result.fontScaleFactor,
              readerLineHeightScaleFactor = result.lineHeightScaleFactor,
              readerFocusReadingEnabled = result.focusReadingEnabled,
              hasLoadedAppearanceSettings = true,
            )
          }
        }
        .launchIn(viewModelScope)

      combine(
          settingsRepository.audioSeekForwardDuration,
          settingsRepository.audioSeekBackwardDuration,
        ) { forwardDuration, backwardDuration ->
          forwardDuration to backwardDuration
        }
        .onEach { (forwardDuration, backwardDuration) ->
          _state.update {
            it.copy(
              audioSeekForwardDuration = forwardDuration,
              audioSeekBackwardDuration = backwardDuration,
            )
          }
        }
        .launchIn(viewModelScope)

      combine(articleTtsManager.modelState, settingsRepository.articleTtsVoiceId) {
          modelState,
          voiceId ->
          modelState to voiceId
        }
        .onEach { (modelState, voiceId) ->
          _state.update { it.copy(articleTtsModelState = modelState, articleTtsVoiceId = voiceId) }
        }
        .launchIn(viewModelScope)

      combine(settingsRepository.lastUsedHighlightColor, settingsRepository.markdownExportFormat) {
          color,
          format ->
          color to format
        }
        .onEach { (color, format) ->
          _state.update { it.copy(lastUsedHighlightColor = color, markdownExportFormat = format) }
        }
        .launchIn(viewModelScope)

      settingsRepository.playYouTubeVideosInApp
        .onEach { enabled -> _state.update { it.copy(playYouTubeVideosInApp = enabled) } }
        .launchIn(viewModelScope)
    }
  }

  private fun togglePostBookmark(postId: String, currentBookmarkStatus: Boolean) {
    coroutineScope.launch {
      bookmarkRepository.updateBookmarkStatus(bookmarked = !currentBookmarkStatus, id = postId)
    }
  }

  override fun onCleared() {
    super.onCleared()
    sessionCoordinator.onClear { openedPostIds -> markPostsAsRead(openedPostIds) }
  }
}

internal class ReaderPostSessionCoordinator(
  private val sessionScope: CoroutineScope,
  exitDispatcher: CoroutineDispatcher,
  initialPostIndex: Int = 0,
  private val initialPostId: String = "",
  private val observableActiveReaderPost: ObservableActiveReaderPost = ObservableActiveReaderPost(),
  private val observableSelectedPost: ObservableSelectedPost = ObservableSelectedPost(),
  private val sessionRegistry: ReaderSessionRegistry = ReaderSessionRegistry(),
  private val canPublishSelectedPost: () -> Boolean = { false },
  initialTransitionSettled: Boolean = false,
  deferMarkReadForInitialPost: Boolean = false,
) {
  private val exitJob = SupervisorJob()
  val exitScope = CoroutineScope(exitJob + exitDispatcher)

  private val _openedPostItems = MutableStateFlow(emptySet<String>())
  val openedPostItems: StateFlow<Set<String>> = _openedPostItems

  private val sessionToken = sessionRegistry.register()
  private var activePostIndex = initialPostIndex
  private var activePostId = initialPostId
  private var lastPublishedPostId: String? = null
  private var hasSwipedFromInitialPost = false

  private val markedUnreadPostIds = mutableSetOf<String>()
  private var isExiting = false
  private var hasUserInteractedWithInitialPost = !deferMarkReadForInitialPost
  private var deferredInitialPostMarkRead: (suspend () -> Unit)? = null

  private val initialTransitionGate =
    CompletableDeferred<Unit>().apply {
      if (initialTransitionSettled) {
        complete(Unit)
      }
    }
  private var pageSettleJob: Job? = null

  init {
    publishActivePost(initialPostId)
  }

  fun ownsActiveReaderPost(): Boolean = sessionRegistry.isActive(sessionToken)

  fun onInitialTransitionSettled() {
    initialTransitionGate.complete(Unit)
  }

  fun shouldIgnorePageChange(postId: String): Boolean {
    return isExiting || postId in markedUnreadPostIds
  }

  fun onPostPageChanged(
    postId: String,
    shouldMarkReadImmediately: Boolean,
    postIndex: Int = activePostIndex,
    onSettled: () -> Unit = {},
    markPostRead: suspend () -> Unit,
  ) {
    if (shouldIgnorePageChange(postId)) return

    if (postId != initialPostId) {
      hasSwipedFromInitialPost = true
    }

    if (!hasUserInteractedWithInitialPost && postId != initialPostId) {
      hasUserInteractedWithInitialPost = true
      deferredInitialPostMarkRead = null
    }

    activePostIndex = postIndex
    activePostId = postId
    if (ownsActiveReaderPost()) {
      publishActivePost(postId)
    }

    if (!hasUserInteractedWithInitialPost) {
      deferredInitialPostMarkRead = if (shouldMarkReadImmediately) markPostRead else null
      return
    }

    _openedPostItems.update { it + postId }
    pageSettleJob?.cancel()
    pageSettleJob =
      sessionScope.launch {
        initialTransitionGate.await()
        if (shouldIgnorePageChange(postId)) return@launch
        if (
          hasSwipedFromInitialPost &&
            canPublishSelectedPost() &&
            ownsActiveReaderPost() &&
            lastPublishedPostId != postId
        ) {
          observableSelectedPost.updateSelectedPost(postIndex, postId)
          lastPublishedPostId = postId
        }
        onSettled()
        if (shouldMarkReadImmediately && postId in _openedPostItems.value) {
          markPostRead()
        }
      }
  }

  fun onUserInteracted() {
    if (hasUserInteractedWithInitialPost || isExiting) return
    hasUserInteractedWithInitialPost = true

    val postId = activePostId
    if (postId.isBlank() || postId in markedUnreadPostIds) {
      deferredInitialPostMarkRead = null
      return
    }

    if (ownsActiveReaderPost()) {
      publishActivePost(postId)
    }
    _openedPostItems.update { it + postId }

    val pendingMarkRead = deferredInitialPostMarkRead
    deferredInitialPostMarkRead = null
    pageSettleJob?.cancel()
    pageSettleJob =
      sessionScope.launch {
        initialTransitionGate.await()
        if (shouldIgnorePageChange(postId)) return@launch
        if (postId in _openedPostItems.value) {
          pendingMarkRead?.invoke()
        }
      }
  }

  fun onMarkAsUnread(postId: String, markUnreadAndExit: suspend () -> Unit) {
    isExiting = true
    markedUnreadPostIds.add(postId)
    pageSettleJob?.cancel()
    _openedPostItems.update { it - postId }
    observableActiveReaderPost.removeOpenedPosts(setOf(postId))
    exitScope.launch { markUnreadAndExit() }
  }

  fun onClear(markOpenedPostsAsRead: suspend (Set<String>) -> Unit) {
    val ownsActivePost = ownsActiveReaderPost()
    sessionRegistry.unregister(sessionToken)
    isExiting = true
    pageSettleJob?.cancel()

    val unpinnedIds = observableActiveReaderPost.unpinnedPostIds.value
    val openedIds = _openedPostItems.value - markedUnreadPostIds
    if (ownsActivePost) {
      observableActiveReaderPost.clearIfActive(
        postId = observableActiveReaderPost.activePostId.value,
        exitedReadPostIds = openedIds - unpinnedIds,
      )
      if (
        hasSwipedFromInitialPost &&
          canPublishSelectedPost() &&
          activePostId !in unpinnedIds &&
          activePostId.isNotBlank() &&
          lastPublishedPostId != activePostId
      ) {
        observableSelectedPost.updateSelectedPost(index = activePostIndex, postId = activePostId)
        lastPublishedPostId = activePostId
      }
    }

    if (openedIds.isNotEmpty()) {
      exitScope.launch { markOpenedPostsAsRead(openedIds) }
    }
    exitJob.complete()
    exitJob.invokeOnCompletion { exitScope.cancel() }
  }

  private fun publishActivePost(postId: String) {
    if (canPublishSelectedPost() && hasUserInteractedWithInitialPost) {
      observableActiveReaderPost.addOpenedPost(postId)
    }
    observableActiveReaderPost.updateActivePost(postId)
  }
}

private data class ReaderAppearanceSettings(
  val fontStyle: AppFont?,
  val appFont: AppFont,
  val themeVariant: ThemeVariant,
  val fontScaleFactor: Float,
  val lineHeightScaleFactor: Float,
  val focusReadingEnabled: Boolean,
)
