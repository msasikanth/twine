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

package dev.sasikanth.rss.reader.discovery

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.sasikanth.rss.reader.billing.BillingHandler
import dev.sasikanth.rss.reader.core.model.DiscoveryFeed
import dev.sasikanth.rss.reader.core.network.fetcher.FeedFetchResult
import dev.sasikanth.rss.reader.core.network.fetcher.FeedFetcher
import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import dev.sasikanth.rss.reader.data.refreshpolicy.RefreshPolicy
import dev.sasikanth.rss.reader.data.repository.ObservableActiveSource
import dev.sasikanth.rss.reader.data.repository.RssRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.sync.SyncCoordinator
import dev.sasikanth.rss.reader.util.DispatchersProvider
import dev.sasikanth.rss.reader.utils.Constants
import kotlin.time.Clock
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.collections.immutable.toPersistentSet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

private const val RECENTLY_ADDED_DURATION_MS = 1_200L

@Stable
@Inject
class DiscoveryViewModel(
  private val discoveryRepository: DiscoveryRepository,
  private val rssRepository: RssRepository,
  private val feedFetcher: FeedFetcher,
  private val settingsRepository: SettingsRepository,
  private val dispatchersProvider: DispatchersProvider,
  private val billingHandler: BillingHandler,
  private val syncCoordinator: SyncCoordinator,
  private val observableActiveSource: ObservableActiveSource,
  private val refreshPolicy: RefreshPolicy,
) : ViewModel() {

  private val _state = MutableStateFlow(DiscoveryState.DEFAULT)
  val state: StateFlow<DiscoveryState> = _state.asStateFlow()

  private val _effects = MutableSharedFlow<DiscoveryEffect>()
  val effects = _effects.asSharedFlow()

  private val previewCache = DiscoveryFeedPreviewCache()
  private val previewCacheMutex = Mutex()
  private var previewFetchJob: Job? = null
  private var customLookupJob: Job? = null
  private val recentlyAddedJobs = mutableMapOf<String, Job>()
  private var hasMutatedFeeds = false

  init {
    dispatch(DiscoveryEvent.LoadDiscoveryGroups)
    refreshSubscription()

    rssRepository
      .allFeeds()
      .onEach { feeds ->
        val activeFeeds = feeds.filterNot { it.isDeleted }
        val feedIdByLink =
          activeFeeds.associate { normalizeFeedLink(it.link) to it.id }.toImmutableMap()
        _state.update {
          it.copy(addedFeedIdByLink = feedIdByLink, addedFeedCount = activeFeeds.size)
        }
      }
      .launchIn(viewModelScope)
  }

  fun dispatch(event: DiscoveryEvent) {
    when (event) {
      DiscoveryEvent.LoadDiscoveryGroups -> loadDiscoveryGroups()
      DiscoveryEvent.Refresh -> loadDiscoveryGroups(forceRefresh = true)
      is DiscoveryEvent.CategorySelected -> {
        _state.update { it.copy(selectedCategory = event.category) }
      }
      is DiscoveryEvent.SearchQueryChanged -> {
        _state.update { it.copy(searchQuery = event.query) }
      }
      is DiscoveryEvent.AddFeedClicked -> addFeed(event.feed)
      is DiscoveryEvent.RemoveFeedClicked ->
        removeFeedClicked(event.feed, requireConfirmation = event.requireConfirmation)
      DiscoveryEvent.ConfirmRemoveFeed -> {
        val feed = _state.value.feedPendingRemoval ?: return
        performRemoveFeed(feed)
      }
      DiscoveryEvent.DismissRemoveFeedDialog -> {
        _state.update { it.copy(feedPendingRemoval = null) }
      }
      is DiscoveryEvent.ShowFeedPreview -> showFeedPreview(event.feed, event.category)
      DiscoveryEvent.RetryFeedPreview -> {
        val feed = _state.value.selectedFeed ?: return
        showFeedPreview(feed, _state.value.selectedFeedCategory, forceReload = true)
      }
      DiscoveryEvent.HideFeedPreview -> hideFeedPreview()
      is DiscoveryEvent.LookupCustomFeed -> lookupCustomFeed(event.query)
      DiscoveryEvent.RefreshSubscription -> refreshSubscription()
    }
  }

  private fun refreshSubscription() {
    viewModelScope.launch {
      val isSubscribed = billingHandler.isSubscribed()
      _state.update { it.copy(isSubscribed = isSubscribed) }
    }
  }

  private fun loadDiscoveryGroups(forceRefresh: Boolean = false) {
    viewModelScope.launch(dispatchersProvider.io) {
      val showPullRefresh = forceRefresh && _state.value.groups.isNotEmpty()
      if (showPullRefresh) {
        previewCacheMutex.withLock { previewCache.clear() }
        _state.update { it.copy(isRefreshing = true) }
      } else {
        _state.update { it.copy(isLoading = true) }
      }

      val groups = discoveryRepository.groups(forceRefresh = forceRefresh)
      _state.update { current ->
        val selectedCategoryStillValid =
          current.selectedCategory == null || groups.any { it.name == current.selectedCategory }
        current.copy(
          groups = groups.toImmutableList(),
          selectedCategory = if (selectedCategoryStillValid) current.selectedCategory else null,
          isLoading = false,
          isRefreshing = false,
        )
      }
    }
  }

  private fun showFeedPreview(
    feed: DiscoveryFeed,
    category: String?,
    forceReload: Boolean = false,
  ) {
    previewFetchJob?.cancel()
    _state.update { it.copy(selectedFeed = feed, selectedFeedCategory = category) }

    previewFetchJob =
      viewModelScope.launch {
        val normalizedKey = normalizeFeedLink(feed.link)
        val cached =
          previewCacheMutex.withLock {
            if (forceReload) {
              previewCache.remove(normalizedKey)
              null
            } else {
              previewCache.get(normalizedKey)
            }
          }

        if (cached != null) {
          val loaded =
            buildPreviewLoadedState(
              feedPayload = cached.feedPayload,
              posts = cached.posts,
              nowMillis = Clock.System.now().toEpochMilliseconds(),
            )
          _state.update { current ->
            if (current.selectedFeed?.link == feed.link) {
              current.copy(previewState = loaded)
            } else {
              current
            }
          }
          return@launch
        }

        _state.update { current ->
          if (current.selectedFeed?.link == feed.link) {
            current.copy(previewState = DiscoveryFeedPreviewState.Loading)
          } else {
            current
          }
        }

        try {
          val result = withContext(dispatchersProvider.io) { feedFetcher.fetch(feed.link) }
          when (result) {
            is FeedFetchResult.Success -> {
              val posts = withContext(dispatchersProvider.io) { result.feedPayload.posts.toList() }
              val entry = CachedDiscoveryFeed(feedPayload = result.feedPayload, posts = posts)
              previewCacheMutex.withLock { previewCache.put(normalizedKey, entry) }
              recordLinkAliasIfRedirected(normalizedKey, result.feedPayload.link)

              val loaded =
                buildPreviewLoadedState(
                  feedPayload = result.feedPayload,
                  posts = posts,
                  nowMillis = Clock.System.now().toEpochMilliseconds(),
                )
              _state.update { current ->
                if (current.selectedFeed?.link == feed.link) {
                  current.copy(previewState = loaded)
                } else {
                  current
                }
              }
            }
            else -> {
              val errorType = mapFeedFetchResultError(result)
              _state.update { current ->
                if (current.selectedFeed?.link == feed.link) {
                  current.copy(previewState = DiscoveryFeedPreviewState.Error(errorType))
                } else {
                  current
                }
              }
            }
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          val errorType = mapThrowableToAddFeedError(e)
          _state.update { current ->
            if (current.selectedFeed?.link == feed.link) {
              current.copy(previewState = DiscoveryFeedPreviewState.Error(errorType))
            } else {
              current
            }
          }
        }
      }
  }

  private fun hideFeedPreview() {
    previewFetchJob?.cancel()
    _state.update { it.copy(selectedFeed = null, selectedFeedCategory = null, previewState = null) }
  }

  private fun lookupCustomFeed(query: String) {
    val trimmed = query.trim()
    if (trimmed.isBlank() || _state.value.isLookingUpCustomFeed) return

    customLookupJob?.cancel()
    customLookupJob =
      viewModelScope.launch {
        _state.update { it.copy(isLookingUpCustomFeed = true) }
        val lookupUrl = normalizeLookupInput(trimmed)

        try {
          val result = withContext(dispatchersProvider.io) { feedFetcher.fetch(lookupUrl) }
          when (result) {
            is FeedFetchResult.Success -> {
              val payload = result.feedPayload
              val posts = withContext(dispatchersProvider.io) { payload.posts.toList() }
              val entry = CachedDiscoveryFeed(feedPayload = payload, posts = posts)
              previewCacheMutex.withLock { previewCache.put(payload.link, entry) }

              val resolvedFeed =
                DiscoveryFeed(
                  name = payload.name.ifBlank { displayHost(payload.homepageLink, payload.link) },
                  link = payload.link,
                  description = payload.description,
                  homepageLink = payload.homepageLink,
                  icon = payload.icon,
                  useFeedIcon = UrlUtils.prefersFeedProvidedIcon(payload.link),
                )
              val loaded =
                buildPreviewLoadedState(
                  feedPayload = payload,
                  posts = posts,
                  nowMillis = Clock.System.now().toEpochMilliseconds(),
                )
              _state.update {
                it.copy(
                  selectedFeed = resolvedFeed,
                  selectedFeedCategory = null,
                  previewState = loaded,
                )
              }
            }
            else -> {
              _effects.emit(
                DiscoveryEffect.ShowError(
                  feedName = trimmed,
                  errorType = mapFeedFetchResultError(result),
                )
              )
            }
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          _effects.emit(
            DiscoveryEffect.ShowError(feedName = trimmed, errorType = mapThrowableToAddFeedError(e))
          )
        } finally {
          _state.update { it.copy(isLookingUpCustomFeed = false) }
        }
      }
  }

  private fun addFeed(feed: DiscoveryFeed) {
    val normalizedKey = normalizeFeedLink(feed.link)
    val currentState = _state.value
    if (
      currentState.inProgressFeedLinks.contains(normalizedKey) || currentState.isFeedAdded(feed)
    ) {
      return
    }

    if (!currentState.isSubscribed && currentState.addedFeedCount >= Constants.MAX_FREE_FEEDS) {
      viewModelScope.launch { _effects.emit(DiscoveryEffect.OpenPaywall) }
      return
    }

    viewModelScope.launch {
      _state.update {
        it.copy(
          inProgressFeedLinks = it.inProgressFeedLinks.toPersistentSet().adding(normalizedKey)
        )
      }

      var markedRecentlyAdded = false
      var resolvedKeyForCleanup = ""

      try {
        val cached = previewCacheMutex.withLock { previewCache.get(normalizedKey) }
        val feedPayload =
          if (cached != null) {
            cached.toReplayableFeedPayload()
          } else {
            when (
              val result = withContext(dispatchersProvider.io) { feedFetcher.fetch(feed.link) }
            ) {
              is FeedFetchResult.Success -> result.feedPayload
              else -> {
                _effects.emit(
                  DiscoveryEffect.ShowError(
                    feedName = feed.name,
                    errorType = mapFeedFetchResultError(result),
                  )
                )
                return@launch
              }
            }
          }

        recordLinkAliasIfRedirected(normalizedKey, feedPayload.link)
        val resolvedKey = normalizeFeedLink(feedPayload.link)
        resolvedKeyForCleanup = resolvedKey

        val showWebsiteFavIcon = settingsRepository.showFeedFavIcon.first() && !feed.useFeedIcon
        val alwaysFetchSourceArticle = settingsRepository.alwaysFetchSourceArticle.first()

        markFeedRecentlyAddedPending(normalizedKey, resolvedKey)
        markedRecentlyAdded = true

        withContext(dispatchersProvider.io) {
          rssRepository.upsertFeedWithPosts(
            title = feed.name.ifBlank { feedPayload.name },
            feedPayload = feedPayload,
            showWebsiteFavIcon = showWebsiteFavIcon,
            alwaysFetchSourceArticle = alwaysFetchSourceArticle,
          )
        }
        refreshPolicy.updateLastRefreshedAt()
        hasMutatedFeeds = true
        scheduleClearRecentlyAdded(normalizedKey, resolvedKey)
      } catch (e: CancellationException) {
        if (markedRecentlyAdded) {
          clearFeedRecentlyAdded(normalizedKey, resolvedKeyForCleanup)
        }
        throw e
      } catch (e: Exception) {
        if (markedRecentlyAdded) {
          clearFeedRecentlyAdded(normalizedKey, resolvedKeyForCleanup)
        }
        _effects.emit(
          DiscoveryEffect.ShowError(feedName = feed.name, errorType = mapThrowableToAddFeedError(e))
        )
      } finally {
        _state.update {
          it.copy(
            inProgressFeedLinks = it.inProgressFeedLinks.toPersistentSet().removing(normalizedKey)
          )
        }
      }
    }
  }

  private fun removeFeedClicked(feed: DiscoveryFeed, requireConfirmation: Boolean) {
    if (requireConfirmation) {
      _state.update { it.copy(feedPendingRemoval = feed) }
    } else {
      performRemoveFeed(feed)
    }
  }

  private fun performRemoveFeed(feed: DiscoveryFeed) {
    val currentState = _state.value
    val feedId = currentState.addedFeedIdFor(feed.link)
    if (feedId == null) {
      _state.update { it.copy(feedPendingRemoval = null) }
      return
    }

    val normalizedKey = normalizeFeedLink(feed.link)
    val resolvedAlias = currentState.resolvedLinkAliases[normalizedKey]
    clearFeedRecentlyAdded(normalizedKey, resolvedAlias.orEmpty())
    viewModelScope.launch {
      _state.update { current ->
        current.copy(
          feedPendingRemoval = null,
          inProgressFeedLinks = current.inProgressFeedLinks.toPersistentSet().adding(normalizedKey),
        )
      }

      try {
        withContext(dispatchersProvider.io) { rssRepository.removeFeed(feedId) }
        if (observableActiveSource.currentActiveSource?.id == feedId) {
          observableActiveSource.clearSelection()
        }
        hasMutatedFeeds = true
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _effects.emit(
          DiscoveryEffect.ShowError(feedName = feed.name, errorType = mapThrowableToAddFeedError(e))
        )
      } finally {
        _state.update {
          it.copy(
            inProgressFeedLinks = it.inProgressFeedLinks.toPersistentSet().removing(normalizedKey)
          )
        }
      }
    }
  }

  private fun markFeedRecentlyAddedPending(vararg keys: String) {
    val validKeys = keys.filter { it.isNotBlank() }.distinct()
    if (validKeys.isEmpty()) return

    validKeys.forEach { key -> recentlyAddedJobs.remove(key)?.cancel() }
    _state.update { current ->
      var nextSet = current.recentlyAddedFeedLinks.toPersistentSet()
      validKeys.forEach { key -> nextSet = nextSet.adding(key) }
      current.copy(recentlyAddedFeedLinks = nextSet)
    }
  }

  private fun scheduleClearRecentlyAdded(vararg keys: String) {
    val validKeys = keys.filter { it.isNotBlank() }.distinct()
    validKeys.forEach { key ->
      recentlyAddedJobs.remove(key)?.cancel()
      recentlyAddedJobs[key] =
        viewModelScope.launch {
          delay(RECENTLY_ADDED_DURATION_MS)
          recentlyAddedJobs.remove(key)
          _state.update { current ->
            current.copy(
              recentlyAddedFeedLinks =
                current.recentlyAddedFeedLinks.toPersistentSet().removing(key)
            )
          }
        }
    }
  }

  private fun clearFeedRecentlyAdded(vararg keys: String) {
    val validKeys = keys.filter { it.isNotBlank() }.distinct()
    if (validKeys.isEmpty()) return

    validKeys.forEach { key -> recentlyAddedJobs.remove(key)?.cancel() }
    _state.update { current ->
      var nextSet = current.recentlyAddedFeedLinks.toPersistentSet()
      validKeys.forEach { key -> nextSet = nextSet.removing(key) }
      current.copy(recentlyAddedFeedLinks = nextSet)
    }
  }

  private fun recordLinkAliasIfRedirected(requestedNormalizedLink: String, resolvedLink: String) {
    val resolvedNormalized = normalizeFeedLink(resolvedLink)
    if (resolvedNormalized.isNotBlank() && resolvedNormalized != requestedNormalizedLink) {
      _state.update { current ->
        current.copy(
          resolvedLinkAliases =
            current.resolvedLinkAliases
              .toPersistentMap()
              .putting(requestedNormalizedLink, resolvedNormalized)
        )
      }
    }
  }

  fun completeOnboarding() {
    viewModelScope.launch(dispatchersProvider.io) { settingsRepository.completeOnboarding() }
  }

  override fun onCleared() {
    super.onCleared()
    // Batched until the screen goes away, adding several feeds shouldn't queue up a push each.
    if (hasMutatedFeeds) {
      syncCoordinator.triggerFeedPush()
    }
  }
}
