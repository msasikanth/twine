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

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.saveable.Saver
import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.core.model.local.FeaturedPostItem
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.PostsSortOrder
import dev.sasikanth.rss.reader.core.model.local.PostsType
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.data.repository.HomeViewMode
import dev.sasikanth.rss.reader.data.repository.PostKey
import dev.sasikanth.rss.reader.resources.icons.Platform
import kotlin.math.abs

private const val MAX_SURVIVOR_CANDIDATES = 6
private const val ANCHOR_OFFSET_TOLERANCE_PX = 1

@Immutable
internal data class MarkAboveScrollTarget(val anchor: PostKey, val markedPosts: Set<PostKey>)

@Immutable
data class HomeFeedQueryKey(
  val activeSourceId: String?,
  val postsType: PostsType,
  val postsSortOrder: PostsSortOrder,
)

@Immutable
data class HomeLayoutSignature(
  val homeViewMode: HomeViewMode,
  val hasFeaturedPosts: Boolean,
  val topOffsetPx: Int,
)

@Immutable
internal data class VisibleListItemInfo(
  val index: Int,
  val key: Any?,
  val offset: Int,
  val size: Int,
)

@Immutable data class ReaderScrollHandoff(val token: Long, val postId: String, val homeIndex: Int)

@Immutable
sealed interface HomeScrollAnchor {
  data object AtTop : HomeScrollAnchor

  data class Featured(
    val postId: String,
    val pageIndex: Int,
    val scrollOffsetPx: Int,
    val candidatePostIdsBelow: List<String> = emptyList(),
    val layoutSignature: HomeLayoutSignature? = null,
  ) : HomeScrollAnchor

  data class Post(
    val postId: String,
    val fallbackHomeIndex: Int,
    val offsetFromTopBarPx: Int,
    val candidatePostIdsBelow: List<String> = emptyList(),
    val layoutSignature: HomeLayoutSignature? = null,
  ) : HomeScrollAnchor
}

internal sealed interface AnchorScrollDestination {
  data class Featured(val page: Int) : AnchorScrollDestination

  data class ListItem(val listIndex: Int, val hasFeaturedPosts: Boolean) : AnchorScrollDestination
}

internal val HomeScrollAnchorSaver: Saver<HomeScrollAnchor, Any> =
  Saver(
    save = { anchor ->
      when (anchor) {
        HomeScrollAnchor.AtTop -> arrayListOf<Any?>(ANCHOR_KIND_AT_TOP)
        is HomeScrollAnchor.Featured ->
          ArrayList<Any?>(8 + anchor.candidatePostIdsBelow.size).apply {
            add(ANCHOR_KIND_FEATURED)
            add(anchor.postId)
            add(anchor.pageIndex)
            add(anchor.scrollOffsetPx)
            add(anchor.layoutSignature?.homeViewMode?.name)
            add(anchor.layoutSignature?.hasFeaturedPosts)
            add(anchor.layoutSignature?.topOffsetPx)
            add(anchor.candidatePostIdsBelow.size)
            addAll(anchor.candidatePostIdsBelow)
          }
        is HomeScrollAnchor.Post ->
          ArrayList<Any?>(8 + anchor.candidatePostIdsBelow.size).apply {
            add(ANCHOR_KIND_POST)
            add(anchor.postId)
            add(anchor.fallbackHomeIndex)
            add(anchor.offsetFromTopBarPx)
            add(anchor.layoutSignature?.homeViewMode?.name)
            add(anchor.layoutSignature?.hasFeaturedPosts)
            add(anchor.layoutSignature?.topOffsetPx)
            add(anchor.candidatePostIdsBelow.size)
            addAll(anchor.candidatePostIdsBelow)
          }
      }
    },
    restore = { raw ->
      val list = raw as? List<*> ?: return@Saver HomeScrollAnchor.AtTop
      when (list.firstOrNull() as? String) {
        ANCHOR_KIND_FEATURED -> {
          val postId = list.getOrNull(1) as? String ?: return@Saver HomeScrollAnchor.AtTop
          val pageIndex = list.getOrNull(2) as? Int ?: 0
          val scrollOffsetPx = list.getOrNull(3) as? Int ?: 0
          val signature = restoreLayoutSignature(list, startIndex = 4)
          val candidates = restoreCandidates(list, countIndex = 7)
          HomeScrollAnchor.Featured(
            postId = postId,
            pageIndex = pageIndex,
            scrollOffsetPx = scrollOffsetPx,
            candidatePostIdsBelow = candidates,
            layoutSignature = signature,
          )
        }
        ANCHOR_KIND_POST -> {
          val postId = list.getOrNull(1) as? String ?: return@Saver HomeScrollAnchor.AtTop
          val fallbackHomeIndex = list.getOrNull(2) as? Int ?: 0
          val offsetFromTopBarPx = list.getOrNull(3) as? Int ?: 0
          val signature = restoreLayoutSignature(list, startIndex = 4)
          val candidates = restoreCandidates(list, countIndex = 7)
          HomeScrollAnchor.Post(
            postId = postId,
            fallbackHomeIndex = fallbackHomeIndex,
            offsetFromTopBarPx = offsetFromTopBarPx,
            candidatePostIdsBelow = candidates,
            layoutSignature = signature,
          )
        }
        else -> HomeScrollAnchor.AtTop
      }
    },
  )

