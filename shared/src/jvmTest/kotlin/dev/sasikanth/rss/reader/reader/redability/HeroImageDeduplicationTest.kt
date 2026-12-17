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

class HeroImageDeduplicationTest {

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
  fun parseHtml_withResponsiveSrcsetHeroImage_stripsDuplicateAndKeepsBodyImage() = runTest {
    val html =
      """
      <article>
        <figure>
          <picture>
            <source srcset="https://example.com/wp-content/uploads/2026/12/hovercraft-1600x900.webp 1600w">
            <img
              src="https://example.com/wp-content/uploads/2026/12/hovercraft-800x450.jpg"
              srcset="https://example.com/wp-content/uploads/2026/12/hovercraft-800x450.jpg 800w, https://example.com/wp-content/uploads/2026/12/hovercraft-1600x900.jpg 1600w"
              alt="Hovercraft on the beach">
          </picture>
        </figure>
        <p>First paragraph of the story describing how the hovercraft crosses the Solent even in rough seas.</p>
        <img src="https://example.com/wp-content/uploads/2026/12/cockpit-controls.jpg" alt="Cockpit">
      </article>
      """
        .trimIndent()

    val result =
      runner.parseHtml(
        link = "https://example.com/posts/hovercraft",
        content = html,
        image = "https://example.com/wp-content/uploads/2026/12/hovercraft-1024x576.jpg",
      )

    val content = result.content.orEmpty()

    assertFalse(content.contains("hovercraft-"), "expected hero image stripped, got: $content")
    assertFalse(
      content.contains("Hovercraft on the beach"),
      "expected hero image alt stripped, got: $content",
    )
    assertTrue(content.contains("cockpit-controls.jpg"), "expected body image kept, got: $content")
  }

  @Test
  fun parseHtml_withSubstackAndThumborProxiedHeroImages_stripsDuplicate() = runTest {
    val substackHtml =
      """
      <article>
        <figure>
          <img src="https://substackcdn.com/image/fetch/w_1456,c_limit,f_webp,q_auto:good/https%3A%2F%2Fsubstack-post-media.s3.amazonaws.com%2Fpublic%2Fimages%2Fabc12345.jpeg" alt="Lead">
        </figure>
        <p>Substack articles frequently wrap the same underlying S3 image in different fetch transforms.</p>
      </article>
      """
        .trimIndent()

    val substackResult =
      runner.parseHtml(
        link = "https://example.substack.com/p/test",
        content = substackHtml,
        image =
          "https://substackcdn.com/image/fetch/w_1200,c_limit,f_auto/https%3A%2F%2Fsubstack-post-media.s3.amazonaws.com%2Fpublic%2Fimages%2Fabc12345.jpeg",
      )

    assertFalse(
      substackResult.content.orEmpty().contains("abc12345"),
      "expected proxied Substack hero stripped, got: ${substackResult.content}",
    )

    val voxHtml =
      """
      <article>
        <figure>
          <img src="https://cdn.vox-cdn.com/thumbor/SECOND_SIG/0x0:2000x1333/1200x800/filters:focal(1000x666:1001x667)/cdn.vox-cdn.com/uploads/chorus_image/image/73510530/ss_c578.0.jpg" alt="Vox">
        </figure>
        <p>Thumbor CDN signatures and crop dimensions vary between the RSS hero and the article body.</p>
      </article>
      """
        .trimIndent()

    val voxResult =
      runner.parseHtml(
        link = "https://www.theverge.com/2026/12/test",
        content = voxHtml,
        image =
          "https://cdn.vox-cdn.com/thumbor/FIRST_SIG/0x0:2000x1333/1310x873/cdn.vox-cdn.com/uploads/chorus_image/image/73510530/ss_c578.0.jpg",
      )

    assertFalse(
      voxResult.content.orEmpty().contains("ss_c578.0"),
      "expected Thumbor hero stripped, got: ${voxResult.content}",
    )
  }

  @Test
  fun parseHtml_withYouTubeThumbnailUpgrade_stripsDuplicateThumbnailImg() = runTest {
    val html =
      """
      <div>
        <img src="https://i4.ytimg.com/vi/KGX3NoVxPEM/hqdefault.jpg" alt="Thumbnail">
        <p>45 tonnes, 2000rpm, no brakes.</p>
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

    assertFalse(
      content.contains("hqdefault.jpg"),
      "expected hqdefault thumbnail stripped: $content",
    )
    assertTrue(content.contains("45 tonnes, 2000rpm, no brakes."), "got: $content")
  }

  @Test
  fun parseHtml_withLeadingHeroOnDifferentCdnHost_stripsMatchingStemOnlyWhenLeading() = runTest {
    val leadingHtml =
      """
      <article>
        <figure><img src="https://images.cdn-b.example/v3/solent-hovercraft-launch-1200x675.webp" alt="Lead"></figure>
        <p>The hovercraft departs Southsea every thirty minutes throughout the winter schedule.</p>
      </article>
      """
        .trimIndent()

    val leadingResult =
      runner.parseHtml(
        link = "https://example.com/story",
        content = leadingHtml,
        image = "https://media.cdn-a.example/rss/solent-hovercraft-launch.jpg",
      )

    assertFalse(
      leadingResult.content.orEmpty().contains("solent-hovercraft-launch"),
      "expected leading hero with matching stem stripped, got: ${leadingResult.content}",
    )

    val nonLeadingHtml =
      """
      <article>
        <p>Opening paragraph before any image appears in the article body.</p>
        <figure><img src="https://images.cdn-b.example/other/solent-hovercraft-launch.jpg" alt="Inline"></figure>
      </article>
      """
        .trimIndent()

    val nonLeadingResult =
      runner.parseHtml(
        link = "https://example.com/story",
        content = nonLeadingHtml,
        image = "https://media.cdn-a.example/rss/solent-hovercraft-launch.jpg",
      )

    assertTrue(
      nonLeadingResult.content.orEmpty().contains("solent-hovercraft-launch"),
      "expected non-leading image on different path to be preserved, got: ${nonLeadingResult.content}",
    )
  }
}
