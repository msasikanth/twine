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

package dev.sasikanth.rss.reader.media

import coil3.ImageLoader
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.media.tts.AndroidArticleTtsManager
import dev.sasikanth.rss.reader.media.tts.SpeechSynthesizer
import kotlinx.coroutines.flow.MutableStateFlow

data class AndroidSpeechPlaybackState(val postId: String, val segmentIndex: Int, val voiceId: Int)

object MediaServiceDependencies {
  @Volatile var settingsRepository: SettingsRepository? = null
  @Volatile var imageLoader: ImageLoader? = null
  @Volatile var speechSynthesizer: SpeechSynthesizer? = null
  @Volatile var articleTtsManager: AndroidArticleTtsManager? = null
  val speechPlaybackState = MutableStateFlow<AndroidSpeechPlaybackState?>(null)
}
