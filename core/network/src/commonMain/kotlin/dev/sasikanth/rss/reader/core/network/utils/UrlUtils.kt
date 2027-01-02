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

package dev.sasikanth.rss.reader.core.network.utils

import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.set

object UrlUtils {

  private val unconstrainedImagePrefixes = listOf("https://imgs.xkcd.com/comics/")

  private val youtubeRegex =
    Regex(
      "(?:https?:)?(?://)?" +
        "(?:(?:www|m)\\.)?(?:youtube\\.com|youtu\\.be)" +
        "(?:/(?:[\\w\\-]+\\?v=|embed/|v/)?([\\w\\-]+)(?:\\S+)?)?"
    )

  private const val MAX_RES_THUMBNAIL = "maxresdefault.jpg"

  private const val HQ_THUMBNAIL = "hqdefault.jpg"

  private val ytImgThumbnailRegex =
    Regex(
      "^(https?://[\\w\\-]*\\.?ytimg\\.com/vi(?:_webp)?/[\\w\\-]{11}/)" +
        "((?:maxresdefault|hq720|sddefault|hqdefault|mqdefault|default)\\.jpg)",
      RegexOption.IGNORE_CASE,
    )

  private val absoluteUrlPattern = """^[a-zA-Z][a-zA-Z0-9\+\-\.]*:""".toRegex()

  private val youtubeVideoIdRegex =
    Regex(
      "^(?:https?:)?(?://)?(?:(?:www|m|music)\\.)?" +
        "(?:youtube(?:-nocookie)?\\.com/(?:watch\\?(?:[^&]*&)*v=|embed/|shorts/|live/|v/)" +
        "|youtu\\.be/)" +
        "([\\w\\-]{11})(?:[?&#/].*)?$",
      RegexOption.IGNORE_CASE,
    )

  private val youtubeVideoIdValueRegex = Regex("^[\\w\\-]{11}$")

  private val youtubePlaylistIdValueRegex = Regex("^[A-Za-z0-9_\\-]+$")

  private val youtubeUploadsPlaylistIdRegex = Regex("^UULF[\\w\\-]{22}$", RegexOption.IGNORE_CASE)

  private val youtubeDurationTimestampRegex =
    Regex("^(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?$", RegexOption.IGNORE_CASE)

  private val reservedYouTubeEmbedIds = setOf("videoseries", "live_stream")

  private val youtubeStandardHosts =
    setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com")

  private val youtubeNoCookieHosts =
    setOf("youtube-nocookie.com", "www.youtube-nocookie.com", "m.youtube-nocookie.com")

  private val vimeoVideoIdRegex =
    Regex(
      "^(?:https?:)?(?://)?(?:www\\.|player\\.)?vimeo\\.com/" +
        "(?:(?:channels/[^/]+/|groups/[^/]+/videos/|album/\\d+/video/|video/)?(\\d+))(?:[/?#].*)?$",
      RegexOption.IGNORE_CASE,
    )

  private val peerTubeRegex =
    Regex(
      "^(?:https?:)?(?://)?[^/]+/(?:videos/(?:watch|embed)/[A-Za-z0-9_-]+|w/[A-Za-z0-9]{6,})(?:[/?#].*)?$",
      RegexOption.IGNORE_CASE,
    )

  private val directVideoExtensions = listOf(".mp4", ".m4v", ".webm", ".mov", ".mkv", ".m3u8")

  private val directAudioExtensions =
    listOf(".mp3", ".m4a", ".aac", ".ogg", ".oga", ".opus", ".wav", ".flac", ".weba")

  fun isYouTubeLink(url: String): Boolean {
    return youtubeRegex.matches(url)
  }

  fun youTubeVideoId(url: String?): String? {
    if (url.isNullOrBlank()) return null
    val videoId = youtubeVideoIdRegex.find(url.trim())?.groupValues?.getOrNull(1) ?: return null
    return videoId.takeUnless { it.lowercase() in reservedYouTubeEmbedIds }
  }