internal val HomeFeedQueryKeySaver: Saver<HomeFeedQueryKey?, Any> =
  Saver(
    save = { key ->
      key?.let { arrayListOf<Any?>(it.activeSourceId, it.postsType.name, it.postsSortOrder.name) }
    },
    restore = { raw ->
      val list = raw as? List<*> ?: return@Saver null
      if (list.size < 3) return@Saver null
      val sourceId = list[0] as? String
      val postsType =
        (list[1] as? String)?.let { name -> PostsType.entries.firstOrNull { it.name == name } }
          ?: return@Saver null
      val postsSortOrder =
        (list[2] as? String)?.let { name -> PostsSortOrder.entries.firstOrNull { it.name == name } }
          ?: return@Saver null
      HomeFeedQueryKey(
        activeSourceId = sourceId,
        postsType = postsType,
        postsSortOrder = postsSortOrder,
      )
    },
  )

private fun restoreLayoutSignature(list: List<*>, startIndex: Int): HomeLayoutSignature? {
  val modeName = list.getOrNull(startIndex) as? String ?: return null
  val mode = HomeViewMode.entries.firstOrNull { it.name == modeName } ?: return null
  val hasFeatured = list.getOrNull(startIndex + 1) as? Boolean ?: return null
  val topOffsetPx = list.getOrNull(startIndex + 2) as? Int ?: return null
  return HomeLayoutSignature(
    homeViewMode = mode,
    hasFeaturedPosts = hasFeatured,
    topOffsetPx = topOffsetPx,
  )
}

private fun restoreCandidates(list: List<*>, countIndex: Int): List<String> {
  val count = (list.getOrNull(countIndex) as? Int ?: 0).coerceAtLeast(0)
  if (count == 0) return emptyList()
  val start = countIndex + 1
  val end = (start + count).coerceAtMost(list.size)
  return (start until end).mapNotNull { list[it] as? String }
}

