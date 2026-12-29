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
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.network.FullArticleFetcher
import dev.sasikanth.rss.reader.core.network.FullArticleUnavailableException
import dev.sasikanth.rss.reader.core.network.fetcher.FeedFetchResult
import dev.sasikanth.rss.reader.core.network.fetcher.FeedFetcher
import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import dev.sasikanth.rss.reader.data.refreshpolicy.RefreshPolicy
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.FeedSyncMetadataUpdate
import dev.sasikanth.rss.reader.data.repository.ObservableActiveSource
import dev.sasikanth.rss.reader.data.repository.PostContentRepository
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.sync.SyncCoordinator
import dev.sasikanth.rss.reader.data.sync.SyncState
import dev.sasikanth.rss.reader.data.utils.PostIdentityResolver
import dev.sasikanth.rss.reader.data.utils.PostsFilterUtils
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.ktor.http.HttpStatusCode
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import me.tatarka.inject.annotations.Inject

@AppScope
@Inject
class LocalSyncCoordinator(
  private val feedFetcher: FeedFetcher,
  private val feedRepository: FeedRepository,
  private val postRepository: PostRepository,
  private val widgetUpdater: WidgetUpdater,
  private val dispatchersProvider: DispatchersProvider,
  private val observableActiveSource: ObservableActiveSource,
  private val settingsRepository: SettingsRepository,
  private val refreshPolicy: RefreshPolicy,
  private val postContentRepository: PostContentRepository,
  private val fullArticleFetcher: FullArticleFetcher,
  private val hostRateLimiter: HostRateLimiter,
) : SyncCoordinator {

  companion object {
    private const val FEED_CONCURRENCY = 6
    private const val METADATA_COMMIT_BATCH_SIZE = 6
    private const val BACKGROUND_REQUEST_TIMEOUT_MILLIS = 15_000L
    private const val MAX_BACKOFF_EXPONENT = 6
    private val MAX_BACKOFF_DURATION = 7.days
    internal val MANUAL_REFRESH_COOLDOWN = 5.minutes

    internal fun shouldRefreshFeed(feed: Feed, now: Instant, isManual: Boolean = false): Boolean {
      if (feed.isPaused) return false

      val retryAfter = feed.retryAfter
      if (retryAfter != null && now < retryAfter) {
        return false
      }

      if (!isManual && feed.consecutiveFetchErrors > 0L) {
        val lastAttempt = feed.lastFetchAttemptAt
        if (lastAttempt != null) {
          val backoffMultiplier =
            1L shl feed.consecutiveFetchErrors.toInt().coerceAtMost(MAX_BACKOFF_EXPONENT)
          val backoffDuration =
            minOf(feed.refreshInterval * backoffMultiplier.toDouble(), MAX_BACKOFF_DURATION)
          if (now < lastAttempt + backoffDuration) {
            return false
          }
        }
      }

      val lastFetchedAt = feed.lastSuccessfulFetchAt ?: return true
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
        var anyCommitted = false
        val commitMutex = Mutex()
        val bufferedBatch = mutableListOf<FeedSyncMetadataUpdate>()
        val inFlightUpdates = linkedSetOf<FeedSyncMetadataUpdate>()
        var completedCount = 0
        try {
          updateSyncState(SyncState.InProgress(0f))

          checkAndRefreshLastRefreshTime {
            val allFeeds =
              withContext(dispatchersProvider.databaseRead) {
                feedRepository.allFeedsBlocking().filterNot { it.isDeleted }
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

            if (feedsToRefresh.isNotEmpty()) {
              val workerCount = minOf(FEED_CONCURRENCY, feedsToRefresh.size)
              val feedQueue = Channel<Feed>(Channel.UNLIMITED)
              feedsToRefresh.forEach { feedQueue.trySend(it) }
              feedQueue.close()
              val totalCount = feedsToRefresh.size.toFloat()

              coroutineScope {
                (0 until workerCount)
                  .map {
                    async {
                      for (feed in feedQueue) {
                        val update =
                          hostRateLimiter.withHostPermit(feed.link) {
                            pullFeed(
                              feed = feed,
                              now = now,
                              allowFullContentDownload = !isBackground,
                              requestTimeoutMillis =
                                if (isBackground) BACKGROUND_REQUEST_TIMEOUT_MILLIS else null,
                              fetchYouTubeChannelImage = !isBackground,
                            )
                          }

                        val batchToCommit =
                          commitMutex.withLock {
                            completedCount++
                            bufferedBatch.add(update)
                            val shouldFlush =
                              bufferedBatch.size >= METADATA_COMMIT_BATCH_SIZE ||
                                completedCount >= feedsToRefresh.size
                            if (shouldFlush) {
                              bufferedBatch.toList().also { batch ->
                                bufferedBatch.clear()
                                inFlightUpdates.addAll(batch)
                              }
                            } else {
                              null
                            }
                          }

                        if (batchToCommit != null) {
                          withContext(NonCancellable) {
                            feedRepository.applyFeedsSyncMetadata(batchToCommit)
                            commitMutex.withLock {
                              inFlightUpdates.removeAll(batchToCommit.toSet())
                            }
                            anyCommitted = true
                          }
                          updateSyncState(SyncState.InProgress(completedCount / totalCount))
                        }
                      }
                    }
                  }
                  .awaitAll()
              }

              val remaining =
                commitMutex.withLock {
                  (bufferedBatch + inFlightUpdates).toList().also {
                    bufferedBatch.clear()
                    inFlightUpdates.clear()
                  }
                }
              if (remaining.isNotEmpty()) {
                feedRepository.applyFeedsSyncMetadata(remaining)
                anyCommitted = true
              }
            }
          }

          refreshPolicy.updateLastSyncedAt()
          updateSyncState(SyncState.Complete)
          widgetUpdater.updateUnreadWidget()
          true
        } catch (e: CancellationException) {
          withContext(NonCancellable) {
            val partialUpdates =
              commitMutex.withLock {
                (bufferedBatch + inFlightUpdates).toList().also {
                  bufferedBatch.clear()
                  inFlightUpdates.clear()
                }
              }
            if (partialUpdates.isNotEmpty()) {
              feedRepository.applyFeedsSyncMetadata(partialUpdates)
            }
            if (anyCommitted || partialUpdates.isNotEmpty()) {
              refreshPolicy.updateLastSyncedAt()
              widgetUpdater.updateUnreadWidget()
            }
            updateSyncState(SyncState.Idle)
          }
          throw e
        } catch (e: Exception) {
          updateSyncState(SyncState.Error(e))
          false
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
            val now = Clock.System.now()
            val feeds =
              withContext(dispatchersProvider.databaseRead) {
                feedIds.mapNotNull { feedId -> feedRepository.feed(feedId = feedId) }
              }
            val eligibleFeeds = feeds.filter { feed -> !feed.isDeleted && !feed.isPaused }

            if (eligibleFeeds.isNotEmpty()) {
              val workerCount = minOf(FEED_CONCURRENCY, eligibleFeeds.size)
              val feedQueue = Channel<Feed>(Channel.UNLIMITED)
              eligibleFeeds.forEach { feedQueue.trySend(it) }
              feedQueue.close()
              val metadataUpdates = mutableListOf<FeedSyncMetadataUpdate>()
              val collectMutex = Mutex()
              val totalCount = eligibleFeeds.size.toFloat()

              coroutineScope {
                (0 until workerCount)
                  .map {
                    async {
                      for (feed in feedQueue) {
                        val update =
                          hostRateLimiter.withHostPermit(feed.link) { pullFeed(feed, now) }
                        val count =
                          collectMutex.withLock {
                            metadataUpdates.add(update)
                            metadataUpdates.size
                          }
                        updateSyncState(SyncState.InProgress(count / totalCount))
                      }
                    }
                  }
                  .awaitAll()
              }
              feedRepository.applyFeedsSyncMetadata(metadataUpdates)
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
            withContext(dispatchersProvider.databaseRead) { feedRepository.feed(feedId = feedId) }
          val now = Clock.System.now()

          if (feed != null) {
            checkAndRefreshLastRefreshTime {
              updateSyncState(SyncState.InProgress(0.5f))
              val metadataUpdate = hostRateLimiter.withHostPermit(feed.link) { pullFeed(feed, now) }
              feedRepository.applyFeedsSyncMetadata(listOf(metadataUpdate))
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

  private suspend fun pullFeed(
    feed: Feed,
    now: Instant,
    allowFullContentDownload: Boolean = true,
    requestTimeoutMillis: Long? = null,
    fetchYouTubeChannelImage: Boolean = true,
  ): FeedSyncMetadataUpdate {
    val shouldFetchFullContent =
      allowFullContentDownload && settingsRepository.downloadFullContent.first()
    val feedFetchResult =
      feedFetcher.fetch(
        url = feed.link,
        fetchFullContent = false,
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
          updateRetryAfter = feed.retryAfter != null,
          retryAfter = null,
        )
      }
      is FeedFetchResult.Success -> {
        val initialPostCount = postRepository.postsCountForFeed(feed.id)
        val payloadToUpsert =
          if (shouldFetchFullContent) {
            enrichMissingFullArticles(feedFetchResult.feedPayload, feed.lastCleanUpAt)
          } else {
            feedFetchResult.feedPayload
          }

        feedRepository.upsertFeedWithPosts(
          feedPayload = payloadToUpsert,
          feedId = feed.id,
          feedLastCleanUpAt = feed.lastCleanUpAt,
          updateFeed = false,
          updateWidgets = false,
        )

        if (
          feedFetchResult.isPermanentRedirect &&
            payloadToUpsert.link.isNotBlank() &&
            payloadToUpsert.link != feed.link
        ) {
          val existingTarget = feedRepository.feedByLink(payloadToUpsert.link)
          if (existingTarget == null || existingTarget.id == feed.id) {
            feedRepository.updateFeedLink(
              feedId = feed.id,
              newLink = payloadToUpsert.link,
              homepageLink = payloadToUpsert.homepageLink,
              icon = payloadToUpsert.icon,
              fetchedAt = now,
            )
          }
        }

        val finalPostCount = postRepository.postsCountForFeed(feed.id)
        val hasNewContent = finalPostCount > initialPostCount
        val fetchedCoverArtUrl = payloadToUpsert.coverArtUrl?.takeIf { it.isNotBlank() }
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
          updateRetryAfter = feed.retryAfter != null,
          retryAfter = null,
        )
      }
      is FeedFetchResult.HttpStatusError -> {
        val (errorType, errorMessage) = feedFetchResult.classifyError() ?: (null to null)
        val retryAfterInstant =
          feedFetchResult.retryAfterSeconds?.let { seconds ->
            val clamped = seconds.coerceAtMost(MAX_BACKOFF_DURATION.inWholeSeconds)
            now + clamped.seconds
          }
        FeedSyncMetadataUpdate(
          feedId = feed.id,
          fetchSucceeded = false,
          fetchAttemptedAt = now,
          fetchErrorType = errorType,
          fetchErrorMessage = errorMessage,
          updateRetryAfter = retryAfterInstant != null,
          retryAfter = retryAfterInstant,
          markPaused =
            feedFetchResult.statusCode == HttpStatusCode.Gone && feed.consecutiveFetchErrors >= 1L,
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

  private suspend fun enrichMissingFullArticles(
    feedPayload: FeedPayload,
    feedLastCleanUpAt: Instant?,
  ): FeedPayload {
    val posts = feedPayload.posts.toList()
    if (posts.isEmpty()) return feedPayload

    val minAllowedDate =
      feedLastCleanUpAt?.toEpochMilliseconds() ?: Instant.DISTANT_PAST.toEpochMilliseconds()
    val resolvedIds = PostIdentityResolver.resolveIds(feedPayload.link, posts)
    val contentStates = postContentRepository.postContentFetchStates(resolvedIds)
    val articleSemaphore = Semaphore(3)

    val enriched = coroutineScope {
      posts
        .mapIndexed { index, post ->
          async {
            val state = contentStates[resolvedIds[index]]
            val alreadyHasOrUnavailable =
              state != null && (state.hasArticleContent || state.articleContentUnavailable)
            val shouldFetch =
              post.date >= minAllowedDate &&
                !alreadyHasOrUnavailable &&
                post.link.isNotBlank() &&
                post.audioUrl.isNullOrBlank() &&
                UrlUtils.videoProviderName(post.link) == null

            if (!shouldFetch) {
              post
            } else {
              articleSemaphore.withPermit {
                val fetchResult = fullArticleFetcher.fetch(post.link)
                post.copy(
                  fullContent = fetchResult.getOrNull(),
                  fullContentUnavailable =
                    fetchResult.exceptionOrNull() is FullArticleUnavailableException,
                )
              }
            }
          }
        }
        .awaitAll()
    }

    return feedPayload.copy(posts = enriched.asFlow())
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
          postRepository.allPostsCount(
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

  private fun updateSyncState(newState: SyncState) {
    _syncState.value = newState
  }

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