  fun youTubePlaylistId(url: String?): String? {
    if (url.isNullOrBlank()) return null
    val trimmed = url.trim()
    val urlToParse =
      when {
        trimmed.startsWith("//") -> "https:$trimmed"
        trimmed.startsWith("http://", ignoreCase = true) ||
          trimmed.startsWith("https://", ignoreCase = true) -> trimmed
        else -> "https://$trimmed"
      }
    val parsed = runCatching { Url(urlToParse) }.getOrNull() ?: return null
    val host = parsed.host.lowercase()
    val segments = parsed.segments.filter { it.isNotEmpty() }
    val isPlaylistPage =
      host in youtubeStandardHosts &&
        segments.size == 1 &&
        segments[0].equals("playlist", ignoreCase = true)
    val isEmbedPlaylist =
      (host in youtubeStandardHosts || host in youtubeNoCookieHosts) &&
        segments.size == 2 &&
        segments[0].equals("embed", ignoreCase = true) &&
        segments[1].equals("videoseries", ignoreCase = true)
    if (!isPlaylistPage && !isEmbedPlaylist) return null

    return parsed.parameters["list"]?.trim()?.takeIf { youtubePlaylistIdValueRegex.matches(it) }
  }

  fun youTubePlaylistFeedId(feedUrl: String?): String? {
    if (feedUrl.isNullOrBlank()) return null
    val trimmed = feedUrl.trim()
    if (
      !trimmed.startsWith("http://", ignoreCase = true) &&
        !trimmed.startsWith("https://", ignoreCase = true)
    ) {
      return null
    }
    val parsed = runCatching { Url(trimmed) }.getOrNull() ?: return null
    if (parsed.host.lowercase() !in youtubeStandardHosts) return null
    val segments = parsed.segments.filter { it.isNotEmpty() }
    if (
      segments.size != 2 ||
        !segments[0].equals("feeds", ignoreCase = true) ||
        !segments[1].equals("videos.xml", ignoreCase = true)
    ) {
      return null
    }

    return parsed.parameters["playlist_id"]?.trim()?.takeIf {
      youtubePlaylistIdValueRegex.matches(it)
    }
  }

  fun isYouTubeUploadsPlaylistId(playlistId: String): Boolean {
    return youtubeUploadsPlaylistIdRegex.matches(playlistId)
  }

  fun youTubePlaylistUrl(playlistId: String): String {
    return URLBuilder("https://www.youtube.com/playlist")
      .apply { parameters.append("list", playlistId) }
      .buildString()
  }

  fun youTubeStartSeconds(url: String?): Long? {
    if (youTubeVideoId(url) == null) return null
    val trimmed = url?.trim().orEmpty()
    val urlToParse =
      when {
        trimmed.startsWith("//") -> "https:$trimmed"
        trimmed.startsWith("http://", ignoreCase = true) ||
          trimmed.startsWith("https://", ignoreCase = true) -> trimmed
        else -> "https://$trimmed"
      }
    val parsed = runCatching { Url(urlToParse) }.getOrNull() ?: return null
    return resolveYouTubeStartSeconds(parsed)
  }

