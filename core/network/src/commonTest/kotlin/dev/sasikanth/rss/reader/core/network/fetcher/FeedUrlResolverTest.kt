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

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json

class FeedUrlResolverTest {

  private val failingOEmbed = MockEngine { respondError(HttpStatusCode.NotFound) }

  private fun resolver(engine: MockEngine = failingOEmbed): FeedUrlResolver {
    val client =
      HttpClient(engine) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) } }

    return FeedUrlResolver(client)
  }

  private fun channelPageResponding(body: String) = MockEngine {
    respond(
      content = body,
      headers = headersOf(HttpHeaders.ContentType, ContentType.Text.Html.toString()),
    )
  }

  private fun oEmbedResponding(authorUrl: String) = MockEngine {
    respond(
      content = """{"author_url":"$authorUrl"}""",
      headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
    )
  }

  @Test
  fun resolve_shouldExpandMastodonHandles() = runTest {
    assertEquals(
      "https://mastodon.social/@sasikanth.rss",
      resolver().resolve("@sasikanth@mastodon.social"),
    )
  }

  @Test
  fun resolve_shouldNotTreatEmailAddressesAsMastodonHandles() = runTest {
    val email = "hello@example.com"

    assertEquals(email, resolver().resolve(email))
  }

  @Test
  fun resolve_shouldBuildChannelFeedFromChannelLinks() = runTest {
    val expected = "https://www.youtube.com/feeds/videos.xml?playlist_id=UULFBJycsmduvYEL83R_U4JriQ"

    assertEquals(
      expected,
      resolver().resolve("https://www.youtube.com/channel/UCBJycsmduvYEL83R_U4JriQ"),
    )
    assertEquals(
      expected,
      resolver().resolve("https://www.youtube.com/channel/UCBJycsmduvYEL83R_U4JriQ/videos"),
    )
  }

  @Test
  fun resolve_shouldBuildPlaylistFeedFromPlaylistLinks() = runTest {
    val playlistId = "PLF-HhhjMki5n3PF6xpvR7-wH_-P-FpLqk"
    val expected = "https://www.youtube.com/feeds/videos.xml?playlist_id=$playlistId"

    assertEquals(expected, resolver().resolve("https://www.youtube.com/playlist?list=$playlistId"))
    assertEquals(
      expected,
      resolver().resolve("https://youtube.com/playlist?list=$playlistId&si=HkDckPn0ItP3_QS9"),
    )
    assertEquals(expected, resolver().resolve("m.youtube.com/playlist?si=abc&list=$playlistId"))
    assertEquals(
      expected,
      resolver().resolve("https://music.youtube.com/playlist?list=$playlistId"),
    )
    assertEquals(
      expected,
      resolver().resolve("https://www.youtube-nocookie.com/embed/videoseries?list=$playlistId"),
    )
    assertEquals(expected, resolver().resolve(expected))

    val missingListUrl = "https://www.youtube.com/playlist"
    assertEquals(missingListUrl, resolver().resolve(missingListUrl))
  }

  @Test
  fun resolve_shouldResolveWatchLinkWithPlaylistParamToChannelFeed() = runTest {
    val resolver =
      resolver(oEmbedResponding("https://www.youtube.com/channel/UCBJycsmduvYEL83R_U4JriQ"))

    assertEquals(
      "https://www.youtube.com/feeds/videos.xml?playlist_id=UULFBJycsmduvYEL83R_U4JriQ",
      resolver.resolve(
        "https://www.youtube.com/watch?v=dQw4w9WgXcQ&list=PLF-HhhjMki5n3PF6xpvR7-wH_-P-FpLqk"
      ),
    )
  }

  @Test
  fun resolve_shouldResolveHandleLinksToChannelFeed() = runTest {
    val page =
      """<link rel="alternate" type="application/rss+xml" title="RSS"
        href="https://www.youtube.com/feeds/videos.xml?channel_id=UCxkM67T_Iele-mRVUiBkRqg">"""
    val expected = "https://www.youtube.com/feeds/videos.xml?playlist_id=UULFxkM67T_Iele-mRVUiBkRqg"

    assertEquals(
      expected,
      resolver(channelPageResponding(page)).resolve("https://youtube.com/@jetlagthegame"),
    )
    assertEquals(
      expected,
      resolver(channelPageResponding(page)).resolve("https://www.youtube.com/@jetlagthegame/videos"),
    )
    assertEquals(
      expected,
      resolver(channelPageResponding(page)).resolve("m.youtube.com/@jetlagthegame"),
    )
    assertEquals(
      expected,
      resolver(channelPageResponding(page))
        .resolve("https://youtube.com/@jetlagthegame?si=HkDckPn0ItP3_QS9"),
    )
  }

  @Test
  fun resolve_shouldReadChannelIdFromPlayerConfigWhenFeedLinkIsMissing() = runTest {
    val page = """{"externalId":"UCxkM67T_Iele-mRVUiBkRqg","title":"Jet Lag"}"""

    assertEquals(
      "https://www.youtube.com/feeds/videos.xml?playlist_id=UULFxkM67T_Iele-mRVUiBkRqg",
      resolver(channelPageResponding(page)).resolve("https://www.youtube.com/@jetlagthegame"),
    )
  }

  @Test
  fun resolve_shouldKeepHandleLinkWhenChannelIdCannotBeFound() = runTest {
    val handleLink = "https://www.youtube.com/@jetlagthegame"

    assertEquals(handleLink, resolver().resolve(handleLink))
    assertEquals(handleLink, resolver(channelPageResponding("<html></html>")).resolve(handleLink))
  }

  @Test
  fun resolve_shouldResolveVideoLinksToChannelFeedViaOEmbed() = runTest {
    val resolver =
      resolver(oEmbedResponding("https://www.youtube.com/channel/UCBJycsmduvYEL83R_U4JriQ"))

    assertEquals(
      "https://www.youtube.com/feeds/videos.xml?playlist_id=UULFBJycsmduvYEL83R_U4JriQ",
      resolver.resolve("https://www.youtube.com/watch?v=dQw4w9WgXcQ"),
    )
  }

  @Test
  fun resolve_shouldFallBackToAuthorUrlWhenOEmbedReturnsAHandle() = runTest {
    val resolver = resolver(oEmbedResponding("https://www.youtube.com/@mkbhd"))

    assertEquals("https://www.youtube.com/@mkbhd", resolver.resolve("https://youtu.be/dQw4w9WgXcQ"))
  }

  @Test
  fun resolve_shouldKeepOriginalVideoLinkWhenOEmbedFails() = runTest {
    val videoLink = "https://www.youtube.com/watch?v=dQw4w9WgXcQ"

    assertEquals(videoLink, resolver().resolve(videoLink))
  }

  @Test
  fun resolve_shouldLeaveOrdinaryLinksUntouched() = runTest {
    val link = "https://sasikanth.dev/rss.xml"

    assertEquals(link, resolver().resolve(link))
  }

  @Test
  fun resolve_shouldPreferExternalIdOverFeaturedChannelId() = runTest {
    val page =
      """
      {"gridChannelRenderer":{"channelId":"UCDogdKl7t7NHzQ95aEwkdMw"}}
      {"externalId":"UCh5mLn90vUaB1PbRRx_AiaA","title":"MoreSidemen"}
      """
        .trimIndent()

    assertEquals(
      "https://www.youtube.com/feeds/videos.xml?playlist_id=UULFh5mLn90vUaB1PbRRx_AiaA",
      resolver(channelPageResponding(page)).resolve("https://www.youtube.com/@MoreSidemen"),
    )
  }

  @Test
  fun youTubeChannelFallbackUrl_shouldMapUploadsPlaylistBackToChannelFeed() {
    assertEquals(
      "https://www.youtube.com/feeds/videos.xml?channel_id=UCh5mLn90vUaB1PbRRx_AiaA",
      FeedUrlResolver.youTubeChannelFallbackUrl(
        "https://www.youtube.com/feeds/videos.xml?playlist_id=UULFh5mLn90vUaB1PbRRx_AiaA"
      ),
    )
    assertNull(
      FeedUrlResolver.youTubeChannelFallbackUrl(
        "https://www.youtube.com/feeds/videos.xml?channel_id=UCh5mLn90vUaB1PbRRx_AiaA"
      )
    )
    assertNull(
      FeedUrlResolver.youTubeChannelFallbackUrl(
        "https://www.youtube.com/feeds/videos.xml?playlist_id=PLF-HhhjMki5n3PF6xpvR7-wH_-P-FpLqk"
      )
    )
    assertNull(FeedUrlResolver.youTubeChannelFallbackUrl("https://example.com/rss.xml"))
  }
}
