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

package dev.sasikanth.rss.reader.home.ui

import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.utils.CompactDurationParts
import dev.sasikanth.rss.reader.utils.splitCompactDuration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class PostDurationMetadataTest {

  @Test
  fun splitCompactDurationFormatsAndRoundsBoundaries() {
    assertNull(splitCompactDuration(-1_000L))
    assertNull(splitCompactDuration(0L))
    assertEquals(CompactDurationParts.LessThanMinute, splitCompactDuration(1L))
    assertEquals(CompactDurationParts.LessThanMinute, splitCompactDuration(59_999L))
    assertEquals(CompactDurationParts.Minutes(1L), splitCompactDuration(60_000L))
    assertEquals(CompactDurationParts.Minutes(1L), splitCompactDuration(89_000L))
    assertEquals(CompactDurationParts.Minutes(2L), splitCompactDuration(90_000L))
    assertEquals(CompactDurationParts.Minutes(45L), splitCompactDuration(45 * 60_000L))
    assertEquals(CompactDurationParts.Hours(1L), splitCompactDuration((59 * 60 + 30) * 1_000L))
    assertEquals(CompactDurationParts.Hours(1L), splitCompactDuration((60 * 60 + 29) * 1_000L))
    assertEquals(
      CompactDurationParts.HoursAndMinutes(1L, 12L),
      splitCompactDuration((72 * 60) * 1_000L),
    )
  }

  @Test
  fun resolveDurationMetadataHandlesArticlesPodcastsAndVideos() {
    val articleWithReadingTime = samplePost(feedContentReadingTime = 5)
    assertEquals(
      PostDurationMetadata.ReadingTime(5),
      articleWithReadingTime.resolveDurationMetadata(),
    )
    assertEquals(
      PostDurationMetadata.ReadingTime(12),
      articleWithReadingTime.resolveDurationMetadata(readingTimeOverride = 12),
    )
    assertEquals(
      PostDurationMetadata.None,
      articleWithReadingTime.resolveDurationMetadata(readingTimeOverride = 0),
    )

    val articleWithoutReadingTime = samplePost(feedContentReadingTime = 0)
    assertEquals(PostDurationMetadata.None, articleWithoutReadingTime.resolveDurationMetadata())

    val podcastWithDuration =
      samplePost(
        audioUrl = "https://example.com/ep.mp3",
        audioDuration = 4_523_000L,
        feedContentReadingTime = 3,
      )
    assertEquals(
      PostDurationMetadata.AudioDuration(4_523_000L),
      podcastWithDuration.resolveDurationMetadata(),
    )

    val podcastWithoutDuration =
      samplePost(
        audioUrl = "https://example.com/ep.mp3",
        audioDuration = 0L,
        feedContentReadingTime = 3,
      )
    assertEquals(PostDurationMetadata.None, podcastWithoutDuration.resolveDurationMetadata())

    val youtubeVideo =
      samplePost(link = "https://www.youtube.com/watch?v=dQw4w9WgXcQ", feedContentReadingTime = 2)
    assertEquals(PostDurationMetadata.None, youtubeVideo.resolveDurationMetadata())

    val vimeoVideo = samplePost(link = "https://vimeo.com/123456789", feedContentReadingTime = 2)
    assertEquals(PostDurationMetadata.None, vimeoVideo.resolveDurationMetadata())

    val directVideo = samplePost(link = "https://example.com/video.mp4", feedContentReadingTime = 2)
    assertEquals(PostDurationMetadata.None, directVideo.resolveDurationMetadata())
  }

  private fun samplePost(
    link: String = "https://example.com/article",
    audioUrl: String? = null,
    audioDuration: Long = 0L,
    feedContentReadingTime: Int? = null,
  ): ResolvedPost {
    val instant = Instant.fromEpochMilliseconds(0L)
    return ResolvedPost(
      id = "id",
      sourceId = "source",
      title = "Title",
      description = "Description",
      link = link,
      imageUrl = null,
      audioUrl = audioUrl,
      date = instant,
      createdAt = instant,
      commentsLink = null,
      flags = emptySet(),
      feedName = "Feed",
      feedIcon = "",
      feedHomepageLink = "",
      alwaysFetchFullArticle = false,
      showFeedFavIcon = false,
      feedContentReadingTime = feedContentReadingTime,
      audioDuration = audioDuration,
    )
  }
}
