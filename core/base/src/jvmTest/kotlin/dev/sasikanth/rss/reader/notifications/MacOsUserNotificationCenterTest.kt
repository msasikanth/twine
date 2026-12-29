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

package dev.sasikanth.rss.reader.notifications

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking

class MacOsUserNotificationCenterTest {

  @Test
  fun unavailableInUnpackagedJvmProcess() {
    assertFalse(MacOsUserNotificationCenter.isAvailable())
  }

  @Test
  fun jvmNotifierRequestPermissionReturnsTrueWithoutCrashingWhenUnpackaged() = runBlocking {
    assertTrue(JvmNotifier().requestPermission())
  }

  @Test
  fun notificationSettingsUriMatchesMacOsVersion() {
    assertEquals(
      "x-apple.systempreferences:com.apple.preference.notifications",
      MacOsUserNotificationCenter.notificationSettingsUri("12.7.6"),
    )
    assertEquals(
      "x-apple.systempreferences:com.apple.Notifications-Settings.extension",
      MacOsUserNotificationCenter.notificationSettingsUri("13.0"),
    )
    assertEquals(
      "x-apple.systempreferences:com.apple.Notifications-Settings.extension",
      MacOsUserNotificationCenter.notificationSettingsUri("15.4.1"),
    )
    assertEquals(
      "x-apple.systempreferences:com.apple.Notifications-Settings.extension",
      MacOsUserNotificationCenter.notificationSettingsUri(""),
    )
  }

  @Test
  fun shouldDisplayNotificationHandlesGroupingAndFallbackBackends() {
    assertTrue(shouldDisplayNotification(supportsGrouping = true, groupId = "g", isSummary = false))
    assertFalse(shouldDisplayNotification(supportsGrouping = true, groupId = "g", isSummary = true))
    assertTrue(
      shouldDisplayNotification(supportsGrouping = true, groupId = null, isSummary = false)
    )

    assertFalse(
      shouldDisplayNotification(supportsGrouping = false, groupId = "g", isSummary = false)
    )
    assertTrue(shouldDisplayNotification(supportsGrouping = false, groupId = "g", isSummary = true))
    assertTrue(
      shouldDisplayNotification(supportsGrouping = false, groupId = null, isSummary = false)
    )
    assertFalse(
      shouldDisplayNotification(supportsGrouping = false, groupId = null, isSummary = true)
    )
  }
}
