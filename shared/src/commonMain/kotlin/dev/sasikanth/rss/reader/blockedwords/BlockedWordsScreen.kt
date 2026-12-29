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

package dev.sasikanth.rss.reader.blockedwords

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.benasher44.uuid.uuidFrom
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.SimpleTopAppBar
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.BlockedWord
import dev.sasikanth.rss.reader.core.model.local.BlockedWordTarget
import dev.sasikanth.rss.reader.data.utils.decodeBlockedWordTargets
import dev.sasikanth.rss.reader.data.utils.decodeScopeIds
import dev.sasikanth.rss.reader.data.utils.encodeBlockedWordTargets
import dev.sasikanth.rss.reader.data.utils.encodeScopeIds
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.DeleteOutline
import dev.sasikanth.rss.reader.resources.icons.Tune
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.utils.KeyboardState
import dev.sasikanth.rss.reader.utils.keyboardVisibilityAsState
import dev.sasikanth.rss.reader.utils.restrictContentWidth
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.blockedWords
import twine.shared.generated.resources.blockedWordsDesc
import twine.shared.generated.resources.blockedWordsEmpty
import twine.shared.generated.resources.blockedWordsHint
import twine.shared.generated.resources.buttonAdd
import twine.shared.generated.resources.contentFilterOptions
import twine.shared.generated.resources.contentFilterTargetAuthor
import twine.shared.generated.resources.contentFilterTargetBody
import twine.shared.generated.resources.contentFilterTargetTitle
import twine.shared.generated.resources.contentFilterWholeWordShort
import twine.shared.generated.resources.delete