  fun normalizeYouTubeEmbedUrl(url: String): String {
    val trimmed = url.trim()
    val urlToParse =
      when {
        trimmed.startsWith("//") -> "https:$trimmed"
        trimmed.startsWith("http://", ignoreCase = true) ||
          trimmed.startsWith("https://", ignoreCase = true) -> trimmed
        else -> return url
      }

    val parsed = runCatching { Url(urlToParse) }.getOrNull() ?: return url
    val host = parsed.host.lowercase()
    val isNoCookieHost = host in youtubeNoCookieHosts
    if (!isNoCookieHost && host !in youtubeStandardHosts) return url

    val segments = parsed.segments.filter { it.isNotEmpty() }
    val firstSegment = segments.firstOrNull()?.lowercase() ?: return url

    if ((firstSegment == "embed" || firstSegment == "v") && segments.size == 2) {
      val embedTarget = segments[1]
      if (embedTarget.equals("videoseries", ignoreCase = true)) {
        val list = parsed.parameters["list"]?.trim()?.takeIf { it.isNotEmpty() } ?: return url
        return youTubePlaylistUrl(list)
      }
      if (embedTarget.equals("live_stream", ignoreCase = true)) {
        val channel = parsed.parameters["channel"]?.trim()?.takeIf { it.isNotEmpty() } ?: return url
        return URLBuilder("https://www.youtube.com")
          .apply { pathSegments = listOf("channel", channel, "live") }
          .buildString()
      }
      if (youtubeVideoIdValueRegex.matches(embedTarget)) {
        return buildYouTubeWatchUrl(videoId = embedTarget, source = parsed)
      }
      return url
    }

    if (isNoCookieHost && firstSegment == "watch") {
      val videoId =
        parsed.parameters["v"]?.trim()?.takeIf { youtubeVideoIdValueRegex.matches(it) }
          ?: return url
      return buildYouTubeWatchUrl(videoId = videoId, source = parsed)
    }

    return url
  }

  private fun buildYouTubeWatchUrl(videoId: String, source: Url): String {
    val list = source.parameters["list"]?.trim()?.takeIf { it.isNotEmpty() }
    val timestamp = resolveYouTubeTimestamp(source)
    return URLBuilder("https://www.youtube.com/watch")
      .apply {
        parameters.append("v", videoId)
        list?.let { parameters.append("list", it) }
        timestamp?.let { parameters.append("t", it) }
      }
      .buildString()
  }

  private fun resolveYouTubeTimestamp(source: Url): String? {
    val rawT = source.parameters["t"]?.trim()
    if (!rawT.isNullOrEmpty()) {
      rawT
        .toLongOrNull()
        ?.takeIf { it > 0L }
        ?.let {
          return it.toString()
        }
      val totalSeconds = parseYouTubeDurationSeconds(rawT)
      if (totalSeconds != null && totalSeconds > 0L) {
        return rawT.lowercase()
      }
    }

    return source.parameters["start"]
      ?.trim()
      ?.toDoubleOrNull()
      ?.toLong()
      ?.takeIf { it > 0L }
      ?.toString()
  }

  private fun resolveYouTubeStartSeconds(source: Url): Long? {
    val rawT = source.parameters["t"]?.trim()
    if (!rawT.isNullOrEmpty()) {
      parseYouTubeTimestampSeconds(rawT)?.let {
        return it
      }
    }

    return source.parameters["start"]?.trim()?.toDoubleOrNull()?.toLong()?.takeIf { it > 0L }
  }

  private fun parseYouTubeTimestampSeconds(raw: String): Long? {
    raw
      .toLongOrNull()
      ?.takeIf { it > 0L }
      ?.let {
        return it
      }
    return parseYouTubeDurationSeconds(raw)?.takeIf { it > 0L }
  }

  private fun parseYouTubeDurationSeconds(raw: String): Long? {
    val match = youtubeDurationTimestampRegex.matchEntire(raw) ?: return null
    val hours = match.groupValues[1].toLongOrNull() ?: 0L
    val minutes = match.groupValues[2].toLongOrNull() ?: 0L
    val seconds = match.groupValues[3].toLongOrNull() ?: 0L
    val total = (hours * 3600L) + (minutes * 60L) + seconds
    return total.takeIf { it > 0L }
  }

  fun vimeoVideoId(url: String?): String? {
    if (url.isNullOrBlank()) return null
    return vimeoVideoIdRegex.find(url.trim())?.groupValues?.getOrNull(1)
  }

  fun isPeerTubeLink(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    return peerTubeRegex.matches(url.trim())
  }

