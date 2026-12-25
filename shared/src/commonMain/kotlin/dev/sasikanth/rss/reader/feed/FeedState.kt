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

import androidx.compose.runtime.Immutable
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedFetchErrorType
import dev.sasikanth.rss.reader.core.model.local.ServiceType

@Immutable
sealed interface FeedUrlUpdateError {
  data object InvalidUrl : FeedUrlUpdateError

  data object DuplicateUrl : FeedUrlUpdateError

  data class FetchFailed(val errorType: FeedFetchErrorType?, val detail: String?) :
    FeedUrlUpdateError
}

@Immutable
data class FeedState(
  val feed: Feed?,
  val dismissSheet: Boolean,
  val globalNotificationsEnabled: Boolean,
  val serviceType: ServiceType? = null,
  val isRetrying: Boolean = false,
  val isUpdatingUrl: Boolean = false,
  val urlUpdateError: FeedUrlUpdateError? = null,
  val urlUpdatedEventId: Int = 0,
  val activeContentFiltersCount: Int = 0,
  val scopedContentFiltersCount: Int = 0,
) {

  val canEditFeedUrl: Boolean
    get() =
      serviceType == null ||
        serviceType == ServiceType.DROPBOX ||
        serviceType == ServiceType.GOOGLE_DRIVE ||
        (serviceType == ServiceType.MINIFLUX && feed?.remoteId?.toLongOrNull() != null)

  val canPauseFeed: Boolean
    get() =
      serviceType == null ||
        serviceType == ServiceType.DROPBOX ||
        serviceType == ServiceType.GOOGLE_DRIVE ||
        serviceType == ServiceType.MINIFLUX

  val isServerManagedWithoutHealth: Boolean
    get() = serviceType == ServiceType.FRESH_RSS || serviceType == ServiceType.BAZQUX

  companion object {
    internal val DEFAULT =
      FeedState(feed = null, dismissSheet = false, globalNotificationsEnabled = false)
  }
}
