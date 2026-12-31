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

package dev.sasikanth.rss.reader.reader.page

import androidx.lifecycle.ViewModelStore
import app.cash.sqldelight.ColumnAdapter
import app.cash.sqldelight.EnumColumnAdapter
import app.cash.sqldelight.db.SqlDriver
import com.mikepenz.markdown.model.State
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.ReadabilityResult
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.network.FullArticleFetcher
import dev.sasikanth.rss.reader.core.network.fetcher.PodcastArtworkEnricher
import dev.sasikanth.rss.reader.core.network.fetcher.PodcastChaptersFetcher
import dev.sasikanth.rss.reader.core.network.miniflux.MinifluxSource
import dev.sasikanth.rss.reader.data.database.BlockedWord
import dev.sasikanth.rss.reader.data.database.DriverFactory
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
import dev.sasikanth.rss.reader.data.repository.AnnotationsRepository
import dev.sasikanth.rss.reader.data.repository.BlockedWordsEvaluator
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.PostContentRepository
import dev.sasikanth.rss.reader.data.sync.PodcastChaptersCoordinator
import dev.sasikanth.rss.reader.data.sync.PodcastCoverArtCoordinator
import dev.sasikanth.rss.reader.data.sync.SearchIndexBackfillCoordinator
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.media.AudioPlayer
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.media.SleepTimerOption
import dev.sasikanth.rss.reader.reader.redability.ReadabilityRunner
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.core.toByteArray
import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderPageViewModelTest {

  private lateinit var tempHome: File
  private var previousHome: String? = null
  private lateinit var driver: SqlDriver
  private lateinit var database: ReaderDatabase
  private lateinit var postContentRepository: PostContentRepository
  private lateinit var annotationsRepository: AnnotationsRepository
  private lateinit var feedRepository: FeedRepository
  private lateinit var viewModelStore: ViewModelStore

  private val dispatchersProvider =
    object : DispatchersProvider {
      override val main: CoroutineDispatcher = Dispatchers.Default
      override val io: CoroutineDispatcher = Dispatchers.IO
      override val default: CoroutineDispatcher = Dispatchers.Default
      override val databaseRead: CoroutineDispatcher = Dispatchers.IO
      override val databaseWrite: CoroutineDispatcher = Dispatchers.IO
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

  private val fakeAudioPlayer =
    object : AudioPlayer {
      override val playbackState: StateFlow<PlaybackState> = MutableStateFlow(PlaybackState.Idle)

      override fun play(
        url: String,
        title: String,
        artist: String,
        coverUrl: String?,
        postId: String?,
        initialPosition: Long,
      ) = Unit

      override fun pause() = Unit

      override fun stop() = Unit

      override fun resume() = Unit

      override fun seekTo(position: Long) = Unit

      override fun setPlaybackSpeed(speed: Float) = Unit

      override fun setSleepTimer(option: SleepTimerOption) = Unit
    }

  @BeforeTest
  fun setup() {
    tempHome = Files.createTempDirectory("reader-page-vm-test").toFile()
    previousHome = System.getProperty("user.home")
    System.setProperty("user.home", tempHome.absolutePath)
    Dispatchers.setMain(Dispatchers.Default)
    viewModelStore = ViewModelStore()
    driver = DriverFactory(emptyArray()).createDriver()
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

    val transactionRunner = TransactionRunner(database)
    val readingTimeCalculator = ReadingTimeCalculator(dispatchersProvider)
    val blockedWordsEvaluator =
      BlockedWordsEvaluator(
        blockedWordsQueries = database.blockedWordsQueries,
        postQueries = database.postQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        feedGroupFeedQueries = database.feedGroupFeedQueries,
      )
    val searchIndexBackfill =
      SearchIndexBackfillCoordinator(
        postContentQueries = database.postContentQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        blockedWordsEvaluator = blockedWordsEvaluator,
        widgetUpdater = noopWidgetUpdater,
        transactionRunner = transactionRunner,
        sqlDriver = driver,
        readingTimeCalculator = readingTimeCalculator,
        dispatchersProvider = dispatchersProvider,
      )

    postContentRepository =
      PostContentRepository(
        postContentQueries = database.postContentQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        blockedWordsEvaluator = blockedWordsEvaluator,
        widgetUpdater = noopWidgetUpdater,
        transactionRunner = transactionRunner,
        searchIndexBackfillCoordinator = searchIndexBackfill,
        dispatcherProvider = dispatchersProvider,
        readingTimeCalculator = readingTimeCalculator,
      )
    annotationsRepository =
      AnnotationsRepository(
        transactionRunner = transactionRunner,
        postAnnotationQueries = database.postAnnotationQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        dispatchersProvider = dispatchersProvider,
      )
    feedRepository =
      FeedRepository(
        feedQueries = database.feedQueries,
        feedSearchFTSQueries = database.feedSearchFTSQueries,
        postQueries = database.postQueries,
        postContentQueries = database.postContentQueries,
        postSearchFTSQueries = database.postSearchFTSQueries,
        transactionRunner = transactionRunner,
        readingTimeCalculator = readingTimeCalculator,
        blockedWordsEvaluator = blockedWordsEvaluator,
        widgetUpdater = noopWidgetUpdater,
        dispatchersProvider = dispatchersProvider,
      )
  }

  @AfterTest
  fun tearDown() {
    viewModelStore.clear()
    driver.close()
    Dispatchers.resetMain()
    if (previousHome != null) {
      System.setProperty("user.home", previousHome)
    } else {
      System.clearProperty("user.home")
    }
    tempHome.deleteRecursively()
  }

  @Test
  fun cachedEmptySpaFullArticleFallsBackToFeedContentAndInvalidatesCache(): Unit = runBlocking {
    val now = Instant.fromEpochMilliseconds(1_700_000_000_000L)
    val post = samplePost(id = "post-cached-spa", createdAt = now, alwaysFetchFullArticle = true)
    postContentRepository.upsert(
      postId = post.id,
      feedContent = "Google Bug Hunters vulnerability writeup summary.",
      articleContent =
        "<html><body class=\"mat-app-background\"><app-root></app-root></body></html>",
      createdAt = now,
    )

    val readabilityRunner =
      object : ReadabilityRunner {
        override suspend fun parseHtml(
          link: String?,
          content: String,
          image: String?,
        ): ReadabilityResult {
          return if (content.contains("<app-root>")) {
            ReadabilityResult(content = "")
          } else {
            ReadabilityResult(content = content)
          }
        }
      }

    val viewModel =
      createViewModel(
        post = post,
        httpBody = "<html><body><app-root></app-root></body></html>",
        readabilityRunner = readabilityRunner,
      )
    val contentCollector = launch { viewModel.contentState.collect {} }
    val progressCollector = launch { viewModel.parsingProgress.collect {} }

    try {
      awaitUntil("fallback markdown rendered") {
        val state = viewModel.contentState.value as? State.Success
        state?.content == "Google Bug Hunters vulnerability writeup summary." &&
          !viewModel.showFullArticle.value &&
          viewModel.parsingProgress.value == ReaderProcessingProgress.Idle
      }

      awaitUntil("cached SPA article invalidated") {
        val stored = postContentRepository.postContent(post.id).first()
        stored != null && stored.articleContent == null && stored.articleContentUnavailable
      }

      val stored = assertNotNull(postContentRepository.postContent(post.id).first())
      assertNull(stored.articleContent)
      assertTrue(stored.articleContentUnavailable)
      assertEquals("Google Bug Hunters vulnerability writeup summary.", stored.feedContent)
      assertFalse(viewModel.showFullArticle.value)
      assertIs<State.Success>(viewModel.contentState.value)
    } finally {
      contentCollector.cancel()
      progressCollector.cancel()
    }
  }

  @Test
  fun togglingFullArticleWithBlankReadabilityResultRestoresFeedContent(): Unit = runBlocking {
    val now = Instant.fromEpochMilliseconds(1_700_000_000_000L)
    val post = samplePost(id = "post-chrome-only", createdAt = now, alwaysFetchFullArticle = false)
    postContentRepository.upsert(
      postId = post.id,
      feedContent = "RSS feed description body.",
      articleContent = null,
      createdAt = now,
    )

    val readabilityRunner =
      object : ReadabilityRunner {
        override suspend fun parseHtml(
          link: String?,
          content: String,
          image: String?,
        ): ReadabilityResult {
          return if (content.contains("Navigation chrome only")) {
            ReadabilityResult(content = "")
          } else {
            ReadabilityResult(content = content)
          }
        }
      }

    val viewModel =
      createViewModel(
        post = post,
        httpBody = "<html><body><nav>Navigation chrome only</nav></body></html>",
        readabilityRunner = readabilityRunner,
      )
    val contentCollector = launch { viewModel.contentState.collect {} }
    val progressCollector = launch { viewModel.parsingProgress.collect {} }

    try {
      awaitUntil("initial feed content rendered") {
        val state = viewModel.contentState.value as? State.Success
        state?.content == "RSS feed description body." &&
          viewModel.parsingProgress.value == ReaderProcessingProgress.Idle
      }

      viewModel.toggleFullArticle()

      awaitUntil("fallback restored after blank full article") {
        val stored = postContentRepository.postContent(post.id).first()
        val state = viewModel.contentState.value as? State.Success
        stored != null &&
          stored.articleContent == null &&
          stored.articleContentUnavailable &&
          !viewModel.showFullArticle.value &&
          state?.content == "RSS feed description body." &&
          viewModel.parsingProgress.value == ReaderProcessingProgress.Idle
      }
    } finally {
      contentCollector.cancel()
      progressCollector.cancel()
    }
  }

  private fun createViewModel(
    post: ResolvedPost,
    httpBody: String,
    readabilityRunner: ReadabilityRunner,
  ): ReaderPageViewModel {
    val httpClient =
      HttpClient(MockEngine) {
        engine {
          dispatcher = dispatchersProvider.io
          addHandler {
            respond(
              content = ByteReadChannel(httpBody.toByteArray()),
              status = HttpStatusCode.OK,
              headers = headersOf(HttpHeaders.ContentType, ContentType.Text.Html.toString()),
            )
          }
        }
      }
    val userProvider: suspend () -> Nothing? = { null }
    val fullArticleFetcher =
      FullArticleFetcher(
        user = userProvider,
        httpClient = httpClient,
        minifluxSource =
          MinifluxSource(
            appHttpClient = httpClient,
            user = userProvider,
            dispatchersProvider = dispatchersProvider,
          ),
        dispatchersProvider = dispatchersProvider,
      )
    val coverArtCoordinator =
      PodcastCoverArtCoordinator(
        podcastArtworkEnricher = PodcastArtworkEnricher(httpClient, dispatchersProvider),
        feedRepository = feedRepository,
        dispatchersProvider = dispatchersProvider,
      )
    val chaptersCoordinator =
      PodcastChaptersCoordinator(
        podcastChaptersFetcher = PodcastChaptersFetcher(httpClient, dispatchersProvider),
        postContentRepository = postContentRepository,
        dispatchersProvider = dispatchersProvider,
      )
    return ReaderPageViewModel(
        dispatchersProvider = dispatchersProvider,
        postContentRepository = postContentRepository,
        fullArticleFetcher = fullArticleFetcher,
        readabilityRunner = readabilityRunner,
        podcastCoverArtCoordinator = coverArtCoordinator,
        podcastChaptersCoordinator = chaptersCoordinator,
        annotationsRepository = annotationsRepository,
        audioPlayer = fakeAudioPlayer,
        readerPost = post,
      )
      .also { viewModelStore.put(post.id, it) }
  }

  private fun samplePost(
    id: String,
    createdAt: Instant,
    alwaysFetchFullArticle: Boolean,
  ): ResolvedPost =
    ResolvedPost(
      id = id,
      sourceId = "feed-1",
      title = "Google Bug Hunters Post",
      description = "Fallback summary description.",
      imageUrl = null,
      audioUrl = null,
      date = createdAt,
      createdAt = createdAt,
      link = "https://bughunters.google.com/blog/example",
      commentsLink = null,
      flags = emptySet(),
      feedName = "Google Bug Hunters",
      feedIcon = "",
      feedHomepageLink = "https://bughunters.google.com",
      alwaysFetchFullArticle = alwaysFetchFullArticle,
      showFeedFavIcon = true,
    )

  private suspend fun awaitUntil(
    description: String,
    timeoutMs: Long = 5_000L,
    predicate: suspend () -> Boolean,
  ) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
      if (predicate()) return
      delay(20L)
    }
    error("Timed out waiting for: $description")
  }
}
