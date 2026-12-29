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

package dev.sasikanth.rss.reader.feed

import androidx.compose.runtime.Stable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.sasikanth.rss.reader.core.model.local.FeedFetchErrorType
import dev.sasikanth.rss.reader.core.model.local.ServiceType
import dev.sasikanth.rss.reader.core.network.fetcher.FeedFetchResult
import dev.sasikanth.rss.reader.core.network.fetcher.FeedFetcher
import dev.sasikanth.rss.reader.core.network.miniflux.MinifluxSource
import dev.sasikanth.rss.reader.data.refreshpolicy.RefreshPolicy
import dev.sasikanth.rss.reader.data.repository.BlockedWordsRepository
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.ObservableActiveSource
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.UserRepository
import dev.sasikanth.rss.reader.data.sync.SyncCoordinator
import dev.sasikanth.rss.reader.data.utils.PostsFilterUtils
import dev.sasikanth.rss.reader.notifications.Notifier
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import me.tatarka.inject.annotations.Assisted
import me.tatarka.inject.annotations.Inject

@Stable
@Inject
class FeedViewModel(
  private val dispatchersProvider: DispatchersProvider,
  private val feedRepository: FeedRepository,
  private val postRepository: PostRepository,
  private val settingsRepository: SettingsRepository,
  private val userRepository: UserRepository,
  private val observableActiveSource: ObservableActiveSource,
  private val refreshPolicy: RefreshPolicy,
  private val feedFetcher: FeedFetcher,
  private val syncCoordinator: SyncCoordinator,
  private val minifluxSource: MinifluxSource,
  private val notifier: Notifier,
  private val blockedWordsRepository: BlockedWordsRepository,
  @Assisted savedStateHandle: SavedStateHandle,
) : ViewModel() {

  private val feedId = savedStateHandle.get<String>("feedId")!!
  private val _state = MutableStateFlow(FeedState.DEFAULT)
  val state: StateFlow<FeedState>
    get() = _state

  init {
    init()
  }

  fun dispatch(event: FeedEvent) {
    when (event) {
      FeedEvent.RemoveFeedClicked -> removeFeed()
      is FeedEvent.OnFeedNameChanged -> onFeedNameUpdated(event.newFeedName, event.feedId)
      is FeedEvent.OnAlwaysFetchSourceArticleChanged ->
        onAlwaysFetchSourceArticleChanged(event.newValue, event.feedId)
      is FeedEvent.OnShowFeedFavIconChanged ->
        onShowFeedFavIconChanged(event.newValue, event.feedId)
      is FeedEvent.OnHideFromAllFeedsChanged ->
        onHideFromAllFeedsChanged(event.newValue, event.feedId)
      is FeedEvent.OnPauseFeedChanged -> onPauseFeedChanged(event.isPaused, event.feedId)
      is FeedEvent.OnEnableNotificationsChanged ->
        onEnableNotificationsChanged(event.newValue, event.feedId)
      is FeedEvent.OnMarkPostsAsRead -> onMarkPostsAsRead(event.feedId)
      is FeedEvent.OnRetryFeed -> onRetryFeed(event.feedId)
      is FeedEvent.OnUpdateFeedUrl -> onUpdateFeedUrl(event.newUrl, event.feedId)
      FeedEvent.ClearUrlUpdateError -> _state.update { it.copy(urlUpdateError = null) }
    }
  }

  private fun onPauseFeedChanged(isPaused: Boolean, feedId: String) {
    viewModelScope.launch {
      feedRepository.updateFeedPaused(feedId, isPaused)
      if (_state.value.serviceType == ServiceType.MINIFLUX) {
        syncCoordinator.triggerFeedPush()
      }
    }
  }

  private fun onRetryFeed(feedId: String) {
    if (_state.value.isRetrying) return
    viewModelScope.launch {
      _state.update { it.copy(isRetrying = true) }
      try {
        syncCoordinator.pull(feedId)
      } finally {
        _state.update { it.copy(isRetrying = false) }
      }
    }
  }

  private fun onUpdateFeedUrl(rawUrl: String, feedId: String) {
    if (_state.value.isUpdatingUrl) return
    val currentFeed = _state.value.feed ?: return
    val trimmed = rawUrl.trim()
    if (trimmed.isBlank()) {
      _state.update { it.copy(urlUpdateError = FeedUrlUpdateError.InvalidUrl) }
      return
    }

    val normalizedUrl =
      if (
        trimmed.startsWith("http://", ignoreCase = true) ||
          trimmed.startsWith("https://", ignoreCase = true)
      ) {
        trimmed
      } else {
        "https://$trimmed"
      }

    if (normalizedUrl == currentFeed.link) {
      _state.update { it.copy(urlUpdateError = null, urlUpdatedEventId = it.urlUpdatedEventId + 1) }
      return
    }

    viewModelScope.launch {
      _state.update { it.copy(isUpdatingUrl = true, urlUpdateError = null) }
      try {
        val existingByInput = feedRepository.feedByLink(normalizedUrl)
        if (existingByInput != null && existingByInput.id != feedId) {
          _state.update {
            it.copy(isUpdatingUrl = false, urlUpdateError = FeedUrlUpdateError.DuplicateUrl)
          }
          return@launch
        }

        if (_state.value.serviceType == ServiceType.MINIFLUX) {
          val remoteId = currentFeed.remoteId?.toLongOrNull()
          if (remoteId == null) {
            _state.update {
              it.copy(
                isUpdatingUrl = false,
                urlUpdateError = FeedUrlUpdateError.FetchFailed(FeedFetchErrorType.SYNC_ERROR, null),
              )
            }
            return@launch
          }

          try {
            minifluxSource.updateFeed(feedId = remoteId, feedUrl = normalizedUrl)
            feedRepository.updateFeedLink(
              feedId = feedId,
              newLink = normalizedUrl,
              homepageLink = currentFeed.homepageLink,
              icon = currentFeed.icon,
              fetchedAt = null,
            )
            syncCoordinator.pull(feedId)
            _state.update {
              it.copy(
                isUpdatingUrl = false,
                urlUpdateError = null,
                urlUpdatedEventId = it.urlUpdatedEventId + 1,
              )
            }
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            _state.update {
              it.copy(
                isUpdatingUrl = false,
                urlUpdateError =
                  FeedUrlUpdateError.FetchFailed(
                    errorType = FeedFetchErrorType.SERVER_PARSING_ERROR,
                    detail = e.message,
                  ),
              )
            }
          }
          return@launch
        }

        when (val fetchResult = feedFetcher.fetch(url = normalizedUrl)) {
          is FeedFetchResult.Success -> {
            val feedPayload = fetchResult.feedPayload
            val existingByResolved = feedRepository.feedByLink(feedPayload.link)
            if (existingByResolved != null && existingByResolved.id != feedId) {
              _state.update {
                it.copy(isUpdatingUrl = false, urlUpdateError = FeedUrlUpdateError.DuplicateUrl)
              }
              return@launch
            }

            feedRepository.updateFeedLink(
              feedId = feedId,
              newLink = feedPayload.link,
              homepageLink = feedPayload.homepageLink,
              icon = feedPayload.icon,
              fetchedAt = Clock.System.now(),
            )
            feedRepository.upsertFeedWithPosts(
              feedPayload = feedPayload,
              feedId = feedId,
              feedLastCleanUpAt = currentFeed.lastCleanUpAt,
              updateFeed = false,
            )
            refreshPolicy.updateLastRefreshedAt()
            _state.update {
              it.copy(
                isUpdatingUrl = false,
                urlUpdateError = null,
                urlUpdatedEventId = it.urlUpdatedEventId + 1,
              )
            }
          }
          else -> {
            val (errorType, detail) = fetchResult.classifyError() ?: (null to null)
            _state.update {
              it.copy(
                isUpdatingUrl = false,
                urlUpdateError = FeedUrlUpdateError.FetchFailed(errorType, detail),
              )
            }
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _state.update {
          it.copy(
            isUpdatingUrl = false,
            urlUpdateError = FeedUrlUpdateError.FetchFailed(FeedFetchErrorType.UNKNOWN, e.message),
          )
        }
      }
    }
  }

  private fun onEnableNotificationsChanged(newValue: Boolean, feedId: String) {
    viewModelScope.launch {
      if (newValue && !_state.value.globalNotificationsEnabled) {
        val granted = notifier.requestPermission()
        if (granted) {
          feedRepository.disableNotificationsForFeeds()
          feedRepository.updateFeedEnableNotifications(feedId, true)
          settingsRepository.toggleNotifications(true)
        }
      } else {
        feedRepository.updateFeedEnableNotifications(feedId, newValue)
      }
    }
  }

  private fun onHideFromAllFeedsChanged(newValue: Boolean, feedId: String) {
    viewModelScope.launch { feedRepository.updateFeedHideFromAllFeeds(feedId, newValue) }
  }

  private fun onMarkPostsAsRead(feedId: String) {
    viewModelScope.launch {
      val (postsType, dateTime) =
        withContext(dispatchersProvider.io) {
          val postsType = settingsRepository.postsType.first()
          val dateTime = refreshPolicy.lastRefreshedAtFlow.first()

          Pair(postsType, dateTime)
        }
      val postsAfter =
        PostsFilterUtils.postsThresholdTime(postsType = postsType, dateTime = dateTime)

      postRepository.markPostsInFeedAsRead(feedIds = listOf(feedId), postsAfter = postsAfter)
      syncCoordinator.triggerPushOnBackground()
    }
  }

  private fun onAlwaysFetchSourceArticleChanged(newValue: Boolean, feedId: String) {
    viewModelScope.launch { feedRepository.updateFeedAlwaysFetchSource(feedId, newValue) }
  }

  private fun onShowFeedFavIconChanged(newValue: Boolean, feedId: String) {
    viewModelScope.launch { feedRepository.updateFeedShowFavIcon(feedId, newValue) }
  }

  private fun onFeedNameUpdated(newFeedName: String, feedId: String) {
    viewModelScope.launch { feedRepository.updateFeedName(newFeedName, feedId) }
  }

  private fun removeFeed() {
    viewModelScope.launch {
      feedRepository.removeFeed(feedId)
      observableActiveSource.clearSelection()
      _state.update { it.copy(dismissSheet = true) }
    }
  }

  private fun init() {
    userRepository
      .user()
      .map { it?.serviceType }
      .distinctUntilChanged()
      .onEach { serviceType -> _state.update { it.copy(serviceType = serviceType) } }
      .launchIn(viewModelScope)

    blockedWordsRepository
      .activeFiltersSummaryForFeed(feedId)
      .distinctUntilChanged()
      .onEach { summary ->
        _state.update {
          it.copy(
            activeContentFiltersCount = summary.totalActiveCount,
            scopedContentFiltersCount = summary.scopedCount,
          )
        }
      }
      .launchIn(viewModelScope)

    viewModelScope.launch {
      val (postsType, dateTime) =
        withContext(dispatchersProvider.io) {
          val postsType = settingsRepository.postsType.first()
          val dateTime = refreshPolicy.lastRefreshedAtFlow.first()

          Pair(postsType, dateTime)
        }
      val postsAfter =
        PostsFilterUtils.postsThresholdTime(postsType = postsType, dateTime = dateTime)

      feedRepository
        .feedWithUnreadCount(
          feedId = feedId,
          postsAfter = postsAfter,
          postsUpperBound = dateTime.toInstant(TimeZone.currentSystemDefault()),
        )
        .combine(settingsRepository.enableNotifications) { feed, globalNotificationsEnabled ->
          feed to globalNotificationsEnabled
        }
        .onEach { (feed, globalNotificationsEnabled) ->
          _state.update {
            it.copy(feed = feed, globalNotificationsEnabled = globalNotificationsEnabled)
          }
        }
        .catch {
          // no-op
          // When we delete a feed, this flow crashes because, that feed is no longer available
        }
        .launchIn(viewModelScope)
    }
  }
}
