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

import dev.sasikanth.rss.reader.app.readerMatchesExitingList
import dev.sasikanth.rss.reader.core.model.local.PostFlag
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class PostListExitSelectionTest {

  private fun post(id: String, read: Boolean = false): ResolvedPost =
    ResolvedPost(
      id = id,
      sourceId = "source-1",
      title = "Title $id",
      description = "Description $id",
      imageUrl = null,
      audioUrl = null,
      date = Instant.fromEpochMilliseconds(0),
      createdAt = Instant.fromEpochMilliseconds(0),
      link = "https://example.com/$id",
      commentsLink = null,
      flags = if (read) setOf(PostFlag.Read) else emptySet(),
      feedName = "Feed",
      feedIcon = "",
      feedHomepageLink = "https://example.com",
      alwaysFetchFullArticle = false,
      showFeedFavIcon = true,
    )

  @Test
  fun nonActiveExitingPostKeepsCurrentReader() {
    val items = listOf(post("p-0"), post("p-1"), post("p-2"))

    val decision =
      resolveReaderExitDecision(
        placeholdersBefore = 0,
        items = items,
        activeReaderPostId = "p-0",
        newlyExitingPostIds = setOf("p-1"),
        requireUnread = true,
      )

    assertEquals(ReaderExitDecision.KeepCurrent, decision)
  }

  @Test
  fun activeExitingPostAdvancesToNextUnreadPostWithAdjustedGlobalIndex() {
    val items = listOf(post("p-10"), post("p-11"), post("p-12"), post("p-13"))

    val decision =
      resolveReaderExitDecision(
        placeholdersBefore = 10,
        items = items,
        activeReaderPostId = "p-11",
        newlyExitingPostIds = setOf("p-11"),
        requireUnread = true,
      )

    assertEquals(ReaderExitDecision.AdvanceTo(index = 11, post = items[2]), decision)
  }

  @Test
  fun activeExitingPostSkipsSessionPinnedReadAndAlreadyExitingNeighbors() {
    val items = listOf(post("p-0"), post("p-1"), post("p-2", read = true), post("p-3"), post("p-4"))

    val decision =
      resolveReaderExitDecision(
        placeholdersBefore = 0,
        items = items,
        activeReaderPostId = "p-1",
        newlyExitingPostIds = setOf("p-1"),
        alreadyExitingPostIds = setOf("p-3"),
        requireUnread = true,
      )

    assertEquals(ReaderExitDecision.AdvanceTo(index = 2, post = items[4]), decision)
  }

  @Test
  fun activeExitingPostAtEndFallsBackToPreviousSurvivingPost() {
    val items = listOf(post("p-0"), post("p-1"), post("p-2"))

    val decision =
      resolveReaderExitDecision(
        placeholdersBefore = 4,
        items = items,
        activeReaderPostId = "p-2",
        newlyExitingPostIds = setOf("p-2"),
        requireUnread = true,
      )

    assertEquals(ReaderExitDecision.AdvanceTo(index = 5, post = items[1]), decision)
  }

  @Test
  fun lastUnreadPostExitingClosesReaderEvenWhenSessionPinnedReadPostsRemain() {
    val items = listOf(post("p-0", read = true), post("p-1"))

    val decision =
      resolveReaderExitDecision(
        placeholdersBefore = 0,
        items = items,
        activeReaderPostId = "p-1",
        newlyExitingPostIds = setOf("p-1"),
        requireUnread = true,
      )

    assertEquals(ReaderExitDecision.CloseReader, decision)
  }

  @Test
  fun markAboveWithOffscreenActivePostAdvancesToAnchorAtIndexZero() {
    val items = listOf(post("p-18"), post("p-19"), post("p-20"), post("p-21"))

    val decision =
      resolveReaderExitDecision(
        placeholdersBefore = 18,
        items = items,
        activeReaderPostId = "p-2",
        newlyExitingPostIds = (0..19).map { "p-$it" }.toSet(),
        requireUnread = true,
        anchorPostId = "p-20",
        allBeforeAnchorRemoved = true,
      )

    assertEquals(ReaderExitDecision.AdvanceTo(index = 0, post = items[2]), decision)
  }

  @Test
  fun markBelowWithOffscreenActivePostAdvancesToAnchor() {
    val items = listOf(post("p-0"), post("p-1"), post("p-2"), post("p-3"))

    val decision =
      resolveReaderExitDecision(
        placeholdersBefore = 0,
        items = items,
        activeReaderPostId = "p-50",
        newlyExitingPostIds = (2..60).map { "p-$it" }.toSet(),
        requireUnread = true,
        anchorPostId = "p-1",
      )

    assertEquals(ReaderExitDecision.AdvanceTo(index = 1, post = items[1]), decision)
  }

  @Test
  fun readerOriginMatchingScopesExitDecisionsToMatchingList() {
    assertTrue(readerMatchesExitingList(FromScreen.Home, FromScreen.Home))
    assertTrue(readerMatchesExitingList(FromScreen.AudioPlayer, FromScreen.Home))
    assertTrue(readerMatchesExitingList(FromScreen.UnreadWidget, FromScreen.Home))
    assertFalse(readerMatchesExitingList(FromScreen.Bookmarks, FromScreen.Home))

    val searchA = FromScreen.Search(searchQuery = "kotlin", sortOrder = SearchSortOrder.Relevance)
    val searchB = FromScreen.Search(searchQuery = "compose", sortOrder = SearchSortOrder.Newest)
    assertTrue(readerMatchesExitingList(searchA, searchB))
    assertFalse(readerMatchesExitingList(FromScreen.Home, searchB))

    assertTrue(readerMatchesExitingList(FromScreen.Bookmarks, FromScreen.Bookmarks))
    assertTrue(readerMatchesExitingList(FromScreen.Downloads, FromScreen.Downloads))
    assertFalse(readerMatchesExitingList(FromScreen.Downloads, FromScreen.Bookmarks))
  }
}
