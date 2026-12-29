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
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.network.FullArticleFetcher
import dev.sasikanth.rss.reader.core.network.miniflux.MinifluxSource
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
import dev.sasikanth.rss.reader.data.repository.UserRepository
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
class MinifluxSyncCoordinator(
  private val minifluxSource: MinifluxSource,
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
  private val userRepository: UserRepository,
  private val fullArticleFetcher: FullArticleFetcher,
  private val widgetUpdater: WidgetUpdater,
) : SyncCoordinator {

  companion object {
    private const val CHANGED_AFTER_OVERLAP_SECONDS = 3600L
    private val FULL_STATUS_SYNC_INTERVAL = 24.hours
  }

  private val subscriptionSyncer =
    MinifluxSubscriptionSyncer(
      minifluxSource = minifluxSource,
      feedRepository = feedRepository,
      feedGroupRepository = feedGroupRepository,
      sourceRepository = sourceRepository,
      syncRepository = syncRepository,
      refreshPolicy = refreshPolicy,
      settingsRepository = settingsRepository,
    )

  private val entrySyncer =
    MinifluxEntrySyncer(
      minifluxSource = minifluxSource,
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
          Logger.e(e) { "Miniflux push failed" }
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

      // 1. Push local changes
      pushChanges(syncStartTime)

      // 2. Sync Subscriptions
      val newRemoteFeedIds = subscriptionSyncer.syncSubscriptions(syncStartTime)
      updateSyncState(SyncState.InProgress(0.3f))

      // 3. Sync Articles
      var resumedInitialSync = false
      if (isInitialSync) {
        val existingLatestId = syncRepository.latestPostRemoteId()?.toLongOrNull()
        val existingEarliestId = syncRepository.earliestPostRemoteId()?.toLongOrNull()
        resumedInitialSync = existingLatestId != null
        if (existingLatestId != null) {
          entrySyncer.syncArticles(
            afterEntryId = existingLatestId,
            allowFullContentDownload = false,
            applyRemoteStatuses = true,
            isInitialSync = true,
          )
        }
        entrySyncer.syncArticles(
          beforeEntryId = existingEarliestId,
          allowFullContentDownload = false,
          applyRemoteStatuses = true,
          isInitialSync = true,
          onProgress = { fetched, total ->
            if (total > 0) {
              val fraction = (fetched.toFloat() / total.toFloat()).coerceIn(0f, 1f)
              updateSyncState(SyncState.InProgress(0.3f + (0.65f * fraction)))
            }
          },
        )
      } else {
        newRemoteFeedIds.forEach { remoteFeedId ->
          entrySyncer.syncArticles(
            feedId = remoteFeedId,
            allowFullContentDownload = false,
            applyRemoteStatuses = true,
            isInitialSync = false,
          )
        }
        val after = lastSyncedAt.minus(24.hours).epochSeconds
        entrySyncer.syncArticles(
          after = after,
          allowFullContentDownload = allowFullContentDownload,
          applyRemoteStatuses = true,
          isInitialSync = false,
        )
      }

      if (isInitialSync) {
        if (resumedInitialSync) {
          entrySyncer.syncStatuses(isInitialSync = true)
        }
        refreshPolicy.updateLastSyncedAt()
        refreshPolicy.updateLastFullStatusSyncAt(syncStartTime)
        refreshPolicy.updateLastRefreshedAt()
        databaseMaintenanceRepository.optimizeDatabase()
      } else {
        val lastFullStatusSyncAt = refreshPolicy.fetchLastFullStatusSyncAt()
        val shouldRunFullStatusSync =
          isManual ||
            lastFullStatusSyncAt == null ||
            (syncStartTime - lastFullStatusSyncAt) >= FULL_STATUS_SYNC_INTERVAL

        if (shouldRunFullStatusSync) {
          entrySyncer.syncArticles(
            starred = true,
            allowFullContentDownload = false,
            applyRemoteStatuses = true,
            isInitialSync = false,
          )
          entrySyncer.syncStatuses(isInitialSync = false)
          refreshPolicy.updateLastFullStatusSyncAt(syncStartTime)
        } else {
          entrySyncer.syncChangedEntryStatuses(
            changedAfter =
              (lastSyncedAt.epochSeconds - CHANGED_AFTER_OVERLAP_SECONDS).coerceAtLeast(0L),
            allowFullContentDownload = allowFullContentDownload,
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
      Logger.e(e) { "Miniflux pull failed: $e" }
      updateSyncState(SyncState.Error(e))
      false
    }
  }

  private suspend fun pullFeedInternal(feedId: String): Boolean {
    return try {
      val hasLastRefreshedAt = refreshPolicy.hasLastRefreshedAt()
      updateSyncState(SyncState.InProgress(0f))

      // Push local changes for this feed before pulling
      pushChangesForFeed(feedId)

      val feed = withContext(dispatchersProvider.databaseRead) { feedRepository.feed(feedId) }
      if (feed?.remoteId != null) {
        val remoteFeedId = feed.remoteId!!.toLong()
        try {
          minifluxSource.refreshFeed(remoteFeedId)
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Logger.w(e) { "Miniflux server refresh reported error for feed: $feedId" }
        }
        try {
          val remoteFeed = minifluxSource.feed(remoteFeedId)
          feedRepository.applyRemoteFeedsHealth(listOf(remoteFeed.toHealthUpdate(feed.id)))
        } catch (e: CancellationException) {
          throw e
        } catch (_: Exception) {}
        entrySyncer.syncArticles(feedId = remoteFeedId)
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
      Logger.e(e) { "Miniflux pull failed for feed: $feedId" }
      updateSyncState(SyncState.Error(e))
      false
    }
  }

  private suspend fun pushChanges(syncStartTime: Instant = Clock.System.now()) {
    entrySyncer.pushStatusChanges()
    subscriptionSyncer.pushFeedChanges(syncStartTime)
    subscriptionSyncer.pushCategoryChanges(syncStartTime)
    subscriptionSyncer.purgeDeletedSources()
  }

  private suspend fun pushChangesForFeed(feedId: String) {
    entrySyncer.pushStatusChanges(feedId)
  }

  private fun updateSyncState(newState: SyncState) {
    _syncState.value = newState
  }
}
