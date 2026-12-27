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

package dev.sasikanth.rss.reader.data.repository

import androidx.paging.PagingSource
import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.db.SqlDriver
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.BlockedWordTarget
import dev.sasikanth.rss.reader.core.model.local.Feed as LocalFeed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup as LocalFeedGroup
import dev.sasikanth.rss.reader.core.model.local.Post as LocalPost
import dev.sasikanth.rss.reader.core.model.local.PostFlag
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.model.remote.PostPayload
import dev.sasikanth.rss.reader.data.database.BlockedWord
import dev.sasikanth.rss.reader.data.database.Feed
import dev.sasikanth.rss.reader.data.database.FeedGroup
import dev.sasikanth.rss.reader.data.database.Post
import dev.sasikanth.rss.reader.data.database.PostContent
import dev.sasikanth.rss.reader.data.database.PostHighlight
import dev.sasikanth.rss.reader.data.database.PostNote
import dev.sasikanth.rss.reader.data.database.ReaderDatabase
import dev.sasikanth.rss.reader.data.database.ReadingHistory
import dev.sasikanth.rss.reader.data.database.SavedSearch
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.data.database.User
import dev.sasikanth.rss.reader.data.database.adapter.PostFlagsAdapter
import dev.sasikanth.rss.reader.data.sync.BlockedWordSyncEntity
import dev.sasikanth.rss.reader.data.sync.BlockedWordSyncEntityListSerializer
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.util.DispatchersProvider
import dev.sasikanth.rss.reader.util.nameBasedUuidOf
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.serialization.json.Json

@OptIn(ExperimentalCoroutinesApi::class)
class CrossFeedBlockedWordsTestSuite(driver: SqlDriver) {

  private val dispatchersProvider =
    object : DispatchersProvider {
      override val main: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val io: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val default: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val databaseRead: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val databaseWrite: CoroutineDispatcher = UnconfinedTestDispatcher()
    }

  private val dateAdapter =
    object : ColumnAdapter<Instant, Long> {
      override fun decode(databaseValue: Long): Instant =
        Instant.fromEpochMilliseconds(databaseValue)

      override fun encode(value: Instant): Long = value.toEpochMilliseconds()
    }

  private val noopWidgetUpdater =
    object : WidgetUpdater {
      override fun updateUnreadWidget() = Unit
    }

  val database: ReaderDatabase =
    ReaderDatabase(
      driver = driver,
      postAdapter =
        Post.Adapter(
          postDateAdapter = dateAdapter,
          createdAtAdapter = dateAdapter,
          updatedAtAdapter = dateAdapter,
          syncedAtAdapter = dateAdapter,
          flagsAdapter = PostFlagsAdapter,
          bookmarkUpdatedAtAdapter = dateAdapter,
        ),
      feedAdapter =
        Feed.Adapter(
          createdAtAdapter = dateAdapter,
          pinnedAtAdapter = dateAdapter,
          lastCleanUpAtAdapter = dateAdapter,
          lastUpdatedAtAdapter = dateAdapter,
          lastFetchAttemptAtAdapter = dateAdapter,
          lastSuccessfulFetchAtAdapter = dateAdapter,
          retryAfterAdapter = dateAdapter,
        ),
      feedGroupAdapter =
        FeedGroup.Adapter(
          createdAtAdapter = dateAdapter,
          updatedAtAdapter = dateAdapter,
          pinnedAtAdapter = dateAdapter,
        ),
      postContentAdapter = PostContent.Adapter(createdAtAdapter = dateAdapter),
      blockedWordAdapter = BlockedWord.Adapter(updatedAtAdapter = dateAdapter),
      userAdapter = User.Adapter(serviceTypeAdapter = EnumColumnAdapter()),
      readingHistoryAdapter =
        ReadingHistory.Adapter(readAtAdapter = dateAdapter, postDateAdapter = dateAdapter),
      savedSearchAdapter =
        SavedSearch.Adapter(
          createdAtAdapter = dateAdapter,
          updatedAtAdapter = dateAdapter,
          lastUsedAtAdapter = dateAdapter,
        ),
      postHighlightAdapter =
        PostHighlight.Adapter(
          colorAdapter = EnumColumnAdapter(),
          contentSourceAdapter = EnumColumnAdapter(),
          createdAtAdapter = dateAdapter,
          updatedAtAdapter = dateAdapter,
        ),
      postNoteAdapter =
        PostNote.Adapter(createdAtAdapter = dateAdapter, updatedAtAdapter = dateAdapter),
    )

  val rssRepository: RssRepository =
    RssRepository(
      transactionRunner = TransactionRunner(database),
      sqlDriver = driver,
      feedQueries = database.feedQueries,
      postQueries = database.postQueries,
      postContentQueries = database.postContentQueries,
      postSearchFTSQueries = database.postSearchFTSQueries,
      feedGroupQueries = database.feedGroupQueries,
      feedGroupFeedQueries = database.feedGroupFeedQueries,
      sourceQueries = database.sourceQueries,
      blockedWordsQueries = database.blockedWordsQueries,
      appConfigQueries = database.appConfigQueries,
      readingHistoryQueries = database.readingHistoryQueries,
      savedSearchQueries = database.savedSearchQueries,
      postAnnotationQueries = database.postAnnotationQueries,
      readingTimeCalculator = ReadingTimeCalculator(dispatchersProvider),
      widgetUpdater = noopWidgetUpdater,
      dispatchersProvider = dispatchersProvider,
      bookmarkRepository =
        BookmarkRepository(
          database.bookmarkQueries,
          database.postQueries,
          transactionRunner = TransactionRunner(database),
          widgetUpdater = noopWidgetUpdater,
          dispatchersProvider = dispatchersProvider,
        ),
      readingHistoryRepository =
        ReadingHistoryRepository(database.readingHistoryQueries, dispatchersProvider),
      feedGroupRepository =
        FeedGroupRepository(
          database.feedGroupQueries,
          database.feedGroupFeedQueries,
          TransactionRunner(database),
          noopWidgetUpdater,
          dispatchersProvider,
        ),
      sourceRepository = SourceRepository(database.sourceQueries, dispatchersProvider),
      feedRepository =
        FeedRepository(
          database.feedQueries,
          database.feedSearchFTSQueries,
          TransactionRunner(database),
          dispatchersProvider,
        ),
      postRepository = PostRepository(database.postQueries, dispatchersProvider),
      syncRepository =
        SyncRepository(
          feedQueries = database.feedQueries,
          postQueries = database.postQueries,
          blockedWordsQueries = database.blockedWordsQueries,
          postSearchFTSQueries = database.postSearchFTSQueries,
          feedGroupFeedQueries = database.feedGroupFeedQueries,
          transactionRunner = TransactionRunner(database),
          widgetUpdater = noopWidgetUpdater,
          dispatchersProvider = dispatchersProvider,
        ),
    )

