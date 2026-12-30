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

package dev.sasikanth.rss.reader.ui

import androidx.compose.ui.graphics.Color
import dev.sasikanth.rss.reader.utils.VolumeKeyPageDirection
import dev.sasikanth.rss.reader.utils.VolumeKeyPagingDispatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EInkModeTest {

  @Test
  fun eInkLightAndDarkPalettesUsePureContrastSurfaces() {
    val light = eInkColorValues(isDark = false)
    assertEquals(Color.White, light.surface)
    assertEquals(Color.White, light.backdrop)
    assertEquals(Color.Black, light.onSurface)
    assertEquals(Color.Black, light.primary)
    assertEquals(Color.Black, light.outline)

    val dark = eInkColorValues(isDark = true)
    assertEquals(Color.Black, dark.surface)
    assertEquals(Color.Black, dark.backdrop)
    assertEquals(Color.White, dark.onSurface)
    assertEquals(Color.White, dark.primary)
    assertEquals(Color.White, dark.outline)
  }

  @Test
  fun volumeKeyDispatcherUsesLifoOrderAndRespectsUnregister() {
    val dispatcher = VolumeKeyPagingDispatcher()
    val events = mutableListOf<String>()

    val unregisterHome =
      dispatcher.register { direction ->
        events.add("home:$direction")
        true
      }
    val unregisterReader =
      dispatcher.register { direction ->
        events.add("reader:$direction")
        true
      }

    assertTrue(dispatcher.dispatchIfActive(VolumeKeyPageDirection.Down))
    assertEquals(listOf("reader:Down"), events)

    unregisterReader()
    assertTrue(dispatcher.dispatchIfActive(VolumeKeyPageDirection.Up))
    assertEquals(listOf("reader:Down", "home:Up"), events)

    unregisterHome()
    assertFalse(dispatcher.dispatchIfActive(VolumeKeyPageDirection.Down))
  }

  @Test
  fun volumeKeyDispatcherYieldsWhenModalOpenOrInterceptionDisallowed() {
    val dispatcher = VolumeKeyPagingDispatcher()
    var isAudioPlaying = false
    dispatcher.setInterceptionAllowedProvider { !isAudioPlaying }
    var count = 0
    dispatcher.register {
      count++
      true
    }

    assertTrue(dispatcher.dispatchIfActive(VolumeKeyPageDirection.Down))
    assertEquals(1, count)

    isAudioPlaying = true
    assertFalse(dispatcher.dispatchIfActive(VolumeKeyPageDirection.Down))
    assertEquals(1, count)

    isAudioPlaying = false
    dispatcher.hasActiveModalOverlay = true
    assertFalse(dispatcher.dispatchIfActive(VolumeKeyPageDirection.Up))
    assertEquals(1, count)

    dispatcher.hasActiveModalOverlay = false
    assertTrue(dispatcher.dispatchIfActive(VolumeKeyPageDirection.Up))
    assertEquals(2, count)
  }
}
