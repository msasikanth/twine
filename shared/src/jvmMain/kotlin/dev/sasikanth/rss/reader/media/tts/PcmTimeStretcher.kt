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

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-Kotlin mono 16-bit signed little-endian PCM pitch-preserving time-stretcher modeled on
 * Sonic's WSOLA algorithm (Bill Cox, Apache 2.0).
 */
internal class PcmTimeStretcher(val sampleRate: Int, initialSpeed: Float = 1.0f) {

  private val minPeriod: Int = (sampleRate / MAX_PITCH_HZ).coerceAtLeast(1)
  private val maxPeriod: Int = (sampleRate / MIN_PITCH_HZ).coerceAtLeast(minPeriod + 1)
  private val maxRequired: Int = 2 * maxPeriod
  private val downSampleBuffer = ShortArray(maxRequired)

  private var inputBuffer = ShortArray(maxRequired * 2)
  private var numInputSamples = 0
  private var remainingInputToCopy = 0

  private var outputBuffer = ShortArray(maxRequired * 2)
  private var numOutputSamples = 0

  private var prevPeriod = 0
  private var prevMinDiff = 0
  private var minDiff = 0
  private var maxDiff = 0

  @Volatile
  var speed: Float = clampSpeed(initialSpeed)
    set(value) {
      field = clampSpeed(value)
    }

  fun process(
    inputPcm16Le: ByteArray,
    offset: Int = 0,
    length: Int = inputPcm16Le.size - offset,
  ): ByteArray {
    val evenLength = length and 1.inv()
    if (evenLength <= 0) return ByteArray(0)

    val currentSpeed = speed
    if (
      abs(currentSpeed - 1.0f) < PASSTHROUGH_EPSILON &&
        numInputSamples == 0 &&
        remainingInputToCopy == 0 &&
        numOutputSamples == 0
    ) {
      return inputPcm16Le.copyOfRange(offset, offset + evenLength)
    }

    val sampleCount = evenLength / 2
    ensureInputCapacity(numInputSamples + sampleCount)
    var byteIdx = offset
    for (i in 0 until sampleCount) {
      val lo = inputPcm16Le[byteIdx].toInt() and 0xFF
      val hi = inputPcm16Le[byteIdx + 1].toInt()
      inputBuffer[numInputSamples + i] = ((hi shl 8) or lo).toShort()
      byteIdx += 2
    }
    numInputSamples += sampleCount

    processStreamInput(currentSpeed)
    return drainOutputBytes()
  }

  fun flush(): ByteArray {
    if (numInputSamples == 0 && remainingInputToCopy == 0 && numOutputSamples == 0) {
      return ByteArray(0)
    }

    val currentSpeed = speed
    val remainingSamples = numInputSamples
    val expectedOutputSamples =
      numOutputSamples + ((remainingSamples / currentSpeed + remainingInputToCopy).roundToInt())

    // Pad with silence so the final pitch period can complete cleanly.
    val padSamples = 2 * maxRequired
    ensureInputCapacity(numInputSamples + padSamples)
    inputBuffer.fill(0, numInputSamples, numInputSamples + padSamples)
    numInputSamples += padSamples

    processStreamInput(currentSpeed)

    if (numOutputSamples > expectedOutputSamples) {
      numOutputSamples = expectedOutputSamples.coerceAtLeast(0)
    }
    numInputSamples = 0
    remainingInputToCopy = 0
    return drainOutputBytes()
  }

  fun reset() {
    numInputSamples = 0
    remainingInputToCopy = 0
    numOutputSamples = 0
    prevPeriod = 0
    prevMinDiff = 0
    minDiff = 0
    maxDiff = 0
  }

