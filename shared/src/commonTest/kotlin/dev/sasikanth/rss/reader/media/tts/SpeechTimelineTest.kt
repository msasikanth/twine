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
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SpeechTimelineTest {

  @Test
  fun floatsToPcm16LeClampsAndEncodesLittleEndian() {
    val pcm = floatsToPcm16Le(floatArrayOf(0f, 1.5f, -1.5f))
    val expected = byteArrayOf(0x00, 0x00, 0xFF.toByte(), 0x7F, 0x01, 0x80.toByte())
    assertContentEquals(expected, pcm)
  }

  @Test
  fun estimateSpeechDurationRespectsMinimumAndSpeed() {
    val short = SpeechTimeline.estimateSpeechDurationMs("Hi", speed = 2.0f)
    assertEquals(800L, short)

    val normal = SpeechTimeline.estimateSpeechDurationMs("a".repeat(130), speed = 1.0f)
    val fast = SpeechTimeline.estimateSpeechDurationMs("a".repeat(130), speed = 2.0f)
    assertEquals(10_000L, normal)
    assertEquals(5_000L, fast)
    assertTrue(fast < normal)
  }

  @Test
  fun pcm16MonoDurationMsComputesExpectedLength() {
    assertEquals(0L, SpeechTimeline.pcm16MonoDurationMs(0, 24000))
    assertEquals(0L, SpeechTimeline.pcm16MonoDurationMs(48000, 0))
    assertEquals(1_000L, SpeechTimeline.pcm16MonoDurationMs(48000, 24000))
  }

  @Test
  fun detectActiveSpeechWindowTrimsLeadingAndTrailingSilence() {
    val sampleRate = 1_000
    val samples = FloatArray(500) // 500ms total
    for (i in 100 until 350) {
      samples[i] = if (i % 2 == 0) 0.5f else -0.5f
    }
    val pcm = floatsToPcm16Le(samples)

    val window = SpeechTimeline.detectActiveSpeechWindow(pcm, sampleRate)
    assertEquals(100L, window.startMs)
    assertEquals(350L, window.endMs)
    assertEquals(500L, window.totalDurationMs)
  }

  @Test
  fun detectActiveSpeechWindowFallsBackForSilentOrEmptyPcm() {
    val empty = SpeechTimeline.detectActiveSpeechWindow(ByteArray(0), 24000)
    assertEquals(SpeechActiveWindowMs(0L, 0L, 0L), empty)

    val silent = floatsToPcm16Le(FloatArray(200) { 0f })
    val silentWindow = SpeechTimeline.detectActiveSpeechWindow(silent, 1_000)
    assertEquals(SpeechActiveWindowMs(0L, 200L, 200L), silentWindow)
  }
}
