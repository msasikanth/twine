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

import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.core.model.local.HighlightContentSource
import dev.sasikanth.rss.reader.core.model.local.PostFlag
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
import dev.sasikanth.rss.reader.data.sync.FileCloudSyncService
import dev.sasikanth.rss.reader.data.sync.HighlightSyncEntity
import dev.sasikanth.rss.reader.data.sync.PostNoteSyncEntity
import dev.sasikanth.rss.reader.data.sync.PostSyncEntity
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class AnnotationsRepositoryTest {

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var database: ReaderDatabase
  private lateinit var repository: AnnotationsRepository

  private val dateAdapter =
    object : ColumnAdapter<Instant, Long> {
      override fun decode(databaseValue: Long): Instant =
        Instant.fromEpochMilliseconds(databaseValue)

      override fun encode(value: Instant): Long = value.toEpochMilliseconds()
    }

  private val dispatchersProvider =
    object : DispatchersProvider {
      override val io: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val main: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val default: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val databaseRead: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val databaseWrite: CoroutineDispatcher = UnconfinedTestDispatcher()
    }

  private val baseTime = Instant.fromEpochMilliseconds(1_700_000_000_000L)

  @BeforeTest
  fun setup() {
    driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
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
    repository =
      AnnotationsRepository(
        transactionRunner = TransactionRunner(database),
        postAnnotationQueries = database.postAnnotationQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        dispatchersProvider = dispatchersProvider,
      )
    insertSeedFeedAndPosts()
  }

  @AfterTest
  fun tearDown() {
    driver.close()
  }

  private fun insertSeedFeedAndPosts() {
    database.feedQueries.upsert(
      id = "feed-1",
      name = "Ink & Switch",
      icon = "",
      description = "",
      homepageLink = "https://example.com",
      createdAt = baseTime,
      link = "https://example.com/rss",
      alwaysFetchSourceArticle = false,
      showFeedFavIcon = true,
      lastUpdatedAt = baseTime,
      enableNotifications = true,
      coverArtUrl = null,
      lastFetchAttemptAt = null,
      lastSuccessfulFetchAt = null,
    )
    listOf("post-1", "post-2", "post-3").forEach { postId ->
      database.postQueries.upsertFeedPost(
        id = postId,
        sourceId = "feed-1",
        title = "Title $postId",
        description = "Summary $postId",
        imageUrl = null,
        audioUrl = null,
        audioDuration = 0L,
        postDate = baseTime,
        createdAt = baseTime,
        updatedAt = baseTime,
        syncedAt = baseTime,
        link = "https://example.com/$postId",
        commentsLink = null,
        flags = setOf(PostFlag.Read),
        remoteId = null,
        contentType = 0L,
        isDateParsedCorrectly = 1L,
      )
    }
  }

  @Test
  fun saveHighlightOverlapMergesNotesAndSoftDeletesSubsumed() = runTest {
    val first =
      repository.saveHighlight(
        postId = "post-1",
        exactText = "local-first software",
        markdownQuote = "local-first software",
        prefix = "In ",
        suffix = ", the",
        positionRatio = 0.1f,
        color = HighlightColor.Amber,
        note = "First thought",
        contentSource = HighlightContentSource.FeedContent,
      )
    val second =
      repository.saveHighlight(
        postId = "post-1",
        exactText = "never prevent you",
        markdownQuote = "never prevent you",
        prefix = "should ",
        suffix = " from",
        positionRatio = 0.2f,
        color = HighlightColor.Green,
        note = "Second thought",
        contentSource = HighlightContentSource.FullArticle,
      )

    val merged =
      repository.saveHighlight(
        postId = "post-1",
        exactText = "local-first software, the availability should never prevent you",
        markdownQuote = "local-first software, the availability should never prevent you",
        prefix = "In ",
        suffix = " from",
        positionRatio = 0.1f,
        color = HighlightColor.Blue,
        note = "Third note",
        contentSource = HighlightContentSource.FeedContent,
        overlappingIdsToMerge = listOf(first.id, second.id),
      )

    val active = repository.highlightsForPost("post-1").first()
    assertEquals(1, active.size)
    assertEquals(first.id, merged.id)
    assertEquals(HighlightColor.Blue, active.single().color)
    assertEquals(HighlightContentSource.FullArticle, active.single().contentSource)
    assertEquals("First thought\n\nSecond thought\n\nThird note", active.single().note)

    val allIncludingTombstones = repository.allHighlightsBlocking()
    assertEquals(2, allIncludingTombstones.size)
    assertTrue(allIncludingTombstones.first { it.id == second.id }.isDeleted)
  }

  @Test
  fun postNoteCrudAndBlankDelete() = runTest {
    repository.savePostNote("post-1", "Key takeaway about CRDTs")
    assertEquals("Key takeaway about CRDTs", repository.noteForPost("post-1").first()?.note)

    repository.savePostNote("post-1", "   ")
    assertNull(repository.noteForPost("post-1").first())
    assertTrue(repository.allNotesBlocking().single().isDeleted)
  }

  @Test
  fun retentionGuardsProtectAnnotatedNonBookmarkedPosts() = runTest {
    repository.saveHighlight(
      postId = "post-1",
      exactText = "keep me",
      markdownQuote = "keep me",
      prefix = "",
      suffix = "",
      positionRatio = 0.1f,
      color = HighlightColor.Amber,
    )
    repository.savePostNote("post-2", "keep me too")

    val cutoff = Instant.fromEpochMilliseconds(baseTime.toEpochMilliseconds() + 10_000L)
    database.postQueries.deleteReadPosts(before = cutoff).executeAsList()

    val remaining = database.postQueries.totalPostsCount().executeAsOne()
    assertEquals(2L, remaining)
    assertNotNull(database.postQueries.post("post-1", "feed-1").executeAsOneOrNull())
    assertNotNull(database.postQueries.post("post-2", "feed-1").executeAsOneOrNull())
    assertNull(database.postQueries.post("post-3", "feed-1").executeAsOneOrNull())

    database.postQueries.deletePostsForFeed("feed-1")
    assertEquals(2L, database.postQueries.totalPostsCount().executeAsOne())
  }

  @Test
  fun ftsSearchMatchesHighlightNoteAndArticleNote() = runTest {
    repository.saveHighlight(
      postId = "post-1",
      exactText = "Some passage text",
      markdownQuote = "Some passage text",
      prefix = "",
      suffix = "",
      positionRatio = 0.2f,
      color = HighlightColor.Rose,
      note = "xylophone architecture",
    )
    repository.savePostNote("post-2", "quasar synthesis")

    val highlightNoteResults =
      database.postSearchFTSQueries
        .search(
          searchQuery = "xylophone",
          isSourceIdsEmpty = true,
          sourceIds = emptyList(),
          onlyBookmarked = 0L,
          readStatus = 0L,
          sessionPostIds = emptyList(),
          contentType = -1L,
          dateAfter = null,
          dateBefore = null,
          authorNormalized = "",
          sortOrder = "relevance",
          limit = 10L,
          offset = 0L,
        )
        .executeAsList()
    assertEquals(listOf("post-1"), highlightNoteResults.map { it.id })

    val postNoteResults =
      database.postSearchFTSQueries
        .search(
          searchQuery = "quasar",
          isSourceIdsEmpty = true,
          sourceIds = emptyList(),
          onlyBookmarked = 0L,
          readStatus = 0L,
          sessionPostIds = emptyList(),
          contentType = -1L,
          dateAfter = null,
          dateBefore = null,
          authorNormalized = "",
          sortOrder = "relevance",
          limit = 10L,
          offset = 0L,
        )
        .executeAsList()
    assertEquals(listOf("post-2"), postNoteResults.map { it.id })
  }

  @Test
  fun syncUpsertUsesLastWriteWinsAndFilterPostsPreservesAnnotated() = runTest {
    val older = baseTime.toEpochMilliseconds()
    val newer = older + 60_000L

    repository.upsertSyncAnnotations(
      highlights =
        listOf(
          HighlightSyncEntity(
            id = "h-sync-1",
            postId = "post-1",
            exactText = "Initial",
            markdownQuote = "Initial",
            color = HighlightColor.Amber,
            createdAt = older,
            updatedAt = older,
            isDeleted = false,
          )
        ),
      notes =
        listOf(
          PostNoteSyncEntity(
            postId = "post-1",
            note = "Old note",
            createdAt = older,
            updatedAt = older,
            isDeleted = false,
          )
        ),
    )

    repository.upsertSyncAnnotations(
      highlights =
        listOf(
          HighlightSyncEntity(
            id = "h-sync-1",
            postId = "post-1",
            exactText = "Updated",
            markdownQuote = "Updated",
            color = HighlightColor.Green,
            createdAt = older,
            updatedAt = newer,
            isDeleted = true,
          )
        ),
      notes =
        listOf(
          PostNoteSyncEntity(
            postId = "post-1",
            note = "Stale note",
            createdAt = older,
            updatedAt = older - 1_000L,
            isDeleted = false,
          )
        ),
    )

    val syncedHighlight = repository.allHighlightsBlocking().single { it.id == "h-sync-1" }
    assertTrue(syncedHighlight.isDeleted)
    assertEquals(HighlightColor.Green, syncedHighlight.color)
    assertEquals("Old note", repository.noteForPost("post-1").first()?.note)

    val filtered =
      FileCloudSyncService.filterPosts(
        remotePosts =
          listOf(
            PostSyncEntity(
              id = "post-annotated",
              sourceId = "feed-1",
              title = "Read & annotated",
              description = "",
              imageUrl = null,
              postDate = older,
              createdAt = older,
              updatedAt = older,
              syncedAt = older,
              link = "https://example.com/a",
              commentsLink = null,
              flags = setOf(PostFlag.Read),
            ),
            PostSyncEntity(
              id = "post-plain-old",
              sourceId = "feed-1",
              title = "Read & old",
              description = "",
              imageUrl = null,
              postDate = older,
              createdAt = older,
              updatedAt = older,
              syncedAt = older,
              link = "https://example.com/b",
              commentsLink = null,
              flags = setOf(PostFlag.Read),
            ),
          ),
        cleanUpAtByFeed = mapOf("feed-1" to Instant.fromEpochMilliseconds(newer)),
        annotatedPostIds = setOf("post-annotated"),
      )
    assertEquals(listOf("post-annotated"), filtered.map { it.id })
  }

  @Test
  fun restoreHighlightRestoresDeletedHighlightAndFts() = runTest {
    val saved =
      repository.saveHighlight(
        postId = "post-1",
        exactText = "ephemeral highlight",
        markdownQuote = "ephemeral highlight",
        prefix = "",
        suffix = "",
        positionRatio = 0.25f,
        color = HighlightColor.Blue,
        note = "nebula indexing",
      )

    repository.deleteHighlight(id = saved.id, postId = saved.postId)
    assertTrue(repository.highlightsForPost("post-1").first().isEmpty())
    assertTrue(searchPostIds("nebula").isEmpty())

    repository.restoreHighlight(saved)
    val restored = repository.highlightsForPost("post-1").first().single()
    assertEquals(saved.id, restored.id)
    assertEquals(HighlightColor.Blue, restored.color)
    assertEquals("nebula indexing", restored.note)
    assertEquals(listOf("post-1"), searchPostIds("nebula"))
  }

  @Test
  fun deleteAndRestorePostAnnotationsSyncsFts() = runTest {
    val h1 =
      repository.saveHighlight(
        postId = "post-1",
        exactText = "first passage",
        markdownQuote = "first passage",
        prefix = "",
        suffix = "",
        positionRatio = 0.1f,
        color = HighlightColor.Amber,
        note = "obsidian token",
      )
    val h2 =
      repository.saveHighlight(
        postId = "post-1",
        exactText = "second passage",
        markdownQuote = "second passage",
        prefix = "",
        suffix = "",
        positionRatio = 0.5f,
        color = HighlightColor.Green,
      )
    repository.savePostNote("post-1", "article prism summary")
    val savedNote = repository.noteForPost("post-1").first()
    assertNotNull(savedNote)

    repository.deletePostAnnotations("post-1")
    assertTrue(repository.highlightsForPost("post-1").first().isEmpty())
    assertNull(repository.noteForPost("post-1").first())
    assertTrue(searchPostIds("obsidian").isEmpty())
    assertTrue(searchPostIds("prism").isEmpty())

    repository.restorePostAnnotations(highlights = listOf(h1, h2), note = savedNote)
    assertEquals(2, repository.highlightsForPost("post-1").first().size)
    assertEquals("article prism summary", repository.noteForPost("post-1").first()?.note)
    assertEquals(listOf("post-1"), searchPostIds("obsidian"))
    assertEquals(listOf("post-1"), searchPostIds("prism"))
  }

  private fun searchPostIds(query: String): List<String> =
    database.postSearchFTSQueries
      .search(
        searchQuery = query,
        isSourceIdsEmpty = true,
        sourceIds = emptyList(),
        onlyBookmarked = 0L,
        readStatus = 0L,
        sessionPostIds = emptyList(),
        contentType = -1L,
        dateAfter = null,
        dateBefore = null,
        authorNormalized = "",
        sortOrder = "relevance",
        limit = 10L,
        offset = 0L,
      )
      .executeAsList()
      .map { it.id }
}
