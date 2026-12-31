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

import kotlin.test.Test
import kotlin.test.assertEquals

class TtsRuntimeTuningTest {

  @Test
  fun resolveOptimalTtsThreadCountMatchesPerformanceCoresOnBigLittleSocs() {
    val dimensity6080Freqs =
      listOf(
        2_000_000L,
        2_000_000L,
        2_000_000L,
        2_000_000L,
        2_000_000L,
        2_000_000L,
        2_400_000L,
        2_400_000L,
      )
    assertEquals(
      2,
      resolveOptimalTtsThreadCount(
        availableProcessors = 8,
        coreMaxFrequenciesKHz = dimensity6080Freqs,
      ),
    )

    val helioG99Freqs =
      listOf(
        2_000_000L,
        2_000_000L,
        2_000_000L,
        2_000_000L,
        2_000_000L,
        2_000_000L,
        2_200_000L,
        2_200_000L,
      )
    assertEquals(
      2,
      resolveOptimalTtsThreadCount(availableProcessors = 8, coreMaxFrequenciesKHz = helioG99Freqs),
    )

    val flagshipFreqs =
      listOf(
        2_000_000L,
        2_000_000L,
        2_000_000L,
        2_800_000L,
        2_800_000L,
        2_800_000L,
        2_800_000L,
        3_200_000L,
      )
    assertEquals(
      4,
      resolveOptimalTtsThreadCount(availableProcessors = 8, coreMaxFrequenciesKHz = flagshipFreqs),
    )

    val onePrimeThreeLittle = listOf(1_500_000L, 1_500_000L, 1_500_000L, 2_000_000L)
    assertEquals(
      2,
      resolveOptimalTtsThreadCount(
        availableProcessors = 4,
        coreMaxFrequenciesKHz = onePrimeThreeLittle,
      ),
    )
  }

  @Test
  fun resolveOptimalTtsThreadCountUsesCapacityFallbackAndProcessorFallback() {
    val equalFreqs = List(8) { 2_000_000L }
    val capacities = listOf(400, 400, 400, 400, 400, 400, 1024, 1024)
    assertEquals(
      2,
      resolveOptimalTtsThreadCount(
        availableProcessors = 8,
        coreMaxFrequenciesKHz = equalFreqs,
        coreCapacities = capacities,
      ),
    )

    assertEquals(
      4,
      resolveOptimalTtsThreadCount(
        availableProcessors = 8,
        coreMaxFrequenciesKHz = emptyList(),
        coreCapacities = emptyList(),
      ),
    )

    assertEquals(
      2,
      resolveOptimalTtsThreadCount(
        availableProcessors = 1,
        coreMaxFrequenciesKHz = emptyList(),
        coreCapacities = emptyList(),
      ),
    )
  }

  @Test
  fun adaptiveStepControllerStepsDownOnSlowSynthesisAndRecoversWhenFast() {
    val controller = AdaptiveTtsStepController()
    assertEquals(ArticleTtsModelSpec.DEFAULT_NUM_STEPS, controller.currentNumSteps())

    controller.recordSynthesis(synthElapsedMs = 800L, audioDurationMs = 500L)
    assertEquals(ArticleTtsModelSpec.DEFAULT_NUM_STEPS, controller.currentNumSteps())

    controller.recordSynthesis(synthElapsedMs = 600L, audioDurationMs = 4_000L)
    assertEquals(ArticleTtsModelSpec.DEFAULT_NUM_STEPS, controller.currentNumSteps())

    controller.recordSynthesis(synthElapsedMs = 3_600L, audioDurationMs = 4_000L)
    assertEquals(5, controller.currentNumSteps())

    controller.recordSynthesis(synthElapsedMs = 3_200L, audioDurationMs = 4_000L)
    assertEquals(4, controller.currentNumSteps())

    controller.recordSynthesis(synthElapsedMs = 4_000L, audioDurationMs = 4_000L)
    assertEquals(4, controller.currentNumSteps())

    controller.recordSynthesis(synthElapsedMs = 1_000L, audioDurationMs = 4_000L)
    controller.recordSynthesis(synthElapsedMs = 1_000L, audioDurationMs = 4_000L)
    assertEquals(4, controller.currentNumSteps())

    controller.recordSynthesis(synthElapsedMs = 2_000L, audioDurationMs = 4_000L)
    controller.recordSynthesis(synthElapsedMs = 1_000L, audioDurationMs = 4_000L)
    controller.recordSynthesis(synthElapsedMs = 1_000L, audioDurationMs = 4_000L)
    assertEquals(4, controller.currentNumSteps())

    controller.recordSynthesis(synthElapsedMs = 1_000L, audioDurationMs = 4_000L)
    assertEquals(5, controller.currentNumSteps())

    repeat(3) { controller.recordSynthesis(synthElapsedMs = 800L, audioDurationMs = 4_000L) }
    assertEquals(ArticleTtsModelSpec.DEFAULT_NUM_STEPS, controller.currentNumSteps())
  }

