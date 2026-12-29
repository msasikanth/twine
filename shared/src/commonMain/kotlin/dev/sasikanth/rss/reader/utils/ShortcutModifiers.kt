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

package dev.sasikanth.rss.reader.utils

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type

expect val usesMetaAsPrimaryShortcutModifier: Boolean

val KeyEvent.isPrimaryShortcutModifierPressed: Boolean
  get() =
    if (usesMetaAsPrimaryShortcutModifier) {
      isMetaPressed && !isCtrlPressed && !isAltPressed
    } else {
      isCtrlPressed && !isMetaPressed && !isAltPressed
    }

val KeyEvent.hasAnyShortcutModifierPressed: Boolean
  get() = isMetaPressed || isCtrlPressed || isAltPressed

fun formatPrimaryShortcut(keyLabel: String): String =
  if (usesMetaAsPrimaryShortcutModifier) "⌘$keyLabel" else "Ctrl+$keyLabel"

fun formatPrimaryShiftShortcut(keyLabel: String): String =
  if (usesMetaAsPrimaryShortcutModifier) "⇧⌘$keyLabel" else "Ctrl+Shift+$keyLabel"

fun KeyEvent.matchesPrimaryShortcut(key: Key, requireShift: Boolean = false): Boolean =
  type == KeyEventType.KeyDown &&
    this.key == key &&
    isPrimaryShortcutModifierPressed &&
    isShiftPressed == requireShift
