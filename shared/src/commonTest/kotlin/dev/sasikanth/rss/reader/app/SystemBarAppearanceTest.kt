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

package dev.sasikanth.rss.reader.app

import androidx.navigation3.runtime.NavKey
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SystemBarAppearanceTest {

  private val readerRoute =
    Screen.Reader(ReaderScreenArgs(postIndex = 0, postId = "p1", fromScreen = FromScreen.Home))
  private val imageViewerRoute = Screen.ImageViewer(imageUrl = "https://example.com/image.png")

  @Test
  fun lightThemeUsesDarkIconsAcrossRegularScreens() {
    val screens =
      listOf<NavKey>(Screen.Main(), readerRoute, Screen.SettingsAppearance, Screen.Onboarding)

    screens.forEach { screen ->
      assertTrue(
        shouldUseLightSystemBars(useDarkTheme = false, backStack = listOf(screen)),
        "Expected dark icons for $screen in light theme",
      )
    }
  }

  @Test
  fun darkThemeUsesLightIconsAcrossScreens() {
    val stacks =
      listOf(
        listOf<NavKey>(Screen.Main()),
        listOf<NavKey>(Screen.Main(), readerRoute),
        listOf<NavKey>(Screen.Main(), readerRoute, imageViewerRoute),
        listOf<NavKey>(Screen.SettingsAppearance),
        listOf<NavKey>(Screen.Onboarding),
      )

    stacks.forEach { stack ->
      assertFalse(
        shouldUseLightSystemBars(useDarkTheme = true, backStack = stack),
        "Expected light icons for $stack in dark theme",
      )
    }
  }

  @Test
  fun imageViewerForcesLightIconsInLightThemeAndRestoresOnPop() {
    val openStack = listOf<NavKey>(Screen.Main(), readerRoute, imageViewerRoute)
    assertFalse(shouldUseLightSystemBars(useDarkTheme = false, backStack = openStack))

    val poppedToReader = listOf<NavKey>(Screen.Main(), readerRoute)
    assertTrue(shouldUseLightSystemBars(useDarkTheme = false, backStack = poppedToReader))

    val poppedToMain = listOf<NavKey>(Screen.Main())
    assertTrue(shouldUseLightSystemBars(useDarkTheme = false, backStack = poppedToMain))
  }

  @Test
  fun imageViewerUnderBottomSheetOverlayKeepsLightIcons() {
    val stackWithSheet =
      listOf<NavKey>(Screen.Main(), readerRoute, imageViewerRoute, Modals.FeedInfo("f1"))

    assertFalse(shouldUseLightSystemBars(useDarkTheme = false, backStack = stackWithSheet))
  }

  @Test
  fun themeSwitchWhileImageViewerOpenAppliesAfterPop() {
    val openStack = listOf<NavKey>(Screen.Main(), readerRoute, imageViewerRoute)
    assertFalse(shouldUseLightSystemBars(useDarkTheme = false, backStack = openStack))
    assertFalse(shouldUseLightSystemBars(useDarkTheme = true, backStack = openStack))

    val poppedStack = listOf<NavKey>(Screen.Main(), readerRoute)
    assertTrue(shouldUseLightSystemBars(useDarkTheme = false, backStack = poppedStack))
    assertFalse(shouldUseLightSystemBars(useDarkTheme = true, backStack = poppedStack))
  }
}
