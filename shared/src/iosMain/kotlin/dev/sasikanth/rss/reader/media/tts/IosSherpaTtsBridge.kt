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

import dev.sasikanth.rss.reader.di.scopes.AppScope
import kotlin.concurrent.AtomicReference
import me.tatarka.inject.annotations.Inject

interface IosSherpaTtsNativeEngine {
  fun synthesize(
    modelDirPath: String,
    text: String,
    voiceId: Int,
    speed: Float,
    shouldContinue: () -> Boolean,
  ): SynthesizedSpeech?

  fun releaseEngine()
}

object IosSherpaTtsBridge {
  private val engineRef = AtomicReference<IosSherpaTtsNativeEngine?>(null)

  fun register(engine: IosSherpaTtsNativeEngine) {
    engineRef.value = engine
  }

  fun unregister() {
    engineRef.value = null
  }

  internal fun current(): IosSherpaTtsNativeEngine? = engineRef.value
}

@Inject
@AppScope
class IosSherpaTtsEngine(private val ttsManager: IosArticleTtsManager) : SpeechSynthesizer {

  init {
    ttsManager.addBeforeDeleteHook { IosSherpaTtsBridge.current()?.releaseEngine() }
  }

  override fun synthesize(
    text: String,
    voiceId: Int,
    speed: Float,
    shouldContinue: () -> Boolean,
  ): SynthesizedSpeech? {
    if (text.isBlank() || !shouldContinue()) return null
    val modelDirPath = ttsManager.installedModelDirPath() ?: return null
    val nativeEngine = IosSherpaTtsBridge.current() ?: return null
    return nativeEngine.synthesize(
      modelDirPath = modelDirPath,
      text = text,
      voiceId = voiceId,
      speed = speed,
      shouldContinue = shouldContinue,
    )
  }
}
