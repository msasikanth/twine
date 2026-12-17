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
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.core.toByteArray
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

class FeedFetcherTest {

  private fun fetcherRespondingWith(
    contentType: String?,
    content: String = rssXmlContent,
  ): FeedFetcher {
    val dispatchersProvider = TestDispatchersProvider()
    val articleHtmlParser = ArticleHtmlParser()
    val httpClient =
      HttpClient(MockEngine) {
        engine {
          dispatcher = dispatchersProvider.io
          addHandler {
            respond(
              content = ByteReadChannel(content.toByteArray()),
              headers =
                if (contentType == null) headersOf()
                else headersOf(HttpHeaders.ContentType, contentType),
            )
          }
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
  fun fetchFullContentSkipsPodcastPostsAndMarksUnavailableArticles() = runTest {
    val podcastAndArticleFeed =
      """
      <?xml version="1.0" encoding="UTF-8" ?>
      <rss version="2.0">
        <channel>
          <title>Mixed Feed</title>
          <link>https://example.com</link>
          <description>Mixed feed</description>
          <item>
            <title>Podcast Episode</title>
            <link>https://example.com/podcast-ep-1</link>
            <description>Show notes</description>
            <enclosure url="https://cdn.example.com/ep-1.mp3" type="audio/mpeg" length="1024" />
          </item>
          <item>
            <title>Missing Article</title>
            <link>https://example.com/missing-article</link>
            <description>Summary</description>
          </item>
          <item>
            <title>Valid Article</title>
            <link>https://example.com/valid-article</link>
            <description>Summary</description>
          </item>
        </channel>
      </rss>
      """
        .trimIndent()

    val testFeedUrl = "https://example.com/feed.xml"
    val requestedUrls = mutableListOf<String>()
    val dispatchersProvider = TestDispatchersProvider()
    val articleHtmlParser = ArticleHtmlParser()
    val httpClient =
      HttpClient(MockEngine) {
        engine {
          dispatcher = dispatchersProvider.io
          addHandler { request ->
            val url = request.url.toString()
            requestedUrls += url
            when (url) {
              testFeedUrl ->
                respond(
                  content = ByteReadChannel(podcastAndArticleFeed.toByteArray()),
                  headers = headersOf(HttpHeaders.ContentType, "application/rss+xml"),
                )
              "https://example.com/missing-article" ->
                respond(
                  content = ByteReadChannel("Not found".toByteArray()),
                  status = HttpStatusCode.NotFound,
                  headers = headersOf(HttpHeaders.ContentType, ContentType.Text.Html.toString()),
                )
              "https://example.com/valid-article" ->
                respond(
                  content =
                    ByteReadChannel(
                      "<html><body><p>Full article body</p></body></html>".toByteArray()
                    ),
                  headers = headersOf(HttpHeaders.ContentType, ContentType.Text.Html.toString()),
                )
              else -> error("Unexpected request: $url")
            }
          }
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

    val result = fetcher.fetch(testFeedUrl, fetchFullContent = true)
    assertTrue(result is FeedFetchResult.Success, "Expected Success, got $result")

    val postsByTitle = result.feedPayload.posts.toList().associateBy { it.title }
    assertFalse("https://example.com/podcast-ep-1" in requestedUrls)

    val podcastPost = postsByTitle.getValue("Podcast Episode")
    assertNull(podcastPost.fullContent)
    assertFalse(podcastPost.fullContentUnavailable)

    val missingPost = postsByTitle.getValue("Missing Article")
    assertNull(missingPost.fullContent)
    assertTrue(missingPost.fullContentUnavailable)

    val validPost = postsByTitle.getValue("Valid Article")
    assertTrue(validPost.fullContent?.contains("Full article body") == true)
    assertFalse(validPost.fullContentUnavailable)
  }

  @Test
  fun fetchFallsBackToChannelFeedWhenYouTubeUploadsPlaylistReturnsNotFoundOrEmpty() = runTest {
    val channelId = "UCh5mLn90vUaB1PbRRx_AiaA"
    val uulfUrl = "https://www.youtube.com/feeds/videos.xml?playlist_id=UULFh5mLn90vUaB1PbRRx_AiaA"
    val channelFeedUrl = "https://www.youtube.com/feeds/videos.xml?channel_id=$channelId"
    val emptyUploadsXml =
      """<?xml version="1.0" encoding="UTF-8"?>
      <feed xmlns="http://www.w3.org/2005/Atom">
        <title>Videos</title>
        <author>
          <name>Shorts Channel</name>
          <uri>https://www.youtube.com/channel/$channelId</uri>
        </author>
      </feed>
      """
        .trimIndent()
    val channelFeedXml =
      """<?xml version="1.0" encoding="UTF-8"?>
      <feed xmlns="http://www.w3.org/2005/Atom">
        <title>Shorts Channel</title>
        <link rel="alternate" href="https://www.youtube.com/channel/$channelId"/>
        <entry>
          <title>Latest Short</title>
          <link rel="alternate" href="https://www.youtube.com/shorts/9deZtFQuLhA"/>
          <published>2026-12-16T16:35:09+00:00</published>
        </entry>
      </feed>
      """
        .trimIndent()

    for (uulfReturns404 in listOf(true, false)) {
      val dispatchersProvider = TestDispatchersProvider()
      val articleHtmlParser = ArticleHtmlParser()
      val httpClient =
        HttpClient(MockEngine) {
          engine {
            dispatcher = dispatchersProvider.io
            addHandler { request ->
              when (request.url.toString()) {
                uulfUrl ->
                  if (uulfReturns404) {
                    respond(content = "", status = HttpStatusCode.NotFound)
                  } else {
                    respond(
                      content = ByteReadChannel(emptyUploadsXml.toByteArray()),
                      headers = headersOf(HttpHeaders.ContentType, ContentType.Text.Xml.toString()),
                    )
                  }
                channelFeedUrl ->
                  respond(
                    content = ByteReadChannel(channelFeedXml.toByteArray()),
                    headers = headersOf(HttpHeaders.ContentType, ContentType.Text.Xml.toString()),
                  )
                else -> respond(content = "<html></html>", status = HttpStatusCode.OK)
              }
            }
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

      val result = fetcher.fetch("https://www.youtube.com/channel/$channelId")
      assertTrue(
        result is FeedFetchResult.Success,
        "expected fallback success (404=$uulfReturns404)",
      )
      assertEquals(channelFeedUrl, result.feedPayload.link)
      val posts = result.feedPayload.posts.toList()
      assertEquals(1, posts.size)
      assertEquals("Latest Short", posts.first().title)
    }
  }
}
