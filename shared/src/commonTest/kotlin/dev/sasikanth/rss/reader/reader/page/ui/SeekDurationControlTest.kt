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

package dev.sasikanth.rss.reader.reader.page.ui

import dev.sasikanth.rss.reader.data.repository.AudioSeekDuration
import dev.sasikanth.rss.reader.resources.icons.Forward10
import dev.sasikanth.rss.reader.resources.icons.Forward15
import dev.sasikanth.rss.reader.resources.icons.Forward20
import dev.sasikanth.rss.reader.resources.icons.Forward30
import dev.sasikanth.rss.reader.resources.icons.Forward5
import dev.sasikanth.rss.reader.resources.icons.Replay10
import dev.sasikanth.rss.reader.resources.icons.Replay15
import dev.sasikanth.rss.reader.resources.icons.Replay20
import dev.sasikanth.rss.reader.resources.icons.Replay30
import dev.sasikanth.rss.reader.resources.icons.Replay5
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import kotlin.test.Test
import kotlin.test.assertEquals

class SeekDurationControlTest {

  @Test
  fun dragResolvesRelativeStepsAndClampsInLtr() {
    assertEquals(
      AudioSeekDuration.Twenty,
      resolveSeekDurationForDrag(startIndex = 4, deltaX = -44f, stepPx = 44f, isRtl = false),
    )
    assertEquals(
      AudioSeekDuration.Five,
      resolveSeekDurationForDrag(startIndex = 4, deltaX = -400f, stepPx = 44f, isRtl = false),
    )
    assertEquals(
      AudioSeekDuration.Thirty,
      resolveSeekDurationForDrag(startIndex = 0, deltaX = 400f, stepPx = 44f, isRtl = false),
    )
    assertEquals(
      AudioSeekDuration.Fifteen,
      resolveSeekDurationForDrag(startIndex = 2, deltaX = 10f, stepPx = 44f, isRtl = false),
    )
  }

  @Test
  fun dragReversesDirectionInRtl() {
    assertEquals(
      AudioSeekDuration.Twenty,
      resolveSeekDurationForDrag(startIndex = 4, deltaX = 44f, stepPx = 44f, isRtl = true),
    )
    assertEquals(
      AudioSeekDuration.Ten,
      resolveSeekDurationForDrag(startIndex = 0, deltaX = -44f, stepPx = 44f, isRtl = true),
    )
  }

  @Test
  fun trackPositionMapsAcrossAllStopsInLtrAndRtl() {
    assertEquals(
      AudioSeekDuration.Five,
      resolveSeekDurationForTrackPosition(x = 10f, trackWidth = 250f, isRtl = false),
    )
    assertEquals(
      AudioSeekDuration.Fifteen,
      resolveSeekDurationForTrackPosition(x = 125f, trackWidth = 250f, isRtl = false),
    )
    assertEquals(
      AudioSeekDuration.Thirty,
      resolveSeekDurationForTrackPosition(x = 245f, trackWidth = 250f, isRtl = false),
    )
    assertEquals(
      AudioSeekDuration.Thirty,
      resolveSeekDurationForTrackPosition(x = 10f, trackWidth = 250f, isRtl = true),
    )
    assertEquals(
      AudioSeekDuration.Five,
      resolveSeekDurationForTrackPosition(x = 245f, trackWidth = 250f, isRtl = true),
    )
  }

  @Test
  fun iconMappingCoversEveryDurationAndDirection() {
    assertEquals(TwineIcons.Replay5, AudioSeekDuration.Five.iconFor(SeekDirection.Backward))
    assertEquals(TwineIcons.Replay10, AudioSeekDuration.Ten.iconFor(SeekDirection.Backward))
    assertEquals(TwineIcons.Replay15, AudioSeekDuration.Fifteen.iconFor(SeekDirection.Backward))
    assertEquals(TwineIcons.Replay20, AudioSeekDuration.Twenty.iconFor(SeekDirection.Backward))
    assertEquals(TwineIcons.Replay30, AudioSeekDuration.Thirty.iconFor(SeekDirection.Backward))

    assertEquals(TwineIcons.Forward5, AudioSeekDuration.Five.iconFor(SeekDirection.Forward))
    assertEquals(TwineIcons.Forward10, AudioSeekDuration.Ten.iconFor(SeekDirection.Forward))
    assertEquals(TwineIcons.Forward15, AudioSeekDuration.Fifteen.iconFor(SeekDirection.Forward))
    assertEquals(TwineIcons.Forward20, AudioSeekDuration.Twenty.iconFor(SeekDirection.Forward))
    assertEquals(TwineIcons.Forward30, AudioSeekDuration.Thirty.iconFor(SeekDirection.Forward))
  }

  @Test
  fun playbackSpeedCyclesThroughAllFiveStops() {
    assertEquals(1.0f, nextPlaybackSpeed(0.5f))
    assertEquals(1.25f, nextPlaybackSpeed(1.0f))
    assertEquals(1.5f, nextPlaybackSpeed(1.25f))
    assertEquals(2.0f, nextPlaybackSpeed(1.5f))
    assertEquals(0.5f, nextPlaybackSpeed(2.0f))
    assertEquals(1.0f, nextPlaybackSpeed(0.75f))
  }
}
