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

package dev.sasikanth.rss.reader.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.home.ui.ReaderExitDecision
import dev.sasikanth.rss.reader.platform.LinkHandler
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen
import dev.sasikanth.rss.reader.reader.resolveDynamicThemeSeedUrl
import dev.sasikanth.rss.reader.ui.AppAmbientBackdropController
import dev.sasikanth.rss.reader.ui.PostSharedTransitionState
import dev.sasikanth.rss.reader.ui.SeedColorExtractor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun rememberAppPostNavigationHandlers(
  navigator: AppNavigator,
  linkHandler: LinkHandler,
  coroutineScope: CoroutineScope,
  postSharedTransitionState: PostSharedTransitionState,
  ambientBackdropController: AppAmbientBackdropController,
  seedColorExtractor: SeedColorExtractor,
  foldablePaneHostState: FoldablePaneHostState,
  isTwoPane: Boolean,
  showReaderView: Boolean,
  onPostOpen: (String) -> Unit,
): AppPostNavigationHandlers {
  val currentIsTwoPane = rememberUpdatedState(isTwoPane)
  val currentShowReaderView = rememberUpdatedState(showReaderView)
  val currentOnPostOpen = rememberUpdatedState(onPostOpen)

  val openPostWithHighlight: (Int, ResolvedPost, FromScreen, String?) -> Unit =
    remember(
      navigator,
      linkHandler,
      coroutineScope,
      postSharedTransitionState,
      ambientBackdropController,
      currentIsTwoPane,
      seedColorExtractor,
      currentShowReaderView,
      currentOnPostOpen,
      foldablePaneHostState,
    ) {
      { index, post, fromScreen, initialHighlightId ->
        val forceReader = initialHighlightId != null || fromScreen == FromScreen.Highlights
        val showReader = forceReader || currentShowReaderView.value
        val currentReader = navigator.backStack.lastOrNull() as? Screen.Reader
        if (
          showReader &&
            initialHighlightId == null &&
            foldablePaneHostState.isAutoSelectedReader &&
            currentReader != null &&
            currentReader.readerScreenArgs.postId == post.id &&
            currentReader.readerScreenArgs.fromScreen == fromScreen
        ) {
          foldablePaneHostState.isAutoSelectedReader = false
          foldablePaneHostState.promoteAutoSelectedReaderTick++
        } else {
          foldablePaneHostState.isAutoSelectedReader = false
          if (showReader && !currentIsTwoPane.value) {
            postSharedTransitionState.onPostSelected(post)
            val seedUrl = post.resolveDynamicThemeSeedUrl()
            val cachedSeed = seedColorExtractor.cachedSeedColor(url = seedUrl)
            ambientBackdropController.prepareReaderTransition(
              post = post,
              cachedSeedColor = cachedSeed,
            )
            if (post.seedColor == null && cachedSeed == null && !seedUrl.isNullOrBlank()) {
              coroutineScope.launch {
                val calculated = seedColorExtractor.calculateSeedColor(url = seedUrl)
                if (
                  calculated != null && ambientBackdropController.pendingReaderPost?.id == post.id
                ) {
                  ambientBackdropController.pendingReaderSeedColor = calculated
                }
              }
            }
          }
          navigator.navigateToReaderOrOpenLink(
            showReader = showReader,
            index = index,
            post = post,
            fromScreen = fromScreen,
            initialHighlightId = initialHighlightId,
            openLink = {
              coroutineScope.launch {
                linkHandler.openLink(post.link)
                currentOnPostOpen.value(post.id)
              }
            },
          )
        }
      }
    }

  val openPost: (Int, ResolvedPost, FromScreen) -> Unit =
    remember(openPostWithHighlight) {
      { index, post, fromScreen -> openPostWithHighlight(index, post, fromScreen, null) }
    }

  val openHighlightPost: (Int, ResolvedPost, String?) -> Unit =
    remember(openPostWithHighlight) {
      { index, post, highlightId ->
        openPostWithHighlight(index, post, FromScreen.Highlights, highlightId)
      }
    }

  val onReaderExitDecision: (ReaderExitDecision, FromScreen) -> Unit =
    remember(navigator, currentShowReaderView, currentIsTwoPane, foldablePaneHostState) {
      { decision, targetFromScreen ->
        if (decision !is ReaderExitDecision.KeepCurrent && currentIsTwoPane.value) {
          val currentReader = navigator.backStack.lastOrNull() as? Screen.Reader
          if (
            currentReader != null &&
              readerMatchesExitingList(
                readerFromScreen = currentReader.readerScreenArgs.fromScreen,
                targetFromScreen = targetFromScreen,
              )
          ) {
            when (decision) {
              ReaderExitDecision.KeepCurrent -> Unit
              ReaderExitDecision.CloseReader -> {
                foldablePaneHostState.isAutoSelectedReader = false
                navigator.goBack()
              }
              is ReaderExitDecision.AdvanceTo -> {
                if (currentShowReaderView.value) {
                  foldablePaneHostState.isAutoSelectedReader = true
                  val nextArgs =
                    ReaderScreenArgs(
                      postIndex = decision.index,
                      postId = decision.post.id,
                      fromScreen = targetFromScreen,
                      isAutoSelected = true,
                    )
                  val nextToken =
                    if (currentReader.readerScreenArgs == nextArgs) {
                      currentReader.launchToken + 1L
                    } else {
                      0L
                    }
                  navigator.navigate(
                    Screen.Reader(readerScreenArgs = nextArgs, launchToken = nextToken)
                  )
                } else {
                  foldablePaneHostState.isAutoSelectedReader = false
                  navigator.goBack()
                }
              }
            }
          }
        }
      }
    }

  return remember(openPost, openHighlightPost, onReaderExitDecision) {
    AppPostNavigationHandlers(
      openPost = openPost,
      openHighlightPost = openHighlightPost,
      onReaderExitDecision = onReaderExitDecision,
    )
  }
}

@Immutable
internal class AppPostNavigationHandlers(
  val openPost: (Int, ResolvedPost, FromScreen) -> Unit,
  val openHighlightPost: (Int, ResolvedPost, String?) -> Unit,
  val onReaderExitDecision: (ReaderExitDecision, FromScreen) -> Unit,
)

internal fun readerMatchesExitingList(
  readerFromScreen: FromScreen,
  targetFromScreen: FromScreen,
): Boolean =
  when (targetFromScreen) {
    FromScreen.Home ->
      readerFromScreen == FromScreen.Home ||
        readerFromScreen == FromScreen.AudioPlayer ||
        readerFromScreen == FromScreen.UnreadWidget
    is FromScreen.Search -> readerFromScreen is FromScreen.Search
    else -> readerFromScreen == targetFromScreen
  }

private fun AppNavigator.navigateToReaderOrOpenLink(
  showReader: Boolean,
  index: Int,
  post: ResolvedPost,
  fromScreen: FromScreen,
  initialHighlightId: String? = null,
  openLink: () -> Unit,
) {
  if (showReader) {
    val route =
      Screen.Reader(
        ReaderScreenArgs(
          postIndex = index,
          postId = post.id,
          fromScreen = fromScreen,
          initialHighlightId = initialHighlightId,
        )
      )

    navigate(route)
  } else {
    openLink()
  }
}