internal fun captureHomeScrollAnchor(
  visibleItems: List<VisibleListItemInfo>,
  firstVisibleItemIndex: Int,
  firstVisibleItemScrollOffset: Int,
  featuredPosts: List<FeaturedPostItem>,
  settledFeaturedPage: Int,
  topOffsetPx: Int,
  layoutSignature: HomeLayoutSignature,
): HomeScrollAnchor? {
  if (visibleItems.isEmpty()) return null

  val safeFeaturedPage =
    if (featuredPosts.isNotEmpty()) {
      settledFeaturedPage.coerceIn(0, featuredPosts.lastIndex)
    } else {
      0
    }

  if (
    firstVisibleItemIndex == 0 &&
      firstVisibleItemScrollOffset == 0 &&
      (featuredPosts.isEmpty() || safeFeaturedPage == 0)
  ) {
    return HomeScrollAnchor.AtTop
  }

  if (featuredPosts.isNotEmpty() && firstVisibleItemIndex == 0) {
    val item0 = visibleItems.firstOrNull { it.index == 0 }
    if (item0 != null && item0.offset + item0.size > topOffsetPx) {
      val featuredPostId = featuredPosts[safeFeaturedPage].resolvedPost.id
      val candidates = buildList {
        for (i in (safeFeaturedPage + 1) until featuredPosts.size) {
          add(featuredPosts[i].resolvedPost.id)
          if (size >= MAX_SURVIVOR_CANDIDATES) return@buildList
        }
        for (item in visibleItems) {
          if (item.index <= 0) continue
          val id = (item.key as? String)?.let(PostListKey::decodePostId) ?: continue
          if (id != featuredPostId) {
            add(id)
            if (size >= MAX_SURVIVOR_CANDIDATES) return@buildList
          }
        }
      }
      return HomeScrollAnchor.Featured(
        postId = featuredPostId,
        pageIndex = safeFeaturedPage,
        scrollOffsetPx = firstVisibleItemScrollOffset,
        candidatePostIdsBelow = candidates,
        layoutSignature = layoutSignature,
      )
    }
  }

  val anchorItem =
    visibleItems.firstOrNull { item ->
      item.index > 0 &&
        item.offset + item.size > topOffsetPx &&
        (item.key as? String)?.let(PostListKey::decodePostId) != null
    }
      ?: visibleItems.firstOrNull { item ->
        item.index > 0 && (item.key as? String)?.let(PostListKey::decodePostId) != null
      }

  if (anchorItem == null) {
    return if (firstVisibleItemIndex == 0) HomeScrollAnchor.AtTop else null
  }

  val anchorPostId = PostListKey.decodePostId(anchorItem.key as String) ?: return null
  val candidates = buildList {
    for (item in visibleItems) {
      if (item.index <= anchorItem.index) continue
      val id = (item.key as? String)?.let(PostListKey::decodePostId) ?: continue
      if (id != anchorPostId) {
        add(id)
        if (size >= MAX_SURVIVOR_CANDIDATES) return@buildList
      }
    }
  }

  return HomeScrollAnchor.Post(
    postId = anchorPostId,
    fallbackHomeIndex = featuredPosts.size + (anchorItem.index - 1).coerceAtLeast(0),
    offsetFromTopBarPx = anchorItem.offset - topOffsetPx,
    candidatePostIdsBelow = candidates,
    layoutSignature = layoutSignature,
  )
}

internal fun computeListScrollTarget(
  targetListIndex: Int,
  topOffsetPx: Int,
  offsetFromTopBarPx: Int,
  hasFeaturedPosts: Boolean,
): Pair<Int, Int> {
  if (!hasFeaturedPosts && targetListIndex <= 1) {
    return when {
      offsetFromTopBarPx >= 0 -> 0 to 0
      offsetFromTopBarPx > -topOffsetPx -> 0 to (-offsetFromTopBarPx)
      else -> 1 to -(topOffsetPx + offsetFromTopBarPx)
    }
  }
  return targetListIndex.coerceAtLeast(0) to -(topOffsetPx + offsetFromTopBarPx)
}

internal fun isAnchorAlreadyApplied(
  anchor: HomeScrollAnchor,
  firstVisibleItemIndex: Int,
  firstVisibleItemScrollOffset: Int,
  visibleItems: List<VisibleListItemInfo>,
  featuredPosts: List<FeaturedPostItem>,
  currentFeaturedPage: Int,
  topOffsetPx: Int,
  currentLayoutSignature: HomeLayoutSignature,
  resolvedTargetListIndex: Int? = null,
): Boolean {
  return when (anchor) {
    HomeScrollAnchor.AtTop ->
      firstVisibleItemIndex == 0 &&
        firstVisibleItemScrollOffset == 0 &&
        (featuredPosts.isEmpty() || currentFeaturedPage == 0)
    is HomeScrollAnchor.Featured -> {
      if (anchor.layoutSignature != currentLayoutSignature || featuredPosts.isEmpty()) {
        return false
      }
      val featuredIndex = featuredPosts.indexOfFirst { it.resolvedPost.id == anchor.postId }
      featuredIndex >= 0 &&
        firstVisibleItemIndex == 0 &&
        abs(firstVisibleItemScrollOffset - anchor.scrollOffsetPx) <= ANCHOR_OFFSET_TOLERANCE_PX &&
        currentFeaturedPage == featuredIndex
    }
    is HomeScrollAnchor.Post -> {
      if (anchor.layoutSignature != currentLayoutSignature) {
        return false
      }
      val targetItem =
        when {
          resolvedTargetListIndex != null ->
            visibleItems.firstOrNull { it.index == resolvedTargetListIndex }
          else ->
            visibleItems.firstOrNull {
              (it.key as? String)?.let(PostListKey::decodePostId) == anchor.postId
            }
        } ?: return false
      val expectedOffset = topOffsetPx + anchor.offsetFromTopBarPx
      abs(targetItem.offset - expectedOffset) <= ANCHOR_OFFSET_TOLERANCE_PX
    }
  }
}

