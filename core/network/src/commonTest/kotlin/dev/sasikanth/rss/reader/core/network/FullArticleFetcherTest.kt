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

import dev.sasikanth.rss.reader.core.model.local.ServiceType
import dev.sasikanth.rss.reader.core.model.local.User
import dev.sasikanth.rss.reader.core.network.miniflux.MinifluxSource
import dev.sasikanth.rss.reader.core.network.utils.TestDispatchersProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.resources.Resources
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.core.toByteArray
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class FullArticleFetcherTest {

  private fun fetcherRespondingWith(
    body: String,
    headers: Headers = headersOf(HttpHeaders.ContentType, ContentType.Text.Html.toString()),
    status: HttpStatusCode = HttpStatusCode.OK,
    user: User? = null,
    onRequest: () -> Unit = {},
  ): FullArticleFetcher {
    val dispatchersProvider = TestDispatchersProvider()
    val httpClient =
      HttpClient(MockEngine) {
        install(Resources)
        engine {
          dispatcher = dispatchersProvider.io
          addHandler {
            onRequest()
            respond(
              content = ByteReadChannel(body.toByteArray()),
              status = status,
              headers = headers,
            )
          }
        }
      }
    val userProvider: suspend () -> User? = { user }

    return FullArticleFetcher(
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
  }

  @Test
  fun fetchWithFragmentExtractsMatchingContainerElement() = runTest {
    val html =
      """
      <!DOCTYPE html>
      <html>
        <head><title>Releases</title></head>
        <body>
          <nav id="table-of-contents"><h2>Table of contents</h2></nav>
          <main id="releases">
            <article id="2026111300">
              <h3><a href="#2026111300">2026111300</a></h3>
              <p>Tags:</p>
              <ul><li>Latest release changes</li></ul>
            </article>
            <article id="2026110800">
              <h3><a href="#2026110800">2026110800</a></h3>
              <p>Older release changes</p>
            </article>
          </main>
        </body>
      </html>
      """
        .trimIndent()

    val result = fetcherRespondingWith(html).fetch("https://example.com/releases#2026111300")
    val body = result.getOrThrow()

    assertTrue(body.contains("Latest release changes"))
    assertFalse(body.contains("Table of contents"))
    assertFalse(body.contains("Older release changes"))
  }

  @Test
  fun fetchWithFragmentExtractsHeadingSectionUntilNextSameLevelHeading() = runTest {
    val html =
      """
      <!DOCTYPE html>
      <html>
        <body>
          <h1>Changelog</h1>
          <h2 id="v2">Version 2</h2>
          <p>Version 2 summary</p>
          <h3>Details</h3>
          <ul><li>Item A</li></ul>
          <h2 id="v1">Version 1</h2>
          <p>Version 1 summary</p>
        </body>
      </html>
      """
        .trimIndent()

    val result = fetcherRespondingWith(html).fetch("https://example.com/changelog#v2")
    val body = result.getOrThrow()

    assertTrue(body.contains("Version 2"))
    assertTrue(body.contains("Version 2 summary"))
    assertTrue(body.contains("Item A"))
    assertFalse(body.contains("Version 1"))
    assertFalse(body.contains("Changelog"))
  }

  @Test
  fun fetchWithMissingFragmentFallsBackToFullCleanedDocument() = runTest {
    val html =
      """
      <!DOCTYPE html>
      <html>
        <body>
          <h1>Releases</h1>
          <p>Full page content</p>
        </body>
      </html>
      """
        .trimIndent()

    val result = fetcherRespondingWith(html).fetch("https://example.com/releases#missing")
    val body = result.getOrThrow()

    assertTrue(body.contains("Releases"))
    assertTrue(body.contains("Full page content"))
  }

  @Test
  fun fetchRejectsResponseWithOversizedContentLengthHeader() = runTest {
    val fetcher =
      fetcherRespondingWith(
        body = "<html><body><p>Small body</p></body></html>",
        headers =
          headersOf(
            HttpHeaders.ContentType to listOf(ContentType.Text.Html.toString()),
            HttpHeaders.ContentLength to
              listOf((FullArticleFetcher.MAX_CONTENT_SIZE + 1).toString()),
          ),
      )

    val result = fetcher.fetch("https://example.com/article")

    assertTrue(result.isFailure)
  }

  @Test
  fun fetchRejectsHeaderlessResponseExceedingMaxContentSize() = runTest {
    val oversizedHtml = "<p>" + "a".repeat(FullArticleFetcher.MAX_CONTENT_SIZE) + "</p>"
    val fetcher = fetcherRespondingWith(body = oversizedHtml)

    val result = fetcher.fetch("https://example.com/article")

    assertTrue(result.isFailure)
  }

  @Test
  fun fetchDecodesHeaderlessUtf8ResponseWithinMaxContentSize() = runTest {
    val html = "<html><body><p>Café — 日本語 🚀</p></body></html>"
    val fetcher = fetcherRespondingWith(body = html)

    val result = fetcher.fetch("https://example.com/article")
    val body = result.getOrThrow()

    assertTrue(body.contains("Café — 日本語 🚀"))
  }

  @Test
  fun fetchRejectsOversizedMinifluxEntryContent() = runTest {
    val oversizedContent = "<p>" + "a".repeat(FullArticleFetcher.MAX_CONTENT_SIZE) + "</p>"
    val payload = """{"content":"$oversizedContent","reading_time":1}"""
    val minifluxUser =
      User(
        id = "1",
        name = "Test",
        email = "test@example.com",
        avatarUrl = null,
        token = "token",
        refreshToken = "",
        serverUrl = "https://miniflux.example.com",
        lastSyncStatus = "",
        serviceType = ServiceType.MINIFLUX,
      )
    val fetcher =
      fetcherRespondingWith(
        body = payload,
        headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
        user = minifluxUser,
      )

    val result = fetcher.fetch("https://example.com/article", remoteId = "42")

    assertTrue(result.isFailure)
    assertIs<FullArticleUnavailableException>(result.exceptionOrNull())
  }

  @Test
  fun fetchMarksDirectMediaAndBlankUrlsUnavailableWithoutNetworkRequest() = runTest {
    var requestCount = 0
    val fetcher =
      fetcherRespondingWith(
        body = "<html><body><p>Should not be fetched</p></body></html>",
        onRequest = { requestCount++ },
      )

    listOf("", "   ", "https://cdn.example.com/ep1.mp3?token=abc", "https://cdn.example.com/v.mp4")
      .forEach { url ->
        val result = fetcher.fetch(url)
        assertIs<FullArticleUnavailableException>(result.exceptionOrNull())
      }

    assertEquals(0, requestCount)
  }

  @Test
  fun fetchMarksNonHtmlAndPermanentHttpErrorsAsUnavailable() = runTest {
    val nonHtmlResult =
      fetcherRespondingWith(
          body = "binary-audio",
          headers = headersOf(HttpHeaders.ContentType, "audio/mpeg"),
        )
        .fetch("https://example.com/episode")
    assertIs<FullArticleUnavailableException>(nonHtmlResult.exceptionOrNull())

    val notFoundResult =
      fetcherRespondingWith(body = "Not found", status = HttpStatusCode.NotFound)
        .fetch("https://example.com/missing")
    assertIs<FullArticleUnavailableException>(notFoundResult.exceptionOrNull())

    val forbiddenResult =
      fetcherRespondingWith(body = "Forbidden", status = HttpStatusCode.Forbidden)
        .fetch("https://example.com/paywalled")
    assertIs<FullArticleUnavailableException>(forbiddenResult.exceptionOrNull())

    val jsOnlyResult =
      fetcherRespondingWith(
          body =
            "<html><body><noscript>Please enable JavaScript to view this page.</noscript></body></html>"
        )
        .fetch("https://example.com/spa")
    assertIs<FullArticleUnavailableException>(jsOnlyResult.exceptionOrNull())

    val emptySpaResult =
      fetcherRespondingWith(
          body = "<html><body><div id=\"root\"></div><script>boot()</script></body></html>"
        )
        .fetch("https://example.com/empty-spa")
    assertIs<FullArticleUnavailableException>(emptySpaResult.exceptionOrNull())

    val angularSpaResult =
      fetcherRespondingWith(
          body =
            """
            <!doctype html>
            <html lang="en">
              <head><title>Google Bug Hunters</title></head>
              <body class="mat-app-background">
                <app-root></app-root>
                <script src="/static/app_bundle_prod.js" defer></script>
              </body>
            </html>
            """
              .trimIndent()
        )
        .fetch("https://bughunters.google.com/blog/example")
    assertIs<FullArticleUnavailableException>(angularSpaResult.exceptionOrNull())
  }

  @Test
  fun fetchTreatsServerAndRateLimitErrorsAsTransient() = runTest {
    val serverErrorResult =
      fetcherRespondingWith(body = "Internal Error", status = HttpStatusCode.InternalServerError)
        .fetch("https://example.com/transient")
    assertTrue(serverErrorResult.isFailure)
    assertFalse(serverErrorResult.exceptionOrNull() is FullArticleUnavailableException)

    val rateLimitedResult =
      fetcherRespondingWith(body = "Too Many Requests", status = HttpStatusCode.TooManyRequests)
        .fetch("https://example.com/rate-limited")
    assertTrue(rateLimitedResult.isFailure)
    assertFalse(rateLimitedResult.exceptionOrNull() is FullArticleUnavailableException)
  }
}
