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

import co.touchlab.kermit.Logger
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationState
import platform.UIKit.alternateIconName
import platform.UIKit.setAlternateIconName
import platform.UIKit.supportsAlternateIcons
import platform.darwin.NSObjectProtocol
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

@Inject
class IosAppIconManager : AppIconManager {

  override suspend fun setIcon(icon: AppIcon): Boolean =
    withContext(Dispatchers.Main.immediate) {
      val application = UIApplication.sharedApplication
      if (!application.supportsAlternateIcons) return@withContext false

      val iconName = iconNameFor(icon)
      if (application.alternateIconName == iconName) return@withContext true

      awaitApplicationActive(application)

      suspendCancellableCoroutine { continuation ->
        application.setAlternateIconName(iconName) { error ->
          if (error != null) {
            Logger.e { "Failed to set alternate icon: ${error.description}" }
          }
          if (continuation.isActive) {
            continuation.resume(error == null)
          }
        }
      }
    }

  override suspend fun migrateLegacyIcon(legacyIcon: LegacyAppIcon): AppIcon? =
    withContext(Dispatchers.Main.immediate) {
      val application = UIApplication.sharedApplication
      if (!application.supportsAlternateIcons) return@withContext AppIcon.Default

      val currentAlternateName = application.alternateIconName ?: return@withContext AppIcon.Default
      val matchingCurrentIcon =
        AppIcon.entries.firstOrNull { iconNameFor(it) == currentAlternateName }
      if (matchingCurrentIcon != null) return@withContext matchingCurrentIcon

      if (setIcon(AppIcon.Default)) AppIcon.Default else null
    }

  private suspend fun awaitApplicationActive(application: UIApplication) {
    if (application.applicationState == UIApplicationState.UIApplicationStateActive) return

    suspendCancellableCoroutine<Unit> { continuation ->
      var observer: NSObjectProtocol? = null
      val finish = {
        val currentObserver = observer
        observer = null
        if (currentObserver != null) {
          NSNotificationCenter.defaultCenter.removeObserver(currentObserver)
        }
        if (continuation.isActive) {
          continuation.resume(Unit)
        }
      }

      observer =
        NSNotificationCenter.defaultCenter.addObserverForName(
          name = UIApplicationDidBecomeActiveNotification,
          `object` = null,
          queue = NSOperationQueue.mainQueue,
        ) { _ ->
          finish()
        }

      continuation.invokeOnCancellation {
        dispatch_async(dispatch_get_main_queue()) {
          val currentObserver = observer
          observer = null
          if (currentObserver != null) {
            NSNotificationCenter.defaultCenter.removeObserver(currentObserver)
          }
        }
      }

      if (application.applicationState == UIApplicationState.UIApplicationStateActive) {
        finish()
      }
    }
  }

  private fun iconNameFor(icon: AppIcon): String? =
    if (icon == AppIcon.Default) {
      null
    } else {
      "AppIcon${icon.name}"
    }
}
