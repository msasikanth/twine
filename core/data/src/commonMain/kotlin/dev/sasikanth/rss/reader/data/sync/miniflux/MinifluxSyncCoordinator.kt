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
import dev.sasikanth.rss.reader.core.model.local.FeedFetchErrorType
import dev.sasikanth.rss.reader.core.model.local.Post
import dev.sasikanth.rss.reader.core.model.local.normalizePostAuthors
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.model.remote.PostPayload
import dev.sasikanth.rss.reader.core.model.remote.miniflux.MinifluxCategory
import dev.sasikanth.rss.reader.core.model.remote.miniflux.MinifluxFeed
import dev.sasikanth.rss.reader.core.network.FullArticleFetcher
import dev.sasikanth.rss.reader.core.network.FullArticleUnavailableException
import dev.sasikanth.rss.reader.core.network.miniflux.MinifluxSource
import dev.sasikanth.rss.reader.core.network.parser.common.ArticleHtmlParser
import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import dev.sasikanth.rss.reader.data.refreshpolicy.RefreshPolicy
import dev.sasikanth.rss.reader.data.repository.RemoteFeedHealthUpdate
import dev.sasikanth.rss.reader.data.repository.RssRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.UserRepository
import dev.sasikanth.rss.reader.data.sync.SyncCoordinator
import dev.sasikanth.rss.reader.data.sync.SyncState
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import dev.sasikanth.rss.reader.util.dateStringToEpochMillis
import dev.sasikanth.rss.reader.util.decodeHTMLString
import dev.sasikanth.rss.reader.util.nameBasedUuidOf
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class MinifluxSyncCoordinator(
  private val minifluxSource: MinifluxSource,
  private val rssRepository: RssRepository,
  private val dispatchersProvider: DispatchersProvider,
  private val articleHtmlParser: ArticleHtmlParser,
  private val refreshPolicy: RefreshPolicy,
  private val settingsRepository: SettingsRepository,
  private val userRepository: UserRepository,
  private val fullArticleFetcher: FullArticleFetcher,
  private val widgetUpdater: WidgetUpdater,
) : SyncCoordinator {

  companion object {
    private const val DEFAULT_CATEGORY_TITLE = "All"
    private const val ARTICLE_PAGE_SIZE = 200
    private const val ICON_FETCH_CONCURRENCY = 6
    private const val LOCAL_POSTS_PAGE_SIZE = 1000
    private const val STATUS_PAGE_SIZE = 500
    private const val STATUS_BATCH_SIZE = 500
    private const val CHANGED_AFTER_OVERLAP_SECONDS = 3600L
    private val FULL_STATUS_SYNC_INTERVAL = 24.hours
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
      val newRemoteFeedIds = syncSubscriptions(syncStartTime)
      updateSyncState(SyncState.InProgress(0.3f))

      // 3. Sync Articles
      var resumedInitialSync = false
      if (isInitialSync) {
        val existingLatestId = rssRepository.latestPostRemoteId()?.toLongOrNull()
        val existingEarliestId = rssRepository.earliestPostRemoteId()?.toLongOrNull()
        resumedInitialSync = existingLatestId != null
        if (existingLatestId != null) {
          syncArticles(
            afterEntryId = existingLatestId,
            allowFullContentDownload = false,
            applyRemoteStatuses = true,
            isInitialSync = true,
          )
        }
        syncArticles(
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
          syncArticles(
            feedId = remoteFeedId,
            allowFullContentDownload = false,
            applyRemoteStatuses = true,
            isInitialSync = false,
          )
        }
        val after = lastSyncedAt.minus(24.hours).epochSeconds
        syncArticles(
          after = after,
          allowFullContentDownload = allowFullContentDownload,
          applyRemoteStatuses = true,
          isInitialSync = false,
        )
      }

      if (isInitialSync) {
        if (resumedInitialSync) {
          syncStatuses(isInitialSync = true)
        }
        refreshPolicy.updateLastSyncedAt()
        refreshPolicy.updateLastFullStatusSyncAt(syncStartTime)
        refreshPolicy.updateLastRefreshedAt()
        rssRepository.optimizeDatabase()
      } else {
        val lastFullStatusSyncAt = refreshPolicy.fetchLastFullStatusSyncAt()
        val shouldRunFullStatusSync =
          isManual ||
            lastFullStatusSyncAt == null ||
            (syncStartTime - lastFullStatusSyncAt) >= FULL_STATUS_SYNC_INTERVAL

        if (shouldRunFullStatusSync) {
          syncArticles(
            starred = true,
            allowFullContentDownload = false,
            applyRemoteStatuses = true,
            isInitialSync = false,
          )
          syncStatuses(isInitialSync = false)
          refreshPolicy.updateLastFullStatusSyncAt(syncStartTime)
        } else {
          syncChangedEntryStatuses(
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

      val feed = withContext(dispatchersProvider.databaseRead) { rssRepository.feed(feedId) }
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
          rssRepository.applyRemoteFeedsHealth(listOf(remoteFeed.toHealthUpdate(feed.id)))
        } catch (e: CancellationException) {
          throw e
        } catch (_: Exception) {}
        syncArticles(feedId = remoteFeedId)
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
    pushStatusChanges()
    pushFeedChanges(syncStartTime)
    pushCategoryChanges(syncStartTime)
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
          rssRepository.updateFeedRemoteId(remoteFeed.id.toString(), feed.id, syncStartTime)
          rssRepository.updateFeedSyncError(feed.id, null)
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          // Miniflux fetches the feed itself when subscribing, so a feed it can't reach
          // (Cloudflare challenges, etc.) stays local instead of failing the whole sync.
          Logger.e(e) { "Failed to add feed to Miniflux: ${feed.link}" }
          rssRepository.updateFeedSyncError(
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
          rssRepository.updateFeedLastUpdatedAt(feed.id, syncStartTime)
        }
      }
    }
  }

  private suspend fun pushCategoryChanges(syncStartTime: Instant) {
    val localGroups = rssRepository.allFeedGroupsBlocking()
    val localFeeds = rssRepository.allFeedsBlocking()
    val lastSyncedAt = refreshPolicy.fetchLastSyncedAt() ?: Instant.DISTANT_PAST

    // Early return if no groups have been updated since last sync
    val hasUpdatedGroups = localGroups.any { it.updatedAt > lastSyncedAt }
    if (!hasUpdatedGroups) return

    val subscriptions = minifluxSource.feeds()
    val categories = minifluxSource.categories()
    val defaultCategory = findOrCreateDefaultCategory(categories, syncStartTime)
    val defaultCategoryLocalId =
      rssRepository.feedGroupByRemoteId(defaultCategory.id.toString())!!.id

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
              rssRepository.addFeedIdsToGroups(setOf(defaultCategoryLocalId), group.feedIds)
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
          rssRepository.updateFeedGroupRemoteId(remoteCategoryId, group.id, syncStartTime)
        } else if (group.remoteId != null && group.updatedAt > lastSyncedAt) {
          minifluxSource.updateCategory(group.remoteId!!.toLong(), group.name)
          rssRepository.updateFeedGroupUpdatedAt(group.id, syncStartTime)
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
            rssRepository.updateFeedLastUpdatedAt(localFeed.id, syncStartTime)

            // If feed was removed from all groups, add it to the default category locally
            if (localFeedToCategoryMap[localFeed.id] == null) {
              rssRepository.addFeedIdsToGroups(setOf(defaultCategoryLocalId), listOf(localFeed.id))
            }
          }
        }
      }
  }

  private suspend fun syncSubscriptions(syncStartTime: Instant): List<Long> {
    val remoteFeeds = minifluxSource.feeds()
    val localFeeds = rssRepository.allFeedsBlocking()
    val localGroups = rssRepository.allFeedGroupsBlocking()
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
        rssRepository.removeFeed(localFeed.id)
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
        rssRepository.markSourcesAsDeleted(setOf(localGroup))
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
            rssRepository.upsertFeeds(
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
            rssRepository.updateFeedRemoteId(remoteFeed.id.toString(), localFeed.id, syncStartTime)
          }

          localFeed.id
        } else {
          rssRepository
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
              rssRepository.updateFeedRemoteId(remoteFeed.id.toString(), it, syncStartTime)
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
            rssRepository.upsertGroup(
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
          rssRepository.upsertGroup(
            id = nameBasedUuidOf(category.title).toString(),
            name = category.title,
            pinnedAt = null,
            updatedAt = syncStartTime,
            isDeleted = false,
            remoteId = category.id.toString(),
          )
          // Since we just upserted, we can't rely on localGroupsByRemoteId map
          rssRepository.feedGroupByRemoteId(category.id.toString())!!.id
        }

      // Remove feed from all groups except the target group
      val groupsContainingFeed =
        localGroups.filter { it.feedIds.contains(feedId) && it.id != groupId }
      if (groupsContainingFeed.isNotEmpty()) {
        rssRepository.removeFeedIdsFromGroups(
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
        rssRepository.addFeedIdsToGroups(setOf(groupId), listOf(feedId))
      }
    }

    rssRepository.applyRemoteFeedsHealth(remoteHealthUpdates)
    purgeDeletedSources()

    return newRemoteFeedIds
  }

  private suspend fun syncArticles(
    feedId: Long? = null,
    after: Long? = null,
    afterEntryId: Long? = null,
    beforeEntryId: Long? = null,
    starred: Boolean? = null,
    allowFullContentDownload: Boolean = true,
    applyRemoteStatuses: Boolean = false,
    isInitialSync: Boolean = false,
    onProgress: ((fetched: Int, total: Int) -> Unit)? = null,
  ): Boolean {
    var hasNewArticlesOverall = false
    val limit = ARTICLE_PAGE_SIZE
    val downloadFullContent =
      allowFullContentDownload && settingsRepository.downloadFullContent.first()

    var currentAfterEntryId = afterEntryId
    if (currentAfterEntryId == null && beforeEntryId == null && starred != true && feedId != null) {
      val feed = rssRepository.allFeedsBlocking().find { it.remoteId == feedId.toString() }
      if (feed != null) {
        currentAfterEntryId = rssRepository.latestPostRemoteIdForFeed(feed.id)?.toLongOrNull()
      }
    }

    val useForwardCursor = currentAfterEntryId != null
    val effectiveAfter = if (useForwardCursor || beforeEntryId != null) null else after

    var cursor: Long? = if (useForwardCursor) currentAfterEntryId else beforeEntryId
    var totalFetched = 0
    while (true) {
      val entriesPayload =
        minifluxSource.entries(
          status = null,
          limit = limit,
          offset = null,
          after = effectiveAfter,
          beforeEntryId = if (useForwardCursor) null else cursor,
          afterEntryId = if (useForwardCursor) cursor else null,
          starred = starred,
          feedId = feedId,
          order = "id",
          direction = if (useForwardCursor) "asc" else "desc",
        )
      val entries = entriesPayload.entries
      if (entries.isEmpty()) break

      val remoteIds = entries.map { it.id.toString() }.toSet()
      val urls = entries.map { it.url }.toSet()
      val feedRemoteIds = entries.map { it.feedId.toString() }.toSet()

      val existingPostsByRemoteId =
        rssRepository.postsByRemoteIds(remoteIds).associateBy { it.remoteId }
      val existingPostsByLink = rssRepository.postsByLinks(urls).associateBy { it.link }
      val existingFeeds =
        withContext(dispatchersProvider.databaseRead) {
            rssRepository.feedsByRemoteIds(feedRemoteIds)
          }
          .associateBy { it.remoteId }

      val newEntries =
        mutableListOf<
          Pair<
            dev.sasikanth.rss.reader.core.model.remote.miniflux.MinifluxEntry,
            dev.sasikanth.rss.reader.core.model.local.Feed,
          >
        >()
      entries.forEach { entry ->
        val remoteId = entry.id.toString()
        val localPost = existingPostsByRemoteId[remoteId] ?: existingPostsByLink[entry.url]

        if (localPost != null) {
          if (localPost.remoteId != remoteId) {
            rssRepository.updatePostRemoteId(remoteId, localPost.id)
          }
        } else {
          val feed = existingFeeds[entry.feedId.toString()]
          if (feed != null) {
            newEntries.add(entry to feed)
          }
        }
      }

      val parsedNewEntries =
        if (newEntries.isNotEmpty()) {
          withContext(dispatchersProvider.default) {
            newEntries
              .map { (entry, _) ->
                async {
                  articleHtmlParser.parse(entry.content) to
                    entry.publishedAt.dateStringToEpochMillis()
                }
              }
              .awaitAll()
          }
        } else {
          emptyList()
        }

      val postsToUpsertByFeed = mutableMapOf<String, MutableList<PostPayload>>()
      newEntries.forEachIndexed { index, (entry, feed) ->
        val remoteId = entry.id.toString()
        val (htmlContent, postPubDateInMillis) = parsedNewEntries[index]
        val audioUrl =
          entry.enclosures.firstOrNull { it.mimeType.startsWith("audio/", ignoreCase = true) }?.url
            ?: htmlContent?.audioUrl
        val enclosureImage =
          entry.enclosures.firstOrNull { it.mimeType.startsWith("image/", ignoreCase = true) }?.url
        val isVideoPost = UrlUtils.videoProviderName(entry.url) != null
        val fullContentResult =
          if (
            downloadFullContent &&
              entry.url.isNotBlank() &&
              audioUrl.isNullOrBlank() &&
              !isVideoPost
          ) {
            fullArticleFetcher.fetch(entry.url, remoteId)
          } else {
            null
          }
        val postPayload =
          PostPayload(
            title = entry.title,
            link = entry.url,
            description = htmlContent?.textContent ?: "",
            rawContent = htmlContent?.cleanedHtml ?: entry.content,
            imageUrl =
              enclosureImage
                ?: UrlUtils.upgradeYouTubeThumbnail(htmlContent?.heroImage)
                ?: UrlUtils.youTubeThumbnail(entry.url),
            audioUrl = audioUrl,
            date = postPubDateInMillis ?: Clock.System.now().toEpochMilliseconds(),
            commentsLink = entry.commentsUrl,
            fullContent = fullContentResult?.getOrNull(),
            fullContentUnavailable =
              fullContentResult?.exceptionOrNull() is FullArticleUnavailableException,
            isDateParsedCorrectly = postPubDateInMillis != null,
            remoteId = remoteId,
            authors = normalizePostAuthors(listOf(entry.author?.decodeHTMLString())),
          )

        postsToUpsertByFeed.getOrPut(feed.id) { mutableListOf() }.add(postPayload)
        hasNewArticlesOverall = true
      }

      postsToUpsertByFeed.forEach { (targetFeedId, posts) ->
        val feed = existingFeeds.values.find { it.id == targetFeedId }!!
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

      if (applyRemoteStatuses && entries.isNotEmpty()) {
        val newlyInsertedRemoteIds = newEntries.map { (entry, _) -> entry.id.toString() }.toSet()
        val insertedByRemoteId =
          rssRepository.postsByRemoteIds(entries.map { it.id.toString() }.toSet()).associateBy {
            it.remoteId
          }
        val readIdsWithHistory = mutableSetOf<String>()
        val readIdsWithoutHistory = mutableSetOf<String>()
        val unreadIds = mutableSetOf<String>()
        val starredIds = mutableSetOf<String>()
        val unstarredIds = mutableSetOf<String>()
        val syncedIds = mutableSetOf<String>()
        entries.forEach { entry ->
          val entryRemoteId = entry.id.toString()
          val localPost = insertedByRemoteId[entryRemoteId] ?: return@forEach
          if (localPost.syncedAt < localPost.updatedAt) return@forEach
          val remoteRead = entry.status == "read"
          var changed = false
          if (localPost.read != remoteRead) {
            if (remoteRead) {
              if (isInitialSync || entryRemoteId in newlyInsertedRemoteIds) {
                readIdsWithoutHistory.add(localPost.id)
              } else {
                readIdsWithHistory.add(localPost.id)
              }
            } else {
              unreadIds.add(localPost.id)
            }
            changed = true
          }
          if (localPost.bookmarked != entry.starred) {
            if (entry.starred) starredIds.add(localPost.id) else unstarredIds.add(localPost.id)
            changed = true
          }
          if (changed) {
            syncedIds.add(localPost.id)
          }
        }
        if (readIdsWithoutHistory.isNotEmpty()) {
          rssRepository.updatePostReadStatus(
            readIdsWithoutHistory,
            read = true,
            recordHistory = false,
          )
        }
        if (readIdsWithHistory.isNotEmpty()) {
          rssRepository.updatePostReadStatus(readIdsWithHistory, read = true, recordHistory = true)
        }
        if (unreadIds.isNotEmpty()) {
          rssRepository.updatePostReadStatus(
            unreadIds,
            read = false,
            recordHistory = !isInitialSync,
          )
        }
        if (starredIds.isNotEmpty()) {
          rssRepository.updateBookmarkStatus(starredIds, bookmarked = true)
        }
        if (unstarredIds.isNotEmpty()) {
          rssRepository.updateBookmarkStatus(unstarredIds, bookmarked = false)
        }
        if (syncedIds.isNotEmpty()) {
          rssRepository.updatePostSyncedAt(syncedIds, Clock.System.now())
        }
      }

      totalFetched += entries.size
      if (entriesPayload.total > 0) {
        onProgress?.invoke(totalFetched, entriesPayload.total)
      }

      if (entries.size < limit) break
      val nextCursor = if (useForwardCursor) entries.maxOf { it.id } else entries.minOf { it.id }
      if (useForwardCursor) {
        if (cursor != null && nextCursor <= cursor) break
      } else {
        if (cursor != null && nextCursor >= cursor) break
      }
      cursor = nextCursor
    }

    return hasNewArticlesOverall
  }

  private suspend fun fetchStarredEntryIds(): Set<String> {
    val bookmarkIds = mutableSetOf<String>()
    var cursor: Long? = null
    val limit = STATUS_PAGE_SIZE
    while (true) {
      val entries =
        minifluxSource
          .entries(
            starred = true,
            status = null,
            limit = limit,
            offset = null,
            beforeEntryId = cursor,
            order = "id",
            direction = "desc",
          )
          .entries
      if (entries.isEmpty()) break
      bookmarkIds.addAll(entries.map { it.id.toString() })
      if (entries.size < limit) break
      val nextCursor = entries.minOf { it.id }
      if (cursor != null && nextCursor >= cursor) break
      cursor = nextCursor
    }
    return bookmarkIds
  }

  private suspend fun syncStatuses(isInitialSync: Boolean = false) {
    val unreadIds = mutableSetOf<String>()
    var cursor: Long? = null
    val limit = STATUS_PAGE_SIZE
    while (true) {
      val entries =
        minifluxSource
          .entries(
            status = "unread",
            limit = limit,
            offset = null,
            beforeEntryId = cursor,
            order = "id",
            direction = "desc",
          )
          .entries
      if (entries.isEmpty()) break
      unreadIds.addAll(entries.map { it.id.toString() })
      if (entries.size < limit) break
      val nextCursor = entries.minOf { it.id }
      if (cursor != null && nextCursor >= cursor) break
      cursor = nextCursor
    }

    // Fetch starred entries to get bookmark IDs
    val bookmarkIds = fetchStarredEntryIds()

    var localOffset = 0L
    var localPosts: List<Post> = emptyList()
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
        val remoteBookmarked = post.remoteId in bookmarkIds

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
      if (toBookmark.isNotEmpty()) rssRepository.updateBookmarkStatus(toBookmark, bookmarked = true)
      if (toUnbookmark.isNotEmpty())
        rssRepository.updateBookmarkStatus(toUnbookmark, bookmarked = false)
      if (toUpdateSyncedAt.isNotEmpty())
        rssRepository.updatePostSyncedAt(toUpdateSyncedAt, Clock.System.now())

      localOffset += localPosts.size
    } while (localPosts.size >= LOCAL_POSTS_PAGE_SIZE)
  }

  private suspend fun syncChangedEntryStatuses(
    changedAfter: Long,
    allowFullContentDownload: Boolean,
  ) {
    val limit = STATUS_PAGE_SIZE
    var cursor: Long? = null
    val downloadFullContent =
      allowFullContentDownload && settingsRepository.downloadFullContent.first()
    while (true) {
      val payload =
        minifluxSource.entries(
          changedAfter = changedAfter,
          limit = limit,
          offset = null,
          beforeEntryId = cursor,
          order = "id",
          direction = "desc",
        )
      val entries = payload.entries
      if (entries.isEmpty()) break

      val remoteIds = entries.map { it.id.toString() }.toSet()
      val localByRemoteId = rssRepository.postsByRemoteIds(remoteIds).associateBy { it.remoteId }

      val toMarkRead = mutableSetOf<String>()
      val toMarkUnread = mutableSetOf<String>()
      val toBookmark = mutableSetOf<String>()
      val toUnbookmark = mutableSetOf<String>()
      val toUpdateSyncedAt = mutableSetOf<String>()
      val missingEntries =
        mutableListOf<dev.sasikanth.rss.reader.core.model.remote.miniflux.MinifluxEntry>()

      entries.forEach { entry ->
        val remoteId = entry.id.toString()
        val localPost = localByRemoteId[remoteId]
        if (localPost == null) {
          if (entry.starred) {
            missingEntries.add(entry)
          }
          return@forEach
        }
        if (localPost.syncedAt >= localPost.updatedAt) {
          val remoteRead = entry.status == "read"
          var changed = false
          if (localPost.read != remoteRead) {
            if (remoteRead) toMarkRead.add(localPost.id) else toMarkUnread.add(localPost.id)
            changed = true
          }
          if (localPost.bookmarked != entry.starred) {
            if (entry.starred) toBookmark.add(localPost.id) else toUnbookmark.add(localPost.id)
            changed = true
          }
          if (changed) {
            toUpdateSyncedAt.add(localPost.id)
          }
        }
      }

      if (toMarkRead.isNotEmpty()) {
        rssRepository.updatePostReadStatus(toMarkRead, read = true, recordHistory = true)
      }
      if (toMarkUnread.isNotEmpty()) {
        rssRepository.updatePostReadStatus(toMarkUnread, read = false, recordHistory = true)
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

      if (missingEntries.isNotEmpty()) {
        val feedRemoteIds = missingEntries.map { it.feedId.toString() }.toSet()
        val existingFeeds =
          rssRepository.feedsByRemoteIds(feedRemoteIds).associateBy { it.remoteId }
        val postsByFeed = mutableMapOf<String, MutableList<PostPayload>>()
        missingEntries.forEach { entry ->
          val feed = existingFeeds[entry.feedId.toString()] ?: return@forEach
          val (htmlContent, postPubDateInMillis) =
            withContext(dispatchersProvider.default) {
              articleHtmlParser.parse(entry.content) to entry.publishedAt.dateStringToEpochMillis()
            }
          val audioUrl =
            entry.enclosures
              .firstOrNull { it.mimeType.startsWith("audio/", ignoreCase = true) }
              ?.url ?: htmlContent?.audioUrl
          val enclosureImage =
            entry.enclosures
              .firstOrNull { it.mimeType.startsWith("image/", ignoreCase = true) }
              ?.url
          val isVideoPost = UrlUtils.videoProviderName(entry.url) != null
          val fullContentResult =
            if (
              downloadFullContent &&
                entry.url.isNotBlank() &&
                audioUrl.isNullOrBlank() &&
                !isVideoPost
            ) {
              fullArticleFetcher.fetch(entry.url, entry.id.toString())
            } else {
              null
            }
          postsByFeed
            .getOrPut(feed.id) { mutableListOf() }
            .add(
              PostPayload(
                title = entry.title,
                link = entry.url,
                description = htmlContent?.textContent ?: "",
                rawContent = htmlContent?.cleanedHtml ?: entry.content,
                imageUrl =
                  enclosureImage
                    ?: UrlUtils.upgradeYouTubeThumbnail(htmlContent?.heroImage)
                    ?: UrlUtils.youTubeThumbnail(entry.url),
                audioUrl = audioUrl,
                date = postPubDateInMillis ?: Clock.System.now().toEpochMilliseconds(),
                commentsLink = entry.commentsUrl,
                fullContent = fullContentResult?.getOrNull(),
                fullContentUnavailable =
                  fullContentResult?.exceptionOrNull() is FullArticleUnavailableException,
                isDateParsedCorrectly = postPubDateInMillis != null,
                remoteId = entry.id.toString(),
                authors = normalizePostAuthors(listOf(entry.author?.decodeHTMLString())),
              )
            )
        }
        postsByFeed.forEach { (feedId, posts) ->
          val feed = existingFeeds.values.find { it.id == feedId } ?: return@forEach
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
        val insertedByRemoteId =
          rssRepository
            .postsByRemoteIds(missingEntries.map { it.id.toString() }.toSet())
            .associateBy { it.remoteId }
        val insertedReadIds = mutableSetOf<String>()
        val insertedStarredIds = mutableSetOf<String>()
        val insertedSyncedIds = mutableSetOf<String>()
        missingEntries.forEach { entry ->
          val localPost = insertedByRemoteId[entry.id.toString()] ?: return@forEach
          if (entry.status == "read") insertedReadIds.add(localPost.id)
          if (entry.starred) insertedStarredIds.add(localPost.id)
          insertedSyncedIds.add(localPost.id)
        }
        if (insertedReadIds.isNotEmpty()) {
          rssRepository.updatePostReadStatus(insertedReadIds, read = true, recordHistory = false)
        }
        if (insertedStarredIds.isNotEmpty()) {
          rssRepository.updateBookmarkStatus(insertedStarredIds, bookmarked = true)
        }
        if (insertedSyncedIds.isNotEmpty()) {
          rssRepository.updatePostSyncedAt(insertedSyncedIds, Clock.System.now())
        }
      }

      if (entries.size < limit) break
      val nextCursor = entries.minOf { it.id }
      if (cursor != null && nextCursor >= cursor) break
      cursor = nextCursor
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

      val bookmarkDirtyPosts =
        dirtyPosts.filter { post ->
          post.bookmarkUpdatedAt != null && post.bookmarkUpdatedAt!! > post.syncedAt
        }
      val remoteBookmarkIds =
        if (bookmarkDirtyPosts.isNotEmpty()) fetchStarredEntryIds() else emptySet()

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

        if (post in bookmarkDirtyPosts) {
          if (post.bookmarked && post.remoteId !in remoteBookmarkIds) {
            toBookmark.add(remoteId)
          } else if (!post.bookmarked && post.remoteId in remoteBookmarkIds) {
            toUnbookmark.add(remoteId)
          }
        }
      }

      toMarkRead.chunked(STATUS_BATCH_SIZE).forEach { ids -> minifluxSource.markEntriesAsRead(ids) }
      toMarkUnread.chunked(STATUS_BATCH_SIZE).forEach { ids ->
        minifluxSource.markEntriesAsUnread(ids)
      }
      toBookmark.chunked(STATUS_BATCH_SIZE).forEach { ids -> minifluxSource.addBookmarks(ids) }
      toUnbookmark.chunked(STATUS_BATCH_SIZE).forEach { ids -> minifluxSource.removeBookmarks(ids) }

      rssRepository.updatePostsSyncedAtIfUnchanged(dirtyPosts)
    }
  }

  private fun updateSyncState(newState: SyncState) {
    _syncState.value = newState
  }

  private suspend fun findOrCreateDefaultCategory(
    categories: List<MinifluxCategory>,
    syncStartTime: Instant,
  ): MinifluxCategory {
    val category =
      categories.find { it.title.equals(DEFAULT_CATEGORY_TITLE, ignoreCase = true) }
        ?: minifluxSource.addCategory(DEFAULT_CATEGORY_TITLE)

    rssRepository.upsertGroup(
      id = nameBasedUuidOf(category.title).toString(),
      name = category.title,
      pinnedAt = null,
      updatedAt = syncStartTime,
      isDeleted = false,
      remoteId = category.id.toString(),
    )

    return category
  }

  private fun MinifluxFeed.toHealthUpdate(feedId: String): RemoteFeedHealthUpdate {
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
}