  fun isDirectVideoUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val path = url.trim().substringBefore('?').substringBefore('#')
    return directVideoExtensions.any { path.endsWith(it, ignoreCase = true) }
  }

  fun isDirectAudioUrl(url: String?): Boolean {
    if (url.isNullOrBlank()) return false
    val path = url.trim().substringBefore('?').substringBefore('#')
    return directAudioExtensions.any { path.endsWith(it, ignoreCase = true) }
  }

  fun videoProviderName(url: String?): String? {
    if (url.isNullOrBlank()) return null
    return when {
      youTubeVideoId(url) != null -> "YouTube"
      vimeoVideoId(url) != null -> "Vimeo"
      isPeerTubeLink(url) -> "PeerTube"
      isDirectVideoUrl(url) -> "Video"
      else -> null
    }
  }

  fun isLowResFaviconUrl(url: String?): Boolean {
    val normalized = url?.trim()?.lowercase() ?: return true
    if (normalized.isEmpty()) return true
    return normalized.startsWith("data:") ||
      normalized.contains("icon.horse/icon/") ||
      normalized.contains("google.com/s2/favicons") ||
      normalized.contains("gstatic.com/favicon")
  }

  fun youTubeThumbnail(url: String?): String? {
    val videoId = youTubeVideoId(url) ?: return null
    return "https://i.ytimg.com/vi/$videoId/$MAX_RES_THUMBNAIL"
  }

  /** Feeds advertise the 480x360 4:3 thumbnail, which is letterboxed for 16:9 videos. */
  fun upgradeYouTubeThumbnail(url: String?): String? {
    if (url.isNullOrBlank()) return null
    val (prefix, variant) = ytImgThumbnailRegex.find(url)?.destructured ?: return url

    return if (variant == MAX_RES_THUMBNAIL) url else prefix + MAX_RES_THUMBNAIL
  }

  fun youTubeThumbnailFallback(url: String?): String? {
    if (url.isNullOrBlank()) return null
    val (prefix, variant) = ytImgThumbnailRegex.find(url)?.destructured ?: return null

    return if (variant == MAX_RES_THUMBNAIL) prefix + HQ_THUMBNAIL else null
  }

  private val feedProvidedIconRegexes =
    listOf(
      Regex("^https?://(?:www\\.)?youtube\\.com/feeds/videos\\.xml\\?", RegexOption.IGNORE_CASE),
      Regex("^https?://[^/]+/@[A-Za-z0-9_.\\-]+\\.rss$", RegexOption.IGNORE_CASE),
    )

  /** Sources whose site favicon is shared by every feed on the host. */
  fun prefersFeedProvidedIcon(feedLink: String): Boolean {
    val link = feedLink.trim()
    return feedProvidedIconRegexes.any { it.containsMatchIn(link) }
  }

  fun isUnconstrainedMedia(url: String): Boolean {
    return unconstrainedImagePrefixes.any { url.startsWith(it) }
  }

  fun fallbackFeedIcon(host: String): String {
    return "https://icon.horse/icon/$host"
  }

  fun extractHost(urlString: String): String {
    val host =
      if (urlString.startsWith("http://") || urlString.startsWith("https://")) {
        Url(urlString).host
      } else {
        urlString
      }

    return if (host == "localhost") {
      urlString
    } else {
      host
    }
  }

  fun safeUrl(
    host: String?,
    url: String?,
    user: String? = null,
    password: String? = null,
    baseScheme: String? = null,
  ): String? {
    if (host.isNullOrBlank()) return null

    if (url.isNullOrBlank()) return null

    val urlBuilder =
      if (isAbsoluteUrl(url)) {
        URLBuilder(url)
      } else {
        URLBuilder().apply { set(host = host, path = url) }
      }

    if (!user.isNullOrEmpty() && !password.isNullOrEmpty()) {
      val sameHost = urlBuilder.host.equals(host, ignoreCase = true)
      val isSchemeDowngrade =
        baseScheme.equals("https", ignoreCase = true) &&
          urlBuilder.protocol.name.equals("http", ignoreCase = true)
      if (sameHost && !isSchemeDowngrade) {
        urlBuilder.user = user
        urlBuilder.password = password
      }
    }

    return urlBuilder.buildString()
  }

  private fun isAbsoluteUrl(url: String): Boolean {
    return absoluteUrlPattern.containsMatchIn(url)
  }
}
