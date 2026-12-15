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
package dev.sasikanth.rss.reader.core.network.fetcher

import dev.sasikanth.rss.reader.core.network.FullArticleFetcher
import dev.sasikanth.rss.reader.core.network.miniflux.MinifluxSource
import dev.sasikanth.rss.reader.core.network.parser.common.ArticleHtmlParser
import dev.sasikanth.rss.reader.core.network.parser.json.JsonFeedParser
import dev.sasikanth.rss.reader.core.network.parser.xml.AtomContentParser
import dev.sasikanth.rss.reader.core.network.parser.xml.RDFContentParser
import dev.sasikanth.rss.reader.core.network.parser.xml.RSSContentParser
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser
import dev.sasikanth.rss.reader.core.network.utils.TestDispatchersProvider
import dev.sasikanth.rss.reader.core.network.utils.atomXmlContent
import dev.sasikanth.rss.reader.core.network.utils.feedUrl
import dev.sasikanth.rss.reader.core.network.utils.jsonFeed
import dev.sasikanth.rss.reader.core.network.utils.rdfXmlContent
import dev.sasikanth.rss.reader.core.network.utils.rssXmlContent
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.core.toByteArray
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

class FeedFetcherTest {

  private fun fetcherWithHandler(
    handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData
  ): FeedFetcher {
    val dispatchersProvider = TestDispatchersProvider()
    val articleHtmlParser = ArticleHtmlParser()
    val httpClient =
      HttpClient(MockEngine) {
        engine {
          dispatcher = dispatchersProvider.io
          addHandler(handler)
        }
      }
    val user: suspend () -> Nothing? = { null }

    return FeedFetcher(
      httpClient = httpClient,
      xmlFeedParser =
        XmlFeedParser(
          rdfContentParser = RDFContentParser(articleHtmlParser),
          rssContentParser = RSSContentParser(articleHtmlParser),
          atomContentParser = AtomContentParser(httpClient, articleHtmlParser),
          dispatchersProvider = dispatchersProvider,
          platformPageSize = 4096L,
        ),
      jsonFeedParser =
        JsonFeedParser(
          dispatchersProvider = dispatchersProvider,
          articleHtmlParser = articleHtmlParser,
        ),
      fullArticleFetcher =
        FullArticleFetcher(
          user = user,
          httpClient = httpClient,
          minifluxSource =
            MinifluxSource(
              appHttpClient = httpClient,
              user = user,
              dispatchersProvider = dispatchersProvider,
            ),
          dispatchersProvider = dispatchersProvider,
        ),
      feedUrlResolver = FeedUrlResolver(httpClient),
      dispatchersProvider = dispatchersProvider,
    )
  }

  private fun fetcherRespondingWith(
    contentType: String?,
    content: String = rssXmlContent,
  ): FeedFetcher = fetcherWithHandler {
    respond(
      content = ByteReadChannel(content.toByteArray()),
      headers =
        if (contentType == null) headersOf() else headersOf(HttpHeaders.ContentType, contentType),
    )
  }

  private suspend fun fetchWithContentType(
    contentType: String?,
    content: String = rssXmlContent,
  ): FeedFetchResult = fetcherRespondingWith(contentType, content).fetch(feedUrl)

  @Test
  fun feedsServedWithAVendorPrefixedXmlContentTypeShouldBeParsed() = runTest {
    // when
    val result = fetchWithContentType("application/x-rss+xml")

    // then
    assertTrue(result is FeedFetchResult.Success)
    assertEquals("Feed title", result.feedPayload.name)
  }

  @Test
  fun feedsServedWithAnyXmlContentTypeShouldBeParsed() = runTest {
    val contentTypes =
      listOf(
        "application/rss+xml",
        "application/atom+xml",
        "application/xml",
        "text/xml",
        "text/rss+xml",
        "text/atom+xml",
        "application/x-rss+xml",
        "application/x-atom+xml",
        "APPLICATION/RSS+XML",
        "application/rss+xml; charset=utf-8",
        null,
      )

    contentTypes.forEach { contentType ->
      // when
      val result = fetchWithContentType(contentType)

      // then
      assertTrue(result is FeedFetchResult.Success, "expected success for $contentType")
      assertEquals("Feed title", result.feedPayload.name)
    }
  }

  @Test
  fun feedsServedWithANonXmlContentTypeShouldStillBeRejected() = runTest {
    // when
    val result = fetchWithContentType("application/octet-stream")

    // then
    assertTrue(result is FeedFetchResult.Error)
    assertTrue(result.exception is UnsupportedOperationException)
  }

