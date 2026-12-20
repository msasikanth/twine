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

package dev.sasikanth.rss.reader.media.tts

import android.content.IntentSender

object AndroidTtsSplitConfirmationBridge {
  @Volatile private var launcher: ((IntentSender) -> Unit)? = null

  fun register(action: (IntentSender) -> Unit) {
    launcher = action
  }

  fun unregister(action: (IntentSender) -> Unit) {
    if (launcher === action) {
      launcher = null
    }
  }

  fun launch(intentSender: IntentSender): Boolean {
    val current = launcher ?: return false
    current(intentSender)
    return true
  }
}
