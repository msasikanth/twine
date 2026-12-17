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

package dev.sasikanth.rss.reader.reader.redability

import dev.sasikanth.rss.reader.reader.readability.HtmlReadabilityRunner
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest

class VideoMarkdownTest {

  private val dispatchersProvider =
    object : DispatchersProvider {
      override val main = Dispatchers.Default
      override val io = Dispatchers.Default
      override val default = Dispatchers.Default
      override val databaseRead = Dispatchers.Default
      override val databaseWrite = Dispatchers.Default
    }

  private val runner = HtmlReadabilityRunner(dispatchersProvider)

  @Test
  fun parseHtml_withNasaVideoJsArticle_preservesVideoAndDropsFallbackText() = runTest {
    val html =
      """
      <div class="hds-media-detail-hero">
        <div class="media-detail-hero__media">
          <div class="wp-block-nasa-blocks-video">
            <div class="hds-cover-wrapper">
              <div class="hds-video-container">
                <video title="Parker: Sounds of the Solar Wind" id="nasa-plus-M13p2" class="video-js video-player">
                  <source src="https://assets.science.nasa.gov/content/dam/science/cds/apod/apod/2026/december/SolarWindSounds_Parker.mp4" type="video/mp4">
                  <p class="vjs-no-js">To view this video please enable JavaScript, and consider upgrading to a web browser that
                    <a href="https://videojs.com/html5-video-support/" target="_blank" rel="noopener">supports HTML5 video</a>
                  </p>
                </video>
              </div>
            </div>
          </div>
        </div>
        <h1>Parker: Sounds of the Solar Wind</h1>
        <p><strong>Explanation:</strong> What does the solar wind sound like? A wind of fast moving particles blows out from our Sun, and particle impact data from NASA's Parker Solar Probe is translated into sound.</p>
      </div>
      """
        .trimIndent()

    val result =
      runner.parseHtml(
        link =
          "https://science.nasa.gov/image-article/apod-2026-december-6-parker-sounds-of-the-solar-wind/",
        content = html,
        image =
          "https://assets.science.nasa.gov/dynamicimage/assets/science/cds/apod/apod/2026/december/SolarWindSounds_Parker_first_frame.jpg?w=360&h=384&fit=clip",
      )

    val content = result.content.orEmpty()

    assertTrue(content.contains("```twine-video"), "expected twine-video block, got: $content")
    assertTrue(
      content.contains(
        "https://assets.science.nasa.gov/content/dam/science/cds/apod/apod/2026/december/SolarWindSounds_Parker.mp4"
      ),
      "expected mp4 url in twine-video block, got: $content",
    )
    assertTrue(
      content.contains("Parker: Sounds of the Solar Wind"),
      "expected title in twine-video block, got: $content",
    )
    assertTrue(content.contains("\"isDirect\":true"), "expected isDirect flag, got: $content")
    assertFalse(
      content.contains("enable JavaScript"),
      "expected vjs-no-js fallback text to be stripped, got: $content",
    )
  }

  @Test
  fun parseHtml_withRelativeVideoAndPoster_resolvesAbsoluteUrls() = runTest {
    val html =
      """
      <article>
        <p>Observing the solar corona in ultra high definition reveals intricate plasma loops across active regions.</p>
        <video src="/media/corona.mp4" poster="/media/corona-poster.jpg" aria-label="Solar Corona"></video>
        <p>Researchers combined multiple exposures to produce a smooth time-lapse sequence.</p>
      </article>
      """
        .trimIndent()

    val result =
      runner.parseHtml(
        link = "https://example.com/posts/corona",
        content = html,
        image = "https://example.com/media/corona-poster.jpg",
      )

    val content = result.content.orEmpty()

    assertTrue(content.contains("```twine-video"), "expected twine-video block, got: $content")
    assertTrue(
      content.contains("https://example.com/media/corona.mp4"),
      "expected resolved video url, got: $content",
    )
    assertTrue(
      content.contains("https://example.com/media/corona-poster.jpg"),
      "expected resolved poster url even when matching bannerImage, got: $content",
    )
    assertTrue(content.contains("Solar Corona"), "expected aria-label title, got: $content")
  }

