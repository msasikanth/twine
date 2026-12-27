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

import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.PostFlag
import dev.sasikanth.rss.reader.data.database.BlockedWord
import dev.sasikanth.rss.reader.data.database.FeedGroup as DbFeedGroup
import dev.sasikanth.rss.reader.data.database.Post
import dev.sasikanth.rss.reader.data.database.PostContent
import dev.sasikanth.rss.reader.data.database.PostHighlight
import dev.sasikanth.rss.reader.data.database.PostNote
import dev.sasikanth.rss.reader.data.database.ReaderDatabase
import dev.sasikanth.rss.reader.data.database.ReadingHistory
import dev.sasikanth.rss.reader.data.database.SavedSearch
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.data.database.User
import dev.sasikanth.rss.reader.data.database.adapter.DateAdapter
import dev.sasikanth.rss.reader.data.database.adapter.PostFlagsAdapter
import dev.sasikanth.rss.reader.data.sync.FeedSyncEntity
import dev.sasikanth.rss.reader.data.sync.GroupSyncEntity
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json

class SourcesCustomOrderTest {

  private lateinit var database: ReaderDatabase
  private lateinit var repository: RssRepository
  private val dateAdapter = DateAdapter
  private val noopWidgetUpdater =
    object : WidgetUpdater {
      override fun updateUnreadWidget() {}
    }
  private val dispatchers =
    object : DispatchersProvider {
      override val main: CoroutineDispatcher = Dispatchers.Unconfined
      override val io: CoroutineDispatcher = Dispatchers.Unconfined
      override val default: CoroutineDispatcher = Dispatchers.Unconfined
      override val databaseRead: CoroutineDispatcher = Dispatchers.Unconfined
      override val databaseWrite: CoroutineDispatcher = Dispatchers.Unconfined
    }

