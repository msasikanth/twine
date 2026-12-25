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

package dev.sasikanth.rss.reader.commands

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.sasikanth.rss.reader.core.model.local.SavedSearch
import dev.sasikanth.rss.reader.main.ui.MainDestination
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class MainDestinationRequest(
  val destination: MainDestination,
  val resetHomeSource: Boolean = false,
  val preserveDetail: Boolean = false,
  val token: Long,
)

internal data class SavedSearchRequest(val savedSearch: SavedSearch, val token: Long)

@Stable
internal class MainCommandBridge {
  private var nextToken: Long = 1L

  var activeDestination by mutableStateOf(MainDestination.Home)

  private val _pendingDestination = MutableStateFlow<MainDestinationRequest?>(null)
  val pendingDestination: StateFlow<MainDestinationRequest?> = _pendingDestination.asStateFlow()

  private val _pendingSavedSearch = MutableStateFlow<SavedSearchRequest?>(null)
  val pendingSavedSearch: StateFlow<SavedSearchRequest?> = _pendingSavedSearch.asStateFlow()

  fun requestDestination(
    destination: MainDestination,
    resetHomeSource: Boolean = false,
    preserveDetail: Boolean = false,
  ) {
    _pendingDestination.value =
      MainDestinationRequest(
        destination = destination,
        resetHomeSource = resetHomeSource,
        preserveDetail = preserveDetail,
        token = nextToken++,
      )
  }

  fun consumePendingDestination(token: Long) {
    if (_pendingDestination.value?.token == token) {
      _pendingDestination.value = null
    }
  }

  fun requestSavedSearch(savedSearch: SavedSearch) {
    _pendingSavedSearch.value = SavedSearchRequest(savedSearch = savedSearch, token = nextToken++)
  }

  fun consumePendingSavedSearch(token: Long) {
    if (_pendingSavedSearch.value?.token == token) {
      _pendingSavedSearch.value = null
    }
  }
}

internal fun MainDestination.toMenuDestination(): AppMenuDestination =
  when (this) {
    MainDestination.Home -> AppMenuDestination.Home
    MainDestination.Search -> AppMenuDestination.Search
    MainDestination.Discovery -> AppMenuDestination.Discovery
    MainDestination.Bookmarks -> AppMenuDestination.Bookmarks
    MainDestination.Highlights -> AppMenuDestination.Highlights
    MainDestination.Downloads -> AppMenuDestination.Downloads
    MainDestination.Insights -> AppMenuDestination.Insights
    MainDestination.Settings -> AppMenuDestination.Settings
  }
