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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle

@OptIn(ExperimentalComposeUiApi::class)
actual fun String.toClipEntry(): ClipEntry {
  return ClipEntry.withPlainText(this)
}

private const val PAGE_CHANGE_HAPTIC_INTENSITY = 0.45

@Composable
internal actual fun rememberSubtlePageChangeHaptic(): SubtlePageChangeHaptic {
  return remember {
    val generator =
      UIImpactFeedbackGenerator(style = UIImpactFeedbackStyle.UIImpactFeedbackStyleSoft)
    object : SubtlePageChangeHaptic {
      override fun prepare() {
        generator.prepare()
      }

      override fun perform() {
        generator.impactOccurredWithIntensity(PAGE_CHANGE_HAPTIC_INTENSITY)
      }
    }
  }
}
