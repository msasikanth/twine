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

import com.benasher44.uuid.Uuid
import dev.sasikanth.rss.reader.core.model.local.BlockedWordTarget

sealed interface BlockedWordsEvent {

  data class AddBlockedWord(val word: String) : BlockedWordsEvent

  data class SaveFilter(
    val id: Uuid?,
    val word: String,
    val targets: Set<BlockedWordTarget>,
    val matchWholeWord: Boolean,
    val isGlobal: Boolean,
    val feedIds: Set<String>,
    val groupIds: Set<String>,
  ) : BlockedWordsEvent

  data class DeleteBlockedWord(val id: Uuid) : BlockedWordsEvent
}
