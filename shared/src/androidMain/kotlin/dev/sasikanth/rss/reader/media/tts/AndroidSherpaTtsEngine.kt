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

import android.content.Context
import co.touchlab.kermit.Logger
import dev.sasikanth.rss.reader.di.scopes.AppScope
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class AndroidSherpaTtsEngine(
  private val context: Context,
  private val ttsManager: AndroidArticleTtsManager,
) : SpeechSynthesizer {

  private val engineLock = Any()
  private var engine: AndroidSherpaEngine? = null
  private var loadedModelDirPath: String? = null

  init {
    ttsManager.addBeforeDeleteHook { release() }
  }

  override fun synthesize(
    text: String,
    voiceId: Int,
    speed: Float,
    shouldContinue: () -> Boolean,
  ): SynthesizedSpeech? {
    if (text.isBlank() || !shouldContinue()) return null

    synchronized(engineLock) {
      if (!shouldContinue()) return null
      val currentEngine = getOrCreateEngineLocked() ?: return null
      if (!shouldContinue()) return null
      return currentEngine.synthesize(
        text = text,
        voiceId = voiceId,
        speed = speed,
        shouldContinue = shouldContinue,
      )
    }
  }

  fun release() {
    synchronized(engineLock) {
      try {
        engine?.release()
      } catch (e: Throwable) {
        Logger.e(e) { "Failed to release AndroidSherpaEngine" }
      } finally {
        engine = null
        loadedModelDirPath = null
      }
    }
  }

  private fun getOrCreateEngineLocked(): AndroidSherpaEngine? {
    val modelDir = ttsManager.installedModelDir() ?: return null
    val path = modelDir.absolutePath
    val existing = engine
    if (existing != null && loadedModelDirPath == path) {
      return existing
    }

    existing?.release()
    engine = null
    loadedModelDirPath = null

    return try {
      val factoryClass = Class.forName(SHERPA_ANDROID_ENGINE_FACTORY_CLASS)
      val factory =
        factoryClass.getDeclaredConstructor().newInstance() as AndroidSherpaEngineFactory
      val created = factory.create(context, modelDir)
      engine = created
      loadedModelDirPath = path
      created
    } catch (e: Throwable) {
      Logger.e(e) { "Failed to initialize Android sherpa-onnx engine" }
      null
    }
  }
}