  @Test
  fun parseHtml_withMultipleVideoSources_prefersMp4OrWebm() = runTest {
    val html =
      """
      <article>
        <p>Here is a short clip demonstrating how the new animation curve behaves under load.</p>
        <video>
          <source src="https://example.com/clip.ogv" type="video/ogg">
          <source src="https://example.com/clip.mp4" type="video/mp4">
        </video>
        <p>The spring settles cleanly without overshooting its target bounds.</p>
      </article>
      """
        .trimIndent()

    val result = runner.parseHtml(link = "https://example.com/article", content = html)

    val content = result.content.orEmpty()

    assertTrue(content.contains("```twine-video"), "expected twine-video block, got: $content")
    assertTrue(content.contains("https://example.com/clip.mp4"), "got: $content")
  }

  @Test
  fun parseHtml_withEmptyVideoAndAboutBlankIframe_dropsBothCleanly() = runTest {
    val html =
      """
      <article>
        <p>Here is an article with a broken video tag and an empty tracking iframe that should be removed.</p>
        <video><p>Your browser does not support video.</p></video>
        <iframe src="about:blank"></iframe>
        <p>Only the meaningful article paragraphs should remain in the output.</p>
      </article>
      """
        .trimIndent()

    val result = runner.parseHtml(link = "https://example.com/article", content = html)

    val content = result.content.orEmpty()

    assertFalse(content.contains("twine-video"), "expected no twine-video block, got: $content")
    assertFalse(content.contains("does not support video"), "got: $content")
    assertFalse(content.contains("about:blank"), "got: $content")
  }

  @Test
  fun parseHtml_withNasaFullWebpageMediaWrapper_preservesVideoThroughReadability() = runTest {
    val html =
      """
      <main class="site-main">
        <article class="post-1532292 image-article">
          <section class="p-0">
            <div class="grid-container">
              <div class="usa-article-content">
                <div class="entry-content">
                  <div class="hds-media-detail-hero">
                    <div class="grid-container padding-x-0">
                      <p class="label">APOD</p>
                      <p class="heading-22">Astronomy Picture of the Day</p>
                      <p class="media-detail-hero__subtext">
                        <a href="/apod/archive/">Discover the cosmos!</a> Each day a different image or photograph of our fascinating universe is featured, along with a brief explanation written by a professional astronomer.
                      </p>
                      <div class="media-detail-hero__media margin-bottom-6">
                        <div class="width-full hds-media-align-full hds-module wp-block-nasa-blocks-video">
                          <div class="hds-cover-wrapper flex-column">
                            <div class="hds-video-container width-full embed-container">
                              <video title="Parker: Sounds of the Solar Wind" id="nasa-plus-qmuyi" class="video-js video-player">
                                <source src="https://assets.science.nasa.gov/content/dam/science/cds/apod/apod/2026/december/SolarWindSounds_Parker.mp4" type="video/mp4">
                                <p class="vjs-no-js">To view this video please enable JavaScript.</p>
                              </video>
                            </div>
                          </div>
                          <div class="hds-media-caption hds-caption padding-y-2"></div>
                        </div>
                      </div>
                      <h1>Parker: Sounds of the Solar Wind</h1>
                      <div class="grid-row media-detail-hero__content-row">
                        <div class="grid-col-12 desktop:grid-col-6">
                          <p class="p-md margin-0 media-detail-hero__description">
                            <strong>Explanation:</strong> What does the solar wind sound like? A wind of fast moving particles blows out from our Sun, and particle impact data from NASA's Parker Solar Probe is translated into sound.
                          </p>
                        </div>
                        <div class="grid-col-12 desktop:grid-col-5">
                          <table class="media-detail-hero__meta-table width-full">
                            <tbody>
                              <tr><th>Date</th><td>December 6, 2026</td></tr>
                              <tr><th>Credit</th><td><a href="https://www.nasa.gov/">NASA</a>, <a href="https://www.jhuapl.edu/">JHUAPL</a></td></tr>
                            </tbody>
                          </table>
                        </div>
                      </div>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </section>
        </article>
      </main>
      """
        .trimIndent()

    val result =
      runner.parseHtml(
        link =
          "https://science.nasa.gov/image-article/apod-2026-december-6-parker-sounds-of-the-solar-wind/",
        content = html,
        image = "",
      )

    val content = result.content.orEmpty()

    assertTrue(content.contains("```twine-video"), "expected twine-video block, got: $content")
    assertTrue(
      content.contains(
        "https://assets.science.nasa.gov/content/dam/science/cds/apod/apod/2026/december/SolarWindSounds_Parker.mp4"
      ),
      "expected mp4 url in twine-video block, got: $content",
    )
    assertTrue(
      content.contains("Parker: Sounds of the Solar Wind"),
      "expected title in twine-video block, got: $content",
    )
    assertTrue(content.contains("\"isDirect\":true"), "expected isDirect flag, got: $content")
  }

