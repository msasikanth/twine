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

package dev.sasikanth.rss.reader.addfeed

import androidx.paging.PagingData
import dev.sasikanth.rss.reader.components.LocalNetworkPermissionPrompt
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

data class AddFeedState(
  val feedFetchingState: FeedFetchingState,
  val groups: Flow<PagingData<FeedGroup>>,
  val selectedFeedGroups: Set<FeedGroup>,
  val error: AddFeedErrorType?,
  val goBack: Boolean,
  val addedFeed: AddedFeed?,
  val globalNotificationsEnabled: Boolean = false,
  val localNetworkPermissionPrompt: LocalNetworkPermissionPrompt? = null,
) {

  companion object {

    val DEFAULT =
      AddFeedState(
        feedFetchingState = FeedFetchingState.Idle,
        groups = emptyFlow(),
        selectedFeedGroups = emptySet(),
        error = null,
        goBack = false,
        addedFeed = null,
        globalNotificationsEnabled = false,
        localNetworkPermissionPrompt = null,
      )
  }
}

/** The feed as it was just saved, which the customisation step edits in place. */
data class AddedFeed(
  val id: String,
  val name: String,
  val icon: String,
  val homepageLink: String,
  val showFeedFavIcon: Boolean,
  val alwaysFetchSourceArticle: Boolean,
  val enableNotifications: Boolean,
)

enum class FeedFetchingState {
  Idle,
  Loading,
}
