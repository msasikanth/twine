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

package dev.sasikanth.rss.reader.data.utils

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

class BalancedDayAnchorTest {

  @Test
  fun anchorIsLocalMidnightInThePast() {
    val timeZone = TimeZone.of("Europe/Berlin")
    val now = Instant.parse("2026-12-14T15:30:00Z")

    val anchor = balancedDayAnchor(now = now, timeZone = timeZone)

    assertEquals(Instant.parse("2026-12-13T23:00:00Z") - 1_000_000.days, anchor)
  }

  @Test
  fun postsOnTheSameLocalDayShareADayNumber() {
    val timeZone = TimeZone.of("Europe/Berlin")
    val anchor = balancedDayAnchor(now = Instant.parse("2026-12-14T15:30:00Z"), timeZone = timeZone)
    val dayLength = 1.days.inWholeMilliseconds

    fun dayOf(instant: Instant) =
      (instant.toEpochMilliseconds() - anchor.toEpochMilliseconds()) / dayLength

    val justAfterMidnight = Instant.parse("2026-12-13T23:00:00Z")
    val lateEvening = justAfterMidnight + 23.hours
    val nextDay = justAfterMidnight + 24.hours

    assertEquals(dayOf(justAfterMidnight), dayOf(lateEvening))
    assertEquals(dayOf(justAfterMidnight) + 1, dayOf(nextDay))
  }

  @Test
  fun dayStartIsLocalMidnightOfThatDay() {
    val timeZone = TimeZone.of("Europe/Berlin")
    val anchor = balancedDayAnchor(now = Instant.parse("2026-12-14T15:30:00Z"), timeZone = timeZone)

    val start = balancedDayStart(Instant.parse("2026-12-12T21:15:00Z"), anchor)

    assertEquals(Instant.parse("2026-12-11T23:00:00Z"), start)
  }

  @Test
  fun dayStartHandlesDistantInstants() {
    val anchor =
      balancedDayAnchor(now = Instant.parse("2026-12-14T15:30:00Z"), timeZone = TimeZone.UTC)

    val past = balancedDayStart(Instant.DISTANT_PAST, anchor)
    val future = balancedDayStart(Instant.DISTANT_FUTURE, anchor)

    assertTrue(past < Instant.parse("1900-01-01T00:00:00Z"))
    assertTrue(future > Instant.parse("3000-01-01T00:00:00Z"))
  }

  @Test
  fun anchorIsOlderThanPostsWithoutAUsableDate() {
    assertTrue(balancedDayAnchor() < Instant.parse("0001-01-01T00:00:00Z"))
  }
}