  var blockedWordsWidgetUpdates = 0
    private set

  private val blockedWordsWidgetUpdater =
    object : WidgetUpdater {
      override fun updateUnreadWidget() {
        blockedWordsWidgetUpdates++
      }
    }

  val blockedWordsRepository: BlockedWordsRepository =
    BlockedWordsRepository(
      transactionRunner = TransactionRunner(database),
      blockedWordsQueries = database.blockedWordsQueries,
      postQueries = database.postQueries,
      postSearchFTSQueries = database.postSearchFTSQueries,
      feedGroupFeedQueries = database.feedGroupFeedQueries,
      widgetUpdater = blockedWordsWidgetUpdater,
      dispatchersProvider = dispatchersProvider,
    )

  suspend fun blockedFeedFollowedByUnblockedDuplicateAndRefreshKeepsBothBlocked() {
    val sharedLink = "https://example.com/shared-article"
    val postId = nameBasedUuidOf(sharedLink).toString()
    blockedWordsRepository.addWord("spoiler")

    val feedAId =
      rssRepository.upsertFeedWithPosts(
        feedPayload =
          feedPayload(
            feedLink = "https://feed-a.example.com/rss",
            postLink = sharedLink,
            title = "Major Movie Review",
            description = "Full article containing a major spoiler inside",
          ),
        feedId = "feed-a",
      )

    val feedBId =
      rssRepository.upsertFeedWithPosts(
        feedPayload =
          feedPayload(
            feedLink = "https://feed-b.example.com/rss",
            postLink = sharedLink,
            title = "Major Movie Review",
            description = "Short aggregator summary",
          ),
        feedId = "feed-b",
      )

    assertEquals(
      mapOf(feedAId to setOf(PostFlag.Hidden), feedBId to setOf(PostFlag.Hidden)),
      flagsBySource(postId),
    )

    rssRepository.upsertFeedWithPosts(
      feedPayload =
        feedPayload(
          feedLink = "https://feed-b.example.com/rss",
          postLink = sharedLink,
          title = "Major Movie Review",
          description = "Updated aggregator summary without keyword",
        ),
      feedId = feedBId,
    )

    assertEquals(
      mapOf(feedAId to setOf(PostFlag.Hidden), feedBId to setOf(PostFlag.Hidden)),
      flagsBySource(postId),
    )

    rssRepository.upsertFeedWithPosts(
      feedPayload =
        feedPayload(
          feedLink = "https://feed-b.example.com/rss",
          postLink = sharedLink,
          title = "Major Movie Review",
          description = "Refresh with empty flags",
        ),
      feedId = feedBId,
    )

    assertEquals(
      mapOf(feedAId to setOf(PostFlag.Hidden), feedBId to setOf(PostFlag.Hidden)),
      flagsBySource(postId),
    )
  }

  suspend fun unblockedFeedFollowedByBlockedDuplicateBlocksBothAndRemovingWordUnblocksBoth() {
    val sharedLink = "https://example.com/shared-article-2"
    val postId = nameBasedUuidOf(sharedLink).toString()
    blockedWordsRepository.addWord("crypto")
    blockedWordsRepository.addWord("nft")

    val feedAId =
      rssRepository.upsertFeedWithPosts(
        feedPayload =
          feedPayload(
            feedLink = "https://feed-a.example.com/rss",
            postLink = sharedLink,
            title = "Weekly Tech Digest",
            description = "Truncated summary",
          ),
        feedId = "feed-a",
      )
    rssRepository.updatePostReadStatus(read = true, id = postId)

    assertEquals(mapOf(feedAId to setOf(PostFlag.Read)), flagsBySource(postId))

    val feedBId =
      rssRepository.upsertFeedWithPosts(
        feedPayload =
          feedPayload(
            feedLink = "https://feed-b.example.com/rss",
            postLink = sharedLink,
            title = "Weekly Tech Digest",
            description = "Full text discussing crypto markets",
          ),
        feedId = "feed-b",
      )

    assertEquals(
      mapOf(
        feedAId to setOf(PostFlag.Read, PostFlag.Hidden),
        feedBId to setOf(PostFlag.Read, PostFlag.Hidden),
      ),
      flagsBySource(postId),
    )

    val nftWordId = blockedWordsRepository.words().first().first { it.content == "nft" }.id
    blockedWordsRepository.removeWord(nftWordId)

    assertEquals(
      mapOf(
        feedAId to setOf(PostFlag.Read, PostFlag.Hidden),
        feedBId to setOf(PostFlag.Read, PostFlag.Hidden),
      ),
      flagsBySource(postId),
    )

    val cryptoWordId = blockedWordsRepository.words().first().first { it.content == "crypto" }.id
    blockedWordsRepository.removeWord(cryptoWordId)

    assertEquals(
      mapOf(feedAId to setOf(PostFlag.Read), feedBId to setOf(PostFlag.Read)),
      flagsBySource(postId),
    )
  }

