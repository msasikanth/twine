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

package dev.sasikanth.rss.reader.reader.highlights

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.contextmenu.builder.item
import androidx.compose.foundation.text.contextmenu.modifier.appendTextContextMenuComponents
import androidx.compose.ui.Modifier

private object HighlightMenuKey

private object AddNoteMenuKey

@OptIn(ExperimentalFoundationApi::class)
internal actual fun Modifier.readerSelectionContextMenu(
  enabled: Boolean,
  highlightLabel: String,
  addNoteLabel: String,
  onHighlight: () -> Unit,
  onAddNote: () -> Unit,
): Modifier {
  return this.appendTextContextMenuComponents {
    if (enabled) {
      separator()
      item(key = HighlightMenuKey, label = highlightLabel) {
        onHighlight()
        close()
      }
      item(key = AddNoteMenuKey, label = addNoteLabel) {
        onAddNote()
        close()
      }
    }
  }
}
