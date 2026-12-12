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

import dev.sasikanth.rss.reader.core.model.local.PostFlag
import dev.sasikanth.rss.reader.core.model.local.SearchFilters
import dev.sasikanth.rss.reader.core.model.local.SearchReadStatus
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.util.nameBasedUuidOf
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.serialization.json.Json

class PostSyncTest {

  private val json = Json { ignoreUnknownKeys = true }

  @Test
  fun filterPostsShouldExcludeReadPostsOlderThanCleanUpAt() {
    val feedId = "feed-1"
    val cleanUpAt = Instant.fromEpochMilliseconds(1000)
    val cleanUpAtByFeed = mapOf(feedId to cleanUpAt)

    val posts =
      listOf(
        // Read post older than clean-up -> should be filtered
        PostSyncEntity(
          id = "post-1",
          sourceId = feedId,
          title = "Post 1",
          description = "",
          imageUrl = null,
          postDate = 500L,
          createdAt = 0L,
          updatedAt = 0L,
          syncedAt = 0L,
          link = "",
          commentsLink = null,
          flags = setOf(PostFlag.Read),
        ),
        // Read post newer than clean-up -> should be kept
        PostSyncEntity(
          id = "post-2",
          sourceId = feedId,
          title = "Post 2",
          description = "",
          imageUrl = null,
          postDate = 1500L,
          createdAt = 0L,
          updatedAt = 0L,
          syncedAt = 0L,
          link = "",
          commentsLink = null,
          flags = setOf(PostFlag.Read),
        ),
        // Unread post older than clean-up -> should be kept
        PostSyncEntity(
          id = "post-3",
          sourceId = feedId,
          title = "Post 3",
          description = "",
          imageUrl = null,
          postDate = 500L,
          createdAt = 0L,
          updatedAt = 0L,
          syncedAt = 0L,
          link = "",
          commentsLink = null,
          flags = emptySet(),
        ),
        // Bookmarked and read post older than clean-up -> should be kept
        PostSyncEntity(
          id = "post-4",
          sourceId = feedId,
          title = "Post 4",
          description = "",
          imageUrl = null,
          postDate = 500L,
          createdAt = 0L,
          updatedAt = 0L,
          syncedAt = 0L,
          link = "",
          commentsLink = null,
          flags = setOf(PostFlag.Read, PostFlag.Bookmarked),
        ),
      )

    val filtered = FileCloudSyncService.filterPosts(posts, cleanUpAtByFeed)

    assertEquals(3, filtered.size)
    assertEquals(setOf("post-2", "post-3", "post-4"), filtered.map { it.id }.toSet())
  }

  @Test
  fun syncDataSerializationWithPosts() {
    val syncData =
      SyncData(
        version = 2,
        feeds =
          listOf(
            FeedSyncEntity(
              id = "feed-id",
              name = "Feed",
              icon = "https://example.com/icon.png",
              description = "Description",
              link = "https://example.com/feed",
              homepageLink = "https://example.com",
              pinnedAt = 123456789L,
              lastCleanUpAt = 123456789L,
              alwaysFetchSourceArticle = true,
              showFeedFavIcon = false,
              hideFromAllFeeds = false,
              lastUpdatedAt = 123456789L,
              isDeleted = false,
              coverArtUrl = "https://example.com/cover.jpg",
            )
          ),
        groups =
          listOf(
            GroupSyncEntity(
              id = "group-id",
              name = "Group",
              feedIds = listOf("feed-id"),
              pinnedAt = null,
              updatedAt = 123456789L,
              isDeleted = false,
            )
          ),
        bookmarks = listOf("post-1"),
        readPosts = listOf(ReadPostSyncEntity("post-1", 123456789L)),
        blockedWords =
          listOf(
            BlockedWordSyncEntity(
              id = "word-id",
              content = "word",
              isDeleted = false,
              updatedAt = 123456789L,
            )
          ),
        posts =
          listOf(
            PostSyncEntity(
              id = "post-1",
              sourceId = "feed-id",
              title = "Post 1",
              description = "Description 1",
              imageUrl = "https://example.com/image.png",
              postDate = 123456789L,
              createdAt = 123456789L,
              updatedAt = 123456789L,
              syncedAt = 123456789L,
              link = "https://example.com/post-1",
              commentsLink = null,
              flags = setOf(PostFlag.Bookmarked, PostFlag.Read),
              isDeleted = false,
            )
          ),
        postChunks = listOf("/twine_posts_chunk_0.json"),
      )

    val serialized = json.encodeToString(syncData)
    val deserialized = json.decodeFromString<SyncData>(serialized)

    assertEquals(syncData, deserialized)
    assertEquals(1, deserialized.posts.size)
    assertEquals(setOf(PostFlag.Bookmarked, PostFlag.Read), deserialized.posts[0].flags)
    assertEquals(1, deserialized.readPosts.size)
    assertEquals("post-1", deserialized.readPosts[0].id)
  }

