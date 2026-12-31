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

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State as ComposeState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.mikepenz.markdown.model.State
import dev.sasikanth.rss.reader.markdown.ReaderFindPresentation
import dev.sasikanth.rss.reader.reader.find.ReaderFindDocument
import dev.sasikanth.rss.reader.reader.find.ReaderFindResults
import dev.sasikanth.rss.reader.reader.find.resolveViewportInitialMatchIndex
import dev.sasikanth.rss.reader.reader.page.ui.ReaderFindScrollRequest
import dev.sasikanth.rss.reader.reader.page.ui.ReaderPageFindContext
import dev.sasikanth.rss.reader.ui.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun rememberReaderFindState(
  settledPostId: String?,
  settledFindContext: ReaderPageFindContext?,
  shouldBlockImage: Boolean,
  isDarkTheme: Boolean,
  onPromoteAutoSelect: () -> Unit,
  onCollapsePanel: () -> Unit,
): ReaderFindState {
  val queryState = rememberTextFieldState()
  val isOpenState = remember { mutableStateOf(false) }
  var isOpen by isOpenState
  val focusRequestTickState = remember { mutableIntStateOf(0) }
  var focusRequestTick by focusRequestTickState
  val activeMatchIndexState = remember { mutableIntStateOf(-1) }
  var activeMatchIndex by activeMatchIndexState
  var viewportAnchorLazyIndex by remember { mutableIntStateOf(0) }
  var scrollToken by remember { mutableLongStateOf(0L) }
  val scrollRequestState = remember { mutableStateOf<ReaderFindScrollRequest?>(null) }
  var scrollRequest by scrollRequestState

  val currentSettledPostId = rememberUpdatedState(settledPostId)
  val currentSettledFindContext = rememberUpdatedState(settledFindContext)
  val currentOnPromoteAutoSelect by rememberUpdatedState(onPromoteAutoSelect)
  val currentOnCollapsePanel by rememberUpdatedState(onCollapsePanel)

  var lastFindPostId by remember { mutableStateOf<String?>(null) }
  LaunchedEffect(settledPostId) {
    if (lastFindPostId != null && lastFindPostId != settledPostId) {
      if (isOpen) {
        isOpen = false
        queryState.clearText()
        activeMatchIndex = -1
        scrollRequest = null
      }
    }
    lastFindPostId = settledPostId
  }

  val findDocument by
    produceState(
      initialValue = ReaderFindDocument.Empty,
      isOpen,
      settledFindContext?.postId,
      settledFindContext?.displayTitle,
      settledFindContext?.bylineText,
      settledFindContext?.markdownContentState,
      shouldBlockImage,
    ) {
      val context = settledFindContext
      val successState = context?.markdownContentState as? State.Success
      value =
        if (!isOpen || context == null) {
          ReaderFindDocument.Empty
        } else {
          withContext(Dispatchers.Default) {
            ReaderFindDocument.build(
              displayTitle = context.displayTitle,
              bylineText = context.bylineText,
              markdownNode = successState?.node,
              markdownContent = successState?.content.orEmpty(),
              blockImages = shouldBlockImage,
            )
          }
        }
    }

  val findQueryText = queryState.text.toString()
  LaunchedEffect(findQueryText, isOpen) {
    if (isOpen && findQueryText.isEmpty()) {
      viewportAnchorLazyIndex =
        currentSettledFindContext.value?.firstVisibleLazyIndexProvider?.invoke() ?: 0
    }
  }

  val findResultsState =
    produceState(initialValue = ReaderFindResults.Empty, isOpen, findDocument, findQueryText) {
      value =
        if (!isOpen || findQueryText.isEmpty() || findDocument.leaves.isEmpty()) {
          ReaderFindResults.Empty
        } else {
          withContext(Dispatchers.Default) { findDocument.search(findQueryText) }
        }
    }
  val findResults = findResultsState.value

  LaunchedEffect(findResults, isOpen) {
    if (!isOpen || findResults.matches.isEmpty()) {
      activeMatchIndex = -1
      scrollRequest = null
    } else {
      val resolveIndex = currentSettledFindContext.value?.resolveLazyIndex ?: { 0 }
      val initialIndex =
        resolveViewportInitialMatchIndex(
          matches = findResults.matches,
          resolveLazyIndex = resolveIndex,
          anchorLazyIndex = viewportAnchorLazyIndex,
        )
      activeMatchIndex = initialIndex
      val match = findResults.matches.getOrNull(initialIndex)
      if (match != null) {
        scrollRequest = ReaderFindScrollRequest(token = ++scrollToken, match = match)
      }
    }
  }

  val passiveFindHighlightColor =
    AppTheme.colorScheme.settledPrimary.copy(alpha = if (isDarkTheme) 0.22f else 0.18f)
  val activeFindHighlightColor =
    AppTheme.colorScheme.settledPrimary.copy(alpha = if (isDarkTheme) 0.48f else 0.36f)
  val settledFindPresentation =
    remember(
      isOpen,
      findResults,
      activeMatchIndex,
      passiveFindHighlightColor,
      activeFindHighlightColor,
    ) {
      if (!isOpen || findResults.matches.isEmpty()) {
        null
      } else {
        ReaderFindPresentation(
          results = findResults,
          activeMatchIndex = activeMatchIndex,
          passiveHighlightColor = passiveFindHighlightColor,
          activeHighlightColor = activeFindHighlightColor,
          onActiveMatchBoundsMeasured = {},
        )
      }
    }
  val presentationState = rememberUpdatedState(settledFindPresentation)

  return remember(queryState) {
    ReaderFindState(
      queryState = queryState,
      isOpenState = isOpenState,
      focusRequestTickState = focusRequestTickState,
      activeMatchIndexState = activeMatchIndexState,
      scrollRequestState = scrollRequestState,
      findResultsState = findResultsState,
      presentationState = presentationState,
      onOpen = {
        if (currentSettledPostId.value != null) {
          currentOnPromoteAutoSelect()
          if (!isOpen) {
            viewportAnchorLazyIndex =
              currentSettledFindContext.value?.firstVisibleLazyIndexProvider?.invoke() ?: 0
            isOpen = true
          }
          focusRequestTick++
          currentOnCollapsePanel()
          true
        } else {
          false
        }
      },
      onClose = {
        isOpen = false
        queryState.clearText()
        activeMatchIndex = -1
        scrollRequest = null
      },
      onStepMatch = { delta ->
        val matches = findResultsState.value.matches
        if (matches.isNotEmpty()) {
          val nextIndex =
            if (activeMatchIndex in matches.indices) {
              (activeMatchIndex + delta + matches.size) % matches.size
            } else {
              0
            }
          activeMatchIndex = nextIndex
          scrollRequest = ReaderFindScrollRequest(token = ++scrollToken, match = matches[nextIndex])
        }
      },
    )
  }
}

@Stable
internal class ReaderFindState(
  val queryState: TextFieldState,
  private val isOpenState: ComposeState<Boolean>,
  private val focusRequestTickState: ComposeState<Int>,
  private val activeMatchIndexState: ComposeState<Int>,
  private val scrollRequestState: ComposeState<ReaderFindScrollRequest?>,
  private val findResultsState: ComposeState<ReaderFindResults>,
  private val presentationState: ComposeState<ReaderFindPresentation?>,
  private val onOpen: () -> Boolean,
  private val onClose: () -> Unit,
  private val onStepMatch: (Int) -> Unit,
) {
  val isOpen: Boolean
    get() = isOpenState.value

  val focusRequestTick: Int
    get() = focusRequestTickState.value

  val activeMatchIndex: Int
    get() = activeMatchIndexState.value

  val matchCount: Int
    get() = findResultsState.value.matches.size

  val scrollRequest: ReaderFindScrollRequest?
    get() = scrollRequestState.value

  val presentation: ReaderFindPresentation?
    get() = presentationState.value

  fun open(): Boolean = onOpen()

  fun close() {
    onClose()
  }

  fun stepMatch(delta: Int) {
    onStepMatch(delta)
  }
}
