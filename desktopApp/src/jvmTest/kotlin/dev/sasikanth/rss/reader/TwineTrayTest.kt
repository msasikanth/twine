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

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.awaitApplication
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class TwineTrayTest {

  @Test
  fun formatTrayUnreadPostLabelFormatsTitleAndFeedName() {
    assertEquals(
      "Kotlin 2.5 Released — Kotlin Blog",
      formatTrayUnreadPostLabel(title = "Kotlin 2.5 Released", feedName = "Kotlin Blog"),
    )
  }

  @Test
  fun formatTrayUnreadPostLabelNormalizesWhitespaceAndNewlines() {
    assertEquals(
      "Hello World — Feed Name",
      formatTrayUnreadPostLabel(title = "  Hello\n   World  ", feedName = " Feed\t Name "),
    )
  }

  @Test
  fun formatTrayUnreadPostLabelTruncatesLongTitleAndFeedName() {
    val longTitle =
      "A very long article title that definitely exceeds forty eight characters in total"
    val longFeed = "An Extremely Long Feed Name Here"
    val result = formatTrayUnreadPostLabel(title = longTitle, feedName = longFeed)
    val parts = result.split(" — ")
    assertEquals(2, parts.size)
    assertEquals(true, parts[0].endsWith("…"))
    assertEquals(true, parts[0].length <= 49)
    assertEquals(true, parts[1].endsWith("…"))
    assertEquals(true, parts[1].length <= 21)
  }

  @Test
  fun formatTrayUnreadPostLabelFallsBackToFeedNameWhenTitleBlank() {
    assertEquals(
      "Podcast Feed",
      formatTrayUnreadPostLabel(title = "   ", feedName = "Podcast Feed"),
    )
    assertEquals("Podcast Feed", formatTrayUnreadPostLabel(title = null, feedName = "Podcast Feed"))
  }

  @Test
  fun formatTrayUnreadPostLabelHandlesBlankFeedName() {
    assertEquals("Only Title", formatTrayUnreadPostLabel(title = "Only Title", feedName = "   "))
    assertEquals("", formatTrayUnreadPostLabel(title = "", feedName = ""))
  }

  @Test
  fun twineWovenTemplatePainterRendersSquircleWithWeaveCutout() {
    var topLeftAlpha = -1
    var marginAlpha = -1
    var upperCenterAlpha = -1
    var hasCutoutPixel = false

    runBlocking {
      awaitApplication {
        LaunchedEffect(Unit) {
          val rendered =
            TwineWovenTemplatePainter().toAwtImage(Density(2f), LayoutDirection.Ltr, Size(44f, 44f))
          val buffered = BufferedImage(44, 44, BufferedImage.TYPE_INT_ARGB)
          val graphics = buffered.createGraphics()
          try {
            graphics.drawImage(rendered, 0, 0, null)
          } finally {
            graphics.dispose()
          }

          topLeftAlpha = (buffered.getRGB(0, 0) ushr 24) and 0xFF
          marginAlpha = (buffered.getRGB(4, 22) ushr 24) and 0xFF
          upperCenterAlpha = (buffered.getRGB(22, 12) ushr 24) and 0xFF
          for (y in 22..36) {
            for (x in 8..36) {
              val alpha = (buffered.getRGB(x, y) ushr 24) and 0xFF
              if (alpha < 128) {
                hasCutoutPixel = true
                break
              }
            }
            if (hasCutoutPixel) break
          }
          exitApplication()
        }
      }
    }

    assertEquals(0, topLeftAlpha)
    assertEquals(0, marginAlpha)
    assertEquals(255, upperCenterAlpha)
    assertTrue(hasCutoutPixel)
  }
}
