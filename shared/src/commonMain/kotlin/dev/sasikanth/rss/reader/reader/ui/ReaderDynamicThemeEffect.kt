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

package dev.sasikanth.rss.reader.reader.ui

import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.paging.compose.LazyPagingItems
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.reader.resolveDynamicThemeSeedUrl
import dev.sasikanth.rss.reader.ui.AmbientSourceEntry
import dev.sasikanth.rss.reader.ui.LocalAppAmbientBackdropController
import dev.sasikanth.rss.reader.ui.LocalDynamicColorState
import dev.sasikanth.rss.reader.ui.LocalSeedColorExtractor
import dev.sasikanth.rss.reader.utils.CollectItemTransition
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@Composable
internal fun ReaderDynamicThemeEffect(
  posts: LazyPagingItems<ResolvedPost>,
  pagerState: PagerState,
  effectivePageCount: Int,
  targetInitialPage: Int,
  initialPost: ResolvedPost?,
  hasInitialTransitionSettled: Boolean,
  isDynamicColorEnabled: Boolean,
  isDarkTheme: Boolean,
  useRootAmbientLayer: Boolean,
  pageRegistry: ReaderPageRegistry,
) {
  val coroutineScope = rememberCoroutineScope()
  val seedColorExtractor = LocalSeedColorExtractor.current
  val appDynamicColorState = LocalDynamicColorState.current
  val ambientBackdropController = LocalAppAmbientBackdropController.current
  val shouldBlockImage = LocalBlockImage.current
  val readerOwnerToken = remember { Any() }

  var extractedSeedVersion by remember { mutableIntStateOf(0) }
  val failedSeedUrls = remember { mutableSetOf<String>() }
  val inFlightSeedUrls = remember { mutableSetOf<String>() }

  val resolveSeedSync: (ResolvedPost?) -> ReaderSeedResolution = { post ->
    if (post == null) {
      ReaderSeedResolution.Pending
    } else if (post.seedColor != null) {
      ReaderSeedResolution.Resolved(Color(post.seedColor!!))
    } else {
      val seedUrl =
        post.resolveDynamicThemeSeedUrl(
          enrichedCoverArtUrl = pageRegistry.enrichedArtworkUrlFor(post.id)
        )
      if (seedUrl.isNullOrBlank()) {
        ReaderSeedResolution.Resolved(null)
      } else {
        val cached = seedColorExtractor.cachedSeedColor(url = seedUrl)
        if (cached != null) {
          ReaderSeedResolution.Resolved(cached)
        } else if (seedUrl in failedSeedUrls) {
          ReaderSeedResolution.Resolved(null)
        } else {
          if (inFlightSeedUrls.add(seedUrl)) {
            coroutineScope.launch {
              try {
                val extracted = seedColorExtractor.calculateSeedColor(url = seedUrl)
                if (extracted == null) {
                  failedSeedUrls.add(seedUrl)
                }
                extractedSeedVersion++
              } finally {
                inFlightSeedUrls.remove(seedUrl)
              }
            }
          }
          ReaderSeedResolution.Pending
        }
      }
    }
  }

  val isSettledPostLoaded by
    remember(pagerState, posts, initialPost, targetInitialPage) {
      derivedStateOf {
        resolveReaderPagePost(
          page = pagerState.settledPage,
          pagedItemCount = posts.itemCount,
          getPagedPost = { index -> runCatching { posts.peek(index) }.getOrNull() },
          initialPost = initialPost,
          targetInitialPage = targetInitialPage,
        ) != null
      }
    }

  LaunchedEffect(
    pagerState,
    posts,
    initialPost,
    targetInitialPage,
    isDynamicColorEnabled,
    shouldBlockImage,
    hasInitialTransitionSettled,
    pageRegistry.enrichedArtworkUrls.size,
  ) {
    if (!isDynamicColorEnabled || shouldBlockImage) return@LaunchedEffect

    snapshotFlow {
        val itemCount = posts.itemCount
        val settledPage = pagerState.settledPage
        val loaded = runCatching { posts.peek(settledPage) }.getOrNull() != null
        Triple(settledPage, itemCount, loaded)
      }
      .distinctUntilChanged()
      .collect { (settledPage, itemCount, _) ->
        val postsToWarm =
          if (itemCount == 0) {
            listOfNotNull(initialPost)
          } else {
            val pageRange =
              if (hasInitialTransitionSettled) {
                (settledPage - 1).coerceAtLeast(0)..(settledPage + 1).coerceAtMost(itemCount - 1)
              } else {
                settledPage.coerceIn(0, itemCount - 1)..settledPage.coerceIn(0, itemCount - 1)
              }
            pageRange.mapNotNull { page ->
              resolveReaderPagePost(
                page = page,
                pagedItemCount = itemCount,
                getPagedPost = { index -> runCatching { posts.peek(index) }.getOrNull() },
                initialPost = initialPost,
                targetInitialPage = targetInitialPage,
              )
            }
          }

        for (post in postsToWarm) {
          if (post.seedColor == null) {
            val seedUrl =
              post.resolveDynamicThemeSeedUrl(
                enrichedCoverArtUrl = pageRegistry.enrichedArtworkUrlFor(post.id)
              )
            if (
              !seedUrl.isNullOrBlank() &&
                seedColorExtractor.cachedSeedColor(url = seedUrl) == null &&
                seedUrl !in failedSeedUrls &&
                inFlightSeedUrls.add(seedUrl)
            ) {
              launch {
                try {
                  val calculated = seedColorExtractor.calculateSeedColor(url = seedUrl)
                  if (calculated == null) {
                    failedSeedUrls.add(seedUrl)
                  }
                  extractedSeedVersion++
                } finally {
                  inFlightSeedUrls.remove(seedUrl)
                }
              }
            }
          }
        }
      }
  }

  pagerState.CollectItemTransition(
    effectivePageCount,
    isSettledPostLoaded,
    isDynamicColorEnabled,
    shouldBlockImage,
    extractedSeedVersion,
    pageRegistry.enrichedArtworkUrls.size,
    ambientBackdropController,
    itemProvider = { index ->
      if (shouldBlockImage || index !in 0 until effectivePageCount) {
        null
      } else {
        resolveReaderPagePost(
          page = index,
          pagedItemCount = posts.itemCount,
          getPagedPost = { itemIndex -> runCatching { posts.peek(itemIndex) }.getOrNull() },
          initialPost = initialPost,
          targetInitialPage = targetInitialPage,
        )
      }
    },
  ) { fromItem, toItem, offset ->
    if (!isDynamicColorEnabled || shouldBlockImage) return@CollectItemTransition

    val isSettled =
      fromItem == toItem || offset <= Constants.EPSILON || offset >= 1f - Constants.EPSILON
    if (isSettled) {
      val targetItem = if (offset >= 1f - Constants.EPSILON) toItem else fromItem
      when (val resolution = resolveSeedSync(targetItem)) {
        ReaderSeedResolution.Pending -> Unit
        is ReaderSeedResolution.Resolved -> {
          if (ambientBackdropController != null) {
            ambientBackdropController.updateReaderSeedTransition(
              fromSeedColor = resolution.color,
              toSeedColor = resolution.color,
              progress = 0f,
            )
          } else {
            appDynamicColorState.animateTo(resolution.color)
          }
        }
      }
    } else {
      val fromResolution = resolveSeedSync(fromItem)
      val toResolution = resolveSeedSync(toItem)
      val fallback = ambientBackdropController?.lastReaderSeedColor
      val fromColor = (fromResolution as? ReaderSeedResolution.Resolved)?.color ?: fallback
      val toColor = (toResolution as? ReaderSeedResolution.Resolved)?.color ?: fromColor

      if (ambientBackdropController != null) {
        ambientBackdropController.updateReaderSeedTransition(
          fromSeedColor = fromColor,
          toSeedColor = toColor,
          progress = offset,
        )
      } else {
        appDynamicColorState.animate(
          fromSeedColor = fromColor,
          toSeedColor = toColor,
          progress = offset,
        )
      }
    }
  }

  if (useRootAmbientLayer && ambientBackdropController != null) {
    val pagedItemCount = posts.itemCount
    val currentPage = pagerState.currentPage
    val rootEntries =
      if (effectivePageCount <= 0) {
        emptyList()
      } else {
        val clampedPage = currentPage.coerceIn(0, effectivePageCount - 1)
        val firstPage = (clampedPage - 1).coerceAtLeast(0)
        val lastPage = (clampedPage + 1).coerceAtMost(effectivePageCount - 1)
        buildList {
          for (page in firstPage..lastPage) {
            val post =
              resolveReaderPagePost(
                page = page,
                pagedItemCount = pagedItemCount,
                getPagedPost = { index -> runCatching { posts.peek(index) }.getOrNull() },
                initialPost = initialPost,
                targetInitialPage = targetInitialPage,
              ) ?: continue
            val enrichedUrl = pageRegistry.enrichedArtworkUrlFor(post.id)
            add(
              AmbientSourceEntry(
                page = page,
                postId = post.id,
                spec =
                  post.resolveReaderAmbientBackdropSpec(
                    isDarkTheme = isDarkTheme,
                    enrichedCoverArtUrl = enrichedUrl,
                  ),
              )
            )
          }
        }
      }
    val readerExactPageProvider =
      remember(pagerState) { { pagerState.currentPage + pagerState.currentPageOffsetFraction } }
    SideEffect {
      ambientBackdropController.updateReaderSource(
        entries = rootEntries,
        exactPageProvider = readerExactPageProvider,
        scrollVisibilityProviders = pageRegistry.backdropVisibilityProviders,
        ownerToken = readerOwnerToken,
      )
    }
  } else if (ambientBackdropController != null) {
    SideEffect { ambientBackdropController.registerReaderOwner(readerOwnerToken) }
  }

  if (ambientBackdropController != null) {
    DisposableEffect(ambientBackdropController, readerOwnerToken) {
      onDispose { ambientBackdropController.clearReaderSource(ownerToken = readerOwnerToken) }
    }
  }
}

private sealed interface ReaderSeedResolution {
  data class Resolved(val color: Color?) : ReaderSeedResolution

  data object Pending : ReaderSeedResolution
}
