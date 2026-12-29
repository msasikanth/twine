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
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.data.database.ReaderDatabase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class SourceRepositoryTest {

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var database: ReaderDatabase
  private lateinit var sourceRepository: SourceRepository
  private lateinit var feedGroupRepository: FeedGroupRepository

  private val postDate = Instant.fromEpochMilliseconds(1000)
  private val postsAfter = Instant.fromEpochMilliseconds(0)
  private val postsUpperBound = Instant.fromEpochMilliseconds(Long.MAX_VALUE / 2)

  @BeforeTest
  fun setup() {
    driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    database = createTestDatabase(driver)
    val repos = TestRepositories(driver = driver, database = database)
    sourceRepository = repos.sourceRepository
    feedGroupRepository = repos.feedGroupRepository
  }

  @AfterTest
  fun tearDown() {
    driver.close()
  }

  @Test
  fun sourcesShouldOnlyReturnFeedsWithUnreadPostsWhenUnreadOnlyIsEnabled() = runTest {
    insertFeed(id = "feed-unread", name = "Feed with unread")
    insertFeed(id = "feed-read", name = "Feed without unread")
    insertFeed(id = "feed-empty", name = "Feed without posts")

    insertPost(id = "post-unread", sourceId = "feed-unread", postDate = postDate)
    insertPost(id = "post-read", sourceId = "feed-read", postDate = postDate)
    markPostAsRead("post-read")

    val allSources = loadSources(unreadOnly = false)
    val unreadSources = loadSources(unreadOnly = true)

    assertEquals(setOf("feed-unread", "feed-read", "feed-empty"), allSources.map { it.id }.toSet())
    assertEquals(listOf("feed-unread"), unreadSources.map { it.id })
  }

  @Test
  fun sourcesShouldKeepGroupsWithUnreadPostsWhenUnreadOnlyIsEnabled() = runTest {
    insertFeed(id = "feed-unread", name = "Feed with unread")
    insertFeed(id = "feed-read", name = "Feed without unread")

    insertGroup(id = "group-unread", name = "Group with unread", feedIds = listOf("feed-unread"))
    insertGroup(id = "group-read", name = "Group without unread", feedIds = listOf("feed-read"))

    insertPost(id = "post-unread", sourceId = "feed-unread", postDate = postDate)
    insertPost(id = "post-read", sourceId = "feed-read", postDate = postDate)
    markPostAsRead("post-read")

    val unreadSources = loadSources(unreadOnly = true)

    assertEquals(listOf("group-unread", "feed-unread"), unreadSources.map { it.id })

    val group = unreadSources.filterIsInstance<FeedGroup>().single()
    assertEquals(listOf("feed-unread"), group.feedIds)
  }

  @Test
  fun sourcesShouldHideFeedsInActiveGroupsWhenHideGroupedFeedsIsEnabled() = runTest {
    insertFeed(id = "feed-grouped", name = "Grouped Feed")
    insertFeed(id = "feed-ungrouped", name = "Ungrouped Feed")
    insertFeed(id = "feed-in-deleted-group", name = "Feed in deleted group")

    insertGroup(id = "group-active", name = "Active Group", feedIds = listOf("feed-grouped"))
    insertGroup(
      id = "group-deleted",
      name = "Deleted Group",
      feedIds = listOf("feed-in-deleted-group"),
    )
    database.feedGroupQueries.markAsDeleted(
      id = "group-deleted",
      updatedAt = Instant.fromEpochMilliseconds(0),
    )

    val allSources = loadSources(unreadOnly = false, hideGroupedFeeds = false)
    val ungroupedSources = loadSources(unreadOnly = false, hideGroupedFeeds = true)

    assertEquals(
      setOf("group-active", "feed-grouped", "feed-ungrouped", "feed-in-deleted-group"),
      allSources.map { it.id }.toSet(),
    )
    assertEquals(
      setOf("group-active", "feed-ungrouped", "feed-in-deleted-group"),
      ungroupedSources.map { it.id }.toSet(),
    )
  }

  @Test
  fun feedGroupsShouldReturnActiveGroupsWithUnreadCountsAndRespectOrderAndUnreadOnly() = runTest {
    insertFeed(id = "feed-unread", name = "Unread Feed")
    insertFeed(id = "feed-read", name = "Read Feed")

    insertGroup(id = "group-b", name = "Beta", feedIds = listOf("feed-unread"))
    insertGroup(id = "group-a", name = "Alpha", feedIds = listOf("feed-read"))
    insertGroup(id = "group-deleted", name = "Deleted", feedIds = listOf("feed-unread"))
    database.feedGroupQueries.markAsDeleted(
      id = "group-deleted",
      updatedAt = Instant.fromEpochMilliseconds(0),
    )

    insertPost(id = "post-unread", sourceId = "feed-unread", postDate = postDate)
    insertPost(id = "post-read", sourceId = "feed-read", postDate = postDate)
    markPostAsRead("post-read")

    val allGroups =
      sourceRepository
        .feedGroups(
          postsAfter = postsAfter,
          postsUpperBound = postsUpperBound,
          orderBy = FeedsOrderBy.Alphabetical,
          unreadOnly = false,
        )
        .first()
    val unreadGroups =
      sourceRepository
        .feedGroups(
          postsAfter = postsAfter,
          postsUpperBound = postsUpperBound,
          orderBy = FeedsOrderBy.Alphabetical,
          unreadOnly = true,
        )
        .first()

    assertEquals(listOf("group-a", "group-b"), allGroups.map { it.id })
    assertEquals(0L, allGroups[0].numberOfUnreadPosts)
    assertEquals(1L, allGroups[1].numberOfUnreadPosts)
    assertEquals(listOf("group-b"), unreadGroups.map { it.id })
  }

  @Test
  fun feedsShouldReturnOnlyFeedsAndRespectHideGroupedFeedsAndUnreadOnly() = runTest {
    insertFeed(id = "feed-grouped-unread", name = "Grouped Unread")
    insertFeed(id = "feed-ungrouped-unread", name = "Ungrouped Unread")
    insertFeed(id = "feed-ungrouped-read", name = "Ungrouped Read")

    insertGroup(id = "group-1", name = "Group 1", feedIds = listOf("feed-grouped-unread"))

    insertPost(id = "post-1", sourceId = "feed-grouped-unread", postDate = postDate)
    insertPost(id = "post-2", sourceId = "feed-ungrouped-unread", postDate = postDate)
    insertPost(id = "post-3", sourceId = "feed-ungrouped-read", postDate = postDate)
    markPostAsRead("post-3")

    val allFeeds = loadFeeds(unreadOnly = false, hideGroupedFeeds = false)
    val ungroupedFeeds = loadFeeds(unreadOnly = false, hideGroupedFeeds = true)
    val ungroupedUnreadFeeds = loadFeeds(unreadOnly = true, hideGroupedFeeds = true)

    assertEquals(
      setOf("feed-grouped-unread", "feed-ungrouped-unread", "feed-ungrouped-read"),
      allFeeds.map { it.id }.toSet(),
    )
    assertEquals(
      setOf("feed-ungrouped-unread", "feed-ungrouped-read"),
      ungroupedFeeds.map { it.id }.toSet(),
    )
    assertEquals(listOf("feed-ungrouped-unread"), ungroupedUnreadFeeds.map { it.id })
  }

  @Test
  fun feedsInGroupsShouldReturnGroupedFeedsWithUnreadCountsRespectingSortAndUnreadOnly() = runTest {
    insertFeed(id = "feed-z", name = "Zeta")
    insertFeed(id = "feed-a", name = "Alpha")
    insertFeed(id = "feed-shared", name = "Shared")

    insertGroup(
      id = "group-1",
      name = "Group 1",
      feedIds = listOf("feed-z", "feed-a", "feed-shared"),
    )
    insertGroup(id = "group-2", name = "Group 2", feedIds = listOf("feed-shared"))

    insertPost(id = "post-a", sourceId = "feed-a", postDate = postDate)
    insertPost(id = "post-shared", sourceId = "feed-shared", postDate = postDate)
    insertPost(id = "post-z", sourceId = "feed-z", postDate = postDate)
    markPostAsRead("post-z")

    assertEquals(emptyMap(), sourceRepository.feedsInGroups(groupIds = emptySet()).first())

    val allExpanded =
      sourceRepository
        .feedsInGroups(
          groupIds = setOf("group-1", "group-2"),
          postsAfter = postsAfter,
          postsUpperBound = postsUpperBound,
          orderBy = FeedsOrderBy.Alphabetical,
          unreadOnly = false,
        )
        .first()
    val unreadExpanded =
      sourceRepository
        .feedsInGroups(
          groupIds = setOf("group-1", "group-2"),
          postsAfter = postsAfter,
          postsUpperBound = postsUpperBound,
          orderBy = FeedsOrderBy.Alphabetical,
          unreadOnly = true,
        )
        .first()

    assertEquals(listOf("feed-a", "feed-shared", "feed-z"), allExpanded["group-1"]?.map { it.id })
    assertEquals(listOf("feed-shared"), allExpanded["group-2"]?.map { it.id })
    assertEquals(1L, allExpanded["group-1"]?.first { it.id == "feed-a" }?.numberOfUnreadPosts)
    assertEquals(0L, allExpanded["group-1"]?.first { it.id == "feed-z" }?.numberOfUnreadPosts)

    assertEquals(listOf("feed-a", "feed-shared"), unreadExpanded["group-1"]?.map { it.id })
    assertEquals(listOf("feed-shared"), unreadExpanded["group-2"]?.map { it.id })
  }

  @Test
  fun restorePinnedSourcesShouldRestorePinnedOrderForFeedsAndGroups() = runTest {
    val createdAt = Instant.fromEpochMilliseconds(1_000)
    insertFeed(id = "feed-1", name = "Feed 1", createdAt = createdAt)
    insertFeed(id = "feed-2", name = "Feed 2", createdAt = createdAt)
    val groupId = feedGroupRepository.createGroup("Group 1")

    val feed1 = sourceRepository.source(id = "feed-1").first()!!
    val feed2 = sourceRepository.source(id = "feed-2").first()!!
    val group1 = sourceRepository.source(id = groupId).first()!!

    sourceRepository.pinSources(setOf(feed1, feed2, group1))
    sourceRepository.updatedSourcePinnedPosition(listOf(feed2, group1, feed1))

    val initialPinned =
      sourceRepository
        .pinnedSources(postsAfter = Instant.DISTANT_PAST, postsUpperBound = Instant.DISTANT_FUTURE)
        .first()
    assertEquals(listOf("feed-2", groupId, "feed-1"), initialPinned.map { it.id })

    val unpinnedGroup = initialPinned[1]
    sourceRepository.toggleSourcePinStatus(unpinnedGroup)

    val afterUnpin =
      sourceRepository
        .pinnedSources(postsAfter = Instant.DISTANT_PAST, postsUpperBound = Instant.DISTANT_FUTURE)
        .first()
    assertEquals(listOf("feed-2", "feed-1"), afterUnpin.map { it.id })

    sourceRepository.restorePinnedSources(listOf(unpinnedGroup))

    val afterRestore =
      sourceRepository
        .pinnedSources(postsAfter = Instant.DISTANT_PAST, postsUpperBound = Instant.DISTANT_FUTURE)
        .first()
    assertEquals(listOf("feed-2", groupId, "feed-1"), afterRestore.map { it.id })
    assertEquals(unpinnedGroup.pinnedPosition, afterRestore[1].pinnedPosition)
    assertEquals(unpinnedGroup.pinnedAt, afterRestore[1].pinnedAt)
  }

  private suspend fun loadSources(
    unreadOnly: Boolean,
    hideGroupedFeeds: Boolean = false,
  ): List<Source> {
    val pagingSource =
      sourceRepository.sources(
        postsAfter = postsAfter,
        postsUpperBound = postsUpperBound,
        orderBy = FeedsOrderBy.Latest,
        unreadOnly = unreadOnly,
        hideGroupedFeeds = hideGroupedFeeds,
      )
    val result =
      pagingSource.load(
        PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
      )
    return (result as PagingSource.LoadResult.Page).data
  }

  private suspend fun loadFeeds(
    unreadOnly: Boolean,
    hideGroupedFeeds: Boolean = false,
  ): List<Feed> {
    val pagingSource =
      sourceRepository.feeds(
        postsAfter = postsAfter,
        postsUpperBound = postsUpperBound,
        orderBy = FeedsOrderBy.Latest,
        unreadOnly = unreadOnly,
        hideGroupedFeeds = hideGroupedFeeds,
      )
    val result =
      pagingSource.load(
        PagingSource.LoadParams.Refresh(key = null, loadSize = 20, placeholdersEnabled = false)
      )
    return (result as PagingSource.LoadResult.Page).data
  }

  private fun insertFeed(
    id: String,
    name: String,
    createdAt: Instant = Instant.fromEpochMilliseconds(0),
  ) {
    database.feedQueries.upsert(
      id = id,
      name = name,
      icon = "icon",
      description = "description",
      homepageLink = "homepage-$id",
      createdAt = createdAt,
      link = "link-$id",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = false,
      lastUpdatedAt = createdAt,
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )
  }

  private fun insertGroup(id: String, name: String, feedIds: List<String>) {
    database.feedGroupQueries.createGroup(
      id = id,
      name = name,
      createdAt = Instant.fromEpochMilliseconds(0),
      updatedAt = Instant.fromEpochMilliseconds(0),
    )
    feedIds.forEach { feedId ->
      database.feedGroupFeedQueries.addFeedToGroup(feedGroupId = id, feedId = feedId)
    }
  }

  private fun insertPost(id: String, sourceId: String, postDate: Instant) {
    database.postQueries.upsert(
      id = id,
      sourceId = sourceId,
      title = "Title $id",
      description = "Description $id",
      imageUrl = null,
      postDate = postDate,
      createdAt = Instant.fromEpochMilliseconds(0),
      updatedAt = Instant.fromEpochMilliseconds(0),
      syncedAt = Instant.fromEpochMilliseconds(0),
      link = "link-$id",
      commentsLink = null,
      audioUrl = null,
      remoteId = null,
      isDateParsedCorrectly = 1L,
      contentType = 0L,
    )
  }

  private fun markPostAsRead(id: String) {
    database.postQueries.updateReadStatus(
      read = 1L,
      updatedAt = Instant.fromEpochMilliseconds(0),
      id = id,
    )
  }
}
