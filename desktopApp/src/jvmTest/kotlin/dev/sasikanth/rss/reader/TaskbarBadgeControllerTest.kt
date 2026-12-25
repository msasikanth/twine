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

package dev.sasikanth.rss.reader

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TaskbarBadgeControllerTest {

  @Test
  fun formatTaskbarBadgeLabelHandlesZeroDisabledAndOverflow() {
    assertNull(formatTaskbarBadgeLabel(unreadCount = 0L, enabled = true))
    assertNull(formatTaskbarBadgeLabel(unreadCount = -5L, enabled = true))
    assertNull(formatTaskbarBadgeLabel(unreadCount = 42L, enabled = false))
    assertEquals("1", formatTaskbarBadgeLabel(unreadCount = 1L, enabled = true))
    assertEquals("42", formatTaskbarBadgeLabel(unreadCount = 42L, enabled = true))
    assertEquals("999", formatTaskbarBadgeLabel(unreadCount = 999L, enabled = true))
    assertEquals("999+", formatTaskbarBadgeLabel(unreadCount = 1_000L, enabled = true))
    assertEquals("999+", formatTaskbarBadgeLabel(unreadCount = 5_432L, enabled = true))
  }

  @Test
  fun formatNumericBadgeLabelCapsAt999() {
    assertNull(formatNumericBadgeLabel(unreadCount = 0L, enabled = true))
    assertNull(formatNumericBadgeLabel(unreadCount = 10L, enabled = false))
    assertEquals("1", formatNumericBadgeLabel(unreadCount = 1L, enabled = true))
    assertEquals("42", formatNumericBadgeLabel(unreadCount = 42L, enabled = true))
    assertEquals("999", formatNumericBadgeLabel(unreadCount = 999L, enabled = true))
    assertEquals("999", formatNumericBadgeLabel(unreadCount = 1_500L, enabled = true))
  }

  @Test
  fun renderWindowsBadgeImageProducesNonEmpty24x24Badge() {
    listOf(1L, 42L, 120L).forEach { count ->
      val image = renderWindowsBadgeImage(count)
      assertEquals(24, image.width)
      assertEquals(24, image.height)
      val centerAlpha = (image.getRGB(12, 12) ushr 24) and 0xFF
      assertTrue(centerAlpha > 0)
    }
  }
}