internal fun isItemInUnobstructedViewport(
  visibleItems: List<Pair<Int, IntRange>>,
  targetIndex: Int,
  viewportTop: Int,
  viewportBottom: Int,
): Boolean {
  val targetBounds = visibleItems.firstOrNull { it.first == targetIndex }?.second ?: return false
  return targetBounds.first >= viewportTop && targetBounds.last <= viewportBottom
}

internal fun resolveSurvivorCandidateIndex(
  candidatePostIdsBelow: List<String>,
  featuredPosts: List<FeaturedPostItem>,
  loadedItems: List<ResolvedPost>,
  placeholdersBefore: Int,
): AnchorScrollDestination? {
  if (candidatePostIdsBelow.isEmpty()) return null
  val hasFeatured = featuredPosts.isNotEmpty()
  for (candidateId in candidatePostIdsBelow) {
    val featuredIdx = featuredPosts.indexOfFirst { it.resolvedPost.id == candidateId }
    if (featuredIdx >= 0) {
      return AnchorScrollDestination.Featured(featuredIdx)
    }
    val itemIdx = loadedItems.indexOfFirst { it.id == candidateId }
    if (itemIdx >= 0) {
      return AnchorScrollDestination.ListItem(
        listIndex = placeholdersBefore + itemIdx + 1,
        hasFeaturedPosts = hasFeatured,
      )
    }
  }
  return null
}

internal fun shouldResetScrollForVersion(
  currentResetVersion: Int,
  lastHandledResetVersion: Int,
): Boolean = currentResetVersion > lastHandledResetVersion

internal fun isExitingFeaturedPostVisible(
  postId: String,
  featuredPosts: List<FeaturedPostItem>,
  firstVisibleItemIndex: Int,
  currentActualFeaturedPage: Int,
): Boolean {
  if (firstVisibleItemIndex != 0 || currentActualFeaturedPage < 0) return false
  val featuredIndex = featuredPosts.indexOfFirst { it.resolvedPost.id == postId }
  return featuredIndex >= 0 && featuredIndex == currentActualFeaturedPage
}

internal fun isFeaturedSectionSupported(
  platform: Platform,
  rootWindowSizeClass: WindowSizeClass,
): Boolean {
  return platform !is Platform.Desktop &&
    !rootWindowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)
}

internal fun shouldSkipListPostRestoreScroll(
  savedScrollOffset: Int?,
  targetIndex: Int,
  visibleItems: List<Pair<Int, IntRange>>,
  viewportTop: Int,
  viewportBottom: Int,
): Boolean {
  if (savedScrollOffset != null) return false
  return isItemInUnobstructedViewport(
    visibleItems = visibleItems,
    targetIndex = targetIndex,
    viewportTop = viewportTop,
    viewportBottom = viewportBottom,
  )
}

internal fun shouldSkipFeaturedPostRestoreScroll(
  savedScrollOffset: Int?,
  firstVisibleItemIndex: Int,
  currentFeaturedPage: Int,
  targetFeaturedIndex: Int,
): Boolean {
  return savedScrollOffset == null &&
    firstVisibleItemIndex == 0 &&
    currentFeaturedPage == targetFeaturedIndex
}