@Composable
fun BlockedWordsScreen(
  viewModel: BlockedWordsViewModel,
  goBack: () -> Unit,
  modifier: Modifier = Modifier,
  preselectedFeedId: String? = null,
  openAddSheet: Boolean = false,
  launchToken: Long = 0L,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val translucentStyles = LocalTranslucentStyles.current
  val colorScheme = AppTheme.colorScheme
  val containerShape = RoundedCornerShape(50)
  val newBlockedWord = rememberTextFieldState()
  var nextEditorRequestId by rememberSaveable { mutableLongStateOf(0L) }
  var editorRequest by
    rememberSaveable(stateSaver = EditorSheetRequestSaver) {
      mutableStateOf<EditorSheetRequest?>(null)
    }
  var consumedLaunchToken by rememberSaveable { mutableLongStateOf(-1L) }

  LaunchedEffect(preselectedFeedId, openAddSheet, launchToken) {
    if (openAddSheet && preselectedFeedId != null && consumedLaunchToken != launchToken) {
      editorRequest =
        EditorSheetRequest(
          requestId = ++nextEditorRequestId,
          initialFeedIds = setOf(preselectedFeedId),
          initialIsGlobal = false,
        )
      consumedLaunchToken = launchToken
    }
  }

  editorRequest?.let { request ->
    ContentFilterEditorSheet(
      requestKey = request.requestId,
      initialFilter = request.existingFilter,
      initialWord = request.initialWord,
      initialFeedIds = request.initialFeedIds,
      initialGroupIds = request.initialGroupIds,
      initialIsGlobal = request.initialIsGlobal,
      sources = viewModel.sources,
      onSearchQueryChange = viewModel::updateSourceSearchQuery,
      sourceNames = state.sourceNames,
      onSave = { id, word, targets, matchWholeWord, isGlobal, feedIds, groupIds ->
        viewModel.dispatch(
          BlockedWordsEvent.SaveFilter(
            id = id,
            word = word,
            targets = targets,
            matchWholeWord = matchWholeWord,
            isGlobal = isGlobal,
            feedIds = feedIds,
            groupIds = groupIds,
          )
        )
        if (id == null && request.initialWord.isNotBlank()) {
          newBlockedWord.clearText()
        }
        viewModel.updateSourceSearchQuery("")
        editorRequest = null
      },
      onDismiss = {
        viewModel.updateSourceSearchQuery("")
        editorRequest = null
      },
    )
  }

  Scaffold(
    modifier = modifier,
    topBar = {
      SimpleTopAppBar(title = stringResource(Res.string.blockedWords), onBackClick = goBack)
    },
    containerColor = Color.Transparent,
    contentColor = Color.Unspecified,
  ) { innerPadding ->
    val keyboardState by keyboardVisibilityAsState()
    val focusManager = LocalFocusManager.current

    LaunchedEffect(keyboardState) {
      if (keyboardState == KeyboardState.Closed) {
        focusManager.clearFocus()
      }
    }

    val listState = rememberLazyListState()
    val scrollbarHoverState = rememberScrollbarHoverState()
    Box(modifier = Modifier.fillMaxSize().trackScrollbarHover(scrollbarHoverState)) {
      LazyColumn(
        state = listState,
        modifier =
          Modifier.restrictContentWidth()
            .padding(top = innerPadding.calculateTopPadding())
            .edgeToEdgeBottomFade(scrollableState = listState),
        contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding() + 80.dp),
      ) {
        item { Spacer(Modifier.requiredHeight(16.dp)) }

        item {
          TextField(
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = 24.dp)
                .requiredHeight(56.dp)
                .border(1.dp, translucentStyles.default.outline, containerShape),
            state = newBlockedWord,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = {
              if (newBlockedWord.text.isNotBlank()) {
                viewModel.dispatch(BlockedWordsEvent.AddBlockedWord(newBlockedWord.text.toString()))
                newBlockedWord.clearText()
              }
            },
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = MaterialTheme.typography.bodyMedium,
            shape = containerShape,
            enabled = true,
            colors =
              TextFieldDefaults.colors(
                focusedTextColor = colorScheme.onSurface,
                unfocusedTextColor = colorScheme.onSurface,
                disabledTextColor = colorScheme.onSurface.copy(alpha = 0.38f),
                unfocusedContainerColor = translucentStyles.default.background,
                focusedContainerColor = translucentStyles.default.background,
                disabledContainerColor = translucentStyles.default.background,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                errorIndicatorColor = Color.Transparent,
                cursorColor = colorScheme.primary,
                selectionColors =
                  TextSelectionColors(
                    handleColor = colorScheme.primary,
                    backgroundColor = colorScheme.primary.copy(alpha = 0.4f),
                  ),
              ),
            placeholder = {
              Text(
                text = stringResource(Res.string.blockedWordsHint),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
              )
            },
            trailingIcon = {
              Row(
                modifier = Modifier.padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                val hasContent = newBlockedWord.text.isNotBlank()
                AnimatedVisibility(
                  visible = hasContent,
                  enter =
                    fadeIn(FloatingEnterEffectSpec) +
                      expandHorizontally(
                        animationSpec = floatingSpatialSpring(),
                        expandFrom = Alignment.Start,
                      ),
                  exit =
                    fadeOut(FloatingExitEffectSpec) +
                      shrinkHorizontally(
                        animationSpec = floatingSpatialSpring(),
                        shrinkTowards = Alignment.Start,
                      ),
                ) {
                  IconButton(
                    icon = TwineIcons.Check,
                    contentDescription = stringResource(Res.string.buttonAdd),
                    onClick = {
                      viewModel.dispatch(
                        BlockedWordsEvent.AddBlockedWord(newBlockedWord.text.toString())
                      )
                      newBlockedWord.clearText()
                    },
                  )
                }

                IconButton(
                  icon = TwineIcons.Tune,
                  contentDescription = stringResource(Res.string.contentFilterOptions),
                  tint = colorScheme.onSurfaceVariant,
                  onClick = {
                    focusManager.clearFocus()
                    editorRequest =
                      EditorSheetRequest(
                        requestId = ++nextEditorRequestId,
                        initialWord = newBlockedWord.text.toString().trim(),
                      )
                  },
                )
              }
            },
          )
        }

        item { Spacer(Modifier.requiredHeight(12.dp)) }

        item {
          Text(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            text = stringResource(Res.string.blockedWordsDesc),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
          )
        }

        item { Spacer(Modifier.requiredHeight(12.dp)) }

        if (state.blockedWords.isEmpty()) {
          item {
            Text(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
              text = stringResource(Res.string.blockedWordsEmpty),
              style = MaterialTheme.typography.bodyMedium,
              color = colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
          }
        }

        itemsIndexed(items = state.blockedWords, key = { _, blockedWord -> blockedWord.id }) {
          index,
          blockedWord ->
          Column(modifier = Modifier.animateItem()) {
            BlockedWordItem(
              word = blockedWord,
              sourceNames = state.sourceNames,
              onClick = {
                editorRequest =
                  EditorSheetRequest(
                    requestId = ++nextEditorRequestId,
                    existingFilter = blockedWord,
                  )
              },
              removeClicked = {
                viewModel.dispatch(BlockedWordsEvent.DeleteBlockedWord(blockedWord.id))
              },
            )

            if (index < state.blockedWords.lastIndex) {
              HorizontalDivider(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                color = colorScheme.outlineVariant.copy(alpha = 0.4f),
              )
            }
          }
        }
      }

      VerticalScrollbar(
        listState = listState,
        hoverState = scrollbarHoverState,
        modifier =
          Modifier.align(Alignment.CenterEnd)
            .fillMaxHeight()
            .padding(
              top = innerPadding.calculateTopPadding() + 4.dp,
              bottom = innerPadding.calculateBottomPadding() + 8.dp,
              end = 4.dp,
            ),
      )
    }
  }
}

