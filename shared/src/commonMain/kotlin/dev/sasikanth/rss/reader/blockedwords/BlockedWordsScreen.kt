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
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.SimpleTopAppBar
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.BlockedWord
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.DeleteOutline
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
import twine.shared.generated.resources.delete
import twine.shared.generated.resources.readLess
import twine.shared.generated.resources.readMore

@Composable
fun BlockedWordsScreen(
  viewModel: BlockedWordsViewModel,
  goBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val translucentStyles = LocalTranslucentStyles.current
  val containerShape = RoundedCornerShape(50)

  Scaffold(
    modifier = modifier,
    topBar = {
      SimpleTopAppBar(title = stringResource(Res.string.blockedWords), onBackClick = goBack)
    },
    containerColor = Color.Transparent,
    contentColor = Color.Unspecified,
  ) { innerPadding ->
    val newBlockedWord = rememberTextFieldState()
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
            textStyle = MaterialTheme.typography.labelLarge,
            shape = containerShape,
            enabled = true,
            colors =
              TextFieldDefaults.colors(
                unfocusedContainerColor = translucentStyles.default.background,
                focusedContainerColor = translucentStyles.default.background,
                disabledContainerColor = translucentStyles.default.background,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                disabledIndicatorColor = Color.Transparent,
                errorIndicatorColor = Color.Transparent,
                cursorColor = AppTheme.colorScheme.primary,
                selectionColors =
                  TextSelectionColors(
                    handleColor = AppTheme.colorScheme.primary,
                    backgroundColor = AppTheme.colorScheme.primary.copy(0.4f),
                  ),
              ),
            placeholder = {
              Text(
                text = stringResource(Res.string.blockedWordsHint),
                style = MaterialTheme.typography.labelLarge,
                color = AppTheme.colorScheme.primary.copy(alpha = 0.4f),
              )
            },
            trailingIcon = {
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
            },
          )
        }

        item { Spacer(Modifier.requiredHeight(16.dp)) }

        item {
          var expanded by remember { mutableStateOf(false) }
          val text = stringResource(Res.string.blockedWordsDesc)
          val readMore = stringResource(Res.string.readMore)
          val readLess = stringResource(Res.string.readLess)

          Text(
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = 24.dp)
                .clickable(
                  interactionSource = remember { MutableInteractionSource() },
                  indication = null,
                  onClick = { expanded = !expanded },
                ),
            text =
              buildAnnotatedString {
                if (expanded) {
                  append(text)
                  append(" ")
                  withStyle(
                    SpanStyle(color = AppTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                  ) {
                    append(readLess)
                  }
                } else {
                  val maxCharCount = 120
                  if (text.length > maxCharCount) {
                    append(text.take(maxCharCount).substringBeforeLast(" "))
                    append("... ")
                    withStyle(
                      SpanStyle(color = AppTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    ) {
                      append(readMore)
                    }
                  } else {
                    append(text)
                  }
                }
              },
            style = MaterialTheme.typography.labelLarge,
            color = AppTheme.colorScheme.onSurfaceVariant,
          )
        }

        item {
          HorizontalDivider(
            modifier = Modifier.padding(top = 16.dp),
            color = AppTheme.colorScheme.outlineVariant,
          )
        }

        if (state.blockedWords.isEmpty()) {
          item {
            Text(
              modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 24.dp),
              text = stringResource(Res.string.blockedWordsEmpty),
              style = MaterialTheme.typography.labelLarge,
              color = AppTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
          }
        }

        itemsIndexed(items = state.blockedWords, key = { _, blockedWord -> blockedWord.id }) {
          index,
          blockedWord ->
          Column(modifier = Modifier.animateItem()) {
            BlockedWordItem(
              modifier = Modifier.padding(horizontal = 24.dp),
              word = blockedWord,
              removeClicked = {
                viewModel.dispatch(BlockedWordsEvent.DeleteBlockedWord(blockedWord.id))
              },
            )

            if (index < state.blockedWords.lastIndex) {
              HorizontalDivider(
                modifier = Modifier.fillMaxWidth(),
                color = AppTheme.colorScheme.outlineVariant,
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
  removeClicked: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth().padding(vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      modifier = Modifier.weight(1f),
      text = word.content,
      style = MaterialTheme.typography.titleMedium,
      color = AppTheme.colorScheme.onSurface,
    )

    IconButton(
      icon = TwineIcons.DeleteOutline,
      contentDescription = stringResource(Res.string.delete),
      onClick = removeClicked,
    )
  }
}
