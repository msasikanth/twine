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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UrlUtilsTest {

  @Test
  fun isUnconstrainedMedia_shouldReturnTrueForSupportedPrefixes() {
    assertTrue(UrlUtils.isUnconstrainedMedia("https://imgs.xkcd.com/comics/some_comic.png"))
  }

  @Test
  fun isUnconstrainedMedia_shouldReturnFalseForUnsupportedPrefixes() {
    assertFalse(UrlUtils.isUnconstrainedMedia("https://example.com/image.png"))
  }

  @Test
  fun isYouTubeLink_shouldReturnTrueForYouTubeLinks() {
    assertTrue(UrlUtils.isYouTubeLink("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
    assertTrue(UrlUtils.isYouTubeLink("https://youtu.be/dQw4w9WgXcQ"))
    assertTrue(UrlUtils.isYouTubeLink("https://m.youtube.com/watch?v=dQw4w9WgXcQ"))
    assertTrue(UrlUtils.isYouTubeLink("https://www.youtube.com/embed/dQw4w9WgXcQ"))
  }

  @Test
  fun isYouTubeLink_shouldReturnFalseForNonYouTubeLinks() {
    assertFalse(UrlUtils.isYouTubeLink("https://www.google.com"))
    assertFalse(UrlUtils.isYouTubeLink("https://vimeo.com/12345"))
  }

  @Test
  fun youTubeVideoId_shouldExtractIdFromSupportedLinkShapes() {
    val expectedId = "dQw4w9WgXcQ"

    assertEquals(expectedId, UrlUtils.youTubeVideoId("https://www.youtube.com/watch?v=$expectedId"))
    assertEquals(expectedId, UrlUtils.youTubeVideoId("https://m.youtube.com/watch?v=$expectedId"))
    assertEquals(expectedId, UrlUtils.youTubeVideoId("https://youtube.com/watch?v=$expectedId"))
    assertEquals(expectedId, UrlUtils.youTubeVideoId("https://youtu.be/$expectedId"))
    assertEquals(expectedId, UrlUtils.youTubeVideoId("https://www.youtube.com/embed/$expectedId"))
    assertEquals(expectedId, UrlUtils.youTubeVideoId("https://www.youtube.com/shorts/$expectedId"))
    assertEquals(expectedId, UrlUtils.youTubeVideoId("https://www.youtube.com/live/$expectedId"))
    assertEquals(
      expectedId,
      UrlUtils.youTubeVideoId("https://www.youtube-nocookie.com/embed/$expectedId"),
    )
  }

  @Test
  fun youTubeVideoId_shouldExtractIdWhenLinkHasExtraParams() {
    val expectedId = "tDLbO9KeddY"

    assertEquals(
      expectedId,
      UrlUtils.youTubeVideoId("https://www.youtube.com/watch?v=$expectedId&t=42s"),
    )
    assertEquals(
      expectedId,
      UrlUtils.youTubeVideoId("https://www.youtube.com/watch?app=desktop&v=$expectedId"),
    )
    assertEquals(expectedId, UrlUtils.youTubeVideoId("https://youtu.be/$expectedId?t=42"))
  }

  @Test
  fun youTubeVideoId_shouldReturnNullForNonVideoLinks() {
    assertNull(UrlUtils.youTubeVideoId(null))
    assertNull(UrlUtils.youTubeVideoId(""))
    assertNull(UrlUtils.youTubeVideoId("https://www.youtube.com"))
    assertNull(UrlUtils.youTubeVideoId("https://www.youtube.com/@TomScottGo"))
    assertNull(UrlUtils.youTubeVideoId("https://vimeo.com/12345"))
    assertNull(UrlUtils.youTubeVideoId("https://www.youtube.com/watch?v=tooshort"))
    assertNull(UrlUtils.youTubeVideoId("https://www.youtube.com/embed/videoseries?list=PL12345"))
    assertNull(UrlUtils.youTubeVideoId("https://www.youtube.com/embed/live_stream?channel=UC12345"))
  }

  @Test
  fun normalizeYouTubeEmbedUrl_shouldConvertEmbedUrlsToWatchUrls() {
    val videoId = "smdGqiV2oyk"
    val expected = "https://www.youtube.com/watch?v=$videoId"

    assertEquals(
      expected,
      UrlUtils.normalizeYouTubeEmbedUrl("https://www.youtube-nocookie.com/embed/$videoId"),
    )
    assertEquals(
      expected,
      UrlUtils.normalizeYouTubeEmbedUrl("https://youtube-nocookie.com/embed/$videoId"),
    )
    assertEquals(
      expected,
      UrlUtils.normalizeYouTubeEmbedUrl("https://www.youtube.com/embed/$videoId"),
    )
    assertEquals(
      expected,
      UrlUtils.normalizeYouTubeEmbedUrl("https://m.youtube.com/embed/$videoId/"),
    )
    assertEquals(
      expected,
      UrlUtils.normalizeYouTubeEmbedUrl(
        "http://www.youtube.com/embed/$videoId?feature=oembed&rel=0"
      ),
    )
    assertEquals(
      expected,
      UrlUtils.normalizeYouTubeEmbedUrl("//www.youtube-nocookie.com/embed/$videoId"),
    )
    assertEquals(
      expected,
      UrlUtils.normalizeYouTubeEmbedUrl("https://www.youtube.com/v/$videoId?version=3"),
    )
    assertEquals(
      expected,
      UrlUtils.normalizeYouTubeEmbedUrl("https://www.youtube-nocookie.com/watch?v=$videoId"),
    )
    assertEquals(
      expected,
      UrlUtils.normalizeYouTubeEmbedUrl("HTTPS://WWW.YOUTUBE-NOCOOKIE.COM/EMBED/$videoId"),
    )
  }

  @Test
  fun normalizeYouTubeEmbedUrl_shouldPreserveTimestampAndPlaylistParameters() {
    val videoId = "smdGqiV2oyk"

    assertEquals(
      "https://www.youtube.com/watch?v=$videoId&t=90",
      UrlUtils.normalizeYouTubeEmbedUrl(
        "https://www.youtube-nocookie.com/embed/$videoId?start=90&feature=oembed"
      ),
    )
    assertEquals(
      "https://www.youtube.com/watch?v=$videoId&t=90",
      UrlUtils.normalizeYouTubeEmbedUrl("https://www.youtube.com/embed/$videoId?start=90.5"),
    )
    assertEquals(
      "https://www.youtube.com/watch?v=$videoId&t=1m30s",
      UrlUtils.normalizeYouTubeEmbedUrl("https://www.youtube.com/embed/$videoId?t=1m30s&autoplay=1"),
    )
    assertEquals(
      "https://www.youtube.com/watch?v=$videoId&list=PL12345&t=42",
      UrlUtils.normalizeYouTubeEmbedUrl(
        "https://www.youtube-nocookie.com/embed/$videoId?start=42&list=PL12345&rel=0"
      ),
    )
    assertEquals(
      "https://www.youtube.com/watch?v=$videoId",
      UrlUtils.normalizeYouTubeEmbedUrl("https://www.youtube.com/embed/$videoId?start=0&t=0s"),
    )
    assertEquals(
      "https://www.youtube.com/watch?v=$videoId",
      UrlUtils.normalizeYouTubeEmbedUrl("https://www.youtube.com/embed/$videoId?start=invalid"),
    )
    assertEquals(
      "https://www.youtube.com/playlist?list=PL12345",
      UrlUtils.normalizeYouTubeEmbedUrl(
        "https://www.youtube-nocookie.com/embed/videoseries?list=PL12345"
      ),
    )
    assertEquals(
      "https://www.youtube.com/channel/UC12345/live",
      UrlUtils.normalizeYouTubeEmbedUrl("https://www.youtube.com/embed/live_stream?channel=UC12345"),
    )
  }

  @Test
  fun normalizeYouTubeEmbedUrl_shouldLeaveNonEmbedAndNonYouTubeUrlsUntouched() {
    val watchUrl = "https://www.youtube.com/watch?v=smdGqiV2oyk&t=42s&list=PL12345"
    val shortUrl = "https://youtu.be/smdGqiV2oyk?t=42"
    val shortsUrl = "https://www.youtube.com/shorts/smdGqiV2oyk"
    val liveUrl = "https://www.youtube.com/live/smdGqiV2oyk"
    val musicUrl = "https://music.youtube.com/watch?v=smdGqiV2oyk"
    val otherHostUrl = "https://example.com/embed/smdGqiV2oyk"
    val spoofedHostUrl = "https://notyoutube.com/embed/smdGqiV2oyk"
    val invalidIdUrl = "https://www.youtube.com/embed/tooshort"

    assertEquals(watchUrl, UrlUtils.normalizeYouTubeEmbedUrl(watchUrl))
    assertEquals(shortUrl, UrlUtils.normalizeYouTubeEmbedUrl(shortUrl))
    assertEquals(shortsUrl, UrlUtils.normalizeYouTubeEmbedUrl(shortsUrl))
    assertEquals(liveUrl, UrlUtils.normalizeYouTubeEmbedUrl(liveUrl))
    assertEquals(musicUrl, UrlUtils.normalizeYouTubeEmbedUrl(musicUrl))
    assertEquals(otherHostUrl, UrlUtils.normalizeYouTubeEmbedUrl(otherHostUrl))
    assertEquals(spoofedHostUrl, UrlUtils.normalizeYouTubeEmbedUrl(spoofedHostUrl))
    assertEquals(invalidIdUrl, UrlUtils.normalizeYouTubeEmbedUrl(invalidIdUrl))
  }

  @Test
  fun youTubeThumbnail_shouldBuildThumbnailForVideoLinks() {
    assertEquals(
      "https://i.ytimg.com/vi/dQw4w9WgXcQ/maxresdefault.jpg",
      UrlUtils.youTubeThumbnail("https://www.youtube.com/watch?v=dQw4w9WgXcQ"),
    )
    assertNull(UrlUtils.youTubeThumbnail("https://example.com/article"))
  }

  @Test
  fun prefersFeedProvidedIcon_shouldReturnTrueForSourcesWithSharedFavIcons() {
    assertTrue(
      UrlUtils.prefersFeedProvidedIcon(
        "https://www.youtube.com/feeds/videos.xml?playlist_id=UULFBJycsmduvYEL83R_U4JriQ"
      )
    )
    assertTrue(UrlUtils.prefersFeedProvidedIcon("https://mastodon.social/@Gargron.rss"))
    assertTrue(UrlUtils.prefersFeedProvidedIcon("https://hachyderm.io/@some_user.rss"))
  }

  @Test
  fun prefersFeedProvidedIcon_shouldReturnFalseForOrdinaryFeeds() {
    assertFalse(UrlUtils.prefersFeedProvidedIcon("https://sasikanth.dev/rss.xml"))
    assertFalse(UrlUtils.prefersFeedProvidedIcon("https://www.youtube.com/@mkbhd"))
    assertFalse(UrlUtils.prefersFeedProvidedIcon("https://example.com/feed/@notahandle/posts.xml"))
    assertFalse(UrlUtils.prefersFeedProvidedIcon(""))
  }

  @Test
  fun upgradeYouTubeThumbnail_shouldUpgradeLowResVariants() {
    val expected = "https://i3.ytimg.com/vi/v-_d2e7x4KA/maxresdefault.jpg"

    assertEquals(expected, UrlUtils.upgradeYouTubeThumbnail(expected))
    assertEquals(
      expected,
      UrlUtils.upgradeYouTubeThumbnail("https://i3.ytimg.com/vi/v-_d2e7x4KA/hqdefault.jpg"),
    )
    assertEquals(
      expected,
      UrlUtils.upgradeYouTubeThumbnail("https://i3.ytimg.com/vi/v-_d2e7x4KA/mqdefault.jpg"),
    )
    assertEquals(
      expected,
      UrlUtils.upgradeYouTubeThumbnail("https://i3.ytimg.com/vi/v-_d2e7x4KA/sddefault.jpg"),
    )
  }

  @Test
  fun upgradeYouTubeThumbnail_shouldLeaveOtherImagesUntouched() {
    val otherImage = "https://example.com/media/hqdefault.jpg"

    assertEquals(otherImage, UrlUtils.upgradeYouTubeThumbnail(otherImage))
    assertNull(UrlUtils.upgradeYouTubeThumbnail(null))
  }

  @Test
  fun youTubeThumbnailFallback_shouldDowngradeOnlyMaxResThumbnails() {
    assertEquals(
      "https://i3.ytimg.com/vi/v-_d2e7x4KA/hqdefault.jpg",
      UrlUtils.youTubeThumbnailFallback("https://i3.ytimg.com/vi/v-_d2e7x4KA/maxresdefault.jpg"),
    )
    assertNull(
      UrlUtils.youTubeThumbnailFallback("https://i3.ytimg.com/vi/v-_d2e7x4KA/hqdefault.jpg")
    )
    assertNull(UrlUtils.youTubeThumbnailFallback("https://example.com/image.jpg"))
    assertNull(UrlUtils.youTubeThumbnailFallback(null))
  }

  @Test
  fun isLowResFaviconUrl_shouldDetectLowResAndBlankUrls() {
    assertTrue(UrlUtils.isLowResFaviconUrl(null))
    assertTrue(UrlUtils.isLowResFaviconUrl(""))
    assertTrue(UrlUtils.isLowResFaviconUrl("   "))
    assertTrue(UrlUtils.isLowResFaviconUrl("data:image/png;base64,iVBORw0KGgo="))
    assertTrue(UrlUtils.isLowResFaviconUrl("DATA:image/x-icon;base64,AAAA"))
    assertTrue(UrlUtils.isLowResFaviconUrl("https://icon.horse/icon/example.com"))
    assertTrue(
      UrlUtils.isLowResFaviconUrl("https://www.google.com/s2/favicons?domain=example.com&sz=180")
    )
    assertTrue(UrlUtils.isLowResFaviconUrl("https://t0.gstatic.com/faviconV2?client=SOCIAL"))

    assertFalse(UrlUtils.isLowResFaviconUrl("https://example.com/podcast-cover.jpg"))
    assertFalse(UrlUtils.isLowResFaviconUrl("https://cdn.example.com/favicon-3000.png"))
  }

  @Test
  fun vimeoVideoId_shouldExtractIdsFromSupportedUrlShapes() {
    assertEquals("123456789", UrlUtils.vimeoVideoId("https://vimeo.com/123456789"))
    assertEquals("123456789", UrlUtils.vimeoVideoId("https://vimeo.com/123456789?share=copy"))
    assertEquals(
      "123456789",
      UrlUtils.vimeoVideoId("https://player.vimeo.com/video/123456789?h=abc"),
    )
    assertEquals(
      "123456789",
      UrlUtils.vimeoVideoId("https://vimeo.com/channels/staffpicks/123456789"),
    )
    assertEquals(
      "123456789",
      UrlUtils.vimeoVideoId("https://vimeo.com/groups/shortfilms/videos/123456789"),
    )
    assertEquals("123456789", UrlUtils.vimeoVideoId("https://vimeo.com/album/42/video/123456789"))

    assertNull(UrlUtils.vimeoVideoId(null))
    assertNull(UrlUtils.vimeoVideoId("https://vimeo.com/channels/staffpicks"))
    assertNull(UrlUtils.vimeoVideoId("https://example.com/123456789"))
  }

  @Test
  fun isPeerTubeLink_shouldMatchPeerTubeUrlsOnly() {
    assertTrue(UrlUtils.isPeerTubeLink("https://framatube.org/w/u6s6N8fT6q8j7kL9mN2pQ3"))
    assertTrue(
      UrlUtils.isPeerTubeLink(
        "https://peertube.tv/videos/watch/9c9de5e8-0a1e-4b3a-9c12-1234567890ab"
      )
    )
    assertTrue(
      UrlUtils.isPeerTubeLink(
        "https://tilvids.com/videos/embed/9c9de5e8-0a1e-4b3a-9c12-1234567890ab?autoplay=1"
      )
    )

    assertFalse(UrlUtils.isPeerTubeLink(null))
    assertFalse(UrlUtils.isPeerTubeLink("https://en.wikipedia.org/w/index.php?title=RSS"))
    assertFalse(UrlUtils.isPeerTubeLink("https://example.com/blog/watch/article"))
  }

  @Test
  fun isDirectVideoUrl_and_videoProviderName_shouldClassifyVideoLinks() {
    assertTrue(UrlUtils.isDirectVideoUrl("https://cdn.example.com/video.mp4"))
    assertTrue(UrlUtils.isDirectVideoUrl("https://cdn.example.com/clip.WEBM?token=1#t=5"))
    assertTrue(UrlUtils.isDirectVideoUrl("https://cdn.example.com/stream.m3u8"))
    assertFalse(UrlUtils.isDirectVideoUrl("https://cdn.example.com/episode.mp3"))

    assertEquals(
      "YouTube",
      UrlUtils.videoProviderName("https://www.youtube.com/watch?v=dQw4w9WgXcQ"),
    )
    assertEquals("Vimeo", UrlUtils.videoProviderName("https://vimeo.com/123456789"))
    assertEquals(
      "PeerTube",
      UrlUtils.videoProviderName("https://framatube.org/w/u6s6N8fT6q8j7kL9mN2pQ3"),
    )
    assertEquals("Video", UrlUtils.videoProviderName("https://cdn.example.com/video.mov"))
    assertNull(UrlUtils.videoProviderName("https://www.youtube.com/@TomScottGo"))
    assertNull(UrlUtils.videoProviderName("https://example.com/article"))
  }

  @Test
  fun youTubeStartSeconds_shouldExtractSecondsFromSupportedTimestampParams() {
    val videoId = "dQw4w9WgXcQ"
    assertEquals(42L, UrlUtils.youTubeStartSeconds("https://www.youtube.com/watch?v=$videoId&t=42"))
    assertEquals(
      42L,
      UrlUtils.youTubeStartSeconds("https://www.youtube.com/watch?v=$videoId&t=42s"),
    )
    assertEquals(
      90L,
      UrlUtils.youTubeStartSeconds("https://www.youtube.com/watch?v=$videoId&t=1m30s"),
    )
    assertEquals(
      3723L,
      UrlUtils.youTubeStartSeconds("https://www.youtube.com/watch?v=$videoId&t=1h2m3s"),
    )
    assertEquals(90L, UrlUtils.youTubeStartSeconds("https://youtu.be/$videoId?t=90"))
    assertEquals(
      90L,
      UrlUtils.youTubeStartSeconds("https://www.youtube-nocookie.com/embed/$videoId?start=90.5"),
    )
    assertNull(UrlUtils.youTubeStartSeconds("https://www.youtube.com/watch?v=$videoId"))
    assertNull(UrlUtils.youTubeStartSeconds("https://www.youtube.com/watch?v=$videoId&t=0"))
    assertNull(UrlUtils.youTubeStartSeconds("https://www.youtube.com/watch?v=$videoId&t=0s"))
    assertNull(UrlUtils.youTubeStartSeconds("https://www.youtube.com/watch?v=$videoId&start=abc"))
    assertNull(UrlUtils.youTubeStartSeconds("https://example.com/watch?v=$videoId&t=42"))
    assertNull(UrlUtils.youTubeStartSeconds(null))
  }

  @Test
  fun youTubePlaylistId_shouldExtractIdFromSupportedPlaylistLinks() {
    val playlistId = "PLF-HhhjMki5n3PF6xpvR7-wH_-P-FpLqk"
    assertEquals(
      playlistId,
      UrlUtils.youTubePlaylistId("https://www.youtube.com/playlist?list=$playlistId"),
    )
    assertEquals(
      playlistId,
      UrlUtils.youTubePlaylistId("https://youtube.com/playlist?si=abc123&list=$playlistId"),
    )
    assertEquals(
      playlistId,
      UrlUtils.youTubePlaylistId("https://m.youtube.com/playlist?list=$playlistId&si=abc123"),
    )
    assertEquals(
      playlistId,
      UrlUtils.youTubePlaylistId("https://music.youtube.com/playlist?list=$playlistId"),
    )
    assertEquals(
      playlistId,
      UrlUtils.youTubePlaylistId("youtube.com/playlist/?list=$playlistId#top"),
    )
    assertEquals(
      playlistId,
      UrlUtils.youTubePlaylistId("https://www.youtube.com/embed/videoseries?list=$playlistId"),
    )
    assertEquals(
      playlistId,
      UrlUtils.youTubePlaylistId(
        "https://www.youtube-nocookie.com/embed/videoseries?list=$playlistId"
      ),
    )

    assertNull(UrlUtils.youTubePlaylistId(null))
    assertNull(UrlUtils.youTubePlaylistId(""))
    assertNull(UrlUtils.youTubePlaylistId("https://www.youtube.com/playlist"))
    assertNull(UrlUtils.youTubePlaylistId("https://www.youtube.com/playlist?list="))
    assertNull(UrlUtils.youTubePlaylistId("https://www.youtube.com/playlist?list=../bad"))
    assertNull(
      UrlUtils.youTubePlaylistId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=$playlistId")
    )
    assertNull(
      UrlUtils.youTubePlaylistId("https://www.youtube.com/feeds/videos.xml?playlist_id=$playlistId")
    )
    assertNull(UrlUtils.youTubePlaylistId("https://notyoutube.com/playlist?list=$playlistId"))
  }

  @Test
  fun youTubePlaylistFeedId_and_isYouTubeUploadsPlaylistId_shouldClassifyPlaylistFeeds() {
    val playlistId = "PLF-HhhjMki5n3PF6xpvR7-wH_-P-FpLqk"
    val uploadsId = "UULF_x5XG1OV2P6uZZ5FSM9Ttw"

    assertEquals(
      playlistId,
      UrlUtils.youTubePlaylistFeedId(
        "https://www.youtube.com/feeds/videos.xml?playlist_id=$playlistId"
      ),
    )
    assertEquals(
      uploadsId,
      UrlUtils.youTubePlaylistFeedId("http://youtube.com/feeds/videos.xml?playlist_id=$uploadsId"),
    )
    assertNull(
      UrlUtils.youTubePlaylistFeedId(
        "https://www.youtube.com/feeds/videos.xml?channel_id=UC_x5XG1OV2P6uZZ5FSM9Ttw"
      )
    )
    assertNull(
      UrlUtils.youTubePlaylistFeedId("https://example.com/feeds/videos.xml?playlist_id=$playlistId")
    )
    assertNull(
      UrlUtils.youTubePlaylistFeedId("www.youtube.com/feeds/videos.xml?playlist_id=$playlistId")
    )

    assertTrue(UrlUtils.isYouTubeUploadsPlaylistId(uploadsId))
    assertFalse(UrlUtils.isYouTubeUploadsPlaylistId(playlistId))
    assertFalse(UrlUtils.isYouTubeUploadsPlaylistId("UUSH_x5XG1OV2P6uZZ5FSM9Ttw"))
    assertFalse(UrlUtils.isYouTubeUploadsPlaylistId("UULFshort"))

    assertEquals(
      "https://www.youtube.com/playlist?list=$playlistId",
      UrlUtils.youTubePlaylistUrl(playlistId),
    )
  }
}
