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

import dev.sasikanth.rss.reader.di.scopes.AppScope
import kotlin.coroutines.resume
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import me.tatarka.inject.annotations.Inject
import platform.Foundation.NSSelectorFromString
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenNotificationSettingsURLString
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusDenied
import platform.UserNotifications.UNAuthorizationStatusEphemeral
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

actual val isNotificationsSupported: Boolean = true

@Inject
@AppScope
class IosNotifier : Notifier {

  override suspend fun show(
    title: String,
    content: String,
    notificationId: Int,
    groupId: String?,
    isSummary: Boolean,
    playSound: Boolean,
  ) {
    if (isSummary) return

    val notificationContent =
      UNMutableNotificationContent().apply {
        setTitle(title)
        setBody(content)
        if (playSound) {
          setSound(UNNotificationSound.defaultSound())
        }
        if (groupId != null) {
          setThreadIdentifier(groupId)
        }
      }

    val request =
      UNNotificationRequest.requestWithIdentifier(
        identifier = "twine-$notificationId",
        content = notificationContent,
        trigger = null,
      )

    return suspendCancellableCoroutine { continuation ->
      UNUserNotificationCenter.currentNotificationCenter().addNotificationRequest(request) { _ ->
        if (continuation.isActive) {
          continuation.resume(Unit)
        }
      }
    }
  }

  override suspend fun requestPermission(): Boolean {
    return suspendCancellableCoroutine { continuation ->
      val center = UNUserNotificationCenter.currentNotificationCenter()
      center.getNotificationSettingsWithCompletionHandler { settings ->
        when (settings?.authorizationStatus) {
          UNAuthorizationStatusAuthorized,
          UNAuthorizationStatusProvisional,
          UNAuthorizationStatusEphemeral -> {
            if (continuation.isActive) {
              continuation.resume(true)
            }
          }
          UNAuthorizationStatusDenied -> {
            openSettings()
            if (continuation.isActive) {
              continuation.resume(false)
            }
          }
          else -> {
            center.requestAuthorizationWithOptions(
              options =
                UNAuthorizationOptionAlert or
                  UNAuthorizationOptionBadge or
                  UNAuthorizationOptionSound
            ) { granted, _ ->
              if (continuation.isActive) {
                continuation.resume(granted)
              }
            }
          }
        }
      }
    }
  }

  override fun openSettings() {
    dispatch_async(dispatch_get_main_queue()) {
      val app = UIApplication.sharedApplication
      val notificationSettingsUrl = NSURL(string = UIApplicationOpenNotificationSettingsURLString)
      val fallbackUrl = NSURL(string = UIApplicationOpenSettingsURLString)
      val targetUrl =
        if (app.canOpenURL(notificationSettingsUrl)) {
          notificationSettingsUrl
        } else {
          fallbackUrl
        }
      if (app.canOpenURL(targetUrl)) {
        app.openURL(url = targetUrl, options = emptyMap<Any?, Any>(), completionHandler = null)
      }
    }
  }

  companion object {
    const val TEST_NOTIFICATION_IDENTIFIER = "twine-${Notifier.TEST_NOTIFICATION_ID}"
  }
}

object IosUnreadBadgeUpdater {

  @OptIn(ExperimentalForeignApi::class)
  suspend fun update(unreadCount: Long, notificationsEnabled: Boolean) {
    val badgeCount =
      if (notificationsEnabled) unreadCount.coerceIn(0L, Int.MAX_VALUE.toLong()) else 0L
    val center = UNUserNotificationCenter.currentNotificationCenter()
    suspendCancellableCoroutine { continuation ->
      if (center.respondsToSelector(NSSelectorFromString("setBadgeCount:withCompletionHandler:"))) {
        center.setBadgeCount(badgeCount) { _ ->
          if (continuation.isActive) {
            continuation.resume(Unit)
          }
        }
      } else {
        dispatch_async(dispatch_get_main_queue()) {
          UIApplication.sharedApplication.applicationIconBadgeNumber = badgeCount
          if (continuation.isActive) {
            continuation.resume(Unit)
          }
        }
      }
    }
  }

  suspend fun isNotificationPermissionDenied(): Boolean {
    return suspendCancellableCoroutine { continuation ->
      UNUserNotificationCenter.currentNotificationCenter()
        .getNotificationSettingsWithCompletionHandler { settings ->
          if (continuation.isActive) {
            continuation.resume(settings?.authorizationStatus == UNAuthorizationStatusDenied)
          }
        }
    }
  }

  fun clearDeliveredNotifications() {
    UNUserNotificationCenter.currentNotificationCenter().removeAllDeliveredNotifications()
  }
}
