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

import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.pluginOrNull
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import me.tatarka.inject.annotations.Inject

/**
 * Handles the sources where feed auto discovery cannot work: Mastodon handles are not URLs, and
 * YouTube channel, playlist, video, and handle pages do not expose their feed cleanly via HTML.
 */
@Inject
class FeedUrlResolver(private val httpClient: HttpClient) {

  companion object {
    private const val YOUTUBE_OEMBED_URL = "https://www.youtube.com/oembed"

    private const val CHANNEL_ID_PREFIX = "UC"

    private const val UPLOADS_PLAYLIST_PREFIX = "UULF"

    private val mastodonHandleRegex =
      Regex("^@([A-Za-z0-9_.\\-]+)@([A-Za-z0-9.\\-]+\\.[A-Za-z]{2,})$")

    private val youtubeChannelIdRegex =
      Regex(
        "^(?:https?://)?(?:(?:www|m|music)\\.)?youtube\\.com/channel/(UC[\\w\\-]{22})(?:[/?#].*)?$",
        RegexOption.IGNORE_CASE,
      )

    private val youtubeHandleRegex =
      Regex(
        "^(?:https?://)?(?:(?:www|m|music)\\.)?youtube\\.com/(@[A-Za-z0-9_.\\-]+)(?:[/?#].*)?$",
        RegexOption.IGNORE_CASE,
      )

    private val channelIdPagePatterns =
      listOf(
        Regex("channel_id=(UC[\\w\\-]{22})"),
        Regex("\"externalId\":\"(UC[\\w\\-]{22})\""),
        Regex("\"channelId\":\"(UC[\\w\\-]{22})\""),
      )

    fun youTubeChannelFallbackUrl(feedUrl: String): String? {
      val playlistId = UrlUtils.youTubePlaylistFeedId(feedUrl) ?: return null
      if (!UrlUtils.isYouTubeUploadsPlaylistId(playlistId)) return null
      val channelId = CHANNEL_ID_PREFIX + playlistId.drop(UPLOADS_PLAYLIST_PREFIX.length)

      return "https://www.youtube.com/feeds/videos.xml?channel_id=${channelId.encodeURLParameter()}"
    }
  }

  private val redirectFollowingHttpClient by lazy { httpClient.config { followRedirects = true } }

  suspend fun resolve(input: String, requestTimeoutMillis: Long? = null): String {
    val url = input.trim()
    if (url.isBlank()) return input

    return resolveMastodonHandle(url)
      ?: resolveYouTubeChannel(url)
      ?: resolveYouTubePlaylist(url)
      ?: resolveYouTubeHandle(url, requestTimeoutMillis)
      ?: resolveYouTubeVideo(url, requestTimeoutMillis)
      ?: url
  }

  private fun resolveMastodonHandle(url: String): String? {
    val (user, instance) = mastodonHandleRegex.find(url)?.destructured ?: return null

    return "https://$instance/@$user.rss"
  }

  private fun resolveYouTubeChannel(url: String): String? {
    val channelId = youtubeChannelIdRegex.find(url)?.groupValues?.getOrNull(1) ?: return null

    return youTubeChannelFeed(channelId)
  }

  private fun resolveYouTubePlaylist(url: String): String? {
    val playlistId = UrlUtils.youTubePlaylistId(url) ?: return null

    return youTubePlaylistFeed(playlistId)
  }

  /** Handle URLs do not carry the channel id, so it has to be read off the channel page. */
  private suspend fun resolveYouTubeHandle(url: String, requestTimeoutMillis: Long?): String? {
    val handle = youtubeHandleRegex.find(url)?.groupValues?.getOrNull(1) ?: return null

    val channelId =
      try {
        val response =
          redirectFollowingHttpClient.get("https://www.youtube.com/$handle") {
            if (
              requestTimeoutMillis != null &&
                redirectFollowingHttpClient.pluginOrNull(HttpTimeout) != null
            ) {
              timeout {
                this.requestTimeoutMillis = requestTimeoutMillis
                this.connectTimeoutMillis = requestTimeoutMillis
                this.socketTimeoutMillis = requestTimeoutMillis
              }
            }
          }

        if (response.status != HttpStatusCode.OK) return null
        extractChannelId(response.bodyAsText())
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        null
      } ?: return null

    return youTubeChannelFeed(channelId)
  }

  private fun extractChannelId(pageHtml: String): String? {
    return channelIdPagePatterns.firstNotNullOfOrNull { pattern ->
      pattern.find(pageHtml)?.groupValues?.getOrNull(1)
    }
  }

  private suspend fun resolveYouTubeVideo(url: String, requestTimeoutMillis: Long?): String? {
    if (UrlUtils.youTubeVideoId(url) == null) return null

    val authorUrl =
      try {
        val response =
          redirectFollowingHttpClient.get(YOUTUBE_OEMBED_URL) {
            if (
              requestTimeoutMillis != null &&
                redirectFollowingHttpClient.pluginOrNull(HttpTimeout) != null
            ) {
              timeout {
                this.requestTimeoutMillis = requestTimeoutMillis
                this.connectTimeoutMillis = requestTimeoutMillis
                this.socketTimeoutMillis = requestTimeoutMillis
              }
            }
            parameter("url", url)
            parameter("format", "json")
          }

        if (response.status != HttpStatusCode.OK) return null
        response.body<YouTubeOEmbed>().authorUrl
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        null
      } ?: return null

    val channelId = youtubeChannelIdRegex.find(authorUrl)?.groupValues?.getOrNull(1)

    return if (channelId != null) youTubeChannelFeed(channelId)
    else resolveYouTubeHandle(authorUrl, requestTimeoutMillis) ?: authorUrl
  }

  /** UULF is the channel's long form uploads playlist, which leaves Shorts out of the feed. */
  private fun youTubeChannelFeed(channelId: String): String {
    val uploadsPlaylistId = UPLOADS_PLAYLIST_PREFIX + channelId.removePrefix(CHANNEL_ID_PREFIX)

    return youTubePlaylistFeed(uploadsPlaylistId)
  }

  private fun youTubePlaylistFeed(playlistId: String): String {
    return "https://www.youtube.com/feeds/videos.xml" +
      "?playlist_id=${playlistId.encodeURLParameter()}"
  }
}

@Serializable
private data class YouTubeOEmbed(@SerialName("author_url") val authorUrl: String? = null)
