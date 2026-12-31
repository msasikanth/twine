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

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.selectAll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.IconButtonSize
import dev.sasikanth.rss.reader.resources.icons.ArrowDown
import dev.sasikanth.rss.reader.resources.icons.ArrowUp
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.Search
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.utils.matchesPrimaryShortcut
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonClose
import twine.shared.generated.resources.readerFindMatchCount
import twine.shared.generated.resources.readerFindNextMatch
import twine.shared.generated.resources.readerFindPlaceholder
import twine.shared.generated.resources.readerFindPreviousMatch

@Composable
internal fun ReaderFindBar(
  queryState: TextFieldState,
  matchCount: Int,
  activeMatchIndex: Int,
  focusRequestTick: Int,
  isDarkTheme: Boolean,
  onPreviousMatch: () -> Unit,
  onNextMatch: () -> Unit,
  onClose: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val focusRequester = remember { FocusRequester() }
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current

  LaunchedEffect(focusRequestTick) {
    focusRequester.requestFocus()
    if (focusRequestTick > 1 && queryState.text.isNotEmpty()) {
      queryState.edit { selectAll() }
    }
  }

  Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    Row(
      modifier =
        Modifier.widthIn(max = 640.dp)
          .fillMaxWidth()
          .height(52.dp)
          .dropShadow(shape = FindBarShape) {
            color = Color.Black.copy(alpha = if (isDarkTheme) 0.22f else 0.08f)
            offset = Offset(0f, 2.dp.toPx())
            radius = 8.dp.toPx()
            spread = 0f
          }
          .clip(FindBarShape)
          .background(colorScheme.surfaceContainerHigh)
          .border(width = 1.dp, color = colorScheme.outlineVariant, shape = FindBarShape)
          .padding(start = 16.dp, end = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
        modifier = Modifier.requiredSize(20.dp),
        imageVector = TwineIcons.Search,
        contentDescription = null,
        tint = colorScheme.onSurfaceVariant,
      )

      BasicTextField(
        state = queryState,
        modifier =
          Modifier.weight(1f).focusRequester(focusRequester).onPreviewKeyEvent { event ->
            when {
              event.type == KeyEventType.KeyDown && event.key == Key.Escape -> {
                onClose()
                true
              }
              event.type == KeyEventType.KeyDown &&
                (event.key == Key.Enter || event.key == Key.NumPadEnter) -> {
                if (event.isShiftPressed) onPreviousMatch() else onNextMatch()
                true
              }
              event.matchesPrimaryShortcut(Key.G, requireShift = false) -> {
                onNextMatch()
                true
              }
              event.matchesPrimaryShortcut(Key.G, requireShift = true) -> {
                onPreviousMatch()
                true
              }
              event.matchesPrimaryShortcut(Key.F, requireShift = false) -> {
                if (queryState.text.isNotEmpty()) {
                  queryState.edit { selectAll() }
                }
                true
              }
              else -> false
            }
          },
        lineLimits = TextFieldLineLimits.SingleLine,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colorScheme.onSurface),
        cursorBrush = SolidColor(colorScheme.onSurface),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        onKeyboardAction = {
          focusManager.clearFocus()
          keyboardController?.hide()
        },
        decorator = { innerTextField ->
          Box(contentAlignment = Alignment.CenterStart) {
            if (queryState.text.isEmpty()) {
              Text(
                text = stringResource(Res.string.readerFindPlaceholder),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            innerTextField()
          }
        },
      )

      if (queryState.text.isNotEmpty()) {
        val currentDisplay =
          if (matchCount > 0 && activeMatchIndex >= 0) activeMatchIndex + 1 else 0
        Text(
          text = stringResource(Res.string.readerFindMatchCount, currentDisplay, matchCount),
          style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
          modifier = Modifier.padding(horizontal = 4.dp),
        )
      }

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        IconButton(
          icon = TwineIcons.ArrowUp,
          contentDescription = stringResource(Res.string.readerFindPreviousMatch),
          size = IconButtonSize.Small,
          enabled = matchCount > 0,
          onClick = onPreviousMatch,
        )
        IconButton(
          icon = TwineIcons.ArrowDown,
          contentDescription = stringResource(Res.string.readerFindNextMatch),
          size = IconButtonSize.Small,
          enabled = matchCount > 0,
          onClick = onNextMatch,
        )
        IconButton(
          icon = TwineIcons.Close,
          contentDescription = stringResource(Res.string.buttonClose),
          size = IconButtonSize.Small,
          onClick = onClose,
        )
      }
    }
  }
}

private val FindBarShape = SmoothRoundedCornerShape(28.dp)
