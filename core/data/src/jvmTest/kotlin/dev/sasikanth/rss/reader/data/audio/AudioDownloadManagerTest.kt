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

package dev.sasikanth.rss.reader.data.audio

import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.sasikanth.rss.reader.core.model.local.AudioDownloadStatus
import dev.sasikanth.rss.reader.core.model.local.AudioDownloadsSummary
import dev.sasikanth.rss.reader.core.network.AudioDownloadHttpClient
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
import dev.sasikanth.rss.reader.data.database.User
import dev.sasikanth.rss.reader.data.database.adapter.PostFlagsAdapter
import dev.sasikanth.rss.reader.data.repository.AudioDownloadRepository
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.writeFully
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class AudioDownloadManagerTest {

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var database: ReaderDatabase
  private lateinit var tempDir: File
  private lateinit var storage: JvmAudioDownloadStorage
  private lateinit var repository: AudioDownloadRepository
  private lateinit var managerScope: CoroutineScope
  private lateinit var httpClient: HttpClient

  private val fixedNow = Instant.fromEpochMilliseconds(1_700_000_000_000L)
  private val fixedClock =
    object : Clock {
      override fun now(): Instant = fixedNow
    }

  private val dateAdapter =
    object : ColumnAdapter<Instant, Long> {
      override fun decode(databaseValue: Long): Instant =
        Instant.fromEpochMilliseconds(databaseValue)

      override fun encode(value: Instant): Long = value.toEpochMilliseconds()
    }

  private val testDispatchers =
    object : DispatchersProvider {
      override val main: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val io: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val default: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val databaseRead: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val databaseWrite: CoroutineDispatcher = UnconfinedTestDispatcher()
    }

  @BeforeTest
  fun setup() {
    tempDir = Files.createTempDirectory("twine-audio-dl-test").toFile()
    storage = JvmAudioDownloadStorage(tempDir)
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
      AudioDownloadRepository(
        audioDownloadQueries = database.audioDownloadQueries,
        audioDownloadStorage = storage,
        dispatchersProvider = testDispatchers,
      )
    managerScope = CoroutineScope(SupervisorJob() + UnconfinedTestDispatcher())
  }

  @AfterTest
  fun tearDown() {
    if (::httpClient.isInitialized) {
      httpClient.close()
    }
    managerScope.cancel()
    driver.close()
    tempDir.deleteRecursively()
  }

  private fun createManager(
    followRedirects: Boolean = true,
    scope: CoroutineScope = managerScope,
    dispatchers: DispatchersProvider = testDispatchers,
    downloadRepository: AudioDownloadRepository = repository,
    handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
  ): AudioDownloadManager {
    httpClient =
      HttpClient(MockEngine) {
        this.followRedirects = followRedirects
        engine {
          dispatcher = dispatchers.io
          addHandler { request -> handler(request) }
        }
      }
    return AudioDownloadManager(
      audioDownloadHttpClient = AudioDownloadHttpClient(httpClient),
      audioDownloadRepository = downloadRepository,
      audioDownloadStorage = storage,
      dispatchersProvider = dispatchers,
      clock = fixedClock,
      scope = scope,
    )
  }

  private fun insertFeedAndPost(postId: String = "post-1", sourceId: String = "feed-1") {
    driver.execute(
      identifier = null,
      sql =
        """
        INSERT OR IGNORE INTO feed(
          id, name, icon, description, link, homepageLink, createdAt, isDeleted
        ) VALUES (?, 'Podcast', '', '', 'https://example.com/feed', 'https://example.com', ?, 0)
        """
          .trimIndent(),
      parameters = 2,
    ) {
      bindString(0, sourceId)
      bindLong(1, fixedNow.toEpochMilliseconds())
    }
    driver.execute(
      identifier = null,
      sql =
        """
        INSERT INTO post(
          id, sourceId, title, description, imageUrl, postDate, createdAt, updatedAt, syncedAt, link, commentsLink, flags, audioUrl
        ) VALUES (?, ?, 'Episode', 'Desc', NULL, ?, ?, ?, ?, 'https://example.com/ep', NULL, 0, 'https://example.com/ep.mp3')
        """
          .trimIndent(),
      parameters = 6,
    ) {
      bindString(0, postId)
      bindString(1, sourceId)
      bindLong(2, fixedNow.toEpochMilliseconds())
      bindLong(3, fixedNow.toEpochMilliseconds())
      bindLong(4, fixedNow.toEpochMilliseconds())
      bindLong(5, fixedNow.toEpochMilliseconds())
    }
  }

  @Test
  fun happyPathDownloadsSavesFileAndUpdatesSummary() = runTest {
    val payload = ByteArray(1024) { (it % 127).toByte() }
    val manager = createManager { _ ->
      respond(
        content = ByteReadChannel(payload),
        status = HttpStatusCode.OK,
        headers =
          headersOf(
            HttpHeaders.ContentType to listOf("audio/mpeg"),
            HttpHeaders.ContentLength to listOf(payload.size.toString()),
          ),
      )
    }

    manager.download(
      postId = "post-mp3",
      audioUrl = "https://example.com/episode.mp3",
      createdAt = fixedNow,
    )
    manager.awaitActiveDownload("post-mp3")

    val download = repository.getByPostId("post-mp3")
    assertNotNull(download)
    assertEquals(AudioDownloadStatus.COMPLETED, download.status)
    assertEquals(payload.size.toLong(), download.totalBytes)
    assertTrue(download.localFileName!!.endsWith(".mp3"))
    assertEquals(
      AudioDownloadsSummary(completedCount = 1, totalBytes = payload.size.toLong()),
      repository.observeSummary().first(),
    )

    val localPath = repository.completedLocalFilePath("post-mp3", "https://example.com/episode.mp3")
    assertNotNull(localPath)
    assertEquals(payload.toList(), File(localPath).readBytes().toList())
  }

  @Test
  fun resolvesExtensionForM4aUrlRedirectAndContentTypeFallback() {
    assertEquals(
      "m4a",
      AudioDownloadManager.resolveAudioFileExtension(
        url = "https://cdn.example.com/ep.m4a?token=abc",
        contentType = ContentType.parse("application/octet-stream"),
      ),
    )
    assertEquals(
      "m4a",
      AudioDownloadManager.resolveAudioFileExtension(
        url = "https://cdn.example.com/stream?id=42",
        contentType = ContentType.parse("audio/x-m4a"),
      ),
    )
    assertEquals(
      "ogg",
      AudioDownloadManager.resolveAudioFileExtension(
        url = "https://cdn.example.com/stream",
        contentType = ContentType.parse("audio/ogg"),
      ),
    )
    assertEquals(
      "mp3",
      AudioDownloadManager.resolveAudioFileExtension(
        url = "https://cdn.example.com/stream",
        contentType = null,
      ),
    )
  }

  @Test
  fun followsRedirectAndUsesFinalUrlExtension() = runTest {
    val payload = ByteArray(128) { 7 }
    val manager =
      createManager(followRedirects = true) { request ->
        if (request.url.toString() == "https://example.com/redirect") {
          respond(
            content = ByteReadChannel.Empty,
            status = HttpStatusCode.Found,
            headers = headersOf(HttpHeaders.Location, "https://cdn.example.com/audio/ep1.m4a"),
          )
        } else {
          respond(
            content = ByteReadChannel(payload),
            status = HttpStatusCode.OK,
            headers =
              headersOf(
                HttpHeaders.ContentType to listOf("application/octet-stream"),
                HttpHeaders.ContentLength to listOf(payload.size.toString()),
              ),
          )
        }
      }

    manager.download(
      postId = "post-redirect",
      audioUrl = "https://example.com/redirect",
      createdAt = fixedNow,
    )
    manager.awaitActiveDownload("post-redirect")

    val download = repository.getByPostId("post-redirect")
    assertNotNull(download)
    assertEquals(AudioDownloadStatus.COMPLETED, download.status)
    assertTrue(download.localFileName!!.endsWith(".m4a"))
  }

  @Test
  fun httpErrorAndHtmlResponseMarkFailedAndDeletePartFile() = runTest {
    val manager = createManager { request ->
      when (request.url.encodedPath) {
        "/missing.mp3" -> respond(content = "not found", status = HttpStatusCode.NotFound)
        "/html.mp3" ->
          respond(
            content = "<html><body>login</body></html>",
            status = HttpStatusCode.OK,
            headers = headersOf(HttpHeaders.ContentType, ContentType.Text.Html.toString()),
          )
        else -> respond(content = "error", status = HttpStatusCode.InternalServerError)
      }
    }

    manager.download("post-404", "https://example.com/missing.mp3", fixedNow)
    manager.awaitActiveDownload("post-404")
    assertEquals(AudioDownloadStatus.FAILED, repository.getByPostId("post-404")?.status)
    assertFalse(storage.exists(manager.tempFileNameFor("post-404")))

    manager.download("post-html", "https://example.com/html.mp3", fixedNow)
    manager.awaitActiveDownload("post-html")
    assertEquals(AudioDownloadStatus.FAILED, repository.getByPostId("post-html")?.status)
    assertFalse(storage.exists(manager.tempFileNameFor("post-html")))
  }

  @Test
  fun truncatedStreamMarksFailedAndDeletesPartFile() = runTest {
    val partial = ByteArray(100) { 1 }
    val manager = createManager { _ ->
      respond(
        content = ByteReadChannel(partial),
        status = HttpStatusCode.OK,
        headers =
          headersOf(
            HttpHeaders.ContentType to listOf("audio/mpeg"),
            HttpHeaders.ContentLength to listOf("500"),
          ),
      )
    }

    manager.download("post-trunc", "https://example.com/trunc.mp3", fixedNow)
    manager.awaitActiveDownload("post-trunc")

    val download = repository.getByPostId("post-trunc")
    assertNotNull(download)
    assertEquals(AudioDownloadStatus.FAILED, download.status)
    assertNull(download.localFileName)
    assertTrue(storage.listFileNames().isEmpty())
  }

  @Test
  fun cancelDownloadCleansPartFileAndDbRow() = runTest {
    val channel = ByteChannel(autoFlush = true)
    val started = CompletableDeferred<Unit>()
    val dispatcher = StandardTestDispatcher(testScheduler)
    val scopedManagerScope = CoroutineScope(SupervisorJob() + dispatcher)
    val dispatchers =
      object : DispatchersProvider {
        override val main: CoroutineDispatcher = dispatcher
        override val io: CoroutineDispatcher = dispatcher
        override val default: CoroutineDispatcher = dispatcher
        override val databaseRead: CoroutineDispatcher = dispatcher
        override val databaseWrite: CoroutineDispatcher = dispatcher
      }
    val scopedRepository =
      AudioDownloadRepository(
        audioDownloadQueries = database.audioDownloadQueries,
        audioDownloadStorage = storage,
        dispatchersProvider = dispatchers,
      )
    val manager =
      createManager(
        scope = scopedManagerScope,
        dispatchers = dispatchers,
        downloadRepository = scopedRepository,
      ) { _ ->
        started.complete(Unit)
        respond(
          content = channel,
          status = HttpStatusCode.OK,
          headers =
            headersOf(
              HttpHeaders.ContentType to listOf("audio/mpeg"),
              HttpHeaders.ContentLength to listOf("1000"),
            ),
        )
      }

    try {
      manager.download("post-cancel", "https://example.com/slow.mp3", fixedNow)
      testScheduler.runCurrent()
      assertTrue(started.isCompleted)

      channel.writeFully(ByteArray(128) { 2 })
      testScheduler.runCurrent()
      assertTrue(storage.exists(manager.tempFileNameFor("post-cancel")))
      assertEquals(128L, scopedRepository.getByPostId("post-cancel")?.downloadedBytes)

      manager.cancelDownload("post-cancel")
      testScheduler.advanceUntilIdle()

      assertNull(scopedRepository.getByPostId("post-cancel"))
      assertFalse(storage.exists(manager.tempFileNameFor("post-cancel")))
    } finally {
      channel.close()
      scopedManagerScope.cancel()
    }
  }

  @Test
  fun removeDownloadInvokesHookAndDeletesFileAndRow() = runTest {
    val payload = ByteArray(256) { 5 }
    val hookedIds = mutableListOf<Set<String>>()
    val manager = createManager { _ ->
      respond(
        content = ByteReadChannel(payload),
        status = HttpStatusCode.OK,
        headers =
          headersOf(
            HttpHeaders.ContentType to listOf("audio/mpeg"),
            HttpHeaders.ContentLength to listOf(payload.size.toString()),
          ),
      )
    }
    manager.setBeforeDeleteHook { hookedIds += it }

    manager.download("post-del", "https://example.com/del.mp3", fixedNow)
    manager.awaitActiveDownload("post-del")
    val fileName = assertNotNull(repository.getByPostId("post-del")?.localFileName)
    assertTrue(storage.exists(fileName))

    manager.removeDownload("post-del")

    assertEquals(listOf(setOf("post-del")), hookedIds)
    assertNull(repository.getByPostId("post-del"))
    assertFalse(storage.exists(fileName))
  }

  @Test
  fun clearAllDownloadsInvokesHookAndWipesStorageAndDb() = runTest {
    val payload = ByteArray(64) { 9 }
    val hookedIds = mutableListOf<Set<String>>()
    val manager = createManager { _ ->
      respond(
        content = ByteReadChannel(payload),
        status = HttpStatusCode.OK,
        headers =
          headersOf(
            HttpHeaders.ContentType to listOf("audio/mpeg"),
            HttpHeaders.ContentLength to listOf(payload.size.toString()),
          ),
      )
    }
    manager.setBeforeDeleteHook { hookedIds += it }

    manager.download("post-a", "https://example.com/a.mp3", fixedNow)
    manager.download("post-b", "https://example.com/b.mp3", fixedNow)
    manager.awaitActiveDownload("post-a")
    manager.awaitActiveDownload("post-b")

    manager.clearAllDownloads()

    assertEquals(1, hookedIds.size)
    assertEquals(setOf("post-a", "post-b"), hookedIds.single())
    assertTrue(repository.getAllDownloads().isEmpty())
    assertTrue(storage.listFileNames().isEmpty())
  }

  @Test
  fun reconcileOnStartupAndPruneOrphanFilesCleanStaleState() = runTest {
    val manager = createManager { _ -> respond("ok", HttpStatusCode.OK) }

    repository.upsert(
      postId = "queued",
      audioUrl = "https://example.com/q.mp3",
      status = AudioDownloadStatus.QUEUED,
      createdAt = fixedNow,
    )
    repository.upsert(
      postId = "downloading",
      audioUrl = "https://example.com/d.mp3",
      status = AudioDownloadStatus.DOWNLOADING,
      createdAt = fixedNow,
    )
    repository.upsert(
      postId = "missing-file",
      audioUrl = "https://example.com/m.mp3",
      status = AudioDownloadStatus.COMPLETED,
      localFileName = "does-not-exist.mp3",
      totalBytes = 100L,
      downloadedBytes = 100L,
      createdAt = fixedNow,
      downloadedAt = fixedNow,
    )

    File(tempDir, "orphan.mp3").writeBytes(ByteArray(16))

    manager.reconcileOnStartup()

    assertEquals(AudioDownloadStatus.FAILED, repository.getByPostId("queued")?.status)
    assertEquals(AudioDownloadStatus.FAILED, repository.getByPostId("downloading")?.status)
    assertNull(repository.getByPostId("missing-file"))
    assertFalse(storage.exists("orphan.mp3"))
  }

  @Test
  fun deletingPostTriggersAudioDownloadDeletion() = runTest {
    insertFeedAndPost(postId = "post-trigger", sourceId = "feed-trigger")
    repository.upsert(
      postId = "post-trigger",
      audioUrl = "https://example.com/ep.mp3",
      status = AudioDownloadStatus.COMPLETED,
      localFileName = "ep.mp3",
      totalBytes = 100L,
      downloadedBytes = 100L,
      createdAt = fixedNow,
      downloadedAt = fixedNow,
    )
    assertNotNull(repository.getByPostId("post-trigger"))

    driver.execute(identifier = null, sql = "DELETE FROM post WHERE id = ?", parameters = 1) {
      bindString(0, "post-trigger")
    }

    assertNull(repository.getByPostId("post-trigger"))
  }

  @Test
  fun deleteReadPostsSkipsDownloadedPostsUntilDownloadIsRemoved() = runTest {
    insertFeedAndPost(postId = "post-protected", sourceId = "feed-protected")
    driver.execute(
      identifier = null,
      sql = "UPDATE post SET flags = 2, postDate = ? WHERE id = ?",
      parameters = 2,
    ) {
      bindLong(0, fixedNow.toEpochMilliseconds() - 10_000L)
      bindString(1, "post-protected")
    }
    repository.upsert(
      postId = "post-protected",
      audioUrl = "https://example.com/ep.mp3",
      status = AudioDownloadStatus.COMPLETED,
      localFileName = "protected.mp3",
      totalBytes = 100L,
      downloadedBytes = 100L,
      createdAt = fixedNow,
      downloadedAt = fixedNow,
    )

    val deletedWithDownload =
      database.postQueries.deleteReadPosts(before = fixedNow).executeAsList()
    assertTrue(deletedWithDownload.isEmpty())
    assertNotNull(repository.getByPostId("post-protected"))

    repository.deleteByPostId("post-protected")

    val deletedAfterRemoval =
      database.postQueries.deleteReadPosts(before = fixedNow).executeAsList()
    assertEquals(listOf("feed-protected"), deletedAfterRemoval)
  }
}