internal fun shouldWaitForPostsBeforeRestoreScroll(
  targetIsFeatured: Boolean,
  savedScrollOffset: Int?,
): Boolean = !targetIsFeatured || (savedScrollOffset != null && savedScrollOffset < 0)

internal fun postMatchesActiveSource(post: ResolvedPost, activeSource: Source?): Boolean {
  return when (activeSource) {
    null -> true
    is Feed -> post.sourceId == activeSource.id
    is FeedGroup -> post.sourceId in activeSource.feedIds
    else -> true
  }
}

internal fun sameLayoutSignatureMatches(
  anchor: HomeScrollAnchor,
  currentLayoutSignature: HomeLayoutSignature,
): Boolean =
  when (anchor) {
    HomeScrollAnchor.AtTop -> true
    is HomeScrollAnchor.Featured -> anchor.layoutSignature == currentLayoutSignature
    is HomeScrollAnchor.Post -> anchor.layoutSignature == currentLayoutSignature
  }

internal fun resolveMarkAboveDestination(
  request: MarkAboveScrollTarget,
  featuredPosts: List<FeaturedPostItem>,
  snapshotItems: List<ResolvedPost>?,
  placeholdersBefore: Int,
): AnchorScrollDestination? {
  val featuredIdx =
    featuredPosts.indexOfFirst {
      it.resolvedPost.id == request.anchor.id && it.resolvedPost.sourceId == request.anchor.sourceId
    }
  if (featuredIdx >= 0) {
    val hasMarkedBefore =
      (0 until featuredIdx).any { i ->
        val p = featuredPosts[i].resolvedPost
        PostKey(p.id, p.sourceId) in request.markedPosts
      }
    if (!hasMarkedBefore) {
      return AnchorScrollDestination.Featured(featuredIdx)
    }
  }

  if (snapshotItems == null) return null
  val itemIndex =
    snapshotItems.indexOfFirst {
      it.id == request.anchor.id && it.sourceId == request.anchor.sourceId
    }
  if (itemIndex >= 0) {
    val hasMarkedBeforeInList =
      placeholdersBefore > 0 ||
        (0 until itemIndex).any { i ->
          val p = snapshotItems[i]
          PostKey(p.id, p.sourceId) in request.markedPosts
        }
    val hasMarkedInFeatured =
      featuredPosts.any { f ->
        val p = f.resolvedPost
        PostKey(p.id, p.sourceId) in request.markedPosts
      }
    if (!hasMarkedBeforeInList && !hasMarkedInFeatured) {
      return AnchorScrollDestination.ListItem(
        listIndex = placeholdersBefore + itemIndex + 1,
        hasFeaturedPosts = featuredPosts.isNotEmpty(),
      )
    }
  }
  return null
}

internal fun findPostInLoadedContent(
  postId: String,
  featuredPosts: List<FeaturedPostItem>,
  loadedItems: List<ResolvedPost>?,
  placeholdersBefore: Int,
): Pair<Int, Int?> {
  val featuredIdx = featuredPosts.indexOfFirst { it.resolvedPost.id == postId }
  val listIdx =
    if (featuredIdx == -1 && loadedItems != null) {
      val idx = loadedItems.indexOfFirst { it.id == postId }
      if (idx >= 0) placeholdersBefore + idx + 1 else null
    } else {
      null
    }
  return featuredIdx to listIdx
}

internal fun resolveCurrentFeaturedActualPage(
  featuredPostsCount: Int,
  virtualPage: Int,
  phaseOffset: Int,
  emptyFallback: Int = 0,
): Int {
  return if (featuredPostsCount > 0) {
    featuredActualIndex(virtualPage, featuredPostsCount, phaseOffset).coerceAtLeast(0)
  } else {
    emptyFallback
  }
}

internal fun LazyListState.visibleListItemInfos(): List<VisibleListItemInfo> =
  layoutInfo.visibleItemsInfo.map {
    VisibleListItemInfo(index = it.index, key = it.key, offset = it.offset, size = it.size)
  }

private const val ANCHOR_KIND_AT_TOP = "top"
private const val ANCHOR_KIND_FEATURED = "featured"
private const val ANCHOR_KIND_POST = "post"