  @Test
  fun xmlFeedsServedAsTextPlainShouldBeParsed() = runTest {
    val cases =
      listOf(
        "text/plain" to rssXmlContent,
        "text/plain; charset=utf-8" to "\uFEFF  \n$rssXmlContent",
        "text/plain; charset=utf-8" to atomXmlContent,
        "text/plain" to rdfXmlContent,
      )

    cases.forEach { (contentType, content) ->
      val result = fetchWithContentType(contentType, content)

      assertTrue(result is FeedFetchResult.Success, "expected success for $contentType")
    }
  }

  @Test
  fun jsonFeedServedAsTextPlainShouldBeParsed() = runTest {
    // when
    val result = fetchWithContentType("text/plain; charset=utf-8", jsonFeed)

    // then
    assertTrue(result is FeedFetchResult.Success)
  }

  @Test
  fun nonFeedTextPlainContentShouldBeRejected() = runTest {
    // when
    val result = fetchWithContentType("text/plain; charset=utf-8", "Just some plain text")

    // then
    assertTrue(result is FeedFetchResult.Error)
    assertTrue(result.exception is UnsupportedOperationException)
  }

  @Test
  fun fetchShouldPropagateCancellationException() = runTest {
    val dispatchersProvider = TestDispatchersProvider()
    val articleHtmlParser = ArticleHtmlParser()
    val httpClient =
      HttpClient(MockEngine) {
        engine {
          dispatcher = dispatchersProvider.io
          addHandler { throw CancellationException("Cancelled") }
        }
      }
    val user: suspend () -> Nothing? = { null }
    val fetcher =
      FeedFetcher(
        httpClient = httpClient,
        xmlFeedParser =
          XmlFeedParser(
            rdfContentParser = RDFContentParser(articleHtmlParser),
            rssContentParser = RSSContentParser(articleHtmlParser),
            atomContentParser = AtomContentParser(httpClient, articleHtmlParser),
            dispatchersProvider = dispatchersProvider,
            platformPageSize = 4096L,
          ),
        jsonFeedParser =
          JsonFeedParser(
            dispatchersProvider = dispatchersProvider,
            articleHtmlParser = articleHtmlParser,
          ),
        fullArticleFetcher =
          FullArticleFetcher(
            user = user,
            httpClient = httpClient,
            minifluxSource =
              MinifluxSource(
                appHttpClient = httpClient,
                user = user,
                dispatchersProvider = dispatchersProvider,
              ),
            dispatchersProvider = dispatchersProvider,
          ),
        feedUrlResolver = FeedUrlResolver(httpClient),
        dispatchersProvider = dispatchersProvider,
      )

    assertFailsWith<CancellationException> { fetcher.fetch(feedUrl) }
  }

  @Test
  fun fetchFullContentShouldOnlyFetchMatchingNonVideoPosts() = runTest {
    val testFeedUrl = "https://example.com/feed.xml"
    val requestedUrls = mutableListOf<String>()
    val rss =
      """<?xml version="1.0" encoding="UTF-8"?><rss version="2.0"><channel><title>F</title><link>https://example.com</link><description>D</description><item><title>Old</title><link>https://example.com/existing</link><description>S</description></item><item><title>New</title><link>https://example.com/new</link><description>S</description></item><item><title>YT</title><link>https://www.youtube.com/watch?v=dQw4w9WgXcQ</link><description>S</description></item><item><title>Vimeo</title><link>https://vimeo.com/123456789</link><description>S</description></item><item><title>MP4</title><link>https://example.com/clip.mp4</link><description>S</description></item></channel></rss>"""
    val fetcher = fetcherWithHandler { request ->
      val url = request.url.toString().also(requestedUrls::add)
      val body =
        if (url == testFeedUrl) rss else "<html><body><p>Full article body</p></body></html>"
      val ct = if (url == testFeedUrl) "application/rss+xml" else "text/html"
      respond(ByteReadChannel(body.toByteArray()), headers = headersOf(HttpHeaders.ContentType, ct))
    }

    val result =
      fetcher.fetch(testFeedUrl, fetchFullContent = true) {
        it.link != "https://example.com/existing"
      }

    assertTrue(result is FeedFetchResult.Success)
    val posts = result.feedPayload.posts.toList().associateBy { it.link }
    assertNull(posts.getValue("https://example.com/existing").fullContent)
    assertNull(posts.getValue("https://www.youtube.com/watch?v=dQw4w9WgXcQ").fullContent)
    assertNull(posts.getValue("https://vimeo.com/123456789").fullContent)
    assertNull(posts.getValue("https://example.com/clip.mp4").fullContent)
    assertTrue(
      posts.getValue("https://example.com/new").fullContent!!.contains("Full article body")
    )
    assertEquals(listOf(testFeedUrl, "https://example.com/new"), requestedUrls)
  }
}
