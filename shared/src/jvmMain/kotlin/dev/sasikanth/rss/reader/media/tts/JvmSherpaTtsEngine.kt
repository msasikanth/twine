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

import co.touchlab.kermit.Logger
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsCallback
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig
import dev.sasikanth.rss.reader.di.scopes.AppScope
import java.io.File
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class JvmSherpaTtsEngine(private val ttsManager: JvmArticleTtsManager) : SpeechSynthesizer {

  private val engineLock = Any()
  private var offlineTts: OfflineTts? = null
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
      val tts = getOrCreateEngineLocked() ?: return null
      if (!shouldContinue()) return null

      val maxSpeakerId = (tts.numSpeakers - 1).coerceAtLeast(0)
      val genConfig =
        GenerationConfig().apply {
          setSid(voiceId.coerceIn(0, maxSpeakerId))
          setSpeed(
            speed.coerceIn(
              ArticleTtsModelSpec.MIN_SPEECH_SPEED,
              ArticleTtsModelSpec.MAX_SPEECH_SPEED,
            )
          )
          setNumSteps(ArticleTtsModelSpec.DEFAULT_NUM_STEPS)
          setExtra(hashMapOf("lang" to "na", "silence_duration" to "0.2"))
        }

      val callback = OfflineTtsCallback { if (shouldContinue()) 1 else 0 }
      val audio =
        try {
          tts.generateWithConfigAndCallback(text, genConfig, callback)
        } catch (e: Throwable) {
          Logger.e(e) { "Failed to synthesize speech segment" }
          return null
        }

      if (!shouldContinue() || audio == null) return null
      val samples = audio.samples ?: return null
      if (samples.isEmpty()) return null

      return SynthesizedSpeech(pcm16Le = floatsToPcm16Le(samples), sampleRate = audio.sampleRate)
    }
  }

  fun release() {
    synchronized(engineLock) {
      try {
        offlineTts?.release()
      } catch (e: Throwable) {
        Logger.e(e) { "Failed to release OfflineTts" }
      } finally {
        offlineTts = null
        loadedModelDirPath = null
      }
    }
  }

  private fun getOrCreateEngineLocked(): OfflineTts? {
    val modelDir = ttsManager.installedModelDir() ?: return null
    val path = modelDir.absolutePath
    val existing = offlineTts
    if (existing != null && loadedModelDirPath == path) {
      return existing
    }

    existing?.release()
    offlineTts = null
    loadedModelDirPath = null

    return try {
      val supertonicConfig =
        OfflineTtsSupertonicModelConfig.builder()
          .setDurationPredictor(File(modelDir, "duration_predictor.int8.onnx").absolutePath)
          .setTextEncoder(File(modelDir, "text_encoder.int8.onnx").absolutePath)
          .setVectorEstimator(File(modelDir, "vector_estimator.int8.onnx").absolutePath)
          .setVocoder(File(modelDir, "vocoder.int8.onnx").absolutePath)
          .setTtsJson(File(modelDir, "tts.json").absolutePath)
          .setUnicodeIndexer(File(modelDir, "unicode_indexer.bin").absolutePath)
          .setVoiceStyle(File(modelDir, "voice.bin").absolutePath)
          .build()

      val numThreads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)
      val modelConfig =
        OfflineTtsModelConfig.builder()
          .setSupertonic(supertonicConfig)
          .setNumThreads(numThreads)
          .setProvider("cpu")
          .setDebug(false)
          .build()

      val config = OfflineTtsConfig.builder().setModel(modelConfig).build()
      val created = OfflineTts(config)
      offlineTts = created
      loadedModelDirPath = path
      created
    } catch (e: Throwable) {
      Logger.e(e) { "Failed to initialize sherpa-onnx OfflineTts" }
      null
    }
  }
}
