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

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.parseSource
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.network.FullArticleFetcher
import dev.sasikanth.rss.reader.core.network.FullArticleUnavailableException
import dev.sasikanth.rss.reader.core.network.parser.json.JsonFeedParser
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser.Companion.ATOM_MEDIA_TYPE
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser.Companion.ATTR_HREF
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser.Companion.ATTR_TYPE
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser.Companion.RSS_MEDIA_TYPE
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser.Companion.TAG_LINK
import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.UserAgent
import io.ktor.client.plugins.pluginOrNull
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.headers
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.BadContentTypeFormatException
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.http.isRelativePath
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.asSource
import io.ktor.utils.io.readBuffer
import korlibs.io.lang.Charset
import korlibs.io.lang.Charsets
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapMerge
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.Buffer
import kotlinx.io.Source
import kotlinx.io.readByteArray
import me.tatarka.inject.annotations.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@Inject
class FeedFetcher(
  private val httpClient: HttpClient,
  private val xmlFeedParser: XmlFeedParser,
  private val jsonFeedParser: JsonFeedParser,
  private val fullArticleFetcher: FullArticleFetcher,
  private val feedUrlResolver: FeedUrlResolver,
  private val dispatchersProvider: DispatchersProvider,
) {

  private val networkDispatcher = dispatchersProvider.io.limitedParallelism(6)

  private val browserFallbackHttpClient by lazy {
    httpClient.config {
      followRedirects = false

      install(UserAgent) { agent = FullArticleFetcher.BROWSER_USER_AGENT }
    }
  }

  companion object {
    private const val MAX_REDIRECTS_ALLOWED = 5
    private const val FULL_CONTENT_CONCURRENCY = 3
    private const val SNIFF_PREFIX_BYTES = 512

    private const val FEED_ACCEPT_HEADER =
      "text/html,application/xhtml+xml,application/xml;q=0.9,application/rss+xml,application/atom+xml,application/json;q=0.8,*/*;q=0.5"
    private const val BROWSER_ACCEPT_HEADER =
      "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
    private const val BROWSER_ACCEPT_LANGUAGE = "en-US,en;q=0.9"
    private val BLOCKED_STATUS_CODES = setOf(HttpStatusCode.Forbidden, HttpStatusCode.NotAcceptable)

    private val XHTML_CONTENT_TYPE = ContentType("application", "xhtml+xml")
    private val XML_SNIFF_PREFIXES = listOf("<?xml", "<rss", "<feed", "<rdf:RDF")
  }

  private fun ContentType.isXml() = contentSubtype.endsWith("xml", ignoreCase = true)

  suspend fun fetch(
    url: String,
    fetchFullContent: Boolean = false,
    etag: String? = null,
    lastModified: String? = null,
    requestTimeoutMillis: Long? = null,
    fetchYouTubeChannelImage: Boolean = true,
  ): FeedFetchResult {
    return withContext(networkDispatcher) {
      val block: suspend () -> FeedFetchResult = {
        val resolvedUrl = feedUrlResolver.resolve(url, requestTimeoutMillis)
        val result =
          fetch(
            url = resolvedUrl,
            fetchFullContent = fetchFullContent,
            redirectCount = 0,
            etag = etag,
            lastModified = lastModified,
            requestTimeoutMillis = requestTimeoutMillis,
            fetchYouTubeChannelImage = fetchYouTubeChannelImage,
          )
        val fallbackUrl = FeedUrlResolver.youTubeChannelFallbackUrl(resolvedUrl)
        if (fallbackUrl != null) {
          fallbackYouTubeUploadsFeedIfNeeded(
            result = result,
            fallbackUrl = fallbackUrl,
            fetchFullContent = fetchFullContent,
            requestTimeoutMillis = requestTimeoutMillis,
            fetchYouTubeChannelImage = fetchYouTubeChannelImage,
          )
        } else {
          result
        }
      }

      if (requestTimeoutMillis != null) {
        withTimeoutOrNull(requestTimeoutMillis) { block() }
          ?: FeedFetchResult.Error(HttpRequestTimeoutException(url, requestTimeoutMillis))
      } else {
        block()
      }
    }
  }

  private suspend fun fallbackYouTubeUploadsFeedIfNeeded(
    result: FeedFetchResult,
    fallbackUrl: String,
    fetchFullContent: Boolean,
    requestTimeoutMillis: Long?,
    fetchYouTubeChannelImage: Boolean,
  ): FeedFetchResult {
    return when (result) {
      is FeedFetchResult.HttpStatusError -> {
        if (result.statusCode == HttpStatusCode.NotFound) {
          fetch(
            url = fallbackUrl,
            fetchFullContent = fetchFullContent,
            redirectCount = 0,
            requestTimeoutMillis = requestTimeoutMillis,
            fetchYouTubeChannelImage = fetchYouTubeChannelImage,
          )
        } else {
          result
        }
      }
      is FeedFetchResult.Success -> {
        val posts = result.feedPayload.posts.toList()
        if (posts.isNotEmpty()) {
          result.copy(feedPayload = result.feedPayload.copy(posts = posts.asFlow()))
        } else {
          val fallbackResult =
            fetch(
              url = fallbackUrl,
              fetchFullContent = fetchFullContent,
              redirectCount = 0,
              requestTimeoutMillis = requestTimeoutMillis,
              fetchYouTubeChannelImage = fetchYouTubeChannelImage,
            )
          if (fallbackResult is FeedFetchResult.Success) {
            fallbackResult
          } else {
            result.copy(feedPayload = result.feedPayload.copy(posts = emptyFlow()))
          }
        }
      }
      else -> result
    }
  }

  private suspend fun fetch(
    url: String,
    fetchFullContent: Boolean,
    redirectCount: Int,
    etag: String? = null,
    lastModified: String? = null,
    requestTimeoutMillis: Long? = null,
    fetchYouTubeChannelImage: Boolean = true,
  ): FeedFetchResult {
    if (redirectCount >= MAX_REDIRECTS_ALLOWED) {
      return FeedFetchResult.TooManyRedirects
    }

    return try {
      val transformedUrl = buildFeedUrl(url)
      val response =
        fetchResponse(
          url = transformedUrl.toString(),
          etag = etag,
          lastModified = lastModified,
          requestTimeoutMillis = requestTimeoutMillis,
        )

      when (response.status) {
        HttpStatusCode.OK -> {
          parseContent(
            response = response,
            url = transformedUrl.toString(),
            fetchFullContent = fetchFullContent,
            redirectCount = redirectCount,
            requestTimeoutMillis = requestTimeoutMillis,
            fetchYouTubeChannelImage = fetchYouTubeChannelImage,
          )
        }
        HttpStatusCode.NotModified -> {
          FeedFetchResult.NotModified(
            etag = response.headers[HttpHeaders.ETag]?.takeIf { it.isNotBlank() },
            lastModified = response.headers[HttpHeaders.LastModified]?.takeIf { it.isNotBlank() },
          )
        }
        HttpStatusCode.MultipleChoices,
        HttpStatusCode.MovedPermanently,
        HttpStatusCode.Found,
        HttpStatusCode.SeeOther,
        HttpStatusCode.TemporaryRedirect,
        HttpStatusCode.PermanentRedirect -> {
          handleHttpRedirect(
            response = response,
            url = transformedUrl,
            fetchFullContent = fetchFullContent,
            redirectCount = redirectCount,
            etag = etag,
            lastModified = lastModified,
            requestTimeoutMillis = requestTimeoutMillis,
            fetchYouTubeChannelImage = fetchYouTubeChannelImage,
          )
        }
        else -> {
          FeedFetchResult.HttpStatusError(statusCode = response.status)
        }
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      FeedFetchResult.Error(e)
    }
  }

  private suspend fun fetchResponse(
    url: String,
    etag: String?,
    lastModified: String?,
    requestTimeoutMillis: Long?,
  ): HttpResponse {
    val response =
      httpClient.get(url) {
        if (requestTimeoutMillis != null && httpClient.pluginOrNull(HttpTimeout) != null) {
          timeout {
            this.requestTimeoutMillis = requestTimeoutMillis
            this.connectTimeoutMillis = requestTimeoutMillis
            this.socketTimeoutMillis = requestTimeoutMillis
          }
        }
        headers {
          append(HttpHeaders.Accept, FEED_ACCEPT_HEADER)
          if (!etag.isNullOrBlank()) {
            append(HttpHeaders.IfNoneMatch, etag)
          }
          if (!lastModified.isNullOrBlank()) {
            append(HttpHeaders.IfModifiedSince, lastModified)
          }
        }
      }
    if (response.status !in BLOCKED_STATUS_CODES) {
      return response
    }

    return browserFallbackHttpClient.get(url) {
      if (
        requestTimeoutMillis != null && browserFallbackHttpClient.pluginOrNull(HttpTimeout) != null
      ) {
        timeout {
          this.requestTimeoutMillis = requestTimeoutMillis
          this.connectTimeoutMillis = requestTimeoutMillis
          this.socketTimeoutMillis = requestTimeoutMillis
        }
      }
      headers {
        append(HttpHeaders.Accept, BROWSER_ACCEPT_HEADER)
        append(HttpHeaders.AcceptLanguage, BROWSER_ACCEPT_LANGUAGE)
        if (!etag.isNullOrBlank()) {
          append(HttpHeaders.IfNoneMatch, etag)
        }
        if (!lastModified.isNullOrBlank()) {
          append(HttpHeaders.IfModifiedSince, lastModified)
        }
      }
    }
  }

  private fun buildFeedUrl(urlString: String): Url {
    val url = Url(urlString)

    return if (url.isRelativePath) {
      URLBuilder()
        .apply {
          host = urlString
          protocol = url.protocol
        }
        .build()
    } else {
      url
    }
  }

  private suspend fun parseContent(
    response: HttpResponse,
    url: String,
    fetchFullContent: Boolean,
    redirectCount: Int,
    requestTimeoutMillis: Long?,
    fetchYouTubeChannelImage: Boolean,
  ): FeedFetchResult {
    val contentType =
      try {
        response.contentType()?.withoutParameters()
      } catch (e: BadContentTypeFormatException) {
        // If Ktor fails to identify content type properly we assume the content type is XML and
        // move forward with trying to parse the content accordingly.
        ContentType.Text.Xml
      }

    val responseChannel = response.bodyAsChannel()
    when {
      contentType == ContentType.Text.Html || contentType == XHTML_CONTENT_TYPE -> {
        val feedUrl = fetchFeedLinkFromHtmlIfExists(responseChannel, url)

        if (feedUrl != url && !feedUrl.isNullOrBlank()) {
          return fetch(
            url = feedUrl,
            fetchFullContent = fetchFullContent,
            redirectCount = redirectCount + 1,
            requestTimeoutMillis = requestTimeoutMillis,
            fetchYouTubeChannelImage = fetchYouTubeChannelImage,
          )
        }
      }

      // Feeds are served under a long tail of XML content types, like `application/x-rss+xml`,
      // and there are rare scenarios where a feed doesn't have any content-type at all. In both
      // cases we default to trying to parse them as XML and if it fails, it fails.
      contentType == null || contentType.isXml() -> {
        return parseXmlFeed(
          response = response,
          content = responseChannel,
          url = url,
          fetchFullContent = fetchFullContent,
          fetchYouTubeChannelImage = fetchYouTubeChannelImage,
        )
      }
      contentType == ContentType.Application.Json -> {
        return parseJsonFeed(
          response = response,
          content = responseChannel.readBuffer(),
          url = url,
          fetchFullContent = fetchFullContent,
        )
      }
      contentType == ContentType.Text.Plain -> {
        val bytes = responseChannel.readBuffer().readByteArray()
        val charset = resolveCharset(response)
        val prefix = decodeSniffPrefix(bytes, charset)

        when {
          XML_SNIFF_PREFIXES.any { prefix.startsWith(it, ignoreCase = true) } -> {
            return parseXmlFeed(
              response = response,
              content = ByteReadChannel(bytes),
              url = url,
              fetchFullContent = fetchFullContent,
              fetchYouTubeChannelImage = fetchYouTubeChannelImage,
            )
          }
          prefix.startsWith("{") -> {
            val buffer = Buffer().apply { write(bytes) }
            return parseJsonFeed(
              response = response,
              content = buffer,
              url = url,
              fetchFullContent = fetchFullContent,
            )
          }
        }
      }
    }

    throw UnsupportedOperationException("Unsupported content type: $contentType")
  }

  private fun resolveCharset(response: HttpResponse): Charset {
    val responseCharset =
      try {
        response.contentType()?.parameter("charset")
      } catch (e: BadContentTypeFormatException) {
        Charsets.UTF8.name
      }
    return Charset.forName(responseCharset ?: Charsets.UTF8.name)
  }

  private fun decodeSniffPrefix(bytes: ByteArray, charset: Charset): String {
    val length = minOf(bytes.size, SNIFF_PREFIX_BYTES)
    return buildString { charset.decode(this, bytes, 0, length) }.removePrefix("\uFEFF").trimStart()
  }

  private suspend fun parseXmlFeed(
    response: HttpResponse,
    content: ByteReadChannel,
    url: String,
    fetchFullContent: Boolean,
    fetchYouTubeChannelImage: Boolean,
  ): FeedFetchResult {
    val charset = resolveCharset(response)
    var feedPayload =
      xmlFeedParser.parse(
        feedUrl = url,
        content = content,
        charset = charset,
        fetchYouTubeChannelImage = fetchYouTubeChannelImage,
      )

    if (fetchFullContent) {
      feedPayload = fetchFullContentForPosts(feedPayload)
    }

    return FeedFetchResult.Success(
      feedPayload = feedPayload,
      etag = response.headers[HttpHeaders.ETag]?.takeIf { it.isNotBlank() },
      lastModified = response.headers[HttpHeaders.LastModified]?.takeIf { it.isNotBlank() },
    )
  }

  private suspend fun parseJsonFeed(
    response: HttpResponse,
    content: Source,
    url: String,
    fetchFullContent: Boolean,
  ): FeedFetchResult {
    var feedPayload = jsonFeedParser.parse(content = content, feedUrl = url)

    if (fetchFullContent) {
      feedPayload = fetchFullContentForPosts(feedPayload)
    }

    return FeedFetchResult.Success(
      feedPayload = feedPayload,
      etag = response.headers[HttpHeaders.ETag]?.takeIf { it.isNotBlank() },
      lastModified = response.headers[HttpHeaders.LastModified]?.takeIf { it.isNotBlank() },
    )
  }

  private fun fetchFullContentForPosts(feedPayload: FeedPayload): FeedPayload {
    val postsWithFullContent =
      feedPayload.posts.flatMapMerge(concurrency = FULL_CONTENT_CONCURRENCY) { post ->
        flow {
          val shouldFetchFullContent =
            post.link.isNotBlank() &&
              post.audioUrl.isNullOrBlank() &&
              UrlUtils.videoProviderName(post.link) == null
          val fetchResult =
            if (shouldFetchFullContent) {
              fullArticleFetcher.fetch(post.link)
            } else {
              null
            }
          emit(
            post.copy(
              fullContent = fetchResult?.getOrNull(),
              fullContentUnavailable =
                fetchResult?.exceptionOrNull() is FullArticleUnavailableException,
            )
          )
        }
      }

    return feedPayload.copy(posts = postsWithFullContent)
  }

  private suspend fun handleHttpRedirect(
    response: HttpResponse,
    url: Url,
    fetchFullContent: Boolean,
    redirectCount: Int,
    etag: String?,
    lastModified: String?,
    requestTimeoutMillis: Long?,
    fetchYouTubeChannelImage: Boolean,
  ): FeedFetchResult {
    val headerLocation = response.headers["Location"]
    val redirectToUrl =
      UrlUtils.safeUrl(
        host = url.host,
        url = headerLocation,
        user = url.user,
        password = url.password,
      )

    if (redirectToUrl == url.toString() || redirectToUrl.isNullOrBlank()) {
      return FeedFetchResult.Error(Exception("Failed to fetch the feed"))
    }

    return fetch(
      url = redirectToUrl,
      fetchFullContent = fetchFullContent,
      redirectCount = redirectCount + 1,
      etag = etag,
      lastModified = lastModified,
      requestTimeoutMillis = requestTimeoutMillis,
      fetchYouTubeChannelImage = fetchYouTubeChannelImage,
    )
  }

  private fun fetchFeedLinkFromHtmlIfExists(
    htmlContent: ByteReadChannel,
    originalUrl: String,
  ): String? {
    val document =
      try {
        Ksoup.parseSource(htmlContent.asSource())
      } catch (t: Throwable) {
        return null
      }

    val linkElement =
      document.getElementsByTag(TAG_LINK).firstOrNull {
        val linkType = it.attr(ATTR_TYPE)
        linkType == RSS_MEDIA_TYPE || linkType == ATOM_MEDIA_TYPE
      } ?: return null
    val link = linkElement.attr(ATTR_HREF)
    val host = UrlUtils.extractHost(originalUrl)

    return UrlUtils.safeUrl(host, link)
  }
}
