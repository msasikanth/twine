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

package dev.sasikanth.rss.reader.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.resources.icons.ArrowDown
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.E_INK_BOTTOM_BAR_HEIGHT
import dev.sasikanth.rss.reader.utils.jumpScrollListPage
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.eInkNextPage
import twine.shared.generated.resources.eInkPreviousPage

@Composable
internal fun EInkListPaginationBar(
  listState: LazyListState,
  modifier: Modifier = Modifier,
  includeNavigationBarInset: Boolean = true,
  topInsetPx: () -> Int = { 0 },
  extraBottomInsetPx: () -> Int = { 0 },
) {
  val colorScheme = AppTheme.colorScheme
  val coroutineScope = rememberCoroutineScope()
  val canScrollBackward = listState.canScrollBackward
  val canScrollForward = listState.canScrollForward
  var barHeightPx by remember { mutableIntStateOf(0) }

  if (!canScrollBackward && !canScrollForward) return

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .onSizeChanged { barHeightPx = it.height }
        .background(colorScheme.backdrop)
        .then(
          if (includeNavigationBarInset) {
            Modifier.windowInsetsPadding(WindowInsets.navigationBars)
          } else {
            Modifier
          }
        )
  ) {
    HorizontalDivider(thickness = 1.dp, color = colorScheme.outlineVariant)

    Row(
      modifier = Modifier.fillMaxWidth().height(E_INK_LIST_PAGINATION_BAR_HEIGHT),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      EInkPaginationAction(
        label = stringResource(Res.string.eInkPreviousPage),
        enabled = canScrollBackward,
        rotationDegrees = 180f,
        onClick = {
          coroutineScope.launch {
            listState.jumpScrollListPage(
              forward = false,
              topInsetPx = topInsetPx(),
              bottomInsetPx = barHeightPx + extraBottomInsetPx(),
            )
          }
        },
        modifier = Modifier.weight(1f).fillMaxHeight(),
      )

      VerticalDivider(thickness = 1.dp, color = colorScheme.outlineVariant)

      EInkPaginationAction(
        label = stringResource(Res.string.eInkNextPage),
        enabled = canScrollForward,
        rotationDegrees = 0f,
        onClick = {
          coroutineScope.launch {
            listState.jumpScrollListPage(
              forward = true,
              topInsetPx = topInsetPx(),
              bottomInsetPx = barHeightPx + extraBottomInsetPx(),
            )
          }
        },
        modifier = Modifier.weight(1f).fillMaxHeight(),
      )
    }
  }
}

@Composable
private fun EInkPaginationAction(
  label: String,
  enabled: Boolean,
  rotationDegrees: Float,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val contentColor = if (enabled) colorScheme.onSurface else colorScheme.outlineVariant

  Row(
    modifier =
      modifier
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
  ) {
    Icon(
      imageVector = TwineIcons.ArrowDown,
      contentDescription = null,
      tint = contentColor,
      modifier = Modifier.size(16.dp).rotate(rotationDegrees),
    )

    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = contentColor,
      maxLines = 1,
    )
  }
}

internal val E_INK_LIST_PAGINATION_BAR_HEIGHT = E_INK_BOTTOM_BAR_HEIGHT
