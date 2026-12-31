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

import kotlin.concurrent.Volatile

private const val MIN_TTS_THREADS = 2
private const val MAX_TTS_THREADS = 4
private const val HETEROGENEOUS_RATIO_PERCENT = 105L

fun resolveOptimalTtsThreadCount(
  availableProcessors: Int,
  coreMaxFrequenciesKHz: List<Long>,
  coreCapacities: List<Int> = emptyList(),
): Int {
  val validFrequencies = coreMaxFrequenciesKHz.filter { it > 0L }
  if (validFrequencies.size >= 2) {
    val maxFreq = validFrequencies.max()
    val minFreq = validFrequencies.min()
    if (maxFreq * 100L > minFreq * HETEROGENEOUS_RATIO_PERCENT) {
      val performanceCores = validFrequencies.count { it > minFreq }
      return performanceCores.coerceIn(MIN_TTS_THREADS, MAX_TTS_THREADS)
    }
  }

  val validCapacities = coreCapacities.filter { it > 0 }
  if (validCapacities.size >= 2) {
    val maxCapacity = validCapacities.max().toLong()
    val minCapacity = validCapacities.min().toLong()
    if (maxCapacity * 100L > minCapacity * HETEROGENEOUS_RATIO_PERCENT) {
      val performanceCores = validCapacities.count { it.toLong() > minCapacity }
      return performanceCores.coerceIn(MIN_TTS_THREADS, MAX_TTS_THREADS)
    }
  }

  return availableProcessors.coerceIn(MIN_TTS_THREADS, MAX_TTS_THREADS)
}

class AdaptiveTtsStepController(
  private val stepLevels: IntArray = DEFAULT_STEP_LEVELS,
  private val slowRtfThreshold: Double = DEFAULT_SLOW_RTF_THRESHOLD,
  private val fastRtfThreshold: Double = DEFAULT_FAST_RTF_THRESHOLD,
  private val minObservationAudioMs: Long = DEFAULT_MIN_OBSERVATION_AUDIO_MS,
  private val fastStreakToStepUp: Int = DEFAULT_FAST_STREAK_TO_STEP_UP,
) {
  init {
    require(stepLevels.isNotEmpty())
  }

  @Volatile private var levelIndex: Int = 0
  private var fastStreak: Int = 0

  fun currentNumSteps(): Int = stepLevels[levelIndex]

  fun recordSynthesis(synthElapsedMs: Long, audioDurationMs: Long) {
    if (audioDurationMs < minObservationAudioMs || synthElapsedMs <= 0L) return

    val rtf = synthElapsedMs.toDouble() / audioDurationMs.toDouble()
    when {
      rtf >= slowRtfThreshold -> {
        fastStreak = 0
        if (levelIndex < stepLevels.lastIndex) {
          levelIndex++
        }
      }
      rtf <= fastRtfThreshold -> {
        fastStreak++
        if (fastStreak >= fastStreakToStepUp && levelIndex > 0) {
          levelIndex--
          fastStreak = 0
        }
      }
      else -> {
        fastStreak = 0
      }
    }
  }

  companion object {
    val DEFAULT_STEP_LEVELS = intArrayOf(ArticleTtsModelSpec.DEFAULT_NUM_STEPS, 5, 4)
    const val DEFAULT_SLOW_RTF_THRESHOLD = 0.70
    const val DEFAULT_FAST_RTF_THRESHOLD = 0.35
    const val DEFAULT_MIN_OBSERVATION_AUDIO_MS = 1_000L
    const val DEFAULT_FAST_STREAK_TO_STEP_UP = 3
  }
}

internal fun selectNextSynthesisSegment(
  startIndex: Int,
  lastSegmentIndex: Int,
  lookaheadSegments: Int,
  maxCachedBytes: Long,
  cachedSegmentByteSize: (Int) -> Int?,
): Int {
  if (lastSegmentIndex < 0 || startIndex > lastSegmentIndex) return -1

  val clampedStart = startIndex.coerceIn(0, lastSegmentIndex)
  val endIndex = (clampedStart + lookaheadSegments).coerceAtMost(lastSegmentIndex)
  var cachedBytes = 0L

  for (i in clampedStart..endIndex) {
    val size = cachedSegmentByteSize(i)
    if (size == null) {
      return if (i <= clampedStart + 1 || cachedBytes < maxCachedBytes) i else -1
    }
    cachedBytes += size.coerceAtLeast(0).toLong()
  }

  return -1
}

internal fun unplayedAudioFrames(
  trackWrittenFrames: Long,
  playbackHeadFrames: Long,
  trackBufferFrames: Long,
): Long {
  if (trackWrittenFrames <= 0L || trackBufferFrames <= 0L) return 0L
  if (playbackHeadFrames !in 0L..trackWrittenFrames) return 0L
  return (trackWrittenFrames - playbackHeadFrames).coerceIn(0L, trackBufferFrames)
}

internal fun computeDrainBudgetMs(
  unplayedFrames: Long,
  sampleRate: Int,
  playbackSpeed: Float,
  maxWaitMs: Long,
): Long {
  if (unplayedFrames <= 0L || sampleRate <= 0 || maxWaitMs <= 0L) return 0L
  val safeSpeed =
    playbackSpeed.coerceIn(
      ArticleTtsModelSpec.MIN_SPEECH_SPEED,
      ArticleTtsModelSpec.MAX_SPEECH_SPEED,
    )
  val expectedMs = ((unplayedFrames * 1000.0) / sampleRate / safeSpeed).toLong()
  return expectedMs.coerceIn(0L, maxWaitMs)
}