  suspend fun singleFeedAndCrossFeedEditedPostsUnblockWhenNoCopyMatchesBlockedWord() {
    val singleLink = "https://example.com/single-post"
    val singlePostId = nameBasedUuidOf(singleLink).toString()
    blockedWordsRepository.addWord("draft-only")

    val feedAId =
      rssRepository.upsertFeedWithPosts(
        feedPayload =
          feedPayload(
            feedLink = "https://feed-a.example.com/rss",
            postLink = singleLink,
            title = "Draft-only headline",
            description = "Initial body",
          ),
        feedId = "feed-a",
      )

    assertEquals(mapOf(feedAId to setOf(PostFlag.Hidden)), flagsBySource(singlePostId))

    rssRepository.upsertFeedWithPosts(
      feedPayload =
        feedPayload(
          feedLink = "https://feed-a.example.com/rss",
          postLink = singleLink,
          title = "Published headline",
          description = "Initial body",
        ),
      feedId = feedAId,
    )

    assertEquals(mapOf(feedAId to emptySet()), flagsBySource(singlePostId))

    val sharedLink = "https://example.com/cross-feed-edited"
    val sharedPostId = nameBasedUuidOf(sharedLink).toString()

    rssRepository.upsertFeedWithPosts(
      feedPayload =
        feedPayload(
          feedLink = "https://feed-a.example.com/rss",
          postLink = sharedLink,
          title = "Draft-only cross-feed title",
          description = "Body",
        ),
      feedId = feedAId,
    )
    val feedBId =
      rssRepository.upsertFeedWithPosts(
        feedPayload =
          feedPayload(
            feedLink = "https://feed-b.example.com/rss",
            postLink = sharedLink,
            title = "Clean aggregator title",
            description = "Short summary",
          ),
        feedId = "feed-b",
      )

    assertEquals(
      mapOf(feedAId to setOf(PostFlag.Hidden), feedBId to setOf(PostFlag.Hidden)),
      flagsBySource(sharedPostId),
    )

    rssRepository.upsertFeedWithPosts(
      feedPayload =
        feedPayload(
          feedLink = "https://feed-a.example.com/rss",
          postLink = sharedLink,
          title = "Final clean cross-feed title",
          description = "Body",
        ),
      feedId = feedAId,
    )

    assertEquals(mapOf(feedAId to emptySet(), feedBId to emptySet()), flagsBySource(sharedPostId))
  }

  suspend fun directUpsertAndSyncRepositoryUpsertPreserveCrossFeedHiddenFlag() {
    val sharedLink = "https://example.com/sync-and-direct-upsert"
    val postId = nameBasedUuidOf(sharedLink).toString()
    insertFeed("feed-a")
    insertFeed("feed-b")
    insertFeed("feed-c")

    blockedWordsRepository.addWord("giveaway")

    rssRepository.upsertPosts(
      listOf(
        localPost(
          id = postId,
          sourceId = "feed-a",
          title = "Mega giveaway announcement",
          description = "Full text",
          link = sharedLink,
          updatedAtEpochMillis = 1_000L,
        )
      )
    )

    assertEquals(mapOf("feed-a" to setOf(PostFlag.Hidden)), flagsBySource(postId))

    rssRepository.upsertPosts(
      listOf(
        localPost(
          id = postId,
          sourceId = "feed-b",
          title = "Announcement",
          description = "Short summary",
          link = sharedLink,
          updatedAtEpochMillis = 1_000L,
        )
      )
    )

    assertEquals(
      mapOf("feed-a" to setOf(PostFlag.Hidden), "feed-b" to setOf(PostFlag.Hidden)),
      flagsBySource(postId),
    )

    rssRepository.upsertPosts(
      listOf(
        localPost(
          id = postId,
          sourceId = "feed-c",
          title = "Announcement",
          description = "Another summary",
          link = sharedLink,
          updatedAtEpochMillis = 2_000L,
        ),
        localPost(
          id = postId,
          sourceId = "feed-b",
          title = "Updated announcement",
          description = "Updated summary",
          link = sharedLink,
          updatedAtEpochMillis = 3_000L,
        ),
      )
    )

    assertEquals(
      mapOf(
        "feed-a" to setOf(PostFlag.Hidden),
        "feed-b" to setOf(PostFlag.Hidden),
        "feed-c" to setOf(PostFlag.Hidden),
      ),
      flagsBySource(postId),
    )

    rssRepository.upsertPosts(
      listOf(
        localPost(
          id = postId,
          sourceId = "feed-a",
          title = "Cleaned announcement",
          description = "Full text",
          link = sharedLink,
          updatedAtEpochMillis = 4_000L,
        )
      )
    )

    assertEquals(
      mapOf("feed-a" to emptySet(), "feed-b" to emptySet(), "feed-c" to emptySet()),
      flagsBySource(postId),
    )
  }

  suspend fun scopedRuleHidesOnlyTargetedFeedCopyOfSharedUrl() {
    val sharedLink = "https://example.com/ai-post"
    val postId = nameBasedUuidOf(sharedLink).toString()

    val hnFeedId =
      rssRepository.upsertFeedWithPosts(
        feedPayload =
          feedPayload(
            feedLink = "https://hn.example.com/rss",
            postLink = sharedLink,
            title = "AI-powered compilers",
            description = "HN discussion",
          ),
        feedId = "feed-hn",
      )
    val blogFeedId =
      rssRepository.upsertFeedWithPosts(
        feedPayload =
          feedPayload(
            feedLink = "https://blog.example.com/rss",
            postLink = sharedLink,
            title = "AI-powered compilers",
            description = "Author blog post",
          ),
        feedId = "feed-blog",
      )

    blockedWordsRepository.saveFilter(
      content = "AI",
      targets = setOf(BlockedWordTarget.Title),
      matchWholeWord = true,
      isGlobal = false,
      feedIds = setOf(hnFeedId),
    )

    assertEquals(
      mapOf(hnFeedId to setOf(PostFlag.Hidden), blogFeedId to emptySet()),
      flagsBySource(postId),
    )
  }