  @Test
  fun parseHtml_withMultipleVideosInSharedWrapper_preservesBothVideos() = runTest {
    val html =
      """
      <article>
        <p>Comparing both time-lapse angles side by side highlights how quickly the solar wind stream evolves.</p>
        <div class="video-gallery">
          <div class="video-item">
            <video src="https://example.com/first.mp4" title="First angle"></video>
          </div>
          <div class="video-item">
            <video src="https://example.com/second.mp4" title="Second angle"></video>
          </div>
        </div>
        <p>Both sequences were calibrated using identical sensor gain settings.</p>
      </article>
      """
        .trimIndent()

    val result = runner.parseHtml(link = "https://example.com/article", content = html)

    val content = result.content.orEmpty()

    assertTrue(content.contains("https://example.com/first.mp4"), "got: $content")
    assertTrue(content.contains("https://example.com/second.mp4"), "got: $content")
  }

  @Test
  fun parseHtml_withDuplicateHeroYouTubeEmbed_stripsMatchingEmbedAndKeepsDescription() = runTest {
    val html =
      """
      <div>
        <iframe width="650" height="350" frameborder="0"
          src="https://www.youtube-nocookie.com/embed/KGX3NoVxPEM" allowfullscreen></iframe>
        <br><br>
        45 tonnes, 2000rpm, no brakes.
      </div>
      """
        .trimIndent()

    val result =
      runner.parseHtml(
        link = "https://www.youtube.com/watch?v=KGX3NoVxPEM",
        content = html,
        image = "https://i.ytimg.com/vi/KGX3NoVxPEM/maxresdefault.jpg",
      )

    val content = result.content.orEmpty()

    assertFalse(content.contains("twine-video"), "expected duplicate hero video stripped: $content")
    assertTrue(
      content.startsWith("45 tonnes, 2000rpm, no brakes."),
      "expected no leading blank lines before description, got: '$content'",
    )
  }

  @Test
  fun parseHtml_withDifferentYouTubeEmbedOnVideoPost_keepsDifferentEmbed() = runTest {
    val html =
      """
      <div>
        <iframe src="https://www.youtube.com/embed/KGX3NoVxPEM"></iframe>
        <p>Watch the previous episode below for full context on how this test was designed.</p>
        <iframe src="https://www.youtube.com/embed/dQw4w9WgXcQ"></iframe>
      </div>
      """
        .trimIndent()

    val result =
      runner.parseHtml(
        link = "https://www.youtube.com/watch?v=KGX3NoVxPEM",
        content = html,
        image = "https://i.ytimg.com/vi/KGX3NoVxPEM/maxresdefault.jpg",
      )

    val content = result.content.orEmpty()

    assertFalse(content.contains("KGX3NoVxPEM"), "expected hero video stripped, got: $content")
    assertTrue(content.contains("```twine-video"), "expected second video kept, got: $content")
    assertTrue(content.contains("dQw4w9WgXcQ"), "expected second video id kept, got: $content")
  }

  @Test
  fun parseHtml_withMatchingDirectVideoHeroLink_stripsDuplicateVideo() = runTest {
    val html =
      """
      <article>
        <video src="/media/demo.mp4" poster="/media/demo.jpg"></video>
        <p>A direct video post whose body repeats the same mp4 source.</p>
      </article>
      """
        .trimIndent()

    val result =
      runner.parseHtml(
        link = "https://example.com/media/demo.mp4",
        content = html,
        image = "https://example.com/media/demo.jpg",
      )

    val content = result.content.orEmpty()

    assertFalse(
      content.contains("twine-video"),
      "expected duplicate direct video stripped: $content",
    )
    assertTrue(content.contains("repeats the same mp4 source"), "got: $content")
  }
}
