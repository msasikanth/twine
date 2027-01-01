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

package dev.sasikanth.rss.reader.reader.page.ui

import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal const val YOUTUBE_EMBED_HOST = "https://www.youtube-nocookie.com"
internal const val YOUTUBE_BRIDGE_NAME = "TwineYouTubeBridge"
internal const val DEFAULT_YOUTUBE_EMBED_APP_ID = "dev.sasikanth.rss.reader"

private val ValidVideoIdRegex = Regex("^[A-Za-z0-9_-]{11}$")
private val ValidHostSegmentRegex = Regex("^[a-z0-9.-]+$")
private val YouTubeEmbedHosts =
  setOf(
    "youtube.com",
    "www.youtube.com",
    "m.youtube.com",
    "youtube-nocookie.com",
    "www.youtube-nocookie.com",
    "m.youtube-nocookie.com",
  )
private val YouTubeExternalHosts = YouTubeEmbedHosts + setOf("youtu.be", "music.youtube.com")
private val BridgeJson = Json { ignoreUnknownKeys = true }

internal enum class YouTubeBridgeEventType {
  Ready,
  Playing,
  Error,
}

internal data class YouTubeBridgeEvent(
  val type: YouTubeBridgeEventType,
  val payload: String? = null,
)

@Serializable
private data class RawYouTubeBridgeMessage(val type: String, val payload: String? = null)

internal fun normalizeYouTubeEmbedOrigin(appIdentifier: String?): String {
  val candidate =
    appIdentifier
      ?.trim()
      ?.lowercase()
      ?.removePrefix("https://")
      ?.removePrefix("http://")
      ?.substringBefore('/')
      ?.takeIf { it.isNotBlank() && ValidHostSegmentRegex.matches(it) }
      ?: DEFAULT_YOUTUBE_EMBED_APP_ID
  return "https://$candidate"
}

internal fun buildYouTubeEmbedUrl(
  videoId: String,
  origin: String,
  startSeconds: Long? = null,
): String {
  require(ValidVideoIdRegex.matches(videoId)) { "Invalid YouTube video ID" }
  val normalizedOrigin = normalizeYouTubeEmbedOrigin(origin)
  return URLBuilder("$YOUTUBE_EMBED_HOST/embed/$videoId")
    .apply {
      parameters.append("enablejsapi", "1")
      parameters.append("autoplay", "1")
      parameters.append("playsinline", "1")
      parameters.append("rel", "0")
      parameters.append("iv_load_policy", "3")
      parameters.append("fs", "1")
      parameters.append("origin", normalizedOrigin)
      if (startSeconds != null && startSeconds > 0L) {
        parameters.append("start", startSeconds.toString())
      }
    }
    .buildString()
}

internal fun buildYouTubeEmbedHtml(
  videoId: String,
  origin: String,
  bridgePostExpression: String,
  startSeconds: Long? = null,
): String {
  val embedUrl =
    buildYouTubeEmbedUrl(videoId = videoId, origin = origin, startSeconds = startSeconds)
  val escapedEmbedUrl = embedUrl.replace("&", "&amp;").replace("\"", "&quot;")
  return """
    <!DOCTYPE html>
    <html>
    <head>
      <meta charset="utf-8" />
      <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
      <meta name="referrer" content="strict-origin-when-cross-origin" />
      <style>
        html, body {
          margin: 0;
          padding: 0;
          width: 100%;
          height: 100%;
          background-color: #000000;
          overflow: hidden;
        }
        #player {
          position: fixed;
          inset: 0;
          width: 100%;
          height: 100%;
          border: 0;
          background-color: #000000;
        }
      </style>
    </head>
    <body>
      <iframe
        id="player"
        src="$escapedEmbedUrl"
        title="YouTube video player"
        frameborder="0"
        allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; fullscreen"
        referrerpolicy="strict-origin-when-cross-origin"
      ></iframe>
      <script>
        (function() {
          var player = null;
          var readySent = false;
          function notify(type, payload) {
            try {
              var msg = JSON.stringify({
                type: type,
                payload: payload == null ? null : String(payload)
              });
              $bridgePostExpression
            } catch (e) {}
          }
          function markReady() {
            if (!readySent) {
              readySent = true;
              notify("ready", null);
            }
          }
          var iframe = document.getElementById("player");
          if (iframe) {
            iframe.addEventListener("load", function() {
              setTimeout(markReady, 400);
            });
          }
          window.twinePauseVideo = function() {
            try {
              if (player && typeof player.pauseVideo === "function") {
                player.pauseVideo();
              } else if (iframe && iframe.contentWindow) {
                iframe.contentWindow.postMessage(
                  JSON.stringify({ event: "command", func: "pauseVideo", args: [] }),
                  "*"
                );
              }
            } catch (e) {}
          };
          window.onYouTubeIframeAPIReady = function() {
            try {
              player = new YT.Player("player", {
                events: {
                  onReady: function(event) {
                    markReady();
                    try {
                      event.target.playVideo();
                    } catch (e) {}
                  },
                  onStateChange: function(event) {
                    if (event && (event.data === 1 || event.data === 3)) {
                      markReady();
                      notify("playing", event.data);
                    }
                  },
                  onError: function(event) {
                    notify("error", event ? event.data : -1);
                  }
                }
              });
            } catch (e) {
              markReady();
            }
          };
          var tag = document.createElement("script");
          tag.src = "https://www.youtube.com/iframe_api";
          tag.onerror = function() {
            markReady();
          };
          var firstScriptTag = document.getElementsByTagName("script")[0];
          if (firstScriptTag && firstScriptTag.parentNode) {
            firstScriptTag.parentNode.insertBefore(tag, firstScriptTag);
          } else {
            document.head.appendChild(tag);
          }
        })();
      </script>
    </body>
    </html>
  """
    .trimIndent()
}

