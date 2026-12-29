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

package dev.sasikanth.rss.reader.data.sync.miniflux

import co.touchlab.kermit.Logger
import dev.sasikanth.rss.reader.core.model.local.FeedFetchErrorType
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.model.remote.miniflux.MinifluxCategory
import dev.sasikanth.rss.reader.core.model.remote.miniflux.MinifluxFeed
import dev.sasikanth.rss.reader.core.network.miniflux.MinifluxSource
import dev.sasikanth.rss.reader.data.refreshpolicy.RefreshPolicy
import dev.sasikanth.rss.reader.data.repository.FeedGroupRepository
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.RemoteFeedHealthUpdate
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.SourceRepository
import dev.sasikanth.rss.reader.data.repository.SyncRepository
import dev.sasikanth.rss.reader.util.dateStringToEpochMillis
import dev.sasikanth.rss.reader.util.nameBasedUuidOf
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal class MinifluxSubscriptionSyncer(
  private val minifluxSource: MinifluxSource,
  private val feedRepository: FeedRepository,
  private val feedGroupRepository: FeedGroupRepository,
  private val sourceRepository: SourceRepository,
  private val syncRepository: SyncRepository,
  private val refreshPolicy: RefreshPolicy,
  private val settingsRepository: SettingsRepository,
) {

  companion object {
    private const val DEFAULT_CATEGORY_TITLE = "All"
    private const val ICON_FETCH_CONCURRENCY = 6
  }

  suspend fun purgeDeletedSources() {
    val feedGroups = feedGroupRepository.allFeedGroupsBlocking()
    val feeds = feedRepository.allFeedsBlocking()
    val localSources = feeds + feedGroups

    val toDelete = localSources.filter { it.isDeleted }.toSet()
    if (toDelete.isNotEmpty()) {
      sourceRepository.deleteSources(toDelete)
    }
  }

  suspend fun pushFeedChanges(syncStartTime: Instant) {
    val localFeeds = feedRepository.allFeedsBlocking()
    val lastSyncedAt = refreshPolicy.fetchLastSyncedAt() ?: Instant.DISTANT_PAST

    // Early return if no feeds have been updated since last sync. Feeds the server previously
    // refused are retried as well, since their timestamps are already older than the last sync.
    val hasFeedsToPush =
      localFeeds.any {
        (it.lastUpdatedAt ?: Instant.DISTANT_PAST) > lastSyncedAt ||
          (it.remoteId == null && !it.isDeleted && it.syncError != null)
      }
    if (!hasFeedsToPush) return

    // 1. Handle deleted feeds
    localFeeds
      .filter {
        it.isDeleted &&
          it.remoteId != null &&
          (it.lastUpdatedAt ?: Instant.DISTANT_PAST) > lastSyncedAt
      }
      .forEach { feed -> minifluxSource.deleteFeed(feed.remoteId!!.toLong()) }

    // 2. Handle new feeds
    val newFeeds =
      localFeeds.filter {
        !it.isDeleted &&
          it.remoteId == null &&
          ((it.lastUpdatedAt ?: Instant.DISTANT_PAST) > lastSyncedAt || it.syncError != null)
      }
    if (newFeeds.isNotEmpty()) {
      val categories = minifluxSource.categories()
      val defaultCategory = findOrCreateDefaultCategory(categories, syncStartTime)
      newFeeds.forEach { feed ->
        try {
          val remoteFeed = minifluxSource.addFeed(feed.link, defaultCategory.id)
          syncRepository.updateFeedRemoteId(remoteFeed.id.toString(), feed.id, syncStartTime)
          feedRepository.updateFeedSyncError(feed.id, null)
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          // Miniflux fetches the feed itself when subscribing, so a feed it can't reach
          // (Cloudflare challenges, etc.) stays local instead of failing the whole sync.
          Logger.e(e) { "Failed to add feed to Miniflux: ${feed.link}" }
          feedRepository.updateFeedSyncError(
            feed.id,
            e.message?.takeIf { it.isNotBlank() } ?: e.toString(),
          )
        }
      }
    }

    // 3. Handle renamed, URL-edited, or paused feeds
    val updatedFeeds =
      localFeeds.filter {
        !it.isDeleted &&
          it.remoteId != null &&
          (it.lastUpdatedAt ?: Instant.DISTANT_PAST) > lastSyncedAt
      }
    if (updatedFeeds.isNotEmpty()) {
      val remoteFeeds = minifluxSource.feeds()
      updatedFeeds.forEach { feed ->
        val remoteFeed = remoteFeeds.find { it.id == feed.remoteId!!.toLong() }
        if (
          remoteFeed != null &&
            (remoteFeed.title != feed.name ||
              remoteFeed.feedUrl != feed.link ||
              remoteFeed.disabled != feed.isPaused)
        ) {
          minifluxSource.updateFeed(
            feedId = remoteFeed.id,
            title = feed.name,
            categoryId = remoteFeed.category.id,
            feedUrl = feed.link,
            disabled = feed.isPaused,
          )
          feedRepository.updateFeedLastUpdatedAt(feed.id, syncStartTime)
        }
      }
    }
  }

  suspend fun pushCategoryChanges(syncStartTime: Instant) {
    val localGroups = feedGroupRepository.allFeedGroupsBlocking()
    val localFeeds = feedRepository.allFeedsBlocking()
    val lastSyncedAt = refreshPolicy.fetchLastSyncedAt() ?: Instant.DISTANT_PAST

    // Early return if no groups have been updated since last sync
    val hasUpdatedGroups = localGroups.any { it.updatedAt > lastSyncedAt }
    if (!hasUpdatedGroups) return

    val subscriptions = minifluxSource.feeds()
    val categories = minifluxSource.categories()
    val defaultCategory = findOrCreateDefaultCategory(categories, syncStartTime)
    val defaultCategoryLocalId =
      feedGroupRepository.feedGroupByRemoteId(defaultCategory.id.toString())!!.id

    // 1. Handle deleted groups
    localGroups
      .filter { it.isDeleted && it.updatedAt > lastSyncedAt }
      .forEach { group ->
        if (group.remoteId != null) {
          val remoteCategoryId = group.remoteId!!.toLong()
          val feedsInCategory = subscriptions.filter { it.category.id == remoteCategoryId }
          if (feedsInCategory.isNotEmpty() && defaultCategory.id != remoteCategoryId) {
            feedsInCategory.forEach { feed ->
              minifluxSource.updateFeed(feed.id, feed.title, defaultCategory.id)
              feedGroupRepository.addFeedIdsToGroups(setOf(defaultCategoryLocalId), group.feedIds)
            }
          }
          minifluxSource.deleteCategory(remoteCategoryId)
        }
      }

    // 2. Handle new/updated groups
    val localFeedToCategoryMap = mutableMapOf<String, Long>()
    localGroups
      .filter { !it.isDeleted }
      .forEach { group ->
        var remoteCategoryId = group.remoteId

        // If it's a new group, we might need to create it (though adding a feed is enough)
        if (group.remoteId == null && group.updatedAt > lastSyncedAt) {
          val remoteCategory = minifluxSource.addCategory(group.name)
          remoteCategoryId = remoteCategory.id.toString()
          feedGroupRepository.updateFeedGroupRemoteId(remoteCategoryId, group.id, syncStartTime)
        } else if (group.remoteId != null && group.updatedAt > lastSyncedAt) {
          minifluxSource.updateCategory(group.remoteId!!.toLong(), group.name)
          feedGroupRepository.updateFeedGroupUpdatedAt(group.id, syncStartTime)
        }

        // Build complete feed-to-category map for all non-deleted groups
        if (remoteCategoryId != null) {
          val remoteCategoryIdLong = remoteCategoryId.toLong()
          group.feedIds.forEach { feedId -> localFeedToCategoryMap[feedId] = remoteCategoryIdLong }
        }
      }

    // 3. Sync feeds categories for feeds that have been updated
    val remoteFeedsMap = subscriptions.associateBy { it.id }
    localFeeds
      .filter {
        !it.isDeleted &&
          it.remoteId != null &&
          (it.lastUpdatedAt ?: Instant.DISTANT_PAST) > lastSyncedAt
      }
      .forEach { localFeed ->
        val remoteFeedId = localFeed.remoteId!!.toLong()
        val remoteFeed = remoteFeedsMap[remoteFeedId]
        if (remoteFeed != null) {
          val targetCategoryId = localFeedToCategoryMap[localFeed.id] ?: defaultCategory.id
          if (remoteFeed.category.id != targetCategoryId) {
            minifluxSource.updateFeed(remoteFeedId, localFeed.name, targetCategoryId)
            feedRepository.updateFeedLastUpdatedAt(localFeed.id, syncStartTime)

            // If feed was removed from all groups, add it to the default category locally
            if (localFeedToCategoryMap[localFeed.id] == null) {
              feedGroupRepository.addFeedIdsToGroups(
                setOf(defaultCategoryLocalId),
                listOf(localFeed.id),
              )
            }
          }
        }
      }
  }

  suspend fun syncSubscriptions(syncStartTime: Instant): List<Long> {
    val remoteFeeds = minifluxSource.feeds()
    val localFeeds = feedRepository.allFeedsBlocking()
    val localGroups = feedGroupRepository.allFeedGroupsBlocking()
    val newRemoteFeedIds = mutableListOf<Long>()

    // 1. Handle remote deletions
    val remoteIds = remoteFeeds.map { it.id.toString() }.toSet()
    val remoteUrls = remoteFeeds.map { it.feedUrl }.toSet()

    localFeeds.forEach { localFeed ->
      if (
        !localFeed.isDeleted &&
          localFeed.remoteId != null &&
          localFeed.remoteId !in remoteIds &&
          localFeed.link !in remoteUrls
      ) {
        feedRepository.removeFeed(localFeed.id)
      }
    }

    // 2. Handle remote group deletions
    val remoteCategories = minifluxSource.categories()
    val remoteCategoryIds = remoteCategories.map { it.id.toString() }.toSet()

    localGroups.forEach { localGroup ->
      if (
        !localGroup.isDeleted &&
          localGroup.remoteId != null &&
          localGroup.remoteId !in remoteCategoryIds
      ) {
        sourceRepository.markSourcesAsDeleted(setOf(localGroup))
      }
    }

    // 3. Handle new/updated subscriptions from remote
    val localFeedsByLink = localFeeds.associateBy { it.link }
    val localFeedsByRemoteId =
      localFeeds.filter { it.remoteId != null }.associateBy { it.remoteId!! }
    val localGroupsByRemoteId =
      localGroups.filter { it.remoteId != null }.associateBy { it.remoteId!! }
    val localGroupsByName = localGroups.associateBy { it.name }

    val alwaysFetchSourceArticle = settingsRepository.alwaysFetchSourceArticle.first()
    val remoteHealthUpdates = mutableListOf<RemoteFeedHealthUpdate>()

    val feedsNeedingIcons =
      remoteFeeds.filter { remoteFeed ->
        val localFeed =
          localFeedsByRemoteId[remoteFeed.id.toString()] ?: localFeedsByLink[remoteFeed.feedUrl]
        localFeed?.icon.isNullOrBlank() && !remoteFeed.icon?.externalIconId.isNullOrBlank()
      }
    val fetchedIconsByFeedId =
      if (feedsNeedingIcons.isNotEmpty()) {
        val semaphore = Semaphore(ICON_FETCH_CONCURRENCY)
        coroutineScope {
          feedsNeedingIcons
            .map { remoteFeed ->
              async {
                semaphore.withPermit {
                  val iconResponse = minifluxSource.feedIcon(remoteFeed.id)
                  iconResponse?.let { remoteFeed.id to "data:${it.data}" }
                }
              }
            }
            .awaitAll()
            .filterNotNull()
            .toMap()
        }
      } else {
        emptyMap()
      }

    remoteFeeds.forEach { remoteFeed ->
      val localFeed =
        localFeedsByRemoteId[remoteFeed.id.toString()] ?: localFeedsByLink[remoteFeed.feedUrl]

      val iconDataUri = fetchedIconsByFeedId[remoteFeed.id]

      val feedId =
        if (localFeed != null) {
          val resolvedIcon = iconDataUri ?: localFeed.icon
          if (
            localFeed.remoteId != remoteFeed.id.toString() ||
              localFeed.name != remoteFeed.title ||
              localFeed.link != remoteFeed.feedUrl ||
              localFeed.homepageLink != remoteFeed.siteUrl ||
              localFeed.icon != resolvedIcon ||
              localFeed.isPaused != remoteFeed.disabled
          ) {
            syncRepository.upsertFeeds(
              listOf(
                localFeed.copy(
                  name = remoteFeed.title,
                  link = remoteFeed.feedUrl,
                  homepageLink = remoteFeed.siteUrl,
                  remoteId = remoteFeed.id.toString(),
                  lastUpdatedAt = syncStartTime,
                  isDeleted = false,
                  icon = resolvedIcon,
                  isPaused = remoteFeed.disabled,
                )
              )
            )
          }

          if (localFeed.remoteId != remoteFeed.id.toString()) {
            syncRepository.updateFeedRemoteId(remoteFeed.id.toString(), localFeed.id, syncStartTime)
          }

          localFeed.id
        } else {
          feedRepository
            .upsertFeedWithPosts(
              feedPayload =
                FeedPayload(
                  name = remoteFeed.title,
                  icon = iconDataUri ?: "",
                  description = "",
                  homepageLink = remoteFeed.siteUrl,
                  link = remoteFeed.feedUrl,
                  posts = emptyFlow(),
                ),
              alwaysFetchSourceArticle = alwaysFetchSourceArticle,
              updateFeed = true,
              updateWidgets = false,
              fetchedAt = null,
            )
            .also {
              newRemoteFeedIds.add(remoteFeed.id)
              syncRepository.updateFeedRemoteId(remoteFeed.id.toString(), it, syncStartTime)
            }
        }

      remoteHealthUpdates.add(remoteFeed.toHealthUpdate(feedId))

      // Sync category
      val category = remoteFeed.category

      val localGroup =
        localGroupsByRemoteId[category.id.toString()] ?: localGroupsByName[category.title]

      val groupId =
        if (localGroup != null) {
          if (localGroup.remoteId != category.id.toString() || localGroup.name != category.title) {
            feedGroupRepository.upsertGroup(
              id = localGroup.id,
              name = category.title,
              pinnedAt = localGroup.pinnedAt,
              updatedAt = syncStartTime,
              isDeleted = false,
              remoteId = category.id.toString(),
            )
          }
          localGroup.id
        } else {
          feedGroupRepository.upsertGroup(
            id = nameBasedUuidOf(category.title).toString(),
            name = category.title,
            pinnedAt = null,
            updatedAt = syncStartTime,
            isDeleted = false,
            remoteId = category.id.toString(),
          )
          // Since we just upserted, we can't rely on localGroupsByRemoteId map
          feedGroupRepository.feedGroupByRemoteId(category.id.toString())!!.id
        }

      // Remove feed from all groups except the target group
      val groupsContainingFeed =
        localGroups.filter { it.feedIds.contains(feedId) && it.id != groupId }
      if (groupsContainingFeed.isNotEmpty()) {
        feedGroupRepository.removeFeedIdsFromGroups(
          groupIds = groupsContainingFeed.map { it.id }.toSet(),
          feedIds = listOf(feedId),
        )
      }

      // Add feed to the correct group
      // We can't easily use the pre-fetched localGroups for feedIds check if it changed in this
      // loop,
      // but we can check if it's already in the target group.
      val isFeedInGroup = localGroups.find { it.id == groupId }?.feedIds?.contains(feedId) ?: false
      if (!isFeedInGroup) {
        feedGroupRepository.addFeedIdsToGroups(setOf(groupId), listOf(feedId))
      }
    }

    feedRepository.applyRemoteFeedsHealth(remoteHealthUpdates)
    purgeDeletedSources()

    return newRemoteFeedIds
  }

  private suspend fun findOrCreateDefaultCategory(
    categories: List<MinifluxCategory>,
    syncStartTime: Instant,
  ): MinifluxCategory {
    val category =
      categories.find { it.title.equals(DEFAULT_CATEGORY_TITLE, ignoreCase = true) }
        ?: minifluxSource.addCategory(DEFAULT_CATEGORY_TITLE)

    feedGroupRepository.upsertGroup(
      id = nameBasedUuidOf(category.title).toString(),
      name = category.title,
      pinnedAt = null,
      updatedAt = syncStartTime,
      isDeleted = false,
      remoteId = category.id.toString(),
    )

    return category
  }
}

internal fun MinifluxFeed.toHealthUpdate(feedId: String): RemoteFeedHealthUpdate {
  val errorCount = parsingErrorCount.toLong().coerceAtLeast(0L)
  val errorMessage = parsingErrorMessage.trim().takeIf { it.isNotBlank() }
  val errorType =
    if (errorCount > 0L || errorMessage != null) {
      FeedFetchErrorType.SERVER_PARSING_ERROR
    } else {
      null
    }
  val parsedCheckedAt =
    checkedAt?.dateStringToEpochMillis()?.takeIf { it > 0L }?.let(Instant::fromEpochMilliseconds)

  return RemoteFeedHealthUpdate(
    feedId = feedId,
    consecutiveFetchErrors = errorCount,
    checkedAt = parsedCheckedAt,
    errorType = errorType,
    errorMessage = errorMessage,
    isPaused = disabled,
  )
}
