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

package dev.sasikanth.rss.reader.data.sync.nextcloudnews

import co.touchlab.kermit.Logger
import dev.sasikanth.rss.reader.core.model.local.FeedFetchErrorType
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudNewsFeed
import dev.sasikanth.rss.reader.core.network.nextcloudnews.NextcloudNewsSource
import dev.sasikanth.rss.reader.data.refreshpolicy.RefreshPolicy
import dev.sasikanth.rss.reader.data.repository.FeedGroupRepository
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.RemoteFeedHealthUpdate
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.SourceRepository
import dev.sasikanth.rss.reader.data.repository.SyncRepository
import dev.sasikanth.rss.reader.util.nameBasedUuidOf
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Instant
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first

internal class NextcloudNewsSubscriptionSyncer(
  private val nextcloudNewsSource: NextcloudNewsSource,
  private val feedRepository: FeedRepository,
  private val feedGroupRepository: FeedGroupRepository,
  private val sourceRepository: SourceRepository,
  private val syncRepository: SyncRepository,
  private val refreshPolicy: RefreshPolicy,
  private val settingsRepository: SettingsRepository,
) {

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

    val hasFeedsToPush =
      localFeeds.any {
        (it.lastUpdatedAt ?: Instant.DISTANT_PAST) > lastSyncedAt ||
          (it.remoteId == null && !it.isDeleted && it.syncError != null)
      }
    if (!hasFeedsToPush) return

    localFeeds
      .filter {
        it.isDeleted &&
          it.remoteId != null &&
          (it.lastUpdatedAt ?: Instant.DISTANT_PAST) > lastSyncedAt
      }
      .forEach { feed -> feed.remoteId?.toLongOrNull()?.let { nextcloudNewsSource.deleteFeed(it) } }

    val newFeeds =
      localFeeds.filter {
        !it.isDeleted &&
          it.remoteId == null &&
          ((it.lastUpdatedAt ?: Instant.DISTANT_PAST) > lastSyncedAt || it.syncError != null)
      }
    if (newFeeds.isNotEmpty()) {
      val localGroups = feedGroupRepository.allFeedGroupsBlocking()
      newFeeds.forEach { feed ->
        val folderId =
          localGroups
            .firstOrNull { !it.isDeleted && it.remoteId != null && feed.id in it.feedIds }
            ?.remoteId
            ?.toLongOrNull()
        try {
          val remoteFeed = nextcloudNewsSource.addFeed(url = feed.link, folderId = folderId)
          if (feed.name.isNotBlank() && (remoteFeed.title ?: remoteFeed.url) != feed.name) {
            nextcloudNewsSource.renameFeed(remoteFeed.id, feed.name)
          }
          syncRepository.updateFeedRemoteId(remoteFeed.id.toString(), feed.id, syncStartTime)
          feedRepository.updateFeedSyncError(feed.id, null)
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Logger.e(e) { "Failed to add feed to Nextcloud News: ${feed.link}" }
          feedRepository.updateFeedSyncError(
            feed.id,
            e.message?.takeIf { it.isNotBlank() } ?: e.toString(),
          )
        }
      }
    }

    val updatedFeeds =
      localFeeds.filter {
        !it.isDeleted &&
          it.remoteId != null &&
          (it.lastUpdatedAt ?: Instant.DISTANT_PAST) > lastSyncedAt
      }
    if (updatedFeeds.isNotEmpty()) {
      val remoteFeeds = nextcloudNewsSource.feeds().feeds
      updatedFeeds.forEach { feed ->
        val remoteFeedId = feed.remoteId?.toLongOrNull() ?: return@forEach
        val remoteFeed = remoteFeeds.find { it.id == remoteFeedId }
        if (remoteFeed != null && (remoteFeed.title ?: remoteFeed.url) != feed.name) {
          nextcloudNewsSource.renameFeed(remoteFeed.id, feed.name)
          feedRepository.updateFeedLastUpdatedAt(feed.id, syncStartTime)
        }
      }
    }
  }

  suspend fun pushFolderChanges(syncStartTime: Instant) {
    val localGroups = feedGroupRepository.allFeedGroupsBlocking()
    val localFeeds = feedRepository.allFeedsBlocking()
    val lastSyncedAt = refreshPolicy.fetchLastSyncedAt() ?: Instant.DISTANT_PAST

    val hasFolderOrFeedUpdates =
      localGroups.any { it.updatedAt > lastSyncedAt } ||
        localFeeds.any {
          !it.isDeleted &&
            it.remoteId != null &&
            (it.lastUpdatedAt ?: Instant.DISTANT_PAST) > lastSyncedAt
        }
    if (!hasFolderOrFeedUpdates) return

    val remoteFeeds = nextcloudNewsSource.feeds().feeds
    val remoteFolders = nextcloudNewsSource.folders()
    val remoteFoldersById = remoteFolders.associateBy { it.id }
    val updatedGroupRemoteIds = mutableSetOf<Long>()
    val movedToRootFeedIds = mutableSetOf<Long>()

    localGroups
      .filter { it.isDeleted && it.updatedAt > lastSyncedAt }
      .forEach { group ->
        val remoteFolderId = group.remoteId?.toLongOrNull() ?: return@forEach
        // Nextcloud News deletes feeds inside a folder when the folder is deleted,
        // so move them to root first to preserve feed subscriptions.
        remoteFeeds
          .filter { it.folderId == remoteFolderId }
          .forEach { remoteFeed ->
            nextcloudNewsSource.moveFeed(remoteFeed.id, folderId = null)
            movedToRootFeedIds.add(remoteFeed.id)
          }
        nextcloudNewsSource.deleteFolder(remoteFolderId)
      }

    val localFeedToFolderMap = mutableMapOf<String, Long>()
    localGroups
      .filter { !it.isDeleted }
      .forEach { group ->
        var remoteFolderId = group.remoteId?.toLongOrNull()

        if (remoteFolderId == null && group.updatedAt > lastSyncedAt) {
          val remoteFolder = nextcloudNewsSource.addFolder(group.name)
          remoteFolderId = remoteFolder.id
          updatedGroupRemoteIds.add(remoteFolder.id)
          feedGroupRepository.updateFeedGroupRemoteId(
            remoteFolder.id.toString(),
            group.id,
            syncStartTime,
          )
        } else if (remoteFolderId != null && group.updatedAt > lastSyncedAt) {
          updatedGroupRemoteIds.add(remoteFolderId)
          if (remoteFoldersById[remoteFolderId]?.name != group.name) {
            nextcloudNewsSource.renameFolder(remoteFolderId, group.name)
            feedGroupRepository.updateFeedGroupUpdatedAt(group.id, syncStartTime)
          }
        }

        if (remoteFolderId != null) {
          group.feedIds.forEach { feedId -> localFeedToFolderMap[feedId] = remoteFolderId }
        }
      }

    val remoteFeedsMap = remoteFeeds.associateBy { it.id }
    localFeeds
      .filter { !it.isDeleted && it.remoteId != null }
      .forEach { localFeed ->
        val remoteFeedId = localFeed.remoteId?.toLongOrNull() ?: return@forEach
        val remoteFeed = remoteFeedsMap[remoteFeedId] ?: return@forEach
        val targetFolderId = localFeedToFolderMap[localFeed.id]
        val currentRemoteFolderId =
          if (remoteFeedId in movedToRootFeedIds) null else remoteFeed.folderId?.takeIf { it != 0L }
        val shouldMove =
          (localFeed.lastUpdatedAt ?: Instant.DISTANT_PAST) > lastSyncedAt ||
            (targetFolderId != null && targetFolderId in updatedGroupRemoteIds) ||
            (currentRemoteFolderId != null && currentRemoteFolderId in updatedGroupRemoteIds)

        if (currentRemoteFolderId != targetFolderId && shouldMove) {
          nextcloudNewsSource.moveFeed(remoteFeedId, targetFolderId)
          feedRepository.updateFeedLastUpdatedAt(localFeed.id, syncStartTime)
        }
      }
  }

  suspend fun syncSubscriptions(syncStartTime: Instant): List<Long> {
    val remoteFeeds = nextcloudNewsSource.feeds().feeds
    val remoteFolders = nextcloudNewsSource.folders()
    val localFeeds = feedRepository.allFeedsBlocking()
    val localGroups = feedGroupRepository.allFeedGroupsBlocking()
    val newRemoteFeedIds = mutableListOf<Long>()

    val remoteIds = remoteFeeds.map { it.id.toString() }.toSet()
    val remoteUrls = remoteFeeds.map { it.url }.toSet()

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

    val remoteFolderIds = remoteFolders.map { it.id.toString() }.toSet()

    localGroups.forEach { localGroup ->
      if (
        !localGroup.isDeleted &&
          localGroup.remoteId != null &&
          localGroup.remoteId !in remoteFolderIds
      ) {
        sourceRepository.markSourcesAsDeleted(setOf(localGroup))
      }
    }

    val localGroupsByRemoteId =
      localGroups.filter { it.remoteId != null }.associateBy { it.remoteId!! }
    val localGroupsByName = localGroups.associateBy { it.name }
    val resolvedGroupIdsByRemoteId = mutableMapOf<Long, String>()

    remoteFolders.forEach { folder ->
      val folderRemoteId = folder.id.toString()
      val localGroup = localGroupsByRemoteId[folderRemoteId] ?: localGroupsByName[folder.name]
      val groupId =
        if (localGroup != null) {
          if (
            localGroup.remoteId != folderRemoteId ||
              localGroup.name != folder.name ||
              localGroup.isDeleted
          ) {
            val effectiveUpdatedAt =
              if (syncStartTime <= localGroup.updatedAt) {
                Instant.fromEpochMilliseconds(localGroup.updatedAt.toEpochMilliseconds() + 1)
              } else {
                syncStartTime
              }
            feedGroupRepository.upsertGroup(
              id = localGroup.id,
              name = folder.name,
              pinnedAt = localGroup.pinnedAt,
              updatedAt = effectiveUpdatedAt,
              isDeleted = false,
              remoteId = folderRemoteId,
            )
          }
          localGroup.id
        } else {
          val newGroupId = nameBasedUuidOf(folder.name).toString()
          feedGroupRepository.upsertGroup(
            id = newGroupId,
            name = folder.name,
            pinnedAt = null,
            updatedAt = syncStartTime,
            isDeleted = false,
            remoteId = folderRemoteId,
          )
          feedGroupRepository.feedGroupByRemoteId(folderRemoteId)?.id ?: newGroupId
        }
      resolvedGroupIdsByRemoteId[folder.id] = groupId
    }

    val localFeedsByLink = localFeeds.associateBy { it.link }
    val localFeedsByRemoteId =
      localFeeds.filter { it.remoteId != null }.associateBy { it.remoteId!! }
    val alwaysFetchSourceArticle = settingsRepository.alwaysFetchSourceArticle.first()
    val remoteHealthUpdates = mutableListOf<RemoteFeedHealthUpdate>()

    remoteFeeds.forEach { remoteFeed ->
      val remoteIdString = remoteFeed.id.toString()
      val localFeed = localFeedsByRemoteId[remoteIdString] ?: localFeedsByLink[remoteFeed.url]
      val resolvedTitle = remoteFeed.title?.takeIf { it.isNotBlank() } ?: remoteFeed.url
      val resolvedHomepageLink = remoteFeed.link.orEmpty()
      val remoteIcon =
        remoteFeed.faviconLink?.takeIf {
          it.startsWith("http://", ignoreCase = true) ||
            it.startsWith("https://", ignoreCase = true)
        } ?: ""

      val feedId =
        if (localFeed != null) {
          val resolvedIcon = localFeed.icon.ifBlank { remoteIcon }
          if (
            localFeed.remoteId != remoteIdString ||
              localFeed.name != resolvedTitle ||
              localFeed.link != remoteFeed.url ||
              localFeed.homepageLink != resolvedHomepageLink ||
              localFeed.icon != resolvedIcon ||
              localFeed.isDeleted
          ) {
            val effectiveLastUpdatedAt =
              localFeed.lastUpdatedAt?.let { existingUpdatedAt ->
                if (syncStartTime <= existingUpdatedAt) {
                  Instant.fromEpochMilliseconds(existingUpdatedAt.toEpochMilliseconds() + 1)
                } else {
                  syncStartTime
                }
              } ?: syncStartTime
            syncRepository.upsertFeeds(
              listOf(
                localFeed.copy(
                  name = resolvedTitle,
                  link = remoteFeed.url,
                  homepageLink = resolvedHomepageLink,
                  remoteId = remoteIdString,
                  lastUpdatedAt = effectiveLastUpdatedAt,
                  isDeleted = false,
                  icon = resolvedIcon,
                )
              )
            )
          }

          if (localFeed.remoteId != remoteIdString) {
            syncRepository.updateFeedRemoteId(remoteIdString, localFeed.id, syncStartTime)
          }

          localFeed.id
        } else {
          feedRepository
            .upsertFeedWithPosts(
              feedPayload =
                FeedPayload(
                  name = resolvedTitle,
                  icon = remoteIcon,
                  description = "",
                  homepageLink = resolvedHomepageLink,
                  link = remoteFeed.url,
                  posts = emptyFlow(),
                ),
              alwaysFetchSourceArticle = alwaysFetchSourceArticle,
              updateFeed = true,
              updateWidgets = false,
              fetchedAt = null,
            )
            .also {
              newRemoteFeedIds.add(remoteFeed.id)
              syncRepository.updateFeedRemoteId(remoteIdString, it, syncStartTime)
            }
        }

      remoteHealthUpdates.add(remoteFeed.toHealthUpdate(feedId, syncStartTime))

      val targetFolderId = remoteFeed.folderId?.takeIf { it != 0L }
      val targetGroupId = targetFolderId?.let { resolvedGroupIdsByRemoteId[it] }

      val groupsContainingFeed =
        localGroups.filter {
          !it.isDeleted && it.feedIds.contains(feedId) && it.id != targetGroupId
        }
      if (groupsContainingFeed.isNotEmpty()) {
        feedGroupRepository.removeFeedIdsFromGroups(
          groupIds = groupsContainingFeed.map { it.id }.toSet(),
          feedIds = listOf(feedId),
        )
      }

      if (targetGroupId != null) {
        val isFeedInGroup =
          localGroups.find { it.id == targetGroupId }?.feedIds?.contains(feedId) ?: false
        if (!isFeedInGroup) {
          feedGroupRepository.addFeedIdsToGroups(setOf(targetGroupId), listOf(feedId))
        }
      }
    }

    feedRepository.applyRemoteFeedsHealth(remoteHealthUpdates)
    purgeDeletedSources()

    return newRemoteFeedIds
  }
}

internal fun NextcloudNewsFeed.toHealthUpdate(
  feedId: String,
  checkedAt: Instant,
): RemoteFeedHealthUpdate {
  val errorCount = updateErrorCount.toLong().coerceAtLeast(0L)
  val errorMessage = lastUpdateError?.trim()?.takeIf { it.isNotBlank() }
  val errorType =
    if (errorCount > 0L || errorMessage != null) {
      FeedFetchErrorType.SERVER_PARSING_ERROR
    } else {
      null
    }

  return RemoteFeedHealthUpdate(
    feedId = feedId,
    consecutiveFetchErrors = errorCount,
    checkedAt = checkedAt,
    errorType = errorType,
    errorMessage = errorMessage,
    isPaused = false,
  )
}
