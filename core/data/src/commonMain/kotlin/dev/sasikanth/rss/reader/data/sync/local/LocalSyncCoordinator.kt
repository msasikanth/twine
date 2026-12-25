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

package dev.sasikanth.rss.reader.data.sync.local

import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.core.network.fetcher.FeedFetchResult
import dev.sasikanth.rss.reader.core.network.fetcher.FeedFetcher
import dev.sasikanth.rss.reader.data.refreshpolicy.RefreshPolicy
import dev.sasikanth.rss.reader.data.repository.FeedSyncMetadataUpdate
import dev.sasikanth.rss.reader.data.repository.ObservableActiveSource
import dev.sasikanth.rss.reader.data.repository.RssRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.sync.SyncCoordinator
import dev.sasikanth.rss.reader.data.sync.SyncState
import dev.sasikanth.rss.reader.data.utils.PostsFilterUtils
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import me.tatarka.inject.annotations.Inject

@AppScope
@Inject
class LocalSyncCoordinator(
  private val feedFetcher: FeedFetcher,
  private val rssRepository: RssRepository,
  private val widgetUpdater: WidgetUpdater,
  private val dispatchersProvider: DispatchersProvider,
  private val observableActiveSource: ObservableActiveSource,
  private val settingsRepository: SettingsRepository,
  private val refreshPolicy: RefreshPolicy,
) : SyncCoordinator {

  companion object {
    private const val SYNC_CHUNK_SIZE = 3
    private const val BACKGROUND_SYNC_CHUNK_SIZE = 6
    private const val BACKGROUND_REQUEST_TIMEOUT_MILLIS = 15_000L
    internal val MANUAL_REFRESH_COOLDOWN = 5.minutes

    internal fun shouldRefreshFeed(feed: Feed, now: Instant, isManual: Boolean = false): Boolean {
      if (feed.isPaused) return false
      val lastFetchedAt = feed.lastSuccessfulFetchAt ?: feed.lastUpdatedAt ?: return true
      val timeSinceLastUpdate = (now - lastFetchedAt)
      val effectiveInterval =
        if (isManual) {
          minOf(feed.refreshInterval, MANUAL_REFRESH_COOLDOWN)
        } else {
          feed.refreshInterval
        }
      return timeSinceLastUpdate >= effectiveInterval
    }
  }

  private val syncMutex = Mutex()
  private val _syncState = MutableStateFlow<SyncState>(SyncState.Idle)
  override val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

  override suspend fun pull(): Boolean = pull(isManual = false)

  override suspend fun pull(isManual: Boolean): Boolean =
    pullInternal(isManual = isManual, isBackground = false)

  override suspend fun pullBackground(): Boolean =
    pullInternal(isManual = false, isBackground = true)

  private suspend fun pullInternal(isManual: Boolean, isBackground: Boolean): Boolean {
    return withContext(dispatchersProvider.default) {
      syncMutex.withLock {
        var anyChunkCompleted = false
        val completedChunkUpdates = Channel<FeedSyncMetadataUpdate>(Channel.UNLIMITED)
        try {
          updateSyncState(SyncState.InProgress(0f))

          checkAndRefreshLastRefreshTime {
            val allFeeds =
              withContext(dispatchersProvider.databaseRead) {
                rssRepository.allFeedsBlocking().filterNot { it.isDeleted }
              }
            val now = Clock.System.now()
            val eligibleFeeds = allFeeds.filter { feed -> shouldRefreshFeed(feed, now, isManual) }
            val feedsToRefresh =
              if (isBackground) {
                eligibleFeeds.sortedWith(
                  compareByDescending<Feed> { it.enableNotifications }
                    .thenBy {
                      it.lastFetchAttemptAt
                        ?: it.lastSuccessfulFetchAt
                        ?: it.lastUpdatedAt
                        ?: Instant.DISTANT_PAST
                    }
                )
              } else {
                eligibleFeeds
              }
            val chunkSize = if (isBackground) BACKGROUND_SYNC_CHUNK_SIZE else SYNC_CHUNK_SIZE
            val feedsChunks = feedsToRefresh.chunked(chunkSize)

            feedsChunks.forEachIndexed { index, feeds ->
              val metadataUpdates = coroutineScope {
                feeds
                  .map { feed ->
                    async {
                      val update =
                        pullFeed(
                          feed = feed,
                          now = now,
                          allowFullContentDownload = !isBackground,
                          requestTimeoutMillis =
                            if (isBackground) BACKGROUND_REQUEST_TIMEOUT_MILLIS else null,
                          fetchYouTubeChannelImage = !isBackground,
                        )
                      completedChunkUpdates.trySend(update)
                      update
                    }
                  }
                  .awaitAll()
              }
              // Feed metadata commits invalidate every UI query that joins the feed
              // table; batching them keeps the pagers from re-querying per feed.
              rssRepository.applyFeedsSyncMetadata(metadataUpdates)
              drainChannel(completedChunkUpdates)
              anyChunkCompleted = true

              updateSyncState(SyncState.InProgress((index + 1).toFloat() / feedsChunks.size))
            }
          }

          refreshPolicy.updateLastSyncedAt()
          updateSyncState(SyncState.Complete)
          widgetUpdater.updateUnreadWidget()
          true
        } catch (e: CancellationException) {
          withContext(NonCancellable) {
            val partialUpdates = drainChannel(completedChunkUpdates)
            if (partialUpdates.isNotEmpty()) {
              rssRepository.applyFeedsSyncMetadata(partialUpdates)
            }
            if (anyChunkCompleted || partialUpdates.isNotEmpty()) {
              refreshPolicy.updateLastSyncedAt()
              widgetUpdater.updateUnreadWidget()
            }
            updateSyncState(SyncState.Idle)
          }
          throw e
        } catch (e: Exception) {
          updateSyncState(SyncState.Error(e))
          false
        } finally {
          completedChunkUpdates.close()
        }
      }
    }
  }

  override suspend fun pull(feedIds: List<String>): Boolean {
    return withContext(dispatchersProvider.default) {
      syncMutex.withLock {
        try {
          updateSyncState(SyncState.InProgress(0f))

          checkAndRefreshLastRefreshTime {
            val feeds =
              withContext(dispatchersProvider.databaseRead) {
                feedIds.mapNotNull { feedId -> rssRepository.feed(feedId = feedId) }
              }
            val now = Clock.System.now()
            val feedsChunks = feeds.chunked(SYNC_CHUNK_SIZE)

            feedsChunks.forEachIndexed { index, chunk ->
              val metadataUpdates = coroutineScope {
                chunk.map { feed -> async { pullFeed(feed, now) } }.awaitAll()
              }
              rssRepository.applyFeedsSyncMetadata(metadataUpdates)

              updateSyncState(SyncState.InProgress((index + 1).toFloat() / feedsChunks.size))
            }
          }

          refreshPolicy.updateLastSyncedAt()
          updateSyncState(SyncState.Complete)
          widgetUpdater.updateUnreadWidget()
          true
        } catch (e: CancellationException) {
          withContext(NonCancellable) { updateSyncState(SyncState.Idle) }
          throw e
        } catch (e: Exception) {
          updateSyncState(SyncState.Error(e))
          false
        }
      }
    }
  }

  override suspend fun pull(feedId: String): Boolean {
    return withContext(dispatchersProvider.default) {
      syncMutex.withLock {
        try {
          updateSyncState(SyncState.InProgress(0f))

          val feed =
            withContext(dispatchersProvider.databaseRead) { rssRepository.feed(feedId = feedId) }
          val now = Clock.System.now()

          if (feed != null) {
            checkAndRefreshLastRefreshTime {
              updateSyncState(SyncState.InProgress(0.5f))
              val metadataUpdate = pullFeed(feed, now)
              rssRepository.applyFeedsSyncMetadata(listOf(metadataUpdate))
            }
          }

          refreshPolicy.updateLastSyncedAt()
          updateSyncState(SyncState.Complete)
          widgetUpdater.updateUnreadWidget()
          true
        } catch (e: CancellationException) {
          withContext(NonCancellable) { updateSyncState(SyncState.Idle) }
          throw e
        } catch (e: Exception) {
          updateSyncState(SyncState.Error(e))
          false
        }
      }
    }
  }

  override suspend fun push(): Boolean {
    return false
  }

  /**
   * Fetches the feed and upserts its posts. Feed metadata changes (fetch errors, last updated,
   * refresh interval) are returned instead of written so callers can commit them for a whole chunk
   * in a single transaction.
   */
  private suspend fun pullFeed(
    feed: Feed,
    now: Instant,
    allowFullContentDownload: Boolean = true,
    requestTimeoutMillis: Long? = null,
    fetchYouTubeChannelImage: Boolean = true,
  ): FeedSyncMetadataUpdate {
    val fetchFullContent =
      allowFullContentDownload && settingsRepository.downloadFullContent.first()
    val feedFetchResult =
      feedFetcher.fetch(
        url = feed.link,
        fetchFullContent = fetchFullContent,
        etag = feed.etag,
        lastModified = feed.lastModified,
        requestTimeoutMillis = requestTimeoutMillis,
        fetchYouTubeChannelImage = fetchYouTubeChannelImage,
      )

    return when (feedFetchResult) {
      is FeedFetchResult.NotModified -> {
        val updatedEtag = feedFetchResult.etag ?: feed.etag
        val updatedLastModified = feedFetchResult.lastModified ?: feed.lastModified
        val headersChanged = updatedEtag != feed.etag || updatedLastModified != feed.lastModified

        FeedSyncMetadataUpdate(
          feedId = feed.id,
          fetchSucceeded = true,
          fetchAttemptedAt = now,
          lastUpdatedAt = now,
          refreshInterval = adjustedRefreshInterval(feed, hasNewContent = false),
          updateHttpCacheHeaders = headersChanged,
          etag = updatedEtag,
          lastModified = updatedLastModified,
        )
      }
      is FeedFetchResult.Success -> {
        val initialPostCount = rssRepository.postsCountForFeed(feed.id)

        rssRepository.upsertFeedWithPosts(
          feedPayload = feedFetchResult.feedPayload,
          feedId = feed.id,
          feedLastCleanUpAt = feed.lastCleanUpAt,
          updateFeed = false,
          updateWidgets = false,
        )

        val finalPostCount = rssRepository.postsCountForFeed(feed.id)
        val hasNewContent = finalPostCount > initialPostCount
        val fetchedCoverArtUrl = feedFetchResult.feedPayload.coverArtUrl?.takeIf { it.isNotBlank() }
        val updatedCoverArtUrl =
          fetchedCoverArtUrl?.takeIf { feed.coverArtUrl.isNullOrBlank() || it != feed.coverArtUrl }

        FeedSyncMetadataUpdate(
          feedId = feed.id,
          fetchSucceeded = true,
          fetchAttemptedAt = now,
          lastUpdatedAt = now,
          refreshInterval = adjustedRefreshInterval(feed, hasNewContent),
          coverArtUrl = updatedCoverArtUrl,
          updateHttpCacheHeaders = true,
          etag = feedFetchResult.etag,
          lastModified = feedFetchResult.lastModified,
        )
      }
      else -> {
        val (errorType, errorMessage) = feedFetchResult.classifyError() ?: (null to null)
        FeedSyncMetadataUpdate(
          feedId = feed.id,
          fetchSucceeded = false,
          fetchAttemptedAt = now,
          fetchErrorType = errorType,
          fetchErrorMessage = errorMessage,
        )
      }
    }
  }

  private suspend fun checkAndRefreshLastRefreshTime(block: suspend () -> Unit) {
    withContext(dispatchersProvider.default) {
      val hasLastRefreshedAt = refreshPolicy.hasLastRefreshedAt()
      val activeSource = observableActiveSource.activeSource.firstOrNull()
      val postsType = settingsRepository.postsType.first()
      val lastRefreshedAtDateTime = refreshPolicy.lastRefreshedAtFlow.first()

      val unreadOnly = PostsFilterUtils.shouldGetUnreadPostsOnly(postsType)
      val postsAfter = PostsFilterUtils.postsThresholdTime(postsType, lastRefreshedAtDateTime)
      val activeSourceIds = activeSourceIds(activeSource)

      val allPostsCount =
        withContext(dispatchersProvider.databaseRead) {
          rssRepository.allPostsCount(
            activeSourceIds = activeSourceIds,
            unreadOnly = unreadOnly,
            after = postsAfter,
            postsUpperBound =
              lastRefreshedAtDateTime.toInstant(TimeZone.Companion.currentSystemDefault()),
          )
        }

      block()

      if (!hasLastRefreshedAt || allPostsCount == 0L) {
        refreshPolicy.updateLastRefreshedAt()
      }
    }
  }

  private fun activeSourceIds(activeSource: Source?) =
    when (activeSource) {
      is Feed -> listOf(activeSource.id)
      is FeedGroup -> activeSource.feedIds
      else -> emptyList()
    }

  private fun drainChannel(channel: Channel<FeedSyncMetadataUpdate>): List<FeedSyncMetadataUpdate> {
    val drained = mutableListOf<FeedSyncMetadataUpdate>()
    while (true) {
      val item = channel.tryReceive().getOrNull() ?: break
      drained += item
    }
    return drained
  }

  private fun updateSyncState(newState: SyncState) {
    _syncState.value = newState
  }

  /** Returns the adjusted refresh interval, or null when it is unchanged. */
  private fun adjustedRefreshInterval(feed: Feed, hasNewContent: Boolean): Duration? {
    val currentRefreshInterval = feed.refreshInterval

    val adjustmentFactor = if (hasNewContent) 0.8 else 1.2
    val newRefreshInterval =
      if (hasNewContent) {
        maxOf(15.minutes, (currentRefreshInterval * adjustmentFactor))
      } else {
        minOf(1.days, (currentRefreshInterval * adjustmentFactor))
      }

    return newRefreshInterval.takeIf { it != currentRefreshInterval }
  }
}
