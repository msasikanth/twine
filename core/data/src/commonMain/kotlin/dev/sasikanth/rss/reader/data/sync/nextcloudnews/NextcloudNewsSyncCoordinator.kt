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
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudNewsItem
import dev.sasikanth.rss.reader.core.network.FullArticleFetcher
import dev.sasikanth.rss.reader.core.network.nextcloudnews.NextcloudNewsSource
import dev.sasikanth.rss.reader.core.network.parser.common.ArticleHtmlParser
import dev.sasikanth.rss.reader.data.refreshpolicy.RefreshPolicy
import dev.sasikanth.rss.reader.data.repository.BookmarkRepository
import dev.sasikanth.rss.reader.data.repository.DatabaseMaintenanceRepository
import dev.sasikanth.rss.reader.data.repository.FeedGroupRepository
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.SourceRepository
import dev.sasikanth.rss.reader.data.repository.SyncRepository
import dev.sasikanth.rss.reader.data.sync.SyncCoordinator
import dev.sasikanth.rss.reader.data.sync.SyncState
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class NextcloudNewsSyncCoordinator(
  private val nextcloudNewsSource: NextcloudNewsSource,
  private val feedRepository: FeedRepository,
  private val feedGroupRepository: FeedGroupRepository,
  private val sourceRepository: SourceRepository,
  private val postRepository: PostRepository,
  private val bookmarkRepository: BookmarkRepository,
  private val syncRepository: SyncRepository,
  private val databaseMaintenanceRepository: DatabaseMaintenanceRepository,
  private val dispatchersProvider: DispatchersProvider,
  private val articleHtmlParser: ArticleHtmlParser,
  private val refreshPolicy: RefreshPolicy,
  private val settingsRepository: SettingsRepository,
  private val fullArticleFetcher: FullArticleFetcher,
  private val widgetUpdater: WidgetUpdater,
) : SyncCoordinator {

  private companion object {
    private val FULL_STATUS_SYNC_INTERVAL = 24.hours
  }

  private val subscriptionSyncer =
    NextcloudNewsSubscriptionSyncer(
      nextcloudNewsSource = nextcloudNewsSource,
      feedRepository = feedRepository,
      feedGroupRepository = feedGroupRepository,
      sourceRepository = sourceRepository,
      syncRepository = syncRepository,
      refreshPolicy = refreshPolicy,
      settingsRepository = settingsRepository,
    )

  private val itemSyncer =
    NextcloudNewsItemSyncer(
      nextcloudNewsSource = nextcloudNewsSource,
      feedRepository = feedRepository,
      postRepository = postRepository,
      bookmarkRepository = bookmarkRepository,
      syncRepository = syncRepository,
      dispatchersProvider = dispatchersProvider,
      articleHtmlParser = articleHtmlParser,
      settingsRepository = settingsRepository,
      fullArticleFetcher = fullArticleFetcher,
    )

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

      val newRemoteFeedIds = subscriptionSyncer.syncSubscriptions(syncStartTime)
      updateSyncState(SyncState.InProgress(0.3f))

      if (isInitialSync) {
        val existingLatestId = syncRepository.latestPostRemoteId()?.toLongOrNull()
        val existingEarliestId = syncRepository.earliestPostRemoteId()?.toLongOrNull()
        val resumedInitialSync = existingLatestId != null
        if (existingLatestId != null) {
          itemSyncer.syncNewerArticlesGlobal(afterItemId = existingLatestId)
        }
        itemSyncer.syncAllArticlesGlobal(
          startOffset = existingEarliestId ?: 0L,
          onProgress = { pageCount ->
            val progress = 0.3f + (0.65f * (pageCount.toFloat() / (pageCount + 2f)))
            updateSyncState(SyncState.InProgress(progress))
          },
        )
        if (resumedInitialSync) {
          val starredIds = itemSyncer.syncStarredArticles(allowFullContentDownload = false)
          itemSyncer.syncStatuses(isInitialSync = true, starredIds = starredIds)
        }
        refreshPolicy.updateLastSyncedAt()
        refreshPolicy.updateLastFullStatusSyncAt(syncStartTime)
        refreshPolicy.updateLastRefreshedAt()
        databaseMaintenanceRepository.optimizeDatabase()
      } else {
        val fetchedForNewFeeds = mutableListOf<NextcloudNewsItem>()
        newRemoteFeedIds.forEach { remoteFeedId ->
          fetchedForNewFeeds +=
            itemSyncer.syncArticlesForFeed(remoteFeedId, allowFullContentDownload = false)
        }
        val lastModified = lastSyncedAt.minus(24.hours).epochSeconds.coerceAtLeast(0L)
        val updated =
          nextcloudNewsSource.updatedItems(
            lastModified = lastModified,
            type = NextcloudNewsSource.LIST_TYPE_ALL,
            id = 0L,
          )
        val insertedUpdatedRemoteIds =
          itemSyncer.upsertItems(updated, allowFullContentDownload = allowFullContentDownload)
        if (insertedUpdatedRemoteIds.isNotEmpty()) {
          itemSyncer.reconcileItemsStatuses(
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
          val starredIds = itemSyncer.syncStarredArticles(allowFullContentDownload = false)
          itemSyncer.syncStatuses(isInitialSync = false, starredIds = starredIds)
          refreshPolicy.updateLastFullStatusSyncAt(syncStartTime)
        } else {
          itemSyncer.reconcileItemsStatuses(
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

      val feed = withContext(dispatchersProvider.databaseRead) { feedRepository.feed(feedId) }
      val remoteFeedId = feed?.remoteId?.toLongOrNull()
      if (feed != null && remoteFeedId != null) {
        val syncStartTime = Clock.System.now()
        try {
          val remoteFeed = nextcloudNewsSource.feeds().feeds.find { it.id == remoteFeedId }
          if (remoteFeed != null) {
            feedRepository.applyRemoteFeedsHealth(
              listOf(remoteFeed.toHealthUpdate(feed.id, syncStartTime))
            )
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Logger.w(e) { "Nextcloud News failed to fetch feed metadata for feed: $feedId" }
        }

        val latestRemoteId = syncRepository.latestPostRemoteIdForFeed(feed.id)?.toLongOrNull()
        if (latestRemoteId != null) {
          itemSyncer.syncNewerArticlesForFeed(remoteFeedId, latestRemoteId)
        } else {
          itemSyncer.syncArticlesForFeed(remoteFeedId)
        }

        val lastSyncedAt = refreshPolicy.fetchLastSyncedAt()
        val lastModified = (lastSyncedAt?.minus(24.hours)?.epochSeconds ?: 0L).coerceAtLeast(0L)
        val updated =
          nextcloudNewsSource.updatedItems(
            lastModified = lastModified,
            type = NextcloudNewsSource.LIST_TYPE_FEED,
            id = remoteFeedId,
          )
        val insertedUpdatedRemoteIds = itemSyncer.upsertItems(updated)
        if (insertedUpdatedRemoteIds.isNotEmpty()) {
          itemSyncer.reconcileItemsStatuses(
            updated.filter { it.id.toString() in insertedUpdatedRemoteIds },
            isInitialSync = true,
          )
        }
        itemSyncer.reconcileItemsStatuses(updated, isInitialSync = !hasLastRefreshedAt)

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
    itemSyncer.pushStatusChanges()
    subscriptionSyncer.pushFeedChanges(syncStartTime)
    subscriptionSyncer.pushFolderChanges(syncStartTime)
    subscriptionSyncer.purgeDeletedSources()
  }

  private suspend fun pushChangesForFeed(feedId: String) {
    itemSyncer.pushStatusChanges(feedId)
  }

  private fun updateSyncState(newState: SyncState) {
    _syncState.value = newState
  }
}
