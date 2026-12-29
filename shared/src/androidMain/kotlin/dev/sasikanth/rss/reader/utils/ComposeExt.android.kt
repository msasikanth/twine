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

import android.content.ClipData
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.toClipEntry

actual fun String.toClipEntry(): ClipEntry {
  return ClipData.newPlainText(this, this).toClipEntry()
}

@Composable
internal actual fun rememberSubtlePageChangeHaptic(): SubtlePageChangeHaptic {
  val haptic = LocalHapticFeedback.current
  return remember(haptic) {
    object : SubtlePageChangeHaptic {
      override fun perform() {
        haptic.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
      }
    }
  }
}
