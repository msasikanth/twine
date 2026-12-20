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

package dev.sasikanth.rss.reader.reader.ui

import dev.sasikanth.rss.reader.resources.icons.Platform
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReaderPagerScrollTest {

  @Test
  fun disablesUserHorizontalScrollOnDesktop() {
    assertFalse(isReaderPagerUserScrollEnabled(Platform.Desktop))
  }

  @Test
  fun enablesUserHorizontalScrollOnMobilePlatforms() {
    assertTrue(isReaderPagerUserScrollEnabled(Platform.Android))
    assertTrue(isReaderPagerUserScrollEnabled(Platform.Apple))
  }
}
