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
import android.os.SystemClock
import android.util.Log
import com.google.android.play.core.splitinstall.SplitInstallHelper
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig
import java.io.File

class SherpaAndroidEngineFactoryImpl : AndroidSherpaEngineFactory {

  override fun create(context: Context, modelDir: File): AndroidSherpaEngine {
    loadNativeLibrary(context)

    val supertonicConfig =
      OfflineTtsSupertonicModelConfig(
        durationPredictor = File(modelDir, "duration_predictor.int8.onnx").absolutePath,
        textEncoder = File(modelDir, "text_encoder.int8.onnx").absolutePath,
        vectorEstimator = File(modelDir, "vector_estimator.int8.onnx").absolutePath,
        vocoder = File(modelDir, "vocoder.int8.onnx").absolutePath,
        ttsJson = File(modelDir, "tts.json").absolutePath,
        unicodeIndexer = File(modelDir, "unicode_indexer.bin").absolutePath,
        voiceStyle = File(modelDir, "voice.bin").absolutePath,
      )
    val numThreads = resolveAndroidTtsThreadCount()
    val modelConfig =
      OfflineTtsModelConfig(
        supertonic = supertonicConfig,
        numThreads = numThreads,
        provider = "cpu",
        debug = false,
      )
    val config = OfflineTtsConfig(model = modelConfig)
    val tts = OfflineTts(assetManager = null, config = config)

    return SherpaAndroidEngineImpl(tts)
  }

  private fun loadNativeLibrary(context: Context) {
    try {
      SplitInstallHelper.loadLibrary(context, "sherpa-onnx-jni")
    } catch (e: UnsatisfiedLinkError) {
      Log.w(TAG, "SplitInstallHelper failed to load sherpa-onnx-jni, falling back", e)
      System.loadLibrary("sherpa-onnx-jni")
    }
  }
}

private class SherpaAndroidEngineImpl(private val tts: OfflineTts) : AndroidSherpaEngine {

  private val stepController = AdaptiveTtsStepController()

  override fun synthesize(
    text: String,
    voiceId: Int,
    speed: Float,
    shouldContinue: () -> Boolean,
  ): SynthesizedSpeech? {
    val maxSpeakerId = (tts.numSpeakers() - 1).coerceAtLeast(0)
    val genConfig =
      GenerationConfig(
        sid = voiceId.coerceIn(0, maxSpeakerId),
        speed =
          speed.coerceIn(
            ArticleTtsModelSpec.MIN_SPEECH_SPEED,
            ArticleTtsModelSpec.MAX_SPEECH_SPEED,
          ),
        numSteps = stepController.currentNumSteps(),
        extra = mapOf("lang" to "na", "silence_duration" to "0.2"),
      )

    val startElapsedMs = SystemClock.elapsedRealtime()
    val audio =
      try {
        tts.generateWithConfigAndCallback(text, genConfig) { _ -> if (shouldContinue()) 1 else 0 }
      } catch (e: Throwable) {
        Log.e(TAG, "Failed to synthesize speech segment", e)
        return null
      }
    val synthElapsedMs = SystemClock.elapsedRealtime() - startElapsedMs

    if (!shouldContinue()) return null
    val samples = audio.samples
    if (samples.isEmpty()) return null
    val pcm16Le = floatsToPcm16Le(samples)
    val audioDurationMs = SpeechTimeline.pcm16MonoDurationMs(pcm16Le.size, audio.sampleRate)
    stepController.recordSynthesis(
      synthElapsedMs = synthElapsedMs,
      audioDurationMs = audioDurationMs,
    )
    return SynthesizedSpeech(pcm16Le = pcm16Le, sampleRate = audio.sampleRate)
  }

  override fun release() {
    tts.release()
  }
}

private const val TAG = "SherpaTtsEngine"
