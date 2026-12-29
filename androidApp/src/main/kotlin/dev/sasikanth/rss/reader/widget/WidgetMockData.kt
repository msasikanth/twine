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

package dev.sasikanth.rss.reader.widget

import dev.sasikanth.rss.reader.core.model.local.WidgetPost
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

object WidgetMockData {

  const val MOCK_COVER_IMAGE_KEY = "mock://cover"

  fun posts(now: Instant = Clock.System.now()): ImmutableList<WidgetPost> =
    persistentListOf(
      WidgetPost(
        id = "mock-1",
        title = "Phones are going to get weird next week",
        description = "Expect rotating camera rings, robot arms, and magnetic modules at MWC 2026.",
        image = MOCK_COVER_IMAGE_KEY,
        postedOn = now - 15.minutes,
        feedName = "The Verge",
        feedIcon = null,
        readingTimeEstimate = 2,
      ),
      WidgetPost(
        id = "mock-2",
        title = "Android 16: Everything we know so far",
        description =
          "From improved multitasking to new privacy features, here is what to expect next.",
        image = MOCK_COVER_IMAGE_KEY,
        postedOn = now - 1.hours,
        feedName = "Android Police",
        feedIcon = null,
        readingTimeEstimate = 5,
      ),
      WidgetPost(
        id = "mock-3",
        title = "The future of Kotlin Multiplatform",
        description = "Kotlin Multiplatform is evolving rapidly. Let's look at the latest updates.",
        image = MOCK_COVER_IMAGE_KEY,
        postedOn = now - 3.hours,
        feedName = "JetBrains Blog",
        feedIcon = null,
        readingTimeEstimate = 8,
      ),
      WidgetPost(
        id = "mock-4",
        title = "Designing calm reading interfaces",
        description =
          "A closer look at typography, whitespace, and subtle motion for long-form reading.",
        image = MOCK_COVER_IMAGE_KEY,
        postedOn = now - 6.hours,
        feedName = "Twine Blog",
        feedIcon = null,
        readingTimeEstimate = 4,
      ),
    )
}
