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

package dev.sasikanth.rss.reader.main.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.utils.formatPrimaryShiftShortcut
import dev.sasikanth.rss.reader.utils.formatPrimaryShortcut
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.bookmarks
import twine.shared.generated.resources.cdLoadFullArticle
import twine.shared.generated.resources.commandPaletteTitle
import twine.shared.generated.resources.commandSeekBackward
import twine.shared.generated.resources.commandSeekForward
import twine.shared.generated.resources.commandToggleReadStatus
import twine.shared.generated.resources.commandToggleSidebar
import twine.shared.generated.resources.discoveryTitle
import twine.shared.generated.resources.downloads
import twine.shared.generated.resources.insights
import twine.shared.generated.resources.keyboardShortcutsAddFeed
import twine.shared.generated.resources.keyboardShortcutsClose
import twine.shared.generated.resources.keyboardShortcutsMarkAsUnread
import twine.shared.generated.resources.keyboardShortcutsNextPost
import twine.shared.generated.resources.keyboardShortcutsOpenInBrowser
import twine.shared.generated.resources.keyboardShortcutsOpenPost
import twine.shared.generated.resources.keyboardShortcutsPlayPause
import twine.shared.generated.resources.keyboardShortcutsPreviousPost
import twine.shared.generated.resources.keyboardShortcutsRefresh
import twine.shared.generated.resources.keyboardShortcutsScrollDown
import twine.shared.generated.resources.keyboardShortcutsSearch
import twine.shared.generated.resources.keyboardShortcutsSectionGlobal
import twine.shared.generated.resources.keyboardShortcutsSectionPostList
import twine.shared.generated.resources.keyboardShortcutsSectionReader
import twine.shared.generated.resources.keyboardShortcutsSettings
import twine.shared.generated.resources.keyboardShortcutsShowShortcuts
import twine.shared.generated.resources.keyboardShortcutsTitle
import twine.shared.generated.resources.keyboardShortcutsToggleBookmark
import twine.shared.generated.resources.readerFindInArticle
import twine.shared.generated.resources.readerSettings
import twine.shared.generated.resources.screenHome

@Composable
internal fun KeyboardShortcutsSheet(onDismiss: () -> Unit, modifier: Modifier = Modifier) {
  ModalSheet(
    onDismissRequest = onDismiss,
    modifier = modifier,
    containerColor = AppTheme.colorScheme.surfaceContainerLowest,
    contentColor = AppTheme.colorScheme.onSurface,
  ) {
    val scrollState = rememberScrollState()
    val scrollbarHoverState = rememberScrollbarHoverState()
    Box(modifier = Modifier.fillMaxWidth().trackScrollbarHover(scrollbarHoverState)) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .verticalScroll(scrollState)
            .padding(horizontal = 24.dp)
            .padding(top = 8.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
      ) {
        Text(
          text = stringResource(Res.string.keyboardShortcutsTitle),
          style = MaterialTheme.typography.titleLarge,
        )

        ShortcutSection(
          title = stringResource(Res.string.keyboardShortcutsSectionGlobal),
          shortcuts =
            listOf(
              formatPrimaryShortcut("K") to stringResource(Res.string.commandPaletteTitle),
              formatPrimaryShortcut("R") to stringResource(Res.string.keyboardShortcutsRefresh),
              formatPrimaryShiftShortcut("F") to stringResource(Res.string.keyboardShortcutsSearch),
              formatPrimaryShortcut("N") to stringResource(Res.string.keyboardShortcutsAddFeed),
              formatPrimaryShortcut("\\") to stringResource(Res.string.commandToggleSidebar),
              formatPrimaryShortcut("1") to stringResource(Res.string.screenHome),
              formatPrimaryShortcut("2") to stringResource(Res.string.discoveryTitle),
              formatPrimaryShortcut("3") to stringResource(Res.string.bookmarks),
              formatPrimaryShortcut("4") to stringResource(Res.string.downloads),
              formatPrimaryShortcut("5") to stringResource(Res.string.insights),
              formatPrimaryShortcut(",") to stringResource(Res.string.keyboardShortcutsSettings),
              formatPrimaryShortcut("/") to
                stringResource(Res.string.keyboardShortcutsShowShortcuts),
            ),
        )

        ShortcutSection(
          title = stringResource(Res.string.keyboardShortcutsSectionPostList),
          shortcuts =
            listOf(
              "J  ↓" to stringResource(Res.string.keyboardShortcutsNextPost),
              "K  ↑" to stringResource(Res.string.keyboardShortcutsPreviousPost),
              "↵" to stringResource(Res.string.keyboardShortcutsOpenPost),
              "B" to stringResource(Res.string.keyboardShortcutsToggleBookmark),
              "U" to stringResource(Res.string.commandToggleReadStatus),
              "V" to stringResource(Res.string.keyboardShortcutsOpenInBrowser),
            ),
        )

        ShortcutSection(
          title = stringResource(Res.string.keyboardShortcutsSectionReader),
          shortcuts =
            listOf(
              "→" to stringResource(Res.string.keyboardShortcutsNextPost),
              "←" to stringResource(Res.string.keyboardShortcutsPreviousPost),
              formatPrimaryShortcut("F") to stringResource(Res.string.readerFindInArticle),
              "F" to stringResource(Res.string.cdLoadFullArticle),
              "B" to stringResource(Res.string.keyboardShortcutsToggleBookmark),
              "U" to stringResource(Res.string.keyboardShortcutsMarkAsUnread),
              "V" to stringResource(Res.string.keyboardShortcutsOpenInBrowser),
              "S" to stringResource(Res.string.readerSettings),
              "Space / PgDn" to stringResource(Res.string.keyboardShortcutsScrollDown),
              "Space" to stringResource(Res.string.keyboardShortcutsPlayPause),
              "[" to stringResource(Res.string.commandSeekBackward),
              "]" to stringResource(Res.string.commandSeekForward),
              "Esc" to stringResource(Res.string.keyboardShortcutsClose),
            ),
        )
      }

      VerticalScrollbar(
        scrollState = scrollState,
        hoverState = scrollbarHoverState,
        modifier =
          Modifier.align(Alignment.CenterEnd)
            .fillMaxHeight()
            .padding(top = 4.dp, bottom = 4.dp, end = 4.dp),
      )
    }
  }
}

@Composable
private fun ShortcutSection(title: String, shortcuts: List<Pair<String, String>>) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(
      text = title,
      style = MaterialTheme.typography.labelLarge,
      color = AppTheme.colorScheme.onSurfaceVariant,
    )

    shortcuts.forEach { (keys, label) -> ShortcutRow(keys = keys, label = label) }
  }
}

@Composable
private fun ShortcutRow(keys: String, label: String) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(text = label, style = MaterialTheme.typography.bodyLarge)

    Text(
      text = keys,
      style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
      color = AppTheme.colorScheme.onSurface,
      modifier =
        Modifier.clip(RoundedCornerShape(6.dp))
          .background(AppTheme.colorScheme.surfaceContainerHigh)
          .padding(vertical = 4.dp, horizontal = 8.dp),
    )
  }
}