  suspend fun dynamicGroupScopingUpdatesHiddenFlagOnMembershipChange() {
    val postLink = "https://example.com/group-post"
    val postId = nameBasedUuidOf(postLink).toString()
    val feedId =
      rssRepository.upsertFeedWithPosts(
        feedPayload =
          feedPayload(
            feedLink = "https://agg.example.com/rss",
            postLink = postLink,
            title = "Show HN: New tool",
            description = "Summary",
          ),
        feedId = "feed-agg",
      )
    val groupId = rssRepository.createGroup("Aggregators")

    blockedWordsRepository.saveFilter(
      content = "Show HN:",
      targets = setOf(BlockedWordTarget.Title),
      isGlobal = false,
      groupIds = setOf(groupId),
    )

    assertEquals(mapOf(feedId to emptySet()), flagsBySource(postId))

    rssRepository.addFeedIdsToGroups(groupIds = setOf(groupId), feedIds = listOf(feedId))
    assertEquals(mapOf(feedId to setOf(PostFlag.Hidden)), flagsBySource(postId))

    rssRepository.removeFeedIdsFromGroups(groupIds = setOf(groupId), feedIds = listOf(feedId))
    assertEquals(mapOf(feedId to emptySet()), flagsBySource(postId))
  }

  suspend fun bodyAndAuthorTargetsMatchPlainTextAndNormalizedAuthors() {
    val htmlPostLink = "https://example.com/html-body"
    val htmlPostId = nameBasedUuidOf(htmlPostLink).toString()
    val authorPostLink = "https://example.com/author-post"
    val authorPostId = nameBasedUuidOf(authorPostLink).toString()

    rssRepository.upsertFeedWithPosts(
      feedPayload =
        FeedPayload(
          name = "Feed",
          icon = "",
          description = "",
          homepageLink = "https://example.com",
          link = "https://example.com/rss",
          posts =
            listOf(
                PostPayload(
                  title = "Quiet headline",
                  link = htmlPostLink,
                  description = "Short teaser",
                  rawContent = "<div class=\"sponsored-box\"><p>Hidden secretphrase text</p></div>",
                  fullContent = null,
                  imageUrl = null,
                  audioUrl = null,
                  date = 1_000L,
                  commentsLink = null,
                  isDateParsedCorrectly = true,
                ),
                PostPayload(
                  title = "Opinion piece",
                  link = authorPostLink,
                  description = "Just thoughts",
                  rawContent = "<p>Just thoughts</p>",
                  fullContent = null,
                  imageUrl = null,
                  audioUrl = null,
                  date = 1_000L,
                  commentsLink = null,
                  isDateParsedCorrectly = true,
                  authors = listOf("By Jane Doe"),
                ),
              )
              .asFlow(),
        ),
      feedId = "feed-targets",
    )

    blockedWordsRepository.saveFilter(
      content = "sponsored-box",
      targets = setOf(BlockedWordTarget.Body),
      isGlobal = true,
    )
    assertEquals(mapOf("feed-targets" to emptySet()), flagsBySource(htmlPostId))

    blockedWordsRepository.saveFilter(
      content = "secretphrase",
      targets = setOf(BlockedWordTarget.Body),
      isGlobal = true,
    )
    assertEquals(mapOf("feed-targets" to setOf(PostFlag.Hidden)), flagsBySource(htmlPostId))

    blockedWordsRepository.saveFilter(
      content = "Jane Doe",
      targets = setOf(BlockedWordTarget.Author),
      matchWholeWord = true,
      isGlobal = true,
    )
    assertEquals(mapOf("feed-targets" to setOf(PostFlag.Hidden)), flagsBySource(authorPostId))
  }

  suspend fun deletingScopedSourcePrunesOrSoftDeletesWithoutPromotingToGlobal() {
    insertFeed("feed-keep")
    insertFeed("feed-del")
    val groupId = rssRepository.createGroup("Group Keep")

    blockedWordsRepository.saveFilter(
      content = "only-del",
      isGlobal = false,
      feedIds = setOf("feed-del"),
    )
    blockedWordsRepository.saveFilter(
      content = "multi-scope",
      isGlobal = false,
      feedIds = setOf("feed-del", "feed-keep"),
      groupIds = setOf(groupId),
    )

    val feedDel =
      LocalFeed(
        id = "feed-del",
        name = "Delete Me",
        icon = "",
        description = "",
        homepageLink = "https://feed-del.example.com",
        createdAt = Instant.fromEpochMilliseconds(0L),
        link = "https://feed-del.example.com/rss",
        pinnedAt = null,
      )
    rssRepository.markSourcesAsDeleted(setOf(feedDel))

    val activeRules = blockedWordsRepository.words().first()
    assertEquals(listOf("multi-scope"), activeRules.map { it.content })
    val multiRule = activeRules.first()
    assertEquals(false, multiRule.isGlobal)
    assertEquals(setOf("feed-keep"), multiRule.feedIds)
    assertEquals(setOf(groupId), multiRule.groupIds)
  }

  fun syncEntitySerializesAndDeserializesLegacyAndScopedRules() {
    val json = Json { ignoreUnknownKeys = true }
    val legacyJson =
      """["crypto",{"id":"00000000-0000-0000-0000-000000000001","content":"nft","isDeleted":false,"updatedAt":123}]"""
    val decodedLegacy = json.decodeFromString(BlockedWordSyncEntityListSerializer, legacyJson)
    assertEquals(2, decodedLegacy.size)
    assertEquals(true, decodedLegacy[0].isGlobal)
    assertEquals(BlockedWordTarget.DEFAULT, decodedLegacy[0].targets)
    assertEquals(false, decodedLegacy[0].matchWholeWord)
    assertEquals("nft", decodedLegacy[1].content)

    val scoped =
      listOf(
        BlockedWordSyncEntity(
          id = "00000000-0000-0000-0000-000000000002",
          content = "AI",
          isDeleted = false,
          updatedAt = 456L,
          targets = setOf(BlockedWordTarget.Title, BlockedWordTarget.Author),
          matchWholeWord = true,
          isGlobal = false,
          feedIds = setOf("hn"),
          groupIds = setOf("agg"),
        )
      )
    val encoded = json.encodeToString(BlockedWordSyncEntityListSerializer, scoped)
    val roundTripped = json.decodeFromString(BlockedWordSyncEntityListSerializer, encoded)
    assertEquals(scoped, roundTripped)
  }

