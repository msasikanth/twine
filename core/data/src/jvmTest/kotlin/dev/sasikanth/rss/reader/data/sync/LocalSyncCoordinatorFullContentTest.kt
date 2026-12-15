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

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.AppPlatform
import dev.sasikanth.rss.reader.core.network.FullArticleFetcher
import dev.sasikanth.rss.reader.core.network.fetcher.FeedFetcher
import dev.sasikanth.rss.reader.core.network.fetcher.FeedUrlResolver
import dev.sasikanth.rss.reader.core.network.miniflux.MinifluxSource
import dev.sasikanth.rss.reader.core.network.parser.common.ArticleHtmlParser
import dev.sasikanth.rss.reader.core.network.parser.json.JsonFeedParser
import dev.sasikanth.rss.reader.core.network.parser.xml.AtomContentParser
import dev.sasikanth.rss.reader.core.network.parser.xml.RDFContentParser
import dev.sasikanth.rss.reader.core.network.parser.xml.RSSContentParser
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser
import dev.sasikanth.rss.reader.data.database.ReaderDatabase
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.data.di.DataComponent
import dev.sasikanth.rss.reader.data.refreshpolicy.RefreshPolicy
import dev.sasikanth.rss.reader.data.repository.BookmarkRepository
import dev.sasikanth.rss.reader.data.repository.FeedGroupRepository
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.NoopWidgetUpdater
import dev.sasikanth.rss.reader.data.repository.ObservableActiveSource
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.repository.ReadingHistoryRepository
import dev.sasikanth.rss.reader.data.repository.RssRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.SourceRepository
import dev.sasikanth.rss.reader.data.repository.SyncRepository
import dev.sasikanth.rss.reader.data.sync.local.LocalSyncCoordinator
import dev.sasikanth.rss.reader.data.utils.ReadingTimeCalculator
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.core.toByteArray
import java.util.Collections
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.runBlocking

class LocalSyncCoordinatorFullContentTest {

  private val dispatchers =
    object : DispatchersProvider {
      override val main = Dispatchers.Default
      override val io = Dispatchers.IO
      override val default = Dispatchers.Default
      override val databaseRead = Dispatchers.IO.limitedParallelism(4)
      override val databaseWrite = Dispatchers.IO.limitedParallelism(1)
    }
  private val driver =
    JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { ReaderDatabase.Schema.create(it) }
  private val db = object : DataComponent {}.providesDatabase(driver)
  private val tx = TransactionRunner(db)
  private val rssRepository =
    RssRepository(
      tx,
      db.feedQueries,
      db.postQueries,
      db.postContentQueries,
      db.postSearchFTSQueries,
      db.feedGroupQueries,
      db.feedGroupFeedQueries,
      db.blockedWordsQueries,
      db.appConfigQueries,
      db.readingHistoryQueries,
      db.savedSearchQueries,
      ReadingTimeCalculator(dispatchers),
      NoopWidgetUpdater,
      dispatchers,
      BookmarkRepository(db.bookmarkQueries, db.postQueries, tx, NoopWidgetUpdater, dispatchers),
      ReadingHistoryRepository(db.readingHistoryQueries, dispatchers),
      FeedGroupRepository(
        db.feedGroupQueries,
        db.feedGroupFeedQueries,
        tx,
        NoopWidgetUpdater,
        dispatchers,
      ),
      SourceRepository(db.sourceQueries, dispatchers),
      PostRepository(db.postQueries, dispatchers),
      FeedRepository(db.feedQueries, db.feedSearchFTSQueries, tx, dispatchers),
      SyncRepository(
        db.feedQueries,
        db.postQueries,
        db.blockedWordsQueries,
        tx,
        NoopWidgetUpdater,
        dispatchers,
      ),
    )

  @AfterTest fun tearDown() = driver.close()

  private fun rssXml(vararg items: Pair<String, String>) =
    """<?xml version="1.0" encoding="UTF-8"?><rss version="2.0"><channel><title>F</title><link>https://example.com</link><description>D</description>${
      items.joinToString("") { (link, pubDate) -> "<item><title>$link</title><link>$link</link><pubDate>$pubDate</pubDate><description>&lt;p&gt;Body&lt;/p&gt;</description></item>" }
    }</channel></rss>"""

  @Test
  fun pullSkipsFullContentForExistingPreCleanupAndVideoPosts() = runBlocking {
    val feedLink = "https://example.com/feed.xml"
    val cleanUpAtMs = Instant.parse("2026-12-10T00:00:00Z").toEpochMilliseconds()
    driver.execute(
      null,
      "INSERT INTO feed(id, name, icon, description, homepageLink, createdAt, lastCleanUpAt, link) VALUES ('feed-1', 'F1', 'https://example.com/i.png', '', 'https://example.com', 1700000000000, $cleanUpAtMs, '$feedLink')",
      0,
    )

    val requestedArticles = Collections.synchronizedList(mutableListOf<String>())
    var currentXml =
      rssXml(
        "https://example.com/before-cleanup" to "Tue, 01 Dec 2026 12:00:00 GMT",
        "https://example.com/a1" to "Fri, 11 Dec 2026 12:00:00 GMT",
        "https://vimeo.com/123456789" to "Fri, 11 Dec 2026 12:00:00 GMT",
      )
    val httpClient =
      HttpClient(MockEngine) {
        engine {
          dispatcher = dispatchers.io
          addHandler { request ->
            val url = request.url.toString()
            val body =
              if (url == feedLink) currentXml
              else "<html><body><p>Full</p></body></html>".also { requestedArticles.add(url) }
            val ct = if (url == feedLink) "application/rss+xml" else "text/html"
            respond(
              ByteReadChannel(body.toByteArray()),
              headers = headersOf(HttpHeaders.ContentType, ct),
            )
          }
        }
      }

    val dataStore =
      object : DataStore<Preferences> {
        private val state = MutableStateFlow(emptyPreferences())
        override val data = state

        override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
          state.updateAndGet { transform(it) }
      }
    val settings =
      SettingsRepository(
          dataStore,
          AppInfo(1, "1.0.0", true, true, false, { "/tmp" }, AppPlatform.Desktop),
        )
        .apply { toggleDownloadFullContent(true) }
    val htmlParser = ArticleHtmlParser()
    val user: suspend () -> Nothing? = { null }
    val coordinator =
      LocalSyncCoordinator(
        FeedFetcher(
          httpClient,
          XmlFeedParser(
            dispatchers,
            RSSContentParser(htmlParser),
            AtomContentParser(httpClient, htmlParser),
            RDFContentParser(htmlParser),
            4096L,
          ),
          JsonFeedParser(dispatchers, htmlParser),
          FullArticleFetcher(
            user,
            httpClient,
            MinifluxSource(httpClient, user, dispatchers),
            dispatchers,
          ),
          FeedUrlResolver(httpClient),
          dispatchers,
        ),
        rssRepository,
        NoopWidgetUpdater,
        dispatchers,
        ObservableActiveSource(),
        settings,
        RefreshPolicy(dataStore),
      )

    coordinator.pull("feed-1")
    assertEquals(listOf("https://example.com/a1"), requestedArticles)

    requestedArticles.clear()
    currentXml =
      rssXml(
        "https://example.com/before-cleanup" to "Tue, 01 Dec 2026 12:00:00 GMT",
        "https://example.com/a1" to "Fri, 11 Dec 2026 12:00:00 GMT",
        "https://example.com/a2" to "Sat, 12 Dec 2026 12:00:00 GMT",
      )
    coordinator.pull("feed-1")
    assertEquals(listOf("https://example.com/a2"), requestedArticles)
  }
}
