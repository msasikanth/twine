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

import androidx.compose.runtime.Immutable

@Immutable data class ArticleTtsVoice(val id: Int, val label: String)

val DefaultSupertonicVoices: List<ArticleTtsVoice> =
  listOf(
    ArticleTtsVoice(id = 0, label = "Clara"),
    ArticleTtsVoice(id = 1, label = "Luna"),
    ArticleTtsVoice(id = 2, label = "Juno"),
    ArticleTtsVoice(id = 3, label = "Maya"),
    ArticleTtsVoice(id = 4, label = "Nora"),
    ArticleTtsVoice(id = 5, label = "Felix"),
    ArticleTtsVoice(id = 6, label = "Atlas"),
    ArticleTtsVoice(id = 7, label = "Rowan"),
    ArticleTtsVoice(id = 8, label = "Owen"),
    ArticleTtsVoice(id = 9, label = "Milo"),
  )
