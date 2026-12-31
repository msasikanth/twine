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

import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime

/**
 * Reference point for the local days used by the balanced sort order. It is today's local midnight
 * moved far into the past by whole days, so the queries can derive a post's day with integer math
 * (instead of a per-row timezone conversion) and day boundaries line up with local midnight. It has
 * to be older than any post, because SQLite rounds negative divisions towards zero.
 */
fun balancedDayAnchor(
  now: Instant = Clock.System.now(),
  timeZone: TimeZone = TimeZone.currentSystemDefault(),
): Instant {
  val todayStart = now.toLocalDateTime(timeZone).date.atStartOfDayIn(timeZone)
  return todayStart - 1_000_000.days
}

/** Start of the balanced day that [instant] falls in. */
fun balancedDayStart(instant: Instant, dayAnchor: Instant): Instant {
  val anchor = dayAnchor.toEpochMilliseconds()
  val millis =
    instant.toEpochMilliseconds().coerceIn(anchor - MAX_SPAN_MILLIS, anchor + MAX_SPAN_MILLIS)
  return Instant.fromEpochMilliseconds(anchor + (millis - anchor).floorDiv(DAY_MILLIS) * DAY_MILLIS)
}

private const val DAY_MILLIS = 86_400_000L
private const val MAX_SPAN_MILLIS = 10_000_000L * DAY_MILLIS
