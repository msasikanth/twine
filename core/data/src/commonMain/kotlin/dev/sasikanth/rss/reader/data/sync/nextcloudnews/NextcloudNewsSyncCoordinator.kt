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
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.FeedFetchErrorType
import dev.sasikanth.rss.reader.core.model.local.Post
import dev.sasikanth.rss.reader.core.model.local.normalizePostAuthors
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.model.remote.PostPayload
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudNewsFeed
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudNewsItem
import dev.sasikanth.rss.reader.core.network.FullArticleFetcher
import dev.sasikanth.rss.reader.core.network.FullArticleUnavailableException
import dev.sasikanth.rss.reader.core.network.nextcloudnews.NextcloudNewsSource
import dev.sasikanth.rss.reader.core.network.parser.common.ArticleHtmlParser
import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import dev.sasikanth.rss.reader.data.refreshpolicy.RefreshPolicy
import dev.sasikanth.rss.reader.data.repository.RemoteFeedHealthUpdate
import dev.sasikanth.rss.reader.data.repository.RssRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.sync.SyncCoordinator
import dev.sasikanth.rss.reader.data.sync.SyncState
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import dev.sasikanth.rss.reader.util.decodeHTMLString
import dev.sasikanth.rss.reader.util.nameBasedUuidOf
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class NextcloudNewsSyncCoordinator(
  private val nextcloudNewsSource: NextcloudNewsSource,
  private val rssRepository: RssRepository,
  private val dispatchersProvider: DispatchersProvider,
  private val articleHtmlParser: ArticleHtmlParser,
  private val refreshPolicy: RefreshPolicy,
  private val settingsRepository: SettingsRepository,
  private val fullArticleFetcher: FullArticleFetcher,
  private val widgetUpdater: WidgetUpdater,
) : SyncCoordinator {

  private companion object {
    private const val ARTICLE_PAGE_SIZE = 200
    private const val LOCAL_POSTS_PAGE_SIZE = 1000
    private const val STATUS_BATCH_SIZE = 500
    private val FULL_STATUS_SYNC_INTERVAL = 24.hours
    private val AUDIO_FILE_EXTENSIONS = listOf(".mp3", ".m4a", ".ogg", ".aac", ".opus", ".wav")
  }

  private val syncMutex = Mutex()
  private val _syncState = MutableStateFlow<SyncState>(SyncState.Idle)
  override val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

  override suspend fun pull(): Boolean = pull(isManual = false)

  override suspend fun pull(isManual: Boolean): Boolean {
    return withContext(dispatchersProvider.io) {
      syncMutex.withLock { pullInternal(isManual = isManual) }
    }
  }

  override suspend fun pullBackground(): Boolean {
    return withContext(dispatchersProvider.io) {
      syncMutex.withLock { pullInternal(allowFullContentDownload = false, isManual = false) }
    }
  }

  override suspend fun pull(feedIds: List<String>): Boolean {
    return withContext(dispatchersProvider.io) {
      syncMutex.withLock {
        val hasLastRefreshedAt = refreshPolicy.hasLastRefreshedAt()
        feedIds.forEach { feedId -> pullFeedInternal(feedId) }
        if (!hasLastRefreshedAt) {
          refreshPolicy.updateLastRefreshedAt()
        }
        true
      }
    }
  }

  override suspend fun pull(feedId: String): Boolean {
    return withContext(dispatchersProvider.io) { syncMutex.withLock { pullFeedInternal(feedId) } }
  }

  override suspend fun push(): Boolean {
    return withContext(dispatchersProvider.io) {
      syncMutex.withLock {
        try {
          pushChanges()
          true
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Logger.e(e) { "Nextcloud News push failed" }
          false
        }
      }
    }
  }

  private suspend fun pullInternal(
    allowFullContentDownload: Boolean = true,
    isManual: Boolean = false,
  ): Boolean {
    return try {
      val syncStartTime = Clock.System.now()
      val lastSyncedAt = refreshPolicy.fetchLastSyncedAt()
      val isInitialSync = lastSyncedAt == null
      val hasLastRefreshedAt = refreshPolicy.hasLastRefreshedAt()
      updateSyncState(SyncState.InProgress(0f))

      pushChanges(syncStartTime)

      val newRemoteFeedIds = syncSubscriptions(syncStartTime)
      updateSyncState(SyncState.InProgress(0.3f))

      if (isInitialSync) {
        val existingLatestId = rssRepository.latestPostRemoteId()?.toLongOrNull()
        val existingEarliestId = rssRepository.earliestPostRemoteId()?.toLongOrNull()
        val resumedInitialSync = existingLatestId != null
        if (existingLatestId != null) {
          syncNewerArticlesGlobal(afterItemId = existingLatestId)
        }
        syncAllArticlesGlobal(
          startOffset = existingEarliestId ?: 0L,
          onProgress = { pageCount ->
            val progress = 0.3f + (0.65f * (pageCount.toFloat() / (pageCount + 2f)))
            updateSyncState(SyncState.InProgress(progress))
          },
        )
        if (resumedInitialSync) {
          val starredIds = syncStarredArticles(allowFullContentDownload = false)
          syncStatuses(isInitialSync = true, starredIds = starredIds)
        }
        refreshPolicy.updateLastSyncedAt()
        refreshPolicy.updateLastFullStatusSyncAt(syncStartTime)
        refreshPolicy.updateLastRefreshedAt()
        rssRepository.optimizeDatabase()
      } else {
        val fetchedForNewFeeds = mutableListOf<NextcloudNewsItem>()
        newRemoteFeedIds.forEach { remoteFeedId ->
          fetchedForNewFeeds += syncArticlesForFeed(remoteFeedId, allowFullContentDownload = false)
        }
        val lastModified = lastSyncedAt.minus(24.hours).epochSeconds.coerceAtLeast(0L)
        val updated =
          nextcloudNewsSource.updatedItems(
            lastModified = lastModified,
            type = NextcloudNewsSource.LIST_TYPE_ALL,
            id = 0L,
          )
        val insertedUpdatedRemoteIds =
          upsertItems(updated, allowFullContentDownload = allowFullContentDownload)
        if (insertedUpdatedRemoteIds.isNotEmpty()) {
          reconcileItemsStatuses(
            updated.filter { it.id.toString() in insertedUpdatedRemoteIds },
            isInitialSync = true,
          )
        }

        val lastFullStatusSyncAt = refreshPolicy.fetchLastFullStatusSyncAt()
        val shouldRunFullStatusSync =
          isManual ||
            lastFullStatusSyncAt == null ||
            (syncStartTime - lastFullStatusSyncAt) >= FULL_STATUS_SYNC_INTERVAL

        if (shouldRunFullStatusSync) {
          val starredIds = syncStarredArticles(allowFullContentDownload = false)
          syncStatuses(isInitialSync = false, starredIds = starredIds)
          refreshPolicy.updateLastFullStatusSyncAt(syncStartTime)
        } else {
          reconcileItemsStatuses(
            (fetchedForNewFeeds + updated).distinctBy { it.id },
            isInitialSync = false,
          )
        }

        refreshPolicy.updateLastSyncedAt()

        if (!hasLastRefreshedAt) {
          refreshPolicy.updateLastRefreshedAt()
        }
      }

      updateSyncState(SyncState.Complete)
      widgetUpdater.updateUnreadWidget()
      true
    } catch (e: CancellationException) {
      updateSyncState(SyncState.Idle)
      throw e
    } catch (e: Exception) {
      Logger.e(e) { "Nextcloud News pull failed: $e" }
      updateSyncState(SyncState.Error(e))
      false
    }
  }

  private suspend fun pullFeedInternal(feedId: String): Boolean {
    return try {
      val hasLastRefreshedAt = refreshPolicy.hasLastRefreshedAt()
      updateSyncState(SyncState.InProgress(0f))

      pushChangesForFeed(feedId)

      val feed = withContext(dispatchersProvider.databaseRead) { rssRepository.feed(feedId) }
      val remoteFeedId = feed?.remoteId?.toLongOrNull()
      if (feed != null && remoteFeedId != null) {
        val syncStartTime = Clock.System.now()
        try {
          val remoteFeed = nextcloudNewsSource.feeds().feeds.find { it.id == remoteFeedId }
          if (remoteFeed != null) {
            rssRepository.applyRemoteFeedsHealth(
              listOf(remoteFeed.toHealthUpdate(feed.id, syncStartTime))
            )
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Logger.w(e) { "Nextcloud News failed to fetch feed metadata for feed: $feedId" }
        }

        val latestRemoteId = rssRepository.latestPostRemoteIdForFeed(feed.id)?.toLongOrNull()
        if (latestRemoteId != null) {
          syncNewerArticlesForFeed(remoteFeedId, latestRemoteId)
        } else {
          syncArticlesForFeed(remoteFeedId)
        }

        val lastSyncedAt = refreshPolicy.fetchLastSyncedAt()
        val lastModified = (lastSyncedAt?.minus(24.hours)?.epochSeconds ?: 0L).coerceAtLeast(0L)
        val updated =
          nextcloudNewsSource.updatedItems(
            lastModified = lastModified,
            type = NextcloudNewsSource.LIST_TYPE_FEED,
            id = remoteFeedId,
          )
        val insertedUpdatedRemoteIds = upsertItems(updated)
        if (insertedUpdatedRemoteIds.isNotEmpty()) {
          reconcileItemsStatuses(
            updated.filter { it.id.toString() in insertedUpdatedRemoteIds },
            isInitialSync = true,
          )
        }
        reconcileItemsStatuses(updated, isInitialSync = !hasLastRefreshedAt)

        if (!hasLastRefreshedAt) {
          refreshPolicy.updateLastRefreshedAt()
        }
        updateSyncState(SyncState.Complete)
        widgetUpdater.updateUnreadWidget()
      } else {
        pullInternal()
      }

      true
    } catch (e: CancellationException) {
      updateSyncState(SyncState.Idle)
      throw e
    } catch (e: Exception) {
      Logger.e(e) { "Nextcloud News pull failed for feed: $feedId" }
      updateSyncState(SyncState.Error(e))
      false
    }
  }

  private suspend fun pushChanges(syncStartTime: Instant = Clock.System.now()) {
    pushStatusChanges()
    pushFeedChanges(syncStartTime)
    pushFolderChanges(syncStartTime)
    purgeDeletedSources()
  }

  private suspend fun pushChangesForFeed(feedId: String) {
    pushStatusChanges(feedId)
  }

  private suspend fun purgeDeletedSources() {
    val feedGroups = rssRepository.allFeedGroupsBlocking()
    val feeds = rssRepository.allFeedsBlocking()
    val localSources = feeds + feedGroups

    val toDelete = localSources.filter { it.isDeleted }.toSet()
    if (toDelete.isNotEmpty()) {
      rssRepository.deleteSources(toDelete)
    }
  }

  private suspend fun pushFeedChanges(syncStartTime: Instant) {
    val localFeeds = rssRepository.allFeedsBlocking()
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
      val localGroups = rssRepository.allFeedGroupsBlocking()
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
          rssRepository.updateFeedRemoteId(remoteFeed.id.toString(), feed.id, syncStartTime)
          rssRepository.updateFeedSyncError(feed.id, null)
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Logger.e(e) { "Failed to add feed to Nextcloud News: ${feed.link}" }
          rssRepository.updateFeedSyncError(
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
          rssRepository.updateFeedLastUpdatedAt(feed.id, syncStartTime)
        }
      }
    }
  }

  private suspend fun pushFolderChanges(syncStartTime: Instant) {
    val localGroups = rssRepository.allFeedGroupsBlocking()
    val localFeeds = rssRepository.allFeedsBlocking()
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
          rssRepository.updateFeedGroupRemoteId(remoteFolder.id.toString(), group.id, syncStartTime)
        } else if (remoteFolderId != null && group.updatedAt > lastSyncedAt) {
          updatedGroupRemoteIds.add(remoteFolderId)
          if (remoteFoldersById[remoteFolderId]?.name != group.name) {
            nextcloudNewsSource.renameFolder(remoteFolderId, group.name)
            rssRepository.updateFeedGroupUpdatedAt(group.id, syncStartTime)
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
          rssRepository.updateFeedLastUpdatedAt(localFeed.id, syncStartTime)
        }
      }
  }

  private suspend fun syncSubscriptions(syncStartTime: Instant): List<Long> {
    val remoteFeeds = nextcloudNewsSource.feeds().feeds
    val remoteFolders = nextcloudNewsSource.folders()
    val localFeeds = rssRepository.allFeedsBlocking()
    val localGroups = rssRepository.allFeedGroupsBlocking()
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
        rssRepository.removeFeed(localFeed.id)
      }
    }

    val remoteFolderIds = remoteFolders.map { it.id.toString() }.toSet()

    localGroups.forEach { localGroup ->
      if (
        !localGroup.isDeleted &&
          localGroup.remoteId != null &&
          localGroup.remoteId !in remoteFolderIds
      ) {
        rssRepository.markSourcesAsDeleted(setOf(localGroup))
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
            rssRepository.upsertGroup(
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
          rssRepository.upsertGroup(
            id = newGroupId,
            name = folder.name,
            pinnedAt = null,
            updatedAt = syncStartTime,
            isDeleted = false,
            remoteId = folderRemoteId,
          )
          rssRepository.feedGroupByRemoteId(folderRemoteId)?.id ?: newGroupId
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
            rssRepository.upsertFeeds(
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
            rssRepository.updateFeedRemoteId(remoteIdString, localFeed.id, syncStartTime)
          }

          localFeed.id
        } else {
          rssRepository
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
              rssRepository.updateFeedRemoteId(remoteIdString, it, syncStartTime)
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
        rssRepository.removeFeedIdsFromGroups(
          groupIds = groupsContainingFeed.map { it.id }.toSet(),
          feedIds = listOf(feedId),
        )
      }

      if (targetGroupId != null) {
        val isFeedInGroup =
          localGroups.find { it.id == targetGroupId }?.feedIds?.contains(feedId) ?: false
        if (!isFeedInGroup) {
          rssRepository.addFeedIdsToGroups(setOf(targetGroupId), listOf(feedId))
        }
      }
    }

    rssRepository.applyRemoteFeedsHealth(remoteHealthUpdates)
    purgeDeletedSources()

    return newRemoteFeedIds
  }

  private suspend fun syncArticlesForFeed(
    feedRemoteId: Long,
    allowFullContentDownload: Boolean = true,
  ): List<NextcloudNewsItem> {
    val fetched = mutableListOf<NextcloudNewsItem>()
    var offset = 0L
    while (true) {
      val items =
        nextcloudNewsSource.items(
          type = NextcloudNewsSource.LIST_TYPE_FEED,
          id = feedRemoteId,
          batchSize = ARTICLE_PAGE_SIZE,
          offset = offset,
          getRead = true,
          oldestFirst = false,
        )
      if (items.isEmpty()) break

      fetched += items
      val insertedRemoteIds =
        upsertItems(items, allowFullContentDownload = allowFullContentDownload)
      if (insertedRemoteIds.isNotEmpty()) {
        reconcileItemsStatuses(
          items.filter { it.id.toString() in insertedRemoteIds },
          isInitialSync = true,
        )
      }

      if (items.size < ARTICLE_PAGE_SIZE) break
      val nextOffset = items.minOf { it.id }
      if (offset != 0L && nextOffset >= offset) break
      offset = nextOffset
    }
    return fetched
  }

  private suspend fun syncAllArticlesGlobal(
    startOffset: Long = 0L,
    onProgress: (pageCount: Int) -> Unit = {},
  ) {
    var offset = startOffset
    var pageCount = 0
    while (true) {
      val items =
        nextcloudNewsSource.items(
          type = NextcloudNewsSource.LIST_TYPE_ALL,
          id = 0L,
          batchSize = ARTICLE_PAGE_SIZE,
          offset = offset,
          getRead = true,
          oldestFirst = false,
        )
      if (items.isEmpty()) break

      upsertItems(items, allowFullContentDownload = false)
      reconcileItemsStatuses(items, isInitialSync = true)
      pageCount++
      onProgress(pageCount)

      if (items.size < ARTICLE_PAGE_SIZE) break
      val nextOffset = items.minOf { it.id }
      if (offset != 0L && nextOffset >= offset) break
      offset = nextOffset
    }
  }

  private suspend fun syncNewerArticlesGlobal(afterItemId: Long) {
    var offset = afterItemId
    while (true) {
      val items =
        nextcloudNewsSource.items(
          type = NextcloudNewsSource.LIST_TYPE_ALL,
          id = 0L,
          batchSize = ARTICLE_PAGE_SIZE,
          offset = offset,
          getRead = true,
          oldestFirst = true,
        )
      if (items.isEmpty()) break

      upsertItems(items, allowFullContentDownload = false)
      reconcileItemsStatuses(items, isInitialSync = true)

      if (items.size < ARTICLE_PAGE_SIZE) break
      val nextOffset = items.maxOf { it.id }
      if (nextOffset <= offset) break
      offset = nextOffset
    }
  }

  private suspend fun syncNewerArticlesForFeed(feedRemoteId: Long, afterItemId: Long): Boolean {
    var hasNewArticles = false
    var offset = afterItemId
    while (true) {
      val items =
        nextcloudNewsSource.items(
          type = NextcloudNewsSource.LIST_TYPE_FEED,
          id = feedRemoteId,
          batchSize = ARTICLE_PAGE_SIZE,
          offset = offset,
          getRead = true,
          oldestFirst = true,
        )
      if (items.isEmpty()) break

      val insertedRemoteIds = upsertItems(items)
      if (insertedRemoteIds.isNotEmpty()) {
        hasNewArticles = true
        reconcileItemsStatuses(
          items.filter { it.id.toString() in insertedRemoteIds },
          isInitialSync = true,
        )
      }

      if (items.size < ARTICLE_PAGE_SIZE) break
      val nextOffset = items.maxOf { it.id }
      if (nextOffset <= offset) break
      offset = nextOffset
    }
    return hasNewArticles
  }

  private suspend fun upsertItems(
    items: List<NextcloudNewsItem>,
    allowFullContentDownload: Boolean = true,
  ): Set<String> {
    if (items.isEmpty()) return emptySet()

    val insertedRemoteIds = mutableSetOf<String>()
    val downloadFullContent =
      allowFullContentDownload && settingsRepository.downloadFullContent.first()

    val remoteIds = items.map { it.id.toString() }.toSet()
    val urls =
      items
        .map { item ->
          item.url?.takeIf { it.isNotBlank() }
            ?: item.guid.takeIf { it.isNotBlank() }
            ?: item.id.toString()
        }
        .toSet()
    val feedRemoteIds = items.map { it.feedId.toString() }.toSet()

    val existingPostsByRemoteId =
      rssRepository.postsByRemoteIds(remoteIds).associateBy { it.remoteId }
    val existingPostsByLink = rssRepository.postsByLinks(urls).associateBy { it.link }
    val existingFeeds =
      withContext(dispatchersProvider.databaseRead) {
          rssRepository.feedsByRemoteIds(feedRemoteIds)
        }
        .associateBy { it.remoteId }

    val newItems =
      mutableListOf<
        Triple<NextcloudNewsItem, String, dev.sasikanth.rss.reader.core.model.local.Feed>
      >()
    items.forEach { item ->
      val remoteId = item.id.toString()
      val postLink =
        item.url?.takeIf { it.isNotBlank() } ?: item.guid.takeIf { it.isNotBlank() } ?: remoteId
      val localPost = existingPostsByRemoteId[remoteId] ?: existingPostsByLink[postLink]

      if (localPost != null) {
        if (localPost.remoteId != remoteId) {
          rssRepository.updatePostRemoteId(remoteId, localPost.id)
        }
      } else {
        val feed = existingFeeds[item.feedId.toString()]
        if (feed != null) {
          newItems.add(Triple(item, postLink, feed))
        }
      }
    }

    val parsedContents =
      if (newItems.isNotEmpty()) {
        withContext(dispatchersProvider.default) {
          newItems
            .map { (item, _, _) -> async { articleHtmlParser.parse(item.body.orEmpty()) } }
            .awaitAll()
        }
      } else {
        emptyList()
      }

    val postsToUpsertByFeed = mutableMapOf<String, MutableList<PostPayload>>()
    newItems.forEachIndexed { index, (item, postLink, feed) ->
      val remoteId = item.id.toString()
      val rawBody = item.body.orEmpty()
      val htmlContent = parsedContents[index]
      val audioUrl =
        item.enclosureLink?.takeIf { isAudioEnclosure(it, item.enclosureMime) }
          ?: htmlContent?.audioUrl
      val enclosureImage =
        item.enclosureLink?.takeIf {
          it.isNotBlank() && item.enclosureMime?.startsWith("image/", ignoreCase = true) == true
        }
      val isVideoPost = UrlUtils.videoProviderName(postLink) != null
      val fullContentResult =
        if (
          downloadFullContent && postLink.isNotBlank() && audioUrl.isNullOrBlank() && !isVideoPost
        ) {
          fullArticleFetcher.fetch(postLink)
        } else {
          null
        }
      val postPubDateInMillis = item.pubDate?.takeIf { it > 0L }?.times(1000L)
      val postPayload =
        PostPayload(
          title = item.title?.decodeHTMLString().orEmpty(),
          link = postLink,
          description =
            htmlContent?.textContent?.takeIf { it.isNotBlank() } ?: item.mediaDescription.orEmpty(),
          rawContent = htmlContent?.cleanedHtml ?: rawBody,
          imageUrl =
            enclosureImage
              ?: item.mediaThumbnail?.takeIf { it.isNotBlank() }
              ?: UrlUtils.upgradeYouTubeThumbnail(htmlContent?.heroImage)
              ?: UrlUtils.youTubeThumbnail(postLink),
          audioUrl = audioUrl,
          date = postPubDateInMillis ?: Clock.System.now().toEpochMilliseconds(),
          commentsLink = null,
          fullContent = fullContentResult?.getOrNull(),
          fullContentUnavailable =
            fullContentResult?.exceptionOrNull() is FullArticleUnavailableException,
          isDateParsedCorrectly = postPubDateInMillis != null,
          remoteId = remoteId,
          authors = normalizePostAuthors(listOf(item.author?.decodeHTMLString())),
        )

      postsToUpsertByFeed.getOrPut(feed.id) { mutableListOf() }.add(postPayload)
      insertedRemoteIds.add(remoteId)
    }

    postsToUpsertByFeed.forEach { (feedId, posts) ->
      val feed = existingFeeds.values.find { it.id == feedId }!!
      rssRepository.upsertFeedWithPosts(
        feedPayload =
          FeedPayload(
            name = feed.name,
            icon = feed.icon,
            description = feed.description,
            homepageLink = feed.homepageLink,
            link = feed.link,
            posts = flowOf(*posts.toTypedArray()),
            coverArtUrl = feed.coverArtUrl,
          ),
        feedId = feed.id,
        updateFeed = false,
        updateWidgets = false,
      )
    }

    return insertedRemoteIds
  }

  private suspend fun syncStarredArticles(allowFullContentDownload: Boolean = true): Set<String> {
    val starredIds = mutableSetOf<String>()
    var offset = 0L
    while (true) {
      val items =
        nextcloudNewsSource.items(
          type = NextcloudNewsSource.LIST_TYPE_STARRED,
          id = 0L,
          batchSize = ARTICLE_PAGE_SIZE,
          offset = offset,
          getRead = true,
          oldestFirst = false,
        )
      if (items.isEmpty()) break

      starredIds.addAll(items.map { it.id.toString() })
      val insertedRemoteIds =
        upsertItems(items, allowFullContentDownload = allowFullContentDownload)
      if (insertedRemoteIds.isNotEmpty()) {
        reconcileItemsStatuses(
          items.filter { it.id.toString() in insertedRemoteIds },
          isInitialSync = true,
        )
      }

      if (items.size < ARTICLE_PAGE_SIZE) break
      val nextOffset = items.minOf { it.id }
      if (offset != 0L && nextOffset >= offset) break
      offset = nextOffset
    }
    return starredIds
  }

  private suspend fun fetchUnreadItemIds(): Set<String> {
    val unreadIds = mutableSetOf<String>()
    var offset = 0L
    while (true) {
      val items =
        nextcloudNewsSource.items(
          type = NextcloudNewsSource.LIST_TYPE_UNREAD,
          id = 0L,
          batchSize = ARTICLE_PAGE_SIZE,
          offset = offset,
          getRead = true,
          oldestFirst = false,
        )
      if (items.isEmpty()) break

      unreadIds.addAll(items.map { it.id.toString() })

      if (items.size < ARTICLE_PAGE_SIZE) break
      val nextOffset = items.minOf { it.id }
      if (offset != 0L && nextOffset >= offset) break
      offset = nextOffset
    }
    return unreadIds
  }

  private suspend fun syncStatuses(isInitialSync: Boolean = false, starredIds: Set<String>) {
    val unreadIds = fetchUnreadItemIds()

    var localOffset = 0L
    var localPosts: List<Post>
    do {
      localPosts =
        rssRepository.postsWithRemoteIdPaged(
          limit = LOCAL_POSTS_PAGE_SIZE.toLong(),
          offset = localOffset,
        )

      val toMarkRead = mutableSetOf<String>()
      val toMarkUnread = mutableSetOf<String>()
      val toBookmark = mutableSetOf<String>()
      val toUnbookmark = mutableSetOf<String>()
      val toUpdateSyncedAt = mutableSetOf<String>()

      localPosts.forEach { post ->
        val remoteRead = post.remoteId !in unreadIds
        val remoteBookmarked = post.remoteId in starredIds

        if (post.syncedAt >= post.updatedAt) {
          var changed = false
          if (post.read != remoteRead) {
            if (remoteRead) toMarkRead.add(post.id) else toMarkUnread.add(post.id)
            changed = true
          }
          if (post.bookmarked != remoteBookmarked) {
            if (remoteBookmarked) toBookmark.add(post.id) else toUnbookmark.add(post.id)
            changed = true
          }

          if (changed) {
            toUpdateSyncedAt.add(post.id)
          }
        }
      }

      if (toMarkRead.isNotEmpty()) {
        rssRepository.updatePostReadStatus(toMarkRead, read = true, recordHistory = !isInitialSync)
      }
      if (toMarkUnread.isNotEmpty()) {
        rssRepository.updatePostReadStatus(
          toMarkUnread,
          read = false,
          recordHistory = !isInitialSync,
        )
      }
      if (toBookmark.isNotEmpty()) {
        rssRepository.updateBookmarkStatus(toBookmark, bookmarked = true)
      }
      if (toUnbookmark.isNotEmpty()) {
        rssRepository.updateBookmarkStatus(toUnbookmark, bookmarked = false)
      }
      if (toUpdateSyncedAt.isNotEmpty()) {
        rssRepository.updatePostSyncedAt(toUpdateSyncedAt, Clock.System.now())
      }

      localOffset += localPosts.size
    } while (localPosts.size >= LOCAL_POSTS_PAGE_SIZE)
  }

  private suspend fun reconcileItemsStatuses(
    items: List<NextcloudNewsItem>,
    isInitialSync: Boolean,
  ) {
    if (items.isEmpty()) return

    val itemsByRemoteId = items.associateBy { it.id.toString() }
    val localPosts = rssRepository.postsByRemoteIds(itemsByRemoteId.keys)

    val toMarkRead = mutableSetOf<String>()
    val toMarkUnread = mutableSetOf<String>()
    val toBookmark = mutableSetOf<String>()
    val toUnbookmark = mutableSetOf<String>()
    val toUpdateSyncedAt = mutableSetOf<String>()

    localPosts.forEach { post ->
      val item = itemsByRemoteId[post.remoteId] ?: return@forEach
      if (post.syncedAt >= post.updatedAt) {
        val remoteRead = !item.unread
        val remoteBookmarked = item.starred
        var changed = false
        if (post.read != remoteRead) {
          if (remoteRead) toMarkRead.add(post.id) else toMarkUnread.add(post.id)
          changed = true
        }
        if (post.bookmarked != remoteBookmarked) {
          if (remoteBookmarked) toBookmark.add(post.id) else toUnbookmark.add(post.id)
          changed = true
        }
        if (changed) {
          toUpdateSyncedAt.add(post.id)
        }
      }
    }

    if (toMarkRead.isNotEmpty()) {
      rssRepository.updatePostReadStatus(toMarkRead, read = true, recordHistory = !isInitialSync)
    }
    if (toMarkUnread.isNotEmpty()) {
      rssRepository.updatePostReadStatus(toMarkUnread, read = false, recordHistory = !isInitialSync)
    }
    if (toBookmark.isNotEmpty()) {
      rssRepository.updateBookmarkStatus(toBookmark, bookmarked = true)
    }
    if (toUnbookmark.isNotEmpty()) {
      rssRepository.updateBookmarkStatus(toUnbookmark, bookmarked = false)
    }
    if (toUpdateSyncedAt.isNotEmpty()) {
      rssRepository.updatePostSyncedAt(toUpdateSyncedAt, Clock.System.now())
    }
  }

  private suspend fun pushStatusChanges(feedId: String? = null) {
    while (true) {
      val dirtyPosts =
        if (feedId != null) {
          rssRepository.postsWithLocalChangesForFeedPaged(
            feedId = feedId,
            limit = LOCAL_POSTS_PAGE_SIZE.toLong(),
            offset = 0,
          )
        } else {
          rssRepository.postsWithLocalChangesPaged(
            limit = LOCAL_POSTS_PAGE_SIZE.toLong(),
            offset = 0,
          )
        }

      if (dirtyPosts.isEmpty()) return

      val toMarkRead = mutableListOf<Long>()
      val toMarkUnread = mutableListOf<Long>()
      val toBookmark = mutableListOf<Long>()
      val toUnbookmark = mutableListOf<Long>()

      dirtyPosts.forEach { post ->
        val remoteId = post.remoteId?.toLongOrNull() ?: return@forEach

        if (post.read) {
          toMarkRead.add(remoteId)
        } else {
          toMarkUnread.add(remoteId)
        }

        if (post.bookmarkUpdatedAt != null && post.bookmarkUpdatedAt!! > post.syncedAt) {
          if (post.bookmarked) {
            toBookmark.add(remoteId)
          } else {
            toUnbookmark.add(remoteId)
          }
        }
      }

      toMarkRead.chunked(STATUS_BATCH_SIZE).forEach { ids ->
        nextcloudNewsSource.markItemsAsRead(ids)
      }
      toMarkUnread.chunked(STATUS_BATCH_SIZE).forEach { ids ->
        nextcloudNewsSource.markItemsAsUnread(ids)
      }
      toBookmark.chunked(STATUS_BATCH_SIZE).forEach { ids -> nextcloudNewsSource.starItems(ids) }
      toUnbookmark.chunked(STATUS_BATCH_SIZE).forEach { ids ->
        nextcloudNewsSource.unstarItems(ids)
      }

      rssRepository.updatePostsSyncedAtIfUnchanged(dirtyPosts)
    }
  }

  private fun isAudioEnclosure(enclosureLink: String?, enclosureMime: String?): Boolean {
    if (enclosureLink.isNullOrBlank()) return false
    if (enclosureMime != null) {
      return enclosureMime.startsWith("audio/", ignoreCase = true)
    }
    val path = enclosureLink.substringBefore('?').substringBefore('#')
    return AUDIO_FILE_EXTENSIONS.any { path.endsWith(it, ignoreCase = true) }
  }

  private fun NextcloudNewsFeed.toHealthUpdate(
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

  private fun updateSyncState(newState: SyncState) {
    _syncState.value = newState
  }
}