@Composable
private fun BlockedWordItem(
  word: BlockedWord,
  sourceNames: Map<String, String>,
  onClick: () -> Unit,
  removeClicked: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val metadata =
    if (!word.hasDefaultOptions) {
      buildContentFilterMetadata(word = word, sourceNames = sourceNames)
    } else {
      null
    }

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(start = 24.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = word.content,
        style = MaterialTheme.typography.titleMedium,
        color = AppTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      if (!metadata.isNullOrBlank()) {
        Text(
          text = metadata,
          style = MaterialTheme.typography.bodySmall,
          color = AppTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    IconButton(
      icon = TwineIcons.DeleteOutline,
      contentDescription = stringResource(Res.string.delete),
      tint = AppTheme.colorScheme.onSurfaceVariant,
      onClick = removeClicked,
    )
  }
}

@Composable
private fun buildContentFilterMetadata(
  word: BlockedWord,
  sourceNames: Map<String, String>,
): String? {
  val scopePart =
    if (!word.isGlobal) {
      formatScopeSummary(
        feedIds = word.feedIds,
        groupIds = word.groupIds,
        sourceNames = sourceNames,
      )
    } else {
      null
    }

  val targetsPart =
    if (word.targets != BlockedWordTarget.DEFAULT) {
      buildList {
          if (BlockedWordTarget.Title in word.targets) {
            add(stringResource(Res.string.contentFilterTargetTitle))
          }
          if (BlockedWordTarget.Body in word.targets) {
            add(stringResource(Res.string.contentFilterTargetBody))
          }
          if (BlockedWordTarget.Author in word.targets) {
            add(stringResource(Res.string.contentFilterTargetAuthor))
          }
        }
        .mapIndexed { index, label -> if (index == 0) label else label.lowercase() }
        .joinToString(", ")
    } else {
      null
    }

  val wholeWordPart =
    if (word.matchWholeWord) {
      stringResource(Res.string.contentFilterWholeWordShort)
    } else {
      null
    }

  return listOfNotNull(scopePart, targetsPart, wholeWordPart)
    .takeIf { it.isNotEmpty() }
    ?.joinToString(" · ")
}

private data class EditorSheetRequest(
  val requestId: Long,
  val existingFilter: BlockedWord? = null,
  val initialWord: String = "",
  val initialFeedIds: Set<String> = emptySet(),
  val initialGroupIds: Set<String> = emptySet(),
  val initialIsGlobal: Boolean = true,
)

private val EditorSheetRequestSaver =
  listSaver<EditorSheetRequest?, Any?>(
    save = { request ->
      if (request == null) {
        emptyList()
      } else {
        val existing = request.existingFilter
        listOf(
          request.requestId,
          existing?.id?.toString(),
          existing?.content,
          existing?.let { encodeBlockedWordTargets(it.targets) },
          existing?.matchWholeWord,
          existing?.isGlobal,
          existing?.let { encodeScopeIds(it.feedIds) },
          existing?.let { encodeScopeIds(it.groupIds) },
          request.initialWord,
          encodeScopeIds(request.initialFeedIds),
          encodeScopeIds(request.initialGroupIds),
          request.initialIsGlobal,
        )
      }
    },
    restore = { saved ->
      if (saved.isEmpty()) {
        null
      } else {
        val existingId = saved[1] as? String
        val existingFilter =
          if (existingId != null) {
            BlockedWord(
              id = uuidFrom(existingId),
              content = saved[2] as String,
              targets = decodeBlockedWordTargets(saved[3] as? String),
              matchWholeWord = saved[4] as Boolean,
              isGlobal = saved[5] as Boolean,
              feedIds = decodeScopeIds(saved[6] as? String),
              groupIds = decodeScopeIds(saved[7] as? String),
            )
          } else {
            null
          }
        EditorSheetRequest(
          requestId = saved[0] as Long,
          existingFilter = existingFilter,
          initialWord = saved[8] as String,
          initialFeedIds = decodeScopeIds(saved[9] as? String),
          initialGroupIds = decodeScopeIds(saved[10] as? String),
          initialIsGlobal = saved[11] as Boolean,
        )
      }
    },
  )
