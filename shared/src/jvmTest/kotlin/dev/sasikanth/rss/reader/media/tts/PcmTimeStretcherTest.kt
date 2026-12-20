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

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PcmTimeStretcherTest {

  private val sampleRate = 24_000

  private fun generateSinePcm(freqHz: Double, durationSeconds: Double): ByteArray {
    val sampleCount = (sampleRate * durationSeconds).toInt()
    val floats =
      FloatArray(sampleCount) { i -> (0.5 * sin(2.0 * PI * freqHz * i / sampleRate)).toFloat() }
    return floatsToPcm16Le(floats)
  }

  private fun estimateFreqByZeroCrossings(pcm16Le: ByteArray): Double {
    val sampleCount = pcm16Le.size / 2
    if (sampleCount < 2) return 0.0
    var crossings = 0
    var prev = readSample(pcm16Le, 0)
    for (i in 1 until sampleCount) {
      val curr = readSample(pcm16Le, i)
      if ((prev < 0 && curr >= 0) || (prev >= 0 && curr < 0)) {
        crossings++
      }
      prev = curr
    }
    val durationSec = sampleCount.toDouble() / sampleRate.toDouble()
    return (crossings / 2.0) / durationSec
  }

  private fun readSample(pcm16Le: ByteArray, index: Int): Short {
    val byteIdx = index * 2
    val lo = pcm16Le[byteIdx].toInt() and 0xFF
    val hi = pcm16Le[byteIdx + 1].toInt()
    return ((hi shl 8) or lo).toShort()
  }

  @Test
  fun passthroughAtUnitySpeedIsBitExact() {
    val input = generateSinePcm(freqHz = 200.0, durationSeconds = 0.5)
    val stretcher = PcmTimeStretcher(sampleRate = sampleRate, initialSpeed = 1.0f)

    val out = stretcher.process(input)
    val flushed = stretcher.flush()

    assertContentEquals(input, out)
    assertEquals(0, flushed.size)
  }

  @Test
  fun stretchesDurationAndPreservesPitchAcrossSpeedRange() {
    val freqHz = 200.0
    val input = generateSinePcm(freqHz = freqHz, durationSeconds = 1.0)
    val speeds = listOf(0.5f, 1.25f, 1.5f, 2.0f)

    for (speed in speeds) {
      val stretcher = PcmTimeStretcher(sampleRate = sampleRate, initialSpeed = speed)
      val out = stretcher.process(input) + stretcher.flush()

      val expectedBytes = (input.size / speed)
      val ratio = out.size.toDouble() / expectedBytes
      assertTrue(
        ratio in 0.85..1.15,
        "Duration ratio out of range for speed=$speed: got $ratio (out=${out.size}, expected~$expectedBytes)",
      )

      val measuredFreq = estimateFreqByZeroCrossings(out)
      assertTrue(
        abs(measuredFreq - freqHz) <= freqHz * 0.10,
        "Pitch drifted for speed=$speed: expected ~${freqHz}Hz, got ${measuredFreq}Hz",
      )
    }
  }

  @Test
  fun handlesLiveMidStreamSpeedChangesAndFlush() {
    val input = generateSinePcm(freqHz = 200.0, durationSeconds = 0.4)
    val stretcher = PcmTimeStretcher(sampleRate = sampleRate, initialSpeed = 1.0f)

    val part1 = stretcher.process(input)
    stretcher.speed = 1.5f
    val part2 = stretcher.process(input)
    stretcher.speed = 0.5f
    val part3 = stretcher.process(input)
    stretcher.speed = 1.0f
    val part4 = stretcher.process(input)
    val tail = stretcher.flush()

    val total = part1.size + part2.size + part3.size + part4.size + tail.size
    assertTrue(total > 0)
    assertEquals(0, total % 2)
  }

  @Test
  fun stretchesLoudNoisySpeechLikeWaveformWithoutOverflowOrPitchDrift() {
    val freqHz = 140.0
    val sampleCount = sampleRate
    var noiseState = 123456789
    val floats =
      FloatArray(sampleCount) { i ->
        noiseState = noiseState * 1103515245 + 12345
        val noise = (((noiseState ushr 16) and 0x7FFF) / 32767.0 - 0.5) * 0.04
        val phase = 2.0 * PI * freqHz * i / sampleRate
        val sample = 0.60 * sin(phase) + 0.15 * sin(2.0 * phase) + 0.06 * sin(3.0 * phase) + noise
        sample.coerceIn(-0.95, 0.95).toFloat()
      }
    val input = floatsToPcm16Le(floats)
    val baseFreq = estimateFreqByZeroCrossings(input)

    for (speed in listOf(0.5f, 1.5f, 2.0f)) {
      val stretcher = PcmTimeStretcher(sampleRate = sampleRate, initialSpeed = speed)
      val out = stretcher.process(input) + stretcher.flush()

      val expectedBytes = input.size / speed
      val ratio = out.size.toDouble() / expectedBytes
      assertTrue(
        ratio in 0.85..1.15,
        "Duration ratio out of range for loud waveform speed=$speed: got $ratio",
      )

      val measuredFreq = estimateFreqByZeroCrossings(out)
      assertTrue(
        abs(measuredFreq - baseFreq) <= baseFreq * 0.15,
        "Pitch drifted for loud waveform speed=$speed: expected ~${baseFreq}Hz, got ${measuredFreq}Hz",
      )
    }
  }
}
