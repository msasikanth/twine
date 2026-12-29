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
package dev.sasikanth.rss.reader.core.network

import dev.sasikanth.rss.reader.core.network.fetcher.FeedFetchResult
import dev.sasikanth.rss.reader.core.network.fetcher.FeedFetcher
import dev.sasikanth.rss.reader.core.network.fetcher.FeedUrlResolver
import dev.sasikanth.rss.reader.core.network.parser.common.ArticleHtmlParser
import dev.sasikanth.rss.reader.core.network.parser.json.JsonFeedParser
import dev.sasikanth.rss.reader.core.network.parser.xml.AtomContentParser
import dev.sasikanth.rss.reader.core.network.parser.xml.RDFContentParser
import dev.sasikanth.rss.reader.core.network.parser.xml.RSSContentParser
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser
import dev.sasikanth.rss.reader.core.network.utils.MAX_FEED_RESPONSE_BYTES
import dev.sasikanth.rss.reader.core.network.utils.ResponseTooLargeException
import dev.sasikanth.rss.reader.core.network.utils.TestDispatchersProvider
import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.core.toByteArray
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class DataLayerHardeningNetworkTest {

  private fun createFetcher(httpClient: HttpClient): FeedFetcher {
    val dispatchersProvider = TestDispatchersProvider()
    val articleHtmlParser = ArticleHtmlParser()
    val xmlFeedParser =
      XmlFeedParser(
        rdfContentParser = RDFContentParser(articleHtmlParser),
        rssContentParser = RSSContentParser(articleHtmlParser),
        atomContentParser = AtomContentParser(httpClient, articleHtmlParser),
        dispatchersProvider = dispatchersProvider,
        platformPageSize = 4096L,
      )
    val jsonFeedParser =
      JsonFeedParser(
        dispatchersProvider = dispatchersProvider,
        articleHtmlParser = articleHtmlParser,
      )
    return FeedFetcher(
      httpClient = httpClient,
      xmlFeedParser = xmlFeedParser,
      jsonFeedParser = jsonFeedParser,
      fullArticleFetcher =
        FullArticleFetcher(
          user = { null },
          httpClient = httpClient,
          minifluxSource =
            dev.sasikanth.rss.reader.core.network.miniflux.MinifluxSource(
              appHttpClient = httpClient,
              user = { null },
              dispatchersProvider = dispatchersProvider,
            ),
          dispatchersProvider = dispatchersProvider,
        ),
      feedUrlResolver = FeedUrlResolver(httpClient),
      dispatchersProvider = dispatchersProvider,
    )
  }

  @Test
  fun safeUrlCopiesCredentialsOnlyForSameHostAndWithoutHttpsDowngrade() {
    val sameHostHttps =
      UrlUtils.safeUrl(
        host = "example.com",
        url = "https://example.com/new-feed.xml",
        user = "alice",
        password = "secret",
        baseScheme = "https",
      )
    assertEquals("https://alice:secret@example.com/new-feed.xml", sameHostHttps)

    val crossHost =
      UrlUtils.safeUrl(
        host = "example.com",
        url = "https://evil.example.org/feed.xml",
        user = "alice",
        password = "secret",
        baseScheme = "https",
      )
    assertEquals("https://evil.example.org/feed.xml", crossHost)

    val downgrade =
      UrlUtils.safeUrl(
        host = "example.com",
        url = "http://example.com/feed.xml",
        user = "alice",
        password = "secret",
        baseScheme = "https",
      )
    assertEquals("http://example.com/feed.xml", downgrade)
  }

  @Test
  fun parseRetryAfterSecondsHandlesIntegersAndRejectsInvalidValues() {
    assertEquals(120L, FeedFetcher.parseRetryAfterSeconds("120", nowMillis = 1_000L))
    assertEquals(0L, FeedFetcher.parseRetryAfterSeconds("-5", nowMillis = 1_000L))
    assertNull(FeedFetcher.parseRetryAfterSeconds("not-a-number", nowMillis = 1_000L))
    assertNull(FeedFetcher.parseRetryAfterSeconds(null, nowMillis = 1_000L))
  }

  @Test
  fun fetchTracksPermanentVsTemporaryRedirects() = runTest {
    val rssBody =
      """<?xml version="1.0" encoding="UTF-8"?>
      <rss version="2.0"><channel>
        <title>Moved Feed</title>
        <link>https://example.com</link>
        <description>Desc</description>
        <item><title>Post</title><link>https://example.com/1</link></item>
      </channel></rss>"""

    val client =
      HttpClient(MockEngine) {
        followRedirects = false
        engine {
          addHandler { request ->
            when (request.url.toString()) {
              "https://example.com/perm" ->
                respond(
                  content = "",
                  status = HttpStatusCode.MovedPermanently,
                  headers = headersOf(HttpHeaders.Location, "https://example.com/final.xml"),
                )
              "https://example.com/temp" ->
                respond(
                  content = "",
                  status = HttpStatusCode.Found,
                  headers = headersOf(HttpHeaders.Location, "https://example.com/final.xml"),
                )
              "https://example.com/final.xml" ->
                respond(
                  content = ByteReadChannel(rssBody.toByteArray()),
                  status = HttpStatusCode.OK,
                  headers =
                    headersOf(HttpHeaders.ContentType, ContentType.Application.Rss.toString()),
                )
              else -> respond("", HttpStatusCode.NotFound)
            }
          }
        }
      }

    val fetcher = createFetcher(client)
    val permResult = assertIs<FeedFetchResult.Success>(fetcher.fetch("https://example.com/perm"))
    val tempResult = assertIs<FeedFetchResult.Success>(fetcher.fetch("https://example.com/temp"))

    assertTrue(permResult.isPermanentRedirect)
    assertFalse(tempResult.isPermanentRedirect)
  }

  @Test
  fun fetchRejectsContentLengthExceedingMaxFeedBytes() = runTest {
    val client =
      HttpClient(MockEngine) {
        followRedirects = false
        engine {
          addHandler {
            respond(
              content = ByteReadChannel(ByteArray(0)),
              status = HttpStatusCode.OK,
              headers =
                headersOf(
                  HttpHeaders.ContentType to listOf(ContentType.Application.Rss.toString()),
                  HttpHeaders.ContentLength to listOf((MAX_FEED_RESPONSE_BYTES + 1L).toString()),
                ),
            )
          }
        }
      }

    val fetcher = createFetcher(client)
    val result = assertIs<FeedFetchResult.Error>(fetcher.fetch("https://example.com/huge.xml"))
    assertIs<ResponseTooLargeException>(result.exception)
  }
}