internal fun parseYouTubeBridgeEvent(rawMessage: String): YouTubeBridgeEvent? {
  val parsed =
    runCatching { BridgeJson.decodeFromString<RawYouTubeBridgeMessage>(rawMessage) }.getOrNull()
      ?: return null
  val type =
    when (parsed.type.lowercase()) {
      "ready" -> YouTubeBridgeEventType.Ready
      "playing" -> YouTubeBridgeEventType.Playing
      "error" -> YouTubeBridgeEventType.Error
      else -> return null
    }
  return YouTubeBridgeEvent(type = type, payload = parsed.payload)
}

internal fun shouldInterceptYouTubeMainFrameNavigation(url: String?, baseOrigin: String): Boolean {
  val trimmed = url?.trim().orEmpty()
  if (trimmed.isEmpty() || trimmed.equals("about:blank", ignoreCase = true)) return false
  if (
    !trimmed.startsWith("http://", ignoreCase = true) &&
      !trimmed.startsWith("https://", ignoreCase = true)
  ) {
    return false
  }

  val parsed = runCatching { Url(trimmed) }.getOrNull() ?: return false
  val parsedOrigin = runCatching { Url(normalizeYouTubeEmbedOrigin(baseOrigin)) }.getOrNull()
  if (
    parsedOrigin != null &&
      parsed.protocol == parsedOrigin.protocol &&
      parsed.host.equals(parsedOrigin.host, ignoreCase = true)
  ) {
    return false
  }

  if (isYouTubeEmbedUrl(parsed)) return false
  return true
}

internal fun isExternalYouTubeLink(url: String?): Boolean {
  val trimmed = url?.trim().orEmpty()
  if (
    !trimmed.startsWith("http://", ignoreCase = true) &&
      !trimmed.startsWith("https://", ignoreCase = true)
  ) {
    return false
  }
  val parsed = runCatching { Url(trimmed) }.getOrNull() ?: return false
  val host = parsed.host.lowercase()
  if (host !in YouTubeExternalHosts) return false
  return !isYouTubeEmbedUrl(parsed)
}

internal fun isFatalYouTubeEmbedErrorUrl(url: String?): Boolean {
  val trimmed = url?.trim().orEmpty()
  if (
    !trimmed.startsWith("http://", ignoreCase = true) &&
      !trimmed.startsWith("https://", ignoreCase = true)
  ) {
    return false
  }
  val parsed = runCatching { Url(trimmed) }.getOrNull() ?: return false
  return isYouTubeEmbedUrl(parsed)
}

internal fun canPlayYouTubeInline(
  videoUrl: String,
  playYouTubeVideosInApp: Boolean,
  isEInkMode: Boolean,
  isPlatformSupported: Boolean = isInlineYouTubePlayerSupported,
): Boolean {
  return playYouTubeVideosInApp &&
    !isEInkMode &&
    isPlatformSupported &&
    UrlUtils.youTubeVideoId(videoUrl) != null
}

private fun isYouTubeEmbedUrl(url: Url): Boolean {
  val host = url.host.lowercase()
  if (host !in YouTubeEmbedHosts) return false
  val firstSegment = url.segments.firstOrNull { it.isNotEmpty() }?.lowercase()
  return firstSegment == "embed"
}
