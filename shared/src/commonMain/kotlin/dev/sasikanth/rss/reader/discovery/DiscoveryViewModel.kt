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
import dev.sasikanth.rss.reader.data.repository.RssRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.sync.SyncCoordinator
import dev.sasikanth.rss.reader.util.DispatchersProvider
import dev.sasikanth.rss.reader.utils.Constants
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.tatarka.inject.annotations.Inject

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
) : ViewModel() {

  private val _state = MutableStateFlow(DiscoveryState.DEFAULT)
  val state: StateFlow<DiscoveryState> = _state.asStateFlow()

  private val _effects = MutableSharedFlow<DiscoveryEffect>()
  val effects = _effects.asSharedFlow()

  private var hasAddedFeeds = false

  init {
    dispatch(DiscoveryEvent.LoadDiscoveryGroups)

    viewModelScope.launch {
      val isSubscribed = billingHandler.isSubscribed()
      _state.update { it.copy(isSubscribed = isSubscribed) }
    }

    rssRepository
      .allFeeds()
      .onEach { feeds ->
        val addedFeedLinks = feeds.filterNot { it.isDeleted }.map { it.link }.toSet()
        _state.update { it.copy(addedFeedLinks = addedFeedLinks) }
      }
      .launchIn(viewModelScope)
  }

  fun dispatch(event: DiscoveryEvent) {
    when (event) {
      DiscoveryEvent.LoadDiscoveryGroups -> loadDiscoveryGroups()
      DiscoveryEvent.Refresh -> loadDiscoveryGroups(forceRefresh = true)
      is DiscoveryEvent.SearchQueryChanged -> {
        _state.update { it.copy(searchQuery = event.query) }
      }
      is DiscoveryEvent.AddFeedClicked -> addFeed(event.feed)
      is DiscoveryEvent.ShowFeedInfo -> {
        _state.update { it.copy(selectedFeed = event.feed) }
      }
      DiscoveryEvent.HideFeedInfo -> {
        _state.update { it.copy(selectedFeed = null) }
      }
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
      _state.update { it.copy(isLoading = true) }
      val groups = discoveryRepository.groups(forceRefresh = forceRefresh)
      _state.update { it.copy(groups = groups.toImmutableList(), isLoading = false) }
    }
  }

  private fun addFeed(feed: DiscoveryFeed) {
    viewModelScope.launch(dispatchersProvider.io) {
      if (
        !_state.value.isSubscribed && _state.value.addedFeedLinks.size >= Constants.MAX_FREE_FEEDS
      ) {
        _effects.emit(DiscoveryEffect.OpenPaywall)
        return@launch
      }

      val link = feed.link
      _state.update { it.copy(inProgressFeedLinks = it.inProgressFeedLinks + link) }
      try {
        when (val result = feedFetcher.fetch(link)) {
          is FeedFetchResult.Success -> {
            rssRepository.upsertFeedWithPosts(
              title = feed.name,
              feedPayload = result.feedPayload,
              showWebsiteFavIcon = settingsRepository.showFeedFavIcon.first() && !feed.useFeedIcon,
              alwaysFetchSourceArticle = settingsRepository.alwaysFetchSourceArticle.first(),
            )
            hasAddedFeeds = true
          }
          else -> {
            // Handle error or just ignore for now in discovery
          }
        }
      } catch (e: Exception) {
        // Ignore
      } finally {
        _state.update { it.copy(inProgressFeedLinks = it.inProgressFeedLinks - link) }
      }
    }
  }

  fun completeOnboarding() {
    viewModelScope.launch(dispatchersProvider.io) { settingsRepository.completeOnboarding() }
  }

  override fun onCleared() {
    super.onCleared()
    // Batched until the screen goes away, adding several feeds shouldn't queue up a push each.
    if (hasAddedFeeds) {
      syncCoordinator.triggerFeedPush()
    }
  }
}