  suspend fun editingDefaultGlobalRuleIntoScopedRuleDoesNotCollideWithQuickAdd() {
    insertFeed("feed-hn")
    blockedWordsRepository.addWord("AI")
    val originalRule = blockedWordsRepository.words().first().single()

    blockedWordsRepository.saveFilter(
      id = originalRule.id,
      content = "AI",
      targets = setOf(BlockedWordTarget.Title),
      matchWholeWord = true,
      isGlobal = false,
      feedIds = setOf("feed-hn"),
    )

    blockedWordsRepository.addWord("AI")

    val rules = blockedWordsRepository.words().first()
    assertEquals(2, rules.size)
    val scopedRule = rules.single { !it.isGlobal }
    val globalRule = rules.single { it.isGlobal }
    assertEquals(setOf("feed-hn"), scopedRule.feedIds)
    assertEquals(setOf(BlockedWordTarget.Title), scopedRule.targets)
    assertEquals(true, scopedRule.matchWholeWord)
    assertEquals(BlockedWordTarget.DEFAULT, globalRule.targets)
    assertEquals(false, globalRule.matchWholeWord)
  }

  suspend fun editingRuleToMatchExistingRuleDeduplicates() {
    insertFeed("feed-hn")
    blockedWordsRepository.saveFilter(
      content = "crypto",
      targets = setOf(BlockedWordTarget.Title),
      isGlobal = false,
      feedIds = setOf("feed-hn"),
    )
    blockedWordsRepository.saveFilter(
      content = "nft",
      targets = setOf(BlockedWordTarget.Title),
      isGlobal = false,
      feedIds = setOf("feed-hn"),
    )

    val nftRule = blockedWordsRepository.words().first().first { it.content == "nft" }
    blockedWordsRepository.saveFilter(
      id = nftRule.id,
      content = "crypto",
      targets = setOf(BlockedWordTarget.Title),
      isGlobal = false,
      feedIds = setOf("feed-hn"),
    )

    val rules = blockedWordsRepository.words().first()
    assertEquals(listOf("crypto"), rules.map { it.content })
  }

  suspend fun syncingScopedRuleReferencingLocallyDeletedFeedPrunesOrSoftDeletes() {
    insertFeed("feed-keep")
    insertFeed("feed-gone")
    val feedGone =
      LocalFeed(
        id = "feed-gone",
        name = "Gone",
        icon = "",
        description = "",
        homepageLink = "https://feed-gone.example.com",
        createdAt = Instant.fromEpochMilliseconds(0L),
        link = "https://feed-gone.example.com/rss",
        pinnedAt = null,
      )
    rssRepository.markSourcesAsDeleted(setOf(feedGone))

    blockedWordsRepository.upsertBlockedWords(
      listOf(
        BlockedWordSyncEntity(
          id = "00000000-0000-0000-0000-000000000010",
          content = "only-gone",
          isDeleted = false,
          updatedAt = 10_000L,
          isGlobal = false,
          feedIds = setOf("feed-gone"),
        ),
        BlockedWordSyncEntity(
          id = "00000000-0000-0000-0000-000000000011",
          content = "mixed-gone",
          isDeleted = false,
          updatedAt = 10_000L,
          isGlobal = false,
          feedIds = setOf("feed-gone", "feed-keep"),
        ),
      )
    )

    val rules = blockedWordsRepository.words().first()
    assertEquals(listOf("mixed-gone"), rules.map { it.content })
    assertEquals(false, rules.single().isGlobal)
    assertEquals(setOf("feed-keep"), rules.single().feedIds)
  }

  suspend fun syncingScopedRuleReferencingHardDeletedOrMissingSourcePrunesOrSoftDeletes() {
    insertFeed("feed-keep")
    insertFeed("feed-hard-del")
    val feedHardDel =
      LocalFeed(
        id = "feed-hard-del",
        name = "Hard Deleted",
        icon = "",
        description = "",
        homepageLink = "https://feed-hard-del.example.com",
        createdAt = Instant.fromEpochMilliseconds(0L),
        link = "https://feed-hard-del.example.com/rss",
        pinnedAt = null,
      )
    rssRepository.deleteSources(setOf(feedHardDel))

    blockedWordsRepository.upsertBlockedWords(
      listOf(
        BlockedWordSyncEntity(
          id = "00000000-0000-0000-0000-000000000020",
          content = "only-missing",
          isDeleted = false,
          updatedAt = 10_000L,
          isGlobal = false,
          feedIds = setOf("feed-hard-del", "never-existed"),
        ),
        BlockedWordSyncEntity(
          id = "00000000-0000-0000-0000-000000000021",
          content = "mixed-missing",
          isDeleted = false,
          updatedAt = 10_000L,
          isGlobal = false,
          feedIds = setOf("feed-hard-del", "never-existed", "feed-keep"),
        ),
      )
    )

    val rules = blockedWordsRepository.words().first()
    assertEquals(listOf("mixed-missing"), rules.map { it.content })
    assertEquals(false, rules.single().isGlobal)
    assertEquals(setOf("feed-keep"), rules.single().feedIds)
  }

  suspend fun editingAndDeletingClockSkewedRuleProducesMonotonicUpdatedAt() {
    val futureTime = Clock.System.now() + 1.hours
    val ruleId = "00000000-0000-0000-0000-000000000030"
    val remoteEntity =
      BlockedWordSyncEntity(
        id = ruleId,
        content = "skewed",
        isDeleted = false,
        updatedAt = futureTime.toEpochMilliseconds(),
        targets = setOf(BlockedWordTarget.Title),
        isGlobal = true,
      )

    blockedWordsRepository.upsertBlockedWords(listOf(remoteEntity))
    val syncedRule = blockedWordsRepository.words().first().single()

    blockedWordsRepository.saveFilter(
      id = syncedRule.id,
      content = "skewed-edited",
      targets = setOf(BlockedWordTarget.Author),
      matchWholeWord = true,
      isGlobal = true,
    )
    val editedRule = blockedWordsRepository.words().first().single()
    assertTrue(editedRule.updatedAt > futureTime)

    blockedWordsRepository.upsertBlockedWords(listOf(remoteEntity))
    assertEquals("skewed-edited", blockedWordsRepository.words().first().single().content)

    blockedWordsRepository.removeWord(editedRule.id)
    val tombstone =
      blockedWordsRepository.allBlockedWordsBlocking().single { it.id == editedRule.id }
    assertTrue(tombstone.isDeleted)
    assertTrue(tombstone.updatedAt > editedRule.updatedAt)

    blockedWordsRepository.upsertBlockedWords(listOf(remoteEntity))
    assertTrue(blockedWordsRepository.words().first().isEmpty())
  }

