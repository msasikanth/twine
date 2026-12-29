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

import androidx.compose.runtime.saveable.SaverScope
import dev.sasikanth.rss.reader.core.model.local.FeaturedPostItem
import dev.sasikanth.rss.reader.core.model.local.PostsSortOrder
import dev.sasikanth.rss.reader.core.model.local.PostsType
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.data.repository.HomeViewMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class HomeScrollRestoreTest {

  private val allowAllSaverScope = SaverScope { true }
  private val defaultLayout =
    HomeLayoutSignature(
      homeViewMode = HomeViewMode.Default,
      hasFeaturedPosts = false,
      topOffsetPx = 160,
    )
  private val featuredLayout = defaultLayout.copy(hasFeaturedPosts = true)

  @Test
  fun captureAtTopReturnsAtTopWithAndWithoutFeaturedPosts() {
    val nonFeaturedItems =
      listOf(
        VisibleListItemInfo(index = 0, key = "featured_items", offset = 0, size = 160),
        VisibleListItemInfo(index = 1, key = key("p0"), offset = 160, size = 240),
      )

    assertEquals(
      HomeScrollAnchor.AtTop,
      captureHomeScrollAnchor(
        visibleItems = nonFeaturedItems,
        firstVisibleItemIndex = 0,
        firstVisibleItemScrollOffset = 0,
        featuredPosts = emptyList(),
        settledFeaturedPage = 0,
        topOffsetPx = 160,
        layoutSignature = defaultLayout,
      ),
    )

    val featured = listOf(featuredItem("f0"), featuredItem("f1"))
    assertEquals(
      HomeScrollAnchor.AtTop,
      captureHomeScrollAnchor(
        visibleItems = nonFeaturedItems,
        firstVisibleItemIndex = 0,
        firstVisibleItemScrollOffset = 0,
        featuredPosts = featured,
        settledFeaturedPage = 0,
        topOffsetPx = 160,
        layoutSignature = featuredLayout,
      ),
    )

    val featuredItems =
      listOf(
        VisibleListItemInfo(index = 0, key = "featured_items", offset = 0, size = 560),
        VisibleListItemInfo(index = 1, key = key("p0"), offset = 560, size = 240),
      )
    val onPage1 =
      captureHomeScrollAnchor(
        visibleItems = featuredItems,
        firstVisibleItemIndex = 0,
        firstVisibleItemScrollOffset = 0,
        featuredPosts = featured,
        settledFeaturedPage = 1,
        topOffsetPx = 160,
        layoutSignature = featuredLayout,
      )
    val featuredAnchor = assertIs<HomeScrollAnchor.Featured>(onPage1)
    assertEquals("f1", featuredAnchor.postId)
    assertEquals(1, featuredAnchor.pageIndex)
    assertEquals(0, featuredAnchor.scrollOffsetPx)
  }

  @Test
  fun partialScrollInsideTopSpacerCapturesAndRestoresExactScrollWithoutJumpingToIndex1() {
    val topOffset = 160
    val scroll = 64
    val visibleItems =
      listOf(
        VisibleListItemInfo(index = 0, key = "featured_items", offset = -scroll, size = topOffset),
        VisibleListItemInfo(index = 1, key = key("p0"), offset = topOffset - scroll, size = 240),
        VisibleListItemInfo(index = 2, key = key("p1"), offset = 400 - scroll, size = 240),
      )

    val anchor =
      captureHomeScrollAnchor(
        visibleItems = visibleItems,
        firstVisibleItemIndex = 0,
        firstVisibleItemScrollOffset = scroll,
        featuredPosts = emptyList(),
        settledFeaturedPage = 0,
        topOffsetPx = topOffset,
        layoutSignature = defaultLayout,
      )
    val postAnchor = assertIs<HomeScrollAnchor.Post>(anchor)
    assertEquals("p0", postAnchor.postId)
    assertEquals(-scroll, postAnchor.offsetFromTopBarPx)
    assertEquals(listOf("p1"), postAnchor.candidatePostIdsBelow)

    val (targetIndex, targetOffset) =
      computeListScrollTarget(
        targetListIndex = 1,
        topOffsetPx = topOffset,
        offsetFromTopBarPx = postAnchor.offsetFromTopBarPx,
        hasFeaturedPosts = false,
      )
    assertEquals(0, targetIndex)
    assertEquals(scroll, targetOffset)
  }

  @Test
  fun computeListScrollTargetAligningFirstPostWithoutFeaturedStaysAtTop() {
    assertEquals(
      0 to 0,
      computeListScrollTarget(
        targetListIndex = 1,
        topOffsetPx = 160,
        offsetFromTopBarPx = 0,
        hasFeaturedPosts = false,
      ),
    )
    assertEquals(
      0 to 0,
      computeListScrollTarget(
        targetListIndex = 1,
        topOffsetPx = 160,
        offsetFromTopBarPx = 12,
        hasFeaturedPosts = false,
      ),
    )
    assertEquals(
      1 to 40,
      computeListScrollTarget(
        targetListIndex = 1,
        topOffsetPx = 160,
        offsetFromTopBarPx = -200,
        hasFeaturedPosts = false,
      ),
    )
    assertEquals(
      1 to -160,
      computeListScrollTarget(
        targetListIndex = 1,
        topOffsetPx = 160,
        offsetFromTopBarPx = 0,
        hasFeaturedPosts = true,
      ),
    )
  }

  @Test
  fun captureSkipsPostCompletelyHiddenBehindTopAppBar() {
    val visibleItems =
      listOf(
        VisibleListItemInfo(index = 3, key = key("p2"), offset = -40, size = 180),
        VisibleListItemInfo(index = 4, key = key("p3"), offset = 140, size = 220),
        VisibleListItemInfo(index = 5, key = key("p4"), offset = 360, size = 220),
      )

    val anchor =
      captureHomeScrollAnchor(
        visibleItems = visibleItems,
        firstVisibleItemIndex = 3,
        firstVisibleItemScrollOffset = 40,
        featuredPosts = emptyList(),
        settledFeaturedPage = 0,
        topOffsetPx = 160,
        layoutSignature = defaultLayout,
      )
    val postAnchor = assertIs<HomeScrollAnchor.Post>(anchor)
    assertEquals("p3", postAnchor.postId)
    assertEquals(-20, postAnchor.offsetFromTopBarPx)
    assertEquals(listOf("p4"), postAnchor.candidatePostIdsBelow)
  }

  @Test
  fun isAnchorAlreadyAppliedChecksLayoutSignatureAndTolerance() {
    val visibleItems =
      listOf(
        VisibleListItemInfo(index = 0, key = "featured_items", offset = 0, size = 160),
        VisibleListItemInfo(index = 1, key = key("p0"), offset = 160, size = 240),
      )

    assertTrue(
      isAnchorAlreadyApplied(
        anchor = HomeScrollAnchor.AtTop,
        firstVisibleItemIndex = 0,
        firstVisibleItemScrollOffset = 0,
        visibleItems = visibleItems,
        featuredPosts = emptyList(),
        currentFeaturedPage = 0,
        topOffsetPx = 160,
        currentLayoutSignature = defaultLayout,
      )
    )

    val postAnchor =
      HomeScrollAnchor.Post(
        postId = "p0",
        fallbackHomeIndex = 0,
        offsetFromTopBarPx = 0,
        layoutSignature = defaultLayout,
      )
    assertTrue(
      isAnchorAlreadyApplied(
        anchor = postAnchor,
        firstVisibleItemIndex = 0,
        firstVisibleItemScrollOffset = 0,
        visibleItems = visibleItems,
        featuredPosts = emptyList(),
        currentFeaturedPage = 0,
        topOffsetPx = 160,
        currentLayoutSignature = defaultLayout,
      )
    )
    assertFalse(
      isAnchorAlreadyApplied(
        anchor = postAnchor,
        firstVisibleItemIndex = 0,
        firstVisibleItemScrollOffset = 0,
        visibleItems = visibleItems,
        featuredPosts = emptyList(),
        currentFeaturedPage = 0,
        topOffsetPx = 160,
        currentLayoutSignature = defaultLayout.copy(homeViewMode = HomeViewMode.Compact),
      )
    )
  }

  @Test
  fun unobstructedViewportIncludesBottomThirdAboveActualBottomChrome() {
    val visibleItems = listOf(1 to (160..420), 2 to (420..700), 3 to (700..960), 4 to (960..1200))

    assertTrue(
      isItemInUnobstructedViewport(
        visibleItems = visibleItems,
        targetIndex = 3,
        viewportTop = 160,
        viewportBottom = 1000,
      )
    )
    assertFalse(
      isItemInUnobstructedViewport(
        visibleItems = visibleItems,
        targetIndex = 4,
        viewportTop = 160,
        viewportBottom = 1000,
      )
    )
  }

  @Test
  fun resolveSurvivorCandidateIndexPicksFirstSurvivingPost() {
    val featured = listOf(featuredItem("f0"))
    val loaded = listOf(samplePost("p2"), samplePost("p3"))

    val hitFeatured =
      resolveSurvivorCandidateIndex(
        candidatePostIdsBelow = listOf("gone", "f0", "p2"),
        featuredPosts = featured,
        loadedItems = loaded,
        placeholdersBefore = 0,
      )
    assertEquals(AnchorScrollDestination.Featured(0), hitFeatured)

    val hitList =
      resolveSurvivorCandidateIndex(
        candidatePostIdsBelow = listOf("gone", "p3"),
        featuredPosts = featured,
        loadedItems = loaded,
        placeholdersBefore = 5,
      )
    assertEquals(AnchorScrollDestination.ListItem(listIndex = 7, hasFeaturedPosts = true), hitList)

    assertNull(
      resolveSurvivorCandidateIndex(
        candidatePostIdsBelow = listOf("gone1", "gone2"),
        featuredPosts = emptyList(),
        loadedItems = loaded,
        placeholdersBefore = 0,
      )
    )
  }

  @Test
  fun saversRoundTripAllAnchorVariantsAndQueryKey() {
    val anchors =
      listOf(
        HomeScrollAnchor.AtTop,
        HomeScrollAnchor.Featured(
          postId = "f2",
          pageIndex = 2,
          scrollOffsetPx = 42,
          candidatePostIdsBelow = listOf("f3", "p0"),
          layoutSignature = featuredLayout,
        ),
        HomeScrollAnchor.Post(
          postId = "p9",
          fallbackHomeIndex = 12,
          offsetFromTopBarPx = -38,
          candidatePostIdsBelow = listOf("p10", "p11"),
          layoutSignature = defaultLayout,
        ),
      )

    anchors.forEach { original ->
      val saved = with(HomeScrollAnchorSaver) { allowAllSaverScope.save(original) }!!
      assertIs<ArrayList<*>>(saved)
      val restored = HomeScrollAnchorSaver.restore(saved)
      assertEquals(original, restored)
    }

    val queryKey =
      HomeFeedQueryKey(
        activeSourceId = "feed-1",
        postsType = PostsType.UNREAD,
        postsSortOrder = PostsSortOrder.Oldest,
      )
    val savedKey = with(HomeFeedQueryKeySaver) { allowAllSaverScope.save(queryKey) }!!
    assertIs<ArrayList<*>>(savedKey)
    assertEquals(queryKey, HomeFeedQueryKeySaver.restore(savedKey))

    val savedNullKey = with(HomeFeedQueryKeySaver) { allowAllSaverScope.save(null) }
    assertNull(savedNullKey)
  }

  @Test
  fun shouldResetScrollForVersionIgnoresLowerAndEqualVersions() {
    assertFalse(shouldResetScrollForVersion(currentResetVersion = 0, lastHandledResetVersion = 2))
    assertFalse(shouldResetScrollForVersion(currentResetVersion = 1, lastHandledResetVersion = 1))
    assertTrue(shouldResetScrollForVersion(currentResetVersion = 2, lastHandledResetVersion = 1))
  }

  @Test
  fun isExitingFeaturedPostVisibleMatchesActivePageAtTopOnly() {
    val featured = listOf(featuredItem("f0"), featuredItem("f1"), featuredItem("f2"))

    assertTrue(
      isExitingFeaturedPostVisible(
        postId = "f2",
        featuredPosts = featured,
        firstVisibleItemIndex = 0,
        currentActualFeaturedPage = 2,
      )
    )
    assertFalse(
      isExitingFeaturedPostVisible(
        postId = "f2",
        featuredPosts = featured,
        firstVisibleItemIndex = 0,
        currentActualFeaturedPage = 0,
      )
    )
    assertFalse(
      isExitingFeaturedPostVisible(
        postId = "f2",
        featuredPosts = featured,
        firstVisibleItemIndex = 1,
        currentActualFeaturedPage = 2,
      )
    )
    assertFalse(
      isExitingFeaturedPostVisible(
        postId = "missing",
        featuredPosts = featured,
        firstVisibleItemIndex = 0,
        currentActualFeaturedPage = 0,
      )
    )
  }

  private fun key(postId: String): String = PostListKey.encode(samplePost(postId))

  private fun featuredItem(postId: String): FeaturedPostItem =
    FeaturedPostItem(resolvedPost = samplePost(postId), seedColor = null)

  private fun samplePost(id: String): ResolvedPost =
    ResolvedPost(
      id = id,
      sourceId = "source-1",
      title = "Title $id",
      description = "Description",
      imageUrl = null,
      audioUrl = null,
      date = Instant.fromEpochMilliseconds(0),
      createdAt = Instant.fromEpochMilliseconds(0),
      link = "https://example.com/$id",
      commentsLink = null,
      flags = emptySet(),
      feedName = "Feed",
      feedIcon = "",
      feedHomepageLink = "https://example.com",
      alwaysFetchFullArticle = false,
      showFeedFavIcon = true,
    )
}