  @Test
  fun selectNextSynthesisSegmentHonorsLookaheadWindowAndByteBudget() {
    val cache = mutableMapOf<Int, Int>()
    assertEquals(
      0,
      selectNextSynthesisSegment(
        startIndex = 0,
        lastSegmentIndex = 10,
        lookaheadSegments = 8,
        maxCachedBytes = 100_000L,
        cachedSegmentByteSize = cache::get,
      ),
    )

    cache[0] = 80_000
    assertEquals(
      1,
      selectNextSynthesisSegment(
        startIndex = 0,
        lastSegmentIndex = 10,
        lookaheadSegments = 8,
        maxCachedBytes = 50_000L,
        cachedSegmentByteSize = cache::get,
      ),
    )

    cache[1] = 80_000
    assertEquals(
      -1,
      selectNextSynthesisSegment(
        startIndex = 0,
        lastSegmentIndex = 10,
        lookaheadSegments = 8,
        maxCachedBytes = 100_000L,
        cachedSegmentByteSize = cache::get,
      ),
    )

    assertEquals(
      2,
      selectNextSynthesisSegment(
        startIndex = 0,
        lastSegmentIndex = 10,
        lookaheadSegments = 8,
        maxCachedBytes = 200_000L,
        cachedSegmentByteSize = cache::get,
      ),
    )
  }

  @Test
  fun unplayedFramesAndDrainBudgetClampSafely() {
    assertEquals(
      0L,
      unplayedAudioFrames(
        trackWrittenFrames = 0L,
        playbackHeadFrames = 0L,
        trackBufferFrames = 9_600L,
      ),
    )
    assertEquals(
      4_800L,
      unplayedAudioFrames(
        trackWrittenFrames = 14_800L,
        playbackHeadFrames = 10_000L,
        trackBufferFrames = 9_600L,
      ),
    )
    assertEquals(
      9_600L,
      unplayedAudioFrames(
        trackWrittenFrames = 50_000L,
        playbackHeadFrames = 10_000L,
        trackBufferFrames = 9_600L,
      ),
    )
    assertEquals(
      0L,
      unplayedAudioFrames(
        trackWrittenFrames = 10_000L,
        playbackHeadFrames = 12_000L,
        trackBufferFrames = 9_600L,
      ),
    )

    assertEquals(
      400L,
      computeDrainBudgetMs(
        unplayedFrames = 9_600L,
        sampleRate = 24_000,
        playbackSpeed = 1.0f,
        maxWaitMs = 1_000L,
      ),
    )
    assertEquals(
      200L,
      computeDrainBudgetMs(
        unplayedFrames = 9_600L,
        sampleRate = 24_000,
        playbackSpeed = 2.0f,
        maxWaitMs = 1_000L,
      ),
    )
    assertEquals(
      500L,
      computeDrainBudgetMs(
        unplayedFrames = 48_000L,
        sampleRate = 24_000,
        playbackSpeed = 1.0f,
        maxWaitMs = 500L,
      ),
    )
  }
}
