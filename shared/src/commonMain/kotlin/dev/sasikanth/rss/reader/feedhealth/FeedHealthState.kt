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

package dev.sasikanth.rss.reader.feedhealth

import androidx.compose.runtime.Immutable
import dev.sasikanth.rss.reader.core.model.local.FeedHealthItem
import dev.sasikanth.rss.reader.core.model.local.FeedHealthStatus
import dev.sasikanth.rss.reader.core.model.local.ServiceType
import kotlin.time.Instant
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf

enum class FeedHealthFilter {
  All,
  Issues,
  Inactive,
  NeverUpdated,
  Paused,
  Healthy,
}

enum class FeedHealthSortOrder {
  Status,
  MostActive,
}

@Immutable
data class FeedHealthState(
  val items: ImmutableList<FeedHealthItem> = persistentListOf(),
  val selectedFilter: FeedHealthFilter = FeedHealthFilter.All,
  val sortOrder: FeedHealthSortOrder = FeedHealthSortOrder.Status,
  val retryingFeedIds: ImmutableSet<String> = persistentSetOf(),
  val isRetryingAll: Boolean = false,
  val serviceType: ServiceType? = null,
  val isLoaded: Boolean = false,
) {

  val issuesCount: Int
    get() = items.count { it.status == FeedHealthStatus.Issues }

  val inactiveCount: Int
    get() = items.count { it.status == FeedHealthStatus.Inactive }

  val neverUpdatedCount: Int
    get() = items.count { it.status == FeedHealthStatus.NeverUpdated }

  val pausedCount: Int
    get() = items.count { it.status == FeedHealthStatus.Paused }

  val healthyCount: Int
    get() = items.count { it.status == FeedHealthStatus.Healthy }

  val filteredItems: List<FeedHealthItem>
    get() {
      val filtered =
        when (selectedFilter) {
          FeedHealthFilter.All -> items
          FeedHealthFilter.Issues -> items.filter { it.status == FeedHealthStatus.Issues }
          FeedHealthFilter.Inactive -> items.filter { it.status == FeedHealthStatus.Inactive }
          FeedHealthFilter.NeverUpdated ->
            items.filter { it.status == FeedHealthStatus.NeverUpdated }
          FeedHealthFilter.Paused -> items.filter { it.status == FeedHealthStatus.Paused }
          FeedHealthFilter.Healthy -> items.filter { it.status == FeedHealthStatus.Healthy }
        }
      return when (sortOrder) {
        FeedHealthSortOrder.Status -> filtered
        FeedHealthSortOrder.MostActive ->
          filtered.sortedWith(
            compareByDescending<FeedHealthItem> { it.recentPostsCount }
              .thenByDescending { it.lastPostDate ?: Instant.DISTANT_PAST }
              .thenBy { it.name.lowercase() }
          )
      }
    }

  val isServerManagedWithoutHealth: Boolean
    get() = serviceType == ServiceType.FRESH_RSS || serviceType == ServiceType.BAZQUX

  val canPauseFeeds: Boolean
    get() = !isServerManagedWithoutHealth && serviceType != ServiceType.NEXTCLOUD_NEWS

  val canRetryFeeds: Boolean
    get() = !isServerManagedWithoutHealth

  companion object {
    val DEFAULT = FeedHealthState()
  }
}
