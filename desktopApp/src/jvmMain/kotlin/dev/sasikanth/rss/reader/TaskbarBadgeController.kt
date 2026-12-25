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

import java.awt.Color
import java.awt.Font
import java.awt.GraphicsEnvironment
import java.awt.RenderingHints
import java.awt.Taskbar
import java.awt.Window
import java.awt.image.BufferedImage

internal fun formatTaskbarBadgeLabel(unreadCount: Long, enabled: Boolean): String? {
  if (!enabled || unreadCount <= 0L) return null
  return if (unreadCount > 999L) "999+" else unreadCount.toString()
}

internal fun formatNumericBadgeLabel(unreadCount: Long, enabled: Boolean): String? {
  if (!enabled || unreadCount <= 0L) return null
  return unreadCount.coerceAtMost(999L).toString()
}

internal fun renderWindowsBadgeImage(unreadCount: Long): BufferedImage {
  val size = 24
  val image = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
  val graphics = image.createGraphics()
  try {
    graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    graphics.setRenderingHint(
      RenderingHints.KEY_TEXT_ANTIALIASING,
      RenderingHints.VALUE_TEXT_ANTIALIAS_ON,
    )

    val label = if (unreadCount > 99L) "99+" else unreadCount.coerceAtLeast(1L).toString()
    graphics.color = Color(0xD3, 0x2F, 0x2F)
    graphics.fillOval(0, 0, size, size)

    graphics.color = Color.WHITE
    val fontSize = if (label.length >= 3) 9 else if (label.length == 2) 11 else 13
    graphics.font = Font(Font.SANS_SERIF, Font.BOLD, fontSize)
    val metrics = graphics.fontMetrics
    val x = (size - metrics.stringWidth(label)) / 2
    val y = (size - metrics.height) / 2 + metrics.ascent
    graphics.drawString(label, x, y)
  } finally {
    graphics.dispose()
  }
  return image
}

internal object TaskbarBadgeController {

  fun update(window: Window?, unreadCount: Long, enabled: Boolean) {
    if (GraphicsEnvironment.isHeadless() || !Taskbar.isTaskbarSupported()) return

    runCatching {
      val taskbar = Taskbar.getTaskbar()
      when {
        taskbar.isSupported(Taskbar.Feature.ICON_BADGE_TEXT) -> {
          taskbar.setIconBadge(formatTaskbarBadgeLabel(unreadCount, enabled))
        }
        taskbar.isSupported(Taskbar.Feature.ICON_BADGE_NUMBER) -> {
          taskbar.setIconBadge(formatNumericBadgeLabel(unreadCount, enabled))
        }
        taskbar.isSupported(Taskbar.Feature.ICON_BADGE_IMAGE_WINDOW) && window != null -> {
          val badgeImage =
            if (enabled && unreadCount > 0L) renderWindowsBadgeImage(unreadCount) else null
          taskbar.setWindowIconBadge(window, badgeImage)
        }
      }
    }
  }

  fun clear(window: Window?) {
    update(window = window, unreadCount = 0L, enabled = false)
  }
}
