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

import kotlin.math.roundToLong

class SynthesizedSpeech(val pcm16Le: ByteArray, val sampleRate: Int)

fun interface SpeechSynthesizer {
  fun synthesize(
    text: String,
    voiceId: Int,
    speed: Float,
    shouldContinue: () -> Boolean,
  ): SynthesizedSpeech?
}

internal fun SpeechSynthesizer.synthesizeNormalizedSegment(
  text: String,
  voiceId: Int,
  shouldContinue: () -> Boolean,
): SynthesizedSpeech? {
  if (!shouldContinue()) return null
  val normalized = SpeechTextNormalizer.normalize(text)
  val parts = SpeechTextNormalizer.splitForSynthesis(normalized)
  if (parts.isEmpty()) return null

  if (parts.size == 1) {
    return synthesize(
      text = parts[0],
      voiceId = voiceId,
      speed = 1.0f,
      shouldContinue = shouldContinue,
    )
  }

  val chunks = mutableListOf<ByteArray>()
  var sampleRate = 0
  var totalBytes = 0
  for (part in parts) {
    if (!shouldContinue()) return null
    val audio =
      synthesize(text = part, voiceId = voiceId, speed = 1.0f, shouldContinue = shouldContinue)
        ?: continue
    if (audio.pcm16Le.isEmpty() || audio.sampleRate <= 0) continue
    if (sampleRate == 0) {
      sampleRate = audio.sampleRate
    }
    chunks += audio.pcm16Le
    totalBytes += audio.pcm16Le.size
  }

  if (chunks.isEmpty() || sampleRate <= 0) return null
  if (chunks.size == 1) return SynthesizedSpeech(chunks[0], sampleRate)

  val combined = ByteArray(totalBytes)
  var offset = 0
  for (chunk in chunks) {
    chunk.copyInto(combined, destinationOffset = offset)
    offset += chunk.size
  }
  return SynthesizedSpeech(pcm16Le = combined, sampleRate = sampleRate)
}

fun floatsToPcm16Le(samples: FloatArray): ByteArray {
  val output = ByteArray(samples.size * 2)
  var outIndex = 0
  for (sample in samples) {
    val clamped = sample.coerceIn(-1f, 1f)
    val value =
      (clamped * 32767f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
    output[outIndex++] = (value and 0xFF).toByte()
    output[outIndex++] = ((value ushr 8) and 0xFF).toByte()
  }
  return output
}

object SpeechTimeline {
  fun estimateSpeechDurationMs(text: String, speed: Float = 1.0f): Long {
    val safeSpeed =
      speed.coerceIn(ArticleTtsModelSpec.MIN_SPEECH_SPEED, ArticleTtsModelSpec.MAX_SPEECH_SPEED)
    return ((text.length / 13.0) * 1000.0 / safeSpeed).roundToLong().coerceAtLeast(800L)
  }

  fun pcm16MonoDurationMs(byteCount: Int, sampleRate: Int): Long {
    if (byteCount <= 0 || sampleRate <= 0) return 0L
    return ((byteCount.toDouble() / (sampleRate * 2.0)) * 1000.0).roundToLong().coerceAtLeast(1L)
  }
}