  suspend fun activeSourceNamesAndSearchSourcesExcludeDeletedAndMatchCaseInsensitively() {
    insertFeed("feed-alpha")
    insertFeed("feed-pct%test_1")
    insertFeed("feed-deleted")
    val groupId = rssRepository.createGroup("Tech News")
    val deletedGroupId = rssRepository.createGroup("Old Group")
    rssRepository.markSourcesAsDeleted(
      setOf(
        LocalFeed(
          id = "feed-deleted",
          name = "Deleted Feed",
          icon = "",
          description = "",
          homepageLink = "https://feed-deleted.example.com",
          createdAt = Instant.fromEpochMilliseconds(0L),
          link = "https://feed-deleted.example.com/rss",
          pinnedAt = null,
        ),
        LocalFeedGroup(
          id = deletedGroupId,
          name = "Old Group",
          feedIds = emptyList(),
          feedHomepageLinks = emptyList(),
          feedIconLinks = emptyList(),
          feedShowFavIconSettings = emptyList(),
          createdAt = Instant.fromEpochMilliseconds(0L),
          updatedAt = Instant.fromEpochMilliseconds(0L),
          pinnedAt = null,
        ),
      )
    )

    val names = rssRepository.activeSourceNames().first()
    assertEquals(
      mapOf(
        "feed-alpha" to "Feed feed-alpha",
        "feed-pct%test_1" to "Feed feed-pct%test_1",
        groupId to "Tech News",
      ),
      names,
    )

    suspend fun queryIds(query: String): List<String> {
      val result =
        rssRepository
          .searchSources(query)
          .load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
          )
      return (result as PagingSource.LoadResult.Page).data.map(Source::id)
    }