  @BeforeTest
  fun setup() {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    database =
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
          dev.sasikanth.rss.reader.data.database.Feed.Adapter(
            createdAtAdapter = dateAdapter,
            pinnedAtAdapter = dateAdapter,
            lastCleanUpAtAdapter = dateAdapter,
            lastUpdatedAtAdapter = dateAdapter,
            lastFetchAttemptAtAdapter = dateAdapter,
            lastSuccessfulFetchAtAdapter = dateAdapter,
            retryAfterAdapter = dateAdapter,
          ),
        feedGroupAdapter =
          DbFeedGroup.Adapter(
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
    val tx = TransactionRunner(database)
    repository =
      RssRepository(
        transactionRunner = tx,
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
        readingTimeCalculator = ReadingTimeCalculator(dispatchers),
        widgetUpdater = noopWidgetUpdater,
        dispatchersProvider = dispatchers,
        bookmarkRepository =
          BookmarkRepository(
            database.bookmarkQueries,
            database.postQueries,
            tx,
            noopWidgetUpdater,
            dispatchers,
          ),
        readingHistoryRepository =
          ReadingHistoryRepository(database.readingHistoryQueries, dispatchers),
        feedGroupRepository =
          FeedGroupRepository(
            database.feedGroupQueries,
            database.feedGroupFeedQueries,
            tx,
            noopWidgetUpdater,
            dispatchers,
          ),
        sourceRepository = SourceRepository(database.sourceQueries, dispatchers),
        feedRepository =
          FeedRepository(database.feedQueries, database.feedSearchFTSQueries, tx, dispatchers),
        postRepository = PostRepository(database.postQueries, dispatchers),
        syncRepository =
          SyncRepository(
            database.feedQueries,
            database.postQueries,
            database.blockedWordsQueries,
            database.postSearchFTSQueries,
            database.feedGroupFeedQueries,
            tx,
            noopWidgetUpdater,
            dispatchers,
          ),
      )
  }

  private fun insertFeed(id: String, name: String, createdAtMs: Long, hasUnread: Boolean) {
    val t = Instant.fromEpochMilliseconds(createdAtMs)
    database.feedQueries.upsert(
      id = id,
      name = name,
      icon = "",
      description = "",
      homepageLink = "https://example.com/$id",
      createdAt = t,
      link = "https://example.com/$id/rss",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = true,
      lastUpdatedAt = t,
      enableNotifications = false,
      coverArtUrl = null,
      lastFetchAttemptAt = t,
      lastSuccessfulFetchAt = t,
    )
    if (hasUnread) {
      database.postQueries.upsertFeedPost(
        id = "p-$id",
        sourceId = id,
        title = "Post $id",
        description = "",
        imageUrl = null,
        audioUrl = null,
        audioDuration = 0L,
        postDate = t,
        createdAt = t,
        updatedAt = t,
        syncedAt = t,
        link = "https://example.com/$id/post",
        commentsLink = null,
        flags = emptySet<PostFlag>(),
        isDateParsedCorrectly = 1L,
        remoteId = null,
        contentType = 0L,
      )
    }
  }

  @Test
  fun newFeedsAndGroupsInsertAtTopAndInterleaveInCustomOrder() = runTest {
    insertFeed("f1", "Alpha", createdAtMs = 1000L, hasUnread = true)
    val g1 = repository.createGroup("Beta")
    insertFeed("f2", "Gamma", createdAtMs = 3000L, hasUnread = true)

    val topLevel = repository.topLevelSources(orderBy = FeedsOrderBy.Custom).first()
    assertEquals(listOf("f2", g1, "f1"), topLevel.map { it.id })
  }

  @Test
  fun reorderUnderUnreadOnlyKeepsHiddenReadItemsAnchored() = runTest {
    insertFeed("f1", "Charlie", createdAtMs = 1000L, hasUnread = true)
    insertFeed("f2", "Bravo", createdAtMs = 2000L, hasUnread = false)
    insertFeed("f3", "Alpha", createdAtMs = 3000L, hasUnread = true)

    // Alphabetical order: f3 (Alpha, pos 0), f2 (Bravo, pos 1, hidden), f1 (Charlie, pos 2)
    val visibleBefore =
      repository.topLevelSources(orderBy = FeedsOrderBy.Alphabetical, unreadOnly = true).first()
    assertEquals(listOf("f3", "f1"), visibleBefore.map { it.id })

    val visibleAfter = listOf(visibleBefore[1], visibleBefore[0])
    repository.applySourcesTreeMutation(
      previousSortOrder = FeedsOrderBy.Alphabetical,
      switchToCustomSort = true,
      visibleRootBefore = visibleBefore,
      visibleRootAfter = visibleAfter,
      affectedGroupFeedsBefore = emptyMap(),
      affectedGroupFeedsAfter = emptyMap(),
      groupMembershipChange = null,
    )

    val allCustom =
      repository.topLevelSources(orderBy = FeedsOrderBy.Custom, unreadOnly = false).first()
    assertEquals(listOf("f1", "f2", "f3"), allCustom.map { it.id })
  }

  @Test
  fun movingFeedOutOfGroupUpdatesLastUpdatedAtAndInsertsAtRoot() = runTest {
    insertFeed("f1", "Feed One", createdAtMs = 1000L, hasUnread = true)
    val g1 = repository.createGroup("Group One")
    repository.addFeedIdsToGroups(setOf(g1), listOf("f1"))

    val oldUpdatedAt = database.feedQueries.feed("f1").executeAsOne().lastUpdatedAt
    val groupBefore = repository.topLevelSources(orderBy = FeedsOrderBy.Custom).first()
    val f1 =
      Feed(
        id = "f1",
        name = "Feed One",
        icon = "",
        description = "",
        link = "",
        homepageLink = "",
        createdAt = Instant.fromEpochMilliseconds(1000L),
        pinnedAt = null,
      )

    repository.applySourcesTreeMutation(
      previousSortOrder = FeedsOrderBy.Custom,
      switchToCustomSort = true,
      visibleRootBefore = groupBefore,
      visibleRootAfter = groupBefore + f1,
      affectedGroupFeedsBefore = mapOf(g1 to listOf(f1)),
      affectedGroupFeedsAfter = mapOf(g1 to emptyList()),
      groupMembershipChange = GroupMembershipMove(feedId = "f1", fromGroupId = g1, toGroupId = null),
    )

    val afterRoot = repository.topLevelSources(orderBy = FeedsOrderBy.Custom).first()
    assertEquals(listOf(g1, "f1"), afterRoot.map { it.id })
    val newUpdatedAt = database.feedQueries.feed("f1").executeAsOne().lastUpdatedAt
    assertNotNull(newUpdatedAt)
    assertTrue(newUpdatedAt >= (oldUpdatedAt ?: Instant.DISTANT_PAST))
  }

  @Test
  fun syncEntitiesDefaultAndPreservePosition() {
    val json = Json { ignoreUnknownKeys = true }
    val legacyFeed =
      json.decodeFromString<FeedSyncEntity>(
        """{"id":"1","name":"A","link":"l","homepageLink":"h"}"""
      )
    assertEquals(0.0, legacyFeed.position)

    val encodedGroup =
      json.encodeToString(GroupSyncEntity(id = "g1", name = "Tech", position = 3.5))
    val decodedGroup = json.decodeFromString<GroupSyncEntity>(encodedGroup)
    assertEquals(3.5, decodedGroup.position)
  }

  @Test
  fun computeUpdatedPositionsHandlesInsertionAndPermutation() {
    val permuted =
      computeUpdatedPositions(
        beforeIds = listOf("a", "b", "c"),
        beforePositions = mapOf("a" to 0.0, "b" to 2.0, "c" to 5.0),
        afterIds = listOf("c", "b", "a"),
      )
    assertEquals(0.0, permuted["c"])
    assertEquals(2.0, permuted["b"])
    assertEquals(5.0, permuted["a"])

    val insertedMiddle =
      computeUpdatedPositions(
        beforeIds = listOf("a", "c"),
        beforePositions = mapOf("a" to 0.0, "c" to 4.0),
        afterIds = listOf("a", "x", "c"),
      )
    assertEquals(2.0, insertedMiddle["x"])
  }

  @Test
  fun upsertGroupPreservesCustomPositionWhenPositionIsNullAndUpdatesWhenExplicit() = runTest {
    val g1 = repository.createGroup("Tech")
    database.feedGroupQueries.updatePosition(
      position = 7.5,
      updatedAt = Instant.fromEpochMilliseconds(1000L),
      id = g1,
    )

    repository.upsertGroup(
      id = g1,
      name = "Tech Renamed",
      pinnedAt = null,
      updatedAt = Instant.fromEpochMilliseconds(2000L),
      isDeleted = false,
      remoteId = "remote-1",
      position = null,
    )
    val preserved = repository.feedGroupBlocking(g1)
    assertNotNull(preserved)
    assertEquals("Tech Renamed", preserved.name)
    assertEquals(7.5, preserved.position)

    repository.upsertGroup(
      id = g1,
      name = "Tech Renamed",
      pinnedAt = null,
      updatedAt = Instant.fromEpochMilliseconds(3000L),
      isDeleted = false,
      remoteId = "remote-1",
      position = 42.0,
    )
    val updated = repository.feedGroupBlocking(g1)
    assertNotNull(updated)
    assertEquals(42.0, updated.position)
  }

  @Test
  fun movingMultiGroupFeedBetweenGroupsPreservesOtherMembership() = runTest {
    insertFeed("f1", "Shared Feed", createdAtMs = 1000L, hasUnread = true)
    val g1 = repository.createGroup("Group One")
    val g2 = repository.createGroup("Group Two")
    val g3 = repository.createGroup("Group Three")
    repository.addFeedIdsToGroups(setOf(g1, g2), listOf("f1"))

    val f1 =
      Feed(
        id = "f1",
        name = "Shared Feed",
        icon = "",
        description = "",
        link = "",
        homepageLink = "",
        createdAt = Instant.fromEpochMilliseconds(1000L),
        pinnedAt = null,
      )
    val rootBefore = repository.topLevelSources(orderBy = FeedsOrderBy.Custom).first()

    repository.applySourcesTreeMutation(
      previousSortOrder = FeedsOrderBy.Custom,
      switchToCustomSort = false,
      visibleRootBefore = rootBefore,
      visibleRootAfter = rootBefore,
      affectedGroupFeedsBefore = mapOf(g2 to listOf(f1), g3 to emptyList()),
      affectedGroupFeedsAfter = mapOf(g2 to emptyList(), g3 to listOf(f1)),
      groupMembershipChange = GroupMembershipMove(feedId = "f1", fromGroupId = g2, toGroupId = g3),
    )

    val groupsAfter =
      database.feedGroupFeedQueries
        .groupIdsForFeed("f1")
        .executeAsList()
        .mapNotNull { it.feedGroupId }
        .toSet()
    assertEquals(setOf(g1, g3), groupsAfter)
  }

  @Test
  fun movingMultiGroupFeedToRootWhileStillInAnotherGroupKeepsRootPositionUntouched() = runTest {
    insertFeed("f1", "Shared Feed", createdAtMs = 1000L, hasUnread = true)
    database.feedQueries.updatePositionOnly(position = 99.0, id = "f1")
    val g1 = repository.createGroup("Group One")
    val g2 = repository.createGroup("Group Two")
    repository.addFeedIdsToGroups(setOf(g1, g2), listOf("f1"))

    val f1 =
      Feed(
        id = "f1",
        name = "Shared Feed",
        icon = "",
        description = "",
        link = "",
        homepageLink = "",
        createdAt = Instant.fromEpochMilliseconds(1000L),
        pinnedAt = null,
      )
    val rootBefore = repository.topLevelSources(orderBy = FeedsOrderBy.Custom).first()

    repository.applySourcesTreeMutation(
      previousSortOrder = FeedsOrderBy.Custom,
      switchToCustomSort = false,
      visibleRootBefore = rootBefore,
      visibleRootAfter = rootBefore + f1,
      affectedGroupFeedsBefore = mapOf(g2 to listOf(f1)),
      affectedGroupFeedsAfter = mapOf(g2 to emptyList()),
      groupMembershipChange = GroupMembershipMove(feedId = "f1", fromGroupId = g2, toGroupId = null),
    )

    val groupsAfter =
      database.feedGroupFeedQueries
        .groupIdsForFeed("f1")
        .executeAsList()
        .mapNotNull { it.feedGroupId }
        .toSet()
    assertEquals(setOf(g1), groupsAfter)
    assertEquals(99.0, database.feedQueries.feed("f1").executeAsOne().position)
  }

  @Test
  fun computeUpdatedPositionsBreaksTiesForPermutationsAndInsertions() {
    val allTied =
      computeUpdatedPositions(
        beforeIds = listOf("a", "b", "c"),
        beforePositions = mapOf("a" to 0.0, "b" to 0.0, "c" to 0.0),
        afterIds = listOf("c", "b", "a"),
      )
    assertTrue(allTied.getValue("c") < allTied.getValue("b"))
    assertTrue(allTied.getValue("b") < allTied.getValue("a"))

    val partiallyTied =
      computeUpdatedPositions(
        beforeIds = listOf("a", "b", "c", "d"),
        beforePositions = mapOf("a" to 0.0, "b" to 0.0, "c" to 1.0, "d" to 5.0),
        afterIds = listOf("b", "a", "c", "d"),
      )
    assertTrue(partiallyTied.getValue("b") < partiallyTied.getValue("a"))
    assertTrue(partiallyTied.getValue("a") < partiallyTied.getValue("c"))
    assertEquals(1.0, partiallyTied.getValue("c"))
    assertEquals(5.0, partiallyTied.getValue("d"))

    val insertedBetweenTied =
      computeUpdatedPositions(
        beforeIds = listOf("a", "b", "c"),
        beforePositions = mapOf("a" to 0.0, "b" to 0.0, "c" to 4.0),
        afterIds = listOf("a", "x", "b", "c"),
      )
    assertTrue(insertedBetweenTied.getValue("a") < insertedBetweenTied.getValue("x"))
    assertTrue(insertedBetweenTied.getValue("x") < insertedBetweenTied.getValue("b"))
    assertTrue(insertedBetweenTied.getValue("b") < insertedBetweenTied.getValue("c"))
    assertEquals(4.0, insertedBetweenTied.getValue("c"))
  }

  @Test
  fun ungroupingAndDeletingGroupAssignsDistinctTopLevelPositionsAndAllowsCustomReorder() = runTest {
    insertFeed("f1", "One", createdAtMs = 1000L, hasUnread = true)
    insertFeed("f2", "Two", createdAtMs = 2000L, hasUnread = true)
    val g1 = repository.createGroup("Group One")
    val g2 = repository.createGroup("Group Two")
    repository.addFeedIdsToGroups(setOf(g1), listOf("f1"))
    repository.addFeedIdsToGroups(setOf(g2), listOf("f2"))

    repository.removeFeedIdsFromGroups(setOf(g1), listOf("f1"))
    val g2Model = repository.feedGroupBlocking(g2)!!
    repository.markSourcesAsDeleted(setOf(g2Model))

    val beforeReorder = repository.topLevelSources(orderBy = FeedsOrderBy.Custom).first()
    assertEquals(3, beforeReorder.map { it.position }.toSet().size)
    assertEquals(listOf("f2", "f1", g1), beforeReorder.map { it.id })

    val afterReorder = listOf(beforeReorder[2], beforeReorder[0], beforeReorder[1])
    repository.applySourcesTreeMutation(
      previousSortOrder = FeedsOrderBy.Custom,
      switchToCustomSort = false,
      visibleRootBefore = beforeReorder,
      visibleRootAfter = afterReorder,
      affectedGroupFeedsBefore = emptyMap(),
      affectedGroupFeedsAfter = emptyMap(),
      groupMembershipChange = null,
    )

    val persisted = repository.topLevelSources(orderBy = FeedsOrderBy.Custom).first()
    assertEquals(listOf(g1, "f2", "f1"), persisted.map { it.id })
  }

  @Test
  fun firstCustomTransitionBumpsTimestampsForRepositionedSources() = runTest {
    insertFeed("f1", "Charlie", createdAtMs = 1000L, hasUnread = true)
    insertFeed("f2", "Alpha", createdAtMs = 2000L, hasUnread = true)
    val oldUpdatedAtF1 = database.feedQueries.feed("f1").executeAsOne().lastUpdatedAt
    val oldUpdatedAtF2 = database.feedQueries.feed("f2").executeAsOne().lastUpdatedAt

    val visibleBefore = repository.topLevelSources(orderBy = FeedsOrderBy.Alphabetical).first()
    assertEquals(listOf("f2", "f1"), visibleBefore.map { it.id })

    val visibleAfter = listOf(visibleBefore[1], visibleBefore[0])
    repository.applySourcesTreeMutation(
      previousSortOrder = FeedsOrderBy.Alphabetical,
      switchToCustomSort = true,
      visibleRootBefore = visibleBefore,
      visibleRootAfter = visibleAfter,
      affectedGroupFeedsBefore = emptyMap(),
      affectedGroupFeedsAfter = emptyMap(),
      groupMembershipChange = null,
    )

    val newUpdatedAtF1 = database.feedQueries.feed("f1").executeAsOne().lastUpdatedAt
    val newUpdatedAtF2 = database.feedQueries.feed("f2").executeAsOne().lastUpdatedAt
    assertNotNull(newUpdatedAtF1)
    assertNotNull(newUpdatedAtF2)
    assertTrue(newUpdatedAtF1 > (oldUpdatedAtF1 ?: Instant.DISTANT_PAST))
    assertTrue(newUpdatedAtF2 > (oldUpdatedAtF2 ?: Instant.DISTANT_PAST))
  }

  @Test
  fun consecutiveMutationsUseDatabasePositionsInsteadOfStaleUiSnapshots() = runTest {
    insertFeed("f1", "Alpha", createdAtMs = 1000L, hasUnread = true)
    insertFeed("f2", "Bravo", createdAtMs = 2000L, hasUnread = true)
    insertFeed("fHidden", "Charlie", createdAtMs = 3000L, hasUnread = false)
    insertFeed("f3", "Delta", createdAtMs = 4000L, hasUnread = true)

    val visibleBeforeFirst =
      repository.topLevelSources(orderBy = FeedsOrderBy.Alphabetical, unreadOnly = true).first()
    assertEquals(listOf("f1", "f2", "f3"), visibleBeforeFirst.map { it.id })

    val optimisticAfterFirst =
      listOf(visibleBeforeFirst[1], visibleBeforeFirst[0], visibleBeforeFirst[2])
    repository.applySourcesTreeMutation(
      previousSortOrder = FeedsOrderBy.Alphabetical,
      switchToCustomSort = true,
      visibleRootBefore = visibleBeforeFirst,
      visibleRootAfter = optimisticAfterFirst,
      affectedGroupFeedsBefore = emptyMap(),
      affectedGroupFeedsAfter = emptyMap(),
      groupMembershipChange = null,
    )

    val optimisticAfterSecond =
      listOf(optimisticAfterFirst[0], optimisticAfterFirst[2], optimisticAfterFirst[1])
    repository.applySourcesTreeMutation(
      previousSortOrder = FeedsOrderBy.Custom,
      switchToCustomSort = true,
      visibleRootBefore = optimisticAfterFirst,
      visibleRootAfter = optimisticAfterSecond,
      affectedGroupFeedsBefore = emptyMap(),
      affectedGroupFeedsAfter = emptyMap(),
      groupMembershipChange = null,
    )

    val allCustom =
      repository.topLevelSources(orderBy = FeedsOrderBy.Custom, unreadOnly = false).first()
    assertEquals(listOf("f2", "f3", "fHidden", "f1"), allCustom.map { it.id })
  }

  @Test
  fun reorderingInsideGroupLeavesTiedRootPositionsAndTimestampsUntouched() = runTest {
    insertFeed("root1", "Root One", createdAtMs = 1000L, hasUnread = true)
    insertFeed("rootHidden", "Root Hidden", createdAtMs = 2000L, hasUnread = false)
    insertFeed("root2", "Root Two", createdAtMs = 3000L, hasUnread = true)
    database.feedQueries.updatePositionOnly(position = 0.0, id = "root1")
    database.feedQueries.updatePositionOnly(position = 0.0, id = "rootHidden")
    database.feedQueries.updatePositionOnly(position = 0.0, id = "root2")

    insertFeed("c1", "Child One", createdAtMs = 4000L, hasUnread = true)
    insertFeed("c2", "Child Two", createdAtMs = 5000L, hasUnread = true)
    val g1 = repository.createGroup("Group One")
    database.feedGroupQueries.updatePositionOnly(position = 0.0, id = g1)
    repository.replaceFeedsInGroup(g1, listOf("c1", "c2"))

    val oldRoot1UpdatedAt = database.feedQueries.feed("root1").executeAsOne().lastUpdatedAt
    val oldRoot2UpdatedAt = database.feedQueries.feed("root2").executeAsOne().lastUpdatedAt

    val visibleRoot =
      repository.topLevelSources(orderBy = FeedsOrderBy.Custom, unreadOnly = true).first()
    val groupFeedsBefore =
      repository.feedsInGroups(groupIds = setOf(g1), orderBy = FeedsOrderBy.Custom).first()[g1]!!
    assertEquals(listOf("c1", "c2"), groupFeedsBefore.map { it.id })

    repository.applySourcesTreeMutation(
      previousSortOrder = FeedsOrderBy.Custom,
      switchToCustomSort = true,
      visibleRootBefore = visibleRoot,
      visibleRootAfter = visibleRoot,
      affectedGroupFeedsBefore = mapOf(g1 to groupFeedsBefore),
      affectedGroupFeedsAfter = mapOf(g1 to groupFeedsBefore.reversed()),
      groupMembershipChange = null,
    )

    val groupFeedsAfter =
      repository.feedsInGroups(groupIds = setOf(g1), orderBy = FeedsOrderBy.Custom).first()[g1]!!
    assertEquals(listOf("c2", "c1"), groupFeedsAfter.map { it.id })
    assertEquals(0.0, database.feedQueries.feed("root1").executeAsOne().position)
    assertEquals(0.0, database.feedQueries.feed("rootHidden").executeAsOne().position)
    assertEquals(0.0, database.feedQueries.feed("root2").executeAsOne().position)
    assertEquals(oldRoot1UpdatedAt, database.feedQueries.feed("root1").executeAsOne().lastUpdatedAt)
    assertEquals(oldRoot2UpdatedAt, database.feedQueries.feed("root2").executeAsOne().lastUpdatedAt)
  }

  @Test
  fun addFeedIdsToGroupsPreservesExistingIntraGroupOrderAndAssignsTopPositionWhenUngrouped() =
    runTest {
      insertFeed("f1", "One", createdAtMs = 1000L, hasUnread = true)
      insertFeed("f2", "Two", createdAtMs = 2000L, hasUnread = true)
      insertFeed("f3", "Three", createdAtMs = 3000L, hasUnread = true)
      val g1 = repository.createGroup("Group One")
      val g2 = repository.createGroup("Group Two")
      repository.replaceFeedsInGroup(g1, listOf("f1", "f2", "f3"))

      repository.addFeedIdsToGroups(groupIds = setOf(g1, g2), feedIds = listOf("f2"))

      val g1Feeds =
        repository.feedsInGroups(groupIds = setOf(g1), orderBy = FeedsOrderBy.Custom).first()[g1]!!
      assertEquals(listOf("f1", "f2", "f3"), g1Feeds.map { it.id })

      val oldUpdatedAt = database.feedQueries.feed("f2").executeAsOne().lastUpdatedAt
      repository.addFeedIdsToGroups(groupIds = emptySet(), feedIds = listOf("f2"))

      val topLevel = repository.topLevelSources(orderBy = FeedsOrderBy.Custom).first()
      assertEquals("f2", topLevel.first().id)
      assertEquals(topLevel.size, topLevel.map { it.position }.toSet().size)
      val newUpdatedAt = database.feedQueries.feed("f2").executeAsOne().lastUpdatedAt
      assertNotNull(newUpdatedAt)
      assertTrue(newUpdatedAt >= (oldUpdatedAt ?: Instant.DISTANT_PAST))
    }
}