  private fun processStreamInput(currentSpeed: Float) {
    if (abs(currentSpeed - 1.0f) < PASSTHROUGH_EPSILON) {
      copyToOutput(inputBuffer, 0, numInputSamples)
      numInputSamples = 0
      remainingInputToCopy = 0
      return
    }

    if (numInputSamples < maxRequired) return

    var position = 0
    do {
      if (remainingInputToCopy > 0) {
        position += copyInputToOutput(position)
      } else {
        val period = findPitchPeriod(position)
        position +=
          if (currentSpeed > 1.0f) {
            skipPitchPeriod(position, currentSpeed, period)
          } else {
            insertPitchPeriod(position, currentSpeed, period)
          }
      }
    } while (position + maxRequired <= numInputSamples)

    removeProcessedInputSamples(position)
  }

  private fun skipPitchPeriod(position: Int, currentSpeed: Float, period: Int): Int {
    val newSamples: Int
    if (currentSpeed >= 2.0f) {
      newSamples = (period / (currentSpeed - 1.0f)).roundToInt().coerceAtLeast(1)
    } else {
      newSamples = period
      remainingInputToCopy = (period * (2.0f - currentSpeed) / (currentSpeed - 1.0f)).roundToInt()
    }
    ensureOutputCapacity(numOutputSamples + newSamples)
    overlapAdd(
      numSamples = newSamples,
      outOffset = numOutputSamples,
      rampDownOffset = position,
      rampUpOffset = position + period,
    )
    numOutputSamples += newSamples
    return period + newSamples
  }

  private fun insertPitchPeriod(position: Int, currentSpeed: Float, period: Int): Int {
    val newSamples: Int
    if (currentSpeed < 0.5f) {
      newSamples = (period * currentSpeed / (1.0f - currentSpeed)).roundToInt().coerceAtLeast(1)
    } else {
      newSamples = period
      remainingInputToCopy =
        (period * (2.0f * currentSpeed - 1.0f) / (1.0f - currentSpeed)).roundToInt()
    }
    ensureOutputCapacity(numOutputSamples + period + newSamples)
    inputBuffer.copyInto(
      destination = outputBuffer,
      destinationOffset = numOutputSamples,
      startIndex = position,
      endIndex = position + period,
    )
    overlapAdd(
      numSamples = newSamples,
      outOffset = numOutputSamples + period,
      rampDownOffset = position + period,
      rampUpOffset = position,
    )
    numOutputSamples += period + newSamples
    return newSamples
  }

  private fun findPitchPeriod(position: Int): Int {
    val skip = if (sampleRate > AMDF_FREQ_THRESHOLD) sampleRate / AMDF_FREQ_THRESHOLD else 1
    val period: Int
    if (skip == 1) {
      period = findPitchPeriodInRange(inputBuffer, position, minPeriod, maxPeriod)
    } else {
      downSampleInput(position, skip)
      val dsMinPeriod = (minPeriod / skip).coerceAtLeast(1)
      val dsMaxPeriod = (maxPeriod / skip).coerceAtLeast(dsMinPeriod)
      var coarsePeriod = findPitchPeriodInRange(downSampleBuffer, 0, dsMinPeriod, dsMaxPeriod)
      coarsePeriod *= skip
      var searchMin = coarsePeriod - skip * 4
      var searchMax = coarsePeriod + skip * 4
      if (searchMin < minPeriod) searchMin = minPeriod
      if (searchMax > maxPeriod) searchMax = maxPeriod
      period = findPitchPeriodInRange(inputBuffer, position, searchMin, searchMax)
    }

    val retPeriod =
      if (previousPeriodBetter(minDiff, maxDiff)) {
        prevPeriod
      } else {
        period
      }
    prevMinDiff = minDiff
    prevPeriod = period
    return retPeriod
  }

  private fun downSampleInput(position: Int, skip: Int) {
    val numSamples = maxRequired / skip
    for (i in 0 until numSamples) {
      var value = 0
      val base = position + i * skip
      for (j in 0 until skip) {
        value += inputBuffer[base + j].toInt()
      }
      downSampleBuffer[i] = (value / skip).toShort()
    }
  }

