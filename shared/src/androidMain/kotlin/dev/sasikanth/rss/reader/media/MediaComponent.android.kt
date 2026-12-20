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

import dev.sasikanth.rss.reader.media.tts.AndroidArticleTtsManager
import dev.sasikanth.rss.reader.media.tts.AndroidSherpaTtsEngine
import dev.sasikanth.rss.reader.media.tts.AndroidTtsEngineModuleInstaller
import dev.sasikanth.rss.reader.media.tts.AndroidTtsEngineModuleInstallerImpl
import dev.sasikanth.rss.reader.media.tts.ArticleTtsManager
import dev.sasikanth.rss.reader.media.tts.SpeechSynthesizer
import me.tatarka.inject.annotations.Provides

actual interface MediaPlatformComponent {

  @Provides fun AndroidAudioPlayer.bind(): AudioPlayer = this

  @Provides fun AndroidArticleTtsManager.bind(): ArticleTtsManager = this

  @Provides fun AndroidSherpaTtsEngine.bind(): SpeechSynthesizer = this

  @Provides fun AndroidTtsEngineModuleInstallerImpl.bind(): AndroidTtsEngineModuleInstaller = this
}
