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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIAccessibilityDarkerSystemColorsEnabled
import platform.UIKit.UIAccessibilityDarkerSystemColorsStatusDidChangeNotification
import platform.UIKit.UIAccessibilityIsReduceTransparencyEnabled
import platform.UIKit.UIAccessibilityReduceTransparencyStatusDidChangeNotification

@Composable
internal actual fun rememberPlatformGlassAccessibilityFlags(): PlatformGlassAccessibilityFlags {
  var flags by remember {
    mutableStateOf(
      PlatformGlassAccessibilityFlags(
        reduceTransparency = UIAccessibilityIsReduceTransparencyEnabled(),
        increaseContrast = UIAccessibilityDarkerSystemColorsEnabled(),
      )
    )
  }

  DisposableEffect(Unit) {
    val notificationCenter = NSNotificationCenter.defaultCenter
    val mainQueue = NSOperationQueue.mainQueue
    val reduceTransparencyObserver =
      notificationCenter.addObserverForName(
        name = UIAccessibilityReduceTransparencyStatusDidChangeNotification,
        `object` = null,
        queue = mainQueue,
      ) { _ ->
        flags = flags.copy(reduceTransparency = UIAccessibilityIsReduceTransparencyEnabled())
      }
    val increaseContrastObserver =
      notificationCenter.addObserverForName(
        name = UIAccessibilityDarkerSystemColorsStatusDidChangeNotification,
        `object` = null,
        queue = mainQueue,
      ) { _ ->
        flags = flags.copy(increaseContrast = UIAccessibilityDarkerSystemColorsEnabled())
      }

    onDispose {
      notificationCenter.removeObserver(reduceTransparencyObserver)
      notificationCenter.removeObserver(increaseContrastObserver)
    }
  }

  return flags
}