    assertEquals(listOf(groupId), queryIds("tech"))
    assertEquals(listOf("feed-pct%test_1"), queryIds("%test_"))
    assertEquals(setOf("feed-alpha", "feed-pct%test_1", groupId), queryIds("").toSet())
  }

  suspend fun renamingDefaultGlobalRuleAndReAddingOriginalWordPreservesBoth() {
    blockedWordsRepository.addWord("crypto")
    val originalRule = blockedWordsRepository.words().first().single()

    blockedWordsRepository.saveFilter(
      id = originalRule.id,
      content = "nft",
      targets = BlockedWordTarget.DEFAULT,
      matchWholeWord = false,
      isGlobal = true,
    )

    blockedWordsRepository.addWord("crypto")

    val contents = blockedWordsRepository.words().first().map { it.content }.toSet()
    assertEquals(setOf("nft", "crypto"), contents)
  }

  suspend fun reconcilePostIdsIgnoresBookmarkedCopyInSoftDeletedFeed() {
    val sharedLink = "https://example.com/shared-soft-deleted"
    val postId = nameBasedUuidOf(sharedLink).toString()

    rssRepository.upsertFeedWithPosts(
      feedPayload =
        feedPayload(
          feedLink = "https://feed-a.example.com/rss",
          postLink = sharedLink,
          title = "Breaking Crypto News",
          description = "Feed A copy",
        ),
      feedId = "feed-a",
    )
    rssRepository.upsertFeedWithPosts(
      feedPayload =
        feedPayload(
          feedLink = "https://feed-b.example.com/rss",
          postLink = sharedLink,
          title = "Breaking News",
          description = "Clean Feed B copy",
        ),
      feedId = "feed-b",
    )
    rssRepository.updateBookmarkStatus(postIds = setOf(postId), bookmarked = true)
    blockedWordsRepository.addWord("crypto")

    assertEquals(
      mapOf(
        "feed-a" to setOf(PostFlag.Bookmarked, PostFlag.Hidden),
        "feed-b" to setOf(PostFlag.Bookmarked, PostFlag.Hidden),
      ),
      flagsBySource(postId),
    )

    rssRepository.removeFeed("feed-a")

    assertEquals(
      mapOf(
        "feed-a" to setOf(PostFlag.Bookmarked, PostFlag.Hidden),
        "feed-b" to setOf(PostFlag.Bookmarked),
      ),
      flagsBySource(postId),
    )

    rssRepository.upsertFeedWithPosts(
      feedPayload =
        feedPayload(
          feedLink = "https://feed-b.example.com/rss",
          postLink = sharedLink,
          title = "Breaking News Updated",
          description = "Still clean Feed B copy",
        ),
      feedId = "feed-b",
    )

    assertEquals(
      mapOf(
        "feed-a" to setOf(PostFlag.Bookmarked, PostFlag.Hidden),
        "feed-b" to setOf(PostFlag.Bookmarked),
      ),
      flagsBySource(postId),
    )
  }

  suspend fun reconcileAllPostsHandlesMoreThanSingleBatch() {
    val totalPosts = 270
    val posts =
      (0 until totalPosts).map { index ->
        PostPayload(
          title = if (index % 2 == 0) "Match token post $index" else "Regular post $index",
          link = "https://batch.example.com/post/$index",
          description = "Body $index",
          rawContent = null,
          fullContent = null,
          imageUrl = null,
          audioUrl = null,
          date = 1_000L + index,
          commentsLink = null,
          isDateParsedCorrectly = true,
        )
      }
    rssRepository.upsertFeedWithPosts(
      feedPayload =
        FeedPayload(
          name = "Batch Feed",
          icon = "",
          description = "",
          homepageLink = "https://batch.example.com",
          link = "https://batch.example.com/rss",
          posts = posts.asFlow(),
        ),
      feedId = "feed-batch",
    )

    blockedWordsRepository.saveFilter(
      content = "match token",
      targets = setOf(BlockedWordTarget.Title),
      isGlobal = true,
    )

    val allPostIds =
      (0 until totalPosts)
        .map { nameBasedUuidOf("https://batch.example.com/post/$it").toString() }
        .toSet()
    val hiddenAfterBlock =
      rssRepository.postsByIds(allPostIds).count { PostFlag.Hidden in it.flags }
    assertEquals(totalPosts / 2, hiddenAfterBlock)

    val ruleId = blockedWordsRepository.words().first().single().id
    blockedWordsRepository.removeWord(ruleId)

    val hiddenAfterUnblock =
      rssRepository.postsByIds(allPostIds).count { PostFlag.Hidden in it.flags }
    assertEquals(0, hiddenAfterUnblock)
  }

  suspend fun savingScopedRuleForDeletedSourceDoesNotPromoteToGlobal() {
    insertFeed("feed-keep")
    val postLink = "https://feed-keep.example.com/post"
    val postId = nameBasedUuidOf(postLink).toString()
    rssRepository.upsertFeedWithPosts(
      feedPayload =
        feedPayload(
          feedLink = "https://feed-keep.example.com/rss",
          postLink = postLink,
          title = "Keep this visible",
          description = "Contains test word",
        ),
      feedId = "feed-keep",
    )
    insertFeed("feed-del")
    rssRepository.removeFeed("feed-del")

    blockedWordsRepository.saveFilter(
      content = "test",
      isGlobal = false,
      feedIds = setOf("feed-del"),
    )

    assertTrue(blockedWordsRepository.words().first().isEmpty())
    assertEquals(mapOf("feed-keep" to emptySet()), flagsBySource(postId))
  }

  suspend fun activeFiltersSummaryForFeedCountsGlobalAndScopedSeparately() {
    insertFeed("feed-1")
    insertFeed("feed-2")
    val groupId = rssRepository.createGroup("Tech")
    rssRepository.addFeedIdsToGroups(groupIds = setOf(groupId), feedIds = listOf("feed-1"))

    blockedWordsRepository.addWord("global-1")
    blockedWordsRepository.addWord("global-2")
    blockedWordsRepository.saveFilter(
      content = "feed-only",
      isGlobal = false,
      feedIds = setOf("feed-1"),
    )
    blockedWordsRepository.saveFilter(
      content = "group-only",
      isGlobal = false,
      groupIds = setOf(groupId),
    )
    blockedWordsRepository.saveFilter(
      content = "other-feed",
      isGlobal = false,
      feedIds = setOf("feed-2"),
    )

    assertEquals(
      FeedContentFiltersSummary(totalActiveCount = 4, scopedCount = 2),
      blockedWordsRepository.activeFiltersSummaryForFeed("feed-1").first(),
    )
    assertEquals(4, blockedWordsRepository.activeFiltersCountForFeed("feed-1").first())
    assertEquals(
      FeedContentFiltersSummary(totalActiveCount = 3, scopedCount = 1),
      blockedWordsRepository.activeFiltersSummaryForFeed("feed-2").first(),
    )
  }

  suspend fun unchangedBlockedWordsSyncSkipsReconciliationAndWidgetUpdate() {
    val postLink = "https://example.com/sync-skip"
    val postId = nameBasedUuidOf(postLink).toString()
    rssRepository.upsertFeedWithPosts(
      feedPayload =
        feedPayload(
          feedLink = "https://sync-skip.example.com/rss",
          postLink = postLink,
          title = "Crypto market update",
          description = "Daily recap",
        ),
      feedId = "feed-sync-skip",
    )

    val entity =
      BlockedWordSyncEntity(
        id = "00000000-0000-0000-0000-000000000050",
        content = "crypto",
        isDeleted = false,
        updatedAt = 10_000L,
        isGlobal = true,
      )

    blockedWordsWidgetUpdates = 0
    blockedWordsRepository.upsertBlockedWords(listOf(entity))
    assertEquals(1, blockedWordsWidgetUpdates)
    assertEquals(mapOf("feed-sync-skip" to setOf(PostFlag.Hidden)), flagsBySource(postId))

    blockedWordsWidgetUpdates = 0
    blockedWordsRepository.upsertBlockedWords(listOf(entity))
    assertEquals(0, blockedWordsWidgetUpdates)
    assertEquals(mapOf("feed-sync-skip" to setOf(PostFlag.Hidden)), flagsBySource(postId))

    blockedWordsRepository.upsertBlockedWords(listOf(entity), forceReconcile = true)
    assertEquals(1, blockedWordsWidgetUpdates)

    blockedWordsWidgetUpdates = 0
    blockedWordsRepository.upsertBlockedWords(
      listOf(entity.copy(content = "unrelated", updatedAt = 20_000L))
    )
    assertEquals(1, blockedWordsWidgetUpdates)
    assertEquals(mapOf("feed-sync-skip" to emptySet()), flagsBySource(postId))
  }

  suspend fun unchangedFeedRefreshSkipsUnchangedPostsAndReconcilesModifiedAndNewPosts() {
    val feedLink = "https://refresh.example.com/rss"
    val blockedLink = "https://refresh.example.com/blocked"
    val editableLink = "https://refresh.example.com/editable"
    val newBlockedLink = "https://refresh.example.com/new-blocked"

    blockedWordsRepository.addWord("spoiler")

    rssRepository.upsertFeedWithPosts(
      feedPayload =
        FeedPayload(
          name = "Refresh Feed",
          icon = "",
          description = "",
          homepageLink = "https://refresh.example.com",
          link = feedLink,
          posts =
            listOf(
                PostPayload(
                  title = "Big spoiler recap",
                  link = blockedLink,
                  description = "Initial",
                  rawContent = null,
                  fullContent = null,
                  imageUrl = null,
                  audioUrl = null,
                  date = 1_000L,
                  commentsLink = null,
                  isDateParsedCorrectly = true,
                ),
                PostPayload(
                  title = "Clean headline",
                  link = editableLink,
                  description = "Safe text",
                  rawContent = null,
                  fullContent = null,
                  imageUrl = null,
                  audioUrl = null,
                  date = 2_000L,
                  commentsLink = null,
                  isDateParsedCorrectly = true,
                ),
              )
              .asFlow(),
        ),
      feedId = "feed-refresh",
    )

    assertEquals(
      mapOf("feed-refresh" to setOf(PostFlag.Hidden)),
      flagsBySource(nameBasedUuidOf(blockedLink).toString()),
    )
    assertEquals(
      mapOf("feed-refresh" to emptySet()),
      flagsBySource(nameBasedUuidOf(editableLink).toString()),
    )

    rssRepository.upsertFeedWithPosts(
      feedPayload =
        FeedPayload(
          name = "Refresh Feed",
          icon = "",
          description = "",
          homepageLink = "https://refresh.example.com",
          link = feedLink,
          posts =
            listOf(
                PostPayload(
                  title = "Big spoiler recap",
                  link = blockedLink,
                  description = "Initial",
                  rawContent = null,
                  fullContent = null,
                  imageUrl = null,
                  audioUrl = null,
                  date = 1_000L,
                  commentsLink = null,
                  isDateParsedCorrectly = true,
                ),
                PostPayload(
                  title = "Edited spoiler headline",
                  link = editableLink,
                  description = "Safe text",
                  rawContent = null,
                  fullContent = null,
                  imageUrl = null,
                  audioUrl = null,
                  date = 2_000L,
                  commentsLink = null,
                  isDateParsedCorrectly = true,
                ),
                PostPayload(
                  title = "Brand new spoiler",
                  link = newBlockedLink,
                  description = "Fresh post",
                  rawContent = null,
                  fullContent = null,
                  imageUrl = null,
                  audioUrl = null,
                  date = 3_000L,
                  commentsLink = null,
                  isDateParsedCorrectly = true,
                ),
              )
              .asFlow(),
        ),
      feedId = "feed-refresh",
    )

    assertEquals(
      mapOf("feed-refresh" to setOf(PostFlag.Hidden)),
      flagsBySource(nameBasedUuidOf(blockedLink).toString()),
    )
    assertEquals(
      mapOf("feed-refresh" to setOf(PostFlag.Hidden)),
      flagsBySource(nameBasedUuidOf(editableLink).toString()),
    )
    assertEquals(
      mapOf("feed-refresh" to setOf(PostFlag.Hidden)),
      flagsBySource(nameBasedUuidOf(newBlockedLink).toString()),
    )
  }

  suspend fun syncPostUpsertSkipsStaleTimestampRowsAndReconcilesNewerUpdates() {
    val link = "https://example.com/sync-ts"
    val postId = nameBasedUuidOf(link).toString()
    insertFeed("feed-ts")
    blockedWordsRepository.addWord("blocked")

    rssRepository.upsertPosts(
      listOf(
        localPost(
          id = postId,
          sourceId = "feed-ts",
          title = "Clean post",
          description = "Body",
          link = link,
          updatedAtEpochMillis = 2_000L,
        )
      )
    )
    assertEquals(mapOf("feed-ts" to emptySet()), flagsBySource(postId))

    rssRepository.upsertPosts(
      listOf(
        localPost(
          id = postId,
          sourceId = "feed-ts",
          title = "Stale blocked title",
          description = "Body",
          link = link,
          updatedAtEpochMillis = 1_000L,
        )
      )
    )
    assertEquals(mapOf("feed-ts" to emptySet()), flagsBySource(postId))

    rssRepository.upsertPosts(
      listOf(
        localPost(
          id = postId,
          sourceId = "feed-ts",
          title = "Newer blocked title",
          description = "Body",
          link = link,
          updatedAtEpochMillis = 3_000L,
        )
      )
    )
    assertEquals(mapOf("feed-ts" to setOf(PostFlag.Hidden)), flagsBySource(postId))
  }

  private suspend fun flagsBySource(postId: String): Map<String, Set<PostFlag>> {
    return rssRepository.postsByIds(setOf(postId)).associate { it.sourceId to it.flags }
  }

  private fun insertFeed(id: String) {
    database.feedQueries.upsert(
      id = id,
      name = "Feed $id",
      icon = "icon",
      description = "description",
      homepageLink = "https://$id.example.com",
      createdAt = Instant.fromEpochMilliseconds(0L),
      link = "https://$id.example.com/rss",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = false,
      lastUpdatedAt = Instant.fromEpochMilliseconds(0L),
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )
  }

  private fun feedPayload(
    feedLink: String,
    postLink: String,
    title: String,
    description: String,
  ): FeedPayload {
    return FeedPayload(
      name = "Feed",
      icon = "https://example.com/icon.png",
      description = "Feed description",
      homepageLink = "https://example.com",
      link = feedLink,
      posts =
        listOf(
            PostPayload(
              title = title,
              link = postLink,
              description = description,
              rawContent = description,
              fullContent = null,
              imageUrl = null,
              audioUrl = null,
              date = 1_000L,
              commentsLink = null,
              isDateParsedCorrectly = true,
            )
          )
          .asFlow(),
    )
  }

  private fun localPost(
    id: String,
    sourceId: String,
    title: String,
    description: String,
    link: String,
    updatedAtEpochMillis: Long,
  ): LocalPost {
    val updatedAt = Instant.fromEpochMilliseconds(updatedAtEpochMillis)
    return LocalPost(
      id = id,
      sourceId = sourceId,
      title = title,
      description = description,
      imageUrl = null,
      audioUrl = null,
      postDate = Instant.fromEpochMilliseconds(1_000L),
      createdAt = Instant.fromEpochMilliseconds(1_000L),
      updatedAt = updatedAt,
      syncedAt = updatedAt,
      link = link,
      commentsLink = null,
      flags = emptySet(),
      remoteId = null,
      seedColor = null,
      audioProgress = 0,
      audioDuration = 0,
    )
  }
}
