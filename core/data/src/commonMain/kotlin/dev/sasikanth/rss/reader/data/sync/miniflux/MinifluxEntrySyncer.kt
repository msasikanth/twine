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

import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.Post
import dev.sasikanth.rss.reader.core.model.local.normalizePostAuthors
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.model.remote.PostPayload
import dev.sasikanth.rss.reader.core.model.remote.miniflux.MinifluxEntry
import dev.sasikanth.rss.reader.core.network.FullArticleFetcher
import dev.sasikanth.rss.reader.core.network.FullArticleUnavailableException
import dev.sasikanth.rss.reader.core.network.miniflux.MinifluxSource
import dev.sasikanth.rss.reader.core.network.parser.common.ArticleHtmlParser
import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import dev.sasikanth.rss.reader.data.repository.BookmarkRepository
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.SyncRepository
import dev.sasikanth.rss.reader.util.DispatchersProvider
import dev.sasikanth.rss.reader.util.dateStringToEpochMillis
import dev.sasikanth.rss.reader.util.decodeHTMLString
import kotlin.time.Clock
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext

internal class MinifluxEntrySyncer(
  private val minifluxSource: MinifluxSource,
  private val feedRepository: FeedRepository,
  private val postRepository: PostRepository,
  private val bookmarkRepository: BookmarkRepository,
  private val syncRepository: SyncRepository,
  private val dispatchersProvider: DispatchersProvider,
  private val articleHtmlParser: ArticleHtmlParser,
  private val settingsRepository: SettingsRepository,
  private val fullArticleFetcher: FullArticleFetcher,
) {

  companion object {
    private const val ARTICLE_PAGE_SIZE = 200
    private const val LOCAL_POSTS_PAGE_SIZE = 1000
    private const val STATUS_PAGE_SIZE = 500
    private const val STATUS_BATCH_SIZE = 500
  }

  suspend fun syncArticles(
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
      val feed = feedRepository.allFeedsBlocking().find { it.remoteId == feedId.toString() }
      if (feed != null) {
        currentAfterEntryId = syncRepository.latestPostRemoteIdForFeed(feed.id)?.toLongOrNull()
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
        syncRepository.postsByRemoteIds(remoteIds).associateBy { it.remoteId }
      val existingPostsByLink = postRepository.postsByLinks(urls).associateBy { it.link }
      val existingFeeds =
        withContext(dispatchersProvider.databaseRead) {
            syncRepository.feedsByRemoteIds(feedRemoteIds)
          }
          .associateBy { it.remoteId }

      val newEntries = mutableListOf<Pair<MinifluxEntry, Feed>>()
      entries.forEach { entry ->
        val remoteId = entry.id.toString()
        val localPost = existingPostsByRemoteId[remoteId] ?: existingPostsByLink[entry.url]

        if (localPost != null) {
          if (localPost.remoteId != remoteId) {
            syncRepository.updatePostRemoteId(remoteId, localPost.id)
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
        val (htmlContent, postPubDateInMillis) = parsedNewEntries[index]
        val postPayload =
          toPostPayload(
            entry = entry,
            htmlContent = htmlContent,
            postPubDateInMillis = postPubDateInMillis,
            downloadFullContent = downloadFullContent,
          )
        postsToUpsertByFeed.getOrPut(feed.id) { mutableListOf() }.add(postPayload)
        hasNewArticlesOverall = true
      }

      upsertPostsByFeed(postsToUpsertByFeed, existingFeeds)

      if (applyRemoteStatuses && entries.isNotEmpty()) {
        val newlyInsertedRemoteIds = newEntries.map { (entry, _) -> entry.id.toString() }.toSet()
        val insertedByRemoteId =
          syncRepository.postsByRemoteIds(entries.map { it.id.toString() }.toSet()).associateBy {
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
          postRepository.updatePostReadStatus(
            readIdsWithoutHistory,
            read = true,
            recordHistory = false,
          )
        }
        if (readIdsWithHistory.isNotEmpty()) {
          postRepository.updatePostReadStatus(readIdsWithHistory, read = true, recordHistory = true)
        }
        if (unreadIds.isNotEmpty()) {
          postRepository.updatePostReadStatus(
            unreadIds,
            read = false,
            recordHistory = !isInitialSync,
          )
        }
        if (starredIds.isNotEmpty()) {
          bookmarkRepository.updateBookmarkStatus(starredIds, bookmarked = true)
        }
        if (unstarredIds.isNotEmpty()) {
          bookmarkRepository.updateBookmarkStatus(unstarredIds, bookmarked = false)
        }
        if (syncedIds.isNotEmpty()) {
          syncRepository.updatePostSyncedAt(syncedIds, Clock.System.now())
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

  suspend fun syncStatuses(isInitialSync: Boolean = false) {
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
    var localPosts: List<Post>
    do {
      localPosts =
        syncRepository.postsWithRemoteIdPaged(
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
        postRepository.updatePostReadStatus(toMarkRead, read = true, recordHistory = !isInitialSync)
      }
      if (toMarkUnread.isNotEmpty()) {
        postRepository.updatePostReadStatus(
          toMarkUnread,
          read = false,
          recordHistory = !isInitialSync,
        )
      }
      if (toBookmark.isNotEmpty())
        bookmarkRepository.updateBookmarkStatus(toBookmark, bookmarked = true)
      if (toUnbookmark.isNotEmpty())
        bookmarkRepository.updateBookmarkStatus(toUnbookmark, bookmarked = false)
      if (toUpdateSyncedAt.isNotEmpty())
        syncRepository.updatePostSyncedAt(toUpdateSyncedAt, Clock.System.now())

      localOffset += localPosts.size
    } while (localPosts.size >= LOCAL_POSTS_PAGE_SIZE)
  }

  suspend fun syncChangedEntryStatuses(changedAfter: Long, allowFullContentDownload: Boolean) {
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
      val localByRemoteId = syncRepository.postsByRemoteIds(remoteIds).associateBy { it.remoteId }

      val toMarkRead = mutableSetOf<String>()
      val toMarkUnread = mutableSetOf<String>()
      val toBookmark = mutableSetOf<String>()
      val toUnbookmark = mutableSetOf<String>()
      val toUpdateSyncedAt = mutableSetOf<String>()
      val missingEntries = mutableListOf<MinifluxEntry>()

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
        postRepository.updatePostReadStatus(toMarkRead, read = true, recordHistory = true)
      }
      if (toMarkUnread.isNotEmpty()) {
        postRepository.updatePostReadStatus(toMarkUnread, read = false, recordHistory = true)
      }
      if (toBookmark.isNotEmpty()) {
        bookmarkRepository.updateBookmarkStatus(toBookmark, bookmarked = true)
      }
      if (toUnbookmark.isNotEmpty()) {
        bookmarkRepository.updateBookmarkStatus(toUnbookmark, bookmarked = false)
      }
      if (toUpdateSyncedAt.isNotEmpty()) {
        syncRepository.updatePostSyncedAt(toUpdateSyncedAt, Clock.System.now())
      }

      if (missingEntries.isNotEmpty()) {
        val feedRemoteIds = missingEntries.map { it.feedId.toString() }.toSet()
        val existingFeeds =
          syncRepository.feedsByRemoteIds(feedRemoteIds).associateBy { it.remoteId }
        val postsByFeed = mutableMapOf<String, MutableList<PostPayload>>()
        missingEntries.forEach { entry ->
          val feed = existingFeeds[entry.feedId.toString()] ?: return@forEach
          val (htmlContent, postPubDateInMillis) =
            withContext(dispatchersProvider.default) {
              articleHtmlParser.parse(entry.content) to entry.publishedAt.dateStringToEpochMillis()
            }
          postsByFeed
            .getOrPut(feed.id) { mutableListOf() }
            .add(
              toPostPayload(
                entry = entry,
                htmlContent = htmlContent,
                postPubDateInMillis = postPubDateInMillis,
                downloadFullContent = downloadFullContent,
              )
            )
        }
        upsertPostsByFeed(postsByFeed, existingFeeds)
        val insertedByRemoteId =
          syncRepository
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
          postRepository.updatePostReadStatus(insertedReadIds, read = true, recordHistory = false)
        }
        if (insertedStarredIds.isNotEmpty()) {
          bookmarkRepository.updateBookmarkStatus(insertedStarredIds, bookmarked = true)
        }
        if (insertedSyncedIds.isNotEmpty()) {
          syncRepository.updatePostSyncedAt(insertedSyncedIds, Clock.System.now())
        }
      }

      if (entries.size < limit) break
      val nextCursor = entries.minOf { it.id }
      if (cursor != null && nextCursor >= cursor) break
      cursor = nextCursor
    }
  }

  suspend fun pushStatusChanges(feedId: String? = null) {
    while (true) {
      val dirtyPosts =
        if (feedId != null) {
          syncRepository.postsWithLocalChangesForFeedPaged(
            feedId = feedId,
            limit = LOCAL_POSTS_PAGE_SIZE.toLong(),
            offset = 0,
          )
        } else {
          syncRepository.postsWithLocalChangesPaged(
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

      syncRepository.updatePostsSyncedAtIfUnchanged(dirtyPosts)
    }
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

  private suspend fun toPostPayload(
    entry: MinifluxEntry,
    htmlContent: ArticleHtmlParser.Result?,
    postPubDateInMillis: Long?,
    downloadFullContent: Boolean,
  ): PostPayload {
    val remoteId = entry.id.toString()
    val audioUrl =
      entry.enclosures.firstOrNull { it.mimeType.startsWith("audio/", ignoreCase = true) }?.url
        ?: htmlContent?.audioUrl
    val enclosureImage =
      entry.enclosures.firstOrNull { it.mimeType.startsWith("image/", ignoreCase = true) }?.url
    val isVideoPost = UrlUtils.videoProviderName(entry.url) != null
    val fullContentResult =
      if (
        downloadFullContent && entry.url.isNotBlank() && audioUrl.isNullOrBlank() && !isVideoPost
      ) {
        fullArticleFetcher.fetch(entry.url, remoteId)
      } else {
        null
      }
    return PostPayload(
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
  }

  private suspend fun upsertPostsByFeed(
    postsByFeed: Map<String, List<PostPayload>>,
    existingFeeds: Map<String?, Feed>,
  ) {
    postsByFeed.forEach { (targetFeedId, posts) ->
      val feed = existingFeeds.values.find { it.id == targetFeedId } ?: return@forEach
      feedRepository.upsertFeedWithPosts(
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
  }
}
