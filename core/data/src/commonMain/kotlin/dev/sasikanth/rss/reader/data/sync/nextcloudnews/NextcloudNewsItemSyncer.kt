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

import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.Post
import dev.sasikanth.rss.reader.core.model.local.normalizePostAuthors
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.model.remote.PostPayload
import dev.sasikanth.rss.reader.core.model.remote.nextcloudnews.NextcloudNewsItem
import dev.sasikanth.rss.reader.core.network.FullArticleFetcher
import dev.sasikanth.rss.reader.core.network.FullArticleUnavailableException
import dev.sasikanth.rss.reader.core.network.nextcloudnews.NextcloudNewsSource
import dev.sasikanth.rss.reader.core.network.parser.common.ArticleHtmlParser
import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import dev.sasikanth.rss.reader.data.repository.BookmarkRepository
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.SyncRepository
import dev.sasikanth.rss.reader.util.DispatchersProvider
import dev.sasikanth.rss.reader.util.decodeHTMLString
import kotlin.time.Clock
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.withContext

internal class NextcloudNewsItemSyncer(
  private val nextcloudNewsSource: NextcloudNewsSource,
  private val feedRepository: FeedRepository,
  private val postRepository: PostRepository,
  private val bookmarkRepository: BookmarkRepository,
  private val syncRepository: SyncRepository,
  private val dispatchersProvider: DispatchersProvider,
  private val articleHtmlParser: ArticleHtmlParser,
  private val settingsRepository: SettingsRepository,
  private val fullArticleFetcher: FullArticleFetcher,
) {

  private companion object {
    private const val ARTICLE_PAGE_SIZE = 200
    private const val LOCAL_POSTS_PAGE_SIZE = 1000
    private const val STATUS_BATCH_SIZE = 500
    private val AUDIO_FILE_EXTENSIONS = listOf(".mp3", ".m4a", ".ogg", ".aac", ".opus", ".wav")
  }

  suspend fun syncArticlesForFeed(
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

  suspend fun syncAllArticlesGlobal(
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

  suspend fun syncNewerArticlesGlobal(afterItemId: Long) {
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

  suspend fun syncNewerArticlesForFeed(feedRemoteId: Long, afterItemId: Long): Boolean {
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

  suspend fun upsertItems(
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
      syncRepository.postsByRemoteIds(remoteIds).associateBy { it.remoteId }
    val existingPostsByLink = postRepository.postsByLinks(urls).associateBy { it.link }
    val existingFeeds =
      withContext(dispatchersProvider.databaseRead) {
          syncRepository.feedsByRemoteIds(feedRemoteIds)
        }
        .associateBy { it.remoteId }

    val newItems = mutableListOf<Triple<NextcloudNewsItem, String, Feed>>()
    items.forEach { item ->
      val remoteId = item.id.toString()
      val postLink =
        item.url?.takeIf { it.isNotBlank() } ?: item.guid.takeIf { it.isNotBlank() } ?: remoteId
      val localPost = existingPostsByRemoteId[remoteId] ?: existingPostsByLink[postLink]

      if (localPost != null) {
        if (localPost.remoteId != remoteId) {
          syncRepository.updatePostRemoteId(remoteId, localPost.id)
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

    return insertedRemoteIds
  }

  suspend fun syncStarredArticles(allowFullContentDownload: Boolean = true): Set<String> {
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

  suspend fun syncStatuses(isInitialSync: Boolean = false, starredIds: Set<String>) {
    val unreadIds = fetchUnreadItemIds()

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
        postRepository.updatePostReadStatus(toMarkRead, read = true, recordHistory = !isInitialSync)
      }
      if (toMarkUnread.isNotEmpty()) {
        postRepository.updatePostReadStatus(
          toMarkUnread,
          read = false,
          recordHistory = !isInitialSync,
        )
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

      localOffset += localPosts.size
    } while (localPosts.size >= LOCAL_POSTS_PAGE_SIZE)
  }

  suspend fun reconcileItemsStatuses(items: List<NextcloudNewsItem>, isInitialSync: Boolean) {
    if (items.isEmpty()) return

    val itemsByRemoteId = items.associateBy { it.id.toString() }
    val localPosts = syncRepository.postsByRemoteIds(itemsByRemoteId.keys)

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
      postRepository.updatePostReadStatus(toMarkRead, read = true, recordHistory = !isInitialSync)
    }
    if (toMarkUnread.isNotEmpty()) {
      postRepository.updatePostReadStatus(
        toMarkUnread,
        read = false,
        recordHistory = !isInitialSync,
      )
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

      syncRepository.updatePostsSyncedAtIfUnchanged(dirtyPosts)
    }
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

  private fun isAudioEnclosure(enclosureLink: String?, enclosureMime: String?): Boolean {
    if (enclosureLink.isNullOrBlank()) return false
    if (enclosureMime != null) {
      return enclosureMime.startsWith("audio/", ignoreCase = true)
    }
    val path = enclosureLink.substringBefore('?').substringBefore('#')
    return AUDIO_FILE_EXTENSIONS.any { path.endsWith(it, ignoreCase = true) }
  }
}
