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
package dev.sasikanth.rss.reader.home.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class PostListKeyboardNavigationTest {

  @Test
  fun emptyListReturnsNoPostSelected() {
    assertEquals(NO_POST_SELECTED, resolveNextPostSelection(NO_POST_SELECTED, itemCount = 0, 1))
    assertEquals(NO_POST_SELECTED, resolveNextPostSelection(0, itemCount = 0, -1))
  }

  @Test
  fun movingFromUnselectedSelectsFirstOrLast() {
    assertEquals(0, resolveNextPostSelection(NO_POST_SELECTED, itemCount = 5, delta = 1))
    assertEquals(4, resolveNextPostSelection(NO_POST_SELECTED, itemCount = 5, delta = -1))
  }

  @Test
  fun movingWithinBoundsClampsToEdges() {
    assertEquals(2, resolveNextPostSelection(currentIndex = 1, itemCount = 5, delta = 1))
    assertEquals(0, resolveNextPostSelection(currentIndex = 1, itemCount = 5, delta = -1))
    assertEquals(4, resolveNextPostSelection(currentIndex = 4, itemCount = 5, delta = 1))
    assertEquals(0, resolveNextPostSelection(currentIndex = 0, itemCount = 5, delta = -1))
  }
}
