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

package dev.sasikanth.rss.reader.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.home.ui.shouldSkipFeaturedPostRestoreScroll
import dev.sasikanth.rss.reader.home.ui.shouldSkipListPostRestoreScroll
import dev.sasikanth.rss.reader.home.ui.shouldWaitForPostsBeforeRestoreScroll
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen
import dev.sasikanth.rss.reader.reader.ui.resolveEffectiveReaderPageCount
import dev.sasikanth.rss.reader.reader.ui.resolveReaderPagePost
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class PostSharedTransitionTest {

  @Test
  fun fromScreenMapsToExpectedSharedElementScope() {
    assertEquals(PostSharedElementScope.Home, FromScreen.Home.toSharedElementScope())
    assertEquals(PostSharedElementScope.Bookmarks, FromScreen.Bookmarks.toSharedElementScope())
    assertEquals(PostSharedElementScope.Downloads, FromScreen.Downloads.toSharedElementScope())
    assertEquals(
      PostSharedElementScope.Search,
      FromScreen.Search("kotlin", SearchSortOrder.Newest).toSharedElementScope(),
    )
    assertNull(FromScreen.UnreadWidget.toSharedElementScope())
    assertNull(FromScreen.AudioPlayer.toSharedElementScope())
  }

  @Test
  fun sharedElementKeysAreUniqueAcrossScopesAndDisjointFromImageViewer() {
    val postId = "post-42"
    val imageUrl = "https://example.com/hero.jpg"
    val keys =
      PostSharedElementScope.entries.map { scope -> postImageSharedElementKey(scope, postId) }

    assertEquals(PostSharedElementScope.entries.size, keys.toSet().size)
    assertFalse(keys.contains("header:$postId:$imageUrl"))
    assertFalse(keys.contains("podcast-hero:$postId:$imageUrl"))
    assertFalse(keys.contains(FLOATING_BOTTOM_BAR_SHARED_KEY))
  }

  @Test
  fun postSharedTransitionStateManagesInitialPostAndSourceCornerRadius() {
    val state = PostSharedTransitionState()
    val post = samplePost(id = "post-1")

    state.onPostSelected(post)
    assertEquals(post, state.initialPostFor("post-1"))
    assertNull(state.initialPostFor("post-2"))

    state.clearInitialPost()
    assertNull(state.initialPostFor("post-1"))

    assertEquals(16.dp, state.sourceImageCornerRadiusFor("post-1"))
    state.registerSourceImageCornerRadius("post-1", 12.dp)
    assertEquals(12.dp, state.sourceImageCornerRadiusFor("post-1"))

    // Unregistering a stale corner radius must not clobber the newer registered value.
    state.registerSourceImageCornerRadius("post-1", 28.dp)
    state.unregisterSourceImageCornerRadius("post-1", 12.dp)
    assertEquals(28.dp, state.sourceImageCornerRadiusFor("post-1"))

    state.unregisterSourceImageCornerRadius("post-1", 28.dp)
    assertEquals(16.dp, state.sourceImageCornerRadiusFor("post-1"))

    val thumbnailAnchor = Offset(0.84f, 0.71f)
    val podcastPost = samplePost(id = "podcast-1", audioUrl = "https://example.com/ep.mp3")
    state.registerSourceImageAnchor(podcastPost.id, thumbnailAnchor)
    state.onPostSelected(podcastPost)
    assertEquals(thumbnailAnchor, state.washStartAnchor)
    assertEquals(podcastPost.predictedReaderHeroAnchor(), state.washEndAnchor)

    val measuredHeroAnchor = Offset(0.50f, 0.29f)
    state.updateActiveTargetImageAnchor(podcastPost.id, measuredHeroAnchor)
    assertEquals(measuredHeroAnchor, state.washEndAnchor)
    assertEquals(thumbnailAnchor, state.washStartAnchor)

    state.clearInitialPost()
    assertEquals(DefaultWashPushStartAnchor, state.washStartAnchor)
    assertEquals(DefaultWashPushEndAnchor, state.washEndAnchor)

    assertFalse(state.isMainReaderTransition)
    state.isMainComposed = true
    assertFalse(state.isMainReaderTransition)
    state.isTopScreenMainOrReader = true
    assertTrue(state.isMainReaderTransition)
    state.isMainComposed = false
    assertFalse(state.isMainReaderTransition)

    var topScreenIsMainOrReader = false
    val providerBackedState =
      PostSharedTransitionState(isTopScreenMainOrReaderProvider = { topScreenIsMainOrReader })
    providerBackedState.isMainComposed = true
    assertFalse(providerBackedState.isMainReaderTransition)
    topScreenIsMainOrReader = true
    assertTrue(providerBackedState.isMainReaderTransition)
    topScreenIsMainOrReader = false
    assertFalse(providerBackedState.isMainReaderTransition)
    topScreenIsMainOrReader = true
    assertTrue(providerBackedState.isMainReaderTransition)
  }

  @Test
  fun postSharedTransitionStateRefCountsMainCompositionAcrossOverlappingScenes() {
    val state = PostSharedTransitionState(isTopScreenMainOrReaderProvider = { true })

    assertFalse(state.isMainComposed)
    assertFalse(state.isMainReaderTransition)

    state.onMainComposed()
    state.onMainComposed()
    assertTrue(state.isMainComposed)
    assertTrue(state.isMainReaderTransition)

    state.onMainDisposed()
    assertTrue(state.isMainComposed)
    assertTrue(state.isMainReaderTransition)

    state.onMainDisposed()
    assertFalse(state.isMainComposed)
    assertFalse(state.isMainReaderTransition)

    // Extra disposal must clamp at 0 and not underflow.
    state.onMainDisposed()
    state.onMainComposed()
    assertTrue(state.isMainComposed)
  }

  @Test
  fun readerHeroCornerRadiusMatchesContentTypeAndAspectRatio() {
    assertEquals(
      28.dp,
      samplePost(imageUrl = "https://example.com/cover.jpg").readerHeroCornerRadius(),
    )
    assertEquals(
      24.dp,
      samplePost(
          imageUrl = "https://example.com/cover.jpg",
          audioUrl = "https://example.com/ep.mp3",
        )
        .readerHeroCornerRadius(),
    )
    assertEquals(
      20.dp,
      samplePost(
          link = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
          imageUrl = "https://example.com/cover.jpg",
        )
        .readerHeroCornerRadius(),
    )
  }

  @Test
  fun resolveEffectiveReaderPageCountAndPagePostSupportFrameZeroHandoff() {
    val initialPost = samplePost(id = "post-5")

    assertEquals(
      0,
      resolveEffectiveReaderPageCount(0, initialPostIndex = 5, hasInitialPost = false),
    )
    assertEquals(6, resolveEffectiveReaderPageCount(0, initialPostIndex = 5, hasInitialPost = true))
    assertEquals(
      25,
      resolveEffectiveReaderPageCount(
        pagedItemCount = 25,
        initialPostIndex = 5,
        hasInitialPost = true,
      ),
    )

    assertEquals(
      initialPost,
      resolveReaderPagePost(
        page = 5,
        pagedItemCount = 0,
        getPagedPost = { null },
        initialPost = initialPost,
        targetInitialPage = 5,
      ),
    )
    assertNull(
      resolveReaderPagePost(
        page = 4,
        pagedItemCount = 0,
        getPagedPost = { null },
        initialPost = initialPost,
        targetInitialPage = 5,
      )
    )

    val loadedPost = samplePost(id = "post-5-loaded")
    assertEquals(
      loadedPost,
      resolveReaderPagePost(
        page = 5,
        pagedItemCount = 10,
        getPagedPost = { if (it == 5) loadedPost else null },
        initialPost = initialPost,
        targetInitialPage = 5,
      ),
    )
    assertEquals(
      initialPost,
      resolveReaderPagePost(
        page = 5,
        pagedItemCount = 10,
        getPagedPost = { null },
        initialPost = initialPost,
        targetInitialPage = 5,
      ),
    )
  }

  @Test
  fun homeScrollRestoreSkipsOnlyWhenVisibleAndNoExplicitScrollOffset() {
    val visibleItems = listOf(1 to (100..300), 2 to (300..550), 3 to (550..900))

    assertTrue(
      shouldSkipListPostRestoreScroll(
        savedScrollOffset = null,
        targetIndex = 2,
        visibleItems = visibleItems,
        viewportTop = 100,
        viewportBottom = 800,
      )
    )
    assertFalse(
      shouldSkipListPostRestoreScroll(
        savedScrollOffset = null,
        targetIndex = 3,
        visibleItems = visibleItems,
        viewportTop = 100,
        viewportBottom = 800,
      )
    )
    assertFalse(
      shouldSkipListPostRestoreScroll(
        savedScrollOffset = null,
        targetIndex = 1,
        visibleItems = visibleItems,
        viewportTop = 150,
        viewportBottom = 800,
      )
    )
    assertFalse(
      shouldSkipListPostRestoreScroll(
        savedScrollOffset = 120,
        targetIndex = 2,
        visibleItems = visibleItems,
        viewportTop = 100,
        viewportBottom = 800,
      )
    )
    assertFalse(
      shouldSkipListPostRestoreScroll(
        savedScrollOffset = null,
        targetIndex = 4,
        visibleItems = visibleItems,
        viewportTop = 100,
        viewportBottom = 800,
      )
    )

    assertTrue(
      shouldSkipFeaturedPostRestoreScroll(
        savedScrollOffset = null,
        firstVisibleItemIndex = 0,
        currentFeaturedPage = 2,
        targetFeaturedIndex = 2,
      )
    )
    assertFalse(
      shouldSkipFeaturedPostRestoreScroll(
        savedScrollOffset = null,
        firstVisibleItemIndex = 1,
        currentFeaturedPage = 2,
        targetFeaturedIndex = 2,
      )
    )
    assertFalse(
      shouldSkipFeaturedPostRestoreScroll(
        savedScrollOffset = 50,
        firstVisibleItemIndex = 0,
        currentFeaturedPage = 2,
        targetFeaturedIndex = 2,
      )
    )

    assertFalse(
      shouldWaitForPostsBeforeRestoreScroll(targetIsFeatured = true, savedScrollOffset = null)
    )
    assertFalse(
      shouldWaitForPostsBeforeRestoreScroll(targetIsFeatured = true, savedScrollOffset = 0)
    )
    assertTrue(
      shouldWaitForPostsBeforeRestoreScroll(targetIsFeatured = true, savedScrollOffset = -1407)
    )
    assertTrue(
      shouldWaitForPostsBeforeRestoreScroll(targetIsFeatured = false, savedScrollOffset = null)
    )
  }

  @Test
  fun retainedSourceCornerRadiiAndActivePostIdSurviveSourceDisposalUntilCleared() {
    val state = PostSharedTransitionState()
    val post1 = samplePost(id = "post-1")
    val post2 = samplePost(id = "post-2")

    state.registerSourceImageCornerRadius(post1.id, 28.dp)
    state.registerSourceImageCornerRadius(post2.id, 12.dp)
    state.onPostSelected(post1)

    assertEquals(post1.id, state.activePostId)

    // Simulating Main disposal while Reader is open must retain corner radii for return transition.
    state.unregisterSourceImageCornerRadius(post1.id, 28.dp)
    state.unregisterSourceImageCornerRadius(post2.id, 12.dp)
    assertEquals(28.dp, state.sourceImageCornerRadiusFor(post1.id))
    assertEquals(12.dp, state.sourceImageCornerRadiusFor(post2.id))

    // Swiping in Reader updates activePostId.
    state.onActiveReaderPostChanged(post2.id)
    assertEquals(post2.id, state.activePostId)

    // Returning to idle clears retained corner radii and activePostId.
    state.clearInitialPost()
    assertNull(state.activePostId)
    assertEquals(16.dp, state.sourceImageCornerRadiusFor(post1.id))
    assertEquals(16.dp, state.sourceImageCornerRadiusFor(post2.id))
  }

  @Test
  fun imageViewerTrackingRefCountsCompositionsAndClearsWhenIdle() {
    val state = PostSharedTransitionState()
    val key1 = "header:post-1:https://example.com/a.jpg"
    val key2 = "header:post-2:https://example.com/b.jpg"

    assertNull(state.activeImageViewerKey)

    state.onImageViewerOpened(key1)
    assertEquals(key1, state.activeImageViewerKey)

    // While still opening (before composition), idle cleanup clears it.
    state.clearImageViewerIfIdle()
    assertNull(state.activeImageViewerKey)

    // While composed, clearImageViewerIfIdle must preserve the active key.
    state.onImageViewerOpened(key1)
    state.onImageViewerComposed(key1)
    state.clearImageViewerIfIdle()
    assertEquals(key1, state.activeImageViewerKey)

    // Overlapping viewer composition keeps count > 0 until the last one disposes.
    state.onImageViewerComposed(key2)
    assertEquals(key2, state.activeImageViewerKey)
    state.onImageViewerDisposed(key1)
    assertEquals(key2, state.activeImageViewerKey)

    state.onImageViewerDisposed(key2)
    assertNull(state.activeImageViewerKey)

    // Extra disposal must clamp at 0 and not underflow.
    state.onImageViewerDisposed(key2)
    state.onImageViewerOpened(key1)
    state.clearImageViewerIfIdle()
    assertNull(state.activeImageViewerKey)
  }

  @Test
  fun sourceImageAnchorsSurviveMainDisposalAndFollowActiveReaderPost() {
    val state = PostSharedTransitionState()
    val post1 = samplePost(id = "post-1")
    val post2 = samplePost(id = "post-2")
    val anchor1 = Offset(0.84f, 0.71f)
    val anchor2 = Offset(0.76f, 0.42f)
    val updatedAnchor2 = Offset(0.76f, 0.58f)
    val targetHero1 = Offset(0.50f, 0.24f)

    state.registerSourceImageAnchor(post1.id, anchor1)
    state.registerSourceImageAnchor(post2.id, anchor2)
    state.onPostSelected(post1)
    assertEquals(anchor1, state.washStartAnchor)

    // Simulating Main disposal while Reader is open must retain source anchors for pop wash.
    state.unregisterSourceImageAnchor(post1.id, anchor1)
    state.unregisterSourceImageAnchor(post2.id, anchor2)
    state.updateActiveTargetImageAnchor(post1.id, targetHero1)
    assertEquals(anchor1, state.washStartAnchor)
    assertEquals(targetHero1, state.washEndAnchor)

    // Swiping in Reader switches washStartAnchor to the new post's retained anchor.
    state.onActiveReaderPostChanged(post2.id)
    assertEquals(anchor2, state.washStartAnchor)
    assertEquals(DefaultWashPushEndAnchor, state.washEndAnchor)

    // Re-registering source anchor while active (e.g. after Main restores scroll) updates live.
    state.registerSourceImageAnchor(post2.id, updatedAnchor2)
    assertEquals(updatedAnchor2, state.washStartAnchor)

    // Clearing idle resets retained anchors while preserving still-composed source anchors.
    state.clearInitialPost()
    assertNull(state.sourceImageAnchorFor(post1.id))
    assertEquals(updatedAnchor2, state.sourceImageAnchorFor(post2.id))

    state.unregisterSourceImageAnchor(post2.id, updatedAnchor2)
    assertNull(state.sourceImageAnchorFor(post2.id))
  }

  @Test
  fun postSharedTransitionStateRefCountsReaderCompositionAndClampsAtZero() {
    val state = PostSharedTransitionState()

    assertFalse(state.isReaderComposed)

    state.onReaderComposed()
    state.onReaderComposed()
    assertTrue(state.isReaderComposed)

    state.onReaderDisposed()
    assertTrue(state.isReaderComposed)

    state.onReaderDisposed()
    assertFalse(state.isReaderComposed)

    // Extra disposal must clamp at 0 and not underflow.
    state.onReaderDisposed()
    state.onReaderComposed()
    assertTrue(state.isReaderComposed)
  }

  private fun samplePost(
    id: String = "post-1",
    link: String = "https://example.com/post",
    imageUrl: String? = null,
    audioUrl: String? = null,
  ): ResolvedPost =
    ResolvedPost(
      id = id,
      sourceId = "source-1",
      title = "Sample Post",
      description = "Sample description",
      imageUrl = imageUrl,
      audioUrl = audioUrl,
      date = Instant.fromEpochMilliseconds(0),
      createdAt = Instant.fromEpochMilliseconds(0),
      link = link,
      commentsLink = null,
      flags = emptySet(),
      feedName = "Sample Feed",
      feedIcon = "",
      feedHomepageLink = "https://example.com",
      alwaysFetchFullArticle = false,
      showFeedFavIcon = true,
    )
}