  private fun findPitchPeriodInRange(samples: ShortArray, offset: Int, minP: Int, maxP: Int): Int {
    var bestPeriod = 0
    var worstPeriod = 255
    var minD = 1L
    var maxD = 0L

    for (period in minP..maxP) {
      var diff = 0L
      for (i in 0 until period) {
        val sVal = samples[offset + i].toInt()
        val pVal = samples[offset + period + i].toInt()
        diff += abs(sVal - pVal)
      }
      if (diff * bestPeriod < minD * period) {
        minD = diff
        bestPeriod = period
      }
      if (diff * worstPeriod > maxD * period) {
        maxD = diff
        worstPeriod = period
      }
    }

    val safeBest = bestPeriod.coerceAtLeast(minP)
    minDiff = (minD / safeBest).toInt()
    maxDiff = (maxD / worstPeriod.coerceAtLeast(1)).toInt()
    return safeBest
  }

  private fun previousPeriodBetter(currentMinDiff: Int, currentMaxDiff: Int): Boolean {
    if (currentMinDiff == 0 || prevPeriod == 0) return false
    if (currentMaxDiff > currentMinDiff * 3) return false
    if (currentMinDiff * 2 <= prevMinDiff * 3) return false
    return true
  }

  private fun overlapAdd(numSamples: Int, outOffset: Int, rampDownOffset: Int, rampUpOffset: Int) {
    for (t in 0 until numSamples) {
      val downSample = inputBuffer[rampDownOffset + t].toInt()
      val upSample = inputBuffer[rampUpOffset + t].toInt()
      val blended = (downSample * (numSamples - t) + upSample * t) / numSamples
      outputBuffer[outOffset + t] =
        blended.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
    }
  }

  private fun copyInputToOutput(position: Int): Int {
    val count = min(maxRequired, remainingInputToCopy)
    copyToOutput(inputBuffer, position, count)
    remainingInputToCopy -= count
    return count
  }

  private fun copyToOutput(src: ShortArray, srcOffset: Int, count: Int) {
    if (count <= 0) return
    ensureOutputCapacity(numOutputSamples + count)
    src.copyInto(
      destination = outputBuffer,
      destinationOffset = numOutputSamples,
      startIndex = srcOffset,
      endIndex = srcOffset + count,
    )
    numOutputSamples += count
  }

  private fun removeProcessedInputSamples(position: Int) {
    val remaining = numInputSamples - position
    if (remaining > 0) {
      inputBuffer.copyInto(
        inputBuffer,
        destinationOffset = 0,
        startIndex = position,
        endIndex = numInputSamples,
      )
    }
    numInputSamples = max(0, remaining)
  }

  private fun drainOutputBytes(): ByteArray {
    if (numOutputSamples <= 0) return ByteArray(0)
    val bytes = ByteArray(numOutputSamples * 2)
    var byteIdx = 0
    for (i in 0 until numOutputSamples) {
      val sample = outputBuffer[i].toInt()
      bytes[byteIdx++] = (sample and 0xFF).toByte()
      bytes[byteIdx++] = ((sample ushr 8) and 0xFF).toByte()
    }
    numOutputSamples = 0
    return bytes
  }

  private fun ensureInputCapacity(needed: Int) {
    if (needed <= inputBuffer.size) return
    val newSize = max(needed, inputBuffer.size * 2)
    inputBuffer = inputBuffer.copyOf(newSize)
  }

  private fun ensureOutputCapacity(needed: Int) {
    if (needed <= outputBuffer.size) return
    val newSize = max(needed, outputBuffer.size * 2)
    outputBuffer = outputBuffer.copyOf(newSize)
  }

  private fun clampSpeed(value: Float): Float =
    value.coerceIn(ArticleTtsModelSpec.MIN_SPEECH_SPEED, ArticleTtsModelSpec.MAX_SPEECH_SPEED)

  private companion object {
    const val MIN_PITCH_HZ = 65
    const val MAX_PITCH_HZ = 400
    const val AMDF_FREQ_THRESHOLD = 4000
    const val PASSTHROUGH_EPSILON = 0.001f
  }
}
