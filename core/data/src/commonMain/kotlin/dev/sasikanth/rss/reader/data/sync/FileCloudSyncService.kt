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

package dev.sasikanth.rss.reader.data.sync

import co.touchlab.kermit.Logger
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.Post
import dev.sasikanth.rss.reader.core.model.local.PostFlag
import dev.sasikanth.rss.reader.data.database.AppConfigQueries
import dev.sasikanth.rss.reader.data.database.PostContentQueries
import dev.sasikanth.rss.reader.data.database.PostQueries
import dev.sasikanth.rss.reader.data.database.PostSearchFTSQueries
import dev.sasikanth.rss.reader.data.database.ReadingHistoryQueries
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.data.refreshpolicy.RefreshPolicy
import dev.sasikanth.rss.reader.data.repository.AnnotationsRepository
import dev.sasikanth.rss.reader.data.repository.BlockedWordsRepository
import dev.sasikanth.rss.reader.data.repository.BookmarkRepository
import dev.sasikanth.rss.reader.data.repository.DatabaseMaintenanceRepository
import dev.sasikanth.rss.reader.data.repository.FeedGroupRepository
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.PostContentRepository
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.repository.SavedSearchRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.SyncRepository
import dev.sasikanth.rss.reader.data.repository.UserRepository
import dev.sasikanth.rss.reader.data.sync.auth.OAuthSessionExpiredException
import dev.sasikanth.rss.reader.data.utils.CURRENT_SEARCH_INDEX_VERSION
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.data.utils.formatAuthorsForSearchIndex
import dev.sasikanth.rss.reader.data.utils.syncPostAuthors
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class FileCloudSyncService(
  private val feedRepository: FeedRepository,
  private val feedGroupRepository: FeedGroupRepository,
  private val bookmarkRepository: BookmarkRepository,
  private val postRepository: PostRepository,
  private val syncRepository: SyncRepository,
  private val databaseMaintenanceRepository: DatabaseMaintenanceRepository,
  private val postContentRepository: PostContentRepository,
  private val blockedWordsRepository: BlockedWordsRepository,
  private val savedSearchRepository: SavedSearchRepository,
  private val annotationsRepository: AnnotationsRepository,
  private val userRepository: UserRepository,
  private val settingsRepository: SettingsRepository,
  private val appConfigQueries: AppConfigQueries,
  private val postQueries: PostQueries,
  private val postContentQueries: PostContentQueries,
  private val postSearchFTSQueries: PostSearchFTSQueries,
  private val readingHistoryQueries: ReadingHistoryQueries,
  private val transactionRunner: TransactionRunner,
  private val readingTimeCalculator: ReadingTimeCalculator,
  private val widgetUpdater: WidgetUpdater,
  private val refreshPolicy: RefreshPolicy,
  private val dispatchersProvider: DispatchersProvider,
) {

  private val json: Json = Json { ignoreUnknownKeys = true }
  private val syncMutex = Mutex()

  suspend fun sync(
    provider: FileCloudServiceProvider,
    updateLastSyncedAt: Boolean = true,
  ): Boolean =
    withContext(dispatchersProvider.io) {
      syncMutex.withLock {
        try {
          val hasLastRefreshedAt = refreshPolicy.hasLastRefreshedAt()
          userRepository.updateLastSyncStatus("SYNCING")
          val config =
            withContext(dispatchersProvider.databaseRead) {
              appConfigQueries.getSyncConfig().executeAsOneOrNull()
            }
          val currentSyncVersion = config?.syncFormatVersion?.toInt() ?: 1

          val metadataFileName = "/twine_sync_metadata.json"
          val remoteDataString =
            provider.download(metadataFileName) ?: provider.download("/twine_sync_data.json")

          if (remoteDataString != null) {
            var remoteData =
              withContext(dispatchersProvider.default) {
                json.decodeFromString<SyncData>(remoteDataString)
              }

            if (remoteData.version < currentSyncVersion) {
              remoteData = migrate(remoteData, currentSyncVersion)
            }

            val remotePosts = remoteData.posts.toMutableList()
            remoteData.postChunks.forEach { chunkFileName ->
              val chunkDataString = provider.download(chunkFileName)
              if (chunkDataString != null) {
                val chunkPosts =
                  withContext(dispatchersProvider.default) {
                    json.decodeFromString<List<PostSyncEntity>>(chunkDataString)
                  }
                remotePosts.addAll(chunkPosts)
              }
            }

            merge(remoteData.copy(posts = remotePosts))
          }

          val feeds =
            feedRepository.allFeedsBlocking().map {
              FeedSyncEntity(
                id = it.id,
                name = it.name,
                icon = it.icon,
                description = it.description,
                link = it.link,
                homepageLink = it.homepageLink,
                pinnedPosition = it.pinnedPosition,
                position = it.position,
                pinnedAt = it.pinnedAt?.toEpochMilliseconds(),
                lastCleanUpAt = it.lastCleanUpAt?.toEpochMilliseconds(),
                alwaysFetchSourceArticle = it.alwaysFetchSourceArticle,
                showFeedFavIcon = it.showFeedFavIcon,
                hideFromAllFeeds = it.hideFromAllFeeds,
                lastUpdatedAt = it.lastUpdatedAt?.toEpochMilliseconds(),
                isDeleted = it.isDeleted,
                coverArtUrl = it.coverArtUrl,
                isPaused = it.isPaused,
              )
            }

          val groups =
            feedGroupRepository.allFeedGroupsBlocking().map {
              GroupSyncEntity(
                id = it.id,
                name = it.name,
                feedIds = it.feedIds,
                pinnedPosition = it.pinnedPosition,
                position = it.position,
                pinnedAt = it.pinnedAt?.toEpochMilliseconds(),
                updatedAt = it.updatedAt.toEpochMilliseconds(),
                isDeleted = it.isDeleted,
              )
            }

          val bookmarks = bookmarkRepository.allBookmarkIdsBlocking()

          val blockedWords =
            blockedWordsRepository.allBlockedWordsBlocking().map {
              BlockedWordSyncEntity(
                id = it.id.toString(),
                content = it.content,
                isDeleted = it.isDeleted,
                updatedAt = it.updatedAt.toEpochMilliseconds(),
                targets = it.targets,
                matchWholeWord = it.matchWholeWord,
                isGlobal = it.isGlobal,
                feedIds = it.feedIds,
                groupIds = it.groupIds,
              )
            }

          val readPosts =
            syncRepository.recentReadPostsBlocking(limit = MAX_READ_POST_TOMBSTONES.toLong())

          val savedSearches =
            savedSearchRepository.allSavedSearchesBlocking().map {
              SavedSearchSyncEntity(
                id = it.id,
                name = it.name,
                query = it.query,
                sortOrder = it.sortOrder,
                sourceId = it.sourceId,
                filters = it.filters,
                createdAt = it.createdAt.toEpochMilliseconds(),
                updatedAt = it.updatedAt.toEpochMilliseconds(),
                lastUsedAt = it.lastUsedAt.toEpochMilliseconds(),
                isDeleted = it.isDeleted,
              )
            }

          val highlights =
            annotationsRepository.allHighlightsBlocking().map {
              HighlightSyncEntity(
                id = it.id,
                postId = it.postId,
                exactText = it.exactText,
                markdownQuote = it.markdownQuote,
                prefix = it.prefix,
                suffix = it.suffix,
                positionRatio = it.positionRatio,
                color = it.color,
                note = it.note,
                contentSource = it.contentSource,
                createdAt = it.createdAt.toEpochMilliseconds(),
                updatedAt = it.updatedAt.toEpochMilliseconds(),
                isDeleted = it.isDeleted,
              )
            }

          val postNotes =
            annotationsRepository.allNotesBlocking().map {
              PostNoteSyncEntity(
                postId = it.postId,
                note = it.note,
                createdAt = it.createdAt.toEpochMilliseconds(),
                updatedAt = it.updatedAt.toEpochMilliseconds(),
                isDeleted = it.isDeleted,
              )
            }

          val annotatedPostIds = annotationsRepository.allAnnotatedPostIdsBlocking()
          val preservedPostIds = (bookmarks + annotatedPostIds).distinct()

          val bookmarkedPosts =
            preservedPostIds
              .chunked(SQLITE_BATCH_SIZE)
              .flatMap { chunk -> postRepository.postsByIds(chunk.toSet()) }
              .distinctBy { it.id }
          val contentsById = postContentRepository.postContentsByIds(bookmarkedPosts.map { it.id })
          val postChunks = mutableListOf<String>()
          val chunkSize = 500

          bookmarkedPosts.chunked(chunkSize).forEachIndexed { index, postsChunk ->
            val chunkFileName = "/twine_posts_chunk_$index.json"
            val postsSyncEntities =
              postsChunk.map {
                val content = contentsById[it.id]
                PostSyncEntity(
                  id = it.id,
                  sourceId = it.sourceId,
                  title = it.title,
                  description = it.description,
                  imageUrl = it.imageUrl,
                  postDate = it.postDate.toEpochMilliseconds(),
                  createdAt = it.createdAt.toEpochMilliseconds(),
                  updatedAt = it.updatedAt.toEpochMilliseconds(),
                  syncedAt = it.syncedAt.toEpochMilliseconds(),
                  link = it.link,
                  commentsLink = it.commentsLink,
                  audioUrl = it.audioUrl,
                  flags = it.flags,
                  feedContent = content?.feedContent,
                  articleContent = content?.articleContent,
                  authors = content?.authors,
                )
              }
            val serializedChunk =
              withContext(dispatchersProvider.default) { json.encodeToString(postsSyncEntities) }
            if (provider.upload(chunkFileName, serializedChunk)) {
              postChunks.add(chunkFileName)
            } else {
              Logger.e { "Failed to upload sync chunk: $chunkFileName, aborting sync" }
              return@withLock false
            }
          }

          val syncData =
            SyncData(
              version = currentSyncVersion,
              feeds = feeds,
              groups = groups,
              bookmarks = bookmarks,
              blockedWords = blockedWords,
              postChunks = postChunks,
              readPosts = readPosts,
              savedSearches = savedSearches,
              highlights = highlights,
              postNotes = postNotes,
            )

          val serializedData =
            withContext(dispatchersProvider.default) { json.encodeToString(syncData) }
          val result = provider.upload(metadataFileName, serializedData)

          if (result) {
            withContext(dispatchersProvider.databaseWrite) {
              appConfigQueries.updateLastSyncedFormatVersion(currentSyncVersion.toLong())
            }
            userRepository.updateLastSyncStatus("SUCCESS")
            if (updateLastSyncedAt) {
              refreshPolicy.updateLastSyncedAt()
            }

            val allFiles = provider.listFiles("/twine_")
            val activeFiles = postChunks + metadataFileName
            allFiles.forEach { file ->
              if (file !in activeFiles && file != "/twine_sync_data.json") {
                provider.deleteFile(file)
              }
            }
          } else {
            userRepository.updateLastSyncStatus("FAILURE")
          }
          if (!hasLastRefreshedAt && (remoteDataString != null || result)) {
            refreshPolicy.updateLastRefreshedAt()
          }
          result
        } catch (e: OAuthSessionExpiredException) {
          Logger.e(e) { "Auth session expired while syncing with ${provider.cloudService}" }
          userRepository.updateLastSyncStatus("FAILURE")
          throw e
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Logger.e(e) { "Failed to sync with ${provider.cloudService}" }
          userRepository.updateLastSyncStatus("FAILURE")
          false
        }
      }
    }

  internal fun migrate(remoteData: SyncData, toVersion: Int): SyncData {
    return remoteData.copy(version = toVersion)
  }

  internal suspend fun merge(remoteData: SyncData) {
    val initialFeeds = feedRepository.allFeedsBlocking()
    val allLocalFeeds = initialFeeds.associateBy { it.id }

    val remoteFeedsToUpsert =
      remoteData.feeds.mapNotNull {
        val localFeed = allLocalFeeds[it.id]
        val remoteUpdatedAt =
          it.lastUpdatedAt?.let(Instant::fromEpochMilliseconds) ?: Instant.DISTANT_PAST
        val localUpdatedAt = localFeed?.lastUpdatedAt ?: Instant.DISTANT_PAST

        if (localFeed == null || remoteUpdatedAt > localUpdatedAt) {
          Feed(
            id = it.id,
            name = it.name,
            icon = it.icon,
            description = it.description,
            link = it.link,
            homepageLink = it.homepageLink,
            createdAt = localFeed?.createdAt ?: Clock.System.now(),
            pinnedAt = it.pinnedAt?.let(Instant::fromEpochMilliseconds),
            lastCleanUpAt = it.lastCleanUpAt?.let(Instant::fromEpochMilliseconds),
            pinnedPosition = it.pinnedPosition,
            position = it.position,
            showFeedFavIcon = it.showFeedFavIcon,
            lastUpdatedAt = it.lastUpdatedAt?.let(Instant::fromEpochMilliseconds),
            refreshInterval = localFeed?.refreshInterval ?: 1.hours,
            isDeleted = it.isDeleted,
            alwaysFetchSourceArticle = it.alwaysFetchSourceArticle,
            hideFromAllFeeds = it.hideFromAllFeeds,
            coverArtUrl = it.coverArtUrl ?: localFeed?.coverArtUrl,
            isPaused = it.isPaused,
          )
        } else {
          null
        }
      }
    val feedDeletionStateChanged =
      remoteFeedsToUpsert.any { remoteFeed ->
        allLocalFeeds[remoteFeed.id]?.isDeleted != remoteFeed.isDeleted
      }
    syncRepository.upsertFeeds(remoteFeedsToUpsert)

    remoteData.feeds.forEach { remoteFeed ->
      val localFeed = allLocalFeeds[remoteFeed.id]
      if (localFeed != null && remoteFeed.lastCleanUpAt != null) {
        val remoteCleanUpAt = Instant.fromEpochMilliseconds(remoteFeed.lastCleanUpAt)
        val localCleanUpAt = localFeed.lastCleanUpAt ?: Instant.DISTANT_PAST
        if (remoteCleanUpAt > localCleanUpAt) {
          databaseMaintenanceRepository.deleteReadPostsForFeedOlderThan(
            remoteFeed.id,
            remoteCleanUpAt,
          )

          val remoteUpdatedAt =
            remoteFeed.lastUpdatedAt?.let(Instant::fromEpochMilliseconds) ?: Instant.DISTANT_PAST
          val localUpdatedAt = localFeed.lastUpdatedAt ?: Instant.DISTANT_PAST
          if (remoteUpdatedAt <= localUpdatedAt) {
            feedRepository.updateFeedsLastCleanUpAt(listOf(remoteFeed.id), remoteCleanUpAt)
          }
        }
      }
    }

    remoteData.groups.forEach { remoteGroup ->
      val remoteUpdatedAt =
        remoteGroup.updatedAt?.let(Instant::fromEpochMilliseconds) ?: Clock.System.now()
      val localGroup = feedGroupRepository.feedGroupBlocking(remoteGroup.id)
      val localUpdatedAt = localGroup?.updatedAt ?: Instant.DISTANT_PAST

      if (remoteUpdatedAt > localUpdatedAt) {
        feedGroupRepository.upsertGroup(
          id = remoteGroup.id,
          name = remoteGroup.name,
          pinnedAt = remoteGroup.pinnedAt?.let(Instant::fromEpochMilliseconds),
          updatedAt = remoteUpdatedAt,
          isDeleted = remoteGroup.isDeleted,
          pinnedPosition = remoteGroup.pinnedPosition,
          position = remoteGroup.position,
        )
        feedGroupRepository.replaceFeedsInGroup(
          groupId = remoteGroup.id,
          feedIds = remoteGroup.feedIds,
        )
      }
    }

    blockedWordsRepository.upsertBlockedWords(
      blockedWords = remoteData.blockedWords,
      forceReconcile = feedDeletionStateChanged,
    )
    savedSearchRepository.upsertSyncSavedSearches(remoteData.savedSearches)
    annotationsRepository.upsertSyncAnnotations(
      highlights = remoteData.highlights,
      notes = remoteData.postNotes,
    )

    val allFeeds = feedRepository.allFeedsBlocking()
    val cleanUpAtByFeed = allFeeds.associate { it.id to (it.lastCleanUpAt ?: Instant.DISTANT_PAST) }

    val activeAnnotatedPostIds = annotationsRepository.allAnnotatedPostIdsBlocking().toSet()
    val filteredRemotePosts = filterPosts(remoteData.posts, cleanUpAtByFeed, activeAnnotatedPostIds)
    val remotePosts =
      filteredRemotePosts.map {
        Post(
          id = it.id,
          sourceId = it.sourceId,
          title = it.title,
          description = it.description,
          imageUrl = it.imageUrl,
          postDate = Instant.fromEpochMilliseconds(it.postDate),
          createdAt = Instant.fromEpochMilliseconds(it.createdAt),
          updatedAt = Instant.fromEpochMilliseconds(it.updatedAt),
          syncedAt = Instant.fromEpochMilliseconds(it.syncedAt),
          link = it.link,
          commentsLink = it.commentsLink,
          audioUrl = it.audioUrl,
          flags = it.flags,
        )
      }
    syncRepository.upsertPosts(remotePosts)

    val remotePostsWithContent =
      filteredRemotePosts.filter {
        it.feedContent != null || it.articleContent != null || it.authors != null
      }
    val contentUpserts =
      if (remotePostsWithContent.isNotEmpty()) {
        withContext(dispatchersProvider.default) {
          remotePostsWithContent.map { remotePost ->
            val extractedFeed = readingTimeCalculator.extract(remotePost.feedContent)
            val extractedArticle =
              remotePost.articleContent?.let {
                readingTimeCalculator.extract(it, stripPageChrome = true)
              }
            PreparedCloudContentUpsert(
              remotePost = remotePost,
              feedPlainText = extractedFeed.plainText,
              articlePlainText = extractedArticle?.plainText,
              feedReadingTime = extractedFeed.readingTimeMinutes.toLong(),
              articleReadingTime = extractedArticle?.readingTimeMinutes?.toLong(),
            )
          }
        }
      } else {
        emptyList()
      }

    val postIdsToMarkRead =
      if (remoteData.readPosts.isNotEmpty()) {
        val remoteReadByPostId = remoteData.readPosts.associateBy { it.id }
        val localPosts =
          remoteReadByPostId.keys.chunked(SQLITE_BATCH_SIZE).flatMap { chunk ->
            postRepository.postsByIds(chunk.toSet())
          }
        localPosts
          .filter { localPost ->
            val remoteReadPost = remoteReadByPostId[localPost.id] ?: return@filter false
            Instant.fromEpochMilliseconds(remoteReadPost.updatedAt) > localPost.updatedAt
          }
          .map { it.id }
          .distinct()
      } else {
        emptyList()
      }

    val changedContentPostIds = mutableSetOf<String>()
    if (postIdsToMarkRead.isNotEmpty() || contentUpserts.isNotEmpty()) {
      val now = Clock.System.now()
      withContext(dispatchersProvider.databaseWrite) {
        transactionRunner.invoke {
          postIdsToMarkRead.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
            postQueries.updatePostsReadStatus(read = 1L, updatedAt = now, ids = chunk)
            readingHistoryQueries.insertReadingHistoryForPosts(readAt = now, postIds = chunk)
          }

          val existingMetadata =
            contentUpserts
              .map { it.remotePost.id }
              .distinct()
              .chunked(SQLITE_BATCH_SIZE)
              .flatMap { chunk ->
                postContentQueries.searchIndexMetadataByIds(chunk).executeAsList()
              }
              .associateBy { it.id }

          contentUpserts.forEach { prepared ->
            val remotePost = prepared.remotePost
            val existing = existingMetadata[remotePost.id]
            val newFeedLen = remotePost.feedContent?.length?.toLong() ?: 0L
            val existingFeedLen = existing?.feedContentLen ?: 0L
            val effectiveEncodedAuthors = remotePost.authors ?: existing?.authors
            val shouldUpdateBody =
              prepared.articlePlainText != null ||
                existing == null ||
                (!existing.hasArticleContent && newFeedLen > existingFeedLen)
            val authorsChanged =
              existing == null ||
                (remotePost.authors != null && remotePost.authors != existing.authors)
            val indexedBody =
              prepared.articlePlainText?.takeIf { it.isNotBlank() } ?: prepared.feedPlainText

            postContentQueries.upsert(
              id = remotePost.id,
              feedContent = remotePost.feedContent,
              feedContentLen = newFeedLen,
              articleContent = remotePost.articleContent,
              createdAt = Instant.fromEpochMilliseconds(remotePost.createdAt),
              feedContentReadingTime = prepared.feedReadingTime,
              articleContentReadingTime = prepared.articleReadingTime,
              chaptersUrl = null,
              chaptersJson = null,
              authors = remotePost.authors,
              searchIndexVersion = CURRENT_SEARCH_INDEX_VERSION,
              articleContentUnavailable = false,
            )

            if (shouldUpdateBody) {
              postSearchFTSQueries.updateSearchContent(
                authors = formatAuthorsForSearchIndex(effectiveEncodedAuthors),
                body = indexedBody,
                id = remotePost.id,
              )
            } else if (remotePost.authors != null && remotePost.authors != existing.authors) {
              postSearchFTSQueries.updateSearchAuthors(
                authors = formatAuthorsForSearchIndex(effectiveEncodedAuthors),
                id = remotePost.id,
              )
            }
            if (authorsChanged) {
              syncPostAuthors(
                postSearchFTSQueries = postSearchFTSQueries,
                postId = remotePost.id,
                encodedAuthors = effectiveEncodedAuthors,
              )
            }
            if (shouldUpdateBody || authorsChanged) {
              changedContentPostIds.add(remotePost.id)
            }
          }

          contentUpserts
            .map { it.remotePost.id }
            .distinct()
            .chunked(SQLITE_BATCH_SIZE)
            .forEach { chunk ->
              postContentQueries.markSearchIndexed(
                version = CURRENT_SEARCH_INDEX_VERSION,
                ids = chunk,
              )
            }
        }
      }
    }

    if (changedContentPostIds.isNotEmpty()) {
      blockedWordsRepository.reconcilePostIds(changedContentPostIds)
    }

    widgetUpdater.updateUnreadWidget()
  }

  companion object {
    private const val SQLITE_BATCH_SIZE = 990
    private const val MAX_READ_POST_TOMBSTONES = 100_000

    internal fun filterPosts(
      remotePosts: List<PostSyncEntity>,
      cleanUpAtByFeed: Map<String, Instant>,
      annotatedPostIds: Set<String> = emptySet(),
    ): List<PostSyncEntity> {
      return remotePosts.filter { remotePost ->
        val cleanUpAt = cleanUpAtByFeed[remotePost.sourceId] ?: Instant.DISTANT_PAST
        val postDate = Instant.fromEpochMilliseconds(remotePost.postDate)
        val isRead = remotePost.flags.contains(PostFlag.Read)
        val isBookmarked = remotePost.flags.contains(PostFlag.Bookmarked)

        if (isBookmarked || remotePost.id in annotatedPostIds) return@filter true

        !(isRead && postDate < cleanUpAt)
      }
    }
  }
}

private data class PreparedCloudContentUpsert(
  val remotePost: PostSyncEntity,
  val feedPlainText: String,
  val articlePlainText: String?,
  val feedReadingTime: Long,
  val articleReadingTime: Long?,
)
