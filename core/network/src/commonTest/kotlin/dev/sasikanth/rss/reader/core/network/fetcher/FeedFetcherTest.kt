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

import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.AppPlatform
import dev.sasikanth.rss.reader.core.network.FullArticleFetcher
import dev.sasikanth.rss.reader.core.network.di.httpClient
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
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeoutCapability
import io.ktor.client.plugins.UserAgent
import io.ktor.client.request.HttpRequestData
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
import kotlinx.coroutines.delay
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

  @Test
  fun fetchRetriesWithBrowserHeadersWhenBlockedByWaf() = runTest {
    val elCorreoGallegoXml =
      """
      <?xml version="1.0" encoding="UTF-8"?>
      <rss xmlns:media="http://search.yahoo.com/mrss/" xmlns:dc="http://purl.org/dc/elements/1.1/" xmlns:atom="http://www.w3.org/2005/Atom" version="2.0">
        <channel>
          <title><![CDATA[El Correo Gallego - Santiago]]></title>
          <link><![CDATA[https://www.elcorreogallego.es/santiago/]]></link>
          <description><![CDATA[El Correo Gallego - Santiago]]></description>
          <language><![CDATA[es-es]]></language>
          <copyright><![CDATA[Copyright El Correo Gallego]]></copyright>
          <ttl>60</ttl>
          <atom:link href="http://www.elcorreogallego.es/rss/section/47029" rel="self" type="application/rss+xml"/>
          <item>
            <title><![CDATA[Muere a los 81 años Carlos Hernández Sande, referente de la computación y profesor emérito 'ad honorem' de la USC]]></title>
            <link><![CDATA[https://www.elcorreogallego.es/santiago/2026/12/20/muere-carlos-hernandez-sande-obituario-catedratico-usc-137695033.html]]></link>
            <description><![CDATA[Carlos Hernández Sande, catedrático de la Universidade de Santiago de Compostela (USC), ha fallecido este domingo a los 81 años de edad.]]></description>
            <dc:creator><![CDATA[Lucía Martínez]]></dc:creator>
            <guid isPermaLink="true"><![CDATA[https://www.elcorreogallego.es/santiago/2026/12/20/muere-carlos-hernandez-sande-obituario-catedratico-usc-137695033.html]]></guid>
            <pubDate><![CDATA[Sun, 20 Dec 2026 20:28:56 +0000]]></pubDate>
            <enclosure url="https://estaticos-cdn.prensaiberica.es/clip/7121fb15-2537-4f85-ad0f-701f099d37fe_16-9-aspect-ratio_default_0_x299y281.jpg" length="109489" type="image/jpeg"/>
            <media:content url="https://estaticos-cdn.prensaiberica.es/clip/7121fb15-2537-4f85-ad0f-701f099d37fe_16-9-aspect-ratio_default_0_x299y281.jpg" type="image/jpeg" fileSize="109489" width="880" height="495"/>
            <media:thumbnail url="https://estaticos-cdn.prensaiberica.es/clip/7121fb15-2537-4f85-ad0f-701f099d37fe_16-9-aspect-ratio_default_0_x299y281.jpg" width="880" height="495"/>
          </item>
        </channel>
      </rss>
      """
        .trimIndent()

    for (blockedStatus in listOf(HttpStatusCode.Forbidden, HttpStatusCode.NotAcceptable)) {
      val requests = mutableListOf<HttpRequestData>()
      val dispatchersProvider = TestDispatchersProvider()
      val articleHtmlParser = ArticleHtmlParser()
      val httpClient =
        HttpClient(MockEngine) {
          install(UserAgent) { agent = "Twine/2.0.0" }
          engine {
            dispatcher = dispatchersProvider.io
            addHandler { request ->
              requests += request
              if (request.headers[HttpHeaders.UserAgent] == FullArticleFetcher.BROWSER_USER_AGENT) {
                respond(
                  content = ByteReadChannel(elCorreoGallegoXml.toByteArray()),
                  status = HttpStatusCode.OK,
                  headers = headersOf(HttpHeaders.ContentType, "text/xml; charset=UTF-8"),
                )
              } else {
                respond(
                  content = ByteReadChannel("<h1>Error ${blockedStatus.value} WAF Forbidden</h1>"),
                  status = blockedStatus,
                  headers = headersOf(HttpHeaders.ContentType, "text/html; charset=utf-8"),
                )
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

      val result = fetcher.fetch("https://www.elcorreogallego.es/rss/section/47029")

      assertEquals(2, requests.size, "expected 2 requests for status $blockedStatus")
      assertEquals(listOf("Twine/2.0.0"), requests[0].headers.getAll(HttpHeaders.UserAgent))
      assertEquals(
        "text/html,application/xhtml+xml,application/xml;q=0.9,application/rss+xml,application/atom+xml,application/json;q=0.8,*/*;q=0.5",
        requests[0].headers[HttpHeaders.Accept],
      )
      assertNull(requests[0].headers[HttpHeaders.AcceptLanguage])

      assertEquals(
        listOf(FullArticleFetcher.BROWSER_USER_AGENT),
        requests[1].headers.getAll(HttpHeaders.UserAgent),
      )
      assertEquals(
        "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
        requests[1].headers[HttpHeaders.Accept],
      )
      assertEquals("en-US,en;q=0.9", requests[1].headers[HttpHeaders.AcceptLanguage])

      assertTrue(result is FeedFetchResult.Success, "expected success for status $blockedStatus")
      assertEquals("El Correo Gallego - Santiago", result.feedPayload.name)
      assertEquals("https://www.elcorreogallego.es/santiago/", result.feedPayload.homepageLink)
      val posts = result.feedPayload.posts.toList()
      assertEquals(1, posts.size)
      val post = posts.first()
      assertEquals(
        "Muere a los 81 años Carlos Hernández Sande, referente de la computación y profesor emérito 'ad honorem' de la USC",
        post.title,
      )
      assertEquals(
        "https://www.elcorreogallego.es/santiago/2026/12/20/muere-carlos-hernandez-sande-obituario-catedratico-usc-137695033.html",
        post.link,
      )
      assertEquals(
        "Carlos Hernández Sande, catedrático de la Universidade de Santiago de Compostela (USC), ha fallecido este domingo a los 81 años de edad.",
        post.description,
      )
      assertEquals(
        "https://estaticos-cdn.prensaiberica.es/clip/7121fb15-2537-4f85-ad0f-701f099d37fe_16-9-aspect-ratio_default_0_x299y281.jpg",
        post.imageUrl,
      )
      assertEquals(listOf("Lucía Martínez"), post.authors)
      assertTrue(post.isDateParsedCorrectly)
    }
  }

  @Test
  fun fetchDoesNotRetryWithBrowserHeadersForOtherHttpErrors() = runTest {
    val statuses =
      listOf(
        HttpStatusCode.Unauthorized,
        HttpStatusCode.NotFound,
        HttpStatusCode.TooManyRequests,
        HttpStatusCode.InternalServerError,
      )

    for (status in statuses) {
      var requestCount = 0
      val dispatchersProvider = TestDispatchersProvider()
      val articleHtmlParser = ArticleHtmlParser()
      val httpClient =
        HttpClient(MockEngine) {
          install(UserAgent) { agent = "Twine/2.0.0" }
          engine {
            dispatcher = dispatchersProvider.io
            addHandler {
              requestCount++
              respond(content = "", status = status)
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

      val result = fetcher.fetch(feedUrl)

      assertEquals(1, requestCount, "expected no retry for status $status")
      assertEquals(FeedFetchResult.HttpStatusError(status), result)
    }
  }

  @Test
  fun fetchReturnsHttpStatusErrorWhenBrowserFallbackIsAlsoBlocked() = runTest {
    var requestCount = 0
    val dispatchersProvider = TestDispatchersProvider()
    val articleHtmlParser = ArticleHtmlParser()
    val httpClient =
      HttpClient(MockEngine) {
        install(UserAgent) { agent = "Twine/2.0.0" }
        engine {
          dispatcher = dispatchersProvider.io
          addHandler {
            requestCount++
            respond(
              content = ByteReadChannel("<h1>Error 403 WAF Forbidden</h1>"),
              status = HttpStatusCode.Forbidden,
              headers = headersOf(HttpHeaders.ContentType, "text/html; charset=utf-8"),
            )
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

    val result = fetcher.fetch(feedUrl)

    assertEquals(2, requestCount)
    assertEquals(FeedFetchResult.HttpStatusError(HttpStatusCode.Forbidden), result)
  }

  @Test
  fun shouldCaptureEtagAndLastModifiedOnSuccess() = runTest {
    val feedUrl = "https://example.com/feed.xml"
    val dispatchersProvider = TestDispatchersProvider()
    val articleHtmlParser = ArticleHtmlParser()
    val httpClient =
      HttpClient(MockEngine) {
        engine {
          dispatcher = dispatchersProvider.io
          addHandler {
            respond(
              content = ByteReadChannel(rssXmlContent.toByteArray()),
              status = HttpStatusCode.OK,
              headers =
                headersOf(
                  HttpHeaders.ContentType to listOf("application/rss+xml; charset=utf-8"),
                  HttpHeaders.ETag to listOf("\"v1-etag\""),
                  HttpHeaders.LastModified to listOf("Tue, 22 Dec 2026 10:00:00 GMT"),
                ),
            )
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

    val result = fetcher.fetch(feedUrl)

    assertTrue(result is FeedFetchResult.Success)
    assertEquals("\"v1-etag\"", result.etag)
    assertEquals("Tue, 22 Dec 2026 10:00:00 GMT", result.lastModified)
  }

  @Test
  fun shouldSendConditionalHeadersAndReturnNotModifiedOn304() = runTest {
    val feedUrl = "https://example.com/feed.xml"
    val dispatchersProvider = TestDispatchersProvider()
    val articleHtmlParser = ArticleHtmlParser()
    var sentIfNoneMatch: String? = null
    var sentIfModifiedSince: String? = null
    val httpClient =
      httpClient(
        appInfo =
          AppInfo(
            versionCode = 1,
            versionName = "1.0.0",
            isDebugBuild = true,
            isFoss = false,
            isGoogleDriveSupported = false,
            cachePath = { "" },
            platform = AppPlatform.Desktop,
          ),
        engine = MockEngine,
        config = {
          dispatcher = dispatchersProvider.io
          addHandler { request ->
            sentIfNoneMatch = request.headers[HttpHeaders.IfNoneMatch]
            sentIfModifiedSince = request.headers[HttpHeaders.IfModifiedSince]
            respond(
              content = ByteReadChannel.Empty,
              status = HttpStatusCode.NotModified,
              headers = headersOf(HttpHeaders.ETag, "\"v2-etag\""),
            )
          }
        },
      )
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

    val result =
      fetcher.fetch(
        url = feedUrl,
        etag = "\"v1-etag\"",
        lastModified = "Tue, 22 Dec 2026 10:00:00 GMT",
      )

    assertEquals("\"v1-etag\"", sentIfNoneMatch)
    assertEquals("Tue, 22 Dec 2026 10:00:00 GMT", sentIfModifiedSince)
    assertEquals(FeedFetchResult.NotModified(etag = "\"v2-etag\"", lastModified = null), result)
  }

  @Test
  fun appliesPerRequestTimeoutWhenProvided() = runTest {
    val dispatchersProvider = TestDispatchersProvider()
    val articleHtmlParser = ArticleHtmlParser()
    val capturedTimeouts = mutableListOf<Long?>()
    val httpClient =
      httpClient(
        appInfo =
          AppInfo(
            versionCode = 1,
            versionName = "1.0.0",
            isDebugBuild = true,
            isFoss = false,
            isGoogleDriveSupported = false,
            cachePath = { "" },
            platform = AppPlatform.Desktop,
          ),
        engine = MockEngine,
        config = {
          dispatcher = dispatchersProvider.io
          addHandler { request ->
            capturedTimeouts +=
              request.getCapabilityOrNull(HttpTimeoutCapability)?.requestTimeoutMillis
            respond(
              content = ByteReadChannel(rssXmlContent.toByteArray()),
              headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Rss.toString()),
            )
          }
        },
      )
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

    fetcher.fetch(url = feedUrl, requestTimeoutMillis = 15_000L)
    fetcher.fetch(url = feedUrl)

    assertEquals(listOf<Long?>(15_000L, 30_000L), capturedTimeouts)
  }

  @Test
  fun skipsYouTubeChannelImageHtmlScrapeWhenDisabled() = runTest {
    val dispatchersProvider = TestDispatchersProvider()
    val articleHtmlParser = ArticleHtmlParser()
    val youtubeFeedUrl =
      "https://www.youtube.com/feeds/videos.xml?channel_id=UC1234567890123456789012"
    val youtubeAtomXml =
      """
      <?xml version="1.0" encoding="UTF-8"?>
      <feed xmlns="http://www.w3.org/2005/Atom">
        <title>Test Channel</title>
        <author>
          <name>Test Channel</name>
          <uri>https://www.youtube.com/channel/UC1234567890123456789012</uri>
        </author>
        <entry>
          <title>Video 1</title>
          <link rel="alternate" href="https://www.youtube.com/watch?v=dQw4w9WgXcQ"/>
          <published>2026-12-24T12:00:00Z</published>
          <content type="html">Description</content>
        </entry>
      </feed>
      """
        .trimIndent()
    val requestedUrls = mutableListOf<String>()
    val httpClient =
      HttpClient(MockEngine) {
        engine {
          dispatcher = dispatchersProvider.io
          addHandler { request ->
            requestedUrls += request.url.toString()
            respond(
              content = ByteReadChannel(youtubeAtomXml.toByteArray()),
              headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Atom.toString()),
            )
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

    val result = fetcher.fetch(url = youtubeFeedUrl, fetchYouTubeChannelImage = false)

    assertTrue(result is FeedFetchResult.Success)
    assertEquals(listOf(youtubeFeedUrl), requestedUrls)
  }

  @Test
  fun boundsMultiHopFetchWithOverallRequestTimeoutReturningError() = runTest {
    val dispatchersProvider = TestDispatchersProvider()
    val articleHtmlParser = ArticleHtmlParser()
    var hop = 0
    val httpClient =
      HttpClient(MockEngine) {
        engine {
          dispatcher = dispatchersProvider.io
          addHandler {
            hop += 1
            delay(80)
            respond(
              content = ByteReadChannel(""),
              status = HttpStatusCode.Found,
              headers = headersOf(HttpHeaders.Location, "https://example.com/feed-$hop.xml"),
            )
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

    val result = fetcher.fetch(url = feedUrl, requestTimeoutMillis = 120L)

    assertTrue(result is FeedFetchResult.Error)
    assertTrue(result.exception is HttpRequestTimeoutException)
  }

  @Test
  fun fetchResolvesYouTubePlaylistUrlAndKeepsPlaylistMetadataWithChannelAvatar() = runTest {
    val playlistId = "PLF-HhhjMki5n3PF6xpvR7-wH_-P-FpLqk"
    val playlistPageUrl = "https://www.youtube.com/playlist?list=$playlistId"
    val playlistFeedUrl = "https://www.youtube.com/feeds/videos.xml?playlist_id=$playlistId"
    val channelUrl = "https://www.youtube.com/channel/UC415bOPUcGSamy543abLmRA"
    val channelAvatarUrl = "https://yt3.googleusercontent.com/cleo-avatar.jpg"
    val playlistAtomXml =
      """<?xml version="1.0" encoding="UTF-8"?>
      <feed xmlns:yt="http://www.youtube.com/xml/schemas/2015" xmlns:media="http://search.yahoo.com/mrss/" xmlns="http://www.w3.org/2005/Atom">
        <link rel="self" href="http://www.youtube.com/feeds/videos.xml?playlist_id=$playlistId"/>
        <id>yt:playlist:$playlistId</id>
        <yt:playlistId>$playlistId</yt:playlistId>
        <yt:channelId>UC415bOPUcGSamy543abLmRA</yt:channelId>
        <title>HUGE* If True</title>
        <author>
          <name>Cleo Abram</name>
          <uri>$channelUrl</uri>
        </author>
        <entry>
          <id>yt:video:mcLOZrgNmsw</id>
          <title>They Found Something on the Ocean Floor</title>
          <link rel="alternate" href="https://www.youtube.com/watch?v=mcLOZrgNmsw"/>
          <published>2026-12-28T12:45:14+00:00</published>
        </entry>
      </feed>
      """
        .trimIndent()

    val requestedUrls = mutableListOf<String>()
    val dispatchersProvider = TestDispatchersProvider()
    val articleHtmlParser = ArticleHtmlParser()
    val httpClient =
      HttpClient(MockEngine) {
        engine {
          dispatcher = dispatchersProvider.io
          addHandler { request ->
            val requestUrl = request.url.toString()
            requestedUrls.add(requestUrl)
            when (requestUrl) {
              playlistFeedUrl ->
                respond(
                  content = ByteReadChannel(playlistAtomXml.toByteArray()),
                  status = HttpStatusCode.OK,
                  headers =
                    headersOf(HttpHeaders.ContentType, ContentType.Application.Xml.toString()),
                )
              channelUrl ->
                respond(
                  content =
                    ByteReadChannel(
                      """<html><head><meta property="og:image" content="$channelAvatarUrl"></head></html>"""
                        .toByteArray()
                    ),
                  status = HttpStatusCode.OK,
                  headers = headersOf(HttpHeaders.ContentType, ContentType.Text.Html.toString()),
                )
              else -> respond(content = "", status = HttpStatusCode.NotFound)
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

    val result = fetcher.fetch(playlistPageUrl)

    assertTrue(result is FeedFetchResult.Success)
    assertEquals("HUGE* If True", result.feedPayload.name)
    assertEquals(playlistFeedUrl, result.feedPayload.link)
    assertEquals(playlistPageUrl, result.feedPayload.homepageLink)
    assertEquals(channelAvatarUrl, result.feedPayload.icon)
    assertEquals(channelAvatarUrl, result.feedPayload.coverArtUrl)
    assertEquals(listOf(playlistFeedUrl, channelUrl), requestedUrls)
    assertEquals(
      listOf("They Found Something on the Ocean Floor"),
      result.feedPayload.posts.toList().map { it.title },
    )
  }

  @Test
  fun fetchDoesNotFallBackToChannelFeedWhenRegularYouTubePlaylistReturnsNotFound() = runTest {
    val playlistId = "PLF-HhhjMki5n3PF6xpvR7-wH_-P-FpLqk"
    val playlistPageUrl = "https://www.youtube.com/playlist?list=$playlistId"
    val playlistFeedUrl = "https://www.youtube.com/feeds/videos.xml?playlist_id=$playlistId"
    val requestedUrls = mutableListOf<String>()
    val dispatchersProvider = TestDispatchersProvider()
    val articleHtmlParser = ArticleHtmlParser()
    val httpClient =
      HttpClient(MockEngine) {
        engine {
          dispatcher = dispatchersProvider.io
          addHandler { request ->
            requestedUrls.add(request.url.toString())
            respond(content = "", status = HttpStatusCode.NotFound)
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

    val result = fetcher.fetch(playlistPageUrl)

    assertTrue(result is FeedFetchResult.HttpStatusError)
    assertEquals(HttpStatusCode.NotFound, result.statusCode)
    assertEquals(listOf(playlistFeedUrl), requestedUrls)
  }

  @Test
  fun fetchRetriesTransientServiceUnavailableAndSucceeds() = runTest {
    val observedUserAgents = mutableListOf<String?>()
    val dispatchersProvider = TestDispatchersProvider()
    val articleHtmlParser = ArticleHtmlParser()
    val httpClient =
      HttpClient(MockEngine) {
        install(UserAgent) { agent = "Twine/2.0.0" }
        engine {
          dispatcher = dispatchersProvider.io
          addHandler { request ->
            observedUserAgents += request.headers[HttpHeaders.UserAgent]
            if (observedUserAgents.size < 3) {
              respond(content = "", status = HttpStatusCode.ServiceUnavailable)
            } else {
              respond(
                content = ByteReadChannel(rssXmlContent.toByteArray()),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Rss.toString()),
              )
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

    val result = fetcher.fetch(feedUrl)

    assertTrue(result is FeedFetchResult.Success)
    assertEquals("Feed title", result.feedPayload.name)
    assertEquals(listOf<String?>("Twine/2.0.0", "Twine/2.0.0", "Twine/2.0.0"), observedUserAgents)
  }

  @Test
  fun fetchReturnsServiceUnavailableAfterExhaustingRetries() = runTest {
    var requestCount = 0
    val dispatchersProvider = TestDispatchersProvider()
    val articleHtmlParser = ArticleHtmlParser()
    val httpClient =
      HttpClient(MockEngine) {
        engine {
          dispatcher = dispatchersProvider.io
          addHandler {
            requestCount++
            respond(content = "", status = HttpStatusCode.ServiceUnavailable)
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

    val result = fetcher.fetch(feedUrl)

    assertEquals(3, requestCount)
    assertEquals(
      FeedFetchResult.HttpStatusError(HttpStatusCode.ServiceUnavailable, retryAfterSeconds = null),
      result,
    )
  }

  @Test
  fun fetchDoesNotRetryServiceUnavailableWhenRetryAfterHeaderIsPresent() = runTest {
    var requestCount = 0
    val dispatchersProvider = TestDispatchersProvider()
    val articleHtmlParser = ArticleHtmlParser()
    val httpClient =
      HttpClient(MockEngine) {
        engine {
          dispatcher = dispatchersProvider.io
          addHandler {
            requestCount++
            respond(
              content = "",
              status = HttpStatusCode.ServiceUnavailable,
              headers = headersOf(HttpHeaders.RetryAfter, "60"),
            )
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

    val result = fetcher.fetch(feedUrl)

    assertEquals(1, requestCount)
    assertEquals(
      FeedFetchResult.HttpStatusError(HttpStatusCode.ServiceUnavailable, retryAfterSeconds = 60L),
      result,
    )
  }

  @Test
  fun fetchRetriesServiceUnavailableOnlyOnRedirectTargetHop() = runTest {
    val originalUrl = "https://example.com/old.xml"
    val targetUrl = "https://example.com/new.xml"
    val requestedUrls = mutableListOf<String>()
    val dispatchersProvider = TestDispatchersProvider()
    val articleHtmlParser = ArticleHtmlParser()
    val httpClient =
      HttpClient(MockEngine) {
        followRedirects = false
        engine {
          dispatcher = dispatchersProvider.io
          addHandler { request ->
            val currentUrl = request.url.toString()
            requestedUrls += currentUrl
            if (currentUrl == originalUrl) {
              respond(
                content = "",
                status = HttpStatusCode.MovedPermanently,
                headers = headersOf(HttpHeaders.Location, targetUrl),
              )
            } else {
              respond(content = "", status = HttpStatusCode.ServiceUnavailable)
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

    val result = fetcher.fetch(originalUrl)

    assertEquals(
      FeedFetchResult.HttpStatusError(HttpStatusCode.ServiceUnavailable, retryAfterSeconds = null),
      result,
    )
    assertEquals(listOf(originalUrl, targetUrl, targetUrl, targetUrl), requestedUrls)
  }
}
