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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class YouTubeEmbedHtmlTest {

  @Test
  fun normalizeYouTubeEmbedOrigin_sanitizesAndFallsBackCleanly() {
    assertEquals(
      "https://dev.sasikanth.rss.reader",
      normalizeYouTubeEmbedOrigin("dev.sasikanth.rss.reader"),
    )
    assertEquals(
      "https://dev.sasikanth.rss.reader.debug",
      normalizeYouTubeEmbedOrigin("HTTPS://DEV.SASIKANTH.RSS.READER.DEBUG/path"),
    )
    assertEquals("https://$DEFAULT_YOUTUBE_EMBED_APP_ID", normalizeYouTubeEmbedOrigin(null))
    assertEquals("https://$DEFAULT_YOUTUBE_EMBED_APP_ID", normalizeYouTubeEmbedOrigin("  "))
    assertEquals(
      "https://$DEFAULT_YOUTUBE_EMBED_APP_ID",
      normalizeYouTubeEmbedOrigin("invalid host/with spaces"),
    )
  }

  @Test
  fun buildYouTubeEmbedUrl_includesRequiredPlayerParamsAndOptionalStartTime() {
    val base = buildYouTubeEmbedUrl(videoId = "dQw4w9WgXcQ", origin = "dev.sasikanth.rss.reader")
    assertTrue(base.startsWith("$YOUTUBE_EMBED_HOST/embed/dQw4w9WgXcQ?"))
    assertTrue(base.contains("enablejsapi=1"))
    assertTrue(base.contains("autoplay=1"))
    assertTrue(base.contains("playsinline=1"))
    assertTrue(base.contains("rel=0"))
    assertTrue(base.contains("fs=1"))
    assertTrue(base.contains("origin=https%3A%2F%2Fdev.sasikanth.rss.reader"))
    assertFalse(base.contains("start="))

    val withStart =
      buildYouTubeEmbedUrl(
        videoId = "dQw4w9WgXcQ",
        origin = "dev.sasikanth.rss.reader",
        startSeconds = 95L,
      )
    assertTrue(withStart.contains("start=95"))

    val withZeroStart =
      buildYouTubeEmbedUrl(
        videoId = "dQw4w9WgXcQ",
        origin = "dev.sasikanth.rss.reader",
        startSeconds = 0L,
      )
    assertFalse(withZeroStart.contains("start="))
  }

  @Test
  fun buildYouTubeEmbedUrl_rejectsInvalidVideoId() {
    assertFailsWith<IllegalArgumentException> {
      buildYouTubeEmbedUrl(videoId = "short", origin = "dev.sasikanth.rss.reader")
    }
    assertFailsWith<IllegalArgumentException> {
      buildYouTubeEmbedUrl(videoId = "abc\"/><svg>", origin = "dev.sasikanth.rss.reader")
    }
  }

  @Test
  fun buildYouTubeEmbedHtml_setsReferrerPolicyAndEscapesEmbedUrl() {
    val html =
      buildYouTubeEmbedHtml(
        videoId = "dQw4w9WgXcQ",
        origin = "dev.sasikanth.rss.reader",
        bridgePostExpression = "window.Bridge.postMessage(msg);",
        startSeconds = 42L,
      )

    assertTrue(
      html.contains("""<meta name="referrer" content="strict-origin-when-cross-origin" />""")
    )
    assertTrue(html.contains("""referrerpolicy="strict-origin-when-cross-origin""""))
    assertTrue(html.contains("start=42"))
    assertTrue(html.contains("&amp;autoplay=1"))
    assertTrue(html.contains("window.twinePauseVideo = function()"))
    assertTrue(html.contains("window.Bridge.postMessage(msg);"))
    assertFalse(html.contains("picture-in-picture"))
  }

  @Test
  fun parseYouTubeBridgeEvent_parsesKnownEventsAndIgnoresUnknownInput() {
    assertEquals(
      YouTubeBridgeEvent(YouTubeBridgeEventType.Ready, null),
      parseYouTubeBridgeEvent("""{"type":"ready","payload":null}"""),
    )
    assertEquals(
      YouTubeBridgeEvent(YouTubeBridgeEventType.Playing, "1"),
      parseYouTubeBridgeEvent("""{"type":"playing","payload":"1"}"""),
    )
    assertEquals(
      YouTubeBridgeEvent(YouTubeBridgeEventType.Error, "150"),
      parseYouTubeBridgeEvent("""{"type":"error","payload":"150"}"""),
    )
    assertNull(parseYouTubeBridgeEvent("""{"type":"unknown"}"""))
    assertNull(parseYouTubeBridgeEvent("not json"))
  }

  @Test
  fun navigationHelpers_allowWrapperAndEmbedAndInterceptExternalYouTubeLinks() {
    val origin = "https://dev.sasikanth.rss.reader"

    assertFalse(shouldInterceptYouTubeMainFrameNavigation("about:blank", origin))
    assertFalse(shouldInterceptYouTubeMainFrameNavigation(origin, origin))
    assertFalse(shouldInterceptYouTubeMainFrameNavigation("$origin/", origin))
    assertFalse(
      shouldInterceptYouTubeMainFrameNavigation(
        "https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ?autoplay=1",
        origin,
      )
    )
    assertFalse(
      shouldInterceptYouTubeMainFrameNavigation("https://www.youtube.com/embed/dQw4w9WgXcQ", origin)
    )

    assertTrue(
      shouldInterceptYouTubeMainFrameNavigation(
        "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
        origin,
      )
    )
    assertTrue(shouldInterceptYouTubeMainFrameNavigation("https://youtu.be/dQw4w9WgXcQ", origin))
    assertTrue(
      shouldInterceptYouTubeMainFrameNavigation("https://www.youtube.com/@Waveform", origin)
    )

    assertTrue(isExternalYouTubeLink("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
    assertTrue(isExternalYouTubeLink("https://youtu.be/dQw4w9WgXcQ"))
    assertFalse(isExternalYouTubeLink("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ"))
    assertFalse(isExternalYouTubeLink("https://example.com/watch?v=dQw4w9WgXcQ"))

    assertTrue(isFatalYouTubeEmbedErrorUrl("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ"))
    assertTrue(isFatalYouTubeEmbedErrorUrl("https://www.youtube.com/embed/dQw4w9WgXcQ?rel=0"))
    assertFalse(isFatalYouTubeEmbedErrorUrl("https://i.ytimg.com/vi/dQw4w9WgXcQ/maxresdefault.jpg"))
    assertFalse(isFatalYouTubeEmbedErrorUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
  }

  @Test
  fun canPlayYouTubeInline_requiresAllConditions() {
    val youtubeUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"
    val shortsUrl = "https://www.youtube.com/shorts/dQw4w9WgXcQ"
    val vimeoUrl = "https://vimeo.com/123456789"

    assertTrue(
      canPlayYouTubeInline(
        videoUrl = youtubeUrl,
        playYouTubeVideosInApp = true,
        isEInkMode = false,
        isPlatformSupported = true,
      )
    )
    assertTrue(
      canPlayYouTubeInline(
        videoUrl = shortsUrl,
        playYouTubeVideosInApp = true,
        isEInkMode = false,
        isPlatformSupported = true,
      )
    )
    assertFalse(
      canPlayYouTubeInline(
        videoUrl = youtubeUrl,
        playYouTubeVideosInApp = false,
        isEInkMode = false,
        isPlatformSupported = true,
      )
    )
    assertFalse(
      canPlayYouTubeInline(
        videoUrl = youtubeUrl,
        playYouTubeVideosInApp = true,
        isEInkMode = true,
        isPlatformSupported = true,
      )
    )
    assertFalse(
      canPlayYouTubeInline(
        videoUrl = youtubeUrl,
        playYouTubeVideosInApp = true,
        isEInkMode = false,
        isPlatformSupported = false,
      )
    )
    assertFalse(
      canPlayYouTubeInline(
        videoUrl = vimeoUrl,
        playYouTubeVideosInApp = true,
        isEInkMode = false,
        isPlatformSupported = true,
      )
    )
  }
}