  @Test
  fun syncDataDeserializationWithMissingFields() {
    val legacyJson =
      """
      {
        "version": 1,
        "feeds": [
          {
            "id": "feed-id",
            "name": "Feed",
            "link": "https://example.com/feed",
            "homepageLink": "https://example.com"
          }
        ],
        "groups": [
          {
            "id": "group-id",
            "name": "Group"
          }
        ],
        "bookmarks": [],
        "blockedWords": [],
        "posts": []
      }
      """
        .trimIndent()

    val deserialized = json.decodeFromString<SyncData>(legacyJson)

    assertEquals(1, deserialized.feeds.size)
    assertEquals("", deserialized.feeds[0].icon)
    assertEquals("", deserialized.feeds[0].description)
    assertEquals(false, deserialized.feeds[0].alwaysFetchSourceArticle)
    assertEquals(null, deserialized.feeds[0].lastCleanUpAt)
    assertEquals(false, deserialized.feeds[0].isDeleted)
    assertEquals(null, deserialized.feeds[0].coverArtUrl)

    assertEquals(1, deserialized.groups.size)
    assertEquals(emptyList<String>(), deserialized.groups[0].feedIds)
    assertEquals(false, deserialized.groups[0].isDeleted)
    assertEquals(null, deserialized.groups[0].updatedAt)

    assertEquals(emptyList<ReadPostSyncEntity>(), deserialized.readPosts)
  }

  @Test
  fun syncDataDeserializationWithLegacyBlockedWords() {
    val legacyJson =
      """
      {
        "version": 1,
        "feeds": [],
        "groups": [],
        "bookmarks": [],
        "blockedWords": ["elon musk", "musk", "trump"],
        "posts": []
      }
      """
        .trimIndent()

    val deserialized = json.decodeFromString<SyncData>(legacyJson)

    assertEquals(3, deserialized.blockedWords.size)
    assertEquals("elon musk", deserialized.blockedWords[0].content)
    assertEquals("musk", deserialized.blockedWords[1].content)
    assertEquals("trump", deserialized.blockedWords[2].content)
    // Verify ID generation
    assertEquals(nameBasedUuidOf("elon musk").toString(), deserialized.blockedWords[0].id)
  }

  @Test
  fun syncDataSerializationWithPostContent() {
    val syncData =
      SyncData(
        version = 2,
        feeds = emptyList(),
        groups = emptyList(),
        bookmarks = emptyList(),
        blockedWords = emptyList(),
        posts =
          listOf(
            PostSyncEntity(
              id = "post-1",
              sourceId = "feed-id",
              title = "Post 1",
              description = "Description 1",
              imageUrl = null,
              postDate = 0L,
              createdAt = 0L,
              updatedAt = 0L,
              syncedAt = 0L,
              link = "",
              commentsLink = null,
              flags = emptySet(),
              isDeleted = false,
              feedContent = "Raw content",
              articleContent = "HTML content",
            )
          ),
      )

    val serialized = json.encodeToString(syncData)
    val deserialized = json.decodeFromString<SyncData>(serialized)

    assertEquals(syncData, deserialized)
    assertEquals("Raw content", deserialized.posts[0].feedContent)
    assertEquals("HTML content", deserialized.posts[0].articleContent)
    assertEquals(false, deserialized.posts[0].isDeleted)
  }

  @Test
  fun filterPostsShouldKeepBookmarkedPostsRegardlessOfDate() {
    val feedId = "feed-1"
    val cleanUpAt = Instant.fromEpochMilliseconds(1000)
    val cleanUpAtByFeed = mapOf(feedId to cleanUpAt)

    val posts =
      listOf(
        PostSyncEntity(
          id = "post-1",
          sourceId = feedId,
          title = "Post 1",
          description = "",
          imageUrl = null,
          postDate = 500L,
          createdAt = 0L,
          updatedAt = 0L,
          syncedAt = 0L,
          link = "",
          commentsLink = null,
          flags = setOf(PostFlag.Bookmarked),
        )
      )

    val filtered = FileCloudSyncService.filterPosts(posts, cleanUpAtByFeed)

    assertEquals(1, filtered.size)
    assertEquals("post-1", filtered[0].id)
  }

  @Test
  fun syncDataSerializationWithGroupFeedIds() {
    val syncData =
      SyncData(
        version = 2,
        feeds = emptyList(),
        groups =
          listOf(
            GroupSyncEntity(
              id = "group-1",
              name = "Group 1",
              feedIds = listOf("feed-1", "feed-2"),
              pinnedAt = null,
              updatedAt = 1000L,
              isDeleted = false,
            )
          ),
        bookmarks = emptyList(),
        blockedWords = emptyList(),
        posts = emptyList(),
      )

    val serialized = json.encodeToString(syncData)
    val deserialized = json.decodeFromString<SyncData>(serialized)

    assertEquals(syncData, deserialized)
    assertEquals(listOf("feed-1", "feed-2"), deserialized.groups[0].feedIds)
  }

  @Test
  fun syncDataSerializationWithSavedSearches() {
    val syncData =
      SyncData(
        version = 2,
        feeds = emptyList(),
        groups = emptyList(),
        bookmarks = emptyList(),
        blockedWords = emptyList(),
        posts = emptyList(),
        savedSearches =
          listOf(
            SavedSearchSyncEntity(
              id = "saved-1",
              name = "Unread Kotlin",
              query = "kotlin",
              sortOrder = SearchSortOrder.Newest,
              sourceId = "feed-1",
              filters = SearchFilters(readStatus = SearchReadStatus.Unread),
              createdAt = 1000L,
              updatedAt = 2000L,
              lastUsedAt = 2500L,
              isDeleted = false,
            )
          ),
      )

    val serialized = json.encodeToString(syncData)
    val deserialized = json.decodeFromString<SyncData>(serialized)

    assertEquals(syncData, deserialized)
    assertEquals(1, deserialized.savedSearches.size)
    assertEquals("Unread Kotlin", deserialized.savedSearches[0].name)
    assertEquals(SearchReadStatus.Unread, deserialized.savedSearches[0].filters.readStatus)
  }
}
